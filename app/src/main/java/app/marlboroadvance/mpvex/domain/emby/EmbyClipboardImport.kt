package app.marlboroadvance.mpvex.domain.emby

/**
 * 一个可用的服务器入口。
 *
 * 分享文本里常一次给出多条线路（同一套账号密码、不同域名），这里把它们都留下来：
 * 主线路负责登录，其余交给「同一台的另一条线路」功能兜底。
 */
data class ClipboardEndpoint(
  val host: String,
  val port: Int,
  val useHttps: Boolean,
) {
  val baseUrl: String get() = "${if (useHttps) "https" else "http"}://$host:$port"

  fun display(): String = "$host:$port"
}

/**
 * 分享文本解析结果。
 *
 * 字段可能为空（例如只给了地址、没写账号），由界面提示用户补齐；
 * [endpoints] 至少一条，否则解析整体失败。
 */
data class ClipboardServerDraft(
  val name: String,
  val username: String,
  val password: String,
  val endpoints: List<ClipboardEndpoint>,
) {
  val main: ClipboardEndpoint get() = endpoints.first()

  /** 主线路之外的备用线路（可能为空） */
  val alternates: List<ClipboardEndpoint> get() = endpoints.drop(1)
}

/**
 * 从剪贴板文本里提取 Emby 服务器信息。
 *
 * 面向的是群组/论坛里那种公告式分享文本：一行一句、带 emoji 装饰、
 * 地址/端口/账号/密码各自有标签，也可能整段没有任何标签、只有几行裸值。
 * 解析策略是「标签优先、地址次之、账号密码最后兜底」，宁可少认也不要错认 ——
 * 认错的地址会让用户拿着一个连不上的配置去登录，比「没识别出来」更难受。
 */
object EmbyClipboardImport {

  /** Emby 默认 HTTP 端口 */
  private const val DEFAULT_HTTP_PORT = 8096

  /** HTTPS 默认端口（标准 443；Emby 自带的 8920 需在文本里写明） */
  private const val DEFAULT_HTTPS_PORT = 443

  private const val MAX_PORT = 65535

  /** 一段文本里可能用这些符号并列多个信息段 */
  private val CHUNK_SEPARATORS = Regex("\\s*[|&•·、，,；;]\\s*")

  /** 地址标签后面可能并列多条线路，用这些分隔 */
  private val ADDRESS_SEPARATORS = Regex("\\s+|或|及|、|/|,|，|；|;")

  private const val URL_LABELS = "服务器地址,服务器,地址,线路,网址,域名,主机,url,host,server,endpoint,base"
  private const val USER_LABELS = "用户名,用户账号,用户,账号,帐号,账户,user,username,account,login"
  private const val PASS_LABELS = "用户密码,密码,口令,password,passwd,pwd,pass"
  private const val NAME_LABELS = "名称,名字,备注,name,note,remark,label"
  private const val PORT_LABELS = "端口,port"
  private const val IGNORE_LABELS = "协议,scheme,protocol"

  private enum class Kind { URL, USER, PASS, NAME, PORT, IGNORE }

  /** 标签命中结果：[value] 是标签之后、去掉编号与连接符剩下的内容 */
  private data class Hit(val kind: Kind, val value: String)

  /** 归一化过程中的中间态：[port] 为 null 表示原文没写端口 */
  private data class RawEndpoint(val host: String, val port: Int?, val useHttps: Boolean)

