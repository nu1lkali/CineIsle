package app.marlboroadvance.mpvex.ui.preferences

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExitToApp
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.preferences.SEEK_STEP_RANGE
import app.marlboroadvance.mpvex.preferences.coerceSeekStepSeconds
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.presentation.components.ConfirmDialog
import app.marlboroadvance.mpvex.ui.player.MpvDiskCache
import app.marlboroadvance.mpvex.ui.player.PlayerOrientation
import app.marlboroadvance.mpvex.ui.player.SpeedOverlayStyle
import app.marlboroadvance.mpvex.ui.player.controls.HorizontalSeekMath
import app.marlboroadvance.mpvex.ui.player.controls.components.sheets.toFixed
import app.marlboroadvance.mpvex.ui.player.engine.PlaybackSpeed
import app.marlboroadvance.mpvex.ui.preferences.components.TickedSlider
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import me.zhanghai.compose.preference.ListPreference
import me.zhanghai.compose.preference.ListPreferenceType
import me.zhanghai.compose.preference.Preference
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import me.zhanghai.compose.preference.SliderPreference
import me.zhanghai.compose.preference.SwitchPreference
import org.koin.compose.koinInject
import kotlin.math.roundToInt

@Serializable
object PlayerPreferencesScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val preferences = koinInject<PlayerPreferences>()
    Scaffold(
      topBar = {
        TopAppBar(
          title = { 
            Text(
              text = stringResource(id = R.string.pref_player),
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
      ProvidePreferenceLocals {
        val listState = rememberLazyListState()
        SettingsSpotlightReveal(listState, PlayerPreferencesScreen)
        LazyColumn(
          state = listState,
          modifier =
            Modifier
              .fillMaxSize()
              .padding(padding),
        ) {
          // General Section
          item {
            PreferenceSectionHeader(title = "常规")
          }
          
          item {
            PreferenceCard {
              val orientation by preferences.orientation.collectAsState()
              ListPreference(
                icon = {
                  Icon(
                    Icons.Outlined.ScreenRotation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = orientation,
                onValueChange = preferences.orientation::set,
                values = PlayerOrientation.entries,
                valueToText = { value -> AnnotatedString(stringResource(value.titleRes)) },
                modifier = Modifier.settingsAnchor(R.string.pref_player_orientation),
                title = { Text(text = stringResource(id = R.string.pref_player_orientation), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = { 
                  Text(
                    text = stringResource(id = orientation.titleRes),
                    color = MaterialTheme.colorScheme.outline,
                  ) 
                },
              )
              
              PreferenceDivider()
              
              val savePositionOnQuit by preferences.savePositionOnQuit.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Save,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = savePositionOnQuit,
                onValueChange = preferences.savePositionOnQuit::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_save_position_on_quit),
                title = { Text(stringResource(R.string.pref_player_save_position_on_quit), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
              
              PreferenceDivider()
              
              val closeAfterEndOfVideo by preferences.closeAfterReachingEndOfVideo.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = closeAfterEndOfVideo,
                onValueChange = preferences.closeAfterReachingEndOfVideo::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_close_after_eof),
                title = { Text(stringResource(id = R.string.pref_player_close_after_eof), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
              
              PreferenceDivider()
              
              val autoplayNextVideo by preferences.autoplayNextVideo.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.PlaylistPlay,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = autoplayNextVideo,
                onValueChange = preferences.autoplayNextVideo::set,
                modifier = Modifier.settingsAnchor(R.string.i18n_autoplay_next_video),
                title = { Text(text = stringResource(R.string.i18n_autoplay_next_video), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (autoplayNextVideo)
                      "Automatically play next video when current ends"
                    else
                      "Stay on current video when it ends",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              
              PreferenceDivider()

              // 自动连播倒计时：0 = 播完直接切下一集（原来的行为）
              val autoplayCountdown by preferences.autoplayNextCountdownSeconds.collectAsState()
              ListPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = autoplayCountdown,
                onValueChange = { preferences.autoplayNextCountdownSeconds.set(it) },
                modifier = Modifier.settingsAnchor("连播下一集倒计时"),
                title = { Text("连播下一集倒计时", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                values = listOf(0, 3, 5, 10),
                valueToText = { value ->
                  AnnotatedString(
                    when (value) {
                      0 -> "不显示，播完直接切"
                      else -> "$value 秒"
                    },
                  )
                },
                type = ListPreferenceType.DROPDOWN_MENU,
                summary = {
                  Text(
                    text = if (autoplayCountdown == 0) {
                      "不显示，播完直接切"
                    } else {
                      "播完弹卡片，倒数 $autoplayCountdown 秒后切下一集；点卡片可立即播放"
                    },
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 「下一集」悬停卡（片尾前约 30 秒）：与上面的倒计时是两件事 ——
              // 那个是最后几秒催你「要切了」，这个是提前问「要不要接着看」。
              val showNextUp by preferences.showNextUpCard.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.SkipNext,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showNextUp,
                onValueChange = preferences.showNextUpCard::set,
                modifier = Modifier.settingsAnchor("片尾提示下一集"),
                title = { Text("片尾提示下一集", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (showNextUp) {
                      "片尾前 ${preferences.nextUpShowSeconds.get()} 秒在右下角提示下一集，点击即刻切换"
                    } else {
                      "不提示，播完按连播设置自动切"
                    },
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              if (showNextUp) {
                val nextUpSec by preferences.nextUpShowSeconds.collectAsState()
                ListPreference(
                  icon = {
                    Icon(
                      Icons.Outlined.Timer,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  },
                  value = nextUpSec,
                  onValueChange = { preferences.nextUpShowSeconds.set(it) },
                  modifier = Modifier.settingsAnchor("提前多少秒提示"),
                  title = { Text("提前多少秒提示", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  values = listOf(15, 30, 60, 90),
                  valueToText = { AnnotatedString("$it 秒") },
                  type = ListPreferenceType.DROPDOWN_MENU,
                  summary = {
                    Text(
                      text = "长片尾（带预告 / 片花）建议 60 秒以上",
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )
              }

              PreferenceDivider()

              // 下一集衔接预取：只打一次小流量 Range 预热连接，不动 mpv 的缓冲策略。
              val prefetchNext by preferences.prefetchNextEpisode.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = prefetchNext,
                onValueChange = preferences.prefetchNextEpisode::set,
                modifier = Modifier.settingsAnchor("提前预热下一集"),
                title = { Text("提前预热下一集", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (prefetchNext) {
                      "片尾前 ${preferences.prefetchNextEpisodeSeconds.get()} 秒预热下一集连接，切集更快；不额外占用带宽"
                    } else {
                      "关闭：切集时才建立连接"
                    },
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              val rememberSpeed by preferences.rememberSpeedPerSeries.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = rememberSpeed,
                onValueChange = preferences.rememberSpeedPerSeries::set,
                modifier = Modifier.settingsAnchor("记住每部剧的播放速度"),
                title = { Text("记住每部剧的播放速度", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (rememberSpeed) {
                      "同一部剧切下一集时沿用上次调过的倍速（电影按单部记）"
                    } else {
                      "每部片子都用默认倍速"
                    },
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              val rememberAudioTrack by preferences.rememberAudioTrackPerSeries.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Audiotrack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = rememberAudioTrack,
                onValueChange = preferences.rememberAudioTrackPerSeries::set,
                modifier = Modifier.settingsAnchor("记住每部剧选择的音轨"),
                title = { Text("记住每部剧选择的音轨", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (rememberAudioTrack) {
                      "按「语言+编码+声道」匹配，下一集自动选中同一条音轨"
                    } else {
                      "每集都按默认语言规则选音轨"
                    },
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              val rememberSubtitleTrack by preferences.rememberSubtitleTrackPerSeries.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Subtitles,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = rememberSubtitleTrack,
                onValueChange = preferences.rememberSubtitleTrackPerSeries::set,
                modifier = Modifier.settingsAnchor(R.string.pref_remember_subtitle_track_title),
                title = { Text(text = stringResource(R.string.pref_remember_subtitle_track_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(
                      if (rememberSubtitleTrack) R.string.pref_remember_subtitle_track_summary_on
                      else R.string.pref_remember_subtitle_track_summary_off,
                    ),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              val rememberGlobalSpeed by preferences.rememberGlobalSpeed.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = rememberGlobalSpeed,
                onValueChange = preferences.rememberGlobalSpeed::set,
                modifier = Modifier.settingsAnchor(R.string.pref_remember_global_speed_title),
                title = { Text(text = stringResource(R.string.pref_remember_global_speed_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(
                      if (rememberGlobalSpeed) R.string.pref_remember_global_speed_summary_on
                      else R.string.pref_remember_global_speed_summary_off,
                    ),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              val autoSkipIntro by preferences.autoSkipIntro.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.SkipNext,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = autoSkipIntro,
                onValueChange = preferences.autoSkipIntro::set,
                modifier = Modifier.settingsAnchor(R.string.pref_auto_skip_intro_title),
                title = { Text(text = stringResource(R.string.pref_auto_skip_intro_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(
                      if (autoSkipIntro) R.string.pref_auto_skip_intro_summary_on
                      else R.string.pref_auto_skip_intro_summary_off,
                    ),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              val autoSkipOutro by preferences.autoSkipOutro.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.FastForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = autoSkipOutro,
                onValueChange = preferences.autoSkipOutro::set,
                modifier = Modifier.settingsAnchor(R.string.pref_auto_skip_outro_title),
                title = { Text(text = stringResource(R.string.pref_auto_skip_outro_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(
                      if (autoSkipOutro) R.string.pref_auto_skip_outro_summary_on
                      else R.string.pref_auto_skip_outro_summary_off,
                    ),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // ── 播放内核 / GSY 全部配置 ──
              // 这一整块（默认内核、长按反选、GSY 的解码内核、渲染方式、显示比例、手势…）
              // 已经整块搬到「设置 → GSY 播放器」（GsyPreferencesScreen）。
              // 原因：GSY 现在是**独立的一套播放页**（GsyPlayerActivity），
              // 它的配置和 mpv 播放页的配置必须各管各的，混在一起改一边会误伤另一边。
              Preference(
                icon = {
                  Icon(
                    Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                modifier = Modifier.settingsAnchor("GSY 播放器"),
                title = { Text("GSY 播放器", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "内核 / 渲染方式 / 显示比例 / 手势 / 全屏与旋转，以及「长按用哪个内核播放」——" +
                      "全部在 GSY 播放器自己的设置页里，与 mpv 的配置互不影响",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
                onClick = { backstack.add(GsyPreferencesScreen) },
              )

              PreferenceDivider()

              val preloadNextVideo by preferences.preloadNextVideo.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = preloadNextVideo,
                onValueChange = preferences.preloadNextVideo::set,
                modifier = Modifier.settingsAnchor(R.string.i18n_preload_next_video),
                title = { Text(text = stringResource(R.string.i18n_preload_next_video), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(R.string.i18n_preload_next_video_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // ── 落盘播放缓存（清单 #18）──
              // 开关 + 上限 + 清除三件套。上限滑杆在开关关着时也照样能调：
              // 用户往往是先调好上限、回头再打开开关，硬禁用会让人以为设置坏了。
              val diskCacheEnabled by preferences.diskCacheEnabled.collectAsState()
              val diskCacheSizeMb by preferences.diskCacheSizeMb.collectAsState()
              val scope = rememberCoroutineScope()
              // -1 = 还没量过。跟「真的是 0 字节」区分开，否则第一次进页面
              // 在清完缓存后会分不清该不该刷新显示。
              var cacheBytes by remember { mutableLongStateOf(-1L) }
              var showClearCache by remember { mutableStateOf(false) }
              // 缓存占用要读磁盘，别在重组里同步扫目录 —— 只在进页面和清完之后刷新
              LaunchedEffect(Unit) {
                cacheBytes = withContext(Dispatchers.IO) { MpvDiskCache.sizeBytes(context) }
              }

              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Storage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = diskCacheEnabled,
                onValueChange = preferences.diskCacheEnabled::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_disk_cache),
                title = { Text(text = stringResource(R.string.pref_player_disk_cache), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_player_disk_cache_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              SliderPreference(
                icon = {
                  Icon(
                    Icons.Outlined.SdCard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = diskCacheSizeMb.toFloat(),
                onValueChange = { preferences.diskCacheSizeMb.set(it.roundToInt()) },
                sliderValue = diskCacheSizeMb.toFloat(),
                onSliderValueChange = { preferences.diskCacheSizeMb.set(it.roundToInt()) },
                modifier = Modifier.settingsAnchor(R.string.pref_player_disk_cache_size),
                title = { Text(text = stringResource(R.string.pref_player_disk_cache_size), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                valueRange = MpvDiskCache.MIN_SIZE_MB.toFloat()..MpvDiskCache.MAX_SIZE_MB.toFloat(),
                summary = {
                  Text(
                    text = stringResource(R.string.pref_player_disk_cache_size_summary) +
                      " ($diskCacheSizeMb MB)",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              Preference(
                modifier = Modifier.settingsAnchor(R.string.pref_player_clear_disk_cache),
                title = { Text(text = stringResource(R.string.pref_player_clear_disk_cache), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (cacheBytes < 0L) {
                      stringResource(R.string.pref_player_clear_disk_cache_summary)
                    } else {
                      stringResource(R.string.pref_player_clear_disk_cache_summary) +
                        " · " + formatCacheBytes(cacheBytes)
                    },
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
                icon = {
                  Icon(
                    Icons.Outlined.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                onClick = { showClearCache = true },
              )

              if (showClearCache) {
                ConfirmDialog(
                  title = "清除播放缓存",
                  subtitle = "将删除已缓存的网络流数据。之后重看同一部片子需要重新下载，" +
                    "已经下载到本地的文件（离线下载）不受影响。",
                  onConfirm = {
                    showClearCache = false
                    scope.launch {
                      withContext(Dispatchers.IO) { MpvDiskCache.clear(context) }
                      cacheBytes = withContext(Dispatchers.IO) { MpvDiskCache.sizeBytes(context) }
                      android.widget.Toast
                        .makeText(context, "已清除播放缓存", android.widget.Toast.LENGTH_SHORT)
                        .show()
                    }
                  },
                  onCancel = { showClearCache = false },
                )
              }

              PreferenceDivider()

              val playlistMode by preferences.playlistMode.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Gesture,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = playlistMode,
                onValueChange = preferences.playlistMode::set,
                modifier = Modifier.settingsAnchor(R.string.i18n_enable_nav),
                title = { Text(text = stringResource(R.string.i18n_enable_nav), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (playlistMode)
                      "Show next/previous buttons for all videos in folder"
                    else
                      "Play videos individually (select multiple for playlist)",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              
              PreferenceDivider()

              val rememberBrightness by preferences.rememberBrightness.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.BrightnessMedium,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = rememberBrightness,
                onValueChange = preferences.rememberBrightness::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_remember_brightness),
                title = { Text(text = stringResource(R.string.pref_player_remember_brightness), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )

              // 按剧记亮度：与上面那条**叠加**而不是替代（见 PlayerPreferences 的说明）。
              // 放在紧跟它的位置，用户才能一眼看出「一个全局、一个按剧」。
              val rememberSeriesBrightness by preferences.rememberSeriesBrightness.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.BrightnessMedium,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = rememberSeriesBrightness,
                onValueChange = preferences.rememberSeriesBrightness::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_remember_series_brightness),
                title = { Text(text = stringResource(R.string.pref_player_remember_series_brightness), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_player_remember_series_brightness_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              val autoPiPOnNavigation by preferences.autoPiPOnNavigation.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.PictureInPictureAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = autoPiPOnNavigation,
                onValueChange = preferences.autoPiPOnNavigation::set,
                modifier = Modifier.settingsAnchor("自动画中画"),
                title = { Text("自动画中画", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(R.string.i18n_auto_pip_hint),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 系统返回二次确认：与上面的自动画中画是**先后关系**而不是二选一 ——
              // 自动画中画打开时，第一次返回先收进小窗；本项只在「真的要退出播放器」时生效。
              val doubleBackToExit by preferences.doubleBackToExit.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = doubleBackToExit,
                onValueChange = preferences.doubleBackToExit::set,
                modifier = Modifier.settingsAnchor("返回二次确认"),
                title = { Text("返回二次确认", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (doubleBackToExit) {
                      "系统返回需连按两次才退出，第一次会震动并提示"
                    } else {
                      "系统返回一次即退出播放器"
                    },
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              if (doubleBackToExit) {
                val backWindowMs by preferences.doubleBackExitWindowMs.collectAsState()
                ListPreference(
                  icon = {
                    Icon(
                      Icons.Outlined.Timer,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  },
                  value = backWindowMs,
                  onValueChange = { preferences.doubleBackExitWindowMs.set(it) },
                  modifier = Modifier.settingsAnchor("二次返回时间窗口"),
                  title = { Text("二次返回时间窗口", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  values = listOf(1500, 2000, 3000),
                  valueToText = { ms ->
                    AnnotatedString(if (ms % 1000 == 0) "${ms / 1000} 秒" else "${ms / 1000f} 秒")
                  },
                  type = ListPreferenceType.DROPDOWN_MENU,
                  summary = {
                    Text(
                      text = "两次返回间隔超过该时长后重新计数",
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )
              }

              PreferenceDivider()

              val keepScreenOnWhenPaused by preferences.keepScreenOnWhenPaused.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.LightMode,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = keepScreenOnWhenPaused,
                onValueChange = preferences.keepScreenOnWhenPaused::set,
                modifier = Modifier.settingsAnchor("暂停时保持屏幕常亮"),
                title = { Text("暂停时保持屏幕常亮", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (keepScreenOnWhenPaused)
                      "Screen stays awake while video is paused"
                    else
                      "Screen can turn off while video is paused",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              val warnOnMobileData by preferences.warnOnMobileData.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.SignalCellularAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = warnOnMobileData,
                onValueChange = preferences.warnOnMobileData::set,
                modifier = Modifier.settingsAnchor(R.string.pref_mobile_data_warning_title),
                title = { Text(stringResource(R.string.pref_mobile_data_warning_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    stringResource(R.string.pref_mobile_data_warning_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }


          // Seeking Section
          item {
            PreferenceSectionHeader(title = stringResource(R.string.pref_player_seeking_title))
          }
          
          item {
            PreferenceCard {
              val showDoubleTapOvals by preferences.showDoubleTapOvals.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showDoubleTapOvals,
                onValueChange = preferences.showDoubleTapOvals::set,
                modifier = Modifier.settingsAnchor(R.string.show_splash_ovals_on_double_tap_to_seek),
                title = { Text(stringResource(R.string.show_splash_ovals_on_double_tap_to_seek), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
              
              PreferenceDivider()
              
              val showSeekTimeWhileSeeking by preferences.showSeekTimeWhileSeeking.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showSeekTimeWhileSeeking,
                onValueChange = preferences.showSeekTimeWhileSeeking::set,
                modifier = Modifier.settingsAnchor(R.string.show_time_on_double_tap_to_seek),
                title = { Text(stringResource(R.string.show_time_on_double_tap_to_seek), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
              
              PreferenceDivider()
              
              val usePreciseSeeking by preferences.usePreciseSeeking.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Straighten,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = usePreciseSeeking,
                onValueChange = preferences.usePreciseSeeking::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_use_precise_seeking),
                title = { Text(stringResource(R.string.pref_player_use_precise_seeking), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
              
              PreferenceDivider()

              val customSkipDuration by preferences.customSkipDuration.collectAsState()
              SliderPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = customSkipDuration.toFloat(),
                onValueChange = { preferences.customSkipDuration.set(it.roundToInt()) },
                modifier = Modifier.settingsAnchor(R.string.pref_player_custom_skip_duration_title),
                title = { Text(stringResource(R.string.pref_player_custom_skip_duration_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                valueRange = 5f..180f,
                summary = {
                   val summaryText = stringResource(R.string.pref_player_custom_skip_duration_summary)
                   Text(
                     "$summaryText ($customSkipDuration s)",
                     color = MaterialTheme.colorScheme.outline,
                   )
                },
                onSliderValueChange = { preferences.customSkipDuration.set(it.roundToInt()) },
                sliderValue = customSkipDuration.toFloat(),
              )

              PreferenceDivider()

              // 快进/快退时长：带刻度的滑块（见 TickedSlider）。
              // 用自绘滑块而不是 SliderPreference，是因为 Material 那个没有刻度 ——
              // 1~300 秒这个跨度，用户需要一眼看出自己大概在哪个量级。
              val seekForward by preferences.seekForwardSeconds.collectAsState()
              val seekBackward by preferences.seekBackwardSeconds.collectAsState()
              Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                TickedSlider(
                  value = coerceSeekStepSeconds(seekForward),
                  onValueChange = { preferences.seekForwardSeconds.set(it) },
                  valueRange = SEEK_STEP_RANGE,
                  modifier = Modifier.settingsAnchor(R.string.pref_seek_step_title),
                  title = stringResource(R.string.pref_seek_step_title),
                  supportingText =
                    stringResource(R.string.pref_seek_forward_title) +
                      " · " +
                      stringResource(R.string.pref_seek_seconds, seekForward),
                  valueLabel = stringResource(R.string.pref_seek_seconds, seekForward),
                  ticks = listOf(1, 10, 30, 60, 120, 300),
                  tickLabels = listOf(1, 10, 30, 60, 120, 300),
                )

                Spacer(modifier = Modifier.height(20.dp))

                TickedSlider(
                  value = coerceSeekStepSeconds(seekBackward),
                  onValueChange = { preferences.seekBackwardSeconds.set(it) },
                  valueRange = SEEK_STEP_RANGE,
                  supportingText =
                    stringResource(R.string.pref_seek_backward_title) +
                      " · " +
                      stringResource(R.string.pref_seek_seconds, seekBackward),
                  valueLabel = stringResource(R.string.pref_seek_seconds, seekBackward),
                  ticks = listOf(1, 10, 30, 60, 120, 300),
                  tickLabels = listOf(1, 10, 30, 60, 120, 300),
                )
              }

              PreferenceDivider()

              // 控制栏信息：时钟 / 电量两个独立开关。
              val showClock by preferences.showPlayerClock.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showClock,
                onValueChange = preferences.showPlayerClock::set,
                modifier = Modifier.settingsAnchor(R.string.pref_show_player_clock_title),
                title = { Text(stringResource(R.string.pref_show_player_clock_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    stringResource(R.string.pref_show_player_clock_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              val showBattery by preferences.showPlayerBattery.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.BatteryFull,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showBattery,
                onValueChange = preferences.showPlayerBattery::set,
                modifier = Modifier.settingsAnchor(R.string.pref_show_player_battery_title),
                title = { Text(stringResource(R.string.pref_show_player_battery_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    stringResource(R.string.pref_show_player_battery_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 第三个状态项：网速。紧跟在时钟 / 电量后面 —— 三者在屏幕上就是同一条状态行，
              // 设置里也放在一起，用户调的时候不用来回找。
              val showNetSpeed by preferences.showPlayerNetSpeed.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showNetSpeed,
                onValueChange = preferences.showPlayerNetSpeed::set,
                modifier = Modifier.settingsAnchor(R.string.pref_show_player_net_speed_title),
                title = { Text(stringResource(R.string.pref_show_player_net_speed_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    stringResource(R.string.pref_show_player_net_speed_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }
          // Gestures Section
          item {
            PreferenceSectionHeader(title = stringResource(R.string.pref_player_gestures))
          }
          
          item {
            PreferenceCard {
              val brightnessGesture by preferences.brightnessGesture.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.BrightnessMedium,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = brightnessGesture,
                onValueChange = preferences.brightnessGesture::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_gestures_brightness),
                title = { Text(stringResource(R.string.pref_player_gestures_brightness), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
              
              PreferenceDivider()
              
              val volumeGesture by preferences.volumeGesture.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.VolumeUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = volumeGesture,
                onValueChange = preferences.volumeGesture::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_gestures_volume),
                title = { Text(stringResource(R.string.pref_player_gestures_volume), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )

              PreferenceDivider()

              // 手势引导（coach mark）看过一次就不再出现；想再看走这里。
              // 只把标记复位，不立刻弹 —— 引导是播放器里的整屏遮罩，
              // 在设置页没有可锚定的画面，硬弹反而不知道指的是哪。
              Preference(
                icon = {
                  Icon(
                    Icons.Outlined.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                modifier = Modifier.settingsAnchor(R.string.pref_player_gestures_replay_coach_mark),
                title = {
                  Text(
                    stringResource(R.string.pref_player_gestures_replay_coach_mark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                summary = {
                  Text(stringResource(R.string.pref_player_gestures_replay_coach_mark_summary))
                },
                onClick = {
                  preferences.hasSeenGestureCoachMark.set(false)
                  // 跳过计数一并清零：否则「已跳过 N 次」的历史会让重看的引导
                  // 在第一次点空白时又立刻被判定为「不想看」。
                  preferences.gestureCoachMarkSkipCount.set(0)
                  Toast.makeText(
                    context,
                    context.getString(R.string.pref_player_gestures_replay_coach_mark),
                    Toast.LENGTH_SHORT,
                  ).show()
                },
              )

              PreferenceDivider()
              
              val pinchToZoomGesture by preferences.pinchToZoomGesture.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.ZoomIn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = pinchToZoomGesture,
                onValueChange = preferences.pinchToZoomGesture::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_gestures_pinch_to_zoom),
                title = { Text(stringResource(R.string.pref_player_gestures_pinch_to_zoom), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
              
              PreferenceDivider()
              
              val horizontalSwipeToSeek by preferences.horizontalSwipeToSeek.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Swipe,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = horizontalSwipeToSeek,
                onValueChange = preferences.horizontalSwipeToSeek::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_gestures_horizontal_swipe_to_seek),
                title = { Text(stringResource(R.string.pref_player_gestures_horizontal_swipe_to_seek), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
              
              PreferenceDivider()
              
              val horizontalSwipeSensitivity by preferences.horizontalSwipeSensitivity.collectAsState()
              SliderPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = horizontalSwipeSensitivity,
                onValueChange = { preferences.horizontalSwipeSensitivity.set(it.toFixed(3)) },
                modifier = Modifier.settingsAnchor(R.string.pref_player_gestures_horizontal_swipe_sensitivity),
                title = { Text(stringResource(R.string.pref_player_gestures_horizontal_swipe_sensitivity), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                // v4032：范围从 0.02..0.1（倍率 0.4~2.0）放大到 0.005..0.15（倍率 0.1~3.0）。
                // 旧下限 0.4 倍是「拉到最低还是太灵敏」的直接原因 —— 它根本没有留出
                // 精细控制的余量。基准值仍是 0.05（倍率 1.0），老用户的落点不变。
                valueRange = HorizontalSeekMath.MIN_SENSITIVITY..HorizontalSeekMath.MAX_SENSITIVITY,
                summary = {
                  // 显示倍率而不是原始小数：0.05、0.0125 这类数字对用户没有意义。
                  val factor = HorizontalSeekMath.sensitivityFactor(horizontalSwipeSensitivity)
                  val band =
                    when {
                      factor < 0.6f -> "精细"
                      factor < 1.6f -> "标准"
                      else -> "快速"
                    }
                  Text(
                    "×%.2f · %s".format(factor, band),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
                onSliderValueChange = { preferences.horizontalSwipeSensitivity.set(it.toFixed(3)) },
                sliderValue = horizontalSwipeSensitivity,
              )

              PreferenceDivider()

              // 震动反馈总开关（issue 反馈新增）。
              // 放在「手势」卡里、紧跟横滑快进与灵敏度 —— 震动就是这条手势的配套反馈，
              // 放在这里用户能一眼看出「它管的是滑动时的手感」。
              // 总开关而非只管快进：马达强弱因人而异，给一个一键全关的出口比逐项关更实际。
              val hapticFeedbackEnabled by preferences.hapticFeedbackEnabled.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = hapticFeedbackEnabled,
                onValueChange = preferences.hapticFeedbackEnabled::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_haptic_feedback),
                title = { Text(stringResource(R.string.pref_player_haptic_feedback), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_player_haptic_feedback_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              
              PreferenceDivider()
              
              val holdForMultipleSpeed by preferences.holdForMultipleSpeed.collectAsState()
              SliderPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = holdForMultipleSpeed,
                onValueChange = { preferences.holdForMultipleSpeed.set(it.toFixed(1)) },
                modifier = Modifier.settingsAnchor(R.string.pref_player_gestures_hold_for_multiple_speed),
                title = { Text(stringResource(R.string.pref_player_gestures_hold_for_multiple_speed), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                valueRange = 0f..PlaybackSpeed.MAX,
                summary = {
                  Text(
                    if (holdForMultipleSpeed == 0F) {
                      stringResource(R.string.generic_disabled)
                    } else {
                      "%.1fx".format(holdForMultipleSpeed)
                    },
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
                onSliderValueChange = { preferences.holdForMultipleSpeed.set(it.toFixed(1)) },
                sliderValue = holdForMultipleSpeed,
              )
              
              PreferenceDivider()
              
              // 长按多倍速为 0 时整个长按调速不成立，下面两项一并失效。
              val holdSpeedEnabled = holdForMultipleSpeed > 0f

              val speedOverlayStyle by preferences.speedOverlayStyle.collectAsState()
              ListPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = speedOverlayStyle,
                onValueChange = preferences.speedOverlayStyle::set,
                values = SpeedOverlayStyle.entries,
                valueToText = { value -> AnnotatedString(stringResource(value.titleRes)) },
                enabled = holdSpeedEnabled,
                modifier = Modifier.settingsAnchor(R.string.pref_speed_overlay_style_title),
                title = { Text(stringResource(R.string.pref_speed_overlay_style_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(speedOverlayStyle.titleRes),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              val speedSwipeAdjust by preferences.speedSwipeAdjust.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Gesture,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = speedSwipeAdjust,
                onValueChange = preferences.speedSwipeAdjust::set,
                enabled = holdSpeedEnabled,
                modifier = Modifier.settingsAnchor(R.string.pref_speed_swipe_adjust_title),
                title = { Text(stringResource(R.string.pref_speed_swipe_adjust_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(
                      if (speedSwipeAdjust) R.string.pref_speed_swipe_adjust_summary_on
                      else R.string.pref_speed_swipe_adjust_summary_off,
                    ),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }
          // Controls Section
          item {
            PreferenceSectionHeader(title = stringResource(R.string.pref_player_controls))
          }

          item {
            PreferenceCard {
              val allowGesturesInPanels by preferences.allowGesturesInPanels.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Gesture,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = allowGesturesInPanels,
                onValueChange = preferences.allowGesturesInPanels::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_controls_allow_gestures_in_panels),
                title = {
                  Text(
                    text = stringResource(id = R.string.pref_player_controls_allow_gestures_in_panels),
                  )
                },
              )
              
              PreferenceDivider()
              
              val swapVolumeAndBrightness by preferences.swapVolumeAndBrightness.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.SwapVert,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = swapVolumeAndBrightness,
                onValueChange = preferences.swapVolumeAndBrightness::set,
                modifier = Modifier.settingsAnchor(R.string.swap_the_volume_and_brightness_slider),
                title = { Text(stringResource(R.string.swap_the_volume_and_brightness_slider), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
              
              PreferenceDivider()
              
              val showLoadingCircle by preferences.showLoadingCircle.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Autorenew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showLoadingCircle,
                onValueChange = preferences.showLoadingCircle::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_controls_show_loading_circle),
                title = { Text(stringResource(R.string.pref_player_controls_show_loading_circle), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )

              PreferenceDivider()

              // 控件收起时贴底的迷你进度条（mpv 播放页）
              val showMiniProgressLine by preferences.showMiniProgressLine.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Timeline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showMiniProgressLine,
                onValueChange = preferences.showMiniProgressLine::set,
                modifier = Modifier.settingsAnchor("迷你播放进度条"),
                title = { Text("迷你播放进度条", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = { Text("控制条收起时在屏幕底边常驻一条细进度线，点按或拖动可直接定位；关闭后底边恢复为普通点击") },
              )

              PreferenceDivider()

              // 左下角悬浮的上一条/下一条切换按钮（mpv 播放页）
              val showFloatingPlaylistSwitcher by preferences.showFloatingPlaylistSwitcher.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Layers,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showFloatingPlaylistSwitcher,
                onValueChange = preferences.showFloatingPlaylistSwitcher::set,
                modifier = Modifier.settingsAnchor("左下角悬浮切换按钮"),
                title = { Text("左下角悬浮切换按钮", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = { Text("上一条 / 下一条视频的快捷切换；控制条显示时自动隐藏，打开播放队列时也会收起") },
              )
            }
          }
          // Display Section
          item {
            PreferenceSectionHeader(title = stringResource(R.string.pref_player_display))
          }
          
          item {
            PreferenceCard {
              val showSystemStatusBar by preferences.showSystemStatusBar.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Visibility,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showSystemStatusBar,
                onValueChange = preferences.showSystemStatusBar::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_display_show_status_bar),
                title = { Text(stringResource(R.string.pref_player_display_show_status_bar), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )

              PreferenceDivider()

              val showSystemNavigationBar by preferences.showSystemNavigationBar.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Visibility,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showSystemNavigationBar,
                onValueChange = preferences.showSystemNavigationBar::set,
                modifier = Modifier.settingsAnchor("显示控件时显示导航栏"),
                title = { Text("显示控件时显示导航栏", maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
              
              PreferenceDivider()
              
              val reduceMotion by preferences.reduceMotion.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Animation,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = reduceMotion,
                onValueChange = preferences.reduceMotion::set,
                modifier = Modifier.settingsAnchor(R.string.pref_player_display_reduce_player_animation),
                title = { Text(stringResource(R.string.pref_player_display_reduce_player_animation), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )

              PreferenceDivider()

              // 自动裁黑边（cropdetect）：mpv 专属，探测有几百毫秒开销 + 可能误裁，
              // 所以默认关闭、放在这里由用户自己决定
              val autoCropBlackBars by preferences.autoCropBlackBars.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Crop,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = autoCropBlackBars,
                onValueChange = preferences.autoCropBlackBars::set,
                modifier = Modifier.settingsAnchor(R.string.pref_auto_crop_black_bars_title),
                title = { Text(stringResource(R.string.pref_auto_crop_black_bars_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    stringResource(R.string.pref_auto_crop_black_bars_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }
        }
      }
    }
  }
}
