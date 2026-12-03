package app.marlboroadvance.mpvex.ui.player.controls.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.marlboroadvance.mpvex.ui.player.CacheRange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import app.marlboroadvance.mpvex.ui.player.controls.LocalPlayerButtonsClickEvent
import app.marlboroadvance.mpvex.ui.theme.spacing
import app.marlboroadvance.mpvex.preferences.SeekbarStyle
import dev.vivvvek.seeker.Segment
import `is`.xyz.mpv.Utils
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 进度条上「已缓存区间」的颜色。
 *
 * ## 为什么是青色，而不是主题色 / 绿色 / 红色
 *
 * 整条进度条在播放器里**永远压在视频和深色渐变上**（不吃主题色，见
 * `ui.theme.controlColor` 那条约定），所以这个颜色必须是「在任意片源上都读得出来」的
 * 自发光色，不能跟着 `colorScheme` 变：
 * - **不能是主题色**：未播段是主题色 30% 透明度、已播段是纯主题色，缓存再借用同一色系
 *   就只能靠明度区分，在亮画面上必糊；
 * - **不能用 A-B 循环的琥珀色**（`0xFFFFB300`）：那是「循环区间」的语义，撞色会让人
 *   以为这一段在循环；
 * - **不用纯绿**：绿色在中文语境里是「跌」，且在草地/森林场景里几乎隐形。
 *
 * 青色（cyan）与主题色（多为紫/蓝）、琥珀色在**色相**上就分得开，且亮度高，
 * 压在深色底与亮画面上都清楚。
 * ⚠️ **不加透明度**（v4015 从 75% 改成纯色）：75% 的青色压在视频亮部时会被
 * 底色拉灰，用户反馈「看不到缓存那部分」；纯色 + 提亮后的青绿（teal-400）
 * 在深浅两种片源上都跳得出来。层级靠**色相**而非透明度区分。
 */
@Composable
private fun playerCacheColor(): Color = Color(0xFF2DD4BF)

/**
 * 调用方不关心缓存区间时的默认值（空流）。
 *
 * 用 `MutableStateFlow` 而不是 `flowOf(...)`：参数类型要求 `StateFlow`（进度条要读
 * `.value` 语义、也要能被 collect），`flowOf` 只给 `Flow`。这个实例是私有的常量，
 * 没有任何写入口 —— 不会有人误改到别的进度条上去。
 */
private val NO_CACHED_RANGES: StateFlow<List<CacheRange>> =
  MutableStateFlow(emptyList<CacheRange>())

/**
 * 把「已缓存区间」映射成像素段并逐段回调，只在 [fromPx]..[toPx] 范围内绘制。
 *
 * 抽成公共函数是因为波浪条与 Standard/Thick 两条绘制路径都自绘 Canvas，
 * 但**区间→像素**的换算与裁剪规则必须完全一致，否则同一段缓存在两种样式下
 * 会画出不同长度。
 *
 * @param fromPx 起始裁剪位置（一般传「已播进度」的像素，缓存不进已播区）
 * @param toPx 终止裁剪位置（一般是整条宽度）
 */
private inline fun drawCacheRanges(
  ranges: List<CacheRange>,
  duration: Float,
  width: Float,
  color: Color,
  fromPx: Float,
  toPx: Float,
  draw: (startX: Float, endX: Float) -> Unit,
) {
  if (ranges.isEmpty() || duration <= 0f || width <= 0f || toPx <= fromPx) return
  for (r in ranges) {
    val startPx = (r.start / duration * width).coerceIn(fromPx, toPx)
    val endPx = (r.end / duration * width).coerceIn(fromPx, toPx)
    // 小于 2px 的段画出来只是一粒噪点，直接跳过
    if (endPx - startPx < 2f) continue
    draw(startPx, endPx)
  }
}

