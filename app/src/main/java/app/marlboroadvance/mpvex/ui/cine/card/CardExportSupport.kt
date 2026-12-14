package app.marlboroadvance.mpvex.ui.cine.card

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.marlboroadvance.mpvex.domain.emby.EmbyClient
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.EmbyPerson
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyImageLoader
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 「生成卡片」两套 UI（Cine / 经典）共用的导出工具。
 *
 * 这里只放**与界面无关**的东西：图怎么解码、文件叫什么名、演员头像取哪几个。
 * 版式与交互各自留在自己的面板里 —— Cine 用玻璃质感，经典用 M3，
 * 但导出的成品必须是同一套像素规则，否则同一条片子在两套 UI 下存出来的图不一样。
 */

/**
 * 预览区横滑切换模板：正数向外、负数往前，**到头回卷**。
 *
 * [step] 是手势累计位移换算出来的档数（约 90px 一档）；放在共用文件里，
 * 两套 UI 才不会出现「Cine 能滑、经典滑不动」的分叉。
 */
internal fun shiftCardStyle(current: CineCardStyle, step: Int): CineCardStyle {
  val entries = CineCardStyle.entries
  val from = entries.indexOf(current)
  val to = (from + step % entries.size + entries.size) % entries.size
  return entries[to]
}

/**
 * 解码卡片用的图：限制最大边长，避免把 4K 原图整张读进内存。
 *
 * `inSampleSize` 是 2 的幂，先按目标宽度算出采样倍率再解码 —— 卡片最大只要 1920 高，
 * 再大的原图对成品没有任何帮助，只多占内存。
 */
internal fun decodeCardBitmap(bytes: ByteArray): Bitmap? = decodeCapped(bytes, CARD_DECODE_WIDTH, CARD_DECODE_HEIGHT)

/**
 * 演员头像单独一档解码上限。
 *
 * 头像在卡片上最大只画 100px 直径，按 1400 宽解码等于白占 20 倍内存 ——
 * 十来个演员叠加起来会直接把 Bitmap 池打满。
 */
internal fun decodeAvatarBitmap(bytes: ByteArray): Bitmap? = decodeCapped(bytes, AVATAR_DECODE_SIZE, AVATAR_DECODE_SIZE)

private fun decodeCapped(bytes: ByteArray, maxWidth: Int, maxHeight: Int): Bitmap? {
  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
  var sample = 1
  while (
    bounds.outWidth / (sample * 2) >= maxWidth ||
    bounds.outHeight / (sample * 2) >= maxHeight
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

/** 卡片上最多画几个演员头像（再多一排就挤了） */
internal const val CARD_CAST_LIMIT = 5

/**
 * 挑出要上卡的演员。
 *
 * 优先 `Actor`；一个演员都没有（纪录片、演唱会）时才退回「任何有名字的人」。
 * 导演**不**混进来：卡片上导演已经有单独一行，同一个人出现两次很怪。
 */
internal fun cardCastPeople(item: EmbyItem, limit: Int = CARD_CAST_LIMIT): List<EmbyPerson> {
  val all = item.People.orEmpty().filter { !it.Name.isNullOrBlank() }
  val actors = all.filter { it.Type.equals("Actor", ignoreCase = true) }
  return actors.ifEmpty { all }.take(limit)
}

/**
 * 下载并解码演员头像。
 *
 * ⚠️ 只能在协程里调用（[EmbyImageLoader.downloadBytes] 是 suspend 的），
 * 且调用方应放在 `Dispatchers.IO`。最多 5 个额外请求，虽然是网络，但都是小图。
 * 单张失败只让那个人退化成「首字圆片」，绝不让整张卡片渲染失败。
 */
internal suspend fun loadCardCast(server: EmbyServer, people: List<EmbyPerson>): List<CineCardPerson> =
  people.map { person ->
    val avatar = person.Id
      ?.let { id -> EmbyClient.imageUrl(server, id, "Primary", person.PrimaryImageTag, 240) }
      ?.let { url -> EmbyImageLoader.downloadBytes(url)?.let(::decodeAvatarBitmap) }
    CineCardPerson(name = person.Name.orEmpty(), avatar = avatar)
  }

/** 卡片里图的最大用途是 1080 宽满版，解码到 1400 已经有余量 */
private const val CARD_DECODE_WIDTH = 1400
private const val CARD_DECODE_HEIGHT = 2000

/** 头像在卡片上的最大直径 100px，解码到 320 足够 3x 屏 */
private const val AVATAR_DECODE_SIZE = 320
