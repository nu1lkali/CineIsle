package app.marlboroadvance.mpvex.ui.cine.card

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.domain.emby.EmbyTicks
import app.marlboroadvance.mpvex.ui.cine.CineMediaUi
import kotlin.math.max
import kotlin.math.min

/**
 * 「生成卡片」的样式表 —— 10 个**排版结构互不相同**的模板家族。
 *
 * ## 为什么用固定像素而不是 dp
 * 卡片是导出物，不看屏幕尺寸：成品要能直接发出去，长边一律按像素定死。
 * 如果用 dp 再乘 density，同一张卡片在 2x 和 3x 手机上导出的清晰度就不一样了。
 *
 * ## 为什么宽高各不相同
 * 「换风格」如果只是换色块位置，用户看着还是同一张卡。这里连**画布比例**一起换：
 * 电影票是横的、窗口卡是 10:9、推文卡接近方形 —— 结构差异先从比例开始。
 *
 * @param labelRes 样式名（样式选择器上显示）
 */
internal enum class CineCardStyle(
  val labelRes: Int,
  val width: Int,
  val height: Int,
) {
  /** 海报：整张封面铺满 + 底部压暗 + 大字标题（默认样式） */
  Poster(R.string.cine_card_style_poster, 1080, 1620),

  /** 电影票：纸质票根，右侧存根 + 虚线撕口 + 条码 */
  Ticket(R.string.cine_card_style_ticket, 1620, 1024),

  /** 毛玻璃：虚化背景 + 半透明面板 + 圆角缩略图 */
  Glass(R.string.cine_card_style_glass, 1080, 1440),

  /** 午夜：近黑底 + 香槟细线 + 居中排版 + 星级 */
  Midnight(R.string.cine_card_style_midnight, 1080, 1350),

  /** 纸感：暖白纸 + 衬线大字 + 右侧键值栏 */
  Paper(R.string.cine_card_style_paper, 1080, 1500),

  /** 大字：高饱和色块 + 巨型标题 + 深色信息带 */
  Bold(R.string.cine_card_style_bold, 1080, 1350),

  /** 粗野：厚黑边 + 硬投影 + 荧光块 + 条码 */
  Brutal(R.string.cine_card_style_brutal, 1080, 1350),

  /** 窗口：桌面窗口外壳 + 标题栏红绿灯 + 状态栏 */
  Window(R.string.cine_card_style_window, 1200, 1080),

  /** 推文（亮）：社交动态卡，浅色 */
  TweetLight(R.string.cine_card_style_tweet_light, 1080, 1180),

  /** 推文（暗）：社交动态卡，深色 */
  TweetDark(R.string.cine_card_style_tweet_dark, 1080, 1180),
  ;

  /** 宽 / 高，预览按它算高宽比 */
  val ratio: Float get() = width.toFloat() / height.toFloat()
}

/**
 * 卡片上的字段标签（`年份` / `导演` …）。
 *
 * 由调用方用 `stringResource` 取，渲染器保持纯函数 —— 卡片是导出的图片，
 * 英文界面下不该冒出一堆中文标签。
 */
internal data class CineCardLabels(
  val year: String,
  val runtime: String,
  val genre: String,
  val rating: String,
  val director: String,
  val studio: String,
)

/**
 * 卡片上的一个演员：姓名 + 圆形头像。
 *
 * [avatar] 为 null 是常态（Emby 上很多人没上传头像），版式会退化成「首字圆片」，
 * 不能因为缺图就把这一格删掉 —— 一排人头里少一个比画个空圆更难看。
 */
internal data class CineCardPerson(
  val name: String,
  val avatar: Bitmap?,
)

/**
 * 一张卡片要用的全部文案与图。
 *
 * 全部字段**都可能为空**：Emby 上有的条目就是没有年份、没有评分、没有演职员。
 * 版式里每一项都是「有才画」，绝不写「未知」占位 —— 一张卡片上出现三个「未知」，
 * 用户只会觉得这功能坏了。
 */
internal data class CineCardContent(
  val title: String,
  /** 左上角那行身份：`电影` / `剧集` / `S1 · E4` */
  val kicker: String,
  /** 单集的剧名（让它知道这是哪部剧里的第几集） */
  val series: String?,
  val year: String?,
  /** `剧情 / 冒险`（最多三个） */
  val genres: String?,
  /** `1 小时 47 分` */
  val runtime: String?,
  /** `7.8` */
  val rating: String?,
  /** `4K HDR` 这类画质角标 */
  val badge: String?,
  val director: String?,
  val studio: String?,
  /** 竖版封面（已按 [blurCover] 处理过） */
  val cover: Bitmap?,
  /** 横版背景图（毛玻璃 / 窗口版式用） */
  val backdrop: Bitmap?,
  /** 主演（最多 [CARD_CAST_LIMIT] 个） */
  val cast: List<CineCardPerson> = emptyList(),
  val blurCover: Boolean,
  val labels: CineCardLabels,
  val brand: String,
  /**
   * 番号 / 编号（`GVH-892` 这类）。从标题前缀里抽出来，**从标题里删掉**，
   * 版式可以把它单独当大字排 —— 否则标题第一行永远是那串编号，等于浪费一行。
   * 非此类条目为 null，版式按「没有就不画」处理。
   */
  val code: String? = null,
) {
  /** `2023 · 剧情 / 冒险 · 1 小时 47 分`（缺项自动消失） */
  val meta: String
    get() = listOfNotNull(year, genres, runtime).joinToString(" · ")

  /** 没有 [meta] 时的兜底：宁可只写身份，也不留空行 */
  val metaOrKicker: String
    get() = meta.ifBlank { kicker }

  /** 0..5 的星值（Emby 是 10 分制），取不到返回 null */
  val stars: Float?
    get() = rating?.toFloatOrNull()?.let { (it / 2f).coerceIn(0f, 5f) }
}

/**
 * `CineMediaUi` → [CineCardContent]。
 *
 * 图在这里就模糊好：卡片可能一次渲染多遍（换样式），把模糊留在渲染里会重复做
 * 降采样 + 上采样，1080 宽的图换十几次样式很卡。
 */
internal fun buildCardContent(
  media: CineMediaUi,
  poster: Bitmap?,
  backdrop: Bitmap?,
  blurCover: Boolean,
  labels: CineCardLabels,
  cast: List<CineCardPerson> = emptyList(),
): CineCardContent {
  val item = media.item
  val genres = item.Genres
    .asSequence()
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .take(3)
    .joinToString(" / ")
    .takeUnless { it.isBlank() }
  val director = item.People.orEmpty()
    .firstOrNull {
      it.Type.equals("Director", ignoreCase = true) && !it.Name.isNullOrBlank()
    }
    ?.Name
  val studio = item.Studios.orEmpty()
    .firstOrNull { !it.Name.isNullOrBlank() }
    ?.Name
  val isEpisode = item.Type.equals("Episode", ignoreCase = true)
  val (code, title) = splitCode(media.wideTitle)
  // 两种图各归其位：cover 恒为竖版 Primary（海报），backdrop 恒为横版 fanart。
  // 具体某个图位用哪张，交给渲染时的 coverFor(框比例) 判定 —— 不能在这里揉成一张，
  // 否则竖框会塞进横 fanart（上下留白），横框会塞进竖海报（裁到认不出）。
  val primaryArt = poster ?: backdrop

  return CineCardContent(
    title = title,
    code = code,
    kicker = if (isEpisode) media.episodeTag else media.typeLabel,
    series = if (isEpisode) item.SeriesName?.takeUnless { it.isBlank() } else null,
    year = item.ProductionYear?.toString(),
    genres = genres,
    runtime = runtimeLabel(item.RunTimeTicks),
    rating = item.CommunityRating?.let { "%.1f".format(it) },
    badge = media.badge?.text,
    director = director,
    studio = studio,
    cover = if (blurCover && primaryArt != null) softBlur(primaryArt) else primaryArt,
    backdrop = if (blurCover && backdrop != null) softBlur(backdrop, 12) else backdrop,
    cast = cast,
    blurCover = blurCover,
    labels = labels,
    brand = CARD_BRAND,
  )
}

/** 卡片上的产品署名。写成常量而不是 string 资源：它是标识，不参与本地化 */
private const val CARD_BRAND = "CINEISLE"

/**
 * 标题前缀里的番号：`GVH-892` / `abp123` / `SSIS 001`。
 *
 * 只认**行首**且后面紧跟空白或结束，避免把 `Blade Runner 2049` 这类正常片名当编号。
 */
private val CODE_PATTERN = Regex("""^([A-Za-z]{2,6})[\s\-_]?(\d{2,5})(?=$|[\s\-_：:·，,】\[])""")

/**
 * 拆出番号与正文标题。
 *
 * @return 编号（统一成「字母-数字」大写形式）与去掉编号后的标题；抽不到时编号为 null、
 *   标题原样返回。正文只剩空串时退回原标题 —— 有些条目的标题就是一个编号。
 */
private fun splitCode(raw: String): Pair<String?, String> {
  val match = CODE_PATTERN.find(raw.trim()) ?: return null to raw
  val code = "${match.groupValues[1].uppercase()}-${match.groupValues[2]}"
  val rest = raw.trim()
    .substring(match.range.last + 1)
    .trimStart(' ', '-', '_', '：', ':', '·', '，', ',', '【', '[')
  return code to rest.ifBlank { raw }
}

/** `1 小时 47 分` / `47 分钟`；取不到时长返回 null */
private fun runtimeLabel(ticks: Long?): String? {
  val totalMinutes = EmbyTicks.ticksToSeconds(ticks ?: 0L) / 60
  if (totalMinutes <= 0) return null
  val hours = totalMinutes / 60
  val minutes = totalMinutes % 60
  return when {
    hours > 0 && minutes > 0 -> "$hours 小时 $minutes 分"
    hours > 0 -> "$hours 小时"
    else -> "$minutes 分钟"
  }
}

/**
 * 把一张卡片画成 [Bitmap]（1080 级成品，可直接保存 / 分享）。
 *
 * ⚠️ 必须在后台线程调用：一次渲染要建 1080×1920 的位图 + 十几次文字测量，
 * 放主线程会掉帧。调用方见 [CineCardComposerSheet]。
 */
