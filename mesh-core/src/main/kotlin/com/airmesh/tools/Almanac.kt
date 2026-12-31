package com.airmesh.tools

import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields

/**
 * Counts days. A small model that is asked how many days are left until the 25th of March says a
 * number that looks right.
 */
class Dates(private val clock: () -> Instant = Instant::now, private val zone: () -> ZoneId = ZoneId::systemDefault) : Sense() {
    override val name = "dates"
    override val title = "Dates" to "Ημερομηνίες"
    override val about = "counts the days until or since a date, and says which day of the week a date is. Give the date."
    override val shown = listOf("How many days are left until 25 March?" to "25 March", "Τι μέρα πέφτει η 28η Οκτωβρίου του χρόνου;" to "28 Οκτωβρίου του χρόνου")

    override val hints = beginnings(
        "ποσεσ (?:η)?μερεσ|ποσεσ ε?βδομαδεσ|ποσοι μηνεσ|ποσουσ μηνεσ|ποσα χρονια|ποσο καιρο|ποσοσ καιροσ|τι (?:η)?μερα|ποια (?:η)?μερα|τι ημερομηνια|ποια ημερομηνια|" +
            "ποσων χρονων|ποσο χρονων|ποσεσ μερεσ|σε ποσεσ|how many days|how many weeks|how many months|how many years|how long until|how long till|how long since|how long ago|" +
            "what day|which day|what date|which date|what is the date|what'?s the date|how old|day of the week|days until|days since|days till|days left|days between|days to go",
    )

    /**
     * With a day in it to count from or to, or about today. What day a war ended is in no calendar.
     */
    override fun fits(task: String): Boolean {
        val flat = flat(task)
        if (!hints.containsMatchIn(flat) || general(flat)) return false
        if (now.containsMatchIn(flat) || Feasts.all.any { it.known.containsMatchIn(flat) }) return true
        return Days.all(task, clock().atZone(zone()).toLocalDate(), back.containsMatchIn(flat)).isNotEmpty()
    }

    override val terms get() = listOf(
        now, length, back, Days.vocabulary,
        beginnings(
            "μεχρι|απομεν|μενουν|εμειναν|υπολοιπ|ηλικια|χρον|ημερομηνι|μερ|ημερ|εβδομαδ|βδομαδ|μην|καιρο|θα ειναι|εχουμε|πεφτει|μετα|περασ|καποιοσ|ανθρωπ|" +
                "until|till|between|left|old|age|date|day|week|month|year|time|long|be|fall|falls|after|before|someone|somebody|person",
        ),
    )

    /** With nothing in it but days and what is asked of them. */
    override suspend fun certain(task: String): Boolean = left(task, *Feasts.names).isEmpty()

    private val now = Regex(
        "(?iu)(?<![\\p{L}])(?:σημερα|today|τωρα|now)(?![\\p{L}])|^(?:πεσ μου )?(?:τι|ποια) (?:η)?(?:μερα|ημερομηνια) (?:ειναι|εχουμε)[ ;?.!]*$" +
            "|^what(?:'s| is) the date[ ?.!]*$|^what (?:day|date) is it[ ?.!]*$",
    )

    /** How many days a month has. */
    private val length = beginnings("ποσεσ (?:η)?μερεσ εχει|how many days (?:are (?:there )?in|does|has|in)")

    /** Whoever asks what was looks back, and a date without its year is the last one then. */
    private val back = beginnings("περασ|πριν|απο τοτε|ηταν|γεννηθηκ|γεννημεν|εγινε|εγιναν|since|ago|was|were|born|passed|happened")

