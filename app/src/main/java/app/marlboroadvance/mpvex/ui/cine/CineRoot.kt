package app.marlboroadvance.mpvex.ui.cine

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.preferences.AppearancePreferences
import app.marlboroadvance.mpvex.preferences.resolveNavTabConfig
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.ui.browser.LocalNavigationBarHeight
import app.marlboroadvance.mpvex.ui.browser.MainScreen
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyDetailScreen
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyDownloadScreen
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyLibraryScreen
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyLiveTvScreen
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyOfflineScreen
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyPersonScreen
import app.marlboroadvance.mpvex.ui.browser.emby.EmbySearchMemory
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyServerManageScreen
import app.marlboroadvance.mpvex.ui.browser.emby.collection.EmbyCollectionScreen
import app.marlboroadvance.mpvex.ui.browser.emby.discover.EmbyDiscoverScreen
import app.marlboroadvance.mpvex.ui.browser.emby.photo.EmbyPhotoGridScreen
import app.marlboroadvance.mpvex.ui.browser.emby.playlist.EmbyPlaylistScreen
import app.marlboroadvance.mpvex.ui.cine.components.CineDock
import app.marlboroadvance.mpvex.ui.cine.components.CineDrawerEntry
import app.marlboroadvance.mpvex.ui.cine.components.CineDrawerOverlay
import app.marlboroadvance.mpvex.ui.cine.components.CineRail
import app.marlboroadvance.mpvex.ui.cine.components.CineTab
import app.marlboroadvance.mpvex.ui.cine.components.toCineTabs
import app.marlboroadvance.mpvex.ui.cine.list.CineFavoritesScreen
import app.marlboroadvance.mpvex.ui.cine.list.CineHistoryScreen
import app.marlboroadvance.mpvex.ui.cine.local.CineLocalScreen
import app.marlboroadvance.mpvex.ui.cine.network.CineNetworkScreen
import app.marlboroadvance.mpvex.ui.preferences.PreferencesScreen
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import app.marlboroadvance.mpvex.ui.utils.rememberRouteState
import org.koin.compose.koinInject

/**
 * Cine 界面的根容器。
 *
 * ## 职责边界（很重要）
 * 1. 五个 tab 的**选中态**与导航（Dock / Rail 二选一）；
 * 2. 叠在 tab 之上的三层覆盖：侧边抽屉、全屏搜索、分区「全部」网格；
 * 3. 把 `LocalNavigationBarHeight` 下发给**回落进 Cine 外壳的 Classic 页面**。
 *
 * 它**不碰数据**：五个 tab 各自取自己的 ViewModel 与偏好。
 *
 * ## 五个 tab 都是 Cine 实现
 * 首页 / 收藏 / 历史 / 本地 / 网络全部是 `ui/cine` 目录里的新页面，
 * 本地与网络仍然复用 Classic 的 ViewModel 与偏好键（数据口径不变），只换外观。
 * 回落到 Classic 的是**其它整页路由**（合集、播放列表、照片、网络目录浏览等），
 * 见 [CineRoute]。
 *
 * ## 底部留空的传递
 * Classic 的这四个页面用 `LocalNavigationBarHeight` 给列表底部留出导航条的空间。
 * Cine 的 Dock 是浮起的（高 64 + 下边距 14），比 Classic 的 80dp 更高，
 * 所以这里下发 [app.marlboroadvance.mpvex.ui.cine.tokens.CineSpacing.contentBottomInset]（96dp）——
 * 少给的话，收藏页最后一行会被 Dock 压住。宽屏走 Rail，没有底部条，下发 0。
 */
