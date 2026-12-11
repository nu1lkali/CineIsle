package app.marlboroadvance.mpvex.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import app.marlboroadvance.mpvex.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 桌面小组件：**继续观看**。
 *
 * 显示当前服务器上最多 4 条「看到一半」的内容（封面 + 片名 + 集号/剩余时长 + 进度条）。
 * 数据走 `EmbyRepository.getResumeItems`，与首页那一行同源，口径自然一致。
 *
 * ## 为什么是「两页 + 自动翻页」
 *
 * 4×2 的格子放不下 4 条，硬塞只会把每行压成一条缝。这里用 `ViewFlipper` 每 6.5 秒
 * 淡入淡出换页：整个翻页动作由**系统侧**（宿主进程里的 ViewFlipper）自己完成，
 * 不需要我们订闹钟、不需要唤醒我们的进程，所以看起来是「活的」，但一点额外耗电都没有。
 *
 * 只有 1~2 条时没有第二页内容，必须把翻页停掉 —— 否则会在「有内容」和「空白页」
 * 之间来回切（`ViewFlipper` 会连 GONE 的子页一起轮播），像卡住一样。
 * 停翻页的手段见 [WidgetSupport.NO_FLIP_INTERVAL_MS] 的注释：`setAutoStart` 下发不了。
 *
 * ## 其它必须守住的点
 *
 * - **不在主线程碰网络**：`onUpdate` 在主线程被调用，用 `goAsync()` 换后台窗口，跑完必须
 *   `finish()`，否则系统判这个 App 卡死。
 * - **失败不清空**：拉不到数据（没配服务器、没网、服务端不认）时保持上一次的画面。
 *   刷成一片空白，比留着旧内容更让人困惑。
 * - **图片要缩**：bitmap 走 binder，有约 1MB 的事务上限（见 [THUMB_WIDTH]）。
 */
class EmbyContinueWatchingWidget : AppWidgetProvider() {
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
    // 刚被拖到桌面时先渲染一次，不必等系统下一个更新周期（可能半小时后）
    WidgetSupport.refresh(context, EmbyContinueWatchingWidget::class.java)
  }

  /** 一次渲染所需的全部数据 */
  private class Snapshot(val rows: List<Row>, val badge: String)

  /** 数据行：封面（可能为 null，退占位底）+ 片名 + 副标题 + 进度百分比 */
  private class Row(
    /** 点击要打开的条目；null 表示这行没有可用 Id，退化成「只打开 App」 */
    val itemId: String?,
    val thumb: Bitmap?,
    val title: String,
    val meta: String,
    val progress: Int,
  )

  companion object {
    /** 一次最多取几条（两页 × 每页两行） */
    private const val MAX_ROWS = 4

    /** 每页行数 */
    private const val ROWS_PER_PAGE = 2

    /** 缩略图解码宽度；按 60dp×38dp 的显示尺寸留了 2 倍余量，四条合计约 400KB */
    private const val THUMB_WIDTH = 200

    /**
     * 点击区的 PendingIntent 号段。
     *
     * 行号直接当 requestCode（0..[MAX_ROWS]-1），标题用 [TITLE_REQUEST_CODE]；
     * 号段与另外两个小组件（100 段 / 200 段）互不重叠 —— 原因见
     * [WidgetSupport.launch] 的注释：requestCode 撞车会让不同条目共用同一个 PendingIntent。
     */
    private const val TITLE_REQUEST_CODE = 10

    /** App 内想立刻同步桌面时调（例如刚退出播放器）。没装小组件时一条广播都不发。 */
    fun refresh(context: Context) {
      WidgetSupport.refresh(context, EmbyContinueWatchingWidget::class.java)
    }

    /** 返回 null 表示「这次没取到」——保留上一次的画面；返回空 Snapshot 才是真空态 */
    private suspend fun load(context: Context): Snapshot? {
      // 一台服务器都没有：直接空态（widget_empty），别留一块什么都没有的卡片
      val source = WidgetSupport.source() ?: return Snapshot(rows = emptyList(), badge = "")
      val items = runCatching { source.repository.getResumeItems(source.server, MAX_ROWS) }
        .getOrNull() ?: return null

      val rows = items.take(MAX_ROWS).map { item ->
        Row(
          itemId = item.Id?.takeIf { it.isNotBlank() },
          thumb = WidgetSupport.thumbnail(source.server, item, THUMB_WIDTH),
          title = WidgetSupport.titleOf(item),
          meta = WidgetSupport.resumeMeta(context, item),
          progress = WidgetSupport.progressPercent(item),
        )
      }
      return Snapshot(rows = rows, badge = source.server.name)
    }

    private fun build(context: Context, snapshot: Snapshot): RemoteViews {
      val views = RemoteViews(context.packageName, R.layout.widget_emby_continue)
      val rows = snapshot.rows

      val rowIds = intArrayOf(
        R.id.widget_row_1,
        R.id.widget_row_2,
        R.id.widget_row_3,
        R.id.widget_row_4,
      )
      val thumbIds = intArrayOf(
        R.id.widget_thumb_1,
        R.id.widget_thumb_2,
        R.id.widget_thumb_3,
        R.id.widget_thumb_4,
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
      val progressIds = intArrayOf(
        R.id.widget_progress_1,
        R.id.widget_progress_2,
        R.id.widget_progress_3,
        R.id.widget_progress_4,
      )

      rows.forEachIndexed { index, row ->
        views.setViewVisibility(rowIds[index], View.VISIBLE)
        views.setTextViewText(nameIds[index], row.title)
        views.setTextViewText(metaIds[index], row.meta)
        views.setProgressBar(progressIds[index], 100, row.progress, false)
        val thumb = row.thumb
        if (thumb != null) {
          views.setViewVisibility(thumbIds[index], View.VISIBLE)
          views.setImageViewBitmap(thumbIds[index], thumb)
        } else {
          // 不用 GONE：那样标题会左移，几行的对齐会跳；INVISIBLE 保留占位
          views.setViewVisibility(thumbIds[index], View.INVISIBLE)
        }
        // 点整行进这条内容的详情页；没有 Id 时才退化成「只打开 App」
        val rowIntent =
          row.itemId?.let { WidgetSupport.openDetail(context, index, it, row.title) }
            ?: WidgetSupport.openApp(context, index)
        views.setOnClickPendingIntent(rowIds[index], rowIntent)
      }
      // 多出来的行收掉；太少时下面留白，不做拉伸
      for (index in rows.size until MAX_ROWS) {
        views.setViewVisibility(rowIds[index], View.GONE)
      }

      val empty = rows.isEmpty()
      views.setViewVisibility(R.id.widget_empty, if (empty) View.VISIBLE else View.GONE)
      views.setViewVisibility(R.id.widget_flipper, if (empty) View.GONE else View.VISIBLE)
      views.setTextViewText(R.id.widget_badge, snapshot.badge)

      // 只有内容真的超过一页才翻；否则停在第 1 页（见 NO_FLIP_INTERVAL_MS 的说明）
      views.setInt(
        R.id.widget_flipper,
        "setFlipInterval",
        if (rows.size > ROWS_PER_PAGE) WidgetSupport.FLIP_INTERVAL_MS else WidgetSupport.NO_FLIP_INTERVAL_MS,
      )
      views.setOnClickPendingIntent(R.id.widget_title, WidgetSupport.openApp(context, TITLE_REQUEST_CODE))
      return views
    }
  }
}
