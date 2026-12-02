package app.marlboroadvance.mpvex.ui.browser.emby.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.marlboroadvance.mpvex.domain.emby.EmbyItem

/**
 * 「花絮绑定到影片」全屏对话框。
 *
 * 从媒体库长按花絮进入：上方是**目标正片**（唯一焦点，未选时是一张虚线空卡），
 * 中间是**要挂上去的花絮清单**（勾选框，默认全选，底部一行就地展开搜索追加），
 * 底部确认。整条信息链是「选正片 → 核对花絮 → 绑定」，不是两个平级搜索框对着摆。
 *
 * 为什么是「搜正片」而不是「搜花絮」：花絮名字乱、刮不出来、没有番号，让用户搜它等于没搜；
 * 但是正片有完整元数据，用户凭片名/番号一搜就中。交互重心因此放在"选哪部正片"。
 *
 * 组件只负责"选谁"，不执行合并 —— 真正的两阶段绑定（MergeVersions + 元数据回写）
 * 在 SmartMergeManager.attachExtrasToMovie 里，回调 [onConfirm] 由调用方触发。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExtraAttachSheet(
  extras: List<EmbyItem>,
  /** 搜索添加花絮：查询词 / 结果 / 加载中 */
  extraQuery: String,
  extraResults: List<EmbyItem>,
  extraSearching: Boolean,
  query: String,
  results: List<EmbyItem>,
  selectedMovie: EmbyItem?,
  loading: Boolean,
  imageUrl: (EmbyItem) -> String?,
  onExtraQueryChange: (String) -> Unit,
  onExtraSearch: () -> Unit,
  onAddExtra: (EmbyItem) -> Unit,
  onQueryChange: (String) -> Unit,
  onSearch: () -> Unit,
  onSelectMovie: (EmbyItem) -> Unit,
  onDismiss: () -> Unit,
  onConfirm: (selectedExtras: List<EmbyItem>) -> Unit,
  errorMessage: String? = null,
) {
  // 花絮默认全选（长按项，以及搜索后手动追加的），用户可取消不想绑的
  var selectedExtraIds by remember(extras) {
    mutableStateOf(extras.mapNotNull { it.Id }.toSet())
  }
  val selectedExtras = extras.filter { it.Id != null && it.Id in selectedExtraIds }
  // 花絮区的搜索框默认收起：它是一次性的补充操作，不该和「选正片」抢版面
  var extraSearchOpen by remember { mutableStateOf(false) }

  Dialog(
    onDismissRequest = onDismiss,
    // 满屏 edge-to-edge：默认的 Dialog 窗口会被系统栏裁一圈，状态栏 / 底部导航条区域
    // 露出的是下层页面。decorFitsSystemWindows = false 让窗口铺到屏幕物理边缘，Surface
    // 底色把这两条区域一起盖住；内容仍由下面的 systemBars padding 让开，不会被系统栏压住。
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false,
    ),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = MaterialTheme.colorScheme.background,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.systemBars)
          .imePadding(),
      ) {
        AttachTopBar(
          subtitle = if (selectedExtras.isEmpty()) {
            "选择要挂到正片上的花絮"
          } else {
            "${selectedExtras.size} 个花絮 · ${selectedExtras.size + 1} 个版本"
          },
          enabled = selectedMovie != null && selectedExtras.isNotEmpty(),
          onDismiss = onDismiss,
        )

        LazyColumn(
          modifier = Modifier.weight(1f),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
        ) {
          // ── 1. 目标正片 ──
          item {
            SectionLabel("目标正片")
            if (selectedMovie == null) {
              MoviePickerEmpty(
                query = query,
                loading = loading,
                onSubmit = onSearch,
                onQueryChange = onQueryChange,
              )
            } else {
              SelectedMovieCard(
                movie = selectedMovie,
                imageUrl = imageUrl,
                onClear = { onSelectMovie(selectedMovie) },
              )
            }
          }

          // 选了正片之后，搜索框收成一行「换一部」，避免正文和搜索框来回抢焦点
          if (selectedMovie != null) {
            item {
              SearchRow(
                value = query,
                placeholder = "搜别的片名 / 番号换一部正片",
                loading = loading,
                onSubmit = onSearch,
                onValueChange = onQueryChange,
                modifier = Modifier.padding(top = 8.dp),
              )
            }
          }

          if (loading) {
            item { ThinProgress(Modifier.padding(top = 8.dp)) }
          }

          errorMessage?.let { message ->
            item {
              NoticeLine(
                text = message,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 10.dp),
              )
            }
          }

          // 正片候选：只在"没有选定 / 正在换"时占版面
          if (results.isNotEmpty() && selectedMovie == null) {
            item { SectionLabel("候选正片") }
            items(results, key = { "movie:" + (it.Id ?: it.Name ?: "") }) { movie ->
              MovieCandidateRow(
                movie = movie,
                imageUrl = imageUrl,
                onClick = { onSelectMovie(movie) },
              )
            }
          } else if (results.isEmpty() && !loading && query.isNotBlank() && selectedMovie == null) {
            item {
              NoticeLine(
                text = "没有找到可绑定的正片（已是多版本的条目不能作为正片）",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
              )
            }
          }

          // ── 2. 花絮清单 ──
          item {
            Spacer(Modifier.height(20.dp))
            SectionLabel(
              title = "要挂上去的花絮",
              trailing = if (extras.isEmpty()) null else "${selectedExtras.size}/${extras.size}",
            )
          }

          if (extras.isEmpty()) {
            item {
              NoticeLine(
                text = "还没有花絮，点下面的按钮搜索添加",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            item {
              ExtraListCard(
                extras = extras,
                selectedIds = selectedExtraIds,
                imageUrl = imageUrl,
                extraSearchOpen = extraSearchOpen,
                extraQuery = extraQuery,
                extraResults = extraResults,
                extraSearching = extraSearching,
                onToggle = { id ->
                  selectedExtraIds =
                    if (id in selectedExtraIds) selectedExtraIds - id else selectedExtraIds + id
                },
                onToggleSearch = { extraSearchOpen = !extraSearchOpen },
                onExtraQueryChange = onExtraQueryChange,
                onExtraSearch = onExtraSearch,
                onAddExtra = onAddExtra,
              )
            }
          }

          // ── 3. 一条克制的说明 ──
          item {
            NoticeLine(
              text = "花絮需与正片同属一个媒体库，否则会留在原库；名称与详情沿用正片",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              icon = true,
              modifier = Modifier.padding(top = 16.dp),
            )
          }
        }

        AttachBottomBar(
          selectedExtras = selectedExtras,
          selectedMovie = selectedMovie,
          loading = loading,
          onDismiss = onDismiss,
          onConfirm = { onConfirm(selectedExtras) },
        )
      }
    }
  }
}

