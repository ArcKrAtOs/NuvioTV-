@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.theme.NuvioTheme

@Composable
internal fun DeviceToolsRows(viewModel: DeviceToolsViewModel = hiltViewModel()) {
    var showDiagnostics by remember { mutableStateOf(false) }
    var presetApplied by remember { mutableStateOf(false) }

    SettingsActionRow(
        title = stringResource(R.string.diagnostics_title),
        subtitle = stringResource(R.string.diagnostics_subtitle),
        onClick = {
            viewModel.runChecks()
            showDiagnostics = true
        }
    )
    SettingsActionRow(
        title = stringResource(R.string.low_end_preset_title),
        subtitle = stringResource(
            if (presetApplied) R.string.low_end_preset_done else R.string.low_end_preset_subtitle
        ),
        onClick = {
            viewModel.applyLowEndPreset()
            presetApplied = true
        }
    )

    if (showDiagnostics) {
        val checks by viewModel.checks.collectAsStateWithLifecycle()
        NuvioDialog(onDismiss = { showDiagnostics = false }, title = stringResource(R.string.diagnostics_title)) {
            checks.forEach { check ->
                val status = stringResource(
                    when (check.status) {
                        SourceStatus.CHECKING -> R.string.diagnostics_checking
                        SourceStatus.OK -> R.string.diagnostics_ok
                        SourceStatus.UNREACHABLE -> R.string.diagnostics_unreachable
                        SourceStatus.NOT_SET_UP -> R.string.diagnostics_not_set_up
                    }
                )
                Text(
                    text = "${check.name}: $status",
                    style = MaterialTheme.typography.bodyLarge,
                    color = NuvioTheme.colors.TextPrimary
                )
            }
        }
    }
}
