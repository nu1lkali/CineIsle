package app.marlboroadvance.mpvex.presentation.analytics

import android.content.Context
import android.util.Log
import app.marlboroadvance.mpvex.BuildConfig

/**
 * 友盟 U-App（统计）/ U-APM（性能）/ U-Push（推送）的接入层。
 *
 * ## 为什么不直接 `import com.umeng.analytics.MobclickAgent`
 *
 * 三套 SDK 只打进 `standard` / `playstore` 两个风味（依赖写在 build.gradle.kts 的
 * **风味专属**配置里）。`fdroid` 风味按 F-Droid 的分发要求不带任何第三方统计 /
 * 上报 SDK，因此在那个变体里 `com.umeng.**` 这个包**根本不存在** —— 一旦写成
 * 编译期引用，fdroid 变体直接编译失败。走反射后：类在就正常初始化，类不在就静默跳过。
 *
 * ## 初始化顺序（改之前先读）
 *
 * 1. `UMConfigure.init(context, appkey, channel, deviceType, pushSecret)` —— 统计与
 *    APM 共用的基础库，必须最先调。**U-APM 不是额外一步**：它随 common 一起起来，
 *    `apm` 坐标在就能自己采集崩溃 / ANR / 启动耗时，不需要我们再调任何接口。
 * 2. `MobclickAgent.setPageCollectionMode(AUTO)` —— 页面停留由 SDK 自己跟，
 *    不往现有 Activity 里塞 `onResume/onPause`，业务代码零改动。
 * 3. `PushAgent.getInstance(context).register()` —— 必须在 1 之后，否则拿不到配置。
 *
 * ⚠️ **Message Secret 不在这里**：它只用于服务端「推送到达 / 点击」回查，客户端
 *    SDK 初始化不需要，传 null 即可。把它写进包等于把服务端凭据交给反编译者。
 *
 * ## 隐私合规
 *
 * 这三套 SDK 都会采集设备与使用信息，所以**只能在用户同意隐私政策之后**调用 ——
 * 调用点是 [app.marlboroadvance.mpvex.App.runConsentedStartup]，不是 `onCreate`。
 *
 * ## 失败不抛
 *
 * 上报与推送都是锦上添花，任何一步失败都只记日志：绝不能因为 SDK 起不来让 App 起不来。
 */
internal object UmengReporter {
  private const val TAG = "UmengReporter"

  private const val CLASS_UM_CONFIG = "com.umeng.commonsdk.UMConfigure"
  private const val CLASS_MOB_CLICK = "com.umeng.analytics.MobclickAgent"
  private const val CLASS_PAGE_MODE = "com.umeng.analytics.MobclickAgent\$PageMode"
  private const val CLASS_PUSH_AGENT = "com.umeng.message.PushAgent"

  /** 是否已经初始化过（`App` 只在进程启动时跑一次，这里主要防重复调用）。 */
  @Volatile
  private var initialized = false

  /** 推送是否注册成功，供设置页 / 排查时读取。 */
  @Volatile
  var pushRegistered = false
    private set

  /**
   * 初始化统计、APM 与推送。
   *
   * @param context 任意 Context，内部只取 applicationContext
   */
  fun init(context: Context) {
    if (initialized) return
    if (!BuildConfig.ENABLE_UMENG) {
      Log.i(TAG, "skip: 当前风味不包含友盟 SDK")
      return
    }
    val appKey = BuildConfig.UMENG_APP_KEY
    if (appKey.isBlank()) {
      Log.i(TAG, "skip: 未配置友盟 AppKey")
      return
    }
    val app = context.applicationContext
    runCatching { initConfigure(app, appKey) }
      .onFailure {
        Log.w(TAG, "UMConfigure init failed: ${it.message}", it)
        return
      }
    // 页面采集模式：AUTO 让 SDK 自己跟踪 Activity，业务侧不需要改任何生命周期代码
    runCatching { enableAutoPageCollection() }
      .onFailure { Log.w(TAG, "page collection mode failed: ${it.message}", it) }
    // 推送：必须在 UMConfigure.init 之后；失败只影响推送，不影响统计与 APM
    runCatching { registerPush(app) }
      .onSuccess {
        pushRegistered = true
        Log.i(TAG, "push register dispatched")
      }
      .onFailure { Log.w(TAG, "push register failed: ${it.message}", it) }

    initialized = true
    Log.i(
      TAG,
      "init ok: channel=${BuildConfig.UMENG_CHANNEL} version=${BuildConfig.VERSION_NAME} " +
        "debug=${BuildConfig.DEBUG}",
    )
  }

  /** `UMConfigure.init(Context, String, String, int, String)` —— 五个参数的重载。 */
  private fun initConfigure(context: Context, appKey: String) {
    val config = Class.forName(CLASS_UM_CONFIG)
    if (BuildConfig.DEBUG) {
      // 调试包打开 SDK 日志，真机验证时 logcat 能直接看到初始化与上报
      runCatching {
        config.getMethod("setLogEnabled", java.lang.Boolean.TYPE)
          .invoke(null, true)
      }
    }
    // DEVICE_TYPE_PHONE 是 UMConfigure 上的静态 int 字段（值 1），不写死字面量以免版本间调整
    val deviceTypePhone = config.getField("DEVICE_TYPE_PHONE").getInt(null)
    config
      .getMethod(
        "init",
        Context::class.java,
        String::class.java,
        String::class.java,
        Int::class.javaPrimitiveType,
        String::class.java,
      )
      .invoke(null, context, appKey, BuildConfig.UMENG_CHANNEL, deviceTypePhone, null)
  }

  /** `MobclickAgent.setPageCollectionMode(MobclickAgent.PageMode.AUTO)`。 */
  private fun enableAutoPageCollection() {
    val mobclick = Class.forName(CLASS_MOB_CLICK)
    val pageMode = Class.forName(CLASS_PAGE_MODE)
    val auto = pageMode.enumConstants
      .filterNotNull()
      .firstOrNull { (it as Enum<*>).name == "AUTO" }
      ?: return
    mobclick.getMethod("setPageCollectionMode", pageMode).invoke(null, auto)
  }

  /** `PushAgent.getInstance(context).register()`（异步，出错由 SDK 自己回调）。 */
  private fun registerPush(context: Context) {
    val agent = Class.forName(CLASS_PUSH_AGENT)
      .getMethod("getInstance", Context::class.java)
      .invoke(null, context)
      ?: return
    agent.javaClass.getMethod("register").invoke(agent)
  }
}
