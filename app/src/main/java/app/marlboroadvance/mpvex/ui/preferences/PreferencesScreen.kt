package app.marlboroadvance.mpvex.ui.preferences

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ViewQuilt
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Audiotrack
// ⚠️ material icons 的 `Icons.Outlined.X` 是**顶层扩展属性**，不是成员 ——
// 每个用到的图标都必须单独 `import androidx.compose.material.icons.outlined.X`，
// 漏了就是「Unresolved reference 'X'」（图标在库里明明存在）。
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Grid3x3
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewComfy
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.domain.emby.EmbyRepository
import app.marlboroadvance.mpvex.domain.emby.MediaSourcePreference
import app.marlboroadvance.mpvex.domain.emby.VersionQueueOrder
import app.marlboroadvance.mpvex.preferences.AppLockMethod
import app.marlboroadvance.mpvex.preferences.AppLockPreferences
import app.marlboroadvance.mpvex.preferences.BrowserPreferences
import app.marlboroadvance.mpvex.preferences.DanmakuPreferences
import app.marlboroadvance.mpvex.preferences.FolderCoverRefreshPolicy
import app.marlboroadvance.mpvex.preferences.GridTitleLines
import app.marlboroadvance.mpvex.preferences.PhotoSlideshowInterval
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.preferences.PrivacyPreferences
import app.marlboroadvance.mpvex.privacy.AppBackgroundBlurController
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.presentation.components.ConfirmDialog
import app.marlboroadvance.mpvex.ui.browser.emby.discover.SimilarAlgorithm
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyGachaStyle
import app.marlboroadvance.mpvex.ui.browser.emby.components.EmbyImageLoader
import app.marlboroadvance.mpvex.ui.browser.emby.photo.EmbyPhotoSaver
import app.marlboroadvance.mpvex.ui.browser.dialogs.FolderPickerDialog
import app.marlboroadvance.mpvex.ui.lock.AppLockHitMoleConfirmDialog
import app.marlboroadvance.mpvex.ui.lock.AppLockHitMoleDisableDialog
import app.marlboroadvance.mpvex.ui.lock.AppLockManageDialog
import app.marlboroadvance.mpvex.ui.lock.PatternChangeDialog
import app.marlboroadvance.mpvex.ui.lock.PatternSetupDialog
import app.marlboroadvance.mpvex.ui.lock.PatternVerifyDialog
import app.marlboroadvance.mpvex.ui.lock.PinChangeDialog
import app.marlboroadvance.mpvex.ui.lock.PinSetupDialog
import app.marlboroadvance.mpvex.ui.lock.PinVerifyDialog
import app.marlboroadvance.mpvex.ui.lock.UnlockMethodDialog
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import app.marlboroadvance.mpvex.utils.media.OpenDocumentTreeContract
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import me.zhanghai.compose.preference.ListPreference
import me.zhanghai.compose.preference.Preference
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import me.zhanghai.compose.preference.SliderPreference
import me.zhanghai.compose.preference.SwitchPreference
import org.koin.compose.koinInject
import kotlin.math.roundToInt

