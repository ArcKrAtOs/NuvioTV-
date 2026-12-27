package com.nuvio.tv.core.island

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight in-memory state for the Home top-right Status Island quick-resume pill.
 * Records the title left mid-playback so the user can jump straight back to it from Home.
 */
object StatusIsland {
    const val RESUME_CARD_TTL_MS: Long = 30 * 60_000L

    data class ResumeCard(
        val contentId: String,
        val title: String,
        val episodeLabel: String? = null,
        val poster: String? = null,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val setAtMs: Long = SystemClock.elapsedRealtime()
    ) {
        val progressFraction: Float
            get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

        val remainingMs: Long?
            get() = if (durationMs > 0L && positionMs in 1L until durationMs) durationMs - positionMs else null
    }

    private val _resume = MutableStateFlow<ResumeCard?>(null)
    val resume: StateFlow<ResumeCard?> = _resume.asStateFlow()

    fun setResume(
        contentId: String,
        title: String,
        episodeLabel: String? = null,
        poster: String? = null,
        positionMs: Long = 0L,
        durationMs: Long = 0L
    ) {
        if (contentId.isBlank() || title.isBlank()) return
        _resume.value = ResumeCard(
            contentId = contentId,
            title = title,
            episodeLabel = episodeLabel,
            poster = poster,
            positionMs = positionMs,
            durationMs = durationMs,
            setAtMs = SystemClock.elapsedRealtime()
        )
    }

    fun clearResume() {
        _resume.value = null
    }

    fun clearResumeIf(contentId: String) {
        if (_resume.value?.contentId == contentId) {
            _resume.value = null
        }
    }
}
