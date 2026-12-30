package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbDetailsResponse
import com.nuvio.tv.data.remote.api.TmdbImage
import com.nuvio.tv.data.remote.api.TmdbImagesResponse
import com.nuvio.tv.data.remote.api.TmdbMovieReleaseDateCountry
import com.nuvio.tv.data.remote.api.TmdbMovieReleaseDateItem
import com.nuvio.tv.data.remote.api.TmdbRecommendationResult
import com.nuvio.tv.data.remote.api.TmdbRecommendationsResponse
import com.nuvio.tv.data.remote.api.TmdbTranslation
import com.nuvio.tv.data.remote.api.TmdbTranslationData
import com.nuvio.tv.data.remote.api.TmdbTranslationsResponse
import com.nuvio.tv.domain.model.ContentType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response

class TmdbBundleTest {

    private fun api(details: TmdbDetailsResponse): TmdbApi = mockk<TmdbApi>().also { api ->
        coEvery { api.getMovieBundle(any(), any(), any(), any(), any(), any()) } returns
            Response.success(details)
        coEvery { api.getMovieImages(any(), any(), any()) } returns Response.success(TmdbImagesResponse())
    }

    @Test
    fun `enrichment and more like this share one request and fall back to English and similar`() = runTest {
        val api = api(
            TmdbDetailsResponse(
                id = 10,
                title = "Film",
                overview = "",
                translations = TmdbTranslationsResponse(
                    listOf(
                        TmdbTranslation(
                            iso6391 = "en",
                            data = TmdbTranslationData(overview = "Synopsis", tagline = "Tagline")
                        )
                    )
                ),
                recommendations = TmdbRecommendationsResponse(results = emptyList()),
                similar = TmdbRecommendationsResponse(
                    results = listOf(TmdbRecommendationResult(id = 11, title = "Similar film"))
                )
            )
        )
        val service = TmdbMetadataService(api)

        val enrichment = service.fetchEnrichment("10", ContentType.MOVIE, "fr")
        val moreLikeThis = service.fetchMoreLikeThis("10", ContentType.MOVIE, "fr")

        assertEquals("Synopsis", enrichment?.description)
        assertEquals("Tagline", enrichment?.extras?.tagline)
        assertEquals(listOf("Similar film"), moreLikeThis.map { it.name })
        coVerify(exactly = 1) { api.getMovieBundle(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a textless backdrop is preferred and the default is kept when it is one`() {
        fun image(path: String, language: String?) = TmdbImage(filePath = path, iso6391 = language)
        val backdrops = listOf(image("/titled", "en"), image("/first", null), image("/second", null))

        assertEquals("/first", selectTextlessBackdrop(backdrops, "/titled"))
        assertEquals("/second", selectTextlessBackdrop(backdrops, "/second"))
        assertEquals("/titled", selectTextlessBackdrop(listOf(image("/titled", "en")), "/titled"))
    }

    @Test
    fun `release dates come from the first preferred region that has them`() {
        fun country(code: String, vararg dates: Pair<Int, String>) = TmdbMovieReleaseDateCountry(
            iso31661 = code,
            releaseDates = dates.map { (type, date) ->
                TmdbMovieReleaseDateItem(type = type, releaseDate = "${date}T00:00:00.000Z")
            }
        )

        val dates = selectReleaseDates(
            countries = listOf(
                country("FR", 3 to "2024-03-06"),
                country("US", 3 to "2024-03-01", 4 to "2024-04-16"),
                country("JP", 5 to "2024-06-01")
            ),
            regions = listOf("FR", "US")
        )

        assertEquals(TmdbReleaseDates("2024-03-06", "2024-04-16", null), dates)
    }
}