internal object CineCardRenderer {
  fun render(style: CineCardStyle, content: CineCardContent): Bitmap {
    val bitmap = Bitmap.createBitmap(style.width, style.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val accent = accentOf(content.cover ?: content.backdrop)
    when (style) {
      CineCardStyle.Poster -> canvas.drawPosterCard(style.width, style.height, content, accent)
      CineCardStyle.Ticket -> canvas.drawTicketCard(style.width, style.height, content, accent)
      CineCardStyle.Glass -> canvas.drawGlassCard(style.width, style.height, content, accent)
      CineCardStyle.Midnight -> canvas.drawMidnightCard(style.width, style.height, content, accent)
      CineCardStyle.Paper -> canvas.drawPaperCard(style.width, style.height, content, accent)
      CineCardStyle.Bold -> canvas.drawBoldCard(style.width, style.height, content, accent)
      CineCardStyle.Brutal -> canvas.drawBrutalCard(style.width, style.height, content, accent)
      CineCardStyle.Window -> canvas.drawWindowCard(style.width, style.height, content, accent)
      CineCardStyle.TweetLight -> canvas.drawTweetCard(style.width, style.height, content, accent, dark = false)
      CineCardStyle.TweetDark -> canvas.drawTweetCard(style.width, style.height, content, accent, dark = true)
    }
    return bitmap
  }
}

// ───────────────────────────── 各风格版式 ─────────────────────────────

/**
 * 按目标图框比例挑图：横框用 fanart（横版），竖框 / 近方形用 Primary（竖海报）。
 * 缺哪张就用另一张兜底。
 *
 * 阈值取 1.25 而不是 1.0：推文图框近方形（470×420），塞横 fanart 会上下留白，
 * 塞竖海报反而能占住大部分；只有明显横的框（大字横幅 / 粗野大图）才交给 fanart。
 */
private fun CineCardContent.coverFor(dst: RectF): Bitmap? {
  val wide = dst.width() > dst.height() * 1.25f
  return if (wide) (backdrop ?: cover) else (cover ?: backdrop)
}

/**
 * 1 · 海报：图铺满，底部压暗，标题压在图上。
 *
 * ⚠️ 文字块**从底部往上堆**：先定品牌行，再往上排导演 → meta → 标题。
 * 老写法从上往下写死基线，两行标题 + 两行 meta 时最后一行会被挤出画面。
 */
private fun Canvas.drawPosterCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(INK_DEEP)
  val art = c.coverFor(RectF(0f, 0f, fw, fh))
  if (art != null) {
    drawCoverSlot(art, RectF(0f, 0f, fw, fh), 0f, accent)
  } else {
    vGradient(0f, fh, darken(accent, 0.5f), INK_DEEP)
  }
  // 顶部压一点暗，只为了让角标读得出来；底部才是重压
  vGradient(0f, fh * 0.22f, argb(0.55f, Color.BLACK), Color.TRANSPARENT)
  vGradient(h * 0.36f, fh, Color.TRANSPARENT, argb(0.95f, Color.BLACK))

  val pad = 76f
  drawKickerChip(c.kicker, pad, 88f, accent)
  c.badge?.let {
    val badgePaint = textPaint(30f, argb(0.85f, Color.WHITE), SANS_MEDIUM, 0.14f)
    badgePaint.textAlign = Paint.Align.RIGHT
    drawText(it.uppercase(), fw - pad, 88f + 38f, badgePaint)
  }

  val metaPaint = textPaint(36f, argb(0.86f, Color.WHITE), SANS_MEDIUM, 0.05f)
  val dirPaint = textPaint(30f, argb(0.62f, Color.WHITE), SANS_NORMAL, 0.04f)
  val metaGap = metaPaint.textSize * 1.26f
  val contentW = fw - pad * 2
  val title = fitTitle(c.title, POSTER_TITLE, contentW, gapFactor = 1.18f)
  val metaLines = wrapLines(c.metaOrKicker, metaPaint, contentW, 2)

  val brandBaseline = fh - 84f
  // 从下往上：品牌行 → 导演 → meta → 标题 →（有番号时）番号行
  var cursor = brandBaseline - 56f
  val directorBaseline = c.director?.let { cursor.also { cursor -= 48f } }
  val metaLast = cursor
  val metaFirst = metaLast - (metaLines.size - 1) * metaGap
  val titleLast = metaFirst - 66f
  val titleFirst = titleLast - title.drop
  val codeBaseline = titleFirst - title.size * 0.98f - 34f

  // 演员头像：海报上半部本来就是空的，正好站一排人。放不下就整排不画，
  // 免得压在标题上面
  if (c.cast.isNotEmpty()) {
    val blockH = 96f * (1f + 0.27f * 2f)
    val ceiling = if (c.code != null) codeBaseline - 30f else titleFirst - 60f
    val castTop = ceiling - blockH
    if (castTop > 240f) {
      drawCastRow(
        c.cast, pad, castTop, 96f, 24f, contentW, 5,
        argb(0.34f, Color.WHITE), argb(0.74f, Color.WHITE), true,
      )
    }
  }

  // 番号单独一行（参考图的做法）：它是这张卡最硬的识别特征，塞在标题里等于白占一行
  c.code?.let {
    val codePaint = textPaint(title.size * 0.46f, accent, SANS_BOLD, 0.12f)
    drawText(it, pad, codeBaseline, codePaint)
    drawRect(pad, titleFirst - title.size * 0.92f, pad + 96f, titleFirst - title.size * 0.92f + 8f, fill(accent))
  } ?: drawRect(pad, titleFirst - title.size * 0.92f, pad + 96f, titleFirst - title.size * 0.92f + 8f, fill(accent))

  drawTitle(title, pad, titleFirst)
  drawLines(metaLines, pad, metaFirst, metaGap, metaPaint)
  directorBaseline?.let { baseline ->
    drawText(
      ellipsize("${c.labels.director} ${c.director}", dirPaint, contentW),
      pad,
      baseline,
      dirPaint,
    )
  }

  drawText(c.brand, pad, brandBaseline, textPaint(26f, argb(0.55f, Color.WHITE), SANS_MEDIUM, 0.34f))
  c.stars?.let {
    drawStars(
      fw - pad - 34f * 1.12f * 5f, brandBaseline - 66f, it, 34f,
      accent, argb(0.28f, Color.WHITE),
    )
  }
  c.rating?.let {
    val paint = textPaint(58f, accent, SANS_BOLD)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it, fw - pad, brandBaseline, paint)
  }
}

/** 2 · 电影票：纸票 + 虚线撕口 + 右侧存根 */
private fun Canvas.drawTicketCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(PAPER)
  drawRect(0f, 0f, fw, 14f, fill(accent))

  val stubX = fw * 0.705f
  drawRect(stubX, 0f, fw, fh, fill(PAPER_DEEP))
  drawDashedLine(stubX, 44f, stubX, fh - 44f, argb(0.35f, INK), 3f, 18f, 14f)
  // 撕口：上下半圆缺口，颜色取票外底色，看起来像被咬掉一口
  drawCircle(stubX, 0f, 46f, fill(OUTSIDE))
  drawCircle(stubX, fh, 46f, fill(OUTSIDE))

  val pad = 84f
  val contentRight = stubX - pad
  val contentW = contentRight - pad
  drawText(c.kicker.uppercase(), pad, 150f, textPaint(28f, argb(0.62f, INK), SANS_MEDIUM, 0.24f))
  (c.code ?: c.badge)?.let {
    val paint = textPaint(28f, darken(accent, 0.7f), SANS_MEDIUM, 0.16f)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it, contentRight, 150f, paint)
  }

  val title = fitTitle(
    c.title, TICKET_TITLE, contentW,
    typeface = SERIF_BOLD, color = INK, gapFactor = 1.2f,
  )
  drawTitle(title, pad, 300f, SERIF_BOLD, INK)

  // 标题块下沿 → 剧名（有才画）→ 演员头像 → 撕口虚线，位置随行数走，不写死
  var baseline = 300f + title.drop + 40f
  c.series?.let {
    baseline = drawParagraph(
      it, pad, baseline, contentW, textPaint(30f, argb(0.55f, INK), SERIF_ITALIC), 1,
    )
  }
  if (c.cast.isNotEmpty()) {
    val castTop = baseline + 22f
    val used = drawCastRow(
      c.cast, pad, castTop, 84f, 20f, contentW, 5,
      argb(0.18f, INK), argb(0.58f, INK), true,
    )
    if (used > 0f) baseline = castTop + used
  }
  val ruleY = max(baseline + 24f, 560f)
  drawDashedLine(pad, ruleY, contentRight, ruleY, argb(0.28f, INK), 2.5f, 14f, 12f)
  // 信息格：两列（缺项跳过，不留空位）
  val cells = listOfNotNull(
    c.year?.let { c.labels.year to it },
    c.runtime?.let { c.labels.runtime to it },
    c.genres?.let { c.labels.genre to it },
    c.rating?.let { c.labels.rating to it },
  )
  if (cells.isNotEmpty()) {
    val cellW = contentW / 2f
    val startY = ruleY + 64f
    // 两行标题 + 演员头像会把起点推到 720 以下，行距必须按余量收缩，
    // 否则第二行的值会踩到「ADMIT ONE」上面那根细线
    val rows = (cells.size + 1) / 2
    val step = if (rows <= 1) {
      112f
    } else {
      min(112f, ((fh - 168f - 46f - startY) / (rows - 1)).coerceAtLeast(84f))
    }
    val labelPaint = textPaint(24f, argb(0.48f, INK), SANS_MEDIUM, 0.14f)
    val valuePaint = textPaint(38f, INK, SANS_MEDIUM)
    cells.forEachIndexed { index, cell ->
      val col = index % 2
      val row = index / 2
      val x = pad + col * cellW
      val y = startY + row * step
      drawText(cell.first, x, y, labelPaint)
      drawText(ellipsize(cell.second, valuePaint, cellW - 24f), x, y + 46f, valuePaint)
    }
  }

  // 票面底部：细线 + 入场行，把中段的空白收住
  drawRect(pad, fh - 142f, contentRight, fh - 140f, fill(argb(0.16f, INK)))
  drawText("ADMIT ONE", pad, fh - 92f, textPaint(34f, argb(0.72f, INK), MONO, 0.34f))

  // 存根：小封面 + 条码 + 品牌
  val thumb = RectF(stubX + 64f, 96f, fw - 64f, 96f + 440f)
  val thumbArt = c.coverFor(thumb)
  drawCoverSlot(thumbArt, thumb, 10f, accent)
  if (thumbArt != null) {
    drawRoundRect(thumb, 10f, 10f, stroke(argb(0.18f, INK), 3f))
  }
  drawBarcode(RectF(stubX + 64f, fh - 250f, fw - 64f, fh - 150f), c.title, argb(0.72f, INK))
  val centerPaint = textPaint(26f, argb(0.55f, INK), SANS_MEDIUM, 0.3f)
  centerPaint.textAlign = Paint.Align.CENTER
  drawText(c.brand, (stubX + fw) / 2f, fh - 104f, centerPaint)
  val stubLabel = textPaint(24f, argb(0.5f, INK), SANS_MEDIUM, 0.2f)
  stubLabel.textAlign = Paint.Align.CENTER
  drawText(c.kicker.uppercase(), (stubX + fw) / 2f, thumb.bottom + 54f, stubLabel)
  c.stars?.let {
    drawStars(
      (stubX + fw) / 2f - 26f * 1.12f * 5f / 2f, thumb.bottom + 132f,
      it, 26f, darken(accent, 0.7f), argb(0.25f, INK),
    )
  }
}

