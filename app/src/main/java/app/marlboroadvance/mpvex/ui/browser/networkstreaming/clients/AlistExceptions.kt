package app.marlboroadvance.mpvex.ui.browser.networkstreaming.clients

import java.io.IOException

/**
 * AList 返回了非 200 的**业务码**，或 HTTP 状态码不正常。
 *
 * ⚠️ AList 的「HTTP 200 + `code != 200`」是最常见的失败形态（权限不足、路径不存在、
 *    密码不对都长这样），所以调用方判成败一律看 `code`，不要看 HTTP 状态。
 */
class AlistApiException(
  val code: Int,
  message: String,
) : IOException(message)

/**
 * 目录被**访问密码**保护（AList 后台的元信息密码 / Meta password）。
 *
 * ## 服务端契约（源码 `server/handles/fsread.go`）
 *
 * `fs/list`、`fs/get`、`fs/dirs`、`fs/search`、`fs/other` 全部接受 body 里的
 * `password` 字段；缺密码或密码错误时统一回
 * `403 "password is incorrect or you have no permission"` —— 注意**两个原因共用一句话**，
 * 所以客户端无法从响应里区分「密码错」和「真没权限」，只能按「先当密码处理」来走：
 * 没带过密码就弹窗要，带过还 403 就提示密码不对。
 *
 * @param path 触发这次判定的路径（项目内部相对口径，不带首尾斜杠）
 * @param hadPassword 这次请求**是否已经带过**密码 —— UI 据此决定提示「需要密码」还是「密码不对」
 */
class AlistPasswordRequiredException(
  val path: String,
  val hadPassword: Boolean,
) : IOException(
  if (hadPassword) {
    "访问密码不正确"
  } else {
    "「${path.ifEmpty { "/" }}」需要访问密码"
  },
)

/**
 * 账号开启了两步验证（TOTP），登录必须带 `otp_code`。
 *
 * ⚠️ AList 对「没带验证码」和「验证码错误」**都回 402**（`Invalid 2FA code`），
 *    所以只能靠 [codeRejected] 区分「第一次要码」和「上次那串码不对」。
 */
class AlistOtpRequiredException(
  /** true = 这次带上去的验证码被拒绝了（不是「还没输过」） */
  val codeRejected: Boolean,
) : IOException(
  if (codeRejected) {
    "两步验证码不正确或已过期"
  } else {
    "该账号已开启两步验证，需要输入验证码"
  },
)

/**
 * 压缩包需要密码，或给的密码不对。
 *
 * AList 的 `fs/archive/decompress` 在密码缺失 / 错误时回业务码 **202**
 * （`errs.WrongArchivePassword`），**不是** 401/403 —— 混在普通失败里会让人误以为网络挂了。
 */
class AlistArchivePasswordException : IOException("压缩包需要密码，或密码不正确")
