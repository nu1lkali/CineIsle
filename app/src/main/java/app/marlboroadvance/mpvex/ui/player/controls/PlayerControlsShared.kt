package app.marlboroadvance.mpvex.ui.player.controls

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOn
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ShuffleOn
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Timer
import app.marlboroadvance.mpvex.dlna.CastPayload
import app.marlboroadvance.mpvex.dlna.DlnaCastManager
import androidx.compose.ui.draw.rotate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
// 偏好读值用项目自定义扩展（preference 的 receiver），与上面 Compose 那个并存：
// 一个作用于 StateFlow，一个作用于 Preference<T>，同名不同 receiver。
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import org.koin.compose.koinInject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.PlayerButton
import app.marlboroadvance.mpvex.preferences.getPlayerButtonLabel
import app.marlboroadvance.mpvex.ui.browser.emby.EmbyPlayerActions
import app.marlboroadvance.mpvex.ui.browser.emby.components.FavoriteHeartIcon
import app.marlboroadvance.mpvex.ui.player.DislikeControlsButton
import app.marlboroadvance.mpvex.ui.player.DislikePlayerActions
import app.marlboroadvance.mpvex.ui.player.Panels
import app.marlboroadvance.mpvex.ui.player.PlayerActivity
import app.marlboroadvance.mpvex.ui.player.PlayerViewModel
import app.marlboroadvance.mpvex.ui.player.Sheets
import app.marlboroadvance.mpvex.ui.player.SleepTimerController
import app.marlboroadvance.mpvex.ui.player.VideoAspect
import app.marlboroadvance.mpvex.ui.player.controls.components.ControlsButton
import app.marlboroadvance.mpvex.ui.player.controls.components.LocalPlayerButtonLabel
import app.marlboroadvance.mpvex.ui.player.controls.components.CurrentChapter
import app.marlboroadvance.mpvex.ui.player.controls.components.PlayerControlGlassBorder
import app.marlboroadvance.mpvex.ui.player.controls.components.PlayerControlGlassFill
import app.marlboroadvance.mpvex.ui.player.controls.components.SkipEpisodeIcon
import app.marlboroadvance.mpvex.ui.theme.controlColor
import app.marlboroadvance.mpvex.ui.theme.spacing
import dev.vivvvek.seeker.Segment
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 播放队列序号（如「3/12」）的蓝色圆角角标。
 *
 * 原来只是把序号当普通蓝字排在最左边，和后面的片名贴在一起不好区分；
 * 包成实心蓝底 + onPrimary 文字的胶囊后，序号本身成为一个独立视觉块。
 */
@Composable
fun PlaylistIndexBadge(text: String) {
  Surface(
    shape = RoundedCornerShape(50),
    color = MaterialTheme.colorScheme.primary,
    contentColor = MaterialTheme.colorScheme.onPrimary,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      fontFamily = FontFamily.Monospace,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
    )
  }
}

/**
 * 定时关闭剩余时间的**短**格式（控件条胶囊用）。
 *
 * 与面板里那个「剩余 29:59」不是一个口径：胶囊宽度有限，所以
 * 一小时以内只给 `mm:ss`，超过一小时才升到 `h:mm:ss`（不会出现 `00:29:59` 这种占位）。
 * 用等宽字体渲染，秒数跳动时宽度不变 ⇒ 旁边的按钮不会跟着抖。
 */
