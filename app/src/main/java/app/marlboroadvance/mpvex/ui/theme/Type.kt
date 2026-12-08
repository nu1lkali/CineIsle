package app.marlboroadvance.mpvex.ui.theme

import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily

/**
 * 全局排版。
 *
 * 默认就是**系统字体**（`Typography()` 的出厂值），设置页里换字体时由
 * [typographyWith] 把 15 个文本样式统一换成用户选中的字族。
 *
 * ## 为什么统一替换 fontFamily、而不是只改 `bodyLarge`
 *
 * Compose 的 `Text` 不带 `style` 时走 `LocalTextStyle`，但标题、按钮、标签各自
 * 引用了 `titleLarge` / `labelLarge` 等不同槽位。只改一两个槽位的结果是
 * 「正文变了、标题还是系统字体」—— 混排比完全不换更难看。所以 15 个槽位一次改完。
 */
val AppTypography = Typography()

/**
 * 把默认排版里的每一个文本样式都换成 [family]。
 *
 * @param family null ⇒ 原样返回系统默认排版（不构造新对象，避免无意义的组合）
 */
fun typographyWith(family: FontFamily?): Typography {
  if (family == null) return AppTypography
  val base = AppTypography
  return Typography(
    displayLarge = base.displayLarge.copy(fontFamily = family),
    displayMedium = base.displayMedium.copy(fontFamily = family),
    displaySmall = base.displaySmall.copy(fontFamily = family),
    headlineLarge = base.headlineLarge.copy(fontFamily = family),
    headlineMedium = base.headlineMedium.copy(fontFamily = family),
    headlineSmall = base.headlineSmall.copy(fontFamily = family),
    titleLarge = base.titleLarge.copy(fontFamily = family),
    titleMedium = base.titleMedium.copy(fontFamily = family),
    titleSmall = base.titleSmall.copy(fontFamily = family),
    bodyLarge = base.bodyLarge.copy(fontFamily = family),
    bodyMedium = base.bodyMedium.copy(fontFamily = family),
    bodySmall = base.bodySmall.copy(fontFamily = family),
    labelLarge = base.labelLarge.copy(fontFamily = family),
    labelMedium = base.labelMedium.copy(fontFamily = family),
    labelSmall = base.labelSmall.copy(fontFamily = family),
  )
}

/**
 * 当前生效的字族；[key] 是偏好里存的 [AppFont.key]。
 *
 * ⚠️ 字体文件被删掉 / 没下载完时返回 null ⇒ 自动退回系统字体。
 * 这一步是**必须**的兜底：偏好值与磁盘状态可能不一致（用户清过数据、
 * 下载到一半退出），直接按偏好加载会在 `Typeface` 那层抛异常。
 */
@Composable
fun rememberAppFontFamily(
  context: Context,
  key: String?,
): FontFamily? {
  val font = AppFont.fromKey(key)
  if (!font.downloadable) return null
  // 文件大小参与 key：重新下载后字族缓存自然失效（详见 AppFontStore.loadFamily）
  val stamp =
    font.assets.joinToString("|") {
      val f = AppFontStore.fileFor(context, it)
      "${f.length()}:${f.lastModified()}"
    }
  return remember(font, stamp) { AppFontStore.loadFamily(context, font) }
}
