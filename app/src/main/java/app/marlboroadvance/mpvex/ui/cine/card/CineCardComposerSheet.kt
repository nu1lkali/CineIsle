package app.marlboroadvance.mpvex.ui.cine.card

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyImageLoader
import app.marlboroadvance.mpvex.ui.browser.emby.photo.PhotoStorage
import app.marlboroadvance.mpvex.ui.cine.CineMediaUi
import app.marlboroadvance.mpvex.ui.cine.CineTheme
import app.marlboroadvance.mpvex.ui.cine.components.CinePrimaryButton
import app.marlboroadvance.mpvex.ui.cine.rememberCineScreenHeightDp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * 「生成卡片」面板：预览 + 选样式 + 首选项 + 存相册。
 *
 * ## 为什么是独立一层，而不是塞进长按菜单
 * 长按菜单是「对这条媒体做什么」的一次性选择；这里是**带预览的编辑态** ——
 * 用户要反复换样式看效果。把它做成菜单里的一页（[CineActionPage.CARD]）而不是
 * 再弹一个 Dialog：底部抽屉本身就在同一套玻璃层级里，叠两层浮层会很脏。
 *
 * ## 为什么预览直接画位图，而不是把 Compose 版式截屏
 * 卡片要按固定像素导出（1080 级），而 Compose 截屏只能拿到屏幕上那块的大小 ——
 * 在高密度屏上导出会跟着 density 变，低密度屏又不够清晰。这里用
 * [CineCardRenderer] 直接画到 Bitmap：预览显示的是**成品本身**，所见即所存。
 * 代价是版式得手写坐标，但十套模板反而因此能排得比 Compose 更自由。
 */
