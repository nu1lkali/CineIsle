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
 * 「生成卡片」的样式表 —— 11 种**排版结构互不相同**的版式，不是同一张图换配色。
 *
 * ## 为什么用固定像素而不是 dp
 * 卡片是导出物，不看屏幕尺寸：成品要能直接发出去，长边一律按像素定死。
 * 如果用 dp 再乘 density，同一张卡片在 2x 和 3x 手机上导出的清晰度就不一样了。
 *
 * ## 为什么宽高各不相同
 * 「换风格」如果只是换色块位置，用户看着还是同一张卡。这里连**画布比例**一起换：
 * 电影票是横的、黑胶是方的、竖屏故事卡是 9:16、极简是 4:5 —— 结构差异先从比例开始。
 *
 * @param labelRes 样式名（样式选择器上显示）
 */
internal enum class CineCardStyle(
  val labelRes: Int,
  val width: Int,
  val height: Int,
) {
  /** 满版海报：整张封面铺满 + 底部压暗 + 大字标题 */
  Poster(R.string.cine_card_style_poster, 1080, 1620),

  /** 电影票：纸质票根，右侧存根 + 虚线撕口 + 条码 */
  Ticket(R.string.cine_card_style_ticket, 1620, 1024),

  /** 胶片：黑场 + 上下齿孔 + 帧号，封面像一格底片 */
  Film(R.string.cine_card_style_film, 1080, 1620),

  /** 杂志封面：巨大刊头压在图上，标题落在白色标题条 */
  Magazine(R.string.cine_card_style_magazine, 1080, 1500),

  /** 极简留白：纸色底、一条竖线、小图右下、评分当主视觉 */
  Minimal(R.string.cine_card_style_minimal, 1080, 1350),

  /** 终端档案：等宽字 + 键值对 + 光标块，封面只作附件小图 */
  Terminal(R.string.cine_card_style_terminal, 1080, 1350),

  /** 黑胶：圆形唱片 + 圆形封面标签，方形画布 */
  Vinyl(R.string.cine_card_style_vinyl, 1080, 1080),

  /** 竖屏故事：9:16 满幅，标题压在底部渐变上 */
  Story(R.string.cine_card_style_story, 1080, 1920),

  /** 拼贴：背景虚化 + 斜置白边海报 + 斜贴纸标题条 */
  Collage(R.string.cine_card_style_collage, 1080, 1620),

  /** 精选榜单：深底金线 + 16:9 横图 + 居中排版 */
  Award(R.string.cine_card_style_award, 1080, 1350),

  /** 拍立得：白色相纸 + 下方手写感标题 */
  Polaroid(R.string.cine_card_style_polaroid, 1080, 1350),
  ;

  /** 宽 / 高，预览按它算高宽比 */
  val ratio: Float get() = width.toFloat() / height.toFloat()
}

/**
 * 卡片上的字段标签（`年份` / `导演` …）。
 *
 * 由调用方用 `stringResource` 取，渲染器保持纯函数 —— 卡片是导出的图片，
 * 英文界面下不该冒出一堆中文标签。终端版的键名（`YEAR` / `RUNTIME`）不在此列：
 * 那是等宽档案的视觉语言，刻意不翻译。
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
  /** 横版背景图（拼贴 / 竖屏版式用） */
  val backdrop: Bitmap?,
  val blurCover: Boolean,
  val labels: CineCardLabels,
  val brand: String,
) {
  /** `2023 · 剧情 / 冒险 · 1 小时 47 分`（缺项自动消失） */
  val meta: String
    get() = listOfNotNull(year, genres, runtime).joinToString(" · ")

  /** 没有 [meta] 时的兜底：宁可只写身份，也不留空行 */
  val metaOrKicker: String
    get() = meta.ifBlank { kicker }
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

  return CineCardContent(
    title = media.wideTitle,
    kicker = if (isEpisode) media.episodeTag else media.typeLabel,
    series = if (isEpisode) item.SeriesName?.takeUnless { it.isBlank() } else null,
    year = item.ProductionYear?.toString(),
    genres = genres,
    runtime = runtimeLabel(item.RunTimeTicks),
    rating = item.CommunityRating?.let { "%.1f".format(it) },
    badge = media.badge?.text,
    director = director,
    studio = studio,
    cover = if (blurCover && poster != null) softBlur(poster) else poster,
    backdrop = if (blurCover && backdrop != null) softBlur(backdrop, 12) else backdrop,
    blurCover = blurCover,
    labels = labels,
    brand = CARD_BRAND,
  )
}