/** 3 · 毛玻璃：虚化背景 + 半透明面板 + 圆角缩略图 */
private fun Canvas.drawGlassCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  val art = c.backdrop ?: c.cover
  if (art != null) {
    // 面板后面必须是糊的，否则半透明层会和背景细节打架
    drawCover(softBlur(art, 26), RectF(0f, 0f, fw, fh))
  } else {
    vGradient(0f, fh, darken(accent, 0.45f), INK_DEEP)
  }
  drawRect(0f, 0f, fw, fh, fill(argb(0.38f, Color.BLACK)))
  vGradient(0f, fh * 0.30f, argb(0.34f, Color.BLACK), Color.TRANSPARENT)
  // 面板那一段再压一层：否则遇到亮底封面，白字会飘
  vGradient(fh * 0.42f, fh, Color.TRANSPARENT, argb(0.46f, Color.BLACK))

  val pad = 64f
  val topLine = listOfNotNull(c.code, c.kicker.takeUnless { it.isBlank() }).joinToString("  ·  ")
  drawText(topLine.uppercase(), pad, 118f, textPaint(26f, argb(0.82f, Color.WHITE), SANS_MEDIUM, 0.26f))
  val brandTop = textPaint(26f, argb(0.82f, Color.WHITE), SANS_MEDIUM, 0.26f)
  brandTop.textAlign = Paint.Align.RIGHT
  drawText(c.brand, fw - pad, 118f, brandTop)

  val panel = RectF(pad, fh - 660f, fw - pad, fh - pad)
  drawRoundRect(panel, 40f, 40f, fill(argb(0.16f, Color.WHITE)))
  drawRoundRect(panel, 40f, 40f, stroke(argb(0.30f, Color.WHITE), 2f))
  // 顶部一条高光：玻璃感全靠它
  drawLine(panel.left + 40f, panel.top + 1.5f, panel.right - 40f, panel.top + 1.5f, stroke(argb(0.55f, Color.WHITE), 2f))

  val thumb = RectF(panel.left + 44f, panel.top + 44f, panel.left + 344f, panel.top + 474f)
  drawCoverSlot(c.coverFor(thumb), thumb, 26f, accent)
  drawRoundRect(thumb, 26f, 26f, stroke(argb(0.28f, Color.WHITE), 2f))

  val textX = thumb.right + 44f
  val textW = panel.right - 44f - textX
  val title = fitTitle(c.title, GLASS_TITLE, textW, gapFactor = 1.2f)
  val titleFirst = panel.top + 44f + title.size * 0.95f
  drawTitle(title, textX, titleFirst)

  val metaTop = titleFirst + title.drop + title.size * 1.2f + 6f
  val metaPaint = textPaint(30f, argb(0.82f, Color.WHITE), SANS_MEDIUM, 0.04f)
  val metaLines = wrapLines(c.meta, metaPaint, textW, 2)
  drawLines(metaLines, textX, metaTop, metaPaint.textSize * 1.26f, metaPaint)

  val pillTop = panel.bottom - 108f
  // 演员头像站在胶囊上方；有头像时演职员小字要让位（宁可少一行字，也不能叠上去）
  val castBlockH = 88f * (1f + 0.27f * 2f)
  val castTop = pillTop - 28f - castBlockH
  if (c.cast.isNotEmpty()) {
    drawCastRow(
      c.cast, textX, castTop, 88f, 22f, textW, 4,
      argb(0.34f, Color.WHITE), argb(0.76f, Color.WHITE), true,
    )
  }
  // 演职员：面板下半部空着太亏，补两行小字（放不下就不画，绝不去挤别人）
  val extraPaint = textPaint(26f, argb(0.62f, Color.WHITE), SANS_MEDIUM, 0.04f)
  val extra = listOfNotNull(
    c.director?.let { "${c.labels.director} $it" },
    c.studio?.let { "${c.labels.studio} $it" },
  )
  val extraLimit = if (c.cast.isNotEmpty()) castTop - 24f else pillTop - 30f
  var extraY = metaTop + metaLines.size * metaPaint.textSize * 1.26f + 32f
  extra.forEach { line ->
    if (extraY < extraLimit) {
      drawText(ellipsize(line, extraPaint, textW), textX, extraY, extraPaint)
      extraY += 40f
    }
  }

  // 底部一颗玻璃胶囊：星级 + 评分 + 年份，全挤一行，宽度超了就省略
  val pillH = 64f
  val pillText = listOfNotNull(
    c.rating?.let { "★ $it" },
    c.year,
    c.runtime,
    c.genres,
  ).joinToString("  ·  ")
  if (pillText.isNotBlank()) {
    val pillPaint = textPaint(28f, argb(0.92f, Color.WHITE), SANS_MEDIUM, 0.04f)
    val label = ellipsize(pillText, pillPaint, textW - 48f)
    val pillW = pillPaint.measureText(label) + 52f
    val pill = RectF(textX, pillTop, textX + min(pillW, textW), pillTop + pillH)
    drawRoundRect(pill, pillH / 2f, pillH / 2f, fill(argb(0.20f, Color.WHITE)))
    drawRoundRect(pill, pillH / 2f, pillH / 2f, stroke(argb(0.40f, Color.WHITE), 2f))
    drawText(label, pill.left + 26f, pill.top + 42f, pillPaint)
  }
}

/** 4 · 午夜：近黑底 + 香槟细线 + 居中排版 + 星级 */
private fun Canvas.drawMidnightCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(MIDNIGHT_BG)
  vGradient(0f, fh, 0xFF101014.toInt(), 0xFF050506.toInt())

  drawRect(RectF(40f, 40f, fw - 40f, fh - 40f), stroke(argb(0.20f, accent), 2f))

  val brandPaint = textPaint(24f, argb(0.52f, Color.WHITE), SANS_MEDIUM, 0.44f)
  brandPaint.textAlign = Paint.Align.CENTER
  drawText(c.brand, fw / 2f, 120f, brandPaint)

  // 封面从 452 收窄到 420：给下面的标题 + 演员头像腾出 48px，
  // 否则「两行标题 + 一排头像」会顶到香槟细线
  val coverW = 420f
  val cover = RectF(fw / 2f - coverW / 2f, 178f, fw / 2f + coverW / 2f, 178f + coverW * 1.5f)
  drawCoverSlot(c.coverFor(cover), cover, 0f, accent)
  drawRect(cover, stroke(argb(0.26f, Color.WHITE), 2f))

  // 番号：参考图的「鎏金大字」就在这个位置，比把它塞进标题里显眼得多
  var titleFirst = cover.bottom + 88f
  c.code?.let {
    val codePaint = textPaint(52f, accent, SANS_BOLD, 0.16f)
    codePaint.textAlign = Paint.Align.CENTER
    drawText(it, fw / 2f, titleFirst - 26f, codePaint)
    titleFirst += 58f
  }

  val title = fitTitle(
    c.title, MIDNIGHT_TITLE, fw - 200f,
    typeface = SERIF_BOLD, color = WHITE, gapFactor = 1.22f,
  )
  drawTitle(title, fw / 2f, titleFirst, SERIF_BOLD, WHITE, align = Paint.Align.CENTER)

  val metaTop = titleFirst + title.drop + title.size * 1.22f + 4f
  val metaPaint = textPaint(28f, argb(0.60f, Color.WHITE), SANS_MEDIUM, 0.20f)
  metaPaint.textAlign = Paint.Align.CENTER
  drawParagraph(c.meta, fw / 2f, metaTop, fw - 240f, metaPaint, 1)

  // 演员：居中一排，头像下带名字（用户反馈「午夜看不到头像」——旧的守卫太严，
  // 两行标题时整排都不画了；现在缩到 64px 并只要求放得下这一排）
  val castTop = metaTop + 30f
  if (c.cast.isNotEmpty() && castTop + 100f <= fh - 236f) {
    drawCastRow(
      c.cast, fw / 2f, castTop, 64f, 16f, fw - 200f, 5,
      argb(0.30f, Color.WHITE), argb(0.70f, Color.WHITE), true, Paint.Align.CENTER,
    )
  }

  val ruleY = fh - 232f
  drawRect(fw / 2f - 60f, ruleY, fw / 2f + 60f, ruleY + 1.5f, fill(argb(0.34f, accent)))

  if (c.stars != null || c.rating != null) {
    drawRatingRow(
      c.stars, c.rating, fw / 2f, fh - 150f, 34f,
      accent, argb(0.24f, Color.WHITE), argb(0.86f, Color.WHITE), Paint.Align.CENTER,
    )
  } else {
    c.year?.let {
      val paint = textPaint(34f, argb(0.7f, Color.WHITE), SANS_MEDIUM, 0.2f)
      paint.textAlign = Paint.Align.CENTER
      drawText(it, fw / 2f, fh - 110f, paint)
    }
  }
}

