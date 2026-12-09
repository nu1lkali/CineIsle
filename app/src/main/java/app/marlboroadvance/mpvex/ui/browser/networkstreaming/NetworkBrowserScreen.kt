package app.marlboroadvance.mpvex.ui.browser.networkstreaming

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.marlboroadvance.mpvex.domain.network.NetworkConnection
import app.marlboroadvance.mpvex.domain.network.NetworkFile
import app.marlboroadvance.mpvex.domain.network.NetworkFileType
import app.marlboroadvance.mpvex.domain.network.isArchive
import app.marlboroadvance.mpvex.domain.network.isPhoto
import app.marlboroadvance.mpvex.domain.network.isVideoFile
import app.marlboroadvance.mpvex.domain.network.type
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.BrowserPreferences
import app.marlboroadvance.mpvex.preferences.FolderViewMode
import app.marlboroadvance.mpvex.preferences.NetworkGroupMode
import app.marlboroadvance.mpvex.preferences.NetworkSortType
import app.marlboroadvance.mpvex.preferences.SortOrder
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.presentation.components.pullrefresh.PullRefreshBox
import app.marlboroadvance.mpvex.presentation.components.pullrefresh.PullRefreshGridBox
import app.marlboroadvance.mpvex.repository.NetworkRepository
import app.marlboroadvance.mpvex.ui.browser.LocalNavigationBarHeight
import app.marlboroadvance.mpvex.ui.browser.components.NetworkSearchField
import app.marlboroadvance.mpvex.ui.browser.components.rememberSheetContentScrollGuard
import app.marlboroadvance.mpvex.ui.browser.states.BrowserSkeletonGrid
import app.marlboroadvance.mpvex.ui.browser.states.BrowserSkeletonRows
import app.marlboroadvance.mpvex.ui.browser.cards.NetworkFolderCard
import app.marlboroadvance.mpvex.ui.browser.cards.NetworkMediaCard
import app.marlboroadvance.mpvex.ui.browser.cards.NetworkOtherFileRow
import app.marlboroadvance.mpvex.ui.browser.cards.NetworkPhotoRow
import app.marlboroadvance.mpvex.ui.browser.cards.NetworkVideoCard
import app.marlboroadvance.mpvex.ui.browser.components.BrowserTopBar
import app.marlboroadvance.mpvex.ui.browser.selection.SelectionState
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.clients.SearchCapability
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.clients.SearchHit
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.ops.ArchiveDecompressDialog
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.ops.FolderPasswordDialog
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.ops.NetworkFolderPickerSheet
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.ops.NetworkOpProgressDialog
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.ops.NetworkTransferMode
import app.marlboroadvance.mpvex.ui.browser.emby.components.VideoFeedIcon
import app.marlboroadvance.mpvex.ui.browser.states.EmptyState
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.download.NetworkDownloadBarHost
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.download.NetworkDownloadCenter
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.properties.DirSizeUiState
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.properties.NetworkFilePropertiesOverlay
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.upload.NetworkUploadCenter
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.upload.UploadProgressPill
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.toolbox.NetworkToolboxSheet
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.upload.NetworkUploadSheet
import app.marlboroadvance.mpvex.ui.preferences.PreferencesScreen
import app.marlboroadvance.mpvex.ui.theme.LocalCardCorner
import app.marlboroadvance.mpvex.ui.utils.LazyGridSideScrollbar
import app.marlboroadvance.mpvex.ui.utils.LazyListSideScrollbar
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import app.marlboroadvance.mpvex.ui.utils.ScrollToTopOnOrderChange
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import kotlin.math.roundToInt

/**
 * 网络共享目录浏览页（SMB / WebDAV / FTP 二级页面）。
 *
 * 与旧版「只有文件夹 + 视频两个 section」的差异（混合内容改造）：
 * - **四分法**：文件夹 / 图片 / 视频 / 其他（字幕、nfo）。SMB、WebDAV 目录
 *   经常是混合内容，旧版按 mimeType 过滤直接把照片全滤掉了。
 * - **网格视图**（默认）：统一卡型 [NetworkMediaCard]，文件夹在前、
 *   照片与视频混合按名称排；右上角类型小角标。OTHER 在网格里不渲染。
 * - **列表视图**：分 section（文件夹 / 图片 / 视频 / 其他），
 *   照片走 [NetworkPhotoRow]，其他文件走 [NetworkOtherFileRow]。
 * - **视图模式与本地文件夹浏览共用同一偏好**（[FolderViewMode]）：
 *   用户在「本地」里选的网格/列表，这里跟着变，不用学两套。
 * - **文件夹封面**：优先取目录内有服务端海报的视频，其次第一张图片；纯结构目录向下
 *   穿透一层取封面（口径见 `domain/network/FolderCoverSelector.kt`）。懒加载 + 预热 + 三级
 *   缓存（VM 本页 Map → Repository 内存 LRU → Room 持久表），可在设置里关闭。
 * - **排序**（内容区控制条）：名称 / 时间 / 大小 / 类型 / 随机多维度，
 *   一个 chip（图标 + 维度名 + ↑/↓）点开下拉菜单换维度，范式对齐 Emby 媒体库
 *   （[SortMenu]）：选中项标签 append 方向 + 主色高亮、不单列方向选项、
 *   再点一次已选中项 = 只翻方向；切维度走自然方向。
 * - **类型筛选**（内容区控制条）：单个「筛选」按钮点开小窗勾选
 *   （显示文件夹 / 显示图片 / 显示媒体，「显示全部」= 三项全开的派生态），
 *   多选不关窗；有筛选生效时按钮主色高亮。字幕 / nfo 等其他文件只在列表视图出现，
 *   不受这三项管。
 * - **本地搜索**（顶栏放大镜）：对当前目录已拉到的内容按名称过滤，零请求。
 *   **按「连接 + 目录」记住上一次的搜索词**，点放大镜直接带进输入框（灰字显示，可即时修改），
 *   不同文件夹页面各记各的，互不共享。
 * - **顶栏标题 = 当前文件夹名**（根目录退化为连接名），过长自动截断；
 *   标题用**小两档字号（20sp，`compactTitle`）**—— 标题常年是长文件夹名、
 *   右侧又挂着几个图标，24sp 会把它们挤在一起。
 * - **点标题 → 「跳转到」导航弹窗**（[PathNavigatorSheet]）：列出 根目录 → 当前目录
 *   的全部层级，点任意一层直达；当前层打勾。**点标题不再切换深浅色**（该页让位给导航）。
 * - **顶栏「更多」菜单**（[BrowserTopBar.additionalActions]）：回到首页（一键回网络模块首页）、
 *   收藏当前目录（切完弹 toast）、随机播放（视频 / 图片二选一）、**视界流播放**（仿抖音竖屏
 *   连播）、**穿透子文件夹**（勾选项，作用于随机播放视频、视界流、随机播放图片三项）、
 *   视图切换，全部收在竖三点里
 *   —— 顶栏常驻图标只有「更多 / 搜索 / 设置」，宽度留给文件夹标题。
 * - **文件夹长按菜单**：属性 / 下载 / 收藏之外，目录项多一项「视界流播放」——
 *   从被长按的那层起抽片，与顶栏同名项共用链路；可写协议下另有「上传文件到此目录」，
 *   把本地文件直接送进这一层。文件项不出现这两项。
 * - **视频点击即播**：不起详情页，直接走 mpv 队列播放（[NetworkBrowserViewModel.playVideos]）。
 * - **照片点击进查看器**：[NetworkPhotoViewerScreen]（缩放 / 保存 / 幻灯片）。
 */
