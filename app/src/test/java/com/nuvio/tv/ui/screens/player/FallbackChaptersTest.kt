package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.repository.SkipInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FallbackChaptersTest {
    private val cached = CachedChapters(1_200_000, listOf(PlayerChapter(0, null), PlayerChapter(90_000, "Intro")))

    @Test
    fun `remembered chapters survive storage and fit only the same cut`() {
        assertEquals(cached, CachedChapters.decode(cached.encode()))
        assertNull(CachedChapters.decode("junk"))
        assertTrue(cached.fits(1_202_000))
        assertFalse(cached.fits(1_260_000))
    }

    @Test
    fun `segments become chapters and nothing is made without them`() {
        val intervals = listOf(
            SkipInterval(30.0, 90.0, "intro", "introdb"),
            SkipInterval(1_100.0, 1_200.0, "outro", "introdb")
        )

        assertEquals(
            listOf(
                PlayerChapter(0, null),
                PlayerChapter(30_000, "Intro"),
                PlayerChapter(90_000, null),
                PlayerChapter(1_100_000, "Credits")
            ),
            chaptersFromIntervals(intervals, 1_200_000)
        )
        assertEquals(emptyList<PlayerChapter>(), chaptersFromIntervals(emptyList(), 1_200_000))
    }
}
