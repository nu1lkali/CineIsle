package app.marlboroadvance.mpvex.domain.emby

/**
 * 刮削提交后的**回读代际闸门**。
 *
 * `RemoteSearch/Apply` 只代表服务器接受了请求，真正的元数据写入在后台进行。
 * 客户端要延迟回读一次条目；但「回读」本身也是异步的，必须防止下面两种旧数据回灌：
 *
 * 1. 同一条目重复刮削 ⇒ 第一次的回读比第二次晚回来，不能覆盖第二次的结果；
 * 2. 用户手动下拉刷新 ⇒ 整页结果比在途的回读更新，不能让单条回读把整页结果改回去。
 *
 * 所以用**全局递增的令牌**而不是布尔开关：每次提交 / 作废都发一个新令牌，
 * 回读协程在写卡片前必须再问一次「我还作数吗」。按条目分别记令牌，
 * 两个不同条目的刮削互不干扰。
 */
class ScrapeRefreshGuard {
  private val lock = Any()
  private var epoch = 0L
  private val currentByItem = HashMap<String, Long>()

  /** 新一次提交：作废旧令牌，返回本次唯一令牌。 */
  fun begin(itemId: String): Long = synchronized(lock) {
    ++epoch
    currentByItem[itemId] = epoch
    epoch
  }

  /** 回读落地前调用：false 就整批丢弃，绝不写卡片。 */
  fun isCurrent(itemId: String, token: Long): Boolean = synchronized(lock) {
    currentByItem[itemId] == token
  }

  /**
   * 整批作废（手动下拉刷新 / 分页重载）。
   *
   * ⚠️ 必须先递增 epoch 再清空：若只是清空，下一次 begin 又从旧值 +1，
   * 可能与尚未结束的回读拿到同一个令牌，旧结果就能蒙混过关。
   */
  fun invalidateAll() {
    synchronized(lock) {
      ++epoch
      currentByItem.clear()
    }
  }
}

/**
 * 刮削前后「卡片可见字段」的稳定指纹。
 *
 * 为什么需要它：判断刮削是否真正生效，**不能**靠「回读拿到了非空条目」——
 * `RemoteSearch/Apply` 是后台写库，提交后立刻 GET 拿到的几乎必然还是刮削前的旧条目。
 * 旧条目非空 ⇒ 被当成"更新成功"写回卡片 ⇒ 用户看到的就是"干等着卡片不变"。
 * 只有把回读结果与提交前的卡片做指纹对比、确认字段真的变了，才算刮削落地。
 *
 * 字段只取**列表卡片端点（fields=CORE）与详情端点（fields=ITEM_FIELDS_CORE）都会返回**
 * 的交集：Name / SortName / Overview / Taglines / Genres / Tags / Studios /
 * ProductionLocations / ImageTags。刻意排除：
 *  - UserData / Path / DateCreated / Size：与刮削无关、每次请求都可能不同；
 *  - OriginalTitle / ProductionYear / CommunityRating / ProviderIds：详情端点才给，
 *    列表卡片上是 null，拿来做基线比对会"天然不同"⇒ 第一次回读就误判成功；
 *  - TagItems / BackdropImageTags：不是所有列表部署都回传，同上。
 *
 * 集合一律先排序再拼，Map 按 key 排序，所以两次回读即使字段顺序不同也得到同一指纹；
 * 分隔符用控制字符，避免标题里带逗号 / 竖线时拼出碰撞。
 */
fun scrapeCardFingerprint(
  name: String?,
  sortName: String?,
  overview: String?,
  taglines: List<String>,
  genres: List<String>,
  tags: List<String>,
  studios: List<String>,
  productionLocations: List<String>,
  imageTags: Map<String, String>,
): String {
  val sep = '\u0001'
  val inner = "\u0002"
  fun part(value: String?): String = (value ?: "") + sep
  fun part(values: List<String>): String = values.sorted().joinToString(inner) + sep
  fun part(map: Map<String, String>): String =
    map.entries.sortedBy { it.key }.joinToString(inner) { "${it.key}=${it.value}" } + sep
  return part(name) + part(sortName) + part(overview) + part(taglines) + part(genres) +
    part(tags) + part(studios) + part(productionLocations) + part(imageTags)
}
