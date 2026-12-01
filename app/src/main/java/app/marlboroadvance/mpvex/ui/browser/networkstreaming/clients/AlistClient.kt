package app.marlboroadvance.mpvex.ui.browser.networkstreaming.clients

import android.net.Uri
import android.util.Log
import app.marlboroadvance.mpvex.domain.network.NetworkConnection
import app.marlboroadvance.mpvex.domain.network.NetworkFile
import app.marlboroadvance.mpvex.domain.network.guessNetworkMimeType
import app.marlboroadvance.mpvex.utils.net.HttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import java.io.IOException
import java.io.InputStream
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap

/**
 * AList 原生 API 客户端（[app.marlboroadvance.mpvex.domain.network.NetworkProtocol.ALIST]）。
 *
 * ## 为什么放着 WebDAV 不用、单做一套
 *
 * 同一台 AList 服务器，WebDAV 与原生 API 的差别是数量级的：
 * - **列目录**：`POST /api/fs/list` 一个接口拿全目录（内部按每页 500 自动翻页补齐，
 *   见 [listInternal]），还白送每条的 `sign`（免认证直链签名）与 `thumb`；
 *   WebDAV 要一次 PROPFIND 再逐条取。
 * - **认证**：`POST /api/auth/login` 换一次 token，之后只带 `Authorization` 头。
 *   WebDAV 是 Basic，每请求都要解一次 Keystore 里的密码密文。
 * - **播放**：`fs/get` 给的 `raw_url` / 签名 `/d/` 直链可以直接丢给播放器，
 *   不用再走本地代理（WebDAV 必须过 [app.marlboroadvance.mpvex.ui.browser.networkstreaming.proxy.NetworkStreamingProxy]）。
 *
 * 契约实证来自 `D:\project\AlistClientN`（Flutter 版 AList 客户端）：
 * `lib/screen/login_screen.dart#_login`（登录）、`lib/entity/file_list_resp_entity.dart`
 * （列目录）、`lib/util/file_utils.dart#makeFileLink`（`/d/` 直链拼法）、
 * `lib/net/intercept.dart`（`Authorization` 是**裸 token**，不带 Bearer）。
 *
 * ## 连接管理（这一条是血泪教训，别改回去）
 *
 * 进程内**共用一个 [OkHttpClient]**（[sharedHttp]）。WebDavClient 那边是每次取流
 * 都 `OkHttpSardine()` 新建一个 —— 每个 Sardine 自带独立连接池与线程池，等于每张
 * 封面一条全新 TCP 连接、keep-alive 完全不复用，叠加错误路径上没关的响应体，连接
 * 与 fd 堆到耗尽就是「前 30 个文件夹正常、后面全挂」。
 *
 * 配套铁律：**response body 在所有出口都必须关闭**。成功路径交给调用方关流
 * （Coil 那边 okio 会传递关闭），错误路径在这里 [Response.close] —— 否则连接会一直
 * 挂在池里占着不放。
 *
 * ## ⚠️ 取文件必须带签名，`Authorization` 头在下载口上**完全无效**
 *
 * 这是「目录能正常列出来、但所有图片/封面全加载不出来」的根因，别再改回去。
 *
 * AList 服务端的下载路由是（源码 `server/router.go`）：
 * ```
 * g.GET("/d/<wildcard-path>", middlewares.Down(sign.Verify), downloadLimiter, handles.Down)
 * ```
 * ⚠️ 上面把 Gin 的通配段写成 `<wildcard-path>` 而不是原样抄：原样写会在这里制造
 *    「斜杠 + 星号」两个字符，而 **Kotlin 的块注释可以嵌套** —— 那两字符等于又开了
 *    一层块注释，会把整个类体吞进去，报错却是「文件末尾 Unclosed comment」，
 *    排查半天。写 KDoc 时别在注释正文里出现块注释起始符。
 * —— 注意它挂的是 `middlewares.Down`，**没有 `Auth`**。而 `middlewares.Down`
 * （源码 `server/middlewares/down.go`）只在 `needSign(...)` 为真时校验 `?sign=`，
 * 为真即：服务端开了「签名所有」（`conf.SignAll`）／该存储开了签名／目录设了密码。
 * 此时签名缺失或过期 → **401 直接 Abort**，请求里的 `Authorization` 根本没人读。
 *
 * 而 `/api/fs/list`（列目录）走的是 `middlewares.Auth`，照样只认 `Authorization`
 * —— 于是「目录能列、图片全挂」。见 [getFileStream] 的三级取值。
 */
