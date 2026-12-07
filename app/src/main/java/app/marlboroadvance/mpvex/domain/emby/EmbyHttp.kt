package app.marlboroadvance.mpvex.domain.emby

import android.os.Looper
import android.util.Log
import app.marlboroadvance.mpvex.BuildConfig
import app.marlboroadvance.mpvex.preferences.ApiProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 全App 共享的 OkHttp 基础设施（对应清单 1.3「网络层收口」）。
 *
 * ## 为什么要抽这个
 *
 * 原来项目里有 **6 个各自 `OkHttpClient.Builder()` 造出来的客户端**
 * （[EmbyClient] / `EmbyDownloadManager` / `EmbyImageLoader` / `PlayerActivity` /
 * `NetworkStreamingProxy` / `UpdateFeature`），后果是：
 *
 * - **连接池不共享** —— 6 套连接、6 套线程池，反复进出页面就在建/毁 TCP 连接；
 * - **token 注入靠手写** —— `X-Emby-Token` 与 `?api_key=` 在 `EmbyClient` 里各写了 6 处；
 * - **重试 / 超时 / 日志各不相同** —— 同一个请求在不同入口表现不一样；
 * - **401 只能靠上层手动 `ensureLoggedIn` 补**，token 过期时用户看到的是
 *   「筛选面板空着」这种莫名其妙的表现。
 *
 * ## 现在
 *
 * 统一到这里，按 [shared]（默认策略，全 App 通用） / [streaming]（长连接、大超时）
 * / [images]（图片，超时短、并发高）三种档位派生。派生实例**共用同一个连接池**
 * （[connectionPool]）与线程池，所以连接是真的复用的，不是各建各的。
 */
object EmbyHttp {

  private const val TAG = "EmbyHttp"

  /**
   * 全 App 共享的连接池。
   *
   * 关键点：所有派生客户端都传入**同一个** [okhttp3.ConnectionPool] 实例，
   * 否则「共享」只是嘴上说说 —— OkHttp 的连接复用完全由它决定。
   * 5 个空闲连接、5 分钟存活是 OkHttp 默认值，这里显式写出来便于调。
   */
  private val connectionPool = okhttp3.ConnectionPool(5, 5, TimeUnit.MINUTES)

  /**
   * 统一的 UA。
   *
   * ⚠️ **拉流必须与 [EmbyClient.STREAM_USER_AGENT] 保持一致**：网盘直链的签名常把UA
   * 算进校验，探测与真正拉流两边不一致时会「探测能过、播放被 403」
   * （这个坑踩过，见 player.md）。
   *
   * 这里不缓存具体字符串，而是每次请求现取 [EmbyUserAgent] —— 用户在设置里
   * 换了身份后，下一次请求就会带上新 UA，不必重启进程。
   */
  private val USER_AGENT: String get() = EmbyUserAgent.current()

  /**
   * 401 自动重登回调。
   *
   * 由 [EmbyClient] 在登录成功后注入：**只有真正发起过请求才可能收到 401**，
   * 而重登动作放在这里（而不是每个调用点）才能一处收口。
   */
  @Volatile
  var onUnauthorized: (() -> Unit)? = null

  /**
   * 全 App 默认客户端：连接池共享、token 由 [authInterceptor] 注入、401 自动重登一次。
   *
   * [authInterceptor] 只是把 token 塞进 header；真正需要 `?api_key=` 的场景
   * （要拼完整 URL 交给播放器 / 图片组件的那几处）仍走
   * [EmbyClient.authedRequestWithApiKey]，别混。
   */
  val shared: OkHttpClient by lazy { baseBuilder().build() }

  /** 拉流档：连接 / 读超时都放宽（长视频、慢网盘直链）。仍与 [shared] 共享连接池。 */
  val streaming: OkHttpClient by lazy {
    baseBuilder()
      .connectTimeout(30, TimeUnit.SECONDS)
      .readTimeout(120, TimeUnit.SECONDS)
      .build()
  }

  /** 图片档：超时短（列表里等不起）、并发多。 */
  val images: OkHttpClient by lazy {
    baseBuilder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .build()
  }

