package app.marlboroadvance.mpvex.domain.smartmerge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 花絮绑定：正片元数据 transplant 的纯函数单测。 */
class ExtraAttachTest {

  private val donor = """
    {
      "Id": "DONOR",
      "Name": "ABC-123 正片",
      "OriginalTitle": "ABC-123",
      "SortName": "ABC-123 正片",
      "Overview": "正片简介",
      "ProductionYear": 2024,
      "ProviderIds": {"JavBus": "ABC-123"},
      "Genres": ["剧情"],
      "People": [{"Name": "演员甲", "Type": "Actor"}],
      "ImageTags": {"Primary": "DONOR_TAG"},
      "Path": "/library/正片/ABC-123.mkv",
      "UserData": {"Played": true, "IsFavorite": true},
      "MediaSources": [{"Id": "SRC1", "Path": "/library/正片/ABC-123.mkv"}]
    }
  """.trimIndent()

  private val result = """
    {
      "Id": "RESULT",
      "Name": "幕后花絮.mkv",
      "Overview": "花絮自己的乱码简介",
      "ProviderIds": {},
      "ImageTags": {"Primary": "EXTRA_TAG"},
      "Path": "/library/正片/幕后花絮.mkv",
      "UserData": {"Played": false, "IsFavorite": false},
      "MediaSources": [
        {"Id": "SRC1", "Path": "/library/正片/ABC-123.mkv"},
        {"Id": "SRC2", "Path": "/library/正片/幕后花絮.mkv"}
      ]
    }
  """.trimIndent()

  @Test
  fun transplant_copies_identity_from_donor() {
    val out = ExtraAttach.transplantMetadata(donor, result)
    assertTrue(out.contains("\"Name\":\"ABC-123 正片\""))
    assertTrue(out.contains("\"Overview\":\"正片简介\""))
    assertTrue(out.contains("\"ProductionYear\":2024"))
    assertTrue(out.contains("\"JavBus\":\"ABC-123\""))
    assertTrue(out.contains("\"剧情\""))
    assertTrue(out.contains("演员甲"))
  }

  @Test
  fun transplant_never_touches_media_sources_or_userdata() {
    val out = ExtraAttach.transplantMetadata(donor, result)
    // 两个媒体源必须都还在（多版本命脉）
    assertTrue(out.contains("SRC1"))
    assertTrue(out.contains("SRC2"))
    // 顶层 Path 仍是结果条目自己的（不是 donor 的）—— 路径绝不能被 transplant 覆盖
    assertTrue(out.contains("\"Path\":\"/library/正片/幕后花絮.mkv\""))
    // UserData 必须保留结果条目自己的（不抹掉用户播放进度）
    assertTrue(out.contains("\"Played\":false"))
    assertFalse(out.contains("\"Played\":true"))
    // Id / Path 不能变成 donor 的
    assertTrue(out.contains("\"Id\":\"RESULT\""))
    assertTrue(out.contains("/library/正片/幕后花絮.mkv"))
  }

  @Test
  fun transplant_keeps_result_cover_when_it_already_has_one() {
    val out = ExtraAttach.transplantMetadata(donor, result)
    assertTrue(out.contains("EXTRA_TAG"))
    assertFalse(out.contains("DONOR_TAG"))
  }

  @Test
  fun verify_detects_identity_mismatch() {
    val before = ExtraAttach.verifyMetadata(result, donor)
    assertFalse(before.ok)
    assertTrue(before.mismatches.contains("名称"))
    assertTrue(before.mismatches.contains("番号/外部ID"))
    assertTrue(before.mismatches.contains("简介"))
  }

  @Test
  fun verify_passes_after_transplant() {
    val out = ExtraAttach.transplantMetadata(donor, result)
    val check = ExtraAttach.verifyMetadata(out, donor)
    assertTrue("mismatches=${check.mismatches}", check.ok)
  }

  @Test
  fun transplant_does_not_blank_existing_fields_when_donor_empty() {
    // donor 没有 Genres：结果条目原有的 Genres 应保留，不被清空
    val donorNoGenres = donor.replace("\"Genres\": [\"剧情\"],", "")
    val resultWithGenre = result.replace("\"ProviderIds\": {},", "\"ProviderIds\": {}, \"Genres\": [\"动作\"],")
    val out = ExtraAttach.transplantMetadata(donorNoGenres, resultWithGenre)
    assertTrue(out.contains("动作"))
  }

  @Test
  fun withoutVersionBinding_drops_media_sources_but_keeps_metadata() {
    val out = ExtraAttach.withoutVersionBinding(result)
    // 版本来源必须被清掉：回写它会让服务端再次扩散多版本绑定
    assertFalse(out.contains("MediaSources"))
    assertFalse(out.contains("MediaStreams"))
    assertFalse(out.contains("SRC1"))
    assertFalse(out.contains("SRC2"))
    // 身份字段必须保留
    assertTrue(out.contains("ImageTags"))
    assertTrue(out.contains("\"Id\":\"RESULT\""))
  }

  private fun countOccurrences(haystack: String, needle: String): Int {
    var count = 0
    var idx = haystack.indexOf(needle)
    while (idx >= 0) {
      count++
      idx = haystack.indexOf(needle, idx + needle.length)
    }
    return count
  }
}
