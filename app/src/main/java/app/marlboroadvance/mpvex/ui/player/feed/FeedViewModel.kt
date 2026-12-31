package app.marlboroadvance.mpvex.ui.player.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.marlboroadvance.mpvex.domain.dislike.DislikeKey
import app.marlboroadvance.mpvex.domain.dislike.DislikeMark
import app.marlboroadvance.mpvex.domain.dislike.DislikeRepository
import app.marlboroadvance.mpvex.domain.emby.EmbyRepository
import app.marlboroadvance.mpvex.preferences.BrowserPreferences
import app.marlboroadvance.mpvex.ui.player.HDRFormat
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.koin.java.KoinJavaComponent.get

/** 服务端分页时每页多少条 */
private const val PAGE_SIZE = 30

/** 滑到倒数第几条时就去把下一页拉下来 */
private const val LOAD_MORE_THRESHOLD = 5

/** 「能直接播」的条目类型，与媒体库页筛选可播放条目的口径保持一致 */
private val PLAYABLE_TYPES = listOf("Movie", "Episode", "Video", "MusicVideo", "TvProgram")

/** 超短视频的时长上限（毫秒，含本数）：时长不超过 3 秒的片子播完后延迟 3 秒再切下一条 */
internal const val ULTRA_SHORT_MAX_MS = 3_000L

/** 超短视频播完后停留的秒数（延迟切换的等待时长） */
private const val ULTRA_SHORT_END_DELAY_SEC = 3

/**
 * 视界流（仿抖音竖屏上下滑连播）的状态容器。
 *
 * ── 与 Flutter 版的关键差异，写在最前面 ──
 * mpv-android 的 MPVLib 是**进程级单例**（`MPVLib.create` / `destroy` 全局一份），
 * 一个进程内不可能同时存在两个解码实例。Flutter 版是靠多实例播放内核建多条
 * 「前后各预加载 1 条」（`_preloadRange = 1`），这套在这里**物理上做不到**。
 *
 * 所以本页的取舍是：
 * - **保留滑动窗口的语义**：仍然维护 ±1 的邻居范围，窗口内的条目保持地址可用、
 *   窗口外的被划出去（见 [warmRange]）；只是「预加载」降级为地址与元数据层面，
 *   真正的解码缓冲必须等它成为当前条目才有；
 * - **换片即用**：相邻条目的直连地址在进入时就已经算好，滑动过去不需要再走
 *   网络解析，这就是这套补偿能拿到的主要收益。
 *
 * 分页加载是真的（[maybeLoadMore]），接近队尾时继续向服务端要下一页随机条目。
 */
