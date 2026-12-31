package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.core.tmdb.TmdbTitleExtras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeroInfoTest {
    @Test
    fun `the original title shows only for a title not made in English`() {
        fun extras(language: String?, original: String?) =
            TmdbTitleExtras(originalTitle = original, originalLanguage = language)

        assertEquals("La Casa", shownOriginalTitle(extras("es", "La Casa"), "The House"))
        assertNull(shownOriginalTitle(extras("en", "The Home"), "The House"))
        assertNull(shownOriginalTitle(extras("es", "the house"), "The House"))
        assertNull(shownOriginalTitle(extras(null, "La Casa"), "The House"))
        assertNull(shownOriginalTitle(extras("es", null), "The House"))
    }

    @Test
    fun `votes sit inside the TMDB rating and are left out when unknown`() {
        assertEquals("82 (12.3K)", tmdbRatingText(8.2f, formatVotes(12_345)))
        assertEquals("82 (950)", tmdbRatingText(8.2f, formatVotes(950)))
        assertEquals("82", tmdbRatingText(8.2f, formatVotes(0)))
        assertEquals("82", tmdbRatingText(8.2f, formatVotes(null)))
    }
}
