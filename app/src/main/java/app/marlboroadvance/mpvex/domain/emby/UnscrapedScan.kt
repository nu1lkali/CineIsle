package app.marlboroadvance.mpvex.domain.emby

/**
 * 「未刮削媒体扫描」的领域模型与任务编排。
 *
 * 两件事：
 * 1. 扫描指定媒体库，按 [ScrapeSupport.isUnscraped] 挑出未刮削条目；
 * 2. 对选中的条目按**与手动刮削完全相同**的口径（[ScrapeSupport.lookupOf] /
 *    [ScrapeSupport.remoteSearchTypeOf] + `EmbyClient.remoteSearch` / `applyRemoteSearch`）
 *    执行批量自动刮削。
 *
 * 任务跑在独立的进程级 scope（与 SmartMergeManager 同一套路）：退出页面不取消，
 * 扫描/批量结果留在内存里，返回页面还能看；进程被杀则任务停止（无持久化需求 —— 服务端
 * 写库是最终状态，重进重新扫即可，已刮削的会被 [ScrapeSupport.isUnscraped] 自然排除）。
 */

/** 单个未刮削候选（扫描结果的一条）。 */
data class UnscrapedEntry(
  val item: EmbyItem,
  val id: String,
  val title: String,
  val type: String,
  val reason: String,
)

/** 批量刮削里单条的结局。 */
enum class UnscrapedScrapeState {
  PENDING,
  RUNNING,
  SUCCESS,
  /** 服务端没返回任何候选 —— 不是错误，但确实没能刮削 */
  NO_MATCH,
  FAILED,
  CANCELLED,
}

data class UnscrapedScrapeResult(
  val id: String,
  val title: String,
  val state: UnscrapedScrapeState,
  /** 命中的候选名（成功时展示"XXX → YYY"） */
  val appliedName: String? = null,
  val error: String? = null,
)

data class UnscrapedScanProgress(
  val scanned: Int = 0,
  val total: Int = 0,
)

data class UnscrapedScrapeProgress(
  val done: Int = 0,
  val total: Int = 0,
  val success: Int = 0,
  val failed: Int = 0,
)

/**
 * 扫描/批量任务的统一消息。
 *
 * [id] 用于一次性 Snackbar：同一条消息重复 emit 时页面能识别；null error 表示成功提示。
 */
data class UnscrapedMessage(
  val text: String,
  val error: Boolean = false,
  val id: Long = System.nanoTime(),
)
