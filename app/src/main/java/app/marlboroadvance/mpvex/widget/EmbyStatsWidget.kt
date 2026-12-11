package app.marlboroadvance.mpvex.widget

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
  )

  companion object {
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

      val latest = runCatching {
        repository.getLatestItems(server, limit = 1)
          .firstOrNull()
          ?.let { WidgetSupport.titleOf(it).takeIf { title -> title.isNotBlank() } }
      }.getOrNull()

      // 四项全灭说明这次整体没成功（断网 / 服务端挂了），保持旧画面比刷成三个「—」好
      if (movies == null && series == null && favorites == null && latest == null) return null

      return Snapshot(
        hasServer = true,
        badge = server.name,
        movies = movies,
        series = series,
        favorites = favorites,
        latest = latest,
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
      // 整块都是同一个目的地（打开 App），一个点击区就够，不必逐格设
      views.setOnClickPendingIntent(R.id.widget_stats_row, WidgetSupport.openApp(context, 0))
      views.setOnClickPendingIntent(R.id.widget_badge, WidgetSupport.openApp(context, 0))
      return views
    }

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
