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
import androidx.compose.runtime.mutableStateOf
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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
 * ## 为什么用 Compose Canvas 自绘 + 进程级内存缓存
 *
 * 之前每次进入加载态都重新读资源 + 重新解码（`produceState` 随组合创建、随组合取消）：
 * 网络快 / 命中磁盘缓存时 Loading 态只有几十毫秒，解码还没完成加载就结束了 ⇒
 * 表现为「有些时候 loading 图不显示，只有黑屏」。
 * 现在改成 [PhotoLoadingGifCache] 进程级单例：**只解码一次**，结果（Drawable / Movie）
 * 留在内存里（状态对象驱动重组），之后任何一次加载态都能在首帧同步拿到图；
 * 首次解码在缓存自己的协程作用域里跑，不随某个页面销毁而被取消。
 *
 * 动画驱动：
 * - API 28+：[AnimatedImageDrawable] 每次 `invalidateDrawable` 让全局 `tick++`，
 *   Compose 只失效绘制、不重组；`start()/stop()` 由引用计数（retain/release）管理，
 *   多个加载态共享同一个实例，最后一个离开时停掉动画省电。
 * - API 26~27：`Movie`（`withFrameNanos` 帧时钟推进 `setTime`，Canvas 等比缩放绘制）。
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

/** API 28+：进程级缓存的 `AnimatedImageDrawable`，Compose Canvas 自绘 */
@Composable
private fun AnimatedGif(modifier: Modifier) {
  val context = LocalContext.current
  // 触发解码（缓存内部只解码一次，且不随本页面取消）
  LaunchedEffect(Unit) { PhotoLoadingGifCache.ensureDecoded(context) }
  DisposableEffect(Unit) {
    PhotoLoadingGifCache.retain()
    onDispose { PhotoLoadingGifCache.release() }
  }
  val current = PhotoLoadingGifCache.drawable.value
  if (current == null) {
    // 首次解码完成前占住同样大小的位置，避免布局跳动
    Spacer(modifier = modifier)
    return
  }
  Canvas(modifier = modifier) {
    // 读取全局 tick：在绘制阶段建立订阅，invalidateDrawable 时只失效绘制
    @Suppress("UNUSED_VARIABLE")
    val frame = PhotoLoadingGifCache.tick
    val native = drawContext.canvas.nativeCanvas
    val save = native.save()
    current.setBounds(0, 0, size.width.toInt(), size.height.toInt())
    current.draw(native)
    native.restoreToCount(save)
  }
}

/** API 26~27：进程级缓存的 `Movie`（帧时钟 + Canvas 等比缩放绘制） */
@Composable
private fun MovieGif(modifier: Modifier) {
  val context = LocalContext.current
  LaunchedEffect(Unit) { PhotoLoadingGifCache.ensureDecoded(context) }
  val current = PhotoLoadingGifCache.movie.value
  if (current == null) {
    Spacer(modifier = modifier)
    return
  }
  var frameMs by remember { mutableLongStateOf(0L) }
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

/**
 * 加载动画的进程级内存缓存：**只读一次 raw、只解码一次**，之后所有加载态共享同一份结果。
 *
 * - `drawable` / `movie` 用 Compose State 承载：解码完成时自动触发正在等待的加载态重组，
 *   首帧就能画出图，不再受「Loading 态太短、解码来不及」影响；
 * - `tick` 是全局帧计数：`AnimatedImageDrawable` 每解码好一帧就 `tick++`，
 *   所有引用它的 Canvas 在绘制阶段读到 tick 变化后重绘；
 * - `retain()/release()` 引用计数：有加载态在显示时 `start()` 动画，全部离开后 `stop()` 省电；
 * - 解码放在缓存自己的 `Main.immediate` 作用域（解码本身切到 IO），
 *   即使触发它的页面马上销毁，解码也会跑完并留在缓存里给下一次用。
 */
private object PhotoLoadingGifCache {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val lock = Any()

  val drawable = mutableStateOf<Drawable?>(null)
  val movie = mutableStateOf<Movie?>(null)
  private val tickState = mutableIntStateOf(0)

  /** 全局帧计数（绘制阶段读它建立订阅；只在主线程/绘制阶段读取） */
  val tick: Int get() = tickState.intValue

  private var decoding = false
  private var refCount = 0

  fun ensureDecoded(context: Context) {
    synchronized(lock) {
      if (decoding || drawable.value != null || movie.value != null) return
      decoding = true
    }
    val app = context.applicationContext
    scope.launch {
      val bytes = withContext(Dispatchers.IO) {
        runCatching {
          app.resources.openRawResource(R.raw.photo_loading).use { it.readBytes() }
        }.getOrNull()
      }
      if (bytes == null) {
        synchronized(lock) { decoding = false }
        return@launch
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val d = withContext(Dispatchers.IO) {
          runCatching {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
          }.getOrNull()
        }
        if (d != null) {
          if (d is AnimatedImageDrawable) {
            // 无限循环：只播一遍就停住会像卡死
            d.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE)
          }
          d.callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) {
              tickState.intValue = tickState.intValue + 1
            }

            override fun scheduleDrawable(who: Drawable, what: Runnable, whenMillis: Long) = Unit

            override fun unscheduleDrawable(who: Drawable, what: Runnable) = Unit
          }
          drawable.value = d
          synchronized(lock) {
            if (refCount > 0) (d as? AnimatedImageDrawable)?.let { runCatching { it.start() } }
          }
        }
      } else {
        val m = withContext(Dispatchers.IO) {
          runCatching { Movie.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
        if (m != null) movie.value = m
      }
      synchronized(lock) { decoding = false }
    }
  }

  fun retain() {
    synchronized(lock) {
      refCount++
      if (refCount == 1) {
        (drawable.value as? AnimatedImageDrawable)?.let { runCatching { it.start() } }
      }
    }
  }

  fun release() {
    synchronized(lock) {
      refCount = (refCount - 1).coerceAtLeast(0)
      if (refCount == 0) {
        (drawable.value as? AnimatedImageDrawable)?.let { runCatching { it.stop() } }
      }
    }
  }
}

/** GIF 原始像素尺寸（res/raw/photo_loading.gif：600×400，3:2） */
private const val GIF_WIDTH_PX = 600
private const val GIF_HEIGHT_PX = 400

/** 圆角矩形圆角半径（dp） */
private const val GIF_CORNER_RADIUS_DP = 12
