package app.marlboroadvance.mpvex.ui.browser.networkstreaming

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SignalWifiConnectedNoInternet4
import androidx.compose.material.icons.rounded.SignalWifiStatusbarConnectedNoInternet4
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.domain.network.NetworkConnection
import app.marlboroadvance.mpvex.domain.network.NetworkFavorite
import app.marlboroadvance.mpvex.domain.network.NetworkProtocol
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.ui.browser.components.BrowserTopBar
import app.marlboroadvance.mpvex.ui.browser.components.NetworkSearchField
import app.marlboroadvance.mpvex.ui.browser.cards.NetworkConnectionCard
import app.marlboroadvance.mpvex.ui.browser.cards.protocolAccent
import app.marlboroadvance.mpvex.ui.browser.cards.protocolBadge
import app.marlboroadvance.mpvex.ui.browser.dialogs.AddConnectionSheet
import app.marlboroadvance.mpvex.ui.browser.dialogs.EditConnectionSheet
import app.marlboroadvance.mpvex.ui.browser.states.EmptyState
import app.marlboroadvance.mpvex.ui.preferences.PreferencesScreen
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import app.marlboroadvance.mpvex.ui.utils.rememberRouteListState
import app.marlboroadvance.mpvex.ui.utils.rememberRouteState
import app.marlboroadvance.mpvex.utils.media.MediaUtils
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import app.marlboroadvance.mpvex.preferences.FolderViewMode

/**
 * 给常驻 FAB 预留的底部空间：`ExtendedFloatingActionButton` 高 56dp + 上下各留 16dp，
 * 保证列表滚到底时最后一张卡完整可见、不被 FAB 压住（见 `contentPadding`）。
 */
private val FAB_RESERVED_HEIGHT = 88.dp

