package com.nuvio.tv.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.tmdb.TmdbRuntimeConfig
import com.nuvio.tv.data.local.ImagePerformancePreferences
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request

enum class SourceStatus { CHECKING, OK, UNREACHABLE, NOT_SET_UP }

data class SourceCheck(val name: String, val status: SourceStatus)

internal data class Source(val name: String, val url: String, val setUp: Boolean)

@HiltViewModel
class DeviceToolsViewModel @Inject constructor(
    okHttpClient: OkHttpClient,
    private val layoutPreferences: LayoutPreferenceDataStore,
    private val imagePreferences: ImagePerformancePreferences,
    private val tmdbSettings: TmdbSettingsDataStore
) : ViewModel() {

    private val client = okHttpClient.newBuilder().callTimeout(8, TimeUnit.SECONDS).cache(null).build()
    private val _checks = MutableStateFlow<List<SourceCheck>>(emptyList())
    val checks = _checks.asStateFlow()

    /** Only says whether each source is set up and answers; no key or address is shown. */
    fun runChecks() {
        val sources = listOf(
            Source("TMDB", "https://api.themoviedb.org/3/", TmdbRuntimeConfig.apiKey().isNotBlank()),
            Source("IntroDB", BuildConfig.INTRODB_API_URL, BuildConfig.INTRODB_API_URL.isNotBlank()),
            Source("AniSkip", "https://api.aniskip.com/v2/", true),
            Source("Trakt", "https://api.trakt.tv/", BuildConfig.TRAKT_CLIENT_ID.isNotBlank()),
            Source("Simkl", "https://api.simkl.com/", BuildConfig.SIMKL_CLIENT_ID.isNotBlank()),
            Source("MDBList", "https://api.mdblist.com/", BuildConfig.MDBLIST_CLIENT_ID.isNotBlank())
        )
        _checks.value = sources.map {
            SourceCheck(it.name, if (it.setUp) SourceStatus.CHECKING else SourceStatus.NOT_SET_UP)
        }
        viewModelScope.launch(Dispatchers.IO) {
            _checks.value = sources.map { source ->
                async {
                    SourceCheck(
                        source.name,
                        when {
                            !source.setUp -> SourceStatus.NOT_SET_UP
                            answers(source.url) -> SourceStatus.OK
                            else -> SourceStatus.UNREACHABLE
                        }
                    )
                }
            }.awaitAll()
        }
    }

    /** Any HTTP answer counts, an error code included; a server fault does not. */
    private fun answers(url: String): Boolean = runCatching {
        client.newCall(Request.Builder().url(url).get().build()).execute().use { it.code < 500 }
    }.getOrDefault(false)

    /** Turns off what costs the most memory on small devices; each setting can be turned back on. */
    fun applyLowEndPreset() {
        viewModelScope.launch {
            layoutPreferences.setFocusedPosterBackdropExpandEnabled(false)
            layoutPreferences.setFocusedPosterBackdropTrailerEnabled(false)
            tmdbSettings.setUseSeasonPosters(false)
            imagePreferences.setRgb565Enabled(true)
        }
    }
}
