package app.marlboroadvance.mpvex.ui.player

import app.marlboroadvance.mpvex.ui.player.engine.PlayerLib
import kotlin.math.abs
import kotlin.math.max

/**
 * mpv 内核的网速采样器。
 *
 * 格式化与平滑在 [NetworkSpeedMath] 那个文件里（纯算术，可脱离 Android 单测）。
 *
 * ## 读数为什么必须这样算
 *
 * `cache-speed` 是 mpv 自己给的「缓存与下层（网络）之间的 I/O 读取速度」，语义是对的，
 * 但它只反映**当前是否还在读**：本工程把缓存预算开到 `demuxer-max-bytes` 数百 MB，
 * 起播几十秒后就填满，此后 mpv 只在播放消耗掉一点时补一点 —— 于是这个读数会长期
 * 停在「视频码率」量级（1~2 MB/s），甚至整秒为 0。用户拿它对比自己的 10 MB/s 带宽，
 * 自然觉得「完全不对」。
 *
 * 所以这里的口径是：**显示最近一次实测到的下载速度**，而不是「这一秒读了多少」：
 *
 * 1. 主数据源仍是 `cache-speed`（mpv 内部的 1 秒窗口均值，最准）；
 * 2. 同时用「缓存末端推进的秒数 × 每秒字节数」独立算一条：`demuxer-cache-time` 是
 *    **绝对**缓存终点，它推进多少秒，就说明从网络新进来了多少媒体内容 —— 这是用户
 *    直觉里的「根据已缓存数据推算」，也不受 mpv 那个属性刷新时序的影响，两条取大值；
 * 3. 两条都是 0 时先看缓冲：`demuxer-cache-duration`（播放头之后已缓存秒数）够长，
 *    说明是「不需要下载」而不是「下载不到」，**保持上一次读数**；只有缓冲见底才是真的 0。
 *
 * ## 两条各自容易踩的坑
 *
 * - `cache-speed` 在缓存满了之后可能长时间停在 0（mpv 只在实际有 I/O 时才刷新它），
 *   不能拿它单独作判据，否则读数跟着变成 0；
 * - 按缓存推进换算要用「媒体每秒多少字节」（`file-size / duration`）。用播放头差值不行：
 *   缓存末端是绝对的，播放头往前走并不会让末端变小。
 *
 * seek 会同时打乱两者（末端可能后退、位置可能跳走），所以位置或末端跳变的那一拍
 * 直接作废、重建基线，不参与计算。
 */
object MpvNetSpeedSampler {
  /** 位置跳动超过这么多秒 ⇒ 认定是 seek，本拍作废 */
  private const val SEEK_JUMP_SEC = 3.0

  /** 缓存末端比上一拍还后退超过这么多秒 ⇒ 同上（seek / 换源重建） */
  private const val CACHE_END_REGRESS_SEC = 1.0

  /** 播放头之后缓存超过这么多秒 ⇒ 认为「不需要下载」，读数保持不变 */
  private const val HOLD_AHEAD_SEC = 5.0

  /** 上限：超过 2 GB/s 的读数只可能是估算链路上出了错，不当真 */
  private const val MAX_PLAUSIBLE_BYTES_PER_SEC = 2.0 * 1024.0 * 1024.0 * 1024.0

  private var lastCacheEndSec = Double.NaN
  private var lastPositionSec = Double.NaN
  private var lastSampleAtMs = 0L
  private var cachedMediaBytesPerSec: Double? = null
  private val smoother = NetworkSpeedSmoother()

  /**
   * 采样一次。返回字节/秒；null 表示「当前不适用」（内核不是 mpv / 流不是网络流），
   * 调用方据此隐藏指示器。
   */
  fun sample(
    isMpv: Boolean,
    isPaused: Boolean,
  ): Long? {
    if (!isMpv) return null

    // 只对网络流显示：本地文件 / 本地内容 Uri 上这个指示器没有意义，恒隐藏。
    // `stream-open-filename` 是 mpv 实际打开的原始地址（Emby 直连、strm 解析后都是它）。
    if (!isNetworkStream()) return null

    // 暂停：直接归零并清基线，避免恢复播放的第一秒把暂停期间攒下的读取量算成瞬时速度
    if (isPaused) {
      reset()
      return 0L
    }

    val now = android.os.SystemClock.elapsedRealtime()
    val position = doubleProp("time-pos")
    val cacheEnd = doubleProp("demuxer-cache-time")
    val ahead = doubleProp("demuxer-cache-duration")

    if (isDiscontinuity(position, cacheEnd)) {
      rebase(now, position, cacheEnd)
      return smoother.hold()
    }

    val dtMs = if (lastSampleAtMs == 0L) 0L else now - lastSampleAtMs
    val direct = PlayerLib.getPropertyInt("cache-speed")?.toLong()?.takeIf { it > 0 }
    val byProgress = estimateFromCacheProgress(cacheEnd, dtMs)
    rebase(now, position, cacheEnd)

    val raw = max(direct ?: 0L, byProgress ?: 0L)
    if (raw > 0L) return smoother.smooth(raw)

    // 这一拍没读到数据：缓冲够厚说明是「缓存已满、mpv 主动停手」，保持读数；
    // 缓冲见底才是真的断流，才归零。
    return if ((ahead ?: 0.0) >= HOLD_AHEAD_SEC) smoother.hold() else smoother.smooth(0)
  }

