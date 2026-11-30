package app.marlboroadvance.mpvex.ui.browser.emby.components

import android.view.View
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.marlboroadvance.mpvex.preferences.BrowserPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.ui.browser.emby.photo.EmbyPhotoPageImage
import app.marlboroadvance.mpvex.ui.browser.emby.photo.PhotoStorage
import app.marlboroadvance.mpvex.ui.browser.photo.PhotoViewerEntry
import app.marlboroadvance.mpvex.ui.browser.photo.SharedPhotoViewer
import app.marlboroadvance.mpvex.ui.browser.photo.rememberPhotoRotationState
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * 详情页的「剧照」横滑行。
 *
 * ## 为什么是一行横滑，而不是宫格
 * 剧照是**扫一眼**的信息，不承担「找片」的职责。宫格会把详情页拉长两三屏，
 * 用户在「简介 → 剧照 → 演职员」之间要滚很久才到播放按钮附近的内容；
 * 一行 16:9 缩略图既保住了「这里有几张画面」的提示，又不会喧宾夺主。
 * 想看大图的点开 [ShotViewerHost] 全屏看。
 *
 * ## 数据来源与缺失
 * 地址由 `EmbyViewModel.backdropUrls` 生成（走带序号的 `/Images/Backdrop/{i}`）。
 * 条目一张背景图都没有时，调用方**根本不渲染本组件**，而不是画一个「暂无剧照」的空盒子
 * —— 详情页本来就长，多一块空区域只会让人以为加载失败。
 *
 * @param urls 已按序号排好的剧照地址
 * @param onOpen 点击某张时的回调（传下标，供全屏查看器定位）
 * @param screenPadding 与页面其它分区一致的左右内边距
 * @param cardWidth 单张宽度；高度按 16:9 推导
 */
@Composable
fun ShotStrip(
  urls: List<String>,
  onOpen: (Int) -> Unit,
  modifier: Modifier = Modifier,
  screenPadding: Dp = 20.dp,
  itemGap: Dp = 12.dp,
  cardWidth: Dp = 232.dp,
  indexLabel: (Int) -> String = { "${it + 1} / ${urls.size}" },
) {
  if (urls.isEmpty()) return
  val listState = rememberLazyListState()
  val shape = RoundedCornerShape(14.dp)

  LazyRow(
    modifier = modifier,
    state = listState,
    contentPadding = PaddingValues(horizontal = screenPadding),
    horizontalArrangement = Arrangement.spacedBy(itemGap),
  ) {
    itemsIndexed(urls) { index, url ->
      Box(
        modifier = Modifier
          .width(cardWidth)
          .aspectRatio(16f / 9f)
          .clip(shape)
          // 底色用半透明黑而不是主题色：剧照在解码完成前需要一块「中性」的暗场，
          // 主题色会让每张缩略图在加载时闪不同颜色
          .background(Color.Black.copy(alpha = 0.28f))
          .clickable { onOpen(index) },
      ) {
        EmbyImage(
          url = url,
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
          // 232dp 宽 × 密度 3 ≈ 696px，给到 720 足够清晰且不吃内存
          maxWidth = 720,
        )
        // 序号角标：横滑行里没有「共几张」的其它提示，角标是最低成本的告知方式
        Box(
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
          Text(
            text = indexLabel(index),
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.W600,
          )
        }
      }
    }
  }
}

