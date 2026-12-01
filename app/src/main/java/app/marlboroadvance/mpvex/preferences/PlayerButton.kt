package app.marlboroadvance.mpvex.preferences

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Segment
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Camera
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.HeartBroken
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Segment
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Headset
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import app.marlboroadvance.mpvex.R

/**
 * Represents a customizable button in the player controls.
 * Now includes an icon for the preference UI.
 */
enum class PlayerButton(
  val icon: ImageVector,
) {
  BACK_ARROW(Icons.AutoMirrored.Outlined.ArrowBack),
  VIDEO_TITLE(Icons.Outlined.Title),
  BOOKMARKS_CHAPTERS(Icons.Outlined.Bookmarks),
  PLAYBACK_SPEED(Icons.Outlined.Speed),
  DECODER(Icons.Outlined.Memory),
  SCREEN_ROTATION(Icons.Outlined.ScreenRotation),
  /**
   * 画面旋转（顺时针 90° 步进），用于修正拍摄方向颠倒 / 侧躺的片子。
   *
   * ⚠️ 图标必须与 [SCREEN_ROTATION] 区分：那个是「屏幕方向」（横 / 竖屏），
   * 这个是「画面本身」。两者都叫「旋转」时并排出现只能靠猜，所以本项用
   * [Icons.Outlined.RotateRight]（带箭头的顺时针转角），屏幕方向保持 ScreenRotation。
   *
   * 位置紧跟在 [SCREEN_ROTATION] 之后、[FRAME_NAVIGATION] 之前，而不是塞到末尾 ——
   * 数组顺序就是设置页按钮池的展示顺序，同类项挨着才找得到。
   */
  VIDEO_ROTATE(Icons.Outlined.RotateRight),
  FRAME_NAVIGATION(Icons.Outlined.Camera),
  VIDEO_ZOOM(Icons.Outlined.ZoomIn),
  PICTURE_IN_PICTURE(Icons.Outlined.PictureInPictureAlt),
  ASPECT_RATIO(Icons.Outlined.AspectRatio),
  LOCK_CONTROLS(Icons.Outlined.LockOpen),
  AUDIO_TRACK(Icons.Outlined.Audiotrack),
  SUBTITLES(Icons.Outlined.Subtitles),
  /**
   * 字幕时间线（按台词定位）。与 [SUBTITLES] 分开是刻意的：
   * 字幕面板管「挂哪条轨」，时间线管「按台词跳」，两件事的使用时机完全不同。
   * 图标用「编号列表」——时间线就是一句一行、前面带序号。
   */
  SUBTITLE_TIMELINE(Icons.Outlined.FormatListNumbered),
  MORE_OPTIONS(Icons.Outlined.MoreVert),
  CURRENT_CHAPTER(Icons.Outlined.Bookmarks), // <-- CHANGED ICON
  REPEAT_MODE(Icons.Outlined.Repeat),
  SHUFFLE(Icons.Outlined.Shuffle),
  MIRROR(Icons.Outlined.Flip),
  VERTICAL_FLIP(Icons.Outlined.Flip),
  AB_LOOP(Icons.Outlined.Autorenew),
  CUSTOM_SKIP(Icons.Outlined.FastForward),
  BACKGROUND_PLAYBACK(Icons.Outlined.Headset),
  /**
   * 定时关闭（睡眠定时）。
   *
   * 放在 [BACKGROUND_PLAYBACK] 之后：这一带都是「放着别管」类行为（后台播放 / 定时停止），
   * 与前后「切集 / 收藏」这类即时操作分开。
   *
   * 图标用闹钟（[Icons.Outlined.Timer]）而不是月亮：月亮在这个项目里已经表示
   * 「夜间模式音量均衡」，同一个图标指两件事会让人先想到设置。
   */
  SLEEP_TIMER(Icons.Outlined.Timer),
  PREVIOUS(Icons.Outlined.SkipPrevious),
  NEXT(Icons.Outlined.SkipNext),
  EMBY_FAVORITE(Icons.Outlined.FavoriteBorder),
  /**
   * 「标记为不喜欢」。空心的**心碎**，已标记时换成实心 + 转红。
   *
   * ⚠️ 原先是「拇指向下」，反馈**看不懂** —— 中文语境里它先被读成
   * 「点踩 / 差评」，而这里是「我不想再看到这部」，与收藏（心形）是一对。
   */
  DISLIKE(Icons.Outlined.HeartBroken),
  CAST(Icons.Outlined.Cast),
  NONE(Icons.Outlined.Bookmarks),
}

