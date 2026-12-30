package com.nuvio.tv.ui.screens.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.tmdb.TmdbUpcomingEpisode
import com.nuvio.tv.ui.theme.NuvioTheme
import java.time.LocalDate

/** The next episode's countdown and the selected season's synopsis. Takes no focus. */
@Composable
internal fun SeasonInfoText(nextEpisode: TmdbUpcomingEpisode?, overview: String?) {
    val days = nextEpisode?.daysFrom(LocalDate.now())
    if (days == null && overview.isNullOrBlank()) return
    Column(
        modifier = Modifier
            .fillMaxWidth(0.7f)
            .padding(start = NuvioTheme.spacing.xxxl, bottom = NuvioTheme.spacing.sm)
    ) {
        if (nextEpisode != null && days != null) {
            val countdown = if (days == 0L) {
                stringResource(R.string.detail_next_episode_today)
            } else {
                pluralStringResource(R.plurals.detail_next_episode_in_days, days.toInt(), days.toInt())
            }
            Text(
                text = "S${nextEpisode.season}E${nextEpisode.episode} · $countdown",
                style = MaterialTheme.typography.labelLarge,
                color = NuvioTheme.colors.TextPrimary,
                maxLines = 1
            )
        }
        if (!overview.isNullOrBlank()) {
            Text(
                text = overview,
                style = MaterialTheme.typography.bodySmall,
                color = NuvioTheme.colors.TextTertiary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
