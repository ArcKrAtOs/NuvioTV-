package com.nuvio.tv.core.tmdb

import com.nuvio.tv.BuildConfig

/**
 * Lightweight runtime holder for user-configurable TMDB overrides synced from
 * [com.nuvio.tv.data.local.TmdbSettingsDataStore]. Avoids threading DataStore through every
 * helper/service constructor while keeping API key fallback and dual-language flags instant.
 */
object TmdbRuntimeConfig {
    @Volatile
    var customApiKey: String = ""

    @Volatile
    var keepEnglishTitlesAndLogos: Boolean = false

    fun apiKey(): String = customApiKey.trim().ifBlank { BuildConfig.TMDB_API_KEY }
}
