package app.marlboroadvance.mpvex.ui.player

import android.os.SystemClock
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 定时关闭的三种状态。 */
enum class SleepTimerMode {
  /** 没有定时。 */
  Off,

  /** 倒计时中。 */
  Countdown,

  /**
   * 倒计时已到、但用户在「播完当前视频再停止」模式下，正等这一条播完。
   *
   * 与 [Countdown] 分开是因为两者的失败方式不同：倒计时是「还剩多久」，
   * 这里是「就等片尾了」，界面上一个显示 mm:ss、一个显示「等待本片播完」。
   */
  WaitingForEnd,
}

/**
 * 定时关闭的可观察状态。
 *
 * @param totalSeconds 本次设定的总时长（自定义时用来回显「上次定时 20:00」）
 * @param remainingSeconds 剩余秒数；[SleepTimerMode.WaitingForEnd] 时为 0
 */
data class SleepTimerState(
  val mode: SleepTimerMode = SleepTimerMode.Off,
  val totalSeconds: Int = 0,
  val remainingSeconds: Int = 0,
  val stopAfterCurrent: Boolean = false,
) {
  val isActive: Boolean get() = mode != SleepTimerMode.Off

  /** 倒计时是否已走完（只等片尾）。 */
  val waitingForEnd: Boolean get() = mode == SleepTimerMode.WaitingForEnd
}

/** 定时到点时发出的一次性事件，供宿主决定要不要提示一句。 */
enum class SleepTimerEvent {
  /** 到点并已暂停（倒计时模式，掐在播放中间）。 */
  Paused,

  /** 到点但处于「播完当前再停止」模式，已转为等片尾。 */
  WaitingForEnd,

  /** 本片播完，定时器已执行停止。 */
  StoppedAtEndOfFile,
}

/**
 * 定时关闭的**进程级**控制器。
 *
 * ## 为什么不能放在 ViewModel 里
 *
 * 原来的实现是 `PlayerViewModel.startTimer` 里一个 `viewModelScope` 协程 + 每秒
 * `delay(1000)` 递减。两个问题在睡前场景里都会命中：
 *
 * 1. `viewModelScope` 随 Activity 销毁而取消 —— 而「锁屏听音频」恰恰走的是后台播放
 *    （[MediaPlaybackService] 续播、Activity 已经销毁），定时器跟着一起消失，
 *    到点根本不会执行；
 * 2. 每秒 `delay(1000)` 递减是**累加计时**，息屏 / Doze 下 `delay` 会被推迟，
 *    设 20 分钟可能 25 分钟才停。
 *
 * 这里改成：状态挂在进程级单例上，计时用 `SystemClock.elapsedRealtime()` 的
 * **截止时间戳**，每 250ms 只做一次「还剩多久」的读取 —— 无论被推迟多久，
 * 一旦恢复执行就按真实时间算出「已经该停了」，不会补秒。
 *
 * ## 暂停动作由宿主提供
 *
 * 三种内核的暂停入口不同（mpv 的 `pause` 属性、GSY / VLC 各自的播放器实例），
 * 所以这里只保留一个 [attachPauseAction] 注入点。宿主销毁后解绑，
 * 自动退回到 mpv 的 `pause` 属性 —— mpv 的内核是进程内单例，后台播放期间依然有效。
 */
