package app.marlboroadvance.mpvex.ui.player

import android.app.Activity
import android.app.AlertDialog
import android.net.Uri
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
 *
 * ⚠️ 片源是**内网地址**（192.168.x.x 等）时，移动数据网络下根本路由不到，内核会一直
 * 尝试连接 ⇒ 用户看到的就是无限转圈。所以弹窗里要当场把这件事说出来（[isLanHost]），
 * 别让用户对着加载圈猜。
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
   * 片源主机是不是内网地址：RFC1918 私网段 / 回环 / 链路本地 / mDNS（.local）/
   * 无点主机名（公网域名一定带点）。解析不出主机时按「不是内网」处理——提示宁缺勿滥。
   */
  fun isLanHost(uri: String?): Boolean {
    if (uri.isNullOrBlank()) return false
    val host = runCatching { Uri.parse(uri.trim()).host }.getOrNull() ?: return false
    val lower = host.lowercase()
    if (lower == "::1" || lower.startsWith("fc") || lower.startsWith("fd")) return true
    if (lower.endsWith(".local") || !lower.contains('.')) return true
    val octets = lower.split('.').mapNotNull { it.toIntOrNull() }
    if (octets.size != 4 || octets.any { it !in 0..255 }) return false
    val a = octets[0]
    val b = octets[1]
    return a == 10 || a == 127 ||
      (a == 192 && b == 168) ||
      (a == 172 && b in 16..31) ||
      (a == 169 && b == 254)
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

  /**
   * 弹三按钮提醒框。调用方负责在回调里继续或取消起播。
   *
   * ⚠️ 仅剩 GSY 播放页还在用 —— 那边是**纯 View 体系**，本页所有弹层（章节 / 字号 /
   * 字幕选择）都走 `AlertDialog`，保持一致。mpv / VLC / 视界流已换成 Compose 版
   * `MobileDataWarningDialog`（状态驱动，见 `presentation/components`）。
   *
   * @param uri 本次要播的地址；是内网地址时在消息里追加「移动网络下不可达」的说明。
   */
  fun showDialog(
    activity: Activity,
    preferences: PlayerPreferences,
    uri: String?,
    onContinue: () -> Unit,
    onCancel: () -> Unit,
  ) {
    if (activity.isFinishing || activity.isDestroyed) return
    val base = activity.getString(R.string.mobile_data_warning_dialog_message)
    val message =
      if (isLanHost(uri)) {
        base + "\n\n" + activity.getString(R.string.mobile_data_warning_lan_hint)
      } else {
        base
      }
    AlertDialog.Builder(activity)
      .setTitle(R.string.mobile_data_warning_dialog_title)
      .setMessage(message)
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