@Composable
fun CineRoot(modifier: Modifier = Modifier) {
  val space = CineTheme.space
  val wide = rememberCineWide()
  val backStack = LocalBackStack.current

  // 设置 → 外观 →「隐藏导航栏标题」：Dock 与 Rail 都只是不画那行字，图标与点击区域不变。
  val appearancePreferences = koinInject<AppearancePreferences>()
  val showNavLabels = !appearancePreferences.hideNavigationBarLabels.collectAsState().value
  // 设置 → 外观 →「导航栏页签」：可见集合 + 默认页签。
  // 两个 Preference 都订阅成 State，用户在设置页勾/取消勾会立刻反映到导航栏（无需重启）。
  val visibleTabNames = appearancePreferences.nanoBarVisibleTabs.collectAsState().value
  val defaultTabName = appearancePreferences.nanoBarDefaultTab.collectAsState().value
  val navConfig = remember(visibleTabNames, defaultTabName) {
    resolveNavTabConfig(visibleTabNames, defaultTabName)
  }
  val dockTabs = remember(navConfig.visible) { navConfig.visible.toCineTabs() }
  val defaultTab = CineTab.fromNavTab(navConfig.default) ?: CineTab.Home

  // 启动落在哪个 tab：默认页签。
  // rememberSaveable：转屏、进程被回收后回来还停在原来那个 tab。
  var tabIndex by rememberSaveable { mutableIntStateOf(defaultTab.ordinal) }
  // 进程内第一次组合才按默认页签落位（消费式）。`rememberSaveable` 的旧值在这种场景下
  // 会把用户的默认页签设置盖掉 —— 与 Classic 的 `MainScreen.pendingDefaultTab` 同一口径。
  val startupTabConsumed = remember { MainScreen.takeStartupDefaultTab() }
  // Dock 收起 / 抽屉 / 「全部」网格都随路由留存：从网格或搜索进详情再返回，
  // 覆盖层仍停在原处（否则返回后整层消失，用户刚看过的位置也没了）。
  var dockHidden by rememberRouteState("cine.dockHidden") { false }
  // 搜索层跨「详情页压栈」留存（需求：搜索结果返回保持 v1）：
  // searchOpen 与 CineSearchOverlay 里的词/结果都是页面内 remember，进详情就全没了，
  // 返回时搜索层会整层消失。这里用一个 rememberSaveable 的票据把两处串起来：
  // 该票据在 entry 存活期间保持不变、entry 出栈即换新值 —— 于是「返回」能取回
  // 「重新进 App」必然取不到（详见 EmbySearchMemory 的 KDoc）。
  val searchTicket = rememberSaveable { java.util.UUID.randomUUID().toString() }
  var searchOpen by remember {
    mutableStateOf(EmbySearchMemory.take("$searchTicket|open") != null)
  }
  // 侧边抽屉（老 UI AppBar 功能的收纳处）。⚠️ CineDrawerOverlay 要求常驻组合播进出场动画，
  // 所以这个状态驱动的是 overlay 的 visible 参数，不是 if 包不包它。
  var drawerOpen by rememberRouteState("cine.drawerOpen") { false }
  // 「全部」网格：标题 + 当时那一批数据。**存快照而不是存个 id 再重查** ——
  // 网格只是「把这一行展开」，没必要再打一次服务端。
  var grid by rememberRouteState<CineGridPayload?>("cine.grid") { null }

  val selectedTab = CineTab.entries.getOrElse(tabIndex) { defaultTab }

  fun selectTab(tab: CineTab) {
    tabIndex = tab.ordinal
    dockHidden = false
  }

  /** 媒体条目 → 详情：演员没有「详情」，得进 TA 的作品页 */
  fun openDetail(item: EmbyItem) {
    val id = item.Id ?: return
    if (item.Type == "Person") {
      backStack.add(
        EmbyPersonScreen(
          personId = id,
          personName = item.Name ?: "",
          personImageTag = item.ImageTags["Primary"],
        ),
      )
    } else {
      backStack.add(EmbyDetailScreen(itemId = id, title = item.Name ?: ""))
    }
  }

  /** 媒体库入口：纯照片库直接进相册宫格（与 Classic 首页的口径一致） */
  fun openLibrary(library: EmbyItem) {
    val id = library.Id ?: return
    if (library.CollectionType?.equals("photos", ignoreCase = true) == true) {
      backStack.add(EmbyPhotoGridScreen(libraryId = id, title = library.Name ?: ""))
    } else {
      backStack.add(
        EmbyLibraryScreen(
          libraryId = id,
          title = library.Name ?: "",
          collectionType = library.CollectionType,
          playbackLibraryId = id,
        ),
      )
    }
  }

  /** 抽屉功能项 → 跳转。全是 Classic 的整页实现（回落是设计内行为），跳完收抽屉 */
  fun openDrawerEntry(entry: CineDrawerEntry) {
    drawerOpen = false
    when (entry) {
      CineDrawerEntry.Downloads -> backStack.add(EmbyDownloadScreen)
      CineDrawerEntry.Offline -> backStack.add(EmbyOfflineScreen)
      CineDrawerEntry.LiveTv -> backStack.add(EmbyLiveTvScreen)
      CineDrawerEntry.Playlists -> backStack.add(EmbyPlaylistScreen)
      CineDrawerEntry.Discover -> backStack.add(EmbyDiscoverScreen)
      CineDrawerEntry.Collections -> backStack.add(EmbyCollectionScreen)
      CineDrawerEntry.ServerManage -> backStack.add(EmbyServerManageScreen)
      CineDrawerEntry.Settings -> backStack.add(PreferencesScreen)
    }
  }

  // 非默认页签上按返回 → 回默认页签，而不是直接退出 App。
  // 与经典底部导航的行为一致（经典那边切 tab，不参与返回栈）。
  // 「回哪个」用 defaultTab 而不是写死 Home：用户把默认页设成收藏时，
  // 在历史页按返回应该回收藏 —— 那才是他定义的「主页面」。
  BackHandler(enabled = selectedTab != defaultTab && !searchOpen && grid == null) {
    selectTab(defaultTab)
  }

  // 用户可能在设置里把「当前停留的 tab」关掉了：要么它本就不在可见集合里（首次进入），
  // 要么是运行中改设置导致的。两种情况都平滑挪到默认页签，而不是继续显示一个
  // 导航栏上根本不存在的页面（那样会没有回退入口）。
  LaunchedEffect(dockTabs, defaultTab) {
    if (dockTabs.isNotEmpty() && selectedTab !in dockTabs) {
      tabIndex = defaultTab.ordinal
    }
    // ⚠️ 冷启动会带着 `rememberSaveable` 的旧值回来（转屏 / 进程被回收）。那个旧值会让
    //    「设置 → 外观 → 默认页签」看起来没生效，所以进程内第一次进来无条件按默认页签
    //    落位一次；之后（转屏、从别的页面返回）一律尊重保存值。
    //    与 Classic 的 `MainScreen.pendingDefaultTab` 成对出现，两套界面口径必须一致。
    if (startupTabConsumed) tabIndex = defaultTab.ordinal
  }

  // 「切页签」票据（与 Classic 共用同一张）：桌面小组件点「收藏」、库页点「首页」都会投。
  // 订阅式而不是读一次快照 —— 热启动时本页不会重新组合，读一次就永远等不到。
  LaunchedEffect(Unit) {
    MainScreen.tabRequest.collect { target ->
      if (target == null) return@collect
      MainScreen.consumeTabRequest()
      CineTab.entries.getOrNull(target)?.let { tab ->
        // 目标页被用户关掉了就不切：Dock 上没有它的入口，切过去等于把人锁在没有出口的页面
        if (dockTabs.isEmpty() || tab in dockTabs) selectTab(tab)
      }
    }
  }

  CompositionLocalProvider(
    // 底部留空必须跟着「导航栏到底在不在」走：
    // 窄屏且只剩一个可见页签时 Dock 不画（点了也不换页），此时再下发 96dp 会凭空多出一块空白；
    // 宽屏走 Rail 侧栏，本来就不占底部。
    LocalNavigationBarHeight provides if (wide || !navConfig.showBar) 0.dp else space.contentBottomInset,
  ) {
    Box(modifier = modifier.fillMaxSize()) {
      if (wide) {
        Row(modifier = Modifier.fillMaxSize()) {
          // 宽屏同样尊重可见集合：只剩一个页签时 Rail 没有存在价值，整列不画，
          // 把宽度让给内容（否则左边会留一条永远点不出变化的空栏）。
          if (navConfig.showBar) {
            CineRail(
              selected = selectedTab,
              onSelect = ::selectTab,
              showLabels = showNavLabels,
              modifier = Modifier.fillMaxHeight(),
              tabs = dockTabs,
            )
          }
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight(),
          ) {
            CineTabContent(
              tab = selectedTab,
              onOpenDetail = ::openDetail,
              onOpenLibrary = ::openLibrary,
              onOpenSearch = { searchOpen = true },
              onOpenDrawer = { drawerOpen = true },
              onOpenServerManage = { backStack.add(EmbyServerManageScreen) },
              onOpenAll = { title, items -> grid = CineGridPayload(title, items) },
              onDockHiddenChange = { dockHidden = it },
            )
          }
        }
      } else {
        CineTabContent(
          tab = selectedTab,
          onOpenDetail = ::openDetail,
          onOpenLibrary = ::openLibrary,
          onOpenSearch = { searchOpen = true },
          onOpenDrawer = { drawerOpen = true },
          onOpenServerManage = { backStack.add(EmbyServerManageScreen) },
          onOpenAll = { title, items -> grid = CineGridPayload(title, items) },
          onDockHiddenChange = { dockHidden = it },
        )

        // 覆盖层打开时不画 Dock：它要么被搜索页整块遮住、要么在网格页底下露出一角
        if (!searchOpen && grid == null && navConfig.showBar) {
          CineDock(
            selected = selectedTab,
            onSelect = ::selectTab,
            hidden = dockHidden,
            showLabels = showNavLabels,
            modifier = Modifier.align(Alignment.BottomCenter),
            tabs = dockTabs,
          )
        }
      }

      // 覆盖层最后画：确保盖住 Dock 与内容（包括 Rail 右侧的边界）
      if (searchOpen) {
        CineSearchOverlay(
          ticket = searchTicket,
          // 关掉覆盖层时把 Dock 复位：搜索是「临时插一层」，回来时底部导航该在
          onClose = {
            searchOpen = false
            dockHidden = false
            // 关闭 = 结束这次搜索会话，留存表里那两条一起丢掉
            EmbySearchMemory.detach("$searchTicket|open")
            EmbySearchMemory.detach("$searchTicket|content")
          },
          onOpenDetail = ::openDetail,
        )
      }

      grid?.let { payload ->
        CineGridOverlay(
          title = payload.title,
          items = payload.items,
          onClose = {
            grid = null
            dockHidden = false
          },
          onOpenDetail = ::openDetail,
        )
      }

      // 侧边抽屉最后画（盖住 Dock 与内容）。⚠️ 常驻组合、visible 驱动进出场动画，
      // 不要改成 `if (drawerOpen)` 包裹 —— 关闭时组合直接消失，滑出动画永远不会播
      CineDrawerOverlay(
        visible = drawerOpen,
        onDismiss = { drawerOpen = false },
        onNavigate = ::openDrawerEntry,
      )
    }
  }
}

