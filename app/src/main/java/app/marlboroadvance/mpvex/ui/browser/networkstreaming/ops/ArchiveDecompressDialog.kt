package app.marlboroadvance.mpvex.ui.browser.networkstreaming.ops

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.ArchiveUiState

/**
 * 压缩包**在线解压**对话框。
 *
 * ## 为什么这是「提交 + 轮询」而不是一个请求
 *
 * AList 的 `fs/archive/decompress` 只是把任务排进服务端队列就返回（`data.task[]`），
 * 真正的解压在服务端跑，进度要从 `POST /api/task/decompress/info?tid=` 轮。
 * 所以这里的状态机是：
 *
 * ```
 * 开始解压 ──提交──> 已入队 ──轮询──> 完成 / 失败 / 取消
 *                     └── 202 ──> 密码问题（把密码框标红，就地重试）
 * ```
 *
 * ## 三个容易踩的点
 *
 * 1. **密码是可选项但不是永久项**：错一次（202）不要关窗，用户就地改密码再点一次即可；
 * 2. **「收起」不等于取消**：服务端没有中止接口，关窗后任务照跑。所以运行中的次要按钮
 *    写「后台继续」，不是「取消」——写「取消」是骗人；
 * 3. 完成后按钮变成「关闭」，不再显示「开始解压」，避免用户重复解压同一个包。
 */
@Composable
fun ArchiveDecompressDialog(
  state: ArchiveUiState,
  onStart: (password: String, intoNewDir: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var password by remember(state.fileName) { mutableStateOf("") }
  // 默认勾上：多文件压缩包直接解到当前目录会撒一地文件，而单文件时多一层同名目录
  // 也不碍事（AList 自己的网页端默认就是这个行为）
  var intoNewDir by remember(state.fileName) { mutableStateOf(true) }
  val editable = !state.running && !state.done

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("在线解压") },
    text = {
      Column(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = state.fileName,
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "解压到「${state.targetDirLabel}」",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(top = 4.dp),
        ) {
          Checkbox(
            checked = intoNewDir,
            onCheckedChange = { intoNewDir = it },
            enabled = editable,
          )
          Text(
            text = "放进同名文件夹",
            style = MaterialTheme.typography.bodyMedium,
            color =
              if (editable) {
                MaterialTheme.colorScheme.onSurface
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        }

        OutlinedTextField(
          value = password,
          onValueChange = { password = it },
          label = { Text("解压密码（未加密可留空）") },
          singleLine = true,
          enabled = editable,
          isError = state.needsPassword,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        )

        if (state.running) {
          Column(modifier = Modifier.padding(top = 12.dp)) {
            val percent = state.percent
            if (percent == null) {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
              LinearProgressIndicator(
                progress = { percent },
                modifier = Modifier.fillMaxWidth(),
              )
            }
            Text(
              text =
                buildString {
                  append(state.statusLine ?: "服务端解压中…")
                  if (percent != null) append("  ${(percent * 100).toInt()}%")
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 6.dp),
            )
          }
        }

        // 失败原因就地显示（含「密码不对」）：不弹 toast，用户正盯着这个框
        val error = state.error
        if (error != null) {
          Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = 10.dp),
          )
        }
        val done = state.doneMessage
        if (state.done && done != null) {
          Text(
            text = done,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 10.dp),
          )
        }
      }
    },
    confirmButton = {
      if (state.done) {
        TextButton(onClick = onDismiss) { Text("关闭") }
      } else {
        TextButton(
          enabled = !state.running,
          onClick = { onStart(password, intoNewDir) },
        ) {
          Text(if (state.running) "解压中…" else "开始解压")
        }
      }
    },
    dismissButton = {
      // 运行中给的是「后台继续」：服务端没有中止接口，写「取消」会让人以为任务停了
      if (!state.done) {
        Row(horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) {
            Text(if (state.running) "后台继续" else "取消")
          }
        }
      }
    },
  )
}
