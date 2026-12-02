package app.marlboroadvance.mpvex.domain.smartmerge

import app.marlboroadvance.mpvex.domain.subtitle.online.OnlineSubtitleLibraryScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 花絮绑定前的「同库判定」纯逻辑单测。
 *
 * 这里锁住的是字幕排除项踩过的那个坑：祖先链上第一个 `CollectionFolder` / `UserView`
 * 未必是真正的库 —— 片子放在库的子目录里时，往上第一层是普通 `Folder`。
 * 判错一段就会把同库的两条判成跨库，绑定被无辜拦住。
 */
class ItemLibraryResolverTest {

  private val libs = listOf(
    OnlineSubtitleLibraryScope.LibraryRoot(id = "LIB_AV", path = "/strm/av/新下"),
    OnlineSubtitleLibraryScope.LibraryRoot(id = "LIB_MILKY", path = "/strm/av/Milky-cat collection"),
  )

  @Test
  fun known_library_id_wins_over_folder_type() {
    // 祖先链：近 → 远。子目录在前，真库在后。
    val ancestors = listOf(
      OnlineSubtitleLibraryScope.Anchor("DIR_SUB", "Folder"),
      OnlineSubtitleLibraryScope.Anchor("LIB_MILKY", "CollectionFolder"),
      OnlineSubtitleLibraryScope.Anchor("VIEW_HOME", "UserView"),
    )
    val resolved = ItemLibraryResolver.resolve(
      ancestors = ancestors,
      itemPath = "/strm/av/Milky-cat collection/x.strm",
      libraries = libs,
      knownLibraryIds = setOf("LIB_AV", "LIB_MILKY"),
    )
    assertEquals("LIB_MILKY", resolved)
  }

  @Test
  fun falls_back_to_collection_folder_when_unknown_ids() {
    val ancestors = listOf(
      OnlineSubtitleLibraryScope.Anchor("DIR_SUB", "Folder"),
      OnlineSubtitleLibraryScope.Anchor("LIB_X", "CollectionFolder"),
    )
    val resolved = ItemLibraryResolver.resolve(
      ancestors = ancestors,
      itemPath = null,
      libraries = emptyList(),
      knownLibraryIds = emptySet(),
    )
    assertEquals("LIB_X", resolved)
  }

  @Test
  fun falls_back_to_path_when_ancestors_missing() {
    // 祖先链拿不到（接口失败 / 兼容层不实现）：靠库根路径最长前缀匹配
    val resolved = ItemLibraryResolver.resolve(
      ancestors = emptyList(),
      itemPath = "/strm/av/Milky-cat collection/deep/dir/file.strm",
      libraries = libs,
      knownLibraryIds = setOf("LIB_AV", "LIB_MILKY"),
    )
    assertEquals("LIB_MILKY", resolved)
  }

  @Test
  fun path_match_is_segment_aware() {
    // `/strm/av/新下2` 不能被 `/strm/av/新下` 前缀命中（少一个 `/` 的经典误判）
    val resolved = ItemLibraryResolver.resolve(
      ancestors = emptyList(),
      itemPath = "/strm/av/新下2/file.strm",
      libraries = libs,
    )
    assertNull(resolved)
  }

  @Test
  fun returns_null_when_nothing_can_be_resolved() {
    // 认不出库就放行（调用方据此跳过闸门），不能硬猜一个库
    val resolved = ItemLibraryResolver.resolve(
      ancestors = listOf(OnlineSubtitleLibraryScope.Anchor("DIR", "Folder")),
      itemPath = "/other/place/file.strm",
      libraries = libs,
    )
    assertNull(resolved)
  }
}
