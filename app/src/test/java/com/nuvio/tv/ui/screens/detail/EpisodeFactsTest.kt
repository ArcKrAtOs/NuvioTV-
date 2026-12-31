package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.R
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeFactsTest {
    @Test
    fun `only finale episode types have a badge`() {
        assertEquals(R.string.episode_season_finale, finaleLabel("finale"))
        assertEquals(R.string.episode_mid_season_finale, finaleLabel("mid_season"))
        assertNull(finaleLabel("standard"))
    }

    @Test
    fun `an episode is unaired only when its date is after today`() {
        val today = LocalDate.of(2026, 12, 30)
        assertTrue(isUnaired("2027-01-05", today))
        assertFalse(isUnaired("2026-12-30", today))
        assertFalse(isUnaired(null, today))
    }

    @Test
    fun `a season synopsis repeating the show is dropped`() {
        assertNull(distinctSeasonOverview("A boy wizard.", "A boy  wizard", null))
        assertEquals("Year two.", distinctSeasonOverview("Year two.", "A boy wizard.", null))
    }

    @Test
    fun `money is shortened and unknown amounts are hidden`() {
        assertEquals("$1.5M", formatMoney(1_500_000))
        assertEquals("$2B", formatMoney(2_000_000_000))
        assertNull(formatMoney(0))
    }
}
