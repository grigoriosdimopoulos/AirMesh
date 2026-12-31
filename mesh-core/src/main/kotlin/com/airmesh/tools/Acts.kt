package com.airmesh.tools

import com.airmesh.agents.Offer
import com.airmesh.agents.Prepared
import com.airmesh.agents.Preparing
import java.time.Instant
import java.time.ZoneId

/** What a task says besides its order and besides when: the words that are its own. */
internal object Said {
    private const val GONE = '\u0001'
    private val gone = Regex("[\\s,]*$GONE[\\s$GONE]*")
    private val gaps = Regex("\\s{2,}")
    private val beforeSign = Regex("\\s+(?=[,.;:!?·])")

    /** How somebody ends who asks nicely. */
    private val thanks = Regex("(?iu)[\\s,]*(?:σε παρακαλώ|σε παρακαλω|παρακαλώ|παρακαλω|ευχαριστώ|ευχαριστω|please|thanks|thank you)[\\s.!]*$")

    /** What ties the words of somebody to the order that they are said with: "remind me *that*…", "tell her *to*…". */
    private val tie = Regex("(?iu)^(?:ότι|οτι|πως|για|σχετικά με|σχετικα με|to|that|about|of|for)(?![\\p{L}\\p{N}_])[\\s:,]*")

    /** [read] without what stands in those [ranges] of it, read flat. */
    fun without(read: Flat, ranges: List<IntRange>): String {
        val merged = ArrayList<IntRange>()
        ranges.filter { !it.isEmpty() }.sortedBy { it.first }.forEach { range ->
            val last = merged.lastOrNull()
            if (last != null && range.first <= last.last + 1) merged[merged.size - 1] = last.first..maxOf(last.last, range.last) else merged += range
        }
        return read.without(merged, GONE).replace(gone, " ").replace(beforeSign, "").replace(gaps, " ").trim().trim(',', ';', ':', '·', '-', '–').trim()
    }

    /** [text] as somebody writes who begins with it: without the word that tied it to an order, and with a capital. */
    fun sentence(text: String, untied: Boolean = true): String {
        val bare = text.replace(thanks, "").trim().trim('"', '«', '»', '“', '”').trim().let { if (untied) it.replace(tie, "") else it }.trim().trim(',', ';', ':', '·', '-', '–').trim()
        // One full stop at the end is how the task ended, and not how what it says does.
        val ended = if (bare.count { it == '.' } == 1) bare.removeSuffix(".") else bare
        return ended.replaceFirstChar { it.titlecase() }
    }

    /** Where the word ends that begins at or before [index] of a text that is [flat]. */
    fun wordEnd(flat: String, index: Int): Int {
        var end = index
        while (end < flat.length && (flat[end].isLetterOrDigit() || flat[end] == '_')) end++
        return end
    }

    fun quoted(text: String, greek: Boolean): String = if (greek) "«$text»" else "\"$text\""

    /** The full stop after [text], unless what it quotes at its end has ended the sentence already. */
    fun stop(text: String): String = if (text.trimEnd('"', '»', '”').lastOrNull()?.let { it in ".!;?…" } == true) "" else "."

    /** What is done now is not done later: a light that goes on at eight is nothing that a phone does by itself. */
    fun later(flat: String): Boolean = Orders.start(flat) > 0 || Moments.span(flat) != null

    fun onlyNow(greek: Boolean): String = say(greek, "I can do that now, and not at a later time.", "Αυτό το κάνω μόνο τώρα, όχι για αργότερα.")

    /** What the owner of the phone is told about something that waits for a tap of theirs. */
    fun button(greek: Boolean): String = say(greek, "Tap the button below", "Πάτησε το κουμπί από κάτω")
}

/**
 * Tells the owner of the phone something again when the time has come: in twenty minutes, tomorrow at nine.
 * The phone shows it then, whether the app is open or not.
 */
