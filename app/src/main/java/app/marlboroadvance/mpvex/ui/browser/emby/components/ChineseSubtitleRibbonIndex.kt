package app.marlboroadvance.mpvex.ui.browser.emby.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.marlboroadvance.mpvex.domain.emby.ChineseSubtitleBadgeScope
import app.marlboroadvance.mpvex.domain.emby.ChineseSubtitleFilter
import app.marlboroadvance.mpvex.domain.emby.ChineseSubtitleMarks
import app.marlboroadvance.mpvex.domain.emby.EmbyClient
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import app.marlboroadvance.mpvex.preferences.BrowserPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import org.koin.compose.koinInject

/**
 * 「中文字幕」丝带的判定结果：**这一批条目里，哪些该画丝带**。
 *
 * 只存 `Id ?: Name` 组成的 key 集合（与各列表 `items(key = …)` 同一口径），于是卡片侧
 * 只需要一次哈希查表 —— 不在每张卡片里重复扫路径，也不重复建库名索引。
 *
 * 用法：`val ribbon = rememberChineseSubtitleRibbonIndex(items, server)`，
 * 卡片处 `chineseSubtitle = item in ribbon`。
 */
@Immutable
@JvmInline
value class ChineseSubtitleRibbonIndex internal constructor(
  private val keys: Set<String>,
) {
  operator fun contains(item: EmbyItem): Boolean = (item.Id ?: item.Name ?: "") in keys

  companion object {
    /** 空索引：什么都没命中（也用于「无从判定」的情况） */
    val Empty = ChineseSubtitleRibbonIndex(emptySet())
  }
}

/**
 * 「中文字幕」丝带的统一判定入口 —— 所有用 [EmbyMediaCard] 铺列表的页面都走这里。
 *
 * ## 为什么抽出来
 * 丝带要同时满足三件事：标记配置命中路径、条目所在库在显示范围内、卡片不是多选态。
 * 前两件散落在四个对象里（[ChineseSubtitleMarks] / [ChineseSubtitleFilter] /
 * [ChineseSubtitleBadgeScope] / `EmbyClient.libraryNameIndex`），任何一页漏接其中一环，
 * 就会出现「同一个条目在媒体库有丝带、进别的页就没了」（演员作品页踩过这个坑）。
 * 判定只留这一份实现，页面只负责把「这一批条目 + 服务器」传进来。
 *
 * ## 逐条认库，而不是按页面认库
 * 媒体库页手里有整条导航链的根 Id，本函数拿不到那种上下文：调用方可能是演员作品页
 * （跨库集合）、收藏页（全服收藏）、类型 / 标签页。所以按**条目的 `ParentId`** 认库：
 * 它正好是某个媒体库 Id 时才参与「按库收窄」的比对（库 Id 索引来自 `/Views` 的进程级
 * 缓存，零网络请求）；认不出（单集挂在「季」下、服务端给的是普通目录）一律放行 ——
 * 拿季 Id 去比勾选集合只会比出「不在勾选里」而误伤，这正是
 * [ChineseSubtitleBadgeScope] 第三条规则的语义。
 *
 * @param items 这一屏（或这一行）要渲染的条目。传全量或分页累积列表都可以，
 *   结果只覆盖传进来的那些 key。
 * @param server **单服务器**上下文（条目都来自它）时传入，这样才能按库收窄。
 *   跨服务器的集合（聚合库 / 聚合搜索）传 `null`：条目可能属于另一台服务器的同名库，
 *   拿当前服务器去比只会误伤，此时退化为「只按路径判」。
 */
@Composable
fun rememberChineseSubtitleRibbonIndex(
  items: List<EmbyItem>,
  server: EmbyServer?,
): ChineseSubtitleRibbonIndex {
  val preferences = koinInject<BrowserPreferences>()

  // 标记配置存偏好里（可编辑、可恢复默认）。在 remember 里同步 configure 而不是
  // LaunchedEffect：保证任何判定开始之前正则已经编译好，不会先用旧规则判一遍。
  val marksRaw by preferences.embyChineseSubtitleMarks.collectAsState()
  val marks = remember(marksRaw) {
    ChineseSubtitleMarks.fromJson(marksRaw).also { ChineseSubtitleFilter.configure(it) }
  }
  val badgeScoped by preferences.embyChineseSubtitleBadgeScoped.collectAsState()
  val badgeLibraries by preferences.embyChineseSubtitleBadgeLibraries.collectAsState()

  return remember(items, marks, badgeScoped, badgeLibraries, server) {
    val current = server
    val scope =
      if (current == null) {
        null
      } else {
        LibraryScope(
          libraryIds = EmbyClient.libraryNameIndex(current).byId.keys,
          enabledKeys = badgeLibraries,
          scoped = badgeScoped,
          serverId = current.id,
          userId = current.userId,
        )
      }
    indexOf(items, scope)
  }
}

/** 单服务器上下文：判「这条所在的库要不要画丝带」所需的一切 */
private class LibraryScope(
  val libraryIds: Set<String>,
  val enabledKeys: Set<String>,
  val scoped: Boolean,
  val serverId: Long,
  val userId: String,
)

/**
 * 真正的判定。`scope == null` 时只按路径判（跨服务器集合）。
 *
 * 命中即收进 key 集合；全都没命中就返回共享的 [ChineseSubtitleRibbonIndex.Empty]，
 * 避免每帧给列表新建一个空集合实例（它会被当成 remember 的新值传播）。
 */
private fun indexOf(
  items: List<EmbyItem>,
  scope: LibraryScope?,
): ChineseSubtitleRibbonIndex {
  val keys = HashSet<String>(items.size / 4 + 1)
  for (item in items) {
    if (!ChineseSubtitleFilter.matches(item)) continue
    if (scope != null) {
      val visible = ChineseSubtitleBadgeScope.isVisible(
        scoped = scope.scoped,
        enabledKeys = scope.enabledKeys,
        serverId = scope.serverId,
        userId = scope.userId,
        libraryId = item.ParentId,
        // 只有 ParentId 确实是媒体库 Id 时才让「按库收窄」生效，其余放行
        isKnownLibrary = item.ParentId?.let { it in scope.libraryIds } == true,
      )
      if (!visible) continue
    }
    keys += item.Id ?: item.Name ?: ""
  }
  return if (keys.isEmpty()) ChineseSubtitleRibbonIndex.Empty else ChineseSubtitleRibbonIndex(keys)
}
