package app.marlboroadvance.mpvex.ui.preferences

import android.content.Intent
import android.content.pm.PackageManager
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import app.marlboroadvance.mpvex.BuildConfig
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.presentation.crash.CrashActivity.Companion.collectDeviceInfo
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import app.marlboroadvance.mpvex.utils.update.UpdateViewModel
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.mikepenz.aboutlibraries.ui.compose.produceLibraries
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable

/**
 * 关于页的视觉分工：**身份层 / 行为层 / 信息层**，三层各自一种语言，互不嵌套。
 *
 * ## 这一版为什么推倒重来
 *
 * 上一版把四套语言叠在同一张渐变卡里：
 * ① 会呼吸的径向渐变底；② 描边玻璃按钮；③ hairline 分隔的状态行；④ 卡内再嵌一块
 * 同样带渐变 + 呼吸 + 描边 + 高光的「设备信息玻璃板」。越往上叠，每一层都在争「谁更亮」，
 * 结果是整块区域很闹，却看不出重点 —— 精致感来自**克制与对齐**，不来自层数。
 *
 * 另外两处是「不耐看」的直接原因：
 * - **底色写死绿系**，且刻意不跟随主题。它在一屏之内确实抓眼，但与全 App 的紫/蓝紫主色
 *   各说各话，切进切出像两个应用；且深色模式下那块深绿与 AMOLED 纯黑同屏时边界发脏。
 * - **常驻动画**（5s 往返的光斑）。静止的界面才能被反复看而不烦；页面上一块永远在动的东西，
 *   会让人误以为在加载，也压不住内容。
 *
 * ## 现在的做法
 *
 * - 身份层：一张**静止**的卡 —— 主题容器色 + 极淡主色辉光（右上角打光）+ 1dp 发丝边 +
 *   顶部柔光。不动，但明暗有层次：卡在背景之上、logo 在卡之上，靠光与边而不是靠色相。
 *   字阶只留三级：品牌词标（宽字距小写）/ 应用名（大字重）/ 版本与构建类型（两枚小胶囊）。
 * - 行为层：回到 `PreferenceCard` 的标准行式列表。四个入口同一形态，右侧「值」或箭头区分
 *   状态型动作与跳转型动作 —— 不再用「两颗玻璃按钮 + 两条状态行 + 一条胶囊」四种形状。
 * - 信息层：设备信息独立成一张普通卡，分组小标题只做弱色提示，键值两列对齐；复制收进
 *   该段的段标题右侧，避免整卡可点导致误触。
 *
 * ## 颜色
 *
 * 全部取自 `MaterialTheme.colorScheme`（`surfaceContainerHigh` / `outlineVariant` /
 * `primary`）。主色只以 10%（深色 16%）透明度的辉光出现，因此换主题、换深浅、AMOLED
 * 都不会出现「一块颜色压过整页」或「色差为零的素卡」—— 层次由明度与描边承担。
 */

@Serializable
object AboutScreen : Screen {
  @Suppress("DEPRECATION")
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val clipboardManager = LocalClipboardManager.current
    val packageManager: PackageManager = context.packageManager
    val packageInfo = packageManager.getPackageInfo(context.packageName, 0)
    val versionName = packageInfo.versionName?.substringBefore('-') ?: packageInfo.versionName ?: BuildConfig.VERSION_NAME
    val buildType = BuildConfig.BUILD_TYPE

    // Conditionally initialize update feature based on build config
    val updateViewModel: UpdateViewModel? = if (BuildConfig.ENABLE_UPDATE_FEATURE) {
      viewModel(context as androidx.activity.ComponentActivity)
    } else {
      null
    }
    val updateState by (updateViewModel?.updateState ?: MutableStateFlow(UpdateViewModel.UpdateState.Idle)).collectAsState()

    // Show toast when no update is available after manual check (only if update feature is enabled)
    LaunchedEffect(updateState) {
        if (BuildConfig.ENABLE_UPDATE_FEATURE && updateViewModel != null) {
            when (updateState) {
                is UpdateViewModel.UpdateState.NoUpdate -> {
                    Toast.makeText(context, "已是最新版本", Toast.LENGTH_SHORT).show()
                    updateViewModel.dismissNoUpdate()
                }
                is UpdateViewModel.UpdateState.Error -> {
                    Toast.makeText(context, "检查更新失败，请检查网络后重试", Toast.LENGTH_SHORT).show()
                    updateViewModel.dismissError()
                }
                else -> Unit
            }
        }
    }