class Remind(
    private val reminders: Reminders,
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense() {
    override val name = "remind"

    /** What it says is what it did, or what it wants to be told. No model says that again in words of its own. */
    override fun stands(found: String): Boolean = true
    override val title = "Reminders" to "Υπενθύμιση"
    override val about = "reminds the owner of this phone of something at a time, shows the reminders that are set, or cancels one. Give what and when."
    override val shown = listOf("What reminders do I have?" to "reminders", "Θύμισέ μου σε 20 λεπτά να βγάλω το φαγητό." to "σε 20 λεπτά: να βγάλω το φαγητό")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings("υπενθυμισ|reminder")
    override val terms get() = listOf(Days.vocabulary, more)
    private val more = beginnings("ολεσ|βαλει|βαλμεν|ενεργ|εκκρεμ|επομεν|ποιεσ|ποσεσ|προγραμματισμεν|δειξε|all|set|active|pending|next|upcoming|list|scheduled|coming")

    override fun does(task: String): Boolean = Orders.given(flat(task), Orders.Kind.REMIND) != null

    /** What is to come is said as it is, line by line. */
    override fun says(answer: String, found: String, task: String): Boolean = !found.contains("\n- ") && Facts.said(answer, found)

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val read = Flat(input)
        val zone = zone()
        val now = clock().atZone(zone)
        val today = now.toLocalDate()
        val coming = reminders.all().filter { it.at.isAfter(now.toInstant()) }.sortedBy { it.at }
        fun moment(at: Instant) = at.atZone(zone).let { "${Days.brief(it.toLocalDate(), today, greek)} ${Days.hour(it.toLocalTime())}" }
        fun again(every: Int) = when (every) {
            0 -> ""
            1 -> say(greek, ", every day", ", κάθε μέρα")
            7 -> say(greek, ", every week", ", κάθε εβδομάδα")
            else -> say(greek, ", every $every days", ", κάθε $every μέρες")
        }
        fun lines(some: List<Reminder>) = some.joinToString("\n") { "- ${moment(it.at)}${again(it.every)}: ${it.text}" }
        fun listed(): String = when {
            coming.isEmpty() -> say(greek, "No reminder is set.", "Δεν υπάρχει καμία υπενθύμιση.")
            else -> say(greek, "Your reminders (${coming.size}):", "Οι υπενθυμίσεις σου (${coming.size}):") + "\n" + lines(coming.take(MOST_SHOWN))
        }
        // Whoever asks is told. Only whoever says so in so many words has something set, or taken away.
        val order = Orders.given(read.flat, Orders.Kind.REMIND) ?: return listed()
        val ordered = read.flat.substring(order.words.first, Said.wordEnd(read.flat, order.words.last + 1))

        if (dropping.containsMatchIn(ordered)) {
            if (coming.isEmpty()) return say(greek, "There is no reminder to cancel.", "Δεν υπάρχει καμία υπενθύμιση για να ακυρώσω.")
            val rest = read.text.substring(read.place(Said.wordEnd(read.flat, order.words.last + 1)))
            val wanted = Gist.stems(rest)
            // "The one of eight", as well.
            val hour = Hours.find(flat(rest)) ?: ofHour.find(flat(rest))?.let { Hours.Said(it.groupValues[1].toInt() % 24, it.groupValues[2].toIntOrNull() ?: 0, null, false, it.range) }
            val all = every.containsMatchIn(read.flat)
            val meant = when {
                all -> coming
                hour != null -> coming.filter { it.at.atZone(zone).let { at -> at.minute == hour.minute && at.hour % 12 == hour.hour % 12 } }
                wanted.isEmpty() -> coming.takeIf { it.size == 1 }.orEmpty()
                else -> coming.filter { Gist.shared(wanted, it.text) >= minOf(2, wanted.size) }
            }
            if (meant.isEmpty()) {
                return (if (wanted.isEmpty() && hour == null) say(greek, "Which one shall I cancel?", "Ποια να ακυρώσω;") else say(greek, "I found no reminder like that.", "Δεν βρήκα τέτοια υπενθύμιση.")) +
                    "\n" + lines(coming.take(MOST_SHOWN))
            }
            // "The reminder" is one. Where several are like it, none of them is taken away on a guess.
            if (meant.size > 1 && !all && !several.containsMatchIn(ordered)) {
                return say(greek, "${meant.size} reminders are like that. Which one shall I cancel? Say its hour as well.", "${meant.size} υπενθυμίσεις ταιριάζουν. Ποια να ακυρώσω; Πες μου και την ώρα της.") +
                    "\n" + lines(meant.take(MOST_SHOWN))
            }
            reminders.remove(meant.map { it.id })
            return if (meant.size == 1) {
                say(greek, "Cancelled the reminder: ", "Ακύρωσα την υπενθύμιση: ") + Said.quoted(meant[0].text, greek) + " (${moment(meant[0].at)}${again(meant[0].every)})."
            } else {
                say(greek, "Cancelled ${meant.size} reminders:", "Ακύρωσα ${meant.size} υπενθυμίσεις:") + "\n" + lines(meant)
            }
        }

        // Every day and every week come again by themselves. What comes again otherwise comes once, and that is said.
        val daily = everyDay.find(read.flat)
        val weekly = if (daily == null) everyWeek.find(read.flat) else null
        val other = if (daily == null && weekly == null) otherwise.find(read.flat) ?: repeating.find(read.flat)?.let { null to it } else null
        val every = if (daily != null) 1 else if (weekly != null) 7 else 0
        val once = Moments.find(input, now, Moments.Lean.DAYTIME)
            ?: return say(greek, "When shall I remind you? Say for example \"in 20 minutes\" or \"tomorrow at 9\".", "Πότε να σου το θυμίσω; Πες για παράδειγμα «σε 20 λεπτά» ή «αύριο στις 9».")
        // "Every day at eight" is eight as it is written, and not the next time that a clock shows eight.
        val said = once.said
        val moment = if (daily != null && once.guessed && !once.dated && said != null) {
            val time = Hours.of(said, said.hour in 1..6 || said.hour == 12)
            val at = now.toLocalDate().atTime(time).atZone(zone).let { if (it.isAfter(now)) it else it.plusDays(1) }
            Moments.Moment(at, once.ranges, timed = true, guessed = true, dated = false, said = said)
        } else {
            once
        }
        val told = Moments.told(moment.at, now, greek)
        if (!moment.at.isAfter(now)) return say(greek, "That time is over: $told. Nothing was set.", "Αυτή η ώρα έχει περάσει: $told. Δεν έβαλα τίποτα.")
        if (moment.at.isAfter(now.plusYears(FARTHEST))) return say(greek, "That is too far ahead for a reminder.", "Αυτό είναι πολύ μακριά για υπενθύμιση.")
        val gone = listOf(order.words) + moment.ranges + listOfNotNull(daily?.range, weekly?.range, (other as? MatchResult)?.range)
        val what = clipped(Said.sentence(Said.without(read, gone)).ifEmpty { say(greek, "Reminder", "Υπενθύμιση") }, LONGEST)
        val at = moment.at.toInstant()
        if (coming.any { it.at == at && it.every == every && flat(it.text) == flat(what) }) {
            return say(greek, "That reminder is set already: $told, ", "Αυτή η υπενθύμιση υπάρχει ήδη: $told, ") + Said.quoted(what, greek) + "."
        }
        if (coming.size >= MOST_KEPT) {
            return say(greek, "There are $MOST_KEPT reminders already. Have some cancelled first.", "Υπάρχουν ήδη $MOST_KEPT υπενθυμίσεις. Πες μου πρώτα να ακυρώσω μερικές.")
        }
        reminders.add(what, at, every)
        val hour = Days.hour(moment.at.toLocalTime())
        val other12 = Days.hour(moment.at.toLocalTime().plusHours(12))
        val day = moment.at.toLocalDate()
        val set = when (every) {
            1 -> say(greek, "I will remind you every day at $hour: ", "Θα σου το θυμίζω κάθε μέρα στις $hour: ") + Said.quoted(what, greek) + ". " +
                say(greek, "The first time ${Days.told(day, today, false)}.", "Πρώτη φορά ${Days.told(day, today, true)}.")
            7 -> say(greek, "I will remind you every ${Days.weekday(day, false)} at $hour: ", "Θα σου το θυμίζω κάθε ${Days.weekday(day, true)} στις $hour: ") + Said.quoted(what, greek) + ". " +
                say(greek, "The first time ${Days.told(day, today, false)}.", "Πρώτη φορά ${Days.told(day, today, true)}.")
            else -> say(greek, "I will remind you $told: ", "Θα σου το θυμίσω $told: ") + Said.quoted(what, greek) + "."
        }
        return listOfNotNull(
            set,
            say(greek, "You named no hour, so it is set for $hour.", "Δεν είπες ώρα, οπότε την έβαλα για τις $hour.").takeIf { !moment.timed },
            say(
                greek,
                "If you meant $other12, cancel this one and say the hour with \"in the morning\" or \"in the evening\".",
                "Αν εννοούσες $other12, ακύρωσέ την και πες μου την ώρα με «το πρωί» ή «το βράδυ».",
            ).takeIf { moment.guessed },
            say(
                greek,
                "It will come once: I set reminders that repeat every day or every week only.",
                "Θα έρθει μία φορά: υπενθυμίσεις που επαναλαμβάνονται βάζω μόνο για κάθε μέρα ή κάθε εβδομάδα.",
            ).takeIf { other != null },
            say(
                greek,
                "Mind that the notifications of AirMesh are switched off on this phone, so it will not show. Switch them on in the settings of the phone.",
                "Πρόσεξε: οι ειδοποιήσεις του AirMesh είναι κλειστές στο κινητό, οπότε δεν θα φανεί. Άνοιξέ τες από τις ρυθμίσεις του κινητού.",
            ).takeIf { !reminders.shows() },
            say(greek, "The phone may show it a few minutes late.", "Το κινητό μπορεί να τη δείξει με λίγα λεπτά καθυστέρηση.").takeIf { reminders.shows() && !reminders.punctual() },
        ).joinToString(" ")
    }

    private companion object {
        const val LONGEST = 200
        const val MOST_KEPT = 50
        const val MOST_SHOWN = 20
        const val FARTHEST = 2L
        private const val E = "(?![\\p{L}\\p{N}_])"
        val dropping = beginnings("ακυρωσ|σβησ|διεγραψ|διαγραψ|βγαλ|αφαιρεσ|καταργησ|cancel|delete|remove|clear|drop")
        val every = wholeWords("ολεσ|ολα|all|every|everything")
        val several = Regex("(?iu)(?:υπενθυμισεισ|reminders)$")
        val ofHour = Regex("(?iu)(?<![\\p{L}\\p{N}])(?:των|τησ) ([0-9]{1,2})(?:[:.]([0-5][0-9]))?(?![\\p{L}\\p{N}]| ευρω| λεπτ)")
        val everyDay = Regex("(?iu)(?<![\\p{L}])(?:καθε (?:μερα|ημερα|πρωι|μεσημερι|απογευμα|βραδυ|νυχτα)|καθημερινα|every ?day|every (?:morning|afternoon|evening|night)|each day|daily)$E")
        val everyWeek = Regex(
            "(?iu)(?<![\\p{L}])(?:καθε (?:εβδομαδα|βδομαδα|δευτερα|τριτη|τεταρτη|πεμπτη|παρασκευη|σαββατο|κυριακη)|εβδομαδιαια|" +
                "every (?:week|monday|tuesday|wednesday|thursday|friday|saturday|sunday)|each week|weekly)$E",
        )
        val repeating = beginnings("καθε (?!φορα)|καθημεριν|every (?!time)|each (?:day|week|month)|daily|weekly|monthly")

        /** What comes again in a way that is not kept, and can be left out of what the reminder says. */
        val otherwise = Regex("(?iu)(?<![\\p{L}])(?:καθε (?:μηνα|χρονο|ωρα|τριμηνο|εξαμηνο)|μηνιαια|ετησια|every (?:month|year|hour|quarter)|each (?:month|year)|monthly|yearly|annually|hourly)$E")
    }
}

