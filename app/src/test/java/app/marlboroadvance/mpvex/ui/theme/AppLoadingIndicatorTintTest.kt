package app.marlboroadvance.mpvex.ui.theme

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 守着「所有 [AppLoadingIndicator] 调用点都必须传 `tint`」这条约定。
 *
 * ## 为什么需要这个测试
 * v379 修过一个让用户一眼就看出不对的问题：同一次启动里，播放器上的加载层是白的，
 * 列表页 / 详情页 / 弹窗里却是**绿色**的恐龙。根因不是谁改了颜色，而是
 * `AppLoadingIndicator` 的 `tint == null` 会走「Lottie 原色」分支 ——
 * yamby 那批动画 json 里的填充色本身就是绿的。
 *
 * 后来逐个补齐了十九处，但这是个**结构性**问题：新增一个加载态时很容易又忘。
 * 编译期不会报错、真机上也只在那个页面才看得见，靠人工 review 不可靠。
 * ⇒ 用一个源码扫描测试把它钉住。
 *
 * ## 为什么扫源码而不是靠反射
 * 这是**调用约定**，不是运行时行为：`tint` 有没有传在字节码里看不出来（有默认值的参数
 * 会被省略成默认值），但源码里一定写着。所以直接读 `src/main` 下的 kt 文件。
 *
 * ### 允许的例外
 * 只有 `tint = null` 是**显式**写出时才放行 —— 那种情况说明作者确实要原色，
 * 与「忘了传」在源码上是可区分的。
 */
class AppLoadingIndicatorTintTest {

  /** 从当前工作目录逐级向上找 `src/main/java`（Gradle 单测的 cwd 通常是 `app/`）。 */
  private fun mainSourcesDir(): File {
    var probe: File? = File("").absoluteFile
    while (probe != null) {
      val direct = File(probe, "src/main/java")
      if (direct.isDirectory) return direct
      val nested = File(probe, "app/src/main/java")
      if (nested.isDirectory) return nested
      probe = probe.parentFile
    }
    fail("找不到 src/main/java，测试环境工作目录异常")
    error("unreachable")
  }

  @Test
  fun `every AppLoadingIndicator call site passes an explicit tint`() {
    val root = mainSourcesDir()
    val offenders = mutableListOf<String>()

    root.walkTopDown()
      .filter { it.isFile && it.extension == "kt" }
      .forEach { file ->
        val lines = file.readLines()
        var i = 0
        while (i < lines.size) {
          val line = lines[i]
          // 跳过函数自身的声明
          if (!line.contains("AppLoadingIndicator(") || line.contains("fun AppLoadingIndicator")) {
            i++
            continue
          }
          // 收整个调用块（按圆括号平衡），跨行写的也要看全
          val block = StringBuilder()
          var depth = 0
          var started = false
          var j = i
          while (j < lines.size) {
            val seg = lines[j]
            block.append(seg).append('\n')
            depth += seg.count { it == '(' } - seg.count { it == ')' }
            if ('(' in seg) started = true
            if (started && depth <= 0) break
            j++
          }
          val text = block.toString()
          // 显式 tint = null 视为「确实要原色」，放行
          val hasTint = Regex("""\btint\s*=""").containsMatchIn(text)
          if (!hasTint) {
            val rel = file.absolutePath.substringAfter("src/main/java/")
            offenders += "$rel:${i + 1}  ${text.trim().lineSequence().first()}"
          }
          i = j + 1
        }
      }

    assertTrue(
      "以下 AppLoadingIndicator 调用没有传 tint（会显示成 Lottie 原色，通常是绿色）：\n" +
        offenders.joinToString("\n"),
      offenders.isEmpty(),
    )
  }
}
