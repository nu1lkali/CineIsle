package app.marlboroadvance.mpvex.ui.browser.emby.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.marlboroadvance.mpvex.domain.emby.EmbyItem

/**
 * 「花絮绑定到影片」全屏对话框。
 *
 * 从媒体库长按花絮进入：上方列出本次要挂上去的花絮（只读，来自长按项 + 同目录追加），
 * 中间搜索正片，点选一部作为元数据 donor，底部确认。
 *
 * 为什么是「搜正片」而不是「搜花絮」：花絮名字乱、刮不出来、没有番号，让用户搜它等于没搜；
 * 但是正片有完整元数据，用户凭片名/番号一搜就中。交互重心因此放在"选哪部正片"。
 *
 * 组件只负责"选谁"，不执行合并 —— 真正的两阶段绑定（MergeVersions + 元数据回写）
 * 在 SmartMergeManager.attachExtrasToMovie 里，回调 [onConfirm] 由调用方触发。
 */
@Composable
internal fun ExtraAttachSheet(
  extras: List<EmbyItem>,
  query: String,
  results: List<EmbyItem>,
  selectedMovie: EmbyItem?,
  loading: Boolean,
  imageUrl: (EmbyItem) -> String?,
  onQueryChange: (String) -> Unit,
  onSearch: () -> Unit,
  onSelectMovie: (EmbyItem) -> Unit,
  onDismiss: () -> Unit,
  onConfirm: (selectedExtras: List<EmbyItem>) -> Unit,
  errorMessage: String? = null,
) {
  // 花絮默认全选（长按项 + 同目录候选），用户可取消不想绑的
  var selectedExtraIds by remember(extras) {
    mutableStateOf(extras.mapNotNull { it.Id }.toSet())
  }
  val selectedExtras = extras.filter { it.Id != null && it.Id in selectedExtraIds }

  Dialog(
    onDismissRequest = onDismiss,
    // 满屏 edge-to-edge：默认的 Dialog 窗口会被系统栏裁一圈，状态栏 / 底部导航条区域
    // 露出的是下层页面。decorFitsSystemWindows = false 让窗口铺到屏幕物理边缘，Surface
    // 底色把这两条区域一起盖住；内容仍由下面的 systemBars padding 让开，不会被系统栏压住。
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false,
    ),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = MaterialTheme.colorScheme.background,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.systemBars)
          .imePadding(),
      ) {
        // ── 标题栏 ──
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "绑定花絮到影片",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              "把 ${selectedExtras.size} 个花絮作为额外版本挂到一部正片，元数据沿用正片",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, contentDescription = "关闭")
          }
        }

        // ── 来源花絮（只读）──
        Text(
          "要绑定的花絮",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        LazyColumn(
          modifier = Modifier.heightIn(max = 132.dp),
          contentPadding = PaddingValues(horizontal = 16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(extras, key = { it.Id ?: it.Name ?: "" }) { extra ->
            val id = extra.Id
            val checked = id != null && id in selectedExtraIds
            Card(
              onClick = {
                if (id != null) {
                  selectedExtraIds = if (id in selectedExtraIds) selectedExtraIds - id else selectedExtraIds + id
                }
              },
              modifier = Modifier.fillMaxWidth(),
              colors = CardDefaults.cardColors(
                containerColor = if (checked) {
                  MaterialTheme.colorScheme.secondaryContainer
                } else {
                  MaterialTheme.colorScheme.surfaceContainerLow
                },
              ),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(checked = checked, onCheckedChange = null)
                EmbyImage(
                  url = imageUrl(extra),
                  contentDescription = null,
                  modifier = Modifier.size(width = 28.dp, height = 40.dp).clip(RoundedCornerShape(4.dp)),
                )
                Text(
                  extra.Name ?: extra.Path?.substringAfterLast('/')?.substringAfterLast('\\') ?: "花絮",
                  style = MaterialTheme.typography.bodySmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(start = 8.dp).weight(1f),
                )
              }
            }
          }
        }

        // ── 警示条 ──
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
          Text(
            "Emby 合并时不指定主项目，绑定后会把正片的名称/番号/简介/演员整包写回；" +
              "播放进度与收藏保持合并结果自己的。合并前会完整快照，请核对结果。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(10.dp),
          )
        }

        HorizontalDivider()

        // ── 搜索正片 ──
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            placeholder = { Text("搜索正片：片名 / 番号 / ItemId") },
          )
          Button(onClick = onSearch, enabled = !loading && query.isNotBlank()) {
            Text("搜索")
          }
        }

        if (loading) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
        }

        errorMessage?.let {
          Text(
            it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }

        LazyColumn(
          modifier = Modifier.weight(1f),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (results.isEmpty() && !loading) {
            item {
              Text(
                if (query.isBlank()) "输入片名或番号搜索要绑定的正片" else "没有找到匹配的正片",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
              )
            }
          }
          items(results, key = { it.Id ?: it.Name ?: "" }) { movie ->
            val isSelected = selectedMovie?.Id == movie.Id
            Card(
              onClick = { onSelectMovie(movie) },
              modifier = Modifier.fillMaxWidth(),
              colors = CardDefaults.cardColors(
                containerColor = if (isSelected) {
                  MaterialTheme.colorScheme.secondaryContainer
                } else {
                  MaterialTheme.colorScheme.surfaceContainerLow
                },
              ),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                EmbyImage(
                  url = imageUrl(movie),
                  contentDescription = null,
                  modifier = Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(6.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    movie.Name ?: "未命名",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    listOfNotNull(
                      movie.ProductionYear?.toString(),
                      movie.ProviderIds.values.firstOrNull()?.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
                if (isSelected) {
                  Icon(
                    Icons.Filled.Check,
                    contentDescription = "已选为正片",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }

        // ── 底部确认 ──
        Surface(tonalElevation = 3.dp) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Filled.Link,
                contentDescription = null,
                tint = if (selectedMovie != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
              Text(
                if (selectedMovie == null) {
                  "请先搜索并选择一部正片"
                } else {
                  "将 ${selectedExtras.size} 个花絮绑定到「${selectedMovie.Name ?: "正片"}」"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp).weight(1f),
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("取消") }
              Button(
                onClick = { onConfirm(selectedExtras) },
                enabled = selectedMovie != null && !loading,
                modifier = Modifier.weight(1.4f),
              ) {
                Text("确认绑定（${selectedExtras.size} 花絮 → 1 正片）")
              }
            }
          }
        }
      }
    }
  }
}

