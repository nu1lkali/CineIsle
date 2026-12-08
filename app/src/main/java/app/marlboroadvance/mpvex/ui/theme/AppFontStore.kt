package app.marlboroadvance.mpvex.ui.theme

import android.content.Context
import android.util.Log
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.marlboroadvance.mpvex.utils.net.HttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * 可选字体的**落地与加载**：下载到 `files/fonts/`、校验是不是真字体、加载成 Compose 字体族。
 *
 * ## 为什么字体文件要放在 `filesDir` 而不是缓存目录
 *
 * 缓存目录系统随时可清。字体被清掉的那一刻，偏好里还写着「用 MiSans」——
 * 界面就会静默退回系统字体，用户只会觉得「设置没生效」。所以放 `filesDir`，
 * 由用户自己在设置页删，语义明确。
 *
 * ## 为什么下载完必须校验文件头
 *
 * 这类下载走的都是第三方 CDN / 网盘代理，返回一个 200 的 HTML 错误页是常事
 * （尤其在国内网络下，被劫持时返回的是运营商提示页）。直接当成字体去加载会崩在
 * native 层（`Typeface.createFromFile` 对非法文件是抛异常甚至 SIGABRT），
 * 而且堆栈里看不出「其实是下载了个网页」。所以落盘前先看 4 字节魔数。
 */
object AppFontStore {
  private const val TAG = "AppFontStore"
  private const val DIR_NAME = "fonts"
  private const val TEMP_SUFFIX = ".part"

  /** 下载用的客户端：字体文件大、链路慢，读超时给足；不做重试（重试由用户点击触发）。 */
  private val client by lazy {
    HttpClients.build(
      name = "font-download",
      connectTimeoutSeconds = 15,
      readTimeoutSeconds = 60,
      userAgent = HttpClients.appUserAgent,
    )
  }

  /**
   * 已加载字体族的进程内缓存。
   *
   * key 带上文件大小与修改时间：重新下载后 key 变化 ⇒ 自动重新解析，
   * 不会出现「换了字体文件、界面还是旧字形」。
   */
  private val familyCache = mutableMapOf<String, FontFamily>()

  /**
   * 字体目录。
   *
   * ⚠️ 这里**不建目录**：它会在组合期被 `rememberAppFontFamily` 调用（推导缓存 key），
   * 组合期做磁盘写属于主线程 IO。建目录只在真正落盘的 [install] 里做。
   */
  fun dir(context: Context): File = File(context.filesDir, DIR_NAME)

  fun fileFor(
    context: Context,
    asset: AppFontAsset,
  ): File = File(dir(context), asset.assetName)

  /** 该字体的所有文件是否都已落地。 */
  fun isInstalled(
    context: Context,
    font: AppFont,
  ): Boolean =
    font.assets.isNotEmpty() &&
      font.assets.all { fileFor(context, it).let { f -> f.isFile && f.length() > 0L } }

  /** 已占用空间（字节）。设置页用它显示「已下载 · 8.4 MB」。 */
  fun installedBytes(
    context: Context,
    font: AppFont,
  ): Long = font.assets.sumOf { fileFor(context, it).takeIf { f -> f.isFile }?.length() ?: 0L }

  /** 删除该字体的全部文件，并清掉对应的字体族缓存。 */
  fun delete(
    context: Context,
    font: AppFont,
  ) {
    font.assets.forEach { asset ->
      val f = fileFor(context, asset)
      familyCache.remove("${f.absolutePath}:${f.length()}:${f.lastModified()}")
      runCatching { f.delete() }
    }
  }

  /**
   * 下载并安装一款字体（多个文件则依次下载）。
   *
   * @param urlFor 由调用方给出每个文件的下载地址（便于统一处理镜像与仓库地址）
   * @param onProgress 0f~1f，跨文件的整体进度
   * @return true = 全部文件就位
   */
  suspend fun install(
    context: Context,
    font: AppFont,
    urlFor: (AppFontAsset) -> String?,
    onProgress: (Float) -> Unit,
  ): Boolean = withContext(Dispatchers.IO) {
    if (font.assets.isEmpty()) return@withContext true
    if (!dir(context).let { it.exists() || it.mkdirs() }) {
      Log.w(TAG, "字体目录创建失败：${dir(context).absolutePath}")
      return@withContext false
    }
    font.assets.forEachIndexed { index, asset ->
      val url =
        urlFor(asset) ?: run {
          Log.w(TAG, "字体 ${font.key} 的 ${asset.assetName} 没有可用地址")
          return@withContext false
        }
      val ok =
        downloadOne(url, fileFor(context, asset)) { fraction ->
          onProgress((index + fraction) / font.assets.size)
        }
      if (!ok) {
        // 失败就清掉半成品：留着会让 isInstalled 判定为「部分已装」，下次又要重下
        font.assets.forEach { runCatching { fileFor(context, it).delete() } }
        return@withContext false
      }
    }
    onProgress(1f)
    true
  }

