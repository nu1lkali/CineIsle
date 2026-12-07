package app.marlboroadvance.mpvex.ui.browser.emby

import android.util.Log
import app.marlboroadvance.mpvex.domain.emby.EmbyHttp
import app.marlboroadvance.mpvex.domain.emby.EmbyUserAgent
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.Response
import okhttp3.Request
import okhttp3.Response as OkHttpResponse
import java.io.FilterInputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * 交给外部播放器的本地取流服务。
 *
 * ## 为什么需要它
 *
 * 外挂播放器只能拿到一个 URL，而 Emby 的直链必须带 `api_key`。直接把带密钥的地址
 * 递给第三方 App，等于把服务器凭据写进对方的播放历史 / 剪贴板 / 日志里，
 * 而且一旦被复制走就等于长期有效。
 *
 * 这里改成「一次性票据」模型：应用内部把真实地址登记进来，换出一条只在本机
 * 回环地址上有效的 URL（`http://127.0.0.1:<port>/s/<token>/<文件名>`）。
 * 外部播放器全程看不到 `api_key`，本机代理再去补鉴权头与 UA。
 *
 * ## Range 必须原样转发
 *
 * 几乎所有播放器都用 `Range` 做 seek。代理只要漏掉这个头，就会退化成
 * 「能播、拖不动」，所以请求头直接透传，响应里的 `Content-Range` 也原样返回。
 */
class EmbyStreamProxy private constructor() : NanoHTTPD("127.0.0.1", 0) {

  private data class Ticket(
    val url: String,
    val mime: String,
    val createdAt: Long,
  )

  /** token → 真实地址。只存 URL，不缓存任何内容。 */
  private val tickets = ConcurrentHashMap<String, Ticket>()

  /**
   * 登记一条流并返回本地地址。
   *
   * @return 本地地址；服务没起来（端口分配失败）时返回 null，调用方退回原始直链
   */
  fun publish(url: String, mime: String, title: String): String? {
    val port = listeningPort
    if (port <= 0) return null
    purgeExpired()
    val token = UUID.randomUUID().toString().replace("-", "")
    tickets[token] = Ticket(url = url, mime = mime, createdAt = System.currentTimeMillis())
    return "http://127.0.0.1:$port/s/$token/${sanitizeName(title)}"
  }

  /** 主动作废一条票据（播放结束 / 换片时可调）。 */
  fun revoke(localUrl: String?) {
    val token = localUrl?.let { extractToken(it) } ?: return
    tickets.remove(token)
  }

  private fun extractToken(localUrl: String): String? {
    val path = localUrl.substringAfter("://", localUrl).substringAfter('/', "")
    val segments = path.split('/').filter { it.isNotEmpty() }
    val index = segments.indexOf("s")
    return if (index >= 0 && index + 1 < segments.size) segments[index + 1] else null
  }

  /** 过期票据清掉，避免长时间不重启进程时表无限增长。 */
  private fun purgeExpired() {
    val deadline = System.currentTimeMillis() - TICKET_TTL_MS
    tickets.entries.removeAll { it.value.createdAt < deadline }
  }

