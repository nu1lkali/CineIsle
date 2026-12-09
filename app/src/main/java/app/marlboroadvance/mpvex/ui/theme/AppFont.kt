package app.marlboroadvance.mpvex.ui.theme

import androidx.compose.ui.text.font.FontWeight

/**
 * 一款可选字体里的一个字体文件。
 *
 * 中文全字库字体没有「一款一个文件」的通用保证：思源黑体是按字重分文件的（Regular / Medium…），
 * 小米和 OPPO 的官方包也是逐字重分发。所以这里用「字体 → 若干文件」两层，
 * 而不是假设一款字体只有一个文件。
 *
 * @param assetName release 里的资产文件名（也是本地落地文件名）
 * @param weight 该文件对应的字重。只有一个文件时固定 [FontWeight.Normal]，
 *   更粗的文本交给系统做合成加粗
 * @param url 第三方直链。非空表示这款字体直接从原作者 / 镜像项目的发布页取，
 *   **不占本项目的发布资产**（霞鹜系两款走这条路）；为空则落到本项目的 `fonts` 资产。
 */
data class AppFontAsset(
  val assetName: String,
  val weight: FontWeight,
  val url: String? = null,
)

/**
 * 设置页里可选的**应用字体**清单。
 *
 * ## 为什么字体不进 APK
 *
 * 一款中文全字库字体 8~17 MB，装四款就是 40 MB 以上，而多数用户只会用系统默认。
 * 所以字体**按需下载**（见 `AppFontStore`），装完即用，卸载字体只是删一个文件。
 *
 * ## 授权
 *
 * 清单里每款都必须「免费商用」，且**不改字形文件本身**（不裁剪、不二次开发）——
 * 部分厂商的许可明确禁止改编，裁剪子集虽然能省一半体积，但那是许可不允许的动作。
 * 因此这里只做「原样分发 + 注明作者」。
 *
 * ## 日文
 *
 * 中日文的汉字字形标准不同（骨、直、今 等字在两边写法不一样），所以**日文字幕/番剧**
 * 必须用日文字形的字库，否则一屏假名里混着中文字形的汉字，很出戏。
 * 这就是清单里单独列「思源黑体（日文）」的原因，而不是指望简中字库兼职。
 *
 * ⚠️ `key` 是存进偏好的值，**发布后不可改**，否则用户的选择会静默失效退回默认。
 */