  /**
   * 探活档：**不带重试**、超时压到秒级。
   *
   * 用途只有一个：判断「这台服务器此刻通不通」（主备切换的判据，见 [EmbyFailoverController]）。
   * 不能复用 [shared] —— 它的重试拦截器会给一次失败补 0.5s + 1s 的退避再试两轮，
   * 一次 3 秒的探活会被拖成 10 秒以上，探活自己就成了"故障"。
   */
  val health: OkHttpClient by lazy {
    baseBuilder(withRetry = false)
      .connectTimeout(3, TimeUnit.SECONDS)
      .readTimeout(4, TimeUnit.SECONDS)
      .callTimeout(6, TimeUnit.SECONDS)
      .build()
  }

  /**
   * 地址竞速档：比 [health] 更短。
   *
   * 用途：同一台服务器的两个入口（内网 / 公网）**并发**探活，谁先通就用谁
   * （见 [EmbyEndpointResolver]）。这里等不起 [health] 的 6 秒 —— 在外地时内网那个
   * 地址注定不通，判定越慢用户开 App 越久。1s 连接 / 2s 读足够区分「通」和「不通」，
   * 真连得上的内网通常几十毫秒就回包了。
   */
  val probe: OkHttpClient by lazy {
    baseBuilder(withRetry = false)
      .connectTimeout(1, TimeUnit.SECONDS)
      .readTimeout(2, TimeUnit.SECONDS)
      .callTimeout(2, TimeUnit.SECONDS)
      .build()
  }

  /**
   * 请求最终失败的回报钩子（只在 [shared] 那档生效）。
   *
   * 主备切换要的是「用户正在用的时候到底连不连得上」，而不是定时探活的结论 ——
   * 所以判据放在真实请求链路上，省掉一大堆心跳流量。
   *
   * ⚠️ 回调发生在 OkHttp 的工作线程上，**必须立刻返回**：只做计数 / 起协程，
   * 别在这里做任何网络或阻塞操作。
   */
  @Volatile
  var onTransientFailure: ((host: String, port: Int) -> Unit)? = null

  /**
   * 协议策略来源（由 [app.marlboroadvance.mpvex.App] 建好容器之后注入）。
   *
   * 与 [installTokenSource] 同一个理由：本对象是 `object`，不参与 Koin 注入，直接
   * `get<NetworkPreferences>()` 会引入初始化顺序耦合。这里只存一个 lambda ——
   * **不读偏好、不建客户端**，所以只要注入早于第一次请求即可，不会拖慢启动。
   *
   * 默认 [ApiProtocol.Auto]：与 OkHttp 默认行为一致，即使没人注入也不会改变现状。
   */
  @Volatile
  private var protocolSource: () -> ApiProtocol = { ApiProtocol.Auto }

  /** [app.marlboroadvance.mpvex.App] 注入：当前该用哪种协议策略。 */
  fun installProtocolSource(source: () -> ApiProtocol) {
    protocolSource = source
  }

  /**
   * 最近一次 Emby API 响应实际协商到的协议。
   *
   * 存在的理由：协议有没有生效**在设置页上看不出来** —— 内网 `http://` 入口永远只会是
   * HTTP/1.1（ALPN 只在 TLS 握手里发生），用户打开「自动」后若没有读数，会以为开关坏了。
   * 这里留一份读数，设置页直接显示。
   */
  private val _lastProtocol = MutableStateFlow<ApiProtocolSnapshot?>(null)
  val lastProtocol: StateFlow<ApiProtocolSnapshot?> = _lastProtocol.asStateFlow()

  /**
   * 记录一次成功响应的协议（由 [EmbyHttpCore.execString] 调用）。
   *
   * 值没变就不发射：这是每个 API 请求都会走的热路径。
   */
  fun recordProtocol(protocol: Protocol, isHttps: Boolean) {
    val name = protocol.toString()
    val current = _lastProtocol.value
    if (current != null && current.protocol == name && current.isHttps == isHttps) return
    _lastProtocol.value = ApiProtocolSnapshot(name, isHttps)
  }

  /**
   * 当前策略对应的 OkHttp 协议列表。
   *
   * 两个模式都不会出现「列表里只剩 `HTTP_2`」的写法 —— 明文连接选不中 h2，会退回
   * `HTTP_1_1`；而 `H2_PRIOR_KNOWLEDGE` 不能与其他协议并列，索性不提供。
   */
  private fun protocolsByPreference(): List<Protocol> =
    when (runCatching { protocolSource() }.getOrDefault(ApiProtocol.Auto)) {
      ApiProtocol.Auto -> listOf(Protocol.HTTP_2, Protocol.HTTP_1_1)
      ApiProtocol.Http1Only -> listOf(Protocol.HTTP_1_1)
    }

