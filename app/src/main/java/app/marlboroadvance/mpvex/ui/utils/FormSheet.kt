package app.marlboroadvance.mpvex.ui.utils

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 含输入框的底部抽屉：项目自己的表单外壳。
 *
 * ## 为什么不用 `ModalBottomSheet`
 *
 * M3 抽屉的位置是**锚点**算出来的（`SheetDefaults.kt` 每帧按 `fullHeight - sheetSize.height`
 * 重算 `DraggableAnchors`），锚点一变就**直接吸附**，没有任何过渡。而键盘弹起会改变
 * `fullHeight`，内容默认的 `contentWindowInsets` 又含 IME，切输入框还可能换键盘布局 ——
 * 每一次 IME 尺寸变化都会触发一次吸附，于是：
 *
 * - 抽屉整体「啪」地跳一下；
 * - 吸附正好落在手指按下与抬起之间时，这次点击被判成移动取消 ⇒ **输入框点不动**，
 *   得再点一次。
 *
 * 只把内边距算对解决不了第二类问题：只要位置还由锚点决定，IME 一变就会吸附。
 *
 * ## 这条外壳的原则
 *
 * 1. **谁的高度谁负责，且只算一次**：抽屉整体吃 `imePadding()`（与 M3 自己
 *    `Box(fillMaxSize().imePadding())` 同口径），键盘弹起即把表面顶到键盘上沿；
 *    表面内部只再让开导航栏 —— 不重复计算 IME，否则就是 M3 `modalWindowInsets`
 *    那种「一块键盘扣两次」。
 * 2. **不自造过渡**：IME inset 由系统逐帧下发（API 30+ 的 insets 动画），直接跟随即可
 *    与键盘严丝合缝；自己再套一段 tween 只会两套动画打架，表现为抽屉先悬空、再慢慢掉下来。
 * 3. **表面贴到窗口底**：外层的底部内边距一旦等于导航栏高度，抽屉就停在导航栏上方，
 *    底下漏出一条能看到遮罩后内容的缝。所以 inset 打在**表面内部的内容**上，表面本身铺满到底。
 * 4. **窗口不再被二次处理**：`decorFitsSystemWindows = false` + 全屏宽度，
 *    Compose 会把窗口软输入模式设成 `SOFT_INPUT_ADJUST_NOTHING`（S+），
 *    系统不会再 resize / pan 一次去和我们算的内边距叠加。
 * 5. **高度天然有界**：抽屉被父级 `maxHeight` 钳住，内容自己滚（`verticalScroll` /
 *    `LazyColumn`），永不出屏，也不会把输入框顶到键盘后面。
 *
 * ## 关闭方式
 *
 * 遮罩、返回键、抽屉自己的「取消」/「确定」按钮，以及**从顶部拖拽条下拉**
 * （拖动只挂在拖拽条那一条上，不和内容滚动抢手势）。表单里常留着半截输入，
 * 所以不做「整张下滑关闭」：手指在输入框区域往上划是在滚表单，不该顺手把表单关掉。
 *
 * ## 用法
 *
 * ```kotlin
 * FormSheet(onDismissRequest = onDismiss) {
 *   Column(Modifier.fillMaxWidth().padding(16.dp)) { … }
 * }
 * ```
 */
private const val ENTER_MS = 220
private const val EXIT_MS = 180

