package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.repository.SkipInterval
import com.nuvio.tv.data.repository.segmentCategory

internal const val USER_SKIP_PROVIDER = "user"

/**
 * Intro and ending positions the viewer marked by hand for one season. The ending is kept as the
 * time left until the end, since episodes of a season differ in length.
 */
data class UserSkipMarks(
    val introStartSec: Double? = null,
    val introEndSec: Double? = null,
    val endingBeforeEndSec: Double? = null
) {
    val isEmpty: Boolean
        get() = introStartSec == null && introEndSec == null && endingBeforeEndSec == null

    /** A start at or after the stored end belongs to a new mark, so that end is dropped. */
    fun withIntroStart(positionSec: Double): UserSkipMarks = copy(
        introStartSec = positionSec,
        introEndSec = introEndSec?.takeIf { it > positionSec }
    )

    fun withIntroEnd(positionSec: Double): UserSkipMarks = copy(
        introStartSec = introStartSec?.takeIf { it < positionSec },
        introEndSec = positionSec
    )

    /** Unchanged when the duration is not known yet. */
    fun withEndingStart(positionSec: Double, durationSec: Double): UserSkipMarks =
        if (durationSec > positionSec) copy(endingBeforeEndSec = durationSec - positionSec) else this

    /** An intro needs both ends; an ending needs the duration and must start in the second half. */
    fun toSkipIntervals(durationSec: Double): List<SkipInterval> = listOfNotNull(
        introStartSec?.let { start ->
            introEndSec?.takeIf { start >= 0 && it > start }?.let { end ->
                SkipInterval(start, end, "intro", USER_SKIP_PROVIDER)
            }
        },
        endingBeforeEndSec?.let { beforeEnd ->
            val start = durationSec - beforeEnd
            if (beforeEnd <= 0 || durationSec <= 0 || start < durationSec / 2) null
            else SkipInterval(start, Double.MAX_VALUE, "outro", USER_SKIP_PROVIDER)
        }
    )
}

/** The viewer's marks win over chapters and providers for the same opening or ending. */
internal fun applyUserSkipMarks(
    intervals: List<SkipInterval>,
    userIntervals: List<SkipInterval>
): List<SkipInterval> {
    if (userIntervals.isEmpty()) return intervals
    val replaced = userIntervals.mapNotNull { segmentCategory(it.type) }.toSet()
    return userIntervals + intervals.filterNot { segmentCategory(it.type) in replaced }
}