    override fun says(answer: String, found: String, task: String): Boolean {
        val count = counted.find(found)?.groupValues?.get(1) ?: return Facts.said(answer, found.substringBefore('('))
        return Facts.said(answer, count)
    }

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val today = clock().atZone(zone()).toLocalDate()
        val past = back.containsMatchIn(flat(input))
        val spans = Days.all(input, today, past)
        fun name(day: LocalDate) = Days.day(day, greek, null)
        return when {
            spans.size == 1 && length.containsMatchIn(flat(input)) && spans[0].let { it.from.dayOfMonth == 1 && it.to == it.from.withDayOfMonth(it.from.lengthOfMonth()) } -> {
                val month = java.time.YearMonth.from(spans[0].from)
                say(greek, "${Days.month(month, false)} has ${month.lengthOfMonth()} days.", "${Days.month(month, true)}: ο μήνας έχει ${month.lengthOfMonth()} μέρες.")
            }
            spans.size >= 2 -> {
                val (from, to) = listOf(spans[0].from, spans[1].from).sorted()
                val days = ChronoUnit.DAYS.between(from, to)
                say(greek, "From ${name(from)} to ${name(to)} is ", "Από ${name(from)} έως ${name(to)} είναι ") + Days.count(days, greek) + broken(from, to, greek) + "."
            }
            spans.size == 1 && spans[0].from != today -> {
                val day = spans[0].from
                val days = ChronoUnit.DAYS.between(today, day)
                val from = minOf(today, day)
                val to = maxOf(today, day)
                name(day) + ": " + (
                    if (days > 0) say(greek, "in ${Days.count(days, false)} from today", "σε ${Days.count(days, true)} από σήμερα")
                    else say(greek, "${Days.count(-days, false)} ago", "πριν από ${Days.count(-days, true)}")
                    ) + broken(from, to, greek) + "."
            }
            else -> say(
                greek,
                "Today is ${name(today)}, day ${today.dayOfYear} of the year, week ${today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}.",
                "Σήμερα είναι ${name(today)}, η μέρα ${today.dayOfYear} του χρόνου, εβδομάδα ${today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}.",
            )
        }
    }

    /** The same stretch in what people count in: weeks for what is short, years and months for what is long. */
    private fun broken(from: LocalDate, to: LocalDate, greek: Boolean): String {
        val days = ChronoUnit.DAYS.between(from, to)
        val parts = when {
            days < 14 -> return ""
            days < 70 -> listOf(
                (days / 7).let { "$it " + say(greek, if (it == 1L) "week" else "weeks", if (it == 1L) "εβδομάδα" else "εβδομάδες") },
                (days % 7).takeIf { it > 0 }?.let { Days.count(it, greek) },
            )
            else -> Period.between(from, to).let { period ->
                listOf(
                    period.years.takeIf { it > 0 }?.let { "$it " + say(greek, if (it == 1) "year" else "years", if (it == 1) "χρόνος" else "χρόνια") },
                    period.months.takeIf { it > 0 }?.let { "$it " + say(greek, if (it == 1) "month" else "months", if (it == 1) "μήνας" else "μήνες") },
                    period.days.takeIf { it > 0 }?.let { Days.count(it.toLong(), greek) },
                )
            }
        }.filterNotNull()
        if (parts.isEmpty()) return ""
        val and = say(greek, " and ", " και ")
        return " (" + (if (parts.size == 1) parts[0] else parts.dropLast(1).joinToString(", ") + and + parts.last()) + ")"
    }

    private companion object {
        /** The number of days in what this tool writes. */
        val counted = Regex("(?:: (?:σε |πριν από |in )?|είναι |is )([0-9]+) (?:μέρ|day)")
    }
}

/** The days on which Greece does not work, and Easter, which is on another day every year. */
class Holidays(private val clock: () -> Instant = Instant::now, private val zone: () -> ZoneId = ZoneId::systemDefault) : Sense() {
    override val name = "holidays"
    override val title = "Holidays and Easter" to "Αργίες και Πάσχα"
    override val about = "the public holidays of Greece, and when Easter and the other feasts are. Give the feast, the month or the year."
    override val shown = listOf("When is Easter next year?" to "Easter next year", "Είναι αργία την Καθαρά Δευτέρα;" to "Καθαρά Δευτέρα")

    override val hints = beginnings("αργι(?:α|εσ|ων)|γιορτεσ|τριημερο|holiday|bank holiday|day off|days off|long weekend")

    /** A feast that is asked about: when it is, whether it is a holiday. Not every word about Easter. */
    override fun fits(task: String): Boolean = flat(task).let { flat ->
        !general(flat) && (hints.containsMatchIn(flat) || asks.containsMatchIn(flat) && Feasts.all.any { it.known.containsMatchIn(flat) }) &&
            // The holidays of Greece, which are the only ones it knows: whether tomorrow is one in Germany it cannot say.
            (mine(flat) || loose(task, *Feasts.names))
    }

    override val terms get() = listOf(
        asks, Days.vocabulary,
        beginnings(
            "ελλαδ|ελληνικ|επισημ|εθνικ|ορθοδοξ|επομεν|ερχομεν|ποιεσ|υπαρχ|δουλευ|εργασιμ|κλειστ|σχολει|τραπεζ|μαγαζι|καταστημα|γιορτ|ημερ|μερα|" +
                "greece|greek|official|public|national|orthodox|next|upcoming|coming|work|working|closed|open|schools?|banks?|shops?|day|days|date",
        ),
    )

    override suspend fun certain(task: String): Boolean = left(task, *Feasts.names).isEmpty()

    override val daily get() = true

    private val asks = Regex(
        "(?iu)(?<![\\p{L}])(?:ποτε|ποια (?:η)?μερα|τι (?:η)?μερα|ποια ημερομηνια|ποσεσ (?:η)?μερεσ|σε ποσεσ|ποσο απεχει|πεφτει|πεφτουν|τι γιορταζ|φετοσ|εφετοσ|του χρονου|περσι|" +
            "when(?![\\p{L}])|what day|which day|what date|how many days|how long until|how long till|falls?(?![\\p{L}])|fall on|what do we celebrate|what is celebrated|this year|next year|last year)" +
            "|(?<![0-9])(?:19|20)[0-9]{2}(?![0-9])",
    )

