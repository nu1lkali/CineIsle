package app.marlboroadvance.mpvex.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import app.marlboroadvance.mpvex.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 桌面小组件：**媒体库概览**。
 *
 * 三个大数字（电影 / 剧集 / 收藏）+ 底部一行「最近添加」。数字是这块组件唯一的主视觉，
 * 底部那行是唯一会变的信息 —— 每次刷新都可能换成别的片子。
 *
 * ## 数字怎么来
 *
 * 不拉全量再数（几千条的库会拉出几十 MB），而是**要一条、读 `TotalRecordCount`**：
 * 服务端在分页响应里直接给出命中总数，`limit = 1` 就够了。
 * 三次请求分别对应电影 / 剧集 / 收藏，互不依赖，任一失败只让那一格显示「—」。
 *
 * ## 为什么失败不清空
 *
 * 跟「继续观看」同一个原则：没网的时候把组件刷成一片空白，比留着上一次的数字更让人困惑。
 * 只有「一台服务器都没有」才进空态 —— 那是真的没东西可显示。
 */
class EmbyStatsWidget : AppWidgetProvider() {
  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    if (appWidgetIds.isEmpty()) return
    val pendingResult = goAsync()
    val appContext = context.applicationContext
    WidgetSupport.scope().launch {
      try {
        val snapshot = load(appContext) ?: return@launch
        val views = build(appContext, snapshot)
        withContext(Dispatchers.Main) {
          appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, views) }
        }
      } catch (_: Throwable) {
        // 保持上一次的画面
      } finally {
        pendingResult.finish()
      }
    }
  }

  override fun onEnabled(context: Context) {
    super.onEnabled(context)
    WidgetSupport.refresh(context, EmbyStatsWidget::class.java)
  }

  /** `null` 表示那一项没取到，界面显示「—」 */
  private class Snapshot(
    /** false = 一台服务器都没配，进空态；true 才是正常渲染 */
    val hasServer: Boolean,
    val badge: String,
    val movies: Int?,
    val series: Int?,
    val favorites: Int?,
    val latest: String?,
    /** 「最近添加」那条本身：点它应该进详情，而不是回首页 */
    val latestItemId: String? = null,
    /** 电影 / 剧集对应的媒体库（服务端没配这类库时为 null，点击退化成打开首页） */
    val moviesLibrary: LibraryRef? = null,
    val seriesLibrary: LibraryRef? = null,
  )

  /** 媒体库的最小身份：跳转只需要 Id / 名字 / 分类三样 */
  private class LibraryRef(val id: String, val title: String, val collectionType: String?)

  companion object {
    /**
     * 点击区的 PendingIntent 号段（200 段）。
     *
     * ⚠️ 号段必须与另外两个小组件错开：`PendingIntent` 复用时不比较 extras，
     * 撞号会让「点电影」跳到最后写进去的那一页（原因见 [WidgetSupport.launch]）。
     */
    private const val MOVIES_REQUEST_CODE = 200
    private const val SERIES_REQUEST_CODE = 201
    private const val FAVORITES_REQUEST_CODE = 202
    private const val LATEST_REQUEST_CODE = 203
    private const val TITLE_REQUEST_CODE = 204

    /** 「收藏」不是独立路由，跳主界面第 2 个页签（两套 UI 的枚举顺序一致） */
    private const val FAVORITES_TAB = 1

    fun refresh(context: Context) {
      WidgetSupport.refresh(context, EmbyStatsWidget::class.java)
    }

    /** 返回 null 表示「这次没取到」——保留上一次的画面；返回空 Snapshot 才是真空态 */
    private suspend fun load(context: Context): Snapshot? {
      val source = WidgetSupport.source()
        ?: return Snapshot(
          hasServer = false,
          badge = "",
          movies = null,
          series = null,
          favorites = null,
          latest = null,
        )
      val repository = source.repository
      val server = source.server

      // 要一条、读总数：TotalRecordCount 是分页响应里的命中数，与 limit 无关
      val movies = runCatching {
        repository.getItems(
          server = server,
          includeItemTypes = listOf("Movie"),
          limit = 1,
          recursive = true,
        ).TotalRecordCount
      }.getOrNull()

      val series = runCatching {
        repository.getItems(
          server = server,
          includeItemTypes = listOf("Series"),
          limit = 1,
          recursive = true,
        ).TotalRecordCount
      }.getOrNull()

      val favorites = runCatching {
        repository.getFavoriteItems(server = server, limit = 1).TotalRecordCount
      }.getOrNull()

      // 「最近添加」既要有名字（显示），也要有 Id（点进去看详情），所以取的是整条
      val latestItem = runCatching { repository.getLatestItems(server, limit = 1).firstOrNull() }
        .getOrNull()
      val latest = latestItem?.let { WidgetSupport.titleOf(it).takeIf { title -> title.isNotBlank() } }

      // 四项全灭说明这次整体没成功（断网 / 服务端挂了），保持旧画面比刷成三个「—」好
      if (movies == null && series == null && favorites == null && latest == null) return null

      // 「点数字进对应的库」需要库 Id，而 Id 只有 `/Users/{uid}/Views` 知道 ——
      // 统计口径是**全服**的，没有「全服电影页」这种路由，所以退一步：
      // 找服务端上的第一个电影库 / 剧集库，点进去看那一库的内容。
      // 这类库不存在（或这次没查到）时保持 null，点击退化成打开首页，不会跳到错的地方。
      val folders = runCatching { repository.getVirtualFolders(server) }.getOrDefault(emptyList())
      fun libraryOf(collectionType: String): LibraryRef? =
        folders.firstOrNull { it.CollectionType?.equals(collectionType, ignoreCase = true) == true }
          ?.let { folder ->
            folder.Id?.takeIf { it.isNotBlank() }?.let { id ->
              LibraryRef(id = id, title = folder.Name.orEmpty(), collectionType = folder.CollectionType)
            }
          }

      return Snapshot(
        hasServer = true,
        badge = server.name,
        movies = movies,
        series = series,
        favorites = favorites,
        latest = latest,
        latestItemId = latestItem?.Id?.takeIf { it.isNotBlank() },
        moviesLibrary = libraryOf("movies"),
        seriesLibrary = libraryOf("tvshows"),
      )
    }

    private fun build(context: Context, snapshot: Snapshot): RemoteViews {
      val views = RemoteViews(context.packageName, R.layout.widget_emby_stats)

      if (!snapshot.hasServer) {
        views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
        views.setViewVisibility(R.id.widget_stats_row, View.GONE)
        views.setViewVisibility(R.id.widget_latest, View.GONE)
        views.setTextViewText(R.id.widget_badge, "")
        return views
      }

      setCount(views, R.id.widget_count_movies, snapshot.movies)
      setCount(views, R.id.widget_count_series, snapshot.series)
      setCount(views, R.id.widget_count_favorites, snapshot.favorites)
      views.setTextViewText(R.id.widget_badge, snapshot.badge)

      val latest = snapshot.latest
      if (latest.isNullOrBlank()) {
        views.setViewVisibility(R.id.widget_latest, View.GONE)
      } else {
        views.setViewVisibility(R.id.widget_latest, View.VISIBLE)
        views.setTextViewText(
          R.id.widget_latest,
          context.getString(R.string.widget_stats_latest_fmt, latest),
        )
      }

      views.setViewVisibility(R.id.widget_stats_row, View.VISIBLE)
      views.setViewVisibility(R.id.widget_empty, View.GONE)

      // 每一格进它自己对应的页：电影 / 剧集 → 该类型的库，收藏 → 收藏页签，
      // 「最近添加」→ 那一条的详情。逐格设而不是整行设 —— 一行一个目的地等于点了没区别。
      views.setOnClickPendingIntent(
        R.id.widget_cell_movies,
        libraryIntent(context, snapshot.moviesLibrary, MOVIES_REQUEST_CODE),
      )
      views.setOnClickPendingIntent(
        R.id.widget_cell_series,
        libraryIntent(context, snapshot.seriesLibrary, SERIES_REQUEST_CODE),
      )
      views.setOnClickPendingIntent(
        R.id.widget_cell_favorites,
        WidgetSupport.openTab(context, FAVORITES_REQUEST_CODE, FAVORITES_TAB),
      )

      // 最近添加：知道是哪一条就进详情；点空白处（行 / 徽标）回首页
      val latestItemId = snapshot.latestItemId
      val latestIntent =
        if (latestItemId != null) {
          WidgetSupport.openDetail(
            context,
            LATEST_REQUEST_CODE,
            latestItemId,
            snapshot.latest.orEmpty(),
          )
        } else {
          WidgetSupport.openApp(context, LATEST_REQUEST_CODE)
        }
      views.setOnClickPendingIntent(R.id.widget_latest, latestIntent)
      views.setOnClickPendingIntent(R.id.widget_stats_row, WidgetSupport.openApp(context, TITLE_REQUEST_CODE))
      views.setOnClickPendingIntent(R.id.widget_badge, WidgetSupport.openApp(context, TITLE_REQUEST_CODE))
      return views
    }

    /** 有库就进库，没库退回首页（绝不猜一个 Id 让媒体库页去报错） */
    private fun libraryIntent(
      context: Context,
      library: LibraryRef?,
      requestCode: Int,
    ): PendingIntent =
      library?.let {
        WidgetSupport.openLibrary(context, requestCode, it.id, it.title, it.collectionType)
      } ?: WidgetSupport.openApp(context, requestCode)

    /**
     * 写一个数字。
     *
     * 字号随位数收：三位数用 22sp，六位数缩到 15sp —— 三格等宽，
     * 一个「128374」会把中间的竖分隔线顶歪，那比数字小两号难看得多。
     */
    private fun setCount(views: RemoteViews, viewId: Int, value: Int?) {
      if (value == null) {
        views.setTextViewText(viewId, "—")
        views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, 22f)
        return
      }
      val text = value.toString()
      views.setTextViewText(viewId, text)
      val sizeSp = when {
        text.length >= 6 -> 15f
        text.length == 5 -> 18f
        else -> 22f
      }
      views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }
  }
}
