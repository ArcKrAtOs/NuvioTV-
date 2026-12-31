package com.nuvio.tv.ui.screens.player

import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Runs on the playback tick. Remembers the chapters of a file that has them; for one that has none,
 * shows the remembered ones, or else ones built from the known skip segments. None of these feed
 * skip detection, which reads only the playing file's own chapters.
 */
internal fun PlayerRuntimeController.syncFallbackChapters() {
    if (_playbackTimeline.value.isLive) return
    val duration = _playbackTimeline.value.duration.takeIf { it > 0L } ?: return
    val id = contentId?.takeIf { it.isNotBlank() } ?: return
    val key = "$id|${currentSeason ?: 0}|${currentEpisode ?: 0}"

    val own = skipDetectionChapters
    if (own.size >= 2) {
        val found = key to CachedChapters(duration, own)
        if (rememberedChapters != found) {
            rememberedChapters = found
            scope.launch { chapterCacheStore.save(found.first, found.second) }
        }
        return
    }
    if (!_uiState.value.chaptersEnabled) return
    if (rememberedChapters?.first != key) {
        rememberedChapters = key to null
        scope.launch {
            val stored = chapterCacheStore.load(key)
            if (rememberedChapters == key to null) rememberedChapters = key to stored
        }
        return
    }
    val shown = rememberedChapters?.second?.takeIf { it.fits(duration) }?.chapters
        ?: chaptersFromIntervals(skipIntervals, duration)
    if (shown != _uiState.value.chapters) _uiState.update { it.copy(chapters = shown) }
}