  /**
   * 解析一段文本。
   *
   * @return 识别出至少一个可用地址时返回草稿，否则返回 null
   */
  fun parse(raw: String?): ClipboardServerDraft? {
    if (raw.isNullOrBlank()) return null

    val text = raw
      .replace('\u00A0', ' ')
      .replace('\u3000', ' ')
      .replace("\r\n", "\n")
      .replace('\r', '\n')
    if (text.isBlank()) return null

    // 全文没有中文字符时才允许「两行裸值 = 账号 + 密码」的兜底：
    // 中文公告里随手一行的英文单词极容易误判成账号。
    val asciiOnly = text.none { it.code > 0x2E80 }

    val found = mutableListOf<RawEndpoint>()
    var username = ""
    var password = ""
    var displayName = ""
    var pendingKind: Kind? = null
    var pendingPort: Int? = null
    val looseTokens = mutableListOf<String>()

    fun addAddress(candidate: String) {
      val endpoint = normalizeAddress(candidate) ?: return
      val duplicate = found.any {
        it.host.equals(endpoint.host, ignoreCase = true) &&
          it.port == endpoint.port &&
          it.useHttps == endpoint.useHttps
      }
      if (!duplicate) found += endpoint
    }

    fun rememberPort(digits: Int) {
      val last = found.lastOrNull()
      if (last != null && last.port == null && pendingKind != Kind.URL) {
        found[found.size - 1] = last.copy(port = digits)
      } else {
        pendingPort = digits
      }
    }

    text.split('\n').forEach { line ->
      val cleaned = stripDecoration(line)
      if (cleaned.isEmpty()) return@forEach

      cleaned.split(CHUNK_SEPARATORS).forEach chunkLoop@{ rawChunk ->
        val piece = stripDecoration(rawChunk)
        if (piece.isEmpty()) return@chunkLoop

        val hit = scanLabel(piece)
        if (hit != null) {
          when (hit.kind) {
            Kind.IGNORE -> pendingKind = null

            Kind.PORT -> {
              val digits = hit.value.filter { it.isDigit() }.toIntOrNull()
              if (digits != null && digits in 1..MAX_PORT) {
                rememberPort(digits)
                pendingKind = null
              } else {
                pendingKind = Kind.PORT
              }
            }

            Kind.URL -> {
              if (hit.value.isEmpty()) {
                pendingKind = Kind.URL
              } else {
                pendingKind = null
                hit.value.split(ADDRESS_SEPARATORS).forEach { addAddress(it) }
              }
            }

            Kind.USER, Kind.PASS, Kind.NAME -> {
              val value = hit.value.trim()
              if (value.isEmpty()) {
                pendingKind = hit.kind
              } else {
                pendingKind = null
                when (hit.kind) {
                  Kind.USER -> if (username.isEmpty()) username = value
                  Kind.PASS -> if (password.isEmpty()) password = value
                  Kind.NAME -> if (displayName.isEmpty()) displayName = value
                  else -> Unit
                }
              }
            }
          }
          return@chunkLoop
        }

        // 没有标签：先按地址认，其次按纯数字认端口，最后才是待定的账号密码
        if (looksLikeAddress(piece)) {
          addAddress(piece)
          pendingKind = null
          return@chunkLoop
        }

        val digitsOnly = piece.toIntOrNull()
        if (digitsOnly != null && digitsOnly in 1..MAX_PORT) {
          rememberPort(digitsOnly)
          pendingKind = null
          return@chunkLoop
        }

        when (pendingKind) {
          Kind.URL -> {
            addAddress(piece)
            pendingKind = null
          }

          Kind.USER -> {
            if (username.isEmpty()) username = piece
            pendingKind = null
          }

          Kind.PASS -> {
            if (password.isEmpty()) password = piece
            pendingKind = null
          }

          Kind.NAME -> {
            if (displayName.isEmpty()) displayName = piece
            pendingKind = null
          }

          else -> looseTokens += piece
        }
      }
    }

    if (found.isEmpty()) return null

    if (username.isEmpty() && password.isEmpty() && asciiOnly) {
      val pool = looseTokens
        .flatMap { it.split(Regex("\\s+")) }
        .filter { looksLikeCredential(it) }
        .distinct()
      when {
        pool.size >= 2 -> {
          username = pool[0]
          password = pool[1]
        }

        pool.size == 1 && pool[0].contains(':') -> {
          username = pool[0].substringBefore(':').trim()
          password = pool[0].substringAfter(':').trim()
        }
      }
    }

    val resolvedPort = pendingPort
    val endpoints = found.map { raw ->
      val port = raw.port
        ?: resolvedPort
        ?: if (raw.useHttps) DEFAULT_HTTPS_PORT else DEFAULT_HTTP_PORT
      ClipboardEndpoint(host = raw.host, port = port, useHttps = raw.useHttps)
    }
    if (endpoints.isEmpty()) return null

    return ClipboardServerDraft(
      name = displayName.ifBlank { endpoints.first().host },
      username = username,
      password = password,
      endpoints = endpoints,
    )
  }

  /**
   * 去掉行首尾的装饰符号（emoji、箭头、方块、破折号……），保留正文。
   *
   * 分享文本里 `▎`、`🟢`、`⚠️` 这类前缀非常常见，它们会把「标签在行首」的判断打乱。
   */
  private fun stripDecoration(raw: String): String {
    var text = raw.trim()
    var start = 0
    while (start < text.length) {
      val c = text[start]
      if (c.isLetterOrDigit() || c == '@' || c == '[') break
      start++
    }
    text = text.substring(start)
    var end = text.length
    while (end > 0) {
      val c = text[end - 1]
      if (c.isLetterOrDigit() || c == '/' || c == ']' || c == ':' || c == '=' || c == '＝') break
      end--
    }
    return text.substring(0, end).trim()
  }

