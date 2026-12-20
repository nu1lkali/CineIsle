package app.marlboroadvance.mpvex.ui.player.feed

/**
 * 视界流「本队列播放内核模式」。
 *
 * 视界流实际只有两个播放内核：
 * - **内置内核**：media3 ExoPlayer + NextLib（平台硬解优先，FFmpeg 渲染器兜底）；
 * - **mpv**：[FeedMpvEngine]，自带完整 FFmpeg 解复用与软解。
 *
 * 默认 [AUTO] 保持原有行为：内置内核起播，遇到解不了的容器 / 编码自动走回退链
 * （就地切 FFmpeg 软解 → 切 mpv）。问题是如果用户**已经知道**这个队列的片子在这台
 * 机器上就是某个内核放不了，回退链会为队列里**每条视频**都重走一轮失败尝试。
 *
 * 所以在控制栏里给了一个内核控件，单击循环 [AUTO] → [MPV] → [MEDIA] → [AUTO]：
 * 选中固定内核后，本队列后续所有条目都直接交给它，**禁用自动回退**。
 *
 * 这是**本次视界流会话**内的队列级状态，不落盘：退出重进视界流恢复默认。
 */
enum class FeedKernelMode(
  /** 控件上显示的短名（48dp 圆钮里放得下的长度） */
  val label: String,
  /** 切到这个模式时底部提示条的一句话 */
  val hint: String,
) {
  /** 默认：内置 ExoPlayer 起播，失败自动回退（软解 → mpv） */
  AUTO("自动", "播放内核：默认（失败时自动回退）"),

  /** 固定 mpv：本队列每条视频都直接交给 mpv，不再先试内置内核、也不再回退 */
  MPV("mpv", "已锁定 mpv 内核：本队列后续视频不再自动回退"),

  /** 固定内置（Media3 ExoPlayer）：只用内置内核，失败直接报错，不再软解重试 / 切 mpv */
  MEDIA("media", "已锁定内置内核（Media3）：本队列后续视频不再自动回退"),
  ;

  /** 单击切换到下一档 */
  fun next(): FeedKernelMode = when (this) {
    AUTO -> MPV
    MPV -> MEDIA
    MEDIA -> AUTO
  }
}