/** 卡片上的产品署名。写成常量而不是 string 资源：它是标识，不参与本地化 */
private const val CARD_BRAND = "CINEISLE"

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
      CineCardStyle.Film -> canvas.drawFilmCard(style.width, style.height, content, accent)
      CineCardStyle.Magazine -> canvas.drawMagazineCard(style.width, style.height, content, accent)
      CineCardStyle.Minimal -> canvas.drawMinimalCard(style.width, style.height, content, accent)
      CineCardStyle.Terminal -> canvas.drawTerminalCard(style.width, style.height, content, accent)
      CineCardStyle.Vinyl -> canvas.drawVinylCard(style.width, style.height, content, accent)
      CineCardStyle.Story -> canvas.drawStoryCard(style.width, style.height, content, accent)
      CineCardStyle.Collage -> canvas.drawCollageCard(style.width, style.height, content, accent)
      CineCardStyle.Award -> canvas.drawAwardCard(style.width, style.height, content, accent)
      CineCardStyle.Polaroid -> canvas.drawPolaroidCard(style.width, style.height, content, accent)
    }
    return bitmap
  }
}

// ───────────────────────────── 各风格版式 ─────────────────────────────

/** 1 · 满版海报：图铺满，底部压暗，标题压在图上 */
private fun Canvas.drawPosterCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(INK_DEEP)
  if (c.cover != null) {
    drawCover(c.cover, RectF(0f, 0f, fw, fh))
  } else {
    vGradient(0f, fh, darken(accent, 0.5f), INK_DEEP)
  }
  // 顶部压一点暗，只为了让角标读得出来；底部才是重压
  vGradient(0f, fh * 0.22f, argb(0.55f, Color.BLACK), Color.TRANSPARENT)
  vGradient(h * 0.38f, fh, Color.TRANSPARENT, argb(0.94f, Color.BLACK))

  val pad = 76f
  drawKickerChip(c.kicker, pad, 84f, accent)
  c.badge?.let {
    val badgePaint = textPaint(30f, argb(0.85f, Color.WHITE), SANS_MEDIUM, 0.14f)
    badgePaint.textAlign = Paint.Align.RIGHT
    drawText(it.uppercase(), fw - pad, 84f + badgePaint.textSize, badgePaint)
  }

  drawRect(pad, h * 0.585f, pad + 96f, h * 0.585f + 8f, fill(accent))

  var baseline = drawParagraph(
    c.title, pad, h * 0.585f + 130f, fw - pad * 2, textPaint(104f, WHITE, SANS_BOLD), 2,
  )
  baseline = drawParagraph(
    c.metaOrKicker,
    pad,
    baseline + 18f,
    fw - pad * 2,
    textPaint(36f, argb(0.86f, Color.WHITE), SANS_MEDIUM, 0.05f),
    2,
  )

  c.director?.let { name ->
    drawText(
      "${c.labels.director} $name",
      pad,
      baseline + 12f,
      textPaint(30f, argb(0.60f, Color.WHITE), SANS_NORMAL, 0.04f),
    )
  }

  drawText(c.brand, pad, fh - 72f, textPaint(26f, argb(0.55f, Color.WHITE), SANS_MEDIUM, 0.34f))
  c.rating?.let {
    val paint = textPaint(54f, accent, SANS_BOLD)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it, fw - pad, fh - 72f, paint)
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
  drawText(c.kicker.uppercase(), pad, 156f, textPaint(28f, argb(0.62f, INK), SANS_MEDIUM, 0.24f))
  c.badge?.let {
    val paint = textPaint(28f, darken(accent, 0.7f), SANS_MEDIUM, 0.16f)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it, contentRight, 156f, paint)
  }

  var baseline = drawParagraph(c.title, pad, 288f, contentRight - pad, textPaint(96f, INK, SERIF_BOLD), 3)
  c.series?.let {
    baseline = drawParagraph(
      it, pad, baseline + 14f, contentRight - pad, textPaint(30f, argb(0.55f, INK), SERIF_ITALIC), 1,
    )
  }

  // 信息格：两列四格（缺项跳过，不留空位）
  val cells = listOfNotNull(
    c.year?.let { c.labels.year to it },
    c.runtime?.let { c.labels.runtime to it },
    c.genres?.let { c.labels.genre to it },
    c.rating?.let { c.labels.rating to it },
  )
  if (cells.isNotEmpty()) {
    val cellW = (contentRight - pad) / 2f
    val startY = fh - 330f
    val labelPaint = textPaint(24f, argb(0.48f, INK), SANS_MEDIUM, 0.14f)
    val valuePaint = textPaint(38f, INK, SANS_MEDIUM)
    cells.forEachIndexed { index, cell ->
      val col = index % 2
      val row = index / 2
      val x = pad + col * cellW
      val y = startY + row * 116f
      drawText(cell.first, x, y, labelPaint)
      drawText(ellipsize(cell.second, valuePaint, cellW - 24f), x, y + 46f, valuePaint)
    }
  }

  // 存根：小封面 + 条码 + 品牌
  val thumb = RectF(stubX + 64f, 96f, fw - 64f, 96f + 440f)
  if (c.cover != null) {
    clipRound(thumb, 10f) { drawCover(c.cover, thumb) }
    drawRoundRect(thumb, 10f, 10f, stroke(argb(0.18f, INK), 3f))
  } else {
    clipRound(thumb, 10f) { drawRect(thumb, fill(darken(accent, 0.8f))) }
  }
  drawBarcode(RectF(stubX + 64f, fh - 250f, fw - 64f, fh - 150f), c.title, argb(0.72f, INK))
  val centerPaint = textPaint(26f, argb(0.55f, INK), SANS_MEDIUM, 0.3f)
  centerPaint.textAlign = Paint.Align.CENTER
  drawText(c.brand, (stubX + fw) / 2f, fh - 104f, centerPaint)
  val stubLabel = textPaint(24f, argb(0.5f, INK), SANS_MEDIUM, 0.2f)
  stubLabel.textAlign = Paint.Align.CENTER
  drawText(c.kicker.uppercase(), (stubX + fw) / 2f, thumb.bottom + 54f, stubLabel)
}