@Serializable
data class NetworkBrowserScreen(
  val connectionId: Long,
  val connectionName: String,
  val currentPath: String = "/",
) : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    // 穿透模式抽图片要逐层列目录（异步），菜单点击只是发起点
    val scope = rememberCoroutineScope()

    val viewModel: NetworkBrowserViewModel =
      viewModel(
        key = "NetworkBrowser_${connectionId}_$currentPath",
        factory =
          NetworkBrowserViewModel.factory(
            context.applicationContext as android.app.Application,
            connectionId,
            currentPath,
          ),
      )

    val files by viewModel.files.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val isCurrentFavorite by viewModel.isCurrentFavorite.collectAsState()
    val folderCovers by viewModel.folderCovers.collectAsState()
    val sortType by viewModel.sortType.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val groupMode by viewModel.groupMode.collectAsState()
    val typeGrouped by viewModel.typeGrouping.collectAsState()
    // 时间桶的先后：只有「用户明确选了修改时间升序」才翻成旧→新。
    // 桶本身是按 lastModified（修改时间）切的（见 groupNetworkFilesByPeriod），
    // 所以判据只认 Date（修改时间）这一档 —— 选创建时间/最近添加时间时，
    // 桶的时间轴仍是 mtime，翻桶方向会与「按什么排」对不上，故保持新→旧。
    val bucketAscending = sortType == NetworkSortType.Date && sortOrder.isAscending
    // 「动过排序」的计数（每次有效排序操作 +1，含随机换种子那种值不变的）
    val sortChangeTick by viewModel.sortChangeTick.collectAsState()
    // 当前协议是否支持重命名 / 删除（目前只有 AList）—— 决定卡片挂不挂长按
    val supportsWrite by viewModel.supportsWrite.collectAsState()
    // 本连接已收藏的目录路径（长按菜单里的星形状态）。与列表同源刷新
    val favoritePaths by viewModel.favoritePaths.collectAsState()
    // 整理工具箱的执行状态（挂在 ViewModel 上：抽屉关掉，任务照跑）
    val toolProgress by viewModel.toolProgress.collectAsState()
    // 批量重命名的规则链：挂在 ViewModel 上，抽屉关掉再开 / 换目录 / 重启都还在
    val renameBook by viewModel.renameBook.collectAsState()

    // 目录访问密码提示（AList 加密目录）。非 null 就弹输入框，见 [FolderPasswordDialog]
    val folderPasswordPrompt by viewModel.folderPasswordPrompt.collectAsState()

    // 压缩包在线解压：对话框状态 + 服务端支持的格式（拿不到时用本地表兜底）
    val archiveState by viewModel.archiveState.collectAsState()
    val archiveExtensions by viewModel.archiveExtensions.collectAsState()

    // 两步验证码提示（进入浏览页时才登录撞上 2FA 的那条路径），见 [OtpCodeDialog]
    val otpPrompt by viewModel.otpPrompt.collectAsState()

    // ── 服务端全库搜索（AList 索引）──
    // 与本地搜索是两条独立链路：本地只过滤当前目录、零请求；这条发 /api/fs/search。
    // 只有能力探测为 Available 才给入口，其余协议 / 未开索引保持原界面完全不变。
    val searchCapability by viewModel.searchCapability.collectAsState()
    val serverSearchState by viewModel.serverSearch.collectAsState()
    // 是否处在「全库搜索结果态」。true 时整块内容区换成 ServerSearchResults，
    // 常规浏览（筛选 / 排序 / 双栏 / 多选 / 卡片长按）一律不参与，避免任何回归。
    var serverSearchActive by remember { mutableStateOf(false) }

    // 视图模式：与本地文件夹浏览共用同一偏好（AlbumView=网格 / FileManager=列表）
    val browserPreferences = koinInject<BrowserPreferences>()
    val folderViewMode by browserPreferences.folderViewMode.collectAsState()
    val isGridView = folderViewMode == FolderViewMode.AlbumView
    // 「随机播放视频 / 视界流」是否穿透子文件夹（⋮ 菜单里的勾选项，持久化）
    val drillDown by browserPreferences.networkRandomDrillDown.collectAsState()

    // 文件夹封面开关 + 网格标题行数（设置 → 网络浏览）
    val folderCoverEnabled by browserPreferences.folderCoverEnabled.collectAsState()
    val gridTitleLines by browserPreferences.networkGridTitleLines.collectAsState()
    val titleMaxLines = gridTitleLines.maxLines

    // UI State
    val isRefreshing = remember { mutableStateOf(false) }

    // ── 「正在打开」整页加载层（v170）──
    // 点条目之后、目标真正起来之前有一段**看得见但没反馈**的空窗：
    //  · 文件夹：新页面要发请求列目录（慢盘 / 大目录尤其明显）；
    //  · 图片：查看器要拉原图；
    //  · 视频：`playVideos` 要对整个目录的每个视频算播放地址再拉起播放器。
    // 这段时间原来页面一点动静都没有，表现就是「点了没反应，是不是没点中」。
    //
    // 范式**照抄 Emby 详情页**的「正在打开播放器」层：整页居中一枚 96dp 的
    // `AppLoadingIndicator` —— 同一个全局入口，所以「外观 → 加载动画」
    // （含大小缩放）在这里一样生效，两处观感完全一致。
    var opening by remember { mutableStateOf(false) }

    // 统一的「开始打开」入口：置位 + **兜底超时复位**。
    // ⚠️ 超时只是最后一道网，不是主复位手段：
    //    视频那条链路由 `playVideos(onFinished = …)` 给准信（拉起/失败/取消都会回调），
    //    文件夹 / 图片换页时本页组合被销毁、remember 自然归零。
    //    所以这个 10 秒只在「两条路都没发生」时兜住（异常 / 播放器没起来），
    //    绝不留一个永远转的圈。
    // ⚠️ 别把它调回 3 秒：3 秒一到就摘，而排队解析还没收工 —— 用户看到的是
    //    「加载动画先消失、然后又等很久才弹出播放器」，正是 v170 首版的问题。
    fun beginOpening() {
      opening = true
      scope.launch {
        delay(10_000)
        opening = false
      }
    }

    // ⭐ 滚动位置 state 提升到本页顶层持有（网格/列表各建一个，按视图模式选用）。
    //     为什么不放进 Grid/List 内部：保存要挂在「本页组合被销毁」上，恢复要等
    //     条目落位后由本页统一驱动 —— 两头都在这一层最稳，且两个视图能共用一套逻辑。
    //     `rememberLazyGridState()` 内部是 `rememberSaveable`，框架那条保存恢复链
    //     （SaveableStateHolder + 异步 loadFiles）不稳，具体见
    //     [NetworkBrowserViewModel.scrollPositions] 的 KDoc —— 所以这里自己做一份。
    val networkGridState = rememberLazyGridState()
    val networkListState = rememberLazyListState()

    // 保存：本页组合销毁时记下当前位置。
    // 什么时候会销毁：nav3 的 NavDisplay **只组合栈顶 entry** —— 进照片查看器 /
    //    播放器时本页被盖住，组合即被销毁（用户「返回后位置丢了」的根因）。
    // ⚠️ 只在还留在返回栈里时才记：被 pop 意味着「离开这个目录」，下次从零进来
    //    应停在顶部；被盖住才需要「回来还在原位」。用实例身份（===）判，不用
    //    结构相等 —— data class 的 equals 会把同路径的不同 entry 判成相等。
    val selfEntry = this
    DisposableEffect(selfEntry) {
      onDispose {
        if (backstack.any { it === selfEntry }) {
          val index =
            if (isGridView) networkGridState.firstVisibleItemIndex
            else networkListState.firstVisibleItemIndex
          viewModel.saveScrollPosition(connectionId, currentPath, index)
        }
      }
    }

    // 恢复：从查看器/播放器返回时本页是**全新组合**（框架恢复不稳，见上）——
    // 有记录就等条目真正落位后显式滚过去，覆盖框架可能恢复出的任何旧值。
    // ⚠️ 必须等 `totalItemsCount > 0`：空列表上 scrollToItem 会被 clamp 成 0，
    //    等数据到位也回不去（loadFiles 虽不清空旧列表，但首帧布局可能还没出）。
    // ⚠️ `LaunchedEffect(Unit)` 每次全新组合都会跑一次：没有记录时直接返回，
    //    不影响正常进目录 / 下拉刷新 / 旋屏（旋屏后 VM 重建、map 为空，走框架恢复）。
    // ⚠️ 两个 state 没有共同父类带 scrollToItem（LazyGridState/LazyListState 各自独立），
    //    只能按视图模式分开写。
    LaunchedEffect(Unit) {
      val saved = viewModel.getScrollPosition(connectionId, currentPath)
      if (saved <= 0) return@LaunchedEffect
      if (isGridView) {
        snapshotFlow { networkGridState.layoutInfo.totalItemsCount }.first { it > 0 }
        if (networkGridState.firstVisibleItemIndex != saved) {
          networkGridState.scrollToItem(saved)
        }
      } else {
        snapshotFlow { networkListState.layoutInfo.totalItemsCount }.first { it > 0 }
        if (networkListState.firstVisibleItemIndex != saved) {
          networkListState.scrollToItem(saved)
        }
      }
      // 恢复完成即清掉：之后用户再进查看器会重新记，不会拿到过期位置
      viewModel.clearScrollPosition(connectionId, currentPath)
    }

    // 排序一动就回到顶部：重排后若停在原位，用户看到的是「一片不相关的中段条目」，
    // 完全看不出排序结果长什么样。用户明确要求「改完排序就停在第一个项目」。
    // ⚠️ 键是「排序动作计数」而不是排序值 —— 随机换种子时值不变但列表重排了，
    //    那也必须回顶（曾漏掉，反馈）。
    // ⚠️ 回顶**一律**走 [ScrollToTopOnOrderChange]（内部是 requestScrollToItem）：
    //    直接写 `scrollToItem(0)` 会被 LazyGrid/LazyList 的 key 锚定抵掉，画面停在
    //    列表中间 —— 即用户三次反馈的「item(0) 问题」。完整根因与规矩见
    //    `ui/utils/ScrollToTop.kt`。
    //    它同时自带「首次组合不触发」，所以从查看器 / 播放器返回时不会再被弹回顶端
    //    （这就是原先那套「已消费 tick」记账在做的事，现在收进封装里了）。
    ScrollToTopOnOrderChange(
      key = sortChangeTick,
      gridState = networkGridState,
      listState = networkListState,
    )

    // 随机播放下拉菜单（视频 / 图片）
    // 顶栏竖三点「更多」菜单：收藏 / 随机播放 / 视图切换 全收在这里（见下方 additionalActions）
    var showOverflowMenu by remember { mutableStateOf(false) }
    // 「等键盘收完再开菜单」的挂起标记（见 additionalActions 里 IconButton 的 onClick）。
    // 搜索态点「更多」时键盘还在，这时直接开菜单会先按「被键盘压矮的窗口」摆一次位，
    // 键盘收起的瞬间窗口恢复 → 菜单被重新定位 ⇒ 肉眼看到就是「闪一下 / 跳一下」。
    var pendingOverflowMenu by remember { mutableStateOf(false) }
    val imeInsets = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(imeInsets, density, pendingOverflowMenu) {
      if (!pendingOverflowMenu) return@LaunchedEffect
      // IME 收干净的这一刻窗口尺寸才是最终值：此时创建菜单，Popup 只摆一次位，不会再跳。
      // 用 snapshotFlow 观测而不是在组合里直接读 inset —— 键盘动画每帧都会推一次 inset，
      // 在组合里读等于整页（含网格）逐帧重组。
      withTimeoutOrNull(600) {
        snapshotFlow { imeInsets.getBottom(density) }.first { it == 0 }
      }
      // 兜底：极少数 ROM 的 IME inset 动画停下后不归零，不能把菜单永久挂住。
      // 600ms ≈ 键盘收起动画（约 200~300ms）的两倍，正常路径由上面的 first 先返回。
      pendingOverflowMenu = false
      showOverflowMenu = true
    }
    // 长按条目：当前协议支持写操作（AList）时才会有值。
    // actionMenuAnchor = 长按那一刻的**手指坐标（root）**，菜单据此锚定
    // （Emby 媒体库同一手法：气泡菜单出现在手指旁边，而不是屏幕中间的对话框）。
    var actionTarget by remember { mutableStateOf<NetworkFile?>(null) }
    var actionMenuAnchor by remember { mutableStateOf(Offset.Zero) }
    var renameTarget by remember { mutableStateOf<NetworkFile?>(null) }
    var deleteTarget by remember { mutableStateOf<NetworkFile?>(null) }

    // 「跳转到」导航弹窗（点顶栏标题弹出）：把 根目录 → 当前目录 的全部层级列出来，
    // 点任意一层直达 —— 多层级目录里不用再一层层按「上一级」。
    // 参考 AlistClientN 的路径导航弹窗（`file_list_screen.dart#_showPathNavigator`），
    // 并修掉它几处边界问题，见 [PathNavigatorSheet] 的 KDoc。
    var showPathNavigator by remember { mutableStateOf(false) }

    // 上传面板（本地文件 / 文件夹 → AList 目录）。只有支持写操作的协议给入口。
    var showUpload by remember { mutableStateOf(false) }
    // 上传落点：null = 本页当前目录（顶栏 ⋮ 菜单的语义）；文件夹长按入口填
    // 「被长按目录的 路径 to 显示名」，于是上传直接落到那个文件夹里。
    var uploadTargetDir by remember { mutableStateOf<Pair<String, String>?>(null) }

    // 当前（或最近一次）上传批次：底栏那条「最小化进度」读它。
    // 队列是进程级的，所以面板关掉、甚至离开这一页，这个值照样在更新。
    val uploadBatch by NetworkUploadCenter.batch.collectAsState()

    // 新建文件夹的输入框（与「重命名」同一套：输入框 + 确认）
    var showNewFolder by remember { mutableStateOf(false) }

    // 整理工具箱抽屉（按类型归类 / 提取并整理 / 清理空目录 …）。
    // 只有 AList 有写接口，入口跟「上传」「新建文件夹」同一条 supportsWrite 门禁。
    var showToolbox by remember { mutableStateOf(false) }

    // ── 多选（批量复制 / 移动 / 删除）──
    // ⭐ 为什么要**独立的 selectionMode**，而不是照 Emby 那样「选中集非空 = 在多选态」：
    //    多选态的入口必须能在「一个都没选」时成立。⋮ 菜单里的「批量选择」就是要
    //    「先进场、再逐条挑」（从零开始挑才是批量操作的常态）；若模式由选中集派生，
    //    这个入口点下去必然是「没反应」——只能先替你选一个，那是替用户做决定。
    //    因此：selectionMode 是显式的开关，selection 只是它的内容。
    var selectionMode by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf(SelectionState<String>()) }

    // 复制 / 移动的目标目录选择器（null = 关）。值 = 这次要做的动作（复制 or 移动）。
    var pickerMode by remember { mutableStateOf<NetworkTransferMode?>(null) }
    // 这次要搬的条目。**单条与批量共用同一条路** —— 长按菜单里选「复制到…」时
    // 就是 listOf(那一个)，批量时是选中集。分两条路写，重名/自身嵌套那些边界
    // 迟早只在一边修。
    var transferTargets by remember { mutableStateOf<List<NetworkFile>>(emptyList()) }

    // 批量写操作的进行状态（null = 没在跑）。AList 没有中止接口，所以只有进度、没有取消。
    var opLabel by remember { mutableStateOf<String?>(null) }
    var opProgress by remember { mutableStateOf(0 to 0) }

    // 批量删除的二次确认（AList 没有回收站，删了就是没了 —— 与单条删除同一规矩）
    var showDeleteSelected by remember { mutableStateOf(false) }

    // ── 属性面板（右侧抽屉）──
    // null = 收起。属性是**只读**的，所以不设 supportsWrite 门禁 ——
    // SMB / WebDAV / FTP 的用户同样有「这个文件夹多大、它在哪」的疑问。
    var propertyTarget by remember { mutableStateOf<NetworkFile?>(null) }
    // 目录统计状态。⚠️ 换条目时必须清空，否则会把上一个目录的字节数贴到新条目上
    var dirSizeState by remember { mutableStateOf<DirSizeUiState?>(null) }

    // 下载进度（进程级单例：关掉提示条、甚至离开本页，任务照跑）
    val downloadProgress by NetworkDownloadCenter.job.collectAsState()

    // 本地搜索（关键词过滤，纯内存 —— 目录列表本来就是全量一次拉完的）
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // 「上次在**这一层目录**搜过的词」。按 连接 id + 当前目录 各存一份
    // （见 `BrowserPreferences.networkDirSearchQuery`）：不同文件夹页面互不共享，
    // 在 `影片/2024` 搜的词不会跑到 `剧集` 的搜索框里。
    // ⚠️ key 是从这两个值算出来的，用 remember 一起带上 —— 换目录就必须换一个 Preference 对象。
    val searchPref =
      remember(connectionId, currentPath) {
        browserPreferences.networkDirSearchQuery(connectionId, currentPath)
      }
    // 框里这段话是不是「自动带出来的上次搜索」（用户还没改过）。
    // 为 true 时输入框用次要色（灰）显示 —— 与「我现在打的字」在观感上分开；
    // 过滤照常生效（点放大镜本来就是接着上次的词搜）。
    var searchIsHint by remember { mutableStateOf(false) }

    // 类型筛选（显示文件夹 / 显示图片 / 显示媒体）。「显示全部」= 三项全开，
    // 不单独存状态 —— 由这三项推导（勾上全部 ⇒ 三项全勾；取消任一项 ⇒ 全部自动取消）。
    // 字幕 / nfo 等其他文件只出现在列表视图，不受这三项管。
    var showFolders by remember { mutableStateOf(true) }
    var showPhotos by remember { mutableStateOf(true) }
    var showVideos by remember { mutableStateOf(true) }

    // 友好提示 Toast：复用同一个实例、每次先 cancel，连点不排队
    // （与 Emby 媒体库快捷收藏同一手法）
    val toastRef = remember { mutableStateOf<Toast?>(null) }
    fun toast(msg: String) {
      toastRef.value?.cancel()
      toastRef.value = Toast.makeText(context, msg, Toast.LENGTH_SHORT).also { it.show() }
    }

    /** 退出多选（连同清空选中集 —— 两者必须一起动，否则下次进来会带着旧勾选） */
    fun exitSelection() {
      selectionMode = false
      selection = SelectionState<String>()
    }

    /**
     * 跑一次复制 / 移动。
     *
     * 单条（长按菜单）与批量（选中态顶栏）**共用这一个入口**，差别只在
     * [transferTargets] 里放了几个 —— 重名处理、自身嵌套检查都在执行器里，
     * 这里只负责进度与回执。
     */
    fun startTransfer(mode: NetworkTransferMode, dstDir: String) {
      val items = transferTargets
      if (items.isEmpty()) return
      opLabel = "正在${mode.verb} ${items.size} 个条目"
      opProgress = 0 to items.size
      viewModel.transferFiles(
        files = items,
        dstDir = dstDir,
        mode = mode,
        onProgress = { done, total -> opProgress = done to total },
      ) { result ->
        opLabel = null
        toast(result.summaryText(mode.doneVerb))
        // 成功了就退出多选：搬走的条目已经不在本层，留着勾选只会让人以为没生效
        if (result.succeeded > 0 && selectionMode) exitSelection()
        transferTargets = emptyList()
      }
    }

    // 当前目录显示名（查看器标题 / 收藏名 / 顶栏标题同一口径）。
    // ⚠️ 必须走 [networkPathDisplayName]：旧写法 `substringAfterLast('/', "")` 会把
    //    单段路径（第一层，如 volume1）判成空串 ⇒ 顶栏退化显示成连接名，
    //    而再进一层就正常 —— 用户报的就是这个。完整推导见那个函数的 KDoc。
    val dirTitle = networkPathDisplayName(currentPath, connectionName)

    // 是否已在**连接根目录**：根目录再往上就是首页，没有层级可跳 ⇒ 不给导航入口。
    // 用 trim('/') 判，兼容 ""、"//" 这些异常值。
    val atConnectionRoot = currentPath.trim('/').isEmpty()

    // 面包屑：根目录 → 当前目录，逐级累积出完整路径（弹窗列表用）。
    // ⚠️ 先 `trim('/')` 把首尾斜杠归一化再拆 —— 否则「/a/b/」这类尾斜杠会拼出
    //    「/a/b/」并因此匹配不上栈里的「/a/b」（AlistClientN 没做这层归一化）。
    val pathLevels = remember(currentPath, connectionName) {
      val segments = currentPath.trim('/').split('/').filter { it.isNotEmpty() }
      buildList {
        add("/" to "根目录")
        var accumulated = ""
        segments.forEach { segment ->
          accumulated = "$accumulated/$segment"
          add(accumulated to segment)
        }
      }
    }

    // ── 双栏（平板 / 折叠屏展开）──
    // 720dp = 240dp 左栏 + 480dp 内容：再窄两边都不好看，直接回落到单栏。
    // 这一条判据只用「宽度」—— 窄屏（手机）无论如何都不开，满足「自动回落」的要求。
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val dualPaneCapable = screenWidthDp >= 720
    val dualPanePref by browserPreferences.networkDualPane.collectAsState()
    val siblings by viewModel.siblings.collectAsState()
    val protocolLabel by viewModel.protocolLabel.collectAsState()
    // 根目录没有「上一级」，双栏在那儿只会多一块空壳
    val dualPane = dualPaneCapable && dualPanePref && !atConnectionRoot
    // 左栏的列表是一次**额外**的列目录请求，只有真要用双栏时才发
    LaunchedEffect(dualPane) {
      if (dualPane) viewModel.ensureSiblings()
    }
    // 上一级自己的显示名（左栏栏头那行小字）
    val parentLabel =
      remember(currentPath, connectionName) {
        networkPathDisplayName(currentPath.trim('/').substringBeforeLast('/', ""), connectionName)
      }

    // 跳到某一层（面包屑跳转 = **丢弃「前进历史」**，与文件管理器点面包屑同一语义）。
    //
    // ⚠️⚠️ 这里的核心不变量是「**跳完之后按返回，必须回到目标层的父级**」，
    // 而不是「回到跳转前那一层」。曾经的做法是「栈里找不到目标层就 push 一层」，
    // 于是从某个深层目录（中间层从未压栈，例如由「收藏目录」一步跳进去）跳回上层的
    // 某个目录时，栈变成 [..., 深层目录, 上层目录] —— 一按返回又弹回那个深层目录，
    // 用户看到的就是「跳过去了，但返回反向」。
    //
    // 现在分三种情况，顺序不能反：
    //   ① 目标层就在栈里 ⇒ 截断它之上的层（最理想，前进历史被正确丢弃）；
    //   ② 目标层不在栈里 ⇒ 但能确定它的父级路径，且父级在栈里 ⇒ 先截到父级，
    //      再 push 目标层（这样返回 = 父级，语义正确）；
    //   ③ 连父级都定位不到 ⇒ 只能 push（返回会退到跳转前那层，属于无信息时的退让）。
    fun navigateToPath(target: String) {
      fun normalize(path: String) = path.trimEnd('/').ifEmpty { "/" }
      val normalized = normalize(target)
      if (normalized == normalize(currentPath)) return

      fun indexOfPath(path: String): Int {
        val want = normalize(path)
        return backstack.indexOfLast {
          it is NetworkBrowserScreen &&
            it.connectionId == connectionId &&
            normalize(it.currentPath) == want
        }
      }

      val targetIndex = indexOfPath(normalized)
      if (targetIndex >= 0) {
        // ⚠️ 一次性截断，不逐条 removeLast：`NavBackStack` 是 `MutableList<T>` 的类型别名，
        // 每个元素都是被导航器观察的 entry —— 逐条移除等于在同一组合帧里改多次栈，
        // 中间态会各触发一次重组。
        if (backstack.size > targetIndex + 1) {
          backstack.subList(targetIndex + 1, backstack.size).clear()
        }
        return
      }

      // 目标层不在栈里：先看它的父级路径在不在栈里，在的话截到父级再 push。
      // 根目录没有父级，`substringBeforeLast` 会得到空串 —— 那种情况按 ③ 处理。
      val parentPath = normalized.trimEnd('/').substringBeforeLast('/', missingDelimiterValue = "")
      val parentIndex = if (parentPath.isEmpty()) -1 else indexOfPath(parentPath)
      if (parentIndex >= 0) {
        // 截到父级（父级本身留着），后面的 push 就是它的直接子级
        if (backstack.size > parentIndex + 1) {
          backstack.subList(parentIndex + 1, backstack.size).clear()
        }
      }
      // ⚠️ 这里**只 push、绝不把栈弹空**。AlistClientN 的 `_navigateToPath` 先用
      //    `Get.until` 弹栈再判断有没有匹配，路径一旦没匹配上就把整条导航栈弹空了。
      backstack.add(
        NetworkBrowserScreen(
          connectionId = connectionId,
          connectionName = connectionName,
          currentPath = normalized,
        ),
      )
    }

    // 一键回首页（MainScreen = 网络模块首页）。导航栈底永远是 MainScreen，
    // 所以「弹到 size == 1」就是回到首页，与连按返回键等价、只是一步到位。
    fun goHome() {
      // ⚠️ 一次性截断，不能 `while (...) removeLastOrNull()`（理由见 navigateToPath）
      if (backstack.size > 1) backstack.subList(1, backstack.size).clear()
    }

    /**
     * 「返回上一级」= 去**当前目录的父目录**，不是弹历史栈。
     *
     * ## 为什么不能用 `backstack.removeLastOrNull()`
     *
     * 弹栈退的是「上一次看的是哪」，而文件管理器的返回退的是「上一层在哪」。
     * 两者只在「一路下钻」时才重合；一旦用面包屑跳层就会分叉：
     * `a → b → c` 之后点面包屑回到 `a`，此时栈是 `[主屏, a]`（跳层时已丢弃前进历史），
     * 按返回本该去 a 的父级（根），没问题；但如果目标层不在栈里而被 push，
     * 栈里就留下了 `[主屏, c, a]` —— 一按返回又弹回 c，而 a 的父级根本不是 c。
     *
     * 现在统一按**目录层级**算：父目录路径可由 `currentPath` 直接推出（去掉最后一段），
     * 完全不依赖栈里有什么。父级在栈里就截断过去，不在就 push 一层。
     *
     * 根目录（`/`）没有父级 ⇒ 退到主屏（网络模块首页），与文件管理器「返回上级离开盘」
     * 的手感一致。
     */
    fun goToParentPath() {
      fun normalize(path: String) = path.trimEnd('/').ifEmpty { "/" }

      val here = normalize(currentPath)
      val parent = here.substringBeforeLast('/', missingDelimiterValue = "").ifEmpty { "/" }

      if (parent == here) {
        // 已经在盘根：再退就回网络模块首页（等价于原来的弹栈到底）
        if (backstack.size > 1) backstack.subList(1, backstack.size).clear()
        return
      }

      val parentIndex =
        backstack.indexOfLast {
          it is NetworkBrowserScreen &&
            it.connectionId == connectionId &&
            normalize(it.currentPath) == parent
        }
      if (parentIndex >= 0 && parentIndex < backstack.lastIndex) {
        // 父级在栈里 ⇒ 截到它（一次性，别逐条 remove）
        backstack.subList(parentIndex + 1, backstack.size).clear()
      } else if (parentIndex < 0) {
        // 父级不在栈里（例如由「收藏目录」一步进到很深的目录）⇒ 直接 push 父级。
        // 这就是「按层级返回」的好处：栈里没有也不影响返回的正确性。
        backstack.add(
          NetworkBrowserScreen(
            connectionId = connectionId,
            connectionName = connectionName,
            currentPath = parent,
          ),
        )
      }
      // parentIndex == backstack.lastIndex 表示父级就是当前栈顶（理论上不该出现），不做动作
    }

    /**
     * 打开一条全库搜索结果。
     *
     * 结果项的 [NetworkFile.path] 已由 AlistClient 归一成项目内部相对路径，
     * 与列目录产出的 folder.path 同口径 —— 所以文件夹直接拿它当 currentPath 压栈，
     * 播放也直接交给既有的起播链（sign 为空时由 fs/get 回落换签名）。
     *
     * ⚠️ 跳目录前**必须退出结果态**：结果区盖住了常规浏览，留着它用户按返回
     *    会先撞见一份旧搜索结果，而不是新目录的父级。
     */
    fun openServerSearchHit(hit: SearchHit) {
      val file = hit.file
      when {
        file.isDirectory -> {
          serverSearchActive = false
          searchActive = false
          searchQuery = ""
          searchIsHint = false
          viewModel.clearServerSearch()
          beginOpening()
          backstack.add(
            NetworkBrowserScreen(
              connectionId = connectionId,
              connectionName = connectionName,
              currentPath = file.path,
            ),
          )
        }

        file.isVideoFile() -> {
          beginOpening()
          // 单条起播：队列就是它自己。搜索结果没有 sign，起播链会走 fs/get 换签名
          viewModel.playVideos(listOf(file), 0, onFinished = { opening = false })
        }

        file.isPhoto() -> {
          val photos =
            (serverSearchState as? ServerSearchUiState.Content)
              ?.hits
              ?.map { it.file }
              ?.filter { it.isPhoto() }
              .orEmpty()
          beginOpening()
          backstack.add(
            NetworkPhotoViewerScreen(
              connectionId = connectionId,
              connectionName = connectionName,
              dirPath = "",
              photos = photos,
              initialIndex = photos.indexOfFirst { it.path == file.path }.coerceAtLeast(0),
              title = "搜索结果",
            ),
          )
        }

        else -> toast("该类型文件暂不支持从搜索结果直接打开")
      }
    }

    // Load files when connectionId or currentPath changes
    LaunchedEffect(connectionId, currentPath) {
      viewModel.loadFiles()
      // 能力是连接级配置：进这一层顺手问一次（AlistClient 会话内缓存，不会重复发探针）
      viewModel.probeServerSearch()
    }

    // 上传成功 → 重新列一次当前目录。
    // 不这么做的话用户传完关掉面板，列表里什么都没有，会以为没传上去再点一次。
    // ⚠️ 只认本连接的批次：回到首页再进别的连接时，别把别人的完成事件当自己的。
    LaunchedEffect(connectionId) {
      NetworkUploadCenter.completed.collect { uploadedConnectionId ->
        if (uploadedConnectionId == connectionId) viewModel.loadFiles()
      }
    }

    // 返回键：属性面板先关（它是整页高的模态抽屉，用户把它当一层），
    // 其次多选态（用户把它当一层「模式」，按返回该退出来而不是离开目录），
    // 再次搜索态（清词 + 收键盘），最后才退出页面 —— 与 Emby 媒体库同一手势
    BackHandler {
      if (propertyTarget != null) {
        propertyTarget = null
        viewModel.cancelDirSize()
      } else if (selectionMode) {
        exitSelection()
      } else if (serverSearchActive) {
        // 全库搜索结果态：按返回先退回常规浏览（收起搜索框 + 清结果），
        // 再按一次才走本地搜索态 / 退目录 —— 与「搜索是一层」的直觉一致
        serverSearchActive = false
        searchActive = false
        searchQuery = ""
        searchIsHint = false
        viewModel.clearServerSearch()
      } else if (searchActive) {
        searchActive = false
        searchQuery = ""
        searchIsHint = false
      } else {
        // ⚠️ 不是 removeLastOrNull()：返回退的是「上一层目录」而不是历史栈，
        //    理由见 goToParentPath 的 KDoc（点面包屑跳层后两者会分叉）
        goToParentPath()
      }
    }

    // 两级过滤：① 类型（文件夹 / 图片 / 视频，「显示全部」= 三项全开）；
    // ② 搜索词命中名称（大小写不敏感）。空条件 = 全量。
    // remember 带上全部依赖：大目录每次重组都过滤一遍纯浪费，条件不变就直接拿旧结果。
    val visibleFiles = remember(files, showFolders, showPhotos, showVideos, searchQuery) {
      files.filter { file ->
        val typeVisible =
          when {
            file.isDirectory -> showFolders
            file.isPhoto() -> showPhotos
            file.isVideoFile() -> showVideos
            // 字幕 / nfo 等其他文件只出现在列表视图，不受类型筛选影响
            else -> true
          }
        if (!typeVisible) {
          false
        } else if (searchQuery.isBlank()) {
          true
        } else {
          file.name.contains(searchQuery, ignoreCase = true)
        }
      }
    }

    // 封面懒加载触发点：功能开着才传（关了调用方不传 ⇒ 卡片不触发 ⇒ 零额外请求）。
    // VM 侧有缓存 / 在途去重 / 限流，重复调是安全的。
    val coverTrigger: ((String) -> Unit)? =
      if (folderCoverEnabled) viewModel::ensureFolderCover else null

    // 关掉「显示文件夹封面图」时**只把封面换成默认图标，不清空已解析的结果**：
    // 传给卡片一个空 Map 即可 —— VM 里的 `folderCovers` 原样保留，
    // 再次打开时同一批封面立刻回来，零请求（这正是「只做显示开关」的收益）。
    // ⚠️ 别在这里调 ViewModel 的失效 / 清空接口，那会把「切换回来不重复请求」直接毁掉。
    val shownCovers = if (folderCoverEnabled) folderCovers else emptyMap()

    // ── 多选：选中集 & 批量动作 ──

    /**
     * 「确实还在的」选中项。
     *
     * 选中集按 path 记，而列表随时会刷新（写操作完成后 loadFiles、下拉刷新）。
     * 若直接拿选中集去发请求，就会对着**已经不存在的条目**操作 —— 服务端报一堆
     * 「文件不存在」，用户看到的是「删除了一半」。所以每次动作前都按当前可见列表
     * 过滤一遍，只动还在的那些。
     */
    val selectedFiles =
      remember(visibleFiles, selection) { visibleFiles.filter { selection.isSelected(it.path) } }

    /** 批量删除（二次确认之后才调，见下方对话框） */
    fun startDeleteSelected() {
      val items = selectedFiles
      if (items.isEmpty()) return
      opLabel = "正在删除 ${items.size} 个条目"
      opProgress = 0 to items.size
      viewModel.deleteFiles(
        files = items,
        onProgress = { done, total -> opProgress = done to total },
      ) { result ->
        opLabel = null
        toast(result.summaryText("删除"))
        exitSelection()
      }
    }

    // ⚠️ 外面这层 Box 只为**属性面板盖住顶栏**而存在：Scaffold 的 bars 是画在内容
    //    *之上* 的（先 place 内容、再 place topBar），所以面板只要还在内容层里，
    //    就永远顶不到屏幕顶端 —— 只能排到 Scaffold 之后（同一个 Box 里后画的在上）。
    //    （下面 Scaffold 那一大块没有重新缩进：重排等于整文件重写，风险远大于收益。）
    Box(modifier = Modifier.fillMaxSize()) {
    app.marlboroadvance.mpvex.ui.browser.components.ClassicPageScaffold(
      topBar = {
        BrowserTopBar(
          // 顶栏标题 = **当前文件夹名**（根目录退化为连接名）。
          // 以前传的是 connectionName，在服务器里层层往下点时，
          // 左上角永远显示「我的 NAS」这类连接名，看不出当前在哪一层。
          // 名字过长由 BrowserTopBar 的 maxLines=1 + Ellipsis 自动截断。
          title = dirTitle,
          // 标题一直是长文件夹名、右侧又挂着 3~4 个图标 ⇒ 用小两档字号（20sp）留出横向空间。
          compactTitle = true,
          // 点标题 → 打开「跳转到」导航弹窗（列出全部层级，直达任意一层）。
          // 在连接根目录没有可跳的层级，就不接管点击（回落到默认的「切换深浅色」），
          // 也不显示下拉箭头 —— 不给「点了没反应」的死入口。
          onTitleClick = if (atConnectionRoot || selectionMode || serverSearchActive) null else ({ showPathNavigator = true }),
          // ── 多选态 ──
          // 顶栏整套换成 [SelectionTopBar]：左边的 ✕ 退出、标题变成「已选择 x / y」并
          // 点开「全选 / 反选 / 取消全选」，右边是复制 / 移动 / 删除。与 Emby 媒体库、
          // 本地文件夹浏览是**同一个组件**，所以三处观感天然一致。
          isInSelectionMode = selectionMode,
          selectedCount = selection.selectedCount,
          totalCount = visibleFiles.size,
          // 顶栏返回键与系统手势同义：退到「上一层目录」，不是弹历史栈
          onBackClick = { goToParentPath() },
          onCancelSelection = { exitSelection() },
          // 排序不走顶栏：它要常驻又能显示当前状态，放在内容区顶部（见 NetworkSortRow）。
          // 顶栏图标只有 更多 / 搜索 / 设置 三个（「回到首页」收进「更多」菜单里）。
          onSortClick = null,
          // 点放大镜：把**这个目录**上次搜的词直接带进输入框（灰字显示、可直接改），
          // 过滤器随之生效 —— 用户点放大镜本来多半就是想接着上次搜，
          // 让他把同一个词重打一遍是最没意义的一步。
          // 手上已经有词（还没关搜索）时不覆盖用户内容。
          onSearchClick = {
            if (searchQuery.isBlank()) {
              val last = searchPref.get()
              if (last.isNotBlank()) {
                searchQuery = last
                searchIsHint = true
              }
            }
            searchActive = true
          },
          onSettingsClick = {
            backstack.add(PreferencesScreen)
          },
          // 批量删除 / 单条重命名都只有 AList 有写接口
          onDeleteClick = if (supportsWrite) ({ showDeleteSelected = true }) else null,
          onRenameClick = null,
          // 复制 / 移动到另一个远程目录（AList 的 fs/copy、fs/move）
          onCopyClick = if (supportsWrite) {
            {
              transferTargets = selectedFiles
              pickerMode = NetworkTransferMode.COPY
            }
          } else {
            null
          },
          onMoveClick = if (supportsWrite) {
            {
              transferTargets = selectedFiles
              pickerMode = NetworkTransferMode.MOVE
            }
          } else {
            null
          },
          isSingleSelection = selection.isSingleSelection,
          onInfoClick = null,
          onShareClick = null,
          onPlayClick = null,
          onSelectAll = { selection = selection.selectAll(visibleFiles.map { it.path }) },
          onInvertSelection = { selection = selection.invertSelection(visibleFiles.map { it.path }) },
          onDeselectAll = { selection = selection.clear() },
          additionalActions = {
            // ── 顶栏瘦身：三个入口收进一个竖三点菜单 ──
            // 原先是 5 个平铺图标（收藏 + 随机 + 视图 + 顶栏自带的搜索 + 设置），
            // 文件夹标题被挤到只剩一两个字。现在顶栏常驻只剩「更多」一个按钮，
            // 加上搜索与设置共 3 个图标，横向空间基本都还给标题。
            // 这三个都是低频操作（不像搜索那样随时要点），多一下点击换来的
            // 「看得清当前在哪个文件夹」是划算的。
            Box {
              // ⚠️ 强制「吸在屏幕右侧」（用户要求，与首页长按 Emby 图标的
              //    `EmbyLibraryVisibilityMenu` 同一手法，别再"优化"掉）：
              //    给一个必然超宽的 x 偏移（整个屏宽），M3 的前两个横向候选
              //    （贴锚点左缘 / 贴锚点右缘）都会被「放不下」检查否掉，
              //    只剩 third 分支 rightToWindowRight（贴窗口右缘 − 8dp）。
              //    不这么绕的话，菜单右缘会贴在竖三点图标上 —— 图标虽然也在
              //    右侧，但它落在 actions 行的内缩位置，菜单看着是"飘在中间"。
              val pinMenuToRightEdge =
                if (LocalLayoutDirection.current == LayoutDirection.Ltr) {
                  DpOffset(x = LocalConfiguration.current.screenWidthDp.dp, y = 0.dp)
                } else {
                  DpOffset.Zero
                }
              // ⚠️ 点「更多」前必须先收起键盘：搜索态下搜索框自动聚焦、软键盘弹起，
              // 而本 Activity 未设 adjustResize（全项目都没设），键盘浮在窗口之上、
              // 不压缩窗口高度。DropdownMenu 是独立 Popup 窗口，按整屏高度定位并从顶栏
              // 向下展开，下半截正好落在键盘底下 —— 表现就是「菜单只显示上半部分」。
              //
              // ⚠️⚠️ 收键盘和开菜单**不能同一帧**：`DropdownMenuPositionProvider` 是按
              //    `windowSize.height` 做「放得下就贴锚点下方、放不下就往窗口顶/居中退」的
              //    候选筛选（见 material3 `internal/MenuPosition.kt`）。键盘还在时窗口矮，
              //    高菜单只能退到窗口顶部；键盘收完窗口变高，菜单再跳到锚点下方 ——
              //    这就是「点一下闪/跳一下」。所以这里只清焦点，菜单交给屏幕级
              //    `pendingOverflowMenu`，等 ime inset 归零（窗口尺寸定稿）再展开。
              val focusManager = LocalFocusManager.current
              IconButton(
                onClick = {
                  focusManager.clearFocus()
                  // 这里读一次当前 inset 决定「立即开」还是「等键盘收完再开」。
                  // 非组合上下文读取不会登记观察者，不会引起重组。
                  if (imeInsets.getBottom(density) > 0) {
                    pendingOverflowMenu = true
                  } else {
                    // 没有键盘（非搜索态）就是原来的即时行为，不额外等
                    showOverflowMenu = true
                  }
                },
              ) {
                Icon(
                  imageVector = Icons.Default.MoreVert,
                  contentDescription = "更多操作",
                  modifier = Modifier.size(24.dp),
                  tint = MaterialTheme.colorScheme.secondary,
                )
              }
              DropdownMenu(
                expanded = showOverflowMenu,
                onDismissRequest = { showOverflowMenu = false },
                offset = pinMenuToRightEdge,
              ) {
                // ── 显示文件夹封面图（开关）──
                // 与「设置 → 网络浏览 → 文件夹封面」是**同一个偏好**：两处任意一边切，
                // 另一边立刻同步，不会出现「设置里开着、菜单里关着」的自相矛盾。
                // 关掉**只是不画**封面（卡片回退默认文件夹图标），VM 里已解析的结果
                // 一律保留（见 shownCovers 的说明）⇒ 再打开时零请求就全回来了。
                //
                // 点完整行就切，开关本身 `onCheckedChange = null`（纯指示）——
                // 否则点开关会触发两次（开关自己 + 整行），一开一关等于没变。
                // 这个菜单**不关**：显示类开关用户多半想反复看效果。
                DropdownMenuItem(
                  text = { Text("显示文件夹封面图") },
                  trailingIcon = {
                    Switch(
                      checked = folderCoverEnabled,
                      onCheckedChange = null,
                      modifier = Modifier.scale(0.8f),
                    )
                  },
                  onClick = {
                    browserPreferences.folderCoverEnabled.set(!folderCoverEnabled)
                  },
                )

                // ── 回到首页（网络模块首页）──
                // 从深层文件夹一键回首页，不必连按好几次「上一级」。
                // 原先是个顶栏图标（占横向位置），收进「更多」里。
                DropdownMenuItem(
                  text = { Text("回到首页") },
                  leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    goHome()
                  },
                )

                // ── 随机进入一个子文件夹 ──
                // 大库里「随便翻一个」比逐层点进去快得多；跟下面两个「随机播放」是同一族操作。
                // 没有子文件夹时明确 Toast —— 与随机播放同一口径，不静默失败。
                DropdownMenuItem(
                  text = { Text("随机进入一个文件夹") },
                  leadingIcon = { Icon(Icons.Default.Shuffle, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    // 用未过滤的 files：类型筛选决定「这屏显示什么」，不该限制随机跳到哪
                    val folders = files.filter { it.isDirectory }
                    if (folders.isEmpty()) {
                      toast("当前目录没有子文件夹")
                    } else {
                      // 与点击文件夹同一个压栈方式（onFolderClick），返回键即回本层
                      backstack.add(
                        NetworkBrowserScreen(
                          connectionId = connectionId,
                          connectionName = connectionName,
                          currentPath = folders.random().path,
                        ),
                      )
                    }
                  },
                )

                // ── 收藏当前目录 ──
                // 状态来自 ViewModel（loadFiles 时同源刷新），主界面「收藏的目录」
                // section 与这里永远一致。切完弹 toast：一屏那么多条目，
                // 没提示根本注意不到刚才那下点没点上。
                //
                // ⚠️ 文案不能只靠 `maxLines = 1 + Ellipsis` 兜底：省略号会连**闭合的
                //    」一起吃掉**（`收藏「XXXX…`），看起来像没写完。改成按可用宽度
                //    主动截名字、括号永远留着（见 [fittedFavoriteName]）。
                //    「取消收藏」比「收藏」多两个字 ⇒ 名字可用宽度不同，必须按**实际
                //    动词**各量一次，不能共用一个字符数上限。
                val favoriteVerb = if (isCurrentFavorite) "取消收藏" else "收藏"
                val favoriteName = fittedFavoriteName(favoriteVerb, dirTitle)
                DropdownMenuItem(
                  text = {
                    Text(
                      text = "$favoriteVerb「$favoriteName」",
                      // 与 [fittedFavoriteName] 的测量口径必须一致，否则量出来放得下、
                      // 实际画上去又差一截
                      style = MaterialTheme.typography.labelLarge,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.widthIn(max = FAVORITE_LABEL_MAX_WIDTH),
                    )
                  },
                  leadingIcon = {
                    Icon(
                      imageVector =
                        if (isCurrentFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                      contentDescription = null,
                      tint =
                        if (isCurrentFavorite) {
                          MaterialTheme.colorScheme.primary
                        } else {
                          MaterialTheme.colorScheme.secondary
                        },
                    )
                  },
                  onClick = {
                    showOverflowMenu = false
                    viewModel.toggleFavoriteCurrent { added ->
                      // toast 用同一个（已截断的）名字，点的是什么、提示就是什么
                      toast(if (added) "已收藏「$favoriteName」" else "已取消收藏「$favoriteName」")
                    }
                  },
                )

                // ── 当前目录属性（大小统计 / 完整路径 / 打包下载）──
                // 长按只能点列表里的条目，而「当前目录」自己也在列表里看不到 ——
                // 想统计「我现在站的这个文件夹有多大」只有这里一个入口。
                DropdownMenuItem(
                  text = { Text("当前目录属性") },
                  leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    val dirFile =
                      NetworkFile(
                        name = dirTitle,
                        path = currentPath,
                        size = 0,
                        isDirectory = true,
                      )
                    dirSizeState = null
                    propertyTarget = dirFile
                    viewModel.computeDirSize(dirFile) { dirSizeState = it }
                  },
                )

                // ── 上传（本地 → 当前目录）──
                // 只有 AList 有写接口（fs/put），其余协议的 supportsWrite 为 false，
                // 压根不显示 —— 弹出来点了报错不如不给入口（与长按菜单同一原则）。
                if (supportsWrite) {
                  DropdownMenuItem(
                    text = { Text("上传到远程") },
                    leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null) },
                    onClick = {
                      showOverflowMenu = false
                      // 没有「所有文件访问权限」也照开：面板自己有授权引导，
                      // 直接把用户送进面板比先弹一句 toast 再让他重进一次顺。
                      uploadTargetDir = null
                      showUpload = true
                    },
                  )
                }

                // ── 新建文件夹（同样只有 AList 有 fs/mkdir）──
                if (supportsWrite) {
                  DropdownMenuItem(
                    text = { Text("新建文件夹") },
                    leadingIcon = {
                      Icon(Icons.Default.CreateNewFolder, contentDescription = null)
                    },
                    onClick = {
                      showOverflowMenu = false
                      showNewFolder = true
                    },
                  )
                }

                // ── 多选（批量复制 / 移动 / 删除）──
                // 进场之后顶栏**整套换掉**（全选 / 反选 / 复制 / 移动 / 删除都在那儿），
                // 所以这里只需要「进场」这一个入口 —— 不在这里再摆一遍动作，
                // 同一件事有两处入口，迟早出现「两处状态不一致」。
                // 从零个选中开始：批量操作本来就是「先进场、再逐条挑」。
                if (supportsWrite) {
                  DropdownMenuItem(
                    text = { Text("批量选择") },
                    leadingIcon = { Icon(Icons.Default.Check, contentDescription = null) },
                    onClick = {
                      showOverflowMenu = false
                      transferTargets = emptyList()
                      selection = SelectionState<String>()
                      selectionMode = true
                    },
                  )
                }

                // ── 整理工具箱（按类型归类 / 提取并整理 / 清理空目录 / 按月份归档）──
                // 从 AlistClientN 的批量整理能力搬过来的，全部走 AList 写接口，
                // 所以同样只在 supportsWrite 下给入口。
                if (supportsWrite) {
                  DropdownMenuItem(
                    text = { Text("整理工具箱") },
                    leadingIcon = {
                      Icon(Icons.Default.Handyman, contentDescription = null)
                    },
                    onClick = {
                      showOverflowMenu = false
                      showToolbox = true
                    },
                  )
                }

                // ── 随机播放（视频 / 图片） ──
                // 目录经常是混合的，两项都给，用户想要哪个随机哪个。
                // 没有对应类型时不静默失败 —— Toast 说清楚「没有」。
                DropdownMenuItem(
                  text = { Text("随机播放视频") },
                  leadingIcon = { Icon(Icons.Default.Movie, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    // 递归模式事先不知道子文件夹里有没有视频，只能抽完再报「没有」；
                    // 只播当前层时列表就在内存里，直接判即可。
                    if (!drillDown && files.none { it.isVideoFile() }) {
                      toast("当前目录没有视频")
                    } else {
                      if (drillDown) toast("正在抽取视频…")
                      viewModel.playRandomVideos(
                        drillDown = drillDown,
                        // 抽不满≠出错：要么树里就这么点视频，要么 6 秒预算用完
                        // （视频散在几百个文件夹里时必然如此）。静默少给会被当成 bug。
                        onPartial = { found, want, scanned, timedOut ->
                          val tail = if (timedOut) "（已达时间上限）" else ""
                          toast("抽取完成：视频 $found/$want，扫描目录 $scanned 个$tail")
                        },
                      ) {
                        toast(if (drillDown) "当前目录及其子文件夹里没有视频" else "当前目录没有视频")
                      }
                    }
                  },
                )
                // ── 视界流（仿抖音竖屏上下滑连播）──
                // 与「随机播放视频」同源同范围：同一次抽片、同一个 randomPlayCount 数量口径，
                // 差别只在最后一步 —— 交给 VerticalFeedActivity 自己管「滑到哪放哪」。
                // 网盘内容不绑 Emby 库（libraryId = null），所以视界流里不会出现
                // 收藏 / 不喜欢那两个按钮（点了必然失败，见 FeedViewModel.embyBound）。
                DropdownMenuItem(
                  text = { Text("视界流播放") },
                  leadingIcon = { Icon(VideoFeedIcon, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    if (drillDown) toast("正在抽取视频…")
                    viewModel.startFeedPlayback(
                      drillDown = drillDown,
                      onPartial = { found, want, scanned, timedOut ->
                        val tail = if (timedOut) "（已达时间上限）" else ""
                        toast("抽取完成：视频 $found/$want，扫描目录 $scanned 个$tail")
                      },
                    ) {
                      toast(if (drillDown) "当前目录及其子文件夹里没有视频" else "当前目录没有视频")
                    }
                  },
                )
                DropdownMenuItem(
                  text = { Text("随机播放图片") },
                  leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    if (!drillDown) {
                      // 只播当前层：列表已在内存里，同步打开查看器
                      val photos = files.filter { it.isPhoto() }
                      if (photos.isEmpty()) {
                        toast("当前目录没有图片")
                      } else {
                        // 与视频随机播放同一数量口径（1~500 护栏）
                        val limit =
                          browserPreferences.randomPlayCount.get().coerceIn(1, 500)
                        backstack.add(
                          NetworkPhotoViewerScreen(
                            connectionId = connectionId,
                            connectionName = connectionName,
                            dirPath = currentPath,
                            photos = photos.shuffled().take(limit),
                            initialIndex = 0,
                            title = dirTitle,
                            autoSlideshow = true,
                          ),
                        )
                      }
                    } else {
                      // 穿透模式：每到一个子目录就把**该级图片整层**收进队列
                      // （不按 randomPlayCount 抽，用户要求「都加到队列去」）。
                      // 要逐层列目录 ⇒ 先把菜单收掉、给一句反应，再等结果。
                      toast("正在抽取图片…")
                      scope.launch {
                        val queue = viewModel.collectRandomPhotos(drillDown = true)
                        if (queue.isEmpty()) {
                          toast("当前目录及其子文件夹里没有图片")
                        } else {
                          backstack.add(
                            NetworkPhotoViewerScreen(
                              connectionId = connectionId,
                              connectionName = connectionName,
                              dirPath = currentPath,
                              // 组间已洗牌、组内保序（见 VM.collectRandomPhotos）
                              photos = queue,
                              initialIndex = 0,
                              title = dirTitle,
                              autoSlideshow = true,
                            ),
                          )
                        }
                      }
                    }
                  },
                )
                // ── 穿透子文件夹（开关项，作用于上面三项：随机视频 / 视界流 / 随机图片）──
                // ⚠️ 点它**不关菜单**：关了的话用户看不到勾有没有打上，得再点开确认一次。
                // 状态存偏好（networkRandomDrillDown），下次进来还记得上次的选择。
                // ⚠️ 位置在三个播放项**之后**：它是个修饰前三项的开关，先摆「随机什么」
                //    再摆「范围到哪」，读下来才顺。
                DropdownMenuItem(
                  text = { Text("穿透子文件夹") },
                  leadingIcon = { Checkbox(checked = drillDown, onCheckedChange = null) },
                  onClick = { browserPreferences.networkRandomDrillDown.set(!drillDown) },
                )

                // ── 视图切换 ──
                // 文案与图标都指向**目标模式**（网格时显示「列表视图」），
                // 与播放列表页同一惯例
                DropdownMenuItem(
                  text = { Text(if (isGridView) "列表视图" else "网格视图") },
                  leadingIcon = {
                    Icon(
                      imageVector =
                        if (isGridView) {
                          Icons.AutoMirrored.Filled.ViewList
                        } else {
                          Icons.Default.GridView
                        },
                      contentDescription = null,
                    )
                  },
                  onClick = {
                    showOverflowMenu = false
                    browserPreferences.folderViewMode.set(
                      if (isGridView) FolderViewMode.FileManager else FolderViewMode.AlbumView,
                    )
                  },
                )

                // ── 双栏浏览（**只在宽屏出现**）──
                // 窄屏根本不具备双栏条件，摆在这儿点了也没反应 —— 干脆不显示。
                // 与「穿透子文件夹」同一手法：点它不关菜单，勾选状态要能被看见。
                if (dualPaneCapable) {
                  DropdownMenuItem(
                    text = { Text("双栏浏览") },
                    leadingIcon = { Checkbox(checked = dualPanePref, onCheckedChange = null) },
                    onClick = { browserPreferences.networkDualPane.set(!dualPanePref) },
                  )
                }
              }
            }
          },
        )
      },
      // 下载进度条挂在底栏：bottomBar 是**占位**的（内容会被顶上去），
      // 不是浮在列表上 —— 最后一行永远不会被这条盖住。
      bottomBar = {
        Column {
          // 上传面板关掉后，进度缩成这里的一条：点一下还原完整面板。
          // 「面板一关就不知道传到哪了」是上传大文件时最常见的一句抱怨。
          // 暂停的批次也要留在底栏：那条胶囊是回到「继续上传」的唯一入口
          val runningUpload = uploadBatch?.running == true
          if (runningUpload && !showUpload) {
            UploadProgressPill(batch = uploadBatch!!, onClick = { showUpload = true })
          }
          NetworkDownloadBarHost(
            progress = downloadProgress,
            onCancel = { NetworkDownloadCenter.cancel() },
            onDismiss = { NetworkDownloadCenter.clear() },
            // 重试要用同一个 context；引擎自己记着上一次的源条目
            onRetry = { NetworkDownloadCenter.retry(context) },
          )
        }
      },
    ) { padding ->
      // ⚠️ 这层 Box 是**为长按菜单的锚定**而包的（不是排版需要）：
      //    菜单要用手指的 root 坐标定位，锚点 Box 的原点必须落在屏幕原点。
      //    直接塞进下面那个 Column 的话，Column 自带 padding(padding)（顶栏高度），
      //    菜单会整体下移一个顶栏 —— 表现是「菜单出现在手指下方几十 dp 处」。
      Box(modifier = Modifier.fillMaxSize()) {
      Column(modifier = Modifier.padding(padding)) {
        // ── 本地搜索输入框 ──
        // 点顶栏放大镜出现：对**当前目录已拉到的内容**按名称关键词过滤，
        // 不发任何请求（目录列表本来就是全量一次拉完的）。
        if (searchActive) {
          NetworkSearchField(
            query = searchQuery,
            placeholder =
              if (serverSearchActive) "在服务器所有目录中搜索…" else "搜索当前目录…",
            // 输入即落盘（按 连接 + 目录）：下次进这一层点放大镜就能带出来。
            // 清空也写空串 —— 用户主动删掉就是「这个词我不要了」，
            // 与「网络位置」列表页的搜索词同一口径。
            // 用户一动键盘就不再是「上次搜索」，灰字转正常色。
            onQueryChange = {
              searchQuery = it
              searchIsHint = false
              searchPref.set(it)
              if (serverSearchActive) {
                // 结果态：改词走 debounce 重搜；迟到响应由 VM 的 sessionSeq 作废。
                // 词清空则直接退回常规浏览，别留一块空白结果区。
                if (it.isBlank()) {
                  serverSearchActive = false
                  viewModel.clearServerSearch()
                } else {
                  viewModel.onServerSearchQueryChange(it)
                }
              }
            },
            onClose = {
              if (serverSearchActive) {
                serverSearchActive = false
                viewModel.clearServerSearch()
              }
              searchActive = false
              searchQuery = ""
              searchIsHint = false
            },
            // 自动带出的上次搜索词用灰字（只是观感；过滤照常生效）
            queryIsHint = searchIsHint,
          )

          // ── 服务端全库搜索入口 ──
          // 只在能力可用时出现；本地过滤链（visibleFiles）完全不动。
          // 本地 0 命中时副标题改成「试试跨目录检索」，顺手把空态也接上这个出口。
          if (!serverSearchActive && !selectionMode) {
            ServerSearchEntryRow(
              capability = searchCapability,
              keyword = searchQuery,
              localMatchCount = visibleFiles.size,
              onEnter = {
                exitSelection()
                serverSearchActive = true
                viewModel.submitServerSearch(searchQuery)
              },
            )
          }
        }

        // ── 类型筛选 + 排序控制条 ──
        // 有内容才显示：空目录 / 首屏加载中 / 出错时下面就是空态或错误页，
        // 摆一排控件在上面只会让人对着空气点。
        // 两个紧凑按钮一排放下（筛选 + 排序），不再横滚、不抢顶栏位置。
        // ⚠️ 全库搜索结果态不显示：这两组控件作用于当前目录，对结果列表没有意义。
        if (!serverSearchActive && files.isNotEmpty() && error == null) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            NetworkTypeFilterButton(
              showFolders = showFolders,
              showPhotos = showPhotos,
              showVideos = showVideos,
              onShowFoldersChange = { showFolders = it },
              onShowPhotosChange = { showPhotos = it },
              onShowVideosChange = { showVideos = it },
            )
            NetworkSortButton(
              sortType = sortType,
              sortOrder = sortOrder,
              groupMode = groupMode,
              typeGrouped = typeGrouped,
              onSortTypeChange = viewModel::setSortType,
              onSortOrderChange = viewModel::setSortOrder,
              onGroupModeChange = viewModel::setGroupMode,
              onTypeGroupingChange = viewModel::setTypeGrouping,
            )
            Spacer(modifier = Modifier.weight(1f))
            // 这一行右边的空位本来就白放着：筛完 / 搜完到底剩几条，原来只能靠数列表
            NetworkFolderItemCount(
              shown = visibleFiles.size,
              total = files.size,
            )
          }
        }

        // ── 主体：全库搜索结果 / 常规浏览 ──
        // 结果态是一整块独立分支：常规浏览的筛选 / 排序 / 双栏 / 多选 / 卡片长按
        // 一个都不参与，改造前的行为逐项保留。
        if (serverSearchActive) {
          ServerSearchResults(
            state = serverSearchState,
            onOpenHit = { hit -> openServerSearchHit(hit) },
            onLoadMore = viewModel::loadMoreServerSearch,
            onRetry = viewModel::retryServerSearch,
            onFallbackLocal = {
              // 退回本地搜索：保留搜索框与关键词，词不用重打，过滤链原地生效
              serverSearchActive = false
              viewModel.clearServerSearch()
            },
            modifier = Modifier.weight(1f),
          )
        } else {
        // 双栏只在**宽屏且不在根目录**时出现（见上面 dualPane）。左栏固定 240dp，
        // 右栏吃掉剩下的宽度 —— 两个面板在同一个 Row 里各占各的宽度，
        // 所以无论哪种形态都不会互相压盖。
        Row(modifier = Modifier.weight(1f)) {
          if (dualPane) {
            NetworkFolderPane(
              parentLabel = parentLabel,
              folders = siblings,
              currentPath = currentPath,
              // 「上一级」同理：按层级退，不按栈退
              onGoUp = { goToParentPath() },
              onSelect = { folder -> navigateToPath(folder.path) },
              modifier = Modifier.width(240.dp),
            )
            PaneDivider()
          }

          NetworkBrowserContent(
            files = visibleFiles,
            connectionId = connectionId,
            isLoading = isLoading && files.isEmpty(),
            isRefreshing = isRefreshing,
            error = error,
            isGridView = isGridView,
            // 滚动 state 由本页顶层持有（保存/恢复/排序回顶都在那一层驱动，见上方注释）
            gridState = networkGridState,
            listState = networkListState,
            searchQuery = searchQuery,
            anyTypeHidden = !(showFolders && showPhotos && showVideos),
            folderCovers = shownCovers,
            coverTrigger = coverTrigger,
            titleMaxLines = titleMaxLines,
            groupMode = groupMode,
            bucketAscending = bucketAscending,
            typeGrouped = typeGrouped,
            // 下拉刷新 = 用户显式要最新 ⇒ 顺带失效子文件夹封面缓存重取；
            // 正常进入 / 返回上一级走缓存，不重列目录（见 NetworkBrowserViewModel.loadFiles）
            onRefresh = { viewModel.loadFiles(invalidateCovers = true) },
            onFolderClick = { folder ->
              beginOpening()
              backstack.add(
                NetworkBrowserScreen(
                  connectionId = connectionId,
                  connectionName = connectionName,
                  currentPath = folder.path,
                ),
              )
            },
            onPhotoClick = { photo ->
              // 队列 = 当前目录全部照片（浏览器的目录列表本来就是全量一次拉完，
              // 没有续页问题），点哪张就从哪张开始
              val photos = files.filter { it.isPhoto() }
              beginOpening()
              backstack.add(
                NetworkPhotoViewerScreen(
                  connectionId = connectionId,
                  connectionName = connectionName,
                  dirPath = currentPath,
                  photos = photos,
                  initialIndex =
                    photos.indexOfFirst { it.path == photo.path }.coerceAtLeast(0),
                  title = dirTitle,
                ),
              )
            },
            onVideoClick = { video ->
              // 点击即播：队列是当前目录全部视频，点哪条从哪条开始连播
              val videos = files.filter { it.isVideoFile() }
              beginOpening()
              viewModel.playVideos(
                videos,
                videos.indexOfFirst { it.path == video.path }.coerceAtLeast(0),
                // 播放器真正被拉起（或失败）才摘加载层 —— 不用超时去猜
                onFinished = { opening = false },
              )
            },
            // 长按菜单：**所有协议都挂**（属性 / 下载是只读动作，SMB、WebDAV、FTP 一样需要）；
            // 重命名 / 删除两项在菜单内部按 supportsWrite 决定显不显示。
            // 多选态下长按改为「切换勾选」：此时整页只有一条交互语义（勾 / 不勾），
            // 再弹单条菜单会让人以为「长按的这一个才是要操作的对象」。
            onFileLongClick = { file, offset ->
              if (selectionMode) {
                selection = selection.toggle(file.path)
              } else {
                actionTarget = file
                actionMenuAnchor = offset
              }
            },
            // ── 多选态：勾选语义只在**一处**决定 ──
            // 卡片自己不知道多选这回事（它们照常回传 onFolderClick / onPhotoClick / …），
            // 由下面这个 override 在入口处整体接管：多选时点谁都等于「勾一下」。
            // 这样四种卡型（文件夹 / 照片 / 视频 / 其他）不用各改一遍。
            selectionMode = selectionMode,
            selectedPaths = selection.selectedIds,
            onItemClickOverride =
              if (selectionMode) {
                { file: NetworkFile -> selection = selection.toggle(file.path) }
              } else {
                null
              },
            // 未过滤总数（筛选 / 搜索前的 files.size）——空态文案要区分
            // 「目录真空」和「全被滤掉」，只有过滤后的列表看不出来
            totalCount = files.size,
            modifier = Modifier.weight(1f),
          )
        }
        } // 关闭 else：serverSearchActive == false 的常规浏览分支
      }

      // ── 长按条目的操作菜单（重命名 / 删除）──
      // **范式照抄 Emby 媒体库**：锚定在手指位置的浮动气泡菜单（`DropdownMenu`），
      // 不是居中的大卡片 —— AList 库与 Emby 媒体库除接口外结构一致，交互观感
      // 就该是同一套。（`EmbyItemActionsDialog` 也是这么写的：菜单本体是
      // DropdownMenu，需要输入 / 二次确认的动作才另开对话框。）
      // 与 Emby「扫描媒体库」同一原则：**写操作作用在服务器上、发出去撤不回来**，
      // 所以长按只弹菜单，删除还要再过一道确认，绝不直接执行。
      val target = actionTarget
      if (target != null) {
        Box(
          modifier =
            Modifier.offset {
              IntOffset(actionMenuAnchor.x.roundToInt(), actionMenuAnchor.y.roundToInt())
            },
        ) {
          NetworkFileActionMenu(
            file = target,
            // 重命名 / 删除只有 AList 有写接口；属性与下载对谁都可用
            canWrite = supportsWrite,
            // 服务端支持的压缩格式（决定「在线解压」给不给）
            archiveExtensions = archiveExtensions,
            // 星形状态：这条路径在本连接的收藏集合里出现过就算已收藏
            isFavorite = target.path in favoritePaths,
            onDismissRequest = { actionTarget = null },
            onProperties = {
              actionTarget = null
              // 先清掉上一个条目的统计结果，再对目录发起统计（文件不需要）
              dirSizeState = null
              propertyTarget = target
              if (target.isDirectory) {
                viewModel.computeDirSize(target) { dirSizeState = it }
              }
            },
            onDownload = {
              actionTarget = null
              viewModel.startDownload(target) { started, reason ->
                if (!started) toast(reason ?: "无法开始下载")
              }
            },
            // 收藏 / 取消收藏这个子文件夹：只写本地 `network_favorites` 表，不动服务器
            // ⇒ 不受 supportsWrite 限制（SMB / WebDAV / FTP 一样能用）。
            // toast 用**完整名字**：Toast 自带换行，不需要为它再截一次。
            onToggleFavorite = {
              actionTarget = null
              viewModel.toggleFavoriteFolder(target) { added ->
                toast(if (added) "已收藏「${target.name}」" else "已取消收藏「${target.name}」")
              }
            },
            // 视界流播放：长按只决定**起点**（被长按的目录，不是当前页那一层），
            // 其余与顶栏 ⋮ 菜单逐项一致 —— 穿透与否完全跟随同一个偏好开关，
            // 开了才递归子文件夹，关了就只抽这一层；数量口径与起播链路也共用。
            onFeedPlayback = {
              actionTarget = null
              if (drillDown) toast("正在抽取视频…")
              viewModel.startFeedPlayback(
                drillDown = drillDown,
                startPath = target.path,
                onPartial = { found, want, scanned, timedOut ->
                  val tail = if (timedOut) "（已达时间上限）" else ""
                  toast("抽取完成：视频 $found/$want，扫描目录 $scanned 个$tail")
                },
                onEmpty = {
                  toast(
                    if (drillDown) "「${target.name}」及其子文件夹里没有视频"
                    else "「${target.name}」里没有视频"
                  )
                },
              )
            },
            // 本地文件 → 被长按的这一层：面板仍挂在页面顶层（菜单一收就出组合），
            // 这里只把落点换成 target 并打开它。
            onUploadHere = {
              actionTarget = null
              uploadTargetDir = target.path to target.name
              showUpload = true
            },
            onRename = {
              actionTarget = null
              renameTarget = target
            },
            onDelete = {
              actionTarget = null
              deleteTarget = target
            },
            // 在线解压：只打开对话框，真正的提交 / 轮询都在 ViewModel 上
            // （服务端任务是异步的，状态不能挂在组合里）
            onExtract = {
              actionTarget = null
              viewModel.openArchiveDialog(target)
            },
            // 单条复制 / 移动：与批量走**同一条路**（transferTargets 里就一个）
            onCopyTo = {
              actionTarget = null
              transferTargets = listOf(target)
              pickerMode = NetworkTransferMode.COPY
            },
            onMoveTo = {
              actionTarget = null
              transferTargets = listOf(target)
              pickerMode = NetworkTransferMode.MOVE
            },
            // 「选择」：进入多选态并勾上这一条。批量操作由此展开，
            // 而不是再在菜单里塞一套「全选 / 反选」—— 那两个在顶栏。
            onSelect = {
              actionTarget = null
              selection = SelectionState<String>().toggle(target.path)
              selectionMode = true
            },
          )
        }
      }

      // ── 「正在打开」整页加载层（v170）──
      // 位置：内容 Box 的**最后一个子节点** —— 后声明的画在上层，才盖得住列表；
      // 同时又在本页所有对话框（重命名 / 删除 / 属性）之前，所以弹窗仍在其上。
      //
      // 透明底、不染色：与 Emby 详情页那层同款（纯动画，不压暗内容），
      // 用户视线在条目上时也能立刻看到「在动」。
      //
      // ⚠️ 这一层**吞点击**（clickable + null indication，无涟漪）：
      //    空窗期内连点两下 = 拉起两个播放器 / 压两层同名目录，是实际会踩到的。
      //    只吞输入、不留任何视觉痕迹，所以观感上仍是「透明的一层」。
      if (opening) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) {
              // 故意的空实现：只用来吃掉空窗期内的重复点击
            },
          contentAlignment = Alignment.Center,
        ) {
          // ⚠️ 用 size 参数（96dp，还会乘「加载动画大小」的缩放）而不是
          //    Modifier.size —— 后者不走那个缩放（见 AppLoadingIndicator 的 KDoc）。
          app.marlboroadvance.mpvex.ui.theme.AppLoadingIndicator(size = 96.dp, tint = Color.White)
        }
      }
      }

      // 重命名：给个输入框，默认填当前名称
      renameTarget?.let { file ->
        // ⚠️ stringResource 只能在这里（Composable 上下文）取：
        //    下面的 onClick 回调不是 Composable，里面调不了
        val renamedText = stringResource(R.string.i18n_renamed)
        var newName by remember(file.path) { mutableStateOf(file.name) }
        AlertDialog(
          onDismissRequest = { renameTarget = null },
          title = { Text(stringResource(R.string.i18n_rename)) },
          text = {
            OutlinedTextField(
              value = newName,
              onValueChange = { newName = it },
              label = { Text(stringResource(R.string.i18n_new_name)) },
              modifier = Modifier.fillMaxWidth(),
              singleLine = true,
            )
          },
          confirmButton = {
            TextButton(
              onClick = {
                renameTarget = null
                viewModel.renameFile(file, newName) { _, message ->
                  // 失败时 message 是服务端/校验给的原因，成功时是 null
                  toast(message ?: renamedText)
                }
              },
            ) {
              Text(stringResource(R.string.i18n_confirm))
            }
          },
          dismissButton = {
            TextButton(onClick = { renameTarget = null }) {
              Text(stringResource(R.string.i18n_cancel))
            }
          },
        )
      }

      // 删除：二次确认。AList 没有回收站，删了就是没了
      deleteTarget?.let { file ->
        val deletedText = stringResource(R.string.i18n_deleted)
        AlertDialog(
          onDismissRequest = { deleteTarget = null },
          title = { Text(stringResource(R.string.i18n_delete)) },
          text = {
            Text(stringResource(R.string.i18n_delete_confirm_message, file.name))
          },
          confirmButton = {
            TextButton(
              onClick = {
                deleteTarget = null
                viewModel.deleteFile(file) { _, message ->
                  toast(message ?: deletedText)
                }
              },
            ) {
              Text(
                stringResource(R.string.i18n_delete),
                color = MaterialTheme.colorScheme.error,
              )
            }
          },
          dismissButton = {
            TextButton(onClick = { deleteTarget = null }) {
              Text(stringResource(R.string.i18n_cancel))
            }
          },
        )
      }

      // ── 新建文件夹 ──
      // 与「重命名」同一套外观（一个输入框 + 确认），空名时确认键直接禁用 ——
      // 比点完再弹「名称不能为空」少一次往返。
      if (showNewFolder) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
          onDismissRequest = { showNewFolder = false },
          title = { Text("新建文件夹") },
          text = {
            OutlinedTextField(
              value = folderName,
              onValueChange = { folderName = it },
              label = { Text(stringResource(R.string.i18n_new_name)) },
              modifier = Modifier.fillMaxWidth(),
              singleLine = true,
            )
          },
          confirmButton = {
            TextButton(
              enabled = folderName.isNotBlank(),
              onClick = {
                val name = folderName.trim()
                showNewFolder = false
                viewModel.createFolder(name) { _, message ->
                  toast(message ?: "已新建「$name」")
                }
              },
            ) {
              Text(stringResource(R.string.i18n_confirm))
            }
          },
          dismissButton = {
            TextButton(onClick = { showNewFolder = false }) {
              Text(stringResource(R.string.i18n_cancel))
            }
          },
        )
      }

      // ── 目录访问密码（AList 加密目录）──
      // 由 ViewModel 的 loadFiles 失败分支触发；这里只负责收密码。
      // ⚠️ 必须挂在菜单 / 抽屉**外面**：菜单收起会连带移出组合，框会一闪就没。
      val passwordPrompt = folderPasswordPrompt
      if (passwordPrompt != null) {
        FolderPasswordDialog(
          prompt = passwordPrompt,
          onDismiss = { viewModel.dismissFolderPasswordPrompt() },
          onSubmit = { viewModel.submitFolderPassword(it) },
        )
      }

      // ── 两步验证（AList 2FA）──
      // 只在「进浏览页时才现连」这条路径上出现：连接页那个框管不到这里。
      val otp = otpPrompt
      if (otp != null) {
        OtpCodeDialog(
          connectionName = otp.connection.name,
          rejected = otp.rejected,
          onDismiss = { viewModel.dismissOtpPrompt() },
          onSubmit = { code -> viewModel.submitOtp(code) },
        )
      }

      // ── 压缩包在线解压 ──
      // 状态整块在 ViewModel 上：解压是服务端异步任务，重组不能把轮询 job 带走。
      val archive = archiveState
      if (archive != null) {
        ArchiveDecompressDialog(
          state = archive,
          onStart = { password, intoNewDir ->
            viewModel.startDecompressArchive(password, intoNewDir)
          },
          onDismiss = { viewModel.dismissArchiveDialog() },
        )
      }

      // ── 「跳转到」导航弹窗 ──
      if (showPathNavigator) {
        PathNavigatorSheet(
          connectionName = connectionName,
          currentPath = currentPath,
          levels = pathLevels,
          onDismiss = { showPathNavigator = false },
          onSelect = { path ->
            // 先关窗再跳：避免「弹窗还在收、页面已经切过去」的观感叠影
            showPathNavigator = false
            navigateToPath(path)
          },
        )
      }

      // ── 上传面板（本地文件 / 文件夹 → 当前目录）──
      // 放在这里而不是顶栏菜单内部：菜单一旦收起就会被移出组合，
      // 挂在里面的 ModalBottomSheet 会跟着消失（菜单点击的第一帧就崩）。
      if (showUpload) {
        // 两个入口共用同一面板，差别只在落点：顶栏 ⋮ 菜单 = 本页目录，
        // 文件夹长按 = 被长按的目录。关面板时清掉目标，避免下次从顶栏进来
        // 还落到上一次长按的文件夹里。
        val destination = uploadTargetDir ?: (currentPath to dirTitle)
        NetworkUploadSheet(
          connectionId = connectionId,
          targetDir = destination.first,
          targetLabel = destination.second,
          onDismiss = {
            showUpload = false
            uploadTargetDir = null
          },
        )
      }

      // ── 整理工具箱（底部抽屉）──
      // 与上传面板同理挂在菜单外面：菜单一收就出组合，抽屉会被连带销毁。
      // 抽屉只负责「选工具 / 看清单 / 看进度」，真正的任务是 ViewModel 上的
      // toolJob —— 抽屉关掉它也继续跑，再打开还能接着看进度与结果。
      if (showToolbox) {
        // ⭐ 名单必须 remember 缓存：大目录可能有几百上千条，抽屉每重组一次就
        // map/filter 全量跑一遍会拖慢滚动；files 引用不变直接复用上次的 List。
        // 更重要的是它是规则页 remember(preview) 的 key —— 每次都新建 List 会
        // 让缓存永远失效，computeRenameBatch 逐条正则重算，滚动就掉帧。
        val renameTakenNames = remember(files) { files.map { it.name } }
        val renameTargetNames =
          remember(files, renameBook.includeDirs) {
            files.filter { renameBook.includeDirs || !it.isDirectory }.map { it.name }
          }
        NetworkToolboxSheet(
          dirTitle = dirTitle,
          progress = toolProgress,
          // 根目录只留只读工具：这一层往往是所有网盘挂载的汇合处，
          // 「按类型归类」在这儿建个「视频」就等于把整块存储顶层搬空
          atRoot = currentPath.trim('/').isEmpty(),
          renameBook = renameBook,
          // 规则编辑器做即时预览用，不额外发网络请求（列表本身已经在手上了）
          // takenNames = 全目录原名（撞名避让基准）；targetNames = 按范围开关过滤后的执行名单
          renameTakenNames = renameTakenNames,
          renameTargetNames = renameTargetNames,
          onRenameBookChange = viewModel::saveRenameBook,
          onScan = { tool, onResult -> viewModel.scanToolbox(tool, onResult) },
          onRun = { plan ->
            viewModel.runToolbox(plan) { message -> toast(message) }
          },
          onCancel = { viewModel.cancelToolbox() },
          onRetryFailed = { viewModel.retryFailed { message -> toast(message) } },
          onDismiss = {
            showToolbox = false
            // 只清「已经跑完」的状态；任务还在跑就保留，重开抽屉能继续看
            viewModel.resetToolbox()
          },
        )
      }

      // ── 复制 / 移动：目标目录选择器 ──
      // 单条与批量共用：transferTargets 里放几个就是搬几个。
      val transferMode = pickerMode
      if (transferMode != null) {
        NetworkFolderPickerSheet(
          title = "${transferMode.verb}到…",
          confirmLabel = "${transferMode.verb}到这里",
          // 默认停在当前目录：最常见的操作是「搬到隔壁文件夹」，
          // 从当前层起跳比从根目录一层层点下来少好几次点击
          startPath = currentPath,
          listDir = { path -> viewModel.listDirForPicker(path) },
          onDismiss = { pickerMode = null },
          onConfirm = { dst ->
            pickerMode = null
            startTransfer(transferMode, dst)
          },
          // 非 AList 协议没有 fs/mkdir ⇒ 传 null，抽屉里就不显示「新建」
          createFolder = { viewModel.createFolderAt(it) },
        )
      }

      // ── 批量删除的二次确认 ──
      // 与单条删除同一规矩：AList 没有回收站，删了就是没了。
      // 文案里带上**具体数量**，别让用户对着「确定删除？」猜影响范围。
      if (showDeleteSelected) {
        val count = selectedFiles.size
        AlertDialog(
          onDismissRequest = { showDeleteSelected = false },
          title = { Text("删除 ${count} 个条目？") },
          text = {
            Text(
              buildString {
                append("将删除当前目录下选中的 $count 个条目")
                if (selectedFiles.any { it.isDirectory }) append("（含文件夹，会连同内容一起删除）")
                append("。\nAList 没有回收站，删除后无法恢复。")
              },
            )
          },
          confirmButton = {
            TextButton(
              onClick = {
                showDeleteSelected = false
                startDeleteSelected()
              },
            ) {
              Text(stringResource(R.string.i18n_delete), color = MaterialTheme.colorScheme.error)
            }
          },
          dismissButton = {
            TextButton(onClick = { showDeleteSelected = false }) {
              Text(stringResource(R.string.i18n_cancel))
            }
          },
        )
      }

      // ── 写操作进行中（复制 / 移动 / 批量删除）──
      // 排在最后 ⇒ 画在其它浮层之上；AList 没有中止接口，所以只报进度、不给取消。
      val runningLabel = opLabel
      if (runningLabel != null) {
        NetworkOpProgressDialog(
          label = runningLabel,
          done = opProgress.first,
          total = opProgress.second,
        )
      }
    }

      // ── 属性面板（右侧抽屉）──
      // 排在 Scaffold **之后** ⇒ 画在顶栏之上，一路顶到屏幕顶端（用户反馈「太矮了」）。
      // 只让开状态栏 / 导航栏（在 overlay 内部用 statusBarsPadding/navigationBarsPadding），
      // 不再让开 appbar 与下载条 —— 面板本身是一个盖住整页的模态抽屉。
      NetworkFilePropertiesOverlay(
        file = propertyTarget,
        connectionName = connectionName,
        protocolLabel = protocolLabel,
        dirSize = dirSizeState,
        onRequestDirSize = {
          propertyTarget?.takeIf { it.isDirectory }?.let { dir ->
            viewModel.computeDirSize(dir) { dirSizeState = it }
          }
        },
        onDownload = { file ->
          viewModel.startDownload(file) { started, reason ->
            if (!started) {
              toast(reason ?: "无法开始下载")
            } else {
              // 开始下载就收起面板：底栏的进度条现在被面板盖着（面板是整页高的），
              // 不收起的话用户点完什么反馈都看不到
              propertyTarget = null
              viewModel.cancelDirSize()
            }
          }
        },
        onDismiss = {
          propertyTarget = null
          // 面板关了就停掉统计：一次几千个目录的递归没必要在后台跑完
          viewModel.cancelDirSize()
        },
      )
    }
  }
}

