package app.marlboroadvance.mpvex.ui.browser.emby.unscraped

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.marlboroadvance.mpvex.domain.emby.EmbyClient
import app.marlboroadvance.mpvex.domain.emby.UnscrapedEntry
import app.marlboroadvance.mpvex.domain.emby.UnscrapedScrapeResult
import app.marlboroadvance.mpvex.domain.emby.UnscrapedScrapeState
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.ui.browser.components.BrowserTopBar
import app.marlboroadvance.mpvex.ui.browser.components.ClassicPageScaffold
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyImage
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import kotlinx.serialization.Serializable

@Serializable
object UnscrapedScanScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val vm: UnscrapedScanViewModel = viewModel(
      factory = UnscrapedScanViewModel.factory(context.applicationContext as android.app.Application),
    )
    val ui by vm.ui.collectAsState()
    val scanning by vm.scanning.collectAsState()
    val scanProgress by vm.scanProgress.collectAsState()
    val entries by vm.entries.collectAsState()
    val scraping by vm.scraping.collectAsState()
    val scrapeProgress by vm.scrapeProgress.collectAsState()
    val scrapeResults by vm.scrapeResults.collectAsState()
    val message by vm.message.collectAsState()

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message?.id) {
      val m = message ?: return@LaunchedEffect
      snackbar.showSnackbar(m.text)
      vm.clearMessage()
    }

    // 扫描进度条：扫描期间一直显示（total 未知时用不确定进度）
    ClassicPageScaffold(
      snackbarHostState = snackbar,
      topBar = {
        BrowserTopBar(
          title = "未刮削媒体扫描",
          isInSelectionMode = false,
          selectedCount = 0,
          totalCount = 0,
          onCancelSelection = {},
          onBackClick = { backStack.removeLastOrNull() },
        )
      },
    ) { padding ->
      if (scanning || scraping) {
        Column {
          val fraction = if (scanning && scanProgress.total > 0) {
            (scanProgress.scanned.toFloat() / scanProgress.total).coerceIn(0f, 1f)
          } else if (scraping && scrapeProgress.total > 0) {
            (scrapeProgress.done.toFloat() / scrapeProgress.total).coerceIn(0f, 1f)
          } else null
          if (fraction != null) {
            LinearProgressIndicator(
              progress = { fraction },
              modifier = Modifier.fillMaxWidth().height(3.dp),
            )
          } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp))
          }
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // ── 1. 选库 + 扫描 ──
        item {
          SectionCard(title = "① 选择媒体库并扫描") {
            if (ui.loading) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("正在读取媒体库…", style = MaterialTheme.typography.bodySmall)
              }
            } else if (ui.error != null) {
              Text(ui.error!!, color = MaterialTheme.colorScheme.error)
            } else if (ui.libraries.isEmpty()) {
              Text("当前服务器没有媒体库", style = MaterialTheme.typography.bodySmall)
            } else {
              Text(
                "只在勾选的库里查找未刮削条目；不选＝扫描全部。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
              )
              Spacer(Modifier.height(8.dp))
              FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ui.libraries.forEach { lib ->
                  val id = lib.Id.orEmpty()
                  FilterChip(
                    selected = id in ui.selectedLibraryIds,
                    onClick = { vm.toggleLibrary(id) },
                    label = { Text(lib.Name ?: id) },
                  )
                }
              }
              Spacer(Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = vm::selectAllLibraries) { Text("全选") }
                TextButton(onClick = vm::clearLibraries) { Text("清空") }
              }
            }
            Spacer(Modifier.height(8.dp))
            // 判据说明：让用户知道"什么算已刮削"，避免对结果数量困惑
            Text(
              "判定：无封面 / 简介 / 年份 / 外部 ID / 外部链接 的条目才算未刮削；" +
                "已有任一项就当作刮削过、跳过。番号只用于拼检索词，不参与判定。",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Switch(
                checked = ui.includeMissingOverview,
                onCheckedChange = vm::setIncludeMissingOverview,
                enabled = !scanning && !scraping,
              )
              Spacer(Modifier.width(8.dp))
              Text("同时包含「有封面但缺简介」的条目", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(8.dp))
            if (scanning) {
              val label = if (scanProgress.total > 0) {
                "扫描中 ${scanProgress.scanned}/${scanProgress.total}"
              } else "扫描中 ${scanProgress.scanned}"
              Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = vm::cancelScan, modifier = Modifier.weight(1f)) { Text("取消扫描") }
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.bodySmall)
              }
            } else {
              Button(
                onClick = vm::scan,
                enabled = !ui.loading && ui.error == null && ui.admin,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("开始扫描")
              }
              if (!ui.admin) {
                Text(
                  "当前账号不是管理员，无法执行刮削写入",
                  color = MaterialTheme.colorScheme.error,
                  style = MaterialTheme.typography.bodySmall,
                )
              }
            }
          }
        }

        // ── 2. 扫描结果 ──
        if (entries.isNotEmpty() || (scanning && entries.isNotEmpty())) {
          item {
            val selectedCount = entries.count { it.id in ui.selectedEntryIds }
            SectionCard(title = "② 扫描结果（${entries.size}）") {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  "已选 $selectedCount / ${entries.size}",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { vm.selectAllEntries(entries.map { it.id }) }) { Text("全选") }
                TextButton(onClick = vm::clearEntries) { Text("清空") }
              }
              Spacer(Modifier.height(4.dp))
              // 「覆盖已有封面」开关：与手动刮削对话框的 replaceAllImages 同义
              Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                  checked = ui.replaceAllImages,
                  onCheckedChange = vm::setReplaceAllImages,
                  enabled = !scraping,
                )
                Spacer(Modifier.width(8.dp))
                Text("同时替换封面", style = MaterialTheme.typography.bodySmall)
              }
              Spacer(Modifier.height(8.dp))
              if (scraping) {
                Button(onClick = vm::cancelScrape, modifier = Modifier.fillMaxWidth()) {
                  Text("取消批量刮削")
                }
              } else {
                Button(
                  onClick = vm::scrapeSelected,
                  enabled = selectedCount > 0 && ui.admin,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("对选中的 $selectedCount 项执行刮削")
                }
              }
            }
          }
          items(entries, key = { it.id }) { entry ->
            EntryRow(
              entry = entry,
              checked = entry.id in ui.selectedEntryIds,
              enabled = !scraping,
              onToggle = { vm.toggleEntry(entry.id) },
              server = ui.server,
            )
          }
        } else if (!scanning && scanProgress.scanned > 0) {
          item {
            SectionCard(title = "扫描结果") {
              Text("没有发现未刮削条目。", style = MaterialTheme.typography.bodyMedium)
            }
          }
        }

        // ── 3. 批量结果 ──
        if (ui.showCompleted && scrapeResults.isNotEmpty()) {
          item {
            SectionCard(title = "③ 批量刮削结果") {
              Text(
                "成功 ${scrapeProgress.success} · 失败 ${scrapeProgress.failed} · 共 ${scrapeProgress.total}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
              Spacer(Modifier.height(8.dp))
              val failures = scrapeResults.filter {
                it.state == UnscrapedScrapeState.FAILED || it.state == UnscrapedScrapeState.NO_MATCH
              }
              if (failures.isNotEmpty() && !scraping) {
                OutlinedButton(onClick = vm::retryFailed, modifier = Modifier.fillMaxWidth()) {
                  Text("重试失败项（${failures.size}）")
                }
                Spacer(Modifier.height(8.dp))
              }
              scrapeResults.forEach { result ->
                ResultRow(result)
              }
            }
          }
        }
      }
    }
  }

  @Composable
  private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        content()
      }
    }
  }

  @Composable
  private fun EntryRow(
    entry: UnscrapedEntry,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    server: app.marlboroadvance.mpvex.domain.emby.EmbyServer?,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable(enabled = enabled) { onToggle() }
        .padding(vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Checkbox(checked = checked, onCheckedChange = { onToggle() }, enabled = enabled)
      val imageTag = entry.item.ImageTags["Primary"]
      val url = if (server != null && imageTag != null) {
        EmbyClient.imageUrl(server, entry.id, "Primary", imageTag, maxWidth = 160)
      } else null
      EmbyImage(
        url = url,
        contentDescription = null,
        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)),
        contentScale = ContentScale.Crop,
      )
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
        Text(
          entry.reason,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
        )
      }
    }
  }

  @Composable
  private fun ResultRow(result: UnscrapedScrapeResult) {
    val (label, color) = when (result.state) {
      UnscrapedScrapeState.SUCCESS -> "成功${if (result.appliedName != null) " → ${result.appliedName}" else ""}" to
        MaterialTheme.colorScheme.primary
      UnscrapedScrapeState.NO_MATCH -> "无匹配" to MaterialTheme.colorScheme.tertiary
      UnscrapedScrapeState.FAILED -> "失败：${result.error.orEmpty()}" to MaterialTheme.colorScheme.error
      UnscrapedScrapeState.CANCELLED -> "已取消" to MaterialTheme.colorScheme.outline
      UnscrapedScrapeState.RUNNING -> "进行中…" to MaterialTheme.colorScheme.secondary
      UnscrapedScrapeState.PENDING -> "等待中" to MaterialTheme.colorScheme.outline
    }
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
      Text(
        result.title,
        modifier = Modifier.weight(1f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodySmall,
      )
      Spacer(Modifier.width(8.dp))
      // 状态在左、片名在右：片名过长时按宽带上限省略，绝不让它把「成功 / 无匹配 / 失败」挤掉
      Text(
        text = label,
        modifier = Modifier.widthIn(max = 200.dp),
        style = MaterialTheme.typography.bodySmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
