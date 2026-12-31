package com.airmesh.tools

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * The feasts of a Greek year. Most of them hang on Easter, which the Orthodox church computes with the
 * calendar of Julius Caesar: thirteen days behind the one on the wall, in this century and the last.
 */
internal object Feasts {
    /** Easter Sunday of the Orthodox church in [year]. */
    fun easter(year: Int): LocalDate {
        val d = (19 * (year % 19) + 15) % 30
        val e = (2 * (year % 4) + 4 * (year % 7) - d + 34) % 7
        val month = (d + e + 114) / 31
        val day = (d + e + 114) % 31 + 1
        return LocalDate.of(year, month, day).plusDays(julianBehind(year))
    }

    /** How many days the old calendar is behind in the spring of [year]. */
    private fun julianBehind(year: Int): Long = (year / 100 - year / 400 - 2).toLong()

    /** Easter Sunday of the western churches in [year]. */
    fun westernEaster(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
        val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
        val m = (a + 11 * h + 22 * l) / 451
        return LocalDate.of(year, (h + l - 7 * m + 114) / 31, (h + l - 7 * m + 114) % 31 + 1)
    }

    /**
     * A day that people call by a name. [known] finds the name in a text that is flat, [day] says when
     * it is in a year, and [holiday] whether Greece has the day off.
     */
    class Feast(val english: String, val greek: String, known: String, val holiday: Boolean, val day: (Int) -> LocalDate) {
        val known: Regex = beginnings(known)
    }

    private fun fixed(month: Int, day: Int): (Int) -> LocalDate = { LocalDate.of(it, month, day) }
    private fun fromEaster(days: Long): (Int) -> LocalDate = { easter(it).plusDays(days) }

    /** In the order of the year. Names that are part of another name come after it. */
    val all: List<Feast> = listOf(
        Feast("New Year's Eve", "Παραμονή Πρωτοχρονιάς", "παραμονη (?:τησ )?πρωτοχρονιασ|new year'?s? eve", false, fixed(12, 31)),
        Feast("New Year's Day", "Πρωτοχρονιά", "πρωτοχρονια|new year'?s? day|new year", true, fixed(1, 1)),
        Feast("Epiphany", "Θεοφάνια", "θεοφανει|θεοφανι|των φωτων|τα φωτα(?![\\p{L}])|epiphany", true, fixed(1, 6)),
        Feast("Valentine's Day", "Αγίου Βαλεντίνου", "αγιου βαλεντινου|βαλεντιν|valentine", false, fixed(2, 14)),
        Feast("Tsiknopempti", "Τσικνοπέμπτη", "τσικνοπεμπτη|tsiknopempti", false, fromEaster(-59)),
        Feast("Clean Monday", "Καθαρά Δευτέρα", "καθαρα δευτερα|καθαρη δευτερα|καθαρασ δευτερασ|clean monday|ash monday", true, fromEaster(-48)),
        Feast("25 March, the Annunciation and Independence Day", "25η Μαρτίου", "25ησ? μαρτιου|ευαγγελισμ|εθνικη εορτη τησ 25|annunciation|greek independence", true, fixed(3, 25)),
        Feast("Good Friday", "Μεγάλη Παρασκευή", "μεγαλη παρασκευη|μεγαλησ παρασκευησ|good friday", true, fromEaster(-2)),
        Feast("Holy Saturday", "Μεγάλο Σάββατο", "μεγαλο σαββατο|μεγαλου σαββατου|holy saturday", false, fromEaster(-1)),
        Feast("Easter Monday", "Δευτέρα του Πάσχα", "δευτερα του πασχα|δευτερασ του πασχα|easter monday", true, fromEaster(1)),
        Feast("Western Easter", "Πάσχα των Καθολικών", "καθολικ\\p{L}* πασχα|πασχα των καθολικων|western easter|catholic easter", false, ::westernEaster),
        Feast("Easter Sunday", "Κυριακή του Πάσχα", "κυριακη του πασχα|πασχα|λαμπρη(?![\\p{L}])|orthodox easter|greek easter|easter", true, ::easter),
        Feast("1 May, Labour Day", "Πρωτομαγιά", "πρωτομαγια|εργατικη πρωτομαγια|may day|labou?r day", true, fixed(5, 1)),
        Feast("Pentecost", "Πεντηκοστή", "πεντηκοστη|pentecost sunday|whit sunday|pentecost", false, fromEaster(49)),
        Feast("Whit Monday", "Αγίου Πνεύματος", "αγιου πνευματοσ|whit monday|pentecost monday", true, fromEaster(50)),
        Feast("15 August, the Dormition", "Δεκαπενταύγουστος", "δεκαπενταυγουστ|15ησ? αυγουστου|κοιμηση τησ θεοτοκου|τησ παναγιασ|dormition|assumption", true, fixed(8, 15)),
        Feast("28 October, Ohi Day", "28η Οκτωβρίου", "28ησ? οκτωβριου|επετειο\\p{L}* του οχι|ohi day|oxi day", true, fixed(10, 28)),
        Feast("17 November, the Polytechnic", "Επέτειος του Πολυτεχνείου", "επετειο\\p{L}* του πολυτεχνειου|17ησ? νοεμβρη|17ησ? νοεμβριου", false, fixed(11, 17)),
        Feast("Christmas Eve", "Παραμονή Χριστουγέννων", "παραμονη (?:των )?χριστουγεννων|christmas eve", false, fixed(12, 24)),
        Feast("the second day of Christmas", "Δεύτερη μέρα των Χριστουγέννων", "δευτερη (?:η)?μερα των χριστουγεννων|συναξη τησ θεοτοκου|boxing day", true, fixed(12, 26)),
        Feast("Christmas Day", "Χριστούγεννα", "χριστουγενν|christmas day|christmas|xmas", true, fixed(12, 25)),
    )

