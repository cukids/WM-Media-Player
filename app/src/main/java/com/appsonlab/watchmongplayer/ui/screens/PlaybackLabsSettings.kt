package com.appsonlab.watchmongplayer.ui.screens

import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import com.appsonlab.watchmongplayer.ui.WatchmongUiState
import com.appsonlab.watchmongplayer.ui.WatchmongViewModel
import com.appsonlab.watchmongplayer.ui.theme.WmMuted

@Composable
internal fun PlaybackLabsSettings(state: WatchmongUiState, viewModel: WatchmongViewModel) {
    val settings = state.playbackLabs
    SettingToggleRow(appText(R.string.ui_moments_trim_video), settings.moments) { enabled ->
        viewModel.updatePlaybackLabs { it.copy(moments = enabled) }
    }
    Text(appText(R.string.ui_use_the_scissors_to_select_up_to_two), color = WmMuted, fontSize = 12.sp)
    SettingToggleRow(appText(R.string.ui_play_original_hdr), settings.hdr) { enabled ->
        viewModel.updatePlaybackLabs { it.copy(hdr = enabled) }
    }
    Text(appText(R.string.ui_play_hdr_on_compatible_displays_when_off_request), color = WmMuted, fontSize = 12.sp)
    SettingToggleRow(appText(R.string.ui_play_360_videos), settings.spherical) { enabled ->
        viewModel.updatePlaybackLabs { it.copy(spherical = enabled) }
    }
    Text(appText(R.string.ui_drag_to_look_around_in_equirectangular_videos), color = WmMuted, fontSize = 12.sp)
    SettingToggleRow(appText(R.string.ui_playback_information_overlay), settings.playbackOverlay) { enabled ->
        viewModel.updatePlaybackLabs { it.copy(playbackOverlay = enabled) }
    }
    SettingToggleRow(appText(R.string.ui_volume_boost_6_db), settings.audioBoost) { enabled ->
        viewModel.updatePlaybackLabs { it.copy(audioBoost = enabled) }
    }
    SettingToggleRow(appText(R.string.ui_volume_normalization), settings.audioNormalize) { enabled ->
        viewModel.updatePlaybackLabs { it.copy(audioNormalize = enabled) }
    }
    SettingToggleRow(appText(R.string.ui_liquid_glass), settings.liquidGlass) { enabled ->
        viewModel.updatePlaybackLabs { it.copy(liquidGlass = enabled) }
    }
}