/** 3 · 胶片：上下齿孔 + 一格底片 */
private fun Canvas.drawFilmCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(FILM_BASE)
  sprockets(46f, 46f + 88f, w, 46f, 62f)
  sprockets(fh - 134f, fh - 46f, w, 46f, 62f)

  val pad = 74f
  val frame = RectF(pad, 232f, fw - pad, fh - 300f)
  if (c.cover != null) {
    drawCover(c.cover, frame)
  } else {
    vGradient(frame.top, frame.bottom, darken(accent, 0.45f), INK_DEEP)
  }
  drawRect(frame, stroke(argb(0.22f, Color.WHITE), 3f))

  val micro = textPaint(26f, argb(0.62f, Color.WHITE), MONO, 0.2f)
  drawText(c.brand + " FILM", pad, 186f, micro)
  val frameNo = (c.title.hashCode() and 0x7FFFFFFF) % 37 + 1
  val framePaint = textPaint(26f, argb(0.62f, Color.WHITE), MONO, 0.2f)
  framePaint.textAlign = Paint.Align.RIGHT
  drawText("FRAME ${frameNo.toString().padStart(2, '0')}", fw - pad, 186f, framePaint)

  drawParagraph(c.title, pad, fh - 246f, fw - pad * 2, textPaint(58f, WHITE, MONO), 1)
  drawParagraph(c.metaOrKicker, pad, fh - 184f, fw - pad * 2, textPaint(30f, argb(0.55f, Color.WHITE), MONO, 0.04f), 2)
  val specPaint = textPaint(24f, argb(0.38f, Color.WHITE), MONO, 0.14f)
  specPaint.textAlign = Paint.Align.RIGHT
  drawText("ISO 400 · 24 FPS", fw - pad, fh - 78f, specPaint)
  drawText(c.brand, pad, fh - 78f, textPaint(24f, accent, MONO, 0.24f))
}

