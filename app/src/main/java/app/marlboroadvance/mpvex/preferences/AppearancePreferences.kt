package app.marlboroadvance.mpvex.preferences

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.preference.PreferenceStore
import app.marlboroadvance.mpvex.preferences.preference.getEnum
import app.marlboroadvance.mpvex.ui.theme.AppTheme
import app.marlboroadvance.mpvex.ui.theme.DarkMode
import app.marlboroadvance.mpvex.ui.theme.spacing
import app.marlboroadvance.mpvex.ui.cine.UiStyle
import kotlinx.collections.immutable.ImmutableList

class AppearancePreferences(
  preferenceStore: PreferenceStore,
) {
  val darkMode = preferenceStore.getEnum("dark_mode", DarkMode.System)
  val appTheme = preferenceStore.getEnum("app_theme", AppTheme.Dynamic)

  /**
   * 界面风格（`Classic` = 现有界面，`Cine` = 新的图像优先界面）。
   *
   * ⚠️ 默认必须是 [UiStyle.Classic]：老用户升级后界面一像素都不能变。
   * 也不能做成「首次启动让用户选」—— 新界面目前只覆盖首页，直接甩给所有人
   * 会得到「怎么一半新一半旧」的困惑，得让用户主动去外观设置里切。
   *
   * ⚠️ `getEnum` 存的是枚举 `name`（`Classic` / `Cine`），发布后不可改名，
   * 否则老用户的选择会静默失效、退回默认值。
   */
  val uiStyle = preferenceStore.getEnum("ui_style", UiStyle.Classic)

  val amoledMode = preferenceStore.getBoolean("amoled_mode", false)
  val unlimitedNameLines = preferenceStore.getBoolean("unlimited_name_lines", false)

  /**
   * 隐藏底部导航的文字标题，只留图标（首页 / 收藏 / 历史 / 本地 / 网络）。
   *
   * 两套界面都要遵守：Classic 的 `NavigationBar` 走 `label = null`，
   * Cine 的胶囊 Dock / 窄屏 Rail 只是不画那行文字。开关是「隐藏」而不是「显示」，
   * 默认 false ⇒ 升级后界面一个像素都不变。
   */
  val hideNavigationBarLabels = preferenceStore.getBoolean("hide_nav_labels", false)

  /**
   * 底部导航里**哪些页签可见**（首页 / 收藏 / 历史 / 本地 / 网络）。
   *
   * 存的是 `CineTab.name` 的集合，不是下标 —— 下标会随今后加页签而错位，
   * 名字是稳定标识（`getEnum` 同理）。**发布后这些字符串不可改名**。
   *
   * ⚠️ 默认值是「全部可见」：老用户升级后一个像素都不能变。
   * ⚠️ 空集不是合法状态：消费方（[visibleNavTabs]）会兜底成「只显示首页」，
   *    而不是干脆不画导航栏 —— 那样用户会彻底失去切页入口，只能清数据。
   */
  val nanoBarVisibleTabs =
    preferenceStore.getStringSet("nav_tabs_visible_v1", NavTab.allNames)


  /**
   * 启动时的默认页签。
   *
   * ⚠️ 与 [nanoBarVisibleTabs] 是两个独立的 key：把「启动落在哪页」和
   *    「导航栏显示哪些」混成一个字段，会导致「取消勾选默认页签」时
   *    顺带把默认页改掉，用户意图被悄悄改写。
   * ⚠️ 默认页签可能不在可见集合里（用户在设置里关掉了它）⇒ 消费方必须回退，
   *    回退顺序见 [visibleNavTabs]。
   */
  val nanoBarDefaultTab = preferenceStore.getEnum("nav_default_tab_v1", NavTab.Home)

  val hidePlayerButtonsBackground = preferenceStore.getBoolean("hide_player_buttons_background", false)
  val showUnplayedOldVideoLabel = preferenceStore.getBoolean("show_unplayed_old_video_label", true)
  val unplayedOldVideoDays = preferenceStore.getInt("unplayed_old_video_days", 7)
  val seekbarStyle = preferenceStore.getEnum("seekbar_style", SeekbarStyle.Thick)

  /**
   * 加载动画（见 `ui/theme/LoadingAnimation.kt`）。
   *
   * ⚠️ 存的是枚举的 `storageKey` 字符串，不是 `name` —— 与别处 `getEnum`（用 name）不同，
   *    所以这里手动读写，**发布后不可改这些 key 字符串**。
   * 默认 `system`（不启用 Lottie）：列表里每屏可能有几十个占位，
   * 全都跑 Lottie 会明显掉帧，所以动画默认只作用于「整屏加载」这类一次性场景。
   */
  val loadingAnimation = preferenceStore.getString("loading_animation", "system")

  /**
   * 加载动画的显示大小（缩放系数，1.0 = 各调用点写死的基准尺寸）。
   *
   * 默认 **1.1**：，但具体多大因人而异
   * （有人嫌列表里 48dp 够用，有人要看视频缓冲时更醒目的）⇒ 给一个略大的默认值，
   * 再放开到 0.5×~2.0× 让用户自己缩放。
   *
   * ⚠️ 存的是 Float 系数而不是 dp 绝对值：调用点的基准尺寸本就不同
   *    （列表整页 48dp、播放器画面层 96dp、行内 40dp），乘同一个系数才能
   *    「哪都变大、比例不变」；存绝对值就得给每个场景各配一个偏好。
   * ⚠️ 消费方是 `AppLoadingIndicator`（ui/theme/AppLoadingIndicator.kt）——
   *    它乘在 `size` 参数上，所以**调用方传了带尺寸的 modifier 时不吃缩放**
   *    （那种场景尺寸由布局决定，组件不该二次约束）。
   */
  val loadingAnimationScale = preferenceStore.getFloat("loading_animation_scale", 1.1f)

  /**
   * 应用字体（`AppFont.key`，见 `ui/theme/AppFont.kt`）。
   *
   * 存字符串而不是 enum：字体清单里加一款、删一款都不该影响老用户的取值，
   * 未知值由 `AppFont.fromKey` 统一回退成 `system`。
   * ⚠️ **发布后不可改这些 key 字符串**，否则用户的选择会静默失效。
   */
  val appFont = preferenceStore.getString("app_font", "system")

  /**
   * 字体下载地址前缀（可选）。
   *
   * 默认空 ⇒ 用项目 release 的 `fonts` 标签。留这个口子是因为国内直连 GitHub 经常失败，
   * 用户可以把同一批文件放到自己的镜像 / 网盘直链上，填前缀即可，不需要等发版。
   * 非空时按 `前缀 + 文件名` 拼接，所以前缀要**以 / 结尾**。
   */
  val appFontMirror = preferenceStore.getString("app_font_mirror", "")

  val topLeftControls =
    preferenceStore.getString(
      "top_left_controls",
      "BACK_ARROW,VIDEO_TITLE",
    )

  /**
   * 横屏顶栏右侧。
   *
   * 末位的 `DISLIKE` 是「标记为不喜欢」的出厂位置（见
   * [app.marlboroadvance.mpvex.ui.preferences.DislikeLayoutSync.DEFAULT_CLUSTER]）。
   *
   * ⚠️ **改这个默认值只对全新用户生效** —— 老用户本地已经存过值了（这正是
   * `bottom_left_controls` / `portrait_bottom_controls` 要带 v2/v3 的原因）。
   * 老用户靠 `App.onCreate` 里的一次性播种补上。两道都留着是因为：播种跑在后台线程，
   * 理论上存在「播放器先起来、播种还没落地」的空档，默认值能保证那个空档里按钮也在。
   */
  val topRightControls =
    preferenceStore.getString(
      "top_right_controls",
      "DECODER,CURRENT_CHAPTER,EMBY_FAVORITE,CAST,MORE_OPTIONS,DISLIKE,SUBTITLE_TIMELINE",
    )

  /**
   * 横屏右下簇（贴屏幕右缘）。
   *
   * 末尾那颗离拇指最近，留给「切回竖屏」（SCREEN_ROTATION）——
   * 横屏下最常做的就是看完切回竖屏，画面比例反而用得少，
   * 所以把两者对调：旋转挪到最右，比例退到左下簇原先旋转的位置。
   *
   * key 带 `_v2`：旧默认值已写进老用户本地存储，只改默认值不会生效。
   */
  val bottomRightControls =
    preferenceStore.getString(
      "bottom_right_controls_v2",
      "PICTURE_IN_PICTURE,SCREEN_ROTATION",
    )

  val bottomLeftControls =
    preferenceStore.getString(
      "bottom_left_controls_v2",
      "BACKGROUND_PLAYBACK,SLEEP_TIMER,LOCK_CONTROLS,REPEAT_MODE,SHUFFLE,AB_LOOP",
    )

  /**
   * 竖屏播放页的控件列表（默认值）。
   *
   * 竖屏屏宽有限（约 411dp）。顶栏是「返回 + 快捷开关」，标题不再占顶栏（见下），
   * 所以顶栏能放 5 个：解码器 / 音轨 / 字幕 / 收藏 / 更多。
   *
   * 底部是**一条连续按钮条**（左簇 + 右簇已合并居中），默认 8 个：
   * 倍速 / 循环 / 随机 / 锁屏 / 画中画 / 缩放 / 比例 / 旋转。
   * 8 × 42dp + 7 × 4dp ≈ 364dp，411dp 屏刚好放得下；再多的项可以用「播放器控件」设置自行增删。
   *
   * 上/下一集固定在屏幕正中，标题移到进度条上方，都不占按钮条。
   *
   * 从这份默认里拿掉的低频项（AB 循环、后台播放、章节、逐帧导航、屏幕旋转以外的画面项等）
   * 并没有消失 —— 它们可以在「播放器控件 → 竖屏控件」里加回来，
   * 其中大部分也能从「更多」面板的「快捷功能」进入。
   *
   * 注意 key 带了 `_v3`：v2 的默认值（15 项）已经写进了老用户的本地存储，
   * 只改默认值不会生效，换 key 才能让新布局落地。
   *
   * v3 相比 v2 又拿掉了 3 项挤在底部按钮条里的按钮（随机播放 / 缩放 / 画面比例）——
   * 底部只剩「倍速 / 循环 / 锁屏 / 画中画 / 屏幕旋转」5 个高频操作，不再抢画面。
   * 随机播放改到「更多」面板的「播放」分区，缩放与比例本来就在「更多 → 快捷功能」里。
   */
  val portraitBottomControls =
    preferenceStore.getString(
      "portrait_bottom_controls_v3",
      "DECODER,PREVIOUS,NEXT,EMBY_FAVORITE,DISLIKE,REPEAT_MODE,LOCK_CONTROLS," +
        "PICTURE_IN_PICTURE,SCREEN_ROTATION,CAST,MORE_OPTIONS,SUBTITLE_TIMELINE,SLEEP_TIMER",
    )

  /**
   * 「字幕时间线」按钮是否已经补进老用户的控件布局（一次性播种标记）。
   *
   * 与 [topRightControls] 的默认值配套：默认值只对**全新用户**生效（老用户的 CSV
   * 早已写进本地存储），老用户由 `App.seedSubtitleTimelineButton()` 在启动时补一次。
   * 播完置 true，之后不再动 —— 用户把它从所有簇里删掉是他的布局决定。
   */
  val subtitleTimelineButtonSeeded =
    preferenceStore.getBoolean("subtitle_timeline_btn_seeded", false)

  /**
   * 「定时关闭」按钮是否已经补进老用户的控件布局（一次性播种标记）。
   *
   * 与 [portraitBottomControls] / [bottomLeftControls] 的默认值配套：默认值只对
   * **全新用户**生效，老用户的 CSV 已经落在本地存储里，由
   * `App.seedSleepTimerButton()` 在启动时补一次。
   */
  val sleepTimerButtonSeeded =
    preferenceStore.getBoolean("sleep_timer_btn_seeded", false)

  /**
   * 「解码器」徽章是否已经补进老用户的控件布局（一次性播种标记）。
   *
   * 与 [topRightControls] / [portraitBottomControls] 的默认值配套：徽章改成
   * 「一点即切」后要能被看见才有意义，而控件 CSV 一旦落盘改默认值就只对全新用户生效，
   * 所以由 `App.seedDecoderBadge()` 给老用户补一次。
   */
  val decoderBadgeSeeded =
    preferenceStore.getBoolean("decoder_badge_seeded", false)

  fun parseButtons(
    csv: String,
    usedButtons: MutableSet<PlayerButton>,
  ): List<PlayerButton> =
    csv
      .splitToSequence(',')
      .map { it.trim().uppercase() }
      .mapNotNull { name ->
        try {
          PlayerButton.valueOf(name)
        } catch (_: IllegalArgumentException) {
          null
        }
      }.filter { it != PlayerButton.NONE }
      .filter { usedButtons.add(it) }
      .toList()
}

