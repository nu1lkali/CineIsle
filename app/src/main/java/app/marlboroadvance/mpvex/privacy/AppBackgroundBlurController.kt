package app.marlboroadvance.mpvex.privacy

import android.app.Activity
import android.app.Application
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import app.marlboroadvance.mpvex.preferences.PrivacyPreferences
import java.util.WeakHashMap

/**
 * 应用离开前台时的画面保护（最近任务 / 切到别的应用 / 回桌面）。
 *
 * ## 触发顺序：先 `onUserLeaveHint`，再「窗口失焦」，最后 `onPause`
 *
 * 三者都保留，谁先到谁动手（[obscure] 幂等）；这是能做到的最早组合。
 *
 * - **`onUserLeaveHint`**：系统在「用户要走了」这一判断成立时下发，早于 `onPause`。
 *   本项目播放页的自动小窗就挂在这条回调上（`setAutoEnterEnabled` 的小窗动画要跟着
 *   上划手势走，晚一帧就对不上），所以它确实落在于手势开始附近，而不是手势结束。
 * - **窗口失焦**：系统启动上划动画时会做两件事 —— 把应用窗口的表面交给桌面做缩放，
 *   把输入焦点交给桌面（桌面要接手后续手势）。`onWindowFocusChanged(false)` 落在这一帧。
 * - **`onPause` / `onStop`**：兜底。个别 ROM 上划时不转移焦点、也不提前下发
 *   `onUserLeaveHint`，此时行为退回「手势结束后遮挡」，不会比之前更差。
 *
 * ## 为什么不能直接监听手指
 *
 * 上划进最近任务是**系统手势**：手指落在底部手势区，事件由桌面的输入消费者接管，应用
 * 窗口连一个触摸事件都收不到。下面这些路都不通：
 *
 * - `dispatchTouchEvent` / `onTouchListener` 抓 `ACTION_DOWN` —— 事件根本不进来；
 * - `setSystemGestureExclusionRects` —— 系统手势区（尤其底部上滑）不允许应用排除；
 * - [WindowInsets.Type.systemGestures] —— 只能读到「哪条边被系统保留」，没有「手势开始」
 *   回调；
 * - `WindowInsetsAnimationCompat` —— 只覆盖输入法、系统栏显隐这类 inset 动画；
 * - Predictive Back（`OnBackAnimationCallback`）—— 只服务**返回**手势，与底部上滑不是
 *   同一套手势。
 *
 * ## 状态机
 *
 * ```
 * NORMAL ──(底部手势区按下)──▶ GESTURE_POSSIBLE
 *   ▲                                │
 *   │                                ├──(系统接管 / 失焦 / 离开提示)──▶ BLUR_ACTIVE
 *   └──────(焦点回来)────────────────┘                                   │
 *                                          BACKGROUND ◀──(onPause/onStop)─┘
 *                                              │
 *                            NORMAL ◀── RESTORING ──(onStart)
 * ```
 *
 * 所有入口幂等：焦点、`onPause`、`onStop` 会连着来，[obscure] 只在 NORMAL 时动视图，
 * [reveal] 只在真盖过东西时撤，重复调用不会来回加/清。
 *
 * ## 失焦不等于离开：五类过滤
 *
 * 对话框、底部弹层、下拉菜单都是独立窗口，一出现就把 Activity 窗口的焦点抢走。判据见
 * [shouldIgnoreFocusLoss]：它们由本窗口内刚落下的那一下点击触发，而上划手势不产生本窗口
 * 的任何输入事件。
 *
 * ## 渲染
 *
 * 普通页面：Android 12+ 给 DecorView 上 `RenderEffect` 高斯模糊，再叠一层很淡的主题
 * 底色；12 以下没有 `RenderEffect`，退回不透明遮挡。两者都只动视图层，不碰窗口标志 ——
 * 回前台撤掉只是「一帧重绘」，不触发 relayout（那正是状态栏跳变的来源）。
 *
 * 遮挡层在 `onResume` 就预挂到 DecorView（`alpha = 0`、不可点击、不参与无障碍），触发时
 * 只翻 alpha：省掉一次 `addView` 带来的 measure/layout 遍历。**没有淡入动画** —— 手势里
 * 多一帧的渐变就是多一帧的暴露。
 *
 * 视频页面（播放器 / 视界流的 mpv 分支）：画面在 `SurfaceView` 的独立图层里，
 * `RenderEffect` 只能模糊窗口自己的渲染结果，糊不到那个图层，所以这一段走 `FLAG_SECURE`。
 * 该标志不影响本机显示，因此小窗与播放都不受影响。
 *
 * ## 与其它功能的分工
 *
 * - **画中画**：Activity 已暂停但仍可见，遮挡等于把正在播的小窗糊掉 ⇒ 一律跳过。
 *   自动小窗只发生在视频页，而视频页走的是不影响显示的标志，所以不会被这里糊住。
 * - **分屏 / 自由窗口**：焦点跑到另一侧时本窗口仍在屏幕上，糊掉是 bug ⇒ 一律跳过。
 * - **后台播放**：解码与音频在播放器 / 服务里，遮挡只是视图层的一层东西，不碰播放。
 * - **应用锁**（`AppLockGate`）：那边管「回到前台要不要重新验证」，与这里互不替代。
 */
