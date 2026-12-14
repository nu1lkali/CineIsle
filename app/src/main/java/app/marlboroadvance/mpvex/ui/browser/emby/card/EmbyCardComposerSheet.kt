package app.marlboroadvance.mpvex.ui.browser.emby.card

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
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyViewModel
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyImageLoader
import app.marlboroadvance.mpvex.ui.browser.emby.photo.PhotoStorage
import app.marlboroadvance.mpvex.ui.cine.card.CineCardContent
import app.marlboroadvance.mpvex.ui.cine.card.CineCardLabels
import app.marlboroadvance.mpvex.ui.cine.card.CineCardPerson
import app.marlboroadvance.mpvex.ui.cine.card.CineCardRenderer
import app.marlboroadvance.mpvex.ui.cine.card.CineCardStyle
import app.marlboroadvance.mpvex.ui.cine.card.buildCardContent
import app.marlboroadvance.mpvex.ui.cine.card.cardCastPeople
import app.marlboroadvance.mpvex.ui.cine.card.cardFileName
import app.marlboroadvance.mpvex.ui.cine.card.decodeCardBitmap
import app.marlboroadvance.mpvex.ui.cine.card.loadCardCast
import app.marlboroadvance.mpvex.ui.cine.card.shiftCardStyle
import app.marlboroadvance.mpvex.ui.cine.toCineMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * 经典 UI 的「生成卡片」面板：预览 + 选样式 + 模糊封面 + 存相册。
 *
 * ## 为什么另起一份，而不是复用 Cine 那个面板
 * 版式渲染器（[CineCardRenderer]）是共用的 —— 同一套 10 种卡片、同样的像素规则，
 * 两套 UI 存出来的成品必须一模一样。但**外壳**不能共用：Cine 那套面板长在
 * `CineTheme` 子树里（玻璃底、Cine 字阶、Cine 主按钮），而经典 UI 根本不在那个子树里，
 * 硬塞进去要么取不到主题、要么把经典页面染成 Cine 的观感。
 * 所以这里只换壳：Material 3 的抽屉 + 常规按钮，逻辑一行不改。
 *
 * ## 为什么预览直接画位图
 * 与 Cine 版同一个理由：卡片要按固定像素导出（1080 级），Compose 截屏只能拿屏幕那块，
 * 清晰度会跟着 density 漂。这里画出来的就是**成品本身**，所见即所存。
 *
 * ## 图为什么单独要一份大的
 * 列表用的封面地址是按卡片尺寸（420 宽）向服务端要的，直接拿去画 1080 宽的成品
 * 就是放大糊图。所以这里按导出尺寸重新拼一次地址（[EmbyViewModel.imageUrl]）。
 */
