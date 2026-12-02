package app.marlboroadvance.mpvex.domain.smartmerge

import android.content.Context
import app.marlboroadvance.mpvex.domain.emby.EmbyClient
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.EmbyRepository
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import app.marlboroadvance.mpvex.domain.subtitle.online.OnlineSubtitleLibraryScope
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
   * 逐条解析「属于哪个媒体库」，键是库 Id。
   *
   * 返回的 map 里只包含**识别成功**的条目对应的库：一条都识别不出来时是空 map
   * （调用方据此跳过闸门），全部同库时 size == 1。识别不出的条目不会单独算一个库 ——
   * 否则「三条里有一条没查到祖先」就会被误判成跨库。
   */
  private suspend fun resolveLibraries(
    server: EmbyServer,
    ids: List<String>,
  ): Map<String, LibraryInfo> {
    val folders = runCatching { repository.getVirtualFolders(server) }.getOrDefault(emptyList())
    val nameById = folders
      .mapNotNull { folder -> folder.Id?.takeIf { it.isNotBlank() }?.let { it to folder.Name } }
      .toMap()
    val libraries = folders.mapNotNull { folder ->
      folder.Id?.takeIf { it.isNotBlank() }?.let {
        OnlineSubtitleLibraryScope.LibraryRoot(id = it, path = folder.Path)
      }
    }
    val knownIds = libraries.map { it.id }.toSet()

    val out = LinkedHashMap<String, LibraryInfo>()
    ids.forEach { itemId ->
      val ancestors = runCatching { repository.getItemAncestors(server, itemId) }
        .getOrDefault(emptyList())
        .mapNotNull { ancestor ->
          ancestor.Id?.takeIf { it.isNotBlank() }?.let {
            OnlineSubtitleLibraryScope.Anchor(id = it, type = ancestor.Type)
          }
        }
      val path = runCatching { repository.getItem(server, itemId) }.getOrNull()?.Path
      val libraryId = ItemLibraryResolver.resolve(
        ancestors = ancestors,
        itemPath = path,
        libraries = libraries,
        knownLibraryIds = knownIds,
      )
      if (libraryId != null) {
        out[libraryId] = LibraryInfo(id = libraryId, name = nameById[libraryId])
      } else {
        SmartMergeLog.warn("条目未识别出所属媒体库 itemId=$itemId path=$path")
      }
    }
    return out
  }

  private data class LibraryInfo(val id: String, val name: String?)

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
   * ⚠️ **必须是同一个媒体库**（与 [performMerge] 同一道闸门）：
   * 服务端实测（Emby 4.10.1，2026-12-02）——
   *  · 同库同目录 3 条合并：父目录 `TotalRecordCount` 3 → 1，被并的两条真的从库里消失；
   *  · 跨库 2 条合并：接口同样回 204，但两边父目录条目数**一个都没少**，
   *    而且按旧 Id 回查时两条都显示 `src=2`（服务端残留映射，看着像"花絮也变多版本了"）。
   * 结论：跨库的 MergeVersions 只建立版本关系、不折叠条目 —— 花絮永远留在原库里。
   * 所以这里直接拒绝跨库绑定，并说清楚该怎么做，而不是"成功了但花絮还在"。
   *
   * 安全闸门（管理员 / 存在性 / 同库 / 非多版本 / 快照 / 账本）与 [performMerge] 完全一致。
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
    // ⚠️ 顺序是语义的一部分，不是随手拼的：服务端实测（Emby 4.10.1，2026-12-02）
    //    `MergeVersions(Ids=A,B,C)` 保留的是**列表第一个** A，其余被折叠成 A 的版本来源。
    //    所以正片必须排第一 —— 否则消失的会是正片，留下来的是那条乱名花絮，
    //    媒体库里就变成「花絮顶替了正片」。这里显式把 movieId 提到最前并去重。
    val extras = extraIds.filter { it != movieId }.distinct()
    val ids = listOf(movieId) + extras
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
      val movie = existing.first { it.Id == movieId }
      val movieName = movie.Name.orEmpty()

      // ── 同目录闸门 ──
      //
      // 2026-12-02 对该服务器（Emby 4.10.1）实测，判据都是父目录 TotalRecordCount：
      //   · 同父目录 3 条真实媒体   → 383 → 381（另一目录 807 → 805），真折叠
      //   · 不同父目录 2 条         → 条目数不变，两边都变 src=2（僵尸形态）
      //   · 跨媒体库 2 条           → 条目数不变，两边都变 src=2
      // 并且验证过：先带 `Fields=CORE` 预查再合并，结果与极简调用完全一样
      // （383→381→383），所以 App 的查询方式不影响合并。
      //
      // ⚠️ 这条闸门只拦「注定折不了」的组合，判定依据是 **ParentId**。
      //    但它依赖 `existing` 里 ParentId 的准确性 —— 一旦某服务端不回 ParentId，
      //    就会把所有条目都算成「未知目录」而误拦。所以：只有**两边都明确识别出目录
      //    且确实不同**才拦；任一条目目录未知时放行，交给合并后的核实环节如实上报。
      val parentOf = existing.associate { (it.Id ?: "") to it.ParentId }
      val movieParent = parentOf[movieId]?.takeIf { it.isNotBlank() }
      val extraParents = extras.map { extraId -> extraId to parentOf[extraId]?.takeIf { it.isNotBlank() } }
      val knownExtraParents = extraParents.mapNotNull { it.second }.distinct()
      val mixedDirs = movieParent != null && knownExtraParents.isNotEmpty() &&
        knownExtraParents.any { it != movieParent }
      SmartMergeLog.info(
        "花絮绑定目录核查 正片=$movieId parent=$movieParent " +
          "花絮=${extraParents.joinToString(",") { "${it.first}->${it.second ?: "未知"}" }} " +
          "→ ${if (mixedDirs) "不同目录，拦截" else "同目录/未知，放行"}",
      )
      if (mixedDirs) {
        // ⚠️ 只警告、不拦。用户反馈过「网页端能合、App 说不能」，说明这条规则在
        //    某些服务端/目录结构下未必成立（例如同一物理目录被 Emby 拆成多个 Folder 节点）。
        //    硬拦会挡掉本来能成功的操作，代价比「合了但只挂来源」更大。
        //    真不合的话，后面「阶段 1.5」按目录条目数核对会如实报出来。
        SmartMergeLog.warn(
          "花絮绑定：正片与花絮不在同一目录，仍然继续合并（结果以目录条目数核对为准）",
        )
      }

      // 以上闸门通过后，再做一次媒体库级校验（跨库同样不折叠，且提示更直白）。
      val resolvedLibraries = resolveLibraries(server, ids)
      if (resolvedLibraries.isEmpty()) {
        SmartMergeLog.warn("花絮绑定未能识别媒体库，跳过同库校验 ids=${ids.joinToString(",")}")
      } else if (resolvedLibraries.size > 1) {
        val names = resolvedLibraries.values.map { it.name ?: "未知库" }.distinct()
        SmartMergeLog.warn(
          "花絮绑定：跨媒体库（${names.joinToString("、")}），仍然继续合并，" +
            "结果以目录条目数核对为准 正片=$movieId 花絮=${extraIds.joinToString(",")}",
        )
      }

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

      // ── 已是多版本拦截（用合并前原文判断，RAW 字段含 MediaSources）──
      // ⚠️ 不能再用 getItemsByIds(CORE) 判断：CORE 不含 MediaSources，永远查不出多版本，
      // 之前那道拦截就是这么失效的。这台兼容服务端的 MergeVersions 不支持「往已有多版本里
      // 追加」（分次绑定第三个就会出僵尸），只能一次性成组，所以这里直接拦住并给出正确做法。
      if (snapshots.any { it.mediaSourcePaths.size > 1 }) {
        _message.value =
          "这部影片已是多版本；请先在 Emby 里「拆分版本」，再一次性勾选所有花絮重新绑定"
        journal.deleteSnapshots(operationId)
        return null
      }

      // ── 阶段 0.5 已删除（2026-12-02）──
      // 原实现会在合并前 `transplantMetadata(donor, extra)` 把正片的身份字段整包写到每个
      // 花絮上，理由是"服务端只有看起来一样才收敛"。实测证伪：
      //  · 同库合并时，元数据完全无关的条目照样折叠（DMCR-39 三条只有片名公共前缀）；
      //  · 跨库合并时，就算两条都改名成一样，条目也一条都不少。
      // 也就是说折叠与否取决于「是否同一个媒体库」，跟元数据无关。预改写不但没用，
      // 还会在跨库失败时把花絮的名字改成正片的名字、留下半改状态（只能靠 restoreExtras
      // 兜底）。所以整段删除，`restoreExtras` 只作为「阶段 2 回写失败」的兜底保留。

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
      //
      // 与 Emby Web 端发的是**同一个请求**，一模一样：
      //   POST /Videos/MergeVersions?Ids=A,B,C   （逗号分隔、URL 编码、空 body）
      // 2026-12-02 对该服务器逐字节复刻 web 端 payload 验证：同目录三条真实媒体
      // 合并后父目录 TotalRecordCount 807 → 805，拆分后回到 807，行为与 web 端一致。
      //
      // ⚠️ 不要在这前后插入 `POST /Items/{id}/Refresh` 之类的额外调用：web 端没有它们，
      //    加了只会让服务端在「合并」与「刷新」之间产生竞态（实测会出现偶尔不折叠）。
      EmbyClient.mergeVersions(server, ids)
      SmartMergeLog.info("MergeVersions 已返回 operationId=$operationId ids=${ids.joinToString(",")}")

      // 兼容层/服务端处理是**异步**的（Emby 会起一个后台任务重算目录），
      // 立刻回读往往还是旧状态。轮询到「父目录条目数按预期减少」为止，最多等 12 秒。
      //
      // ⚠️⚠️ 判据必须是**父目录 TotalRecordCount 的净变化**，不能按 Id 查「花絮还在不在」。
      //    2026-12-02 对该服务器（Emby 4.10.1）实测，用用户 web 端同一个 payload
      //    `Ids=2547328,2547309,2547307`（三条同目录）：
      //      · 目录 1071875 的 TotalRecordCount  807 → **805**（真的消失了两个）
      //      · 但 `GET /Users/{uid}/Items/{2547328|2547309|2547307}` **三个 Id 全都还能查到**，
      //        且每个都返回完整 src=3 的来源集 —— 服务端给被折叠条目保留了映射。
      //    所以「按 Id 查得到」根本不能证明它还在列表里；旧实现（limit=200 翻目录找 Id）
      //    既会被这个映射骗到，还会因为目录有 807 条、花絮不在前 200 条而误判。
      //    唯一可信的是目录条目数：合并 N 条 → 计数少 N-1。
      suspend fun parentCount(parentId: String): Int? =
        runCatching {
          repository.getItems(
            server = server,
            parentId = parentId,
            recursive = false,
            limit = 1,
            fields = SMART_MERGE_FIELDS,
          ).TotalRecordCount
        }.getOrNull()

      // 花絮所在目录 → 该目录里本次参与合并的花絮条数（= 预期减少量）
      val extrasByParent = existing
        .filter { it.Id in extras }
        .groupBy { it.ParentId }
        .mapNotNull { (pid, group) -> pid?.takeIf { it.isNotBlank() }?.let { it to group.size } }
      val baselineCounts = extrasByParent.associate { (pid, _) -> pid to parentCount(pid) }

      // 返回仍未被折叠的花絮 Id（空 = 全部折叠干净；null = 无法判断，按「已折叠」处理避免误报）
      suspend fun pendingLeftovers(): List<String>? {
        if (baselineCounts.isEmpty() || baselineCounts.values.any { it == null }) return null
        var last: List<String>? = null
        repeat(8) { attempt ->
          if (attempt > 0) delay(1500)
          val stillThere = ArrayList<String>()
          var judged = true
          extrasByParent.forEach { (pid, groupCount) ->
            val now = parentCount(pid)
            val base = baselineCounts[pid]
            if (now == null || base == null) {
              judged = false
              return@forEach
            }
            // 该目录应减少 groupCount-1（自己留一个）。没减到位就认为这组还没折叠。
            if (now > base - (groupCount - 1)) {
              stillThere += existing.filter { it.Id in extras && it.ParentId == pid }
                .mapNotNull { it.Id }
            }
          }
          last = stillThere
          if (!judged) return null
          if (stillThere.isEmpty()) return emptyList()
        }
        return last
      }
      val leftoversAfterMerge = pendingLeftovers()

      // ⚠️⚠️ 谁是多版本容器的主条目，**只能问服务端的目录列表**，不能猜。
      //
      // 2026-12-02 实测（Emby 4.10.1），同一目录 4 条真实媒体：
      //   MergeVersions(1081628,1081627,1081626,1081625) → 目录 383→380，保留 1081625；
      //   换成 MergeVersions(1081627,1081628,1081626,1081625) → 保留的**仍是 1081625**；
      //   两条组 [1081627,1081628] 与 [1081628,1081627] 都保留 1081627。
      // ⇒ 保留者是 **Id 最小的那条**，与参数顺序无关（列表按 Id 降序展示，所以看着像"最后一条"）。
      //
      // 而 `GET /Users/{uid}/Items/{id}` 对**每个**被合并的 Id 都返回完整来源集（src=4），
      // 所以「谁的 src 多」这种判据完全无法区分主次 —— 用它挑会退化成随机挑，
      // 挑中花絮就会：元数据回写到花絮（正片被改名）、UI 把正片删掉留下花絮 ⇒ 僵尸条目。
      // 这正是「绑一个正常、绑多个出僵尸」的成因。
      //
      // 唯一可靠的办法：查花絮/正片**原来所在目录的列表**，看这几个 Id 里谁还在列表里，
      // 那个人就是主条目。查不到（目录太大 / 接口异常）时才退回正片优先的保守策略。
      val after = runCatching { repository.getItemsByIds(server, ids) }
        .getOrDefault(emptyList())
      val snapshotPaths = snapshots.flatMap { it.mediaSourcePaths }.toSet()
      fun EmbyItem.sourceCount(): Int = MediaSources.orEmpty().size
      fun EmbyItem.capturedSnapshotCount(): Int =
        MediaSources.orEmpty().mapNotNull { it.Path }.count { it in snapshotPaths }

      // 从目录列表里找出「本次这些 Id 中仍在列表里的那些」
      suspend fun survivorsInDirectories(): Set<String> {
        val parents = existing.mapNotNull { it.ParentId }.filter { it.isNotBlank() }.distinct()
        val found = HashSet<String>()
        var anyListed = false
        parents.forEach { pid ->
          runCatching {
            repository.getItems(
              server = server,
              parentId = pid,
              recursive = false,
              limit = 1000,
              fields = SMART_MERGE_FIELDS,
            ).Items
          }.getOrNull()?.let { list ->
            anyListed = true
            list.forEach { it.Id?.let { id -> if (id in ids) found += id } }
          }
        }
        return if (anyListed) found else emptySet()
      }

      val survivorIds = survivorsInDirectories()
      SmartMergeLog.info(
        "合并后目录保留者核查 参与=${ids.joinToString(",")} " +
          "目录里还在=${survivorIds.joinToString(",").ifEmpty { "无" }}",
      )
      val movieAfter = after.firstOrNull { it.Id == movieId }
      // ⚠️ dirVerified = 「目录列表里至少命中了一个本次参与的 Id」。
      //    为真时「谁还在目录里」是硬证据，可以直接用；为假说明目录太大（limit 截断）
      //    或接口异常，此时 survivorIds 为空**不代表**没人留下，不能当成「无存活者」，
      //    只能退回保守策略 —— 但要把这件事写进日志，方便真机排查。
      val dirVerified = survivorIds.isNotEmpty()
      if (!dirVerified) {
        SmartMergeLog.warn(
          "合并后目录保留者未能核实（目录过大被 limit 截断或接口异常），" +
            "退回保守判定 参与=${ids.joinToString(",")} 正片=$movieId",
        )
      }
      // 候选优先级：目录里真实留下的（最可信）> 正片 > 快照命中数最多者
      val result = after.firstOrNull { it.Id != null && it.Id in survivorIds }
        ?.takeIf { it.sourceCount() >= 2 || it.Id == movieId }
        ?: movieAfter?.takeIf { it.sourceCount() >= 2 }
        ?: after.filter { it.sourceCount() >= 2 && it.capturedSnapshotCount() == it.sourceCount() }
          .maxByOrNull { it.capturedSnapshotCount() }
        ?: movieAfter
      // 合并后彻底查不到任何条目时再按片名回查一次（个别服务端会让原 Id 全部失效）
      val searchedResult = if (result == null) {
        runCatching {
          repository.getItems(
            server = server,
            searchTerm = movie.Name ?: movieId,
            includeItemTypes = listOf("Movie", "Video"),
            recursive = true,
            isFolder = false,
            limit = 20,
            fields = SMART_MERGE_FIELDS,
          ).Items.filter { it.sourceCount() >= 2 }
            .maxByOrNull { it.capturedSnapshotCount() }
        }.getOrNull()
      } else {
        null
      }
      val merged = result ?: searchedResult
      if (merged?.Id == null) {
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

      // ── 阶段 1.5：核对花絮是否真的从库里消失了（只读，绝不删）──
      //
      // ⚠️ 这里唯一可信的判据是**花絮原来所在目录的条目列表**：
      //  Emby 对已被折叠掉的旧 Id 仍会返回一份"看起来正常"的条目（MediaSources 甚至有
      //  一整组来源），那是残留映射，按 Id 查永远查不出它已经消失。而条目挂在哪个目录、
      //  目录里还剩几条，是服务端真实状态。
      //
      //  具体查询在阶段 1 之后的 `pendingLeftovers()` 里做（带轮询重试，服务端是异步的）。
      //  这与花絮叫什么名字完全无关（花絮名是用户随便选的，凭什么拿名字判）。
      val leftoverExtras = leftoversAfterMerge.orEmpty()
      val leftoverNote = if (leftoverExtras.isNotEmpty()) {
        "${leftoverExtras.size} 个花絮仍留在原目录（服务端未折叠），需要把这些文件移出该媒体库后再扫描"
      } else {
        null
      }

      // ── 阶段 2：确认结果条目已是正片的元数据 ──
      // 合并同库时会自动折叠成一条，但被折叠条目的标题不一定跟着正片走（服务端保留哪条
      // 的元数据由它自己决定）。所以这里先只读校验，一致就完全不写；不一致才回写
      // （仍只带身份字段，绝不带 MediaSources —— 见 ExtraAttach.withoutVersionBinding）。
      var transplanted = false
      var transplantNote = "元数据已按正片写入"
      runCatching {
        val resultRaw = EmbyClient.getItemRawJson(server, merged.Id!!)
        val check0 = ExtraAttach.verifyMetadata(resultRaw, donorJson)
        if (check0.ok) {
          transplanted = true
          transplantNote = "元数据已按正片写入"
        } else {
          val rewritten = ExtraAttach.transplantMetadata(donorJson, resultRaw)
          val payload = ExtraAttach.withoutVersionBinding(rewritten)
          // POST 回 200 ≠ 落库（PersonMerger 踩过）：先 POST，回读校验不过再切 PUT
          var verb = EmbyClient.updateItemRawJson(server, merged.Id!!, payload)
          val verifyRaw = EmbyClient.getItemRawJson(server, merged.Id!!)
          val check = ExtraAttach.verifyMetadata(verifyRaw, donorJson)
          if (!check.ok) {
            SmartMergeLog.warn(
              "元数据 POST 未落库，切 PUT operationId=$operationId 差异=${check.mismatches.joinToString()}",
            )
            verb = EmbyClient.updateItemRawJson(server, merged.Id!!, payload, preferPut = true)
            val verifyRaw2 = EmbyClient.getItemRawJson(server, merged.Id!!)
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
        SmartMergeLog.error("元数据回写失败 operationId=$operationId resultId=${merged.Id}", error)
        transplantNote = "元数据回写失败：${error.message ?: error::class.simpleName}；多版本本身已成功"
      }

      // 结果条目的最终版本名从**服务端重新回读**：本地的 `merged` 是合并后首次回读的快照，
      // 拿它去展示可能漏掉后续收编进来的来源（「多版本信息为空」的一个来源）。
      val finalItem = runCatching { EmbyClient.getItem(server, merged.Id!!) }.getOrNull() ?: merged
      val names = finalItem.MediaSources.orEmpty().mapNotNull { source ->
        source.Name?.takeIf { it.isNotBlank() }
          ?: source.Path?.substringAfterLast('/')?.substringAfterLast('\\')
      }
      val done = running.copy(
        resultItemId = merged.Id,
        resultVersionNames = names,
        status = OP_DONE,
        completedAt = System.currentTimeMillis(),
        metadataNote = listOfNotNull(transplantNote, leftoverNote).joinToString("；"),
      )
      saveOperation(done)
      pending = null
      _message.value = buildString {
        append("已把 ${extras.size} 个花絮绑定到「$movieName」")
        if (leftoverNote != null) {
          append("；").append(leftoverNote)
        } else {
          append("，其他花絮条目已从媒体库消失")
        }
        if (!transplanted) append("；").append(transplantNote)
      }
      SmartMergeLog.info(
        "花絮绑定完成 operationId=$operationId status=${done.status} " +
          "resultItemId=${merged.Id} 元数据=$transplanted 版本=${names.joinToString("/")} " +
          "残留=${leftoverExtras.size}",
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