  /**
   * 在单个信息段里找标签。
   *
   * 命中规则：取出现位置最靠前的标签；同位置取更长的那一个
   * （「用户密码」优先于「密码」）。纯英文标签后面必须紧跟冒号或等号，
   * 否则 `user pass` 这种无标签的账号密码行会被误判成 `user:`。
   */
  private fun scanLabel(piece: String): Hit? {
    val lower = piece.lowercase()
    var bestIndex = Int.MAX_VALUE
    var bestLength = -1
    var bestKind: Kind? = null

    fun consider(kind: Kind, labels: String) {
      labels.split(',').forEach { label ->
        val index = lower.indexOf(label)
        if (index < 0) return@forEach
        if (index > 0 && lower[index - 1].isLetterOrDigit()) return@forEach
        val afterLabel = index + label.length
        if (label.none { it.code > 0x2E80 }) {
          if (afterLabel >= lower.length) return@forEach
          val next = lower[afterLabel]
          if (next != ':' && next != '=' && next != '＝') return@forEach
        }
        if (index < bestIndex || (index == bestIndex && label.length > bestLength)) {
          bestIndex = index
          bestLength = label.length
          bestKind = kind
        }
      }
    }

    consider(Kind.URL, URL_LABELS)
    consider(Kind.USER, USER_LABELS)
    consider(Kind.PASS, PASS_LABELS)
    consider(Kind.NAME, NAME_LABELS)
    consider(Kind.PORT, PORT_LABELS)
    consider(Kind.IGNORE, IGNORE_LABELS)

    val kind = bestKind ?: return null
    var from = bestIndex + bestLength
    // 标签后面可能跟编号（线路00）与连接符（是 / 为 / ：/ =）
    while (from < piece.length && piece[from].isDigit()) from++
    while (from < piece.length && piece[from] in LABEL_CONNECTORS) from++
    return Hit(kind, piece.substring(minOf(from, piece.length)).trim())
  }

  private const val LABEL_CONNECTORS = " ：:==-—_"

  /**
   * 判断一个片段是否像一个服务器地址。
   *
   * 要求带协议、带端口、localhost、IPv6 方括号，或者末段是字母顶级域 ——
   * 最后这条是为了把 `asd.123` 这种「长得像域名的密码」挡在外面。
   */
  private fun looksLikeAddress(piece: String): Boolean {
    val text = piece.trim()
    if (text.isEmpty()) return false
    if (text.contains("://")) return true
    if (text.startsWith("[")) return true

    val hostPart = text.substringBefore('/')
    if (hostPart.equals("localhost", ignoreCase = true)) return true

    val colon = hostPart.lastIndexOf(':')
    if (colon > 0 && hostPart.substring(colon + 1).toIntOrNull() in 1..MAX_PORT) return true

    if (hostPart.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}"))) return true
    val labels = hostPart.split('.')
    return labels.size >= 2 && labels.last().matches(Regex("[A-Za-z]{2,24}"))
  }

  /**
   * 归一化一条地址：补协议、拆 host / port、丢掉路径与查询。
   *
   * @return 地址不合法时返回 null
   */
  private fun normalizeAddress(raw: String): RawEndpoint? {
    var text = raw.trim()
    text = text.removeSurrounding("<", ">").removeSurrounding("《", "》")
    text = text.trimEnd('。', '，', '、', '；', ';', ',', ')', '）', '】', ']', '}', '.')
    if (text.isEmpty() || text.length > 300) return null
    if (text.any { it == ' ' || it == '\t' }) return null

    val useHttps = text.startsWith("https://", ignoreCase = true)
    var rest = text.substringAfter("://", text)
      .substringBefore('/')
      .substringBefore('?')
      .substringBefore('#')
      .trim()
    if (rest.isEmpty()) return null

    var host: String
    var port: Int? = null

    if (rest.startsWith("[")) {
      val close = rest.indexOf(']')
      if (close < 0) return null
      host = rest.substring(0, close + 1)
      val tail = rest.substring(close + 1)
      if (tail.startsWith(":")) {
        port = tail.substring(1).toIntOrNull() ?: return null
      }
    } else {
      val colon = rest.lastIndexOf(':')
      if (colon > 0) {
        port = rest.substring(colon + 1).toIntOrNull() ?: return null
        host = rest.substring(0, colon)
      } else {
        host = rest
      }
    }

    host = host.trim()
    if (host.isEmpty()) return null
    if (port != null && port !in 1..MAX_PORT) return null

    val explicitScheme = text.contains("://")
    if (!explicitScheme && !looksLikeAddress(host)) return null
    if (!host.contains('.') && !host.startsWith("[") &&
      !host.equals("localhost", ignoreCase = true) && !explicitScheme
    ) {
      return null
    }

    return RawEndpoint(host = host, port = port, useHttps = useHttps)
  }

  /** 账号密码候选：短、无路径符号、含字母或数字 */
  private fun looksLikeCredential(token: String): Boolean {
    val text = token.trim()
    if (text.isEmpty() || text.length > 40) return false
    if (text.contains("://") || text.contains('/')) return false
    if (!text.matches(Regex("[\\p{L}\\p{N}_.@:\\-]+"))) return false
    return text.any { it.isLetterOrDigit() }
  }
}
