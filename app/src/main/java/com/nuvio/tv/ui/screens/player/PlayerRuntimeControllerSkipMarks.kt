package com.nuvio.tv.ui.screens.player

import kotlinx.coroutines.launch

/** Hand-made marks belong to a season, so only episodes have them. */
private fun PlayerRuntimeController.skipMarksSeason(): Pair<String, Int>? {
    val id = contentId?.takeIf { it.isNotBlank() } ?: return null
    val season = currentSeason ?: return null
    return id to season
}

internal fun PlayerRuntimeController.canMarkSkipSegments(): Boolean =
    skipIntroEnabled && skipMarksSeason() != null

internal fun PlayerRuntimeController.loadUserSkipMarks() {
    userSkipMarks = null
    userSkipMarksDurationMs = 0L
    val (id, season) = skipMarksSeason() ?: return
    scope.launch {
        val marks = userSkipMarksDataStore.load(id, season)
        // The episode may have changed while this was being read.
        if (skipMarksSeason() != id to season) return@launch
        userSkipMarks = marks
        recomputeMergedSkipIntervals()
    }
}

/** An ending mark needs the duration, which is often known only after the marks are loaded. */
internal fun PlayerRuntimeController.recomputeUserSkipMarksIfNeeded() {
    if (userSkipMarks?.endingBeforeEndSec == null) return
    val durationMs = currentPlaybackDurationMs()
    if (durationMs <= 0L || durationMs == userSkipMarksDurationMs) return
    userSkipMarksDurationMs = durationMs
    recomputeMergedSkipIntervals()
}

internal fun PlayerRuntimeController.saveUserSkipMarks(marks: UserSkipMarks) {
    val (id, season) = skipMarksSeason() ?: return
    userSkipMarks = marks.takeUnless { it.isEmpty }
    recomputeMergedSkipIntervals()
    scope.launch { userSkipMarksDataStore.save(id, season, marks) }
}