    // 只取一次：设备信息要同时用于展示与「复制」，两次采样有概率不一致。
    val deviceInfo = remember { collectDeviceInfo() }
    val checking = updateState is UpdateViewModel.UpdateState.Loading

    Scaffold(
      topBar = {
        TopAppBar(
          title = { 
            Text(
              text = stringResource(id = R.string.pref_about_title),
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.primary,
            ) 
          },
          navigationIcon = {
            IconButton(onClick = backstack::removeLastOrNull) {
              Icon(
                imageVector = Icons.AutoMirrored.Default.ArrowBack, 
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
              )
            }
          },
        )
      },
    ) { paddingValues ->
      Column(
        modifier =
          Modifier
            .padding(paddingValues)
            .verticalScroll(rememberScrollState()),
      ) {
        AboutHeroCard(versionName = versionName, buildType = buildType)

        AboutActionsCard(
          versionName = versionName,
          checking = checking,
          showUpdateEntry = BuildConfig.ENABLE_UPDATE_FEATURE && updateViewModel != null,
          onCheckUpdate = { updateViewModel?.checkForUpdate(manual = true) },
          onLibraries = { backstack.add(LibrariesScreen) },
          onGithub = {
            // 没装浏览器时 startActivity 会抛 ActivityNotFoundException，静默吞掉
            runCatching {
              context.startActivity(
                Intent(
                  Intent.ACTION_VIEW,
                  context.getString(R.string.github_repo_url).toUri(),
                ),
              )
            }
          },
          onContact = {
            // 隐私政策与用户协议里承诺的反馈渠道，必须在应用内可点。
            // 只唤起邮件客户端（ACTION_SENDTO），不申请任何权限。
            runCatching {
              context.startActivity(
                Intent(Intent.ACTION_SENDTO, "mailto:$DEVELOPER_EMAIL".toUri()),
              )
            }
          },
        )

        AboutSectionHeader(
          title = stringResource(R.string.i18n_device_info),
          actionLabel = "复制",
          onAction = {
            clipboardManager.setText(AnnotatedString(deviceInfo))
            Toast.makeText(context, "已复制设备信息", Toast.LENGTH_SHORT).show()
          },
        )

        DeviceInfoCard(raw = deviceInfo)

        Spacer(Modifier.height(8.dp))

        // Acknowledgments Section
        // 这里只列**主要开源项目** —— 完整依赖清单在「开源许可」页（由 AboutLibraries 生成）。
        // 项目名与仓库地址写在 ACKNOWLEDGMENTS 里（专有名词 / 固定地址，不进资源表），
        // 只有说明文字走资源，便于本地化。
        PreferenceSectionHeader(
          title = stringResource(id = R.string.i18n_ack_title),
        )

        PreferenceCard {
          ACKNOWLEDGMENTS.forEachIndexed { index, ack ->
            if (index > 0) PreferenceDivider()
            AcknowledgmentRow(
              ack = ack,
              onClick = {
                // 个别机型没装浏览器时 startActivity 会抛 ActivityNotFoundException，
                // 静默吞掉即可 —— 点一下没反应好过直接崩
                runCatching {
                  context.startActivity(
                    Intent(Intent.ACTION_VIEW, ack.url.toUri()),
                  )
                }
              },
            )
          }
        }


        Spacer(Modifier.height(12.dp))
      }
    }
  }
}

/* ---------------- 身份层：主卡 ---------------- */

/**
 * 关于页的身份卡。
 *
 * 结构刻意扁平：`底色 → 辉光 → 顶部柔光 → 发丝边`，全部画在**同一个节点**上，
 * 不存在「卡里再嵌一层矩形」的可能（上一版的灰边就是嵌套导致的圆角错位）。
 *
 * 光只从右上角来，且不随时间移动：整页因此是静止的，读起来像一张卡片而不是一段动画。
 * 辉光用主色的低透明度而不是固定的绿 —— 换主题时它默默跟着变，不会与全 App 撞色。
 */