/**
 * 剧照查看器「跨层」通道。
 *
 * ## 为什么查看器不就地画，而要冒泡到 `MainActivity` 的最外层
 *
 * v378 之前 [ShotViewerHost] 是个 `Dialog`。`Dialog` 自带一个**独立 Window**，
 * 它的 `decorFitsSystemWindows` 恒为 true ⇒ 内容区被系统栏裁掉，外面那圈永远露出
 * 宿主 Activity 的底色。图铺满之后，上下各留一条「不是黑的」窄边，非常显眼。
 *
 * ⇒ 查看器必须与主界面**同在一个 Window**，且位于整棵 UI 的最外层
 * （`enableEdgeToEdge` 已经开了，最外层 Box 天然就是整屏、含系统栏）。
 * 但详情页在 `Navigator` 里面，把它挪到最外层会让 Compose 作用域断裂 ——
 * 所以「要画什么」要通过一个跨层通道交给 `MainActivity`，真正的渲染留在最外层。
 *
 * ## ⚠️ 为什么**不能**用 CompositionLocal（v379 第一版踩的坑）
 *
 * 第一版用的是 `compositionLocalOf { null }` + `CompositionLocalProvider`。
 * 看着很对，实际**点开剧照什么都不会发生** —— 因为 CompositionLocal 的传播方向是
 * **自上而下**：`Provider` 写在详情页里，只有**它下面**的子树能读到新值，
 * 而 `MainActivity` 里读取 `LocalShotViewer.current` 的那行在 Provider **外面**
 * （详情页位于 `Navigator` 内部，`Navigator` 又是最外层 Box 的兄弟）。
 * ⇒ 最外层永远读到默认值 null，查看器层不渲染，点击等于石沉大海。
 *
 * ⇒ 改用进程级的可观察状态 [ShotViewerController]：谁都能写、谁都能读，
 * 与 Compose 的树形结构无关。内容层只负责 `open(...)` / `dismiss()`，
 * 最外层只负责 `current`。
 *
 * 约定：
 * - 内容层（详情页）只 **写**，`MainActivity` 只 **读**；
 * - null = 没有查看器，最外层什么都不画（不做常驻透明覆盖层）；
 * - [ShotViewerScene.dismiss] 由内容层提供，保证关闭写的还是它自己那份 UI 状态。
 */
@Immutable
data class ShotViewerScene(
  /** 与 [ShotStrip] 同一份地址（顺序一致） */
  val urls: List<String>,
  /** 当前展示的下标；非 null 即「查看器已打开」 */
  val index: Int?,
  /** 下载文件名前缀（片名） */
  val namePrefix: String,
  /** 关闭查看器（内容层把自己的状态置回 null） */
  val dismiss: () -> Unit,
)

/**
 * 剧照查看器的跨层开关（**进程级**，不走 CompositionLocal）。
 *
 * 为什么是单例而不是 CompositionLocal：见 [ShotViewerScene] 的 KDoc ——
 * CompositionLocal 只能自上而下传播，而这里需要「内层写、最外层读」。
 *
 * 全局只有一个查看器，所以单例是安全的：同一时刻不可能有两个详情页在开剧照。
 */
object ShotViewerController {
  /**
   * 当前要画的场景；null = 没开。
   *
   * ⚠️ 必须是 `mutableStateOf`：`MainActivity` 在最外层组合里读它，
   *    写入后要能触发那一层重组，否则状态变了画面不变。
   */
  var current: ShotViewerScene? by mutableStateOf(null)
    private set

  /** 打开查看器（内容层调用，[scene] 里带上自己的 dismiss）。 */
  fun open(scene: ShotViewerScene) {
    current = scene
  }

  /** 关闭查看器。幂等：已经关了再调也不出错。 */
  fun dismiss() {
    current = null
  }
}

/**
 * 剧照全屏查看器。
 *
 * ## 为什么直接复用 `SharedPhotoViewer`，而不是再写一套
 *
 * 剧照全屏和「照片浏览器」对用户来说是**同一件事**：一屏一张、左右翻、双指放大、
 * 左下上一张/下一张、底部胶片条、底部信息栏、下拉关闭、返回键先退沉浸。
 * 这些交互原先在 `SharedPhotoViewer` 里已经写得很完整（Emby 照片与网络位置两个入口
 * 共用它），本文件早期那套自研版本（`LazyRow` + 自绘缩放 + 手搓序号）是重复实现，
 * 而且**永远追不上**：外壳每加一个交互（胶片条、幻灯片、下拉关闭…）剧照都得再抄一遍。
 *
 * ⇒ 现在本文件只剩**接线**：把剧照地址包成 `PhotoViewerEntry`，把「一页怎么画」
 * 交给 [EmbyPhotoPageImage]（它自带 zoomable、缩放进度、HEIC→JPEG 兜底、加载状态回填），
 * 把「胶片条一格怎么画」交给 [EmbyImage] 的对应尺寸请求。用户提的「小图预览也接过去」
 * 就是这层复用的自然结果 —— 不是另做一个，而是原本就有、只是之前没接。
 *
 * ## 与照片浏览器的差异（都只是参数差异，没有分支）
 * - 不播幻灯片（剧照是「扫一眼挑一张」的场景，自动翻页只会打乱）；
 * - 「保存」放在顶栏的更多菜单里，保留原来的「长按直接保存」；
 * - 不提供旋转（剧照横竖固定，旋转只会让人看不懂自己在看什么）。
 *
 * ## 黑边为什么能铺到状态栏 / 导航条底下
 *
 * ⚠️ 这是**两层**问题，少改一层都还是露白：
 *  1. 本页面不是 Dialog 了 —— `Dialog` 的窗口强制 `decorFitsSystemWindows = true`，
 *     内容区被限制在系统栏之内，外面那圈是宿主 Activity 露出的一截，**画什么都盖不住**。
 *     改成全屏叠加层（与主界面同在一个 Window、`enableEdgeToEdge` 已开）才能顶到屏幕物理边缘。
 *  2. 图仍然要**完整等比**显示，所以黑边不是靠放大画面填的，而是底色整块压成场景黑：
 *     状态栏 / 导航条区域原本透明（系统栏色由 `SystemBarStyle.auto` 决定，可能是白色），
 *     现在由这一层的纯黑背景盖住 ⇒ 深色系统栏图标在纯黑底上不可读，
 *     所以进入查看器期间强制切成浅色图标，退出还原。
 *
 * @param urls 与 [ShotStrip] 同一份地址（顺序一致，否则下标会对不上）
 * @param visibleIndex 当前展示的下标；null = 关闭
 */