/**
 * 长按条目弹出的**操作气泡菜单**（属性 / 下载 / 重命名 / 删除）。
 *
 * 与 Emby 媒体库的 `EmbyItemActionsDialog` 同一套写法与观感 —— AList 库和
 * Emby 媒体库除接口外结构一致，长按交互就不该长成两副样子：
 * - `DropdownMenu`（**不是** AlertDialog）：宽度贴合内容、锚在长按位置；
 * - 顶部一行条目名（`labelMedium` + `onSurfaceVariant`），一行截断；
 * - 每项「图标 + 文字」，删除用 `error` 色（危险动作一眼看出来）；
 * - **需要输入 / 不可逆的动作不塞这里**：菜单只负责选动作，重命名与删除确认
 *   另开对话框（Emby 那边同样把「刷新元数据」的选项放二级框）。
 */
@Composable
private fun NetworkFileActionMenu(
  file: NetworkFile,
  /** 当前协议是否支持写操作（AList）。false 时不显示重命名 / 删除 / 复制 / 移动 */
  canWrite: Boolean,
  /** 服务端支持的压缩格式（长按压缩包时决定给不给「在线解压」） */
  archiveExtensions: Set<String>,
  /** 这个条目（只可能是目录）是否已收藏 */
  isFavorite: Boolean,
  onDismissRequest: () -> Unit,
  onProperties: () -> Unit,
  onDownload: () -> Unit,
  /** 收藏 / 取消收藏这个目录。**只对目录出现**，且不受 [canWrite] 限制 */
  onToggleFavorite: () -> Unit,
  /** 视界流播放：从这一个目录起抽片。**只对目录出现**，与顶栏 ⋮ 菜单同一条链路 */
  onFeedPlayback: () -> Unit,
  /** 上传本地文件到这一个目录。**只对目录出现**，且只在可写协议下显示 */
  onUploadHere: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
  /** 在线解压（`fs/archive/decompress`）。只对**服务端支持的压缩包**出现 */
  onExtract: () -> Unit,
  /** 复制 / 移动到另一个远程目录（走目标目录选择器） */
  onCopyTo: () -> Unit,
  onMoveTo: () -> Unit,
  /** 进入多选态并勾上这一条（单条 → 批量的入口） */
  onSelect: () -> Unit,
) {
  DropdownMenu(expanded = true, onDismissRequest = onDismissRequest) {
    MenuHeaderTitle(text = file.name)
    // ── 只读两项：任何协议都有 ──
    DropdownMenuItem(
      text = { Text("属性") },
      leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
      onClick = onProperties,
    )
    DropdownMenuItem(
      text = { Text(if (file.isDirectory) "打包下载" else "下载到本地") },
      leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
      onClick = onDownload,
    )
    if (file.isDirectory) {
      // ⭐ 收藏是**本地行为**（只写 `network_favorites` 表，服务器完全不知道），
      //    所以它不受 canWrite 门禁 —— SMB / WebDAV / FTP 用户同样需要这个入口。
      //    这也是长按菜单里唯一「不碰远程」的"写"操作，放在只读组里不算错位。
      //
      // ⚠️ 文案与 ⋮ 菜单里的「收藏当前目录」共用 [fittedFavoriteName]：同一个动作在
      //    两个入口必须长得一样，且都不能把闭合的」截掉。
      val verb = if (isFavorite) "取消收藏" else "收藏"
      val shown = fittedFavoriteName(verb, file.name)
      DropdownMenuItem(
        text = {
          Text(
            text = "$verb「$shown」",
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = FAVORITE_LABEL_MAX_WIDTH),
          )
        },
        leadingIcon = {
          Icon(
            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
            contentDescription = null,
            tint =
              if (isFavorite) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.secondary
              },
          )
        },
        onClick = onToggleFavorite,
      )
      // ── 视界流播放 ──
      // 与顶栏 ⋮ 菜单里的同名项共用 [NetworkBrowserViewModel.startFeedPlayback]、
      // 同一数量口径与穿透开关；差别只在起点：这里从**被长按的目录**开始，
      // 不必先点进去再开播。文件不挂这一项（视界流的单位是「一批视频」）。
      DropdownMenuItem(
        text = { Text("视界流播放") },
        leadingIcon = { Icon(VideoFeedIcon, contentDescription = null) },
        onClick = onFeedPlayback,
      )
    }
    if (canWrite) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
      // ── 在线解压（v1.6.95）──
      // 只对压缩包出现，且格式必须是**服务端支持**的（`public/archive_extensions`）；
      // 不在支持列表里的格式点了也只会拿到一句服务端错误，不如不给入口。
      // 位置放写操作组最前：它产出的是新目录 / 新文件，语义上比「改名 / 删除」更靠前。
      if (file.isArchive(archiveExtensions)) {
        DropdownMenuItem(
          text = { Text("在线解压") },
          leadingIcon = { Icon(Icons.Default.Unarchive, contentDescription = null) },
          onClick = onExtract,
        )
      }
      // ── 条目搬运三项（v180）──
      // 「选择」放在最前：它是**从单条进批量**的入口，语义上比搬运更轻
      // （只是换个工作模式，不动服务器上的东西）。
      DropdownMenuItem(
        text = { Text("选择") },
        leadingIcon = { Icon(Icons.Default.Check, contentDescription = null) },
        onClick = onSelect,
      )
      DropdownMenuItem(
        text = { Text("复制到…") },
        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
        onClick = onCopyTo,
      )
      DropdownMenuItem(
        text = { Text("移动到…") },
        leadingIcon = {
          Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null)
        },
        onClick = onMoveTo,
      )
      // 「上传到远程」的目录版：与顶栏 ⋮ 菜单共用 NetworkUploadSheet，
      // 只是落点换成被长按的这一层（见调用处 uploadTargetDir）。
      // 文件项不挂 —— 「传到此目录」对文件没有意义。
      if (file.isDirectory) {
        DropdownMenuItem(
          text = { Text("上传文件到此目录") },
          leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null) },
          onClick = onUploadHere,
        )
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
      DropdownMenuItem(
        text = { Text(stringResource(R.string.i18n_rename)) },
        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
        onClick = onRename,
      )
      DropdownMenuItem(
        text = { Text(stringResource(R.string.i18n_delete), color = MaterialTheme.colorScheme.error) },
        leadingIcon = {
          Icon(
            Icons.Default.Delete,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
          )
        },
        onClick = onDelete,
      )
    }
  }
}