/**
 * 进度条（左右各一个计时器）。
 *
 * ## 关于「拖动时显示预览图」（已移除，别再实现回来）
 *
 * 曾经这里有个浮在进度条上方的画面预览（清单 #17），已按用户判断删掉：
 * **拖进度条时播放器画面本来就在跟着变**，预览图是重复信息；
 * 更麻烦的是出图要跟播放抢 mpv 句柄（seek + 落盘 + 解码三段延迟），
 * 反而让拖动不跟手。删掉后行为更简单，拖动只剩左右两个时间数字。
 *
 * 顺带记下当时踩过的两个坑，将来真要做的话别再踩：
 * - 预览图**绝不能**作为 `Column` 的子项 —— 它一出现就把进度条整体下顶、
 *   一消失又拉回来（用户反馈「把标题撑上去又拉下来」）。要浮层就得用 `Box` 叠放+ `offset`。
 * - mpv 是**进程级单例**，任何后台出图都得 seek 主播放器，会让画面跳一下。
 */
@Composable
fun SeekbarWithTimers(
  position: Float,
  duration: Float,
  onValueChange: (Float) -> Unit,
  onValueChangeFinished: () -> Unit,
  timersInverted: Pair<Boolean, Boolean>,
  positionTimerOnClick: () -> Unit,
  durationTimerOnCLick: () -> Unit,
  chapters: ImmutableList<Segment>,
  paused: Boolean,
  seekbarStyle: SeekbarStyle = SeekbarStyle.Wavy,
  loopStart: Float? = null,
  loopEnd: Float? = null,
  /**
   * 「已缓存」的时间区间（秒），画成进度条上的第二种颜色。
   *
   * 空列表 = 不画（本地文件 / 非 mpv 内核 / 还没建立起可寻址区间）。
   * 数据由 `PlayerViewModel.cachedRanges` 一秒一拍下发，只用于**显示**，
   * 不参与任何跳转或缓冲判断 —— 进度条不能因为「这里缓存了」就改变 seek 行为。
   */
  cachedRanges: StateFlow<List<CacheRange>> = NO_CACHED_RANGES,
  modifier: Modifier = Modifier,
) {
  SeekbarRow(
    position = position,
    duration = duration,
    onValueChange = onValueChange,
    onValueChangeFinished = onValueChangeFinished,
    timersInverted = timersInverted,
    positionTimerOnClick = positionTimerOnClick,
    durationTimerOnCLick = durationTimerOnCLick,
    chapters = chapters,
    paused = paused,
    seekbarStyle = seekbarStyle,
    loopStart = loopStart,
    loopEnd = loopEnd,
    cachedRanges = cachedRanges,
    modifier = modifier,
  )
}

/**
 * 进度条本体。外面套两个计时器，拖动逻辑全在这里。
 *
 * 曾经它上方还挂过一个预览图组件，导致 [SeekbarWithTimers] 要分两条布局；
 * 预览图移除后这个拆分也没了，[SeekbarWithTimers] 现在就是它外面加两个计时器。
 */