/** 5 · 纸感：暖白纸 + 衬线大字 + 右侧键值栏 */
private fun Canvas.drawPaperCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(PAPER_EDIT)
  val pad = 72f

  drawText(c.kicker.uppercase(), pad, 112f, textPaint(24f, argb(0.5f, INK), SANS_MEDIUM, 0.24f))
  val brandPaint = textPaint(24f, argb(0.5f, INK), SANS_MEDIUM, 0.24f)
  brandPaint.textAlign = Paint.Align.RIGHT
  drawText(c.brand, fw - pad, 112f, brandPaint)
  drawRect(pad, 144f, fw - pad, 146f, fill(argb(0.30f, INK)))

  val title = fitTitle(
    c.title, PAPER_TITLE, fw - pad * 2,
    typeface = SERIF_BOLD, color = INK, gapFactor = 1.18f,
  )
  drawTitle(title, pad, 300f, SERIF_BOLD, INK)

  val seriesTop = 300f + title.drop + title.size * 1.18f + 4f
  c.series?.let {
    drawParagraph(it, pad, seriesTop, fw - pad * 2, textPaint(30f, argb(0.52f, INK), SERIF_ITALIC), 1)
  }

  val cover = RectF(pad, 500f, pad + 400f, 1140f)
  drawCoverSlot(c.coverFor(cover), cover, 0f, accent)
  drawRect(cover, stroke(argb(0.22f, INK), 2f))
  // 番号压一枚印章在封面下沿（参考图「素箋」就是这么处理编号的）
  c.code?.let {
    val stampPaint = textPaint(28f, WHITE, SANS_MEDIUM, 0.10f)
    val stampW = stampPaint.measureText(it) + 40f
    val stamp = RectF(cover.right - stampW - 18f, cover.bottom - 58f, cover.right - 18f, cover.bottom - 6f)
    drawRect(stamp, fill(darken(accent, 0.78f)))
    drawText(it, stamp.left + 20f, stamp.top + 36f, stampPaint)
  }

  val rows = listOfNotNull(
    c.year?.let { c.labels.year to it },
    c.runtime?.let { c.labels.runtime to it },
    c.rating?.let { c.labels.rating to "$it / 10" },
    c.genres?.let { c.labels.genre to it },
    c.director?.let { c.labels.director to it },
    c.studio?.let { c.labels.studio to it },
  )
  if (rows.isNotEmpty()) {
    val x = cover.right + 52f
    val width = fw - pad - x
    val top = 528f
    val step = min(104f, ((fh - 360f - top) / rows.size).coerceAtLeast(78f))
    val labelPaint = textPaint(22f, argb(0.42f, INK), SANS_MEDIUM, 0.18f)
    val valuePaint = textPaint(34f, INK, SANS_MEDIUM)
    rows.forEachIndexed { index, row ->
      val y = top + index * step
      drawText(row.first, x, y, labelPaint)
      drawText(ellipsize(row.second, valuePaint, width), x, y + 40f, valuePaint)
      if (index < rows.lastIndex) {
        drawRect(x, y + step - 22f, x + width, y + step - 21f, fill(argb(0.12f, INK)))
      }
    }
  }

  // 页面底部那块留白正好放一排演员 —— 纸感版式本来就靠留白撑版面，这里补人不显挤
  if (c.cast.isNotEmpty()) {
    drawCastRow(
      c.cast, pad, 1180f, 100f, 26f, fw - pad * 2, 5,
      argb(0.20f, INK), argb(0.58f, INK), true,
    )
  }

  drawRect(pad, fh - 132f, fw - pad, fh - 130f, fill(argb(0.20f, INK)))
  val foot = textPaint(24f, argb(0.44f, INK), SANS_MEDIUM, 0.2f)
  drawText(c.badge?.uppercase() ?: c.kicker.uppercase(), pad, fh - 84f, foot)
  if (c.stars != null || c.rating != null) {
    drawRatingRow(
      c.stars, c.rating, fw - pad, fh - 84f, 26f,
      darken(accent, 0.7f), argb(0.22f, INK), argb(0.44f, INK), Paint.Align.RIGHT,
    )
  } else {
    c.year?.let {
      val paint = textPaint(24f, argb(0.44f, INK), SANS_MEDIUM, 0.2f)
      paint.textAlign = Paint.Align.RIGHT
      drawText(it, fw - pad, fh - 84f, paint)
    }
  }
}

/**
 * 6 · 大字：满幅封面 + 高饱和色带 + 巨型标题。
 *
 * 布局**从底部往上推**，色带的起点再由标题需求倒推（`split`）：
 * 两行标题时色带自动抬高、图区变矮，绝不会出现「标题压着演职员」或反过来。
 */
private fun Canvas.drawBoldCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  val pad = 72f

  val title = fitTitle(
    c.title, BOLD_TITLE, fw - pad * 2,
    typeface = SANS_BLACK, color = INK, gapFactor = 1.04f, transform = { it.uppercase() },
  )
  val metaPaint = textPaint(32f, argb(0.72f, INK), SANS_MEDIUM, 0.02f)
  val creditPaint = textPaint(26f, argb(0.58f, INK), SANS_MEDIUM, 0.06f)
  val credits = listOfNotNull(
    c.director?.let { "${c.labels.director} $it" },
    c.studio?.let { "${c.labels.studio} $it" },
  )

  val brandBaseline = fh - 62f
  // 演员头像带名字要占约 86px：把演职员两行整体上移，别让名字压到品牌行
  val castTop = fh - 178f
  val creditLast = fh - 262f
  val creditFirst = creditLast - (credits.size - 1).coerceAtLeast(0) * 40f
  val metaBaseline = creditFirst - 56f
  val titleLast = metaBaseline - 76f
  val titleFirst = titleLast - title.drop
  // 番号单独占一行（参考图「撞色」的大号编号）；没有番号时不留空
  val codeTop = if (c.code != null) title.size * 0.72f else 0f
  // 接缝必须落在「编号/标题字顶」之上：否则深色字会探到图上，等于糊掉
  val split = min(fh * 0.62f, titleFirst - codeTop - 140f)

  drawColor(BOLD_DARK)
  drawCoverSlot(c.coverFor(RectF(0f, 0f, fw, split)), RectF(0f, 0f, fw, split), 0f, accent)
  // 图与色带的接缝压一道暗：标题第一行贴着接缝，不压会糊在图上
  vGradient(split - 180f, split, Color.TRANSPARENT, argb(0.92f, BOLD_DARK))
  drawRect(0f, split, fw, fh, fill(accent))

  val topPaint = textPaint(26f, argb(0.86f, Color.WHITE), SANS_MEDIUM, 0.26f)
  drawText(c.kicker.uppercase(), pad, 108f, topPaint)
  c.badge?.let {
    val paint = textPaint(26f, argb(0.86f, Color.WHITE), SANS_MEDIUM, 0.20f)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it.uppercase(), fw - pad, 108f, paint)
  }

  c.code?.let {
    val codePaint = textPaint(title.size * 0.78f, darken(accent, 0.55f), SANS_BLACK, 0.02f)
    drawText(it, pad, split + title.size * 0.72f + 20f, codePaint)
  }

  drawTitle(title, pad, titleFirst, SANS_BLACK, INK)
  drawParagraph(c.meta, pad, metaBaseline, fw - pad * 2 - 300f, metaPaint, 1)
  credits.forEachIndexed { index, line ->
    drawText(
      ellipsize(line, creditPaint, fw - pad * 2 - 300f),
      pad,
      creditFirst + index * 40f,
      creditPaint,
    )
  }

  // 演员：色带里空间有限，只画 56px 的头像，但**保留名字**（用户反馈看不到是谁）
  if (c.cast.isNotEmpty()) {
    drawCastRow(
      c.cast, pad, castTop, 56f, 14f, fw - pad * 2 - 320f, 5,
      argb(0.26f, INK), argb(0.58f, INK), true,
    )
  }

  // 星级：大字版原来只有数字，没有星星
  c.stars?.let {
    drawStars(
      fw - pad - 30f * 1.12f * 5f, fh - 132f, it, 30f,
      darken(accent, 0.55f), argb(0.26f, INK),
    )
  }

  drawText(c.brand, pad, brandBaseline, textPaint(24f, argb(0.5f, INK), SANS_MEDIUM, 0.3f))
  c.rating?.let {
    val paint = textPaint(96f, INK, SANS_BLACK)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it, fw - pad, fh - 74f, paint)
    val label = textPaint(22f, argb(0.52f, INK), SANS_MEDIUM, 0.18f)
    label.textAlign = Paint.Align.RIGHT
    drawText(c.labels.rating, fw - pad, fh - 46f, label)
  }
}