/**
 * 收藏类菜单项里「目录名」的宽度上限。
 *
 * 208dp ≈ 一行 12 个汉字：够认出是哪一层，又不至于让 ⋮ 菜单横跨半屏
 * （与 [MenuHeaderTitle] 同一个口径，两个位置看起来才是一套）。
 */
private val FAVORITE_LABEL_MAX_WIDTH = 208.dp

/**
 * 把目录名截到「`动词「名字」`」这整句放得下，**且闭合的 `」` 必须留着**。
 *
 * ## 为什么不交给 `maxLines + Ellipsis`
 * 省略号是**在末尾加**的：`收藏「一个很长很长…` —— 收尾那个 `」` 被挤掉，
 * 读起来像话没说完（用户反馈的原话就是「截断变成... 请保留闭合的括号」）。
 * 而且 `Ellipsis` 只保证「不溢出」，不保证**名字本身**看起来完整。
 *
 * ## 为什么必须真的量一遍，不能用固定字数
 * 同一个 208dp：
 * - 「收藏」+「取消收藏」两种动词的长度差两个字，名字可用宽度就不一样；
 * - 中英文混排（`The.Big.Bang.Theory.S01` vs `生活大爆炸第一季`）每字符宽度差一倍；
 * - 用户还可能放大系统字号。
 * 按字数猜必然在某些组合上算错，而 `TextMeasurer` 用的是**真实字体 + 真实字号 +
 * 真实字距**，量出来就是最终渲染色（[CineCards] 的自适应字号也是这个路子）。
 *
 * ## 测量口径
 * 样式固定用 `labelLarge` = `DropdownMenuItem` 的默认正文样式；调用处的 `Text`
 * 必须显式写同一个 `style`，否则量的是 A 样式、画的是 B 样式，会差一截。
 *
 * @param verb 「收藏」/「取消收藏」这类前缀（不含括号）
 * @return 截断后的名字（不含括号）；放得下就是原名
 */
