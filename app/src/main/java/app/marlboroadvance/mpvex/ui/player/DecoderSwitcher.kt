package app.marlboroadvance.mpvex.ui.player

import app.marlboroadvance.mpvex.preferences.DecoderPreferences
import app.marlboroadvance.mpvex.ui.player.engine.PlayerLib

/**
 * 播放期解码器切换的唯一实现。
 *
 * 为什么不能只写 `hwdec`：`HW+` 的语义是「零拷贝直出」，而零拷贝只在
 * `vo=mediacodec_embed` 下成立 —— vo 还是 gpu / gpu-next 时 mpv **不报错**，
 * 只是静默退化成 copyback。只改 `hwdec` 会让人以为开了 HW+ 其实没开，
 * 这是「4K 还是卡」最容易被忽略的原因。所以 `vo` 与 `hwdec` 必须一起下发。
 */
object DecoderSwitcher {

  /**
   * 顶栏徽章的点按循环顺序。
   *
   * 去掉 `AutoCopy`（与 `Auto` 同为「自动」，用户看不出区别），
   * 只留四档：自动 → 零拷贝硬解 → 回拷硬解 → 软解。
   */
  private val CYCLE: List<Decoder> = listOf(
    Decoder.Auto,
    Decoder.HWPlus,
    Decoder.HW,
    Decoder.SW,
  )

  /** 下一档；当前值不在循环里（mpv 报了 `vulkan` 这类未知值）时从头开始。 */
  fun next(current: Decoder): Decoder {
    val index = CYCLE.indexOf(current)
    if (index < 0) return CYCLE.first()
    return CYCLE[(index + 1) % CYCLE.size]
  }

  /**
   * 把档位真正落到 mpv 上。
   *
   * @param prefs 用于取渲染器偏好（`gpu-next` / `gpu`）：非零拷贝档要回到
   *   用户选的那个渲染器，而不是硬编码 gpu-next —— 关掉 gpu-next 的设备上
   *   强行设 gpu-next 会让部分编码直接不出画面。
   */
  fun apply(decoder: Decoder, prefs: DecoderPreferences) {
    val zeroCopy = decoder == Decoder.HWPlus

    if (zeroCopy) {
      // 进零拷贝：先让 hwdec 立起来（此时 vo 仍是 GPU，退化成 copyback 也能出画面），
      // 再切 vo。反过来先切 vo 会有一小段「vo 等不到硬解帧」的黑屏。
      PlayerLib.setPropertyString("hwdec", decoder.value)
      PlayerLib.setPropertyString("vo", "mediacodec_embed")
    } else {
      // 退出零拷贝：先把 vo 换回 GPU（它能直接吃硬解帧），再改 hwdec。
      // 直接先关 hwdec 的话，mediacodec_embed 会短暂拿不到任何帧。
      PlayerLib.setPropertyString("vo", if (prefs.gpuNext.get()) "gpu-next" else "gpu")
      PlayerLib.setPropertyString("hwdec", decoder.value)
    }
  }
}