/** The light on the back of the phone. */
class Torch(private val lamp: Lamp, private val open: () -> Boolean = { true }) : Sense() {
    override val name = "torch"
    override fun stands(found: String): Boolean = true
    override val title = "Flashlight" to "Φακός"
    override val about = "switches the flashlight of this phone on or off, and says whether it is on. Give on or off."
    override val shown = listOf("Is the flashlight on?" to "flashlight", "Άναψε τον φακό." to "άναψε")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = wholeWords("φακο|φακοσ|φακου|flash ?light|torch")
    override val terms get() = listOf(beginnings("αναμμεν|ανοιχτ|ανοικτ|σβηστ|κλειστ|αναβ|αναψ|κινητο|τηλεφωνο|on|off|lit|turned|switched|phone"))

    override fun does(task: String): Boolean = Orders.given(flat(task), Orders.Kind.LAMP) != null

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val flat = flat(input)
        val lit = lamp.lit() ?: return say(greek, "This phone has no flashlight.", "Το κινητό δεν έχει φακό.")
        val order = Orders.given(flat, Orders.Kind.LAMP)
            ?: return if (lit) say(greek, "The flashlight is on.", "Ο φακός είναι αναμμένος.") else say(greek, "The flashlight is off.", "Ο φακός είναι σβηστός.")
        if (Said.later(flat) || Hours.find(flat) != null) return Said.onlyNow(greek)
        val on = !off.containsMatchIn(flat.substring(order.words.first, order.words.last + 1))
        if (on == lit) {
            return if (on) say(greek, "The flashlight is on already.", "Ο φακός είναι ήδη αναμμένος.") else say(greek, "The flashlight is off already.", "Ο φακός είναι ήδη σβηστός.")
        }
        if (!lamp.light(on)) {
            return say(greek, "The phone did not let me switch the flashlight. The camera may be using it.", "Το κινητό δεν με άφησε να αλλάξω τον φακό. Ίσως τον χρησιμοποιεί η κάμερα.")
        }
        return if (on) say(greek, "The flashlight is on.", "Άναψα τον φακό.") else say(greek, "The flashlight is off.", "Έσβησα τον φακό.")
    }

    private companion object {
        val off = Regex("(?iu)σβησ|κλεισ|απενεργοπ|(?<![\\p{L}])off(?![\\p{L}])|disable")
    }
}

