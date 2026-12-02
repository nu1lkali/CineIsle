package app.marlboroadvance.mpvex.domain.smartmerge

import android.content.Context
import app.marlboroadvance.mpvex.domain.emby.EmbyClient
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.EmbyRepository
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Smart Merge 的进程级协调器（Koin single）。
 *
 * 扫描跑在自己的 [scope] 里，页面退出不会取消 —— 这与需求里「扫描任务需要能在页面退出后
 * 继续执行」一致。进程被杀时任务会停，但扫描结果/操作账本已经落盘，下次进入可继续查看。
 *
 * 这里不做「自动合并」：所有 merge 都必须由 UI 明确调用。
 */
class SmartMergeManager(
  private val repository: EmbyRepository,
  context: Context,
) {
  // 与 EmbyHttpCore.embyJson 对齐：服务端（尤其兼容层）会回多字段 / 少字段 / 把数字写成字符串，
  // 严格的默认配置会在 decodeFromString<EmbyItem> 时抛「Unexpected JSON token at offset …」。
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    isLenient = true
    coerceInputValues = true
  }
  private val journal = SmartMergeJournal(File(context.filesDir, "smart_merge"))
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _state = MutableStateFlow(SmartMergeState())
  val state: StateFlow<SmartMergeState> = _state.asStateFlow()

  private val _scanProgress = MutableStateFlow(SmartMergeScanProgress())
  val scanProgress: StateFlow<SmartMergeScanProgress> = _scanProgress.asStateFlow()

  private val _scanning = MutableStateFlow(false)
  val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

  private val _paused = MutableStateFlow(false)
  val paused: StateFlow<Boolean> = _paused.asStateFlow()
  @Volatile private var pauseRequested = false

  private val _message = MutableStateFlow<String?>(null)
  val message: StateFlow<String?> = _message.asStateFlow()

  private var activeServerId: Long = 0L
  private var scanJob: Job? = null
  /** 扫描与合并互斥：合并期间不启动扫描，扫描期间拒绝合并。 */
  private val mergeRunning = AtomicBoolean(false)

  fun activate(serverId: Long) {
    if (serverId == activeServerId) return
    activeServerId = serverId
    _state.value = journal.load(serverId)
    _scanProgress.value = SmartMergeScanProgress()
  }

  fun scan(server: EmbyServer, libraryIds: List<String>) {
    if (_scanning.value) return
    if (mergeRunning.get()) {
      _message.value = "合并进行中，请等合并完成后再扫描"
      return
    }
    activate(server.id)
    scanJob = scope.launch {
      _scanning.value = true
      _scanProgress.value = SmartMergeScanProgress()
      _message.value = null
      SmartMergeLog.info(
        "扫描开始 serverId=${server.id} 库=${libraryIds.size} 库Id=${libraryIds.joinToString(",")}",
      )
      try {
        val all = LinkedHashMap<String, SmartMergeItem>()
        var total = 0
        var scanned = 0
        for (libraryId in libraryIds.ifEmpty { listOf("") }) {
          var start = 0
          while (true) {
            val page = repository.getItems(
              server = server,
              parentId = libraryId.takeIf { it.isNotBlank() },
              includeItemTypes = listOf("Movie", "Video"),
              recursive = true,
              isFolder = false,
              startIndex = start,
              limit = SCAN_PAGE_SIZE,
              fields = SMART_MERGE_FIELDS,
            )
            if (start == 0) total += page.TotalRecordCount
            page.Items.forEach { raw ->
              SmartMergeMapper.from(raw)?.let { item ->
                all[item.id] = item.copy(libraryId = libraryId.takeIf { it.isNotBlank() })
              }
            }
            scanned += page.Items.size
            _scanProgress.value = SmartMergeScanProgress(
              scanned = scanned,
              total = total,
              candidateCount = _state.value.candidates.size,
            )
            while (pauseRequested) {
              delay(200)
            }
            if (page.Items.isEmpty() || page.Items.size < SCAN_PAGE_SIZE) break
            start += page.Items.size
            if (start >= 100_000) break
          }
        }
        val candidates = SmartMergeMatcher.buildCandidates(
          serverId = server.id,
          items = all.values.toList(),
          ignoreRules = _state.value.ignoreRules,
          rules = _state.value.rules,
        )
        val next = journal.prune(
          _state.value.copy(
            serverId = server.id,
            candidates = candidates,
            lastScanAt = System.currentTimeMillis(),
            scannedCount = all.size,
            lastScanLibraryIds = libraryIds,
          ),
        )
        _state.value = next
        journal.save(next)
        _scanProgress.value = _scanProgress.value.copy(candidateCount = candidates.size)
        _message.value = "扫描完成：${all.size} 个条目，${candidates.size} 个候选组"
        SmartMergeLog.info(
          "扫描完成 serverId=${server.id} 条目=${all.size} 候选=${candidates.size}",
        )
      } catch (e: CancellationException) {
        SmartMergeLog.warn("扫描已取消 serverId=${server.id} 已扫=${_scanProgress.value.scanned}")
        _message.value = "扫描已取消"
        throw e
      } catch (e: Throwable) {
        SmartMergeLog.error("扫描失败 serverId=${server.id}", e)
        _message.value = "扫描失败：${e.message ?: e::class.simpleName}"
      } finally {
        _scanning.value = false
        _paused.value = false
        pauseRequested = false
      }
    }
  }

  fun pauseScan() {
    if (!_scanning.value) return
    pauseRequested = true
    _paused.value = true
    _message.value = "扫描已暂停"
  }

  fun resumeScan() {
    pauseRequested = false
    _paused.value = false
    if (_scanning.value) _message.value = "继续扫描"
  }

  fun cancelScan() {
    pauseRequested = false
    _paused.value = false
    scanJob?.cancel()
    scanJob = null
    _scanning.value = false
  }

  /** 从候选组移除一个条目；剩余不足两个时拒绝。 */
  fun removeCandidateItem(candidate: SmartMergeCandidate, itemId: String) {
    val remaining = candidate.items.filterNot { it.id == itemId }
    if (remaining.size < 2) {
      _message.value = "至少保留两个条目；如果只剩一个，请直接忽略该候选"
      return
    }
    val rebuilt = SmartMergeMatcher.candidateFromSelection(
      serverId = candidate.serverId,
      items = remaining,
      rules = _state.value.rules,
    ) ?: candidate.copy(
      itemIds = remaining.map { it.id },
      items = remaining,
    )
    val next = _state.value.copy(
      candidates = _state.value.candidates.map {
        if (it.id == candidate.id) rebuilt.copy(id = candidate.id) else it
      },
    )
    _state.value = next
    journal.save(next)
    _message.value = "已从候选组移除条目"
  }

  suspend fun search(server: EmbyServer, query: String): List<SmartMergeItem> =
    withContext(Dispatchers.IO) {
      val trimmed = query.trim()
      if (trimmed.isEmpty()) return@withContext emptyList()
      val rawItems = if (trimmed.matches(Regex("[0-9a-fA-F]{24,40}"))) {
        repository.getItemsByIds(server, listOf(trimmed))
      } else {
        repository.getItems(
          server = server,
          searchTerm = trimmed,
          includeItemTypes = listOf("Movie", "Video"),
          recursive = true,
          isFolder = false,
          limit = 60,
          fields = SMART_MERGE_FIELDS,
        ).Items
      }
      rawItems.mapNotNull(SmartMergeMapper::from)
    }

  fun addManualCandidate(candidate: SmartMergeCandidate) {
    val current = _state.value
    val next = current.copy(
      candidates = (listOf(candidate) + current.candidates.filterNot { it.id == candidate.id })
        .sortedByDescending { it.confidence },
    )
    _state.value = next
    journal.save(next)
  }

  fun updateRules(rules: SmartMergeRules) {
    val next = _state.value.copy(rules = rules)
    _state.value = next
    journal.save(next)
  }

  fun ignore(candidate: SmartMergeCandidate, reason: String? = null) {
    val current = _state.value
    val rule = SmartMergeIgnoreRule(
      id = "${candidate.serverId}:code:${candidate.code.lowercase()}",
      serverId = candidate.serverId,
      type = "code",
      value = candidate.code,
      reason = reason,
      createdAt = System.currentTimeMillis(),
    )
    val next = current.copy(
      candidates = current.candidates.map {
        if (it.id == candidate.id) it.copy(status = STATUS_IGNORED) else it
      },
      ignoreRules = (current.ignoreRules + rule).distinctBy { it.id },
    )
    _state.value = next
    journal.save(next)
    _message.value = "已忽略 ${candidate.code}"
  }

  fun merge(
    server: EmbyServer,
    candidate: SmartMergeCandidate,
    selectedPrimaryId: String? = null,
  ) {
    scope.launch { performMerge(server, candidate, selectedPrimaryId) }
  }

  /**
   * 与 [merge] 相同，但**挂起等待结果**。
   *
   * 媒体库长按「合并同番号」需要在合并完成后立刻把被合并掉的卡片从本地列表里移除，
   * 不能等用户手动下拉刷新。安全检查、快照、MergeVersions、重新查询验证全部复用
   * [performMerge]，所以两条入口的行为与历史记录完全一致。
   */
  suspend fun mergeNow(
    server: EmbyServer,
    candidate: SmartMergeCandidate,
    selectedPrimaryId: String? = null,
  ): SmartMergeOperation? = withContext(Dispatchers.IO) {
    performMerge(server, candidate, selectedPrimaryId)
  }

  /**
   * 「花絮挂到正片」两阶段绑定（媒体库长按花絮 → 搜正片 → 绑定）。
   *
   * 与 [performMerge] 的区别：那是平级合并、谁的元数据留下由服务端猜；
   * 这里是**主从绑定** —— 花絮没有番号、名字乱、刮不出来，元数据必须取正片的。
   *
   * 两阶段：
   *  1. `mergeVersions([movieId] + extraIds)` 生成多版本条目（Emby 原生能力）；
   *  2. 把正片的身份字段整包回写到结果条目（Emby 不认主项目，必须自己写），
   *     全程走 [ExtraAttach] 的 JsonObject 手术，不碰 MediaSources / UserData。
   *
   * 安全闸门（管理员 / 存在性 / 非多版本 / 快照 / 账本）与 [performMerge] 完全一致。
   *
   * @param movieId 正片 Id（元数据 donor）
   * @param extraIds 花絮 Id 列表（挂到正片上的物料）
   * @return 合并结果；status=OP_DONE 表示多版本已建立，`metadataNote` 说明元数据是否落库
   */
  suspend fun attachExtrasToMovie(
    server: EmbyServer,
    movieId: String,
    extraIds: List<String>,
  ): SmartMergeOperation? = withContext(Dispatchers.IO) {
    performAttach(server, movieId, extraIds)
  }

  private suspend fun performAttach(
    server: EmbyServer,
    movieId: String,
    extraIds: List<String>,
  ): SmartMergeOperation? {
    if (_scanning.value) {
      _message.value = "正在扫描媒体库，请等扫描结束再绑定"
      return null
    }
    if (!mergeRunning.compareAndSet(false, true)) {
      _message.value = "另一个合并正在进行，请稍后再试"
      return null
    }
    _message.value = null
    var pending: SmartMergeOperation? = null
    val ids = (listOf(movieId) + extraIds).distinct()
    // 每个条目的合并前原文（恢复用）：合并前会把花絮改成正片的身份字段，失败时要还原。
    val rawById = HashMap<String, String>()
    suspend fun restoreExtras() {
      extraIds.forEach { extraId ->
        val raw = rawById[extraId] ?: return@forEach
        runCatching { EmbyClient.updateItemRawJson(server, extraId, raw) }
      }
    }
    return try {
      if (movieId.isBlank() || extraIds.isEmpty() || ids.size < 2) {
        _message.value = "需要正片和至少一个花絮"
        return null
      }
      if (!EmbyClient.fetchIsAdmin(server)) {
        _message.value = "需要 Emby 管理员权限才能绑定多版本"
        return null
      }
      // 合并前查询所有条目：存在性 + 已是多版本拦截（花絮多半是单片，正片也不能已是多版本）
      val existing = runCatching { repository.getItemsByIds(server, ids) }
        .onFailure { error ->
          SmartMergeLog.error("绑定前查询条目失败 serverId=${server.id} ids=$ids", error)
        }
        .getOrDefault(emptyList())
      if (existing.mapNotNull { it.Id }.distinct().size != ids.size) {
        _message.value = "部分条目已不存在，请重新进入媒体库再试"
        return null
      }
      if (existing.any { it.MediaSources.orEmpty().size > 1 }) {
        _message.value = "其中有条目已是多版本，不能重复绑定；请先在 Emby 拆分"
        return null
      }
      val movie = existing.first { it.Id == movieId }
      val movieName = movie.Name.orEmpty()

      // ── 阶段 0：快照 ──
      // 正片的完整原文必须在合并**前**抓：MergeVersions 后原 ItemId 可能失效，
      // 事后就再也拿不到 donor 元数据了。
      val operationId = "attach-${System.currentTimeMillis()}"
      var donorRaw: String? = null
      val snapshots = try {
        ids.map { itemId ->
          val rawJson = EmbyClient.getItemRawJson(server, itemId)
          if (itemId == movieId) donorRaw = rawJson
          rawById[itemId] = rawJson
          // 先把原文落盘 —— 快照的兜底价值就在这份原文。解析只用来填摘要字段，
          // 绝不能因为兼容层回了一条怪 JSON 就把整次绑定挡掉（真机反馈：offset 18）。
          journal.saveRawSnapshot(operationId, itemId, rawJson)
          val item = runCatching { json.decodeFromString<EmbyItem>(rawJson) }
            .onFailure {
              SmartMergeLog.warn("快照解析失败 itemId=$itemId：${it.message}（原文已保存，继续绑定）")
            }
            .getOrNull()
          SmartMergeItemSnapshot(
            itemId = itemId,
            name = item?.Name.orEmpty(),
            path = item?.Path,
            providerIds = item?.ProviderIds.orEmpty(),
            mediaSourcePaths = item?.MediaSources?.mapNotNull { it.Path }.orEmpty(),
            userDataJson = item?.UserData?.let { runCatching { json.encodeToString(it) }.getOrNull() },
            rawFile = "$operationId/${snapshotFileName(itemId)}.json",
          )
        }
      } catch (error: Throwable) {
        SmartMergeLog.error("绑定前快照不完整，已阻止 serverId=${server.id} ids=$ids", error)
        journal.deleteSnapshots(operationId)
        _message.value = "无法完整保存合并前快照，已阻止绑定：${error.message ?: error::class.simpleName}"
        return null
      }
      val donorJson = donorRaw
      if (donorJson == null) {
        _message.value = "正片快照读取失败，已阻止绑定"
        journal.deleteSnapshots(operationId)
        return null
      }

      // ── 阶段 0.5：合并前把正片的身份字段复刻到每个花絮上 ──
      // 兼容服务端的 MergeVersions 只有在两边元数据「看起来一样」（像同番号那样）
      // 才会收敛成一条；花絮带着自己的乱码片名 / 无番号直接并，服务端会给两边都挂版本、
      // 留下两条僵尸条目。所以先按正片复刻花絮的身份字段（只写元数据、不碰 MediaSources），
      // 再合并 —— 与「合并同番号」走同一条收敛路径。失败时由 restoreExtras() 还原原文。
      extraIds.forEach { extraId ->
        val raw = rawById[extraId] ?: return@forEach
        runCatching {
          val rewritten = ExtraAttach.transplantMetadata(donorJson, raw)
          EmbyClient.updateItemRawJson(
            server = server,
            itemId = extraId,
            rawJson = ExtraAttach.withoutVersionBinding(rewritten),
          )
        }.onFailure {
          SmartMergeLog.warn("合并前同步花絮元数据失败 itemId=$extraId：${it.message}")
        }
      }

      val running = SmartMergeOperation(
        id = operationId,
        serverId = server.id,
        candidateId = "attach:$movieId",
        candidateCode = "花絮绑定",
        candidateTitle = movieName,
        originalItemIds = ids,
        snapshots = snapshots,
        status = OP_RUNNING,
        serverVersion = server.version,
        createdAt = System.currentTimeMillis(),
      )
      saveOperation(running)
      pending = running
      SmartMergeLog.info(
        "花絮绑定开始 serverId=${server.id} operationId=$operationId " +
          "正片=$movieId 花絮=${extraIds.joinToString(",")}",
      )

      // ── 阶段 1：Emby 原生多版本合并 ──
      EmbyClient.mergeVersions(server, ids)
      SmartMergeLog.info("MergeVersions 已返回 operationId=$operationId")

      // 回读找结果条目：优先"原 Id 还在 且 MediaSources>=2"，再退回番号/片名搜索
      val after = runCatching { repository.getItemsByIds(server, ids) }
        .getOrDefault(emptyList())
      val snapshotPaths = snapshots.flatMap { it.mediaSourcePaths }.toSet()
      // 优先把「正片」当结果：兼容服务端有时会让正片与花絮都变成多版本容器，
      // 元数据回写必须落在正片上，不能落到被并进来的花絮上（否则花絮也被改名成正片）。
      val mergedCandidates = after.filter { item ->
        item.MediaSources.orEmpty().mapNotNull { it.Path }.count { it in snapshotPaths } >= 2
      }
      val byId = mergedCandidates.firstOrNull { it.Id == movieId } ?: mergedCandidates.firstOrNull()
      val bySearch = if (byId == null) {
        runCatching {
          repository.getItems(
            server = server,
            searchTerm = movie.Name ?: movieId,
            includeItemTypes = listOf("Movie", "Video"),
            recursive = true,
            isFolder = false,
            limit = 20,
            fields = SMART_MERGE_FIELDS,
          ).Items.firstOrNull { item ->
            item.MediaSources.orEmpty().mapNotNull { it.Path }
              .count { it in snapshotPaths } >= 2 || item.MediaSources.orEmpty().size >= 2
          }
        }.getOrNull()
      } else {
        null
      }
      val result = byId ?: bySearch
      if (result?.Id == null) {
        SmartMergeLog.error("绑定后未查到多版本结果 operationId=$operationId")
        val failed = running.copy(
          status = OP_VERIFY_FAILED,
          completedAt = System.currentTimeMillis(),
          metadataNote = "多版本合并接口已返回，但未查到结果条目；请在 Emby 中人工确认",
        )
        saveOperation(failed)
        pending = null
        _message.value = failed.metadataNote
        // 合并结果没确认：把合并前被复刻成正片的花絮元数据还原，别留下改了一半的状态。
        restoreExtras()
        return failed
      }

      // ── 阶段 2：确认结果条目已是正片的元数据 ──
      // 合并前已把正片身份字段复刻到花絮上，正常情况下结果条目已经是正片的元数据 ——
      // 这里先只读校验，一致就完全不写（与「合并同番号」一样不做无谓回写）；
      // 确实不一致才回写（仍只带身份字段，绝不带 MediaSources）。
      var transplanted = false
      var transplantNote = "元数据已按正片写入"
      runCatching {
        val resultRaw = EmbyClient.getItemRawJson(server, result.Id!!)
        val check0 = ExtraAttach.verifyMetadata(resultRaw, donorJson)
        if (check0.ok) {
          transplanted = true
          transplantNote = "元数据已按正片写入"
        } else {
          val rewritten = ExtraAttach.transplantMetadata(donorJson, resultRaw)
          val payload = ExtraAttach.withoutVersionBinding(rewritten)
          // POST 回 200 ≠ 落库（PersonMerger 踩过）：先 POST，回读校验不过再切 PUT
          var verb = EmbyClient.updateItemRawJson(server, result.Id!!, payload)
          val verifyRaw = EmbyClient.getItemRawJson(server, result.Id!!)
          val check = ExtraAttach.verifyMetadata(verifyRaw, donorJson)
          if (!check.ok) {
            SmartMergeLog.warn(
              "元数据 POST 未落库，切 PUT operationId=$operationId 差异=${check.mismatches.joinToString()}",
            )
            verb = EmbyClient.updateItemRawJson(server, result.Id!!, payload, preferPut = true)
            val verifyRaw2 = EmbyClient.getItemRawJson(server, result.Id!!)
            val check2 = ExtraAttach.verifyMetadata(verifyRaw2, donorJson)
            transplanted = check2.ok
            transplantNote = if (check2.ok) {
              "元数据已按正片写入（$verb）"
            } else {
              "元数据未完全落库：${check2.mismatches.joinToString()}；多版本本身已成功"
            }
          } else {
            transplanted = true
            transplantNote = "元数据已按正片写入（$verb）"
          }
        }
      }.onFailure { error ->
        SmartMergeLog.error("元数据回写失败 operationId=$operationId resultId=${result.Id}", error)
        transplantNote = "元数据回写失败：${error.message ?: error::class.simpleName}；多版本本身已成功"
      }

      val names = result.MediaSources.orEmpty().mapNotNull { source ->
        source.Name?.takeIf { it.isNotBlank() }
          ?: source.Path?.substringAfterLast('/')?.substringAfterLast('\\')
      }
      val done = running.copy(
        resultItemId = result.Id,
        resultVersionNames = names,
        status = OP_DONE,
        completedAt = System.currentTimeMillis(),
        metadataNote = transplantNote,
      )
      saveOperation(done)
      pending = null
      _message.value = "已把 ${extraIds.size} 个花絮绑定到「$movieName」；$transplantNote" +
        if (transplanted) "" else "，请到 Emby 核对元数据"
      SmartMergeLog.info(
        "花絮绑定完成 operationId=$operationId status=${done.status} " +
          "resultItemId=${result.Id} 元数据=$transplanted 版本=${names.joinToString("/")}",
      )
      done
    } catch (e: Throwable) {
      val reason = e.message ?: e::class.simpleName ?: "未知错误"
      SmartMergeLog.error("花絮绑定失败 operationId=${pending?.id ?: "-"}", e)
      // 失败时把合并前被复刻成正片的花絮元数据还原（能还原多少算多少）。
      restoreExtras()
      pending?.let { running ->
        saveOperation(
          running.copy(
            status = OP_FAILED,
            completedAt = System.currentTimeMillis(),
            error = "绑定失败：$reason",
          ),
        )
      }
      _message.value = "绑定失败：$reason"
      null
    } finally {
      mergeRunning.set(false)
    }
  }

  @Suppress("UNUSED_PARAMETER")
  private suspend fun performMerge(
    server: EmbyServer,
    candidate: SmartMergeCandidate,
    selectedPrimaryId: String?,
  ): SmartMergeOperation? {
    if (candidate.serverId != server.id) {
      _message.value = "候选属于其它服务器，已阻止合并"
      return null
    }
    if (_scanning.value) {
      _message.value = "正在扫描媒体库，请等扫描结束再合并"
      return null
    }
    if (!mergeRunning.compareAndSet(false, true)) {
      _message.value = "另一个合并正在进行，请稍后再试"
      return null
    }
    _message.value = null
    /**
     * 已经落盘、还停在 RUNNING 的操作。
     *
     * 合并失败的兜底要靠它：异常可能发生在 `MergeVersions` 之后、也可能发生在
     * 重查验证的路上，那时候记录已经写进账本了。以前 catch 里只弹一句提示，
     * 历史里就永远留着一条 RUNNING —— 用户既看不到原因，也不敢重试。
     */
    var pendingOperation: SmartMergeOperation? = null
    return try {
      if (candidate.status == STATUS_MERGED) {
        _message.value = "这个候选已经合并过，不能重复合并"
        return null
      }
      if (candidate.status == STATUS_IGNORED) {
        _message.value = "这个候选已被忽略"
        return null
      }
      // 跨媒体库组合的服务端语义未验证：宁可拒绝，也不要把两个库的条目强行合并。
      val libraries = candidate.items.mapNotNull { it.libraryId }.distinct()
      if (libraries.size > 1) {
        _message.value = "候选包含多个媒体库的条目（${libraries.size} 个），已阻止合并"
        return null
      }
      if (!EmbyClient.fetchIsAdmin(server)) {
        _message.value = "需要 Emby 管理员权限才能合并"
        return null
      }
      val ids = candidate.itemIds.distinct()
      if (ids.size < 2) {
        _message.value = "至少需要两个条目"
        return null
      }
      // 防止「已经合过、但本地状态没更新」：原始 Id 至少要有两个还在。
      val existing = runCatching { repository.getItemsByIds(server, ids) }
        .onFailure { error ->
          SmartMergeLog.error("合并前查询原条目失败 serverId=${server.id} ids=$ids", error)
        }
        .getOrDefault(emptyList())
      if (existing.mapNotNull { it.Id }.distinct().size < 2) {
        _message.value = "条目已发生变化（可能已经合并或删除），请重新扫描"
        return null
      }
      if (existing.any { it.MediaSources.orEmpty().size > 1 }) {
        _message.value = "其中已有条目是多版本状态，可能已经合并过；请重新扫描"
        return null
      }
      val operationId = "merge-${System.currentTimeMillis()}"
      val snapshots = try {
        ids.map { itemId ->
          val rawJson = EmbyClient.getItemRawJson(server, itemId)
          val item = json.decodeFromString<EmbyItem>(rawJson)
          journal.saveRawSnapshot(operationId, itemId, rawJson)
          SmartMergeItemSnapshot(
            itemId = itemId,
            name = item.Name.orEmpty(),
            path = item.Path,
            providerIds = item.ProviderIds,
            mediaSourcePaths = item.MediaSources.orEmpty().mapNotNull { it.Path },
            userDataJson = item.UserData?.let { json.encodeToString(it) },
            rawFile = "$operationId/${snapshotFileName(itemId)}.json",
          )
        }
      } catch (error: Throwable) {
        SmartMergeLog.error(
          "合并前快照不完整，已阻止执行 serverId=${server.id} operationId=$operationId ids=$ids",
          error,
        )
        journal.deleteSnapshots(operationId)
        _message.value = "无法完整保存合并前快照，已阻止合并：${error.message ?: error::class.simpleName}"
        return null
      }
      val running = SmartMergeOperation(
        id = operationId,
        serverId = server.id,
        candidateId = candidate.id,
        candidateCode = candidate.code,
        candidateTitle = candidate.title,
        originalItemIds = ids,
        snapshots = snapshots,
        status = OP_RUNNING,
        serverVersion = server.version,
        createdAt = System.currentTimeMillis(),
      )
      saveOperation(running)
      pendingOperation = running
      SmartMergeLog.info(
        "合并开始 serverId=${server.id} operationId=$operationId 候选=${candidate.id} " +
          "番号=${candidate.code} 条目=${ids.size} 快照=${snapshots.size}",
      )

      EmbyClient.mergeVersions(server, ids)
      SmartMergeLog.info("MergeVersions 已返回 operationId=$operationId")

      // 官方返回空 body，必须重新查询验证：优先找「MediaSources 数量 >= 2」的条目。
      val after = runCatching { repository.getItemsByIds(server, ids) }
        .onFailure { error ->
          SmartMergeLog.error("合并后重查原条目失败 operationId=$operationId ids=$ids", error)
        }
        .getOrDefault(emptyList())
      val snapshotPaths = snapshots.flatMap { it.mediaSourcePaths }.toSet()
      val byId = after.firstOrNull { item ->
        val paths = item.MediaSources.orEmpty().mapNotNull { it.Path }
        paths.count { it in snapshotPaths } >= 2
      } ?: after.firstOrNull()
      // 原 ItemId 可能全部失效：再用番号/标题在库内找一次多源条目。
      val bySearch = if (byId == null) {
        val term = candidate.code.ifBlank { candidate.title }
        runCatching {
          repository.getItems(
            server = server,
            searchTerm = term,
            includeItemTypes = listOf("Movie", "Video"),
            recursive = true,
            isFolder = false,
            limit = 20,
            fields = SMART_MERGE_FIELDS,
          ).Items.firstOrNull { item ->
            val paths = item.MediaSources.orEmpty().mapNotNull { it.Path }
            paths.count { it in snapshotPaths } >= 2 ||
              item.MediaSources.orEmpty().size >= 2
          }
        }.getOrNull()
      } else {
        null
      }
      val result = byId ?: bySearch
      val resultVersionNames = result?.MediaSources.orEmpty().mapNotNull { source ->
        source.Name?.takeIf { it.isNotBlank() }
          ?: source.Path?.substringAfterLast('/')?.substringAfterLast('\\')
      }
      val done = running.copy(
        resultItemId = result?.Id,
        resultVersionNames = resultVersionNames,
        status = if (result != null) OP_DONE else OP_VERIFY_FAILED,
        completedAt = System.currentTimeMillis(),
        error = if (result == null) "合并接口已返回，但未查询到组合后的条目；请在 Emby 中人工确认" else null,
      )
      saveOperation(done)
      // 终态已经落账，catch 里不必再补一条 —— 否则会把 DONE 改写成 FAILED
      pendingOperation = null
      SmartMergeLog.info(
        "合并结果 operationId=$operationId status=${done.status} " +
          "resultItemId=${done.resultItemId ?: "-"} 版本=${resultVersionNames.joinToString("/")}",
      )
      if (done.status == OP_DONE) {
        val next = _state.value.copy(
          candidates = _state.value.candidates.map {
            if (it.id == candidate.id) it.copy(status = STATUS_MERGED) else it
          },
        )
        _state.value = next
        journal.save(next)
        _message.value = "已提交合并：${candidate.title}"
      } else {
        _message.value = done.error
      }
      done
    } catch (e: Throwable) {
      val reason = e.message ?: e::class.simpleName ?: "未知错误"
      SmartMergeLog.error(
        "合并失败 operationId=${pendingOperation?.id ?: "-"} candidate=${candidate.id}",
        e,
      )
      // 把失败写进账本：历史里要能看见「哪一步、为什么」，而不是留一条永远 RUNNING
      pendingOperation?.let { running ->
        saveOperation(
          running.copy(
            status = OP_FAILED,
            completedAt = System.currentTimeMillis(),
            error = "合并失败：$reason",
          ),
        )
      }
      _message.value = "合并失败：$reason"
      null
    } finally {
      mergeRunning.set(false)
    }
  }

  fun split(server: EmbyServer, operation: SmartMergeOperation) {
    scope.launch {
      if (!SMART_MERGE_SPLIT_VERIFIED) {
        _message.value = "拆分接口尚未在测试服验证，已阻止执行；请先按阶段 0 清单验证"
        return@launch
      }
      val itemId = operation.resultItemId
      if (itemId.isNullOrBlank()) {
        _message.value = "没有可拆分的组合结果"
        return@launch
      }
      try {
        if (!EmbyClient.fetchIsAdmin(server)) {
          _message.value = "需要 Emby 管理员权限才能拆分"
          return@launch
        }
        EmbyClient.removeAlternateSources(server, itemId)
        val next = operation.copy(
          status = OP_SPLIT,
          completedAt = System.currentTimeMillis(),
          error = null,
        )
        saveOperation(next)
        SmartMergeLog.info("拆分已提交 operationId=${operation.id} resultItemId=$itemId")
        _message.value = "已调用拆分接口；请到 Emby 中核对文件与条目"
      } catch (e: Throwable) {
        SmartMergeLog.error("拆分失败 operationId=${operation.id} itemId=$itemId", e)
        saveOperation(
          operation.copy(
            status = OP_SPLIT_FAILED,
            completedAt = System.currentTimeMillis(),
            error = e.message ?: e::class.simpleName,
          ),
        )
        _message.value = "拆分失败：${e.message ?: e::class.simpleName}"
      }
    }
  }

  fun clearMessage() {
    _message.value = null
  }

  private fun saveOperation(operation: SmartMergeOperation) {
    val current = _state.value
    val operations = (listOf(operation) + current.operations.filterNot { it.id == operation.id })
      .take(50)
    val next = journal.prune(current.copy(operations = operations))
    _state.value = next
    journal.save(next)
  }

  private fun snapshotFileName(itemId: String): String =
    itemId.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)

  companion object {
    private const val SCAN_PAGE_SIZE = 200

    /**
     * 扫描字段：必须包含 ProviderIds / MediaStreams / People / Runtime / Path。
     * 不用默认 ITEM_FIELDS（缺 ProviderIds / MediaStreams / OriginalTitle）。
     */
    private const val SMART_MERGE_FIELDS =
      "BasicSyncInfo,MediaSourceCount,Overview,Genres,People,Studios,Taglines,MediaSources," +
        "MediaStreams,Tags,SortName,ProductionLocations,Path,Size,ProviderIds,OriginalTitle," +
        "ProductionYear,PremiereDate,DateCreated,RunTimeTicks"
  }
}
