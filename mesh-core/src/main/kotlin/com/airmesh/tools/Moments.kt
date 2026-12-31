package com.airmesh.tools

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Small numbers as people say them: for how many minutes, at what hour. */
internal object Numerals {
    private val ones = mapOf(
        "ενα" to 1, "ενασ" to 1, "εναν" to 1, "μια" to 1, "μιασ" to 1, "δυο" to 2, "τρεισ" to 3, "τρια" to 3, "τεσσερισ" to 4, "τεσσερα" to 4,
        "πεντε" to 5, "εξι" to 6, "επτα" to 7, "εφτα" to 7, "οκτω" to 8, "οχτω" to 8, "εννεα" to 9, "εννια" to 9,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
    )
    private val teens = mapOf(
        "δεκα" to 10, "εντεκα" to 11, "ενδεκα" to 11, "δωδεκα" to 12, "δεκατρια" to 13, "δεκατρεισ" to 13, "δεκατεσσερα" to 14, "δεκατεσσερισ" to 14,
        "δεκαπεντε" to 15, "δεκαεξι" to 16, "δεκαεφτα" to 17, "δεκαεπτα" to 17, "δεκαοχτω" to 18, "δεκαοκτω" to 18, "δεκαεννια" to 19, "δεκαεννεα" to 19,
        "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
    )
    private val tens = mapOf(
        "εικοσι" to 20, "τριαντα" to 30, "σαραντα" to 40, "πενηντα" to 50, "εξηντα" to 60, "εβδομηντα" to 70, "ογδοντα" to 80, "ενενηντα" to 90,
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
    )

    private fun any(words: Map<String, Int>): String = words.keys.sortedByDescending { it.length }.joinToString("|")

    /** A number up to 9999 in digits or up to 99 in words, as one piece of a pattern for a text that is flat. It makes no group. */
    val N: String = "(?:[0-9]{1,4}|(?:${any(tens)})(?:[ -](?:${any(ones)}))?|${any(teens)}|${any(ones)})"

    /** What a number that [N] found is worth. */
    fun worth(written: String): Int? {
        written.toIntOrNull()?.let { return it }
        teens[written]?.let { return it }
        ones[written]?.let { return it }
        val parts = written.split(' ', '-')
        val ten = tens[parts[0]] ?: return null
        return ten + (parts.getOrNull(1)?.let { ones[it] ?: return null } ?: 0)
    }
}

/** A length of time as a task says it: ten minutes, an hour and a half, ninety seconds. */
internal object Lengths {
    class Length(val seconds: Long, val range: IntRange)

    private const val B = "(?<![\\p{L}\\p{N}_])"
    private const val E = "(?![\\p{L}\\p{N}_])"
    private val N = Numerals.N
    private const val HOURS = "ωρα|ωρεσ|ωρων|ωριτσα|hours?|hrs?"
    private const val MINUTES = "λεπτο|λεπτα|λεπτων|λεπτακι|λεπτακια|minutes?|mins?"
    private const val SECONDS = "δευτερολεπτο|δευτερολεπτα|δευτερολεπτων|seconds?|secs?"

    private val halves = Regex("(?iu)$B(?:μιαμιση ωρα|ενα(?:μι)?ση ωρα|μια(?:μι)? ?ωρα και μιση|(?:an|one) hour and a half|one and a half hours?|an? hour and a half)$E")
    private val half = Regex("(?iu)$B(?:μιση ωρα|μισαωρο|half an hour|half hour|a half hour)$E")
    private val quarter = Regex("(?iu)$B(?:(τρια τεταρτα|three quarters of an hour)|(?:ενα )?τεταρτο(?: τησ ωρασ)?|a quarter of an hour|quarter of an hour|a quarter hour)$E")
    private val hours = Regex(
        "(?iu)$B($N|an?) ?(?:$HOURS)$E(?: (?:και|and) (?:(μιση|a half)|(τρια τεταρτα|three quarters)|((?:ενα )?τεταρτο|a quarter)|($N) ?(?:$MINUTES))$E)?",
    )
    private val hoursAndHalf = Regex("(?iu)$B($N) (?:και μιση|and a half) (?:$HOURS)$E|$B($N)μιση (?:$HOURS)$E")
    private val minutes = Regex("(?iu)$B($N|an?) ?(?:$MINUTES)$E(?: (?:και|and) (?:(μισο|a half)|($N) ?(?:$SECONDS))$E)?")
    private val seconds = Regex("(?iu)$B($N) ?(?:$SECONDS)$E")

