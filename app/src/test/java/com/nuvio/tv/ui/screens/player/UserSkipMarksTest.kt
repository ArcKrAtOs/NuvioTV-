package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.repository.SkipInterval
import org.junit.Assert.assertEquals
import org.junit.Test

class UserSkipMarksTest {

    private val marks = UserSkipMarks().withIntroStart(30.0).withIntroEnd(90.0).withEndingStart(1300.0, 1400.0)

    @Test
    fun `the ending follows the length of each episode`() {
        assertEquals(listOf(30.0, 1300.0), marks.toSkipIntervals(1400.0).map { it.startTime })
        assertEquals(listOf(30.0, 1400.0), marks.toSkipIntervals(1500.0).map { it.startTime })
    }

    @Test
    fun `an incomplete intro or an early ending is not offered`() {
        assertEquals(emptyList<SkipInterval>(), UserSkipMarks(introStartSec = 30.0).toSkipIntervals(1400.0))
        assertEquals(listOf("intro"), marks.toSkipIntervals(150.0).map { it.type })
        assertEquals(listOf("intro"), marks.toSkipIntervals(0.0).map { it.type })
    }

    @Test
    fun `a new mark drops the older one it contradicts`() {
        assertEquals(UserSkipMarks(introStartSec = 100.0), UserSkipMarks(introEndSec = 90.0).withIntroStart(100.0))
        assertEquals(UserSkipMarks(introEndSec = 20.0), UserSkipMarks(introStartSec = 30.0).withIntroEnd(20.0))
    }

    @Test
    fun `marks replace the same segment and keep the others`() {
        val recap = SkipInterval(0.0, 20.0, "recap", "introdb")
        val opening = SkipInterval(40.0, 100.0, "op", "aniskip")
        val user = marks.toSkipIntervals(0.0)

        assertEquals(user + recap, applyUserSkipMarks(listOf(recap, opening), user))
        assertEquals(listOf(opening), applyUserSkipMarks(listOf(opening), emptyList()))
    }
}
