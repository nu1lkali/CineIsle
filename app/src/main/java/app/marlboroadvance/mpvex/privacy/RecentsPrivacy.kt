package app.marlboroadvance.mpvex.privacy

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import app.marlboroadvance.mpvex.preferences.PrivacyPreferences

/**
 * 任务视图（最近任务）隐私遮挡。
 *
 * ## 要解决的问题
 *
 * 应用离开前台后，系统会为最近任务保存一张窗口快照，并把应用窗口表面交给上划动画
 * 缩放显示。媒体库、收藏、播放记录、详情页海报、视频画面都会出现在这两处 ——
 * 旁人扫一眼就能看到用户在浏览什么。
 *
 * ## 为什么不用全局 `FLAG_SECURE`
 *
 * 那是最省事的写法，但它同时禁止应用内截图、录屏与投屏。对播放器类应用来说这是
 * 功能损失，不是隐私收益：用户要的只是「别人翻任务视图时看不到画面」。
 *
 * ## 两条路径
 *
 * - **快照（最终落在卡片上的那张图）**：Android 13 及以上调
 *   `Activity.setRecentsScreenshotEnabled(false)`，系统自己决定不抓这张图，
 *   卡片显示应用图标与底色，不存在时序问题。
 * - **上划过程中的实时画面**：系统按应用窗口表面实时缩放，应用无法在其中插入模糊，
 *   只能让窗口「不可被截取」。做法是窗口**离开可见状态时**置 `FLAG_SECURE`，
 *   回到前台立即清除 —— 应用内截图、投屏在正常使用期间不受影响。
 *
 * ## 为什么在 onStop 而不是 onPause 置位
 *
 * `onPause` 早于「进入画中画」的回调，此时置位会让画中画窗口变黑（播放器的主要
 * 使用方式之一）。而画中画期间 Activity **不会**走到 `onStop`，用 `onStop` 天然绕开
 * 这条路径：真正的「离开应用」才会不可截取，画中画、系统对话框都不会误伤。
 *
 * ## 为什么挂在 Application 上
 *
 * 项目共有 15 个 Activity（主页 + 8 个图标别名 + 4 个播放器 + 媒体信息 / 分享上传 /
 * 崩溃页）。逐页接入既容易漏，也会让「新增页面忘记加」变成长期隐患。用
 * [Application.ActivityLifecycleCallbacks] 装一次，覆盖现有与将来的全部 Activity。
 *
 * ## 边界
 *
 * - 上划动画进行中（手指尚未抬起、应用仍是前台）画面照常可见，这是系统行为：
 *   只有应用真正失去可见状态之后才能挡住截取。
 * - 与应用锁（`AppLockGate`）互不替代：那边管回到前台后是否重新验证。
 */
object RecentsPrivacy {

  /** 装一次即可，重复调用会重复注册回调。 */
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
          sync(activity, prefs)
        }

        override fun onActivityStarted(activity: Activity) {
          // 回到可见状态：撤掉窗口标志，正常截图 / 投屏 / 画中画渲染不受影响
          setWindowSecure(activity, secure = false)
        }

        override fun onActivityResumed(activity: Activity) {
          // 用户可能刚在设置里关掉开关，此时不该等到下次启动才恢复系统开关
          sync(activity, prefs)
        }

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) {
          // 窗口已不可见：置位后系统抓不到快照，上划动画里也不会露出画面
          if (prefs.hideInRecents.get()) setWindowSecure(activity, secure = true)
        }

        override fun onActivitySaveInstanceState(
          activity: Activity,
          outState: Bundle,
        ) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
      },
    )
  }

  /**
   * 把当前偏好同步到指定 Activity。
   *
   * 设置页切换开关时立即调用，避免「Android 13+ 上要等下一次 onResume 才生效」。
   * 低版本无需在此处理：窗口标志只在一段可见状态结束后才有意义。
   */
  fun sync(
    activity: Activity,
    prefs: PrivacyPreferences,
  ) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val hide = prefs.hideInRecents.get()
    runCatching { activity.setRecentsScreenshotEnabled(!hide) }
  }

  /**
   * 窗口不可截取。
   *
   * 只增删这一个标志位（`clearFlags` 不会动窗口上的其它标志），因此与画中画、
   * 亮度、输入法模式等设置互不干扰。
   */
  private fun setWindowSecure(
    activity: Activity,
    secure: Boolean,
  ) {
    val window = activity.window ?: return
    if (secure) {
      window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
      window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
  }
}