class AlistClient(
  private val connection: NetworkConnection,
) : NetworkClient,
  SearchableNetworkClient {
  companion object {
    private const val TAG = "AlistClient"

    /** AList 的 `code` 字段：200 = 成功；401 = token 失效需要重登 */
    private const val CODE_OK = 200

    /**
     * 压缩包密码缺失 / 错误。⚠️ AList 用的是 **202**（`errs.WrongArchivePassword`），
     * 不是 401/403 —— 见 [AlistArchivePasswordException]。
     */
    private const val CODE_ARCHIVE_PASSWORD = 202

    /**
     * 登录需要两步验证码（`Invalid 2FA code`）。
     *
     * ⚠️ 服务端对「没带 `otp_code`」与「码不对」**回同一个码**，见 `server/handles/auth.go`
     * 的 `totp.Validate` 分支 —— 所以这里只能靠「这次带没带码」自己区分提示语。
     */
    private const val CODE_OTP_REQUIRED = 402

    /**
     * 无权限 / 目录密码不对。
     *
     * AList 把两件事合成一句 `"password is incorrect or you have no permission"`，
     * 客户端无法分辨，只能按「先当密码处理」走（见 [AlistPasswordRequiredException]）。
     */
    private const val CODE_ACCESS_DENIED = 403

    /** 解压任务轮询间隔：任务本身在服务端跑，1.2s 足够让进度条看起来是连续的 */
    private const val TASK_POLL_INTERVAL_MS = 1_200L

    /**
     * 解压任务轮询上限（10 分钟）。
     *
     * 超时**不代表失败** —— 大压缩包在服务端可能跑几十分钟，任务本身不会因为客户端
     * 不再轮询而中断。超时只是让对话框能收起来，别挂一个永远转的圈。
     */
    private const val TASK_POLL_TIMEOUT_MS = 10 * 60 * 1000L

    /** 服务端全库搜索每页条数（UI 触底续页，10 页封顶 = 500 条） */
    private const val SEARCH_PER_PAGE = 50

    /** 搜索结果最多拉几页：防止宽泛关键词把索引翻到底 */
    private const val SEARCH_MAX_PAGES = 10

    /** `public/settings` 里标识搜索索引开关的字段：`none` 表示关闭 */
    private const val JSON_SEARCH_INDEX = "search_index"

    /**
     * `fs/list` 每页条数 —— **必须是显式正数**，别写 0。
     *
     * AList 后端对 `per_page` 有归一化：`per_page <= 0` ⇒ **默认 200**，
     * `per_page > 500` ⇒ 截断成 500（官方 API 文档 `fs/list` 的归一化规则）。
     * 所以「per_page = 0 一次拿全」是个流传很广的误解：实际只拿前 200 条，
     * 大目录在界面上就只显示一部分。这里取服务端上限 500，配合翻页拉全。
     */
    private const val ALIST_PAGE_SIZE = 500

    /**
     * 翻页保护上限：500 × 50 = 25000 条。
     *
     * 用满即停并打日志，防的是「服务端 / 中间层忽略 page，每次都返回同一批」
     * 这类异常情形把列目录变成死循环（正常目录根本到不了这里）。
     */
    private const val MAX_LIST_PAGES = 50

    /**
     * 路径→签名 缓存的上限。超了**直接清空**而不是 LRU 淘汰 ——
     * 它只是「省掉一次 fs/get」的加速缓存，丢了最多多一个请求，
     * 不值得为它维护一套淘汰逻辑。
     */
    private const val SIGN_CACHE_CAP = 4000

    /**
     * `fs/put` 的路径头。服务端读它时会先 `url.QueryUnescape`，
     * 所以发出去的值必须已编码（见 [AlistClient.upload]）。
     */
    private const val FILE_PATH_HEADER = "File-Path"

    /**
     * 上传时的写块大小。
     *
     * 64KB 是 okio 内部 segment 的整数倍（8KB），既不会让 sink 频繁小块 flush，
     * 也不至于让进度回调一次跨太多（进度要看起来是「连续在动」）。
     */
    private const val UPLOAD_CHUNK = 64 * 1024

    /**
     * 进程内共享的 HTTP 客户端。
     *
     * 所有 AList 连接共用一份连接池与线程池：切连接、反复进出目录都能复用
     * keep-alive 连接。⚠️ 绝不要改成每次请求 new —— 见类 KDoc。
     */
    @Volatile
    private var sharedHttp: OkHttpClient? = null

    /**
     * 共享客户端对外只读入口。
     *
     * 封面（`fs/list` 的 `thumb`）与 AList 的 API **同源同 host**，走同一份连接池
     * 才能真正复用 keep-alive；另起一个客户端等于又开一套池子，正是类 KDoc 里
     * 点名的那个坑。所以这里放开成 `internal` 给
     * [app.marlboroadvance.mpvex.ui.browser.networkstreaming.photos.ApiThumbFetcher] 用。
     */
    internal fun http(): OkHttpClient =
      sharedHttp ?: synchronized(this) {
        sharedHttp ?: HttpClients.build(
          name = "alist",
          connectTimeoutSeconds = 15,
          // 读超时是「两次读到字节之间」的上限，不是整段下载的上限；
          // 大图 / 大文件下载走的是这个流，给足 60s
          readTimeoutSeconds = 60,
        ).also { sharedHttp = it }
      }
  }

  private val json = Json { ignoreUnknownKeys = true }

  /** AList 有官方写接口（fs/remove、fs/rename、fs/mkdir），其余三个协议没有 */
  override val supportsWrite: Boolean
    get() = true

  /** 登录换来的 token；游客模式（用户名密码皆空）恒为 null */
  @Volatile
  private var token: String? = null

  @Volatile
  private var connected = false

  /**
   * 服务端搜索能力探测结论，**只在本次连接会话内**缓存。
   *
   * ⚠️ 刻意不落盘：管理员随时可能在后台打开索引，重进连接必须重新问。
   * 本字段只为「一次会话里别每敲一个字都发一次探针」而存在，`disconnect()`
   * 会把它清回 [SearchCapability.Unknown]。`Unknown`（探测失败）不缓存，
   * 下次仍可重试。
   */
  @Volatile
  private var searchCapability: SearchCapability = SearchCapability.Unknown

  /**
   * 路径 → 签名 的进程内缓存（key = **相对路径**，与 [NetworkFile.path] 同一口径）。
   *
   * 每次 `fs/list` 服务端都会给每个条目带上 `sign`，顺手记一笔：之后取封面 / 取图
   * 就能直接拼出 `?sign=`，**省掉一次 `fs/get`**（一个 100 张图的目录就是 100 个请求）。
   * 取 [getFileMeta] 拿到的新签名同样会覆盖进来。
   *
   * ⚠️ 签名有时效，所以这里只当**加速缓存**用：取流失败就回落到 `fs/get`
   *   现换一个新鲜签名（见 [getFileStream]），再由 [failedSigns] 保证
   *   那个过期签名不会在下一次复活 —— 三者是一套，别单独改其中一个。
   */
  private val signCache = ConcurrentHashMap<String, String>()

  /**
   * **已被证伪**的签名（key = 相对路径，与 [signCache] 同口径；value = 失败过的那个签名）。
   *
   * ⭐ 这一张小表是「**点重载刷不出来、下拉刷新却能刷出来**」的根因解药，
   *     删掉它这个 bug 立刻回来。完整推导见 [getFileStream] 的 KDoc，这里只说结论：
   *
   * 签名会过期。过期后 `/d/?sign=` 就是 401，取流只能靠 `fs/get` 兜底 ——
   * 而 `fs/get` 对**同一个文件**返回的是**同一个**结果。如果那个结果本身取不到，
   * 「重载」只不过是把同一串字节再请求一遍：Error → Error，界面毫无变化。
   *
   * 更阴的是：调用方（Coil 的 Fetcher）手里攥着的是**列目录那一刻**的旧签名，
   * 它在 [getFileStream] 的第 ① 级里**优先级最高** —— 于是 `fs/get` 辛辛苦苦
   * 换来的新签名（被 [rememberSign] 写进了 [signCache]）永远排不上号，
   * 旧签名每一次都从第 ① 级满血复活。
   *
   * 所以：失败过的签名必须记下来、下一次**直接跳过**。
   *
   * ⚠️ 一个路径只记「最近失败的那一个」：同一路径极少同时存在两个有效签名，
   *    记一个就够阻断复活，不值得做成集合。来了新签名（[rememberSign]）立刻作废。
   */
  private val failedSigns = ConcurrentHashMap<String, String>()

  /** 缓存键：统一去掉首尾斜杠，`/电影/a.jpg` 与 `电影/a.jpg` 视为同一条 */
  private fun keyOf(path: String): String = path.trim('/')

  /**
   * 目录 → 「当前账号能不能在这里写」（取自 `fs/list` 返回的 `write` 字段）。
   *
   * 为什么需要：[NetworkClient.supportsWrite] 只回答「这个**协议**有没有写接口」，
   * 而 AList 还会按角色权限 / 元信息 / 只读存储决定**这一层目录**能不能写。
   * 两者混在一起时，只读挂载上照样弹「重命名 / 删除」，点了必然 403。
   *
   * ⚠️ 查不到就当「能写」：绝不能在老服务端 / 列目录失败时把入口全部藏掉。
   */
  private val dirWritable = ConcurrentHashMap<String, Boolean>()

  /** `public/archive_extensions` 的结果，会话内缓存一次（该接口是公开的，无需登录） */
  @Volatile
  private var archiveExtensionCache: Set<String>? = null

  /**
   * `task/decompress/info` 该用 POST 还是 GET —— null 表示还没试出来。
   * 见 [fetchTaskInfo]：不同部署注册的方法不同，试对一次后整个会话沿用。
   */
  @Volatile
  private var taskInfoUsesPost: Boolean? = null

  /**
   * 这个路径该带的**目录访问密码**（最近的祖先优先），见 [AlistSessionState.folderPassword]。
   *
   * 密码存在进程级的 [AlistSessionState] 里而不是本类字段：同一个连接在进程内可能被
   * 建出多个客户端实例（播放代理 / 封面加载各建一个），字段各存一份就要重输。
   */
  private fun passwordOf(path: String): String =
    AlistSessionState.folderPassword(connection.id, path).orEmpty()

  /** 这次请求**有没有**带过密码 —— 决定 403 的提示语是「需要密码」还是「密码不对」 */
  private fun hadPasswordFor(path: String): Boolean = passwordOf(path).isNotEmpty()

  /**
   * 把「业务码 403」翻译成具体原因后抛出（`fs/list` / `fs/get` / `fs/search` 共用）。
   *
   * 服务端的 403 有两个来源，消息体一模一样：
   * - 目录访问密码缺失 / 错误（`CanAccessWithRoles` 不过）；
   * - 角色权限不足（`PermissionDenied`）、路径越界（`JoinPath` 失败）。
   *
   * 处理策略：消息里带 `password` 就按密码问题抛 [AlistPasswordRequiredException]，
   * UI 会弹输入框（这次带过密码时则提示密码不对）；否则按「没权限」抛 [AlistApiException]，
   * 给一句人话，别把 `password is incorrect or you have no permission` 原样丢给用户。
   */
  private fun denied(path: String, message: String): Nothing {
    if (message.contains("password", ignoreCase = true)) {
      throw AlistPasswordRequiredException(keyOf(path), hadPasswordFor(path))
    }
    throw AlistApiException(CODE_ACCESS_DENIED, "没有权限访问「${keyOf(path).ifEmpty { "/" }}」")
  }

  /**
   * 记一笔签名（空值不记）。写缓存顺手做容量保护：超限直接清空，见 [SIGN_CACHE_CAP]。
   *
   * **来了一个新签名，就把这个路径的「已证伪」记录作废**（[failedSigns]）——
   *    这是整条链能自愈的关键：`fs/get` 换到新签名 ⇒ 记录清掉 ⇒
   *    下一次取流第 ① 级就能用新签名直连，不必再走一趟 `fs/get`。
   *    （`fs/list` 刷新列表时同理，一批新签名让整张表全部复位。）
   */
  private fun rememberSign(path: String, sign: String?) {
    if (sign.isNullOrBlank()) return
    val key = keyOf(path)
    if (signCache.size > SIGN_CACHE_CAP) {
      signCache.clear()
      failedSigns.clear()
    }
    if (signCache.put(key, sign) != sign) failedSigns.remove(key)
  }

  // ── URL 拼装 ──

  /** `http(s)://host:port/` —— 一定带结尾斜杠 */
  private fun serverRoot(): String {
    val protocol = if (connection.useHttps) "https" else "http"
    return "$protocol://${connection.host}:${connection.port}/"
  }

  /** `.../api/<endpoint>` */
  private fun api(endpoint: String): String = "${serverRoot()}api/$endpoint"

  /**
   * 内部记账的路径 → 交给 fs 系列接口（fs/list、fs/get）的路径。
   *
   * 我们的 path 一律相对 [NetworkConnection.path]（AList 的 base_path），
   * 与 WebDavClient 保持同一套约定。
   */
  private fun fsPath(path: String): String {
    val trimmed = path.trim('/')
    return if (trimmed.isEmpty()) "/" else "/$trimmed"
  }

  /**
   * `/d/<base path>/<path>?sign=<sign>` —— AList 的下载直链。
   *
   * 拼法照抄参考项目的 `_pathEncodeFull`：**按 `/` 切段、逐段编码、再拼回去**。
   * 整段丢给 [Uri.encode] 会把段内的 `/` 一起编掉，路径就废了。
   *
   * @param sign 有就拼上，这样这条链接**不带凭据也能取**（播放器 / 外部应用要用）。
   */
  private fun directUrl(path: String, sign: String?): String {
    val base = connection.path.trim('/')
    val rel = path.trim('/')
    val segments = buildList {
      if (base.isNotEmpty()) addAll(base.split('/').filter { it.isNotEmpty() })
      if (rel.isNotEmpty()) addAll(rel.split('/').filter { it.isNotEmpty() })
    }
    val encoded = segments.joinToString("/") { Uri.encode(it) }
    val url = "${serverRoot()}d/$encoded"
    return if (!sign.isNullOrBlank()) "$url?sign=$sign" else url
  }

  /**
   * 把 AList `fs/list` 返回的 `thumb` 归一化成绝对 URL。
   *
   * AList 给的 `thumb` 通常是**服务端相对路径**（如 `/d/photos/cat.jpg?sign=...`），
   * 少数部署（套了反代 / 自定义 site_url）会直接给完整 URL。两种情况都兜住：
   * 已经是 `http(s)://` 就原样返回；否则拼上 [serverRoot]（`...host:port/`，已带斜杠）。
   *
   * ⚠️ 这张图带的 `sign` 有时效，过期后这里拉不到 —— 正好由 [NetworkApiThumbnail]
   *   的失败回退接住，退回客户端生成（图片）或占位（视频）。
   */
  private fun resolveThumb(thumb: String): String {
    val t = thumb.trim()
    if (t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true)) {
      return t
    }
    val root = serverRoot()
    return if (t.startsWith("/")) "$root${t.removePrefix("/")}" else "$root$t"
  }

  // ── NetworkClient ──

  /**
   * 建立会话：登录（有账号时）→ 列一次根目录探活。
   *
   * ⚠️ **根目录加密不能当成连接失败**：`fs/list("/")` 在根挂了密码时回 403，
   *    但「能拿到 403」本身就证明地址、base path、token 全都是对的 —— 判定失败会让
   *    这条连接永远进不去（用户根本走不到输密码那一步，因为连浏览页都打不开）。
   *    所以 [AlistPasswordRequiredException] 与纯权限 403 都在这里放行，
   *    真正的密码交互发生在浏览页（见 `NetworkBrowserViewModel.loadFiles`）。
   */
  override suspend fun connect(): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        token = null
        // 用户名与密码都空 = 游客模式（参考项目的 guest 分支）：不登录，直接列目录探活
        if (connection.username.isNotBlank() || connection.password.isNotBlank()) {
          login()
        }
        // 探活：凭据 / base path 任一不对，这里就会 401 或 404 掉
        try {
          listInternal("/")
        } catch (e: AlistPasswordRequiredException) {
          Log.i(TAG, "根目录加密，认证本身已通过，交由浏览页要密码: ${connection.name}")
        } catch (e: AlistApiException) {
          if (e.code != CODE_ACCESS_DENIED) throw e
          Log.i(TAG, "根目录无读取权限，连接照常建立: ${connection.name}")
        }
        connected = true
      }.onFailure { e ->
        connected = false
        Log.w(TAG, "connect failed: ${connection.name}", e)
      }
    }

  override suspend fun disconnect() {
    withContext(Dispatchers.IO) {
      // ⭐ 尽力通知服务端注销会话：AList 会给每个 token 占一个「设备」位，
      //    超出上限时登录直接 403（`TooManyDevices`）。客户端只清本地 token 不注销，
      //    用户会攒出一堆僵尸会话，最后连自己都登不进来。
      //    ⚠️ 必须赶在 token 清空之前发，且失败只能吞掉（断开是本地动作，不能被网络拖住）。
      if (token != null) runCatching { getText("auth/logout", withAuth = true) }
      token = null
      connected = false
      // 断开 = 这一轮的会话 / 签名全部作废，别把旧签名留给下一次连接
      signCache.clear()
      failedSigns.clear()
      // 目录密码与「能不能写」都是这次会话探出来的，一起清掉
      AlistSessionState.clearFolderPasswords(connection.id)
      dirWritable.clear()
      // 搜索能力是运行期配置，换服务器 / 换账号 / 重连都必须重新探测
      searchCapability = SearchCapability.Unknown
      archiveExtensionCache = null
    }
  }

  override fun isConnected(): Boolean = connected

  /**
   * 这一层目录能不能写：协议有写接口 **且** 服务端 `fs/list` 的 `write` 没说不行。
   *
   * 查不到（没列过这一层 / 老服务端没这个字段）→ 沿用 [supportsWrite]，
   * 绝不能因为「还没列过」就把入口藏掉。
   */
  override fun isWritableAt(path: String): Boolean =
    if (!supportsWrite) false else dirWritable[keyOf(path)] ?: true

  override suspend fun listFiles(path: String, forceRefresh: Boolean): Result<List<NetworkFile>> =
    withContext(Dispatchers.IO) {
      runCatching { listInternal(path, forceRefresh) }
    }

  /**
   * 取文件流（网格缩略图 / 全屏大图 / 保存原图都走这里）。
   *
   * ## 取值顺序（每一级都可能救命，别删）
   *
   * 1. **`/d/` 直链 + 已知签名** —— 调用方给的（`fs/list` 现场拿的）优先，
   *    进程内签名缓存（[signCache]）其次。零额外请求，正常路径。
   * 2. **`fs/get`（AList 的 API）** 现换一个签名 / `raw_url`。
   *    ⚠️ 它给出的地址有**两个**，必须都试：`raw_url` 是对象存储直链，
   *    `sign` 是服务端现算的下载签名。以前只试 `raw_url`，它一坏整条链就断在这。
   *
   * ## ⭐⭐ 为什么「重载」刷不出来、下拉刷新却能刷出来（本方法最重要的一条）
   *
   * 真机反馈原话：「偶尔有几个没刷出封面图，然后重载也刷不出来」，
   * 而「正屏下拉刷新能刷出来」。三个现象串起来，根因就在这个方法里：
   *
   * - 签名**有时效**。过期后第 1 级的 `/d/?sign=` 就是 401，只能靠 `fs/get` 兜底。
   * - 而 `fs/get` 对**同一个文件**返回的是**同一个**结果。如果这个结果本身
   *   取不到（`raw_url` 过期 / 指向服务端内网地址 / 新签名也没用），
   *   那么「重载」只不过是把同一串字节**再请求一遍**：
   *   状态 Error → Error，界面上就是「点了没反应」。
   * - **下拉刷新**不一样：它重新 `fs/list`，服务端给一批**全新的签名**，
   *   第 1 级直接成功。所以「下拉刷新能刷出来、重载刷不出来」——
   *   差别不在缓存，在**签名新不新**。
   *
   * 雪上加霜的一脚：调用方（Coil 的 Fetcher）手里攥着的是**列目录那一刻**的
   * 旧签名，它在第 1 级里优先级最高 —— `fs/get` 换来的新签名被
   * [rememberSign] 写进了 [signCache]，却永远排不上号，旧签名每一次都满血复活。
   *
   * 解药两半，缺一不可：
   * - **[failedSigns]**：失败过的签名记下来，下一次**跳过它**，别再复活；
   * - 第 2 级把 `raw_url` 和 `/d/?sign=<新签名>` **都试一遍**。
   *
   * 两条都上了之后，链条是自愈的：失败 → 跳过旧签名 → `fs/get` 换新签名 →
   * 成功 → [rememberSign] 作废证伪记录 → 之后又回到零额外请求的快路。
   *
   * ⚠️ 刻意**不**在成功路径上先调 `fs/get`：列目录已经把签名带回来了，
   *    取流就该是最后一跳；`fs/get` 只在失败时补。
   */
  override suspend fun getFileStream(path: String, sign: String?): Result<InputStream> =
    withContext(Dispatchers.IO) {
      try {
        val key = keyOf(path)

        // ① /d/ 直链（带上已知签名）。⚠️ 已证伪的签名必须跳过，见 KDoc。
        val failed = failedSigns[key]
        val known = listOfNotNull(
          sign?.takeIf { it.isNotBlank() },
          signCache[key],
        ).distinct().filter { it != failed }

        for (s in known) {
          val attempt = runCatching { openStream(directUrl(path, s)) }
          if (attempt.isSuccess) {
            failedSigns.remove(key)
            return@withContext Result.success(attempt.getOrThrow())
          }
          Log.w(TAG, "/d/ 直链取流失败: $path | ${attempt.exceptionOrNull()?.message}")
        }
        // 把失败的那个签名记下来。少了这一行，下一次（用户点「重载」）
        // 又会优先用它，而 fs/get 给的是同一个结果 ⇒ 重试永远撞同一堵墙。
        if (known.isNotEmpty()) {
          // 容量保护：这张表只按 path 记一条，超限直接清空（和 signCache 同口径）
          if (failedSigns.size > SIGN_CACHE_CAP) failedSigns.clear()
          failedSigns[key] = known.last()
        }

        // ② 兜底：fs/get —— 走 AList 的 API 现换一个签名 / raw_url。
        //    用户说「我是 alist 协议的，刷新应该要走 alist 的 api」，就是这一跳。
        Log.w(TAG, "改用 fs/get 换签名重试: $path")
        val meta = getFileMeta(path)
        val freshSign = meta.sign.takeIf { it.isNotBlank() }
        val urls = buildList {
          // raw_url：部分驱动直出对象存储直链，绕过 AList 更快
          if (!meta.isDir) meta.rawUrl.takeIf { it.isNotBlank() }?.let { add(it) }
          // ⚠️ 但 raw_url 也会过期 / 指错（典型是服务端自己的内网地址）——
          //    新签名这条必须也试。以前漏了它，raw_url 一坏整条链就断在这里，
          //    而且重载也救不回来（fs/get 每次返回同一个坏 raw_url）。
          add(directUrl(path, freshSign))
        }.distinct()

        var lastError: Throwable? = null
        for (url in urls) {
          val attempt = runCatching { openStream(url) }
          if (attempt.isSuccess) {
            failedSigns.remove(key)
            return@withContext Result.success(attempt.getOrThrow())
          }
          lastError = attempt.exceptionOrNull()
          Log.w(TAG, "fs/get 给出的地址取流失败: $url | ${lastError?.message}")
        }
        throw lastError ?: IOException("fs/get 没给出可用地址: $path")
      } catch (e: Exception) {
        Log.w(TAG, "取流失败: $path", e)
        Result.failure(e)
      }
    }

  /**
   * GET 一个取流地址，返回字节流。
   *
   * 两道防线，缺一不可：
   * 1. **非 2xx 一律抛**（[execute] 兜住）—— AList 缺签名时就是 401；
   * 2. **`text/html` 也抛** —— AList 的静态兜底会把没匹配上的路径渲染成前端页面
   *    （HTTP 200 + `index.html`）。放它过去 Coil 只会在解码阶段失败，症状是
   *    「图片全挂、却一条错都没有」，比直接失败难查得多。
   *
   * ⚠️ 成功路径**不关**流：它交给调用方（Coil 的 okio 会传递关闭）。
   */
  private fun openStream(url: String): InputStream {
    val response =
      execute(
        Request.Builder()
          .url(url)
          .get()
          // 下载口不读这个头（见类 KDoc），带上纯属无害 + 兼容非标准部署
          .apply { authHeader()?.let { header("Authorization", it) } }
          .build(),
      )
    val contentType = response.header("Content-Type").orEmpty()
    if (contentType.contains("text/html", ignoreCase = true)) {
      response.close()
      throw IOException("AList 返回的是网页而不是文件（下载路径没生效）: $url")
    }
    return response.body?.byteStream()
      ?: run {
        response.close()
        throw IOException("AList 返回空响应体: $url")
      }
  }

  /**
   * 给播放器的直链。
   *
   * 优先用 `fs/get` 的 `raw_url`（部分驱动直出对象存储直链，绕过 AList 更快），
   * 没有就用带 `sign` 的 `/d/` 链接 —— 两者都**不需要鉴权头**，播放器可以直连，
   * 不用起本地代理。
   */
  override suspend fun getFileUri(path: String): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        val meta = runCatching { getFileMeta(path) }.getOrNull()
        val rawUrl = meta?.rawUrl?.takeIf { it.isNotBlank() }
        val url = rawUrl ?: directUrl(path, meta?.sign?.takeIf { it.isNotBlank() })
        Uri.parse(url)
      }
    }

  /**
   * 签名直链的**零请求**版本：只用手上已有的签名本地拼 URL，拼不出来返回 null。
   *
   * 取哪个签名，优先级与 [getFileStream] 第 ① 级完全一致：
   * 1. 调用方给的（`fs/list` 现场带回来的，见 [NetworkFile.sign]）；
   * 2. 进程内 [signCache]（同样是 `fs/list` / `fs/get` 顺手记的）。
   *
   * ⚠️ 已被 [failedSigns] 证伪的那个**必须跳过**：用它等于明知 401 还去撞一次，
   *    白白把播放器卡在那儿等一个必然失败的响应。
   *
   * ## 为什么值得单独开一个方法
   *
   * 连播队列是「整个目录逐条算地址」。走 [getFileUri] 就是每条一次 `fs/get`：
   * 100 条视频 = 100 次串行网络往返，真机上十几秒起步 —— 现象是「点了视频，
   * 过很久才弹出播放器」。而 `fs/list` 早就把签名给全了，这里只是把字符串拼起来，
   * 100 条也就几十微秒。所以**默认路径必须是它**，`fs/get` 只当兜底。
   *
   * 注意：这里刻意**不走 `raw_url`**（那要 `fs/get` 才有）。`/d/?sign=` 同样支持
   * Range（能拖动），对播放器没有功能损失。
   */
  override fun directUriOrNull(path: String, sign: String?): Uri? {
    val key = keyOf(path)
    val failed = failedSigns[key]
    val fresh =
      listOfNotNull(sign?.takeIf { it.isNotBlank() }, signCache[key])
        .firstOrNull { it != failed }
        ?: return null
    return Uri.parse(directUrl(path, fresh))
  }

  /**
   * 文件详情（[getFileUri] 与将来的直链下载都要用）。
   *
   * [NetworkFile.sign] 就出自这里与 `fs/list`：签名有时效，取一次用一次，别长期缓存。
   */
  suspend fun getFileSize(path: String): Result<Long> =
    withContext(Dispatchers.IO) {
      runCatching { getFileMeta(path).size }
    }

  // ── 服务端全库搜索（SearchableNetworkClient）──

  /**
   * 探测服务端是否开了搜索索引。
   *
   * ⚠️ 判据是 **`GET /api/public/settings` 的 `search_index` 字段**，与 AlistClientN
   *（`lib/util/user_controller.dart#loadSettings`）完全一致：`none`（或缺失）＝关闭，
   * 其它值（`database` / `bleve` / `meilisearch`）＝开启。
   *
   * 为什么不用「空关键词探针」：AList 的 `fs/search` 对 `keywords = ""` 会按业务错误
   * 返回（关键词为空），并不代表索引没开；拿它当判据会把「开了索引」误判成
   * `Unavailable` —— 症状就是入口死活不出、真机上怎么搜都没结果。public/settings
   * 是公开接口（无需登录），且是索引开关的**唯一权威来源**。
   *
   * 结论在 [searchCapability] 里缓存到本次会话结束：
   * - `Available` / `Unavailable` 会缓存，避免每进一层目录都发一次；
   * - `Unknown`（网络异常 / 超时）**不缓存**，下次仍可重试，也符合「管理员随时可能
   *   打开索引，下次连接必须重新问」的要求（断连时字段会被清空）。
   */
  override suspend fun probeSearch(): SearchCapability =
    withContext(Dispatchers.IO) {
      val cached = searchCapability
      if (cached is SearchCapability.Available || cached is SearchCapability.Unavailable) {
        return@withContext cached
      }
      val outcome =
        runCatching {
          val raw = getText("public/settings", withAuth = false)
          // 手动取字段而不是反序列化成 DTO：public/settings 有几十个字段，
          // 任何一个类型对不上都会让整个 DTO 解析失败，而这里只关心 search_index 一个。
          val root = json.parseToJsonElement(raw).jsonObject
          // 兼容两种形态：AList 直接返回扁平设置对象；个别反代/新版包在 {code,data} 里。
          val indexElem =
            root[JSON_SEARCH_INDEX]
              ?: root["data"]?.jsonObject?.get(JSON_SEARCH_INDEX)
          val index = indexElem?.takeIf { it is JsonPrimitive }?.jsonPrimitive?.content
          if (index.isNullOrBlank() || index.equals("none", ignoreCase = true)) {
            // 只有明确读到「关」才下 Unavailable 结论（会被缓存）。
            SearchCapability.Unavailable(SearchUnavailableReason.INDEX_DISABLED)
          } else {
            SearchCapability.Available
          }
        }.getOrElse {
          // ⚠️ 探测异常一律 Unknown（不缓存、下次可重试）。这里若把网络抖动也算成
          // Unavailable，结论会被会话缓存，本次连接内再也不会重试 —— 入口就永久消失。
          SearchCapability.Unknown
        }

      // 只对「问清楚了」的结论做会话内缓存；网络类 Unknown 留给下次重试
      if (outcome is SearchCapability.Available || outcome is SearchCapability.Unavailable) {
        searchCapability = outcome
      }
      outcome
    }

  /**
   * 执行一次全库搜索。
   *
   * 结果项**没有 sign / thumb**（服务端不给），[NetworkFile] 相应置 null；起播靠既有
   * `getFileUri` → `fs/get` 回落链换签名，封面走占位回退，都不需要新代码。
   *
   * `hasMore` 以 `content.size >= perPage` 为准而非 `total`——索引脏时 total 可能
   * 与实际条数不符；同时受 [SEARCH_MAX_PAGES] 封顶，避免宽泛关键词把索引翻到底。
   */
  override suspend fun search(
    keyword: String,
    page: Int,
    perPage: Int,
  ): Result<SearchPage> =
    withContext(Dispatchers.IO) {
      runCatching {
        val parsed = postSearch(keyword, page, perPage)
        if (parsed.code != CODE_OK) {
          // 只把错误抛给 UI 显示，不动 searchCapability —— 「服务端是否开了索引」
          // 由 public/settings 唯一判定，一次搜索失败（关键词问题 / 网络抖动 /
          // 索引临时重建）不代表索引被关。若在 Here 降级并缓存，入口会永久消失。
          throw AlistApiException(parsed.code, parsed.message.ifBlank { "搜索失败" })
        }
        val data = parsed.data
        val items = data?.content.orEmpty()
        val hits = items.mapNotNull { it.toSearchHit() }
        SearchPage(
          hits = hits,
          total = data?.total ?: 0,
          page = page,
          hasMore = page < SEARCH_MAX_PAGES && items.size >= perPage,
        )
      }
    }

  /**
   * 发一次 `fs/search`，返回解析后的完整响应（**不校验业务码**，交给调用方判定原因）。
   *
   * 业务码 401 会抛 [AlistApiException]，借 [withAuthRetry] 重登一次再试；HTTP 层 401
   * 由 [execute] 抛出，同样走这条重登链。
   *
   * `parent` 用 [fsPath] 的空路径（即 `/`）——与 `listFiles("/")` 完全同源，只搜
   * **本连接挂载点**，不会捞出用户在这个连接里根本点不进去的结果。
   */
  private fun postSearch(
    keyword: String,
    page: Int,
    perPage: Int,
  ): AlistResp<AlistSearchData> =
    withAuthRetry {
      val raw =
        postJson(
          endpoint = "fs/search",
          body =
            buildJsonObject {
              put("parent", fsPath(""))
              put("keywords", keyword)
              put("scope", 0)
              put("page", page)
              put("per_page", perPage)
              // ⚠️ 搜索也要带根目录的密码：parent 是挂载点根，根被加密时
              //    `CanAccess` 一样会拦（服务端不区分「列目录」与「搜索」）
              put("password", passwordOf(""))
            },
          withAuth = true,
        )
      val parsed = json.decodeFromString<AlistResp<AlistSearchData>>(raw)
      if (parsed.code == 401) throw AlistApiException(401, parsed.message)
      if (parsed.code == CODE_ACCESS_DENIED) denied("", parsed.message)
      parsed
    }

  /**
   * 把搜索结果里的 `parent`（AList 绝对路径，可能含 base path）转成**项目内部相对路径**
   * 口径，与 `fs/list` 拼出来的 [NetworkFile.path] 完全一致——否则点结果跳目录 / 起播
   * 会因路径对不上而失效。
   *
   * 剥掉 [app.marlboroadvance.mpvex.domain.network.NetworkConnection.path] 前缀；
   * 不在该前缀下的（异常数据）保留原样，至少不会丢信息。
   */
  private fun relativeParentOf(absoluteParent: String): String {
    val trimmed = absoluteParent.trim('/')
    val base = connection.path.trim('/')
    if (base.isNotEmpty() && (trimmed == base || trimmed.startsWith("$base/"))) {
      return trimmed.removePrefix(base).trim('/')
    }
    return trimmed
  }

  private fun AlistSearchItem.toSearchHit(): SearchHit? {
    val itemName = name
    if (itemName.isBlank()) return null
    val relParent = relativeParentOf(parent)
    val path = if (relParent.isEmpty()) itemName else "$relParent/$itemName"
    val file =
      NetworkFile(
        name = itemName,
        path = path,
        size = size,
        isDirectory = isDir,
        lastModified = 0L,
        mimeType = if (isDir) null else guessNetworkMimeType(itemName),
        sign = null,
        thumb = null,
      )
    return SearchHit(
      file = file,
      parentLabel = if (relParent.isEmpty()) "/" else "/$relParent",
    )
  }

  // ── 写操作（AList 官方 API） ──
  // 契约实证自 `D:\project\AlistClientN` 的请求实体：
  //   `lib/entity/file_remove_req.dart`  → {dir, names[]}
  //   `lib/entity/file_rename_req.dart`  → {path, name}
  //   `lib/entity/mkdir_req.dart`        → {path}
  // SMB / FTP / WebDAV 三个客户端都没实现写操作，所以这些只挂在 AlistClient 上，
  // 由 [NetworkClient.supportsWrite] 向 UI 声明「我支持」。

  /**
   * `POST /api/fs/remove`：删除。
   *
   * ⚠️ **不可逆**（无回收站），调用方必须先在 UI 上二次确认。
   *
   * @param dir 父目录（相对 base path，如 `/电影`）
   * @param names 要删的**文件名**列表（不是完整路径，也不是目录）
   */
  suspend fun remove(dir: String, names: List<String>): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(names.isNotEmpty()) { "没有要删除的文件" }
        withAuthRetry {
          postJsonChecked(
            endpoint = "fs/remove",
            body = buildJsonObject {
              put("dir", fsPath(dir))
              putJsonArray("names") { names.forEach { add(it) } }
            },
          )
        }
        Unit
      }
    }

  /** `POST /api/fs/rename`：重命名。`path` 是完整路径，`name` 是**新文件名** */
  suspend fun rename(path: String, newName: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = newName.trim()
        require(trimmed.isNotEmpty()) { "名称不能为空" }
        require(trimmed.none { it == '/' }) { "名称不能包含 /" }
        withAuthRetry {
          postJsonChecked(
            endpoint = "fs/rename",
            body = buildJsonObject {
              put("path", fsPath(path))
              put("name", trimmed)
            },
          )
        }
        Unit
      }
    }

  /**
   * `POST /api/fs/mkdir`：新建文件夹。
   *
   * @param path 待建目录的**完整路径**（如 `/电影/新文件夹`）
   */
  suspend fun mkdir(path: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        withAuthRetry {
          postJsonChecked(
            endpoint = "fs/mkdir",
            body = buildJsonObject { put("path", fsPath(path)) },
          )
        }
        Unit
      }
    }

  /**
   * `POST /api/fs/move`：移动（同一次调用可以带多个名字）。
   *
   * @param srcDir 源**目录**（相对 base path）
   * @param dstDir 目标**目录**
   * @param names 要移动的**文件名**列表（不是完整路径）
   *
   * ⚠️ **目标重名时的行为取决于底层驱动**：有的直接覆盖、有的回错、有的生成
   * `name(1).ext`。所以工具箱在移动前会先自己查一遍目标目录、把重名文件改名
   * （见 `toolbox/NetworkToolboxExecutor`），不把这件事交给服务端猜。
   */
  suspend fun move(srcDir: String, dstDir: String, names: List<String>): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(names.isNotEmpty()) { "没有要移动的文件" }
        withAuthRetry {
          postJsonChecked(
            endpoint = "fs/move",
            body = buildJsonObject {
              put("src_dir", fsPath(srcDir))
              put("dst_dir", fsPath(dstDir))
              putJsonArray("names") { names.forEach { add(it) } }
            },
          )
        }
        Unit
      }
    }

  /**
   * `POST /api/fs/copy`：复制（同一次调用可以带多个名字）。
   *
   * 请求体与 [move] **完全同构**（`src_dir` / `dst_dir` / `names[]`），
   * 这是 AList 官方 `fs/copy` 的契约 —— 两个接口本来就是一对。
   *
   * @param srcDir 源**目录**（相对 base path）
   * @param dstDir 目标**目录**
   * @param names 要复制的**文件名 / 目录名**列表（不是完整路径）
   *
   * ⚠️ **目标重名时的行为取决于底层驱动**（同 [move]）：覆盖 / 报错 / 自动改名都有。
   *    重名一律在调用方先处理（[app.marlboroadvance.mpvex.ui.browser.networkstreaming.ops.NetworkFileOps]
   *    用「临时目录中转 + 改名」的办法拿到 `name(1).ext`），**绝不把「要不要覆盖」
   *    这件不可逆的事交给服务端猜**。
   */
  suspend fun copy(srcDir: String, dstDir: String, names: List<String>): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(names.isNotEmpty()) { "没有要复制的文件" }
        withAuthRetry {
          postJsonChecked(
            endpoint = "fs/copy",
            body = buildJsonObject {
              put("src_dir", fsPath(srcDir))
              put("dst_dir", fsPath(dstDir))
              putJsonArray("names") { names.forEach { add(it) } }
            },
          )
        }
        Unit
      }
    }

  /**
   * `PUT /api/fs/put`：**流式上传**一个文件。
   *
   * ## 契约（容易踩的两点）
   *
   * 1. **路径放在 `File-Path` 头里，而且必须百分号编码**。
   *    服务端 `handles.FsPut` 第一件事就是 `url.QueryUnescape(header)` —— 也就是说
   *    它**假定你编过**。不编码时文件名里的 `+` 会被解成空格、`%` 会被当成转义前缀，
   *    症状是「文件传上去了但名字变了 / 传一半报 404」。这里按 `/` 切段逐段编码
   *    （与 [directUrl] 同一套拼法），斜杠保持字面量，最稳。
   * 2. **必须给 `Content-Length`**（由 [RequestBody.contentLength] 提供）。AList 用它
   *    做进度与总量判断，走 chunked（长度未知）在部分驱动上会直接 500。所以
   *    [length] 传 `-1` 只用于「真的不知道大小」的场景，调用方最好先落临时文件。
   *
   * ## 为什么不用 `As-Task: true`
   *
   * 那是「交给服务端后台任务队列」，`fs/put` 会**立刻**返回 200。上传进度与成败
   * 都拿不到，只能去 `task/…` 轮询 —— 为了一个进度条引入一条任务查询链不划算。
   * 同步上传时响应体返回即代表落盘完成，正是我们要的语义。
   *
   * @param targetDir 目标**目录**（相对 base path，如 `电影` 或空串表示根）
   * @param name 目标文件名（不含路径）
   * @param length 字节数；未知传 `-1`（退化为 chunked，见上）
   * @param open 打开数据源。**会被调用多次**：401 重登后要能重新读一遍，
   *   所以必须返回一个**全新**的流，不能是已经消费过的那个。
   * @param onProgress 已发送字节数回调。⚠️ 在 OkHttp 的写线程上调用，
   *   实现里只该更新状态，别做重活（见 `NetworkUploadCenter` 的节流）。
   * @param isCancelled 每次写块前询问一次。返回 true 即抛异常中止 ——
   *   这是**唯一**能打断阻塞读的手段（协程取消打断不了 `InputStream.read`）。
   *
   * ## 没传完就把残缺文件删掉（v191）
   *
   * `fs/put` 是「服务端从头往目标路径写」，所以上传一旦中断（失败 / 用户取消 /
   * 单条取消 / 网络断 / 进程被杀前那一刻），**那个路径上会留半截文件**：
   * 云盘里多出一个「看起来完整、点开是坏的」视频，比直接失败更烦人。
   *
   * 收尾策略：失败时调 `fs/remove` 把这条删掉，但**只删这一次才出现的文件** ——
   * 目标位置原本就有东西（同名覆盖）时一律不动：
   *  · 老文件可能根本没被破坏（对象存储的 PUT 是原子的，中断只让新内容作废）；
   *  · 万一真被截断，删掉就是**把用户已有的数据弄丢**，比留个坏文件严重得多。
   *
   * 所以起传前先问一次 `fs/get`（一条小 JSON 请求，比 `fs/rename` 便宜得多，
   * 后者在对象存储驱动上是「整文件复制 + 删除」）：
   *  · 查到 ⇒ [UploadTargetExisted.Before] ⇒ 不删；
   *  · 明确「不存在」⇒ [UploadTargetExisted.New] ⇒ 失败就删；
   *  · 查不到（网络 / 鉴权 / 超时）⇒ [UploadTargetExisted.Unknown] ⇒ 保守不删。
   *
   * @param onPartialCleaned 真的删掉了残留文件时回调一次（参数是**服务器上的完整路径**，
   *   形如 `电影/流浪地球.mkv`）。调用方（上传中心）要把它写进那一行的失败原因里 ——
   *   「失败了 + 为什么 + 已清掉服务器上哪个文件」三句话缺一句，用户就会自己去云盘里翻半天。
   * @return [UploadVerify]：`Confirmed` = 传完回查过服务端字节数且一致 —— **这是手机里那份
   *   原文件可以删除的唯一前提**；`Unverified` = 传上去了但没问出来（照常算成功，
   *   本地那份必须留着）。大小对不上时直接抛错，不会返回。
   */
  suspend fun upload(
    targetDir: String,
    name: String,
    length: Long,
    contentType: String?,
    open: () -> InputStream,
    onProgress: (sent: Long) -> Unit = {},
    isCancelled: () -> Boolean = { false },
    onPartialCleaned: (String) -> Unit = {},
  ): Result<UploadVerify> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(name.isNotBlank()) { "文件名不能为空" }
        val fullPath = joinPath(targetDir, name)
        // 先记一笔「这个位置原本有没有东西」，见上面 KDoc 的三态说明
        val existed = targetExistedBefore(fullPath)
        try {
          var retried = false
          while (true) {
            try {
              putOnce(fullPath, length, contentType, open, onProgress, isCancelled)
              break
            } catch (e: AlistApiException) {
              // 与 withAuthRetry 同一套自愈：token 过期（默认 48h）就重登一次。
              // ⚠️ 不能直接复用 withAuthRetry：它的 block 是不可重放的普通 lambda，
              //    而这里重试必须重新 open() 一遍数据源 —— 第一次的流已经写光了。
              if (e.code == 401 && !retried && token != null) {
                retried = true
                Log.w(TAG, "上传 token 失效，重新登录后重试一次: $fullPath")
                token = null
                if (connection.username.isNotBlank() || connection.password.isNotBlank()) {
                  val relogin = runCatching { login() }
                  // 重登撞上两步验证：把 OTP 异常抛给 UI 收码，别在这儿吞成「上传失败」
                  (relogin.exceptionOrNull() as? AlistOtpRequiredException)?.let { throw it }
                }
                continue
              }
              throw e
            }
          }
          // 回查（见 [verifyUploaded]）：把「驱动收下了」变成「服务端确实有这么大一个文件」。
          // 抛异常时会被下面的 catch 接住，残缺文件照样清掉。
          verifyUploaded(fullPath, length)
        } catch (t: Throwable) {
          // ⚠️ 清理失败绝不能盖掉真正的错误：调用方要靠这个异常决定「失败 / 取消 / 待传」
          if (removePartialIfNew(targetDir, name, fullPath, existed)) {
            runCatching { onPartialCleaned(fullPath) }
          }
          throw t
        }
      }
    }

  /** 上传结束后对服务端副本的确认程度（见 [verifyUploaded]） */
  enum class UploadVerify {
    /** 回查到字节数一致 —— 本地文件可以删除的唯一前提 */
    Confirmed,

    /** 没问出来（网络 / 鉴权 / 长度未知）—— 算成功，但本地那份必须留着 */
    Unverified,
  }

  /** 目标文件在上传前是否已存在（见 [upload] 的 KDoc 三态） */
  enum class UploadTargetExisted {
    /** 原本就有 ⇒ 中断时**不动**远端文件 */
    Before,

    /** 原本没有 ⇒ 这次是我们造的，中断时可以放心删 */
    New,

    /** 没问出来（网络 / 鉴权 / 超时）⇒ 保守起见不删 */
    Unknown,
  }

  /**
   * 起传前问一次 `fs/get`：目标路径原本有没有东西。
   *
   * 只认「明确的 not found」为 [UploadTargetExisted.New]；其余失败一律
   * [UploadTargetExisted.Unknown] —— 把「网络抖了一下」当成「文件不存在」，
   * 就等于允许后面删掉一个我们其实没问清楚的文件。
   */
  private fun targetExistedBefore(fullPath: String): UploadTargetExisted =
    runCatching { getFileMeta(fullPath) }.fold(
      onSuccess = { UploadTargetExisted.Before },
      onFailure = { e ->
        val msg = e.message.orEmpty()
        val notFound =
          e is AlistApiException &&
            (e.code == 404 || msg.contains("not found", true) || msg.contains("not exist", true) ||
              msg.contains("不存在"))
        if (notFound) UploadTargetExisted.New else UploadTargetExisted.Unknown
      },
    )

  /**
   * 删掉「这次上传才出现的」残缺文件。
   *
   * ⚠️ 用 [NonCancellable] 包住：整批取消时若外层协程已经被 cancel，
   * 普通的 `withContext` 会立刻抛 `CancellationException` ⇒ 清理静默变成空操作，
   * 用户看到的就是「取消了，云盘里还留着半截」。
   *
   * @return true = 真的删掉了一个文件（调用方要据此告诉用户「清掉了什么」）
   */
  private suspend fun removePartialIfNew(
    targetDir: String,
    name: String,
    fullPath: String,
    existed: UploadTargetExisted,
  ): Boolean {
    when (existed) {
      UploadTargetExisted.Before -> {
        Log.w(TAG, "上传中断，但目标原本已存在 ⇒ 保留远端文件不动: $fullPath")
        return false
      }

      UploadTargetExisted.Unknown -> {
        Log.w(TAG, "上传中断，且无法确认目标原本是否存在 ⇒ 保守起见不删: $fullPath")
        return false
      }

      UploadTargetExisted.New -> Unit
    }
    val removed =
      withContext(NonCancellable) {
        runCatching { remove(targetDir, listOf(name)) }
      }
    return removed
      .onSuccess { Log.i(TAG, "已清理未传完的残缺文件: $fullPath") }
      .onFailure { Log.w(TAG, "清理残缺文件失败（只能留给用户手动删）: $fullPath", it) }
      .isSuccess
  }

  /**
   * 上传后回查服务端字节数。
   *
   * `fs/put` 返回业务码 200 只代表**驱动收下了**这次写请求，不代表落盘的就是这么多字节：
   * 本地盘 / SMB / FTP 都是流式写，连接在最后一段断掉时驱动未必报错。而这个结果直接决定
   * 「能不能删掉手机里的原文件」—— 判错的代价是用户丢一个文件（网盘里那个还是坏的），
   * 所以必须多问一次，不能拿 200 当结论。
   *
   * 三态，**关键是不把「问不出来」当成失败**：
   *  · 查得到且字节数一致 ⇒ [UploadVerify.Confirmed]（唯一允许删本地的状态）；
   *  · 查得到但字节数对不上 ⇒ 抛错（判这一条失败，残缺文件交给调用方清掉）；
   *  · 查不到（网络 / 鉴权 / 超时 / 个别驱动落盘有延迟）⇒ [UploadVerify.Unverified]，
   *    照常算成功但不许删本地 —— 宁可多留一份，不可少留一份。
   *
   * 本地长度未知（`length <= 0`，chunked 上传）时无从比对，直接 Unverified。
   */
  private fun verifyUploaded(fullPath: String, expected: Long): UploadVerify {
    if (expected <= 0) return UploadVerify.Unverified
    val actual =
      runCatching { getFileMeta(fullPath).size }.getOrElse { e ->
        Log.w(TAG, "上传后回查失败（按成功处理，但禁止删除本地副本）: $fullPath", e)
        return UploadVerify.Unverified
      }
    if (actual != expected) {
      Log.e(TAG, "上传后回查大小不一致: $fullPath 服务器=$actual 本地=$expected")
      error("服务端文件大小与本地不一致（服务端 $actual / 本地 $expected 字节）")
    }
    return UploadVerify.Confirmed
  }

  /** 真正发一次 `fs/put`，并校验业务码（HTTP 200 但 `code != 200` 是 AList 的常见失败形态） */
  private fun putOnce(
    fullPath: String,
    length: Long,
    contentType: String?,
    open: () -> InputStream,
    onProgress: (sent: Long) -> Unit,
    isCancelled: () -> Boolean,
  ) {
    val request =
      Request.Builder()
        .url(api("fs/put"))
        // 见 upload 的 KDoc：这个头服务端会 QueryUnescape，所以必须编码后再发
        .header(FILE_PATH_HEADER, encodePathHeader(fullPath))
        .put(StreamRequestBody(length, contentType, open, onProgress, isCancelled))
        .apply { authHeader()?.let { header("Authorization", it) } }
        .build()
    execute(request).use { response ->
      // 正常返回是一个 JSON（code/message）。空体也不该判失败：少数反代 / 旧版本
      // 会直接回 200 + 空体，此时「HTTP 成功」就是唯一信号。
      val raw = response.body?.string().orEmpty()
      if (raw.isBlank()) return
      // 不是 JSON（比如前端页面兜底）也不判失败 —— 2xx 已说明写成功了；
      // 解析失败只可能是服务端返回了别的格式，不该因此把成功的上传判成失败。
      val parsed = runCatching { json.decodeFromString<AlistSimpleResp>(raw) }.getOrNull() ?: return
      if (parsed.code != CODE_OK) {
        throw AlistApiException(
          parsed.code,
          parsed.message.ifBlank { "上传失败（code=${parsed.code}）" },
        )
      }
    }
  }

  /** `dir` + `name` → 相对路径（无首尾斜杠，`dir` 为空时就是 `name`） */
  private fun joinPath(dir: String, name: String): String {
    val base = dir.trim('/')
    return if (base.isEmpty()) name else "$base/$name"
  }

  /**
   * 把相对路径转成可以直接塞进 `File-Path` 头的字符串：前导 `/` + 逐段 [Uri.encode]。
   *
   * 与 [directUrl] 同一套拼法（按 `/` 切段而不是整段编码），区别只是这里不带
   * 服务器根域名 —— `fs/put` 的路径永远是「挂载点内的路径」。
   */
  private fun encodePathHeader(relPath: String): String {
    val segments = relPath.trim('/').split('/').filter { it.isNotEmpty() }
    return "/" + segments.joinToString("/") { Uri.encode(it) }
  }

  // ── 接口调用 ──

  /**
   * `POST /api/auth/login`。
   *
   * ⚠️ 这个请求**不能**带 `Authorization`（此时还没有 token，带了也是过期的脏值）。
   *
   * ## 两步验证（2FA / TOTP）
   *
   * AList 的登录体固定三个字段：`username` / `password` / `otp_code`。账号开了 2FA 时：
   * - `otp_code` 为空或不对 ⇒ 业务码 **402** + `Invalid 2FA code`（见 `auth.go`）；
   * - 对 ⇒ 正常返回 token。
   *
   * 服务端**不会**先告你「要验证码」再让你重发 —— 所以客户端只能「带已知的码试一次，
   * 402 就抛 [AlistOtpRequiredException] 让 UI 收码」，收到码后由
   * [AlistSessionState.putOtp] 存进会话态，下一次登录自动带上。
   *
   * ## 其余失败码
   *
   * - `400`：用户名或密码错（服务端原话 `username or password is incorrect`）；
   * - `429`：同一 IP 连续失败 5 次被临时锁（5 分钟），原样话术给用户；
   * - `403`：设备数超限（`TooManyDevices`，服务端配了单用户设备上限时才会出现）。
   *
   * 这几种如果都报「AList 登录失败：…」，用户无法判断该改密码还是等一会儿 —— 所以逐一翻译。
   */
  private fun login(): String {
    val otp = AlistSessionState.otp(connection.id).orEmpty()
    val raw = postJson(
      endpoint = "auth/login",
      body = buildJsonObject {
        put("username", connection.username)
        put("password", connection.password)
        put("otp_code", otp)
      },
      withAuth = false,
    )
    val parsed = json.decodeFromString<AlistResp<AlistLoginData>>(raw)
    if (parsed.code == CODE_OTP_REQUIRED) {
      // 带过码还 402 = 那串码不对（或已过期 30 秒）；没带过 = 第一次要码
      val rejected = otp.isNotBlank()
      AlistSessionState.markOtpRejected(connection.id, rejected)
      Log.w(TAG, "登录需要两步验证码（rejected=$rejected）: ${connection.name}")
      throw AlistOtpRequiredException(rejected)
    }
    if (parsed.code != CODE_OK) {
      throw AlistApiException(parsed.code, loginFailureText(parsed.code, parsed.message))
    }
    val newToken = parsed.data?.token.orEmpty()
    if (newToken.isBlank()) throw IOException("AList 登录成功但没返回 token")
    token = newToken
    AlistSessionState.markOtpRejected(connection.id, false)
    return newToken
  }

  /** 把登录失败的几种业务码翻成人话（见 [login] 的 KDoc） */
  private fun loginFailureText(code: Int, message: String): String =
    when {
      code == 400 -> "用户名或密码不正确"
      code == 429 -> "登录尝试过于频繁，请稍后再试"
      code == CODE_ACCESS_DENIED && message.contains("device", ignoreCase = true) ->
        "登录设备数已达上限，请在服务端清理会话后重试"
      code == CODE_ACCESS_DENIED -> "该账号不允许密码登录（服务端已关闭密码登录）"
      message.isNotBlank() -> "登录失败：$message"
      else -> "登录失败（code=$code）"
    }

  /**
   * `POST /api/fs/get`
   *
   * ⚠️ 必须带 `password`：加密目录下的文件，服务端要先过 `CanAccess` 才会给
   * `raw_url` / `sign`。漏带这一项的症状很隐蔽 —— 目录列表能出来（`fs/list` 也带密码），
   * 但点开播放 / 看大图时 `fs/get` 一律 403，界面表现是「封面和标题都在，就是放不了」。
   */
  private fun getFileMeta(path: String): AlistFsGet =
    withAuthRetry {
      val raw = postJson(
        endpoint = "fs/get",
        body = buildJsonObject {
          put("path", fsPath(path))
          put("password", passwordOf(path))
        },
        withAuth = true,
      )
      val parsed = json.decodeFromString<AlistResp<AlistFsGet>>(raw)
      if (parsed.code == CODE_ACCESS_DENIED) denied(path, parsed.message)
      if (parsed.code != CODE_OK) throw AlistApiException(parsed.code, parsed.message)
      val data = parsed.data ?: throw IOException("AList fs/get 没返回 data: $path")
      // 新签名覆盖旧值（签名有时效，越新越好）
      rememberSign(path, data.sign)
      data
    }

  /** `POST /api/fs/list` —— 自动翻页，把这个目录**全部**条目拉回来 */
  private fun listInternal(path: String, forceRefresh: Boolean = false): List<NetworkFile> =
    withAuthRetry {
      // ⚠️ 为什么要翻页（踩过的坑，别再改回 `per_page = 0` 单次请求）：
      //    AList 后端对 per_page 有归一化 —— `per_page <= 0` 会被替换成**默认 200**，
      //    `per_page > 500` 会被**截断成 500**（见官方 API 文档 `fs/list` 的说明）。
      //    也就是说 `per_page: 0` 从来不是「一次拿全」，而是「只拿前 200 条」；
      //    大目录（番剧一季、照片文件夹）在界面上就只显示一部分，而且**没有任何提示**。
      //    正确做法是每页 500（服务端上限）+ 按 `total` / `has_more` 翻到收齐。
      val merged = LinkedHashMap<String, NetworkFile>()
      val parent = path.trim('/')
      var page = 1
      while (true) {
        val chunk = listPage(path, page, forceRefresh)
        var added = 0
        chunk.items.forEach { item ->
          val name = item.name
          if (name.isBlank()) return@forEach
          val file =
            NetworkFile(
              name = name,
              path = if (parent.isEmpty()) name else "$parent/$name",
              size = item.size,
              isDirectory = item.isDir,
              lastModified = parseAlistTime(item.modified),
              // created 是老版本 / 部分驱动就不给的字段，解不出来是 0 ⇒ 该维度排序垫底
              createdAt = parseAlistTime(item.created),
              mimeType = if (item.isDir) null else guessNetworkMimeType(name),
              sign = item.sign.takeIf { it.isNotBlank() },
              thumb = item.thumb.takeIf { it.isNotBlank() }?.let { resolveThumb(it) },
            )
          if (merged.put(name, file) == null) added++
          // 顺手把签名记进缓存：照片取流就是最后一跳，不必再为它发一次 fs/get
          rememberSign(file.path, file.sign)
        }
        // 停下来的四种情形：本页空 / 服务端忽略了 page 返回同一批 / 已经收齐 / 到达保护上限
        if (chunk.items.isEmpty() || added == 0) break
        if (!chunk.hasMore) break
        if (page >= MAX_LIST_PAGES) {
          Log.w(TAG, "目录条目超过 ${MAX_LIST_PAGES * ALIST_PAGE_SIZE} 条，只取了前 $page 页：$path")
          break
        }
        page++
      }
      merged.values.toList()
    }

  /** 拉取 `fs/list` 的**某一页**，并顺带判断「还有没有下一页」 */
  private fun listPage(path: String, page: Int, forceRefresh: Boolean): AlistPage =
    postJson(
      endpoint = "fs/list",
      // page / per_page 是**数字**、refresh 是**布尔** —— 写成字符串服务端会拒绝
      // （见 [postJson] 的说明）
      body = buildJsonObject {
        put("path", fsPath(path))
        // 加密目录必须带密码，否则服务端在 CanAccess 那一步就 403 了（见 [denied]）
        put("password", passwordOf(path))
        put("page", page)
        put("per_page", ALIST_PAGE_SIZE)
        // 只有**用户下拉刷新**才让服务端重扫：AList 对部分驱动会缓存目录，
        // 不带 refresh 的「刷新」可能拿到同一批缓存（用户看到的就是「刷了没反应」）。
        // 翻页请求一律 false —— 每页都强制重扫等于把同一个目录扫 N 遍。
        put("refresh", forceRefresh && page == 1)
      },
      withAuth = true,
    ).let { raw ->
      val parsed = json.decodeFromString<AlistResp<AlistFsListData>>(raw)
      if (parsed.code == CODE_ACCESS_DENIED) denied(path, parsed.message)
      if (parsed.code != CODE_OK) throw AlistApiException(parsed.code, parsed.message)
      val data = parsed.data
      // 「这一层能不能写」记进会话缓存，UI 的门禁用它（见 [isWritableAt]）
      dirWritable[keyOf(path)] = data?.write ?: true
      val items = data?.content ?: emptyList()
      // 「还有下一页吗」的判据按可靠性排序，三个来源都要兜住：
      //  1. `has_more` —— v3.58.0 起才有，最准；
      //  2. `filtered_total` / `total` —— 老版本也有，但 `total` 在部分驱动上可能不准；
      //  3. 都没给（或恒为 0）时退回「满页即可能还有」——最坏情况只是多请求一次空页。
      val filteredTotal = data?.filteredTotal ?: 0
      val total = data?.total ?: 0
      val reportedTotal = if (filteredTotal > 0) filteredTotal else total
      val effectivePerPage = (data?.perPage ?: 0).takeIf { it > 0 } ?: ALIST_PAGE_SIZE
      val hasMoreField = data?.hasMore
      val hasMore =
        when {
          items.isEmpty() -> false
          hasMoreField != null -> hasMoreField
          reportedTotal > 0 -> page * effectivePerPage < reportedTotal
          else -> items.size >= effectivePerPage
        }
      AlistPage(items = items, hasMore = hasMore)
    }

  // ── 压缩包（AList 归档接口）──
  // 契约来自 `server/handles/archive.go` 与 `internal/model/archive.go`：
  //   POST /api/fs/archive/decompress {src_dir, dst_dir, name(字符串或数组), archive_pass,
  //                                    inner_path, cache_full, put_into_new_dir}
  //        → data {task: [TaskInfo]}
  //   POST /api/task/decompress/info?tid=<id> → data TaskInfo
  // 解压是**服务端任务队列**里的异步作业：接口返回只代表「任务已入队」，
  // 成败与进度只能靠 task 接口轮询 —— 别拿 HTTP 200 当「解压完了」。

  /**
   * 在线解压一个压缩包（解压到它所在的目录）。
   *
   * @param archivePath 压缩包在**本连接挂载点内**的相对路径（如 `下载/剧集.7z`）
   * @param archivePassword 解压密码；没加密传空串。⚠️ 它是**压缩包自身的密码**，
   *   与目录访问密码（`fs/list` 的 `password`）是两件事，不要混。
   * @param putIntoNewDir true = 服务端建一个与压缩包同名的目录再解压进去
   *   （`put_into_new_dir`）。这个开关有实际意义：多文件压缩包直接解到当前目录会
   *   撒一地文件，而单文件压缩包建目录又多余 —— 所以交给用户选，默认由 UI 决定。
   * @return 任务 id（服务端没回 id 时为空串，调用方按「已提交但查不到进度」处理）
   */
  suspend fun decompress(
    archivePath: String,
    archivePassword: String,
    putIntoNewDir: Boolean,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val rel = archivePath.trim('/')
        require(rel.isNotEmpty()) { "压缩包路径为空" }
        val dir = rel.substringBeforeLast('/', "")
        val name = rel.substringAfterLast('/')
        val raw =
          postJson(
            endpoint = "fs/archive/decompress",
            body =
              buildJsonObject {
                // 源目录与目标目录是同一个：在线解压不跨目录搬东西
                put("src_dir", fsPath(dir))
                put("dst_dir", fsPath(dir))
                // ⚠️ 服务端的 name 是 StringOrArray（自定义 UnmarshalJSON），两种都能收；
                //    这里固定发数组，将来要支持「多选一起解压」时不用再改协议
                putJsonArray("name") { add(name) }
                put("archive_pass", archivePassword)
                // 只解整个压缩包（不挑里面的子路径）
                put("inner_path", "/")
                put("cache_full", false)
                put("put_into_new_dir", putIntoNewDir)
              },
            withAuth = true,
          )
        val parsed = json.decodeFromString<AlistResp<AlistDecompressData>>(raw)
        when (parsed.code) {
          CODE_OK -> parsed.data?.task?.firstOrNull()?.id.orEmpty()
          CODE_ARCHIVE_PASSWORD -> throw AlistArchivePasswordException()
          CODE_ACCESS_DENIED ->
            throw AlistApiException(
              parsed.code,
              "没有解压权限（服务端未给该账号授予「解压」权限）",
            )
          else ->
            throw AlistApiException(
              parsed.code,
              parsed.message.ifBlank { "解压失败（code=${parsed.code}）" },
            )
        }
      }
    }

  /**
   * 查一次解压任务的进度（`POST /api/task/decompress/info?tid=<id>`）。
   *
   * 只读、无副作用，调用方按 [TASK_POLL_INTERVAL_MS] 的节奏轮即可。
   */
  suspend fun decompressTask(taskId: String): Result<AlistTaskProgress> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(taskId.isNotBlank()) { "解压任务 id 为空" }
        val raw = fetchTaskInfo(taskId)
        val parsed = json.decodeFromString<AlistResp<AlistTaskInfo>>(raw)
        if (parsed.code != CODE_OK) {
          throw AlistApiException(
            parsed.code,
            parsed.message.ifBlank { "无法查询解压进度（code=${parsed.code}）" },
          )
        }
        val data = parsed.data ?: throw IOException("解压任务信息为空")
        AlistTaskProgress(
          state = data.stateCode(),
          progress = data.progress.coerceIn(0.0, 100.0).toFloat(),
          status = data.status,
          error = data.error,
        )
      }
    }

  /**
   * 取一次解压任务信息，自动适配 GET / POST 两种注册方式。
   *
   * ⚠️ `task/decompress/info` 在不同 AList 版本/分支上注册成 GET 或 POST 都有
   * （路由本身带 `?tid=`，方法只决定 gin 是否放行），单写一种会在另一半部署上拿 405。
   * 所以这里：先按上次验证成功的方法发；没有记录时先试 POST，失败了换 GET，
   * 谁成功就把方法记下来 —— 轮询几十次只会在第一下试错。
   *
   * 只对**传输层异常**（405/404 等非 2xx）做换方法重试。业务码错误（任务不存在等）
   * 是服务端给的真答案，不能当成方法不对。
   */
  private fun fetchTaskInfo(taskId: String): String {
    val endpoint = "task/decompress/info?tid=${Uri.encode(taskId)}"
    fun viaPost() = postJson(endpoint, JsonObject(emptyMap()), withAuth = true)
    fun viaGet() = getText(endpoint, withAuth = true)

    when (taskInfoUsesPost) {
      true -> return viaPost()
      false -> return viaGet()
      null -> Unit
    }

    val postFailure = runCatching { viaPost() }
    postFailure.getOrNull()?.let {
      taskInfoUsesPost = true
      return it
    }
    val getFailure = runCatching { viaGet() }
    getFailure.getOrNull()?.let {
      taskInfoUsesPost = false
      return it
    }
    // 两种都不通：抛第一种的真实异常，别把它盖成「GET 也不行」
    throw postFailure.exceptionOrNull() ?: getFailure.exceptionOrNull()
      ?: IOException("无法查询解压进度")
  }

  /** 解压任务轮询间隔（毫秒）。任务在服务端跑，这个节奏只为让进度看起来连续 */
  val taskPollIntervalMs: Long
    get() = TASK_POLL_INTERVAL_MS

  /** 轮询总上限（毫秒）。**超时不算失败**：任务本身仍在服务端继续 */
  val taskPollTimeoutMs: Long
    get() = TASK_POLL_TIMEOUT_MS

  /**
   * 服务端支持的压缩格式（`GET /api/public/archive_extensions`，公开接口）。
   *
   * 用它而不是本地写死的表：不同版本裁剪过的工具链支持面不一样（比如没装 7z 的镜像），
   * 本地表会把不支持的格式也点亮，点了必然报错。
   *
   * @return 小写、不含点的扩展名；问不到时返回空集合（调用方回落本地表）
   */
  suspend fun archiveExtensions(): Set<String> =
    archiveExtensionCache
      ?: withContext(Dispatchers.IO) {
        val fetched =
          runCatching {
            val raw = getText("public/archive_extensions", withAuth = false)
            val parsed = json.decodeFromString<AlistResp<List<String>>>(raw)
            parsed.data.orEmpty()
              .map { it.trim().removePrefix(".").lowercase() }
              .filter { it.isNotEmpty() }
              .toSet()
          }.getOrNull()
        if (!fetched.isNullOrEmpty()) archiveExtensionCache = fetched
        fetched.orEmpty()
      }

  // ── HTTP 原语 ──

  /**
   * 执行请求；失败路径**一定**关掉响应体。
   *
   * ⚠️ 这条是「连接耗尽」的根因防线：响应体不关，底层连接就一直挂在连接池里
   *    不释放，几十个之后新请求全部拿不到连接。
   */
  private fun execute(request: Request): Response {
    val response = http().newCall(request).execute()
    if (!response.isSuccessful) {
      val code = response.code
      response.close()
      throw AlistApiException(code, "AList HTTP $code")
    }
    return response
  }

  /**
   * GET 一个接口，返回原始响应体字符串。
   *
   * 目前只用于 `public/settings`（读搜索索引开关）。该接口是**公开的**，
   * 带不带 `Authorization` 都能读，这里默认不带，避免游客态为了探测先登录。
   */
  private fun getText(
    endpoint: String,
    withAuth: Boolean,
  ): String {
    val request =
      Request.Builder()
        .url(api(endpoint))
        .get()
        .apply { if (withAuth) authHeader()?.let { header("Authorization", it) } }
        .build()
    execute(request).use { response ->
      return response.body?.string() ?: throw IOException("AList 返回空响应体: $endpoint")
    }
  }

  /**
   * POST 一个 JSON body。
   *
   * ⚠️ **body 必须是 [JsonObject]，不能用 `Map<String, String>`**：
   * AList 的 Go 后端对字段类型是严的 —— `page` / `per_page` 要 uint64、
   * `refresh` 要 bool。用 Map<String, String> 会把它们全序列化成字符串，
   * 服务端直接报
   * `handles.ListReq. PageReq: readUint64: unexpected character`。
   * （真机踩过：错误日志里那句 `{"path":"/","password":"","page":"1","per_page":"0",...}`
   *   就是这么来的。）
   */
  private fun postJson(
    endpoint: String,
    body: JsonObject,
    withAuth: Boolean,
  ): String {
    val mediaType = "application/json; charset=utf-8".toMediaType()
    val requestBody = body.toString().toRequestBody(mediaType)
    val request = Request.Builder()
      .url(api(endpoint))
      .post(requestBody)
      .apply { if (withAuth) authHeader()?.let { header("Authorization", it) } }
      .build()
    execute(request).use { response ->
      return response.body?.string() ?: throw IOException("AList 返回空响应体: $endpoint")
    }
  }

  /**
   * POST 并**校验业务码**。
   *
   * 列目录那几个是自己解析 `data` 的；写操作（remove / rename / mkdir）不需要
   * 返回内容，只要知道成没成 —— 统一走这里，免得某个写操作漏判 `code`
   * （HTTP 200 但 `code != 200` 是 AList 的常见失败形态，比如权限不足）。
   */
  private fun postJsonChecked(endpoint: String, body: JsonObject) {
    val raw = postJson(endpoint, body, withAuth = true)
    val parsed = json.decodeFromString<AlistSimpleResp>(raw)
    if (parsed.code == CODE_OK) return
    if (parsed.code == CODE_ACCESS_DENIED) {
      // ⚠️ 写接口（remove / rename / mkdir / move / copy）**没有** password 字段，
      //    而 AList ≥ v3.58 对「受元信息密码保护的路径」上的改名类操作直接 403，
      //    且明确表示即使客户端知道密码也拒绝（见官方文档 fs/rename 的说明）。
      //    这不是客户端能绕的，只能把原因说清楚，别让用户以为是文件权限问题。
      if (parsed.message.contains("password", ignoreCase = true)) {
        throw AlistApiException(
          parsed.code,
          "该目录受访问密码保护，服务端不允许在此修改（需在服务端关闭该目录的密码后才能改名 / 删除）",
        )
      }
      throw AlistApiException(parsed.code, "没有权限执行该操作")
    }
    throw AlistApiException(
      parsed.code,
      parsed.message.ifBlank { "AList $endpoint 失败（code=${parsed.code}）" },
    )
  }

  /** AList 的鉴权头是**裸 token**，不加 `Bearer`（参考项目 `intercept.dart` 实证） */
  private fun authHeader(): String? = token?.takeIf { it.isNotBlank() }

  /**
   * 401 = token 过期（AList 默认 48 小时）：重新登录一次再重试。
   * 只重试一次，避免服务端一直拒绝时陷入死循环。
   *
   * ⚠️ 重登本身还可能失败在**两步验证**上（token 过期时验证码早就换了好几轮）：
   *    那种情况必须把 [AlistOtpRequiredException] 抛出去让 UI 收码，
   *    而不是吞掉之后重试 block —— 后者只会再撞一次 401，用户看到的是「连接失败」，
   *    完全不知道自己在哪一步卡住。
   */
  private inline fun <T> withAuthRetry(block: () -> T): T =
    try {
      block()
    } catch (e: AlistApiException) {
      if (e.code != 401 || token == null) throw e
      Log.w(TAG, "token 失效，重新登录后重试一次")
      token = null
      if (connection.username.isNotBlank() || connection.password.isNotBlank()) {
        val relogin = runCatching { login() }
        val otp = relogin.exceptionOrNull() as? AlistOtpRequiredException
        if (otp != null) throw otp
      }
      block()
    }

  /**
   * AList 的时间字段（`modified` / `created`）都是 RFC3339（可能不带时区），
   * 解不出来就当 0 —— 最坏结果只是这一行不显示时间，不值得为它抛异常。
   *
   * 注意 `created` 是 **可选字段**：老版本 AList 与部分存储驱动不返回，
   * 传进来就是空串，这里自然落到 0。
   */
  private fun parseAlistTime(raw: String): Long {
    if (raw.isBlank()) return 0L
    val millis =
      runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull()
        // 没有时区后缀的按 UTC 处理（LocalDateTime 要先补时区才能转时间戳）
        ?: runCatching {
          LocalDateTime.parse(raw).toInstant(ZoneOffset.UTC).toEpochMilli()
        }.getOrNull()
        ?: return 0L
    // ⚠️ AList 对「这个驱动不提供该时间」给的是 Go 的零值时间 `0001-01-01T00:00:00Z`。
    //    直接转毫秒会得到一个公元前的大负数：按「创建时间」排序时这类条目会整齐地
    //    排到最前面（看起来像「最新」），属性面板还会显示「0001 年」。
    //    零点 / 负值一律归 0 = 「没有这个时间」，由排序统一垫底。
    return if (millis <= 0L) 0L else millis
  }
}

