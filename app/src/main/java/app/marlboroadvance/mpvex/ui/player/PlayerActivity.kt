package app.marlboroadvance.mpvex.ui.player
import app.marlboroadvance.mpvex.ui.player.engine.EngineKind
import app.marlboroadvance.mpvex.ui.player.vlc.VlcPlayerActivity
import app.marlboroadvance.mpvex.ui.player.engine.PlayerLib

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import app.marlboroadvance.mpvex.MainActivity
import app.marlboroadvance.mpvex.privacy.AppBackgroundBlurController
import app.marlboroadvance.mpvex.privacy.AppStartupCoordinator
import app.marlboroadvance.mpvex.ui.player.danmaku.DanmakuOverlay
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koin.compose.koinInject
import kotlin.math.ceil
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import app.marlboroadvance.mpvex.database.entities.PlaybackStateEntity
import app.marlboroadvance.mpvex.databinding.PlayerLayoutBinding
import app.marlboroadvance.mpvex.domain.dislike.DislikeKey
import app.marlboroadvance.mpvex.widget.EmbyContinueWatchingWidget
import app.marlboroadvance.mpvex.domain.emby.ChineseSubtitleFilter
import app.marlboroadvance.mpvex.domain.emby.ChineseSubtitleMarks
import app.marlboroadvance.mpvex.domain.emby.EmbyClient
import app.marlboroadvance.mpvex.domain.emby.EmbyServer
import app.marlboroadvance.mpvex.domain.emby.StreamProbe
import app.marlboroadvance.mpvex.domain.playbackstate.repository.PlaybackStateRepository
import app.marlboroadvance.mpvex.domain.subtitle.SubtitleSource
import app.marlboroadvance.mpvex.domain.subtitle.online.OnlineSubtitleLibraryScope
import app.marlboroadvance.mpvex.preferences.AdvancedPreferences
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import app.marlboroadvance.mpvex.preferences.BrowserPreferences
import app.marlboroadvance.mpvex.preferences.DecoderPreferences
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.preferences.SubtitlesPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.ui.player.controls.PlayerControls
import app.marlboroadvance.mpvex.ui.player.danmaku.DanmakuRenderParams
import app.marlboroadvance.mpvex.ui.theme.MpvexTheme
import app.marlboroadvance.mpvex.presentation.components.MobileDataPrompt
import app.marlboroadvance.mpvex.presentation.components.MobileDataWarningDialog
import app.marlboroadvance.mpvex.utils.feedback.PlayerHaptics
import app.marlboroadvance.mpvex.utils.history.RecentlyPlayedOps
import app.marlboroadvance.mpvex.utils.media.HttpUtils
import app.marlboroadvance.mpvex.utils.media.SubtitleOps
import app.marlboroadvance.mpvex.utils.net.HttpClients
import app.marlboroadvance.mpvex.utils.storage.FileTypeUtils
import app.marlboroadvance.mpvex.utils.storage.FileFilterUtils
import com.github.k1rakishou.fsaf.FileManager
import `is`.xyz.mpv.MPVLib
import `is`.xyz.mpv.MPVNode
import `is`.xyz.mpv.Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.android.ext.android.inject
import java.io.File

/**
 * Main player activity that handles video playback using the MPV library.
 *
 * This activity manages:
 * - Video playback using MPV library
 * - System UI visibility (immersive mode)
 * - Audio focus management
 * - Picture-in-Picture (PiP) mode
 * - Background playback service
 * - MediaSession for external controls (Android Auto, Bluetooth, etc.)
 * - Playback state persistence and restoration
 * - Subtitle and audio track management
 * - Hardware key event handling
 *
 * @see PlayerViewModel for UI state management
 * @see MediaPlaybackService for background playback functionality
 */
@Suppress("TooManyFunctions", "LargeClass")
open class PlayerActivity :
  AppCompatActivity(),
  PlayerHost {
  // ==================== ViewModels and Bindings ====================

  /**
   * View model for managing player UI state.
   */
  private val viewModel: PlayerViewModel by viewModels<PlayerViewModel> {
    PlayerViewModelProviderFactory(this)
  }

  /**
   * Binding for the player layout.
   */
  private val binding by lazy { PlayerLayoutBinding.inflate(layoutInflater) }

  /**
   * Observer for MPV events.
   */
  private val playerObserver by lazy { PlayerObserver(this) }

  /**
   * 片源 HDR 格式识别（仅 mpv 内核；GSY / VLC 走各自独立的 Activity，不受影响）。
   * 生命周期与 mpv 内核绑定：初始化完成 [HDRFormatDetector.attach]，退出 / 释放前 detach。
   */
  private val hdrFormatDetector = HDRFormatDetector()

  /**
   * 本次播放会话已经确认过移动数据提醒（点过「继续播放」/「不再提示」）。
   * 同一会话里的切集 / 重试不再重复弹窗；新的播放请求（onNewIntent）会重置。
   */
  private var mobileDataConfirmed = false

  /**
   * 待确认的移动数据起播（Compose 三按钮弹窗，状态驱动）。
   * 弹窗渲染在 controls 的 `setContent` 里；确认 / 取消的回调由各入口自行闭包。
   */
  private var mobileDataPrompt by mutableStateOf<MobileDataPrompt?>(null)

  // ==================== Dependency Injection ====================

  /**
   * Repository for managing playback state.
   */
  private val playbackStateRepository: PlaybackStateRepository by inject()

  /**
   * Repository for managing playlists.
   */
  private val playlistRepository: app.marlboroadvance.mpvex.database.repository.PlaylistRepository by inject()

  /**
   * Preferences for player settings.
   */
  private val playerPreferences: PlayerPreferences by inject()
  private val decoderPreferences: DecoderPreferences by inject()

  /** 本次播放使用的内核 */
  private var engineKind: EngineKind = EngineKind.MPV

  /**
   * 本次播放用哪个内核。
   *
   * [GsyPlayerActivity] 会重写它直接返回 [EngineKind.GSY] ——
   * 「长按用备用内核播」走的就是那个 Activity，这样即便备用内核出问题，
   * 默认的 mpv 页面也完全不受影响。
   */
  protected open fun resolveEngineKind(preferred: String): EngineKind = EngineKind.from(preferred)

  /**
   * Preferences for audio settings.
   */
  private val audioPreferences: AudioPreferences by inject()

  /**
   * Preferences for subtitle settings.
   */
  private val subtitlesPreferences: SubtitlesPreferences by inject()

  /**
   * Preferences for advanced settings.
   */
  private val advancedPreferences: AdvancedPreferences by inject()

  /**
   * Preferences for browser settings.
   */
  private val browserPreferences: BrowserPreferences by inject()

  /**
   * Manager for file operations.
   */
  private val fileManager: FileManager by inject()

  /** 弹幕偏好（开关 / 字号 / 速度 / 透明度 / 密度 / 屏蔽词 / 弹幕源）。 */
  private val danmakuPreferences: app.marlboroadvance.mpvex.preferences.DanmakuPreferences by inject()

  /** Emby 仓库（片头片尾分段的精准数据源；非 Emby 播放用不到） */
  private val embyRepository: app.marlboroadvance.mpvex.domain.emby.EmbyRepository by inject()

  /**
   * Track selector for automatic audio/subtitle selection
   */
  private val trackSelector: TrackSelector by lazy {
    TrackSelector(audioPreferences, subtitlesPreferences)
  }

  // ==================== Views ====================

  /**
   * The MPV player view.
   */
  val player by lazy { binding.player }

  // ==================== State Management ====================

  /**
   * Current video file name being played.
   */
  private var fileName = ""

  /**
   * Unique identifier for the current media, used for saving/loading playback state.
   * For network streams, this includes a hash of the URI to ensure uniqueness.
   */
  private var mediaIdentifier = ""

  /**
   * 弹幕状态（加载 / 匹配 / 过滤）。
   *
   * 只在 mpv 内核的播放页存在；GSY 播放页与视界流不接（弹幕要跟随 mpv 的
   * `time-pos`，换内核要重新对接一遍）。
   * 字段用 `by lazy` + nullable：弹幕默认是关的，不该在 onCreate 里就建协程作用域。
   */
  private var danmakuState: app.marlboroadvance.mpvex.ui.player.danmaku.PlayerDanmakuState? = null

  /**
   * 弹幕状态访问器（给 MoreSheet / PlayerSheets 用）。
   *
   * 沿用 MoreSheet 里已有的做法：那几处已经在直接从宿主 Activity 取 Emby 上下文
   * （`currentEmbyItemId()` 等），弹幕也照抄这一套，不再给那条已经很长的参数表加参数。
   */
  internal fun danmakuState(): app.marlboroadvance.mpvex.ui.player.danmaku.PlayerDanmakuState? = danmakuState

  /**
   * 「从头播放」一次性标记。
   *
   * Emby 详情页的「从头播放」会带 `play_from_start=true` 发起播放。置位后，
   * [applyPlaybackState] 不再把本地续播记录里的 lastPosition 套回 `time-pos`
   * —— 否则「从头播放」会被本地续播覆盖成「继续播放」。
   *
   * 只对本次 intent 的第一个视频生效（[loadVideoPlaybackState] 读出后立刻清掉），
   * 这样剧集连播时后面的剧集仍然能恢复各自的观看进度。
   */
  private var playFromStartOnce = false

  /**
   * 「整场从头播放」标记（随机播放入口专用）。
   *
   * 「随机播放 / 随机播放收藏」里可能混着已经看完的剧：如果切到下一个视频时
   * 恢复本地续播记录，会直接跳到片尾一秒就结束，观感极差。所以这两个入口
   * 带 `play_from_start_all=true`，让**本次播放会话里的每一个视频**都从头放。
   *
   * 与 [playFromStartOnce] 的区别：它在整个会话内持续生效（读的时候不清零），
   * 直到下一个 intent 重新赋值（随机入口必然带 true，其它入口必然是 false）。
   */
  private var playFromStartAllSession = false

  /**
   * Playlist of URIs for sequential playback
   */
  internal var playlist: List<Uri> = emptyList()

  /**
   * 与 [playlist] 下标一一对应的显示标题。
   *
   * 网络流（尤其 Emby 的 `/Videos/{id}/stream`）URL 末段没有可用片名，
   * 只能从 URL 猜 → 猜出来是 "stream"。发起播放的一方知道真实片名，
   * 通过 intent extra `playlist_titles` 传进来，切集时优先用它。
   */
  private var playlistTitles: List<String> = emptyList()

  /**
   * 「每部剧记住播放设置」用的键，与 playlist 下标一一对应（Emby 剧集是 SeriesId）。
   *
   * 单文件播放不走列表，用 [singleSeriesKey]；
   * 列表播放按下标取，切集时键随之换成新一集所属的剧。
   * 本地播放（非 Emby）两个都是空，记忆逻辑整体跳过。
   */
  private var playlistSeriesKeys: List<String> = emptyList()
  private var singleSeriesKey: String? = null

  /**
   * 与 [playlistSeriesKeys] 平行的「**剧名**」（Emby 的 `SeriesName`）。
   *
   * ⚠️ 弹幕自动匹配只能拿剧名去搜番。原因是：点第 5 集进来时 title 是
   * 「都市传说」这种**分集名**，拿它去查 dandanplay 是查不到结果的；
   * 要查的是整部剧的名（「某科学的超电磁炮」）。电影这类非剧集条目没有剧名
   * ⇒ 空串 ⇒ 调用方退回用显示名。
   */
  private var playlistSeriesNames: List<String> = emptyList()
  private var singleSeriesName: String? = null

  /**
   * 交接单里带来的「当前亮度」（0~1），由 [onStart] 消费一次即清空。
   *
   * 为什么要有这一份：`onStart` 会按记忆重设亮度，但记忆里可能**根本没有这部片**
   * （用户从没在 mpv 侧调过亮度、刚在 GSY 侧调暗后切回来），那种情况下只有
   * 交接单里的值才是正确的。不消费它是「切内核亮度跳一下」的根因。
   */
  private var handoffBrightness: Float? = null

  /**
   * 与 [playlist] 同序的「多版本名」（空串 = 这一条没有多版本 / 没选版本）。
   *
   * 只在 Emby 多版本条目上才有值（用户在下拉框里选了哪个版本），顶栏会把它追加在片名后面。
   * 与 `playlistTitles` / `playlistSeriesKeys` 一样是**平行数组** —— 队列换位 / 删除时必须同步。
   */
  private var playlistMediaSourceNames: List<String> = emptyList()

  /**
   * 与 [playlist] 同序的 Emby **媒体源 Id**（`MediaSources[i].Id`；空串 = 该条没指定版本）。
   *
   * 为什么必须是平行数组、而不是继续用 `ItemId → MediaSourceId` 的 Map：
   * **多版本连播时，队列里多个项共用一个 ItemId**，Map 只能存下一个版本，
   * 切到第二个版本后「当前版本」会退回第一个 —— 顶栏版本名、按版本的进度键、
   * 在线字幕按版本搜索全都会指向错的版本。
   *
   * 与 [playlistItemIds] 一样在换位 / 删除时同步维护。
   */
  @Volatile
  private var playlistMediaSourceIds: List<String> = emptyList()

  /**
   * 与 [playlist] 同序的 Emby **ItemId**（非 Emby 播放为空表）。
   *
   * 为什么既留「路径反查」（[currentEmbyItemId]）又要这个平行数组：
   * 开了「预解析直链」后 mpv 的 `path` 是 302 之后的真实地址（网盘域名 / ISO 本地代理），
   * 里面根本没有 `/Videos/{id}/stream` 可反查 —— 那时只能按下标取。
   * 与 `playlistTitles` / `playlistMediaSourceNames` 一样是**平行数组**，
   * 队列换位 / 删除时必须同步（见 `movePlaylistItem` / `removePlaylistItem`）。
   *
   * ⚠️ `@Volatile`：`EmbyPlaybackReporter` 的轮询协程在 **IO 线程**读它（见
   * `onCreate` 里 `idProvider` 的注释），主线程切集后必须能立刻看见新值，
   * 否则会拿上一集的 Id 去发进度。
   */
  @Volatile
  private var playlistItemIds: List<String> = emptyList()

  /** 与 [playlistItemIds] 同序的媒体库 Id；空串 = 入口未提供明确归属。 */
  @Volatile
  private var playlistLibraryIds: List<String> = emptyList()

  /**
   * 当前挂着的那一个 Emby 上报观察者。
   *
   * 留着引用只为一件事：本页 `singleTask`，[onNewIntent] 换片时要能**先摘掉旧的再挂新的**
   * （见 [startEmbyReporting]）。为空 = 这次播放不是从 Emby 发起的。
   */
  private var embyReporterObserver:
    app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EmbyPlaybackLifecycleObserver? =
    null

  /**
   * 当前这一场 Emby 会话的令牌。
   *
   * 与 [embyReporterObserver] 成对：`singleTask` 复用时必须把**旧令牌**传给
   * `EmbyPlaybackReporter.stop(token)`，不能无参调用 —— 无参会把新旧两个会话的
   * 全局字段当成同一场结算，旧会话的 Stopped 会挂到新条目上。
   */
  private var embyReporterToken: Any? = null

  /**
   * 本次播放请求代次：**每收到一次新的播放请求就递增**。
   *
   * ⚠️ 与 [playbackFileGeneration] 分工不同：那个只在 `FILE_LOADED` 时递增，
   * 这里挂掉的「第一次 loadfile 还没跑完、第二次请求已经到了」的窗口里它根本不变。
   * 后台 `loadfile` 协程必须在真正调用 `PlayerLib.command` 前比对它，
   * 否则旧请求的 `loadfile` 会晚到并把新视频顶掉 —— 表现就是串台 / 闪退。
   */
  private var playbackLoadGeneration = 0

  /**
   * 最近一次播放请求对应的 Emby 条目 Id / 媒体源 Id。
   *
   * 为什么必须有它：单条 Emby 播放（`emby_single_launch`）时队列平行数组按设计为空，
   * 而新文件在 `FILE_LOADED` 之前 mpv `path` 还是上一场 STRM 视频 ——
   * 若只靠 `path` 反查，就会把新条目认成上一场的 STRM 条目。
   */
  private var pendingEmbyItemId: String? = null
  private var pendingEmbyMediaSourceId: String? = null
  private var pendingEmbyLibraryId: String? = null

  /**
   * 当前 `loadfile` 之前、新文件尚未 `FILE_LOADED` 的窗口。
   *
   * `true` 时 [currentEmbyItemId] 优先使用本次请求的 [pendingEmbyItemId]，
   * 不允许读 mpv 旧 `path`。
   */
  private var awaitingFileLoadForPendingEmby = false

  /**
   * 与 [playlist] 同序的 Emby 剧集原始序号（`"2005"` = S02E05；空串 = 不是剧集）。
   *
   * ⚠️ 只给**弹幕匹配**用：弹幕库的集号是「第几集」，而 [playlistIndex] 是「队列里的第几个」。
   * 从第 5 集点进详情页播放时队列只有 1 条，按下标算会取成第 1 集的弹幕 ——
   * 用户看到的现象就是「弹幕和画面完全对不上」。
   *
   * 与 [playlistItemIds] 一样是平行数组，所以队列换位 / 删除时必须同步
   * （见 `movePlaylistItem` / `removePlaylistItem`）。
   */
  private var playlistEpisodeNumbers: List<String> = emptyList()

  /**
   * Emby **ItemId → 用户为该条选定的媒体源 Id**（多版本条目才有；单版本 / 非 Emby 为空表）。
   *
   * 为什么是 Map 而不是又一个平行数组：它的读取方是 [saveVideoPlaybackState]，
   * 靠「从 mpv 路径反查出的 ItemId」来查（队列换位后下标会与 intent 的原始顺序错位，
   * 用下标索引必错）。Map 按 Id 查，与队列顺序完全无关，换位 / 删除都不需要同步。
   */
  private var embyMediaSourceByItemId: Map<String, String> = emptyMap()

  /**
   * 视频预加载：对下一集的流地址做 HTTP Range 预取的协程。
   *
   * 目标是在当前视频起播 [PlayerPreferences.PRELOAD_TRIGGER_SECONDS] 秒后，
   * 提前把下一集开头一段数据拉过来（预热 DNS / 连接 / 服务端转码会话），
   * 用户切集时更无缝。受「视频预加载」偏好开关控制。
   */
  private var preloadJob: Job? = null

  /**
   * 已经为哪个 playlistIndex 发起过预加载。
   *
   * 用下标（而不是 URI）做去重键：切集时下标必变，保证每集只预加载一次；
   * -1 表示还没预加载过。
   */
  private var preloadRequestedForIndex: Int = -1

  /**
   * 预加载专用的 HTTP 客户端：超时压得很短，失败也不影响正常播放。
   *
   * ⚠️ **故意不并入 [EmbyHttp]共享池**：这里要的就是「5秒连不上立刻放弃」——
   * 预加载是后台锦上添花，绝不能占着共享连接池里的连接等 15 秒超时，
   * 把正在播的正片挤掉。独立的短超时客户端反而是这个场景的正确选择。
   */
  private val preloadHttpClient: OkHttpClient by lazy {
    HttpClients.build(
      name = "player-preload",
      connectTimeoutSeconds = 5,
      readTimeoutSeconds = 10,
    )
  }

  /**
   * Current index in the playlist.
   *
   * 用 `mutableStateOf` 暴露给 Compose：切集（playNext/playPrevious）改的是这个值，
   * 但上一集/下一集按钮的 enabled、悬浮切换件的显隐都是**组合期**读 `hasPrevious()/
   * hasNext()` 算出来的 —— 若它是普通 var，值变了不会触发重组，按钮就「卡」在旧状态
   * （横屏尤其明显：切了下一集后上一集按钮仍是灰色、点不动）。改成可观察状态后，
   * 位置一变 UI 立即刷新。所有非组合场景的读写照常当普通 Int 用，零影响。
   */
  internal var playlistIndex: Int by mutableStateOf(0)

  /**
   * 网络播放队列里每个文件的**原始网络路径**（与 [playlist] 同序同长）。
   *
   * 为什么不能只靠 intent 里那个单值 `network_file_path`：队列连播时换片不会重建
   * intent，单值永远是第一个文件的路径 —— 进度/history 键（见 [getMediaIdentifier]）
   * 与字幕自动加载就会全串到第一片上。有了这份同序表，两者都能按 [playlistIndex]
   * 取当前片的真实路径。非网络队列为空表，行为与从前完全一致。
   */
  private var networkFilePaths: List<String> = emptyList()

  /**
   * Shuffled order of playlist indices (when shuffle is enabled)
   */
  private var shuffledIndices: List<Int> = emptyList()

  /**
   * Current position in shuffled playlist (when shuffle is enabled).
   * 同样做成可观察状态，保证随机模式下上一集/下一集按钮的 enabled 也随位置即时刷新。
   */
  private var shuffledPosition: Int by mutableStateOf(0)

  /**
   * Playlist ID for tracking play history (optional, only for custom playlists)
   */
  private var playlistId: Int? = null

  /**
   * Tracks the starting offset of the loaded playlist window in the full playlist.
   * Used for windowed loading to prevent ANR with large playlists.
   */
  private var playlistWindowOffset: Int = 0

  /**
   * Total count of items in the full playlist (when using windowed loading).
   * -1 means unknown or not using windowed loading.
   */
  var playlistTotalCount: Int = -1
    private set

  /**
   * Indicates whether the current playlist is an M3U playlist sourced from database.
   * Used to skip thumbnail/metadata extraction for network streams.
   */
  private var isM3uPlaylist: Boolean = false

  /**
   * Helper for managing Picture-in-Picture mode.
   */
  private lateinit var pipHelper: MPVPipHelper

  private var isReady = false // Single flag: true when video loaded and ready
  /** 每次 FILE_LOADED 递增；避免上一条媒体的延迟解码检查影响当前条目。 */
  private var playbackFileGeneration = 0
  /** 直出模式每条媒体最多降级一次，防止 vo / hwdec 重协商形成循环。 */
  private var directOutputFallbackApplied = false
  /**
   * 落盘缓存本场只体检一次。
   *
   * 扫目录算占用是几百毫秒级的 IO，每切一集都扫没必要；而 mpv 自己的 LRU 已经保证
   * 「单条流不超过 cache-persize」，一场播放里真正会失控的只有「历史遗留总量」，
   * 开播前兜一次底就够。
   */
  private var diskCacheTrimDone = false
  /** 卡死看门狗：解码器「出一两秒后停住」时自动切软解 / 关闭 dr。 */
  private var stallWatchJob: Job? = null
  private var stallRecoveryAttempts = 0
  /**
   * 起播看门狗：网络地址交出去之后迟迟没有 `file-loaded` ⇒ 提示「连不上视频源」。
   *
   * 与 [stallWatchJob] 分工不同：那个管「已经出画面、后来卡住」，这个只管
   * 「连文件都没打开」。两者都只在 mpv 内核下运行。
   */
  private var startupWatchJob: Job? = null
  private var isUserFinishing = false
  private var isManualBackgroundPlayback = false // Track manual background playback trigger

  /**
   * 上一次系统返回被拦下的时刻（`SystemClock.elapsedRealtime`），0 表示当前没有待确认的返回。
   *
   * 只服务「二次返回退出」：第一次返回记时间戳并提示，第二次落在时间窗口内才真的结束播放。
   * 用 `elapsedRealtime` 而不是 `currentTimeMillis` —— 后者会被系统对时改掉，
   * 中途改时间可能出现「刚按过却判定超时」或「隔很久还算连击」。
   */
  private var lastBackAttemptAtMs = 0L

  /**
   * 进过小窗、且还没有被判定成「展开回全屏」。
   *
   * 用途：区分离开小窗的两种去向。**小窗被关掉**（点了小窗上的叉）必须结束整个播放会话，
   * 否则画面没了、播放却留在前台服务与媒体通知里，从通知栏还能继续播；**展开回全屏**则是
   * 正常离开，交还给原有的后台播放逻辑。
   *
   * ⚠️ 不能只靠「退出小窗后有没有紧跟一次 `onResume`」来区分：部分 ROM 在关闭小窗的
   * 过渡动画里也会给一次瞬时 `onResume`，按那条判据会把「关掉」误判成「展开」，
   * 于是清理逻辑整段不执行（v4038 真机就是这样漏的）。真正稳的判据是**终态**：
   * 等状态稳定下来，看活动是不是真的回到了前台（`RESUMED`）。见 [settlePipExit]。
   */
  private var pipEntered = false

  /** 已收到「退出小窗」，正在等终态判定（防止 [settlePipExit] 重复执行）。 */
  private var pipExitPending = false
  private var mpvInitialized = false // Track MPV initialization state
  /**
   * 首帧视频尺寸到达后只据此设一次方向；之后切集不再调用 [setOrientation]，
   * 否则「按视频方向」模式下下一集若是竖屏内容会被翻成竖屏，违背用户当前方向。
   */
  private var videoParamsOrientationHandled = false
  private var savePlaybackStateJob: kotlinx.coroutines.Job? = null // Track ongoing save job

  // ==================== Background Playback ====================

  /**
   * Reference to the background playback service.
   */
  private var mediaPlaybackService: MediaPlaybackService? = null

  /**
   * Tracks whether we're currently bound to the background playback service.
   */
  private var serviceBound = false

  // ==================== MediaSession ====================

  /**
   * 系统媒体会话（清单 1.5 拆分第 3 刀）：锁屏 / 通知栏 / 蓝牙 / Android Auto 的播放控制。
   *
   * 懒加载：只有真正开始播放、且内核已就绪时才创建，避免冷启动就占系统资源。
   */
  private val mediaSession by lazy {
    PlayerMediaSession(
      appContext = applicationContext,
      onPlay = { viewModel.unpause() },
      onPause = { viewModel.pause() },
      onSeekTo = { posMs -> viewModel.seekTo((posMs / 1000).toInt()) },
      currentPositionMs = { (viewModel.pos ?: 0) * 1000L },
      isPaused = { viewModel.paused ?: false },
    )
  }

  // ==================== Audio Focus ====================

  /**
   * 音频焦点 + 拔耳机处理（清单 1.5 拆分第 2 刀）。
   *
   * 懒加载：它只在 [initializeMpvAndFinishSetup] 走到音频设置那一步时才被创建，
   * 那时 viewModel 已经就绪，可以安全地把 `paused` 传成回调。
   */
  private val audioFocus by lazy {
    PlayerAudioFocus(
      context = this,
      isPaused = { viewModel.paused ?: false },
      onPause = { viewModel.pause() },
      onResume = { viewModel.unpause() },
      onScreenKeepOnChange = { keepOn ->
        if (keepOn) {
          window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
          window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
      },
      // 与 AudioRouteWatcher 共用同一个开关：设置里关掉后两条路都不再暂停
      shouldPauseOnNoisy = { audioPreferences.headphoneAutoPause.get() },
    )
  }

  // ==================== 定时关闭 / 耳机断开 ====================

  /**
   * 定时关闭控制器（**进程级单例**，不是本页自有的）。
   *
   * 之所以不能放在 ViewModel 里：后台播放时 Activity 会销毁、ViewModel 跟着清掉，
   * 而睡前场景恰恰是「锁屏听声音」—— 那时候定时必须还在走。详见
   * [SleepTimerController] 的类注释。
   */
  private val sleepTimer: SleepTimerController by inject()

  /** 本页对定时器的绑定令牌（见 SleepTimerController.detach 的注释）。 */
  private var sleepTimerBinding: Long? = null

  /** 耳机 / 蓝牙断开监听（进程级单例，与 [MediaPlaybackService] 共用一份注册）。 */
  private val audioRouteWatcher: AudioRouteWatcher by inject()

  /** 收集定时器事件的协程（只在本页存活期间收集，用于提示一句）。 */
  private var sleepTimerEventsJob: Job? = null

  /**
   * 把这一侧的暂停入口交给定时器 / 耳机监听，并开始收事件。
   *
   * 必须在 mpv 初始化之后调：`pause` 走 [PlayerViewModel.pause]，那条路径会顺带
   * 把暂停时间点写进播放记忆、并通知 Emby 上报状态 —— 直接写 mpv 的 `pause` 属性
   * 做不到这两件事（所以只在 Activity 已经销毁、只剩内核时才用属性兜底）。
   */
  private fun setupSleepTimer() {
    sleepTimerBinding =
      sleepTimer.attach(
        pause = { viewModel.pause() },
        isPaused = { viewModel.paused ?: false },
      )
    // 耳机断开也走同一套暂停入口；「先静音再暂停」只在没有注入动作时才自己做，
    // 这里注入了 ⇒ 它会直接调 pause，不会去动 mute 属性。
    audioRouteWatcher.setPauseAction({ viewModel.pause() }, supportsMute = true)
    audioRouteWatcher.acquire()

    sleepTimerEventsJob?.cancel()
    sleepTimerEventsJob =
      lifecycleScope.launch {
        sleepTimer.events.collect { event ->
          val message =
            when (event) {
              SleepTimerEvent.Paused ->
                app.marlboroadvance.mpvex.R.string.toast_sleep_timer_ended
              SleepTimerEvent.WaitingForEnd ->
                app.marlboroadvance.mpvex.R.string.toast_sleep_timer_waiting_end
              // 片尾停止是用户预期的结果，不需要再弹一句
              SleepTimerEvent.StoppedAtEndOfFile -> return@collect
            }
          android.widget.Toast
            .makeText(this@PlayerActivity, getString(message), android.widget.Toast.LENGTH_SHORT)
            .show()
        }
      }
  }

  @RequiresApi(Build.VERSION_CODES.P)
  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)


    // ── 隐私门禁（直达入口）──
    // 本页在 Manifest 里是 exported + VIEW/SEND filter：其他应用「用…打开」
    // 或桌面快捷方式可以**不经过 MainActivity** 直接拉起它。门禁只在主界面
    // 生效的话，这条路就是绕道 —— 未授权时用户会看到一个能放片的播放器。
    //
    // 处理方式不是弹窗（播放页没有合适的承载面），而是把用户送回主界面：
    // 那里会渲染隐私确认页，确认后他要看的内容还在。
    // ⚠️ 必须排在 redirectToPreferredEngine() 与 setContentView 之前：
    //    后者会让 SurfaceView 立刻 attachSurface，那时再退出已经太晚。
    if (!AppStartupCoordinator.isGranted()) {
      startActivity(Intent(this, MainActivity::class.java))
      finish()
      return
    }

    // ── 默认播放内核是 GSY 时，把这次播放整体转交给 GSY 播放页 ──
    // 必须在任何 mpv 初始化之前判断，转交时连画面都还没建起来，观感上就是直接进 GSY。
    if (redirectToPreferredEngine()) return

    setContentView(binding.root)

    // 弹幕状态：默认关，所以**按需**创建（不建就不会有任何网络请求）。
    danmakuState = app.marlboroadvance.mpvex.ui.player.danmaku.PlayerDanmakuState(
      preferences = danmakuPreferences,
      scope = lifecycleScope,
    )

    // ── 播放内核选择 ──
    // intent 里带 "engine" 的长按反选优先，否则用设置里的默认内核。
    // 必须在任何 PlayerLib 调用之前定下来：门面层靠它决定转发给 mpv 还是 Exo。
    // 本页固定 mpv。备用内核 GSY 走独立的 GsyPlayerActivity（官方默认布局 + 官方三行用法），
    // 两套东西不再共用同一个 Activity，互不干扰。
    engineKind = EngineKind.MPV
    PlayerLib.kind = EngineKind.MPV

    // OPTIMIZATION: Set volume control stream so hardware buttons control media volume
    volumeControlStream = AudioManager.STREAM_MUSIC

    // ── 内核初始化：必须同步完成，onCreate 返回前 mpv 句柄就要可用 ──
    // ## 这里曾经被改成异步，直接导致「点播放 → 闪退」（清单 #26 的由来）
    // 原来的写法是 `lifecycleScope.launch { withContext(IO) { … } ; setupMPV() }`，
    // 动机是「assets 拷贝 / SAF 读配置是纯 IO，别占住主线程」。但它破坏了一个
    // 硬性前提：**`onCreate` 返回时 mpv 必须已经 create**。
    // 原因在 `MPVView` 的继承链：`BaseMPVView extends SurfaceView`。
    // `setContentView` 一执行，首帧 traversal 就会回调 `surfaceCreated`，
    // 而它的实现是 `MPVLib.attachSurface(holder.surface)` —— 一个 native 调用。
    // AAR 里所有 native 方法操作的句柄都由 `MPVLib.create()` 分配，
    // 在 create 之前调用 = 解引用空指针 = **SIGSEGV**。
    // 这类崩溃在 native 栈里，**JVM 的 try/catch 与 runCatching 都拦不住**，
    // 表现就是整个进程直接消失、且拿不到任何 Java 堆栈。
    // 时序上 IO 段要几百 ms 到几秒（首次进播放页要拷 scripts/shaders/fonts，
    // 还要读 SAF 同步用户自建 mpv 目录），而首帧只要一帧（~16ms）——
    // 异步化之后 `attachSurface` **必然**抢在内核 create 之前跑，100% 复现。
    // 同一窗口里还有第二条路：`onResume → updateVolume() → viewModel` 让
    // `PlayerViewModel` 构造，其字段初始化里的 `PlayerLib.propInt["volume-max"]`
    // 首次访问会触发 native `observeProperty`，同样是死路。
    // ## 现在的做法
    // 同步调用（回到改造前的行为），**但先把 IO 挪出主线程的那部分成果保留**：
    //  ① `Anime4KManager.prepareOnIoThread()` 自带 `.assets_copied` 标记文件的快路径，
    //     冷启动第二次起连 `assets.list()` 都不进；
    // ② [PlayerLib] 的内核就绪门禁作为第二道防线 ——
    //     万一将来又有人挪动初始化时机，最坏也只是「值读不到」而不是「进程崩掉」。
    // 想彻底去掉主线程 IO 的正确解法是**在 Application 启动时预热**拷贝，
    // 而不是把内核 create 推迟到 Activity 里 —— 那是另一件事，不在这里做。
    prepareMpvFilesOnIoThread()
    initializeMpvAndFinishSetup()
  }

  /**
   * mpv 配置文件就绪之后的初始化 + 页面装配（清单 #20 必修 1）。
   *
   * 从 [onCreate] 原样搬出来的部分，因此**整体仍跑在主线程**
   *（[lifecycleScope] 的默认 dispatcher 就是 `Dispatchers.Main.immediate`）。
   *
   * 搬出来而不是只把 `setupMPV()` 异步化，是因为 `player.initialize()` 之后那一整段
   * （`setupAudio` / `setupPlayerControls` / `player.playFile(uri)` …）全都依赖
   * 内核**已经初始化完**这个前提 —— 只把 IO 挪走而把 `player.initialize()` 留在原地，
   * 会让 `playFile` 有机会抢在内核就绪前跑。
   */
  @RequiresApi(Build.VERSION_CODES.P)
  private fun initializeMpvAndFinishSetup() {
    // NOW initialize MPV - it will find and load the scripts we just copied
    player.initialize(filesDir.path, cacheDir.path)
    mpvInitialized = true
    // 句柄此刻才真正存在，开门禁（清单 #26）。
    // 必须在任何 PlayerLib 调用之前 —— 下面紧接着就是 addObserver / observeProperty。
    PlayerLib.markCoreReady()
    Log.d(TAG, "MPV initialized")

    // Add observer after initialization
    PlayerLib.addObserver(playerObserver)
    hdrFormatDetector.attach()

    MediaPlaybackService.createNotificationChannel(this)
    setupAudio()
    setupBackPressHandler()
    setupPlayerControls()
    // 弹幕层独立成 View 层，声明在 controls 之前（= 控件下面）。
    // 顺序无依赖：danmakuState 在 onCreate 更早处（L510）就建好了。
    mountDanmakuLayer()
    setupPipHelper()
    setupMediaSession()

    // Emby：本次播放来自 Emby 时，把播放进度实时回传给服务器
    // （开始 / 进度 / 暂停 / 切下一集 / 退出）。非 Emby 播放不会注册，无任何副作用。
    startEmbyReporting(intent)

    playlistId = intent.getIntExtra("playlist_id", -1).takeIf { it != -1 }
    playlistIndex = intent.getIntExtra("playlist_index", 0)

    // Emby「从头播放」：本次启动的第一个视频不要从本地续播记录恢复进度
    playFromStartOnce = intent.getBooleanExtra("play_from_start", false)
    // 随机播放入口：整场每个视频都从头放（连播切集也不恢复进度）
    playFromStartAllSession = intent.getBooleanExtra("play_from_start_all", false)

    // Load playlist from intent extras first (fast path - backward compatibility)
    playlist = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
      intent.getParcelableArrayListExtra("playlist", Uri::class.java) ?: emptyList()
    } else {
      @Suppress("DEPRECATION")
      intent.getParcelableArrayListExtra("playlist") ?: emptyList()
    }

    // 与 playlist 一一对应的显示标题（由发起方写入，如 Emby 的「S01E05 剧集名」）。
    // 没有这个列表时只能从 URL 末段猜标题 —— Emby 的流地址末段固定是 "stream"，
    // 于是从第二个视频起标题全变成 "stream"（ bug）。有它就优先用它。
    playlistTitles = intent.getStringArrayListExtra("playlist_titles") ?: emptyList()
    // 「记住每部剧的播放设置」的键，与 playlist 下标一一对应
    playlistSeriesKeys = intent.getStringArrayListExtra("playlist_series_keys") ?: emptyList()
    singleSeriesKey = intent.getStringExtra("emby_series_key")
    // ⚠️ 剧名（与 playlist 同序）——**弹幕自动匹配必须用它**，不能用某一集的标题。
    //    搜「都市传说」（分集名）在弹幕库里是搜不到番的，必须搜「某科学的超电磁炮」。
    //    电影/音乐等非剧集条目没有剧名 ⇒ 空串 ⇒ 退回显示名，行为与旧版一致。
    playlistSeriesNames = intent.getStringArrayListExtra("playlist_series_names") ?: emptyList()
    singleSeriesName = intent.getStringExtra("emby_series_name")
    // 交接单带来的亮度（重建 / 首次进入时由 onStart 消费）
    handoffBrightness = PlayerHandoff.read(intent).brightness
    // Emby 多版本名（与 playlist 下标一一对应，空串占位）——顶栏用它显示「正在播的是哪个版本」
    playlistMediaSourceNames =
      intent.getStringArrayListExtra("emby_media_source_names") ?: emptyList()
    // Emby 媒体源 Id（与 playlist 同序）—— 同一个 ItemId 的多个版本靠它区分
    playlistMediaSourceIds =
      intent.getStringArrayListExtra(
        app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_MEDIA_SOURCE_ID,
      ) ?: emptyList()
    // Emby ItemId（与 playlist 同序）—— 路径反查不到时靠它按当前下标取
    playlistItemIds =
      intent.getStringArrayListExtra(
        app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_ITEM_IDS,
      ) ?: emptyList()
    playlistLibraryIds =
      intent.getStringArrayListExtra(
        app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_LIBRARY_IDS,
      ) ?: emptyList()
    // 网络队列的原始路径表（与 playlist 同序）—— 换片后按 playlistIndex 取当前片的
    // 网络路径算进度键 / 找字幕，避免队列连播时全串到第一片（见 networkFilePaths 注释）
    networkFilePaths = intent.getStringArrayListExtra("network_file_paths") ?: emptyList()
    // Emby 剧集原始序号（与 playlist 同序，空串 = 不是剧集）—— 弹幕按真实集号匹配，
    // 而不是按队列下标（从第 5 集单独点播时，队列只有 1 条，下标 0 会被当成第 1 集）
    playlistEpisodeNumbers =
      intent.getStringArrayListExtra(
        app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_EPISODE_NUMBERS,
      ) ?: emptyList()
    // Emby 多版本：ItemId → 选定的媒体源 Id（按版本记进度的键靠它拼，见 EmbyVersionProgress）
    embyMediaSourceByItemId = buildEmbyMediaSourceMap(intent)
    viewModel.seriesKey = currentSeriesKey()

    // If playlist is empty but playlist_id is provided, load asynchronously from database
    // Load all items - LazyColumn handles pagination/virtualization efficiently
    if (playlist.isEmpty() && playlistId != null) {
      lifecycleScope.launch(Dispatchers.IO) {
        val pid = playlistId ?: return@launch
        try {
          // Check if this is an M3U playlist
          val playlistEntity = playlistRepository.getPlaylistById(pid)
          isM3uPlaylist = playlistEntity?.isM3uPlaylist ?: false

          // Load all items - LazyColumn will handle virtualization/pagination efficiently
          val items = playlistRepository.getPlaylistItemsAsUris(pid)
          val totalCount = items.size

          withContext(Dispatchers.Main) {
            playlist = items
            playlistWindowOffset = 0
            playlistTotalCount = totalCount
            Log.d(TAG, "Loaded all $totalCount items from playlist $pid (isM3U: $isM3uPlaylist)")
            // Re-initialize shuffle now that playlist is available
            if (viewModel.shuffleEnabled.value) {
              onShuffleToggled(true)
            }
          }
        } catch (e: Exception) {
          Log.e(TAG, "Failed to load playlist from database", e)
        }
      }
    }

    // Only auto-generate playlist from folder if playlist mode is enabled and no playlist_id
    if (playlist.isEmpty() && playlistId == null && playerPreferences.playlistMode.get()) {
      val path = parsePathFromIntent(intent)
      if (path != null) {
        generatePlaylistFromFolder(path)
      }
    }

    // Extract fileName early so it's available when video loads
    fileName = getFileName(intent)
    if (fileName.isBlank()) {
      fileName = intent.data?.lastPathSegment ?: "Unknown Video"
    }
    mediaIdentifier = getMediaIdentifier(intent, fileName)

    // Set HTTP headers (including referer) BEFORE playing the file
    setHttpHeadersFromExtras(intent.extras)

    // Guard against opening a local file that was deleted (e.g. externally)
    // before it was launched. Avoids a blank/stuck player with no feedback.
    val initialUri = extractUriFromIntent(intent)
    if (initialUri != null && isLocalFileMissing(initialUri)) {
      viewModel.showToast(getString(app.marlboroadvance.mpvex.R.string.toast_file_no_longer_exists))
      finishAndRemoveTask()
      return
    }

    // 起播前已被 Emby 侧判定为死链（403 / 404 / 登录失效）：
    // 地址**根本没交给 mpv** ⇒ 不会 native 崩溃，直接把原因显示成卡片。
    // 见 EmbyViewModel.play() 里对 StreamProbe.Denied 的处理。
    val preflightError = intent.getStringExtra("play_error")
    if (preflightError != null) {
      viewModel.showPlaybackError(preflightError)
    } else {
      getPlayableUri(intent)?.let { uri -> requestStartPlayback(uri) }
    }

    // Only set orientation immediately if NOT in Video mode
    // For Video mode, wait for video-params/aspect to become available
    if (playerPreferences.orientation.get() != PlayerOrientation.Video) {
      setOrientation()
    }

    // Apply persisted shuffle state after playlist is loaded
    viewModel.applyPersistedShuffleState()

    window.attributes.layoutInDisplayCutoutMode =
      WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
  }

  /**
   * 起播前的移动数据提醒门控：移动数据网络 + 远程 http(s) 流 + 用户没关提醒时先弹三按钮框。
   * 只挡 `loadfile`，mpv 内核已在 `onCreate` 同步初始化完毕，不影响 SurfaceView 时序。
   */
  private fun requestStartPlayback(uri: String) {
    if (MobileDataPlaybackGuard.shouldConfirm(this, playerPreferences, uri, mobileDataConfirmed)) {
      mobileDataPrompt = MobileDataPrompt(
        uri = uri,
        onContinue = {
          mobileDataConfirmed = true
          startPlayback(uri)
        },
        onCancel = { finish() },
      )
    } else {
      startPlayback(uri)
    }
  }

  /**
   * 把地址直接交给 mpv 起播，**不再探测**。
   *
   * ## 为什么这里不再发探测请求（v128）
   *
   * v127 曾在这里对每条 http(s) 地址发一次 `Range: bytes=0-0`，用来把死链挡在 mpv 之外。
   * 代价是**每次起播多打一次 CDN** —— 对网盘/CDN 来说这就是一条会被风控记下的请求，
   * 而 Emby 侧「预解析直链」本来就会发同样的一次请求（`EmbyClient.resolveStreamUrl`）。
   *
   * 现在判定合并到那次已有的请求里，结论通过 `play_error` extra 带进本页
   * （见 onCreate 里的 preflightError）。所以正常起播路径**零额外请求**。
   *
   * 探测能力没有丢，只是挪到了「重试」—— 见 [retryPlayback]。
   */
  private fun startPlayback(uri: String) {
    startStartupWatchdog(uri)
    // mpv 的 JNI 门面在极端情况下会直接抛（初始化竞态、Surface 已销毁、地址格式非法…）。
    // 网络层的失败不会走到这里 —— 那是 `end-file` 事件，见 [handleEndFileWithError]；
    // 但真抛出来时也不该让播放页跟着崩，拦下来转成同一张错误卡片即可。
    //
    // ⚠️⚠️ BaseMPVView.playFile() 只是**把路径写进 filePath 字段就返回**，真正的
    // `loadfile` 在 surfaceCreated 回调里发出（发完即把 filePath 清空）。所以：
    //  - Surface 还没 created（弹窗在首帧 traversal 前就被确认的极端时序）→ 走
    //    playFile，等 surfaceCreated 发；
    //  - Surface 已经 created（移动数据提醒确认后回到页面的常态）→ 那次回调里
    //    filePath 还是 null、走的是设 vo 分支，之后再也没人消费 filePath——必须
    //    在这里直接补发 loadfile，否则永远停在「打开中」连 end-file 都没有。
    //    （1.7.25 移动数据提醒把 playFile 挪到弹窗确认后，就是栽在这里。）
    runCatching {
      if (mpvSurfaceValid()) {
        PlayerLib.command("loadfile", uri)
      } else {
        player.playFile(uri)
      }
    }.onFailure { error ->
      startupWatchJob?.cancel()
      dipLog(
        "start-playback-failed",
        "uri=${uri.take(160)} err=${error.javaClass.simpleName}: ${error.message}",
      )
      viewModel.showPlaybackError(
        "播放内核没能接收这个地址（${error.javaClass.simpleName}）。\n" +
          "可以重试一次；如果反复出现，返回后换一个内核再试。",
      )
    }
  }

  /** SurfaceView 的 surface 当前是否有效（created ~ destroyed 之间）。 */
  private fun mpvSurfaceValid(): Boolean =
    runCatching { binding.player.holder.surface?.isValid == true }.getOrDefault(false)

  /**
   * 起播看门狗：地址交出去之后，[STARTUP_WATCHDOG_MS] 内连 `file-loaded` 都没有 ⇒ 提示。
   *
   * ## 它补的是哪一段空白
   *
   * 反代 / 上游挂掉时，`/Videos/{id}/stream` 可能既不返回数据、也不立刻报错（服务端还在
   * 试着连远端源），mpv 就一直停在「打开中」。界面上只有一个永远转的加载圈，用户既不知道
   * 发生了什么，也没法判断该等还是该退。
   *
   * 这里只做一件事：**到点把原因说出来**，并且复用现有的错误卡片（可重试 / 可返回）。
   * 不 `stop()`、不重发请求、不打断 mpv —— 慢服务端真的要几十秒时，一旦 `file-loaded`
   * 到来，[handleFileLoaded] 会自己把卡片清掉（那时 `playbackFileGeneration` 已经变了，
   * 本协程早就收摊了）。所以它不会把「正在慢慢连」误判成「失败了」并夺走用户的选择。
   *
   * ## 为什么只盯远端地址
   *
   * 本地文件打不开有另一条路（`isLocalFileMissing` 直接 toast 退出）；`127.0.0.1` 是远程
   * ISO 的本地 Range 代理，它慢是设计的一部分，不能算「连不上服务器」。
   */
  private fun startStartupWatchdog(uri: String) {
    startupWatchJob?.cancel()
    startupWatchJob = null
    if (engineKind != EngineKind.MPV) return
    if (!uri.startsWith("http://") && !uri.startsWith("https://")) return
    if (uri.contains("127.0.0.1") || uri.contains("localhost")) return

    val generation = playbackFileGeneration
    startupWatchJob = lifecycleScope.launch {
      delay(STARTUP_WATCHDOG_MS)
      if (isFinishing || isDestroyed) return@launch
      // `FILE_LOADED` 会推进 generation ⇒ 文件已经打开了，这条提示不该出现
      if (playbackFileGeneration != generation) return@launch
      if (viewModel.firstFrameRendered.value) return@launch
      // 已经播完 / 已经由 [handleEndFileWithError] 给出更具体的原因 ⇒ 别覆盖
      if (PlayerLib.getPropertyBoolean("eof-reached") == true) return@launch
      if (viewModel.playbackError.value != null) return@launch

      // 片源是内网地址时把「为什么连不上」当场说出来：移动数据网络路由不到
      // 192.168.x.x 这类地址，用户只会看到无限转圈，不给提示等于让用户猜。
      val lanHint =
        if (MobileDataPlaybackGuard.isLanHost(uri)) {
          "\n" + getString(app.marlboroadvance.mpvex.R.string.mobile_data_warning_lan_hint)
        } else {
          ""
        }
      viewModel.showPlaybackError(
        "等了 ${STARTUP_WATCHDOG_MS / 1000} 秒还没从服务器取到视频数据。\n" +
          "服务器或反代可能不可达；可以继续等，也可以点「重试」重新请求一次。" + lanHint,
      )
    }
  }

  /**
   * 用户点「重试」：地址可能只是临时过期，重新探一次再播。
   *
   * 这是**用户主动触发**的请求，最多 1 次，不会在正常起播路径上反复发生 ——
   * 这正是「既要能判死链、又不能每次都白打 CDN」的折中点。
   *
   * 判定口径与 [EmbyClient.probeStreamUrl] 一致：只有服务端明确拒绝（4xx）才拦，
   * 超时 / DNS 失败 / 连接重置一律照旧播放，本地网络抖一下不该把用户挡在门外。
   */
  private fun retryPlayback(uri: String) {
    // 本地文件 / content:// / 本地 ISO 代理（127.0.0.1）：不需要探测，直接播
    if (!uri.startsWith("http://") && !uri.startsWith("https://")) {
      requestStartPlayback(uri)
      return
    }
    lifecycleScope.launch {
      val probe = withContext(Dispatchers.IO) { EmbyClient.probeStreamUrl(uri) }
      when (probe) {
        // 用探测跟完 302 后的最终地址：省得内核自己再跳一次，也避免「内核不跟 302」
        is StreamProbe.Ok -> requestStartPlayback(probe.finalUrl)
        // 明确不可播：不调 playFile ⇒ mpv 不会去碰死链 ⇒ 不会 native 崩溃，
        // 改成界面上的一张错误卡片（用户能看到原因，而不是整个 App 消失）。
        is StreamProbe.Denied -> viewModel.showPlaybackError(probe.message)
        // 探不出来照样试：走 [requestStartPlayback] 是为了重新挂上起播看门狗 + JNI 兜底
        StreamProbe.Unknown -> requestStartPlayback(uri)
      }
    }
  }

  /**
   * 默认播放内核是 GSY 时，把这次播放整体转交给 [GsyPlayerActivity]。
   *
   * 全项目有十来处「起播放」的入口（文件浏览、播放列表、网络流、播放历史、外部的
   * `content://` VIEW intent…），逐个去改既容易漏又散；在 mpv 播放页这一处兜住，
   * 所有入口就都服从「设置 → GSY 播放器 → 默认播放内核」。
   *
   * 显式指定了内核时不转交：长按反选、以及从 GSY 页切回 mpv 都会带上 [EXTRA_ENGINE]，
   * 那说明调用方已经决定好要用哪一套了。
   *
   * 交接所需的播放队列 / 标题 / 进度 / Emby 上报信息都在 intent extras 里，
   * [Intent] 拷贝构造会原样带过去（key 与 [PlayerHandoff] 完全一致），
   * 所以 GSY 那边拿到的是一个完整的播放会话，而不是一个孤零零的地址。
   *
   * 「带没带播放内容」要先判一下：播放通知点开（[MediaPlaybackService] 里那个只有
   * CLEAR_TOP 的 intent）、以及本页复用时的一些内部 refresh intent 都不带内容，
   * 对它们转交只会把一个正在好好运行的 mpv 会话踢掉。真正的「起播放」入口
   * （文件浏览 / 播放列表 / 网络流 / Emby / 外部 VIEW intent）无一例外都带 URI。
   *
   * @return true 表示已完成转交并收摊，调用方应当直接返回
   */
  private fun redirectToPreferredEngine(): Boolean {
    // 起播前已被判定为死链：这次**没有可播内容**，别转交。
    // GSY 页不认识 `play_error`，转过去只会拿同一条死链再失败一次，
    // 而错误卡片在本页就能显示 —— 让用户看到原因比换个播放器重要。
    if (intent.getStringExtra("play_error") != null) return false

    if (intent.data == null &&
      !intent.hasExtra("playlist") &&
      !intent.hasExtra("playlist_id")
    ) {
      return false
    }

    val requested = intent.getStringExtra(EXTRA_ENGINE)
    val effective =
      if (requested != null) {
        EngineKind.from(requested)
      } else {
        EngineKind.from(playerPreferences.playbackEngine.get())
      }
    if (effective == EngineKind.VLC) {
      runCatching {
        startActivity(
          Intent(intent).apply {
            setClass(this@PlayerActivity, VlcPlayerActivity::class.java)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          },
        )
      }.onFailure { e ->
        Log.e(TAG, "Failed to hand off playback to VlcPlayerActivity", e)
      }
      finish()
      return true
    }
    if (effective != EngineKind.GSY) return false

    runCatching {
      startActivity(
        Intent(intent).apply {
          setClass(this@PlayerActivity, GsyPlayerActivity::class.java)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        },
      )
    }.onFailure { e ->
      Log.e(TAG, "Failed to hand off playback to GsyPlayerActivity", e)
    }
    finish()
    return true
  }

  override fun attachBaseContext(newBase: Context?) {
    if (newBase == null) {
      super.attachBaseContext(null)
      return
    }

    val originalConfiguration = newBase.resources.configuration
    val contextToUse =
      if (originalConfiguration.fontScale == 1f) {
        newBase
      } else {
        val updatedConfiguration = Configuration(originalConfiguration).apply { fontScale = 1f }
        val configurationContext = newBase.createConfigurationContext(updatedConfiguration)
        val configurationDisplayMetrics = configurationContext.resources.displayMetrics
        @Suppress("DEPRECATION")
        configurationDisplayMetrics.scaledDensity = updatedConfiguration.fontScale * configurationDisplayMetrics.density
        configurationContext
      }

    super.attachBaseContext(contextToUse)
  }

  /**
   * 挂上 Emby 进度上报（可重复调用）。
   *
   * ## 为什么要抽成方法（v228）
   *
   * 本页是 `singleTask`：**播放器已经在跑**时，再从详情页 / 首页起播走的是
   * [onNewIntent] 而不是 `onCreate`。原来只在 `onCreate` 里挂观察者，于是复用页面
   * 换片时上报器还认着上一场的 `itemIds` / `playSessionId`：
   * 轮询发现「当前条目」变了，会把它当成**切集**，给新条目发一条 `PositionTicks = 0`
   * 的 Start —— 哪怕这次其实是续播到 30 分钟的那一条。紧接着退出，Stopped 就按 0 结账。
   *
   * ## 为什么先 stop 再 add
   *
   * `lifecycle.removeObserver` **不会**派发 `onDestroy`，所以上一场必须显式 [stop] 结算，
   * 否则服务端会一直挂着一条「正在播放」。stop 之后再 add，{onCreate} 会带**新令牌**
   * 重新 `start(source)`，旧令牌的收尾请求一律被拒。
   */
  private fun stopOldEmbyReporter() {
    embyReporterObserver?.let { oldObserver ->
      lifecycle.removeObserver(oldObserver)
      // ⚠️ 必须带旧令牌：无参 stop 会把当前全局会话无条件清掉/结算，
      // 若此时新会话已建立，旧 observe 的收尾会错算到新条目上。
      val oldToken = embyReporterToken
      if (oldToken != null) {
        app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.stop(oldToken)
      } else {
        app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.stop()
      }
    }
    embyReporterObserver = null
    embyReporterToken = null
  }

  private fun startEmbyReporting(source: Intent) {
    runCatching {
      stopOldEmbyReporter()

      // ⭐ 上报器必须知道「现在播的是队列里的第几条」：开了「预解析直链（302）」之后
      //    mpv 的 path 是网盘 CDN 的地址，里面没有 `/Videos/{id}/stream` 可反查，
      //    只靠路径会把它一直认成起播那一条 —— 连播时既不报上一集 Stopped、也不报
      //    新一集 Start，后面几集的进度全被写到第一条的 itemId 上。
      //
      // ⚠️⚠️ 但**不能**直接调 currentEmbyItemId()：它第一步是从 **IO 线程**读 mpv 的
      //    `path` 属性，而轮询恰好会在「切下一集」那一瞬读它 —— 那一刻 mpv 正在
      //    重建 core。native 层在这种时刻被跨线程读属性是可能 SIGSEGV 的，而 native
      //    崩溃**不走** UncaughtExceptionHandler：没有崩溃页、没有 last_crash.txt、
      //    手机侧 logcat 也抓不到，表现就是「偶发闪退、复现不了」。
      //
      // 所以先取**平行数组**（`playlistItemIds` 与 `playlist` 同序，且在换位 / 删除时
      // 同步维护，所以按下标取是准的，与 302 / 本地代理无关），只有它拿不到时才退回
      // 路径反查 —— 那条路只在非 Emby 播放时会被用到，而那时 `start()` 根本没接管上报，
      // provider 不会被调用。
      app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.idProvider = {
        // ⭐ 新文件尚未 FILE_LOADED 时，idProvider 必须优先用本次请求的 pending itemId，
        // 不能先读 currentEmbyItemId()（它会读旧 mpv path，把上一场 STRM 视频认成当前条目）。
        if (awaitingFileLoadForPendingEmby) {
          pendingEmbyItemId?.takeIf { it.isNotBlank() }
        } else {
          playlistItemIds.getOrNull(playlistIndex)?.takeIf { it.isNotBlank() }
            ?: pendingEmbyItemId?.takeIf { it.isNotBlank() }
            ?: currentEmbyItemId()
        }
      }
      // 队列下标：多版本连播时队列里**多个项共用同一个 ItemId**，只凭 ItemId 无法判断
      // 「现在是同片的第几个版本」—— 上报器据此取到正确的那一项（版本 Id 也按下标取）。
      app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.queueIndexProvider = {
        playlistIndex
      }

      val observer =
        app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter
          .EmbyPlaybackLifecycleObserver(source)
      embyReporterObserver = observer
      embyReporterToken = observer.playbackToken
      lifecycle.addObserver(observer)
    }
  }

  private fun setupBackPressHandler() {
    onBackPressedDispatcher.addCallback(
      this,
      object : OnBackPressedCallback(true) {
        @RequiresApi(Build.VERSION_CODES.P)
        override fun handleOnBackPressed() {
          handleBackPress()
        }
      },
    )
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun handleBackPress() {
    // Dismiss overlays first
    if (viewModel.sheetShown.value != Sheets.None) {
      viewModel.sheetShown.update { Sheets.None }
      viewModel.showControls()
      return
    }

    if (viewModel.panelShown.value != Panels.None) {
      viewModel.panelShown.update { Panels.None }
      viewModel.showControls()
      return
    }

    // Check if auto PIP is enabled - enter PIP mode instead of finishing
    if (playerPreferences.autoPiPOnNavigation.get() && isReady) {
      // 返回键的语义是「退出播放页、回上一页」，所以这里**不打**自动回桌面的标记：
      // 结果是进小窗 + 回到媒体详情页，小窗在详情页上继续播。
      // 只有画中画键（用户明确要「去做别的」）才接管前台。
      pipHelper.enterPipMode()
      return
    }

    // ── 系统返回二次确认（防误触退出）─────────────────────────────
    // 只拦「真的要退出播放器」这一步。上面几层已经各自 return：
    //   · 抽屉 / 面板打开 ⇒ 第一次返回只是关浮层；
    //   · 自动画中画打开 ⇒ 第一次返回只是收进小窗。
    // 这两种都**不消耗**确认次数，用户不会因为「关了个面板」就丢掉一次退出机会。
    //
    // ⚠️ 页面内左上角返回按钮走 `PlayerControls.onBackPress`，不经过系统返回分发器，
    //    所以它仍然是一次点击直接退出 —— 本功能只改系统返回。
    // ⚠️ 系统手势返回与三键导航的返回键在 `OnBackPressedDispatcher` 这一层是同一个事件，
    //    平台不暴露来源，因此两者都走本逻辑（不靠触摸坐标猜，避免误判）。
    if (playerPreferences.doubleBackToExit.get()) {
      val now = SystemClock.elapsedRealtime()
      val windowMs = playerPreferences.doubleBackExitWindowMs.get().coerceIn(800, 6000)
      val isSecondPress = lastBackAttemptAtMs != 0L && now - lastBackAttemptAtMs <= windowMs
      if (!isSecondPress) {
        lastBackAttemptAtMs = now
        // 触觉提示先于 Toast：Toast 从排队到上屏有几十毫秒，震动是即时反馈，
        // 用户「按下去就知道被拦住了」，不会以为点击丢了又补一次。
        // 强度由 [PlayerHaptics] 自己定（可控振幅），比系统长按反馈更实；
        // 关掉「震动反馈」或系统触摸振动时不震，只留文字提示。
        PlayerHaptics.warn(
          host = window.decorView,
          enabled = playerPreferences.hapticFeedbackEnabled.get(),
        )
        viewModel.showToast(getString(app.marlboroadvance.mpvex.R.string.player_back_press_again_to_exit))
        return
      }
      // 第二次落在窗口内 ⇒ 放行，并把状态清干净，避免下次进播放页还带着上次的时间戳。
      lastBackAttemptAtMs = 0L
    }

    isUserFinishing = true
    finish()
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun setupPlayerControls() {
    binding.controls.setContent {
      MpvexTheme {
        val hdrFormat by hdrFormatDetector.format.collectAsState()
        Box(modifier = Modifier.fillMaxSize()) {
          PlayerControls(
            viewModel = viewModel,
            onBackPress = {
              isUserFinishing = true
              finish()
            },
            modifier = Modifier,
            hdrFormat = hdrFormat,
          )
          // ── 「出画面前」的加载层 ────────────────────────────────
          // 从进入播放器到首帧真正上屏（MPV_EVENT_PLAYBACK_RESTART）之间，
          // 视频 Surface 是**纯黑**的 —— 原来这里什么都没有，只有一片黑。
          // ⚠️ 关键：它**必须挂在 PlayerControls 之外**。
          //   `PlayerControls` 内部的缓冲转圈被包在
          //   `AnimatedVisibility(visible = controlsShown)` 里（PlayerControls.kt:845），
          //   而 `controlsShown` 的**初值就是 false**（PlayerViewModel.kt:224）
          //   ⇒ 首帧前控件是收着的，那个转圈根本不显示。
          //   放在这里才不受控件显隐影响。
          // 复用播放器的「显示缓冲转圈」开关（`show_loading_circle`）：
          // 语义一致（都是「正在等画面」），而且设置页已经有这一项，不新增开关。
          PlayerFirstFrameLoading(
            viewModel = viewModel,
            modifier = Modifier.align(Alignment.Center),
          )

          // 下一集「悬停卡」（片尾前约 30 秒出现，无倒计时）：比倒计时胶囊(136)更高一截，
          // 两者可能同时出现 —— 悬停卡在上、倒计时胶囊在下，各自都能点到。
          NextUpCard(
            viewModel = viewModel,
            onPlayNow = {
              autoplayCancelled = false
              cancelAutoplayCountdown()
              playNext()
            },
            onDismiss = {
              // 收起 = 「本集别再提示了」：本集内不再弹出，本集播完仍按原逻辑自动连播，
              // 与倒计时胶囊上的 ×（那是取消连播）语义**不同**，别合并。
              // ⚠️ 只把 visible 置 false 没用：盯梢每 500ms 复算窗口会重新推开，
              //    必须打上 nextUpDismissed 让它彻底不再弹出（下一集开播时清零）。
              nextUpDismissed = true
              viewModel.nextUpVisible.value = false
              viewModel.nextUpTitle.value = null
            },
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(end = 16.dp, bottom = 176.dp),
          )
          // 下一集连播倒计时：贴在底部、抬高一截避开控制栏。
          // 只有倒计时 > 0 时卡片才出现（AnimatedVisibility 内部判断）。
          AutoplayCountdownCard(
            viewModel = viewModel,
            onPlayNow = {
              // 点卡片 = 立刻切下一集（不等片尾放完）
              autoplayCancelled = false
              cancelAutoplayCountdown()
              playNext()
            },
            onCancel = {
              // 取消 = 本集播完停在最后一帧，不再自动连播
              autoplayCancelled = true
              cancelAutoplayCountdown()
            },
            // 右下角，抬高到控制条按钮簇上方：84dp 时正好压在右下控件上，
            // 太高又飘到画面中央 —— 136dp 刚好越过「seekbar + 按钮簇」的总高度
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(end = 16.dp, bottom = 136.dp),
          )
          // 左下角悬浮的上一条/下一条：常驻显示（不随控件显隐）。
          // bottom=120dp：比倒计时卡片(136)更低、更贴角，但压在底部控件条(含 seekbar +
          // 按钮簇，顶部约在距底 108dp)上方，控件显示时也不遮挡。
          FloatingPlaylistSwitcher(
            viewModel = viewModel,
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(
                start = 14.dp,
                bottom = if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) 92.dp else 120.dp,
              ),
          )
          // ── 控件收起时，贴着屏幕底边的迷你进度线 ──
          // 与左下角那组悬浮按钮同属「控件收起后的常驻层」，但**不依赖队列**：
          // 单文件播放时按钮不显示，而那时最需要看到进度。显隐条件与「不消费触摸」
          // 的做法都写在 [PlayerMiniProgressLine] 里。
          //
          // ⚠️ 必须声明在这里（控件之后）：Compose 的兄弟节点后画的在上，
          //    弹窗 / 面板会盖住底边，而它在 `sheet == None` 时本来就不显示，
          //    所以不会出现「进度线压在弹窗上」。
          PlayerMiniProgressLine(
            viewModel = viewModel,
            modifier = Modifier.align(Alignment.BottomCenter),
          )
          // 「跳过片头 / 跳过片尾」小胶囊（b2+a1 手动模式）：右下角，
          // 刻意比连播倒计时卡(136)再高一截 —— 片尾区间里两者可能同时可见
          // （兜底片尾默认 90s，倒计时默认只有几秒），叠在一起会互相盖住。
          SkipSegmentChip(
            viewModel = viewModel,
            onSkip = {
              when (viewModel.skipSegmentLabel.value) {
                "跳过片头" -> introRangeMs?.let { range ->
                  runCatching { PlayerLib.command("seek", (range.second / 1000.0).toString(), "absolute") }
                }
                "跳过片尾" -> {
                  val duration = PlayerLib.getPropertyDouble("duration")
                  if (duration != null && duration > 0) {
                    runCatching { PlayerLib.command("seek", (duration - 0.2).toString(), "absolute") }
                  }
                }
              }
              viewModel.skipSegmentLabel.value = null
            },
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(end = 16.dp, bottom = 184.dp),
          )
          // ── 播放失败卡片（声明在最后 = 最上层）──
          // 服务端明确拒绝（401 / 403 / 404）时，由 Emby 侧预解析经
          // `play_error` extra 写入，或「重试」时由 [retryPlayback] 写入 ——
          // 替代原来的「native 崩溃、整个 App 消失」。必须排在所有浮层之后，
          // 否则会被悬停卡 / 倒计时胶囊盖住，用户点不到「重试」。
          PlaybackErrorCard(
            viewModel = viewModel,
            onBack = {
              isUserFinishing = true
              finish()
            },
            onRetry = {
              // 重试 = 清掉错误、重新探测一次（地址可能只是临时过期，重取就好了）
              viewModel.clearPlaybackError()
              getPlayableUri(intent)?.let { uri -> retryPlayback(uri) }
            },
            modifier = Modifier.align(Alignment.Center),
          )
          // ── 移动数据提醒（Compose 三按钮弹窗，声明在最后 = 最上层）──
          // 状态驱动：mobileDataPrompt 非空才弹；确认 / 取消的语义在各入口的闭包里。
          MobileDataWarningDialog(
            prompt = mobileDataPrompt,
            onDismiss = { mobileDataPrompt = null },
            onNeverAsk = {
              runCatching { playerPreferences.warnOnMobileData.set(false) }
            },
          )
          // 弹幕层**不在这里**了（V118）：它已挪到 `binding.danmaku` 这一独立图层，
          // 声明在 controls **之前**（= 画在它下面、触摸也让给它）。
          // 原因见 [mountDanmakuLayer]。
        }
      }
    }
  }

  /**
   * 把弹幕叠层挂到**它自己的 ComposeView**（`binding.danmaku`）上。
   *
   * ⚠️ V118：这是「点屏幕唤不出控制栏」的根因修复，别再挪回控件那棵 Compose 树里。
   *
   * 之前弹幕叠层是 `binding.controls` 那棵 Compose 树里**最靠后（= 最上层）的全屏
   * `AndroidView`**。Compose 的命中测试里，兄弟节点按 z 序**上面那个先收事件**；
   * 而 `AndroidView` 必挂 `pointerInteropFilter` —— 它会把 ACTION_DOWN 先交给
   * 宿主 View 问一句「你要不要」，一旦那句返回 true，整串手势就被它独占
   * （`suppressMovementConsumption`），排在它后面的 `GestureHandler` 一条都收不到
   * ⇒ 单击永远走不到「显/隐控件」那条分支。
   * 与用户反馈的现象完全对得上：**弹幕还没渲染出来时点屏幕正常，弹幕一出来就点不动了**
   * （弹幕层进入组合的那一刻，DOWN 就被它先截走）。
   *
   * 修法是**改分层，不靠事件传递的运气**：弹幕层变成独立的 View 层，且在 XML 里
   * 声明在 `controls` **之前** ⇒ 在原生 View 体系的 z 序里它**在控件下面**。
   * 于是触摸一定先给上层的 `controls`，手势照常工作；弹幕层只是拿漏下来的那部分，
   * 而它本来就不需要触摸（我们没设 `OnDanmakuClickListener`，弹幕点击功能从没开过）。
   *
   * 顺带把叠放顺序也修正成注释里一直写的那样：**弹幕在画面之上、控制条之下**。
   *
   * 与 GSY 播放页一致 —— 那边弹幕层同样是独立 ComposeView，点击正常。
   */
  private fun mountDanmakuLayer() {
    binding.danmaku.setViewCompositionStrategy(
      androidx.compose.ui.platform.ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
    )
    binding.danmaku.setContent {
      MpvexTheme { DanmakuOverlayContent() }
    }
  }

  /**
   * 弹幕叠层本体（跑在 [mountDanmakuLayer] 那棵独立 Compose 树上）。
   *
   * 与 GSY 页的差异只在**进度与播放态的来源**：那边没有属性流，在叠层里自己轮询。
   *
   * 开关关着 / 没有弹幕数据时整块不渲染：连 DanmakuView 都不建，也就没有绘制线程。
   */
  @Composable
  private fun DanmakuOverlayContent() {
    val state = danmakuState ?: return
    // ⚠️ 这里必须用 **Compose 自带的 `collectAsState()`**（无参、返回非空 `State<T>`），
    //   **不是** `PlayerViewModel.kt` 里那个同名的自定义扩展 —— 后者签名是
    //   `Flow<T>.collectAsState(scope, initial)`，要求显式传 scope 且返回 `T?`，
    //   用它会一路报「No value passed for parameter 'scope'」+ 一串可空类型错误。
    //   同名不同签名是这类批量报错的根源，看到「No value for scope」先查这里。
    val dmComments by state.comments.collectAsState(emptyList())
    val dmKey by state.episodeKey.collectAsState("")
    val dmPrefs by state.renderParams.collectAsState(DanmakuRenderParams())
    val dmPos by viewModel.precisePosition.collectAsState(0f)
    val dmPaused by PlayerLib.propBoolean["pause"].collectAsState()
    if (dmPrefs.enabled && dmComments.isNotEmpty()) {
      DanmakuOverlay(
        episodeKey = dmKey,
        positionSec = dmPos,
        playing = dmPaused != true,
        comments = dmComments,
        alphaPercent = dmPrefs.alphaPercent,
        fontScale = dmPrefs.fontScale,
        speedScale = dmPrefs.speedScale,
        areaRatio = dmPrefs.areaRatio,
        maxOnScreen = dmPrefs.maxOnScreen,
        preventOverlapping = dmPrefs.preventOverlapping,
        // 竖屏下 mpv 窗口铺满、画面居中一条，弹幕层要跟着画面走，
        // 否则 retainer 从窗口顶部 packing ⇒ 全挤在画面上方的黑边里。
        videoAspectProvider = { player.getVideoOutAspect()?.toFloat() },
        modifier = Modifier.fillMaxSize(),
      )
    }
  }

  /**
   * Initializes the Picture-in-Picture helper.
   */
  private fun setupPipHelper() {
    pipHelper = MPVPipHelper(activity = this, mpvView = player)
  }

  private fun setupAudio() {
    val channels = audioPreferences.audioChannels.get()
    runCatching {
      // 非「反向立体声」的声道档位走 audio-channels 属性；
      // 反向立体声（pan）与夜间模式（dynaudnorm）都属于 af 链，统一由 AudioFilters 组装后写入，
      // 否则两者会各自 setPropertyString("af", ...) 而互相覆盖。
      if (channels.property != "af") {
        PlayerLib.setPropertyString(channels.property, channels.value)
      }
      app.marlboroadvance.mpvex.ui.player.engine.AudioFilters.applyAf(audioPreferences, channels)
    }.onFailure { e ->
      Log.e(TAG, "Error applying audio settings: $channels", e)
    }

    if (!serviceBound) {
      audioFocus.create()
    }
  }

  /**
   * @return true if audio focus was granted immediately, false otherwise
   */
  override fun requestAudioFocus(): Boolean = audioFocus.requestAudioFocus()

  override fun onUserLeaveHint() {
    super.onUserLeaveHint()
    // Enter PIP mode when user presses home button if auto PIP is enabled
    if (playerPreferences.autoPiPOnNavigation.get() && isReady && !isFinishing) {
      pipHelper.enterPipMode()
    }
    // 画面遮挡：这是最早能拿到的「用户要走了」信号，早于 onPause。
    // 视频画面在 SurfaceView 的独立图层里，走的窗口标志不影响本机显示，小窗照常。
    AppBackgroundBlurController.onUserLeaveHint(this)
  }

  @RequiresApi(Build.VERSION_CODES.P)
  override fun onDestroy() {
    Log.d(TAG, "PlayerActivity onDestroy")

    // HDR 识别：先移除 mpv 属性 / 事件监听并清空徽标状态，避免内核销毁后仍有回调。
    hdrFormatDetector.detach()

    // 兜底：有的 ROM 关掉小窗时直接把活动销毁，既不给「退出小窗」回调的终态时间，
    // 也可能跳过后台播放那条判断（手动后台播放标记为真时 `stopService` 本来就不执行）。
    // 只要「进过小窗 + 现在不在小窗态」，就说明小窗是被关掉的，清理必须在拆 mpv 之前做完 ——
    // `stop` 之后 `time-pos` 读不到，续播位置就存不下来了。
    if (pipEntered && !isInPictureInPictureMode) {
      pipExitPending = true
      settlePipExit("onDestroy")
    }

    // 播放页退出：把 Window 从 HDR 色彩模式复位，别把系统亮度留在 HDR 区间。
    // 普通 SDR 播放不碰 Window（reset 内部判过 appliedHdr）。
    PlaybackColorPolicy.reset(this)

    // 页面都没了就别再倒计时切集了
    cancelAutoplayCountdown()

    // 片头片尾盯梢一起停（不取消的话切到后台它还每隔 0.5 秒读一次 mpv 属性）
    cancelSkipSegmentWatcher()

    // 定时关闭 / 耳机监听：只解绑「暂停入口」和本页的收集协程，**绝不取消定时** ——
    // 进后台播放时页面销毁、内核还活着，定时必须继续走（解绑后自动退回 mpv 属性）。
    sleepTimerEventsJob?.cancel()
    sleepTimerEventsJob = null
    sleepTimer.detach(sleepTimerBinding)
    audioRouteWatcher.setPauseAction(null)
    audioRouteWatcher.release()

    // 弹幕：取消在途的匹配请求（绘制线程由 DanmakuOverlay 的 DisposableEffect 负责 release）。
    danmakuState?.dispose()
    danmakuState = null

    runCatching {
      // OPTIMIZATION: Prevent any further UI updates or callbacks
      isReady = false

      // Only stop the service if we're not doing manual background playback
      if ((isUserFinishing || isFinishing) && !isManualBackgroundPlayback) {
        if (serviceBound) {
          runCatching { unbindService(serviceConnection) }
          serviceBound = false
        }
        stopService(Intent(this, MediaPlaybackService::class.java))
        mediaPlaybackService = null
      }

      // 存档协程正在读 mpv 属性并写 Room。原先这里 `runBlocking { job.join() }`
      // **无限等它在主线程跑完** —— 那是 ANR 级的卡顿（Room 首次建表 + WAL fsync
      // 可以到几百毫秒），而它要防的竞态其实有更省的办法：
      // 竞态的本质是「destroy() 之后 job 还去读 mpv 属性」。所以只要**先冻结 mpv**
      // （下面 cleanupMPV 里的 `player.isExiting = true` + `removeObserver`），
      // job 读到的是什么就已经不重要了 —— 它写的要么是完整快照，要么是半截快照，
      // 两种都不会让程序崩。
      // 真正需要保证的是「别丢进度」，而那个由 onPause 的 `isSync` 分支负责
      // （退出时那次是同步写的，见 saveVideoPlaybackState）。这里的 job 是
      // onPause 之后的**异步补写**，它和 onPause 那次写的是同一份数据，
      // 晚一点到账不会丢，只是时序上晚一点。
      // 所以这里仍然等一下，但**必须有上限**：万一它真的卡住（磁盘满 / 数据库锁），
      // 也不能让用户看着「退出应用」卡死在那儿。
      savePlaybackStateJob?.let { job ->
        if (job.isActive) {
          Log.d(TAG, "Waiting for pending playback state save (max ${SAVE_JOIN_BUDGET_MS}ms)...")
          runCatching {
            kotlinx.coroutines.runBlocking {
              withTimeoutOrNull(SAVE_JOIN_BUDGET_MS) { job.join() }
            }
          }.onFailure { Log.w(TAG, "Join playback state job failed", it) }
          if (job.isActive) {
            Log.w(TAG, "Playback state save still running after budget; releasing MPV anyway")
            // 不 join 了：让这个协程随 Activity 一起结束。
            // 它后续读 mpv 会拿到 null（内核已销毁），runCatching 会吞掉。
            job.cancel()
          }
        }
      }

      cleanupMPV()
      cleanupAudio()
      // PiP receiver 被 activity 强引用；「PiP 中划掉应用」这条路不会走
      // onPictureInPictureModeChanged(false)，所以必须在这里显式反注册（清单 #20）
      // `pipHelper` 是 `lateinit var`（非可空），所以判「有没有初始化过」而不是判 null ——
      // 转交 GSY / 文件已不存在这两种提前 return 的路径上它压根没被赋值，
      // 直接 `pipHelper.release()` 会抛 UninitializedPropertyAccessException。
      if (::pipHelper.isInitialized) {
        pipHelper.release()
      }
      cleanupReceivers()
      releaseMediaSession()
    }.onFailure { e ->
      Log.e(TAG, "Error during onDestroy", e)
    }

    // 「不喜欢」的当前条目是进程级单例，退出播放页要复位 ——
    // 否则下次进来会先闪一下上一条视频的标记状态。
    DislikePlayerActions.clear()

    // 退出播放页后同步桌面小组件：续播位置刚刚变了，「继续观看」应当立刻反映出来，
    // 不能等系统那 30 分钟一次的更新周期。没装小组件时这里一条广播都不发。
    // 只在真的退出时刷（转屏这类重建 isFinishing 是 false，不必刷）。
    if (isFinishing) {
      runCatching { EmbyContinueWatchingWidget.refresh(this) }
    }

    super.onDestroy()
  }

  /**
   * 释放 mpv 内核（清单 #20）。
   *
   * ## 这里原先有两个 bug，都已修掉
   *
   * 1. **`command("quit")` 从未发出**（功能性 bug，可能原生崩溃）：
   *    原来的判断写的是 `if (isReady)`，而 `onDestroy` 开头已经把 `isReady = false`
   *    了 —— 于是 `quit` 与后面的等待整段都是**死代码**，直接从 `removeObserver`
   *    跳到 `destroy()`。而硬解的 UI 线程此时可能正在访问被销毁的互斥量/队列。
   *    现在改用 [mpvInitialized] 判断：它表示「内核有没有初始化过」，
   *    不受 `onDestroy` 里那行 `isReady = false` 影响，语义也对。
   *
   * 2. **主线程 `Thread.sleep(100)`**：
   *    每次退出播放页硬卡 100ms，而且「等固定时长」本身就不可靠（慢机器不够）。
   *    现在改成轮询 [PlayerLib.isIdleActive] 到真正空闲为止，且**有上限**，
   *    最坏情况才退化成原来的固定等待，不会无限卡住。
   *
   * ## 为什么这个等待不能搬到协程里
   *
   * `destroy()` 必须在等待完成**之后**同步调用（它是 native 的、不可挂起的）。
   * 把等待挪到后台再回来调用 `destroy()` 会留下一个「内核还活着但没人管」的窗口，
   * 反而更容易崩。所以这里保持同步 —— 区别是**从「盲等 100ms」变成「最多等 100ms，通常几毫秒就返回」**。
   */
  private fun cleanupMPV() {
    if (!mpvInitialized) return

    player.isExiting = true

    // Stop media notification service when activity is destroyed
    endBackgroundPlayback()

    // Don't cleanup MPV if we're doing manual background playback
    if (!isFinishing || isManualBackgroundPlayback) return

    // 画面旋转的 vf 滤镜随内核一起销毁，但 ViewModel 的内存状态不会 ——
    // 后台播放 / 重新绑定窗口时会复用同一个 ViewModel，只清内核会出现
    // 「按钮显示转了 90°，画面却是正的」。这里把两边一起归零。
    //
    // ⚠️ 必须放在上面那句 `return` **之后**：进后台播放时内核不销毁，
    // 这时清状态就会把用户正在听的片子的画面旋转也一并抹掉。
    viewModel.resetScreenRotation()

    runCatching {
      PlayerLib.removeObserver(playerObserver)

      // 暂停可以真正降低活跃度，让 mpv 更快进入 idle
      PlayerLib.setPropertyBoolean("pause", true)
      // quit 是**异步**命令：投进队列就返回，此刻内部线程还在跑
      PlayerLib.command("quit")

      // 等 mpv 真正空闲，而不是盲等固定时长
      awaitMpvIdle()

      // ⚠️ 关闸必须在 destroy() **之前**（清单 #26）：
      // destroy() 一执行句柄就失效，而后面 `cleanupAudio` / `releaseMediaSession`
      // 以及 `onDestroy` 余下代码里仍有零散的属性访问（如音量、播放状态回写）。
      // 门禁关上后那些调用会被静默挡掉；不关就是打在已释放的句柄上 —— native 崩溃。
      PlayerLib.markCoreGone()

      PlayerLib.destroy()
      mpvInitialized = false
    }.onFailure { e ->
      Log.e(TAG, "Error cleaning up MPV", e)
    }
  }

  /**
   * 等 mpv 进入空闲状态，带时间上限。
   *
   * 上限取 100ms：与原先的 `Thread.sleep(100)` 同量级，所以**最坏情况不比以前更差**，
   * 而典型情况（quit 很快被处理）只等几毫秒。轮询间隔 5ms —— 再密也不会更准，
   * 因为 mpv 处理命令的粒度远大于 5ms。
   *
   * 不用 `Thread.sleep` 而用 `SystemClock.sleep`：显式表达「我就是要阻塞在这里」，
   * 避免以后有人 review 时以为这里挂错了线程。
   */
  private fun awaitMpvIdle() {
    val deadline = SystemClock.uptimeMillis() + MPV_IDLE_WAIT_BUDGET_MS
    while (SystemClock.uptimeMillis() < deadline) {
      if (PlayerLib.isIdleActive()) return
      SystemClock.sleep(MPV_IDLE_POLL_INTERVAL_MS)
    }
    Log.w(TAG, "MPV did not go idle within ${MPV_IDLE_WAIT_BUDGET_MS}ms; destroying anyway")
  }

  override fun abandonAudioFocus() {
    audioFocus.abandon()
  }

  /**
   * 画面旋转 90° 后回调：**什么都不做**。
   *
   * ## 为什么刻意不改屏幕方向
   *
   * 「画面旋转」修的是**内容方向**（拍摄时手机拿反了 / 横竖颠倒），
   * 「屏幕方向」是**设备姿态**。两件事混在一起会互相抵消：
   * 竖屏 + 横版片 + 转 90°，如果连屏幕也翻成横屏，用户看到的仍是
   * 「横屏全屏的正常画面」—— 视觉上等于**没转**，用户会以为功能没生效。
   *
   * 正确表现是：竖屏不动，画面变成竖条居中、左右留黑边 —— 用户一眼看出
   * 「内容被我掰正了」。
   *
   * 另外 `setOrientation()` 只在「按视频方向」模式下有副作用（内部会把
   * `videoParamsOrientationHandled` 置真，冻结后续切集的方向变化），
   * 在旋转路径上碰它就是白引入一类「转完之后切换集方向不再跟随」的边角问题。
   * 既然没有一处需要它，这里就留空。
   */
  override fun onVideoRotationChanged() {
    // no-op：见上方说明，屏幕方向不随画面旋转变化。
  }

  private fun cleanupAudio() {
    abandonAudioFocus()
  }

  private fun cleanupReceivers() {
    audioFocus.unregisterNoisyReceiver()
  }

  @RequiresApi(Build.VERSION_CODES.P)
  override fun onPause() {
    runCatching {
      // ⚠️⚠️ 必须是本方法**第一件事**：下面 `isFinishing` 分支里的 `PlayerLib.command("stop")`
      //    会把文件从 mpv 卸掉，之后 `time-pos` 直接不可读（JNI 返回 null）。
      //    而 Emby 的退出结算挂在 `onStop`（生命周期观察者）—— 那时已经晚了，
      //    只能退回「上一次 10 秒轮询」的位置。「拖完进度条马上返回」时那个值还是
      //    拖动前的旧位置，用户看到的进度就会往回跳甚至变 0（v256）。
      app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.snapshotExitPosition()

      val isInPip = isInPictureInPictureMode
      val shouldPause = (!audioPreferences.automaticBackgroundPlayback.get() && !isManualBackgroundPlayback) || 
                        (isUserFinishing && !isManualBackgroundPlayback)

      // Save playback state before stopping MPV or finishing
      // When finishing, do it synchronously so database is updated before MainActivity resumes
      if (!isInPip || isFinishing || isUserFinishing) {
        saveVideoPlaybackState(fileName, isSync = isFinishing || isUserFinishing)
      }

      // OPTIMIZATION: Stop playback immediately if finishing to reduce cleanup overhead
      if (isFinishing && !isManualBackgroundPlayback) {
        viewModel.pause()
        // Tell MPV to stop processing to reduce busywork during cleanup
        PlayerLib.command("stop")
      } else if (!isInPip && shouldPause) {
        // 这里原本还往 wasPlayingBeforePause 记一笔「暂停前在不在播」，但那个字段
        // 在音频焦点逻辑搬进 PlayerAudioFocus（改用 isPaused 实时回调）后就没有
        // 任何读取点了，属于拆分残留，已删。
        viewModel.pause()
      }

      // Restore UI immediately when user is finishing for instant feedback
      if (isUserFinishing && !isInPip && !isManualBackgroundPlayback) {
        restoreSystemUI()
      }
    }.onFailure { e ->
      Log.e(TAG, "Error during onPause", e)
    }

    super.onPause()
  }

  @RequiresApi(Build.VERSION_CODES.P)
  override fun finish() {
    runCatching {
      // Don't restore UI during normal finish to prevent flickering
      // System will handle UI restoration automatically
      isReady = false
      
      // Clean up service when finishing
      if (serviceBound || mediaPlaybackService != null) {
        endBackgroundPlayback()
      }
      
      setReturnIntent()
    }.onFailure { e ->
      Log.e(TAG, "Error during finish", e)
    }

    super.finish()
  }

  // finishAndRemoveTask() was added in API 21, but since our minSdk is 26, it's always available
  override fun finishAndRemoveTask() {
    runCatching {
      // Don't restore UI during normal finish to prevent flickering
      // System will handle UI restoration automatically
      isReady = false
      isUserFinishing = true
      
      // Clean up service when finishing
      if (serviceBound || mediaPlaybackService != null) {
        endBackgroundPlayback()
      }
      
      setReturnIntent()
    }.onFailure { e ->
      Log.e(TAG, "Error during finishAndRemoveTask", e)
    }

    super.finishAndRemoveTask()
  }

  override fun onStop() {
    runCatching {
      // 小窗被「叉」掉：画面没了、活动也没回到前台，但多数 ROM 只走到 onStop（不 finish），
      // 于是前台账单里还留着一个能继续播的会话。这里只**触发终态判定**，不在回调里直接下结论
      // —— 关闭小窗的过渡里有的 ROM 还会给一次瞬时 onResume，按「有没有 onResume」判断会误判。
      if (pipEntered && !isInPictureInPictureMode) {
        pipExitPending = true
        settlePipExit("onStop")
      }

      pipHelper.onStop()
      if (!isFinishing && !isUserFinishing) {
        saveVideoPlaybackState(fileName)
      }

      audioFocus.unregisterNoisyReceiver()

      // Handle background playback based on preferences
      val shouldAllowBackgroundPlayback = isManualBackgroundPlayback || 
                                          audioPreferences.automaticBackgroundPlayback.get()
      
      // Pause playback if background playback is not enabled and user is finishing
      if (!shouldAllowBackgroundPlayback && (isUserFinishing || isFinishing)) {
        viewModel.pause()
      }
    }.onFailure { e ->
      Log.e(TAG, "Error during onStop", e)
    }

    super.onStop()
  }

  @RequiresApi(Build.VERSION_CODES.P)
  override fun onStart() {
    super.onStart()

    runCatching {
      setupWindowFlags()
      setupSystemUI()

      audioFocus.registerNoisyReceiver()

      // 交接单（从 GSY 切回来 / 重建）带来的亮度：那是**用户此刻眼睛看到的值**，
      // 优先级高于记忆 —— 记忆里可能还没有这部片（用户从没在这边调过）。
      if (handoffBrightness != null) {
        viewModel.changeBrightnessTo(handoffBrightness!!)
        handoffBrightness = null
      } else if (playerPreferences.rememberBrightness.get() ||
        playerPreferences.rememberSeriesBrightness.get()
      ) {
        // 按剧优先于全局默认（见 PlayerPreferences.brightnessFor）：
        // 上次把这部片调暗了，这次开播第一帧就该是暗的，不能先套全局值闪一下。
        // ⚠️ 不写「两份都开时取按剧的」以外的分支 —— 由 brightnessFor 统一裁决。
        val brightness = playerPreferences.brightnessFor(currentSeriesKey())
        if (brightness != BRIGHTNESS_NOT_SET) {
          viewModel.changeBrightnessTo(brightness)
        }
      }
      
      // Reset manual background playback flag when returning to foreground
      isManualBackgroundPlayback = false
    }.onFailure { e ->
      Log.e(TAG, "Error during onStart", e)
    }
  }

  private fun setupWindowFlags() {
    pipHelper.updatePictureInPictureParams()
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.setFlags(
      WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
      WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
    )
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun setupSystemUI() {
    window.attributes.layoutInDisplayCutoutMode =
      WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES

    // Set status bar color for when it will be shown (with controls)
    if (playerPreferences.showSystemStatusBar.get()) {
      @Suppress("DEPRECATION")
      window.statusBarColor = android.graphics.Color.parseColor("#80000000") // Semi-transparent black
    }

    // Always start with status bar hidden - it will show when controls are shown
    try {
      windowInsetsController.apply {
        hide(WindowInsetsCompat.Type.statusBars())
        hide(WindowInsetsCompat.Type.navigationBars())
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      }
    } catch (e: Exception) {
      Log.e(TAG, "Failed to setup system UI insets", e)
    }

    // Don't use LOW_PROFILE if we plan to show status bar with controls
    // LOW_PROFILE causes only icons to show without background
    @Suppress("DEPRECATION")
    binding.root.systemUiVisibility =
      View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
        if (playerPreferences.showSystemStatusBar.get()) 0 else View.SYSTEM_UI_FLAG_LOW_PROFILE
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun restoreSystemUI() {
    // Clear flags first for immediate effect
    window.clearFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    // Set cutout mode before showing bars for smoother transition
    window.attributes.layoutInDisplayCutoutMode =
      WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT

    // Update window insets configuration
    WindowCompat.setDecorFitsSystemWindows(window, true)

    // Restore default behavior and show bars in one go
    try {
      windowInsetsController.apply {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        show(WindowInsetsCompat.Type.systemBars())
        show(WindowInsetsCompat.Type.navigationBars())
      }
    } catch (e: Exception) {
      Log.e(TAG, "Failed to restore system UI insets", e)
    }
  }

  /**
   * 准备 mpv 的配置文件与脚本。
   *
   * ## 必须在 `player.initialize()` 之前、且在主线程调用
   *
   * 做三件纯文件 IO：
   * - `Utils.copyAssets`：从 assets 拷 mpv.conf / input.conf / scripts / shaders / fonts
   * - `syncFromUserMpvDirectory`：用户自建 mpv 目录（SAF）+ 字体目录同步
   * - `prepareAnime4KOnIoThread`：Anime4K shader（内部有 `.assets_copied` 标记文件的快路径，
   *   所以第二次起几乎不耗时间）
   *
   * ## 为什么这一段还是同步的（清单 #26 的教训）
   *
   * 曾经把它整块搬进 `lifecycleScope.launch { withContext(Dispatchers.IO) { … } }`，
   * 结果 `onCreate` 在内核 create 之前就返回，而 `MPVView` 是 `SurfaceView` ——
   * 首帧 traversal 触发的 `surfaceCreated → MPVLib.attachSurface()` 是 native 调用，
   * 打在还没 create 的句柄上 = SIGSEGV，JVM 拦不住 ⇒ 点播放必闪退。
   * 详见 `onCreate` 里那段注释。
   *
   * 真正该做的是「在 Application 启动时预热拷贝」，而不是把内核 create 推迟。
   *
   * 内核初始化本身在 [initializeMpvAndFinishSetup]（也是主线程，且必须如此：
   * `setOptionString` / `SurfaceView` 都要在主线程）。
   */
  private fun prepareMpvFilesOnIoThread() {
    // Copy essential files FIRST, before MPV initialization
    runCatching {
      Utils.copyAssets(this@PlayerActivity)
      // 用户自建 mpv 目录（SAF）+ 字体目录同步。
      // 逻辑已抽到 MpvAssetSync（清单 1.5 拆分第 1 刀）—— 它是纯文件 IO，
      // 不碰任何播放器状态，留在 Activity 里只会挡住真正的初始化流程。
      MpvAssetSync(
        context = this@PlayerActivity,
        advancedPreferences = advancedPreferences,
        subtitlesPreferences = subtitlesPreferences,
        fileManager = fileManager,
      ).syncFromUserMpvDirectory()
      // Anime4K 的 shader 也一起备好（清单 #20 必修 2）。
      // 必须在 `player.initialize()` 之前，因为 `glsl-shaders` 是 setOptionString，
      // 过了初始化期再设就不生效。
      player.prepareAnime4KOnIoThread()
      Log.d(TAG, "MPV config and scripts prepared successfully")
    }.onFailure { e ->
      Log.e(TAG, "Error copying MPV config and scripts", e)
    }
  }

  override fun onResume() {
    super.onResume()
    // ⚠️ 这里**不能**顺手清小窗标记。关闭小窗的过渡里有的 ROM 也会给一次瞬时 onResume，
    // 在这条回调里清掉标记，等于把「小窗被关掉」永久判成「展开回全屏」——
    // v4038 真机就是漏在这里。判定统一交给 [settlePipExit]（看终态，不看这一次回调）。
    updateVolume()
    // 诊断日志跟着「详细日志」开关走：这样用户在设置里改完开关、回到播放页就生效，
    // 不用重启应用。顺带把日志目录写进日志本身，省得还要翻代码找路径。
    PlayerDiagLog.configure(this, advancedPreferences.verboseLogging.get())
    PlayerDiagLog.log("session", "diag dir=${PlayerDiagLog.dirPath(this)}")
  }

  /**
   * Updates the volume level to match the system volume.
   *
   * This method updates the current volume level by getting the current system volume
   * and adjusting the MPV volume accordingly. It ensures that the MPV volume is set
   * to the maximum allowed value if the system volume is lower than the maximum.
   */
  private fun updateVolume() {
    viewModel.currentVolume.update {
      audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).also { volume ->
        if (volume < viewModel.maxVolume) {
          viewModel.changeMPVVolumeTo(MAX_MPV_VOLUME)
        }
      }
    }
  }

  /**
   * Processes intent extras to set initial playback position and HTTP headers.
   *
   * This method checks the intent extras for the following keys:
   * - "position": The initial playback position in seconds.
   * - "headers": A list of HTTP headers to set for network playback.
   *
   * @param extras Bundle containing intent extras
   */
  private fun setIntentExtras(extras: Bundle?) {
    if (extras == null) return

    extras.getInt("position", POSITION_NOT_SET).takeIf { it != POSITION_NOT_SET }?.let {
      PlayerLib.setPropertyInt("time-pos", it / MILLISECONDS_TO_SECONDS)
    }

    setHttpHeadersFromExtras(extras)
  }

  /**
   * Adds subtitle tracks from intent extras.
   *
   * This method checks the intent extras for the "subs" key, which contains a list
   * of subtitle URIs to add. It also checks for the "subs.enable" key, which contains
   * a list of subtitle URIs to enable.
   *
   * @param extras Bundle containing subtitle URIs
   */
  private fun addSubtitlesFromExtras(extras: Bundle) {
    if (!extras.containsKey("subs")) return

    val subList = Utils.getParcelableArray<Uri>(extras, "subs")
    val subsToEnable = Utils.getParcelableArray<Uri>(extras, "subs.enable")
    val sessionId = viewModel.currentSubtitleSessionId()

    lifecycleScope.launch(Dispatchers.Default) {
      for (suburi in subList) {
        if (!viewModel.isSubtitleSessionCurrent(sessionId)) return@launch
        val select = subsToEnable.any { it == suburi }
        Log.v(TAG, "Adding subtitles from intent extras: $suburi")
        viewModel.loadSubtitle(
          suburi,
          select = select,
          silent = true,
          source = SubtitleSource.INTENT,
          sessionId = sessionId,
        )
      }
    }
  }

  /**
   * Sets HTTP headers from intent extras for network playback.
   *
   * This method checks the intent extras for the "headers" key, which contains a list
   * of HTTP headers to set. It sets the User-Agent header and any additional headers
   * specified in the list.
   *
   * Also automatically adds Referer header based on the URL origin if not already provided.
   *
   * @param extras Bundle containing HTTP headers
   */
  private fun setHttpHeadersFromExtras(extras: Bundle?) {
    // Build header map starting with auto-detected referer
    val headerMap = mutableMapOf<String, String>()

    // Automatically extract and set referer domain from the URL
    val uri = extractUriFromIntent(intent)
    if (uri != null && HttpUtils.isNetworkStream(uri)) {
      HttpUtils.extractRefererDomain(uri)?.let { referer ->
        headerMap["Referer"] = referer
        Log.d(TAG, "Auto-detected Referer: $referer")
      }
    }

    // Process headers from extras (these can override the auto-detected referer)
    extras?.getStringArray("headers")?.let { headers ->
      if (headers.isEmpty()) return@let

      if (headers[0].startsWith("User-Agent", ignoreCase = true)) {
        PlayerLib.setPropertyString("user-agent", headers[1])
      }

      if (headers.size > 2) {
        headers
          .asSequence()
          .drop(2)
          .chunked(2)
          .filter { it.size == 2 }
          .forEach { (key, value) ->
            headerMap[key] = value
          }
      }
    }

    // Set all headers in MPV
    if (headerMap.isNotEmpty()) {
      val headersString = headerMap
        .map { "${it.key}: ${it.value.replace(",", "\\,")}" }
        .joinToString(",")

      PlayerLib.setPropertyString("http-header-fields", headersString)
      Log.d(TAG, "Set HTTP headers: $headersString")
    }
  }

  /**
   * Sets HTTP headers for a specific URI (used for playlist items).
   * Automatically extracts and sets the Referer header based on the URI origin.
   *
   * @param uri The URI to extract referer from and set headers for
   */
  private fun setHttpHeadersForUri(uri: Uri) {
    if (!HttpUtils.isNetworkStream(uri)) return

    val headerMap = mutableMapOf<String, String>()

    // Automatically extract and set referer domain from the URI
    HttpUtils.extractRefererDomain(uri)?.let { referer ->
      headerMap["Referer"] = referer
      Log.d(TAG, "Auto-detected Referer for playlist item: $referer")
    }

    // Set all headers in MPV
    if (headerMap.isNotEmpty()) {
      val headersString = headerMap
        .map { "${it.key}: ${it.value.replace(",", "\\,")}" }
        .joinToString(",")

      PlayerLib.setPropertyString("http-header-fields", headersString)
      Log.d(TAG, "Set HTTP headers for playlist item: $headersString")
    }
  }

  /**
   * Parses the file path from the intent.
   *
   * This method checks the intent action and data to determine the file path.
   * It supports the following actions:
   * - ACTION_VIEW: The file path is contained in the intent data.
   * - ACTION_SEND: The file path is contained in the intent extras.
   *
   * @param intent The intent containing the file URI
   * @return The resolved file path, or null if not found
   */
  private fun parsePathFromIntent(intent: Intent): String? {
    val explicitFilePath = intent.getStringExtra("file_path")
    if (!explicitFilePath.isNullOrBlank() && File(explicitFilePath).exists()) {
      return explicitFilePath
    }
    return when (intent.action) {
      Intent.ACTION_VIEW -> intent.data?.resolveUri(this)
      Intent.ACTION_SEND -> parsePathFromSendIntent(intent)
      else -> intent.getStringExtra("uri")
    }
  }

  /**
   * Parses the file path from a SEND intent.
   *
   * This method checks the intent extras for the file path.
   *
   * @param intent The SEND intent
   * @return The resolved file path, or null if not found
   */
  private fun parsePathFromSendIntent(intent: Intent): String? =
    if (intent.hasExtra(Intent.EXTRA_STREAM)) {
      val uri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
      } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
      }
      uri?.resolveUri(this@PlayerActivity)
    } else {
      intent.getStringExtra(Intent.EXTRA_TEXT)?.let { text ->
        val uri = text.trim().toUri()
        if (uri.isHierarchical && !uri.isRelative) {
          uri.resolveUri(this)
        } else {
          null
        }
      }
    }

  /**
   * Extracts and resolves the file name from the intent.
   *
   * @param intent The intent containing the file URI
   * @return The display name of the file, or empty string if not found
   */
  private fun getFileName(intent: Intent): String {
    // First check if a custom title/filename was provided via intent extras
    intent.getStringExtra("title")?.let { return it }
    intent.getStringExtra("filename")?.let { return it }

    val uri = extractUriFromIntent(intent) ?: return ""

    // Try content resolver first for content:// URIs
    getDisplayNameFromUri(uri)?.let { return it }

    // Extract filename from URL/URI
    return extractFileNameFromUri(uri)
  }

  /**
   * Extracts filename from URI, handling URL encoding and network URLs properly.
   * For network streams, returns a temporary name that will be updated async via HTTP headers.
   *
   * @param uri The URI to extract filename from
   * @return The extracted filename
   */
  private fun extractFileNameFromUri(uri: Uri): String {
    // For HTTP/HTTPS URLs, extract from path (will be updated async via HTTP headers)
    if (HttpUtils.isNetworkStream(uri)) {
      // Get the last path segment and decode URL encoding
      val path = uri.path ?: return uri.host ?: "Network Stream"
      val lastSegment = path.substringAfterLast("/")

      if (lastSegment.isNotBlank()) {
        // Decode URL encoding (e.g., %20 -> space)
        return try {
          java.net.URLDecoder.decode(lastSegment, "UTF-8")
            .substringBefore("?") // Remove query parameters
            .substringBefore("#") // Remove fragments (only for network streams)
            .takeIf { it.isNotBlank() } ?: uri.host ?: "Network Stream"
        } catch (e: Exception) {
          lastSegment
            .substringBefore("?")
            .substringBefore("#")
        }
      }

      // If no filename in path, use hostname
      return uri.host ?: "Network Stream"
    }

    // For file:// and content:// URIs - preserve # characters as they're part of the filename
    val lastSegment = uri.lastPathSegment?.substringAfterLast("/") ?: uri.path ?: "Unknown Video"
    
    // For local files, only decode URL encoding but preserve # characters
    return try {
      java.net.URLDecoder.decode(lastSegment, "UTF-8")
    } catch (e: Exception) {
      lastSegment
    }
  }

  /**
   * 取播放下标对应的显示标题。
   *
   * @return 标题；下标越界或标题为空时返回 null，交由调用方回落到 URL 解析。
   */
  private fun getPlaylistTitleAt(index: Int): String? =
    playlistTitles.getOrNull(index)?.takeIf { it.isNotBlank() }

  /**
   * Gets the display title for a playlist item URI.
   *
   * @param uri The URI to get the title for
   * @param index 该 URI 在 [playlist] 中的下标；传 -1 表示未知，直接走 URL 解析
   * @return The display name/title of the file
   */
  internal fun getPlaylistItemTitle(
    uri: Uri,
    index: Int = -1,
  ): String {
    // 发起方给的标题最准：Emby 的流地址末段固定是 "stream"，从 URL 猜不出片名
    if (index >= 0) {
      getPlaylistTitleAt(index)?.let { return it }
    }

    // Try content resolver first for content:// URIs
    getDisplayNameFromUri(uri)?.let { return it }

    // Extract filename from URL/URI
    return extractFileNameFromUri(uri)
  }

  /**
   * Plays a playlist item by index.
   *
   * @param index The index of the playlist item to play
   */
  internal fun playPlaylistItem(index: Int) {
    if (index in playlist.indices) {
      loadPlaylistItem(index)
    }
  }

  /**
   * 队列内拖动排序：把 [from] 处的条目移动到 [to]（[to] 是移动**之后**的目标下标）。
   *
   * `playlist` / `playlistTitles` / `playlistSeriesKeys` 三条平行数组必须同步换位，
   * 否则切集后标题、记忆键（「每部剧记住速度/音轨」的 key）会整体错位。
   * 若三条数组长度不一致（例如 windowed 加载只填了一部分），只换主数组并放弃标题数组，
   * 保证不会越界 —— 错位比崩溃好，且这种情况极少。
   */
  internal fun movePlaylistItem(
    from: Int,
    to: Int,
  ) {
    if (from == to) return
    if (from !in playlist.indices || to !in playlist.indices) return

    /** 拖动后的旧下标 → 新下标映射，用于同步 playlistIndex 与随机序列。 */
    fun remap(index: Int): Int =
      when {
        index == from -> to
        from < to && index in (from + 1)..to -> index - 1
        from > to && index in to until from -> index + 1
        else -> index
      }

    val movedItems = playlist.toMutableList()
    movedItems.add(to, movedItems.removeAt(from))
    playlist = movedItems

    if (playlistTitles.size == movedItems.size) {
      val t = playlistTitles.toMutableList()
      t.add(to, t.removeAt(from))
      playlistTitles = t
    }
    if (playlistSeriesKeys.size == movedItems.size) {
      val k = playlistSeriesKeys.toMutableList()
      k.add(to, k.removeAt(from))
      playlistSeriesKeys = k
    }
    if (playlistSeriesNames.size == movedItems.size) {
      val s = playlistSeriesNames.toMutableList()
      s.add(to, s.removeAt(from))
      playlistSeriesNames = s
    }
    if (playlistMediaSourceNames.size == movedItems.size) {
      val n = playlistMediaSourceNames.toMutableList()
      n.add(to, n.removeAt(from))
      playlistMediaSourceNames = n
    }
    if (playlistMediaSourceIds.size == movedItems.size) {
      val s = playlistMediaSourceIds.toMutableList()
      s.add(to, s.removeAt(from))
      playlistMediaSourceIds = s
    }
    if (playlistItemIds.size == movedItems.size) {
      val i = playlistItemIds.toMutableList()
      i.add(to, i.removeAt(from))
      playlistItemIds = i
    }
    if (playlistLibraryIds.size == movedItems.size) {
      val libraries = playlistLibraryIds.toMutableList()
      libraries.add(to, libraries.removeAt(from))
      playlistLibraryIds = libraries
    }
    // 剧集序号也必须跟着换位：弹幕按它匹配集号，错位 = 整场弹幕对不上画面
    if (playlistEpisodeNumbers.size == movedItems.size) {
      val e = playlistEpisodeNumbers.toMutableList()
      e.add(to, e.removeAt(from))
      playlistEpisodeNumbers = e
    }

    playlistIndex = remap(playlistIndex)
    // 随机播放序列存的是下标，换位后必须按同一映射重算，否则「下一条」会重复或跳条
    if (shuffledIndices.isNotEmpty()) shuffledIndices = shuffledIndices.map(::remap)

    viewModel.refreshPlaylistItems()
  }

  /**
   * 从队列移除一条。
   *
   * - 只剩一条时**拒绝移除**（返回 false）：队列清空后播放页没有任何可播项，
   *   等于让用户点的按钮把当前视频也停了，不是他想要的；
   * - 移除的正好是「正在播放」那一条时，原地播放接替它的下一条（已是最后一条则退到前一条）。
   *
   * @return 是否真的移除了。
   */
  internal fun removePlaylistItem(index: Int): Boolean {
    if (index !in playlist.indices) return false
    if (playlist.size <= 1) return false

    val wasCurrent = index == playlistIndex
    val items = playlist.toMutableList()
    items.removeAt(index)
    playlist = items

    if (playlistTitles.size == items.size + 1) {
      playlistTitles = playlistTitles.toMutableList().also { it.removeAt(index) }
    }
    if (playlistSeriesKeys.size == items.size + 1) {
      playlistSeriesKeys = playlistSeriesKeys.toMutableList().also { it.removeAt(index) }
    }
    if (playlistSeriesNames.size == items.size + 1) {
      playlistSeriesNames = playlistSeriesNames.toMutableList().also { it.removeAt(index) }
    }
    if (playlistMediaSourceNames.size == items.size + 1) {
      playlistMediaSourceNames = playlistMediaSourceNames.toMutableList().also { it.removeAt(index) }
    }
    if (playlistMediaSourceIds.size == items.size + 1) {
      playlistMediaSourceIds = playlistMediaSourceIds.toMutableList().also { it.removeAt(index) }
    }
    if (playlistItemIds.size == items.size + 1) {
      playlistItemIds = playlistItemIds.toMutableList().also { it.removeAt(index) }
    }
    if (playlistLibraryIds.size == items.size + 1) {
      playlistLibraryIds = playlistLibraryIds.toMutableList().also { it.removeAt(index) }
    }
    if (playlistEpisodeNumbers.size == items.size + 1) {
      playlistEpisodeNumbers = playlistEpisodeNumbers.toMutableList().also { it.removeAt(index) }
    }
    if (shuffledIndices.isNotEmpty()) {
      // 被删的下标从随机序列里摘掉，其后所有下标整体前移一位
      shuffledIndices =
        shuffledIndices.filter { it != index }.map { if (it > index) it - 1 else it }
      shuffledPosition = shuffledPosition.coerceIn(0, (shuffledIndices.size - 1).coerceAtLeast(0))
    }

    when {
      wasCurrent -> {
        val next = index.coerceAtMost(playlist.size - 1)
        playlistIndex = next
        loadPlaylistItem(next)
      }
      index < playlistIndex -> playlistIndex -= 1
    }

    viewModel.refreshPlaylistItems()
    return true
  }

  /**
   * Extracts the URI from the intent based on intent type.
   *
   * @param intent The intent to extract URI from
   * @return The extracted URI, or null if not found
   */
  private fun extractUriFromIntent(intent: Intent): Uri? =
    if (intent.type == "text/plain") {
      intent.getStringExtra(Intent.EXTRA_TEXT)?.toUri()
    } else {
      intent.data ?: if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
      } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(Intent.EXTRA_STREAM)
      }
    }

  /** 返回当前正在播放的媒体 URI：优先取播放列表当前项，否则从 intent 解析。供投屏按钮写入 payload。 */
  internal fun getCurrentPlayingUri(): Uri? {
    if (playlist.isNotEmpty() && playlistIndex in playlist.indices) return playlist[playlistIndex]
    return extractUriFromIntent(intent)
  }

  // ────────────────────────────────────────────────────────────────────────
  // 内核切换：把当前播放会话交给 GSY 播放页
  // ────────────────────────────────────────────────────────────────────────

  /**
   * 把「当前视频 + 整份播放队列 + 当前进度」交给 [GsyPlayerActivity]。
   *
   * 只传一个地址是不够的：那样切过去就只剩一个孤零零的视频 —— 队列、标题、
   * 「现在放到第几个」全丢，Emby 那边的进度回传也断档。所以整份 [PlayerHandoff]
   * 都要带过去，GSY 那边读出来之后就能在同一份队列里继续切集。
   *
   * 进度取 `time-pos`（秒，带小数）而不是取整秒的 `propInt`，切过去接着放的口径更准。
   */
  internal fun switchToGsyPlayer() {
    val uri = getCurrentPlayingUri()
    if (uri == null) {
      viewModel.showToast(getString(app.marlboroadvance.mpvex.R.string.player_engine_switch_unavailable))
      return
    }

    val positionMs = ((PlayerLib.getPropertyDouble("time-pos") ?: 0.0) * 1000).toLong()

    val target =
      Intent(Intent.ACTION_VIEW, uri, this, GsyPlayerActivity::class.java).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        putExtra("internal_launch", true)
        putExtra("title", getTitleForControls())
        putExtra("filename", fileName)
        PlayerHandoff(
          playlist = playlist,
          titles = playlistTitles,
          seriesKeys = playlistSeriesKeys,
          // 弹幕要按真实集号匹配，必须一起交给 GSY，否则那边只剩队列下标可用（会错集）
          episodeNumbers = playlistEpisodeNumbers,
          index = playlistIndex,
          playlistId = playlistId,
          positionMs = positionMs,
          seriesKey = currentSeriesKey(),
          embyServerId =
            intent
              .getLongExtra(app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_SERVER_ID, -1L)
              .takeIf { it > 0 },
          embyItemIds = playlistItemIds,
          embyLibraryIds = playlistLibraryIds,
          // 多版本条目：换成 GSY 内核后上报的进度还得记在**同一个版本**上，
          // 缺了这张表服务端只能落到默认版本（与 itemIds 同序，判当前项仍用 index）
          embyMediaSourceIds = playlistMediaSourceIds,
          headers = intent.getStringArrayExtra("headers"),
          // 按剧亮度跨内核带过去（GSY 是另一个 Activity 的 window，不带就弹回默认）
          brightness = if (playerPreferences.rememberSeriesBrightness.get()) {
            viewModel.currentBrightness.value.takeIf { it in 0f..1f }
          } else {
            null
          },
        ).writeTo(this)
      }

    startActivity(target)
    // 立刻收摊：mpv 与 GSY 同时持有音频焦点 / 解码器只会互相打架
    isUserFinishing = true
    finish()
  }

  /**
   * Queries the content resolver to get the display name for a URI.
   *
   * @param uri The URI to query
   * @return The display name, or null if not found
   */
  private fun getDisplayNameFromUri(uri: Uri): String? =
    runCatching {
      contentResolver
        .query(
          uri,
          arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
          null,
          null,
          null,
        )?.use { cursor ->
          if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.onFailure { e ->
      Log.e(TAG, "Error getting display name from URI", e)
    }.getOrNull()

  /**
   * Converts the intent URI to a playable URI string for MPV.
   *
   * @param intent The intent containing the file URI
   * @return A playable URI string, or null if unable to resolve
   */
  private fun getPlayableUri(intent: Intent): String? {
    val uri = parsePathFromIntent(intent) ?: return null
    return isoPlayableUri(
      if (uri.startsWith("content://")) {
        uri.toUri().openContentFd(this) ?: uri
      } else {
        uri
      },
    ).also { applyAviDemuxerWorkaround(it) }
  }

  /** content:// 转成 fd://（mpv 自己读不了 SAF）；.iso 镜像再映射成 bluray:// / dvd:// */
  private fun getPlayableUriForEngine(intent: Intent): String? = getPlayableUri(intent)

  private fun playlistItemPlayableUri(uri: Uri): String =
    isoPlayableUri(uri.openContentFd(this) ?: uri.toString()).also { applyAviDemuxerWorkaround(it) }

  /**
   * AVI 容器 + H264（avc1）的黑屏兜底。
   *
   * AVI 没有 PTS 概念，带打包 B 帧的 H264 流进 ffmpeg 解复用后解码器常常
   * 等不到时间戳，表现就是「打开一直黑屏没反应」。只对 .avi 文件开
   * `fflags=+genpts`（缺失 PTS 时补齐）；其他文件显式置空，不影响。
   */
  private fun applyAviDemuxerWorkaround(playableUri: String) {
    val pathLike = playableUri.substringBefore('?')
    val isAvi = pathLike.endsWith(".avi", ignoreCase = true) && pathLike.startsWith("/")
    PlayerLib.setPropertyString("demuxer-lavf-o", if (isAvi) "fflags=+genpts" else "")
    applyStreamSeekHint(playableUri)
  }

  /**
   * 给「本地代理流」补一条 ffmpeg 的 seekability 断言（`seekable=1`）。
   *
   * ## 为什么是本地代理才有
   *
   * mpv 的 ffmpeg 对 `.mts` / MPEG-TS **只能靠 seek 到文件尾读最后一个 PTS 来算时长**。
   * ffmpeg 默认（`seekable=-1`）会在打开连接时**自己发一次 Range 试探**来判断这条
   * 连接能不能随机读；判成「不能」就整条流按 streamed 处理，于是 TS 的时长一步都
   * 算不出来 ⇒ `duration` 恒为 0 ⇒ 进度条 00:00 / 拖不动 / 续播和「已看」一起失效。
   *
   * `127.0.0.1` 这条是 [app.marlboroadvance.mpvex.ui.browser.networkstreaming.proxy.NetworkStreamingProxy]，
   * **它到底支不支持 Range 是我们自己实现的**（`Accept-Ranges` + 206 + 正确的
   * `Content-Range`，见 v162），所以这里不需要 ffmpeg 再猜 —— 直接告诉它「能」。
   * 这一步只是把已知事实提前，不动任何数据通路；猜错的余地都没有。
   *
   * ⚠️ 只对本地代理生效：网盘直链 / 第三方 CDN 支不支持 Range 我们不知道，
   * 乱断言会让 ffmpeg 发一堆换不回来的 seek，反而更糟 —— 那些地址仍走自动探测。
   *
   * ⚠️ `stream-lavf-o` 是**整体覆盖**的，所以这里必须带上 [LAVF_STREAM_OPTS]，
   * 否则每次换片都会把「断流重连」那几项冲掉。
   */
  private fun applyStreamSeekHint(playableUri: String) {
    val host = runCatching { Uri.parse(playableUri).host }.getOrNull()
    val isLocalProxy = host == "127.0.0.1" || host == "localhost"
    PlayerLib.setPropertyString(
      "stream-lavf-o",
      if (isLocalProxy) "$LAVF_STREAM_OPTS,seekable=1" else LAVF_STREAM_OPTS,
    )
  }

  /**
   * Handles device configuration changes.
   *
   * @param newConfig The new configuration
   */
  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    // ── 诊断埋点 ──
    // 「挂了外挂字幕时旋转会卡一下」这条线，在排除掉 Activity 重建 / 我们自己的旋转路径 /
    // 字体重解析 / 字幕恢复链重跑这四条之后，只剩 mpv 内部的 resize 路径，没有实机数据定不了案。
    // 这里在**旋转那一刻**与**1.2 秒后**各拍一行：播放位置走了多少、丢帧计数涨了多少 ——
    // 用来区分「画面真的停住」和「只是观感上卡」。只在设置里打开「详细日志」时才写文件。
    PlayerDiagLog.log("rotate", "orient=${orientationName(newConfig)} ${playbackProbe()}")
    lifecycleScope.launch {
      kotlinx.coroutines.delay(1200)
      PlayerDiagLog.log("rotate+1200ms", playbackProbe())
    }
    if (isReady) {
      handleConfigurationChange()
    }
  }

  /** 诊断用：横竖屏名，只为日志好读。 */
  private fun orientationName(config: Configuration): String =
    if (config.orientation == Configuration.ORIENTATION_LANDSCAPE) "landscape" else "portrait"

  /**
   * 诊断用：把「这一刻播到哪儿、丢了多少帧、字幕选的是哪条」拍成一行。
   *
   * `time-pos` 两次采样的差值 + `frame-drop-count` 的增量，是判断旋转时**画面是否真的停住**
   * 的客观依据 —— 光靠「感觉卡」定位不了（这也是为什么要专门把日志落盘：
   * 非 root 手机上第三方 logcat 应用读不到别的应用的日志）。
   */
  private fun playbackProbe(): String =
    runCatching {
      val pos = PlayerLib.getPropertyDouble("time-pos")
      val drops = PlayerLib.getPropertyInt("frame-drop-count")
      val sid = PlayerLib.getPropertyInt("sid")
      val vo = PlayerLib.getPropertyString("current-vo")
      "pos=%.3f drops=%d sid=%d vo=%s".format(pos ?: -1.0, drops ?: -1, sid ?: -2, vo ?: "?")
    }.getOrElse { "probe-failed=${it.message}" }

  /**
   * 诊断用：**稳态**下的解码 / 渲染实况（首帧之后 3 秒才拍）。
   *
   * 与 [playbackProbe] 的分工：那个是「某一瞬间画面停没停」，这个是「这条片子到底
   * 跑在什么路径上、卡在哪一级」。四个问题一次答完：
   *  · `hwdec-current` —— 用户以为在硬解，实际拿到的是 `mediacodec-copy` 还是 `no`。
   *    本项目 `hwdec=mediacodec,mediacodec-copy,no` 配合 `vo=gpu-next`，第一档
   *    （零拷贝 mediacodec）**永远选不上**，能拿到的上限就是拷贝回读；
   *    驱动拒绝这个分辨率/帧率时（4K60 竖屏 AVC 很常见）会静默掉到 `no` = ffmpeg 软解。
   *  · `estimated-vf-fps` vs `container-fps` —— 解码侧到底交出了多少帧；
   *  · `decoder-frame-drop-count` vs `frame-drop-count` —— 瓶颈在解码器还是在 vo；
   *  · `display-fps` —— 屏幕刷新率，用来判断 60fps 片源是不是撞上 60Hz vsync 的抖动。
   */
  private fun steadyStateProbe(): String =
    runCatching {
      val hwdec = PlayerLib.getPropertyString("hwdec-current") ?: "?"
      val vo = PlayerLib.getPropertyString("current-vo") ?: "?"
      val srcFps = PlayerLib.getPropertyDouble("container-fps") ?: -1.0
      val outFps = PlayerLib.getPropertyDouble("estimated-vf-fps") ?: -1.0
      val dispFps = PlayerLib.getPropertyDouble("display-fps") ?: -1.0
      val decDrop = PlayerLib.getPropertyInt("decoder-frame-drop-count") ?: -1
      val voDrop = PlayerLib.getPropertyInt("frame-drop-count") ?: -1
      val vw = PlayerLib.getPropertyInt("width") ?: -1
      val vh = PlayerLib.getPropertyInt("height") ?: -1
      "hwdec=$hwdec vo=$vo ${vw}x$vh src=%.2ffps out=%.2ffps disp=%.2ffps decDrop=$decDrop voDrop=$voDrop"
        .format(srcFps, outFps, dispFps)
    }.getOrElse { "steady-probe-failed=${it.message}" }

  /**
   * 首帧之后 3 秒做一次「稳态体检」。两件事：
   *
   *  ① 把 [steadyStateProbe] 的读数落盘（详细日志关着时 `PlayerDiagLog.log` 自己短路）；
   *  ② **直出模式的兜底**：用户开了直出、但硬解没真的立起来时，`vo=mediacodec_embed`
   *    只认硬解帧，结果是**纯黑屏且一条报错都没有**。这种情况必须当场告诉用户
   *    去把直出模式关掉 —— 否则他只会以为 App 播不了这个视频。
   *
   * 为什么延后 3 秒：`PLAYBACK_RESTART` 那一刻计数器还全是 0，`hwdec-current`
   * 也可能没落定（硬解重协商要走一次 reconfig）。等到稳态才是有意义的读数。
   */
  private fun watchSteadyState() {
    lifecycleScope.launch {
      kotlinx.coroutines.delay(3000)
      if (isFinishing || isDestroyed) return@launch
      if (engineKind != EngineKind.MPV) return@launch

      val probe = steadyStateProbe()
      PlayerDiagLog.log("steady", probe)

      if (!decoderPreferences.isDirectOutput()) return@launch
      val hwdec = runCatching { PlayerLib.getPropertyString("hwdec-current") }.getOrNull().orEmpty()
      val vo = runCatching { PlayerLib.getPropertyString("current-vo") }.getOrNull().orEmpty()
      val zeroCopy = hwdec.startsWith("mediacodec") && vo == "mediacodec_embed"
      // 这两行**特意绕过**「详细日志」开关：把日志开起来本身就会加 msg-level=all=v
      // 和 log-file 落盘，用它去测「还卡不卡」等于带着沙袋跑步。这里一次播放只写一行。
      PlayerDiagLog.forceLog(if (zeroCopy) "direct-ok" else "direct-failed", probe)

      // 直出模式是用户主动开的，就把读数直接摆出来 —— 否则「到底走没走到零拷贝」
      // 只能靠猜（`hwdec-current` 是 mediacodec 还是 mediacodec-copy 差着一个数量级的拷贝量）。
      runOnUiThread {
        if (!isFinishing && !isDestroyed) {
          val head =
            getString(
              if (zeroCopy) {
                app.marlboroadvance.mpvex.R.string.player_direct_output_ok
              } else {
                app.marlboroadvance.mpvex.R.string.player_direct_output_failed
              },
            )
          android.widget.Toast.makeText(
            this@PlayerActivity,
            "$head\n$probe",
            android.widget.Toast.LENGTH_LONG,
          ).show()
        }
      }
    }
  }

  /**
   * 解码卡死看门狗。
   *
   * 现象：某些设备的 MediaCodec HEVC Main10 解码器能出 1～2 秒画面，之后不再吐帧，
   * 但 mpv 不报错、`time-pos` 可能还在走（音频继续），界面看起来就是「画面冻住」。
   * 现有 `directOutput` 兜底只在首帧没出来时触发，救不了这种「先出画、后停住」。
   *
   * 这里同时看 `time-pos` 与 `estimated-frame-number`：只有两者都在前进才算
   * 正常播放。4 秒没有进展就降级：
   *  - 还在 MediaCodec → 切 GPU 渲染 + `hwdec=no` + 关闭 `vd-lavc-dr`；
   *  - 已经是软解 → 先关 `vd-lavc-dr`，仍卡则弹播放错误，提示手动切软解。
   */
  private fun startStallWatchdog() {
    stallWatchJob?.cancel()
    if (engineKind != EngineKind.MPV) return
    val generation = playbackFileGeneration
    stallWatchJob = lifecycleScope.launch {
      var lastPos = Double.NaN
      var lastFrame = Double.NaN
      var lastVideoPts = Double.NaN
      var lastProgressAt = SystemClock.elapsedRealtime()
      while (isActive && !isFinishing && !isDestroyed && generation == playbackFileGeneration) {
        delay(1_500)
        if (engineKind != EngineKind.MPV || isFinishing || isDestroyed) return@launch
        if (PlayerLib.getPropertyBoolean("pause") == true ||
          PlayerLib.getPropertyBoolean("paused-for-cache") == true ||
          PlayerLib.getPropertyBoolean("seeking") == true ||
          PlayerLib.getPropertyBoolean("core-idle") == true ||
          PlayerLib.getPropertyBoolean("eof-reached") == true ||
          PlayerLib.getPropertyBoolean("idle-active") == true
        ) {
          lastProgressAt = SystemClock.elapsedRealtime()
          lastPos = Double.NaN
          lastFrame = Double.NaN
          lastVideoPts = Double.NaN
          continue
        }
        val pos = PlayerLib.getPropertyDouble("time-pos")
        if (pos == null || pos < 0) {
          lastProgressAt = SystemClock.elapsedRealtime()
          continue
        }
        val codec = PlayerLib.getPropertyString("video-codec")
        val hasVideo = !codec.isNullOrBlank() && codec != "no"
        // mediacodec_embed 直出不一定维护 estimated-frame-number；直出时只看 time-pos，
        // 避免把正常零拷贝播放误判成「视频帧不动」。
        val vo = PlayerLib.getPropertyString("current-vo").orEmpty()
        val frame = if (hasVideo && vo != "mediacodec_embed") {
          PlayerLib.getPropertyDouble("estimated-frame-number")?.takeIf { it > 0.0 }
        } else {
          null
        }
        // estimated-frame-number 在部分构建/容器里不可用；video-pts 是更底层的兜底。
        val videoPts = if (hasVideo && vo != "mediacodec_embed") {
          PlayerLib.getPropertyDouble("video-pts")
        } else {
          null
        }
        val posAdvanced = lastPos.isNaN() || pos > lastPos + 0.15
        // 视频进度优先看帧号，其次看 video-pts；两者都没有才退回只看 time-pos。
        val videoAdvanced = when {
          !hasVideo -> true
          frame != null && !lastFrame.isNaN() -> frame > lastFrame + 0.5
          videoPts != null && !lastVideoPts.isNaN() -> videoPts > lastVideoPts + 0.05
          else -> true
        }
        val now = SystemClock.elapsedRealtime()
        if (posAdvanced && videoAdvanced) {
          lastProgressAt = now
          lastPos = pos
          if (frame != null) lastFrame = frame
          if (videoPts != null) lastVideoPts = videoPts
        } else {
          if (!posAdvanced) lastPos = pos
          if (frame != null && videoAdvanced) lastFrame = frame
          if (videoPts != null && videoAdvanced) lastVideoPts = videoPts
          if (now - lastProgressAt >= 4_000) {
            if (!recoverFromStall(generation, pos, frame, codec)) return@launch
            lastProgressAt = now
            lastPos = Double.NaN
            lastFrame = Double.NaN
            lastVideoPts = Double.NaN
          }
        }
      }
    }
  }

  private fun recoverFromStall(
    generation: Int,
    pos: Double,
    frame: Double?,
    codec: String?,
  ): Boolean {
    if (generation != playbackFileGeneration || isFinishing || isDestroyed) return false
    val hwdec = runCatching { PlayerLib.getPropertyString("hwdec-current") }.getOrNull().orEmpty()
    val vo = runCatching { PlayerLib.getPropertyString("current-vo") }.getOrNull().orEmpty()
    val pixel = runCatching { PlayerLib.getPropertyString("video-params/pixelformat") }.getOrNull().orEmpty()
    val detail = "codec=${codec ?: "?"} pixel=$pixel hwdec=$hwdec vo=$vo " +
      "pos=%.1f frame=%s attempt=${stallRecoveryAttempts + 1}"
        .format(pos, frame?.toLong()?.toString() ?: "?")
    runCatching { PlayerDiagLog.forceLog("stall-watchdog", detail) }

    if (stallRecoveryAttempts >= 2) {
      viewModel.showPlaybackError(
        "播放持续卡住。可打开播放器面板，把解码器切到「软件解码」后重试。\n$detail",
      )
      return false
    }
    stallRecoveryAttempts++

    val zeroCopy = hwdec == "mediacodec" && vo == "mediacodec_embed"
    val copyback = hwdec.startsWith("mediacodec") && !zeroCopy
    val tenBitHevc = isTenBitHevc(codec, pixel)

    // 0) 10-bit HEVC 的 copyback 路径最容易在部分 MediaCodec 上「出几帧后停住」。
    //    先尝试 mpv 自己的零拷贝直出 —— 它与 GSY / 系统播放器一样走 Surface 输出，
    //    比直接降软解更接近「为什么 GSY 能播、mpv 不能播」的根因。
    if (copyback && tenBitHevc) {
      PlayerLib.setPropertyString("vo", "mediacodec_embed")
      PlayerLib.setPropertyString("hwdec", "mediacodec")
      PlayerLib.setPropertyString("vd-lavc-dr", "no")
      PlaybackColorPolicy.restorePositionAfterChainChange(this, pos, "vo/hwdec 零拷贝直出")
      android.widget.Toast.makeText(
        this,
        "硬件回拷解码卡住，已切换零拷贝直出（字幕/OSD 可能不可用）",
        android.widget.Toast.LENGTH_LONG,
      ).show()
      return true
    }

    // 1) 其它硬解路径 → 软解
    if (hwdec.startsWith("mediacodec")) {
      PlayerLib.setPropertyString("vo", if (decoderPreferences.gpuNext.get()) "gpu-next" else "gpu")
      PlayerLib.setPropertyString("hwdec", "no")
      PlayerLib.setPropertyString("vd-lavc-dr", "no")
      PlaybackColorPolicy.restorePositionAfterChainChange(this, pos, "vo/hwdec 降软解")
      android.widget.Toast.makeText(
        this,
        "硬件解码卡住，已自动切换软件解码",
        android.widget.Toast.LENGTH_LONG,
      ).show()
      return true
    }

    // 2) 已经是软解：先关 vd-lavc-dr
    if (stallRecoveryAttempts == 1) {
      PlayerLib.setPropertyString("vd-lavc-dr", "no")
      android.widget.Toast.makeText(
        this,
        "播放卡住，已关闭解码器直写；如仍卡请切软件解码",
        android.widget.Toast.LENGTH_LONG,
      ).show()
      return true
    }

    viewModel.showPlaybackError(
      "播放持续卡住。可打开播放器面板，把解码器切到「软件解码」后重试。\n$detail",
    )
    return false
  }

  /** 10-bit HEVC（Main10）识别：编码名 + 像素格式双条件，避免误伤 8-bit HEVC。 */
  private fun isTenBitHevc(codec: String?, pixel: String?): Boolean {
    val c = codec.orEmpty().lowercase()
    val p = pixel.orEmpty().lowercase()
    return c.contains("hevc") &&
      (p.contains("10") || p.contains("p010") || p.contains("p016"))
  }

  /**
   * Handles configuration changes by updating video aspect ratio.
   */
  private fun handleConfigurationChange() {
    PlayerDiagLog.log("rotate-handled", "pip=$isInPictureInPictureMode")
    if (!isInPictureInPictureMode) {
      // Configuration changes don't affect aspect ratio
    } else {
      viewModel.hideControls()
    }
  }

  // ==================== MPV Event Observers ====================

  /**
   * Observer callback for MPV property changes (Long values).
   * Handles video width and height changes.
   *
   * @param property The property name that changed
   * @param value The new Long value
   */
  @Suppress("UnusedParameter")
  internal fun onObserverEvent(
    property: String,
    value: Long,
  ) {
    when (property) {
      "video-params/w",
      "video-params/h" -> {
        // Safety check: don't access MPV during cleanup（Exo 内核下 mpv 从未初始化，只查 isFinishing）
        if (isFinishing) return
        if (engineKind == EngineKind.MPV && (!mpvInitialized || player.isExiting)) return

        val aspect = currentVideoAspect()
        Log.d(TAG, "Video dimension changed: $property, aspect: $aspect")
        pipHelper.updatePictureInPictureParams()

        // Update orientation when video dimensions change (fixes Video orientation mode)
        // 但仅首帧设一次：之后切集不再调用 setOrientation，避免「按视频方向」模式下
        // 下一集若是竖屏内容被翻成竖屏，违背用户当前方向（最佳体验：切集不改方向）。
        //
        // ⚠️ 与「画面旋转」的边界：旋转走的是 `vf rotate`，它改的是
        // `video-out-params/dw|dh`，**不会**触发这里的 `video-params/w|h`，
        // 所以这段天然不会因为用户点了旋转而重设方向 —— 「转画面」不等于「转屏幕」。
        if (playerPreferences.orientation.get() == PlayerOrientation.Video && aspect != null) {
          if (!videoParamsOrientationHandled) {
            setOrientation()
            videoParamsOrientationHandled = true
          }
        }

        // Re-apply Anime4K shaders (check for resolution limit) —— mpv 专属
        if (engineKind == EngineKind.MPV) player.applyAnime4KShaders()

        // 解码器重协商（例如 P5 从硬解降软解）会再报一次 video-params/w，
        // 此刻色彩元数据才稳定 ⇒ 补一次策略判定（幂等，状态没变就不碰 Window）。
        // settled 跟随首帧状态：还没上屏时只允许动 hwdec，不允许动 Window 色彩模式。
        if (engineKind == EngineKind.MPV) {
          PlaybackColorPolicy.apply(
            this,
            decoderPreferences,
            settled = viewModel.firstFrameRendered.value,
          )
        }
      }
    }
  }

  /** 当前视频宽高比：走 MPVView（含 rotate 修正） */
  private fun currentVideoAspect(): Double? = player.getVideoOutAspect()

  /**
   * Observer callback for MPV property changes (Boolean values).
   * Handles pause state and end-of-file events.
   *
   * @param property The property name that changed
   * @param value The new Boolean value
   */
  internal fun onObserverEvent(
    property: String,
    value: Boolean,
  ) {
    when (property) {
      "pause" -> {
        handlePauseStateChange(value)
        // Ensure isReady is set when playback starts
        if (!value && !isReady) {
          isReady = true
        }
      }
      "eof-reached" -> handleEndOfFile(value)
    }
  }

  /**
   * Handles pause state changes by managing screen-on flag and MediaSession state.
   *
   * @param isPaused true if playback is paused, false if playing
   */
  private fun handlePauseStateChange(isPaused: Boolean) {
    if (isPaused) {
      // Only clear keep-screen-on if the preference is NOT enabled
      if (!playerPreferences.keepScreenOnWhenPaused.get()) {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      }
    } else {
      window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    updateMediaSessionPlaybackState(!isPaused)
    runCatching {
      if (isInPictureInPictureMode) {
        pipHelper.updatePictureInPictureParams()
      }
    }.onFailure { /* Silently ignore PiP update failures */ }
  }

  /** 自动连播倒计时的盯梢协程；切集 / 取消 / 退出时都要 cancel，避免播完后还偷偷切集 */
  private var autoplayCountdownJob: kotlinx.coroutines.Job? = null

  /**
   * 用户在倒计时卡片上点过「取消」：本集播完不再自动切，停在最后一帧。
   * 只影响当前这一集，切集 / 开播下一集时清零。
   */
  private var autoplayCancelled = false

  /**
   * 用户在本集点过「下一集」悬停卡上的 ×：本集内不再弹这张卡。
   *
   * ⚠️ 必须有这个标记，不能只把 `nextUpVisible` 置 false ——
   * 片尾盯梢每 500ms 复算一次出现窗口，只要剩余时长还在窗口内就会把 visible 重新置 true，
   * 于是「叉掉半秒后又弹出来」⇒ × 形同虚设。只在每集开播时清零（见 loadFile 里
   * `startAutoplayCountdownWatcher()` 的调用点），因此语义是「这一集别再烦我，下一集照常提示」。
   */
  private var nextUpDismissed = false

  // ==================== 片头片尾跳过（b2+a1） ====================

  /**
   * 片头 / 片尾盯梢协程：拉精准分段 + 每 0.5 秒看一次播放头在哪。
   * 切集（重新起一轮）/ 退出时 cancel。
   */
  private var skipSegmentJob: kotlinx.coroutines.Job? = null

  /** 片头区间（毫秒，闭开区间 start..<end）；null = 这一段没有数据 */
  private var introRangeMs: Pair<Long, Long>? = null

  /** 片尾区间（毫秒）；null = 这一段没有数据 */
  private var outroRangeMs: Pair<Long, Long>? = null

  /** 本集是否已经自动跳过片头 / 片尾过一次（跳完置 true，用户往回拖也不会再跳） */
  private var introSkipped = false
  private var outroSkipped = false

  /**
   * 每集开播时起一轮「片头片尾」处理。
   *
   * 两步：
   * 1. **拉精准数据**：Emby 4.7+ 的 `/Users/{UserId}/Items/{Id}/Intros`。
   *    拿不到（非 Emby 播放 / 服务端没扫描 / 网络断）就退到固定时长兜底，
   *    见 [PlayerPreferences.autoSkipIntro] 的 KDoc。
   * 2. **轮询**：0.5 秒精度（同连播盯梢，不观察 time-pos —— 每帧回调的 JNI
   *    开销在这里不值）。自动跳开关开着 ⇒ 播放头进入区间且没暂停就跳到段尾；
   *    开关关着 ⇒ 把「跳过片头 / 跳过片尾」小胶囊的文案写进
   *    [PlayerViewModel.skipSegmentLabel]，等用户自己点（手动精准跳）。
   *
   * 注意**两个开关都关着盯梢照样跑**：手动胶囊只需要精准数据，不需要开关。
   * 代价是每集一次小 GET（纯本地播放没有这个请求）。
   */
  private fun startSkipSegmentWatcher() {
    skipSegmentJob?.cancel()
    viewModel.skipSegmentLabel.value = null
    introRangeMs = null
    outroRangeMs = null
    introSkipped = false
    outroSkipped = false

    val autoIntro = playerPreferences.autoSkipIntro.get()
    val autoOutro = playerPreferences.autoSkipOutro.get()
    val fixedMs = playerPreferences.customSkipDuration.get().coerceAtLeast(1) * 1000L

    skipSegmentJob =
      lifecycleScope.launch {
        // 1) 精准分段（失败 / 没有都算正常，静默退兜底）
        val serverId = currentEmbyServerId()
        val itemId = currentEmbyItemId()
        if (serverId != null && !itemId.isNullOrBlank()) {
          val server = runCatching { embyRepository.getServer(serverId) }.getOrNull()
          if (server != null) {
            val result = runCatching { embyRepository.getItemIntros(server, itemId) }.getOrNull()
            result?.Segments?.forEach { seg ->
              if (!seg.isValid) return@forEach
              when (seg.Type?.lowercase()) {
                "intro" -> introRangeMs = seg.startMs to seg.endMs
                "outro" -> outroRangeMs = seg.startMs to seg.endMs
              }
            }
          }
        }

        // 2) 轮询播放头
        while (kotlinx.coroutines.currentCoroutineContext().isActive) {
          kotlinx.coroutines.delay(500)
          if (isFinishing) break
          val durationMs = ((PlayerLib.getPropertyDouble("duration") ?: 0.0) * 1000).toLong()
          if (durationMs <= 0) continue
          val posMs = ((PlayerLib.getPropertyDouble("time-pos") ?: continue) * 1000).toLong()
          val paused = PlayerLib.getPropertyBoolean("pause") ?: false

          // 没有精准数据时按固定时长兜底（**只在自动跳开着时兜底** ——
          // 关着时只认精准数据，否则每集开头都挂个「跳过片头」纯属打扰，
          // 控制条上本来就有固定时长的快进钮）。
          // 短片（总长 ≤ 2×兜底值）不兜底：几分钟的片子不可能有 90 秒片头。
          val fixedIntroUsable = durationMs > fixedMs * 2
          val intro = introRangeMs ?: if (autoIntro && fixedIntroUsable) 0L to fixedMs else null
          val outro = outroRangeMs ?: if (autoOutro && fixedIntroUsable) (durationMs - fixedMs) to durationMs else null

          // 手动胶囊：开关关着、播放头在区间里 ⇒ 给个可点的提示
          val label =
            when {
              !autoIntro && intro != null && posMs in intro.first until intro.second -> "跳过片头"
              !autoOutro && outro != null && posMs >= outro.first && posMs < outro.second -> "跳过片尾"
              else -> null
            }
          viewModel.skipSegmentLabel.value = label

          // 自动跳：只跳一次、且不趁用户暂停时跳
          if (!paused && !introSkipped && autoIntro && intro != null && posMs in intro.first until intro.second) {
            introSkipped = true
            viewModel.skipSegmentLabel.value = null
            runCatching { PlayerLib.command("seek", (intro.second / 1000.0).toString(), "absolute") }
          }
          if (!paused && !outroSkipped && autoOutro && outro != null && posMs >= outro.first && posMs < outro.second) {
            outroSkipped = true
            viewModel.skipSegmentLabel.value = null
            // 跳到结尾前 0.2 秒： seek 到报告的 duration 有时差一点点到不了 EOF
            runCatching {
              PlayerLib.command("seek", ((durationMs - 200) / 1000.0).toString(), "absolute")
            }
          }
        }
      }
  }

  /** 切集 / 退出时停掉片头片尾盯梢（不 cancel 的话旧条目的分段会一直生效） */
  private fun cancelSkipSegmentWatcher() {
    skipSegmentJob?.cancel()
    skipSegmentJob = null
    viewModel.skipSegmentLabel.value = null
  }

  /**
   * 每集开播时起一个轻量轮询：**快播完的那几秒**把倒计时卡片推到屏幕上。
   *
   * 不用「播完再倒数」的做法 —— 那样视频已经停在最后一帧了，
   * 用户还要干等几秒才切，纯粹是浪费时间。现在卡片在片尾提前出现，
   * 真正切集仍然发生在播完的那一刻（[onPlaybackEndedAutoplay]），一秒都不多等。
   *
   * 轮询而不是观察 mpv 的 time-remaining：后者每帧回调一次、JNI 开销明显，
   * 而这里只需要 0.5 秒精度。
   */
  private fun startAutoplayCountdownWatcher() {
  autoplayCountdownJob?.cancel()
  val total = playerPreferences.autoplayNextCountdownSeconds.get()
  // 下一集卡片（Yamby 的 next_up_sec）：比倒计时更早出现，给用户「要不要继续看」的决策时间。
  // 只在设置页真的开了这一项且大于 0 时生效，否则严格保持老行为（不额外探测）。
  val nextUpTotal = if (playerPreferences.showNextUpCard.get()) {
    playerPreferences.nextUpShowSeconds.get().coerceIn(0, 300)
  } else {
    0
  }
  val prefetchLead = if (playerPreferences.prefetchNextEpisode.get()) {
    playerPreferences.prefetchNextEpisodeSeconds.get().coerceIn(0, 300)
  } else {
    0
  }
  // 两件事都关、连倒计时也是 0 ⇒ 完全不盯，老行为。
  if (total <= 0 && nextUpTotal <= 0 && prefetchLead <= 0) {
    autoplayCountdownJob = null
    return
  }
    val startIndex = playlistIndex
  autoplayCountdownJob = lifecycleScope.launch {
    var prefetched = false
    while (kotlinx.coroutines.currentCoroutineContext().isActive) {
      kotlinx.coroutines.delay(500)
      // 用户自己切了集 / 退出了 / 在片尾取消了：这次盯梢作废
      if (playlistIndex != startIndex || isFinishing || autoplayCancelled) break
      val nextIdx = peekNextIndex()
      if (nextIdx == null && !viewModel.shouldRepeatPlaylist()) break // 没有下一集
      // 拖动进度条期间、以及松手后落点还没交还给播放器读数的这几拍，一律不作数。
      // 拖动期间 `time-pos` 只在预览关键帧之间跳，拿它算「距片尾还剩几秒」必然失真：
      // 手一滑到结尾就会被误判成「马上播完」，「下一个视频 N」在拖动过程中淡入。
      // 只收起卡片，不取消连播、不置 autoplayCancelled。
      if (viewModel.scrubTargetSec.value != null) {
        viewModel.hideAutoplayCards()
        continue
      }
      val left = wallClockSecondsToEnd() ?: continue
      // 预热：进入提前量窗口就打一次小流量 Range（每个会话只打一次）
      if (!prefetched && prefetchLead > 0 && left in 0.1..prefetchLead.toDouble()) {
        prefetched = true
        peekNextIndex()?.let { warmUpNextEpisode(it) }
      }
      // 下一集卡片：比倒计时早 nextUpTotal 秒出现。
      // 用户点过 × ⇒ 本集不再进入这个分支，交给下面的 else 分支确保它保持收起。
      if (nextUpTotal > 0 && !nextUpDismissed && left in 0.1..nextUpTotal.toDouble()) {
        if (viewModel.nextUpTitle.value == null) {
          viewModel.nextUpTitle.value = nextIdx?.let { playlistTitles.getOrNull(it) }
        }
        viewModel.nextUpVisible.value = true
      } else if (viewModel.nextUpVisible.value) {
        // 三种情况都收起来：用户叉掉了 / 往后拖出了窗口 / 设置里关了这一项
        viewModel.nextUpVisible.value = false
        viewModel.nextUpTitle.value = null
      }
      // 进入最后 total 秒：把卡片推出来，之后每 0.5 秒刷新一次，数字自然往下走
      if (total > 0 && left in 0.1..total.toDouble()) {
        if (viewModel.autoplayNextTitle.value == null) {
          viewModel.autoplayNextTitle.value = peekNextIndex()?.let { playlistTitles.getOrNull(it) }
        }
        viewModel.autoplayCountdown.value = kotlin.math.ceil(left).toInt().coerceAtLeast(1)
      } else if (total > 0 && left > total && viewModel.autoplayCountdown.value > 0) {
        // 用户往后拖了进度条：卡片收起来，等再次接近片尾再出现
        viewModel.autoplayCountdown.value = 0
        viewModel.autoplayNextTitle.value = null
      }
    }
  }
}

/**
 * 预热下一集：只发一个**很小的** Range 请求，拿到响应头就断开。
 *
 * ⚠️ 故意不用 `Cache-Control: no-cache` 之类 —— 让它落进 okhttp 的连接池 / DNS 缓存，
 *    这才是要的：切集时省掉 DNS + TCP + TLS 三次握手（高延迟网络上这才是主要耗时）。
 * ⚠️ 失败静默：预热本来就是锦上添花，绝不能弹提示打扰播放。
 */
private fun warmUpNextEpisode(index: Int) {
  val url = networkFilePaths.getOrNull(index)?.takeIf { it.startsWith("http") } ?: return
  lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
    runCatching {
      // ⚠️ 复用 [preloadHttpClient]，**不要**在这里新建客户端：
      // 预热的全部价值就在于「把 DNS / TCP / TLS 以及 keep-alive 连接留在池子里，
      // 切集时直接命中」。新建一个客户端等于每次都往一个随即被丢弃的池子里
      // 建立连接 —— 预热白做，还多烧一次握手。
      val req = okhttp3.Request.Builder()
        .url(url)
        .header("Range", "bytes=0-65535")
        .build()
      preloadHttpClient.newCall(req).execute().use { it.body?.close() }
    }
  }
}

/**
 * 距离本集播完还剩多少**真实**秒数（考虑倍速）。
 *
 * mpv 的 duration / time-pos 都是媒体时间，2 倍速下剩 10 秒片尾实际只要 5 秒就放完，
 * 所以要除以当前倍速，否则卡片会早一倍时间弹出来。
 */
private fun wallClockSecondsToEnd(): Double? {
  val duration = PlayerLib.getPropertyDouble("duration") ?: return null
  val position = PlayerLib.getPropertyDouble("time-pos") ?: return null
  val speed = PlayerLib.getPropertyDouble("speed") ?: 1.0
  if (duration <= 0 || speed <= 0) return null
  return (duration - position) / speed
}

/**
 * 播完一集时调用：默认直接切下一集（一秒都不等），
 * 除非用户刚才在卡片上点了「取消」——那就停在最后一帧，等他手动操作。
 *
 * 取消标记用完即清，只影响「这一集」，下一集重新给机会。
 */
private fun onPlaybackEndedAutoplay() {
  val cancelled = autoplayCancelled
  autoplayCancelled = false
  autoplayCountdownJob?.cancel()
  autoplayCountdownJob = null
  viewModel.autoplayCountdown.value = 0
  viewModel.autoplayNextTitle.value = null
  if (cancelled) return
  playNext()
}

/** 取消倒计时：卡片上的「取消」按钮，以及用户手动切集 / 退出时都要调用 */
private fun cancelAutoplayCountdown() {
  autoplayCountdownJob?.cancel()
  autoplayCountdownJob = null
  viewModel.autoplayCountdown.value = 0
  viewModel.autoplayNextTitle.value = null
  viewModel.nextUpVisible.value = false
  viewModel.nextUpTitle.value = null
}

  /**
   * 下一个要播的条目下标（不真的切过去，只用来提前取标题）。
   * 与 [playNext] 的判断保持一致：随机模式走 shuffledIndices，末位且整列表循环时回到开头。
   */
  private fun peekNextIndex(): Int? {
    if (playlist.isEmpty()) return null
    val effectiveSize = if (playlistTotalCount > 0) playlistTotalCount else playlist.size
    return if (viewModel.shuffleEnabled.value) {
      if (shuffledIndices.isEmpty()) generateShuffledIndices()
      val nextPosition = shuffledPosition + 1
      when {
        nextPosition <= shuffledIndices.size - 1 -> shuffledIndices.getOrNull(nextPosition)
        viewModel.shouldRepeatPlaylist() -> shuffledIndices.firstOrNull()
        else -> null
      }
    } else {
      when {
        playlistIndex < effectiveSize - 1 -> playlistIndex + 1
        viewModel.shouldRepeatPlaylist() -> 0
        else -> null
      }
    }
  }

  /**
   * 当前这一集对应的「记忆键」：列表播放按下标取，单文件播放用 intent 里那个。
   *
   * 取不到就返回 null，此时播放速度 / 音轨记忆整体跳过（本地播放就是这种情况）。
   */
  private fun currentSeriesKey(): String? =
    playlistSeriesKeys.getOrNull(playlistIndex) ?: singleSeriesKey

  /**
   * 当前这一集所属**剧**的名字；没有剧名时（电影 / 本地文件 / 音乐）退回 [fileName]。
   *
   * ⚠️ 仅供弹幕自动匹配使用 —— 它要搜的是整部番，不是某一集的标题。
   *
   * @param index 目标条目在队列里的下标
   */
  private fun danmakuMatchTitle(index: Int = playlistIndex): String {
    val series = playlistSeriesNames.getOrNull(index) ?: singleSeriesName
    return if (!series.isNullOrBlank()) series else fileName
  }

  /**
   * 通知弹幕状态机「现在是哪一集」。
   *
   * ## 为什么要封装
   *
   * 有两个时机需要通知：切集（[loadPlaylistItemInternal]）和**首次起播**
   * （[handleFileLoaded]，那条路径是 `playFile` 直通，不经队列装载）。
   * 两处的参数口径必须完全一致 —— 尤其是集号要用 [currentEpisodeIndex] 而不是队列下标，
   * 否则「从第 5 集点进详情页播放」会被当成第 1 集。
   *
   * ⚠️ 队列下标必须**显式传**：切集时调用方手里的 `index` 才是目标条目，
   * 而 `handleFileLoaded` 时 `playlistIndex` 已经更新过了。默认参数取 `playlistIndex`，
   * 两个时机都成立。
   *
   * @param index 目标条目在队列里的下标；默认当前正在播的那一条
   */
  private fun notifyDanmakuEpisodeChanged(index: Int = playlistIndex) {
    danmakuState?.onEpisodeChanged(
      currentSeriesKey(),
      danmakuMatchTitle(index),
      currentEpisodeIndex(index),
    )
  }

  /**
   * 当前这一条在**剧集里的真实集号（0-based）**，供弹幕「自动按当前集挑」使用。
   *
   * 弹幕面板手动选番时要按「当前是第几集」取那一集，而 [playlistIndex] 是队列下标 ——
   * 从第 5 集点播时队列只有 1 条，用下标会取成第 1 集。
   */
  fun currentEpisodeIndexForDanmaku(): Int = currentEpisodeIndex()

  /**
   * 当前这一条在**剧集里的真实集号（0-based）**，供弹幕匹配使用。
   *
   * 之所以不能直接用 [playlistIndex]：
   * - 从第 5 集点进详情页播放时，队列只有 1 条 ⇒ 下标 0 ⇒ 会被当成第 1 集；
   * - 单文件播放（`launchSingle`）根本没有队列，下标恒为 0。
   *
   * 优先用 intent 里下发的 Emby 原始序号（`S02E05` → `2005` → 2004）；
   * 拿不到（本地播放 / 网盘）才退回队列下标。
   *
   * @param index 要查的队列下标；默认取当前的 [playlistIndex]。
   */
  private fun currentEpisodeIndex(index: Int = playlistIndex): Int {
    val encoded = playlistEpisodeNumbers.getOrNull(index)?.takeIf { it.isNotBlank() } ?: return index
    val number = encoded.toIntOrNull() ?: return index
    // 编码是 season*1000 + episode：整除得季、取余得集。
    // 集号从 1 开始，转成 0-based 后再交给 DanmakuMatcher（它内部再 +1）。
    val episode = number % 1000
    return if (episode > 0) episode - 1 else index
  }

  /**
   * 当前这一条对应的「多版本名」（如 "1080P HEVC"）；不是多版本条目就返回 null。
   *
   * 供「更多 → 媒体信息」弹窗显示「现在播的是哪个版本」—— 不再拼进顶栏片名
   * （片名 + 版本名一长，标题栏会更挤）。
   * 读 [playlistIndex]（Compose 状态）⇒ 切集后会自动跟着换。
   */
  fun currentMediaSourceName(): String? =
    playlistMediaSourceNames.getOrNull(playlistIndex)?.takeIf { it.isNotBlank() }

  /**
   * 当前播放条目的 Emby 服务器 Id；不是 Emby 播放（本地文件 / 网盘）返回 null。
   */
  fun currentEmbyServerId(): Long? =
    intent
      .getLongExtra(
        app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_SERVER_ID,
        -1L,
      )
      .takeIf { it > 0 }

  /**
   * 当前播放条目的 Emby ItemId；不是 Emby 播放 / 解析不出来返回 null。
   *
   * ⚠️ ItemId 从 **mpv 当前的 `path`** 反查，不用 `playlistIndex` 索引 intent 里的
   * `emby_item_ids` —— 用户拖动过播放队列、或随机播放后，下标就与 intent 的原始
   * 顺序错位了（同一个坑见 [currentEmbyVersionProgressKey]）。
   */
  fun currentEmbyItemId(): String? {
    // ① 新 Intent 已到达但新文件还没 FILE_LOADED：mpv 的 `path` 仍是**上一条**（例如上一场
    //    的 STRM 视频）。此时只能信本次请求的 pending itemId，绝不能读旧 path。
    if (awaitingFileLoadForPendingEmby) {
      return pendingEmbyItemId?.takeIf { it.isNotBlank() }
    }
    // ② 首选：从 mpv 的 `path` 反查 —— 与队列顺序完全无关（换位 / 随机播放都不会错）
    app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter
      .parseItemIdFromPath(PlayerLib.getPropertyString("path"))
      ?.let { return it }
    // ③ 兜底：按当前下标取平行数组。
    //    什么时候会走到这里：开了「预解析直链」时 path 已经是 302 之后的真实地址
    //    （网盘域名 / 别的主机），里面根本没有 `/Videos/{id}/stream` 可反查；
    //    ISO 走本地 Range 代理时 path 是 127.0.0.1 的地址，同样反查不到。
    //    平行数组在换位 / 删除时同步维护（见 movePlaylistItem / removePlaylistItem），
    //    所以这条路径依然对得上当前这一条。
    return playlistItemIds.getOrNull(playlistIndex)?.takeIf { it.isNotBlank() }
      ?: pendingEmbyItemId?.takeIf { it.isNotBlank() }
  }

  /** 当前项发起播放时携带的媒体库 Id；未知或平行数组错位时返回 null。 */
  private fun currentEmbyLibraryId(): String? {
    val expectedSize = if (playlist.isEmpty()) 1 else playlist.size
    if (playlistLibraryIds.size != expectedSize) return null
    return playlistLibraryIds.getOrNull(playlistIndex)?.takeIf { it.isNotBlank() }
  }

  /**
   * 当前播放条目**实际在播的那个版本**的媒体源 Id；单版本 / 非 Emby 返回 null。
   *
   * ## 为什么优先按下标取
   *
   * 多版本连播时队列里**多个项共用同一个 ItemId**（同片 4K / 1080P），
   * `ItemId → MediaSourceId` 的 Map 只能记一份 —— 切到第二个版本后仍会读到第一个，
   * 于是按版本的进度键、在线字幕的版本参数全部指向错的那个源。
   * 队列下标是「正在播第几项」的唯一真相（换位 / 删除都同步维护这份平行数组），
   * 所以先按 [playlistIndex] 取，取不到才退回 Map（兼容没有平行数组的旧 intent）。
   */
  private fun updateEmbySubtitleTrackContext() {
    viewModel.setEmbySubtitleTrackContext(
      currentEmbyServerId()?.toString(),
      currentEmbyItemId(),
      currentEmbyMediaSourceId(),
    )
  }

  fun currentEmbyMediaSourceId(): String? =
    // ① 新文件尚未加载：严格使用本次请求显式带来的媒体源，不读旧 path 映射。
    if (awaitingFileLoadForPendingEmby) {
      pendingEmbyMediaSourceId?.takeIf { it.isNotBlank() }
    } else {
      // ② 只在「平行数组与队列等长」时按下标取：单条播放（launchSingle）时数组只有 1 项、
      //    而队列可能是随后自动生成的（N 项），那种情况下按下标取会张冠李戴。
      playlistMediaSourceIds
        .takeIf { playlist.isNotEmpty() && it.size == playlist.size }
        ?.getOrNull(playlistIndex)
        ?.takeIf { it.isNotBlank() }
        ?: currentEmbyItemId()
          ?.let { embyMediaSourceByItemId[it] }
          ?.takeIf { it.isNotBlank() }
        ?: pendingEmbyMediaSourceId?.takeIf { it.isNotBlank() }
    }

  /**
   * 从 intent 里取出「ItemId → 媒体源 Id」映射（多版本条目才有值）。
   *
   * intent 里 `emby_item_ids` 与 `emby_media_source_id` 是**同序同长**的两串，
   * 这里把它们 zip 成 Map；空串（该条没有多版本）直接丢掉，不入表。
   */
  private fun buildEmbyMediaSourceMap(intent: Intent): Map<String, String> {
    val ids =
      intent.getStringArrayListExtra(
        app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_ITEM_IDS,
      ).orEmpty()
    val sources =
      intent.getStringArrayListExtra(
        app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_MEDIA_SOURCE_ID,
      ).orEmpty()
    if (ids.isEmpty() || sources.isEmpty()) return emptyMap()
    return buildMap<String, String> {
      ids.forEachIndexed { index, id ->
        val source = sources.getOrNull(index)?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
        if (id.isNotBlank()) put(id, source)
      }
    }
  }

  /**
   * 当前播放条目的「按版本进度键」；非 Emby / 单版本 / 该条没选版本时返回 null。
   *
   * 键形状与详情页算的完全一致（同一份 [EmbyVersionProgress]），两个页面各算各的、
   * 不需要互通。详见该对象的注释：Emby 服务端的进度是按条目共享的，多版本条目只能本地分开记。
   *
   * ⚠️ 版本 Id 走 [currentEmbyMediaSourceId]（按下标优先），不能用 ItemId 查 Map：
   * 多版本连播时队列里多个项共用一个 ItemId，Map 只会给出第一个版本。
   */
  private fun currentEmbyVersionProgressKey(): String? {
    val serverId =
      intent.getLongExtra(
        app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_SERVER_ID,
        -1L,
      )
    if (serverId <= 0) return null
    val itemId = currentEmbyItemId() ?: return null
    val sourceId = currentEmbyMediaSourceId() ?: return null
    return app.marlboroadvance.mpvex.domain.emby.EmbyVersionProgress.key(serverId, itemId, sourceId)
  }

  /**
   * 切集后把记忆键同步给 ViewModel —— 用户在这一集里改的速度 / 音轨要记到「这一部剧」名下。
   */
  private fun refreshSeriesKey() {
    viewModel.seriesKey = currentSeriesKey()
  }

  /**
   * Emby 字幕自动挂载：发现服务端已识别的字幕 → 按语言偏好选择 → 取字节 → 挂到 mpv。
   *
   * ## 只在这条路径上生效
   *
   * `launch` 出来的，与播放主流程并行；内部所有失败都只写日志，**绝不打断播放**
   * （需求 9.6 / 十二.H）。真正的优先级判断在
   * [PlayerViewModel.autoLoadEmbySubtitle] 里（手动绑定 > 存档 > Emby 自动）。
   *
   * ## 为什么这里要自己解析 itemId / mediaSourceId
   *
   * 队列连播时 `playlistIndex` 已经指向新的一集，而 intent 里的三串数组是同序的；
   * [currentEmbyItemId] / [currentEmbyMediaSourceId] 已经处理了「换位 / 随机播放」
   * 造成的下标错位，直接用它们比在这里再推一遍可靠。
   */
  private suspend fun applyEmbyAutoSubtitle(sessionId: Long) {
    if (!viewModel.isSubtitleSessionCurrent(sessionId)) return
    val serverId = currentEmbyServerId() ?: return
    val itemId = currentEmbyItemId() ?: return
    val server =
      runCatching { embyRepository.getServer(serverId) }.getOrNull() ?: run {
        Log.w(TAG, "emby subtitle: server $serverId not found")
        return
      }
    val mediaSourceId = currentEmbyMediaSourceId()
    val applied =
      runCatching { viewModel.autoLoadEmbySubtitle(server, itemId, mediaSourceId, sessionId) }
        .onFailure { Log.e(TAG, "emby subtitle auto load failed: item=$itemId", it) }
        .getOrDefault(false)
    // 服务端没给出任何字幕 ⇒ 走「网络字幕兜底」（设置开启时才动作）
    if (!applied && viewModel.isSubtitleSessionCurrent(sessionId)) {
      maybeAutoFetchOnlineSubtitle(server, itemId, mediaSourceId, sessionId)
    }
  }

  /**
   * 无字幕兜底：检索网络字幕并按匹配阈值挂载。
   *
   * ## 为什么提示只覆盖两种结果
   *
   * 这次请求不是用户发起的，所以「检索无结果 / 站点失败」一律静默；
   * 真正需要告知的只有两种：**已经替他挂上了**（否则字幕凭空出现会很困惑），
   * 以及**有候选但不够准**（告诉他可以手动去面板挑）。
   */
  private suspend fun maybeAutoFetchOnlineSubtitle(
    server: EmbyServer,
    itemId: String,
    mediaSourceId: String?,
    sessionId: Long,
  ) {
    if (!viewModel.isSubtitleSessionCurrent(sessionId)) return
    if (!subtitlesPreferences.onlineAutoFetch.get()) return
    // 媒体库排除闸：被排除的库里任何视频都不向字幕源发请求。放在最前面，
    // 排除集合为空（默认全库生效）时直接放行，连 Ancestors 都不查。
    if (isLibraryExcludedFromOnlineFetch(server, itemId, mediaSourceId)) return
    // 画面上已经有字幕就不再兜底（服务端自动挂上 / 用户本集开过）
    if ((PlayerLib.getPropertyInt("sid") ?: -1) > 0) return
    // 中文字幕版本（文件名 / 路径带中字标记）本身就带字，别再去网络下载重复挂载。
    // 受「跳过中字版本网络字幕」开关控制；取 item 失败 / 无 Path 一律按「不是中字版」
    // 放行，不让网络抖动改变原有行为。
    if (isChineseSubtitleVersion(server, itemId, mediaSourceId)) return
    val result =
      runCatching { viewModel.autoFetchOnlineSubtitle(server, itemId, mediaSourceId, sessionId) }
        .onFailure { Log.w(TAG, "online subtitle auto fetch failed: item=$itemId", it) }
        .getOrNull() ?: return
    if (!viewModel.isSubtitleSessionCurrent(sessionId)) return
    if (result.message.isNotBlank()) {
      // ⚠️ 必须切主线程：本函数是 suspend，调用方可能在 `Dispatchers.IO` 上（队列连播那条
      //    路径就是），而 `Toast.makeText` 要求当前线程有 Looper，IO 线程没有 ⇒
      //    `NullPointerException: Can't toast on a thread that has not called Looper.prepare()`
      //    直接崩在起播阶段（1.6.82 的线上栈：PlayerActivity.maybeAutoFetchOnlineSubtitle）。
      //    不能改成 `viewModel.showToast`：它内部同样是裸 Toast，只是假设调用方在主线程。
      withContext(Dispatchers.Main.immediate) {
        android.widget.Toast
          .makeText(this@PlayerActivity, result.message, android.widget.Toast.LENGTH_SHORT)
          .show()
      }
    }
  }

  /** 优先用起播上下文里的媒体库 Id；旧入口才回退祖先链与媒体库根路径。 */
  private suspend fun isLibraryExcludedFromOnlineFetch(
    server: EmbyServer,
    itemId: String,
    mediaSourceId: String?,
  ): Boolean {
    val excluded = subtitlesPreferences.onlineFetchExcludedLibraries.get()
    if (excluded.isEmpty()) return false
    val prefix = "${server.id}:${server.userId}|"
    if (excluded.none { it.startsWith(prefix) }) return false

    val explicitLibraryId = currentEmbyLibraryId()
    val explicitHit = OnlineSubtitleLibraryScope.isExcluded(
      excludedKeys = excluded,
      serverId = server.id,
      userId = server.userId,
      libraryId = explicitLibraryId,
    )
    if (explicitHit) {
      Log.i(TAG, "library scope: item=$itemId library=$explicitLibraryId excluded=true source=launch")
      return true
    }
    if (!explicitLibraryId.isNullOrBlank()) {
      Log.i(TAG, "library scope: item=$itemId library=$explicitLibraryId excluded=false source=launch")
      return false
    }

    val knownIds =
      excluded.filter { it.startsWith(prefix) }.mapNotNull { key ->
        key.removePrefix(prefix).takeIf { it.isNotBlank() }
      }
    val anchorIds = resolveLibraryAnchorIds(server, itemId)
    val ancestorLibraryId = OnlineSubtitleLibraryScope.resolveLibraryId(anchorIds, knownIds.toSet())
    val ancestorHit = OnlineSubtitleLibraryScope.isExcluded(
      excludedKeys = excluded,
      serverId = server.id,
      userId = server.userId,
      libraryId = ancestorLibraryId,
    )
    if (ancestorHit) {
      Log.i(TAG, "library scope: item=$itemId library=$ancestorLibraryId excluded=true source=ancestor")
      return true
    }

    val item = runCatching { embyRepository.getItem(server, itemId) }.getOrNull()
    val libraries =
      runCatching { embyRepository.getVirtualFolders(server) }.getOrDefault(emptyList())
    val itemPath =
      item?.MediaSources?.firstOrNull { it.Id == mediaSourceId }?.Path
        ?: item?.Path
        ?: item?.MediaSources?.firstOrNull()?.Path
    val pathLibraryId = OnlineSubtitleLibraryScope.resolveLibraryIdByPath(
      itemPath = itemPath,
      libraries = libraries.mapNotNull { library ->
        library.Id?.let { OnlineSubtitleLibraryScope.LibraryRoot(it, library.Path) }
      },
    )
    val pathHit = OnlineSubtitleLibraryScope.isExcluded(
      excludedKeys = excluded,
      serverId = server.id,
      userId = server.userId,
      libraryId = pathLibraryId,
    )
    Log.i(
      TAG,
      "library scope: item=$itemId ancestor=$ancestorLibraryId path=$pathLibraryId " +
        "excluded=$pathHit known=$knownIds ancestors=${anchorIds.map { "${it.type}:${it.id}" }}",
    )
    return pathHit
  }

  /** 祖先链不可用时按 ParentId 上溯，保留普通文件夹节点供已知库 Id 匹配。 */
  private suspend fun resolveLibraryAnchorIds(
    server: EmbyServer,
    itemId: String,
  ): List<OnlineSubtitleLibraryScope.Anchor> {
    val ancestors =
      runCatching { embyRepository.getItemAncestors(server, itemId) }.getOrDefault(emptyList())
    if (ancestors.isNotEmpty()) {
      return ancestors.map { OnlineSubtitleLibraryScope.Anchor(id = it.Id.orEmpty(), type = it.Type) }
    }
    val chain = ArrayList<OnlineSubtitleLibraryScope.Anchor>()
    var cursor = runCatching { embyRepository.getItem(server, itemId) }.getOrNull()?.ParentId
    var guard = 0
    while (!cursor.isNullOrBlank() && guard < 8) {
      val parent = runCatching { embyRepository.getItem(server, cursor) }.getOrNull() ?: break
      chain += OnlineSubtitleLibraryScope.Anchor(id = parent.Id.orEmpty(), type = parent.Type)
      cursor = parent.ParentId
      guard++
    }
    return chain
  }

  /**
   * 当前播放项是不是「中文字幕版本」—— 用于网络字幕自动兜底前的一道闸。
   *
   * ## 为什么要加这道闸
   *
   * 媒体库页已经按 [ChineseSubtitleFilter] 给中字版本挂了丝带，那个判定只影响展示；
   * 但自动下载字幕走的是另一条链路，不看这个标记 —— 于是「文件名带 -C / 中字」的
   * 片子本身就带中文字幕，起播却还会去网络搜一条挂上来，画面叠两层字。
   * 这里复用**同一套**判定口径（同一配置、同一过滤器），命中就跳过自动兜底。
   *
   * ## 为什么只按当前播放版本的 Path 判
   *
   * 多版本条目（同一部片 1080p / 4K 两条源）的中字标记可能只写在其中一条上。
   * 只判 [mediaSourceId] 对应的那条源，避免「另一条源带中字、当前这条不带」时误跳过。
   * 定位不到那条源时退回顶层 Path（与媒体库口径一致）。
   *
   * ## 失败一律放行
   *
   * 取 item / 取路径失败、偏好为空、网络抖动 —— 全部返回 false（按「不是中字版」
   * 继续走原有兜底）。自动下载是可用性的锦上添花，不能因为这道探测把原功能弄丢。
   */
  private suspend fun isChineseSubtitleVersion(
    server: EmbyServer,
    itemId: String,
    mediaSourceId: String?,
  ): Boolean {
    // 开关关闭 ⇒ 不做这道判定，恢复「一律走网络兜底」的旧行为。
    if (!subtitlesPreferences.skipOnlineFetchForChineseVersion.get()) return false
    val marksRaw = browserPreferences.embyChineseSubtitleMarks.get()
    ChineseSubtitleFilter.configure(ChineseSubtitleMarks.fromJson(marksRaw))
    val item = runCatching { embyRepository.getItem(server, itemId) }.getOrNull() ?: return false
    val currentPath =
      if (!mediaSourceId.isNullOrBlank()) {
        item.MediaSources?.firstOrNull { it.Id == mediaSourceId }?.Path
          ?: item.Path
      } else {
        item.Path
      }
    val hit = ChineseSubtitleFilter.hitOfPath(currentPath)
    if (hit != null) {
      Log.i(TAG, "skip online subtitle auto fetch: Chinese subtitle version item=$itemId marker=${hit.marker}")
    }
    return hit != null
  }

  /**
   * 只**发现** Emby 字幕、不挂载。
   *
   * 用在「存档里已有具体字幕选择」的情况下：那条选择由 `applyRestoredSubtitleSelection`
   * 还原，自动策略不能推翻它；但字幕面板还是要能列出 Emby 认得哪些字幕 —— 否则用户在
   * 重看老片时打开面板看到的是一片空白，会以为服务端根本没有字幕。
   *
   * 选择结果同样会写进 `EmbySubtitleController.state`（面板据此显示「自动会选哪条」），
   * 只是不调用挂载。
   */
  private suspend fun applyEmbySubtitleDiscoveryOnly(sessionId: Long) {
    if (!viewModel.isSubtitleSessionCurrent(sessionId)) return
    val serverId = currentEmbyServerId() ?: return
    val itemId = currentEmbyItemId() ?: return
    val server =
      runCatching { embyRepository.getServer(serverId) }.getOrNull() ?: run {
        Log.w(TAG, "emby subtitle: server $serverId not found")
        return
      }
    val mediaSourceId = currentEmbyMediaSourceId()
    runCatching { viewModel.refreshEmbySubtitleList(server, itemId, mediaSourceId, sessionId) }
      .onFailure { Log.e(TAG, "emby subtitle discovery failed: item=$itemId", it) }
  }

  /**
   * 应用「本剧上次记住的播放速度 / 音轨」。
   *
   * 只在开关打开且有记忆键时生效；音轨按指纹匹配（见 [PlaybackMemory]），
   * 匹配不到就什么都不做，交给 TrackSelector 的默认语言逻辑。
   */
  private suspend fun applyRememberedPlaybackSettings(sessionId: Long) {
    if (!viewModel.isSubtitleSessionCurrent(sessionId)) return
    val key = currentSeriesKey()
    viewModel.seriesKey = key
    // b4 全局倍速记忆作为**兜底**：先套全局上次倍速，再让每剧记忆覆盖。
    // 顺序不能反 —— 每剧记忆优先级更高（同剧切集沿用本剧调过的速度）。
    if (playerPreferences.rememberGlobalSpeed.get()) {
      val last = playerPreferences.lastPlaybackSpeed.get()
      if (last > 0f) {
        runCatching { PlayerLib.setPropertyDouble("speed", last.toDouble()) }
      }
    }
    if (key.isNullOrBlank()) return
    if (playerPreferences.rememberSpeedPerSeries.get()) {
      val speed = PlaybackMemory.speedFor(playerPreferences, key)
      if (speed != null && speed > 0f) {
        runCatching { PlayerLib.setPropertyDouble("speed", speed.toDouble()) }
      }
    }
    if (playerPreferences.rememberAudioTrackPerSeries.get()) {
      val fingerprint = PlaybackMemory.audioFingerprintFor(playerPreferences, key)
      if (!fingerprint.isNullOrBlank()) {
        val trackId = PlaybackMemory.findAudioTrackId(fingerprint)
        if (trackId != null && trackId > 0) {
          runCatching { PlayerLib.setPropertyInt("aid", trackId) }
        }
      }
    }
    if (playerPreferences.rememberSubtitleTrackPerSeries.get() &&
      // 单片手动绑定是「精确选择」，剧集级指纹是「模糊偏好」—— 有绑定时让位。
      // 不让位的话，外挂 srt 的指纹（lang|codec，多半是 `|subrip`）很容易命中的是
      // 内嵌那条字幕，把用户亲手挑的那条顶掉。
      !viewModel.hasBoundSubtitle(viewModel.currentMediaTitle)
    ) {
      val fingerprint = PlaybackMemory.subtitleFingerprintFor(playerPreferences, key)
      if (!fingerprint.isNullOrBlank()) {
        val trackId = PlaybackMemory.findSubtitleTrackId(fingerprint)
        if (trackId != null && trackId > 0) {
          viewModel.selectSubtitleTrack(trackId, SubtitleSource.REMEMBERED, sessionId)
        }
      }
    }
  }

  /**
   * Handles end-of-file event by playing next in playlist if available, otherwise finishing activity if configured.
   *
   * @param isEof true if end of file reached
   */
  private fun handleEndOfFile(isEof: Boolean) {
    if (isEof) {
      // 定时关闭的「播完当前视频再停止」：到点时先把状态切成「等片尾」，走到这里就收口。
      // 必须排在最前面 —— 下面「单片循环」与「自动下一集」都会让播放继续下去，
      // 用户设的是「别放了」，不是「换一集接着放」。
      if (sleepTimer.onPlaybackEnded()) {
        Log.d(TAG, "sleep timer: stop at end of file")
        return
      }
      // 诊断埋点（v162）：EOF 时「停在哪儿」比「有没有 EOF」有用得多。
      // 若 `pos` 比 `duration` 小了明显一截，这条流是**被提前掐断**的
      // （代理/上游的问题，不是片子真播完了）—— 见 NetworkStreamingProxy.ResumableStream。
      PlayerDiagLog.log(
        "eof",
        "pos=${PlayerLib.getPropertyDouble("time-pos")} " +
          "duration=${PlayerLib.getPropertyDouble("duration")}",
      )
      // Check if we should repeat the current file
      if (viewModel.shouldRepeatCurrentFile()) {
        PlayerLib.command("seek", "0", "absolute")
        viewModel.unpause()
        return
      }

      // Handle playlist playback
      if (playlist.isNotEmpty()) {
        // 走 hasNext() 而不是内联比较 playlist.size：窗口化加载时队列只装了一段，
        // 真实总数在 playlistTotalCount 里，用 size 判断会把「还有下一集」误判成结束。
        val hasNextItem = hasNext()

        // Check if autoplay next video is enabled
        val autoplayEnabled = playerPreferences.autoplayNextVideo.get()
        // 整列表循环 == 永远有"下一集"（playNext 内部会把末尾接回开头）
        val repeatPlaylist = viewModel.shouldRepeatPlaylist()

        if (repeatPlaylist || (hasNextItem && autoplayEnabled)) {
          // 卡片在片尾倒数阶段已经弹过了，这里直接切，不再多等；
          // 只有用户在卡片上点过「取消」才会停住不动。
          onPlaybackEndedAutoplay()
        } else if (!hasNextItem && playerPreferences.closeAfterReachingEndOfVideo.get()) {
          // 只有"真的没有下一集可播"时才退出播放器（整个队列/单文件播放结束）。
          // autoplay 关闭但队列里还有后续时，属于"等用户手动切"，不能算播放结束，
          // 因此停住而不是退出 —— 否则会和"自动下一集"抢同一段判断。
          // isReady 兜底：从来没真正起播过（例如备用内核打开失败）时不能退出，
          // 否则表现就是"进播放器转两下就被踢回上一页"。
          if (isReady) finishAndRemoveTask()
        }
        // 其余情况（autoplay 关 且 队列还有后续）：停在当前视频，等用户手动切集
      } else {
        // Single video playback (no playlist)
        // 同样要求真的起播过：备用内核打开失败时不能把用户踢回上一页。
        if (playerPreferences.closeAfterReachingEndOfVideo.get() && isReady) {
          finishAndRemoveTask()
        }
      }
    }
  }

  /** 时长看守协程（每片一份，换片即取消） */
  private var durationWatchdogJob: Job? = null

  /**
   * 时长看守：mpv 报的时长**不可信**时，用别的来源把它救回来（v163 起，v164 扩到「报小了」）。
   *
   * ## mpv 在 `.mts` 上会怎么坏
   *
   * MPEG-TS **没有内嵌索引**，时长只能靠「seek 到文件尾、读最后一个 PTS」算。取流层
   * 一旦不能随机读取（或读到的那一段不是真尾部），mpv 的 `duration` 有两种坏法：
   *  · **恒为 0** ⇒ 进度条 00:00、拖不动；
   *  · **报一个很小的值** ⇒ 播到 15 秒了总时长还写着 8 秒，进度条一开就顶到 100%。
   *
   * ## 判据只认物理事实
   *
   * 不再按「mpv 报 0 才探」这种窄条件，而是每秒看一眼：
   * **已经播到的位置 > 声称的总时长 + 1s，且还没到 EOF** ⇒ 这个时长一定是错的。
   * 位置超过总时长是不需要讨论的矛盾，任何估算都解释不了它；
   * 反过来，播放正常推进、位置始终落在总时长之内，就当它是对的，立刻收工。
   *
   * ## 两条后备来源（按可信度排序）
   *
   *  ① [getVideoDurationFromUri] → `MediaMetadataRetriever`：**与 GSY 同源**
   *     （ExoPlayer / MediaExtractor 用「文件长度 ÷ 平均码率」估算，不需要 seek），
   *     GSY 显示多少这里就探到多少。用户认 GSY 的值，那就照它的口径来。
   *  ② 兜底再兜底：`file-size × 8 ÷ (video-bitrate + audio-bitrate)` ——
   *     用 mpv 自己报的码率反推。VBR 会有偏差，但量级一定对，
   *     比「播到 15 秒总时长 8 秒」强得多。
   *
   * ⚠️ 两条都要求结果 **大于已经播过的位置**（否则就是又一次同样的错），探不到就下一轮再来
   * （多播几秒后码率估得更准），最多 [MAX_DURATION_PROBES] 轮。
   * ⚠️ 探到 0 / 探不到 / 真直播 ⇒ 什么都不写，UI 如实显示，绝不编一个假时长出来。
   */
  private fun startDurationWatchdog() {
    durationWatchdogJob?.cancel()
    // 换片先清：不清的话新片会顶着上一部片的时长画进度条
    viewModel.resetProbedDuration()
    durationWatchdogJob =
      lifecycleScope.launch {
        var attempts = 0
        while (true) {
          delay(DURATION_WATCHDOG_INTERVAL_MS)
          if (PlayerLib.getPropertyBoolean("eof-reached") == true) return@launch
          val pos = PlayerLib.getPropertyDouble("time-pos") ?: continue
          val mpvDuration = PlayerLib.getPropertyDouble("duration") ?: 0.0
          // 每秒把 mpv 当前值喂回 ViewModel（v179）：
          //  ① 换片时 `resetProbedDuration` 会清掉 `_preciseDuration`，而 StateFlow
          //     不会因为「值没变」重发 ⇒ 只能靠这条轮询把时长补回去；
          //  ② 顺带走一遍「离谱值」闸门（见 `PlayerViewModel.acceptMpvDuration`）。
          if (mpvDuration > 0.0) viewModel.acceptMpvDuration(mpvDuration)
          val effective = viewModel.effectiveDurationSeconds().toDouble()

          // ── 判据（三个，都只认事实）──
          //  · overflow：**有时长，但已播位置跑出去了** ⇒ 这个时长一定是错的。
          //    注意「8 秒 vs 播到 15 秒」这种值在起播头一两秒看是**自洽的**
          //    （位置 1s < 8s），所以**绝不能一自洽就收工**，必须一直盯着。
          //  · missing：**根本没有时长**，且已经播过起步宽限 ⇒ 该探了。
          //  · oversize：**时长比这份文件物理上能装下的还大一个量级** ⇒ 巨值（v179）。
          //    这条专治「放着放着变成几百小时」：overflow 在巨值面前永远不会触发
          //    （几小时的位置追不上几百小时），必须有这道独立的门。
          val overflow = effective > 0.0 && pos > effective + DURATION_WATCHDOG_TOLERANCE_SEC
          val missing = effective <= 0.0 && pos >= DURATION_PROBE_GRACE_SEC
          val oversize = effective > 0.0 && isDurationOversized(effective)
          if (!overflow && !missing && !oversize) continue
          if (attempts >= MAX_DURATION_PROBES) return@launch
          attempts++

          // 探到的值至少要大于已播位置，否则就是把同一个错再犯一次
          val floor = maxOf(pos, DURATION_PROBE_GRACE_SEC)
          // ⚠️ 只有 overflow / oversize 才「证伪」mpv：missing 时 mpv 只是**还没算出来**，
          // 它稍后报出的真值仍然更可信，不能提前把它钉死在探针值上。
          val kind =
            when {
              overflow -> "overflow"
              oversize -> "oversize"
              else -> "missing"
            }
          if (overflow || oversize) viewModel.markDurationUntrusted()
          val probed = probeDurationSeconds(floor)
          if (probed != null) {
            viewModel.applyProbedDuration(probed)
            dipLog(
              "duration-probe",
              "applied=${probed}s floor=$floor mpv=$mpvDuration pos=$pos kind=$kind",
            )
          } else {
            dipLog(
              "duration-probe",
              "failed floor=$floor mpv=$mpvDuration pos=$pos kind=$kind",
            )
          }
        }
      }
  }

  /**
   * 声称的时长是否**大得离谱**（v179）。
   *
   * 判据只有一条：`file-size × 8 ÷ (视频码率 + 音频码率)` 是这份文件**物理上**
   * 能装下的时长，声称值超过它的 [DURATION_OVERSIZE_FACTOR] 倍就不是估算误差能解释的。
   *
   * 为什么需要这条独立的门：mpv 的 `duration` 不是「报出来就定死」的属性。TS /
   * 直播录制这类容器没有内嵌索引，时长靠「seek 到尾部读最后一个 PTS」算，那次 seek
   * 一旦落在坏包上、或上游给的 `Content-Length` 是错的，它会重算出荒唐的值。
   * 而 overflow 判据是「位置超过时长」，在「时长几百小时」面前永远不成立 ⇒
   * 巨值一旦写进去就再也不会被推翻，进度条右端一直挂着几百小时。
   *
   * 拿不到 `file-size` 或码率时返回 false（不猜）：直播 / 长度未知的流本来就没有
   * 「能装下多少」这回事，交给 overflow 判据。
   */
  private fun isDurationOversized(claimedSeconds: Double): Boolean {
    val size = runCatching { PlayerLib.getPropertyDouble("file-size") ?: 0.0 }.getOrDefault(0.0)
    if (size <= 0.0) return false
    val bitrate =
      runCatching {
        (PlayerLib.getPropertyDouble("video-bitrate") ?: 0.0) +
          (PlayerLib.getPropertyDouble("audio-bitrate") ?: 0.0)
      }.getOrDefault(0.0)
    if (bitrate <= 0.0) return false
    val capacity = size * 8.0 / bitrate
    return capacity > 0.0 && claimedSeconds > capacity * DURATION_OVERSIZE_FACTOR
  }

  /**
   * 探一条「可信时长」（秒），要求结果大于 [floorSeconds]。
   *
   * 两条来源、按可信度排序，理由见 [startDurationWatchdog]。返回 null = 都没探到，
   * 调用方会隔一秒再来（多播几秒，码率就估得更准）。
   */
  private suspend fun probeDurationSeconds(floorSeconds: Double): Float? {
    // ① 与 GSY 同源：Android 原生解析
    val uri = getCurrentPlayingUri()
    if (uri != null) {
      val ms =
        withContext(Dispatchers.IO) {
          runCatching { getVideoDurationFromUri(uri) }.getOrDefault(0L)
        }
      val seconds = ms / 1000.0
      dipLog("duration-probe", "src=mmr value=${seconds}s floor=$floorSeconds uri=${redactUrlSecrets(uri.toString())}")
      if (seconds > floorSeconds) return seconds.toFloat()
    }
    // ② 用 mpv 自己报的码率反推（TS 没有索引时这是唯一还算靠谱的口径）
    val size = runCatching { PlayerLib.getPropertyDouble("file-size") ?: 0.0 }.getOrDefault(0.0)
    val bitrate =
      runCatching {
        (PlayerLib.getPropertyDouble("video-bitrate") ?: 0.0) +
          (PlayerLib.getPropertyDouble("audio-bitrate") ?: 0.0)
      }.getOrDefault(0.0)
    if (size > 0.0 && bitrate > 0.0) {
      val seconds = size * 8.0 / bitrate
      dipLog("duration-probe", "src=bitrate value=${seconds}s size=$size bitrate=$bitrate floor=$floorSeconds")
      if (seconds > floorSeconds) return seconds.toFloat()
    }
    return null
  }

  /** 诊断日志的短别名：只在设置里开「详细日志」时才落盘。 */
  private fun dipLog(
    tag: String,
    message: String,
  ) {
    runCatching { PlayerDiagLog.log(tag, message) }
  }

  /**
   * Observer callback for MPV property changes (MPVNode values).
   *
   * This method is called when an MPV property (with MPVNode value) changes.
   * Extend this method to handle properties as needed.
   *
   * @param property The property name that changed
   * @param value The new MPVNode value
   */
  internal fun onObserverEvent(
    property: String,
    value: MPVNode,
  ) {
    // Currently no MPVNode properties are handled
  }

  /**
   * Observer callback for MPV property changes (Double values).
   *
   * This method is called when an MPV property (with Double value) changes.
   * Extend this method to handle properties as needed.
   *
   * @param property The property name that changed
   * @param value The new Double value
   */
  internal fun onObserverEvent(
    property: String,
    value: Double,
  ) {
    // Handle Double properties
    when (property) {
      "video-params/aspect" -> {
        // Safety check: don't access MPV during cleanup（Exo 内核下 mpv 从未初始化，只查 isFinishing）
        if (isFinishing) return
        if (engineKind == EngineKind.MPV && (!mpvInitialized || player.isExiting)) return

        val aspect = currentVideoAspect()
        Log.d(TAG, "video-params/aspect changed: $aspect")
        pipHelper.updatePictureInPictureParams()
        // Update orientation when video aspect ratio changes (fixes Video orientation mode)
        // BUT: Don't update if aspect is being overridden (stretch/custom aspect mode)
        // to prevent infinite orientation switching loop
        val aspectOverride = PlayerLib.getPropertyDouble("video-aspect-override") ?: -1.0
        if (playerPreferences.orientation.get() == PlayerOrientation.Video &&
            aspect != null &&
            aspectOverride <= 0.0
        ) {
          // 仅首帧按宽高比设一次；之后冻结，切集不翻转（与 handleFileLoaded / w·h 处理器共用标记）
          if (!videoParamsOrientationHandled) {
            setOrientation()
            videoParamsOrientationHandled = true
          }
        }
      }
    }
  }

  /**
   * Observer callback for MPV property changes (String values).
   *
   * This method is called when an MPV property (with String value) changes.
   * Extend this method to handle properties as needed.
   *
   * @param property The property name that changed
   * @param value The new String value
   */
  internal fun onObserverEvent(
    property: String,
    value: String,
  ) {
    // Currently no String properties are handled
  }

  /**
   * Observer callback for MPV property changes (no value parameter).
   * Handles properties with no value parameter.
   *
   * @param property The property name that changed
   */
  internal fun onObserverEvent(property: String) {
    // Currently no properties use this signature
  }

  /**
   * Handles MPV core events such as file loaded and playback restart.
   *
   * Called by the player when critical playback events occur.
   *
   * @param eventId The MPV event ID
   */
  internal fun event(
    eventId: Int,
    data: MPVNode? = null,
  ) {
    when (eventId) {
      MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
        playbackFileGeneration++
        // 新文件已经真正加载进 mpv：path 现在属于当前条目，待加载窗口结束。
        awaitingFileLoadForPendingEmby = false
        directOutputFallbackApplied = false
        // 文件已经打开 ⇒ 起播看门狗收摊（它判的就是「到点还没 FILE_LOADED」）
        startupWatchJob?.cancel()
        startupWatchJob = null
        stallWatchJob?.cancel()
        stallWatchJob = null
        stallRecoveryAttempts = 0
        handleFileLoaded()
        isReady = true
        // 文件刚起来、画面还什么都没有 ⇒ 重新显示加载层。
        // ⚠️ 必须在每次 loadfile 后复位：`isReady` 换片时不会清零，
        //    拿它当加载判据会导致「只有第一集有加载动画」。
        viewModel.onLoadingNewFile()

        // 换片：track-list 此刻已就绪 ⇒ 先判 DV Profile 5（硬解颜色修正）。
        // ⚠️ 这里必须传 settled = false：此刻还没上屏，`video-params/gamma` 也没稳，
        //    这次判定必然读成 SDR。以前照这个结论去切 Window 色彩模式，等于每换一集
        //    都先切 DEFAULT、首帧后再切回 HDR —— 两次窗口重配都在画面已出之后，
        //    表现为「播两秒跳回第一帧」。色彩模式现在只由首帧后那次 apply 收敛。
        PlaybackColorPolicy.apply(this, decoderPreferences, settled = false)
        handleDirectOutputCodecCompatibility()
      }

      MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
        player.isExiting = false
        if (!isReady) {
          isReady = true
        }
        // 首帧已经上屏 ⇒ 撤掉「出画面前」的加载层。
        // 判据为什么用这个事件而不是 vo-configured，见 PlayerViewModel.firstFrameRendered 的注释。
        viewModel.onFirstFrameRendered()
        updateRecentlyPlayedDurationIfAvailable()
        watchSteadyState()
        startStallWatchdog()

        // 首帧出来后 video-params（gamma / sig-peak）才可读 ⇒ 这里才是
        // 「要不要让系统切进 HDR 显示模式」的正式判定时机（settled = true）。
        PlaybackColorPolicy.apply(this, decoderPreferences, settled = true)
      }

      MPVLib.MpvEvent.MPV_EVENT_END_FILE -> handleEndFileWithError(data)
    }
  }

  /**
   * `mediacodec_embed` 只能显示 MediaCodec 直接输出的硬解帧。
   *
   * 自动硬解+模式的 `hwdec=mediacodec,no` 会在编码不支持硬解时退到 FFmpeg 软解，
   * 但如果仍留在 `mediacodec_embed`，软解帧没有可用的视频输出路径，冷门格式就会黑屏。
   * 已知不在硬解白名单中的编码在首帧前直接改用 GPU 输出；另设一个短看守，处理设备
   * 声称支持但实际未能启动 MediaCodec 的编码。
   */
  private fun handleDirectOutputCodecCompatibility() {
    if (!decoderPreferences.isDirectOutput()) return

    val generation = playbackFileGeneration
    val codec = runCatching { PlayerLib.getPropertyString("video-codec") }.getOrNull()
    if (requiresSoftwareVideoOutput(codec)) {
      switchDirectOutputToGpu(codec, "codec-not-hwdec")
      return
    }

    lifecycleScope.launch {
      delay(DIRECT_OUTPUT_CODEC_WATCHDOG_MS)
      if (isFinishing || isDestroyed || generation != playbackFileGeneration) return@launch
      if (viewModel.firstFrameRendered.value) return@launch
      if (!decoderPreferences.isDirectOutput()) return@launch

      val currentVo = runCatching { PlayerLib.getPropertyString("current-vo") }.getOrNull()
      val hwdec = runCatching { PlayerLib.getPropertyString("hwdec-current") }.getOrNull()
      val currentCodec = runCatching { PlayerLib.getPropertyString("video-codec") }.getOrNull()
      if (currentVo == "mediacodec_embed" &&
        !hwdec.orEmpty().startsWith("mediacodec") &&
        !currentCodec.isNullOrBlank()
      ) {
        switchDirectOutputToGpu(currentCodec, "hardware-decoder-unavailable")
      }
    }
  }

  private fun switchDirectOutputToGpu(codec: String?, reason: String) {
    if (directOutputFallbackApplied) return
    directOutputFallbackApplied = true

    val hwdec = runCatching { PlayerLib.getPropertyString("hwdec-current") }.getOrNull()
    val renderer = if (decoderPreferences.gpuNext.get()) "gpu-next" else "gpu"
    // 运行期写 vo / hwdec ⇒ mpv 重建视频链 ⇒ 从上一条关键帧重新解码。
    // `file-loaded` 阶段还没画面（before≈0，回位逻辑自动跳过），但看门狗那条路径是
    // 播着播着才进来的 —— 那时不把位置还回去，画面就会倒回去一段。
    val before = runCatching { PlayerLib.getPropertyDouble("time-pos") }.getOrNull()
    // 先切到能接收软解帧的 renderer，再保留硬解优先并允许软解兜底。
    PlayerLib.setPropertyString("vo", renderer)
    PlayerLib.setPropertyString("hwdec", "mediacodec-copy,no")
    PlaybackColorPolicy.restorePositionAfterChainChange(this, before, "vo/hwdec 直出回退")

    val detail = "codec=${codec ?: "?"} reason=$reason oldHwdec=${hwdec ?: "?"} newVo=$renderer"
    PlayerDiagLog.forceLog("direct-output-fallback", detail)
    android.widget.Toast.makeText(
      this,
      "当前编码无法使用直出硬解，已切换兼容渲染路径",
      android.widget.Toast.LENGTH_LONG,
    ).show()
  }

  /**
   * mpv 放弃了这个文件（`end-file` 且原因是出错）。
   *
   * ## 为什么需要它
   *
   * 损坏的本地视频有一个非常尴尬的中间态：容器头是好的（mpv 认得出格式、也愿意打开），
   * 但解复用读到坏包就再也出不来画面，于是 mpv 发一条 `end-file(reason=error)` 收摊。
   * 我们原来对这个事件**什么都不做** ⇒ 界面上既没有画面也没有提示，加载层一圈一圈
   * 转到天荒地老，用户只能以为 App 卡死了。
   *
   * 现在把它翻成那张 [PlaybackErrorCard]：告诉用户「文件坏了」，并给出「重试 / 返回」。
   *
   * ## 为什么两道闸
   *
   *  ① **只认 `reason=error`**：`eof`（正常播完，走 `eof-reached`）、`stop` / `quit`
   *     （退出播放页）、`redirect`（换片）都不是失败，误报会天天弹卡片。
   *  ② **只在这一条一帧都没出过时才弹**：已经出过画面的文件半路挂掉属于「播放中断」，
   *     那是另一个问题；这里只负责「打不开」。
   *
   * ⚠️ `reason` 的节点形态由 libmpv 的 JNI 层拼出来，字符串 / 整数两种都见过 ⇒ 两种都认，
   *    认不出来就当没发生（宁可少弹一张卡，也不能把正常播放判成失败）。
   */
  private fun handleEndFileWithError(data: MPVNode?) {
    if (isFinishing || isDestroyed) return
    if (engineKind != EngineKind.MPV) return

    val reasonNode = runCatching { data?.asMap()?.get("reason") }.getOrNull()
    val reasonText = runCatching { reasonNode?.asString() }.getOrNull()
    val reasonInt = runCatching { reasonNode?.asInt() }.getOrNull()
    // mpv_end_file_reason: EOF=0, STOP=2, QUIT=3, ERROR=4, REDIRECT=5
    val failed = reasonText?.contains("error", ignoreCase = true) == true || reasonInt == 4L
    // 认不出形态时留一条诊断，下次有用户报「文件坏了没提示」能直接对上
    dipLog(
      "end-file",
      "reason=${reasonText ?: reasonInt} failed=$failed " +
        "firstFrame=${viewModel.firstFrameRendered.value} node=${runCatching { data?.toJson() }.getOrNull()}",
    )
    if (!failed) return
    if (viewModel.firstFrameRendered.value) return

    // ⚠️ 「打不开」有两种完全不同的原因，给的处置建议也不同（v341）：
    //   · **文件本身坏了**（容器头能认、读到坏包解不出帧）；
    //   · **根本没连上**（反代 / 上游挂掉、地址过期、超时）—— 这是远端源最常见的形态。
    // 判据用 `end-file` 里的 `error` 字符串（libmpv 会带一句 "Failed to open http://…" /
    // "HTTP error 500" / "Connection timed out" 之类）。读不到就退回「损坏」那套文案 ——
    // 宁可措辞保守，也不要把「连不上」说成「文件坏了」。
    val errorText = runCatching { data?.asMap()?.get("error")?.asString() }.getOrNull()
    val transportHints = listOf(
      "http error",
      "connection",
      "timed out",
      "timeout",
      "could not resolve",
      "network is unreachable",
      "failed to open http",
    )
    val looksLikeTransport = errorText != null &&
      transportHints.any { errorText.contains(it, ignoreCase = true) }

    if (looksLikeTransport) {
      viewModel.showPlaybackError(
        "没能从服务器取到这个视频（连接失败或服务端出错）。\n" +
          "可以重试一次；如果一直这样，请检查服务器 / 反代是否正常。",
      )
      return
    }

    viewModel.showPlaybackError(
      "这个文件的内容可能已经损坏：播放内核连一帧画面都没能解出来。\n" +
        "可以重试一次，或者换一份文件；也可以在设置里改用 GSY 内核再试。",
    )
    return
  }

  /**
   * Handles the file loaded event from MPV.
   * Initializes playback state, loads saved playback data, restores custom settings,
   * applies user preferences, and sets up metadata and media session.
   */
  private fun handleFileLoaded() {
    // 文件真的起来了 ⇒ 之前那次「无法播放」的判定作废（可能是地址临时过期，
    // 重试后拿到了新的直链）。不清的话错误卡片会一直压在画面上。
    viewModel.clearPlaybackError()

    // ── 诊断埋点（v162）：「这次打开到底拿到了什么」──
    // `.mts` / MPEG-TS 这类容器**没有内嵌索引**，时长完全取决于「能不能 seek 到尾部
    // 读最后一个 PTS」。若这一行里 `format=mpegts` 而 `duration` 明显偏小、
    // `seekable=false`，那就说明是取流层没能随机读取（代理回的长度不对 / 上游不支持
    // Range），而不是进度条算错了 —— 一眼就能分清该修哪边。
    // 只在设置里开「详细日志」时落盘（关着时 PlayerDiagLog 直接短路）。
    PlayerDiagLog.log(
      "file-loaded",
      "format=${PlayerLib.getPropertyString("file-format")} " +
        "duration=${PlayerLib.getPropertyDouble("duration")} " +
        "size=${PlayerLib.getPropertyDouble("file-size")} " +
        "seekable=${PlayerLib.getPropertyBoolean("seekable")}",
    )

    // 时长看守（v163 起，v164 扩到「报小了」）：mpv 的 duration 不可信时用原生解析顶上。
    // ⚠️ 必须在**每次** file-loaded 都调：换片要清掉上一部片的兜底值。
    startDurationWatchdog()

    // Extract fileName from intent only if not already set
    // This preserves fileName set in onNewIntent or onCreate
    if (fileName.isBlank()) {
      fileName = getFileName(intent)
      // Ensure fileName is not blank - use a fallback if necessary
      if (fileName.isBlank()) {
        fileName = intent.data?.lastPathSegment ?: "Unknown Video"
      }
      mediaIdentifier = getMediaIdentifier(intent, fileName)
    } else if (mediaIdentifier.isBlank()) {
      // If fileName was already set, but mediaIdentifier is missing, set it for safety
      mediaIdentifier = getMediaIdentifier(intent, fileName)
    } else if (networkFilePaths.isNotEmpty()) {
      // 网络队列连播：换片后必须按当前下标重算进度键（getMediaIdentifier 内部
      //    会取 networkFilePaths[playlistIndex]），否则第二片起存/取进度都落在
      //    第一片头上。单文件播放（networkFilePaths 为空）不走这里，行为不变。
      mediaIdentifier = getMediaIdentifier(intent, fileName)
    }

    // Start media notification service (like YouTube - always show notification)
    // 服务经由 PlayerLib 门面驱动，mpv / Exo 内核都能用（Exo 下缩略图为空，其余一致）
    startBackgroundPlayback()

    // Reset AB loop values when video changes
    viewModel.clearABLoop()

    // 换片了：网速采样的基线（fw-bytes 增量）与平滑历史一并清掉，
    // 否则新片开头那一秒会把上一条的缓冲量算进来，速度显示跳变
    MpvNetSpeedSampler.reset()

    // 进度条上的「已缓存区间」同理：上一条的缓存段不能留在新一集的进度条上
    // （换片瞬间新文件的 demux 缓存还没建立，会读到上一条残留的 cache-start/end）。
    PlayerCacheWindow.reset()

    // 落盘缓存超限清理（清单 #18）**不在这里做**。
    // 这里已经是 `file-loaded`：mpv 正在往这个文件的缓存目录里写数据，此时
    // `MpvDiskCache.trimIfNeeded` 会 `deleteRecursively()` 整个目录 —— 删掉 mpv 正在写的
    // 文件，表现为「新一集开头卡住 / 缓存失效 / 位置读数乱跳」。它已改到
    // 每次开新文件**之前**执行（见 [trimDiskCacheBeforeLoad]）。

    val subtitleSession = viewModel.beginSubtitleSession()
    restoredSubtitleSelections.clear()
    setIntentExtras(intent.extras)

    // ── 弹幕：文件真正加载完成时补一次「换集」通知 ──
    // ⚠️ 首次起播**不走** [loadPlaylistItemInternal]：`onCreate` 里是直接
    //   `player.playFile(uri)`（见 L695），那条路径不会通知弹幕状态机。
    //   于是 `pendingTitle` 一直是空串 —— 线上日志里 `setEnabled(true)：pending=""`、
    //   `弹幕灌数据：… key=` 就是这么来的：
    //   ① 自动匹配永远拿不到片名，弹幕只能靠手动搜番；
    //   ② 「打开开关时补拉」这条兜底路径永远死在「还没拿到片名」上。
    // 放在这里的理由：此刻 `fileName` 已经定稿（上面刚处理完）、`playlistIndex`
    // 指向正确的一条、intent 里的剧集键也都在。切集时 [loadPlaylistItemInternal]
    // 已经通知过一次，这里再通知一次是**幂等**的（同一 key 不会重新拉）——
    // 因为只有 `episodeKey` 变了引擎才重建，网络请求也只在自动匹配时发一次。
    // ⚠️ 用 `playlistIndex` 而不是 0：单条播放时它是 0，队列播放时它已被切集流程更新。
    notifyDanmakuEpisodeChanged(playlistIndex)

    // mpv 已经换成新文件：轨道列表重建了，外挂字幕跟踪表必须跟着清。
    // 不清的话恢复流程会以为「这条字幕已经加过了」而跳过，字幕就再也加不回来。
    viewModel.resetExternalSubtitles()

    // 先落媒体标题、再进下面的恢复流程 —— 顺序很关键：
    // 1) setMediaTitle 会 clear() 外挂字幕列表。若它排在外挂字幕恢复**之后**，刚恢复的记录
    //    会被抹掉 → 退出时保存成空 → 下次打开无从恢复。这正是「外挂字幕记不住」的根因之一。
    // 2) 它还负责把 zoom / pan 归零，也必须早于 applyPlaybackState 里的 zoom 恢复。
    // Don't force media-title for m3u/m3u8 streams - let MPV provide it
    if (!isCurrentStreamM3U()) {
      PlayerLib.setPropertyString("force-media-title", fileName)
      viewModel.setMediaTitle(fileName)
      updateEmbySubtitleTrackContext()
      viewModel.restoreLocalSubtitleSources()
    }

    // 外挂 Intent 会启动异步加载；必须等新媒体会话与标题跟踪表建好后再发。
    intent.extras?.let(::addSubtitlesFromExtras)

    lifecycleScope.launch(Dispatchers.IO) {
      // Load playback state. 这几步的**顺序**是外挂字幕能记住的关键：
      // 1) loadVideoPlaybackState 里会把存档中的外挂字幕加回 mpv，并等轨道真正挂上；
      // 2) 「同名外挂字幕自动加载」与 TrackSelector 并行跑（网络目录列举可能很慢，
      //    不能挡住音轨偏好等其他恢复步骤）；有存档时不抢选择（autoSelectFirst = false）；
      // 3) 等自动加载也挂完，最后才把存档里的字幕选择套一次 —— 此时所有字幕轨都已就位。
      // Load playback state (will skip track restoration if preferred language configured)
      val hasState = loadVideoPlaybackState(fileName, subtitleSession)

      val autoloadJob = launch { autoloadMatchingSubtitles(autoSelectFirst = !hasState, subtitleSession) }

      // Apply track selection logic (defaults only apply when no saved state)
      trackSelector.onFileLoaded(
        hasState = hasState,
        selectSubtitle = { id ->
          viewModel.selectSubtitleTrack(id, SubtitleSource.AUTOLOAD, subtitleSession)
        },
        isSubtitleIgnored = viewModel::isSubtitleTrackIgnored,
      )

      // 「每部剧记住速度 / 音轨」：必须在 TrackSelector 之后，
      // 否则会被默认语言逻辑覆盖掉用户上次手动选的音轨。
      // （字幕那一项会自己查手动绑定，有绑定时跳过，见 applyRememberedPlaybackSettings）
      applyRememberedPlaybackSettings(subtitleSession)

      // （Emby 字幕的触发点在本块末尾、applyRestoredSubtitleSelection 之后 —— 见那里注释）

      // 起一个盯梢协程：片尾倒数阶段把「下一集」卡片推出来
      autoplayCancelled = false
      // 新的一集 ⇒ 用户上一集叉掉「下一集」卡片的决定作废，重新给一次提示机会
      nextUpDismissed = false
      withContext(Dispatchers.Main) { startAutoplayCountdownWatcher() }

      // 起片头片尾盯梢（b2+a1）：拉精准分段 + 自动跳 / 手动胶囊
      withContext(Dispatchers.Main) { startSkipSegmentWatcher() }

      // Apply default zoom only if there's no saved state
      if (!hasState) {
        withContext(Dispatchers.Main) {
          val zoomPreference = playerPreferences.defaultVideoZoom.get()
          PlayerLib.setPropertyDouble("video-zoom", zoomPreference.toDouble())
          viewModel.setVideoZoom(zoomPreference)
        }
      }

      // Apply saved aspect ratio setting
      withContext(Dispatchers.Main) {
        val savedAspect = playerPreferences.defaultVideoAspect.get()
        val savedCustomRatio = playerPreferences.defaultCustomAspectRatio.get()
        
        if (savedCustomRatio > 0) {
          // Apply custom aspect ratio
          viewModel.setCustomAspectRatio(savedCustomRatio)
        } else {
          // Apply standard aspect mode (Fit, Crop, or Stretch)
          viewModel.changeVideoAspect(savedAspect, showUpdate = false)
        }
      }

      // 等自动加载的同名字幕也挂上之后，再确定性地套一次存档里的字幕选择。
      // 这里不设死等：网络目录列举可能很慢，最多等 1.2s 就照旧套存档 —— 宁可忽略
      // 一条同名外挂字幕，也不能把「记住的字幕」拖着不显示。
      withTimeoutOrNull(1200) { autoloadJob.join() }
      applyRestoredSubtitleSelection(subtitleSession)

      // ── 客户端网络字幕（详情页 / 字幕实验室下载的）：按 ItemId 挂回来 ──
      //
      // 为什么不走 SubtitleBindings：那边是**片名键**，而详情页拿到的是文件路径末段
      // （`ABC-123.mkv`），播放页的 `media-title` 是 Emby 显示标题 —— 归一化后对不上，
      // 于是「详情页下完字幕 → 点播放」时面板里既看不到这条、也没有被挂上。
      // 本地网络字幕库是按 `EmbyServer.id + ItemId` 落的，那才是这部片子的稳定身份。
      //
      // 位置：必须在 applyRestoredSubtitleSelection **之后** —— 存档里「上次选的就是
      // 这条」由它先还原；这里只负责「把库里所有已下载字幕挂成轨道，且在用户没有
      // 明确存档选择时选一条」，不推翻已有选择。
      val savedSubtitleSelection = restoredSubtitleSelections[subtitleSession]
        ?: (NO_SAVED_SUBTITLE_SELECTION to NO_SAVED_SUBTITLE_SELECTION)
      val onlineMounted =
        runCatching {
          val embyServerId = currentEmbyServerId()
          val embyItemId = currentEmbyItemId()
          if (embyServerId == null || embyItemId == null) {
            false
          } else {
            viewModel.mountOnlineLibrarySubtitles(
              serverKey = embyServerId.toString(),
              itemId = embyItemId,
              allowSelect = savedSubtitleSelection.first <= 0 && !viewModel.boundSubtitleApplied,
              sessionId = subtitleSession,
            )
          }
        }.getOrElse { error ->
          Log.w(TAG, "mount online library subtitles failed", error)
          false
        }

      // ── Emby 字幕：用服务端已识别的字幕做自动选择 ──
      //
      // ⚠️ 闸门**不能**用 `hasState`：它只表示「这部片子有播放记录」，而几乎每部重看的
      //    片子都有（退出时就会写一条）。早先按它拦，结果是「只有第一次播才会自动挂 Emby
      //    字幕」，第二次起面板里连 Emby 字幕列表都是空的 —— 看起来就是功能坏了。
      //
      // 真正的判据是「存档里有没有**具体的字幕选择**」：
      //  · sid > 0 ⇒ 用户上次选了某一条，上面那句刚还原过，自动策略不许推翻（需求四.8）
      //    —— 只拉清清单给面板用，不挂载；
      //  · sid <= 0 / 压根没记录 ⇒ 上次并没有选定哪条（含「上次这版就没字幕」），
      //    按语言偏好自动选一条才是用户期望的行为。
      //
      // 位置：**必须在 applyRestoredSubtitleSelection 之后**。反过来的话，那句
      // `player.sid = -1`（存档是「上次没字幕」时走 else 分支）会把刚挂上的字幕又关掉，
      // 并且两条协程谁先跑不确定 ⇒ 偶发「字幕闪一下就没了」。
      // 仍然只是 launch，不阻塞首帧。
      if (intent.hasExtra("subs.enable")) {
        Log.d(TAG, "skip emby subtitle auto: 外部应用指定了字幕（subs.enable）")
      } else if (onlineMounted) {
        // 用户为这部片子下过网络字幕，且本次已经挂上（可能还选好了）：
        // Emby 的自动策略不再抢选择，但清单仍要拉给面板 —— 用户可能想换成内嵌那条。
        Log.d(TAG, "skip emby subtitle auto: 网络字幕已挂载")
        launch { applyEmbySubtitleDiscoveryOnly(subtitleSession) }
      } else if (savedSubtitleSelection.first > 0) {
        Log.d(TAG, "skip emby subtitle auto: 存档已选定字幕 sid=${savedSubtitleSelection.first}")
        launch { applyEmbySubtitleDiscoveryOnly(subtitleSession) }
      } else {
        launch { applyEmbyAutoSubtitle(subtitleSession) }
      }
    }

    // Save to recently played when video actually loads and plays
    lifecycleScope.launch(Dispatchers.IO) {
      if (playlist.isNotEmpty()) {
        // For playlist items, save using the current URI
        // All items are loaded, so playlistIndex is the direct index
        if (playlistIndex >= 0 && playlistIndex < playlist.size) {
          saveRecentlyPlayedForUri(playlist[playlistIndex], fileName)
        } else {
          Log.w(TAG, "Cannot save recently played: invalid playlist index $playlistIndex (playlist size: ${playlist.size})")
        }
      } else {
        // For non-playlist videos, use the original saveRecentlyPlayed
        saveRecentlyPlayed()
      }
    }

    // 用户手动指定过方向时直接沿用：cycleScreenRotations 已经直接改写 requestedOrientation，
    // 这里**不再**调 setOrientation()（否则会按宽高比把它覆盖掉），保证本次会话内切集沿用。
    if (viewModel.manualOrientationOverrideValue != null) {
      // no-op：保持用户手动选择的方向
    } else if (playerPreferences.orientation.get() != PlayerOrientation.Video) {
      // 非「按视频」模式：方向是确定的（横/竖/自由），直接套用（幂等，切集不会翻转）
      setOrientation()
    } else {
      // 「按视频」模式：仅在首帧按宽高比设一次方向，之后冻结，
      // 切集不再随视频内容（竖屏/横屏）翻转 —— 符合「切集不变方向」的诉求。
      // 注意：videoParamsOrientationHandled 一旦置真，本会话内再也不自动改方向。
      if (!videoParamsOrientationHandled) {
        lifecycleScope.launch {
          kotlinx.coroutines.delay(100)
          if (isFinishing) return@launch
          if (engineKind == EngineKind.MPV && (!mpvInitialized || player.isExiting)) return@launch
          val aspect = currentVideoAspect()
          Log.d(TAG, "handleFileLoaded - Video mode, aspect after delay: $aspect")
          if (aspect != null && aspect > 0) {
            setOrientation()
            videoParamsOrientationHandled = true
          }
        }
      }
    }

    applySubtitlePreferences()

    // 黑边自动裁切：开关打开则探测并裁掉四周黑边；关掉的路径也要清一次 ——
    // 裁切是挂在 mpv 的 vf 链上的，不会随换片自动消失，不清就会带着上一条的黑边偏移播。
    viewModel.applyAutoCropPolicy()

    // 画面旋转：不重置（连播沿用）、只在内核与内存状态不一致时以内核为准校正。
    // ⚠️ 必须放在 `applyAutoCropPolicy` 之后 —— 两者都动 vf 链，而 cropdetect 会
    // 先 `vf remove` 自己的标签，顺序反过来不会有问题，但「探测类操作在前、
    // 校正类操作在后」能保证这里读到的 vf 链已经是本条片子稳定后的样子。
    viewModel.applyRotationPolicy()

    viewModel.unpause()

    updateMediaSessionMetadata(
      title = fileName,
      durationMs = (PlayerLib.getPropertyDouble("duration")?.times(1000))?.toLong() ?: 0L,
    )
    updateMediaSessionPlaybackState(isPlaying = true)

    // Asynchronously fetch better filename from HTTP headers for network streams
    fetchNetworkStreamTitle()

    // 起播后按需预热下一集（受「视频预加载」开关控制）
    maybeStartNextVideoPreload()
  }

  // ==================== Next Video Preload ====================

  /**
   * 在视频加载完成后启动「下一集预加载」的等待协程。
   *
   * 只有在开关打开、确实存在下一集、且下一集是 http(s) 流时才动作；
   * 本地文件 / content:// 不需要预热。
   */
  private fun maybeStartNextVideoPreload() {
    preloadJob?.cancel()
    preloadJob = null

    if (!playerPreferences.preloadNextVideo.get()) return

    // 本集已经发起过预加载，避免 seek 回开头时重复触发
    if (preloadRequestedForIndex == playlistIndex) return

    val nextIndex = peekNextPlaylistIndex() ?: return
    val nextUri = playlist.getOrNull(nextIndex) ?: return
    val scheme = nextUri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return

    val uriString = nextUri.toString()
    preloadRequestedForIndex = playlistIndex
    Log.d(TAG, "preloadNextVideo: scheduled for playlist index $nextIndex")

    preloadJob =
      lifecycleScope.launch(Dispatchers.IO) {
        val self = coroutineContext[Job]
        // 等当前视频真正播起来，避免起播瞬间和首帧解码抢带宽
        while (self?.isActive == true) {
          if (isFinishing || player.isExiting) return@launch
          val pos = runCatching { PlayerLib.getPropertyDouble("time-pos") }.getOrNull() ?: 0.0
          if (pos >= PlayerPreferences.PRELOAD_TRIGGER_SECONDS) break
          delay(250)
        }
        if (self?.isActive != true) return@launch
        preloadUrl(uriString, self)
      }
  }

  /**
   * 计算「下一集」在 [playlist] 中的下标，语义与 playNext 保持一致；
   * 没有下一集（且未开启整列表循环）时返回 null。
   */
  private fun peekNextPlaylistIndex(): Int? {
    if (playlist.isEmpty()) return null
    val effectiveSize = if (playlistTotalCount > 0) playlistTotalCount else playlist.size

    return if (viewModel.shuffleEnabled.value) {
      if (shuffledIndices.isEmpty()) generateShuffledIndices()
      when {
        shuffledPosition < shuffledIndices.size - 1 -> shuffledIndices[shuffledPosition + 1]
        viewModel.shouldRepeatPlaylist() && shuffledIndices.isNotEmpty() -> shuffledIndices[0]
        else -> null
      }
    } else {
      when {
        playlistIndex < effectiveSize - 1 -> playlistIndex + 1
        viewModel.shouldRepeatPlaylist() -> 0
        else -> null
      }
    }
  }

  /**
   * 对 [url] 发一个带 Range 头的 GET，读完开头 [PlayerPreferences.PRELOAD_BYTES] 字节后立即断开。
   *
   * 走的是直链（Emby 的 URL 里已带 api_key），因此无需额外鉴权头。
   * 任何异常（含切集导致的中止）都只记日志，绝不影响正常播放。
   */
  private suspend fun preloadUrl(
    url: String,
    job: Job?,
  ) {
    val bytesToRead = PlayerPreferences.PRELOAD_BYTES
    try {
      val request =
        Request.Builder()
          .url(url)
          .header("Range", "bytes=0-${bytesToRead - 1}")
          .get()
          .build()

      preloadHttpClient.newCall(request).execute().use { response ->
        response.body.byteStream().use { stream ->
          val buffer = ByteArray(64 * 1024)
          var readTotal = 0L
          while (readTotal < bytesToRead && job?.isActive == true) {
            val n = stream.read(buffer)
            if (n <= 0) break
            readTotal += n
          }
          Log.d(TAG, "preloadNextVideo: read ${readTotal}B (code=${response.code})")
        }
      }
    } catch (e: Exception) {
      Log.d(TAG, "preloadNextVideo: aborted (${e.javaClass.simpleName}: ${e.message})")
    }
  }

  /**
   * Fetches a better title from HTTP headers for network streams asynchronously.
   * Updates the title in UI, MPV, and media session if a better name is found.
   */
  private fun fetchNetworkStreamTitle() {
    lifecycleScope.launch(Dispatchers.IO) {
      try {
        val uri = extractUriFromIntent(intent)
        if (uri == null || !HttpUtils.isNetworkStream(uri)) {
          return@launch
        }

        // Skip fetching for m3u/m3u8 streams - let MPV provide the title
        if (isCurrentStreamM3U()) {
          Log.d(TAG, "Skipping title fetch for m3u/m3u8 stream: $uri")
          return@launch
        }

        // Skip fetching if title was provided in intent extras (e.g. from Jellyfin or other external launchers)
        // This prevents overwriting the correct title with a generic filename from the URL (like "stream")
        if (intent.hasExtra("title") || intent.hasExtra("filename")) {
          Log.d(TAG, "Skipping title fetch because title was explicitly provided in intent: $fileName")
          return@launch
        }

        // Skip fetching for local proxy URLs (SMB/WebDAV/FTP files)
        // These already have correct filename from intent extras
        val host = uri.host?.lowercase()
        if (host == "127.0.0.1" || host == "localhost" || host == "0.0.0.0") {
          Log.d(TAG, "Skipping title fetch for local proxy URL: $uri")
          return@launch
        }

        val url = uri.toString()
        Log.d(TAG, "Fetching title from network stream: $url")

        val betterFilename = HttpUtils.extractFilenameFromUrl(url)
        if (betterFilename != null && betterFilename.isNotBlank() &&
          betterFilename != fileName &&
          betterFilename != uri.host &&
          betterFilename != "Network Stream"
        ) {

          Log.d(TAG, "Found better filename from HTTP headers: $betterFilename")

          // Update fileName
          fileName = betterFilename

          // DO NOT update mediaIdentifier - keep the original identifier for playback state consistency
          // The URI hash in mediaIdentifier ensures position is saved/loaded correctly even if filename changes

          // Update MPV title
          withContext(Dispatchers.Main) {
            PlayerLib.setPropertyString("force-media-title", fileName)
            viewModel.setMediaTitle(fileName)
            updateEmbySubtitleTrackContext()
            viewModel.restoreLocalSubtitleSources()

// Update media session
            val durationMs = (PlayerLib.getPropertyDouble("duration")?.times(1000))?.toLong() ?: 0L
            updateMediaSessionMetadata(
  title = fileName,
    durationMs = durationMs,
            )

        // Update background service if connected
            if (serviceBound && mediaPlaybackService != null) {
            val artist = runCatching { PlayerLib.getPropertyString("metadata/artist") }.getOrNull() ?: ""
        // 截图搬回后台（清单 #20 必修 4）。
   // `MPVLib.grabThumbnail` 在 AAR 里是「另写的一套像素转换」——
    // 它会把当前帧从解码器里拉出来、在 native 侧转成 Bitmap 再跨 JNI 传回来，
     // 1080 宽一次约 2.6MB，而且**同步阻塞调用方**。
                // 放在 `withContext(Dispatchers.Main)` 里就是拿 UI 线程去等一次硬解+内存分配。
  launch {
        val thumbnail = withContext(Dispatchers.IO) {
                  runCatching { PlayerLib.grabThumbnail(NOTIFICATION_THUMBNAIL_SIZE) }.getOrNull()
     }
   // 服务可能在截图期间被解绑/销毁，回来时重新判一次
   if (serviceBound && mediaPlaybackService != null) {
     mediaPlaybackService?.setMediaInfo(title = fileName, artist = artist, thumbnail = thumbnail)
   }
              }
            }
          }

          // Update recently played with the parsed video title, duration, and file size
          val filePath = when (uri.scheme) {
            "file" -> uri.path ?: uri.toString()
            "content" -> {
              contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null,
              )?.use { cursor ->
                if (cursor.moveToFirst()) {
                  val columnIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                  if (columnIndex != -1) cursor.getString(columnIndex) else null
                } else null
              } ?: uri.toString()
            }

            else -> uri.toString()
          }

          // Get duration and file size from MPV
          val updatedDuration = runCatching {
            (PlayerLib.getPropertyDouble("duration") ?: 0.0).times(1000).toLong()
          }.getOrDefault(0L)

          val updatedFileSize = runCatching {
            // Try multiple properties to get file size
            PlayerLib.getPropertyDouble("file-size")?.toLong()
              ?: PlayerLib.getPropertyDouble("stream-end")?.toLong()
              ?: 0L
          }.getOrDefault(0L)

          // Get video resolution from MPV
          val updatedWidth = runCatching {
            PlayerLib.getPropertyInt("width") ?: PlayerLib.getPropertyInt("video-params/w") ?: 0
          }.getOrDefault(0)

          val updatedHeight = runCatching {
            PlayerLib.getPropertyInt("height") ?: PlayerLib.getPropertyInt("video-params/h") ?: 0
          }.getOrDefault(0)

          // Update metadata without thumbnail
          runCatching {
            RecentlyPlayedOps.updateVideoMetadata(
              filePath,
              fileName,
              updatedDuration,
              updatedFileSize,
              updatedWidth,
              updatedHeight,
            )
            Log.d(
              TAG,
              "Updated recently played metadata: $fileName (duration: ${updatedDuration}ms, size: ${updatedFileSize}B, resolution: ${updatedWidth}x${updatedHeight}) for $filePath",
            )
          }.onFailure { e ->
            Log.e(TAG, "Error updating video metadata in recently played", e)
          }
        }
      } catch (e: Exception) {
        Log.e(TAG, "Error fetching network stream title", e)
      }
    }
  }

  /**
   * Applies all saved subtitle preferences when a file is loaded.
   * This ensures subtitle customizations (font, colors, position, etc.) persist across videos.
   */
  private fun applySubtitlePreferences() {
    // Typography settings
    PlayerLib.setPropertyString("sub-font", subtitlesPreferences.font.get())
    PlayerLib.setPropertyString("secondary-sub-font", subtitlesPreferences.font.get())
    PlayerLib.setPropertyInt("sub-font-size", subtitlesPreferences.fontSize.get())
    PlayerLib.setPropertyBoolean("sub-bold", subtitlesPreferences.bold.get())
    PlayerLib.setPropertyBoolean("sub-italic", subtitlesPreferences.italic.get())
    PlayerLib.setPropertyString("sub-justify", subtitlesPreferences.justification.get().value)
    PlayerLib.setPropertyString("sub-border-style", subtitlesPreferences.borderStyle.get().value)
    PlayerLib.setPropertyInt("sub-outline-size", subtitlesPreferences.borderSize.get())
    PlayerLib.setPropertyInt("sub-shadow-offset", subtitlesPreferences.shadowOffset.get())

    // Color settings
    PlayerLib.setPropertyString("sub-color", subtitlesPreferences.textColor.get().toColorHexString())
    PlayerLib.setPropertyString("sub-border-color", subtitlesPreferences.borderColor.get().toColorHexString())
    PlayerLib.setPropertyString("sub-back-color", subtitlesPreferences.backgroundColor.get().toColorHexString())

    // Miscellaneous settings
    val overrideAssSubs = subtitlesPreferences.overrideAssSubs.get()
    PlayerLib.setPropertyString("sub-ass-override", if (overrideAssSubs) "force" else "scale")
    PlayerLib.setPropertyString("secondary-sub-ass-override", if (overrideAssSubs) "force" else "scale")

    // ── 字号基准：跟随画面 ──
    // mpv 的 sub-font-size 单位是「窗口高 720 时的缩放像素」，实际大小随**窗口高度**走。
    // 只设 sub-scale-by-window 时 mpv 默认还开着 sub-scale-with-window，于是
    // sd_ass.c 里 `set_font_scale *= dim->h / 画面在窗口内的高度`：竖屏窗口高、画面只占
    // 中间一条 → 字号被放大 3~4 倍；横屏画面铺满 → 约 1 倍。这正是
    // 「横屏调好竖屏太大、竖屏调好横屏太小」的根因。
    // 关掉 sub-scale-with-window 后字号改为**按画面高度**等比（mpv 手册原话：
    // "To make the font size scale with video size instead, set only
    //  --sub-scale-with-window to no"），横竖屏占画面的比例由此一致。
    val followPicture = subtitlesPreferences.followPictureScale.get()
    val withWindow = if (followPicture) "no" else "yes"
    PlayerLib.setPropertyString("sub-scale-with-window", withWindow)
    PlayerLib.setPropertyString("secondary-sub-scale-with-window", withWindow)
    // sub-scale-by-window 保持 mpv 默认 yes：它只管「窗口变化时要不要重算」，不影响基准。
    PlayerLib.setPropertyString("sub-scale-by-window", "yes")
    PlayerLib.setPropertyString("secondary-sub-scale-by-window", "yes")

    // ── 位置基准：贴画面底部 ──
    // 关掉 sub-use-margins 后字幕不再往上下黑边里跑，横竖屏都紧贴画面下沿。
    // 配合上面的「跟随画面」，字号与位置一起随画面走，方向一变不会互相打架。
    PlayerLib.setPropertyString("sub-use-margins", "no")
    PlayerLib.setPropertyString("secondary-sub-use-margins", "no")

    PlayerLib.setPropertyFloat("sub-scale", subtitlesPreferences.subScale.get())
    PlayerLib.setPropertyInt("sub-pos", subtitlesPreferences.subPos.get())

    Log.d(TAG, "Applied subtitle preferences")
  }

  /**
   * Helper extension function to convert Int color to hex string for MPV
   */
  @OptIn(ExperimentalStdlibApi::class)
  private fun Int.toColorHexString() = "#" + this.toHexString().uppercase()

  /**
   * Saves the current playback state to the database.
   *
   * @param mediaTitle The title of the media being played
   * @param isSync If true, executes synchronously on the calling thread with runBlocking.
   *               Essential during onPause when finishing so the state is written before MainActivity resumes.
   */
  private fun saveVideoPlaybackState(mediaTitle: String, isSync: Boolean = false) {
    if (mediaIdentifier.isBlank()) return

    // ⚠️ 必须在这里把键快照下来，不能等 saveBlock 里再读字段。
    // 切集路径是「saveVideoPlaybackState(上一集) → 改 mediaIdentifier 为下一集 → loadfile」，
    // 而 saveBlock 跑在 IO 协程里，真正执行时字段早就被换成下一集的键了 ——
    // 结果是上一集的进度写进下一集的记录（表现为「下一集一打开就跳到上一集的位置」，
    // 而上一集自己的续播点被覆盖掉）。
    val identifierAtSave = mediaIdentifier

    // Cancel any previous pending save operation
    savePlaybackStateJob?.cancel()

    // Read values from MPV immediately while it is still loaded (before stop/destroy or coroutine delay)
    val rawPos = (PlayerLib.getPropertyInt("time-pos") ?: viewModel.pos ?: 0).coerceAtLeast(0)
    // ⚠️ 刚拖过进度条就退出时，`time-pos` 可能还是**拖动前的旧值**（新位置还没解码出第一帧）
    //   或索性给 0（取流层被推倒重来）。照它记，本地续播点（以及多版本的按版本进度）
    //   就跟着错/清零 —— 详情页读的正是这份记录。用这次跳转的目标兜底，详见 PlayerSeekTracker。
    val currentPos = PlayerSeekTracker.settle(rawPos.toLong()).toInt().coerceAtLeast(0)
    // ⚠️ 三档回落，别只读 mpv：`.mts` 这类容器在取流层不可随机读时 mpv 的 `duration`
    // 恒为 0（见 startDurationWatchdog），只读它会把「已看/剩余时间」整条链路打成 0。
    val currentDuration =
      (
        PlayerLib.getPropertyInt("duration")?.takeIf { it > 0 }
          ?: viewModel.effectiveDurationSeconds().toInt().takeIf { it > 0 }
          ?: (viewModel.duration ?: 0)
        ).coerceAtLeast(0)
    val speed = PlayerLib.getPropertyDouble("speed") ?: DEFAULT_PLAYBACK_SPEED
    val videoZoom = PlayerLib.getPropertyDouble("video-zoom")?.toFloat() ?: 0f
    // ⚠️ mpv 属性只能在主线程读（Android 层是同步 JNI 调用，后台线程打进去没有意义）。
    // 这里读不到时绝不能用 0 顶替 —— 0 会被 applyRestoredSubtitleSelection 当成
    // 「上次没选字幕」然后主动把字幕关掉。读不到就记 -1（与 mpv 的「无」同义），
    // 同时打一条警告，让「sid 为何是 -1」能在 logcat 里直接对上。
    val onMainThread = android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
    val currentSid =
      if (onMainThread) {
        PlayerLib.getPropertyInt("sid") ?: -1
      } else {
        Log.w(TAG, "saveVideoPlaybackState: reading sid off main thread, saved as -1")
        -1
      }
    val currentSecondarySid = if (onMainThread) PlayerLib.getPropertyInt("secondary-sid") ?: -1 else -1
    val (effectiveSid, effectiveSecondarySid) = if (currentSid <= 0 && currentSecondarySid > 0) {
      currentSecondarySid to -1
    } else {
      currentSid to currentSecondarySid
    }
    val subDelay = ((PlayerLib.getPropertyDouble("sub-delay") ?: 0.0) * MILLISECONDS_TO_SECONDS).toInt()
    val subSpeed = PlayerLib.getPropertyDouble("sub-speed") ?: DEFAULT_SUB_SPEED
    val aid = PlayerLib.getPropertyInt("aid") ?: -1
    val audioDelay = ((PlayerLib.getPropertyDouble("audio-delay") ?: 0.0) * MILLISECONDS_TO_SECONDS).toInt()
    val externalSubs = viewModel.externalSubtitles.joinToString("|")
    val watchedThreshold = browserPreferences.watchedThreshold.get()
    val saveOnQuit = playerPreferences.savePositionOnQuit.get()
    // 多版本媒体：这一条属于哪个「版本」？键由 (服务器, 条目, 媒体源) 拼出，详情页用同一个键读数。
    // ⚠️ 必须在**主线程、mpv 还活着**的时候读（要读 mpv 当前路径），与上面那批属性一起取。
    // 只有「记住播放位置」开着才写：按版本进度是本地续播的一部分，开关关掉就该整体不生效。
    val embyVersionKey = if (saveOnQuit) currentEmbyVersionProgressKey() else null

    val saveBlock: suspend () -> Unit = {
      runCatching {
        val oldState = playbackStateRepository.getVideoDataByTitle(identifierAtSave)
        Log.d(TAG, "Saving playback state for: $mediaTitle (identifier: $identifierAtSave)")

        val duration = if (currentDuration > 0) {
          currentDuration
        } else {
          (oldState?.lastPosition ?: 0) + (oldState?.timeRemaining ?: 0)
        }

        val lastPosition = if (!saveOnQuit) {
          oldState?.lastPosition ?: 0
        } else if (duration > 0 && currentPos >= duration - 1) {
          0
        } else {
          currentPos
        }

        val timeRemaining = if (duration > lastPosition) duration - lastPosition else 0

        val hasBeenWatched = run {
          val durationSeconds = duration.toFloat()
          val isFinished = (durationSeconds > 0) && (currentPos >= durationSeconds - 1)
          val progress = if (durationSeconds > 0) currentPos.toFloat() / durationSeconds else 0f
          val isCurrentlyWatched = progress >= (watchedThreshold / 100f)
          val oldProgress = if (durationSeconds > 0) lastPosition.toFloat() / durationSeconds else 0f
          val wasWatchedThisSession = oldProgress >= (watchedThreshold / 100f)

          isCurrentlyWatched || isFinished || wasWatchedThisSession || (oldState?.hasBeenWatched == true)
        }

        val entity =
          PlaybackStateEntity(
            mediaTitle = identifierAtSave,
            lastPosition = lastPosition,
            playbackSpeed = speed,
            videoZoom = videoZoom,
            sid = effectiveSid,
            secondarySid = effectiveSecondarySid,
            subDelay = subDelay,
            subSpeed = subSpeed,
            aid = aid,
            audioDelay = audioDelay,
            timeRemaining = timeRemaining,
            externalSubtitles = externalSubs,
            hasBeenWatched = hasBeenWatched,
          )
        playbackStateRepository.upsert(entity)
        // 多版本媒体：再按「版本」记一份。
        // Emby 服务端的进度是按**条目**存的 —— 4K 与 1080P 共用一个续播点，服务端层面无解。
        // 所以在本地多记一条（键见 EmbyVersionProgress），详情页就能让每个版本各算各的进度。
        embyVersionKey?.let { playbackStateRepository.upsert(entity.copy(mediaTitle = it)) }
        Log.d(TAG, "Playback state saved successfully: pos=$lastPosition, duration=$duration, remaining=$timeRemaining, watched=$hasBeenWatched")
      }.onFailure { e ->
        Log.e(TAG, "Error saving playback state", e)
      }
    }

    if (isSync) {
      // 退出路径（`isFinishing` / `isUserFinishing`）原先是
      // `runBlocking(Dispatchers.IO) { saveBlock() }` —— 看着「切了 IO 就不卡主线程」，
      // 其实**完全误解了**：`runBlocking` 阻塞的是**调用线程**，
      // 写成 `Dispatchers.IO` 只是让 `saveBlock` 在 IO 线程执行，
      // 主线程照样原地等到磁盘写完。按返回键退出时每次都卡一下，
      // 数据库慢一点（首次建表 / WAL fsync / 磁盘忙）就是 ANR。
      // 关键在于**该保住的东西已经保住了**：上面 `currentPos` / `currentDuration` /
      // `speed` / `sid` … 全都在**主线程同步从 mpv 读完了**（mpv 属性读取是纳秒级的
      // 内存读，不涉及 IO），`saveBlock` 内部只剩 `getVideoDataByTitle` + `upsert`
      // 两个 Room 调用。所以改成异步**不会丢任何数据** ——
      // 进度值已经以本地变量的形式被捕获进闭包了。
      // 那 `isSync` 这个参数还需要吗？需要，但要重新定义它：
      // 它的意义从「同步写库」变成「**持有这个 Job 引用**」——
      // 退出时把 job 记进 [savePlaybackStateJob]，onDestroy 里好去 join/取消。
      savePlaybackStateJob = lifecycleScope.launch(Dispatchers.IO) {
        saveBlock()
      }
    } else {
      savePlaybackStateJob = lifecycleScope.launch(Dispatchers.IO) {
        saveBlock()
      }
    }
  }

  /**
   * Loads and applies saved playback state from the database.
   *
   * @param mediaTitle The title of the media being played
   * @return true if saved state was found and applied, false otherwise
   */
  private suspend fun loadVideoPlaybackState(mediaTitle: String, sessionId: Long): Boolean {
    // 「从头播放」是一次性标记：这里读出后立刻清掉，避免影响后面的剧集。
    // 「整场从头播放」（随机播放入口）是会话级标记：整个会话都不清，切到哪个视频都从头放。
    val playFromStart = playFromStartOnce || playFromStartAllSession
    playFromStartOnce = false

    restoredSubtitleSelections[sessionId] = NO_SAVED_SUBTITLE_SELECTION to NO_SAVED_SUBTITLE_SELECTION
    if (mediaIdentifier.isBlank() || !viewModel.isSubtitleSessionCurrent(sessionId)) return false

    return runCatching {
      val state = playbackStateRepository.getVideoDataByTitle(mediaIdentifier)
      if (!viewModel.isSubtitleSessionCurrent(sessionId)) return@runCatching false

      applyPlaybackState(state, playFromStart, sessionId)
      if (!viewModel.isSubtitleSessionCurrent(sessionId)) return@runCatching false
      applyDefaultSettings(state)

      state != null
    }.onFailure { e ->
      Log.e(TAG, "Error loading playback state", e)
    }.getOrDefault(false)
  }

  /** 存档字幕选择按播放会话隔离，旧协程不能覆盖新一集的待恢复值。 */
  private val restoredSubtitleSelections = java.util.concurrent.ConcurrentHashMap<Long, Pair<Int, Int>>()

  /**
   * 自动加载与视频同名的外挂字幕（本地同目录 / 同网络路径），受设置开关控制。
   *
   * @param autoSelectFirst 有存档时传 false：只把字幕挂上去、**不选**，选哪条留给存档说了算。
   *   否则这里会把用户上次手动选的那条顶掉，「记住的字幕」看起来就没生效。
   */
  private suspend fun autoloadMatchingSubtitles(autoSelectFirst: Boolean, sessionId: Long) {
    if (!viewModel.isSubtitleSessionCurrent(sessionId)) return
    if (!subtitlesPreferences.autoloadMatchingSubtitles.get()) return
    runCatching {
      // For network files played via proxy (SMB/WebDAV/FTP), use the original network file path
      val networkFilePath = intent.getStringExtra("network_file_path")
      val networkConnectionId = intent.getLongExtra("network_connection_id", -1L)
      // 队列连播时按当前下标取本片的网络路径（同 networkFilePaths 语义），
      // 否则第二片起会拿第一片的目录去找字幕，要么找不到、要么挂错片子的字幕
      val networkFilePathForItem = networkFilePaths.getOrNull(playlistIndex) ?: networkFilePath

      if (networkFilePathForItem != null && networkConnectionId != -1L) {
        // Pass network file path and connection ID for subtitle discovery
        SubtitleOps.autoloadSubtitles(
          videoFilePath = networkFilePathForItem,
          videoFileName = fileName,
          networkConnectionId = networkConnectionId,
          autoSelectFirst = autoSelectFirst,
          loadSubtitle = { source, select, title ->
            viewModel.loadSubtitlePath(source, select, title, SubtitleSource.AUTOLOAD, sessionId)
          },
        )
      } else {
        // Regular file or direct network stream
        val filePath = parsePathFromIntent(intent)
        if (filePath != null) {
          SubtitleOps.autoloadSubtitles(
            videoFilePath = filePath,
            videoFileName = fileName,
            autoSelectFirst = autoSelectFirst,
            loadSubtitle = { source, select, title ->
            viewModel.loadSubtitlePath(source, select, title, SubtitleSource.AUTOLOAD, sessionId)
          },
          )
        }
      }
    }.onFailure { e -> Log.e(TAG, "Autoload subtitles failed", e) }
  }

  /**
   * 把存档里的字幕选择**最后一次**确定地套到播放器上。
   *
   * 必须等「存档外挂字幕 + 同名自动加载 + 下载目录扫描」都做完之后再调：这些来源都是
   * 异步挂轨的，谁先挂上不确定，而「上次选的是哪条」只能以存档为准 ——
   *   · 早一步设 `sid`，轨道可能还不存在，mpv 会把这次选择丢掉（外挂字幕就是这样丢的）；
   *   · 晚一步又会被自动加载的 `select` 抢走。
   * 所以统一收口在这里，一次套准。三种情况：选中某条 / 只选了副字幕 / 上次就没字幕。
   */
  private suspend fun applyRestoredSubtitleSelection(sessionId: Long) {
    // 外部应用经 intent 显式指定要启用的字幕（subs.enable）优先级最高 —— 那是用户在
    // 文件管理器里点「用影屿播放 + 带上这条字幕」，不该被存档里的旧选择盖掉。
    if (intent.hasExtra("subs.enable")) return

    // 手动绑定优先级最高：本次已经按「用户为这部片子亲手挑的字幕」挂好并选中了。
    // 存档里的 sid 是保存那一刻从 mpv 读到的值，可能是旧值甚至 -1（读属性的线程不对时
    // 读不到）—— 照它覆写一下，`else` 分支就会把字幕整个关掉，表现就是「记忆失效」。
    if (viewModel.boundSubtitleApplied) {
      Log.d(TAG, "skip restored selection: manual subtitle binding already applied")
      return
    }

    val savedSelection = restoredSubtitleSelections[sessionId] ?: return
    val savedSid = savedSelection.first
    if (savedSid == NO_SAVED_SUBTITLE_SELECTION) return
    viewModel.applySavedSubtitleSelection(savedSid, savedSelection.second, sessionId)
    Log.d(TAG, "Restored subtitle selection via arbiter: sid=$savedSid, secondary=${savedSelection.second}")
  }

  /**
   * Applies saved playback state to MPV.
   *
   * Restores subtitle delay, audio delay, audio track selection, and playback speed.
   * 字幕的**选中**不在这里做（见 [applyRestoredSubtitleSelection]），本函数只负责把
   * 存档里的外挂字幕加回 mpv 并等它们真正挂上。
   * Also restores saved time position if enabled.
   *
   * @param state The saved playback state entity
   * @param playFromStart true 表示用户显式点了「从头播放」，本地续播位置一律不恢复
   */
  private suspend fun applyPlaybackState(
    state: PlaybackStateEntity?,
    playFromStart: Boolean = false,
    sessionId: Long = viewModel.currentSubtitleSessionId(),
  ) {
    if (state == null) {
      // 没有存档：字幕交给 TrackSelector 按偏好决定，这里不记任何「待恢复的选择」
      restoredSubtitleSelections[sessionId] = NO_SAVED_SUBTITLE_SELECTION to NO_SAVED_SUBTITLE_SELECTION
      return
    }

    // 先把存档里的字幕选择记下来，等所有字幕来源（存档外挂字幕 / 同名自动加载 /
    // 下载目录扫描）都挂上之后，再由 applyRestoredSubtitleSelection() 统一定夺。
    restoredSubtitleSelections[sessionId] = state.sid to state.secondarySid

    val subDelay = state.subDelay / DELAY_DIVISOR
    val audioDelay = state.audioDelay / DELAY_DIVISOR

    // Restore external subtitles first.
    // ⚠️ 这里必须**等轨道真正挂进 track-list** 再往下走：`sub-add` 是异步命令，
    // 命令返回时轨道还没建出来，紧接着设 `sid` 会被 mpv 当成「不存在的轨道」直接丢弃
    // —— 外挂字幕「重开 app 就没了」正是这个顺序造成的。
    // （内嵌字幕轨在文件加载时就已经存在，所以只有外挂字幕会中招。）
    if (state.externalSubtitles.isNotBlank()) {
      val externalSubUris = state.externalSubtitles.split("|").filter { it.isNotBlank() }
      Log.d(TAG, "Restoring ${externalSubUris.size} external subtitle(s)")

      // 已经被跟踪的（例如刚被下载目录扫描加过）不会再下发 sub-add，等轨道数时要按
      // 实际会新增的条数算，否则会白等一个超时。
      val pendingCount = externalSubUris.count { !viewModel.externalSubtitles.contains(it) }
      val tracksBefore = PlayerLib.getPropertyInt("track-list/count") ?: 0

      for (subUri in externalSubUris) {
        // 用可挂起的版本：加完再往下，不再即发即忘
        viewModel.loadSubtitle(
          Uri.parse(subUri),
          select = false,
          silent = true,
          source = SubtitleSource.SAVED_EXTERNAL,
          sessionId = sessionId,
        )
      }

      if (pendingCount > 0) {
        viewModel.awaitTrackCountAtLeast(tracksBefore + pendingCount)
      }
    }

    // 字幕轨的选中**不在这里做**：此刻「同名外挂字幕自动加载」可能还没挂上，
    // 统一留到 applyRestoredSubtitleSelection()（排在自动加载之后）一次套准。
    // 音轨不依赖异步添加，照旧在这里恢复。
    if (state.aid > 0) {
      player.aid = state.aid
      Log.d(TAG, "Restored audio track: ${state.aid} (user selection)")
    }

    PlayerLib.setPropertyDouble("sub-delay", subDelay)
    PlayerLib.setPropertyDouble("speed", state.playbackSpeed)
    PlayerLib.setPropertyDouble("audio-delay", audioDelay)
    PlayerLib.setPropertyDouble("sub-speed", state.subSpeed)

    // Restore video zoom from saved state
    PlayerLib.setPropertyDouble("video-zoom", state.videoZoom.toDouble())
    viewModel.setVideoZoom(state.videoZoom)

    when {
      // 显式「从头播放」：本地续播记录一律不生效（详情页的「从头播放」按钮）
      playFromStart -> {
        PlayerLib.setPropertyInt("time-pos", 0)
        Log.d(TAG, "play_from_start: ignore saved position (${state.lastPosition}s), seek to 0")
      }

      playerPreferences.savePositionOnQuit.get() && state.lastPosition != 0 -> {
        val saved = state.lastPosition.toDouble()
        val duration = PlayerLib.getPropertyDouble("duration")
        // 续播位置离片尾太近（例如上一次是"播完/假播完"退出的，位置就停在 duration 上）：
        // 直接从头放。否则一开局就被 seek 到结束点，IJK 立刻回调播放完成，
        // 上层把它当成「播放结束」自动退出 —— 表现就是"一进播放器就被踢回详情页"。
        val tooCloseToEnd = duration != null && duration > 0.0 && duration - saved < RESUME_TAIL_GUARD_SEC
        if (tooCloseToEnd) {
          Log.w(
            TAG,
            "saved position ${saved}s is within $RESUME_TAIL_GUARD_SEC s of the end ($duration s); restart from 0",
          )
          PlayerLib.setPropertyInt("time-pos", 0)
        } else {
          PlayerLib.setPropertyInt("time-pos", state.lastPosition)
        }
      }
    }
  }

  /**
   * Applies default settings when no saved state exists.
   *
   * Sets subtitle speed to user default if not present in saved state.
   *
   * @param state The saved playback state entity (null if no saved state)
   */
  private fun applyDefaultSettings(state: PlaybackStateEntity?) {
    if (state == null) {
      val defaultSubSpeed = subtitlesPreferences.defaultSubSpeed.get().toDouble()
      PlayerLib.setPropertyDouble("sub-speed", defaultSubSpeed)
    }
  }

  /**
   * Saves the currently playing file to recently played history.
   *
   * Handles various URI schemes and infers launch source.
   */
  private suspend fun saveRecentlyPlayed() {
    runCatching {
      val uri = extractUriFromIntent(intent)

      if (uri == null) {
        Log.w(TAG, "Cannot save recently played: URI is null")
        return@runCatching
      }

      if (uri.scheme == null) {
        Log.w(TAG, "Cannot save recently played: URI has null scheme: $uri")
        return@runCatching
      }

      val filePath =
        when (uri.scheme) {
          "file" -> {
            uri.path ?: uri.toString()
          }

          "content" -> {
            contentResolver
              .query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null,
              )?.use { cursor ->
                if (cursor.moveToFirst()) {
                  val columnIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                  if (columnIndex != -1) cursor.getString(columnIndex) else null
                } else {
                  null
                }
              } ?: uri.toString()
          }

          else -> {
            uri.toString()
          }
        }

      val launchSource =
        when {
          intent.getStringExtra("launch_source") != null -> intent.getStringExtra("launch_source")
          intent.action == Intent.ACTION_SEND -> "share"
          else -> "normal"
        }

      // Get parsed video title from MPV
      // （媒体标题可能落成整条播放直链，存进库前先给 api_key 打码 —— 这条会显示在「最近播放」里）
      val videoTitle = runCatching {
        redactUrlSecrets(PlayerLib.getPropertyString("media-title"))
      }.getOrNull()?.takeIf { it.isNotBlank() && it != fileName }

      // Get duration and file size from MPV
      var duration = runCatching {
        (PlayerLib.getPropertyDouble("duration") ?: 0.0).times(1000).toLong()
      }.getOrDefault(0L)

      if (duration <= 0L) {
        duration = getVideoDurationFromUri(uri)
      }

      val fileSize = runCatching {
        // Try multiple properties to get file size
        PlayerLib.getPropertyDouble("file-size")?.toLong()
          ?: PlayerLib.getPropertyDouble("stream-end")?.toLong()
          ?: 0L
      }.getOrDefault(0L)

      // Get video resolution from MPV
      val width = runCatching {
        PlayerLib.getPropertyInt("width") ?: PlayerLib.getPropertyInt("video-params/w") ?: 0
      }.getOrDefault(0)

      val height = runCatching {
        PlayerLib.getPropertyInt("height") ?: PlayerLib.getPropertyInt("video-params/h") ?: 0
      }.getOrDefault(0)

      RecentlyPlayedOps.addRecentlyPlayed(
        filePath = filePath,
        fileName = fileName,
        videoTitle = videoTitle,
        duration = duration,
        fileSize = fileSize,
        width = width,
        height = height,
        launchSource = launchSource,
      )

      Log.d(TAG, "Saved recently played: $filePath")
      Log.d(TAG, "  - fileName: $fileName")
      Log.d(TAG, "  - videoTitle: $videoTitle")
      Log.d(TAG, "  - duration: ${duration}ms")
      Log.d(TAG, "  - size: ${fileSize}B")
      Log.d(TAG, "  - resolution: ${width}x${height}")
      Log.d(TAG, "  - source: $launchSource")
    }.onFailure { e ->
      Log.e(TAG, "Error saving recently played", e)
    }
  }

  // ==================== Intent and Result Management ====================

  /**
   * Sets the result intent with current playback position and duration.
   * Called when activity is finishing to return data to caller.
   */
  private fun setReturnIntent() {
    Log.d(TAG, "Setting return intent")

    val resultIntent =
      Intent(RESULT_INTENT).apply {
        viewModel.pos?.let { putExtra("position", it * MILLISECONDS_TO_SECONDS) }
        viewModel.duration?.let { putExtra("duration", it * MILLISECONDS_TO_SECONDS) }
      }

    setResult(RESULT_OK, resultIntent)
  }

  /**
   * Handles new intents to load a different file without recreating the activity.
   *
   * @param intent The new intent
   */
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)

    // ⭐⭐ 每收到一次新的播放请求就推进加载代次：之后所有旧的后台 loadfile 协程
    // 在执行前都会比对它，旧任务直接丢弃，绝不覆盖新请求（串台 / 闪退的直接来源）。
    val loadGeneration = ++playbackLoadGeneration
    startupWatchJob?.cancel()
    startupWatchJob = null
    preloadJob?.cancel()
    preloadJob = null

    // Update the intent first so getFileName uses the new intent data
    setIntent(intent)
    // 新的播放请求 = 新的播放会话，移动数据提醒需要重新确认
    mobileDataConfirmed = false

    // 本页是 singleTask，第二次「起播放」走的是这里而不是 onCreate，
    // 所以默认内核的转交判断也得在这儿兜一次，否则「默认内核 = GSY」只在冷启动生效。
    // 守卫条件（带没带播放内容）在方法内部统一处理，两处口径一致。
    if (redirectToPreferredEngine()) return

    // ⭐ `play_error`：起播前已经判定死链（4xx）时，onCreate 会直接显示错误卡片。
    //    复用时也必须同样截断 —— 否则死链 URL 会进入 mpv，404 触发 ytdl 子进程 → fdsan 崩溃。
    val preflightError = intent.getStringExtra("play_error")
    if (preflightError != null) {
      // 先把旧会话收干净，避免上一场还在上报 / 轮询
      stopOldEmbyReporter()
      awaitingFileLoadForPendingEmby = false
      pendingEmbyItemId = null
      pendingEmbyMediaSourceId = null
      pendingEmbyLibraryId = null
      viewModel.onLoadingNewFile()
      viewModel.showPlaybackError(preflightError)
      return
    }

    // 每个新 intent 都重新判定「从头播放」标记（不跨 intent 存活）
    playFromStartOnce = intent.getBooleanExtra("play_from_start", false)
    // 随机播放入口：整场从头放（连播切集也不恢复进度）
    playFromStartAllSession = intent.getBooleanExtra("play_from_start_all", false)

    // ⭐ 单条起播：本页是 singleTask，复用时必须显式清掉上一场的队列状态。
    // 否则 STRM 库播过之后，普通库的单条播放会沿用旧 playlist / ITEM_ID 表，
    // 查媒体源、字幕、上报都认着上一次那个 STRM 条目 —— 表现就是「播什么都串台」。
    val isEmbySingle = intent.getBooleanExtra("emby_single_launch", false)

    // 请求内带 playlist extras：先确定它，再决定是否走「普通外部 Intent 清队列」分支。
    val hasPlaylistExtras = intent.hasExtra("playlist_id") ||
      intent.hasExtra("playlist")

    // 请求内不带 playlist extras 时：普通外部 Intent 必须清掉上一场的 Emby 队列 / pending 状态，
    // 否则上一场 STRM 队列的平行数组会残留并被当前 URI 沿用（单条播放串台的另一入口）。
    if (!hasPlaylistExtras && !isEmbySingle) {
      playlistId = null
      playlistIndex = 0
      playlistWindowOffset = 0
      playlistTotalCount = -1
      playlist = emptyList()
      playlistTitles = emptyList()
      playlistSeriesKeys = emptyList()
      networkFilePaths = emptyList()
      singleSeriesKey = null
      playlistSeriesNames = emptyList()
      singleSeriesName = null
      playlistMediaSourceNames = emptyList()
      playlistMediaSourceIds = emptyList()
      playlistItemIds = emptyList()
      playlistLibraryIds = emptyList()
      embyMediaSourceByItemId = emptyMap()
      viewModel.seriesKey = currentSeriesKey()
      preloadRequestedForIndex = -1
    }

    // ⭐⭐ 每次新 Intent 都必须把「本次请求的 Emby 条目」显式记下来：
    // - 单条播放（isEmbySingle）没有 playlist extras，平行数组按设计为空；
    // - 新文件在 FILE_LOADED 之前 mpv path 仍是上一场的 STRM 视频。
    // 若 pending 仍沿用上一场的值，单条播放会立刻串到上一场 STRM 条目。
    pendingEmbyItemId = intent.getStringArrayListExtra(
      app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_ITEM_IDS,
    )?.firstOrNull()?.takeIf { it.isNotBlank() }
    pendingEmbyMediaSourceId = intent.getStringArrayListExtra(
      app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_MEDIA_SOURCE_ID,
    )?.firstOrNull()?.takeIf { it.isNotBlank() }
    pendingEmbyLibraryId = intent.getStringArrayListExtra(
      app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_LIBRARY_IDS,
    )?.firstOrNull()?.takeIf { it.isNotBlank() }
    // 本次请求已经进入「等待新文件加载完成」窗口：在此期间不允许再读旧 mpv path 认条目
    awaitingFileLoadForPendingEmby = pendingEmbyItemId != null

    // 交接单带来的亮度（从 GSY 切回来）：存起来让下一次 onStart 消费。
    // ⚠️ 必须在下面处理 playlist 之前读 —— 两者互不相干，但顺序读起来更清楚。
    handoffBrightness = PlayerHandoff.read(intent).brightness

    // Load playlist from intent extras first (fast path)
    val playlistFromIntent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
      intent.getParcelableArrayListExtra("playlist", Uri::class.java) ?: emptyList()
    } else {
      @Suppress("DEPRECATION")
      intent.getParcelableArrayListExtra("playlist") ?: emptyList()
    }

    // Only update playlist state if we have new playlist information
    // This prevents losing the playlist when coming back from notification/PiP
    if (hasPlaylistExtras || playlistFromIntent.isNotEmpty()) {
      val newPlaylistId = intent.getIntExtra("playlist_id", -1).takeIf { it != -1 }
      playlistId = newPlaylistId
      playlistIndex = intent.getIntExtra("playlist_index", 0)
      playlistWindowOffset = 0
      playlistTotalCount = -1
      playlist = playlistFromIntent
      // 标题列表必须和 playlist 同步替换，否则切集时会用到上一批的标题
      playlistTitles = intent.getStringArrayListExtra("playlist_titles") ?: emptyList()
      // 记忆键同理：换了队列就换键，否则会把上一部剧的速度套到新剧上
      playlistSeriesKeys = intent.getStringArrayListExtra("playlist_series_keys") ?: emptyList()
      // 网络路径表同理：换队列必须整份替换，否则新队列会拿旧队列的路径当进度键
      networkFilePaths = intent.getStringArrayListExtra("network_file_paths") ?: emptyList()
      singleSeriesKey = intent.getStringExtra("emby_series_key")
      // 剧名同理：换了队列就必须整份替换，否则弹幕会拿上一部剧的名字去搜番
      playlistSeriesNames = intent.getStringArrayListExtra("playlist_series_names") ?: emptyList()
      singleSeriesName = intent.getStringExtra("emby_series_name")
      // 多版本名同理：换了队列就换，否则会显示上一批的版本名
      playlistMediaSourceNames =
        intent.getStringArrayListExtra("emby_media_source_names") ?: emptyList()
      // 媒体源 Id 同理：多版本队列里同片多项共用 ItemId，靠这份平行数组区分
      playlistMediaSourceIds =
        intent.getStringArrayListExtra(
          app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_MEDIA_SOURCE_ID,
        ) ?: emptyList()
      // ItemId 列表同理：换了队列就换，否则会拿到上一批条目的媒体信息
      playlistItemIds =
        intent.getStringArrayListExtra(
          app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_ITEM_IDS,
        ) ?: emptyList()
      playlistLibraryIds =
        intent.getStringArrayListExtra(
          app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlaybackReporter.EXTRA_LIBRARY_IDS,
        ) ?: emptyList()
      // 多版本源映射同理：换了队列就重建
      embyMediaSourceByItemId = buildEmbyMediaSourceMap(intent)
      viewModel.seriesKey = currentSeriesKey()
      // 换了播放队列，允许对新的下一集重新预加载
      preloadRequestedForIndex = -1
    } else if (isEmbySingle) {
      // ⭐ 单条播放（无 playlist extras）：清空上一场残留的全部队列状态，
      // 让本场严格按新 intent 的单个 URI / ItemId 走，绝不继承旧队列的任何一项。
      playlistId = null
      playlistIndex = 0
      playlistWindowOffset = 0
      playlistTotalCount = -1
      playlist = emptyList()
      playlistTitles = emptyList()
      playlistSeriesKeys = emptyList()
      networkFilePaths = emptyList()
      singleSeriesKey = intent.getStringExtra("emby_series_key")
      playlistSeriesNames = emptyList()
      singleSeriesName = intent.getStringExtra("emby_series_name")
      playlistMediaSourceNames = emptyList()
      playlistMediaSourceIds = emptyList()
      playlistItemIds = emptyList()
      playlistLibraryIds = emptyList()
      embyMediaSourceByItemId = buildEmbyMediaSourceMap(intent)
      viewModel.seriesKey = currentSeriesKey()
      preloadRequestedForIndex = -1
    }

    // If playlist is empty but playlist_id is provided, load from database
    if (playlist.isEmpty() && playlistId != null) {
      lifecycleScope.launch(Dispatchers.IO) {
        val pid = playlistId ?: return@launch
        try {
          val totalCount = playlistRepository.getPlaylistItemCount(pid)
          val items = playlistRepository.getPlaylistItemsAsUris(pid)
          withContext(Dispatchers.Main) {
            playlist = items
            playlistTotalCount = totalCount
            Log.d(TAG, "onNewIntent: Loaded ${items.size} items from playlist $pid")
          }
        } catch (e: Exception) {
          Log.e(TAG, "onNewIntent: Failed to load playlist from database", e)
        }
      }
    }

    // Auto-generate playlist from folder if playlist mode is enabled and no playlist_id
    // ⭐ 排除 Emby 单条播放：它的 URI 是 http 流，不该被当成文件夹去扫。
    if (!isEmbySingle && playlist.isEmpty() && playlistId == null && playerPreferences.playlistMode.get()) {
      val path = parsePathFromIntent(intent)
      if (path != null) {
        generatePlaylistFromFolder(path)
      }
    }

    // Extract the new fileName before loading the file
    val previousMediaIdentifier = mediaIdentifier
    fileName = getFileName(intent)
    if (fileName.isBlank()) {
      fileName = intent.data?.lastPathSegment ?: "Unknown Video"
    }
    mediaIdentifier = getMediaIdentifier(intent, fileName)
    // 确实是另一条媒体（不是通知 / PiP 回来的同一个 intent）⇒ 先卸掉上一条的外挂字幕。
    // 与 loadPlaylistItemInternal 同一套理由：否则「A 加的字幕」会短暂带到 B 上。
    if (previousMediaIdentifier.isNotBlank() && previousMediaIdentifier != mediaIdentifier) {
      clearSubtitlesBeforePlaylistSwitch()
    }

    // Set HTTP headers (including referer) BEFORE loading the new file
    setHttpHeadersFromExtras(intent.extras)

    // Emby 上报按**新 intent** 重挂。本页 singleTask，「播放器已经在跑」时再起播走的是
    // 这里而不是 onCreate —— 不重挂的话上报器还认着上一场的条目与会话，会把新条目当成
    // 「切集」发一条 positionTicks=0 的 Start（哪怕这次是续播），退出时按 0 结算。
    startEmbyReporting(intent)

    // Load the new file
    // ⚠️ 复位必须**同步**做在 loadfile 之前：下面那次 loadfile 跑在 Dispatchers.Default，
    //   放到协程里会有「协程先把新文件load完、复位才执行」的竞态
    //   ⇒ 加载层刚要撤又被复位成显示，画面已经出来了还在转圈。
    //   （FILE_LOADED 事件里那次复位是兜底，两者都要有。）

    // 同上：上一集遗留的 P5 软解覆盖必须在开新文件之前撤掉，
    // 否则新片起播后再改 hwdec 会让 mpv 重建视频链、跳回关键帧。
    if (engineKind == EngineKind.MPV) {
      PlaybackColorPolicy.prepareForMediaSwitch(this, decoderPreferences)
    }

    // 上一集下发、还没跑完的 seek 必须在这里掐掉：它们跑在 viewModelScope 上，
    // 会在新文件 loadfile 之后才落到 mpv，把新一集拽到上一集的时间点。
    viewModel.cancelPendingSeeks()

    viewModel.onLoadingNewFile()
    getPlayableUriForEngine(intent)?.let { uri ->
      val startLoad = {
        // Avoid blocking UI thread while mpv opens network streams (e.g., HLS).
        lifecycleScope.launch(Dispatchers.Default) {
          trimDiskCacheBeforeLoad()
          // ⭐⭐ 只有仍是本次请求才能 loadfile：被更新的请求顶掉的旧协程必须直接丢弃，
          // 否则上一场视频会在新请求之后晚到并覆盖画面（串台）。
          if (loadGeneration != playbackLoadGeneration) return@launch
          PlayerLib.command("loadfile", uri)
        }
      }
      if (MobileDataPlaybackGuard.shouldConfirm(this, playerPreferences, uri, mobileDataConfirmed)) {
        mobileDataPrompt = MobileDataPrompt(
          uri = uri,
          onContinue = {
            mobileDataConfirmed = true
            startLoad()
          },
          onCancel = { finish() },
        )
      } else {
        startLoad()
      }
    }
  }

  // ==================== Picture-in-Picture Management ====================

  /**
   * Called when Picture-in-Picture mode changes.
   * Updates UI visibility and window configuration.
   *
   * @param isInPictureInPictureMode true if entering PiP, false if exiting
   * @param newConfig The new configuration
   */
  @RequiresApi(Build.VERSION_CODES.P)
  override fun onPictureInPictureModeChanged(
    isInPictureInPictureMode: Boolean,
    newConfig: Configuration,
  ) {
    super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)

    if (isInPictureInPictureMode) {
      pipEntered = true
      pipExitPending = false
      window?.decorView?.removeCallbacks(pipExitSettle)
      Log.i(TAG, "pip entered")
    } else if (pipEntered) {
      // 退出小窗不在这里下结论：先登记，等状态稳定后再判（见 [settlePipExit]）。
      pipExitPending = true
      schedulePipExitSettle()
    }

    pipHelper.onPictureInPictureModeChanged(isInPictureInPictureMode)

    // 主动进小窗时回桌面：系统会把小窗之外的同任务页面（详情页）重新拉到前台
    PipAutoHome.onPictureInPictureModeChanged(this, isInPictureInPictureMode)

    binding.controls.alpha = if (isInPictureInPictureMode) 0f else 1f

    runCatching {
      if (isInPictureInPictureMode) {
        enterPipUIMode()
      } else {
        exitPipUIMode()
      }
    }.onFailure { e ->
      Log.e(TAG, "Error handling PiP mode change", e)
    }
  }

  /**
   * 退出小窗后的终态判定入口（延时执行）。
   *
   * 退出小窗只有两种去向，而回调时序并不可靠：
   * - **展开回全屏**：最终稳定在 `RESUMED`；
   * - **关掉小窗**：最终停在 `STOPPED` / `FINISHING`（有的 ROM 中间还会插一次瞬时 `onResume`）。
   *
   * 所以判据只能是「延后一段时间看它停在哪儿」，而不是「退出后有没有来过 `onResume`」。
   */
  private val pipExitSettle =
    Runnable {
      settlePipExit("delayed")
    }

  private fun schedulePipExitSettle() {
    val decor = window?.decorView ?: return
    decor.removeCallbacks(pipExitSettle)
    decor.postDelayed(pipExitSettle, PIP_EXIT_SETTLE_MS)
  }

  /**
   * 判定离开小窗后的去向，必要时结束播放会话。
   *
   * @param trigger 触发来源（`delayed` / `onStop` / `onDestroy`），只用于日志定位。
   */
  private fun settlePipExit(trigger: String) {
    if (!pipExitPending) return
    pipExitPending = false

    // 还在小窗里（息屏、被其他全屏应用盖住）：小窗仍由系统持有，不能动。
    if (isInPictureInPictureMode) return

    // 活动正在销毁：交给 [onDestroy] 里的同一套判定，这里先不动，
    // 否则会和 `cleanupMPV()` 抢 mpv 句柄。
    if (isDestroyed) return

    val resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    Log.i(TAG, "pip exit settled: trigger=$trigger resumed=$resumed finishing=$isFinishing")

    if (resumed && !isFinishing) {
      // 展开回全屏：此后是普通播放页，离开时按原有后台播放逻辑走。
      pipEntered = false
      return
    }

    endPipSession()
  }

  /**
   * 结束「因小窗被关掉」而残留的播放会话。
   *
   * 四件事缺一，通知栏就会留下一个点一下能继续播的会话：落续播位置 → 停播放 →
   * 退前台服务（顺带撤通知）→ 撤媒体会话。最后 `finish()` 让播放页一起退出，
   * 与「用户亲手退出播放页」等价 —— 否则下次从最近任务进来会看到一个停住的播放页。
   *
   * ⚠️ 顺序不可调换：`PlayerLib.command("stop")` 之后 `time-pos` 读不到（JNI 返回 null），
   * 而进小窗时那次 `onPause` 走的是 `isInPictureInPictureMode == true` 分支，本来就跳过保存。
   */
  private fun endPipSession() {
    pipEntered = false
    pipExitPending = false
    isUserFinishing = true
    Log.i(TAG, "pip window closed: ending playback session")

    runCatching { saveVideoPlaybackState(fileName, isSync = true) }
    runCatching { viewModel.pause() }
    runCatching { PlayerLib.command("stop") }
    // 无条件调用：服务可能「已启动但还没绑定完」，按 `serviceBound` 判会把通知留在那儿。
    runCatching { endBackgroundPlayback() }
    runCatching { releaseMediaSession() }
    runCatching { finish() }
  }

  /**
   * Configures window for Picture-in-Picture mode.
   * Shows system UI and navigation bars.
   */
  private fun enterPipUIMode() {
    window.clearFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
    WindowCompat.setDecorFitsSystemWindows(window, true)
    try {
      windowInsetsController.apply {
        show(WindowInsetsCompat.Type.systemBars())
        show(WindowInsetsCompat.Type.navigationBars())
      }
    } catch (e: Exception) {
      Log.e(TAG, "Failed to show system bars for PiP mode", e)
    }
  }

  /**
   * Restores window configuration when exiting Picture-in-Picture mode.
   * Hides system UI for immersive playback.
   */
  @RequiresApi(Build.VERSION_CODES.P)
  private fun exitPipUIMode() {
    setupWindowFlags()
    setupSystemUI()
  }

  /**
   * Enters Picture-in-Picture mode and hides all overlay controls.
   */
  fun enterPipModeHidingOverlay() {
    runCatching {
      enterPipUIMode()
    }.onFailure { e ->
      Log.e(TAG, "Error entering PiP mode with hidden overlay", e)
    }

    binding.controls.alpha = 0f

    // 用户主动点小窗键：进小窗后要回桌面（否则会停在本任务里的详情页）。
    // 自动小窗（Home / 上划）不打这个标记，见 `PipAutoHome` 的说明。
    PipAutoHome.markManualEntry(this)
    pipHelper.enterPipMode()
  }

  // ==================== Orientation Management ====================

  /**
   * Sets the screen orientation based on user preferences.
   *
   * IMPORTANT: Preferences are the single source of truth for orientation.
   * This method applies the preference value when videos load.
   * The rotation button temporarily overrides this without changing preferences.
   *
   * For "Video" orientation mode, this will wait for video-params/aspect to update
   * to the correct orientation, starting with landscape as fallback.
   */
  private fun setOrientation() {
    val orientationPref = playerPreferences.orientation.get()

    requestedOrientation =
      when (orientationPref) {
        PlayerOrientation.Free -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
        PlayerOrientation.Video -> {
          // For video orientation, check if aspect is available
          val aspect = runCatching { player.getVideoOutAspect() }.getOrNull()
          Log.d(TAG, "setOrientation - Video mode: aspect=$aspect")
          if (aspect == null || aspect <= 0.0) {
            // Aspect not available yet - wait for video-params/aspect update
            Log.d(TAG, "setOrientation - Aspect not available, defaulting to landscape")
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
          } else {
            // Aspect available - set correct orientation now
            val orientation = if (aspect > 1.0) {
              Log.d(TAG, "setOrientation - Aspect $aspect > 1.0, setting landscape")
              ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
              Log.d(TAG, "setOrientation - Aspect $aspect <= 1.0, setting portrait")
              ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            }
            orientation
          }
        }
        PlayerOrientation.Portrait -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        PlayerOrientation.ReversePortrait -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
        PlayerOrientation.SensorPortrait -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        PlayerOrientation.Landscape -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        PlayerOrientation.ReverseLandscape -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        PlayerOrientation.SensorLandscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
      }
  }

  // ==================== Key Event Handling ====================

  /**
   * Handles hardware key down events for player control.
   * Supports D-pad navigation, media keys, and volume controls.
   *
   * @param keyCode The key code
   * @param event The key event
   * @return true if event was handled, false otherwise
   */
  @Suppress("ReturnCount", "CyclomaticComplexMethod", "LongMethod")
  override fun onKeyDown(
    keyCode: Int,
    event: KeyEvent?,
  ): Boolean {
    val isTrackSheetOpen =
      viewModel.sheetShown.value == Sheets.SubtitleTracks ||
        viewModel.sheetShown.value == Sheets.SubtitleTimeline ||
        viewModel.sheetShown.value == Sheets.AudioTracks
    val isNoSheetOpen = viewModel.sheetShown.value == Sheets.None

    when (keyCode) {
      KeyEvent.KEYCODE_DPAD_UP -> {
        return super.onKeyDown(keyCode, event)
      }

      KeyEvent.KEYCODE_DPAD_DOWN,
      KeyEvent.KEYCODE_DPAD_RIGHT,
      KeyEvent.KEYCODE_DPAD_LEFT,
        -> {
        if (isTrackSheetOpen) {
          return super.onKeyDown(keyCode, event)
        }

        if (isNoSheetOpen) {
          when (keyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
              viewModel.handleRightDoubleTap()
              return true
            }

            KeyEvent.KEYCODE_DPAD_LEFT -> {
              viewModel.handleLeftDoubleTap()
              return true
            }
          }
        }
        return super.onKeyDown(keyCode, event)
      }

      KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
        if (isTrackSheetOpen) {
          return super.onKeyDown(keyCode, event)
        }
        return super.onKeyDown(keyCode, event)
      }

      KeyEvent.KEYCODE_SPACE -> {
        viewModel.pauseUnpause()
        return true
      }

      KeyEvent.KEYCODE_VOLUME_UP -> {
        viewModel.changeVolumeBy(1)
        viewModel.displayVolumeSlider()
        return true
      }

      KeyEvent.KEYCODE_VOLUME_DOWN -> {
        viewModel.changeVolumeBy(-1)
        viewModel.displayVolumeSlider()
        return true
      }

      KeyEvent.KEYCODE_MEDIA_STOP -> {
        finishAndRemoveTask()
        return true
      }

      KeyEvent.KEYCODE_MEDIA_REWIND -> {
        viewModel.handleLeftDoubleTap()
        return true
      }

      KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
        viewModel.handleRightDoubleTap()
        return true
      }

      KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
        // 偏好见 设置 → 手势 → 媒体键（mediaPlayGesture）
        viewModel.handleMediaPlayPause()
        return true
      }

      KeyEvent.KEYCODE_MEDIA_NEXT -> {
        viewModel.handleMediaNext()
        return true
      }

      KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
        viewModel.handleMediaPrevious()
        return true
      }

      else -> {
        // input.conf 按键映射是 mpv 专属；Exo 下没有这个体系
        if (engineKind == EngineKind.MPV) event?.let { player.onKey(it) }
        return super.onKeyDown(keyCode, event)
      }
    }
  }

  /**
   * Handles hardware key up events for player control.
   *
   * @param keyCode The key code
   * @param event The key event
   * @return true if event was handled, false otherwise
   */
  override fun onKeyUp(
    keyCode: Int,
    event: KeyEvent?,
  ): Boolean {
    if (engineKind == EngineKind.MPV) {
      event?.let {
        if (player.onKey(it)) return true
      }
    }
    return super.onKeyUp(keyCode, event)
  }

  /** 建立系统媒体会话。真正的实现在 [PlayerMediaSession]。 */
  private fun setupMediaSession() {
    mediaSession.create()
  }

  /** 上报播放/暂停状态给系统。 */
  private fun updateMediaSessionPlaybackState(isPlaying: Boolean) {
    mediaSession.updatePlaybackState(isPlaying)
  }

  /** 上报标题与时长给系统（锁屏 / 通知栏显示）。 */
  private fun updateMediaSessionMetadata(
    title: String,
    durationMs: Long,
  ) {
    mediaSession.updateMetadata(title, durationMs)
  }

  /** 释放系统媒体会话。 */
  private fun releaseMediaSession() {
    mediaSession.release()
  }

  // ==================== Background Playback Service ====================

  /**
   * Service connection for binding to background playback service.
   */
  private val serviceConnection =
    object : ServiceConnection {
      override fun onServiceConnected(
        name: ComponentName?,
        service: IBinder?,
      ) {
        val binder = service as? MediaPlaybackService.MediaPlaybackBinder ?: return
        mediaPlaybackService = binder.getService()
        serviceBound = true
        Log.d(TAG, "Service connected")
      }

      override fun onServiceDisconnected(name: ComponentName?) {
        Log.d(TAG, "Service disconnected")
        mediaPlaybackService = null
        serviceBound = false
      }
    }

  /**
   * Starts the background playback service and binds to it.
   *
   * This should only be called if a video is loaded and playback is initialized.
   * Responsible for starting and binding to the MediaPlaybackService, which
   * handles background playback.
   */
  private fun startBackgroundPlayback() {
    if (fileName.isBlank() || !isReady) {
      Log.w(TAG, "Cannot start background playback: video not ready")
      return
    }

    // Prevent starting service multiple times
    if (serviceBound) {
      Log.d(TAG, "Service already bound, skipping start")
      return
    }

    Log.d(TAG, "Starting background playback for: $fileName")
    
    // Ensure notification channel exists
    MediaPlaybackService.createNotificationChannel(this)
    
// Get media info before starting service
    val artist = runCatching { PlayerLib.getPropertyString("metadata/artist") }.getOrNull() ?: ""

    // Pass media info via intent extras
    val intent = Intent(this, MediaPlaybackService::class.java).apply {
      putExtra("media_title", fileName)
      putExtra("media_artist", artist)
    }

    try {
      startForegroundService(intent)
      bindService(intent, serviceConnection, BIND_AUTO_CREATE)
      Log.d(TAG, "Service start and bind initiated")
    } catch (e: Exception) {
      Log.e(TAG, "Error starting/binding service", e)
    }

    // 缩略图异步抓（清单 #20 必修 4）。
    // 原来这里是主线程同步 `grabThumbnail(1080)`：一次约 2.6MB，
    // 而且 `MPVLib.grabThumbnail` 内部会把当前帧从解码器拉出来做像素转换、跨 JNI 传回，
    // **同步阻塞调用方** —— 也就是说在 UI 线程上等一次硬解 + 一次大块内存分配。
    // 现在改成：先把服务起起来（通知先出来，封面可以晚几百毫秒），
    // 抓图丢后台，回来再挂上。
    // 用 `setStaticThumbnail` 而不是 `mediaPlaybackService?.setMediaInfo(...)`：
    // 此刻可能还没绑定上（`bindService` 是异步回调），拿不到实例。
    // 那个方法里判了 `!==`，所以「重新起服务时传的同一张」不会被误 recycle。
    lifecycleScope.launch {
      val thumbnail = withContext(Dispatchers.IO) {
     runCatching { PlayerLib.grabThumbnail(NOTIFICATION_THUMBNAIL_SIZE) }.getOrNull()
   }
      if (isFinishing || isDestroyed) return@launch
      MediaPlaybackService.setStaticThumbnail(thumbnail)
      // 服务这会儿大概率已经绑上了，让它把新封面刷进通知里
      if (serviceBound) {
        mediaPlaybackService?.setMediaInfo(title = fileName, artist = artist, thumbnail = thumbnail)
      }
    }
  }

  /**
   * Stops the background playback service and unbinds from it.
   *
   * Called when the activity is destroyed to remove the notification.
   */
  private fun endBackgroundPlayback() {
    Log.d(TAG, "Ending background playback service")
    
    if (serviceBound) {
      try {
        unbindService(serviceConnection)
        Log.d(TAG, "Service unbound successfully")
      } catch (e: Exception) {
        Log.e(TAG, "Error unbinding service", e)
      }
      serviceBound = false
    }
    
    // Stop the service which will trigger its onDestroy and cleanup
    try {
      stopService(Intent(this, MediaPlaybackService::class.java))
      Log.d(TAG, "Stop service command sent")
    } catch (e: Exception) {
      Log.e(TAG, "Error stopping service", e)
    }
    
    mediaPlaybackService = null
  }

  /**
   * Manually triggers background playback when the user clicks the background playback button.
   * This works independently of the automaticBackgroundPlayback preference.
   */
  @RequiresApi(Build.VERSION_CODES.P)
  fun triggerBackgroundPlayback() {
    if (fileName.isBlank() || !isReady) {
      Log.w(TAG, "Cannot trigger background playback: video not ready")
      return
    }

    Log.d(TAG, "User triggered background playback")
    
    // Set flag to enable background playback (same logic as automatic)
    isManualBackgroundPlayback = true
    
    // Restore system UI before going to background
    restoreSystemUI()
    
    // Move to background by going to home screen (same behavior as automatic)
    val intent = Intent(Intent.ACTION_MAIN).apply {
      addCategory(Intent.CATEGORY_HOME)
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    startActivity(intent)
  }

  // ==================== PlayerHost ====================
  override val context: Context
    get() = this
  override val windowInsetsController: WindowInsetsControllerCompat
    get() = WindowCompat.getInsetsController(window, window.decorView)
  override val hostWindow: android.view.Window
    get() = window
  override val hostWindowManager: WindowManager
    get() = windowManager
  override val hostContentResolver: android.content.ContentResolver
    get() = contentResolver
  override val audioManager: AudioManager
    get() = getSystemService(AUDIO_SERVICE) as AudioManager
  override var hostRequestedOrientation: Int
    get() = requestedOrientation
    set(value) {
      requestedOrientation = value
    }

  // ==================== Playlist Management ====================

  /**
   * Check if there's a next video in the playlist
   */
  fun hasNext(): Boolean {
    if (playlist.isEmpty()) return false

    // With repeat ALL, there's always a "next" (loops back to beginning)
    if (viewModel.shouldRepeatPlaylist()) return true

    // Use total count if we're doing windowed loading, otherwise use playlist size
    val effectiveSize = if (playlistTotalCount > 0) playlistTotalCount else playlist.size

    return if (viewModel.shuffleEnabled.value) {
      shuffledPosition < shuffledIndices.size - 1
    } else {
      playlistIndex < effectiveSize - 1
    }
  }

  /**
   * Check if there's a previous video in the playlist
   */
  fun hasPrevious(): Boolean {
    if (playlist.isEmpty()) return false

    // With repeat ALL, there's always a "previous" (loops back to end)
    if (viewModel.shouldRepeatPlaylist()) return true

    return if (viewModel.shuffleEnabled.value) {
      shuffledPosition > 0
    } else {
      playlistIndex > 0
    }
  }

  /**
   * 当前是否携带了播放队列（上一个 / 下一个按钮的显示依据）。
   *
   * 注意与 [PlayerViewModel.hasPlaylistSupport] 的区别：后者还要求用户开启
   * "播放列表模式" 偏好，而 Emby 连播不依赖该开关，所以这里只看队列本身。
   */
  internal fun hasPlaylistItems(): Boolean = playlist.isNotEmpty()

  /**
   * Generate shuffled indices for the playlist
   */
  private fun generateShuffledIndices() {
    if (playlist.isEmpty()) return

    // Create a list of all indices except the current one
    val indices = playlist.indices.filter { it != playlistIndex }.toMutableList()
    indices.shuffle()

    // Put current index at the beginning
    shuffledIndices = listOf(playlistIndex) + indices
    shuffledPosition = 0
  }

  /**
   * Called when shuffle is toggled on/off
   */
  fun onShuffleToggled(enabled: Boolean) {
    if (enabled && playlist.isNotEmpty()) {
      generateShuffledIndices()
    } else {
      shuffledIndices = emptyList()
      shuffledPosition = 0
    }
  }

  /**
   * Play the next video in the playlist
   */
  fun playNext() {
    if (playlist.isEmpty()) return

    // Use total count if we're doing windowed loading, otherwise use playlist size
    val effectiveSize = if (playlistTotalCount > 0) playlistTotalCount else playlist.size

    if (viewModel.shuffleEnabled.value) {
      // Initialize shuffle if not done yet
      if (shuffledIndices.isEmpty()) {
        generateShuffledIndices()
      }

      // Move to next position
      if (shuffledPosition < shuffledIndices.size - 1) {
        shuffledPosition++
        playlistIndex = shuffledIndices[shuffledPosition]
        loadPlaylistItem(playlistIndex)
      } else if (viewModel.shouldRepeatPlaylist()) {
        // At end of shuffled playlist with repeat ALL: regenerate and restart
        generateShuffledIndices()
        shuffledPosition = 0
        playlistIndex = shuffledIndices[0]
        loadPlaylistItem(playlistIndex)
      }
    } else {
      // Normal sequential playback
      if (playlistIndex < effectiveSize - 1) {
        playlistIndex++
        loadPlaylistItem(playlistIndex)
      } else if (viewModel.shouldRepeatPlaylist()) {
        // At end of playlist with repeat ALL: restart from beginning
        playlistIndex = 0
        loadPlaylistItem(0)
      }
    }
  }

  /**
   * Play the previous video in the playlist
   */
  fun playPrevious() {
    if (playlist.isEmpty()) return

    // Use total count if we're doing windowed loading, otherwise use playlist size
    val effectiveSize = if (playlistTotalCount > 0) playlistTotalCount else playlist.size

    if (viewModel.shuffleEnabled.value) {
      // Initialize shuffle if not done yet
      if (shuffledIndices.isEmpty()) {
        generateShuffledIndices()
      }

      // Move to previous position
      if (shuffledPosition > 0) {
        shuffledPosition--
        playlistIndex = shuffledIndices[shuffledPosition]
        loadPlaylistItem(playlistIndex)
      } else if (viewModel.shouldRepeatPlaylist()) {
        // At beginning of shuffled playlist with repeat ALL: go to end
        shuffledPosition = shuffledIndices.size - 1
        playlistIndex = shuffledIndices[shuffledPosition]
        loadPlaylistItem(playlistIndex)
      }
    } else {
      // Normal sequential playback
      if (playlistIndex > 0) {
        playlistIndex--
        loadPlaylistItem(playlistIndex)
      } else if (viewModel.shouldRepeatPlaylist()) {
        // At beginning of playlist with repeat ALL: go to last item
        playlistIndex = effectiveSize - 1
        loadPlaylistItem(playlistIndex)
      }
    }
  }

  /**
   * Load a playlist item by index
   */
  private fun loadPlaylistItem(index: Int) {
    // All items are loaded - just validate index and load directly
    if (index < 0 || index >= playlist.size) {
      Log.e(TAG, "Invalid playlist index: $index (playlist size: ${playlist.size})")
      return
    }
    // 切集同样可能落在移动数据网络（例如 Wi-Fi 播到一半切到了蜂窝）：
    // 本次会话已经确认过就不再打扰；取消只是不切这一集，当前播放保持不动。
    val target = playlist[index]
    if (MobileDataPlaybackGuard.shouldConfirm(this, playerPreferences, target.toString(), mobileDataConfirmed)) {
      mobileDataPrompt = MobileDataPrompt(
        uri = target.toString(),
        onContinue = {
          mobileDataConfirmed = true
          loadPlaylistItem(index)
        },
        onCancel = {},
      )
      return
    }
    // 切集了：记忆键要跟着换成新一集所属的剧，否则会把上一部剧的速度记到这部剧名下
    refreshSeriesKey()
    loadPlaylistItemInternal(index)
  }

  /**
   * Internal method to load a playlist item
   */
  /**
   * 落盘缓存体检：**必须在 `loadfile` 之前、同一个后台协程里同步调用**。
   *
   * 两件事决定了它不能待在 `file-loaded`：
   * 1. `file-loaded` 之后 mpv 已经在往 `cache-dir` 里写这条流，`trimIfNeeded` 的
   *    `deleteRecursively()` 会把正在写的文件一起删掉，mpv 侧表现为缓存失效 / 写入失败；
   * 2. 它要扫目录算占用，2GB 级别的缓存几百毫秒 —— 卡在「首帧要上屏」那一刻就是画面定住。
   *
   * 放在 `loadfile` 之前，此刻还没有任何画面，删得再慢也只是推迟这一集的起播一点点；
   * 而一旦超过阈值，清出来的空间正好给新的一集用。本场只做一次（见 [diskCacheTrimDone]）。
   */
  private fun trimDiskCacheBeforeLoad() {
    if (diskCacheTrimDone) return
    diskCacheTrimDone = true
    val limitMb = runCatching { playerPreferences.diskCacheSizeMb.get() }.getOrDefault(MpvDiskCache.DEFAULT_SIZE_MB)
    runCatching { MpvDiskCache.trimIfNeeded(this, limitMb) }
      .onSuccess { trimmed -> if (trimmed) Log.i(TAG, "磁盘缓存超限，已在开播前按最旧淘汰（limit=${limitMb}MB）") }
      .onFailure { Log.w(TAG, "清理磁盘缓存失败（已忽略）", it) }
  }

  private fun loadPlaylistItemInternal(index: Int) {
    if (index < 0 || index >= playlist.size) {
      Log.e(TAG, "Invalid playlist index: $index (playlist size: ${playlist.size})")
      return
    }

    // ⭐ 切集也算一次新的加载请求：推进代次，并取消上一集遗留的看门狗 / 预加载，
    // 防止旧 loadfile 协程或旧延迟任务把新一集顶掉。
    val loadGeneration = ++playbackLoadGeneration
    startupWatchJob?.cancel()
    startupWatchJob = null
    preloadJob?.cancel()
    preloadJob = null

    // 诊断：切集阶段落盘。
    // 「切下一集偶发闪退」这类问题在设备上是查不出堆栈的 —— 手机上的 logcat 应用
    // 非 root 读不到别的应用的日志（见 PlayerDiagLog 注释）。所以关键阶段各记一笔，
    // 崩溃后看最后一条就知道停在「发 loadfile 之前 / 之后 / 首帧之前」哪一段。
    PlayerDiagLog.log(
      "switch",
      "load index=$index/${playlist.size} prev='$fileName' uri=${playlist[index]}",
    )

    // Save current video's playback state before switching
    if (fileName.isNotBlank()) {
      saveVideoPlaybackState(fileName)
    }
    // 上一条已经结算完，它的跳转目标不能留给下一条（否则新一条刚起播，
    // 位置读数会被上一集的拖动目标「校正」到别的值，见 PlayerSeekTracker）
    PlayerSeekTracker.clear()

    // ── 切集前**显式**把上一集的字幕状态清干净 ──
    // 只在 FILE_LOADED 里 reset 不够：那时新文件已经打开，而 mpv 的外挂字幕轨 / sid
    // 有可能在这一瞬间仍然挂着（用户反馈：给 A 加了外挂字幕，按「下一条」后 B 还在显示
    // 同一条字幕）。这里在 loadfile 之前先卸轨、关字幕、清应用层账本；B 自己的字幕
    // 仍会由 FILE_LOADED 之后的存档恢复 / TrackSelector / Emby 自动选择重新建立。
    clearSubtitlesBeforePlaylistSwitch()

    val uri = playlist[index]

    // Skip playlist items whose local file was deleted (e.g. externally) so we
    // don't get stuck on a missing file. Advance to the next playable item,
    // or finish if there's nothing left.
    if (isLocalFileMissing(uri)) {
      Log.w(TAG, "Skipping missing playlist item at index $index: $uri")
      viewModel.showToast(getString(app.marlboroadvance.mpvex.R.string.toast_file_no_longer_exists))
      val nextIndex = index + 1
      if (nextIndex < playlist.size) {
        loadPlaylistItemInternal(nextIndex)
      } else if (playerPreferences.closeAfterReachingEndOfVideo.get()) {
        finishAndRemoveTask()
      }
      return
    }

    val playableUri = playlistItemPlayableUri(uri)

    // Update playlist index
    playlistIndex = index

    // ── 「不喜欢」按钮**当场**跟着切 ──
    // 之前只靠 `EmbyPlaybackReporter` 那一轮进度轮询去 bind（10 秒一拍），切集后这段时间
    // 按钮还亮着上一集的标记 —— 用户看到的就是「标了不喜欢，切下一集红心还亮着，几秒才灭」。
    // 这里用平行数组（与 `playlist` 同序，换位 / 删除时同步维护）直接绑定：
    // 一次 HashMap 查找、零 IO、与画面同帧。reporter 那次 bind 对相同 key 幂等，留着无妨。
    runCatching {
      val itemId = playlistItemIds.getOrNull(index)?.takeIf { it.isNotBlank() }
      DislikePlayerActions.bind(
        key = itemId?.let { id -> currentEmbyServerId()?.let { sid -> DislikeKey(sid, id) } },
        title = getPlaylistTitleAt(index).orEmpty(),
      )
    }

    // Extract and set the new file name
    // 优先用发起方给的标题（Emby 等网络流 URL 末段是 "stream"，直译会得到假标题）
    fileName = getPlaylistTitleAt(index) ?: getFileNameFromUri(uri)
    // Generate new media identifier for playback state
    mediaIdentifier = getMediaIdentifierFromUri(uri, fileName)

    // 弹幕：换集 = 重新匹配。内部会先取消上一次加载，
    // 否则上一集的慢响应会回来覆盖这一集（竞态）。
    // ⚠️ 第三个参数是「**集号**」，不是队列下标 —— 见 [currentEpisodeIndex]。
    notifyDanmakuEpisodeChanged(index)

    // Set HTTP headers (including referer) for network streams
    setHttpHeadersForUri(uri)

    // Update playlist play history if this is a custom playlist
    playlistId?.let { id ->
      lifecycleScope.launch(Dispatchers.IO) {
        val filePath = when (uri.scheme) {
          "file" -> uri.path ?: uri.toString()
          "content" -> {
            contentResolver.query(
              uri,
              arrayOf(MediaStore.MediaColumns.DATA),
              null,
              null,
              null,
            )?.use { cursor ->
              if (cursor.moveToFirst()) {
                val columnIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                if (columnIndex != -1) cursor.getString(columnIndex) else null
              } else null
            } ?: uri.toString()
          }

          else -> uri.toString()
        }

        runCatching {
          playlistRepository.updatePlayHistory(id, filePath)
          Log.d(TAG, "Updated playlist history for: $filePath in playlist $id")
        }.onFailure { e ->
          Log.e(TAG, "Error updating playlist history", e)
        }
      }
    }

    // Load the new video
    // ⚠️ 复位必须**同步**做在 loadfile 之前 —— 下面的协程跑在 Dispatchers.Default，
    //   复位放进协程会有竞态（见 onNewIntent 里同一处的注释）。

    // 上一集若是 DV P5，`hwdec` 被压在软解上；这层覆盖必须在开新文件之前撤掉。
    // 等新片起播后再改就是「运行期改 hwdec」= mpv 重建视频链 = 从上一个关键帧重解码，
    // 也就是用户看到的「新一集播两秒跳回第一帧」。
    if (engineKind == EngineKind.MPV) {
      PlaybackColorPolicy.prepareForMediaSwitch(this, decoderPreferences)
    }

    // 上一集下发、还没跑完的 seek 必须在这里掐掉：它们跑在 viewModelScope 上，
    // 会在新文件 loadfile 之后才落到 mpv，把新一集拽到上一集的时间点。
    viewModel.cancelPendingSeeks()

    viewModel.onLoadingNewFile()
    // Avoid blocking UI thread while mpv opens network streams (e.g., HLS).
    lifecycleScope.launch(Dispatchers.Default) {
      // 开新文件之前清一次缓存：此刻 mpv 还没开始为这条流写 cache-dir，
      // 删目录不会和 mpv 的写入打架。反过来（放到 file-loaded 之后）就会删掉
      // 它正在写的文件 —— 那正是「缓存开着却没效果 / 新一集开头卡顿」的来源。
      trimDiskCacheBeforeLoad()
      // ⭐ 切集也推进加载代次：只允许最新一次加载落到 mpv。
      if (loadGeneration != playbackLoadGeneration) return@launch
      PlayerLib.command("loadfile", playableUri)
    }

    // Update media title (this will trigger UI update)
    // Don't force media-title for m3u/m3u8 streams - let MPV provide it
    val isM3U = uri.toString().lowercase().contains(".m3u8") || uri.toString().lowercase().contains(".m3u")
    if (!isM3U) {
      PlayerLib.setPropertyString("force-media-title", fileName)
      viewModel.setMediaTitle(fileName)
      updateEmbySubtitleTrackContext()
    }

    // Update media session metadata
    lifecycleScope.launch {
      kotlinx.coroutines.delay(100) // Wait for MPV to load the file
      val durationMs = (PlayerLib.getPropertyDouble("duration")?.times(1000))?.toLong() ?: 0L
      updateMediaSessionMetadata(
        title = fileName,
        durationMs = durationMs,
      )
      // Refresh playlist items to update the currently playing indicator
      viewModel.refreshPlaylistItems()
    }
  }

  /**
   * 切集前清掉**上一条**的字幕。
   *
   * ## 为什么不能只等 FILE_LOADED 里的 reset
   *
   * `viewModel.resetExternalSubtitles()` 只清应用层的跟踪表，不会主动从 mpv 的
   * `track-list` 里卸轨；而外挂字幕（`sub-add`）是挂在当前文件上的。某些情况下
   * `loadfile` 前后会有一段时间仍能读到上一集的 sid / 外挂轨，表现为
   * 「A 加的外挂字幕被带到了 B」。
   *
   * 所以这里在 `loadfile` **之前**做三件事：
   * 1. 把 `sid` / `secondary-sid` 关掉（B 的内嵌字幕之后由 TrackSelector 重新选）；
   * 2. 对当前所有 `external == true` 的字幕轨下发 `sub-remove`；
   * 3. 清应用层账本与 Emby 自动挂载的抑制标记。
   *
   * 不能放在 `loadfile` 之后：那时轨道属于新文件，`sub-remove` 会误删 B 自己的外挂字幕；
   * 也不能删磁盘文件 —— 用户可能还想在 B 里重新选同一条字幕。
   */
  private fun clearSubtitlesBeforePlaylistSwitch() {
    viewModel.beginSubtitleSession()
    restoredSubtitleSelections.clear()
    var removed = 0
    runCatching {
      PlayerLib.setPropertyString("secondary-sid", "no")
      PlayerLib.setPropertyString("sid", "no")
      val count = PlayerLib.getPropertyInt("track-list/count") ?: 0
      for (i in 0 until count) {
        if (PlayerLib.getPropertyString("track-list/$i/type") != "sub") continue
        if (PlayerLib.getPropertyBoolean("track-list/$i/external") != true) continue
        val id = PlayerLib.getPropertyInt("track-list/$i/id") ?: continue
        PlayerLib.command("sub-remove", id.toString())
        removed++
      }
    }.onFailure { Log.w(TAG, "clear subtitles before playlist switch failed", it) }
    viewModel.resetExternalSubtitles()
    viewModel.resetEmbySubtitleState()
    Log.i(TAG, "playlist switch: cleared $removed external subtitle track(s) from previous media")
  }

  /**
   * Get file name from URI (used for playlist items)
   */
  private fun getFileNameFromUri(uri: Uri): String {
    getDisplayNameFromUri(uri)?.let { return it }
    return extractFileNameFromUri(uri)
  }

  /**
   * Get the current video title for controls display.
   * Used as a fallback when MPV hasn't set the media-title property yet.
   * For m3u/m3u8 streams, returns the raw media-title from MPV instead of parsing.
   */
  fun getTitleForControls(): String {
    // For m3u/m3u8 streams, use MPV's raw media-title directly.
    // mpv 在拿不到片名时会回传**整条播放直链**（Emby 的链里带 api_key），
    // 而这里的结果会被顶栏 / 投屏 / 交接给另一个内核的标题用到 —— 全部先打码。
    // 打码只发生在展示层，真正的播放地址不受影响。
    if (isCurrentStreamM3U()) {
      val rawTitle = PlayerLib.getPropertyString("media-title")
      if (!rawTitle.isNullOrBlank()) {
        return redactUrlSecrets(rawTitle).orEmpty()
      }
    }
    return fileName
  }

  /**
   * Check if the currently playing media is an m3u or m3u8 stream.
   * Checks both the intent URI and the current playlist item if playing from a playlist.
   */
  private fun isCurrentStreamM3U(): Boolean {
    // First check the intent URI
    val uri = extractUriFromIntent(intent)
    if (uri != null && isUriM3U(uri)) {
      return true
    }

    // Also check the current playlist item if playing from a playlist
    if (playlist.isNotEmpty() && playlistIndex >= 0 && playlistIndex < playlist.size) {
      return isUriM3U(playlist[playlistIndex])
    }

    return false
  }

  /**
   * Check if a specific URI is an m3u or m3u8 file/stream.
   */
  private fun isUriM3U(uri: Uri): Boolean {
    val lowerUrl = uri.toString().lowercase()
    return lowerUrl.contains(".m3u8") || lowerUrl.contains(".m3u") ||
      lowerUrl.endsWith(".m3u8") || lowerUrl.endsWith(".m3u")
  }

  /**
   * Save recently played for a specific URI
   */
  private suspend fun saveRecentlyPlayedForUri(
    uri: Uri,
    name: String,
  ) {
    runCatching {
      val filePath =
        when (uri.scheme) {
          "file" -> {
            uri.path ?: uri.toString()
          }

          "content" -> {
            contentResolver
              .query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null,
              )?.use { cursor ->
                if (cursor.moveToFirst()) {
                  val columnIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                  if (columnIndex != -1) cursor.getString(columnIndex) else null
                } else {
                  null
                }
              } ?: uri.toString()
          }

          else -> {
            uri.toString()
          }
        }

      // Get parsed video title from MPV
      // （同上：标题可能是整条直链，先给 api_key 打码再落库）
      val videoTitle = runCatching {
        redactUrlSecrets(PlayerLib.getPropertyString("media-title"))
      }.getOrNull()?.takeIf { it.isNotBlank() && it != name }

      // Get duration and file size from MPV
      var duration = runCatching {
        (PlayerLib.getPropertyDouble("duration") ?: 0.0).times(1000).toLong()
      }.getOrDefault(0L)

      if (duration <= 0L) {
        duration = getVideoDurationFromUri(uri)
      }

      val fileSize = runCatching {
        // Try multiple properties to get file size
        PlayerLib.getPropertyDouble("file-size")?.toLong()
          ?: PlayerLib.getPropertyDouble("stream-end")?.toLong()
          ?: 0L
      }.getOrDefault(0L)

      // Get video resolution from MPV
      val width = runCatching {
        PlayerLib.getPropertyInt("width") ?: PlayerLib.getPropertyInt("video-params/w") ?: 0
      }.getOrDefault(0)

      val height = runCatching {
        PlayerLib.getPropertyInt("height") ?: PlayerLib.getPropertyInt("video-params/h") ?: 0
      }.getOrDefault(0)

      RecentlyPlayedOps.addRecentlyPlayed(
        filePath = filePath,
        fileName = name,
        videoTitle = videoTitle,
        duration = duration,
        fileSize = fileSize,
        width = width,
        height = height,
        launchSource = "playlist",
        playlistId = playlistId,
      )

      Log.d(TAG, "Saved recently played (playlist): $filePath")
      Log.d(TAG, "  - fileName: $name")
      Log.d(TAG, "  - videoTitle: $videoTitle")
      Log.d(TAG, "  - duration: ${duration}ms")
      Log.d(TAG, "  - size: ${fileSize}B")
      Log.d(TAG, "  - resolution: ${width}x${height}")
      Log.d(TAG, "  - playlistId: $playlistId")
    }.onFailure { e ->
      Log.e(TAG, "Error saving recently played for playlist item", e)
    }
  }

  private fun getVideoDurationFromUri(uri: Uri): Long {
    return runCatching {
      val projection = arrayOf(MediaStore.Video.Media.DURATION)
      when (uri.scheme) {
        "content" -> {
          contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
              val idx = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
              if (idx >= 0) {
                val dur = cursor.getLong(idx)
                if (dur > 0L) return dur
              }
            }
          }
        }
        "file" -> {
          val path = uri.path
          if (path != null) {
            val selection = "${MediaStore.Video.Media.DATA} = ?"
            contentResolver.query(
              MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
              projection,
              selection,
              arrayOf(path),
              null,
            )?.use { cursor ->
              if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                if (idx >= 0) {
                  val dur = cursor.getLong(idx)
                  if (dur > 0L) return dur
                }
              }
            }
          }
        }
      }
      val retriever = android.media.MediaMetadataRetriever()
      try {
        when (uri.scheme) {
          "file" -> retriever.setDataSource(uri.path)
          // ⚠️ 网络地址（含本地代理 127.0.0.1）**不能**走 `setDataSource(Context, Uri)`：
          // 那个重载只认 content:// 和 file://，http 会直接抛 IllegalArgumentException。
          // 网络流必须用「url + 请求头」这个重载，让 MediaHTTPConnection 自己去取流。
          "http", "https" -> retriever.setDataSource(uri.toString(), emptyMap<String, String>())
          else -> retriever.setDataSource(this, uri)
        }
        retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
      } finally {
        runCatching { retriever.release() }
      }
    }.getOrDefault(0L)
  }

  private fun updateRecentlyPlayedDurationIfAvailable() {
    lifecycleScope.launch(Dispatchers.IO) {
      val durMs = runCatching {
        (PlayerLib.getPropertyDouble("duration") ?: 0.0).times(1000).toLong()
      }.getOrDefault(0L)
      if (durMs > 0L) {
        val uri = extractUriFromIntent(intent) ?: return@launch
        val filePath = when (uri.scheme) {
          "file" -> uri.path ?: uri.toString()
          "content" -> {
            contentResolver.query(
              uri,
              arrayOf(MediaStore.MediaColumns.DATA),
              null,
              null,
              null,
            )?.use { cursor ->
              if (cursor.moveToFirst()) {
                val columnIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                if (columnIndex != -1) cursor.getString(columnIndex) else null
              } else null
            } ?: uri.toString()
          }
          else -> uri.toString()
        }
        val fileSize = runCatching {
          PlayerLib.getPropertyDouble("file-size")?.toLong()
            ?: PlayerLib.getPropertyDouble("stream-end")?.toLong()
            ?: 0L
        }.getOrDefault(0L)
        val width = runCatching {
          PlayerLib.getPropertyInt("width") ?: PlayerLib.getPropertyInt("video-params/w") ?: 0
        }.getOrDefault(0)
        val height = runCatching {
          PlayerLib.getPropertyInt("height") ?: PlayerLib.getPropertyInt("video-params/h") ?: 0
        }.getOrDefault(0)
        // 标题可能是整条播放直链：写进「最近播放」前先给 api_key 打码
        val videoTitle = runCatching {
          redactUrlSecrets(PlayerLib.getPropertyString("media-title"))
        }.getOrNull()?.takeIf { it.isNotBlank() && it != fileName }

        RecentlyPlayedOps.updateVideoMetadata(
          filePath = filePath,
          videoTitle = videoTitle,
          duration = durMs,
          fileSize = fileSize,
          width = width,
          height = height,
        )
      }
    }
  }

  /**
   * Generate a unique identifier for this media for playback state/history.
   *
   * For local/offline files, uses fileName plus a hash of the file's stable full
   * path so that two files with the same name in different directories get
   * distinct playback histories.
   * For network streams via proxy (SMB/WebDAV/FTP), uses the stable network file path from intent extras.
   * For other network URIs (http/https/rtmp/etc.), uses a hash of the URI string to distinguish different streams.
   */
  private fun getMediaIdentifier(intent: Intent, fileName: String): String {
    // Check if this is a network file played via proxy (SMB/WebDAV/FTP)
    // Use the stable network file path instead of the temporary proxy URL
    val networkFilePath = intent.getStringExtra("network_file_path")
    val networkConnectionId = intent.getLongExtra("network_connection_id", -1L)

    if (networkFilePath != null && networkConnectionId != -1L) {
      // For network files via proxy: use connection ID + file path for stable identifier
      // 队列模式按当前下标取本片路径（networkFilePaths 与 playlist 同序）——
      //    只用单值 extra 的话，连播换片后进度键永远停留在第一片，看第二片存下的
      //    进度会记到第一片头上（用户「连播后每集进度都一样」就是它）
      val pathForCurrentItem = networkFilePaths.getOrNull(playlistIndex) ?: networkFilePath
      val identifier = "network_${networkConnectionId}_${pathForCurrentItem.hashCode()}"
      Log.d(
        TAG,
        "Using network file identifier: $identifier (connection: $networkConnectionId, path: $pathForCurrentItem)",
      )
      return identifier
    }

    val explicitFilePath = intent.getStringExtra("file_path")
    if (!explicitFilePath.isNullOrBlank()) {
      val identifier = app.marlboroadvance.mpvex.utils.media.MediaIdentifier.forLocalPath(explicitFilePath)
      Log.d(TAG, "Using explicit file path identifier: $identifier (path: $explicitFilePath)")
      return identifier
    }

    val uri = extractUriFromIntent(intent)
    return if (uri != null && (uri.scheme?.startsWith("http") == true || uri.scheme == "rtmp" || uri.scheme == "ftp" || uri.scheme == "rtsp" || uri.scheme == "mms")) {
      // For remote protocols: hash the URI so position is per-episode or per-stream.
      "${fileName}_${uri.toString().hashCode()}"
    } else if (uri != null) {
      // For local/file/content uris: include the full path so same-named files
      // in different directories don't collide.
      localMediaIdentifier(uri, fileName)
    } else {
      fileName
    }
  }

  /**
   * Generate a unique identifier for this media from a URI and name.
   *
   * For local/offline files, uses fileName plus a hash of the file's stable full
   * path so that same-named files in different directories are distinct.
   * For network URIs (http/https/rtmp/etc.), uses a hash of the URI string to distinguish different streams.
   */
  private fun getMediaIdentifierFromUri(uri: Uri, fileName: String): String {
    return if (uri.scheme?.startsWith("http") == true || uri.scheme == "rtmp" || uri.scheme == "ftp" || uri.scheme == "rtsp" || uri.scheme == "mms") {
      "${fileName}_${uri.toString().hashCode()}"
    } else {
      localMediaIdentifier(uri, fileName)
    }
  }

  /**
   * Builds a stable, directory-aware identifier for a local file URI.
   *
   * The identifier combines the display name with a hash of the file's full path
   * so that two files with the same name in different folders resolve to
   * different playback-history keys. The path is resolved to a value that stays
   * stable across app launches (unlike a temporary file descriptor).
   */
  private fun localMediaIdentifier(uri: Uri, fileName: String): String {
    val stablePath = resolveStableLocalPath(uri)
    return if (stablePath.isNullOrBlank()) {
      // Fallback: keep the previous filename-only behavior if we can't resolve a path.
      fileName
    } else {
      // Delegate to the shared helper so deletion/rename cleanup keys match exactly.
      app.marlboroadvance.mpvex.utils.media.MediaIdentifier.forLocalPath(stablePath)
    }
  }

  /**
   * Resolves a stable, persistent path string for a local file URI, including its
   * directory. Returns null if no stable path can be determined.
   *
   * - file:// -> the URI path (already the full filesystem path)
   * - content:// -> the real filesystem path via MediaStore DATA, falling back to
   *   RELATIVE_PATH + DISPLAY_NAME, then the URI string itself.
   *
   * Note: [Uri.resolveUri] is intentionally NOT used here because it returns a
   * temporary /proc/self/fd file descriptor for content URIs, which changes every
   * session and would not be a stable key.
   */
  private fun resolveStableLocalPath(uri: Uri): String? = runCatching {
    val explicitFilePath = intent.getStringExtra("file_path")
    if (!explicitFilePath.isNullOrBlank() && (uri == extractUriFromIntent(intent) || playlistIndex <= 0)) {
      return explicitFilePath
    }
    when (uri.scheme) {
      "file" -> uri.path
      "content" -> {
        contentResolver.query(
          uri,
          arrayOf(MediaStore.MediaColumns.DATA),
          null,
          null,
          null,
        )?.use { cursor ->
          if (cursor.moveToFirst()) {
            val columnIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
            if (columnIndex != -1) cursor.getString(columnIndex) else null
          } else {
            null
          }
        }?.takeIf { it.isNotBlank() } ?: resolveRelativeContentPath(uri) ?: uri.toString()
      }

      else -> uri.toString()
    }
  }.onFailure { e ->
    Log.e(TAG, "Error resolving stable local path for $uri", e)
  }.getOrNull()

  /**
   * Fallback for content URIs where MediaStore DATA is unavailable (e.g. on newer
   * Android versions): builds a stable path from RELATIVE_PATH + DISPLAY_NAME.
   */
  private fun resolveRelativeContentPath(uri: Uri): String? = runCatching {
    contentResolver.query(
      uri,
      arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME),
      null,
      null,
      null,
    )?.use { cursor ->
      if (cursor.moveToFirst()) {
        val relIdx = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
        val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
        val relative = if (relIdx != -1) cursor.getString(relIdx) else null
        val name = if (nameIdx != -1) cursor.getString(nameIdx) else null
        if (!relative.isNullOrBlank() && !name.isNullOrBlank()) {
          val relPath = "$relative$name".trimStart('/')
          val storageDir = android.os.Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
          "$storageDir/$relPath"
        } else {
          null
        }
      } else {
        null
      }
    }
  }.getOrNull()

  /**
   * Returns true only when the given URI points at a LOCAL file that no longer
   * exists on disk. Network streams, content URIs we can't resolve to a path,
   * and existing files all return false (we don't want false positives that
   * would block legitimate playback).
   */
  private fun isLocalFileMissing(uri: Uri): Boolean {
    // Never treat network streams as "missing".
    if (uri.scheme?.startsWith("http") == true ||
      uri.scheme == "rtmp" || uri.scheme == "rtsp" ||
      uri.scheme == "mms" || uri.scheme == "ftp" || uri.scheme == "ftps"
    ) {
      return false
    }

    val path = when (uri.scheme) {
      "file" -> uri.path
      "content" -> resolveStableLocalPath(uri)?.takeIf { it.startsWith("/") }
      else -> uri.path?.takeIf { it.startsWith("/") }
    } ?: return false

    return runCatching { !File(path).exists() }.getOrDefault(false)
  }

  private fun generatePlaylistFromFolder(currentPath: String) {
    lifecycleScope.launch(Dispatchers.IO) {
      runCatching {
        val currentFile = File(currentPath)
        if (!currentFile.exists()) return@runCatching

        val parentFolder = currentFile.parentFile ?: return@runCatching

        val videoExtensions = FileTypeUtils.VIDEO_EXTENSIONS

        val files = parentFolder.listFiles { file ->
          file.isFile &&
            FileTypeUtils.isVideoFile(file) &&
            !FileFilterUtils.shouldSkipFile(file)
        } ?: return@runCatching

        val launchSource = intent.getStringExtra("launch_source") ?: ""
        val siblingFiles = if (launchSource == "video_list" || launchSource == "recently_played_button" || launchSource == "first_video_button") {
          val videoSortType = browserPreferences.videoSortType.get()
          val videoSortOrder = browserPreferences.videoSortOrder.get()
          val bucketId = parentFolder.absolutePath.replace("\\", "/")
          val videosInFolder =
            app.marlboroadvance.mpvex.repository.MediaFileRepository.getVideosForBuckets(
              context,
              setOf(bucketId)
            )
          val sortedVideos = app.marlboroadvance.mpvex.utils.sort.SortUtils.sortVideos(videosInFolder, videoSortType, videoSortOrder)
          sortedVideos.mapNotNull { video -> files.find { it.absolutePath == video.path } }
        } else {
          files.sortedWith { f1, f2 -> app.marlboroadvance.mpvex.utils.sort.SortUtils.NaturalOrderComparator.DEFAULT.compare(f1.name, f2.name) }
        }

        if (siblingFiles.size <= 1) return@runCatching

        val newPlaylist = siblingFiles.map { it.toUri() }

        val newIndex = siblingFiles.indexOfFirst { it.absolutePath == currentFile.absolutePath }

        if (newIndex != -1) {
          withContext(Dispatchers.Main) {
            playlist = newPlaylist
            playlistIndex = newIndex
            Log.d(TAG, "Auto-playlist generated: ${playlist.size} videos")
            // Re-initialize shuffle now that playlist is available
            if (viewModel.shuffleEnabled.value) {
              onShuffleToggled(true)
            }
          }
        }
      }.onFailure { e ->
        Log.e(TAG, "Failed to auto-generate playlist", e)
      }
    }
  }

  /**
   * Check if the current playlist is an M3U playlist (sourced from database).
   */
  fun isCurrentPlaylistM3U(): Boolean = isM3uPlaylist

  companion object {
    private const val DIRECT_OUTPUT_CODEC_WATCHDOG_MS = 3_500L

    /**
     * 起播看门狗的等待上限（毫秒）。到点还没有 `FILE_LOADED` 就提示「连不上视频源」。
     *
     * 取 40 秒的理由：正常片源（含 302 + 网盘直链）通常 1～3 秒就 `file-loaded`；
     * 服务端第一次 probe strm 远端源那种慢路径确实可能十几秒，40 秒能把它们放过去，
     * 又不会让「反代挂了」这种必然失败的场景把用户永远按在加载圈上。
     * 注意它**只是提示**，不中断播放 —— 见 [startStartupWatchdog]。
     */
    private const val STARTUP_WATCHDOG_MS = 40_000L
    /**
     * Intent action used to return playback result data to the calling activity.
     */
    private const val RESULT_INTENT = "app.marlboroadvance.mpvex.ui.player.PlayerActivity.result"

    /**
     * 「本次加载没有字幕存档」的哨兵值。用 [Int.MIN_VALUE] 而不是 0 / -1：
     * mpv 的空轨道（`sid=no`）读回来就是 -1，必须和「压根没有存档」区分开 ——
     * 前者要如实恢复成「字幕关着」，后者则完全不该碰字幕选择。
     */
    private const val NO_SAVED_SUBTITLE_SELECTION = Int.MIN_VALUE

    /**
     * intent 里指定播放内核的 extra key（详情页长按播放按钮 → 备用内核）。
     * 值为 [EngineKind.name]（"MPV" / "EXO"），缺省回退到设置里的默认内核。
     */
    const val EXTRA_ENGINE = "engine"

    /** GSY 底下的解码内核（"IJK" / "EXO"），交给 [GsyPlayerActivity] 时带上 */
    const val EXTRA_GSY_KERNEL = "gsy_kernel"

    /**
     * 通知栏封面截图的宽度（像素）（清单 #20 必修 4）。
     *
     * 原来是 `grabThumbnail(1080)` —— **按高度还是宽度不确定**，但无论哪个，
     * 一张 1080 级的图解码成 ARGB_8888 都在 2MB 以上（1080 宽×约 600 高×4B ≈ 2.6MB），
     * 而 `MediaPlaybackService.thumbnail` 是静态字段，一路上还有多处引用。
     *
     * 640 是个够用的值：Android 通知栏的大图标在标准分辨率下也就是
     * `Notification.largeIcon` 那一档，实际显示尺寸通常 < 300dp，
     * 640 宽在 xxhdpi 上仍然绰绰有余，视觉上看不出差别。
     *
     * 省下的是实打实的 4 倍内存 + 4 倍拷贝时间，而这份内存是**要一直挂在进程上**的。
     */
    private const val NOTIFICATION_THUMBNAIL_SIZE = 640

    /**
     * Constant for "brightness not set".
     */
    private const val BRIGHTNESS_NOT_SET = -1f

    /**
     * `onDestroy` 里等存档协程收尾的上限（毫秒）（清单 #20）。
     *
     * 原本是 `runBlocking { job.join() }` **无限等**，在慢机器 / 数据库锁 /
     * 磁盘满的时候会直接 ANR。留一个上限后最坏情况是「进度晚一点到账」，
     * 而晚到账本身不会丢数据（onPause 退出那次已经同步写过一遍）。
     *
     * 取 500ms：要能覆盖 Room 首次建表 + WAL fsync 的典型耗时，
     * 又不至于让用户看着「退出应用」明显卡顿。
     */
    private const val SAVE_JOIN_BUDGET_MS = 500L

    /**
     * 退出小窗后等「终态稳定」的时长（毫秒）。
     *
     * 展开回全屏要等系统把活动真正 resume 起来（小窗放大动画 + 配置变更重建），
     * 关闭小窗则要等过渡动画走完、活动停止。取 700ms：短到用户察觉不到清理延迟，
     * 又长到足以让上面两种去向停在各自稳定的状态上 —— 判据只看这个终态，不看中间的回调顺序。
     */
    private const val PIP_EXIT_SETTLE_MS = 700L

    /**
     * 等 mpv 进入 idle 的上限（毫秒）（清单 #20）。
     *
     * 与原先的 `Thread.sleep(100)` 同量级 —— **最坏情况不比以前更差**，
     * 典型情况（quit 很快被处理）只等几毫秒。
     */
    private const val MPV_IDLE_WAIT_BUDGET_MS = 100L

    /**
     * 上面那个轮询的间隔（毫秒）。
     *
     * 5ms 足够：mpv 处理命令的粒度远大于 5ms，再密只是白烧 CPU。
     */
    private const val MPV_IDLE_POLL_INTERVAL_MS = 5L

    /**
     * Constant used when playback position is not set.
     */
    private const val POSITION_NOT_SET = 0

    /**
     * Maximum volume for MPV in percent.
     */
    private const val MAX_MPV_VOLUME = 100

    /**
     * Milliseconds-to-seconds conversion factor.
     */
    private const val MILLISECONDS_TO_SECONDS = 1000

    /**
     * Factor to divide subtitle and audio delays to convert from ms to seconds.
     */
    private const val DELAY_DIVISOR = 1000.0

    /**
     * 时长看守的采样间隔。
     *
     * 1 秒一拍：判据是「播到的位置有没有跑出总时长」，TS 报错的那些值通常小到
     * 几秒就露馅，慢一拍就多看一眼 100% 的进度条。开销可以忽略（一次 `time-pos`
     * 读 + 两次数值比较），而且一旦自洽就立刻退出，正常的片子上只多跑一两拍。
     */
    private const val DURATION_WATCHDOG_INTERVAL_MS = 1000L

    /**
     * 判「时长自洽」的容差（秒）。
     *
     * 位置落在 `总时长 - 1s` 以内就当 mpv 说得对：片尾那一下 `time-pos` 与
     * `duration` 本来就贴得很近，容差太小会把正确的时长误判成错的。
     */
    private const val DURATION_WATCHDOG_TOLERANCE_SEC = 1.0

    /**
     * 起步宽限（秒）：位置走到这个数之前不判 mpv 的「0 时长」是错的。
     *
     * `.mts` 的时长要靠 seek 到尾部扫 PTS，本身就要几百毫秒到一两秒（网络源更慢），
     * 太早判会白读一段流去探。
     */
    private const val DURATION_PROBE_GRACE_SEC = 3.0

    /**
     * 一部片最多探几轮。
     *
     * 给 3：第一轮常在刚起播时，码率还没估稳；多播几秒后再探一次往往就准了。
     * 3 轮还探不出来，说明这条流确实没有可用长度（直播 / 长度未知），
     * 继续探只是白白多读数据。
     */
    private const val MAX_DURATION_PROBES = 3

    /**
     * 判「时长离谱」的倍数（v179）：声称的时长超过
     * `file-size × 8 ÷ 码率`（这份文件物理上能装下的时长）这么多倍，就不是估算误差。
     *
     * 取 8 而不是 2、4：`video-bitrate` 在 VBR 片源上报的可能是**瞬时峰值**，
     * 高估两三倍很正常，容量因此被低估两三倍。而真正要拦的巨值是**一个量级以上**
     * 的偏差（用户实测 40 分钟 → 几百小时 ≈ 400 倍），8 倍的门既兜得住，
     * 又不会把码率抖动误判成错误。详见 `isDurationOversized`。
     */
    private const val DURATION_OVERSIZE_FACTOR = 8.0

    /**
     * 续播位置离片尾小于这个秒数就视为"已经看完"，从头开始播。
     *
     * 防止把 `-1` 秒级的续播位置写进播放器：那样会让 mpv / GSY 一开局就 seek 到结束点，
     * IJK 立刻回调播放完成，上层按「播放结束」把 Activity 关掉。
     */
    private const val RESUME_TAIL_GUARD_SEC = 5.0

    /**
     * Default playback speed (1.0 = normal).
     */
    private const val DEFAULT_PLAYBACK_SPEED = 1.0

    /**
     * Default subtitle speed (1.0 = normal).
     */
    private const val DEFAULT_SUB_SPEED = 1.0

    /**
     * General tag for logging from PlayerActivity.
     */
    const val TAG = "mpvex"
  }
}

/**
 * 「出画面前」的加载层：从进入播放器到首帧真正上屏之间显示加载动画。
 *
 * 之前这段只有一片黑（视频 Surface 已创建但还没有内容），用户分不清是在加载还是卡死了。
 *
 * ## 判据为什么是 `MPV_EVENT_PLAYBACK_RESTART` 而不是 mpv 的 `vo-configured`
 *
 * mpv 文档对 `vo-configured` 的定义是「VO 是否已配置好，通常对应视频窗口是否可见」，
 * 听起来正好合适 —— 但它在 `vo_reconfig2()` 返回时就为 yes，**早于第一帧 `flip_page`**。
 * 拿它当判据 = 加载动画先消失、再黑一下、画面才浮现，**比不显示更难看**。
 * `PLAYBACK_RESTART` 在日志顺序上排在 `first video frame after restart shown` 之后。
 *
 * 这与视界流那条踩过的坑是同一个（见 `FeedViewModel.buffered` 的注释：
 * 判据早一步就会「转圈消失 → 黑屏 → 画面浮现」）。
 *
 * ## 为什么淡出而不是硬切
 *
 * 硬切的话，哪怕只差一两个 vsync 也会被看成「闪了一下」。
 * 淡出期间画面从动画背后浮上来，观感上就是无缝衔接。
 *
 * ⚠️ 必须是**顶层函数**（放在类的右花括号之外），不是类的方法 ——
 *   写在 `companion object` 里的话，普通 `private fun` 拿不到 `@Composable` 的
 *   调用环境，编译会报一串「@Composable invocations can only happen from…」。
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun PlayerFirstFrameLoading(
  viewModel: PlayerViewModel,
  modifier: Modifier = Modifier,
) {
  // ⚠️ 不能从 ViewModel 拿偏好：`PlayerViewModel.playerPreferences` 是 **private**
  //   （PlayerViewModel.kt:87）。这里自己注入一份 —— 偏好是 Koin 单例，读的是同一个值
  //   （PlayerControls.kt:858 也是就地注入后读的）。
  val playerPrefs = koinInject<PlayerPreferences>()
  // ⚠️ 三个同名 `collectAsState`（红线 38）：
  //   ① Compose 的 `StateFlow.collectAsState(initial)`（本文件顶部 import 的就是它，
  //      上面 `firstFrameRendered` 用的这个）；
  //   ② 本项目的 `Flow.collectAsState(scope, initial)`（返回 T?，PlayerViewModel.kt:2232）；
  //   ③ 本项目的 `Preference<T>.collectAsState()`（**无参**扩展，
  //      preferences/preference/Preference.kt:43）—— `showLoadingCircle` 是
  //      `Preference<Boolean>`，要的是这个。
  //    同文件 import 两个同名函数不冲突：靠接收者类型重载分辨
  //    （MainActivity.kt:35+59 同时 import 了两个，同样用法）。
  val showLoadingCircle by playerPrefs.showLoadingCircle.collectAsState()

  val firstFrameRendered by viewModel.firstFrameRendered.collectAsState()

  if (!showLoadingCircle) return

  AnimatedVisibility(
    visible = !firstFrameRendered,
    enter = fadeIn(tween(120)),
    exit = fadeOut(tween(260)),
    modifier = modifier,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      // 96dp 是**基准**尺寸（还会乘用户设的缩放系数，默认 1.1×）—— 与缓冲转圈
      // （PlayerControls.kt:866）同基准 ⇒ 首帧层与缓冲层接力时画面不跳。
      // ⚠️ 用 size 参数而不是 Modifier.size，否则「加载动画大小」缩放对它不生效。
      // 压在画面上，所以固定白色半透明（主题色在视频上基本看不见）。
      app.marlboroadvance.mpvex.ui.theme.AppLoadingIndicator(
        size = 96.dp,
        tint = Color.White.copy(alpha = 0.85f),
      )
      // ── 文字提示（原来只有转圈）──
      // 只有动画时用户分不清「在加载」和「卡死了」，尤其网络播放要等好几秒。
      // 第二行是**兜底说明**：死链在起播前已被拦掉（见 EmbyClient.resolveStreamUrl），
      // 但「地址有效却极慢」还是会长时间停在这一屏，得给用户一句能对应上的话。
      Spacer(Modifier.height(14.dp))
      Text(
        text = "正在加载…",
        color = Color.White.copy(alpha = 0.75f),
        fontSize = 13.sp,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = "若长时间停在这里，可能是网络不稳或直链已过期",
        color = Color.White.copy(alpha = 0.42f),
        fontSize = 11.sp,
      )
    }
  }
}
