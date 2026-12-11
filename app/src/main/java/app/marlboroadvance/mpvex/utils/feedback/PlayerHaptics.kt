package app.marlboroadvance.mpvex.utils.feedback

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * 播放器里「提醒型」震动的唯一出处。
 *
 * ## 为什么不用 `performHapticFeedback`
 *
 * `performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)` 的强度由**系统**决定，
 * 应用改不了：同一行代码在振动马达强的机器上像样，在弱马达机器上几乎察觉不到。
 * 需要「比默认再重一点」时，只能自己拿 `Vibrator` 指定振幅。
 *
 * ## 口径
 *
 * - 时长 55ms、振幅 220/255：比系统长按反馈更实，又不至于像来电提醒那样打扰；
 * - 只用于「操作被拦下」这类**必须让人察觉**的提示（例如系统返回被二次确认拦住）；
 * - 关闭时**不震动**：与应用内的「震动反馈」总开关、系统的「触摸振动」设置保持一致，
 *   用户关掉过就不该再被弹一下；此时调用方自己的文字提示照常。
 * - 没有马达的设备（部分平板 / 电视盒）退回 `performHapticFeedback`：有反馈就反馈，
 *   没有也不报错。
 */
object PlayerHaptics {
  /** 提醒型单次震动：时长（毫秒）与振幅（0..255）。 */
  private const val WARN_DURATION_MS = 55L
  private const val WARN_AMPLITUDE = 220

  /**
   * 提醒型震动。
   *
   * @param host 任意已 attach 的 View（播放页用 `window.decorView`），只用来取 Context 和兜底反馈
   * @param enabled 应用内开关（`PlayerPreferences.hapticFeedbackEnabled`）
   */
  fun warn(host: View, enabled: Boolean = true) {
    if (!enabled) return
    if (!systemTouchFeedbackEnabled(host.context)) return

    val vibrator = vibratorOf(host.context)
    if (vibrator == null || !vibrator.hasVibrator()) {
      host.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
      return
    }

    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createOneShot(WARN_DURATION_MS, WARN_AMPLITUDE))
      } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(WARN_DURATION_MS)
      }
    }
  }

  /**
   * 系统「触摸振动」开关。
   *
   * 显式振动 API **不**读这个设置，所以要在调用前自己判一次 —— 否则用户在系统里
   * 关掉了触感反馈，这个 App 还是会震，属于明显的不尊重系统设置。
   */
  private fun systemTouchFeedbackEnabled(context: Context): Boolean =
    runCatching {
      Settings.System.getInt(
        context.contentResolver,
        Settings.System.HAPTIC_FEEDBACK_ENABLED,
        1,
      ) == 1
    }.getOrDefault(true)

  private fun vibratorOf(context: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
        ?.defaultVibrator
    } else {
      @Suppress("DEPRECATION")
      context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
}