enum class AppFont(
  val key: String,
  /** 设置页显示名 */
  val title: String,
  /** 副标题：说清它适合谁、以及只有哪些字重 */
  val detail: String,
  /** 授权与来源，展示在下载确认框里（免费商用是硬性前提） */
  val license: String,
  /** 预估下载体积（展示用；实际以服务器返回为准） */
  val approxBytes: Long,
  val assets: List<AppFontAsset>,
  /**
   * 该字体是否为**可变字体**（一个文件包含 100~900 全部字重）。
   *
   * 可变字体可以在同一个文件上按 `wght` 轴取不同字重，所以标题/正文的粗细层次是真的，
   * 不是系统合成出来的假粗体。静态字重的字体只能声明它实际拥有的那几档。
   */
  val variable: Boolean = false,
) {
  /** 系统默认：不落地任何文件，选中即恢复。 */
  System(
    key = "system",
    title = "系统默认",
    detail = "跟随系统字体，不占用存储",
    license = "",
    approxBytes = 0L,
    assets = emptyList(),
  ),

  /**
   * 思源黑体（简体）。
   *
   * 选 Regular + Medium 两个文件而不是一个：只有 Regular 时，标题的加粗全靠系统合成，
   * 中文合成加粗会糊笔画（尤其小字号）；Medium 是设计好的中间字重，标题用它更干净。
   * 这也是这套字体里唯一一个「多文件」的条目，其余都只发一个文件。
   */
  SourceHanSansCN(
    key = "source_han_sans_cn",
    title = "思源黑体（简体）",
    detail = "正文 Regular + 标题 Medium · 简体字形，字库覆盖最全",
    license = "SIL Open Font License 1.1 · 可免费商用、可原样分发",
    approxBytes = 16_835_780L,
    assets =
      listOf(
        AppFontAsset("SourceHanSansCN-Regular.otf", FontWeight.Normal),
        AppFontAsset("SourceHanSansCN-Medium.otf", FontWeight.Medium),
      ),
  ),

  /**
   * 思源黑体（日文）。
   *
   * 日文字形的假名与汉字：看番、看日影时不会出现「汉字按简体写法、假名按日文」的混排割裂感。
   * 发的是可变字体（8.4 MB 覆盖 100~900 全部字重），比逐字重发 OTF 省一半以上体积。
   */
  SourceHanSansJP(
    key = "source_han_sans_jp",
    title = "思源黑体（日文）",
    detail = "日文字形（假名与汉字均按日文标准）· 可变字重 100–900",
    license = "SIL Open Font License 1.1 · 可免费商用、可原样分发",
    approxBytes = 8_423_476L,
    assets = listOf(AppFontAsset("SourceHanSansJP-VF.otf", FontWeight.Normal)),
    variable = true,
  ),

  /** 小米 MiSans：屏幕显示优化过，字面偏方正，中文正文观感清爽。官方包只有静态字重。 */
  MiSans(
    key = "mi_sans",
    title = "MiSans（小米）",
    detail = "屏幕阅读优化 · 单一字重（更粗的文本由系统合成）",
    license = "MiSans 字体许可 · 免费商用；不得修改字形，不得单独售卖字体",
    approxBytes = 7_924_400L,
    assets = listOf(AppFontAsset("MiSans-Regular.ttf", FontWeight.Normal)),
  ),

  /** OPPO Sans：字形略窄，长标题不容易被截断。官方包同样只有静态字重。 */
  OPPOSans(
    key = "oppo_sans",
    title = "OPPO Sans",
    detail = "字形偏窄，长片名更省位置 · 单一字重",
    license = "OPPO Sans 字体许可 · 免费商用；不得修改字形，不得单独售卖字体",
    approxBytes = 9_120_176L,
    assets = listOf(AppFontAsset("OPPOSans3-Regular.ttf", FontWeight.Normal)),
  ),
  /**
   * 霞鹜新晰黑：霞鹜文楷的黑体孪生，7 MB 出头，是清单里最轻的一款中文字体。
   *
   * 走**作者自己的发布页直链**（见 [AppFontAsset.url]），不进本项目的发布资产 ——
   * 这类社区字体会持续更新，跟着作者发版比我们转发一份更不容易过期。
   */
  LxgwNeoXiHei(
    key = "lxgw_neo_xihei",
    title = "霞鹜新晰黑",
    detail = "字形偏瘦，同字号装得下更多字 · 单一字重",
    license = "SIL Open Font License 1.1 · 由 LXGW 项目发布，可免费商用",
    approxBytes = 7_475_784L,
    assets =
      listOf(
        AppFontAsset(
          assetName = "LXGWNeoXiHei.ttf",
          weight = FontWeight.Normal,
          url = "https://github.com/lxgw/LxgwNeoXiHei/releases/download/v1.309/LXGWNeoXiHei.ttf",
        ),
      ),
  ),

  /**
   * 霞鹜文楷（国标字形版）：楷体，笔画带书写感。
   *
   * 选 GB 版而不是默认版：GB 版按大陆字形标准排字（骨、直、今 等字），
   * 和界面里其它中文的写法一致，不会出现「一个字两种骨架」。
   * 体积 25 MB，是清单里最大的两款之一，所以下载确认框会先报体积。
   */
  LxgwWenKai(
    key = "lxgw_wenkai",
    title = "霞鹜文楷",
    detail = "楷体，笔画带书写感 · 单一字重（更粗由系统合成）",
    license = "SIL Open Font License 1.1 · 由 LXGW 项目发布，可免费商用",
    approxBytes = 26_170_696L,
    assets =
      listOf(
        AppFontAsset(
          assetName = "LXGWWenKaiGB-Regular.ttf",
          weight = FontWeight.Normal,
          url =
            "https://github.com/lxgw/LxgwWenkaiGB/releases/download/v1.530/LXGWWenKaiGB-Regular.ttf",
        ),
      ),
  ),

  /**
   * 思源宋体（Noto Serif SC 可变字体）：清单里唯一的衬线字体。
   *
   * 影视详情页大量是成段的中文简介、影评与演职员表，衬线在长文上的可读性明显好于黑体；
   * 黑体看标题、宋体读正文，是中文排版里最常规的一对搭配。
   * 发的是可变字体：25 MB 覆盖 100–900 全部字重，不用为每个字重各存一份。
   */
  NotoSerifSC(
    key = "noto_serif_sc",
    title = "思源宋体",
    detail = "衬线字形，长段简介与影评更好读 · 可变字重 100–900",
    license = "SIL Open Font License 1.1 · 可免费商用、可原样分发",
    approxBytes = 25_125_512L,
    assets = listOf(AppFontAsset("NotoSerifSC-VF.ttf", FontWeight.Normal)),
    variable = true,
  ),
  ;

  /** 是否需要下载（系统默认不需要）。 */
  val downloadable: Boolean get() = assets.isNotEmpty()

  companion object {
    /**
     * 从偏好里存的字符串还原字体。
     *
     * 未知值（用户降级、或以后删掉某一款）一律回退 [System]：
     * 界面上宁可显示「系统默认」也不要显示一个选不中、也删不掉的幽灵项。
     */
    fun fromKey(key: String?): AppFont = entries.firstOrNull { it.key == key } ?: System

    /** 设置页里可下载的字体（不含系统默认）。 */
    val downloadableFonts: List<AppFont> = entries.filter { it.downloadable }
  }
}
