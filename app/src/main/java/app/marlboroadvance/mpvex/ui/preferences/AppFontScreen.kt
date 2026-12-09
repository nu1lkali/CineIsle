package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.AppearancePreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.ui.theme.AppFont
import app.marlboroadvance.mpvex.ui.theme.AppFontAsset
import app.marlboroadvance.mpvex.ui.theme.AppFontStore
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import app.marlboroadvance.mpvex.utils.net.RemoteEndpoints
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import java.util.Locale

/**
 * 设置 → 外观 → 字体。
 *
 * ## 为什么是「先下载再应用」而不是选完立刻生效
 *
 * 字体文件 8~16 MB，随安装包分发会让所有用户替一个可能没人用的功能买单
 * （一款中文全字库字体比整个 APK 的一半还大）。所以这里做成**按需下载**：
 * 没下载过的条目点一下会先说明体积与授权，用户确认后再拉取，落地成功才切换。
 *
 * ## 状态只有三种，不要第四种
 *
 * 「使用中 / 已下载 / 未下载」，全部由偏好 + 磁盘文件推导，不额外存状态 ——
 * 存了就会出现「设置说已装、文件其实被清了」这种只能靠清数据解决的死状态。
 */
@Serializable
object AppFontScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
  @Composable
  override fun Content() {
    val preferences = koinInject<AppearancePreferences>()
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val scope = rememberCoroutineScope()

    val currentKey by preferences.appFont.collectAsState()
    val mirror by preferences.appFontMirror.collectAsState()
    val current = AppFont.fromKey(currentKey)

    // 正在下载的字体与进度（只允许一个在跑，避免多个大文件抢带宽）
    var downloading by remember { mutableStateOf<AppFont?>(null) }
    var progress by remember { mutableStateOf(0f) }
    // 待确认下载的字体（先讲清体积和授权）
    var pending by remember { mutableStateOf<AppFont?>(null) }
    // 待确认删除的字体
    var pendingDelete by remember { mutableStateOf<AppFont?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showMirrorDialog by remember { mutableStateOf(false) }

    // 磁盘状态不是 Compose 状态：安装 / 删除后用它把界面手动推一帧
    var diskStamp by remember { mutableStateOf(0) }

    /**
     * 单个文件的下载地址。
     *
     * 优先级：自填镜像前缀 > 字体自带的第三方直链 > 本项目发布资产。
     * 镜像放最前，是因为它是用户拿来救急的（GitHub 直连不通时）—— 用户既然填了前缀，
     * 说明已经把文件搬到能访问的地方，此时不该再被字体作者的域名盖掉。
     */
    fun urlFor(asset: AppFontAsset): String? {
      val base = mirror.trim()
      if (base.isNotEmpty()) {
        return base.trimEnd('/') + "/" + asset.assetName
      }
      asset.url?.let { return it }
      return RemoteEndpoints.githubReleaseAsset(
        repoUrl = context.getString(R.string.github_repo_url),
        tag = RemoteEndpoints.FONT_RELEASE_TAG,
        assetName = asset.assetName,
      )
    }

    fun startDownload(font: AppFont) {
      if (downloading != null) return
      downloading = font
      progress = 0f
      scope.launch {
        val ok =
          runCatching {
            AppFontStore.install(
              context = context,
              font = font,
              urlFor = { asset -> urlFor(asset) },
              onProgress = { progress = it },
            )
          }.getOrDefault(false)
        downloading = null
        diskStamp++
        if (ok) {
          preferences.appFont.set(font.key)
        } else {
          errorText = font.title
        }
      }
    }

    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Text(
              text = "字体",
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.primary,
            )
          },
          navigationIcon = {
            IconButton(onClick = backstack::removeLastOrNull) {
              Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
              )
            }
          },
        )
      },
    ) { padding ->
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
      ) {
        item {
          PreferenceSectionHeader(title = "应用字体")
        }
        item {
          PreferenceCard {
            // 系统默认
            FontRow(
              title = AppFont.System.title,
              detail = AppFont.System.detail,
              stateText = if (current == AppFont.System) "使用中" else "",
              highlighted = current == AppFont.System,
              busy = false,
              onClick = { preferences.appFont.set(AppFont.System.key) },
            )
            AppFont.downloadableFonts.forEach { font ->
              PreferenceDivider()
              val installed =
                remember(font, diskStamp) { AppFontStore.isInstalled(context, font) }
              val bytes = remember(font, diskStamp) { AppFontStore.installedBytes(context, font) }
              val busy = downloading == font
              FontRow(
                title = font.title,
                detail = font.detail,
                stateText =
                  when {
                    busy -> "下载中 ${(progress * 100).toInt()}%"
                    current == font -> "使用中"
                    installed -> "已下载 · ${formatBytes(bytes)}"
                    else -> "下载 · ${formatBytes(font.approxBytes)}"
                  },
                highlighted = current == font,
                busy = busy,
                progressFraction = if (busy) progress else null,
                onClick = {
                  if (busy) return@FontRow
                  when {
                    current == font -> Unit
                    installed -> preferences.appFont.set(font.key)
                    else -> pending = font
                  }
                },
                onLongClick = {
                  if (installed && !busy) pendingDelete = font
                },
              )
            }
          }
        }

        item {
          PreferenceSectionHeader(title = "说明")
        }
        item {
          PreferenceCard {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
              Text(
                text = "字体不随安装包分发，选中条目时按需下载，只在本地保存你真正用到的几款。",
                style = MaterialTheme.typography.bodyMedium,
              )
              Spacer(Modifier.height(8.dp))
              Text(
                text = "清单里每款字体都可免费商用，且按原文件分发、不做裁剪或改造（部分厂商的许可不允许改编字形）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
              )
              Spacer(Modifier.height(8.dp))
              Text(
                text = "霞鹜系两款直接从作者发布页获取，其余由项目发布页提供；下方填写镜像地址时按文件名就近取，两类都适用。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
              )
              Spacer(Modifier.height(8.dp))
              Text(
                text = "日文字幕、番剧建议用「思源黑体（日文）」：假名与汉字都按日文字形渲染，不会出现中日写法混排。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
              )
              Spacer(Modifier.height(8.dp))
              Text(
                text = "播放器里的自绘界面会跟着换；GSY / VLC 内核的系统控件与字幕渲染不受影响。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
              )
              Spacer(Modifier.height(8.dp))
              Text(
                text = "长按已下载的字体可以删除它的文件。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
              )
            }
          }
        }

        item {
          PreferenceSectionHeader(title = "下载地址")
        }
        item {
          PreferenceCard {
            MirrorRow(
              summary =
                if (mirror.isBlank()) {
                  "默认从项目发布页下载；直连失败时可填自建镜像前缀（以 / 结尾）"
                } else {
                  mirror
                },
              onClick = { showMirrorDialog = true },
            )
          }
        }
      }
    }

    // 下载确认：体积 + 授权先讲清楚，避免「点一下就偷偷下了 16 MB」
    pending?.let { font ->
      AlertDialog(
        onDismissRequest = { pending = null },
        title = { Text("下载 ${font.title}") },
        text = {
          Column {
            Text("约 ${formatBytes(font.approxBytes)}，下载后保存在应用内，可随时删除。")
            Spacer(Modifier.height(8.dp))
            Text(
              text = font.license,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.outline,
            )
          }
        },
        confirmButton = {
          TextButton(onClick = {
            pending = null
            startDownload(font)
          }) { Text("下载并应用") }
        },
        dismissButton = { TextButton(onClick = { pending = null }) { Text("取消") } },
      )
    }

    pendingDelete?.let { font ->
      AlertDialog(
        onDismissRequest = { pendingDelete = null },
        title = { Text("删除 ${font.title}") },
        text = {
          Text(
            if (current == font) {
              "删除后界面会立刻恢复系统字体，之后想再用需要重新下载。"
            } else {
              "删除后可以重新下载。"
            },
          )
        },
        confirmButton = {
          TextButton(onClick = {
            val wasCurrent = current == font
            AppFontStore.delete(context, font)
            if (wasCurrent) preferences.appFont.set(AppFont.System.key)
            pendingDelete = null
            diskStamp++
          }) { Text("删除") }
        },
        dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
      )
    }

    errorText?.let { title ->
      AlertDialog(
        onDismissRequest = { errorText = null },
        title = { Text("下载失败") },
        text = {
          Text("$title 没有下载成功。可能是网络不通或地址失效，可以换一个网络重试，或在下方填写可用的镜像地址。")
        },
        confirmButton = { TextButton(onClick = { errorText = null }) { Text("知道了") } },
      )
    }

    if (showMirrorDialog) {
      MirrorDialog(
        initial = mirror,
        onDismiss = { showMirrorDialog = false },
        onConfirm = {
          preferences.appFontMirror.set(it.trim())
          showMirrorDialog = false
        },
      )
    }
  }

  /** 单行字体条目：标题 / 说明 / 右侧状态，下载中显示进度条。 */
  @OptIn(ExperimentalFoundationApi::class)
  @Composable
  private fun FontRow(
    title: String,
    detail: String,
    stateText: String,
    highlighted: Boolean,
    busy: Boolean,
    progressFraction: Float? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .combinedClickable(onClick = onClick, onLongClick = onLongClick)
          .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.height(2.dp))
          Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
          )
        }
        Spacer(Modifier.size(12.dp))
        when {
          busy -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          highlighted ->
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                Icons.Outlined.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
              Spacer(Modifier.size(4.dp))
              Text(
                text = stateText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          else ->
            Text(
              text = stateText,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
      }
      if (progressFraction != null) {
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
          progress = { progressFraction.coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth(),
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
      }
    }
  }

  /** 「镜像地址」行：图标 + 标题 + 当前值，点击弹输入框。 */
  @OptIn(ExperimentalFoundationApi::class)
  @Composable
  private fun MirrorRow(
    summary: String,
    onClick: () -> Unit,
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .combinedClickable(onClick = onClick)
          .padding(horizontal = 20.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        Icons.Outlined.CloudDownload,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.primary,
      )
      Spacer(Modifier.size(16.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "镜像地址（可选）",
          style = MaterialTheme.typography.bodyLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
          text = summary,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
        )
      }
    }
  }

  /** 镜像地址输入。空串 = 恢复默认（项目发布页）。 */
  @Composable
  private fun MirrorDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
  ) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text("镜像地址") },
      text = {
        Column {
          OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            label = { Text("下载地址前缀") },
            placeholder = { Text("https://example.com/fonts/") },
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(8.dp))
          Text(
            text = "填了之后按「前缀 + 文件名」下载，所以前缀要以 / 结尾；清空即恢复默认。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
          )
        }
      },
      confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text("保存") } },
      dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
  }

  /** 8.4 MB / 820 KB —— 只用于展示体积，不需要精确到小数后两位。 */
  private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = 1024.0
    val mb = kb * 1024
    return when {
      bytes < mb -> String.format(Locale.US, "%.0f KB", bytes / kb)
      else -> String.format(Locale.US, "%.1f MB", bytes / mb)
    }
  }
}
