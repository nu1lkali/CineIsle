package app.marlboroadvance.mpvex.ui.browser.emby

import android.os.SystemClock
import app.marlboroadvance.mpvex.domain.emby.EmbyItem

/**
 * 作品列表在「详情页压栈期间」的留存表（演员作品页 / 类型·标签·工作室作品页共用）。
 *
 * ## 为什么需要这一层
 * navigation3 的 `NavDisplay` **只组合栈顶 entry**：进详情页时，作品页的组合会被销毁
 * （同一结论见 `EmbySearchMemory` / `EmbyRecommendCache` 的 KDoc）。
 * 两个页面的列表数据原本都存在页面内的 `remember` 里，于是返回后：
 *
 * 1. `items` / `page` 重新变成空，界面先按 `isLoading` 渲染骨架 —— 网格**没有被组合**；
 * 2. `rememberLazyGridState()` 虽然能把滚动下标恢复出来，但此时列表是 0 条，
 *    恢复出的下标会被夹到 0；
 * 3. 数据回来时网格重新挂载，落点已经是顶部 ⇒ 用户「回去找不到刚才点的那张卡」。
 *
 * 把「已加载的条目 + 滚动位置 + 页面内筛选」搬到组合之外，返回时第一帧就带着数据，
 * 第 2 步的下标才有意义；顺带省掉一次多页请求。
 *
 * ## 票据（key）怎么来
 * 与 `EmbySearchMemory` 同一套：调用方用 `rememberSaveable { UUID }` 生成票据。
 * entry 还在返回栈上就还原同一个票据（命中），重新进入同一个页面则是新票据（不命中）。
 *
 * ## 取用时的校验
 * [Snapshot] 里带着「这份快照属于谁」的字段（服务器、人物、类型维度）。调用方按各自
 * 关心的字段比对，对不上就当全新进入 —— 宁可重新加载，也不把别的页面的内容显示出来。
 *
 * 容量 [MAX_ENTRIES]、有效期 [TTL_MS] 与搜索态同一口径；[take] 是一次性的。
 */
internal object EmbyFacetMemory {
  /** LRU 上限。同时在返回栈里的作品页不会超过这个量级。 */
  private const val MAX_ENTRIES = 8

  /** 复用窗口：票据超过这么久没被取用就作废。 */
  private const val TTL_MS = 10 * 60 * 1000L

  /**
   * 一份作品列表快照。字段是「演员页」与「类型·标签·工作室页」的并集，各自只填用得上的。
   *
   * 页面内部的筛选枚举不进这一层（它们是各文件的 private），只存 [name]，
   * 由调用方映射回自己的枚举，避免把 UI 细节泄漏到缓存层。
   */
  class Snapshot(
    val items: List<EmbyItem>,
    val serverId: Long?,
    /** 离开时网格的首个可见项下标与偏移，返回后据此接回原位。 */
    val scrollIndex: Int,
    val scrollOffset: Int,
    /** 服务端总数；分页页面用。 */
    val totalCount: Int? = null,
    /** 已向服务端消耗的条数（续页游标），与 `PagedList.consumedCount` 同义。 */
    val consumedCount: Int = 0,
    val hasMore: Boolean = true,
    /** 类型 / 标签 / 工作室页的查询维度，用于校验快照属于哪个页面。 */
    val kind: String? = null,
    val keyword: String? = null,
    val filterId: String? = null,
    /** 演员页的本地筛选与排序（枚举名）。 */
    val itemTab: String? = null,
    val roleFilter: String? = null,
    val query: String? = null,
    val sort: String? = null,
    val sortAsc: Boolean? = null,
    /** 随机排序的种子。不带上它，返回后重新洗牌，刚点过的那张卡就不在原位了。 */
    val randomSeed: Int? = null,
  ) {
    /**
     * 这份快照是否属于「当前要显示的那个页面」。
     *
     * 参数传 `null` 表示调用方不关心该维度（或自己拿不到值），此时不参与比较；
     * 两边都有值才比对。比不中就当全新进入 —— 宁可重新加载，也不把别的页面的
     * 内容当成自己的显示出来（换服务器、换类型 / 标签都会走到这里）。
     */
    fun matches(
      serverId: Long?,
      kind: String? = null,
      keyword: String? = null,
      filterId: String? = null,
    ): Boolean {
      if (this.serverId != null && serverId != null && this.serverId != serverId) return false
      if (kind != null && this.kind != null && this.kind != kind) return false
      if (keyword != null && this.keyword != null && this.keyword != keyword) return false
      if (filterId != null && this.filterId != null && this.filterId != filterId) return false
      return true
    }
  }

  private class Entry(
    val snapshot: Snapshot,
    val savedAt: Long,
  )

  /** accessOrder = true ⇒ 读取也算一次使用，淘汰的是最久没被碰过的那条。 */
  private val entries =
    object : LinkedHashMap<String, Entry>(MAX_ENTRIES, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>): Boolean =
        size > MAX_ENTRIES
    }

  /** 记一份快照。同一票据重复写＝用新的覆盖。 */
  @Synchronized
  fun attach(
    key: String,
    snapshot: Snapshot,
  ) {
    purgeExpired()
    // 空列表没有「位置」可言，留着只会让返回后显示一个空页面
    if (snapshot.items.isEmpty()) {
      entries.remove(key)
      return
    }
    entries[key] = Entry(snapshot, SystemClock.elapsedRealtime())
  }

  /** 取走一份快照并清除。返回 `null` = 不是「返回」，按全新进入处理。 */
  @Synchronized
  fun take(key: String): Snapshot? {
    purgeExpired()
    return entries.remove(key)?.snapshot
  }

  /** 主动丢弃（例如页面被整体出栈）。 */
  @Synchronized
  fun detach(key: String) {
    entries.remove(key)
  }

  private fun purgeExpired() {
    val now = SystemClock.elapsedRealtime()
    entries.entries.removeAll { now - it.value.savedAt > TTL_MS }
  }
}
