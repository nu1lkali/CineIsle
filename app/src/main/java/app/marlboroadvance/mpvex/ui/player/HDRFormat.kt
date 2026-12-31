package app.marlboroadvance.mpvex.ui.player

/**
 * 视频**片源**的动态范围 / HDR 格式。
 *
 * 只描述片源本身，与设备是否支持 HDR 输出、最终渲染成什么无关：
 * 设备只能输出 SDR 时，HDR 片源照样显示对应徽标。
 */
enum class HDRFormat(
  /** 右上角徽标文案；null = 不显示徽标（SDR / UNKNOWN） */
  val badgeLabel: String?,
) {
  UNKNOWN(null),
  SDR(null),
  HDR10("HDR10"),
  HDR10_PLUS("HDR10+"),
  HLG("HLG"),
  DOLBY_VISION("DOLBY VISION"),
}

/**
 * 一次识别采样。字段全部来自 mpv 的 `video-params` / `track-list`，缺省表示属性暂不可用。
 */
internal data class HdrProbe(
  val hasVideo: Boolean,
  val transfer: String? = null,
  val colormatrix: String? = null,
  val dolbyVisionProfile: Int = 0,
  val sceneMaxRed: Double? = null,
  val sceneMaxGreen: Double? = null,
  val sceneMaxBlue: Double? = null,
  val sceneAvg: Double? = null,
) {
  /**
   * 当前帧是否带有 HDR10+ 动态元数据（SMPTE ST 2094-40）。
   *
   * mpv 只有真正解析到 HDR10+ 元数据时才会填充 `scene-max-*` / `scene-avg`；
   * 这些字段缺失或非正数就不能判 HDR10+。
   */
  val hasHdr10PlusMetadata: Boolean
    get() = listOf(sceneMaxRed, sceneMaxGreen, sceneMaxBlue, sceneAvg).any { it.isPositive() }
}

private fun Double?.isPositive(): Boolean = this != null && isFinite() && this > 0.0

/**
 * 内置内核（Media3 ExoPlayer）路径的片源归类（纯函数）。
 *
 * Media3 只提供颜色传递函数与 DV codec 标识，**读不到 HDR10+ 动态元数据**，
 * 因此 PQ 且非 DV 的片源按 HDR10 处理，不猜测 HDR10+。
 * 这里的 [isPq] / [isHlg] 由调用方从 `ColorInfo.colorTransfer` 映射而来。
 */
internal fun classifyMedia3HdrFormat(
  isDolbyVision: Boolean,
  isPq: Boolean,
  isHlg: Boolean,
): HDRFormat = when {
  isDolbyVision -> HDRFormat.DOLBY_VISION
  isHlg -> HDRFormat.HLG
  isPq -> HDRFormat.HDR10
  else -> HDRFormat.SDR
}

/**
 * 按优先级识别片源格式（纯函数，便于单测）：
 *
 * 1. **Dolby Vision**：`track-list` / `video-params` 中有 DV profile，或 `colormatrix`
 *    明确标为 `dolbyvision`。必须排在 PQ 之前 —— DV Profile 5/7/8 的基础层同样可能是 PQ。
 * 2. **HLG**：传递函数为 HLG（`hlg` / `arib-std-b67` / `bt.2100-hlg`）。
 * 3. **HDR10+**：传递函数为 PQ，且带有有效的 HDR10+ 动态元数据。
 * 4. **HDR10**：传递函数为 PQ，且已排除 DV / HDR10+。静态元数据（max-luma / sig-peak）
 *    只作旁证，不单独作为判据。
 * 5. **SDR**：传递函数可识别为普通传递函数（bt.1886 / srgb / gamma2.x 等）。
 * 6. **UNKNOWN**：视频参数尚未加载（transfer 为空 / `auto`）或没有视频轨。
 *
 * `primaries` 不参与判断：BT.2020 既出现在 HDR 也出现在 SDR 宽色域片源里。
 */
internal fun classifyHdrFormat(probe: HdrProbe): HDRFormat {
  if (!probe.hasVideo) return HDRFormat.UNKNOWN

  val colormatrix = probe.colormatrix?.trim()?.lowercase()
  if (probe.dolbyVisionProfile > 0 || colormatrix == "dolbyvision") {
    return HDRFormat.DOLBY_VISION
  }

  return when (probe.transfer?.trim()?.lowercase()) {
    null, "", "auto", "unknown" -> HDRFormat.UNKNOWN
    "hlg", "bt.2100-hlg", "arib-std-b67" -> HDRFormat.HLG
    "pq", "smpte2084", "smpte-st-2084", "st2084", "bt.2100-pq" ->
      if (probe.hasHdr10PlusMetadata) HDRFormat.HDR10_PLUS else HDRFormat.HDR10
    else -> HDRFormat.SDR
  }
}
