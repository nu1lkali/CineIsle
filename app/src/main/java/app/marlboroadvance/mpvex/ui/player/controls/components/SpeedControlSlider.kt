package app.marlboroadvance.mpvex.ui.player.controls.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.presentation.components.RepeatingIconButton
import app.marlboroadvance.mpvex.ui.player.engine.PlaybackSpeed
import app.marlboroadvance.mpvex.ui.theme.spacing
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 动态倍速浮层的展开态：`− 当前倍速 +` 一行，下面一条 0.1~10.0 的刻度尺。
 *
 * ## 为什么是开方曲线而不是等距
 *
 * 旧实现把 8 个 preset 当等距刻度画，档距忽大忽小；后来改成数值线性，量程只有 6 倍时
 * 还能看，量程拉到 10 倍后 `0.5~2` 这一段（最常用的区间）会被压到轨道左侧不到两成，
 * 标签也挤成一团。现在位置与手势共用 [PlaybackSpeed.toFraction] 的同一条开方曲线：
 * 低速段占得更宽、高速段自然收窄，六个锚点（0.1 / 1 / 2 / 4 / 6 / 10）等距够读。
 *
 * 三行以内说完三件事 —— 当前值、位置、可调范围，不再重复第二遍数值。
 *
 * @param currentSpeed 当前播放速度
 * @param modifier 容器 modifier
 * @param onSpeedChange 微调回调（0.1 步进）；传 null 时只展示、不给按钮
 */
@Composable
fun SpeedControlSlider(
  currentSpeed: Float,
  modifier: Modifier = Modifier,
  onSpeedChange: ((Float) -> Unit)? = null,
) {
  val speed = PlaybackSpeed.quantize(currentSpeed)
  // 锚点只放六个：密度够读，又不至于在 280dp 上互相压字。
  val ticks = listOf(
    PlaybackSpeed.MIN,
    1f,
    2f,
    4f,
    6f,
    PlaybackSpeed.MAX,
  )
  val trackWidth = 280.dp
  val buttonSize = 34.dp

  val primaryColor = MaterialTheme.colorScheme.primary
  val onSurfaceColor = MaterialTheme.colorScheme.onSurface
  val progress = PlaybackSpeed.toFraction(speed)

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
    contentColor = MaterialTheme.colorScheme.onSurface,
    tonalElevation = 0.dp,
    shadowElevation = 0.dp,
    border = BorderStroke(
      1.dp,
      MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
    ),
    modifier = modifier.animateContentSize(),
  ) {
    Box(
      modifier = Modifier.padding(
        vertical = MaterialTheme.spacing.small,
        horizontal = MaterialTheme.spacing.medium,
      ),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // 一行说清「当前值 + 能不能调」：减号、大号数值、加号，左右等宽所以数值居中。
        Row(
          modifier = Modifier.width(trackWidth),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          if (onSpeedChange != null) {
            SpeedStepButton(
              icon = Icons.Filled.Remove,
              contentDescription = stringResource(R.string.player_speed_decrease),
              size = buttonSize,
              onClick = { onSpeedChange(PlaybackSpeed.quantize(speed - PlaybackSpeed.STEP)) },
            )
          } else {
            Spacer(Modifier.width(buttonSize))
          }

          Text(
            text = "${PlaybackSpeed.display(speed)}x",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = primaryColor,
          )

          if (onSpeedChange != null) {
            SpeedStepButton(
              icon = Icons.Filled.Add,
              contentDescription = stringResource(R.string.player_speed_increase),
              size = buttonSize,
              onClick = { onSpeedChange(PlaybackSpeed.quantize(speed + PlaybackSpeed.STEP)) },
            )
          } else {
            Spacer(Modifier.width(buttonSize))
          }
        }

        // 轨道：底色 + 已到达段 + 锚点圆点，位置全部按开方曲线落。
        Canvas(
          modifier = Modifier
            .width(trackWidth)
            .height(8.dp),
        ) {
          val w = size.width
          val centerY = size.height / 2
          val trackHeight = 3.dp.toPx()

          drawLine(
            color = onSurfaceColor.copy(alpha = 0.35f),
            start = Offset(0f, centerY),
            end = Offset(w, centerY),
            strokeWidth = trackHeight,
            cap = StrokeCap.Round,
          )
          drawLine(
            color = primaryColor,
            start = Offset(0f, centerY),
            end = Offset(w * progress, centerY),
            strokeWidth = trackHeight,
            cap = StrokeCap.Round,
          )
          ticks.forEach { tick ->
            val reached = speed + 0.001f >= tick
            drawCircle(
              color = if (reached) primaryColor else onSurfaceColor.copy(alpha = 0.7f),
              radius = 2.5.dp.toPx(),
              center = Offset(w * PlaybackSpeed.toFraction(tick), centerY),
            )
          }
          // 当前值游标：盖在填充段末端，比锚点略大，手指滑到哪一眼可见。
          drawCircle(
            color = primaryColor,
            radius = 3.5.dp.toPx(),
            center = Offset(w * progress, centerY),
          )
        }

        // 刻度标签：逐个按曲线的换算结果**精确**居中对齐圆点，首尾各自贴边
        // （首尾若真居中会被容器裁掉半字）。
        Layout(
          content = {
            ticks.forEach { tick ->
              val isCurrent = abs(speed - tick) < 0.05f
              Text(
                text = if (tick == PlaybackSpeed.MIN) "0.1" else tick.toInt().toString(),
                fontSize = if (isCurrent) 12.sp else 10.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                color = if (isCurrent) primaryColor else onSurfaceColor.copy(alpha = 0.7f),
              )
            }
          },
          modifier = Modifier.width(trackWidth),
        ) { measurables, constraints ->
          val placeables = measurables.map { it.measure(Constraints()) }
          val width = constraints.maxWidth
          layout(width, placeables.maxOfOrNull { it.height } ?: 0) {
            placeables.forEachIndexed { index, placeable ->
              val center = (width * PlaybackSpeed.toFraction(ticks[index])).roundToInt()
              placeable.place((center - placeable.width / 2).coerceIn(0, width - placeable.width), 0)
            }
          }
        }
      }
    }
  }
}

/** 浮层里的减/加步进按钮：按下后连续走（长按重复），因此不额外画背景。 */
@Composable
private fun SpeedStepButton(
  icon: ImageVector,
  contentDescription: String,
  size: Dp,
  onClick: () -> Unit,
) {
  RepeatingIconButton(
    onClick = onClick,
    modifier = Modifier.size(size),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      modifier = Modifier.size(20.dp),
    )
  }
}

/**
 * 收起态胶囊：只显示 `x.x x`，不重复控件名。
 */
@Composable
fun CompactSpeedIndicator(
  currentSpeed: Float,
  modifier: Modifier = Modifier,
) {
  val speed = PlaybackSpeed.quantize(currentSpeed)
  val primaryColor = MaterialTheme.colorScheme.primary
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
    modifier = modifier
      .background(
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(100.dp)
      )
      .border(
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(100.dp)
      )
      .padding(horizontal = MaterialTheme.spacing.medium, vertical = MaterialTheme.spacing.small)
  ) {
    Icon(
      imageVector = Icons.Filled.FastForward,
      contentDescription = null,
      modifier = Modifier.size(16.dp),
      tint = primaryColor,
    )
    Text(
      text = "${PlaybackSpeed.display(speed)}x",
      fontSize = 15.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(start = 5.dp),
      color = primaryColor,
    )
  }
}
