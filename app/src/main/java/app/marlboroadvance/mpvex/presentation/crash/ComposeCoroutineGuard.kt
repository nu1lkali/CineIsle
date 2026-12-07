// `WindowRecomposerPolicy` / `WindowRecomposerFactory` / `createLifecycleAwareWindowRecomposer`
// 都标了 `@InternalComposeUiApi`（Compose 用来在 ui 模块之间共享的「不保证兼容」位）。
// 这里显式 opt-in：不做的话编译期就报错；做了之后若哪天 API 变了，会在 `install()` 里
// 被 runCatching 接住并退回默认工厂，不会静默改变行为。
@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package app.marlboroadvance.mpvex.presentation.crash

import android.util.Log
import android.view.View
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.platform.WindowRecomposerFactory
import androidx.compose.ui.platform.WindowRecomposerPolicy
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import app.marlboroadvance.mpvex.domain.emby.EmbyApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import java.io.IOException

/**
 * 组合作用域（`LaunchedEffect` / `rememberCoroutineScope().launch`）的协程异常兜底。
 *
 * ## 为什么需要这一层
 *
 * 界面上的绝大多数数据都是「组合体起一个协程 → 等 Emby 的挂起函数 → 写状态」。
 * 这类协程挂在 **Recomposer 的效果作业**下，本身没有 `CoroutineExceptionHandler`；
 * 只要协程体抛出一个非 `CancellationException`，kotlinx 就直接把异常交给
 * `Thread.uncaughtExceptionHandler` —— 也就是 [GlobalExceptionHandler]，它会
 * 拉起崩溃页并 `exitProcess(0)`。于是「服务器连不上」这种纯环境问题，
 * 表现成了一次**应用崩溃 + 进程重启**。
 *
 * 现场日志（v4044）就是这条链路：
 * ```
 * java.net.SocketTimeoutException: failed to connect to /<host> (port 8097) ... after 15000ms
 *   Suppressed: kotlinx.coroutines.internal.DiagnosticCoroutineContextException:
 *     [MotionDurationScaleImpl, BroadcastFrameClock, StandaloneCoroutine{Cancelling}, AndroidUiDispatcher]
 * ```
 * 那段 `Suppressed` 是 kotlinx 在「上下文里找不到处理器、只能上报给全局」时才追加的，
 * 而上下文里的四个元素正好是 Compose 组合作用域的标配 —— 可以直接判定：
 * **是某个界面协程 await 网络失败后没人接，走到了全局崩溃处理**。
 *
 * 网络层本身的行为是对的：[app.marlboroadvance.mpvex.domain.emby.EmbyHttp] 的
 * 重试拦截器按「连接 / 5xx / 401」重试 3 次后把 `IOException` 原样抛出，让上层决定
 * 怎么提示。问题只在调用侧：全工程有 20 余处「事件回调里 `scope.launch { 直接 await }`」
 * 没有 `try/catch`，逐个补容易漏（新代码还会再写出来），而漏一个就等于留一条崩溃路径。
 *
 * ## 做法
 *
 * 换掉 Compose 的 `WindowRecomposerFactory`，在它构造 Recomposer 时往
 * `effectCoroutineContext` 里塞一个 [CoroutineExceptionHandler]。组合作用域的协程都从
 * 这个上下文派生，于是它们失败的异常会先进到这里，而不是直接进全局处理器。
 *
 * 处理器只**吞掉「远端/环境类失败」**（见 [isRemoteOrEnvironmentFailure]）：
 * `IOException` 一族（连不上、超时、DNS、TLS）与 [EmbyApiException]（服务端返回了错误码）。
 * 其余异常原样抛出，仍然走 [GlobalExceptionHandler] 弹崩溃页 —— 代码 bug 不会被这层掩盖。
 *
 * ## 边界
 *
 * - 只影响 Compose 组合作用域。`viewModelScope` / `Application` 级协程不经过这里，
 *   它们的异常语义保持不变。
 * - 被吞掉的那条协程就地终止：它后面写状态的语句不再执行，界面可能停在加载态。
 *   这是刻意的取舍 —— **宁可少一次界面更新，也不要整个进程重启**。
 * - 用的是 Compose 的 internal 工具位（`WindowRecomposerPolicy.setFactory`）。
 *   安装失败时退回默认工厂，行为与安装前完全一致，不会因此起不来。
 */
internal object ComposeCoroutineGuard {
  private const val TAG = "ComposeGuard"

  /** 单条失败日志最多带多少字符的堆栈：这类失败可能成串出现，别把 logcat 刷满。 */
  private const val MAX_STACK_CHARS = 1600