  override fun serve(session: IHTTPSession): Response {
    val segments = session.uri.split('/').filter { it.isNotEmpty() }
    if (segments.size < 2 || segments[0] != PATH_PREFIX) {
      return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "not found")
    }
    val token = segments[1]
    val ticket = tickets[token]
      ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "expired")
    if (System.currentTimeMillis() - ticket.createdAt > TICKET_TTL_MS) {
      tickets.remove(token)
      return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "expired")
    }

    val isHead = session.method == Method.HEAD
    val requestBuilder = Request.Builder()
      .url(ticket.url)
      // 探测与拉流必须同一个 UA：网盘直链的签名常把 UA 算进校验
      .header("User-Agent", EmbyUserAgent.current())
      .header("Accept-Encoding", "identity")
      .header("Referer", originOf(ticket.url))
    session.headers["range"]?.let { requestBuilder.header("Range", it) }

    val upstream = try {
      upstreamClient.newCall(requestBuilder.build()).execute()
    } catch (e: Exception) {
      Log.w(TAG, "取流失败：${e.message}")
      return newFixedLengthResponse(
        Response.Status.INTERNAL_ERROR,
        MIME_PLAINTEXT,
        "upstream error",
      )
    }

    if (upstream.code >= 400) {
      return errorResponse(upstream)
    }

    val contentType = upstream.header("Content-Type") ?: ticket.mime
    val body = upstream.body
    if (body == null) {
      upstream.close()
      return newFixedLengthResponse(Response.Status.NO_CONTENT, MIME_PLAINTEXT, "")
    }

    val response = if (isHead) {
      // HEAD 只需要头部：按上游给的长度填回去，body 不读。
      // NanoHTTPD 自己会跳过 HEAD 的响应体，这里给个空流即可。
      val length = body.contentLength().takeIf { it >= 0 } ?: 0L
      body.close()
      upstream.close()
      newFixedLengthResponse(
        upstreamStatus(upstream),
        contentType,
        java.io.ByteArrayInputStream(ByteArray(0)),
        length,
      )
    } else {
      val length = body.contentLength()
      val stream = ResponseBodyStream(body, upstream)
      if (length >= 0) {
        newFixedLengthResponse(upstreamStatus(upstream), contentType, stream, length)
      } else {
        newChunkedResponse(upstreamStatus(upstream), contentType, stream)
      }
    }

    response.addHeader("Accept-Ranges", "bytes")
    upstream.header("Content-Range")?.let { response.addHeader("Content-Range", it) }
    upstream.header("Content-Disposition")?.let { response.addHeader("Content-Disposition", it) }
    return response
  }

  private fun errorResponse(upstream: OkHttpResponse): Response {
    val code = upstream.code
    val text = "upstream $code"
    upstream.close()
    val status = object : Response.IStatus {
      override fun getRequestStatus(): Int = code

      override fun getDescription(): String = text
    }
    return newFixedLengthResponse(status, MIME_PLAINTEXT, text)
  }

  /** 上游状态码原样带回（206 对 seek 是必须的）。 */
  private fun upstreamStatus(upstream: OkHttpResponse): Response.IStatus {
    val code = upstream.code
    return object : Response.IStatus {
      override fun getRequestStatus(): Int = code

      override fun getDescription(): String =
        when (code) {
          200 -> "OK"
          206 -> "Partial Content"
          416 -> "Range Not Satisfiable"
          else -> if (code in 200..299) "OK" else "Upstream $code"
        }
    }
  }

  private fun originOf(url: String): String {
    val schemeEnd = url.indexOf("://")
    if (schemeEnd < 0) return ""
    val afterScheme = url.substring(schemeEnd + 3)
    val slash = afterScheme.indexOf('/')
    val hostPort = if (slash < 0) afterScheme else afterScheme.substring(0, slash)
    return url.substring(0, schemeEnd + 3) + hostPort + "/"
  }

  private fun sanitizeName(raw: String): String {
    val builder = StringBuilder()
    raw.forEach { ch ->
      when {
        ch.isLetterOrDigit() || ch == '.' || ch == '-' || ch == '_' -> builder.append(ch)
        ch == ' ' -> builder.append('_')
      }
    }
    if (builder.isEmpty()) builder.append("video")
    if (builder.length > 96) builder.setLength(96)
    return builder.toString()
  }

  /**
   * 把 OkHttp 的响应体包成流。
   *
   * 必须自己接管 `close()`：NanoHTTPD 只关它拿到的那个流，不会帮我们关 OkHttp 的
   * `Response` —— 漏掉这一层，每次拖动进度条都会留下一条没归还的连接。
   */
  private class ResponseBodyStream(
    private val body: okhttp3.ResponseBody,
    private val response: OkHttpResponse,
  ) : FilterInputStream(body.byteStream()) {
    override fun close() {
      runCatching { super.close() }
      runCatching { body.close() }
      runCatching { response.close() }
    }
  }

  companion object {
    private const val TAG = "EmbyStreamProxy"

    /** 路径前缀：`/s/<token>/<name>` */
    private const val PATH_PREFIX = "s"

    /** 票据有效期：足够看完一部长片，又不至于长期驻留 */
    private const val TICKET_TTL_MS = 6 * 60 * 60 * 1000L

    /**
     * 拉流专用客户端：**读超时必须关掉**。
     *
     * 播放器缓冲满了会停止读 socket，本机代理跟着阻塞在回写，上游这条连接就空着；
     * 通用拉流档给的是 120 秒读超时，一旦空过这个时长，恢复播放时连接已经作废，
     * 表现是「暂停久一点回来就卡住」。`newBuilder()` 派生保证仍与全局共用连接池。
     */
    private val upstreamClient by lazy {
      EmbyHttp.streaming.newBuilder()
        .readTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
        .build()
    }

    @Volatile
    private var instance: EmbyStreamProxy? = null

    /**
     * 取单例（首次调用时启动回环服务）。
     *
     * 读超时必须为 0（永不超时）：播放器缓冲满后会**暂停读 socket**，
     * NanoHTTPD 默认的 5 秒读超时一到连接就废了，表现是「播一会儿突然停」。
     */
    fun getInstance(): EmbyStreamProxy =
      instance ?: synchronized(this) {
        instance ?: EmbyStreamProxy().also {
          runCatching { it.start(0, true) }
            .onFailure { error -> Log.w(TAG, "回环服务启动失败：${error.message}") }
          instance = it
        }
      }
  }
}
