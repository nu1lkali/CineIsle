package app.marlboroadvance.mpvex.ui.player

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import java.util.WeakHashMap

/**
 * 进入小窗后自动回到系统桌面。
 *
 * ## 要解决的问题
 *
 * 用户主动进小窗（播放页的画中画键）后，系统的处理是把该 Activity 挪进小窗，**同一任务里
 * 它下面的页面重新回到前台** —— 本项目里就是媒体详情页。于是小窗挂在右下角，后面仍是应用
 * 自己，用户还得再按一次 Home 才能去干别的。
 *
 * 这里在「小窗已进入」之后把桌面拉到前台；小窗本身由系统作为独立窗口持有，不受影响，
 * 播放、进度、遥控键都不动。
 *
 * ## 为什么用 HOME Intent 而不是 moveTaskToBack
 *
 * `moveTaskToBack` 只对**调用者所在的任务**生效。小窗态的 Activity 已经被系统挪进独立的
 * pinned 任务，退它自己的任务不会把下面那个装着详情页的任务一起退掉（有的 ROM 上甚至直接
 * 忽略）。`ACTION_MAIN / CATEGORY_HOME` 是确定性做法：桌面被拉到前台，应用任务自然落到
 * 后面，小窗仍然浮在最上层。
 *
 * ## 为什么只接管「用户主动进小窗」
 *
 * 系统自动小窗（`setAutoEnterEnabled`：按 Home、上划触发）时用户本来就在去桌面或最近任务
 * 的路上，此时再抢着跳桌面，会把「上划看最近任务」变成「直接跳回桌面」。所以只有画中画键
 * 和开着小窗时的返回键这两条主动路径会打标记，自动小窗一律不接管。
 */
internal object PipAutoHome {

  private const val TAG = "PipAutoHome"

  /**
   * 标记的有效期。
   *
   * `enterPictureInPictureMode` 失败时不会有 `onPictureInPictureModeChanged`，标记就会留在
   * 表里；给它一个几秒的寿命，避免下一次系统自动小窗被误判成主动进入。
   */
  private const val MARK_TTL_MS = 3_000L

  /** 等小窗收缩动画走完再切桌面：半途切走会让小窗入场"闪一下"。 */
  private const val SWITCH_DELAY_MS = 200L

  /** Activity → 标记时刻。弱引用：Activity 销毁后条目自动消失。 */
  private val markedAt = WeakHashMap<Activity, Long>()

  /**
   * 在 `enterPictureInPictureMode` **之前**调用，声明这次进入是用户主动发起的。
   *
   * 只有画中画键、返回键这类明确的用户意图才算；`onUserLeaveHint` 里的自动小窗不算。
   */
  fun markManualEntry(activity: Activity) {
    markedAt[activity] = SystemClock.uptimeMillis()
  }

  /** 进小窗失败时撤销标记，别让它落到下一次进入上。 */
  fun clearManualEntry(activity: Activity) {
    markedAt.remove(activity)
  }

  /**
   * 由各播放页的 `onPictureInPictureModeChanged` 转发。
   *
   * 一次标记只消费一次；退出小窗时清掉残留，避免下一次进入被误接管。
   */
  fun onPictureInPictureModeChanged(
    activity: Activity,
    isInPictureInPictureMode: Boolean,
  ) {
    if (!isInPictureInPictureMode) {
      markedAt.remove(activity)
      return
    }

    val at = markedAt.remove(activity) ?: return
    if (SystemClock.uptimeMillis() - at > MARK_TTL_MS) return

    val runnable = Runnable { goHome(activity) }
    val decor = activity.window?.decorView
    if (decor != null) {
      decor.postDelayed(runnable, SWITCH_DELAY_MS)
    } else {
      runnable.run()
    }
  }

  private fun goHome(activity: Activity) {
    if (activity.isFinishing || activity.isDestroyed) return
    runCatching {
      activity.startActivity(
        Intent(Intent.ACTION_MAIN).apply {
          addCategory(Intent.CATEGORY_HOME)
          flags = Intent.FLAG_ACTIVITY_NEW_TASK
        },
      )
    }.onFailure { Log.e(TAG, "回到桌面失败", it) }
  }
}