    /** How every one of them is found in a text that is flat. */
    val names: Array<Regex> by lazy { all.map { it.known }.toTypedArray() }

    /** The days of [year] on which Greece does not work, in the order of the year. */
    fun holidays(year: Int): List<Pair<LocalDate, Feast>> = all.filter { it.holiday }.map { it.day(year) to it }.sortedBy { it.first }

    /** Whit Monday is a day off for the state, the banks and the schools, and for others where it was agreed. */
    fun partly(feast: Feast): Boolean = feast.english == "Whit Monday"

    /** The first of May is moved by the minister when it falls into the Holy Week, on Easter or on a Sunday. */
    fun moved(feast: Feast, year: Int): Boolean {
        if (!feast.english.startsWith("1 May")) return false
        val day = feast.day(year)
        val easter = easter(year)
        return day.dayOfWeek == DayOfWeek.SUNDAY || (!day.isBefore(easter.minusDays(6)) && !day.isAfter(easter.plusDays(1)))
    }
}

/**
 * The days that people name when they ask for something: tomorrow, on Friday, the 5th of January, at
 * Easter. In Greek and in English, in a text that is read [flat].
 */
internal object Days {
    /** From one day to another, both of them in it. */
    data class Span(val from: LocalDate, val to: LocalDate) {
        val single: Boolean get() = from == to
        val days: Long get() = ChronoUnit.DAYS.between(from, to) + 1
    }

    private val weekdays = listOf("Δευτέρα", "Τρίτη", "Τετάρτη", "Πέμπτη", "Παρασκευή", "Σάββατο", "Κυριακή")
    private val weekdaysEnglish = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    private val months = listOf(
        "Ιανουαρίου", "Φεβρουαρίου", "Μαρτίου", "Απριλίου", "Μαΐου", "Ιουνίου", "Ιουλίου", "Αυγούστου", "Σεπτεμβρίου", "Οκτωβρίου", "Νοεμβρίου", "Δεκεμβρίου",
    )
    private val monthsAlone = listOf(
        "Ιανουάριος", "Φεβρουάριος", "Μάρτιος", "Απρίλιος", "Μάιος", "Ιούνιος", "Ιούλιος", "Αύγουστος", "Σεπτέμβριος", "Οκτώβριος", "Νοέμβριος", "Δεκέμβριος",
    )
    private val monthsEnglish = listOf(
        "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December",
    )

    fun weekday(date: LocalDate, greek: Boolean): String = (if (greek) weekdays else weekdaysEnglish)[date.dayOfWeek.value - 1]

    /** The name of a month by itself: "Μάρτιος 2027". */
    fun month(month: YearMonth, greek: Boolean): String = (if (greek) monthsAlone else monthsEnglish)[month.monthValue - 1] + " ${month.year}"

    /** A day as it is said: "Πέμπτη 31 Δεκεμβρίου", with its year where that is not the one of [today]. */
    fun day(date: LocalDate, greek: Boolean, today: LocalDate? = null): String =
        "${weekday(date, greek)} ${date.dayOfMonth} ${(if (greek) months else monthsEnglish)[date.monthValue - 1]}" +
            if (today?.year == date.year) "" else " ${date.year}"

