package com.airmesh.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The counter of a phone counts from the moment it was switched on, and says nothing about days. What the
 * app makes of that is tried here with phones that were switched on at different times.
 */
class PacesTest {
    private val zone = ZoneId.of("Europe/Athens")

    private fun at(day: String, time: String): Long = LocalDate.parse(day).atTime(LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli()

    private val monday = LocalDate.parse("2026-12-28").toEpochDay()
    private val tuesday = LocalDate.parse("2026-12-29").toEpochDay()

    @Test
    fun `a phone that was switched on today has counted nothing else`() {
        val boot = at("2026-12-29", "07:30")
        val now = at("2026-12-29", "09:15")
        val paces = Paces.next(null, count = 1_200, now = now, bootedAt = boot, lastStepAt = now - 60_000, zone = zone)
        assertEquals(1_200, paces.today(1_200))
        assertEquals(boot, paces.since)
        assertTrue(paces.whole)
        assertEquals(tuesday, paces.day)
        // And it goes on from there.
        val later = Paces.next(paces, count = 1_950, now = at("2026-12-29", "11:00"), bootedAt = boot + 900, lastStepAt = at("2026-12-29", "10:59"), zone = zone)
        assertEquals(1_950, later.today(1_950))
        assertEquals(paces.copy(soFar = 1_950), later)
    }

    @Test
    fun `asked for the first time in the middle of a day, it counts from then and says so`() {
        val boot = at("2026-12-20", "08:00")
        val now = at("2026-12-29", "09:15")
        val paces = Paces.next(null, count = 54_000, now = now, bootedAt = boot, lastStepAt = now - 5_000, zone = zone)
        assertEquals(0, paces.today(54_000))
        assertEquals(now, paces.since)
        assertFalse("Nobody knows what was walked before", paces.whole)
        assertEquals(320, Paces.next(paces, 54_320, at("2026-12-29", "09:40"), boot, at("2026-12-29", "09:39"), zone).today(54_320))
    }

    @Test
    fun `nobody has walked since midnight, so the day begins where the counter stands`() {
        val boot = at("2026-12-20", "08:00")
        val now = at("2026-12-29", "06:50")
        val paces = Paces.next(null, count = 54_000, now = now, bootedAt = boot, lastStepAt = at("2026-12-28", "23:10"), zone = zone)
        assertEquals(at("2026-12-29", "00:00"), paces.since)
        assertTrue(paces.whole)
        assertEquals(0, paces.today(54_000))
    }

    @Test
    fun `a day that is written down as it begins is counted whole`() {
        val boot = at("2026-12-20", "08:00")
        val yesterday = Paces(monday, base = 40_000, since = at("2026-12-28", "00:00"), whole = true, bootedAt = boot, soFar = 13_900)
        // Somebody is walking home at midnight.
        val now = at("2026-12-29", "00:00") + 2_000
        val paces = Paces.next(yesterday, count = 54_000, now = now, bootedAt = boot, lastStepAt = now - 1_000, zone = zone)
        assertEquals(tuesday, paces.day)
        assertEquals(54_000, paces.base)
        assertEquals(at("2026-12-29", "00:00"), paces.since)
        assertTrue(paces.whole)
        assertEquals(3_482, Paces.next(paces, 57_482, at("2026-12-29", "09:15"), boot, at("2026-12-29", "09:14"), zone).today(57_482))
    }

    @Test
    fun `a day that nobody wrote down in time is counted from when somebody asks`() {
        val boot = at("2026-12-20", "08:00")
        val yesterday = Paces(monday, base = 40_000, since = at("2026-12-28", "00:00"), whole = true, bootedAt = boot, soFar = 13_900)
        val now = at("2026-12-29", "09:15")
        val paces = Paces.next(yesterday, count = 57_482, now = now, bootedAt = boot, lastStepAt = now - 30_000, zone = zone)
        assertEquals(0, paces.today(57_482))
        assertEquals(now, paces.since)
        assertFalse(paces.whole)
    }

    @Test
    fun `switching the phone off and on keeps what the day had`() {
        val boot = at("2026-12-20", "08:00")
        val morning = Paces(tuesday, base = 54_000, since = at("2026-12-29", "00:00"), whole = true, bootedAt = boot, soFar = 2_000)
        // The counter begins anew with the phone.
        val again = at("2026-12-29", "12:00")
        val noon = Paces.next(morning, count = 150, now = at("2026-12-29", "12:20"), bootedAt = again, lastStepAt = at("2026-12-29", "12:19"), zone = zone)
        assertEquals(2_150, noon.today(150))
        assertEquals(morning.since, noon.since)
        assertTrue(noon.whole)
        val evening = Paces.next(noon, count = 4_150, now = at("2026-12-29", "20:00"), bootedAt = again + 2_000, lastStepAt = at("2026-12-29", "19:59"), zone = zone)
        assertEquals(6_150, evening.today(4_150))
        // And once more.
        val late = at("2026-12-29", "21:00")
        assertEquals(6_160, Paces.next(evening, count = 10, now = late + 60_000, bootedAt = late, lastStepAt = late + 50_000, zone = zone).today(10))
    }

    /** Setting the clock moves the moment at which the phone seems to have been switched on. */
    @Test
    fun `a clock that is set anew is no new start`() {
        val boot = at("2026-12-20", "08:00")
        val morning = Paces(tuesday, base = 54_000, since = at("2026-12-29", "00:00"), whole = true, bootedAt = boot, soFar = 2_000)
        val paces = Paces.next(morning, count = 56_500, now = at("2026-12-29", "12:00"), bootedAt = boot + 90_000, lastStepAt = at("2026-12-29", "11:59"), zone = zone)
        assertEquals(2_500, paces.today(56_500))
        assertEquals(54_000, paces.base)
    }

    @Test
    fun `what is written down can be read again, and nothing else can`() {
        val paces = Paces(tuesday, base = -2_000, since = at("2026-12-29", "00:00"), whole = true, bootedAt = at("2026-12-29", "12:00"), soFar = 2_150)
        assertEquals(paces, Paces.read(paces.write()))
        assertEquals(paces.copy(whole = false), Paces.read(paces.copy(whole = false).write()))
        assertNull(Paces.read(""))
        assertNull(Paces.read("1 2 3"))
        assertNull(Paces.read("1 2 3 4 5 six"))
    }
}
