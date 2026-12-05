package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Segment
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.AppearancePreferences
import app.marlboroadvance.mpvex.preferences.BrowserPreferences
import app.marlboroadvance.mpvex.preferences.GesturePreferences
import app.marlboroadvance.mpvex.preferences.MultiChoiceSegmentedButton
import app.marlboroadvance.mpvex.preferences.NavTab
import app.marlboroadvance.mpvex.preferences.toNavTabs
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.ui.cine.UiStyle
import app.marlboroadvance.mpvex.ui.preferences.components.ThemePicker
import app.marlboroadvance.mpvex.ui.theme.DarkMode
import app.marlboroadvance.mpvex.ui.theme.spacing
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.Serializable
import me.zhanghai.compose.preference.ListPreference
import me.zhanghai.compose.preference.Preference
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import me.zhanghai.compose.preference.SliderPreference
import me.zhanghai.compose.preference.SwitchPreference
import org.koin.compose.koinInject
import kotlin.math.roundToInt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Serializable
object AppearancePreferencesScreen : Screen {
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val preferences = koinInject<AppearancePreferences>()
        val browserPreferences = koinInject<BrowserPreferences>()
        val gesturePreferences = koinInject<GesturePreferences>()
        val backstack = LocalBackStack.current
        val systemDarkTheme = isSystemInDarkTheme()

        val darkMode by preferences.darkMode.collectAsState()
        val appTheme by preferences.appTheme.collectAsState()