object AppBackgroundBlurController {

  /** 保护层状态。对外只读，真实迁移在 [obscure] / [reveal] 里完成。 */
  enum class State {
    /** 正常显示。 */
    NORMAL,

    /** 手指按在系统手势区（应用收到了这一下），这次手势可能被系统接走。 */
    GESTURE_POSSIBLE,

    /** 画面已被遮挡（模糊 / 遮挡层 / 窗口不可截取）。 */
    BLUR_ACTIVE,

    /** 已确认进入后台（`onPause` / `onStop` 之后）。 */
    BACKGROUND,

    /** 正在撤除遮挡。 */
    RESTORING,
  }

  private const val TAG = "AppBlur"

  /**
   * 触发时机打点。
   *
   * 保留在 release 里：真机上「为什么还是慢」只能靠这三个时间戳判断是哪个信号先到 ——
   * `adb logcat -s AppBlur`。一行一次，不是周期日志。
   */
  private const val LOG_TIMING = true

  /** 遮挡视图的标记，用于同一窗口复用同一层。 */
  private const val COVER_TAG = "mpvex_privacy_curtain"

  /**
   * 模糊半径（dp）。
   *
   * 26dp 在手机尺寸上足以抹掉文字与海报轮廓，又不会糊成一团看不出层次的颜色 ——
   * 观感是「磨砂玻璃后面还有东西」，而不是一块纯色。
   */
  private const val BLUR_RADIUS_DP = 26f

  /** 模糊之上再压一层很轻的主题背景色，避免大块亮色区域还能读出排版。 */
  private const val SCRIM_ALPHA = 0x3D

  /**
   * 焦点丢失前多久内本窗口有过抬手，就认定「这次失焦是自己弹出来的窗口抢走的」。
   *
   * 对话框、底部弹层、下拉菜单几乎都由用户刚落下的那一下点击触发（一帧到几帧内），
   * 而上划进最近任务不产生本窗口的任何输入事件 —— 用这条时间差把两者分开。
   */
  private const val SUPPRESS_AFTER_TOUCH_MS = 350L

  /**
   * 焦点丢失前多久内本窗口有过按键，就把这次失焦让给 `onPause` 处理。
   *
   * 按音量键会调起系统音量浮层，浮层出现时焦点可能短暂离开应用窗口；播放页在这里走的是
   * 窗口标志那条路，反复加/清会闪黑 —— 宁可晚一档，也不要按键时黑一下。
   */
  private const val SUPPRESS_AFTER_KEY_MS = 250L

  /**
   * 底部手势区按下后，判定「系统接管了这次手势」的有效期。
   *
   * 只在少数机型上应用能收到手势区里的触摸；一旦系统随后把这次手势接走（`ACTION_CANCEL`），
   * 紧随其后的失焦必须照常遮挡，不能被「刚抬手」的规则吃掉。
   */
  private const val SYSTEM_TAKEOVER_WINDOW_MS = 600L

  /** 每个 Activity 一份窗口状态；Activity 销毁后条目自动消失。 */
  private val sessions = WeakHashMap<Activity, Session>()