@Serializable
object NetworkStreamingScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val viewModel: NetworkStreamingViewModel =
      viewModel(factory = NetworkStreamingViewModel.factory(context.applicationContext as android.app.Application))

    val connections by viewModel.connections.collectAsState()
    val connectionStatuses by viewModel.connectionStatuses.collectAsState()
    // 两步验证码提示（AList 账号开了 2FA 时，连接会被服务端挡住，见 OtpPrompt）
    val otpPrompt by viewModel.otpPrompt.collectAsState()
    val browserPreferences = koinInject<app.marlboroadvance.mpvex.preferences.BrowserPreferences>()
    // 收藏的目录（快捷入口）：直接 collect 仓库的 Flow，
    // 浏览页加/减收藏后主界面立刻同步（Room Flow 驱动）
    val repository = koinInject<app.marlboroadvance.mpvex.repository.NetworkRepository>()
    val favorites by repository.getAllFavorites()
      .collectAsState(initial = emptyList())
    var showAddSheet by rememberRouteState("network_streaming.showAddSheet") { false }
    var editingConnection by rememberRouteState<NetworkConnection?>(
      "network_streaming.editingConnection",
    ) { null }
    val navigationBarHeight = app.marlboroadvance.mpvex.ui.browser.LocalNavigationBarHeight.current

    // ⚠️ 必须用 rememberLazyListState()：原先是 `LazyListState()` —— 每次重组都新建一个
    //    滚动状态，「上一次滚到哪」永远读到初始值，于是「上滑显示 / 下滑隐藏」这条判据
    //    整体失效，用户看到的就是「只有滚回顶部才见得到 FAB」。
    //    （另：原来的显隐逻辑还把赋值写在 derivedStateOf 里 —— 推导里改快照状态是反模式，
    //     会让推导结果与实际滚动不同步。现已整段删掉，改为常驻显示。）
    val listState = rememberRouteListState("network_streaming.list")

    // ── 搜索 ────────────────────────────────────────────────────────────────
    // 这一页原来的放大镜是被注释掉的（`// Search functionality disabled for production`），
    // 顶栏只剩一个设置图标 —— 典型的「半成品」痕迹。其实这里根本不需要任何服务端能力：
    // 连接列表本来就是全量装在内存里的，按名称 / 地址 / 协议做纯字符串过滤即可。
    // 搜索只针对**已保存的连接**：直链段、收藏目录段都不是「连接」，有关键词时
    // 一并收起（否则搜索结果里混着两段无关内容，反而看不出命中了什么）。
    var searchActive by remember {
      mutableStateOf(browserPreferences.networkConnectionSearchQuery.get().isNotBlank())
    }
    // 恢复上次的搜索词：结果就是这份列表按词的过滤，所以「词回来了」=「结果回来了」，
    // 不需要另存结果快照（存快照反而会显示已经删除的连接）
    var searchQuery by remember {
      mutableStateOf(browserPreferences.networkConnectionSearchQuery.get())
    }
    val trimmedQuery = searchQuery.trim()
    val searchNarrows = trimmedQuery.isNotEmpty()
    val visibleConnections =
      remember(connections, trimmedQuery) {
        if (!searchNarrows) {
          connections
        } else {
          connections.filter { conn ->
            conn.name.contains(trimmedQuery, ignoreCase = true) ||
              conn.host.contains(trimmedQuery, ignoreCase = true) ||
              conn.protocol.displayName.contains(trimmedQuery, ignoreCase = true) ||
              "${conn.host}:${conn.port}".contains(trimmedQuery, ignoreCase = true) ||
              conn.username.contains(trimmedQuery, ignoreCase = true)
          }
        }
      }

    // 返回键：搜索态先收搜索（清词 + 收键盘），再退出页面 —— 与网络浏览页同一手势。
    // 收搜索 = 明确放弃这个词 ⇒ 一并清掉存下来的搜索词（下次进来不自动进搜索态）。
    BackHandler(enabled = searchActive) {
      searchActive = false
      searchQuery = ""
      browserPreferences.networkConnectionSearchQuery.set("")
    }

    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

    app.marlboroadvance.mpvex.ui.browser.components.ClassicPageScaffold(
        topBar = {
          Column {
            BrowserTopBar(
              title = "网络",
              isInSelectionMode = false,
              selectedCount = 0,
              totalCount = 0,
              onBackClick = null, // 根 tab，没有返回
              onCancelSelection = { },
              // 根页列表没有勾选态，选择模式相关的 action（删除 / 重命名 / 信息 / 分享 /
              // 播放 / 全选…）在这页本来就不存在，一律不传 —— 不再写一排 `= null` 占位。
              // 排序也不需要：连接顺序由「置顶 + 添加顺序」决定（DAO: pinned DESC, id ASC）。
              onSearchClick = if (connections.isEmpty()) null else ({ searchActive = true }),
              onSettingsClick = {
                backstack.add(app.marlboroadvance.mpvex.ui.preferences.PreferencesScreen)
              },
            )
            // 搜索条与顶栏同处 topBar：Scaffold 会把它算进 content padding，
            // 内容区不会钻到搜索条底下（与网络浏览页的版式一致）。
            if (searchActive) {
              NetworkSearchField(
                query = searchQuery,
                // 输入即落盘：下次进这一页会把词（和由它过滤出的结果）原样恢复
                onQueryChange = {
                  searchQuery = it
                  browserPreferences.networkConnectionSearchQuery.set(it)
                },
                onClose = {
                  searchActive = false
                  searchQuery = ""
                  browserPreferences.networkConnectionSearchQuery.set("")
                },
                placeholder = "搜索连接…",
              )
            }
          }
        },
      floatingActionButton = {
        // 常驻显示：这是本页唯一的高频操作（添加连接），「滚动就消失」只会让用户
        // 以为没入口（原来的显隐判据本身也是坏的，见上面 listState 处的注释）。
        val navigationBarHeight = app.marlboroadvance.mpvex.ui.browser.LocalNavigationBarHeight.current
        ExtendedFloatingActionButton(
          onClick = { showAddSheet = true },
          icon = { Icon(Icons.Filled.Add, contentDescription = null) },
          text = { Text("添加连接") },
          modifier = Modifier.padding(bottom = navigationBarHeight),
        )
      },
    ) { padding ->
      LazyColumn(
        state = listState,
        modifier = Modifier
          .fillMaxSize()
          .padding(padding),
        contentPadding = PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 16.dp,
          // 底部要额外留出常驻 FAB 的高度，否则最后一张连接卡会被 FAB 压住
          bottom = navigationBarHeight + FAB_RESERVED_HEIGHT,
        ),
      ) {
          // Section 1: Stream Link
          // 内容：直链输入框。有关键词时收起 —— 搜索只针对「已保存的连接」。
          if (!searchNarrows) {
            item {
              StreamLinkSection(
                onPlayLink = { url ->
                  MediaUtils.playFile(url, context, "network_stream")
                },
              )
            }
          }

          // Section 1.5: 收藏的目录（快捷入口）
          // 空则整段隐藏 —— 没有收藏时不该占着一行标题；搜索态同样收起。
          if (!searchNarrows && favorites.isNotEmpty()) {
            item {
              FavoriteDirsSection(
                favorites = favorites,
                connections = connections,
                onOpen = { favorite ->
                  val conn = connections.firstOrNull { it.id == favorite.connectionId }
                  if (conn == null) {
                    // 连接被删了：收藏还在（快照不联动），说清楚别静默无响应
                    android.widget.Toast.makeText(
                      context,
                      "「${favorite.name}」的连接已删除，请移除该收藏",
                      android.widget.Toast.LENGTH_SHORT,
                    ).show()
                  } else {
                    backstack.add(
                      NetworkBrowserScreen(
                        connectionId = favorite.connectionId,
                        connectionName = conn.name,
                        currentPath = favorite.path,
                      ),
                    )
                  }
                },
                onDelete = { favorite ->
                  coroutineScope.launch {
                    repository.deleteFavorite(favorite.id)
                  }
                },
              )
            }
          }

          // Section 2: 已保存的连接（原来是「局域网」—— 但用户完全可能在公网服务器上
          // 跑 SMB / WebDAV / AList，写死「局域网」既不准确也劝退）
          item {
            if (!searchNarrows) {
              Spacer(modifier = Modifier.height(24.dp))
              SectionHeader(stringResource(R.string.i18n_network_locations), connections.size)
            } else {
              // 搜索态：标题写「搜索结果」，数字就必须是**命中数**（不是连接总数）
              SectionHeader("搜索结果", visibleConnections.size)
            }
          }

          // 没有连接（且没在搜索）才显示引导卡；搜索无命中另给提示
          if (connections.isEmpty() && !searchNarrows) {
            item {
              Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                  containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.SignalWifiStatusbarConnectedNoInternet4,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                  )
                  Spacer(modifier = Modifier.height(16.dp))
                  Text(
                    text = stringResource(R.string.i18n_no_network_connections),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface, // a
                  )
                  Spacer(modifier = Modifier.height(8.dp))
                  Text(
                    text = stringResource(R.string.i18n_network_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            }
          } else {
            // 搜索无命中：给一句人话 + 能搜什么，而不是留一片空白让人以为列表坏了
            if (searchNarrows && visibleConnections.isEmpty()) {
              item {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                  )
                  Spacer(modifier = Modifier.height(12.dp))
                  Text(
                    text = "没有匹配的连接",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "可以搜名称、地址或协议（SMB / FTP / WebDAV / AList）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            }
            items(visibleConnections, key = { it.id }) { connection ->
              val status = connectionStatuses[connection.id]
              NetworkConnectionCard(
                connection = connection,
                onConnect = { conn ->
                  viewModel.connect(conn)
                },
                onDisconnect = { conn -> viewModel.disconnect(conn) },
                onEdit = { conn -> editingConnection = conn },
                onDelete = { conn -> viewModel.deleteConnection(conn) },
                onBrowse = { conn ->
                  // Navigate to browser screen if connected
                  if (status?.isConnected == true) {
                    backstack.add(
                      NetworkBrowserScreen(
                        connectionId = conn.id,
                        connectionName = conn.name,
                        currentPath = "/",  // Always start at root - conn.path is already included in connection
                      ),
                    )
                  }
                },
                onAutoConnectChange = { conn, autoConnect ->
                  viewModel.updateConnection(conn.copy(autoConnect = autoConnect))
                },
                onTogglePin = { conn ->
                  viewModel.setPinned(conn.id, !conn.pinned)
                },
                // 视界流：从这台存储的根目录递归抽一批视频，进仿抖音竖屏连播页。
                // 不需要先连接 —— 抽片链路自己会按需建客户端；数量读统一的 randomPlayCount。
                //
                // ⚠️ 别再退回「一个静态 toast」：视频散在很多文件夹里时，抽片要列几百个
                //    目录（AList / WebDAV 并发 4 路也要十几秒），一句不动的提示会被当成卡死。
                //    复用一个 Toast 实例随进度改文案，抽完 cancel。
                onFeedPlay = { conn ->
                  val progress =
                    android.widget.Toast
                      .makeText(context, "正在抽取视频…", android.widget.Toast.LENGTH_LONG)
                  progress.show()
                  coroutineScope.launch {
                    try {
                      val limit = browserPreferences.randomPlayCount.get().coerceIn(1, 500)
                      val feed =
                        NetworkFeedLauncher.collectVideos(
                          repository = repository,
                          connection = conn,
                          startPath = "/",
                          want = limit,
                          drillDown = true,
                          onProgress = { scanned, found ->
                            // 每 25 个目录刷一次：刷太勤会把 Toast 队列顶掉，反而不显示
                            if (scanned % 25 == 0) {
                              progress.setText("正在抽取：目录 $scanned 个，视频 $found 个")
                              progress.show()
                            }
                          },
                        )
                      val started =
                        NetworkFeedLauncher.launch(
                          context = context,
                          application = context.applicationContext as android.app.Application,
                          repository = repository,
                          connection = conn,
                          videos = feed.videos,
                          want = limit,
                        )
                      when {
                        !started ->
                          android.widget.Toast
                            .makeText(
                              context,
                              "「${conn.name}」里没有找到视频",
                              android.widget.Toast.LENGTH_SHORT,
                            )
                            .show()
                        // 抽不满要说清是「真没有」还是「时间预算用尽」——
                        // 静默少给会被当成抽片坏了（用户反馈过「开 500 只给 30」）
                        feed.videos.size < limit -> {
                          val tail = if (feed.timedOut) "（已达时间上限）" else ""
                          android.widget.Toast
                            .makeText(
                              context,
                              "抽取完成：视频 ${feed.videos.size}/$limit，" +
                                "扫描目录 ${feed.scannedDirs} 个$tail",
                              android.widget.Toast.LENGTH_LONG,
                            )
                            .show()
                        }
                      }
                    } finally {
                      progress.cancel()
                    }
                  }
                },
                isConnected = status?.isConnected ?: false,
                isConnecting = status?.isConnecting ?: false,
                error = status?.error,
                modifier = Modifier.padding(bottom = 10.dp),
              )
            }
          }
        }

      // Add Connection Sheet
      AddConnectionSheet(
        isOpen = showAddSheet,
        onDismiss = { showAddSheet = false },
        onSave = { connection ->
          viewModel.addConnection(connection)
          showAddSheet = false
        },
      )

      // Edit Connection Sheet
      editingConnection?.let { connection ->
        EditConnectionSheet(
          connection = connection,
          isOpen = true,
          onDismiss = { editingConnection = null },
          onSave = { updatedConnection ->
            viewModel.updateConnection(updatedConnection)
            editingConnection = null
          },
        )
      }

      // 两步验证码（AList 2FA）：只在 connect 被 402 挡住时出现。
      // 输完立刻重连 —— 验证码 30 秒一换，等不得。
      otpPrompt?.let { prompt ->
        OtpCodeDialog(
          connectionName = prompt.connection.name,
          rejected = prompt.rejected,
          onDismiss = { viewModel.dismissOtpPrompt() },
          onSubmit = { code -> viewModel.submitOtp(code) },
        )
      }
    }
  }
}

