package app.marlboroadvance.mpvex.ui.player.feed

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.LayoutInflater
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.domain.dislike.DislikeRepository
import app.marlboroadvance.mpvex.domain.emby.EmbyClient
import app.marlboroadvance.mpvex.domain.emby.EmbyRepository
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.privacy.AppBackgroundBlurController
import app.marlboroadvance.mpvex.ui.player.HDRFormat
import app.marlboroadvance.mpvex.ui.player.MobileDataPlaybackGuard
import app.marlboroadvance.mpvex.presentation.components.MobileDataPrompt
import app.marlboroadvance.mpvex.presentation.components.MobileDataWarningDialog
import app.marlboroadvance.mpvex.ui.theme.MpvexTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** 多久还没拿到时长就判定加载失败 */
private const val LOAD_TIMEOUT_MS = 15_000L

/**
 * mpv 已经下发 loadfile、却迟迟没有 duration / 画面时，第一次重载的等待时间。
 *
 * 这条只兜「命令丢了 / 输出面还没接好」这一类；重载仍失败就等 [LOAD_TIMEOUT_MS]
 * 的正常看门狗报错，不再无限重试。
 */
private const val MPV_STALL_RETRY_MS = 4_000L

/**
 * 翻页时「撤到一半又得重新加载」的宽限时长（毫秒）。
 *
 * 新页已经接手但首帧还没上屏的那几十毫秒里，先不要把加载圈打回来 —— 相邻页通常
 * 早就 prepared 好了，宽限这点时间足够它把第一帧画上去，用户就不会看到「圈闪一下」。
 * 反过来，真的没画面（网络慢 / 解码卡住）时它也只是让圈晚 0.4 秒出现。
 */
private const val LOADING_GRACE_MS = 400L

/** 拖进度时最多多久把预览位置真正下发一次给内核 */
private const val SEEK_PREVIEW_INTERVAL_MS = 120L

/**
 * 拖到片尾松手后的提示文案。
 *
 * 停住不翻页是**有意的**（见 `FeedEndGuard`），但屏幕上确实什么都没发生 ——
 * 不给一句话，用户只会以为拖坏了或者卡住了。
 */
private const val FEED_END_HINT = "已到片尾，上滑看下一条"

/**
 * 位置小于这个值就算「已经在开头」—— 用于区分「真的播完了」与「刚被拨回开头重播」。
 *
 * 自动切走时那一条会停在 `STATE_ENDED`（ExoPlayer）/ `eof-reached`（mpv），用户滑回来
 * 后实例被拨回 0 重新播。但两个内核的「结束」标志都是**异步**才复位的，复位前的那一拍
 * 心跳会看到「已结束 + 位置在开头」。按状态判就会再切一次，按位置判才是对的。
 */
private const val FEED_RESTART_HEAD_TOLERANCE_MS = 1_000L

/**
 * 「视界流」——仿抖音竖屏上下滑动连播的播放器（ExoPlayer 多实例版）。
 *
 * ── 为什么现在是「一页一个实例」而不是「一个画面换源」 ──
 * 这一版把内核从 mpv 换成了 ExoPlayer，原因就在这一点上：
 * mpv 是进程级单例（一个进程只能有一个解码实例），滑动时只能换它的源来播放，
 * 「打开 → 探测 → 出首帧」这段时间屏幕是空的，肉眼可见地卡一下。
 * ExoPlayer 没有这个限制，[ExoPlayerPool] 会让相邻几条**各自持有一个实例**并提前
 * 把自己缓冲到就绪 —— 手指刚到位，那一条早就在手上握着了，切过去只需要打开播放。
 *
 * ── 为什么只用 ExoPlayer 的画面、不用它的控件 ──
 * 本页的控件全在 [FeedScreen] 里用 Compose 画。ExoPlayer 自带的控制器一旦冒出来，
 * 屏幕上就两套 UI 打架 —— 所以每一页的画面容器（view_feed_video.xml）里都写着
 * `use_controller=false`，播放器那边天生不提供任何控件。
 *
 * ── 手势如何三分 ──
 * 见 [FeedGestures]：中间带的竖直滑动完全不拦，交给 [VerticalPager] 翻页；
 * 左右两条边缘带在按下瞬间就被认领下来做亮度 / 音量；横向统一做进度调节。
 */
class VerticalFeedActivity : ComponentActivity(), FeedPlayerController, FeedGestureHost, KoinComponent {

  private val embyRepository: EmbyRepository by inject()

  /** 「标记为不喜欢」的仓库。ViewModel 靠它读快照 / 写标记，UI 不直接碰。 */
  private val dislikeRepository: DislikeRepository by inject()

  /**
   * 亮度记忆的存放处。
   *
   * 只用它的全局那一路（`remember_brightness` + `default_brightness`），
   * **不接按剧记忆**：视界流是滑着刷的场景，滑过去的那条下次基本不会滑回来，
   * 按剧记在这里没有意义（同类开关仍在，主播放器那边照旧生效）。
   */
  private val playerPreferences: PlayerPreferences by inject()

  private lateinit var viewModel: FeedViewModel
  private lateinit var pool: ExoPlayerPool
  private lateinit var audioManager: AudioManager

  /** 三条手势要显示出来的状态（指示条、预览卡片） */
  private val gestureUi = FeedGestureUi()

  private var tickerJob: Job? = null
  private var isExiting = false

  /**
   * 视界流页面的起播门控：移动数据网络下等用户在提醒框里确认后才为 true。
   * 门控关闭期间所有起播路径（池子 prepare / mpv 起播 / 重载 / 自动续播）都不执行，
   * 避免相邻页预加载在用户点「取消播放」前就把流量花出去。
   */
  private var playbackAllowed by mutableStateOf(true)

  /** 待确认的移动数据起播（Compose 三按钮弹窗，状态驱动）。 */
  private var mobileDataPrompt by mutableStateOf<MobileDataPrompt?>(null)

  /** 同一条片子播完不应该反复触发「下一个」 */
  private var endHandled = false

  /**
   * 「播完」闸门：拖进度拖到片尾时不许当成播完（判据见 [FeedEndGuard]）。
   *
   * 两个内核的「结束」信号都只看**结果** —— ExoPlayer 看位置是否到了 `duration -
   * 提前量`，mpv 看 `eof-reached` —— 而 `seek` 到片尾会让两者立刻成立。没有这道
   * 闸门，横向拖进度一把拖到底就会当场翻到下一条（常常发生在手指还没松开的时候）。
   */
  private val endGuard = FeedEndGuard()

  // ── mpv 兜底（只服务个别条目，界面不变）──
  //
  // 内置内核解不了的文件（wmv / asf / rmvb、本机没有对应解码器的编码）交给 mpv。
  // 但**不跳进 mpv 播放页** —— 那会把视界流这套「一屏一条」的简洁界面整个换掉。
  // 这里只叠一层 mpv 的画面（FeedMpvEngine 的 SurfaceView），控件仍然由 FeedScreen 画。
  //
  // mpv 是进程级单例，所以「同一时刻只有一条在用 mpv」：
  // 滑走 → stop（声音立刻停，内核让回空闲）；滑回来 → 重新 play 这一条；
  // 其余条目一律照常走默认引擎（ExoPlayer）。

  private lateinit var mpvEngine: FeedMpvEngine

  /** 已经交给 mpv 的条目下标；这些页不再建 ExoPlayer 实例（池里同样记一份） */
  private val mpvServed = mutableStateListOf<Int>()

  /** mpv 的画面层是否已经挂在窗口里（建好后常驻，靠 visibility 开关） */
  private var mpvHostReady by mutableStateOf(false)

  /** mpv 画面层当前是否可见 */
  private var mpvVisible by mutableStateOf(false)

  /** 正在用 mpv 播放的条目下标；`-1` = 没有 */
  private var mpvIndex = -1

  /** 本条已经触发过一次「加载停滞重试」的下标；换条时重置。 */
  private var mpvRetriedIndex = -1

  /** 离开某条 mpv 条目时的播放位置（秒），滑回来时据此续播 */
  private val mpvResumeSec = HashMap<Int, Double>()

  /**
   * 这一条当前是否应由 mpv 负责（唯一判据，别在别处直接比较 `mpvServed` / `mpvIndex`）。
   *
   * - 队列锁定到 mpv（[FeedKernelMode.MPV]）：**所有**条目都归 mpv，不再先走内置内核；
   * - 队列锁定到内置（[FeedKernelMode.MEDIA]）：谁都不归 mpv；
   * - 自动（[FeedKernelMode.AUTO]）：只有此前被预判 / 兜底 / 手动交给 mpv 的条目归它。
   *
   * 在组合期调用会同时订阅 [FeedViewModel.kernelMode] 与 [mpvServed]，
   * 模式一换页面就重组去接对应的画面层（见 [FeedVideoPage]）。
   */
  private fun mpvOwns(index: Int): Boolean = when (viewModel.kernelMode) {
    FeedKernelMode.MPV -> true
    FeedKernelMode.MEDIA -> false
    FeedKernelMode.AUTO -> index in mpvServed
  }

  /** 本次起播的时刻，用来做加载看门狗 */
  private var loadStartedAt = 0L

  /**
   * 「画面已经显示过、但当前页还没出帧」的起始时刻（0 = 不在这个状态）。
   *
   * 翻页时 Pager 的当前页已经换过去，可它的首帧还要几十毫秒 —— 这段时间里如果
   * 立刻把 [FeedViewModel.buffered] 压回 false，加载圈会在每次翻页时闪一下。
   * 所以先记时刻、超过 [LOADING_GRACE_MS] 才真的退回加载态。
   */
  private var blankSinceAt = 0L

  // ── 拖进度节流 ──
  private var seekPreviewTargetMs = 0L
  private var lastPreviewCommitAt = 0L
  private var wasPlayingBeforeSeek = false

  /** 最后一次 seek 的落点是否已在片尾区间（松手后据此提示，并让闸门判死这一轮） */
  private var seekParkedAtEnd = false

