package app.marlboroadvance.mpvex.domain.smartmerge

import app.marlboroadvance.mpvex.domain.subtitle.online.OnlineSubtitleLibraryScope

/**
 * 单个条目属于哪个媒体库 —— 花絮绑定前的同库判定用。
 *
 * ## 为什么要单独抽出来
 *
 * 花絮绑定必须同库才能真折叠（跨库 MergeVersions 只建版本关系、条目不消失），
 * 而「判断一条片子属于哪个库」在字幕排除项那里已经踩过一次坑：祖先链上第一个
 * `CollectionFolder` / `UserView` 未必是真正的库 —— 片子放在库的子目录里时，
 * 往上第一层是普通 `Folder`，真正的库在更上面。所以这里**复用同一套判据**
 * （[OnlineSubtitleLibraryScope.resolveLibraryId]），不另写一份。
 *
 * ## 兜底
 *
 * 祖先链拿不到（接口失败 / 兼容层不实现）时，改用媒体库根路径做最长前缀匹配
 * （[OnlineSubtitleLibraryScope.resolveLibraryIdByPath]）。两路都失败返回 null ——
 * 认不出库就**放行**，让绑定照常走（与字幕那边「认不出库不排除」同口径），
 * 而不是把一次正常绑定误判成跨库挡掉。
 */
object ItemLibraryResolver {
  /**
   * @param ancestors 从条目往上一直到根的祖先列表（顺序很重要：由近到远）
   * @param itemPath 条目自身的物理/strm 路径，祖先链失败时用来匹配库根
   * @param libraries 服务端 `VirtualFolders` 的 Id + 根路径
   * @param knownLibraryIds 已知的库 Id；有值时优先命中（比类型判断更权威）
   */
  fun resolve(
    ancestors: List<OnlineSubtitleLibraryScope.Anchor>,
    itemPath: String?,
    libraries: List<OnlineSubtitleLibraryScope.LibraryRoot>,
    knownLibraryIds: Set<String> = emptySet(),
  ): String? {
    OnlineSubtitleLibraryScope.resolveLibraryId(ancestors, knownLibraryIds)?.let {
      return it
    }
    return OnlineSubtitleLibraryScope.resolveLibraryIdByPath(itemPath, libraries)
  }
}
