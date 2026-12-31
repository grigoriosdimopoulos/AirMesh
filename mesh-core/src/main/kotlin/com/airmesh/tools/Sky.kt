package com.airmesh.tools

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

/** What time it is somewhere else. A model knows that Tokyo is ahead, and not what the clock says there in summer. */
class WorldClock(private val clock: () -> Instant = Instant::now, private val zone: () -> ZoneId = ZoneId::systemDefault) : Sense() {
    override val name = "time"
    override val title = "World time" to "Ώρα στον κόσμο"
    override val about = "what time it is right now in another city or country, and the time difference. Give the place."
    override val shown = listOf("What time is it in Tokyo?" to "Tokyo", "Τι ώρα είναι τώρα στη Νέα Υόρκη;" to "Νέα Υόρκη")

    override val hints = beginnings(
        "τι ωρα ειναι|τι ωρα εχει|τι ωρα εχουμε|τι ωρα θα ειναι|ποσεσ ωρεσ μπροστα|ποσεσ ωρεσ πισω|ποσο μπροστα|ποσο πισω|διαφορα ωρασ|ωρεσ διαφορα|διαφορα στην ωρα|" +
            "ζωνη ωρασ|τοπικη ωρα|ωρα ελλαδασ|ωρα (?:τωρα )?(?:στον|στην|στη|στο|στα|στισ|στουσ|σε) |what time is it|what'?s the time|what time will it be|what time is|time is it|time in|time difference|hours ahead|hours behind|" +
            "time zone|timezone|local time|current time",
    )

    /** Asked about no place, and about nothing else either, that is the time here. */
    private val now = beginnings("τι ωρα ειναι|τι ωρα εχουμε|τι ωρα εχει|τι ωρα πηγε|what time is it|what'?s the time|what is the time|current time")
    private fun here(flat: String): Boolean = now.containsMatchIn(flat) && Rest.of(flat, listOf(now, beginnings("ωρα(?![\\p{L}])|time(?![\\p{L}])"))).isEmpty()

    override fun fits(task: String): Boolean = flat(task).let { hints.containsMatchIn(it) && Atlas.find(task).isNotEmpty() || here(it) }

    override val terms get() = listOf(
        Days.vocabulary,
        beginnings("ωρα|ωρεσ|διαφορα|μπροστα|πισω|σχεση|ελλαδα|οταν|αναμεσα|μεταξυ|time|hours?|difference|ahead|behind|compared|between|when|clock"),
    )

    /** With nothing in it but places and the time. */
    override suspend fun certain(task: String): Boolean = here(flat(task)) || left(task, places = true).isEmpty()

    override fun says(answer: String, found: String, task: String): Boolean = Facts.said(answer, clocks.findAll(found).joinToString(" ") { it.value })

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val here = zone()
        val now = clock().atZone(here)
        val places = Atlas.find(input).take(MOST)
        fun day(moment: ZonedDateTime) = Days.day(moment.toLocalDate(), greek, now.toLocalDate())
        if (places.isEmpty()) return say(greek, "It is ${Days.hour(now.toLocalTime())}, ${day(now)}.", "Η ώρα είναι ${Days.hour(now.toLocalTime())}, ${day(now)}.")

        val said = Clocks.find(input)
        if (said != null) {
            // A time that the task says is one of here, unless the task says of where: "9 in the morning New York time".
            val flat = flat(input)
            val from = places.firstOrNull { place -> place.known?.let { known -> timeOf(known).containsMatchIn(flat) } == true }
            val moment = now.withZoneSameInstant(from?.zone ?: here).with(said)
            val others = (if (from == null) places else places - from).map { it.name(greek) to it.zone } + if (from == null) emptyList() else listOf(say(greek, "here", "εδώ") to here)
            val head = say(greek, "When it is ${Days.hour(said)} ", "Όταν η ώρα είναι ${Days.hour(said)} ") + (from?.let { "(${it.name(greek)})" } ?: say(greek, "here", "εδώ"))
            return head + ": " + others.joinToString(", ") { (name, zone) ->
                val there = moment.withZoneSameInstant(zone)
                val shift = ChronoUnit.DAYS.between(moment.toLocalDate(), there.toLocalDate())
                "$name ${Days.hour(there.toLocalTime())}" + when {
                    shift > 0 -> say(greek, " the next day", " την επόμενη μέρα")
                    shift < 0 -> say(greek, " the day before", " την προηγούμενη μέρα")
                    else -> ""
                }
            } + "."
        }
        return places.joinToString("\n") { place ->
            val there = now.withZoneSameInstant(place.zone)
            val minutes = (there.offset.totalSeconds - now.offset.totalSeconds) / 60
            "${place.name(greek)}: ${Days.hour(there.toLocalTime())}, ${day(there)}, " + when {
                minutes == 0 -> say(greek, "the same time as here", "ίδια ώρα με εδώ")
                minutes > 0 -> say(greek, "${Spans.told(minutes, false)} ahead of here", "${Spans.told(minutes, true)} μπροστά από εδώ")
                else -> say(greek, "${Spans.told(-minutes, false)} behind here", "${Spans.told(-minutes, true)} πίσω από εδώ")
            } + "."
        }
    }

    /** "New York time", "ώρα Νέας Υόρκης". */
    private fun timeOf(known: Regex): Regex = Regex("(?iu)(?:(?:${known.pattern}) time|ωρα (?:${known.pattern}))")

    private companion object {
        const val MOST = 4
        val clocks = Regex("[0-9]{2}:[0-9]{2}")
    }
}