/**
 * 底部导航的五个页签。
 *
 * ⚠️ 这是**偏好层**的枚举，刻意不复用 `ui/cine` 的 `CineTab`：
 * `preferences` 包不依赖 UI 包（否则 Koin 装配、设置导出都会牵连 Compose），
 * 而 `CineTab` 持有 `ImageVector`，属于纯 UI 概念。两者按 `name` 一一对应，
 * 桥接代码在 `CineRoot` / `MainScreen` 里做（见 `CineTab.navTab()`）。
 *
 * ⚠️ 顺序就是导航栏的从左到右顺序，**发布后不可调换、不可改名**
 * （[AppearancePreferences.nanoBarVisibleTabs] 存的是 name）。
 */
enum class NavTab {
  Home,
  Favorites,
  History,
  Local,
  Network,
  ;

  companion object {
    /** 「全部可见」时写入默认值的形态。 */
    val allNames: Set<String> = entries.map { it.name }.toSet()
  }
}

/** 把存储里的名字集合还原成「按枚举顺序排好、且只保留已知项」的页签列表。 */
fun Set<String>.toNavTabs(): List<NavTab> {
  if (isEmpty()) return emptyList()
  return NavTab.entries.filter { it.name in this }
}

/**
 * 设置页写回时用：[tabs] 原样转成名字集合（保持全集语义，不依赖顺序）。
 *
 * 用户可能一个都不勾 —— 这时集合是空的，由 [AppearancePreferences.nanoBarVisibleTabs]
 * 的消费方（[visibleNavTabs]）兜底成「只显示首页」，而不是清空导航栏。
 */
