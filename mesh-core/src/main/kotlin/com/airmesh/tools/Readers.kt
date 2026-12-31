package com.airmesh.tools

import com.airmesh.agents.Aside
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** The names of people, as a task says them: Greek puts a name into a case, and the phone has it in one. */
internal object Names {
    private val word = Regex("[\\p{L}]+")

    /** How a name begins, whatever its case does to its end. */
    private fun stem(word: String): String = when {
        word.length <= 4 -> word
        word.length == 5 -> word.dropLast(1)
        else -> word.dropLast(2)
    }

    fun words(task: String): List<String> = word.findAll(flat(task)).map { it.value }.toList()

    /**
     * Whether one of the [words] of a task is a word of [name], in whatever case, and in whichever letters:
     * Άννα is in the contacts of many phones as Anna.
     */
    fun named(name: String, words: List<String>): Boolean = word.findAll(flat(name)).map { it.value }.filter { it.length >= 3 }.any { part ->
        val stem = stem(part)
        val key = key(part)
        val keyStem = stem(key)
        words.any { it.length >= 3 && (it.startsWith(stem) && it.length <= part.length + 2 || key(it).let { other -> other.startsWith(keyStem) && other.length <= key.length + 2 }) }
    }

    private val greek = mapOf(
        'α' to "a", 'β' to "v", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'ζ' to "z", 'η' to "i", 'θ' to "th", 'ι' to "i", 'κ' to "k", 'λ' to "l", 'μ' to "m", 'ν' to "n",
        'ξ' to "x", 'ο' to "o", 'π' to "p", 'ρ' to "r", 'σ' to "s", 'τ' to "t", 'υ' to "i", 'φ' to "f", 'χ' to "h", 'ψ' to "ps", 'ω' to "o",
    )
    private val pairs = listOf("ου" to "u", "αυ" to "av", "ευ" to "ev", "γγ" to "g", "γκ" to "g", "ou" to "u", "ph" to "f", "ch" to "h", "ng" to "g", "gk" to "g", "y" to "i", "c" to "k", "w" to "v")

    /**
     * How a word that is flat sounds, written with the letters of the west and without what is written in
     * more than one way: the same for a name of Greece in its own letters and in theirs.
     */
    fun key(flat: String): String {
        var text = flat
        pairs.forEach { (from, to) -> text = text.replace(from, to) }
        val written = buildString(text.length) { text.forEach { append(greek[it] ?: it.toString()) } }
        // A letter written twice sounds like one.
        return buildString(written.length) { written.forEach { if (isEmpty() || last() != it) append(it) } }
    }

    /** Whether a [word] of a task that is flat names one of [names]. */
    fun known(word: String, names: Collection<String>): Boolean = listOf(word).let { one -> names.any { it.isNotBlank() && named(it, one) } }

    /**
     * Whether the [word] of a task, which is read flat, is written as names are: with a capital, and not at
     * the beginning. The name of a [person] is not all capitals, which is how an office is called.
     */
    fun capital(word: String, read: Flat, person: Boolean = true): Boolean {
        val at = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(word) + "(?![\\p{L}\\p{N}])").find(read.flat) ?: return false
        if (at.range.first == 0) return false
        val written = read.cut(at.range)
        return written.first().isUpperCase() && (!person || written.drop(1).any { it.isLowerCase() })
    }

    /**
     * Whether [text] has the [word] in it, in whatever case: the bill "ρεύματος" for whoever asks about
     * "ρεύμα". Closer than the beginning of a word, which a bank and a table share in Greek.
     */
    fun about(word: String, text: String): Boolean {
        val wanted = flat(word)
        return wanted.length >= 3 && words(text).any { there ->
            there.length >= 3 && (there.startsWith(wanted) || wanted.startsWith(there)) && kotlin.math.abs(there.length - wanted.length) <= 3
        }
    }

    /** Words that stand where a name would and are none. */
    private val nobody = setOf(
        "κανεισ", "κανενασ", "καποιοσ", "καποια", "κανενα", "κατι", "τιποτα", "ποιοσ", "ποια", "ολοι", "αλλοσ", "κοσμοσ", "μηνυμα", "μηνυματα", "sms", "χθεσ", "σημερα",
        "the", "my", "a", "an", "i", "you", "we", "they", "he", "she", "it", "anyone", "anybody", "someone", "somebody", "who", "me", "today", "yesterday", "anything", "there",
        "airmesh", "viber", "whatsapp", "bluetooth", "wifi", "android", "google", "gmail", "μαιοσ", "μαιου", "μαιο", "μαη", "may",
    )

    /** Days and months are written with a capital as well. */
    private val dated = Regex(
        "^(?:δευτερ|τριτη|τεταρτ|πεμπτ|παρασκευ|σαββατ|κυριακ|ιανουαρ|φεβρουαρ|μαρτιο|μαρτη|απριλ|ιουν|ιουλ|αυγουστ|σεπτεμβρ|οκτωβρ|νοεμβρ|δεκεμβρ|χριστουγενν|πασχα|πρωτοχρονι|" +
            "monday|tuesday|wednesday|thursday|friday|saturday|sunday|january|february|march|april|june|july|august|september|october|november|december|christmas|easter)",
    )
    private const val W = "([\\p{L}]{2,30})"
    private val asked = Regex(
        // What was sent may stand between: "έχω στείλει μήνυμα στη Μαρία".
        "(?iu)(?<![\\p{L}])(?:εγραψε|εστειλε|γραψει|στειλει|γραφει|πηρε|εγραψα|εστειλα|μιλησα|πηρα|απο|προσ|στον|στην|στη|στο|με)(?: (?:ενα |κανενα |καποιο )?(?:μηνυμα|μηνυματα|sms|κατι|τιποτα))? " +
            "(?:ο|η|τον|την|τη|το|στον|στην|στη|στο|με τον|με την|με τη) $W" +
            "|(?<![\\p{L}])(?:ο|η) $W (?:τι |δεν |μηπωσ )?(?:μου|με) (?:εγραψε|εστειλε|πηρε|εχει)" +
            "|(?<![\\p{L}])(?:ειναι|βρισκεται) (?:ο|η) $W" +
            "|(?<![\\p{L}])(?:from|to|with|did|has|does|is|texted|messaged|text|message) (?:the |my )?$W",
    )

    /**
     * The name that a task asks about, as the task writes it, when it is of nobody that the phone
     * knows: whoever asks what Maria wrote is not told what everybody else wrote.
     */
    fun stranger(task: String): String? {
        val read = Flat(task)
        return asked.findAll(read.flat).firstNotNullOfOrNull { match ->
            val group = match.groups.drop(1).firstOrNull { it != null } ?: return@firstNotNullOfOrNull null
            // A name is written with a capital, and so are the words that begin a sentence.
            read.cut(group.range).takeIf { it.first().isUpperCase() && flat(it) !in nobody && !dated.containsMatchIn(flat(it)) && group.range.first > 0 }
        }
    }
}

