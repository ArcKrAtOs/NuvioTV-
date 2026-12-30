package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.repository.SkipInterval
import com.nuvio.tv.data.repository.SkipIntroRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SkipIntroFetchRetryTest {

    private fun controller(testScope: TestScope, repository: SkipIntroRepository, type: String): PlayerRuntimeController {
        var key: String? = null
        return mockk(relaxed = true) {
            every { skipIntroEnabled } returns true
            every { contentType } returns type
            every { currentVideoId } returns null
            every { scope } returns testScope
            every { skipIntroRepository } returns repository
            every { skipIntroFetchedKey } answers { key }
            every { skipIntroFetchedKey = any() } answers { key = firstArg() }
            every { apiSkipIntervals } returns emptyList()
            every { chapterSkipIntervals } returns emptyList()
            every { skipIntervals } returns emptyList()
        }
    }

    private val found = listOf(SkipInterval(10.0, 100.0, "intro", "introdb"))

    @Test
    fun `a timed out movie fetch can be retried`() = runTest {
        var calls = 0
        val repository = mockk<SkipIntroRepository> {
            coEvery { getMovieSkipIntervals(any(), any()) } coAnswers {
                if (++calls == 1) delay(20_000L)
                found
            }
        }
        val controller = controller(this, repository, "movie")

        repeat(2) {
            controller.fetchSkipIntervals("tt1", null, null)
            advanceUntilIdle()
        }

        coVerify(exactly = 2) { repository.getMovieSkipIntervals(any(), any()) }
    }

    @Test
    fun `a timed out episode fetch can be retried`() = runTest {
        var calls = 0
        val repository = mockk<SkipIntroRepository> {
            coEvery { getSkipIntervals(any(), any(), any()) } coAnswers {
                if (++calls == 1) delay(20_000L)
                found
            }
        }
        val controller = controller(this, repository, "other")

        repeat(2) {
            controller.fetchSkipIntervals("tt1", 1, 1)
            advanceUntilIdle()
        }

        coVerify(exactly = 2) { repository.getSkipIntervals(any(), any(), any()) }
    }

    @Test
    fun `a fetch that stays empty is tried twice and can be asked again later`() = runTest {
        val repository = mockk<SkipIntroRepository> {
            coEvery { getSkipIntervals(any(), any(), any()) } returns emptyList()
        }
        val controller = controller(this, repository, "other")

        repeat(2) {
            controller.fetchSkipIntervals("tt1", 1, 1)
            advanceUntilIdle()
        }

        coVerify(exactly = 4) { repository.getSkipIntervals(any(), any(), any()) }
    }
}
