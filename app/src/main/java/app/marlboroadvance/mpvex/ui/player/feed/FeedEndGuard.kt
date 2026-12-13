package app.marlboroadvance.mpvex.ui.player.feed

/**
 * 「播完自动切下一条」的闸门：把**播过去的片尾**和**跳过去的片尾**分开。
 *
 * ── 为什么需要它 ──
 * 两个内核的「播完」信号都只看**结果**，不看**怎么到的**：
 * - ExoPlayer 侧判 `currentPosition >= duration - 提前量`；
 * - mpv 侧判 `eof-reached`。
 *
 * 而把进度拖到片尾，这两种信号都会立刻成立 —— 于是「横滑调进度、一把拖到底」会被
 * 读成「这一条播完了」：250ms 心跳当场调 `FeedViewModel.onPlaybackEnded`，自动翻到
 * 下一条。更糟的是它常发生在**手指还没松开**的时候（拖动中每 120ms 就下发一次预览
 * seek），画面就在指头底下被 Pager 拖走，观感像「把下一集给拖出来了」。
 *
 * ── 两道判据 ──
 * 1. **落点**：最后一跳落在片尾区间（[isInEndZone]）⇒ 本次直接判死。这条是给 mpv
 *    补的 —— 它按 `absolute+keyframes` 落地，拖到片尾会停在**最后一个关键帧**上，
 *    后面还剩小半个 GOP（几秒）真的会播出去，光靠判据 2 挡不住。
 * 2. **走过的路程**：自上次跳转以来播放头真的往前走了多久，攒够 [MIN_ADVANCED_MS]
 *    才算「播完」。跳变 / 回退一律清零，于是：
 *    - 拖到片尾 → 没有余量可播 ⇒ 永远攒不够 ⇒ 停在最后一帧等用户滑走；
 *    - 拖到片尾前几秒 → 那几秒就是「真的看了」，攒够就照常自动切；
 *    - 正常播放 → 从第一个心跳起就在累加，片尾照样切。
 *
 * 判据 2 还顺带守住了另一个老问题：`seekTo(0)` 之后内核的「已结束」标志是异步复位
 * 的，光看状态会在复位前误判一次 —— 现在那一拍的位置增量为负，累计同样被清零。
 *
 * ⚠️ 用得对的前提是**入口收敛**：两个内核的心跳都要调 [observe]，所有 seek 入口都要
 * 调 [onSeek]，换页时 [reset]。视界流里这些 seek 全部经过
 * `VerticalFeedActivity.applySeek`，漏一处就等于没装闸门。
 */
internal class FeedEndGuard {

  /** 上一次观察到的播放位置（毫秒）；-1 = 还没有基准 */
  private var lastPosMs = -1L

  /** 自上次跳转以来累计「真实推进」的毫秒数 */
  private var advancedMs = 0L

  /** 最后一次跳转是否就落在片尾区间：是则这一轮不再自动切 */
  private var parkedAtEnd = false

  /**
   * 播放头被（人 / 程序）搬动过。
   *
   * @param parkedAtEnd 落点是否已在片尾区间 —— 用 [isInEndZone] 判断后传进来
   */
  fun onSeek(parkedAtEnd: Boolean = false) {
    lastPosMs = -1L
    advancedMs = 0L
    this.parkedAtEnd = parkedAtEnd
  }

  /** 换页 / 换内核：语义等同一次「正常跳转」，不带上片尾状态 */
  fun reset() = onSeek()

  /**
   * 记一拍播放位置。
   *
   * 增量落在 `1..[MAX_STEP_MS]` 之内才算「播放推进」；回退或超过上限说明这一拍里
   * 播放头被搬动过（漏掉的 [onSeek]、内核内部重定位、换页），按「不是播过去的」
   * 处理，累计清零。增量为 0（暂停、缓冲）时既不加也不减 —— 暂停不是跳转。
   */
  fun observe(posMs: Long) {
    if (lastPosMs >= 0L) {
      val delta = posMs - lastPosMs
      if (delta in 1L..MAX_STEP_MS) advancedMs += delta
      else if (delta < 0L || delta > MAX_STEP_MS) advancedMs = 0L
    }
    lastPosMs = posMs
  }

  /** 这一拍的「片尾」算不算播完 */
  fun allowsEnd(): Boolean = !parkedAtEnd && advancedMs >= MIN_ADVANCED_MS

  companion object {
    /**
     * 允许判「播完」所需的最小真实播放时长（毫秒）。
     *
     * 取 1 秒：比任何「还差一点就到片尾」的拖动余量都大（片尾提前量才 500ms），
     * 又短到不影响正常观感 —— 从片尾前两秒开始看，一样会自动切。
     */
    const val MIN_ADVANCED_MS = 1_000L

    /**
     * 单拍增量的上限（毫秒）：超过就认为播放头是被搬过去的。
     *
     * 心跳 250ms 一拍，4 倍速下正常增量也在 1s 以内，取 2s 给掉帧和主线程卡顿留余量。
     */
    const val MAX_STEP_MS = 2_000L

    /** 片尾区间上限（毫秒）：落在这里就当「用户想看结尾」，不自动切 */
    const val END_ZONE_MS = 1_000L

    /**
     * 落点算不算在片尾区间。
     *
     * 区间取 `min(1 秒, 总时长 / 10)`：短视频（3~10 秒）按 10% 折算，否则一秒就会
     * 吃掉片子的一大截，用户拖到 70% 就被判成「看到尾了」。
     */
    fun isInEndZone(targetMs: Long, durationMs: Long): Boolean {
      if (durationMs <= 0L) return false
      val zone = (durationMs / 10).coerceIn(1L, END_ZONE_MS)
      return targetMs >= durationMs - zone
    }
  }
}
