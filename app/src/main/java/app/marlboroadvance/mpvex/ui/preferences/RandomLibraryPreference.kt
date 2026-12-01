package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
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
import org.koin.compose.koinInject

/**
 * 首页「媒体库」随机抽取的**参与名单**设置。
 *
 * ## 界面上是「参与」，存的是「排除」
 *
 * 勾选表示参与随机。偏好里落盘的是它的补集（见
 * [app.marlboroadvance.mpvex.preferences.BrowserPreferences.embyRandomLibraryExcluded]）——
 * 这样「什么都没配」天然等于「全部参与」，服务端新加的库也会自动进来，
 * 不需要用户每次加库都回来补勾。
 *
 * ## 为什么把服务器分组列在一个弹窗里
 *
 * key 自带服务器与账号（`serverId:userId|libraryId`），一台服务器的勾选动不到另一台。
 * 只列「第一台已登录服务器」的库会让人误以为多服务器下的库不在名单里，
 * 所以登录着的服务器全列出来，各自一个小组标题。
 */
@Composable
fun RandomLibraryPreference(preferences: BrowserPreferences) {
  val excluded by preferences.embyRandomLibraryExcluded.collectAsState()
  val repository = koinInject<EmbyRepository>()
  val scope = rememberCoroutineScope()

  var loading by remember { mutableStateOf(false) }
  var dialogOpen by remember { mutableStateOf(false) }
  var groups by remember { mutableStateOf<List<ServerLibraries>>(emptyList()) }

  Preference(
    icon = {
      Icon(
        Icons.Default.Shuffle,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    modifier = Modifier.settingsAnchor("参与随机的媒体库"),
    title = {
      Text("参与随机的媒体库", maxLines = 1, overflow = TextOverflow.Ellipsis)
    },
    summary = {
      Text(
        when {
          // 排除项可能来自已经删掉的库（列表暂时没加载，按条数说话即可）
          excluded.isEmpty() -> "全部媒体库都参与"
          else -> "已排除 ${excluded.size} 个媒体库"
        },
        color = MaterialTheme.colorScheme.outline,
      )
    },
    onClick = {
      // 先取完列表再弹窗：避免先弹一个空壳、数据到位后尺寸突变
      if (!loading) {
        loading = true
        scope.launch {
          val servers =
            runCatching { repository.getServers() }
              .getOrDefault(emptyList())
              .filter { it.isLoggedIn }
          groups =
            servers.mapNotNull { server ->
              val libraries =
                runCatching { repository.getVirtualFolders(server) }
                  .getOrDefault(emptyList())
                  .filter { it.Id != null }
              if (libraries.isEmpty()) null else ServerLibraries(server, libraries)
            }
          loading = false
          dialogOpen = true
        }
      }
    },
  )

  if (!dialogOpen) return

  AlertDialog(
    onDismissRequest = { dialogOpen = false },
    title = { Text("参与随机的媒体库") },
    text = {
      if (groups.isEmpty()) {
        Text("没有可用的媒体库")
      } else {
        Column {
          // 一键回到默认：清空排除项 = 全部参与
          Row(modifier = Modifier.fillMaxWidth()) {
            TextButton(
              onClick = { preferences.embyRandomLibraryExcluded.set(emptySet()) },
            ) {
              Text("全部参与")
            }
          }
          LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
            groups.forEach { group ->
              item(key = "server-${group.server.id}") {
                Text(
                  text = group.server.name,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.primary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
              }
              items(group.libraries, key = { "${group.server.id}-${it.Id}" }) { library ->
                val libraryId = library.Id ?: return@items
                val libraryKey =
                  OnlineSubtitleLibraryScope.key(
                    serverId = group.server.id,
                    userId = group.server.userId,
                    libraryId = libraryId,
                  )
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Checkbox(
                    checked = libraryKey !in excluded,
                    onCheckedChange = { checked ->
                      preferences.embyRandomLibraryExcluded.set(
                        if (checked) excluded - libraryKey else excluded + libraryKey,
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
      }
    },
    confirmButton = {
      TextButton(onClick = { dialogOpen = false }) {
        Text("完成")
      }
    },
  )
}

/** 弹窗里的一台服务器及其媒体库。 */
private data class ServerLibraries(
  val server: EmbyServer,
  val libraries: List<EmbyItem>,
)
