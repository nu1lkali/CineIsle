package app.marlboroadvance.mpvex.ui.player

import kotlin.math.max

/**
 * 网速显示里「不依赖 mpv / Android」的那一半：格式化与平滑。
 *
 * 单独成文件是有意的：采样器要读 mpv 属性（`PlayerLib`，Android 侧），而这两段是纯算术，
 * 放进同一个文件就没法脱离 Gradle 单独编译跑单测（本机 `compileStandardDebugUnitTestKotlin`
 * 会卡死，见 MEMORY.md）。拆分后 `NetworkSpeedSmootherTest` 能直接编译这两个类运行。
 */

/**
 * 把字节/秒格式化成「1.2 MB/s / 850 KB/s / 964 B/s」这类单位自适应的文案。
 *
 * 与 GSY 自带的 `getNetSpeedText()` 保持同一口径（KB 一位小数、MB 两位小数），
 * 但独立实现：mpv 侧拿不到 GSY 的 Converter，两边共用这一个函数显示才一致。
 */
fun formatNetworkSpeed(bytesPerSec: Long): String {
  if (bytesPerSec < 0) return "0 KB/s"
  val kb = 1024L
  val mb = kb * 1024
  val gb = mb * 1024
  return when {
    bytesPerSec < kb -> "$bytesPerSec B/s"
    bytesPerSec < mb -> String.format(java.util.Locale.US, "%.1f KB/s", bytesPerSec.toDouble() / kb)
    bytesPerSec < gb -> String.format(java.util.Locale.US, "%.2f MB/s", bytesPerSec.toDouble() / mb)
    else -> String.format(java.util.Locale.US, "%.2f GB/s", bytesPerSec.toDouble() / gb)
  }
}

/**
 * 瞬时速度的平滑器。
 *
 * 底层采样（mpv 的 `cache-speed`、按缓存推进算出来的速率）都是「一个窗口内的均值」，
 * 网络稍有抖动就会在 0 和峰值之间跳，直接显示会一秒一个数。两层处理：
 *
 * 1. **中位数去尖峰**：取最近 3 个采样里的中位数。单拍毛刺被前后两个正常值夹掉，
 *    而**持续**的高速率在第 3 拍就会被完整采纳；
 * 2. **非对称指数平均**：涨得快（α=0.6，两拍内跟上真实速率）、落得慢（α=0.3）。
 *
 * ⚠️ 这里**不能**用「超过当前均值 N 倍就削平」的钳制。上一版就是这么写的
 * （`sample > ema * 4 + 2MB` 时按 `ema * 2` 参与计算），而本应用起播时缓存是空的、
 * 速率会从几百 KB/s 直接跃到 10 MB/s 量级 —— 那条规则对真实跃升等于「每拍最多翻一倍」，
 * 读数于是越追越远、长期停在几百 KB/s，正是用户报的现象。见 `NetworkSpeedSmootherTest`。
 */
class NetworkSpeedSmoother {
  private var ema = 0.0
  private var hasValue = false
  private val window = ArrayDeque<Long>()

  /** 喂入一个瞬时采样（字节/秒），返回应显示的平滑值 */
  fun smooth(sampleBytesPerSec: Long): Long {
    val sample = max(0L, sampleBytesPerSec)
    window.addLast(sample)
    while (window.size > WINDOW_SIZE) window.removeFirst()
    val median = window.sorted()[window.size / 2]

    ema =
      if (!hasValue) {
        hasValue = true
        median.toDouble()
      } else {
        val alpha = if (median > ema) ALPHA_UP else ALPHA_DOWN
        ema + (median - ema) * alpha
      }
    return ema.toLong()
  }

  /**
   * 保持当前显示值不变。
   *
   * 用于「这一拍没有新数据，但属于正常情况」—— 比如缓存已经满了，mpv 本来就不会再去
   * 网络上读数据。此时把 0 喂进来会把显示拉成 0，用户看到的就是「网速只有几百 KB」。
   */
  fun hold(): Long = if (hasValue) ema.toLong() else 0L

  /** 换片 / 暂停时重置：上一条的残留速度不应带进下一条 */
  fun reset() {
    ema = 0.0
    hasValue = false
    window.clear()
  }

  companion object {
    private const val WINDOW_SIZE = 3
    private const val ALPHA_UP = 0.6
    private const val ALPHA_DOWN = 0.3
  }
}
