package app.marlboroadvance.mpvex.ui.player.controls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HorizontalSeekMathTest {
  private val screen = 1080

  @Test
  fun `full swipe scales with duration not fixed`() {
    val short = HorizontalSeekMath.seekSeconds(1080f, screen, 180, 0.05f)
    val medium = HorizontalSeekMath.seekSeconds(1080f, screen, 600, 0.05f)
    val long = HorizontalSeekMath.seekSeconds(1080f, screen, 7200, 0.05f)
    // 3 分钟 → 27s；10 分钟 → 90s；2 小时 → 900s（上限）
    assertEquals(27f, short, 0.01f)
    assertEquals(90f, medium, 0.01f)
    assertEquals(900f, long, 0.01f)
  }

  @Test
  fun `short video has minimum full swipe`() {
    val tiny = HorizontalSeekMath.seekSeconds(1080f, screen, 60, 0.05f)
    assertEquals(25f, tiny, 0.01f)
  }

  @Test
  fun `distance mapping is convex - farther swipe has higher rate`() {
    val duration = 7200
    val q1 = HorizontalSeekMath.seekSeconds(270f, screen, duration, 0.05f)
    val q2 = HorizontalSeekMath.seekSeconds(540f, screen, duration, 0.05f)
    val q3 = HorizontalSeekMath.seekSeconds(810f, screen, duration, 0.05f)
    val full = HorizontalSeekMath.seekSeconds(1080f, screen, duration, 0.05f)
    // 每个 1/4 屏的增量递增：末段 > 中段 > 前段
    val d1 = q1
    val d2 = q2 - q1
    val d3 = q3 - q2
    val d4 = full - q3
    assertTrue("d2=$d2 should > d1=$d1", d2 > d1)
    assertTrue("d3=$d3 should > d2=$d2", d3 > d2)
    assertTrue("d4=$d4 should > d3=$d3", d4 > d3)
  }

  @Test
  fun `half swipe is less than half of full swipe`() {
    val duration = 600
    val half = HorizontalSeekMath.seekSeconds(540f, screen, duration, 0.05f)
    val full = HorizontalSeekMath.seekSeconds(1080f, screen, duration, 0.05f)
    assertTrue("half=$half should < full/2=${full / 2}", half < full / 2)
  }

  @Test
  fun `casual drag on a two hour movie stays within a minute`() {
    // 回归守卫（v4032）：旧凸曲线在 300px 上跳 196 秒，正是「随便拖一下就快进
    // 两三分钟」的来源。现在同样位移应落在半分钟附近。
    val casual = HorizontalSeekMath.seekSeconds(300f, screen, 7200, 0.05f)
    assertTrue("casual=$casual should be around 34s", casual in 25f..45f)
  }

  @Test
  fun `small drag stays fine enough to trim a few seconds`() {
    val nudge = HorizontalSeekMath.seekSeconds(100f, screen, 7200, 0.05f)
    assertTrue("nudge=$nudge should be under 8s", nudge < 8f)
  }

  @Test
  fun `sensitivity acts as multiplier`() {
    val base = HorizontalSeekMath.seekSeconds(540f, screen, 600, 0.05f)
    val high = HorizontalSeekMath.seekSeconds(540f, screen, 600, 0.1f)
    val low = HorizontalSeekMath.seekSeconds(540f, screen, 600, 0.025f)
    assertEquals(base * 2f, high, 0.01f)
    assertEquals(base * 0.5f, low, 0.01f)
  }

  @Test
  fun `sensitivity range spans zero point one to three times`() {
    // 设置页滑块的取值范围就是这两个常量，改它们会直接改变可调区间。
    assertEquals(0.1f, HorizontalSeekMath.sensitivityFactor(HorizontalSeekMath.MIN_SENSITIVITY), 0.01f)
    assertEquals(1f, HorizontalSeekMath.sensitivityFactor(HorizontalSeekMath.DEFAULT_SENSITIVITY), 0.01f)
    assertEquals(3f, HorizontalSeekMath.sensitivityFactor(HorizontalSeekMath.MAX_SENSITIVITY), 0.01f)
  }

  @Test
  fun `sign follows swipe direction`() {
    val right = HorizontalSeekMath.seekSeconds(400f, screen, 600, 0.05f)
    val left = HorizontalSeekMath.seekSeconds(-400f, screen, 600, 0.05f)
    assertTrue("right should be positive", right > 0)
    assertEquals(-right, left, 0.01f)
  }

  @Test
  fun `unknown duration falls back to legacy linear`() {
    val legacy = 400f * 0.05f
    assertEquals(
      legacy,
      HorizontalSeekMath.seekSeconds(400f, screen, 0, 0.05f),
      0.01f,
    )
    assertEquals(
      legacy,
      HorizontalSeekMath.seekSeconds(400f, 0, 600, 0.05f),
      0.01f,
    )
  }

  @Test
  fun `swipe beyond screen is clamped`() {
    val full = HorizontalSeekMath.seekSeconds(1080f, screen, 600, 0.05f)
    val over = HorizontalSeekMath.seekSeconds(2000f, screen, 600, 0.05f)
    assertEquals(full, over, 0.01f)
  }

  @Test
  fun `haptic ticks divide the screen by pixels not seconds`() {
    val ticks = HorizontalSeekMath.HAPTIC_TICKS_PER_SCREEN
    assertEquals(0, HorizontalSeekMath.hapticTickIndex(0f, screen))
    assertEquals(1, HorizontalSeekMath.hapticTickIndex(screen / ticks.toFloat(), screen))
    assertEquals(ticks, HorizontalSeekMath.hapticTickIndex(1080f, screen))
    // 超出屏幕不再增长；方向不影响格数（用来做「单向推进」判据）
    assertEquals(ticks, HorizontalSeekMath.hapticTickIndex(2400f, screen))
    assertEquals(ticks, HorizontalSeekMath.hapticTickIndex(-1080f, screen))
  }

  @Test
  fun `haptic ticks fire often enough in the fine zone`() {
    // 2 小时片：第一个 1/16 屏（67px）只跳十几秒，但轻震必须已经响过 ——
    // 旧实现按「秒」分档（90 秒一档），这里会是 0。
    assertTrue(HorizontalSeekMath.hapticTickIndex(68f, screen) >= 1)
  }

  // ── 目标值迟滞（v4033）──────────────────────────────────────────

  @Test
  fun `stabilize keeps target when raw stays inside the dead band`() {
    // 44.4 与 44.6 都在 44 ± 0.65 内 ⇒ 目标不动，不会在 44/45 之间跳
    assertEquals(44, HorizontalSeekMath.stabilizeSeekTarget(44.4f, 44))
    assertEquals(44, HorizontalSeekMath.stabilizeSeekTarget(44.6f, 44))
  }

  @Test
  fun `stabilize moves once the dead band is crossed`() {
    assertEquals(45, HorizontalSeekMath.stabilizeSeekTarget(44.7f, 44))
    assertEquals(43, HorizontalSeekMath.stabilizeSeekTarget(43.3f, 44))
  }

  @Test
  fun `smooth plus hysteresis suppresses resting tremor at a rounding boundary`() {
    // 最坏情况：手指停在 44/45 的四舍五入边界（44.5）上左右抖 ±0.2 秒。
    // 只有迟滞时两边阈值都会被碰到（44.7 → 45，44.3 → 44），必须靠平滑先收敛。
    var smoothed = 44f
    var committed = 44
    val tremor = FloatArray(12) { if (it % 2 == 0) 44.3f else 44.7f }
    val seen = mutableListOf<Int>()
    tremor.forEach {
      smoothed = HorizontalSeekMath.smoothTarget(it, smoothed)
      committed = HorizontalSeekMath.stabilizeSeekTarget(smoothed, committed)
      seen.add(committed)
    }
    assertEquals("must stay put, got $seen", 44, committed)
  }

  @Test
  fun `intentional drag still crosses the grid`() {
    // 平滑不能把正常调节拖死：持续推到 47.5 秒，必须落到 47。
    var smoothed = 44f
    var committed = 44
    var raw = 44f
    repeat(35) {
      raw += 0.1f
      smoothed = HorizontalSeekMath.smoothTarget(raw, smoothed)
      committed = HorizontalSeekMath.stabilizeSeekTarget(smoothed, committed)
    }
    assertTrue("committed=$committed should reach 47", committed >= 47)
  }

  @Test
  fun `stabilize ignores non finite input`() {
    assertEquals(44, HorizontalSeekMath.stabilizeSeekTarget(Float.NaN, 44))
    assertEquals(44, HorizontalSeekMath.stabilizeSeekTarget(Float.POSITIVE_INFINITY, 44))
  }
}
