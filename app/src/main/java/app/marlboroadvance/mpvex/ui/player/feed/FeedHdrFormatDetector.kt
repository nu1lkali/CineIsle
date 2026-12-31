package app.marlboroadvance.mpvex.ui.player.feed

import android.os.Handler
import android.os.Looper
import android.util.Log
import `is`.xyz.mpv.MPVLib
import `is`.xyz.mpv.MPVNode
import app.marlboroadvance.mpvex.ui.player.HDRFormat
import app.marlboroadvance.mpvex.ui.player.HdrProbe
import app.marlboroadvance.mpvex.ui.player.classifyHdrFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 视界流 mpv 路径的片源 HDR 格式识别器。
 *
 * 与主播放器的 [app.marlboroadvance.mpvex.ui.player.HDRFormatDetector] 判定口径完全一致，
 * 差别只在读取入口：视界流的 [FeedMpvEngine] 直接驱动 `MPVLib`，从未设置 `PlayerLib`
 * 的就绪门禁，所以这里直接静默监听 `MPVLib`（由 [FeedMpvEngine] 在初始化后 attach、
 * 释放前 detach 来保证安全时序），不经过 `PlayerLib` 的门禁。
 *
 * 监听与合并策略同主播放器：只监听少量 HDR 相关属性，回调与开片 / 首帧 / 换片事件
 * 统一经主线程 Handler 合并后再采样，不轮询。所有方法须在主线程调用。
 */
internal class FeedHdrFormatDetector : MPVLib.EventObserver {
  private val _format = MutableStateFlow(HDRFormat.UNKNOWN)
  val format: StateFlow<HDRFormat> = _format.asStateFlow()

  private val mainHandler = Handler(Looper.getMainLooper())

  @Volatile
  private var attached = false

  private val refreshRunnable =
    Runnable {
      if (!attached) return@Runnable
      val next =
        runCatching { classifyHdrFormat(readProbe()) }
          .onFailure { Log.w(TAG, "HDR 识别失败（按 UNKNOWN 处理）", it) }
          .getOrDefault(HDRFormat.UNKNOWN)
      if (_format.value != next) {
        Log.i(TAG, "HDR format -> $next")
        _format.value = next
      }
    }

  private val resetRunnable =
    Runnable {
      if (_format.value != HDRFormat.UNKNOWN) _format.value = HDRFormat.UNKNOWN
    }

  /** mpv 初始化完成后调用（主线程）。 */
  fun attach() {
    if (attached) return
    attached = true
    runCatching {
      MPVLib.addObserver(this)
      for ((name, format) in OBSERVED_PROPERTIES) MPVLib.observeProperty(name, format)
    }.onFailure {
      Log.w(TAG, "attach 失败（已忽略）", it)
      attached = false
      runCatching { MPVLib.removeObserver(this) }
      return
    }
    scheduleRefresh()
  }

  /** 释放 mpv 之前调用：摘掉 listener 并清空状态。 */
  fun detach() {
    if (!attached) return
    attached = false
    mainHandler.removeCallbacksAndMessages(null)
    runCatching { MPVLib.removeObserver(this) }
      .onFailure { Log.w(TAG, "removeObserver 失败（已忽略）", it) }
    _format.value = HDRFormat.UNKNOWN
  }

  private fun scheduleRefresh() {
    if (!attached) return
    mainHandler.removeCallbacks(refreshRunnable)
    mainHandler.post(refreshRunnable)
  }

  private fun scheduleReset() {
    if (!attached) return
    mainHandler.removeCallbacks(refreshRunnable)
    mainHandler.removeCallbacks(resetRunnable)
    mainHandler.post(resetRunnable)
  }