    private fun count(written: String): Int? = if (written == "a" || written == "an") 1 else Numerals.worth(written)

    /** Every length of time in a text that is [flat], in the order in which it names them. */
    fun all(flat: String): List<Length> {
        val found = ArrayList<Length>()
        halves.findAll(flat).forEach { found += Length(5_400, it.range) }
        half.findAll(flat).forEach { found += Length(1_800, it.range) }
        hoursAndHalf.findAll(flat).forEach { match ->
            count(match.groupValues[1].ifEmpty { match.groupValues[2] })?.let { found += Length(it * 3_600L + 1_800, match.range) }
        }
        hours.findAll(flat).forEach { match ->
            val whole = count(match.groupValues[1]) ?: return@forEach
            val more = when {
                match.groupValues[2].isNotEmpty() -> 1_800L
                match.groupValues[3].isNotEmpty() -> 2_700L
                match.groupValues[4].isNotEmpty() -> 900L
                else -> match.groupValues[5].takeIf { it.isNotEmpty() }?.let { count(it) }?.times(60L) ?: 0L
            }
            found += Length(whole * 3_600L + more, match.range)
        }
        quarter.findAll(flat).forEach { found += Length(if (it.groupValues[1].isNotEmpty()) 2_700 else 900, it.range) }
        minutes.findAll(flat).forEach { match ->
            val whole = count(match.groupValues[1]) ?: return@forEach
            val more = if (match.groupValues[2].isNotEmpty()) 30L else match.groupValues[3].takeIf { it.isNotEmpty() }?.let { count(it) }?.toLong() ?: 0L
            found += Length(whole * 60L + more, match.range)
        }
        seconds.findAll(flat).forEach { match -> count(match.groupValues[1])?.let { found += Length(it.toLong(), match.range) } }
        // What is said in the most words at a place is what is meant there: "an hour and a half" and not "an hour".
        val kept = ArrayList<Length>()
        found.sortedWith(compareBy<Length> { it.range.first }.thenByDescending { it.range.last }).forEach { one ->
            if (kept.none { one.range.first <= it.range.last && it.range.first <= one.range.last }) kept += one
        }
        return kept
    }

    fun find(flat: String): Length? = all(flat).firstOrNull()

    /** "10 λεπτά", "1 ώρα και 30 λεπτά", "45 δευτερόλεπτα". */
    fun told(seconds: Long, greek: Boolean): String {
        val h = seconds / 3_600
        val m = seconds % 3_600 / 60
        val s = seconds % 60
        return listOfNotNull(
            h.takeIf { it > 0 }?.let { "$it " + say(greek, if (it == 1L) "hour" else "hours", if (it == 1L) "ώρα" else "ώρες") },
            m.takeIf { it > 0 }?.let { "$it " + say(greek, if (it == 1L) "minute" else "minutes", if (it == 1L) "λεπτό" else "λεπτά") },
            s.takeIf { it > 0 || seconds == 0L }?.let { "$it " + say(greek, if (it == 1L) "second" else "seconds", if (it == 1L) "δευτερόλεπτο" else "δευτερόλεπτα") },
        ).joinToString(say(greek, " and ", " και "))
    }
}

/**
 * An hour of the day as people say it to somebody who is to do something then: at seven, half past
 * eight, 19:45, at six in the evening. Whether a seven is one of the morning is not always said, and
 * whoever acts on it has to know that it was not.
 */
internal object Hours {
    /**
     * An hour and a minute as they were said. [late] is whether it was said to be after noon, and null where
     * nobody said. [sure] of the hour as it stands is whoever wrote it the way a timetable does: 19:45, 07:30.
     * And [midnight] is twelve in the evening, which ends the day that it is said of.
     */
    class Said(val hour: Int, val minute: Int, val late: Boolean?, val sure: Boolean, val range: IntRange, val midnight: Boolean = false)

