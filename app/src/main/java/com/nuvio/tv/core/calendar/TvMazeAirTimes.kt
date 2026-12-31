package com.nuvio.tv.core.calendar

import com.nuvio.tv.core.util.parseEpisodeReleaseInstant
import com.squareup.moshi.Moshi
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * The hour an episode airs, from TVmaze (CC BY-SA). Asked for the few cards due around today, and
 * kept for as long as the app runs.
 */
internal object TvMazeAirTimes {
    private const val BASE = "https://api.tvmaze.com/"

    private class Answer(val airsAt: Instant?)

    private val client by lazy { OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build() }
    private val json = Moshi.Builder().build().adapter(Map::class.java)
    private val showIds = ConcurrentHashMap<String, Int>()
    private val answers = ConcurrentHashMap<String, Answer>()

    /** Null when TVmaze does not know the hour, as for most streaming releases, or cannot be reached. */
    suspend fun airsAt(imdbId: String, season: Int, episode: Int): Instant? {
        val key = "$imdbId|$season|$episode"
        answers[key]?.let { return it.airsAt }
        return withContext(Dispatchers.IO) {
            try {
                val showId = showIds[imdbId]
                    ?: (read("lookup/shows?imdb=$imdbId")?.get("id") as? Number)?.toInt()
                        ?.also { showIds[imdbId] = it }
                    ?: return@withContext null
                val found = read("shows/$showId/episodebynumber?season=$season&number=$episode")
                airInstant(found?.get("airtime") as? String, found?.get("airstamp") as? String)
                    .also { answers[key] = Answer(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun read(path: String): Map<*, *>? =
        client.newCall(Request.Builder().url(BASE + path).build()).execute().use { response ->
            if (response.isSuccessful) response.body?.string()?.let(json::fromJson) else null
        }
}

/** TVmaze fills the airstamp with noon when it has no hour, so an empty airtime means unknown. */
internal fun airInstant(airtime: String?, airstamp: String?): Instant? {
    if (airtime.isNullOrBlank() || airstamp.isNullOrBlank()) return null
    return runCatching { OffsetDateTime.parse(airstamp).toInstant() }.getOrNull()
}

/** The add-on's own hour. A bare date or midnight UTC only stands for the day. */
internal fun timedRelease(released: String?): Instant? {
    val value = released?.trim()?.takeIf { 'T' in it } ?: return null
    return parseEpisodeReleaseInstant(value)?.takeIf { it.epochSecond % SECONDS_PER_DAY != 0L }
}

private const val SECONDS_PER_DAY = 86_400L

/** The viewer's date and the add-on's can differ by a day across time zones. */
internal fun mayAirToday(releaseDate: LocalDate?, today: LocalDate): Boolean =
    releaseDate != null && releaseDate >= today.minusDays(1) && releaseDate <= today.plusDays(1)

/** The local time of an episode still to come today; null otherwise. */
internal fun airingLaterToday(airsAt: Instant?, now: Instant, zone: ZoneId): ZonedDateTime? {
    if (airsAt == null || !airsAt.isAfter(now)) return null
    val local = airsAt.atZone(zone)
    return local.takeIf { it.toLocalDate() == now.atZone(zone).toLocalDate() }
}