  private fun readProbe(): HdrProbe {
    val transfer = runCatching { MPVLib.getPropertyString("video-params/gamma") }.getOrNull()
    val colormatrix = runCatching { MPVLib.getPropertyString("video-params/colormatrix") }.getOrNull()
    val profile = runCatching { dolbyVisionProfile() }.getOrDefault(0)
    val width = runCatching { MPVLib.getPropertyInt("video-params/w") }.getOrNull() ?: 0
    return HdrProbe(
      hasVideo = !transfer.isNullOrBlank() || profile > 0 || width > 0,
      transfer = transfer,
      colormatrix = colormatrix,
      dolbyVisionProfile = profile,
      sceneMaxRed = runCatching { MPVLib.getPropertyDouble("video-params/scene-max-r") }.getOrNull(),
      sceneMaxGreen = runCatching { MPVLib.getPropertyDouble("video-params/scene-max-g") }.getOrNull(),
      sceneMaxBlue = runCatching { MPVLib.getPropertyDouble("video-params/scene-max-b") }.getOrNull(),
      sceneAvg = runCatching { MPVLib.getPropertyDouble("video-params/scene-avg") }.getOrNull(),
    )
  }

  /** `track-list/N/dolby-vision-profile` 为主，`video-params` 兜底（与 PlaybackColorPolicy 同源）。 */
  private fun dolbyVisionProfile(): Int {
    val count = runCatching { MPVLib.getPropertyInt("track-list/count") }.getOrNull() ?: return 0
    for (i in 0 until count.coerceAtMost(64)) {
      if (runCatching { MPVLib.getPropertyString("track-list/$i/type") }.getOrNull() != "video") continue
      val profile =
        runCatching { MPVLib.getPropertyInt("track-list/$i/dolby-vision-profile") }.getOrNull() ?: 0
      if (profile > 0) return profile
    }
    return runCatching { MPVLib.getPropertyInt("video-params/dolby-vision-profile") }.getOrNull() ?: 0
  }

  private fun onPropertyChanged(property: String) {
    if (property in TRACKED_PROPERTIES) scheduleRefresh()
  }

  override fun eventProperty(property: String) = onPropertyChanged(property)

  override fun eventProperty(
    property: String,
    value: Long,
  ) = onPropertyChanged(property)

  override fun eventProperty(
    property: String,
    value: Boolean,
  ) = Unit

  override fun eventProperty(
    property: String,
    value: String,
  ) = onPropertyChanged(property)

  override fun eventProperty(
    property: String,
    value: Double,
  ) = onPropertyChanged(property)

  override fun eventProperty(
    property: String,
    value: MPVNode,
  ) = Unit

  override fun event(
    eventId: Int,
    data: MPVNode,
  ) {
    when (eventId) {
      // 换片 / 停止：旧片标识立刻撤掉，等新片参数到位再重新识别。
      MPVLib.MpvEvent.MPV_EVENT_START_FILE,
      MPVLib.MpvEvent.MPV_EVENT_END_FILE,
      -> scheduleReset()

      // 新片参数（首帧后 video-params 才稳定）就绪后重新识别。
      MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED,
      MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART,
      -> scheduleRefresh()

      MPVLib.MpvEvent.MPV_EVENT_SHUTDOWN -> {
        attached = false
        mainHandler.removeCallbacksAndMessages(null)
        _format.value = HDRFormat.UNKNOWN
      }
    }
  }

  private companion object {
    const val TAG = "FeedHdrFormatDetector"

    val OBSERVED_PROPERTIES: Map<String, Int> =
      linkedMapOf(
        "video-params/gamma" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
        "video-params/colormatrix" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
        "video-params/scene-max-r" to MPVLib.MpvFormat.MPV_FORMAT_DOUBLE,
        "video-params/scene-max-g" to MPVLib.MpvFormat.MPV_FORMAT_DOUBLE,
        "video-params/scene-max-b" to MPVLib.MpvFormat.MPV_FORMAT_DOUBLE,
        "video-params/scene-avg" to MPVLib.MpvFormat.MPV_FORMAT_DOUBLE,
        "vid" to MPVLib.MpvFormat.MPV_FORMAT_INT64,
      )

    val TRACKED_PROPERTIES: Set<String> = OBSERVED_PROPERTIES.keys
  }
}