@Composable
internal fun EmbyCardComposerSheet(
  viewModel: EmbyViewModel,
  server: EmbyServer,
  item: EmbyItem,
  onDismissRequest: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val configuration = LocalConfiguration.current
  val screenWidth = configuration.screenWidthDp
  val screenHeight = configuration.screenHeightDp

  // 文案 / 角标 / 标题口径全部复用 Cine 的映射层：同一条片子在两套 UI 下
  // 卡面上写的东西必须一致，不能一边写「S1 · E4」一边写「第 1 集」。
  val media = remember(item, server.id) { viewModel.toCineMedia(server, item) }
  val posterUrl = remember(item, server.id) {
    viewModel.imageUrl(server, item, "Primary", CARD_SOURCE_WIDTH) ?: media.thumbUrl
  }
  val backdropUrl = remember(item, server.id) {
    viewModel.imageUrl(server, item, "Backdrop", CARD_SOURCE_BACKDROP_WIDTH)
  }

  var style by remember { mutableStateOf(CineCardStyle.Poster) }
  var blurCover by remember { mutableStateOf(false) }
  var poster by remember(item) { mutableStateOf<Bitmap?>(null) }
  var backdrop by remember(item) { mutableStateOf<Bitmap?>(null) }
  var cast by remember(item) { mutableStateOf<List<CineCardPerson>>(emptyList()) }
  var coverMissing by remember(item) { mutableStateOf(false) }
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

  // 图只取一次：换样式 / 勾模糊都只是重画，不重新下载
  LaunchedEffect(posterUrl, backdropUrl, server.id) {
    val people = cardCastPeople(item)
    val loaded = withContext(Dispatchers.IO) {
      val cover = posterUrl?.let { url ->
        EmbyImageLoader.downloadBytes(url)?.let(::decodeCardBitmap)
      }
      val back = backdropUrl
        ?.takeIf { it != posterUrl }
        ?.let { url -> EmbyImageLoader.downloadBytes(url)?.let(::decodeCardBitmap) }
      // 演员头像跟封面一起下：面板打开一次就全齐，换样式不再发请求
      val castList = if (people.isEmpty()) emptyList() else loadCardCast(server, people)
      Triple(cover, back, castList)
    }
    poster = loaded.first
    backdrop = loaded.second
    cast = loaded.third
    // fanart 也能当封面：只有横竖图都没有才算缺图
    coverMissing = loaded.first == null && loaded.second == null
  }

  LaunchedEffect(style, blurCover, poster, backdrop, cast) {
    val content: CineCardContent = buildCardContent(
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

  val previewWidth = (screenWidth.dp - 48.dp).coerceAtLeast(180.dp)
  val previewHeight = minOf(previewWidth / style.ratio, (screenHeight * 0.40f).dp)

  ModalBottomSheet(
    onDismissRequest = onDismissRequest,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    dragHandle = { BottomSheetDefaults.DragHandle() },
  ) {
    Column(modifier = Modifier.padding(bottom = 18.dp)) {
      // ── 头部：这条片子是谁 ──
      Column(modifier = Modifier.padding(horizontal = 24.dp)) {
        Text(
          text = stringResource(R.string.cine_action_generate_card),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = listOf(media.wideTitle, media.meta).filter { it.isNotBlank() }.joinToString(" · "),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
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
          // 与 Cine 面板同一套横滑逻辑，两套 UI 的预览手势必须一致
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
        val shape = RoundedCornerShape(12.dp)
        when {
          bitmap != null -> Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = media.wideTitle,
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxHeight()
              .aspectRatio(style.ratio)
              .clip(shape)
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
          )
          else -> Box(
            modifier = Modifier
              .fillMaxHeight()
              .aspectRatio(style.ratio)
              .clip(shape)
              .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(
              modifier = Modifier.width(26.dp).height(26.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (coverMissing) {
        Spacer(Modifier.height(8.dp))
        Text(
          text = stringResource(R.string.cine_card_cover_missing),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 24.dp),
        )
      }

      // ── 样式：横向一排，十种 ──
      Spacer(Modifier.height(16.dp))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.cine_card_style),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = stringResource(
            R.string.cine_card_style_count,
            CineCardStyle.entries.indexOf(style) + 1,
            CineCardStyle.entries.size,
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(Modifier.height(8.dp))
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 24.dp),
      ) {
        items(CineCardStyle.entries) { entry ->
          CardStylePill(
            label = stringResource(entry.labelRes),
            selected = entry == style,
            onClick = { style = entry },
          )
        }
      }

      // ── 首选项 + 保存 ──
      Spacer(Modifier.height(10.dp))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable(enabled = !saving) { blurCover = !blurCover }
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Checkbox(checked = blurCover, onCheckedChange = { blurCover = it }, enabled = !saving)
        Column(modifier = Modifier.padding(start = 4.dp)) {
          Text(
            text = stringResource(R.string.cine_card_blur_cover),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.cine_card_blur_cover_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(Modifier.height(12.dp))
      Button(
        onClick = ::save,
        enabled = !saving && rendered != null,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 24.dp)
          .height(48.dp),
      ) {
        Text(
          text = if (saving) {
            stringResource(R.string.cine_card_rendering)
          } else {
            stringResource(R.string.cine_card_save)
          },
        )
      }
    }
  }
}

/** 样式胶囊：选中走主色描边 + 浅底，未选中只有一圈细边 */
@Composable
private fun CardStylePill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val shape = RoundedCornerShape(50)
  val accent = MaterialTheme.colorScheme.primary
  Box(
    modifier = Modifier
      .clip(shape)
      .background(if (selected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface)
      .border(
        width = 1.dp,
        color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
        shape = shape,
      )
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
  }
}

/**
 * 向服务端要的封面宽度。
 *
 * 卡片最宽的一档是 1080（满版海报），取 1080 已够；再大只是白占带宽 ——
 * 服务端会按这个宽度重采样，原图更宽也不会更清晰。
 */
private const val CARD_SOURCE_WIDTH = 1080

/** 背景图要用在满版 / 拼贴里，按 1600 宽要一张 */
private const val CARD_SOURCE_BACKDROP_WIDTH = 1600
