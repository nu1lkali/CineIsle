package app.marlboroadvance.mpvex.ui.player.controls

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * 横滑快进的「时长归一化 + 幂次距离」算法（v4020 立项，v4032 重做曲线）。
 *
 * ## 为什么与时长挂钩
 *
 * 旧实现是 `秒数 = 像素 × 0.05`，与视频时长完全无关：3 分钟的片和 2 小时的片
 * 滑满全屏都只跳约 54 秒 —— 长片里几乎没法用。
 *
 * ## 为什么是幂次而不是「越滑越快」
 *
 * v4020 用的是凸映射 `p × (0.7 + 0.3p)`，边际倍率 0.7 → 1.3。它的手感是
 * **一开始就很粗**：2 小时片在 300px 位移上就跳约 196 秒 —— 用户的原话是
 * 「随便拖一下，两小时的片就快进两三分钟」，想吃准某一帧根本做不到；
 * 而越往后越加速，末段更是 1 秒/像素以上。
 * 用户的诉求是「精确控制」，所以曲线必须反过来 —— **起点极细，越远越快**：
 *
 *     shaped = (1 - LINEAR_BLEND) × p^2.8 + LINEAR_BLEND × p
 *
 * 纯幂函数在 p = 0 处导数为 0，会有「刚开始滑没反应」的死区，
 * 因此掺入 4% 的线性项兜底。实测（1080px 宽、2 小时片、默认灵敏度）：
 *
 * | 位移 | v4020 旧曲线 | 现在 |
 * |---|---|---|
 * | 100px | 60s | ≈4s |
 * | 300px | 196s | ≈34s |
 * | 半屏 540px | 350s | ≈142s |
 * | 满屏 1080px | 900s | 900s |
 *
 * 也就是说：**日常的小幅拖动细了 6 倍以上，而滑满全屏的跨度一点没减** ——
 * 想要大跨度就继续往后滑，曲线的后段会自动加速。
 *
 * ## 灵敏度偏好
 *
 * 仍是一个整体倍率（[DEFAULT_SENSITIVITY] → 1.0），但取值范围放大到
 * [MIN_SENSITIVITY]..[MAX_SENSITIVITY] ⇒ 倍率 0.1 ~ 3.0。
 * v4032 之前下限是 0.02（0.4 倍），用户「拉到最低还是太灵敏」正是卡在这个 0.4 上。
 *
 * 纯函数、无 Android 依赖，便于 JVM 单测覆盖不同时长 / 距离 / 灵敏度。
 */
object HorizontalSeekMath {
  /** 偏好默认值；用户灵敏度以它为基准换算成倍率，保持「调高＝跳更多」的语义。 */
  const val DEFAULT_SENSITIVITY = 0.05f

  /** 设置页滑块的左端：倍率 0.1 —— 给「要精确到秒」的人留足余量。 */
  const val MIN_SENSITIVITY = 0.005f

  /** 设置页滑块的右端：倍率 3.0 —— 给「只想快点翻完」的人留出口。 */
  const val MAX_SENSITIVITY = 0.15f

  /** 灵敏度与等效倍率低于此值就视为无效输入（读不到偏好时的兜底）。 */
  private const val MIN_VALID_SENSITIVITY = 0.001f

  /** 滑满全屏覆盖视频时长的比例。 */
  private const val FULL_SWIPE_RATIO = 0.15f

  /** 满屏跨度的上下限（秒）：下限防短视频空跳过大，上限防长片一滑跳过头。 */
  private const val MIN_FULL_SWIPE_SEC = 25f
  private const val MAX_FULL_SWIPE_SEC = 900f

  /** 距离 → 比例的幂次。>1 ⇒ 起点增益低（可微调），越远越快。 */
  private const val DISTANCE_EXPONENT = 2.8f

  /** 掺入的线性比例，给 p → 0 处留一点可见响应，避免「滑了没反应」。 */
  private const val LINEAR_BLEND = 0.04f

  /** 轻震档位：一屏宽度分成多少格。按**像素**均分，手感像刻度尺。 */
  const val HAPTIC_TICKS_PER_SCREEN = 16

  /** 整秒取整的边界（四舍五入的 0.5 秒）。 */
  private const val BOUNDARY_SEC = 0.5f

  /** 目标值的额外死区：小于这个幅度的抖动不改变已生效的目标。 */
  const val TARGET_HYSTERESIS_SEC = 0.15f

  /**
   * 目标值的一阶平滑系数（每帧向原始值靠拢的比例）。
   *
   * 0.45 在 60fps 下时间常数约 2 帧（≈35ms）—— 手指匀速拖动时几乎无感，
   * 但能把「高频颤动」压成平坦的均值。为什么光有迟滞不够：迟滞的阈值是对称的，
   * 当原始值恰好停在四舍五入边界（如 44.5）左右抖动时，往上碰到 45 的上阈值、
   * 往下碰到 44 的下阈值，两边都能触发。先平滑再判阈值，静止的抖动就收敛成一个
   * 不变的中心值，永远不会越过阈值。
   */
  const val TARGET_SMOOTHING_ALPHA = 0.45f