    /** The same with the word for it in front, where there is one: "αύριο, Πέμπτη 31 Δεκεμβρίου". */
    fun told(date: LocalDate, today: LocalDate, greek: Boolean): String {
        val word = when (ChronoUnit.DAYS.between(today, date)) {
            0L -> say(greek, "today", "σήμερα")
            1L -> say(greek, "tomorrow", "αύριο")
            2L -> say(greek, "the day after tomorrow", "μεθαύριο")
            -1L -> say(greek, "yesterday", "χθες")
            -2L -> say(greek, "the day before yesterday", "προχθές")
            else -> return day(date, greek, today)
        }
        return "$word, ${day(date, greek, today)}"
    }

    /** A day in few signs, for a line of a list: "31/12", and "σήμερα" for today. */
    fun brief(date: LocalDate, today: LocalDate, greek: Boolean): String = when (ChronoUnit.DAYS.between(today, date)) {
        0L -> say(greek, "today", "σήμερα")
        1L -> say(greek, "tomorrow", "αύριο")
        -1L -> say(greek, "yesterday", "χθες")
        else -> "${date.dayOfMonth}/${date.monthValue}" + if (today.year == date.year) "" else "/${date.year}"
    }

    fun hour(time: LocalTime): String = time.hour.toString().padStart(2, '0') + ":" + time.minute.toString().padStart(2, '0')

    /** "3 days", "1 day", "3 μέρες", "1 μέρα". */
    fun count(days: Long, greek: Boolean): String = "$days " + if (greek) (if (days == 1L) "μέρα" else "μέρες") else (if (days == 1L) "day" else "days")

    // Reading ------------------------------------------------------------------------------

    private const val B = "(?<![\\p{L}\\p{N}_])"
    private const val E = "(?![\\p{L}\\p{N}_])"

    private val numbers = mapOf(
        "μια" to 1, "ενα" to 1, "ενασ" to 1, "ενοσ" to 1, "μιασ" to 1, "δυο" to 2, "τρεισ" to 3, "τρια" to 3, "τεσσερισ" to 4, "τεσσερα" to 4, "πεντε" to 5,
        "εξι" to 6, "επτα" to 7, "εφτα" to 7, "οκτω" to 8, "οχτω" to 8, "εννεα" to 9, "εννια" to 9, "δεκα" to 10, "δεκαπεντε" to 15, "εικοσι" to 20, "τριαντα" to 30,
        "τριων" to 3, "τεσσαρων" to 4,
        "one" to 1, "a" to 1, "an" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "fifteen" to 15, "twenty" to 20, "thirty" to 30,
    )
    private val N = "([0-9]{1,4}|" + numbers.keys.sortedByDescending { it.length }.joinToString("|") + ")"

    private fun number(written: String): Int? = written.toIntOrNull() ?: numbers[written]

    /** The months as they are written in Greek, in every case and in the words of the village, and in English. */
    private val monthNames = listOf(
        "ιανουαριο[συ]?|γεναρη[σ]?|ιαν|january|jan",
        "φεβρουαριο[συ]?|φλεβαρη[σ]?|φεβ|february|feb",
        "μαρτιο[συ]?|μαρτη[σ]?|μαρ|march|mar",
        "απριλιο[συ]?|απριλη[σ]?|απρ|april|apr",
        "μαιο[συ]?|μαη[σ]?|may",
        "ιουνιο[συ]?|ιουνη[σ]?|ιουν|june|jun",
        "ιουλιο[συ]?|ιουλη[σ]?|ιουλ|july|jul",
        "αυγουστο[συ]?|αυγ|august|aug",
        "σεπτεμβριο[συ]?|σεπτεμβρη[σ]?|σεπ|september|sept|sep",
        "οκτωβριο[συ]?|οκτωβρη[σ]?|οκτ|october|oct",
        "νοεμβριο[συ]?|νοεμβρη[σ]?|νοε|november|nov",
        "δεκεμβριο[συ]?|δεκεμβρη[σ]?|δεκ|december|dec",
    )
    private val MONTH = "(" + monthNames.joinToString("|") + ")"
    private val monthKnown = monthNames.map { Regex("(?iu)^(?:$it)$") }