  /**
   * 三个档位共同的 builder。
   *
   * ⚠️ 顺序有意义：重试拦截器放在**最后** add，才是最外层 ——
   * 这样它能看到最终响应（含 401）并决定是否重试。
   *
   * @param withRetry 探活档传 false：它要的是「一次就说清通不通」，重试会污染结论。
   */
  private fun baseBuilder(withRetry: Boolean = true): OkHttpClient.Builder {
    val builder =
      OkHttpClient.Builder()
        .connectionPool(connectionPool)
        // 协议策略在这里落地：只影响**新建连接**，已存在的连接不会重新协商。
        // 五档客户端都是进程级 lazy 单例，所以改偏好后要重启才生效（见 NetworkPreferences）。
        .protocols(protocolsByPreference())
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(userAgentInterceptor)
    if (withRetry) builder.addInterceptor(retryInterceptor)
    return builder
  }

  /** 统一 UA（每次请求现取，身份预设改了即时生效）。 */
  private val userAgentInterceptor =
    Interceptor { chain ->
      val req = chain.request()
      // 已经显式带 UA 的（例如按服务器来源拼的 Referer/UA 组）就不覆盖
      if (req.header("User-Agent") != null) {
        chain.proceed(req)
      } else {
        chain.proceed(req.newBuilder().header("User-Agent", USER_AGENT).build())
      }
    }

  /**
   * 指数退避重试 + 401 自动重登一次。
   *
   * 只重试**明确值得重试**的失败，避免把「服务器真的拒绝了」也重一遍：
   * - 连接失败 / 超时（`IOException`）：退避 0.5s → 1s 重试；
   * - 5xx、429：退避重试（服务端临时过载 / 限流）；
   * - **401**：先给 [onUnauthorized] 一次重登机会，重登后重放**一次**原请求。
   *   仅当请求头里的凭据等于当前服务器的 token 时才走这条路 —— 多服务器并发时
   *   别台的 401 不能用全局 token 重放（那等于串台）。
   *
   * ⚠️ 401 只重试一次 —— 重登还没成功就别无限循环了，那只会把服务器打挂。
   * ⚠️ 请求体能否重放取决于能不能重读，所以 body 非空时**不再重试**
   * （OkHttp 的 `oneShot` 标记就是干这个的），只对 GET 这类安全方法重试。
   */
  private val retryInterceptor =
    Interceptor { chain ->
      val req = chain.request()
      if (req.body?.isOneShot() == true) return@Interceptor chain.proceed(req)

      var lastErr: IOException? = null
      repeat(MAX_ATTEMPTS) { attempt ->
        try {
          val resp = chain.proceed(req)
          if (resp.code == 401 && attempt == 0) {
            val relogin = onUnauthorized
            // ⚠️ 只有「发出去的就是当前服务器的凭据」才值得重登重放。
            // 聚合检索会并发请求多台服务器，请求头里带的是各自 server.apiToken；
            // 若沿用全局 currentToken() 重放，等于把 A 台的 token 送给 B 台 ——
            // 现场表现为「某台偶尔搜不出来，换个词又好了」。
            // 凭据归属不明时原样返回 401，由调用方按「该台失败」收口。
            val sent = req.header(TOKEN_HEADER)
            if (relogin == null || sent.isNullOrEmpty() || sent != currentToken()) {
              return@Interceptor resp
            }
            // token 过期：先收掉这次响应（不关会泄漏连接），再试着重登
            resp.close()
            Log.i(TAG, "收到 401，尝试自动重登后重放请求：${req.url.encodedPath}")
            relogin()
            val retryReq = req.newBuilder().header(TOKEN_HEADER, currentToken()).build()
            return@Interceptor chain.proceed(retryReq)
          }
          if (shouldRetryCode(resp.code) && attempt < MAX_ATTEMPTS - 1) {
            resp.close()
            sleepBackoff(attempt)
            return@repeat
          }
          // 5xx / 429 重试用尽后依然是这个码：对主备切换来说这就等于「这台不可用」
          if (shouldRetryCode(resp.code)) notifyTransientFailure(req)
          return@Interceptor resp
        } catch (e: IOException) {
          lastErr = e
          if (attempt >= MAX_ATTEMPTS - 1) {
            notifyTransientFailure(req)
            throw e
          }
          Log.w(TAG, "请求失败（${e.message}），第 ${attempt + 1} 次重试", e)
          sleepBackoff(attempt)
        }
      }
      throw lastErr ?: IOException("请求失败")
    }

