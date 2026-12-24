package app.marlboroadvance.mpvex.ui.browser.photo

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

/**
 * 照片浏览器加载大图时的动态插画（`res/raw/photo_loading.gif`，600×400，3:2，48 帧 / 25fps）。
 *
 * ## 为什么放 `res/raw` 而不是 `res/drawable`
 *
 * `drawable/` 下的资源会被 Android 按「基准密度 mdpi」当成密度相关资源：
 * 系统会按设备密度**重新缩放**它（高分屏上被放大 ⇒ 发糊、尺寸随设备漂移）。
 * `raw/` 不做任何密度缩放，600×400 的原图像素原样交给解码器；
 * 显示尺寸再按「原始像素宽度换算成 dp」封顶（见 [width]），
 * 保证任何密度下都只缩不放 —— 高分屏清晰、3:2 比例不失真。
 *
 * ## 为什么用 Compose Canvas 自绘而不是 AndroidView + ImageView
 *
 * 上一版把 `AnimatedImageDrawable` 塞进 `AndroidView(ImageView)`，真机出现两类偶发问题：
 *  · 有时整块黑屏（`produceState` 解码还没回来 / 视图还没真正绘制）；
 *  · 有时动画不动（`ImageView` 的可见性变化会让 `AnimatedImageDrawable` 停掉，
 *    而 `update` 只在 drawable 换新时才 `start()`，同一实例不会再被重新启动）。
 * 现在改为自己画：Drawable 每次 `invalidateDrawable` 让 Compose 状态 `tick++`，
 * 只失效绘制、不触发重组；`start()/stop()` 由本组件生命周期严格配对。
 *
 * ## 两档解码（minSdk 26）
 *
 * - **API 28+**：[ImageDecoder] 解成 [AnimatedImageDrawable]（后台线程逐帧解码），
 *   经 `Drawable.Callback` 驱动重绘；
 * - **API 26~27**：退回 `android.graphics.Movie`：IO 线程解码，
 *   `withFrameNanos` 帧时钟推进 `setTime`，Canvas 等比缩放绘制。
 *
 * 解码一律在 [Dispatchers.IO] 上进行，且用 `openRawResource().readBytes()` +
 * `ByteBuffer` / `decodeByteArray`（不依赖资源压缩形态），首次进入加载态不卡主线程。
 */
@Composable
fun PhotoLoadingGif(
  modifier: Modifier = Modifier,
  /** 期望宽度上限；实际宽度还会被「GIF 原始像素宽度换算成 dp」封顶，避免放大发糊 */
  maxWidth: Dp = 240.dp,
) {
  val density = LocalDensity.current
  // 600px 原图在 4× 密度屏上 = 150dp；3× = 200dp（被 maxWidth 240dp 封顶在 200dp = 600px）；
  // 2× = 240dp（480px < 600px）。任何密度下显示宽度都不会超过原始像素数 ⇒ 不放大、不发糊。
  val width = minOf(maxWidth, with(density) { GIF_WIDTH_PX.toDp() })
  val sized = modifier
    .width(width)
    .aspectRatio(GIF_WIDTH_PX.toFloat() / GIF_HEIGHT_PX.toFloat())
    // 圆角矩形裁切（GIF 自带黄色底，裁掉四角后不再是一个生硬的直角矩形）
    .clip(RoundedCornerShape(GIF_CORNER_RADIUS_DP.dp))
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    AnimatedGif(sized)
  } else {
    MovieGif(sized)
  }
}

/** API 28+：`ImageDecoder` → `AnimatedImageDrawable`（后台解码），Compose Canvas 自绘 */
@Composable
private fun AnimatedGif(modifier: Modifier) {
  val context = LocalContext.current
  val drawable by produceState<Drawable?>(initialValue = null) {
    value = withContext(Dispatchers.IO) {
      runCatching {
        val bytes = readGifBytes(context)
        ImageDecoder.decodeDrawable(
          ImageDecoder.createSource(ByteBuffer.wrap(bytes)),
        ).also { d ->
          if (d is AnimatedImageDrawable) {
            // 无限循环：只播一遍就停住会像卡死
            d.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE)
          }
        }
      }.getOrNull()
    }
  }
  val current = drawable
  if (current == null) {
    // 解码完成前占住同样大小的位置，避免布局跳动
    Spacer(modifier = modifier)
    return
  }
  // Drawable 每就绪一帧调用 invalidateDrawable → tick++ → 失效 Canvas 绘制（不重组）
  var tick by remember(current) { mutableIntStateOf(0) }
  DisposableEffect(current) {
    current.callback = object : Drawable.Callback {
      override fun invalidateDrawable(who: Drawable) {
        tick++
      }

      override fun scheduleDrawable(who: Drawable, what: Runnable, whenMillis: Long) = Unit

      override fun unscheduleDrawable(who: Drawable, what: Runnable) = Unit
    }
    if (current is AnimatedImageDrawable) runCatching { current.start() }
    onDispose {
      if (current is AnimatedImageDrawable) runCatching { current.stop() }
      current.callback = null
    }
  }
  Canvas(modifier = modifier) {
    // 读取 tick：在绘制阶段建立订阅，invalidateDrawable 时只失效绘制
    @Suppress("UNUSED_VARIABLE")
    val frame = tick
    val native = drawContext.canvas.nativeCanvas
    val save = native.save()
    current.setBounds(0, 0, size.width.toInt(), size.height.toInt())
    current.draw(native)
    native.restoreToCount(save)
  }
}

/** API 26~27：`Movie` 兜底（IO 解码 + 帧时钟 + Canvas 等比缩放绘制） */
@Composable
private fun MovieGif(modifier: Modifier) {
  val context = LocalContext.current
  val movie by produceState<Movie?>(initialValue = null) {
    value = withContext(Dispatchers.IO) {
      runCatching {
        val bytes = readGifBytes(context)
        Movie.decodeByteArray(bytes, 0, bytes.size)
      }.getOrNull()
    }
  }
  val current = movie
  if (current == null) {
    Spacer(modifier = modifier)
    return
  }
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

/** 读取 GIF 原始字节（raw 资源不做密度缩放；用字节流避免资源压缩形态影响解码） */
private fun readGifBytes(context: Context): ByteArray =
  context.resources.openRawResource(R.raw.photo_loading).use { it.readBytes() }

/** GIF 原始像素尺寸（res/raw/photo_loading.gif：600×400，3:2） */
private const val GIF_WIDTH_PX = 600
private const val GIF_HEIGHT_PX = 400

/** 圆角矩形圆角半径（dp） */
private const val GIF_CORNER_RADIUS_DP = 12