@Composable
private fun SeekbarRow(
  position: Float,
  duration: Float,
  onValueChange: (Float) -> Unit,
  onValueChangeFinished: () -> Unit,
  timersInverted: Pair<Boolean, Boolean>,
  positionTimerOnClick: () -> Unit,
  durationTimerOnCLick: () -> Unit,
  chapters: ImmutableList<Segment>,
  paused: Boolean,
  seekbarStyle: SeekbarStyle,
  loopStart: Float?,
  loopEnd: Float?,
  cachedRanges: StateFlow<List<CacheRange>>,
  modifier: Modifier = Modifier,
) {
  val clickEvent = LocalPlayerButtonsClickEvent.current
  var isUserInteracting by remember { mutableStateOf(false) }
  var userPosition by remember { mutableFloatStateOf(position) }

  // Animated position for smooth transitions
  val animatedPosition = remember { Animatable(position) }
  val scope = rememberCoroutineScope()

  // Only animate position updates when user is not interacting
  LaunchedEffect(position, isUserInteracting) {
    if (!isUserInteracting && position != animatedPosition.value) {
      scope.launch {
        animatedPosition.animateTo(
          targetValue = position,
          animationSpec =
            tween(
              durationMillis = 200,
              easing = LinearEasing,
            ),
        )
      }
    }
  }

  /**
   * 「最新」的总时长。
   *
   * ⚠️ `Modifier.pointerInput(key)` 的 block **只在 key 变化时重启**，而 `duration`
   * 是每次重组都会变的新参数 —— 闭包抓到的永远是第一次组合那一刻的值。
   * 换集（时长变了）、时长看守探回真值（`.mts` 先报 0/偏小）、
   * `safeDuration` 因位置越界被抬高，任何一种都会让那个旧值变成错的，
   * 表现就是「点 30% 跳到 80%」。所以手势里必须读这个 State，不能读参数本身。
   */
  val liveDuration by rememberUpdatedState(duration)

  Row(
    modifier = modifier.height(48.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
  ) {
    VideoTimer(
      value = if (isUserInteracting) userPosition else position,
      timersInverted.first,
      onClick = {
        clickEvent()
        positionTimerOnClick()
      },
      modifier = Modifier.width(92.dp),
    )

    // 触摸区域就是这整条 48dp。原来这里套了 `padding(vertical = 8.dp)`，
    // 把里面的「64dp 大触摸区」压成 32dp —— 那条注释从写下那天起就是假的。
    Box(
      modifier = Modifier.weight(1f).fillMaxHeight(),
      contentAlignment = Alignment.Center,
    ) {
      // 触摸接管层：**只有波浪样式需要它**（SquigglySeekbar 是自己画的，不处理手势）。
      // Standard / Thick 用的是真的 `Slider`，它自己就能点、能拖；再叠一层必然打架。
      if (seekbarStyle == SeekbarStyle.Wavy) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(48.dp)
              .pointerInput(Unit) {
                awaitEachGesture {
                  val down = awaitFirstDown(requireUnconsumed = false)
                  val width = size.width.toFloat()
                  // ⚠️ 必须读「最新」时长。block 只在 key 变化时重启，闭包直接抓
                  // `duration` 会拿到第一次组合时的旧值 —— 换集 / 时长看守纠正之后
                  // 那个值就错了，点 30% 会算成 80%（旧时长 ÷ 新时长 的放大）。
                  val total = liveDuration
                  if (width <= 0f || total <= 0f) return@awaitEachGesture

                  fun targetAt(x: Float): Float = ((x / width) * total).coerceIn(0f, total)

                  // 按下即到位：和 YouTube / 系统播放器一致，先给反馈再谈拖动
                  isUserInteracting = true
                  userPosition = targetAt(down.position.x)
                  onValueChange(userPosition)
                  down.consume()

                  // 一条手势循环走到底。原来是 tap / drag 两个 detector 并存，
                  // 一次轻点常常同时满足「tap」和「位移过 slop 的 drag」，
                  // 两个分支各算一遍位置，谁最后落地取决于手指抖了几像素 ——
                  // 「不是每次都这样」就是这么来的。
                  var dragging = false
                  while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (!dragging &&
                      (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                    ) {
                      dragging = true
                    }
                    if (dragging) {
                      userPosition = targetAt(change.position.x)
                      onValueChange(userPosition)
                      change.consume()
                    }
                  }

                  // 收尾统一一条路：先 snap 到最终位置，再交还控制权
                  val settled = userPosition
                  scope.launch {
                    animatedPosition.snapTo(settled)
                    isUserInteracting = false
                    onValueChangeFinished()
                  }
                }
              },
        )
      }
      
      // Visual seekbar (smaller, centered)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .then(
            // Standard / Thick 的 Slider 要占满这条 48dp：它自己就是触摸入口，
            // 被压在 32dp 里意味着上下的边点不到（之前靠外层手势兜，现在不兜了）。
            // 波浪条仍按 32dp 画，波形高度是按它算的。
            if (seekbarStyle == SeekbarStyle.Wavy) {
              Modifier.height(32.dp)
            } else {
              Modifier.fillMaxHeight()
            }
          ),
        contentAlignment = Alignment.Center,
      ) {
      when (seekbarStyle) {
        SeekbarStyle.Standard -> {
          StandardSeekbar(
            position = if (isUserInteracting) userPosition else animatedPosition.value,
            duration = duration,
            chapters = chapters,
            isPaused = paused,
            isScrubbing = isUserInteracting,
            seekbarStyle = SeekbarStyle.Standard,
            onSeek = { newPosition ->
              if (!isUserInteracting) isUserInteracting = true
              userPosition = newPosition
              onValueChange(newPosition)
            },
            onSeekFinished = {
              scope.launch { animatedPosition.snapTo(userPosition) }
              isUserInteracting = false
              onValueChangeFinished()
            },
            loopStart = loopStart,
            loopEnd = loopEnd,
            cachedRanges = cachedRanges,
          )
        }
        SeekbarStyle.Wavy -> {
          SquigglySeekbar(
            position = if (isUserInteracting) userPosition else animatedPosition.value,
            duration = duration,
            chapters = chapters,
            isPaused = paused,
            isScrubbing = isUserInteracting,
            useWavySeekbar = true,
            seekbarStyle = SeekbarStyle.Wavy,
            onSeek = { }, // Touch handled by parent
            onSeekFinished = { }, // Touch handled by parent
            loopStart = loopStart,
            loopEnd = loopEnd,
            cachedRanges = cachedRanges,
          )
        }
        SeekbarStyle.Thick -> {
          StandardSeekbar(
            position = if (isUserInteracting) userPosition else animatedPosition.value,
            duration = duration,
            chapters = chapters,
            isPaused = paused,
            isScrubbing = isUserInteracting,
            seekbarStyle = SeekbarStyle.Thick,
            onSeek = { newPosition ->
              if (!isUserInteracting) isUserInteracting = true
              userPosition = newPosition
              onValueChange(newPosition)
            },
            onSeekFinished = {
              scope.launch { animatedPosition.snapTo(userPosition) }
              isUserInteracting = false
              onValueChangeFinished()
            },
            loopStart = loopStart,
            loopEnd = loopEnd,
            cachedRanges = cachedRanges,
          )
        }
      }
    }
  }

    VideoTimer(
      value = if (timersInverted.second) position - duration else duration,
      isInverted = timersInverted.second,
      onClick = {
        clickEvent()
        durationTimerOnCLick()
      },
      modifier = Modifier.width(92.dp),
    )
  }
}

