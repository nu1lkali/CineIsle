package app.marlboroadvance.mpvex.domain.emby

/**
 * 刮削（识别）的共享纯逻辑。
 *
 * 提取动机：手动刮削对话框（Classic / Cine 两套）各自写了一份
 * [remoteSearchTypeOf] / [providerIdOf]；新增「未刮削批量扫描」必须走**完全相同**的
 * 检索口径，否则批量刮出来的结果和用户在手动对话框里看到的不一致。
 * 把这三件事收在同一个地方，手动与批量都调用它，行为只可能有一份。
 */
object ScrapeSupport {

  /** 这些类型远程检索按 Series 进行，单集 / 季的文件名不能用来改剧名。 */
  private val SOURCE_OVERRIDE_DISABLED_TYPES = setOf("Series", "Season", "Episode")

  private data class TitleSelection(
    val code: String?,
    val corrected: Boolean,
  )

  /** 条目原始路径 + 各媒体源路径；重复路径只留一份，避免同一文件被误判成冲突。 */
  private fun sourcePathsOf(item: EmbyItem): List<String> = buildList {
    item.Path?.takeIf { it.isNotBlank() }?.let { add(it) }
    item.MediaSources?.forEach { source ->
      source.Path?.takeIf { it.isNotBlank() }?.let { add(it) }
    }
  }.distinct()

  private fun titleSelectionOf(item: EmbyItem): TitleSelection {
    val titleCode = EmbyTitleCode.of(item.Name)
    if (item.Type.orEmpty() in SOURCE_OVERRIDE_DISABLED_TYPES) return TitleSelection(titleCode, false)
    val sourceCode = EmbyTitleCode.of(item.Name, sourcePathsOf(item), allowSourceOverride = true)
    return TitleSelection(
      code = sourceCode,
      // 只有「标题本来有番号，却被高可信文件番号改成另一个」才是纠错；
      // 标题无番号、文件只是补一个检索词时，仍保留原有年份 / 外部 ID 的约束。
      corrected = titleCode != null && sourceCode != null && sourceCode != titleCode,
    )
  }

  /** 手动刮削对话框的初始标题：文件路径纠错后的番号，认不出则退回条目原名。 */
  fun titleOf(item: EmbyItem): String = titleSelectionOf(item).code ?: item.Name.orEmpty()

  /** 是否已用文件番号纠正了不同的标题番号；为 true 时不应再被旧年份 / 外部 ID 拉回错误影片。 */
  fun hasSourceTitleCorrection(item: EmbyItem): Boolean = titleSelectionOf(item).corrected

  /**
   * 远程检索的类型名。
   *
   * 单集（Episode）和季（Season）在 Emby 里没有独立检索入口 —— 挂在整个剧集下面，
   * 只能按 Series 去搜；其余类型原样透传；认不出的类型按 Movie 兜底。
   */
  fun remoteSearchTypeOf(item: EmbyItem): String = when (item.Type.orEmpty()) {
    "Episode", "Season" -> "Series"
    "Movie", "Series", "BoxSet", "Person", "Book", "Game",
    "MusicAlbum", "MusicArtist", "MusicVideo", "Trailer",
    -> item.Type!!
    else -> "Movie"
  }

  /** 取条目已绑定的某个外部 ID；键名大小写不敏感（服务器可能回 Imdb 也可能 imdb）。 */
  fun providerIdOf(item: EmbyItem, key: String): String =
    item.ProviderIds.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value ?: ""

  /**
   * 组装检索条件，口径与手动刮削对话框逐字一致：
   * 番号优先（认不出退回原名）+ 年份 + 已绑定的外部 ID + 季号 / 集号。
   *
   * [IsAutomated] 保持 false：手动语义是"用本次结果覆盖已有元数据"，
   * 批量自动刮削同样希望覆盖，不能让服务器当成后台自动刷新而低优先处理。
   */
  fun lookupOf(item: EmbyItem): EmbyItemLookupInfo {
    val selection = titleSelectionOf(item)
    val ids = buildMap {
      providerIdOf(item, "imdb").takeIf { it.isNotBlank() }?.let { put("Imdb", it) }
      providerIdOf(item, "tmdb").takeIf { it.isNotBlank() }?.let { put("Tmdb", it) }
      providerIdOf(item, "tvdb").takeIf { it.isNotBlank() }?.let { put("Tvdb", it) }
    }
    return EmbyItemLookupInfo(
      Name = selection.code ?: item.Name,
      // 文件番号纠正了错误标题时，旧年份 / 外部 ID 属于上一次错误刮削的结果，
      // 继续带着它们会把远程检索重新精确拉回错误影片。只在纠错时撤掉这些约束。
      Year = if (selection.corrected) null else item.ProductionYear,
      ProviderIds = if (selection.corrected) null else ids.ifEmpty { null },
      ParentIndexNumber = item.ParentIndexNumber,
      IndexNumber = item.IndexNumber,
    )
  }

