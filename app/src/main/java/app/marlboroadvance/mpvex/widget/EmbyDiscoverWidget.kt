package app.marlboroadvance.mpvex.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.EmbyItemFields
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 桌面小组件：**随机发现**。
 *
 * 从当前服务器的电影 / 剧集里随机抽 4 部，一页一部、每 6.5 秒淡入淡出轮换，
 * 右上角「换一张」可以立刻重抽 —— 这是三个小组件里「动态感」最强的一个：
 * 内容会自己变，用户也能主动拨一下。
 *
 * ## 数据为什么不用 getRandomItems
 *
 * 那个便捷方法走的是默认 `Fields`，**不含 `ProductionYear` / `CommunityRating`**
 * （Emby 只在显式索取时才回这两个），副标题会退化成干巴巴的类型名。
 * 这里直接用 `getItems(sortBy = "Random")` 并把字段清单换成
 * [EmbyItemFields.WITH_SORT_KEYS]，拿到「年份 · 类型 · 评分」。
 *
 * ## 翻页的边界条件
 *
 * 四页全部有内容才翻。库太小只回了 2~3 条时停在第 1 页 ——
 * `ViewFlipper` 会连空页一起轮播，翻到空白页比少看几张更像「坏了」。
 */
class EmbyDiscoverWidget : AppWidgetProvider() {
  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    render(context, appWidgetManager, appWidgetIds)
  }

  override fun onReceive(context: Context, intent: Intent) {
    // 「换一张」：显式广播打到本 Provider，重抽一批再刷所有实例
    if (WidgetSupport.ACTION_SHUFFLE == intent.action) {
      val manager = AppWidgetManager.getInstance(context) ?: return
      val ids = manager.getAppWidgetIds(ComponentName(context, EmbyDiscoverWidget::class.java))
      render(context, manager, ids)
      return
    }
    super.onReceive(context, intent)
  }

  override fun onEnabled(context: Context) {
    super.onEnabled(context)
    WidgetSupport.refresh(context, EmbyDiscoverWidget::class.java)
  }

  private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
    if (ids.isEmpty()) return
    val pendingResult = goAsync()
    val appContext = context.applicationContext
    WidgetSupport.scope().launch {
      try {
        val snapshot = load(appContext) ?: return@launch
        val views = build(appContext, snapshot)
        withContext(Dispatchers.Main) {
          ids.forEach { id -> manager.updateAppWidget(id, views) }
        }
      } catch (_: Throwable) {
        // 保持上一次的画面
      } finally {
        pendingResult.finish()
      }
    }
  }

  private class Snapshot(val cards: List<Card>)

  private class Card(
    /** 点击要打开的条目；null 表示这页没有可用 Id，退化成「只打开 App」 */
    val itemId: String?,
    val poster: Bitmap?,
    val title: String,
    val meta: String,
  )

  companion object {
    /** 一次抽几部（一页一部） */
    private const val MAX_CARDS = 4

    /** 海报解码宽度；显示尺寸 44×66dp，2 倍图足够 */
    private const val POSTER_WIDTH = 128

    /**
     * 点击区的 PendingIntent 号段（100 段，与「继续观看」的 0 段、概览的 200 段互不重叠）。
     *
     * ⚠️ requestCode 是 PendingIntent 的复用判据之一，而 extras 不参与比较 ——
     * 撞号会让不同卡片共用一个 PendingIntent，点了永远进同一页。
     */
    private const val SHUFFLE_REQUEST_CODE = 100
    private const val CARD_REQUEST_BASE = 110
    private const val TITLE_REQUEST_CODE = 120

    fun refresh(context: Context) {
      WidgetSupport.refresh(context, EmbyDiscoverWidget::class.java)
    }

    /** 返回 null 表示「这次没取到」——保留上一次的画面；返回空 Snapshot 才是真空态 */
    private suspend fun load(context: Context): Snapshot? {
      val source = WidgetSupport.source() ?: return Snapshot(cards = emptyList())
      val result = runCatching {
        source.repository.getItems(
          server = source.server,
          sortBy = "Random",
          sortOrder = "Ascending",
          includeItemTypes = listOf("Movie", "Series"),
          startIndex = 0,
          limit = MAX_CARDS,
          recursive = true,
          fields = EmbyItemFields.WITH_SORT_KEYS,
        )
      }.getOrNull() ?: return null

      val items = result.Items
        .filter { it.Id != null }
        .distinctBy { it.Id }
        .take(MAX_CARDS)

      val cards = items.map { item: EmbyItem ->
        Card(
          itemId = item.Id?.takeIf { it.isNotBlank() },
          poster = WidgetSupport.thumbnail(source.server, item, POSTER_WIDTH),
          title = WidgetSupport.titleOf(item),
          meta = WidgetSupport.discoverMeta(context, item),
        )
      }
      return Snapshot(cards)
    }

    private fun build(context: Context, snapshot: Snapshot): RemoteViews {
      val views = RemoteViews(context.packageName, R.layout.widget_emby_discover)
      val cards = snapshot.cards

      val pageIds = intArrayOf(
        R.id.widget_page_1,
        R.id.widget_page_2,
        R.id.widget_page_3,
        R.id.widget_page_4,
      )
      val posterIds = intArrayOf(
        R.id.widget_poster_1,
        R.id.widget_poster_2,
        R.id.widget_poster_3,
        R.id.widget_poster_4,
      )
      val nameIds = intArrayOf(
        R.id.widget_name_1,
        R.id.widget_name_2,
        R.id.widget_name_3,
        R.id.widget_name_4,
      )
      val metaIds = intArrayOf(
        R.id.widget_meta_1,
        R.id.widget_meta_2,
        R.id.widget_meta_3,
        R.id.widget_meta_4,
      )

      cards.forEachIndexed { index, card ->
        views.setViewVisibility(pageIds[index], View.VISIBLE)
        views.setTextViewText(nameIds[index], card.title)
        views.setTextViewText(metaIds[index], card.meta)
        val poster = card.poster
        if (poster != null) {
          views.setImageViewBitmap(posterIds[index], poster)
        }
        val requestCode = CARD_REQUEST_BASE + index
        // 点这页进它的详情；「换一张」（widget_shuffle）是另一个按钮，不受影响
        val cardIntent =
          card.itemId?.let { WidgetSupport.openDetail(context, requestCode, it, card.title) }
            ?: WidgetSupport.openApp(context, requestCode)
        views.setOnClickPendingIntent(pageIds[index], cardIntent)
      }
      for (index in cards.size until MAX_CARDS) {
        views.setViewVisibility(pageIds[index], View.GONE)
      }

      val empty = cards.isEmpty()
      views.setViewVisibility(R.id.widget_empty, if (empty) View.VISIBLE else View.GONE)
      views.setViewVisibility(R.id.widget_flipper, if (empty) View.GONE else View.VISIBLE)
      // 四页都填满才轮播；否则停在第一页（原因见类注释 / NO_FLIP_INTERVAL_MS）
      views.setInt(
        R.id.widget_flipper,
        "setFlipInterval",
        if (cards.size >= MAX_CARDS) {
          WidgetSupport.FLIP_INTERVAL_MS
        } else {
          WidgetSupport.NO_FLIP_INTERVAL_MS
        },
      )
      views.setOnClickPendingIntent(R.id.widget_shuffle, shuffleIntent(context))
      views.setOnClickPendingIntent(R.id.widget_title, WidgetSupport.openApp(context, TITLE_REQUEST_CODE))
      return views
    }

    /** 「换一张」：显式广播回自己，不走系统分发、不受隐式广播限制影响 */
    private fun shuffleIntent(context: Context): PendingIntent {
      val intent = Intent(context, EmbyDiscoverWidget::class.java).apply {
        action = WidgetSupport.ACTION_SHUFFLE
      }
      return PendingIntent.getBroadcast(
        context,
        SHUFFLE_REQUEST_CODE,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }
  }
}
