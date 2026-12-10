package app.marlboroadvance.mpvex.ui.utils

import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/**
 * 全局页面转场的**唯一**参数出处。
 *
 * ## 为什么集中在这里
 *
 * 转场原先散在两处各写一套：`NavDisplay` 的 push / pop / 预测性返回，以及主界面
 * 底部页签的 `AnimatedContent`。两处时长、位移、缓动各不相同，用户在「页签」与
 * 「进详情页」之间来回切换时能感觉到两种手感。
 *
 * ## 参数为什么是这样
 *
 * - **位移是主要表达，明暗只是配套**：早前位移只取 2%（约 8dp），肉眼几乎看不出
 *   横向移动，观感退化成「只有明暗闪一下」。现在进入页从右侧 18% 处滑回原位
 *   （手机上约 70dp），旧页同时向左漂离 8% 并淡出 —— 两层在**横向错开**，
 *   推入的方向感由此而来。
 * - ⚠️ **错开之后才允许两层同时在场**：v4028 的叠影来自两页停在**同一位置**且都半透明，
 *   文字完全重合。现在两页横坐标始终不同（0 → -8% 与 +18% → 0），各自的缺口由对方
 *   盖住，叠加区是两块错开的画面 —— 读起来是「推进」而不是「重影」，中途也不会
 *   露出窗口底色（黑闪）。
 * - **全程不缩放**：整页做 0.97~0.98 这种非整数倍缩放，文字要重新栅格化，
 *   边缘在 300ms 里持续抖动，观感上是「闪」而不是「动」。
 * - **节奏（v4063 放慢）**：进入 320ms、无起跑延迟，退出 300ms —— 两页几乎同时结束，
 *   旧页在新页基本归位时才淡完。原来是 200ms + 40ms 延迟、退出 160ms，缓动起步即满速，
 *   一帧就跨掉大半位移，用户反馈「太快，看不清推拉的过程」。
 * - **缓动分工**：进入用 [FastOutSlowInEasing]（起止都有减速段，位移过程看得清），
 *   退出用 [LinearOutSlowInEasing]（前期淡得快，尽早让位、不留残影）。
 * - **位移比例是占窗口宽度算的**：换屏宽、折叠展开都不用改常量。
 *
 * ## 动画降级
 *
 * 系统「动画时长缩放」为 0（开发者选项或无障碍中关闭动画）时，全部返回
 * [EnterTransition.None] / [ExitTransition.None]，切换瞬时完成。判定见
 * [rememberSystemAnimationsEnabled]。
 */

/** 转场时长与位移。改这里就作用于全 App。 */
object ScreenTransitions {
  /** 进入页滑回原位并淡入走完的时长。 */
  const val ENTER_MS = 320

  /**
   * 进入页的起跑延迟。
   *
   * 0 = 点下去立刻动。原先留 40ms 是想让旧页先让开，实际观感是「按下去没反应，
   * 然后画面已经换完了」—— 与「看清推拉」正好相反。从容感应当来自时长，不是延迟。
   */
  const val ENTER_DELAY_MS = 0

  /**
   * 退出页淡出 / 漂离的时长。
   *
   * 刻意比 [ENTER_MS] 短 20ms：旧页只负责「别在新页归位前淡到透明」，
   * 留这点余量就够，再长会拖成残影。
   */
  const val EXIT_MS = 300

  /** 进入页起始横向偏移，占窗口宽度的比例。手机上约 70dp —— 看得出是「推入」。 */
  const val SLIDE_RATIO = 0.18f

  /** 退出页向左漂离的比例。只为让两页横坐标错开，不与进入页抢视线。 */
  const val EXIT_SLIDE_RATIO = 0.08f

  /** 预测性返回时当前页缩到的比例。比原先的 0.9 收敛，避免与手势叠加后夸张。 */
  const val PREDICTIVE_SCALE = 0.96f

  /**
   * 预测性返回（手指抬起后的补齐动画）时长。
   *
   * 独立于 [ENTER_MS]：这一段是跟着手指走的收尾，拉到 320ms 只会变成
   * 「手指都抬起了，画面还在慢慢动」。
   */
  const val PREDICTIVE_MS = 220
}

/** 位移像素：按窗口宽度比例换算，换屏宽、换折叠形态都不用改常量。 */
private fun slideOffset(
  width: Int,
  sign: Int,
): IntOffset = IntOffset((width * ScreenTransitions.SLIDE_RATIO * sign).roundToInt(), 0)