  /** 换片时调用：清掉上一条流的采样基线与平滑历史 */
  fun reset() {
    lastCacheEndSec = Double.NaN
    lastPositionSec = Double.NaN
    lastSampleAtMs = 0L
    cachedMediaBytesPerSec = null
    smoother.reset()
  }

  private fun rebase(
    nowMs: Long,
    position: Double?,
    cacheEnd: Double?,
  ) {
    lastSampleAtMs = nowMs
    if (position != null) lastPositionSec = position
    if (cacheEnd != null) lastCacheEndSec = cacheEnd
  }

  private fun isDiscontinuity(
    position: Double?,
    cacheEnd: Double?,
  ): Boolean {
    if (position != null && lastPositionSec.isFinite() && abs(position - lastPositionSec) > SEEK_JUMP_SEC) {
      return true
    }
    return cacheEnd != null && lastCacheEndSec.isFinite() &&
      cacheEnd < lastCacheEndSec - CACHE_END_REGRESS_SEC
  }

  /**
   * 用「缓存末端推进了多少秒」换算下载速率。
   *
   * `cache-end` 是绝对的媒体时间轴位置，播放头前进不会让它变小；只有真的从网络读到
   * 新内容它才前进。所以 `Δ cache-end × 媒体每秒字节数` 就是这段时间真正进来的字节。
   */
  private fun estimateFromCacheProgress(
    cacheEnd: Double?,
    dtMs: Long,
  ): Long? {
    if (cacheEnd == null || dtMs <= 0L) return null
    val previous = lastCacheEndSec
    if (!previous.isFinite()) return null

    val advancedSec = cacheEnd - previous
    if (advancedSec <= 0.0) return null

    val bytesPerSec = mediaBytesPerSec() ?: return null
    val bytes = advancedSec * bytesPerSec
    val rate = bytes * 1000.0 / dtMs
    // 明显不合理的值（seek 残留 / duration 还没就绪）直接丢掉，宁可这一拍不更新
    if (!rate.isFinite() || rate <= 0.0 || rate > MAX_PLAUSIBLE_BYTES_PER_SEC) return null
    return rate.toLong()
  }

  /**
   * 媒体本身每秒占多少字节：`file-size / duration`。
   *
   * 两个属性都由 mpv 从容器 / HTTP `Content-Length` 得到，Emby 直连与 strm 解析后都有。
   * 缺一个就返回 null（这一拍退回只信 `cache-speed`），不做「按码率猜」那类估算。
   *
   * 同一部片里这两个值不会变，算出来就留着 —— 每秒已经在打五六次 JNI 了，
   * 没必要再多打两次（`duration` 未就绪时这两个属性会一直是 0）。
   */
  private fun mediaBytesPerSec(): Double? {
    cachedMediaBytesPerSec?.let { return it }
    val size = doubleProp("file-size") ?: return null
    val duration = doubleProp("duration") ?: return null
    if (size <= 0.0 || duration <= 1.0) return null
    return (size / duration).also { cachedMediaBytesPerSec = it }
  }

  private fun isNetworkStream(): Boolean {
    val path =
      PlayerLib.getPropertyString("stream-open-filename")
        ?: PlayerLib.getPropertyString("path")
    if (path.isNullOrBlank()) return true
    return path.startsWith("http://", ignoreCase = true) ||
      path.startsWith("https://", ignoreCase = true)
  }

  private fun doubleProp(name: String): Double? =
    runCatching { PlayerLib.getPropertyDouble(name) }.getOrNull()?.takeIf { it.isFinite() }
}
