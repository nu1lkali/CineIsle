package app.marlboroadvance.mpvex.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class HDRFormatTest {
  private fun classify(
    transfer: String? = null,
    colormatrix: String? = null,
    profile: Int = 0,
    maxR: Double? = null,
    maxG: Double? = null,
    maxB: Double? = null,
    avg: Double? = null,
    hasVideo: Boolean = true,
  ) = classifyHdrFormat(
    HdrProbe(
      hasVideo = hasVideo,
      transfer = transfer,
      colormatrix = colormatrix,
      dolbyVisionProfile = profile,
      sceneMaxRed = maxR,
      sceneMaxGreen = maxG,
      sceneMaxBlue = maxB,
      sceneAvg = avg,
    ),
  )

  @Test
  fun sdrTransfersAreSdr() {
    assertEquals(HDRFormat.SDR, classify(transfer = "bt.1886"))
    assertEquals(HDRFormat.SDR, classify(transfer = "srgb"))
    assertEquals(HDRFormat.SDR, classify(transfer = "gamma2.2"))
  }

  @Test
  fun missingParamsAreUnknownNotSdr() {
    assertEquals(HDRFormat.UNKNOWN, classify(transfer = null))
    assertEquals(HDRFormat.UNKNOWN, classify(transfer = ""))
    assertEquals(HDRFormat.UNKNOWN, classify(transfer = "auto"))
    assertEquals(HDRFormat.UNKNOWN, classify(transfer = "unknown"))
    assertEquals(HDRFormat.UNKNOWN, classify(transfer = "pq", hasVideo = false))
  }

  @Test
  fun hlgIsDetected() {
    assertEquals(HDRFormat.HLG, classify(transfer = "hlg"))
    assertEquals(HDRFormat.HLG, classify(transfer = "arib-std-b67"))
    assertEquals(HDRFormat.HLG, classify(transfer = "bt.2100-hlg"))
  }

  @Test
  fun pqWithoutDynamicMetadataIsHdr10() {
    assertEquals(HDRFormat.HDR10, classify(transfer = "pq"))
    assertEquals(HDRFormat.HDR10, classify(transfer = "pq", maxR = 0.0, maxG = 0.0, maxB = 0.0, avg = 0.0))
    assertEquals(HDRFormat.HDR10, classify(transfer = "pq", maxR = Double.NaN, avg = Double.NEGATIVE_INFINITY))
  }

  @Test
  fun pqWithDynamicMetadataIsHdr10Plus() {
    assertEquals(HDRFormat.HDR10_PLUS, classify(transfer = "pq", maxR = 1000.0, maxG = 500.0, maxB = 400.0, avg = 120.0))
    assertEquals(HDRFormat.HDR10_PLUS, classify(transfer = "pq", maxB = 1.0))
    assertEquals(HDRFormat.HDR10_PLUS, classify(transfer = "pq", avg = 0.5))
  }

  @Test
  fun dolbyVisionProfilesWinOverPq() {
    for (profile in listOf(5, 7, 8)) {
      assertEquals(HDRFormat.DOLBY_VISION, classify(transfer = "pq", profile = profile))
      // DV 同样可能带 HDR10+ 字段，仍应优先判 DV
      assertEquals(
        HDRFormat.DOLBY_VISION,
        classify(transfer = "pq", profile = profile, maxR = 1000.0, avg = 100.0),
      )
    }
    assertEquals(HDRFormat.DOLBY_VISION, classify(transfer = "hlg", profile = 8))
  }

  @Test
  fun dolbyVisionColormatrixIsFallback() {
    assertEquals(HDRFormat.DOLBY_VISION, classify(transfer = "pq", colormatrix = "dolbyvision"))
    assertEquals(HDRFormat.DOLBY_VISION, classify(transfer = null, colormatrix = "DolbyVision"))
  }

  @Test
  fun nonDolbyColormatrixDoesNotTriggerDolbyVision() {
    assertEquals(HDRFormat.HDR10, classify(transfer = "pq", colormatrix = "bt.2020-ncl"))
  }

  @Test
  fun media3ClassificationFollowsPriority() {
    // DV codec 优先于 PQ / HLG
    assertEquals(HDRFormat.DOLBY_VISION, classifyMedia3HdrFormat(isDolbyVision = true, isPq = true, isHlg = false))
    assertEquals(HDRFormat.DOLBY_VISION, classifyMedia3HdrFormat(isDolbyVision = true, isPq = false, isHlg = true))
    assertEquals(HDRFormat.HLG, classifyMedia3HdrFormat(isDolbyVision = false, isPq = true, isHlg = true))
    // Media3 读不到 HDR10+ 动态元数据：PQ 非 DV 只能判 HDR10，不得猜测 HDR10+
    assertEquals(HDRFormat.HDR10, classifyMedia3HdrFormat(isDolbyVision = false, isPq = true, isHlg = false))
    assertEquals(HDRFormat.SDR, classifyMedia3HdrFormat(isDolbyVision = false, isPq = false, isHlg = false))
  }

  @Test
  fun badgeLabelsMatchSpec() {
    assertEquals("DOLBY VISION", HDRFormat.DOLBY_VISION.badgeLabel)
    assertEquals("HDR10+", HDRFormat.HDR10_PLUS.badgeLabel)
    assertEquals("HDR10", HDRFormat.HDR10.badgeLabel)
    assertEquals("HLG", HDRFormat.HLG.badgeLabel)
    assertEquals(null, HDRFormat.SDR.badgeLabel)
    assertEquals(null, HDRFormat.UNKNOWN.badgeLabel)
  }
}
