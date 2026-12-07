package app.marlboroadvance.mpvex.di

import app.marlboroadvance.mpvex.database.MpvExDatabase
import app.marlboroadvance.mpvex.domain.emby.EmbyVersionLabels
import app.marlboroadvance.mpvex.preferences.AdvancedPreferences
import app.marlboroadvance.mpvex.preferences.AppearancePreferences
import app.marlboroadvance.mpvex.preferences.AppLockPreferences
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import app.marlboroadvance.mpvex.preferences.BrowserPreferences
import app.marlboroadvance.mpvex.preferences.DanmakuPreferences
import app.marlboroadvance.mpvex.preferences.DecoderPreferences
import app.marlboroadvance.mpvex.preferences.FoldersPreferences
import app.marlboroadvance.mpvex.preferences.GesturePreferences
import app.marlboroadvance.mpvex.preferences.GsyPreferences
import app.marlboroadvance.mpvex.preferences.NetworkPreferences
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.preferences.PrivacyPreferences
import app.marlboroadvance.mpvex.preferences.SettingsManager
import app.marlboroadvance.mpvex.preferences.SubtitlesPreferences
import app.marlboroadvance.mpvex.preferences.UaPreferences
import app.marlboroadvance.mpvex.preferences.VlcPreferences
import app.marlboroadvance.mpvex.preferences.preference.AndroidPreferenceStore
import app.marlboroadvance.mpvex.preferences.preference.PreferenceStore
import app.marlboroadvance.mpvex.ui.browser.networkstreaming.toolbox.RenameRuleStore
import app.marlboroadvance.mpvex.ui.player.AudioRouteWatcher
import app.marlboroadvance.mpvex.ui.player.SleepTimerController
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val PreferencesModule =
  module {
    single { AndroidPreferenceStore(androidContext()) }.bind(PreferenceStore::class)

    single { AppearancePreferences(get()) }
    singleOf(::PlayerPreferences)
    singleOf(::GesturePreferences)
    singleOf(::DecoderPreferences)
    singleOf(::SubtitlesPreferences)
    singleOf(::AudioPreferences)
    singleOf(::VlcPreferences)
    singleOf(::AdvancedPreferences)
    singleOf(::NetworkPreferences)
    // 客户端身份（UA）伪装：与网络协议分开，前者每次请求现取、即改即生效
    singleOf(::UaPreferences)
    single { BrowserPreferences(get(), androidContext()) }
    singleOf(::FoldersPreferences)
    singleOf(::GsyPreferences)
    singleOf(::DanmakuPreferences)
    singleOf(::AppLockPreferences)
    singleOf(::PrivacyPreferences)
    singleOf(::SettingsManager)
    // 批量重命名的规则链记忆（单例，构造只依赖 PreferenceStore）
    singleOf(::RenameRuleStore)
    // 多版本媒体的本机版本名（Emby API 不支持写版本名）
    singleOf(::EmbyVersionLabels)
    // 定时关闭：进程级单例，后台播放时也要能到点（不能随 Activity 销毁）
    single { SleepTimerController(get()) }
    // 耳机 / 蓝牙断开自动暂停：同样要活过后台播放期间
    single { AudioRouteWatcher(androidContext(), get()) }
  }
