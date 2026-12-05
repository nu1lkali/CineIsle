package app.marlboroadvance.mpvex.preferences

import app.marlboroadvance.mpvex.preferences.preference.PreferenceStore

/**
 * 隐私相关偏好。
 *
 * 与 [AppLockPreferences] 的分工：那边管「回到前台要不要重新验证」，
 * 这边管「离开应用时画面本身要不要露出来」—— 两件事互不替代。
 */
class PrivacyPreferences(preferenceStore: PreferenceStore) {

  /**
   * 任务视图（最近任务）中隐藏页面画面。
   *
   * 默认开启：应用里是媒体库、收藏、播放记录，缩略图被旁人看到就构成内容泄露；
   * 而这一项**不影响**应用内截图、录屏与投屏，代价只是任务视图里显示应用图标，
   * 因此按「隐私优先」给默认值，用户仍可在设置中关闭。
   */
  val hideInRecents = preferenceStore.getBoolean("privacy_hide_in_recents", true)
}