@Composable
private fun AboutHeroCard(
  versionName: String,
  buildType: String,
) {
  val cs = MaterialTheme.colorScheme
  val dark = cs.onBackground.luminance() >= 0.5f
  val shape = RoundedCornerShape(28.dp)
  // 深色下白线更「脏」，改用低透明度的 outline；浅色下发丝边要比背景略深才看得出卡的边界。
  val hairline =
    if (dark) Color.White.copy(alpha = 0.10f) else cs.outlineVariant.copy(alpha = 0.55f)

  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .clip(shape)
        // 底色的选取标准是「比普通卡再亮一档」：浅色下 surfaceContainerLow（#F7F2FA）比
        // 下方 PreferenceCard 的 surfaceContainer 更亮，深色下 surfaceContainerHigh 同理。
        // 于是身份卡天然读作「浮在上面的一层」，而不靠给它刷一个颜色去区分。
        .background(if (dark) cs.surfaceContainerHigh else cs.surfaceContainerLow)
        .drawWithCache {
          // ① 右上角辉光：主色 10%（深色 16%），半径大于卡宽，落在卡内只是一片极缓的过渡，
          //    目的在于「这块面比页面亮一点」，而不是给卡上一个颜色。
          val glow =
            Brush.radialGradient(
              0f to cs.primary.copy(alpha = if (dark) 0.16f else 0.10f),
              0.55f to cs.primary.copy(alpha = if (dark) 0.05f else 0.03f),
              1f to Color.Transparent,
              center = Offset(size.width * 0.94f, -size.height * 0.12f),
              radius = size.maxDimension * 1.15f,
            )
          // ② 顶部柔光：只铺上半部分，模拟光从上方压下来。
          //    浅色下这张卡本来就接近白，柔光很弱；深色下才是玻璃感的来源。
          val sheen =
            Brush.verticalGradient(
              colors =
                listOf(
                  Color.White.copy(alpha = if (dark) 0.05f else 0.20f),
                  Color.Transparent,
                ),
              startY = 0f,
              endY = size.height * 0.62f,
            )
          onDrawBehind {
            drawRoundRect(brush = glow)
            drawRoundRect(brush = sheen)
          }
        }
        .border(1.dp, hairline, shape)
        .padding(horizontal = 20.dp, vertical = 20.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      // 启动图标本身就是一枚成品图标（自带留白与描边），再切一层 19dp 圆角并加一圈内描边，
      // 就变成现代系统的「应用磁贴」；不做投影 —— 深色下投影本来就看不见，靠边更稳。
      Box(
        modifier =
          Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(19.dp))
            .border(
              1.dp,
              if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
              RoundedCornerShape(19.dp),
            ),
      ) {
        AndroidView(
          modifier = Modifier.matchParentSize(),
          factory = { ctx ->
            ImageView(ctx).apply {
              setImageResource(R.mipmap.ic_launcher)
              scaleType = ImageView.ScaleType.CENTER_CROP
            }
          },
        )
      }

      Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
        // 中文名 + 英文名同一行，做成一枚「字标锁排」：中文是主字（headlineSmall Bold、字距收紧），
        // 英文以更小的字号、更轻的字重跟在后面，只做注音式的补充，不抢主字。
        // 两者用 **基线对齐**（alignByBaseline）而不是垂直居中 —— 字号不同时，只有基线能真正
        // 齐平；居中对齐会让英文看起来「浮起来」一两个像素，这正是廉价感的来源之一。
        Row(verticalAlignment = Alignment.Bottom) {
          Text(
            text = stringResource(id = R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alignByBaseline(),
          )
          Spacer(Modifier.width(7.dp))
          Text(
            text = stringResource(id = R.string.i18n_project_name_en),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
            // 英文名不再 uppercase：跟中文并排时，全大写会变成第二个「主字」，
            // 原始大小写才读得出它是名字而不是标签。
            color = cs.onSurfaceVariant.copy(alpha = if (dark) 0.9f else 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
          )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          AboutMetaChip(text = "v$versionName", emphasized = true)
          AboutMetaChip(text = buildType, emphasized = false)
        }
      }
    }
  }
}

/**
 * 主卡里的两枚元信息胶囊：版本号实底、构建类型描边。
 *
 * 用胶囊而不是一行 `v1.7.3 release` 文本：版本是要被「找」的信息，给它一个可被扫到的形状，
 * 比混在句子里有效；两枚一实一虚，也天然分出了主次。
 */
@Composable
private fun AboutMetaChip(
  text: String,
  emphasized: Boolean,
) {
  val cs = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(8.dp)
  Box(
    modifier =
      Modifier
        .clip(shape)
        .then(
          if (emphasized) {
            Modifier.background(cs.onSurface.copy(alpha = 0.07f))
          } else {
            Modifier.border(1.dp, cs.outlineVariant.copy(alpha = 0.75f), shape)
          },
        )
        .padding(horizontal = 9.dp, vertical = 3.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
      color = if (emphasized) cs.onSurface.copy(alpha = 0.88f) else cs.onSurfaceVariant,
      maxLines = 1,
    )
  }
}