// ══════════════════════════════════════════════════════════════════════
// 顶栏 / 底栏
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun AttachTopBar(
  subtitle: String,
  enabled: Boolean,
  onDismiss: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 20.dp, top = 12.dp, end = 12.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        "绑定花絮到影片",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        subtitle,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp),
      )
    }
    Surface(
      onClick = onDismiss,
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier = Modifier.size(36.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          Icons.Filled.Close,
          contentDescription = "关闭",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun AttachBottomBar(
  selectedExtras: List<EmbyItem>,
  selectedMovie: EmbyItem?,
  loading: Boolean,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier.weight(1f).height(48.dp),
      ) {
        Text("取消", style = MaterialTheme.typography.labelLarge)
      }
      val ready = selectedMovie != null && selectedExtras.isNotEmpty() && !loading
      Button(
        onClick = onConfirm,
        enabled = ready,
        modifier = Modifier.weight(1.7f).height(48.dp),
      ) {
        if (loading) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Text(
            when {
              selectedMovie == null -> "请先选择正片"
              selectedExtras.isEmpty() -> "请至少勾选一个花絮"
              else -> "绑定 ${selectedExtras.size} 个花絮"
            },
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

// ══════════════════════════════════════════════════════════════════════
// 目标正片
// ══════════════════════════════════════════════════════════════════════

/**
 * 还没选正片时的空态卡：虚线边框 + 一个搜索框。
 *
 * 这里把「搜索正片」直接做进空态里，而不是让用户在空卡和搜索框之间来回找 ——
 * 当前页唯一的任务就是选一部正片。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoviePickerEmpty(
  query: String,
  loading: Boolean,
  onSubmit: () -> Unit,
  onQueryChange: (String) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .border(
        width = 1.dp,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
        shape = RoundedCornerShape(16.dp),
      )
      .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.04f))
      .padding(14.dp),
  ) {
    Text(
      "选一部正片作为目标",
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
    )
    Text(
      "花絮会作为额外版本挂到它下面，名称与详情沿用它的",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(top = 2.dp),
    )
    SearchRow(
      value = query,
      placeholder = "片名 / 番号 / ItemId",
      loading = loading,
      onSubmit = onSubmit,
      onValueChange = onQueryChange,
      modifier = Modifier.padding(top = 10.dp),
    )
  }
}

/** 已选正片：全宽卡，封面大一些，明确"这就是目标"。 */
@Composable
private fun SelectedMovieCard(
  movie: EmbyItem,
  imageUrl: (EmbyItem) -> String?,
  onClear: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      EmbyImage(
        url = imageUrl(movie),
        contentDescription = null,
        modifier = Modifier
          .size(width = 52.dp, height = 74.dp)
          .clip(RoundedCornerShape(10.dp)),
      )
      Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Text(
          movie.Name ?: "未命名",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        val meta = listOfNotNull(
          movie.ProductionYear?.toString(),
          movie.ProviderIds.values.firstOrNull()?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (meta.isNotBlank()) {
          Text(
            meta,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 3.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(
          modifier = Modifier.padding(top = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            Icons.Filled.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(13.dp),
          )
          Text(
            "已设为目标",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
          )
        }
      }
      Surface(
        onClick = onClear,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.size(30.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.Filled.Close,
            contentDescription = "取消选择",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp),
          )
        }
      }
    }
  }
}

/** 正片候选行：轻量列表项，点一下即设为目标（不常驻、不勾选，避免和花絮的勾选语义混淆）。 */
@Composable
private fun MovieCandidateRow(
  movie: EmbyItem,
  imageUrl: (EmbyItem) -> String?,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = Color.Transparent,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      EmbyImage(
        url = imageUrl(movie),
        contentDescription = null,
        modifier = Modifier
          .size(width = 42.dp, height = 60.dp)
          .clip(RoundedCornerShape(8.dp)),
      )
      Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Text(
          movie.Name ?: "未命名",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        val meta = listOfNotNull(
          movie.ProductionYear?.toString(),
          movie.ProviderIds.values.firstOrNull()?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (meta.isNotBlank()) {
          Text(
            meta,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Text(
        "设为目标",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

// ══════════════════════════════════════════════════════════════════════
// 花絮清单
// ══════════════════════════════════════════════════════════════════════

/**
 * 花絮清单卡：一张卡包住所有花絮，行与行之间用细分割线，选中行底色提起。
 *
 * 以前每行一张独立 Card 再叠 Checkbox，视觉上是一排"小方块"；现在合成一张表，
 * 勾选状态靠左侧勾选框 + 行底色表达，长名单滚动时不会觉得碎。
 */
@Composable
private fun ExtraListCard(
  extras: List<EmbyItem>,
  selectedIds: Set<String>,
  imageUrl: (EmbyItem) -> String?,
  extraSearchOpen: Boolean,
  extraQuery: String,
  extraResults: List<EmbyItem>,
  extraSearching: Boolean,
  onToggle: (String) -> Unit,
  onToggleSearch: () -> Unit,
  onExtraQueryChange: (String) -> Unit,
  onExtraSearch: () -> Unit,
  onAddExtra: (EmbyItem) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.animateContentSize()) {
      extras.forEachIndexed { index, extra ->
        val id = extra.Id
        val checked = id != null && id in selectedIds
        if (index > 0) {
          HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            modifier = Modifier.padding(start = 52.dp),
          )
        }
        ExtraRow(
          item = extra,
          imageUrl = imageUrl,
          checked = checked,
          onClick = { if (id != null) onToggle(id) },
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
      ExtraSearchFooter(
        open = extraSearchOpen,
        query = extraQuery,
        results = extraResults,
        searching = extraSearching,
        alreadyAdded = extras.mapNotNull { it.Id }.toSet(),
        onToggleSearch = onToggleSearch,
        onQueryChange = onExtraQueryChange,
        onSearch = onExtraSearch,
        onAddExtra = onAddExtra,
      )
    }
  }
}

@Composable
private fun ExtraRow(
  item: EmbyItem,
  imageUrl: (EmbyItem) -> String?,
  checked: Boolean,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .background(
        if (checked) {
          MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)
        } else {
          Color.Transparent
        },
      )
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    CheckMark(checked = checked)
    Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
      Text(
        item.Name ?: item.Path?.substringAfterLast('/')?.substringAfterLast('\\') ?: "花絮",
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = if (checked) {
          MaterialTheme.colorScheme.onSurface
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
      )
    }
    EmbyImage(
      url = imageUrl(item),
      contentDescription = null,
      modifier = Modifier
        .padding(start = 10.dp)
        .size(width = 42.dp, height = 26.dp)
        .clip(RoundedCornerShape(5.dp)),
    )
  }
}

/** 自绘勾选框：Material 的 Checkbox 自带 48dp 触控区，在紧凑清单里会把行撑很高。 */
@Composable
private fun CheckMark(checked: Boolean) {
  val color = if (checked) {
    MaterialTheme.colorScheme.primary
  } else {
    MaterialTheme.colorScheme.outline
  }
  Box(
    modifier = Modifier
      .size(20.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(if (checked) color else Color.Transparent)
      .border(1.5.dp, color, RoundedCornerShape(6.dp)),
    contentAlignment = Alignment.Center,
  ) {
    if (checked) {
      Icon(
        Icons.Filled.Check,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.size(14.dp),
      )
    }
  }
}

/**
 * 清单卡底部：默认只是一行「＋ 搜索添加其他花絮」，点开才展开输入框与结果。
 *
 * 这样花絮区在常态下只占"清单本身 + 一行入口"，不会像以前那样和正片搜索框
 * 平级并列、各占一坨，让人分不清先做哪一步。
 */
@Composable
private fun ExtraSearchFooter(
  open: Boolean,
  query: String,
  results: List<EmbyItem>,
  searching: Boolean,
  alreadyAdded: Set<String>,
  onToggleSearch: () -> Unit,
  onQueryChange: (String) -> Unit,
  onSearch: () -> Unit,
  onAddExtra: (EmbyItem) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onToggleSearch)
        .padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        Icons.Filled.Add,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(16.dp),
      )
      Text(
        "搜索添加其他花絮",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp).weight(1f),
      )
        Text(
          if (open) "收起" else "",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    AnimatedVisibility(visible = open) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        SearchRow(
          value = query,
          placeholder = "搜索花絮：片名 / 文件名",
          loading = searching,
          onSubmit = onSearch,
          onValueChange = onQueryChange,
        )
        if (searching) ThinProgress(Modifier.padding(top = 8.dp))
        if (results.isNotEmpty()) {
          // ⚠️ 这里**不能**再套 LazyColumn：本组件整体已经在父级 LazyColumn 的一个 item 里，
          //    同方向嵌套滚动会让高度测量无解（RuntimeException: Vertically scrollable
          //    component was measured with an infinity maximum height）。结果条数有上限
          //    （搜索 limit 40），直接 forEach 铺开即可，滚动交给外层。
          Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            results.forEach { cand ->
              val sid = cand.Id
              val already = sid != null && sid in alreadyAdded
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable(enabled = !already) { onAddExtra(cand) }
                  .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                EmbyImage(
                  url = null,
                  contentDescription = null,
                  modifier = Modifier
                    .size(width = 38.dp, height = 24.dp)
                    .clip(RoundedCornerShape(5.dp)),
                )
                Text(
                  cand.Name
                    ?: cand.Path?.substringAfterLast('/')?.substringAfterLast('\\')
                    ?: "花絮",
                  style = MaterialTheme.typography.bodySmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  color = if (already) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  } else {
                    MaterialTheme.colorScheme.onSurface
                  },
                  modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                )
                if (already) {
                  Text(
                    "已添加",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  Icon(
                    Icons.Filled.Add,
                    contentDescription = "添加",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        } else if (!searching && query.isNotBlank()) {
          Text(
            "没有匹配的花絮",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
          )
        }
      }
    }
  }
}

// ══════════════════════════════════════════════════════════════════════
// 公共小件
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun SectionLabel(
  title: String,
  trailing: String? = null,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      title,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.weight(1f),
    )
    if (!trailing.isNullOrBlank()) {
      Text(
        trailing,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** 圆角搜索行：无边框描边，靠底色区分层级，比 OutlinedTextField 轻盈。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchRow(
  value: String,
  placeholder: String,
  loading: Boolean,
  onSubmit: () -> Unit,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    TextField(
      value = value,
      onValueChange = onValueChange,
      modifier = Modifier.weight(1f),
      singleLine = true,
      textStyle = MaterialTheme.typography.bodyMedium,
      placeholder = {
        Text(
          placeholder,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      leadingIcon = {
        Icon(
          Icons.Filled.Search,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      },
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      keyboardActions = KeyboardActions(onSearch = { if (!loading) onSubmit() }),
      shape = RoundedCornerShape(12.dp),
      colors = TextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
      ),
    )
    Surface(
      onClick = onSubmit,
      enabled = !loading && value.isNotBlank(),
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      modifier = Modifier.height(52.dp),
    ) {
      Box(modifier = Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
        Text("搜索", style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
private fun ThinProgress(modifier: Modifier = Modifier) {
  LinearProgressIndicator(
    modifier = modifier
      .fillMaxWidth()
      .height(2.dp)
      .clip(RoundedCornerShape(1.dp)),
    color = MaterialTheme.colorScheme.primary,
    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
  )
}

/** 一行说明 / 错误：图标 + 文字，不再用整块 errorContainer 底色压场。 */
@Composable
private fun NoticeLine(
  text: String,
  tint: Color,
  modifier: Modifier = Modifier,
  icon: Boolean = false,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top,
  ) {
    if (icon) {
      Icon(
        Icons.Outlined.Info,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.padding(top = 1.dp).size(13.dp),
      )
      Spacer(Modifier.width(6.dp))
    }
    Text(
      text,
      style = MaterialTheme.typography.labelSmall,
      color = tint,
      modifier = Modifier.weight(1f),
    )
  }
}