/** A length of time in words. */
internal object Spans {
    /** "7 hours", "3 ώρες και 30 λεπτά". */
    fun told(minutes: Int, greek: Boolean): String {
        val hours = minutes / 60
        val rest = minutes % 60
        val h = if (hours == 0) null else "$hours " + say(greek, if (hours == 1) "hour" else "hours", if (hours == 1) "ώρα" else "ώρες")
        val m = if (rest == 0 && hours != 0) null else "$rest " + say(greek, if (rest == 1) "minute" else "minutes", if (rest == 1) "λεπτό" else "λεπτά")
        return listOfNotNull(h, m).joinToString(say(greek, " and ", " και "))
    }
}

/** A time of the day as people write it in a task: 15:00, 3 μ.μ., at 9 in the morning. */
internal object Clocks {
    private const val B = "(?<![\\p{L}\\p{N}_:.,/-])"
    private const val HALF = "(π\\.? ?μ\\.?|μ\\.? ?μ\\.?|a\\.? ?m\\.?|p\\.? ?m\\.?)"
    private val digital = Regex("(?iu)$B([0-9]{1,2})[:.]([0-9]{2})(?![0-9:./-])(?: ?$HALF(?![\\p{L}]))?")
    private val halved = Regex("(?iu)$B([0-9]{1,2}) ?$HALF(?![\\p{L}])")
    private val spoken = Regex(
        "(?iu)(?<![\\p{L}\\p{N}_])(?:στισ|στη|at) ([0-9]{1,2})(?![0-9:./-]| (?:ιανουαρ|φεβρουαρ|μαρτ|απριλ|μαι|ιουν|ιουλ|αυγουστ|σεπτεμβρ|οκτωβρ|νοεμβρ|δεκεμβρ|[a-z]*uary|march|april|may|june|july|august|[a-z]*ember|october))" +
            "(?: (?:η ωρα|o'?clock))?(?: (?:το |τη |in the |at )?(πρωι|μεσημερι|απογευμα|βραδυ|νυχτα|morning|afternoon|evening|night))?",
    )

    private val parted = Regex(
        "(?iu)(?<![\\p{L}\\p{N}_:.,/-])([0-9]{1,2})(?: η ωρα| o'?clock)? (?:το |τη |in the |at )(πρωι|μεσημερι|απογευμα|βραδυ|νυχτα|morning|afternoon|evening|night)(?![\\p{L}])",
    )

    private fun late(half: String): Boolean? = flat(half).filter { it.isLetter() }.let { letters -> if (letters.isEmpty()) null else letters == "μμ" || letters == "pm" }

    private fun time(hour: Int, minute: Int, late: Boolean?): LocalTime? {
        if (minute > 59) return null
        val of = when {
            late == null -> hour
            hour > 12 || hour == 0 -> return if (hour < 24) LocalTime.of(hour, minute) else null
            late -> if (hour == 12) 12 else hour + 12
            else -> if (hour == 12) 0 else hour
        }
        return if (of in 0..23) LocalTime.of(of, minute) else null
    }

    /** The first time of the day that [text] names, or nothing. */
    fun find(text: String): LocalTime? {
        val flat = flat(text)
        digital.find(flat)?.let { match -> time(match.groupValues[1].toInt(), match.groupValues[2].toInt(), late(match.groupValues[3]))?.let { return it } }
        halved.find(flat)?.let { match -> time(match.groupValues[1].toInt(), 0, late(match.groupValues[2]))?.let { return it } }
        (parted.find(flat) ?: spoken.find(flat))?.let { match ->
            val hour = match.groupValues[1].toInt()
            val late = when (match.groupValues[2]) {
                "" -> null
                "πρωι", "morning" -> false
                // One at night is one in the morning.
                "νυχτα", "night" -> hour in 6..11
                "μεσημερι" -> hour < 11
                else -> true
            }
            return time(hour, 0, late)
        }
        return null
    }
}