/* ---------------- 行为层：入口列表 ---------------- */

/**
 * 行为层：四个入口，一种形态。
 *
 * 上一版这里是「两颗玻璃按钮 + 两条 hairline 状态行 + 复制胶囊」三种形状并存，视觉重量全
 * 压在按钮上反而没有主次。现在全部收敛成设置页同一套行：左图标 + 标题 + 右侧值或箭头。
 * 右侧是「值」= 状态型动作（检查更新、联系开发者），右侧是「箭头」= 会跳到别处
 * （开源许可、GitHub）—— 用位置而不是用形状区分类型，一眼就能分清。
 */
@Composable
private fun AboutActionsCard(
  versionName: String,
  checking: Boolean,
  showUpdateEntry: Boolean,
  onCheckUpdate: () -> Unit,
  onLibraries: () -> Unit,
  onGithub: () -> Unit,
  onContact: () -> Unit,
) {
  PreferenceCard {
    if (showUpdateEntry) {
      AboutRow(
        icon = Icons.Outlined.Update,
        title = "检查更新",
        value = if (checking) "正在检查…" else "当前 v$versionName",
        enabled = !checking,
        onClick = onCheckUpdate,
      )
      PreferenceDivider()
    }
    AboutRow(
      icon = Icons.Outlined.Mail,
      title = stringResource(id = R.string.i18n_about_contact_developer),
      value = DEVELOPER_EMAIL,
      onClick = onContact,
    )
    PreferenceDivider()
    AboutRow(
      icon = Icons.AutoMirrored.Outlined.Article,
      title = stringResource(id = R.string.pref_about_oss_libraries),
      showChevron = true,
      onClick = onLibraries,
    )
    PreferenceDivider()
    AboutRow(
      // 品牌按钮用 GitHub 官方 mark（单色 vector，随 tint 适配深浅主题），
      // 而不是通用的「代码」图标。
      iconPainter = painterResource(R.drawable.ic_github),
      title = "GitHub",
      showChevron = true,
      onClick = onGithub,
    )
  }
}

/**
 * 行为层的一行。
 *
 * 高度 56dp、内容左右各 16dp —— 与设置页 `Preference` 行的节奏一致，所以整页滚下来
 * 行高不会忽高忽低。图标统一 22dp、主题主色，与设置页入口同色，不额外套底板。
 */
