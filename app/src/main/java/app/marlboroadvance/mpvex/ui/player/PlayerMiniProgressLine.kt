package app.marlboroadvance.mpvex.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.ui.player.engine.PlayerLib
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import java.util.Locale

/**
 * 底边迷你进度条的触摸高度。
 *
 * 可见的线只有 2dp —— 那是给眼睛看的，手指根本捏不住。可拖的那一段是这 28dp：
 * 从底边往上算的一整条透明热区，落在里面就按「拖进度」处理。
 */
private val TOUCH_HEIGHT = 28.dp

/** 常态线高。2dp 是「看得见但不抢画面」的上限，再粗就成控件了。 */
private val LINE_HEIGHT = 2.dp

/** 拖动时加粗一档：手指压在底边时能看出「抓住了」。 */
private val LINE_HEIGHT_DRAGGING = 3.dp

/**
 * 已播部分：取自应用主色（藕紫）的低饱和变体。
 *
 * 不用纯白 —— 白线在亮画面上会「发光」、在暗画面上又像条划痕；带一点色相的
 * 中低调子更像品牌的一部分，也更耐看。这里刻意写死而不是取 `MaterialTheme`：
 * 播放器叠加层不吃主题色（浅色主题的紫在视频上会糊掉）。
 */
private val PLAYED_COLOR = Color(0xFFC79BE6)

/**
 * 未播部分：同一色相压到 20% 透明。
 *
 * 与已播段保持同色相，只做明暗差 —— 两种颜色的进度条会显得廉价，
 * 单色相才是各家播放器的通行做法。
 */
private val TRACK_COLOR = PLAYED_COLOR.copy(alpha = 0.20f)

/**
 * 时间提示的竖直偏移：从屏幕正中往上让出 10% 屏高。
 *
 * 拖进度时手指一定压在底边，提示如果贴着底边就会被手背整个挡住 ——
 * 放正中又容易压住字幕和画面主体。向上让一截既离开手指、也不落在字幕带。
 */
private const val HINT_VERTICAL_BIAS = 0.10f

/**
 * 单击定位后时间提示的停留时长（毫秒）。
 *
 * 太短看不清、太长压画面；1100ms 足够读完「跳到 12:34」，又不会让人以为卡住了。
 * 拖动路径不受这个值影响：拖动期间提示一直显示，松手才淡出。
 */
private const val TAP_HINT_DURATION_MS = 1100L

/**
 * 控件收起时贴在屏幕最底边的**迷你进度条**（可拖动）。
 *
 * ## 为什么需要它
 *
 * 控件收起后，屏幕上只剩左下角那组上一条 / 下一条悬浮按钮 —— 播到哪儿了完全看不到。
 * 想确认进度只能点一下屏幕把控制条呼出来、看一眼、再等它自动收起。这条 2dp 的线
 * 把「读到进度」的成本降到零：它不占画面、不抢内容，只是把播放位置一直画在底边上。
 *
 * ## 可点、可拖
 *
 * 底边全宽都落在这 28dp 热区里，两种手势分工：
 *
 * - 一按一抬（没有位移）→ 直接跳到按压位置（帧精确），并短暂显示目标时间；
 * - 横向移动超过触摸阈值 → 认作拖动，`change.consume()` 之后整串手势归它。
 *
 * 单击**不再**顺便唤出控制条：控制条收起时，这条线就是进度界面本身，
 * 「点哪儿跳哪儿」才是它该有的语义。控制条展开后本组件整体不显示，
 * 那时底边的单击仍由 `GestureHandler` 处理（收起控制条），两者不冲突。
 *
 * ## 拖动口径与底部 seekbar 完全一致
 *
 * `beginSeekPause` → 逐帧 `scrubTo` → 松手 `commitScrubSeek` + `endSeekPause`。
 * 三件事都不能省：
 * - `beginSeekPause` 幂等，每帧调无副作用，但漏调会让拖动期间视频继续跑、松手跳回；
 * - `scrubTo` 自己负责「首次立即预览、持续拖动只合并、停手 300ms 补预览」，
 *   所以这里每帧直接调，不需要再写节流；
 * - 松手必须 `commitScrubSeek`（帧精确落点），否则停在最后一次预览的关键帧上。
 *
 * 单击走的是同一套四步，只是这四步在同一个事件里连续执行完 —— 点完即精确落点。
 *
 * ⚠️ 暂停/恢复一律交给 ViewModel 记账，这里**不许**自己记 `wasPaused` —— 那是
 * StateFlow 的异步快照，连续拖两次会把「本来暂停」读错，松手后视频停住不动。
 *
 * ## 时间提示为什么在屏幕中部
 *
 * 手指始终压在底边，贴底的时间提示必然被手背遮住；跟着手指横向移动又会左右乱飘、
 * 读的时候眼睛还要追着跑。所以在屏幕中部偏上固定一块时间胶囊 —— 手指不动、视线不动，
 * 只把「拖到哪儿了」这一个数看清楚。控件层的其它提示（手势反馈）在顶部，
 * 而控件收起时那一层本来就不可见，两者不会叠在一起。
 *
 * ## 显隐规则
 *
 * 设置里开启（默认）、控制条已收起、未锁屏、无弹窗、时长已知时才出现；**拖动期间强制可见**，
 * 免得刚好这时控件状态一变，条子在手指底下淡出。不依赖队列：单文件播放时
 * 那组悬浮按钮本来就不显示，而「看不到进度」的痛点恰恰在这时候最强。
 *
 * 关掉设置后不只是不画线：底边的触摸热区一并撤掉，否则「看不见却能点、能拖」更难理解。
 */
