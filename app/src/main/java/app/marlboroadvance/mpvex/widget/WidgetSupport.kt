package app.marlboroadvance.mpvex.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import app.marlboroadvance.mpvex.MainActivity
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.domain.emby.EmbyClient
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.EmbyRepository
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyDetailScreen
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyLibraryScreen
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.context.GlobalContext
import java.util.Locale

/**
 * 桌面小组件共用的取数 / 出图 / 跳转工具。
 *
 * 三个小组件（继续观看 / 随机发现 / 媒体库概览）跑的是同一套流程：
 * **开后台窗口 → 从 Koin 拿仓库 → 取当前服务器 → 拉数据 → 解缩略图 → 塞 RemoteViews**。
 * 这套流程里每一步都有坑（冷启动时 Koin 可能还没起、服务器可能没配、图可能 404、
 * bitmap 走 binder 有大小上限），所以统一收在这里，免得三份代码各踩一遍、各修一遍。
 *
 * ⚠️ 全部成员都是 `internal`：这是小组件自家的工具，不该被业务层当公共 API 用。
 */
internal object WidgetSupport {
  /** 「换一张」按钮的广播动作（显式广播到 [EmbyDiscoverWidget]，不经过系统分发） */
  const val ACTION_SHUFFLE = "app.marlboroadvance.mpvex.widget.SHUFFLE"

  /** 有效数据超过一页时的翻页间隔 */
  const val FLIP_INTERVAL_MS = 6500

  /**
   * 只有一页内容时用的「不翻页」间隔。
   *
   * `ViewFlipper.setAutoStart` **没有** `@RemotableViewMethod` 注解，走
   * `RemoteViews.setBoolean(..., "setAutoStart", false)` 会在宿主侧抛
   * `ActionException`（插件化宿主里表现为刷不出来，且只在日志里留一行警告，极难排查）。
   * 能安全下发的只有 `setFlipInterval(int)` —— 把它推到 24 天，等价于「停在第一页」。
   */
  const val NO_FLIP_INTERVAL_MS = Int.MAX_VALUE

  /**
   * 统一的后台作用域。
   *
   * `goAsync()` 只给了大约 10 秒的广播窗口，网络请求必须在别的线程跑；
   * `SupervisorJob` 保证三个小组件各自的协程互不牵连。
   */
  fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  /** 一次取数的上下文：仓库 + 当前服务器。两者缺一就整块不渲染。 */
  class Source(val repository: EmbyRepository, val server: EmbyServer)

  /**
   * 取仓库与当前服务器。
   *
   * 小组件跑在 App 进程里，但**冷启动时系统可以先拉 receiver 再走 `Application.onCreate`**，
   * 所以 Koin 可能还没起、服务器列表也可能还是空的 —— 这两种情况一律返回 null，
   * 由调用方保持上一次的画面，绝不能抛异常把进程带崩（`onUpdate` 抛出去就是 ANR）。
   */
  suspend fun source(): Source? {
    val koin = GlobalContext.getOrNull() ?: return null
    val repository = runCatching { koin.get<EmbyRepository>() }.getOrNull() ?: return null
    val server = repository.currentServer.value
      ?: runCatching { repository.getServers().firstOrNull() }.getOrNull()
      ?: return null
    return Source(repository, server)
  }

  // ── 点击跳转：Intent extras 协议 ──
  //
  // 小组件点开的不是「App」，而是 App 里的**某一页**。目标页通过 extras 描述，
  // 由 `MainActivity` 翻译成 nav3 的 `Screen` 压栈（见 [parseScreen] / [parseTab]）。
  //
  // ⚠️ 只传 Id / 标题这类**极小**的数据：Intent 会被写进系统的 PendingIntent 记录，
  //   塞整个 EmbyItem 既过不了 binder 预算，也会在服务端改条目后变成过期快照。
  //   目标页自己重新拉详情，拿到的永远是最新的。

  /** 目标：媒体详情页 */
  const val TARGET_DETAIL = "detail"

  /** 目标：媒体库页（库根，不带下钻） */
  const val TARGET_LIBRARY = "library"

  /** 目标：主界面的某个底部页签（收藏 / 历史…），不是独立路由 */
  const val TARGET_TAB = "tab"

  const val EXTRA_TARGET = "app.marlboroadvance.mpvex.widget.TARGET"
  const val EXTRA_ITEM_ID = "app.marlboroadvance.mpvex.widget.ITEM_ID"
  const val EXTRA_TITLE = "app.marlboroadvance.mpvex.widget.TITLE"
  const val EXTRA_LIBRARY_ID = "app.marlboroadvance.mpvex.widget.LIBRARY_ID"
  const val EXTRA_COLLECTION_TYPE = "app.marlboroadvance.mpvex.widget.COLLECTION_TYPE"
  const val EXTRA_TAB = "app.marlboroadvance.mpvex.widget.TAB"

