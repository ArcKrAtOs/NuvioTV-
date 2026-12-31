package com.nuvio.tv.core.calendar

import com.nuvio.tv.domain.model.CalendarEpisode
import com.nuvio.tv.domain.model.EpisodeSchedule
import com.nuvio.tv.domain.model.EpisodeScheduleResult
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class TvMazeScheduleTest {
    private val now = Instant.parse("2026-12-31T07:00:00Z")

    private fun episode(number: Int, released: String) =
        CalendarEpisode(videoId = "tt1:1:$number", season = 1, episode = number, released = released)

    private fun schedule(vararg episodes: CalendarEpisode) =
        EpisodeSchedule(name = null, poster = null, background = null, logo = null, episodes = episodes.toList())

    @Test
    fun `only the episodes around now take TVmaze's hour`() = runBlocking {
        val result = EpisodeScheduleResult.Found(
            schedule(episode(1, "2026-10-01"), episode(2, "2026-12-31"), episode(3, "2027-01-07"))
        )
        val tonight = Instant.parse("2026-12-31T20:00:00Z")

        val updated = result.withTvMazeTimes("tt1", now) { _, _, number -> tonight.takeIf { number == 2 } }

        assertEquals(
            listOf("2026-10-01", tonight.toString(), "2027-01-07"),
            (updated as EpisodeScheduleResult.Found).schedule.episodes.map { it.released }
        )
    }

    @Test
    fun `an id TVmaze cannot be asked about is left alone`() = runBlocking {
        val result = EpisodeScheduleResult.Found(schedule(episode(2, "2026-12-31")))

        assertEquals(result, result.withTvMazeTimes("kitsu:1", now) { _, _, _ -> now })
    }
}
