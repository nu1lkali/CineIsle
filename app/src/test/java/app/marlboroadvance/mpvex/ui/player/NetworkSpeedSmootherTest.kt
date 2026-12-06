package app.marlboroadvance.mpvex.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 网速平滑器的回归测试。
 *
 * 这些用例守的是 v4040 修掉的那个真机 bug：起播时速率从几百 KB/s 跃到 10 MB/s，
 * 旧实现里「超过均值 4 倍 + 2MB/s 就按均值 ×2 参与计算」的钳制让读数每拍最多翻一倍，
 * 于是长期停在几百 KB/s。以后谁再想加「削峰」逻辑，先把这里跑绿。
 */
class NetworkSpeedSmootherTest {
  private val kb = 1024.0
  private val mb = 1024.0 * 1024.0

  private fun samples(n: Int, bytesPerSec: Long) = List(n) { bytesPerSec }

  private fun feed(
    smoother: NetworkSpeedSmoother,
    values: List<Long>,
  ): Long {
    var last = 0L
    values.forEach { last = smoother.smooth(it) }
    return last
  }

  @Test
  fun `起播跃升必须在三拍内追上真实速率`() {
    val smoother = NetworkSpeedSmoother()
    // 第 1 拍是刚 loadfile 时的零碎读取，之后才是满速下载
    feed(smoother, listOf(200_000L))
    val value = feed(smoother, samples(3, (10 * mb).toLong()))

    assertTrue(
      "三拍后应达到 8 MB/s 以上，实际 ${value / mb} MB/s",
      value >= (8 * mb).toLong(),
    )
  }

  @Test
  fun `单拍毛刺被中位数夹掉`() {
    val smoother = NetworkSpeedSmoother()
    feed(smoother, samples(3, (5 * mb).toLong()))
    val afterSpike = smoother.smooth((50 * mb).toLong())

    assertTrue(
      "单拍 50 MB/s 不应把显示拉到 10 MB/s 以上，实际 ${afterSpike / mb} MB/s",
      afterSpike <= (10 * mb).toLong(),
    )
  }

  @Test
  fun `持续高速即使后面没有采样也应保持读数`() {
    val smoother = NetworkSpeedSmoother()
    val value = feed(smoother, samples(4, (10 * mb).toLong()))

    repeat(10) {
      assertEquals("缓存满时不应自己往下掉", value, smoother.hold())
    }
  }

  @Test
  fun `缓冲见底时读数要落下来`() {
    val smoother = NetworkSpeedSmoother()
    feed(smoother, samples(4, (10 * mb).toLong()))
    val drained = feed(smoother, samples(10, 0L))

    assertTrue("持续读不到数据后应低于 1 MB/s，实际 $drained B/s", drained < mb.toLong())
  }

  @Test
  fun `reset 之后 hold 归零且重新从头平滑`() {
    val smoother = NetworkSpeedSmoother()
    feed(smoother, samples(3, (8 * mb).toLong()))
    smoother.reset()

    assertEquals(0L, smoother.hold())

    // 重置后第一拍直接采用采样值，不再受历史拖累
    assertEquals((3 * mb).toLong(), smoother.smooth((3 * mb).toLong()))
  }

  @Test
  fun `格式化按单位自适应`() {
    assertEquals("512 B/s", formatNetworkSpeed(512))
    assertEquals("1.5 KB/s", formatNetworkSpeed((1.5 * kb).toLong()))
    assertEquals("2.50 MB/s", formatNetworkSpeed((2.5 * mb).toLong()))
    assertEquals("0 KB/s", formatNetworkSpeed(-1))
  }
}
