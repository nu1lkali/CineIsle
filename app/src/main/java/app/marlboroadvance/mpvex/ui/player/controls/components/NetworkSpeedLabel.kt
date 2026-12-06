package app.marlboroadvance.mpvex.ui.player.controls.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontFamily
import app.marlboroadvance.mpvex.ui.player.formatNetworkSpeed
import app.marlboroadvance.mpvex.ui.theme.controlColor

/**
 * 播放器「网络加载速度」文字。
 *
 * ## 为什么是纯文字，而不是玻璃胶囊
 *
 * 它曾经是一个带 `CloudDownload` 图标的玻璃胶囊，跟在顶栏的操作按钮里 ——
 * 那套视觉语言的意思是「这是一个可以点的按钮」，而网速只是一条读数。
 * 更要紧的是它挤在操作簇里跟标题争宽度：横屏顶栏本来就是
 * 「返回 + 标题 + 5 个按钮」，再塞一个胶囊进去，标题立刻被压成省略号。
 *
 * 现在它和时钟 / 电量同处一条状态行（见 [PlayerStatusIndicators]），
 * 用同一档字号、同一档透明度、同一套等宽数字 —— 一眼能读、但不抢戏。
 *
 * @param speedBytesPerSec 当前速度（字节/秒）；null = 非网络流等「不适用」情形，不渲染。
 *                         0 只在「暂停」与「缓冲见底、确实读不到数据」时出现 ——
 *                         缓存已满、mpv 主动不再下载时保持上一次读数（见 `MpvNetSpeedSampler`）。
 */
@Composable
fun NetworkSpeedLabel(
  speedBytesPerSec: Long?,
  modifier: Modifier = Modifier,
) {
  if (speedBytesPerSec == null) return

  Text(
    // 「↓」标明这是**下载**方向。本地文件上采样器直接给 null（整条不渲染），
    // 所以不用担心出现一个恒 0 的摆设。
    text = "↓ ${formatNetworkSpeed(speedBytesPerSec)}",
    // 等宽：数字每秒都在变，比例字体会让整行左右抖动
    fontFamily = FontFamily.Monospace,
    style =
      MaterialTheme.typography.labelMedium.copy(
        // 淡投影：与 GSY 的 `gsy_net_speed`（#E6FFFFFF + #CC000000 投影）同口径，
        // 亮场画面里纯白字不加投影会糊在背景里。
        shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1f), 4f),
      ),
    // 播放器这一层不吃主题色（底下是暗底）⇒ 固定用控件层的纯白，
    // 否则浅色主题下 onSurface 是近黑色，整条读数直接看不见。
    color = controlColor.copy(alpha = 0.9f),
    maxLines = 1,
    modifier = modifier,
  )
}
