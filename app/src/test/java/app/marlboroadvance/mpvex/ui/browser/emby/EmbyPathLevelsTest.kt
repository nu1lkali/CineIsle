package app.marlboroadvance.mpvex.ui.browser.emby

import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「跳转到」抽屉实际铺几行、每行是谁。
 *
 * 场景全部来自用户报障与生产环境的真实祖先链（Emby 9 个库、90+ 页实测）：
 * 库名和它索引的磁盘目录名常常是同一个名字（只差一个分隔符），服务端把两者都放进祖先链之后，
 * 抽屉里会同时出现「媒体库」和「文件夹」两行同名层级，或者「上一级 媒体库」
 * 与末尾「当前位置」重名。
 *
 * ⚠️ 去重只针对**库名**。两个不同层级恰好同名（`视频 / 视频`）是真实层级，
 * 删掉一行用户就跳不过去了 —— 见 `两个非库名的同名目录都保留`。
 *
 * ⚠️ 纯函数测试，不碰网络。
 */
class EmbyPathLevelsTest {

  private fun item(
    id: String,
    name: String?,
    type: String = "Folder",
    parentId: String? = null,
    path: String? = null,
  ) = EmbyItem(Id = id, Name = name, Type = type, ParentId = parentId, Path = path)

  private val topView = item("t", "媒体文件夹", type = "CollectionFolder")
  private val libraryId = "lib-1"
  private val libraryName = "Movies_HD"

  private fun library(name: String = libraryName) =
    item(libraryId, name, type = "CollectionFolder")

  @Test
  fun `库容器与同名磁盘目录只留库容器`() {
    // 生产环境形态：链里同时有库容器和它下面那层磁盘目录，两者名字只差空格
    val chain =
      listOf(
        topView,
        library(),
        item("m", "Movies HD", parentId = libraryId, path = "/mnt/data/Movies HD"),
      )

    val levels =
      buildPathLevels(
        chain = chain,
        rowNames = mapOf(libraryId to libraryName),
        rootId = libraryId,
        rootTitle = libraryName,
        currentId = "sub",
        currentTitle = "别的目录",
      )

    assertEquals(listOf("t", libraryId), levels.map { it.Id })
    // 留下的是库容器（副标题「媒体库」），不是同名磁盘目录（「文件夹」）
    assertEquals("CollectionFolder", levels[1].Type)
  }

  @Test
  fun `深层与库同名的目录也让位，只留一行库名`() {
    val chain =
      listOf(
        topView,
        library(),
        item("m", "Movies HD", parentId = libraryId),
        item("m2", "Movies_HD", parentId = "m"),
      )

    val levels =
      buildPathLevels(
        chain = chain,
        rowNames = mapOf(libraryId to libraryName),
        rootId = libraryId,
        rootTitle = libraryName,
        currentId = "m3",
        currentTitle = "深处",
      )

    assertEquals(listOf("t", libraryId), levels.map { it.Id })
  }

  @Test
  fun `两个非库名的同名目录都保留`() {
    // 用户提醒的反例：`视频` 下面还有一个 `视频`，这是两级真实目录，不能删
    val chain =
      listOf(
        topView,
        library(),
        item("v1", "视频", parentId = libraryId),
        item("v2", "视频", parentId = "v1"),
      )

    val levels =
      buildPathLevels(
        chain = chain,
        rowNames = mapOf(libraryId to libraryName),
        rootId = libraryId,
        rootTitle = libraryName,
        currentId = "v3",
        currentTitle = "第三层",
      )

    assertEquals(listOf("t", libraryId, "v1", "v2"), levels.map { it.Id })
  }

  @Test
  fun `本页标题就是库名时连库容器行也不画`() {
    // 用户报的「当前位置和上一级媒体库重名」：页内落在与库同名的目录上
    val chain = listOf(topView, library())

    val levels =
      buildPathLevels(
        chain = chain,
        rowNames = mapOf(libraryId to libraryName),
        rootId = libraryId,
        rootTitle = libraryName,
        currentId = "m",
        currentTitle = libraryName,
      )

    // 库名交给末尾的「当前位置」，上一级只剩「首页」（顶层视图那行就是首页）
    assertEquals(listOf("t"), levels.map { it.Id })
  }

