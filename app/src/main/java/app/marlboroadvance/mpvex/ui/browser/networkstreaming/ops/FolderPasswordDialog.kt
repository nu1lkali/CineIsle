package app.marlboroadvance.mpvex.ui.browser.networkstreaming.ops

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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.FolderPasswordPrompt

/**
 * 「这个目录要密码」的输入框。
 *
 * 触发链路：AList 的 `fs/list` 对加密目录回 `403 password is incorrect or you have no permission`
 * → [app.marlboroadvance.mpvex.ui.browser.networkstreaming.clients.AlistPasswordRequiredException]
 * → ViewModel 暴露 `folderPasswordPrompt` → 这里收密码。
 *
 * 两个细节：
 * 1. **错误提示留在框内**（[FolderPasswordPrompt.wrong]），不另弹 toast ——
 *    输错密码是高频的正常操作，弹窗叠弹窗会挡住输入框；
 * 2. 密码**不落盘**：提交后存在进程级的会话态里，进程结束即失效。
 */
@Composable
fun FolderPasswordDialog(
  prompt: FolderPasswordPrompt,
  onDismiss: () -> Unit,
  onSubmit: (String) -> Unit,
) {
  var password by remember(prompt.path) { mutableStateOf("") }
  val keyboard = LocalSoftwareKeyboardController.current

  fun submit() {
    if (password.isBlank()) return
    keyboard?.hide()
    onSubmit(password)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("需要访问密码") },
    text = {
      Column(modifier = Modifier.fillMaxWidth()) {
        Text(
          text =
            if (prompt.wrong) {
              "密码不正确"
            } else {
              "「${prompt.path.ifEmpty { "/" }}」已被密码保护"
            },
          style = MaterialTheme.typography.bodyMedium,
          color =
            if (prompt.wrong) {
              MaterialTheme.colorScheme.error
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
          value = password,
          onValueChange = { password = it },
          label = { Text("密码") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          isError = prompt.wrong,
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Password,
              imeAction = ImeAction.Done,
            ),
          keyboardActions = KeyboardActions(onDone = { submit() }),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      TextButton(enabled = password.isNotBlank(), onClick = { submit() }) {
        Text("解锁")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("取消") }
    },
  )
}