@Composable
private fun fittedFavoriteName(verb: String, name: String): String {
  val measurer = rememberTextMeasurer(cacheSize = 8)
  val density = LocalDensity.current
  val style = MaterialTheme.typography.labelLarge
  return remember(verb, name, density, style) {
    val limit = with(density) { FAVORITE_LABEL_MAX_WIDTH.roundToPx() }
    fun widthOf(text: String): Int = measurer.measure(
      text = AnnotatedString(text),
      style = style,
      maxLines = 1,
      softWrap = false,
    ).size.width

    if (name.isEmpty() || limit <= 0 || widthOf("$verb「$name」") <= limit) {
      return@remember name
    }
    // 从尾部逐字削，把「…」和闭合的」算进每次试量里 —— 这样最后一次成功的长度
    // 就是「带省略号也放得下」的最大长度，不会出现「削完又溢出」
    var cut = name.length
    while (cut > 0) {
      // 代理对（emoji / 部分生僻字）不能切一半，切一半会渲染成方框
      if (name[cut - 1].isHighSurrogate()) {
        cut--
        continue
      }
      val candidate = name.substring(0, cut).trimEnd()
      if (candidate.isNotEmpty() && widthOf("$verb「$candidate…」") <= limit) {
        return@remember candidate
      }
      cut--
    }
    // 极端窄（超长动词 + 超大字号）：只留「…」，括号仍然闭合 ⇒「收藏「…」」
    "…"
  }
}