    private const val B = "(?<![\\p{L}\\p{N}_:.,/-])"
    private const val E = "(?![\\p{L}\\p{N}_])"
    private val words = mapOf(
        "μια" to 1, "μιαμιση" to 1, "δυο" to 2, "δυομιση" to 2, "τρεισ" to 3, "τρεισημιση" to 3, "τεσσερισ" to 4, "τεσσερισημιση" to 4, "πεντε" to 5, "πεντεμιση" to 5,
        "εξι" to 6, "εξιμιση" to 6, "εφτα" to 7, "επτα" to 7, "εφταμιση" to 7, "επταμιση" to 7, "οχτω" to 8, "οκτω" to 8, "οχτωμιση" to 8, "οκτωμιση" to 8,
        "εννια" to 9, "εννεα" to 9, "εννιαμιση" to 9, "δεκα" to 10, "δεκαμιση" to 10, "εντεκα" to 11, "ενδεκα" to 11, "εντεκαμιση" to 11, "δωδεκα" to 12, "δωδεκαμιση" to 12,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12,
    )
    private const val HALF = "(π\\.? ?μ\\.?|μ\\.? ?μ\\.?|a\\.? ?m\\.?|p\\.? ?m\\.?)"

    /** The same written onto the hour: "5pm". */
    private const val HALVED = "(?:π\\.?μ\\.?|μ\\.?μ\\.?|a\\.?m\\.?|p\\.?m\\.?)"
    private const val PART = "(?:το |τη |τα |in the |at )?(πρωι|μεσημερι|απογευμα|απογευματακι|βραδυ|βραδακι|νυχτα|ξημερωματα|morning|afternoon|evening|night)"
    private val N = Numerals.N

    /** The words in front of an hour that make it one: "στις 7" is no seven of anything. */
    private const val AT = "στισ|στη|στην|κατα τισ|κατα τη|γυρω στισ|γυρω στη|για τισ|για τη|για την|μεχρι τισ|ωσ τισ|απο τισ|at"

    /** The same in English, where they also stand in front of what is no hour: "for two", "by five people". */
    private const val LOOSE = "for|by|around|about|until|till"

    /** What a number is that is no hour: a length of time, a number of people, a part of a date. */
    private const val COUNTED = "(?! ?(?:λεπτ|ωρεσ|ωρων|μερ|ημερ|εβδομαδ|βδομαδ|μην|χρον|ατομ|φορ|τοισ εκατο|%|(?:minutes?|mins?|hours?|hrs?|seconds?|secs?|days?|weeks?|months?|years?|people|persons?|times)(?![\\p{L}])))"

    private val one = Regex(
        "(?iu)$B(?:($AT|$LOOSE) )?(?:(half|(?:a )?quarter|$N)(?: minutes?)? (past|to|after|before) )?" +
            "(?:([0-9]{1,2})(?:[:.]([0-9]{2}))?(?![0-9]|[:./-][0-9])|(" + words.keys.sortedByDescending { it.length }.joinToString("|") + "))(?:(?=$HALVED$E)|$E$COUNTED)" +
            "(?: (η ωρα|o'?clock)$E)?(?: (και|παρα) (μιση|τεταρτο|$N)(?: λεπτα)?$E)?(?: (thirty|fifteen|forty[ -]five)$E)?(?: ?$HALF$E)?(?: $PART$E)?",
    )
    private val noon = Regex("(?iu)$B(?:(at noon|noon|midday|at midday)|(τα μεσανυχτα|at midnight|midnight))$E")

    /** What follows a part of the day in English where it says what something is, and not when: "the evening show". */
    private const val THING = "(?! (?!(?:to|at|and|that|about|for|i|we|the|a|an|my|please|around|by|before|after|on|in|if|when)(?![\\p{L}]))[a-z])"

    /** Not what somebody is wished: "good morning", "καλό βράδυ". */
    private const val WISHED = "(?<!good )(?<!καλο )(?<!καλη )(?<!καλον )"