private fun formatSleepTimerRemaining(seconds: Int): String {
  val total = seconds.coerceAtLeast(0)
  val hours = total / 3600
  val minutes = (total % 3600) / 60
  val secs = total % 60
  return if (hours > 0) {
    String.format("%d:%02d:%02d", hours, minutes, secs)
  } else {
    String.format("%02d:%02d", minutes, secs)
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RenderPlayerButton(
  button: PlayerButton,
  chapters: List<Segment>,
  currentChapter: Int?,
  isPortrait: Boolean,
  isSpeedNonOne: Boolean,
  currentZoom: Float,
  aspect: VideoAspect,
  mediaTitle: String?,
  hideBackground: Boolean,
  decoder: app.marlboroadvance.mpvex.ui.player.Decoder,
  playbackSpeed: Float,
  onBackPress: () -> Unit,
  onOpenSheet: (Sheets) -> Unit,
  onOpenPanel: (Panels) -> Unit,
  viewModel: PlayerViewModel,
  activity: PlayerActivity,
  buttonSize: Dp = 40.dp,
  /**
   * 长按「不喜欢」按钮 → 请求弹备注框。
   *
   * 为什么用回调而不是按钮自己弹：弹框需要 `Dialog` 宿主，而按钮渲染在
   * 控制条的 `when` 分支里，那一层拿不到宿主的 `remember` 状态。
   * 传 null ⇒ 长按无反应（单击仍可用），不会崩。
   */
  onDislikeRemarkRequest: (() -> Unit)? = null,
  /** 名称气泡朝下显示（顶栏那一排必须为 true，否则气泡被屏幕顶部裁掉）。 */
  labelBelow: Boolean = false,
) {
  val clickEvent = LocalPlayerButtonsClickEvent.current
  // 名称气泡的文案来源：PlayerButton 的多语言标签，经 CompositionLocal 下发给 ControlsButton。
  // 包住整个 when ⇒ 20 多个分支不用各自传一遍 label，将来加按钮也不会漏。
  CompositionLocalProvider(
    LocalPlayerButtonLabel provides getPlayerButtonLabel(button),
  ) {
  when (button) {
    PlayerButton.BACK_ARROW -> {
      ControlsButton(
        icon = Icons.AutoMirrored.Default.ArrowBack,
        onClick = onBackPress,
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.VIDEO_TITLE -> {
      val playlistModeEnabled = viewModel.hasPlaylistSupport()

      Surface(
        modifier =
          Modifier
            .height(buttonSize)
            .widthIn(max = 220.dp)
            .clip(RoundedCornerShape(50))
            .clickable(
              enabled = playlistModeEnabled,
              onClick = {
                clickEvent()
                onOpenSheet(Sheets.Playlist)
              },
            ),
        shape = RoundedCornerShape(50),
        color =
          if (hideBackground) {
            Color.Transparent
          } else {
            PlayerControlGlassFill
          },
        contentColor = controlColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border =
          if (hideBackground) {
            null
          } else {
            BorderStroke(
              1.dp,
              PlayerControlGlassBorder,
            )
          },
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
          modifier =
            Modifier.padding(
              horizontal = MaterialTheme.spacing.medium,
              vertical = MaterialTheme.spacing.small,
            ),
        ) {
          viewModel.getPlaylistInfo()?.let { playlistInfo ->
            PlaylistIndexBadge(text = playlistInfo)
            Text(
              text = Typography.bullet.toString(),
              textAlign = TextAlign.Center,
              style = MaterialTheme.typography.bodyMedium,
              maxLines = 1,
              color = controlColor,
              overflow = TextOverflow.Clip,
            )
          }
          Text(
            text = mediaTitle ?: "",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            color = controlColor,
            modifier = Modifier.weight(1f, fill = false),
          )
        }
      }
    }

    PlayerButton.BOOKMARKS_CHAPTERS -> {
      if (chapters.isNotEmpty()) {
        ControlsButton(
          Icons.Default.Bookmarks,
          onClick = { onOpenSheet(Sheets.Chapters) },
          color = controlColor,
          modifier = Modifier.size(buttonSize),
        )
      }
    }

    PlayerButton.PLAYBACK_SPEED -> {
      if (isSpeedNonOne) {
        Surface(
          shape = CircleShape,
          color = if (hideBackground) Color.Transparent else PlayerControlGlassFill,
          contentColor = controlColor,
          tonalElevation = 0.dp,
          shadowElevation = 0.dp,
          border = if (hideBackground) null else BorderStroke(
            1.dp,
            PlayerControlGlassBorder,
          ),
          modifier = Modifier
            .height(buttonSize)
            .clip(CircleShape)
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = ripple(bounded = true),
              onClick = {
                clickEvent()
                onOpenSheet(Sheets.PlaybackSpeed)
              },
            ),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
            modifier = Modifier.padding(
              horizontal = MaterialTheme.spacing.small,
              vertical = MaterialTheme.spacing.small,
            ),
          ) {
            Icon(
              imageVector = Icons.Default.Speed,
              contentDescription = stringResource(R.string.player_control_playback_speed),
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = String.format("%.2fx", playbackSpeed),
              maxLines = 1,
              style = MaterialTheme.typography.bodyMedium,
              fontFamily = FontFamily.Monospace,
            )
          }
        }
      } else {
        ControlsButton(
          icon = Icons.Default.Speed,
          onClick = { onOpenSheet(Sheets.PlaybackSpeed) },
          color = controlColor,
          modifier = Modifier.size(buttonSize),
        )
      }
    }

    PlayerButton.DECODER -> {
      val decoderPreferences =
        koinInject<app.marlboroadvance.mpvex.preferences.DecoderPreferences>()
      Surface(
        shape = CircleShape,
        color =
          if (hideBackground) {
            Color.Transparent
          } else {
            PlayerControlGlassFill
          },
        contentColor = controlColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border =
          if (hideBackground) {
            null
          } else {
            BorderStroke(
              1.dp,
              PlayerControlGlassBorder,
            )
          },
        modifier = Modifier
          .height(buttonSize)
          .clip(CircleShape)
          .combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(bounded = true),
            // 单击即换档：排障时最常动的就是这一项，先开面板再选一步太慢。
            // 顺序为 自动 → HW+ → HW → SW → 自动（见 DecoderSwitcher.CYCLE）。
            onClick = {
              clickEvent()
              app.marlboroadvance.mpvex.ui.player.DecoderSwitcher.apply(
                app.marlboroadvance.mpvex.ui.player.DecoderSwitcher.next(decoder),
                decoderPreferences,
              )
            },
            // 长按保留完整面板：循环里没收录 AutoCopy 等取值，需要时仍要能进去选。
            onLongClick = {
              clickEvent()
              onOpenSheet(Sheets.Decoders)
            },
          ),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .padding(
                horizontal = MaterialTheme.spacing.medium,
                vertical = MaterialTheme.spacing.small,
              ),
        ) {
          Text(
            text = decoder.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
          )
        }
      }
    }

    PlayerButton.SCREEN_ROTATION -> {
      ControlsButton(
        icon = Icons.Default.ScreenRotation,
        onClick = viewModel::cycleScreenRotations,
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.FRAME_NAVIGATION -> {
      val isExpanded by viewModel.isFrameNavigationExpanded.collectAsState()
      val isSnapshotLoading by viewModel.isSnapshotLoading.collectAsState()
      val context = LocalContext.current

      AnimatedContent(
        targetState = isExpanded,
        transitionSpec = {
          (fadeIn(animationSpec = tween(200)) + expandHorizontally(animationSpec = tween(250)))
            .togetherWith(fadeOut(animationSpec = tween(200)) + shrinkHorizontally(animationSpec = tween(250)))
            .using(SizeTransform(clip = false))
        },
        label = "FrameNavExpandCollapse",
      ) { expanded ->
        if (expanded) {
          Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = PlayerControlGlassFill,
            border = if (hideBackground) null else BorderStroke(1.dp, PlayerControlGlassBorder),
            modifier = Modifier.height(buttonSize),
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(2.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 4.dp),
            ) {
              // Previous frame button
              Surface(
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier
                  .size(buttonSize - 4.dp)
                  .clip(CircleShape)
                  .clickable(onClick = {
                    viewModel.frameStepBackward()
                    viewModel.resetFrameNavigationTimer()
                  }),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Default.FastRewind,
                    contentDescription = stringResource(R.string.player_control_previous_frame),
                    tint = controlColor,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }

              // Camera / Loading button
              if (isSnapshotLoading) {
                Surface(
                  shape = CircleShape,
                  color = PlayerControlGlassFill,
                  border = BorderStroke(1.dp, PlayerControlGlassBorder),
                  modifier = Modifier.size(buttonSize - 4.dp),
                ) {
                  Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(16.dp),
                      strokeWidth = 2.dp,
                      color = controlColor,
                    )
                  }
                }
              } else {
                @OptIn(ExperimentalFoundationApi::class)
                Surface(
                  shape = CircleShape,
                  color = PlayerControlGlassFill,
                  border = BorderStroke(1.dp, PlayerControlGlassBorder),
                  modifier = Modifier
                    .size(buttonSize - 4.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                      onClick = {
                        viewModel.takeSnapshot(context)
                        viewModel.resetFrameNavigationTimer()
                      },
                      onLongClick = { onOpenSheet(Sheets.FrameNavigation) },
                    ),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Default.CameraAlt,
                      contentDescription = stringResource(R.string.player_control_take_screenshot),
                      tint = controlColor,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
              }

              // Next frame button
              Surface(
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier
                  .size(buttonSize - 4.dp)
                  .clip(CircleShape)
                  .clickable(onClick = {
                    viewModel.frameStepForward()
                    viewModel.resetFrameNavigationTimer()
                  }),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Default.FastForward,
                    contentDescription = stringResource(R.string.player_control_next_frame),
                    tint = controlColor,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
          }
        } else {
          // Collapsed: Show camera icon button
          ControlsButton(
            icon = Icons.Default.Camera,
            onClick = viewModel::toggleFrameNavigationExpanded,
            onLongClick = { onOpenSheet(Sheets.FrameNavigation) },
            color = controlColor,
            modifier = Modifier.size(buttonSize),
          )
        }
      }
    }

    PlayerButton.VIDEO_ZOOM -> {
      if (kotlin.math.abs(currentZoom) >= 0.005f) {
        @OptIn(ExperimentalFoundationApi::class)
        Surface(
          shape = CircleShape,
          color = if (hideBackground) Color.Transparent else PlayerControlGlassFill,
          contentColor = controlColor,
          tonalElevation = 0.dp,
          shadowElevation = 0.dp,
          border = if (hideBackground) null else BorderStroke(
            1.dp,
            PlayerControlGlassBorder,
          ),
          modifier = Modifier
            .height(buttonSize)
            .clip(CircleShape)
            .combinedClickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = ripple(bounded = true),
              onClick = {
                clickEvent()
                onOpenSheet(Sheets.VideoZoom)
              },
              onLongClick = {
                clickEvent()
                viewModel.resetVideoZoom()
              },
            ),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
            modifier = Modifier.padding(
              horizontal = MaterialTheme.spacing.small,
              vertical = MaterialTheme.spacing.small,
            ),
          ) {
            Icon(
              imageVector = Icons.Default.ZoomIn,
              contentDescription = stringResource(R.string.player_control_video_zoom),
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = String.format("%.0f%%", currentZoom * 100),
              maxLines = 1,
              style = MaterialTheme.typography.bodyMedium,
              fontFamily = FontFamily.Monospace,
            )
          }
        }
      } else {
        ControlsButton(
          Icons.Default.ZoomIn,
          onClick = {
            clickEvent()
            onOpenSheet(Sheets.VideoZoom)
          },
          onLongClick = { viewModel.resetVideoZoom() },
          color = controlColor,
          modifier = Modifier.size(buttonSize),
        )
      }
    }

    PlayerButton.PICTURE_IN_PICTURE -> {
      ControlsButton(
        Icons.Default.PictureInPictureAlt,
        onClick = { activity.enterPipModeHidingOverlay() },
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.ASPECT_RATIO -> {
      ControlsButton(
        icon =
          when (aspect) {
            VideoAspect.Fit -> Icons.Default.AspectRatio
            VideoAspect.Stretch -> Icons.Default.ZoomOutMap
            VideoAspect.Crop -> Icons.Default.FitScreen
          },
        onClick = {
          when (aspect) {
            VideoAspect.Fit -> viewModel.changeVideoAspect(VideoAspect.Stretch)
            VideoAspect.Stretch -> viewModel.changeVideoAspect(VideoAspect.Crop)
            VideoAspect.Crop -> viewModel.changeVideoAspect(VideoAspect.Fit)
          }
        },
        onLongClick = { onOpenSheet(Sheets.AspectRatios) },
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.LOCK_CONTROLS -> {
      ControlsButton(
        Icons.Default.LockOpen,
        onClick = viewModel::lockControls,
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.AUDIO_TRACK -> {
      ControlsButton(
        Icons.Default.Audiotrack,
        onClick = { onOpenSheet(Sheets.AudioTracks) },
        onLongClick = { onOpenPanel(Panels.AudioDelay) },
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.SUBTITLES -> {
      ControlsButton(
        Icons.Default.Subtitles,
        onClick = { onOpenSheet(Sheets.SubtitleTracks) },
        onLongClick = { onOpenPanel(Panels.SubtitleDelay) },
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    // 字幕时间线：一键打开「按台词定位」面板（竖屏抽屉 / 横屏右侧悬浮）。
    // 与上一颗分家的理由见 [PlayerButton.SUBTITLE_TIMELINE] 的注释。
    PlayerButton.SUBTITLE_TIMELINE -> {
      ControlsButton(
        Icons.Default.FormatListNumbered,
        onClick = { onOpenSheet(Sheets.SubtitleTimeline) },
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.MORE_OPTIONS -> {
      ControlsButton(
        Icons.Default.MoreVert,
        onClick = { onOpenSheet(Sheets.More) },
        onLongClick = { onOpenPanel(Panels.VideoFilters) },
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.CURRENT_CHAPTER -> {
      if (isPortrait) {
      } else {
        AnimatedVisibility(
          chapters.getOrNull(currentChapter ?: 0) != null,
          enter = fadeIn(),
          exit = fadeOut(),
        ) {
          chapters.getOrNull(currentChapter ?: 0)?.let { chapter ->
            CurrentChapter(
              chapter = chapter,
              onClick = { onOpenSheet(Sheets.Chapters) },
            )
          }
        }
      }
    }

    PlayerButton.VIDEO_ROTATE -> {
      // 四态（0/90/180/270）：转过即高亮，并在图标右下角挂一个小角度角标。
      // 长按直接复位 —— 「转歪了想一键还原」比连点三次的路径顺得多。
      val rotation by viewModel.rotation.collectAsState()
      val rotateColor = if (rotation.isRotated) MaterialTheme.colorScheme.primary else controlColor
      @OptIn(ExperimentalFoundationApi::class)
      Surface(
        shape = CircleShape,
        color = if (hideBackground) Color.Transparent else PlayerControlGlassFill,
        border = if (hideBackground) null else BorderStroke(1.dp, PlayerControlGlassBorder),
        modifier = Modifier
          .size(buttonSize)
          .clip(CircleShape)
          .combinedClickable(
            onClick = viewModel::rotateScreenCw,
            onLongClick = { viewModel.resetScreenRotation(showUpdate = true) },
          ),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Outlined.RotateRight,
            contentDescription = stringResource(R.string.btn_label_rotate_video),
            tint = rotateColor,
            modifier = Modifier
              .padding(MaterialTheme.spacing.small)
              .size(20.dp),
          )
          // 角标只在转过之后出现，且贴在按钮右下角内侧 —— 它是**叠加**在同一个
          // 按钮里，不占控件条宽度，因此不会引起其它按钮重排（布局跳动）。
          if (rotation.isRotated) {
            Text(
              text = "${rotation.degrees}°",
              style = MaterialTheme.typography.labelSmall,
              color = rotateColor,
              maxLines = 1,
              modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 2.dp, bottom = 1.dp),
            )
          }
        }
      }
    }

    PlayerButton.REPEAT_MODE -> {
      val repeatMode by viewModel.repeatMode.collectAsState()
      val icon = when (repeatMode) {
        app.marlboroadvance.mpvex.ui.player.RepeatMode.OFF -> Icons.Default.Repeat
        app.marlboroadvance.mpvex.ui.player.RepeatMode.ONE -> Icons.Default.RepeatOne
        app.marlboroadvance.mpvex.ui.player.RepeatMode.ALL -> Icons.Default.RepeatOn
      }
      ControlsButton(
        icon = icon,
        onClick = viewModel::cycleRepeatMode,
        color = if (hideBackground) {
          when (repeatMode) {
            app.marlboroadvance.mpvex.ui.player.RepeatMode.OFF -> controlColor
            else -> MaterialTheme.colorScheme.primary
          }
        } else {
          when (repeatMode) {
            app.marlboroadvance.mpvex.ui.player.RepeatMode.OFF -> controlColor
            else -> MaterialTheme.colorScheme.primary
          }
        },
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.CUSTOM_SKIP -> {
      val playerPreferences = org.koin.compose.koinInject<app.marlboroadvance.mpvex.preferences.PlayerPreferences>()
      ControlsButton(
        icon = Icons.Default.FastForward,
        onClick = { viewModel.seekBy(playerPreferences.customSkipDuration.get()) },
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.SHUFFLE -> {
      // Only show shuffle button if there's a playlist (more than one video)
      if (viewModel.hasPlaylistSupport()) {
        val shuffleEnabled by viewModel.shuffleEnabled.collectAsState()
        ControlsButton(
          icon = if (shuffleEnabled) Icons.Default.ShuffleOn else Icons.Default.Shuffle,
          onClick = viewModel::toggleShuffle,
          color = if (hideBackground) {
            if (shuffleEnabled) MaterialTheme.colorScheme.primary else controlColor
          } else {
            if (shuffleEnabled) MaterialTheme.colorScheme.primary else controlColor
          },
          modifier = Modifier.size(buttonSize),
        )
      }
    }

    PlayerButton.MIRROR -> {
      val isMirrored by viewModel.isMirrored.collectAsState()
      ControlsButton(
        icon = Icons.Default.Flip,
        onClick = viewModel::toggleMirroring,
        color = if (hideBackground) {
          if (isMirrored) MaterialTheme.colorScheme.primary else controlColor
        } else {
          if (isMirrored) MaterialTheme.colorScheme.primary else controlColor
        },
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.VERTICAL_FLIP -> {
      val isVerticalFlipped by viewModel.isVerticalFlipped.collectAsState()
      val vFlipColor = if (hideBackground) {
        if (isVerticalFlipped) MaterialTheme.colorScheme.primary else controlColor
      } else {
        if (isVerticalFlipped) MaterialTheme.colorScheme.primary else controlColor
      }
      Surface(
        shape = CircleShape,
        color = if (hideBackground) Color.Transparent else PlayerControlGlassFill,
        contentColor = vFlipColor,
        border = if (hideBackground) null else BorderStroke(1.dp, PlayerControlGlassBorder),
        modifier = Modifier
          .size(buttonSize)
          .clip(CircleShape)
          .clickable(onClick = viewModel::toggleVerticalFlip),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Default.Flip,
            contentDescription = stringResource(R.string.player_control_vertical_flip),
            tint = vFlipColor,
            modifier = Modifier
              .padding(MaterialTheme.spacing.small)
              .size(20.dp)
              .rotate(90f),
          )
        }
      }
    }

    PlayerButton.AB_LOOP -> {
      val isExpanded by viewModel.isABLoopExpanded.collectAsState()
      val loopA by viewModel.abLoopA.collectAsState()
      val loopB by viewModel.abLoopB.collectAsState()

      AnimatedContent(
        targetState = isExpanded,
        transitionSpec = {
          (fadeIn(animationSpec = tween(200)) + expandHorizontally(animationSpec = tween(250)))
            .togetherWith(fadeOut(animationSpec = tween(200)) + shrinkHorizontally(animationSpec = tween(250)))
            .using(SizeTransform(clip = false))
        },
        label = "ABLoopExpandCollapse",
      ) { expanded ->
        if (expanded) {
          Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = PlayerControlGlassFill,
            border = if (hideBackground) null else BorderStroke(1.dp, PlayerControlGlassBorder),
            modifier = Modifier.height(buttonSize),
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(2.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 4.dp),
            ) {
              // Point A Button - always transparent background
              Surface(
                shape = CircleShape,
                color = if (loopA != null) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent,
                modifier = Modifier
                  .height(buttonSize - 4.dp)
                  .widthIn(min = buttonSize - 4.dp)
                  .clip(CircleShape)
                  .clickable(onClick = { viewModel.setLoopA() }),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = if (loopA != null) viewModel.formatTimestamp(loopA!!) else "A",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Monospace,
                    color = if (loopA != null) {
                      MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                      controlColor
                    },
                    modifier = Modifier.padding(horizontal = if (loopA != null) 8.dp else 0.dp),
                  )
                }
              }

              // Clear/Close Button - always has background
              Surface(
                shape = CircleShape,
                color = PlayerControlGlassFill,
                border = BorderStroke(1.dp, PlayerControlGlassBorder),
                modifier = Modifier
                  .size(buttonSize - 4.dp)
                  .clip(CircleShape)
                  .clickable(onClick = {
                    viewModel.clearABLoop()
                    viewModel.toggleABLoopExpanded()
                  }),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.player_control_clear_loop),
                    // 玻璃按钮压在视频上 ⇒ 固定用控件层的纯白；
                    // 用主题色的话浅色主题下这颗叉会变成近黑色，直接看不清。
                    tint = controlColor,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }

              // Point B Button - always transparent background
              Surface(
                shape = CircleShape,
                color = if (loopB != null) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent,
                modifier = Modifier
                  .height(buttonSize - 4.dp)
                  .widthIn(min = buttonSize - 4.dp)
                  .clip(CircleShape)
                  .clickable(onClick = { viewModel.setLoopB() }),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = if (loopB != null) viewModel.formatTimestamp(loopB!!) else "B",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Monospace,
                    color = if (loopB != null) {
                      MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                      controlColor
                    },
                    modifier = Modifier.padding(horizontal = if (loopB != null) 8.dp else 0.dp),
                  )
                }
              }
            }
          }
        } else {
          // Collapsed: Show Autorenew icon
          Surface(
            shape = CircleShape,
            color = if (hideBackground) Color.Transparent else PlayerControlGlassFill,
            border = if (hideBackground) null else BorderStroke(1.dp, PlayerControlGlassBorder),
            modifier = Modifier
              .size(buttonSize)
              .clip(CircleShape)
              .clickable(onClick = viewModel::toggleABLoopExpanded),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Outlined.Autorenew,
                contentDescription = stringResource(R.string.player_control_ab_loop),
                tint = if (loopA != null && loopB != null) {
                  MaterialTheme.colorScheme.primary
                } else {
                  controlColor
                },
                modifier = Modifier.size(24.dp),
              )
            }
          }
        }
      }
    }

    PlayerButton.BACKGROUND_PLAYBACK -> {
      ControlsButton(
        icon = Icons.Default.Headset,
        onClick = { activity.triggerBackgroundPlayback() },
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    // 定时关闭：未开始时是一颗普通圆钮；一旦开始就变成「图标 + 剩余时间」的胶囊。
    //
    // 为什么快照成胶囊而不是在圆钮上挂角标：剩余时间是**最长 7 个字符**的
    // `h:mm:ss`，塞进 40dp 圆钮只能缩到看不清；而定时器一旦开着，用户最想知道的
    // 就是「还剩多久」，这个值比图标本身重要。宽度变化只在「开 ↔ 关」时发生，
    // 秒级跳动只换字符不换宽度（等宽字体）。
    PlayerButton.SLEEP_TIMER -> {
      val sleepTimer = koinInject<SleepTimerController>()
      val timerState by sleepTimer.state.collectAsState()
      val sleepTint = if (timerState.isActive) MaterialTheme.colorScheme.primary else controlColor
      val badge =
        when {
          timerState.waitingForEnd -> stringResource(R.string.sleep_timer_badge_end)
          timerState.isActive -> formatSleepTimerRemaining(timerState.remainingSeconds)
          else -> null
        }
      if (badge == null) {
        ControlsButton(
          icon = Icons.Outlined.Timer,
          onClick = { onOpenSheet(Sheets.SleepTimer) },
          color = controlColor,
          modifier = Modifier.size(buttonSize),
        )
      } else {
        Surface(
          shape = RoundedCornerShape(50),
          color = if (hideBackground) Color.Transparent else PlayerControlGlassFill,
          border = if (hideBackground) null else BorderStroke(1.dp, PlayerControlGlassBorder),
          modifier = Modifier
            .height(buttonSize)
            .widthIn(min = buttonSize)
            .clip(RoundedCornerShape(50))
            // 定时进行中：点开面板改时长，长按直接取消 —— 睡前不想看面板，
            // 摸到按钮长按一下就关了，比「点开 → 关开关 → 收起」少两步。
            .combinedClickable(
              onClick = {
                clickEvent()
                onOpenSheet(Sheets.SleepTimer)
              },
              onLongClick = {
                clickEvent()
                sleepTimer.cancel()
                android.widget.Toast
                  .makeText(
                    activity,
                    activity.getString(R.string.toast_sleep_timer_cancelled),
                    android.widget.Toast.LENGTH_SHORT,
                  )
                  .show()
              },
            ),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.small),
          ) {
            Icon(
              imageVector = Icons.Outlined.Timer,
              contentDescription = stringResource(R.string.btn_label_sleep_timer),
              tint = sleepTint,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = badge,
              maxLines = 1,
              style = MaterialTheme.typography.bodyMedium,
              fontFamily = FontFamily.Monospace,
              color = sleepTint,
            )
          }
        }
      }
    }

    PlayerButton.PREVIOUS -> {
      // 只在真正有播放队列时出现；首尾自动置灰（循环模式下首尾可用）
      val enabled = activity.hasPrevious()
      if (enabled || activity.hasPlaylistItems()) {
        // 弧边三角 + 按下滑入动画：计数递增一次就重放一次（见 SkipEpisodeIcon）
        var press by remember { mutableStateOf(0) }
        ControlsButton(
          onClick = {
            press++
            activity.playPrevious()
          },
          color = controlColor,
          modifier = Modifier.size(buttonSize),
          enabled = enabled,
          iconContent = { tint ->
            SkipEpisodeIcon(
              forward = false,
              pressTick = press,
              tint = tint,
              contentDescription = stringResource(R.string.player_control_previous),
              modifier = Modifier.fillMaxSize(),
            )
          },
        )
      }
    }

    PlayerButton.NEXT -> {
      val enabled = activity.hasNext()
      if (enabled || activity.hasPlaylistItems()) {
        var press by remember { mutableStateOf(0) }
        ControlsButton(
          onClick = {
            press++
            activity.playNext()
          },
          color = controlColor,
          modifier = Modifier.size(buttonSize),
          enabled = enabled,
          iconContent = { tint ->
            SkipEpisodeIcon(
              forward = true,
              pressTick = press,
              tint = tint,
              contentDescription = stringResource(R.string.player_control_next),
              modifier = Modifier.fillMaxSize(),
            )
          },
        )
      }
    }

    PlayerButton.EMBY_FAVORITE -> {
      // ⚠️ 这里**只**画收藏键。网速曾经被塞进这个槽位「当收藏键的兄弟」，
      // 于是它跟着按钮布局走：收藏键换到哪个簇、网速就跟到哪个簇；
      // 用户把收藏键关掉，网速直接消失。那是把一条**读数**绑在**操作**上。
      // 现在它归 [PlayerStatusIndicators] 那条状态行管，与控件布局彻底解耦。
      EmbyFavoritePlayerButton(
        hideBackground = hideBackground,
        buttonSize = buttonSize,
      )
    }

    PlayerButton.DISLIKE -> {
      // 设置里关掉「播放器按钮」⇒ 整个按钮不渲染（而不是置灰：
      // 用户主动关掉的东西还留在那儿置灰，只会让他以为开关没生效）。
      // ⚠️ 偏好读值要用项目自定义的 `Preference<T>.collectAsState()`
      // （preferences.preference 包里），不是 Compose 那个 ——
      // 后者的 receiver 是 StateFlow，作用在 Preference 上编译不过，
      // 且报 "receiver type mismatch" 很难看出是选错了扩展。
      val browserPrefs = koinInject<app.marlboroadvance.mpvex.preferences.BrowserPreferences>()
      val showDislike = browserPrefs.dislikeShowInPlayerControls.collectAsState().value
      if (showDislike) {
        val isMarked by DislikePlayerActions.isMarked.collectAsState()
        DislikeControlsButton(
          isMarked = isMarked,
          onToggle = DislikePlayerActions::toggle,
          onLongPress = { onDislikeRemarkRequest?.invoke() },
          buttonSize = buttonSize,
          controlColorValue = controlColor,
        )
      }
    }

    PlayerButton.CAST -> {
      val dlna = org.koin.compose.koinInject<DlnaCastManager>()
      ControlsButton(
        icon = Icons.Outlined.Cast,
        onClick = {
          val uri = activity.getCurrentPlayingUri()
          if (uri != null) {
            dlna.pendingPayload = CastPayload(uri, activity.getTitleForControls())
          } else {
            dlna.pendingPayload = null
          }
          onOpenSheet(Sheets.Cast)
        },
        color = controlColor,
        modifier = Modifier.size(buttonSize),
      )
    }

    PlayerButton.NONE -> { /* Do nothing */
    }
  }
  }
}

/**
 * 播放页的 Emby 收藏按钮。
 *
 * 状态来自 [EmbyPlayerActions]：非 Emby 播放时整个按钮不渲染，
 * 请求进行中置灰防重复点击。
 *
 * 收藏动效移植自 AlistClientN 的 `tiktok_player_page.dart` 里的 `_HeartBtn`：
 * - 弹跳：520ms 内 easeOutCubic 冲到 1.35 倍，再用 easeOutBack 回落 1.0（带回弹过冲）；
 * - 星光：只有「收藏」时喷出，一圈红色光环 + 8 颗金色四角星沿半径扩散并淡出；
 * - 收藏后的红心用径向渐变（浅红 → 深红）并带一圈红色外发光；
 * - 收藏成功时给一次轻触反馈。
 */
@Composable
internal fun EmbyFavoritePlayerButton(
  hideBackground: Boolean,
  buttonSize: Dp,
) {
  val isEmby by EmbyPlayerActions.isEmbyPlayback.collectAsState()
  if (!isEmby) return

  val isFavorite by EmbyPlayerActions.isFavorite.collectAsState()
  val isToggling by EmbyPlayerActions.isToggling.collectAsState()
  val messageFlow = EmbyPlayerActions.message

  val interactionSource = remember { MutableInteractionSource() }

  val surfaceColor =
    if (hideBackground) Color.Transparent else PlayerControlGlassFill
  val border =
    if (hideBackground) {
      null
    } else {
      BorderStroke(1.dp, PlayerControlGlassBorder)
    }
  val idleColor = controlColor

  Box(modifier = Modifier.size(buttonSize), contentAlignment = Alignment.Center) {
    // 圆形底 + 点击：水波纹只在这一层里裁剪，星光要能溢出到按钮之外
    Box(
      modifier =
        Modifier
          .matchParentSize()
          .clip(CircleShape)
          .background(surfaceColor)
          .then(if (border != null) Modifier.border(border, CircleShape) else Modifier)
          .clickable(
            enabled = !isToggling,
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = EmbyPlayerActions::toggleFavorite,
          ),
    )

    // 弹跳 + 星光 + 红心渐变，与详情页共用同一实现（状态驱动，故点击需乐观更新）
    FavoriteHeartIcon(
      isFavorite = isFavorite,
      isToggling = isToggling,
      idleColor = idleColor,
    )
  }

  // 失败 / 未登录等提示统一弹 Toast
  val context = LocalContext.current
  LaunchedEffect(Unit) {
    messageFlow.collect { message ->
      android.widget.Toast
        .makeText(context, message, android.widget.Toast.LENGTH_SHORT)
        .show()
    }
  }
}