    override fun says(answer: String, found: String, task: String): Boolean = Facts.said(answer, found.lineSequence().first())

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val today = clock().atZone(zone()).toLocalDate()
        val flat = flat(input)
        fun name(feast: Feasts.Feast) = if (greek) feast.greek else feast.english
        fun from(day: LocalDate): String = ChronoUnit.DAYS.between(today, day).let { days ->
            when {
                days == 0L -> say(greek, "today", "σήμερα")
                days > 0 -> say(greek, "in ${Days.count(days, false)}", "σε ${Days.count(days, true)}")
                else -> say(greek, "${Days.count(-days, false)} ago", "πριν από ${Days.count(-days, true)}")
            }
        }
        fun off(feast: Feasts.Feast, year: Int): String = when {
            !feast.holiday -> say(greek, "no public holiday", "δεν είναι επίσημη αργία")
            Feasts.partly(feast) -> say(greek, "a holiday for the state, banks and schools", "αργία για δημόσιο, τράπεζες και σχολεία")
            Feasts.moved(feast, year) -> say(
                greek, "a public holiday, which is moved by the minister in such a year", "αργία, που τέτοια χρονιά μεταφέρεται με υπουργική απόφαση",
            )
            else -> say(greek, "a public holiday", "αργία")
        }

        // The feasts that the task names, each by its longest name: Easter Monday is not Easter.
        val named = Feasts.all.mapNotNull { feast -> feast.known.find(flat)?.let { it.range to feast } }
            .sortedWith(compareBy<Pair<IntRange, Feasts.Feast>> { it.first.first }.thenByDescending { it.first.last })
            .fold(ArrayList<Pair<IntRange, Feasts.Feast>>()) { kept, one ->
                if (kept.none { one.first.first <= it.first.last && it.first.first <= one.first.last }) kept += one
                kept
            }.map { it.second }
        if (named.isNotEmpty()) {
            val wanted = Days.year(input, today)
            return named.take(3).joinToString("\n") { feast ->
                val day = wanted?.let { feast.day(it) } ?: feast.day(today.year).let { if (it.isBefore(today)) feast.day(today.year + 1) else it }
                val line = "${name(feast)}: ${Days.day(day, greek, null)}, ${from(day)}, ${off(feast, day.year)}."
                // Whoever asks for Easter plans around it.
                if (feast.english != "Easter Sunday") line else {
                    val around = Feasts.all.filter { it.english in setOf("Clean Monday", "Good Friday", "Easter Monday", "Whit Monday") }
                        .joinToString(", ") { "${name(it)} ${Days.day(it.day(day.year), greek, day).substringAfter(' ')}" }
                    line + "\n" + say(greek, "Around it: ", "Γύρω του: ") + around + "."
                }
            }
        }

        val span = Days.find(input, today)
        if (span != null && span.single) {
            val day = span.from
            val feast = Feasts.holidays(day.year).firstOrNull { it.first == day }?.second
            val next = (Feasts.holidays(day.year) + Feasts.holidays(day.year + 1)).first { it.first.isAfter(day) }
            val head = Days.day(day, greek, null) + ": " + (
                if (feast != null) "${off(feast, day.year)}, ${name(feast)}" else say(greek, "no public holiday", "δεν είναι αργία")
                ) + "."
            return head + " " + say(greek, "The next one after it: ", "Η επόμενη μετά: ") + "${name(next.second)}, ${Days.day(next.first, greek, day)}."
        }
        val (from, to) = if (span != null) span.from to span.to else today to today.plusYears(1)
        val all = (from.year..to.year).flatMap { Feasts.holidays(it) }.filter { !it.first.isBefore(from) && !it.first.isAfter(to) }
        // Without a stretch of time, the next few are what is asked for.
        val listed = if (span == null) all.take(4) else all
        val month = YearMonth.from(from)
        // A year or a month is called by its name, and then no line says the year again.
        val whole = when {
            span == null -> null
            from.dayOfYear == 1 && to == from.withDayOfYear(from.lengthOfYear()) -> "${from.year}"
            from == month.atDay(1) && to == month.atEndOfMonth() -> Days.month(month, greek)
            else -> null
        }
        val head = when {
            span == null -> say(greek, "The next public holidays of Greece", "Οι επόμενες αργίες στην Ελλάδα")
            whole != null -> say(greek, "Public holidays of Greece, $whole", "Αργίες στην Ελλάδα, $whole")
            else -> say(
                greek,
                "Public holidays of Greece from ${Days.day(from, false, null)} to ${Days.day(to, false, null)}",
                "Αργίες στην Ελλάδα από ${Days.day(from, true, null)} έως ${Days.day(to, true, null)}",
            )
        }
        if (listed.isEmpty()) return "$head: " + say(greek, "none.", "καμία.")
        return "$head:\n" + listed.joinToString("\n") { (day, feast) ->
            "- ${Days.day(day, greek, from.takeIf { whole != null })}: ${name(feast)}" + (if (Feasts.partly(feast)) " (${off(feast, day.year)})" else "") +
                (if (Feasts.moved(feast, day.year)) " (${say(greek, "moved by the minister in such a year", "τέτοια χρονιά μεταφέρεται με υπουργική απόφαση")})" else "")
        }
    }
}
