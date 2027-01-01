package app.marlboroadvance.mpvex.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.ui.player.MobileDataPlaybackGuard

/** 一次待确认的移动数据起播：uri 用于判定与文案，回调由入口自己决定继续/取消语义。 */
data class MobileDataPrompt(
  val uri: String,
  val onContinue: () -> Unit,
  val onCancel: () -> Unit,
)

/**
 * 移动数据网络播放提醒（三按钮）。
 *
 * 与播放器同一套 Compose 主题（跟随所在 `MpvexTheme` 子树），替换掉原先的
 * 原生 `AlertDialog` —— 播放页里的弹层都是 Compose 风格，原生框圆角 / 字体 /
 * 配色都对不上。三个动作：
 * - **继续播放**：主按钮（primary 填充），本次会话放行；
 * - **取消播放**：次要按钮，语义由入口定（初始起播退页 / 切集保持不动）；
 * - **不再提示**：写掉偏好后放行，写偏好在 [onNeverAsk] 里由入口完成。
 *
 * @param prompt 非空才渲染；`null` 表示没有待确认的起播。
 * @param onDismiss 任意按钮点击后先清 prompt 状态（由调用方置 null），再执行对应动作。
 * @param onNeverAsk 「不再提示」的持久化动作（调用方写偏好），随后仍会走 onContinue。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileDataWarningDialog(
  prompt: MobileDataPrompt?,
  onDismiss: () -> Unit,
  onNeverAsk: () -> Unit,
) {
  val current = prompt ?: return
  BasicAlertDialog(
    // 等价原生 setCancelable(false)：点外部 / 返回键都不关，必须三选一
    onDismissRequest = {},
  ) {
    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = AlertDialogDefaults.containerColor,
      tonalElevation = AlertDialogDefaults.TonalElevation,
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Text(
          stringResource(R.string.mobile_data_warning_dialog_title),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          color = AlertDialogDefaults.titleContentColor,
        )
        val lanHint =
          if (MobileDataPlaybackGuard.isLanHost(current.uri)) {
            "\n\n" + stringResource(R.string.mobile_data_warning_lan_hint)
          } else {
            ""
          }
        Text(
          stringResource(R.string.mobile_data_warning_dialog_message) + lanHint,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = AlertDialogDefaults.textContentColor,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
          TextButton(
            onClick = {
              onDismiss()
              onNeverAsk()
              current.onContinue()
            },
            shape = MaterialTheme.shapes.extraLarge,
          ) {
            Text(
              stringResource(R.string.mobile_data_warning_never),
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.outline,
            )
          }
          TextButton(
            onClick = {
              onDismiss()
              current.onCancel()
            },
            shape = MaterialTheme.shapes.extraLarge,
          ) {
            Text(
              stringResource(R.string.mobile_data_warning_cancel),
              fontWeight = FontWeight.Medium,
            )
          }
          Button(
            onClick = {
              onDismiss()
              current.onContinue()
            },
            shape = MaterialTheme.shapes.extraLarge,
          ) {
            Text(
              stringResource(R.string.mobile_data_warning_continue),
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  }
}
