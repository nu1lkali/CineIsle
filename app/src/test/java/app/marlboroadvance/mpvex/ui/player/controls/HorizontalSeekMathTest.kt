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
  fun `sensitivity acts as multiplier`() {
    val base = HorizontalSeekMath.seekSeconds(540f, screen, 600, 0.05f)
    val high = HorizontalSeekMath.seekSeconds(540f, screen, 600, 0.1f)
    val low = HorizontalSeekMath.seekSeconds(540f, screen, 600, 0.025f)
    assertEquals(base * 2f, high, 0.01f)
    assertEquals(base * 0.5f, low, 0.01f)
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
  fun `haptic interval scales with duration and has floor`() {
    assertEquals(2, HorizontalSeekMath.hapticIntervalSec(60)) // 短片 → 下限 2s
    assertEquals(9, HorizontalSeekMath.hapticIntervalSec(600)) // 90s / 10
    assertEquals(90, HorizontalSeekMath.hapticIntervalSec(7200)) // 900s / 10
    assertEquals(2, HorizontalSeekMath.hapticIntervalSec(0)) // 未知时长 → 下限
  }
}