/** 4 · 杂志封面：巨刊头 + 图 + 白色标题条 */
private fun Canvas.drawMagazineCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(MAGAZINE_PAPER)
  val pad = 60f

  drawText(c.kicker.uppercase(), pad, 76f, textPaint(24f, argb(0.55f, INK), SANS_MEDIUM, 0.22f))
  val issuePaint = textPaint(24f, argb(0.55f, INK), SANS_MEDIUM, 0.22f)
  issuePaint.textAlign = Paint.Align.RIGHT
  drawText("NO.${(c.title.hashCode() and 0x7F) % 90 + 10}", fw - pad, 76f, issuePaint)

  drawText(c.brand, pad - 6f, 226f, textPaint(136f, INK, SERIF_BOLD, (-0.02f)))

  val photo = RectF(0f, 258f, fw, 1092f)
  if (c.cover != null) {
    drawCover(c.cover, photo)
  } else {
    vGradient(photo.top, photo.bottom, darken(accent, 0.55f), INK)
  }

  // 标题条压在图上（纸质版面的经典做法：白底黑字，保证标题永远读得清）
  val plate = RectF(pad, 946f, fw - pad, 1216f)
  drawRect(plate, fill(MAGAZINE_PAPER))
  val baseline = drawParagraph(
    c.title, pad + 42f, plate.top + 80f, plate.width() - 84f, textPaint(68f, INK, SERIF_BOLD), 2,
  )
  drawParagraph(
    c.meta, pad + 42f, baseline + 24f, plate.width() - 84f,
    textPaint(28f, argb(0.6f, INK), SANS_MEDIUM, 0.06f), 1,
  )

  // 左栏小字：类型 / 导演 / 出品，逐行堆叠
  var y = 1290f
  val railLabel = textPaint(22f, argb(0.42f, INK), SANS_MEDIUM, 0.18f)
  val railValue = textPaint(32f, INK, SANS_MEDIUM)
  listOfNotNull(
    c.genres?.let { c.labels.genre to it },
    c.director?.let { c.labels.director to it },
    c.studio?.let { c.labels.studio to it },
  ).forEach { row ->
    drawText(row.first, pad, y, railLabel)
    drawText(ellipsize(row.second, railValue, fw * 0.52f), pad, y + 40f, railValue)
    y += 96f
  }

  c.rating?.let {
    val paint = textPaint(96f, accent, SERIF_BOLD)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it, fw - pad, 1330f, paint)
    val caption = textPaint(24f, argb(0.42f, INK), SANS_MEDIUM, 0.16f)
    caption.textAlign = Paint.Align.RIGHT
    drawText(c.labels.rating, fw - pad, 1372f, caption)
  }
  drawRect(pad, fh - 42f, fw - pad, fh - 40f, fill(argb(0.16f, INK)))
}

/** 5 · 极简：纸色留白 + 竖线 + 小图 + 大评分 */
private fun Canvas.drawMinimalCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(MINIMAL_PAPER)
  val pad = 96f

  drawText(c.kicker.uppercase(), pad, 120f, textPaint(24f, argb(0.45f, INK), SANS_MEDIUM, 0.2f))
  val brandPaint = textPaint(24f, argb(0.45f, INK), SANS_MEDIUM, 0.2f)
  brandPaint.textAlign = Paint.Align.RIGHT
  drawText(c.brand, fw - pad, 120f, brandPaint)
  drawRect(pad - 40f, 200f, pad - 34f, 660f, fill(accent))

  var baseline = drawParagraph(c.title, pad, 300f, fw - pad * 2 - 320f, textPaint(88f, INK, SERIF), 3)
  c.series?.let {
    baseline = drawParagraph(
      it, pad, baseline + 8f, fw - pad * 2 - 320f, textPaint(28f, argb(0.5f, INK), SERIF_ITALIC), 1,
    )
  }
  drawParagraph(
    c.meta, pad, baseline + 34f, fw - pad * 2 - 320f,
    textPaint(30f, argb(0.6f, INK), SANS_MEDIUM, 0.05f), 2,
  )

  // 小图压在页面右下：不做圆角、不加阴影，靠留白把它和文字隔开
  val thumb = RectF(fw - pad - 300f, 700f, fw - pad, 1160f)
  if (c.cover != null) {
    drawCover(c.cover, thumb)
  } else {
    drawRect(thumb, fill(darken(accent, 0.85f)))
  }

  c.rating?.let { value ->
    drawText(value, pad - 6f, 1176f, textPaint(150f, INK, SANS_LIGHT, (-0.03f)))
    drawText(c.badge ?: c.labels.rating, pad + value.length * 74f, 1170f, textPaint(26f, argb(0.45f, INK), SANS_MEDIUM, 0.16f))
  }
  c.director?.let {
    val paint = textPaint(28f, argb(0.55f, INK), SANS_MEDIUM)
    drawText(
      ellipsize("${c.labels.director} $it", paint, fw - pad * 2),
      pad,
      fh - 96f,
      paint,
    )
  }
}

