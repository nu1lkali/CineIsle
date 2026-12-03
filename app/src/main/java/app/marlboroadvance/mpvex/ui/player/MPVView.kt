package app.marlboroadvance.mpvex.ui.player

import android.content.Context
import android.os.Environment
import android.util.AttributeSet
import android.util.Log

import android.view.KeyCharacterMap
import android.view.KeyEvent
import app.marlboroadvance.mpvex.preferences.AdvancedPreferences
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import app.marlboroadvance.mpvex.preferences.DecoderPreferences
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.preferences.SubtitlesPreferences
import app.marlboroadvance.mpvex.domain.anime4k.Anime4KManager
import app.marlboroadvance.mpvex.ui.player.PlayerActivity.Companion.TAG
import app.marlboroadvance.mpvex.ui.player.controls.components.panels.toColorHexString
import `is`.xyz.mpv.BaseMPVView
import `is`.xyz.mpv.keyMapping
import `is`.xyz.mpv.MPVLib
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.reflect.KProperty

/**
 * 网络流（http/https）在 lavf 协议层的基准选项：中途断了接着拉，而不是直接判死。
 *
 * ⚠️ 这里只放**与取流无关的通用项**，不要往字符串里塞只对某类地址成立的开关 ——
 * [app.marlboroadvance.mpvex.ui.player.PlayerActivity] 每次换片都会用这个常量
 * **整体重写** `stream-lavf-o`，再按地址是不是本地代理决定是否追加 `seekable=1`。
 * 两处必须共用同一个常量：谁在别处硬编码一份，换片时就会把「断流重连」悄悄弄丢。
 */
internal const val LAVF_STREAM_OPTS = "reconnect=1,reconnect_streamed=1,reconnect_delay_max=20"

