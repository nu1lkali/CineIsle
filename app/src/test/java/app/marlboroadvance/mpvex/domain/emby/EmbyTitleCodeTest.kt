package app.marlboroadvance.mpvex.domain.emby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 「刮削抽屉标题框自动截取番号」的判据。
 *
 * 底层复用字幕匹配那套 `TitleFacts` / `IdentifierExtractor`，这里只钉两件事：
 *  1. **检索词长什么样** —— 必须是原文里命中的那个片段，不能是拆三段硬拼的产物；
 *  2. **什么时候不认** —— 认错的代价比不认高，所以普通片名、低置信度编号一律返回 null。
 *
 * 用例里的期望值来自对提取器实际产出的核对，不是「我觉得应该长这样」。
 */
class EmbyTitleCodeTest {

  // ── 该认的：检索词必须是原文里的写法 ──────────────────────────────────

  @Test
  fun `番号打头的长标题只取番号`() {
    assertEquals(
      "KAWD-522",
      EmbyTitleCode.of("KAWD-522 新人NO.1STYLE 専属デビュー 三上悠亜"),
    )
  }

  @Test
  fun `番号后面的内容全丢掉`() {
    // 这条就是用户报的问题：整条片名丢给元数据源搜不到
    assertEquals("SSIS-123", EmbyTitleCode.of("SSIS-123 某标题 4K 中文字幕"))
  }

  @Test
  fun `下划线折成连字符`() {
    assertEquals("SSIS-123", EmbyTitleCode.of("SSIS_123 某标题"))
  }

  @Test
  fun `括号里的番号能认出来且不带括号`() {
    assertEquals("ABP-123", EmbyTitleCode.of("[ABP-123] 某标题"))
  }

  @Test
  fun `结果统一大写`() {
    assertEquals("ABC-123", EmbyTitleCode.of("abc-123 某标题"))
  }

  @Test
  fun `前导零保留`() {
    // `IPX-001` 不能被简化成 `IPX-1`，那是另一部片
    assertEquals("IPX-001", EmbyTitleCode.of("IPX-001 某标题"))
  }

  @Test
  fun `FC2 保留 PPV 段`() {
    assertEquals("FC2-PPV-1234567", EmbyTitleCode.of("FC2-PPV-1234567 素人作品"))
  }

  @Test
  fun `数字在前的厂牌不会被拆错`() {
    // 硬拼三段会得到 `LUXU-2591234`（不存在的写法），必须保持原文
    assertEquals("259LUXU-1234", EmbyTitleCode.of("259LUXU-1234 某标题"))
  }

  @Test
  fun `日期型番号保留连字符`() {
    assertEquals("011214-521", EmbyTitleCode.of("011214-521 某标题"))
  }

  @Test
  fun `带连字符后缀的番号只取到数字主体`() {
    // `SSIS-001-C` 里的 `-C` 是另一段剪辑标记，提取器只吃紧贴数字的字母后缀。
    // 这不是缺陷：`SSIS-001` 检索面更宽，比猜错后缀更安全。
    assertEquals("SSIS-001", EmbyTitleCode.of("SSIS-001-C 某标题"))
  }

  @Test
  fun `紧贴数字的字母后缀保留`() {
    assertEquals("SSIS-001C", EmbyTitleCode.of("SSIS-001C 某标题"))
  }

  // ── 不该认的 ──────────────────────────────────────────────────────────

  @Test
  fun `普通电影名不认`() {
    assertNull(EmbyTitleCode.of("The Matrix"))
    assertNull(EmbyTitleCode.of("流浪地球"))
  }

  @Test
  fun `剧集季集号不会被当成番号`() {
    assertNull(EmbyTitleCode.of("Breaking Bad S01E05"))
  }

  @Test
  fun `年份不是番号`() {
    assertNull(EmbyTitleCode.of("2024 年的纪录片"))
  }

  @Test
  fun `分辨率不是番号`() {
    assertNull(EmbyTitleCode.of("1080 版本"))
  }

  @Test
  fun `裸数字置信度不够 退回原名检索`() {
    // `272` 会被 TAIL 规则认出来，但置信度只有 0.35 —— 当检索词等于瞎猜
    assertNull(EmbyTitleCode.of("272 某标题"))
  }

  @Test
  fun `空值与空白不崩`() {
    assertNull(EmbyTitleCode.of(null))
    assertNull(EmbyTitleCode.of(""))
    assertNull(EmbyTitleCode.of("   "))
  }
}