/** 6 · 终端档案：等宽字键值对 + 光标 */
private fun Canvas.drawTerminalCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(TERMINAL_BG)
  drawRect(RectF(38f, 38f, fw - 38f, fh - 38f), stroke(argb(0.45f, accent), 3f))

  drawText("cineisle@island:~$ card --now", 78f, 132f, textPaint(30f, argb(0.72f, accent), MONO, 0.02f))
  val okPaint = textPaint(30f, argb(0.72f, accent), MONO, 0.02f)
  okPaint.textAlign = Paint.Align.RIGHT
  drawText("ok · 1 record", fw - 78f, 132f, okPaint)

  // 键名固定英文：等宽档案的视觉语言，翻译成中文反而破坏质感
  val rows = listOfNotNull(
    "TITLE" to c.title,
    c.series?.let { "SERIES" to it },
    "KIND" to c.kicker,
    c.year?.let { "YEAR" to it },
    c.genres?.let { "GENRE" to it },
    c.runtime?.let { "RUNTIME" to it },
    c.rating?.let { "RATING" to it },
    c.director?.let { "DIRECTOR" to it },
  )
  val keyPaint = textPaint(28f, argb(0.55f, accent), MONO, 0.06f)
  val valuePaint = textPaint(32f, WHITE, MONO, 0f)
  val valueWidth = fw - 78f * 2 - 240f
  val valueX = 78f + 216f
  var y = 236f
  rows.forEach { row ->
    drawText(row.first, 78f, y, keyPaint)
    drawText(ellipsize(row.second, valuePaint, valueWidth), valueX, y, valuePaint)
    y += 74f
  }
  // 光标：终端版式的「还没输完」感，纯装饰
  drawRect(valueX, y - 24f, valueX + 20f, y + 4f, fill(argb(0.85f, accent)))

  val thumb = RectF(fw - 78f - 220f, fh - 78f - 300f, fw - 78f, fh - 78f)
  if (c.cover != null) {
    drawCover(c.cover, thumb)
  } else {
    drawRect(thumb, fill(argb(0.14f, accent)))
  }
  drawRect(thumb, stroke(argb(0.55f, accent), 2f))
  drawText("── end of record ──", 78f, fh - 96f, textPaint(24f, argb(0.35f, accent), MONO, 0.08f))
}

/** 7 · 黑胶：圆形唱片 + 圆形标签 */
private fun Canvas.drawVinylCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  vGradient(0f, fh, darken(accent, 0.62f), INK_DEEP)

  val cx = fw / 2f
  val cy = 350f
  val r = 300f
  drawCircle(cx, cy, r, fill(0xFF0B0B0D.toInt()))
  // 纹路：同心细线，密度向外递增（不用真纹理，太慢也没必要）
  var i = 0
  while (i < 11) {
    val rr = r - 18f - i * 28f
    if (rr <= 150f) break
    drawCircle(cx, cy, rr, stroke(argb(0.05f + i * 0.004f, Color.WHITE), 2f))
    i++
  }
  drawCircle(cx, cy, r, stroke(argb(0.10f, Color.WHITE), 3f))

  if (c.cover != null) {
    clipCircle(cx, cy, 148f) {
      drawCover(c.cover, RectF(cx - 148f, cy - 148f, cx + 148f, cy + 148f))
    }
  } else {
    drawCircle(cx, cy, 148f, fill(accent))
  }
  drawCircle(cx, cy, 14f, fill(INK_DEEP))

  val pad = 84f
  drawParagraph(c.title, pad, 780f, fw - pad * 2, textPaint(78f, WHITE, SANS_BOLD), 2)
  drawParagraph(
    c.metaOrKicker, pad, 900f, fw - pad * 2,
    textPaint(30f, argb(0.66f, Color.WHITE), SANS_MEDIUM, 0.06f), 1,
  )
  drawText(c.brand, pad, fh - 58f, textPaint(24f, argb(0.45f, Color.WHITE), SANS_MEDIUM, 0.3f))
  c.rating?.let {
    val paint = textPaint(32f, accent, SANS_MEDIUM, 0.04f)
    paint.textAlign = Paint.Align.RIGHT
    drawText("★ $it", fw - pad, fh - 58f, paint)
  }
}

