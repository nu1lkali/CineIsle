package app.marlboroadvance.mpvex.domain.emby

import app.marlboroadvance.mpvex.domain.subtitle.online.OnlineSubtitleLibraryScope
import java.util.concurrent.ConcurrentHashMap

/**
 * 首页「媒体库」随机抽取的纯逻辑。
 *
 * ## 为什么要单开一个文件
 *
 * 抽哪一个是随机数，但**能抽哪些**是一条有语义的规则：用户可以在设置里把不想被抽到的库
 * 排除掉，而「一个都没排除」必须是「全部参与」而不是「一个都不参与」—— 否则默认状态下
 * 按钮点下去毫无反应，用户会以为功能坏了。这条规则要能被单测直接钉住，
 * 所以放在这里而不是塞进 Composable。
 *
 * ## 参与名单按「排除」存
 *
 * 偏好里存的是**被排除**的库（[app.marlboroadvance.mpvex.preferences.BrowserPreferences.embyRandomLibraryExcluded]），
 * 界面上呈现的却是「参与」的勾选。两个方向的差别是有意的：
 * - 存排除 ⇒ 空集合天然等于「全部参与」，升级后老用户零配置即可用；
 * - 存排除 ⇒ 服务端**新加**的库自动参与，不会因为一份旧的显式名单被永久遗忘；
 * - 存排除 ⇒ 用户把勾全去掉时语义是「一个都不参与」（首页那个入口直接消失），
 *   不会像「存参与名单」那样掉回「全部参与」这种自相矛盾的状态。
 *
 * ## 排除项的 key
 *
 * 与网络字幕、中文字幕角标同一套 `serverId:userId|libraryId`（见 [OnlineSubtitleLibraryScope.key]）。
 * 换服务器 / 换账号不会串台：Emby 的库 Id 只在单服内唯一。
 */
object RandomLibraryPicker {
  /**
   * 上次抽到的库 Id，按服务器分开记。
   *
   * 存在**进程内存**里而不是偏好里：这只影响「连着点两下别抽到同一个」这种即时体验，
   * 没必要落盘，更不该在设置页里留下痕迹。首页每次从库里返回时那棵 Composable
   * 是重建的（`remember` 全丢），所以也不能只放 `remember` —— 那样返回首页再点一次，
  * 十次里有几次会抽到刚刚看过的那个，观感就是「随机坏了」。
   */
  private val lastPickedIds = ConcurrentHashMap<Long, String>()

  /**
   * 本次可以参与随机的库。
   *
   * @param libraries 首页当前**可见**的媒体库（已被「隐藏」过滤过的那一份）
   * @param excludedKeys 被排除的 key 集合，空集合 = 全部参与
   * @return 可参与随机的库；**一个都不剩时返回全部** —— 排除项多半来自已经删掉的库
   *   （服务端重建媒体库会换 Id），此时宁可多抽一个也不让入口变成死按钮。
   */
  fun candidates(
    libraries: List<EmbyItem>,
    excludedKeys: Set<String>,
    serverId: Long,
    userId: String,
  ): List<EmbyItem> {
    val available = libraries.filter { it.Id != null }
    if (available.isEmpty() || excludedKeys.isEmpty()) return available
    val kept = available.filter { library ->
      val id = library.Id ?: return@filter false
      OnlineSubtitleLibraryScope.key(serverId, userId, id) !in excludedKeys
    }
    return kept.ifEmpty { available }
  }

  /**
   * 从候选里抽一个。
   *
   * @param lastPickedId 上一次抽到的库 Id。候选多于一个时**排除它**，
   *   这样「不满意再抽一次」总能换一个；只剩一个候选时没有换的余地，原样返回。
   */
  fun pick(
    candidates: List<EmbyItem>,
    lastPickedId: String?,
  ): EmbyItem? {
    if (candidates.isEmpty()) return null
    val pool =
      if (candidates.size > 1 && lastPickedId != null) {
        candidates.filter { it.Id != lastPickedId }.ifEmpty { candidates }
      } else {
        candidates
      }
    return pool[kotlin.random.Random.nextInt(pool.size)]
  }

  /** 这台服务器上一次抽到的是哪个库（没有记录时返回 null）。 */
  fun lastPicked(serverId: Long): String? = lastPickedIds[serverId]

  /** 记住这一次的抽取结果，供下一次避开。 */
  fun rememberPick(
    serverId: Long,
    libraryId: String?,
  ) {
    if (serverId == 0L) return
    if (libraryId.isNullOrBlank()) {
      lastPickedIds.remove(serverId)
    } else {
      lastPickedIds[serverId] = libraryId
    }
  }
}