/**
 * When the sun rises and sets, and what the moon looks like. It is computed here, from where a town
 * is and what day it is, as an almanac does: to the minute for the sun, and to a few minutes for the moon.
 */
class Sky(private val clock: () -> Instant = Instant::now, private val zone: () -> ZoneId = ZoneId::systemDefault) : Sense() {
    override val name = "sun"
    override val title = "Sun and moon" to "Ήλιος και σελήνη"
    override val about = "when the sun rises and sets, how long the day is, and the phase of the moon. Give the town and the day."
    override val shown = listOf("When does the sun set today?" to "sunset today", "Πότε έχει πανσέληνο;" to "πανσέληνος")

    override val hints = beginnings(
        "ηλιοβασιλεμ|ανατολη του ηλιου|ανατολη ηλιου|δυση του ηλιου|δυση ηλιου|ξημερων|χαραζει|χαραμα|νυχτων|σκοτεινιαζ|βραδιαζ|σουρουπ|λυκοφωσ|" +
            "διαρκεια τησ (?:η)?μερασ|ποσεσ ωρεσ (?:η)?μερα|ποσεσ ωρεσ φωσ|μεγαλωνει η μερα|μικραινει η μερα|" +
            "sunrise|sunset|sun rise|sun set|sunup|sundown|daylight|dawn|dusk|golden hour|length of the day|" + MOON,
    )
    private val moon = beginnings(MOON)
    private val sun = beginnings("ηλιο[συ]?(?![\\p{L}])|sun(?![\\p{L}])")
    private val moves = beginnings("ανατελλ|ανατειλ|δυει|δυσει|δυση|ανατολη|βγαινει|βγει|πεφτει|βασιλευ|rise|rises|set|sets|go down|goes down|come up|comes up")

    /** The sun and the moon over a place on earth, on a day: not why the moon has phases, and not when the sun sets on Mars. */
    override fun fits(task: String): Boolean = flat(task).let {
        (hints.containsMatchIn(it) || (sun.containsMatchIn(it) && moves.containsMatchIn(it))) && !general(it) && (mine(it) || loose(task, places = true))
    }

    override val terms get() = listOf(
        sun, moves, Days.vocabulary,
        beginnings(
            "ωρα|ωρεσ|λεπτα|φαση|φεγγαρι|γεματο|διαρκ|κρατα|μερα|ημερα|νυχτα|φωσ|σκοταδι|εχει|εχουμε|επομεν|ουρανο|" +
                "time|hours?|minutes|phase|long|lasts?|day|night|light|dark|next|sky|there",
        ),
    )

    override suspend fun certain(task: String): Boolean = left(task, places = true).isEmpty()

    override val daily get() = true

