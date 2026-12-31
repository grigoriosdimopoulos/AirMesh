package com.airmesh.tools

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The days of a year, the feasts in them, and where the sun and the moon stand: what the tools count with. */
class DaysTest {
    private val athens = ZoneId.of("Europe/Athens")

    /** The morning of the made-up phone: Tuesday the 29th of December 2026. */
    private val today = LocalDate.of(2026, 12, 29)

    @Test
    fun `Easter of the East and of the West, as the churches keep them`() {
        mapOf(2024 to "2024-05-05", 2025 to "2025-04-20", 2026 to "2026-04-12", 2027 to "2027-05-02", 2028 to "2028-04-16", 2029 to "2029-04-08", 2030 to "2030-04-28")
            .forEach { (year, day) -> assertEquals(LocalDate.parse(day), Feasts.easter(year), "Orthodox Easter $year") }
        mapOf(2024 to "2024-03-31", 2025 to "2025-04-20", 2026 to "2026-04-05", 2027 to "2027-03-28", 2028 to "2028-04-16")
            .forEach { (year, day) -> assertEquals(LocalDate.parse(day), Feasts.westernEaster(year), "Western Easter $year") }
    }

    @Test
    fun `the holidays of a year, with those that move with Easter`() {
        val of2027 = Feasts.holidays(2027).associate { it.second.english to it.first }
        assertEquals(LocalDate.of(2027, 3, 15), of2027["Clean Monday"])
        assertEquals(LocalDate.of(2027, 4, 30), of2027["Good Friday"])
        assertEquals(LocalDate.of(2027, 5, 3), of2027["Easter Monday"])
        assertEquals(LocalDate.of(2027, 6, 21), of2027["Whit Monday"])
        assertEquals(LocalDate.of(2027, 8, 15), of2027["15 August, the Dormition"])
        assertEquals(13, of2027.size)
        // In order, and none twice.
        assertEquals(Feasts.holidays(2027).map { it.first }.sorted(), Feasts.holidays(2027).map { it.first })

        // The first of May in the week of Easter is moved, and Whit Monday is not a holiday for everybody.
        val labour = Feasts.all.first { it.english.startsWith("1 May") }
        assertTrue(Feasts.moved(labour, 2027), "It falls on Holy Saturday")
        assertTrue(!Feasts.moved(labour, 2026))
        assertTrue(Feasts.partly(Feasts.all.first { it.english == "Whit Monday" }))
    }

    @Test
    fun `a day is read as people write it`() {
        fun day(text: String, past: Boolean = false) = Days.find(text, today, past)?.takeIf { it.single }?.from?.toString()
        assertEquals("2026-12-30", day("Τι έχω αύριο;"))
        assertEquals("2026-12-31", day("μεθαύριο το πρωί"))
        assertEquals("2026-12-28", day("Τι έκανα χθες;"))
        assertEquals("2027-01-01", day("την Παρασκευή"))
        assertEquals("2027-03-25", day("στις 25 Μαρτίου"))
        assertEquals("2027-03-25", day("25/3"))
        assertEquals("2027-02-14", day("on 14 February"))
        assertEquals("2026-12-30", day("tomorrow"))
        assertEquals("1973-11-17", day("στις 17 Νοεμβρίου 1973"))
        assertEquals("1990-03-14", day("14/3/1990"))
        assertEquals("2027-02-12", day("σε 45 μέρες"))
        // Looking back, a date without a year is the last one.
        assertEquals("2026-09-01", day("από την 1η Σεπτεμβρίου", past = true))
        assertEquals("2026-12-23", day("την περασμένη Τετάρτη", past = true))
        assertNull(day("Γράψε ένα ποίημα"))
        assertNull(Days.find("Τι καιρό κάνει;", today))

        // A week and a month are from one day to another.
        val week = assertNotNull(Days.find("αυτή την εβδομάδα", today))
        assertEquals(LocalDate.of(2026, 12, 28) to LocalDate.of(2027, 1, 3), week.from to week.to)
        val next = assertNotNull(Days.find("next week", today))
        assertEquals(LocalDate.of(2027, 1, 4) to LocalDate.of(2027, 1, 10), next.from to next.to)
        val month = assertNotNull(Days.find("τον Φεβρουάριο", today))
        assertEquals(LocalDate.of(2027, 2, 1) to LocalDate.of(2027, 2, 28), month.from to month.to)
        assertEquals(2, Days.all("από 1 Μαρτίου έως 15 Ιουνίου", today).size)
    }