  /**
   * 构造一个「打开 App 并落到某处」的 PendingIntent。
   *
   * ⚠️ **requestCode 必须在整个 App 内唯一**，不能只在某个小组件内唯一。
   *
   * 原因：`PendingIntent` 的复用判据是 `Intent.filterEquals` + requestCode，而
   * `filterEquals` **比较 action / data / type / component / categories，不比较 extras**。
   * 也就是说同一组件、同一 requestCode、只有 extras 不同的两个 PendingIntent 会被系统
   * 判成「同一个」并互相覆盖 —— 症状是点第 1 行永远打开最后一次写进去的那一页。
   * 所以三个小组件各占一段号段（见各 Provider 里的常量），不要图省事从 0 开始数。
   */
  private fun launch(
    context: Context,
    requestCode: Int,
    configure: Intent.() -> Unit,
  ): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
      // NEW_TASK：从桌面点进来时可能没有任务栈；CLEAR_TOP：App 已在前台时复用它，
      // 而不是再叠一个 MainActivity（叠了以后返回键要按两次才退回桌面）。
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      configure()
    }
    return PendingIntent.getActivity(
      context,
      requestCode,
      intent,
      // IMMUTABLE 是 Android 12+ 的硬性要求；UPDATE_CURRENT 让重复点击复用同一个 PendingIntent
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  /** 只打开 App（首页 / 兜底）。 */
  fun openApp(context: Context, requestCode: Int): PendingIntent = launch(context, requestCode) {}

  /** 打开某个媒体条目的详情页。 */
  fun openDetail(
    context: Context,
    requestCode: Int,
    itemId: String,
    title: String,
    libraryId: String? = null,
  ): PendingIntent = launch(context, requestCode) {
    putExtra(EXTRA_TARGET, TARGET_DETAIL)
    putExtra(EXTRA_ITEM_ID, itemId)
    putExtra(EXTRA_TITLE, title)
    if (!libraryId.isNullOrBlank()) putExtra(EXTRA_LIBRARY_ID, libraryId)
  }

  /** 打开某个媒体库的根页。 */
  fun openLibrary(
    context: Context,
    requestCode: Int,
    libraryId: String,
    title: String,
    collectionType: String? = null,
  ): PendingIntent = launch(context, requestCode) {
    putExtra(EXTRA_TARGET, TARGET_LIBRARY)
    putExtra(EXTRA_LIBRARY_ID, libraryId)
    putExtra(EXTRA_TITLE, title)
    if (!collectionType.isNullOrBlank()) putExtra(EXTRA_COLLECTION_TYPE, collectionType)
  }

  /**
   * 切到主界面的某个底部页签。
   *
   * @param tab `ClassicTab` / `CineTab` 的 ordinal（两者顺序一致：0 首页、1 收藏…）。
   *   这里用 Int 而不是枚举，是为了不让 widget 包依赖 UI 层的枚举 —— 枚举增删时
   *   最多是「点进去落在默认页」，不会编译不过或运行期崩。
   */
  fun openTab(context: Context, requestCode: Int, tab: Int): PendingIntent =
    launch(context, requestCode) {
      putExtra(EXTRA_TARGET, TARGET_TAB)
      putExtra(EXTRA_TAB, tab)
    }

  /** Intent → 页签下标；不是「切页签」请求时返回 null。 */
  fun parseTab(intent: Intent?): Int? {
    if (intent == null || intent.getStringExtra(EXTRA_TARGET) != TARGET_TAB) return null
    val tab = intent.getIntExtra(EXTRA_TAB, -1)
    return tab.takeIf { it >= 0 }
  }

  /**
   * Intent → 目标路由；不是「深链」请求（或参数残缺）时返回 null。
   *
   * 参数残缺一律当作「没有目标」：宁可落到首页，也不要 push 一个 itemId 为空、
   * 打开后满屏报错的详情页。
   */
  fun parseScreen(intent: Intent?): Screen? {
    intent ?: return null
    val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
    return when (intent.getStringExtra(EXTRA_TARGET)) {
      TARGET_DETAIL -> {
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID)?.takeIf { it.isNotBlank() } ?: return null
        EmbyDetailScreen(
          itemId = itemId,
          title = title,
          libraryId = intent.getStringExtra(EXTRA_LIBRARY_ID),
        )
      }

      TARGET_LIBRARY -> {
        val libraryId =
          intent.getStringExtra(EXTRA_LIBRARY_ID)?.takeIf { it.isNotBlank() } ?: return null
        EmbyLibraryScreen(
          libraryId = libraryId,
          title = title,
          collectionType = intent.getStringExtra(EXTRA_COLLECTION_TYPE),
          // 库根页的「当前库」就是它自己：从小组件直接进来的页面，
          // 上一条下钻链不存在，播放上下文必须在这里定下来
          playbackLibraryId = libraryId,
        )
      }

      else -> null
    }
  }

  /**
   * 主动刷新某个小组件。
   *
   * 桌面上没有这个组件时**一条广播都不发** —— 别为了「可能有」去唤醒自己的进程。
   */
  fun refresh(context: Context, provider: Class<out AppWidgetProvider>) {
    val manager = AppWidgetManager.getInstance(context) ?: return
    val ids = manager.getAppWidgetIds(ComponentName(context, provider))
    if (ids.isEmpty()) return
    context.sendBroadcast(
      Intent(context, provider).apply {
        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
      },
    )
  }

  /**
   * 封面小图；取不到就返回 null（调用方退占位底）。
   *
   * 先 Primary 后 Backdrop：剧集条目经常只有背景图、没有竖版海报，
   * 只认 Primary 会让一整排小组件全是灰底。
   *
   * @param width 解码宽度上限。RemoteViews 传 bitmap 走 binder，单次事务约 1MB，
   *   原图（一两千像素）几张就能顶爆并抛 `TransactionTooLargeException`。
   */
  suspend fun thumbnail(server: EmbyServer, item: EmbyItem, width: Int): Bitmap? {
    val id = item.Id?.takeIf { it.isNotBlank() } ?: return null
    val primaryTag = item.ImageTags["Primary"]
    val url = if (primaryTag != null) {
      runCatching {
        EmbyClient.imageUrl(
          server = server,
          itemId = id,
          imageType = "Primary",
          tag = primaryTag,
          maxWidth = width,
        )
      }.getOrNull()
    } else {
      runCatching {
        EmbyClient.imageUrl(
          server = server,
          itemId = id,
          imageType = "Backdrop",
          tag = null,
          maxWidth = width,
        )
      }.getOrNull()
    } ?: return null
    return runCatching { EmbyImageLoader.load(url, width) }.getOrNull()
  }

  /** 条目标题：剧集行显示剧名（集名放在副标题里），电影显示自己的名字 */
  fun titleOf(item: EmbyItem): String =
    item.SeriesName?.takeIf { it.isNotBlank() }
      ?: item.Name?.takeIf { it.isNotBlank() }
      ?: ""

  /** 播放进度百分比（0~100）；时长未知时给 0，进度条整条空着 */
  fun progressPercent(item: EmbyItem): Int {
    val total = item.RunTimeTicks ?: return 0
    if (total <= 0) return 0
    val position = item.UserData?.PlaybackPositionTicks ?: 0L
    return ((position * 100) / total).toInt().coerceIn(0, 100)
  }

  /** 剩余分钟数；时长或进度缺失时返回 null（副标题里就不出现这一段） */
  fun remainingMinutes(item: EmbyItem): Int? {
    val total = item.RunTimeTicks ?: return null
    if (total <= 0) return null
    val position = item.UserData?.PlaybackPositionTicks ?: return null
    // 1 tick = 100ns，因此 1 分钟 = 600_000_000 tick
    val remain = (total - position).coerceAtLeast(0)
    return (remain / TICKS_PER_MINUTE).toInt()
  }

  /**
   * 继续观看的副标题：`S2E5 · 还剩 12 分钟`。
   *
   * 只由「有值的片段」拼成 —— 用固定模板会在缺集号或缺时长时留下
   * `S E · 还剩 分钟` 这种断句，比不显示还难看。
   */
  fun resumeMeta(context: Context, item: EmbyItem): String {
    val parts = ArrayList<String>(2)
    val season = item.ParentIndexNumber
    val episode = item.IndexNumber
    if (item.SeriesName != null && season != null && episode != null) {
      parts += context.getString(R.string.widget_episode_tag, season, episode)
    }
    remainingMinutes(item)?.let { parts += context.getString(R.string.widget_remaining_minutes, it) }
    return parts.joinToString(" · ")
  }

  /** 随机发现的副标题：`2021 · 电影 · ★ 7.8` */
  fun discoverMeta(context: Context, item: EmbyItem): String {
    val parts = ArrayList<String>(3)
    item.ProductionYear?.takeIf { it > 0 }?.let { parts += it.toString() }
    when (item.Type) {
      "Movie" -> parts += context.getString(R.string.widget_type_movie)
      "Series" -> parts += context.getString(R.string.widget_type_series)
    }
    item.CommunityRating?.takeIf { it > 0 }?.let {
      parts += String.format(Locale.US, "★ %.1f", it)
    }
    return parts.joinToString(" · ")
  }

  private const val TICKS_PER_MINUTE = 600_000_000L
}
