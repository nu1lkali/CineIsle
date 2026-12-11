package app.marlboroadvance.mpvex.ui.browser.emby

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ShuffleOn
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import app.marlboroadvance.mpvex.database.repository.SearchHistoryRepository
import app.marlboroadvance.mpvex.domain.emby.ChineseSubtitleBadgeScope
import app.marlboroadvance.mpvex.domain.emby.ChineseSubtitleFilter
import app.marlboroadvance.mpvex.domain.emby.ChineseSubtitleHit
import app.marlboroadvance.mpvex.domain.emby.ChineseSubtitleMarks
import app.marlboroadvance.mpvex.domain.emby.EmbyApiException
import app.marlboroadvance.mpvex.domain.emby.EmbyClient
import app.marlboroadvance.mpvex.domain.emby.EmbyFilterOptions
import app.marlboroadvance.mpvex.domain.emby.EmbyLibraryFilterState
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.EmbyScanQuery
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import app.marlboroadvance.mpvex.domain.emby.FolderLatestCache
import app.marlboroadvance.mpvex.domain.emby.FolderLatestOrder
import app.marlboroadvance.mpvex.domain.emby.FolderLatestPrewarm
import app.marlboroadvance.mpvex.domain.emby.applyFolderLatestOrder
import app.marlboroadvance.mpvex.domain.emby.computeFolderLatestOrder
import app.marlboroadvance.mpvex.domain.emby.orderIds
import app.marlboroadvance.mpvex.domain.emby.LibraryNameIndex
import app.marlboroadvance.mpvex.domain.emby.EmbyUserData
import app.marlboroadvance.mpvex.domain.smartmerge.OP_DONE
import app.marlboroadvance.mpvex.domain.smartmerge.SmartMergeCandidate
import app.marlboroadvance.mpvex.domain.smartmerge.SmartMergeManager
import app.marlboroadvance.mpvex.domain.smartmerge.SmartMergeMapper
import app.marlboroadvance.mpvex.domain.smartmerge.SmartMergeMatcher
import app.marlboroadvance.mpvex.domain.smartmerge.SmartMergeOperation
import app.marlboroadvance.mpvex.ui.browser.emby.smartmerge.SmartMergeDirectMergeDialog
import app.marlboroadvance.mpvex.ui.browser.emby.smartmerge.SmartMergeScreen
import app.marlboroadvance.mpvex.preferences.BrowserPreferences
import app.marlboroadvance.mpvex.preferences.preference.Preference
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.preferences.shouldResynthesizeCover
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.presentation.components.pullrefresh.PullRefreshGridBox
import app.marlboroadvance.mpvex.ui.browser.components.rememberSheetContentScrollGuard
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyCardStyle
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyFavoriteRandomIcon
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyGachaDrawDialog
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyGachaStyle
import app.marlboroadvance.mpvex.ui.browser.emby.components.GachaCard
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyImage
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyProgressBar
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyQuickMergeSheet
import app.marlboroadvance.mpvex.ui.browser.emby.components.ExtraAttachSheet
import app.marlboroadvance.mpvex.ui.browser.emby.components.truncateForToast
import app.marlboroadvance.mpvex.ui.browser.emby.components.MEDIA_BADGE_BG
import app.marlboroadvance.mpvex.ui.browser.emby.components.FOLDER_ICON_BLUE
import app.marlboroadvance.mpvex.ui.browser.emby.components.LocalEmbyAppearance
import app.marlboroadvance.mpvex.ui.browser.emby.components.VideoFeedIcon
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyItemActionsDialog
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyMediaActionsDialog
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyMediaCard
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbySearchFilter
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbySearchFilterRow
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbySearchLanding
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbySearchTopBar
import app.marlboroadvance.mpvex.ui.browser.emby.components.recommendImageUrl
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbySkeletonGrid
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbySkeletonList
import app.marlboroadvance.mpvex.ui.browser.emby.components.SearchHistoryPanel
import app.marlboroadvance.mpvex.ui.browser.emby.components.runEmbyLibraryAction
import app.marlboroadvance.mpvex.ui.browser.emby.photo.EmbyPhotoBrowserScreen
import app.marlboroadvance.mpvex.ui.browser.emby.photo.EmbyPhotoCard
import app.marlboroadvance.mpvex.ui.browser.emby.photo.EmbyPhotoGridScreen
import app.marlboroadvance.mpvex.ui.browser.emby.photo.photoSubtitle
import app.marlboroadvance.mpvex.ui.player.feed.VerticalFeedActivity
import app.marlboroadvance.mpvex.ui.player.feed.feedItemOf
import app.marlboroadvance.mpvex.ui.utils.LazyGridSideScrollbar
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import app.marlboroadvance.mpvex.ui.utils.BackdropMaterial
import app.marlboroadvance.mpvex.ui.utils.BusyOverlay
import app.marlboroadvance.mpvex.ui.utils.FormSheet
import app.marlboroadvance.mpvex.ui.utils.scrollToTop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Emby 媒体库浏览页（二级页面）。
 *
 * 页面结构：
 * 1. 顶栏：返回 + 媒体库名称 + 搜索
 * 2. 分类行：全部 / 继续播放 / 合集 / 收藏 / 文件夹
 * 3. 工具行：媒体数量 + 随机播放 + 视图样式 + 排序
 * 4. 媒体网格（海报 / 背景图 / 横幅三种样式）
 *
 * 层级导航：媒体库 →（影视剧）季列表 → 剧集列表 → 详情。
 * 单击行为：容器类继续下钻，其余打开详情页，播放由详情页发起。
 */
/**
 * 退出搜索时的内容快照：词 + 整批结果 + 总数 + 分页游标 + 滚动位置。
 * 再点放大镜进来时用它**原样回放** —— 不发请求、不看 cacheKey，
 * 切没切过分类、点得多快都不会闪出别的列表（见搜索 effect 的恢复分支）。
 *
 * 从详情页返回时的恢复走的是**同一条**回放路径（快照由 [EmbySearchMemory] 提供），
 * 所以两条来源的口径必须一致 —— 少一个字段就少一份还原。
 */
private data class EmbySearchSnapshot(
  val query: String,
  val items: List<EmbyItem>,
  val totalCount: Int,
  /**
   * 已向服务端消耗的条数（续页 StartIndex）。
   *
   * 回放时必须一起还原：只把 items 塞回去、游标留在 0 的话，
   * 返回后继续下滑会把第一页再拉一遍（同一批条目重复出现、且永远翻不到下一页）。
   */
  val consumedCount: Int = 0,
  val scrollIndex: Int,
  val scrollOffset: Int,
)

/**
 * 留存表里的快照 → 本页的快照。
 *
 * 两个类型刻意不合并：留存在 `ui.browser.emby` 这层要同时服务首页全库搜索
 * （没有分页游标）与库内搜索（没有结果页签），字段是并集；本页只关心自己那几个。
 */
private fun EmbySearchMemory.Snapshot.toLocalSnapshot(): EmbySearchSnapshot = EmbySearchSnapshot(
  query = query,
  items = items,
  totalCount = totalCount,
  consumedCount = consumedCount,
  scrollIndex = scrollIndex,
  scrollOffset = scrollOffset,
)

@Serializable
data class EmbyLibraryScreen(
  val libraryId: String,
  val title: String,
  val collectionType: String? = null,
  val includeItemTypes: List<String>? = null,
  /** 非空时本页 = 该人员的作品列表（预置 PersonIds 筛选），点击演员进作品用 */
  val personId: String? = null,
  val personName: String? = null,
  /**
   * 本页是「点进一个真实文件夹（Type=Folder）」下钻出来的页面。
   *
   * 为什么要单独标出来：库类型（CollectionType）只描述**库**的分类视角，
   * 不能拿来约束**文件夹内部**装了什么。一个「电影」库里，没被 Emby 识别成
   * Movie 的子目录会退化成普通 Folder，里面可能是 `Type=Video` 的视频、
   * 也可能是更深一层的目录 —— 若在这种页面上继续套 `IncludeItemTypes=Movie`
   * + `MediaTypes=Video` + `IsFolder=false`，服务端会把这一层的内容**整层滤空**
   * （症状：点进文件夹只剩几个子目录、视频全不见，而 Emby Web / Yamby 都显示得出来）。
   *
   * true 时本页改用「内容原样」口径：不限条目类型 / 不限媒体形态 / 不限是不是容器，
   * 这一层真实装了什么就铺什么（唯一例外见 [contentAsIsExclude]）。
   */
  val isFolderDive: Boolean = false,
  /**
   * 从父页带下来的分类档位（`EmbyCategory.name`），只在**本目录自己没有记忆**时生效。
   *
   * 为什么需要：分类档位是按 [libraryId]（= 当前目录 Id）分别记的，而每个子目录第一次
   * 进去必然没有记忆，于是永远回落「全部」。用户在下钻时看到的现象就是
   * 「刚从『文件夹』点进来，档位自己变回『全部』了，想再进一层还得重新点一次『文件夹』」。
   *
   * ⚠️ 优先级：本目录的记忆 > 本字段（父页当前档位）> 全部。
   *    记忆优先是为了保住原有能力：在某个目录里手动选过档位，以后从哪儿进来都还是那一档。
   *
   * ⚠️ 只由「点进一个 [Folder]」这类**结构性下钻**传，合集（BoxSet）之类容器不传 ——
   *    盒子里装的是影片，继承「合集」会把子页滤成一个盒子都没有的空页。
   */
  val inheritCategory: String? = null,
  /**
   * 本目录的**直接父目录 Id**（不知道时为 null）。
   *
   * 为什么要有：返回手势 / 顶栏返回键的语义定成「退到上一层目录」（文件管理器口径），
   * 而不是「弹历史栈」。弹栈退的是「上一次看的是哪」，用目录导航跳层之后两者会分叉，
   * 表现就是「从深目录跳回上层，再按返回又弹回深目录」。
   *
   * 有了这个字段，返回时不必先发一次网络请求去问祖先链 —— 已知就直连父级。
   * ⚠️ null 不等于「没有父级」，而是「这一层不知道自己父级是谁」（页面是由库里
   * 的 push 点构造的，那些地方未必有祖先信息）。null 时返回退化成「按祖先链现查一次」，
   * 见 `Content()` 里的 `goToParent`。
   */
  val parentId: String? = null,
  /**
   * 本库（这条下钻链的**根目录**）的名字，由最外层页面确定后**原样继承**下来。
   *
   * ## 为什么必须以「媒体库名称」为准
   *
   * Emby 里媒体库的名字是用户在服务端**手动设置**的，跟它索引的那个磁盘目录名
   * 完全是两回事：库可以叫「Movies_HD」，而挂的目录叫 `HD`、`张三`，
   * 甚至一长串无意义的名字 —— 换个挂载点就换个目录名，库名并不跟着变。
   *
   * `/Items/{Id}/Ancestors` 返回的那几层是**磁盘目录条目**，`Name` 给的是目录名；
   * 只有 `GET /Users/{uid}/Views` 里的 `Name` 才是库名，也是唯一权威来源。
   * 拿目录名当库名，就会出现「同一个库从首页进叫 A、从深层进叫 B」，
   * 以及「挂到张三目录就显示张三」。
   *
   * 所以口径是：库根那一行**只认媒体库列表里的名字**（见 `Content()` 里对
   * `EmbyClient.libraryDisplayName` 的查询，最终由 `resolveLibraryRowNames`
   * 统一裁决），`rootTitle` 只是缓存还没热（冷启动直进深层）时的兜底。
   *
   * ⚠️ 口径是「**这条链的根**」，不是「本页的父目录」：一旦带上就不再改写。
   * ⚠️ null = 这条链的根名字未知（例如直接进一个深层目录）。此时导航最外层
   *    回落到 `levelDisplayName` 的常规取值。
   */
  val rootTitle: String? = null,
  /**
   * [rootTitle] 属于哪一层（库根目录的 Id），与它成对出现、一起继承。
   *
   * 为什么要 Id 而不靠位置：祖先链的层数**不是固定的**。库根之上通常还有一层
   * Emby 的顶层视图（「媒体文件夹」），但直接进深层目录时链里又可能没有那层。
   * 按「第几行」去贴名字，一旦形态不同就贴错层 —— 实测出现过库名被贴到顶层视图上、
   * 真正的库根反而露出被裁短的短名。
   *
   * 有了 Id，导航里认「这一层的 Id 等于库根 Id」即可，不依赖链的形态。
   *
   * ⚠️ 但 Id 只覆盖「服务端把库根作为容器返回」这一种形态。实测更常见的是
   *    库根那一层被标成普通 `Folder`、名字就是磁盘目录名（`HD`），它的 Id
   *    跟库 Id 对不上 —— 那时要靠 `resolveLibraryRowNames` 的另外几条判据
   *    （父级 Id / 磁盘目录末段 / 名字分段）才认得出，详见该函数。
   */
  val rootId: String? = null,
  /**
   * 起播时已经确认的媒体库 Id；与 [rootId] 分开，后者可能只是目录导航的兜底根。
   * 历史 / 搜索 / 聚合等无法确认归属的入口保持 null，由播放器再行兜底判断。
   */
  val playbackLibraryId: String? = null,
) : Screen {
  // ⚠️ ExperimentalFoundationApi 是为了 `LazyGridScope.stickyHeader`（年份吸顶，清单 4.1）。
  // 它在 foundation 1.7 里从 Experimental 升为 Stable 了，但为兼容旧版本仍保留注解写法。
  @OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val viewModel: EmbyViewModel = viewModel(
      factory = EmbyViewModel.factory(context.applicationContext as Application),
    )
    val server by viewModel.currentServer.collectAsState()
    val scope = rememberCoroutineScope()

    /**
     * 上面那个名字属于哪一层。已经有就继承；没有说明**本页就是那条链的根**。
     *
     * ⚠️ 必须声明在 `chainRootTitle` **之前**：后者要按这个 Id 去查权威库名，
     *    局部 `val` 与局部 `fun` 一样，先声明后使用。
     */
    val chainRootId: String = rootId?.takeIf { it.isNotBlank() } ?: libraryId
    val launchLibraryId = playbackLibraryId?.takeIf { it.isNotBlank() }

    /**
     * 本页要往下传的「库根名」（见 [rootTitle]）。
     *
     * ⭐⭐ 取值优先级 —— 用户口径：**不管挂载的根目录叫 `HD`、`张三` 还是一串
     * 无意义的长名字，库根那一行都以「媒体库的名称」为准**：
     *
     * 1. `/Users/{uid}/Views` 里按 [chainRootId] 查到的库名。那是用户在 Emby 里
     *    手动给库起的名字（如「Movies_HD」），**唯一权威来源**，存在
     *    `EmbyClient` 的进程级缓存里，任何入口、任何页面都查得到（目录页 / 详情页
     *    跟首页未必共用同一个 ViewModel 实例，不能去读 `viewModel.libraries`）；
     * 2. 路由继承下来的 [rootTitle]：缓存还没热（冷启动直进深层）时的兜底；
     * 3. 本页标题：本页就是链的根时，标题正是进库那一刻看到的名字。
     *
     * ⚠️ 祖先链上那些 `Name` 是**磁盘目录名**，绝不参与库根命名 —— 库叫
     *    「Movies_HD」而它索引的目录叫 `HD`，两者本来就不是一回事。
     *    `/Items/{Id}/Ancestors` 给的是目录条目，不是库容器。
     *
     * ⚠️ 必须声明在 `navigateToLibraryLevel` / `openItem` 调用点**之前**。
     */
    val chainRootTitle: String =
      server?.let { EmbyClient.libraryDisplayName(it, chainRootId) }
        ?: rootTitle?.takeIf { it.isNotBlank() }
        ?: title.takeIf { it.isNotBlank() }
        ?: ""

    // ── 媒体库长按快速合并 ──
    // 与 Smart Merge 页共用同一个 Manager（快照 / 历史 / 安全检查完全一致）；
    // 差别只在合并完成后把结果直接写回本页列表，不等用户刷新。
    val smartMergeManager = koinInject<SmartMergeManager>()
    val smartMergeState by smartMergeManager.state.collectAsState()
    var quickMergeCandidates by remember { mutableStateOf<List<EmbyItem>>(emptyList()) }
    var quickMergeOpen by remember { mutableStateOf(false) }
    var quickMergeCandidate by remember { mutableStateOf<SmartMergeCandidate?>(null) }
    var quickMergePrimaryId by remember { mutableStateOf<String?>(null) }
    var quickMergeConfirmOpen by remember { mutableStateOf(false) }
    // 本页至少完成过一次快速合并：顶栏出现「智能合并历史」入口
    var quickMergedOnce by remember { mutableStateOf(false) }

    // ── 花絮绑定到影片（长按花絮 → 搜正片 → 两阶段绑定）──
    var attachExtras by remember { mutableStateOf<List<EmbyItem>>(emptyList()) }
    var attachSheetOpen by remember { mutableStateOf(false) }
    var attachQuery by remember { mutableStateOf("") }
    var attachResults by remember { mutableStateOf<List<EmbyItem>>(emptyList()) }
    var attachSelectedMovie by remember { mutableStateOf<EmbyItem?>(null) }
    var attachLoading by remember { mutableStateOf(false) }
    var attachError by remember { mutableStateOf<String?>(null) }
    // 搜索添加花絮（同目录之外也能手动加进来）
    var attachExtraQuery by remember { mutableStateOf("") }
    var attachExtraResults by remember { mutableStateOf<List<EmbyItem>>(emptyList()) }
    var attachExtraSearching by remember { mutableStateOf(false) }

    // 花絮绑定辅助：条目能不能当"被挂上去的花絮"（影视单片、非多版本）
    //
    // ⚠️ 只判「它自己能不能当花絮」，**不再有「同目录其它单片」这条路**：
    //   花絮来源只认长按的那一条（见下面 onAttachToMovie），其余要用搜索现加。
    //   原先按 `ParentId` 把同目录所有单片视频都拉进候选，结果是「长按一个花絮，
    //   弹窗里却摆着一整排同目录影片（甚至包含正片本身）」，用户勾选范围完全不可预期。
    fun canAttachAsExtra(item: EmbyItem): Boolean {
      if (item.Id.isNullOrBlank()) return false
      if (isFolderLike(item)) return false
      if (item.Type.equals("Person", ignoreCase = true) ||
        item.Type.equals("Photo", ignoreCase = true) ||
        item.Type.equals("PhotoAlbum", ignoreCase = true)
      ) return false
      return item.MediaSources.orEmpty().size <= 1
    }

    // ── 搜索态跨「详情页压栈」留存（需求：搜索结果返回保持 v1）──
    // nav3 只组合栈顶 entry，点进详情页时本页组合被销毁，页面内的 remember 全部归零 ——
    // 于是「搜索 → 点进详情 → 返回」落回浏览态（用户报障：返回直接回库首页）。
    // ticket 用 rememberSaveable：entry 只要还留在栈上就一直还原同一个值，出栈即换新值，
    // 于是「返回」取得回快照、「从首页重新进同一个库」必然取不到（不会误恢复上次搜索）。
    val searchTicket = rememberSaveable { java.util.UUID.randomUUID().toString() }
    // 服务器对不上就不复用：结果是那台服务端给的，换一台还回放等于显示并不存在的条目
    val restoredSearch = remember {
      EmbySearchMemory.take(searchTicket)?.takeIf { it.serverId == null || it.serverId == server?.id }
    }
    var searchQuery by remember { mutableStateOf(restoredSearch?.query ?: "") }
    var searchActive by remember { mutableStateOf(restoredSearch != null) }
    // 上一次搜索词：退出搜索时留存，再点放大镜进来时原样恢复 ——
    // 配合本页缓存（cacheKey 一致即命中），结果直接可见、不用重新搜
    var lastSearchQuery by remember { mutableStateOf(restoredSearch?.query ?: "") }
    // 退出搜索时拍下的内容快照 + 「刚进入搜索」的恢复标记：
    // 恢复只在进入的那一次生效，之后改词 / 换排序照常走防抖与网络。
    // 从详情页返回时初值就是留存表里那份 —— 走的是同一条回放路径，不另开一套。
    var lastSearchSnapshot by remember {
      mutableStateOf(restoredSearch?.toLocalSnapshot())
    }
    var pendingSearchRestore by remember { mutableStateOf(restoredSearch != null) }
    // 类型筛选：空集合 = 「全部」= 不加类型限制
    var searchFilters by remember { mutableStateOf(restoredSearch?.filters ?: emptySet()) }
    /**
     * 搜索范围：「仅本目录」开关。
     *
     * false（默认）= 全服搜索，与改造前完全一致 —— 请求参数、结果、缓存桶都不变，
     * 对没碰过这个开关的用户是**零差异**。
     *
     * true = 给请求加 `ParentId = 当前目录` + `Recursive = false`，只在这一层的
     * 直接子项里按名字找。解决的问题是「进到文件夹里想找其中一个子目录，
     * 全库搜索返回的却是别处的同名条目」。
     *
     * 为什么**不持久化**：这是个一次性的临时口径。若记进偏好，用户下次进来
     * 发现库根页搜不到东西（库根往下大多是子目录，recursive=false 基本为空），
     * 会当成搜索坏了。默认关 + 每次进来重置，行为永远可预期。
     * ⚠️ 「每次进来」指**新的 entry**：从详情页返回是回到同一次搜索，
     *    这一档必须跟着会话一起回来（否则返回后结果集会换一批，看着像搜索被重置了）。
     */
    var searchLocalOnly by remember { mutableStateOf(restoredSearch?.localOnly ?: false) }
    // 全服搜索与中文字幕扫描可能混入多个库；只有浏览态或「仅本目录」才能继承当前库归属。
    val visibleScopeLibraryId =
      if (searchQuery.isBlank() || searchLocalOnly) launchLibraryId else null
    // 上一次「由输入触发」的搜索词。用来区分这次重查是打字引起的（要 400ms 防抖），
    // 还是切排序 / 换类型筛选引起的（离散操作，立即重查）。
    var lastTypedQuery by remember { mutableStateOf("") }
    var showStyleDialog by remember { mutableStateOf(false) }

    // 搜索历史：与首页全库搜索共用同一张表 / 同一份历史 —— 共用范围限同一服务器
    val searchHistoryRepository = koinInject<SearchHistoryRepository>()
    // 按当前服务器隔离：remember key 带上服务器，切换后 Flow 重建、面板即时换历史
    val searchHistoryServerId = server?.id
    val searchHistoryFlow = remember(searchHistoryServerId) {
      searchHistoryRepository.observe(searchHistoryServerId)
    }
    val searchHistory by searchHistoryFlow.collectAsState(initial = emptyList())
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // ── 搜索页「推荐」（库内）──
    // 与首页搜索共用同一个 ViewModel / 同一套缓存，但**范围钉在这个库里**：
    // start 传 libraryId，取数时带 ParentId。没有刮削（连海报都没有）的条目会被
    // 过滤掉，宁可少推荐几条，也不在搜索页里摆一排空封面。
    val recommendViewModel: app.marlboroadvance.mpvex.ui.browser.emby.discover.SearchRecommendViewModel =
      viewModel(
        factory = app.marlboroadvance.mpvex.ui.browser.emby.discover.SearchRecommendViewModel.factory(
          context.applicationContext as android.app.Application,
        ),
      )
    val recommendState by recommendViewModel.state.collectAsState()
    val searchFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }

    // 排序方式 / 方向 / 卡片样式走偏好存储：重新进入媒体库、甚至重启 App 都沿用上次的选择
    val browserPreferences = koinInject<BrowserPreferences>()
    val sortBy by browserPreferences.embyLibrarySortBy.collectAsState()
    val sortOrderOverride by browserPreferences.embyLibrarySortOrder.collectAsState()
    // ── 演员列表（分类 = 演员）自己的排序 ──
    // 与媒体排序**分开存**：两套列表的合理默认方向不同（媒体「名称」升序、演员「作品数量」降序），
    // 共用一份偏好会互相顶掉；而且演员是本地排序，值域只有 名称 / 作品数量 / 随机 三项。
    val actorSortKey by browserPreferences.embyActorSort.collectAsState()
    val actorSortAsc by browserPreferences.embyActorSortAsc.collectAsState()
    val actorSort = remember(actorSortKey) { ActorSort.fromKey(actorSortKey) }
    // 随机种子：只在用户点「换一批」时变。直接 shuffled() 会在每次重组洗出新顺序，
    // 表现就是「手指还没动，头像自己换位了」。
    var actorRandomSeed by remember { mutableIntStateOf(Random.nextInt()) }
    val cardStyleName by browserPreferences.embyLibraryCardStyle.collectAsState()
    val cardStyle = remember(cardStyleName) { embyCardStyleFromName(cardStyleName) }

    // ── 「中文字幕」丝带的显示范围 ──
    // 设置里可以把它收窄到指定媒体库（默认全库显示）。库归属取**这条导航链的根 Id**：
    // 进库那一刻的 Id 就是库 Id，下钻时原样继承下来，所以整条链算同一个库。
    // ⚠️ 只有库名索引确认它确实是媒体库时才参与判定：深层目录 / 搜索 / 历史这些入口
    //    手里可能只是个普通目录 Id，拿它去比只会比出「不在勾选里」而误伤 —— 认不出就放行。
    val badgeScoped by browserPreferences.embyChineseSubtitleBadgeScoped.collectAsState()
    val badgeLibraries by browserPreferences.embyChineseSubtitleBadgeLibraries.collectAsState()
    val chineseRibbonVisible =
      remember(badgeScoped, badgeLibraries, server?.id, chainRootId) {
        val currentServer = server
        currentServer == null ||
          ChineseSubtitleBadgeScope.isVisible(
            scoped = badgeScoped,
            enabledKeys = badgeLibraries,
            serverId = currentServer.id,
            userId = currentServer.userId,
            libraryId = chainRootId,
            isKnownLibrary = EmbyClient.libraryDisplayName(currentServer, chainRootId) != null,
          )
      }

    // ── 视图模式 / 网格列数 ──
    // 和排序一样按用户选择持久化：从文件夹返回、重启 App 都保留上次选的排法。
    // （必须放在 browserPreferences 声明之后，否则引用不到。）
    val savedViewMode by browserPreferences.embyLibraryViewMode.collectAsState()
    val viewMode = remember(savedViewMode) { EmbyLibraryViewMode.fromKey(savedViewMode) }
    val gridColumns by browserPreferences.embyLibraryGridColumns.collectAsState()
    // 卡片标题行数（1 或 2，默认 1）。长片名一行放不下会被省略号截掉，调 2 行能看全，
    // 代价是卡片变高、一屏少看几条。
    val titleLines by browserPreferences.embyLibraryTitleLines.collectAsState()
    // 卡片右上角心形快捷收藏开关（默认开）。关掉后退回只读角标。
    val quickFavoriteEnabled by browserPreferences.embyQuickFavorite.collectAsState()
    // 搜索联想词列表是否收起（默认展开）。联想只是参考，用户收起后一直记着。
    val suggestCollapsed by browserPreferences.embySearchSuggestCollapsed.collectAsState()
    // 文件夹宫格封面是否随机合成（默认开）。改它会换一套缓存键，来回切不会串图。
    val folderRandomCover by browserPreferences.embyFolderRandomCover.collectAsState()
    // 随机播放的三个入口：单击下钻 or 长按下钻（默认前者）。用户可反转这组分工。
    val randomDrillDownOnTap by browserPreferences.embyRandomDrillDownOnTap.collectAsState()
    // 手势提示（Toast）总开关：嫌吵的人可以关掉，只留「取不到内容」那种失败提示。
    val randomGestureToast by browserPreferences.embyRandomGestureToast.collectAsState()
    // 合成策略：多久才允许把拼好的宫格封面换一批（默认「每次进入都重新合成」＝旧行为）。
    // 只影响「什么时候重取」，不影响取样方式（那是上面那个开关的事）。
    val coverRefreshPolicy by browserPreferences.embyFolderCoverRefreshPolicy.collectAsState()
    val coverRefreshHours by browserPreferences.embyFolderCoverRefreshHours.collectAsState()
    val coverRefreshDays by browserPreferences.embyFolderCoverRefreshDays.collectAsState()
    // 联想词的「自动收起」标记：不是用户手动收的，而是程序按下面的判据自己收的。
    // 单独一个状态而不是直接写偏好 —— 自动行为不该污染用户的手动选择。
    var suggestAutoCollapsed by remember { mutableStateOf(false) }
    // 快捷收藏的反馈 Toast：复用同一个实例、每次先 cancel，
    // 避免连点几张卡片时 Toast 在系统里排成一长串、越积越久。
    val quickFavoriteToast = remember { mutableStateOf<Toast?>(null) }
    // 没手动切过时跟随该排序项的自然方向：名称 / 年份升序，其余（加入时间、评分…）降序
    val sortOrder = sortOrderOverride.takeIf { it.isNotBlank() }
      ?: if (sortBy == "SortName" || sortBy == "ProductionYear") "Ascending" else "Descending"

    /**
     * 真正发给服务端的 `SortBy`。
     *
     * [FOLDER_LATEST_ADDED_SORT] 是**纯客户端**的排序语义，服务端不认识这个名字：
     * 直接传过去轻则被忽略、重则某些兼容层直接 400。这里把它换成 `SortName` ——
     * 服务端给的目录顺序只是兜底（没进排序结论的目录按原样垫在后面，
     * 见 [applyFolderLatestOrder]），真正的顺序由本地计算决定。
     */
    val serverSortBy = if (sortBy == FOLDER_LATEST_ADDED_SORT) "SortName" else sortBy

    // ── 分类（全部 / 继续播放 / 合集 / 收藏 / 文件夹）──
    // 和排序、筛选一样**按库持久化**：从库里下钻进一个文件夹再返回时，这一页的组合会被重建，
    // 只放在 remember 里的话分类会被打回「全部」。落盘后返回、甚至重启 App 都还在上次的档位。
    //
    // 三层优先级（v176）：
    //   ① 本目录自己的记忆 —— 用户在这个目录里手动选过档位就以它为准，从哪儿进来都一样；
    //   ② 父页带下来的档位 [inheritCategory] —— 下钻时「文件夹」不再自己退回「全部」；
    //   ③ 全部。
    // 注意 ② **不落盘**：继承只是一次性的带入，不该替用户把这个目录的选择也定死。
    val savedCategoryName = remember(libraryId) {
      browserPreferences.embyLibraryCategory(libraryId).get()
    }
    val savedCategory = remember(libraryId, inheritCategory) {
      EmbyCategory.entries.firstOrNull { it.name == savedCategoryName }
        ?: EmbyCategory.entries.firstOrNull { it.name == inheritCategory }
        ?: EmbyCategory.ALL
    }
    var category by remember(libraryId) { mutableStateOf(savedCategory) }
    /**
     * 当前档位是不是「继承来的、本页还没表过态」。
     *
     * 只影响一件事：下钻页的「全部 = 整个子树」穿透模式（[folderDiveRecursive]）。
     * 用户**主动**选「全部」才展开子树；继承来的「全部」应当停在「这一层装了什么就铺什么」，
     * 否则刚从文件夹点进来，子目录卡片就被递归摊平没了，等于换个地方再遇到同一个问题。
     */
    var categoryInherited by remember(libraryId) {
      mutableStateOf(savedCategoryName.isBlank() && inheritCategory != null)
    }
    /**
     * 「继承来的『文件夹』在本层一个子目录都没有」时已经自动落到「全部」了。
     *
     * 每页只自动落一次：用户之后若又手动切回「文件夹」，那是他的选择，
     * 再把他弹回「全部」就成了抢方向盘。
     */
    var autoFellBackToAll by remember(libraryId) { mutableStateOf(false) }
    /**
     * 「这个页面有没有『本目录』可言」—— 决定搜索框旁要不要摆「仅本目录」开关。
     *
     * 只有两种页面有：点进真实文件夹的下钻页，以及「文件夹」分类这一档（它铺的就是
     * 这一层的子目录）。库根页不给 —— 库根往下大多还是子目录，`Recursive = false`
     * 基本等于搜不到，摆一个「一开就没结果」的开关比不摆更糟。
     */
    val canScopeSearch = isFolderDive || category == EmbyCategory.FOLDER
    // 开关藏起来时必须把状态收回默认：否则切了档位后开关虽然不见了，
    // 搜索仍然悄悄带着 ParentId 走（cacheKey 里还有 scope=1），结果与界面说的不一致。
    LaunchedEffect(canScopeSearch) {
      if (!canScopeSearch) searchLocalOnly = false
    }

    // ── 顶栏「跳转到」下拉导航 ──
    // 与网络位置那边同一套范式（`NetworkBrowserScreen.PathNavigatorSheet`）：点标题弹
    // 底部抽屉，列出「库根 → 当前目录」逐级，点哪层跳哪层。
    // v370 起所有分类档都给这个入口（判据见下面的 [pathNavEnabled]）。
    //
    // 为什么 Emby 这边要单独拉数据而不是像网络位置那样从路径拆：Emby 是 **Id 树**，
    // 页面手里只有一个 `libraryId`，既不知道自己是第几层、也不知道上面还剩哪几级。
    // `/Items/{Id}/Ancestors` 一次给全（不含自己），比在 backStack 里反查可靠
    // ——从详情页跳进文件夹时栈里夹着详情页，直接进库时栈里根本没有父级。
    //
    // ⚠️ 顺序口径：这里拿到的是**由远到近**（库根在前、直接父目录在后），
    // 倒序已在 `EmbyViewModel.loadItemAncestors` 里做过一次。界面直接铺，
    // **不要再 `.reversed()`** —— 服务端原始顺序是由近到远，两处各翻一次等于没翻。
    var showPathNavigator by remember(libraryId) { mutableStateOf(false) }
    // 祖先链：null = 还没取 / 取失败。只在第一次打开抽屉时拉，不是每次进页面都发请求。
    var ancestors by remember(libraryId) { mutableStateOf<List<EmbyItem>?>(null) }
    var ancestorsLoading by remember(libraryId) { mutableStateOf(false) }
    LaunchedEffect(showPathNavigator, libraryId, server?.id) {
      val currentServer = server ?: return@LaunchedEffect
      if (!showPathNavigator) return@LaunchedEffect
      if (ancestors != null) return@LaunchedEffect
      ancestorsLoading = true
      val fetched = viewModel.loadItemAncestors(currentServer, libraryId)
      ancestors = fetched
      ancestorsLoading = false
      // 诊断：把整条祖先链逐层打出来（含 Path 与类型）。只在打开抽屉那一次输出，
      // 一次最多十几行，不刷屏；名字显示不对时靠它一眼看出是服务端给了什么。
      // 同时打出「库根名」的三项来源，方便区分「权威库名没查到」和「路由没继承到」。
      android.util.Log.d(
        "PathNav",
        "current=$title id=$libraryId levels=${fetched.size} " +
          "rootId=$chainRootId rootTitle=$chainRootTitle " +
          "authoritative=${EmbyClient.libraryDisplayName(currentServer, chainRootId)} " +
          "resolved=${resolveLibraryRowNames(fetched, EmbyClient.libraryNameIndex(currentServer), chainRootId, chainRootTitle, chainRootTitle)}",
      )
      fetched.forEachIndexed { i, a ->
        android.util.Log.d(
          "PathNav",
          "[$i] name=${a.Name} shown=${levelDisplayName(a)} sort=${a.SortName} " +
            "path=${a.Path} type=${a.Type} id=${a.Id}",
        )
      }
    }

    // ── 库根那一行叫什么（「Movies_HD」而不是「HD」）──
    //
    // 祖先链给的是**磁盘目录条目**，`Name` 天生是目录名（挂 `/mnt/data/HD` 就叫 `HD`、
    // 挂乱码目录就叫乱码）；用户在 Emby 里设置的库名只存在于 `/Users/{uid}/Views`。
    // 两者对不上，于是下拉导航里库根那一行显示成了目录名。
    //
    // 这里把「库名索引」与祖先链一起交给纯函数 `resolveLibraryRowNames` 算一次，
    // 得到「哪一行显示库名」。渲染、跳转标题、返回上级的标题都用这同一份结果 ——
    // 三处各算各的，迟早会出现「下拉里叫库名、跳过去顶栏又叫目录名」。
    //
    // ⚠️ 索引是进程级缓存（`EmbyClient`），首页刷过一次库列表就有；冷启动直进
    //    深层时为空 —— 那时只能退到「调用方已知的库根 Id」这一条，不影响功能。
    val libraryNameIndex =
      remember(server?.id, ancestors) {
        server?.let { EmbyClient.libraryNameIndex(it) } ?: LibraryNameIndex.EMPTY
      }
    val libraryRowNames =
      remember(ancestors, libraryNameIndex, chainRootId, chainRootTitle) {
        resolveLibraryRowNames(
          chain = ancestors.orEmpty(),
          index = libraryNameIndex,
          rootId = chainRootId,
          rootTitle = chainRootTitle,
          libraryName = chainRootTitle,
        )
      }

    /**
     * 抽屉实际铺出来的层级 = 祖先链 + （必要时）补一行虚拟库根。
     *
     * 判定逻辑全在纯函数 [buildPathLevels] 里（含「别补出两行同名」的四条闸门），
     * 这里有注释也只是指路 —— 那段条件挪进网络/UI 之间会被重组时机牵着走，
     * 已经出过一次「两行同名库根」的事故（库名与它索引的磁盘目录同名）。
     */
    val pathLevels =
      remember(ancestors, libraryRowNames, chainRootId, chainRootTitle, libraryId, title) {
        buildPathLevels(
          chain = ancestors.orEmpty(),
          rowNames = libraryRowNames,
          rootId = chainRootId,
          rootTitle = chainRootTitle,
          currentId = libraryId,
          // 抽屉末尾「当前位置」显示的就是本页标题：同名即重名，判定要用它
          currentTitle = title,
        )
      }

    /**
     * 传给抽屉的「行 Id → 库名」= 上面的识别结果 + [pathLevels] 补出来的那一行。
     *
     * 补位行的 [EmbyItem.Name] 已经是库名（取的是 [chainRootTitle]），但渲染侧不能只
     * 靠 `Name`：它同时用这张表判断「这一行是不是库根」，进而决定显示库名还是「首页」，
     * 以及点击是跳目录还是回首页。漏登记的直接后果就是补位行被当成普通目录，
     * 副标题显示成「媒体库」以外的东西（或干脆不显示），语义又散成两套。
     *
     * 只在识别结果为空时才补：识别出了库根就说明库里本来就有那一行，
     * 再补一条只会让表里出现两个「库根」。
     */
    val effectiveLibraryRowNames =
      remember(pathLevels, libraryRowNames, chainRootId, chainRootTitle) {
        val rootTitleText = chainRootTitle.takeIf { it.isNotBlank() }
        if (libraryRowNames.isEmpty() &&
          rootTitleText != null &&
          pathLevels.any { it.Id == chainRootId }
        ) {
          mapOf(chainRootId to rootTitleText)
        } else {
          libraryRowNames
        }
      }

    // ── 按层级跳转（目录导航 / 返回上一级共用的唯一入口）──
    //
    // 语义：跳到 [targetId] 这一层目录。栈里已经有它就截断过去（保住它原有的搜索态
    // 与滚动位置），没有就压一层。
    //
    // ⚠️ 这里**不再费劲维持栈的父子顺序** —— 因为返回的语义已经改成「按层级退到父目录」
    //    （见 `goToParent`），栈是否恰好等于层级链已经不影响返回的正确性。
    //    这一层简化同时解决了旧实现的一个坑：目标层不在栈里时直接 push，
    //    会让栈变成 [.., 深层, 浅层]，一按返回又弹回深层。
    fun navigateToLibraryLevel(targetId: String, title: String?, collectionType: String?, parentId: String?) {
      if (targetId == libraryId) return
      val idx = backStack.indexOfLast { screen ->
        screen is EmbyLibraryScreen && screen.libraryId == targetId
      }
      if (idx >= 0 && idx < backStack.lastIndex) {
        // ⚠️ 一次性截断，**不能** `while (...) removeLastOrNull()`：
        // `NavBackStack` 是 `MutableList<T>` 的类型别名，每个元素都是被导航器观察的
        // entry，逐条移除等于在同一个组合帧里改多次栈 —— 中间态会各触发一次重组。
        backStack.subList(idx + 1, backStack.size).clear()
      } else if (idx < 0) {
        backStack.add(
          EmbyLibraryScreen(
            libraryId = targetId,
            title = title ?: "",
            // 从祖先链 / 父目录跳过去 = 依然是文件夹视图，口径要跟着继承
            collectionType = collectionType ?: this.collectionType,
            isFolderDive = true,
            inheritCategory = category.name,
            // 带上父级，这样在目标层再按返回能正确回它的父目录
            parentId = parentId,
            // ⭐ 库根名一路继承：跳到别层之后，那层的导航最外层仍然是同一个库名，
            // 不会因为服务端在祖先链上给了个短名就变样。
            rootTitle = chainRootTitle,
            rootId = chainRootId,
            playbackLibraryId = launchLibraryId,
          ),
        )
      }
    }

    // ── 「返回上一级」= 去本目录的父目录（文件管理器口径）──
    //
    // ⚠️ 不用 `backStack.removeLastOrNull()`：弹栈退的是「上一次看的是哪」，
    // 用目录导航跳层之后两者会分叉（详见 `goToParent` 的说明与 `parentId` 字段）。
    //
    // 三级来源，越靠前越省事：
    //   ① 路由上带下来的 `parentId`（下钻 / 详情页跳转路径都有，零请求）；
    //   ② 顺手已经拉过的 `ancestors`（打开过抽屉的话就有，取最后一个之外的相邻项）；
    //   ③ 现查一次祖先链（会等待网络，但保证结果正确）；
    //   ④ 都拿不到 ⇒ 退回弹栈（等价于旧行为，至少不会卡住）。
    fun goToParent() {
      fun goAppHome() {
        // 栈底是 MainScreen（首页在它的 tab 0）：只清它之上的层，别把首页弹掉；
        // 同时用票据把 tab 切回 0，否则从收藏 / 历史 tab 进来的库会退回原 tab。
        app.marlboroadvance.mpvex.ui.browser.MainScreen.requestTab(0)
        if (backStack.size > 1) backStack.subList(1, backStack.size).clear()
      }

      fun doPop() {
        if (backStack.size > 1) backStack.removeLastOrNull()
      }

      // ⚠️⚠️ 本页就是这条链的**根**（库根）⇒ 再退一步就该离开这个库、回 App 首页。
      //
      //    这一条必须与目录导航**最外层那一行**的行为一致：那一行显示「首页」、
      //    点它回 App 首页。用户按返回键却跳到 Emby 的 root 目录页，
      //    就是「入口 / 跳转目标 / 返回行为三者不一致」。
      //
      //    ⚠️ 别用「祖先链里我是不是最外层」来判：祖先链**不含自己**，
      //    那个判据恒为假（`parentInChain` / `isAtLibraryTopLevel` 因此永远返回
      //    null / false）。判据就是 `libraryId == chainRootId`。
      if (libraryId == chainRootId) {
        goAppHome()
        return
      }

      fun goTo(parent: EmbyItem, parentOfParentId: String?) {
        val parentIdValue = parent.Id ?: return
        navigateToLibraryLevel(
          targetId = parentIdValue,
          // 目标是库根那类行时，名字与下拉导航里显示的完全一致（`libraryRowNames`
          // 就是下拉用的那一份）；其余层走 `levelDisplayName`，它同样会避开被裁剪过的名字。
          title =
            libraryRowNames[parentIdValue]
              ?: if (parentIdValue == chainRootId) {
                chainRootTitle.takeIf { it.isNotBlank() } ?: levelDisplayName(parent)
              } else {
                levelDisplayName(parent)
              },
          collectionType = parent.CollectionType,
          parentId = parentOfParentId,
        )
      }

      // 手上已经有祖先链（打开过目录导航就有）：直接按层级算，零请求。
      val chain = ancestors
      if (chain != null) {
        if (isAtLibraryTopLevel(chain, libraryId)) {
          // 自己在最上层 ⇒ 返回 = 离开这个库、回 App 首页（文件管理器「盘根再退」的手感）
          goAppHome()
          return
        }
        val parent = parentInChain(chain, libraryId)
        if (parent?.Id != null) {
          goTo(parent, parentInChain(chain, parent.Id)?.Id)
        } else {
          // 链里定位不到自己（不该发生）⇒ 保守弹栈
          doPop()
        }
        return
      }

      // 路由上带了父 Id：可以直接跳，但父级的标题要先问一次服务端
      // （没有标题的页面顶栏会是空的，比慢一点更糟），顺手把链缓存下来。
      val currentServer = server
      val knownParentId = parentId
      if (currentServer != null) {
        scope.launch {
          val fetched = viewModel.loadItemAncestors(currentServer, libraryId)
          ancestors = fetched
          if (isAtLibraryTopLevel(fetched, libraryId)) {
            goAppHome()
          } else {
            val parent = parentInChain(fetched, libraryId)
            val target = parent ?: knownParentId?.let { id -> viewModel.loadItem(currentServer, id) }
            if (target?.Id != null) {
              goTo(target, parentInChain(fetched, target.Id)?.Id)
            } else {
              doPop()
            }
          }
        }
      } else if (knownParentId != null) {
        // 只有 Id、没有链 ⇒ 先问一次父条目把名字拿到手。查不到才用无标题兜底
        // （顶栏空着总比显示错名字好，用户还能靠目录导航往下跳）。
        scope.launch {
          val parentItem = viewModel.loadItem(currentServer ?: return@launch, knownParentId)
          navigateToLibraryLevel(
            targetId = knownParentId,
            title = parentItem?.let { levelDisplayName(it) },
            collectionType = parentItem?.CollectionType,
            parentId = parentItem?.ParentId?.takeIf { it.isNotBlank() },
          )
        }
      } else {
        // 无服务器 / 端点不支持 ⇒ 退回旧行为，至少不卡住
        doPop()
      }
    }

    // ── 「照片视频混合库」的处置：内容原样铺开，不再让用户手选档位 ──
    // 家庭视频 / 照片这类库（collectionType = homevideos / mixed / 未知）里，同一个
    // 目录可能既有视频又有照片，也可能只有其中一种。以前的做法是在顶部摆一排
    // 「仅媒体 / 全部 / 仅照片」让用户先声明「我要看哪种」，两个硬伤：
    //   ① 默认档「仅媒体」= 只要视频，于是**一个只装照片的目录点进去是空的**
    //      （服务端被 MediaTypes=Video 滤光）—— 用户看到的就是「点进去什么都没有」；
    //   ② 用户得先知道这层装的是什么才能选对档位，而他要的恰恰是「点进去看看」。
    // 现在改成：这一层**真实装了什么就原样铺什么**（容器 / 视频 / 照片各用各自的卡片），
    // 与 Emby Web 的行为一致，也是唯一不需要用户先做判断的方案。
    // 纯视频库（movies / tvshows）与纯照片库（photos）不受影响，口径逐字节不变。
    val photoCapable = includeItemTypes == null && personId == null &&
      collectionType?.lowercase() in setOf(null, "mixed", "homevideos")
    // 「内容原样」只作用于「全部」分类 —— 其余分类（合集 / 收藏 / 文件夹 / 演员）
    // 各有自己的限定口径，不该被它改写。
    // 第二种进入「内容原样」的路径：本页是**点进真实文件夹**下钻来的（[isFolderDive]）。
    // 库类型管的是「库怎么分类」，管不了「这个文件夹里装了什么」——「电影」库里一个
    // 没被识别成 Movie 的子目录，里面可能全是 `Type=Video` 的视频；继续套库类型的
    // 白名单会把这层滤空。Emby Web 与 Yamby 在文件夹里都是「装什么铺什么」。
    val contentAsIs = (photoCapable || isFolderDive) && category == EmbyCategory.ALL
    // 「演员」分类 = 展示本库演员（头像网格 + 作品数角标）。
    // 进到某位演员的作品子页时 personId 非空，那时列表是媒体，不算演员模式
    val isActorListMode = category == EmbyCategory.ACTOR && personId == null
    /**
     * 本页是否给「跳转到」目录导航入口。
     *
     * 所有分类档都给（v370）：抽屉列的是**祖先链**（库根 → 当前层），它由
     * `/Items/{Id}/Ancestors` 按 Id 取，与「当前在铺哪一档内容」没有关系 ——
     * 「收藏 / 合集 / 继续播放」这些聚合档同样是在某个目录位置上看的，
     * 想跳到同级或上层目录的诉求一模一样，把入口藏起来只是让人多退几步。
     *
     * 只排除两种没有目录语义的页面：
     *  · 演员列表（[isActorListMode]）—— 铺的是人，不是目录；
     *  · 某演员的作品子页（`personId != null`）—— 那是「按人筛出来的结果」。
     *
     * ⚠️ 与 [canScopeSearch] 已经**解耦**：那个管的是搜索框旁的「仅本目录」，
     *    只在真有「本目录」的档位才成立，不要跟着一起放开。
     */
    val pathNavEnabled = !isActorListMode && personId == null

    // ── 筛选条件 ──
    // 各项可叠加；空集合、null、false 都代表「不限」。
    // 初始值从偏好里恢复（每个库一份 JSON），没筛过就是全空。
    val savedFilter = remember(libraryId) {
      runCatching {
        val raw = browserPreferences.embyLibraryFilter(libraryId).get()
        if (raw.isBlank()) {
          EmbyLibraryFilterState()
        } else {
          Json.decodeFromString<EmbyLibraryFilterState>(raw)
        }
      }.getOrDefault(EmbyLibraryFilterState())
    }
    // 筛选弹窗的开关。用 rememberSaveable：同一次 alive 期内旋转屏幕时，
    // 弹窗不该自己关掉 —— 用户可能正在里面勾选，一转屏全白干。
    // （下面那些 selected* 筛选项是**跨会话**语义，走 SharedPreferences 落盘，
    //  与这里的 saveable 是互补的两层，别混。）
    var showFilterDialog by rememberSaveable { mutableStateOf(false) }
    // 筛选条件收进一个状态容器；下面的 `by` 保持原来的字段名，页面其它引用零改动。
    // 演员作品子页：initialPersonId 非空时直接把它当成已选中的人员筛选。
    val filterState = remember(libraryId) {
      EmbyLibraryFilterUiState(savedFilter, initialPersonId = personId)
    }
    var selectedGenres by filterState.genresState
    var selectedTags by filterState.tagsState
    var selectedYears by filterState.yearsState
    var selectedRatings by filterState.officialRatingsState
    var selectedPersonIds by filterState.personIdsState
    var selectedStudioIds by filterState.studioIdsState
    var playedFilter by filterState.isPlayedState
    var hdFilter by filterState.isHDState
    var threeDFilter by filterState.is3DState
    var subtitlesFilter by filterState.hasSubtitlesState
    var chineseSubsOnly by filterState.chineseSubsOnlyState
    // ── 「中文字幕」标记配置 ──
    // 标记列表存在偏好里（可编辑、可恢复默认），不写死在代码里。
    // 在 remember 里同步 configure（而不是 LaunchedEffect）：保证任何扫描开始之前
    // 正则已经编译好，不会出现「先用旧规则扫一遍、再用新规则扫一遍」。
    val chineseMarksRaw by browserPreferences.embyChineseSubtitleMarks.collectAsState()
    val chineseMarks = remember(chineseMarksRaw) {
      ChineseSubtitleMarks.fromJson(chineseMarksRaw).also { ChineseSubtitleFilter.configure(it) }
    }
    var showMarksEditor by remember { mutableStateOf(false) }
    var minRating by filterState.minRatingState
    var favoriteOnly by filterState.favoriteOnlyState
    // 该库实际出现过的可选项，进页面时拉一次
    var filterOptions by remember { mutableStateOf(EmbyFilterOptions()) }

    // ── 筛选抽屉的「草稿」状态 ──
    // 用户要求：抽屉里怎么勾都不立刻生效，「确定」才应用（现在是一加类目就重筛一次）。
    // 做法是抽屉内所有控件都操作这一组草稿，点确定时一次性灌回上面的正式状态并落盘重载。
    // 用 showFilterDialog 作 key：每次打开都从当前正式状态重新快照，取消/关掉即丢弃草稿。
    var draftGenres by remember(showFilterDialog) { mutableStateOf(selectedGenres) }
    var draftTags by remember(showFilterDialog) { mutableStateOf(selectedTags) }
    var draftYears by remember(showFilterDialog) { mutableStateOf(selectedYears) }
    var draftRatings by remember(showFilterDialog) { mutableStateOf(selectedRatings) }
    var draftPlayed by remember(showFilterDialog) { mutableStateOf(playedFilter) }
    var draftSubtitles by remember(showFilterDialog) { mutableStateOf(subtitlesFilter) }
    var draftChinese by remember(showFilterDialog) { mutableStateOf(chineseSubsOnly) }
    var draftMinRating by remember(showFilterDialog) { mutableStateOf(minRating) }
    var draftFavorite by remember(showFilterDialog) { mutableStateOf(favoriteOnly) }

    val hasActiveFilter = !filterState.isEmpty

    /** 把当前筛选条件写回偏好，下次进这个库还带着 */
    fun persistFilter() {
      val state = filterState.snapshot()
      runCatching { browserPreferences.embyLibraryFilter(libraryId).set(Json.encodeToString(state)) }
    }

    // 列表缓存 key：库 + 分类 + 排序 + 搜索词。
    // 从详情页 / 播放器返回时这个 key 不变，于是直接命中缓存、不再发请求；
    // 只有用户下拉刷新或改了筛选条件才会真正重新拉取。
    // 中文字幕模式下**不要**把搜索词算进 key。
    // 中文字幕是按路径在客户端判的，扫描已经把整个库翻完，得到的就是完整的命中集。
    // 此时搜索只该在这份本地数据上做名字匹配（见下面的 localSearch），不该再问服务端。
    // 而一旦把搜索词算进 key，一敲字就换一个新桶，扫完那份数据在重组时就被丢掉了 ——
    // 只剩「再向服务端要一小截」这条路，于是出现「筛选里有、搜索却搜不到」。
    // 「查询口径」= 除了排序项 / 升降序之外，决定这一页到底在查什么的一切。
    // 单独抽出来是因为：排序只是同一批数据的另一个顺序，而下面那条「重拉回空就用
    // 上一份数据本地重排兜底」必须能判断「这次重载是不是只换了排序」。
    // 继承来的档位与主动选的同档位**查询口径不同**（见 folderDiveRecursive），
    // 不进 key 会让两种页面互相复用同一桶缓存 —— 一边是这一层，一边是整个子树。
    val querySignature = "inh=${if (categoryInherited) 1 else 0}|" +
      "${if (chineseSubsOnly) "" else searchQuery}|" +
      // 筛选段的格式与旧实现逐字节一致（见 EmbyLibraryFilterUiState.cacheSignature）：
      // 标记配置、搜索筛选、搜索范围都参与 key，浏览态不能因为这次重构而丢缓存。
      filterState.cacheSignature(
        chineseMarksSignature = chineseMarks.signature(),
        searchFilterNames = searchFilters.map { it.name }.sorted().joinToString(","),
        searchScope = if (searchQuery.isNotBlank() && searchLocalOnly) 1 else 0,
      )
    val cacheKey = "$libraryId|${category.name}|$sortBy|$sortOrder|$querySignature"
    // 同一批数据（只差排序）的口径串：用来认「上一份非空结果和这次查询是不是同一批」。
    val sortAgnosticKey = "$libraryId|${category.name}|$querySignature"
    val cachedEntry = remember(cacheKey) { EmbyLibraryCache.get(cacheKey) }

    // 搜索路径不从这里起值：搜索的「退出再进」由上面的快照（词+结果+滚动位置）回放，
    // 不读 cacheKey 缓存 —— 历史竞态写进缓存的脏条目（如全库媒体）不会闪出来。
    // 中文字幕是例外：它的 key 里没有搜索词，cachedEntry 就是「扫完那份命中集」，
    // 搜索要在这份上继续筛，所以这里必须照常起值（见下面的 localSearch）。
    val cachedItems =
      if (searchQuery.isBlank() || chineseSubsOnly) {
        cachedEntry?.items ?: emptyList()
      } else {
        emptyList()
      }
    // ⚠️ `pendingSearchRestore` 分支（也就是「从详情页返回」那一趟）必须放在最前面：
    //    直接以留存的那批结果起值，首帧就是完整列表 —— 否则会先空一帧（空态一闪）/
    //    或者先转一帧圈，用户看到的就是「返回后列表重新加载了一次」。
    //    标记只在这一趟为真，之后改词 / 切筛选照常按 cacheKey 从缓存或空集起值。
    val restoringSearch = pendingSearchRestore && searchQuery.isNotBlank()
    // 列表数据收进一个状态容器：初始值仍由「搜索恢复 / 缓存 / 中文字幕」三种来源决定，
    // 但只在这里算一次；下面用 by 委托保持原字段名。
    val contentState = remember(cacheKey) {
      EmbyLibraryContentState(
        initialItems = if (restoringSearch) restoredSearch?.items ?: emptyList() else cachedItems,
        initialTotalCount = when {
          restoringSearch -> restoredSearch?.totalCount ?: 0
          searchQuery.isBlank() || chineseSubsOnly -> cachedEntry?.totalCount ?: 0
          else -> 0
        },
        initialConsumedCount = when {
          restoringSearch -> restoredSearch?.consumedCount ?: 0
          searchQuery.isBlank() || chineseSubsOnly -> cachedEntry?.consumedCount ?: 0
          else -> 0
        },
        initialIsLoading = when {
          // 返回那一趟：数据已经随 items 一起落位，不该再转圈
          restoringSearch -> false
          // 中文字幕模式下仍在用扫完那份：有数据就不该再转圈
          searchQuery.isBlank() || chineseSubsOnly ->
            cachedEntry == null || cachedEntry.items.isEmpty()
          else -> true
        },
        // 中文字幕模式下搜索也沿用扫完那份的命中记录：
        // 否则卡片上「命中了哪个标记」的角标会在搜索时整片消失。
        initialChineseHits =
          if (searchQuery.isBlank() || chineseSubsOnly) {
            cachedEntry?.hits ?: emptyMap()
          } else {
            emptyMap()
          },
        initialScanScanned = if (searchQuery.isBlank()) cachedEntry?.scannedCount ?: 0 else 0,
      )
    }
    var items by contentState.itemsState
    var totalCount by contentState.totalCountState
    // ── 分页游标（与 PagedList.consumed 同一口径）──
    // 服务端**实际返回过**多少条 —— 下一页的 StartIndex 只能用它，绝不能用 items.size：
    // 客户端过滤（幽灵条目 / distinctBy 去重 / 类型白名单）会让 items.size 小于真实消耗，
    // 拿它当起始下标会让翻页窗口回退、同一段反复拉；一旦某页「全新条目为 0」，
    // items.size 冻结 ⇒ 同一个 StartIndex 被无限重拉 ⇒ 一直转圈还没响应
    // （十万级库里服务端混入重复 / 幽灵条目时必现）。缓存里一并存取：
    // 从缓存恢复列表时，续页游标也要跟着恢复，否则返回后续页会回到开头重拉。
    // 续页游标：服务端实际返回过多少条。绝不能用 items.size（客户端去重会让它偏小）。
    var consumedCount by contentState.consumedCountState
    // 续页闸门：触底回调每个滚动帧都会评估，没有它会把同一页并发拉好几遍
    // （照片网格 loadingMore 同款教训）
    var loadingMore by contentState.loadingMoreState
    // ── 「演员」分类的独立数据 ──
    // 不走上面媒体那套分页 / 缓存 / 中文字幕扫描：/Persons 一次性把演员给全，
    // 既没有下一页要续拉，也没有字幕可扫。单独存一份，两条路径互不干扰。
    var actorItems by contentState.actorItemsState
    var actorTotal by contentState.actorTotalState
    var actorCountLoaded by contentState.actorCountLoadedState
    var actorCountLoading by contentState.actorCountLoadingState
    var actorLoading by contentState.actorLoadingState
    var actorError by contentState.actorErrorState
    // 演员网格的**显示顺序**按当前排序派生，不原地改 actorItems：
    // 作品数是按 actorItems 下标分批统计的（见 loadNextActorCounts），
    // 把源列表重排会让「下一批从第几条开始」错位、甚至漏人。
    val displayedActors = remember(actorItems, actorSort, actorSortAsc, actorRandomSeed) {
      sortActors(actorItems, actorSort, actorSortAsc, actorRandomSeed)
    }
    var isLoading by contentState.isLoadingState
    var error by contentState.errorState
    val isRefreshing = remember { mutableStateOf(false) }
    // itemId → 命中的「中文字幕」标记：列表卡片直接显示是哪条标记命中的
    var chineseHits by contentState.chineseHitsState
    // 客户端筛选必须扫全库，这两个状态让 UI 能显示「已扫多少 / 命中多少」
    var scanScanned by contentState.scanScannedState
    var isScanning by contentState.isScanningState
    /**
     * 「这一层浏览列表」的最后一份快照，**刻意不随 cacheKey 重置**。
     *
     * 为什么需要它：`items` 是 `remember(cacheKey)`，而 cacheKey 里含搜索词 ——
     * 用户一敲字，key 就变，`items` 当场被重置成空。搜索分支原先拿 `items` 当
     * 「眼前这一层」做本地兜底，实际拿到的是**空列表**，于是那条兜底从来没生效过
     * （用户反馈「开了仅本目录还是搜不到那个文件夹」的真因）。
     *
     * 口径：进入搜索前的那一份浏览数据 = 这一层真实装了什么。
     * 只在浏览态更新（搜索态一律不碰），按 libraryId 重置 —— 换目录就是另一层了。
     */
    var layerItems by remember(libraryId) { mutableStateOf(emptyList<EmbyItem>()) }
    /**
     * [layerItems] 是在哪个「查询口径」下取的（见 [sortAgnosticKey]）。
     *
     * 它比 cacheKey 少了排序项与方向 —— 因为排序换的是「同一批数据的另一个顺序」。
     * 有了它，[load] 才能判断「这次整批重拉回空，是不是只换了排序」：
     * 是的话就把这份数据按新方向本地重排顶上，绝不让眼前有内容的列表变空。
     * 换了分类 / 筛选 / 搜索词就不匹配了，那时该空就空，不拿旧数据糊。
     */
    var layerItemsKey by remember(libraryId) { mutableStateOf<String?>(null) }
    // 浏览态每落一批数据就记一次；搜索态**不碰**（那时 items 装的是搜索命中，不是这一层）。
    // 不用 `remember(items)`：那会在 cacheKey 变化时跟着丢，就失去意义了。
    LaunchedEffect(items, searchQuery, sortAgnosticKey) {
      if (searchQuery.isBlank() && items.isNotEmpty()) {
        layerItems = items
        layerItemsKey = sortAgnosticKey
      }
    }
    // 正在跑的扫描任务：换筛选条件 / 退出页面时取消，避免旧扫描继续拉数据
    val scanJob = remember { mutableStateOf<Job?>(null) }
    // 长按选中的条目：非空时弹操作框（文件夹与媒体是两套菜单）
    var actionTarget by remember { mutableStateOf<EmbyItem?>(null) }

    /**
     * 「正在打开」整页加载层（v172）：随机播放 / 随机播放收藏 / 视界流 / 随机播放图片
     * 这四个入口在**取数阶段**是纯挂起的网络请求（递归下钻时能慢到几秒），
     * 以前这段时间屏幕上什么都不会动，用户会以为没点上、然后连点第二下。
     *
     * 与网络位置、Emby 详情页那一层是同一个全局入口（[AppLoadingIndicator]），
     * 所以「外观 → 加载动画」里换的样式 / 大小在这里同样生效。
     */
    var randomLaunching by remember { mutableStateOf(false) }

    /**
     * 遮罩的收尾时机：**宿主真的被盖住**才撤（见 [BusyOverlay] 的说明）。
     *
     * 随机播放 / 随机播放收藏 / 视界流 / 抽卡起播都是「拉起另一个 Activity」。
     * `startActivity` 返回只代表「请求已交给系统」，新页面此时还在走启动流程；
     * 在这一刻撤遮罩，看到的就是「转圈转了半秒 → 列表露出来 → 播放器才淡入」。
     * 改成等 `ON_STOP`：那一刻本页已被播放页完全遮住，遮罩和画面切换是同一瞬间。
     */
    val hostLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(hostLifecycleOwner) {
      val observer =
        LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_STOP) randomLaunching = false
        }
      hostLifecycleOwner.lifecycle.addObserver(observer)
      onDispose { hostLifecycleOwner.lifecycle.removeObserver(observer) }
    }

    /**
     * 兜底超时：播放器没起来（服务端拒绝 / 内核崩溃 / 起播被系统拦掉）时永远等不到
     * `ON_STOP`，遮罩会把整页锁死。到点强制撤掉 —— 宁可露出页面，也不能让用户卡在转圈上。
     */
    LaunchedEffect(randomLaunching) {
      if (!randomLaunching) return@LaunchedEffect
      delay(RANDOM_OVERLAY_SAFETY_MS)
      if (randomLaunching) randomLaunching = false
    }
  /** 长按发生的位置（root 坐标）：菜单锚在这里展开，而不是屏幕中间 */
  var menuAnchor by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }

    // 文件夹宫格封面：初值取自进程内缓存，从子页面返回时不会重新请求
    val folderCovers = remember {
      mutableStateMapOf<String, List<String>>().apply { putAll(EmbyFolderCoverCache.snapshot()) }
    }

    // 用缓存里的滚动位置初始化，返回时能停在原来那一屏
    val gridState = rememberLazyGridState(
      initialFirstVisibleItemIndex = cachedEntry?.scrollIndex ?: 0,
      initialFirstVisibleItemScrollOffset = cachedEntry?.scrollOffset ?: 0,
    )
    /**
     * 从详情页 / 播放器返回：把离开时那一屏接回来。
     *
     * 光靠上面那两个初始下标不够 —— 它们只在**第一次 measure 时列表里已经有条目**才作数。
     * 列表缓存是按口径分桶的（[EmbyLibraryCache] 上限 16），翻过几个目录就可能把这个桶挤掉；
     * 首帧为空时 LazyGrid 会把下标夹到 0，数据回来也不会自己回到原位。
     * 用户看到的就是「从详情页返回后回到顶部」。
     *
     * 所以位置单独存一份（[ListScrollMemory]，与条目缓存互不耦合），数据一旦落位就显式滚一次。
     * ⚠️ 只在**本次组合的第一次**取值（= 返回那一趟）：之后 cacheKey 变化
     *    （切分类 / 换排序 / 改筛选）按约定回顶，不接旧位置 —— 见下面那条
     *    `LaunchedEffect(cacheKey)` 的 else 分支。
     */
    val scrollMemoryKey = "emby-library|$cacheKey"
    // 待接回的位置 + 它属于哪个口径。口径变了就作废：切分类 / 换排序 / 改筛选之后
    // 呈现的是另一批内容，按约定要回顶，不能拿旧口径的位置去糊新列表。
    var pendingScrollRestore by remember {
      mutableStateOf(ListScrollMemory.get(scrollMemoryKey)?.let { scrollMemoryKey to it })
    }
    /**
     * 这一趟组合里是否已经接回过位置。
     *
     * 「文件夹最新添加时间」这一档的顺序是异步算出来的，落位后照例要回顶（见
     * `folderLatestAppliedGeneration`）。但从详情页返回时刚接回的位置不能被它抵掉，
     * 所以让它让位一次。
     */
    var positionRestored by remember { mutableStateOf(false) }
    LaunchedEffect(scrollMemoryKey, items.isNotEmpty()) {
      val pending = pendingScrollRestore ?: return@LaunchedEffect
      if (pending.first != scrollMemoryKey) {
        pendingScrollRestore = null
        return@LaunchedEffect
      }
      // 搜索态有自己的恢复路径（词 + 结果 + 位置整份回放），别在这里插一脚
      if (searchActive) {
        pendingScrollRestore = null
        return@LaunchedEffect
      }
      // 等数据落位：首帧条目还没到时滚一次会被夹到 0，等于白接
      if (items.isEmpty() || isActorListMode) return@LaunchedEffect
      pendingScrollRestore = null
      val (index, offset) = pending.second
      if (index > 0 || offset > 0) {
        positionRestored = true
        gridState.scrollToItem(index, offset)
      }
    }

    // 离开本页（压栈进详情 / 季 / 演员页）的那一刻，把当前搜索态记进留存表 ——
    // 返回时由上面那个 ticket 取回来（见 [EmbySearchMemory] 的说明）。
    // ⚠️ 必须在 onDispose 里拍，而不是在 LaunchedEffect 里跟着字段变：
    //    后者会在滚动时每帧写一次（一次滚动几十上百次写），这里只在"离开"写一次。
    // ⚠️ 用 rememberUpdatedState 转一手：cacheKey 一变（改词 / 切筛选），
    //    `items` 这些 remember(cacheKey) 都是**新实例**，闭包要是抓着首次组合的旧引用，
    //    写进去的就是过期快照（返回后看到的是上一个词的结果）。
    val searchSnapshotProvider = rememberUpdatedState<() -> EmbySearchMemory.Snapshot?> {
      if (!searchActive || searchQuery.isBlank()) {
        null
      } else {
        EmbySearchMemory.Snapshot(
          query = searchQuery,
          items = items,
          serverId = server?.id,
          totalCount = totalCount,
          consumedCount = consumedCount,
          filters = searchFilters,
          localOnly = searchLocalOnly,
          scrollIndex = gridState.firstVisibleItemIndex,
          scrollOffset = gridState.firstVisibleItemScrollOffset,
        )
      }
    }
    DisposableEffect(searchTicket) {
      onDispose {
        // 这里拿到的是**最后一次组合**更新过的取值函数，不是首次组合时的那份
        searchSnapshotProvider.value.invoke()?.let { EmbySearchMemory.attach(searchTicket, it) }
      }
    }

    // 换排序方式 / 切升降序之后，列表内容整体换了一批，滚动位置必须回到第一条 ——
    // 否则用户停在「第 200 个」，切完排序还停在 200 号位，看到的是一批顺序完全不同的条目。
    // 首次进入不触发：那时要保留上面从缓存恢复出来的位置。
    // `gridState` 是 remember 出来的（同一个对象跨排序存活），所以必须显式归位。
    var lastSortKey by remember { mutableStateOf("$sortBy|$sortOrder") }
    LaunchedEffect(sortBy, sortOrder) {
      val key = "$sortBy|$sortOrder"
      if (key != lastSortKey) {
        lastSortKey = key
        // 不带动画：整批内容都换了，滑动过去毫无意义还显得卡。
        // ⚠️ 回顶只能走 scrollToTop()（内部就是 requestScrollToItem）：`scrollToItem(0)`
        //    会把「滚到 0」落在**旧数据**上执行完，等新数据落位时 LazyGrid 又按
        //    `lastKnownFirstItemKey` 把原来那一屏的条目重新定位到它在新顺序里的位置
        //    （随机排序时被洗到中段）—— 表现就是「切了随机、画面停在列表中间」。
        //    规矩与根因见 ui/utils/ScrollToTop.kt。
        gridState.scrollToTop()
      }
    }

    // 季/集层级由 includeItemTypes 固定，优先于分类筛选
    // 「内容原样」档（混合库的「全部」）：条目类型完全不限 —— 容器 / 视频 / 照片
    // 都要，靠下面的 effectiveExclude + 本地过滤剔掉非内容的杂项。
    val effectiveTypes: List<String>? = when {
      includeItemTypes != null -> includeItemTypes
      contentAsIs -> null
      category.itemTypes != null -> category.itemTypes
      // 「全部」按库类型限定条目类型；否则 Emby 会把季、集和文件夹一起返回，列表是混的
      category == EmbyCategory.ALL -> allItemTypesFor(collectionType)
      else -> null
    }
    val effectiveFilters: List<String>? = if (includeItemTypes == null) category.filters else null
    // ── 文件夹「穿透」模式（用户需求）──
    // 进入某个真实文件夹后，「全部」不再只铺这一层，而是把**该文件夹下所有后代内容**
    // 递归铺开：例如「这个文件夹里有 4 个子目录」时，看到的是这 4 个子目录里的全部视频，
    // 而不是孤零零 4 张目录卡片。想逐层点进去看目录结构 —— 切「文件夹」分类，
    // 那一档仍然是不递归的一层（recursive=false），语义不变。
    // ⚠️ 只认**用户主动选的「全部」**：从父页继承来的「全部」不递归。否则「点进文件夹」
    //    这件事本身就等于把子树摊平，子目录卡片消失、想再下一层又得先点一次「文件夹」。
    val folderDiveRecursive = isFolderDive && category == EmbyCategory.ALL && !categoryInherited
    // 「内容原样」档**不递归**：这一层装了什么就铺什么（文件夹是文件夹、照片是照片），
    // 和 Emby Web 一样一层一层点进去。递归会把这层和它下面所有层级的东西混在一起，
    // 既看不出一层里有几个目录，也让分页失去意义。
    // 唯一例外就是上面的穿透模式 —— 那正是用户要的「全部 = 整个子树」。
    val recursive: Boolean =
      category != EmbyCategory.FOLDER && (!contentAsIs || folderDiveRecursive)
    // Emby 的 Recursive 查询默认会把文件夹一并返回。
    // 用户期望「全部」直接铺媒体，只有切到「文件夹」分类才看到文件夹，所以这里显式排除。
    // 「全部」只保留媒体本体：合集（BoxSet）单独放到「合集」分类里看，这里排除掉。
    // 例外：专门的「合集库」（collectionType = boxsets）本身装的就是合集，
    // 若也排除会把它剔空，所以只对非合集库生效。
    val excludeBoxSet = category == EmbyCategory.ALL &&
      collectionType?.lowercase() != "boxsets"
    // 「内容原样」档的排除清单：**容器一个都不排**（文件夹与相册都要当卡片显示、
    // 点得进去），只排掉确实不是内容的那些（季 / 曲目 / 有声书 / 电子书）。
    // 这几类在服务端没传 MediaTypes 时会跟着漏回来，本地过滤还有一道兜底。
    // 文件夹下钻时**不能排 Season**：Season 也是「文件夹里真实存在的子目录」，
    // 排掉它就成了「点进剧集目录看不到季」——与「装什么铺什么」相悖。
    val contentAsIsExclude = if (isFolderDive) {
      listOf("MusicAlbum", "MusicTrack", "AudioBook", "Book")
    } else {
      listOf("Season", "MusicAlbum", "MusicTrack", "AudioBook", "Book")
    }
    // 穿透模式要额外把**容器**排掉：递归查询会把每个子目录本身也返回，
    // 不排的话一屏里就是「4 个文件夹 + 它们下面几百个视频」混排 ——
    // 目录已经就地展开成内容了，再摆一张点进去还是同一批东西的卡片纯属重复。
    // 目录本身仍可在「文件夹」分类里看到并逐层下钻。
    val folderDiveRecursiveExclude =
      FOLDER_TYPES + listOf("Series", "Season", "PhotoAlbum", "BoxSet")
    val effectiveExclude: List<String>? = when {
      includeItemTypes != null -> null
      category == EmbyCategory.FOLDER -> null
      contentAsIs ->
        if (folderDiveRecursive) {
          (contentAsIsExclude + folderDiveRecursiveExclude).distinct()
        } else {
          contentAsIsExclude
        }
      excludeBoxSet -> FOLDER_TYPES + "BoxSet"
      else -> FOLDER_TYPES
    }
    // 只靠 ExcludeItemTypes 剔不干净：它按**类型名**筛，漏掉的类型（Season、MusicAlbum、
    // 以及库里混进的音频 / 图片 / 电子书）照样回来。这两个参数是官方的另外两道闸：
    // MediaTypes 按媒体形态筛（Video），IsFolder=false 把「本身不能播」的容器整体挡掉。
    // 「文件夹」「合集」分类要的就是容器，所以那两种分类不传。
    val effectiveMediaTypes: List<String>? = when {
      // ── 穿透模式（文件夹 + 全部）──
      // 这一档的语义是「把这个子树里的**内容**摊平给我看」，容器一个都不要。
      // 所以必须显式只要 Video / Photo —— **不能**沿用下面 contentAsIs 的 null。
      // 之前正是这里漏了：剧集库里 `mediaTypesFor` 会把 tvshows 判成 null（「顶层是
      // Series」，那个判断是为**库根**写的），再加上 contentAsIs 的 IsFolder=null，
      // 这个请求等于在说「什么都行」。服务端于是把子目录 / Series / Season 和 Episode
      // 一起算进 TotalRecordCount、一起塞进每一页：总数显示 1863，本地剔完只剩几十个；
      // 某一页恰好全是容器时更是整页被剔空 —— 就是「这一层没有可播放的内容」。
      // 总数、分页、顺序三件事都是从这个参数起错的，只能在请求这一层修。
      folderDiveRecursive -> listOf("Video", "Photo")
      // 内容原样：视频（Video）和照片（Photo）两种形态都要，只传一个就成了二选一
      contentAsIs -> null
      category == EmbyCategory.FOLDER || category == EmbyCategory.BOXSET -> null
      else -> mediaTypesFor(collectionType, includeItemTypes)
    }
    // 「内容原样」档**不传 IsFolder**：文件夹 / 相册这些容器本身就是要显示、
    // 要被点进去的卡片，传 false 会把它们全挡掉（那正是「点进文件夹一片空」的成因）。
    // 穿透模式是例外：它摆的就是摊平后的内容，容器不该作为卡片出现 ——
    // 而 IsFolder=false 是 Emby 官方口径里最硬的一道闸（ExcludeItemTypes 只按类型名筛，
    // 兼容层经常整个忽略），必须显式传。
    val effectiveIsFolder: Boolean? = when {
      folderDiveRecursive -> false
      contentAsIs -> null
      effectiveMediaTypes == null -> null
      else -> false
    }

    fun cacheItems() {
      EmbyLibraryCache.putItems(
        key = cacheKey,
        items = items,
        totalCount = totalCount,
        hits = chineseHits,
        scannedCount = scanScanned,
        // 分页游标一起存：从缓存恢复列表时续页位置才不会退回开头
        consumedCount = consumedCount,
        // 扫描中途被打断时缓存里只有前半截命中，标记成「不完整」，下次进来重扫
        complete = !isScanning,
      )
    }

    /**
     * 「类型 / 标签」是否命中当前筛选（维度内并集、维度间交集）。
     *
     * 这两维刻意不走服务端参数 —— `/Items?Genres=` / `?Tags=` 在部分 Emby 上会
     * 抛 SQLiteException（500）。改为拉回来本地按 Genres / Tags 判，结果一致且稳。
     * 字段已在 `ITEM_FIELDS` 里，不额外增加请求。
     */
    fun matchesGenreTagFilter(item: EmbyItem): Boolean =
      matchesSelectedNames(selectedGenres, item.Genres) &&
        matchesSelectedNames(selectedTags, item.Tags)

    /**
     * 把选中的类型 / 标签**名字**映射成服务端要的 **Id**（`GenreIds` / `TagIds`）。
     *
     * 按名字筛（`Genres=` / `Tags=`）会在部分服务端踩到坏列直接 500；
     * 按 Id 筛才是网页端的做法、也不会炸（见 `EmbyClient.getItems` 的 genreIds 说明）。
     * 名字→Id 的对照表来自 `/Genres`、`/Tags` 端点（[EmbyFilterOptions.genreItems]）。
     * 名字在表里查不到（换了库 / 选项变了）就跳过那一个 —— 宁可筛少，不要发个错 Id 查空。
     */
    fun genreIdsOf(names: Set<String>): List<String> =
      names.mapNotNull { n -> filterOptions.genreItems.firstOrNull { it.name == n }?.id }

    fun tagIdsOf(names: Set<String>): List<String> =
      names.mapNotNull { n -> filterOptions.tagItems.firstOrNull { it.name == n }?.id }

    /**
     * 这台服务器用 `GenreIds` / `TagIds` 筛可不可用。
     *
     * 未知时先按「可用」试一次（绝大多数 Emby 都支持）；试出 5xx 就记成不可用，
     * 之后直接走客户端本地筛，不会再每次白跑一趟失败请求。
     */
    fun supportsGenreIdFilter(serverId: Long): Boolean =
      browserPreferences.embyGenreIdFilterSupport(serverId).get() != "0"

    /**
     * 「中文字幕」的全量扫描。
     *
     * 为什么不能沿用「拉一页筛一页」：Emby 的 /Items 一页只给 PAGE_SIZE 条，
     * 客户端筛掉的条目**不占 StartIndex** —— 拿筛完的 items.size 当下一次的起始下标，
     * 翻页窗口会一直重叠、反复拉同一段，命中条目永远只有开头那一小撮
     * （表现就是「只能筛出一部分中文字幕视频」）。
     * 所以这里改成：把整个库逐页拉到底，逐页过滤、逐页把命中结果抛给 UI。
     */
    suspend fun runScan(current: EmbyServer) {
      // 已经有结果的 Id 集合：扫描期间库变了可能导致某条被重复返回，按 Id 去重
      val seen = HashSet<String>()
      items.forEach { item -> item.Id?.let { seen.add(it) } }
      val searching = searchQuery.isNotBlank()
      val scanned = viewModel.scanItems(
        server = current,
        query = EmbyScanQuery(
          // 搜索时默认保持原来的**全服**范围（不传 ParentId），不悄悄缩到当前库；
          // 只有用户显式打开「仅本目录」才缩到这一层（见 searchLocalOnly）。
          parentId = if (searching) {
            if (searchLocalOnly) libraryId else null
          } else {
            libraryId
          },
          // 类型同理沿用搜索那套（用户在搜索筛选里勾的），不套库视图的 effectiveTypes
          includeItemTypes = if (searching) {
            EmbySearchFilter.toItemTypes(searchFilters)
          } else {
            effectiveTypes
          },
          excludeItemTypes = if (searching) null else effectiveExclude,
          // 搜索时不再按「媒体形态 / 是不是容器」在**请求层**收窄：
          // 原来的搜索分支也没收窄（容器与否是拉回来之后在本地判的）。
          mediaTypes = if (searching) null else effectiveMediaTypes,
          isFolder = if (searching) null else effectiveIsFolder,
          filters = if (searching) null else effectiveFilters,
          // 搜索词交给服务端：扫的是「命中那批」而不是整库，
          // 但扫描照样一页一页翻到底 —— 这才是「筛选有、搜索也有」的关键。
          searchTerm = searchQuery.takeIf { it.isNotBlank() },
          // 扫描走服务端分页，排序得用服务端认识的那个值（见 serverSortBy）
          sortBy = serverSortBy,
          sortOrder = sortOrder,
          // 「仅本目录」= 不递归：只扫这一层的直接子项。浏览态照旧用算出来的 [recursive]。
          recursive = if (searching && searchLocalOnly) false else recursive,
          // 类型 / 标签刻意**不传给服务端**：这两个「按名字筛」的参数会让部分 Emby
          // 服务端的 /Items 直接抛 SQLiteException（500），且不同版本表现不一。
          // 改为拉回来之后在客户端按 item.Genres / item.Tags 过滤，结果一致但不再炸。
          years = selectedYears.toList().takeIf { it.isNotEmpty() },
          officialRatings = selectedRatings.toList().takeIf { it.isNotEmpty() },
          minCommunityRating = minRating,
          isFavorite = if (favoriteOnly) true else null,
          personIds = selectedPersonIds.toList().takeIf { it.isNotEmpty() },
          isPlayed = playedFilter,
          isHD = hdFilter,
          is3D = threeDFilter,
          hasSubtitles = subtitlesFilter,
          studioIds = selectedStudioIds.toList().takeIf { it.isNotEmpty() },
        ),
      ) { chunk ->
        // 回调在 IO 线程：这几步都是纯 CPU 活，放这里不会占 UI 线程
        // 先按类型 / 标签过滤掉不匹配的（服务端那两个参数不能用，见上面的说明）；
        // 中文字幕只在开关打开时才参与 —— 否则会把「只按类型/标签筛」的条目误杀。
        val byGenreTag = chunk.items.filter { matchesGenreTagFilter(it) }
        val matched: List<Pair<EmbyItem, ChineseSubtitleHit?>> = if (chineseSubsOnly) {
          ChineseSubtitleFilter.filter(byGenreTag)
        } else {
          // 不筛，只标注：这条扫描路径还会因为「类型 / 标签」筛选而走，
          // 那时 items 是全量回来的，但卡片照样要能打出中文字幕丝带
          byGenreTag.map { it to ChineseSubtitleFilter.hitOf(it) }
        }
        val fresh = matched.filter { (item, _) -> item.Id?.let { seen.add(it) } == true }
        withContext(Dispatchers.Main) {
          items = items + fresh.map { it.first }
          chineseHits = chineseHits + fresh
            .filter { (_, hit) -> hit != null }
            .associate { (item, hit) -> item.Id.orEmpty() to hit!! }
          scanScanned = chunk.scanned
          if (chunk.total > 0) totalCount = chunk.total
          cacheItems()
        }
      }
      withContext(Dispatchers.Main) {
        scanScanned = scanned
        isScanning = false
        isLoading = false
        cacheItems()
      }
    }

    /** 启动（或重启）一次扫描。旧的扫描先取消，免得两个扫描同时写同一份状态 */
    fun startScan(current: EmbyServer, reset: Boolean = true) {
      scanJob.value?.cancel()
      error = null
      isScanning = true
      // 换了筛选条件就是另一批结果：先把旧的清掉，否则新结果会追加在旧结果后面。
      // reset=false（续拉）时不动，保留已有结果。
      if (reset) {
        items = emptyList()
        chineseHits = emptyMap()
        scanScanned = 0
        totalCount = 0
        isLoading = true
      }
      scanJob.value = scope.launch {
        try {
          runScan(current)
        } catch (e: CancellationException) {
          // 被接替的扫描 / 页面退出取消：状态交给接替者，这里不要动
          throw e
        } catch (e: Throwable) {
          isScanning = false
          isLoading = false
          // 空串也算「没消息」：`error != null` 会走错误卡，但文案为空的卡片
          // 看起来就是一片空白（用户只会说「变空了」）。宁可回落到默认文案。
          error = e.message?.takeIf { it.isNotBlank() } ?: "加载失败"
        }
      }
    }

    // 加载代际计数：每次 load() 递增。响应回来时若代际已前进（期间用户又触发了别的加载），
    // 本次结果必须整批丢弃 —— 否则「退出搜索时遗留的全库媒体请求」会在用户进入搜索后
    // 姗姗返回，把搜索结果覆盖成浏览列表（用户「恢复搜索却显示所有媒体」就是它）。
    var loadGeneration by remember { mutableStateOf(0) }

    // 归位标记：数据**落位之后**把网格滚回顶部。
    // 为什么不能在触发处直接滚：那时新数据还没到，LazyGrid 会先按旧内容记下第一屏的 key，
    // 等新数据落位后再把那条重新定位到它在新顺序里的位置 —— 当场归位会被抵掉。
    // 真正生效的那次归位在 [load] 的 onSuccess（数据已落位）里做。
    // 置它的地方：切分类 / 换排序（含随机）/ 改筛选 / 下拉刷新。
    // 首次进入（要恢复上次浏览位置）与「退出搜索接回位置」两种情况**不会**置它。
    var pendingScrollTop by remember { mutableStateOf(false) }

    suspend fun load(reset: Boolean) {
      // 冷启动时当前服务器可能还没恢复，这里等一下，避免静默不加载
      val current = viewModel.currentServerOrAwait() ?: return
      // 续页同一时刻只允许一个在飞：触底回调每个滚动帧都会评估，没有这道闸门
      // 会把同一个 StartIndex 并发拉好几遍（照片网格同款做法）
      if (!reset && loadingMore) return
      // 整页重拉（含手动下拉）比在途的单条回读新：先作废回读令牌，
      // 免得它晚回来把刚拉回来的整页结果改回去。
      if (reset) viewModel.invalidateScrapeRefresh()
      val gen = ++loadGeneration
      val hasGenreTagFilter = selectedGenres.isNotEmpty() || selectedTags.isNotEmpty()
      // 需要「逐页拉全 + 客户端过滤」的两种情况：
      //  · 中文字幕：按路径判定，服务端根本没有这个筛选参数；
      //  · 类型 / 标签：本该由服务端的 GenreIds / TagIds 筛（网页端就是这么做的），
      //    但万一那台服务器连 Id 也不认，就退化成客户端本地筛。
      // 两者都得把整个结果集拉完才准，所以统一走扫描那条路。
      val needClientFilter = chineseSubsOnly ||
        (hasGenreTagFilter && !supportsGenreIdFilter(current.id))
      // 这里**不再**要求 `searchQuery.isBlank()`。
      // 以前搜索走的是下面那条「一次性取回、不翻页」的分支（limit = PAGE_SIZE），
      // 于是客户端筛选（中文字幕 / 类型标签）只能在一个**被截断的样本**里筛 ——
      // 表现就是用户报的「筛选列表里有、在筛选基础上搜索却搜不到」。
      // 两条路看到的不是同一批数据，筛选翻完了整个库，搜索只看了第一页。
      // 现在搜索也走扫描：`EmbyScanQuery` 带上 SearchTerm，服务端只返回命中那批，
      // 扫描再一页一页把它翻到底，口径与纯筛选**完全一致** —— 筛得到的，搜就一定搜得到。
      // 中文字幕 + 搜索：命中集已经在本地扫完了（扫描翻完整个库 + 按路径筛过）。
      //   搜索只该在这份数据上做本地名字匹配（见下面的 localSearch）——
      //   **不要**再发请求、也不要重扫：那只会拿回一个被截断的样本，
      //   于是又回到「筛选里有、搜索却搜不到」。零请求，敲一个字就地筛。
      if (chineseSubsOnly && searchQuery.isNotBlank()) return
      if (needClientFilter) {
        startScan(current, reset = reset)
        return
      }
      if (reset) {
        isLoading = true
        // 重拉第一页：分页游标一起归零（从缓存恢复的那次不走 load，不受影响）
        consumedCount = 0
      } else {
        loadingMore = true
      }
      error = null
      runCatching {
        if (searchQuery.isBlank()) {
          viewModel.loadItems(
            server = current,
            parentId = libraryId,
            includeItemTypes = effectiveTypes,
            filters = effectiveFilters,
            sortBy = serverSortBy,
            sortOrder = sortOrder,
            // 用 consumedCount（服务端实际给过多少条），不用 items.size ——
            // 后者被客户端过滤/去重削过，会让翻页窗口回退、同一页反复拉，
            // 「全新条目为 0」时更是直接把 items.size 冻住、无限重拉同一页。
            startIndex = if (reset) 0 else consumedCount,
            limit = PAGE_SIZE,
            recursive = recursive,
            excludeItemTypes = effectiveExclude,
            // 类型 / 标签一律用 **Id** 筛（GenreIds / TagIds）—— 这是网页端的做法，
            // 也避开了「按名字筛」在部分服务端踩坏列抛 500 的坑。
            // 名字版的 genres / tags 恒不传（要按名字筛就得走上面的客户端扫描）
            genres = null,
            tags = null,
            genreIds = genreIdsOf(selectedGenres).takeIf { it.isNotEmpty() },
            tagIds = tagIdsOf(selectedTags).takeIf { it.isNotEmpty() },
            years = selectedYears.toList().takeIf { it.isNotEmpty() },
            officialRatings = selectedRatings.toList().takeIf { it.isNotEmpty() },
            minCommunityRating = minRating,
            isFavorite = if (favoriteOnly) true else null,
            mediaTypes = effectiveMediaTypes,
            isFolder = effectiveIsFolder,
            personIds = selectedPersonIds.toList().takeIf { it.isNotEmpty() },
            isPlayed = playedFilter,
            isHD = hdFilter,
            is3D = threeDFilter,
            hasSubtitles = subtitlesFilter,
            studioIds = selectedStudioIds.toList().takeIf { it.isNotEmpty() },
          )
        } else {
          // 发起搜索前先取「这一层浏览列表」：Emby 的 SearchTerm 不索引容器（兼容服务端
          // 更是常常只搜可播放媒体），于是「在文件夹视图里按名字找子目录」永远为空。
          // 但那些子目录就在用户眼前摆着，直接按名字补进来即可 —— 零请求、零浏览态改动。
          // ⚠️ 必须用 [layerItems] 而不是 `items`：后者是 remember(cacheKey) 的，敲第一个字
          //    的那一刻就被重置成空列表，用它做兜底等于什么都没补（这是 v211 第一版的真 bug）。
          // 局限写在明处：只补当前已加载的这一层，还没翻到的分页不保证。
          val layerSnapshot = layerItems
          val result = viewModel.search(
            server = current,
            term = searchQuery,
            itemTypes = EmbySearchFilter.toItemTypes(searchFilters),
            // 排序参数照旧传给服务端（它认就更好），但真正决定顺序的是下面的客户端排序：
            // 服务端对 SearchTerm + SortBy 这个组合不保证生效，切了排序顺序不变。
            sortBy = serverSortBy,
            sortOrder = sortOrder,
            // 搜索不分页、整批返回，所以把上限提到一页的量，客户端排序才有足够样本
            limit = PAGE_SIZE,
            // 「仅本目录」：缩到当前这一层的直接子项。关着就是全服，两个参数都取默认值。
            parentId = if (searchLocalOnly) libraryId else null,
            recursive = !searchLocalOnly,
          )
          EmbyItemsPage(
            // 排序放到后台线程做：几百上千条的比较是纯 CPU 活，不该占主线程。
            // 排完连同渲染一起交给 UI —— 中间没有「先出一版乱序的再跳一遍」的过程。
            // 类型 / 标签同样在客户端筛（搜索接口没有 GenreIds / TagIds）。
            withContext(Dispatchers.Default) {
              val localFolderHits = if (isFolderDive || category == EmbyCategory.FOLDER) {
                val term = searchQuery.trim()
                layerSnapshot.filter { candidate ->
                  isFolderLike(candidate) &&
                    candidate.Name?.contains(term, ignoreCase = true) == true
                }
              } else {
                emptyList()
              }
              // 服务端结果与本地补充可能同一条；网格 key 是「Id ?: Name」，不去重会直接崩。
              val kept = (result + localFolderHits)
                .distinctBy { it.Id ?: it.Name ?: "" }
                .filter { matchesGenreTagFilter(it) }
              applyClientSort(kept, sortBy, sortOrder)
            },
            result.size,
          )
        }
      }.onSuccess { page ->
        // 已被更新的加载接替：本次结果过期，整批丢弃（历史记录也不要记）
        if (gen != loadGeneration) return@onSuccess
        // 诊断（每次整批重拉一行，低频）：穿透模式下把「请求参数 / 服务端给了多少 /
        // 其中多少个是容器」记下来。这三个数字一旦长期背离（比如 1863 vs 几十，
        // 且 containers 占比很高），就说明服务端没按 IsFolder / MediaTypes 过滤 ——
        // 那要换的是策略（客户端全量扫描），不是继续调参数。留着这行省得下次再猜。
        if (folderDiveRecursive && reset) {
          android.util.Log.w(
            "EmbyLibraryDive",
            "parent=$libraryId sort=$serverSortBy/$sortOrder recursive=$recursive" +
              " isFolder=$effectiveIsFolder mediaTypes=$effectiveMediaTypes" +
              " exclude=${effectiveExclude?.joinToString("/")}" +
              " serverItems=${page.items.size} serverTotal=${page.totalCount}" +
              " containers=${page.items.count { isFolderLike(it) }}",
          )
        }
        // 搜索命中才记历史：一个字都没查到的词记下来只会污染列表；
        // 键盘上显式按「搜索」的那次在上面的 keyboardActions 里已经记过了。
        // 记进当前服务器名下（server 为空时本次搜索根本不会发起，这里防御性跳过）
        if (searchQuery.isNotBlank() && page.items.isNotEmpty()) {
          val historyServerId = server?.id
          if (historyServerId != null) {
            searchHistoryRepository.record(historyServerId, searchQuery)
          }
        }
        // 这一趟结果要不要写进缓存（空页不写，见下面 else 分支末尾的说明）
        var skipCache = false
        if (chineseSubsOnly) {
          // 搜索结果本身就是完整的一批（/Items?SearchTerm 一次性给完），直接筛。
          // 筛选 + 排序一起在后台线程做完，回到主线程只进行一次赋值 —— 统一渲染，没有中间态。
          val (sorted, hits) = withContext(Dispatchers.Default) {
            val matched = ChineseSubtitleFilter.filter(page.items)
            applyClientSort(matched.map { it.first }, sortBy, sortOrder) to
              matched.associate { it.first.Id.orEmpty() to it.second }
          }
          items = sorted
          chineseHits = hits
          // 客户端筛过之后服务端总数对不上，数量行显示可见命中数
          totalCount = sorted.size
        } else {
          val beforeSize = items.size
          // ── 整批重拉回空 ⇒ 用「同一批数据」的上一份快照本地重排顶上 ──
          // 用户反馈：「全部」里明明有内容，升降序切一下就显示「没东西」。
          // 那条路径上唯一变的就是 SortBy / SortOrder —— 请求参数几乎一样，只是服务端
          // 对某个排序组合回了个空页（或者只回了容器，被 visibleItems 那层过滤剔干净）。
          // 拿空页去覆盖眼前这份有内容的列表，是这条链路上最不该发生的一步：
          // 数据「有没有」不该由一次重排的成败决定。
          //
          // 兜底条件卡得很死：必须是同一口径（只差排序）且手上确有非空快照。
          // 换了分类 / 筛选 / 搜索词就是另一批数据，该空就空 —— 绝不用旧数据糊上去。
          val sortOnlyReload = layerItemsKey != null &&
            layerItemsKey == sortAgnosticKey && layerItems.isNotEmpty()
          val fallbackItems = if (reset && page.items.isEmpty() && sortOnlyReload) {
            // 排序是纯 CPU 活：几百上千条比较不该压在主线程上
            withContext(Dispatchers.Default) {
              applyClientSort(layerItems, sortBy, sortOrder)
            }
          } else {
            null
          }
          items = when {
            fallbackItems != null -> fallbackItems
            reset -> page.items
            else -> {
              // 分页时按 Id 去重后追加。⚠️ 必须用 HashSet —— 老写法
              // `items.none { it.Id == new.Id }` 是 O(n×页大小)：大库翻深之后
              // 每页要把整份列表比一遍，全在主线程，越翻越卡。
              val seen = items.mapTo(HashSet()) { it.Id ?: it.Name ?: "" }
              items + page.items.filter { seen.add(it.Id ?: it.Name ?: "") }
            }
          }
          // ── 分类标注（不筛）──
          // 服务端已经随这一页把 Path / MediaSources 给回来了，这里只是在后台线程
          // 拿现成字段扫一遍标记，不发请求、不动 items，只往 chineseHits 里记 itemId。
          // reset 时整批替换（换了库 / 排序 / 筛选就是另一批结果），续页时合并。
          // 走了兜底就保留原来那份标记：兜底列表就是原来那批条目，角标不该整片消失。
          if (fallbackItems == null) {
            val pageHits = withContext(Dispatchers.Default) {
              annotateChineseSubtitles(page.items)
            }
            chineseHits = if (reset) pageHits else chineseHits + pageHits
          }
          when {
            // 服务端这趟一条都没给：游标对齐这份兜底数据，续页条件
            // （consumedCount < totalCount）自然失效 —— 否则会拿 StartIndex=0
            // 反复重拉同一个空页。数量行也跟着显示这份兜底数据的条数。
            fallbackItems != null -> {
              consumedCount = fallbackItems.size
              totalCount = fallbackItems.size
            }
            // 游标按**服务端给了多少**推进，与本地去重结果无关
            reset -> {
              consumedCount = page.items.size
              totalCount = page.totalCount
            }
            else -> {
              consumedCount += page.items.size
              totalCount = page.totalCount
            }
          }
          // ── 继承来的「文件夹」在本层没东西可钻 ⇒ 自动落到「全部」──
          // 「文件夹」这一档只查容器（Folder / CollectionFolder / UserView / PhotoAlbum），
          // 所以「返回 0 条」= 这一层一个子目录都没有。此时继续停在「文件夹」页上就是一片空，
          // 用户还得自己切一次「全部」才知道里面装着片子 —— 本页是**顺着父页的档位**进来的，
          // 落空就该退回「全部」，这也是「子文件夹里没有文件夹了怎么办」的答案。
          // ⚠️ 三条门槛，缺一不可：
          //   ① 档位是**继承**来的（`categoryInherited`）—— 用户亲手选过 / 本目录有记忆的，
          //      一律不动，空就是空，别自作主张；
          //   ② 没开筛选、没在搜索（`hasActiveFilter` / `searchQuery`）—— 否则「空」可能是
          //      筛出来的，不是真的没有子目录；
          //   ③ 每页只落一次（`autoFellBackToAll`）。
          // 落回「全部」时**保持** `categoryInherited = true`：本页的「全部」仍是
          // 「这一层装什么铺什么」，不触发穿透递归（这一层既然没有子目录，递归也没有意义）。
          if (
            fallbackItems == null &&
            reset && category == EmbyCategory.FOLDER && categoryInherited &&
            !autoFellBackToAll && !hasActiveFilter && searchQuery.isBlank() &&
            page.items.isEmpty() && page.totalCount <= 0
          ) {
            autoFellBackToAll = true
            // 作废本次收尾：否则紧接着的 `isLoading = false` 会让「没有内容」闪一帧，
            // 再被下一次加载的骨架屏接上 —— 看起来就是「空页闪了一下又好了」。
            isLoading = true
            loadGeneration++
            category = EmbyCategory.ALL
          }
          // 这一页一条新的都没有（或服务端干脆返回空页）：它已经在我们见过的地方
          // 打转了 —— SmartStrm 兼容层忽略 StartIndex、或服务端重复条目被客户端
          // 去重削光时都会这样。把 totalCount 对齐已消耗，续页条件
          // （consumedCount < totalCount）自然失效；不拦的话同一个 StartIndex 会被
          // 无限重拉，表现就是「一直加载中、界面没响应」。
          if (!reset && (page.items.isEmpty() || items.size == beforeSize)) {
            totalCount = consumedCount
          }
          // 空页不进缓存：这一趟的「空」很可能只是一次抽风（换个排序就好、或者重试就好）。
          // 写进缓存会让「切回原来的排序」也拿不到东西 —— 用户反馈的「切回来还是空」
          // 正是这么来的。空页重拉的成本只有一次请求，比留一桶空缓存划算。
          skipCache = reset && page.items.isEmpty() && fallbackItems == null
        }
        if (!skipCache) cacheItems()
        // 整批替换（reset）之后要停在第一条。
        // 这一步放在数据落位**之后**才可靠：触发方的 LaunchedEffect 是在请求发出之前跑的，
        // 那时新数据还没到，归位会被 LazyGrid 的「按 key 把原第一条重新定位」抵掉 ——
        // 表现就是「切完排序 / 随机 / 下拉刷新后，列表停在中间」。
        //  · pendingScrollTop：切分类 / 换排序（含随机）/ 改筛选（含类型标签多选）/ 下拉刷新；
        //  · searchQuery 非空：搜索结果每批都是整批替换，同样要停第一条。
        if (reset && (pendingScrollTop || searchQuery.isNotBlank())) {
          pendingScrollTop = false
          // 新数据整批替换 + 回顶 = 用户的主动语义，之前接回的位置到此结束
          positionRestored = false
          // ⚠️ 必须是 scrollToTop()（= requestScrollToItem，挂到下一次 measure 且丢弃旧
          //    锚点 key），不是 scrollToItem。这里只是把 items 赋值了，重组/布局还没发生：
          //    scrollToItem 会把位置落在**旧列表**上执行完，随后新数据 measure 时
          //    LazyGrid 按 lastKnownFirstItemKey 找到「刷新前那一条」并滚到它的新位置
          //    ⇒ 随机排序下拉刷新后停在中间（用户反馈）。见 ui/utils/ScrollToTop.kt。
          gridState.scrollToTop()
        }
      }.onFailure { e ->
        // 过期的失败同样丢弃：别用旧请求的错误盖掉新请求的结果
        if (gen != loadGeneration) return@onFailure
        // 降级：服务端用 GenreIds / TagIds 筛若返回 5xx（某些服务端的库表结构有残缺），
        // 说明这台服务器连按 Id 筛也走不通 —— 记住它，并**立刻**改用客户端本地筛重试一次。
        // 之所以不等下次：偏好变更不触发重组，这里必须自己重跑，用户才不用手动再点一次。
        val serverError = (e as? EmbyApiException)?.code?.let { it >= 500 } == true
        val usedIdFilter = hasGenreTagFilter &&
          (genreIdsOf(selectedGenres).isNotEmpty() || tagIdsOf(selectedTags).isNotEmpty())
        if (serverError && usedIdFilter) {
          browserPreferences.embyGenreIdFilterSupport(current.id).set("0")
          isLoading = false
          load(reset = true)
          return@onFailure
        }
        error = e.message?.takeIf { it.isNotBlank() } ?: "加载失败"
      }
      // 过期请求不碰 isLoading：收尾交给当前那次加载
      if (gen == loadGeneration) isLoading = false
      // loadingMore 自己收：过期的那次也要放开闸门，否则一次被接替的续页
      // 会让这一页此后再也不续页（照片网格同款教训）
      loadingMore = false
    }

    /**
     * 拉「演员」分类的数据。
     *
     * 与 [load] 完全分开：一次请求拿全（/Persons），不分页、不进媒体缓存、
     * 不做中文字幕扫描。失败只影响这一屏，给个重试按钮即可。
     */
    suspend fun loadActors() {
      val current = viewModel.currentServerOrAwait() ?: return
      actorLoading = true
      actorError = null
      actorCountLoaded = 0
      val loaded = runCatching {
        viewModel.getActors(current, libraryId)
      }
      loaded.onSuccess { list ->
        // 按网格 key 的同一口径去重：服务端重复返回同一演员时，
        // 重复 key 会把 LazyVerticalGrid 撞崩（与媒体库搜索同款问题）
        actorItems = list.distinctBy { it.Id ?: it.Name ?: "" }
        actorTotal = actorItems.size
        actorCountLoaded = actorItems.indexOfFirst { it.ChildCount == null }
          .let { if (it < 0) actorItems.size else it }
      }.onFailure {
        actorError = it.message ?: "加载演员失败"
      }
      actorLoading = false
    }

    /**
     * 只补一批演员的作品数：优先保证首屏角标尽快出现，随后再逐批补齐。
     *
     * 之前会在头像列表落位后立刻把全库逐页扫完；大库在演员页常驻时，这段统计既耗流量
     * 又持续占用 CPU。现在按演员顺序每批最多 60 人，进入页面先补首批，滚动到后面再补
     * 下一批；底层缓存仍按库复用，回到演员页不会重复扫已经统计过的数据。
     */
    suspend fun loadNextActorCounts(batchSize: Int = 60) {
      if (actorCountLoaded >= actorItems.size) return
      val current = viewModel.currentServerOrAwait() ?: return
      val end = minOf(actorCountLoaded + batchSize, actorItems.size)
      val batch = actorItems.subList(actorCountLoaded, end)
      val ids = batch.mapNotNull { if (it.ChildCount == null) it.Id else null }
      if (ids.isNotEmpty()) {
        val counts = viewModel.getPersonWorkCountsCached(current, libraryId, ids)
        if (counts.isNotEmpty()) {
          val countIds = ids.toHashSet()
          actorItems = actorItems.map { person ->
            if (person.Id !in countIds) person
            else person.copy(ChildCount = counts[person.Id] ?: 0)
          }
        }
      }
      actorCountLoaded = end
    }

    // 首次进入 / 筛选条件变化：只有没有可用缓存时才请求。
    // 有缓存说明是刚从详情页或播放器返回，直接复用列表，不刷新。
    // 首次运行不归位 = 「从详情页返回要停在离开时的位置」；之后凡 cacheKey 变化
    // （切分类 / 改筛选 / 改排序）呈现的都是新的一批内容，网格必须归位到第一条
    // —— 否则就是「从中间开始显示」（用户反馈）。「退出搜索」是唯一例外：
    // 那批内容没变，要连位置一起接回来（见下面 restoringBrowse 分支）。
    var firstBrowseKeyRun by remember { mutableStateOf(true) }
    // 「退出搜索」要回到的是**同一批**浏览数据（items 从缓存原样起值、也不重拉），
    // 所以滚动位置也得接回去；其余 cacheKey 变化（切分类 / 改筛选 / 改排序）呈现的是
    // 新的一批内容，仍要归位到第一条。两者靠这个一次性标记区分。
    var pendingBrowseRestore by remember { mutableStateOf(false) }
    LaunchedEffect(cacheKey) {
      // 搜索走下面带防抖的那个 effect，这里跳过，避免每敲一个字就立刻发一次请求
      if (searchQuery.isNotBlank()) return@LaunchedEffect
      val restoringBrowse = pendingBrowseRestore
      pendingBrowseRestore = false
      when {
        // 退出搜索：内容与滚动位置都原样接回，不归位
        restoringBrowse -> {
          // 顺手把「首次运行」标记消费掉：用户可能一进库就直接搜索、上面这一次
          // 浏览态的运行从没发生过，不消费的话它会把之后第一次切分类的归位也吃掉。
          firstBrowseKeyRun = false
          val restore = EmbyLibraryCache.get(cacheKey)
          gridState.scrollToItem(restore?.scrollIndex ?: 0, restore?.scrollOffset ?: 0)
        }
        firstBrowseKeyRun -> firstBrowseKeyRun = false
        // 切分类 / 换排序（含「随机」）/ 改筛选（含类型标签的多选）：呈现的是新的一批内容，
        // 必须归位到第一条。
        // ⚠️ 这里只**置标记**，真正的归位放到 load() 数据落位之后做：
        //   此刻新数据还没到，LazyGrid 会先按旧内容记下第一屏的 key，等新数据落位后
        //   再把那条重新定位到它在新顺序里的位置 —— 当场归位会被它抵掉，
        //   表现就是「切了排序/随机，画面停在列表中间」（随机排序整副牌重洗时最明显）。
        //   立刻滚一次只为点击后即时反馈，落位后那次才是真正生效的那次。
        else -> {
          pendingScrollTop = true
          // 用户主动换了口径（切分类 / 换排序 / 改筛选）：这一趟要回顶，
          // 把「返回接位置」的待办作废，别在下一次数据落位后又把旧位置拽回来。
          pendingScrollRestore = null
          positionRestored = false
          // 点击后即时反馈（真正的归位在 load() 数据落位那次）。
          // 同样用 scrollToTop()（= requestScrollToItem）：此刻新数据还没到，
          // scrollToItem 会白滚一次旧列表，反而给 LazyGrid 记下一个旧锚点 key。
          gridState.scrollToTop()
        }
      }
      // 「演员」分类：走独立的演员加载，跳过媒体那套分页 / 缓存 / 扫描
      if (isActorListMode) {
        if (actorItems.isEmpty() && !actorLoading) loadActors()
        return@LaunchedEffect
      }
      val entry = EmbyLibraryCache.get(cacheKey)
      // 扫描没跑完的缓存（items 只含前半截命中）不能当完整结果复用，重扫。
      // 走扫描的条件与 load() 里**严格一致**：中文字幕，或「类型/标签筛选 + 这台服务器不支持 Id 筛」。
      val hasGenreTagFilter = selectedGenres.isNotEmpty() || selectedTags.isNotEmpty()
      val serverSnapshot = server
      val needsScan = chineseSubsOnly ||
        (hasGenreTagFilter && serverSnapshot != null && !supportsGenreIdFilter(serverSnapshot.id))
      val stale = needsScan && entry != null && !entry.complete
      if (entry == null || entry.items.isEmpty() || stale) load(reset = true)
    }

    // 筛选可选项（类型 / 标签 / 年份 / 分级）按库拉一次，
    // 只在「库」或「服务器」变化时重新取
    LaunchedEffect(libraryId, server) {
      val current = server ?: viewModel.currentServerOrAwait() ?: return@LaunchedEffect
      filterOptions = viewModel.loadFilterOptions(current, libraryId)
    }

    // 离开页面时记下滚动位置，返回时才能回到原来的位置
    DisposableEffect(cacheKey) {
      onDispose {
        EmbyLibraryCache.putScroll(
          cacheKey,
          gridState.firstVisibleItemIndex,
          gridState.firstVisibleItemScrollOffset,
        )
        // 另存一份与条目缓存解耦的位置（见 pendingScrollRestore 处的说明）：
        // 分桶被 LRU 挤掉、或返回后需要重拉时，位置仍然接得回去。
        ListScrollMemory.put(
          scrollMemoryKey,
          gridState.firstVisibleItemIndex,
          gridState.firstVisibleItemScrollOffset,
        )
      }
    }

    // 触底预取距离：「预测性懒加载」开关（开 ≈ 一屏 / 关 ≈ 贴近末尾），全 App 分页列表统一
    val prefetchDistance = rememberPredictivePreloadDistance(browserPreferences)
    LaunchedEffect(gridState, items.size, prefetchDistance) {
      snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
        .collect { lastVisible ->
          // 客户端筛选走全量扫描，没有「下一页」可翻；扫描中也不要再触发普通分页。
          // 判定与 load() 严格一致：中文字幕，或「类型/标签 + 服务器不支持 Id 筛」。
          // 演员列表同理：/Persons 一次性给全，不可能有下一页
          val hasGenreTagFilter = selectedGenres.isNotEmpty() || selectedTags.isNotEmpty()
          val serverSnapshot = server
          val scanningFilter = chineseSubsOnly ||
            (hasGenreTagFilter && serverSnapshot != null && !supportsGenreIdFilter(serverSnapshot.id))
          val canLoadMore = !isLoading && !isScanning && !scanningFilter && !isActorListMode &&
            !loadingMore && consumedCount < totalCount && lastVisible != null
          if (canLoadMore && lastVisible >= items.size - prefetchDistance) {
            load(reset = false)
          }
        }
    }

    // 演员作品数角标按可见位置渐进补齐：首屏出来后先统计第一批，继续向后滚
    // 再补下一批，避免一进「演员」就把大库从头扫到尾。actorCountLoading 是闸门，
    // 同一次滚动产生的多次 layout 回调不会重复启动同一批请求。
    LaunchedEffect(isActorListMode, searchActive, gridState, actorItems.size, actorCountLoaded) {
      if (!isActorListMode || searchActive || actorItems.isEmpty()) return@LaunchedEffect
      snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
        .collect { lastVisible ->
          val shouldLoad = !actorCountLoading && actorCountLoaded < actorItems.size &&
            (lastVisible == null || lastVisible >= actorCountLoaded - 12)
          if (shouldLoad) {
            actorCountLoading = true
            try {
              loadNextActorCounts()
            } finally {
              actorCountLoading = false
            }
          }
        }
    }

    // 换筛选条件 / 退出页面：把正在跑的全量扫描停掉（一个库可能上百个请求）
    DisposableEffect(cacheKey) {
      onDispose { scanJob.value?.cancel() }
    }

    // 详情页删除后同步：EmbyLibraryCache.lastRemovedItemId 是快照状态，
    // 列表组合还活着时也能立即触发重组，把已删除的条目从渲染里剔除
    val lastRemovedItemId = EmbyLibraryCache.lastRemovedItemId
    // 「中文字幕 + 有搜索词」= 本地二次筛选模式：
    // 命中集已经扫完在本地，搜索只是它的子集筛选，全程零请求
    // （配套的三处：cacheKey 不含搜索词、load() 早退、下面这条名字过滤）
    val localSearch = chineseSubsOnly && searchQuery.isNotBlank()
    // 这一页里有没有「能播的东西」（非容器）。
    //
    // 用途只有一个，但很关键：穿透模式要把容器整体剔掉（子目录已经就地展平，再摆目录卡片
    // 就是重复入口）。可这个剔法有个致命前提 —— **服务端真的把子目录里的内容展开了**。
    // 兼容层不认 `Recursive` / `ExcludeItemTypes` 时，它只会把这一层的子目录原样给回来；
    // 于是「一条都不剩」，用户看到的就是「全部 里没东西」。而数据其实好端端地摆在
    // 这一层：那些目录点进去就有。所以整页全是容器时不能再剔（见下面的过滤链）。
    val pageHasPlayable = remember(items) {
      items.any { item ->
        val t = item.Type
        val container = isFolderLike(item) ||
          t.equals("PhotoAlbum", ignoreCase = true) ||
          t.equals("Series", ignoreCase = true) ||
          t.equals("Season", ignoreCase = true)
        !container
      }
    }
    // 服务端没认「只要内容」时的让步开关：穿透模式 + 整页全是容器。
    //
    // 这一页既然一条可播的都没有，就说明 `IsFolder=false` / `ExcludeItemTypes` /
    // `MediaTypes` 至少有一个被服务端忽略了 —— 它只把这一层的子目录原样给回来。
    // 这种时候所有「剔容器」的刀（`effectiveExclude` 那条、`contentAsIs` 那条、
    // 未知库那条）都必须收手，否则一条不剩，屏幕上就是「这一层没有可播放的内容」。
    // 把目录卡片显示出来，至少点得进去 —— 比空白有用得多。
    // ⚠️ v368 只收手了 contentAsIs 那一刀，`effectiveExclude` 那条仍在前面剔，
    //    所以整页全容器时照样是空。这三处必须一起让路，这就是上一版没生效的原因。
    val releaseContainers = folderDiveRecursive && !pageHasPlayable
    // 整份过滤链必须 remember：这是 5 遍 O(n)（含 distinctBy 建 HashSet），
    // 不记忆的话**每次重组**（滚动、扫描进度文字、红心快照……都会触发）都对整个
    // items 重跑一遍 —— 大库翻深之后主线程全耗在这上面，界面发涩、像卡死。
    // 只列真正参与判断的依赖；items 引用每页都会变（该变时才重算）。
    val visibleItems = remember(
      items,
      lastRemovedItemId,
      localSearch,
      searchQuery,
      effectiveExclude,
      effectiveTypes,
      effectiveMediaTypes,
      contentAsIs,
      // 穿透模式下容器要整体滤掉（见下），换模式必须重算
      folderDiveRecursive,
      // 上面那条「整页全是容器就别剔」的判据
      pageHasPlayable,
      // 「仅本目录」参与的是下面那条本地搜索的范围判断，必须一起当依赖
      searchLocalOnly,
      libraryId,
    ) {
      (if (lastRemovedItemId != null) items.filterNot { it.Id == lastRemovedItemId } else items)
        // 顺手剔掉服务端混进来的幽灵条目（详见 isGhostItem）：它与官方客户端的条目数对不上，
        // 点进去还会崩。列表数量行用的是 totalCount（服务端给的），不在这里减，
        // 所以「共 41 个」这类数字仍以服务端为准。
        .filterNot { isGhostItem(it) }
        // 服务端可能在结果里把**同一个条目返回两次**（SmartStrm 搜索「雲」时
        // 同一 Id 出现两条），而下面网格的 key 正是「Id ?: Name」—— 重复条目会直接
        // 把 LazyVerticalGrid 撞崩（IllegalArgumentException: Key was already used）。
        // 按同一口径去重：既修崩溃，「命中 N 项」的计数也变准了。
        .distinctBy { it.Id ?: it.Name ?: "" }
        // ── 中文字幕模式下，搜索就是这一层：在扫完的命中集上按名字包含匹配 ──
        // 这份数据已经是「整个库翻完 + 按路径判过中文字幕」的完整结果，
        // 搜索只是取它的子集 —— 不联网、不重扫，所以「筛得到的就一定搜得到」。
        // 非中文字幕模式（localSearch = false）这一层恒真，行为与从前完全一致。
        // 这条本地路径上的「仅本目录」只能按 `ParentId == 当前目录` 判：扫描是带着
        // 当前目录跑过的，两个口径等价（都不下钻），不必为此重扫一次库。
        .filter { item ->
          !localSearch ||
            (
              item.Name?.contains(searchQuery.trim(), ignoreCase = true) == true &&
                (!searchLocalOnly || item.ParentId == libraryId)
              )
        }
        // 本地再按同一口径剔一遍。
        // 为什么不能只靠服务端：MediaTypes / ExcludeItemTypes / IsFolder 这些参数
        // 在官方 Emby 上生效，但兼容层（SmartStrm 之类）未必全部支持 ——
        // 少了任何一个，库里混进来的音频、图片、电子书、Season 之类就会漏到列表里。
        // 本地兜底之后，无论服务端认不认这些参数，结果都是一致的。
        .filter { item ->
          val type = item.Type
          // 搜索命中的演员是**合法结果**，不能跟着媒体一起被剔掉。
          // 下面两条兜底都是按「媒体形态」判的（有没有 MediaType、在不在 PLAYABLE_TYPES 里），
          // 而 Person 两样都不占：它没有 MediaType，也不是可播放类型。于是无论库的类型白名单
          // 认不认得出来，演员都会被判为「非媒体」剔走 —— 这正是「同一句话在首页搜得到演员、
          // 在媒体库里一个人都搜不到」的原因（首页没有这层过滤）。
          // 只在搜索时放行：浏览路径服务端本来就不会返回 Person（`/Users/{id}/Items`
          // 那条端点拿不到人物），放行它没有副作用。
            val isPersonHit = searchQuery.isNotBlank() && type.equals("Person", ignoreCase = true)
          // 搜索命中的**文件夹**同样是合法结果：用户在文件夹视图里按名字找子目录，
          // 要的就是这条。effectiveTypes 是按「浏览档位」算的（例如「全部」只留可播放类型），
          // 可搜索结果来自全库 —— 不放行的话服务端明明返回了那个文件夹，网格里却一条不剩。
          // ⚠️ 只在搜索态放行，浏览路径一行都不改（与 isPersonHit 完全同一口径）。
          val isFolderHit = searchQuery.isNotBlank() && isFolderLike(item)
          // effectiveExclude 里通常就写着 FOLDER_TYPES（「全部」视图要挡掉容器），
          // 搜索态也要为文件夹让开这一刀，否则上面的白名单放行等于白放。
          if (type != null) {
            if (!isFolderHit && !releaseContainers &&
              effectiveExclude?.any { it.equals(type, ignoreCase = true) } == true
            ) {
              return@filter false
            }
            if (!isPersonHit && !isFolderHit &&
              effectiveTypes?.none { it.equals(type, ignoreCase = true) } == true
            ) {
              return@filter false
            }
          }
          // MediaType 明确不是目标形态的一律剔掉；为空的大多是容器，交给上面的类型白名单
          val mediaType = item.MediaType
          val want = effectiveMediaTypes
          if (mediaType != null && want != null && want.none { it.equals(mediaType, ignoreCase = true) }) {
            return@filter false
          }
          // 「内容原样」档：服务端既没传 MediaTypes（视频 / 照片两种形态都要）
          // 也没传 IsFolder（容器要留作可下钻的卡片），于是音频 / 电子书 / Genre 这类
          // 杂项会跟着漏回来（effectiveExclude 已按类型名排掉大部分，但兼容层未必认这些参数），
          // 这里按「容器 / 照片 / 可播放」三条留最后一道。
          if (contentAsIs) {
            // ⚠️ [EmbyItem] 没有 IsFolder 字段（服务端 BaseItemDto 有，本地模型没映射），
            //    容器判定只能靠类型名。isFolderLike 已含 Folder/CollectionFolder/UserView/BoxSet。
            //    文件夹下钻时把 Series / Season 也算容器 —— 它们在「文件夹里」就是子目录，
            //    排掉会让下钻进来的一层凭空少几张可点的卡片。
            val isContainer = isFolderLike(item) ||
              type.equals("PhotoAlbum", ignoreCase = true) ||
              (isFolderDive && (type.equals("Series", ignoreCase = true) ||
                type.equals("Season", ignoreCase = true)))
            // 穿透模式（「全部」+ 文件夹下钻）：子目录已经就地展平成内容了，
            // 容器本身不再作为卡片出现 —— 否则「4 个文件夹 + 它们下面全部视频」混排，
            // 用户看到的仍是一堆重复入口。要浏览目录结构请切「文件夹」分类。
            // 服务端也传了 ExcludeItemTypes 做同一件事，这里是兼容层不认参数时的兜底。
            // ⚠️ 但**整页全是容器**时这一刀必须收手（[releaseContainers]）：那说明
            //    服务端根本没展开子树，只是把这一层的子目录原样给回来了。再剔就一条不剩，
            //    于是「全部 里有内容、切个排序就变空」。留着这些目录卡片，至少点得进去。
            if (folderDiveRecursive && isContainer && !isFolderHit && !releaseContainers) {
              return@filter false
            }
            val isPhoto = type.equals("Photo", ignoreCase = true) ||
              mediaType?.equals("Photo", ignoreCase = true) == true
            val isVideoLike = mediaType?.equals("Video", ignoreCase = true) == true ||
              PLAYABLE_TYPES.any { it.equals(type, ignoreCase = true) }
            if (!isContainer && !isPhoto && !isVideoLike) return@filter false
          }
          // 未知库（CollectionType 为空）拿不到类型白名单，此时只能靠 MediaType ——
          // 但 Genre / Tag / Studio 这类「非媒体实体」MediaType 也是空，上面漏得干干净净。
          // 这类库会返回一堆名为 `"frames":2670` 的 Genre 条目（NFO 里塞了 JSON），
          // 所以这里再按「是否可播放」兜一次。
          if (type != null && want != null && effectiveTypes == null) {
            val playable = PLAYABLE_TYPES.any { it.equals(type, ignoreCase = true) }
            val isVideo = mediaType?.equals("Video", ignoreCase = true) == true
            if (!playable && !isVideo && !isPersonHit && !isFolderHit && !releaseContainers) {
              return@filter false
            }
          }
          true
        }
    }

    // 搜索结果的类型筛选统一由服务端的类型筛选条（`EmbySearchFilterRow`）负责 ——
    // 这里原本还叠了一层「本地按 Type 切一刀」的结果分栏，但两行 chip 的标签一模一样
    // （全部 / 电影 / 剧集 / 单集 / 合集 / 演员），用户根本分不清哪个才算数，属于重复入口。
    // 已删掉本地那一层：类型筛选只保留一处，改它就重新查库，语义唯一。
    //
    // ── 「文件夹最新添加时间」排序（v343）──
    // 只在「文件夹」这一档生效，而且只在**非搜索**的浏览态：
    //  · 搜索结果是「命中集」，按命中时间重排会让用户找不到刚搜到的东西；
    //  · 其他档（全部 / 收藏 / 合集…）摆的不是目录，没有「文件夹内最新时间」可言。
    val folderLatestActive = sortBy == FOLDER_LATEST_ADDED_SORT &&
      category == EmbyCategory.FOLDER &&
      searchQuery.isBlank()
    // 预解析的资格条件（v352）：比 [folderLatestActive] 宽一档 —— 不看当前是否已
    // 选中这一档。理由是「用户接下来大概率会切到这一档」（它被记忆着，且很多用户
    // 就是专门来看这个顺序的），提前算完写缓存，切过去时就是现成的结果。
    // 搜索结果不预热：命中集与目录树无关，算出来的东西用不上。
    val isPrewarmEligible = category == EmbyCategory.FOLDER && searchQuery.isBlank()
    // 算出来的顺序（null = 还没算完 / 算失败，此时按原顺序显示）。
    //
    // ⚠️⚠️ 这几个状态**刻意不用 `remember(cacheKey)`**（v348 修复，用户反馈「首次进入
    //    这一档要先手动下拉刷新一次才重组」）：
    //    `cacheKey` 里还含 `sortOrder` / 筛选签名 / `categoryInherited` / 搜索词这些
    //    **不改变 `folderLatestActive`** 的项。用 `remember(cacheKey)` 时，这些项一动
    //    状态就被重置成 null（order=null ⇒ 退回原顺序），而下面那条 effect 的 key 没变
    //    （`folderLatestActive` 仍 true）不会重算 ⇒ 排序静默关掉，User 只能靠下拉刷新
    //    的 `folderLatestGeneration++` 把它重新激活。改为不带 key 的 remember，让状态
    //    只由那条 effect 的 key 管；这些「无关」项变化时顺序保留，是正确的
    //    （「最新添加」的结论本来就跟方向 / 筛选无关）。
    var folderLatestOrder by remember {
      mutableStateOf<FolderLatestOrder?>(null)
    }
    // 首帧就用缓存里的顺序（v354）：从子目录返回时，本层的 Composable 会被销毁重建
    // （`navigateToLibraryLevel` 截断栈 ⇒ 上一层重新进入），`remember` 状态全部丢失。
    // 若初始值恒为 null，重建后会「先按原顺序画一帧 → effect 命中缓存 → 换成排好的顺序」，
    // 用户明明没改任何东西，却看见列表重组了一次。
    // 这里在第一次组合时同步查一次内存缓存（`peek` 是非挂起的），有就直接作为初始值；
    // 没有（首次进入 / 冷启动未回填）退化为 null，走原有的异步路径。
    var folderLatestSeedUsed by remember { mutableStateOf(false) }
    if (!folderLatestSeedUsed) {
      folderLatestSeedUsed = true
      val current = server
      if (current != null) {
        folderLatestOrder = FolderLatestCache.peek(
          FolderLatestCache.key(current.id, current.userId, libraryId),
        )
      }
    }
    // 手动重新计算的代际：下拉刷新时 +1，让下面的 LaunchedEffect 重跑一遍。
    // 不能只靠「清缓存」—— LaunchedEffect 的 key 不变它就不会重跑。
    var folderLatestGeneration by remember { mutableIntStateOf(0) }
    // 这一趟计算要不要**跳过缓存**（下拉刷新的那一趟要）。
    // 用一个可变标记而不是靠「缓存已清」来推断：清缓存是 suspend 的，
    // 而下拉刷新的回调不是协程 —— 只能在 LaunchedEffect 里清。
    var folderLatestForce by remember { mutableStateOf(false) }
    // folderLatest 顺序落位后回顶的信号计数。见下面 folderLatestAppliedGeneration 的说明。
    var folderLatestAppliedGeneration by remember { mutableIntStateOf(0) }

    // ── 「内容更新时间」重排模糊遮罩（v350）──
    // 这一档的顺序是异步算出来的：首屏按原顺序组合，`onPartial` 又多次改 displayItems，
    // LazyGrid 按条目 key 重锚 ⇒ 用户能看到「原顺序 → 跳到底部 → 重组 → 回顶」的跳动。
    // 重排期间盖一张静态模糊快照 + 提示，落位后淡出，把中间态藏起来。模糊算法复用
    // 媒体实验室小窗预览那套（ui/utils/BackdropBlur.kt），不依赖 RenderEffect，全版本可用。
    var reorderRunning by remember { mutableStateOf(false) }
    var showReorderScrim by remember { mutableStateOf(false) }
    var scrimBackdrop by remember { mutableStateOf<ImageBitmap?>(null) }
    // 遮罩底图的取色依据（v353）：磨砂材质由主题色程序化生成，跟随深浅色主题。
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f

    // folderLatest 顺序落位后请求回顶一次。
    // ⚠️ 每次落位都计数（不再只在下拉刷新时）—— 这一档的顺序是异步算出来的：
    //    首次进入 / 切档时首屏先按原顺序组合，LazyGrid 记下锚点 key，随后重排会按
    //    key 把该锚点重新定位到它在新顺序里的位置 ⇒ 表现就是「进入库后停在列表底部」
    //    （用户反馈「正常看东西也不是从最后面看起」）；下拉刷新后不回顶也是同一根因。
    //    所以只要这一档的顺序落位了（含缓存命中 / 拉不到目录 / 算失败提前返回），
    //    就计数一次，交给下面那条 effect 在重组完成后统一回顶。
    //    `onPartial` 增量 publish 不调这里（只认最终结论那一次），避免逐层回顶。
    fun consumeFolderLatestScrollRequest() {
      folderLatestAppliedGeneration++
      // 这一轮顺序已落位（缓存命中 / 拉不到 / 算失败 / 最终成功都算）⇒ 结束遮罩。
      // 遮罩的最短展示时长与淡出交给下面那条 LaunchedEffect(reorderRunning) 处理。
      reorderRunning = false
    }

    // 按「文件夹内最新入库时间」重排。
    //
    // ⚠️ 重排放在渲染前这一步（而不是去改 `items`），有两个硬理由：
    //  ① `items` 是分页累积的，扫描途中会变；顺序重排只该作用在「这一屏要显示什么」上。
    //  ② 重排**不增删元素**（applyFolderLatestOrder 的硬约束），所以数量行、
    //     空态判断、滚动定位全都仍然成立，不需要跟着改。
    val folderLatestSorted = remember(visibleItems, folderLatestOrder, sortOrder) {
      val order = folderLatestOrder
      if (order == null) {
        visibleItems
      } else {
        // 升序 = 最老的文件夹在前（空目录仍在最后，它们不是「最早」而是「没有信息」）。
        // 「空目录顺序不受方向影响」是有意的，见 orderIds 的注释。
        applyFolderLatestOrder(visibleItems, order, ascending = sortOrder == "Ascending") { it.Id }
      }
    }
    val displayItems = if (folderLatestActive) folderLatestSorted else visibleItems

    // ── 算「文件夹最新添加时间」的顺序 ──
    //
    // 触发条件（全部满足才发请求）：
    //  ① 当前排序选中了这一档；
    //  ② 分类是「文件夹」且不在搜索态（见 [folderLatestActive]）；
    //  ③ 已拿到当前服务器。
    //
    // ⚠️ **不拿 `visibleItems` 当目录来源**。它在「文件夹」档是分页结果（每页 100），
    //    目录超过一页时要用户滚到底才会补下一页 —— 若拿它算顺序，前 100 个之外
    //    的目录根本不在结果里，用户滚下去看到的是一段没排过的尾巴，
    //    而且随着继续翻页整块顺序还会跳。这里改成**独立地一次性拉全这一层目录**
    //    （只取 Id / Name / Path / DateCreated，一页 500 条，通常一发就完），
    //    与网格的分页解耦。
    //
    // 计算本身走 `computeFolderLatestOrder`：递归一页两百条、按需提前终止，
    // 结论进 [FolderLatestCache]（半小时 TTL、按 服务器+用户+目录 分桶）。
    // 页面退出时协程随组合一起取消，不会留着半截请求在后台跑。
    //
    // ⚠️ 失败一律**静默退回原顺序**：排序是便利功能，不该因为它拿不到数据
    //    就让用户看见一个错误页或空列表。
    // ── 预解析（v352）：在用户切到这一档之前就把顺序算好 ──
    //
    // 用户反馈「切到内容更新时间要干等重组」。既然这一档的选择会被记忆、很多
    // 用户会反复进同一批库，就可以把计算提前：冷启动已由 [FolderLatestCache.attachDir]
    // 读盘解决；这里补的是「热路径」——进库后立刻在后台把这一层算好写缓存。
    //
    // ⚠️ 三个边界：
    //  ① 只在「文件夹」分类下预热（其他档这个排序没有语义）；
    //  ② 不区分当前是否已选中这一档 —— 用户常在两三档之间来回切，提前算好才有意义；
    //  ③ 缓存已有新鲜结论时 isNeeded 直接返回，不产生任何请求。
    // 与下面那条「真计算」effect 的 key 刻意不同：它不受 folderLatestGeneration（下拉刷新）影响，
    // 也不因切档而取消 —— 预热就该在后台安静跑完。
    LaunchedEffect(libraryId, category, collectionType, server?.id, isPrewarmEligible) {
      if (!isPrewarmEligible) return@LaunchedEffect
      val current = server ?: return@LaunchedEffect
      val warmKey = FolderLatestCache.key(current.id, current.userId, libraryId)
      // 廉价前置判断，避免每次都白拉起一个协程去请求
      if (!FolderLatestPrewarm.isNeeded(warmKey)) return@LaunchedEffect
      FolderLatestPrewarm.warm(
        parentId = libraryId,
        key = warmKey,
        includeTypes = FOLDER_LATEST_MEDIA_TYPES,
        children = {
          viewModel.loadItemsResult(
            server = current,
            parentId = libraryId,
            includeItemTypes = EmbyCategory.FOLDER.itemTypes,
            startIndex = 0,
            limit = FOLDER_LAYER_PAGE_SIZE,
            recursive = false,
            fields = FOLDER_LAYER_FIELDS,
          ).Items.orEmpty()
        },
      ) { parentId, startIndex, limit, types ->
        viewModel.loadItemsResult(
          server = current,
          parentId = parentId,
          includeItemTypes = types.takeIf { it.isNotEmpty() },
          sortBy = "DateCreated",
          sortOrder = "Descending",
          startIndex = startIndex,
          limit = limit,
          recursive = true,
          fields = FOLDER_LATEST_FIELDS,
        )
      }
    }

    LaunchedEffect(folderLatestActive, libraryId, collectionType, server?.id, folderLatestGeneration) {
      if (!folderLatestActive) {
        // 换走这一档时把结论清掉：下次切回来要重新确认，而不是拿旧顺序糊上去
        if (folderLatestOrder != null) folderLatestOrder = null
        // 若上一轮重排被切档打断，遮罩也必须收掉，不能留在屏幕上。
        reorderRunning = false
        return@LaunchedEffect
      }
      val current = server ?: return@LaunchedEffect
      // 遮罩从「进入真计算」这一刻起算：延迟阈值内若已完成（缓存命中 / 空目录）
      // 就根本不显示，避免快路径闪一下。真正的多轮重排才会盖住中间态。
      reorderRunning = true

      val cacheKeyHere = FolderLatestCache.key(current.id, current.userId, libraryId)
      // 先读缓存：命中就地生效，不让网格先闪一遍原顺序。
      // 缓存命中时**连目录列表都不用拉** —— 结论里已经带着全部 Id 顺序,
      // 网格只要按它重排即可（新出现 / 已消失的目录由 applyFolderLatestOrder 兜住）。
      //
      // ⚠️ [folderLatestForce] 为真时（下拉刷新那一趟）**跳过缓存并作废这一条**：
      //    否则刷完还是同一份结论，用户会以为「刷新没生效」。
      //    只作废这一条，不动别的目录 / 别的库的结论（那些一点没变）。
      if (folderLatestForce) {
        FolderLatestCache.invalidate(cacheKeyHere)
        folderLatestForce = false
      } else {
        val cached = FolderLatestCache.get(cacheKeyHere)
        if (cached != null) {
          // v354：若初始值已经从缓存种下、且结论完全一致，顺序根本没有变化 ——
          // 此时不该再发回顶信号。否则从子目录返回（Composable 重建）会平白
          // 滚一次列表，配合重组看起来就像「又整理了一遍」。
          val unchanged = folderLatestOrder == cached
          folderLatestOrder = cached
          if (unchanged) {
            // 顺序没变：只结束遮罩，不回顶。
            reorderRunning = false
          } else {
            consumeFolderLatestScrollRequest()
          }
          return@LaunchedEffect
        }
      }

      // 这一层的直接子目录全集。类型取与浏览一致的「文件夹」白名单。
      // 不递归：要的是**这一层**摆出来的那些目录。
      val folders = runCatching {
        viewModel.loadItemsResult(
          server = current,
          parentId = libraryId,
          includeItemTypes = EmbyCategory.FOLDER.itemTypes,
          startIndex = 0,
          limit = FOLDER_LAYER_PAGE_SIZE,
          recursive = false,
          fields = FOLDER_LAYER_FIELDS,
        )
      }.getOrNull()?.Items.orEmpty().filter { isFolderLike(it) }
      if (folders.isEmpty()) {
        consumeFolderLatestScrollRequest()
        return@LaunchedEffect
      }

      // 递归查询要纳入的条目类型：**不看库类型，把「能算出时间的媒体」全拉回来**。
      //
      // ⚠️ 这里曾经用 `allItemTypesFor(collectionType)`（movies→Movie、tvshows→Series），
      //    实测是错的：
      //      · 剧集库里一整个剧 = 一个 Series，它的 `DateCreated` 是**这部剧入库的时刻**；
      //        之后往某一季里加新集，Series 的 DateCreated 纹丝不动 ⇒ 整个目录的时间永远
      //        是建库那天的，越加新片越靠后，正是用户反馈的「没有按最新添加排」。
      //        真正随新集变动的是 **Episode** —— 旧实现从没拉过它。
      //      · movies→Movie 只认顶层条目，漏掉同一目录里的 Episode / Video（花絮、
      //        自制视频），那些目录算不出时间，会被当成「空目录」垫到最后。
      //      · boxsets / books 同理，容器自己的时间不代表里面有新东西。
      //    类型白名单由 [FOLDER_LATEST_MEDIA_TYPES] 统一定义（见其 KDoc）。
      //
      // ── 增量应用（v344）──
      // 目录一多，一次算完要好几秒，期间网格停在原顺序、看起来像「没生效」。
      // 所以每算完一层就地应用一次结果（部分结果也用：已算出时间的目录排在正确的
      // 位置，其余的仍按原顺序垫后），用户能立刻看到顺序开始变化，而不是干等。
      // 全部算完才写缓存，避免把半截结论固化三十分钟。
      val merged = HashMap<String, String>()
      var lastApplied = 0L
      fun publish(final: Boolean) {
        // 同步时不刷得太勤：每层都重组一次网格会让滚动发涩。
        // 400ms 节流 + 最终一次必刷（final 时跳过节流）。
        val now = android.os.SystemClock.elapsedRealtime()
        if (!final && now - lastApplied < FOLDER_LATEST_PUBLISH_INTERVAL_MS) return
        lastApplied = now
        folderLatestOrder = FolderLatestOrder(
          orderedIds = orderIds(
            idsInOriginalOrder = folders.mapNotNull { it.Id },
            newestByFolderId = merged,
          ),
          newestByFolderId = merged.toMap(),
          complete = final,
        )
      }

      val order = computeFolderLatestOrder(
        parentId = libraryId,
        children = folders,
        includeTypes = FOLDER_LATEST_MEDIA_TYPES,
        onPartial = { newest ->
          merged.putAll(newest)
          publish(final = false)
        },
      ) { parentId, startIndex, limit, types ->
        // 进度按「最新入库」降序、是否提前终止由 computeFolderLatestOrder 判。
        // 拉回来的是媒体本体 + 顶层容器（Series / Season / BoxSet），
        // 具体归到哪个子目录由 Path 前缀决定，容器自带的时间是否可用由
        // `FolderLatestAdded.resolveFolderId` 的类型闸统一把关。
        viewModel.loadItemsResult(
          server = current,
          parentId = parentId,
          includeItemTypes = types.takeIf { it.isNotEmpty() },
          sortBy = "DateCreated",
          sortOrder = "Descending",
          startIndex = startIndex,
          limit = limit,
          recursive = true,
          // ⚠️ 这里**不能传 `isFolder = false`**：Emby 的 `IsFolder=false` 是按
          //    `BaseItemDto.IsFolder` 过滤，会把 Series / Season / BoxSet 这些容器
          //    一并挡掉；而这些容器恰恰是「某一季刚加了新集」时唯一会刷新的
          //    `DateCreated` 来源，滤掉它们等于把整部剧的时间戳一起丢掉。
          //    目录类条目自己不会被误算 —— `resolveFolderId` 里有一道类型闸。
          fields = FOLDER_LATEST_FIELDS,
        )
      } ?: run {
        // 算失败退回原顺序：这次刷新请求也要归顶，不能留到下次误触发。
        consumeFolderLatestScrollRequest()
        return@LaunchedEffect
      }

      folderLatestOrder = order
      FolderLatestCache.put(cacheKeyHere, order)
      // 最终顺序落位：若这次重算带着「回顶请求」（下拉刷新），计数 +1，
      // 交给下面那条 effect 在重组完成后回顶。见 [folderLatestAppliedGeneration]。
      consumeFolderLatestScrollRequest()
    }

    // 「内容更新时间」档可靠回顶（v348 建，v349 扩展到首次进入 / 切档）。
    //
    // 根因：这一档的顺序是**异步**算出来的 —— 首屏先按原顺序组合，LazyGrid 记下
    // 锚点 key，随后 `onPartial` / 最终结论改 [displayItems] 时按条目 key 把「首屏
    // 那条」重新锚定到它在新顺序里的位置 ⇒ 进入库后停在列表底部 / 下拉刷新后不回顶。
    // 和项目里随机排序刷新回顶是同一类问题（见 ui/utils/ScrollToTop.kt 的 KDoc）。
    // 最初只在下拉刷新时计数，用户随后反馈「首次进入自动落这一档时也停在底部」，
    // 遂改为每次落位都计数。
    //
    // 修法照项目统一约定：**数据赋值 → 信号计数 +1 → UI 收到信号再回顶**。
    // 只认「最终结论落位」那一次（不是 `onPartial` 的每一层），且只加一次计数，
    // 与 LaunchedEffect(cacheKey) 那条「切档即时回顶」不打架：那条太早、会被重排
    // 抵掉，这一条才是真正生效的归位。
    LaunchedEffect(folderLatestAppliedGeneration) {
      if (folderLatestAppliedGeneration <= 0) return@LaunchedEffect
      // 从详情页返回的那一趟：位置刚接回来，这条回顶必须让位（否则等于白接）
      if (positionRestored) {
        positionRestored = false
        return@LaunchedEffect
      }
      gridState.scrollToTop()
    }

    // 「内容更新时间」重排模糊遮罩（v350）：
    //  · 开始重排后延迟 140ms 才显示 —— 缓存命中 / 空目录这类快路径在这期间就落位了，
    //    reorderRunning 会被翻回 false，遮罩根本不出现，避免闪一下。
    //  · 真正要跑网络递归的重排才会盖住画面，期间用户看到的是一张静态模糊快照 + 提示，
    //    看不到「原顺序 → 跳到底部 → 重组 → 回顶」的中间态。
    //  · 落位后最短展示 280ms 再淡出（防止一闪），淡出动画 220ms 结束后才释放位图。
    LaunchedEffect(reorderRunning) {
      if (!reorderRunning) {
        if (showReorderScrim) {
          delay(280)
          showReorderScrim = false
          delay(240)
          scrimBackdrop = null
        }
        return@LaunchedEffect
      }
      delay(140)
      if (!reorderRunning) return@LaunchedEffect
      // v353：底图改用与页面状态无关的「磨砂材质」，不再截图。
      // 截图必然发生在某个不确定的时刻，列表当时可能正在重组 / 惯性滑动，
      // 于是遮罩会定格一张过渡中的画面 —— 这就是用户连续两次反馈的「中间态」。
      // 底图由主题色程序化生成（后台算、按主题缓存），与列表内容完全无关。
      scrimBackdrop = withContext(Dispatchers.Default) {
        BackdropMaterial.get(
          primary = scheme.primary,
          secondary = scheme.secondary,
          tertiary = scheme.tertiary,
          dark = isDark,
        )
      }
      showReorderScrim = true
    }

    /**
     * 当前列表里与 [target] 同番号的条目。
     *
     * 用 SmartMergeMapper 的归一化番号主体比较（NEOB-0017 / NEOB-017 会归一），
     * 只取 Movie / Video，且排除已经是多版本的条目。只在长按时算一次。
     */
    fun sameCodeMergeGroup(target: EmbyItem): List<EmbyItem> {
      if (target.Type != "Movie" && target.Type != "Video") return emptyList()
      val targetProjected = SmartMergeMapper.from(target) ?: return emptyList()
      if (targetProjected.alreadyMultiVersion) return emptyList()
      if (targetProjected.codeConfidence < 0.55) return emptyList()
      val body = targetProjected.codeBody?.takeIf { it.isNotBlank() } ?: return emptyList()
      return displayItems.filter { candidate ->
        if (candidate.Type != "Movie" && candidate.Type != "Video") return@filter false
        val projected = SmartMergeMapper.from(candidate) ?: return@filter false
        !projected.alreadyMultiVersion &&
          projected.codeConfidence >= 0.55 &&
          projected.codeBody == body
      }
    }

    /**
     * 合并完成后**不刷新整页**，直接把本地列表改成「只保留合并结果」。
     *
     * - 服务端通常保留原始条目之一：`resultItemId` 就在原列表里，原地替换成重新拉到的
     *   条目（MediaSources 已变成多版本），其余原始条目的卡片从列表与分页缓存里移除；
     * - 验证失败时拿不到 resultItemId：先保留用户选的推荐主项目，移除其它原始条目，
     *   并明确提示「结果暂未确认」；
     * - 服务端返回了新 ItemId（极少见）：把它插到第一张被合并卡片的位置。
     */
    suspend fun applyQuickMergeResult(
      operation: SmartMergeOperation,
      primaryId: String?,
      showToast: Boolean = true,
    ) {
      val removedIds = operation.originalItemIds.toSet()
      val beforeIds = items.mapNotNull { it.Id }
      // ⚠️ 谁是"合并后留下的那张卡"，唯一可信来源是服务端目录里真实保留的 Id
      //    （由 SmartMergeManager 核实后写进 resultItemId）。实测 Emby 4.10.1 保留的
      //    既不是列表第一个也不是正片，可能是任何一条 —— 用 primaryId 覆盖它会导致
      //    "留下一条实际已被移除的条目、真正留下的那条被当花絮删掉"，也就是僵尸条目。
      //    所以 resultItemId 优先；只有它缺失（旧记录/未核实）时才退回正片。
      val keepId = operation.resultItemId ?: primaryId ?: removedIds.firstOrNull() ?: return
      val currentServer = server
      val refreshed = if (operation.status == OP_DONE && currentServer != null) {
        withContext(Dispatchers.IO) {
          runCatching { EmbyClient.getItem(currentServer, keepId) }.getOrNull()
        }
      } else {
        null
      }

      val nextItems = buildList {
        items.forEach { old ->
          when {
            old.Id == keepId -> add(refreshed ?: old)
            old.Id in removedIds -> Unit
            else -> add(old)
          }
        }
      }
      // ⚠️ 只做「移除」，绝不把结果条目**插入**当前列表。
      // 合并只在同一父目录内生效，所以正片几乎总在列表里；但如果是跨目录调用
      // （历史数据 / 旧版本发出的请求），正片不在本目录、`nextItems` 里自然没有它，
      // 旧实现会把正片硬插进花絮所在的目录 —— 表现就是「花絮没删掉，反而多出一张正片卡」。
      when {
        refreshed == null && nextItems.none { it.Id == keepId } -> {
          // 验证失败 / 拉取结果失败：不要整组消失，退回保留所选主项目或第一项。
          val fallbackId = primaryId ?: removedIds.firstOrNull()
          items = if (fallbackId != null) {
            items.filterNot { it.Id in removedIds && it.Id != fallbackId }
          } else {
            nextItems
          }
        }
        else -> {
          items = nextItems
        }
      }

      // 缓存同步：结果条目能拉到就替换，被合并掉的从缓存剔除。
      // 结果条目不在本列表时 `replaceItem` 是无害的空写（它按 Id 覆盖已有条目）。
      refreshed?.let { EmbyLibraryCache.replaceItem(it) }
      (removedIds - keepId).forEach { EmbyLibraryCache.removeItem(it) }

      // 分页游标跟着**本列表实际减少的条目数**调整，而不是按 removedIds.size-1 硬算：
      // 正片可能不在本目录（跨目录调用），那种情况下本列表只少了花絮，不能多减。
      val removedFromList = beforeIds.count { it in removedIds && it != keepId }
      consumedCount = (consumedCount - removedFromList).coerceAtLeast(0)
      totalCount = (totalCount - removedFromList).coerceAtLeast(items.size)
      cacheItems()
      quickMergedOnce = true

      if (showToast) {
        Toast.makeText(
          context,
          when (operation.status) {
            OP_DONE -> "已合并 ${removedIds.size} 个条目，列表已就地更新"
            else -> "合并请求已提交；结果尚未确认，已保留所选主项目，可下拉刷新核对"
          },
          Toast.LENGTH_LONG,
        ).show()
      }

      // ⚠️ 就地更新只对「结果条目还能拉回来」的情形成立。如果整页条目都被并掉了
      //（例如在搜索结果 / 小目录里把几条合成一条，而结果条目恰好落在当前页之外，
      // 或服务端把 Id 换掉），就地列表会变空或只剩不该在的残留 —— 此时必须重拉，
      // 否则用户看到的就是「合并成功了，这一页却空了」。
      if (items.isEmpty()) {
        load(reset = true)
      } else if (operation.status == OP_DONE && refreshed == null) {
        // 结果条目读不回来：就地那套多半不准，交给服务端重排
        load(reset = true)
      }
    }

    /**
     * 卡片右上角心形「快捷收藏」。
     *
     * 之前的实现只把请求发出去、**完全不动本地列表**：服务器那边收藏成功了，
     * 卡片上的红心却仍是旧样子（未收藏还是描边），要点进详情页再退回来才同步 ——
     * 就是「能触发收藏但红心不更新」。
     *
     * 这里改成**乐观更新 + 失败回滚**：
     * 1. 先按取反把本地这一条（以及进程内缓存）改掉，红心立刻变，不用等网络往返；
     * 2. 立刻弹一句 Toast 反馈（已收藏 / 已取消收藏），点一下就有回应，不必盯着红心看；
     * 3. 再发请求，失败就把状态改回去、用失败提示替换掉刚才那句成功提示，
     *    绝不让界面停在假的成功态上；
     * 4. 同时写 [EmbyLibraryCache]，切换筛选条件（cacheKey 变）重新进列表时红心不会弹回。
     */
    fun toggleFavoriteQuick(
      item: EmbyItem,
      srv: EmbyServer,
    ) {
      val id = item.Id ?: return
      // 目标状态取「当前列表里的真实状态」，而不是入参 item 里的快照：
      // 卡片按 Id 复用、回调又可能晚一拍，入参未必是最新的（曾经就是它导致
      // 「只能收藏、取消不掉」）。列表状态是我们刚刚乐观改过的那一份，最可信。
      val liveFavorite =
        items.firstOrNull { it.Id == id }?.UserData?.IsFavorite
          ?: EmbyLibraryCache.favoriteStateOf(id)
          ?: (item.UserData?.IsFavorite == true)
      val target = !liveFavorite

      fun applyLocal(fav: Boolean) {
        items =
          items.map { cur ->
            if (cur.Id == id) {
              cur.copy(UserData = (cur.UserData ?: EmbyUserData()).copy(IsFavorite = fav))
            } else {
              cur
            }
          }
        EmbyLibraryCache.updateFavorite(id, fav)
      }

      // 复用同一个 Toast 实例：新的先 cancel 掉旧的，连点也不会排队堆积。
      fun toast(msg: String) {
        quickFavoriteToast.value?.cancel()
        quickFavoriteToast.value =
          Toast.makeText(context, msg, Toast.LENGTH_SHORT).also { it.show() }
      }

      applyLocal(target)
      // 乐观更新已经把红心换色了，这里补一句明确反馈，点下去立刻有回应。
      toast(if (target) "已收藏" else "已取消收藏")
      scope.launch {
        val result = viewModel.toggleFavorite(srv, item, target)
        if (result.isFailure) {
          applyLocal(!target)
          toast(result.exceptionOrNull()?.message ?: "操作失败")
        }
      }
    }

    // 搜索联想候选：**结果里的片名 + 历史搜索词**，纯本地包含匹配。
    // 为什么不走服务端 `/Search/Hints`：每敲一个字都发一次请求太重，而且那个端点
    // 并非所有服务端实现（兼容层）都支持，失败时联想就整个没了。本地匹配在
    // 没网 / 服务端不支持时照样能用，代价只是「候选只覆盖已经拉到的那批结果」——
    // 对「记不全片名、想点一下补全」这个诉求已经够了。
    val searchSuggestions = remember(searchQuery, searchHistory, displayItems) {
      val q = searchQuery.trim()
      if (q.isEmpty()) {
        emptyList()
      } else {
        val fromHistory = searchHistory.filter {
          it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true)
        }
        val fromItems = displayItems.asSequence()
          .mapNotNull { it.Name }
          .filter { it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true) }
          .distinct()
        // 只留 5 条：联想是「顺手补全」，条目一多反而要逐条扫，比手打还慢。
        (fromHistory + fromItems).distinct().take(5).toList()
      }
    }

    /**
     * 「随机播放」的取数。**口径：随机 = 把当前屏幕上这批结果打乱。**
     *
     * 屏幕上已经有一整批结果时（搜索、或「中文字幕」的全库扫描）直接洗牌 ——
     * 这批就是用户眼前看到的东西，洗它最符合直觉，也省得去赌服务端认不认
     * `SearchTerm` + `SortBy=Random` 这个组合。
     *
     * 没搜索时屏幕上的只是「一页」（库内浏览是分页续拉的），洗一页等于把随机范围
     * 缩到极小，所以那种情况仍然交给服务端从整个（已筛选的）库里按 `SortBy=Random` 抽。
     *
     * 改造前这里只传 `parentId + PLAYABLE_TYPES`，等于「整个库随机」：
     * 搜了某个词、或筛了类型/标签/年份之后再点随机，放的还是全库内容，跟眼前这批对不上。
     *
     * [favoritesOnly] 对应「随机播放收藏」那个键：在同样的范围上再限定只看收藏。
     */
    suspend fun loadRandomForView(
      current: EmbyServer,
      favoritesOnly: Boolean = false,
      /**
       * 是否**下钻**（把子文件夹一起纳入随机范围）。
       *
       * true = 老的默认行为：`recursive = true`，从当前目录往下递归取；
       * false = 只取当前这一层（长按入口用），目录里没有直接可播条目时自然为空。
       */
      drillDown: Boolean = true,
      /**
       * 覆盖「随机播放数量」这个设置项（null = 照设置取）。
       *
       * 「随机抽卡」要用它：卡面只展示一条，但**池子必须比一条大** —— 否则重抽大概率
       * 又抽回同一部片子。抽卡入口传 [GACHA_POOL_SIZE]，客户端从这一批里挑一条。
       */
      limitOverride: Int? = null,
    ): List<EmbyItem> {
      // 搜索 / 「中文字幕」扫描：结果集已经整批在手上 → 直接洗牌
      if (searchQuery.isNotBlank() || chineseSubsOnly) {
        val pool = visibleItems.filter { !favoritesOnly || it.UserData?.IsFavorite == true }
        // 优先只随机「能直接播」的条目；整批都是剧集 / 合集这类容器时才退回整批，
        // 否则点下去会直接提示「没有可播放内容」
        val playable = pool.filter { item -> PLAYABLE_TYPES.any { it == item.Type } }
        return (playable.ifEmpty { pool })
          .shuffled()
          .take(limitOverride ?: browserPreferences.randomPlayCount.randomPlayLimit())
      }

      // 随机只能落在「能直接播」的条目上。当前分类若只含 Series / BoxSet / Folder
      // 这类容器（剧集库、合集分类、文件夹分类），交集为空 → 退回「本库可播放条目」，
      // 也就是改造前的老行为；其它筛选项仍然生效。
      val playableOfView = (effectiveTypes ?: PLAYABLE_TYPES).filter { it in PLAYABLE_TYPES }
      val randomTypes = playableOfView.takeIf { it.isNotEmpty() } ?: PLAYABLE_TYPES

      // 随机播放 / 视界流 / 抽卡取多少条：设置项与调用方覆盖，前者优先
      val randomLimit = limitOverride ?: browserPreferences.randomPlayCount.randomPlayLimit()

      return viewModel.loadItems(
        server = current,
        parentId = libraryId,
        includeItemTypes = randomTypes,
        filters = effectiveFilters,
        sortBy = "Random",
        sortOrder = "Ascending",
        startIndex = 0,
        limit = randomLimit,
        // 是否递归到子文件夹由调用方决定：默认下钻（老行为），长按入口只取当前层
        recursive = drillDown,
        excludeItemTypes = effectiveExclude,
        // 随机只落在能播的条目上，所以这里固定按视频形态 + 非容器来取
        mediaTypes = effectiveMediaTypes ?: listOf("Video"),
        isFolder = false,
        // genres / tags 不传服务端（会 500），下面拿回来按 Genres / Tags 本地过滤。
        genres = null,
        tags = null,
        years = selectedYears.toList().takeIf { it.isNotEmpty() },
        officialRatings = selectedRatings.toList().takeIf { it.isNotEmpty() },
        minCommunityRating = minRating,
        isFavorite = if (favoritesOnly || favoriteOnly) true else null,
        personIds = selectedPersonIds.toList().takeIf { it.isNotEmpty() },
        isPlayed = playedFilter,
        isHD = hdFilter,
        is3D = threeDFilter,
        hasSubtitles = subtitlesFilter,
        studioIds = selectedStudioIds.toList().takeIf { it.isNotEmpty() },
      ).items.filter { matchesGenreTagFilter(it) }
    }

    /**
     * 随机播放 / 视界流启动前的一句提示：**只说这次是什么行为**。
     *
     * ⚠️ 不要在这里提「另一半手势」。上一版写「随机播放：含子文件夹 · 长按只播当前目录」，
     * 用户单击后看到「长按」二字，第一反应是「提示写反了 / 我是不是按错了」——
     * 这句提示的作用只是确认「这次取片范围」，不是在教手势。
     * 手势分工的说明放在设置项的副标题里（那句是静态说明，不会被误读成动作回执）。
     *
     * 受 [randomGestureToast] 总开关控制；失败提示（[emptyCurrentLevelHint]）不受它控制。
     */
    fun showGestureHint(label: String, drillDown: Boolean) {
      if (!randomGestureToast) return
      val text = if (drillDown) "$label（含子文件夹）" else "$label（仅当前目录）"
      android.widget.Toast
        .makeText(context, text, android.widget.Toast.LENGTH_SHORT)
        .show()
    }

    /**
     * 「只播当前目录」取不到东西时的说明。
     *
     * 单说「没有可播放内容」在纯目录页上是半个假话 —— 内容就在子文件夹里，
     * 只是这次没往下钻。把另一半手势直接写在提示里，用户不用去猜。
     */
    fun emptyCurrentLevelHint(): String {
      val drillGesture = if (randomDrillDownOnTap) "单击" else "长按"
      return "当前目录没有可直接播放的内容 · ${drillGesture}可含子文件夹"
    }

    /**
     * 随机播放的统一入口：取一批、没取到就明确提示（以前是静默无反应）。
     *
     * @param drillDown true = 下钻（含子文件夹，默认单击）；false = 只播当前目录（长按）
     */
    fun startRandomPlayback(favoritesOnly: Boolean, drillDown: Boolean = true) {
      // 取数期间已经在转圈了：再点一次没有意义，只会多打一轮网络请求
      if (randomLaunching) return
      randomLaunching = true
      scope.launch {
        var launched = false
        try {
          val current = viewModel.currentServerOrAwait() ?: return@launch
          val random =
            loadRandomForView(current, favoritesOnly = favoritesOnly, drillDown = drillDown)
          if (random.isEmpty()) {
            android.widget.Toast
              .makeText(
                context,
                when {
                  favoritesOnly -> "当前范围内没有可随机播放的收藏"
                  drillDown -> "当前范围内没有可随机播放的内容"
                  else -> emptyCurrentLevelHint()
                },
                android.widget.Toast.LENGTH_SHORT,
              )
              .show()
            return@launch
          }
          // 进播放器**之前**提示：这次到底是「含子文件夹」还是「只播当前目录」。
          // 两种手势都弹 —— 用户反馈只给下钻弹、长按静悄悄，反而更像没生效。
          showGestureHint(if (favoritesOnly) "随机播放收藏" else "随机播放", drillDown)
          // 随机列表里可能混着看过的剧，切过去若恢复进度会直接跳到片尾，所以每个视频都从头放。
          //
          // ⚠️ 必须用**可等待**的 [EmbyViewModel.launchRandomPlaybackAwait]：fire-and-forget
          //    那一版在挂起之前就返回了，`finally` 会当场把遮罩撤掉 —— 结果就是用户对着
          //    光秃秃的媒体库干等取数 + 起播探活（最长 2 秒），然后播放器「突然」弹出来。
          viewModel.launchRandomPlaybackAwait(current, random, libraryId = visibleScopeLibraryId)
          launched = true
        } finally {
          // 起播成功后**不**在这里撤：交给宿主 `ON_STOP`（见上面的观察者），
          // 否则会露出「列表 → 播放器淡入」的空窗。只有失败路径才立刻撤。
          if (!launched) randomLaunching = false
        }
      }
    }

    // ── 随机抽卡：状态 ──
    // gachaOpen   = 全屏揭晓层是否打开
    // gachaCards  = 这一抽抽到的卡（**空列表 = 还在取数**，此时只播「准备中」的法阵）
    // gachaRollId = 抽取次数，**动画重启只认它**：重抽有可能又抽回同一条，
    //               以 item.Id 为 key 的话那次动画不会重播，看起来像点了没反应
    val gachaDrawCountPref by browserPreferences.embyGachaDrawCount.collectAsState()
    // 揭晓动画形态（经典翻牌 / 滚动揭晓）。只在单抽生效，见 EmbyGachaStyle 的说明。
    val gachaStylePref by browserPreferences.embyGachaStyle.collectAsState()
    var gachaOpen by remember { mutableStateOf(false) }
    var gachaCards by remember { mutableStateOf<List<GachaCard>>(emptyList()) }
    var gachaRollId by remember { mutableIntStateOf(0) }
    var gachaPlaybackLibraryId by remember { mutableStateOf<String?>(null) }
    var gachaRolling by remember { mutableStateOf(false) }
    // 上一批：抽完关掉就再也看不到的那些卡（v202）。
    // ⚠️ 存的是**上一批**，不是当前这一批 —— 当前这一批就在 gachaCards 里，
    //    再存一份只会让「上一批」在重抽的瞬间变成「这一批自己」。
    //    重抽（rollId 自增）成功后才把它顶掉，仍能按 ← → 来回看。
    var gachaPrevCards by remember { mutableStateOf<List<GachaCard>>(emptyList()) }
    var gachaPrevRollId by remember { mutableIntStateOf(0) }
    var gachaPrevPlaybackLibraryId by remember { mutableStateOf<String?>(null) }
    /**
     * 滚动卡带的陪跑卡（单抽 + 选了滚动揭晓时才有值）。
     *
     * 不是额外请求：这一抽本来就是按 20 条取的池子（[GACHA_POOL_SIZE]），
     * 以前只用掉 1 条、剩下 19 条直接丢掉；现在把剩下的接过来铺轮盘。
     * 只带 `posterUrl` 就够 —— 轮盘上的卡只有封面，没有标题和简介。
     */
    var gachaReelCards by remember { mutableStateOf<List<GachaCard>>(emptyList()) }
    // 「上一批」入口只在**抽完之后**才有意义：抽之前它是空的，点了只会弹个空法阵。
    // 判据用「有没有上一批」而不是「有没有抽过」，省一个状态。
    val gachaHasPrev = gachaPrevCards.isNotEmpty()

    /**
     * 抽一次：从**当前视图**的范围里随机取 [gachaDrawCountPref] 条视频，交给抽卡层去揭晓。
     *
     * 范围与「随机播放」完全同源（[loadRandomForView]）：分类档位、筛选、搜索词都照旧生效 ——
     * 用户在「收藏」分类里点抽卡，抽到的就该是收藏里的片子，不能偷偷扩到整个库。
     *
     * @param excludeId 上一张卡上的条目，能避开就避开（只在**单抽**时用：多抽要的是
     *                  「这一批里别重复」，跨批重复无所谓，强行排除反而会让池子变小）
     */
    fun rollGacha(excludeId: String? = null) {
      // 取数期间连点没有意义：多打一次网络，还会把刚起的动画重启掉
      if (gachaRolling) return
      val rollLibraryId = visibleScopeLibraryId
      gachaRolling = true
      // 立刻清空上一批卡 → 界面马上回到「法阵」态。重抽时若等网络回来才动，
      // 那半秒到一秒的空窗看着就像「点了没反应」。
      gachaCards = emptyList()
      scope.launch {
        try {
          val current = viewModel.currentServerOrAwait()
          if (current == null) {
            android.widget.Toast
              .makeText(context, "还没有连接到 Emby 服务器", android.widget.Toast.LENGTH_SHORT)
              .show()
            gachaOpen = false
            return@launch
          }
          // 设置值在别处被手改过也可能越界，取数前再夹一次（与设置页同一口径）
          val count = gachaDrawCountPref.coerceIn(1, GACHA_MAX_DRAW)
          // 池子至少 20 条：单抽要能「重抽换片」，多抽更得留够余量（同批内先去重再取 N）
          //
          // ⚠️ `drillDown = true` 是硬性的，**不跟**「随机播放手势」那个设置
          //    （`embyRandomDrillDownOnTap`）：抽卡是要「从这一片里抽点东西出来」，
          //    只扫当前这一层的话，面对「每部片一个文件夹」的库会抽出来空的 ——
          //    用户原话「抽卡可以抽到子文件夹的视频」。
          val pool = loadRandomForView(
            current,
            drillDown = true,
            limitOverride = maxOf(GACHA_POOL_SIZE, count),
          )
          val distinct = pool.filter { it.Id != null }.distinctBy { it.Id }
          val picked = (
            if (count == 1 && excludeId != null) {
              distinct.filter { it.Id != excludeId }.ifEmpty { distinct }
            } else {
              distinct
            }
            )
            .shuffled()
            .take(count)
          if (picked.isEmpty()) {
            android.widget.Toast
              .makeText(
                context,
                if (searchQuery.isNotBlank() || chineseSubsOnly) {
                  "当前搜索结果里没有可抽取的视频"
                } else {
                  "当前范围内没有可抽取的视频"
                },
                android.widget.Toast.LENGTH_SHORT,
              )
              .show()
            gachaOpen = false
            return@launch
          }
          // ── 滚动卡带的陪跑卡 ──
          // 只有「单抽 + 设置里选了轮盘」才需要。用刚取回来的池子直接铺，
          // **不再打一次网络**：`distinct` 本来就有 20 条，被抽中的那条由弹窗
          // 按 Id 剔掉后摆到轮盘最末位（见 slotStrip）。
          // 其余情况一律清空 —— 留着 20 张卡的引用没有意义。
          gachaReelCards = if (gachaStylePref == EmbyGachaStyle.SLOT && count == 1) {
            distinct.take(GACHA_POOL_SIZE).map { item ->
              GachaCard(
                item = item,
                title = viewModel.displayTitle(item),
                posterUrl = viewModel.imageUrl(current, item, "Primary", GACHA_POSTER_WIDTH),
                backdropUrl = viewModel.imageUrl(current, item, "Backdrop", 960),
              )
            }
          } else {
            emptyList()
          }
          var cards = picked.map { item ->
            GachaCard(
              item = item,
              title = viewModel.displayTitle(item),
              // 海报按**实际显示尺寸**向服务端要（v202）：网格小卡 111~180dp 宽、
              // 详情里的缩略图 96dp，480px 是纯浪费 —— Emby 的 `maxWidth` 就是
              // 服务端缩放宽度，传小一档服务端直接给更小的图，省一半上下流量。
              // 单抽大卡宽度封顶 380dp，480px 仍然够（密度 2x 时才勉强到 760，
              // 但海报是 Crop 到卡面的，2x 屏上 480 已接近观感上限，不值得翻倍）。
              posterUrl = viewModel.imageUrl(current, item, "Primary", GACHA_POSTER_WIDTH),
              backdropUrl = viewModel.imageUrl(current, item, "Backdrop", 960),
            )
          }
          // 单抽才预取简介：卡面就那么一张，多等一次 /Items 值得；
          // 多抽的 N 条详情留到「点开某一张」时再补（10 条 = 10 次请求，不该在揭晓前打）。
          if (cards.size == 1) {
            val only = cards.first()
            val full = only.item.Id
              ?.let { id -> runCatching { viewModel.loadItemDetail(current, id) }.getOrNull() }
            if (full != null) cards = listOf(only.copy(item = full))
          }
          // ⚠️ 顺序：先落 cards、再自增 rollId。反过来的话 LaunchedEffect 会带着旧数据
          //    （甚至是空列表）重启，这一抽的动画就白跑了。
          //    同理，「上一批」也必须在这一步就顶掉 —— 放在后面的话重抽的动画里
          //    「上一批」还会指着本批自己。
          if (gachaCards.isNotEmpty()) {
            gachaPrevCards = gachaCards
            gachaPrevRollId = gachaRollId
            gachaPrevPlaybackLibraryId = gachaPlaybackLibraryId
          }
          gachaCards = cards
          gachaPlaybackLibraryId = rollLibraryId
          gachaRollId++
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          android.widget.Toast
            .makeText(context, "抽取失败：${e.message ?: "未知错误"}", android.widget.Toast.LENGTH_SHORT)
            .show()
          gachaOpen = false
        } finally {
          gachaRolling = false
        }
      }
    }

    /**
     * 起播抽到的卡：1 张 = 「随机一张 / 长按某张」，N 张 = 「队列播放」。
     *
     * 三件事必须一起做：
     *  · **先关抽卡层** —— 播放页会压在本页之上，卡面留在下面没有意义；
     *  · **同一帧挂上「正在打开」遮罩** —— 起播前最多要探 2 秒直链（`warmStream`），
     *    不挂遮罩就是光秃秃的媒体库，用户以为刚才那一下点空了。遮罩复用随机播放那一个
     *    （同一个 `AppLoadingIndicator` 入口、同一个吞重复点击的行为），不另造；
     *  · **用可等待的起播**（[EmbyViewModel.launchRandomPlaybackAwait]）—— fire-and-forget
     *    那版立刻返回，`finally` 当场就把遮罩撤了，空窗照样露出来。
     *
     * ⚠️ 多张时这是**替换**现有队列，不是追加：`launchRandomPlaybackAwait` 起的是一个
     *    新播放列表。所以按钮文案写「队列播放」而不是「全部入队」—— 「入队」会让人
     *    以为在原有队列后面接着排（v202 改文案，用户确认）。
     *    顺序就是揭晓顺序，这里不打乱。
     */
    fun playGachaCards(batch: List<GachaCard>) {
      if (batch.isEmpty()) return
      gachaOpen = false
      if (randomLaunching) return
      randomLaunching = true
      scope.launch {
        var launched = false
        try {
          val current = viewModel.currentServerOrAwait() ?: return@launch
          viewModel.launchRandomPlaybackAwait(
            current,
            batch.map { it.item },
            libraryId = gachaPlaybackLibraryId,
          )
          launched = true
        } finally {
          // 与随机播放同一口径：拉起的是另一个 Activity，遮罩留到宿主 ON_STOP。
          if (!launched) randomLaunching = false
        }
      }
    }

    /**
     * 「随机播放图片」：混合库「仅照片」档的随机入口。
     *
     * 与视频随机播放同构：递归取整个库的照片（相册层级拉平）、数量用同一个
     * 「随机播放数量」设置、没取到就明确提示 —— 绝不静默无反应。
     * 落点直接是全屏照片浏览器（不进视频播放器）。
     */
    fun startRandomPhotoPlayback() {
      if (randomLaunching) return
      randomLaunching = true
      scope.launch {
        try {
        val current = viewModel.currentServerOrAwait() ?: return@launch
        val random = viewModel.loadPhotos(
          server = current,
          parentId = libraryId,
          sortBy = "Random",
          sortOrder = "Ascending",
          startIndex = 0,
          limit = browserPreferences.randomPlayCount.randomPlayLimit(),
          recursive = true,
        ).Items
        if (random.isEmpty()) {
          android.widget.Toast
            .makeText(context, "当前范围内没有照片", android.widget.Toast.LENGTH_SHORT)
            .show()
          return@launch
        }
        backStack.add(
          EmbyPhotoBrowserScreen(
            initialPhotos = random,
            initialIndex = 0,
            parentId = libraryId,
            title = title,
          ),
        )
        } finally {
          // 照片浏览器是压栈（同一个 Activity），本页组合不会销毁 ⇒ 必须自己摘掉这层；
          // 放在压栈之后，观感上是「转圈 → 直接换成照片」而不是先空一下再换。
          randomLaunching = false
        }
      }
    }

    /**
     * 「视界流」入口：从当前库随机抽一批，进仿抖音竖屏上下滑连播的页面。
     *
     * 随机取片和上面两个随机按钮走同一条路径（数量设置、容器类分类的兜底都共用），
     * 差别只在最后一步：不是丢给主播放器排队播，而是把整批直连地址交给
     * VerticalFeedActivity，让它自己管「滑到哪放哪」。
     *
     * @param drillDown true = 下钻（含子文件夹，默认单击）；false = 只取当前目录（长按）
     */
    fun startFeedPlayback(favoritesOnly: Boolean, drillDown: Boolean = true) {
      if (randomLaunching) return
      randomLaunching = true
      scope.launch {
        var launched = false
        try {
          val current = viewModel.currentServerOrAwait() ?: return@launch
          val random =
            loadRandomForView(current, favoritesOnly = favoritesOnly, drillDown = drillDown)
          val items = random.mapNotNull { item ->
            val id = item.Id ?: return@mapNotNull null
            // 容器 / 编码元数据由 feedItemOf 一起带上：起播前据此预判该走哪个内核
            feedItemOf(
              item = item,
              title = viewModel.displayTitle(item),
              url = viewModel.getStreamUrl(current, id),
            )
          }
          if (items.isEmpty()) {
            android.widget.Toast
              .makeText(
                context,
                when {
                  favoritesOnly -> "当前范围内没有可随机播放的收藏"
                  drillDown -> "当前范围内没有可随机播放的内容"
                  else -> emptyCurrentLevelHint()
                },
                android.widget.Toast.LENGTH_SHORT,
              )
              .show()
            return@launch
          }
          // 与「随机播放」同一个意思：视界流同样要说明这次取片的范围（两种手势都弹）。
          showGestureHint("视界流", drillDown)
          VerticalFeedActivity.launch(context, items, libraryId, favoritesOnly)
          launched = true
        } finally {
          // 视界流也是独立 Activity：遮罩留到宿主 ON_STOP，不在 startActivity 返回时就撤。
          if (!launched) randomLaunching = false
        }
      }
    }

    /**
     * 收掉输入法焦点。
     *
     * 进入搜索后焦点大概率还留在输入框上，此时点工具行上的任何按钮（排序 / 筛选 / 样式 …）
     * 弹出层关闭时会把焦点「还」给输入框，软键盘跟着弹出来 ——
     * 表现就是「每切一次排序方式就弹一次键盘」。隐藏键盘（`hide()`）治不了，
     * 焦点还在就会有下一次，必须把焦点本身清掉。
     */
    fun releaseInputFocus() {
      keyboardController?.hide()
      focusManager.clearFocus(force = true)
    }

    /**
     * 退出搜索态（回到「这个库的媒体列表」）。
     *
     * 抽成函数是为了让**系统返回**与工具行上的搜索按钮走**同一条**路径 ——
     * 两处各写一份的话，快照 / 接回滚动位置这些副作用迟早会走偏。
     *
     * ⚠️ **退出搜索不重新加载列表**：浏览列表本来就有缓存，再拉一次纯属浪费，
     * 随机排序下还会整批换一个顺序（用户报障「返回后数据重载、随机排序又重排一遍」）。
     */
    fun exitSearch() {
      // 把「词 + 结果 + 滚动位置」整个拍成本地快照，再进时原样回放 ——
      // 不重搜、不闪中间态（点得多快都一样）
      lastSearchQuery = searchQuery
      lastSearchSnapshot =
        EmbySearchSnapshot(
          query = searchQuery,
          items = items,
          totalCount = totalCount,
          consumedCount = consumedCount,
          scrollIndex = gridState.firstVisibleItemIndex,
          scrollOffset = gridState.firstVisibleItemScrollOffset,
        )
      searchActive = false
      searchQuery = ""
      // 主动退出搜索 = 这次搜索会话结束：留存表里那份也一并丢掉，
      // 免得之后从浏览态压栈进详情时还挂着一次早已结束的搜索。
      EmbySearchMemory.detach(searchTicket)
      releaseInputFocus()
      // 回去时把离开前的滚动位置接回去（配合上面的 LaunchedEffect(cacheKey)）
      pendingBrowseRestore = true
      // ⚠️ 这里**不要**再 load(reset = true)。
      // cacheKey 一变，items / totalCount / isLoading / chineseHits 都会按 remember(cacheKey)
      // 从**浏览分桶**重新起值（缓存是 16 槽 LRU，搜索分桶挤不掉浏览分桶）；
      // 上面那个 LaunchedEffect(cacheKey) 命中缓存也不会重拉 —— 列表本来就能原样回来。
      // 多发这一枪只会白跑一次请求；而且随机排序是**服务端**出的（客户端 applyClientSort
      // 只用在搜索 / 中文字幕两条路上），回一批新顺序 = 列表被整个重排（用户报障）。
      // 唯一还要保留的副作用：作废在途请求，别让姗姗返回的搜索结果盖掉浏览列表。
      loadGeneration++
    }

    // 搜索态下系统返回（含边缘滑动）**先退搜索**，而不是直接退掉整个库页面。
    // 返回键对应「上一层」，而搜索是叠在列表之上的一层 —— 直接出栈不符合预期。
    // enabled = searchActive ⇒ 非搜索态完全不拦截，交给系统正常出栈。
    BackHandler(enabled = searchActive) { exitSearch() }
    // ⭐ 系统手势 / 返回键：退到「上一层目录」而不是弹历史栈。
    // 只在非搜索态接管 —— 搜索态归上面那个 BackHandler（先退搜索，不退目录）。
    // `enabled` 的判据用 `!searchActive`：两个 BackHandler 不能同时为真，
    // 后注册的会盖住先注册的，容易调错顺序。
    BackHandler(enabled = !searchActive) { goToParent() }

    // 进入搜索页 / 换库时拉「本库推荐」。命中缓存则零请求（见 SearchRecommendCache）。
    // 只在没有关键词时拉：有词的时候整页是结果，取推荐纯属浪费一次请求。
    LaunchedEffect(searchActive, server?.id, libraryId, searchQuery.isBlank()) {
      if (searchActive && searchQuery.isBlank()) {
        recommendViewModel.start(server, parentId = libraryId)
      }
    }

    Column(modifier = Modifier.fillMaxSize()) {
      // ── 1. 顶栏 ──
      // 搜索态换成一整行搜索栏（返回 + 圆角输入框 + 搜索按钮）：库名在没有结果可看的时候
      // 没有信息量，占着位置不如把宽度让给输入框。返回这一步是「退出搜索」而不是「退出媒体库」，
      // 与系统返回键同一套语义。
      if (searchActive) {
        EmbySearchTopBar(
          query = searchQuery,
          onQueryChange = { searchQuery = it },
          onSubmit = {
            // 收键盘 + 摘焦点已由顶栏统一处理，这里只落一条历史
            val term = searchQuery.trim()
            if (term.isNotEmpty()) {
              scope.launch {
                server?.let { searchHistoryRepository.record(it.id, term) }
              }
            }
          },
          onBack = { exitSearch() },
          focusRequester = searchFocusRequester,
          hint = "搜索当前媒体库…",
          // 从详情页返回时不抢焦点：用户要的是继续看那批结果，不是马上再打字
          autoFocus = restoredSearch == null,
        )
      } else {
      TopAppBar(
        title = {
          // 标题是「跳转到」下拉导航的抓手（参考网络位置那套）。
          // 做法是给标题右侧挂一个朝下的小箭头，整块可点 —— 只做箭头点击的话
          // 命中区太小，深目录里恰恰是最需要快速切层的时候。
          // v370 起所有分类档都挂（原先只有「文件夹」档与文件夹下钻页）。
          if (pathNavEnabled) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { showPathNavigator = true }
                .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
              Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "跳转到其他目录",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
            }
          } else {
            Text(title, maxLines = 1)
          }
        },
        navigationIcon = {
          IconButton(onClick = { goToParent() }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
          }
        },
        actions = {
          // 「随机抽卡」挂在搜索键**左边**：抽卡是「看点什么」，搜索是「找一个」，
          // 浏览场景下先抽后搜更顺；两个都是「在当前库上做动作」，并排放在顶栏也合理。
          //
          // 三种页面不给这个键：搜索态（顶栏此时是「退出搜索」，再塞一个入口会挤）、
          // 演员列表与「某演员作品」子页（这两页没有可播放的视频语义，
          // 与工具行收掉随机播放按钮的判据保持一致）。
          if (!searchActive && !isActorListMode && personId == null) {
            IconButton(onClick = {
              releaseInputFocus()
              // 先清掉上一批卡：取数期间只该看到法阵，不能让人瞥见上次的结果
              gachaCards = emptyList()
              gachaOpen = true
              rollGacha()
            }) {
              Icon(Icons.Default.Casino, contentDescription = "随机抽卡")
            }
            // 「上一批」：抽完关掉之后，这批卡就再也找不回来了（v202）。
            // 只抽过、且现在没有正在抽的时候才出现 —— 平时不占顶栏的位置。
            // 图标用 History：它表达的是「翻回刚才那次结果」，不是「再来一次」
            // （再来一次已经是抽卡键自己）。
            if (gachaHasPrev && !gachaRolling) {
              IconButton(onClick = {
                releaseInputFocus()
                val prev = gachaPrevCards
                if (prev.isEmpty()) return@IconButton
                gachaCards = prev
                gachaPlaybackLibraryId = gachaPrevPlaybackLibraryId
                // ⚠️ rollId 必须换成**那一批自己的**：沿用当前值的话上次动画的
                //    LaunchedEffect 因为 key 没变而不会重播，画面会停在上一批的终态
                //    （或者更糟 —— 直接闪成空法阵）。
                gachaRollId = gachaPrevRollId
                // 开回来时不再和当前批互换：来回翻会让 gachaPrevRollId 与
                // gachaRollId 变成同一批，越翻越乱。要看下一批就再抽一次。
                gachaOpen = true
              }) {
                Icon(Icons.Default.History, contentDescription = "上一批抽取结果")
              }
            }
          }
          // 图标跟着搜索态走：没搜时是放大镜，进搜索后换成「放大镜 + 斜杠」。
          // 图标一直不变的话，用户进了搜索界面就找不到退出来的入口 ——
          // 同一个位置既是「进入」又是「退出」，长得却一模一样。
          // 这里用 SearchOff 而不是通用的 ✕：左边紧挨着就是返回键（←），
          // 再摆一个 ✕ 会让同一个工具栏上出现两个「离开」性质的图标，
          // 一个退搜索、一个退整个库，很容易点错。SearchOff 保留放大镜意象，
          // 一眼还能看出它跟搜索有关。
          if (quickMergedOnce) {
            IconButton(onClick = { backStack.add(SmartMergeScreen) }) {
              Icon(Icons.Default.History, contentDescription = "查看智能合并历史")
            }
          }
          IconButton(onClick = {
            searchActive = true
            val snap = lastSearchSnapshot
            if (snap != null) {
              // 有快照：恢复词本身，列表内容由搜索 effect 用快照回放
              pendingSearchRestore = true
              searchQuery = snap.query
            } else if (lastSearchQuery.isNotBlank()) {
              searchQuery = lastSearchQuery
            }
          }) {
            Icon(
              imageVector = Icons.Default.Search,
              contentDescription = "搜索",
            )
          }
        },
      )
      }

      // ── 2. 分类行 ──
      // 搜索时藏起来：那一排「全部 / 继续播放 / 合集 / 收藏 / 文件夹」
      // 跟搜索结果没有对应关系，留着只是挤掉一整行，还容易让人以为结果按它筛过。
      // 只是不显示，分类状态本身保留，退出搜索回到原来的样子。
      // 只要是演员作品子页（personId 非空）就藏：那一页本身就是「已按该演员筛过」的结果，
      // 再摆一排「全部 / 继续播放 …」只会让人以为列表没被筛过
      if (includeItemTypes == null && !searchActive && personId == null) {
        CategoryChips(
          selected = category,
          onSelect = {
            category = it
            // 手动选过 = 本页已经表态，之后的「全部」该按穿透模式处理
            categoryInherited = false
            // 选完立刻落盘：下次进这个库（含从文件夹返回、重启 App）都停在这一档
            browserPreferences.embyLibraryCategory(libraryId).set(it.name)
          },
          // 「只看未看」快捷 chip：对应筛选里的 playedFilter，这里给一个一键入口 ——
          // 找「还没看的」是最高频的诉求，不该藏在筛选弹窗里。
          // 只在「未看 / 不限」之间循环，不动已看筛选（那个仍归筛选弹窗管）。
          unwatchedOnly = playedFilter == false,
          onToggleUnwatched = {
            playedFilter = if (playedFilter == false) null else false
            persistFilter()
          },
        )
      }

      // ── 3. 工具行：数量 + 随机播放 + 视图 + 排序 ──
      // 「某演员作品」子页不可随机播放，也没有样式 / 排序 / 再筛选可言（排序在作品页自己那行），
      // 这些按钮留着只会让人点了没反应 —— 收掉，只保留左边的数量。
      // 演员列表不一样：它现在**能排序**（名称 / 作品数量 / 随机），所以只收掉媒体那一排、
      // 单独留一个排序按钮（见下面的 isActorListMode 分支）。
      val hideToolbarButtons = personId != null
      // 工具行给哪几个按钮，由**这一页实际装了什么**决定（不再由用户手选档位决定）：
      //  · 有照片 ⇒ 给「随机播放图片」
      //  · 有非容器的可播放条目、**或者有子文件夹** ⇒ 给视频那套（随机播放 / 收藏随机 /
      //    视界流 / 筛选 / 视图）
      //  · 首屏还没加载出来 ⇒ 按「两种都给」处理，避免工具行先空一排、内容到了再跳出来
      // ⚠️ 「有子文件夹」必须算进来：随机播放 / 视界流默认**下钻**，纯目录页也是有效入口。
      //    以前只数 `!isFolderLike` 的条目，纯子文件夹目录（0 个直接媒体）会把整组按钮收掉，
      //    用户看到的就是「工具栏突然少了一半」。
      val pagePhotoCount = items.count { it.Type == "Photo" }
      val pagePlayableCount = items.count { it.Type != "Photo" && !isFolderLike(it) }
      val pageFolderCount = items.count { isFolderLike(it) }
      val showPhotoRandom = pagePhotoCount > 0
      val showVideoActions = pagePlayableCount > 0 || pageFolderCount > 0 || items.isEmpty()
      // v260：排序面板改从屏幕右缘滑出。工具行外套一层**全宽** Box 当 Popup 锚点：
      // 面板顶边 = Box 底边（工具行下沿），右缘 = Box 右缘（屏幕右缘）。
      // Box 高度用 onSizeChanged 量出来喂给 Popup 的 y offset，不写死（不同状态栏/字体下工具行高度会变）。
      var sortMenuExpanded by remember { mutableStateOf(false) }
      var toolbarBoxHeightPx by remember { mutableIntStateOf(0) }
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .onSizeChanged { toolbarBoxHeightPx = it.height },
      ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = when {
            // 「演员」分类统计的是演员人数，不是媒体条目数
            isActorListMode -> if (actorLoading) "加载演员中…" else "$actorTotal 位演员"
            // 客户端筛选（中文字幕）走全量扫描：扫的时候显示进度，扫完显示命中数。
            // 服务端 totalCount 是「整个库的条目数」，客户端筛过之后对不上，所以分开显示。
            isScanning -> "扫描中… 已扫 $scanScanned" +
              (if (totalCount > 0) " / $totalCount" else "") +
              " · 命中 ${visibleItems.size}"
            // ⚠️ 扫完**不再重复「已扫 X / Y」**：那时它恒等于 Y/Y，是纯噪音，
            // 却把文案撑到会被省略号截断 —— 命中数到四位数、五位数时尤其明显
            // （「命中 813 项 · 已扫 12345 / 12345」一行根本放不下，看到的是「命中 813…」）。
            // 命中数是这时候唯一要紧的数，让它短到任何数量级都一行放得下。
            chineseSubsOnly -> "命中 ${visibleItems.size} 项"
            // ⚠️ 搜索态的数量必须按**过滤后真正可见**的条目算，不能用服务端的 totalCount：
            // 搜索结果还要过本地类型白名单 / 去重 / 幽灵条目几道闸，服务端给了 1 条、
            // 本地剔光是完全正常的。以前这里显示服务端条数，于是「网格空空如也，
            // 左上角却写着 1 项」—— 数量行和网格说的根本不是同一批数据。
            searchQuery.isNotBlank() ->
              if (visibleItems.isNotEmpty()) "${visibleItems.size} 项" else ""
            totalCount > 0 -> "$totalCount 项"
            else -> ""
          },
          // v259：数量是**辅助信息**，不与右侧功能图标争夺视觉焦点 —— 从 bodyMedium
          // 降到 labelSmall，视觉重量与旁边 20dp 的图标持平。
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          // ⚠️ 这行文案的长度会随筛选状态大幅变化（「1234 项」→「命中 328 项 · 已扫 1234 / 1234」）。
          // 不约束宽度的话它先按内容宽测量，把右边那排工具按钮整排顶出屏幕 ——
          // 现象就是「开了中文字幕筛选、扫完工具栏只剩几个按钮」：其余按钮不是不显示，是被挤出去了。
          // weight(1f)：先量按钮、剩下的空间**全归**这行字。
          // ⚠️ fill 必须留默认 true —— 用 fill=false 的话这行字只占内容宽，
          // 按钮会紧贴文字排、**不再靠右**，右边留一大块空白（这就是删掉 Spacer 后的回归）。
          // 撑满才能保证按钮永远贴在最右端；字放不下就截断成省略号，按钮一个都不会少。
          modifier = Modifier.weight(1f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        if (isActorListMode) {
          // 演员列表只留「排序」：随机播放 / 视界流 / 筛选 / 视图对人物列表都没有语义
          // （人物不是媒体条目）。面板与其他列表是同一个右滑出 SortMenu，只是换了一套选项 ——
          // 用户明确要求「排序 UI 参考其他界面要统一」，所以不复用作品页那个下拉。
          IconButton(
            onClick = { releaseInputFocus(); sortMenuExpanded = true },
            modifier = Modifier.size(40.dp),
          ) {
            Icon(Icons.Default.Sort, contentDescription = "演员排序", modifier = Modifier.size(20.dp))
          }
        } else if (!hideToolbarButtons) {
          // 随机播放 / 收藏随机 / 视界流 / 筛选都是**视频语义**：这一页没有任何可播放
          // 条目（纯照片页 / 纯目录页）时它们点了只会把人带进视频播放器或空结果，收掉。
          if (showVideoActions) {
            // 三个随机入口共用一组手势：**单击下钻、长按只播当前目录**（默认），
            // 用户可在设置里把两者调反（[randomDrillDownOnTap]）。
            // 纯目录页（只有子文件夹）也能用 —— 下钻那一下会往里递归着随机。
            ToolbarIconAction(
              icon = Icons.Default.Shuffle,
              contentDescription = "随机播放",
              onClick = {
                releaseInputFocus()
                startRandomPlayback(favoritesOnly = false, drillDown = randomDrillDownOnTap)
              },
              onLongClick = {
                releaseInputFocus()
                startRandomPlayback(favoritesOnly = false, drillDown = !randomDrillDownOnTap)
              },
            )
            // 同上，只是范围再限定「已收藏」：避免随机到没看过的
            ToolbarIconAction(
              // 区别于上面的「随机播放」：用它自己的 Emby 收藏随机图标，
              // 原先用的 ShuffleOn 只比 Shuffle 多一条下划线，并排根本分不出来
              icon = EmbyFavoriteRandomIcon,
              contentDescription = "随机播放收藏",
              onClick = {
                releaseInputFocus()
                startRandomPlayback(favoritesOnly = true, drillDown = randomDrillDownOnTap)
              },
              onLongClick = {
                releaseInputFocus()
                startRandomPlayback(favoritesOnly = true, drillDown = !randomDrillDownOnTap)
              },
            )
            // 视界流：随机一批进仿抖音竖屏上下滑连播页。
            // 图标刻意不用「随机」语义 —— 前两个按钮已经把那层意思占满了，
            // 第三个得靠形状本身说话，否则一排三个图标看着像三个一样的按钮。
            ToolbarIconAction(
              icon = VideoFeedIcon,
              contentDescription = "视界流",
              onClick = {
                releaseInputFocus()
                startFeedPlayback(favoritesOnly = false, drillDown = randomDrillDownOnTap)
              },
              onLongClick = {
                releaseInputFocus()
                startFeedPlayback(favoritesOnly = false, drillDown = !randomDrillDownOnTap)
              },
            )
            // 筛选：有生效条件时图标高亮，让人一眼看出列表不是全量
            IconButton(
              onClick = { releaseInputFocus(); showFilterDialog = true },
              modifier = Modifier.size(40.dp),
            ) {
              Icon(
                imageVector = Icons.Default.FilterAlt,
                contentDescription = "筛选",
                tint = if (hasActiveFilter) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(20.dp),
              )
            }
          }
          // 有照片就给「随机播放图片」（递归取整个范围的照片，落全屏照片浏览器）。
          // 混合页两个入口并存是有意的：随机看照片和随便挑个视频看，是两件事。
          if (showPhotoRandom) {
            IconButton(
              onClick = { releaseInputFocus(); startRandomPhotoPlayback() },
              modifier = Modifier.size(40.dp),
            ) {
              Icon(Icons.Default.Image, contentDescription = "随机播放图片", modifier = Modifier.size(20.dp))
            }
          }
          // 视图样式（海报 / 横版 / 紧凑）：照片卡是**统一等比**的，跟着切样式会把它
          // 压成海报比例或拉成一行一条 —— 这一页有照片时收掉，保住照片的版式。
          if (showVideoActions) {
            IconButton(
              onClick = { releaseInputFocus(); showStyleDialog = true },
              modifier = Modifier.size(40.dp),
            ) {
              Icon(Icons.Default.GridView, contentDescription = "视图样式", modifier = Modifier.size(20.dp))
            }
          }
          // 排序按钮：面板本体挂在上面那层全宽 Box 上（见下面 SortMenu）。
          // 展开前先收焦点 —— 与旧 DropdownMenu 同一条纪律：焦点还挂在输入框上时，
          // 面板一关键盘会自己弹回来。
          IconButton(
            onClick = { releaseInputFocus(); sortMenuExpanded = true },
            modifier = Modifier.size(40.dp),
          ) {
            Icon(Icons.Default.Sort, contentDescription = "排序", modifier = Modifier.size(20.dp))
          }
        }
      }
      // 同一套右滑出面板，按当前模式换选项与回调：
      //  · 媒体：服务端排序 + 一档纯客户端的「文件夹最新添加时间」；
      //  · 演员：只有 名称 / 作品数量 / 随机 三档（本地排），「随机」没有方向，再点一次换一批。
      SortMenu(
        expanded = sortMenuExpanded,
        onDismiss = {
          sortMenuExpanded = false
          releaseInputFocus()
        },
        topOffsetPx = toolbarBoxHeightPx,
        title = if (isActorListMode) "演员排序" else "排序方式",
        options = if (isActorListMode) ACTOR_SORT_OPTIONS else SORT_OPTIONS,
        directional = !isActorListMode || actorSort.hasDirection,
        currentSort = if (isActorListMode) actorSort.key else sortBy,
        currentOrder = if (isActorListMode) {
          if (actorSortAsc) "Ascending" else "Descending"
        } else {
          sortOrder
        },
        onSortChange = { newSort ->
          if (isActorListMode) {
            val picked = ActorSort.fromKey(newSort)
            browserPreferences.embyActorSort.set(picked.key)
            // 换排序项 = 回到该项的自然方向（名称升序、作品数量降序）。
            // 沿用上一项的方向会得到一个没人想要的组合，比如「作品数量 ↑」。
            browserPreferences.embyActorSortAsc.set(picked.naturalAsc)
            if (picked == ActorSort.RANDOM) actorRandomSeed = Random.nextInt()
            // 顺序整批变了，还停在原来的滚动位置会让人以为「排序没生效」
            gridState.scrollToTop()
          } else {
            browserPreferences.embyLibrarySortBy.set(newSort)
            // 换排序项就丢掉手动方向，回到该排序项的自然方向
            browserPreferences.embyLibrarySortOrder.set("")
            // 「文件夹最新添加」只在「文件夹」档有语义 —— 在「全部 / 收藏 / 合集…」
            // 这些档里选它就等于什么都没发生，用户会以为功能坏了。
            // 所以选中它时顺手把档位切到「文件夹」：这既是这一档唯一成立的场景，
            // 也正是用户选它时想看的东西。
            if (newSort == FOLDER_LATEST_ADDED_SORT && category != EmbyCategory.FOLDER) {
              category = EmbyCategory.FOLDER
              // 主动切档 = 用户表过态了，不再是「继承来的」
              categoryInherited = false
              // 与 CategoryChips 的 onSelect 同一口径：立刻落盘，
              // 否则从文件夹返回 / 重启 App 后档位被打回「全部」，而排序还停在这一档，
              // 于是「选了排序却看不出任何效果」——正是这次要避免的那种困惑。
              browserPreferences.embyLibraryCategory(libraryId).set(EmbyCategory.FOLDER.name)
              // 顺序整批变了，回到顶部（与换排序项同一处理，见上面演员分支的说明）
              gridState.scrollToTop()
            }
          }
        },
        onOrderChange = { newOrder ->
          if (isActorListMode) {
            browserPreferences.embyActorSortAsc.set(newOrder == "Ascending")
            gridState.scrollToTop()
          } else {
            browserPreferences.embyLibrarySortOrder.set(newOrder)
          }
        },
        onReshuffle = {
          // 「随机」再点一次同一项 = 换一批（与演员作品页同一套手势语义）
          actorRandomSeed = Random.nextInt()
          gridState.scrollToTop()
        },
      )
      }

      // 兜底：排序方式 / 升降序一变，就确保焦点不在输入框上。
      // 菜单展开前已经清过一次，这里再兜一层 —— Popup 与主窗口之间的焦点交接
      // （以及随之而来的输入法显隐）在不同系统版本上时序不完全一致，
      // 与其猜哪一刀生效，不如两处都落下。搜索态以外没有输入框，清了也无害。
      LaunchedEffect(sortBy, sortOrder) {
        if (searchActive) focusManager.clearFocus()
      }

      // ── 联想词什么时候该自动收起 ──
      // 两条判据，都是「用户的心思已经不在联想上了」的信号：
      //  ① **键盘从弹起变回收起**（而不是「当前没弹键盘」）：打字结束的那一刻收起，
      //     把空间让给结果。用「变化」而不是「状态」判断是有意的 —— 进搜索页时键盘
      //     本来就没弹，用状态判断会一进来就收起，那才是真的莫名。
      //     键盘再次弹起（回去改词）→ 立刻展开。
      //  ② **用户开始滚动结果**：注意力明确转到结果上，本次搜索内保持收起。
      // 手动点标题行随时可以覆盖（见 onToggleCollapsed），且不会写进偏好。
      // ⚠️ 这几段必须放在 `if (searchActive)` **外面**：放进条件分支里的话，
      // 退出搜索的那一瞬间整块会先离开组合，`LaunchedEffect` 的重置分支根本不会执行。
      val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
      var imeWasVisible by remember { mutableStateOf(false) }
      LaunchedEffect(imeVisible, searchActive) {
        if (!searchActive) return@LaunchedEffect
        if (imeVisible) {
          imeWasVisible = true
          suggestAutoCollapsed = false
        } else if (imeWasVisible) {
          imeWasVisible = false
          suggestAutoCollapsed = true
        }
      }
      LaunchedEffect(gridState.isScrollInProgress, searchActive) {
        if (searchActive && gridState.isScrollInProgress && searchQuery.isNotBlank()) {
          suggestAutoCollapsed = true
        }
      }
      // 退出搜索时清掉自动档与键盘记忆：下次进来是干净状态，由上面的判据重新决定
      LaunchedEffect(searchActive) {
        if (!searchActive) {
          suggestAutoCollapsed = false
          imeWasVisible = false
        }
      }

      if (searchActive) {
        // 输入框已经搬到顶栏（见上面 EmbySearchTopBar），这里只留联想 + 类型筛选。
        // 搜索联想：点一下就把候选词填进输入框，省掉手动敲完整个片名。
        // 高度由卡片自己控制（封顶 + 可收起 + 自动收起），不会把下面的结果挤没。
        val suggestionsCollapsed = suggestCollapsed || suggestAutoCollapsed
        EmbySearchSuggestionRow(
          suggestions = searchSuggestions,
          query = searchQuery,
          collapsed = suggestionsCollapsed,
          onToggleCollapsed = {
            // 手动点击一律作数：清掉自动档，再把偏好翻到「与当前相反」的那个状态。
            // 不清自动档的话，自动收起的当口点「展开」会毫无反应（自动档仍为 true）。
            val wantCollapsed = !suggestionsCollapsed
            suggestAutoCollapsed = false
            browserPreferences.embySearchSuggestCollapsed.set(wantCollapsed)
          },
          onPick = { keyword ->
            searchQuery = keyword
            // 点联想词 = 明确要搜这个词，焦点和键盘一起退场
            releaseInputFocus()
            scope.launch {
              val id = server?.id ?: return@launch
              searchHistoryRepository.record(id, keyword)
            }
          },
        )
        // 搜索的触发源不只是输入文字，还包括切排序、换类型筛选、开关「中文字幕」等 ——
        // 所以这里直接用 cacheKey 当 key：它已经聚合了所有会影响结果集的输入。
        // 修的是一个真实 bug：之前只用 (searchQuery, searchFilters) 当 key，
        // 于是「在搜索结果里切排序」时这个 effect 不重跑，而 cacheKey 变化已经把
        // `isLoading = remember(cacheKey) { ... }` 重置成 true → 界面永远停在转圈。
        // 用 cacheKey 之后，凡是结果会变的情况都必然重新加载，不可能再卡住。
        // 是否防抖按「变化来源」决定：打字等 400ms，其余离散操作（点排序 / 点筛选）立即重查，
        // 免得切个排序还要干等半秒。
        LaunchedEffect(cacheKey) {
          // 非搜索状态由上面那个 effect 负责（那条路径不需要防抖）
          if (searchQuery.isBlank()) return@LaunchedEffect
          // 「退出搜索再进来」的恢复路径：用退出时拍下的**本地快照**直接回放
          //（词 + 结果 + 滚动位置一起回）—— 不发请求、不看 cacheKey，
          // 切没切过分类、点得多快都一样。只在「刚进入搜索」的那一次生效，
          // 之后改词 / 换排序照常走防抖与网络。快照不可用就落到下面的正常搜索。
          if (pendingSearchRestore) {
            pendingSearchRestore = false
            val snap = lastSearchSnapshot
            if (snap != null && snap.query == searchQuery) {
              items = snap.items
              totalCount = snap.totalCount
              // 续页游标一起还原：少了它，返回后继续下滑会把第一页再拉一遍
              consumedCount = snap.consumedCount
              // 快照只拍了 items、没拍命中表，这里按同一套规则补算一次。
              // 不补的话，「从详情页退回搜索结果」这一趟丝带会整片消失，
              // 与「结果原样回放」的预期不符（同一条片子一进一出标记就没了）。
              chineseHits = withContext(Dispatchers.Default) {
                annotateChineseSubtitles(snap.items)
              }
              isLoading = false
              gridState.scrollToItem(snap.scrollIndex, snap.scrollOffset)
              return@LaunchedEffect
            }
          }
          if (searchQuery != lastTypedQuery) {
            lastTypedQuery = searchQuery
            kotlinx.coroutines.delay(400)
          }
          load(reset = true)
        }
        // 类型筛选：默认「全部」不加限制；勾了电影/合集/演员这类就按类型查。
        // 搜索里**只有这一处**类型筛选（原先下面还有一条标签完全相同的本地分栏，
        // 已删除 —— 两个一模一样的入口会让人不知道以哪个为准）。
        EmbySearchFilterRow(
          selected = searchFilters,
          onSelectedChange = { searchFilters = it },
          // 「仅本目录」并进这一排的最前面（用竖线隔开）：不新增行、不挤输入框。
          // 没有「本目录」概念的页面传 null，这一项整条不出现。
          localOnly = if (canScopeSearch) searchLocalOnly else null,
          onLocalOnlyChange = { searchLocalOnly = it },
        )
      }

      // ── 4. 媒体网格 ──
      // 用下拉刷新包裹：返回页面不会自动刷新，只有用户主动下拉才重新拉取
      // ── 文件夹宫格封面：一次批量取，别让每个文件夹各发一次请求 ──
      // 容器条目自身没有封面，只能拿内部子项的缩略图拼。为了给服务端减压，这里对**当前父节点**
      // 发**一次** Recursive 查询、按子项 ParentId 分组（见 `EmbyViewModel.loadFolderCoverBatch`），
      // 一次覆盖这一屏所有文件夹。请求数从「每个文件夹一次」降到「每屏一次」。
      // 批量没覆盖到的（子项都没图、或排在扫描窗口之外）才由卡片自己补一次单文件夹请求
      // —— 见 `EmbyLibraryMediaCell` 里的 `folderCoverBatchReady` 守卫。
      val mosaicFolderIds = remember(displayItems, folderRandomCover) {
        displayItems.asSequence()
          // ⚠️ 与卡片（EmbyLibraryMediaCell）共用同一个判定函数：两处各写一份内联判定，
          //    一旦漂移就会出现「进了批量预取但卡片不认」的半套行为。
          .filter { needsFolderMosaic(it) }
          .mapNotNull { it.Id }
          .distinct()
          .toList()
      }
      // 「批量已经覆盖到哪一版文件夹集合」—— 用**签名比对**而不是布尔标志：
      // 布尔标志在「列表刚加载出来」那一帧会被卡片读到旧的 true，卡片就抢在批量之前
      // 自己把请求发了，于是变成「批量 + 每个文件夹」双份请求，比不批量还费。
      // 「封面代数」：下拉刷新时靠它换代，而不是靠清缓存。必须同时进三处 ——
      // ① 进签名（mosaicSignature）：批量重新跑，`folderCoverBatchReady` 在批量出结果前短暂回落，
      //    卡片不会抢在批量之前自己发一遍请求；
      // ② 让卡片的重取 key 变化：走**单文件夹兜底**的那些文件夹（批量覆盖不到的，比如合集）
      //    也会跟着重取 —— 少了这一条，只有批量覆盖到的那批会换图，兜底那批永远不变
      //    （「下拉刷新换图失效」）。
      // ③ 传给 `EmbyFolderCoverCache`：同一代里已有值就不再取、换代后才允许再取
      //    ⇒ 刷新**不需要清缓存**，旧封面原地留着显示，等新封面回来再替换
      //    （「空占位有点丑」）。
      // 初值取自缓存而不是写死 0：页面重建时若从 0 数起，会和缓存里条目的代数对不上，
      // 变成每次进页面都白重取一遍、进程内缓存白做。
      var folderCoverGen by remember { mutableStateOf(EmbyFolderCoverCache.currentGeneration()) }

      // ── 合成策略：这次进库要不要把已经拼好的封面换一批 ──
      // 判据只看「距上次整体合成过了多久」（时间戳落盘，见 BrowserPreferences）。
      // ⚠️ 必须在下面那个批量取封面的 effect **之前**：换代后 mosaicSignature 会跟着变，
      //    批量 effect 自然重跑 —— 顺序反过来的话这一次进库会用旧代数取一遍、白费一轮请求。
      // ⚠️ 关掉「合成随机封面图」时整段跳过：固定模式取样结果是确定的，重取还是同一批图。
      // ⚠️ 键里带策略与本数：改完设置回到库里能立刻按新规矩重判（不必重启 App）。
      LaunchedEffect(
        server?.id,
        folderRandomCover,
        coverRefreshPolicy,
        coverRefreshHours,
        coverRefreshDays,
      ) {
        if (server == null || !folderRandomCover) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val last = browserPreferences.embyFolderCoverLastSynthAt.get()
        if (shouldResynthesizeCover(coverRefreshPolicy, last, now, coverRefreshHours, coverRefreshDays)) {
          // 只换代、不清缓存：旧封面留在原地继续显示，新封面回来后同键覆盖（见 cache 的 KDoc）。
          EmbyFolderCoverCache.bumpGeneration()
          folderCoverGen = EmbyFolderCoverCache.currentGeneration()
          browserPreferences.embyFolderCoverLastSynthAt.set(now)
        }
      }
      val mosaicSignature = remember(libraryId, mosaicFolderIds, folderRandomCover, server?.id, folderCoverGen) {
        "$libraryId|$folderRandomCover|${server?.id}|$folderCoverGen|" + mosaicFolderIds.joinToString(",")
      }
      var batchCoveredSignature by remember { mutableStateOf<String?>(null) }
      val folderCoverBatchReady = batchCoveredSignature == mosaicSignature
      LaunchedEffect(mosaicSignature) {
        val srv = server
        // 快照当前代数：写入时要带上它，这样「迟到的上一代结果」不会盖掉新代。
        val gen = folderCoverGen
        // ⭐ 只取「这一代里还没定下来」的文件夹 —— 已经拼好的**一律不重取**。
        //    这里是「滑动一下 → 返回上一级 → 再进这个文件夹，有些四宫格又重新生成」
        //    的主因：签名里带着 `mosaicFolderIds`（这一屏所有需要宫格的文件夹 Id），
        //    而无限加载会不断往里加新的 ⇒ 签名一变，这个 effect 就被**取消重跑**，
        //    连已经拼好的那批一起重新取样。随机取样每次结果都不同 ⇒ 已经显示着的
        //    封面当场洗牌换脸。
        //    看着像「只有一部分在变、还挺随机」，是因为子项不超过 4 个的文件夹
        //    怎么抽都是同一批图（抽不出新花样），子项多的那些每次都不一样。
        // ⚠️ 换代（下拉刷新 / 「每次进入都重新合成」）时 `gen` 变了 ⇒ 缓存里条目的代
        //    都小于新代 ⇒ pending = 全部，行为与从前一致（整批换脸）。
        val pending =
          mosaicFolderIds.filter { fid ->
            fid.isNotBlank() && !EmbyFolderCoverCache.isResolved(folderCoverKey(fid, folderRandomCover), gen)
          }
        if (srv == null || pending.isEmpty()) {
          batchCoveredSignature = mosaicSignature
          return@LaunchedEffect
        }
        try {
          viewModel
            .loadFolderCoverBatch(
              server = srv,
              parentId = libraryId,
              folderIds = pending,
              random = folderRandomCover,
            )
            .forEach { (folderId, urls) ->
              val key = folderCoverKey(folderId, folderRandomCover)
              EmbyFolderCoverCache.put(key, urls, gen)
              folderCovers[key] = urls
            }
        } finally {
          // ⚠️ 请求失败也必须放行：否则所有文件夹的封面都卡在「等批量」上，谁也不去取，整屏空白。
          // ⚠️ 但**只在自己没被取消时写**：签名变化会先取消老协程再起新的，老协程的
          //    finally 可能排在新协程**完成之后**才执行，那时写进去的是**旧签名**，
          //    直接把新签名覆盖掉 ⇒ `folderCoverBatchReady` 变成 false 且再没人来写，
          //    所有卡片永远卡在「等批量」，整屏封面不加载。
          //    （`isActive` 在正常收尾的 finally 里仍是 true —— 那时协程还没完成；
          //     只有被取消时根因已置上，它才是 false。）
          if (currentCoroutineContext().isActive) {
            batchCoveredSignature = mosaicSignature
          }
        }
      }

      PullRefreshGridBox(
        isRefreshing = isRefreshing,
        // 演员分类下拉刷新要重拉演员，而不是去重拉媒体。
        // 媒体：顺带把这一屏的文件夹封面**换代**重取（批量覆盖到的与走兜底的都会换，见上）。
        // 刷新后回到顶部（下拉刷新的标准语义）。
        // 不显式归位的话，LazyGrid 会**按条目 key 锚定滚动位置**：一旦刷新后顺序变了，
        // 框架会把「刷新前第一屏的那条」重新定位到它在新列表里现在所在的位置 ——
        // 表现就是「下拉刷新后画面跳到列表中间」。
        //  · 随机排序：服务端整副牌重洗，锚点条目被甩到中间，跳得最明显（用户反馈）；
        //  · 混合库 / 家庭视频库：照片与视频混排，顺序也常变；
        //  · 纯视频库：排序固定、刷新前后同一批同一序，锚点恰好还在原位，所以看不出问题。
        // ⚠️ 媒体走 `pendingScrollTop`（由 load 在数据落位后归位）；演员列表不经过 load，
        //   它是一次性拉全的，直接 await 后归位即可。
        onRefresh = {
          if (isActorListMode) {
            loadActors()
            // 演员网格同样有 key 锚定问题（演员顺序会变，刷新后原来的首位演员可能被排到后面）
            gridState.scrollToTop()
          } else {
            // 只换代，**不清缓存、也不清 `folderCovers`** —— 缓存里的旧封面正是刷新期间要继续
            //   显示的东西；清掉就会露出一片空占位（用户反馈「空占位有点丑」）。
            //   老条目原地留着显示，新封面取回后按同键覆盖（宫格那边再淡入替换）。
            // ⚠️ 固定模式（关了「合成随机封面图」）结果是确定的，重取只会拿到同一批
            //   ⇒ 没必要换代，省掉一整轮请求。
            if (folderRandomCover) {
              EmbyFolderCoverCache.bumpGeneration()
              folderCoverGen = EmbyFolderCoverCache.currentGeneration()
              // ⚠️ 手动刷新必须**同时记时间戳**：只换代不记时间的话，退出再进来会被
              //    「满 X 小时 / X 天」判成超期 ⇒ 刚刷完又换一批（白费一整轮请求）。
              //    手动意图优先于策略，所以这里无条件写 now，不看 policy。
              browserPreferences.embyFolderCoverLastSynthAt.set(System.currentTimeMillis())
            }
            pendingScrollTop = true
            // 「文件夹最新添加时间」这一档：下拉刷新也要把顺序重算一遍，
            // 否则用户刚往某个目录里放的新片，刷新后那个目录还停在老位置。
            // 只在当前确实用着这一档时才触发 —— 别的档位去作废它没有意义。
            if (folderLatestActive) {
              folderLatestForce = true
              // generation++ 让计算 effect 重跑；顺序落位后会自动计数回顶
              // （见 folderLatestAppliedGeneration，首次进入 / 切档也走同一条）。
              folderLatestGeneration++
            }
            load(reset = true)
          }
        },
        gridState = gridState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      ) {
        when {
          // ── 「演员」分类：本库演员网格（头像 + 左下角作品数角标），点击进该演员的作品 ──
          isActorListMode && !searchActive && actorLoading && actorItems.isEmpty() ->
            // 演员是固定三列的头像网格，骨架屏也用三列，落下时不位移
            EmbySkeletonGrid(columns = 3, ratio = 3f / 4f)

          isActorListMode && !searchActive && actorError != null && actorItems.isEmpty() ->
            EmbyEmptyState(
              message = actorError ?: "加载演员失败",
              buttonText = "重试",
              onAction = { scope.launch { loadActors() } },
              modifier = Modifier.align(Alignment.Center),
            )

          isActorListMode && !searchActive && actorItems.isEmpty() -> EmbyEmptyState(
            message = "该媒体库没有演员",
            buttonText = "刷新",
            onAction = { scope.launch { loadActors() } },
            modifier = Modifier.align(Alignment.Center),
          )

          isActorListMode && !searchActive -> {
            // 滚动条走统一外壳（全局开关 + 出现时机 + 外观，见 ui/utils/SideScrollbar.kt）
            LazyGridSideScrollbar(state = gridState) {
              LazyVerticalGrid(
                state = gridState,
                // 人物只有一张头像图，网格固定海报（一行三个），不跟媒体卡片样式切换
                columns = GridCells.Fixed(3),
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              // 用派生出来的 displayedActors（名称 / 作品数量 / 随机），不是原始拉取顺序
              items(displayedActors, key = { it.Id ?: it.Name ?: "" }) { person ->
                val s = server ?: return@items
                EmbyMediaCard(
                  title = person.Name.orEmpty(),
                  subtitle = null,
                  // 人物只有 Primary（头像），不跟着 cardStyle 跑去取 Backdrop
                  imageUrl = viewModel.imageUrl(s, person, "Primary", 480),
                  progress = null,
                  // /Persons 端点带 EnableUserData 时会回传 IsFavorite（见 EmbyClient.getActors），
                  // 已收藏的演员卡片右上角显示红心角标
                  isFavorite = person.UserData?.IsFavorite == true,
                  // 左下角角标 = 该演员在本库参与的作品数
                  badgeText = person.ChildCount?.takeIf { it > 0 }?.let { "$it 部" },
                  style = EmbyCardStyle.POSTER,
                  fillWidth = true,
                  onClick = {
                    val pid = person.Id ?: return@EmbyMediaCard
                    // 与详情页点演职员头像统一：都进 EmbyPersonScreen（右上角收藏红心、
                    // 全库作品清单、三列海报卡）。原先这里进的是带 personId 预筛的媒体库页
                    // —— 和详情页那条路由是两个页面，红心与卡片规格都对不上（用户反馈），
                    // 现在收口到同一条路由。
                    backStack.add(
                      EmbyPersonScreen(
                        personId = pid,
                        personName = person.Name.orEmpty(),
                        personImageTag = person.ImageTags["Primary"],
                      ),
                    )
                  },
                  // 长按弹出操作菜单（复用媒体条目那套）：演员只支持「收藏 / 取消收藏」，
                  // 已看 / 编辑元数据 / 刮削 / 删除这些对 Person 没有意义（菜单内部按类型裁剪）
                  onLongClick = if (person.Id != null) {
                    { offset -> actionTarget = person; menuAnchor = offset }
                  } else {
                    null
                  },
                  modifier = Modifier.animateItem(),
                )
              }
            }
            }
          }

          // 刚点开搜索、还没输入：顶掉网格，用「历史 + 本库推荐」占位。
          // 推荐范围钉在当前库（start 时传了 libraryId），不会冒出别的库的片子。
          searchActive && searchQuery.isBlank() -> EmbySearchLanding(
            history = searchHistory,
            onPickHistory = { keyword ->
              // 点历史 = 「就用这个词搜」。只填词不摘焦点的话，键盘还挂在输入框上
              // 会把结果列表顶掉一半（首页入口同样处理，两处口径一致）。
              searchQuery = keyword
              releaseInputFocus()
            },
            onRemoveHistory = { keyword ->
              scope.launch {
                val id = server?.id ?: return@launch
                searchHistoryRepository.remove(id, keyword)
              }
            },
            onClearHistory = {
              scope.launch {
                val id = server?.id ?: return@launch
                searchHistoryRepository.clear(id)
              }
            },
            recommendItems = recommendState.items,
            recommendLoading = recommendState.loading,
            recommendError = recommendState.error,
            recommendLoadingMore = recommendState.loadingMore,
            recommendEndReached = recommendState.endReached,
            imageUrl = { item -> server?.let { s -> recommendImageUrl(viewModel, s, item) } },
            onOpenRecommend = { item ->
              val s = server
              if (s != null) {
                openItem(
                  item,
                  backStack,
                  s,
                  context,
                  photoParentId = libraryId,
                  collectionType = collectionType,
                  categoryName = category.name,
                  // 本页就是子页的父级（下钻后按返回能直接回到这一层）
                  parentLibraryId = libraryId,
                  // 库根名顺着下钻链传下去
                  libraryRootTitle = chainRootTitle,
                  libraryRootId = chainRootId,
                  playbackLibraryId = launchLibraryId,
                )
              }
            },
            onRetryRecommend = { recommendViewModel.retry(server, parentId = libraryId) },
            onLoadMoreRecommend = { recommendViewModel.loadMore(server, parentId = libraryId) },
            onRefresh = { recommendViewModel.refreshAndWait(server, parentId = libraryId) },
            onDismissKeyboard = { releaseInputFocus() },
            bottomInset = 0.dp,
            modifier = Modifier
              .align(Alignment.TopStart)
              .fillMaxWidth(),
          )

          isLoading && items.isEmpty() -> {
            // 骨架屏替代居中转圈：先把「待会儿会出现什么」按当前版式画出来，
            // 内容真正落下来时不会整屏跳变。
            if (isScanning) {
              // 「中文字幕」全量扫描可能要拉几十页：光有骨架屏看不出还在动，
              // 这一档额外给一个文字进度，其余情况直接用骨架屏。
              Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                // 48dp：整页加载态统一尺寸（原为默认 40dp）
                app.marlboroadvance.mpvex.ui.theme.AppLoadingIndicator(size = 48.dp, tint = Color.White)
                Text(
                  text = "正在扫描媒体库… 已扫 $scanScanned" +
                    (if (totalCount > 0) " / $totalCount" else ""),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            } else if (viewMode == EmbyLibraryViewMode.COMPACT) {
              EmbySkeletonList()
            } else {
              EmbySkeletonGrid(
                columns = if (cardStyle == EmbyCardStyle.POSTER) {
                  gridColumns.coerceIn(2, 6)
                } else {
                  3
                },
                ratio = cardStyle.ratio,
              )
            }
          }

          error != null && items.isEmpty() -> EmbyEmptyState(
            message = error ?: "加载失败",
            buttonText = "重试",
            onAction = { scope.launch { load(reset = true) } },
            // 拉失败了 ⇒ Oops 指示牌（与下面的「这个目录是空的」区分开）
            isError = true,
            modifier = Modifier.align(Alignment.Center),
          )

          // ⚠️ 判据用 `displayItems`（真正要铺的那些）而不是 `items`：
          //    这里有整整一层**客户端过滤**（幽灵条目 / 去重 / 类型白名单 / 穿透模式剔容器）。
          //    用 `items` 判的话，「服务端给了 20 条、全被这层筛掉」会落进下面的网格分支，
          //    于是画出一个**没有任何提示的空白页** —— 用户只知道「空了」，看不出是被筛掉
          //    还是真的没有。用 displayItems 判，才谈得上给出解释。
          displayItems.isEmpty() && !isLoading -> EmbyEmptyState(
            message = when {
              // 服务端给了东西，是本地这层筛掉的（穿透模式下最典型：这一层只有目录，
              // 目录被就地展平的规则剔掉了）。措辞必须和「真的空」区分开。
              items.isNotEmpty() -> "这一层没有可播放的内容，切到「文件夹」可以逐层浏览"
              contentAsIs -> if (folderDiveRecursive) {
                "这个目录连同子目录里都没有可播放的内容，切到「文件夹」可以逐层浏览"
              } else {
                "这个目录是空的"
              }
              chineseSubsOnly -> "没有匹配「中文字幕」标记的媒体"
              else -> "没有找到媒体"
            },
            buttonText = "刷新",
            onAction = { scope.launch { load(reset = true) } },
            modifier = Modifier.align(Alignment.Center),
          )

          else -> {
            when (viewMode) {
              // ── 紧凑列表：一行一条（左侧小海报 + 片名 / 副标题 + 心形），信息密度最高 ──
              // 滚动条走统一外壳（全局开关 + 出现时机 + 外观，见 ui/utils/SideScrollbar.kt）
              EmbyLibraryViewMode.COMPACT -> LazyGridSideScrollbar(state = gridState) {
                LazyVerticalGrid(
                state = gridState,
                // 复用网格容器、只留一列，而不是换成 LazyColumn：这样能共用同一个
                // 下拉刷新所依赖的 gridState，不必再维护第二份滚动状态。
                columns = GridCells.Fixed(1),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                items(displayItems, key = { it.Id ?: it.Name ?: "" }) { item ->
                  val s = server ?: return@items
                  // 照片行：缩略图走照片端点，副标题换成相机 / 尺寸（年份对照片没意义）
                  val isPhotoRow = item.Type == "Photo"
                  EmbyCompactRow(
                    title = viewModel.displayTitle(item),
                    subtitle = if (isPhotoRow) photoSubtitle(item) else itemSubtitle(item),
                    imageUrl = if (isPhotoRow) {
                      viewModel.photoImageUrl(s, item, 240)
                    } else {
                      viewModel.imageUrl(s, item, "Primary", 240)
                    },
                    progress = playbackProgress(item),
                    isFavorite = item.UserData?.IsFavorite == true,
                    // 文件夹类型图标：与网格卡共用 isFolderLike 判定
                    isFolder = isFolderLike(item),
                    onClick = {
                      val photos = displayItems.filter { it.Type == "Photo" }
                      openItem(
                        item,
                        backStack,
                        s,
                        context,
                        photoQueue = photos,
                        photoIndex = photos.indexOfFirst { it.Id == item.Id }.coerceAtLeast(0),
                        photoParentId = libraryId,
                        collectionType = collectionType,
                        categoryName = category.name,
                        parentLibraryId = libraryId,
                        libraryRootTitle = chainRootTitle,
                        libraryRootId = chainRootId,
                        playbackLibraryId = visibleScopeLibraryId,
                      )
                    },
                    onLongClick = { offset ->
                      actionTarget = item
                      quickMergeCandidates = sameCodeMergeGroup(item)
                      quickMergePrimaryId = item.Id
                      menuAnchor = offset
                    },
                    onToggleFavorite = if (quickFavoriteEnabled) ({ toggleFavoriteQuick(item, s) }) else null,
                    modifier = Modifier.animateItem(),
                  )
                }
                }
              }

              // ── 网格 / 年份时间轴：都走同一个网格，时间轴只是多插了年份标题 ──
              // 滚动条走统一外壳（全局开关 + 出现时机 + 外观，见 ui/utils/SideScrollbar.kt）
              else -> LazyGridSideScrollbar(state = gridState) {
                LazyVerticalGrid(
                state = gridState,
                // 海报按用户选的每行个数（2~6）；横版 / 横幅样式本身更宽，
                // 仍按最小宽度自适应，避免被压得过小。
                columns =
                  if (cardStyle == EmbyCardStyle.POSTER) {
                    GridCells.Fixed(gridColumns.coerceIn(2, 6))
                  } else {
                    GridCells.Adaptive(minSize = cardStyle.width)
                  },
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
if (viewMode == EmbyLibraryViewMode.YEAR) {
       // 年份时间轴：按播出年份分组，新年份在前；没有年份的归到「年份未知」。
    // 标题用 stickyHeader —— 往下滚时它吸在网格顶部，
  // 随时告诉你「现在看的是哪一年」。这一点对「时间轴」这个视图模式是本质的：
       // 不吸顶的话它就和普通分组列表没区别了（清单 4.1）。
       // ⚠️ stickyHeader 里**不能**再写 `span` —— stickyHeader 本身就是整行占满的，
       // 给它 span 反而会报编译错。
  val grouped = displayItems
      .groupBy { it.ProductionYear ?: 0 }
   // 显式给出泛型参数：`compareByDescending { it }` 的 lambda 参数类型
           // 在这种链式上下文里推不出来，会报「缺少 operator 修饰符」
   .toSortedMap(compareByDescending<Int> { it })
   grouped.forEach { (year, group) ->
  stickyHeader(key = "year_header_$year") {
    EmbyYearHeader(
   year = if (year > 0) "$year" else "年份未知",
    count = group.size,
    modifier = Modifier.background(MaterialTheme.colorScheme.surface),
   )
   }
           items(group, key = { it.Id ?: it.Name ?: "" }) { item ->
        val s = server ?: return@items
 EmbyLibraryMediaCell(
        item = item,
      server = s,
      viewModel = viewModel,
      cardStyle = cardStyle,
          // 丝带判据：这一条在拉页时被标成了「中文字幕」
          chineseHit = item.Id?.let { chineseHits[it] },
          chineseRibbonEnabled = chineseRibbonVisible,
          folderCovers = folderCovers,
          folderRandomCover = folderRandomCover,
          folderCoverBatchReady = folderCoverBatchReady,
          folderCoverGen = folderCoverGen,
   onClick = {
            // 混合库照片档：队列取当前列表里的照片快照（点击时才算，不随重组白算）
            val photos = displayItems.filter { it.Type == "Photo" }
            openItem(
              item,
              backStack,
              s,
              context,
              photoQueue = photos,
              photoIndex = photos.indexOfFirst { it.Id == item.Id }.coerceAtLeast(0),
              photoParentId = libraryId,
              collectionType = collectionType,
              categoryName = category.name,
              parentLibraryId = libraryId,
              libraryRootTitle = chainRootTitle,
              libraryRootId = chainRootId,
              playbackLibraryId = visibleScopeLibraryId,
            )
          },
    onLongClick = { offset ->
  actionTarget = item
               quickMergeCandidates = sameCodeMergeGroup(item)
               quickMergePrimaryId = item.Id
               menuAnchor = offset
         },
          onToggleFavorite = if (quickFavoriteEnabled) ({ toggleFavoriteQuick(item, s) }) else null,
          titleMaxLines = titleLines,
          // 「剩余时长」角标只在「继续播放」分类里给（别的分类里是噪音）
          showRemaining = category == EmbyCategory.RESUMABLE,
          modifier = Modifier.animateItem(),
        )
    }
  }
      } else {
                  items(displayItems, key = { it.Id ?: it.Name ?: "" }) { item ->
                    val s = server ?: return@items
                    EmbyLibraryMediaCell(
                      item = item,
                      server = s,
                      viewModel = viewModel,
                      cardStyle = cardStyle,
                      // 丝带判据：这一条在拉页时被标成了「中文字幕」
                      chineseHit = item.Id?.let { chineseHits[it] },
                      chineseRibbonEnabled = chineseRibbonVisible,
                      folderCovers = folderCovers,
                      folderRandomCover = folderRandomCover,
                      folderCoverBatchReady = folderCoverBatchReady,
                      folderCoverGen = folderCoverGen,
                      onClick = {
                        // 混合库照片档：队列取当前列表里的照片快照（点击时才算，不随重组白算）
                        val photos = displayItems.filter { it.Type == "Photo" }
                        openItem(
                          item,
                          backStack,
                          s,
                          context,
                          photoQueue = photos,
                          photoIndex = photos.indexOfFirst { it.Id == item.Id }.coerceAtLeast(0),
                          photoParentId = libraryId,
                          collectionType = collectionType,
                          categoryName = category.name,
                          parentLibraryId = libraryId,
                          libraryRootTitle = chainRootTitle,
                          libraryRootId = chainRootId,
                          playbackLibraryId = visibleScopeLibraryId,
                        )
                      },
                      onLongClick = { offset ->
                        actionTarget = item
                        quickMergeCandidates = sameCodeMergeGroup(item)
                        quickMergePrimaryId = item.Id
                        menuAnchor = offset
                      },
                      onToggleFavorite = if (quickFavoriteEnabled) ({ toggleFavoriteQuick(item, s) }) else null,
                      titleMaxLines = titleLines,
                      // 「剩余时长」角标只在「继续播放」分类里给（别的分类里是噪音）
                      showRemaining = category == EmbyCategory.RESUMABLE,
                      modifier = Modifier.animateItem(),
                    )
                  }
                }
              }
              }
            }
          }
        }

        // ── 「正在打开」整页加载层（v172）──
        // 用 [BusyOverlay]（独立窗口）而不是页面内的 Box：随机播放按钮所在的工具栏、
        // 顶栏搜索框、以及宿主页面的底部页签都在内容区之外 —— 页面内的覆盖层盖不到
        // 它们，起播期间照样能点，会压出第二层播放页或者把本草稿直接切走。
        //
        // 撤层时机由 `randomLaunching` 的生命周期决定（见它上面的注释：等宿主 ON_STOP），
        // 所以这里只需要把「是否显示」交给它，不在本层自己做任何延时。
        BusyOverlay(visible = randomLaunching)
      }
    }

      // ── 「跳转到」目录导航 ──
      // 范式与网络位置那边一致（`NetworkBrowserScreen.PathNavigatorSheet`）。
      // 层级 = 祖先链（**库根在上**）+ 当前层（末尾、勾号）。顺序归一化在
      // `EmbyViewModel.loadItemAncestors`，这里直接铺，不要再倒序。
      // 所有分类档都会走到这里（判据见 [pathNavEnabled]）。
      if (showPathNavigator && pathNavEnabled && server != null) {
        EmbyPathNavigatorSheet(
          currentTitle = title,
          // 祖先链从上到下：最外层（可能是 Emby 顶层视图）→ 各级子目录。
          // 用 [pathLevels]（不是原始祖先链）：它可能补了一行虚拟库根，
          // 见那个 val 的说明 —— 缺库根那层的库就靠它把库名显示出来。
          ancestors = pathLevels,
          loading = ancestorsLoading,
          // ⭐ 库根那类行显示什么，由 `libraryRowNames` 一份结果说了算（见 Content()
          //    里 `resolveLibraryRowNames` 的说明）。这里传的是「行 Id → 名字」，
          //    抽屉按 Id 认行，不按位置 —— 链的形态（库根之上有没有顶层视图）不固定。
          //    再并上 [pathLevels] 补位出来的虚拟库根（见 [effectiveLibraryRowNames]）。
          libraryNames = effectiveLibraryRowNames,
          onDismiss = { showPathNavigator = false },
          // ⭐ 最外层那一行 = 「回首页」。
          //
          // 为什么不是压一层目录页：App 首页（媒体库入口列表）**不是导航栈里的一层**，
          // 它是 `MainScreen` 的固定根页（tab 0）。库页是从首页 push 上来的，
          // 所以「回首页」等价于「把导航栈弹空」。
          //
          // 也正因为如此，不能按普通目录压一层 `EmbyLibraryScreen` —— 压出来的页面
          // 会把 Emby 顶层视图当文件夹铺，看到的是它的直接子项，跟首页那张
          // 媒体库卡片列表不是一回事。
          onGoHome = {
            showPathNavigator = false
            // 先把栈底那页的目标 tab 记成「首页」：从收藏 / 历史 tab 进的库，
            // 弹栈回去时 `MainScreen` 的 selectedTab 是保留的，不指定就会落回原 tab。
            app.marlboroadvance.mpvex.ui.browser.MainScreen.requestTab(0)
            // ⚠️⚠️ **必须保留栈底那一项**（`MainScreen`，首页就在它的 tab 0 里）。
            // 导航栈是 `rememberNavBackStack(MainScreen)` 建起来的 —— 首页本身是栈底
            // 元素，不是「栈空」的状态。把栈清空等于导航栈没有任何 entry，
            // 界面会直接空白（而且没有任何页面能再 push 回来）。
            // 所以这里只清「栈底之上的所有层」，这正是「回到首页」的语义。
            if (backStack.size > 1) {
              // 一次性截断，不逐条 remove（同下：避免同一帧内多次改栈）
              backStack.subList(1, backStack.size).clear()
            }
          },
          onSelect = { target ->
            showPathNavigator = false
            val targetId = target.Id
            // 目标就是当前目录 ⇒ 什么都不做（已经在那一层了）
            if (targetId != null && targetId != libraryId) {
              // 目标是库根那类行时，名字用下拉里显示的那一个（`libraryRowNames`）；
              // 其余层走 `levelDisplayName` —— 不能直接用 `target.Name`：
              // 祖先链里的容器名不一定等于用户起的那个名字（见该函数注释）。
              // 直接把 `Name` 当成新页面的 title，跳过去之后顶栏就跟着一起错，
              // 而且那一页自己再也无从纠正 —— 它就是标题的唯一持有者。
              navigateToLibraryLevel(
                targetId = targetId,
                title =
                  effectiveLibraryRowNames[targetId]
                    ?: if (targetId == chainRootId) {
                      chainRootTitle.takeIf { it.isNotBlank() } ?: levelDisplayName(target)
                    } else {
                      levelDisplayName(target)
                    },
                collectionType = target.CollectionType,
                parentId = parentInChain(ancestors.orEmpty(), targetId)?.Id,
              )
            }
          },
        )
      }

      // ── 「内容更新时间」重排模糊遮罩（v350）──
      // 盖住「原顺序 → 跳到底部 → 重组 → 回顶」的中间态，落位后淡出。
      // 与随机抽卡 / 长按菜单同处 content 的 BoxScope，叠在网格之上但不盖顶栏。
      AnimatedVisibility(
        visible = showReorderScrim,
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(220)),
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
          scrimBackdrop?.let { image ->
            ComposeImage(
              bitmap = image,
              contentDescription = null,
              modifier = Modifier.fillMaxSize(),
              contentScale = ContentScale.Crop,
            )
          }
          Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
          Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            CircularProgressIndicator(color = Color.White)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              "正在整理内容更新时间…",
              style = MaterialTheme.typography.bodyMedium,
              color = Color.White,
            )
          }
        }
      }

      // ── 随机抽卡：全屏揭晓层（v194，v197 起支持多抽）──
      // 用 Dialog（而不是在本页里叠一层 Box）是为了天然盖住顶栏 / 工具行 / 网格，
      // 返回键也天然走 onDismiss。取数中 cards 为空，那一层自己播「准备中」的法阵。
      if (gachaOpen) {
        EmbyGachaDrawDialog(
          cards = gachaCards,
          rollId = gachaRollId,
          onPlay = { card -> playGachaCards(listOf(card)) },
          // 整批起播：第 1 张起播，其余按**揭晓顺序**排进播放队列（不打乱）。
          // ⚠️ 这是**替换**现有队列，不是追加 —— 所以按钮文案是「队列播放」不是「入队」。
          onPlayAll = { batch -> playGachaCards(batch) },
          // 单抽才排除「刚抽到的那一条」（重抽要真能换片）；多抽不排除 —— 那会把
          // 刚看见的第 1 张从下一批池子里无故拿掉，而多抽本来就有「跨批重复」的心理预期。
          onReroll = {
            rollGacha(excludeId = if (gachaCards.size == 1) gachaCards.first().item.Id else null)
          },
          // 关掉时把这一批存成「上一批」（v202）：否则这批卡关掉就再也找不回来。
          // 只存非空的 —— 取数失败 / 还在取数时关掉，不该用空列表顶掉上一批。
          onDismiss = {
            gachaOpen = false
            if (gachaCards.isNotEmpty()) {
              gachaPrevCards = gachaCards
              gachaPrevRollId = gachaRollId
              gachaPrevPlaybackLibraryId = gachaPlaybackLibraryId
            }
          },
          // 多抽点开某一张时才补简介：10 条详情 = 10 次 /Items，不该在揭晓前打。
          // 失败就返回原卡片（列表数据够画卡面），不让一次补详情把整个详情页顶掉。
          resolveDetail = { card ->
            val id = card.item.Id
            if (id == null) {
              card
            } else {
              val current = viewModel.currentServerOrAwait()
              if (current == null) {
                card
              } else {
                runCatching { viewModel.loadItemDetail(current, id) }
                  .getOrNull()
                  ?.let { card.copy(item = it) }
                  ?: card
              }
            }
          },
          // 揭晓动画形态：只有单抽会走横向卡带（多抽的乐趣在「一张张翻开」，
          // 塞进一个轮盘既看不清也失去批量感），所以这里只管把偏好传下去，
          // 「什么情况下用」由弹窗自己按 count 判。
          style = gachaStylePref,
          // 轮盘的陪跑卡：就是这一抽**没被选中**的那些池子条目。
          // 空列表时弹窗会自动退回经典翻牌。
          reelCards = gachaReelCards,
        )
      }

      // ── 长按操作框：文件夹走「扫描 / 刷新元数据」，媒体走完整的那一套 ──
      val target = actionTarget
      val targetServer = server
      if (target != null && targetServer != null) {
        // 锚定到长按的那一点：菜单从手指旁边展开
        Box(
          modifier = Modifier.offset {
            androidx.compose.ui.unit.IntOffset(
              menuAnchor.x.roundToInt(),
              menuAnchor.y.roundToInt(),
            )
          },
        ) {
        val targetId = target.Id
        val targetName = viewModel.displayTitle(target)
        if (isScannableFolder(target)) {
          EmbyItemActionsDialog(
            name = targetName,
            kindLabel = "文件夹",
            onDismissRequest = { actionTarget = null },
            onScan = {
              actionTarget = null
              runEmbyLibraryAction(
                context = context,
                scope = scope,
                server = targetServer,
                itemId = targetId,
                name = targetName,
                okMessage = "已通知服务器扫描「$targetName」，稍后下拉刷新查看新文件",
                action = { srv, id -> runCatching { viewModel.scanLibrary(srv, id) } },
              )
            },
            onRefreshMetadata = { replaceMetadata, replaceImages ->
              actionTarget = null
              runEmbyLibraryAction(
                context = context,
                scope = scope,
                server = targetServer,
                itemId = targetId,
                name = targetName,
                okMessage = "已通知服务器刷新「$targetName」的元数据，稍后下拉刷新查看",
                action = { srv, id ->
                  runCatching { viewModel.refreshLibraryMetadata(srv, id, replaceMetadata, replaceImages) }
                },
              )
            },
          )
        } else {
          EmbyMediaActionsDialog(
            server = targetServer,
            item = target,
            viewModel = viewModel,
            onDismissRequest = { actionTarget = null },
            onChanged = { updated ->
              val id = updated.Id
              if (id != null) {
                items = items.map { if (it.Id == id) updated else it }
                // 刮削回读带回的新条目也要写进缓存：从详情页返回 / 换筛选条件
                // 命中缓存时，卡片才不会又变回刮削前的片名和封面。
                EmbyLibraryCache.replaceItem(updated)
                // 演员分类的长按（收藏/取消收藏演员）改的是 actorItems 这份独立数据，
                // 不同步的话菜单关了红心不刷新
                if (actorItems.any { it.Id == id }) {
                  actorItems = actorItems.map { if (it.Id == id) updated else it }
                }
              }
            },
            onDeleted = { id ->
              items = items.filterNot { it.Id == id }
              EmbyLibraryCache.removeItem(id)
            },
            // 图片 / 元数据换过之后，列表里这条的 ImageTags 已经旧了，重拉一次才看得到新封面
            onImagesChanged = { scope.launch { load(reset = true) } },
            mergeGroupCount = quickMergeCandidates.size,
            onMergeSameCode = if (quickMergeCandidates.size >= 2) {
              { quickMergeOpen = true }
            } else {
              null
            },
            onAttachToMovie = if (canAttachAsExtra(target)) {
              {
                // 花絮来源**只有**当前长按项：同目录其它影片一概不预填。
                // 原因见 canAttachAsExtra 的说明 —— 按 ParentId 同目录搜集会把正片、
                // 无关影片一起塞进候选，用户勾错就把正常影片并进了多版本。
                // 需要把别处的内容也挂上来时，用下面的「搜索添加花絮」手动一个个加。
                // ⚠️ 这里必须用外层已捕获的 `target`，不能重新读 `actionTarget`：
                // 菜单项 onClick 会先 onDismissRequest()（把 actionTarget 置空）再回调，
                // 读 actionTarget 到执行时已是 null，等于点了没反应。
                attachExtras = listOf(target)
                attachQuery = ""
                attachResults = emptyList()
                attachSelectedMovie = null
                attachError = null
                attachExtraQuery = ""
                attachExtraResults = emptyList()
                attachExtraSearching = false
                attachSheetOpen = true
              }
            } else {
              null
            },
          )
        }
        } // 关闭锚定 Box（菜单跟着长按的那一点走）
      }

    // ── 媒体库长按「合并同番号」 ──
    // 选择抽屉只负责选条目 / 选推荐主项目；真正的合并仍走 SmartMergeDirectMergeDialog
    // 的二次确认与 SmartMergeManager 的快照 / MergeVersions / 验证。
    if (quickMergeOpen) {
      val currentServer = server
      if (currentServer != null) {
        EmbyQuickMergeSheet(
          items = quickMergeCandidates,
          serverId = currentServer.id,
          rules = smartMergeState.rules,
          imageUrl = { item -> viewModel.imageUrl(currentServer, item, "Primary", 240) },
          onDismiss = {
            quickMergeOpen = false
            quickMergeCandidates = emptyList()
          },
          initialPrimaryId = quickMergePrimaryId,
          onConfirm = { selected, primaryId ->
            quickMergeOpen = false
            val projected = selected.mapNotNull {
              SmartMergeMapper.from(it)?.copy(libraryId = libraryId)
            }
            val candidate = SmartMergeMatcher.candidateFromSelection(
              serverId = currentServer.id,
              items = projected,
              rules = smartMergeState.rules,
            )
            if (candidate == null) {
              Toast.makeText(
                context,
                "无法生成合并候选：条目缺少可识别番号",
                Toast.LENGTH_LONG,
              ).show()
            } else {
              quickMergeCandidate = candidate
              quickMergePrimaryId = primaryId
              quickMergeConfirmOpen = true
            }
          },
        )
      }
    }

    quickMergeCandidate?.let { candidate ->
      if (quickMergeConfirmOpen) {
        SmartMergeDirectMergeDialog(
          candidate = candidate,
          primaryId = quickMergePrimaryId,
          onDismiss = {
            quickMergeConfirmOpen = false
            quickMergeCandidate = null
          },
          onConfirm = {
            quickMergeConfirmOpen = false
            val currentServer = server
            if (currentServer == null) {
              Toast.makeText(context, "还没有连接 Emby 服务器", Toast.LENGTH_LONG).show()
              quickMergeCandidate = null
            } else {
              // 合并任务挂在 ViewModel 作用域：用户立刻返回上一页也不会把请求取消。
              viewModel.viewModelScope.launch {
                withContext(Dispatchers.IO) {
                  smartMergeManager.addManualCandidate(candidate)
                }
                val operation = smartMergeManager.mergeNow(
                  server = currentServer,
                  candidate = candidate,
                  selectedPrimaryId = quickMergePrimaryId,
                )
                if (operation == null) {
                  Toast.makeText(
                    context,
                    "合并失败，请在「智能媒体合并 → 历史」查看原因",
                    Toast.LENGTH_LONG,
                  ).show()
                } else {
                  applyQuickMergeResult(operation, quickMergePrimaryId)
                }
                quickMergeCandidate = null
                quickMergeCandidates = emptyList()
              }
            }
          },
        )
      }
    }

    // ── 花絮绑定到影片：搜索正片 → 选一部 → 两阶段绑定（合并 + 元数据回写）──
    if (attachSheetOpen) {
      val currentServer = server
      if (currentServer != null) {
        ExtraAttachSheet(
          extras = attachExtras,
          extraQuery = attachExtraQuery,
          extraResults = attachExtraResults,
          extraSearching = attachExtraSearching,
          query = attachQuery,
          results = attachResults,
          selectedMovie = attachSelectedMovie,
          loading = attachLoading,
          imageUrl = { item -> viewModel.imageUrl(currentServer, item, "Primary", 240) },
          onExtraQueryChange = { attachExtraQuery = it },
          onExtraSearch = {
            val term = attachExtraQuery.trim()
            if (term.isNotBlank()) {
              attachExtraSearching = true
              viewModel.viewModelScope.launch {
                val found = runCatching {
                  viewModel.search(
                    server = currentServer,
                    term = term,
                    itemTypes = listOf("Movie", "Video"),
                    limit = 40,
                  ).filter { canAttachAsExtra(it) && it.Id != null }
                }.getOrDefault(emptyList())
                attachExtraResults = found
                attachExtraSearching = false
              }
            }
          },
          onAddExtra = { item ->
            val id = item.Id
            if (id != null && attachExtras.none { it.Id == id }) {
              attachExtras = attachExtras + item
            }
          },
          onQueryChange = { attachQuery = it },
          onSearch = {
            val term = attachQuery.trim()
            if (term.isNotBlank()) {
              attachLoading = true
              attachError = null
              viewModel.viewModelScope.launch {
                val found = runCatching {
                  viewModel.search(
                    server = currentServer,
                    term = term,
                    itemTypes = listOf("Movie", "Video"),
                    limit = 40,
                  ).filter { canAttachAsExtra(it) && it.Id != null }
                }.getOrDefault(emptyList())
                attachResults = found
                attachLoading = false
                if (found.isEmpty()) attachError = "没有找到可绑定的正片（已是多版本的条目不能作为正片）"
              }
            }
          },
          onSelectMovie = { movie ->
            attachSelectedMovie = if (attachSelectedMovie?.Id == movie.Id) null else movie
            attachError = null
          },
          onDismiss = {
            attachSheetOpen = false
            attachExtras = emptyList()
            attachResults = emptyList()
            attachSelectedMovie = null
            attachError = null
            attachExtraQuery = ""
            attachExtraResults = emptyList()
            attachExtraSearching = false
          },
          onConfirm = { selectedExtras ->
            val movie = attachSelectedMovie
            val extraIds = selectedExtras.mapNotNull { it.Id }.distinct()
            if (movie?.Id == null || extraIds.isEmpty()) {
              attachError = "请先选一部正片并确认花絮"
            } else {
              attachSheetOpen = false
              attachLoading = true
              // 绑定任务挂 ViewModel 作用域：立刻返回也不会取消（与快速合并同一原则）
              viewModel.viewModelScope.launch {
                val operation = smartMergeManager.attachExtrasToMovie(
                  server = currentServer,
                  movieId = movie.Id!!,
                  extraIds = extraIds,
                )
                attachLoading = false
                if (operation == null) {
                  Toast.makeText(
                    context,
                    smartMergeManager.message.value ?: "绑定失败，请到「智能媒体合并 → 历史」查看原因",
                    Toast.LENGTH_LONG,
                  ).show()
                } else {
                  // 就地更新：正片卡片替换成合并结果，花絮卡片从列表移除。
                  // 这里关掉 applyQuickMergeResult 内部的「已合并」提示，避免和下面
                  // 「已绑定 N 个花絮」连弹两条 Toast。
                  applyQuickMergeResult(operation, movie.Id, showToast = false)
                  quickMergedOnce = true
                  val note = operation.metadataNote.orEmpty()
                  // Toast 宽度有限：长中文片名 + 技术原因很容易超出，被系统从尾部截断。
                  // 固定状态放最前、片名按显示宽度预裁；技术细节不塞进 Toast ——
                  // 它已经写进「智能媒体合并 → 历史」，这里只给一句可读的结果。
                  val incomplete = note.contains("未") || note.contains("失败")
                  Toast.makeText(
                    context,
                    if (incomplete) {
                      "已绑定 ${extraIds.size} 个花絮；部分信息未写入，详见合并历史"
                    } else {
                      "已绑定 ${extraIds.size} 个花絮到「${truncateForToast(movie.Name ?: "影片", maxUnits = 12)}」"
                    },
                    Toast.LENGTH_LONG,
                  ).show()
                }
                attachExtras = emptyList()
                attachResults = emptyList()
                attachSelectedMovie = null
                attachExtraQuery = ""
                attachExtraResults = emptyList()
                attachExtraSearching = false
              }
            }
          },
          errorMessage = attachError,
        )
      }
    }

    // ── 筛选面板（2026-10-09 改为「加号 + 复选对话框 + 圆角标签」版式）──
    // 版式：抽屉里每个「多选」类目一行 = 类目名 + 右侧 `+` 圆钮。
    // 点 `+` 弹一个复选框对话框（取消 / 确定），确定后把选中的项作为
    // **带叉号的圆角标签**追加到该类目下方；点标签上的叉即可单独移除。
    // 为什么改成这样：原先每个类目一个就地展开的下拉，12 个维度叠起来又长又乱，
    // 展开/收起还会引起「弹窗跳动」与「点选项没反应」等一串问题（见 2026-10-09 回退记录）。
    // 现在把「选什么」收进独立的对话框，抽屉只负责展示「已选了什么」，
    // 层次清楚、也不再有任何就地展开的重排。
    // 形态分工：
    // - 多选类目（类型 / 标签 / 年份 / 官方分级 / 评分）→ 加号 + 对话框 + 圆角标签
    // - 单选类目（播放状态 / 字幕）→ 保留下拉收缩框（语义上就是「从几项里挑一个」）
    // - 开关类（中文字幕 / 只看收藏）→ Switch
    // 已删除：演员 / 导演、工作室、清晰度、3D（用户要求去掉这些维度）。
    if (showFilterDialog) {
      // skipPartiallyExpanded：面板只有「展开 / 收起」两态，不允许停在半展开。
      // 抽屉里有「最低评分」这类输入框：外壳用 FormSheet，位置由布局连续求解
      // （见 ui/utils/FormSheet.kt），键盘弹起时不会吸附重排。
      FormSheet(onDismissRequest = { showFilterDialog = false }) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "筛选",
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.weight(1f),
            )
            // 恢复默认：清空全部草稿条件。注意**只改草稿**，要点「确定」才真的应用，
            // 这样用户在抽屉里点错了还能用「取消」整体撤销。
            // 演员 / 工作室 / 清晰度 / 3D 这几个维度 UI 入口已撤，但老偏好里可能还留着值，
            // 不一并清掉的话「恢复默认」之后列表仍被它们过滤着（用户会以为没恢复干净）。
            TextButton(onClick = {
              draftGenres = emptySet()
              draftTags = emptySet()
              draftYears = emptySet()
              draftRatings = emptySet()
              draftMinRating = null
              draftFavorite = false
              draftPlayed = null
              draftSubtitles = null
              draftChinese = false
              // 无草稿的隐藏维度直接清正式值（它们不参与抽屉的编辑/取消语义）；
              // 可见维度只改草稿，点「取消」仍能整体撤销。
              filterState.clearHidden()
            }) {
              Text("恢复默认")
            }
          }

          // 类型：多选（加号 → 复选对话框 → 圆角标签）
          FilterCategoryRow(
            label = "类型",
            allOptions = filterOptions.genres,
            selected = draftGenres,
            onConfirm = { picked -> draftGenres = picked },
            onRemove = { name -> draftGenres = draftGenres - name },
          )
          // 标签：多选
          FilterCategoryRow(
            label = "标签",
            allOptions = filterOptions.tags,
            selected = draftTags,
            onConfirm = { picked -> draftTags = picked },
            onRemove = { name -> draftTags = draftTags - name },
          )
          // 年份：多选（对外是字符串，切回 Int 再存）
          FilterCategoryRow(
            label = "年份",
            allOptions = filterOptions.years.map { it.toString() },
            selected = draftYears.map { it.toString() }.toSet(),
            onConfirm = { picked ->
              draftYears = picked.mapNotNull { it.toIntOrNull() }.toSet()
            },
            onRemove = { v ->
              v.toIntOrNull()?.let { draftYears = draftYears - it }
            },
          )
          // 官方分级：多选
          FilterCategoryRow(
            label = "官方分级",
            allOptions = filterOptions.officialRatings,
            selected = draftRatings,
            onConfirm = { picked -> draftRatings = picked },
            onRemove = { name -> draftRatings = draftRatings - name },
          )
          // 评分：单选语义，但沿用「加号 + 对话框」；确定后同样以圆角标签展示
          FilterCategoryRow(
            label = "评分",
            allOptions = RATING_OPTIONS.map { it.first }.filter { it != "不限" },
            selected = RATING_OPTIONS.firstOrNull { it.second == draftMinRating }
              ?.let { setOf(it.first) } ?: emptySet(),
            onConfirm = { picked ->
              // 单选：取最后一个（对话框内是单选行为，picked 至多一个）
              draftMinRating = picked.lastOrNull()?.let { v ->
                RATING_OPTIONS.firstOrNull { it.first == v }?.second
              }
            },
            onRemove = { draftMinRating = null },
          )

          // 播放状态：单选，再点一次已选的那项就取消（保留下拉收缩框）
          FilterDropdown(
            label = "播放状态",
            options = listOf("已看", "未看"),
            selectedNames = when (draftPlayed) {
              true -> setOf("已看")
              false -> setOf("未看")
              null -> emptySet()
            },
            onToggle = { v ->
              val target = v == "已看"
              draftPlayed = if (draftPlayed == target) null else target
            },
            onClear = { draftPlayed = null },
          )
          // 字幕：单选（保留下拉收缩框）
          FilterDropdown(
            label = "字幕",
            options = listOf("有字幕", "无字幕"),
            selectedNames = when (draftSubtitles) {
              true -> setOf("有字幕")
              false -> setOf("无字幕")
              null -> emptySet()
            },
            onToggle = { v ->
              val target = v == "有字幕"
              draftSubtitles = if (draftSubtitles == target) null else target
            },
            onClear = { draftSubtitles = null },
          )

          // 中文字幕：按路径标记做客户端匹配（Emby 服务端没有这类筛选）。
          // 打开后会把整个库逐页扫一遍（服务端筛不了，只能拉全再筛），
          // 标记列表可编辑，规则见 [ChineseSubtitleMarks]。
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "中文字幕（按路径标记）",
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                text = "匹配 ${chineseMarks.markers.size} 个标记：" +
                  chineseMarks.markers.take(6).joinToString(" / ") + " …",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = draftChinese,
              onCheckedChange = { draftChinese = it },
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "匹配范围：" +
                if (chineseMarks.matchWholePath) "整条路径（含目录名）" else "仅文件名",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { showMarksEditor = true }) {
              Text("编辑标记")
            }
          }

          // 只看收藏：打开 = 只在收藏里套用上面的筛选；关掉 = 不限（不是「只看未收藏」）
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "只看收藏",
              style = MaterialTheme.typography.titleSmall,
              modifier = Modifier.weight(1f),
            )
            Switch(
              checked = draftFavorite,
              onCheckedChange = { draftFavorite = it },
            )
          }

          // ── 底部动作条：草稿在这里一次性提交 ──
          // 用户要求「改完点确定才筛」，所以抽屉里任何勾选都不立刻生效。
          // 「确定」把草稿灌回正式状态 + 落盘 + 重载（条件没变就不重拉）；
          // 「取消」直接关抽屉，草稿随下次打开时的重新快照丢弃。
          Spacer(modifier = Modifier.height(4.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { showFilterDialog = false },
              modifier = Modifier.weight(1f),
            ) {
              Text("取消")
            }
            Button(
              onClick = {
                val genres = draftGenres
                val tags = draftTags
                val years = draftYears
                val ratings = draftRatings
                val played = draftPlayed
                val subs = draftSubtitles
                val chinese = draftChinese
                val minR = draftMinRating
                val fav = draftFavorite
                val changed = filterState.applyDraft(
                  genres = genres,
                  tags = tags,
                  years = years,
                  officialRatings = ratings,
                  isPlayed = played,
                  hasSubtitles = subs,
                  chineseSubsOnly = chinese,
                  minRating = minR,
                  favoriteOnly = fav,
                )
                persistFilter()
                showFilterDialog = false
                // 条件真的变了才重新加载；否则只是关了抽屉，不白跑一次请求
                if (changed) scope.launch { load(reset = true) }
              },
              modifier = Modifier.weight(1f),
            ) {
              Text("确定")
            }
          }
        }
      }
    }


    // 视图设置：**排布方式** + 卡片样式 + 每行个数 + 标题行数。
    // 设计约束（重做过一版）：**一屏放下、不滚动**。上一版每一项都铺成一整行
    // 带单选钮的列表，四个分区叠下来超出屏幕、必须滚动，既显得笨重又把
    // 「随手调一下」这件事变得很沉。现在改成：
    // - 排布方式 / 卡片样式用 `FilterChip` 横排 —— 一眼看全所有选项，点一下即生效；
    // - 两个 `− N +` 数字调节器收进 `Row`，各占一半宽，不再各占一整行；
    // - 不写长说明（说明挪进选项文案本身，比如「年份」）。
    // 即选即存（没有「确定」按钮），所以底部只留一个「完成」。
    if (showStyleDialog) {
      AlertDialog(
        onDismissRequest = { showStyleDialog = false },
        title = { Text("视图") },
        text = {
          Column(modifier = Modifier.fillMaxWidth()) {
            // ── 排布方式 ──
            SectionLabel("排布方式")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              EmbyLibraryViewMode.entries.forEach { mode ->
                FilterChip(
                  selected = mode == viewMode,
                  onClick = { browserPreferences.embyLibraryViewMode.set(mode.key) },
                  label = { Text(mode.label) },
                  // 不放对勾：勾选时左侧多出图标会让 chip 宽度跳动，一排跟着抖。
                  // 选中只看底色（用户原话：「开启了之后多个√ 尺寸会变化」）。
                )
              }
            }

            // 紧凑列表没有「卡片」这个概念：样式 / 列数 / 标题行数全都不适用，
            // 下面三块整体收掉，弹窗也顺势变矮。
            if (viewMode != EmbyLibraryViewMode.COMPACT) {
              Spacer(modifier = Modifier.height(16.dp))
              SectionLabel("卡片样式")
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EmbyCardStyle.entries.forEach { style ->
                  FilterChip(
                    selected = style == cardStyle,
                    onClick = { browserPreferences.embyLibraryCardStyle.set(style.name) },
                    label = { Text(style.label) },
                    // 同上：不加对勾，避免宽度跳动
                  )
                }
              }

              Spacer(modifier = Modifier.height(16.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // 列数只对「海报」生效：背景图 / 横幅是宽图，列数由自身最小宽度
                // 自适应决定，硬塞进固定列数会被压得又窄又小。
                if (cardStyle == EmbyCardStyle.POSTER) {
                  CompactStepper(
                    label = "每行个数",
                    value = gridColumns.coerceIn(2, 6),
                    min = 2,
                    max = 6,
                    onChange = { browserPreferences.embyLibraryGridColumns.set(it) },
                    modifier = Modifier.weight(1f),
                  )
                }
                CompactStepper(
                  label = "标题行数",
                  value = titleLines.coerceIn(1, 2),
                  min = 1,
                  max = 2,
                  onChange = { browserPreferences.embyLibraryTitleLines.set(it) },
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        },
        confirmButton = {
          TextButton(onClick = { showStyleDialog = false }) {
            Text("完成")
          }
        },
      )
    }

    // 中文字幕标记编辑器：改完写回偏好 → cacheKey 变化 → 自动重新扫描一遍。
    // 之所以要给用户开口子：库里出现新的标记写法（比如新资源组用 `[CM]`）时，
    // 不该为了加一个字符串重新发版。
    if (showMarksEditor) {
      // 草稿放在弹窗外层：确认按钮要读到它，放在 text 里就出了作用域
      var marksDraft by remember(chineseMarksRaw) {
        mutableStateOf(chineseMarks.markers.joinToString("\n"))
      }
      var wholePathDraft by remember(chineseMarksRaw) {
        mutableStateOf(chineseMarks.matchWholePath)
      }
      AlertDialog(
        onDismissRequest = { showMarksEditor = false },
        title = { Text("中文字幕标记") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "一行一个（逗号 / 空格分隔也行）。汉字标记按整词或子串匹配；" +
                "其余标记两侧都要求边界，所以 -C 不会命中 -CD / -CH / -CM。",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
              value = marksDraft,
              onValueChange = { marksDraft = it },
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 220.dp),
              textStyle = MaterialTheme.typography.bodySmall,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = "匹配整条路径（关掉只匹配文件名）",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              Switch(checked = wholePathDraft, onCheckedChange = { wholePathDraft = it })
            }
            Text(
              text = "生效 ${ChineseSubtitleMarks.parse(marksDraft, wholePathDraft).markers.size} 个标记",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        confirmButton = {
          TextButton(onClick = {
            val marks = ChineseSubtitleMarks.parse(marksDraft, wholePathDraft)
            browserPreferences.embyChineseSubtitleMarks.set(marks.toJson())
            showMarksEditor = false
          }) {
            Text("保存并重扫")
          }
        },
        dismissButton = {
          Row {
            TextButton(onClick = {
              marksDraft = ChineseSubtitleMarks.DEFAULT_MARKERS.joinToString("\n")
              wholePathDraft = true
            }) {
              Text("恢复默认")
            }
            TextButton(onClick = { showMarksEditor = false }) {
              Text("取消")
            }
          }
        },
      )
    }
  }
}

/**
 * 媒体库网格里的单张媒体卡。
 *
 * 抽成独立函数是为了让「网格」与「年份时间轴」共用同一份渲染逻辑 ——
 * 时间轴相对网格只多了年份组标题，卡片本身完全一样。
 */
@Composable
private fun EmbyLibraryMediaCell(
  item: EmbyItem,
  server: EmbyServer,
  viewModel: EmbyViewModel,
  cardStyle: EmbyCardStyle,
  /**
   * 这一条命中的「中文字幕」标记；null = 未命中（左上角不打丝带）。
   *
   * 数据来自 [annotateChineseSubtitles] 在拉页时算出的 `chineseHits`，
   * 与「只显示中文字幕」筛选共用同一份 —— 两处判定不会出现不一致。
   */
  chineseHit: ChineseSubtitleHit?,
  /**
   * 这一页允不允许画「中文字幕」丝带（设置里的媒体库范围）。
   *
   * 与 [chineseHit] 分工：命中判"这条有没有中字"，本参数判"这个库要不要标"。
   * 分开传是为了不让设置影响「只看中文字幕」筛选 —— 筛选是功能，丝带只是展示。
   */
  chineseRibbonEnabled: Boolean,
  folderCovers: MutableMap<String, List<String>>,
  /** 文件夹宫格封面是否随机合成：影响取图顺序，也参与缓存键 */
  folderRandomCover: Boolean,
  /** 这一屏的「批量取封面」是否已经出结果；false 时先别自己发请求，免得和批量重复拉一遍 */
  folderCoverBatchReady: Boolean,
  /**
   * 「封面代数」：下拉刷新时 +1，进 [LaunchedEffect] 的 key。
   *
   * 它保证**走单文件夹兜底**的那些文件夹（批量覆盖不到的，比如合集）也跟着重取 ——
   * 否则刷新只有批量覆盖到的那批会换图，兜底那批永远不变（「刷新换图失效」）。
   */
  folderCoverGen: Int,
  onClick: () -> Unit,
  onLongClick: ((androidx.compose.ui.geometry.Offset) -> Unit)?,
  onToggleFavorite: (() -> Unit)?,
  titleMaxLines: Int = 1,
  /**
   * 是否在卡片左下角显示「剩余 xx分xx秒」。
   *
   * 只有「继续播放」分类传 true：那一档里每一条都是续播中的，剩余时长才是有用信息。
   * 放到其它分类（全部 / 合集 / 收藏）就是噪音 —— 用户明确要求「只在该类目显示」。
   * 演员条目的「N 部」角标与它无关，不受这个开关影响。
   */
  showRemaining: Boolean = false,
  /** 列表 item 传进来的修饰符（`Modifier.animateItem()`），挂在卡片根节点上做重排位移 */
  modifier: Modifier = Modifier,
) {
  // 混合库照片档：照片与视频是两套卡片（无进度 / 无收藏角标 / 瀑布流高度 /
  // 副标题是相机型号而不是年份），在这里就分道 —— 把照片塞进视频卡里，
  // 版式和信息都是错的。照片模式下服务端只会回 Photo，所以这条分支对纯视频列表零影响。
  if (item.Type == "Photo") {
    EmbyPhotoCard(
      item = item,
      displayUrl = viewModel.photoImageUrl(server, item),
      // 原格式（可能是 HEIC/AVIF）解不动时，退回服务端 format=jpg 转码
      fallbackUrl = viewModel.photoImageUrl(server, item, format = "jpg"),
      onClick = onClick,
      modifier = modifier.fillMaxWidth(),
    )
    return
  }
  val itemId = item.Id
  // 文件夹 / 合集这类容器条目自身没有封面图，改用内部视频的缩略图拼宫格。
  // ⚠️ 判定与「批量预取」共用 needsFolderMosaic()，**不要**在这里加
  //    「服务端给了借来的预览图就不拼」之类的豁免 —— 那个豁免会让被借图的
  //    视频文件夹只剩一宫格（真机现象），详见该函数的 KDoc。
  val needsMosaic = needsFolderMosaic(item)
  val folderCover: List<String>? = if (needsMosaic && itemId != null) {
    // 缓存键带上「随机 / 固定」：来回切开关时两种结果各存一份，不会互相串图。
    val coverKey = folderCoverKey(itemId, folderRandomCover)
    LaunchedEffect(coverKey, server.id, folderCoverBatchReady, folderCoverGen) {
      // 「要不要取」交给缓存按**代数**判断：同代里已有值 ⇒ beginLoad 返回 false
      //（滚动、重组的重复进入都不会重复请求）；换代后（下拉刷新）⇒ 返回 true，
      // 于是连**批量没覆盖到**的那批也会重取。
      // 批量那一步同理：`folderCoverBatchReady` 为 false 时先等它，免得「批量 + 逐个」双份请求。
      // ⚠️ 这里**不再**判断 `cached == null`：刷新时旧封面就在缓存里、而那正是要继续显示的一张，
      //    若因「已经有了」跳过重取，刷新换图就永远不会发生。
      if (folderCoverBatchReady && EmbyFolderCoverCache.beginLoad(coverKey, folderCoverGen)) {
        loadAndStoreFolderCover(viewModel, server, itemId, folderRandomCover, folderCoverGen, folderCovers)
      }
    }
    // 显示这份映射里的当前值：刷新时是旧封面（不清），新封面回来按同键覆盖后自动换新。
    folderCovers[coverKey]
  } else {
    null
  }

  // 文件夹类型图标：与宫格封面 / 「点进去还是播放」共用 isFolderLike 这一个判定，
  // 避免卡片与批量逻辑各写一份、改一处漏一处（见 needsFolderMosaic 的 KDoc）。
  val folderLike = isFolderLike(item)
  EmbyMediaCard(
    title = viewModel.displayTitle(item),
    subtitle = itemSubtitle(item),
    imageUrl = viewModel.imageUrl(server, item, imageTypeFor(cardStyle), 480),
    fallbackImageUrl = viewModel.imageUrl(server, item, "Primary", 480),
    mosaicUrls = folderCover,
    // 左下角角标：演员是「作品数」（跟分类无关，一直显示）；
    // 「剩余时长」**只在「继续播放」分类里给**（别的分类里它只是噪音）。
    badgeText = item.ChildCount?.takeIf { item.Type == "Person" && it > 0 }?.toString()
      ?: remainingLabel(item).takeIf { showRemaining },
    progress = playbackProgress(item),
    isFavorite = item.UserData?.IsFavorite == true,
    onClick = onClick,
    style = cardStyle,
    fillWidth = cardStyle == EmbyCardStyle.POSTER,
    onLongClick = onLongClick,
    onToggleFavorite = onToggleFavorite,
    titleMaxLines = titleMaxLines,
    isFolder = folderLike,
    // 左上角「中文字幕」丝带：判定结果由数据层传进来，卡片只负责画。
    // ⚠️ 容器（文件夹 / 合集）不打：一个目录里可能中字与非中字混装，
    //    在目录卡上标「中文字幕」是误导 —— 这一层的结论要等点进去才成立。
    // ⚠️ 还要过一道「这个库要不要标」的闸（[chineseRibbonEnabled]）：设置里可以把
    //    丝带收窄到指定媒体库，但那只影响展示，不影响「只看中文字幕」筛选。
    chineseSubtitle = chineseHit != null && !folderLike && chineseRibbonEnabled,
    modifier = modifier,
  )
}

/**
 * 工具行图标按钮，**支持长按**。
 *
 * 为什么不用 `IconButton`：它只有 `onClick`，接不了长按；而「单击 = 下钻随机 /
 * 长按 = 不下钻」这组语义必须落在同一个图标上（否则工具行要多排一个按钮、
 * 一排图标也更挤）。自铺 40dp 圆形触控区 + `combinedClickable`。
 *
 * v259 把整排工具从 48dp 收到 40dp：搜索态下顶栏下面要叠「工具行 + 联想 + 类型筛选」
 * 三条，7 个 48dp 按钮把数量文字挤到省略号，行高也多吃 8dp。40dp + 4dp 间距
 * 仍在可靠点击下限之上（相邻按钮间还有间隙可借），但一排放得下、数量文字不再被顶掉。
 * 旁边的筛选 / 图片随机 / 视图 / 排序已同步收到同一规格，不会高低不齐。
 */
@Composable
private fun ToolbarIconAction(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  onLongClick: (() -> Unit)? = null,
) {
  Box(
    modifier = Modifier
      .size(40.dp)
      .clip(CircleShape)
      .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    contentAlignment = Alignment.Center,
  ) {
    Icon(imageVector = icon, contentDescription = contentDescription, modifier = Modifier.size(20.dp))
  }
}

/**
 * 紧凑列表的一行。
 *
 * 左侧一块 3:4 小海报（进度条贴在它底部），右侧片名 / 副标题，最右是心形快捷收藏。
 * 不放封面宫格、作品数角标这类装饰 —— 这一档的诉求就是「一屏扫到尽可能多条」。
 */
@Composable
private fun EmbyCompactRow(
  title: String,
  subtitle: String?,
  imageUrl: String?,
  progress: Float?,
  isFavorite: Boolean,
  onClick: () -> Unit,
  onLongClick: ((androidx.compose.ui.geometry.Offset) -> Unit)?,
  onToggleFavorite: (() -> Unit)?,
  /** 是否为文件夹类条目：true 时在小海报左下角显示文件夹图标（与网格卡同一约定） */
  isFolder: Boolean = false,
  /** 列表 item 传进来的修饰符（`Modifier.animateItem()`），挂在根 Row 上做重排位移 */
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .background(MaterialTheme.colorScheme.surfaceContainerHigh)
      .combinedClickable(
        onClick = onClick,
        // 紧凑行拿不到手指坐标（combinedClickable 不回传），长按菜单就锚在左上角。
        // 这一档本来就是「快速扫列表」的用法，菜单落哪里不影响可用性。
        onLongClick = { onLongClick?.invoke(androidx.compose.ui.geometry.Offset.Zero) },
      )
      .padding(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .width(52.dp)
        .aspectRatio(3f / 4f)
        .clip(RoundedCornerShape(6.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
      EmbyImage(
        url = imageUrl,
        contentDescription = title,
        modifier = Modifier.fillMaxSize(),
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
      )
      // 文件夹类型图标：与网格卡同一套底色与位置（左下角、让开底部进度条）。
      // 紧凑行的小海报只有 52dp 宽，图标相应缩到 10dp，但仍能一眼分出「进入 / 播放」。
      if (isFolder) {
        Surface(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(start = 3.dp, bottom = 6.dp),
          shape = RoundedCornerShape(4.dp),
          color = MEDIA_BADGE_BG,
        ) {
          Icon(
            imageVector = Icons.Default.Folder,
            contentDescription = "文件夹",
            tint = if (LocalEmbyAppearance.current.folderIconBlue) {
              FOLDER_ICON_BLUE
            } else {
              Color.White
            },
            modifier = Modifier
              .padding(horizontal = 2.dp, vertical = 2.dp)
              .size(10.dp),
          )
        }
      }
      if (progress != null && progress > 0f) {
        EmbyProgressBar(
          progress = progress,
          modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .height(3.dp),
        )
      }
    }
    Spacer(modifier = Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    val onFav = onToggleFavorite
    if (onFav != null) {
      IconButton(onClick = onFav) {
        Icon(
          imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
          contentDescription = if (isFavorite) "取消收藏" else "收藏",
          tint = if (isFavorite) {
            MaterialTheme.colorScheme.primary
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
          modifier = Modifier.size(20.dp),
        )
      }
    } else if (isFavorite) {
      // 快捷收藏关闭：退回只读角标，只在已收藏时露一颗实心红心，不占可点区域
      Icon(
        imageVector = Icons.Default.Favorite,
        contentDescription = "已收藏",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier
          .padding(horizontal = 8.dp)
          .size(20.dp),
      )
    }
  }
}

/**
 * 年份时间轴的组标题：**吸顶**（清单 4.1）。
 *
 * 原来它是一个普通 `item(span = 整行)`，会随网格一起滚走 ——
 * 那就只是「按年份分了段的列表」，看不出「时间轴」的意思。
 * 改成 `stickyHeader` 之后，往下滚时年份一直挂在网格顶部。
 *
 * @param modifier 外部传入背景色：吸顶元素**必须有不透明背景**，
 *   否则下层卡片会透上来，看着像重影。
 */
@Composable
private fun EmbyYearHeader(
  year: String,
  count: Int,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
   .fillMaxWidth()
      .padding(top = 8.dp, bottom = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = year,
      style = MaterialTheme.typography.titleMedium,
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
  text = "$count 项",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/**
 * 搜索联想：输入框下方浮出一张圆角建议卡，一行一个候选词，点一下直接填进输入框。
 *
 * ## 高度为什么要「封顶 + 可收起」
 * 联想只是**顺手补全的参考**，真正的主角是下面的搜索结果。早先这张卡会随候选条数
 * 长到五行（≈220dp），键盘一弹，下面 `weight(1f)` 的结果网格只剩一条缝。
 * 所以这里改三件事：
 *  1. **高度封顶**：展开时最多三行出头（[SUGGEST_LIST_MAX_HEIGHT]），更多候选在卡片
 *     内部滚动 —— 是「随内容长、但长到上限就停」的弹性，不是写死一个固定高度；
 *  2. **可收起**：点标题行即可整卡收起（只留一行），收起状态记在偏好里，
 *     不需要联想的用户收一次就一直是收起的；
 *  3. **也会自己收**：打字结束（键盘收起）或用户开始滚动结果时自动收起、把空间让给结果，
 *     回去改词（键盘弹起）又自动展开。判据见调用点，这里只管显示。
 *
 * 仍不用覆盖式下拉菜单：结果网格就在下面，盖住它会让人没法边看边改词。
 */
@Composable
private fun EmbySearchSuggestionRow(
  suggestions: List<String>,
  query: String,
  collapsed: Boolean,
  onToggleCollapsed: () -> Unit,
  onPick: (String) -> Unit,
) {
  if (suggestions.isEmpty()) return
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(MaterialTheme.colorScheme.surfaceVariant),
  ) {
    // ── 标题行：整行可点，用来收起 / 展开 ──
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable { onToggleCollapsed() }
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "联想词",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.width(6.dp))
      Text(
        text = "共 ${suggestions.size} 条",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.weight(1f))
      if (collapsed) {
        Text(
          text = "展开",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(2.dp))
      }
      Icon(
        imageVector = if (collapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
        contentDescription = if (collapsed) "展开联想词" else "收起联想词",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
    }

    if (!collapsed) {
      Column(
        // 封顶三行出头：再多就在这张卡里滚动，不去挤下面的结果网格
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = SUGGEST_LIST_MAX_HEIGHT)
          .verticalScroll(rememberScrollState()),
      ) {
        suggestions.forEachIndexed { index, keyword ->
          if (index > 0) {
            HorizontalDivider(
              modifier = Modifier.padding(start = 36.dp),
              thickness = 0.5.dp,
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            )
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onPick(keyword) }
              .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.Search,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = highlightMatch(keyword, query),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }
  }
}

/** 联想列表展开时的最大高度：约三行半（每行 ≈41dp + 分隔线），再多就在卡内滚动 */
private val SUGGEST_LIST_MAX_HEIGHT = 144.dp

/**
 * 「视图」弹窗里的分区小标题。
 *
 * 弹窗要挤在一屏内，标题不能像正文那样占一整行，所以用 `labelLarge` + 主题色的
 * 克制样式，只起到「下面这排属于哪一项」的提示作用。
 */
@Composable
private fun SectionLabel(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(bottom = 6.dp),
  )
}

/**
 * 「视图」弹窗里的紧凑数字调节器：`标签` 在上，`− N +` 在下。
 *
 * 为什么不复用上一版的写法（标签占一整行、加减键各一个 `IconButton`）：
 * 那样一个调节器就要占掉整整一行，四个分区叠起来必然超屏、只能滚动。
 * 这里把加减键缩成 32dp 的小按钮，两个调节器并排放进同一个 `Row`，高度减半。
 *
 * 与旧版一致：**钳到边界时对应按钮自动禁用**（`enabled = value > min / < max`），
 * 让人一眼看出已经到头了，点了不会没反应。
 */
@Composable
private fun CompactStepper(
  label: String,
  value: Int,
  min: Int,
  max: Int,
  onChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        IconButton(
          onClick = { onChange((value - 1).coerceAtLeast(min)) },
          enabled = value > min,
          modifier = Modifier.size(36.dp),
        ) {
          Icon(Icons.Default.Remove, contentDescription = "减少$label", modifier = Modifier.size(18.dp))
        }
        Text(
          text = value.toString(),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        IconButton(
          onClick = { onChange((value + 1).coerceAtMost(max)) },
          enabled = value < max,
          modifier = Modifier.size(36.dp),
        ) {
          Icon(Icons.Default.Add, contentDescription = "增加$label", modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}

/** 把 [query] 在 [text] 里命中的那一段加粗，其余保持常规字重 —— 便于一眼对上是哪几个字匹配上的。 */
private fun highlightMatch(text: String, query: String): AnnotatedString {
  val q = query.trim()
  if (q.isEmpty()) return AnnotatedString(text)
  val start = text.indexOf(q, ignoreCase = true)
  if (start < 0) return AnnotatedString(text)
  val end = start + q.length
  return buildAnnotatedString {
    append(text.substring(0, start))
    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(text.substring(start, end)) }
    append(text.substring(end))
  }
}

/** 不同卡片样式使用的图片类型：横版样式优先用背景图，海报用主封面 */
private fun imageTypeFor(style: EmbyCardStyle): String =
  if (style == EmbyCardStyle.POSTER) "Primary" else "Backdrop"

/**
 * 媒体库的**视图模式**。与 [EmbyCardStyle]（卡片长什么样）是两个正交的轴：
 * 这个决定「怎么排」，那个决定「每张卡长什么样」。
 *
 * - [GRID]：网格（一行 2~6 个，样式可选海报 / 背景图 / 横幅）—— 默认
 * - [COMPACT]：紧凑列表，一行一条，左侧小图 + 标题 / 副标题，信息密度最高
 * - [YEAR]：年份时间轴，按播出年份分组的网格，找老片快
 */
private enum class EmbyLibraryViewMode {
  GRID,
  COMPACT,
  YEAR,
  ;

  /** 持久化键（英文），**不要改** —— 改了老用户的视图偏好会失效 */
  val key: String
    get() =
      when (this) {
        GRID -> "Grid"
        COMPACT -> "Compact"
        YEAR -> "Year"
      }

  val label: String
    get() =
      when (this) {
        GRID -> "网格"
        COMPACT -> "紧凑列表"
        // ⚠️ 必须是短词：这一行三个 chip 并排，`年份时间轴` 五个字挤不下会折成两行，
        // 三个 chip 高度不齐、看着很割裂。含义靠 `key` / 枚举名与分组标题保留。
        YEAR -> "年份"
      }

  companion object {
    fun fromKey(raw: String?): EmbyLibraryViewMode =
      entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: GRID
  }
}

/**
 * 库内分类筛选。
 *
 * @param itemTypes 传给 Emby 的 IncludeItemTypes
 * @param filters 传给 Emby 的 Filters
 */
private enum class EmbyCategory(
  val label: String,
  val itemTypes: List<String>?,
  val filters: List<String>?,
) {
  ALL("全部", null, null),
  RESUMABLE("继续播放", null, listOf("IsResumable")),
  BOXSET("合集", listOf("BoxSet"), null),
  FAVORITE("收藏", null, listOf("IsFavorite")),
  /**
   * 文件夹。
   *
   * ⚠️ 必须带上 `PhotoAlbum`：Emby 把**相册**也当成一种容器条目（`Type=PhotoAlbum`），
   * 而它不在 `Folder/CollectionFolder/UserView` 里。线上库 1133915（家庭视频）：
   * 顶层 87 个「文件夹」= 84 个 PhotoAlbum + 3 个普通 Folder ——
   * 不带 PhotoAlbum 时这一档只显示 3 项，与 Web 端（87）严重不符。
   * 加进白名单后服务端返回 87，与 Web 一致（`IncludeItemTypes` 传的就是这四个）。
   */
  FOLDER("文件夹", listOf("Folder", "CollectionFolder", "UserView", "PhotoAlbum"), null),
  /**
   * 演员：不是媒体条目，是**本库出现过的演员**。
   * 走 /Persons 端点单独拉（见 loadActors），不进媒体那套分页 / 筛选 / 扫描。
   */
  ACTOR("演员", null, null),
}

@Composable
private fun CategoryChips(
  selected: EmbyCategory,
  onSelect: (EmbyCategory) -> Unit,
  /** 「只看未看」快捷 chip 是否打开 */
  unwatchedOnly: Boolean = false,
  onToggleUnwatched: (() -> Unit)? = null,
) {
  androidx.compose.foundation.lazy.LazyRow(
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(EmbyCategory.entries.size) { index ->
      val category = EmbyCategory.entries[index]
      FilterChip(
        selected = category == selected,
        onClick = { onSelect(category) },
        label = { Text(category.label) },
      )
    }
    // 「只看未看」：与分类并列的快捷开关 —— 分类管「看哪个来源」，
    // 它管「看没看过」，两个轴独立，所以并排放而不是塞进分类里。
    if (onToggleUnwatched != null) {
      item(key = "unwatched_only") {
        FilterChip(
          selected = unwatchedOnly,
          onClick = onToggleUnwatched,
          label = { Text("只看未看") },
          // 同一排的分类 chip 本来就没有对勾（见上面 EmbyCategory 那组），
          // 这里跟着统一：选中只看底色，宽度恒定。
        )
      }
    }
  }
}

/**
 * 过滤「幽灵条目」：服务端混进列表、但本质上不是媒体的条目。
 *
 * 判据刻意只取几条很保守的特征，正常媒体（Id 是数字 / GUID、名字是片名）不会被误伤：
 *
 * - Id 里带 `://`（Emby 的条目 Id 永远不含这个）——
 *   扫描时把文件内容当成条目名的产物，比如名字就叫 `http:`（URL 的 scheme 那截）；
 * - 名字 / Id 里出现 JSON 的 `"键":` 片段 —— 元数据文件里是一段 JSON 时，
 *   Emby 会把其中一节解析成「条目」，名字长成 `frames":2670` 这样；
 * - 名字以 `{` / `[` 开头（整段 JSON 被当成名字）。
 *
 * ⚠️ **不要**因为「库里有 strm 指向远程 ISO」就把URL 型条目放进来 ——
 * 那两件事没有因果关系。曾把它们保留并接上 ISO 播放，是把两个不相干的现象
 * 硬连成一块（详见 `MEMORY.md` 的 ISO 章节）。ISO 播放只走「正常条目」那条路。
 */
private val JSON_FRAGMENT = Regex("\"[A-Za-z_][A-Za-z0-9_]*\"\\s*:")

private fun isGhostItem(item: EmbyItem): Boolean {
  if (item.Id?.contains("://") == true) return true
  val name = item.Name?.trim().orEmpty()
  if (name.equals("http:", ignoreCase = true) || name.equals("https:", ignoreCase = true)) return true
  if (JSON_FRAGMENT.containsMatchIn(name)) return true
  if (item.Id?.let { JSON_FRAGMENT.containsMatchIn(it) } == true) return true
  return name.startsWith("{") || name.startsWith("[")
}

/**
 * 「跳转到」目录导航抽屉（顶栏标题点击后弹出；v370 起所有分类档都有入口）。
 *
 * 列表内容 = **祖先链（库根在上）+ 当前层（末尾、勾号）**，逐级列出，点任意一层
 * 直接跳过去。深目录里不用再一层层按返回，也不止「回库根」一个出口。
 *
 * ⚠️ 它的内容只跟「当前在哪个目录位置」（`libraryId` 的祖先链）有关，与这一页
 * 正在铺哪一档内容（全部 / 收藏 / 合集 …）无关 —— 所以在任何分类档打开都是同一份
 * 层级，跳到某一层之后按该层的记忆档位重新铺数据。
 *
 * ## 与网络位置那版的差异（都是有意的）
 *
 * 1. **数据来源**：那边从 `currentPath` 拆斜杠；Emby 是 **Id 树**，路径字符串只在
 *    服务器磁盘上有意义、且流媒体条目压根没有本地路径 ⇒ 改用 `/Items/{Id}/Ancestors`。
 * 2. ⚠️ **列表顺序**：这个接口返回的是「由近到远」（直接父目录在前），与自上而下的
 *    阅读方向相反。倒序**在进入本组件前已做过一次**（`EmbyViewModel.loadItemAncestors`），
 *    这里直接铺即可 —— 曾按「最外层本来就在前」实现，结果整条路径上下颠倒。
 * 3. **当前层**：祖先链**不含自己**，所以要把当前层补在末尾并用勾号标出；
 *    点它只关窗（已经在那一层，跳过去是空动作）。
 * 4. **加载失败**：祖先链为空时不要显示空抽屉 —— 那时只剩「当前层」一行，
 *    用户点了也没处去。这种情况直接给一句说明，避免让人以为界面坏了。
 * 5. **名字不截断**：层级行允许折两行。相邻两级经常只差一个前缀或后缀，
 *    单行省略号会把它们显示成同一个名字，看起来就像「层级对不上」。
 *
 * @param currentTitle 当前目录名（补在列表末尾那一行）
 * @param ancestors 祖先链，库根在前、不含自己；空 = 拿不到（老服务端 / 就在根上）
 * @param loading 祖先链是否正在加载（给一个明确的「正在取层级」状态）
 * @param onSelect 选中某一层（传该层条目；Id 为空的层级调用方需自行忽略）
 * @param onGoHome 最外层那一行被点击时调用（回到 App 首页），不走 [onSelect]
 * @param libraryNames `行 Id → 该行显示的名字`，只含**代表媒体库的那一行**
 *   （由 `resolveLibraryRowNames` 算好）。库根在 Emby 里是虚拟容器，祖先链返回的
 *   却是磁盘目录条目、`Name` 给的是目录名（挂 `HD` 就叫 `HD`），所以那一行必须
 *   用用户在 `/Users/{uid}/Views` 里设置的库名覆盖，而且只能按 Id 认行 ——
 *   链的形态（库根之上有没有顶层视图）不固定，按位置认会贴错层。
 */
/**
 * 「跳转到」抽屉里的一条层级。
 *
 * 抽成函数是因为「首页」有两个来源 —— 祖先链最外层那一行，以及库根占了第 0 行时
 * 单独补的一行 —— 两者排版必须一模一样。各写一份，往后改字号 / 间距就会走样，
 * 用户看到的是同一张列表里两种风格。
 */
@Composable
private fun PathNavLevelRow(
  icon: ImageVector,
  title: String,
  subtitle: String?,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 24.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(22.dp),
    )
    Spacer(modifier = Modifier.width(16.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        // 允许折两行：相邻层级常只差前缀 / 后缀，单行省略号会把两级显示成
        // 同一个名字，用户会以为层级丢了或顺序错了。
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      // 认不出的类型返回 null ⇒ 干脆不画副标题（编不出来的类型名比没有更困惑）
      subtitle?.let { label ->
        Text(
          text = label,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmbyPathNavigatorSheet(
  currentTitle: String,
  ancestors: List<EmbyItem>,
  loading: Boolean,
  onDismiss: () -> Unit,
  onSelect: (EmbyItem) -> Unit,
  onGoHome: () -> Unit,
  libraryNames: Map<String, String> = emptyMap(),
) {
  // ⚠️ 与网络位置那版同一决定：跳过「半屏」锚点。祖先链较长时内容会过半屏，
  //    默认多出的 PartiallyExpanded 会让「滚到底弹全屏 / 滚回顶缩半屏」跟着手指一起动。
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
      Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp)) {
        Text(
          text = "跳转到",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = currentTitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(top = 2.dp),
        )
      }

      // 曾在这里显示一行「「XXX」是媒体库名称，与服务器上的目录名可能不同」的说明。
      // 用户要求去掉：库根那行已经直接显示媒体库名称，多一句解释只是噪音，
      // 而且把「目录名」这个概念又摆到台面上。若以后又有人想加回来，先问一句。
      HorizontalDivider()

      if (loading && ancestors.isEmpty()) {
        // 取层级是一次网络请求：深目录下马上给反馈，别让人对着空列表发愣
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator(
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp),
            color = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Text(
            text = "正在读取目录层级…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else if (ancestors.isEmpty()) {
        // 祖先链为空：库根页（服务端对库根不返回祖先）或这次请求没拿到。
        //
        // ⚠️ 这里必须**仍然给「首页」这一个出口**。原先只画一句提示，意味着在库根
        //    点开抽屉既跳不了层、也回不了首页 —— 是个彻底没有出口的死抽屉。
        //    v370 把入口放开到所有分类档之后，库根页也会出现这个抽屉，
        //    所以这条出口是必须的，不是可选优化。
        // 视觉与下面循环里的「首页」行完全一致（那行本来就是代表回首页）。
        PathNavLevelRow(
          icon = Icons.Default.Home,
          title = "首页",
          subtitle = "首页",
          onClick = onGoHome,
        )
        Text(
          text = "这一层没有更上层的目录可以跳转",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        )
      } else {
        // 层级一般不多（几层到十几层），普通 Column + 纵向滚动即可；
        // 给个最大高度上限，免得深目录把整屏铺满。
        // ⚠️ 手势隔离层必须在 `verticalScroll` **外层**（见 rememberSheetContentScrollGuard）：
        //    祖先链一长就会滚到头，没有它，余下的拖拽/位移会被抽屉的 anchoredDraggable 与
        //    nestedScroll 连接接走 ⇒ 滚内容把抽屉一起拉动。
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(max = 420.dp)
              .then(rememberSheetContentScrollGuard())
              .verticalScroll(rememberScrollState())
              .padding(vertical = 4.dp),
        ) {
          // 第 0 行到底代表谁？两种可能，互斥：
          //
          // ・Emby 的「顶层视图」（服务器根 / 媒体文件夹入口）⇒ 它是 App 首页的化身，
          //   点它回首页；
          // ・媒体库本身 —— 服务端**少返一层**，链直接从库根开始。
          //
          // ⚠️ 早先一律按第一种处理，第二种库的库名就被「首页」三个字盖掉了：
          //    同一个入口进两个库，一个导航里看得到库名、另一个看不到，差别只在这里。
          //    判据用 [libraryNames]（按 Id 认行，不按位置），认出来就必须显示库名。
          val firstRowIsLibrary = ancestors.firstOrNull()?.Id?.let { libraryNames[it] } != null

          if (firstRowIsLibrary) {
            // 第 0 行被库根占用了，「回首页」单独补一行：两个语义各占一行。
            // 让一行兼做两件事的话，点下去到底是回首页还是跳库根，没法自洽。
            PathNavLevelRow(
              icon = Icons.Default.Home,
              title = "首页",
              subtitle = "首页",
              onClick = onGoHome,
            )
          }

          ancestors.forEachIndexed { index, level ->
            // ⚠️ 不能直接用 `level.Name`：祖先链返回的是**磁盘目录条目**，
            //    `Name` 给的是目录名（挂 `HD` 就叫 `HD`），跟媒体库名称不是一回事。
            //    [libraryNames] 命中的那一行一律用库名。
            val libraryRowName = level.Id?.let { libraryNames[it] }
            // 最外层**且认不出是库** ⇒ 这一行是「回 App 首页」的入口。
            //
            // ⚠️ 不能把它当普通目录压一层 `EmbyLibraryScreen`：那会把顶层视图按
            //    「文件夹下钻」口径铺开，看到一堆目录而不是「媒体库入口」，与真正的
            //    首页不是同一个页面。首页本来就不是导航栈里的一层（它是 `MainScreen`
            //    的固定根页），所以「去首页」= 把栈弹空。
            //
            // ⚠️⚠️ 反过来也不行：认出是库根的那一行（服务端省略顶层视图时它就在第 0 行）
            //    必须按目录处理。之前无条件把第 0 行当首页，正是用户报的
            //    「导航里我的库名不见了」。
            val actsAsHome = index == 0 && libraryRowName == null
            PathNavLevelRow(
              icon = if (actsAsHome) Icons.Default.Home else Icons.Default.Folder,
              title =
                when {
                  actsAsHome -> "首页"
                  libraryRowName != null -> libraryRowName
                  else -> levelDisplayName(level) ?: "未命名目录"
                },
              // 副标题：回首页那行标「首页」；其余按容器类型（库根 = 媒体库）
              subtitle = if (actsAsHome) "首页" else level.Type?.let(::embyContainerTypeLabel),
              onClick = { if (actsAsHome) onGoHome() else onSelect(level) },
            )
          }

          // 当前层：祖先链不含自己，这里补在末尾并用勾号标出。
          // 点它只关窗 —— 已经在那一层了，跳过去是空动作。
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clickable { onDismiss() }
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Default.Folder,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = currentTitle.ifBlank { "当前目录" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                // 与上面几层保持同一折行口径：这里截断的话，最长的那一级
                // （往往就是当前目录）反而是唯一看不清的
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "当前位置",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

/**
 * 容器类型的中文名（导航抽屉里那行副标题）。
 *
 * 只覆盖会在「目录层级」里出现的几种；其余返回 null，让调用方干脆不画副标题
 * —— 编不出来的类型名比没有更让人困惑。
 */
private fun embyContainerTypeLabel(type: String): String? = when (type) {
  "CollectionFolder" -> "媒体库"
  "UserView" -> "库视图"
  "Folder" -> "文件夹"
  "Season" -> "季"
  "Series" -> "剧集"
  "BoxSet" -> "合集"
  "PhotoAlbum" -> "相册"
  else -> null
}

/**
 * 单击媒体项：容器类继续下钻，其余打开详情页。
 *
 * - 影视剧（Series）→ 剧集详情页，直接按季选集
 * - 季（Season）→ 该季的剧集列表
 * - 其它（电影 / 单集 / 视频）→ 详情页，播放由详情页发起
 *
 * [context] 只用来在「打不开」时弹一句话：这类条目（见 [isGhostItem]）以前是静默崩溃，
 * 现在至少让用户知道为什么没反应。
 */
private fun openItem(
  item: EmbyItem,
  backStack: androidx.navigation3.runtime.NavBackStack<Screen>,
  server: EmbyServer,
  context: android.content.Context,
  /** 混合库照片档：当前列表里的照片队列快照（点开哪张就从哪张播起） */
  photoQueue: List<EmbyItem> = emptyList(),
  /** 该照片在 [photoQueue] 里的下标 */
  photoIndex: Int = 0,
  /** 照片队列的父级 Id（库 Id）：浏览器翻到底时按它继续拉下一页 */
  photoParentId: String = "",
  /**
   * 当前页（父页）的媒体库类型，供子页**继承**上下文。
   *
   * Emby 只在库根（CollectionFolder）上写 CollectionType，子文件夹拿到的
   * [EmbyItem.CollectionType] 通常是 null。若直接把它传给子页，子页会以为自己是
   * 「未知库」——丢掉「这是家庭视频 / 照片库」的语义，查询口径（MediaTypes /
   * 内容原样档）跟着错位，症状是「点进文件夹后照片目录一片空」。
   */
  collectionType: String? = null,
  /**
   * 父页当前的分类档位（`EmbyCategory.name`），只传给**点进真实文件夹**那条路径。
   *
   * 子页拿它当「本目录还没记忆时」的默认档位，于是从「文件夹」点进去还是「文件夹」，
   * 可以一层层点下去，不必每进一层重新点一次。合集（BoxSet）等容器不传：
   * 盒子里装的是影片，继承「合集」会把子页滤空。
   */
  categoryName: String? = null,
  /**
   * 调用方（父页）自己的目录 Id。
   *
   * 下钻出来的子页要把它记为 `parentId`，这样在子页按「返回上一级」才能直接回到
   * 这一层（按目录层级退，不靠历史栈 —— 两者在跳层之后会分叉）。
   */
  parentLibraryId: String? = null,
  /**
   * 本页（父页）所属下钻链的库根名，原样传给子页（见 [EmbyLibraryScreen.rootTitle]）。
   *
   * 顶层函数看不到 `Content()` 里的 `chainRootTitle`，所以必须走参数 ——
   * 与 [parentLibraryId] 同一个理由。
   */
  libraryRootTitle: String? = null,
  /** 与 [libraryRootTitle] 成对：那个名字属于哪一层（库根 Id） */
  libraryRootId: String? = null,
  /** 已确认的媒体库归属；不拿导航根 Id 猜测 */
  playbackLibraryId: String? = null,
) {
  val id = item.Id
  if (id.isNullOrBlank() || id.contains("://")) {
    Toast.makeText(context, "这个条目打不开（不是有效的媒体 ID）", Toast.LENGTH_SHORT).show()
    return
  }
  runCatching {
    when (item.Type) {
      "Series" -> backStack.add(
        EmbyDetailScreen(
          itemId = id,
          title = item.Name ?: "",
          libraryId = playbackLibraryId,
        ),
      )

      "Season" -> backStack.add(
        EmbyLibraryScreen(
          libraryId = id,
          title = item.Name ?: "",
          includeItemTypes = listOf("Episode"),
          rootTitle = libraryRootTitle,
          rootId = libraryRootId,
          playbackLibraryId = playbackLibraryId,
        ),
      )

      // 相册：Emby 的「文件夹」分类里也会有它（照片库 / 家庭视频库），但装的是
      // 照片不是视频 —— 必须进专用照片网格（瀑布流 + 排序 + 随机播放）。
      // ⚠️ 不能走下面的 Folder 分支：那边进的是视频库页，默认「仅媒体」口径
      //    （MediaTypes=Video + IsFolder=false）会把照片条目全滤掉，点开是空页。
      "PhotoAlbum" -> backStack.add(
        EmbyPhotoGridScreen(
          libraryId = id,
          title = item.Name ?: "",
          initialAlbumId = id,
          initialAlbumName = item.Name ?: "",
        ),
      )

      // 真实文件夹（Type=Folder）：**必须**用「内容原样」口径打开。
      // 库类型（movie/tvshows）是对「库」的分类，不是对「文件夹里装了什么」的约束；
      // 继续套库类型白名单 + IsFolder=false 会把这一层整层滤空 ——
      // 症状就是「点进文件夹只剩子目录、里面的视频全不见」。见 [isFolderDive] 的说明。
      "Folder" -> backStack.add(
        EmbyLibraryScreen(
          libraryId = id,
          title = item.Name ?: "",
          collectionType = item.CollectionType ?: collectionType,
          isFolderDive = true,
          // 带着父页的档位下钻：在「文件夹」里点文件夹，进来还是「文件夹」，
          // 于是可以一路点下去；本目录若已有自己的记忆，子页会以记忆为准。
          inheritCategory = categoryName,
          // 本页就是它的父级：子页按返回能直接回到这一层（按层级退，不靠栈）
          parentId = parentLibraryId,
          // 库根名继续往下传：反正是同一个库，根名不该在中途换一个说法
          rootTitle = libraryRootTitle,
          rootId = libraryRootId,
          playbackLibraryId = playbackLibraryId,
        ),
      )

      "CollectionFolder", "UserView", "BoxSet" -> backStack.add(
        EmbyLibraryScreen(
          libraryId = id,
          title = item.Name ?: "",
          // ⚠️ 必须**继承父页的 collectionType**：Emby 只在库根（CollectionFolder）上
          // 写 CollectionType，子文件夹拿到的通常是 null。若直接传 item.CollectionType，
          // 子页会以为自己是「未知库」—— 于是丢掉「这是家庭视频/照片库」的上下文，
          // 查询口径（MediaTypes / 内容原样档）全跟着错位。这正是「点进文件夹后
          // 照片目录一片空」的根因之一。item 自己带了就用它（极少见），否则继承。
          collectionType = item.CollectionType ?: collectionType,
          parentId = parentLibraryId,
          // 同样是同一个库里的容器（合集 / 顶层视图），根名照传
          rootTitle = libraryRootTitle,
          rootId = libraryRootId,
          playbackLibraryId = playbackLibraryId,
        ),
      )

      // 「演员」筛选搜出来的是 Person，它本身不是可播放媒体 —— 点进去看 TA 的作品列表
      "Person" -> backStack.add(
        EmbyPersonScreen(
          personId = id,
          personName = item.Name ?: "",
          personImageTag = item.ImageTags["Primary"],
        ),
      )

      // 混合库照片档：照片直接进全屏浏览器（不进视频详情页 —— 那边没有照片的展示逻辑）。
      // 队列 = 当前列表里的照片快照，续页按 photoParentId 拉。
      "Photo" -> backStack.add(
        EmbyPhotoBrowserScreen(
          initialPhotos = photoQueue,
          initialIndex = photoIndex,
          parentId = photoParentId,
          title = item.Name ?: "",
        ),
      )

      else -> backStack.add(
        EmbyDetailScreen(itemId = id, title = item.Name ?: "", libraryId = playbackLibraryId),
      )
    }
  }.onFailure {
    Toast.makeText(
      context,
      "打开失败：${it.message ?: "未知错误"}",
      Toast.LENGTH_SHORT,
    ).show()
  }
}

/**
 * 筛选面板里的「类目行」：一行类目名 + 右侧 `+` 圆钮；下方铺已选中的圆角标签。
 *
 * 交互（2026-10-09 新版式）：
 * - 点 `+` → 弹 [FilterOptionPickerDialog]（复选框列表 + 取消 / 确定）；
 * - 点确定 → 回传整份新选中集合（`onConfirm`），对话框关闭、抽屉保持打开；
 * - 已选项在下方以**带叉号的圆角标签**呈现，点标签上的 `×` 单独移除该项（`onRemove`）。
 *
 * 为什么不做成就地展开的下拉：12 个维度一旦就地展开又长又乱，
 * 展开/收起还会引起「弹窗跳动」与「点选项没反应」等一串问题（见 2026-10-09 记录）。
 * 把「选什么」收进独立对话框后，抽屉只负责展示「已选了什么」，层次清楚、无重排。
 *
 * [allOptions] 为空时整组隐藏（服务端没给或该库没有这个维度），不占地方。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterCategoryRow(
  label: String,
  allOptions: List<String>,
  selected: Set<String>,
  onConfirm: (Set<String>) -> Unit,
  onRemove: (String) -> Unit,
) {
  if (allOptions.isEmpty()) return
  var showPicker by remember { mutableStateOf(false) }
  // 已选但当前选项列表里没有的（例如换了库、或标记配置变了）也要显示，
  // 否则用户看得到筛选在生效、却在抽屉里找不到是哪个条件。
  val shown = allOptions.filter { it in selected } + selected.filter { it !in allOptions }

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.weight(1f),
      )
      // 「+」：形状明确的圆形按钮，点开复选对话框
      FilledTonalIconButton(
        onClick = { showPicker = true },
        modifier = Modifier.size(32.dp),
      ) {
        Icon(
          imageVector = Icons.Default.Add,
          contentDescription = "添加$label",
          modifier = Modifier.size(18.dp),
        )
      }
    }
    // 已选项：带叉号的圆角标签，点叉单独移除
    if (shown.isNotEmpty()) {
      FlowRow(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        shown.forEach { name ->
          FilterTag(text = name, onRemove = { onRemove(name) })
        }
      }
    }
  }

  if (showPicker) {
    FilterOptionPickerDialog(
      title = label,
      allOptions = allOptions,
      initiallySelected = selected,
      onDismiss = { showPicker = false },
      onConfirm = { picked ->
        onConfirm(picked)
        showPicker = false
      },
    )
  }
}

/** 已选筛选条件的一枚圆角标签：文字 + 尾部 `×`；点 `×` 移除该项。 */
@Composable
private fun FilterTag(
  text: String,
  onRemove: () -> Unit,
) {
  Row(
    modifier = Modifier
      .clip(RoundedCornerShape(50))
      .background(MaterialTheme.colorScheme.secondaryContainer)
      .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSecondaryContainer,
    )
    // 只有叉号可点（不用整枚标签可点）：避免误触把标签删掉
    IconButton(
      onClick = onRemove,
      modifier = Modifier.size(20.dp),
    ) {
      Icon(
        imageVector = Icons.Default.Close,
        contentDescription = "移除 $text",
        tint = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(14.dp),
      )
    }
  }
}

/**
 * 「类目 → 复选框列表 → 取消 / 确定」的选项对话框。
 *
 * 内部维护一份**草稿**（`draft`）：勾选只改草稿，点「确定」才回传，
 * 这样用户在对话框里来回勾的结果是一次性生效的，也才谈得上「取消」。
 *
 * 选项多时列表自身滚动（封顶 380dp），不会把对话框撑出屏幕。
 */
@Composable
private fun FilterOptionPickerDialog(
  title: String,
  allOptions: List<String>,
  initiallySelected: Set<String>,
  onDismiss: () -> Unit,
  onConfirm: (Set<String>) -> Unit,
) {
  // key 用 initiallySelected：每次从抽屉打开都从「当前已选」起勾
  var draft by remember(initiallySelected) { mutableStateOf(initiallySelected) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 380.dp)
          .verticalScroll(rememberScrollState()),
      ) {
        allOptions.forEach { option ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                draft = if (option in draft) draft - option else draft + option
              }
              .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Checkbox(
              checked = option in draft,
              onCheckedChange = {
                draft = if (option in draft) draft - option else draft + option
              },
            )
            Text(
              text = option,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(draft) }) { Text("确定") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("取消") }
    },
  )
}

/**
 * 筛选面板里的「下拉选择」：一行摘要 + 点开后纵向铺开全部选项。
 *
 * 原来是横向滑动的 chip 组 —— 类型、演员这种动辄几十项的维度横向滑根本没法找，
 * 而且滑到后面完全不知道还剩多少。改成下拉后一屏能扫十几项，末尾还有「不限」一键清空。
 *
 * 选项为空时整组隐藏：说明这个维度服务端没给或该库没有，不占地方。
 * 展开区最高 260dp，超出后自己在组内滚动，不会把整个面板撑得很长。
 *
 * ⚠️ 2026-10-09：中间试过一版「两列网格 + 就地展开 + 选中自动收起」，真机上点选项
 * 没反应。已整体回退成这一版（展开状态由组件自己持有，不再由外部互斥控制）。
 * 目前仅「播放状态 / 字幕」这类单选维度还在用它（多选维度改走 `FilterCategoryRow`）。
 */
@Composable
private fun FilterDropdown(
  label: String,
  options: List<String>,
  selectedNames: Set<String>,
  onToggle: (String) -> Unit,
  onClear: () -> Unit,
) {
  if (options.isEmpty()) return
  var expanded by remember { mutableStateOf(false) }
  // 摘要：没选显示「不限」，选得少就全列出来，选得多只报数量，避免一行塞不下
  val summary = when {
    selectedNames.isEmpty() -> "不限"
    selectedNames.size <= 2 -> selectedNames.joinToString("、")
    else -> "已选 ${selectedNames.size} 项"
  }

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
        .clickable { expanded = !expanded }
        .padding(horizontal = 14.dp, vertical = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = summary,
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
        contentDescription = if (expanded) "收起" else "展开",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    AnimatedVisibility(visible = expanded) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 260.dp)
          .verticalScroll(rememberScrollState())
          .padding(top = 4.dp),
      ) {
        // 「不限」永远放在第一位，点它等于清空这一组
        FilterDropdownRow(
          text = "不限",
          checked = selectedNames.isEmpty(),
          onClick = { if (selectedNames.isNotEmpty()) onClear() },
        )
        options.forEach { option ->
          FilterDropdownRow(
            text = option,
            checked = option in selectedNames,
            onClick = { onToggle(option) },
          )
        }
      }
    }
  }
}

@Composable
private fun FilterDropdownRow(
  text: String,
  checked: Boolean,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Checkbox(checked = checked, onCheckedChange = { onClick() })
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
  }
}


/**
 * 排序面板：从屏幕右缘滑出的侧挂面板（v260）。
 *
 * ## 为什么不再是 [DropdownMenu]
 * DropdownMenu 锚在排序图标正下方，11 个排序项一展开就是一堵悬在网格中间的小墙，
 * 左右都不贴边，和整个页面的版式脱节。改成右缘滑出面板后：
 *  - **顶边 = 工具行下沿**：由调用方用 `onSizeChanged` 量锚点高度、经 [topOffsetPx] 传入，
 *    不写死 —— 状态栏 / 字体缩放变化都不会让面板盖到工具行；
 *  - **右缘贴屏幕右缘**：锚点是全宽 Box（不是被 padding 内缩的 Row），
 *    `Alignment.TopEnd` 天然贴死；
 *  - **宽度只够排下最长的项**（176dp）：排序项最长 4 个汉字，最宽也就「文字 + 箭头 + 对勾」，
 *    再宽就是右半边的死白（见下面 Surface 的注释）。
 *  - 入场从右滑入（`slideInHorizontally`），出场随 Popup 一起消失：
 *    focusable Popup 会吃掉「点面板外」与「返回键」，都走 [onDismissRequest] → [onDismiss]。
 *
 * 排序语义与旧版一致：点已选中项 = 只反转方向（↑ / ↓ 显示在标签上），点其他项 = 换排序项。
 * 唯一例外是「随机」这类 [directional] = false 的排序：标签不带箭头，
 * 再点一次同一项走 [onReshuffle]（换一批），而不是假装有个方向。
 */
@Composable
private fun SortMenu(
  expanded: Boolean,
  onDismiss: () -> Unit,
  /** 面板顶边相对屏幕顶部的偏移（= 工具行锚点 Box 的高度，px） */
  topOffsetPx: Int,
  currentSort: String,
  currentOrder: String,
  /** 面板标题：媒体库与演员列表共用一套面板，标题要说明排的是谁 */
  title: String = "排序方式",
  /** 排序项（值 → 文案）。媒体 11 项，演员 3 项 */
  options: List<Pair<String, String>> = SORT_OPTIONS,
  /** 是否带升降序。false = 「随机」这类没有方向的选择项 */
  directional: Boolean = true,
  /** [directional] = false 时，再点一次已选中项触发的动作（换一批） */
  onReshuffle: () -> Unit = {},
  onSortChange: (String) -> Unit,
  onOrderChange: (String) -> Unit,
) {
  if (!expanded) return
  Popup(
    alignment = Alignment.TopEnd,
    offset = IntOffset(0, topOffsetPx),
    onDismissRequest = onDismiss,
    properties = PopupProperties(focusable = true),
  ) {
    // 入场动画：面板从屏幕右缘外滑进来。出场不单独做 —— Popup 关闭是瞬时语义，
    // 再叠一段退场动画反而让「选完排序」显得拖沓。
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    // 高度：尽量占满「工具行下沿 → 屏幕底部」的整段可用空间。
    //
    // 早先封顶 62% 屏高，11 个排序项 + 标题实测要 ~530dp，多数手机上 62% 只有 490–500dp，
    // 用户每次都得手动往下滚才能看到「大小 / 随机」——这是本轮要解决的问题。
    // ⚠️ 不能简单把百分比调大：面板顶边在工具行下沿，百分比按**整屏**算，
    //    横屏 / 大字号时工具行下沿已经很靠下，62% 直接顶出屏幕，最后两项反而被裁掉。
    // ⇒ 按**实际可用高度**封顶：内容区高度 − 工具行下沿 − 底部留白。
    //   `screenHeightDp` 取的是**不含系统栏**的内容区高度，与 Popup 的定位基准一致。
    //   下限 240dp 只是为了别在极端尺寸下压成一条，正常手机不会触发。
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val screenHeightPx = with(density) { config.screenHeightDp.dp.roundToPx() }
    // 底部留白：给手势条 + 一点视觉呼吸，不让最后一项贴着屏幕最下沿
    val bottomInsetPx = with(density) { 24.dp.roundToPx() }
    val usableHeight = with(density) {
      (screenHeightPx - topOffsetPx - bottomInsetPx).coerceAtLeast(0).toDp()
    }
    val panelMaxHeight = usableHeight.coerceAtLeast(240.dp)

    AnimatedVisibility(
      visible = shown,
      enter = slideInHorizontally(
        initialOffsetX = { it },
        animationSpec = tween(durationMillis = 240, easing = LinearOutSlowInEasing),
      ) + fadeIn(tween(durationMillis = 160)),
    ) {
      Surface(
        shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
        shadowElevation = 8.dp,
        tonalElevation = 2.dp,
        modifier = Modifier
          // 宽度只按「最长的一项」定：4 个汉字（播放次数 / 影评评分）+ 升降序箭头 +
          // 右侧对勾大约 132dp，176dp 再留一点余量给放大的字号。
          // 早先 240dp 时右半边空着一大片（用户反馈「留白很多」）—— 面板窄下来之后，
          // 文字与对勾的距离才回到正常菜单的密度。
          .width(176.dp)
          .heightIn(max = panelMaxHeight),
      ) {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp),
          )
          HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
          )
          options.forEach { (value, label) ->
            val selected = value == currentSort
            DropdownMenuItem(
              // 44dp 而不是默认 48dp：11 项能省 44dp —— 省下的正好够多数机型
              // 「标题 + 11 项」整列放下，用户不必再滚。
              modifier = Modifier.height(44.dp),
              text = {
                Text(
                  text = buildString {
                    append(label)
                    // 没有方向的排序（随机）不画箭头：画了就等于承诺一个不存在的语义
                    if (selected && directional) {
                      append(if (currentOrder == "Ascending") " ↑" else " ↓")
                    }
                  },
                  color = if (selected) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.onSurface
                  },
                )
              },
              trailingIcon = if (selected) {
                {
                  Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              } else {
                null
              },
              onClick = {
                when {
                  // 没有方向的排序：再点一次 = 换一批
                  selected && !directional -> onReshuffle()
                  // 再点一次已选中的排序项 = 只反转方向，不换排序项
                  selected -> onOrderChange(if (currentOrder == "Ascending") "Descending" else "Ascending")
                  // 换排序项：由调用方把方向重置为该排序项的自然方向
                  else -> onSortChange(value)
                }
                onDismiss()
              },
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
        }
      }
    }
  }
}

/**
 * 「文件夹最新添加时间」的排序值。
 *
 * ⚠️ 它**不是** Emby 的 `SortBy` 取值 —— 刻意用一个服务端绝不会有的名字，
 * 这样万一它被误传给 `/Items`（例如新加的调用点忘了分流），服务端要么报错、
 * 要么忽略后按默认排序返回，都不会悄悄返回一批「看起来对其实不对」的数据。
 *
 * 语义只在「文件夹分类」这一档成立：按每个子目录**内部最新入库的媒体时间**
 * 排子目录。算法见 `domain/emby/FolderLatestAdded.kt`。
 */
internal const val FOLDER_LATEST_ADDED_SORT = "FolderLatestAdded"

/** 排序方式：值与 Emby /Items 的 SortBy 参数一致 */
private val SORT_OPTIONS = listOf(
  "SortName" to "名称",
  "DateCreated" to "加入时间",
  // 位置紧跟在「加入时间」后面：两者语义相邻（一个是条目自己的入库时间，
  // 一个是文件夹内媒体的入库时间），用户找它时会先看这一片。
  FOLDER_LATEST_ADDED_SORT to "内容更新时间",
  "DatePlayed" to "播放时间",
  "ProductionYear" to "发行年份",
  "PremiereDate" to "首播日期",
  "CommunityRating" to "评分",
  "CriticRating" to "影评评分",
  "Runtime" to "时长",
  "PlayCount" to "播放次数",
  // 文件大小：EmbyItem.Size 已在 ITEM_FIELDS 里显式索取（老服务端没有时退回
  // MediaSources 的大小），搜索路径的 applyClientSort 也已支持 "Size"
  "Size" to "大小",
  "Random" to "随机",
)

/**
 * 演员列表的排序项（与 [SORT_OPTIONS] 同一套面板、同一个「点已选中项翻方向」手势）。
 *
 * 只给三档是有原因的：`/Persons` 端点只认 `SortBy=SortName`，作品数是客户端统计的，
 * 其余媒体字段（年份 / 评分 / 时长）在 Person 上要么没有、要么服务端不返回 ——
 * 摆上去就是「点了没反应」的假选项。
 * 值取自 [ActorSort.key]，与落盘的偏好键同源。
 */
private val ACTOR_SORT_OPTIONS: List<Pair<String, String>> =
  ActorSort.entries.map { it.key to it.label }

/** 最低评分档位：显示文案 → 传给 Emby 的 MinCommunityRating（null 表示不限） */
private val RATING_OPTIONS: List<Pair<String, Float?>> = listOf(
  "不限" to null,
  "6 分以上" to 6f,
  "7 分以上" to 7f,
  "8 分以上" to 8f,
  "9 分以上" to 9f,
)

/** 可播放的媒体类型（随机播放时使用） */
private val PLAYABLE_TYPES = listOf("Movie", "Episode", "Video", "MusicVideo")

/**
 * 「随机抽卡」一次取的候选条数。
 *
 * 卡面只展示一条，但池子给小了（例如跟着「随机播放数量」= 1）重抽就会一直抽回同一部 ——
 * 20 条在列表接口上只是多几百字节，换来的是重抽真的能换片。
 */
private const val GACHA_POOL_SIZE = 20

/**
 * 「随机抽卡」一次最多揭晓几张。
 *
 * 与设置页那个 `ListPreference`（1 / 3 / 5 / 10）必须同口径：设置值被手改、
 * 或被旧版本写进越界值时，这里兜住 —— 否则一抽 40 张，网格要翻好几屏。
 */
private const val GACHA_MAX_DRAW = 10

/**
 * 抽卡海报向服务端要的宽度（px，Emby 的 `maxWidth` 是**服务端缩放宽度**）。
 *
 * 原来是 480，但实际显示尺寸对不上：
 *  · 多抽网格小卡 111~180dp 宽（10 张 3 列时约 111dp，1.5 比例）；
 *  · 详情里的缩略图 96dp；单抽大卡封顶 380dp。
 * 2x 屏上 180dp 卡片最多需要 360px，480 已是余量；3x 屏极端情况才会略软，
 * 但海报是 `ContentScale.Crop` 到卡面的，观感上限远低于理论值。
 * 10 张一次性下载时，480 → 320 大约省四成流量，而网格上肉眼看不出差别。
 */
private const val GACHA_POSTER_WIDTH = 320

/**
 * 搜索结果的**客户端排序**。
 *
 * 为什么要在本地排：Emby 的 `/Items?SearchTerm=…` 是按「相关度」返回的，
 * `SortBy` 跟 `SearchTerm` 一起传时服务端并不保证生效 ——
 * 表现就是「搜完再点排序，顺序纹丝不动」。
 *
 * 搜索本身是一次性把命中结果整批拿回来的（不像库内浏览那样分页续拉），
 * 所以本地排一遍最直接，顺序也必然跟用户选的一致。
 *
 * 用于比较的字段取不到时返回原列表（稳定排序），不会把列表打乱 ——
 * 这比「排了个寂寞」更难排查，所以宁可不排。
 *
 * [sortBy] 为 `Random` 时直接洗牌，对应排序菜单里的「随机」。
 *
 * [sortBy] 为 [FOLDER_LATEST_ADDED_SORT] 时**原样返回**：这一档的顺序由
 * 「文件夹内最新入库时间」决定（见 `FolderLatestAdded`），是整层级别的重排，
 * 不是逐条比较能算出来的。此处不认它，搜索路径就自然退回服务端顺序 ——
 * 好过拿一个不存在的键名去猜一个比较器。
 */
private fun applyClientSort(
  items: List<EmbyItem>,
  sortBy: String,
  sortOrder: String,
): List<EmbyItem> {
  if (sortBy == "Random") return items.shuffled()
  if (sortBy == FOLDER_LATEST_ADDED_SORT) return items
  val comparator: Comparator<EmbyItem> =
    when (sortBy) {
      // 名称统一用 SortName（Emby 内部排序名，能正确处理「第 2 季」这类），取不到再退回 Name
      "SortName" -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.SortName ?: it.Name ?: "" }
      // ISO-8601 字符串按字典序比较即等于按时间比较
      "DateCreated" -> compareBy { it.DateCreated ?: "" }
      "PremiereDate" -> compareBy { it.PremiereDate ?: "" }
      "DatePlayed" -> compareBy { it.UserData?.LastPlayedDate ?: "" }
      "ProductionYear" -> compareBy { it.ProductionYear ?: 0 }
      "CommunityRating" -> compareBy { it.CommunityRating ?: -1.0 }
      "CriticRating" -> compareBy { it.CriticRating ?: -1.0 }
      "Runtime" -> compareBy { it.RunTimeTicks ?: 0L }
      // 文件大小：顶层 Size 由 Fields=Size 带回；老服务端或详情类请求可能没有，
      // 这时退回 MediaSources 里第一个源的大小，都没有就按 0
      "Size" -> compareBy { it.Size ?: it.MediaSources?.firstOrNull()?.Size ?: 0L }
      "PlayCount" -> compareBy { it.UserData?.PlayCount ?: 0 }
      else -> null
    } ?: return items
  val ordered = items.sortedWith(comparator)
  return if (sortOrder == "Descending") ordered.reversed() else ordered
}

/**
 * 单个条目是否满足「类型 / 标签」这一维的筛选。
 *
 * [selected] 为空 = 这一维不限；否则只要 [values]（条目的 Genres 或 Tags）
 * 里任意一项命中就算通过（同一维多选取并集，与 Emby 语义一致）。
 *
 * 之所以是「按名字本地筛」而不是交给服务端，见 `EmbyLibraryScreen` 里
 * `load()` / `runScan()` 的说明：`/Items?Genres=` / `?Tags=` 在部分服务端会 500。
 */
private fun matchesSelectedNames(selected: Set<String>, values: List<String>?): Boolean =
  selected.isEmpty() || values.orEmpty().any { it in selected }

/**
 * 随机播放一次取多少条 —— 读设置项并做护栏。
 *
 * 下限 1 是硬性的：填 0 会让「随机播放」变成一个永远点不出东西的按钮；
 * 上限 500 是软性的：再多服务端一次也给不出有意义的结果，而且这批 Uri
 * 要经 Intent 传给播放器，太大有撑爆 Binder 事务上限的风险。
 */
private fun Preference<Int>.randomPlayLimit(): Int = get().coerceIn(1, 500)

/** 文件夹类条目。只在「文件夹」分类里显示，其它分类一律排除。 */
private val FOLDER_TYPES = listOf("Folder", "CollectionFolder", "UserView")

/**
 * 是否需要「多宫格封面」的容器类条目。
 *
 * 这些条目在 Emby 里只是容器，自身没有 Primary 图（请求图片接口直接 404），
 * 所以要用内部子媒体的缩略图拼封面。
 */
private fun isFolderLike(item: EmbyItem): Boolean =
  item.Type in FOLDER_TYPES || item.Type == "BoxSet"

/**
 * 这个容器条目要不要拼宫格封面。
 *
 * 判定只有两条：是容器、且自己没有主图。
 *
 * ⚠️ **这里绝对不能加「有借来的预览图就不拼」这种豁免** —— 曾经有过一条
 * `!item.hasBorrowedPrimaryImage()`，在真机上造成的现象是「同是视频文件夹，有的四宫格、
 * 有的一整张缩略图」（用户反馈）。原因是：
 *
 * 1. 服务端会**给视频文件夹也「借」一张图**（`PrimaryImageItemId` 指向它内部第一条媒体，
 *    见 `EmbyPrimaryImage` 的线上实证）。文件夹自己 `ImageTags` 里没有 `Primary`，
 *    于是「借来的图」这条路一走，宫格就被整条跳过，直接显示那**一张**图 ——
 *    而那张图就是它内部第一个视频的一帧，摆在宫格的位置上就是「只有一宫格」。
 * 2. 「服务端被借图」这件事对哪些文件夹成立、对哪些不成立，用户完全不可预期
 *    ⇒ 同一屏里就出现了四宫格 / 一宫格并存的割裂观感。
 * 3. 更关键的是：那条豁免**本来是想省掉相册的子项查询**（用户服务器上有 84 个相册），
 *    可相册（`PhotoAlbum`）压根不在 [FOLDER_TYPES] 里、也走不到这个函数 ——
 *    这条豁免从头到尾**没有一次是按设计意图生效的**，只是在误伤视频文件夹。
 *    相册要走照片网格页（见 `openItem` 的 PhotoAlbum 分支），预览图由那边显示。
 *
 * 两处调用（批量预取 `mosaicFolderIds` 与卡片 `EmbyLibraryMediaCell`）必须共用这一个
 * 函数：两处各写一份内联判定，一旦其中一处改了、另一处没改，就会出现
 * 「进了批量预取但卡片不认」或反过来的半套行为，比不做还难查。
 */
private fun needsFolderMosaic(item: EmbyItem): Boolean =
  isFolderLike(item) && item.ImageTags["Primary"] == null

/**
 * 能「扫描」的条目：媒体库（UserView / CollectionFolder）和真实文件夹。
 *
 * 与 [isFolderLike] 的差别是刻意排除 BoxSet（合集）—— 它只是个虚拟分组，
 * 背后没有对应的物理目录，让服务器去扫它扫不出任何东西。
 */
private fun isScannableFolder(item: EmbyItem): Boolean = item.Type in FOLDER_TYPES

/**
 * 文件夹宫格封面的缓存键：**文件夹 Id + 取样模式**。
 *
 * ⚠️ 键的拼法只留这一处 —— 卡片的读取、下拉刷新的重取、[EmbyFolderCoverCache] 的存取
 * 全都调它。分两处手写迟早会对不上（对不上就是「切开关后看到串掉的旧图」）。
 */
private fun folderCoverKey(
  folderId: String,
  random: Boolean,
): String = "$folderId|$random"

/**
 * 取一次文件夹宫格封面，并**同时**写进进程内缓存与当前页面这份内存映射。
 *
 * 两条路径都走它：卡片首次出现时的 `LaunchedEffect`、以及下拉刷新时的重取。
 * 抽成一个函数是因为「写进哪儿」必须一致 —— 只写内存映射不写缓存，
 * 离开页面再回来就又是旧的；只写缓存不写映射，当前这一屏不会变。
 *
 * ⚠️ 被取消（换代 / 离开页面）时**不能写入**：这时上层拿到的会是空列表（取封面那条
 * `runCatching` 语义），一写就把缓存里的旧封面覆盖成空 ⇒ 刷新瞬间反而变空白。
 * 所以这里捕获取消、摘掉「在飞」标记后原样抛出。
 */
private suspend fun loadAndStoreFolderCover(
  viewModel: EmbyViewModel,
  server: EmbyServer,
  folderId: String,
  random: Boolean,
  generation: Int,
  into: MutableMap<String, List<String>>,
) {
  val key = folderCoverKey(folderId, random)
  val urls =
    try {
      viewModel.loadFolderCoverUrls(server, folderId, count = 4, random = random)
    } catch (e: CancellationException) {
      EmbyFolderCoverCache.abort(key)
      throw e
    }
  EmbyFolderCoverCache.put(key, urls, generation)
  into[key] = urls
}

/**
 * 文件夹宫格封面的进程内缓存（键是「文件夹 Id + 取样模式」的组合串）。
 *
 * 一个文件夹的封面要额外发一次 /Items 查询才能拿到子项缩略图，比较贵；
 * 缓存后滚动列表、切分类、从子页面返回都不必重复请求。
 * 取不到的（空文件夹）会缓存成空列表，避免反复重试把服务器打满。
 *
 * ⚠️ 键里带「随机 / 固定」模式：随机封面的结果每次都可能不同，
 * 若只按文件夹 Id 存，用户在设置里来回切开关就会看到串掉的旧图。
 *
 * 「换代」而不是「清空」：缓存里的旧封面是**下拉刷新期间要继续显示**的东西
 * （清空就会露出一片空占位，用户反馈「空占位有点丑」）。所以刷新只把 [generation] +1，
 * 老条目原地留着显示，重取回来再把同键的值换掉 —— 视觉上是「换脸」，不是「先变空再出现」。
 */
private object EmbyFolderCoverCache {
  /**
   * 最多留多少条合成结果。
   *
   * 一条只是「4 个图片地址字符串」，几百条的开销可以忽略 —— 定小了反而是坑：
   *    被淘汰的文件夹下次进来要**重新取样**，四宫格当场洗牌，用户看到的就是
   *    「有些封面又重新生成了一遍，还挺随机」。定大一点，正常翻库根本碰不到淘汰。
   */
  private const val MAX_ENTRIES = 800

  /** 一条封面：图片地址 + 它属于哪一代（见 [generation]） */
  private class Cover(
    val urls: List<String>,
    val generation: Int,
  )

  private val entries = LinkedHashMap<String, Cover>()

  /** 正在飞的键（同一键同一时间只允许一个请求） */
  private val loading = HashSet<String>()

  /**
   * 「封面代数」：下拉刷新时 +1。
   *
   * 放在这里（而不是页面里）是因为**它必须跨页面存活** —— 页面重建时若从 0 重新数起，
   * 就会和缓存里条目的代数对不上，于是每次进页面都白重取一遍，进程内缓存白做。
   */
  @Volatile
  private var generation = 0

  fun currentGeneration(): Int = generation

  /** 下拉刷新时调用；之后所有文件夹（含走单文件夹兜底那批）都会在重取完成后换图。 */
  @Synchronized
  fun bumpGeneration() {
    generation++
  }

  @Synchronized
  fun snapshot(): Map<String, List<String>> {
    val out = LinkedHashMap<String, List<String>>(entries.size)
    entries.forEach { (key, cover) -> out[key] = cover.urls }
    return out
  }

  /**
   * 返回 true 表示这次由调用方发起加载。
   *
   * @param gen 调用方当前的封面代数（[currentGeneration]）。同一代里已经有值 ⇒ 不再取；
   *   换代后 ⇒ 允许再取一次。这就是「刷新时保留旧图、后台换新图」的开关。
   */
  /**
   * 这一代里这张封面**是不是已经有结果了**。
   *
   * 批量预取用它筛掉已经拼好的文件夹，避免「整批重取一遍」。
   *
   * 用 `>=` 而不是 `==`：换代极快时可能出现「缓存里存的是更新的代」这种情况
   *    （比如连续两次下拉刷新），这时它对我们这一代**同样算已定**，不该再取；
   *    判成 `==` 就会把新代的结果又覆盖一次，画面白闪。
   */
  @Synchronized
  fun isResolved(
    folderId: String,
    gen: Int,
  ): Boolean {
    val cover = entries[folderId] ?: return false
    return cover.generation >= gen
  }

  @Synchronized
  fun beginLoad(
    folderId: String,
    gen: Int,
  ): Boolean {
    if (loading.contains(folderId)) return false
    if (isResolved(folderId, gen)) return false
    loading.add(folderId)
    return true
  }

  @Synchronized
  fun put(
    folderId: String,
    urls: List<String>,
    gen: Int,
  ) {
    loading.remove(folderId)
    // 迟到的上一代结果不要盖掉新代（换代瞬间两代请求可能同时在飞）
    val existing = entries[folderId]
    if (existing != null && existing.generation > gen) return
    entries.remove(folderId)
    entries[folderId] = Cover(urls, gen)
    while (entries.size > MAX_ENTRIES) {
      val oldest = entries.keys.firstOrNull() ?: break
      entries.remove(oldest)
    }
  }

  /**
   * 请求作废（失败 / 被取消）：只摘掉「在飞」标记，**不写值**。
   *
   * ⚠️ 不清这个标记的话，换代时被取消的那次请求会把键永久钉在 `loading` 里，
   * 之后 [beginLoad] 恒返回 false ⇒ 那个文件夹再也换不了图。
   */
  @Synchronized
  fun abort(folderId: String) {
    loading.remove(folderId)
  }
}

/**
 * 「全部」分类下按媒体库类型限定条目类型。
 *
 * Emby 的 Recursive 查询在不指定类型时会把季、集、文件夹一起返回，
 * 列表会变得很杂；官方客户端的做法就是按库类型取「顶层条目」。
 * 返回 null 表示不限制类型（未知 / 混合 / 家庭视频库）。
 */
private fun allItemTypesFor(collectionType: String?): List<String>? =
  when (collectionType?.lowercase()) {
    "movies" -> listOf("Movie")
    "tvshows" -> listOf("Series")
    "music" -> listOf("MusicAlbum")
    "musicvideos" -> listOf("MusicVideo")
    "boxsets" -> listOf("BoxSet")
    // 家庭视频库不能按条目类型卡：Emby 把这类库的内容存成 Movie / Episode
    // （MediaType=Video），库里根本没有 Type=Video 的条目 —— 线上 12741 条里
    // Video 类型为 0，传 IncludeItemTypes=Video 一条都取不到，就是「骨架屏转不停」。
    // 「只要视频」交给 mediaTypesFor 的 MediaTypes=Video（同一库返回 10615 条）。
    "homevideos" -> null
    "photos" -> listOf("PhotoAlbum")
    "books" -> listOf("Book")
    else -> null
  }

/**
 * 「全部」这类视图要传给服务端的 `MediaTypes`（Emby 的媒体形态口径）。
 *
 * 和 [allItemTypesFor] 不是一回事：那是**条目类型**（Movie / Episode …），
 * 这是**媒体形态**（Video / Audio / Photo / Book）。库里混进来的音频、图片、
 * 电子书，条目类型可能仍在白名单里，但 MediaType 一定不是 Video ——
 * 所以「只要视频」必须两个口径一起传，缺一个就剔不干净。
 *
 * @param includeItemTypes 剧集下钻时指定的层级类型（Season / Episode），优先于库类型
 * @return null 表示不限制（容器类视图本来就没有 MediaType）
 */
private fun mediaTypesFor(collectionType: String?, includeItemTypes: List<String>?): List<String>? {
  // 下钻层级优先：单集是可播放的视频；季是容器，没有 MediaType
  if (includeItemTypes != null) {
    return if (includeItemTypes.all { it.equals("Episode", ignoreCase = true) }) {
      listOf("Video")
    } else {
      null
    }
  }
  return when (collectionType?.lowercase()) {
    "movies", "homevideos", "musicvideos", "mixed" -> listOf("Video")
    "music" -> listOf("Audio")
    "photos" -> listOf("Photo")
    "books" -> listOf("Book")
    // 剧集库的顶层是 Series、合集库是 BoxSet —— 都是容器，MediaType 为空，
    // 传 Video 会把整个列表剔空，所以这两种不传
    "tvshows", "boxsets" -> null
    // 未知 / 混合库按视频处理：这类库基本都是视频，且用户要的就是「只要视频」
    else -> listOf("Video")
  }
}

/**
 * 给一批条目补「中文字幕」命中标记 —— **只标注，不筛除**。
 *
 * 为什么放在数据层而不是卡片里：
 * 1. 判定要看 `Path` / `MediaSources[].Path`，这两个字段本来就在 [EmbyItemFields.CORE]
 *    里随 /Items 一起返回，所以这一步是**零额外请求**的纯本地计算；
 * 2. 一次回来是一整页（100 条），在后台线程整页扫一遍，比让每个卡片自己去扫便宜；
 * 3. 结果按 itemId 落进 `chineseHits`，与「中文字幕」筛选、进程内缓存共用同一份 ——
 *    用户打开筛选时不用再算第二遍，卡片丝带和筛选命中也永远一致。
 *
 * ⚠️ 调用方必须在 IO / Default 线程上调用（正则扫描是纯 CPU 活）。
 * 返回值只包含命中的条目；未命中的不占 key，渲染侧用 `chineseHits[item.Id]` 取即可。
 */
private fun annotateChineseSubtitles(items: List<EmbyItem>): Map<String, ChineseSubtitleHit> {
  val out = HashMap<String, ChineseSubtitleHit>(items.size / 4 + 1)
  for (item in items) {
    val id = item.Id ?: continue
    ChineseSubtitleFilter.hitOf(item)?.let { out[id] = it }
  }
  return out
}

private fun itemSubtitle(item: EmbyItem): String? {
  val year = item.ProductionYear
  val count = item.ChildCount
  return when (item.Type) {
    "Series" -> count?.let { "$it 季" }
    "Season" -> count?.let { "$it 集" }
    else -> year?.toString()
  }
}

/**
 * 卡片副标题 + 「中文字幕」命中标记。
 *
 * 把命中的标记（配置里的原文，如 `-C`）标在卡片上：一眼能看出这条为什么被筛出来，
 * 也能顺便验证自己配的标记有没有误伤。
 */
private fun itemSubtitleWithMark(
  item: EmbyItem,
  chineseHit: ChineseSubtitleHit?,
): String? {
  val base = itemSubtitle(item)
  val mark = chineseHit?.marker?.takeIf { it.isNotBlank() }?.let { "中字 $it" } ?: return base
  return if (base.isNullOrBlank()) mark else "$base · $mark"
}

private const val PAGE_SIZE = 100

/**
 * 「正在打开」遮罩的兜底时限（毫秒）。
 *
 * 正常路径靠宿主 `ON_STOP` 撤层（见 `randomLaunching`）；这个超时只兜「播放页根本没起来」
 * 的异常：服务端拒绝起播、内核初始化失败、系统拦掉 `startActivity` 之类，那时 `ON_STOP`
 * 永远不会来，遮罩会把整页锁死。取 12 秒 —— 比取数 + 起播探活 + 播放页冷启动的
 * 正常耗时宽出一截，又短到用户还愿意等。
 */
private const val RANDOM_OVERLAY_SAFETY_MS = 12_000L

/**
 * 「文件夹最新添加时间」递归扫描要的字段。
 *
 * 只要三样：**属于哪个目录**（`Path` 优先、`ParentId` 兜底）和**什么时候入库**
 * （`DateCreated`）。刻意不用 [app.marlboroadvance.mpvex.domain.emby.EmbyItemFields.CORE] —— 它带着 `MediaSources` /
 * `People` / `Overview`，一页两百条时响应体能大出十倍，而这三样一个字都用不上。
 *
 * ⚠️ `Path` 必须显式索取：Emby 不带 Fields 时默认不返回它，
 * 缺了它归因就只剩下 `ParentId` 这条只能认直接子项的路。
 */
private const val FOLDER_LATEST_FIELDS = "DateCreated,Path,ParentId"

/**
 * 「文件夹最新添加时间」递归扫描要拉回来的**条目类型**。
 *
 * 为什么是一份固定的宽口径，而不是按媒体库类型收窄（`allItemTypesFor`）：
 *  · 剧集库里「一部剧」是 `Series`，它的 `DateCreated` 只在**首次入库**时写一次，
 *    之后往某一季里加新集完全不变 ⇒ 拿 Series 算时间，永远是建库那天，
 *    越加新片越沉底。真正随「加片」变动的是 `Episode`。
 *  · 电影库只认 `Movie` 会漏掉同目录下的自制视频 / 花絮（`Video` / `Episode`），
 *    那些目录会被算成「没有时间」而垫到最后。
 *  · 合集（`BoxSet`）与音乐专辑（`MusicAlbum`）自己也是容器，但它们的
 *    `DateCreated` 在有新成员进入时会更新，属于有效的「最近有新增」信号。
 *
 * `Photo` / `PhotoAlbum` 不在这里：照片库的目录顺序语义与视频不同，
 * 而且照片条目数量级极大，拉全会让提前终止彻底失效。
 *
 * 容器条目（`Series` / `Season` / `BoxSet`）的 `Path` 恒等于它自己的目录路径，
 * 按 [isUnderPath] 的「不含自己」判定不会归进任何子目录，因此混在结果里无害。
 */
private val FOLDER_LATEST_MEDIA_TYPES =
  listOf(
    "Movie",
    "Episode",
    "Video",
    "Series",
    "Season",
    "BoxSet",
    "MusicVideo",
    "MusicAlbum",
  )

/**
 * 「文件夹最新添加时间」排序时，一次性拉全「这一层的直接子目录」的每页条数。
 *
 * 与网格分页的 [PAGE_SIZE] 是两码事：那边 100 是为了滚动体验（首屏要快），
 * 这边只是要一份 Id 清单，一页多点反而更省事 —— 几百个目录的库一发就拉完，
 * 不必跟着网格一页页滚。
 *
 * ⚠️ 这不是「上限」而是「目标」：超过这么多目录的极端库会只拿到前 N 个。
 * 这时**不会退化成一片乱序** —— `applyFolderLatestOrder` 把没进清单的目录
 * 按原顺序垫在后面，拿到清单的那部分仍然是排好的（见其 KDoc）。
 */
private const val FOLDER_LAYER_PAGE_SIZE = 500

/**
 * 「文件夹最新添加时间」增量结果的刷新间隔。
 *
 * 每算完一个子目录就把部分结论推给界面会让网格频繁重组（目录多时几十次），
 * 滚动会发涩。400ms 一次足够让用户看到顺序在动，又不至于抖。
 * 最终结论那一次不受此限制（必刷）。
 */
private const val FOLDER_LATEST_PUBLISH_INTERVAL_MS = 400L

/**
 * 拉子目录清单时要的字段。
 *
 * 只要三样：**Id**（排序结论按 Id 记）、**Path**（把媒体归到它名下）、
 * **Name / Type**（`isFolderLike` 判容器、网格 key 兜底）。与
 * [FOLDER_LATEST_FIELDS] 分开写是因为这里**绝不能**要 `DateCreated`：
 * 目录自己的入库时间是「这个目录被扫描到的时刻」，拿它排序就是本功能要解决的误解。
 */
private const val FOLDER_LAYER_FIELDS = "SortName,Path"

/** 枚举名 → [EmbyCardStyle]，取值异常时回退到海报样式 */
private fun embyCardStyleFromName(name: String): EmbyCardStyle =
  EmbyCardStyle.entries.firstOrNull { it.name == name } ?: EmbyCardStyle.POSTER

/**
 * 媒体库列表的进程内缓存，按「库 + 分类 + 排序 + 搜索词」分桶。
 *
 * 媒体库页在导航离开后会被销毁重组，如果每次都重新请求，从详情页 / 播放器返回
 * 时列表就会闪一下、跳回顶部。这里把结果和滚动位置一起缓存：
 * - [putItems] 在加载成功后写入，[putScroll] 在离开页面时写入；
 * - 页面首屏命中缓存时直接复用，不发起请求；
 * - 用户下拉刷新或改动筛选条件（key 变化）时照常重新拉取。
 *
 * 仅做进程内缓存、不落盘 —— 重启 App 后重新拉取是符合预期的。
 */
internal object EmbyLibraryCache {
  private const val MAX_ENTRIES = 16

  class Entry {
    var items: List<EmbyItem> = emptyList()
    var totalCount: Int = 0
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
    /**
     * itemId → 「中文字幕」命中标记。
     *
     * 拉页时对**每一页**都算（不只是开筛选的时候）—— 卡片左上角的丝带靠它，
     * 缓存里一起存下来，从详情页返回时不用重算。
     */
    var hits: Map<String, ChineseSubtitleHit> = emptyMap()
    /** 全量扫描已扫过的条目数（普通分页时不用） */
    var scannedCount: Int = 0
    /**
     * 普通分页已向服务端消耗的条数（续页 StartIndex 用）。
     *
     * 必须与 items.size 分开存：客户端过滤 / 去重会让后者小于真实消耗，
     * 恢复列表时若拿 items.size 当游标，返回后续页会退回到见过的地方重拉。
     */
    var consumedCount: Int = 0
    /** 结果是否完整：扫描中途被打断时是 false，下次进页面要重扫 */
    var complete: Boolean = true
  }

  private val entries = LinkedHashMap<String, Entry>()

  /**
   * 最近一次删除的媒体 Id（快照状态）。
   *
   * 媒体库页的组合在详情页压栈期间可能仍然存活，光改缓存里的 Entry 不会让它
   * 重组 —— 列表读这个快照状态做渲染时剔除，删除后返回立即生效。
   */
  var lastRemovedItemId: String? by androidx.compose.runtime.mutableStateOf(null)
    private set

  @Synchronized
  fun get(key: String): Entry? = entries[key]

  @Synchronized
  fun putItems(
    key: String,
    items: List<EmbyItem>,
    totalCount: Int,
    hits: Map<String, ChineseSubtitleHit> = emptyMap(),
    scannedCount: Int = 0,
    consumedCount: Int = 0,
    complete: Boolean = true,
  ) {
    val entry = entries.getOrPut(key) { Entry() }
    entry.items = items
    entry.totalCount = totalCount
    entry.hits = hits
    entry.scannedCount = scannedCount
    entry.consumedCount = consumedCount
    entry.complete = complete
    touch(key, entry)
  }

  @Synchronized
  fun putScroll(
    key: String,
    index: Int,
    offset: Int,
  ) {
    val entry = entries.getOrPut(key) { Entry() }
    entry.scrollIndex = index
    entry.scrollOffset = offset
    touch(key, entry)
  }

  /**
   * 从所有缓存的分桶里移除已删除的媒体。
   *
   * 详情页删除成功后调用：媒体库页返回时直接复用缓存（不重新请求），
   * 不同步剔除的话，被删掉的条目还会留在列表里。
   */
  @Synchronized
  fun removeItem(itemId: String) {
    entries.values.forEach { entry ->
      if (entry.items.any { it.Id == itemId }) {
        entry.items = entry.items.filterNot { it.Id == itemId }
        entry.totalCount = (entry.totalCount - 1).coerceAtLeast(0)
        if (entry.hits.containsKey(itemId)) entry.hits = entry.hits - itemId
      }
    }
    lastRemovedItemId = itemId
  }

  /**
   * 就地替换某条媒体的缓存快照。
   *
   * 媒体库长按合并后，被保留的那条 ItemId 不变，但 MediaSources / UserData 可能已经
   * 被 Emby 改过；不同步的话，从详情页返回或换筛选条件命中缓存时卡片还是旧数据。
   */
  @Synchronized
  fun replaceItem(item: EmbyItem) {
    val id = item.Id ?: return
    entries.values.forEach { entry ->
      if (entry.items.any { it.Id == id }) {
        entry.items = entry.items.map { if (it.Id == id) item else it }
      }
    }
  }

  /**
   * 整片作废所有分桶缓存。
   *
   * 「撤销演职员合并」时用：合并那会儿把被并掉的演员卡从各分桶里 [removeItem] 掉了，
   * 撤销之后它们**又回到作品里**，但缓存里已经没有它们，光靠 `removeItem` 的
   * 单向剔除救不回来 —— 只能整片丢掉，让下次进页面重新拉。
   * 代价是回库时会重新请求一次（可接受：撤销本来就是低频操作）。
   */
  @Synchronized
  fun clear() {
    entries.clear()
    lastRemovedItemId = null
  }

  /**
   * 同步某条媒体的收藏状态到所有缓存分桶。
   *
   * 卡片上的快捷收藏只改了当前列表的组合状态，换个筛选条件（cacheKey 变）重新进列表
   * 时会从缓存取值 —— 缓存不同步的话，红心会「弹回」未收藏。这里把每个分桶里
   * 同 Id 的条目就地替换成新状态。
   */
  @Synchronized
  fun updateFavorite(
    itemId: String,
    isFavorite: Boolean,
  ) {
    entries.values.forEach { entry ->
      if (entry.items.any { it.Id == itemId }) {
        entry.items =
          entry.items.map { item ->
            if (item.Id == itemId) {
              item.copy(
                UserData = (item.UserData ?: EmbyUserData()).copy(IsFavorite = isFavorite),
              )
            } else {
              item
            }
          }
      }
    }
  }

  /**
   * 查某条媒体在缓存里的收藏状态。
   *
   * 卡片心形的点击回调可能比列表状态晚一拍（或拿到旧快照），用它兜底取真实状态，
   * 避免「明明已收藏、却还按收藏方向再发一次请求」——那就是「取消不掉收藏」的成因。
   * 缓存里根本没有这条时返回 null，由调用方决定退回哪个值。
   */
  @Synchronized
  fun favoriteStateOf(itemId: String): Boolean? {
    entries.values.forEach { entry ->
      entry.items.firstOrNull { it.Id == itemId }?.let { return it.UserData?.IsFavorite ?: false }
    }
    return null
  }

  /** 最近使用的挪到末尾，超出上限时淘汰最久未使用的 */
  private fun touch(
    key: String,
    entry: Entry,
  ) {
    entries.remove(key)
    entries[key] = entry
    while (entries.size > MAX_ENTRIES) {
      val oldest = entries.keys.firstOrNull() ?: break
      entries.remove(oldest)
    }
  }
}

/**
 * 「中文字幕」判定已全部挪到 [ChineseSubtitleFilter]（domain/emby）：
 * 标记列表可配置、正则预编译、结果带缓存、并按「顶层 Path + 每条 MediaSource 的 Path」
 * 多候选路径判定。这里不再保留旧的「只看文件名 token」实现 —— 那套规则漏在两点：
 * 1. 只匹配末段文件名，标记只写在目录名的条目全部筛不出来；
 * 2. 走的是「切 token 后整词比较」，`HMN-864-C` 之后若还有别的段落就命中不到。
 */

