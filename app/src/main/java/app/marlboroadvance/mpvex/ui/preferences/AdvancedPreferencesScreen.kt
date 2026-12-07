package app.marlboroadvance.mpvex.ui.preferences

import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Cached
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastJoinToString
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.compose.material.icons.outlined.Language
import androidx.compose.runtime.collectAsState
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.database.MpvExDatabase
import app.marlboroadvance.mpvex.domain.emby.EmbyHttp
import app.marlboroadvance.mpvex.domain.thumbnail.ThumbnailRepository
import app.marlboroadvance.mpvex.preferences.AdvancedPreferences
import app.marlboroadvance.mpvex.preferences.ApiProtocol
import app.marlboroadvance.mpvex.preferences.NetworkPreferences
import app.marlboroadvance.mpvex.preferences.SettingsManager
import app.marlboroadvance.mpvex.preferences.UaPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.domain.emby.EmbyUaPreset
import app.marlboroadvance.mpvex.domain.emby.EmbyUserAgent
import androidx.compose.material3.TextField
import me.zhanghai.compose.preference.ListPreference
import me.zhanghai.compose.preference.TextFieldPreference
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.presentation.components.ConfirmDialog
import app.marlboroadvance.mpvex.presentation.crash.CrashActivity
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import app.marlboroadvance.mpvex.utils.media.OpenDocumentTreeContract
import app.marlboroadvance.mpvex.utils.history.RecentlyPlayedOps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import me.zhanghai.compose.preference.Preference
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import me.zhanghai.compose.preference.SwitchPreference
import me.zhanghai.compose.preference.TwoTargetIconButtonPreference
import org.koin.compose.koinInject
import java.io.File
import kotlin.io.path.deleteIfExists
import kotlin.io.path.outputStream
import kotlin.io.path.readLines

