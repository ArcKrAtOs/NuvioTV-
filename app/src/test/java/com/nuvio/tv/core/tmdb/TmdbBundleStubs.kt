package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbAppendedVideos
import io.mockk.coEvery
import retrofit2.Response

/**
 * Answers the bundled details request out of the single-section stubs a test sets up, the way
 * TMDB's `append_to_response` returns those sections in one body.
 */
internal fun TmdbApi.withBundles(): TmdbApi = also { api ->
    coEvery { api.getMovieBundle(any(), any(), any(), any(), any(), any()) } coAnswers {
        val id = arg<Int>(0)
        val key = arg<String>(1)
        val language = arg<String>(2)
        val details = api.getMovieDetails(id, key, language).body()!!
        Response.success(
            details.copy(
                credits = optional { api.getMovieCredits(id, key, language).body() },
                images = optional { api.getMovieImages(id, key, arg(4)).body() },
                releaseDates = optional { api.getMovieReleaseDates(id, key).body() },
                videos = optional { TmdbAppendedVideos(api.getMovieVideos(id, key, language).body()?.results) }
            )
        )
    }
    coEvery { api.getTvBundle(any(), any(), any(), any(), any(), any()) } coAnswers {
        val id = arg<Int>(0)
        val key = arg<String>(1)
        val language = arg<String>(2)
        val details = api.getTvDetails(id, key, language).body()!!
        Response.success(
            details.copy(
                aggregateCredits = optional { api.getTvAggregateCredits(id, key, language).body() },
                images = optional { api.getTvImages(id, key, arg(4)).body() },
                contentRatings = optional { api.getTvContentRatings(id, key).body() },
                videos = optional { TmdbAppendedVideos(api.getTvVideos(id, key, language).body()?.results) }
            )
        )
    }
}

/** A section the test left unstubbed is absent from the answer. */
private inline fun <T> optional(block: () -> T): T? = runCatching(block).getOrNull()