  /** 容器 / 文件夹类型：不参与未刮削扫描，它们不是"元数据缺失的媒体"。 */
  private val CONTAINER_TYPES = setOf("Folder", "CollectionFolder", "UserView", "BoxSet")

  /** 只有可播放的媒体本体才需要刮削；照片 / 音乐同样排除（元数据源对它们意义不同）。 */
  private val SCRAPE_TYPES = setOf("Movie", "Series", "Episode", "Video")

  /**
   * 判断条目是否"未刮削"。
   *
   * ⚠️⚠️ 判据只看**实际元数据是否缺失**，**绝不拿"有没有番号"当判据**：
   * 番号库几乎每条名字都带番号，若把番号当"未刮削"的充分条件，会把整个库
   * （哪怕封面简介年份都齐）全判成未刮削 —— 这正是 v383 第一版的翻车点
   * （4662 条全被判未刮削）。番号只用于拼检索词（[lookupOf]）。
   *
   * "已刮削"的可靠信号（命中任一即跳过）：
   * 外部 ID / 封面 / 简介 / 年份 / 外部链接。
   * 这五项全无的"裸条目"才算未刮削。
   */
  fun isUnscraped(item: EmbyItem, includeMissingOverview: Boolean = false): Boolean {
    val type = item.Type.orEmpty()
    if (type in CONTAINER_TYPES || type !in SCRAPE_TYPES) return false
    // 严格模式：把"有封面/年份但没简介"的也纳入（番号片常见无简介，默认不收，需要补简介时开）
    if (includeMissingOverview && item.Overview.isNullOrBlank()) return true
    return !hasScrapedTrace(item)
  }

  /**
   * 是否留有"被元数据源处理过"的痕迹。命中任一即视为已刮削。
   *
   * 封面用 [EmbyItem.ImageTags] 与 [EmbyItem.PrimaryImageTag] 两个字段一起判：
   * 不同 Emby 版本 / 不同列表接口对"主图 tag"的返回位置不一致，只认一个会漏。
   * [EmbyItem.ExternalUrls] 是 MetaTube 这类插件写的（内置源不产生），有就用、没有不影响 ——
   * 它不在扫描索取的 fields 白名单里（强行索取有 400 风险），只有服务端默认带回时才非空。
   */
  private fun hasScrapedTrace(item: EmbyItem): Boolean {
    if (providerIdOf(item, "Imdb").isNotBlank()) return true
    if (providerIdOf(item, "Tmdb").isNotBlank()) return true
    if (providerIdOf(item, "Tvdb").isNotBlank()) return true
    if (item.ImageTags["Primary"] != null) return true
    if (item.PrimaryImageTag != null) return true
    if (!item.Overview.isNullOrBlank()) return true
    if (item.ProductionYear != null) return true
    if (item.ExternalUrls.isNotEmpty()) return true
    return false
  }

  /** 结果列表里展示的"为什么被判为未刮削"（列缺失项），让用户能核对，而不是黑盒。 */
  fun unscrapedReason(item: EmbyItem): String = buildString {
    val missing = mutableListOf<String>()
    if (item.ImageTags["Primary"] == null && item.PrimaryImageTag == null) missing += "无封面"
    if (item.Overview.isNullOrBlank()) missing += "无简介"
    if (item.ProductionYear == null) missing += "无年份"
    if (item.ExternalUrls.isEmpty()) missing += "无外部链接"
    if (missing.isEmpty()) missing += "无外部 ID"
    append(missing.joinToString(" · "))
    // 番号不是判据，只是"待会儿批量刮削会用它做检索词"的提示
    titleSelectionOf(item).code?.let { append(" · 检索词 $it") }
  }
}
