package com.nuvio.tv.ui.screens.player

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay

/** Marks the position the dialog was opened at; every action saves and closes. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun SkipMarksDialog(
    marks: UserSkipMarks,
    positionMs: Long,
    durationMs: Long,
    onSave: (UserSkipMarks) -> Unit,
    onDismiss: () -> Unit
) {
    val position = positionMs / 1000.0
    val duration = durationMs / 1000.0
    val firstFocus = remember { FocusRequester() }
    fun time(seconds: Double?) = seconds?.let { formatTime((it * 1000).toLong()) } ?: "--:--"

    fun save(updated: UserSkipMarks) {
        onSave(updated)
        onDismiss()
    }

    LaunchedEffect(Unit) {
        delay(100)
        runCatching { firstFocus.requestFocus() }
    }

    val buttonColors = ButtonDefaults.colors(
        focusedContainerColor = NuvioTheme.colors.SecondaryVariant,
        focusedContentColor = NuvioTheme.colors.OnSecondaryVariant
    )

    NuvioDialog(
        onDismiss = onDismiss,
        title = stringResource(R.string.skip_marks_title),
        subtitle = stringResource(
            R.string.skip_marks_summary,
            time(marks.introStartSec),
            time(marks.introEndSec),
            time(marks.endingBeforeEndSec)
        )
    ) {
        Button(
            colors = buttonColors,
            onClick = { save(marks.withIntroStart(position)) },
            modifier = Modifier.fillMaxWidth().focusRequester(firstFocus)
        ) { Text(stringResource(R.string.skip_marks_intro_start, time(position))) }

        if (marks.introStartSec != null && position > marks.introStartSec) {
            Button(
                colors = buttonColors,
                onClick = { save(marks.withIntroEnd(position)) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.skip_marks_intro_end, time(position))) }
        }

        if (duration > 0 && position >= duration / 2 && position < duration) {
            Button(
                colors = buttonColors,
                onClick = { save(marks.withEndingStart(position, duration)) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.skip_marks_ending_start, time(position))) }
        }

        if (!marks.isEmpty) {
            Button(
                colors = buttonColors,
                onClick = { save(UserSkipMarks()) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.skip_marks_clear)) }
        }
    }
}
