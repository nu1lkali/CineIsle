package app.marlboroadvance.mpvex.ui.browser.networkstreaming.clients

import java.util.concurrent.ConcurrentHashMap

/**
 * AList 的**会话级凭据暂存**：目录访问密码 + 两步验证码。
 *
 * ## 为什么不能塞进 [app.marlboroadvance.mpvex.domain.network.NetworkConnection]
 *
 * - 目录密码属于「某个路径」，不是「某台服务器」，一条连接下可能有 N 个加密目录；
 * - 验证码 30 秒就换一次，落盘没有任何意义，反而留下不该留的东西。
 *
 * ## 为什么是「进程级对象」而不是 AlistClient 的字段
 *
 * 同一个连接在进程里可能有**多个** [AlistClient] 实例：Repository 的活跃客户端一个，
 * 播放代理（`NetworkStreamingProxy`）与 `NetworkStreamingProvider` 各自还会新建一个
 * （它们不复用 Repository 的缓存，见各自的 `createClient` 调用）。密码若只存在实例字段里，
 * 用户在浏览页输了密码，切去播放 / 看大图时新实例又要重输 —— 所以按 **connectionId**
 * 存成进程级共享，谁建的客户端都读得到同一份。
 *
 * ⚠️ 这是**内存态**：进程重启即失效，也不落盘。宁可让用户重输一次，也不把
 *    网盘目录密码明文写进 prefs / 数据库。
 */
object AlistSessionState {
  /** key = `"$connectionId|$/a/b"`（路径一律 trim 掉首尾斜杠，根目录是空串） */
  private val folderPasswords = ConcurrentHashMap<String, String>()

  /** connectionId → 用户输入过的两步验证码（30 秒滚动，随时可能失效） */
  private val otpCodes = ConcurrentHashMap<Long, String>()

  /** connectionId → 上一次带上来的验证码是否被服务端拒绝（给 UI 决定提示语） */
  private val otpRejected = ConcurrentHashMap<Long, Boolean>()

  private fun key(connectionId: Long, path: String): String = "$connectionId|${path.trim('/')}"

  // ── 目录访问密码 ──

  /**
   * 记下一个目录的访问密码（空串 = 忘掉这条）。
   *
   * 只记「用户输密码的那一层」，不往下铺：AList 的密码存在元信息里，
   * 勾了「子目录继承」（`PSub`）时由服务端自己向下生效，客户端照搬反而会
   * 在「子目录另有密码」的情形下拿错密码。
   */
  fun putFolderPassword(connectionId: Long, path: String, password: String) {
    val k = key(connectionId, path)
    if (password.isEmpty()) folderPasswords.remove(k) else folderPasswords[k] = password
  }

  /**
   * 取这个路径**应该带上**的访问密码：**从自己往上逐级找，最近的祖先优先**。
   *
   * 为什么要往上找：用户输了 `电影` 的密码，接着点进 `电影/2024` —— 那一层没有自己的密码，
   * 但请求必须带上 `电影` 的密码才能过服务端的 `CanAccess`（见 `fsread.go`）。
   * 只查当前路径的话，每进一层子目录都要重输一次密码。
   */
  fun folderPassword(connectionId: Long, path: String): String? {
    var current = path.trim('/')
    while (true) {
      folderPasswords[key(connectionId, current)]?.let { return it }
      if (current.isEmpty()) return null
      current = current.substringBeforeLast('/', "")
    }
  }

  /** 忘掉这条连接下所有目录密码（断开连接 / 删除连接时调） */
  fun clearFolderPasswords(connectionId: Long) {
    val prefix = "$connectionId|"
    folderPasswords.keys.filter { it.startsWith(prefix) }.forEach { folderPasswords.remove(it) }
  }

  // ── 两步验证码 ──

  fun putOtp(connectionId: Long, code: String) {
    val trimmed = code.trim()
    if (trimmed.isEmpty()) otpCodes.remove(connectionId) else otpCodes[connectionId] = trimmed
    // 新输入的码默认先当作「没被拒过」，真正的结论由下一次登录结果覆盖
    otpRejected.remove(connectionId)
  }

  fun otp(connectionId: Long): String? = otpCodes[connectionId]

  fun markOtpRejected(connectionId: Long, rejected: Boolean) {
    if (rejected) otpRejected[connectionId] = true else otpRejected.remove(connectionId)
  }

  fun otpWasRejected(connectionId: Long): Boolean = otpRejected[connectionId] == true

  fun clearOtp(connectionId: Long) {
    otpCodes.remove(connectionId)
    otpRejected.remove(connectionId)
  }

  /** 清掉一条连接的全部暂存凭据（删除连接时调） */
  fun clear(connectionId: Long) {
    clearFolderPasswords(connectionId)
    clearOtp(connectionId)
  }
}
