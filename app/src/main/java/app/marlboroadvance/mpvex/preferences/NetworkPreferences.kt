package app.marlboroadvance.mpvex.preferences

import app.marlboroadvance.mpvex.preferences.preference.PreferenceStore
import app.marlboroadvance.mpvex.preferences.preference.getEnum

/**
 * Emby API 链路的 HTTP 协议策略。
 *
 * ## 为什么只有两档
 *
 * - `H2_PRIOR_KNOWLEDGE`（明文 h2c）在 OkHttp 里**不能与 `HTTP_1_1` 同时出现**
 *   （同时给会抛 `IllegalArgumentException`），只能作为一个独立模式；而它要求服务端
 *   明确支持 h2c，否则整条链路直接连不上。做成普通设置项等于给用户一个「一键打挂」。
 * - 只列 `HTTP_2` 又会让明文 URL 必然失败（非 TLS 无法选 h2）。
 *
 * 所以剩下的有意义的两种状态就是「自动（h2 优先，TLS 下 ALPN 协商）」与
 * 「仅 HTTP/1.1」。后者的价值不是性能，而是排障：某些反向代理的 h2 实现有并发流
 * 限制或保活问题，表现是「偶发卡住 / 下载断流」，切回 h1 立刻能验证是不是它。
 */
enum class ApiProtocol {
  /** TLS 下优先 ALPN 协商 h2，失败退回 HTTP/1.1；明文固定 HTTP/1.1。 */
  Auto,

  /** 强制 HTTP/1.1，任何情况下都不尝试 h2。 */
  Http1Only,
}

/**
 * 网络协议偏好。
 *
 * ⚠️ **只在 OkHttp 客户端构造时读一次**（[app.marlboroadvance.mpvex.domain.emby.EmbyHttp]
 * 的 lazy 初始化），因此改完必须重启应用才生效。
 *
 * 为什么不做热重建：五档客户端被三处字段固定持有
 * （`EmbyHttpCore.httpClient`、`EmbyImageLoader.client`、`EmbyDownloadManager.client`），
 * 重建实例后这些字段仍指向旧对象；要热生效得把它们全改成 getter，再给旧 Dispatcher
 * 收尾。代价远大于收益 —— 协议协商本来就是连接级语义，冷启动重来最干净。
 */
class NetworkPreferences(preferenceStore: PreferenceStore) {

  /**
   * Emby API 的协议策略。默认 [ApiProtocol.Auto]，即 OkHttp 默认行为（h2 优先），
   * 升级用户行为不变。
   */
  val apiProtocol = preferenceStore.getEnum("network_api_protocol", ApiProtocol.Auto)
}