@Composable
fun PlayerMiniProgressLine(
  viewModel: PlayerViewModel,
  modifier: Modifier = Modifier,
) {
  val playerPreferences = koinInject<PlayerPreferences>()
  val enabled by playerPreferences.showMiniProgressLine.collectAsState()
  val controlsShown by viewModel.controlsShown.collectAsState()
  val locked by viewModel.areControlsLocked.collectAsState()
  val sheet by viewModel.sheetShown.collectAsState()
  val scrubTarget by viewModel.scrubTargetSec.collectAsState()
  val precisePosition by viewModel.precisePosition.collectAsState()
  val preciseDuration by viewModel.preciseDuration.collectAsState()
  val duration by PlayerLib.propInt["duration"].collectAsState()

  // 拖动中用户指的位置（0~1）；null = 没在拖
  var dragFraction by remember { mutableStateOf<Float?>(null) }
  // 单击定位后的短时提示（0~1）；null = 不在提示期
  var tapHintFraction by remember { mutableStateOf<Float?>(null) }
  // 连点同一位置时浮点值不变，光靠它做 key 不会重启计时 —— 用序号强制刷新
  var tapHintSeq by remember { mutableIntStateOf(0) }
  // 提示文字单独留一份：松手后 dragFraction 立刻归 null，但淡出动画还要把读数画完，
  // 直接读 dragFraction 会让最后一帧闪成 0:00。
  var hintFraction by remember { mutableStateOf(0f) }
  val dragging = dragFraction != null

  // 单击定位后的提示只停留一小会儿：够看清跳到哪儿，又不至于长期压画面
  LaunchedEffect(tapHintSeq) {
    if (tapHintSeq > 0 && tapHintFraction != null) {
      delay(TAP_HINT_DURATION_MS)
      tapHintFraction = null
    }
  }

  val rawDuration = if (preciseDuration > 0f) preciseDuration else duration?.toFloat() ?: 0f
  val position = scrubTarget?.toFloat() ?: precisePosition
  // 时长报得比位置还短时（.mts / MPEG-TS 的已知现象），抬到「位置 + 1 秒」而不是让进度倒挂
  val safeDuration =
    when {
      rawDuration <= 0f -> 0f
      position > rawDuration + 1f -> position + 1f
      else -> rawDuration
    }
  val playedFraction =
    if (safeDuration > 0f) (position / safeDuration).coerceIn(0f, 1f) else 0f
  // 拖动时直接用手指位置，不跟 mpv 读数：预览 seek 落的是关键帧，读数会比目标早一个 GOP
  val shownFraction = dragFraction ?: playedFraction

  AnimatedVisibility(
    // 设置里关掉就整条不出现 —— 连同底边那 28dp 热区一起收走，
    // 那时画面底部的单击语义恢复为「唤出控制条」。
    visible =
      enabled &&
        (dragging || (!controlsShown && !locked && sheet == Sheets.None && safeDuration > 0f)),
    enter = fadeIn(tween(180)),
    exit = fadeOut(tween(180)),
    modifier = modifier,
  ) {
    // 全屏容器：底边放触摸热区与线，中部放时间提示。
    // 除热区外没有任何 pointerInput，触摸照常穿透给下层 GestureHandler。
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      // ── 时间提示：屏幕中部偏上，固定不动（拖动期间常显，单击定位后停留约 1 秒）──
      AnimatedVisibility(
        visible = dragging || tapHintFraction != null,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(140)),
        modifier =
          Modifier
            .align(Alignment.Center)
            .offset(y = -(maxHeight * HINT_VERTICAL_BIAS)),
      ) {
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(12.dp))
              .background(Color.Black.copy(alpha = 0.68f))
              .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
          Text(
            text =
              formatClock((dragFraction ?: tapHintFraction ?: hintFraction) * safeDuration) +
                "  /  " + formatClock(safeDuration),
            color = Color.White,
            fontSize = 16.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
          )
        }
      }

      // ── 底边热区 + 进度线 ──
      Box(
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(TOUCH_HEIGHT)
            .pointerInput(safeDuration) {
              val trackWidth = size.width.toFloat().coerceAtLeast(1f)
              fun fractionAt(x: Float) = (x / trackWidth).coerceIn(0f, 1f)
              fun seekTo(fraction: Float) = (fraction * safeDuration).toInt()

              detectHorizontalDragGestures(
                onDragStart = { offset ->
                  if (safeDuration <= 0f) return@detectHorizontalDragGestures
                  viewModel.beginSeekPause()
                  val fraction = fractionAt(offset.x)
                  dragFraction = fraction
                  hintFraction = fraction
                  viewModel.scrubTo(seekTo(fraction))
                },
                onHorizontalDrag = { change, _ ->
                  // 认领整串手势：不消费会被下层的横向快进手势再读一遍，两边同时改进度
                  change.consume()
                  val fraction = fractionAt(change.position.x)
                  dragFraction = fraction
                  hintFraction = fraction
                  viewModel.scrubTo(seekTo(fraction))
                },
                onDragEnd = {
                  if (dragFraction != null) {
                    // 松手补一次帧精确落点，再幂等撤销「这次 seek 自己打上的暂停」
                    viewModel.commitScrubSeek()
                    viewModel.endSeekPause()
                  }
                  dragFraction = null
                },
                onDragCancel = {
                  if (dragFraction != null) {
                    viewModel.commitScrubSeek()
                    viewModel.endSeekPause()
                  }
                  dragFraction = null
                },
              )
            }
            // 单击（没有位移）= 跳到该位置。放在单独的 pointerInput 里：
            // 拖动一旦消费事件，tap 检测会自动取消，两者不会互相误触发。
            //
            // 走的仍是「暂停 → 预览 → 收尾 → 恢复」四步，只是挤在同一个事件里同步做完：
            // 点完立刻帧精确落点。tap 的 pointerInput 另开一份热区宽度，不与拖动共享作用域。
            .pointerInput(safeDuration) {
              val trackWidth = size.width.toFloat().coerceAtLeast(1f)
              detectTapGestures(
                onTap = { offset ->
                  if (safeDuration <= 0f) return@detectTapGestures
                  val fraction = (offset.x / trackWidth).coerceIn(0f, 1f)
                  val target = (fraction * safeDuration).toInt()
                  hintFraction = fraction
                  tapHintFraction = fraction
                  tapHintSeq += 1
                  viewModel.beginSeekPause()
                  viewModel.scrubTo(target)
                  viewModel.commitScrubSeek()
                  viewModel.endSeekPause()
                },
              )
            },
        contentAlignment = Alignment.BottomStart,
      ) {
        // 线：贴底，不圆角（贴到屏幕边缘的圆角会露出两个缺口）
        val lineHeight = if (dragging) LINE_HEIGHT_DRAGGING else LINE_HEIGHT
        Box(
          modifier =
            Modifier
              .align(Alignment.BottomStart)
              .fillMaxWidth()
              .height(lineHeight)
              .background(TRACK_COLOR),
        ) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth(shownFraction)
                .height(lineHeight)
                .background(PLAYED_COLOR),
          )
        }
      }
    }
  }
}

/**
 * 秒 → `m:ss` / `h:mm:ss`。
 *
 * 不复用进度条那两个计时器：它们接受负值（-1 表示未知）并且带倒计时翻转，
 * 这里只处理「已知的绝对秒数」，语义单一。
 */
private fun formatClock(seconds: Float): String {
  if (seconds <= 0f) return "0:00"
  val total = seconds.toLong()
  val h = total / 3600
  val m = (total % 3600) / 60
  val s = total % 60
  return if (h > 0) {
    String.format(Locale.US, "%d:%02d:%02d", h, m, s)
  } else {
    String.format(Locale.US, "%d:%02d", m, s)
  }
}
