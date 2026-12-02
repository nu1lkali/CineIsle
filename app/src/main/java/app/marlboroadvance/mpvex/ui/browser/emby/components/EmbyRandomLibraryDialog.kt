package app.marlboroadvance.mpvex.ui.browser.emby.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 首页「媒体库」随机抽取的**揭晓层**。
 *
 * ## 为什么要这一步，而不是抽完直接进库
 *
 * 直接跳转等于「机器替你做了决定、连看都没看清是哪就进去了」—— 用户不满意只能退回来
 * 再点一次，多一次导航往返。拆成「先揭晓、再决定」之后：
 * - 抽到的不合意 ⇒ 点「重抽」换个库，仍在原地，不动导航栈；
 * - 合意 ⇒ 点「进入」，这一个动作才是用户自己确认的。
 *
 * ## 版式
 *
 * 顶部整幅封面（媒体库主图）+ 库名 + 条目数，是这个 App 里识别一个库的全部要素；
 * 「抽到的是」这行小标题只用来交代刚发生了什么，一行字，不抢库名。
 * 按钮只给两个动作（重抽 / 进入），关闭走点外部或返回键 —— 再多一个「取消」
 * 会让这个只有两种意图的弹层读起来像三选一。
 */
/** 揭晓层封面：请求服务端缩放的宽度（拼进图片 URL）。 */
const val RANDOM_LIBRARY_COVER_URL_WIDTH = 600

/** 揭晓层封面：客户端解码宽度上限。预取与显示必须用同一个值，否则等于解码两次。 */
private const val RANDOM_LIBRARY_COVER_MAX_WIDTH = 720

/**
 * 预取揭晓层的封面，让弹层**第一帧就是成品图**。
 *
 * `EmbyImage` 是「先占位、异步上图」的：[EmbyImageLoader.peek] 内存没命中就铺底色 + 图标。
 * 列表卡片必须这样（几十张图不能同步等），但揭晓层只有一张、用户点随机就是为了看它 ——
 * 空着再刷出来观感很差。这里在显示前把它按同一套参数（URL + 解码宽度）取进内存缓存，
 * 弹层里 `peek` 就能同步命中。
 *
 * 带 700ms 上限：封面在冷缓存首次下载可能要几百毫秒，宁可让弹层晚一点出来，
 * 也别为一条慢图把点击卡死；超时就照常显示，退回原来的占位 → 上图路径（不会更差）。
 */
suspend fun prefetchRandomLibraryCover(url: String?) {
  if (url.isNullOrBlank()) return
  if (EmbyImageLoader.peek(url) != null) return
  withTimeoutOrNull(COVER_PREFETCH_TIMEOUT_MS) {
    EmbyImageLoader.load(url, RANDOM_LIBRARY_COVER_MAX_WIDTH)
  }
}

/** 预取封面的等待上限（毫秒）。 */
private const val COVER_PREFETCH_TIMEOUT_MS = 700L

@Composable
fun EmbyRandomLibraryDialog(
  name: String,
  itemCount: Int?,
  imageUrl: String?,
  icon: ImageVector,
  canReroll: Boolean,
  onReroll: () -> Unit,
  onEnter: () -> Unit,
  onDismissRequest: () -> Unit,
) {
  Dialog(
    onDismissRequest = onDismissRequest,
    // 关掉平台默认宽度（约 280dp）：封面横图需要更宽的比例才不显得局促
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier
        .padding(horizontal = 36.dp)
        .fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
      Column {
        EmbyImage(
          url = imageUrl,
          contentDescription = name,
          modifier = Modifier
            .fillMaxWidth()
            .height(140.dp),
          contentScale = ContentScale.Crop,
          placeholder = icon,
          // 与 prefetchRandomLibraryCover 保持同一个解码宽度：预取进来的位图可以直接复用
          maxWidth = RANDOM_LIBRARY_COVER_MAX_WIDTH,
        )
        Column(
          modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
        ) {
          Text(
            text = "抽到的是",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.outline,
          )
          Spacer(Modifier.height(4.dp))
          // 重抽时名字原地换掉，Crossfade 让「换了哪个」看得出来；
          // 高度按两行留足，长短库名来回切时弹层不会一涨一缩。
          Crossfade(targetState = name) { current ->
            Text(
              text = current,
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (itemCount != null) {
            Spacer(Modifier.height(2.dp))
            Text(
              text = "共 $itemCount 项",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.outline,
            )
          }
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (canReroll) {
            TextButton(onClick = onReroll) {
              Icon(
                imageVector = Icons.Default.Shuffle,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text("重抽")
            }
          }
          TextButton(onClick = onEnter) {
            Text("进入")
          }
        }
      }
    }
  }
}