@Serializable
private data class AlistResp<T>(
  val code: Int = -1,
  val message: String = "",
  val data: T? = null,
)

@Serializable
private data class AlistLoginData(val token: String = "")

/** `fs/list` 的条目。`related` 可能是对象也可能是 null —— 用不到，靠 ignoreUnknownKeys 丢掉 */
@Serializable
private data class AlistFsItem(
  val name: String = "",
  val size: Long = 0,
  @SerialName("is_dir") val isDir: Boolean = false,
  /** 修改时间（RFC3339，必返） */
  val modified: String = "",
  /**
   * 创建时间（RFC3339）。**可选字段**：官方文档标 `string,false`，
   * 老版本 / 部分驱动不给 ⇒ 反序列化成空串，由 parseAlistTime 归到 0。
   */
  val created: String = "",
  val sign: String = "",
  val thumb: String = "",
  val type: Int = 0,
)

@Serializable
private data class AlistFsListData(
  val content: List<AlistFsItem>? = null,
  val total: Int = 0,
  /** v3.58.0+：**过滤后**（当前用户实际可见）的总数，比 [total] 更贴近真实条数 */
  @SerialName("filtered_total") val filteredTotal: Int = 0,
  /** v3.58.0+：服务端归一化之后的当前页码 / 每页条数 */
  val page: Int = 0,
  @SerialName("per_page") val perPage: Int = 0,
  /**
   * v3.58.0+：是否还有下一页。
   *
   * ⚠️ 必须可空：老版本根本没有这个字段，解析成 `null` 才能和「明确 false」
   * 区分开 —— 否则老服务端会被当成「没有下一页」，翻页在第一页就停住。
   */
  @SerialName("has_more") val hasMore: Boolean? = null,
  @SerialName("pages_total") val pagesTotal: Int = 0,
  val readme: String = "",
  val write: Boolean = false,
  val provider: String = "",
)

