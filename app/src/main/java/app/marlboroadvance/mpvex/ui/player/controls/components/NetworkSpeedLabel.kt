package app.marlboroadvance.mpvex.ui.player.controls.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.ui.player.formatNetworkSpeed
import app.marlboroadvance.mpvex.ui.theme.controlColor
import app.marlboroadvance.mpvex.utils.network.NetworkTransport

/**
 * 播放器「网络加载速度」读数：**链路图标 + 速度文字**。
 *
 * ## 为什么在读数前加一枚链路图标
 *
 * 只有「↓ 12.3 MB/s」时，用户第一眼看到数字、第二眼才反应过来「我这会儿是用流量跑的吗」——
 * 而这个判断恰恰在蜂窝网络下最要紧（漫游 / 流量快用完）。链路图标把它提前成一秒内的直觉：
 * Wi-Fi 就扫一眼，蜂窝就得留意。
 *
 * 图标取自**当前默认网络**的实际传输类型（见 `NetworkTransportMonitor`），不是根据
 * URL 猜的协议：同一条 http 地址，家里走 Wi-Fi、路上走蜂窝，图标就会跟着变。
 *
 * ## 为什么是纯文字 + 图标，而不是玻璃胶囊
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
 * @param transport 当前默认网络的链路类型。链路未知（NONE）时只显示文字，
 *                  不猜一个图标出来 —— 猜错比不显示更糟。
 */
@Composable
fun NetworkSpeedLabel(
  speedBytesPerSec: Long?,
  transport: NetworkTransport = NetworkTransport.NONE,
  modifier: Modifier = Modifier,
) {
  if (speedBytesPerSec == null) return

  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (transport != NetworkTransport.NONE) {
      NetworkTransportGlyph(transport)
      // 4dp：图标与数字之间只留「一口气」。再宽会让这一组读数被读成两个独立单元，
      // 与右侧时钟 / 电量的 6dp 一对比就会显得松散。
      Spacer(Modifier.width(4.dp))
    }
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
    )
  }
}

/**
 * 链路图标：Wi-Fi / 蜂窝 / 网线 / VPN。
 *
 * 图标本身画两遍 —— 先一层黑色 45% 偏下 1dp，再叠正常色。Compose 的 `Icon` 无法给
 * 矢量字形加投影（`Modifier.shadow` 只能投在裁剪形状上），而旁边文字是带投影的；
 * 只画一遍的话，亮场画面里图标会比文字先糊掉，这一组读数就会「歪」。
 *
 * 尺寸 14dp：与 `labelMedium` 的视觉高度相当。再大就会把这一行撑得比时钟 / 电量高，
 * 状态行的高度由最高的那个决定，整条会往下沉。
 */
@Composable
private fun NetworkTransportGlyph(transport: NetworkTransport) {
  // OTHER（有默认网络但不是已知链路，例如个别 ROM 的蓝牙共享）/ NONE（取不到）
  // 一律不画图标 —— 猜一个出来比不显示更糟。
  val icon: ImageVector? =
    when (transport) {
      NetworkTransport.WIFI -> Icons.Outlined.Wifi
      NetworkTransport.CELLULAR -> Icons.Outlined.SignalCellularAlt
      NetworkTransport.ETHERNET -> Icons.Outlined.SettingsEthernet
      NetworkTransport.VPN -> Icons.Outlined.VpnKey
      NetworkTransport.OTHER, NetworkTransport.NONE -> null
    }
  if (icon == null) return

  val label =
    when (transport) {
      NetworkTransport.WIFI -> stringResource(R.string.player_network_wifi)
      NetworkTransport.CELLULAR -> stringResource(R.string.player_network_cellular)
      NetworkTransport.ETHERNET -> stringResource(R.string.player_network_ethernet)
      else -> stringResource(R.string.player_network_vpn)
    }

  Box(modifier = Modifier.size(14.dp)) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      modifier = Modifier.matchParentSize().offset(y = 1.dp),
      tint = Color.Black.copy(alpha = 0.45f),
    )
    Icon(
      imageVector = icon,
      contentDescription = label,
      modifier = Modifier.matchParentSize(),
      tint = controlColor.copy(alpha = 0.92f),
    )
  }
}
