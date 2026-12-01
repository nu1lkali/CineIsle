package app.marlboroadvance.mpvex.ui.player.controls.components.sheets

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.presentation.components.PlayerSheet
import app.marlboroadvance.mpvex.ui.player.SleepTimerMode
import app.marlboroadvance.mpvex.ui.player.SleepTimerState
import kotlin.math.abs

/** 面板上的固定档位（分钟）。 */
private val SLEEP_TIMER_PRESETS = listOf(10, 20, 30, 45, 60, 90)

private val WHEEL_ITEM_HEIGHT = 44.dp

/**
 * 「定时关闭」面板。
 *
 * ## 版式参照音乐播放器（网易云那套），但按视频语境删减
 *
 * - 标题只是左上角一行灰字，不占视觉重心；
 * - 一张卡里解决三件事：**开关 + 上次/剩余时长**（同一行，切换不跳动）、
 *   **六档圆形时长按钮**、**居中的「自定义」**；
 * - 卡外单独一行「播完当前视频再停止」——它和时长是正交的两种停止时机，
 *   混进卡里会让人以为是一个档位；
 * - 点档位＝按该时长立即开始（不必先开开关再选），再点一次＝重新计时。
 *
 * 「自定义」展开后换成**小时 + 分钟滚轮 + 取消/确定**（对应第二张参考图），
 * 而不是弹一个输入框：滚轮在播放页这种手持、单手、半躺的场景里比键盘好用得多。
 *
 * 面板本身**不持有任何定时状态**：读的是进程级 [app.marlboroadvance.mpvex.ui.player.SleepTimerController]
 * 的快照，写的是它的方法。这样「面板关掉 / 播放页退出到后台」都不影响倒计时。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(
  timerState: SleepTimerState,
  lastSeconds: Int,
  stopAfterCurrent: Boolean,
  onStartSeconds: (Int) -> Unit,
  onCancel: () -> Unit,
  onStopAfterCurrentChange: (Boolean) -> Unit,
  onDismissRequest: () -> Unit,
) {
  var customExpanded by remember { mutableStateOf(false) }
  var customHour by remember { mutableIntStateOf((lastSeconds / 3600).coerceIn(0, 23)) }
  var customMinute by remember { mutableIntStateOf(((lastSeconds % 3600) / 60).coerceIn(0, 59)) }

  PlayerSheet(onDismissRequest) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text =
          stringResource(
            if (customExpanded) R.string.sleep_timer_custom_title else R.string.timer_title,
          ),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (customExpanded) {
        CustomDurationPicker(
          hour = customHour,
          minute = customMinute,
          onHourChange = { customHour = it },
          onMinuteChange = { customMinute = it },
          onCancel = { customExpanded = false },
          onConfirm = {
            val seconds = customHour * 3600 + customMinute * 60
            if (seconds > 0) {
              onStartSeconds(seconds)
              customExpanded = false
            }
          },
        )
      } else {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            // 开关 + 时长：一行两态（未开始＝上次定时，已开始＝剩余），切换时面板不跳动
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text =
                    stringResource(
                      when {
                        timerState.waitingForEnd -> R.string.sleep_timer_waiting_end
                        timerState.isActive -> R.string.sleep_timer_label_remaining
                        else -> R.string.sleep_timer_label_last
                      },
                    ),
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                if (!timerState.waitingForEnd) {
                  Spacer(Modifier.width(6.dp))
                  Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(4.dp))
                  Text(
                    text =
                      DateUtils.formatElapsedTime(
                        (if (timerState.isActive) timerState.remainingSeconds else lastSeconds).toLong(),
                      ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
              Switch(
                checked = timerState.isActive,
                onCheckedChange = { on ->
                  if (on) onStartSeconds(lastSeconds) else onCancel()
                },
                colors =
                  SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                  ),
              )
            }

            // 六档：圆形按钮，点一下立即按该时长开始
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              SLEEP_TIMER_PRESETS.forEach { minutes ->
                val selected =
                  timerState.mode == SleepTimerMode.Countdown &&
                    timerState.totalSeconds == minutes * 60
                Surface(
                  shape = CircleShape,
                  color =
                    if (selected) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      MaterialTheme.colorScheme.surfaceVariant
                    },
                  modifier =
                    Modifier
                      .size(46.dp)
                      .clickable { onStartSeconds(minutes * 60) },
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = minutes.toString(),
                      style = MaterialTheme.typography.bodyLarge,
                      color =
                        if (selected) {
                          MaterialTheme.colorScheme.onPrimary
                        } else {
                          MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                  }
                }
              }
            }

            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clickable { customExpanded = true }
                  .padding(vertical = 6.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = stringResource(R.string.sleep_timer_custom),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        // 播完当前再停：卡外单独一行，居中，与参考图一致
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clickable { onStopAfterCurrentChange(!stopAfterCurrent) }
              .padding(vertical = 4.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (stopAfterCurrent) {
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
          }
          Text(
            text = stringResource(R.string.sleep_timer_stop_after_current),
            style = MaterialTheme.typography.bodyMedium,
            color =
              if (stopAfterCurrent) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        }
      }
    }
  }
}

/**
 * 自定义时长：小时 + 分钟两列滚轮 + 取消/确定。
 *
 * 滚轮用 `LazyColumn` + 吸附（snap fling）自绘，不用平台的 `NumberPicker`：
 * 后者自带一套浅色分隔线与文字色，在播放器的深色面板里会显得像另一套 UI。
 */