    /** A part of the day with no hour said, the hour that is taken for it, and the word that it is known by. */
    private val alone = listOf(
        Triple(Regex("(?iu)$B$WISHED(?:το |in the |this )?(?:πρωι$E|morning$E$THING)"), 9, "πρωι"),
        Triple(Regex("(?iu)$B$WISHED(?:το |in the |this )?(?:μεσημερι$E)"), 13, "μεσημερι"),
        Triple(Regex("(?iu)$B$WISHED(?:το |in the |this )?(?:(?:απογευμα|απογευματακι)$E|afternoon$E$THING)"), 17, "απογευμα"),
        Triple(Regex("(?iu)$B$WISHED(?:το |in the |this )?(?:(?:βραδυ|βραδακι|αποψε)$E|(?:evening|tonight)$E$THING)"), 20, "βραδυ"),
        Triple(Regex("(?iu)$B$WISHED(?:τη |at )?(?:νυχτα$E|night$E$THING)"), 22, "νυχτα"),
    )

    /** A part of the day somewhere in a text, with whether an hour that is said beside it is after noon. */
    class Part(val range: IntRange, private val word: String) {
        fun late(hour: Int): Boolean? = late("", word, hour)

        fun midnight(hour: Int): Boolean = hour == 12 && word in nightly
    }

    /** Every part of the day that a text which is [flat] names. */
    fun parts(flat: String): List<Part> = alone.flatMap { (pattern, _, word) -> pattern.findAll(flat).map { Part(it.range, word) } }.sortedBy { it.range.first }

    private fun late(half: String, part: String, hour: Int): Boolean? {
        val letters = flat(half).filter { it.isLetter() }
        if (letters.isNotEmpty()) return letters == "μμ" || letters == "pm"
        return when (part) {
            "" -> null
            "πρωι", "morning", "ξημερωματα" -> false
            // One at night is one in the morning, and eleven at night is not.
            "νυχτα", "night" -> hour in 6..11
            "μεσημερι" -> hour != 11
            // Twelve in the evening is midnight.
            "βραδυ", "βραδακι", "evening" -> hour != 12
            else -> true
        }
    }

    private val nightly = setOf("βραδυ", "βραδακι", "evening", "νυχτα", "night")

    /** How many minutes "half", "a quarter" or a number is, and nothing for what no clock shows. */
    private fun minutes(by: String): Int? = when (by) {
        "μιση", "half" -> 30
        "τεταρτο", "quarter", "a quarter" -> 15
        else -> Numerals.worth(by)
    }?.takeIf { it in 1..59 }

    private fun said(match: MatchResult): Said? {
        val said = match.groupValues
        val at = said[1]
        val before = said[2]
        val sign = said[3]
        val digits = said[4]
        val digital = said[5]
        val word = said[6]
        val clock = said[7]
        val more = said[8]
        val by = said[9]
        val spoken = said[10]
        val half = said[11]
        val part = said[12]
        val hour = digits.toIntOrNull() ?: words[word] ?: return null
        // Minutes are said in one way at a time.
        val ways = listOf(before, digital, by, spoken).count { it.isNotEmpty() } + if (word.endsWith("μιση") && word.length > 4) 1 else 0
        if (ways > 1) return null
        var minute = when {
            before.isNotEmpty() -> (minutes(before) ?: return null).let { if (sign == "to" || sign == "before") -it else it }
            digital.isNotEmpty() -> digital.toInt()
            by.isNotEmpty() -> (minutes(by) ?: return null).let { if (more == "παρα") -it else it }
            spoken.isNotEmpty() -> when (spoken) {
                "thirty" -> 30
                "fifteen" -> 15
                else -> 45
            }
            // "Εφτάμιση" is half past seven in one word.
            word.endsWith("μιση") && word.length > 4 -> 30
            else -> 0
        }
        val marked = clock.isNotEmpty() || half.isNotEmpty() || part.isNotEmpty() || before.isNotEmpty() || spoken.isNotEmpty()
        val means = when {
            at.isNotEmpty() && Regex(AT).matches(at) -> true
            // "For 7" is an hour, and "for two" may be a table.
            at.isNotEmpty() -> digits.isNotEmpty() || marked || by.isNotEmpty()
            // A number alone is a number. With minutes that a clock is read by, it is an hour: "7 και μισή", "8 παρά 10".
            else -> marked || digital.isNotEmpty() || by.isNotEmpty() && minute % 5 == 0
        }
        if (!means) return null
        var h = hour
        if (minute < 0) {
            minute += 60
            h = when (h) {
                0 -> 23
                1 -> 12
                else -> h - 1
            }
        }
        if (minute !in 0..59 || h !in 0..24) return null
        if (h == 24) h = 0
        val after = late(half, part, h)
        // With a half of the day said, an hour beyond twelve is its own: "15:00 μμ" is three in the afternoon.
        if (after != null && (h > 12 || h == 0)) return Said(h, minute, null, true, match.range)
        // A timetable writes a nought in front of seven, and nobody else does.
        return Said(h, minute, after, h > 12 || h == 0 || digits.length == 2 && digits[0] == '0', match.range, midnight = h == 12 && after == false && part in nightly)
    }