    private fun monthOf(written: String): Int? = monthKnown.indexOfFirst { it.matches(written) }.takeIf { it >= 0 }?.plus(1)

    /** The months that are no other word as well: nobody means the fifth month with "may I". */
    private val monthAlone = Regex(
        "(?iu)$B(?:(?:in|of|this|next|last|during) (january|february|march|april|may|june|july|august|september|october|november|december)" +
            "|(ιανουαριο[συ]?|γεναρη[σ]?|φεβρουαριο[συ]?|φλεβαρη[σ]?|μαρτιο[συ]?|μαρτη[σ]?|απριλιο[συ]?|απριλη[σ]?|μαιο[συ]?|μαη[σ]?|ιουνιο[συ]?|ιουνη[σ]?" +
            "|ιουλιο[συ]?|ιουλη[σ]?|αυγουστο[συ]?|σεπτεμβριο[συ]?|σεπτεμβρη[σ]?|οκτωβριο[συ]?|οκτωβρη[σ]?|νοεμβριο[συ]?|νοεμβρη[σ]?|δεκεμβριο[συ]?|δεκεμβρη[σ]?))$E" +
            "(?: (?:του )?((?:19|20)[0-9]{2}))?",
    )

    // Without the short forms of English: the sun sets, and somebody sat down.
    private val weekdayNames = listOf(
        "δευτερα[σ]?|monday", "τριτη[σ]?|tuesday", "τεταρτη[σ]?|wednesday", "πεμπτη[σ]?|thursday", "παρασκευη[σ]?|friday", "σαββατο[υ]?|saturday", "κυριακη[σ]?|sunday",
    )
    private val weekdayKnown = weekdayNames.map { Regex("(?iu)^(?:$it)$") }
    private const val NEXT = "επομενη[σν]?|επομενο[υ]?|αλλη[σν]?|αλλο[υ]?|ερχομενη[σν]?|ερχομενο[υ]?|next"
    private const val LAST = "περασμενη[σν]?|περασμενο[υ]?|προηγουμενη[σν]?|προηγουμενο[υ]?|last"
    private val isNext = Regex("(?iu)$NEXT")

    /** "The other Friday" is the one of next week, whatever today is. */
    private val isOther = Regex("(?iu)αλλη[σν]?|αλλο[υ]?")
    private val weekday = Regex("(?iu)$B(?:($NEXT|$LAST) )?(" + weekdayNames.joinToString("|") + ")$E")

    private val iso = Regex("$B((?:19|20)[0-9]{2})-([0-9]{1,2})-([0-9]{1,2})$E")

    /** 5/1 and 5/1/2027. With points or dashes only with its year: 2.5 is a number. */
    private val numeric = Regex("(?<![0-9/.,-])([0-9]{1,2})(?:/([0-9]{1,2})(?:/((?:19|20)?[0-9]{2}))?|([.-])([0-9]{1,2})\\4((?:19|20)[0-9]{2}))(?![0-9/])")

    private val dayMonth = Regex("(?iu)$B([0-9]{1,2}|πρωτη|πρωτησ)(?:η|ησ|st|nd|rd|th)?\\.? (?:of |του )?$MONTH\\.?$E(?:,? (?:του )?((?:19|20)[0-9]{2}))?")
    private val monthDay = Regex(
        "(?iu)$B(january|jan|february|feb|march|mar|april|apr|may|june|jun|july|jul|august|aug|september|sept|sep|october|oct|november|nov|december|dec)\\.? " +
            "(?:the )?([0-9]{1,2})(?:st|nd|rd|th)?$E(?:,? ((?:19|20)[0-9]{2}))?",
    )

    private val relative = listOf(
        Regex("(?iu)${B}(?:μεθαυριο|the day after tomorrow|day after tomorrow)$E") to 2L,
        Regex("(?iu)${B}(?:προχθεσ|προχτεσ|the day before yesterday|day before yesterday)$E") to -2L,
        Regex("(?iu)${B}(?:αυριο|tomorrow)$E") to 1L,
        Regex("(?iu)${B}(?:χθεσ|χτεσ|εχθεσ|εχτεσ|ψεσ|yesterday)$E") to -1L,
        Regex("(?iu)${B}(?:σημερα|αποψε|σημερινη[σ]?|today|tonight)$E") to 0L,
    )

