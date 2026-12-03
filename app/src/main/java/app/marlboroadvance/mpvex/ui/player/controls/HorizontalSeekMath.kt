package app.marlboroadvance.mpvex.ui.player.controls

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * 横滑快进的「时长归一化 + 非线性距离」算法（v4020）。
 *
 * 旧实现是 `秒数 = 像素 × 0.05`，与视频时长完全无关：3 分钟的片和 2 小时的片
 * 滑满全屏都只跳约 54 秒 —— 长片里体验极差。本算法把「滑动距离」映射到
 * 「视频时长的比例」，并让倍率随距离略增，兼顾短片不空跳、长片不拖沓。
 *
 * 纯函数、无 Android 依赖，便于 JVM 单测覆盖不同时长 / 距离 / 灵敏度。
 */
object HorizontalSeekMath {
  /** 偏好默认值；用户灵敏度以它为基准换算成倍率，保持「调高＝跳更多」的语义。 */
  const val DEFAULT_SENSITIVITY = 0.05f

  /** 滑满全屏覆盖视频时长的比例。 */
  private const val FULL_SWIPE_RATIO = 0.15f

  /** 满屏跨度的上下限（秒）：下限防短视频空跳过大，上限防长片一滑跳过头。 */
  private const val MIN_FULL_SWIPE_SEC = 25f
  private const val MAX_FULL_SWIPE_SEC = 900f

  /** 凸映射系数：f(p) = p × (LINEAR_W + ACCEL_W × p)，边际倍率 0.7 → 1.3。 */
  private const val LINEAR_W = 0.7f
  private const val ACCEL_W = 0.3f

  /**
   * 计算本次横滑应快进的秒数（带符号：右滑为正、左滑为负；单位秒）。
   *
   * @param deltaX 手指横向位移（像素）
   * @param screenWidthPx 手势区域宽度（像素），用于把位移归一化到 0..1
   * @param durationSec 视频时长（秒）
   * @param sensitivity 用户灵敏度偏好（0.020..0.1）
   */
  fun seekSeconds(
    deltaX: Float,
    screenWidthPx: Int,
    durationSec: Int,
    sensitivity: Float,
  ): Float {
    // 时长 / 宽度拿不到时退化为旧的线性算法：不猜、不放大，保证不比原来差。
    if (durationSec <= 0 || screenWidthPx <= 0) {
      return deltaX * sensitivity
    }

    // 归一化距离，滑出屏幕不再无限累加。
    val p = min(1f, abs(deltaX) / screenWidthPx.toFloat())

    // 满屏目标跨度：时长的固定比例，再夹到合理区间。
    val fullSwipe =
      max(MIN_FULL_SWIPE_SEC, min(MAX_FULL_SWIPE_SEC, durationSec * FULL_SWIPE_RATIO))

    // 凸函数：越往后每单位像素对应的秒数越多，实现「滑得远倍率略高」。
    val shaped = p * (LINEAR_W + ACCEL_W * p)

    // 灵敏度换算成倍率：默认 0.05 → 1.0；0.1 → 2.0；0.025 → 0.5。
    val factor = if (sensitivity > 0f) sensitivity / DEFAULT_SENSITIVITY else 1f

    return fullSwipe * shaped * factor * sign(deltaX)
  }

  /**
   * 震动反馈的档位间隔（秒）：让「滑满全屏」无论长短片都约震 10 次。
   *
   * 旧实现固定 2 秒一档，配合旧的固定 54 秒满屏跨度正好约 27 档；
   * 新算法下长片满屏跳 900 秒，固定 2 秒会震 450 次 —— 手感嘈杂。
   */
  fun hapticIntervalSec(durationSec: Int): Int {
    if (durationSec <= 0) return 2
    val fullSwipe =
      max(MIN_FULL_SWIPE_SEC, min(MAX_FULL_SWIPE_SEC, durationSec * FULL_SWIPE_RATIO))
    return max(2, (fullSwipe / 10f).toInt())
  }
}