class SleepTimerController(
  private val preferences: AudioPreferences,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _state = MutableStateFlow(SleepTimerState())
  val state: StateFlow<SleepTimerState> = _state.asStateFlow()

  private val _events = MutableSharedFlow<SleepTimerEvent>(extraBufferCapacity = 4)
  val events: SharedFlow<SleepTimerEvent> = _events.asSharedFlow()

  private var tickJob: Job? = null

  /** 绝对截止时刻（`elapsedRealtime`，不受系统时间改动影响）。 */
  private var deadlineElapsedMs = 0L

  /**
   * 绑定令牌：每 [attach] 一次自增。
   *
   * 存在的理由只有一个：换内核时两个播放页会短暂同时活着，生命周期可能是
   * 「新页 attach → 旧页 detach」。没有令牌的话旧页这一下会把新页刚绑的
   * 暂停入口清掉，表现是「定时到点了但没停」，且完全不报错。
   */
  private var bindingToken = 0L

  private var pauseAction: (() -> Unit)? = null

  /** 宿主查询「当前是否处于暂停」。取不到时按「在播」处理，宁可等片尾也不要空转。 */
  private var pausedProvider: (() -> Boolean)? = null

  // ==================== 宿主绑定 ====================

  /**
   * 绑定这一侧播放器的暂停入口。重复调用以最后一次为准（换内核时会重新注册）。
   *
   * ⚠️ 只绑定、不取消定时：从播放页退到后台播放时 Activity 会解绑，
   * 此时定时必须继续走，只是暂停动作退回 mpv 属性。
   */
  fun attach(
    pause: () -> Unit,
    isPaused: (() -> Boolean)? = null,
  ): Long {
    bindingToken += 1
    pauseAction = pause
    pausedProvider = isPaused
    return bindingToken
  }

  /**
   * 解绑。传 [token] 时只在「当前绑定的还是我」时才清 —— 旧页后到的 detach
   * 不会踩掉新页的绑定；不传则无条件清空（保留旧调用方的语义）。
   */
  fun detach(token: Long? = null) {
    if (token != null && token != bindingToken) return
    pauseAction = null
    pausedProvider = null
  }

  // ==================== 设定 / 取消 ====================

  /**
   * 按分钟设定（10 / 20 / 30 / 45 / 60 / 90 这些档位都走这里）。
   *
   * 会记住「上次定时」与「播完当前再停」的选择，下次打开面板直接回显。
   */
  fun startByMinutes(
    minutes: Int,
    stopAfterCurrent: Boolean = preferences.sleepTimerStopAfterCurrent.get(),
  ) {
    startBySeconds(minutes * 60, stopAfterCurrent)
  }

  fun startBySeconds(
    seconds: Int,
    stopAfterCurrent: Boolean = preferences.sleepTimerStopAfterCurrent.get(),
  ) {
    if (seconds < 1) {
      cancel()
      return
    }
    preferences.sleepTimerLastSeconds.set(seconds)
    preferences.sleepTimerStopAfterCurrent.set(stopAfterCurrent)

    deadlineElapsedMs = SystemClock.elapsedRealtime() + seconds * 1000L
    _state.value =
      SleepTimerState(
        mode = SleepTimerMode.Countdown,
        totalSeconds = seconds,
        remainingSeconds = seconds,
        stopAfterCurrent = stopAfterCurrent,
      )
    runTicker()
  }

  /** 只改「播完当前再停」这个选项，正在进行的倒计时不受影响（到点时按新值判断）。 */
  fun setStopAfterCurrent(stopAfterCurrent: Boolean) {
    preferences.sleepTimerStopAfterCurrent.set(stopAfterCurrent)
    _state.value = _state.value.copy(stopAfterCurrent = stopAfterCurrent)
  }

  fun cancel() {
    tickJob?.cancel()
    tickJob = null
    deadlineElapsedMs = 0L
    _state.value = SleepTimerState(stopAfterCurrent = preferences.sleepTimerStopAfterCurrent.get())
  }

  // ==================== 播放结束钩子 ====================

  /**
   * 播放到片尾时由宿主调用。
   *
   * @return true 表示「这一条播完就停」的定时已生效，宿主**不要再连播下一集**。
   *
   * 只在 [SleepTimerMode.WaitingForEnd] 时返回 true：倒计时还没到点时正常连播，
   * 定时继续跟着走（与网易云「播完整首歌再停止播放」一致 —— 到点了才等片尾）。
   */
  fun onPlaybackEnded(): Boolean {
    if (_state.value.mode != SleepTimerMode.WaitingForEnd) return false
    finish(SleepTimerEvent.StoppedAtEndOfFile, pause = false)
    return true
  }

  // ==================== 内部 ====================

  private fun runTicker() {
    tickJob?.cancel()
    tickJob =
      scope.launch {
        while (true) {
          val remainMs = deadlineElapsedMs - SystemClock.elapsedRealtime()
          val remainSec = ((remainMs + 999) / 1000).toInt().coerceAtLeast(0)
          if (remainSec <= 0) {
            expire()
            return@launch
          }
          if (remainSec != _state.value.remainingSeconds) {
            _state.value = _state.value.copy(remainingSeconds = remainSec)
          }
          // 250ms 一拍：跨秒边界足够及时，又不会为了「秒数准」把 CPU 叫醒得太频繁
          delay(TICK_INTERVAL_MS)
        }
      }
  }

  private fun expire() {
    val stopAfter = _state.value.stopAfterCurrent
    if (stopAfter && isPlaying()) {
      // 转成「等片尾」：把倒计时清零，但任务不结束 —— 真正停止发生在 onPlaybackEnded()
      _state.value =
        SleepTimerState(
          mode = SleepTimerMode.WaitingForEnd,
          totalSeconds = _state.value.totalSeconds,
          remainingSeconds = 0,
          stopAfterCurrent = true,
        )
      _events.tryEmit(SleepTimerEvent.WaitingForEnd)
      return
    }
    finish(SleepTimerEvent.Paused, pause = true)
  }

  private fun finish(
    event: SleepTimerEvent,
    pause: Boolean,
  ) {
    tickJob?.cancel()
    tickJob = null
    deadlineElapsedMs = 0L
    if (pause) {
      pauseNow()
    }
    _state.value = SleepTimerState(stopAfterCurrent = _state.value.stopAfterCurrent)
    _events.tryEmit(event)
  }

  private fun pauseNow() {
    val action = pauseAction
    if (action != null) {
      runCatching(action)
    } else {
      // 宿主已销毁（后台播放）时的兜底：mpv 是进程内内核，属性依然可写
      runCatching { app.marlboroadvance.mpvex.ui.player.engine.PlayerLib.setPropertyBoolean("pause", true) }
    }
  }

  private fun isPlaying(): Boolean {
    val provider = pausedProvider
    if (provider != null) {
      return runCatching { !provider() }.getOrDefault(true)
    }
    return runCatching {
      app.marlboroadvance.mpvex.ui.player.engine.PlayerLib.getPropertyBoolean("pause") != true
    }.getOrDefault(true)
  }

  private companion object {
    const val TICK_INTERVAL_MS = 250L
  }
}
