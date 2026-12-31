package com.nuvio.tv.core.calendar

import com.nuvio.tv.core.util.parseEpisodeReleaseInstant
import com.nuvio.tv.domain.model.EpisodeScheduleResult
import java.time.Duration
import java.time.Instant

private val AHEAD: Duration = Duration.ofDays(14)
private val BEHIND: Duration = Duration.ofDays(1)
private const val PER_SERIES = 4

/** Puts TVmaze's exact hour on the next episodes; anything it does not know keeps the add-on's date. */
internal suspend fun EpisodeScheduleResult.withTvMazeTimes(
    contentId: String,
    now: Instant = Instant.now(),
    airsAt: suspend (String, Int, Int) -> Instant? = TvMazeAirTimes::airsAt
): EpisodeScheduleResult {
    if (this !is EpisodeScheduleResult.Found || !contentId.startsWith("tt")) return this
    val wanted = schedule.episodes
        .filter { episode ->
            val released = parseEpisodeReleaseInstant(episode.released) ?: return@filter false
            released >= now.minus(BEHIND) && released <= now.plus(AHEAD)
        }
        .sortedBy { parseEpisodeReleaseInstant(it.released) }
        .take(PER_SERIES)
    if (wanted.isEmpty()) return this
    val times = wanted.associate { it.videoId to airsAt(contentId, it.season, it.episode) }
    return EpisodeScheduleResult.Found(
        schedule.copy(
            episodes = schedule.episodes.map { episode ->
                times[episode.videoId]?.let { episode.copy(released = it.toString()) } ?: episode
            }
        )
    )
}
