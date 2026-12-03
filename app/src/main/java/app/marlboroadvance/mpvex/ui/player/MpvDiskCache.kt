package app.marlboroadvance.mpvex.ui.player

import android.content.Context
import java.io.File

/**
 * mpv 落盘播放缓存的目录管理（清单 #18）。
 *
 * ## 为什么单独一个类
 *
 * mpv 侧的接入只有两行（[MPVView] 里设 `cache-dir` / `cache-persize`），
 * 但**路径怎么算、怎么清、怎么报占用**这三件事有真坑，混进 `MPVView` 会把
 * 那个已经很长的 `initOptions` 撑得更难读，而且这几件事都值得单测。
 *
 * ## 目录选在 `cacheDir` 下而不是外部存储
 *
 * - 外部存储（`getExternalStoragePublicDirectory`）在 Android 10+ 需要
 *   `MANAGE_EXTERNAL_STORAGE` 权限才能读写，而且**用户一清媒体缓存就全没了** ——
 *   播放缓存本来就是可再生的数据，被顺手清掉不算损失，但体验上会让人以为设置没生效。
 * - `cacheDir`（应用私有缓存）无需任何权限，系统在存储紧张时会自动回收，
 *   这正是「可再生的缓存」该待的地方。截图目录反而该放外部存储（用户要能取到），
 *   那部分 `MPVView` 已经单独处理了。
 *
 * ## 三个必须记住的 mpv 侧约束
 *
 * 1. **`cache-dir` 必须是绝对路径**，给相对路径 mpv 会静默不落盘（不报错，只是不缓存）。
 * 2. **目录必须先 `mkdirs()`** —— mpv 不会替你建。
 * 3. **`cache-persize`（每流落盘上限）与 `demuxer-max-bytes`（内存缓冲上限）是两回事**，
 *    调大落盘上限**不会**让内存缓冲变大。内存那一侧由 `MPVView` 按系统版本固定，
 *    不在这里改。
 */
object MpvDiskCache {
  /** 缓存根目录名。放在 `cacheDir` 下，与截图等临时文件分开。 */
  private const val DIR_NAME = "mpv_stream_cache"

  /** 缓存占用超过这个比例就触发一次清理（对 mpv 的 LRU 阈值做一点余量）。 */
  private const val CLEANUP_THRESHOLD = 0.9

  /** 淘汰后要把用量压到上限的这个比例以下（留出下一集写入的余量，见 [trimIfNeeded]）。 */
  private const val TARGET_RATIO = 0.75

  /** 最近这么长时间内被写过的流文件不参与淘汰（防止删掉刚看完、正要接着看的那一集）。 */
  private const val KEEP_RECENT_MS = 15L * 60L * 1000L

  /**
   * 缓存根目录（**不保证已存在**，用之前自己 `mkdirs` 或调 [ensureDir]）。
   *
   * 放在 `externalCacheDir`：应用私有 `cacheDir` 太小（系统一般只给几十 MB，
   * 而缓存默认就是几百 MB），写满了会直接抛 `IOException`。
   * 外部应用专属缓存不需要任何权限。
   */
  fun cacheRoot(context: Context): File {
    val base = context.externalCacheDir ?: context.cacheDir
    return File(base, DIR_NAME)
  }

  /** 确保目录存在，返回它；建不出来（比如存储满）返回 null。 */
  fun ensureDir(context: Context): File? =
    runCatching {
      val dir = cacheRoot(context)
      if (dir.isDirectory || dir.mkdirs()) dir else null
    }.getOrNull()

  /** 当前占用（字节）。目录不存在时返回 0。 */
  fun sizeBytes(context: Context): Long =
    runCatching {
      val dir = cacheRoot(context)
      if (!dir.isDirectory) return@runCatching 0L
      dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

  /** 删掉整个缓存目录。返回是否真的清掉了（目录本来就不算清成功 —— 那是幂等的）。 */
  fun clear(context: Context): Boolean =
    runCatching {
      val dir = cacheRoot(context)
      !dir.exists() || dir.deleteRecursively()
    }.getOrDefault(false)

  /**
   * 开播前调用：**超限就腾出空间**，但**只删最旧的那些流**，不整个清空。
   *
   * ## 为什么需要主动清
   *
   * mpv 自己的 LRU 只保证「单条流不超过 `cache-persize`」，
   * **不保证总量不超过什么**。用户连着看 10 部片子，每部都还没到单流上限，
   * 总量早就把存储撑满了 —— 到那时候 mpv 写不进去，表现为「缓存开着但没效果」。
   * 所以这里按总量兜一次底。
   *
   * ## ⭐ v4014：从「整个目录 deleteRecursively」改成「按最旧淘汰」
   *
   * 旧实现一旦超阈值就把目录整个删掉 —— 包括**刚刚缓存完、用户很可能马上要重看**
   * 的那一部。总量越接近上限，越可能每场开播前都白清一次（刚缓存好的片子转手没了），
   * 这是「缓存好像没生效」的第二个来源。
   *
   * 新策略：按**最后修改时间**从旧到新删，直到用量降到 `TARGET_RATIO` 以下。
   * 保留 `TARGET_RATIO` 的余量而不是删到刚好等于上限 —— 否则下一集刚开播几百 MB
   * 就又越界，等于每集都清一轮。
   *
   * ## ⚠️ 为什么用 `lastModified` 而不是文件名/大小
   *
   * mpv 的 cache 文件名是它自己的哈希，没有可读的层级；但**正在写的那个文件**
   * 一定是 `lastModified` 最新的。调用时机固定在 `loadfile` **之前**
   * （见 `PlayerActivity.trimDiskCacheBeforeLoad`），此刻没有活跃写入，
   * 所以「最旧 = 最不可能被马上用到」这个判断成立。
   * 另外额外保留最近 15 分钟被碰过的文件，防止把「正在追的剧上一集」删掉。
   *
   * @return 是否执行了淘汰
   */
  fun trimIfNeeded(
    context: Context,
    limitMb: Int,
  ): Boolean {
    val limit = limitMb.coerceIn(MIN_SIZE_MB, MAX_SIZE_MB).toLong() * 1024L * 1024L
    val threshold = (limit * CLEANUP_THRESHOLD).toLong()
    val dir = cacheRoot(context)
    if (!dir.isDirectory) return false

    val files = runCatching { dir.walkTopDown().filter { it.isFile }.toList() }.getOrNull()
      ?: return false
    var total = files.sumOf { it.length() }
    // 当前用量已在阈值内就不动 —— 每部片子开播都扫一遍目录是白费 IO
    if (total <= threshold) return false

    val target = (limit * TARGET_RATIO).toLong()
    val recentCutoff = System.currentTimeMillis() - KEEP_RECENT_MS
    val evictable = files
      .filter { it.lastModified() < recentCutoff }
      .sortedBy { it.lastModified() }

    var removedAny = false
    for (f in evictable) {
      if (total <= target) break
      val len = f.length()
      if (runCatching { f.delete() }.getOrDefault(false)) {
        total -= len
        removedAny = true
      }
    }
    return removedAny
  }

  const val MIN_SIZE_MB = 64
  const val MAX_SIZE_MB = 2048

  /** 默认上限（MB）。与 [app.marlboroadvance.mpvex.preferences.PlayerPreferences.diskCacheSizeMb] 一致。 */
  const val DEFAULT_SIZE_MB = 512
}