/**
 * 段落标题（网络模块统一版式）。
 *
 * 三个段落（直链 / 收藏的目录 / 网络位置）共用同一个组件 —— 之前三处各写一份
 * `Text(style=titleLarge, Bold, primary)`，样式一致性全靠人肉同步，迟早跑偏。
 *
 * [count] 给「这一段有几项」：收藏目录、网络位置、搜索结果都传。搜索态传的是**命中数**
 * （`visibleConnections.size`），不是连接总数 —— 标题写着「搜索结果」，旁边却挂着全部
 * 连接数，读起来自相矛盾。直链段没有条目概念，传 null 就不显示。
 */
@Composable
private fun SectionHeader(text: String, count: Int? = null) {
  Row(
    modifier = Modifier.padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.primary,
    )
    if (count != null) {
      Text(
        text = "· $count",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp),
      )
    }
  }
}

/**
 * 「收藏的目录」快捷入口段：横排卡片，点一下直达该目录
 * （与在连接列表里一层层点进去等价，但省得每次找连接）。
 *
 * ## 版式（与 [NetworkConnectionCard] 同一套设计语言）
 *
 * - **协议徽标代替通用文件夹图标**：徽标直接用所属连接的协议代号与强调色，
 *   和下面的连接卡视觉上串成一套 —— 同时一眼能看出这个目录是 SMB 还是 AList 上的；
 * - **信息两条**：目录名（主）+ 连接名（次）。同名目录在不同连接是两个入口，
 *   必须显示连接名才分得清；
 * - **删除钮收进右上角、视觉降级**：它是低频且带破坏性的操作，不该和
 *   「点开目录」这个高频动作抢注意力，所以只留一个淡淡的 ✕；
 * - **连接已删除的收藏**：整卡去色 + 副标题写「连接已删除」，点击由调用方给 Toast
 *   说明（不静默无响应）。
 */