    private const val DAYS = "μερα|μερεσ|ημερα|ημερεσ|ημερων|μερων|day|days"
    private const val WEEKS = "εβδομαδα|εβδομαδεσ|εβδομαδων|βδομαδα|βδομαδεσ|week|weeks"
    private const val MONTHS = "μηνα|μηνεσ|μηνων|month|months"
    private const val YEARS = "χρονο|χρονια|χρονων|ετοσ|ετη|ετων|year|years"
    private val isDays = Regex(DAYS)
    private val isWeeks = Regex(WEEKS)
    private val isMonths = Regex(MONTHS)
    private val ahead = Regex("(?iu)$B(?:σε|μετα απο|in|after) $N ($DAYS|$WEEKS|$MONTHS|$YEARS)$E(?! ago)")
    private val ago = Regex("(?iu)$B(?:(?:πριν|εδω και)(?: απο)? $N ($DAYS|$WEEKS|$MONTHS|$YEARS)|$N ($DAYS|$WEEKS|$MONTHS|$YEARS) ago)$E")

    /**
     * The days up to today, counted back from it: "the last three weeks", "των τελευταίων 3ων εβδομάδων", "the past
     * month". Greek puts an ending on a number that stands in front of a noun. Not "last week", which is the one
     * from Monday to Sunday that is over: that is said with another word in Greek, and without "the" in English.
     */
    private val lately = Regex(
        "(?iu)$B(?:(τελευται[\\p{L}]*|past)|(περασμεν[\\p{L}]*|προηγουμεν[\\p{L}]*|last|previous)) " +
            "(?:(?:([0-9]{1,3})(?:ων|ου|ησ|η|οσ|ο|εσ|α)?|(" + numbers.keys.sortedByDescending { it.length }.joinToString("|") + ")|(few|couple of|λιγεσ|λιγουσ|λιγα|λιγων|μερικεσ|μερικουσ|μερικα)) )?" +
            // Not the last week of August, which is a week of that month.
            "($DAYS|$WEEKS|$MONTHS|$YEARS)$E(?! (?:του|τησ|των|of)$E)",
    )
    private val one = Regex("μερα|ημερα|ε?βδομαδα|μηνα|χρονο|ετοσ|day|week|month|year")

    /** How many of them "the last few" are, where nobody says. */
    private const val FEW_DAYS = 7
    private const val FEW = 3

    private val week = Regex("(?iu)$B(?:(αυτη[ν]? τη[ν]? |this |)($NEXT|$LAST|) ?(?:ε?βδομαδα[σ]?|week))$E")
    private val weekend = Regex("(?iu)$B(?:($NEXT|$LAST) )?(?:σαββατοκυριακο[υ]?|weekend)$E")
    private val monthWord = Regex("(?iu)$B(?:(αυτο[ν]? το[ν]? |this |)($NEXT|$LAST|) ?(?:μηνα|month))$E")
    private val yearWord = Regex("(?iu)$B(?:(φετοσ|εφετοσ|this year)|(του χρονου|next year)|(περ[υσ]σι|περυσι|περσι|last year)|(?:το |του |in |of )?((?:19|20)[0-9]{2}))$E")

    private class Found(val at: Int, val end: Int, val span: Span, val weekday: Boolean)

    /**
     * Every day and every stretch of days that [text] names, in the order in which it names them.
     * What it does not say the year of is the next one from [today] on, or the last one before it
     * for whoever asks about what is [past]: what was on Friday is not what will be.
     */
    fun all(text: String, today: LocalDate, past: Boolean = false): List<Span> = found(text, today, past).let { (kept, wanted) ->
        // A year alone is the stretch that a text is about when it names nothing shorter.
        if (kept.isEmpty() && wanted != null) listOf(Span(LocalDate.of(wanted, 1, 1), LocalDate.of(wanted, 12, 31))) else kept.map { it.span }
    }

    /** A day or a stretch of days, and where the text, read flat, names it. */
    class Placed(val span: Span, val range: IntRange)

    /** The same as [all], each with its place in the text: for whoever wants to know what else the text says. */
    fun placed(text: String, today: LocalDate, past: Boolean = false): List<Placed> = found(text, today, past).first.map { Placed(it.span, it.at until it.end) }

