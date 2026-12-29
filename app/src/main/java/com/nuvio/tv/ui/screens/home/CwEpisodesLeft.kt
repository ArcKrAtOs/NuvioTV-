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

private val HOURS_MIN_REGEX = Regex("""(\d+)\s*h(?:\s*(\d+)\s*m)?""", RegexOption.IGNORE_CASE)
private val MIN_REGEX = Regex("""(\d+)\s*m(?:in)?""", RegexOption.IGNORE_CASE)
private val PLAIN_NUM_REGEX = Regex("""^\d+$""")

internal fun parseRuntimeMinutes(raw: String?): Int? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    HOURS_MIN_REGEX.find(text)?.let { match ->
        val h = match.groupValues[1].toIntOrNull() ?: 0
        val m = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
        return (h * 60 + m).takeIf { it > 0 }
    }
    MIN_REGEX.find(text)?.let { match ->
        return match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
    }
    if (PLAIN_NUM_REGEX.matches(text)) {
        return text.toIntOrNull()?.takeIf { it > 0 }
    }
    return null
}

internal fun List<ContinueWatchingItem>.withRuntimeMinutes(
    runtimes: Map<String, Int>
): List<ContinueWatchingItem> {
    if (runtimes.isEmpty()) return this
    return map { item ->
        if (item is ContinueWatchingItem.InProgress && item.progress.duration <= 0L) {
            val minutes = runtimes[item.progress.contentId]
            if (minutes != null && minutes != item.runtimeMinutes) {
                item.copy(runtimeMinutes = minutes)
            } else {
                item
            }
        } else {
            item
        }
    }
}

private fun HomeViewModel.knownRuntimeMinutes(type: String, id: String): Int? =
    synchronized(cwMetaCache) { cwSummaryFor(type, id)?.runtime }?.let(::parseRuntimeMinutes)
        ?: cwTypeCandidates(type).firstNotNullOfOrNull { metaRepository.getCachedMeta(it, id)?.runtime }
            ?.let(::parseRuntimeMinutes)

/** Populates [HomeViewModel.cwEpisodeLists] and [HomeViewModel.cwRuntimeMinutes] without mutating _uiState. */
internal fun HomeViewModel.observeCwEpisodeListsPipeline() {
    viewModelScope.launch {
        uiState
            .map { it.continueWatchingItems }
            .distinctUntilChanged()
            .collectLatest { items ->
                if (items.isEmpty()) return@collectLatest
                val cachedLists = withContext(Dispatchers.Default) {
                    keptEpisodeLists(cwEpisodeLists.value, items) { type, id -> knownEpisodeKeys(type, id) }
                }
                if (cachedLists != cwEpisodeLists.value) {
                    cwEpisodeLists.value = cachedLists
                }
                val cachedRuntimes = withContext(Dispatchers.Default) {
                    buildMap {
                        items.forEach { item ->
                            if (item is ContinueWatchingItem.InProgress && item.progress.duration <= 0L) {
                                val id = item.progress.contentId
                                val mins = knownRuntimeMinutes(item.progress.contentType, id)
                                    ?: cwRuntimeMinutes.value[id]
                                if (mins != null && mins > 0) put(id, mins)
                            }
                        }
                    }
                }
                if (cachedRuntimes != cwRuntimeMinutes.value) {
                    cwRuntimeMinutes.value = cachedRuntimes
                }
                val missingEpisodes = items.missingEpisodeLists(cachedLists)
                val missingRuntimes = items.filterIsInstance<ContinueWatchingItem.InProgress>()
                    .filter { it.progress.duration <= 0L && it.progress.contentId !in cachedRuntimes }
                    .distinctBy { it.progress.contentId }
                if (missingEpisodes.isEmpty() && missingRuntimes.isEmpty()) return@collectLatest
                val (fetchedEpisodes, fetchedRuntimes) = withContext(Dispatchers.IO) {
                    val eps = buildMap {
                        missingEpisodes.forEach { item ->
                            val keys = resolveCwMeta(item.lookupProgress())?.episodeKeys() ?: return@forEach
                            put(item.contentId(), keys)
                        }
                    }
                    val runs = buildMap {
                        missingRuntimes.forEach { item ->
                            val mins = parseRuntimeMinutes(resolveCwMeta(item.progress)?.runtime) ?: return@forEach
                            put(item.progress.contentId, mins)
                        }
                    }
                    eps to runs
                }
                if (fetchedEpisodes.isNotEmpty()) {
                    cwEpisodeLists.update { current ->
                        val merged = current + fetchedEpisodes
                        if (merged == current) current else merged
                    }
                }
                if (fetchedRuntimes.isNotEmpty()) {
                    cwRuntimeMinutes.update { current ->
                        val merged = current + fetchedRuntimes
                        if (merged == current) current else merged
                    }
                }
            }
    }
}