/** 8 · 竖屏故事：9:16 满幅 + 底部大字 */
private fun Canvas.drawStoryCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(INK_DEEP)
  val art = c.cover ?: c.backdrop
  if (art != null) {
    drawCover(art, RectF(0f, 0f, fw, fh))
  } else {
    vGradient(0f, fh, darken(accent, 0.4f), INK_DEEP)
  }
  vGradient(0f, fh * 0.20f, argb(0.5f, Color.BLACK), Color.TRANSPARENT)
  // 文字区从 55% 开始压：9:16 画布上，底部渐变要足够长才托得住三行标题
  vGradient(fh * 0.55f, fh, Color.TRANSPARENT, argb(0.96f, Color.BLACK))

  val pad = 84f
  drawKickerChip(c.kicker, pad, 96f, accent)
  c.badge?.let {
    val paint = textPaint(30f, argb(0.85f, Color.WHITE), SANS_MEDIUM, 0.16f)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it.uppercase(), fw - pad, 96f + 46f, paint)
  }

  drawRect(pad, fh * 0.585f, pad + 96f, fh * 0.585f + 8f, fill(accent))
  var baseline = drawParagraph(
    c.title, pad, fh * 0.585f + 130f, fw - pad * 2, textPaint(112f, WHITE, SANS_BOLD), 3,
  )
  baseline = drawParagraph(
    c.metaOrKicker, pad, baseline + 16f, fw - pad * 2,
    textPaint(36f, argb(0.85f, Color.WHITE), SANS_MEDIUM, 0.05f), 2,
  )
  c.series?.let {
    drawParagraph(it, pad, baseline + 10f, fw - pad * 2, textPaint(30f, argb(0.6f, Color.WHITE), SANS_MEDIUM, 0.04f), 1)
  }

  drawText(c.brand, pad, fh - 96f, textPaint(28f, argb(0.6f, Color.WHITE), SANS_MEDIUM, 0.3f))
  c.rating?.let {
    val paint = textPaint(52f, accent, SANS_BOLD)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it, fw - pad, fh - 96f, paint)
  }
}

/** 9 · 拼贴：虚化背景 + 斜置白边海报 + 斜贴纸标题条 */
private fun Canvas.drawCollageCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  val back = c.backdrop ?: c.cover
  if (back != null) {
    drawCover(back, RectF(0f, 0f, fw, fh))
  } else {
    vGradient(0f, fh, darken(accent, 0.5f), INK_DEEP)
  }
  drawRect(0f, 0f, fw, fh, fill(argb(0.62f, Color.BLACK)))

  // 主图：斜 -4°，白边相纸
  val frame = RectF(128f, 268f, 604f, 988f)
  save()
  rotate(-4f, frame.centerX(), frame.centerY())
  drawRect(RectF(frame.left - 14f, frame.top - 14f, frame.right + 14f, frame.bottom + 14f), fill(Color.WHITE))
  if (c.cover != null) {
    drawCover(c.cover, frame)
  } else {
    drawRect(frame, fill(darken(accent, 0.7f)))
  }
  // 胶带：两条半透明纸条把相纸「粘」在背景上
  drawRect(RectF(frame.left + 40f, frame.top - 34f, frame.left + 190f, frame.top + 4f), fill(argb(0.55f, Color.WHITE)))
  drawRect(RectF(frame.right - 170f, frame.bottom - 6f, frame.right - 20f, frame.bottom + 32f), fill(argb(0.55f, Color.WHITE)))
  restore()

  // 标题条：斜 +3°，压在右下
  val strip = RectF(468f, 900f, 1010f, 1236f)
  save()
  rotate(3f, strip.centerX(), strip.centerY())
  drawRect(strip, fill(CARD_STRIP))
  val baseline = drawParagraph(
    c.title, strip.left + 44f, strip.top + 108f, strip.width() - 88f, textPaint(72f, INK, SERIF_BOLD), 3,
  )
  drawParagraph(
    c.metaOrKicker, strip.left + 44f, baseline + 18f, strip.width() - 88f,
    textPaint(26f, argb(0.55f, INK), SANS_MEDIUM, 0.05f), 2,
  )
  restore()

  drawText("${c.brand} · CARD", 128f, fh - 116f, textPaint(28f, argb(0.75f, Color.WHITE), SANS_MEDIUM, 0.12f))
  c.rating?.let {
    val paint = textPaint(44f, accent, SANS_BOLD)
    paint.textAlign = Paint.Align.RIGHT
    drawText(it, 1010f, fh - 108f, paint)
  }
}

