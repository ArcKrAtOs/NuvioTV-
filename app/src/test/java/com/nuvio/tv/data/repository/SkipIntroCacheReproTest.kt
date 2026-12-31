package com.nuvio.tv.data.repository

import com.nuvio.tv.data.remote.api.AniSkipApi
import com.nuvio.tv.data.remote.api.AniSkipInterval
import com.nuvio.tv.data.remote.api.AniSkipResponse
import com.nuvio.tv.data.remote.api.AniSkipResult
import com.nuvio.tv.data.remote.api.IntroDbApi
import com.nuvio.tv.data.remote.api.IntroDbSegment
import com.nuvio.tv.data.remote.api.IntroDbSegmentsResponse
import io.mockk.coEvery
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response

/** Each lookup: first a timeout, then a 503, then data. The third call must still find the data. */
class SkipIntroCacheReproTest {

    private val introDb = mockk<IntroDbApi>()
    private val aniSkip = mockk<AniSkipApi>()
    private val simkl = mockk<SimklIdResolver> {
        coEvery { resolveIds(any(), any(), any(), any()) } returns null
        coEvery { resolveIdsForImdbEpisode(any(), any(), any(), any()) } returns null
    }
    private val repository = SkipIntroRepository(introDb, aniSkip, mockk(), simkl, mockk(), mockk()).also {
        // The local build has no INTRODB_API_URL, which would short-circuit every IntroDB path.
        SkipIntroRepository::class.java.getDeclaredField("introDbConfigured").apply { isAccessible = true }.setBoolean(it, true)
    }

    private fun introDbFailsTwiceThenAnswers() {
        val segment = IntroDbSegment(startSec = 10.0, endSec = 100.0)
        coEvery { introDb.getSegments(any(), any(), any(), any()) } throws IOException("timeout") andThen
            Response.error<IntroDbSegmentsResponse>(503, "".toResponseBody()) andThen
            Response.success(IntroDbSegmentsResponse(intro = segment, outro = segment))
    }

    private fun aniSkipFailsTwiceThenAnswers() {
        coEvery { aniSkip.getSkipTimes(any(), any(), any(), any()) } throws IOException("timeout") andThen
            Response.error<AniSkipResponse>(503, "".toResponseBody()) andThen
            Response.success(
                AniSkipResponse(found = true, results = listOf(AniSkipResult(AniSkipInterval(10.0, 100.0), "op")))
            )
    }

    private suspend fun assertRecovers(lookUp: suspend () -> List<SkipInterval>) {
        assertEquals(listOf(false, false, true), List(3) { lookUp().isNotEmpty() })
    }

    @Test
    fun `movie lookup is not cached after a failure`() = runTest {
        introDbFailsTwiceThenAnswers()
        assertRecovers { repository.getMovieSkipIntervals("tt1") }
    }

    @Test
    fun `episode lookup is not cached after a failure`() = runTest {
        introDbFailsTwiceThenAnswers()
        assertRecovers { repository.getSkipIntervals("tt1", 1, 1) }
    }

    @Test
    fun `mal lookup is not cached after a failure`() = runTest {
        aniSkipFailsTwiceThenAnswers()
        assertRecovers { repository.getSkipIntervalsForMal("1", 1) }
    }

    @Test
    fun `kitsu lookup is not cached after a failure`() = runTest {
        aniSkipFailsTwiceThenAnswers()
        coEvery { simkl.resolveIds(any(), any(), any(), any()) } returns
            SimklIdResolver.ResolvedIds(simklId = 1, type = "anime", mal = "1")
        assertRecovers { repository.getSkipIntervalsForKitsu("1", 1) }
    }
}