/** How loud the phone is, and the keys of whatever plays music on it. */
class Volume(private val speaker: Speaker, private val open: () -> Boolean = { true }) : Sense() {
    override val name = "sound"
    override fun stands(found: String): Boolean = true
    override val title = "Volume and music" to "Ένταση και μουσική"
    override val about = "makes this phone louder or quieter, pauses the music or skips a song, and says how loud the phone is. Give what to do."
    override val shown = listOf("How loud is my phone?" to "volume", "Χαμήλωσε τη μουσική." to "χαμήλωσε")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings("ενταση|ποσο δυνατα|volume|how loud")
    override val terms get() = listOf(
        beginnings(
            "ηχο|ηχου|μουσικ|κουδουνισμ|ξυπνητηρι|πολυμεσ|κλησ|δυνατ|χαμηλ|σιγασ|αθορυβ|παιζει|κινητο|τηλεφωνο|" +
                "loud|quiet|music|media|ring|alarm|level|current|high|low|sound|muted|playing|phone|set",
        ),
    )

    override fun does(task: String): Boolean = Orders.given(flat(task), Orders.Kind.SOUND) != null

    private fun named(stream: Speaker.Stream, greek: Boolean): String = when (stream) {
        Speaker.Stream.MEDIA -> say(greek, "music and media", "μουσική και πολυμέσα")
        Speaker.Stream.RING -> say(greek, "ringtone", "κουδούνισμα")
        Speaker.Stream.ALARM -> say(greek, "alarm clock", "ξυπνητήρι")
    }