class FeedViewModel(
  initialItems: List<FeedItem>,
  private val embyRepository: EmbyRepository,
  /** 媒体库 Id；为空表示跨库随机，届时无法续拉下一页 */
  private val libraryId: String?,
  /** 只随机收藏条目（与媒体库工具行上的「随机播放收藏」同义） */
  private val favoritesOnly: Boolean,
  private val dislikeRepository: DislikeRepository,
) : ViewModel() {

  /** 播放队列。整个列表是可观察的，追加下一页会直接反映到 UI 上的计数。 */
  val items = mutableStateListOf<FeedItem>().apply { addAll(initialItems) }

  /** 当前下标。`-1` 表示队列是空的（进页面就应该 finish，这里是兜底状态）。 */
  var index by mutableIntStateOf(if (initialItems.isEmpty()) -1 else 0)

  // ── 播放状态：由 Activity 收到 mpv 事件后写进来 ──
  var positionSec by mutableDoubleStateOf(0.0)
  var durationSec by mutableDoubleStateOf(0.0)
  var paused by mutableStateOf(false)
  var buffering by mutableStateOf(false)
  var controlsVisible by mutableStateOf(true)
  var landscape by mutableStateOf(false)

  /**
   * 当前条目的片源 HDR 格式（混合内核两条路径都会写进来）。
   *
   * 由 [VerticalFeedActivity] 按当前负责内核同步：ExoPlayer 路径取 `Format.colorInfo`，
   * mpv 路径取 [FeedHdrFormatDetector] 的识别结果。SDR / UNKNOWN 时 UI 不显示徽标。
   */
  var hdrFormat by mutableStateOf(HDRFormat.UNKNOWN)

  /**
   * 本队列的播放内核模式（见 [FeedKernelMode]）。
   *
   * 默认 [FeedKernelMode.AUTO] = 原有行为。用户在控制栏的内核控件上单击后进入
   * 「固定内核」模式：Activity 侧据此把本队列后续条目直接交给所选内核并禁用自动回退。
   * 只活在本次播放会话，不持久化。
   */
  var kernelMode by mutableStateOf(FeedKernelMode.AUTO)

  /**
   * 每个下标对应的失败原因。
   *
   * 留着是为了在画面上给一句人话 + 重试，而不是让用户对着黑屏干等 ——
   * 这是从 Flutter 版 `_initErrors` 原样搬过来的思路。
   */
  val errors = mutableStateMapOf<Int, String>()

  /** 底部那条「低调提示条」的文案，几秒后自动清掉 */
  var hint by mutableStateOf<String?>(null)
  private var hintJob: Job? = null

  /**
   * 换片令牌：每次要加载新片 +1。
   *
   * Activity 侧用 LaunchedEffect(playToken) 观察它并据此调用 playFile，
   * 这样「UI 要换片」和「真正下发 loadfile」解耦，ViewModel 不需要持有 View。
   */
  var playToken by mutableIntStateOf(0)
    private set

  /** 当前是否有下一页可续拉 */
  private var exhausted = false
  private var loadingMore = false
  private var nextStartIndex = initialItems.size

  val current: FeedItem? get() = items.getOrNull(index)
  val hasNext: Boolean get() = index in 0 until items.lastIndex
  val hasPrev: Boolean get() = index > 0

  // ⚠️ 这三个字段**必须声明在 `init` 之前**。
  // Kotlin 的属性初始化与 `init` 块**严格按源码顺序**执行：
  // 之前它们写在文件末尾、而 `init` 在最前面，于是 `init` 里的 `syncDislike()`
  // 去写一个还没初始化的 `mutableStateOf` ⇒ 后台字段是 null ⇒
  // `NullPointerException: ... ParcelableSnapshotMutableState.setValue on a null object reference`
  // —— **一进视界流 Activity 就崩**（构造 ViewModel 就挂）。编译器对这种顺序问题一声不响。

  /** 当前条目的「不喜欢」记录（null = 未标记）。 */
  var currentDislike by mutableStateOf<DislikeMark?>(null)
    private set

  /** 工具栏那颗「不喜欢」按钮是否显示（对应设置页的「视界流按钮」开关）。 */
  var showDislike by mutableStateOf(true)
    private set

  /**
   * 本批条目是否绑定 Emby 条目。
   *
   * 收藏与「不喜欢」都要拿 `itemId` 回服务器读改写，没有库 Id 就无从下手。
   * 网盘视界流（[libraryId] == null，见 `NetworkFeedLauncher.launch`）不绑定 ——
   * 那两个按钮点了只会弹「操作失败」，与其留着不如不显示。
   */
  val embyBound: Boolean get() = libraryId != null

  /** 当前条目的 key。null = 拿不到 serverId ⇒ 按钮隐藏。 */
  private var dislikeKey: DislikeKey? = null

  init {
    // 进页面先把当前这条的状态取好（O(1) 内存查找），按钮首帧就是对的
    syncDislike()
    observeDislikeChanges()
    observeDislikeVisibility()
    // 服务器是异步就绪的：初次 syncDislike() 时可能还没连上，
    // 这里补一次「连上之后」的重算，否则按钮会一直不出现。
    viewModelScope.launch {
      embyRepository.currentServer.collect { syncDislike() }
    }
  }

  /** 订阅设置页的「视界流按钮」开关，中途改了也能立刻生效。 */
  private fun observeDislikeVisibility() {
    val prefs = runCatching { get<BrowserPreferences>(BrowserPreferences::class.java) }.getOrNull()
      ?: return
    viewModelScope.launch {
      prefs.dislikeShowInFeed.changes().collect { showDislike = it }
    }
  }

  /**
   * ±1 的邻居窗口（即 Flutter 版的 `_cacheRange`）。
   *
   * 返回值只用来驱动「保持地址可用」这件事：窗口内外的条目在数据结构上没有区别
   * —— emby 的直连地址是一次性算好的，不需要再second请求。窗口语义保留是为了
   * 将来若换成多实例内核时，这里就是「该预创建 / 该释放」的唯一切面。
   */
  fun warmRange(): IntRange {
    if (index < 0) return IntRange.EMPTY
    return (index - 1).coerceAtLeast(0)..(index + 1).coerceAtMost(items.lastIndex)
  }

  fun goNext(): Boolean {
    if (!hasNext) {
      maybeLoadMore()
      return false
    }
    maybeLoadMore()
    moveTo(index + 1)
    return true
  }

  fun goPrev(): Boolean {
    if (!hasPrev) return false
    moveTo(index - 1)
    return true
  }

  // ── 超短视频（≤3 秒）播完的延迟切换 ──
  // 时长不超过 3 秒（含 1/2/3 秒）的片子播完后停留 3 秒再自动切下一条，
  // 更长的片子维持原有「播完立即切」。等待期间 FeedScreen 悬浮胶囊显示倒计时；
  // 点胶囊或手动上滑都可立即切走 —— 换页（moveTo）一律取消等待，不留残留定时器。

  /** 延迟切换的倒计时剩余秒数，0 = 不在等待期 */
  var ultraShortCountdownSec by mutableIntStateOf(0)
    private set

  /** 是否正在等待延迟切换（驱动悬浮倒计时卡片） */
  val ultraShortWaiting: Boolean get() = ultraShortCountdownSec > 0

  private var endDelayJob: Job? = null

  /**
   * 播放结束的统一分流入口（两内核的播完检测都汇聚到这里）：
   * 超短视频先等 [ULTRA_SHORT_END_DELAY_SEC] 秒（可被用户随时打断），
   * 其余片子立即 [goNext]。没有下一条时留在原地（由 [goNext] 自己处理）。
   */
  fun onPlaybackEnded(durationMs: Long) {
    if (endDelayJob?.isActive == true) return
    // 最后一条：留在原地（goNext 顺带尝试续拉下一页），不倒计时
    if (!hasNext) {
      goNext()
      return
    }
    if (durationMs <= 0L || durationMs > ULTRA_SHORT_MAX_MS) {
      goNext()
      return
    }
    ultraShortCountdownSec = ULTRA_SHORT_END_DELAY_SEC
    endDelayJob = viewModelScope.launch {
      while (ultraShortCountdownSec > 0) {
        delay(1000L)
        ultraShortCountdownSec--
      }
      endDelayJob = null
      goNext()
    }
  }

  /** 取消延迟等待并复位倒计时（手动划走 / 点胶囊跳过 / 重载时调用） */
  fun cancelUltraShortWait() {
    endDelayJob?.cancel()
    endDelayJob = null
    ultraShortCountdownSec = 0
  }

  /**
   * 挪到新下标。
   *
   * 这里**不能**给 [playToken] 加一 —— 换页时真正该做的是让实例池把相邻那条准备好
   * （`ExoPlayerPool.onPageChanged`），而 playToken 一旦变化，Activity 侧会走
   * `reloadCurrent` 把这一槽的实例释放重建，刚攒好的缓冲全没了，「滑过去就有画面」
   * 也就无从谈起。令牌只服务于「重载当前这条」这一件事。
   */
  private fun moveTo(newIndex: Int) {
    if (newIndex == index || newIndex !in items.indices) return
    // 任何换页都取消延迟等待：手动划走后绝不能再被残留的定时器拽去下一条
    cancelUltraShortWait()
    index = newIndex
    positionSec = 0.0
    // 换片：旧片的 HDR 标识立刻撤掉，等新片（任一内核）识别结果到位再填回来
    hdrFormat = HDRFormat.UNKNOWN
    // 「不喜欢」状态与换页**同帧**完成：按钮不会先亮后暗。
    syncDislike()
    // durationSec / buffered / paused **刻意不在这里归零**。
    // 归零会让底部进度条在一帧之内从「滑块」塌成「一条细线」，下一拍心跳再把它撑
    // 回来 —— 一缩一放就是用户看到的「每切一条进度条就闪一次」。这一条的真实状态
    // 往往就在旁边的实例上（相邻页早就 prepared 好了），由 Activity 在翻页的同一帧
    // 里用 [applySnapshot] 覆盖；真的拿不到实例时也由它统一清回加载态。
  }

  /**
   * 用一份实例快照覆盖播放状态（翻页时由 Activity 在同一帧内调用）。
   *
   * [snapshot] 为 null 表示这一页还没有实例 —— 此时把状态清回「未知」，UI 显示加载态。
   * 这条路径只在「滑到一条还没准备好的新页」时走到，是不可避免的那一小段等待。
   */
  internal fun applySnapshot(snapshot: FeedPlaybackSnapshot?) {
    if (snapshot == null) {
      durationSec = 0.0
      positionSec = 0.0
      buffered = false
      paused = false
      return
    }
    durationSec = snapshot.durationMs / 1000.0
    positionSec = snapshot.positionMs / 1000.0
    paused = !snapshot.playing
    buffered = snapshot.frameVisible
    // 画面已经真的上屏 ⇒ 之前那条「无法播放 / 容器不认识」必然已经过期。
    // 典型来源：相邻页预加载失败、旧实例的迟到回调、或容器错误发生时其实仍有画面。
    // 不在这里清掉的话，错误卡片会永久叠在一条正常播放的视频上。
    if (snapshot.frameVisible) errors.remove(index)
  }

  /**
   * Pager 翻页到这里时反过来通知 ViewModel —— 与 [goNext] / [goPrev] 的区别只在于
   * **触发方不同**：那两个是「播完了自动走」，这个是「人手动滑走了」。
   *
   * 幂等很重要：UI 侧存在「页码变化 → 写回下标」和「下标变化 → 滚到该页」两条
   * 互相反馈的路径，一旦这个方法不是幂等的，两个 LaunchedEffect 就会互相打起来。
   */
  fun syncFromPager(newIndex: Int) {
    if (newIndex in items.indices && newIndex != index) moveTo(newIndex)
    // 手动滑的时候不会经过 goNext，续拉的触发点得自己补上
    if (newIndex >= items.lastIndex - 3) maybeLoadMore()
  }

  /** 重载当前视频前记下的进度，重载完要跳回去 */
  var reloadSeekSec by mutableDoubleStateOf(0.0)
    private set

  /**
   * 取走「重载前的位置」并清零。
   *
   * 一次性消费很重要：不清零的话，下一次正常换片也会被强行跳到这次记下的进度上。
   */
  fun consumeReloadSeek(): Double {
    val v = reloadSeekSec
    reloadSeekSec = 0.0
    return v
  }

  /**
   * 当前这条是不是**已经真正把帧画到屏幕上了** —— 加载态的结束判据。
   *
   * 这个判据被试错着往后挪过两次，每一次「晚一点撤」都会好一点，原因值得记住：
   * 1. 内核 `STATE_READY` 只是「解码器建好了、缓冲够了」，早于任何一帧；
   * 2. `Player.Listener.onRenderedFirstFrame` 是「这一帧**交给了输出面**」，
   *    而 TextureView 还得再走一遍自己的绘制流程才把像素显示出来。
   * 所以真正的判据是**帧真的画到了那块 TextureView 上**
   * （`SurfaceTextureListener.onSurfaceTextureUpdated`，见 `ExoPlayerPool.frameOnScreen`）。
   * 判据早一步，用户看到的就是「转圈消失 → 黑屏 → 画面浮现」那一下闪烁。
   */
  var buffered by mutableStateOf(false)

  fun requestReload() {
    // 重载 = 重新看这一条，挂着的延迟切换必须先取消，否则看到一半被拽走
    cancelUltraShortWait()
    val keep = positionSec
    reloadSeekSec = if (keep > 1.0) keep else 0.0
    errors.remove(index)
    positionSec = 0.0
    durationSec = 0.0
    buffered = false
    hdrFormat = HDRFormat.UNKNOWN
    playToken++
  }

  /**
   * 接近队尾时续拉下一页。
   *
   * 服务端 `SortBy=Random` 是每次请求独立随机，同一 offset 段不会重复。
   * 拉回来的条目按 Id 去重后追加 —— 去重是必须的：连续两次随机抽出同一条的情况
   * （尤其小库）很常见，重复条目会让用户以为「这条刚刚刷过了」。
   */
  private fun maybeLoadMore() {
    if (exhausted || loadingMore || libraryId == null) return
    if (index < items.lastIndex - LOAD_MORE_THRESHOLD) return
    loadingMore = true
    viewModelScope.launch {
      runCatching {
        val server = embyRepository.ensureLoggedIn(embyRepository.awaitCurrentServer())
          ?: return@runCatching
        val result = embyRepository.getItems(
          server = server,
          parentId = libraryId,
          includeItemTypes = PLAYABLE_TYPES,
          sortBy = "Random",
          sortOrder = "Ascending",
          startIndex = nextStartIndex,
          limit = PAGE_SIZE,
          recursive = true,
          mediaTypes = listOf("Video"),
          isFolder = false,
          isFavorite = if (favoritesOnly) true else null,
        )
        val existing = items.mapTo(HashSet()) { it.itemId }
        val added = result.Items.mapNotNull { item ->
          val id = item.Id ?: return@mapNotNull null
          if (id in existing) return@mapNotNull null
          // 用工厂而不是逐字构造：容器 / 编码这两个元数据决定「起播时该用哪个内核」，
          // 漏掉不会报错，只会让用户多等两轮失败 —— 正是最容易一直漏的那种。
          feedItemOf(
            item = item,
            title = item.Name ?: "未命名",
            url = embyRepository.videoStreamUrl(server, id, static = true),
          )
        }
        nextStartIndex += result.Items.size
        if (result.Items.isEmpty() || added.isEmpty()) exhausted = true
        items.addAll(added)
      }.onFailure {
        // 续拉失败不影响当前播放：既不提示也不重试，用户滑到尽头自然停住
        exhausted = true
      }
      loadingMore = false
    }
  }

  /**
   * 收藏 / 取消收藏：乐观更新 → 请求 → 用服务端状态校正，失败回滚。
   *
   * 与 Flutter 版 `_toggleEmbyFavorite` 同一套节律：先改 UI 让点击有即时反馈，
   * 再拿服务器的真实结果盖上去。
   */
  fun toggleFavorite() {
    val idx = index
    val item = items.getOrNull(idx) ?: return
    val target = !item.isFavorite
    items[idx] = item.copy(isFavorite = target)
    viewModelScope.launch {
      val result = runCatching {
        val server = embyRepository.ensureLoggedIn(embyRepository.awaitCurrentServer())
          ?: error("未连接到服务器")
        embyRepository.setFavorite(server, item.itemId, target)
      }
      val confirmed = result.getOrNull()?.IsFavorite
      if (confirmed == target) {
        showHint(target.toStringForHint())
      } else {
        // 回滚
        items.getOrNull(idx)?.let { items[idx] = it.copy(isFavorite = !target) }
        showHint("操作失败：${result.exceptionOrNull()?.message ?: "服务器未接受"}")
      }
    }
  }

  private fun Boolean.toStringForHint() = if (this) "已加入收藏" else "已取消收藏"

  // ────────────────────────── 标记为不喜欢 ──────────────────────────

  /** 换页时同步「不喜欢」状态。O(1) 内存查找，不查库、不起协程。 */
  private fun syncDislike() {
    val item = items.getOrNull(index)
    val server = embyRepository.currentServer.value
    val key = if (item == null || server == null) null else DislikeKey(server.id, item.itemId)
    dislikeKey = key
    currentDislike = key?.let { dislikeRepository.markOf(it) }
  }

  /** 单击「不喜欢」：切换标记。**永不弹框**（弹框会挡住竖屏画面）。 */
  fun toggleDislike() {
    val key = dislikeKey
    // 同 mpv / GSY：拿不到 key 必须给个说法，不能静默 return
    // （用户点按钮什么都没发生，只会以为功能坏了）
    if (key == null) {
      showHint(app.marlboroadvance.mpvex.ui.player.DislikePlayerActions.UNAVAILABLE_MESSAGE)
      return
    }
    val item = items.getOrNull(index) ?: return
    if (dislikeRepository.isDisliked(key)) {
      dislikeRepository.unmark(key)
      showHint("已取消标记")
    } else {
      dislikeRepository.mark(key, item.title, reason = null, imageUrl = feedImageUrl(item))
      showHint("已标记为不喜欢")
    }
    currentDislike = dislikeRepository.markOf(key)
  }

  /**
   * 长按「不喜欢」：保存备注。
   *
   * **保存备注本身就算标记** —— 用户主动写了「剧情烂」却发现还得再点一下才生效，
   * 是很别扭的两步（与 mpv / GSY 侧同一个语义）。
   */
  fun saveDislikeRemark(reason: String) {
    val key = dislikeKey ?: return
    val item = items.getOrNull(index) ?: return
    val trimmed = reason.trim()
    dislikeRepository.mark(key, item.title, reason = trimmed, imageUrl = feedImageUrl(item))
    showHint(if (trimmed.isEmpty()) "已标记为不喜欢" else "备注已保存")
    currentDislike = dislikeRepository.markOf(key)
  }

  /** 长按弹框的初始值 = 上次写的备注。 */
  fun currentDislikeReason(): String = currentDislike?.reason.orEmpty()

  /**
   * 缩略图地址。管理页要显示封面，标的时候顺手存下来，省得管理页再联网查。
   * 拿不到服务器就算了 —— 那一列显示占位图，不影响功能。
   */
  private fun feedImageUrl(item: FeedItem): String? =
    embyRepository.currentServer.value?.let { embyRepository.imageUrl(it, item.itemId) }

  /**
   * 外部（详情页 / 管理页 / 另两个播放器）改了同一条的状态时，视界流按钮跟着变。
   *
   * 刻意**不**按 key 过滤：过滤后仍要读完整列表才能找到匹配项，
   * 而列表就在内存里，读全量是零 IO 的。
   */
  private fun observeDislikeChanges() {
    viewModelScope.launch {
      dislikeRepository.all.collect {
        syncDislike()
      }
    }
  }

  /** 弹一条看得见但不抢戏的提示，[keep] 毫秒后自动消失 */
  fun showHint(text: String, keep: Long = 3000L) {
    hintJob?.cancel()
    hint = text
    hintJob = viewModelScope.launch {
      delay(keep)
      hint = null
    }
  }

  /** 当前这条是否正在经历失败（画面上据此画错误态而不是转圈） */
  fun errorOf(idx: Int): String? = errors[idx]

  companion object {
    fun factory(
      initialItems: List<FeedItem>,
      embyRepository: EmbyRepository,
      libraryId: String?,
      favoritesOnly: Boolean,
      dislikeRepository: DislikeRepository,
    ) = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T =
        FeedViewModel(initialItems, embyRepository, libraryId, favoritesOnly, dislikeRepository) as T
    }
  }
}