    @Test
    fun `the last weeks are those up to today, however many are said and in whatever case`() {
        fun span(text: String) = Days.find(text, today)?.let { "${it.from}..${it.to}" }
        // As it was asked on a phone: "των τελευταίων 3ων εβδομάδων".
        listOf(
            "τα προγράμματα των τελευταίων 3ων εβδομάδων", "τις τελευταίες 3 εβδομάδες", "τις τελευταίες τρεις εβδομάδες", "των τελευταίων τριών εβδομάδων",
            "the last 3 weeks", "over the past three weeks", "τις προηγούμενες 3 εβδομάδες",
        ).forEach { assertEquals("2026-12-08..2026-12-29", span(it), it) }
        assertEquals("2026-11-29..2026-12-29", span("τον τελευταίο μήνα"))
        assertEquals("2026-11-29..2026-12-29", span("the past month"))
        assertEquals("2026-12-22..2026-12-29", span("την τελευταία εβδομάδα"))
        assertEquals("2026-12-22..2026-12-29", span("τις τελευταίες μέρες"))
        assertEquals("2026-12-22..2026-12-29", span("the last few days"))
        assertEquals("2026-12-19..2026-12-29", span("τις τελευταίες 10 μέρες"))
        assertEquals("2026-10-29..2026-12-29", span("τους τελευταίους 2 μήνες"))
        assertEquals("2026-12-15..2026-12-29", span("the last couple of weeks"))
        assertEquals("2024-12-29..2026-12-29", span("τα τελευταία 2 χρόνια"))
        // The week before this one is a week of the calendar, as it always was.
        assertEquals("2026-12-21..2026-12-27", span("την περασμένη εβδομάδα"))
        assertEquals("2026-12-21..2026-12-27", span("last week"))
        assertEquals("2026-11-01..2026-11-30", span("τον περασμένο μήνα"))
        // And what is the last of something else is no stretch of days.
        listOf("την τελευταία φορά", "το τελευταίο μήνυμα", "η τελευταία μέρα του μήνα", "the last time", "my last message").forEach { assertNull(span(it), it) }
        assertEquals("2027-08-01..2027-08-31", span("την τελευταία εβδομάδα του Αυγούστου"), "The month, as before: which week of it, nothing reads")
        // Where it stands in the text, for whoever reads the rest of it.
        val placed = Days.placed(flat("τα προγράμματα των τελευταίων 3ων εβδομάδων και βγάλε κανόνες"), today).single()
        assertEquals("τελευταιων 3ων εβδομαδων", flat("τα προγράμματα των τελευταίων 3ων εβδομάδων και βγάλε κανόνες").substring(placed.range.first, placed.range.last + 1))
    }

    @Test
    fun `a day is said as people say it`() {
        assertEquals("Τρίτη 29 Δεκεμβρίου", Days.day(today, greek = true, today = today))
        assertEquals("Παρασκευή 1 Ιανουαρίου 2027", Days.day(LocalDate.of(2027, 1, 1), greek = true, today = today))
        assertEquals("Friday 1 January 2027", Days.day(LocalDate.of(2027, 1, 1), greek = false, today = today))
        assertEquals("αύριο, Τετάρτη 30 Δεκεμβρίου", Days.told(today.plusDays(1), today, greek = true))
        assertEquals("tomorrow, Wednesday 30 December", Days.told(today.plusDays(1), today, greek = false))
        assertEquals("χθες", Days.brief(today.minusDays(1), today, greek = true))
        assertEquals("27/12", Days.brief(today.minusDays(2), today, greek = true))
        // In the digits that the rest is written in, wherever the phone is from.
        assertEquals("07:05", Days.hour(LocalTime.of(7, 5)))
        assertEquals("1 μέρα", Days.count(1, greek = true))
        assertEquals("86 days", Days.count(86, greek = false))
    }

    @Test
    fun `a time of the day is read as people write it`() {
        assertEquals(LocalTime.of(15, 0), Clocks.find("Αν εδώ είναι 15:00 τι ώρα είναι στο Τόκιο;"))
        assertEquals(LocalTime.of(9, 0), Clocks.find("Όταν είναι 9 το πρωί ώρα Νέας Υόρκης"))
        assertEquals(LocalTime.of(21, 0), Clocks.find("στις 9 το βράδυ"))
        assertEquals(LocalTime.of(15, 30), Clocks.find("at 3:30 pm"))
        assertEquals(LocalTime.of(8, 0), Clocks.find("8 π.μ."))
        assertEquals(LocalTime.of(20, 0), Clocks.find("8 μ.μ."))
        assertEquals(LocalTime.of(0, 15), Clocks.find("12:15 am"))
        assertNull(Clocks.find("στις 25 Μαρτίου"))
        assertNull(Clocks.find("Τι ώρα είναι στο Τόκιο;"))
    }

    private fun near(expected: String, came: Instant, minutes: Long, what: String) {
        val away = abs(Duration.between(Instant.parse(expected), came).seconds)
        assertTrue(away <= minutes * 60, "$what: $came is ${away / 60} minutes from $expected")
    }

