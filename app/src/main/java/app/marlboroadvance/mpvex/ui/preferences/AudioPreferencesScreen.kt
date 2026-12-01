package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headset
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.SurroundSound
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.AudioChannels
import app.marlboroadvance.mpvex.preferences.AudioPreferences
import app.marlboroadvance.mpvex.preferences.VolumeNormalizationStrength
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import kotlinx.serialization.Serializable
import me.zhanghai.compose.preference.ListPreference
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import me.zhanghai.compose.preference.SliderPreference
import me.zhanghai.compose.preference.SwitchPreference
import me.zhanghai.compose.preference.TextFieldPreference
import org.koin.compose.koinInject

@Serializable
object AudioPreferencesScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val preferences = koinInject<AudioPreferences>()

    Scaffold(
      topBar = {
        TopAppBar(
          title = { 
            Text(
              text = stringResource(R.string.pref_audio),
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.primary,
            )
          },
          navigationIcon = {
            IconButton(onClick = backstack::removeLastOrNull) {
              Icon(
                Icons.AutoMirrored.Default.ArrowBack, 
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
              )
            }
          },
        )
      },
    ) { padding ->
      ProvidePreferenceLocals {
        val listState = rememberLazyListState()
        SettingsSpotlightReveal(listState, AudioPreferencesScreen)
        LazyColumn(
          state = listState,
          modifier =
            Modifier
              .fillMaxSize()
              .padding(padding),
        ) {
          item {
            PreferenceSectionHeader(title = stringResource(R.string.pref_audio))
          }
          
          item {
            PreferenceCard {
          val preferredLanguages by preferences.preferredLanguages.collectAsState()
          TextFieldPreference(
            icon = {
              Icon(
                Icons.Outlined.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            },
            value = preferredLanguages,
            onValueChange = { preferences.preferredLanguages.set(it) },
            textToValue = { it },
            modifier = Modifier.settingsAnchor(R.string.pref_preferred_languages),
            title = { Text(stringResource(R.string.pref_preferred_languages), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            summary = {
                if (preferredLanguages.isNotBlank()) {
                  Text(
                    preferredLanguages,
                    color = MaterialTheme.colorScheme.outline,
                  )
                } else {
                  Text(
                    stringResource(R.string.not_set_video_default),
                    color = MaterialTheme.colorScheme.outline,
                  )
                }
              },
            textField = { value, onValueChange, _ ->
              Column {
                Text(stringResource(R.string.pref_audio_preferred_language))
                TextField(
                  value,
                  onValueChange,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            },
          )
          
          PreferenceDivider()
          val audioPitchCorrection by preferences.audioPitchCorrection.collectAsState()
          SwitchPreference(
            icon = {
              Icon(
                Icons.Outlined.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            },
            value = audioPitchCorrection,
            onValueChange = { preferences.audioPitchCorrection.set(it) },
            modifier = Modifier.settingsAnchor(R.string.pref_audio_pitch_correction_title),
            title = { Text(stringResource(R.string.pref_audio_pitch_correction_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            summary = { 
              Text(
                stringResource(R.string.pref_audio_pitch_correction_summary),
                color = MaterialTheme.colorScheme.outline,
              ) 
            },
          )
          
          PreferenceDivider()
          val volumeNormalization by preferences.volumeNormalization.collectAsState()
          SwitchPreference(
            icon = {
              Icon(
                Icons.Outlined.VolumeUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            },
            value = volumeNormalization,
            onValueChange = { preferences.volumeNormalization.set(it) },
            modifier = Modifier.settingsAnchor(R.string.pref_audio_volume_normalization_title),
            title = { Text(stringResource(R.string.pref_audio_volume_normalization_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            summary = { 
              Text(
                stringResource(R.string.pref_audio_volume_normalization_summary),
                color = MaterialTheme.colorScheme.outline,
              ) 
            },
          )
          
          // 夜间模式强度档：只在开关打开时才有意义，关掉就整行不显示，避免误导成"设了没用"
          if (volumeNormalization) {
            PreferenceDivider()
            val normalizationStrength by preferences.normalizationStrength.collectAsState()
            ListPreference(
              icon = {
                Icon(
                  Icons.Outlined.Equalizer,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
              },
              value = normalizationStrength,
              onValueChange = { preferences.normalizationStrength.set(it) },
              values = VolumeNormalizationStrength.entries,
              valueToText = { value -> AnnotatedString(stringResource(value.title)) },
              modifier = Modifier.settingsAnchor(R.string.pref_audio_normalization_strength),
              title = { Text(text = stringResource(id = R.string.pref_audio_normalization_strength), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              summary = {
                Text(
                  text = context.getString(normalizationStrength.title),
                  color = MaterialTheme.colorScheme.outline,
                )
              },
            )
          }

          PreferenceDivider()
          val automaticBackgroundPlayback by preferences.automaticBackgroundPlayback.collectAsState()
          SwitchPreference(
            icon = {
              Icon(
                Icons.Outlined.PlayCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            },
            value = automaticBackgroundPlayback,
            onValueChange = { preferences.automaticBackgroundPlayback.set(it) },
            modifier = Modifier.settingsAnchor(R.string.background_playback_title),
            title = { Text(stringResource(R.string.background_playback_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
          )

          // 耳机断开自动暂停：默认开。关掉的人群是「睡前拔耳机换外放」——
          // 对他们来说自动暂停反而是打断。
          PreferenceDivider()
          val headphoneAutoPause by preferences.headphoneAutoPause.collectAsState()
          SwitchPreference(
            icon = {
              Icon(
                Icons.Outlined.Headset,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            },
            value = headphoneAutoPause,
            onValueChange = { preferences.headphoneAutoPause.set(it) },
            modifier = Modifier.settingsAnchor(R.string.pref_headphone_auto_pause),
            title = {
              Text(
                stringResource(R.string.pref_headphone_auto_pause),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            summary = {
              Text(
                text = stringResource(R.string.pref_headphone_auto_pause_summary),
                color = MaterialTheme.colorScheme.outline,
              )
            },
          )
          
          PreferenceDivider()
          val audioChannel by preferences.audioChannels.collectAsState()
          ListPreference(
            icon = {
              Icon(
                Icons.Outlined.SurroundSound,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            },
            value = audioChannel,
            onValueChange = { preferences.audioChannels.set(it) },
            values = AudioChannels.entries,
            valueToText = { value -> AnnotatedString(stringResource(value.title)) },
            modifier = Modifier.settingsAnchor(R.string.pref_audio_channels),
            title = { Text(text = stringResource(id = R.string.pref_audio_channels), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            summary = { 
              Text(
                text = context.getString(audioChannel.title),
                color = MaterialTheme.colorScheme.outline,
              ) 
            },
          )
          
          PreferenceDivider()
          val volumeBoostCap by preferences.volumeBoostCap.collectAsState()
          SliderPreference(
            icon = {
              Icon(
                Icons.Outlined.Bolt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            },
            value = volumeBoostCap.toFloat(),
            onValueChange = { preferences.volumeBoostCap.set(it.toInt()) },
            modifier = Modifier.settingsAnchor(R.string.pref_audio_volume_boost_cap),
            title = { Text(stringResource(R.string.pref_audio_volume_boost_cap), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            valueRange = 0f..200f,
            summary = {
              Text(
                if (volumeBoostCap == 0) {
                  stringResource(R.string.generic_disabled)
                } else {
                  volumeBoostCap.toString()
                },
                color = MaterialTheme.colorScheme.outline,
              )
            },
            onSliderValueChange = { preferences.volumeBoostCap.set(it.toInt()) },
            sliderValue = volumeBoostCap.toFloat(),
          )
            }
          }
        }
      }
    }
  }
}
