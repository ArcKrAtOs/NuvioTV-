package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbDetailsResponse
import com.nuvio.tv.data.remote.api.TmdbImage
import com.nuvio.tv.data.remote.api.TmdbMovieReleaseDateCountry
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** TMDB release type ids. "Physical" covers Blu-ray and DVD: TMDB does not tell them apart. */
private const val RELEASE_TYPE_THEATRICAL_LIMITED = 2
private const val RELEASE_TYPE_THEATRICAL = 3
private const val RELEASE_TYPE_DIGITAL = 4
private const val RELEASE_TYPE_PHYSICAL = 5

/** Light text and release facts about a title. Dates are ISO `yyyy-MM-dd`. */
data class TmdbTitleExtras(
    val imdbId: String? = null,
    val originalTitle: String? = null,
    val tagline: String? = null,
    val voteCount: Int? = null,
    val ageRating: String? = null,
    val budget: Long? = null,
    val revenue: Long? = null,
    val theatricalReleaseDate: String? = null,
    val digitalReleaseDate: String? = null,
    val physicalReleaseDate: String? = null,
    val nextEpisode: TmdbUpcomingEpisode? = null,
    val watchProviders: List<String> = emptyList(),
    val originalLanguage: String? = null
) {
    /** For viewers who turned the facts off: the rest still drives badges and countdowns. */
    fun withoutFacts(): TmdbTitleExtras =
        copy(
            originalTitle = null, tagline = null, voteCount = null, budget = null, revenue = null,
            theatricalReleaseDate = null, digitalReleaseDate = null, physicalReleaseDate = null
        )
}

data class TmdbUpcomingEpisode(
    val season: Int,
    val episode: Int,
    val name: String?,
    val airDate: LocalDate
) {
    /** Whole days until the episode airs, or null once the date has passed. */
    fun daysFrom(today: LocalDate): Long? =
        ChronoUnit.DAYS.between(today, airDate).takeIf { it >= 0 }
}

/**
 * The first backdrop without text on it. The title's own default is kept when it is one of them, or
 * when TMDB has no textless backdrop at all.
 */
internal fun selectTextlessBackdrop(backdrops: List<TmdbImage>, defaultPath: String?): String? {
    val textless = backdrops
        .filter { it.iso6391.isNullOrBlank() || it.iso6391 == "xx" }
        .mapNotNull { it.filePath?.takeIf(String::isNotBlank) }
    return defaultPath?.takeIf { it in textless } ?: textless.firstOrNull() ?: defaultPath
}

internal data class TmdbReleaseDates(
    val theatrical: String?,
    val digital: String?,
    val physical: String?
)

/**
 * The earliest date of each kind in the first of [regions] that has one. A date from a region
 * outside the list is not used, since it says nothing about when the title is out for the viewer.
 */
internal fun selectReleaseDates(
    countries: List<TmdbMovieReleaseDateCountry>,
    regions: List<String>
): TmdbReleaseDates {
    val byRegion = countries.associateBy { it.iso31661?.uppercase() }
    fun dateOf(vararg types: Int): String? = types.asList().firstNotNullOfOrNull { type ->
        regions.firstNotNullOfOrNull { region ->
            byRegion[region]?.releaseDates.orEmpty()
                .filter { it.type == type }
                .mapNotNull { it.releaseDate?.take(10)?.takeIf(String::isNotBlank) }
                .minOrNull()
        }
    }
    return TmdbReleaseDates(
        theatrical = dateOf(RELEASE_TYPE_THEATRICAL, RELEASE_TYPE_THEATRICAL_LIMITED),
        digital = dateOf(RELEASE_TYPE_DIGITAL),
        physical = dateOf(RELEASE_TYPE_PHYSICAL)
    )
}

internal fun TmdbDetailsResponse.upcomingEpisode(): TmdbUpcomingEpisode? {
    val next = nextEpisodeToAir ?: return null
    val airDate = next.airDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    return TmdbUpcomingEpisode(
        season = next.seasonNumber ?: return null,
        episode = next.episodeNumber ?: return null,
        name = next.name?.takeIf { it.isNotBlank() },
        airDate = airDate
    )
}