    /** What [text] names, and the year that it says somewhere. */
    private fun found(text: String, today: LocalDate, past: Boolean): Pair<List<Found>, Int?> {
        val flat = flat(text)
        val found = ArrayList<Found>()
        fun add(match: MatchResult, from: LocalDate?, to: LocalDate? = from, weekday: Boolean = false) {
            if (from != null && to != null) found += Found(match.range.first, match.range.last + 1, Span(from, to), weekday)
        }
        fun date(year: Int, month: Int, day: Int): LocalDate? = try {
            LocalDate.of(year, month, day)
        } catch (e: DateTimeException) {
            null
        }

        /** The day of a month whose year nobody said. */
        fun coming(month: Int, day: Int): LocalDate? {
            val here = date(today.year, month, day)
            return when {
                past -> if (here != null && !here.isAfter(today)) here else date(today.year - 1, month, day)
                else -> if (here != null && !here.isBefore(today)) here else date(today.year + 1, month, day) ?: here
            }
        }
        fun whole(year: String): Int = year.toInt().let { if (it < 100) 2000 + it else it }

        // The year that a text says somewhere counts for the feast that it names somewhere else.
        var wanted: Int? = null
        for (match in yearWord.findAll(flat)) {
            wanted = when {
                match.groupValues[1].isNotEmpty() -> today.year
                match.groupValues[2].isNotEmpty() -> today.year + 1
                match.groupValues[3].isNotEmpty() -> today.year - 1
                else -> match.groupValues[4].toInt()
            }
            break
        }

        iso.findAll(flat).forEach { add(it, date(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt())) }
        numeric.findAll(flat).forEach { match ->
            val day = match.groupValues[1].toInt()
            val month = (match.groupValues[2].ifEmpty { match.groupValues[5] }).toInt()
            val said = match.groupValues[3].ifEmpty { match.groupValues[6] }
            add(match, if (said.isEmpty()) coming(month, day) else date(whole(said), month, day))
        }
        dayMonth.findAll(flat).forEach { match ->
            val day = match.groupValues[1].toIntOrNull() ?: 1
            val month = monthOf(match.groupValues[2]) ?: return@forEach
            val said = match.groupValues[3]
            add(match, if (said.isNotEmpty()) date(said.toInt(), month, day) else wanted?.let { date(it, month, day) } ?: coming(month, day))
        }
        monthDay.findAll(flat).forEach { match ->
            val month = monthOf(match.groupValues[1]) ?: return@forEach
            val day = match.groupValues[2].toInt()
            val said = match.groupValues[3]
            add(match, if (said.isNotEmpty()) date(said.toInt(), month, day) else wanted?.let { date(it, month, day) } ?: coming(month, day))
        }
        relative.forEach { (pattern, days) -> pattern.findAll(flat).forEach { add(it, today.plusDays(days)) } }
        fun moved(count: Int, unit: String, forward: Boolean): LocalDate {
            val by = if (forward) count.toLong() else -count.toLong()
            return when {
                isDays.matches(unit) -> today.plusDays(by)
                isWeeks.matches(unit) -> today.plusWeeks(by)
                isMonths.matches(unit) -> today.plusMonths(by)
                else -> today.plusYears(by)
            }
        }
        ahead.findAll(flat).forEach { match -> number(match.groupValues[1])?.let { add(match, moved(it, match.groupValues[2], true)) } }
        ago.findAll(flat).forEach { match ->
            val count = number(match.groupValues[1].ifEmpty { match.groupValues[3] }) ?: return@forEach
            add(match, moved(count, match.groupValues[2].ifEmpty { match.groupValues[4] }, false))
        }
        lately.findAll(flat).forEach { match ->
            val unit = match.groupValues[6]
            val said = match.groupValues[3].toIntOrNull() ?: number(match.groupValues[4])
            val few = match.groupValues[5]
            val count = when {
                said != null -> said
                few.startsWith("couple") -> 2
                few.isNotEmpty() -> if (isDays.matches(unit)) FEW_DAYS else FEW
                // One of them, counted back from today. With the word for the one that is over it is that one, see below.
                // And "the last day" is the one that something ends with.
                one.matches(unit) -> if (match.groupValues[1].isNotEmpty() && !isDays.matches(unit)) 1 else return@forEach
                else -> if (isDays.matches(unit)) FEW_DAYS else FEW
            }
            if (count < 1) return@forEach
            add(match, moved(count, unit, false), today)
        }
        Feasts.all.forEach { feast ->
            feast.known.findAll(flat).forEach { match ->
                val day = wanted?.let { feast.day(it) } ?: feast.day(today.year).let { here ->
                    when {
                        past -> if (!here.isAfter(today)) here else feast.day(today.year - 1)
                        else -> if (!here.isBefore(today)) here else feast.day(today.year + 1)
                    }
                }
                add(match, day)
            }
        }
        val monday = today.minusDays(today.dayOfWeek.value - 1L)
        weekday.findAll(flat).forEach { match ->
            val index = weekdayKnown.indexOfFirst { it.matches(match.groupValues[2]) }
            val which = match.groupValues[1]
            val inThisWeek = monday.plusDays(index.toLong())
            val day = when {
                isOther.matches(which) -> inThisWeek.plusWeeks(1)
                // The next one is the first that has not begun.
                isNext.matches(which) -> if (inThisWeek.isAfter(today)) inThisWeek else inThisWeek.plusWeeks(1)
                which.isNotEmpty() -> if (inThisWeek.isBefore(today)) inThisWeek else inThisWeek.minusWeeks(1)
                past -> if (inThisWeek.isAfter(today)) inThisWeek.minusWeeks(1) else inThisWeek
                else -> if (inThisWeek.isBefore(today)) inThisWeek.plusWeeks(1) else inThisWeek
            }
            add(match, day, weekday = true)
        }
        fun shift(which: String): Long = when {
            which.isEmpty() -> 0
            isNext.matches(which) -> 1
            else -> -1
        }
        week.findAll(flat).forEach { match ->
            // "A week" alone is a length of time and no time.
            if (match.groupValues[1].isEmpty() && match.groupValues[2].isEmpty()) return@forEach
            val from = monday.plusWeeks(shift(match.groupValues[2]))
            add(match, from, from.plusDays(6))
        }
        weekend.findAll(flat).forEach { match ->
            val saturday = monday.plusDays(5).plusWeeks(shift(match.groupValues[1]))
            val from = if (match.groupValues[1].isEmpty() && past && saturday.isAfter(today)) saturday.minusWeeks(1) else saturday
            add(match, from, from.plusDays(1))
        }
        monthWord.findAll(flat).forEach { match ->
            if (match.groupValues[1].isEmpty() && match.groupValues[2].isEmpty()) return@forEach
            val month = YearMonth.from(today).plusMonths(shift(match.groupValues[2]))
            add(match, month.atDay(1), month.atEndOfMonth())
        }
        monthAlone.findAll(flat).forEach { match ->
            val month = monthOf(match.groupValues[1].ifEmpty { match.groupValues[2] }) ?: return@forEach
            val said = match.groupValues[3].toIntOrNull() ?: wanted
            val here = YearMonth.of(said ?: today.year, month)
            val meant = when {
                said != null -> here
                past -> if (here.isAfter(YearMonth.from(today))) here.minusYears(1) else here
                else -> if (here.isBefore(YearMonth.from(today))) here.plusYears(1) else here
            }
            add(match, meant.atDay(1), meant.atEndOfMonth())
        }

        // What is said in the most words at a place is what is meant there: "the 5th of March" and not "March".
        val kept = ArrayList<Found>()
        found.sortedWith(compareBy<Found> { it.at }.thenByDescending { it.end - it.at }).forEach { one ->
            if (kept.none { one.at < it.end && it.at < one.end }) kept += one
        }
        // "On Friday the 9th of January" is one day, and the number says which.
        kept.removeAll { one -> one.weekday && kept.any { !it.weekday && it.span.single && it.at - one.end in 0..2 } }
        return kept to wanted
    }

