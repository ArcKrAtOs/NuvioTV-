package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.repository.SkipInterval
import kotlin.math.abs

/** Chapters read from one file, kept so that other links of the same title can show them. */
data class CachedChapters(val durationMs: Long, val chapters: List<PlayerChapter>) {

    fun encode(): String = buildString {
        append(durationMs)
        chapters.forEach { append('\n').append(it.startMs).append('\t').append(it.title.orEmpty().replace('\n', ' ')) }
    }

    /** Only a file of nearly the same length is the same cut; anything else would misplace them. */
    fun fits(otherDurationMs: Long): Boolean = abs(durationMs - otherDurationMs) <= MAX_DIFFERENCE_MS

    companion object {
        private const val MAX_DIFFERENCE_MS = 3_000L

        fun decode(value: String?): CachedChapters? {
            val lines = value?.split('\n') ?: return null
            val duration = lines.first().toLongOrNull() ?: return null
            val chapters = lines.drop(1).map { line ->
                val start = line.substringBefore('\t').toLongOrNull() ?: return null
                PlayerChapter(start, line.substringAfter('\t', "").ifEmpty { null })
            }
            return CachedChapters(duration, chapters).takeIf { chapters.size >= 2 }
        }
    }
}

/** Chapters for a file that has none, cut at the start and end of each known segment. */
internal fun chaptersFromIntervals(intervals: List<SkipInterval>, durationMs: Long): List<PlayerChapter> {
    val starts = sortedMapOf<Long, String?>(0L to null)
    intervals.sortedBy { it.startTime }.forEach { interval ->
        val start = (interval.startTime * 1000).toLong()
        val end = (interval.endTime * 1000).toLong()
        if (start !in 0 until durationMs) return@forEach
        starts[start] = segmentTitle(interval.type)
        if (end in (start + 1) until durationMs - MIN_TAIL_MS) starts.putIfAbsent(end, null)
    }
    return PlayerChapters.normalize(starts.map { PlayerChapter(it.key, it.value) })
}

private const val MIN_TAIL_MS = 5_000L

private fun segmentTitle(type: String): String? = when (type.lowercase()) {
    "intro", "op", "mixed-op" -> "Intro"
    "recap" -> "Recap"
    "outro", "ed", "mixed-ed", "movie-credits" -> "Credits"
    "post-credits" -> "Post-credits"
    else -> null
}
