package app.marlboroadvance.mpvex.ui.player.controls

import android.widget.Toast
import app.marlboroadvance.mpvex.ui.player.engine.PlaybackSpeed
import app.marlboroadvance.mpvex.ui.player.engine.PlayerLib

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import android.content.res.Configuration.ORIENTATION_PORTRAIT
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.constraintlayout.compose.ConstraintLayout
import androidx.constraintlayout.compose.Dimension
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.AppearancePreferences
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import app.marlboroadvance.mpvex.preferences.PlayerButton
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.preferences.preference.deleteAndGet
import app.marlboroadvance.mpvex.preferences.preference.plusAssign
import app.marlboroadvance.mpvex.preferences.preference.minusAssign
import app.marlboroadvance.mpvex.ui.player.Decoder.Companion.getDecoderFromValue
import app.marlboroadvance.mpvex.ui.player.DislikePlayerActions
import app.marlboroadvance.mpvex.ui.player.DislikeRemarkDialog
import app.marlboroadvance.mpvex.ui.player.HDRFormat
import app.marlboroadvance.mpvex.ui.player.Panels
import app.marlboroadvance.mpvex.ui.player.PlaybackMemory
import app.marlboroadvance.mpvex.ui.player.PlayerActivity
import app.marlboroadvance.mpvex.ui.player.PlayerUpdates
import app.marlboroadvance.mpvex.ui.player.PlayerViewModel
import app.marlboroadvance.mpvex.ui.player.Sheets
import app.marlboroadvance.mpvex.ui.player.SpeedOverlayStyle
import app.marlboroadvance.mpvex.ui.player.VideoAspect
import app.marlboroadvance.mpvex.ui.player.controls.components.BrightnessSlider
import app.marlboroadvance.mpvex.ui.player.controls.components.CompactSpeedIndicator
import app.marlboroadvance.mpvex.ui.player.controls.components.ControlsButton
import app.marlboroadvance.mpvex.ui.player.controls.components.PlayerControlGlassBorder
import app.marlboroadvance.mpvex.ui.player.controls.components.PlayerControlGlassFill
import app.marlboroadvance.mpvex.ui.player.controls.components.PlayerStatusIndicators
import app.marlboroadvance.mpvex.ui.player.controls.components.SeekPlayerUpdate
import app.marlboroadvance.mpvex.ui.player.controls.components.SeekbarWithTimers
import app.marlboroadvance.mpvex.ui.player.controls.components.SkipEpisodeIcon
import app.marlboroadvance.mpvex.ui.player.controls.components.SlideToUnlock
import app.marlboroadvance.mpvex.ui.player.controls.components.SpeedControlSlider
import app.marlboroadvance.mpvex.ui.player.controls.components.TextPlayerUpdate
import app.marlboroadvance.mpvex.ui.player.controls.components.VolumeSlider
import app.marlboroadvance.mpvex.ui.player.controls.components.sheets.toFixed
import app.marlboroadvance.mpvex.ui.player.engine.supportsButton
import app.marlboroadvance.mpvex.ui.theme.controlColor
import app.marlboroadvance.mpvex.ui.theme.playerRippleConfiguration
import app.marlboroadvance.mpvex.ui.theme.spacing
import `is`.xyz.mpv.MPVLib
import `is`.xyz.mpv.Utils
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.math.abs

@Suppress("CompositionLocalAllowlist")
val LocalPlayerButtonsClickEvent = staticCompositionLocalOf { {} }

/**
 * 首帧刚上屏时，`paused-for-cache` 往往还会滞后一段时间才变 no。
 *
 * 这段时间里 [PlayerFirstFrameLoading] 正在淡出，如果缓冲圈立刻按
 * `pausedForCache && firstFrameRendered` 出现，就会形成「带文字的首帧圈淡出、
 * 裸缓冲圈接上」的第二次 loading。给它一个交接窗口：窗口内继续由首帧层负责；
 * 只有窗口结束仍处于缓存等待（真卡住）才允许缓冲圈接管。
 */
private const val FIRST_FRAME_BUFFER_GUARD_MS = 1_500L

/**
 * 竖屏顶栏右侧的「快捷开关」集合。
 *
 * 这几个都是「设一次就不用再碰」的低频项：解码器 / 音轨 / 字幕 / 收藏 / 更多。
 * 放右上角既不占底部空间，也不影响常用操作。
 *
 * 刻意只保留 5 个：5 × 40dp + 间距 ≈ 220dp，竖屏顶栏还能给标题留出可读宽度；
 * 再多会把标题压成省略号。章节类按钮不在这里（它们落到左簇），避免顶栏被撑满。
 *
 * 用户仍然可以在「播放器控件」设置里自由增删 —— 这里只决定「显示在哪个区域」，
 * 不是硬性订阅；把某一项移出竖屏列表，顶栏自然也不会出现它。
 *
 * ⚠️ 上面那句「给标题留宽度」已经过时：标题现在单独一行压在进度条上方
 * （见 `portraitBottomTitle`），顶栏整行都能给快捷开关用。所以又补进了
 * [PlayerButton.SLEEP_TIMER]（6 × 40dp ≈ 264dp，411dp 屏仍然放得下）。
 * 它和这一组同属「设一次就不用再碰」的低频项，放底栏会跟高频操作抢位置。
 */
private val PORTRAIT_TOP_SHORTCUTS =
  setOf(
    PlayerButton.DECODER,
    PlayerButton.AUDIO_TRACK,
    PlayerButton.SUBTITLES,
    PlayerButton.EMBY_FAVORITE,
    PlayerButton.SLEEP_TIMER,
    PlayerButton.MORE_OPTIONS,
  )

/**
 * 竖屏底部的**排列顺序**分组：画面类工具排在按钮条的右半边。
 *
 * 竖屏底部已经合并成一条连续按钮条（见 [CenteredBottomPlayerControlsPortrait]），
 * 这里不再决定「左右簇」的坐标，而是决定**谁排在右边**：
 * 这一组里的排在按钮条末尾，其余按用户配置的先后顺序排在前面。
 *
 * 屏幕旋转的按钮挪到了右边（原来画中画的位置），画中画则回到左边，
 * 两者位置对调 —— 旋转是「换一个视角看」的动作，和比例/缩放这类画面工具放一起更顺。
 */
private val PORTRAIT_RIGHT_CLUSTER =
  setOf(
    PlayerButton.FRAME_NAVIGATION,
    PlayerButton.VIDEO_ZOOM,
    PlayerButton.ASPECT_RATIO,
    PlayerButton.SCREEN_ROTATION,
    // 画面旋转同样是「画面类」工具：和缩放 / 比例 / 屏幕旋转排在一起，
    // 否则它会因为插入位置靠前而跑到播放状态类按钮中间去。
    PlayerButton.VIDEO_ROTATE,
  )

fun <T> playerControlsExitAnimationSpec(): FiniteAnimationSpec<T> =
  tween(
    durationMillis = 300,
    easing = FastOutSlowInEasing,
  )

fun <T> playerControlsEnterAnimationSpec(): FiniteAnimationSpec<T> =
  tween(
    durationMillis = 100,
    easing = LinearOutSlowInEasing,
  )

/**
 * 正中控件组两侧的「后退 / 前进 10 秒」键。
 *
 * 外观与上/下一集同款（玻璃圆底），尺寸略小一档（44dp，正中播放键 64dp、
 * 上/下一集 56dp），排布顺序：[后退10s · 上一集 · 播放 · 下一集 · 前进10s]。
 */
@Composable
private fun CenterSeekButton(
  forward: Boolean,
  onClick: () -> Unit,
) {
  val hideBackground by koinInject<AppearancePreferences>()
    .hidePlayerButtonsBackground.collectAsState()
  // 步长跟着偏好走 ⇒ 改完设置立刻反映在按钮上，无需重启播放器。
  // 用 collectAsState 而不是 .get()：后者在 Composable 里读一次就不会再更新。
  // 前进/后退是两个独立值（跳片头要 10s、跳过场可能要 30s，合成一个两边都别扭）。
  val playerPrefs = koinInject<PlayerPreferences>()
  val stepSeconds by
    remember(forward) {
      if (forward) playerPrefs.seekForwardSeconds else playerPrefs.seekBackwardSeconds
    }
      .collectAsState()
  val buttonShadow =
    Brush.radialGradient(
      0.0f to Color.Black.copy(alpha = 0.3f),
      0.7f to Color.Transparent,
      1.0f to Color.Transparent,
    )
  Surface(
    modifier =
      Modifier
        .size(44.dp)
        .clip(CircleShape)
        .clickable(onClick = onClick)
        .then(
          if (hideBackground) {
            Modifier.background(brush = buttonShadow, shape = CircleShape)
          } else {
            Modifier
          },
        ),
    shape = CircleShape,
    color =
      if (!hideBackground) {
        PlayerControlGlassFill
      } else {
        Color.Transparent
      },
    contentColor = controlColor,
    tonalElevation = 0.dp,
    shadowElevation = 0.dp,
    border =
      if (!hideBackground) {
        BorderStroke(1.dp, PlayerControlGlassBorder)
      } else {
        null
      },
  ) {
    // 时长可变（前进/后退还不一样）⇒ 不能用 Icons 的 Forward10/Replay30
    // 这类**固定档位**图标 —— 那套图标只覆盖 10/30/45/60，用户调到别的秒数就没有对应图标。
    // ⚠️ **不要叠在一起**：早前是 `Box(Alignment.Center)` 里 Icon(fillMaxSize) + Text
    //   居中重合，数字正好压在双箭头的两个三角之间，糊成一团。
    // ⇒ 改成**上下排布**：箭头像小尺寸的标题图标在上、秒数在下。
    //   箭头保持全不透明（它现在是方向主体，不再是「半透明背景」）；
    //   秒数用 labelSmall 避免 3 位数时撑破 44dp。
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = if (forward) Icons.Default.FastForward else Icons.Default.FastRewind,
        contentDescription =
          stringResource(
            if (forward) R.string.player_control_forward_10s else R.string.player_control_rewind_10s,
            stepSeconds,
          ),
        tint = controlColor,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = stepSeconds.toString(),
        color = controlColor,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
      )
    }
  }
}

