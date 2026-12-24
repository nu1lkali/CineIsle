package app.marlboroadvance.mpvex.ui.browser.photo

import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.marlboroadvance.mpvex.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 照片库网格页的加载动画（`res/raw/photo_loading.gif`，600×400，3:2）。
 *
 * ## 为什么放 `res/raw` 而不是 `res/drawable`
 *
 * `drawable/` 下的资源会被 Android 按「基准密度 mdpi」当成密度相关资源：
 * 系统会按设备密度**重新缩放**它（高分屏上被放大 ⇒ 发糊、尺寸随设备漂移）。
 * `raw/` 不做任何密度缩放，600×400 的原图像素原样交给解码器；
 * 显示尺寸再按「原始像素宽度换算成 dp」封顶（见 [width]），
 * 保证任何密度下都只缩不放 —— 高分屏清晰、3:2 比例不失真。
 *
 * ## 两档解码（minSdk 26）
 *
 * - **API 28+**：[ImageDecoder] 解成 [AnimatedImageDrawable]，自带后台线程逐帧解码 +
 *   硬件加速合成，循环播放不占主线程；用 [AndroidView] 里的 [ImageView] 承载
 *   （`AnimatedImageDrawable` 每帧 `invalidateSelf` 会让 ImageView 自己重绘，无需 Compose 每帧重组）。
 * - **API 26~27**：没有 `AnimatedImageDrawable`，退回 `android.graphics.Movie`：
 *   解码放 IO 线程，逐帧时间由 `withFrameNanos` 推进，Canvas 里按画布尺寸等比缩放后绘制。
 *
 * 解码一律在 [Dispatchers.IO] 上进行，首次进入加载态不卡主线程。
 */
@Composable
fun PhotoLoadingGif(
  modifier: Modifier = Modifier,
  /** 期望宽度上限；实际宽度还会被「GIF 原始像素宽度换算成 dp」封顶，避免放大发糊 */
  maxWidth: Dp = 180.dp,
) {
  val density = LocalDensity.current
  // 600px 原图在 4× 密度屏上 = 150dp；3× = 200dp（被 maxWidth 180dp 压到 540px < 600px）。
  // 任何密度下显示宽度都不会超过原始像素数 ⇒ 不放大、不发糊。
  val width = minOf(maxWidth, with(density) { GIF_WIDTH_PX.toDp() })
  val sized = modifier
    .width(width)
    .aspectRatio(GIF_WIDTH_PX.toFloat() / GIF_HEIGHT_PX.toFloat())
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    AnimatedGif(sized)
  } else {
    MovieGif(sized)
  }
}

/** API 28+：`ImageDecoder` → `AnimatedImageDrawable`（后台解码、硬件合成） */
@Composable
private fun AnimatedGif(modifier: Modifier) {
  val context = LocalContext.current
  val drawable by produceState<Drawable?>(initialValue = null) {
    value = withContext(Dispatchers.IO) {
      runCatching {
        ImageDecoder.decodeDrawable(
          ImageDecoder.createSource(context.resources, R.raw.photo_loading),
        ).also { d ->
          if (d is AnimatedImageDrawable) {
            // 无限循环：只播一遍就停住会像卡死
            d.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE)
          }
        }
      }.getOrNull()
    }
  }
  // 离开加载态（图已出来）时停掉动画、释放解码资源
  DisposableEffect(drawable) {
    onDispose { (drawable as? AnimatedImageDrawable)?.let { runCatching { it.stop() } } }
  }
  AndroidView(
    factory = { ctx ->
      ImageView(ctx).apply {
        // 3:2 的容器已由 Modifier 定死，FIT_CENTER 保证不变形、不留错位
        scaleType = ImageView.ScaleType.FIT_CENTER
      }
    },
    update = { view ->
      if (view.drawable !== drawable) {
        view.setImageDrawable(drawable)
        (drawable as? AnimatedImageDrawable)?.let { runCatching { it.start() } }
      }
    },
    modifier = modifier,
  )
}

/** API 26~27：`Movie` 兜底（IO 解码 + 帧时钟 + Canvas 等比缩放绘制） */
@Composable
private fun MovieGif(modifier: Modifier) {
  val context = LocalContext.current
  val movie by produceState<Movie?>(initialValue = null) {
    value = withContext(Dispatchers.IO) {
      runCatching {
        context.resources.openRawResource(R.raw.photo_loading).use { Movie.decodeStream(it) }
      }.getOrNull()
    }
  }
  val current = movie ?: return
  var frameMs by remember(current) { mutableLongStateOf(0L) }
  // 帧时钟：每帧推进一次，只写 frameMs（绘制阶段读它 ⇒ 只失效绘制、不重组）
  LaunchedEffect(current) {
    val start = withFrameNanos { it }
    while (true) {
      withFrameNanos { now -> frameMs = (now - start) / 1_000_000L }
    }
  }
  val duration = current.duration().coerceAtLeast(1)
  val nativeWidth = current.width().coerceAtLeast(1)
  val nativeHeight = current.height().coerceAtLeast(1)
  Canvas(modifier = modifier) {
    val canvas = drawContext.canvas.nativeCanvas
    val save = canvas.save()
    canvas.scale(size.width / nativeWidth, size.height / nativeHeight)
    current.setTime((frameMs % duration).toInt())
    current.draw(canvas, 0f, 0f)
    canvas.restoreToCount(save)
  }
}

/** GIF 原始像素尺寸（res/raw/photo_loading.gif：600×400，3:2） */
private const val GIF_WIDTH_PX = 600
private const val GIF_HEIGHT_PX = 400