@Composable
private fun SquigglySeekbar(
  position: Float,
  duration: Float,
  chapters: ImmutableList<Segment>,
  isPaused: Boolean,
  isScrubbing: Boolean,
  useWavySeekbar: Boolean,
  seekbarStyle: SeekbarStyle,
  onSeek: (Float) -> Unit,
  onSeekFinished: () -> Unit,
  loopStart: Float? = null,
  loopEnd: Float? = null,
  cachedRanges: StateFlow<List<CacheRange>> = NO_CACHED_RANGES,
  modifier: Modifier = Modifier,
) {
  val primaryColor = MaterialTheme.colorScheme.primary
  val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
  val cacheColor = playerCacheColor()
  // ⚠️ 缓存区间**在这里** collect，不在上游 `PlayerControls` 里转 State：
  // 它每秒变一次，在上游收集会让整个控制条每秒重组；收到 Canvas 这一层，
  // 只有进度条自己重绘。
  val cachedRanges by cachedRanges.collectAsState()

  // Manual Interaction State Tracking
  var isPressed by remember { mutableStateOf(false) }
  var isDragged by remember { mutableStateOf(false) }
  val isInteracting = isPressed || isDragged || isScrubbing 

  // Animation state
  var phaseOffset by remember { mutableFloatStateOf(0f) }
  var heightFraction by remember { mutableFloatStateOf(1f) }

  val scope = rememberCoroutineScope()

  // Wave parameters
  val waveLength = 80f
  val lineAmplitude = if (useWavySeekbar) 6f else 0f
  val phaseSpeed = 10f // px per second
  val transitionPeriods = 1.5f
  val minWaveEndpoint = 0f
  val matchedWaveEndpoint = 1f
  val transitionEnabled = true

  // Animate height fraction based on paused state and scrubbing state
  LaunchedEffect(isPaused, isScrubbing, useWavySeekbar) {
    if (!useWavySeekbar) {
      heightFraction = 0f
      return@LaunchedEffect
    }

    scope.launch {
      val shouldFlatten = isPaused || isScrubbing
      val targetHeight = if (shouldFlatten) 0f else 1f
      val duration = if (shouldFlatten) 550 else 800
      val startDelay = if (shouldFlatten) 0L else 60L

      kotlinx.coroutines.delay(startDelay)

      val animator = Animatable(heightFraction)
      animator.animateTo(
        targetValue = targetHeight,
        animationSpec =
          tween(
            durationMillis = duration,
            easing = LinearEasing,
          ),
      ) {
        heightFraction = value
      }
    }
  }

  // Animate wave movement only when not paused
  LaunchedEffect(isPaused, useWavySeekbar) {
    if (isPaused || !useWavySeekbar) return@LaunchedEffect

    var lastFrameTime = withFrameMillis { it }
    while (isActive) {
      withFrameMillis { frameTimeMillis ->
        val deltaTime = (frameTimeMillis - lastFrameTime) / 1000f
        phaseOffset += deltaTime * phaseSpeed
        phaseOffset %= waveLength
        lastFrameTime = frameTimeMillis
      }
    }
  }

  Canvas(
    modifier =
      modifier
        .fillMaxWidth()
        .height(48.dp),
  ) {
    val strokeWidth = 5.dp.toPx()
    val progress = if (duration > 0f) (position / duration).coerceIn(0f, 1f) else 0f
    val totalWidth = size.width
    val totalProgressPx = totalWidth * progress
    val centerY = size.height / 2f

    // Calculate wave progress
    val waveProgressPx =
      if (!transitionEnabled || progress > matchedWaveEndpoint) {
        totalWidth * progress
      } else {
        val t = (progress / matchedWaveEndpoint).coerceIn(0f, 1f)
        totalWidth * (minWaveEndpoint + (matchedWaveEndpoint - minWaveEndpoint) * t)
      }

    // Helper function to compute amplitude
    fun computeAmplitude(
      x: Float,
      sign: Float,
    ): Float =
      if (transitionEnabled) {
        val length = transitionPeriods * waveLength
        val coeff = ((waveProgressPx + length / 2f - x) / length).coerceIn(0f, 1f)
        sign * heightFraction * lineAmplitude * coeff
      } else {
        sign * heightFraction * lineAmplitude
      }

    // Build wavy path for played portion
    val path = Path()
    val waveStart = -phaseOffset - waveLength / 2f
    val waveEnd = if (transitionEnabled) totalWidth else waveProgressPx

    path.moveTo(waveStart, centerY)

    var currentX = waveStart
    var waveSign = 1f
    var currentAmp = computeAmplitude(currentX, waveSign)
    val dist = waveLength / 2f

    while (currentX < waveEnd) {
      waveSign = -waveSign
      val nextX = currentX + dist
      val midX = currentX + dist / 2f
      val nextAmp = computeAmplitude(nextX, waveSign)

      path.cubicTo(
        midX,
        centerY + currentAmp,
        midX,
        centerY + nextAmp,
        nextX,
        centerY + nextAmp,
      )

      currentAmp = nextAmp
      currentX = nextX
    }

    // Draw path up to progress position using clipping
    val clipTop = lineAmplitude + strokeWidth

    fun drawPathWithGaps(
      startX: Float,
      endX: Float,
      color: Color,
    ) {
      if (endX <= startX) return
      // Chapter markers removed - draw continuous path
      clipRect(
        left = startX,
        top = centerY - clipTop,
        right = endX,
        bottom = centerY + clipTop,
      ) {
        drawPath(
          path = path,
          color = color,
          style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
      }
    }

    // Played segment
    drawPathWithGaps(0f, totalProgressPx, primaryColor)

    if (transitionEnabled) {
      val disabledAlpha = 77f / 255f
      drawPathWithGaps(totalProgressPx, totalWidth, primaryColor.copy(alpha = disabledAlpha))
    } else {
      drawLine(
        color = surfaceVariant.copy(alpha = 0.4f),
        start = Offset(totalProgressPx, centerY),
        end = Offset(totalWidth, centerY),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
      )
    }

    // 已缓存区间：必须画在「未播底色」**之后**（否则被底色盖住），但在
    // A-B 循环标记之前（循环标记是更上层的临时态）。
    // ⭐ v4015：**不再**只画滑块右边那一截 —— 那样暂停时只剩薄薄一点，看不见。
    // 现在把整段已缓存（含已走过的那一段）都涂上，再把已播段用主题色盖回来，
    // 层级仍是「已播 > 已缓存 > 未播」。
    drawCacheRanges(
      ranges = cachedRanges,
      duration = duration,
      width = totalWidth,
      color = cacheColor,
      fromPx = 0f,
      toPx = totalWidth,
    ) { startX, endX ->
      drawPathWithGaps(startX, endX, cacheColor)
    }
    // 已播段盖回主题色（盖在缓存色之上，保证「当前在哪」永远最醒目）
    drawPathWithGaps(0f, totalProgressPx, primaryColor)

    // Draw round cap
    val startAmp = kotlin.math.cos(kotlin.math.abs(waveStart) / waveLength * (2f * kotlin.math.PI.toFloat()))
    drawCircle(
      color = primaryColor,
      radius = strokeWidth / 2f,
      center = Offset(0f, centerY + startAmp * lineAmplitude * heightFraction),
    )

    // Vertical Bar Thumb
    val barHalfHeight = (lineAmplitude + strokeWidth)
    val barWidth = 5.dp.toPx()

    if (barHalfHeight > 0.5f) {
        drawLine(
          color = primaryColor,
          start = Offset(totalProgressPx, centerY - barHalfHeight),
          end = Offset(totalProgressPx, centerY + barHalfHeight),
          strokeWidth = barWidth,
          cap = StrokeCap.Round,
        )
    }

    // A-B Loop Indicators for SquigglySeekbar
    if (loopStart != null || loopEnd != null) {
      val loopColor = Color(0xFFFFB300)
      val markerWidth = 2.dp.toPx()

      if (loopStart != null && duration > 0f) {
        val startPx = (loopStart / duration).coerceIn(0f, 1f) * totalWidth
        drawLine(
          color = loopColor,
          start = Offset(startPx, centerY - lineAmplitude - strokeWidth),
          end = Offset(startPx, centerY + lineAmplitude + strokeWidth),
          strokeWidth = markerWidth,
        )
      }

      if (loopEnd != null && duration > 0f) {
        val endPx = (loopEnd / duration).coerceIn(0f, 1f) * totalWidth
        drawLine(
          color = loopColor,
          start = Offset(endPx, centerY - lineAmplitude - strokeWidth),
          end = Offset(endPx, centerY + lineAmplitude + strokeWidth),
          strokeWidth = markerWidth,
        )
      }

      if (loopStart != null && loopEnd != null && duration > 0f) {
        val minPx = (minOf(loopStart, loopEnd) / duration).coerceIn(0f, 1f) * totalWidth
        val maxPx = (maxOf(loopStart, loopEnd) / duration).coerceIn(0f, 1f) * totalWidth
        drawRect(
          color = loopColor.copy(alpha = 0.2f),
          topLeft = Offset(minPx, centerY - lineAmplitude - strokeWidth),
          size = Size(maxPx - minPx, (lineAmplitude + strokeWidth) * 2),
        )
      }
    }
  }
}

@Composable
fun VideoTimer(
  value: Float,
  isInverted: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit = {},
) {
  val interactionSource = remember { MutableInteractionSource() }
  Text(
    modifier =
      modifier
        .fillMaxHeight()
        .clickable(
          interactionSource = interactionSource,
          indication = ripple(),
          onClick = onClick,
        )
        .wrapContentHeight(Alignment.CenterVertically),
    text = Utils.prettyTime(value.toInt(), isInverted),
    color = Color.White,
    textAlign = TextAlign.Center,
  )
}

@Composable
fun StandardSeekbar(
    position: Float,
    duration: Float,
    chapters: ImmutableList<Segment>,
    isPaused: Boolean = false,
    isScrubbing: Boolean = false,
    useWavySeekbar: Boolean = false,
    seekbarStyle: SeekbarStyle = SeekbarStyle.Standard,
    onSeek: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    loopStart: Float? = null,
    loopEnd: Float? = null,
    cachedRanges: StateFlow<List<CacheRange>> = NO_CACHED_RANGES,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val cacheColor = playerCacheColor()
    // 同 SquigglySeekbar：在 Canvas 这一层收集，避免整条控制条每秒重组
    val cachedRanges by cachedRanges.collectAsState()
    val interactionSource = remember { MutableInteractionSource() }
    
    // Animation state (same as SquigglySeekbar)
    var heightFraction by remember { mutableFloatStateOf(1f) }
    val scope = rememberCoroutineScope()
    
    // Animate height fraction based on paused state and scrubbing state (same as SquigglySeekbar)
    LaunchedEffect(isPaused, isScrubbing) {
        scope.launch {
            val shouldFlatten = isPaused || isScrubbing
            val targetHeight = if (shouldFlatten) 0.7f else 1f // Slightly less dramatic for standard seekbar
            val animationDuration = if (shouldFlatten) 550 else 800
            val startDelay = if (shouldFlatten) 0L else 60L

            kotlinx.coroutines.delay(startDelay)

            val animator = Animatable(heightFraction)
            animator.animateTo(
                targetValue = targetHeight,
                animationSpec = tween(
                    durationMillis = animationDuration,
                    easing = LinearEasing,
                ),
            ) {
                heightFraction = value
            }
        }
    }
    
    val isThick = seekbarStyle == SeekbarStyle.Thick
    val baseTrackHeight = if (isThick) 16.dp else 8.dp
    val trackHeightDp = baseTrackHeight * heightFraction // Apply animation to track height
    val thumbWidth = 6.dp
    val thumbHeight = if (isThick) 16.dp else 24.dp
    val thumbShape = if (isThick) RoundedCornerShape(thumbWidth / 2) else CircleShape

    Slider(
        value = position,
        onValueChange = onSeek,
        onValueChangeFinished = onSeekFinished,
        valueRange = 0f..duration.coerceAtLeast(0.1f),
        modifier = Modifier.fillMaxWidth(),
        interactionSource = interactionSource,
        track = { sliderState ->
            val disabledAlpha = 0.3f

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeightDp),
            ) {
                val min = sliderState.valueRange.start
                val max = sliderState.valueRange.endInclusive
                val range = (max - min).takeIf { it > 0f } ?: 1f

                val playedFraction = ((sliderState.value - min) / range).coerceIn(0f, 1f)

                val playedPx = size.width * playedFraction
                val trackHeight = size.height
                
                // Radius for the outer ends of the seekbar
                val outerRadius = trackHeight / 2f
                
                // MODIFIED: For Thick style, inner corners now match the outer rounding
                val innerRadius = if (isThick) outerRadius else 2.dp.toPx()
                
                val thumbTrackGapSize = 14.dp.toPx()
                val gapHalf = thumbTrackGapSize / 2f
                val chapterGapHalf = 1.dp.toPx()
                
                val thumbGapStart = (playedPx - gapHalf).coerceIn(0f, size.width)
                val thumbGapEnd = (playedPx + gapHalf).coerceIn(0f, size.width)
                
                // Chapter markers removed
                val chapterGaps = emptyList<Pair<Float, Float>>()
                
                fun drawSegment(startX: Float, endX: Float, color: Color) {
                    if (endX - startX < 0.5f) return
                    
                    val path = Path()
                    val isOuterLeft = startX <= 0.5f
                    val isInnerLeft = kotlin.math.abs(startX - thumbGapEnd) < 0.5f
                    
                    val cornerRadiusLeft = when {
                        isOuterLeft -> androidx.compose.ui.geometry.CornerRadius(outerRadius)
                        isInnerLeft -> androidx.compose.ui.geometry.CornerRadius(innerRadius)
                        else -> androidx.compose.ui.geometry.CornerRadius.Zero
                    }

                    val isOuterRight = endX >= size.width - 0.5f
                    val isInnerRight = kotlin.math.abs(endX - thumbGapStart) < 0.5f

                    val cornerRadiusRight = when {
                        isOuterRight -> androidx.compose.ui.geometry.CornerRadius(outerRadius)
                        isInnerRight -> androidx.compose.ui.geometry.CornerRadius(innerRadius)
                        else -> androidx.compose.ui.geometry.CornerRadius.Zero
                    }
                    
                    path.addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            left = startX,
                            top = 0f,
                            right = endX,
                            bottom = trackHeight,
                            topLeftCornerRadius = cornerRadiusLeft,
                            bottomLeftCornerRadius = cornerRadiusLeft,
                            topRightCornerRadius = cornerRadiusRight,
                            bottomRightCornerRadius = cornerRadiusRight
                        )
                    )
                    drawPath(path, color)
                }
                
                fun drawRangeWithGaps(
                    rangeStart: Float, 
                    rangeEnd: Float, 
                    gaps: List<Pair<Float, Float>>, 
                    color: Color
                ) {
                    if (rangeEnd <= rangeStart) return
                    val relevantGaps = gaps
                        .filter { (gStart, gEnd) -> gEnd > rangeStart && gStart < rangeEnd }
                        .sortedBy { it.first }
                    
                    var currentPos = rangeStart
                    for ((gStart, gEnd) in relevantGaps) {
                        val segmentEnd = gStart.coerceAtMost(rangeEnd)
                        if (segmentEnd > currentPos) {
                            drawSegment(currentPos, segmentEnd, color)
                        }
                        currentPos = gEnd.coerceAtLeast(currentPos)
                    }
                    if (currentPos < rangeEnd) {
                        drawSegment(currentPos, rangeEnd, color)
                    }
                }
                
                // 1. Unplayed Background
                drawRangeWithGaps(thumbGapEnd, size.width, chapterGaps, primaryColor.copy(alpha = disabledAlpha))

                // 2. Played
                if (thumbGapStart > 0) {
                    drawRangeWithGaps(0f, thumbGapStart, chapterGaps, primaryColor)
                }

                // 2.5 已缓存区间 —— 画在滑块**之后**（含已播那一段）。
                // ⭐ 为什么不再跳过已播段：skip 掉的话，缓存色只剩滑块右边薄薄一截，
                // 在**暂停时**（控制条只露出那一小条、滑块又停在中间）几乎看不见 ——
                // 用户反馈「看不到缓存那部分的颜色」就是这个。
                // 现在整段「已有数据」都涂缓存色，已播段再用主题色**盖回去**
                // （已播段的语义是「当前在哪」，优先级更高），两者层级依然清楚：
                // 已播 = 纯主题色，已播之外的缓存区 = 青色，其余 = 主题色 30%。
                // ⚠️ 起点让开拇指 14dp 缺口（thumbGapEnd），否则色块紧贴滑块像条尾巴。
                drawCacheRanges(
                    ranges = cachedRanges,
                    duration = duration,
                    width = size.width,
                    color = cacheColor,
                    fromPx = thumbGapEnd,
                    toPx = size.width,
                ) { startX, endX ->
                    drawRangeWithGaps(startX, endX, chapterGaps, cacheColor)
                }

                // 3. A-B Loop Indicators
                if (loopStart != null || loopEnd != null) {
                    val loopColor = Color(0xFFFFB300) // Amber/Gold color for loop
                    val markerWidth = 2.dp.toPx()
                    
                    // Draw loop start marker
                    if (loopStart != null) {
                        val startPx = (loopStart / duration).coerceIn(0f, 1f) * size.width
                        drawLine(
                            color = loopColor,
                            start = Offset(startPx, 0f),
                            end = Offset(startPx, size.height),
                            strokeWidth = markerWidth
                        )
                    }

                    // Draw loop end marker
                    if (loopEnd != null) {
                        val endPx = (loopEnd / duration).coerceIn(0f, 1f) * size.width
                        drawLine(
                            color = loopColor,
                            start = Offset(endPx, 0f),
                            end = Offset(endPx, size.height),
                            strokeWidth = markerWidth
                        )
                    }

                    // Draw connected segment if both are set
                    if (loopStart != null && loopEnd != null) {
                        val minPx = (minOf(loopStart, loopEnd) / duration).coerceIn(0f, 1f) * size.width
                        val maxPx = (maxOf(loopStart, loopEnd) / duration).coerceIn(0f, 1f) * size.width
                        
                        // Draw a semi-transparent overlay between A and B
                        drawRect(
                            color = loopColor.copy(alpha = 0.3f),
                            topLeft = Offset(minPx, 0f),
                            size = Size(maxPx - minPx, size.height)
                        )
                    }
                }
            }
        },
            thumb = {
                Box(
                    modifier = Modifier
                        .width(thumbWidth)
                        .height(thumbHeight)
                        .background(primaryColor, thumbShape)
                )
            }
        )
    }

@Preview
@Composable
private fun PreviewSeekBar() {
  SeekbarWithTimers(
    position = 30f,
    duration = 180f,
    onValueChange = {},
    onValueChangeFinished = {},
    timersInverted = Pair(false, true),
    positionTimerOnClick = {},
    durationTimerOnCLick = {},
    chapters = persistentListOf(),
    paused = false,
    // 预览里给一段「已缓存」示意：40~95 秒（含已播那一段，验证裁剪逻辑）
    cachedRanges = MutableStateFlow(listOf(CacheRange(40f, 95f))),
  )
}
