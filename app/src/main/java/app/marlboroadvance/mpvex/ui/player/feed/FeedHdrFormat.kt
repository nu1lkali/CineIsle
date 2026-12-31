package app.marlboroadvance.mpvex.ui.player.feed

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import app.marlboroadvance.mpvex.ui.player.HDRFormat
import app.marlboroadvance.mpvex.ui.player.classifyMedia3HdrFormat

/**
 * 内置内核（Media3 ExoPlayer）的片源 HDR 归类。
 *
 * `Format.colorInfo` 只在轨道映射完成后才有值，之前返回 [HDRFormat.UNKNOWN]（不显示徽标）。
 * DV 优先看 codec 标识（dvhe / dvh1 / dav1），PQ / HLG 看 `ColorInfo.colorTransfer`；
 * Media3 没有 HDR10+ 动态元数据，PQ 非 DV 一律降级为 HDR10，不猜测 HDR10+。
 */
internal fun detectMedia3HdrFormat(format: Format?): HDRFormat {
  if (format == null) return HDRFormat.UNKNOWN
  val sampleMimeType = format.sampleMimeType ?: return HDRFormat.UNKNOWN
  if (!runCatching { MimeTypes.isVideo(sampleMimeType) }.getOrDefault(false)) {
    return HDRFormat.UNKNOWN
  }
  val isDolbyVision =
    runCatching { MimeTypes.isDolbyVisionCodec(sampleMimeType, format.codecs) }.getOrDefault(false)
  if (isDolbyVision) return HDRFormat.DOLBY_VISION

  val transfer = format.colorInfo?.colorTransfer ?: return HDRFormat.UNKNOWN
  return classifyMedia3HdrFormat(
    isDolbyVision = false,
    isPq = transfer == C.COLOR_TRANSFER_ST2084,
    isHlg = transfer == C.COLOR_TRANSFER_HLG,
  )
}
