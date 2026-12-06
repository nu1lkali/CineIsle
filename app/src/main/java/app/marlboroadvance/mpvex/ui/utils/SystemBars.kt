package app.marlboroadvance.mpvex.ui.utils

import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowInsetsControllerCompat

/**
 * 系统栏的**唯一**口径：底色恒透明（沉浸式），只切换图标明暗。
 *
 * ## 为什么要有这个文件
 *
 * 之前四个 Activity（主页、媒体信息、分享上传、崩溃页）各自在 `setContent` 的
 * **组合体内**写同一段：
 *
 * ```
 * enableEdgeToEdge(SystemBarStyle.auto(lightScrim = Color.White.toArgb(), ...))
 * ```
 *
 * 这段写法有三个问题，叠起来就是用户报的「从最近任务回来时顶部先显示一层主题色、
 * 随后才变成沉浸式」：
 *
 * 1. **写在组合体里** ⇒ 每次重排都会重新执行，每次都改写一次窗口的 `statusBarColor`，
 *    系统跟着重新下发一遍窗口外观；
 * 2. `lightScrim = Color.White` ⇒ 浅色主题下状态栏是一条**不透明色带**，页面内容顶不到
 *    物理边缘，与「沉浸式」正好相反；
 * 3. 窗口一旦因别的原因重新布局（例如清 `FLAG_SECURE`、从最近任务回到前台），那一帧
 *    先露出来的就是这条色带 —— 随后才被页面自己的内容盖住。
 *
 * ## 现在的分工
 *
 * - **底色**：交给主题。`themes.xml` 里 `android:statusBarColor = transparent`，
 *   窗口重建 / re-attach 之后系统回到的也是这个值，不存在中间帧。
 * - **图标明暗**：由应用自己的深浅色决定（用户在设置里可以把应用单独设成深色，
 *   系统仍是浅色）。只在深浅色**变化时**下发一次，恢复前台不会重复下发。
 *
 * ⚠️ 新增 Activity 请直接调这两个方法，不要再手写 `SystemBarStyle.auto(...)`。
 */

/** 边到边 + 系统栏全透明。放在 `onCreate`（`setContent` 之前）调用一次。 */
fun ComponentActivity.enableTransparentSystemBars() {
  enableEdgeToEdge()
}

/**
 * 系统栏图标明暗。
 *
 * @param isDark 应用当前是否处于深色主题。深色底配浅色图标，浅色底配深色图标。
 */
fun ComponentActivity.syncSystemBarIconAppearance(isDark: Boolean) {
  WindowInsetsControllerCompat(window, window.decorView).apply {
    isAppearanceLightStatusBars = !isDark
    isAppearanceLightNavigationBars = !isDark
  }
}