/** `fs/list` 的一页：条目 + 「还有下一页吗」（见 [AlistClient.listPage] 的判据） */
private data class AlistPage(
  val items: List<AlistFsItem>,
  val hasMore: Boolean,
)

/**
 * 只关心 `code` / `message` 的响应 —— 写操作（remove / rename / mkdir）用，
 * 见 [AlistClient.postJsonChecked]。
 */
@Serializable
private data class AlistSimpleResp(
  val code: Int = -1,
  val message: String = "",
)

/** `fs/get` 的 data。比 [AlistFsItem] 多了 `raw_url`（播放直链用的就是它） */
@Serializable
private data class AlistFsGet(
  val name: String = "",
  val size: Long = 0,
  @SerialName("is_dir") val isDir: Boolean = false,
  val modified: String = "",
  val sign: String = "",
  val thumb: String = "",
  val type: Int = 0,
  @SerialName("raw_url") val rawUrl: String = "",
)

/**
 * `fs/search` 的 data。
 *
 * ⚠️ 搜索结果的条目与 `fs/list` **不是同一套字段**：只有
 * `parent / name / is_dir / size / type`，没有 `sign`、`thumb`、`modified`。
 * 所以这里单独定义一个 data class，不复用 [AlistFsItem]（复用会让缺失字段静默
 * 变成默认值，反而掩盖「搜索结果不带签名」这个重要事实）。
 *
 * `parent` 是**绝对路径**（含 base path），`total` 是服务端估计的总命中数，
 * 索引脏时可能与 `content` 不一致，判「还有没有下一页」一律以 [content] 为准。
 */
