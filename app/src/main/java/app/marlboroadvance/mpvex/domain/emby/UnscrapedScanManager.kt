package app.marlboroadvance.mpvex.domain.emby

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 未刮削扫描 + 批量刮削的进程级协调器（Koin single）。
 *
 * 扫描与批量各跑在[scope]里、互不阻塞：退出页面不取消，回来还能看结果。
 * 两个任务各持一个 [Job]，重复触发先取消旧的；[ensureActive] 让取消在翻页/逐条之间立即生效。
 */
class UnscrapedScanManager(
  private val repository: EmbyRepository,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private var scanJob: Job? = null
  private var scrapeJob: Job? = null

  private val _scanning = MutableStateFlow(false)
  val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

  private val _scanProgress = MutableStateFlow(UnscrapedScanProgress())
  val scanProgress: StateFlow<UnscrapedScanProgress> = _scanProgress.asStateFlow()

  private val _entries = MutableStateFlow<List<UnscrapedEntry>>(emptyList())
  /** 扫描结果（当前服务器）；换服务器时由 ViewModel 调 [reset] 清空。 */
  val entries: StateFlow<List<UnscrapedEntry>> = _entries.asStateFlow()

  private val _scraping = MutableStateFlow(false)
  val scraping: StateFlow<Boolean> = _scraping.asStateFlow()

  private val _scrapeProgress = MutableStateFlow(UnscrapedScrapeProgress())
  val scrapeProgress: StateFlow<UnscrapedScrapeProgress> = _scrapeProgress.asStateFlow()

  private val _scrapeResults = MutableStateFlow<List<UnscrapedScrapeResult>>(emptyList())
  val scrapeResults: StateFlow<List<UnscrapedScrapeResult>> = _scrapeResults.asStateFlow()

  private val _message = MutableStateFlow<UnscrapedMessage?>(null)
  val message: StateFlow<UnscrapedMessage?> = _message.asStateFlow()

  fun postMessage(text: String, error: Boolean = false) {
    _message.value = UnscrapedMessage(text, error)
  }

  fun clearMessage() {
    _message.value = null
  }

  /**
   * 扫描指定库。libraryIds 为空表示用户根（全库）。
   *
   * 字段集必须用 [EmbyItemFields.RAW]：它含 ProviderIds / OriginalTitle / ProductionYear，
   * 正是 [ScrapeSupport.isUnscraped] 的判据来源；默认 CORE 不含这些，会把所有条目误判成未刮削。
   * 顺序稳定（按 Name），同一批结果不会因服务端分页顺序抖动而乱跳。
   */
  fun scan(
    server: EmbyServer,
    libraryIds: List<String>,
    includeMissingOverview: Boolean = false,
  ) {
    scanJob?.cancel()
    scanJob = scope.launch {
      _scanning.value = true
      _scanProgress.value = UnscrapedScanProgress()
      _entries.value = emptyList()
      _message.value = null
      val found = LinkedHashMap<String, UnscrapedEntry>()
      // 多库扫描时 chunk.scanned/total 是各库独立计数的，直接透传会让进度条回退；
      // 这里自己累计全局「已扫描 / 总数」，进度条只增不减。
      var scannedAll = 0
      var totalAll = 0
      try {
        for (libraryId in libraryIds.ifEmpty { listOf("") }) {
          var libTotalCounted = false
          repository.scanItems(
            server = server,
            query = EmbyScanQuery(
              parentId = libraryId.takeIf { it.isNotBlank() },
              includeItemTypes = listOf("Movie", "Series", "Episode", "Video"),
              isFolder = false,
              fields = EmbyItemFields.RAW,
            ),
            onChunk = { chunk ->
              currentCoroutineContext().ensureActive()
              chunk.items.forEach { item ->
                val id = item.Id ?: return@forEach
                if (!ScrapeSupport.isUnscraped(item, includeMissingOverview)) return@forEach
                // Id 去重：同一条目可能同时挂在多个选中库的递归结果里
                found.putIfAbsent(
                  id,
                  UnscrapedEntry(
                    item = item,
                    id = id,
                    title = item.Name ?: id,
                    type = item.Type.orEmpty(),
                    reason = ScrapeSupport.unscrapedReason(item),
                  ),
                )
              }
              scannedAll += chunk.items.size
              if (!libTotalCounted && chunk.total > 0) {
                totalAll += chunk.total
                libTotalCounted = true
              }
              _scanProgress.value = UnscrapedScanProgress(scanned = scannedAll, total = totalAll)
            },
          )
        }
        val sorted = found.values.sortedBy { it.title }
        _entries.value = sorted
        val skipped = (scannedAll - sorted.size).coerceAtLeast(0)
        _message.value = UnscrapedMessage(
          if (sorted.isEmpty()) {
            "扫描 $scannedAll 条：均有封面/简介/年份/外部ID，没有未刮削条目"
          } else {
            "扫描 $scannedAll 条：未刮削 ${sorted.size}，已刮削已跳过 $skipped"
          },
        )
      } catch (e: CancellationException) {
        _message.value = UnscrapedMessage("扫描已取消")
        throw e
      } catch (e: Throwable) {
        _message.value = UnscrapedMessage("扫描失败：${e.message ?: e::class.simpleName}", error = true)
      } finally {
        _scanning.value = false
      }
    }
  }

  fun cancelScan() {
    scanJob?.cancel()
    scanJob = null
    _scanning.value = false
  }

  /**
   * 批量刮削选中的条目。
   *
   * 每条的语义与手动刮削一致：按 [ScrapeSupport] 组装检索条件 → `remoteSearch` →
   * 取**第一个候选**（Emby 按相关度排序，即元数据源给的最佳匹配）→ `applyRemoteSearch`。
   * [replaceAllImages] 传 false，与手动对话框的默认一致（不覆盖用户已挂的图）。
   *
   * 去重：以 ItemId 为准；已经成功的条目不会出现在重试里（[retryFailed] 只挑 FAILED / NO_MATCH）。
   * 逐条失败不影响后续条目；每条之间检查取消。
   */
  fun scrape(
    server: EmbyServer,
    entries: List<UnscrapedEntry>,
    replaceAllImages: Boolean = false,
  ) {
    if (entries.isEmpty()) return
    scrapeJob?.cancel()
    scrapeJob = scope.launch {
      _scraping.value = true
      _scrapeProgress.value = UnscrapedScrapeProgress(total = entries.size)
      // 首次批量：全量 PENDING；重试时调用方只传失败项，但仍重建这一批的结果
      _scrapeResults.value = entries.map {
        UnscrapedScrapeResult(it.id, it.title, UnscrapedScrapeState.PENDING)
      }
      _message.value = null
      var success = 0
      var failed = 0
      try {
        entries.forEachIndexed { index, entry ->
          currentCoroutineContext().ensureActive()
          _scrapeResults.update { list ->
            list.map { if (it.id == entry.id) it.copy(state = UnscrapedScrapeState.RUNNING) else it }
          }
          val outcome = scrapeOne(server, entry, replaceAllImages)
          when (outcome.state) {
            UnscrapedScrapeState.SUCCESS -> success++
            UnscrapedScrapeState.FAILED, UnscrapedScrapeState.NO_MATCH -> failed++
            else -> Unit
          }
          _scrapeResults.update { list ->
            list.map { if (it.id == entry.id) outcome else it }
          }
          _scrapeProgress.value = UnscrapedScrapeProgress(
            done = index + 1,
            total = entries.size,
            success = success,
            failed = failed,
          )
        }
        _message.value = UnscrapedMessage(
          "批量刮削完成：成功 $success，失败 $failed${if (failed > 0) "（可重试失败项）" else ""}",
          error = false,
        )
      } catch (e: CancellationException) {
        // 已经 RUNNING / PENDING 的这一批标记为 CANCELLED，UI 不会误显示成"还在跑"
        _scrapeResults.update { list ->
          list.map {
            if (it.state == UnscrapedScrapeState.PENDING || it.state == UnscrapedScrapeState.RUNNING) {
              it.copy(state = UnscrapedScrapeState.CANCELLED)
            } else it
          }
        }
        _message.value = UnscrapedMessage("批量刮削已取消")
        throw e
      } catch (e: Throwable) {
        _message.value = UnscrapedMessage("批量刮削中断：${e.message ?: e::class.simpleName}", error = true)
      } finally {
        _scraping.value = false
      }
    }
  }

  /** 单条刮削，返回结局；所有网络调用在 IO 上同步执行。 */
  private suspend fun scrapeOne(
    server: EmbyServer,
    entry: UnscrapedEntry,
    replaceAllImages: Boolean,
  ): UnscrapedScrapeResult = withContext(Dispatchers.IO) {
    try {
      val results = EmbyClient.remoteSearch(
        server = server,
        searchType = ScrapeSupport.remoteSearchTypeOf(entry.item),
        lookup = ScrapeSupport.lookupOf(entry.item),
        itemId = entry.id,
      )
      val best = results.firstOrNull()
        ?: return@withContext UnscrapedScrapeResult(
          entry.id, entry.title, UnscrapedScrapeState.NO_MATCH,
          error = "没有找到匹配的元数据",
        )
      EmbyClient.applyRemoteSearch(
        server = server,
        itemId = entry.id,
        result = best,
        replaceAllImages = replaceAllImages,
      )
      UnscrapedScrapeResult(
        id = entry.id,
        title = entry.title,
        state = UnscrapedScrapeState.SUCCESS,
        appliedName = best.Name,
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      UnscrapedScrapeResult(
        id = entry.id,
        title = entry.title,
        state = UnscrapedScrapeState.FAILED,
        error = e.message ?: e::class.simpleName,
      )
    }
  }

  fun cancelScrape() {
    scrapeJob?.cancel()
    scrapeJob = null
    _scraping.value = false
  }

  /** 只重试失败 / 没匹配的条目；成功的不重复刮削。 */
  fun retryFailed(server: EmbyServer, replaceAllImages: Boolean = false) {
    val failedIds = _scrapeResults.value
      .filter { it.state == UnscrapedScrapeState.FAILED || it.state == UnscrapedScrapeState.NO_MATCH }
      .map { it.id }
      .toSet()
    if (failedIds.isEmpty()) {
      postMessage("没有需要重试的条目")
      return
    }
    val retry = _entries.value.filter { it.id in failedIds }
    scrape(server, retry, replaceAllImages)
  }

  /** 换服务器 / 重新进入时清空结果，避免显示上一台服务器的条目。 */
  fun reset() {
    scanJob?.cancel()
    scrapeJob?.cancel()
    scanJob = null
    scrapeJob = null
    _scanning.value = false
    _scraping.value = false
    _scanProgress.value = UnscrapedScanProgress()
    _scrapeProgress.value = UnscrapedScrapeProgress()
    _entries.value = emptyList()
    _scrapeResults.value = emptyList()
    _message.value = null
  }
}