@Composable
fun FormSheet(
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  shape: Shape = BottomSheetDefaults.ExpandedShape,
  containerColor: Color = BottomSheetDefaults.ContainerColor,
  contentColor: Color = contentColorFor(containerColor),
  scrimColor: Color = Color.Black.copy(alpha = 0.32f),
  dragHandle: (@Composable () -> Unit)? = { BottomSheetDefaults.DragHandle() },
  content: @Composable ColumnScope.() -> Unit,
) {
  var closing by remember { mutableStateOf(false) }
  val visible = !closing
  val view = LocalView.current
  val scope = rememberCoroutineScope()
  val dragOffset = remember { Animatable(0f) }
  var sheetHeightPx by remember { mutableFloatStateOf(0f) }
  val dismissThresholdPx = with(LocalDensity.current) { 96.dp.toPx() }

  DisposableEffect(view) {
    // 系统那层 dim 关掉：遮罩由下面的 Box 画，才能跟着进场 / 退场一起淡。
    // insets 与软输入模式交给 Compose（decorFitsSystemWindows=false 时的既定行为），
    // 这里再设一遍只会有「两套状态谁覆盖谁」的隐患。
    (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
    onDispose { }
  }

  // 退出动画放完再真正摘掉这层抽屉
  LaunchedEffect(closing) {
    if (closing) {
      delay(EXIT_MS.toLong())
      onDismissRequest()
    }
  }

  Dialog(
    onDismissRequest = { closing = true },
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
      ),
  ) {
    val scrimAlpha by animateFloatAsState(
      targetValue = if (visible) 1f else 0f,
      animationSpec = tween(EXIT_MS),
      label = "formSheetScrim",
    )

    // 键盘与导航栏不再由这里算：系统把 IME inset 逐帧下发（API 30+ 的 insets 动画），
    // 抽屉只要直接吃这个 inset，就跟键盘严丝合缝。自己再写一段 tween 只会两套动画打架 ——
    // 键盘已经起落完了，内边距还在慢慢追，看起来就是「从上面掉下来」。
    Box(modifier = modifier.fillMaxSize()) {
      // 遮罩铺满整屏（含状态栏与键盘区域），点一下关
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .background(scrimColor.copy(alpha = scrimColor.alpha * scrimAlpha))
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) { closing = true },
      )

      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            // 整个抽屉跟着键盘上抬，表面底边始终压在键盘上沿 —— 与 M3 自己的
            // `Box(fillMaxSize().imePadding())` 同口径。这里不做任何自定义过渡：
            // IME inset 由系统逐帧下发，抽屉自然与键盘同步，不会滞后「掉下来」。
            .imePadding(),
        verticalArrangement = Arrangement.Bottom,
      ) {
        AnimatedVisibility(
          visible = visible,
          enter = slideInVertically(tween(ENTER_MS)) { it } + fadeIn(tween(ENTER_MS)),
          exit = slideOutVertically(tween(EXIT_MS)) { it } + fadeOut(tween(EXIT_MS)),
        ) {
          Surface(
            modifier =
              Modifier
                .fillMaxWidth()
                .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                .graphicsLayer { translationY = dragOffset.value },
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
          ) {
            Column(
              modifier =
                // 表面一直铺到窗口最底，内容只让开导航栏/手势条：
                // 键盘那块高度已经由外层 imePadding 整个抬起来了，这里再算一次 IME
                // 就是重复内边距（M3 的 modalWindowInsets 正是这么多扣一次）。
                Modifier.windowInsetsPadding(
                  WindowInsets.navigationBars.only(WindowInsetsSides.Bottom),
                ),
            ) {
              if (dragHandle != null) {
                // 拖拽只挂在顶部这一条上：内容区的上下滑动是滚表单，不该顺手把抽屉拖走
                Box(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .pointerInput(Unit) {
                        detectVerticalDragGestures(
                          onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                              dragOffset.snapTo((dragOffset.value + dragAmount).coerceAtLeast(0f))
                            }
                          },
                          onDragEnd = {
                            scope.launch {
                              if (dragOffset.value > dismissThresholdPx) {
                                dragOffset.animateTo(
                                  targetValue = sheetHeightPx.coerceAtLeast(1f),
                                  animationSpec = tween(EXIT_MS),
                                )
                                onDismissRequest()
                              } else {
                                dragOffset.animateTo(0f, spring())
                              }
                            }
                          },
                          onDragCancel = { scope.launch { dragOffset.animateTo(0f, spring()) } },
                        )
                      },
                  // 默认拖拽条只有 32dp 宽，必须由这一层居中：
                  // M3 的 ModalBottomSheet 就是在同样的位置做了一次水平居中。
                  contentAlignment = Alignment.Center,
                ) {
                  dragHandle()
                }
              }
              content()
            }
          }
        }
      }
    }
  }
}

/** 键盘是否可见。抽屉窗口同样能收到 IME inset，判断口径与 Activity 一致。 */
@Composable
fun isFormSheetImeVisible(): Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0
