package app.marlboroadvance.mpvex.ui.player

import android.os.Handler
import android.os.Looper
import android.util.Log
import `is`.xyz.mpv.MPVLib
import `is`.xyz.mpv.MPVNode
import app.marlboroadvance.mpvex.ui.player.engine.EngineKind
import app.marlboroadvance.mpvex.ui.player.engine.PlayerLib
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * mpv 内核的片源 HDR 格式识别器。
 *
 * 架构：
 * - 只监听少量与 HDR 有关的 mpv 属性（不轮询）；属性回调、开片 / 首帧 / 换片事件都经过
 *   主线程 Handler 合并后才读属性，避免回调风暴里重复 JNI 调用。
 * - 判定本身是 [classifyHdrFormat] 纯函数，这里只负责「采样 + 生命周期」。
 * - 结果通过 [format] 这个 StateFlow 交给播放器界面，UI 层不做任何格式判断。
 *
 * 生命周期（由 [PlayerActivity] 调用）：
 * - [attach]：mpv 内核就绪后注册 observer 并开始监听。
 * - [detach]：退出播放页 / 释放内核前移除 observer、清空状态（SDR / UNKNOWN 都不显示徽标）。
 *
 * 所有方法都在主线程调用；mpv 自己的回调线程只负责把任务投递到主线程。
 */
class HDRFormatDetector : MPVLib.EventObserver {
  private val _format = MutableStateFlow(HDRFormat.UNKNOWN)
  val format: StateFlow<HDRFormat> = _format.asStateFlow()

  private val mainHandler = Handler(Looper.getMainLooper())

  @Volatile
  private var attached = false

  private val refreshRunnable =
    Runnable {
      if (!attached) return@Runnable
      val next =
        runCatching { classifyHdrFormat(readProbe()) }
          .onFailure { Log.w(TAG, "HDR 识别失败（按 UNKNOWN 处理）", it) }
          .getOrDefault(HDRFormat.UNKNOWN)
      if (_format.value != next) {
        Log.i(TAG, "HDR format -> $next")
        _format.value = next
      }
    }

  private val resetRunnable =
    Runnable {
      if (_format.value != HDRFormat.UNKNOWN) _format.value = HDRFormat.UNKNOWN
    }

  /** 内核就绪后调用；非 mpv 内核或内核未就绪时为空操作。 */
  fun attach() {
    if (attached) return
    if (PlayerLib.kind != EngineKind.MPV || !PlayerLib.isCoreReady) return
    attached = true
    runCatching {
      PlayerLib.addObserver(this)
      for ((name, format) in OBSERVED_PROPERTIES) PlayerLib.observeProperty(name, format)
    }.onFailure {
      Log.w(TAG, "attach 失败（已忽略）", it)
      attached = false
      runCatching { PlayerLib.removeObserver(this) }
      return
    }
    // 可能已经有片子在播（重新绑定窗口）：先主动读一次。
    scheduleRefresh()
  }

  /** 播放器释放 / 退出播放页前调用：移除监听并清空徽标状态。 */
  fun detach() {
    if (!attached) return
    attached = false
    mainHandler.removeCallbacksAndMessages(null)
    runCatching { PlayerLib.removeObserver(this) }
      .onFailure { Log.w(TAG, "removeObserver 失败（已忽略）", it) }
    _format.value = HDRFormat.UNKNOWN
  }

  private fun scheduleRefresh() {
    if (!attached) return
    mainHandler.removeCallbacks(refreshRunnable)
    mainHandler.post(refreshRunnable)
  }

  private fun scheduleReset() {
    if (!attached) return
    mainHandler.removeCallbacks(refreshRunnable)
    mainHandler.removeCallbacks(resetRunnable)
    mainHandler.post(resetRunnable)
  }

  private fun readProbe(): HdrProbe {
    val transfer = PlayerLib.getPropertyString("video-params/gamma")
    val colormatrix = PlayerLib.getPropertyString("video-params/colormatrix")
    val profile = runCatching { PlaybackColorPolicy.dolbyVisionProfile() }.getOrDefault(0)
    val width = PlayerLib.getPropertyInt("video-params/w") ?: 0
    return HdrProbe(
      hasVideo = !transfer.isNullOrBlank() || profile > 0 || width > 0,
      transfer = transfer,
      colormatrix = colormatrix,
      dolbyVisionProfile = profile,
      sceneMaxRed = PlayerLib.getPropertyDouble("video-params/scene-max-r"),
      sceneMaxGreen = PlayerLib.getPropertyDouble("video-params/scene-max-g"),
      sceneMaxBlue = PlayerLib.getPropertyDouble("video-params/scene-max-b"),
      sceneAvg = PlayerLib.getPropertyDouble("video-params/scene-avg"),
    )
  }

  private fun onPropertyChanged(property: String) {
    if (property in TRACKED_PROPERTIES) scheduleRefresh()
  }

  override fun eventProperty(property: String) = onPropertyChanged(property)

  override fun eventProperty(
    property: String,
    value: Long,
  ) = onPropertyChanged(property)

  override fun eventProperty(
    property: String,
    value: Boolean,
  ) = Unit

  override fun eventProperty(
    property: String,
    value: String,
  ) = onPropertyChanged(property)

  override fun eventProperty(
    property: String,
    value: Double,
  ) = onPropertyChanged(property)

  override fun eventProperty(
    property: String,
    value: MPVNode,
  ) = Unit

  override fun event(
    eventId: Int,
    data: MPVNode,
  ) {
    when (eventId) {
      // 换片：旧片的 HDR 标识立刻撤掉，等新片参数到位再重新识别。
      MPVLib.MpvEvent.MPV_EVENT_START_FILE,
      MPVLib.MpvEvent.MPV_EVENT_END_FILE,
      -> scheduleReset()

      // 新片参数（首帧后 video-params 才稳定）就绪后重新识别。
      MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED,
      MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART,
      -> scheduleRefresh()

      MPVLib.MpvEvent.MPV_EVENT_SHUTDOWN -> {
        attached = false
        mainHandler.removeCallbacksAndMessages(null)
        _format.value = HDRFormat.UNKNOWN
      }
    }
  }

  private companion object {
    const val TAG = "HDRFormatDetector"

    /**
     * 真正在 mpv v0.41 上验证过存在的属性（见 libmpv.so 字符串与 `video-params` 文档）：
     * - 传递函数在本构建里叫 `video-params/gamma`（没有 `video-params/transfer` 这个别名）；
     * - HDR10+ 动态元数据落到 `scene-max-r/g/b` 与 `scene-avg`；
     * - `vid` 用于捕捉切换视频轨。
     */
    val OBSERVED_PROPERTIES: Map<String, Int> =
      linkedMapOf(
        "video-params/gamma" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
        "video-params/colormatrix" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
        "video-params/scene-max-r" to MPVLib.MpvFormat.MPV_FORMAT_DOUBLE,
        "video-params/scene-max-g" to MPVLib.MpvFormat.MPV_FORMAT_DOUBLE,
        "video-params/scene-max-b" to MPVLib.MpvFormat.MPV_FORMAT_DOUBLE,
        "video-params/scene-avg" to MPVLib.MpvFormat.MPV_FORMAT_DOUBLE,
        "vid" to MPVLib.MpvFormat.MPV_FORMAT_INT64,
      )

    val TRACKED_PROPERTIES: Set<String> = OBSERVED_PROPERTIES.keys
  }
}