@Composable
private fun FavoriteDirsSection(
  favorites: List<NetworkFavorite>,
  connections: List<NetworkConnection>,
  onOpen: (NetworkFavorite) -> Unit,
  onDelete: (NetworkFavorite) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
  ) {
    SectionHeader(stringResource(R.string.i18n_favorite_dirs), favorites.size)
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(favorites, key = { it.id }) { favorite ->
        val conn = connections.firstOrNull { it.id == favorite.connectionId }
        FavoriteDirCard(
          name = favorite.name,
          connectionName = conn?.name ?: favorite.connectionName,
          protocol = conn?.protocol,
          alive = conn != null,
          onOpen = { onOpen(favorite) },
          onDelete = { onDelete(favorite) },
        )
      }
    }
  }
}

/**
 * 单个收藏目录卡。高度固定 96dp —— 与旧版一致，是「徽标行 + 两行文字」在
 * 12sp/20sp/16sp 三档字号下的足够空间（详见 KDoc 上的版式说明）。
 */
@Composable
private fun FavoriteDirCard(
  name: String,
  connectionName: String,
  protocol: NetworkProtocol?,
  alive: Boolean,
  onOpen: () -> Unit,
  onDelete: () -> Unit,
) {
  val accent = if (protocol != null) {
    protocolAccent(protocol)
  } else {
    MaterialTheme.colorScheme.onSurfaceVariant
  }

  Card(
    onClick = onOpen,
    modifier = Modifier.size(width = 156.dp, height = 96.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        // 协议徽标（小一号，24dp —— 快捷入口是次要信息层，不抢主列表的视觉重量）
        Box(
          modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
              accent.copy(alpha = if (alive) 0.16f else 0.08f),
            ),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = if (protocol != null) protocolBadge(protocol) else "?",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (alive) accent else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Text(
          text = name,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = if (alive) {
            MaterialTheme.colorScheme.onSurface
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
          maxLines = 1,
          overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )

        Text(
          text = if (alive) {
            connectionName
          } else {
            stringResource(R.string.i18n_connection_deleted)
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
      }

      // 移除收藏：低频 + 破坏性 ⇒ 只留一个淡 ✕，不与「点开目录」抢注意力
      IconButton(
        onClick = onDelete,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .size(32.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Close,
          contentDescription = stringResource(R.string.i18n_remove_favorite),
          modifier = Modifier.size(15.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun StreamLinkSection(
  onPlayLink: (String) -> Unit,
) {
  val context = LocalContext.current
  var linkUrl by rememberSaveable { mutableStateOf("") }

  Column(
    modifier = Modifier.fillMaxWidth(),
  ) {
    SectionHeader(stringResource(R.string.i18n_stream_link))
    Card(
      modifier = Modifier.fillMaxWidth(),
      colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
      ),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
      ) {
        OutlinedTextField(
          value = linkUrl,
          onValueChange = { linkUrl = it },
          label = { Text("视频地址") },
          placeholder = {
            Text(
              text = "https://example.com/video.mp4",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.Link,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
          FilledTonalButton(
            onClick = {
              val clipboardManager =
                context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
              val clipData = clipboardManager?.primaryClip
              if (clipData != null && clipData.itemCount > 0) {
                val text = clipData.getItemAt(0).text?.toString() ?: ""
                if (text.isNotBlank()) {
                  linkUrl = text
                }
              }
            },
            colors = ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
          ) {
            Icon(
              imageVector = Icons.Filled.ContentPaste,
              contentDescription = null,
              modifier = Modifier.padding(end = 8.dp),
            )
            Text(
              text = stringResource(R.string.i18n_paste),
              fontWeight = FontWeight.Bold,
            )
          }

          FilledTonalButton(
            onClick = {
              if (linkUrl.isNotBlank()) {
                onPlayLink(linkUrl)
                linkUrl = ""
              }
            },
            enabled = linkUrl.isNotBlank(),
            colors = ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
          ) {
            Icon(
              imageVector = Icons.Filled.PlayArrow,
              contentDescription = null,
              modifier = Modifier.padding(end = 8.dp),
            )
            Text(
              text = stringResource(R.string.i18n_play),
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  }
}