fun List<NavTab>.toNavTabNames(): Set<String> = mapTo(LinkedHashSet()) { it.name }

/**
 * 导航栏配置的**唯一派生口径**：两套界面（Classic 的 `MainScreen`、Cine 的 `CineRoot`）
 * 都只读这个函数，不要各自再写一遍过滤/回退逻辑。
 *
 * 回退规则（按顺序）：
 * 1. 勾选的页签按 [NavTab] 枚举顺序排列（用户勾选次序不影响导航栏顺序）；
 * 2. 一个都没勾 ⇒ 只剩「首页」。**不能真的一个都不显示** —— 那样用户彻底没有切页入口；
 * 3. 默认页签若不在可见集合里 ⇒ 回落到「可见列表的第一个」，
 *    而不是强行把默认页签塞进导航栏（用户明确关掉了它）。
 *
 * 「可见数 = 1 时还画不画导航栏」不在这里决定：那是**外观**决策（见调用方），
 * 数据层只保证 `visible` 永不为空。
 */
data class NavTabConfig(
  val visible: List<NavTab>,
  val default: NavTab,
) {
  /** 只剩一个入口时，导航栏没有存在意义（点了也不换页），由调用方隐藏。 */
  val showBar: Boolean get() = visible.size >= 2
}

/** 读取并规整导航栏配置（存储值 → 可直接渲染的 [NavTabConfig]）。 */
fun AppearancePreferences.navTabConfig(): NavTabConfig =
  resolveNavTabConfig(nanoBarVisibleTabs.get(), nanoBarDefaultTab.get())

/** 把（存储中的原始值）规整成可直接渲染的配置。 */
fun resolveNavTabConfig(
  visibleNames: Set<String>,
  defaultTab: NavTab,
): NavTabConfig {
  val visible = visibleNames.toNavTabs().ifEmpty { listOf(NavTab.Home) }
  val effectiveDefault = if (defaultTab in visible) defaultTab else visible.first()
  return NavTabConfig(visible = visible, default = effectiveDefault)
}

@Composable
fun MultiChoiceSegmentedButton(
  choices: ImmutableList<String>,
  selectedIndices: ImmutableList<Int>,
  onClick: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  MultiChoiceSegmentedButtonRow(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(MaterialTheme.spacing.medium),
  ) {
    choices.forEachIndexed { index, choice ->
      SegmentedButton(
        checked = selectedIndices.contains(index),
        onCheckedChange = { onClick(index) },
        shape = SegmentedButtonDefaults.itemShape(index = index, count = choices.size),
      ) {
        Text(text = choice)
      }
    }
  }
}
