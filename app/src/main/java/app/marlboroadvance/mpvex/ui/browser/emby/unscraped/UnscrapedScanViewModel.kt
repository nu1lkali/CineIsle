package app.marlboroadvance.mpvex.ui.browser.emby.unscraped

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.marlboroadvance.mpvex.domain.emby.EmbyClient
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.EmbyRepository
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import app.marlboroadvance.mpvex.domain.emby.UnscrapedScanManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

data class UnscrapedUiState(
  val server: EmbyServer? = null,
  val libraries: List<EmbyItem> = emptyList(),
  val selectedLibraryIds: Set<String> = emptySet(),
  val admin: Boolean = true,
  val loading: Boolean = true,
  val error: String? = null,
  val selectedEntryIds: Set<String> = emptySet(),
  val showCompleted: Boolean = false,
  val replaceAllImages: Boolean = false,
  /** 严格模式：把"有封面/年份但没简介"的也当成未刮削（默认关闭，番号片常无简介） */
  val includeMissingOverview: Boolean = false,
)

class UnscrapedScanViewModel(application: Application) : AndroidViewModel(application), KoinComponent {
  private val repository by inject<EmbyRepository>()
  private val manager by inject<UnscrapedScanManager>()

  // 任务状态直接暴露 Manager 的 StateFlow（进程级，退出页面不丢）
  val scanning = manager.scanning
  val scanProgress = manager.scanProgress
  val entries = manager.entries
  val scraping = manager.scraping
  val scrapeProgress = manager.scrapeProgress
  val scrapeResults = manager.scrapeResults
  val message = manager.message

  private val _ui = MutableStateFlow(
    // 进程内重进页面：上一次的批量结果还在 Manager 里，直接展开结果区
    UnscrapedUiState(showCompleted = manager.scrapeResults.value.isNotEmpty()),
  )
  val ui: StateFlow<UnscrapedUiState> = _ui.asStateFlow()

  /** 首次收集标记：区分「首次进入（保留 Manager 里上一次的结果）」与「换服务器（应清空）」。 */
  private var initialized = false

  init {
    viewModelScope.launch {
      repository.currentServer.collect { server ->
        val previousId = _ui.value.server?.id
        val firstCollect = !initialized
        val serverChanged = !firstCollect && server?.id != previousId
        // 同一服务器重复 emit（登录态刷新等）直接忽略，别清掉正在跑的任务
        if (!firstCollect && !serverChanged) return@collect
        if (serverChanged) {
          manager.reset()
          _ui.value = UnscrapedUiState()
        }
        initialized = true
        if (server == null) {
          _ui.update { it.copy(loading = false, server = null, error = "还没有连接 Emby 服务器") }
          return@collect
        }
        val libraries = runCatching { repository.getVirtualFolders(server) }.getOrDefault(emptyList())
        val admin = withContext(Dispatchers.IO) {
          runCatching { EmbyClient.fetchIsAdmin(server) }.getOrDefault(true)
        }
        _ui.update {
          it.copy(
            server = server,
            libraries = libraries,
            // 默认全选，用户一点扫描即可；可手动收窄到某几个库
            selectedLibraryIds = libraries.mapNotNull { lib -> lib.Id }.toSet(),
            admin = admin,
            loading = false,
            error = null,
          )
        }
      }
    }
  }

  // ── 媒体库选择 ──
  fun toggleLibrary(id: String) = _ui.update {
    val next = if (id in it.selectedLibraryIds) it.selectedLibraryIds - id else it.selectedLibraryIds + id
    it.copy(selectedLibraryIds = next)
  }

  fun selectAllLibraries() = _ui.update {
    it.copy(selectedLibraryIds = it.libraries.mapNotNull { lib -> lib.Id }.toSet())
  }

  fun clearLibraries() = _ui.update { it.copy(selectedLibraryIds = emptySet()) }

  // ── 扫描 ──
  fun setIncludeMissingOverview(value: Boolean) =
    _ui.update { it.copy(includeMissingOverview = value) }

  fun scan() {
    val server = _ui.value.server ?: return
    _ui.update { it.copy(selectedEntryIds = emptySet(), showCompleted = false) }
    manager.scan(server, _ui.value.selectedLibraryIds.toList(), _ui.value.includeMissingOverview)
  }

  fun cancelScan() = manager.cancelScan()

  // ── 结果勾选 ──
  fun toggleEntry(id: String) = _ui.update {
    val next = if (id in it.selectedEntryIds) it.selectedEntryIds - id else it.selectedEntryIds + id
    it.copy(selectedEntryIds = next)
  }

  fun selectAllEntries(ids: List<String>) = _ui.update { it.copy(selectedEntryIds = ids.toSet()) }

  fun clearEntries() = _ui.update { it.copy(selectedEntryIds = emptySet()) }

  // ── 批量刮削 ──
  fun setReplaceAllImages(value: Boolean) = _ui.update { it.copy(replaceAllImages = value) }

  fun scrapeSelected() {
    val server = _ui.value.server ?: return
    val picked = manager.entries.value.filter { it.id in _ui.value.selectedEntryIds }
    if (picked.isEmpty()) {
      manager.postMessage("请先勾选要刮削的条目", error = true)
      return
    }
    _ui.update { it.copy(showCompleted = true) }
    manager.scrape(server, picked, _ui.value.replaceAllImages)
  }

  fun retryFailed() {
    val server = _ui.value.server ?: return
    _ui.update { it.copy(showCompleted = true) }
    manager.retryFailed(server, _ui.value.replaceAllImages)
  }

  fun cancelScrape() = manager.cancelScrape()

  fun setShowCompleted(value: Boolean) = _ui.update { it.copy(showCompleted = value) }

  fun clearMessage() = manager.clearMessage()

  companion object {
    fun factory(application: Application) = viewModelFactory {
      initializer { UnscrapedScanViewModel(application) }
    }
  }
}
