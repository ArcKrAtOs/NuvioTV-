package com.nuvio.tv.core.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvMazeAirTimesTest {
    private val zone = ZoneId.of("Africa/Casablanca")
    private val now = Instant.parse("2026-12-31T07:00:00Z")

    @Test
    fun `an hour is only trusted when TVmaze names one`() {
        assertEquals(Instant.parse("2026-12-31T20:00:00Z"), airInstant("21:00", "2026-12-31T20:00:00+00:00"))
        assertNull(airInstant("", "2026-12-31T12:00:00+00:00"))
        assertNull(airInstant("21:00", null))
    }

    @Test
    fun `only an episode still to come today gets a time`() {
        val tonight = Instant.parse("2026-12-31T20:00:00Z")

        assertEquals(tonight, airingLaterToday(tonight, now, zone)?.toInstant())
        assertNull(airingLaterToday(Instant.parse("2026-12-31T06:00:00Z"), now, zone))
        assertNull(airingLaterToday(Instant.parse("2027-01-01T20:00:00Z"), now, zone))
        assertNull(airingLaterToday(null, now, zone))
    }

    @Test
    fun `only releases around today are looked up`() {
        val today = LocalDate.of(2026, 12, 31)

        assertTrue(mayAirToday(today.minusDays(1), today))
        assertTrue(mayAirToday(today.plusDays(1), today))
        assertFalse(mayAirToday(today.plusDays(2), today))
        assertFalse(mayAirToday(null, today))
    }

    @Test
    fun `the add-on's hour counts only when it is a real one`() {
        assertEquals(Instant.parse("2026-12-31T20:00:00Z"), timedRelease("2026-12-31T20:00:00.000Z"))
        assertNull(timedRelease("2026-12-31T00:00:00.000Z"))
        assertNull(timedRelease("2026-12-31"))
        assertNull(timedRelease(null))
    }
}
