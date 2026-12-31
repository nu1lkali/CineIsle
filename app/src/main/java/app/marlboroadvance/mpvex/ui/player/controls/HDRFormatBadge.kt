package app.marlboroadvance.mpvex.ui.player.controls

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.marlboroadvance.mpvex.ui.player.HDRFormat
import app.marlboroadvance.mpvex.ui.player.controls.components.PlayerControlGlassFill
import app.marlboroadvance.mpvex.ui.theme.controlColor

/**
 * 播放器右上角的片源 HDR 格式胶囊。
 *
 * SDR / UNKNOWN 的 [HDRFormat.badgeLabel] 为 null，直接不渲染；
 * 玻璃底 + 主题紫描边 + 等宽白字，与顶栏解码器 / 状态胶囊同一套视觉语言。
 */
@Composable
fun HDRFormatBadge(
  format: HDRFormat,
  modifier: Modifier = Modifier,
) {
  val label = format.badgeLabel ?: return
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = PlayerControlGlassFill,
    contentColor = controlColor,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)),
    tonalElevation = 0.dp,
    shadowElevation = 0.dp,
  ) {
    Text(
      text = label,
      color = controlColor,
      maxLines = 1,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      fontFamily = FontFamily.Monospace,
      letterSpacing = 0.8.sp,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}