@Composable
internal fun CineCardComposerSheet(
  media: CineMediaUi,
  onDismissRequest: () -> Unit,
  /**
   * 封面 / 背景图地址，默认取 [CineMediaUi] 里那份**列表用**的缩略地址。
   *
   * ⚠️ 列表图是按卡片尺寸（420 / 720 宽）要的，直接拿去画 1080 宽的成品等于放大糊图。
   * 调用方手上有 ViewModel 时应该显式传一份大图地址（见 `CineActionSheet`），
   * 这样导出的卡片才是真清晰；没有大图地址时退回缩略图，功能不受影响。
   */
  posterUrl: String? = media.posterUrl,
  backdropUrl: String? = media.heroUrl,
  /**
   * 当前服务器 —— 只用来拼**演员头像**地址，不参与别的逻辑。
   *
   * 头像存在「人员」这个条目上（`/Items/{personId}/Images/Primary`），跟媒体的
   * `Primary` 是两条完全不同的路，所以必须要拿到 server；拿不到就退化成
   * 「首字圆片」，卡片照样能出。
   */
  server: EmbyServer? = null,
) {
  val colors = CineTheme.colors
  val type = CineTheme.type
  val space = CineTheme.space
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val screenHeight = rememberCineScreenHeightDp()
  val screenWidth = LocalConfiguration.current.screenWidthDp
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var style by remember { mutableStateOf(CineCardStyle.Poster) }
  var blurCover by remember { mutableStateOf(false) }
  var poster by remember(media.id) { mutableStateOf<Bitmap?>(null) }
  var backdrop by remember(media.id) { mutableStateOf<Bitmap?>(null) }
  var cast by remember(media.id) { mutableStateOf<List<CineCardPerson>>(emptyList()) }
  var coverMissing by remember(media.id) { mutableStateOf(false) }
  var rendered by remember { mutableStateOf<Bitmap?>(null) }
  var saving by remember { mutableStateOf(false) }

  val labels = CineCardLabels(
    year = stringResource(R.string.cine_card_label_year),
    runtime = stringResource(R.string.cine_card_label_runtime),
    genre = stringResource(R.string.cine_card_label_genre),
    rating = stringResource(R.string.cine_card_label_rating),
    director = stringResource(R.string.cine_card_label_director),
    studio = stringResource(R.string.cine_card_label_studio),
  )

  // 图片只取一次：换样式 / 勾模糊都只是重画，不重新下载
  LaunchedEffect(media.id, posterUrl, backdropUrl, server?.id) {
    val people = cardCastPeople(media.item)
    val loaded = withContext(Dispatchers.IO) {
      val cover = (posterUrl ?: media.thumbUrl)
        ?.let { url -> EmbyImageLoader.downloadBytes(url)?.let(::decodeCardBitmap) }
      val back = backdropUrl
        ?.takeIf { it != posterUrl }
        ?.let { url -> EmbyImageLoader.downloadBytes(url)?.let(::decodeCardBitmap) }
      // 演员头像跟封面一起下：面板打开一次就全齐，换样式不再发请求
      val castList = if (people.isEmpty() || server == null) {
        emptyList()
      } else {
        loadCardCast(server, people)
      }
      Triple(cover, back, castList)
    }
    poster = loaded.first
    backdrop = loaded.second
    cast = loaded.third
    // fanart 也能当封面：只有横竖图都没有才算缺图
    coverMissing = loaded.first == null && loaded.second == null
  }

  LaunchedEffect(style, blurCover, poster, backdrop, cast) {
    val content = buildCardContent(
      media = media,
      poster = poster,
      backdrop = backdrop,
      blurCover = blurCover,
      labels = labels,
      cast = cast,
    )
    rendered = withContext(Dispatchers.Default) { CineCardRenderer.render(style, content) }
  }

  val savedText = stringResource(R.string.cine_card_saved)
  fun save() {
    val bitmap = rendered ?: return
    if (saving) return
    saving = true
    scope.launch {
      val result = withContext(Dispatchers.IO + NonCancellable) {
        val bytes = ByteArrayOutputStream().use { out ->
          bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
          out.toByteArray()
        }
        PhotoStorage.writePhoto(
          context = context,
          fileName = cardFileName(media.title),
          mime = "image/png",
          bytes = bytes,
          saveDirUri = null,
          saveDirPath = null,
        )
      }
      saving = false
      Toast.makeText(
        context,
        when (result) {
          is PhotoStorage.Result.Success -> savedText
          is PhotoStorage.Result.Failure -> result.reason
        },
        Toast.LENGTH_LONG,
      ).show()
    }
  }

  val previewWidth = (screenWidth.dp - space.screenH * 2).coerceAtLeast(180.dp)
  val previewHeight = minOf(previewWidth / style.ratio, (screenHeight * 0.40f).dp)

  ModalBottomSheet(
    onDismissRequest = onDismissRequest,
    sheetState = sheetState,
    containerColor = colors.glassTint,
    tonalElevation = 0.dp,
    scrimColor = Color.Black.copy(alpha = if (colors.isLight) 0.34f else 0.52f),
    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    dragHandle = {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 10.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier = Modifier
            .width(36.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.glassBorder),
        )
      }
    },
  ) {
    Column(modifier = Modifier.padding(bottom = 18.dp)) {
      // ── 头部：这条片子是谁（卡片的全部信息来源）──
      Column(modifier = Modifier.padding(horizontal = space.screenH)) {
        Text(
          text = stringResource(R.string.cine_action_generate_card),
          style = type.sectionTitle,
          color = colors.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = listOf(media.wideTitle, media.meta).filter { it.isNotBlank() }.joinToString(" · "),
          style = type.cardMeta,
          color = colors.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(Modifier.height(14.dp))

      // ── 预览：显示的就是导出的那张图 ──
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(previewHeight)
          // 横滑切模板：预览本身就是成品图，手势只改样式、不重新下载素材
          .pointerInput(Unit) {
            var drag = 0f
            detectHorizontalDragGestures(
              onHorizontalDrag = { _, amount -> drag += amount },
              onDragEnd = {
                // 一次手势最多切一档：快滑累积位移很大，按档数换算会连跳好几张
                if (kotlin.math.abs(drag) >= 48f) {
                  style = shiftCardStyle(style, if (drag < 0f) 1 else -1)
                }
                drag = 0f
              },
              onDragCancel = { drag = 0f },
            )
          },
        contentAlignment = Alignment.Center,
      ) {
        val bitmap = rendered
        when {
          bitmap != null -> {
            val shape = RoundedCornerShape(12.dp)
            Image(
              bitmap = bitmap.asImageBitmap(),
              contentDescription = media.wideTitle,
              contentScale = ContentScale.Fit,
              modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(style.ratio)
                .clip(shape)
                .border(1.dp, colors.glassBorder, shape),
            )
          }
          else -> Box(
            modifier = Modifier
              .fillMaxHeight()
              .aspectRatio(style.ratio)
              .clip(RoundedCornerShape(12.dp))
              .background(colors.skeleton),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(
              modifier = Modifier.width(26.dp).height(26.dp),
              strokeWidth = 2.dp,
              color = colors.onSurfaceVariant,
            )
          }
        }
      }

      if (coverMissing) {
        Spacer(Modifier.height(8.dp))
        Text(
          text = stringResource(R.string.cine_card_cover_missing),
          style = type.cardMeta,
          color = colors.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = space.screenH),
        )
      }

      // ── 样式：横向一排，数量到十种，不折成网格（网格会挤走预览）──
      Spacer(Modifier.height(16.dp))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = space.screenH),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.cine_card_style),
          style = type.cardMeta,
          color = colors.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = stringResource(
            R.string.cine_card_style_count,
            CineCardStyle.entries.indexOf(style) + 1,
            CineCardStyle.entries.size,
          ),
          style = type.cardMeta,
          color = colors.onSurfaceVariant,
        )
      }
      Spacer(Modifier.height(8.dp))
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = space.screenH),
      ) {
        items(CineCardStyle.entries) { entry ->
          CardStyleChip(
            label = stringResource(entry.labelRes),
            selected = entry == style,
            onClick = { style = entry },
          )
        }
      }

      // ── 首选项 + 保存 ──
      Spacer(Modifier.height(14.dp))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable(enabled = !saving) { blurCover = !blurCover }
          .padding(horizontal = space.screenH - 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Checkbox(checked = blurCover, onCheckedChange = { blurCover = it }, enabled = !saving)
        Column(modifier = Modifier.padding(start = 4.dp)) {
          Text(
            text = stringResource(R.string.cine_card_blur_cover),
            style = type.itemTitle,
            color = colors.onSurface,
          )
          Text(
            text = stringResource(R.string.cine_card_blur_cover_hint),
            style = type.cardMeta,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(Modifier.height(12.dp))
      Box(modifier = Modifier.padding(horizontal = space.screenH)) {
        CinePrimaryButton(
          label = if (saving) {
            stringResource(R.string.cine_card_rendering)
          } else {
            stringResource(R.string.cine_card_save)
          },
          onClick = ::save,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}

/** 样式胶囊：选中才上强调色描边，未选中只有一层玻璃边 */
@Composable
private fun CardStyleChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val colors = CineTheme.colors
  val type = CineTheme.type
  val shape = RoundedCornerShape(50)
  Box(
    modifier = Modifier
      .clip(shape)
      .background(if (selected) colors.sectionAction.copy(alpha = 0.14f) else Color.Transparent)
      .border(1.dp, if (selected) colors.sectionAction else colors.glassBorder, shape)
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = type.cardMeta,
      color = if (selected) colors.sectionAction else colors.onSurfaceVariant,
      maxLines = 1,
    )
  }
}

/**
 * 文件名与解码都在 [CardExportSupport]（`CardExportSupport.kt`）：
 * 经典 UI 的同一份面板也要用，两处各写一遍迟早会漂。
 */