/** 7 · 粗野：厚黑边 + 硬投影 + 荧光块 + 条码 */
private fun Canvas.drawBrutalCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(BRUTAL_BG)

  val panel = RectF(56f, 56f, fw - 72f, fh - 72f)
  drawRect(
    RectF(panel.left + 18f, panel.top + 18f, panel.right + 18f, panel.bottom + 18f),
    fill(INK),
  )
  drawRect(panel, fill(BRUTAL_PANEL))
  drawRect(panel, stroke(INK, 8f))

  val barH = 96f
  drawRect(RectF(panel.left, panel.top, panel.right, panel.top + barH), fill(INK))
  val barText = textPaint(26f, WHITE, MONO, 0.18f)
  drawText(
    ellipsize((c.code ?: c.kicker).uppercase(), barText, panel.width() * 0.5f),
    panel.left + 36f,
    panel.top + 62f,
    barText,
  )
  val barBrand = textPaint(26f, BRUTAL_ACID, MONO, 0.18f)
  barBrand.textAlign = Paint.Align.RIGHT
  drawText(c.brand, panel.right - 36f, panel.top + 62f, barBrand)

  val photo = RectF(panel.left + 40f, panel.top + barH + 40f, panel.right - 40f, panel.top + barH + 40f + 500f)
  drawRect(RectF(photo.left + 14f, photo.top + 14f, photo.right + 14f, photo.bottom + 14f), fill(INK))
  drawCoverSlot(c.coverFor(photo), photo, 0f, accent)
  drawRect(photo, stroke(INK, 6f))

  val title = fitTitle(
    c.title, BRUTAL_TITLE, panel.width() - 80f,
    typeface = SANS_BLACK, color = INK, gapFactor = 1.08f,
  )
  val titleFirst = photo.bottom + 92f
  drawTitle(title, panel.left + 40f, titleFirst, SANS_BLACK, INK)

  val metaTop = titleFirst + title.drop + title.size * 1.08f + 8f
  val metaPaint = textPaint(26f, argb(0.62f, INK), MONO, 0.10f)
  drawParagraph(c.metaOrKicker, panel.left + 40f, metaTop, panel.width() - 80f, metaPaint, 1)

  // 荧光块：评分 / 年份，粗野风里唯一允许的「贴纸」
  val chipTop = metaTop + 46f
  val chipText = c.rating?.let { "★ $it" } ?: c.year
  var chipRight = panel.left + 40f
  if (chipText != null) {
    val chipPaint = textPaint(34f, INK, MONO, 0.06f)
    val chipW = chipPaint.measureText(chipText) + 48f
    val chip = RectF(panel.left + 40f, chipTop, panel.left + 40f + chipW, chipTop + 66f)
    chipRight = chip.right
    drawRect(RectF(chip.left + 8f, chip.top + 8f, chip.right + 8f, chip.bottom + 8f), fill(INK))
    drawRect(chip, fill(BRUTAL_ACID))
    drawRect(chip, stroke(INK, 5f))
    drawText(chipText, chip.left + 24f, chip.top + 46f, chipPaint)
  }
  c.stars?.let {
    drawStars(chipRight + 24f, chipTop + 46f, it, 26f, darken(accent, 0.55f), argb(0.28f, INK))
  }

  // 演员先占位（头像 + 名字），标签放它下面；原来是标签先占位，
  // 两行标题时守卫直接把整排演员挤没了
  val castBlockH = 92f * (1f + 0.27f * 2f)
  val castTop = chipTop + 66f + 18f
  val castShown = c.cast.isNotEmpty() && castTop + castBlockH <= panel.bottom - 168f
  if (castShown) {
    drawCastRow(
      c.cast, panel.left + 40f, castTop, 84f, 18f, panel.width() - 80f, 5,
      argb(0.30f, INK), argb(0.62f, INK), true,
    )
  }
  val tagTop = castTop + (if (castShown) castBlockH + 8f else 0f)
  if (tagTop + 62f <= panel.bottom - 96f) {
    drawTagPills(
      splitTags(c.genres), panel.left + 40f, tagTop, panel.width() - 80f,
      26f, INK, BRUTAL_PANEL, INK,
    )
  }

  val barcode = RectF(panel.right - 40f - 300f, panel.bottom - 96f, panel.right - 40f, panel.bottom - 40f)
  drawBarcode(barcode, c.title, argb(0.82f, INK))
  val footPaint = textPaint(22f, argb(0.5f, INK), MONO, 0.16f)
  drawText(ellipsize(c.director ?: c.labels.rating, footPaint, 360f), panel.left + 40f, panel.bottom - 58f, footPaint)
}

/** 8 · 窗口：桌面窗口外壳 + 标题栏红绿灯 + 状态栏 */
private fun Canvas.drawWindowCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  vGradient(0f, fh, darken(accent, 0.52f), 0xFF0B0B10.toInt())
  drawRect(0f, 0f, fw, fh, fill(argb(0.38f, Color.BLACK)))

  val win = RectF(56f, 56f, fw - 56f, fh - 56f)
  drawRoundRect(
    RectF(win.left + 10f, win.top + 18f, win.right + 10f, win.bottom + 18f),
    26f, 26f, fill(argb(0.35f, Color.BLACK)),
  )
  drawRoundRect(win, 26f, 26f, fill(WINDOW_BG))
  drawRoundRect(win, 26f, 26f, stroke(argb(0.16f, Color.WHITE), 2f))

  val barH = 72f
  clipRound(win, 26f) {
    drawRect(RectF(win.left, win.top, win.right, win.top + barH), fill(WINDOW_BAR))
    drawRect(RectF(win.left, win.top + barH - 1.5f, win.right, win.top + barH), fill(argb(0.10f, Color.BLACK)))
  }
  val dots = listOf(0xFFEC6A5E.toInt(), 0xFFF4BF4F.toInt(), 0xFF61C554.toInt())
  dots.forEachIndexed { index, color ->
    drawCircle(win.left + 40f + index * 32f, win.top + 36f, 9f, fill(color))
  }
  val namePaint = textPaint(22f, argb(0.62f, Color.WHITE), MONO, 0.02f)
  namePaint.textAlign = Paint.Align.CENTER
  drawText(
    ellipsize((c.code ?: c.title).lowercase() + ".mkv", namePaint, win.width() * 0.5f),
    win.centerX(),
    win.top + 45f,
    namePaint,
  )

  val cover = RectF(win.left + 48f, win.top + barH + 48f, win.left + 48f + 400f, win.top + barH + 48f + 560f)
  drawCoverSlot(c.coverFor(cover), cover, 12f, accent)
  drawRoundRect(cover, 12f, 12f, stroke(argb(0.14f, Color.WHITE), 2f))

  val textX = cover.right + 48f
  val textW = win.right - 48f - textX
  val title = fitTitle(c.title, WINDOW_TITLE, textW, gapFactor = 1.2f)
  val titleFirst = win.top + barH + 128f
  drawTitle(title, textX, titleFirst)

  val metaTop = titleFirst + title.drop + title.size * 1.2f + 6f
  drawParagraph(c.meta, textX, metaTop, textW, textPaint(28f, argb(0.66f, Color.WHITE), SANS_MEDIUM, 0.04f), 1)

  val ruleY = metaTop + 52f
  drawRect(textX, ruleY, win.right - 48f, ruleY + 1.5f, fill(argb(0.14f, Color.WHITE)))

  val rows = listOfNotNull(
    c.year?.let { c.labels.year to it },
    c.runtime?.let { c.labels.runtime to it },
    c.genres?.let { c.labels.genre to it },
    c.director?.let { c.labels.director to it },
    c.studio?.let { c.labels.studio to it },
  )
  if (rows.isNotEmpty()) {
    val step = min(62f, ((win.bottom - 140f - (ruleY + 40f)) / rows.size).coerceAtLeast(48f))
    val keyPaint = textPaint(22f, argb(0.44f, Color.WHITE), SANS_MEDIUM, 0.14f)
    val valuePaint = textPaint(28f, argb(0.90f, Color.WHITE), SANS_MEDIUM)
    rows.forEachIndexed { index, row ->
      val y = ruleY + 40f + index * step
      drawText(row.first, textX, y, keyPaint)
      drawText(ellipsize(row.second, valuePaint, textW - 120f), textX + 132f, y, valuePaint)
    }
  }

  // 左栏封面下方那块空场：一排演员，正好把窗口的「信息区」填满
  if (c.cast.isNotEmpty()) {
    drawCastRow(
      c.cast, win.left + 48f, cover.bottom + 44f, 88f, 18f, cover.width(), 3,
      argb(0.18f, Color.WHITE), argb(0.70f, Color.WHITE), true,
    )
  }

  val statusY = win.bottom - 84f
  drawRect(win.left + 1.5f, statusY, win.right - 1.5f, statusY + 1.5f, fill(argb(0.12f, Color.WHITE)))
  val statusPaint = textPaint(22f, argb(0.46f, Color.WHITE), MONO, 0.08f)
  drawText(
    ellipsize(listOfNotNull(c.badge, c.year, c.runtime).joinToString("  ·  "), statusPaint, win.width() * 0.6f),
    win.left + 48f,
    statusY + 48f,
    statusPaint,
  )
  c.stars?.let {
    drawStars(
      win.right - 48f - 22f * 1.12f * 5f - 76f, statusY + 48f,
      it, 22f, accent, argb(0.20f, Color.WHITE),
    )
  }
  c.rating?.let {
    val paint = textPaint(26f, accent, MONO, 0.06f)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it, win.right - 48f, statusY + 48f, paint)
  }
}

