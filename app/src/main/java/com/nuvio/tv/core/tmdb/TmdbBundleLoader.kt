package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbDetailsResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.ConcurrentHashMap

/** Kept small: a long series' aggregate credits are heavy, and TV boxes have little heap. */
private const val MAX_CACHED_BUNDLES = 6

private const val SHARED_SECTIONS =
    "images,alternative_titles,videos,recommendations,similar,translations,external_ids"

/**
 * Loads a title's details page data in one `append_to_response` request. Enrichment and
 * "More like this" start together, so they share the request in flight.
 */
internal class TmdbBundleLoader(private val tmdbApi: TmdbApi) {
    private val cache = object : LinkedHashMap<String, TmdbDetailsResponse>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, TmdbDetailsResponse>): Boolean =
            size > MAX_CACHED_BUNDLES
    }
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<TmdbDetailsResponse?>>()

    suspend fun load(
        tmdbId: Int,
        tmdbType: String,
        language: String,
        apiKey: String
    ): TmdbDetailsResponse? {
        val key = "$tmdbType:$tmdbId:$language"
        synchronized(cache) { cache[key] }?.let { return it }
        val request = CompletableDeferred<TmdbDetailsResponse?>()
        inFlight.putIfAbsent(key, request)?.let { return it.await() }
        try {
            val baseLanguage = language.substringBefore("-")
            val imageLanguages = listOf(baseLanguage, language, "en", "null").distinct().joinToString(",")
            val videoLanguages = listOf(baseLanguage, "en", "null").distinct().joinToString(",")
            val response = if (tmdbType == "tv") {
                tmdbApi.getTvBundle(
                    tmdbId, apiKey, language,
                    "aggregate_credits,content_ratings,$SHARED_SECTIONS",
                    imageLanguages, videoLanguages
                )
            } else {
                tmdbApi.getMovieBundle(
                    tmdbId, apiKey, language,
                    "credits,release_dates,$SHARED_SECTIONS",
                    imageLanguages, videoLanguages
                )
            }
            val body = response.body()
            if (body != null) synchronized(cache) { cache[key] = body }
            request.complete(body)
            return body
        } catch (e: CancellationException) {
            request.cancel(e)
            throw e
        } catch (e: Exception) {
            request.completeExceptionally(e)
            throw e
        } finally {
            inFlight.remove(key, request)
        }
    }
}