  /**
   * 装到 `App.onCreate`（必须在任何 `setContent` 之前）。
   *
   * @return 是否成功接管
   */
  fun install(): Boolean {
    val installed = runCatching {
      WindowRecomposerPolicy.setFactory(GuardedRecomposerFactory)
    }.onFailure {
      Log.w(TAG, "接管 Recomposer 失败，退回默认工厂（崩溃行为不变）", it)
      runCatching { WindowRecomposerPolicy.setFactory(WindowRecomposerFactory.LifecycleAware) }
    }.isSuccess
    if (installed) Log.i(TAG, "installed")
    return installed
  }

  /**
   * 与 `WindowRecomposerFactory.LifecycleAware` 等价的工厂，只多带一个异常处理器。
   *
   * `createLifecycleAwareWindowRecomposer` 会在这份 context 之上补
   * `AndroidUiDispatcher` / `PausableMonotonicFrameClock` / `MotionDurationScale`，
   * 再交给 `Recomposer`，所以行为与默认路径一致；两者的键互不冲突，处理器会被保留。
   */
  private object GuardedRecomposerFactory : WindowRecomposerFactory {
    override fun createRecomposer(rootView: View): Recomposer =
      rootView.createLifecycleAwareWindowRecomposer(
        coroutineContext = RemoteFailureTolerantHandler,
      ) ?: WindowRecomposerFactory.LifecycleAware.createRecomposer(rootView)
  }

  private val RemoteFailureTolerantHandler =
    CoroutineExceptionHandler { _, throwable ->
      // 取消不是失败：组合体被销毁时正常会有，别记也别拦。
      if (throwable is CancellationException) return@CoroutineExceptionHandler

      // 组合作用域退场竞态：切 tab / 切筛选 / 页面弹出时，旧作用域刚被取消、
      // 新作用域还没建立，中间一次 launch 抛 LeftCompositionCancellationException。
      // 它的语义就是「这次 UI 副作用已经没人要了」，与取消同类，不该弹崩溃页。
      if (throwable.isCompositionLifecycleRace()) {
        Log.d(TAG, "已忽略组合作用域退场竞态：${throwable.javaClass.simpleName}")
        return@CoroutineExceptionHandler
      }

      if (!throwable.isRemoteOrEnvironmentFailure()) {
        // 真 bug：抛出去，交给系统 → GlobalExceptionHandler，崩溃页与上报保持不变。
        throw throwable
      }
      Log.w(
        TAG,
        "已拦截组合作用域内的远端失败（不崩进程）：" +
          "${throwable.javaClass.simpleName}: ${throwable.message}\n" +
          throwable.stackTraceToString().take(MAX_STACK_CHARS),
      )
    }

  /**
   * 是否为「组合作用域已经离开」的生命周期竞态。
   *
   * 不直接引用异常类型：该类在不同 Compose 版本里可见性变过，改成按类名 + 固定文案判定，
   * 并且只认这一个特定异常，其他 `IllegalStateException` 仍照常抛给崩溃页。
   */
  internal fun Throwable.isCompositionLifecycleRace(): Boolean {
    var current: Throwable? = this
    var depth = 0
    while (current != null && depth < 8) {
      val name = current.javaClass.name
      if (name == "androidx.compose.runtime.LeftCompositionCancellationException" ||
        name.endsWith(".LeftCompositionCancellationException")
      ) return true
      if (current is IllegalStateException &&
        current.message?.contains("coroutine scope left the composition", ignoreCase = true) == true
      ) return true
      current = current.cause
      depth++
    }
    return false
  }

  /**
   * 这次失败是不是「服务器/网络环境导致、重试也无解」的那一类。
   *
   * 判据只看类型与 cause 链，不看 message（各厂商的 `IOException` 文案不统一）：
   * - [IOException]：`SocketTimeoutException` / `ConnectException` / `UnknownHostException` /
   *   `SocketException` / `SSLException` / `InterruptedIOException` 全是它的子类，
   *   OkHttp 的调用超时也以 `InterruptedIOException` 收尾；
   * - [EmbyApiException]：服务端**应答了**但状态码不对（401/403/5xx…），属于可预期的结果。
   */
  private fun Throwable.isRemoteOrEnvironmentFailure(): Boolean {
    var current: Throwable? = this
    var depth = 0
    // cause 链可能有环（自引用或互相引用），限制深度兜底
    while (current != null && depth < 8) {
      if (current is IOException || current is EmbyApiException) return true
      current = current.cause
      depth++
    }
    return false
  }
}