@Composable
fun ShotViewerHost(
  urls: List<String>,
  visibleIndex: Int?,
  onDismiss: () -> Unit,
  /** 下载用的文件名前缀（一般传片名），最终落地为 `<前缀>_剧照_序号.jpg` */
  downloadNamePrefix: String = "",
) {
  val startIndex = visibleIndex ?: return
  if (urls.isEmpty()) return

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val browserPreferences = koinInject<BrowserPreferences>()
  val saveDirPath by browserPreferences.photoSaveDirPath.collectAsState()
  val saveDirUri by browserPreferences.photoSaveDirUri.collectAsState()

  // 剧照队列：地址本身就是稳定 key（同一部片的两组剧照靠 URL 里的序号区分），
  // meta 留空 —— 剧照没有「文件大小 / 拍摄日期」这类照片元信息，
  // 塞一个占位字符串只会让信息栏多一行假数据。
  val entries = remember(urls) {
    urls.mapIndexed { i, url ->
      PhotoViewerEntry(
        key = url,
        title = if (downloadNamePrefix.isBlank()) "剧照 ${i + 1}" else "$downloadNamePrefix · 剧照 ${i + 1}",
      )
    }
  }
  // ⚠️ pagerState 要按**这一批地址**重建：关闭后再打开另一部片的剧照时，
  //    最外层那一层是同一个组合位置，不加 key 会连着上一部片的页码/状态一起复用。
  val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, urls.lastIndex)) { urls.size }
  val rotation = rememberPhotoRotationState()

  // 系统栏图标：深色主题下本来就用透明 scrim 的浅色图标，不必管；
  // 其余情况进来强制浅色图标，退出（含返回键直接销毁页面）时还原。
  // ⚠️ 这里必须读 `LocalView.current`：控制器的目标窗口就是它所在的那个 Activity 的窗口。
  val systemBarController = rememberSystemBarAppearanceController(LocalView.current)
  DisposableEffect(Unit) {
    val restore = systemBarController.forceLightIcons()
    onDispose { restore() }
  }

  // 场景黑：铺满**整个窗口**（含系统栏区域）。
  // 不做 `.clickable` —— 点画面是外壳的「进出沉浸」，再叠一层点击会把那个手势吃掉。
  Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
    SharedPhotoViewer(
      entries = entries,
      pagerState = pagerState,
      title = downloadNamePrefix.ifBlank { "剧照" },
      // 剧照不播幻灯片：这是「挑一张看」的场景，自动翻页只会让人来不及看清
      autoPlaySlideshow = false,
      rotation = rotation,
      onBack = onDismiss,
      topBarActions = { chrome ->
        var showMenu by remember { mutableStateOf(false) }
        var saving by remember { mutableStateOf(false) }

        fun saveCurrent() {
          if (saving) return
          val i = chrome.currentIndex
          val target = urls.getOrNull(i) ?: return
          saving = true
          scope.launch {
            val bytes = EmbyImageLoader.downloadBytes(target)
            val result = if (bytes == null) {
              PhotoStorage.Result.Failure("图片下载失败")
            } else {
              PhotoStorage.writePhoto(
                context = context,
                fileName = buildShotFileName(downloadNamePrefix, i, target),
                mime = "image/jpeg",
                bytes = bytes,
                saveDirUri = saveDirUri,
                saveDirPath = saveDirPath,
              )
            }
            Toast.makeText(
              context,
              when (result) {
                is PhotoStorage.Result.Success -> "已保存到相册"
                is PhotoStorage.Result.Failure -> result.reason
              },
              Toast.LENGTH_SHORT,
            ).show()
            saving = false
          }
        }

        Box {
          IconButton(onClick = { showMenu = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "更多", tint = Color.White)
          }
          DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(
              text = { Text("保存到相册") },
              enabled = !saving,
              onClick = {
                showMenu = false
                saveCurrent()
              },
            )
          }
        }
      },
      renderPage = { index, zoomRegistry, loadRegistry, rotationDegrees, onTap ->
        // 剧照走详情页同一条地址；没有 JPEG 兜底路径（服务端原图就是 JPEG）
        EmbyPhotoPageImage(
          url = urls.getOrNull(index),
          fallbackUrl = null,
          contentDescription = entries.getOrNull(index)?.title,
          rotationDegrees = rotationDegrees,
          onTap = onTap,
          onLongPress = { },
          modifier = Modifier.fillMaxSize(),
          page = index,
          zoomRegistry = zoomRegistry,
          loadRegistry = loadRegistry,
        )
      },
      renderThumbnail = { index, modifier ->
        // 胶片条：故意**不用** `EmbyPhotoThumbnail` —— 那一格在失败时会画重试钮，
        // 而格子只有 44dp，重试钮会把「点一下跳到那张」这个唯一手势吃掉
        // （网络版在同样位置踩过这个坑）。`EmbyImage` 只有占位图，不抢手势。
        EmbyImage(
          url = urls.getOrNull(index),
          contentDescription = null,
          modifier = modifier,
          contentScale = ContentScale.Crop,
          // 44dp 宽 × 密度 3 ≈ 132px，给到 240 在 2.5x 屏上也不糊
          maxWidth = 240,
        )
      },
    )
  }
}