@Serializable
private data class AlistSearchData(
  val content: List<AlistSearchItem>? = null,
  val total: Int = 0,
)

@Serializable
private data class AlistSearchItem(
  val parent: String = "",
  val name: String = "",
  @SerialName("is_dir") val isDir: Boolean = false,
  val size: Long = 0,
  val type: Int = 0,
)

/** `fs/archive/decompress` 的 data：服务端把解压排进任务队列，回一组任务信息 */
@Serializable
private data class AlistDecompressData(
  val task: List<AlistTaskInfo>? = null,
)

/**
 * AList 的任务信息（`TaskInfo`，解压 / 复制 / 离线下载共用一套）。
 *
 * ⚠️ `state` 刻意声明成 [JsonElement]：AList 用的是 `tache.State`（底层 `int`，
 * 没有自定义 `MarshalJSON`）⇒ 现在是**数字**（0 待处理 … 2 成功 … 7 失败）。
 * 但这是第三方库的内部实现，将来若改成字符串，把字段声明成 `Int` 会让**整个响应
 * 反序列化失败**（连进度都查不到）。所以这里两种形态都收，见 [stateCode]。
 */
@Serializable
private data class AlistTaskInfo(
  val id: String = "",
  val name: String = "",
  val state: JsonElement? = null,
  val status: String = "",
  val progress: Double = 0.0,
  val error: String = "",
  @SerialName("total_bytes") val totalBytes: Long = 0,
) {
  /** 把数字 / 字符串两种 `state` 归一成 [AlistTaskProgress] 用的码 */
  fun stateCode(): Int = when (val e = state) {
    is JsonPrimitive ->
      if (e.isString) {
        TACHE_STATE_NAMES[e.content.lowercase()] ?: STATE_UNKNOWN
      } else {
        e.content.toIntOrNull() ?: STATE_UNKNOWN
      }
    else -> STATE_UNKNOWN
  }

  private companion object {
    /** `tache.State` 的 `String()` 输出 → 码。大小写不定，比较前统一小写 */
    val TACHE_STATE_NAMES: Map<String, Int> =
      mapOf(
        "pending" to 0,
        "running" to 1,
        "succeeded" to 2,
        "canceling" to 3,
        "canceled" to 4,
        "errored" to 5,
        "failing" to 6,
        "failed" to 7,
        "waiting_retry" to 8,
        "before_retry" to 9,
      )
  }
}