  /** 退避基数（毫秒）：0.5s → 1s → … */
  private const val BACKOFF_BASE_MS = 500L

  /** Emby 的鉴权头。401 重放要先比对「发出去的是不是当前服务器的凭据」 */
  private const val TOKEN_HEADER = "X-Emby-Token"

  /** 最多尝试次数（含首次） */
  private const val MAX_ATTEMPTS = 3

  /** 这些状态码值得重试：服务端临时过载 / 限流 */
  private fun shouldRetryCode(code: Int): Boolean = code in 500..599 || code == 429

  /**
   * 把「这次真的失败了」报给上层（主备切换用）。
   *
   * 吞掉回调里的一切异常：切换逻辑出问题绝不能反过来把请求本身搞挂。
   */
  private fun notifyTransientFailure(req: Request) {
    val cb = onTransientFailure ?: return
    if (!isServerHealthEvidence(req.url.encodedPath)) return
    runCatching { cb(req.url.host, req.url.port) }
  }

  /**
   * 这次失败能不能当成「服务器不可用」的证据。
   *
   * 图片 / 拉流必须排除 —— 它们的失败有一大半跟服务器本身无关：
   * strm 的真实媒体在网盘 CDN 上（403 / 限流 / 单张图坏掉都很常见），
   * 拿它们当判据会让好好的主服务器被误判成挂了。
   */
  private fun isServerHealthEvidence(path: String): Boolean {
    val prefix = EmbyPaths.PREFIX
    if (!path.startsWith("$prefix/")) return false
    if (path.contains("/Images/")) return false
    if (path.startsWith("$prefix/Videos/")) return false
    if (path.startsWith("$prefix/Audio/")) return false
    return true
  }

  /**
   * 指数退避的阻塞等待。
   *
   * ⚠️ 这里会`Thread.sleep`，所以**调用方绝不能是主线程**（清单 #20 建议项）。
   *
   * 为什么值得写死这个约束：它是 OkHttp `Interceptor.intercept` 里调的，
   * 而 OkHttp 的同步 `execute()` 由调用线程直接跑 —— 如果哪天某个 ViewModel
   * 在主线程上调了同步 execute（很常见的一时疏忽），退避最坏要睡
   * 0.5 + 1 = 1.5 秒两次共 3 秒，**必然 ANR**。
   * 断言的价值是把这种错误在第一次发生时就打出来，而不是靠线上 ANR 报告去反查。
   *
   * 只在 debug 生效：release 里 `Looper.getMainLooper()` 这类检查纯属浪费。
   * 也不抛异常 —— 万一真有人在主线程调了，让它照常睡完即可，
   * 已经有Log 了，没必要把功能打断。
   */
  private fun sleepBackoff(attempt: Int) {
    if (BuildConfig.DEBUG && Looper.myLooper() === Looper.getMainLooper()) {
      Log.e(
        TAG,
   "sleepBackoff 在主线程被调用（attempt=$attempt）。" +
    "这意味着某个同步 execute() 跑在了 UI 线程，退避会直接卡住界面最多 3 秒。" +
     "请把该调用包进 withContext(Dispatchers.IO)。",
      )
    }
    try {
      Thread.sleep(BACKOFF_BASE_MS shl attempt)
    } catch (e: InterruptedException) {
      Thread.currentThread().interrupt()
    }
  }

  /**
   * 当前 token。由 [EmbyClient] 在登录 / 换服务器时写入 [tokenHolder]。
   *
   * 单独放一个holder 是为了让本对象不必依赖 [EmbyClient] 的初始化顺序
   * （`EmbyClient` 初始化时又会用到这里的 client，容易互相卡住）。
   */
  @Volatile
  private var tokenHolder: () -> String = { "" }

  /** [EmbyClient] 注入：当前该用哪个 token。重登后重放请求时要用新 token。 */
  fun installTokenSource(source: () -> String) {
    tokenHolder = source
  }

  private fun currentToken(): String = tokenHolder()
}

/**
 * 一次 Emby API 响应实际协商到的协议快照（设置页展示用）。
 *
 * [protocol] 取 OkHttp 的 `Protocol.toString()`，即 `h2` / `http/1.1` 这类小写形式；
 * [isHttps] 用来解释「为什么是 h1」—— 明文入口本来就不参与 ALPN 协商。
 */
data class ApiProtocolSnapshot(val protocol: String, val isHttps: Boolean)