    private fun levels(greek: Boolean): String {
        val known = Speaker.Stream.entries.mapNotNull { stream -> speaker.level(stream)?.let { "${named(stream, greek)} $it%" } }
        if (known.isEmpty()) return say(greek, "The phone does not say how loud it is.", "Το κινητό δεν λέει πόση είναι η ένταση.")
        return say(greek, "Volume: ", "Ένταση: ") + known.joinToString(", ") + "." +
            if (speaker.playing()) say(greek, " Something is playing.", " Κάτι παίζει αυτή τη στιγμή.") else ""
    }

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val flat = flat(input)
        Orders.given(flat, Orders.Kind.SOUND) ?: return levels(greek)
        if (Said.later(flat)) return Said.onlyNow(greek)
        val loudness = up.containsMatchIn(flat) || down.containsMatchIn(flat) || level(flat) != null || mute.containsMatchIn(flat)
        // The keys of whatever plays. Whether anything listens to them, the phone does not say, so nothing is promised.
        val key = when {
            loudness -> null
            previous.containsMatchIn(flat) -> Speaker.Key.PREVIOUS
            next.containsMatchIn(flat) -> Speaker.Key.NEXT
            pause.containsMatchIn(flat) -> Speaker.Key.PAUSE
            play.containsMatchIn(flat) -> Speaker.Key.PLAY
            else -> null
        }
        if (key != null) {
            speaker.press(key)
            val heard = say(greek, " if an app that plays music is open.", " αν είναι ανοιχτή κάποια εφαρμογή που παίζει μουσική.")
            return when (key) {
                Speaker.Key.PAUSE -> say(greek, "I pressed pause.", "Πάτησα παύση.")
                Speaker.Key.PLAY -> say(greek, "I pressed play. It starts", "Πάτησα αναπαραγωγή. Θα ξεκινήσει") + heard
                Speaker.Key.NEXT -> say(greek, "I pressed next. It skips", "Πάτησα «επόμενο». Θα αλλάξει") + heard
                Speaker.Key.PREVIOUS -> say(greek, "I pressed previous. It goes back", "Πάτησα «προηγούμενο». Θα γυρίσει πίσω") + heard
            }
        }
        val stream = when {
            ring.containsMatchIn(flat) -> Speaker.Stream.RING
            alarm.containsMatchIn(flat) -> Speaker.Stream.ALARM
            else -> Speaker.Stream.MEDIA
        }
        val now = speaker.level(stream) ?: return say(greek, "The phone does not say how loud it is.", "Το κινητό δεν λέει πόση είναι η ένταση.")
        val step = when {
            little.containsMatchIn(flat) -> SMALL
            much.containsMatchIn(flat) -> LARGE
            else -> STEP
        }
        val wanted = when {
            unmute.containsMatchIn(flat) -> if (now == 0) UNMUTED else now
            mute.containsMatchIn(flat) -> 0
            else -> level(flat) ?: when {
                up.containsMatchIn(flat) -> minOf(100, now + step)
                down.containsMatchIn(flat) -> maxOf(0, now - step)
                else -> return levels(greek)
            }
        }
        val after = speaker.set(stream, wanted) ?: return say(
            greek,
            "The phone did not let me change the volume. It may be set not to disturb.",
            "Το κινητό δεν με άφησε να αλλάξω την ένταση. Ίσως είναι σε λειτουργία «Μην ενοχλείτε».",
        )
        val what = named(stream, greek)
        return when {
            after == 0 -> say(greek, "The volume ($what) is off now.", "Έκλεισα τον ήχο ($what).")
            after == now -> say(greek, "The volume ($what) stays at $after%.", "Η ένταση ($what) μένει στο $after%.")
            else -> say(greek, "The volume ($what) is at $after% now, from $now%.", "Η ένταση ($what) είναι τώρα στο $after%, από $now%.")
        }
    }

    private companion object {
        const val STEP = 15
        const val SMALL = 8
        const val LARGE = 30
        const val UNMUTED = 40
        const val E = "(?![\\p{L}\\p{N}_])"
        val up = Regex("(?iu)(?<![\\p{L}])(?:δυναμωσ|ανεβασ|αυξησ|louder|raise|increase|(?:turn|crank)(?: [a-z ]+?)? up$E|volume up$E)")
        val down = Regex("(?iu)(?<![\\p{L}])(?:χαμηλωσ|κατεβασ|μειωσ|quieter|lower|decrease|reduce|(?:turn|crank)(?: [a-z ]+?)? down$E|volume down$E)")
        val mute = Regex(
            "(?iu)(?<![\\p{L}])(?:σιγαση|αθορυβο|mute|silence|turn off (?:the |my )?(?:sound|volume)|(?:κλεισε(?:ισ)?|κοψε(?:ισ)?|σβησε(?:ισ)?)(?: μου)? (?:τον |την |τη )?(?:ηχο|ενταση))$E",
        )
        val unmute = wholeWords("unmute")
        val little = beginnings("λιγο|λιγακι|ελαχιστα|a bit|a little|slightly")
        val much = beginnings("πολυ|αρκετα|a lot|much|way")
        val ring = beginnings("κουδουνισμ|κλησεων|κλησησ|ringtone|ringer|ringing|ring(?![\\p{L}])")
        val alarm = beginnings("ξυπνητηρι|alarm")
        val next = beginnings("επομενο|αλλαξε|παρακαμψε|προσπερασε|next|skip")
        val previous = beginnings("προηγουμενο|previous")
        val pause = beginnings("παυση|σταματα|σταματησ|παυσε|παγωσε|pause|stop|(?:κλεισε(?:ισ)?|κοψε(?:ισ)?) (?:τη[ν]? )?μουσικη|turn off (?:the |my )?music")
        val play = beginnings("συνεχισε|ξαναπαιξε|παιξε|ξεκινα|resume|continue|play|βαλε(?:ισ)?(?: μου)? (?:τη[ν]? |λιγη |καμια )?μουσικη")

        private val percent = Regex("(?iu)(?<![\\p{L}\\p{N}.,])([0-9]{1,3}) ?(?:%|τοισ εκατο|percent)")
        private val placed = Regex("(?iu)(?<![\\p{L}])(?:στο|στα|σε|to|at) ([0-9]{1,3})(?![0-9.,:%])")
        private val half = Regex("(?iu)(?<![\\p{L}])(?:στο μισο|στη μεση|half|halfway)$E")
        private val full = Regex("(?iu)(?<![\\p{L}])(?:στο μεγιστο|μεγιστη|τερμα|φουλ|στο τερμα|full|max|maximum|all the way up)$E")
        private val least = Regex("(?iu)(?<![\\p{L}])(?:στο ελαχιστο|ελαχιστη|minimum|lowest)$E")

        /** How loud a task that is read flat wants it, in hundredths. "To 5" is half of ten. */
        fun level(flat: String): Int? {
            percent.find(flat)?.let { return it.groupValues[1].toInt().takeIf { said -> said <= 100 } }
            placed.find(flat)?.let { match -> return match.groupValues[1].toInt().let { said -> if (said <= 10) said * 10 else said }.takeIf { it <= 100 } }
            return when {
                half.containsMatchIn(flat) -> 50
                full.containsMatchIn(flat) -> 100
                least.containsMatchIn(flat) -> 10
                else -> null
            }
        }
    }
}

