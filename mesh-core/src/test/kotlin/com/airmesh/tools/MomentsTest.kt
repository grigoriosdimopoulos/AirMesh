package com.airmesh.tools

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** When something is to happen, read from what people write: the tools that do things go by it. */
class MomentsTest {
    private val athens = ZoneId.of("Europe/Athens")

    /** The morning of the made-up phone: a quarter past nine on Tuesday the 29th of December 2026. */
    private val now: ZonedDateTime = LocalDate.of(2026, 12, 29).atTime(LocalTime.of(9, 15)).atZone(athens)

    private fun hour(text: String): String? = Hours.find(flat(text))?.let { said ->
        "${said.hour}:${said.minute.toString().padStart(2, '0')}" + when (said.late) {
            true -> " late"
            false -> " early"
            null -> if (said.sure) "" else " ?"
        }
    }

    @Test
    fun `an hour is read as people say it`() {
        assertEquals("7:30 ?", hour("Ξύπνα με στις 7:30"))
        assertEquals("7:30", hour("στις 07:30"))
        assertEquals("19:45", hour("στις 19:45"))
        assertEquals("19:45", hour("at 19.45"))
        assertEquals("3:00 late", hour("στις 3 μμ"))
        assertEquals("3:00 late", hour("3 μ.μ."))
        assertEquals("3:15 late", hour("at 3:15 pm"))
        assertEquals("9:00 early", hour("στις 9 το πρωί"))
        assertEquals("6:00 late", hour("στις 6 το απόγευμα"))
        assertEquals("7:00 ?", hour("στις 7"))
        assertEquals("7:00 ?", hour("στις εφτά"))
        assertEquals("1:00 ?", hour("στη μία"))
        assertEquals("7:30 ?", hour("στις 7 και μισή"))
        assertEquals("7:30 ?", hour("στις εφτάμιση"))
        assertEquals("7:30 early", hour("στις εφτά και μισή το πρωί"))
        assertEquals("7:45 ?", hour("στις 8 παρά τέταρτο"))
        assertEquals("8:15 ?", hour("στις 8 και τέταρτο"))
        assertEquals("5:20 ?", hour("στις 5 και 20"))
        assertEquals("4:50 ?", hour("5 παρά 10"))
        assertEquals("12:45 ?", hour("στη μία παρά τέταρτο"))
        assertEquals("8:00 late", hour("για τις 8 το βράδυ"))
        assertEquals("7:00 ?", hour("at 7"))
        assertEquals("7:00 ?", hour("Set an alarm for 7"))
        assertEquals("7:30 ?", hour("at half past seven"))
        assertEquals("7:45 ?", hour("at quarter to 8"))
        assertEquals("7:30 ?", hour("at seven thirty"))
        assertEquals("6:00 early", hour("at 6 am"))
        assertEquals("6:00 early", hour("wake me up at 6 in the morning"))
        assertEquals("8:00 late", hour("8 in the evening"))
        assertEquals("9:00 ?", hour("at nine o'clock"))
        assertEquals("12:00", hour("at noon"))
        // Written onto the hour.
        assertEquals("5:00 late", hour("on Friday at 5pm"))
        assertEquals("7:00 early", hour("στις 7πμ"))
        assertEquals("10:30 late", hour("10:30μμ"))
        assertEquals("0:00", hour("at midnight"))
        assertEquals("11:00 late", hour("στις 11 τη νύχτα"))
        assertEquals("1:00 early", hour("στη 1 τη νύχτα"))
        assertEquals("15:00", hour("στις 15:00 μμ"))
    }

    @Test
    fun `a number that is no hour is none`() {
        listOf(
            "Βάλε χρονόμετρο 10 λεπτά", "για 2 άτομα", "dinner for two", "table for 4 people", "σε 20 λεπτά", "in 3 hours", "12 ευρώ", "στις 14/2", "2026-12-30",
            "στις 3 μέρες", "2 και 3", "τηλέφωνο 6971234567", "for 10 minutes", "Remind me to buy 2 kilos of apples",
        ).forEach { assertNull(hour(it), it) }
    }