        // Determine if we're in dark mode for theme preview
        val isDarkMode = when (darkMode) {
            DarkMode.Dark -> true
            DarkMode.Light -> false
            DarkMode.System -> systemDarkTheme
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.pref_appearance_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = backstack::removeLastOrNull) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    },
                )
            },
        ) { padding ->
            ProvidePreferenceLocals {
                val listState = rememberLazyListState()
                SettingsSpotlightReveal(listState, AppearancePreferencesScreen)
                LazyColumn(
                  state = listState,
                    modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    item {
                        PreferenceSectionHeader(title = stringResource(id = R.string.pref_appearance_category_theme))
                    }

                    item {
                        PreferenceCard {
                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                // Dark mode selector
                                MultiChoiceSegmentedButton(
                                    choices = DarkMode.entries.map { stringResource(it.titleRes) }.toImmutableList(),
                                    selectedIndices = persistentListOf(DarkMode.entries.indexOf(darkMode)),
                                    onClick = { preferences.darkMode.set(DarkMode.entries[it]) },
                                )
                            }

                            PreferenceDivider()

                            // AMOLED mode state - need it before theme picker
                            val amoledMode by preferences.amoledMode.collectAsState()

                            // Theme picker - Aniyomi style
                            ThemePicker(
                                currentTheme = appTheme,
                                isDarkMode = isDarkMode,
                                onThemeSelected = { preferences.appTheme.set(it) },
                                modifier = Modifier.padding(vertical = 8.dp),
                            )

                            PreferenceDivider()

                            // AMOLED mode toggle
                            SwitchPreference(
                                icon = {
                                  Icon(
                                    Icons.Outlined.DarkMode,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                  )
                                },
                                value = amoledMode,
                                onValueChange = { newValue ->
                                    preferences.amoledMode.set(newValue)
                                },
                                modifier = Modifier.settingsAnchor(R.string.pref_appearance_amoled_mode_title),
                                title = { Text(text = stringResource(id = R.string.pref_appearance_amoled_mode_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                summary = {
                                    Text(
                                        text = stringResource(id = R.string.pref_appearance_amoled_mode_summary),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                },
                                enabled = darkMode != DarkMode.Light
                            )
                        }
                    }

                    item {
                        PreferenceSectionHeader(title = stringResource(id = R.string.pref_appearance_category_ui_style))
                    }

                    item {
                        PreferenceCard {
                            val uiStyle by preferences.uiStyle.collectAsState()
                            MultiChoiceSegmentedButton(
                                choices = persistentListOf(
                                    stringResource(id = R.string.pref_appearance_ui_style_classic),
                                    stringResource(id = R.string.pref_appearance_ui_style_cine),
                                ),
                                selectedIndices = persistentListOf(UiStyle.entries.indexOf(uiStyle)),
                                onClick = { preferences.uiStyle.set(UiStyle.entries[it]) },
                            )
                            // 说明放在选择器下面而不是标题里：换风格是个「有代价」的开关
                            // （首页换了、其余页暂时还是老样式），得让用户切之前就知道
                            Text(
                                text = stringResource(id = R.string.pref_appearance_ui_style_summary),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.padding(
                                    start = MaterialTheme.spacing.medium,
                                    end = MaterialTheme.spacing.medium,
                                    bottom = MaterialTheme.spacing.medium,
                                ),
                            )

                            PreferenceDivider()

                            // 只留图标的导航栏：图标本身够辨识，文字在窄屏上反而挤。
                            // 两套界面都要认这个开关（Classic 的 NavigationBar / Cine 的 Dock 与 Rail）。
                            val hideNavLabels by preferences.hideNavigationBarLabels.collectAsState()
                            SwitchPreference(
                                icon = {
                                    Icon(
                                        Icons.Outlined.Subtitles,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                },
                                value = hideNavLabels,
                                onValueChange = { preferences.hideNavigationBarLabels.set(it) },
                                modifier = Modifier.settingsAnchor(R.string.pref_appearance_hide_nav_labels_title),
                                title = {
                                    Text(
                                        stringResource(R.string.pref_appearance_hide_nav_labels_title),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                summary = {
                                    Text(
                                        stringResource(R.string.pref_appearance_hide_nav_labels_summary),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                },
                            )

                            PreferenceDivider()

                            // ── 底部导航的页签配置 ──
                            // 两块：① 哪些页签出现（逐行开关）；② 启动落在哪一页（单选列表）。
                            // 用「逐行 SwitchPreference」而不是一个多选弹窗：页签只有五项，
                            // 全摊开比「点开弹窗勾选再确定」少两次点击，也能直接看到当前状态。
                            NavTabsSection(preferences)
                        }
                    }

                    item {
                        PreferenceSectionHeader(title = stringResource(id = R.string.pref_appearance_category_file_browser))
                    }

                    item {
                        PreferenceCard {
                            val unlimitedNameLines by preferences.unlimitedNameLines.collectAsState()
                            SwitchPreference(
                                icon = {
                                  Icon(
                                    Icons.Outlined.Title,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                  )
                                },
                                value = unlimitedNameLines,
                                onValueChange = { preferences.unlimitedNameLines.set(it) },
                                modifier = Modifier.settingsAnchor(R.string.pref_appearance_unlimited_name_lines_title),
                                title = {
                                    Text(
                                        text = stringResource(id = R.string.pref_appearance_unlimited_name_lines_title),
                                    )
                                },
                                summary = {
                                    Text(
                                        text = stringResource(id = R.string.pref_appearance_unlimited_name_lines_summary),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                            )

                            PreferenceDivider()

                            val showUnplayedOldVideoLabel by preferences.showUnplayedOldVideoLabel.collectAsState()
                            SwitchPreference(
                                icon = {
                                  Icon(
                                    Icons.Outlined.Label,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                  )
                                },
                                value = showUnplayedOldVideoLabel,
                                onValueChange = { preferences.showUnplayedOldVideoLabel.set(it) },
                                modifier = Modifier.settingsAnchor(R.string.pref_appearance_show_unplayed_old_video_label_title),
                                title = {
                                    Text(
                                        text = stringResource(id = R.string.pref_appearance_show_unplayed_old_video_label_title),
                                    )
                                },
                                summary = {
                                    Text(
                                        text = stringResource(id = R.string.pref_appearance_show_unplayed_old_video_label_summary),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                            )

                            PreferenceDivider()

                            val unplayedOldVideoDays by preferences.unplayedOldVideoDays.collectAsState()
                            SliderPreference(
                                icon = {
                                  Icon(
                                    Icons.Outlined.CalendarToday,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                  )
                                },
                                value = unplayedOldVideoDays.toFloat(),
                                onValueChange = { preferences.unplayedOldVideoDays.set(it.roundToInt()) },
                                modifier = Modifier.settingsAnchor(R.string.pref_appearance_unplayed_old_video_days_title),
                                title = { Text(text = stringResource(id = R.string.pref_appearance_unplayed_old_video_days_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                valueRange = 1f..30f,
                                summary = {
                                    Text(
                                        text = stringResource(
                                            id = R.string.pref_appearance_unplayed_old_video_days_summary,
                                            unplayedOldVideoDays,
                                        ),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                },
                                onSliderValueChange = { preferences.unplayedOldVideoDays.set(it.roundToInt()) },
                                sliderValue = unplayedOldVideoDays.toFloat(),
                                enabled = showUnplayedOldVideoLabel
                            )

                            PreferenceDivider()

                            val autoScrollToLastPlayed by browserPreferences.autoScrollToLastPlayed.collectAsState()
                            SwitchPreference(
                                icon = {
                                  Icon(
                                    Icons.Outlined.SwapVert,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                  )
                                },
                                value = autoScrollToLastPlayed,
                                onValueChange = { browserPreferences.autoScrollToLastPlayed.set(it) },
                                modifier = Modifier.settingsAnchor(R.string.pref_appearance_auto_scroll_title),
                                title = {
                                    Text(text = stringResource(R.string.pref_appearance_auto_scroll_title))
                                },
                                summary = {
                                    Text(
                                        text = stringResource(R.string.pref_appearance_auto_scroll_summary),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                            )

                            PreferenceDivider()

                            // 侧边滚动条：网络浏览 / Emby 媒体库等长列表右侧那根可拖动的滚动条。
                            // **全局开关** —— 消费入口统一在 ui/utils/SideScrollbar.kt 的两个外壳里
                            // （LazyGridSideScrollbar / LazyListSideScrollbar），所有长列表套同一个壳
                            // 即自动遵循本设置；新增长列表不要绕过壳直接调滚动条库。
                            val sideScrollbar by browserPreferences.sideScrollbarEnabled.collectAsState()
                            SwitchPreference(
                                icon = {
                                  Icon(
                                    Icons.Outlined.Segment,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                  )
                                },
                                value = sideScrollbar,
                                onValueChange = { browserPreferences.sideScrollbarEnabled.set(it) },
                                modifier = Modifier.settingsAnchor(R.string.pref_appearance_side_scrollbar_title),
                                title = {
                                    Text(
                                        text = stringResource(id = R.string.pref_appearance_side_scrollbar_title),
                                    )
                                },
                                summary = {
                                    Text(
                                        text = stringResource(
                                            id = if (sideScrollbar) {
                                                R.string.pref_appearance_side_scrollbar_summary_on
                                            } else {
                                                R.string.pref_appearance_side_scrollbar_summary_off
                                            },
                                        ),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                },
                            )

                            PreferenceDivider()

                            val watchedThreshold by browserPreferences.watchedThreshold.collectAsState()
                            SliderPreference(
                                icon = {
                                  Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                  )
                                },
                                value = watchedThreshold.toFloat(),
                                onValueChange = { browserPreferences.watchedThreshold.set(it.roundToInt()) },
                                sliderValue = watchedThreshold.toFloat(),
                                onSliderValueChange = { browserPreferences.watchedThreshold.set(it.roundToInt()) },
                                modifier = Modifier.settingsAnchor(R.string.pref_appearance_watched_threshold_title),
                                title = { Text(text = stringResource(id = R.string.pref_appearance_watched_threshold_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                valueRange = 50f..100f,
                                valueSteps = 9,
                                summary = {
                                    Text(
                                        text = stringResource(
                                            id = R.string.pref_appearance_watched_threshold_summary,
                                            watchedThreshold,
                                        ),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                },
                            )

                            PreferenceDivider()

                            val tapThumbnailToSelect by gesturePreferences.tapThumbnailToSelect.collectAsState()
                            SwitchPreference(
                                icon = {
                                  Icon(
                                    Icons.Outlined.TouchApp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                  )
                                },
                                value = tapThumbnailToSelect,
                                onValueChange = { gesturePreferences.tapThumbnailToSelect.set(it) },
                                modifier = Modifier.settingsAnchor(R.string.pref_gesture_tap_thumbnail_to_select_title),
                                title = {
                                    Text(
                                        text = stringResource(id = R.string.pref_gesture_tap_thumbnail_to_select_title),
                                    )
                                },
                                summary = {
                                    Text(
                                        text = stringResource(id = R.string.pref_gesture_tap_thumbnail_to_select_summary),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                            )
                        }
                    }

                    // 外观深度定制（桌面图标 / 加载动画）—— 从设置主页「界面与外观」挪进来（用户要求）：
                    // 都在外观页里改，不用回主页绕一圈。单独一卡，不并进上面两个分类 ——
                    // 这一页全都会**立刻看到画面变化**，混在长列表里对不上「改了什么」。
                    item {
                        PreferenceCard {
                            Preference(
                                modifier = Modifier.settingsAnchor(R.string.appearance_deep_title),
                                title = { Text(text = stringResource(id = R.string.appearance_deep_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                summary = {
                                    Text(
                                        text = stringResource(id = R.string.appearance_icon_title) + " · " +
                                            stringResource(id = R.string.appearance_loading_anim_title),
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                },
                                icon = {
                                    Icon(
                                        Icons.Outlined.AutoAwesomeMotion,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                },
                                onClick = { backstack.add(AppearanceDeepCustomScreen) },
                            )
                        }
                    }

                }
            }
        }
    }
}

/**
 * 底部导航的页签配置（外观 → 界面 卡片的下半部分）。
 *
 * 两块内容：
 * 1. **显示哪些页签**：五个逐行开关。最后一项**不允许关闭** —— 全部关掉用户就彻底
 *    失去切页入口，只能清数据才能救回来；「至少留一个」这条约束在 UI 层拦截比在
 *    数据层兜底好得多（用户能看到原因，而不是关完发现导航栏还赖着一个）。
 * 2. **默认页签**：单选列表。被隐藏的页签仍然可选作默认页 —— 它仍然是可以进入的
 *    页面（只是不在导航栏上），切过去后按返回回默认页，语义自洽。
 *
 * @param preferences 由调用方注入，避免本函数再 `koinInject` 一遍（同一个卡片内两套实例没意义）。
 */
@Composable
private fun NavTabsSection(preferences: AppearancePreferences) {
    val visibleNames by preferences.nanoBarVisibleTabs.collectAsState()
    val defaultTab by preferences.nanoBarDefaultTab.collectAsState()

    // 存储里是 Set<String>；勾选状态一律按「名字是否在集合里」算，
    // 这样即使存储里混进了未知名字（降级安装 / 手改备份），也不影响这五个开关。
    fun isChecked(tab: NavTab) = tab.name in visibleNames

    fun setChecked(tab: NavTab, checked: Boolean) {
        val next = if (checked) {
            visibleNames + tab.name
        } else {
            // 至少保留一个：剩下的集合为空时直接忽略这次「关闭」
            val remaining = visibleNames - tab.name
            if (remaining.isEmpty()) return
            remaining
        }
        preferences.nanoBarVisibleTabs.set(next)
        // 关掉的正好是默认页签：把默认页挪到剩下的第一个，避免出现
        // 「默认页不在导航栏上」这种需要用户自己理解的回退。
        if (!checked && defaultTab == tab) {
            next.toNavTabs().firstOrNull()?.let { preferences.nanoBarDefaultTab.set(it) }
        }
    }

    PreferenceSectionHeader(title = stringResource(id = R.string.pref_appearance_nav_tabs_title))

    NavTab.entries.forEachIndexed { index, tab ->
        if (index > 0) PreferenceDivider()
        SwitchPreference(
            icon = {
                Icon(
                    Icons.Outlined.Segment,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            value = isChecked(tab),
            // 只剩它一个时开关置灰：点了也不会发生任何事（见 setChecked 的 early return），
            // 与其「点了没反应」不如直接告诉用户「这是最后一个，不能关」。
            enabled = !(isChecked(tab) && visibleNames.size == 1),
            onValueChange = { setChecked(tab, it) },
            modifier = if (index == 0) {
                Modifier.settingsAnchor(R.string.pref_appearance_nav_tabs_title)
            } else {
                Modifier
            },
            title = {
                Text(
                    text = stringResource(navTabLabelRes(tab)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            summary = if (index == 0) {
                {
                    Text(
                        text = stringResource(id = R.string.pref_appearance_nav_tabs_summary),
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            } else {
                null
            },
        )
    }

    PreferenceDivider()

    // 默认页签：单选。ListPreference 的 values 传索引（Int），onValueChange 再把索引换回枚举。
    // 不用「页签名」当 value：名字是给存储看的稳定标识，直接暴露在 UI 层的选择值上，
    // 日后改名就会连 UI 逻辑一起牵动。
    ListPreference(
        icon = {
            Icon(
                Icons.Outlined.TouchApp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        modifier = Modifier.settingsAnchor(R.string.pref_appearance_nav_default_tab_title),
        title = { Text(stringResource(R.string.pref_appearance_nav_default_tab_title)) },
        summary = {
            Text(
                text = stringResource(navTabLabelRes(defaultTab)),
                color = MaterialTheme.colorScheme.outline,
            )
        },
        values = NavTab.entries.indices.toList(),
        valueToText = { AnnotatedString(stringResource(navTabLabelRes(NavTab.entries[it]))) },
        value = defaultTab.ordinal,
        onValueChange = { preferences.nanoBarDefaultTab.set(NavTab.entries[it]) },
    )
}

/** 页签的显示名。两套界面共用同一组字符串（`cine_nav_*`），保证导航栏读起来一致。 */
private fun navTabLabelRes(tab: NavTab): Int = when (tab) {
    NavTab.Home -> R.string.cine_nav_home
    NavTab.Favorites -> R.string.cine_nav_favorites
    NavTab.History -> R.string.cine_nav_history
    NavTab.Local -> R.string.cine_nav_local
    NavTab.Network -> R.string.cine_nav_network
}
