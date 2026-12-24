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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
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
 * 进度条的三层，用**同一色相的明度阶梯**区分，不再引入第二种颜色。
 *
 * ## 为什么砍掉原来的青色（teal）
 *
 * v4021 给「已缓存」配了一个独立的 teal，理由是「主题色三条不同透明度分不清」。
 * 真机上这么做的结果正好相反：进度条上同时存在
 * **主题色（已播）+ 青色（已缓存）+ 半透明主题色（未播）+ 琥珀色（A-B 循环）+ 白色计时器**，
 * 四五套颜色挤在一条 8dp 的带子上，读不出任何层次 —— 用户的原话是「很混乱、互相打架」。
 *
 * 现在只用 `colorScheme.primary` 一个色相，按明度递减：
 * **已播 = 实色** > **已缓存 = 45%** > **未缓存 = 16%**。
 * 深浅天然构成「进度条」这个隐喻，颜色不再和文字、A-B 标记抢注意力。
 *
 * ⚠️ 为什么不靠加粗/加高来区分：轨道高度已经承担「播放中 / 暂停变细」的动画，
 * 再加一层高度变化会让缓存增长时的整条轨道跳动。
 */
private const val TrackCachedAlpha = 0.45f
private const val TrackRestAlpha = 0.16f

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
  cachedRange: ClosedFloatingPointRange<Float>? = null,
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
    cachedRange = cachedRange,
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
  cachedRange: ClosedFloatingPointRange<Float>?,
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
            cachedRange = cachedRange,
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
            cachedRange = cachedRange,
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
            cachedRange = cachedRange,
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
  cachedRange: ClosedFloatingPointRange<Float>? = null,
  modifier: Modifier = Modifier,
) {
  val primaryColor = MaterialTheme.colorScheme.primary
  val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant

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

    // ⚠️ 绘制顺序：**未播底色 → 已缓存 → 已播**。
    // 三段颜色是同一色相的明度阶梯（见 [TrackCachedAlpha] / [TrackRestAlpha]），
    // 所以顺序只影响压盖关系，不会再出现「两种颜色互相抢」的观感。

    // 未缓存段（底色）
    if (transitionEnabled) {
      drawPathWithGaps(totalProgressPx, totalWidth, primaryColor.copy(alpha = TrackRestAlpha))
    } else {
      drawLine(
        color = surfaceVariant.copy(alpha = 0.4f),
        start = Offset(totalProgressPx, centerY),
        end = Offset(totalWidth, centerY),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
      )
    }

    // 已缓存段：跟着波形走同一条 path，只把明度提一档
    if (cachedRange != null && duration > 0f) {
      val cachedStartPx = (cachedRange.start / duration).coerceIn(0f, 1f) * totalWidth
      val cachedEndPx = (cachedRange.endInclusive / duration).coerceIn(0f, 1f) * totalWidth
      drawPathWithGaps(
        cachedStartPx,
        cachedEndPx,
        primaryColor.copy(alpha = TrackCachedAlpha),
      )
    }

    // 已播段（压在缓存段之上）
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
    cachedRange: ClosedFloatingPointRange<Float>? = null,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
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
    // 播放头：一根细竖条，不再是圆点。
    // 圆点的问题是「太厚」—— 它压住的轨道比刚起播时的已缓存段还宽，主次颠倒；
    // 竖条只占 3dp，已播 / 当前位置 / 已缓存三层的关系一眼能读出来。
    val thumbWidth = if (isThick) 4.dp else 3.dp
    val thumbHeight = baseTrackHeight + 10.dp
    val thumbShape = RoundedCornerShape(thumbWidth / 2)

    Slider(
        value = position,
        onValueChange = onSeek,
        onValueChangeFinished = onSeekFinished,
        valueRange = 0f..duration.coerceAtLeast(0.1f),
        modifier = Modifier.fillMaxWidth(),
        interactionSource = interactionSource,
        track = { sliderState ->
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

                // 两端圆头的半径
                val outerRadius = trackHeight / 2f

                // 已缓存末端。拿不到缓存信息时退化成 playedPx，
                // 即「没有已缓存段」，已播 / 未播两段照常显示。
                val cachedEndPx =
                    if (cachedRange != null && duration > 0f) {
                        (cachedRange.endInclusive / duration).coerceIn(0f, 1f) * size.width
                    } else {
                        playedPx
                    }

                // 轨道外轮廓：整条胶囊。所有分段都先与它求交再画，
                // 这样任一段贴近左右两端时都被裁进圆角轮廓，不会把圆头盖成直角。
                val trackClip =
                    Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = 0f,
                                top = 0f,
                                right = size.width,
                                bottom = trackHeight,
                                topLeftCornerRadius = CornerRadius(outerRadius),
                                bottomLeftCornerRadius = CornerRadius(outerRadius),
                                topRightCornerRadius = CornerRadius(outerRadius),
                                bottomRightCornerRadius = CornerRadius(outerRadius),
                            ),
                        )
                    }

                /**
                 * 画一段轨道（矩形区间与整条圆角外轮廓的交集）。
                 *
                 * 段与段之间仍保持直角交界，不会在交界处咬出月牙缺口；
                 * 而缓存段 / 已播段伸到最右端时，交集会沿外轮廓收成原有圆角，
                 * 不再靠「端点是否恰好等于 width」猜圆角（差几像素就会把圆头盖平）。
                 */
                fun trackSegment(
                    startX: Float,
                    endX: Float,
                    color: Color,
                ) {
                    if (endX - startX <= 0.5f) return
                    val segmentPath =
                        Path().apply {
                            addRect(
                                Rect(
                                    left = startX.coerceIn(0f, size.width),
                                    top = 0f,
                                    right = endX.coerceIn(0f, size.width),
                                    bottom = trackHeight,
                                ),
                            )
                        }
                    val clipped = Path()
                    clipped.op(segmentPath, trackClip, PathOperation.Intersect)
                    if (!clipped.isEmpty) drawPath(clipped, color)
                }

                // 三段互不重叠、按「底 → 上」顺序画，每段往左多铺 1px：
                // 相邻两段共用同一条边界，1px 的重叠正好盖住抗锯齿留下的浅色接缝。
                // 1) 未缓存（缓存末端 → 末尾）
                trackSegment(
                    startX = (cachedEndPx - 1f).coerceAtLeast(0f),
                    endX = size.width,
                    color = primaryColor.copy(alpha = TrackRestAlpha),
                )
                // 2) 已缓存（播放头 → 缓存末端）
                trackSegment(
                    startX = (playedPx - 1f).coerceAtLeast(0f),
                    endX = cachedEndPx,
                    color = primaryColor.copy(alpha = TrackCachedAlpha),
                )
                // 3) 已播（0 → 播放头），实色压在最上层
                trackSegment(startX = 0f, endX = playedPx, color = primaryColor)

                // 4. A-B Loop Indicators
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
  )
}