    /** Every hour of the day that a text which is [flat] names, in the order in which it names them. */
    fun all(flat: String): List<Said> {
        val found = one.findAll(flat).mapNotNull { said(it) }.toMutableList()
        noon.findAll(flat).forEach { match -> found += if (match.groupValues[1].isNotEmpty()) Said(12, 0, null, true, match.range) else Said(0, 0, null, true, match.range) }
        // What is said in the most words at a place is what is meant there.
        val kept = ArrayList<Said>()
        found.sortedWith(compareBy<Said> { it.range.first }.thenByDescending { it.range.last }).forEach { one ->
            if (kept.none { one.range.first <= it.range.last && it.range.first <= one.range.last }) kept += one
        }
        return kept
    }

    fun find(flat: String): Said? = all(flat).firstOrNull()

    private val both = Regex(
        "(?iu)$B(?:(απο|from|between|στισ|at) (?:τισ |τη |την )?)?([0-9]{1,2})(?:[:.]([0-9]{2}))?(?: ?$HALF)?(?: $PART)?" +
            " ?(-|–|με|εωσ|ωσ|μεχρι|to|until|till|and)(?=[ 0-9]) ?(?:τισ |τη |την |στισ |στη )?([0-9]{1,2})(?:[:.]([0-9]{2}))?(?![0-9]|[:./-][0-9])$E$COUNTED(?: ?$HALF$E)?(?: $PART$E)?",
    )

    /** From when until when, as [first] and [last], and [range] is where a text says so. */
    class Both(val first: Said, val last: Said, val range: IntRange)

    /**
     * From one hour until another, where a text that is [flat] says so: "from ten to twelve", "10 με 12",
     * "17:00-18:30". Only for whoever knows that the text is about a time: these are numbers like any others.
     */
    fun spans(flat: String): List<Both> = both.findAll(flat).mapNotNull { match ->
        val said = match.groupValues
        val led = said[1]
        val word = said[6]
        val h1 = said[2].toInt()
        val m1 = said[3].toIntOrNull() ?: 0
        val h2 = said[7].toInt()
        val m2 = said[8].toIntOrNull() ?: 0
        if (h1 !in 0..24 || h2 !in 0..24 || m1 !in 0..59 || m2 !in 0..59) return@mapNotNull null
        // "Between" goes with "and", and nothing else does.
        if ((word == "and") != (led == "between")) return@mapNotNull null
        if (h1 == h2 && m1 == m2) return@mapNotNull null
        val lateLast = late(said[9], said[10], h2 % 24)
        val lateFirst = late(said[4], said[5], h1 % 24) ?: when {
            lateLast == null || h1 > 12 || h1 == 0 -> null
            // "Ten to twelve at noon" begins before noon, and "five to seven in the evening" after it.
            lateLast -> h2 != 12 && h1 <= h2
            else -> h1 <= h2 || h2 == 12
        }
        fun one(hour: Int, minute: Int, late: Boolean?, digits: String): Said {
            val h = hour % 24
            val sure = h > 12 || h == 0 || digits.length == 2 && digits[0] == '0'
            return Said(h, minute, if (sure) null else late, sure, match.range)
        }
        Both(one(h1, m1, lateFirst, said[2]), one(h2, m2, lateLast, said[7]), match.range)
    }.toList()

    /** A part of the day that a text which is [flat] names without an hour, as the hour that is taken for it. */
    fun part(flat: String): Said? = alone.firstNotNullOfOrNull { (pattern, hour, _) -> pattern.find(flat)?.let { Said(hour, 0, null, true, it.range) } }