class MPVView(
  context: Context,
  attributes: AttributeSet,
) : BaseMPVView(context, attributes),
  KoinComponent {
  private val audioPreferences: AudioPreferences by inject()
  private val playerPreferences: PlayerPreferences by inject()
  private val decoderPreferences: DecoderPreferences by inject()
  private val advancedPreferences: AdvancedPreferences by inject()
  private val subtitlesPreferences: SubtitlesPreferences by inject()
  private val anime4kManager: Anime4KManager by inject()

  var isExiting = false

  fun getVideoOutAspect(): Double? {
    val rawAspect = MPVLib.getPropertyDouble("video-params/aspect")
    // 容器自带的旋转（手机竖拍常见 90）。`video-params/aspect` 已按它修正过，
    // 这里只在「aspect 缺失、退化成 w/h 现算」的分支里需要它。
    val containerRotate = MPVLib.getPropertyInt("video-params/rotate") ?: 0

    // If aspect is not available or 0, calculate from width and height
    val finalAspect = if (rawAspect == null || rawAspect < 0.001) {
      val width = runCatching {
        MPVLib.getPropertyInt("width") ?: MPVLib.getPropertyInt("video-params/w") ?: 0
      }.getOrDefault(0)

      val height = runCatching {
        MPVLib.getPropertyInt("height") ?: MPVLib.getPropertyInt("video-params/h") ?: 0
      }.getOrDefault(0)

      if (width > 0 && height > 0) {
        val wOverH = width.toDouble() / height.toDouble()
        // 原始 w/h 是**未旋转**的，先按容器 rotate 修正，后面才只叠加滤镜角度
        if (containerRotate % 180 == 90) 1.0 / wOverH else wOverH
      } else {
        null
      }
    } else {
      rawAspect
    }

    return finalAspect?.let { aspect ->
      if (aspect <= 0.001) {
        return null
      }
      // ⚠️ `video-params/aspect` 是**已含容器 rotate 修正后**的比例，
      // 所以这里只需再叠加**用户 video-rotate** 的角度做一次反转，
      // 不能再把容器 rotate 算第二遍 —— 那会把竖拍片子的比例算错。
      // `video-params/aspect` 不含用户的 video-rotate，所以必须单独读属性。
      val userRotate = app.marlboroadvance.mpvex.ui.player.engine.VideoRotate.readAppliedDegrees()
      val isRotated = (userRotate % 180 == 90)
      val correctedAspect = if (isRotated) 1.0 / aspect else aspect
      correctedAspect
    }
  }

  class TrackDelegate(
    private val name: String,
  ) {
    operator fun getValue(
      thisRef: Any?,
      property: KProperty<*>,
    ): Int {
      val v = MPVLib.getPropertyString(name)
      // we can get null here for "no" or other invalid value
      return v?.toIntOrNull() ?: -1
    }

    operator fun setValue(
      thisRef: Any?,
      property: KProperty<*>,
      value: Int,
    ) {
      if (value <= 0) MPVLib.setPropertyString(name, "no") else MPVLib.setPropertyInt(name, value)
    }
  }

  var sid: Int by TrackDelegate("sid")
  var secondarySid: Int by TrackDelegate("secondary-sid")
  var aid: Int by TrackDelegate("aid")

  override fun initOptions() {
    val profile = decoderPreferences.profile.get()
    MPVLib.setOptionString("profile", profile)

    // ── 视频输出（决定「硬解到底走哪一档」）──
    // `mediacodec_embed` 是**零拷贝直出**：解码器把输出 buffer 直接交给 Surface，
    // 不经 CPU 内存、也不重新上传纹理。它是 mpv 里唯一能拿到 `hwdec=mediacodec`
    // （零拷贝档）的 vo —— 用 gpu / gpu-next 时 mpv 会跳过这一档、退到
    // `mediacodec-copy`（每帧 12.4 MB 回拷 + 12.4 MB 上传，4K60 ≈ 1.5 GB/s）。
    // 代价见 [DefaultDecoder.HardwarePlus]：字幕 / OSD / 着色器 / 截图全部失效。
    val directOutput = decoderPreferences.isDirectOutput()
    setVo(
      when {
        directOutput -> "mediacodec_embed"
        decoderPreferences.gpuNext.get() -> "gpu-next"
        else -> "gpu"
      },
    )

    // ── 杜比视界 / HDR 输出 ──
    // 1) DV Profile 5 的硬解颜色修正**不在这里**：片源信息要等开片后才有，
    //    由 PlaybackColorPolicy 在 file-loaded / playback-restart 时按
    //    track-list 的 dolby-vision-profile 临时把 hwdec 降到软解（其余片保留硬解）。
    //    这里只保证渲染器是 gpu-next —— 只有 libplacebo 会读 HEVC 流里的 DV RPU
    //    做重塑，旧版 gpu 播 P5 必然紫绿反色。
    // 2) target-colorspace-hint 只是 libplacebo 的「提示」，**不是** Android 系统
    //    HDR 模式的开关：Android 上只有 Vulkan 后端（gpu-context=androidvk）会把
    //    它转成 Surface 的 HDR dataspace，默认 OpenGL 后端直接忽略 —— 这正是旧版
    //    「HDR 开关开着没效果」的根因。真正让系统切 HDR 显示模式的是
    //    Window.setColorMode(COLOR_MODE_HDR)，同样由 PlaybackColorPolicy 按片源做。
    //    这里保留 hint 作为 Vulkan 后端下的辅助；显式写 yes/no 二值，不依赖上游默认值
    //    （mpv 6.x 默认 no），将来改默认也不会连带改变行为。
    val hdrOn = decoderPreferences.hdrEnabled.get()
    MPVLib.setOptionString("target-colorspace-hint", if (hdrOn) "yes" else "no")
    
    // Set GPU API context (Vulkan or OpenGL)
    if (decoderPreferences.useVulkan.get()) {
      MPVLib.setOptionString("gpu-context", "androidvk")
    }

    // ⚠️ 这里**不能**写成 `mediacodec,mediacodec-copy,no`：第一档 `mediacodec`（零拷贝）
    // 只在 `vo=mediacodec_embed` 下才成立，vo 是 gpu / gpu-next 时 mpv 必然跳过它，
    // 落在 `mediacodec-copy`（解码后整帧回拷 CPU 内存 + 重新上传纹理）。
    // 把一档永远选不上的值写在第一位，只会让人以为「已经在用零拷贝硬解」——
    // 排查 4K60 卡顿时就卡在这个错觉上。直出模式下才把 `mediacodec` 单独交给它。
    MPVLib.setOptionString("hwdec", decoderPreferences.defaultHwdec())
    // 硬解白名单：**这里不能用 `all`**。
    // AVI 里那批老视频编码（Xvid / DivX / MPEG-4 ASP，fourCC 常见为 XVID / DIVX / MP42）
    // 就是被 `all` 坑得最狠的一类：AVI 容器不会把编码的 codec-specific data（VOL 头）
    // 放在容器头里，而是混在码流里，Android 的 MediaCodec 于是"解码器建起来了、却一帧
    // 也吐不出来"—— 表现就是**有声音、画面全黑**，而且换内核也不见得好，因为另一条路
    // （ExoPlayer）同样依赖设备的 `video/mp4v-es` 解码器，绝大多数手机根本没有。
    // 这类编码交给 ffmpeg 软解成本极低（480p / 720p 的 Xvid 轻松跑满），所以把
    // mpeg4 / msmpeg4 / wmv / mpeg1 这些统统留在名单外。
    // 名单本身 = mpv 自带的 hwdec-codecs 默认值，只做加法不做减法，不会削弱 H.264 / HEVC 的硬解。
    MPVLib.setOptionString("hwdec-codecs", MPV_HWDEC_CODECS)

    // `vf=format=yuv420p` 只对**软解**有意义。
    // ⚠️ 挂在硬解路径上是纯亏：MediaCodec 输出的是 NV12（P010 之于 10bit），强转 yuv420p
    // 会插入一层 swscale —— 4K 每帧是把 12.4 MB 读一遍写一遍，60fps 就是 1.5 GB/s 的额外流量；
    // 而且任何 `vf` 都会让 `vd-lavc-dr`（direct rendering）失效，等于白丢一层优化。
    // 直出模式下更不能挂：mediacodec_embed 根本不经过滤镜链。
    // 真要强制输出格式，把「默认解码器」也切到「软件解码」—— 那条路径上这个开关才按字面生效。
    // 判据用**解析后**的结果而不是档位名：自动检测档在没有硬解器的设备上也会落进软解，
    // 那种情况下这个开关同样该按字面生效。
    if (decoderPreferences.useYUV420P.get() &&
      !directOutput &&
      decoderPreferences.resolvedDecoder().isSoftware
    ) {
      MPVLib.setOptionString("vf", "format=yuv420p")
    }
    
    // ── demuxer 内存缓冲（v196 起按设备分档加深）──
    // ⚠️ **字节上限才是这里真正的闸门**（秒数只是另一个上限，谁先到算谁）。
    // `demuxer-max-bytes` 一旦被打满，demux 线程会停下来等消费者；反过来，
    // 池子太浅时任何一次供给波动（WiFi 深衰落两三秒很常见）就会把池子抽干
    // ⇒ 反复 rebuffer，「放两三秒卡一下」。
    //
    // 真机证据链（v194~v195）：同一条 2160×3840@60 / 27.7Mbps 的片子，
    // media3（ExoPlayer）流畅、mpv 卡 —— 直出生效后两边都是 MediaCodec 零拷贝，
    // 解码与输出路径已对齐，剩下的最大差异就是**缓冲深度**：
    // ExoPlayer 默认 50 秒内存池（DEFAULT_MAX_BUFFER_MS=50000，纯内存不落盘），
    // 这边原先只有 64MB / 8 秒 —— 27.7Mbps 下 8 秒 ≈ 27.7MB，池子永远贴地飞行。
    // 192MB ≈ 55 秒（27.7Mbps）／24 秒（8MB/s 的原盘），这才与 media3 站在同一起跑线。
    //
    // 低内存设备（isLowRamDevice）维持旧值：192MB 的 demux 缓冲对它们是灾难。
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    val lowRamDevice = activityManager.isLowRamDevice
    // v4019：网速够却仍不丝滑时，瓶颈往往不是带宽，而是 demux 池子太浅——
    // 高码率下字节闸门先到，45 秒的秒数上限被 192MB 截断成二十几秒，一次抖动
    // 就打穿播放头。非低内存设备把池子加深到 256MB、回看区 96MB，正向预读
    // 从 128MB 提到 160MB；低内存设备**原样不动**，避免加大缓冲引发 OOM。
    val cacheMegs = if (lowRamDevice) 64 else 256
    val backMegs = if (lowRamDevice) 64 else 96
    val cacheSecs = if (lowRamDevice) "8" else "60"
    MPVLib.setOptionString("demuxer-max-bytes", "${cacheMegs * 1024 * 1024}")
    // 回退缓冲是 demux 池里划给「往回拖」的那一段，与正向预读此消彼长：
    // 只加它不加 max 会挤掉正向预读，所以上面 max 同步从 192 提到 256。
    MPVLib.setOptionString("demuxer-max-back-bytes", "${backMegs * 1024 * 1024}")
    // ⭐ v217：让**已缓存的回看区间可寻址**。不开的话，往回拖进度条哪怕只回退
    // 几十秒、数据明明还在内存里，mpv 也要走一遍「丢缓存 → HTTP Range 重连 →
    // 重新定位」—— 拖回去比拖往前还慢就是这个原因。开了之后落在缓存区间内的
    // seek 是纯内存操作，网络流上肉眼可见地「秒落」。
    MPVLib.setOptionString("demuxer-seekable-cache", "yes")

    // ── 远程流（Emby 直连、strm 指向的远端地址…）的缓冲与重连 ──
    // 这些片子的瓶颈通常在「取数据」而不是「解码」：源是远端 AVI 时，
    // AVI 的索引在文件尾部，播放器要反复回头读；一旦中间那层（Emby 中转、远端服务器）
    // 抖动或断一下，画面就卡住甚至再也不动 —— 观感上就是「软解卡得动不了」。
    // 所以把预读和重连都拉起来：抖动能自愈，不要一路卡到用户重进页面。
    // ⚠️ **单位是「秒」，但真正的上限是上面那个字节闸门**（谁先到算谁）。
    // 60 秒在 27.7Mbps 下 ≈ 208MB（< 256MB 闸门，秒数先到）；在 8MB/s 的
    // 4K 原盘上 60 秒 ≈ 480MB（> 闸门，字节先到，实际停在 ~32 秒）。
    // 无论哪种，都比旧的 8 秒 / 64MB 深一个量级 —— 波动被池子平均掉，
    // 而不是直接打穿到播放头上。readahead 拉满同一口径，让 mpv 尽快把池子填满。
    MPVLib.setOptionString("cache-secs", cacheSecs)
    MPVLib.setOptionString("demuxer-readahead-secs", cacheSecs)
    // 起播前先攒一小段（ExoPlayer 的 bufferForPlayback 同款思路）：
    // 旧行为是「来一点就播」，起播瞬间池子是空的，等于贴地起飞 —— 首段网络
    // 一抖就是「放两三秒就卡住」。攒 4 秒再播，起播慢这么一下，换来后面稳定。
    // ⚠️ 只敢开 4 秒：连播切集每集都要多等这么多，再长切集就明显拖沓了。
    // （注意这不是上面注释掉 `cache-pause` 的那个坑 —— 那是「缓冲中永久暂停」的死局，
    // 这个只是起播门槛，且前提是服务器可断流续拉；不可续拉的源 mpv 自己会忽略。）
    MPVLib.setOptionString("cache-pause-initial", "yes")
    MPVLib.setOptionString("cache-pause-wait", "4")
    // 单次网络读取的缓冲区（默认仅 128KiB，高延迟链路上吞吐会很难看）
    MPVLib.setOptionString("stream-buffer-size", "4MiB")
    MPVLib.setOptionString("network-timeout", "30")
    // lavf 的 HTTP 重连：中途断了接着拉，而不是直接判死
    MPVLib.setOptionString("stream-lavf-o", LAVF_STREAM_OPTS)

    // ── 落盘缓存（清单 #18）──
    // 上面那几项是**内存**缓冲：进程活着就有，退出就没了 ⇒ 同一片子第二次看
    // 仍然要从服务器重拉。这里补上落盘那一半。
    // 四条硬约束（少一条就是「开着但没效果」，而且 mpv **不报错**）：
    //  · `cache-dir` 必须是**绝对路径**，相对路径会被静默忽略；
    //  · 目录得**自己先建**，mpv 不会替我们 mkdirs；
    //  · `cache-persize` 是**每条流**的上限，跟内存那侧（`demuxer-max-bytes`）
    //    彼此独立 —— 调大它不会让内存缓冲变大；
    //  · ⭐ **`cache-on-disk=yes`** —— 这一条是 v4014 补上的，也是最容易漏的一条：
    //    只给 `cache-dir` 时，mpv 的落盘缓存是**回看向前缓冲的历史**，而且默认
    //    **在正常播完 / 关闭文件时把 cache 文件删掉**（不是留着给下次用）。
    //    `cache-on-disk=yes` 才是「边播边写、片子在磁盘上留一份」那层语义，
    //    用户开关上写的「重复播放无需重新下载」指的就是它。少了这一条，
    //    表现正是用户反馈的「缓存好像没生效」：目录里有东西，下次播还是重拉。
    if (playerPreferences.diskCacheEnabled.get()) {
      val dir = MpvDiskCache.ensureDir(context)
      if (dir != null) {
        val limitMb = playerPreferences.diskCacheSizeMb.get()
          .coerceIn(MpvDiskCache.MIN_SIZE_MB, MpvDiskCache.MAX_SIZE_MB)
        MPVLib.setOptionString("cache", "yes")
        MPVLib.setOptionString("cache-on-disk", "yes")
        MPVLib.setOptionString("cache-dir", dir.absolutePath)
        MPVLib.setOptionString("cache-persize", "${limitMb}M")
        // ⚠️ 故意**不**开 `cache-pause`：开了之后一旦服务器不支持 Range 请求
        // （部分网盘直链、某些 SFTP/FTP 源），mpv 会误判成「缓冲完了」而**永久暂停**，
        // 表现是画面停在缓冲动画上再也不动。宁可卡一下，也不要这种死局。
      }
    }
    
    val verbose = advancedPreferences.verboseLogging.get()
    val logLevel = if (verbose) "v" else "warn"
    MPVLib.setOptionString("msg-level", "all=$logLevel")
    // 连诊断日志一起初始化：详细日志开着时，把 mpv 自己那一路（vo 重建 / 硬解重协商 /
    // 字幕渲染…）落到**应用外部目录**的一份文件里。手机上的第三方 logcat 应用在非 root 下
    // 读不到别的应用日志，落盘才是能把日志取回来的唯一办法。
    PlayerDiagLog.configure(context, verbose)
    // ⚠️ 顺序不能反：mpv 一拿到 `log-file` 就开始往里追加，而 mpv 的 log-file **没有大小上限**
    // （`msg-level=all=v` 播几小时能到上百 MB，导出日志时 OOM）。所以必须在设 `log-file`
    // **之前**把上一场留下的超大文件截到尾部。
    PlayerDiagLog.prepareForPlayback(context)
    PlayerDiagLog.mpvLogPath(context)?.let { MPVLib.setOptionString("log-file", it) }

    MPVLib.setPropertyBoolean("keep-open", true)
    MPVLib.setPropertyBoolean("input-default-bindings", true)

    MPVLib.setOptionString("tls-verify", "yes")
    MPVLib.setOptionString("tls-ca-file", "${context.filesDir.path}/cacert.pem")

    val screenshotDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
    screenshotDir.mkdirs()
    MPVLib.setOptionString("screenshot-directory", screenshotDir.path)

    VideoFilters.entries.forEach {
      MPVLib.setOptionString(it.mpvProperty, it.preference(decoderPreferences).get().toString())
    }

    MPVLib.setOptionString("speed", playerPreferences.defaultSpeed.get().toString())

    // ── 解码器侧的通用提速 ──
    // ① `vd-lavc-dr=yes`（direct rendering）：解码器直接把输出写进 GPU 可读的缓冲，
    //    少一次整帧拷贝。4K 一帧（YUV420 10bit）约 25MB，这一拷在低端 SoC 上是
    //    实实在在的十几毫秒 —— 掉帧就是这么来的。
    //    ⚠️ 它原本被误写在 `applyAnime4KShaders()` 里（只有开着 Anime4K 才生效），
    //    于是「不开着色器 ⇒ 每条片子都少一层优化」。挪到这里对所有播放生效。
    MPVLib.setOptionString("vd-lavc-dr", "yes")
    // ② `vd-lavc-film-grain`：ffmpeg 的胶片颗粒合成策略。
    //    `cpu` 让**每一帧**都在 CPU 上做一遍颗粒合成 —— 在 1080p 上几乎无感，
    //    但在 4K 高码率上是一笔很重的每帧开销（大文件卡顿的帮凶之一）。
    //    `gpu` 把这一步交给 shader（本项目默认 gpu-next，支持），效果等价、代价低得多；
    //    显卡不支持时会自动退化为不合成而不是报错。
    MPVLib.setOptionString("vd-lavc-film-grain", "gpu")
    // ③ 纹理上传走 PBO（异步上传）。
    //    copyback 硬解每帧都要把整帧重新上传成纹理，同步的 glTexSubImage2D 会让渲染线程
    //    在驱动里等 DMA 完成；PBO 把它变成「先塞进缓冲、下一帧再取」，4K 高帧率下能削掉
    //    一大截周期性停顿。`opengl-early-flush=no` 配套：别每帧强制 flush，让驱动自己攒批。
    //    ⚠️ 这两项原先只写在 `applyAnime4KShaders()` 里 —— 也就是**不开 Anime4K 就白丢**，
    //    与 `vd-lavc-dr` 当初被埋在那儿是同一个毛病。挪到通用段，全场生效。
    //    Vulkan 后端不吃这两项，开了 Vulkan 就别设。
    if (!decoderPreferences.useVulkan.get()) {
      MPVLib.setOptionString("opengl-pbo", "yes")
      MPVLib.setOptionString("opengl-early-flush", "no")
    }

    val preciseSeek = playerPreferences.usePreciseSeeking.get()
    MPVLib.setOptionString("hr-seek", if (preciseSeek) "yes" else "no")
    MPVLib.setOptionString("hr-seek-framedrop", if (preciseSeek) "no" else "yes")

    // Anime4K shader initialization (MUST be in initOptions, not after file load!)
    applyAnime4KShaders()

    setupSubtitlesOptions()
    setupAudioOptions()
  }

  override fun observeProperties() {
    for ((name, format) in observedProps) MPVLib.observeProperty(name, format)
  }

  override fun postInitOptions() {
    // 直出模式下**不能**挂任何 `vf`：`mediacodec_embed` 直接把解码器的输出 buffer 交出去，
    // 没有滤镜链的位置，硬挂一个 deband 会让 mpv 报「这个 vo 不支持滤镜」并把整条
    // 播放链推翻（表现为黑屏或退回另一档 vo）。GPU 侧的 `deband` 同理 —— 那是 libplacebo 的活。
    val directOutput = decoderPreferences.isDirectOutput()
    when (if (directOutput) Debanding.None else decoderPreferences.debanding.get()) {
      Debanding.None -> {}
      Debanding.CPU -> MPVLib.command("vf", "add", "@deband:gradfun=radius=12")
      Debanding.GPU -> MPVLib.setOptionString("deband", "yes")
    }

    // 这里原来有一段「按 `enabledStatisticsPage` 偏好自动弹出 mpv 统计浮层」的代码，
    // 已在清单 #19 移除。移除原因不是「统计没用」，而是**它变成了没有入口的功能**：
    // 设置页那六个 chip（关闭 + 第 1~5 页）被整块删掉之后，唯一还能让它出现的方式
    // 就是本地偏好里残留着旧值 —— 也就是「升级后凭空弹一个用户不知道怎么关掉的浮层」。
    // 想要统计浮层的人：写进自己的 `mpv.conf`
    // （`script-binding stats/display-stats-toggle`），本项目不拦配置。
    // 对应的 [EngineFeature.STATS] 枚举项也已一并删除（它本来就零读点）。
  }

  @Suppress("ReturnCount", "DEPRECATION")
  fun onKey(event: KeyEvent): Boolean {
    if (event.action == KeyEvent.ACTION_MULTIPLE || KeyEvent.isModifierKey(event.keyCode)) {
      return false
    }

    var mapped = keyMapping[event.keyCode]
    if (mapped == null) {
      // Fallback to produced glyph
      if (!event.isPrintingKey) {
        return false
      }

      val ch = event.unicodeChar
      if (ch.and(KeyCharacterMap.COMBINING_ACCENT) != 0) {
        return false // dead key
      }
      mapped = ch.toChar().toString()
    }

    if (event.repeatCount > 0) {
      return true
    }

    val mod: MutableList<String> = mutableListOf()
    event.isShiftPressed && mod.add("shift")
    event.isCtrlPressed && mod.add("ctrl")
    event.isAltPressed && mod.add("alt")
    event.isMetaPressed && mod.add("meta")

    val action = if (event.action == KeyEvent.ACTION_DOWN) "keydown" else "keyup"
    mod.add(mapped)
    MPVLib.command(action, mod.joinToString("+"))

    return true
  }

  private val observedProps =
    mapOf(
      "pause" to MPVLib.MpvFormat.MPV_FORMAT_FLAG,
      "paused-for-cache" to MPVLib.MpvFormat.MPV_FORMAT_FLAG,
      "video-params/aspect" to MPVLib.MpvFormat.MPV_FORMAT_DOUBLE,
      "video-params/w" to MPVLib.MpvFormat.MPV_FORMAT_INT64,
      "video-params/h" to MPVLib.MpvFormat.MPV_FORMAT_INT64,
      "eof-reached" to MPVLib.MpvFormat.MPV_FORMAT_FLAG,
      "user-data/mpvex/show_text" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
      "user-data/mpvex/toggle_ui" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
      "user-data/mpvex/show_panel" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
      "user-data/mpvex/set_button_title" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
      "user-data/mpvex/reset_button_title" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
      "user-data/mpvex/toggle_button" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
      "user-data/mpvex/seek_by" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
      "user-data/mpvex/seek_to" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
      "user-data/mpvex/seek_by_with_text" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
      "user-data/mpvex/seek_to_with_text" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
      "user-data/mpvex/software_keyboard" to MPVLib.MpvFormat.MPV_FORMAT_STRING,
    )

  private fun setupAudioOptions() {
    // Disable MPV's automatic audio selection
    // App will handle track selection manually via TrackSelector to respect user choices
    MPVLib.setOptionString("alang", "")
    MPVLib.setOptionString("audio-delay", (audioPreferences.defaultAudioDelay.get() / 1000.0).toString())
    MPVLib.setOptionString("audio-pitch-correction", audioPreferences.audioPitchCorrection.get().toString())
    MPVLib.setOptionString("volume-max", (audioPreferences.volumeBoostCap.get() + 100).toString())
    
    // 音频滤镜链：夜间模式（dynaudnorm，带强度档）+ 反向立体声（pan）
    // 统一由 AudioFilters 组装成一条 af，避免两个功能各自 setOptionString("af") 互相覆盖
    MPVLib.setOptionString(
      "af",
      app.marlboroadvance.mpvex.ui.player.engine.AudioFilters
        .buildAf(audioPreferences, audioPreferences.audioChannels.get()),
    )
  }

  // Setup
  private fun setupSubtitlesOptions() {
    // Disable MPV's automatic subtitle selection
    // App will handle track selection manually via TrackSelector to respect user choices
    MPVLib.setOptionString("slang", "")
    MPVLib.setOptionString("sub-auto", "no")
    MPVLib.setOptionString("sub-file-paths", "")
    MPVLib.setOptionString("subs-fallback", "no")

    val fontsDirPath = "${context.filesDir.path}/fonts/"
    MPVLib.setOptionString("sub-fonts-dir", fontsDirPath)
    
    // Delay and speed for both primary and secondary
    val subDelay = (subtitlesPreferences.defaultSubDelay.get() / 1000.0).toString()
    val subSpeed = subtitlesPreferences.defaultSubSpeed.get().toString()
    MPVLib.setOptionString("sub-delay", subDelay)
    MPVLib.setOptionString("sub-speed", subSpeed)
    MPVLib.setOptionString("secondary-sub-delay", subDelay)
    MPVLib.setOptionString("secondary-sub-speed", subSpeed)

    val preferredFont = subtitlesPreferences.font.get()
    if (preferredFont.isNotBlank()) {
      MPVLib.setOptionString("sub-font", preferredFont)
      MPVLib.setOptionString("secondary-sub-font", preferredFont)
    }
    // If blank, MPV uses its default font

    if (subtitlesPreferences.overrideAssSubs.get()) {
      MPVLib.setOptionString("sub-ass-override", "force")
      MPVLib.setOptionString("sub-ass-justify", "yes")
      MPVLib.setOptionString("secondary-sub-ass-override", "force")
    } else {
      MPVLib.setOptionString("sub-ass-override", "no")
      MPVLib.setOptionString("secondary-sub-ass-override", "no")
    }

    // Typography and styling for both primary and secondary
    val fontSize = subtitlesPreferences.fontSize.get().toString()
    val bold = if (subtitlesPreferences.bold.get()) "yes" else "no"
    val italic = if (subtitlesPreferences.italic.get()) "yes" else "no"
    val justify = subtitlesPreferences.justification.get().value
    val textColor = subtitlesPreferences.textColor.get().toColorHexString()
    val backgroundColor = subtitlesPreferences.backgroundColor.get().toColorHexString()
    val borderColor = subtitlesPreferences.borderColor.get().toColorHexString()
    val borderSize = subtitlesPreferences.borderSize.get().toString()
    val borderStyle = subtitlesPreferences.borderStyle.get().value
    val shadowOffset = subtitlesPreferences.shadowOffset.get().toString()
    val subPos = subtitlesPreferences.subPos.get().toString()
    val subScale = subtitlesPreferences.subScale.get().toString()

    MPVLib.setOptionString("sub-font-size", fontSize)
    MPVLib.setOptionString("sub-bold", bold)
    MPVLib.setOptionString("sub-italic", italic)
    MPVLib.setOptionString("sub-justify", justify)
    MPVLib.setOptionString("sub-color", textColor)
    MPVLib.setOptionString("sub-back-color", backgroundColor)
    MPVLib.setOptionString("sub-border-color", borderColor)
    MPVLib.setOptionString("sub-border-size", borderSize)
    MPVLib.setOptionString("sub-border-style", borderStyle)
    MPVLib.setOptionString("sub-shadow-offset", shadowOffset)
    MPVLib.setOptionString("sub-scale", subScale)
    MPVLib.setOptionString("sub-pos", subPos)
    
    MPVLib.setOptionString("secondary-sub-font-size", fontSize)
    MPVLib.setOptionString("secondary-sub-bold", bold)
    MPVLib.setOptionString("secondary-sub-italic", italic)
    MPVLib.setOptionString("secondary-sub-justify", justify)
    MPVLib.setOptionString("secondary-sub-color", textColor)
    MPVLib.setOptionString("secondary-sub-back-color", backgroundColor)
    MPVLib.setOptionString("secondary-sub-border-color", borderColor)
    MPVLib.setOptionString("secondary-sub-border-size", borderSize)
    MPVLib.setOptionString("secondary-sub-border-style", borderStyle)
    MPVLib.setOptionString("secondary-sub-shadow-offset", shadowOffset)
    MPVLib.setOptionString("secondary-sub-scale", subScale)
    // Position secondary subtitle at top (10) instead of bottom to avoid overlap with primary
    MPVLib.setOptionString("secondary-sub-pos", "10")

    // 字号基准：跟随画面（sub-scale-with-window=no）→ 字号按画面高度等比，横竖屏一致。
    // 详见 PlayerActivity.applySubtitlePreferences 里那段说明。
    val withWindow = if (subtitlesPreferences.followPictureScale.get()) "no" else "yes"
    MPVLib.setOptionString("sub-scale-with-window", withWindow)
    MPVLib.setOptionString("secondary-sub-scale-with-window", withWindow)
    MPVLib.setOptionString("sub-scale-by-window", "yes")
    MPVLib.setOptionString("secondary-sub-scale-by-window", "yes")
    // 位置基准：贴画面底部，不落进上下黑边
    MPVLib.setOptionString("sub-use-margins", "no")
    MPVLib.setOptionString("secondary-sub-use-margins", "no")
  }


/**
   * 在 initOptions 阶段挂上 Anime4K shader。
   *
   * ⚠️ 这里**只读**已备好的文件，不再做任何拷贝（清单 #20 必修 2）。
   * 原来这里调 [Anime4KManager.initialize]，它会`assets.list()` + 逐个
   * `assets.open()` 几十个 .glsl —— 而本方法跑在主线程（mpv 初始化必须在主线程）。
   * 现在 IO 那一半由 [prepareAnime4KOnIoThread] 在 IO 线程提前做完，
   * 本方法只负责「把链路字符串写进 mpv 选项」。
   */
  fun applyAnime4KShaders() {
    // 直出模式用的是 mediacodec_embed，没有 GL/libplacebo 渲染器：`glsl-shaders` 无处生效，
    // 顺手设的 `opengl-pbo` 之类 GL 选项也没有宿主 vo。直接跳过，别留一堆无效配置。
    if (decoderPreferences.isDirectOutput()) return
    runCatching {
      val enabled = decoderPreferences.enableAnime4K.get()
      val gpuNextActive = decoderPreferences.gpuNext.get()
      val useVulkan = decoderPreferences.useVulkan.get()

      val shaderChain =
        anime4kManager.resolveChain(
          isEnabled = enabled,
          gpuNextActive = gpuNextActive,
          useVulkan = useVulkan,
          modeStr = decoderPreferences.anime4kMode.get(),
          qualityStr = decoderPreferences.anime4kQuality.get(),
        )

      if (shaderChain.isEmpty()) return

      // OpenGL-only tuning should not be pushed onto the Vulkan backend.
      if (!useVulkan) {
        MPVLib.setOptionString("opengl-pbo", "yes")
        MPVLib.setOptionString("opengl-early-flush", "no")
      }
      // 注：`vd-lavc-dr` 不在这里设 —— 它对所有播放都有益，已挪到 initOptions 的
      // 「解码器侧通用提速」段（原来放在这里导致「不开 Anime4K 就没这层优化」）。

      // Apply shaders (MUST use setOptionString in initOptions!)
      MPVLib.setOptionString("glsl-shaders", shaderChain)
    }.onFailure {
      // Don't crash - just continue without shaders
    }
  }

  /**
   * 在 IO 线程把 Anime4K 的 shader 从 assets 备到内部存储（清单 #20 必修 2）。
   *
   * 必须在 [initialize] 之前调 —— `glsl-shaders` 是 `setOptionString`，
   * 过了初始化期再设就不生效了。
   *
   * 幂等且便宜：有「已拷完」标记文件时只做一次 `exists()` 判断，
   * 连 `assets.list()` 都不进（[Anime4KManager.prepareOnIoThread] 里的快路径）。
   */
  fun prepareAnime4KOnIoThread() {
 runCatching { anime4kManager.prepareOnIoThread() }
      .onFailure { Log.w("MPVView", "Anime4K asset prepare failed", it) }
  }
}
