package app.marlboroadvance.mpvex.domain.emby

import android.os.Build

/**
 * 对外声称的客户端身份预设。
 *
 * 有些服务器只放行白名单里的播放器，遇到 403 / 直接断流时，
 * 换一个「它认识」的身份往往就能正常拉流。每个预设同时给出
 * UA 模板与 `X-Emby-Authorization` 里的 Client / Version —— 两处必须同源，
 * 否则服务端看到的「UA 说是 A、鉴权头说是 B」，反而更容易被判定成异常客户端。
 *
 * 模板里的占位符：[MODEL] 替换成机型代号，[SDK] 替换成系统 API 版本。
 */
enum class EmbyUaPreset(
  val label: String,
  val client: String,
  val version: String,
  val template: String,
) {
  /** 保持应用自身身份，不做任何伪装 */
  Default("影屿（默认）", "mpvEx", "1.0.0", "mpvex/1.0"),

  /** 网页端身份：部分服务端对 Web 端最宽松 */
  EmbyWeb(
    "Emby Web",
    "Emby Web",
    "4.9.1.0",
    "Mozilla/5.0 (Linux; Android [SDK]; [MODEL]) AppleWebKit/537.36 " +
      "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 Emby/4.9.1.0",
  ),

  Hills("Hills", "Hills", "1.11.0", "Hills/1.11.0 ([MODEL])"),
  SenPlayer("SenPlayer", "SenPlayer", "1.0.0", "SenPlayer/1.0.0 ([MODEL])"),
  CapyPlayer("CapyPlayer", "CapyPlayer", "1.1.9", "CapyPlayer/1.1.9 ([MODEL])"),

  /** 由用户直接填写一整段 UA */
  Custom("自定义", "", "", ""),
  ;

  companion object {
    const val MODEL_PLACEHOLDER = "[MODEL]"
    const val SDK_PLACEHOLDER = "[SDK]"
  }
}

/** 一次解析出来的身份三件套。 */
data class ResolvedUa(
  val client: String,
  val version: String,
  val userAgent: String,
)

/**
 * 全局客户端身份的取值入口。
 *
 * 与 [EmbyHttp] 的协议策略同一套做法：本对象是进程级 `object`，不参与依赖注入，
 * 只持有 App 在启动时塞进来的一个取值函数 —— **不读偏好、不建客户端**，
 * 因此 [install] 只需要早于第一次网络请求。
 *
 * [userAgent]、[client]、[version] 三个读数必须一起用：拉流探测与真正的播放器请求
 * 若用了不同的 UA，网盘直链签名校验会直接 403（探测能过、播放挂掉）。
 */
object EmbyUserAgent {

  /** 没有任何预设可用时的兜底身份 */
  private const val FALLBACK_UA = "mpvex/1.0"
  private const val FALLBACK_CLIENT = "mpvEx"
  private const val FALLBACK_VERSION = "1.0.0"

  @Volatile
  private var source: () -> ResolvedUa = { resolve(EmbyUaPreset.Default, "") }

  /** [app.marlboroadvance.mpvex.App] 注入：当前该用哪个身份。 */
  fun install(source: () -> ResolvedUa) {
    this.source = source
  }

  /** 当前真正发给服务器的 UA。 */
  fun current(): String = runCatching { source().userAgent }.getOrDefault(FALLBACK_UA)
    .ifBlank { FALLBACK_UA }

  /** `X-Emby-Authorization` 里的 Client 字段。 */
  fun client(): String = runCatching { source().client }.getOrDefault(FALLBACK_CLIENT)
    .ifBlank { FALLBACK_CLIENT }

  /** `X-Emby-Authorization` 里的 Version 字段。 */
  fun version(): String = runCatching { source().version }.getOrDefault(FALLBACK_VERSION)
    .ifBlank { FALLBACK_VERSION }

  /**
   * 设备名：真机返回 `PKG110` 这类代号。
   *
   * 服务器后台「登录设备」一列显示的就是它；拿不到型号时退回 `Android`，
   * 不要留空 —— 空字符串会让部分服务端的会话列表显示成 `Device=""`。
   */
  fun deviceName(): String {
    val model = Build.MODEL?.trim().orEmpty()
    return if (model.isEmpty() || model.equals("unknown", ignoreCase = true)) "Android" else model
  }

  /** 把预设 + 自定义文本解析成最终身份。 */
  fun resolve(preset: EmbyUaPreset, custom: String): ResolvedUa {
    if (preset == EmbyUaPreset.Custom) {
      val text = custom.trim()
      if (text.isEmpty()) return resolve(EmbyUaPreset.Default, "")
      return ResolvedUa(
        client = clientFrom(text),
        version = versionFrom(text),
        userAgent = fill(text),
      )
    }
    return ResolvedUa(
      client = preset.client,
      version = preset.version,
      userAgent = fill(preset.template),
    )
  }

  /** 替换机型与系统版本占位符。 */
  private fun fill(template: String): String =
    template
      .replace(EmbyUaPreset.MODEL_PLACEHOLDER, deviceName())
      .replace(EmbyUaPreset.SDK_PLACEHOLDER, Build.VERSION.SDK_INT.toString())
      .trim()

  /**
   * 从 `Hills/1.11.0 (PKG110)` 这类文本里取客户端名。
   *
   * 取第一段的第一个 `/`、空格或 `(` 之前的内容；`Mozilla/5.0 (...)` 会得到
   * `Mozilla`，这不是一个有效的 Emby Client 名，所以对浏览器 UA 统一回落到
   * `Emby Web` —— 服务端只把它当标签用，但标签必须像样。
   */
  private fun clientFrom(ua: String): String {
    val head = ua.substringBefore('/')
      .substringBefore(' ')
      .substringBefore('(')
      .trim()
    if (head.isEmpty()) return FALLBACK_CLIENT
    if (head.equals("Mozilla", ignoreCase = true)) return "Emby Web"
    return head
  }

  /** 从 UA 里取版本号：`Hills/1.11.0 (...)` → `1.11.0`。 */
  private fun versionFrom(ua: String): String {
    val slash = ua.indexOf('/')
    if (slash < 0) return FALLBACK_VERSION
    var end = slash + 1
    while (end < ua.length && (ua[end].isDigit() || ua[end] == '.')) end++
    val version = ua.substring(slash + 1, end)
    return version.ifBlank { FALLBACK_VERSION }
  }
}
