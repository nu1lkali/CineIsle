package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.domain.emby.EmbyItem
import app.marlboroadvance.mpvex.domain.emby.EmbyRepository
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import app.marlboroadvance.mpvex.domain.subtitle.online.OnlineSubtitleLibraryScope
import app.marlboroadvance.mpvex.preferences.BrowserPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import kotlinx.coroutines.launch
import me.zhanghai.compose.preference.Preference
import me.zhanghai.compose.preference.SwitchPreference
import org.koin.compose.koinInject

/**
 * 「中文字幕」丝带角标的**媒体库范围**设置。
 *
 * ## 为什么是两个控件
 *
 * 单个"勾选列表"在这里必然歧义：勾选区既是"要显示的库"，又得能表达"全部显示"
 * 这个默认态 —— 用户把勾全去掉时，到底该"一个都不显示"还是"回到全部"说不清。
 * 拆成一个开关 + 一个列表就消失了：
 * - 开关关（默认）＝ 全部媒体库显示，列表根本不出现（也就不会被误改）；
 * - 开关开 ＝ 只显示勾选的库，一个都没勾就是都不显示。
 *
 * 列表项只在开关打开时渲染，省掉一个 disabled 态（禁用行既难点又能点出困惑）。
 *
 * ## 数据来源
 *
 * 库列表走 [EmbyRepository.getVirtualFolders]（`/Users/{uid}/Views`），与「网络字幕
 * 排除媒体库」同一口径；key 也用 [OnlineSubtitleLibraryScope.key]，两处配置互不干扰
 * 但格式一致。
 */
@Composable
fun ChineseSubtitleBadgeScopePreference(preferences: BrowserPreferences) {
  val scoped by preferences.embyChineseSubtitleBadgeScoped.collectAsState()
  val selected by preferences.embyChineseSubtitleBadgeLibraries.collectAsState()

  SwitchPreference(
    icon = {
      Icon(
        Icons.Outlined.Label,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    value = scoped,
    onValueChange = { preferences.embyChineseSubtitleBadgeScoped.set(it) },
    modifier = Modifier.settingsAnchor("中文字幕角标按媒体库显示"),
    title = {
      Text("中文字幕角标按媒体库显示", maxLines = 1, overflow = TextOverflow.Ellipsis)
    },
    summary = {
      Text(
        "关闭时全部媒体库都显示",
        color = MaterialTheme.colorScheme.outline,
      )
    },
  )

  if (!scoped) return

  PreferenceDivider()

  val repository = koinInject<EmbyRepository>()
  val scope = rememberCoroutineScope()
  var loading by remember { mutableStateOf(false) }
  var pickerOpen by remember { mutableStateOf(false) }
  var pickerServer by remember { mutableStateOf<EmbyServer?>(null) }
  var pickerLibraries by remember { mutableStateOf<List<EmbyItem>>(emptyList()) }

  Preference(
    icon = {
      Icon(
        Icons.Outlined.VideoLibrary,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    modifier = Modifier.settingsAnchor("选择显示角标的媒体库"),
    title = {
      Text("选择显示角标的媒体库", maxLines = 1, overflow = TextOverflow.Ellipsis)
    },
    summary = {
      Text(
        if (selected.isEmpty()) "一个都没选（都不显示）" else "已选择 ${selected.size} 个媒体库",
        color = MaterialTheme.colorScheme.outline,
      )
    },
    onClick = {
      // 先取完列表再弹：避免先弹一个 loading 尺寸的小窗、数据到位后尺寸突变
      if (!loading) {
        loading = true
        scope.launch {
          val server =
            runCatching { repository.getServers() }
              .getOrDefault(emptyList())
              .firstOrNull { it.isLoggedIn }
          val libraries =
            if (server == null) {
              emptyList()
            } else {
              runCatching { repository.getVirtualFolders(server) }
                .getOrDefault(emptyList())
                .filter { it.Id != null }
            }
          pickerServer = server
          pickerLibraries = libraries
          loading = false
          pickerOpen = true
        }
      }
    },
  )

  val server = pickerServer
  if (pickerOpen && server != null) {
    AlertDialog(
      onDismissRequest = { pickerOpen = false },
      title = { Text("显示角标的媒体库") },
      text = {
        if (pickerLibraries.isEmpty()) {
          Text("没有可用的媒体库")
        } else {
          // 批量操作只动当前弹窗里可见的库，保留其它服务器的勾选（不串台）
          val visibleKeys =
            pickerLibraries.mapNotNull { library ->
              library.Id?.let {
                OnlineSubtitleLibraryScope.key(
                  serverId = server.id,
                  userId = server.userId,
                  libraryId = it,
                )
              }
            }.toSet()
          Column {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
              TextButton(onClick = { preferences.embyChineseSubtitleBadgeLibraries.set(selected + visibleKeys) }) {
                Text("全选")
              }
              TextButton(onClick = { preferences.embyChineseSubtitleBadgeLibraries.set(selected - visibleKeys) }) {
                Text("取消全选")
              }
              TextButton(
                onClick = {
                  preferences.embyChineseSubtitleBadgeLibraries.set(
                    (selected - visibleKeys) + (visibleKeys - selected),
                  )
                },
              ) {
                Text("反选")
              }
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
              items(pickerLibraries, key = { it.Id ?: it.Name ?: "" }) { library ->
                val libraryId = library.Id ?: return@items
                val libraryKey =
                  OnlineSubtitleLibraryScope.key(
                    serverId = server.id,
                    userId = server.userId,
                    libraryId = libraryId,
                  )
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Checkbox(
                    checked = libraryKey in selected,
                    onCheckedChange = { checked ->
                      preferences.embyChineseSubtitleBadgeLibraries.set(
                        if (checked) selected + libraryKey else selected - libraryKey,
                      )
                    },
                  )
                  Text(
                    library.Name ?: "未命名媒体库",
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { pickerOpen = false }) {
          Text("完成")
        }
      },
    )
  }
}