@Serializable
object AdvancedPreferencesScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val preferences = koinInject<AdvancedPreferences>()
    val networkPreferences = koinInject<NetworkPreferences>()
    val uaPreferences = koinInject<UaPreferences>()
    val settingsManager = koinInject<SettingsManager>()
    val scope = rememberCoroutineScope()
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var importStats by remember { mutableStateOf<SettingsManager.ImportStats?>(null) }
    var exportStats by remember { mutableStateOf<SettingsManager.ExportStats?>(null) }

    // Export settings launcher
    val exportLauncher =
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/xml"),
      ) { uri ->
        uri?.let {
          scope.launch {
            settingsManager.exportSettings(it).fold(
              onSuccess = { stats ->
                exportStats = stats
                showExportDialog = true
              },
              onFailure = { error ->
                Toast.makeText(
                  context,
                  "导出失败：${error.message}",
                  Toast.LENGTH_LONG,
                ).show()
              },
            )
          }
        }
      }

    // Import settings launcher
    val importLauncher =
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
      ) { uri ->
        uri?.let {
          scope.launch {
            settingsManager.importSettings(it).fold(
              onSuccess = { stats ->
                importStats = stats
                showImportDialog = true
              },
              onFailure = { error ->
                Toast.makeText(
                  context,
                  "导入失败：${error.message}",
                  Toast.LENGTH_LONG,
                ).show()
              },
            )
          }
        }
      }

    // Export results dialog
    if (showExportDialog && exportStats != null) {
      AlertDialog(
        onDismissRequest = { showExportDialog = false },
        title = { Text("导出完成", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState()),
          ) {
            Text(
              "已导出 ${exportStats?.totalExported} 项设置。"
            )
            val dropped = exportStats?.passwordDroppedFor.orEmpty()
            if (dropped.isNotEmpty()) {
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text =
                  "出于安全考虑，以下连接的密码没有写入备份文件：\n" +
                    dropped.joinToString("、") +
                    "\n\n导入后请重新输入这些连接的密码。",
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        },
        confirmButton = {
          TextButton(onClick = { showExportDialog = false }) {
            Text("好")
          }
        },
      )
    }

    // Import results dialog
    if (showImportDialog && importStats != null) {
      AlertDialog(
        onDismissRequest = { showImportDialog = false },
        title = { Text("导入完成", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState()),
          ) {
            Text(
              "成功导入：${importStats?.imported}\n" +
                "失败：${importStats?.failed}\n" +
                "备份版本：${importStats?.version}\n\n" +
                "请重启应用使全部改动生效。",
            )
            val notices = importStats?.notices.orEmpty()
            if (notices.isNotEmpty()) {
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = notices.joinToString("\n"),
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        },
        confirmButton = {
          TextButton(onClick = { showImportDialog = false }) {
            Text("好")
          }
        },
      )
    }

    Scaffold(
      topBar = {
        TopAppBar(
          title = { 
            Text(
              text = stringResource(R.string.pref_advanced),
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.primary,
            )
          },
          navigationIcon = {
            IconButton(onClick = backStack::removeLastOrNull) {
              Icon(
                Icons.AutoMirrored.Default.ArrowBack, 
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
              )
            }
          },
        )
      },
    ) { padding ->
      ProvidePreferenceLocals {
        val locationPicker =
          rememberLauncherForActivityResult(
            OpenDocumentTreeContract(),
          ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult

            val flags = Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
            preferences.mpvConfStorageUri.set(uri.toString())

            // Auto-create standard MPV folder structure
            scope.launch(Dispatchers.IO) {
              runCatching {
                val tree = DocumentFile.fromTreeUri(context, uri)
                if (tree != null && tree.exists() && tree.canWrite()) {
                  val subdirs = listOf("fonts", "script-opts", "scripts", "shaders")
                  for (name in subdirs) {
                    val existing = tree.listFiles().firstOrNull {
                      it.isDirectory && it.name?.equals(name, ignoreCase = true) == true
                    }
                    if (existing == null) {
                      tree.createDirectory(name)
                    }
                  }
                  // Create default mpv.conf if missing
                  val hasConf = tree.listFiles().any {
                    it.isFile && it.name?.equals("mpv.conf", ignoreCase = true) == true
                  }
                  if (!hasConf) {
                    tree.createFile("application/octet-stream", "mpv.conf")
                  }
                  withContext(Dispatchers.Main) {
                    Toast.makeText(context, "MPV 目录已就绪 ✓", Toast.LENGTH_SHORT).show()
                  }
                }
              }.onFailure { e ->
                android.util.Log.e("AdvancedPrefs", "Error creating MPV directory structure", e)
              }
            }
          }
        val mpvConfStorageLocation by preferences.mpvConfStorageUri.collectAsState()
        val listState = rememberLazyListState()
        SettingsSpotlightReveal(listState, AdvancedPreferencesScreen)
        LazyColumn(
          state = listState,
          modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        ) {
          // Backup & Restore Section
          item {
            PreferenceSectionHeader(title = "备份与恢复")
          }
          
          item {
            PreferenceCard {
              Preference(
                modifier = Modifier.settingsAnchor(R.string.i18n_export_settings),
                title = { Text(text = stringResource(R.string.i18n_export_settings), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = { 
                  Text(
                    text = stringResource(R.string.i18n_export_settings_hint),
                    color = MaterialTheme.colorScheme.outline,
                  ) 
                },
                icon = { 
                  Icon(
                    Icons.Outlined.FileUpload, 
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                  ) 
                },
                onClick = {
                  exportLauncher.launch(settingsManager.getDefaultExportFilename())
                },
              )
              
              PreferenceDivider()
              
              Preference(
                modifier = Modifier.settingsAnchor(R.string.i18n_import_settings),
                title = { Text(text = stringResource(R.string.i18n_import_settings), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = { 
                  Text(
                    text = stringResource(R.string.i18n_import_settings_hint),
                    color = MaterialTheme.colorScheme.outline,
                  ) 
                },
                icon = { 
                  Icon(
                    Icons.Outlined.FileDownload, 
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                  ) 
                },
                onClick = {
                  importLauncher.launch(arrayOf("text/xml", "application/xml", "*/*"))
                },
              )
            }
          }
          
          // 网络 Section
          item {
            PreferenceSectionHeader(title = stringResource(R.string.pref_advanced_network_section))
          }

          item {
            PreferenceCard {
              val protocolMode by networkPreferences.apiProtocol.collectAsState()
              val negotiated by EmbyHttp.lastProtocol.collectAsState()
              ListPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = protocolMode,
                onValueChange = {
                  networkPreferences.apiProtocol.set(it)
                  // 五档 OkHttp 客户端都是进程级 lazy 单例，改完必须重启才重建连接，
                  // 所以这里只提示、不做热切换（见 NetworkPreferences 的说明）。
                  Toast.makeText(
                    context,
                    R.string.pref_advanced_protocol_restart_toast,
                    Toast.LENGTH_SHORT,
                  ).show()
                },
                values = ApiProtocol.entries,
                valueToText = { value ->
                  AnnotatedString(
                    stringResource(
                      when (value) {
                        ApiProtocol.Auto -> R.string.pref_advanced_protocol_auto
                        ApiProtocol.Http1Only -> R.string.pref_advanced_protocol_http1
                      },
                    ),
                  )
                },
                modifier = Modifier.settingsAnchor(R.string.pref_advanced_protocol_title),
                title = {
                  Text(
                    stringResource(R.string.pref_advanced_protocol_title),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                summary = {
                  val snapshot = negotiated
                  val text =
                    when {
                      snapshot == null -> stringResource(R.string.pref_advanced_protocol_state_none)
                      snapshot.isHttps ->
                        stringResource(R.string.pref_advanced_protocol_state_last, snapshot.protocol)
                      else ->
                        stringResource(R.string.pref_advanced_protocol_state_last_plain, snapshot.protocol)
                    }
                  Text(text, color = MaterialTheme.colorScheme.outline)
                },
              )
            }
          }

          // 客户端身份（UA）：与上面的协议策略同属「和服务器怎么说话」，
          // 但两者生效时机不同 —— UA 下一次请求就换，协议要冷启动重建连接。
          item {
            PreferenceCard {
              val uaPreset by uaPreferences.preset.collectAsState()
              val customUa by uaPreferences.custom.collectAsState()
              ListPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = uaPreset,
                onValueChange = { uaPreferences.preset.set(it) },
                values = EmbyUaPreset.entries,
                valueToText = { AnnotatedString(it.label) },
                title = { Text("客户端身份", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "当前 UA：${EmbyUserAgent.resolve(uaPreset, customUa).userAgent}",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              if (uaPreset == EmbyUaPreset.Custom) {
                PreferenceDivider()
                TextFieldPreference(
                  value = customUa,
                  onValueChange = { uaPreferences.custom.set(it) },
                  textToValue = { it },
                  title = { Text("自定义 UA", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  summary = {
                    Text(
                      text = "支持 [MODEL] 与 [SDK] 占位符；留空则回到默认身份",
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )
              }
              PreferenceDivider()
              Preference(
                title = { Text("说明", maxLines = 1) },
                summary = {
                  Text(
                    text = "部分服务器只放行白名单客户端。换身份后下一次请求即生效，" +
                      "直链探测与播放器拉流会用同一个 UA，不需要重启。",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }

          // MPV Configuration Section
          item {
            PreferenceSectionHeader(title = "MPV 配置")
          }
          
          item {
            PreferenceCard {
              var mpvConf by remember { mutableStateOf(preferences.mpvConf.get()) }
              var inputConf by remember { mutableStateOf(preferences.inputConf.get()) }
              
              // Load config files when storage location changes
              LaunchedEffect(mpvConfStorageLocation) {
                if (mpvConfStorageLocation.isBlank()) return@LaunchedEffect
                withContext(Dispatchers.IO) {
                  val tempFile = kotlin.io.path.createTempFile()
                  runCatching {
                    val tree =
                      DocumentFile.fromTreeUri(
                        context,
                        mpvConfStorageLocation.toUri(),
                      )
                    val mpvConfFile = tree?.findFile("mpv.conf")
                    if (mpvConfFile != null && mpvConfFile.exists()) {
                      context.contentResolver
                        .openInputStream(
                          mpvConfFile.uri,
                        )?.copyTo(tempFile.outputStream())
                      val content = tempFile.readLines().fastJoinToString("\n")
                      preferences.mpvConf.set(content)
                      File(context.filesDir, "mpv.conf").writeText(content)
                      withContext(Dispatchers.Main) {
                        mpvConf = content
                      }
                    }
                  }
                  tempFile.deleteIfExists()
                }
              }
              
              // Load input.conf when storage location changes
              LaunchedEffect(mpvConfStorageLocation) {
                if (mpvConfStorageLocation.isBlank()) return@LaunchedEffect
                withContext(Dispatchers.IO) {
                  val tempFile = kotlin.io.path.createTempFile()
                  runCatching {
                    val tree =
                      DocumentFile.fromTreeUri(
                        context,
                        mpvConfStorageLocation.toUri(),
                      )
                    val inputConfFile = tree?.findFile("input.conf")
                    if (inputConfFile != null && inputConfFile.exists()) {
                      context.contentResolver
                        .openInputStream(
                          inputConfFile.uri,
                        )?.copyTo(tempFile.outputStream())
                      val content = tempFile.readLines().fastJoinToString("\n")
                      preferences.inputConf.set(content)
                      File(context.filesDir, "input.conf").writeText(content)
                      withContext(Dispatchers.Main) {
                        inputConf = content
                      }
                    }
                  }
                  tempFile.deleteIfExists()
                }
              }
              
              TwoTargetIconButtonPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Storage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                modifier = Modifier.settingsAnchor(R.string.pref_advanced_mpv_conf_storage_location),
                title = { Text(stringResource(R.string.pref_advanced_mpv_conf_storage_location), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  if (mpvConfStorageLocation.isNotBlank()) {
                    Text(
                      getSimplifiedPathFromUri(mpvConfStorageLocation),
                      color = MaterialTheme.colorScheme.outline,
                    )
                  }
                },
                onClick = { locationPicker.launch(null) },
                iconButtonIcon = { 
                  Icon(
                    Icons.Default.Clear, 
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                  ) 
                },
                onIconButtonClick = { preferences.mpvConfStorageUri.delete() },
                iconButtonEnabled = mpvConfStorageLocation.isNotBlank(),
              )
              
              PreferenceDivider()
              
              Preference(
                icon = {
                  Icon(
                    Icons.Outlined.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                modifier = Modifier.settingsAnchor(R.string.pref_advanced_mpv_conf),
                title = { Text(stringResource(R.string.pref_advanced_mpv_conf), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  val firstLine = mpvConf.lines().firstOrNull()
                  if (firstLine != null && firstLine.isNotBlank()) {
                    Text(
                      firstLine,
                      color = MaterialTheme.colorScheme.outline,
                    )
                  } else {
                    Text(stringResource(R.string.i18n_tap_to_edit_config),
                      color = MaterialTheme.colorScheme.outline,
                    )
                  }
                },
                onClick = {
                  backStack.add(ConfigEditorScreen(ConfigEditorScreen.ConfigType.MPV_CONF))
                },
              )
              
              PreferenceDivider()
              
              Preference(
                icon = {
                  Icon(
                    Icons.Outlined.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                modifier = Modifier.settingsAnchor(R.string.pref_advanced_input_conf),
                title = { Text(stringResource(R.string.pref_advanced_input_conf), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  val firstLine = inputConf.lines().firstOrNull()
                  if (firstLine != null && firstLine.isNotBlank()) {
                    Text(
                      firstLine,
                      color = MaterialTheme.colorScheme.outline,
                    )
                  } else {
                    Text(stringResource(R.string.i18n_tap_to_edit_config),
                      color = MaterialTheme.colorScheme.outline,
                    )
                  }
                },
                onClick = {
                  backStack.add(ConfigEditorScreen(ConfigEditorScreen.ConfigType.INPUT_CONF))
                },
              )
            }
          }
          
          // Scripts Section
          // History Section
          item {
            PreferenceSectionHeader(title = "历史")
          }
          
          item {
            PreferenceCard {
              var isConfirmDialogShown by remember { mutableStateOf(false) }
              val mpvexDatabase = koinInject<MpvExDatabase>()
              val enableRecentlyPlayed by preferences.enableRecentlyPlayed.collectAsState()
              
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = enableRecentlyPlayed,
                onValueChange = preferences.enableRecentlyPlayed::set,
                modifier = Modifier.settingsAnchor(R.string.pref_advanced_enable_recently_played_title),
                title = { Text(stringResource(R.string.pref_advanced_enable_recently_played_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = { 
                  Text(
                    stringResource(R.string.pref_advanced_enable_recently_played_summary),
                    color = MaterialTheme.colorScheme.outline,
                  ) 
                },
              )
              
              PreferenceDivider()
              
              Preference(
                icon = {
                  Icon(
                    Icons.Outlined.DeleteSweep,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                modifier = Modifier.settingsAnchor(R.string.pref_advanced_clear_playback_history),
                title = { Text(stringResource(R.string.pref_advanced_clear_playback_history), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                onClick = { isConfirmDialogShown = true },
              )
              
              if (isConfirmDialogShown) {
                ConfirmDialog(
                  stringResource(R.string.pref_advanced_clear_playback_history_confirm_title),
                  stringResource(R.string.pref_advanced_clear_playback_history_confirm_subtitle),
                  onConfirm = {
                    scope.launch(Dispatchers.IO) {
                      runCatching {
                        mpvexDatabase.videoDataDao().clearAllPlaybackStates()
                        RecentlyPlayedOps.clearAll()
                      }.onSuccess {
                        withContext(Dispatchers.Main) {
                          isConfirmDialogShown = false
                          Toast
                            .makeText(
                              context,
                              context.getString(R.string.pref_advanced_cleared_playback_history),
                              Toast.LENGTH_SHORT,
                            ).show()
                        }
                      }.onFailure { error ->
                        withContext(Dispatchers.Main) {
                          isConfirmDialogShown = false
                          Toast
                            .makeText(
                              context,
                              "清理失败：${error.message}",
                              Toast.LENGTH_LONG,
                            ).show()
                        }
                      }
                    }
                  },
                  onCancel = { isConfirmDialogShown = false },
                )
              }
            }
          }
          
          // Cache Section
          item {
            PreferenceSectionHeader(title = "缓存")
          }
          
          item {
            PreferenceCard {
              var mpvConf by remember { mutableStateOf(preferences.mpvConf.get()) }
              var isClearThumbsConfirmShown by remember { mutableStateOf(false) }
              val thumbnailRepository = koinInject<ThumbnailRepository>()
              
              Preference(
                icon = {
                  Icon(
                    Icons.Outlined.Cached,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                modifier = Modifier.settingsAnchor(R.string.i18n_clear_config_cache),
                title = { Text(text = stringResource(R.string.i18n_clear_config_cache), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = { 
                  Text(
                    text = stringResource(R.string.i18n_clear_config_cache_hint),
                    color = MaterialTheme.colorScheme.outline,
                  ) 
                },
                onClick = {
                  scope.launch(Dispatchers.IO) {
                    val mpvConfFile = File(context.filesDir, "mpv.conf")
                    mpvConfFile.delete()
                    // Clear preferences too
                    preferences.mpvConf.delete()
                    withContext(Dispatchers.Main) {
                      mpvConf = ""
                      Toast
                        .makeText(
                          context,
                          "Config cache cleared",
                          Toast.LENGTH_SHORT,
                        ).show()
                    }
                  }
                },
              )
              
              PreferenceDivider()

              Preference(
                icon = {
                  Icon(
                    Icons.Outlined.CleaningServices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                modifier = Modifier.settingsAnchor(R.string.i18n_clear_thumb_cache),
                title = { Text(text = stringResource(R.string.i18n_clear_thumb_cache), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(R.string.i18n_clear_thumb_cache_hint),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
                onClick = { isClearThumbsConfirmShown = true },
              )

              if (isClearThumbsConfirmShown) {
                ConfirmDialog(
                  title = "清除缩略图缓存？",
                  subtitle = "这将删除存储与内存中已缓存的缩略图。",
                  onConfirm = {
                    scope.launch(Dispatchers.IO) {
                      runCatching {
                        thumbnailRepository.clearThumbnailCache()
                      }.onSuccess {
                        withContext(Dispatchers.Main) {
                          isClearThumbsConfirmShown = false
                          Toast.makeText(context, "缩略图缓存已清理", Toast.LENGTH_SHORT).show()
                        }
                      }.onFailure { error ->
                        withContext(Dispatchers.Main) {
                          isClearThumbsConfirmShown = false
                          Toast.makeText(context, "清理失败：${error.message}", Toast.LENGTH_LONG).show()
                        }
                      }
                    }
                  },
                  onCancel = { isClearThumbsConfirmShown = false },
                )
              }
              
              PreferenceDivider()
              
              Preference(
                icon = {
                  Icon(
                    Icons.Outlined.TextFields,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                modifier = Modifier.settingsAnchor(R.string.pref_advanced_clear_fonts_cache),
                title = { Text(text = stringResource(id = R.string.pref_advanced_clear_fonts_cache), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = { 
                  Text(
                    text = stringResource(R.string.i18n_clear_font_cache_hint),
                    color = MaterialTheme.colorScheme.outline,
                  ) 
                },
                onClick = {
                  scope.launch(Dispatchers.IO) {
                    val fontsDir = File(context.filesDir.path + "/fonts")
                    if (fontsDir.exists()) {
                      fontsDir.listFiles()?.forEach { file ->
                        // Delete all font files
                        if (file.isFile &&
                          file.name
                            .lowercase()
                            .matches(".*\\.[ot]tf$".toRegex())
                        ) {
                          file.delete()
                        }
                      }
                    }
                    withContext(Dispatchers.Main) {
                      Toast
                        .makeText(
                          context,
                          context.getString(R.string.pref_advanced_cleared_fonts_cache),
                          Toast.LENGTH_SHORT,
                        ).show()
                    }
                  }
                },
              )
            }
          }
          
          // Logging Section
          item {
            PreferenceSectionHeader(title = "日志")
          }
          
          item {
            PreferenceCard {
              val activity = LocalActivity.current!!
              @Suppress("DEPRECATION")
              val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
              val verboseLogging by preferences.verboseLogging.collectAsState()
              
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Article,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = verboseLogging,
                onValueChange = preferences.verboseLogging::set,
                modifier = Modifier.settingsAnchor(R.string.pref_advanced_verbose_logging_title),
                title = { Text(stringResource(R.string.pref_advanced_verbose_logging_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = { 
                  Text(
                    stringResource(R.string.pref_advanced_verbose_logging_summary),
                    color = MaterialTheme.colorScheme.outline,
                  ) 
                },
              )
              
              PreferenceDivider()
              
              Preference(
                icon = {
                  Icon(
                    Icons.Outlined.FileDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                modifier = Modifier.settingsAnchor(R.string.pref_advanced_dump_logs_title),
                title = { Text(stringResource(R.string.pref_advanced_dump_logs_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = { 
                  Text(
                    stringResource(R.string.pref_advanced_dump_logs_summary),
                    color = MaterialTheme.colorScheme.outline,
                  ) 
                },
                onClick = {
                  // v4016：不再往剪贴板塞全量 logcat。
                  // 旧写法是 `clipboard.setText(concatLogs(...))` + `shareLogs(...)` 双发 ——
                  // 全量 logcat（几十 MB）先拼成 String、再转 AnnotatedString 送 Binder，
                  // 必然发生 TransactionTooLargeException / OOM「一导出就崩溃」。
                  // 现在只走「写文件 + FileProvider 分享」，失败才退回剪贴板（且已按上限截断）。
                  scope.launch(Dispatchers.IO) {
                    val deviceInfo = CrashActivity.collectDeviceInfo()
                    val logcat = CrashActivity.collectLogcat()
                    val shared = CrashActivity.shareLogs(deviceInfo, null, logcat, activity)
                    if (!shared) {
                      val text = CrashActivity.concatLogs(deviceInfo, null, logcat)
                        .take(CrashActivity.CLIPBOARD_MAX_CHARS)
                      withContext(Dispatchers.Main) {
                        clipboard.setText(AnnotatedString(text))
                        Toast.makeText(
                          activity,
                          R.string.pref_advanced_dump_logs_clipboard_fallback,
                          Toast.LENGTH_LONG,
                        ).show()
                      }
                    }
                  }
                },
              )
            }
          }
        }
      }
    }
  }
}

fun getSimplifiedPathFromUri(uri: String): String =
  Environment.getExternalStorageDirectory().canonicalPath + "/" + Uri.decode(uri).substringAfterLast(":")