/**
 * Gets an alarm or a timer ready in the clock of the phone. The clock is another app, and it is opened by
 * the owner of the phone with a tap: an app that is not on the screen opens nothing.
 */
class Timer(
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense(), Preparing {
    override val name = "timer"
    override fun stands(found: String): Boolean = true
    override val title = "Alarm and timer" to "Ξυπνητήρι και χρονόμετρο"
    override val about = "gets an alarm or a timer ready in the clock of this phone. Give the time, or how long."
    override val shown = listOf("Set an alarm for 7 in the morning." to "7:00", "Βάλε χρονόμετρο 10 λεπτά." to "10 λεπτά")
    override val personal = true

    override fun ready(): Boolean = open()

    /** Only for whoever says so: when the next alarm rings is another tool's to say. */
    override val hints = Regex("$^")

    override fun fits(task: String): Boolean = false

    override fun does(task: String): Boolean = Orders.given(flat(task), Orders.Kind.CLOCK) != null

    override suspend fun use(input: String): String = prepare(input).text

    override suspend fun prepare(input: String): Prepared {
        val greek = isGreek(input)
        val read = Flat(input)
        val flat = read.flat
        val order = Orders.given(flat, Orders.Kind.CLOCK)
            ?: return Prepared(say(greek, "Tell me what to set: an alarm at a time, or a timer for so long.", "Πες μου τι να βάλω: ξυπνητήρι για μια ώρα, ή χρονόμετρο για κάποια λεπτά."))
        val words = flat.substring(order.words.first, order.words.last + 1)
        val button = Said.button(greek)
        if (dropping.containsMatchIn(words)) {
            return Prepared(
                say(
                    greek,
                    "I cannot switch off an alarm or a timer that is set. $button and the clock of the phone opens with its alarms, where you can.",
                    "Δεν μπορώ να σβήσω ξυπνητήρι ή χρονόμετρο που έχει μπει. $button και θα ανοίξει το ρολόι του κινητού με τα ξυπνητήρια, για να το κάνεις εσύ.",
                ),
                listOf(Offer(Offer.Kind.CLOCK)),
            )
        }
        if (counting.containsMatchIn(words)) {
            val length = Lengths.find(flat)
                ?: return Prepared(say(greek, "For how long? Say for example \"a timer for 10 minutes\".", "Για πόση ώρα; Πες για παράδειγμα «χρονόμετρο 10 λεπτά»."))
            if (length.seconds !in 1..LONGEST) return Prepared(say(greek, "A timer runs for a day at most.", "Ένα χρονόμετρο μετρά το πολύ μία μέρα."))
            val told = Lengths.told(length.seconds, greek)
            // What it is for, where the task says: "for the eggs".
            val led = leading.find(flat.substring(0, length.range.first))?.let { it.range.first..length.range.last } ?: length.range
            val label = clipped(Said.sentence(Said.without(read, listOf(order.words, led))), LABEL)
            return Prepared(
                say(
                    greek,
                    "A timer for $told is ready. $button and it starts in the clock of the phone.",
                    "Ετοίμασα χρονόμετρο για $told. $button και θα ξεκινήσει στο ρολόι του κινητού.",
                ),
                listOf(Offer(Offer.Kind.TIMER, text = label, from = length.seconds)),
            )
        }
        val now = clock().atZone(zone())
        // "Set the alarm to 7" names the hour, and not minutes to it. As long as it was, so that every place stays where it is.
        val heard = toward.replace(input, "at")
        val moment = Moments.find(heard, now, Moments.Lean.MORNING)?.takeIf { it.timed }
            ?: return Prepared(say(greek, "For what time? Say for example \"an alarm for 7:30\".", "Για τι ώρα; Πες για παράδειγμα «ξυπνητήρι στις 7:30»."))
        // One that rings again on days of the week: the clock of a phone knows those.
        val again = weekly.firstNotNullOfOrNull { (pattern, days) -> pattern.find(flat)?.let { it.range to days } }
            ?: named.find(flat)?.let { match -> match.range to weekdays.filter { (name, _) -> Regex("(?<![\\p{L}])$name(?![\\p{L}])").containsMatchIn(match.value) }.map { it.second }.distinct().sorted().joinToString("") }
        if (again != null && again.second.isNotEmpty()) {
            val (where, days) = again
            val said = moment.said
            // As it is written: an alarm at seven is for the morning, unless it says otherwise.
            val time = when {
                said == null -> moment.at.toLocalTime().withSecond(0).withNano(0)
                said.late != null -> Hours.of(said, said.late)
                said.sure -> java.time.LocalTime.of(said.hour, said.minute)
                else -> Hours.of(said, said.hour == 12)
            }
            val hour = Days.hour(time)
            fun day(number: Char, inGreek: Boolean) = Days.weekday(java.time.LocalDate.of(2024, 1, 1).plusDays((number - '1').toLong()), inGreek)
            fun on(inGreek: Boolean) = when (days) {
                "1234567" -> if (inGreek) "κάθε μέρα" else "every day"
                "12345" -> if (inGreek) "Δευτέρα έως Παρασκευή" else "Monday to Friday"
                "67" -> if (inGreek) "Σάββατο και Κυριακή" else "Saturday and Sunday"
                else -> (if (inGreek) "κάθε " else "every ") + days.map { day(it, inGreek) }.let { names ->
                    if (names.size == 1) names[0] else names.dropLast(1).joinToString(", ") + (if (inGreek) " και " else " and ") + names.last()
                }
            }
            val label = clipped(Said.sentence(Said.without(read, listOf(order.words, where) + moment.ranges)), LABEL)
            return Prepared(
                listOfNotNull(
                    say(
                        greek,
                        "An alarm that rings ${on(false)} at $hour is ready. $button and it is set in the clock of the phone.",
                        "Ετοίμασα ξυπνητήρι που χτυπά ${on(true)} στις $hour. $button και θα μπει στο ρολόι του κινητού.",
                    ),
                    say(
                        greek,
                        "If you meant ${Days.hour(time.plusHours(12))}, say the hour with \"in the morning\" or \"in the evening\".",
                        "Αν εννοούσες ${Days.hour(time.plusHours(12))}, πες μου την ώρα με «το πρωί» ή «το βράδυ».",
                    ).takeIf { said != null && said.late == null && !said.sure },
                ).joinToString(" "),
                listOf(Offer(Offer.Kind.ALARM, to = days, text = label, from = time.hour * 60L + time.minute)),
            )
        }
        val time = moment.at.toLocalTime().withSecond(0).withNano(0)
        val hour = Days.hour(time)
        // The clock of a phone rings the next time that it is that hour, and knows of no day.
        val rings = now.toLocalDate().atTime(time).atZone(now.zone).let { if (it.isAfter(now)) it else it.plusDays(1) }
        if (moment.at.toLocalDate() != rings.toLocalDate()) {
            val told = Moments.told(moment.at, now, greek)
            return Prepared(
                if (!moment.at.isAfter(now)) say(greek, "That time is over: $told.", "Αυτή η ώρα έχει περάσει: $told.")
                else say(
                    greek,
                    "The clock of the phone sets an alarm for the next time that it is $hour, which is ${Days.told(rings.toLocalDate(), now.toLocalDate(), false)}, and not for a day of your choice. " +
                        "For $told, tell me to remind you instead: \"remind me … at $hour\".",
                    "Το ρολόι του κινητού βάζει ξυπνητήρι για την επόμενη φορά που θα είναι $hour, δηλαδή ${Days.told(rings.toLocalDate(), now.toLocalDate(), true)}, και όχι για μέρα που διαλέγεις. " +
                        "Για $told πες μου καλύτερα να σου το θυμίσω: «θύμισέ μου … στις $hour».",
                ),
            )
        }
        val label = clipped(Said.sentence(Said.without(read, listOf(order.words) + moment.ranges)), LABEL)
        val told = Moments.told(rings, now, greek)
        return Prepared(
            listOfNotNull(
                say(greek, "An alarm for $told is ready. $button and it is set in the clock of the phone.", "Ετοίμασα ξυπνητήρι για $told. $button και θα μπει στο ρολόι του κινητού."),
                say(
                    greek,
                    "If you meant ${Days.hour(time.plusHours(12))}, say the hour with \"in the morning\" or \"in the evening\".",
                    "Αν εννοούσες ${Days.hour(time.plusHours(12))}, πες μου την ώρα με «το πρωί» ή «το βράδυ».",
                ).takeIf { moment.guessed },
            ).joinToString(" "),
            listOf(Offer(Offer.Kind.ALARM, text = label, from = time.hour * 60L + time.minute)),
        )
    }

    private companion object {
        val toward = Regex("(?i)(?<=alarm )to(?= ?[0-9])")
        const val LONGEST = 86_400L
        const val LABEL = 60
        val dropping = beginnings("ακυρωσ|σβησ|κλεισ|απενεργοπ|βγαλ|σταματ|cancel|delete|remove|turn off|switch off|stop|dismiss|disable")
        val counting = beginnings("χρονομετρ|αντιστροφη|timer|countdown")
        val leading = Regex("(?iu)(?<![\\p{L}])(?:για|for|of|στα|σε|σε ενα|στο) $")
        private const val E = "(?![\\p{L}\\p{N}_])"

        /** The days of the week by their number, Monday being the first. */
        val weekdays = listOf(
            "δευτερα" to 1, "τριτη" to 2, "τεταρτη" to 3, "πεμπτη" to 4, "παρασκευη" to 5, "σαββατο" to 6, "κυριακη" to 7,
            "monday" to 1, "tuesday" to 2, "wednesday" to 3, "thursday" to 4, "friday" to 5, "saturday" to 6, "sunday" to 7,
        )
        private val DAY = weekdays.joinToString("|") { it.first }

        /** Ways of saying on which days something comes again, with those days. */
        val weekly = listOf(
            Regex("(?iu)(?<![\\p{L}])(?:καθε (?:μερα|ημερα|πρωι|βραδυ)|καθημερινα|ολεσ τισ μερεσ|every ?day|every (?:morning|evening|night)|each day|daily)$E") to "1234567",
            Regex("(?iu)(?<![\\p{L}])(?:(?:τισ |στισ |ολεσ τισ )?καθημερινεσ|(?:τισ )?εργασιμεσ(?: μερεσ)?|(?:απο )?δευτερα (?:με|εωσ|ωσ|μεχρι) παρασκευη|(?:on |every )?weekdays?|monday (?:to|through|till) friday)$E") to "12345",
            Regex("(?iu)(?<![\\p{L}])(?:(?:τα |στα |ολα τα )?σαββατοκυριακα|καθε σαββατοκυριακο|(?:on |every )?weekends?)$E") to "67",
        )

        /** "Every Monday and Wednesday". */
        val named = Regex("(?iu)(?<![\\p{L}])(?:καθε|every) (?:$DAY)(?:(?:,| και| and|, και|, and) (?:καθε |every )?(?:$DAY))*$E")
    }
}