/** 10 · 精选榜单：深底金线 + 横图 + 居中排版 */
private fun Canvas.drawAwardCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  vGradient(0f, fh, 0xFF101012.toInt(), 0xFF1C1710.toInt())

  // 细金框 + 四角小勾：让画面有「装裱」感，但不抢图
  val frame = RectF(46f, 46f, fw - 46f, fh - 46f)
  drawRect(frame, stroke(argb(0.5f, accent), 2f))
  val arm = 46f
  drawLine(frame.left, frame.top, frame.left + arm, frame.top, stroke(accent, 4f))
  drawLine(frame.left, frame.top, frame.left, frame.top + arm, stroke(accent, 4f))
  drawLine(frame.right, frame.top, frame.right - arm, frame.top, stroke(accent, 4f))
  drawLine(frame.right, frame.top, frame.right, frame.top + arm, stroke(accent, 4f))
  drawLine(frame.left, frame.bottom, frame.left + arm, frame.bottom, stroke(accent, 4f))
  drawLine(frame.left, frame.bottom, frame.left, frame.bottom - arm, stroke(accent, 4f))
  drawLine(frame.right, frame.bottom, frame.right - arm, frame.bottom, stroke(accent, 4f))
  drawLine(frame.right, frame.bottom, frame.right, frame.bottom - arm, stroke(accent, 4f))

  val headingPaint = textPaint(28f, argb(0.7f, accent), SANS_MEDIUM, 0.32f)
  headingPaint.textAlign = Paint.Align.CENTER
  drawText("${c.brand} SELECTION", fw / 2f, 148f, headingPaint)

  val photo = RectF(88f, 196f, fw - 88f, 196f + (fw - 176f) * 9f / 16f)
  if (c.cover != null) {
    drawCover(c.cover, photo)
  } else {
    vGradient(photo.top, photo.bottom, darken(accent, 0.5f), INK_DEEP)
  }

  val titlePaint = textPaint(84f, WHITE, SERIF_BOLD)
  titlePaint.textAlign = Paint.Align.CENTER
  val baseline = drawParagraph(c.title, fw / 2f, photo.bottom + 106f, fw - 220f, titlePaint, 2)
  drawRect(fw / 2f - 60f, baseline + 8f, fw / 2f + 60f, baseline + 12f, fill(accent))
  val metaPaint = textPaint(32f, argb(0.72f, Color.WHITE), SANS_MEDIUM, 0.08f)
  metaPaint.textAlign = Paint.Align.CENTER
  drawParagraph(c.meta, fw / 2f, baseline + 78f, fw - 260f, metaPaint, 2)

  val rowY = fh - 176f
  c.rating?.let {
    drawText(it, 130f, rowY, textPaint(64f, accent, SERIF_BOLD))
    drawText(c.labels.rating, 132f, rowY + 38f, textPaint(24f, argb(0.5f, Color.WHITE), SANS_MEDIUM, 0.16f))
  }
  c.runtime?.let {
    val paint = textPaint(34f, argb(0.8f, Color.WHITE), SANS_MEDIUM)
    paint.textAlign = Paint.Align.RIGHT
    drawText(ellipsize(it, paint, 320f), fw - 130f, rowY, paint)
  }
  c.director?.let {
    val paint = textPaint(28f, argb(0.5f, Color.WHITE), SANS_MEDIUM)
    paint.textAlign = Paint.Align.CENTER
    drawText("${c.labels.director} $it", fw / 2f, rowY + 26f, paint)
  }
}