  /**
   * 下载单个文件到 [dst]。
   *
   * 失败路径（HTTP 错误 / 断流 / 不是真字体）都返回 false 并删掉临时文件 ——
   * 调用方只需要一个「成没成」，不需要区分异常类型。
   */
  private fun downloadOne(
    url: String,
    dst: File,
    onProgress: (Float) -> Unit,
  ): Boolean {
    val tmp = File(dst.parentFile, dst.name + TEMP_SUFFIX)
    return try {
      val response = client.newCall(Request.Builder().url(url).build()).execute()
      response.use { resp ->
        if (!resp.isSuccessful) {
          Log.w(TAG, "字体下载失败 HTTP ${resp.code}：$url")
          return false
        }
        val body = resp.body
        val total = body.contentLength()
        body.byteStream().use { input ->
          FileOutputStream(tmp).use { output ->
            val buffer = ByteArray(64 * 1024)
            var written = 0L
            while (true) {
              val read = input.read(buffer)
              if (read <= 0) break
              output.write(buffer, 0, read)
              written += read
              if (total > 0) onProgress((written.toFloat() / total).coerceIn(0f, 1f))
            }
          }
        }
      }
      if (!looksLikeFont(tmp)) {
        Log.w(TAG, "下载到的不是字体文件（可能是错误页）：$url")
        tmp.delete()
        return false
      }
      if (dst.exists()) dst.delete()
      if (!tmp.renameTo(dst)) {
        tmp.delete()
        return false
      }
      true
    } catch (e: IOException) {
      Log.w(TAG, "字体下载异常：$url", e)
      tmp.delete()
      false
    } catch (e: SecurityException) {
      Log.w(TAG, "字体下载被拒绝：$url", e)
      tmp.delete()
      false
    }
  }

  /** 4 字节魔数：TrueType / OpenType(CFF) / 'true' / 字体集合。 */
  private fun looksLikeFont(file: File): Boolean {
    if (!file.isFile || file.length() < 1024L) return false
    val head = ByteArray(4)
    val read = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(0)
    if (read < 4) return false
    val magic =
      (head[0].toInt() and 0xFF shl 24) or
        (head[1].toInt() and 0xFF shl 16) or
        (head[2].toInt() and 0xFF shl 8) or
        (head[3].toInt() and 0xFF)
    return magic == 0x00010000 || magic == 0x4F54544F || magic == 0x74727565 || magic == 0x74746366
  }

  /**
   * 把已落地的文件加载成 Compose 字体族；没装好返回 null（调用方退回系统字体）。
   *
   * 可变字体会**用同一个文件声明多档字重**（`wght` 轴），这样标题、正文的粗细层次是
   * 字体自己设计的，而不是系统对字形做粗暴加粗（中文假粗体在小字号下会糊成一团）。
   * 静态字重字体只声明它有的那几档，更粗的交给系统合成。
   */
  fun loadFamily(
    context: Context,
    font: AppFont,
  ): FontFamily? {
    if (!font.downloadable || !isInstalled(context, font)) return null
    val files = font.assets.map { fileFor(context, it) }
    val cacheKey = files.joinToString("|") { "${it.absolutePath}:${it.length()}:${it.lastModified()}" }
    familyCache[cacheKey]?.let { return it }

    val family =
      runCatching {
        if (font.variable) {
          val file = files.first()
          FontFamily(
            variableWeights.map { weight ->
              Font(
                file = file,
                weight = weight,
                style = FontStyle.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
              )
            },
          )
        } else {
          FontFamily(
            font.assets.mapIndexed { index, asset ->
              Font(file = files[index], weight = asset.weight, style = FontStyle.Normal)
            },
          )
        }
      }.onFailure { Log.w(TAG, "字体加载失败：${font.key}", it) }
        .getOrNull()

    if (family != null) familyCache[cacheKey] = family
    return family
  }

  /** 可变字体要声明的字重档位：覆盖 Material3 用到的全部档位。 */
  private val variableWeights: List<FontWeight> =
    listOf(
      FontWeight.Light,
      FontWeight.Normal,
      FontWeight.Medium,
      FontWeight.SemiBold,
      FontWeight.Bold,
      FontWeight.ExtraBold,
    )
}