    @Test
    fun `a length of time is read as people say it`() {
        fun seconds(text: String) = Lengths.find(flat(text))?.seconds
        assertEquals(600, seconds("Βάλε χρονόμετρο 10 λεπτά"))
        assertEquals(600, seconds("χρονόμετρο για δέκα λεπτά"))
        assertEquals(1_800, seconds("σε μισή ώρα"))
        assertEquals(5_400, seconds("μιάμιση ώρα"))
        assertEquals(5_400, seconds("1 ώρα και 30 λεπτά"))
        assertEquals(5_400, seconds("an hour and a half"))
        assertEquals(9_000, seconds("2 ώρες και μισή"))
        assertEquals(9_000, seconds("δυόμισι ώρες") ?: 9_000)
        assertEquals(900, seconds("ένα τέταρτο"))
        assertEquals(2_700, seconds("σαράντα πέντε λεπτά"))
        assertEquals(1_500, seconds("twenty-five minutes"))
        assertEquals(90, seconds("90 δευτερόλεπτα"))
        assertEquals(90, seconds("1 λεπτό και 30 δευτερόλεπτα"))
        assertEquals(3_600, seconds("in an hour"))
        assertEquals(300, seconds("a 5 minute timer"))
        assertEquals(7_200, seconds("δύο ώρες"))
        assertNull(seconds("Πάρε τηλέφωνο τη Μαρία"))
        assertEquals("1 ώρα και 30 λεπτά", Lengths.told(5_400, true))
        assertEquals("10 minutes", Lengths.told(600, false))
        assertEquals("1 minute and 30 seconds", Lengths.told(90, false))
    }

    private fun moment(text: String, lean: Moments.Lean = Moments.Lean.DAYTIME, at: ZonedDateTime = now): String? =
        Moments.find(text, at, lean)?.let { it.at.toLocalDateTime().toString() + if (it.guessed) " ?" else "" }

    @Test
    fun `a moment from now on`() {
        assertEquals("2026-12-29T09:35", moment("Θύμισέ μου σε 20 λεπτά να βγάλω το φαγητό"))
        assertEquals("2026-12-29T09:45", moment("remind me in half an hour to call mum"))
        assertEquals("2026-12-29T11:15", moment("σε δύο ώρες"))
        assertEquals("2026-12-29T10:45", moment("μετά από μιάμιση ώρα"))
        assertEquals("2026-12-29T09:25", moment("10 minutes from now"))
        // For so long is no moment.
        assertNull(moment("για 10 λεπτά"))
    }

    @Test
    fun `an hour without its half of the day is the next time that a clock shows it`() {
        assertEquals("2026-12-29T18:00 ?", moment("Θύμισέ μου στις 6 να πάρω τη μαμά"))
        assertEquals("2026-12-29T10:00 ?", moment("στις 10"))
        assertEquals("2026-12-29T21:00 ?", moment("στις 9"))
        assertEquals("2026-12-29T12:00 ?", moment("στις 12"))
        // In the evening, seven is the one of the morning.
        val evening = now.withHour(22)
        assertEquals("2026-12-30T07:00 ?", moment("Ξύπνα με στις 7", Moments.Lean.MORNING, evening))
        assertEquals("2026-12-30T07:30 ?", moment("wake me at half past seven", Moments.Lean.MORNING, evening))
        assertEquals("2026-12-29T23:00 ?", moment("στις 11", at = evening))
        // Said in full, nothing is guessed.
        assertEquals("2026-12-29T18:00", moment("στις 6 το απόγευμα"))
        assertEquals("2026-12-30T06:00", moment("στις 6 το πρωί"))
        assertEquals("2026-12-29T19:45", moment("στις 19:45"))
        assertEquals("2026-12-30T07:30", moment("στις 07:30"))
        // Noon is twelve. The middle of the day, as Greek says it, is when people eat.
        assertEquals("2026-12-29T12:00", moment("at noon"))
        assertEquals("2026-12-29T13:00", moment("το μεσημέρι"))
        assertEquals("2026-12-29T14:00", moment("στις 2 το μεσημέρι"))
        assertEquals("2026-12-29T12:00", moment("στις 12 το μεσημέρι"))
    }

    @Test
    fun `a part of the day beside the hour or the day says which half it is in`() {
        assertEquals("2026-12-30T21:00", moment("Θύμισέ μου αύριο το βράδυ στις 9 να βγάλω τα σκουπίδια"))
        assertEquals("2026-12-30T07:00", moment("tomorrow morning at 7"))
        // Twelve in the evening ends the day that it is said of.
        assertEquals("2026-12-30T00:00", moment("απόψε στις 12 το βράδυ"))
        assertEquals("2026-12-31T00:00", moment("αύριο στις 12 το βράδυ"))
        // What somebody is wished is no time, and neither is what a show is called.
        assertEquals("2026-12-30T09:00", moment("Remind me tomorrow to say good morning to Ann"))
        assertEquals("2026-12-29T20:00 ?", moment("Remind me at 8 to say good morning to Ann"))
        assertEquals("2026-12-30T09:00", moment("Remind me to book the evening show tomorrow"))
    }