@Composable
private fun AboutRow(
  title: String,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  iconPainter: Painter? = null,
  value: String? = null,
  showChevron: Boolean = false,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val tint = if (enabled) cs.primary else cs.primary.copy(alpha = 0.38f)
    when {
      iconPainter != null ->
        Icon(
          painter = iconPainter,
          contentDescription = null,
          modifier = Modifier.size(22.dp),
          tint = tint,
        )
      icon != null ->
        Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(22.dp),
          tint = tint,
        )
    }
    Spacer(Modifier.width(16.dp))
    // 标题带权重、值不带：Row 先量非加权子项（值/箭头由此贴右），剩下的宽度才给标题，
    // 于是「标题过长就省略、值永远靠右」，不会出现两者互相挤压或中间空出一大段。
    Text(
      text = title,
      style = MaterialTheme.typography.bodyLarge,
      color =
        if (enabled) cs.onSurface else cs.onSurface.copy(alpha = 0.45f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (value != null) {
      Spacer(Modifier.width(12.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.bodySmall,
        color = cs.outline,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (showChevron) {
      Spacer(Modifier.width(4.dp))
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = cs.outline.copy(alpha = 0.8f),
      )
    }
  }
}

/* ---------------- 信息层：设备信息 ---------------- */

/**
 * 段标题：与 [PreferenceSectionHeader] 同一套字阶与左缩进（32dp），右侧多一个文字动作。
 *
 * 复制动作放在段标题而不是卡内：整卡可点最容易误触，而复制设备信息是个「偶尔用一次」
 * 的动作，给它一个明确的、离内容远一点的位置更合适。
 */
@Composable
private fun AboutSectionHeader(
  title: String,
  actionLabel: String,
  onAction: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 24.dp, top = 16.dp, bottom = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.primary,
    )
    Spacer(Modifier.weight(1f))
    Text(
      text = actionLabel,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.outline,
      modifier =
        Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable(onClick = onAction)
          .padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

/** 一行键值：左键右值，值占满剩余宽度。 */
private data class DeviceInfoRow(
  val label: String,
  val value: String,
)

/** 一组同类信息（应用与设备 / 播放内核）。 */
private data class DeviceInfoGroup(
  val title: String,
  val rows: List<DeviceInfoRow>,
)

/**
 * 把 [collectDeviceInfo] 的 `Key: value` 原文拆成分组的展示行。
 *
 * 为什么不直接重写一份取值逻辑：那会与崩溃页的诊断串逐渐分岔（新增一项忘了同步）。
 * 这里只做「分组 + 中文键名」，值一律原样取自原文。
 * 解析不出来（格式变了）时回退成单行展示，不会白屏。
 */
private fun deviceInfoGroups(raw: String): List<DeviceInfoGroup> {
  val values =
    raw.lineSequence()
      .mapNotNull { line ->
        val separator = line.indexOf(':')
        if (separator <= 0) {
          null
        } else {
          line.take(separator).trim() to line.drop(separator + 1).trim()
        }
      }.toMap()
  if (values.isEmpty()) return emptyList()

  fun valueOf(key: String): String = values[key].orEmpty()

  val groups =
    listOf(
      DeviceInfoGroup(
        title = "应用与设备",
        rows =
          listOf(
            DeviceInfoRow("版本", valueOf("App version")),
            DeviceInfoRow("Android", valueOf("Android version")),
            DeviceInfoRow("品牌", valueOf("Device brand")),
            DeviceInfoRow("厂商", valueOf("Device manufacturer")),
            DeviceInfoRow("型号", valueOf("Device model")),
          ),
      ),
      DeviceInfoGroup(
        title = "播放内核",
        rows =
          listOf(
            DeviceInfoRow("mpv", valueOf("MPV version")),
            DeviceInfoRow("ffmpeg", valueOf("ffmpeg version")),
            DeviceInfoRow("libplacebo", valueOf("libplacebo version")),
          ),
      ),
    )

  // 空值行直接不渲染：真机上个别内核版本可能为空，
  // 留着一行「ffmpeg」右边什么都没有，比不显示更像缺陷。
  return groups
    .map { group -> group.copy(rows = group.rows.filter { it.value.isNotBlank() }) }
    .filter { it.rows.isNotEmpty() }
}

/**
 * 设备信息卡。
 *
 * 不再内嵌玻璃板：它本来就是「查数字用」的信息，压在渐变里只会让可读性变差。
 * 现在是一张普通 `surfaceContainer` 卡，分组标题用主色 85% 做弱提示，
 * 键名 55% / 值 92% —— 三级层次，不画分隔线，靠行距与对齐读。
 *
 * 键名定宽 88dp 而不是右对齐：值长短差异大（从「12 (37)」到带哈希的 mpv 版本），
 * 右对齐会把中间拉出一条很长的空白带。
 */
@Composable
private fun DeviceInfoCard(raw: String) {
  val cs = MaterialTheme.colorScheme
  val groups = remember(raw) { deviceInfoGroups(raw) }

  PreferenceCard {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
      if (groups.isEmpty()) {
        // 回退分支：解析不出键值就原文输出，宁可丑一点也不丢信息。
        Text(
          text = raw,
          style = MaterialTheme.typography.bodySmall,
          color = cs.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
      } else {
        groups.forEachIndexed { groupIndex, group ->
          if (groupIndex > 0) Spacer(Modifier.height(6.dp))
          Text(
            text = group.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.06.sp,
            color = cs.primary.copy(alpha = 0.85f),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
          )
          group.rows.forEach { row ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Text(
                text = row.label,
                style = MaterialTheme.typography.labelMedium,
                color = cs.outline,
                modifier = Modifier.width(88.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = row.value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface.copy(alpha = 0.92f),
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }
  }
}

@Suppress("DEPRECATION")
@Serializable
object LibrariesScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val libraries by produceLibraries {
      context.resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
    }
    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Text(
              text = stringResource(id = R.string.pref_about_oss_libraries),
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.primary,
            )
          },
          navigationIcon = {
            IconButton(onClick = backstack::removeLastOrNull) {
              Icon(
                imageVector = Icons.AutoMirrored.Default.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          },
        )
      },
    ) { paddingValues ->
      LibrariesContainer(
        libraries = libraries,
        modifier =
          Modifier
            .fillMaxSize()
            .padding(paddingValues),
      )
    }
  }
}

/**
 * 开发者联系邮箱。
 *
 * 与 `assets/legal/privacy_policy.html`、`user_agreement.html` 里写的必须是同一个地址 ——
 * 用户读到「可以发邮件反馈」时，应用内得有个真的能点的地方。
 */
private const val DEVELOPER_EMAIL = "i@pwnhub.net"

/* ---------------- 致谢 ---------------- */

/**
 * 一条致谢。
 *
 * 项目名与仓库地址是**专有名词 / 固定地址**，直接写在代码里、不进资源表；
 * 只有说明文字需要翻译，走 [summaryRes]。
 */
private data class Acknowledgment(
  val name: String,
  val summaryRes: Int,
  val url: String,
)

/**
 * 「关于」页列出的是**主要开源项目** —— 完整依赖清单在「开源许可」页（AboutLibraries 生成）。
 *
 * 顺序从上游往下排：直接上游 → 两个播放内核 → Emby 客户端与投屏 → 其余库。
 */
private val ACKNOWLEDGMENTS =
  listOf(
    Acknowledgment(
      name = "mpvEx",
      summaryRes = R.string.i18n_ack_mpvex_summary,
      url = "https://github.com/marlboro-advance/mpvEx",
    ),
    Acknowledgment(
      name = "mpv-android / libmpv",
      summaryRes = R.string.i18n_ack_mpv_android_summary,
      url = "https://github.com/mpv-android/mpv-android",
    ),
    Acknowledgment(
      name = "GSYVideoPlayer",
      summaryRes = R.string.i18n_ack_gsy_summary,
      url = "https://github.com/CarGuo/GSYVideoPlayer",
    ),
    Acknowledgment(
      name = "AndroidX Media3 / ExoPlayer",
      summaryRes = R.string.i18n_ack_media3_summary,
      url = "https://github.com/androidx/media",
    ),
    Acknowledgment(
      name = "DanmakuFlameMaster",
      summaryRes = R.string.i18n_ack_danmaku_summary,
      url = "https://github.com/bilibili/DanmakuFlameMaster",
    ),
    Acknowledgment(
      name = "Emby Java SDK",
      summaryRes = R.string.i18n_ack_emby_summary,
      url = "https://github.com/MediaBrowser/Emby.SDK",
    ),
    Acknowledgment(
      name = "UPnPCast",
      summaryRes = R.string.i18n_ack_upnpcast_summary,
      url = "https://github.com/yinnho/UPnPCast",
    ),
    Acknowledgment(
      name = "AboutLibraries",
      summaryRes = R.string.i18n_ack_aboutlibraries_summary,
      url = "https://github.com/mikepenz/AboutLibraries",
    ),
    Acknowledgment(
      name = "SMBJ · Sardine · Commons Net · NanoHTTPD",
      summaryRes = R.string.i18n_ack_network_summary,
      url = "https://github.com/hierynomus/smbj",
    ),
    Acknowledgment(
      name = "Telephoto",
      summaryRes = R.string.i18n_ack_telephoto_summary,
      url = "https://github.com/saket/telephoto",
    ),
    Acknowledgment(
      name = "Coil 3",
      summaryRes = R.string.i18n_ack_coil_summary,
      url = "https://github.com/coil-kt/coil",
    ),
  )

/**
 * 一行致谢：左边图标 + 项目名 / 说明，右边一枚「打开」箭头，**整行可点**。
 *
 * 箭头只是「点得开」的提示，不是独立按钮 —— 省一个触控目标，也避免误点。
 */
@Composable
private fun AcknowledgmentRow(
  ack: Acknowledgment,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = Icons.Outlined.Code,
      contentDescription = null,
      modifier = Modifier.size(24.dp),
      tint = MaterialTheme.colorScheme.primary,
    )
    Spacer(modifier = Modifier.width(16.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = ack.name,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Medium,
      )
      Text(
        text = stringResource(id = ack.summaryRes),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.outline,
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Icon(
      imageVector = Icons.AutoMirrored.Filled.OpenInNew,
      contentDescription = stringResource(id = R.string.i18n_ack_tap_to_open),
      modifier = Modifier.size(18.dp),
      tint = MaterialTheme.colorScheme.outline,
    )
  }
}
