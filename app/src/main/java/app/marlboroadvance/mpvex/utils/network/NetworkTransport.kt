package app.marlboroadvance.mpvex.utils.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf

/**
 * 当前默认网络的**物理链路类型**。
 *
 * 只回答一个问题：这条正在跑的流，走的是 Wi-Fi、蜂窝还是网线。
 * 播放器的网速读数旁边要放一枚图标，靠的就是它 —— 用户看到「几百 KB/s」时，
 * 第一个问题是「这是在烧流量吗」，而不是「具体多少」。
 *
 * ⚠️ 与 [NetworkMonitor] 分开：那个类回答「通不通」（要 VALIDATED 才算数），
 * 这个只回答「走哪条链路」。两者判据不同 —— 拿连通性去推断链路类型，
 * 会在「Wi-Fi 连上了但没网」时把蜂窝流量显示成 Wi-Fi，正好把最该提醒的场景说反。
 */
enum class NetworkTransport {
  WIFI,
  CELLULAR,
  ETHERNET,
  VPN,
  OTHER,
  NONE,
}

/**
 * 监听默认网络的链路类型。
 *
 * 用 `registerDefaultNetworkCallback`：手机同时开着 Wi-Fi 与蜂窝是常态，
 * 我们要的是「系统当前选中的那条」，而不是「随便一条能上网的」。
 *
 * ⚠️ 两条硬性要求（与 [NetworkMonitor] 里踩过的坑同源）：
 * 1. 必须用**单参**重载 `registerDefaultNetworkCallback(callback)`；
 *    双参重载的第二参是 `Handler`，不是 callback。
 * 2. 必须在 `awaitClose` 里注销 —— 这个回调是进程级的，忘了注销会一直活到进程结束。
 */
object NetworkTransportMonitor {

  /** 同步取一次当前链路类型，供 Compose 的初始值使用（避免首帧空一帧再跳图标）。 */
  fun current(context: Context): NetworkTransport {
    val manager =
      context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return NetworkTransport.NONE
    return runCatching { transportOf(manager.getNetworkCapabilities(manager.activeNetwork)) }
      .getOrDefault(NetworkTransport.NONE)
  }

  /** 链路切换时推送新值；首个值就是当前状态。 */
  fun observe(context: Context): Flow<NetworkTransport> {
    val appContext = context.applicationContext
    val manager =
      appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return flowOf(NetworkTransport.NONE)

    return callbackFlow {
      trySend(current(appContext))

      val callback =
        object : ConnectivityManager.NetworkCallback() {
          override fun onCapabilitiesChanged(
            network: Network,
            capabilities: NetworkCapabilities,
          ) {
            // 默认网络的能力集就是我们要的那条链路，直接读，不再二次查询
            // （二次查询会拿到「切过去之后」的网络，切换瞬间容易与这条回调错位）。
            trySend(transportOf(capabilities))
          }

          override fun onLost(network: Network) {
            trySend(current(appContext))
          }

          override fun onAvailable(network: Network) {
            trySend(current(appContext))
          }
        }

      // 注册失败（ROM 定制 / 权限异常）：报 NONE，界面就不显示图标，
      // 而不是瞎猜一个「Wi-Fi」出来。
      runCatching { manager.registerDefaultNetworkCallback(callback) }
        .onFailure { trySend(NetworkTransport.NONE) }

      awaitClose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }.distinctUntilChanged()
  }

  /**
   * 能力集 → 链路类型。
   *
   * 判定顺序是「先物理、后虚拟」：开了 VPN 时，若系统把底层链路也透出来，就显示真实的
   * Wi-Fi / 蜂窝（这才是用户想知道的「我在用哪条链路」）；只有系统只给 VPN 一种传输时，
   * 才落到 [NetworkTransport.VPN]。判断反过来的话，挂代理的用户会永远看到一个 VPN 图标。
   */
  private fun transportOf(capabilities: NetworkCapabilities?): NetworkTransport =
    when {
      capabilities == null -> NetworkTransport.NONE
      capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
      capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
      capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
      capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransport.VPN
      else -> NetworkTransport.OTHER
    }
}
