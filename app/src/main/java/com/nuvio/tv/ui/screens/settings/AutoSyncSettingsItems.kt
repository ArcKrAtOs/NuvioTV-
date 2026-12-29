package com.nuvio.tv.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.tv.R
import com.nuvio.tv.ui.screens.player.autosync.AutoSyncOsdDisplayMode
import com.nuvio.tv.ui.screens.player.autosync.AutoSyncPreferences

/** AutoSync-owned settings rows; keeps AutoSync state out of NuvioTV PlayerSettingsDataStore. */
@Composable
internal fun autoSyncSettingsItems(enabled: Boolean) {
    val context = LocalContext.current
    AutoSyncPreferences.ensureLoaded(context)
    val checked by AutoSyncPreferences.enabled.collectAsStateWithLifecycle()

    SettingsToggleRow(
        title = stringResource(R.string.autosync_setting_title),
        subtitle = stringResource(R.string.autosync_setting_description),
        checked = checked,
        onToggle = { AutoSyncPreferences.setEnabled(context, !checked) },
        enabled = enabled,
    )

    // Tolerance only matters while AutoSync is on.
    if (checked) {
        val toleranceMs by AutoSyncPreferences.syncToleranceMs.collectAsStateWithLifecycle()

        SliderSettingsItem(
            title = stringResource(R.string.autosync_tolerance_title),
            subtitle = stringResource(R.string.autosync_tolerance_description),
            values = AutoSyncPreferences.syncToleranceOptionsMs,
            selected = toleranceMs,
            valueText = if (toleranceMs > 0) {
                stringResource(R.string.autosync_tolerance_value, toleranceMs)
            } else {
                stringResource(R.string.autosync_tolerance_off)
            },
            onValueChange = { AutoSyncPreferences.setSyncToleranceMs(context, it) },
            enabled = enabled,
        )

        val displayMode by AutoSyncPreferences.osdDisplayMode.collectAsStateWithLifecycle()
        var showDisplayDialog by remember { mutableStateOf(false) }
        SettingsActionRow(
            title = stringResource(R.string.autosync_osd_display_title),
            subtitle = stringResource(R.string.autosync_osd_display_description),
            value = osdDisplayLabel(displayMode),
            enabled = enabled,
            onClick = { showDisplayDialog = true },
        )
        if (showDisplayDialog) {
            SettingsSingleChoiceDialog(
                title = stringResource(R.string.autosync_osd_display_title),
                subtitle = stringResource(R.string.autosync_osd_display_description),
                options = AutoSyncOsdDisplayMode.entries.map { mode ->
                    SettingsPickerOption(mode, osdDisplayLabel(mode), osdDisplayDescription(mode))
                },
                selectedValue = displayMode,
                onOptionSelected = { mode ->
                    AutoSyncPreferences.setOsdDisplayMode(context, mode)
                    showDisplayDialog = false
                },
                onDismiss = { showDisplayDialog = false },
                width = 460.dp,
                maxHeight = 420.dp,
            )
        }
    }
}

@Composable
private fun osdDisplayLabel(mode: AutoSyncOsdDisplayMode): String = stringResource(
    when (mode) {
        AutoSyncOsdDisplayMode.OFF -> R.string.autosync_osd_display_off
        AutoSyncOsdDisplayMode.ICON_ONLY -> R.string.autosync_osd_display_icon
        AutoSyncOsdDisplayMode.ICON_AND_TEXT -> R.string.autosync_osd_display_icon_text
    },
)

@Composable
private fun osdDisplayDescription(mode: AutoSyncOsdDisplayMode): String = stringResource(
    when (mode) {
        AutoSyncOsdDisplayMode.OFF -> R.string.autosync_osd_display_off_description
        AutoSyncOsdDisplayMode.ICON_ONLY -> R.string.autosync_osd_display_icon_description
        AutoSyncOsdDisplayMode.ICON_AND_TEXT -> R.string.autosync_osd_display_icon_text_description
    },
)
