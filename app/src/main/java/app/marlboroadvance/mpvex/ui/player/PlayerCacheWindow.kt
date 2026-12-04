package app.marlboroadvance.mpvex.ui.player

import app.marlboroadvance.mpvex.ui.player.engine.EngineKind
import app.marlboroadvance.mpvex.ui.player.engine.PlayerLib
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min

/**
 * 已缓存区间（秒）：进度条上「这一段数据已经在本地了」的那一段。
 *
 * @property startSec 区间起点，恒等于当前播放头 —— 只表达「播放头之后缓存到哪」，
 *   不表达回看缓冲，所以不会出现「播放头前面也涂了缓存色」这种自相矛盾。
 * @property endSec   区间终点，即现在拖到这里不用回源。
 */
data class CachedWindow(
  val startSec: Float,
  val endSec: Float,
)

/**
 * 从 mpv 读「已经缓存到第几秒」。
 *
 * ## 为什么起点固定是播放头
 *
 * v4021 的第一版想画「整段已缓存」（起点由 `bof-cached` / `seekable-ranges` 推），
 * 结果真机上一段都没出现过。缩小范围后确认两件事：
 *
 * 1. mpv v0.41 的 `demuxer-cache-state` 里**没有 `cache-start`**（拿 .so 反查过），
 *    起点只能靠推断，而推断链上任何一环拿不到就整段不画；
 * 2. 用户真正关心的信息只有一句「后面缓存到哪了」。
 *
 * 所以砍掉起点推断：起点 = `time-pos`，终点 = 缓存末端。少一点信息，但不会再猜错、
 * 也不会因为某个字段缺席就把整条带子吞掉。
 *
 * ## 数据源（按可靠性排序，任一条通就够）
 *
 * 1. `demuxer-cache-state` node 的 `cache-end`（double，绝对秒）—— 最准。
 *    拿到 node 后直接走 `asMap()/asDouble()`，**不再过 JSON 序列化**：那条链路一旦
 *    出问题就是静默 null，排查成本极高。
 * 2. `demuxer-cache-duration`（double，播放头之后已缓存的秒数）—— 标量属性，
 *    与 `cache-speed` 同一条读取路径，用 `getPropertyDouble` 直接读。
 *    node 那条挂了它就是兜底：终点 = 播放头 + 该值。
 *
 * 两条都拿不到才不画。
 */
object PlayerCacheWindow {
  /** 缓存段至少要领先播放头这么多秒才画，避免播放头附近 0.1 秒的毛刺画出半条假色块 */
  private const val MIN_AHEAD_SEC = 0.3

  /** 两次「探针日志」的最小间隔：只在拿不到数据时写，用来定位到底是哪一环断了 */
  private const val PROBE_INTERVAL_MS = 15_000L

  private val _window = MutableStateFlow<CachedWindow?>(null)

  /** 当前已缓存区间；`null` = 不适用（本地文件 / 内核未就绪 / 还没开始缓冲） */
  val window: StateFlow<CachedWindow?> = _window.asStateFlow()

  private var lastProbeAt = 0L
  private var lastProbeReason = ""

  /**
   * 采样一次。只能在后台线程调（一次采样要打三四次 JNI，会抢播放线程锁）。
   */
  fun sample() {
    if (PlayerLib.kind != EngineKind.MPV) {
      publish(null)
      return
    }
    if (!isNetworkStream()) {
      publish(null)
      return
    }
    val position =
      runCatching { PlayerLib.getPropertyDouble("time-pos") }.getOrNull()?.takeIf { it.isFinite() }
        ?: return publish(null)

    val nodeEnd = cacheEndFromNode()
    val legacyEnd = if (nodeEnd == null) cacheEndFromLegacy() else null
    // 绝对终点只接受「确实在播放头之后」的值：拿到的若是别的语义（比如偏移量），
    // 直接丢掉、退到下面那条兜底，而不是照着画一条错的。
    val absoluteEnd = listOfNotNull(nodeEnd, legacyEnd).firstOrNull { it > position }
    val aheadSec = if (absoluteEnd == null) cacheAheadSec() else null
    val end = absoluteEnd ?: aheadSec?.let { position + it }

    if (end == null) {
      probe("no-source", position, null, null)
      publish(null)
      return
    }
    if (end <= position + MIN_AHEAD_SEC) {
      probe("not-ahead", position, nodeEnd, aheadSec)
      publish(null)
      return
    }
    val start = min(position, end).coerceAtLeast(0.0)
    publish(CachedWindow(start.toFloat(), max(position, end).toFloat()))
  }

