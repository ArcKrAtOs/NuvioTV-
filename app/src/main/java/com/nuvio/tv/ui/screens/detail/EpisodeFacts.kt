package com.nuvio.tv.ui.screens.detail

import androidx.annotation.StringRes
import com.nuvio.tv.R
import com.nuvio.tv.core.util.parseEpisodeReleaseLocalDate
import java.time.LocalDate

data class TmdbEpisodeNote(
    val episodeType: String? = null,
    val guestStars: List<String> = emptyList()
)

@StringRes
internal fun finaleLabel(episodeType: String?): Int? = when (episodeType) {
    "finale" -> R.string.episode_season_finale
    "mid_season" -> R.string.episode_mid_season_finale
    else -> null
}

/** An episode that has not aired yet has no meaningful rating. */
internal fun isUnaired(released: String?, today: LocalDate = LocalDate.now()): Boolean =
    parseEpisodeReleaseLocalDate(released)?.isAfter(today) == true

/** Null when the season's synopsis only repeats the show's. */
internal fun distinctSeasonOverview(overview: String?, vararg showSynopses: String?): String? {
    fun normalize(text: String) = text.filter(Char::isLetterOrDigit).lowercase()
    val own = overview?.takeIf { it.isNotBlank() } ?: return null
    return own.takeUnless { showSynopses.any { it != null && normalize(it) == normalize(own) } }
}
