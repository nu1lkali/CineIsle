package app.marlboroadvance.mpvex.ui.browser

import android.annotation.SuppressLint
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.AppearancePreferences
import app.marlboroadvance.mpvex.preferences.resolveNavTabConfig
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.ui.browser.folderlist.FolderListScreen
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.NetworkStreamingScreen
import app.marlboroadvance.mpvex.ui.browser.playlist.PlaylistScreen
import app.marlboroadvance.mpvex.ui.browser.recentlyplayed.RecentlyPlayedScreen
import app.marlboroadvance.mpvex.ui.cine.CineRoot
import app.marlboroadvance.mpvex.ui.cine.CineTheme
import app.marlboroadvance.mpvex.ui.cine.LocalUiStyle
import app.marlboroadvance.mpvex.ui.cine.UiStyle
import androidx.compose.runtime.collectAsState
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

@Serializable
object MainScreen : Screen {
  /**
   * 「回到首页」时的目标 tab 票据。
   *
   * 为什么需要它：`MainScreen` 是导航栈**栈底**，从库页弹栈回来时这一层根本没被销毁
   * ——它的 `selectedTab` 是 `rememberSaveable`，会原样保留。于是从「收藏」tab 进库、
   * 再在目录导航里点「首页」，落回去仍然停在收藏，用户会觉得点了没反应。
   *
   * 用进程内单例而不是从库页传参：栈底 entry 已经在组合里了，没有「传参」这条路
   * （nav3 只允许给新 push 的 entry 传参）。这是项目里已有的「票据 + 进程内表」范式。
   * 消费后立即清空，避免下次正常的返回操作也被它改 tab。
   */
  private var pendingTab: Int? = null

  /**
   * 「启动时按默认页签落位」是否还没做过。
   *
   * ⚠️ 为什么需要它：底部页签的选中态是 `rememberSaveable`（转屏 / 进程被回收后回来
   * 还停在原来那一页，这是刻意的）。但**冷启动**（`rememberSaveable` 有已保存值、
   * 也就是从「最近任务」直接划掉的 Activity 状态恢复）与「用户在设置里改了默认页签」撞在
   * 一起时，恢复出来的旧值会盖掉默认页签 ⇒ 设置项看起来「没生效」。
   *
   * 故：进程内第一次组合时按默认页签落位一次（消费式），之后的转屏 / 返回都尊重保存值。
   * ⚠️ 必须是**进程内**标记而不是 `rememberSaveable`：后者会随 Activity 状态一起恢复，
   *    那就等于什么都没做。用户要的是「打开 App 落在哪一页」，关掉进程再打开才算新的一次。
   */
  private val pendingDefaultTab = AtomicBoolean(true)

  /**
   * 消费「启动按默认页签落位」这一次机会，返回本次是否该按默认页签落位。
   *
   * 两套界面共用同一个票据：`UiStyle` 切换后由另一套根容器接手时，不会把这次机会
   * 白白吃掉导致哪边都没落位（票据只有在真正读取到 `true` 时才被消费）。
   */
  fun takeStartupDefaultTab(): Boolean = pendingDefaultTab.getAndSet(false)

  /** 请求下次回到本页时切到指定 tab（[ClassicTab.ordinal]）。 */
  fun requestTab(tab: Int) {
    pendingTab = tab
  }

