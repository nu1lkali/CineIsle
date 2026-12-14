package app.marlboroadvance.mpvex.ui.browser.emby.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.domain.emby.EmbyImageInfo
import app.marlboroadvance.mpvex.domain.emby.EmbyImageType
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.EmbyItemLookupInfo
import app.marlboroadvance.mpvex.domain.emby.ScrapeSupport
import app.marlboroadvance.mpvex.domain.emby.EmbyRemoteImageInfo
import app.marlboroadvance.mpvex.domain.emby.EmbyRemoteSearchResult
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import app.marlboroadvance.mpvex.domain.emby.EmbyTitleCode
import app.marlboroadvance.mpvex.domain.emby.EmbyUserData
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyPersonScreen
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyViewModel
import app.marlboroadvance.mpvex.ui.browser.emby.PersonMergeScreen
import app.marlboroadvance.mpvex.ui.browser.emby.card.EmbyCardComposerSheet
import app.marlboroadvance.mpvex.preferences.BrowserPreferences
import app.marlboroadvance.mpvex.ui.utils.FormSheet
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * 一键刮削是否要过二次确认（设置 → Emby 媒体库与元数据，默认要）。
 *
 * 三处入口（Classic 菜单 / 刮削抽屉 / Cine 菜单）共用这一个判断，
 * 免得改一处漏一处、出现「A 拦 B 不拦」的割裂感。
 */
@Composable
internal fun rememberOneTapScrapeConfirm(): Boolean =
  koinInject<BrowserPreferences>().embyOneTapScrapeConfirm.get()

/**
 * 媒体条目（电影 / 剧集 / 单集…）长按弹出的操作菜单。
 *
 * 七项操作里有四项会改服务器上的数据（收藏、已看、元数据、图片），
 * 两项是异步任务（刷新元数据、刮削），删除更是不可逆 —— 所以主菜单只做「选择」，
 * 真正要落地 destructive 的那几项还会再弹一层确认。
 *
 * @param onChanged 条目本身变了（收藏 / 已看 / 元数据），调用方拿去刷新列表项
 * @param onDeleted 删除成功，调用方把这条从列表里剔除
 * @param onImagesChanged 图片变了：调用方需要重新拉列表（封面带 tag，缓存已旧）
 */