    override fun says(answer: String, found: String, task: String): Boolean = Facts.said(answer, clocks.findAll(found).joinToString(" ") { it.value })

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val flat = flat(input)
        val here = zone()
        val now = clock()
        val today = now.atZone(here).toLocalDate()
        val ofMoon = moon.containsMatchIn(flat)
        val ofSun = !ofMoon || sun.containsMatchIn(flat)
        val day = Days.find(input, today)?.from ?: today
        val lines = ArrayList<String>()
        if (ofSun) {
            val place = Atlas.find(input).firstOrNull() ?: Atlas.home(here)
                ?: return aside(
                    greek,
                    "I do not know which town this phone is in. Name one: when does the sun set in Larissa?",
                    "Δεν ξέρω σε ποια πόλη είναι το κινητό. Πες μου μια πόλη: πότε δύει ο ήλιος στη Λάρισα;",
                )
            val head = "${place.name(greek)}, ${Days.told(day, now.atZone(place.zone).toLocalDate(), greek)}: "
            val sun = Almanac.sun(day, place.latitude, place.longitude, Almanac.RIM)
            val light = Almanac.sun(day, place.latitude, place.longitude, Almanac.LIGHT)
            fun hour(moment: Instant) = Days.hour(moment.atZone(place.zone).toLocalTime().plusSeconds(30).truncatedTo(ChronoUnit.MINUTES))
            lines += when {
                sun == null && Almanac.up(day, place.latitude, place.longitude) -> head + say(greek, "the sun does not set.", "ο ήλιος δεν δύει.")
                sun == null -> head + say(greek, "the sun does not rise.", "ο ήλιος δεν ανατέλλει.")
                else -> {
                    val minutes = (Duration.between(sun.first, sun.second).seconds / 60.0).roundToInt()
                    head + say(
                        greek,
                        "the sun rises at ${hour(sun.first)} and sets at ${hour(sun.second)}. The day is ${Spans.told(minutes, false)} long.",
                        "ο ήλιος ανατέλλει στις ${hour(sun.first)} και δύει στις ${hour(sun.second)}. Η μέρα κρατά ${Spans.told(minutes, true)}.",
                    ) + (light?.let { " " + say(greek, "There is light from ${hour(it.first)} to ${hour(it.second)}.", "Φως υπάρχει από τις ${hour(it.first)} έως τις ${hour(it.second)}.") }.orEmpty())
                }
            }
        }
        if (ofMoon) {
            // What it looks like in the evening of the day that is asked about, or now.
            val at = if (day == today) now else day.atTime(21, 0).atZone(here).toInstant()
            val before = Almanac.newMoon(at, after = false)
            val after = Almanac.newMoon(at, after = true)
            val part = Duration.between(before, at).seconds.toDouble() / Duration.between(before, after).seconds
            val lit = ((1 - cos(2 * Math.PI * part)) / 2 * 100).roundToInt()
            val full = Almanac.fullMoon(at)
            fun moment(instant: Instant) = instant.atZone(here).let { "${Days.day(it.toLocalDate(), greek, today)} ${say(greek, "at", "στις")} ${Days.hour(it.toLocalTime())}" }
            val phase = Almanac.phase(part, greek)
            val whenever = if (day == today) say(greek, "The moon now", "Η σελήνη τώρα") else say(greek, "The moon on ${Days.day(day, false, today)}", "Η σελήνη, ${Days.day(day, true, today)}")
            lines += "$whenever: $phase, " + say(greek, "$lit% of it lit.", "φωτισμένο το $lit%.") + " " +
                say(greek, "Next full moon: ${moment(full)}. Next new moon: ${moment(after)}.", "Επόμενη πανσέληνος: ${moment(full)}. Επόμενη νέα σελήνη: ${moment(after)}.")
        }
        return lines.joinToString("\n")
    }

    private companion object {
        const val MOON = "πανσελην|φεγγαρι|σεληνη|σεληνησ|full moon|new moon|moon"
        val clocks = Regex("[0-9]{2}:[0-9]{2}")
    }
}

/** The sun and the moon, computed. */
internal object Almanac {
    private fun sinD(degrees: Double) = sin(Math.toRadians(degrees))
    private fun cosD(degrees: Double) = cos(Math.toRadians(degrees))

    /** A day of the astronomers as a moment of ours. */
    private fun instant(julian: Double): Instant = Instant.ofEpochSecond(((julian - 2440587.5) * 86_400).roundToLong())

    private fun julian(instant: Instant): Double = instant.epochSecond / 86_400.0 + 2440587.5

    private class Noon(val transit: Double, val declination: Double)

    /** When the sun stands highest over a place on [day], and how far north of the equator it stands then. */
    private fun noon(day: LocalDate, longitude: Double): Noon {
        // Days since the noon of the first of January 2000, at the place.
        val n = day.toEpochDay() + 2440588 - 2451545 - longitude / 360
        val anomaly = (357.5291 + 0.98560028 * n) % 360
        val centre = 1.9148 * sinD(anomaly) + 0.0200 * sinD(2 * anomaly) + 0.0003 * sinD(3 * anomaly)
        val ecliptic = (anomaly + centre + 180 + 102.9372) % 360
        val transit = 2451545.0 + n + 0.0053 * sinD(anomaly) - 0.0069 * sinD(2 * ecliptic)
        return Noon(transit, Math.toDegrees(asin(sinD(ecliptic) * sinD(23.4397))))
    }

    /**
     * When the sun comes over the horizon of a place on [day] and when it goes under, or nothing where
     * it does neither that day. [below] is how far under the horizon its middle stands at that moment:
     * 0.833 degrees for its rim, with what the air bends, and 6 for the light before and after.
     */
    fun sun(day: LocalDate, latitude: Double, longitude: Double, below: Double): Pair<Instant, Instant>? {
        val noon = noon(day, longitude)
        val cosine = (sinD(-below) - sinD(latitude) * sinD(noon.declination)) / (cosD(latitude) * cosD(noon.declination))
        if (abs(cosine) > 1) return null
        val angle = Math.toDegrees(acos(cosine)) / 360
        return instant(noon.transit - angle) to instant(noon.transit + angle)
    }