/**
 * Messages, of whatever kind: who wrote, when, and what. The tools that read them out differ in
 * where the messages come from, and in nothing else.
 */
internal class Letterbox(
    private val label: String,
    /** How a task names this kind of message, and how it names the other kinds. */
    private val here: Regex,
    private val elsewhere: Regex,
    /** Whether its name alone is enough: whoever says SMS means these. */
    private val plain: Boolean,
    private val clock: () -> Instant,
    private val zone: () -> ZoneId,
) {
    /** What was written, by whom and when. A bank that sends codes is [reached] by no answer. */
    class Line(val who: String, val text: String, val at: Instant, val incoming: Boolean, val read: Boolean, val reached: Boolean = true)

    fun suits(task: String): Boolean {
        val flat = flat(task)
        if (general(flat) || elsewhere.containsMatchIn(flat) && !here.containsMatchIn(flat)) return false
        if (told.containsMatchIn(flat)) return true
        // Whom the owner wrote to is in what they sent. How many went out is a number of the mesh.
        if (whom.containsMatchIn(flat) && mine.containsMatchIn(flat)) return true
        // Whom they have not answered yet is in there as well.
        if (owing.containsMatchIn(flat) || pending.containsMatchIn(flat) && (named(flat) || whom.containsMatchIn(flat))) return true
        // "Sum up the messages of Maria": whose they are is said by the name.
        if (named(flat) && definite.containsMatchIn(flat) && Pondering.made.containsMatchIn(flat)) return true
        if (writing.containsMatchIn(flat)) return false
        val named = here.containsMatchIn(flat)
        if (named && (plain || owned.containsMatchIn(flat))) return true
        // Messages, and a word that makes them those of the owner. Not what messages an epic sends.
        return noun.containsMatchIn(flat) && owned.containsMatchIn(flat) && !counted(flat) &&
            (mine(flat) || seeking.containsMatchIn(flat) || rest(flat).let { left -> left.size <= STRAY && Flat(task).let { read -> left.none { Names.capital(it, read, person = false) } } })
    }

    /** Whether a task that is read [flat] asks for a number that the mesh counts: how many were sent, how many arrived. */
    private fun counted(flat: String): Boolean = counting.containsMatchIn(flat) || many.containsMatchIn(flat) && mine.containsMatchIn(flat)

    /** Every word that a question about these messages is made of. */
    val vocabulary: List<Regex> = listOf(here, told, noun, owned, unread, mine, whom, owing, pending, last, Days.vocabulary, more)

    /** Whether a task that is read [flat] speaks of messages, of whatever kind. */
    fun named(flat: String): Boolean = here.containsMatchIn(flat) || noun.containsMatchIn(flat) || told.containsMatchIn(flat)

    private fun rest(flat: String): List<String> = Rest.of(flat, vocabulary)

    /**
     * Whether a task that [suits] is about these messages and nothing else. [people] wrote them, or got them.
     */
    fun sure(task: String, people: Collection<String>): Boolean {
        val read = Flat(task)
        val flat = read.flat
        // Something is looked for among the messages of the owner, and what is theirs to say. Not a message in a bottle.
        if (seeking.containsMatchIn(flat)) return here.containsMatchIn(flat) || mine(flat) || definite.containsMatchIn(flat)
        val left = rest(flat).filter { !Names.known(it, people) }
        // Somebody that never wrote, in a question about what was written to the owner: they are told that.
        return left.isEmpty() || toMe.containsMatchIn(flat) && left.size == 1 && Names.capital(left.single(), read)
    }

    /** Whether a task that [suits], and wants something made of these messages, like a summary, speaks of nothing else. [people] wrote them. */
    fun wanted(task: String, people: Collection<String>): Boolean =
        Rest.of(flat(task), vocabulary + definite + Pondering.words).all { Names.known(it, people) }

    fun told(input: String, all: List<Line>): String {
        val greek = isGreek(input)
        val flat = flat(input)
        val today = clock().atZone(zone()).toLocalDate()
        val words = Names.words(input)
        val people = all.map { it.who }.distinct().filter { it.isNotBlank() && Names.named(it, words) }
        val span = Days.find(input, today, past = true)
        // What waits for an answer is what somebody wrote last who can be answered: whoever wrote after it has answered.
        val waiting = pending.containsMatchIn(flat) || owing.containsMatchIn(flat)
        val sent = mine.containsMatchIn(flat) && !waiting
        // The last of them, and not the last few.
        val one = last.containsMatchIn(flat) && !waiting
        var lines = if (waiting) all.groupBy { it.who }.values.mapNotNull { theirs -> theirs.maxByOrNull { it.at } }.filter { it.incoming && it.reached } else all
        val about = ArrayList<String>()
        if (people.isNotEmpty()) {
            lines = lines.filter { it.who in people }
            about += people.joinToString(", ")
        } else {
            Names.stranger(input)?.let { name ->
                return Aside.of("$label: " + say(greek, "nothing from or to \"$name\".", "κανένα μήνυμα από ή προς «$name»."))
            }
            if (!sent) lines = lines.filter { it.incoming }
        }
        if (sent) {
            lines = lines.filter { !it.incoming }
            about += if (one) say(greek, "sent by you", "από σένα") else say(greek, "sent by you", "σταλμένα από σένα")
        }
        if (waiting) about += say(greek, "that you have not answered", "που δεν έχεις απαντήσει")
        if (unread.containsMatchIn(flat)) {
            lines = lines.filter { it.incoming && !it.read }
            about += say(greek, "unread", "αδιάβαστα")
        }
        if (span != null) {
            lines = lines.filter { line -> line.at.atZone(zone()).toLocalDate().let { !it.isBefore(span.from) && !it.isAfter(span.to) } }
            about += if (span.single) Days.told(span.from, today, greek) else "${Days.brief(span.from, today, greek)}–${Days.brief(span.to, today, greek)}"
        }
        if (seeking.containsMatchIn(flat)) {
            val wanted = Gist.stems(input) - asking - people.flatMap { Gist.stems(it) }.toSet()
            if (wanted.isNotEmpty()) {
                val scored = lines.map { it to Gist.shared(wanted, it.text + " " + it.who) }.filter { it.second > 0 }
                val best = scored.maxOfOrNull { it.second } ?: 0
                lines = scored.filter { it.second == best }.map { it.first }
                about += say(greek, "with these words", "με αυτές τις λέξεις")
            }
        }
        if (one) {
            lines = listOfNotNull(lines.maxByOrNull { it.at })
            about += say(greek, "the last one", "το τελευταίο")
        }
        val what = if (about.isEmpty()) say(greek, "the latest", "τα τελευταία") else about.joinToString(", ")
        if (lines.isEmpty()) return "$label, $what: " + say(greek, "none.", "κανένα.")
        // Asked whom they wrote to, the owner is told that: everybody once, with the last thing that they were sent.
        if (sent && !one && people.isEmpty() && whom.containsMatchIn(flat)) {
            val each = lines.sortedByDescending { it.at }.groupBy { it.who.ifBlank { say(greek, "unknown", "άγνωστος") } }.values.toList()
            val time = span?.let { ", " + about.last() }.orEmpty()
            val head = say(
                greek,
                "$label, who you wrote to$time, the latest first (${each.size} ${if (each.size == 1) "person" else "people"}):",
                "$label, σε ποιους έγραψες$time, από τον πιο πρόσφατο (${each.size} ${if (each.size == 1) "άτομο" else "άτομα"}):",
            )
            val rest = (each.size - MOST).takeIf { it > 0 }?.let { "\n" + say(greek, "And $it more before them.", "Και $it ακόμη πιο παλιά.") }.orEmpty()
            return head + "\n" + each.take(MOST).joinToString("\n") { theirs ->
                val last = theirs.first()
                val moment = last.at.atZone(zone())
                val count = if (theirs.size == 1) "" else say(greek, " (${theirs.size} messages)", " (${theirs.size} μηνύματα)")
                "- ${last.who.ifBlank { say(greek, "unknown", "άγνωστος") }}$count, ${Days.brief(moment.toLocalDate(), today, greek)} ${Days.hour(moment.toLocalTime())}: " +
                    clipped(last.text.trim().replace(Regex("\\s+"), " "), SHORT)
            } + rest
        }
        val shown = lines.sortedByDescending { it.at }.take(MOST)
        val more = (lines.size - shown.size).takeIf { it > 0 }?.let { "\n" + say(greek, "And $it older ones.", "Και $it παλαιότερα.") }.orEmpty()
        return "$label, $what" + (if (one) "" else " (${lines.size})") + ":\n" + shown.joinToString("\n") { line ->
            val moment = line.at.atZone(zone())
            val to = if (line.incoming) "" else say(greek, "to ", "προς ")
            val fresh = if (line.incoming && !line.read) say(greek, ", unread", ", αδιάβαστο") else ""
            "- $to${line.who.ifBlank { say(greek, "unknown", "άγνωστος") }}, ${Days.brief(moment.toLocalDate(), today, greek)} ${Days.hour(moment.toLocalTime())}$fresh: ${clipped(line.text.trim().replace(Regex("\\s+"), " "), LONGEST)}"
        } + more
    }

    private companion object {
        const val MOST = 8
        const val LONGEST = 220

        /** How much of a message is shown where it only stands for whoever it went to. */
        const val SHORT = 90

        /** Somebody wrote, or the owner did: this is about messages, whatever else the task says. */
        val told = beginnings(
            "τι μου (?:ειπε|ειπαν|λεει|λενε|ειχε πει|εχει πει)|τι (?:ειπε|λεει|γραφει) (?:ο|η) (?:$KIN)|" +
                "μου εγραψε|μου εστειλε|μου εστειλαν|μου εγραψαν|μου εχει γραψει|μου εχει στειλει|μου εχουν γραψει|μου εχουν στειλει|μου γραφει|τι εγραψε|τι εστειλε|αδιαβαστ|" +
                "εγραψα στ|εστειλα στ|τι εγραψα|τι εστειλα|wrote me|wrote to me|sent me|texted me|unread|i wrote to|i sent to|i texted|did i write|did i send|did i text|" +
                "what did [\\p{L}]+ (?:write|text|send|say)|has [\\p{L}]+ (?:written|texted|replied)|did [\\p{L}]+ (?:write|text|reply)",
        )
        val noun = beginnings("μηνυμα|message|inbox|εισερχομενα")

        /** The messages of the owner, and not what a message is. */
        val owned = beginnings(
            "μου(?![\\p{L}])|εχω|ειχα|πηρα|ελαβα|ηρθε|ηρθαν|δειξε|διαβασε|βρεσ|ψαξε|ποιο μηνυμα|ποια μηνυματα|τι μηνυματα|τι sms|τελευται|νεα μηνυματα|νεο μηνυμα|καινουργι|κανενα μηνυμα|" +
                "my(?![\\p{L}])|do i|did i|have i|show|read|find|search|look for|latest|last|new|any|which message|what messages|got",
        )

        /**
         * Whoever wants a message written does not want the old ones read. Said as an order: "έχω στείλει" begins
         * like "στείλε", and asks about what went out.
         */
        val writing = beginnings(
            "συνταξε|ετοιμασε|send|write|compose|draft|reply|text (?:him|her|them|to)",
            words = "στειλε|στειλεισ|στειλετε|γραψε|γραψεισ|γραψετε|απαντησε|απαντησεισ|απαντησετε",
        )

        /** What the owner has not answered yet. */
        val pending = beginnings(
            "δεν εχω απαντησει|δεν εχω γραψει πισω|δεν εχω στειλει απαντησ|δεν απαντησα|δεν τουσ απαντησα|δεν του απαντησα|δεν τησ απαντησα|αναπαντητα(?! τηλεφων)|αναπαντητο(?![\\p{L}])|" +
                "να απαντησω|χρωσταω απαντησ|περιμεν(?:ει|ουν) (?:απαντησ|να απαντησω)|(?:haven'?t|have not|didn'?t|did not) (?:yet )?(?:replied|answered|responded|reply|answer|respond)|" +
                "(?:not|never) (?:yet )?(?:replied|answered|responded)|unanswered|(?:need|have|ought) to (?:reply|answer|respond)|(?:should|must|do) i (?:reply|answer|respond)|" +
                "waiting for (?:my |an |a )?(?:answer|reply)",
        )

        /** The same, said in words that are about nothing else, whether or not they name a message. */
        val owing = beginnings(
            "χρωσταω (?:καμια |καποια )?απαντησ|περιμεν(?:ει|ουν) (?:καποιοσ |κανεισ |κανενασ )?απαντησ(?:η)? (?:απο|μου)|(?:do i )?owe (?:anyone|anybody|someone|somebody) (?:an answer|a reply)|" +
                "(?:is |who is )?(?:anyone |anybody )?waiting for my (?:answer|reply)",
        )

        /** The last one, and not the last few: who was the last who wrote. */
        val last = beginnings(
            "τελευταιοσ(?![\\p{L}])|τελευταια φορα|τελευταιο (?:μηνυμα|sms|γραπτο)(?![\\p{L}])|(?:last|latest|most recent) (?:text|sms|text message|message)(?![\\p{L}])|" +
                "(?:texted|messaged|wrote|wrote to) me last(?![\\p{L}])|last time",
        )

        /** How many went out and arrived is in the numbers of the mesh. */
        val counting = beginnings("παραδοθηκ|παραδοθει|μετεφερ|αναμεταδ|στατιστικ|delivered|relayed|carried|statistics|stats(?![\\p{L}])")
        val many = beginnings("ποσα|ποσεσ|ποσων|how many|number of")
        val unread = beginnings("αδιαβαστ|νεα μηνυματα|νεο μηνυμα|καινουργι|unread|new message|new text")
        val mine = beginnings(
            // "Έστειλα" is the owner. "Έστειλαν" is somebody else, and begins like it.
            "εστειλα(?![\\p{L}])|εγραψα(?![\\p{L}])|εστειλαμε|εγραψαμε|εχω στειλει|εχω γραψει|ειχα στειλει|ειχα γραψει|απεσταλμεν|εξερχομεν|i sent|i wrote|i texted|i messaged|sent by me|outgoing|" +
                "did i write|did i send|did i text|did i message|have i sent|have i written|have i texted|have i messaged|i have sent|i have written|i have texted|i've sent|i've written|i've texted",
        )

        /** Whom something went to, asked about: the answer is a list of people. */
        val whom = beginnings(
            "σε ποιον|σε ποια|σε ποιουσ|σε ποιεσ|σε ποιανου|προσ ποιον|προσ ποια|προσ ποιουσ|με ποιον|με ποια|με ποιουσ|με ποιεσ|ποιον εχω|ποιουσ εχω|" +
                "to whom|who did i|who have i|whom did i|whom have i|who i (?:sent|wrote|texted|messaged|have)|who i've|with whom|who was it that i",
        )
        val seeking = beginnings("βρεσ|ψαξε|ποιο μηνυμα|μηνυμα για|μηνυμα με|μηνυμα που(?! (?:πηρα|ελαβα|εστειλα|εγραψα|ηρθε|μου (?:ηρθ|εστειλ|εγραψ|εχ)))|μηνυματα για|μηνυματα με|sms για|sms με|find|search|look for|message about|messages about|text about|mention")

        /** The messages, which are those of the phone, and not a message. */
        val definite = beginnings("το μηνυμα|τα μηνυματα|στα μηνυματα|the message|the text|the messages|the texts")
        val toMe = beginnings("μου(?![\\p{L}])|me(?![\\p{L}])|σε μενα|εμενα")
        val more = beginnings(
            "εστειλ|εγραψ|γραψει|στειλει|γραφει|ελαβα|ηρθ|απαντησ|κανεισ|κανενα|κανενασ|καποιοσ|ποιοσ|ποιοι|φορα|προσφατ|τελευται|$SHORTLY|" +
                "sent|wrote|written|texted|messaged|replied|received|anyone|anybody|someone|recent|recently|lately|time",
        )

        /** Words of a question that are about asking and not about what is asked for. */
        val asking = Gist.stems(
            "sms μήνυμα μηνύματα γραπτό έγραψε έστειλε έστειλαν έγραψαν έχω υπάρχει αδιάβαστα αδιάβαστο νέα δείξε διάβασε βρες ψάξε τελευταία τελευταίο airmesh συνομιλία συνομιλίες σήμερα χθες " +
                "message messages text texts unread latest last show read find search conversation chat today yesterday from wrote sent",
        )
        const val APPS = "viber|whatsapp|messenger|telegram|signal|instagram|facebook|email|e-mail|mail|gmail"

        /** Whom somebody calls by what they are to them. */
        const val KIN = "μαμα|μανα|μπαμπασ|μητερα|πατερασ|γιαγια|παππουσ|αδερφ|αδελφ|γυναικα μου|αντρασ μου|συζυγοσ|κορη μου|γιοσ μου"
    }

    object Kinds {
        val sms = beginnings("sms|γραπτο μηνυμα|γραπτα μηνυματα|text messages?(?![\\p{L}])|texts(?![\\p{L}])")
        val mesh = beginnings("airmesh|συνομιλι|conversation|chats?(?![\\p{L}])")
        val notSms = beginnings("airmesh|συνομιλι|$APPS")
        val notMesh = beginnings("sms|γραπτο μηνυμα|γραπτα μηνυματα|text messages?(?![\\p{L}])|$APPS")
    }
}