    /** The hour of the day that was [said], for whoever knows which half of the day it is in. */
    fun of(said: Said, late: Boolean): LocalTime = LocalTime.of(if (late) (if (said.hour == 12) 12 else said.hour + 12) else (if (said.hour == 12) 0 else said.hour), said.minute)
}

/**
 * The moment that a task names for something to happen: in twenty minutes, at six, tomorrow at nine in the
 * morning, on Friday.
 */
internal object Moments {
    /**
     * [at] is the moment, and [ranges] is where the task, read flat, says so. Whether it named an hour or a
     * length of time is [timed]: a day alone is taken for its morning. And [guessed] is whether somebody who
     * said "at six" could have meant the other six. A moment that the task names with its day can be over:
     * whoever acts on it has to look.
     */
    class Moment(val at: ZonedDateTime, val ranges: List<IntRange>, val timed: Boolean, val guessed: Boolean, val dated: Boolean, val said: Hours.Said? = null, val until: Hours.Said? = null)

    /** How an hour is read that does not say which half of the day it is in. */
    enum class Lean {
        /** The next time that a clock shows it, and on a day that is named, the morning: for what wakes somebody. */
        MORNING,

        /** The next time that a clock shows it, and on a day that is named, the afternoon for one to six: for what people meet at. */
        DAYTIME,
    }

    private const val B = "(?<![\\p{L}\\p{N}_])"
    private val ahead = Regex("(?iu)$B(?:σε|μετα απο|in|after) (?=[\\p{L}\\p{N}])")
    private val fromNow = Regex("(?iu)^ (?:απο τωρα|from now)(?![\\p{L}])")

    /** The hour that a day alone is taken for. */
    private const val MORNING = 9

    /** A length of time from now on, where the task says "in" or "from now" with it: "in ten minutes". Not "for ten minutes". */
    fun span(flat: String): Lengths.Length? = Lengths.all(flat).firstNotNullOfOrNull { length ->
        val before = ahead.findAll(flat).firstOrNull { it.range.last + 1 == length.range.first }
        val after = fromNow.find(flat.substring(length.range.last + 1))
        when {
            before != null -> Lengths.Length(length.seconds, before.range.first..length.range.last)
            after != null -> Lengths.Length(length.seconds, length.range.first..length.range.last + after.range.last + 1)
            else -> null
        }
    }

    /** With [spans], an hour may come with the one that something lasts until: "from ten to twelve". */
    fun find(text: String, now: ZonedDateTime, lean: Lean, spans: Boolean = false): Moment? {
        val moment = found(text, now, lean, spans) ?: return null
        val said = moment.said?.takeIf { spans } ?: return moment
        val both = Hours.spans(flat(text)).firstOrNull { it.range == said.range } ?: return moment
        return Moment(moment.at, moment.ranges, moment.timed, moment.guessed, moment.dated, said, both.last)
    }

