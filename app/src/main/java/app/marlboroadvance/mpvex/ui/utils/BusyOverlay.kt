package app.marlboroadvance.mpvex.ui.utils

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import app.marlboroadvance.mpvex.ui.theme.AppLoadingIndicator

/**
 * 「正在打开」整页遮罩：跨页拉起播放器 / 视界流期间压住整个界面。
 *
 * ## 为什么是一个 `Dialog`，而不是页面里的一个 `Box`
 *
 * 页面内的 `Box(fillMaxSize())` 只盖得住**内容区**：顶栏、工具栏（随机播放按钮就在里面）、
 * 搜索框，以及宿主页面的底部页签都不在它的范围内。起播要等几百毫秒到几秒（递归取数 +
 * 起播前那次短探活），这段时间里这些区域仍然可点 —— 轻则连点两下压出两层播放页，
 * 重则直接切了页签，把正在起播的那份组合撤掉。
 *
 * `Dialog` 是**独立窗口**，铺满整屏且不把触摸透给下面的 Activity，所以一次就把
 * 「全屏覆盖 + 吞掉所有输入」两件事同时解决，也不必去改宿主页面的布局层级。
 *
 * ## 几条刻意的取舍
 *
 * 1. **不压暗、不绘底色**：与网络位置、详情页那一层同一个观感（纯动画），
 *    窗口自带的 dim 用 `setDimAmount(0f)` 关掉。
 * 2. **不可取消**：返回键与点击外部都不关。此时确实有活正在干，关掉只会让用户
 *    看到「什么都没发生」，然后重复点击。
 * 3. **显式吞手势**：除了窗口隔离，本层再把所有 pointer 事件消费掉 ——
 *    「按下不抬」的拖动是唯一可能绕过窗口隔离的路径。
 * 4. **尺寸走 [AppLoadingIndicator] 的 `size` 参数**：缩放设置（外观 → 加载动画）
 *    只对那条路径生效，`Modifier.size` 不走缩放。
 *
 * ## 什么时候该撤
 *
 * 由调用方决定，但「拉起另一个 Activity」的场景**不能**在 `startActivity` 返回时撤：
 * 那一刻新页面还没画上来，撤掉会露出「列表 → 播放器淡入」的空窗。正确口径是等宿主
 * `ON_STOP`（已被完全盖住），见 `EmbyLibraryScreen` 里的 `randomLaunching`。
 */
@Composable
fun BusyOverlay(
  visible: Boolean,
  modifier: Modifier = Modifier,
  size: Dp = 96.dp,
  tint: Color = Color.White,
) {
  if (!visible) return

  Dialog(
    // 有意空实现：本层不是「可关闭的弹窗」，只是挡住输入。
    onDismissRequest = { },
    properties =
      DialogProperties(
        dismissOnBackPress = false,
        dismissOnClickOutside = false,
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
      ),
  ) {
    // 默认 dim 会把下面的内容压暗，与项目里其它「正在打开」层不一致。
    val view = LocalView.current
    DisposableEffect(view) {
      (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
      onDispose { }
    }

    Box(
      modifier =
        modifier
          .fillMaxSize()
          .pointerInput(Unit) {
            awaitPointerEventScope {
              while (true) {
                awaitPointerEvent().changes.forEach { it.consume() }
              }
            }
          },
      contentAlignment = Alignment.Center,
    ) {
      AppLoadingIndicator(size = size, tint = tint)
    }
  }
}