/**
 * tab 内容分发。
 *
 * ⚠️ 顺序必须与 [CineTab] 一致。新增 Cine 页面时改这里 + 加一个 `CineTab` 枚举项，
 * 不要在这一层写 `if (某个条件)` 的分支 —— 那会让「哪个 tab 是哪套界面」变得不可预测。
 */
@Composable
private fun CineTabContent(
  tab: CineTab,
  onOpenDetail: (EmbyItem) -> Unit,
  onOpenLibrary: (EmbyItem) -> Unit,
  onOpenSearch: () -> Unit,
  onOpenDrawer: () -> Unit,
  onOpenServerManage: () -> Unit,
  onOpenAll: (String, List<CineMediaUi>) -> Unit,
  onDockHiddenChange: (Boolean) -> Unit,
) {
  when (tab) {
    CineTab.Home -> CineHomeScreen(
      onOpenDetail = onOpenDetail,
      onOpenLibrary = onOpenLibrary,
      onOpenSearch = onOpenSearch,
      onOpenDrawer = onOpenDrawer,
      onOpenServerManage = onOpenServerManage,
      onOpenAll = onOpenAll,
      onDockHiddenChange = onDockHiddenChange,
    )

    // 收藏 / 历史 / 本地 / 网络四页已全部 Cine 化。
    // ⚠️ 本地 / 网络的两套页面各自内部声明了模糊源（`cineHazeSource`）：
    // 缺了它，浮起的 Dock 在这两个 tab 上会退化成一条实色带（v135 用户反馈）。
    CineTab.Favorites -> CineFavoritesScreen()
    CineTab.History -> CineHistoryScreen()
    CineTab.Local -> CineLocalScreen()
    CineTab.Network -> CineNetworkScreen()
  }
}

/** 「全部」网格的载荷：标题 + 展开用的数据快照 */
private data class CineGridPayload(
  val title: String,
  val items: List<CineMediaUi>,
)