    @Test
    fun `the sun rises and sets when the tables say`() {
        fun day(date: String, latitude: Double, longitude: Double) = assertNotNull(Almanac.sun(LocalDate.parse(date), latitude, longitude, 0.833))
        // Athens: 06:03 and 20:51 on the longest day, 07:37 and 17:09 on the shortest, by the clocks there.
        day("2027-06-21", 37.9838, 23.7275).let { (rise, set) ->
            near("2027-06-21T03:03:00Z", rise, 2, "Athens, sunrise in June")
            near("2027-06-21T17:51:00Z", set, 2, "Athens, sunset in June")
        }
        day("2027-12-21", 37.9838, 23.7275).let { (rise, set) ->
            near("2027-12-21T05:37:00Z", rise, 2, "Athens, sunrise in December")
            near("2027-12-21T15:09:00Z", set, 2, "Athens, sunset in December")
        }
        // London, far to the west and north: 04:43 and 21:21 in summer.
        day("2027-06-21", 51.5074, -0.1278).let { (rise, set) ->
            near("2027-06-21T03:43:00Z", rise, 2, "London, sunrise in June")
            near("2027-06-21T20:21:00Z", set, 2, "London, sunset in June")
        }
        // Sydney, on the other half: the longest day is in December.
        day("2027-12-21", -33.8688, 151.2093).let { (rise, set) ->
            near("2027-12-20T18:41:00Z", rise, 3, "Sydney, sunrise in December")
            near("2027-12-21T09:05:00Z", set, 3, "Sydney, sunset in December")
        }
        // Where the sun does not set in summer and does not rise in winter.
        assertNull(Almanac.sun(LocalDate.parse("2027-06-21"), 78.22, 15.65, 0.833))
        assertTrue(Almanac.up(LocalDate.parse("2027-06-21"), 78.22, 15.65))
        assertNull(Almanac.sun(LocalDate.parse("2027-12-21"), 78.22, 15.65, 0.833))
        assertTrue(!Almanac.up(LocalDate.parse("2027-12-21"), 78.22, 15.65))
    }

    @Test
    fun `new moons and full moons come when the astronomers say`() {
        near("2026-08-12T17:37:00Z", Almanac.newMoon(Instant.parse("2026-08-01T00:00:00Z"), after = true), 3, "The new moon of August 2026")
        near("2027-08-02T10:05:00Z", Almanac.newMoon(Instant.parse("2027-07-20T00:00:00Z"), after = true), 3, "The new moon of August 2027")
        near("2027-01-07T20:24:00Z", Almanac.newMoon(Instant.parse("2026-12-29T07:15:00Z"), after = true), 3, "The next new moon")
        near("2026-12-09T00:52:00Z", Almanac.newMoon(Instant.parse("2026-12-29T07:15:00Z"), after = false), 3, "The last new moon")
        near("2025-09-07T18:09:00Z", Almanac.fullMoon(Instant.parse("2025-09-01T00:00:00Z")), 3, "The full moon of September 2025")
        near("2026-03-03T11:38:00Z", Almanac.fullMoon(Instant.parse("2026-02-20T00:00:00Z")), 3, "The full moon of March 2026")
        near("2027-01-22T12:17:00Z", Almanac.fullMoon(Instant.parse("2026-12-29T07:15:00Z")), 3, "The next full moon")
        assertEquals("πανσέληνος", Almanac.phase(0.5, greek = true))
        assertEquals("waxing crescent", Almanac.phase(0.1, greek = false))
        assertEquals("τελευταίο τέταρτο", Almanac.phase(0.75, greek = true))
    }

    @Test
    fun `places are found by any of their names, and none in words that only look like one`() {
        fun found(text: String) = Atlas.find(text).map { it.english }
        assertEquals(listOf("Tokyo"), found("Τι ώρα είναι στο Τόκιο;"))
        assertEquals(listOf("New York"), found("ώρα Νέας Υόρκης"))
        assertEquals(listOf("London", "Sydney"), found("στο Λονδίνο και στο Σίδνεϊ"))
        assertEquals(listOf("Thessaloniki"), found("στη Θεσσαλονίκη"))
        assertEquals(listOf("Heraklion"), found("sunset in Heraklion"))
        assertEquals(emptyList(), found("Τι ώρα είναι;"))
        assertEquals(emptyList(), found("Πρόγνωση του καιρού για αύριο"), "The weather, not Cairo")
        assertEquals(emptyList(), found("Τι δράμα είναι αυτό"))
        assertEquals("Athens", Atlas.home(athens)?.english)
        assertEquals("London", Atlas.home(ZoneId.of("Europe/London"))?.english)

        // The nearest town, and which way it lies.
        val (town, away) = Atlas.nearest(37.9755, 23.7348)
        assertEquals("Athens", town.english)
        assertTrue(away < 2, "$away")
        val (far, distance) = Atlas.nearest(38.95, 22.5)
        assertEquals("Lamia", far.english)
        assertTrue(distance in 0.5..10.0, "$distance")
        assertEquals("north", Atlas.wind(2.0, greek = false))
        assertEquals("βορειοανατολικά", Atlas.wind(47.0, greek = true))
        assertEquals("south-west", Atlas.wind(225.0, greek = false))
        // Athens to Thessaloniki is some 300 km, to the north and a little west.
        val north = Atlas.distance(37.9838, 23.7275, 40.6401, 22.9444)
        assertTrue(north in 295.0..310.0, "$north")
        assertTrue(Atlas.bearing(37.9838, 23.7275, 40.6401, 22.9444) in 340.0..350.0)
    }
}
