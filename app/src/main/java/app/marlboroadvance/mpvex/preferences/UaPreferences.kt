package app.marlboroadvance.mpvex.preferences

import app.marlboroadvance.mpvex.domain.emby.EmbyUaPreset
import app.marlboroadvance.mpvex.domain.emby.EmbyUserAgent
import app.marlboroadvance.mpvex.domain.emby.ResolvedUa
import app.marlboroadvance.mpvex.preferences.preference.PreferenceStore
import app.marlboroadvance.mpvex.preferences.preference.getEnum

/**
 * 客户端身份（UA）偏好。
 *
 * 改动**不需要重启**：UA 是每次请求现取的（见 [EmbyUserAgent]），
 * 换完预设下一次请求就会带新 UA —— 这点与 `apiProtocol`（连接级协商，
 * 必须冷启动）不同，设置页的文案也要按这个差别写。
 */
class UaPreferences(preferenceStore: PreferenceStore) {

  /** 预设身份；[EmbyUaPreset.Custom] 时以 [custom] 为准 */
  val preset = preferenceStore.getEnum("emby_ua_preset", EmbyUaPreset.Default)

  /** 自定义 UA 文本，支持 `[MODEL]` / `[SDK]` 占位符 */
  val custom = preferenceStore.getString("emby_ua_custom", "")

  /** 当前最终生效的身份三件套 */
  fun resolve(): ResolvedUa = EmbyUserAgent.resolve(preset.get(), custom.get())
}