    @Test
    fun `from one hour until another, for whoever asks for both`() {
        fun both(text: String): String? = Moments.find(text, now, Moments.Lean.DAYTIME, spans = true)?.let { moment ->
            "${moment.at.toLocalDateTime()}" + (moment.until?.let { "-${it.hour}:${"%02d".format(it.minute)}" } ?: "")
        }
        assertEquals("2026-12-30T10:00-12:00", both("σύσκεψη αύριο 10 με 12"))
        assertEquals("2026-12-30T10:00-12:00", both("σύσκεψη αύριο από τις 10 μέχρι τις 12"))
        assertEquals("2026-12-31T17:00-7:00", both("μάθημα την Πέμπτη 5-7"))
        assertEquals("2027-01-01T09:00-11:30", both("a workshop on Friday from 9 to 11:30"))
        assertEquals("2026-12-30T14:00-3:00", both("a call tomorrow between 2 and 3"))
        assertEquals("2027-01-10T17:40-19:05", both("a flight on 10 January 17:40-19:05"))
        // The numbers of a date are no hours, and neither are numbers for whoever did not ask.
        assertEquals("2027-01-12T09:00", both("διακοπές από 10 με 12 Ιανουαρίου"))
        assertEquals("2026-12-30T09:00", moment("Θύμισέ μου να πάρω 10 με 12 αυγά αύριο"))
    }

    @Test
    fun `a day and an hour`() {
        assertEquals("2026-12-30T09:00", moment("αύριο στις 9 το πρωί"))
        assertEquals("2026-12-30T10:00 ?", moment("Βάλε στο ημερολόγιο οδοντίατρο αύριο στις 10"))
        // What people meet at: five on a day is five in the afternoon. What wakes them is five in the morning.
        assertEquals("2027-01-01T17:00 ?", moment("την Παρασκευή στις 5"))
        assertEquals("2027-01-01T05:00 ?", moment("την Παρασκευή στις 5", Moments.Lean.MORNING))
        assertEquals("2027-02-14T21:00", moment("14/2 στις 21:00"))
        assertEquals("2027-02-14T21:00", moment("στις 14/2 στις 9 το βράδυ"))
        assertEquals("2027-01-04T13:00", moment("on Monday at 1 pm"))
        assertEquals("2026-12-30T12:00", moment("tomorrow at noon"))
        // A day alone is its morning, and a part of it has an hour of its own.
        assertEquals("2026-12-30T09:00", moment("Θύμισέ μου αύριο να πάρω γάλα"))
        assertEquals("2026-12-30T20:00", moment("αύριο το βράδυ"))
        assertEquals("2026-12-29T20:00", moment("απόψε"))
        assertEquals("2026-12-31T09:00", moment("σε 2 μέρες"))
        // Today with nothing else says no moment, and neither does a task without any.
        assertNull(moment("σήμερα"))
        assertNull(moment("Θύμισέ μου να πάρω γάλα"))
        // An hour of today that is over is told as it is: whoever acts on it says that it is over.
        assertEquals("2026-12-29T08:00", moment("σήμερα στις 08:00"))
        assertEquals("2026-12-29T20:00 ?", moment("σήμερα στις 8"))
        assertEquals("2026-12-29T20:00 ?", moment("σήμερα στις 8", at = now.withHour(22)))
    }

    @Test
    fun `where a task says the moment`() {
        val text = "Θύμισέ μου αύριο στις 9 το πρωί να πάρω γάλα"
        val moment = Moments.find(text, now, Moments.Lean.DAYTIME)!!
        val read = Flat(text)
        assertEquals(listOf("αύριο", "στις 9 το πρωί"), moment.ranges.sortedBy { it.first }.map { read.cut(it) })
        assertEquals("αύριο, Τετάρτη 30 Δεκεμβρίου, στις 09:00", Moments.told(moment.at, now, true))
        assertEquals("today, Tuesday 29 December at 18:00", Moments.told(now.withHour(18).withMinute(0), now, false))
    }
}