/**
 * 长按 / 更多菜单顶部那行「条目名」。
 *
 * ⚠️ **必须给宽度上限**：`DropdownMenu` 的内容列是按 `IntrinsicSize.Max` 量宽的，
 * 一个不设上限的单行 `Text` 会以**整串文字**的固有宽度把整个菜单撑开 ——
 * `maxLines = 1` + `Ellipsis` 只有在「被约束到放不下」时才生效，而菜单里恰好
 * 没人约束它。名字一长菜单就横跨半屏（用户反馈「标题很长会把弹窗撑的很开」）。
 *
 * 208dp ≈ 一行 10~12 个汉字：够认出是哪个条目，又不至于让菜单变成一条横幅。
 */
@Composable
private fun MenuHeaderTitle(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    // 顺序要紧：widthIn 在外层 ⇒ 连 12dp 的内边距一起算进这 208dp，菜单不会被"多出 24dp"
    modifier = Modifier.widthIn(max = 208.dp).padding(horizontal = 12.dp, vertical = 8.dp),
  )
}

/**
 * 「跳转到」导航弹窗（点顶栏标题弹出）。
 *
 * 列出 **连接根目录 → 当前目录** 的全部路径层级，点任意一层直接跳过去 ——
 * 多层级目录里不用再一层层按「上一级」，也不止是「回首页」这一个出口。
 *
 * 范式参考 AlistClientN 的路径导航（`lib/screen/file_list/file_list_screen.dart`
 * 的 `_showPathNavigator`，用户自己写的那版），并把它几处边界问题修掉了：
 *
 * 1. **列表顺序**：它用 `crumbs.reversed().skip(1)`，于是「根目录」之后紧跟着的是
 *    **最靠近的上级**、越往下越远 —— 读起来不是面包屑，而这里改成
 *    根目录 → 逐级向下的自然顺序（与本地文件夹层级一致）。
 * 2. **当前层**：它把当前层 `skip` 掉，用户看不出自己站在哪一层。这里保留当前层、
 *    用勾号标出（点它只是关窗）。
 * 3. **路径尾斜杠**：它按 `path.split('/')` 拼 `fullPath`，若原路径带尾斜杠会拼出
 *    `/a/b/`。这里统一 `trim('/')` 归一化后再逐级拼。
 * 4. **无匹配时的破坏性**：它的 `_navigateToPath` 先用 `Get.until` 弹栈再判断是否
 *    匹配，目标路径没匹配上就把整条导航栈弹空了。这里改成「栈里有就截栈、没有就
 *    只 push」，见调用方 `navigateToPath`。
 * 5. **根目录**：它对根目录直接 `return`，点标题毫无反馈。这里根目录干脆不给入口
 *    （标题不带下拉箭头、也不接管点击）—— 保留原有的「点标题切深浅色」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PathNavigatorSheet(
  /** 连接名（「根目录」那一行的副标题，让用户知道这是哪台服务器） */
  connectionName: String,
  /** 当前目录完整路径（弹窗标题下那行；同时是「我在哪」的判据） */
  currentPath: String,
  /** 根目录 → 当前目录，逐级 (完整路径 to 显示名) */
  levels: List<Pair<String, String>>,
  onDismiss: () -> Unit,
  /** 选中某一层（传该层的完整路径） */
  onSelect: (String) -> Unit,
) {
  // ⚠️ 必须跳过「半屏」锚点：层级深时内容会过半屏，默认会多出 PartiallyExpanded，
  //    滚到底/滚回顶就在「半屏 ↔ 全屏」之间来回弹，看起来正是「滚内容把抽屉拽动了」。
  //    只有一个 Expanded 锚点，内容有多长就撑多高（上限由下面 heightIn 兜住）。
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  // 尾斜杠归一化：只用于判「这一行是不是我当前所在的那层」
  fun normalize(path: String) = path.trimEnd('/').ifEmpty { "/" }
  val currentNormalized = normalize(currentPath)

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
          text = currentPath,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(top = 2.dp),
        )
      }

      HorizontalDivider()

      // 层级一般不多（几层到十几层），用普通 Column + 纵向滚动即可；
      // 给个最大高度上限，免得深目录把整屏铺满。
      // ⚠️ 手势隔离层必须挂在 `verticalScroll` **外层**（见 rememberSheetContentScrollGuard）：
      //    没有它，滚到头以后余下的拖拽/位移会交给抽屉的 anchoredDraggable 与 nestedScroll
      //    连接 ⇒ 内层滚动带着整个抽屉上下跑。
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .then(rememberSheetContentScrollGuard())
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
      ) {
        levels.forEach { (path, label) ->
          val isCurrent = normalize(path) == currentNormalized
          val isRoot = normalize(path) == "/"
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                // 当前层点了只关窗（已经在那一层了，跳过去是空动作）
                .clickable { if (isCurrent) onDismiss() else onSelect(path) }
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = if (isRoot) Icons.Default.Home else Icons.Default.Folder,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                color =
                  if (isCurrent) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.onSurface
                  },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                // 根目录那行副标题给连接名（比一个赤裸的 "/" 有用）；
                // 其余层级给完整路径，长路径截断。
                text = if (isRoot) connectionName.ifBlank { "/" } else path,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (isCurrent) {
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
}

@Composable
private fun NetworkBrowserContent(
  /** 过滤后的列表（类型筛选 + 搜索词都已应用） */
  files: List<NetworkFile>,
  connectionId: Long,
  isLoading: Boolean,
  isRefreshing: MutableState<Boolean>,
  error: String?,
  isGridView: Boolean,
  /**
   * 滚动 state 由上层（NetworkBrowserScreen.Content）持有并传下来。
   *
   * 不在这里 `remember`：保存挂在「本页组合被销毁」上、恢复要等条目落位后统一驱动，
   * 两头都在上层（见那边注释）。这里只负责把 state 接到 LazyGrid / LazyColumn 上。
   */
  gridState: LazyGridState,
  listState: LazyListState,
  /** 当前搜索词（空 = 没在搜），只用于空态文案 */
  searchQuery: String,
  /** 是否有类型被筛掉（空态文案用） */
  anyTypeHidden: Boolean,
  /** 文件夹封面缓存（path → 封面引用：视频海报 URL 或图片 path）；功能关闭时传空 Map */
  folderCovers: Map<String, String?>,
  /** 封面懒加载触发点；功能关闭时传 null */
  coverTrigger: ((String) -> Unit)?,
  /** 网格卡标题行数（设置项：一行 / 两行 / 全显） */
  titleMaxLines: Int,
  /** 时间分组方式（不分组 / 按年份 / 按年月） */
  groupMode: NetworkGroupMode,
  /** 时间桶是否「旧→新」（仅「时间升序」时为 true，见调用点） */
  bucketAscending: Boolean,
  /** 按文件类型强制分组（文件夹 → 视频 → 图片 → 其他，仅网络浏览） */
  typeGrouped: Boolean,
  /** 未过滤的条目数（区分「目录真空」与「全被筛掉」） */
  totalCount: Int,
  onRefresh: suspend () -> Unit,
  onFolderClick: (NetworkFile) -> Unit,
  onPhotoClick: (NetworkFile) -> Unit,
  onVideoClick: (NetworkFile) -> Unit,
  /**
   * 长按条目的回调；null = 当前协议不支持写操作，长按需忽略
   * （不给入口，免得弹个菜单出来点了全是报错）。
   *
   * 第二个参数是**手指坐标（root）** —— 菜单要锚定到它旁边（见 Emby 媒体库）。
   */
  onFileLongClick: ((NetworkFile, Offset) -> Unit)? = null,
  /**
   * 多选态（**显式开关**，不是「选中集非空」的派生态 —— 理由见调用方
   * `NetworkBrowserScreen.Content` 里那段注释）。
   */
  selectionMode: Boolean = false,
  /** 已勾选的条目 path 集合（只在 [selectionMode] 为 true 时有意义） */
  selectedPaths: Set<String> = emptySet(),
  /**
   * 非空时**整体接管**条目点击：多选态下点谁都等于「切换勾选」，
   * 不再打开文件夹 / 查看器 / 播放器。四种卡型共用这一个入口，
   * 免得「文件夹能勾、照片不能勾」这种半截状态。
   */
  onItemClickOverride: ((NetworkFile) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {

  // Load connection details（走仓库而不是直接读 DAO —— 密码落盘是密文，仓库会负责解密）
  val repository = org.koin.compose.koinInject<NetworkRepository>()
  var connection by remember { mutableStateOf<NetworkConnection?>(null) }

  LaunchedEffect(connectionId) {
    connection = repository.getConnectionById(connectionId)
  }

  // 四分法。remember(files)：大目录（上千条）每次重组都过滤一遍纯浪费，
  // files 不变就直接拿旧结果。
  val folders = remember(files) { files.filter { it.isDirectory } }
  val photos = remember(files) { files.filter { it.isPhoto() } }
  val videos = remember(files) { files.filter { it.isVideoFile() } }
  val others = remember(files) { files.filter { it.type() == NetworkFileType.OTHER } }
  // 网格内容：与列表视图**同一口径** —— 直接沿用 files 的顺序，不再自己排一遍。
  // ⚠️ 这里原来写的是 `folders + (photos + videos).sortedBy { it.name.lowercase() }`，
  // 那是个隐蔽的 bug：`files` 从 ViewModel 出来时**已经**按用户选的排序键排过
  // （`networkFileComparator` = 文件夹恒在前 + 排序键 + 名称兜底），网格再按名称
  // 排一次 = 把用户的排序选择丢掉。表现就是「列表视图里排序生效、网格视图里没反应」。
  // 而纯目录的那一层（如 TOKYO 下全是 e0xx 子目录）整个走 `folders +`、没被重排，
  // 看起来「排序是好的」，于是很容易误判成「只有某些文件夹排序失效」——实际是
  // 「只有媒体被重排」，跟在哪一层无关。
  // 仍然排除 OTHER（字幕 / nfo 等）：网格只铺能渲染成卡片的条目（与空态文案一致）。
  // 照片与视频保持**混排**（不再按类型分屏），顺序仍由上面的排序键决定。
  val gridItems = remember(files) {
    files.filter { it.isDirectory || it.isPhoto() || it.isVideoFile() }
  }

  // 空态文案：把「目录真的空」「搜索没命中」「筛选把内容滤光了」三种情况说清楚，
  // 别甩一个空网格让人猜。
  val filteredEmptyMessage =
    when {
      searchQuery.isNotBlank() -> "没有匹配「$searchQuery」的内容，换个关键词"
      anyTypeHidden -> "当前筛选条件下没有内容，可勾选上方更多类型"
      else -> "此目录下只有其他类型文件（字幕、nfo 等）；切换到列表视图可查看全部文件"
    }

  when {
    isLoading -> {
      // 骨架屏替掉原先居中的转圈：转圈只说明「在加载」，骨架顺带把「待会儿会出现
      // 什么」先摆出来，内容落地时不会整屏跳变。版式按当前视图模式选 ——
      // 网格 3 列 1:1（与 NetworkBrowserGrid 一致），列表是「左缩略图 + 右两行」。
      if (isGridView) {
        BrowserSkeletonGrid(
          columns = 3,
          ratio = 1f,
          itemCount = 12,
          modifier = modifier,
        )
      } else {
        BrowserSkeletonRows(
          itemCount = 9,
          thumbWidth = 64.dp,
          thumbRatio = 16f / 9f,
          modifier = modifier,
        )
      }
    }

    error != null -> {
      Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        EmptyState(
          icon = Icons.Filled.Folder,
          title = "加载文件出错",
          message = error,
        )
      }
    }

    // 目录本身是空的（没有任何条目）
    files.isEmpty() && totalCount == 0 -> {
      Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        EmptyState(
          icon = Icons.Filled.Folder,
          title = "空文件夹",
          message = "该文件夹中没有文件或子目录",
        )
      }
    }

    // 有内容但全被滤掉（搜索词没命中 / 类型全关）
    files.isEmpty() -> {
      Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        EmptyState(
          icon = Icons.Filled.Folder,
          title = "没有可显示的内容",
          message = filteredEmptyMessage,
        )
      }
    }

    // 网格视图下没有可渲染的卡片（整个目录只有 OTHER 文件时会出现）：
    // 友好提示说清楚「有哪些东西、去哪看」，别甩一个空网格
    isGridView && gridItems.isEmpty() -> {
      Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        EmptyState(
          icon = Icons.Filled.Folder,
          title = "没有图片或视频",
          message = filteredEmptyMessage,
        )
      }
    }

    isGridView -> {
      NetworkBrowserGrid(
        items = gridItems,
        connectionId = connectionId,
        gridState = gridState,
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        onFolderClick = onFolderClick,
        onPhotoClick = onPhotoClick,
        onVideoClick = onVideoClick,
        folderCovers = folderCovers,
        coverTrigger = coverTrigger,
        titleMaxLines = titleMaxLines,
        groupMode = groupMode,
        bucketAscending = bucketAscending,
        typeGrouped = typeGrouped,
        onFileLongClick = onFileLongClick,
        selectionMode = selectionMode,
        selectedPaths = selectedPaths,
        onItemClickOverride = onItemClickOverride,
        modifier = modifier,
      )
    }

    else -> {
      NetworkBrowserList(
        folders = folders,
        photos = photos,
        videos = videos,
        others = others,
        connection = connection,
        connectionId = connectionId,
        listState = listState,
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        onFolderClick = onFolderClick,
        onPhotoClick = onPhotoClick,
        onVideoClick = onVideoClick,
        folderCovers = folderCovers,
        coverTrigger = coverTrigger,
        groupMode = groupMode,
        bucketAscending = bucketAscending,
        typeGrouped = typeGrouped,
        onFileLongClick = onFileLongClick,
        selectionMode = selectionMode,
        selectedPaths = selectedPaths,
        onItemClickOverride = onItemClickOverride,
        modifier = modifier,
      )
    }
  }
}

