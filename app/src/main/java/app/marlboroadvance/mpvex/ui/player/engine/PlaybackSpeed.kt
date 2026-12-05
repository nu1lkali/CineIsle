package app.marlboroadvance.mpvex.ui.player.engine

import java.util.Locale
import kotlin.math.pow
import kotlin.math.round

/**
 * 播放倍速的**单一真源**：范围、精度、横滑映射、轨道位置、显示格式全部收口在这里。
 *
 * ## 为什么需要它
 *
 * 倍速此前散在四处各写各的：`GestureHandler` 长按横滑用硬编码 preset 索引跳档
 * （步长不均匀、上限写死 4.0），`SpeedControlSlider` 用 0.05 步进且轨道按索引等距，
 * `PlaybackSpeedSheet` 的 Slider 是 0.1..4.0 + 0.05 snap，`PlayerControls` 兜底又是
 * `Math.round(raw * 20) / 20f`。口径不一，才有了「步长固定、精度上不去、到不了 6x」
 * 的反馈。现在所有入口都经本对象量化，保证**同一个数值走到哪都是同一个值**。
 *
 * ## 口径
 *
 * - 范围 `0.1..10.0`（[MIN] / [MAX]），精度 `0.1`（[STEP]）。
 * - [quantize] 是唯一的「合法化」入口：四舍五入到 0.1 后夹到边界，NaN 归 [MIN]。
 * - [toFraction] / [fromFraction] 是「倍速 ↔ 轨道位置」的唯一换算，走一条**平方/
 *   开方曲线**：位置 `p = ((s - MIN) / SPAN) ^ 0.5`，即 `s = MIN + SPAN * p²`。
 *   曲线不是随手挑的 —— 量程拉到 10 倍后，线性刻度会把 0.5~2 倍这段最常用的区间
 *   压到轨道左侧不到两成，手势上一像素就是零点几倍，根本调不准。开方曲线让
 *   `0.1..2` 占掉约 44% 的轨道、`2..10` 占掉剩下 56%，低速段细、高速段粗，
 *   正好对上「越往上越不需要精准」的直觉。
 * - [fromSwipe] 是横滑映射：起点位置 + 相对位移比例 × 灵敏度，再经 [fromFraction]
 *   落回合法倍速。位移与轨道位置同一条曲线，所以浮窗上的游标走得跟手指一致。
 * - [display] 恒显示一位小数（`1.0` 而不是 `1`、`1.25` 量化后显示 `1.3`），
 *   Locale.US 保证小数点不受系统语言影响。
 */
object PlaybackSpeed {
  /** 最低倍速。 */
  const val MIN: Float = 0.1f

  /** 最高倍速。 */
  const val MAX: Float = 10.0f

  /** 量化步长（精度）。 */
  const val STEP: Float = 0.1f

  /** 可调跨度：`MAX - MIN = 9.9`。 */
  const val SPAN: Float = MAX - MIN

  /** 曲线指数：位置是倍速的 [CURVE_EXPONENT] 次方（开方）。 */
  private const val CURVE_EXPONENT: Float = 0.5f

  /**
   * 把任意浮点速度合法化到 `0.1..10.0`，精度 0.1。
   *
   * 所有写 `PlayerLib.setPropertyFloat("speed", ...)` 的入口都应先过这里，
   * 防止浮点累积误差（`0.1f + 0.2f = 0.30000001f` 之类）泄漏到 UI 和 mpv。
   */
  fun quantize(value: Float): Float {
    if (value.isNaN()) return MIN
    val stepped = round(value / STEP) * STEP
    return when {
      stepped < MIN -> MIN
      stepped > MAX -> MAX
      else -> stepped
    }
  }

  /**
   * 倍速 → 轨道位置（0 = [MIN]，1 = [MAX]）。
   *
   * 浮窗游标、填充段、刻度点都按它落位，保证 UI 与手势共用同一条曲线。
   */
  fun toFraction(value: Float): Float {
    val ratio = ((quantize(value) - MIN) / SPAN).coerceIn(0f, 1f)
    return ratio.pow(CURVE_EXPONENT)
  }

  /** 轨道位置 → 倍速（[toFraction] 的逆）。结果已量化。 */
  fun fromFraction(fraction: Float): Float {
    val f = fraction.coerceIn(0f, 1f)
    return quantize(MIN + SPAN * f.pow(1f / CURVE_EXPONENT))
  }

  /**
   * 长按后的横滑调速：把「按下时的速度 + 相对位移」映射到合法倍速。
   *
   * @param startSpeed 起滑时的速度（内部先量化，避免脏起点）。
   * @param deltaX 当前 X 相对起滑 X 的位移（像素，右正左负）。
   * @param screenWidth 手势区宽度（像素）；`<= 0` 时只允许量化起点，不放大位移。
   * @param sensitivity 灵敏度，默认 1.0：滑过整个手势区宽度 ≈ 走完一整条轨道
   *   （从 0.1 到 10）。因为轨道是开方曲线，同样一屏幕宽在低速段走得更细。
   */
  fun fromSwipe(
    startSpeed: Float,
    deltaX: Float,
    screenWidth: Float,
    sensitivity: Float = 1.0f,
  ): Float {
    val base = quantize(startSpeed)
    if (screenWidth <= 0f) return base
    return fromFraction(toFraction(base) + (deltaX / screenWidth) * sensitivity)
  }

  /** 恒一位小数的展示文本（量化后）。 */
  fun display(value: Float): String = String.format(Locale.US, "%.1f", quantize(value))
}