  // ── 系统手势让位区 ──
  private var _topInsetPx by mutableFloatStateOf(0f)
  override val topInsetPx: Float get() = _topInsetPx
  private var _bottomInsetPx by mutableFloatStateOf(0f)
  override val bottomInsetPx: Float get() = _bottomInsetPx

  // ── 亮度 / 音量 ──
  private var brightnessValue by mutableFloatStateOf(0.6f)
  private var volumeValue by mutableFloatStateOf(0.5f)

  override val brightnessFraction: Float get() = brightnessValue
  override val volumeFraction: Float get() = volumeValue
  override val landscape: Boolean get() = viewModel.landscape

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // ── 边界一：空列表 ──
    // 随机没抽到任何东西时不该进这个页面：一个黑屏且什么都做不了的 Activity
    // 比「不启动」更难解释。
    val items = readItems(intent)
    if (items.isEmpty()) {
      finish()
      return
    }

    // 移动数据网络提醒：整场视界流只确认一次；确认前不建池 / 不 prepare，避免预加载偷跑流量。
    // 弹窗改为状态驱动的 Compose 组件（与播放器同一套主题），setContent 里渲染。
    if (MobileDataPlaybackGuard.shouldConfirm(this, playerPreferences, items.firstOrNull()?.url, alreadyConfirmed = false)) {
      playbackAllowed = false
      mobileDataPrompt = MobileDataPrompt(
        uri = items.firstOrNull()?.url ?: "",
        onContinue = { playbackAllowed = true },
        onCancel = { finish() },
      )
    }

    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    volumeControlStream = AudioManager.STREAM_MUSIC
    audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

    viewModel = ViewModelProvider(
      this,
      FeedViewModel.factory(
        initialItems = items,
        embyRepository = embyRepository,
        dislikeRepository = dislikeRepository,
        libraryId = intent.getStringExtra(EXTRA_LIBRARY_ID),
        favoritesOnly = intent.getBooleanExtra(EXTRA_FAVORITES_ONLY, false),
      ),
    )[FeedViewModel::class.java]

    pool = ExoPlayerPool(
      context = this,
      // 三类失败三条路（见 FeedFailureKind）：
      // · 解码类 → 先就地切 FFmpeg 软解，不行再换内核；
      // · 容器类 → **跳过软解**直接换内核。NextLib 只补解码器、不补解复用器，
      //   容器拆不开时换解码器不可能变好，多走一轮只是让用户多看一次「转圈 → 黑一下」；
      // · 其它（网络 / IO / DRM）→ 换什么都没用，如实报错。
      // ⚠️ 只对**当前这条**兜底：相邻页的失败等它成为当前条再说 —— 用户还没看到它，
      // 提前重建会白占一个解码器，还会把预缓冲攒好的进度丢掉。
      onError = { index, reason, kind ->
        if (kind == FeedFailureKind.OTHER) {
          viewModel.errors[index] = reason
        } else {
          handlePlaybackFailure(index, reason, kind)
        }
      },
      // 帧**真的画到屏幕上**了（不是「渲染器交出去了」）→ 整份状态一起抄回来：
      // 加载圈在这一刻才撤、进度条同时拿到真实时长。只把 buffered 置真是不够的 ——
      // 那样进度条还得再等 250ms 的心跳才有数字。
      onFrameVisible = { index ->
        // 帧真的上屏 = 这条已经在正常播放：任何早先留下的错误提示都必须撤销。
        // 相邻页预加载时报的容器错误、旧实例的迟到 onPlayerError 都可能残留到这里。
        viewModel.errors.remove(index)
        if (index == viewModel.index) viewModel.applySnapshot(pool.snapshotOf(index))
      },
      // strm 能播的关键（见 ExoPlayerPool.defaultHttpHeaders 的说明）：
      // UA 必须与主播放器（mpv）以及直链预解析探测用的是**同一个常量**，
      // 否则网盘直链的签名校验对不上，服务器直接 403（现象：「strm 提示服务器拒绝」）。
      defaultHttpHeaders = feedStreamHeaders(items),
    )
    // 亮度：记忆过就用记忆值，并且**窗口也要真的压下去** ——
    // 光把指示条的起点改成记忆值没用，屏幕还是系统亮度，用户看到的仍是「没记住」。
    // 没记忆时保持 window 的 screenBrightness = BRIGHTNESS_OVERRIDE_NONE（跟随系统），
    // 这才是「不动系统设置」的实际含义：只在有明确意图时才接管。
    val rememberedBrightness = rememberedBrightness()
    brightnessValue = rememberedBrightness ?: readSystemBrightness()
    if (rememberedBrightness != null) applyWindowBrightness(rememberedBrightness)
    volumeValue = readSystemVolume()
    mpvEngine = FeedMpvEngine(this)

    setupSystemGestureInsets()

    setContent {
      val density = LocalDensity.current
      MpvexTheme {
        val pagerState = rememberPagerState(
          initialPage = viewModel.index.coerceAtLeast(0),
          pageCount = { viewModel.items.size },
        )

        // 横竖屏切换期间为 true：这段时间里 Pager 的页码不作数。
        // 屏幕尺寸一变，Pager 会按新的页高重新换算当前的滚动偏移，可能顺势吸附到
        // 相邻页上 —— 那是布局的副作用，不是用户在翻页，所以既不能拿它去改「当前条」，
        // 也不能让它决定画面。用户看到的「点翻转，画面却换成了下一条」就是这么来的。
        var orientationLock by remember { mutableStateOf(false) }

        // 预加载：页码一变（含滑动途中）就把窗口内三页备好、接好画面。
        // 这是「滑过去就有画面」的来源，所以必须跟着实时页码走，不能等落定。
        LaunchedEffect(pagerState.currentPage, viewModel.items.size, playbackAllowed) {
          // 移动数据提醒还没确认：一帧都不 prepare，等确认后这个 effect 会重跑
          if (!playbackAllowed) return@LaunchedEffect
          val page = pagerState.currentPage
          // 页码一变（哪怕还在滑动途中）就先把 mpv 那条停掉：相邻页这一刻要接手播放，
          // 两边同时出声就是双音轨。**必须先停 mpv 再让池子起播** —— 顺序反了会有
          // 一小段两条音轨叠在一起的时刻（ExoPlayer 起播只要几毫秒）。
          // 但自动续播时 Pager 会动画经过中间页，目标页才是这一程真正要落的页：
          // 如果 mpv 正在服务的就是目标页（例如连续两条 rmvb），中间页不能把它停掉，
          // 否则落定后 `syncMpvWithIndex` 可能已经错过（settledPage 早已发出），
          // 画面就停在上一帧。手动滑动时 targetPage 是用户要去的页，照常先停。
          leaveMpvFor(page, pagerState.targetPage)
          // 队列锁定到 mpv（[FeedKernelMode.MPV]）时整队不再碰内置内核：
          // 不预判、不调 onPageChanged —— 池子那边 skipAll 也不会为任何页建实例，
          // 这一页由落定后的 syncMpvWithIndex 直接交给 mpv。这正是「禁用自动回退」。
          val mpvLocked = viewModel.kernelMode == FeedKernelMode.MPV
          if (!mpvLocked) {
            // 起播前预判：内置内核必解不了的容器/编码在这里就交给 mpv，
            // 用户不必先看两轮失败（判据见 startPlanOf）。必须先于 onPageChanged：
            // 那一调会把这一页标记成 skipped，池子才不会白建一个必然失败的实例。
            // ⚠️ 横竖屏切换期间不做：那几帧里 Pager 的页码是布局副作用带出来的漂移值，
            // 照它起 mpv 会「先响一下别的片子」。漂移窗口只有两帧，不预判不影响结果 ——
            // 兜底链照样会把这一条送到 mpv，只是多花一轮。
            // ⚠️ 只在默认模式做：锁定内置内核时预判会把条目推给 mpv，违背「固定内核」。
            if (!orientationLock && viewModel.kernelMode == FeedKernelMode.AUTO) preRouteToMpv(page)
            pool.onPageChanged(
              center = page,
              urlOf = { index -> viewModel.items.getOrNull(index)?.url },
              preferFfmpeg = { index ->
                viewModel.items.getOrNull(index)?.let { startPlanOf(it) == FeedStartPlan.FFMPEG } == true
              },
            )
          }
          if (!orientationLock) {
            // 相邻那条在用户滑过来之前就已经 prepare 完，它的真实时长、进度、首帧
            // 状态全都在手边 —— 一次抄回来，UI 不需要先退回「未知」再等心跳填。
            // 只在这一页**就是当前条**时才抄：滑动途中 currentPage 会先于 settledPage
            // 变成下一页，此刻 vm.index 还没跟上，抄进去的会是一份对不上号的进度。
            if (page == viewModel.index) applySnapshotFor(page)
            endHandled = false
            // 换页 = 换了一张片子：闸门的累计只对上一张有意义，必须一起清零
            endGuard.reset()
            loadStartedAt = SystemClock.elapsedRealtime()
          }
        }

        // 落定 → 「当前条」。用 settledPage 而不是 currentPage：后者在滑动途中一直在变，
        // 而且会被上面那种布局副作用带偏；前者只在真正吸附停稳后才动，语义恰好就是
        // 「用户现在停在哪一条」。标题、进度、自动续播都以它为准。
        LaunchedEffect(pagerState, playbackAllowed) {
          snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
              if (orientationLock) return@collect
              if (!playbackAllowed) return@collect
              if (page != viewModel.index) viewModel.syncFromPager(page)
              // syncFromPager 刚把 index 换过来，这里立刻用该页实例上的真实值把整套
              // 状态盖回去 —— 同一帧内完成，界面就没有「进度条先塌成细线、再被撑回来」
              // 的中间态。这就是切条时那下闪烁的根治点。
              applySnapshotFor(page)
              // mpv 只服务个别条目：滑走就停、滑回来再接管（mpv 是进程级单例，
              // 同一时刻只能有一条在用它 —— 见 switchToMpv 的说明）
              syncMpvWithIndex(page)
            }
        }

        // 下标 → 页码。自动播完下一个时由这里把画面滚过去。
        LaunchedEffect(viewModel.index, playbackAllowed) {
          if (!playbackAllowed) return@LaunchedEffect
          val target = viewModel.index
          // 自动续播走的是「改下标 → 滚过去」这条路，不经过 settledPage，所以这里
          // 也得回填一次 —— 否则滚过去的那小半秒里，进度条显示的还是上一条的数值。
          applySnapshotFor(target)
          // 自动续播同样要结算 mpv：下一条若是普通条目，必须把 mpv 停下（否则上一条
          // 的声音会跟着走），若是交给过 mpv 的条目则重新接管。
          syncMpvWithIndex(target)
          if (target in 0 until viewModel.items.size && pagerState.currentPage != target) {
            runCatching { pagerState.animateScrollToPage(target) }
          }
        }

        // 横竖屏切换：等新方向下的布局稳定两帧，把 Pager 锚回「用户真正在看的那一条」。
        // 不锚的话它可能停在因尺寸换算而漂到的相邻页上。这里用 scrollToPage 而不是动画 ——
        // 翻转本来就该是瞬时的，再滚一段动画反而让画面更乱。
        LaunchedEffect(viewModel.landscape) {
          orientationLock = true
          withFrameNanos { }
          withFrameNanos { }
          val target = viewModel.index
          if (target in 0 until viewModel.items.size && pagerState.currentPage != target) {
            runCatching { pagerState.scrollToPage(target) }
          }
          withFrameNanos { }
          orientationLock = false
        }

        // 换片令牌：只处理「重载」这一件事（初始进入时 token 为 0，不能误伤）
        LaunchedEffect(viewModel.playToken, playbackAllowed) {
          if (!playbackAllowed) return@LaunchedEffect
          if (viewModel.playToken == 0) return@LaunchedEffect
          val item = viewModel.current ?: return@LaunchedEffect
          val resume = viewModel.consumeReloadSeek()
          // 交给 mpv 的条目（兜底条目 / 整队锁定 mpv）没有「重载 ExoPlayer」这回事：
          // 错误卡片上的「重试」重新下发给 mpv 即可，否则在锁定 mpv 的队列里重试
          // 什么都不做（池子里根本没有它的实例）。
          if (mpvOwns(viewModel.index)) {
            if (ensureMpvHost()) {
              mpvRetriedIndex = -1
              loadStartedAt = SystemClock.elapsedRealtime()
              mpvEngine.play(item.url)
              if (resume > 1.0) resumeMpvAt(resume)
            }
          } else {
            pool.reloadCurrent(item.url)
            if (resume > 1.0) restoreSeek(resume)
          }
        }

        // 移动数据提醒（Compose 三按钮弹窗，与播放器同一套主题）
        MobileDataWarningDialog(
          prompt = mobileDataPrompt,
          onDismiss = { mobileDataPrompt = null },
          onNeverAsk = {
            runCatching { playerPreferences.warnOnMobileData.set(false) }
          },
        )

        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .feedGestures(
              host = this@VerticalFeedActivity,
              density = density.density,
            ),
        ) {
          // 相邻页一起留在 Composition 里，它们的画面 View 与实例才得以并存 ——
          // 这是相邻那条能被提前准备好的前提。
          // ── 翻页为什么交回 Pager 原生（userScrollEnabled 保持默认 true）──
          // 之前那一版是「关掉 Pager 滚动，由手势层逐帧喂 dispatchRawDelta」。那条路
          // 确实能翻页，但它**没有速度投掷**：松手只按走过的距离归位，整段行程里画面
          // 1:1 粘着手指走 —— 观感就是「上面那条粘着下面那条」，而不是抖音那种一甩
          // 就嗖地过去。参考 demo 用的是 ViewPager2，手感来自系统 pager 的原生吸附，
          // 所以这里也把滚动 / 投掷 / 吸附全部还给 Pager；手势层只在认领亮度 / 音量 /
          // 进度时介入并消费事件，中间带一概不碰。
          VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
          ) { page ->
            val item = viewModel.items.getOrNull(page)
            if (item != null) FeedVideoPage(index = page, item = item, pool = pool)
          }