  /** 换片时调用：上一条的缓存区间不能留给下一条 */
  fun reset() {
    _window.value = null
    lastProbeAt = 0L
    lastProbeReason = ""
  }

  private fun cacheEndFromNode(): Double? {
    val map =
      runCatching {
        PlayerLib.getPropertyNode("demuxer-cache-state")?.asMap()
      }.getOrNull() ?: return null
    val value =
      runCatching { map["cache-end"]?.asDouble() }.getOrNull() ?: return null
    // 0 / NaN 都当成「没有」：刚 loadfile 时 node 是空壳，别把 0 当成终点
    return value.takeIf { it.isFinite() && it > 0.0 }
  }

  private fun cacheAheadSec(): Double? {
    val value =
      runCatching { PlayerLib.getPropertyDouble("demuxer-cache-duration") }.getOrNull()
        ?: return null
    return value.takeIf { it.isFinite() && it > 0.0 }
  }

  /**
   * `demuxer-cache-time`：老名字，语义与 node 里的 `cache-end` 相同（缓存末端的绝对秒）。
   *
   * 留作第二种「绝对终点」来源 —— 它和 `cache-speed` 一样是标量属性，不依赖 node
   * 反序列化，所以 node 那条断了它还能顶上。
   */
  private fun cacheEndFromLegacy(): Double? {
    val value =
      runCatching { PlayerLib.getPropertyDouble("demuxer-cache-time") }.getOrNull()
        ?: return null
    return value.takeIf { it.isFinite() && it > 0.0 }
  }

  private fun publish(value: CachedWindow?) {
    // 抖动去重：变化不到 0.15 秒就不发，免得每次采样都触发一次进度条重组
    val old = _window.value
    if (old === value) return
    if (old != null && value != null &&
      kotlin.math.abs(old.startSec - value.startSec) < 0.15f &&
      kotlin.math.abs(old.endSec - value.endSec) < 0.15f
    ) {
      return
    }
    _window.value = value
  }

  /**
   * 探针：数据取不到时落一行诊断（同一条原因 15 秒内只写一次）。
   *
   * 这条带子是**纯显示**，坏了在界面上只表现为「没有颜色」，从外部完全看不出断在哪。
   * 一次播放最多十来行，比让用户反复装包猜便宜得多。走 `log`，只在详细日志开着时落盘。
   */
  private fun probe(
    reason: String,
    position: Double,
    nodeEnd: Double?,
    aheadSec: Double?,
  ) {
    val now = android.os.SystemClock.elapsedRealtime()
    if (reason == lastProbeReason && now - lastProbeAt < PROBE_INTERVAL_MS) return
    lastProbeReason = reason
    lastProbeAt = now
    PlayerDiagLog.log(
      "cachewin",
      "reason=$reason pos=${"%.1f".format(position)} " +
        "node-end=${nodeEnd?.let { "%.1f".format(it) } ?: "-"} " +
        "ahead=${aheadSec?.let { "%.1f".format(it) } ?: "-"}",
    )
  }

  /**
   * 只对网络流画缓存段。
   *
   * 本地文件上 `demuxer-cache-state` 同样有值（`cache=yes` 时 demux 队列照样存在），
   * 而按本工程现在的缓冲预算，本地文件会很快把整片缓进内存 —— 画出来几乎是整条进度条，
   * 误导性比信息量大。
   *
   * ⚠️ **读不到路径时放行**（fail-open）：路径属性拿不到只说明「现在还不确定」，
   * 不能因此把这个纯显示功能整个关掉。真正的本地文件路径是 `/storage/...` 这种，
   * 会被下面的判断正确挡掉。
   */
  private fun isNetworkStream(): Boolean {
    val path =
      PlayerLib.getPropertyString("stream-open-filename")
        ?: PlayerLib.getPropertyString("path")
    if (path.isNullOrBlank()) return true
    return path.startsWith("http://", ignoreCase = true) ||
      path.startsWith("https://", ignoreCase = true)
  }
}