  @Composable
  @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
  override fun Content() {
    // ── 界面风格分流（新老 UI 共存的**唯一**入口） ──
    // Cine 有自己的根容器（Dock/Rail + 首页 + 搜索/网格覆盖层），
    // 老界面完全没有进来 —— 不是「在老界面里藏几块」，所以不存在错位风险。
    // ⚠️ 切换是响应式的、不需要重启：用户在外观设置里改完返回时，本页面会重新组合
    //    （nav3 只组合栈顶 entry ⇒ 在设置页时这里根本没在跑，返回即重新走一遍）。
    if (LocalUiStyle.current == UiStyle.Cine) {
      CineTheme { CineRoot() }
      return
    }

    // Tab selection belongs to this navigation entry, not a process-wide mutable singleton:
    // rememberSaveable restores it after Activity recreation without leaking state across
    // separate MainScreen instances.
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    // 设置 → 外观 →「导航栏页签」。与 Cine 共用同一份配置（`AppearancePreferences`），
    // 所以用户在两种界面之间切换时，勾掉的页签不会「复活」。
    val appearancePreferences = koinInject<AppearancePreferences>()
    val hideNavLabels by appearancePreferences.hideNavigationBarLabels.collectAsState()
    val visibleTabNames by appearancePreferences.nanoBarVisibleTabs.collectAsState()
    val defaultTabName by appearancePreferences.nanoBarDefaultTab.collectAsState()
    val navConfig = remember(visibleTabNames, defaultTabName) {
      resolveNavTabConfig(visibleTabNames, defaultTabName)
    }
    val navTabs = remember(navConfig.visible) {
      navConfig.visible.mapNotNull { navTab ->
        ClassicTab.entries.firstOrNull { it.name == navTab.name }
      }
    }
    val defaultTab = ClassicTab.entries.firstOrNull { it.name == navConfig.default.name }
      ?: ClassicTab.Home

    // 消费「启动按默认页签落位」票据：每个进程只做一次（见 [pendingDefaultTab] 的说明）。
    // 执行顺序放在「回首页」票据之前 —— 两者同时存在时，「回首页」是用户在库页主动点的
    // 目标，必须赢。共用一个 `remember` 保证先后确定，而不是各起一个 `LaunchedEffect` 抢。
    val startupTabConsumed = remember { takeStartupDefaultTab() }

    // 消费「回首页」票据：只在本次进入时生效一次，消费后清空。
    // 放在 selectedTab 声明之后、Scaffold 之前 —— tab 内容还没组合，切过去不会闪一下旧 tab。
    LaunchedEffect(Unit) {
      pendingTab?.let { target ->
        pendingTab = null
        // 「回首页」的目标页若被用户关掉了，落到默认页签 —— 否则会显示一个
        // 导航栏上不存在的页面，用户再没有回退入口。
        selectedTab = if (navTabs.any { it.ordinal == target }) target else defaultTab.ordinal
      } ?: run {
        // ⚠️ 冷启动会带着 `rememberSaveable` 的旧值回来（转屏/进程回收后的状态恢复），
        //    那个旧值会让「设置 → 外观 → 默认页签」看起来没生效。所以进程内第一次组合
        //    无条件按默认页签落位一次；之后（转屏、从别的页返回）一律尊重保存值。
        if (startupTabConsumed) selectedTab = defaultTab.ordinal
      }
    }
    // 用户运行中改了设置（关掉当前停留的页签）：平滑挪到默认页签。
    LaunchedEffect(navTabs, defaultTab) {
      if (navTabs.isNotEmpty() && navTabs.none { it.ordinal == selectedTab }) {
        selectedTab = defaultTab.ordinal
      }
    }
    // AnimatedContent disposes the previous tab after its transition. Keep each tab's
    // rememberSaveable state (notably lazy-list scroll positions and search state) so
    // switching away and back resumes browsing instead of resetting the page.
    val tabStateHolder = rememberSaveableStateHolder()

    val context = LocalContext.current
    val density = LocalDensity.current

    // Classic 外壳状态：底部导航可见性 / 权限态。页面级持有，不再挂在 MainScreen 单例上。
    val classicChrome = remember { ClassicChromeState() }

    // 只剩一个可见页签时导航栏没有存在意义（点了也不换页），整条收起，
    // 同时不再给内容留底边距 —— 否则下方会凭空空出一块。
    val showNavBar = classicChrome.bottomBarVisible && navConfig.showBar

    // Scaffold with bottom navigation bar
    Scaffold(
      modifier = Modifier.fillMaxSize(),
      bottomBar = {
        // Animated bottom navigation bar with slide animations
        AnimatedVisibility(
          visible = showNavBar,
          enter = slideInVertically(
            animationSpec = tween(durationMillis = 300),
            initialOffsetY = { fullHeight -> fullHeight }
          ),
          exit = slideOutVertically(
            animationSpec = tween(durationMillis = 300),
            targetOffsetY = { fullHeight -> fullHeight }
          )
        ) {
          NavigationBar(
            modifier = Modifier
              .clip(
                RoundedCornerShape(
                  topStart = 28.dp,
                  topEnd = 28.dp,
                  bottomStart = 0.dp,
                  bottomEnd = 0.dp
                )
              )
          ) {
            // 页签按「枚举顺序」排列且只渲染可见项。Material3 的 NavigationBar
            // 自己会把子项等分，所以 2 项就是把屏幕分两半，不会留出原来那几格空位。
            navTabs.forEach { tab ->
              val label = stringResource(tab.labelRes)
              NavigationBarItem(
                icon = { Icon(tab.icon, contentDescription = label) },
                label = if (hideNavLabels) null else ({ Text(label) }),
                selected = selectedTab == tab.ordinal,
                onClick = { selectedTab = tab.ordinal }
              )
            }
          }
        }
      }
    ) { paddingValues ->
      Box(modifier = Modifier.fillMaxSize()) {
        // 底部留空跟着导航栏走：条在就给 80dp（原值），条收了就给 0。
        // 原实现无条件 80dp，为的是「滑动时导航栏隐藏但内容不跳」—— 那是**滚动临时隐藏**，
        // 而这里收起的是**用户配置的永久隐藏**，两者语义不同，不该共用同一个常数。
        val fabBottomPadding = if (showNavBar) 80.dp else 0.dp

        AnimatedContent(
          targetState = selectedTab,
          transitionSpec = {
            // Material 3 Expressive slide-in-fade animation (like Google Phone app)
            val slideDistance = with(density) { 48.dp.roundToPx() }
            val animationDuration = 250
            
            if (targetState > initialState) {
              // Moving forward: slide in from right with fade
              (slideInHorizontally(
                animationSpec = tween(
                  durationMillis = animationDuration,
                  easing = FastOutSlowInEasing
                ),
                initialOffsetX = { slideDistance }
              ) + fadeIn(
                animationSpec = tween(
                  durationMillis = animationDuration,
                  easing = FastOutSlowInEasing
                )
              )) togetherWith (slideOutHorizontally(
                animationSpec = tween(
                  durationMillis = animationDuration,
                  easing = FastOutSlowInEasing
                ),
                targetOffsetX = { -slideDistance }
              ) + fadeOut(
                animationSpec = tween(
                  durationMillis = animationDuration / 2,
                  easing = FastOutSlowInEasing
                )
              ))
            } else {
              // Moving backward: slide in from left with fade
              (slideInHorizontally(
                animationSpec = tween(
                  durationMillis = animationDuration,
                  easing = FastOutSlowInEasing
                ),
                initialOffsetX = { -slideDistance }
              ) + fadeIn(
                animationSpec = tween(
                  durationMillis = animationDuration,
                  easing = FastOutSlowInEasing
                )
              )) togetherWith (slideOutHorizontally(
                animationSpec = tween(
                  durationMillis = animationDuration,
                  easing = FastOutSlowInEasing
                ),
                targetOffsetX = { slideDistance }
              ) + fadeOut(
                animationSpec = tween(
                  durationMillis = animationDuration / 2,
                  easing = FastOutSlowInEasing
                )
              ))
            }
          },
          label = "tab_animation"
        ) { targetTab ->
          tabStateHolder.SaveableStateProvider(key = targetTab) {
            CompositionLocalProvider(
              LocalClassicChrome provides classicChrome,
              LocalNavigationBarHeight provides fabBottomPadding,
            ) {
              // ⚠️ 这里用 ordinal 而不是 `ClassicTab.entries[...]`：nav3 的 entry 恢复
              // 只保证 selectedTab 是 0..4 内的合法下标，用 when(Int) 保持与原实现一致的分发。
              when (targetTab) {
                ClassicTab.Home.ordinal -> EmbyHomeRoute()
                ClassicTab.Favorites.ordinal -> app.marlboroadvance.mpvex.ui.browser.emby.EmbyFavoritesScreen()
                ClassicTab.History.ordinal -> app.marlboroadvance.mpvex.ui.browser.emby.EmbyHistoryScreen()
                ClassicTab.Local.ordinal -> FolderListScreen.Content()
                ClassicTab.Network.ordinal -> NetworkStreamingScreen.Content()
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Emby 首页路由。
 *
 * 首页是 Emby 媒体库入口；媒体库、详情、服务器管理都通过导航栈 push 打开。
 */
@Composable
private fun EmbyHomeRoute() {
  val backStack = app.marlboroadvance.mpvex.ui.utils.LocalBackStack.current
  app.marlboroadvance.mpvex.ui.browser.emby.EmbyHomeScreen(
    onOpenLibrary = { library ->
      val libraryId = library.Id ?: return@EmbyHomeScreen
      // 纯照片库（collectionType = photos）直接进照片网格页（相册宫格），
      // 不进视频媒体库页 —— 那边的查询口径 / 工具行 / 卡片全是视频语义。
      // 混合库仍进媒体库页，用「仅媒体 / 全部 / 仅照片」三态开关自己选。
      if (library.CollectionType?.equals("photos", ignoreCase = true) == true) {
        backStack.add(
          app.marlboroadvance.mpvex.ui.browser.emby.photo.EmbyPhotoGridScreen(
            libraryId = libraryId,
            title = library.Name ?: "",
          ),
        )
      } else {
        backStack.add(
          app.marlboroadvance.mpvex.ui.browser.emby.EmbyLibraryScreen(
            libraryId = libraryId,
            title = library.Name ?: "",
            collectionType = library.CollectionType,
            playbackLibraryId = libraryId,
          ),
        )
      }
    },
    onOpenDetail = { item ->
      val id = item.Id ?: return@EmbyHomeScreen
      // 「演员」筛选搜出来的是 Person，没有「媒体详情」可看 —— 点进去应该看 TA 的作品列表
      if (item.Type == "Person") {
        backStack.add(
          app.marlboroadvance.mpvex.ui.browser.emby.EmbyPersonScreen(
            personId = id,
            personName = item.Name ?: "",
            personImageTag = item.ImageTags["Primary"],
          ),
        )
      } else {
        backStack.add(
          app.marlboroadvance.mpvex.ui.browser.emby.EmbyDetailScreen(
            itemId = id,
            title = item.Name ?: "",
          ),
        )
      }
    },
    onManageServers = { backStack.add(app.marlboroadvance.mpvex.ui.browser.emby.EmbyServerManageScreen) },
    onOpenSettings = { backStack.add(app.marlboroadvance.mpvex.ui.preferences.PreferencesScreen) },
    // 服务端播放列表（清单 #12）。Navigation3 不用注册：定义 Screen 类即可 push。
    onOpenPlaylists = {
      backStack.add(app.marlboroadvance.mpvex.ui.browser.emby.playlist.EmbyPlaylistScreen)
    },
    // 「猜你喜欢 / 即混」（清单 #14）
    onOpenDiscover = {
      backStack.add(app.marlboroadvance.mpvex.ui.browser.emby.discover.EmbyDiscoverScreen)
    },
    // 「合集」管理（清单 #15）
    onOpenCollections = {
      backStack.add(app.marlboroadvance.mpvex.ui.browser.emby.collection.EmbyCollectionScreen)
    },
    // 「直播电视」频道列表（/LiveTv/Channels；只有列表 + 播放，无 EPG/录制）
    onOpenLiveTv = {
      backStack.add(app.marlboroadvance.mpvex.ui.browser.emby.EmbyLiveTvScreen)
    },
    onOpenSmartMerge = {
      backStack.add(app.marlboroadvance.mpvex.ui.browser.emby.smartmerge.SmartMergeScreen)
    },
    // 「聚合库」卡片：进多库合并视图（数据源与归属都在 entity.serverId 上）
    onOpenAggregate = { entity ->
      backStack.add(
        app.marlboroadvance.mpvex.ui.browser.emby.aggregate.EmbyAggregateLibraryScreen(
          aggregateId = entity.id,
        ),
      )
    },
    // 「聚合检索」：多服务器并发检索独立页（与首页搜索互不共享状态）
    onOpenAggregateSearch = {
      backStack.add(app.marlboroadvance.mpvex.ui.browser.emby.aggsearch.AggregateSearchScreen)
    },
  )
}

// CompositionLocal for navigation bar height
val LocalNavigationBarHeight = compositionLocalOf { 0.dp }

/**
 * Classic 底部导航的五个页签。
 *
 * ⚠️ [ordinal] 就是历史沿用的 tab 下标（0=首页 … 4=网络）：
 * `selectedTab`、`MainScreen.requestTab(...)`、`pendingTab` 票据全用它。
 * 新增页签只能往后追加，不能插在中间 —— 否则 `rememberSaveable` 存下的旧下标会串页。
 *
 * 与偏好层 [app.marlboroadvance.mpvex.preferences.NavTab] 按 `name` 一一对应，
 * 顺序也必须一致（用户在设置页看到的顺序 = 导航栏从左到右的顺序）。
 */
private enum class ClassicTab(
  val labelRes: Int,
  val icon: ImageVector,
) {
  Home(R.string.cine_nav_home, Icons.Filled.Home),
  Favorites(R.string.cine_nav_favorites, Icons.Filled.Favorite),
  History(R.string.cine_nav_history, Icons.Filled.History),
  Local(R.string.cine_nav_local, Icons.Filled.Folder),
  Network(R.string.cine_nav_network, Icons.Filled.Language),
}