/** 9 / 10 · 推文：社交动态卡（[dark] 决定亮 / 暗两套配色） */
private fun Canvas.drawTweetCard(
  w: Int,
  h: Int,
  c: CineCardContent,
  accent: Int,
  dark: Boolean,
) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  val bg = if (dark) TWEET_DARK_BG else TWEET_LIGHT_BG
  val card = if (dark) TWEET_DARK_CARD else TWEET_LIGHT_CARD
  val text = if (dark) TWEET_DARK_TEXT else TWEET_LIGHT_TEXT
  val muted = if (dark) TWEET_DARK_MUTED else TWEET_LIGHT_MUTED
  val line = if (dark) TWEET_DARK_LINE else TWEET_LIGHT_LINE

  drawColor(bg)
  val pad = 44f
  val box = RectF(pad, pad, fw - pad, fh - pad)
  drawRoundRect(box, 32f, 32f, fill(card))
  drawRoundRect(box, 32f, 32f, stroke(line, 2f))

  val inner = pad + 40f
  val avatarR = 52f
  val avatarCx = inner + avatarR
  val avatarCy = inner + avatarR
  drawCircle(avatarCx, avatarCy, avatarR, fill(accent))
  val initial = textPaint(46f, INK_DEEP, SANS_BOLD)
  initial.textAlign = Paint.Align.CENTER
  drawText(c.brand.take(1), avatarCx, avatarCy + 16f, initial)

  val nameX = avatarCx + avatarR + 24f
  val namePaint = textPaint(36f, text, SANS_BOLD)
  drawText(c.brand.lowercase().replaceFirstChar { it.uppercase() }, nameX, inner + 48f, namePaint)
  val verifiedX = nameX + namePaint.measureText(c.brand.lowercase().replaceFirstChar { it.uppercase() }) + 24f
  drawCircle(verifiedX, inner + 36f, 13f, fill(accent))
  val check = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = INK_DEEP
    style = Paint.Style.STROKE
    strokeWidth = 3.4f
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
  }
  drawPath(
    Path().apply {
      moveTo(verifiedX - 5.5f, inner + 36f)
      lineTo(verifiedX - 1f, inner + 41f)
      lineTo(verifiedX + 6f, inner + 31f)
    },
    check,
  )

  val handlePaint = textPaint(26f, muted, SANS_NORMAL, 0.02f)
  val handle = listOfNotNull(
    c.code?.let { "@" + it.lowercase() },
    c.studio,
    c.kicker.takeUnless { it.isBlank() },
  ).joinToString("  ·  ")
  drawText(ellipsize(handle, handlePaint, box.width() - 220f), nameX, inner + 88f, handlePaint)

  // 右上角：星级 + 分数（参考图的推文卡把评分放在这里，比三个装饰点有用）
  drawRatingRow(
    c.stars, c.rating, box.right - 48f, inner + 56f, 26f,
    accent, if (dark) argb(0.28f, Color.WHITE) else argb(0.20f, INK),
    if (dark) argb(0.86f, Color.WHITE) else argb(0.72f, INK),
    Paint.Align.RIGHT,
  )

  val body = fitTitle(
    c.title, TWEET_TITLE, box.width() - 80f,
    typeface = SANS_NORMAL, color = text, gapFactor = 1.34f,
  )
  val bodyFirst = inner + 200f
  drawTitle(body, inner, bodyFirst, SANS_NORMAL, text)

  val tagText = splitTags(c.genres).take(4).joinToString("  ") { "#$it" }.ifBlank { c.metaOrKicker }
  val tagPaint = textPaint(32f, accent, SANS_MEDIUM, 0f)
  val tagY = bodyFirst + body.drop + body.size * 1.34f + 12f
  drawText(ellipsize(tagText, tagPaint, box.width() - 80f), inner, tagY, tagPaint)

  // 主演：头像排在正文与配图之间，**头像下带名字**（用户反馈推文版看不到是谁）
  val castUsed = drawCastRow(
    c.cast, inner, tagY + 52f, 60f, 16f, box.width() - 80f, 5,
    if (dark) argb(0.26f, Color.WHITE) else argb(0.16f, INK),
    if (dark) argb(0.70f, Color.WHITE) else argb(0.55f, INK),
    true,
  )

  // 图位收成近方形：竖版封面按 contain 摆进去能占到约 2/3 宽，
  // 若沿用整宽横条，封面就只剩中间窄窄一条，等于又回到「看不清封面」的老问题
  val artTop = if (castUsed > 0f) tagY + 52f + castUsed + 14f else tagY + 40f
  val artW = min(box.width() - 80f, 470f)
  // 头像带上名字多占约 32px，图位相应收短，免得把底部统计行顶出卡片
  val art = RectF(inner, artTop, inner + artW, artTop + 420f)
  drawCoverSlot(c.coverFor(art), art, 20f, accent)

  val ruleY = art.bottom + 36f
  drawRect(inner, ruleY, box.right - 40f, ruleY + 1.5f, fill(line))

  val statPaint = textPaint(26f, muted, SANS_NORMAL, 0.02f)
  val statY = ruleY + 52f
  c.rating?.let {
    val scorePaint = textPaint(30f, text, SANS_BOLD, 0.02f)
    drawText("★ $it", inner, statY, scorePaint)
  }
  c.runtime?.let {
    val x = inner + (if (c.rating != null) 150f else 0f)
    drawText(ellipsize(it, statPaint, 300f), x, statY, statPaint)
  }
  c.year?.let {
    val paint = textPaint(26f, muted, SANS_NORMAL, 0.02f)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it, box.right - 40f, statY, paint)
  }
}

// ───────────────────────────── 基础绘制 ─────────────────────────────

private val INK_DEEP = 0xFF07070A.toInt()
private val INK = 0xFF16161A.toInt()
private val WHITE = 0xFFFFFFFF.toInt()
private val PAPER = 0xFFF3EEE4.toInt()
private val PAPER_DEEP = 0xFFE8E1D2.toInt()
private val OUTSIDE = 0xFFBFB8A8.toInt()
private val MIDNIGHT_BG = 0xFF0A0A0C.toInt()
private val PAPER_EDIT = 0xFFF2ECE0.toInt()
private val BOLD_DARK = 0xFF0C0C0E.toInt()
private val BRUTAL_BG = 0xFFE9E8E2.toInt()
private val BRUTAL_PANEL = 0xFFFCFCF7.toInt()
private val BRUTAL_ACID = 0xFFE8FF3A.toInt()
private val WINDOW_BG = 0xFF17181C.toInt()
private val WINDOW_BAR = 0xFF23252B.toInt()
private val TWEET_LIGHT_BG = 0xFFF7F9F9.toInt()
private val TWEET_LIGHT_CARD = 0xFFFFFFFF.toInt()
private val TWEET_LIGHT_TEXT = 0xFF0F1419.toInt()
private val TWEET_LIGHT_MUTED = 0xFF536471.toInt()
private val TWEET_LIGHT_LINE = 0xFFEFF3F4.toInt()
private val TWEET_DARK_BG = 0xFF000000.toInt()
private val TWEET_DARK_CARD = 0xFF15202B.toInt()
private val TWEET_DARK_TEXT = 0xFFE7E9EA.toInt()
private val TWEET_DARK_MUTED = 0xFF8B98A5.toInt()
private val TWEET_DARK_LINE = 0xFF2F3336.toInt()
private val FALLBACK_ACCENT = 0xFFC8A464.toInt()

/**
 * 各版式的标题字号阶梯（**必须从大到小**）。
 *
 * 第一档是「理想字号」，后面每档约 -8%：长标题先靠缩字容下，
 * 缩到最小还放不下才交给省略号。阶梯留 4 档是实测出来的 ——
 * 再细分，用户也看不出 2% 的差别，只是多测几次字宽。
 */
private val POSTER_TITLE = floatArrayOf(102f, 94f, 86f, 78f)
private val TICKET_TITLE = floatArrayOf(118f, 108f, 98f, 88f)
private val GLASS_TITLE = floatArrayOf(62f, 56f, 50f, 46f)
private val MIDNIGHT_TITLE = floatArrayOf(64f, 58f, 52f, 46f)
private val PAPER_TITLE = floatArrayOf(92f, 84f, 76f, 68f)
private val BOLD_TITLE = floatArrayOf(124f, 112f, 100f, 90f)
private val BRUTAL_TITLE = floatArrayOf(80f, 72f, 64f, 58f)
private val WINDOW_TITLE = floatArrayOf(56f, 51f, 46f, 42f)
private val TWEET_TITLE = floatArrayOf(38f, 34f, 31f, 28f)

private val SANS_NORMAL = Typeface.create("sans-serif", Typeface.NORMAL)
private val SANS_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL)
private val SANS_BOLD = Typeface.create("sans-serif", Typeface.BOLD)
private val SANS_BLACK = Typeface.create("sans-serif-black", Typeface.NORMAL)
private val SERIF_BOLD = Typeface.create("serif", Typeface.BOLD)
private val SERIF_ITALIC = Typeface.create("serif", Typeface.ITALIC)
private val MONO = Typeface.create("monospace", Typeface.NORMAL)

private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
  this.color = color
  style = Paint.Style.FILL
}

private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
  this.color = color
  this.strokeWidth = width
  style = Paint.Style.STROKE
}

private fun imagePaint() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

private fun textPaint(
  size: Float,
  color: Int,
  face: Typeface = SANS_MEDIUM,
  spacing: Float = 0f,
) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
  textSize = size
  this.color = color
  typeface = face
  letterSpacing = spacing
}

/** 带透明度的颜色，省得到处写 `Color.argb()` */
private fun argb(alpha: Float, color: Int): Int {
  val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
  return (color and 0x00FFFFFF) or (a shl 24)
}

private fun darken(color: Int, factor: Float): Int {
  val hsv = FloatArray(3)
  Color.colorToHSV(color, hsv)
  hsv[2] = (hsv[2] * factor).coerceIn(0f, 1f)
  return Color.HSVToColor(hsv)
}

/** 整幅竖向渐变（顶部到底部），用作压暗层 / 兜底封面 */
private fun Canvas.vGradient(top: Float, bottom: Float, from: Int, to: Int) {
  if (bottom <= top) return
  val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    shader = LinearGradient(0f, top, 0f, bottom, from, to, Shader.TileMode.CLAMP)
  }
  drawRect(0f, top, width.toFloat(), bottom, paint)
}

/**
 * 等比裁切铺满目标矩形（不拉伸变形）。
 *
 * ⚠️ **必须裁剪到 [dst]**：等比铺满时算出来的绘制矩形总有一边比 dst 大，
 * 不裁就会溢出边框 —— 在满版版式上看不出来（溢出部分落在画布外），
 * 但在「相纸 / 白边 / 描边框」里一眼就能看到图压到框外（真机反馈过）。
 */
private fun Canvas.drawCover(src: Bitmap, dst: RectF, paint: Paint = imagePaint()) {
  if (dst.width() <= 0f || dst.height() <= 0f) return
  val scale = max(dst.width() / src.width, dst.height() / src.height)
  val w = src.width * scale
  val h = src.height * scale
  val left = dst.left + (dst.width() - w) / 2f
  val top = dst.top + (dst.height() - h) / 2f
  save()
  clipRect(dst)
  drawBitmap(src, null, RectF(left, top, left + w, top + h), paint)
  restore()
}

/**
 * 画一块「图」：有图就裁切铺满，没图就退回主色渐变。
 *
 * [radius] > 0 时先裁圆角再画 —— 所有带圆角的图位都应该走这里，
 * 别自己 `clipRound { drawCover }`，那样漏裁剪一次就是图压出框。
 */