    /**
     * The words that days and times are named with, in a text that is read flat: for whoever wants to know what
     * else a task says.
     */
    val vocabulary: Regex = beginnings(
        "σημερ|αυρι|μεθαυρι|χθεσ|χτεσ|προχθεσ|προχτεσ|αποψε|δευτερα|τριτη|τεταρτη|πεμπτη|παρασκευη|σαββατ|κυριακ|" +
            "ιανουαρι|γεναρη|φεβρουαρι|φλεβαρη|μαρτι|μαρτη|απριλι|απριλη|ιουνι|ιουνη|ιουλι|ιουλη|αυγουστ|σεπτεμβρι|σεπτεμβρη|οκτωβρι|οκτωβρη|νοεμβρι|νοεμβρη|δεκεμβρι|δεκεμβρη|" +
            "εβδομαδ|βδομαδ|σαββατοκυριακ|επομεν|προηγουμεν|ερχομεν|φετοσ|εφετοσ|περσι|περυσι|" +
            "today|tomorrow|yesterday|tonight|monday|tuesday|wednesday|thursday|friday|saturday|sunday|" +
            "january|february|march|april|june|july|august|september|october|november|december|weekend|" +
            "[0-9]+(?:[:./-][0-9]+)*(?:ων|ου|ησ|η|οσ|ο|st|nd|rd|th)?(?![\\p{L}])",
        words = "μαιοσ|μαιο|μαιου|μαη|μαησ|μηνα|μηνεσ|μηνων|μηνασ|χρονο|χρονου|χρονια|χρονων|ετοσ|ετη|αλλη|αλλο|αλλησ|αυτη|αυτο|αυτην|πρωι|μεσημερι|απογευμα|βραδυ|νυχτα|πρωινα|μεσημερια|απογευματα|βραδια|νυχτεσ|" +
            "μερα|μερεσ|ημερα|ημερεσ|ωρα|ωρεσ|πμ|μμ|π\\.μ\\.?|μ\\.μ\\.?|may|week|weeks|month|months|year|years|next|last|this|coming|morning|noon|afternoon|evening|night|mornings|afternoons|evenings|nights|day|days|hour|hours|am|pm|a\\.m\\.?|p\\.m\\.?",
    )

