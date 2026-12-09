package app.marlboroadvance.mpvex.ui.browser.emby

import android.os.SystemClock
import app.marlboroadvance.mpvex.domain.emby.EmbyItem

/**
 * 列表滚动位置的进程内记忆（跨「详情页压栈」）。
 *
 * ## 为什么需要它
 * navigation3 的 `NavDisplay` 只组合栈顶 entry：进详情页时上一页的组合会被销毁。
 * `rememberLazyGridState` / `rememberLazyListState` 虽然能从 saveable 状态里把下标
 * 恢复出来，但那一刻列表往往是空的（数据在页面内的 `remember` 里，已经一起没了）——
 * 恢复出的下标会被夹到 0，等数据回来时已经停在顶部。
 *
 * 详情见 [EmbyFacetMemory] 的 KDoc（那边存的是「条目 + 位置」，这边只存位置）。
 *
 * ## 和列表缓存的分工
 * 这里**只存「下标 + 偏移」**，不碰条目。条目由各页自己的数据层负责
 * （媒体库的 `EmbyLibraryCache`、收藏 / 历史的 `PagedList`）。位置与数据分开存的好处是：
 * 数据桶被 LRU 挤掉、或某次查询口径变了导致需要重拉时，位置依然能接回去。
 *
 * ## key 怎么来
 * 调用页自己拼（库 / 分类 / 排序 / 筛选 / tab …），命中才接回；不同口径互不干扰。
 * 停在顶部时不占额度（见 [put]），避免把别的页挤出去。
 */
internal object ListScrollMemory {
  /** LRU 上限。同时留在返回栈里的列表页不会超过这个量级。 */
  private const val MAX_ENTRIES = 32

  private class Entry(
    var index: Int,
    var offset: Int,
  )

  /** accessOrder = true ⇒ 读取也算一次使用，淘汰的是最久没被碰过的那条。 */
  private val entries =
    object : LinkedHashMap<String, Entry>(MAX_ENTRIES, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>): Boolean =
        size > MAX_ENTRIES
    }

  /** 取「离开时的那一屏」。`null` = 没记过，按全新进入处理。 */
  @Synchronized
  fun get(key: String): Pair<Int, Int>? = entries[key]?.let { it.index to it.offset }

  /**
   * 记下当前那一屏。
   *
   * 停在第 0 项且无偏移时直接删条 —— 「在顶部」是默认状态，没有恢复价值，
   * 留着只会白占一个名额。用户想从头看的时候返回，本来就该在顶部。
   */
  @Synchronized
  fun put(
    key: String,
    index: Int,
    offset: Int,
  ) {
    if (index <= 0 && offset <= 0) {
      entries.remove(key)
      return
    }
    val entry = entries[key] ?: Entry(index, offset)
    entry.index = index
    entry.offset = offset
    // 重新 put 一次让 accessOrder 把它挪到队尾（更新最久未用顺序）
    entries[key] = entry
  }
}

/**
 * 播放历史页在「详情页压栈期间」的留存表。
 *
 * 与 [EmbyFacetMemory] 的区别只有一处：本页除了分页的播放历史，顶部还有一条独立的
 * 「继续观看」横排。两者的高度完全不同，返回时若只恢复播放历史、不恢复继续观看，
 * 布局会先短一截再长回来，接回的坐标就全错位了 —— 所以必须整页一起存。
 *
 * 票据同样由页面用 `rememberSaveable { UUID }` 生成：entry 还留在返回栈上就还原同一个
 * 票据（命中），重新进入页面则是新票据（不命中，正常首屏加载）。
 */
internal object EmbyHistoryMemory {
  private const val MAX_ENTRIES = 4

  /** 复用窗口：票据超过这么久没被取用就作废（内容已经旧了，宁可重拉）。 */
  private const val TTL_MS = 10 * 60 * 1000L

  class Snapshot(
    val serverId: Long?,
    /** 顶部「继续观看」横排。 */
    val resumeItems: List<EmbyItem>,
    /** 播放历史已加载的那几页。 */
    val items: List<EmbyItem>,
    val totalCount: Int?,
    val consumedCount: Int,
    val hasMore: Boolean,
    val scrollIndex: Int,
    val scrollOffset: Int,
  )

  private class Entry(
    val snapshot: Snapshot,
    val savedAt: Long,
  )

  private val entries =
    object : LinkedHashMap<String, Entry>(MAX_ENTRIES, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>): Boolean =
        size > MAX_ENTRIES
    }

  /** 记一份快照。两段都空时没有「位置」可言，直接丢弃。 */
  @Synchronized
  fun attach(
    key: String,
    snapshot: Snapshot,
  ) {
    purgeExpired()
    if (snapshot.items.isEmpty() && snapshot.resumeItems.isEmpty()) {
      entries.remove(key)
      return
    }
    entries[key] = Entry(snapshot, SystemClock.elapsedRealtime())
  }

  /** 取走一份快照并清除。`null` = 不是「返回」，按全新进入处理。 */
  @Synchronized
  fun take(key: String): Snapshot? {
    purgeExpired()
    return entries.remove(key)?.snapshot
  }

  private fun purgeExpired() {
    val now = SystemClock.elapsedRealtime()
    entries.entries.removeAll { now - it.value.savedAt > TTL_MS }
  }
}