private fun Canvas.drawArt(src: Bitmap?, dst: RectF, radius: Float, accent: Int) {
  if (dst.width() <= 0f || dst.height() <= 0f) return
  save()
  if (radius > 0f) {
    clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
  } else {
    clipRect(dst)
  }
  if (src != null) {
    drawCover(src, dst)
  } else {
    vGradient(dst.top, dst.bottom, darken(accent, 0.55f), INK_DEEP)
  }
  restore()
}

private fun Canvas.clipRound(dst: RectF, radius: Float, block: () -> Unit) {
  save()
  clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
  block()
  restore()
}

/**
 * 封面槽：**整张封面必须看得见** —— 这是「生成卡片」的第一眼。
 *
 * 只做等比裁切铺满（[drawCover]）时，一个 2:3 的竖版海报塞进 16:10 的横条里，
 * 上下会被切掉 60%，用户看到的就是一条糊掉的花边，认不出是哪部片。
 *
 * 所以分两档：
 * - 槽比例与图比例接近（±20% 内）→ 直接裁切铺满，视野损失可以忽略，画面最干净；
 * - 差得多 → 槽位刷一层淡淡的强调色，**整张**封面按 contain 居中摆上去，
 *   四周露出卡面底色（像把一张海报贴在卡上）。不做「虚化 + 重压暗」：
 *   实测那会变成两条黑杠，比裁掉封面还难看。
 */
private fun Canvas.drawCoverSlot(src: Bitmap?, dst: RectF, radius: Float, accent: Int) {
  if (dst.width() <= 0f || dst.height() <= 0f) return
  if (src == null) {
    drawArt(null, dst, radius, accent)
    return
  }
  val srcAspect = src.width.toFloat() / src.height
  val dstAspect = dst.width() / dst.height()
  val close = srcAspect >= dstAspect * 0.80f && srcAspect <= dstAspect * 1.22f
  clipRound(dst, radius) {
    if (close) {
      drawCover(src, dst)
    } else {
      // 横槽放竖海报时，不要铺「虚化 + 重压暗」——实测出来就是两条黑杠，
      // 比裁掉封面还难看。改成给槽位刷一层淡淡的强调色，把整张封面摆在中间，
      // 四周露出卡面底色，像把一张海报贴在卡上（参考图推文 / 粗野的做法）。
      drawRect(dst, fill(argb(0.10f, accent)))
      val scale = min(dst.width() / src.width, dst.height() / src.height)
      val dw = src.width * scale
      val dh = src.height * scale
      val left = dst.centerX() - dw / 2f
      val top = dst.centerY() - dh / 2f
      drawBitmap(src, null, RectF(left, top, left + dw, top + dh), imagePaint())
      drawRoundRect(
        RectF(left, top, left + dw, top + dh), 12f, 12f,
        stroke(argb(0.22f, darken(accent, 0.4f)), 2f),
      )
    }
  }
}

/** 标题排版结果：最终字号 + 断好的行 + 行距 */
private class CardTitle(val size: Float, val lines: List<String>, val gap: Float) {
  /** 首行基线到末行基线的距离（单行为 0） */
  val drop: Float get() = (lines.size - 1).coerceAtLeast(0) * gap
}

/**
 * 长标题的优雅退让：**先缩字号，缩到底再省略号**。
 *
 * 为什么不是直接「2 行 + 省略号」：`【FANZA限定】ボクだけが知っている同級生の…` 这种
 * 标题砍在第二行，用户看到的是半句话，等于没标题。先按 -8% 一档往下试，
 * 通常缩一到两档就能整句放下（版式也还撑得住），实在放不下才截断。
 *
 * [sizes] 必须**从大到小**；[maxLines] 固定 2（三行标题会把下方的信息区挤爆）。
 */
private fun fitTitle(
  text: String,
  sizes: FloatArray,
  maxWidth: Float,
  maxLines: Int = 2,
  typeface: Typeface = SANS_BOLD,
  color: Int = WHITE,
  letterSpacing: Float = 0f,
  gapFactor: Float = 1.2f,
  transform: (String) -> String = { it },
): CardTitle {
  val source = transform(text)
  var fallback: CardTitle? = null
  sizes.forEach { size ->
    val paint = textPaint(size, color, typeface, letterSpacing)
    val (lines, overflow) = wrapMeasured(source, paint, maxWidth, maxLines)
    val title = CardTitle(size, lines, size * gapFactor)
    if (!overflow) return title
    fallback = title
  }
  return fallback ?: CardTitle(sizes.last(), emptyList(), sizes.last() * gapFactor)
}

/** 按 [CardTitle] 排版落笔（字号从 title.size 取，别再自己造一支 paint） */
private fun Canvas.drawTitle(
  title: CardTitle,
  x: Float,
  firstBaseline: Float,
  typeface: Typeface = SANS_BOLD,
  color: Int = WHITE,
  letterSpacing: Float = 0f,
  align: Paint.Align = Paint.Align.LEFT,
) {
  val paint = textPaint(title.size, color, typeface, letterSpacing)
  paint.textAlign = align
  drawLines(title.lines, x, firstBaseline, title.gap, paint)
}

/** `剧情 / 冒险 / 悬疑` → 三颗胶囊的文案 */
private fun splitTags(genres: String?): List<String> = genres
  ?.split('/', '·', ',', '，')
  ?.map { it.trim() }
  ?.filter { it.isNotEmpty() }
  .orEmpty()

/**
 * 标签胶囊排（参考图的共同元素之一）：细描边、小圆角、单行。
 *
 * 放不下就**少放一颗**而不是把字压扁 —— 半颗被切掉的胶囊比只有两颗更难看。
 * @return 实际占用的高度（没画任何东西时为 0）
 */
private fun Canvas.drawTagPills(
  tags: List<String>,
  x: Float,
  y: Float,
  maxWidth: Float,
  textSize: Float,
  fg: Int,
  bg: Int,
  border: Int? = null,
): Float {
  if (tags.isEmpty()) return 0f
  val paint = textPaint(textSize, fg, SANS_MEDIUM, 0.02f)
  val padX = textSize * 0.62f
  val h = textSize * 2.05f
  var cx = x
  val right = x + maxWidth
  tags.forEach { tag ->
    val w = paint.measureText(tag) + padX * 2f
    if (cx + w > right) return@forEach
    val rect = RectF(cx, y, cx + w, y + h)
    drawRoundRect(rect, h / 2f, h / 2f, fill(bg))
    border?.let { drawRoundRect(rect, h / 2f, h / 2f, stroke(it, 2f)) }
    drawText(tag, cx + padX, y + h * 0.66f, paint)
    cx += w + textSize * 0.42f
  }
  return if (cx > x) h else 0f
}

/**
 * 星级 + 分数 + 评价数（参考图的另一样共同元素）。
 *
 * 分数按 10 分制给，星按 5 颗给 —— 只画星不写分数，用户没法比较；
 * 只写分数不画星，卡片就没有「评分」这个视觉锚点。
 */
private fun Canvas.drawRatingRow(
  stars: Float?,
  rating: String?,
  x: Float,
  baseline: Float,
  starSize: Float,
  starColor: Int,
  emptyColor: Int,
  textColor: Int,
  align: Paint.Align = Paint.Align.LEFT,
) {
  if (stars == null && rating == null) return
  val scorePaint = textPaint(starSize * 0.95f, textColor, SANS_MEDIUM, 0.02f)
  val scoreLabel = rating?.let { "$it / 10" }
  val starsW = if (stars != null) starSize * 1.12f * 5f else 0f
  val scoreW = scoreLabel?.let { scorePaint.measureText(it) + starSize * 0.36f } ?: 0f
  val totalW = starsW + scoreW
  val startX = when (align) {
    Paint.Align.CENTER -> x - totalW / 2f
    Paint.Align.RIGHT -> x - totalW
    else -> x
  }
  if (stars != null) {
    drawStars(startX, baseline, stars, starSize, starColor, emptyColor)
  }
  if (scoreLabel != null) {
    drawText(scoreLabel, startX + starsW + starSize * 0.36f, baseline, scorePaint)
  }
}

/** 身份角标：细描边胶囊（不用实心，实心会盖住封面的第一眼） */
private fun Canvas.drawKickerChip(text: String, x: Float, y: Float, accent: Int) {
  if (text.isBlank()) return
  val paint = textPaint(26f, argb(0.92f, Color.WHITE), SANS_MEDIUM, 0.16f)
  val label = text.uppercase()
  val rect = RectF(x, y, x + paint.measureText(label) + 56f, y + 56f)
  drawRoundRect(rect, 28f, 28f, fill(argb(0.18f, Color.WHITE)))
  drawRoundRect(rect, 28f, 28f, stroke(argb(0.55f, accent), 2f))
  drawText(label, x + 28f, y + 37f, paint)
}

/**
 * 五颗星：按 0..5 的星值画实心 / 空心，半颗用「淡实心」近似。
 *
 * 不用 [android.graphics.BitmapShader] 做半星裁剪 —— 星形路径要手算，
 * 为半颗星写一套路径不值得，卡片上的星只是氛围。
 */
private fun Canvas.drawStars(
  x: Float,
  baseline: Float,
  score: Float,
  size: Float,
  color: Int,
  emptyColor: Int,
) {
  val step = size * 1.12f
  var cx = x
  for (index in 0 until 5) {
    val ratio = (score - index).coerceIn(0f, 1f)
    when {
      ratio >= 0.75f -> drawText("★", cx, baseline, textPaint(size, color, SANS_NORMAL))
      ratio >= 0.25f -> drawText("★", cx, baseline, textPaint(size, argb(0.5f, color), SANS_NORMAL))
      else -> drawText("☆", cx, baseline, textPaint(size, emptyColor, SANS_NORMAL))
    }
    cx += step
  }
}

