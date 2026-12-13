package app.marlboroadvance.mpvex.ui.player

import app.marlboroadvance.mpvex.ui.player.feed.FeedEndGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FeedEndGuard] 的口径测试。
 *
 * 要守住两件事：
 * 1. 「拖到片尾」永远不许当播完（否则横滑调进度会直接把下一条翻出来）；
 * 2. 「真的看过去的片尾」必须照常自动切（别把功能一起闸掉）。
 */
class FeedEndGuardTest {

  /** 从 [from] 起按 [step] 连喂 [count] 拍位置，返回最后一拍之后的下一个位置 */
  private fun FeedEndGuard.feed(from: Long, count: Int, step: Long = 250L): Long {
    var pos = from
    repeat(count) {
      observe(pos)
      pos += step
    }
    return pos
  }

  @Test
  fun `正常播放攒够时长后放行`() {
    val guard = FeedEndGuard()
    guard.feed(0L, 4) // 0,250,500,750 —— 增量 750ms，还差一点
    assertFalse(guard.allowsEnd())
    guard.feed(750L, 3) // 750,1000,1250 —— 再攒 750ms，累计 1500ms
    assertTrue(guard.allowsEnd())
  }

  @Test
  fun `拖到片尾不放行`() {
    val guard = FeedEndGuard()
    guard.feed(0L, 4)
    assertFalse(guard.allowsEnd())

    guard.onSeek(parkedAtEnd = true) // 横滑预览 / 松手都会走到这里
    guard.feed(119_000L, 8, step = 0L) // 停在片尾最后一帧，位置不再推进

    assertFalse("拖到片尾不算播完", guard.allowsEnd())
  }

  @Test
  fun `落点在片尾区间时即使真播了几秒也不放行`() {
    // mpv 按关键帧落地：拖到片尾会停在最后一个小 GOP 的开头，后面确实会再播几秒，
    // 只靠「走过的路程」挡不住，得让这一轮整个判死。
    val guard = FeedEndGuard()
    guard.onSeek(parkedAtEnd = true)
    guard.feed(117_000L, 10) // 真播 2.25 秒
    assertFalse(guard.allowsEnd())
  }

  @Test
  fun `拖回中间再看完仍然放行`() {
    val guard = FeedEndGuard()
    guard.onSeek(parkedAtEnd = true)
    guard.onSeek(parkedAtEnd = false) // 用户又拖回中间：标记被新的一次跳转清掉
    guard.feed(20_000L, 6)
    assertTrue(guard.allowsEnd())
  }

  @Test
  fun `跳到片尾前两秒并真的看完仍然放行`() {
    val guard = FeedEndGuard()
    guard.onSeek()
    guard.feed(117_000L, 6) // 5 拍真实推进 = 1250ms
    assertTrue(guard.allowsEnd())
  }

  @Test
  fun `位置回退清零`() {
    val guard = FeedEndGuard()
    guard.feed(10_000L, 6)
    assertTrue(guard.allowsEnd())

    guard.feed(0L, 2) // 回到开头（滑回已播完的那条）
    assertFalse(guard.allowsEnd())
  }

  @Test
  fun `暂停期间不清零也不累积`() {
    val guard = FeedEndGuard()
    guard.feed(0L, 4) // 750ms
    guard.feed(750L, 4, step = 0L) // 位置不动 = 暂停
    assertFalse(guard.allowsEnd())

    guard.feed(750L, 2) // 继续播
    assertTrue(guard.allowsEnd())
  }

  @Test
  fun `漏报的跳变按跳转处理`() {
    val guard = FeedEndGuard()
    guard.feed(0L, 6)
    assertTrue(guard.allowsEnd())

    // 没经过 onSeek，一拍跳了 80 秒：超过单拍上限，按「被搬过去」处理
    guard.observe(80_000L)
    assertFalse(guard.allowsEnd())
  }

  @Test
  fun `换页重置`() {
    val guard = FeedEndGuard()
    guard.feed(0L, 6)
    assertTrue(guard.allowsEnd())

    guard.reset()
    guard.observe(0L)
    assertFalse(guard.allowsEnd())
  }

  @Test
  fun `片尾区间按时长折算`() {
    // 120 秒的片子：最后 1 秒
    assertTrue(FeedEndGuard.isInEndZone(119_500L, 120_000L))
    assertFalse(FeedEndGuard.isInEndZone(118_000L, 120_000L))
    // 4 秒的短片：最后 400ms（否则一秒就吃掉四分之一）
    assertTrue(FeedEndGuard.isInEndZone(3_700L, 4_000L))
    assertFalse(FeedEndGuard.isInEndZone(3_000L, 4_000L))
    // 时长未知：不判
    assertFalse(FeedEndGuard.isInEndZone(0L, 0L))
  }
}