/**
 * 系统栏图标明暗的临时覆盖 + 还原。
 *
 * ⚠️ 为什么不能只靠 `WindowInsetsControllerCompat.isAppearanceLightStatusBars = false` 就完事：
 *   `enableEdgeToEdge(SystemBarStyle.auto(...))` 在**每次 Activity 重建 / 配置变化**时会把
 *   亮暗重新算一遍；这里只是看图用的临时覆盖，退出时必须按**进图之前的值**还回去，
 *   不能凭空写成某个固定值 —— 否则浅色主题下退出后状态栏白字白底，看起来像坏了。
 */
@Composable
private fun rememberSystemBarAppearanceController(view: View): SystemBarAppearanceController =
  remember(view) { SystemBarAppearanceController(view) }

private class SystemBarAppearanceController(
  private val view: View,
) {
  /** @return 还原函数；没有 Activity 时是空实现。 */
  fun forceLightIcons(): () -> Unit {
    val window = view.context.findActivity()?.window ?: return {}
    val controller = WindowCompat.getInsetsController(window, view)
    val prevStatus = controller.isAppearanceLightStatusBars
    val prevNav = controller.isAppearanceLightNavigationBars
    controller.isAppearanceLightStatusBars = false
    controller.isAppearanceLightNavigationBars = false
    return {
      controller.isAppearanceLightStatusBars = prevStatus
      controller.isAppearanceLightNavigationBars = prevNav
    }
  }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
  is android.app.Activity -> this
  is android.content.ContextWrapper -> baseContext.findActivity()
  else -> null
}

/** 生成落地文件名：`片名_剧照_03.jpg`。片名里的非法字符会被替换掉。 */
private fun buildShotFileName(prefix: String, index: Int, url: String): String {
  val safePrefix = prefix
    .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
    .trim('_')
    .take(40)
    .ifEmpty { "剧照" }
  val seq = (index + 1).toString().padStart(2, '0')
  // 用 URL 的 hash 尾巴避免同名覆盖（同一部片可能有两组剧照）
  val stamp = (url.hashCode() and 0xFFFF).toString(16)
  return "${safePrefix}_剧照_${seq}_$stamp.jpg"
}