@OptIn(
  ExperimentalAnimationGraphicsApi::class,
  ExperimentalMaterial3Api::class,
  ExperimentalMaterial3ExpressiveApi::class,
  ExperimentalFoundationApi::class,
)
@Composable
@Suppress("CyclomaticComplexMethod", "ViewModelForwarding")
fun PlayerControls(
  viewModel: PlayerViewModel,
  onBackPress: () -> Unit,
  modifier: Modifier = Modifier,
  /** 当前片源的 HDR 格式（仅 mpv 内核由 HDRFormatDetector 提供；GSY 保持默认 UNKNOWN） */
  hdrFormat: HDRFormat = HDRFormat.UNKNOWN,
) {
  val spacing = MaterialTheme.spacing
  val context = LocalContext.current
  val appearancePreferences = koinInject<AppearancePreferences>()
  val hideBackground by appearancePreferences.hidePlayerButtonsBackground.collectAsState()
  val playerPreferences = koinInject<PlayerPreferences>()
  val audioPreferences = koinInject<AudioPreferences>()
  val showSystemStatusBar by playerPreferences.showSystemStatusBar.collectAsState()
  val showSystemNavigationBar by playerPreferences.showSystemNavigationBar.collectAsState()
  // 控制条 << / >> 的步长（秒，forward 与 backward 是两个独立偏好）。
  val seekForwardSeconds by playerPreferences.seekForwardSeconds.collectAsState()
  val seekBackwardSeconds by playerPreferences.seekBackwardSeconds.collectAsState()
  // 控制条上的系统时钟 / 电量（两个独立开关，默认都关）。
  val showPlayerClock by playerPreferences.showPlayerClock.collectAsState()
  val showPlayerBattery by playerPreferences.showPlayerBattery.collectAsState()
  val showPlayerNetSpeed by playerPreferences.showPlayerNetSpeed.collectAsState()
  // 状态行里的网速读数：null = 本地文件 / 非网络流，整段不渲染。
  // 这是 StateFlow 的 collectAsState（androidx），与上面几条 Preference 的重载同名不同源，
  // 两个 import 都必须留着。
  val netSpeedBytesPerSec by viewModel.netSpeedBytesPerSec.collectAsState()
  val interactionSource = remember { MutableInteractionSource() }
  val controlsShown by viewModel.controlsShown.collectAsState()
  val areControlsLocked by viewModel.areControlsLocked.collectAsState()
  val seekBarShown by viewModel.seekBarShown.collectAsState()
  val pausedForCache by PlayerLib.propBoolean["paused-for-cache"].collectAsState()
  // 首帧是否已经上屏。只用于下面缓冲转圈的**去重**（见那一支的注释）：
  // 首帧未出时屏幕中央已经有 PlayerFirstFrameLoading 在转，再叠一个就是两个圈。
  val firstFrameRendered by viewModel.firstFrameRendered.collectAsState()
  // 缓冲圈是否已「接管」当前文件。换片时清零；首帧后先让首帧层完成淡出，
  // 只有 paused-for-cache 已经消失（或真卡住超过交接窗口）才允许它出现。
  var bufferIndicatorArmed by remember { mutableStateOf(false) }
  LaunchedEffect(firstFrameRendered) {
    if (!firstFrameRendered) bufferIndicatorArmed = false
  }
  LaunchedEffect(firstFrameRendered, pausedForCache) {
    if (!firstFrameRendered) return@LaunchedEffect
    if (pausedForCache != true) {
      bufferIndicatorArmed = true
    } else if (!bufferIndicatorArmed) {
      delay(FIRST_FRAME_BUFFER_GUARD_MS)
      bufferIndicatorArmed = true
    }
  }
  val paused by PlayerLib.propBoolean["pause"].collectAsState()
  val duration by PlayerLib.propInt["duration"].collectAsState()
  val position by PlayerLib.propInt["time-pos"].collectAsState()
  val precisePosition by viewModel.precisePosition.collectAsState()
  val preciseDuration by viewModel.preciseDuration.collectAsState()
  val playbackSpeed by PlayerLib.propFloat["speed"].collectAsState()
  val doubleTapSeekAmount by viewModel.doubleTapSeekAmount.collectAsState()
  val showDoubleTapOvals by playerPreferences.showDoubleTapOvals.collectAsState()
  val showSeekTime by playerPreferences.showSeekTimeWhileSeeking.collectAsState()
  var isSeeking by remember { mutableStateOf(false) }
  var resetControlsTimestamp by remember { mutableStateOf(0L) }
  val seekText by viewModel.seekText.collectAsState()
  val currentChapter by PlayerLib.propInt["chapter"].collectAsState()
  // 徽章档位取 `hwdec`（用户设置值），不取 `hwdec-current`（实际生效值）。
  // hwdec-current 只会是 no / mediacodec / mediacodec-copy —— mpv 协商完永远不返回
  // auto，拿它当循环状态会让 Auto 与零拷贝 HW+ 两档一按下就弹回 HW，循环退化成
  // HW↔SW。hwdec 是单击 / 面板真正写入的属性（见 DecoderSwitcher.apply），
  // 四档值都在其中，且换片时由 initOptions 重置为默认偏好，符合「只改当前会话」。
  val mpvDecoder by PlayerLib.propString["hwdec"].collectAsState()
  val decoder by remember { derivedStateOf { getDecoderFromValue(mpvDecoder ?: "auto") } }
  val isSpeedNonOne by remember(playbackSpeed) {
    derivedStateOf { abs((playbackSpeed ?: 1f) - 1f) > 0.001f }
  }
  val playerTimeToDisappear by playerPreferences.playerTimeToDisappear.collectAsState()
  val chapters by viewModel.chapters.collectAsState(persistentListOf())
  val playlistMode by playerPreferences.playlistMode.collectAsState()
    val haptic = LocalHapticFeedback.current
    
  val abLoopA by viewModel.abLoopA.collectAsState()
  val abLoopB by viewModel.abLoopB.collectAsState()

  // 进度条上的「已缓存」段。数据源在 [app.marlboroadvance.mpvex.ui.player.PlayerCacheWindow]：
  // 500ms 一拍从 mpv 的 `demuxer-cache-state` 取 cache-start / cache-end，
  // 本地文件与 GSY 内核恒为 null（那条带子对它们没有意义）。
  val cachedWindow by
    app.marlboroadvance.mpvex.ui.player.PlayerCacheWindow.window.collectAsState()

  val onOpenSheet: (Sheets) -> Unit = {
    viewModel.sheetShown.update { _ -> it }
    if (it == Sheets.None) {
      viewModel.showControls()
    } else {
      viewModel.hideControls()
      viewModel.panelShown.update { Panels.None }
    }
  }

  val onOpenPanel: (Panels) -> Unit = {
    viewModel.panelShown.update { _ -> it }
    if (it == Panels.None) {
      viewModel.showControls()
    } else {
      viewModel.hideControls()
      viewModel.sheetShown.update { Sheets.None }
    }
  }

  // ── 「标记为不喜欢」：单击切换、长按写备注 ──
  // 弹框状态放在控制条这一层（而不是按钮的 when 分支里）是因为 Dialog 需要访问它：
  // 按钮那边拿不到这里的 state，也没法在保存时回调。
  var showDislikeRemark by remember { mutableStateOf(false) }
  val dislikeIsMarked by DislikePlayerActions.isMarked.collectAsState()
  val onDislikeRemarkRequest: () -> Unit = {
    showDislikeRemark = true
    // 弹框时把控制条收起来，否则它会盖在弹框上面。
    viewModel.hideControls()
  }
  if (showDislikeRemark) {
    DislikeRemarkDialog(
      initialValue = DislikePlayerActions.currentReason(),
      showMarked = dislikeIsMarked,
      onDismiss = {
        showDislikeRemark = false
        viewModel.showControls()
      },
      onConfirm = { reason ->
        DislikePlayerActions.saveRemark(reason)
        showDislikeRemark = false
        viewModel.showControls()
      },
    )
  }

  // 轻提示：单击标记后的「已标记为不喜欢 / 已取消标记」。
  // 刻意用 collectAsState 而不是 LaunchedEffect：后者会随控制条整块被移除
  // （自动隐藏、切面板、退出全屏）而丢掉协程，提示就永远不弹了。
  val dislikeToast by DislikePlayerActions.toast.collectAsState()
  dislikeToast?.let {
    Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
    DislikePlayerActions.consumeToast()
  }

  val topRightControlsPref by appearancePreferences.topRightControls.collectAsState()
  val bottomRightControlsPref by appearancePreferences.bottomRightControls.collectAsState()
  val bottomLeftControlsPref by appearancePreferences.bottomLeftControls.collectAsState()
  val portraitBottomControlsPref by appearancePreferences.portraitBottomControls.collectAsState()

  // 当前内核：不支持的按钮直接从控件栏移除（而不是「渲染了但点了没反应」）
  val engineKind = PlayerLib.kind

  // 直出模式（vo=mediacodec_embed）没有滤镜链：画面旋转在这里也做不了，
  // 与 `EngineFeature` 的过滤同一语义 —— 不支持就不渲染按钮。
  // 读一次偏好即可，切换解码器会重建播放页。
  val decoderPreferences = koinInject<app.marlboroadvance.mpvex.preferences.DecoderPreferences>()
  val directOutput = decoderPreferences.isDirectOutput()
  val supportedHere: (app.marlboroadvance.mpvex.preferences.PlayerButton) -> Boolean = { button ->
    engineKind.supportsButton(button) &&
      !(button == app.marlboroadvance.mpvex.preferences.PlayerButton.VIDEO_ROTATE && directOutput)
  }

  val (topRightButtons, bottomRightButtons, bottomLeftButtons) =
    remember(
      topRightControlsPref,
      bottomRightControlsPref,
      bottomLeftControlsPref,
      engineKind,
      directOutput,
    ) {
      val usedButtons = mutableSetOf<app.marlboroadvance.mpvex.preferences.PlayerButton>()
      val topR = appearancePreferences.parseButtons(topRightControlsPref, usedButtons)
      val bottomR = appearancePreferences.parseButtons(bottomRightControlsPref, usedButtons)
      val bottomL = appearancePreferences.parseButtons(bottomLeftControlsPref, usedButtons)
      listOf(topR, bottomR, bottomL)
    }.map { buttons -> buttons.filter(supportedHere) }

  // 竖屏控件列表按用途拆开：
  //   ① 顶栏右侧快捷开关：解码器 / 音轨 / 字幕 / 收藏 / 更多；
  //   ② 底部按钮条：剩下的全部，按「播放状态类 → 画面类」排成一条，居中显示。
  // 上一版是左右两簇分别贴边，中间空出一大块，看起来像被一条分割线切开；
  // 现在合并成一条连续（必要时可横向滚动）的按钮条，标题单独一行压在进度条上方。
  val (portraitTopButtons, portraitSideButtons) = remember(portraitBottomControlsPref) {
    appearancePreferences
      .parseButtons(portraitBottomControlsPref, mutableSetOf())
      .partition { it in PORTRAIT_TOP_SHORTCUTS }
  }
  // 上/下一集固定显示在屏幕正中的播放键两侧，从底部按钮条里剔除，避免重复出现；
  // 同时把「画面类」统一挪到按钮条末尾，保证它们始终在右半边。
  val portraitBottomButtons = remember(portraitSideButtons, engineKind, directOutput) {
    val playState = portraitSideButtons.filter { it !in PORTRAIT_RIGHT_CLUSTER }
    val displayState = portraitSideButtons.filter { it in PORTRAIT_RIGHT_CLUSTER }
    (playState + displayState)
      .filter { it != PlayerButton.PREVIOUS && it != PlayerButton.NEXT }
      .filter(supportedHere)
  }

  var isUnlockSliderDragging by remember { mutableStateOf(false) }

  LaunchedEffect(
    controlsShown,
    paused,
    isSeeking,
    resetControlsTimestamp,
    areControlsLocked,
    isUnlockSliderDragging,
  ) {
    if (controlsShown && paused == false && !isSeeking && !isUnlockSliderDragging) {
      // Use 2 second delay when controls are locked, otherwise use user preference
      val delayTime = if (areControlsLocked) 2000L else playerTimeToDisappear.toLong()
      delay(delayTime)
      viewModel.hideControls()
    }
  }

  val transparentOverlay by animateFloatAsState(
    if (controlsShown && !areControlsLocked) .8f else 0f,
    animationSpec = playerControlsExitAnimationSpec(),
    label = "controls_transparent_overlay",
  )

  GestureHandler(
    viewModel = viewModel,
    interactionSource = interactionSource,
  )

  DoubleTapToSeekOvals(doubleTapSeekAmount, seekText, showDoubleTapOvals, showSeekTime, showSeekTime, interactionSource)

  CompositionLocalProvider(
    LocalRippleConfiguration provides playerRippleConfiguration,
    LocalPlayerButtonsClickEvent provides { resetControlsTimestamp = System.currentTimeMillis() },
    LocalContentColor provides Color.White,
  ) {
    CompositionLocalProvider(
      LocalLayoutDirection provides LayoutDirection.Ltr,
    ) {
      val configuration = LocalConfiguration.current
      val isPortrait by remember(configuration) {
        derivedStateOf { configuration.orientation == ORIENTATION_PORTRAIT }
      }

      // 手势滑块的状态在控件层之外也要用：滑块浮层是 ConstraintLayout 的**兄弟**
      // （见本函数末尾「手势滑块浮层」段），所以在这里取，不在控件层的 lambda 里取。
      val isBrightnessSliderShown by viewModel.isBrightnessSliderShown.collectAsState()
      val isVolumeSliderShown by viewModel.isVolumeSliderShown.collectAsState()
      val brightness by viewModel.currentBrightness.collectAsState()
      val volume by viewModel.currentVolume.collectAsState()
      val mpvVolume by PlayerLib.propInt["volume"].collectAsState()
      val swapVolumeAndBrightness by playerPreferences.swapVolumeAndBrightness.collectAsState()
      val reduceMotion by playerPreferences.reduceMotion.collectAsState()

      ConstraintLayout(
        modifier =
          modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                Pair(0f, Color.Black),
                Pair(.4f, Color.Transparent),
                Pair(.6f, Color.Transparent),
                Pair(1f, Color.Black),
              ),
              alpha = transparentOverlay,
            ),
      ) {
        val (topLeftControls, topRightControls) = createRefs()
        val unlockControlsButton = createRef()
        // 锁屏态下的只读进度条（解锁条上方那一行）
        val lockedProgress = createRef()
        val (bottomRightControls, bottomLeftControls) = createRefs()
        val playerPauseButton = createRef()
        val seekbar = createRef()
        val bottomGestureGuard = createRef()
        // 系统时钟 + 电量：独立约束块。
        // ⚠️ **锚点必须跟着朝向变**（这条吃过亏）：
        // 之前两种朝向都锚 `bottom→seekbar.top`，而那一行在两种朝向下都已被占 ——
        //   · 竖屏：portraitBottomTitle 也锚 seekbar.top 且横向占满 ⇒ 压在标题上；
        //   · 横屏：bottomRightControls（含翻转按钮）同样锚 seekbar.top ⇒ 压在一起。
        // ⇒ 现在分别锚到**那一行控件的上方**：竖屏锚按钮簇上方、横屏锚右下簇上方，
        //   那一带本来就是留白，不与任何控件冲突。
        val statusIndicators = createRef()
        // 竖屏：标题放在进度条上方，单独一条约束（横屏不使用）
        val portraitBottomTitle = createRef()
        val (playerUpdates) = createRefs()

        val activity = LocalActivity.current as PlayerActivity
        val aspect by viewModel.videoAspect.collectAsState()
        val currentZoom by viewModel.videoZoom.collectAsState()

        val rawMediaTitle by PlayerLib.propString["media-title"].collectAsState()
        val mediaTitle by remember(rawMediaTitle, activity) {
          derivedStateOf {
            // mpv 拿不到片名时会把整条播放直链当 media-title 回传（Emby 的链里带 api_key），
            // 顶栏不能原样显示 —— 只对**显示**的那份打码，播放用的地址不受影响。
            val raw =
              rawMediaTitle?.takeIf { it.isNotBlank() }
                ?: activity.getTitleForControls()
            // ⚠️ 多版本媒体的**版本名不再拼进顶栏**：片名本身可能已经很长，版本名（如
            //   「4K · HEVC · 65.2 GB」）再追加一截会把整条标题撑到换行/截断，反而更难看。
            //   版本信息改由「更多 → 媒体信息」弹窗承载（见 PlayerMediaInfoDialog），
            //   那里能一次看完版本 + 容器 / 分辨率 / 码率 / 轨道等全部信息。
            app.marlboroadvance.mpvex.ui.player.redactUrlSecrets(raw).orEmpty()
          }
        }

        // Slider display duration: 1000ms shown + 300ms exit animation = 1300ms total
        val sliderDisplayDuration = 1000L

        val volumeSliderTimestamp by viewModel.volumeSliderTimestamp.collectAsState()
        val brightnessSliderTimestamp by viewModel.brightnessSliderTimestamp.collectAsState()

        // Track timestamp to restart timer on every gesture event
        LaunchedEffect(volumeSliderTimestamp) {
          if (isVolumeSliderShown && volumeSliderTimestamp > 0) {
            delay(sliderDisplayDuration)
            viewModel.isVolumeSliderShown.update { false }
          }
        }

        LaunchedEffect(brightnessSliderTimestamp) {
          if (isBrightnessSliderShown && brightnessSliderTimestamp > 0) {
            delay(sliderDisplayDuration)
            viewModel.isBrightnessSliderShown.update { false }
          }
        }

        val areSlidersShown = isBrightnessSliderShown || isVolumeSliderShown

        // ⚠️ 滑块本身不在这里组合 —— 见本函数末尾「手势滑块浮层」段。
        //    它们必须是 ConstraintLayout 的**兄弟**，才能画在中央控件之上。
        //    两个 ref 仍保留给那个段使用（`createRefs()` 已在上方分配）。

        val currentPlayerUpdate by viewModel.playerUpdate.collectAsState()
        val aspectRatio by viewModel.videoAspect.collectAsState()
        val currentAspectRatio by viewModel.currentAspectRatio.collectAsState()
        val videoZoom by viewModel.videoZoom.collectAsState()

        LaunchedEffect(currentPlayerUpdate, aspectRatio, videoZoom) {
          if (currentPlayerUpdate is PlayerUpdates.DynamicSpeedControl ||
            currentPlayerUpdate is PlayerUpdates.None
          ) {
            return@LaunchedEffect
          }
          delay(2000)
          viewModel.playerUpdate.update { PlayerUpdates.None }
        }

        AnimatedVisibility(
          currentPlayerUpdate !is PlayerUpdates.None,
          enter = fadeIn(playerControlsEnterAnimationSpec()),
          exit = fadeOut(playerControlsExitAnimationSpec()),
          modifier =
            Modifier
              .then(
                if (showSystemStatusBar) {
                  Modifier.windowInsetsPadding(WindowInsets.statusBars)
                } else {
                  Modifier
                }
              )
              .constrainAs(playerUpdates) {
                linkTo(parent.start, parent.end)
                top.linkTo(parent.top, if (isPortrait) 104.dp else 64.dp)
              },
        ) {
          when (currentPlayerUpdate) {
            is PlayerUpdates.DynamicSpeedControl -> {
              val speedUpdate = currentPlayerUpdate as PlayerUpdates.DynamicSpeedControl
              val currentSpeed = speedUpdate.speed
              // 形态只决定画什么：完整形态可以展开成刻度卡片，仅数值/不显示恒定或不画。
              val overlayStyle by playerPreferences.speedOverlayStyle.collectAsState()
              val shouldShowFull = speedUpdate.showFullOverlay
              var isCollapsed by remember { mutableStateOf(false) }

              LaunchedEffect(currentSpeed, shouldShowFull) {
                if (shouldShowFull) {
                  isCollapsed = false
                  delay(1500)
                  isCollapsed = true
                } else {
                  isCollapsed = true
                }
              }

              when {
                overlayStyle == SpeedOverlayStyle.Off -> Unit
                overlayStyle == SpeedOverlayStyle.Compact || isCollapsed ->
                  CompactSpeedIndicator(currentSpeed = currentSpeed)
                else ->
                  // Full speed control slider —— 0.1 步进的微调
                  SpeedControlSlider(
                    currentSpeed = currentSpeed,
                    onSpeedChange = { raw ->
                      // 统一经 PlaybackSpeed 量化：0.1 精度、0.1~10.0，防浮点累积误差。
                      val snapped = PlaybackSpeed.quantize(raw)
                      PlayerLib.setPropertyFloat("speed", snapped)
                      PlaybackMemory.saveSpeed(playerPreferences, viewModel.seriesKey, snapped)
                      // 回写一层，让浮窗数值立刻跟上点击，并把收起计时重新顶满。
                      viewModel.playerUpdate.update {
                        PlayerUpdates.DynamicSpeedControl(snapped, true)
                      }
                    },
                  )
              }
            }
            is PlayerUpdates.AspectRatio -> {
              val customRatiosSet by playerPreferences.customAspectRatios.collectAsState()
              val displayText = if (currentAspectRatio > 0) {
                // Custom aspect ratio - try to find its label first
                val customLabel = customRatiosSet.firstNotNullOfOrNull { str ->
                  val parts = str.split("|")
                  if (parts.size == 2) {
                    val savedRatio = parts[1].toDoubleOrNull()
                    if (savedRatio != null && kotlin.math.abs(savedRatio - currentAspectRatio) < 0.01) {
                      parts[0] // Return the label
                    } else null
                  } else null
                }
                
                customLabel ?: run {
                  // No custom label found, use preset names or format as ratio
                  val ratio = currentAspectRatio
                  when {
                    kotlin.math.abs(ratio - 16.0/9.0) < 0.01 -> "16:9"
                    kotlin.math.abs(ratio - 4.0/3.0) < 0.01 -> "4:3"
                    kotlin.math.abs(ratio - 16.0/10.0) < 0.01 -> "16:10"
                    kotlin.math.abs(ratio - 21.0/9.0) < 0.01 -> "21:9"
                    kotlin.math.abs(ratio - 32.0/9.0) < 0.01 -> "32:9"
                    kotlin.math.abs(ratio - 1.0) < 0.01 -> "1:1"
                    kotlin.math.abs(ratio - 2.35) < 0.01 -> "2.35:1"
                    kotlin.math.abs(ratio - 2.39) < 0.01 -> "2.39:1"
                    else -> String.format("%.2f:1", ratio)
                  }
                }
              } else {
                // Standard mode (Fit/Crop/Stretch)
                stringResource(aspectRatio.titleRes)
              }
              TextPlayerUpdate(displayText)
            }
            is PlayerUpdates.ShowText ->
              TextPlayerUpdate(
                (currentPlayerUpdate as PlayerUpdates.ShowText).value,
                modifier = Modifier.widthIn(min = 120.dp),
              )

            is PlayerUpdates.VideoZoom -> {
              val zoomPercentage = (videoZoom * 100).toInt()
              TextPlayerUpdate(
                text = stringResource(R.string.player_update_zoom, zoomPercentage), 
                modifier = Modifier, // Let content size determine width
              )
            }

            is PlayerUpdates.HorizontalSeek -> {
              val seekUpdate = currentPlayerUpdate as PlayerUpdates.HorizontalSeek
              SeekPlayerUpdate(
                currentTime = seekUpdate.currentTime,
                seekDelta = "[${seekUpdate.seekDelta}]",
                modifier = Modifier, // Let content size determine width
              )
            }

            is PlayerUpdates.RepeatMode -> {
              val mode = (currentPlayerUpdate as PlayerUpdates.RepeatMode).mode
              val text = when (mode) {
                app.marlboroadvance.mpvex.ui.player.RepeatMode.OFF -> stringResource(R.string.player_update_repeat_off)
                app.marlboroadvance.mpvex.ui.player.RepeatMode.ONE -> stringResource(R.string.player_update_repeat_one)
                app.marlboroadvance.mpvex.ui.player.RepeatMode.ALL -> {
                  if (playlistMode && viewModel.hasPlaylistSupport()) {
                    stringResource(R.string.player_update_repeat_all)
                  } else {
                    stringResource(R.string.player_update_repeat_one)
                  }
                }
              }
              TextPlayerUpdate(text)
            }

            is PlayerUpdates.Shuffle -> {
              val enabled = (currentPlayerUpdate as PlayerUpdates.Shuffle).enabled
              val text = if (enabled) {
                if (playlistMode && viewModel.hasPlaylistSupport()) {
                  stringResource(R.string.player_update_shuffle_on)
                } else {
                  stringResource(R.string.player_update_shuffle_unavailable)
                }
              } else {
                stringResource(R.string.player_update_shuffle_off)
              }
              TextPlayerUpdate(text)
            }

            is PlayerUpdates.FrameInfo -> {
              val frameInfo = (currentPlayerUpdate as PlayerUpdates.FrameInfo)
              val text = if (frameInfo.totalFrames > 0) {
                stringResource(R.string.player_update_frame_with_total, frameInfo.currentFrame, frameInfo.totalFrames)
              } else {
                stringResource(R.string.player_update_frame, frameInfo.currentFrame)
              }
              TextPlayerUpdate(text)
            }

            else -> {}
          }
        }

        val areButtonsVisible = controlsShown && !areControlsLocked && !areSlidersShown

        AnimatedVisibility(
          visible = controlsShown && areControlsLocked,
          enter = fadeIn(),
          exit = fadeOut(),
          modifier =
            Modifier
              .constrainAs(unlockControlsButton) {
                bottom.linkTo(parent.bottom, spacing.extraLarge)
                start.linkTo(parent.start)
                end.linkTo(parent.end)
              },
        ) {
          SlideToUnlock(
            onUnlock = { viewModel.unlockControls() },
            onDraggingChanged = { isDragging -> isUnlockSliderDragging = isDragging },
          )
        }

        // 锁屏态的只读进度：单击画面唤起控件时出现，2 秒后随控件一起自动隐藏
        // （锁屏态的自动隐藏时长在文件上方的 LaunchedEffect 里固定为 2000ms）。
        // 不可交互 —— 详见 [LockedProgressStrip] 顶部注释。
        AnimatedVisibility(
          visible = controlsShown && areControlsLocked,
          enter = fadeIn(),
          exit = fadeOut(),
          modifier =
            Modifier
              .constrainAs(lockedProgress) {
                // 压在滑动解锁条上方：解锁条自己贴着屏幕底边（extraLarge），
                // 两者不能同高，否则进度条会被滑块的轨道盖住。
                bottom.linkTo(unlockControlsButton.top, spacing.medium)
                start.linkTo(parent.start, spacing.extraLarge)
                end.linkTo(parent.end, spacing.extraLarge)
              },
        ) {
          LockedProgressStrip(
            position = if (precisePosition > 0f) precisePosition else (position?.toFloat() ?: 0f),
            duration = if (preciseDuration > 0f) preciseDuration else (duration?.toFloat() ?: 0f),
          )
        }

        AnimatedVisibility(
          visible = controlsShown && !areControlsLocked,
          enter = fadeIn(playerControlsEnterAnimationSpec()),
          exit = fadeOut(playerControlsExitAnimationSpec()),
          modifier =
            Modifier.constrainAs(playerPauseButton) {
              end.linkTo(parent.absoluteRight)
              start.linkTo(parent.absoluteLeft)
              // 竖屏与横屏一致：播放键（含上/下一集）压在屏幕垂直中线上
              top.linkTo(parent.top)
              bottom.linkTo(parent.bottom)
            },
        ) {
          val showLoadingCircle by playerPreferences.showLoadingCircle.collectAsState()
          val icon = AnimatedImageVector.animatedVectorResource(R.drawable.anim_play_to_pause)
          val interaction = remember { MutableInteractionSource() }

          // ── 上下集按钮的「按下计数」──
          // 每点一次 +1，`SkipEpisodeIcon` 据此重放一次「三角滑入 + 放大」。
          // ⚠️ 用计数而不是布尔：布尔值第二次点击没有变化，LaunchedEffect 不会重跑，
          //    表现就是「只有第一下有动画」。
          var prevPress by remember { mutableStateOf(0) }
          var nextPress by remember { mutableStateOf(0) }
          // 这两个按钮原先只写了 clickable(enabled, onClick)，没有 indication
          // ⇒ 按下**没有涟漪**（中央播放键是有的）。这里补齐，手感才一致。
          val prevInteraction = remember { MutableInteractionSource() }
          val nextInteraction = remember { MutableInteractionSource() }

          when {
            // ⚠️ `firstFrameRendered` 这一项是**去重**用的，别删。
            //    首帧还没上屏时，屏幕中央已经有 `PlayerFirstFrameLoading`
            //    （PlayerActivity.setupPlayerControls 里，刻意挂在**控件层之外**，
            //    不受 controlsShown 影响）在转，还带一行「正在加载…」。
            //    而 mpv 在网络流起播阶段几乎必然把 `paused-for-cache` 置 yes，
            //    用户这时点一下屏幕（想看看到底怎么了）⇒ 控件显示 ⇒ 两个圈同时成立：
            //    一个在正中、一个被上方文字顶起半个行高，看着就是「两个加载动画」。
            //    两者语义完全一样（都在等画面），留带文字的那个更清楚；首帧一上屏，
            //    这一支接管缓冲（中途卡顿 / seek 后缓冲仍然只由这里表示）。
            // ⚠️ `bufferIndicatorArmed` 是**接力闸**：首帧后 paused-for-cache 常会
            //    滞后几百毫秒才变 no，只靠 firstFrameRendered 会让裸圈紧接着首帧层
            //    出现（用户看到的就是第二个 loading）。闸门见文件顶部常量与状态注释。
            pausedForCache == true && showLoadingCircle && firstFrameRendered && bufferIndicatorArmed -> {
              // 走统一入口 ⇒ 「外观 → 加载动画」的选择对缓冲指示也生效。
              // ⚠️ 96dp 是**基准**尺寸（还会乘用户设的缩放系数，默认 1.1×）；
              //    用 size 参数而不是 Modifier.size，否则缩放对它不生效。
              //    与原来的 LoadingIndicator 同尺寸，切换时画面不会跳。
              // ⚠️ tint 必须给，且与首帧层（PlayerActivity.PlayerFirstFrameLoading）
              //    同一个白色 0.85：这一层原来没传 tint ⇒ Lottie 播自己的原色
              //    （「小恐龙」是浅绿身体 + 蓝线条），于是同一个播放器里
              //    「起播时白色小恐龙、中途缓冲时绿色小恐龙」，看着像两套图标。
              //    压在画面上硬性白色半透明也对：彩色动画在亮画面上基本看不见。
              app.marlboroadvance.mpvex.ui.theme.AppLoadingIndicator(
                size = 96.dp,
                tint = Color.White.copy(alpha = 0.85f),
              )
            }

            else -> {
              val buttonShadow =
                Brush.radialGradient(
                  0.0f to Color.Black.copy(alpha = 0.3f),
                  0.7f to Color.Transparent,
                  1.0f to Color.Transparent,
                )

              if (playlistMode && viewModel.hasPlaylistSupport()) {
                androidx.compose.foundation.layout.Row(
                  horizontalArrangement = Arrangement.spacedBy(16.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  CenterSeekButton(forward = false) {
                    resetControlsTimestamp = System.currentTimeMillis()
                    viewModel.seekBy(-seekBackwardSeconds)
                  }

                  Surface(
                    modifier =
                      Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .clickable(
                          interactionSource = prevInteraction,
                          indication = ripple(),
                          enabled = viewModel.hasPrevious(),
                          onClick = {
                            resetControlsTimestamp = System.currentTimeMillis()
                            if (viewModel.hasPrevious()) {
                              // 先计数再切集：动画与切集并行，不让用户等动画
                              prevPress++
                              viewModel.playPrevious()
                            }
                          },
                        )
                        .then(
                          if (hideBackground) {
                            Modifier.background(brush = buttonShadow, shape = CircleShape)
                          } else {
                            Modifier
                          },
                        ),
                    shape = CircleShape,
                    color =
                      if (!hideBackground) {
                        PlayerControlGlassFill
                      } else {
                        Color.Transparent
                      },
                    contentColor = controlColor,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    border =
                      if (!hideBackground) {
                        BorderStroke(1.dp, PlayerControlGlassBorder)
                      } else {
                        null
                      },
                  ) {
                    SkipEpisodeIcon(
                      forward = false,
                      pressTick = prevPress,
                      tint =
                        if (viewModel.hasPrevious()) {
                          controlColor
                        } else {
                          // 无上一集：置灰且不响应点击（与可自定义控制条同一口径）
                          controlColor.copy(alpha = 0.38f)
                        },
                      contentDescription = stringResource(R.string.player_control_previous),
                      modifier = Modifier
                        .fillMaxSize()
                        .padding(MaterialTheme.spacing.small),
                    )
                  }

                  Surface(
                    modifier =
                      Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .clickable(interaction, ripple(), onClick = {
                          resetControlsTimestamp = System.currentTimeMillis()
                          viewModel.pauseUnpause()
                        })
                        .then(
                          if (hideBackground) {
                            Modifier.background(brush = buttonShadow, shape = CircleShape)
                          } else {
                            Modifier
                          },
                        ),
                    shape = CircleShape,
                    color =
                      if (!hideBackground) {
                        PlayerControlGlassFill
                      } else {
                        Color.Transparent
                      },
                    contentColor = controlColor,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    border =
                      if (!hideBackground) {
                        BorderStroke(1.dp, PlayerControlGlassBorder)
                      } else {
                        null
                      },
                  ) {
                    Image(
                      painter = rememberAnimatedVectorPainter(icon, paused == false),
                      modifier = Modifier
                        .fillMaxSize()
                        .padding(MaterialTheme.spacing.medium),
                      contentDescription = null,
                      colorFilter = ColorFilter.tint(LocalContentColor.current),
                    )
                  }

                  Surface(
                    modifier =
                      Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .clickable(
                          interactionSource = nextInteraction,
                          indication = ripple(),
                          enabled = viewModel.hasNext(),
                          onClick = {
                            resetControlsTimestamp = System.currentTimeMillis()
                            if (viewModel.hasNext()) {
                              nextPress++
                              viewModel.playNext()
                            }
                          },
                        )
                        .then(
                          if (hideBackground) {
                            Modifier.background(brush = buttonShadow, shape = CircleShape)
                          } else {
                            Modifier
                          },
                        ),
                    shape = CircleShape,
                    color =
                      if (!hideBackground) {
                        PlayerControlGlassFill
                      } else {
                        Color.Transparent
                      },
                    contentColor = controlColor,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    border =
                      if (!hideBackground) {
                        BorderStroke(1.dp, PlayerControlGlassBorder)
                      } else {
                        null
                      },
                  ) {
                    SkipEpisodeIcon(
                      forward = true,
                      pressTick = nextPress,
                      tint =
                        if (viewModel.hasNext()) {
                          controlColor
                        } else {
                          controlColor.copy(alpha = 0.38f)
                        },
                      contentDescription = stringResource(R.string.player_control_next),
                      modifier = Modifier
                        .fillMaxSize()
                        .padding(MaterialTheme.spacing.small),
                    )
                  }

                  CenterSeekButton(forward = true) {
                    resetControlsTimestamp = System.currentTimeMillis()
                    viewModel.seekBy(seekForwardSeconds)
                  }
                }
              } else {
                androidx.compose.foundation.layout.Row(
                  horizontalArrangement = Arrangement.spacedBy(24.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  CenterSeekButton(forward = false) {
                    resetControlsTimestamp = System.currentTimeMillis()
                    viewModel.seekBy(-seekBackwardSeconds)
                  }

                  Surface(
                    modifier =
                      Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .clickable(interaction, ripple(), onClick = {
                          resetControlsTimestamp = System.currentTimeMillis()
                          viewModel.pauseUnpause()
                        })
                        .then(
                          if (hideBackground) {
                            Modifier.background(brush = buttonShadow, shape = CircleShape)
                          } else {
                            Modifier
                          },
                        ),
                    shape = CircleShape,
                    color =
                      if (!hideBackground) {
                        PlayerControlGlassFill
                      } else {
                        Color.Transparent
                      },
                    contentColor = controlColor,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    border =
                      if (!hideBackground) {
                        BorderStroke(1.dp, PlayerControlGlassBorder)
                      } else {
                        null
                      },
                  ) {
                    Image(
                      painter = rememberAnimatedVectorPainter(icon, paused == false),
                      modifier = Modifier
                        .fillMaxSize()
                        .padding(MaterialTheme.spacing.medium),
                      contentDescription = null,
                      colorFilter = ColorFilter.tint(LocalContentColor.current),
                    )
                  }

                  CenterSeekButton(forward = true) {
                    resetControlsTimestamp = System.currentTimeMillis()
                    viewModel.seekBy(seekForwardSeconds)
                  }
                }
              }
            }
          }
        }

        AnimatedVisibility(
          visible = controlsShown && !areControlsLocked,
          enter =
            if (!reduceMotion) {
              slideInVertically(playerControlsEnterAnimationSpec()) { it } +
                fadeIn(playerControlsEnterAnimationSpec())
            } else {
              fadeIn(playerControlsEnterAnimationSpec())
            },
          exit =
            if (!reduceMotion) {
              slideOutVertically(playerControlsExitAnimationSpec()) { it } +
                fadeOut(playerControlsExitAnimationSpec())
            } else {
              fadeOut(playerControlsExitAnimationSpec())
            },
          modifier =
            Modifier
              .then(
                if (showSystemNavigationBar) {
                  val navBarPadding = WindowInsets.navigationBars.asPaddingValues()
                  Modifier.padding(
                    start = navBarPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                    end = navBarPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
                  )
                } else {
                  Modifier
                }
              )
              .constrainAs(seekbar) {
                // 竖屏与横屏一致：进度条贴屏幕最底（左右两端是已播/总时长），
                // 按钮簇压在它上方 —— 与参考版式相同，按钮不会跟进度条抢位置。
                bottom.linkTo(parent.bottom, spacing.small)
                start.linkTo(parent.start, spacing.large)
                end.linkTo(parent.end, spacing.large)
              },
        ) {
          val invertDuration by playerPreferences.invertDuration.collectAsState()
          val seekbarStyle by appearancePreferences.seekbarStyle.collectAsState()

          // ⚠️ 总时长**不可能**小于「已经播过的位置」：`.mts` / MPEG-TS 上 mpv 有时会把
          // 时长报成一个很小的值（播到 15 秒、总时长还写着 8 秒），进度条于是一开就顶到 100%。
          // 播放页的时长看守（`startDurationWatchdog`）会自动去探一个更靠谱的值，
          // 但探到之前不能让画面自相矛盾 —— 这里兜一层：只要位置真的跑出去了，
          // 就把总时长抬到「当前位置 + 1 秒」，让进度条至少不倒挂。
          val rawDuration = if (preciseDuration > 0) preciseDuration else duration?.toFloat() ?: 0f
          val safeDuration =
            when {
              rawDuration <= 0f -> 0f
              precisePosition > rawDuration + 1f -> precisePosition + 1f
              else -> rawDuration
            }

          // 拖动 / 横滑期间进度条跟「用户指的位置」，而不是跟 mpv 的读数：
          // 预览 seek 走关键帧定位，读数是关键帧位置（比目标早 0~一个 GOP），
          // 直接跟会让条子在相邻关键帧之间来回跳。详见 `PlayerViewModel.scrubTargetSec`。
          val scrubTarget by viewModel.scrubTargetSec.collectAsState()
          SeekbarWithTimers(
            position = scrubTarget?.toFloat() ?: precisePosition,
            duration = safeDuration,
            onValueChange = {
              // ⚠️ 暂停/恢复**必须交给 ViewModel 记账**（v179），这里不能再自己记
              // `wasPlayerAlreadyPaused` —— 那是 StateFlow 的异步快照，连续拖动两次时
              // 上一次的恢复还没落地就被读成「本来在暂停」，松手后不再恢复，
              // 表现就是「拖一下进度条视频就停住」。`beginSeekPause` 幂等，每帧调无副作用。
              viewModel.beginSeekPause()
              isSeeking = true
              resetControlsTimestamp = System.currentTimeMillis()
              // 首次移动立即预览；持续拖动只合并目标，停手 300ms 才补一次预览。
              // 松手再发最终位置，避免网络流在手指移动时反复回源。
              viewModel.scrubTo(it.toInt())
            },
            onValueChangeFinished = {
              isSeeking = false
              resetControlsTimestamp = System.currentTimeMillis()
              // 松手必须保证最终落点；若最后一次预览已经真正发给 mpv，则由
              // ViewModel 去重，否则立即补发。
              viewModel.commitScrubSeek()
              // 幂等恢复：只有「这次 seek 里我们自己打上的暂停」才撤销，
              // 用户自己按的暂停永远不动。三条手势路径重复进来也不会误恢复。
              viewModel.endSeekPause()
              viewModel.showControls()
            },
            timersInverted = Pair(false, invertDuration),
            durationTimerOnCLick = {
              resetControlsTimestamp = System.currentTimeMillis()
              playerPreferences.invertDuration.set(!invertDuration)
            },
            positionTimerOnClick = {},
            chapters = chapters.toImmutableList(),
            paused = paused ?: false,
            seekbarStyle = seekbarStyle,
            loopStart = abLoopA?.toFloat(),
            loopEnd = abLoopB?.toFloat(),
            // 缓存段按秒给：起点通常被 `cache-start` 推着往前走（回看缓冲被裁掉），
            // 终点 = 当前能秒拖到的位置。拖动时不清零 —— 缓存是播放器侧的事实，
            // 不跟着手指走；播放头由上面的 position 单独负责。
            cachedRange = cachedWindow?.let { it.startSec..it.endSec },
          )
        }

        // ── 横屏：底部系统手势热区拦截条 ──
        // 进度条贴底、触摸区高（48dp），从导航条起步的上滑很容易先擦进拖动判定，
        // 「想回主屏却把进度条拖走了」。控件显示期间在这条热区上放一个全消费
        // 拦截层：起步就吃掉指针事件，进不了 seekbar；返回主屏的系统手势照常
        // （手势条本体归 SystemUI 处理，app 内消费不拦它）。控件隐藏时不创建，
        // 底部边缘手势不受影响。声明在 seekbar 之后 = 画在其上层，起步即拦截。
        if (!isPortrait && controlsShown && !areControlsLocked) {
          val density = LocalDensity.current
          // Compose foundation 这版没有 mandatorySystemGestureInsets 扩展属性，
          // 直接从 View 体系的 root insets 拿（沉浸模式下仍有手势条热区读数）。
          val gestureBottomPx =
            androidx.core.view.ViewCompat
              .getRootWindowInsets(LocalView.current)
              ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.mandatorySystemGestures())
              ?.bottom ?: 0
          val guardHeightDp =
            gestureBottomPx
              .takeIf { it > 0 }
              ?.let { with(density) { it.toDp() } }
              ?: 24.dp
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(guardHeightDp)
                .pointerInput(Unit) {
                  awaitEachGesture {
                    while (true) {
                      val event = awaitPointerEvent()
                      event.changes.forEach { it.consume() }
                      if (event.changes.none { it.pressed }) break
                    }
                  }
                }
                .constrainAs(bottomGestureGuard) {
                  bottom.linkTo(parent.bottom)
                  start.linkTo(parent.start)
                  end.linkTo(parent.end)
                },
          )
        }

        AnimatedVisibility(
          visible = controlsShown && !areControlsLocked,
          enter =
            if (!reduceMotion) {
              slideInHorizontally(playerControlsEnterAnimationSpec()) { -it } +
                fadeIn(playerControlsEnterAnimationSpec())
            } else {
              fadeIn(playerControlsEnterAnimationSpec())
            },
          exit =
            if (!reduceMotion) {
              slideOutHorizontally(playerControlsExitAnimationSpec()) { -it } +
                fadeOut(playerControlsExitAnimationSpec())
            } else {
              fadeOut(playerControlsExitAnimationSpec())
            },
          modifier =
            Modifier
              .then(
                if (showSystemStatusBar) {
                  Modifier.windowInsetsPadding(WindowInsets.statusBars)
                } else {
                  Modifier
                }
              )
              .then(
                if (showSystemNavigationBar) {
                  val navBarPadding = WindowInsets.navigationBars.asPaddingValues()
                  Modifier.padding(
                    start = navBarPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                    end = navBarPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
                  )
                } else {
                  Modifier
                }
              )
              .constrainAs(topLeftControls) {
                top.linkTo(parent.top, if (isPortrait) spacing.extraLarge else spacing.small)
                start.linkTo(parent.start, spacing.large)
                if (isPortrait) {
                  width = Dimension.fillToConstraints
                  end.linkTo(parent.end, spacing.large)
                } else {
                  width = Dimension.fillToConstraints
                  end.linkTo(topRightControls.start, spacing.extraSmall)
                }
              },
        ) {
          if (isPortrait) {
            // 竖屏顶栏只有「返回 + 快捷开关」两段：标题挪到进度条上方单独一行（见下方 portraitBottomTitle），
            // 这样顶栏不会因为标题和 5 个开关抢宽度而把标题压成省略号。
            TopPlayerControlsPortrait(
              hideBackground = hideBackground,
              onBackPress = onBackPress,
              // 顶栏右侧挂快捷开关（解码器 / 音轨 / 字幕 / 收藏 / 更多），
              // 复用横屏那一行的渲染，只是缩到 40dp 适配竖屏顶栏高度
              trailing = {
                if (portraitTopButtons.isNotEmpty()) {
                  TopRightPlayerControlsLandscape(
                    buttons = portraitTopButtons,
                    chapters = chapters,
                    currentChapter = currentChapter,
                    isSpeedNonOne = isSpeedNonOne,
                    currentZoom = currentZoom,
                    aspect = aspect,
                    mediaTitle = mediaTitle,
                    hideBackground = hideBackground,
                    decoder = decoder,
                    playbackSpeed = playbackSpeed ?: 1f,
                    onBackPress = onBackPress,
                    onOpenSheet = onOpenSheet,
                    onOpenPanel = onOpenPanel,
                    viewModel = viewModel,
                    activity = activity,
                    isPortrait = true,
                    buttonSize = 40.dp,
                    onDislikeRemarkRequest = onDislikeRemarkRequest,
                  )
                }
              },
            )
          } else {
            TopLeftPlayerControlsLandscape(
              mediaTitle = mediaTitle,
              hideBackground = hideBackground,
              onBackPress = onBackPress,
              onOpenSheet = onOpenSheet,
              viewModel = viewModel,
            )
          }
        }

        AnimatedVisibility(
          visible = controlsShown && !areControlsLocked && !isPortrait,
          enter =
            if (!reduceMotion) {
              slideInHorizontally(playerControlsEnterAnimationSpec()) { it } +
                fadeIn(playerControlsEnterAnimationSpec())
            } else {
              fadeIn(playerControlsEnterAnimationSpec())
            },
          exit =
            if (!reduceMotion) {
              slideOutHorizontally(playerControlsExitAnimationSpec()) { it } +
                fadeOut(playerControlsExitAnimationSpec())
            } else {
              fadeOut(playerControlsExitAnimationSpec())
            },
          modifier =
            Modifier
              .then(
                if (showSystemStatusBar) {
                  Modifier.windowInsetsPadding(WindowInsets.statusBars)
                } else {
                  Modifier
                }
              )
              .then(
                if (showSystemNavigationBar) {
                  val navBarPadding = WindowInsets.navigationBars.asPaddingValues()
                  Modifier.padding(
                    start = navBarPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                    end = navBarPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
                  )
                } else {
                  Modifier
                }
              )
              .constrainAs(topRightControls) {
                top.linkTo(parent.top, spacing.small)
                end.linkTo(parent.end, spacing.large)
              },
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
          ) {
            // 横屏：HDR 片源胶囊与右上按钮簇同一行、排在其左侧，随控件一起显隐，
            // 不可点击、不拦手势。
            if (hdrFormat.badgeLabel != null) {
              HDRFormatBadge(format = hdrFormat)
            }
            TopRightPlayerControlsLandscape(
              buttons = topRightButtons,
              chapters = chapters,
              currentChapter = currentChapter,
              isSpeedNonOne = isSpeedNonOne,
              currentZoom = currentZoom,
              aspect = aspect,
              mediaTitle = mediaTitle,
              hideBackground = hideBackground,
              decoder = decoder,
              playbackSpeed = playbackSpeed ?: 1f,
              onBackPress = onBackPress,
              onOpenSheet = onOpenSheet,
              onOpenPanel = onOpenPanel,
              viewModel = viewModel,
              activity = activity,
              onDislikeRemarkRequest = onDislikeRemarkRequest,
            )
          }
        }

        // 系统时钟 / 电量：**按朝向锚到按钮簇上方**、右对齐。
        // 为什么是这个位置：
        // - 进度条那一行在竖屏是媒体标题（占满宽）、在横屏是含翻转按钮的右下簇，
        //   早前硬锚 `seekbar.top` 就会和它们重叠。
        // - 按钮簇**上方**那一带两种朝向都是留白，且属于「控件区」而不是画面主体 ——
        //   白字 + 阴影都成立，且不会被字幕区抢走。
        // 两个开关都关时**整块不创建**（不进 composition），避免无谓的重排。
        // 三个「状态项」任一可见就创建这一块。网速还要看读数是否存在 —— 本地文件上
        // 采样器给 null，此时就算开关开着也不该为它创建一条空行。
        if (showPlayerClock || showPlayerBattery || (showPlayerNetSpeed && netSpeedBytesPerSec != null)) {
          AnimatedVisibility(
            visible = controlsShown && !areControlsLocked,
            enter = fadeIn(playerControlsEnterAnimationSpec()),
            exit = fadeOut(playerControlsExitAnimationSpec()),
            modifier =
              Modifier
                .then(
                  if (showSystemNavigationBar) {
                    val navBarPadding = WindowInsets.navigationBars.asPaddingValues()
                    Modifier.padding(
                      end = navBarPadding.calculateRightPadding(LocalLayoutDirection.current)
                    )
                  } else {
                    Modifier
                  }
                )
                .constrainAs(statusIndicators) {
                  // ⚠️ 竖屏锚 bottomLeftControls（按钮簇）、横屏锚 bottomRightControls
                  //   （含翻转按钮）。两者都是「该朝向真正贴着进度条的那一簇」，
                  //   所以锚它们的上沿才能保证状态栏落在控件区内的留白里。
                  if (isPortrait) {
                    bottom.linkTo(bottomLeftControls.top, spacing.small)
                  } else {
                    bottom.linkTo(bottomRightControls.top, spacing.small)
                  }
                  end.linkTo(parent.end, spacing.large)
                },
          ) {
            PlayerStatusIndicators(
              showClock = showPlayerClock,
              showBattery = showPlayerBattery,
              showNetSpeed = showPlayerNetSpeed,
              netSpeedBytesPerSec = netSpeedBytesPerSec,
            )
          }
        }

        if (isPortrait) {
          // ── 竖屏底部：标题（进度条上方，占满整行） ──
          AnimatedVisibility(
            visible = controlsShown && !areControlsLocked,
            enter =
              if (!reduceMotion) {
                slideInVertically(playerControlsEnterAnimationSpec()) { it } +
                  fadeIn(playerControlsEnterAnimationSpec())
              } else {
                fadeIn(playerControlsEnterAnimationSpec())
              },
            exit =
              if (!reduceMotion) {
                slideOutVertically(playerControlsExitAnimationSpec()) { it } +
                  fadeOut(playerControlsExitAnimationSpec())
              } else {
                fadeOut(playerControlsExitAnimationSpec())
              },
            modifier =
              Modifier
                .then(
                  if (showSystemNavigationBar) {
                    val navBarPadding = WindowInsets.navigationBars.asPaddingValues()
                    Modifier.padding(
                      start = navBarPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                      end = navBarPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
                    )
                  } else {
                    Modifier
                  }
                )
                .constrainAs(portraitBottomTitle) {
                  bottom.linkTo(seekbar.top, spacing.smaller)
                  start.linkTo(parent.start, spacing.large)
                  end.linkTo(parent.end, spacing.large)
                },
          ) {
            PortraitBottomTitle(
              mediaTitle = mediaTitle,
              playlistInfo = viewModel.getPlaylistInfo(),
              hideBackground = hideBackground,
              // 竖屏：HDR 片源胶囊贴在标题右侧同一行（SDR / UNKNOWN 不占位）
              hdrFormat = hdrFormat,
              // 有播放队列时点标题打开队列（与横屏顶栏那枚标题胶囊行为一致）
              clickable = playlistMode && viewModel.hasPlaylistSupport(),
              onClick = {
                resetControlsTimestamp = System.currentTimeMillis()
                onOpenSheet(Sheets.Playlist)
              },
            )
          }

          // ── 竖屏底部按钮条：原来的左右两簇合并成一条连续按钮条，整体居中 ──
          AnimatedVisibility(
            visible = controlsShown && !areControlsLocked && !areSlidersShown,
            enter =
              if (!reduceMotion) {
                slideInVertically(playerControlsEnterAnimationSpec()) { it } +
                  fadeIn(playerControlsEnterAnimationSpec())
              } else {
                fadeIn(playerControlsEnterAnimationSpec())
              },
            exit =
              if (!reduceMotion) {
                slideOutVertically(playerControlsExitAnimationSpec()) { it } +
                  fadeOut(playerControlsExitAnimationSpec())
              } else {
                fadeOut(playerControlsExitAnimationSpec())
              },
            modifier =
              Modifier
                .then(
                  if (showSystemNavigationBar) {
                    val navBarPadding = WindowInsets.navigationBars.asPaddingValues()
                    Modifier.padding(
                      start = navBarPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                      end = navBarPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
                    )
                  } else {
                    Modifier
                  }
                )
                .constrainAs(bottomLeftControls) {
                  bottom.linkTo(portraitBottomTitle.top, spacing.smaller)
                  start.linkTo(parent.start, spacing.medium)
                  end.linkTo(parent.end, spacing.medium)
                  width = Dimension.fillToConstraints
                },
          ) {
            CenteredBottomPlayerControlsPortrait(
              buttons = portraitBottomButtons,
              buttonSize = 42.dp,
              chapters = chapters,
              currentChapter = currentChapter,
              isSpeedNonOne = isSpeedNonOne,
              currentZoom = currentZoom,
              aspect = aspect,
              mediaTitle = mediaTitle,
              hideBackground = hideBackground,
              decoder = decoder,
              playbackSpeed = playbackSpeed ?: 1f,
              onBackPress = onBackPress,
              onOpenSheet = onOpenSheet,
              onOpenPanel = onOpenPanel,
              viewModel = viewModel,
              activity = activity,
              onDislikeRemarkRequest = onDislikeRemarkRequest,
            )
          }
        } else {
          AnimatedVisibility(
            visible = controlsShown && !areControlsLocked && !areSlidersShown,
            enter =
              if (!reduceMotion) {
                slideInHorizontally(playerControlsEnterAnimationSpec()) { it } +
                  fadeIn(playerControlsEnterAnimationSpec())
              } else {
                fadeIn(playerControlsEnterAnimationSpec())
              },
            exit =
              if (!reduceMotion) {
                slideOutHorizontally(playerControlsExitAnimationSpec()) { it } +
                  fadeOut(playerControlsExitAnimationSpec())
              } else {
                fadeOut(playerControlsExitAnimationSpec())
              },
            modifier =
              Modifier
                .then(
                  if (showSystemNavigationBar) {
                    val navBarPadding = WindowInsets.navigationBars.asPaddingValues()
                    Modifier.padding(
                      start = navBarPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                      end = navBarPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
                    )
                  } else {
                    Modifier
                  }
                )
                .constrainAs(bottomRightControls) {
                  // 横屏保持原有分区：右簇压在进度条之上、贴屏幕右缘（宽度随内容，不拉满）
                  bottom.linkTo(seekbar.top, spacing.medium)
                  end.linkTo(parent.end, spacing.large)
                },
          ) {
            BottomRightPlayerControlsLandscape(
              buttons = bottomRightButtons,
              chapters = chapters,
              currentChapter = currentChapter,
              isSpeedNonOne = isSpeedNonOne,
              currentZoom = currentZoom,
              aspect = aspect,
              mediaTitle = mediaTitle,
              hideBackground = hideBackground,
              decoder = decoder,
              playbackSpeed = playbackSpeed ?: 1f,
              onBackPress = onBackPress,
              onOpenSheet = onOpenSheet,
              onOpenPanel = onOpenPanel,
              viewModel = viewModel,
              activity = activity,
              onDislikeRemarkRequest = onDislikeRemarkRequest,
            )
          }

          AnimatedVisibility(
            visible = controlsShown && !areControlsLocked && !areSlidersShown,
            enter =
              if (!reduceMotion) {
                slideInHorizontally(playerControlsEnterAnimationSpec()) { -it } +
                  fadeIn(playerControlsEnterAnimationSpec())
              } else {
                fadeIn(playerControlsEnterAnimationSpec())
              },
            exit =
              if (!reduceMotion) {
                slideOutHorizontally(playerControlsExitAnimationSpec()) { -it } +
                  fadeOut(playerControlsExitAnimationSpec())
              } else {
                fadeOut(playerControlsExitAnimationSpec())
              },
            modifier =
              Modifier
                .then(
                  if (showSystemNavigationBar) {
                    val navBarPadding = WindowInsets.navigationBars.asPaddingValues()
                    Modifier.padding(
                      start = navBarPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                      end = navBarPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
                    )
                  } else {
                    Modifier
                  }
                )
              .constrainAs(bottomLeftControls) {
                // 横屏保持原有分区：左簇压在进度条之上，但**左缘右移**，
                // 给左下角常驻的「上一条/下一条」悬浮件（start=14dp，宽约 84dp）
                // 让出空间 —— 否则两者会叠在左下角。右簇不变，宽度吃满到它的左侧。
                bottom.linkTo(seekbar.top, spacing.medium)
                start.linkTo(parent.start, 96.dp)
                width = Dimension.fillToConstraints
                end.linkTo(bottomRightControls.start, spacing.medium)
              },
          ) {
            BottomLeftPlayerControlsLandscape(
              buttons = bottomLeftButtons,
              chapters = chapters,
              currentChapter = currentChapter,
              isSpeedNonOne = isSpeedNonOne,
              currentZoom = currentZoom,
              aspect = aspect,
              mediaTitle = mediaTitle,
              hideBackground = hideBackground,
              decoder = decoder,
              playbackSpeed = playbackSpeed ?: 1f,
              onBackPress = onBackPress,
              onOpenSheet = onOpenSheet,
              onOpenPanel = onOpenPanel,
              viewModel = viewModel,
              activity = activity,
              onDislikeRemarkRequest = onDislikeRemarkRequest,
            )
          }
        }

      }

      // ── 手势滑块浮层（音量 / 亮度）──
      // ⚠️ 必须留在 ConstraintLayout **之外**，作为它的兄弟：
      //    · Compose 的绘制顺序 = 组合顺序（constraintlayout-compose 的 `performLayout`
      //      按 measurables 顺序逐个 place，也不响应 `Modifier.zIndex`）；
      //    · 中央控件那一排（上一集 / 播放 / 下一集 / 快退 / 快进）居中、连播模式下接近屏宽，
      //      竖屏下与贴边的滑块横向重叠 ⇒ 滑块若先组合就会被压住。
      //    放进控件层内部（哪怕挪到最后）实测不显示，别再试。
      // ⚠️ 宿主必须是**层叠容器**：调用方 `PlayerActivity` 用 `Box` 承载本函数，
      //    这里的 `Box(fillMaxSize)` 直接铺在它上面；若将来被放进 Column，浮层会另起一行。
      val sliderEdgePadding = if (isPortrait) spacing.large else spacing.extraLarge
      // 原约束为 top=32dp / bottom=48dp 的双锚居中 ⇒ 居中后再上移 (48-32)/2 = 8dp 才等价
      val sliderVerticalNudge = -(spacing.extraLarge - spacing.larger) / 2f
      Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
          isBrightnessSliderShown,
          enter =
            if (!reduceMotion) {
              slideInHorizontally(playerControlsEnterAnimationSpec()) {
                if (swapVolumeAndBrightness) -it else it
              } + fadeIn(playerControlsEnterAnimationSpec())
            } else {
              fadeIn(playerControlsEnterAnimationSpec())
            },
          exit =
            if (!reduceMotion) {
              slideOutHorizontally(playerControlsExitAnimationSpec()) {
                if (swapVolumeAndBrightness) -it else it
              } + fadeOut(playerControlsExitAnimationSpec())
            } else {
              fadeOut(playerControlsExitAnimationSpec())
            },
          modifier =
            Modifier
              .align(if (swapVolumeAndBrightness) Alignment.CenterStart else Alignment.CenterEnd)
              .offset(y = sliderVerticalNudge)
              .padding(
                start = if (swapVolumeAndBrightness) sliderEdgePadding else 0.dp,
                end = if (swapVolumeAndBrightness) 0.dp else sliderEdgePadding,
              ),
        ) { BrightnessSlider(brightness, 0f..1f) }

        AnimatedVisibility(
          isVolumeSliderShown,
          enter =
            if (!reduceMotion) {
              slideInHorizontally(playerControlsEnterAnimationSpec()) {
                if (swapVolumeAndBrightness) it else -it
              } + fadeIn(playerControlsEnterAnimationSpec())
            } else {
              fadeIn(playerControlsEnterAnimationSpec())
            },
          exit =
            if (!reduceMotion) {
              slideOutHorizontally(playerControlsExitAnimationSpec()) {
                if (swapVolumeAndBrightness) it else -it
              } + fadeOut(playerControlsExitAnimationSpec())
            } else {
              fadeOut(playerControlsExitAnimationSpec())
            },
          modifier =
            Modifier
              .align(if (swapVolumeAndBrightness) Alignment.CenterEnd else Alignment.CenterStart)
              .offset(y = sliderVerticalNudge)
              .padding(
                start = if (swapVolumeAndBrightness) 0.dp else sliderEdgePadding,
                end = if (swapVolumeAndBrightness) sliderEdgePadding else 0.dp,
              ),
        ) {
          val boostCap by audioPreferences.volumeBoostCap.collectAsState()
          val displayVolumeAsPercentage by playerPreferences.displayVolumeAsPercentage.collectAsState()

          // Show if boost is allowed (boostCap > 0) OR if we are currently boosted (> 100)
          val currentBoost = (mpvVolume ?: 100) - 100
          val showBoost = boostCap > 0 || currentBoost > 0
          val effBoostCap = maxOf(boostCap, currentBoost)

          VolumeSlider(
            volume,
            mpvVolume = mpvVolume ?: 100,
            range = 0..viewModel.maxVolume,
            boostRange = if (showBoost) 0..effBoostCap else null,
            displayAsPercentage = displayVolumeAsPercentage,
          )
        }
      }

      // ── 首次进入播放器的手势引导 ──
      // 触发条件三条：第一帧已上屏、从没看过、用户没把对应手势关掉。
      // 等首帧是为了不把遮罩盖在「正在加载」的黑屏上 —— 文案读完了画面还没出来，
      // 引导就变成了纯粹的干扰。
      val holdSpeedForHint by playerPreferences.holdForMultipleSpeed.collectAsState()
      val brightnessHintOn by playerPreferences.brightnessGesture.collectAsState()
      val volumeHintOn by playerPreferences.volumeGesture.collectAsState()
      var coachMarkVisible by remember { mutableStateOf(false) }
      LaunchedEffect(firstFrameRendered) {
        if (!firstFrameRendered) return@LaunchedEffect
        if (playerPreferences.hasSeenGestureCoachMark.get()) return@LaunchedEffect
        delay(600)
        coachMarkVisible = true
      }

      PlayerGestureCoachMarkHost(
        visible = coachMarkVisible,
        seekBackwardSeconds = seekBackwardSeconds,
        seekForwardSeconds = seekForwardSeconds,
        holdSpeed = holdSpeedForHint,
        showVerticalSwipeHint = brightnessHintOn || volumeHintOn,
        onDismiss = { acknowledged ->
          coachMarkVisible = false
          if (acknowledged) {
            // 点「知道了」= 真的看过了，此后不再出现
            playerPreferences.hasSeenGestureCoachMark.set(true)
          } else {
            // 点空白 = 只是跳过本次，**不记账**，下次进入播放器还会出现。
            // 这是为了兜住「等加载时无意识连点」：旧实现把它当成已看过，
            // 一次手滑就永久失去引导。
            // 但也不能无限骚扰 —— 跳过累计到上限，同样视为「不想看」。
            val skips = playerPreferences.gestureCoachMarkSkipCount.get() + 1
            playerPreferences.gestureCoachMarkSkipCount.set(skips)
            if (skips >= PlayerPreferences.GESTURE_COACH_MARK_SKIP_LIMIT) {
              playerPreferences.hasSeenGestureCoachMark.set(true)
            }
          }
        },
      )
    }

    // 内核切换要交给承载页（mpv 播放页 PlayerActivity）来做。
    // 这里先取一次 Activity：下面传给面板的 lambda 不是 @Composable 上下文，
    // 不能在里面调 LocalActivity.current。
    val hostActivity = LocalActivity.current
    val subtitleScope = rememberCoroutineScope()

    val sheetShown by viewModel.sheetShown.collectAsState()
    val subtitles by viewModel.subtitleTracks.collectAsState(persistentListOf())
    val audioTracks by viewModel.audioTracks.collectAsState(persistentListOf())
    val speedPresets by playerPreferences.speedPresets.collectAsState()

    PlayerSheets(
      viewModel = viewModel,
      sheetShown = sheetShown,
      subtitles = subtitles.toImmutableList(),
      onAddSubtitle = { uri ->
        subtitleScope.launch {
          viewModel.loadSubtitle(uri, select = true, silent = false)
        }
      },
      onToggleSubtitle = { id ->
        viewModel.toggleSubtitle(id)
        // 记住这条字幕轨（只在选中那一刻记；取消选中不写盘，
        // 否则「这集不想看字幕」会把上一集的记忆也抹掉）
        if (viewModel.isSubtitleSelected(id)) {
          subtitles.toImmutableList().find { it.id == id }?.let {
            PlaybackMemory.saveSubtitleTrack(playerPreferences, viewModel.seriesKey, it)
          }
        }
      },
      isSubtitleSelected = viewModel::isSubtitleSelected,
      // 组合在主线程，读 native 属性是安全的（和 isSubtitleSelected 同一条路径）
      isSecondarySubtitleSelected = { id ->
        id > 0 && viewModel.getSecondarySubtitleId() == id
      },
      onRemoveSubtitle = viewModel::removeSubtitle,
      audioTracks = audioTracks.toImmutableList(),
      onAddAudio = viewModel::addAudio,
      onSelectAudio = {
        if (PlayerLib.getPropertyInt("aid") == it.id) {
          PlayerLib.setPropertyBoolean("aid", false)
        } else {
          PlayerLib.setPropertyInt("aid", it.id)
          // 记住这条音轨（指纹匹配），下一集相同音轨自动选中；开关关闭时内部直接忽略
          PlaybackMemory.saveAudioTrack(playerPreferences, viewModel.seriesKey, it)
        }
      },
      chapter = chapters.getOrNull(currentChapter ?: 0),
      chapters = chapters.toImmutableList(),
      onSeekToChapter = {
        PlayerLib.setPropertyInt("chapter", it)
        viewModel.unpause()
      },
      decoder = decoder,
      // 面板里选了 HW+ 也必须同步切 vo，否则零拷贝静默失效（见 DecoderSwitcher）
      onUpdateDecoder = {
        app.marlboroadvance.mpvex.ui.player.DecoderSwitcher.apply(it, decoderPreferences)
      },
      speed = playbackSpeed ?: playerPreferences.defaultSpeed.get(),
      onSpeedChange = {
        PlayerLib.setPropertyFloat("speed", it.toFixed(2))
        // 记住这个倍速，同剧下一集沿用；开关关闭时内部直接忽略
        PlaybackMemory.saveSpeed(playerPreferences, viewModel.seriesKey, it.toFixed(2))
        // b4 global speed memory: cross-episode, cross-restart. Ignored internally when off.
        if (playerPreferences.rememberGlobalSpeed.get()) {
          playerPreferences.lastPlaybackSpeed.set(it.toFixed(2))
        }
      },
      onMakeDefaultSpeed = { playerPreferences.defaultSpeed.set(it.toFixed(2)) },
      onAddSpeedPreset = { playerPreferences.speedPresets += it.toFixed(2).toString() },
      onRemoveSpeedPreset = { playerPreferences.speedPresets -= it.toFixed(2).toString() },
      onResetSpeedPresets = playerPreferences.speedPresets::delete,
      speedPresets = speedPresets.map { it.toFloat() }.sorted(),
      onResetDefaultSpeed = {
        PlayerLib.setPropertyFloat("speed", playerPreferences.defaultSpeed.deleteAndGet().toFixed(2))
      },
      onOpenPanel = onOpenPanel,
      onShowSheet = onOpenSheet,
      onSwitchToGsy = { (hostActivity as? PlayerActivity)?.switchToGsyPlayer() },
      onDismissRequest = { onOpenSheet(Sheets.None) },
    )

    val panel by viewModel.panelShown.collectAsState()
    PlayerPanels(
      panelShown = panel,
      onDismissRequest = { onOpenPanel(Panels.None) },
    )
  }
}