          // ── mpv 兜底画面层 ──
          // 叠在 Pager 之上、控件之下：视频画面在最底下，标题/进度/按钮仍然盖在它上面，
          // 所以「换了内核」在界面上看不出来。
          // 建好后**常驻**组合，只用 visibility 开关 —— 反复 detach/attach Surface
          // 会让 mpv 每切一次都重建一次视频输出，画面会闪。
          if (mpvHostReady) {
            // ⚠️ 必须在**组合期**读一次 `mpvVisible`，不能只写在 `update` 里。
            // `update` 是布局阶段回调，里面的 state 读取不会登记依赖：第一条交给 mpv 时
            // `mpvHostReady` 由 false→true，组合会跑一次，画面层正常显示；但后续条目
            // 再交给 mpv 时 `mpvHostReady` 没变，只有 `mpvVisible` 变了，若组合期不读它，
            // 就不会重组、`update` 也不会跑 ⇒ 画面层一直 GONE，mpv 没有 Surface，
            // `pump()` 永远等不到 `surface.isValid`。表现就是「第一条兜底能放，
            // 后面所有需要兜底的视频都卡住」。
            val layerVisible = mpvVisible
            AndroidView(
              modifier = Modifier.fillMaxSize(),
              factory = { ctx -> mpvEngine.hostView() ?: View(ctx) },
              update = { root ->
                root.visibility = if (layerVisible) View.VISIBLE else View.GONE
              },
            )
          }