/** 11 · 拍立得：白相纸 + 下方手写感标题 */
private fun Canvas.drawPolaroidCard(w: Int, h: Int, c: CineCardContent, accent: Int) {
  val fw = w.toFloat()
  val fh = h.toFloat()
  drawColor(POLAROID_BG)
  val paper = RectF(94f, 84f, fw - 94f, fh - 118f)
  drawRect(RectF(paper.left + 8f, paper.top + 12f, paper.right + 12f, paper.bottom + 14f), fill(argb(0.10f, INK)))
  drawRect(paper, fill(Color.WHITE))

  val photo = RectF(
    paper.left + 24f,
    paper.top + 24f,
    paper.right - 24f,
    paper.top + 24f + (paper.width() - 48f) * 0.92f,
  )
  if (c.cover != null) {
    drawCover(c.cover, photo)
  } else {
    vGradient(photo.top, photo.bottom, darken(accent, 0.55f), INK_DEEP)
  }

  val titlePaint = textPaint(64f, INK, SERIF_ITALIC)
  titlePaint.textAlign = Paint.Align.CENTER
  val baseline = drawParagraph(c.title, paper.centerX(), photo.bottom + 80f, paper.width() - 96f, titlePaint, 2)
  val metaPaint = textPaint(24f, argb(0.45f, INK), SANS_MEDIUM, 0.1f)
  metaPaint.textAlign = Paint.Align.CENTER
  drawParagraph(c.metaOrKicker, paper.centerX(), baseline + 8f, paper.width() - 96f, metaPaint, 1)

  drawText(c.brand, 94f, fh - 52f, textPaint(24f, argb(0.42f, INK), SANS_MEDIUM, 0.28f))
  c.rating?.let {
    val paint = textPaint(26f, argb(0.5f, INK), SANS_MEDIUM, 0.08f)
    paint.textAlign = Paint.Align.RIGHT
    drawText("★ $it", fw - 94f, fh - 52f, paint)
  }
}

// ───────────────────────────── 基础绘制 ─────────────────────────────

private val INK_DEEP = 0xFF07070A.toInt()
private val INK = 0xFF16161A.toInt()
private val WHITE = 0xFFFFFFFF.toInt()
private val PAPER = 0xFFF3EEE4.toInt()
private val PAPER_DEEP = 0xFFE8E1D2.toInt()
private val OUTSIDE = 0xFFBFB8A8.toInt()
private val FILM_BASE = 0xFF0A0B0C.toInt()
private val MAGAZINE_PAPER = 0xFFFBF8F3.toInt()
private val MINIMAL_PAPER = 0xFFF1EDE5.toInt()
private val TERMINAL_BG = 0xFF060A08.toInt()
private val POLAROID_BG = 0xFFE7E2D8.toInt()
private val CARD_STRIP = 0xFFF6F2E9.toInt()
private val FALLBACK_ACCENT = 0xFFC8A464.toInt()

private val SANS_NORMAL = Typeface.create("sans-serif", Typeface.NORMAL)
private val SANS_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL)
private val SANS_BOLD = Typeface.create("sans-serif", Typeface.BOLD)
private val SANS_LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL)
private val SERIF = Typeface.create("serif", Typeface.NORMAL)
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

/** 等比裁切铺满目标矩形（不拉伸变形） */
private fun Canvas.drawCover(src: Bitmap, dst: RectF, paint: Paint = imagePaint()) {
  if (dst.width() <= 0f || dst.height() <= 0f) return
  val scale = max(dst.width() / src.width, dst.height() / src.height)
  val w = src.width * scale
  val h = src.height * scale
  val left = dst.left + (dst.width() - w) / 2f
  val top = dst.top + (dst.height() - h) / 2f
  drawBitmap(src, null, RectF(left, top, left + w, top + h), paint)
}

private fun Canvas.clipRound(dst: RectF, radius: Float, block: () -> Unit) {
  save()
  clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
  block()
  restore()
}

private fun Canvas.clipCircle(cx: Float, cy: Float, radius: Float, block: () -> Unit) {
  save()
  clipPath(Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) })
  block()
  restore()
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
 * 按宽度断行。
 *
 * 先用 [Paint.breakText] 拿到能放下的字符数，再在这一段里找一个自然的断点
 * （空格 / 间隔号 / 斜杠）。中文没有空格，回退成按字断行 —— 卡片标题大多很短，
 * 这个粒度足够了。
 */
private fun wrapLines(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
  if (text.isBlank() || maxLines <= 0) return emptyList()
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
  if (start < text.length && lines.isNotEmpty()) {
    val lastIndex = lines.lastIndex
    lines[lastIndex] = ellipsize(lines[lastIndex], paint, maxWidth)
  }
  return lines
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

/** 胶片齿孔：一排圆角小孔，间距固定 */
private fun Canvas.sprockets(top: Float, bottom: Float, w: Int, holeW: Float, holeH: Float) {
  val paint = fill(0xFF1B1C1F.toInt())
  val height = bottom.coerceAtMost(top + holeH)
  var x = 40f
  while (x + holeW <= w - 40f) {
    drawRoundRect(RectF(x, top, x + holeW, height), 12f, 12f, paint)
    x += holeW + 62f
  }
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