/**
 * A list of all buttons that the user can choose from in the customization menu.
 * Excludes NONE (placeholder) and constant buttons (BACK_ARROW, VIDEO_TITLE).
 */
val allPlayerButtons =
  PlayerButton.values().filter {
    it != PlayerButton.NONE &&
      it != PlayerButton.BACK_ARROW &&
      it != PlayerButton.VIDEO_TITLE
  }

/**
 * Gets the human-readable label for a player button.
 */
@Composable
fun getPlayerButtonLabel(button: PlayerButton): String =
  when (button) {
    PlayerButton.BACK_ARROW -> stringResource(R.string.btn_label_back)
    PlayerButton.VIDEO_TITLE -> stringResource(R.string.btn_label_title)
    PlayerButton.BOOKMARKS_CHAPTERS -> stringResource(R.string.btn_label_bookmarks)
    PlayerButton.PLAYBACK_SPEED -> stringResource(R.string.btn_label_speed)
    PlayerButton.DECODER -> stringResource(R.string.btn_label_decoder)
    PlayerButton.SCREEN_ROTATION -> stringResource(R.string.btn_label_rotation)
    PlayerButton.VIDEO_ROTATE -> stringResource(R.string.btn_label_rotate_video)
    PlayerButton.FRAME_NAVIGATION -> stringResource(R.string.btn_label_frame_nav)
    PlayerButton.VIDEO_ZOOM -> stringResource(R.string.btn_label_zoom)
    PlayerButton.PICTURE_IN_PICTURE -> stringResource(R.string.btn_label_pip)
    PlayerButton.ASPECT_RATIO -> stringResource(R.string.btn_label_aspect)
    PlayerButton.LOCK_CONTROLS -> stringResource(R.string.btn_label_lock)
    PlayerButton.AUDIO_TRACK -> stringResource(R.string.btn_label_audio)
    PlayerButton.SUBTITLES -> stringResource(R.string.btn_label_subtitles)
    PlayerButton.SUBTITLE_TIMELINE -> stringResource(R.string.btn_label_subtitle_timeline)
    PlayerButton.MORE_OPTIONS -> stringResource(R.string.btn_label_more)
    PlayerButton.CURRENT_CHAPTER -> stringResource(R.string.btn_label_chapter)
    PlayerButton.REPEAT_MODE -> stringResource(R.string.btn_label_repeat_mode)
    PlayerButton.SHUFFLE -> stringResource(R.string.btn_label_shuffle)
    PlayerButton.MIRROR -> stringResource(R.string.btn_label_mirror)
    PlayerButton.VERTICAL_FLIP -> stringResource(R.string.btn_label_vflip)
    PlayerButton.AB_LOOP -> stringResource(R.string.btn_label_ab_loop)
    PlayerButton.CUSTOM_SKIP -> stringResource(R.string.btn_label_custom_skip)
    PlayerButton.BACKGROUND_PLAYBACK -> stringResource(R.string.btn_label_bg_playback)
    PlayerButton.SLEEP_TIMER -> stringResource(R.string.btn_label_sleep_timer)
    PlayerButton.PREVIOUS -> stringResource(R.string.btn_label_previous)
    PlayerButton.NEXT -> stringResource(R.string.btn_label_next)
    PlayerButton.EMBY_FAVORITE -> stringResource(R.string.btn_label_emby_favorite)
    PlayerButton.DISLIKE -> stringResource(R.string.btn_label_dislike)
    PlayerButton.CAST -> stringResource(R.string.btn_label_cast)
    PlayerButton.NONE -> stringResource(R.string.btn_label_none)
  }