@Composable
fun EmbyMediaActionsDialog(
  server: EmbyServer,
  item: EmbyItem,
  viewModel: EmbyViewModel,
  onDismissRequest: () -> Unit,
  onChanged: (EmbyItem) -> Unit,
  onDeleted: (String) -> Unit,
  onImagesChanged: () -> Unit,
  /** 当前列表里同番号条目数量；>=2 时才显示「合并同番号」入口。 */
  mergeGroupCount: Int = 0,
  /** 打开「合并同番号」确认抽屉；null = 当前条目不适用。 */
  onMergeSameCode: (() -> Unit)? = null,
  /** 打开「绑定花絮到影片」（把当前条目作为花絮挂到一部正片）；null = 不适用。 */
  onAttachToMovie: (() -> Unit)? = null,
) {
  val context = LocalContext.current
  // 用 ViewModel 作用域而非 rememberCoroutineScope()：菜单/抽屉一点完就关闭，
  // 界面作用域随之被取消，协程切回主线程时会抛 LeftCompositionCancellationException，
  // 明明服务端已生效却被当成失败。「发出去就该跑完」的动作必须挂在界面生命周期之外。
  val scope = viewModel.viewModelScope
  val name = item.Name ?: ""
  val isFavorite = item.UserData?.IsFavorite == true
  val isPlayed = item.UserData?.Played == true
  val isPhoto = item.Type?.equals("Photo", ignoreCase = true) == true
  // 编辑元数据保存：影视走通用表单、照片走专用轻量表单，但落库逻辑完全一致
  val saveMetadata: (EmbyItem) -> Unit = { updated ->
    scope.launch {
      val ok = viewModel.updateItemMetadata(server, updated)
      Toast.makeText(
        context,
        if (ok) "元数据已保存" else "保存失败，可能需要管理员权限",
        Toast.LENGTH_LONG,
      ).show()
      if (ok) {
        onChanged(updated)
        onDismissRequest()
      }
    }
  }

  var page by remember { mutableStateOf(MediaPage.MAIN) }

  when (page) {
    MediaPage.MAIN -> EmbyMediaActionMenu(
      item = item,
      server = server,
      viewModel = viewModel,
      onDismissRequest = onDismissRequest,
      onChanged = onChanged,
      onOpen = { page = it },
      mergeGroupCount = mergeGroupCount,
      onMergeSameCode = onMergeSameCode,
      onAttachToMovie = onAttachToMovie,
    )

    MediaPage.EDIT_METADATA -> if (isPhoto) {
      EmbyEditPhotoMetadataDialog(
        item = item,
        onDismissRequest = onDismissRequest,
        onSave = saveMetadata,
      )
    } else {
      EmbyEditMetadataDialog(
        item = item,
        onDismissRequest = onDismissRequest,
        onSave = saveMetadata,
      )
    }

    MediaPage.EDIT_IMAGES -> EmbyEditImagesDialog(
      server = server,
      item = item,
      viewModel = viewModel,
      onDismissRequest = onDismissRequest,
      onImagesChanged = onImagesChanged,
    )

    MediaPage.IDENTIFY -> EmbyIdentifyDialog(
      server = server,
      item = item,
      viewModel = viewModel,
      onDismissRequest = onDismissRequest,
      // 不再拿提交前的旧 item 去刷卡片：新条目由回读带回，
      // 且已经带着新的 ImageTags，不必再整页重拉一遍。
      onApplied = { fresh -> onChanged(fresh) },
    )

    // 一键刮削：不可预知会命中什么，写入又会覆盖现有元数据 ⇒ 先弹确认框
    MediaPage.AUTO_SCRAPE -> AlertDialog(
      onDismissRequest = onDismissRequest,
      title = { Text("一键刮削") },
      text = {
        Text("将对「$name」自动搜索最佳匹配并写入元数据。\n这会覆盖现有元数据，确定继续？")
      },
      confirmButton = {
        TextButton(
          onClick = {
            val id = item.Id
            onDismissRequest()
            if (id != null) {
              runOneTapScrape(
                scope = scope,
                context = context,
                viewModel = viewModel,
                server = server,
                item = item,
                onApplied = onChanged,
              )
            }
          },
        ) {
          Text("刮削")
        }
      },
      dismissButton = { TextButton(onClick = onDismissRequest) { Text("取消") } },
    )

    MediaPage.REFRESH -> EmbyRefreshMetadataDialog(
      name = name,
      kindLabel = "条目",
      onDismissRequest = onDismissRequest,
      onConfirm = { replaceMetadata, replaceImages ->
        runEmbyLibraryAction(
          context = context,
          scope = scope,
          server = server,
          itemId = item.Id,
          name = name,
          okMessage = "已通知服务器刷新「$name」的元数据，稍后下拉刷新查看",
          action = { s, id -> runCatching { viewModel.refreshLibraryMetadata(s, id, replaceMetadata, replaceImages) } },
        )
        onDismissRequest()
      },
    )

    // 生成卡片：与 Cine UI 共用同一个渲染器（11 种版式 / 模糊 / 存相册），
    // 只是外壳换成经典 UI 的 Material 抽屉 —— 两套 UI 都得有，不能只做一套
    MediaPage.CARD -> EmbyCardComposerSheet(
      viewModel = viewModel,
      server = server,
      item = item,
      onDismissRequest = onDismissRequest,
    )

    // 删除是唯一保留居中弹窗的操作：它是不可逆的，需要一个「停下来看清楚」的
    // 阻断式确认，而不是顺手就能往下拖掉的底部抽屉
    MediaPage.DELETE -> AlertDialog(
      onDismissRequest = onDismissRequest,
      title = { Text("删除媒体") },
      text = {
        Text("确定删除「$name」吗？文件会从文件系统和媒体库中一并删除，且不可撤销。")
      },
      confirmButton = {
        TextButton(onClick = {
          val id = item.Id
          if (id != null) {
            viewModel.deleteItem(server, id)
            onDeleted(id)
          }
          onDismissRequest()
        }) {
          Text("删除", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = { TextButton(onClick = onDismissRequest) { Text("取消") } },
    )
  }
}

private enum class MediaPage { MAIN, EDIT_METADATA, EDIT_IMAGES, IDENTIFY, AUTO_SCRAPE, REFRESH, DELETE, CARD }

/**
 * 把 Toast 里的**可变部分**（匹配到的片名）按显示宽度提前裁掉。
 *
 * Toast 只有一行，超出宽度时由系统从**尾部**截断 —— 片名长度不可控，直接拼进
 * 「已刮削：…」会把结尾的固定说明挤没，只剩半截片名。所以约定：
 * **固定文案放最前（永远完整）、片名放最后（可截断）**，并且这里先按显示宽度裁一刀
 * 补「…」，让系统根本裁不到状态说明。
 *
 * 宽度按半角 1、全角 2 估算：中文 / 日文片名 18 个单位约等于一行 Toast 的容量。
 */
internal fun truncateForToast(text: String, maxUnits: Int = 18): String {
  var units = 0
  val builder = StringBuilder()
  for (ch in text) {
    val width = if (ch.code <= 0x7F) 1 else 2
    if (units + width > maxUnits) return builder.append('…').toString()
    builder.append(ch)
    units += width
  }
  return builder.toString()
}

/**
 * 一键刮削的执行体：自动取远程检索的第一个候选直接应用，跳过手动选候选。
 *
 * 链路与「刮削元数据」完全一致（同一套 [ScrapeSupport] 检索口径 + 同样的
 * `beginScrapeRefresh` → 回读刷新卡片），只是把"用户从候选里挑一个"换成
 * "取元数据源按相关度排第一的那个"。失败 / 无匹配只 Toast，不写服务器。
 *
 * 不在这里调 onDismissRequest：菜单版在确认后先关菜单，抽屉版由调用方决定何时关。
 *
 * ⚠️ `internal` 而非 `private`：Cine 版长按菜单（`CineActionSheet`）复用同一个实现，
 * 保证两套 UI 的刮削口径、代际令牌与回读刷新完全一致，不各写一份。
 */
internal fun runOneTapScrape(
  scope: kotlinx.coroutines.CoroutineScope,
  context: android.content.Context,
  viewModel: EmbyViewModel,
  server: EmbyServer,
  item: EmbyItem,
  onApplied: (EmbyItem) -> Unit,
) {
  val id = item.Id ?: return
  // 与手动刮削同一套代际令牌：重复点只认最后一次，避免旧结果覆盖新结果
  val token = viewModel.beginScrapeRefresh(id)
  scope.launch {
    val results = viewModel.remoteSearchMetadata(
      server = server,
      searchType = ScrapeSupport.remoteSearchTypeOf(item),
      lookup = ScrapeSupport.lookupOf(item),
      itemId = id,
    )
    val best = results.getOrNull()?.firstOrNull()
    if (best == null) {
      val err = results.exceptionOrNull()
      val msg = if (err != null) "搜索失败：${err.message ?: "未知错误"}" else "没有找到匹配的元数据"
      Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
      return@launch
    }
    val ok = viewModel.applyRemoteSearchResult(server, id, best, replaceAllImages = false)
    // 状态在前、片名在后：片名过长时被裁的是片名，不会把「已刮削 / 失败」挤掉
    Toast.makeText(
      context,
      if (ok) "已刮削：${truncateForToast(best.Name ?: "匹配结果")}"
      else "刮削失败，可能需要管理员权限",
      Toast.LENGTH_LONG,
    ).show()
    if (ok) {
      val fresh = viewModel.loadFreshItemAfterScrape(server, id, token, item)
      if (fresh != null && viewModel.isScrapeRefreshCurrent(id, token)) onApplied(fresh)
    }
  }
}

/**
 * 长按媒体弹出的**主菜单**：锚在长按位置旁、宽度只包住「图标 + 文字」的小菜单。
 *
 * 用 [DropdownMenu] 而不是 AlertDialog：后者是居中大卡片（最小宽度按 M3 规范就有
 * 280dp 起），而这里只有几个短条目，宽度应该跟着最长的那行文字走。
 * 菜单只负责「选哪个操作」—— 除了收藏 / 已看这种即时开关，其余都交给
 * 底部上划的功能窗（ModalBottomSheet）去承载。
 *
 * 演员条目（Type=Person）只有「收藏 / 取消收藏」一项：已看、编辑元数据、刮削、删除
 * 这些都是针对媒体文件的，对 Person 没有意义。收藏同样走 `FavoriteItems/{id}`
 * 接口（Person 也是一个 Item），Emby 服务端原生支持。
 */
@Composable
private fun EmbyMediaActionMenu(
  item: EmbyItem,
  server: EmbyServer,
  viewModel: EmbyViewModel,
  onDismissRequest: () -> Unit,
  onChanged: (EmbyItem) -> Unit,
  onOpen: (MediaPage) -> Unit,
  mergeGroupCount: Int,
  onMergeSameCode: (() -> Unit)?,
  onAttachToMovie: (() -> Unit)?,
) {
  val context = LocalContext.current
  // 用 ViewModel 作用域而非 rememberCoroutineScope()：菜单/抽屉一点完就关闭，
  // 界面作用域随之被取消，协程切回主线程时会抛 LeftCompositionCancellationException，
  // 明明服务端已生效却被当成失败。「发出去就该跑完」的动作必须挂在界面生命周期之外。
  val scope = viewModel.viewModelScope
  val name = item.Name ?: ""
  val isFavorite = item.UserData?.IsFavorite == true
  val isPlayed = item.UserData?.Played == true
  // 一键刮削是否要二次确认（设置里可关；关掉则点完立即开刮）
  val oneTapConfirm = rememberOneTapScrapeConfirm()
  // 演员条目：裁剪到只剩收藏一项，文案也按「收藏 / 取消收藏」来
  val isPerson = item.Type?.equals("Person", ignoreCase = true) == true
  // 照片库两类：单张照片(Type=Photo) 与 相册(Type=PhotoAlbum)。它们的元数据模型和影视完全不同 ——
  // 没有"已播放"、没有演职员、没有可在线识别的影视库，长按菜单必须按类型裁剪，
  // 不能把影视那套原样搬过来（详见各 DropdownMenuItem 上的注释）。
  val isPhoto = item.Type?.equals("Photo", ignoreCase = true) == true
  val isAlbum = item.Type?.equals("PhotoAlbum", ignoreCase = true) == true
  val isPhotoOrAlbum = isPhoto || isAlbum
  // 影视类（电影 / 剧集 / 单集…）：保留完整菜单
  val isVideoLike = !isPerson && !isPhotoOrAlbum
  // 「只看这位演员 / 导演」要跳作品页，用当前页栈 push（与详情页点头像同一条路由）
  val backStack = LocalBackStack.current

  DropdownMenu(expanded = true, onDismissRequest = onDismissRequest) {
    DropdownMenuItem(
      text = { Text(if (isFavorite) "取消收藏" else if (isPerson) "收藏" else "添加到收藏") },
      leadingIcon = {
        Icon(
          if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
          contentDescription = null,
          tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      },
      onClick = {
        runEmbyLibraryAction(
          context = context,
          scope = scope,
          server = server,
          itemId = item.Id,
          name = name,
          okMessage = if (isFavorite) "已取消收藏「$name」" else "已收藏「$name」",
          action = { s, _ -> viewModel.toggleFavorite(s, item) },
        )
        onDismissRequest()
        onChanged(
          item.copy(UserData = (item.UserData ?: EmbyUserData()).copy(IsFavorite = !isFavorite)),
        )
      },
    )
    // 演员条目的第二个动作：进「演职员合并」工具页，并把这位演员预置成主条目 ——
    // 就地开合并，不用先退到设置里再进工具页。它属于工具类操作（会写服务器），
    // 所以只给入口、真正的确认与保留项选择都在工具页里做。
    if (isPerson) {
      DropdownMenuItem(
        text = { Text("合并演职员…") },
        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
        onClick = {
          onDismissRequest()
          backStack.add(
            PersonMergeScreen(
              prefillPersonId = item.Id,
              prefillPersonName = item.Name,
              prefillPersonImageTag = item.ImageTags["Primary"],
            ),
          )
        },
      )
    }
    // 演员到收藏为止：上方已单独给过「合并演职员」，其余操作都不适用于 Person，整块收掉
    if (!isPerson) {
      // 影视类专属：已播放标记、演职员跳转、刮削、刷新元数据。
      // 照片 / 相册没有这些概念（没有播放进度、没有可在线识别的影视库），整块收掉，
      // 避免把影视那套无意义操作摆在照片上误导用户。
      if (isVideoLike) {
        DropdownMenuItem(
          text = { Text(if (isPlayed) "标记为未播放" else "标记为已播放") },
          leadingIcon = { Icon(Icons.Default.Check, contentDescription = null) },
          onClick = {
            val id = item.Id
            if (id != null) {
              runEmbyLibraryAction(
                context = context,
                scope = scope,
                server = server,
                itemId = id,
                name = name,
                okMessage = if (isPlayed) "已标记为未播放" else "已标记为已播放",
                action = { s, itemId -> viewModel.setPlayed(s, itemId, !isPlayed) },
              )
              onDismissRequest()
              onChanged(item.copy(UserData = (item.UserData ?: EmbyUserData()).copy(Played = !isPlayed)))
            }
          },
        )
        // 生成卡片：给这条媒体做一张可分享的图片卡（11 种版式 + 模糊封面）。
        // ⚠️ 位置很关键：排在「已播放」后面、第 3 项 —— 菜单限高可滚动，
        //   排到末尾用户根本翻不到（真机反馈过「找不到入口」）。
        DropdownMenuItem(
          text = { Text("生成卡片") },
          leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
          onClick = { onOpen(MediaPage.CARD) },
        )
        // 媒体库长按快速合并：只在当前列表里找到 >=2 个同番号条目时出现。
        // 点开不是立刻合并，而是选择抽屉 + 二次确认。
        if (onMergeSameCode != null && mergeGroupCount >= 2) {
          DropdownMenuItem(
            text = { Text("合并同番号（$mergeGroupCount 个）…") },
            leadingIcon = { Icon(Icons.Default.CallMerge, contentDescription = null) },
            onClick = {
              onDismissRequest()
              onMergeSameCode()
            },
          )
        }
        // 绑定花絮到影片：这个条目本身没有番号/名字乱、刮不出来时，把它作为额外版本
        // 挂到一部搜索出来的正片上，元数据沿用正片。与「合并同番号」（平级、自动识别）
        // 是两条独立路径，所以即便 mergeGroupCount<2 也照样显示。
        if (onAttachToMovie != null) {
          DropdownMenuItem(
            text = { Text("绑定花絮到影片") },
            leadingIcon = { Icon(Icons.Default.Movie, contentDescription = null) },
            onClick = {
              onDismissRequest()
              onAttachToMovie()
            },
          )
        }
        // 「更多 TA 出演 / 执导的作品」：取演职员表里第一个演员与第一个导演，各自跳 TA 的作品清单页
        // （与详情页点头像同一条路由）。
        // ⚠️ 两个身份**各自独立判断**：只有演员、没有导演的片子就只出现「出演」那一行，
        // 不会留一个点了没反应的死项；两个都没有（条目缺演职员信息）则两行都不显示。
        val people = item.People.orEmpty()
        val leadActor = people.firstOrNull { it.Id != null && it.Type.equals("Actor", ignoreCase = true) }
        val leadDirector = people.firstOrNull { it.Id != null && it.Type.equals("Director", ignoreCase = true) }
        // 带上人名，菜单项能直接看出是谁；名字缺失时退回泛指说法
        val leadActorName = leadActor?.Name?.takeIf { it.isNotBlank() }
        val leadDirectorName = leadDirector?.Name?.takeIf { it.isNotBlank() }
        if (leadActor?.Id != null) {
          DropdownMenuItem(
            text = { Text(leadActorName?.let { "更多 $it 出演的作品" } ?: "更多该演员的作品") },
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
            onClick = {
              onDismissRequest()
              backStack.add(
                EmbyPersonScreen(
                  personId = leadActor.Id,
                  personName = leadActor.Name.orEmpty(),
                  personImageTag = leadActor.PrimaryImageTag,
                ),
              )
            },
          )
        }
        if (leadDirector?.Id != null) {
          DropdownMenuItem(
            text = { Text(leadDirectorName?.let { "更多 $it 执导的作品" } ?: "更多该导演的作品") },
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
            onClick = {
              onDismissRequest()
              backStack.add(
                EmbyPersonScreen(
                  personId = leadDirector.Id,
                  personName = leadDirector.Name.orEmpty(),
                  personImageTag = leadDirector.PrimaryImageTag,
                ),
              )
            },
          )
        }
        DropdownMenuItem(
          text = { Text("刮削元数据") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
          onClick = { onOpen(MediaPage.IDENTIFY) },
        )
        // 一键刮削：自动取第一个匹配结果直接写入，省去手动选候选。
        // 是否弹确认框由设置决定（默认弹）；关掉则点完立即开刮。
        DropdownMenuItem(
          text = { Text("一键刮削") },
          leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null) },
          onClick = {
            if (oneTapConfirm) {
              onOpen(MediaPage.AUTO_SCRAPE)
            } else {
              onDismissRequest()
              runOneTapScrape(
                scope = scope,
                context = context,
                viewModel = viewModel,
                server = server,
                item = item,
                onApplied = onChanged,
              )
            }
          },
        )
        DropdownMenuItem(
          text = { Text("刷新元数据") },
          leadingIcon = { Icon(Icons.Default.Autorenew, contentDescription = null) },
          onClick = { onOpen(MediaPage.REFRESH) },
        )
      }
      // 编辑元数据：影视 / 相册 / 照片都保留（标签、描述、拍摄年份对照片整理有用）。
      // 注：当前表单字段偏影视（原名 / 分级 / 类型），对照片略水土不服，后续可换照片专用轻量表单。
      DropdownMenuItem(
        text = { Text("编辑元数据") },
        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
        onClick = { onOpen(MediaPage.EDIT_METADATA) },
      )
      // 编辑图片：单张照片本身就是 Primary 图，"换海报"等于用别的图覆盖自己，无意义且危险 ⇒ 仅相册 / 影视显示
      // （相册 = 换封面，影视 = 换海报，都成立）。
      if (!isPhoto) {
        DropdownMenuItem(
          text = { Text("编辑图片") },
          leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
          onClick = { onOpen(MediaPage.EDIT_IMAGES) },
        )
      }
      // 删除：影视 / 相册 / 照片都保留（删掉拍坏的照常是刚需）
      DropdownMenuItem(
        text = { Text("删除", color = MaterialTheme.colorScheme.error) },
        leadingIcon = {
          Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        },
        onClick = { onOpen(MediaPage.DELETE) },
      )
    }
  }
}

/**
 * 功能窗的通用外壳：底部上划（[FormSheet]）。
 *
 * 主菜单只负责选操作，真正干活的界面都走这里 —— 表单、网格、确认框都装得下，
 * 而且底部上划比居中弹框更好点（离手指近）。
 *
 * ⚠️ 外壳是项目自己的 [FormSheet] 而不是 M3 的 `ModalBottomSheet`：这里一半的页面带
 * 输入框，M3 抽屉的位置由锚点快照决定，键盘尺寸一变就吸附重排（表现为整张抽屉跳、
 * 输入框点不动），细节见 [FormSheet] 的文档。
 */
@Composable
fun EmbyActionSheet(
  title: String,
  onDismissRequest: () -> Unit,
  confirmLabel: String? = null,
  onConfirm: (() -> Unit)? = null,
  confirmEnabled: Boolean = true,
  /** 危险操作（删除）：确认按钮换成 error 色，避免手滑 */
  confirmError: Boolean = false,
  /** 传 null 表示不要取消按钮，改成单个通栏按钮（对齐参考图的「搜索」） */
  dismissLabel: String? = "取消",
  content: @Composable ColumnScope.() -> Unit,
) {
  // 表单抽屉统一外壳：位置由布局连续求解，不走 M3 的锚点吸附（见 ui/utils/FormSheet.kt）
  FormSheet(onDismissRequest = onDismissRequest) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .padding(bottom = 24.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(12.dp))
      content()
      if (onConfirm != null) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          if (dismissLabel != null) {
            OutlinedButton(onClick = onDismissRequest, modifier = Modifier.weight(1f)) {
              Text(dismissLabel)
            }
          }
          Button(
            onClick = onConfirm,
            enabled = confirmEnabled,
            modifier = Modifier.weight(1f),
            colors = if (confirmError) {
              androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
              )
            } else {
              androidx.compose.material3.ButtonDefaults.buttonColors()
            },
          ) {
            Text(confirmLabel ?: "确定")
          }
        }
      } else {
        Spacer(modifier = Modifier.height(8.dp))
      }
    }
  }
}