/**
 * 网格里「类型分组」的一段：类型 + 段头文案 + 段内时间桶。
 *
 * 只在类型分组开启时构造（关闭走老结构：文件夹平铺 + 媒体混排）。
 * 段内的时间桶**外层**就是这一段，所以网格天然是「类型在外、时间在内」。
 */
private data class NetworkGridTypeSection(
  val type: NetworkFileType,
  val label: String,
  val periodGroups: List<NetworkPeriodGroup>,
)

/**
 * 网格视图：统一卡型混排（文件夹在前，照片 + 视频沿用当前排序混排）。
 *
 * 排序沿用 [NetworkBrowserScreen] 传来的 `gridItems` 顺序 —— 也就是用户在顶栏
 * 选的排序键，这里**不再二次排序**（见该处注释）。
 *
 * 两条渲染路径（[typeGrouped] 决定走哪条）：
 * - **关闭**（默认）：文件夹平铺在最前，照片与视频**混排**后再按时间桶切段；
 * - **开启**：先按类型切成 文件夹 → 视频 → 图片 三段（段头占满整行），段内再叠时间桶。
 *   网格里没有「其他」段 —— 网格本来就不渲染 OTHER（字幕 / nfo），它们在列表视图里。
 * 两条路径都只 partition、不重排，所以段内顺序恒等于用户选的排序。
 *
 * 固定 3 列：混合内容没有「海报比例」可依赖，1:1 卡 + 3 列是手机宽度下
 * 缩略图尺寸与信息密度的平衡点（与 Emby 照片网格默认列数一致）。
 */
@Composable
private fun NetworkBrowserGrid(
  items: List<NetworkFile>,
  connectionId: Long,
  /**
   * 滚动 state 由上层持有并传入（保存 / 恢复 / 排序回顶都在上层驱动，
   * 见 NetworkBrowserScreen.Content 的注释）—— 这里只负责接上。
   */
  gridState: LazyGridState,
  isRefreshing: MutableState<Boolean>,
  onRefresh: suspend () -> Unit,
  onFolderClick: (NetworkFile) -> Unit,
  onPhotoClick: (NetworkFile) -> Unit,
  onVideoClick: (NetworkFile) -> Unit,
  folderCovers: Map<String, String?>,
  coverTrigger: ((String) -> Unit)?,
  titleMaxLines: Int,
  /** 时间分组方式（不分组 / 按年份 / 按年月） */
  groupMode: NetworkGroupMode,
  /** 时间桶是否「旧→新」（仅「时间升序」时为 true） */
  bucketAscending: Boolean,
  /** 按文件类型强制分组（文件夹 → 视频 → 图片；网格不渲染其他类型） */
  typeGrouped: Boolean,
  /** 长按条目；null = 协议不支持写操作，卡片不挂长按。第二参 = 手指坐标 */
  onFileLongClick: ((NetworkFile, Offset) -> Unit)? = null,
  /** 多选态（见 [NetworkBrowserContent] 的同名参数） */
  selectionMode: Boolean = false,
  selectedPaths: Set<String> = emptySet(),
  onItemClickOverride: ((NetworkFile) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val navigationBarHeight = LocalNavigationBarHeight.current

  // 文件夹**不进时间桶**：它们是导航，恒在最前（与列表视图的 L1 一致）。
  // 只有媒体（照片 + 视频混排）参与按年/月切分。
  val gridFolders = remember(items) { items.filter { it.isDirectory } }
  val gridMedia = remember(items) { items.filter { !it.isDirectory } }
  val mediaGroups =
    remember(gridMedia, groupMode, bucketAscending) {
      groupNetworkFilesByPeriod(gridMedia, groupMode, bucketAscending)
    }
  // 只有真的要画表头时才省年份；只有一个桶（title 全 null）时不能省
  val dateHasYear = mediaGroups.none { it.title != null }

  // ── 按文件类型强制分组（v169）──
  // 只在开启时算。类型段 = 文件夹 → 视频 → 图片（网格本来就不渲染 OTHER，
  // 见 `gridItems` 的过滤，所以这里恒为三段以内）。
  //
  // 段内顺序直接沿用 `items`（全局排序的结果）—— `groupBy` 只 partition、不重排，
  // 所以「每一类内部各自按当前排序键排」天然成立，不需要为三类各排一遍。
  // 段内再叠时间桶：**类型在外、时间在内**（先分类型，类里再按年月切）。
  val typeSections =
    remember(items, typeGrouped, groupMode, bucketAscending) {
      if (!typeGrouped) {
        emptyList()
      } else {
        groupNetworkFilesByType(items).map { bucket ->
          NetworkGridTypeSection(
            type = bucket.type,
            label = bucket.label,
            periodGroups =
              if (bucket.type == NetworkFileType.FOLDER) {
                // 文件夹不按时间切（与老结构一致：它们是导航，时间戳是建/挪时间）
                listOf(NetworkPeriodGroup(null, bucket.files))
              } else {
                groupNetworkFilesByPeriod(bucket.files, groupMode, bucketAscending)
              },
          )
        }
      }
    }
  // 只有一段时不画类型段头：一行标题框住全部内容是纯噪音
  // （与时间桶「单桶不画头」同一原则）
  val showTypeHeaders = typeSections.size > 1

  // 网格条目发射器：类型段 / 老结构两条渲染路径共用，卡片参数别复制两遍。
  // 写成 LazyGridScope 的局部扩展，`Modifier.animateItem()` 才拿得到条目作用域。
  fun LazyGridScope.cells(files: List<NetworkFile>, showYear: Boolean) {
    items(files, key = { it.path }) { file ->
      NetworkGridCell(
        file = file,
        connectionId = connectionId,
        folderCovers = folderCovers,
        coverTrigger = coverTrigger,
        titleMaxLines = titleMaxLines,
        showYear = showYear,
        onFileLongClick = onFileLongClick,
        onFolderClick = onFolderClick,
        onPhotoClick = onPhotoClick,
        onVideoClick = onVideoClick,
        selectionMode = selectionMode,
        selected = selectedPaths.contains(file.path),
        onItemClickOverride = onItemClickOverride,
        modifier = Modifier.animateItem(),
      )
    }
  }

  PullRefreshGridBox(
    isRefreshing = isRefreshing,
    onRefresh = onRefresh,
    gridState = gridState,
    modifier = modifier.fillMaxSize(),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(bottom = navigationBarHeight),
    ) {
      // 滚动条走统一外壳（全局开关 + 出现时机 + 外观都在里面，见 ui/utils/SideScrollbar.kt）
      LazyGridSideScrollbar(state = gridState) {
        LazyVerticalGrid(
          columns = GridCells.Fixed(3),
          state = gridState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(
            start = 8.dp,
            end = 8.dp,
            top = 8.dp,
            bottom = navigationBarHeight,
          ),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (typeGrouped) {
            // ── 类型优先（v169）：文件夹 → 视频 → 图片，段内再切时间桶 ──
            typeSections.forEach { section ->
              if (showTypeHeaders) {
                item(key = "type:${section.type.name}", span = { GridItemSpan(maxLineSpan) }) {
                  SectionHeader(section.label)
                }
              }
              // 要不要省年份**按本段自己**算：某一段只有一个桶、另一段有多个，
              // 全局口径会让没桶头的那段丢掉年份（见 v167）
              val sectionHasYear = section.periodGroups.none { it.title != null }
              section.periodGroups.forEach { group ->
                val title = group.title
                if (title != null) {
                  item(
                    key = "type-period:${section.type.name}:$title",
                    span = { GridItemSpan(maxLineSpan) },
                  ) {
                    NetworkPeriodHeader(title)
                  }
                }
                cells(group.files, sectionHasYear)
              }
            }
          } else {
            // 文件夹：平铺，不分组
            cells(gridFolders, true)
            // 媒体：按时间桶切段，桶头占满整行（GridItemSpan(maxLineSpan)）
            mediaGroups.forEach { group ->
              if (group.title != null) {
                item(key = "period:${group.title}", span = { GridItemSpan(maxLineSpan) }) {
                  NetworkPeriodHeader(group.title)
                }
              }
              cells(group.files, dateHasYear)
            }
          }
        }
      }
    }
  }
}

/**
 * 多选态下包住任意一种卡片的**选中外壳**：左上角勾选圈 + 选中后整格淡染。
 *
 * ## 为什么用「外壳」而不是给四种卡各加一个 `isSelected`
 *
 * 网络浏览有四种卡（[NetworkMediaCard] / [NetworkFolderCard] / [NetworkPhotoRow] /
 * [NetworkVideoCard] / [NetworkOtherFileRow]），其中只有两种恰好带 `isSelected`。
 * 逐个补参数 = 五处重复的染色 + 五处重复的勾选圈，而且「其他文件」那一行根本没有
 * 点击入口（它是纯展示行），补到最后必然漏一个 —— 漏掉的那个在多选态里就成了
 * 「点不动、也看不出选没选」的死格子。包一层外壳一次解决全部。
 *
 * ## 为什么不挡触摸
 *
 * 染色层与勾选圈都**不带任何 pointerInput**：Compose 的命中测试只认有 pointer
 * 输入的节点，所以点击照旧落到下面的卡片上（卡片自己决定是「打开」还是「勾选」，
 * 见 [NetworkGridCell] 与 [NetworkBrowserList] 的点击接管）。
 * 只有 [onClick] 非空时才在外壳上挂 clickable —— 那是给「本来不能点的行」用的
 * （其他文件行），让它在多选态里也能被勾中。
 */
@Composable
private fun NetworkSelectableFrame(
  selected: Boolean,
  selectionMode: Boolean,
  modifier: Modifier = Modifier,
  /** 仅当内容本身没有点击处理时才需要（多选态下补一个「勾选」入口） */
  onClick: (() -> Unit)? = null,
  content: @Composable () -> Unit,
) {
  Box(
    modifier =
      if (onClick != null && selectionMode) {
        modifier.clickable(onClick = onClick)
      } else {
        modifier
      },
  ) {
    content()
    if (selectionMode) {
      if (selected) {
        Box(
          modifier =
            Modifier.matchParentSize().background(
              MaterialTheme.colorScheme.tertiary.copy(alpha = 0.26f),
              RoundedCornerShape(LocalCardCorner.current),
            ),
        )
      }
      Box(
        modifier =
          Modifier.align(Alignment.TopStart)
            .padding(6.dp)
            .size(22.dp)
            .clip(CircleShape)
            .background(
              if (selected) {
                MaterialTheme.colorScheme.primary
              } else {
                // 未选中也用黑底 35%：照片五颜六色，纯描边在一些图上几乎看不见
                Color.Black.copy(alpha = 0.35f)
              },
            ),
        contentAlignment = Alignment.Center,
      ) {
        if (selected) {
          Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "已选择",
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onPrimary,
          )
        }
      }
    }
  }
}

/**
 * 网格里的一个条目（1 列宽）：按类型分发点击，其余全交给 [NetworkMediaCard]。
 *
 * 抽出来是因为网格现在有两条渲染路径（文件夹平铺 / 媒体按时间桶）——
 * 卡片体复制两遍迟早走样，收口到一处。
 */
@Composable
private fun NetworkGridCell(
  file: NetworkFile,
  connectionId: Long,
  folderCovers: Map<String, String?>,
  coverTrigger: ((String) -> Unit)?,
  titleMaxLines: Int,
  showYear: Boolean,
  onFileLongClick: ((NetworkFile, Offset) -> Unit)?,
  onFolderClick: (NetworkFile) -> Unit,
  onPhotoClick: (NetworkFile) -> Unit,
  onVideoClick: (NetworkFile) -> Unit,
  /** 多选态 / 是否被勾选 / 点击接管（三者一起决定这一格的交互语义） */
  selectionMode: Boolean,
  selected: Boolean,
  onItemClickOverride: ((NetworkFile) -> Unit)?,
  /**
   * ⚠️ 必须由调用点传入（`Modifier.animateItem()`）：它是 `LazyGridItemScope` 的扩展，
   *    只有 `items { }` 的 lambda 里拿得到那个接收者 —— 在本函数里写会编译不过。
   */
  modifier: Modifier = Modifier,
) {
  // 选中态的外壳：勾选圈与染色都盖在卡片上（卡片自己不知道多选这回事）。
  // ⚠️ 外壳要挂 animateItem（重排动画是整格的，不是卡片内部的）。
  NetworkSelectableFrame(
    selected = selected,
    selectionMode = selectionMode,
    modifier = modifier,
  ) {
    NetworkMediaCard(
      file = file,
      connectionId = connectionId,
      onClick = {
        if (onItemClickOverride != null) {
          onItemClickOverride(file)
        } else {
          when (file.type()) {
            NetworkFileType.FOLDER -> onFolderClick(file)
            NetworkFileType.PHOTO -> onPhotoClick(file)
            NetworkFileType.VIDEO -> onVideoClick(file)
            NetworkFileType.OTHER -> Unit // 网格里不渲染，兜底
          }
        }
      },
      // 文件夹封面：缓存里有就用（功能关闭时 Map 是空的 ⇒ 全是 null），
      // 没有就让卡片触发懒加载（coverTrigger 为 null 时不触发）。
      // 值是「封面引用」（视频海报 URL / 图片 path），渲染分流在 FolderCoverImage。
      coverRef = if (file.isDirectory) folderCovers[file.path] else null,
      titleMaxLines = titleMaxLines,
      showYear = showYear,
      onCoverNeeded = coverTrigger,
      onLongClick =
        if (onFileLongClick == null) null else { { offset -> onFileLongClick(file, offset) } },
    )
  }
}

/**
 * 时间桶的表头（年 / 年月）。
 *
 * 视觉上比类型段头 [SectionHeader] **轻一级**（labelLarge + onSurfaceVariant，
 * 不带主色）：段头是「这是什么」，桶头是「这堆是什么时候的」，层级本来就更低；
 * 两者都用主色会互相抢注意力。
 */
@Composable
private fun NetworkPeriodHeader(title: String, modifier: Modifier = Modifier) {
  Text(
    text = title,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp),
  )
}

/**
 * 列表视图里的一段：类型 + 段头文案 + 段内时间桶 + 本段是否还要显示年份。
 *
 * 为什么要有它：段序有两种口径（开类型分组 = 文件夹→视频→图片→其他，
 * 关闭 = 文件夹→图片→视频→其他），若把四种行的渲染各写两遍，迟早走样。
 * 收成「先算段、再统一发射」后，口径差异只存在于 `order` 那一行。
 */
private data class NetworkListSection(
  val type: NetworkFileType,
  val label: String,
  val periodGroups: List<NetworkPeriodGroup>,
  /** 本段没有任何时间桶头时才需要带年份（否则日期会丢年份，见 v167） */
  val hasYear: Boolean,
)

/**
 * 列表视图：分 section 展示（文件夹 / 视频 / 图片 / 其他，或关闭类型分组时的
 * 文件夹 / 图片 / 视频 / 其他）。
 *
 * 保留旧版的 section 头与滚动条行为；照片行 [NetworkPhotoRow] 与
 * 其他文件行 [NetworkOtherFileRow] 是这次改造新增的两种卡。
 */