  @Test
  fun `服务端省略库根时补一行虚拟库根`() {
    val chain = listOf(topView, item("m", "HD", parentId = libraryId, path = "/mnt/data/HD"))

    val levels =
      buildPathLevels(
        chain = chain,
        rowNames = emptyMap(),
        rootId = libraryId,
        rootTitle = "Movies_HD",
        currentId = "m2",
        currentTitle = "文件",
      )

    assertEquals(3, levels.size)
    assertEquals("t", levels[0].Id)
    assertEquals(libraryId, levels[1].Id)
    assertEquals("Movies_HD", levels[1].Name)
    // 副标题要显示「媒体库」，所以补位行必须是库容器类型
    assertEquals("CollectionFolder", levels[1].Type)
    assertEquals("m", levels[2].Id)
  }

  @Test
  fun `本页就是库容器时不补`() {
    val levels =
      buildPathLevels(
        chain = listOf(topView),
        rowNames = emptyMap(),
        rootId = libraryId,
        rootTitle = libraryName,
        currentId = libraryId,
        currentTitle = libraryName,
      )

    assertEquals(listOf("t"), levels.map { it.Id })
  }

  @Test
  fun `链里与库同名的目录让位给补位出来的库根`() {
    // 库容器不在链上，最浅那层磁盘目录恰好与库同名：让它让位，
    // 补一行带「媒体库」副标题的库根，抽屉里仍然只有一行库名
    val chain = listOf(topView, item("m", "Movies HD", parentId = libraryId))

    val levels =
      buildPathLevels(
        chain = chain,
        rowNames = emptyMap(),
        rootId = libraryId,
        rootTitle = libraryName,
        currentId = "m2",
        currentTitle = "深一层",
      )

    assertEquals(listOf("t", libraryId), levels.map { it.Id })
    assertEquals("CollectionFolder", levels[1].Type)
  }

  @Test
  fun `祖先链里出现自己时剔掉`() {
    val levels =
      buildPathLevels(
        chain = listOf(topView, item("x", "A")),
        rowNames = emptyMap(),
        rootId = libraryId,
        rootTitle = libraryName,
        currentId = "x",
        currentTitle = "A",
      )

    // 不过滤的话会与抽屉末尾的「当前位置」重名；
    // 剩余链里认不出库根，所以照常补一行虚拟库根
    assertEquals(listOf("t", libraryId), levels.map { it.Id })
  }

  @Test
  fun `六层深的目录链只塌掉与库同名的那一层`() {
    // 深层场景：只有中间那层与库同名，其余层级必须原样保留（顺序、条数都不变）
    val chain =
      listOf(
        topView,
        library(),
        item("a", "A", parentId = libraryId),
        item("b", "Movies HD", parentId = "a"),
        item("c", "C", parentId = "b"),
        item("d", "D", parentId = "c"),
        item("e", "E", parentId = "d"),
      )

    val levels =
      buildPathLevels(
        chain = chain,
        rowNames = mapOf(libraryId to libraryName),
        rootId = libraryId,
        rootTitle = libraryName,
        currentId = "leaf",
        currentTitle = "叶子目录",
      )

    assertEquals(listOf("t", libraryId, "a", "c", "d", "e"), levels.map { it.Id })
  }

  @Test
  fun `认不出库名时什么都不做`() {
    val chain = listOf(topView, item("m", "HD", parentId = libraryId))
    val levels =
      buildPathLevels(
        chain = chain,
        rowNames = emptyMap(),
        rootId = libraryId,
        rootTitle = "",
        currentId = "m2",
        currentTitle = "深一层",
      )

    assertEquals(chain, levels)
  }

  @Test
  fun `空祖先链返回空表`() {
    assertTrue(
      buildPathLevels(
        chain = emptyList(),
        rowNames = emptyMap(),
        rootId = libraryId,
        rootTitle = libraryName,
        currentId = libraryId,
        currentTitle = libraryName,
      ).isEmpty(),
    )
  }
}
