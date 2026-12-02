package app.marlboroadvance.mpvex.domain.smartmerge

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * 「花絮挂到正片」的纯函数层：把正片（donor）的元数据搬到合并结果条目上。
 *
 * 背景：Emby 的 `POST /Videos/MergeVersions` 官方不认主项目参数，200 空 body，
 * 最终保留哪套元数据由服务端决定。花絮是刮不出来的普通 Movie、名字不规则，
 * 合并后如果留下花絮的元数据，用户看到的就是一堆乱码片名 —— 所以必须在合并后
 * 把正片的身份字段整包回写过去。
 *
 * ⚠️ 全程在 [JsonObject] 上做手术，**绝不回传 `EmbyItem` data class**：
 * `POST /Items/{id}` 缺字段会被服务端清空（演职员合并踩过这个坑，见 emby-person-merge.md）。
 *
 * ⚠️ 只动下面的身份字段，绝不碰 `Id` / `Path` / `MediaSources` / `UserData`：
 *  - `MediaSources` 是 MergeVersions 刚建好的多版本命脉，动了就前功尽弃；
 *  - `UserData`（播放进度 / 收藏）刻意保留结果条目自己的，不抹掉用户数据。
 */
object ExtraAttach {
  private val json = Json { ignoreUnknownKeys = true }

  /**
   * 要从 donor 搬到结果条目的身份字段。
   *
   * 与 `EmbyItemFields.RAW` 对齐（那份字段保证整包回写不丢值），额外含 `Name` ——
   * Name 是默认字段，服务端本来就会返回，但必须显式列出来才会被 transplant。
   * `ImageTags` 刻意不在里面：图片是独立的二进制资源，光搬 tag 会指向不存在的图，
   * 反而显示破图；封面另行处理（若服务端保留的就是正片封面则无需动）。
   */
  val METADATA_KEYS: List<String> = listOf(
    "Name",
    "OriginalTitle",
    "SortName",
    "Overview",
    "Genres",
    "Tags",
    "Studios",
    "ProductionLocations",
    "People",
    "OfficialRating",
    "CommunityRating",
    "PremiereDate",
    "ProductionYear",
    "ProviderIds",
    "Taglines",
  )

  /**
   * 把 donor（正片）的身份字段搬到 result（合并结果）上，返回整包 JSON 供回写。
   *
   * 规则：donor 有非空的键才覆盖；donor 没有的键保留 result 原值 —— 宁可少写，
   * 也别把有值字段清成空。这样"元数据按正片来"是尽力而为，不会误伤。
   *
   * @param donorRaw 合并**前**抓的正片完整原文（合并后 Id 可能失效，必须提前抓）
   * @param resultRaw 合并结果条目的完整原文
   */
  fun transplantMetadata(donorRaw: String, resultRaw: String): String {
    val donor = json.parseToJsonElement(donorRaw).jsonObject
    val result = json.parseToJsonElement(resultRaw).jsonObject
    val merged = result.toMutableMap()
    for (key in METADATA_KEYS) {
      val value = donor[key] ?: continue
      if (isBlank(value)) continue
      merged[key] = value
    }
    // 封面：donor 有 Primary tag 时，结果条目没有则补上（有则不动，避免覆盖服务端刚生成的）
    val donorTags = donor["ImageTags"] as? JsonObject
    val resultTags = result["ImageTags"] as? JsonObject
    val donorPrimary = donorTags?.get("Primary")?.takeIf { !isBlank(it) }
    if (donorPrimary != null && resultTags?.get("Primary")?.let { isBlank(it) } != false) {
      val tags = (resultTags ?: JsonObject(emptyMap<String, JsonElement>())).toMutableMap()
      tags["Primary"] = donorPrimary
      merged["ImageTags"] = JsonObject(tags)
    }
    return JsonObject(merged).toString()
  }

  /**
   * 把「元数据回写」用的 JSON 里会重新触发版本绑定的字段清掉。
   *
   * 真机反馈：合并后回读到的是**多版本条目**（`MediaSources` 里已经有两条来源），
   * 我们把它整包原样 POST/PUT 回去，部分服务端（兼容层）会据此**再扩散一次版本绑定** —
   * 表现就是「正片显示 2 个版本，被并进来的花絮也显示 2 个版本」。合并本身已经把版本
   * 关系建好了，元数据回写只该改身份字段，绝不能再带版本来源。
   *
   * 只用于元数据回写这一步；整包编辑（编辑元数据抽屉）仍然原样发送。
   */
  fun withoutVersionBinding(rawJson: String): String {
    val stripped = json.parseToJsonElement(rawJson).jsonObject.toMutableMap()
    // 凡是与「版本 / 媒体源 / 媒体流」相关的顶层字段一律不写回。标准 Emby 用
    // MediaSources / MediaStreams，兼容层 / 插件还可能带 MediaSourceCount、
    // AlternateSources 等，按前缀一起清掉最稳 —— 元数据回写永远不需要它们。
    val versionKeys = stripped.keys.filter { key ->
      key.startsWith("MediaSource", ignoreCase = true) ||
        key.startsWith("MediaStream", ignoreCase = true) ||
        key.equals("AlternateSources", ignoreCase = true)
    }
    versionKeys.forEach { stripped.remove(it) }
    return JsonObject(stripped).toString()
  }

  /** 回读校验：结果条目的关键身份字段是否已经是正片的。 */
  data class MetadataCheck(
    val ok: Boolean,
    val mismatches: List<String>,
  )

  /**
   * @param resultRaw 回写后重新拉的结果条目原文
   * @param donorRaw 合并前抓的正片原文（期望值来源）
   */
  fun verifyMetadata(resultRaw: String, donorRaw: String): MetadataCheck {
    val donor = json.parseToJsonElement(donorRaw).jsonObject
    val result = json.parseToJsonElement(resultRaw).jsonObject
    val mismatches = mutableListOf<String>()
    // 关键三件套：Name / ProviderIds / Overview。其余字段差一点不影响"这片子认得出来"。
    val name = donor["Name"]?.takeIf { !isBlank(it) }
    if (name != null && !same(result["Name"], name)) mismatches += "名称"
    val provider = donor["ProviderIds"]?.takeIf { !isBlank(it) }
    if (provider != null && !same(result["ProviderIds"], provider)) mismatches += "番号/外部ID"
    val overview = donor["Overview"]?.takeIf { !isBlank(it) }
    if (overview != null && !same(result["Overview"], overview)) mismatches += "简介"
    return MetadataCheck(ok = mismatches.isEmpty(), mismatches = mismatches.distinct())
  }

  private fun same(a: JsonElement?, b: JsonElement): Boolean = a?.toString() == b.toString()

  private fun isBlank(value: JsonElement): Boolean = when (value) {
    is JsonPrimitive -> value.content.isBlank()
    is JsonObject -> value.isEmpty()
    is JsonArray -> value.isEmpty()
    else -> false
  }
}
