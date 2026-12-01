package app.marlboroadvance.mpvex.ui.browser.networkstreaming

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 两步验证码（TOTP）输入框。
 *
 * ## 为什么只有「收码」这一步，没有「检测是否需要」
 *
 * AList 的 `POST /api/auth/login` 是**一次请求定生死**：账号开了 2FA 时，
 * `otp_code` 为空或不对就直接回 `402 Invalid 2FA code`（见 `server/handles/auth.go`）。
 * 没有「先探测是否需要验证码」的接口，也没有区分「缺码」和「码错」的码值 ——
 * 所以流程只能是：先不带码试一次 → 402 → 弹这里 → 带码再登一次。
 *
 * @param rejected true = 上一轮带上来的码被拒（过期 30 秒 / 打错），提示语要换
 */
@Composable
fun OtpCodeDialog(
  connectionName: String,
  rejected: Boolean,
  onDismiss: () -> Unit,
  onSubmit: (String) -> Unit,
) {
  var code by remember { mutableStateOf("") }
  val keyboard = LocalSoftwareKeyboardController.current

  fun submit() {
    val trimmed = code.trim()
    if (trimmed.isEmpty()) return
    keyboard?.hide()
    onSubmit(trimmed)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("两步验证") },
    text = {
      Column(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = "「$connectionName」已开启两步验证，请输入验证器中的 6 位验证码",
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
          value = code,
          onValueChange = { input ->
            // 只留数字并封顶 6 位：验证码就是 6 位数字，多打的字符只会让服务端判失败
            code = input.filter { it.isDigit() }.take(6)
          },
          label = { Text("验证码") },
          singleLine = true,
          isError = rejected,
          supportingText =
            if (rejected) {
              { Text("验证码不正确或已过期") }
            } else {
              null
            },
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.NumberPassword,
              imeAction = ImeAction.Done,
            ),
          keyboardActions = KeyboardActions(onDone = { submit() }),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      TextButton(enabled = code.isNotBlank(), onClick = { submit() }) {
        Text("验证")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("取消") }
    },
  )
}
