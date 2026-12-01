package app.marlboroadvance.mpvex.domain.emby

import app.marlboroadvance.mpvex.domain.subtitle.online.OnlineSubtitleLibraryScope

/**
 * 「中文字幕」丝带角标（媒体库卡片左上角 / 详情页标签）的显示范围判定。
 *
 * ## 为什么单独一层
 *
 * 角标本身由路径标记判出来（见 [ChineseSubtitleFilter]），跟"哪个库"无关；
 * 但有些库根本不需要这个标识（番号库全是中字、纪录片库从不出中字），一律画上去
 * 只是噪音。所以加一层**按媒体库收窄**的开关，默认不收窄。
 *
 * ## 与网络字幕那套排除项的关系
 *
 * key 格式**共用** [OnlineSubtitleLibraryScope.key]（`serverId:userId|libraryId`）：
 * 两者都是"服务器 + 账号 + 库"三元组，各存各的集合，但口径必须一致 ——
 * 否则同一个库在两处会算出不同的 key，排查时对不上账。
 *
 * ## 三条放行规则（全部朝"显示"倒）
 *
 * 1. 收窄开关关闭 ⇒ 全部显示（默认路径，与加这个设置之前零差异）；
 * 2. 这台服务器**一条都没配过** ⇒ 全部显示。不能让 A 服的勾选把 B 服的角标一起关掉：
 *    选择弹窗只列当前服务器的库，另一台服务器的集合里永远不会有它的 key；
 * 3. 认不出库 Id ⇒ 显示。调用方手里那个 Id 有时是普通目录（深层目录、搜索 / 历史入口），
 *    拿它去比只会比出"不在集合里"而误伤 —— 判不出来就别判。
 *
 * 纯逻辑、不碰网络与存储，便于单测固定这三条语义。
 */
object ChineseSubtitleBadgeScope {
  /** 该服务器在偏好里的 key 前缀（与 [OnlineSubtitleLibraryScope.key] 的前半段一致） */
  private fun serverPrefix(
    serverId: Long,
    userId: String,
  ): String = "$serverId:$userId|"

  /**
   * 这个媒体库要不要画「中文字幕」标识。
   *
   * @param scoped [app.marlboroadvance.mpvex.preferences.BrowserPreferences.embyChineseSubtitleBadgeScoped]
   * @param enabledKeys [app.marlboroadvance.mpvex.preferences.BrowserPreferences.embyChineseSubtitleBadgeLibraries]
   * @param isKnownLibrary 传入的 Id 是否确实是**媒体库 Id**（调用方用库名索引判定）。
   *   传 false 表示"这个 Id 可能只是普通目录"，此时一律放行，理由见类注释第 3 条。
   */
  fun isVisible(
    scoped: Boolean,
    enabledKeys: Set<String>,
    serverId: Long,
    userId: String,
    libraryId: String?,
    isKnownLibrary: Boolean,
  ): Boolean {
    if (!scoped) return true
    val prefix = serverPrefix(serverId, userId)
    if (enabledKeys.none { it.startsWith(prefix) }) return true
    if (!isKnownLibrary || libraryId.isNullOrBlank()) return true
    return OnlineSubtitleLibraryScope.key(serverId, userId, libraryId) in enabledKeys
  }
}
