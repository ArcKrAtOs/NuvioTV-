@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.data.local.PlayerButtonLayoutStore
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.screens.player.PlayerButton
import com.nuvio.tv.ui.screens.player.PlayerButtonLayout
import com.nuvio.tv.ui.theme.NuvioTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class PlayerButtonsViewModel @Inject constructor(
    private val store: PlayerButtonLayoutStore
) : ViewModel() {
    val layout = store.layout.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerButtonLayout.DEFAULT)

    fun update(change: (PlayerButtonLayout) -> PlayerButtonLayout) {
        viewModelScope.launch { store.update(change) }
    }

    val originalStyle = store.originalStyle.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun toggleOriginalStyle() {
        viewModelScope.launch { store.toggleOriginalStyle() }
    }

    fun reset() {
        viewModelScope.launch { store.reset() }
    }
}

/** The settings row and the dialog where the player buttons are arranged. */
@Composable
internal fun PlayerButtonsRow(viewModel: PlayerButtonsViewModel = hiltViewModel()) {
    var open by remember { mutableStateOf(false) }
    val originalStyle by viewModel.originalStyle.collectAsStateWithLifecycle()
    SettingsActionRow(
        title = stringResource(R.string.player_button_style_title),
        subtitle = stringResource(R.string.player_button_style_sub),
        value = stringResource(
            if (originalStyle) R.string.player_button_style_original else R.string.player_button_style_discs
        ),
        onClick = viewModel::toggleOriginalStyle
    )
    SettingsActionRow(
        title = stringResource(R.string.player_buttons_title),
        subtitle = stringResource(R.string.player_buttons_sub),
        onClick = { open = true }
    )
    if (!open) return
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    NuvioDialog(
        onDismiss = { open = false },
        title = stringResource(R.string.player_buttons_title),
        subtitle = stringResource(R.string.player_buttons_help),
        width = 760.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // The bar first, then the more menu, each in the order the player shows them.
            layout.entries.sortedBy { it.inMore }.forEach { entry ->
                key(entry.button) {
                    val button = entry.button
                    val movable = button != PlayerButton.PLAY_PAUSE
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = playerButtonLabel(button),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (entry.visible) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextSecondary,
                            maxLines = 1
                        )
                        SettingsDialogActionButton(
                            text = stringResource(if (entry.visible) R.string.player_buttons_shown else R.string.player_buttons_hidden),
                            enabled = movable,
                            primary = entry.visible,
                            onClick = { viewModel.update { it.toggleVisible(button) } }
                        )
                        SettingsDialogActionButton(
                            text = stringResource(if (entry.inMore) R.string.player_buttons_in_more else R.string.player_buttons_on_bar),
                            enabled = movable,
                            onClick = { viewModel.update { it.toggleInMore(button) } }
                        )
                        SettingsDialogActionButton(text = "↑", onClick = { viewModel.update { it.move(button, -1) } })
                        SettingsDialogActionButton(text = "↓", onClick = { viewModel.update { it.move(button, 1) } })
                    }
                }
            }
        }
        SettingsDialogActionButton(text = stringResource(R.string.player_buttons_reset), onClick = viewModel::reset)
    }
}

@Composable
private fun playerButtonLabel(button: PlayerButton): String = when (button) {
    PlayerButton.PLAY_PAUSE -> stringResource(R.string.cd_play)
    PlayerButton.NEXT_EPISODE -> stringResource(R.string.next_episode_label)
    PlayerButton.SUBTITLES -> stringResource(R.string.cd_subtitles)
    PlayerButton.AUDIO -> stringResource(R.string.cd_audio_tracks)
    PlayerButton.CHAPTERS -> stringResource(R.string.player_chapters)
    PlayerButton.SKIP_MARKS -> stringResource(R.string.skip_marks_button)
    PlayerButton.SOURCES -> stringResource(R.string.cd_sources)
    PlayerButton.DISC_TITLES -> stringResource(R.string.player_disc_titles)
    PlayerButton.EPISODES -> stringResource(R.string.cd_episodes)
    PlayerButton.PARTY -> stringResource(R.string.party_title)
    PlayerButton.USENET_MONITOR -> "Usenet Live Monitor"
    PlayerButton.SPEED -> stringResource(R.string.cd_playback_speed)
    PlayerButton.ASPECT -> stringResource(R.string.cd_aspect_ratio)
    PlayerButton.ENGINE -> stringResource(R.string.cd_switch_player_engine)
    PlayerButton.EXTERNAL -> stringResource(R.string.cd_open_external_player)
    PlayerButton.STREAM_INFO -> stringResource(R.string.cd_stream_info)
    PlayerButton.REPORT -> stringResource(R.string.player_report_issue)
}
