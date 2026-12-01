package app.marlboroadvance.mpvex.domain.emby

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrapeRefreshGuardTest {

  @Test
  fun `repeat submit only last token stays current`() {
    val guard = ScrapeRefreshGuard()
    val first = guard.begin("item-1")
    val second = guard.begin("item-1")

    assertFalse(guard.isCurrent("item-1", first))
    assertTrue(guard.isCurrent("item-1", second))
  }

  @Test
  fun `different items do not invalidate each other`() {
    val guard = ScrapeRefreshGuard()
    val a = guard.begin("a")
    val b = guard.begin("b")

    assertTrue(guard.isCurrent("a", a))
    assertTrue(guard.isCurrent("b", b))
  }

  @Test
  fun `invalidate all rejects every in-flight token`() {
    val guard = ScrapeRefreshGuard()
    val a = guard.begin("a")
    val b = guard.begin("b")

    guard.invalidateAll()

    assertFalse(guard.isCurrent("a", a))
    assertFalse(guard.isCurrent("b", b))

    // 作废后新领的令牌不能与旧令牌撞号（旧回读才不会蒙混过关）
    val next = guard.begin("a")
    assertTrue(next != a && next != b)
    assertTrue(guard.isCurrent("a", next))
  }

  private fun fp(
    name: String? = "片名",
    sortName: String? = null,
    overview: String? = "简介",
    taglines: List<String> = listOf("标语"),
    genres: List<String> = listOf("剧情", "悬疑"),
    tags: List<String> = listOf("A", "B"),
    studios: List<String> = listOf("工作室"),
    productionLocations: List<String> = listOf("日本"),
    imageTags: Map<String, String> = mapOf("Primary" to "tag1"),
  ): String = scrapeCardFingerprint(
    name, sortName, overview, taglines, genres, tags, studios, productionLocations, imageTags
  )

  @Test
  fun `fingerprint is stable across collection ordering`() {
    val a = fp(genres = listOf("剧情", "悬疑"), tags = listOf("A", "B"))
    val b = fp(genres = listOf("悬疑", "剧情"), tags = listOf("B", "A"))
    assertTrue(a == b)
  }

  @Test
  fun `fingerprint stays same for identical data`() {
    assertTrue(fp() == fp())
  }

  @Test
  fun `fingerprint changes when a scraped card field changes`() {
    val base = fp()
    assertTrue(base != fp(name = "新片名"))
    assertTrue(base != fp(overview = "新简介"))
    assertTrue(base != fp(genres = listOf("动作", "悬疑")))
    assertTrue(base != fp(tags = listOf("A", "C")))
    assertTrue(base != fp(studios = listOf("新工作室")))
    assertTrue(base != fp(productionLocations = listOf("美国")))
    assertTrue(base != fp(imageTags = mapOf("Primary" to "tag2")))
  }

  @Test
  fun `fingerprint uses control separators to avoid field collisions`() {
    // 相邻字段拼接不能与"单个字段里带分隔符"拼出同一个串
    assertTrue(fp(name = "A", sortName = "B") != fp(name = "A\u0001B"))
  }
}
