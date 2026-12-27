package com.nuvio.tv.ui.screens.home

import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.util.parseEpisodeReleaseInstant
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.WatchProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun Collection<Pair<Int, Int>>.episodesLeftFrom(season: Int, episode: Int): Int? =
    count { (s, e) -> s > season || (s == season && e >= episode) }.takeIf { it > 0 }

/** An episode with no date after the last dated one isn't out yet. A show with no dates at all counts in full. */
private fun <V> List<V>.releasedEpisodeKeys(
    season: (V) -> Int?,
    episode: (V) -> Int?,
    released: (V) -> String?
): Set<Pair<Int, Int>> {
    val keyed = mapNotNull { video ->
        val s = season(video) ?: return@mapNotNull null
        val e = episode(video) ?: return@mapNotNull null
        (s to e) to released(video)
    }
    val lastDated = keyed.filter { (_, date) -> parseEpisodeReleaseInstant(date) != null }
        .map { (key, _) -> key }
        .maxWithOrNull(compareBy({ it.first }, { it.second }))
    return keyed.mapTo(mutableSetOf()) { (key, _) -> key }.filterTo(mutableSetOf()) { (s, e) ->
        lastDated == null || s < lastDated.first || (s == lastDated.first && e <= lastDated.second)
    }
}

private fun cwTypeCandidates(type: String): List<String> =
    listOf(type, "series", "tv").distinct()

internal fun CwMetaSummary.episodeKeys(): Set<Pair<Int, Int>> =
    watchableEpisodes().releasedEpisodeKeys({ it.season }, { it.episode }, { it.released })

private fun Meta.episodeKeys(): Set<Pair<Int, Int>> =
    watchableEpisodes().releasedEpisodeKeys({ it.season }, { it.episode }, { it.released })

private fun HomeViewModel.cwSummaryFor(type: String, id: String): CwMetaSummary? =
    cwMetaCache["$type:$id"] ?: cwMetaCache["series:$id"] ?: cwMetaCache["tv:$id"]

private fun ContinueWatchingItem.countsEpisodesLeft(): Boolean = !shufflePlayback && when (this) {
    is ContinueWatchingItem.InProgress ->
        progress.season != null && progress.episode != null && isSeriesType(progress.contentType)
    is ContinueWatchingItem.NextUp -> isSeriesType(info.contentType)
}

internal fun keptEpisodeLists(
    current: Map<String, Set<Pair<Int, Int>>>,
    items: List<ContinueWatchingItem>,
    known: (type: String, id: String) -> Set<Pair<Int, Int>>?
): Map<String, Set<Pair<Int, Int>>> {
    val shown = items.filter { it.countsEpisodesLeft() }
    val next = LinkedHashMap<String, Set<Pair<Int, Int>>>()
    shown.forEach { item ->
        val id = item.contentId()
        val list = known(item.contentType(), id) ?: current[id]
        if (list != null) next[id] = list
    }
    return if (next == current) current else next
}

internal fun List<ContinueWatchingItem>.missingEpisodeLists(
    lists: Map<String, Set<Pair<Int, Int>>>
): List<ContinueWatchingItem> =
    filter { it.countsEpisodesLeft() && it.contentId() !in lists }.distinctBy { it.contentId() }

internal fun List<ContinueWatchingItem>.withEpisodesLeft(
    lists: Map<String, Set<Pair<Int, Int>>>
): List<ContinueWatchingItem> = withEpisodesLeft { _, id -> lists[id] }

internal fun List<ContinueWatchingItem>.withEpisodesLeft(
    episodesFor: (type: String, id: String) -> Collection<Pair<Int, Int>>?
): List<ContinueWatchingItem> = map { item ->
    if (!item.countsEpisodesLeft()) return@map item
    when (item) {
        is ContinueWatchingItem.InProgress -> {
            val progress = item.progress
            val left = episodesFor(progress.contentType, progress.contentId)
                ?.episodesLeftFrom(progress.season!!, progress.episode!!)
            if (left == item.episodesLeft) item else item.copy(episodesLeft = left)
        }
        is ContinueWatchingItem.NextUp -> {
            val info = item.info
            val left = episodesFor(info.contentType, info.contentId)?.episodesLeftFrom(info.season, info.episode)
            if (left == item.episodesLeft) item else item.copy(episodesLeft = left)
        }
    }
}

private fun HomeViewModel.knownEpisodeKeys(type: String, id: String): Set<Pair<Int, Int>>? =
    synchronized(cwMetaCache) { cwSummaryFor(type, id) }?.episodeKeys()
        ?: cwTypeCandidates(type).firstNotNullOfOrNull { metaRepository.getCachedMeta(it, id) }?.episodeKeys()

private fun ContinueWatchingItem.lookupProgress(): WatchProgress = when (this) {
    is ContinueWatchingItem.InProgress -> progress
    is ContinueWatchingItem.NextUp -> WatchProgress(
        contentId = info.contentId,
        contentType = info.contentType,
        name = info.name,
        poster = info.poster,
        backdrop = info.backdrop,
        logo = info.logo,
        videoId = info.videoId,
        season = info.season,
        episode = info.episode,
        episodeTitle = info.episodeTitle,
        position = 1L,
        duration = 1L,
        lastWatched = info.lastWatched
    )
}

/** Populates [ContinueWatchingItem.episodesLeft] for aired episodes remaining on each series card. */
internal fun HomeViewModel.observeCwEpisodeListsPipeline() {
    viewModelScope.launch {
        uiState
            .map { state ->
                state.continueWatchingItems.map { item ->
                    Triple(item.contentType(), item.contentId(), when (item) {
                        is ContinueWatchingItem.InProgress -> item.progress.season to item.progress.episode
                        is ContinueWatchingItem.NextUp -> item.info.season to item.info.episode
                    })
                }
            }
            .distinctUntilChanged()
            .collectLatest {
                val items = uiState.value.continueWatchingItems
                if (items.isEmpty()) return@collectLatest
                val cachedLists = withContext(Dispatchers.Default) {
                    keptEpisodeLists(cwEpisodeLists.value, items) { type, id -> knownEpisodeKeys(type, id) }
                }
                cwEpisodeLists.value = cachedLists
                val updatedFromCache = items.withEpisodesLeft(cachedLists)
                if (updatedFromCache != items) {
                    _uiState.update { state ->
                        val next = state.continueWatchingItems.withEpisodesLeft(cachedLists)
                        if (next == state.continueWatchingItems) state else state.copy(continueWatchingItems = next)
                    }
                }
                items.missingEpisodeLists(cachedLists).forEach { item ->
                    val keys = withContext(Dispatchers.IO) { resolveCwMeta(item.lookupProgress())?.episodeKeys() }
                        ?: return@forEach
                    val nextLists = cwEpisodeLists.value + (item.contentId() to keys)
                    cwEpisodeLists.value = nextLists
                    _uiState.update { state ->
                        val next = state.continueWatchingItems.withEpisodesLeft(nextLists)
                        if (next == state.continueWatchingItems) state else state.copy(continueWatchingItems = next)
                    }
                }
            }
    }
}