    /** The first of [all], or nothing. */
    fun find(text: String, today: LocalDate, past: Boolean = false): Span? = all(text, today, past).firstOrNull()

    /** A time of the day, in a text that is read flat: at five, in the evening. */
    private val timely = Regex(
        "(?<![\\p{L}\\p{N}])(?:πρωι|μεσημερι|απογευμα|βραδυ|νυχτα|ωρα|ωρεσ|πμ|μμ|π\\.μ\\.?|μ\\.μ\\.?|morning|noon|afternoon|evening|night|hours?|am|pm|a\\.m\\.?|p\\.m\\.?|" +
            "[0-9]{1,2}(?:[:.][0-9]{2})?)(?![\\p{L}\\p{N}])",
    )

    /** Whether [text] names a day, or several, or asks which. A time of the day does not: that is one of whatever day was spoken of. */
    fun names(text: String): Boolean = find(text, LocalDate.ofEpochDay(0)) != null || vocabulary.containsMatchIn(timely.replace(flat(text), " "))

    /**
     * A day that is named with a word, which means the same wherever it stands in a sentence. A day of the week
     * with the small word that makes a day of it: "την Τρίτη" is one, and "η τρίτη" is the third of something.
     */
    val said: Regex = Regex(
        "(?<![\\p{L}\\p{N}])(?:σημερα|αυριο|μεθαυριο|χθεσ|χτεσ|προχθεσ|προχτεσ|αποψε|today|tomorrow|tonight|yesterday|" +
            "(?:αυτη την|αυτη τη|αυτο το|την|τη|το) (?:δευτερα|τριτη|τεταρτη|πεμπτη|παρασκευη|σαββατο|κυριακη|σαββατοκυριακο)(?! φορα)|" +
            "(?:(?:on the|on|this|next) )?(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)|(?:(?:at the|on the|this|the|next) )?weekend)(?![\\p{L}\\p{N}])",
    )

    /** The year that [text] is about, where it says one. */
    fun year(text: String, today: LocalDate): Int? = yearWord.find(flat(text))?.let { match ->
        when {
            match.groupValues[1].isNotEmpty() -> today.year
            match.groupValues[2].isNotEmpty() -> today.year + 1
            match.groupValues[3].isNotEmpty() -> today.year - 1
            else -> match.groupValues[4].toInt()
        }
    }

    /** A part of the day, as hours from and to. */
    class Hours(val from: Int, val to: Int, val english: String, val greek: String)

    private val hours = listOf(
        Regex("(?iu)${B}(?:πρωι|πρωινο|morning)") to Hours(5, 12, "in the morning", "το πρωί"),
        Regex("(?iu)${B}(?:μεσημερι|noon|midday|lunch)") to Hours(12, 16, "at midday", "το μεσημέρι"),
        Regex("(?iu)${B}(?:απογευμα|afternoon)") to Hours(15, 20, "in the afternoon", "το απόγευμα"),
        Regex("(?iu)${B}(?:βραδυ|βραδι|αποψε|evening|tonight|night)") to Hours(19, 24, "in the evening", "το βράδυ"),
    )

    /** The part of the day that [text] names, or nothing. Whoever names two of them is told of the whole day. */
    fun hours(text: String): Hours? = flat(text).let { flat -> hours.filter { it.first.containsMatchIn(flat) }.singleOrNull()?.second }
}
