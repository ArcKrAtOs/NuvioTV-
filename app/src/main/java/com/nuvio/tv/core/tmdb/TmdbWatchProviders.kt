package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbWatchProvidersResponse

private const val MAX_PROVIDERS = 4

/** Services that stream the title in [country] without buying or renting it. */
internal fun streamingProviderNames(response: TmdbWatchProvidersResponse?, country: String): List<String> {
    val results = response?.results.orEmpty()
    val local = results[country.uppercase()] ?: results["US"] ?: return emptyList()
    return (local.flatrate.orEmpty() + local.free.orEmpty() + local.ads.orEmpty())
        .mapNotNull { it.name?.takeIf(String::isNotBlank) }
        .distinct()
        .take(MAX_PROVIDERS)
}
