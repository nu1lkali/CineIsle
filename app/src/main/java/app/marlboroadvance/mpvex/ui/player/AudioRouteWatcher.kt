package app.marlboroadvance.mpvex.ui.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import app.marlboroadvance.mpvex.ui.player.engine.PlayerLib
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 耳机 / 蓝牙断开时自动暂停。
 *
 * ## 为什么需要它（原来的实现为什么在后台失效）
 *
 * `PlayerAudioFocus` 里那只 `ACTION_AUDIO_BECOMING_NOISY` 接收器是对的，但注册区间挂在
 * Activity 的 `onStart` → `onStop` 上。开启后台播放后，按 HOME / 锁屏都会走 `onStop`，
 * 接收器随即注销 —— 于是「后台音频正在响、拔耳机却不停」。
 *
 * 这里把注册区间改成**播放的生命周期**（Activity 与 [MediaPlaybackService] 各持一份引用，
 * 谁都不单独决定注销），并且多听一路信号。
 *
 * ## 两路信号，缺一不可
 *
 * - `ACTION_AUDIO_BECOMING_NOISY`：有线拔出、蓝牙断开时系统会发，**权威信号**；
 * - `AudioDeviceCallback.onAudioDevicesRemoved`：部分 ROM 在「蓝牙设备主动断开 / 蓝牙关掉」
 *   时不发 NOISY（音频直接被路由回扬声器），只有设备列表变化能看出来。
 *
 * 两路都可能在同一次断开里触发 ⇒ 600ms 去重。反过来，只加设备回调也不安全：
 * 拔掉一个**没在用**的设备（比如插着但当前输出是蓝牙）不该暂停，所以设备回调
 * 只认「被移除的设备是当前输出」这一种情况。
 *
 * ## 先静音再暂停
 *
 * 蓝牙一断，音频路由会立刻回到扬声器，而暂停要几十到几百毫秒才落地 —— 期间会漏一声。
 * 所以先给 mpv 打静音、再暂停、再恢复原来的静音状态（恢复的是「用户自己的」静音值，
 * 不是无条件取消静音）。
 */
class AudioRouteWatcher(
  private val context: Context,
  private val preferences: AudioPreferences,
) {
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val mainHandler = Handler(Looper.getMainLooper())

  /** 引用计数：Activity 与后台服务各持一份，最后一个释放时才真正注销。 */
  private var refCount = 0
  private var registered = false

  /** 宿主提供的暂停动作（GSY / VLC 用）；为空时退回 mpv 属性。 */
  private var pauseAction: (() -> Unit)? = null

  /**
   * 本内核是否能在暂停前顺手把 `mute` 打上（目前只有 mpv 有这条属性入口）。
   *
   * 不能靠「有没有注入 pauseAction」推断：mpv 播放页**是**注入了 `viewModel.pause()`
   * 的，按那个判据会让前台拔耳机时不静音 —— 而「漏一声」正是要修的问题。
   */
  private var supportsMute = false

  private var lastEventAtMs = 0L

  private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

  /** 一次「路由丢失」已经处理完的通知，宿主可据此灭屏 / 收起控件。 */
  val events: SharedFlow<Unit> = _events.asSharedFlow()

  // ==================== 宿主绑定 ====================

  fun setPauseAction(
    action: (() -> Unit)?,
    supportsMute: Boolean = false,
  ) {
    pauseAction = action
    this.supportsMute = supportsMute
  }

  // ==================== 注册 / 注销 ====================

  fun acquire() {
    refCount++
    if (registered || refCount <= 0) return
    runCatching {
      ContextCompat.registerReceiver(
        context,
        noisyReceiver,
        IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
      audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
      registered = true
    }.onFailure { Log.w(TAG, "register failed: ${it.message}") }
  }

  fun release() {
    refCount--
    if (!registered || refCount > 0) return
    runCatching {
      context.unregisterReceiver(noisyReceiver)
      audioManager.unregisterAudioDeviceCallback(deviceCallback)
      registered = false
    }.onFailure { Log.w(TAG, "unregister failed: ${it.message}") }
  }

  // ==================== 信号 ====================

  private val noisyReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(
        context: Context?,
        intent: Intent?,
      ) {
        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
          onRouteLost("becoming-noisy")
        }
      }
    }

  private val deviceCallback =
    object : AudioDeviceCallback() {
      override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
        // 只有「正在用的那个输出设备被拔掉」才算路由丢失 ——
        // 拔一个没在用的设备（当前输出是蓝牙、拔的是插着的耳机线）不该暂停。
        //
        // ⚠️ `communicationDevice` 是 API 31 才有的；低版本拿不到参照物时退一步：
        // 只要是耳机类设备被移除就算。取舍是「宁可多暂停一次」（按一下播放就回来），
        // 也不要漏掉一次真实断开 —— 睡前戴蓝牙耳机，漏一次就是整晚外放。
        val currentOutput =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.communicationDevice }.getOrNull()
          } else {
            null
          }
        val removedCurrent =
          removedDevices.any { device ->
            isHeadphoneLike(device) && (currentOutput == null || currentOutput.id == device.id)
          }
        if (removedCurrent) onRouteLost("device-removed")
      }
    }

  private fun isHeadphoneLike(device: AudioDeviceInfo): Boolean =
    when (device.type) {
      AudioDeviceInfo.TYPE_WIRED_HEADSET,
      AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
      AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
      AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
      AudioDeviceInfo.TYPE_USB_HEADSET,
      AudioDeviceInfo.TYPE_HEARING_AID,
      AudioDeviceInfo.TYPE_LINE_ANALOG,
      AudioDeviceInfo.TYPE_LINE_DIGITAL,
      -> true

      else ->
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
          (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET || device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }

  private fun onRouteLost(source: String) {
    if (!preferences.headphoneAutoPause.get()) return
    val now = android.os.SystemClock.elapsedRealtime()
    if (now - lastEventAtMs < DEDUP_WINDOW_MS) return
    lastEventAtMs = now
    Log.d(TAG, "audio route lost ($source) → pause")

    silenceThenPause()
    _events.tryEmit(Unit)
  }

  /** 先静音再暂停，避免蓝牙断开后从扬声器漏一声。 */
  private fun silenceThenPause() {
    val action = pauseAction
    // 只有 mpv 这条路径能改「静音」属性；GSY / VLC 直接暂停即可（它们没有跨路由的漏音问题）。
    // action 为空 ＝ 宿主已销毁（后台播放），此时暂停也落到 mpv 属性上，同样可以静音。
    val canSilence = supportsMute || action == null
    val wasMuted =
      if (canSilence) {
        runCatching { PlayerLib.getPropertyBoolean("mute") == true }.getOrDefault(false)
      } else {
        true
      }
    if (canSilence && !wasMuted) {
      runCatching { PlayerLib.setPropertyBoolean("mute", true) }
    }

    if (action != null) {
      runCatching(action)
    } else {
      runCatching { PlayerLib.setPropertyBoolean("pause", true) }
    }

    if (canSilence && !wasMuted) {
      // 暂停已经落地，这时恢复静音状态不会出声；留 400ms 余量给暂停生效
      mainHandler.postDelayed(
        { runCatching { PlayerLib.setPropertyBoolean("mute", false) } },
        MUTE_RESTORE_DELAY_MS,
      )
    }
  }

  private companion object {
    const val TAG = "AudioRouteWatcher"
    const val DEDUP_WINDOW_MS = 600L
    const val MUTE_RESTORE_DELAY_MS = 400L
  }
}
