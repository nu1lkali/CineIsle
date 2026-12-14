package app.marlboroadvance.mpvex.ui.cine.card

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 「生成卡片」两套 UI（Cine / 经典）共用的导出工具。
 *
 * 这里只放**与界面无关**的东西：图怎么解码、文件叫什么名。
 * 版式与交互各自留在自己的面板里 —— Cine 用玻璃质感，经典用 M3，
 * 但导出的成品必须是同一套像素规则，否则同一条片子在两套 UI 下存出来的图不一样。
 */

/**
 * 解码卡片用的图：限制最大边长，避免把 4K 原图整张读进内存。
 *
 * `inSampleSize` 是 2 的幂，先按目标宽度算出采样倍率再解码 —— 卡片最大只要 1920 高，
 * 再大的原图对成品没有任何帮助，只多占内存。
 */
internal fun decodeCardBitmap(bytes: ByteArray): Bitmap? {
  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
  var sample = 1
  while (
    bounds.outWidth / (sample * 2) >= CARD_DECODE_WIDTH ||
    bounds.outHeight / (sample * 2) >= CARD_DECODE_HEIGHT
  ) {
    sample *= 2
  }
  val options = BitmapFactory.Options().apply {
    inSampleSize = sample
    inPreferredConfig = Bitmap.Config.ARGB_8888
  }
  return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }.getOrNull()
}

/**
 * 相册文件名：`<片名>_card_20261214_101500.png`。
 *
 * 用 ASCII 的 `card` 而不是「卡片」：文件名要经过 MediaStore 与各家相册，
 * 混排中文不是所有 provider 都稳；片名本身保持原样（用户认的就是它）。
 */
internal fun cardFileName(title: String): String {
  val safe = title
    .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
    .trim('_')
    .take(40)
    .ifBlank { "media" }
  val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
  return "${safe}_card_$stamp.png"
}

/** 卡片里图的最大用途是 1080 宽满版，解码到 1400 已经有余量 */
private const val CARD_DECODE_WIDTH = 1400
private const val CARD_DECODE_HEIGHT = 2000
