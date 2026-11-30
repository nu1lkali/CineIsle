package app.marlboroadvance.mpvex.domain.emby

import app.marlboroadvance.mpvex.ui.player.subtitle.smart.Identifier
import app.marlboroadvance.mpvex.ui.player.subtitle.smart.TitleFacts

/**
 * 从条目名里取番号，供「刮削元数据（识别）」的检索用。
 *
 * ## 为什么需要
 *
 * 番号类片名在媒体库里通常长这样：
 *
 * ```
 * KAWD-522 新人NO.1STYLE 専属デビュー 三上悠亜
 * [SSIS-123] 某标题 [4K]
 * FC2-PPV-1234567 素人
 * ```
 *
 * Emby 的元数据源是**按标题模糊匹配**的：整串日文丢过去几乎匹配不到，
 * 用户的实际做法是自己手动把片名删掉、只留番号再搜 —— 那这件事就该由 App 做掉。
 *
 * ## 复用字幕匹配那一套，不另起一套
 *
 * 番号识别在本项目里已经有一套成熟实现（`ui/player/subtitle/smart` 下的
 * `FilenameNormalizer` → `NoiseCleaner` → `IdentifierExtractor`），
 * 它解决了站点前缀（`www.98T.la@`）、分辨率 / 编码噪音、厂牌黑名单、
 * 年份与分辨率排除、置信度分级等一大堆边角 —— 那套规则是拿真实库反复调出来的。
 *
 * 这里**不重写正则**，只做「把它接到识别检索上」这一层：
 * 拿到置信度最高的那个 [Identifier] 之后，用它在原文里命中的片段作为检索词。
 *
 * ## 只认足够可信的番号
 *
 * 提取器有八档置信度，其中 `TAIL`（裸 3~4 位数字，如 `272-carib`）
 * 只有 0.35，`SINGLE`（单字母厂牌 `n0907`）只有 0.82。
 * 那种东西当检索词丢给元数据源等于瞎猜 ——
 * 所以这里卡 [MIN_CONFIDENCE]，低置信度一律返回 null、退回「用原名检索」。
 */
object EmbyTitleCode {

  /**
   * 最低置信度。0.8 之上是 VENDOR / DIGIT_BRAND / DATE / FC2 / HEYZO / COMPACT 这几档；
   * 0.8 之下只剩 `SINGLE`（单字母厂牌 `n0907`）与后备的 `TAIL`（裸数字）。
   *
   * 取 0.8：识别检索**认错的代价比不认更高** —— 搜出一堆别的片，
   * 比原来「搜不到」更让人摸不着头脑。而 `n0907` 这种单字母写法
   * 在 Emby 条目名里本来就少见，退回原名检索不吃亏。
   */
  private const val MIN_CONFIDENCE = 0.8

  /**
   * 取名字里最可信的番号。
   *
   * @return 在原文里命中的番号片段（已大写、`_` 折成 `-`），如 `KAWD-522` / `FC2-PPV-1234567`；
   *        认不出、置信度不够、或认出多个互相矛盾的编号时返回 null
   */
  fun of(title: String?): String? {
    val text = title?.trim().orEmpty()
    if (text.isEmpty()) return null
    // `_` 先折成 `-` 再交给提取器：那套规则的厂牌分支只认 `-`
    // （`SSIS_123` 直接喂进去会被判成无番号，而 `SSIS-123` 能认）。
    // 这一步只改分隔符，不影响字母与数字 —— 属于清洗该做的事，不是放宽判据。
    val facts = TitleFacts.of(text.replace('_', '-'))
    // 认出多个互相矛盾的编号（文件名里塞了两部片子）⇒ 不猜，退回原名检索
    if (facts.ambiguous) return null
    val top = facts.identifiers.firstOrNull() ?: return null
    if (top.confidence < MIN_CONFIDENCE) return null
    return format(top)
  }

  /**
   * 拼回「人能读、元数据源能认」的番号写法。
   *
   * ## 为什么不直接拼三段
   *
   * `IdentifierExtractor` 的几条规则把**不同来源的片段拼进了同一个字段**，
   * 按 `letters-numericCore` 硬拼会造出数据库里不存在的写法。实测产出：
   *
   * | 原名 | letters | numericRaw | 硬拼 | 正确的样子 |
   * |---|---|---|---|---|
   * | `259LUXU-1234` | `LUXU` | `2591234` | `LUXU-2591234` ✗ | `259LUXU-1234` |
   * | `300MIUM-123` | `MIUM` | `300123` | `MIUM-300123` ✗ | `300MIUM-123` |
   * | `011214-521` | （空） | `011214521` | `011214521` ✗ | `011214-521` |
   * | `FC2-PPV-1234567` | `FC2` | `1234567` | `FC2-1234567` ✗ | `FC2-PPV-1234567` |
   *
   * ## 所以直接用 `raw`
   *
   * [Identifier.raw] 是**在名字里命中的那段原文**，原样就是正确写法
   * （`259LUXU-1234` / `FC2-PPV-1234567` / `011214-521` 都对）。
   * 只做两件事：大写、把 `_` 折成 `-`（元数据源普遍按 `-` 建索引）。
   *
   * `raw` 一定是正则命中的完整片段，不存在「缺一段」的情况 —— 不需要再比对三段
   * 去猜它是否成型，那样只会引入单字母厂牌的误判。
   */
  private fun format(identifier: Identifier): String =
    identifier.raw.uppercase().replace('_', '-')
}
