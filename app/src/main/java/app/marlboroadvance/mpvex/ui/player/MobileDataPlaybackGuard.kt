package app.marlboroadvance.mpvex.ui.player

import android.app.Activity
import android.app.AlertDialog
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.utils.network.NetworkTransport
import app.marlboroadvance.mpvex.utils.network.NetworkTransportMonitor

/**
 * 移动数据网络播放提醒。
 *
 * 判定口径：
 * - **链路**只看 [NetworkTransportMonitor] 的物理链路是否为 [NetworkTransport.CELLULAR]，
 *   不用 `isActiveNetworkMetered`（那会把计费 Wi-Fi 也误判成移动数据）；
 * - **片源**只看 http(s) 远程流，本地文件、`content://` 与本机代理（127.0.0.1）不提示；
 * - **开关**是 [PlayerPreferences.warnOnMobileData]，设置页与弹窗里的「不再提示」共用这一份。
 *
 * 弹窗固定三个按钮：继续播放 / 取消播放 / 不再提示（点「不再提示」会关掉偏好并继续播放）。
 * 仅做提示层，不改变任何播放内核的起播逻辑。
 */
object MobileDataPlaybackGuard {

  /** 是否属于会消耗流量的远程 http(s) 流（排除本机回环代理）。 */
  fun isRemoteStream(uri: String?): Boolean {
    if (uri.isNullOrBlank()) return false
    val lower = uri.trim().lowercase()
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
    return !lower.contains("127.0.0.1") &&
      !lower.contains("localhost") &&
      !lower.contains("[::1]")
  }

  /**
   * 本次起播是否需要先弹提醒。
   *
   * @param alreadyConfirmed 本次播放会话里用户已经点过「继续播放」/「不再提示」。
   */
  fun shouldConfirm(
    activity: Activity,
    preferences: PlayerPreferences,
    uri: String?,
    alreadyConfirmed: Boolean,
  ): Boolean {
    if (alreadyConfirmed) return false
    if (!runCatching { preferences.warnOnMobileData.get() }.getOrDefault(true)) return false
    if (!isRemoteStream(uri)) return false
    return NetworkTransportMonitor.current(activity) == NetworkTransport.CELLULAR
  }

  /** 弹三按钮提醒框。调用方负责在回调里继续或取消起播。 */
  fun showDialog(
    activity: Activity,
    preferences: PlayerPreferences,
    onContinue: () -> Unit,
    onCancel: () -> Unit,
  ) {
    if (activity.isFinishing || activity.isDestroyed) return
    AlertDialog.Builder(activity)
      .setTitle(R.string.mobile_data_warning_dialog_title)
      .setMessage(R.string.mobile_data_warning_dialog_message)
      .setCancelable(false)
      .setNeutralButton(R.string.mobile_data_warning_never) { _, _ ->
        runCatching { preferences.warnOnMobileData.set(false) }
        onContinue()
      }
      .setNegativeButton(R.string.mobile_data_warning_cancel) { _, _ -> onCancel() }
      .setPositiveButton(R.string.mobile_data_warning_continue) { _, _ -> onContinue() }
      .show()
  }
}