  /**
   * 计算本次横滑应快进的秒数（带符号：右滑为正、左滑为负；单位秒）。
   *
   * @param deltaX 手指横向位移（像素），从按下点算起
   * @param screenWidthPx 手势区域宽度（像素），用于把位移归一化到 0..1
   * @param durationSec 视频时长（秒）
   * @param sensitivity 用户灵敏度偏好，见 [MIN_SENSITIVITY]..[MAX_SENSITIVITY]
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

    // 幂次曲线 + 少量线性兜底：起点细、末端快。
    val shaped = (1f - LINEAR_BLEND) * p.pow(DISTANCE_EXPONENT) + LINEAR_BLEND * p

    return fullSwipe * shaped * sensitivityFactor(sensitivity) * sign(deltaX)
  }

  /**
   * 灵敏度偏好 → 倍率。默认 [DEFAULT_SENSITIVITY] 对应 1.0。
   *
   * 只认大于 [MIN_VALID_SENSITIVITY] 的值，其余当作 1.0 —— 偏好读不到时不该让
   * 整条手势失效。
   */
  fun sensitivityFactor(sensitivity: Float): Float =
    if (sensitivity > MIN_VALID_SENSITIVITY) sensitivity / DEFAULT_SENSITIVITY else 1f

  /**
   * 轻震档位索引（0..[HAPTIC_TICKS_PER_SCREEN]）。
   *
   * 按**像素**均分而不是按秒：曲线起点细、末端粗，若按秒均分，轻震会在末段
   * 密集成串、而精细区一次都不震。按像素均分则像刻度尺 —— 每滑一格就震一次，
   * 无论当前落在曲线的哪一段。
   *
   * @return 已经跨过的格数；调用方只需记住「已震过的最大值」，往回滑不会重复震动。
   */
  fun hapticTickIndex(deltaX: Float, screenWidthPx: Int): Int {
    if (screenWidthPx <= 0) return 0
    val p = min(1f, abs(deltaX) / screenWidthPx.toFloat())
    return (p * HAPTIC_TICKS_PER_SCREEN).toInt()
  }

  /**
   * 目标位置**迟滞量化**：把连续的秒数变成「不会在临界点来回跳」的整数秒。
   *
   * ## 为什么需要它
   *
   * [seekSeconds] 输出的是连续值，而落点只能是整秒。若直接 `round` / `toInt`，
   * 手指在某个边界附近轻微抖动（例如目标在 44.5 秒上下浮动 0.1 秒）就会让结果
   * 在 44 与 45 之间反复横跳 —— 用户看到的是数字来回闪、播放器被反复 seek。
   * 更难缠的是预览 seek 走 `absolute+keyframes`：每次跳动都可能落到**不同的
   * 关键帧**上（GOP 5 秒时就是「40 与 45 来回跳」），观感非常像 bug。
   *
   * ## 判据（Schmitt 触发器）
   *
   * 只有当原始值越过「当前值 ± ([BOUNDARY_SEC] + [TARGET_HYSTERESIS_SEC])」才改：
   * 小于这个幅度一律保持不动。半个刻度是为了对齐四舍五入的边界，
   * 额外的迟滞量是留给手指颤抖的死区。
   *
   * 死区取 0.15 秒的含义：在 2 小时片的中段约对应 4~5 像素的抖动被吃掉，
   * 而正常调整时越过 0.65 秒就会立刻响应 —— **不影响灵敏度**，只挡噪声。
   *
   * @param rawSeconds 原始目标（秒，连续值）
   * @param committedSeconds 上一次真正生效的整数秒
   * @param hysteresisSec 额外的死区（秒），默认 [TARGET_HYSTERESIS_SEC]
   * @return 新的整数秒目标；未越过阈值时原样返回 [committedSeconds]
   */
  fun stabilizeSeekTarget(
    rawSeconds: Float,
    committedSeconds: Int,
    hysteresisSec: Float = TARGET_HYSTERESIS_SEC,
  ): Int {
    if (!rawSeconds.isFinite()) return committedSeconds
    val threshold = BOUNDARY_SEC + hysteresisSec
    if (abs(rawSeconds - committedSeconds) < threshold) return committedSeconds
    return rawSeconds.roundToInt()
  }

  /**
   * 目标值的一阶平滑（指数移动平均）。见 [TARGET_SMOOTHING_ALPHA] 的说明。
   *
   * 只在一次手势内累积，每次起手用当前位置作为初值 —— 不跨手势记忆，
   * 否则下一次起手的第一个采样会被上一次的残留值拖偏。
   *
   * @param rawSeconds 本帧的原始目标
   * @param previousSmoothed 上一帧平滑后的值
   */
  fun smoothTarget(
    rawSeconds: Float,
    previousSmoothed: Float,
    alpha: Float = TARGET_SMOOTHING_ALPHA,
  ): Float {
    if (!rawSeconds.isFinite()) return previousSmoothed
    if (!previousSmoothed.isFinite()) return rawSeconds
    return previousSmoothed + (rawSeconds - previousSmoothed) * alpha
  }
}