  /** 装一次即可，重复调用会重复注册生命周期回调。 */
  fun install(
    app: Application,
    prefs: PrivacyPreferences,
  ) {
    app.registerActivityLifecycleCallbacks(
      object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(
          activity: Activity,
          savedInstanceState: Bundle?,
        ) {
          // Android 13+ 的「最近任务不留快照」开关随 Activity 走
          sync(activity, prefs)
        }

        override fun onActivityStarted(activity: Activity) {
          // 回到可见状态：**尽早**撤掉遮挡，第一帧就是正常画面
          reveal(sessionOf(activity, prefs))
        }

        override fun onActivityResumed(activity: Activity) {
          val session = sessionOf(activity, prefs)
          // 用户可能刚在设置里关掉开关，此时不该等到下次启动才恢复系统开关
          sync(activity, prefs)
          attach(session)
          reveal(session)
        }

        override fun onActivityPaused(activity: Activity) {
          val session = sessionOf(activity, prefs)
          if (activity.isInPictureInPictureMode) {
            // 进了小窗：Activity 仍可见，把它糊上等于把小窗糊掉
            reveal(session)
          } else {
            obscure(session, fromLifecycle = true)
          }
        }

        override fun onActivityStopped(activity: Activity) {
          obscure(sessionOf(activity, prefs), fromLifecycle = true)
        }

        override fun onActivitySaveInstanceState(
          activity: Activity,
          outState: Bundle,
        ) = Unit

        override fun onActivityDestroyed(activity: Activity) {
          sessions.remove(activity)
        }
      },
    )
  }

  /**
   * 由各 Activity 的 `onUserLeaveHint()` 转发进来。
   *
   * 这是**最早**的「用户要走了」信号：系统在判定用户即将离开的瞬间下发，早于 `onPause`，
   * 也常常早于窗口失焦。本项目播放页的自动小窗就靠它跟上手势，可作为「它落得很早」的旁证。
   *
   * 只对系统级与视图层生效，不影响返回键、应用内跳转：那些路径根本不会触发这条回调。
   */
  fun onUserLeaveHint(activity: Activity) {
    val session = sessions[activity] ?: return
    if (LOG_TIMING) Log.d(TAG, "leaveHint @${SystemClock.uptimeMillis()}")
    obscure(session, fromLifecycle = false)
  }

  /**
   * 把「最近任务不留快照」的系统开关同步到指定 Activity。
   *
   * 设置页切换开关时立即调用，避免「Android 13+ 上要等下一次 onResume 才生效」。
   * 只有系统级开关，不涉及窗口标志 —— 低版本无需处理。
   */
  fun sync(
    activity: Activity,
    prefs: PrivacyPreferences,
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    runCatching { activity.setRecentsScreenshotEnabled(!prefs.hideInRecents.get()) }
  }

  /** 当前状态，供调试与真机验证读取。 */
  fun stateOf(activity: Activity): State = sessions[activity]?.state ?: State.NORMAL

  // ── 安装 ────────────────────────────────────────────────────────────────

  private fun sessionOf(
    activity: Activity,
    prefs: PrivacyPreferences,
  ): Session = sessions.getOrPut(activity) { Session(activity, prefs) }

  /**
   * 给窗口装上「失焦回调 + 输入时刻记账 + 预挂遮挡层」。
   *
   * 幂等：同一窗口只装一次。转屏 / 深浅色切换会换一个窗口，此时是新 Activity 实例，
   * 自然重新装一遍。
   */
  private fun attach(session: Session) {
    val window = session.activity.window ?: return
    val decor = window.decorView ?: return

    session.decor = decor
    if (session.blurRadius == 0f) {
      session.blurRadius = BLUR_RADIUS_DP * decor.resources.displayMetrics.density
    }
    if (session.bottomBandPx == 0) {
      session.bottomBandPx = bottomGestureBand(session.activity)
    }
    // 页面结构变了（换片、进出全屏），下次触发时重新判一次有没有视频图层
    session.hasVideo = null

    // 预挂遮挡层：触发时只翻 alpha，不再 addView（那是一次 measure/layout 遍历）
    ensureOverlay(session)

    if (session.watched) return
    session.watched = true

    // 焦点走 ViewTreeObserver：与谁持有 Window.Callback 无关，不会被别处换掉
    decor.viewTreeObserver.addOnWindowFocusChangeListener { hasFocus ->
      handleFocusChange(session, hasFocus)
    }

    // 触摸与按键只用来记时刻，给失焦过滤提供判据
    val original = window.callback ?: return
    window.callback = InputTrackingCallback(original, session)
  }

  /**
   * 失焦与回焦的统一入口。
   *
   * 两条路都会走到这里：`ViewTreeObserver` 的焦点监听，以及 [InputTrackingCallback] 里
   * 转发的 `Window.Callback.onWindowFocusChanged`。重入由 [obscure] / [reveal] 的幂等性兜住。
   */
  private fun handleFocusChange(
    session: Session,
    hasFocus: Boolean,
  ) {
    if (hasFocus) {
      // 划上一点点又松手、下拉通知栏收回：立刻恢复清晰
      if (isResumed(session.activity)) reveal(session)
      return
    }
    if (LOG_TIMING) Log.d(TAG, "focusLost @${SystemClock.uptimeMillis()}")
    if (shouldIgnoreFocusLoss(session)) return
    obscure(session, fromLifecycle = false)
  }

  // ── 触发判定 ────────────────────────────────────────────────────────────

  /** 这次失焦要不要忽略。 */
  private fun shouldIgnoreFocusLoss(session: Session): Boolean {
    val activity = session.activity
    if (activity.isFinishing || activity.isDestroyed) return true
    // 转屏 / 切深浅色：窗口马上重建，盖了也白盖
    if (activity.isChangingConfigurations) return true
    // 画中画：Activity 已暂停但仍可见，遮挡等于把正在播的小窗糊掉
    if (activity.isInPictureInPictureMode) return true
    // 分屏 / 自由窗口：焦点跑到另一侧时本窗口仍然在屏幕上，糊掉反而是 bug
    if (activity.isInMultiWindowMode) return true

    val now = SystemClock.uptimeMillis()
    // 手势从底部手势区起、并被系统接走：这次失焦就是任务切换，不能被「刚抬手」吃掉
    if (session.systemTookOverAt != 0L &&
      now - session.systemTookOverAt < SYSTEM_TAKEOVER_WINDOW_MS
    ) {
      return false
    }
    // 长按：onLongPress 在抬手前就把菜单窗口摆出来抢焦点，此时 lastTouchUpAt 还是
    // 上一次点击的时刻（已超出 350ms 窗口），会被当成任务切换把整个页面糊掉。
    // 手指仍按在本窗口 ⇒ 这次失焦来自应用自己的菜单，不该遮挡。底部手势区例外，
    // 那边仍由 systemTookOverAt 判定放行，真实切后台不受影响。
    if (session.pressing && !session.bottomArmed) return true
    // 刚在本窗口内抬过手 ⇒ 大概率是应用自己的对话框 / 弹层 / 菜单抢的焦点
    if (now - session.lastTouchUpAt < SUPPRESS_AFTER_TOUCH_MS) return true
    // 刚按过键 ⇒ 可能是音量浮层，让位给 onPause
    return now - session.lastKeyAt < SUPPRESS_AFTER_KEY_MS
  }

  /**
   * 是否仍处于 RESUMED。
   *
   * 拿不到生命周期时按「仍在用」处理：该恢复时没恢复，比多恢复一次糟得多。
   */
  private fun isResumed(activity: Activity): Boolean =
    (activity as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)
      ?: true

  /** 底部系统手势区高度（px）。三键导航下为 0，此时不做「手势区按下」判定。 */
  private fun bottomGestureBand(activity: Activity): Int {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
    val insets = activity.window?.decorView?.rootWindowInsets ?: return 0
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      insets.getInsets(WindowInsets.Type.systemGestures()).bottom
    } else {
      @Suppress("DEPRECATION")
      insets.systemGestureInsets.bottom
    }
  }

  // ── 遮挡 / 恢复 ─────────────────────────────────────────────────────────

  /**
   * 盖住当前页面。
   *
   * 幂等：状态已经进到 [State.BLUR_ACTIVE] / [State.BACKGROUND] 时直接返回，因此
   * `onUserLeaveHint`、焦点、`onPause`、`onStop` 连着来也只会动一次视图。
   */
  private fun obscure(
    session: Session,
    fromLifecycle: Boolean,
  ) {
    val activity = session.activity
    if (!session.prefs.hideInRecents.get()) return
    if (activity.isFinishing || activity.isDestroyed) return
    if (activity.isChangingConfigurations) return
    if (activity.isInPictureInPictureMode) return
    if (activity.isInMultiWindowMode) return

    val window = activity.window ?: return
    val decor = window.decorView as? ViewGroup ?: return

    if (session.state == State.BLUR_ACTIVE) {
      // 焦点先到、生命周期后到：只把状态往后推，不重复动视图
      if (fromLifecycle) session.state = State.BACKGROUND
      return
    }
    if (session.state == State.BACKGROUND) return

    // 画面在 SurfaceView 的独立图层里 ⇒ 视图层盖不住，只能让窗口不可被截取。
    // 该标志不影响本机显示，所以小窗与播放不受影响。
    val hasVideo = session.hasVideo ?: hasVideoSurface(decor).also { session.hasVideo = it }
    if (hasVideo) {
      if (!session.secured) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        session.secured = true
      }
      if (LOG_TIMING) Log.d(TAG, "obscure secure")
      session.state = if (fromLifecycle) State.BACKGROUND else State.BLUR_ACTIVE
      return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !session.blurred) {
      val radius = session.blurRadius
      decor.setRenderEffect(
        RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP),
      )
      session.blurred = true
    }

    showOverlay(session, opaque = Build.VERSION.SDK_INT < Build.VERSION_CODES.S)

    // 主动要一帧：页面静止时不会有别的东西触发重绘，不 invalidate 的话模糊要等下次
    // 界面变化才出现
    decor.invalidate()
    if (LOG_TIMING) Log.d(TAG, "obscure blur @${SystemClock.uptimeMillis()}")
    session.state = if (fromLifecycle) State.BACKGROUND else State.BLUR_ACTIVE
  }

  /**
   * 撤掉遮挡。
   *
   * 三件事都只动视图层或窗口标志，代价是「一帧重绘」而不是「一次窗口重建」——
   * 这正是状态栏不再跳变的原因。
   */
  private fun reveal(session: Session) {
    val window = session.activity.window ?: return
    val decor = window.decorView

    if (!session.blurred && !session.secured && session.state == State.NORMAL) return

    session.state = State.RESTORING

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && session.blurred) {
      decor.setRenderEffect(null)
      session.blurred = false
      // 显式重绘：不能指望下一次别的事件顺带刷新，否则会留下一帧糊着的画面
      decor.invalidate()
    }
    hideOverlay(session)

    if (session.secured) {
      window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
      session.secured = false
      decor.invalidate()
    }

    session.systemTookOverAt = 0L
    session.state = State.NORMAL
  }

  // ── 遮挡层 ─────────────────────────────────────────────────────────────

  /**
   * 取（必要时创建）遮挡层。
   *
   * 平时挂在 DecorView 上、`alpha = 0`：不拦触摸（不可点击的 View 不消费事件）、不参与
   * 无障碍、不参与焦点，触发时只需要翻 alpha。
   */
  private fun ensureOverlay(session: Session): View? {
    val activity = session.activity
    val decor = activity.window?.decorView as? ViewGroup ?: return null

    val existing = session.overlay
    if (existing != null && existing.parent === decor) return existing
    session.overlay = null
    session.overlayOpaque = null

    val overlay =
      View(activity).apply {
        tag = COVER_TAG
        alpha = 0f
        isClickable = false
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
      }
    decor.addView(overlay, fullScreenParams())
    session.overlay = overlay
    return overlay
  }

  private fun showOverlay(
    session: Session,
    opaque: Boolean,
  ) {
    val overlay = ensureOverlay(session) ?: return
    if (session.overlayOpaque != opaque) {
      overlay.setBackgroundColor(
        if (opaque) {
          themeBackground(session.activity)
        } else {
          (SCRIM_ALPHA shl 24) or (themeBackground(session.activity) and 0x00FFFFFF)
        },
      )
      session.overlayOpaque = opaque
    }
    // 直给，不淡入：手势里多一帧渐变就多一帧暴露
    if (overlay.alpha != 1f) overlay.alpha = 1f
  }

  private fun hideOverlay(session: Session) {
    val overlay = session.overlay ?: return
    if (overlay.alpha != 0f) overlay.alpha = 0f
    session.overlayOpaque = null
  }

  private fun fullScreenParams(): ViewGroup.LayoutParams =
    ViewGroup.LayoutParams(
      ViewGroup.LayoutParams.MATCH_PARENT,
      ViewGroup.LayoutParams.MATCH_PARENT,
    )

  /**
   * 视图树里是否有 `SurfaceView`（含 `GLSurfaceView`）。
   *
   * 用「有没有视频图层」来判断而不是记类名：播放页、视界流的 mpv 分支、将来新增的视频页
   * 都不必登记，也不会因为改了类名就悄悄退化成「以为能模糊、其实盖不住」。
   * `TextureView` 不算 —— 它走应用自己的绘制流程，模糊对它有效。
   */
  private fun hasVideoSurface(view: View): Boolean {
    if (view is SurfaceView) return true
    if (view is ViewGroup) {
      for (index in 0 until view.childCount) {
        if (hasVideoSurface(view.getChildAt(index))) return true
      }
    }
    return false
  }

  /** 取当前主题的窗口底色；取不到时给一个中性深色，不能返回全透明。 */
  private fun themeBackground(activity: Activity): Int {
    val value = TypedValue()
    val resolved =
      activity.theme.resolveAttribute(android.R.attr.colorBackground, value, true) &&
        value.type >= TypedValue.TYPE_FIRST_COLOR_INT &&
        value.type <= TypedValue.TYPE_LAST_COLOR_INT
    return if (resolved) value.data else 0xFF101014.toInt()
  }

  // ── 每窗口状态 ──────────────────────────────────────────────────────────

  private class Session(
    val activity: Activity,
    val prefs: PrivacyPreferences,
  ) {
    var state: State = State.NORMAL
    var decor: View? = null
    var overlay: View? = null
    var overlayOpaque: Boolean? = null
    var blurred = false
    var secured = false
    var watched = false
    var hasVideo: Boolean? = null
    var blurRadius = 0f
    var bottomBandPx = 0
    var bottomArmed = false
    var systemTookOverAt = 0L
    var lastTouchUpAt = 0L
    var lastKeyAt = 0L
    /** 手指正按在本窗口上（含长按）：用于识别「按住时菜单抢焦点」而非任务切换。 */
    var pressing = false
  }

  /**
   * 只额外记账输入时刻，其余全部原样转发。
   *
   * 用接口委托而不是手抄二十多个方法：`Window.Callback` 的方法集会随系统版本增加，
   * 委托写法不会因为漏实现而编译失败或丢掉既有行为。
   */
  private class InputTrackingCallback(
    private val delegate: Window.Callback,
    private val session: Session,
  ) : Window.Callback by delegate {

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          session.pressing = true
          onDown(event.y)
        }
        MotionEvent.ACTION_UP -> {
          session.pressing = false
          session.lastTouchUpAt = SystemClock.uptimeMillis()
          session.bottomArmed = false
          if (session.state == State.GESTURE_POSSIBLE) session.state = State.NORMAL
        }
        MotionEvent.ACTION_CANCEL -> {
          session.pressing = false
          onCancel()
        }
      }
      return delegate.dispatchTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
      session.lastKeyAt = SystemClock.uptimeMillis()
      return delegate.dispatchKeyEvent(event)
    }

    /**
     * 与 `ViewTreeObserver` 那条焦点监听互为备份。
     *
     * 两条独立路径都指向同一次判定：只要有一条在，失焦就一定被看见。同一次失焦会走两遍，
     * 由 [obscure] / [reveal] 的幂等性吃掉。
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
      delegate.onWindowFocusChanged(hasFocus)
      handleFocusChange(session, hasFocus)
    }

    /** 起点落在底部系统手势区：这次手势有可能被系统接走。 */
    private fun onDown(y: Float) {
      val height = session.decor?.height ?: 0
      session.bottomArmed =
        height > 0 && session.bottomBandPx > 0 && y >= height - session.bottomBandPx
      session.state = if (session.bottomArmed) State.GESTURE_POSSIBLE else State.NORMAL
    }

    private fun onCancel() {
      if (session.bottomArmed) {
        // 手势区里的手势被系统接走：这一次 CANCEL 不能记成「应用内正常抬手」，
        // 否则紧随其后的失焦会被误判成对话框而漏掉遮挡
        session.systemTookOverAt = SystemClock.uptimeMillis()
        session.state = State.GESTURE_POSSIBLE
      } else {
        session.lastTouchUpAt = SystemClock.uptimeMillis()
        session.state = State.NORMAL
      }
      session.bottomArmed = false
    }
  }
}