    /** Whether the sun is over a place at the noon of [day]: the summer of the far north, where it never sets. */
    fun up(day: LocalDate, latitude: Double, longitude: Double): Boolean {
        val noon = noon(day, longitude)
        return sinD(latitude) * sinD(noon.declination) + cosD(latitude) * cosD(noon.declination) > 0
    }

    /**
     * The moment of a new moon, or of a full one for [k] and a half, counted from the first new moon
     * of the year 2000, after Jean Meeus.
     */
    private fun lunation(k: Double): Instant {
        val t = k / 1236.85
        val full = (k - floor(k)) > 0.25
        val e = 1 - 0.002516 * t - 0.0000074 * t * t
        val m = 2.5534 + 29.10535670 * k - 0.0000014 * t * t - 0.00000011 * t * t * t
        val n = 201.5643 + 385.81693528 * k + 0.0107582 * t * t + 0.00001238 * t * t * t - 0.000000058 * t * t * t * t
        val f = 160.7108 + 390.67050284 * k - 0.0016118 * t * t - 0.00000227 * t * t * t + 0.000000011 * t * t * t * t
        val o = 124.7746 - 1.56375588 * k + 0.0020672 * t * t + 0.00000215 * t * t * t
        val c = if (full) doubleArrayOf(-0.40614, 0.17302, 0.01614, 0.01043, 0.00734, -0.00515, 0.00209) else doubleArrayOf(-0.40720, 0.17241, 0.01608, 0.01039, 0.00739, -0.00514, 0.00208)
        val correction = c[0] * sinD(n) + c[1] * e * sinD(m) + c[2] * sinD(2 * n) + c[3] * sinD(2 * f) + c[4] * e * sinD(n - m) + c[5] * e * sinD(n + m) +
            c[6] * e * e * sinD(2 * m) - 0.00111 * sinD(n - 2 * f) - 0.00057 * sinD(n + 2 * f) + 0.00056 * e * sinD(2 * n + m) - 0.00042 * sinD(3 * n) +
            0.00042 * e * sinD(m + 2 * f) + 0.00038 * e * sinD(m - 2 * f) - 0.00024 * e * sinD(2 * n - m) - 0.00017 * sinD(o) - 0.00007 * sinD(n + 2 * m) +
            0.00004 * sinD(2 * n - 2 * f) + 0.00004 * sinD(3 * m) + 0.00003 * sinD(n + m - 2 * f) + 0.00003 * sinD(2 * n + 2 * f) - 0.00003 * sinD(n + m + 2 * f) +
            0.00003 * sinD(n - m + 2 * f) - 0.00002 * sinD(n - m - 2 * f) - 0.00002 * sinD(3 * n + m) + 0.00002 * sinD(4 * n)
        val day = 2451550.09766 + 29.530588861 * k + 0.00015437 * t * t - 0.000000150 * t * t * t + 0.00000000073 * t * t * t * t + correction
        // The astronomers' clock is ahead of ours by a little more than a minute in these years.
        return instant(day).minusSeconds(AHEAD)
    }

    /** About which new moon since the year 2000 is the one around [at]. */
    private fun count(at: Instant): Double = floor((julian(at) - 2451550.09766) / 29.530588861)

    /** The first new moon [after] a moment, or the last one before it. */
    fun newMoon(at: Instant, after: Boolean): Instant {
        val k = count(at)
        val near = (-2..2).map { lunation(k + it) }
        return if (after) near.first { it.isAfter(at) } else near.last { !it.isAfter(at) }
    }

    /** The first full moon after a moment. */
    fun fullMoon(at: Instant): Instant = count(at).let { k -> (-2..2).map { lunation(k + it + 0.5) }.first { it.isAfter(at) } }

    /** What the moon looks like when [part] of the way from one new moon to the next has passed. */
    fun phase(part: Double, greek: Boolean): String = when {
        part < 0.02 || part > 0.98 -> say(greek, "new moon", "νέα σελήνη")
        part < 0.23 -> say(greek, "waxing crescent", "αύξων μηνίσκος")
        part < 0.27 -> say(greek, "first quarter", "πρώτο τέταρτο")
        part < 0.48 -> say(greek, "waxing gibbous", "αύξων αμφίκυρτος")
        part < 0.52 -> say(greek, "full moon", "πανσέληνος")
        part < 0.73 -> say(greek, "waning gibbous", "φθίνων αμφίκυρτος")
        part < 0.77 -> say(greek, "last quarter", "τελευταίο τέταρτο")
        else -> say(greek, "waning crescent", "φθίνων μηνίσκος")
    }

    private const val AHEAD = 70L

    /** How far under the horizon the middle of the sun stands when its rim shows, and when the light of the day begins. */
    const val RIM = 0.833
    const val LIGHT = 6.0
}