/**
 * 编辑元数据对话框。
 *
 * 保存走的是 `PUT /Items/{Id}` —— Emby 会用传过去的对象**整体覆盖**，
 * 所以这里必须从原 item 上 copy 出一份改，绝不能只构造一个新对象（会丢字段）。
 */
@Composable
fun EmbyEditMetadataDialog(
  item: EmbyItem,
  onDismissRequest: () -> Unit,
  onSave: (EmbyItem) -> Unit,
) {
  var title by remember { mutableStateOf(item.Name ?: "") }
  var originalTitle by remember { mutableStateOf(item.OriginalTitle ?: "") }
  var year by remember { mutableStateOf(item.ProductionYear?.toString() ?: "") }
  var overview by remember { mutableStateOf(item.Overview ?: "") }
  var genres by remember { mutableStateOf(item.Genres.joinToString("、")) }
  var tags by remember { mutableStateOf(item.Tags.joinToString("、")) }
  var officialRating by remember { mutableStateOf(item.OfficialRating ?: "") }

  EmbyActionSheet(
    title = "编辑元数据",
    onDismissRequest = onDismissRequest,
    confirmLabel = "保存",
    onConfirm = {
      onSave(
        item.copy(
          Name = title.ifBlank { item.Name },
          OriginalTitle = originalTitle.ifBlank { null },
          ProductionYear = year.toIntOrNull(),
          Overview = overview.ifBlank { null },
          OfficialRating = officialRating.ifBlank { null },
          Genres = splitList(genres),
          Tags = splitList(tags),
        ),
      )
    },
  ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("片名") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = originalTitle,
          onValueChange = { originalTitle = it },
          label = { Text("原名") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = year,
          onValueChange = { year = it.filter(Char::isDigit) },
          label = { Text("年份") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = officialRating,
          onValueChange = { officialRating = it },
          label = { Text("分级") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = genres,
          onValueChange = { genres = it },
          label = { Text("类型（顿号分隔）") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = tags,
          onValueChange = { tags = it },
          label = { Text("标签（顿号分隔）") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = overview,
          onValueChange = { overview = it },
          label = { Text("简介") },
          minLines = 4,
          modifier = Modifier.fillMaxWidth(),
        )
      }
  }
}

/**
 * 照片专用「编辑信息」对话框（比影视版轻量）。
 *
 * 影视的 [EmbyEditMetadataDialog] 是片名 / 原名 / 分级 / 类型 / 标签 / 简介那一套，
 * 对照片水土不服——照片没有「原名」「分级」「类型(Genre)」。这里只留照片真正用得上的四项：
 * - 描述（Overview）
 * - 标签（Tags，顿号/逗号分隔）
 * - 拍摄日期（PremiereDate，ISO 日期，如 2024-06-15）
 * - 地点（ProductionLocations，顿号/逗号分隔）
 *
 * 保存同样走 `PUT /Items/{Id}`（[EmbyViewModel.updateItemMetadata]），其余字段原样带回，
 * 不会把照片已有的 Name / 图片 tag 之类清掉。
 */
@Composable
fun EmbyEditPhotoMetadataDialog(
  item: EmbyItem,
  onDismissRequest: () -> Unit,
  onSave: (EmbyItem) -> Unit,
) {
  var overview by remember { mutableStateOf(item.Overview ?: "") }
  var tags by remember { mutableStateOf(item.Tags.joinToString("、")) }
  // PremiereDate 服务端常是带 T 的完整时间戳，这里只取日期部分给输入框
  var premiereDate by remember {
    mutableStateOf(item.PremiereDate?.substringBefore('T')?.takeIf { it.isNotBlank() } ?: "")
  }
  var locations by remember { mutableStateOf(item.ProductionLocations.joinToString("、")) }

  EmbyActionSheet(
    title = "编辑照片信息",
    onDismissRequest = onDismissRequest,
    confirmLabel = "保存",
    onConfirm = {
      onSave(
        item.copy(
          Overview = overview.ifBlank { null },
          Tags = splitList(tags),
          PremiereDate = premiereDate.trim().ifBlank { null },
          ProductionLocations = splitList(locations),
        ),
      )
    },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 460.dp)
        .verticalScroll(rememberScrollState()),
    ) {
      OutlinedTextField(
        value = overview,
        onValueChange = { overview = it },
        label = { Text("描述") },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(8.dp))
      OutlinedTextField(
        value = tags,
        onValueChange = { tags = it },
        label = { Text("标签（顿号分隔）") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(8.dp))
      OutlinedTextField(
        value = premiereDate,
        onValueChange = { premiereDate = it.filter { c -> c.isDigit() || c == '-' } },
        label = { Text("拍摄日期") },
        placeholder = { Text("如 2024-06-15") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(8.dp))
      OutlinedTextField(
        value = locations,
        onValueChange = { locations = it },
        label = { Text("地点（顿号分隔）") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

/** 把「动作、科幻」这类输入切成列表；支持中英文逗号与顿号 */
private fun splitList(raw: String): List<String> =
  raw.split("、", ",", "，", ";", "；")
    .map { it.trim() }
    .filter { it.isNotEmpty() }

/**
 * 编辑图片：列出条目当前挂着的各类图片（含来源、尺寸），每张可搜索 / 更换 / 删除。
 *
 * 「搜索」走 Emby 的远程图源（GET /Items/{Id}/RemoteImages），
 * 「更换」是从本机选一张图上传（POST /Items/{Id}/Images/{Type}，base64）。
 */
@Composable
fun EmbyEditImagesDialog(
  server: EmbyServer,
  item: EmbyItem,
  viewModel: EmbyViewModel,
  onDismissRequest: () -> Unit,
  onImagesChanged: () -> Unit,
) {
  val context = LocalContext.current
  // 用 ViewModel 作用域而非 rememberCoroutineScope()：菜单/抽屉一点完就关闭，
  // 界面作用域随之被取消，协程切回主线程时会抛 LeftCompositionCancellationException，
  // 明明服务端已生效却被当成失败。「发出去就该跑完」的动作必须挂在界面生命周期之外。
  val scope = viewModel.viewModelScope
  val itemId = item.Id

  var images by remember { mutableStateOf(emptyList<EmbyImageInfo>()) }
  var loading by remember { mutableStateOf(true) }
  var busyType by remember { mutableStateOf<String?>(null) }
  /** 非 null 表示正在挑选某类图片的远程候选 */
  var pickingType by remember { mutableStateOf<String?>(null) }
  /**
   * 换图 / 删图后的「最新条目」。
   *
   * 预览地址要用它的图片 tag，不能一直用打开抽屉时传进来的那个 item ——
   * 那个是旧的，tag 还是换图前的，地址不变，图片库就直接把旧图从缓存里翻出来。
   */
  var currentItem by remember(item) { mutableStateOf(item) }
  /** 每次刷新递增：即使 tag 恰好没变，换个地址也能逼图片库重新下载 */
  var imageSeed by remember { mutableStateOf(0) }

  suspend fun reload() {
    if (itemId == null) return
    loading = true
    images = viewModel.loadItemImages(server, itemId)
    // 关键：拿新的图片 tag（见 [currentItem] 的说明）
    viewModel.loadItem(server, itemId)?.let { currentItem = it }
    imageSeed++
    loading = false
  }

  LaunchedEffect(itemId) { reload() }

  fun refreshAfterChange() {
    scope.launch {
      reload()
      onImagesChanged()
    }
  }

  // 本机选图：拿到 Uri 后读成字节上传（Emby 这条接口要 base64，ViewModel/Client 里处理）
  val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    val type = busyType ?: return@rememberLauncherForActivityResult
    if (itemId == null) return@rememberLauncherForActivityResult
    scope.launch {
      val bytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
      }.getOrNull()
      if (bytes == null) {
        Toast.makeText(context, "读取图片失败", Toast.LENGTH_SHORT).show()
        return@launch
      }
      val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
      val ok = viewModel.uploadItemImage(server, itemId, type, bytes, mime)
      Toast.makeText(
        context,
        if (ok) "已更换${EmbyImageType.entries.firstOrNull { it.apiName == type }?.label ?: type}"
        else "更换失败，可能需要管理员权限",
        Toast.LENGTH_LONG,
      ).show()
      busyType = null
      if (ok) refreshAfterChange()
    }
  }

  val picking = pickingType
  if (picking != null && itemId != null) {
    EmbyRemoteImagePickerDialog(
      server = server,
      itemId = itemId,
      imageType = picking,
      viewModel = viewModel,
      onDismissRequest = { pickingType = null },
      onPicked = { info ->
        val url = info.Url
        pickingType = null
        if (url == null) {
          Toast.makeText(context, "这张图没有可下载的地址", Toast.LENGTH_SHORT).show()
        } else {
          scope.launch {
            // ProviderName 必须跟着这张图走：图源是 MetaTube 却告诉服务器 Manual，
            // 服务器会拿错的图源去取图，多半直接失败
            val ok = viewModel.downloadRemoteImage(
              server = server,
              itemId = itemId,
              imageType = picking,
              imageUrl = url,
              providerName = info.ProviderName,
            )
            Toast.makeText(
              context,
              if (ok) "已应用新的${EmbyImageType.entries.firstOrNull { it.apiName == picking }?.label ?: picking}"
              else "应用失败，可能需要管理员权限",
              Toast.LENGTH_LONG,
            ).show()
            if (ok) refreshAfterChange()
          }
        }
      },
    )
    return
  }

  EmbyActionSheet(
    title = "编辑图片",
    onDismissRequest = onDismissRequest,
    dismissLabel = "关闭",
  ) {
    if (loading) {
      Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
        // 同 EmbyIdentifyDialog：Yamby 那批动画内容只占画布五六成，裸调 40dp 会显成小点
        app.marlboroadvance.mpvex.ui.theme.AppLoadingIndicator(size = 64.dp, tint = Color.White)
      }
    } else {
      // 分组标题（参考图里网格上方那行「图片」）
      Text(
        text = "图片",
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(bottom = 8.dp),
      )
      // 抽屉高度 = 刚好一行两列。格子是 2:3 海报，行高 = 格宽 × 1.5 + 文字与按钮那一截；
      // 写死数值会随屏宽变化露出半行（460dp 在常见屏上正好是一行半），所以按屏宽算。
      val cellWidthDp = (LocalConfiguration.current.screenWidthDp - 32 - 12) / 2f
      val rowHeightDp = cellWidthDp * 1.5f + 76
      LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
          .fillMaxWidth()
          .height(rowHeightDp.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(EmbyImageType.entries) { type ->
          val info = images.firstOrNull { it.ImageType.equals(type.apiName, ignoreCase = true) }
          ImageTypeCell(
            label = type.label,
            previewUrl = if (itemId != null && info != null) {
              // 用最新条目的 tag；再挂个递增参数，保证 tag 恰好没变时也会重新下载
              viewModel.imageUrl(server, currentItem, type.apiName, 200)?.let { url ->
                if (url.contains("?")) "$url&_r=$imageSeed" else "$url?_r=$imageSeed"
              }
            } else {
              null
            },
            sourceText = if (info != null) {
              buildString {
                append(if (info.ProviderName.isNullOrBlank()) "来源未知" else info.ProviderName)
                if (info.Width != null && info.Height != null) append(" · ${info.Width}×${info.Height}")
              }
            } else {
              "未设置"
            },
            hasImage = info != null,
            busy = busyType == type.apiName,
            onSearch = {
              busyType = null
              pickingType = type.apiName
            },
            onReplace = {
              busyType = type.apiName
              runCatching { pickLauncher.launch("image/*") }
            },
            onDelete = {
              val id = itemId
              if (id != null) {
                scope.launch {
                  val ok = viewModel.deleteItemImage(server, id, type.apiName)
                  Toast.makeText(
                    context,
                    if (ok) "已删除${type.label}" else "删除失败，可能需要管理员权限",
                    Toast.LENGTH_LONG,
                  ).show()
                  if (ok) refreshAfterChange()
                }
              }
            },
          )
        }
      }
    }
  }
}
/**
 * 图片类型格子（两列网格）：**上面的图 + 居中的名称 + 下面两个圆形按钮**。
 *
 * 对齐参考 app 的「编辑图片」：搜索（远程图源里挑一张）、添加/更换（本机选图上传），
 * 已有图片时再多一个删除。点整块图片区 = 看大图（走 onSearch 之外的预览不做，这里不拦）。
 */
@Composable
private fun ImageTypeCell(
  label: String,
  previewUrl: String?,
  sourceText: String,
  /** 这一类当前是否已有图；有图时按钮为「搜索 / 更换 / 删除」三个 */
  hasImage: Boolean,
  busy: Boolean,
  onSearch: () -> Unit,
  onReplace: () -> Unit,
  onDelete: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Card(
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(2f / 3f),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (previewUrl != null) {
          EmbyImage(
            url = previewUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            maxWidth = 300,
          )
        } else {
          Icon(
            Icons.Default.Image,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(28.dp),
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      textAlign = TextAlign.Center,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = sourceText,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // 搜索：从元数据图源里挑一张
      IconButton(onClick = onSearch) {
        Icon(
          Icons.Default.Search,
          contentDescription = "搜索图片",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
      // 更换：从本机选一张传上去（没图时就是「添加」）
      IconButton(onClick = onReplace, enabled = !busy) {
        Icon(
          Icons.Default.Add,
          contentDescription = if (hasImage) "更换图片" else "添加图片",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
      }
      // 有图才给删除；正在上传时这个位置让给进度圈，避免误触
      if (hasImage) {
        if (busy) {
          Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp))
          }
        } else {
          IconButton(onClick = onDelete) {
            Icon(
              Icons.Default.Delete,
              contentDescription = "删除图片",
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

/**
 * 远程图源候选：把某类图片的可选图列出来，点一张即下载挂载。
 *
 * 图源列表来自服务器（/RemoteImages/Providers），为空说明服务端没配元数据图源，
 * 这时直接按「全部图源」搜一次，让服务器自己决定。
 */
@Composable
fun EmbyRemoteImagePickerDialog(
  server: EmbyServer,
  itemId: String,
  imageType: String,
  viewModel: EmbyViewModel,
  onDismissRequest: () -> Unit,
  onPicked: (EmbyRemoteImageInfo) -> Unit,
) {
  var candidates by remember { mutableStateOf<List<EmbyRemoteImageInfo>?>(null) }
  var errorText by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(itemId, imageType) {
    viewModel.searchRemoteImages(server, itemId, imageType)
      .onSuccess { candidates = it }
      .onFailure {
        errorText = it.message ?: "搜索失败"
        candidates = emptyList()
      }
  }

  val label = EmbyImageType.entries.firstOrNull { it.apiName == imageType }?.label ?: imageType

  EmbyActionSheet(
    title = "选择$label",
    onDismissRequest = onDismissRequest,
  ) {
    val list = candidates
    if (list == null) {
      Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
        // 同 EmbyIdentifyDialog：Yamby 那批动画内容只占画布五六成，裸调 40dp 会显成小点
        app.marlboroadvance.mpvex.ui.theme.AppLoadingIndicator(size = 64.dp, tint = Color.White)
      }
    } else if (list.isEmpty()) {
      Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
        Text(
          errorText ?: "没有找到可用图片（服务器可能未配置元数据图源）",
          style = MaterialTheme.typography.bodyMedium,
          color = if (errorText != null) {
            MaterialTheme.colorScheme.error
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
        )
      }
    } else {
      LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier
          .fillMaxWidth()
          .height(380.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        itemsIndexed(list) { _, info ->
          // 优先用缩略图：图源给的 Url 往往是几 MB 的原图，网格里一次性加载十几张会卡
          val url = info.ThumbnailUrl?.takeIf { it.isNotBlank() }
            ?: info.Url
            ?: return@itemsIndexed
          RemoteImageCell(
            url = url,
            caption = buildString {
              info.ProviderName?.takeIf { it.isNotBlank() }?.let { append(it) }
              if (info.Width != null && info.Height != null) {
                if (isNotEmpty()) append(" · ")
                append("${info.Width}×${info.Height}")
              }
              if (isEmpty()) append("未知图源")
            },
            onClick = { onPicked(info) },
          )
        }
      }
    }
  }
}

/** 远程候选图：**上图下文**（三列网格用） */
@Composable
private fun RemoteImageCell(
  url: String,
  caption: String,
  onClick: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Card(
      onClick = onClick,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(2f / 3f),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
      EmbyImage(
        url = url,
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
        maxWidth = 300,
      )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = caption,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * 刮削元数据（Emby Web 端叫「识别」）：按标题 / 年份 / 外部 ID 检索，选中后应用。
 *
 * 走的是 `POST /Items/RemoteSearch/{Type}` + `POST /Items/RemoteSearch/Apply/{Id}`，
 * 和「刷新元数据」的区别是：**这里可以指定匹配到哪一部**，
 * 适用于刮削错了（匹配成同名另一部）的情况。
 */
@Composable
fun EmbyIdentifyDialog(
  server: EmbyServer,
  item: EmbyItem,
  viewModel: EmbyViewModel,
  onDismissRequest: () -> Unit,
  /** 收到服务器回读后的**新条目**才回调；旧条目不往下传，避免卡片永远不更新。 */
  onApplied: (EmbyItem) -> Unit,
) {
  val context = LocalContext.current
  // 用 ViewModel 作用域而非 rememberCoroutineScope()：菜单/抽屉一点完就关闭，
  // 界面作用域随之被取消，协程切回主线程时会抛 LeftCompositionCancellationException，
  // 明明服务端已生效却被当成失败。「发出去就该跑完」的动作必须挂在界面生命周期之外。
  val scope = viewModel.viewModelScope
  val itemId = item.Id

  // ⚠️ 标题框优先预填**从原始文件路径提取的番号**，而不是已经被错误刮削覆盖的条目名。
  //   文件路径不可信（多版本冲突 / 文件名歧义 / 剧集类型）时自动退回原标题，行为不与旧版冲突。
  //   认不出番号时（普通电影 / 剧集）仍然预填原名。
  val sourceCorrected = remember(item) { ScrapeSupport.hasSourceTitleCorrection(item) }
  var title by remember(item) { mutableStateOf(ScrapeSupport.titleOf(item)) }
  // 一旦文件番号纠正了不同的标题番号，旧年份与外部 ID 很可能属于上一次错误刮削；
  // 不预填它们，避免远程检索被精确拉回错误影片。用户仍可手动补回。
  var year by remember(item) {
    mutableStateOf(if (sourceCorrected) "" else item.ProductionYear?.toString().orEmpty())
  }
  var imdb by remember(item) {
    mutableStateOf(if (sourceCorrected) "" else providerIdOf(item, "imdb"))
  }
  var tmdb by remember(item) {
    mutableStateOf(if (sourceCorrected) "" else providerIdOf(item, "tmdb"))
  }
  var tvdb by remember(item) {
    mutableStateOf(if (sourceCorrected) "" else providerIdOf(item, "tvdb"))
  }

  var searching by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var results by remember { mutableStateOf<List<EmbyRemoteSearchResult>?>(null) }
  /** 选中候选项后先弹确认框，这里暂存待应用的那个结果 */
  var pending by remember { mutableStateOf<EmbyRemoteSearchResult?>(null) }
  /** 一键刮削的二次确认：会覆盖现有元数据，必须阻断一次 */
  var autoConfirm by remember { mutableStateOf(false) }
  // 用户可以在设置里关掉这次确认（默认开）
  val oneTapConfirm = rememberOneTapScrapeConfirm()

  /**
   * 表单 → 检索参数。手搜与一键刮削共用同一个构造，
   * 保证「用户在抽屉里看到并改过的内容」就是实际发出去的内容。
   */
  fun buildLookup() = EmbyItemLookupInfo(
    // 发出去的也再收一次番号：用户可能在里面又敲回了完整片名
    // （输入框允许自由编辑，这里不能假设内容一定干净）。
    Name = EmbyTitleCode.of(title) ?: title.ifBlank { item.Name },
    Year = year.toIntOrNull(),
    ProviderIds = buildMap {
      if (imdb.isNotBlank()) put("Imdb", imdb.trim())
      if (tmdb.isNotBlank()) put("Tmdb", tmdb.trim())
      if (tvdb.isNotBlank()) put("Tvdb", tvdb.trim())
    }.ifEmpty { null },
    // 剧集按季号 / 集号帮服务器定位，不然整部剧的同名集会一起返回
    ParentIndexNumber = item.ParentIndexNumber,
    IndexNumber = item.IndexNumber,
  )

  fun search() {
    if (itemId == null) return
    scope.launch {
      searching = true
      errorText = null
      viewModel.remoteSearchMetadata(
        server = server,
        searchType = remoteSearchTypeOf(item),
        itemId = itemId,
        lookup = buildLookup(),
      ).onSuccess { results = it }
        .onFailure { errorText = it.message ?: "搜索失败" }
      searching = false
    }
  }

  /**
   * 一键刮削：按表单当前内容检索，取第一个候选直接应用，跳过「挑候选」这一步。
   *
   * 与主菜单版 `runOneTapScrape` 是同一条链路（同一套代际令牌 + 回读刷新），
   * 唯一区别是检索词取自**用户可能在抽屉里改过的表单**，而非条目原名 ——
   * 会打开这个抽屉的人，多半正是因为原名认错了要手动纠正。
   * 失败只落在 errorText 上（留在抽屉里可继续改），成功才关抽屉。
   */
  fun runAutoScrape() {
    val id = itemId ?: return
    autoConfirm = false
    scope.launch {
      searching = true
      errorText = null
      // 令牌在发请求之前领：连点两次时后者作废前者的在途回读
      val token = viewModel.beginScrapeRefresh(id)
      val res = viewModel.remoteSearchMetadata(
        server = server,
        searchType = remoteSearchTypeOf(item),
        lookup = buildLookup(),
        itemId = id,
      )
      searching = false
      val best = res.getOrNull()?.firstOrNull()
      if (best == null) {
        errorText = res.exceptionOrNull()
          ?.let { "搜索失败：${it.message ?: "未知错误"}" }
          ?: "没有找到匹配的元数据，可改标题 / 年份再试"
        return@launch
      }
      val ok = viewModel.applyRemoteSearchResult(server, id, best, replaceAllImages = false)
      Toast.makeText(
        context,
        if (ok) "已刮削：${truncateForToast(best.Name ?: "匹配结果")}"
        else "刮削失败，可能需要管理员权限",
        Toast.LENGTH_LONG,
      ).show()
      if (ok) {
        val fresh = viewModel.loadFreshItemAfterScrape(server, id, token, item)
        if (fresh != null && viewModel.isScrapeRefreshCurrent(id, token)) onApplied(fresh)
        onDismissRequest()
      }
    }
  }

  // 选中候选项后先确认，再真的应用
  val pendingResult = pending
  if (pendingResult != null) {
    EmbyIdentifyApplyDialog(
      result = pendingResult,
      onDismissRequest = { pending = null },
      onConfirm = { replaceImages ->
        val id = itemId
        pending = null
        results = null
        if (id != null) {
          // ⭐ 领令牌要在发请求**之前**：用户连着刮两次时，第二次一领号，
          // 第一次的在途回读就作废，不能让旧结果覆盖新结果。
          val token = viewModel.beginScrapeRefresh(id)
          scope.launch {
            val ok = viewModel.applyRemoteSearchResult(
              server = server,
              itemId = id,
              result = pendingResult,
              replaceAllImages = replaceImages,
            )
            Toast.makeText(
              context,
              if (ok) "已应用识别结果，稍后自动更新卡片" else "应用失败，可能需要管理员权限",
              Toast.LENGTH_LONG,
            ).show()
            if (ok) {
              // 服务器是后台写库：立刻 GET 很可能拿到旧条目。
              // 延迟 + 有限重试；失败 / 超时 / 被取代时返回 null，卡片保持原样，
              // 用户仍可手动下拉刷新。
              val fresh = viewModel.loadFreshItemAfterScrape(server, id, token, item)
              if (fresh != null && viewModel.isScrapeRefreshCurrent(id, token)) {
                onApplied(fresh)
              }
              onDismissRequest()
            }
          }
        }
      },
    )
    return
  }

  val list = results
  if (list != null) {
    EmbyIdentifyResultDialog(
      results = list,
      onDismissRequest = { results = null },
      onPick = { result -> pending = result },
    )
    return
  }

  EmbyActionSheet(
    title = "刮削元数据",
    onDismissRequest = onDismissRequest,
    confirmLabel = "搜索",
    onConfirm = ::search,
    confirmEnabled = !searching,
    dismissLabel = null,
  ) {
      // 外层 Box：搜索时把转圈叠在表单正中。
      // 之前转圈排在长表单的最后一项，等于贴在抽屉最底下，用户根本看不见。
      Box(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
      ) {
        // 把文件路径亮出来：刮削刮错了最常见的原因就是文件名本身不对，
        // 用户能在这里一眼看到服务器实际拿到的是什么
        item.Path?.takeIf { it.isNotBlank() }?.let { path ->
          Text(
            text = "路径：$path",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(10.dp))
        }
        Text(
          text = "标题框会优先从文件名提取番号，认不出时按原名检索。" +
            "ID 留空不参与匹配，填写后优先按 ID 精确匹配",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // 一键刮削：按下面填的内容自动取相关度第一条，省去「搜 → 从候选里挑」两步。
        // 放在表单顶部而不是末尾 —— 表单有 420dp 高度上限，放末尾要滚动才看得见。
        TextButton(
          onClick = { if (oneTapConfirm) autoConfirm = true else runAutoScrape() },
          enabled = !searching && itemId != null,
          contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
        ) {
          Icon(
            Icons.Default.AutoFixHigh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("一键刮削")
        }
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("标题 / 番号") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(value = year, onValueChange = { year = it.filter(Char::isDigit) }, label = { Text("年份") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(value = imdb, onValueChange = { imdb = it }, label = { Text("IMDb Id") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(value = tmdb, onValueChange = { tmdb = it }, label = { Text("TheMovieDb Id") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(value = tvdb, onValueChange = { tvdb = it }, label = { Text("TheTVDB Id") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        // 「是否替换图片」不在这里问 —— 放到选中候选后的确认框里，跟具体的那一部一起决定
        // 出错要说得清：空结果 = 真没匹配上，报错 = 权限或元数据源没配
        errorText?.let {
          Text(
            text = it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
      // 转圈叠在表单正中（matchParentSize 让它铺满上面那一列的高度）
      if (searching) {
        Box(
          modifier = Modifier.matchParentSize(),
          contentAlignment = Alignment.Center,
        ) {
          // ⚠️ 这里必须显式给基准尺寸（同 `EmbySectionHeader` 那批 Yamby 动画的坑）：
          //   恐龙 / 蜜蜂等的**内容只占画布五六成**（恐龙实测画布 300×300，
          //   图形只有 160×232）⇒ 默认 40dp 画布下恐龙实际只有 21dp 宽，
          //   跟旁边 44dp 高的输入框一比就像个小点。
          //   抽屉里是独立一块的加载态（不是行内微指示器），按 64dp 给；
          //   仍会乘「外观 → 加载动画 → 大小」的缩放系数。
          app.marlboroadvance.mpvex.ui.theme.AppLoadingIndicator(size = 64.dp, tint = Color.White)
        }
      }
      }
  }

  // 一键刮削的二次确认叠在抽屉之上：抽屉不关，用户取消后还能接着改标题再试
  if (autoConfirm) {
    AlertDialog(
      onDismissRequest = { autoConfirm = false },
      title = { Text("一键刮削") },
      text = {
        Text(
          "将按「${EmbyTitleCode.of(title) ?: title.ifBlank { item.Name }}」" +
            "自动取最佳匹配并写入元数据。\n这会覆盖现有元数据，确定继续？",
        )
      },
      confirmButton = {
        TextButton(onClick = { runAutoScrape() }) { Text("刮削") }
      },
      dismissButton = {
        TextButton(onClick = { autoConfirm = false }) { Text("取消") }
      },
    )
  }
}

/**
 * 应用识别结果前的最后一道确认。
 *
 * 「替换现有图片」默认**打开**：既然是重新识别，多数情况下就是要连新刮到的那套
 * 海报一起换掉；关掉则只更新文字信息，保留现有封面（自己上传过的图尤其需要关掉）。
 */
@Composable
private fun EmbyIdentifyApplyDialog(
  result: EmbyRemoteSearchResult,
  onDismissRequest: () -> Unit,
  onConfirm: (replaceAllImages: Boolean) -> Unit,
) {
  var replaceImages by remember { mutableStateOf(true) }
  val provider = result.SearchProviderName?.takeIf { it.isNotBlank() } ?: "元数据源"
  val title = result.Name ?: ""

  EmbyActionSheet(
    title = "应用识别结果",
    onDismissRequest = onDismissRequest,
    confirmLabel = "确定",
    onConfirm = { onConfirm(replaceImages) },
  ) {
      Column {
        Text(
          text = "确定要应用${provider}的《${title}》？",
          style = MaterialTheme.typography.bodyMedium,
        )
        if (result.ProductionYear != null) {
          Text(
            text = "年份：${result.ProductionYear}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { replaceImages = !replaceImages }
            .padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "替换现有图片",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
          )
          Switch(checked = replaceImages, onCheckedChange = { replaceImages = it })
        }
        Text(
          text = "关闭则只更新文字信息，保留现有封面",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
  }
}

@Composable
private fun EmbyIdentifyResultDialog(
  results: List<EmbyRemoteSearchResult>,
  onDismissRequest: () -> Unit,
  onPick: (EmbyRemoteSearchResult) -> Unit,
) {
  EmbyActionSheet(
    title = "选择匹配结果",
    onDismissRequest = onDismissRequest,
  ) {
    if (results.isEmpty()) {
      Text(
        "没有找到匹配的结果",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier
          .fillMaxWidth()
          .height(380.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(results) { result ->
          Column(modifier = Modifier.fillMaxWidth()) {
            Card(
              onClick = { onPick(result) },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
              if (result.ImageUrl.isNullOrBlank()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                  Icon(
                    Icons.Default.Movie,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                  )
                }
              } else {
                EmbyImage(
                  url = result.ImageUrl,
                  contentDescription = null,
                  modifier = Modifier.fillMaxSize(),
                  contentScale = ContentScale.Crop,
                  maxWidth = 300,
                )
              }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = result.Name ?: "",
              style = MaterialTheme.typography.bodySmall,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = listOfNotNull(
                result.ProductionYear?.toString(),
                result.SearchProviderName,
              ).joinToString(" · "),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

// 检索类型 / 外部 ID 读取已收敛到 ScrapeSupport，手动与批量刮削共用同一份口径。
private fun remoteSearchTypeOf(item: EmbyItem): String = ScrapeSupport.remoteSearchTypeOf(item)
private fun providerIdOf(item: EmbyItem, key: String): String = ScrapeSupport.providerIdOf(item, key)

/** 供列表项长按判断：这个条目是不是「有元数据的媒体」（文件夹另有自己的菜单） */
fun isMediaItem(item: EmbyItem): Boolean =
  item.Type !in listOf("Folder", "CollectionFolder", "UserView", "BoxSet")
