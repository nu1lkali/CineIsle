package app.marlboroadvance.mpvex.ui.player

import app.marlboroadvance.mpvex.ui.player.engine.PlayerLib

/**
 * 一条「已缓存」的区间（秒）。**闭区间**，左端小于右端，否则无意义。
 *
 * 用 `LongRange` 会引入「步长」这层无关语义，而且可空/空集合表达不了，
 * 所以单开一个数据类。
 */
data class CacheRange(val start: Float, val end: Float) {
  val length: Float get() = end - start
}

/**
 * mpv 已经在本地拿到的、可直接播放的时间区间（秒）。
 *
 * 这个数据只服务一件事：**在进度条上把「已缓存的部分」画出来**，让用户知道
 * 「现在往回拖 / 往前拖多少是不用等网络的」。它不参与任何播放决策。
 *
 * 读的是 `demuxer-cache-state` 的 `seekable-ranges` —— 这是 mpv 官方给出的
 * 「当前 demuxer 缓存里可寻址的时间段」列表，含回看缓冲（`demuxer-max-back-bytes`）
 * 与向前预读两部分，正是用户直觉里的「缓存」。
 *
 * ⭐ v4015：`seekable-ranges` **不是每条流都有**（未开 `demuxer-seekable-cache`、
 * 只读开头段、部分构建干脆不返回这个 key）。只看它会导致缓存色时有时无，
 * 所以补了 `cache-start`..`cache-end` 的兜底 —— 后者是 mpv 在所有流上都给的两端。
 */
object MpvCacheProgressSampler {
  /** 区间少于这个长度就丢掉：碎成一堆几百毫秒的色块只会让进度条显脏。 */
  private const val MIN_RANGE_SECONDS = 0.15f

  /** 返回给进度条的区间列表（按 start 升序、互不重叠）；不适用时返回空列表。 */
  fun sample(
    isMpv: Boolean,
    fallbackEndSeconds: Float = 0f,
  ): List<CacheRange> {
    if (!isMpv) return emptyList()
    val node = runCatching { PlayerLib.getPropertyNode("demuxer-cache-state") }.getOrNull()
      ?: return emptyList()
    val map = runCatching { node.asMap() }.getOrNull() ?: return emptyList()
    val ranges = runCatching { map["seekable-ranges"]?.asArray() }.getOrNull()
    if (ranges == null || ranges.isEmpty()) {
      // ⭐ 兜底（v4015）：`seekable-ranges` 并不是每条流都有 —— 未开
      // `demuxer-seekable-cache` 的流、只读的开头段、以及部分构建上这个 key 干脆缺席，
      // 都拿不到它。此时不能直接返回空：那样「缓存色」在同一部片子上会**时有时无**，
      // 用户只会觉得这个功能坏了。
      // 退回 mpv 的通用语义：demuxer 缓存从 `cache-start` 一直铺到 `cache-end`
      // （含向前的预读 + 已走过的部分），把它画成一条区间足够表达「哪里已有数据」。
      return fallbackFromCacheEnd(map, fallbackEndSeconds)
    }

    val parsed = ArrayList<CacheRange>(ranges.size)
    for (entry in ranges) {
      val item = runCatching { entry.asMap() }.getOrNull() ?: continue
      val start = runCatching { item["start"]?.asDouble() }.getOrNull() ?: continue
      val end = runCatching { item["end"]?.asDouble() }.getOrNull() ?: continue
      if (!start.isFinite() || !end.isFinite()) continue
      val s = start.toFloat()
      val e = end.toFloat()
      // 上界校验：单位是**秒**（与 `time-pos` 同源）。这里只挡明显是垃圾的值
      // （负数 / 颠倒 / 短得画不出来），不做单位换算 —— 猜错的换算比丢掉一条
      // 区间更糟：会把整条进度条涂满，用户读到的是「全都缓存好了」。
      if (s < 0f || e <= s || e - s < MIN_RANGE_SECONDS) continue
      parsed.add(CacheRange(s, e))
    }
    // ⚠️ `seekable-ranges` 里所有条目都被判成垃圾时（单位对不上 / 全是零长），
    // 同样要退回 cache-start..cache-end，不能直接给空 —— 否则就是「有时有有时没有」。
    if (parsed.isEmpty()) return fallbackFromCacheEnd(map, fallbackEndSeconds)

    // 排序 + 合并相接/重叠的区间（mpv 有时会给出首尾相接的两段）
    parsed.sortBy { it.start }
    val merged = ArrayList<CacheRange>(parsed.size)
    var curStart = parsed[0].start
    var curEnd = parsed[0].end
    for (i in 1 until parsed.size) {
      val r = parsed[i]
      if (r.start <= curEnd + 0.05f) {
        if (r.end > curEnd) curEnd = r.end
      } else {
        merged.add(CacheRange(curStart, curEnd))
        curStart = r.start
        curEnd = r.end
      }
    }
    merged.add(CacheRange(curStart, curEnd))
    return merged
  }

  /**
   * `seekable-ranges` 不可用时的兜底：用 `cache-start`..`cache-end` 当一条区间。
   *
   * mpv 的 `demuxer-cache-state` 里 `cache-end` 是「已缓冲到的时间点」，
   * `cache-start` 是「缓冲区最左端」；两者缺任何一个就无从判断，返回空。
   *
   * @param fallbackEndSeconds 两个 key 都拿不到时，退化成「已播到哪就算缓存到哪」
   *   —— 对「边下边播」的流这是保守但正确的说法：播过的必然已经在本地。
   */
  private fun fallbackFromCacheEnd(
    map: Map<String, `is`.xyz.mpv.MPVNode>,
    fallbackEndSeconds: Float,
  ): List<CacheRange> {
    val start = runCatching { map["cache-start"]?.asDouble() }.getOrNull()
    val end = runCatching { map["cache-end"]?.asDouble() }.getOrNull()
    if (start != null && end != null && start.isFinite() && end.isFinite() && end > start) {
      return listOf(CacheRange(start.toFloat().coerceAtLeast(0f), end.toFloat()))
    }
    if (fallbackEndSeconds > MIN_RANGE_SECONDS) {
      return listOf(CacheRange(0f, fallbackEndSeconds))
    }
    return emptyList()
  }
}