          FeedScreen(
            vm = viewModel,
            controller = this@VerticalFeedActivity,
            gestureUi = gestureUi,
            // 进入视界流时读这两个设置：工具栏位置（右侧竖排 / 左下横排）与常驻透明度。
            // 设置在别的页面改，改动后下次进视界流生效，不需要在播放中动态跟随。
            toolbarBottomLeft = playerPreferences.feedToolbarBottomLeft.get(),
            toolbarAlphaPercent = playerPreferences.feedToolbarAlpha.get(),
          )
        }
      }
    }

    startTicker()
  }

  /**
   * 顶 / 底的系统手势让位区。
   *
   * 全屏沉浸式下，这两段分别是「下拉通知栏」和「上滑回桌面」的地盘。把它们从手势
   * 判定里挖掉，用户在这些位置拖动才不至于「既拉出了通知栏、又顺手把亮度拉满」。
   */
  private fun setupSystemGestureInsets() {
    val fallback = 24f * resources.displayMetrics.density
    ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { _, insets ->
      val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
      _topInsetPx = bars.top.takeIf { it > 0 }?.toFloat() ?: fallback
      _bottomInsetPx = bars.bottom.takeIf { it > 0 }?.toFloat() ?: fallback
      insets
    }
    // 兜底：有些机型首次回调来得很晚，先按常见高度给一个值，避免第一帧判定失效
    _topInsetPx = fallback
    _bottomInsetPx = fallback
  }

  /**
   * 单页的画面：我们自己声明的 TextureView，绑到 [pool] 里属于这一页的那个实例上。
   *
   * 页面被回收时只解绑不解实例 —— 实例去留由池按 ±1 窗口裁剪决定，这样滑回去
   * 之前攒好的缓冲还在。
   *
   * 画面容器不用 PlayerView 的原因见 view_feed_video.xml：截图需要一个我们
   * 自己拿得住引用的 TextureView，而不是事后去问 PlayerView 内部到底用了哪个 View。
   * 画面该占多大也由池按屏幕尺寸算（见 `ExoPlayerPool.applyVideoLayout`），
   * 这里不掺和。
   *
   * ── 点击层为什么在「页」里面 ──
   * 它本来在 [FeedScreen] 顶层，是 Pager 的**兄弟节点**。Compose 的命中测试是
   * 「兄弟节点先到先得」，一层盖住全屏的点击层会把下面 Pager 的触摸全部拦掉 ——
   * 这正是之前不得不把 Pager 滚动关掉的原因。
   *
   * 挪进页内（成为 Pager 滚动容器的后代）之后：
   * - 拖拽照常由祖先滚动容器处理 —— 这就是 `LazyColumn` 里放 `clickable` 的标准写法；
   * - 滚动一旦开始就会消费事件，`detectTapGestures` 见到消费即判定「不是点击」，
   *   于是「划一下顺带把收藏点了」从结构上不可能再发生。
   */
  @Composable
  private fun FeedVideoPage(
    index: Int,
    item: FeedItem,
    pool: ExoPlayerPool,
  ) {
    // 读一次「这一条当前是否由 mpv 负责」：它决定了这一页还要不要接 ExoPlayer 的画面。
    // 在组合里读（而不是在 update 回调里读）是为了让这层在身份变化时重新走一次 update。
    // mpvOwns 同时读队列内核模式与 mpvServed ⇒ 切换内核控件时这一页会重组并改接画面层。
    val servedByMpv = mpvOwns(index)
    Box(modifier = Modifier.fillMaxSize()) {
      AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
          LayoutInflater.from(ctx).inflate(R.layout.view_feed_video, null, false)
        },
        update = { root ->
          val texture = root.findViewById<TextureView>(R.id.feedTexture)
          // 交给 mpv 的那一条不再建 ExoPlayer 实例：解码器让给 mpv，
          // 画面由 mpv 的 SurfaceView 层输出（它盖在 Pager 之上）。
          // 连这块 TextureView 也一起藏掉：让 SurfaceView 的「打洞」不必去和一层
          // 纯黑的硬件层抢同一块区域，省得个别机型上出现「mpv 在放、屏幕却是黑的」。
          if (servedByMpv) {
            texture.visibility = View.GONE
            pool.detach(index)
          } else {
            texture.visibility = View.VISIBLE
            pool.attach(index, item.url, texture)
          }
        },
        onRelease = { pool.detach(index) },
      )

      // 单击：竖屏切播放/暂停，横屏切控件显隐；双击：收藏
      Box(
        modifier = Modifier
          .fillMaxSize()
          .pointerInput(index) {
            detectTapGestures(
              onTap = {
                if (viewModel.landscape) {
                  viewModel.controlsVisible = !viewModel.controlsVisible
                } else {
                  togglePlayPause()
                }
              },
              onDoubleTap = { viewModel.toggleFavorite() },
            )
          },
      )
    }
  }

  // ══════════════════ 状态轮询 ══════════════════

  /**
   * 250ms 一次的心跳：把 ExoPlayer 的状态抄进 ViewModel。
   *
   * 为什么不直接吃 ExoPlayer 的回调：它是按帧给位置的，直接灌进 Compose 会把重组
   * 打爆。按节拍轮询，UI 一秒刷四次足够。
   */
  private fun startTicker() {
    tickerJob?.cancel()
    tickerJob = lifecycleScope.launch {
      while (true) {
        runCatching { tick() }
        delay(250)
      }
    }
  }

  private fun tick() {
    if (isExiting) return

    // 先确认「当前这条」的实例还接在屏幕上那块 TextureView 上。
    // 页面 View 与播放实例是分开管的，任一条边被重置都可能留下「两边都活着、
    // 中间断了一根线」的状态 —— 症状就是有声音、进度条在走、画面全黑。
    // 账本一致时这一步什么都不做，所以每 250ms 走一次不花什么钱。
    pool.ensureActiveBound()

    val idx = viewModel.index
    if (idx < 0) return

    // ── mpv 接管的那一条：状态改从 mpv 读 ──
    // 两条内核的状态字段完全对不上（playWhenReady / STATE_BUFFERING ↔ pause /
    // paused-for-cache），所以这里必须整段分流，不能混着读。
    // 用 mpvOwns 而非 mpvIndex：队列锁在 mpv 时新页刚翻过来、mpv 还没起（mpvIndex=-1）
    // 的那一小段，也必须留在 mpv 分支，不能去读已经没有实例的 ExoPlayer 池。
    if (mpvOwns(idx)) {
      tickMpv(idx)
      return
    }

    // ── 位置 / 时长 / 首帧：读**当前条自己**的实例 ──
    // 刻意不用 pool.active()：滑动过半时 activeIndex 已经先一步切到下一页了，
    // 跟着它读会让进度条先显示下一条的时长，落定后再被回填纠正 —— 又是一次跳动。
    val snap = pool.snapshotOf(idx)
    if (snap != null) {
      viewModel.positionSec = snap.positionMs / 1000.0
      viewModel.durationSec = snap.durationMs / 1000.0
      if (snap.durationMs > 0L) loadStartedAt = 0L
    }

    // 内置内核的片源 HDR 识别：轨道映射完成后 Format.colorInfo 才有值，读不到按 UNKNOWN
    val hdr = pool.hdrFormatOf(idx)
    if (viewModel.hdrFormat != hdr) viewModel.hdrFormat = hdr

    // ── 撤加载圈的判据必须落在「屏幕上正在出画面的那一条」上 ──
    // 快滑时 viewModel.index 会落后于 Pager 的当前页（要等 settledPage 才回填），
    // 若按 viewModel.index 去读帧账本，读到的可能是相邻页/上一条的 false ——
    // 于是出现「视频已经在放了，圈还挂着」。activeFrameVisible() 读的是 Pager
    // 当前页，也就是用户眼睛看到的那一条，这才是加载态的语义。
    // 另外它每 250ms 重新算一次（而不是「一旦置真就不再回头」），任何一处把
    // buffered 写错了，下一拍就能自愈 —— 这是「圈不消失」唯一的兜底。
    if (pool.activeFrameVisible()) {
      viewModel.buffered = true
      blankSinceAt = 0L
    } else if (viewModel.buffered) {
      // 已经显示过画面、但新页还没出帧：先宽限一下，别让圈在翻页时闪
      val nowMs = SystemClock.elapsedRealtime()
      if (blankSinceAt == 0L) {
        blankSinceAt = nowMs
      } else if (nowMs - blankSinceAt > LOADING_GRACE_MS) {
        blankSinceAt = 0L
        viewModel.buffered = false
      }
    } else {
      // 本来就是加载态，等出帧（由上面第一支或 applySnapshot 抬起）
      blankSinceAt = 0L
    }

    // ── 播放 / 暂停 / 缓冲：跟**真正出声出画面的那一条**走 ──
    // 非活动实例的 playWhenReady 一律 false（见 applyPlaybackState），拿它们判
    // 「是否暂停」，画面明明在播却会冒出暂停按钮。
    val active = pool.active()
    if (active != null) {
      viewModel.paused = !active.playWhenReady
      viewModel.buffering = active.playbackState == Player.STATE_BUFFERING
    }

    // ── 播放结束 → 自动下一个 ──
    if (active != null) {
      val durMs = active.duration.takeIf { it > 0 } ?: 0L
      val posMs = active.currentPosition.coerceAtLeast(0L)
      // 提前量分流：超短视频等真正放完才起算延迟（否则倒计时会在片尾前 500ms
      // 就冒出来、切换也跟着提前），其余片子维持原有的 500ms 抢跑。
      val earlyFireMs = if (durMs in 1L..ULTRA_SHORT_MAX_MS) 50L else 500L
      // 位置优先，状态只作时长未知时的退路。
      // `seekTo(0)` 会**同步**把位置改回开头，而 `playbackState` 是异步才从
      // STATE_ENDED 转出去的；这一段缝隙里若只看状态，用户滑回已播完的那一条
      // 会被立刻再判一次「播完 → 切下一条」—— 就是「滑回去瞬间被弹走」。
      //
      // 但位置优先反过来也有个代价：**把进度拖到片尾，位置同样会「到片尾」**。
      // 所以再加一道 [endGuard]：只认「自己走过去的」片尾，跳过去的要等它真播够
      // 一段时间才算数（见 FeedEndGuard 的说明）。
      endGuard.observe(posMs)
      val ended = if (durMs > 0L) {
        posMs >= durMs - earlyFireMs && endGuard.allowsEnd()
      } else {
        active.playbackState == Player.STATE_ENDED &&
          posMs >= FEED_RESTART_HEAD_TOLERANCE_MS && endGuard.allowsEnd()
      }
      if (ended) {
        if (!endHandled) {
          endHandled = true
          // 已经是最后一条时留在原地，让用户自己决定要不要退
          viewModel.onPlaybackEnded(durMs)
        }
      }
    }

    // ── 有声音、没画面 ──
    // 硬解「建得起来但一帧都不吐」不会报错（AVI 里的 Xvid、部分 10bit HEVC），
    // 只能靠「位置在推进 + 零帧上屏」这个判据抓出来（见 ExoPlayerPool.detectNoVideoStall）。
    // 另一类更早成立：视频轨没有任何渲染器认它（`isSupported == false`）—— 那条轨
    // 根本不会被选，音频照放、零报错，池子会给它更短的判定阈值。
    // 两种情况都走同一套兜底链：先就地切软解，还不行就换 mpv 内核。
    pool.detectNoVideoStall()?.let { stall ->
      if (stall.hasVideoTrack) {
        handlePlaybackFailure(
          stall.index,
          "无法显示画面：本机解码器未能输出视频帧",
          FeedFailureKind.DECODER,
        )
      } else {
        // 纯音频文件：换内核也不会有画面，别白切一次
        viewModel.errors[stall.index] = "此文件不包含可显示的视频画面"
      }
    }

    // ── 加载看门狗 ──
    if (loadStartedAt > 0L && (snap == null || snap.durationMs <= 0L) &&
      SystemClock.elapsedRealtime() - loadStartedAt > LOAD_TIMEOUT_MS
    ) {
      loadStartedAt = 0L
      viewModel.errors[idx] = "加载失败：源不可用或本机无法解码"
    }
  }

  /**
   * mpv 接管期间的 250ms 心跳（与 ExoPlayer 那条路数值口径保持一致）。
   *
   * 首帧判据用 `video-params/w`（见 [FeedMpvEngine.hasPicture]）而不是「时长出来了」：
   * 后者在容器头读完就有了，拿它撤圈会撤出一个黑屏。
   */
  private fun tickMpv(idx: Int) {
    if (!mpvVisible) return
    // 画面层刚挂上去那几帧 Surface 还没 attach，`play` 只登记不打开（见 FeedMpvEngine.pump）。
    // 心跳是天然的重试点：Surface 一就绪这一行就会把地址真正送进 mpv。
    mpvEngine.pump()
    // mpv 路径的片源 HDR 识别（属性事件驱动；换片 / 停止时 detector 自己清回 UNKNOWN）
    val hdr = mpvEngine.hdrFormat.value
    if (viewModel.hdrFormat != hdr) viewModel.hdrFormat = hdr
    val pos = mpvEngine.positionSec()
    val dur = mpvEngine.durationSec()
    viewModel.positionSec = pos
    if (dur > 0.0) {
      viewModel.durationSec = dur
      loadStartedAt = 0L
    } else if (
      loadStartedAt > 0L &&
      mpvRetriedIndex != idx &&
      SystemClock.elapsedRealtime() - loadStartedAt > MPV_STALL_RETRY_MS &&
      !mpvEngine.hasPicture()
    ) {
      // 已经发过 loadfile，但既没有时长也没有画面：最常见的是命令落在尚未 attach 的
      // 输出面上，或上一条的 stop 与新 loadfile 之间状态没收干净。重载一次；
      // 仍失败就交给下面的 LOAD_TIMEOUT_MS 看门狗报错，不再反复重试。
      mpvRetriedIndex = idx
      android.util.Log.w(
        "FeedMpv",
        "index=$idx 加载停滞，重试一次 loadfile；${mpvEngine.debugState()}",
      )
      mpvEngine.retryCurrent()
      loadStartedAt = SystemClock.elapsedRealtime()
    }
    viewModel.paused = mpvEngine.isPaused()
    viewModel.buffering = mpvEngine.isBuffering()
    if (mpvEngine.hasPicture()) {
      viewModel.buffered = true
      // mpv 已经出画面 ⇒ 之前为这一条记下的失败提示全部过期
      viewModel.errors.remove(idx)
    }
    // `eof-reached` 在 `seek 0` 生效之后还要过一拍才复位；这段时间里位置已经在开头、
    // 却仍会读到「已到片尾」。所以位置能拿到时以位置为准 —— 否则滑回刚播完的那条，
    // 心跳会再切一次（「滑回来瞬间弹走」）。
    //
    // 与 ExoPlayer 那条同源的问题：`seek` 到片尾会让 mpv 立刻给出 `eof-reached`，
    // 光看它同样会把「拖到底」读成「播完」。这里同样交给 [endGuard] 判「是不是
    // 自己播过去的」—— 两条内核对这道闸门的口径保持一致。
    val mpvAtHead = dur > 0.0 && pos < 1.0
    endGuard.observe((pos * 1000.0).toLong())
    if (mpvEngine.reachedEnd() && !endHandled && !mpvAtHead && endGuard.allowsEnd()) {
      endHandled = true
      viewModel.onPlaybackEnded((dur * 1000.0).toLong())
    }
    // 看门狗：mpv 迟迟连时长都拿不到，说明源本身不通（不是解码问题，换内核也没用）
    if (loadStartedAt > 0L && dur <= 0.0 &&
      SystemClock.elapsedRealtime() - loadStartedAt > LOAD_TIMEOUT_MS
    ) {
      loadStartedAt = 0L
      viewModel.errors[idx] = "加载失败：视频源不可用"
    }
  }

  /**
   * 播放失败的三级兜底：**当前这条**先就地切软解，不行再切 mpv 内核。
   *
   * ── 容器类为什么跳过软解这一步 ──
   *
   * 软解重试换的只是**渲染器**（解码器），而解复用仍然是 ExoPlayer 自带的 Extractor。
   * NextLib 的 AAR 里只有 libavcodec / libavutil / libswresample / libswscale，
   * **没有 libavformat** —— 容器不认识的时候换解码器不可能变好。这类失败只有换内核
   * 能过（mpv 的 lavf 是全的），所以直接跳到最后一步。
   *
   * ── 为什么不再一律重建播放器 ──
   *
   * 见 [ExoPlayerPool.retryInSoftware]：能就地切就不重建，代价从「黑一下 + 转圈」
   * 降到「换一次渲染器」。只有控制器没接上时才退回重建。
   *
   * 非当前条不解不碰：用户还没翻到它，此刻重建是白占解码器，交给它自己的错误卡片
   * （「重试」/「用 mpv 播放」两个按钮）就好。
   */
  private fun handlePlaybackFailure(index: Int, reason: String, kind: FeedFailureKind) {
    if (index < 0) return
    if (index != viewModel.index) {
      viewModel.errors[index] = reason
      return
    }
    // 已经在由 mpv 负责的条目：没必要再走 ExoPlayer 的兜底链
    if (mpvOwns(index)) return

    // ── 换内核前的否决 ──
    // 这一条**已经出过画面**说明解码链路是通的：此刻报「容器解析失败」更可能是
    // 偶发（seek 到损坏段、网络抖动把包读坏了），不是「本机放不了这个容器」。
    // 换内核既不一定救得了，还会把一条本来能放的片子推给旁路，同时也**不能**
    // 弹错误卡片 —— 用户面前正在正常播放，再叠一句「无法播放」就是自相矛盾。
    // 只记日志，交给后续心跳/出帧自行恢复。
    if (kind == FeedFailureKind.CONTAINER && pool.hasPictureEvidence(index)) {
      android.util.Log.w(
        "FeedDecoder",
        "ignore transient container error while playing index=$index: $reason",
      )
      return
    }

    // ── 固定内核模式：禁用自动回退 ──
    // 用户已经明确锁定内核（mpv 在外层已直接 return；这里是锁内置 Media3）。
    // 此时只把失败如实画成错误卡片，不再自作主张切软解 / 换 mpv ——
    // 这正是「明知本队列在某内核放不了，不让每条视频再逐级回退一遍」的含义。
    // 想换内核由用户点控制栏的内核控件（或错误卡片上的「用 mpv 播放」）显式决定。
    if (viewModel.kernelMode != FeedKernelMode.AUTO) {
      viewModel.errors[index] = reason
      return
    }

    if (kind == FeedFailureKind.DECODER) {
      when (pool.retryInSoftware()) {
        FeedSwRetry.IN_PLACE -> {
          viewModel.errors.remove(index)
          viewModel.showHint("当前视频无法使用硬件解码，已切换至软件解码")
          return
        }

        FeedSwRetry.REBUILD -> {
          viewModel.errors.remove(index)
          viewModel.showHint("当前视频无法使用硬件解码，正在尝试软件解码")
          viewModel.requestReload()
          return
        }

        FeedSwRetry.NONE -> Unit
      }
    }
    switchToMpv(index)
  }

  /**
   * 把 `index` 这一条切给 mpv —— **界面不动**，只换画面来源。
   *
   * ## 为什么不跳进 mpv 播放页
   *
   * 那个页面是为「坐下来看一部片子」设计的：控制栏、进度条、弹幕、顶栏、播放列表……
   * 而视界流是「一屏一条、上下滑」的随手刷。为了放一条 wmv 就把用户丢进另一套 UI，
   * 等于把场景换掉了。所以这里只在当前条目上叠一层 mpv 的画面（[FeedMpvEngine]），
   * 标题 / 进度 / 按钮 / 手势全部还是 [FeedScreen] 那一套。
   *
   * ## mpv 是进程级单例，为什么这不冲突
   *
   * 同一时刻只有**当前这一条**在用 mpv：滑走时 [syncMpvWithIndex] 会 `stop()` 把内核
   * 让回空闲，下一条立刻回到默认引擎（ExoPlayer）；滑回来再重新交给它。
   * 换句话说 mpv 只是一个「个别条目的旁路」，不接管整场播放。
   *
   * ## 与池子的账要同时结清
   *
   * [ExoPlayerPool.handOffToOtherEngine] 会把这一条的实例释放掉并标记为「别内核负责」：
   * 不释放就白攥着一个解码器（mpv 那边正需要），不标记则翻页回补时会重建一个必然
   * 失败的实例、再黑一次。
   */
  private fun switchToMpv(index: Int) {
    val item = viewModel.items.getOrNull(index) ?: return
    if (mpvOwns(index)) return
    android.util.Log.w(
      "FeedDecoder",
      "handoff-to-mpv index=$index container=${item.container ?: "unknown"} " +
        "codec=${item.videoCodec ?: "unknown"}",
    )

    // ① 画面层：第一次用到时建（初始化必须发生在 surface attach 之前，见 FeedMpvEngine）
    if (!ensureMpvHost()) {
      // mpv 起不来（设备 / 内核初始化失败）：如实报错，不要静默黑屏
      viewModel.errors[index] = "无法播放：mpv 内核初始化失败"
      return
    }

    // ② 结算：池子放手，这一条从此由 mpv 负责
    mpvServed.add(index)
    pool.handOffToOtherEngine(index)
    viewModel.errors.remove(index)

    // ③ 接管
    startMpvPlayback(index, item, preemptive = false)
  }

  /**
   * 起播前预判：容器拆不开 / 编码两边都没有解码器时，**提前**把这一条交给 mpv。
   *
   * 不做这一步，用户要付出的代价是「转圈 → 黑一下 → 又转圈」才走到同一条路上
   * （判据见 [startPlanOf]）。做了之后，这一类片子第一次就落在能放它的内核上。
   *
   * ⚠️ 顺序不能反：先 `handOffToOtherEngine`（把这一条记进 skipped）再 `onPageChanged`。
   * 反过来池子会先为它建一个必然失败的实例、白占一个解码器，再马上释放掉 ——
   * 既浪费一次 `prepare`，又可能把 mpv 要用的解码器额度抢走。
   *
   * @return true = 这一页已经交给 mpv，调用方不必再指望池子为它出画面
   */
  private fun preRouteToMpv(index: Int): Boolean {
    if (index !in viewModel.items.indices) return false
    // 只有默认（自动）模式才允许起播前预判：锁定内置内核时预判会把条目推给 mpv，
    // 违背「固定内核」；锁定 mpv 时由整队逻辑直接交给 mpv，不走单个预判。
    if (viewModel.kernelMode != FeedKernelMode.AUTO) return false
    // 已经在由 mpv 负责的条目：起播交给 syncMpvWithIndex（它会带续播位置），
    // 这里再 play 一次会把这个位置冲掉。
    if (mpvOwns(index)) return false
    val item = viewModel.items[index]
    if (startPlanOf(item) != FeedStartPlan.MPV) return false
    // mpv 起不来就退回内置内核：预判的目的是「省一轮」，不是「唯一出路」——
    // 不能因为想省一轮，把本来也许能放的片子判死。
    if (!ensureMpvHost()) return false
    mpvServed.add(index)
    pool.handOffToOtherEngine(index)
    startMpvPlayback(index, item, preemptive = true)
    return true
  }

  /**
   * 把 mpv 的画面层准备好（建一次，之后常驻）。
   *
   * 请求头必须与 ExoPlayer 侧同一套（UA + 服务器 origin 作 Referer）：换了内核但
   * 拉流口径不能变，否则网盘直链的签名校验对不上，切过去就是 403。
   */
  private fun ensureMpvHost(): Boolean {
    if (mpvHostReady) return true
    mpvEngine.ensureHost(layoutInflater) ?: return false
    mpvHostReady = true
    mpvEngine.applyHeaders(feedStreamHeaders(viewModel.items))
    return true
  }

  /**
   * 真正把某一条交给 mpv 播。
   *
   * @param preemptive true = 起播前预判进来的（用户没看到任何失败），此时**不弹提示** ——
   *   一个满是 rmvb 的库会弹到用户手软，而这对用户来说就是正常播放。
   */
  private fun startMpvPlayback(index: Int, item: FeedItem, preemptive: Boolean) {
    // 切到另一条 mpv 条目时先显式 stop：不要把「上一条的 keep-open 末帧 / 旧解码上下文」
    // 交给下一条的 loadfile replace 去猜。stop 后再 loadfile，mpv 处于干净的空闲态。
    if (mpvIndex != index) mpvEngine.stop()
    mpvIndex = index
    mpvRetriedIndex = -1
    mpvVisible = true
    // 换内核那一刻重置加载计时：mpv 要重新 create/init、再走一遍取流，这套开销与
    // ExoPlayer 那一轮无关。沿用旧起点会让看门狗在内核还没起来时就判「源不可用」。
    loadStartedAt = SystemClock.elapsedRealtime()
    mpvEngine.play(item.url)
    if (!preemptive) viewModel.showHint("当前视频无法由内置解码器播放，已切换至 mpv 内核")
  }

  /**
   * 让 mpv 跟上「当前是哪一条」。
   *
   * 三条规则，对应三种走向：
   * · 就是 mpv 正在放的那条 → 什么都不做；
   * · 滑到另一条**交给过 mpv** 的 → 重新交给它播（mpv 仍是同一份实例）；
   * · 滑到普通条目 → `stop()`，声音立刻断，内核让回空闲，画面层隐藏，
   *   这一条由 ExoPlayer 正常播（默认引擎）。
   *
   * 「滑走再滑回」会从头重新打开（`stop` 之后没有别的选择），所以这里记下离开时的
   * 位置，回来直接跳回去 —— 否则用户滑过去瞄一眼再滑回来，片子已经回到开头了。
   */
  private fun syncMpvWithIndex(index: Int) {
    if (mpvIndex == index) {
      // 索引对得上，但画面层可能因为上一轮翻页被收起（Surface 已销毁）。
      // 这是幂等自愈：该条仍由 mpv 负责时重新亮出来，并立刻尝试 pump。
      if (mpvOwns(index) && !mpvVisible) {
        mpvVisible = true
        mpvEngine.pump()
      }
      return
    }
    val item = viewModel.items.getOrNull(index)
    if (item != null && mpvOwns(index)) {
      if (!ensureMpvHost()) {
        viewModel.errors[index] = "无法播放：mpv 内核初始化失败"
        return
      }
      if (mpvIndex >= 0) mpvEngine.stop()
      mpvIndex = index
      mpvRetriedIndex = -1
      mpvVisible = true
      endHandled = false
      // 换了一张片子：闸门累计清零（与 ExoPlayer 那条路同一口径）
      endGuard.reset()
      loadStartedAt = SystemClock.elapsedRealtime()
      mpvEngine.play(item.url)
      mpvResumeSec[index]?.takeIf { it > 1.0 }?.let { resumeMpvAt(it) }
      return
    }
    leaveMpvFor(index)
  }

  /**
   * 离开 mpv 那条：记下位置、停掉声音、收起画面层。
   *
   * ⚠️ 调用点不止「落定」，还有**滑动途中**（页码一变就调）：相邻页的 ExoPlayer
   * 在那一刻就已经接手播放了，mpv 若还出声，就是两条音轨叠在一起。
   *
   * @param targetPage Pager 这一程要落定的页。自动续播的动画会经过中间页，
   *   如果 mpv 正在服务的就是目标页（连续两条都交给过 mpv），中间页不能停它 ——
   *   等落定后 `settledPage` 往往已经发过，不会再有人把它接回来。
   */
  private fun leaveMpvFor(page: Int, targetPage: Int = page) {
    if (mpvIndex < 0 || mpvIndex == page || mpvIndex == targetPage) return
    mpvResumeSec[mpvIndex] = mpvEngine.positionSec()
    mpvEngine.stop()
    mpvVisible = false
    mpvIndex = -1
  }

  /**
   * 刚 `loadfile` 完就 seek 会被 mpv 丢掉（时长还没解析出来），所以等到拿到时长再跳。
   * 与 ExoPlayer 那条路的 [restoreSeek] 同一个道理、同一套节拍。
   */
  private fun resumeMpvAt(targetSec: Double) {
    lifecycleScope.launch {
      repeat(40) {
        delay(150)
        if (isExiting || mpvIndex < 0) return@launch
        val dur = mpvEngine.durationSec()
        if (dur > 0.0) {
          // 上次是「放完」离开的：记下的位置就在片尾，照着跳回去会立刻再 reachedEnd
          // → 又被切走（用户看到的「滑回来瞬间弹走」）。落在片尾 1 秒内一律当从头播。
          if (targetSec >= dur - 1.0) {
            mpvEngine.seekTo(0.0)
          } else {
            mpvEngine.seekTo(targetSec.coerceIn(0.0, (dur - 1.0).coerceAtLeast(0.0)))
          }
          return@launch
        }
      }
    }
  }

  /**
   * 重载后跳回原进度。
   *
   * 刚 prepare 完时时长常常还是未知，此刻 seek 会被内核丢掉（表现为拖完又弹回开头），
   * 所以这里一直等到时长出来再跳。
   */
  private fun restoreSeek(targetMs: Double) {
    lifecycleScope.launch {
      repeat(40) {
        delay(150)
        if (isExiting) return@launch
        val player = pool.active() ?: return@launch
        val dur = player.duration.takeIf { it > 0 } ?: 0L
        if (dur > 0L) {
          player.seekTo((targetMs * 1000.0).toLong().coerceIn(0L, dur - 1000L).coerceAtLeast(0L))
          return@launch
        }
      }
    }
  }

  // ══════════════════ FeedPlayerController ══════════════════

  override fun togglePlayPause() {
    // mpv 接管的那条：两条内核的「暂停」不是一个字段，必须分流
    if (mpvOwns(viewModel.index)) {
      val next = !mpvEngine.isPaused()
      mpvEngine.setPaused(!next)
      viewModel.paused = !next
      return
    }
    val player = pool.active() ?: return
    val next = !player.playWhenReady
    pool.setPlayWhenReady(next)
    viewModel.paused = !next
  }

  // ── 拖动预览的节流账本 ──
  // 首次移动立即发；之后至少隔 140ms、且时间位移超过 1 秒才再发。
  // 不节流的话 ExoPlayer 每一帧都丢缓冲重新拉流，网络流上越拖越卡 ——
  // 那就从「不跟手」变成「更不跟手」了。
  private var lastPreviewSeekAt = 0L
  private var lastPreviewSeekSec = -1.0

  override fun previewSeekTo(sec: Double) {
    val now = SystemClock.elapsedRealtime()
    val first = lastPreviewSeekSec < 0.0
    if (!first) {
      if (now - lastPreviewSeekAt < PREVIEW_SEEK_MIN_INTERVAL_MS) return
      if (kotlin.math.abs(sec - lastPreviewSeekSec) < PREVIEW_SEEK_MIN_DELTA_SEC) return
    }
    lastPreviewSeekAt = now
    lastPreviewSeekSec = sec
    applySeek(sec)
  }

  override fun seekTo(sec: Double) {
    // 松手的落点必须无条件下发，同时把预览基线清零：
    // 下一次拖动的第一下要立即跟手，不能因为上一轮的 140ms 窗口还没过而被吞掉
    lastPreviewSeekSec = -1.0
    applySeek(sec)
    if (seekParkedAtEnd) viewModel.showHint(FEED_END_HINT)
  }

  override fun reload(url: String, resumeSec: Double) {
    // 已交给 mpv 的条目没有「重载 ExoPlayer」这回事：重新下发给 mpv 即可
    if (mpvOwns(viewModel.index)) {
      mpvEngine.play(url)
      return
    }
    viewModel.requestReload()
  }

  /**
   * 截图。
   *
   * 两条内核取像素的方式不同，必须分开：
   * · ExoPlayer 那条渲染在**我们自己持有的 TextureView** 上，直接 `getBitmap()`；
   * · mpv 那条渲染在 SurfaceView 的独立图层里，拿不到帧数据 ⇒ 让 mpv 自己
   *   `screenshot-to-file` 写一张原分辨率 PNG，再转存进相册。
   *
   * 三种失败分开报：View 找不到（页面还没铺好）、Surface 还没就绪（刚滑过来）、
   * GPU 还没吐出过帧。这样用户看到的那句话能说明到底卡在哪一步。
   */
  override fun screenshot() {
    val name = "CineIsle_" +
      SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date()) + ".png"

    if (mpvOwns(viewModel.index)) {
      shootMpvFrame(name)
      return
    }

    val texture = pool.textureOf(viewModel.index)
    if (texture == null) {
      viewModel.showHint("截图失败：当前画面暂不可用")
      return
    }
    if (!texture.isAvailable) {
      viewModel.showHint("截图失败：画面尚未就绪，请稍后重试")
      return
    }
    val bitmap = runCatching { texture.bitmap }.getOrNull()
    if (bitmap == null) {
      viewModel.showHint("截图失败：当前尚无渲染完成的画面")
      return
    }
    lifecycleScope.launch {
      val ok = saveBitmapToGallery(bitmap, name)
      viewModel.showHint(if (ok) "截图已保存到相册" else "截图失败：未能写入相册")
    }
  }

  /**
   * mpv 那条路的截图：先落到缓存目录，再按公共相册的规矩存一份，最后删掉中转文件。
   *
   * 不能直接让 mpv 写进相册目录：Android 10+ 的公共目录要走 MediaStore 才会有正确的
   * 索引（否则相册里看不到，见 [saveBitmapToGallery] 的说明）。
   */
  private fun shootMpvFrame(displayName: String) {
    val temp = File(cacheDir, "feed_shot.png")
    if (!mpvEngine.screenshot(temp)) {
      viewModel.showHint("截图失败：当前画面帧无法导出")
      return
    }
    lifecycleScope.launch {
      val ok = runCatching {
        val bitmap = android.graphics.BitmapFactory.decodeFile(temp.absolutePath)
        bitmap != null && saveBitmapToGallery(bitmap, displayName)
      }.getOrDefault(false)
      temp.delete()
      viewModel.showHint(if (ok) "截图已保存到相册" else "截图失败：未能写入相册")
    }
  }

  /**
   * 把截图放进相册。
   *
   * Android 10 起不能再往公共 Pictures 目录里直接扔文件，必须走 MediaStore；
   * 老版本则写入公共目录后手动触发一次媒体扫描，否则文件躺在磁盘上但相册里找不到。
   */
  private fun saveBitmapToGallery(bitmap: Bitmap, displayName: String): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/CineIsle")
      }
      val uri = runCatching {
        contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
      }.getOrNull() ?: return false
      return runCatching {
        contentResolver.openOutputStream(uri)?.use { stream ->
          bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        } != null
      }.getOrDefault(false)
    }

    val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
    val target = File(dir, displayName)
    return runCatching {
      FileOutputStream(target).use { stream -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream) }
      // 不发这次扫描的话，用户在相册里找不到刚截的图
      MediaScannerConnection.scanFile(this, arrayOf(target.absolutePath), null, null)
      true
    }.getOrDefault(false)
  }

  override fun toggleOrientation() {
    // 竖屏内容不提供旋转：转到横屏之后画面还是同样大小（我们一律完整显示、不裁画面），
    // 两侧却凭空多出两条黑边 —— 除了把画面挤小没有任何收益，只会让人以为按钮坏了。
    // 直接拦住并说明原因，比默默转过去更好解释。
    if (pool.activeIsPortrait()) {
      viewModel.showHint("竖屏内容无需旋转")
      return
    }
    val next = !viewModel.landscape
    viewModel.landscape = next
    requestedOrientation = if (next) {
      ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    } else {
      ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
    viewModel.controlsVisible = true
  }

  override fun exit() {
    isExiting = true
    finish()
  }

  /** 错误卡片上的「用 mpv 播放」：用户主动换内核，与自动兜底走同一条路 */
  override fun playInMpv() {
    // 固定内置内核期间点它 = 用户明确要求改用 mpv：连队列模式一起切到 mpv，
    // 否则下一条又被固定内核挡回内置，等于这个选择只对当前一条生效。
    if (viewModel.kernelMode == FeedKernelMode.MEDIA) {
      setKernelMode(FeedKernelMode.MPV)
      return
    }
    switchToMpv(viewModel.index)
  }

  /** 控制栏内核控件：单击切到下一档（自动 → mpv → 内置 → 自动，见 [FeedKernelMode]） */
  override fun cycleKernelMode() {
    setKernelMode(viewModel.kernelMode.next())
  }

  /**
   * 应用队列级内核模式。
   *
   * 三层动作必须一起做完，否则会留下「界面说锁在 mpv、池子还在为下一页建实例」这类乱账：
   * ① 改 [FeedViewModel.kernelMode]（Compose 据此重组 [FeedVideoPage] 的画面来源）；
   * ② 结算池子：进 mpv 时整队放手（[ExoPlayerPool.handOffAllToOtherEngine]），
   *    回内置/自动时按新模式收回（[ExoPlayerPool.reclaimFromOtherEngine]）并重建窗口；
   * ③ 当前这一条立刻交接：保留播放位置与暂停状态。
   */
  private fun setKernelMode(next: FeedKernelMode) {
    val prev = viewModel.kernelMode
    if (next == prev) return
    // 换内核：旧内核的识别结果立即作废，等新内核的心跳重新识别
    viewModel.hdrFormat = HDRFormat.UNKNOWN
    val idx = viewModel.index
    val item = viewModel.items.getOrNull(idx)
    if (item == null) {
      viewModel.kernelMode = next
      return
    }

    // 交接前记下当前播放位置与暂停态：换内核要接着播，不能弹回开头或自己播起来
    val resumeSec = currentPositionSec()
    val wasMpv = mpvOwns(idx)
    val wasPaused = if (wasMpv) mpvEngine.isPaused() else {
      pool.snapshotOf(idx)?.let { !it.playing } ?: viewModel.paused
    }

    if (next == FeedKernelMode.MPV) {
      // mpv 起不来就拒绝切换、保持原模式 —— 挂在「已锁 mpv」却一直黑屏更糟
      if (!ensureMpvHost()) {
        viewModel.showHint("无法切换到 mpv：内核初始化失败")
        return
      }
      viewModel.kernelMode = next
      // 整队放手：释放全部 ExoPlayer 实例，之后任何页都不再建实例
      pool.handOffAllToOtherEngine()
      // 当前这条立刻交给 mpv 续播（画面层已由 ensureMpvHost 确保存在）
      if (mpvIndex != idx) {
        if (mpvIndex >= 0) mpvEngine.stop()
        mpvIndex = idx
        mpvRetriedIndex = -1
        endHandled = false
        endGuard.reset()
        loadStartedAt = SystemClock.elapsedRealtime()
        mpvVisible = true
        mpvEngine.play(item.url)
        mpvEngine.setPaused(wasPaused)
        if (resumeSec > 1.0) resumeMpvAt(resumeSec)
      } else {
        // 已经在 mpv 上（自动模式下这条本来就是 mpv 兜底条目）：保持原样，只确保可见
        mpvVisible = true
        mpvEngine.pump()
      }
      viewModel.showHint(next.hint)
      return
    }

    // ── 切回自动 / 固定内置 ──
    viewModel.kernelMode = next
    if (!mpvOwns(idx) && wasMpv) {
      // mpv 若正占着这一条：先停它（否则 Exo 起播时两条音轨会叠一下），位置留给 Exo 续播
      if (mpvIndex >= 0) mpvResumeSec[mpvIndex] = mpvEngine.positionSec()
      mpvEngine.stop()
      mpvIndex = -1
      mpvVisible = false
    }
    val keepMpv = if (next == FeedKernelMode.AUTO) mpvServed.toSet() else emptySet()
    pool.reclaimFromOtherEngine(keepMpv)
    // 按新模式重建 ExoPlayer 窗口（当前条 + 相邻页；AUTO 下仍归 mpv 的页会被池子跳过）
    pool.onPageChanged(
      center = idx,
      urlOf = { i -> viewModel.items.getOrNull(i)?.url },
      preferFfmpeg = { i ->
        viewModel.items.getOrNull(i)?.let { startPlanOf(it) == FeedStartPlan.FFMPEG } == true
      },
    )
    if (mpvOwns(idx)) {
      // 新模式仍由 mpv 负责（AUTO + 这条此前已在 mpvServed）：保持 / 重新接管 mpv
      syncMpvWithIndex(idx)
      applySnapshotFor(idx)
      viewModel.showHint(next.hint)
      return
    }
    mpvVisible = false
    pool.setPlayWhenReady(!wasPaused)
    applySnapshotFor(idx)
    if (resumeSec > 1.0) restoreSeek(resumeSec * 1000.0)
    viewModel.showHint(next.hint)
  }

  /**
   * 把某一页此刻的播放状态抄进 UI 状态。
   *
   * mpv 负责的页（兜底条目 / 整队锁 mpv）在池子里没有实例，直接读池子只会拿到 null，
   * 把时长和进度全清掉、等 250ms 心跳再填回来 —— 那就是一条明显的闪动。
   * 这里按负责内核分流：mpv 页读 mpv 引擎，其余照旧读池子快照。
   */
  private fun applySnapshotFor(page: Int) {
    if (mpvOwns(page) && mpvIndex == page) {
      viewModel.applySnapshot(
        FeedPlaybackSnapshot(
          durationMs = (mpvEngine.durationSec() * 1000.0).toLong().coerceAtLeast(0L),
          positionMs = (mpvEngine.positionSec() * 1000.0).toLong().coerceAtLeast(0L),
          playing = !mpvEngine.isPaused(),
          frameVisible = mpvEngine.hasPicture(),
        ),
      )
      return
    }
    viewModel.applySnapshot(pool.snapshotOf(page))
  }

  /** 当前条此刻的播放位置（秒），切换内核时用来续播。 */
  private fun currentPositionSec(): Double {
    val idx = viewModel.index
    val sec = if (mpvOwns(idx)) {
      mpvEngine.positionSec()
    } else {
      (pool.snapshotOf(idx)?.positionMs ?: 0L) / 1000.0
    }
    return if (sec > 0.0) sec else viewModel.positionSec
  }

  // ══════════════════ FeedGestureHost ══════════════════

  override val durationMs: Long
    get() = if (mpvOwns(viewModel.index)) {
      (mpvEngine.durationSec() * 1000.0).toLong().takeIf { it > 0 } ?: 0L
    } else {
      pool.active()?.duration?.takeIf { it > 0 } ?: 0L
    }

  override val positionMs: Long
    get() = if (mpvOwns(viewModel.index)) {
      (mpvEngine.positionSec() * 1000.0).toLong().coerceAtLeast(0L)
    } else {
      pool.active()?.currentPosition?.coerceAtLeast(0L) ?: 0L
    }

  /**
   * 只改**当前 Activity 窗口**的亮度，不动系统设置。
   *
   * 这与 Flutter 版那套 `setScreenBrightness` 有本质区别：后者是系统级写入，用户退出
   * 页面之后整台手机还停留在刚才那个亮度。窗口级亮度随着 Activity 销毁自动失效，
   * 零残留，也不需要任何权限。
   *
   * 拖动过程中**只到这里为止**，不落盘（每帧一次 `edit()` 太贵）——
   * 落盘在松手时走一次 [commitBrightness]。
   */
  override fun setBrightness(fraction: Float) {
    brightnessValue = fraction.coerceIn(0.01f, 1f)
    applyWindowBrightness(brightnessValue)
  }

  /**
   * 松手落盘：让「下次进来还是这个亮度」成立。
   *
   * 写的是主播放器同一个键（[PlayerPreferences.defaultBrightness]），所以两边是**同一份**
   * 记忆：主播放器里调暗过，进视界流也是暗的，反之亦然。
   *
   * ⚠️ 开关关着就什么都不写。这是「用户明确说了不要记」的唯一含义，
   * 不因为我们这层是新加的就可以绕过它。
   */
  override fun commitBrightness(fraction: Float) {
    if (!playerPreferences.rememberBrightness.get()) return
    playerPreferences.defaultBrightness.set(fraction.coerceIn(0.01f, 1f))
  }

  private fun applyWindowBrightness(fraction: Float) {
    val lp = window.attributes
    lp.screenBrightness = fraction
    window.attributes = lp
  }

  /**
   * 记住的全局亮度；`null` = 没有可用的记忆，调用方回退到系统亮度。
   *
   * `default_brightness` 的默认值是 `-1f`（沿用主播放器的 `BRIGHTNESS_NOT_SET` 约定），
   * 所以这里必须**范围校验**而不是只判非空 —— 直接拿 `-1` 去写
   * `screenBrightness` 在部分机型上等于「最暗」，比「不接管」更糟。
   */
  private fun rememberedBrightness(): Float? {
    if (!playerPreferences.rememberBrightness.get()) return null
    val value = playerPreferences.defaultBrightness.get()
    return value.takeIf { it in 0.01f..1f }
  }

  /**
   * 读一次系统亮度作为指示条的起点，之后就不再碰系统设置了。
   *
   * 只在「没有记忆」时用（见 [rememberedBrightness]）：本窗口上已经有值时优先用它 ——
   * 那是用户这一刻眼睛看到的值（横竖屏重建会走到这里），比系统设置更贴近事实。
   */
  private fun readSystemBrightness(): Float =
    window.attributes.screenBrightness.takeIf { it in 0f..1f }
      ?: runCatching {
        Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS)
          .coerceIn(0, 255) / 255f
      }.getOrDefault(0.6f)

  private fun readSystemVolume(): Float {
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    if (max <= 0) return 0.5f
    return (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max).coerceIn(0f, 1f)
  }

  /** flags = 0：不要弹出系统的音量条，我们自己有指示条 */
  override fun setVolume(fraction: Float) {
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    if (max <= 0) return
    volumeValue = fraction.coerceIn(0f, 1f)
    runCatching {
      audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (volumeValue * max).roundToInt(), 0)
    }
  }

  override fun showVerticalIndicator(kind: VerticalZone?, fraction: Float) {
    gestureUi.showIndicator(kind, fraction)
  }

  override fun beginSeek(startMs: Long) {
    seekPreviewTargetMs = startMs
    lastPreviewCommitAt = 0L
    gestureUi.seekStartMs = startMs
    gestureUi.seekTargetMs = startMs
    if (mpvOwns(viewModel.index)) {
      wasPlayingBeforeSeek = !mpvEngine.isPaused()
      mpvEngine.setPaused(true)
      return
    }
    val player = pool.active() ?: return
    wasPlayingBeforeSeek = player.playWhenReady
    player.playWhenReady = false
  }

  /**
   * 拖动过程中的预览。
   *
   * 每 [SEEK_PREVIEW_INTERVAL_MS] 才真正下发一次 seek：画面跟手变、但又不至于每个
   * 移动事件都让解码器重新定位一次（那会在高码率片子上卡成一帧一帧的幻灯片）。
   * 卡片上的数字则是实时更新的，无论有没有下发。
   */
  override fun previewSeek(targetMs: Long) {
    seekPreviewTargetMs = targetMs
    gestureUi.seekTargetMs = targetMs
    val now = SystemClock.elapsedRealtime()
    if (now - lastPreviewCommitAt < SEEK_PREVIEW_INTERVAL_MS) return
    lastPreviewCommitAt = now
    applySeek(targetMs / 1000.0)
  }

  override fun commitSeek(targetMs: Long) {
    // 松手的落点无条件下发（不走 120ms 节流），并且与预览走同一个入口 ——
    // 见 applySeek：所有 seek 都必须在那里给闸门记一笔，漏一处就等于没装闸门。
    applySeek(targetMs / 1000.0)
    if (wasPlayingBeforeSeek) {
      if (mpvOwns(viewModel.index)) mpvEngine.setPaused(false) else pool.active()?.playWhenReady = true
    }
    wasPlayingBeforeSeek = false
    gestureUi.endSeek()
    // 停在片尾是「有意为之」，但屏幕上什么都没有发生，得给一句话说明
    if (seekParkedAtEnd) viewModel.showHint(FEED_END_HINT)
  }

  /**
   * 所有 seek 的唯一出口（手势预览 / 手势松手 / 底部滑块的预览与松手）。
   *
   * 除了真正搬动播放头，还要给 [endGuard] 记一笔 —— 两个内核在跳到片尾时都会立刻
   * 报「播完」，不记账就会把「拖到底」当成「看完了」而自动翻页。
   *
   * 落点是否已在片尾也在这里判：mpv 按 `absolute+keyframes` 落地，拖到片尾会停在
   * 最后一个关键帧上，后面还剩小半个 GOP 真的会播出去 —— 只靠「走够路程」那条判据
   * 挡不住它，得让这一轮整个判死。
   */
  private fun applySeek(sec: Double) {
    val targetMs = (sec * 1000.0).toLong().coerceAtLeast(0L)
    seekParkedAtEnd = FeedEndGuard.isInEndZone(targetMs, durationMs)
    endGuard.onSeek(parkedAtEnd = seekParkedAtEnd)
    if (mpvOwns(viewModel.index)) {
      mpvEngine.seekTo(sec)
      return
    }
    pool.active()?.seekTo(targetMs)
  }

  override fun requestEdgeBack() {
    exit()
  }

  // ══════════════════ 生命周期 ══════════════════

  /**
   * 用户即将离开（上划 / Home）：最早的离开信号，先盖住再让系统做动画。
   * 详见 `privacy/AppBackgroundBlurController`。
   */
  override fun onUserLeaveHint() {
    super.onUserLeaveHint()
    AppBackgroundBlurController.onUserLeaveHint(this)
  }

  override fun onPause() {
    super.onPause()
    // 进后台一律暂停：回来时不自动续播，免得用户只是切出去回个消息声音就冒出来
    runCatching { pool.setPlayWhenReady(false) }
    if (mpvIndex >= 0) mpvEngine.setPaused(true)
    viewModel.paused = true
  }

  override fun onDestroy() {
    isExiting = true
    tickerJob?.cancel()
    tickerJob = null
    pool.releaseAll()
    // mpv 是进程级单例：不释放就会把内核连同它的线程一直挂在进程里
    mpvEngine.release()
    super.onDestroy()
  }

  companion object {
    private const val EXTRA_ITEMS = "feed_items"
    private const val EXTRA_LIBRARY_ID = "feed_library_id"
    private const val EXTRA_FAVORITES_ONLY = "feed_favorites_only"

    /** 拖动预览 seek 的最小间隔（毫秒） */
    private const val PREVIEW_SEEK_MIN_INTERVAL_MS = 140L

    /** 拖动预览的最小位移（秒）：不到这个数就沿用上一帧的落点，省一次回源 */
    private const val PREVIEW_SEEK_MIN_DELTA_SEC = 1.0

    /**
     * 视界流拉流用的默认请求头。
     *
     * ## 为什么要 Referer 指向 **Emby 服务器**而不是直链自己
     *
     * strm 的真实媒体在网盘 CDN 上。网盘的防盗链普遍要求「Referer 是某个已知站点」，
     * 而**自引用的 Referer（直链自己的域名）常被直接判为非法** ——
     * 现象就是用户看到的「服务器拒绝了」。主播放器（mpv）早就是这么做的
     * （`EmbyViewModel.putStreamHeaders`），这里跟它保持一致。
     *
     * ## 为什么从 [items] 的 URL 反推 origin，而不是注入服务器对象
     *
     * 池是在 `onCreate` 里**同步**构造的，而拿当前服务器要走
     * `embyRepository.awaitCurrentServer()`（suspend）。而视界流的 URL 本身就是
     * `{host}/emby/Videos/{id}/stream?...`（见 `EmbyClient.videoStreamUrl`），
     * **origin 就在字符串里** —— 直接解析即可，不必为了取一个前缀把构造改成异步。
     *
     * ⚠️ 只取**第一条能解析出 origin 的** URL：同一批队列来自同一个服务器，
     * 而加载更多追加的条目也是同库（同 server），所以一条足够。
     * 全都解析不出来时退化为「只带 UA」—— 至少比什么都不带强。
     */
    private fun feedStreamHeaders(items: List<FeedItem>): Map<String, String> {
      val headers = LinkedHashMap<String, String>()
      headers["User-Agent"] = EmbyClient.STREAM_USER_AGENT
      items.asSequence()
        .mapNotNull { runCatching { Uri.parse(it.url) }.getOrNull() }
        .firstOrNull { it.scheme != null && it.host != null }
        ?.let { u ->
          val port = if (u.port != -1) ":${u.port}" else ""
          headers["Referer"] = "${u.scheme}://${u.host}$port"
        }
      return headers
    }

    /**
     * 启动视界流。
     *
     * @param items 随机出来的播放队列；**为空就不启动**，调用方应在此之前把
     *              「没有可播放内容」提示到位
     */
    fun launch(
      context: Context,
      items: List<FeedItem>,
      libraryId: String?,
      favoritesOnly: Boolean,
    ) {
      if (items.isEmpty()) return
      val intent = Intent(context, VerticalFeedActivity::class.java).apply {
        putExtra(EXTRA_ITEMS, ArrayList(items))
        putExtra(EXTRA_LIBRARY_ID, libraryId)
        putExtra(EXTRA_FAVORITES_ONLY, favoritesOnly)
      }
      if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(intent)
    }

    @Suppress("DEPRECATION", "UNCHECKED_CAST")
    private fun readItems(intent: Intent): List<FeedItem> =
      (intent.getSerializableExtra(EXTRA_ITEMS) as? ArrayList<FeedItem>).orEmpty()
  }
}