@Serializable
object PreferencesScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    Scaffold(
      topBar = {
        TopAppBar(
          title = { 
            Text(
              text = stringResource(R.string.pref_preferences),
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
        SettingsSpotlightReveal(listState, PreferencesScreen)
        LazyColumn(
          state = listState,
          modifier =
            Modifier
              .fillMaxSize()
              .padding(padding),
        ) {
          // Search bar - full width, prominent placement
          item {
            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clickable { backstack.add(SettingsSearchScreen) },
              shape = RoundedCornerShape(28.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              tonalElevation = 2.dp,
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Outlined.Search,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.outline,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                  text = stringResource(R.string.settings_search_hint),
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.outline,
                )
              }
            }
          }
          
          // UI & Appearance Section
          item {
            PreferenceSectionHeader(title = "外观")
          }
          
          item {
            PreferenceCard {
              SettingsDestinationRow(SettingsRegistry.appearance) { backstack.add(it) }
            }
          }
          
          // Playback & Controls Section
          item {
            PreferenceSectionHeader(title = "播放与控件")
          }
          
          item {
            PreferenceCard {
              SettingsDestinationRow(SettingsRegistry.player) { backstack.add(it) }

              PreferenceDivider()

              SettingsDestinationRow(SettingsRegistry.layout) { backstack.add(it) }

              PreferenceDivider()

              // 视界流（竖屏连播）工具栏：位置与透明度都是独立的一套，
              // 与主播放器的横屏控件布局无关，所以单开一页。
              SettingsDestinationRow(SettingsRegistry.feedToolbar) { backstack.add(it) }

              PreferenceDivider()

              SettingsDestinationRow(SettingsRegistry.gesture) { backstack.add(it) }

              PreferenceDivider()

              // 弹幕独立设置页（开关 / 弹幕源 / 凭证 / 自动匹配）。
              // ⚠️ 原来这个入口挂在外观定制页里，但弹幕跟外观无关，所以单独拆了一页。
              //    它默认是关的，所以摘要里直接带开关状态：不显示状态的话，
              //    用户永远不知道有这东西、更不知道去哪开。
              val danmakuPrefs = koinInject<DanmakuPreferences>()
              val danmakuEnabled by danmakuPrefs.enabled.collectAsState()
              Preference(
                modifier = Modifier.settingsAnchor(R.string.danmaku_title),
                title = { Text(text = stringResource(id = R.string.danmaku_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = stringResource(id = R.string.danmaku_settings_summary) +
                      if (danmakuEnabled) "（已开启）" else "（未开启）",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
                icon = {
                  Icon(
                    Icons.Outlined.ChatBubbleOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                onClick = { backstack.add(DanmakuSettingsScreen) },
              )

              PreferenceDivider()

              // GSY 播放器是**独立的一套播放页**（内核 / 渲染 / 手势都跟 mpv 不共用），
              // 所以它的配置单开一页：这一页改什么都不影响 mpv，反之亦然。
              SettingsDestinationRow(SettingsRegistry.gsy) { backstack.add(it) }

              PreferenceDivider()

              // 三内核总入口：MPV / GSY / VLC 各自的设置页从同一处切换。
              SettingsDestinationRow(SettingsRegistry.playerEngine) { backstack.add(it) }

              PreferenceDivider()

              // 「标记为不喜欢」的三个开关 + 管理页入口。
              // 播放器按钮那个开关与 mpv 的布局编辑器是**双向同步**的
              // （关开关会清掉控件簇里的按钮、开开关会加回原簇），
              // 细节见 DislikeLayoutSync。
              SettingsDestinationRow(SettingsRegistry.dislike) { backstack.add(it) }
            }
          }
          
          // File Management Section
          item {
            PreferenceSectionHeader(title = "本地媒体库")
          }
          
          item {
            PreferenceCard {
              SettingsDestinationRow(SettingsRegistry.folders) { backstack.add(it) }
            }
          }
          
          // Media Settings Section
          item {
            PreferenceSectionHeader(title = "媒体渲染（解码 / 字幕 / 音频）")
          }
          
          item {
            PreferenceCard {
              SettingsDestinationRow(SettingsRegistry.decoder) { backstack.add(it) }

              PreferenceDivider()

              SettingsDestinationRow(SettingsRegistry.subtitles) { backstack.add(it) }

              PreferenceDivider()

              SettingsDestinationRow(SettingsRegistry.subtitleLab) { backstack.add(it) }

              PreferenceDivider()

              SettingsDestinationRow(SettingsRegistry.audio) { backstack.add(it) }
            }
          }
          
          // ── Emby 媒体库与元数据 ────────────────────────────────────
          item {
            PreferenceSectionHeader(title = "Emby 媒体库与元数据")
          }

          item {
            PreferenceCard {
              // 预测性懒加载（所有分页列表通用）：开 = 距末尾约一屏就提前拉下一页，
              // 快速fling 也来得及；关 = 贴近末尾才拉（老行为，最省请求）。
              val browserPreferences = koinInject<BrowserPreferences>()
              val predictivePreload by browserPreferences.embyPredictivePreload.collectAsState()
              val oneTapScrapeConfirm by browserPreferences.embyOneTapScrapeConfirm.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = predictivePreload,
                onValueChange = { browserPreferences.embyPredictivePreload.set(it) },
                modifier = Modifier.settingsAnchor("预测性懒加载"),
                title = { Text(text = "预测性懒加载", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "滑到距列表末尾约一屏时就提前加载下一页；关闭后贴近末尾才加载",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // ── 聚合库（配置入口）────────────────────────────────────
              // 把多个同类型媒体库合并成一个本地视图。新建 / 编辑 / 删除都在独立页，
              // 这里只做入口 —— 与播放列表、合集同一套分工：设置里给门，内容在专门页面管。
              // 多服务器 / 多用户：管理页按「当前服务器」分桶，标题下会显示在管哪台。
              SettingsDestinationRow(SettingsRegistry.aggregate) { backstack.add(it) }

              PreferenceDivider()

              // 演职员合并：同一个演员因为名字写法不同会裂成多条 Person（作品页缺片、演职员表重复）。
              // 这是唯一会写服务器元数据的工具，单独一个页面承载，这里只放入口。
              SettingsDestinationRow(SettingsRegistry.personMerge) { backstack.add(it) }

              PreferenceDivider()

              SettingsDestinationRow(SettingsRegistry.smartMerge) { backstack.add(it) }

              PreferenceDivider()

              // 未刮削媒体扫描：按库找出缺元数据的条目，勾选后按手动刮削口径批量写入。
              SettingsDestinationRow(SettingsRegistry.unscrapedScan) { backstack.add(it) }

              PreferenceDivider()

              // 一键刮削的确认框：默认开（会覆盖现有元数据）。整理番号库时是连着点几十次的，
              // 每次都确认等于把「一键」省下的步骤又还回去 —— 给开关，不替用户决定。
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = oneTapScrapeConfirm,
                onValueChange = { browserPreferences.embyOneTapScrapeConfirm.set(it) },
                modifier = Modifier.settingsAnchor("一键刮削前确认"),
                title = { Text(text = "一键刮削前确认", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "关闭后点「一键刮削」直接写入，不再弹确认框",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }

          // ── Emby 推荐与首页 ────────────────────────────────────────
          item {
            PreferenceSectionHeader(title = "Emby 推荐与首页")
          }

          item {
            val browserPreferences = koinInject<BrowserPreferences>()
            val showRecommendations by browserPreferences.embyShowRecommendations.collectAsState()
            val randomGenreRecommend by browserPreferences.embyRandomGenreRecommend.collectAsState()
            val homeShowMix by browserPreferences.embyHomeShowMix.collectAsState()
            val mixColumns by browserPreferences.embyMixGridColumns.collectAsState()
            PreferenceCard {
              // 详情页推荐总开关：关闭后「推荐」与「同类型推荐」在详情页整块不显示
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.ThumbUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showRecommendations,
                onValueChange = { browserPreferences.embyShowRecommendations.set(it) },
                modifier = Modifier.settingsAnchor("详情页推荐"),
                title = { Text(text = "详情页推荐", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "详情页显示「推荐」与「同类型推荐」；关闭后详情页不再展示推荐内容",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 详情页「同类型」随机选取类型：一部片常属多个类型，随机后每次打开题材不同
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Shuffle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = randomGenreRecommend,
                onValueChange = { browserPreferences.embyRandomGenreRecommend.set(it) },
                modifier = Modifier.settingsAnchor("同类型推荐随机选取类型"),
                title = { Text(text = "同类型推荐随机选取类型", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "详情页「同类型」每次从本片所属的多个类型里随机挑一个；关闭则固定用第一个类型",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 「猜你喜欢 / 即混」的算法选择（清单 #14）。
              // 用两个 FilterChip 而不是 ListPreference：只有两个选项，
              // 横向两个 chip 一眼就能看完，点错了立刻能看出来；
              // ListPreference 要点开弹窗才知道当前选的是哪个。
              val similarAlgorithm by browserPreferences.embySimilarAlgorithm.collectAsState()
              val excludePlayed by browserPreferences.embySimilarExcludePlayed.collectAsState()
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                  )
                  Spacer(Modifier.width(12.dp))
                  Text(text = "推荐算法", style = MaterialTheme.typography.bodyLarge)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  SimilarAlgorithm.entries.forEach { option ->
                    FilterChip(
                      selected = similarAlgorithm == option,
                      onClick = { browserPreferences.embySimilarAlgorithm.set(option) },
                      label = {
                        Text(
                          when (option) {
                            SimilarAlgorithm.EMBY -> "服务端"
                            SimilarAlgorithm.LOCAL -> "本地"
                          },
                        )
                      },
                    )
                  }
                }
                Text(
                  text = when (similarAlgorithm) {
                    SimilarAlgorithm.EMBY ->
                      "调用 Emby 自带的推荐算法，结果更准；但需要服务端支持且元数据已刮削，" +
                        "否则该服务器可能返回空"
                    SimilarAlgorithm.LOCAL ->
                      "由本机按类型 / 年代 / 评分 / 阵容打分排序；不依赖服务端，"+
                        "媒体库存在内容即可返回结果"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.outline,
                )
              }

              PreferenceDivider()

              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Block,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = excludePlayed,
                onValueChange = { browserPreferences.embySimilarExcludePlayed.set(it) },
                modifier = Modifier.settingsAnchor("推荐时排除已看过"),
                title = { Text(text = "推荐时排除已看过", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "关闭后看过的片子也会出现在推荐与连播列表里（适合重刷老片）",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 首页「随便看看」（即混的一批）总开关。
              // 关掉后首页不再发那一次推荐请求，也不占首页一整行的位置。
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Dashboard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = homeShowMix,
                onValueChange = { browserPreferences.embyHomeShowMix.set(it) },
                modifier = Modifier.settingsAnchor("首页「随便看看」"),
                title = { Text(text = "首页「随便看看」", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "在首页「最新加入」下面显示一批可连播的推荐；关闭后首页不再请求这批内容",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 即混网格的列数单独给一项，不复用媒体库的列数。
              // 两者默认值一样，但改动的动机不同：媒体库列数是「屏幕宽窄」问题，
              // 即混列数是「一批推荐想看几列」问题。共用一个键会导致想调一边时另一边跟着变。
              SliderPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Grid3x3,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = mixColumns.toFloat(),
                onValueChange = { browserPreferences.embyMixGridColumns.set(it.roundToInt()) },
                sliderValue = mixColumns.toFloat(),
                onSliderValueChange = { browserPreferences.embyMixGridColumns.set(it.roundToInt()) },
                // 标题与说明里用的一律是**界面上真实出现的字**。
                // 「连播列表」是「猜你喜欢」页里那个区块的标题（见EmbyDiscoverScreen），
                // 别写成「即混」—— 那是 Emby 的 InstantMix 接口名，
                // 玩家在界面上搜不到这个词，只会觉得说的是别的地方。
                modifier = Modifier.settingsAnchor("连播列表每行数量"),
                title = { Text(text = "连播列表每行数量", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                valueRange = 2f..6f,
                valueSteps = 3,
                summary = {
                  Text(
                    text = "「猜你喜欢」页「连播列表」每行海报数，当前 $mixColumns 个。" +
                      "数值越小海报越大，不影响媒体库每行个数",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 首页「媒体库」区块标题右侧那个「随机」的参与名单。
              // 与上面几项同属「首页怎么摆」这一组，所以放在这里而不是卡片外观。
              RandomLibraryPreference(browserPreferences)
            }
          }

          // ── Emby 播放与数据同步 ────────────────────────────────────
          item {
            PreferenceSectionHeader(title = "Emby 播放与数据同步")
          }

          item {
            val browserPreferences = koinInject<BrowserPreferences>()
            val settingsContext = LocalContext.current
            val resolveDirectLink by browserPreferences.embyResolveDirectLink.collectAsState()
            val strmDirectPlay by browserPreferences.embyStrmDirectPlay.collectAsState()
            val clearProgressOnDownload by browserPreferences.embyClearProgressOnDownload.collectAsState()
            PreferenceCard {
              // ── 以下两项原在「Emby 服务器维护」页，现移到这里 ──────────
              // 移过来的理由：这两项**与具体哪台服务器无关**，是全局播放偏好。
              // 放在维护页里自相矛盾 —— 那页是加删服务器 / 查连接状态的地方，
              // 用户要在那里找一个「跟哪台服务器都无关」的开关。
              // 放在本分区是因为存根同源：都是 BrowserPreferences 里的 Emby 偏好。
              // ⚠️ 偏好键**不能改**，改了等于重置所有用户已有的选择。
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = resolveDirectLink,
                onValueChange = { browserPreferences.embyResolveDirectLink.set(it) },
                modifier = Modifier.settingsAnchor("预解析直链（302）"),
                title = { Text(text = "预解析直链（302）", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "播放前取出跳转后的真实地址。适用于网盘 / STRM 等带 302 跳转、" +
                      "直链有有效期的源；解析失败自动回退，不影响正常播放。",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 「STRM 直链播放」：只对 .strm 条目生效，拿到 strm 文件里的远端地址就直接播，
              // 不再经 /Videos/{id}/stream 中转。默认关 —— 部分服务器 / 兼容层不按这个口径
              // 返回地址，直连会失败；解析不到会自动回退，所以开着也不会比原来更差。
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = strmDirectPlay,
                onValueChange = { browserPreferences.embyStrmDirectPlay.set(it) },
                modifier = Modifier.settingsAnchor("STRM 直链播放"),
                title = { Text(text = "STRM 直链播放", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "仅对 .strm 条目生效：优先播放 strm 文件里的远端直链，" +
                      "不再经服务器中转。部分服务器不兼容可能导致无法播放，" +
                      "仅在明确需要时开启；拿不到直链会自动回退。",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 播放异常时的「一键恢复」：有些用户会同时开 302 预解析与 STRM 直链，
              // 内网 / 失效的直链会让两个开关看起来都“关不掉”。这一项直接把两者写回 false。
              Preference(
                icon = {
                  Icon(
                    Icons.Outlined.Restore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                modifier = Modifier.settingsAnchor("关闭所有直链优化"),
                title = { Text(text = "关闭所有直链优化", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "一键关闭「STRM 直链播放」和「预解析直链（302）」，恢复服务器默认播放。" +
                      "直链导致无法播放时用这一项。",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
                onClick = {
                  browserPreferences.embyStrmDirectPlay.set(false)
                  browserPreferences.embyResolveDirectLink.set(false)
                  Toast.makeText(
                    settingsContext,
                    "已关闭所有直链优化",
                    Toast.LENGTH_SHORT,
                  ).show()
                },
              )

              PreferenceDivider()

              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = clearProgressOnDownload,
                onValueChange = { browserPreferences.embyClearProgressOnDownload.set(it) },
                modifier = Modifier.settingsAnchor("下载后清除播放进度"),
                title = { Text(text = "下载后清除播放进度", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "下载完一条就把服务器上这条的续播位置清零，「继续观看」不再挂着它。" +
                      "只清进度，不动「已看」标记。",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // ── 多版本优先选择 ────────────────────────────────────────
              // 同一影片有多个版本（4K/1080P/不同码率）时，播放前自动按这条规则挑，
              // 省掉每次都去点版本下拉框。
              // 优先级是「用户手动选 > 本规则」：在详情页下拉里选过的版本永远优先，
              //   规则只在没选过时接管。
              // ⚠️ 用 DropDown 而非单选按钮组：条目有 7 个，单选组会把这个分区撑得很长。
              val sourcePrefKey by browserPreferences.embyMediaSourcePreference.collectAsState()
              val sourcePref = MediaSourcePreference.fromKey(sourcePrefKey)
              ListPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = sourcePref,
                onValueChange = { browserPreferences.embyMediaSourcePreference.set(it.key) },
                values = MediaSourcePreference.entries,
                valueToText = { AnnotatedString(mediaSourcePreferenceLabel(it)) },
                modifier = Modifier.settingsAnchor(R.string.pref_media_source_pref_title),
                title = { Text(text = stringResource(R.string.pref_media_source_pref_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = mediaSourcePreferenceLabel(sourcePref),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // ── 多版本自动连播 ────────────────────────────────────────
              // 打开后，从详情页播放单部影片会把同片的其它版本也排进播放队列。
              // 只作用于单个条目：剧集连播的队列是「本季后续集」，插进同集的多个版本
              // 会变成 S01E01-4K → S01E01-1080P → S01E02，看起来就是集号乱序。
              val versionQueueEnabled by browserPreferences.embyVersionQueueEnabled.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.AutoMirrored.Outlined.PlaylistPlay,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = versionQueueEnabled,
                onValueChange = { browserPreferences.embyVersionQueueEnabled.set(it) },
                modifier = Modifier.settingsAnchor("多版本自动连播"),
                title = { Text(text = "多版本自动连播", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "播放单部影片时，把同一部影片的其它版本也排进播放队列，" +
                      "播完当前版本可以接着切下一个版本；剧集连播与单版本条目不受影响。",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              if (versionQueueEnabled) {
                PreferenceDivider()

                // ── 多版本连播顺序 ──────────────────────────────────────
                // 只决定「当前版本之后」的衔接顺序，不改变先播哪一个版本
                // （那由上面的「多版本优先选择」+ 详情页下拉决定）。
                val queueOrderKey by browserPreferences.embyVersionQueueOrder.collectAsState()
                val queueOrder = VersionQueueOrder.fromKey(queueOrderKey)
                ListPreference(
                  icon = {
                    Icon(
                      Icons.Outlined.Tune,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  },
                  value = queueOrder,
                  onValueChange = { browserPreferences.embyVersionQueueOrder.set(it.key) },
                  values = VersionQueueOrder.entries,
                  valueToText = { AnnotatedString(versionQueueOrderLabel(it)) },
                  modifier = Modifier.settingsAnchor("多版本连播顺序"),
                  title = { Text(text = "多版本连播顺序", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  summary = {
                    Text(
                      text = versionQueueOrderLabel(queueOrder) +
                        "；当前播放的版本固定在第一位，其余按这个顺序衔接",
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )
              }
            }
          }

          // ── Emby 照片浏览与保存 ────────────────────────────────────
          item {
            PreferenceSectionHeader(title = "Emby 照片浏览与保存")
          }

          item {
            val browserPreferences = koinInject<BrowserPreferences>()
            PreferenceCard {
              // ── 照片预加载张数 ────────────────────────────────────────
              // 照片浏览器会提前把「当前这张前后各 N 张」拉进缓存，滑过去时不白屏。
              // 固定 1/2/3 三档：再大就是拿流量和内存换几乎感知不到的流畅度
              // （全屏图一张十几 MB，缓存封顶后多预取的会被后来者顶掉，等于白预取）。
              val preloadCount by browserPreferences.photoPreloadCount.collectAsState()
              ListPreference(
                icon = {
                  Icon(
                    Icons.Outlined.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = preloadCount.coerceIn(1, 3),
                onValueChange = { browserPreferences.photoPreloadCount.set(it.coerceIn(1, 3)) },
                values = listOf(1, 2, 3),
                valueToText = { AnnotatedString("前后各 $it 张") },
                modifier = Modifier.settingsAnchor("照片预加载张数"),
                title = { Text(text = "照片预加载张数", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "前后各预取 ${preloadCount.coerceIn(1, 3)} 张，翻页更快；" +
                      "张数越多占的内存和流量越多，缓存满时会自动淘汰最旧的",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // ── 照片幻灯片间隔 ────────────────────────────────────────
              // 照片浏览器（图集）里「幻灯片播放」的翻页间隔。三档固定值，
              // 不用滑块：常用就 3 / 5 / 10 秒，拖出来的中间值没有意义。
              val slideshowInterval by browserPreferences.photoSlideshowInterval.collectAsState()
              ListPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Slideshow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = slideshowInterval,
                onValueChange = { browserPreferences.photoSlideshowInterval.set(it) },
                values = PhotoSlideshowInterval.entries,
                valueToText = { AnnotatedString("${it.seconds} 秒") },
                modifier = Modifier.settingsAnchor("照片幻灯片间隔"),
                title = { Text(text = "照片幻灯片间隔", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "照片浏览器幻灯片播放时，每 ${slideshowInterval.seconds} 秒自动翻到下一张",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 进照片浏览器是否**直接开始**幻灯片。关 = 停在第一张自己滑 / 自己点播放键；
              // 开 = 进去就按上面的间隔自动翻（适合当相框用）。默认关 ——
              // 大多数人进浏览器是想先看这一张，自动翻会抢走控制权。
              // 全局一份、不按库分：这是看照片的习惯，不是媒体库的属性。
              val photoAutoSlideshow by browserPreferences.photoAutoSlideshow.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.PlayCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = photoAutoSlideshow,
                onValueChange = { browserPreferences.photoAutoSlideshow.set(it) },
                modifier = Modifier.settingsAnchor("照片浏览器自动播放幻灯片"),
                title = { Text(text = "照片浏览器自动播放幻灯片", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (photoAutoSlideshow) {
                      "打开照片即按间隔自动翻页，播放中可暂停"
                    } else {
                      "打开照片停留于第一张，需手动开始播放"
                    },
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // ── 底部胶片条 ────────────────────────────────────────────
              // 照片浏览器底部那条缩略图。默认**关**：它要吃掉约 56dp 的画面高度，
              // 而照片浏览器最值钱的就是画面面积；想要快速跳图的人自己打开。
              // ⚠️ 这一个开关**同时管两个照片浏览器**（Emby 媒体库 / 网络位置），
              //    别在两个入口各做一个 —— 同一个用户对「底部要不要缩略图」的偏好不会分两套。
              val photoFilmstrip by browserPreferences.photoFilmstrip.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.ViewComfy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = photoFilmstrip,
                onValueChange = { browserPreferences.photoFilmstrip.set(it) },
                modifier = Modifier.settingsAnchor("照片浏览器显示底部缩略图"),
                title = { Text(text = "照片浏览器显示底部缩略图", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (photoFilmstrip) {
                      "底部显示一排缩略图，点击跳到该张" +
                        "（Emby 媒体库与网络位置的照片都生效，会占一点画面高度）"
                    } else {
                      "整屏只显示当前这张，画面最大"
                    },
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // ── 照片保存位置 ──────────────────────────────────────────
              // 照片浏览器里「长按 → 保存原图 / 另存为 JPEG」落到哪里。默认进系统相册的
              // `Pictures/CineIsle`；想放自己的目录就点进来选一次。
              // v1.5.4 起弹的是 **App 自己的文件夹选择器**（FolderPickerDialog），
              //    不再是系统的 SAF `ACTION_OPEN_DOCUMENT_TREE` —— 系统那张界面是
              //    系统风格，跟本 App 的整体 UI 完全不搭。
              //    自研选择器给的是**绝对路径**（`/storage/emulated/0/DCIM/xxx`），
              //    落盘走 java.io.File（依赖「所有文件访问权限」，本 App 作为本地
              //    播放器本来就要这个权限；没授权时保存会给出明确的失败原因）。
              // ⚠️ 选完把老版本的 SAF URI 一起清空：两个位置并存时优先级会打架，
              //    用户会困惑「我到底存到哪了」。
              val context = LocalContext.current
              val saveDirPath by browserPreferences.photoSaveDirPath.collectAsState()
              var showFolderPicker by remember { mutableStateOf(false) }
              Preference(
                modifier = Modifier.settingsAnchor("照片保存位置"),
                title = { Text(text = "照片保存位置", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = EmbyPhotoSaver.displayPathLabel(saveDirPath)
                      ?: "系统相册（Pictures/CineIsle）· 点击更改",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
                icon = {
                  Icon(
                    Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                onClick = { showFolderPicker = true },
              )

              // 自研文件夹选择器：存储卷切换 / 返回上级 / 新建文件夹都在里面。
              // ⚠️ currentPath 传空串 —— 它是「与当前路径相同就禁用确定」的判据
              // （给移动/复制用的），选保存位置时没有「源目录」，不能让它生效。
              FolderPickerDialog(
                isOpen = showFolderPicker,
                currentPath = "",
                onDismiss = { showFolderPicker = false },
                onFolderSelected = { path ->
                  showFolderPicker = false
                  browserPreferences.photoSaveDirPath.set(path)
                  browserPreferences.photoSaveDirUri.set("")
                  Toast.makeText(context, "已设为照片保存位置", Toast.LENGTH_SHORT).show()
                },
              )

              // 只有选过自定义目录才给「恢复默认」—— 默认状态下这一项没有意义，
              // 常驻只会让人以为「默认」是个需要主动设置的东西。
              if (saveDirPath.isNotBlank()) {
                PreferenceDivider()
                Preference(
                  icon = {
                    Icon(
                      Icons.Outlined.Restore,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  },
                  modifier = Modifier.settingsAnchor("恢复默认保存位置"),
                  title = { Text(text = "恢复默认保存位置", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  summary = {
                    Text(
                      text = "改回系统相册的 Pictures/CineIsle",
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                  onClick = {
                    browserPreferences.photoSaveDirPath.set("")
                    browserPreferences.photoSaveDirUri.set("")
                    Toast.makeText(context, "已恢复默认", Toast.LENGTH_SHORT).show()
                  },
                )
                }
            }
          }

          // ── Emby 卡片与封面 ────────────────────────────────────────
          item {
            PreferenceSectionHeader(title = "Emby 卡片外观")
          }

          item {
            // 卡片外观（圆角 / 角标）—— 收口成设置，改一次全 App 的 Emby 卡片一起变
            val browserPreferences = koinInject<BrowserPreferences>()
            val cardCorner by browserPreferences.embyCardCorner.collectAsState()
            val showCardBadges by browserPreferences.embyShowCardBadges.collectAsState()
            val folderIconBlue by browserPreferences.embyFolderIconBlue.collectAsState()
            val folderRandomCover by browserPreferences.embyFolderRandomCover.collectAsState()
            val quickFavorite by browserPreferences.embyQuickFavorite.collectAsState()
            PreferenceCard {
              // 卡片右上角心形快捷收藏：点一下即可收藏 / 取消收藏
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = quickFavorite,
                onValueChange = { browserPreferences.embyQuickFavorite.set(it) },
                modifier = Modifier.settingsAnchor("卡片快捷收藏"),
                title = { Text(text = "卡片快捷收藏", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "媒体库卡片右上角显示可点的收藏心形；关闭后只作「已收藏」只读角标",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              PreferenceDivider()

              SliderPreference(
                icon = {
                  Icon(
                    Icons.Outlined.RoundedCorner,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = cardCorner.toFloat(),
                onValueChange = { browserPreferences.embyCardCorner.set(it.roundToInt()) },
                sliderValue = cardCorner.toFloat(),
                onSliderValueChange = { browserPreferences.embyCardCorner.set(it.roundToInt()) },
                modifier = Modifier.settingsAnchor("卡片圆角"),
                title = { Text(text = "卡片圆角", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                valueRange = 0f..24f,
                summary = {
                  Text(
                    text = "当前 ${cardCorner}dp · 全 App 的 Emby 卡片统一圆角",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Label,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = showCardBadges,
                onValueChange = { browserPreferences.embyShowCardBadges.set(it) },
                modifier = Modifier.settingsAnchor("显示封面角标"),
                title = { Text(text = "显示封面角标", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "在封面上显示播放进度条 / 作品数等角标；关闭后卡片更干净",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 「中文字幕」丝带是**分类标识**，与上面的状态角标不是一回事（关掉进度条也还要认得出
              // 这条有没有中字），所以给它单开一处范围设置：默认全库显示，可收窄到指定媒体库。
              ChineseSubtitleBadgeScopePreference(browserPreferences)

              PreferenceDivider()

              // 文件夹类型图标的颜色：白色对比度更高、与其它角标同语言（默认）；
              // 蓝色更醒目但小尺寸在深炭底上会发灰，所以做成开关让用户自己选。
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = folderIconBlue,
                onValueChange = { browserPreferences.embyFolderIconBlue.set(it) },
                modifier = Modifier.settingsAnchor("文件夹图标使用蓝色"),
                title = { Text(text = "文件夹图标使用蓝色", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "媒体库文件夹卡片左下角的类型图标：打开为蓝色，关闭为白色（默认）",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

            }
          }

          // ── Emby 封面合成 ──────────────────────────────────────────
          item {
            PreferenceSectionHeader(title = "Emby 封面合成")
          }

          item {
            val browserPreferences = koinInject<BrowserPreferences>()
            val folderRandomCover by browserPreferences.embyFolderRandomCover.collectAsState()
            PreferenceCard {
              // 文件夹 / 合集卡片没有自己的封面，客户端会拉内部视频的图拼宫格。
              // 开＝随机取样（每次可能不一样）；关＝按名称固定取前几张。
              // 两种模式都会跳过没封面的条目、一直往后凑满四张，所以不会整张空白。
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Widgets,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = folderRandomCover,
                onValueChange = { browserPreferences.embyFolderRandomCover.set(it) },
                modifier = Modifier.settingsAnchor("合成随机封面图"),
                title = { Text(text = "合成随机封面图", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "文件夹 / 合集卡片用内部视频的封面拼多宫格；打开后随机取样，" +
                      "每次看到的封面可能不同。关闭则按名称固定取前几个。" +
                      "没有封面的条目会自动跳过并往后补，直到凑满四张。",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              // 合成策略：只在「随机合成」开着时才有意义 —— 固定模式取样结果是确定的，
              // 重取还是同一批图，摆出来只是个死项。
              if (folderRandomCover) {
                val coverPolicy by browserPreferences.embyFolderCoverRefreshPolicy.collectAsState()
                val coverHours by browserPreferences.embyFolderCoverRefreshHours.collectAsState()
                val coverDays by browserPreferences.embyFolderCoverRefreshDays.collectAsState()
                var editHours by remember { mutableStateOf(false) }
                var editDays by remember { mutableStateOf(false) }

                PreferenceDivider()

                ListPreference(
                  icon = {
                    Icon(
                      Icons.Outlined.Autorenew,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  },
                  value = coverPolicy,
                  onValueChange = { picked ->
                    browserPreferences.embyFolderCoverRefreshPolicy.set(picked)
                    // 改策略 = 明确要求「按新规矩来」⇒ 把上次合成时间清零，
                    // 下次进库一定重新合成一次。不清零的话选了「满 X 天」却半天看不到变化，
                    // 用户会以为设置根本没生效。
                    browserPreferences.embyFolderCoverLastSynthAt.set(0L)
                  },
                  values = FolderCoverRefreshPolicy.entries,
                  valueToText = { AnnotatedString(it.label) },
                  modifier = Modifier.settingsAnchor("重新合成策略"),
                  title = { Text(text = "重新合成策略", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  summary = {
                    Text(
                      text = "随机取样的封面每次都不一样，这一项决定多久换一批。" +
                        "默认「仅下拉刷新时」：进出文件夹（含从子文件夹返回）不重取，" +
                        "滑来滑去看到的还是同一批封面；选小时 / 天则在到期前同样完全复用、" +
                        "不产生请求。下拉刷新始终立即重取，不受这里限制。",
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )

                if (coverPolicy == FolderCoverRefreshPolicy.Hours) {
                  PreferenceDivider()
                  Preference(
                    icon = {
                      Icon(
                        Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                      )
                    },
                    modifier = Modifier.settingsAnchor("合成封面图间隔小时数"),
                    title = { Text(text = "合成封面图间隔小时数", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    summary = {
                      Text(
                        text = "当前 $coverHours 小时 · 取值范围 1~168",
                        color = MaterialTheme.colorScheme.outline,
                      )
                    },
                    onClick = { editHours = true },
                  )
                  }

                if (coverPolicy == FolderCoverRefreshPolicy.Days) {
                  PreferenceDivider()
                  Preference(
                    icon = {
                      Icon(
                        Icons.Outlined.DateRange,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                      )
                    },
                    modifier = Modifier.settingsAnchor("间隔天数"),
                    title = { Text(text = "间隔天数", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    summary = {
                      Text(
                        text = "当前 $coverDays 天 · 取值范围 1~30",
                        color = MaterialTheme.colorScheme.outline,
                      )
                    },
                    onClick = { editDays = true },
                  )
                  }

                if (editHours) {
                  IntervalInputDialog(
                    title = "合成封面图间隔小时数",
                    hint = "1~168 小时",
                    current = coverHours,
                    range = 1..168,
                    onConfirm = { value ->
                      browserPreferences.embyFolderCoverRefreshHours.set(value)
                      browserPreferences.embyFolderCoverLastSynthAt.set(0L)
                      editHours = false
                    },
                    onCancel = { editHours = false },
                  )
                }

                if (editDays) {
                  IntervalInputDialog(
                    title = "间隔天数",
                    hint = "1~30 天",
                    current = coverDays,
                    range = 1..30,
                    onConfirm = { value ->
                      browserPreferences.embyFolderCoverRefreshDays.set(value)
                      browserPreferences.embyFolderCoverLastSynthAt.set(0L)
                      editDays = false
                    },
                    onCancel = { editDays = false },
                  )
                }
                }
            }
          }

          // ── Emby 随机播放 ──────────────────────────────────────────
          item {
            PreferenceSectionHeader(title = "Emby 随机播放")
          }

          item {
            // 随机播放的三项设置，放一起：**取多少条** + **单击/长按的分工** + **手势提示**。
            //  · 数量：库里片子多的用户想要更长的一批，库小的觉得刷来刷去都是重复的；
            //  · 分工：按文件夹组织片子的人要下钻，按「一层一批」组织的人天天只播当前层，
            //    两边的常用手势正好相反 —— 所以给开关，不替用户定死；
            //  · 提示：每次点都弹一句对老用户是噪音，但对手势不熟的人是唯一发现入口。
            val browserPreferences = koinInject<BrowserPreferences>()
            val randomCount by browserPreferences.randomPlayCount.collectAsState()
            val drillDownOnTap by browserPreferences.embyRandomDrillDownOnTap.collectAsState()
            val gestureToast by browserPreferences.embyRandomGestureToast.collectAsState()
            var showRandomDialog by remember { mutableStateOf(false) }
            PreferenceCard {
              Preference(
                modifier = Modifier.settingsAnchor("随机播放视频数量"),
                title = { Text(text = "随机播放视频数量", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "当前 $randomCount 条 · 用于随机播放、随机播放收藏与视界流",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
                icon = {
                  Icon(
                    Icons.Outlined.Shuffle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                onClick = { showRandomDialog = true },
              )

              PreferenceDivider()

              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Layers,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = drillDownOnTap,
                onValueChange = { browserPreferences.embyRandomDrillDownOnTap.set(it) },
                modifier = Modifier.settingsAnchor("随机播放默认下钻"),
                title = { Text(text = "随机播放默认下钻", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    // ⚠️ 括号不能省：`if (…) "A" else "B" + "C"` 会把后缀只拼给 else 那一支
                    text = (
                      if (drillDownOnTap) {
                        "当前：单击含子文件夹、长按只播当前目录"
                      } else {
                        "当前：单击只播当前目录、长按含子文件夹"
                      }
                      ) + "（影响随机播放 / 随机播放收藏 / 视界流）",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 手势提示总开关。关掉的只是「这次动作的范围说明」，
              // **不关**「当前目录 / 范围内没有可播放内容」这类失败提示 ——
              // 那是唯一的反馈，关掉就退化成「点了没反应」。
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Gesture,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = gestureToast,
                onValueChange = { browserPreferences.embyRandomGestureToast.set(it) },
                modifier = Modifier.settingsAnchor("显示手势提示"),
                title = { Text(text = "显示手势提示", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "点击随机播放 / 随机播放收藏 / 视界流时，提示本次是「含子文件夹」还是" +
                      "「只播当前目录」；关闭后不再提示，但取不到内容时仍会说明原因",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
            if (showRandomDialog) {
              RandomPlayCountDialog(
                current = randomCount,
                onConfirm = { value ->
                  showRandomDialog = false
                  browserPreferences.randomPlayCount.set(value)
                },
                onCancel = { showRandomDialog = false },
              )
            }
          }

          // ── Emby 随机抽卡 ──────────────────────────────────────────
          // 抽卡是「随机」这一族的独立入口（媒体库顶栏的骰子键），但它的**数量**语义
          // 与「随机播放视频数量」完全不同：那边是一次取多少条进播放队列，这边是一次
          // 开几张卡。混在同一张卡里，用户看到两个「数量」根本分不清谁管谁，所以单开一节。
          item {
            PreferenceSectionHeader(title = "Emby 随机抽卡")
          }

          item {
            val browserPreferences = koinInject<BrowserPreferences>()
            val drawCount by browserPreferences.embyGachaDrawCount.collectAsState()
            PreferenceCard {
              // 固定四档 1 / 3 / 5 / 10：抽卡是成批语义（单抽 / 十连），
              // 填任意数字既没有仪式感、卡面网格也排不齐（见 BrowserPreferences 里的说明）。
              // 摘要把「可选范围 / 默认值 / 上限」一次写全，用户不用点开才知道边界。
              ListPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Casino,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = drawCount.coerceIn(1, 10),
                onValueChange = { browserPreferences.embyGachaDrawCount.set(it.coerceIn(1, 10)) },
                values = listOf(1, 3, 5, 10),
                valueToText = { AnnotatedString(if (it == 1) "1 张（单抽）" else "$it 张") },
                modifier = Modifier.settingsAnchor("抽卡数量"),
                title = { Text(text = "抽卡数量", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "当前 ${drawCount.coerceIn(1, 10)} 张 · 可选 1 / 3 / 5 / 10 张，" +
                      "默认 1 张，上限 10 张；多张时结果页点某一张看详情并播放",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              PreferenceDivider()
              val gachaStyle by browserPreferences.embyGachaStyle.collectAsState()
              // 揭晓动画：只在**单抽**生效，这里如实写清楚，不按当前数量去禁用 ——
              // 用户完全可能先挑动画再改数量，禁用会让人以为选项坏了。
              ListPreference(
                icon = {
                  Icon(
                    Icons.Outlined.AutoAwesomeMotion,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = gachaStyle,
                onValueChange = { browserPreferences.embyGachaStyle.set(it) },
                values = EmbyGachaStyle.entries,
                valueToText = { AnnotatedString(it.label) },
                modifier = Modifier.settingsAnchor("抽卡动画"),
                title = { Text(text = "抽卡动画", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "当前「${gachaStyle.label}」 · 仅单抽（1 张）生效；" +
                      "滚动揭晓为卡片自右向左滚动、先加速后减速停于中奖卡；" +
                      "多抽使用经典翻牌",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }

          // ── 网络浏览（SMB / WebDAV / FTP） ──────────────────────────
          // 这里放「网络」模块自己的观感项：文件夹封面是这一轮新增的大功能
          // （懒加载 + 两级缓存，关掉后零额外请求），标题行数是网格信息密度。
          // 排序维度 / 升降序不进设置 —— 那两个是「当前目录怎么看」的即时操作，
          // 放在浏览页内容区的排序控件里更顺手，且切换不发请求。
          item {
            PreferenceSectionHeader(title = "网络浏览")
          }

          item {
            // 与其它板块一致：整组偏好行包进 PreferenceCard（surfaceContainer 深灰底色）。
            PreferenceCard {
              val browserPreferences = koinInject<BrowserPreferences>()
              // 文件夹封面：文件夹卡用目录里第一张图片当封面。
              // 关掉的场景：服务器目录结构深、图片多，不想让浏览产生额外列目录请求；
              // 或者就喜欢朴素的名字列表。
              val folderCoverEnabled by browserPreferences.folderCoverEnabled.collectAsState()
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = folderCoverEnabled,
                onValueChange = { browserPreferences.folderCoverEnabled.set(it) },
                modifier = Modifier.settingsAnchor("文件夹封面"),
                title = { Text(text = "文件夹封面", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = if (folderCoverEnabled) {
                      "文件夹卡片显示封面：优先取目录内有海报的视频，否则取第一张图片；" +
                        "只在滚动到可见时加载，同一目录再次进入不再重复请求"
                    } else {
                      "文件夹卡片只显示名称；关闭后浏览过程不产生任何额外请求"
                    },
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              // 网格标题行数：一行最整齐（信息密度低），两行折中，全显适合长片名库。
              val gridTitleLines by browserPreferences.networkGridTitleLines.collectAsState()
              ListPreference(
                icon = {
                  Icon(
                    Icons.Outlined.Title,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = gridTitleLines,
                onValueChange = { browserPreferences.networkGridTitleLines.set(it) },
                values = GridTitleLines.entries,
                valueToText = { AnnotatedString(it.label) },
                modifier = Modifier.settingsAnchor("网格标题行数"),
                title = { Text(text = "网格标题行数", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "网络浏览网格视图下，文件夹 / 图片 / 视频卡片标题最多显示" +
                      "${gridTitleLines.label}，超出部分省略",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }

          // Data & Cache Section
          item {
            PreferenceSectionHeader(title = "数据与缓存")
          }

          item {
            // 图片缓存：Emby 封面 / 播放列表缩略图的磁盘缓存。
            // 7 天有效期、256MB 上限（EmbyImageLoader 里维护），这里只管查看占用与清除。
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var cacheBytes by remember { mutableStateOf(0L) }
            var showClearConfirm by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
              cacheBytes = EmbyImageLoader.diskCacheSizeBytes()
            }
            PreferenceCard {
              Preference(
                modifier = Modifier.settingsAnchor("图片缓存"),
                title = { Text(text = "图片缓存", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "封面等图片的离线缓存（7 天有效）· 当前占用 " +
                      formatCacheBytes(cacheBytes) +
                      "，点击清除后将从服务器重新拉取",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
                icon = {
                  Icon(
                    Icons.Outlined.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                onClick = { showClearConfirm = true },
              )
            }
            if (showClearConfirm) {
              ConfirmDialog(
                title = "清除图片缓存",
                subtitle = "将删除 ${formatCacheBytes(cacheBytes)} 的缓存图片，浏览时会在需要时重新下载。继续吗？",
                onConfirm = {
                  showClearConfirm = false
                  scope.launch {
                    val freed = EmbyImageLoader.clearDiskCache()
                    cacheBytes = EmbyImageLoader.diskCacheSizeBytes()
                    android.widget.Toast
                      .makeText(context, "已清除 ${formatCacheBytes(freed)}", android.widget.Toast.LENGTH_SHORT)
                      .show()
                  }
                },
                onCancel = { showClearConfirm = false },
              )
            }
          }

          // Advanced & About Section
          item {
            PreferenceSectionHeader(title = "安全与应用锁")
          }

          // 任务视图隐私：离开应用后，最近任务里不显示页面画面。
          // 与下面的应用锁是两件事 —— 那个管「回到前台要不要重新验证凭证」，
          // 这一项管「别人翻任务视图时能不能看到画面」。
          item {
            val privacyPreferences = koinInject<PrivacyPreferences>()
            val hideInRecents by privacyPreferences.hideInRecents.collectAsState()
            val context = LocalContext.current
            PreferenceCard {
              SwitchPreference(
                icon = {
                  Icon(
                    Icons.Outlined.VisibilityOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                value = hideInRecents,
                onValueChange = { enabled ->
                  privacyPreferences.hideInRecents.set(enabled)
                  // 立即对当前页面生效：Android 13+ 的系统开关不等下一次 onResume
                  if (context is Activity) AppBackgroundBlurController.sync(context, privacyPreferences)
                },
                modifier = Modifier.settingsAnchor("任务视图隐藏内容"),
                title = { Text(text = "任务视图隐藏内容", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  Text(
                    text = "离开应用的一瞬间画面即模糊，最近任务里看不到真实内容；不影响应用内截图、画中画与后台播放",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }

          // 应用锁（b7）：未开启 → 先选方式（数字 PIN / 九宫格图案）再设凭证；
          // 已开启 → 管理入口（改凭证 / 自动解锁开关 / 验证后关锁）。
          item {
            val appLockPreferences = koinInject<AppLockPreferences>()
            val appLockEnabled by appLockPreferences.enabled.collectAsState()
            val appLockMethod by appLockPreferences.method.collectAsState()
            val appLockAutoUnlock by appLockPreferences.autoUnlock.collectAsState()
            val appLockHitMoleTarget by appLockPreferences.hitMoleTarget.collectAsState()
            var showMethodPicker by remember { mutableStateOf(false) }
            var showPinSetup by remember { mutableStateOf(false) }
            var showPatternSetup by remember { mutableStateOf(false) }
            var showHitMoleConfirm by remember { mutableStateOf(false) }
            var showManage by remember { mutableStateOf(false) }
            var showChangeCredential by remember { mutableStateOf(false) }
            var showDisableVerify by remember { mutableStateOf(false) }

            val isPattern = appLockMethod == AppLockMethod.PATTERN
            val isHitMole = appLockMethod == AppLockMethod.HIT_MOLE
            val methodLabel = stringResource(
              when {
                isHitMole -> R.string.app_lock_method_hit_mole
                isPattern -> R.string.app_lock_method_pattern
                else -> R.string.app_lock_method_pin
              },
            )
            val autoBadge = stringResource(R.string.app_lock_auto_unlock_badge)

            PreferenceCard {
              Preference(
                modifier = Modifier.settingsAnchor(R.string.app_lock_title),
                title = { Text(text = stringResource(R.string.app_lock_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                summary = {
                  val text = if (appLockEnabled) {
                    val base = stringResource(R.string.app_lock_summary_on_format, methodLabel)
                    if (appLockAutoUnlock) "$base · $autoBadge" else base
                  } else {
                    stringResource(R.string.app_lock_summary_off)
                  }
                  Text(text = text, color = MaterialTheme.colorScheme.outline)
                },
                icon = {
                  Icon(
                    when {
                      isHitMole -> Icons.Outlined.SportsEsports
                      isPattern -> Icons.Outlined.Grid3x3
                      else -> Icons.Outlined.Lock
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                },
                onClick = {
                  if (appLockEnabled) showManage = true else showMethodPicker = true
                },
              )
            }

            if (showMethodPicker) {
              UnlockMethodDialog(
                onPickPin = {
                  showMethodPicker = false
                  showPinSetup = true
                },
                onPickPattern = {
                  showMethodPicker = false
                  showPatternSetup = true
                },
                onPickHitMole = {
                  showMethodPicker = false
                  showHitMoleConfirm = true
                },
                onDismiss = { showMethodPicker = false },
              )
            }
            if (showPinSetup) {
              PinSetupDialog(
                onDismiss = { showPinSetup = false },
                onSet = { pin ->
                  appLockPreferences.setPin(pin)
                  appLockPreferences.enabled.set(true)
                },
              )
            }
            if (showPatternSetup) {
              PatternSetupDialog(
                onDismiss = { showPatternSetup = false },
                onSet = { pattern ->
                  appLockPreferences.setPattern(pattern)
                  appLockPreferences.enabled.set(true)
                },
              )
            }
            if (showHitMoleConfirm) {
              AppLockHitMoleConfirmDialog(
                initialTarget = appLockHitMoleTarget,
                onDismiss = { showHitMoleConfirm = false },
                onConfirm = { target ->
                  appLockPreferences.hitMoleTarget.set(target)
                  appLockPreferences.setHitMole()
                  appLockPreferences.enabled.set(true)
                  showHitMoleConfirm = false
                },
              )
            }
            if (showManage) {
              AppLockManageDialog(
                method = appLockMethod,
                autoUnlock = appLockAutoUnlock,
                hitMoleTarget = appLockHitMoleTarget,
                onToggleAutoUnlock = { appLockPreferences.autoUnlock.set(it) },
                onPickHitMoleTarget = { appLockPreferences.hitMoleTarget.set(it) },
                onChangeCredential = {
                  showManage = false
                  showChangeCredential = true
                },
                onDisable = {
                  showManage = false
                  showDisableVerify = true
                },
                onDismiss = { showManage = false },
              )
            }
            if (showChangeCredential && !isHitMole) {
              if (isPattern) {
                PatternChangeDialog(
                  onDismiss = { showChangeCredential = false },
                  onVerify = appLockPreferences::verifyPattern,
                  onSet = appLockPreferences::setPattern,
                )
              } else {
                PinChangeDialog(
                  onDismiss = { showChangeCredential = false },
                  onVerify = appLockPreferences::verifyPin,
                  onSet = appLockPreferences::setPin,
                )
              }
            }
            if (showDisableVerify) {
              if (isHitMole) {
                // 打地鼠没有凭证可验，「验证」只能是再玩一局
                AppLockHitMoleDisableDialog(
                  target = appLockHitMoleTarget,
                  onDismiss = { showDisableVerify = false },
                  onConfirmed = {
                    appLockPreferences.disable()
                    showDisableVerify = false
                  },
                )
              } else if (isPattern) {
                PatternVerifyDialog(
                  title = stringResource(R.string.app_lock_verify_title),
                  message = stringResource(R.string.app_lock_change_verify_hint),
                  onDismiss = { showDisableVerify = false },
                  onVerify = appLockPreferences::verifyPattern,
                  onVerified = { appLockPreferences.disable() },
                )
              } else {
                PinVerifyDialog(
                  title = stringResource(R.string.app_lock_verify_title),
                  message = stringResource(R.string.app_lock_change_verify_hint),
                  onDismiss = { showDisableVerify = false },
                  onVerify = appLockPreferences::verifyPin,
                  onVerified = { appLockPreferences.disable() },
                )
              }
            }
          }

          item {
            PreferenceSectionHeader(title = "高级与关于")
          }

          item {
            PreferenceCard {
              SettingsDestinationRow(SettingsRegistry.advanced) { backstack.add(it) }

              PreferenceDivider()

              // 法律与隐私：协议正文、版本、同意时间与撤回授权。
              // 放在「高级」与「关于」之间 —— 它既是常驻可查的文档入口，
              // 也带着「撤回授权」这种会改变启动流程的动作，不适合并入关于页。
              SettingsDestinationRow(SettingsRegistry.legalPrivacy) { backstack.add(it) }

              PreferenceDivider()

              SettingsDestinationRow(SettingsRegistry.about) { backstack.add(it) }
            }
          }
        }
      }
    }
  }
}

/**
 * 缓存占用的人类可读格式（KB / MB / GB）。
 *
 * 三个设置项都要报「当前占用」（图片缓存 / 播放缓存 / …），所以放在
 * 顶层而不是留在文件私有 —— 复制一份到别处的结果就是两边的单位进位
 * 哪天对不上，用户看到两个数不一致会以为其中一处算错了。
 */
fun formatCacheBytes(bytes: Long): String =
  when {
    bytes >= 1L shl 30 -> "%.2f GB".format(bytes.toDouble() / (1L shl 30))
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes.toDouble() / (1L shl 20))
    bytes >= 1L shl 10 -> "%.1f KB".format(bytes.toDouble() / (1L shl 10))
    else -> "$bytes B"
  }

/**
 * 「随机播放视频数量」的输入框。
 *
 * 只接受数字（[Char.isDigit] 逐字符过滤），确认时再夹到 1~500 —— 空串 / 越界
 * 一律回落到默认值 100，而不是 disabling 按钮不给任何反馈：
 * 用户填了个 0 却点不动「确定」，他会以为是 App 坏了。
 */
@Composable
private fun RandomPlayCountDialog(
  current: Int,
  onConfirm: (Int) -> Unit,
  onCancel: () -> Unit,
) {
  var text by remember { mutableStateOf(current.toString()) }
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(text = "随机播放视频数量", maxLines = 1, overflow = TextOverflow.Ellipsis) },
    text = {
      Column {
        Text(
          text = "取值 1~500。数量越大，每次随机取片越慢；视界流的一批视频也按这个数量来。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
          value = text,
          onValueChange = { input -> text = input.filter(Char::isDigit).take(3) },
          singleLine = true,
          label = { Text(text = "数量") },
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(text.toIntOrNull()?.coerceIn(1, 500) ?: 100) },
      ) {
        Text(text = "确定")
      }
    },
    dismissButton = {
      TextButton(onClick = onCancel) { Text(text = "取消") }
    },
  )
}

/**
 * 「间隔 X 小时 / X 天」的数字输入框（合成随机封面图的策略用）。
 *
 * 与 [RandomPlayCountDialog] 同一套做法：逐字符过滤非数字，确认时夹到 [range]。
 * 空串 / 越界一律回落到 [current]（而不是 disabled 掉「确定」）—— 用户填了个 0
 * 却点不动按钮，他会以为 App 坏了。
 *
 * 与上面那个的唯一差别是范围来自参数：小时 1~168、天 1~30 共用这一个组件，
 * 免得两处各写一份「过滤 + 夹取」将来漂移。
 */
@Composable
private fun IntervalInputDialog(
  title: String,
  hint: String,
  current: Int,
  range: IntRange,
  onConfirm: (Int) -> Unit,
  onCancel: () -> Unit,
) {
  var text by remember { mutableStateOf(current.toString()) }
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    text = {
      Column {
        Text(
          text = "取值 $hint。改完会立刻重新合成一次，之后按这个间隔换新。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
          value = text,
          onValueChange = { input -> text = input.filter(Char::isDigit).take(3) },
          singleLine = true,
          label = { Text(text = "间隔") },
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(text.toIntOrNull()?.coerceIn(range) ?: current) },
      ) {
        Text(text = "确定")
      }
    },
    dismissButton = {
      TextButton(onClick = onCancel) { Text(text = "取消") }
    },
  )
}

/**
 * [MediaSourcePreference] 的显示文案。
 *
 * 单独抽出来是因为同一段文案出现在两处（下拉当前值 + 下拉展开后的每一条），
 * 各写一遍就会漂移。
 *
 * ⚠️ 用 `when` 而不是 `when` + else 兜底丢 default：
 * 将来加了一个枚举值却忘了这里，编译期就报错（穷尽匹配），
 * 比运行时显示成空白好。
 */
@Composable
private fun mediaSourcePreferenceLabel(preference: MediaSourcePreference): String =
  when (preference) {
    MediaSourcePreference.DEFAULT -> stringResource(R.string.media_source_pref_default)
    MediaSourcePreference.HIGHEST_RESOLUTION ->
      stringResource(R.string.media_source_pref_highest_resolution)
    MediaSourcePreference.LOWEST_RESOLUTION ->
      stringResource(R.string.media_source_pref_lowest_resolution)
    MediaSourcePreference.HIGHEST_BITRATE ->
      stringResource(R.string.media_source_pref_highest_bitrate)
    MediaSourcePreference.LOWEST_BITRATE ->
      stringResource(R.string.media_source_pref_lowest_bitrate)
    MediaSourcePreference.SMALLEST_SIZE ->
      stringResource(R.string.media_source_pref_smallest_size)
    MediaSourcePreference.BEST_QUALITY_PER_SIZE ->
      stringResource(R.string.media_source_pref_best_quality_per_size)
  }

/**
 * 「多版本连播顺序」的文案。
 *
 * 与 [mediaSourcePreferenceLabel] 同一套做法：同一段文案出现在下拉当前值 + 展开后的
 * 每一条，抽出来避免两处漂移；`when` 保持穷尽，新增规则时编译期就会提醒。
 */
@Composable
private fun versionQueueOrderLabel(order: VersionQueueOrder): String =
  when (order) {
    VersionQueueOrder.NATURAL -> "自然顺序（数字按大小：第2版 → 第10版）"
    VersionQueueOrder.ALPHABETICAL -> "字母顺序（A → B → C）"
    VersionQueueOrder.FILE_NAME -> "文件名字母 / 数字升序"
    VersionQueueOrder.CUSTOM -> "自定义顺序（按本机为该影片编排的次序）"
  }