/** 查不到的 state（老服务端 / 字段缺失）—— 当成「还在跑」，由超时兜底 */
private const val STATE_UNKNOWN = -1

/**
 * 解压任务的一次快照（由 [AlistClient.decompressTask] 归一后的结果）。
 *
 * 用法：`finished` 为 true 才停轮询；`succeeded` 为 false 且 `finished` 为 true
 * 时看 `error`（服务端原文）。
 */
data class AlistTaskProgress(
  /** `tache.State` 码：0 待处理 / 1 运行 / 2 成功 / 4 取消 / 7 失败 …，-1 = 未知 */
  val state: Int,
  /** 0..100，服务端说 NaN 时会归一成 100 */
  val progress: Float,
  /** 服务端给的一句话状态（如 `decompressing…`），可能为空 */
  val status: String,
  /** 失败原因，成功时为空 */
  val error: String,
) {
  val succeeded: Boolean get() = state == 2

  val canceled: Boolean get() = state == 4

  val failed: Boolean get() = state == 7

  /** 终态：成功 / 取消 / 失败。`errored`(5) 与 `failing`(6) 会自己重试，不算终态 */
  val finished: Boolean get() = succeeded || canceled || failed
}

/**
 * 上传用的请求体：**边读边写**，不把文件读进内存。
 *
 * 三个细节都是有原因的：
 *
 * 1. **`contentLength()` 必须给真值**（见 [AlistClient.upload] 的 KDoc）。
 *    长度未知时返回 `-1`，OkHttp 会退化成 `Transfer-Encoding: chunked`。
 * 2. **每次写块前问一次 [isCancelled]**。协程取消不会打断 `InputStream.read`
 *    —— 用户在进度条上点「取消」时，只有这个检查能真正把上传停下来，
 *    否则那个协程会一直挂在网络上，界面上「取消成功了但流量还在跑」。
 * 3. **`open().use {}`**：不论正常结束还是抛异常，流都会关（SMB / FTP 的会话
 *    泄漏几次之后整台服务器就打不开文件了）。
 */
private class StreamRequestBody(
  private val length: Long,
  contentType: String?,
  private val open: () -> java.io.InputStream,
  private val onProgress: (sent: Long) -> Unit,
  private val isCancelled: () -> Boolean,
) : RequestBody() {
  private val mediaType: MediaType? =
    (contentType ?: "application/octet-stream").toMediaTypeOrNull()

  override fun contentType(): MediaType? = mediaType

  override fun contentLength(): Long = if (length < 0) -1L else length

  override fun writeTo(sink: BufferedSink) {
    val buffer = ByteArray(UPLOAD_CHUNK)
    var sent = 0L
    open().use { input ->
      while (true) {
        if (isCancelled()) throw IOException("上传已取消")
        val read = input.read(buffer)
        if (read == -1) break
        sink.write(buffer, 0, read)
        sent += read
        onProgress(sent)
      }
      // 显式 flush：body 结束时 okio 也会 flush，但这里先刷掉能更早把尾部推出去
      sink.flush()
    }
  }

  private companion object {
    /** 与 [AlistClient] 的 `UPLOAD_CHUNK` 同值；文件级 private 互相读不到，各写一份 */
    const val UPLOAD_CHUNK = 64 * 1024
  }
}