@Composable
private fun CustomDurationPicker(
  hour: Int,
  minute: Int,
  onHourChange: (Int) -> Unit,
  onMinuteChange: (Int) -> Unit,
  onCancel: () -> Unit,
  onConfirm: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 16.dp, horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        WheelColumn(
          values = (0..23).toList(),
          selected = hour,
          label = stringResource(R.string.sleep_timer_hours),
          onSelected = onHourChange,
        )
        Spacer(Modifier.width(28.dp))
        WheelColumn(
          values = (0..59).toList(),
          selected = minute,
          label = stringResource(R.string.sleep_timer_minutes),
          onSelected = onMinuteChange,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Button(
          onClick = onCancel,
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.surfaceVariant,
              contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
          modifier =
            Modifier
              .weight(1f)
              .height(48.dp),
        ) {
          Text(stringResource(R.string.cancel))
        }
        Button(
          onClick = onConfirm,
          enabled = hour > 0 || minute > 0,
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          modifier =
            Modifier
              .weight(1f)
              .height(48.dp),
        ) {
          Text(stringResource(R.string.sleep_timer_confirm))
        }
      }
    }
  }
}

/**
 * 单列滚轮。中央那一项是**当前值**：上下各留两格 `contentPadding` 让首项正好落在中线。
 *
 * ⚠️ 中央项不能用 `firstVisibleItemIndex` 推：有 `contentPadding` 时，正好居中那一刻
 * 列表里已经有 2 个项滚到上方留白里，`firstVisibleItemIndex` 比真实值小 2。
 * 这里按「离视口中线最近的那一项」反推，滚动过程中也是对的（吸附前不会误报）。
 */
@Composable
private fun WheelColumn(
  values: List<Int>,
  selected: Int,
  label: String,
  wallHeight: Dp = WHEEL_ITEM_HEIGHT,
  onSelected: (Int) -> Unit,
) {
  val listState =
    rememberLazyListState(
      initialFirstVisibleItemIndex = values.indexOf(selected).coerceAtLeast(0),
    )
  val flingBehavior = rememberSnapFlingBehavior(listState)
  val centeredIndex by remember(listState) {
    derivedStateOf {
      val info = listState.layoutInfo
      val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
      info.visibleItemsInfo
        .minByOrNull { abs(it.offset + it.size / 2 - center) }
        ?.index
        ?: 0
    }
  }

  // 滚动时实时把中央项报上去：拖动过程中「确定」按的也是眼睛看到的那个值
  LaunchedEffect(centeredIndex) {
    values.getOrNull(centeredIndex)?.let(onSelected)
  }

  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Box {
      LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = wallHeight * 2),
        modifier =
          Modifier
            .width(84.dp)
            .height(wallHeight * 5),
      ) {
        items(values.size) { index ->
          val isCentered = index == centeredIndex
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(wallHeight),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = values[index].toString().padStart(2, '0'),
              style =
                if (isCentered) {
                  MaterialTheme.typography.headlineSmall
                } else {
                  MaterialTheme.typography.bodyMedium
                },
              color =
                if (isCentered) {
                  MaterialTheme.colorScheme.onSurface
                } else {
                  MaterialTheme.colorScheme.outline
                },
              textAlign = TextAlign.Center,
            )
          }
        }
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.outline,
    )
  }
}