@Composable
private fun NetworkBrowserList(
  folders: List<NetworkFile>,
  photos: List<NetworkFile>,
  videos: List<NetworkFile>,
  others: List<NetworkFile>,
  connection: NetworkConnection?,
  connectionId: Long,
  /**
   * 滚动 state 由上层持有并传入（保存 / 恢复 / 排序回顶都在上层驱动，
   * 见 NetworkBrowserScreen.Content 的注释）—— 这里只负责接上。
   *
   * ⚠️ 绝不能在这里写 `LazyListState()`（不带 remember）：每次重组都新建一个 state，
   *    滚动位置归零 ⇒「列表滑不动、每次加载都弹回顶部」，还会顺带让下拉刷新在
   *    任何位置都处于启用状态（手势冲突）。上层的 `rememberLazyListState()` 正是
   *    为这个毛病存在的，别把它改回局部新建。
   */
  listState: LazyListState,
  isRefreshing: MutableState<Boolean>,
  onRefresh: suspend () -> Unit,
  onFolderClick: (NetworkFile) -> Unit,
  onPhotoClick: (NetworkFile) -> Unit,
  onVideoClick: (NetworkFile) -> Unit,
  folderCovers: Map<String, String?>,
  coverTrigger: ((String) -> Unit)?,
  /** 时间分组方式（不分组 / 按年份 / 按年月） */
  groupMode: NetworkGroupMode,
  /** 时间桶是否「旧→新」（仅「时间升序」时为 true） */
  bucketAscending: Boolean,
  /** 按文件类型强制分组（文件夹 → 视频 → 图片 → 其他） */
  typeGrouped: Boolean,
  /** 长按条目；null = 协议不支持写操作，卡片不挂长按。第二参 = 手指坐标 */
  onFileLongClick: ((NetworkFile, Offset) -> Unit)? = null,
  /** 多选态（见 [NetworkBrowserContent] 的同名参数） */
  selectionMode: Boolean = false,
  selectedPaths: Set<String> = emptySet(),
  onItemClickOverride: ((NetworkFile) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val navigationBarHeight = LocalNavigationBarHeight.current

  // 三个媒体段各自切时间桶（文件夹段不分组 —— 它们恒在最前，与网格一致）。
  // 传进来的三段已经是全局排序的结果，所以桶内顺序天然正确，这里不重排。
  val photoGroups =
    remember(photos, groupMode, bucketAscending) {
      groupNetworkFilesByPeriod(photos, groupMode, bucketAscending)
    }
  val videoGroups =
    remember(videos, groupMode, bucketAscending) {
      groupNetworkFilesByPeriod(videos, groupMode, bucketAscending)
    }
  val otherGroups =
    remember(others, groupMode, bucketAscending) {
      groupNetworkFilesByPeriod(others, groupMode, bucketAscending)
    }

  // ── 段的先后（v169）──
  // 两种口径只有一处差别：**视频段与图片段谁在前**。
  //   开启类型分组 ⇒ 文件夹 → 视频 → 图片 → 其他（= NETWORK_TYPE_GROUP_ORDER）
  //   关闭         ⇒ 文件夹 → 图片 → 视频 → 其他（老顺序，一个字都不动）
  // 段头文案统一从 networkTypeGroupLabel 取，与类型分组同源，两处不会漂移。
  //
  // ⚠️ 这里只重排「段」，段内一律沿用传进来的顺序 —— 也就是用户的排序键 + 方向，
  //    所以「各类型内部各自排序、互不影响」在两种口径下都成立。
  // ⚠️ 与「按文件类型排序」这个排序维度无关（那是 typeSortKey，顺序是 文件夹→视频→图片→其他）。
  val sections =
    remember(folders, photos, videos, others, photoGroups, videoGroups, otherGroups, typeGrouped) {
      fun section(
        type: NetworkFileType,
        files: List<NetworkFile>,
        groups: List<NetworkPeriodGroup>,
      ): NetworkListSection? =
        if (files.isEmpty()) {
          // 空段整段不产出：段头下面空着比没有更糟
          null
        } else {
          NetworkListSection(
            type = type,
            label = networkTypeGroupLabel(type),
            periodGroups = groups,
            // 只在「本段真的有桶头」时省年份；一个桶头都没有就得保留，否则日期丢年份
            hasYear = groups.none { it.title != null },
          )
        }

      // 文件夹不参与时间切分：它们是导航，时间戳是建/挪时间（与网格口径一致）
      val folderSection =
        section(NetworkFileType.FOLDER, folders, listOf(NetworkPeriodGroup(null, folders)))
      val byType =
        listOfNotNull(
          folderSection,
          section(NetworkFileType.PHOTO, photos, photoGroups),
          section(NetworkFileType.VIDEO, videos, videoGroups),
          section(NetworkFileType.OTHER, others, otherGroups),
        ).associateBy { it.type }

      val order =
        if (typeGrouped) {
          listOf(
            NetworkFileType.FOLDER,
            NetworkFileType.VIDEO,
            NetworkFileType.PHOTO,
            NetworkFileType.OTHER,
          )
        } else {
          listOf(
            NetworkFileType.FOLDER,
            NetworkFileType.PHOTO,
            NetworkFileType.VIDEO,
            NetworkFileType.OTHER,
          )
        }
      order.mapNotNull { byType[it] }
    }

  PullRefreshBox(
    isRefreshing = isRefreshing,
    onRefresh = onRefresh,
    listState = listState,
    modifier = modifier.fillMaxSize(),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(bottom = navigationBarHeight),
    ) {
      // 滚动条走统一外壳（全局开关 + 出现时机 + 外观都在里面，见 ui/utils/SideScrollbar.kt）
      LazyListSideScrollbar(state = listState) {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(
            start = 8.dp,
            end = 8.dp,
            top = 8.dp,
            bottom = navigationBarHeight,
          ),
        ) {
          // 段是按顺序算好的（见上面的 `sections`），这里只负责统一发射。
          // 四种行的渲染只写一份：段序差异完全交给 `sections` 的顺序，
          // 不在这里复制「图片段 / 视频段」两套分支。
          sections.forEach { section ->
            item(key = "section:${section.type.name}") {
              SectionHeader(section.label)
            }
            section.periodGroups.forEach { group ->
              val title = group.title
              if (title != null) {
                item(key = "section-period:${section.type.name}:$title") {
                  NetworkPeriodHeader(title)
                }
              }
              items(
                items = group.files,
                key = { it.path },
              ) { file ->
                // 点击接管：多选态下点谁都是「勾一下」（四种行共用同一口径，
                // 见 NetworkBrowserContent 的 onItemClickOverride）
                val clickOverride = onItemClickOverride
                val selected = selectedPaths.contains(file.path)
                val longPress =
                  if (onFileLongClick == null) {
                    null
                  } else {
                    { offset: Offset -> onFileLongClick(file, offset) }
                  }
                when (section.type) {
                  NetworkFileType.FOLDER ->
                    NetworkSelectableFrame(
                      selected = selected,
                      selectionMode = selectionMode,
                      modifier = Modifier.animateItem(),
                    ) {
                      NetworkFolderCard(
                        file = file,
                        connectionId = connectionId,
                        onClick = {
                          if (clickOverride != null) clickOverride(file) else onFolderClick(file)
                        },
                        coverRef = folderCovers[file.path],
                        onCoverNeeded = coverTrigger,
                        onLongClick = longPress,
                      )
                    }

                  NetworkFileType.PHOTO ->
                    NetworkSelectableFrame(
                      selected = selected,
                      selectionMode = selectionMode,
                      modifier = Modifier.animateItem(),
                    ) {
                      NetworkPhotoRow(
                        file = file,
                        connectionId = connectionId,
                        onClick = {
                          if (clickOverride != null) clickOverride(file) else onPhotoClick(file)
                        },
                        onLongClick = longPress,
                        showYear = section.hasYear,
                      )
                    }

                  // 连接没加载完就不出视频卡（老行为，别改成占位卡）
                  NetworkFileType.VIDEO ->
                    connection?.let { conn ->
                      NetworkSelectableFrame(
                        selected = selected,
                        selectionMode = selectionMode,
                        modifier = Modifier.animateItem(),
                      ) {
                        NetworkVideoCard(
                          file = file,
                          connection = conn,
                          onClick = {
                            if (clickOverride != null) clickOverride(file) else onVideoClick(file)
                          },
                          onLongClick = longPress,
                          showYear = section.hasYear,
                        )
                      }
                    }

                  // 字幕 / nfo 等，纯展示。⚠️ 这一行平时**不可点**（点了没有语义），
                  // 但多选态必须能勾中它 —— 所以把 clickable 挂在外壳上。
                  NetworkFileType.OTHER ->
                    NetworkSelectableFrame(
                      selected = selected,
                      selectionMode = selectionMode,
                      modifier = Modifier.animateItem(),
                      onClick = clickOverride?.let { { it(file) } },
                    ) {
                      NetworkOtherFileRow(
                        file = file,
                        showYear = section.hasYear,
                      )
                    }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SectionHeader(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleMedium,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
  )
}

/**
 * 当前目录的项目数。
 *
 * 数值始终取**过滤后**的条数（类型筛选 + 搜索词都已生效）：用户要看的是「马上会看到的
 * 这个列表有多少条」，不是「服务端返回了多少条」。被收窄时再补上总数（`12 / 348 项`），
 * 否则「这个文件夹只有 12 个」会被误当成没加载全。
 *
 * 放控制条右侧而不是顶栏：这一行本来就是「筛选 / 排序」的作用区，数字紧挨着产生它的
 * 控件，因果关系一眼可见；顶栏宽度要留给文件夹名（见本页顶栏的注释）。
 */
@Composable
private fun NetworkFolderItemCount(
  shown: Int,
  total: Int,
  modifier: Modifier = Modifier,
) {
  Text(
    text = if (shown == total) "共 $total 项" else "$shown / $total 项",
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1,
    modifier = modifier,
  )
}

/**
 * 类型筛选按钮：一个「筛选」chip，点开小窗勾选类型。
 *
 * 为什么从四个 chip 收成一个按钮：四个 chip 一行放不下就横滚，还跟排序按钮
 * 抢控制条的位置；而且「显示全部」这种派生态放在 chip 上，语义也绕。
 * 收成按钮后控制条只剩两个紧凑控件，勾选观感参考 Emby 媒体库的筛选
 * （真 Checkbox + 整行可点）：
 * - **多选不关窗**：勾一项菜单留着，连勾几项再点外面收；
 * - 「显示全部」= 三项全开的**派生状态**（不单独存）：勾它 = 三项全勾，
 *   取消任一项它自动灭；
 * - 有筛选生效时按钮主色高亮 —— 一眼看得出「现在显示的不是全部内容」。
 * 字幕 / nfo 等其他文件只出现在列表视图，不归这三项管。
 */
@Composable
private fun NetworkTypeFilterButton(
  showFolders: Boolean,
  showPhotos: Boolean,
  showVideos: Boolean,
  onShowFoldersChange: (Boolean) -> Unit,
  onShowPhotosChange: (Boolean) -> Unit,
  onShowVideosChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val anyHidden = !(showFolders && showPhotos && showVideos)

  Box(modifier = modifier) {
    Surface(
      shape = RoundedCornerShape(8.dp),
      color =
        if (anyHidden) {
          MaterialTheme.colorScheme.primaryContainer
        } else {
          MaterialTheme.colorScheme.surfaceVariant
        },
      contentColor =
        if (anyHidden) {
          MaterialTheme.colorScheme.onPrimaryContainer
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
    ) {
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable { menuExpanded = true }
          .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.FilterList,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = "筛选",
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
    DropdownMenu(
      expanded = menuExpanded,
      onDismissRequest = { menuExpanded = false },
    ) {
      // 「显示全部」派生：三项全开才选中。勾选 ⇒ 三项全勾；取消 ⇒ 三项全清
      NetworkFilterDropdownRow(
        text = "显示全部",
        checked = showFolders && showPhotos && showVideos,
        onCheckedChange = { checked ->
          onShowFoldersChange(checked)
          onShowPhotosChange(checked)
          onShowVideosChange(checked)
        },
      )
      NetworkFilterDropdownRow(
        text = "显示文件夹",
        checked = showFolders,
        onCheckedChange = onShowFoldersChange,
      )
      NetworkFilterDropdownRow(
        text = "显示图片",
        checked = showPhotos,
        onCheckedChange = onShowPhotosChange,
      )
      NetworkFilterDropdownRow(
        text = "显示媒体",
        checked = showVideos,
        onCheckedChange = onShowVideosChange,
      )
    }
  }
}

/**
 * 筛选菜单里的一行：真 Checkbox + 文字，整行可点（与 Emby 媒体库
 * 的筛选行同款）。onClick **不关菜单** —— 多选语义，连勾几项再点外面收。
 */
@Composable
private fun NetworkFilterDropdownRow(
  text: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onCheckedChange(!checked) }
      .padding(horizontal = 8.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Checkbox(checked = checked, onCheckedChange = onCheckedChange)
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
  }
}

/**
 * 排序控件：一个 chip（Sort 图标 + 维度名 + ↑/↓），点开下拉菜单换维度。
 *
 * 范式对齐 Emby 媒体库的排序（`SortMenu`）：
 * - **方向包在类型标签里**：chip 上的 ↑/↓ 直接显示当前方向（随机没有方向，
 *   不显示）；菜单里选中项的标签 append " ↑"/" ↓" + 主色高亮，不用勾；
 * - **方向不单列菜单项**：再点一次已选中项 = 只翻方向；点其他项 = 换维度
 *   （ViewModel 走该维度的自然方向）；
 * - 随机再点一次菜单里的「随机」= 换一批顺序（新种子，ViewModel 处理）。
 *
 * 分组有两条**正交**的轴，都挂在这个菜单里（都在分隔线以下）：
 * - 时间分组（不分组 / 按年份 / 按年月）：切时间桶，与随机互斥 ⇒ 置灰；
 * - 按文件类型分组（勾选）：文件夹恒顶层，其后 视频 → 图片 → 其他。
 *   与随机**不冲突**（均匀洗牌后按类型 partition，等价于每类各自洗牌），所以始终可点。
 * 两条都开时 **类型在外、时间桶在内**。
 */
@Composable
private fun NetworkSortButton(
  sortType: NetworkSortType,
  sortOrder: SortOrder,
  groupMode: NetworkGroupMode,
  /** 按文件类型强制分组是否开启 */
  typeGrouped: Boolean,
  onSortTypeChange: (NetworkSortType) -> Unit,
  onSortOrderChange: (SortOrder) -> Unit,
  onGroupModeChange: (NetworkGroupMode) -> Unit,
  onTypeGroupingChange: (Boolean) -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val hasDirection = sortType != NetworkSortType.Random

  Box {
    Surface(
      shape = RoundedCornerShape(8.dp),
      color = MaterialTheme.colorScheme.surfaceVariant,
      contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable { menuExpanded = true }
          .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.Sort,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          // 分组开着就把口径带上：不点开菜单也能看出当前是「分类型」「按年份」还是「按年月」。
          // 顺序与菜单一致：类型在前、时间在后（与「类型在外、时间在内」对应）。
          text =
            buildString {
              append(sortType.label)
              if (typeGrouped) append(" · 分类型")
              if (groupMode.isActive) append(" · ").append(groupMode.label)
            },
          style = MaterialTheme.typography.labelLarge,
        )
        // 升降序指示包在类型标签里面：随机排序没有方向，不显示
        if (hasDirection) {
          Spacer(modifier = Modifier.width(2.dp))
          Icon(
            imageVector =
              if (sortOrder.isAscending) {
                Icons.Filled.ArrowUpward
              } else {
                Icons.Filled.ArrowDownward
              },
            contentDescription =
              if (sortOrder.isAscending) "当前为升序" else "当前为降序",
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
    DropdownMenu(
      expanded = menuExpanded,
      onDismissRequest = { menuExpanded = false },
    ) {
      NetworkSortType.entries.forEach { type ->
        val selected = type == sortType
        DropdownMenuItem(
          text = {
            Text(
              text = buildString {
                append(type.label)
                // 选中项直接带方向后缀（随机除外）；不单列方向选项
                if (selected && type != NetworkSortType.Random) {
                  append(if (sortOrder.isAscending) " ↑" else " ↓")
                }
              },
              style = MaterialTheme.typography.bodyMedium,
              color =
                if (selected) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
            )
          },
          onClick = {
            menuExpanded = false
            when {
              // 随机再点一次 = 换一批顺序（ViewModel 的 setSortType 同维度重复点即换种子）
              selected && type == NetworkSortType.Random -> onSortTypeChange(type)
              // 其他维度再点一次已选中项 = 只翻方向
              selected ->
                onSortOrderChange(
                  if (sortOrder.isAscending) SortOrder.Descending else SortOrder.Ascending,
                )
              // 点其他项 = 换维度（ViewModel 走自然方向）
              else -> onSortTypeChange(type)
            }
          },
        )
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
      // ── 时间分组（与上面的排序正交）──
      // 分组只决定「切几堆、堆的先后」；堆内顺序仍是上面选的排序键。
      // 随机与分组**互斥**（洗牌会把时间桶打散）⇒ 置灰而不是隐藏：
      // 隐藏会让人以为这个版本没有分组功能。
      NetworkGroupMode.entries.forEach { mode ->
        val selected = mode == groupMode
        val enabled = sortType != NetworkSortType.Random
        DropdownMenuItem(
          enabled = enabled,
          text = {
            Text(
              text = if (selected) "${mode.label} ✓" else mode.label,
              style = MaterialTheme.typography.bodyMedium,
              color =
                when {
                  !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                  selected -> MaterialTheme.colorScheme.primary
                  else -> MaterialTheme.colorScheme.onSurface
                },
            )
          },
          onClick = {
            menuExpanded = false
            onGroupModeChange(mode)
          },
        )
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
      // ── 按文件类型强制分组（v169，与上面的时间分组正交）──
      // 上面三条管「段内怎么按时间切」，这条管「先把列表切成几段类型」。
      // 开启后段序固定为 文件夹 → 视频 → 图片 → 其他，**段内仍用上面的排序键与方向**。
      //
      // 用 Checkbox 表示开关（与筛选菜单同一手法，比 "✓" 更像可开关项），
      // 点完关菜单：整页顺序会变，得让用户看得见结果。
      // 与随机**不冲突**，所以不像时间分组那样置灰。
      DropdownMenuItem(
        text = {
          Text(
            text = "按文件类型分组",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        },
        leadingIcon = { Checkbox(checked = typeGrouped, onCheckedChange = null) },
        onClick = {
          menuExpanded = false
          onTypeGroupingChange(!typeGrouped)
        },
      )
    }
  }
}