/**
 * 演员头像排：圆形裁切 + 环形描边 +（可选）名字。
 *
 * **不返回异常、也不越界**：能放几个就画几个（`maxWidth` 决定上限），
 * 放不下一列就返回 0 高度、什么都不画 —— 版式层按返回值决定后续内容从哪起笔，
 * 所以「有没有演员」不会让整套坐标错位。
 *
 * @param size 头像直径
 * @param top 头像顶部 y
 * @param ring 环色（直接用带 alpha 的颜色，内部不再叠透明度）
 * @param showNames 是否在头像下写字；名字按格宽 ellipsize，绝不挤到隔壁
 * @return 整块实际占用的高度（含名字）
 */
private fun Canvas.drawCastRow(
  cast: List<CineCardPerson>,
  x: Float,
  top: Float,
  size: Float,
  gap: Float,
  maxWidth: Float,
  maxCount: Int,
  ring: Int,
  nameColor: Int,
  showNames: Boolean,
  align: Paint.Align = Paint.Align.LEFT,
): Float {
  if (cast.isEmpty() || size <= 0f) return 0f
  val step = size + gap
  if (step <= 0f) return 0f
  // +gap：最后一格右边不需要间距，所以能多放一个
  val fit = ((maxWidth + gap) / step).toInt()
  val count = min(min(maxCount, fit), cast.size)
  if (count <= 0) return 0f

  val nameSize = size * 0.27f
  val namePaint = textPaint(nameSize, nameColor, SANS_MEDIUM, 0f)
  namePaint.textAlign = Paint.Align.CENTER
  val startX = when (align) {
    Paint.Align.CENTER -> x - (count * step - gap) / 2f
    Paint.Align.RIGHT -> x - (count * step - gap)
    else -> x
  }

  var cx = startX + size / 2f
  cast.take(count).forEach { person ->
    val dst = RectF(cx - size / 2f, top, cx + size / 2f, top + size)
    if (person.avatar != null) {
      drawArt(person.avatar, dst, size / 2f, FALLBACK_ACCENT)
    } else {
      // 没头像：首字圆片。比留个空圆或整格消失体面得多
      drawCircle(cx, top + size / 2f, size / 2f, fill(argb(0.14f, ring)))
      val initial = textPaint(size * 0.40f, nameColor, SANS_BOLD)
      initial.textAlign = Paint.Align.CENTER
      drawText(person.name.take(1), cx, top + size * 0.5f + size * 0.14f, initial)
    }
    drawCircle(cx, top + size / 2f, size / 2f, stroke(ring, 2.5f))
    if (showNames) {
      drawText(ellipsize(person.name, namePaint, step - 6f), cx, top + size + nameSize * 1.25f, namePaint)
    }
    cx += step
  }
  return size + if (showNames) nameSize * 2.0f else 0f
}

/**
 * 按宽度断行。
 *
 * 先用 [Paint.breakText] 拿到能放下的字符数，再在这一段里找一个自然的断点
 * （空格 / 间隔号 / 斜杠）。中文没有空格，回退成按字断行 —— 卡片标题大多很短，
 * 这个粒度足够了。
 */
/** @see wrapMeasured */
private fun wrapLines(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> =
  wrapMeasured(text, paint, maxWidth, maxLines).first

/**
 * 按宽度断行，并**如实报告有没有被截掉**。
 *
 * ⚠️ 旧版最大的坑：截断只是「不再往下排」，末行本身是放得下的，所以
 * [ellipsize] 判不出超出、什么也没加 —— 长标题会硬生生断在半句上，连省略号都没有。
 * 现在只要后面还有字，末行一律强制补「…」（先为省略号腾出宽度再截字）。
 *
 * @return 断好的行 + 是否截断（[fitTitle] 靠它决定要不要换小一号字）
 */
private fun wrapMeasured(
  text: String,
  paint: Paint,
  maxWidth: Float,
  maxLines: Int,
): Pair<List<String>, Boolean> {
  if (text.isBlank() || maxLines <= 0) return emptyList<String>() to false
  val lines = ArrayList<String>(maxLines)
  var start = 0
  val measured = FloatArray(1)
  while (start < text.length && lines.size < maxLines) {
    val count = paint.breakText(text, start, text.length, true, maxWidth, measured).coerceAtLeast(1)
    var end = start + count
    if (end < text.length) {
      val segment = text.substring(start, end)
      val breakAt = segment.indexOfLast { it == ' ' || it == '·' || it == '/' || it == '，' || it == '、' }
      if (breakAt > segment.length / 2) end = start + breakAt + 1
    }
    lines += text.substring(start, end).trim()
    start = end
    while (start < text.length && text[start] == ' ') start++
  }
  val overflow = start < text.length
  if (overflow && lines.isNotEmpty()) {
    lines[lines.lastIndex] = ellipsizeForced(lines.last(), paint, maxWidth)
  }
  return lines to overflow
}

/** 一定带上省略号：先给「…」让出宽度，再从尾部删字 */
private fun ellipsizeForced(text: String, paint: Paint, maxWidth: Float): String {
  val suffix = "…"
  val suffixW = paint.measureText(suffix)
  if (paint.measureText(text) + suffixW <= maxWidth) return text + suffix
  var end = text.length
  while (end > 1 && paint.measureText(text, 0, end) + suffixW > maxWidth) end--
  return text.substring(0, end).trimEnd() + suffix
}

/** @return 下一行的基线位置（调用方直接接着写下一段） */
private fun Canvas.drawParagraph(
  text: String,
  x: Float,
  firstBaseline: Float,
  maxWidth: Float,
  paint: TextPaint,
  maxLines: Int,
): Float {
  val gap = paint.textSize * 1.2f
  var baseline = firstBaseline
  wrapLines(text, paint, maxWidth, maxLines).forEach { line ->
    drawText(line, x, baseline, paint)
    baseline += gap
  }
  return baseline
}

/**
 * 把**已经断好行**的文本按固定行距画下去。
 *
 * 与 [drawParagraph] 的区别：那个是「边断边画」，画完才知道下一行在哪；
 * 而「文字压在一块白底上」的版式（标题条 / 相纸）必须**先知道整块多高**、
 * 才能把白底画出来 —— 所以先 `wrapLines` 量一遍，再调这里逐行落笔。
 */
private fun Canvas.drawLines(
  lines: List<String>,
  x: Float,
  firstBaseline: Float,
  gap: Float,
  paint: Paint,
) {
  var baseline = firstBaseline
  lines.forEach { line ->
    drawText(line, x, baseline, paint)
    baseline += gap
  }
}

private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
  if (maxWidth <= 0f || text.isEmpty()) return text
  if (paint.measureText(text) <= maxWidth) return text
  val suffix = "…"
  var end = text.length
  while (end > 1 && paint.measureText(text, 0, end) + paint.measureText(suffix) > maxWidth) end--
  return text.substring(0, end).trimEnd() + suffix
}

private fun Canvas.drawDashedLine(
  x1: Float,
  y1: Float,
  x2: Float,
  y2: Float,
  color: Int,
  width: Float,
  on: Float,
  off: Float,
) {
  val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color
    strokeWidth = width
    style = Paint.Style.STROKE
    pathEffect = DashPathEffect(floatArrayOf(on, off), 0f)
  }
  drawLine(x1, y1, x2, y2, paint)
}

/** 条码：由标题哈希驱动的确定性竖条（同一部片每次生成都一样） */
private fun Canvas.drawBarcode(rect: RectF, seedText: String, color: Int) {
  if (rect.width() <= 0f) return
  val paint = fill(color)
  var seed = seedText.hashCode().toLong() or 1L
  var x = rect.left
  var index = 0
  while (x < rect.right - 2f) {
    seed = (seed * 1103515245L + 12345L) and 0x7FFFFFFFL
    val barWidth = 3f + (seed % 9L).toFloat()
    if (index % 2 == 0) drawRect(x, rect.top, min(x + barWidth, rect.right), rect.bottom, paint)
    x += barWidth + 4f
    index++
  }
}

/**
 * 从封面取一个主色，用于描边 / 强调字色。
 *
 * 不做调色板聚类：卡片上强调色只用在细线和小字上，取平均值就够。
 * 但平均色经常过灰或过亮（白底海报），所以固定把饱和度 / 明度压进一个可用区间。
 */
private fun accentOf(source: Bitmap?): Int {
  val bmp = source ?: return FALLBACK_ACCENT
  return runCatching {
    val stepX = max(1, bmp.width / 14)
    val stepY = max(1, bmp.height / 14)
    var r = 0L
    var g = 0L
    var b = 0L
    var n = 0L
    var y = stepY / 2
    while (y < bmp.height) {
      var x = stepX / 2
      while (x < bmp.width) {
        val pixel = bmp.getPixel(x, y)
        r += (pixel ushr 16) and 0xFF
        g += (pixel ushr 8) and 0xFF
        b += pixel and 0xFF
        n++
        x += stepX
      }
      y += stepY
    }
    if (n == 0L) return@runCatching FALLBACK_ACCENT
    val hsv = FloatArray(3)
    Color.colorToHSV(Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt()), hsv)
    hsv[1] = hsv[1].coerceIn(0.30f, 0.80f)
    hsv[2] = hsv[2].coerceIn(0.62f, 0.94f)
    Color.HSVToColor(hsv)
  }.getOrDefault(FALLBACK_ACCENT)
}

/**
 * 快速模糊：缩小 → 再缩 → 放大。
 *
 * 不用 `RenderEffect` 的原因：它要 API 31+，而 minSdk 是 26；
 * 也不用逐像素卷积 —— 1080 宽图上跑一遍要几百毫秒，用户点一下复选框就卡住了。
 * 两段降采样再放大后 `FILTER_BITMAP_FLAG` 会把插值糊开，观感就是柔焦。
 */
internal fun softBlur(source: Bitmap, strength: Int = 16): Bitmap {
  val smallW = max(8, source.width / strength)
  val smallH = max(8, source.height / strength)
  val small = Bitmap.createScaledBitmap(source, smallW, smallH, true)
  val mid = Bitmap.createScaledBitmap(
    small,
    max(24, source.width / 5),
    max(24, source.height / 5),
    true,
  )
  return Bitmap.createScaledBitmap(mid, source.width, source.height, true)
}