    private fun found(text: String, now: ZonedDateTime, lean: Lean, spans: Boolean): Moment? {
        val flat = flat(text)
        span(flat)?.let { length ->
            // Days are counted by the calendar: "in two days" is the day after tomorrow, at the hour that the task names.
            if (length.seconds < DAY) return Moment(now.plusSeconds(length.seconds), listOf(length.range), timed = true, guessed = false, dated = false)
        }
        val today = now.toLocalDate()
        val day = Days.placed(text, today).firstOrNull { it.span.single }
        // Not the numbers of a date: the 14 of 14/2 is no hour.
        fun free(range: IntRange) = day == null || range.last < day.range.first || range.first > day.range.last
        val both = if (spans) Hours.spans(flat).firstOrNull { free(it.range) } else null
        val heard = both?.first ?: Hours.all(flat).firstOrNull { hour -> free(hour.range) }
        // A part of the day beside the hour or the day says which half of the day the hour is in: "αύριο το βράδυ στις 9".
        val beside = heard?.takeIf { it.late == null && !it.sure }?.let { hour ->
            Hours.parts(flat).firstOrNull { part -> touching(flat, part.range, hour.range) || day != null && touching(flat, part.range, day.range) }?.takeIf { it.late(hour.hour) != null }
        }
        val said = if (heard != null && beside != null) Hours.Said(heard.hour, heard.minute, beside.late(heard.hour), heard.sure, heard.range, beside.midnight(heard.hour)) else heard
        val part = if (said == null) Hours.part(flat) else null
        val date = day?.span?.from
        // With the word that leads to a day: "on Friday", "το Σάββατο".
        val ranges = listOfNotNull(day?.range?.let { led(flat, it) }, said?.range, part?.range?.let { led(flat, it) }, beside?.range)
        fun on(date: LocalDate, time: LocalTime): ZonedDateTime = date.atTime(time).atZone(now.zone)
        if (said == null) {
            val hour = part?.hour ?: MORNING
            return when {
                date != null && date.isAfter(today) -> Moment(on(date, LocalTime.of(hour, 0)), ranges, timed = false, guessed = false, dated = true)
                // This evening, while it is not over.
                part != null && (date == null || date == today) -> on(today, LocalTime.of(hour, 0)).takeIf { it.isAfter(now) }?.let { Moment(it, ranges, timed = false, guessed = false, dated = date != null) }
                else -> null
            }
        }
        val known = said.late != null || said.sure
        if (known) {
            val time = if (said.late != null) Hours.of(said, said.late) else LocalTime.of(said.hour, said.minute)
            val at = when {
                // Midnight ends the day that it is said of.
                date != null -> on(if (said.midnight) date.plusDays(1) else date, time)
                else -> on(today, time).let { if (it.isAfter(now)) it else it.plusDays(1) }
            }
            return Moment(at, ranges, timed = true, guessed = false, dated = date != null, said = said)
        }
        val early = Hours.of(said, false)
        val late = Hours.of(said, true)
        if (date != null && date != today) {
            val time = if (lean == Lean.DAYTIME && said.hour in 1..6) late else if (said.hour == 12) late else early
            return Moment(on(date, time), ranges, timed = true, guessed = true, dated = true, said = said)
        }
        // The next time that a clock shows it.
        val next = listOf(on(today, early), on(today, late)).filter { it.isAfter(now) }.minOrNull()
        // Whoever is woken at seven, and says so in the morning, sleeps in between: not this evening, where that is hours away.
        val morning = date == null && lean == Lean.MORNING && next != null && next == on(today, late) && said.hour in 5..11 && Duration.between(now, next) > NAP
        return when {
            morning -> Moment(on(today.plusDays(1), early), ranges, timed = true, guessed = true, dated = date != null, said = said)
            next != null -> Moment(next, ranges, timed = true, guessed = true, dated = date != null, said = said)
            // Today, it says, and both are over: whoever acts on it says so.
            date != null -> Moment(on(today, late), ranges, timed = true, guessed = true, dated = true, said = said)
            else -> Moment(on(today.plusDays(1), if (said.hour == 12) late else early), ranges, timed = true, guessed = true, dated = false, said = said)
        }
    }

    /** Whether two places in a text that is [flat] stand side by side, with nothing between them that is a word. */
    private fun touching(flat: String, one: IntRange, other: IntRange): Boolean {
        val (first, second) = if (one.first <= other.first) one to other else other to one
        return first.last < second.first && flat.substring(first.last + 1, second.first).all { it == ' ' || it == ',' }
    }

    private val leading = Regex("(?iu)(?<![\\p{L}])(?:την|τη|το|τον|στισ|στη|στην|στο|για|απο|on|at|by|for|this|coming|the) $")

    /** [range] of a text that is [flat], with the word in front of it that only leads to it. */
    private fun led(flat: String, range: IntRange): IntRange = leading.find(flat.substring(0, range.first))?.let { it.range.first..range.last } ?: range

    /** Longer than anybody sleeps in the afternoon. */
    private val NAP: Duration = Duration.ofHours(5)

    /** "Today at 18:00", "αύριο, Τετάρτη 30 Δεκεμβρίου, στις 09:00". */
    fun told(at: ZonedDateTime, now: ZonedDateTime, greek: Boolean): String {
        val day = at.toLocalDate()
        val today = now.toLocalDate()
        val time = Days.hour(at.toLocalTime())
        val on = Days.told(day, today, greek)
        return say(greek, "$on at $time", if (at.hour == 1) "$on, στη $time" else "$on, στις $time")
    }

    private const val DAY = 86_400L
}
