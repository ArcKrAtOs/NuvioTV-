package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbCountryProviders
import com.nuvio.tv.data.remote.api.TmdbProvider
import com.nuvio.tv.data.remote.api.TmdbWatchProvidersResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TmdbWatchProvidersTest {
    private fun providers(vararg names: String) = TmdbCountryProviders(flatrate = names.map { TmdbProvider(it) })

    @Test
    fun `the local country wins and US is the fallback`() {
        val response = TmdbWatchProvidersResponse(mapOf("MA" to providers("A", "A", "B"), "US" to providers("C")))

        assertEquals(listOf("A", "B"), streamingProviderNames(response, "ma"))
        assertEquals(listOf("C"), streamingProviderNames(response, "FR"))
        assertEquals(emptyList<String>(), streamingProviderNames(null, "FR"))
    }

    @Test
    fun `turning the facts off keeps what drives badges and providers`() {
        val extras = TmdbTitleExtras(imdbId = "tt1", tagline = "x", budget = 5L, watchProviders = listOf("A"))
        val stripped = extras.withoutFacts()

        assertNull(stripped.tagline)
        assertNull(stripped.budget)
        assertEquals("tt1" to listOf("A"), stripped.imdbId to stripped.watchProviders)
    }
}