/** Reads the text messages of the phone. */
class Texts(
    /** Null in a copy of the app that was made without this tool, which then says so: see [Phone.leftOut]. */
    private val inbox: Inbox?,
    private val open: () -> Boolean = { true },
    clock: () -> Instant = Instant::now,
    zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense() {
    override val name = "sms"
    override val title = "SMS" to "SMS"
    override val about = "reads the text messages (SMS) of this phone: the latest, the unread ones, those from somebody, or one about something. Give who or what."
    override val shown = listOf("Do I have any unread text messages?" to "unread", "Τι μου έγραψε η Μαρία στο SMS;" to "Μαρία")
    override val personal = true

    /** What has nothing to read has nothing to keep closed either. */
    override fun ready(): Boolean = inbox == null || open()

    // Read by the box, which knows the other kinds of messages as well.
    override val hints = Letterbox.Kinds.sms
    private val box = Letterbox("SMS", Letterbox.Kinds.sms, Letterbox.Kinds.notSms, plain = true, clock, zone)

    override fun fits(task: String): Boolean = box.suits(task)
    override fun hinted(flat: String): Boolean = box.named(flat)
    override val knows get() = box.vocabulary

    private suspend fun people(): List<String> = if (inbox != null && open()) inbox.latest(LOOKS_AT).map { it.who } else emptyList()
    override suspend fun certain(task: String): Boolean = box.sure(task, people())
    override suspend fun wanted(task: String): Boolean = box.wanted(task, people())

    override fun says(answer: String, found: String, task: String): Boolean = !found.contains("\n- ")

    override suspend fun use(input: String): String {
        inbox ?: return aside(
            isGreek(input), "This copy of AirMesh does not read text messages. The full copy of the app does.",
            "Αυτή η έκδοση του AirMesh δεν διαβάζει SMS. Τα διαβάζει η πλήρης έκδοση της εφαρμογής.",
        )
        return box.told(
            input,
            inbox.latest(LOOKS_AT).map { sms ->
                // Whoever sends under a name, or from a number of a few digits, is a machine, and hears no answer.
                Letterbox.Line(sms.who.ifBlank { sms.number }, sms.text, sms.at, sms.incoming, sms.read, reached = sms.who.isNotBlank() || sms.number.count { it.isDigit() } >= A_NUMBER)
            },
        )
    }

    private companion object {
        const val LOOKS_AT = 300
        const val A_NUMBER = 7
    }
}

/** Reads the messages of AirMesh itself. */
class Conversations(
    private val chats: Chats,
    private val open: () -> Boolean = { true },
    clock: () -> Instant = Instant::now,
    zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense() {
    override val name = "chats"
    override val title = "Conversations" to "Συνομιλίες"
    override val about = "reads the AirMesh messages on this phone: the unread ones, the latest, and what somebody wrote. Give who, or the word unread."
    override val shown = listOf("Do I have unread messages on AirMesh?" to "unread", "Τι μου έγραψε ο Bob στο AirMesh;" to "Bob")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = Letterbox.Kinds.mesh
    private val box = Letterbox("AirMesh", Letterbox.Kinds.mesh, Letterbox.Kinds.notMesh, plain = false, clock, zone)

    override fun fits(task: String): Boolean = box.suits(task)
    override fun hinted(flat: String): Boolean = box.named(flat)
    override val knows get() = box.vocabulary

    private suspend fun people(): List<String> = if (open()) chats.latest(LOOKS_AT).map { it.who } else emptyList()
    override suspend fun certain(task: String): Boolean = box.sure(task, people())
    override suspend fun wanted(task: String): Boolean = box.wanted(task, people())

    override fun says(answer: String, found: String, task: String): Boolean = !found.contains("\n- ")

    override suspend fun use(input: String): String = box.told(input, chats.latest(LOOKS_AT).map { Letterbox.Line(it.who, it.text, it.at, it.incoming, it.read) })

    private companion object {
        const val LOOKS_AT = 300
    }
}

/** Reads the list of calls. */
class CallList(
    private val log: CallLog,
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense() {
    override val name = "calls"
    override val title = "Calls" to "Κλήσεις"
    override val about = "reads the call log of this phone: missed calls, the latest calls, and the calls with somebody. Give who, or the word missed."
    override val shown = listOf("Did I miss any calls?" to "missed", "Πότε μίλησα τελευταία φορά με τη μαμά;" to "μαμά")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings(
        "κλησ|αναπαντητ(?!α(?![\\p{L}])|ο(?![\\p{L}]))|αναπαντητα τηλεφων|τηλεφωνημα|μου τηλεφων(?:ει|ουν)|ποιοσ με (?:παιρνει|καλει)|ποιοι με (?:παιρνουν|καλουν)|" +
            "με παιρν(?:ει|ουν) (?:τηλ|πιο|συχν)|με ποιον μιλ(?:αω|αμε|ω)(?![\\p{L}])|με ποιουσ μιλ(?:αω|αμε|ω)(?![\\p{L}])|ποιον (?:παιρνω|καλω)(?![\\p{L}])|με πηρε τηλ|με πηραν τηλ|με πηρε κανει|με πηρε κανενασ|ποιοσ με πηρε|ποιοι με πηραν|ποιοσ πηρε|με εχει παρει|με εχουν παρει|με ζητησε κανει|με εψαχνε|" +
            "πηρα τηλεφωνο|τηλεφωνησα|μιλησα με|μιλησαμε με|μιλησα τελευταια|ποτε μιλησα|ποσο μιλησα|ποση ωρα μιλησα|" +
            "εχω (?:πολυ )?καιρο να (?:μιλησ|ακουσ|παρω τηλ)|(?:ποσο καιρο|ποσεσ μερεσ|απο ποτε) εχω να (?:μιλησ|ακουσ|παρω τηλ)|εχω μιλησει|εχουμε μιλησει|εχω παρει τηλ|εχω καλεσει|" +
            "calls?(?![\\p{L}])|called|caller|missed call|did i miss|miss any|phoned|rang(?![\\p{L}])|spoke to|spoke with|talked to|talked with|i spoke|we spoke|did i talk|" +
            "who (?:phones|rings) me|who do i (?:call|phone|ring|talk to|speak to|speak with|talk with)",
    )

    /** Somebody rang, or was rung: about the calls when a name stands there, and not what sleep took. */
    private val took = beginnings("με πηρε|με πηραν|πηρα τον|πηρα την|πηρα τη(?![\\p{L}])|με ζητησε|τηλεφωνησε|μιλησα|μιλησαμε")
    private val kin = beginnings(
        "μαμα|μανα|μπαμπα|μητερα|πατερα|γιαγια|παππου|αδερφ|αδελφ|γυναικα μου|αντρασ μου|αντρα μου|συζυγο|γιατρ|αφεντικ|" +
            "mom|mum|dad|mother|father|grandma|grandpa|brother|sister|wife|husband|boss|doctor",
    )

    /** Whoever wants a call made does not want the old ones read. */
    private val calling = Regex("(?iu)^(?:please |can you |could you |παρακαλω |μπορεισ να )?(?:call|phone|dial|ring|καλεσε|παρε τηλεφωνο|παρε τον|παρε την|παρε τη |τηλεφωνησε στ)")
    private val missed = beginnings("αναπαντητ|εχασα|χασει|χασαμε|χαμενη κλησ|χαμενεσ|δεν σηκωσα|δεν εχω σηκωσει|δεν απαντησα|δεν εχω απαντησει|missed|did i miss|miss any|unanswered")
    private val outgoing = beginnings(
        "πηρα τηλεφωνο|πηρα τον|πηρα την|πηρα τη(?![\\p{L}])|εχω παρει τηλ|εχω καλεσει|ποιον (?:παιρνω|καλω)(?![\\p{L}])|καλεσα|τηλεφωνησα|εξερχομεν|i called|i phoned|i rang|outgoing|did i call|do i (?:call|phone|ring)",
    )
    private val incoming = beginnings(
        "με πηρε|με πηραν|με εχει παρει|με εχουν παρει|με ζητησε|με εψαχνε|μου τηλεφων|με παιρν(?:ει|ουν)|ποιοσ με καλει|ποιοι με καλουν|εισερχομεν|" +
            "called me|phoned me|rang me|calls me|phones me|rings me|incoming|who called",
    )
    private val spoke = beginnings("μιλησα|μιλησαμε|μιλησει|να μιλησ|να ακουσ|μιλαω|μιλαμε|με ποιο[νυ]σ? μιλω|spoke|talked|did i talk|talk to|talk with|speak to|speak with")

    /** Who it is mostly: counted, and not listed. */
    private val mostly = beginnings(
        "πιο συχν|συχνοτερ|πιο πολλ|πιο πολυ|περισσοτερ|most often|most frequent|the most|most calls|(?:calls|phones|rings) me most|(?:call|phone|ring|talk to|talk with|speak to|speak with) most",
    )

    /** The last one, and not the last few. */
    private val last = beginnings(
        "καιρο να(?![\\p{L}])|καιρο εχω να|ποσεσ μερεσ εχω να|απο ποτε εχω να|τελευταιοσ(?![\\p{L}])|τελευταια φορα|τελευταια κληση(?![\\p{L}])|τελευταιο τηλεφωνημα(?![\\p{L}])|(?:last|latest|most recent) (?:phone )?call(?![\\p{L}])|(?:called|phoned|rang) me last|last time",
    )

    override val terms get() = listOf(took, kin, missed, outgoing, incoming, spoke, mostly, last, Days.vocabulary, more)
    private val more = beginnings(
        "τηλεφων|τελευται|προσφατ|καιρο|$SHORTLY|φορα|φορεσ|ποιοσ|ποιοι|κανεισ|κανενασ|καποιοσ|διαρκεσ|κρατησε|λεπτα|απαντησ|αρχειο|ιστορικο|" +
            "phone|latest|recent|recently|time|times|anyone|anybody|someone|lasted|minutes|answered|log|history|made|received|got",
    )

    override fun fits(task: String): Boolean {
        val flat = flat(task)
        if (calling.containsMatchIn(flat) || general(flat)) return false
        // What a young cat is called is in no list of calls.
        if (hints.containsMatchIn(flat)) return mine(flat) || took.containsMatchIn(flat) || loose(task)
        return took.containsMatchIn(flat) && (kin.containsMatchIn(flat) || Names.stranger(task) != null)
    }

    /** Also with the name of somebody in it who rang or was rung, or of somebody who never did: the owner is told that. */
    override suspend fun certain(task: String): Boolean {
        val asked = left(task)
        if (asked.isEmpty()) return true
        val people = if (open()) log.latest(LOOKS_AT).map { it.who } else emptyList()
        val unknown = asked.filter { !Names.known(it, people) }
        return unknown.isEmpty() || unknown.size == 1 && Names.capital(unknown.single(), Flat(task))
    }

    override fun says(answer: String, found: String, task: String): Boolean = !found.contains("\n- ")

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val flat = flat(input)
        val today = clock().atZone(zone()).toLocalDate()
        val all = log.latest(LOOKS_AT)
        val words = Names.words(input)
        val people = all.map { it.who }.distinct().filter { it.isNotBlank() && Names.named(it, words) }
        val span = Days.find(input, today, past = true)
        var rings = all
        val about = ArrayList<String>()
        if (people.isNotEmpty()) {
            rings = rings.filter { it.who in people }
            about += people.joinToString(", ")
        } else {
            Names.stranger(input)?.let { name -> return aside(greek, "Calls: none with \"$name\" in the log.", "Κλήσεις: καμία με «$name» στο αρχείο.") }
        }
        when {
            missed.containsMatchIn(flat) -> {
                rings = rings.filter { it.kind == Ring.Kind.MISSED }
                about += say(greek, "missed", "αναπάντητες")
            }
            spoke.containsMatchIn(flat) -> {
                rings = rings.filter { it.seconds > 0 }
                about += say(greek, "that were answered", "που απαντήθηκαν")
            }
            outgoing.containsMatchIn(flat) -> {
                rings = rings.filter { it.kind == Ring.Kind.OUTGOING }
                about += say(greek, "made by you", "που έκανες εσύ")
            }
            incoming.containsMatchIn(flat) -> {
                rings = rings.filter { it.kind != Ring.Kind.OUTGOING }
                about += say(greek, "to you", "προς εσένα")
            }
        }
        if (span != null) {
            rings = rings.filter { ring -> ring.at.atZone(zone()).toLocalDate().let { !it.isBefore(span.from) && !it.isAfter(span.to) } }
            about += if (span.single) Days.told(span.from, today, greek) else "${Days.brief(span.from, today, greek)}–${Days.brief(span.to, today, greek)}"
        }
        if (rings.isNotEmpty() && people.isEmpty() && mostly.containsMatchIn(flat)) return byName(rings, about, today, greek)
        val one = last.containsMatchIn(flat)
        if (one) {
            rings = listOfNotNull(rings.maxByOrNull { it.at })
            about += say(greek, "the last one", "η τελευταία")
        }
        val head = say(greek, "Calls, ", "Κλήσεις, ") + if (about.isEmpty()) say(greek, "the latest", "οι τελευταίες") else about.joinToString(", ")
        if (rings.isEmpty()) return "$head: " + say(greek, "none.", "καμία.")
        val shown = rings.sortedByDescending { it.at }.take(MOST)
        val more = (rings.size - shown.size).takeIf { it > 0 }?.let { "\n" + say(greek, "And $it older ones.", "Και $it παλαιότερες.") }.orEmpty()
        return head + (if (one) "" else " (${rings.size})") + ":\n" + shown.joinToString("\n") { ring ->
            val moment = ring.at.atZone(zone())
            val kind = when (ring.kind) {
                Ring.Kind.MISSED -> say(greek, "missed", "αναπάντητη")
                Ring.Kind.INCOMING -> say(greek, "incoming", "εισερχόμενη")
                Ring.Kind.OUTGOING -> say(greek, "outgoing", "εξερχόμενη")
                Ring.Kind.REJECTED -> say(greek, "rejected", "την απέρριψες")
            }
            val length = if (ring.seconds <= 0) "" else ", " + (ring.seconds / 60).let { minutes ->
                val rest = ring.seconds % 60
                if (minutes == 0L) say(greek, "$rest s", "$rest δευτ.") else say(greek, "$minutes min $rest s", "$minutes λεπ. $rest δευτ.")
            }
            "- ${ring.who.ifBlank { ring.number.ifBlank { say(greek, "hidden number", "απόκρυψη") } }}, ${Days.brief(moment.toLocalDate(), today, greek)} ${Days.hour(moment.toLocalTime())}, $kind$length"
        } + more
    }

    /** Everybody in [rings], from whoever is in them most often: how many times, and how long all of it was. */
    private fun byName(rings: List<Ring>, about: List<String>, today: LocalDate, greek: Boolean): String {
        val each = rings.groupBy { it.who.ifBlank { it.number.ifBlank { say(greek, "hidden number", "απόκρυψη") } } }.entries
            .sortedWith(compareByDescending<Map.Entry<String, List<Ring>>> { it.value.size }.thenByDescending { it.value.sumOf { ring -> ring.seconds } })
        val since = Days.brief(rings.minOf { it.at }.atZone(zone()).toLocalDate(), today, greek)
        val head = say(greek, "Calls", "Κλήσεις") + about.joinToString("") { ", $it" }
        val lines = each.take(MOST).joinToString("\n") { (who, theirs) ->
            val times = say(greek, if (theirs.size == 1) "once" else "${theirs.size} times", if (theirs.size == 1) "1 φορά" else "${theirs.size} φορές")
            val minutes = (theirs.sumOf { it.seconds } / 60.0).let { if (it > 0) it.roundToInt().coerceAtLeast(1) else 0 }
            val long = if (minutes == 0) "" else say(greek, ", ${Spans.told(minutes, false)} in all", ", ${Spans.told(minutes, true)} συνολικά")
            val latest = theirs.maxOf { it.at }.atZone(zone())
            "- $who: $times$long" + say(greek, ", the last one ", ", τελευταία ") + Days.brief(latest.toLocalDate(), today, greek) + " " + Days.hour(latest.toLocalTime())
        }
        val rest = (each.size - MOST).takeIf { it > 0 }?.let { "\n" + say(greek, "And $it more, less often.", "Και $it ακόμη, πιο σπάνια.") }.orEmpty()
        return head + say(greek, ", the most frequent first (${rings.size} in the log since $since):", ", πρώτα οι πιο συχνοί (${rings.size} στο αρχείο, από $since):") + "\n" + lines + rest
    }

    private companion object {
        const val LOOKS_AT = 300
        const val MOST = 8
    }
}

/** Looks somebody up in the contacts. */
class Contacts(
    private val people: People,
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense() {
    override val name = "contacts"
    override val title = "Contacts" to "Επαφές"
    override val about = "looks somebody up in the contacts of this phone: their phone number, their email, their birthday. Give the name."
    override val shown = listOf("What is Maria's phone number?" to "Maria", "Πότε έχει γενέθλια ο Νίκος;" to "Νίκος")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings(
        "επαφ|(?:τηλεφωνο|νουμερο|αριθμο|αριθμοσ|κινητο|σταθερο|email|e-mail|mail) (?:του|τησ|των)(?![\\p{L}])|γενεθλια|" +
            "contacts?(?![\\p{L}])|phone number|number of|email (?:address )?of|birthday",
    )

    /** "Anna's email": the sign of whose it is stands in the middle of a word. */
    private val theirs = Regex("(?iu)[\\p{L}]['’]s (?:[a-z]+ )?(?:phone|number|mobile|cell|email|e-mail|mail|birthday)")

    override val terms get() = listOf(phone, mail, birthdays, Days.vocabulary, more)
    private val more = beginnings("διευθυνση|στοιχεια|ποιοσ|ποιοι|ποιανου|καποιοσ|κανεισ|ονομα|λιστα|address|details|whose|anyone|anybody|someone|name|named|called|list|coming up|next")

    /**
     * For somebody that the phone knows, for nobody in particular, and for somebody that it may not know and
     * who is written as names are. Not for the number of the police, which is no contact of most.
     */
    override fun fits(task: String): Boolean {
        val flat = flat(task)
        if (!(hints.containsMatchIn(flat) || theirs.containsMatchIn(flat)) || general(flat)) return false
        val asked = left(task)
        if (asked.isEmpty()) return true
        // What its owner keeps closed is not looked at, not even to see whether a word is the name of somebody.
        val names = if (open()) people.names() else emptyList()
        val unknown = asked.filter { !Names.known(it, names) }
        if (unknown.isEmpty()) return true
        val read = Flat(task)
        return unknown.size <= 2 && unknown.all { Names.capital(it, read) || kin.containsMatchIn(it) }
    }

    /** Only for whom the phone knows: whether a name that it does not know is one of a person, a model says. */
    override suspend fun certain(task: String): Boolean {
        val asked = left(task)
        if (asked.isEmpty()) return true
        val names = if (open()) people.all().map { it.name } else emptyList()
        return asked.all { Names.known(it, names) }
    }

    private val kin = beginnings("μαμα|μανα|μπαμπα|μητερα|πατερα|γιαγια|παππου|αδερφ|αδελφ|γιατρ|αφεντικ|mom|mum|dad|mother|father|grandma|grandpa|brother|sister|wife|husband|boss|doctor")
    private val phone = beginnings("τηλεφωνο|νουμερο|αριθμο|κινητο|σταθερο|phone|number|mobile")
    private val mail = beginnings("email|e-mail|mail")
    private val birthdays = beginnings("γενεθλια|birthday")
    private val counting = beginnings("ποσεσ επαφεσ|ποσα ατομα|how many contacts")

    override fun says(answer: String, found: String, task: String): Boolean = !found.contains("\n- ") && Facts.said(answer, found)

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val flat = flat(input)
        val today = clock().atZone(zone()).toLocalDate()
        val all = people.all()
        if (all.isEmpty()) return aside(greek, "This phone has no contacts.", "Το κινητό δεν έχει καμία επαφή.")
        if (counting.containsMatchIn(flat)) return say(greek, "You have ${all.size} contacts.", "Έχεις ${all.size} επαφές.")
        val words = Names.words(input)
        val meant = all.filter { Names.named(it.name, words) }

        /** The next time somebody has their birthday, from today on. */
        fun next(birthday: Birthday): LocalDate? = listOf(today.year, today.year + 1).mapNotNull { year ->
            try {
                LocalDate.of(year, birthday.month, birthday.day)
            } catch (e: Exception) {
                // The 29th of February, in most years.
                null
            }
        }.firstOrNull { !it.isBefore(today) }
        fun birthday(person: Person): String? = person.birthday?.let { birthday ->
            val day = next(birthday) ?: return@let null
            val away = ChronoUnit.DAYS.between(today, day)
            val turns = birthday.year?.let { day.year - it }
            Days.day(day, greek, today) + ", " + (if (away == 0L) say(greek, "today", "σήμερα") else say(greek, "in ${Days.count(away, false)}", "σε ${Days.count(away, true)}")) +
                (turns?.let { say(greek, ", turning $it", ", κλείνει τα $it") }.orEmpty())
        }
        if (meant.isEmpty()) {
            if (birthdays.containsMatchIn(flat) && Names.stranger(input) == null) {
                val span = Days.find(input, today)
                val until = span?.to ?: today.plusDays(AHEAD)
                val from = span?.from ?: today
                val coming = all.mapNotNull { person -> person.birthday?.let { next(it) }?.let { person to it } }.filter { !it.second.isBefore(from) && !it.second.isAfter(until) }.sortedBy { it.second }
                if (coming.isEmpty()) return aside(greek, "No contact has a birthday in that time, as far as the phone knows.", "Καμία επαφή δεν έχει γενέθλια σε αυτό το διάστημα, απ' όσα ξέρει το κινητό.")
                return say(greek, "Birthdays coming up:", "Γενέθλια που έρχονται:") + "\n" + coming.take(MOST).joinToString("\n") { (person, _) -> "- ${person.name}: ${birthday(person)}" }
            }
            return aside(greek, "No contact has that name. The phone has ${all.size} contacts.", "Δεν βρήκα επαφή με αυτό το όνομα. Το κινητό έχει ${all.size} επαφές.")
        }
        // What was asked for, and everything for whoever asks for nothing in particular.
        val wanted = listOf(phone.containsMatchIn(flat), mail.containsMatchIn(flat), birthdays.containsMatchIn(flat))
        val every = wanted.none { it }
        return meant.take(MOST).joinToString("\n") { person ->
            val parts = listOfNotNull(
                person.phones.takeIf { it.isNotEmpty() && (every || wanted[0]) }?.let { say(greek, "phone ", "τηλέφωνο ") + it.joinToString(say(greek, " or ", " ή ")) },
                person.mails.takeIf { it.isNotEmpty() && (every || wanted[1]) }?.let { "email " + it.joinToString(", ") },
                birthday(person)?.takeIf { every || wanted[2] }?.let { say(greek, "birthday ", "γενέθλια ") + it },
            )
            val lacks = listOfNotNull(
                say(greek, "phone number", "τηλέφωνο").takeIf { wanted[0] && person.phones.isEmpty() },
                "email".takeIf { wanted[1] && person.mails.isEmpty() },
                say(greek, "birthday", "γενέθλια").takeIf { wanted[2] && person.birthday == null },
            )
            (if (meant.size > 1) "- " else "") + person.name + ": " + listOfNotNull(
                parts.takeIf { it.isNotEmpty() }?.joinToString("; "),
                lacks.takeIf { it.isNotEmpty() }?.let {
                    say(greek, "no ${it.joinToString(" or ")} is saved", (if (it.first() == "γενέθλια") "δεν έχει αποθηκευμένα " else "δεν έχει αποθηκευμένο ") + it.joinToString(" ή "))
                },
                say(greek, "nothing but the name is saved", "δεν έχει αποθηκευμένο τίποτα πέρα από το όνομα").takeIf { parts.isEmpty() && lacks.isEmpty() },
            ).joinToString("; ") + "."
        }
    }

    private companion object {
        const val MOST = 6
        const val AHEAD = 60L
    }
}

/** Reads what apps tell the owner at the top of the screen. */
class Notifications(
    /** Null in a copy of the app that was made without this tool, which then says so: see [Phone.leftOut]. */
    private val notices: Notices?,
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense() {
    override val name = "notifications"
    override val title = "Notifications" to "Ειδοποιήσεις"
    override val about = "reads the notifications that are on this phone right now, from apps like Viber, WhatsApp and email. Give the app, or the word all."
    override val shown = listOf("What notifications do I have?" to "all", "Έχω κάτι καινούργιο στο Viber;" to "Viber")
    override val personal = true

    /**
     * The phone has to let the app look as well, which its owner allows in the settings of the phone. What
     * has nothing to read has nothing to keep closed either.
     */
    override fun ready(): Boolean = notices == null || open() && notices.now() != null

    override val hints = beginnings("ειδοποιησ|notification|$APPS")

    /** Mail is asked about in many ways, and only some of them are about what has just come. */
    private val mail = beginnings("email|e-mail|mail")
    private val came = beginnings(
        "εχω|ηρθε|ηρθαν|πηρα|ελαβα|μου εστειλε|μου εγραψε|μου εστειλαν|νεο|νεα|καινουργι|κανενα|αδιαβαστ|τι λεει|ποιοσ μου|do i have|did i get|have i got|got|new|any|unread|who (?:wrote|sent|emailed)",
    )

    /** Whether an app is there, and how to open it, are other questions. */
    private val other = beginnings("εγκατεστημεν|εγκαταστ|κατεβασ|ανοιξε|στειλε|γραψε|installed|install|download|open|send|write")

    /** Also for the app that has something to say right now, whatever it is called. */
    override fun fits(task: String): Boolean {
        val flat = flat(task)
        if (other.containsMatchIn(flat) || general(flat)) return false
        if (notice.containsMatchIn(flat)) return mine(flat) || loose(task)
        // The name of an app alone is about the app: who founded it, whether it is safe. And mail is asked about in many ways.
        if ((hints.containsMatchIn(flat) || mail.containsMatchIn(flat)) && came.containsMatchIn(flat)) return true
        if (notices == null || !open()) return false
        val words = Names.words(task)
        return came.containsMatchIn(flat) && notices.now().orEmpty().any { flat(it.app).let { app -> app.length >= 4 && app in words } }
    }

    private val notice = beginnings("ειδοποιησ|notification")
    override val terms get() = listOf(came, mail, Days.vocabulary, more)
    private val more = beginnings("ολεσ|ολα|μηνυμα|message|κινητο|οθονη|πανω|εκκρεμ|all|pending|waiting|screen|phone|there|show|δειξε|διαβασε|read")

    /** Also with the names in it of the apps that have something to say. */
    override suspend fun certain(task: String): Boolean {
        val apps = if (notices != null && open()) notices.now().orEmpty().map { flat(it.app) } else emptyList()
        return left(task).all { it in apps }
    }

    override fun says(answer: String, found: String, task: String): Boolean = !found.contains("\n- ")

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        notices ?: return aside(
            greek, "This copy of AirMesh does not read notifications. The full copy of the app does.",
            "Αυτή η έκδοση του AirMesh δεν διαβάζει ειδοποιήσεις. Τις διαβάζει η πλήρης έκδοση της εφαρμογής.",
        )
        val today = clock().atZone(zone()).toLocalDate()
        val all = notices.now().orEmpty()
        val read = Flat(input)
        val flat = read.flat
        val words = Names.words(input)
        val apps = all.map { it.app }.distinct().filter { flat(it) in words }
        // An app that is asked about and says nothing is named by the task alone. Mail comes through many apps.
        val asked = known.find(flat)?.value
        val posted = mail.containsMatchIn(flat) && apps.isEmpty()
        val there = when {
            apps.isNotEmpty() -> all.filter { it.app in apps }
            posted -> all.filter { notice -> mailers.containsMatchIn(flat(notice.app)) }
            asked != null -> emptyList()
            else -> all
        }
        // From somebody, when the task names them: by what the notification says of who wrote.
        val source = if (apps.isEmpty() && asked == null) from.find(flat)?.let { read.cut(it.groups[1]!!.range) } else null
        val by = there.filter { Names.named(it.title, words) }.ifEmpty {
            source?.let { word -> there.filter { Names.about(word, it.app + " " + it.title + " " + it.text) } }.orEmpty()
        }
        val stranger = if (by.isEmpty()) Names.stranger(input) ?: source else null
        val shown = if (by.isNotEmpty()) by else if (stranger != null) emptyList() else there
        val from = listOfNotNull(
            when {
                apps.isNotEmpty() -> apps.joinToString(", ")
                posted -> "email"
                asked != null -> asked.replaceFirstChar { it.uppercase() }
                else -> null
            },
            by.takeIf { it.isNotEmpty() }?.map { it.title.trim() }?.distinct()?.joinToString(", "),
            stranger?.let { if (greek) "«$it»" else "\"$it\"" },
        ).takeIf { it.isNotEmpty() }?.joinToString(", ")
        val head = say(greek, "Notifications", "Ειδοποιήσεις") + (from?.let { say(greek, " from $it", " από $it") } ?: say(greek, " right now", " αυτή τη στιγμή"))
        if (shown.isEmpty()) return "$head: " + say(greek, "none.", "καμία.")
        return "$head (${shown.size}):\n" + shown.sortedByDescending { it.at }.take(MOST).joinToString("\n") { notice ->
            val moment = notice.at.atZone(zone())
            val day = if (moment.toLocalDate() == today) "" else Days.brief(moment.toLocalDate(), today, greek) + " "
            "- ${notice.app} · " + listOf(notice.title.trim(), notice.text.trim()).filter { it.isNotEmpty() }.joinToString(": ").let { clipped(it.replace(Regex("\\s+"), " "), LONGEST) } + " ($day${Days.hour(moment.toLocalTime())})"
        } + ((shown.size - MOST).takeIf { it > 0 }?.let { "\n" + say(greek, "And $it more.", "Και $it ακόμη.") }.orEmpty())
    }

    private companion object {
        const val MOST = 10
        const val LONGEST = 200
        const val APPS = "viber|whatsapp|messenger|instagram|telegram|signal|gmail|facebook|tiktok|outlook|discord|slack|teams"
        val known = beginnings(APPS)
        val mailers = beginnings("gmail|mail|outlook|email|e-mail|proton|yahoo|ταχυδρομ")

        /** "From the bank", "about the parcel". */
        val from = Regex("(?iu)(?<![\\p{L}])(?:απο|για|from|about) (?:τον |την |τη |το |τουσ |τισ |τα |the |my )?([\\p{L}]{3,30})")
    }
}