/** 退出页的漂离像素。比进入页小，只负责错开、不负责表达方向。 */
private fun exitSlideOffset(
  width: Int,
  sign: Int,
): IntOffset = IntOffset((width * ScreenTransitions.EXIT_SLIDE_RATIO * sign).roundToInt(), 0)

/**
 * 新页面从右侧进入（前进方向）。
 *
 * @param enabled 系统动画关闭时传 false，得到瞬时切换
 */
fun screenEnterFromRight(enabled: Boolean = true): EnterTransition =
  if (!enabled) {
    EnterTransition.None
  } else {
    fadeIn(
      tween(
        ScreenTransitions.ENTER_MS,
        delayMillis = ScreenTransitions.ENTER_DELAY_MS,
        easing = FastOutSlowInEasing,
      ),
    ) +
      slideIn(
        tween(
          ScreenTransitions.ENTER_MS,
          delayMillis = ScreenTransitions.ENTER_DELAY_MS,
          easing = FastOutSlowInEasing,
        ),
      ) { size ->
        slideOffset(size.width, +1)
      }
  }

/** 旧页面向左漂离并淡出（前进方向）。漂离量小，只为与进入页错开 —— 理由见文件顶部。 */
fun screenExitToLeft(enabled: Boolean = true): ExitTransition =
  if (!enabled) {
    ExitTransition.None
  } else {
    fadeOut(tween(ScreenTransitions.EXIT_MS, easing = LinearOutSlowInEasing)) +
      slideOut(tween(ScreenTransitions.EXIT_MS, easing = LinearOutSlowInEasing)) { size ->
        exitSlideOffset(size.width, -1)
      }
  }

/** 返回时被揭开的页面从左侧回来。 */
fun screenEnterFromLeft(enabled: Boolean = true): EnterTransition =
  if (!enabled) {
    EnterTransition.None
  } else {
    fadeIn(
      tween(
        ScreenTransitions.ENTER_MS,
        delayMillis = ScreenTransitions.ENTER_DELAY_MS,
        easing = FastOutSlowInEasing,
      ),
    ) +
      slideIn(
        tween(
          ScreenTransitions.ENTER_MS,
          delayMillis = ScreenTransitions.ENTER_DELAY_MS,
          easing = FastOutSlowInEasing,
        ),
      ) { size ->
        slideOffset(size.width, -1)
      }
  }

/** 返回时当前页向右漂离并淡出。漂离量小，只为与进入页错开 —— 理由见文件顶部。 */
fun screenExitToRight(enabled: Boolean = true): ExitTransition =
  if (!enabled) {
    ExitTransition.None
  } else {
    fadeOut(tween(ScreenTransitions.EXIT_MS, easing = LinearOutSlowInEasing)) +
      slideOut(tween(ScreenTransitions.EXIT_MS, easing = LinearOutSlowInEasing)) { size ->
        exitSlideOffset(size.width, +1)
      }
  }

/**
 * 预测性返回：被揭开的页面淡入。
 *
 * 这里不做位移 —— 手势进度本身就在推动画面，再叠一层滑动会与手指方向打架。
 */
fun predictiveBackEnter(enabled: Boolean = true): EnterTransition =
  if (!enabled) {
    EnterTransition.None
  } else {
    fadeIn(tween(ScreenTransitions.PREDICTIVE_MS, easing = FastOutSlowInEasing))
  }

/** 预测性返回：当前页随手势缩小并淡出，缩到 [ScreenTransitions.PREDICTIVE_SCALE]。 */
fun predictiveBackExit(enabled: Boolean = true): ExitTransition =
  if (!enabled) {
    ExitTransition.None
  } else {
    fadeOut(tween(ScreenTransitions.PREDICTIVE_MS, easing = FastOutSlowInEasing)) +
      scaleOut(
        animationSpec = tween(ScreenTransitions.PREDICTIVE_MS, easing = FastOutSlowInEasing),
        targetScale = ScreenTransitions.PREDICTIVE_SCALE,
        transformOrigin = TransformOrigin.Center,
      )
  }

/**
 * 系统是否允许播放动画。
 *
 * 读的是「动画时长缩放」—— 用户在开发者选项或无障碍里关掉动画后，全局切换应当瞬时完成。
 * 口径与启动页现有的同一项检查一致；只在组合时读一次，改设置后下次进入页面生效。
 */
@Composable
fun rememberSystemAnimationsEnabled(): Boolean {
  val context = LocalContext.current
  return remember(context) {
    runCatching {
      Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
      )
    }.getOrDefault(1f) > 0f
  }
}
