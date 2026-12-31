package com.airmesh.tools

import com.airmesh.agents.Offer
import com.airmesh.agents.Prepared
import com.airmesh.agents.Preparing
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Whom a task means, among those that a phone knows by name. */
internal object Who {
    /** Whom people ring and write to without a name. */
    val kin = beginnings("μαμα|μανα|μπαμπα|μητερα|πατερα|γιαγια|παππου|αδερφ|αδελφ|γιατρ|αφεντικ|mom|mum|dad|grandma|grandpa")

    /**
     * Those of [all] that the [words] of a task name best. Whoever is named exactly comes before whoever is named
     * in another case, and that before a name which only begins alike: "τον Μάριο" is Μάριος and not Μαρία.
     */
    fun <T> best(all: List<T>, words: List<String>, name: (T) -> String): List<T> {
        val scored = all.map { it to score(name(it), words) }.filter { it.second > 0 }
        val top = scored.maxOfOrNull { it.second } ?: return emptyList()
        return scored.filter { it.second == top }.map { it.first }
    }

    private fun score(name: String, words: List<String>): Int = Names.words(name).filter { it.length >= 2 }.sumOf { part ->
        when {
            words.any { it == part || it.length >= 3 && Names.key(it) == Names.key(part) } -> EXACT
            words.any { it.length >= 3 && part.length >= 3 && (it.startsWith(part) || part.startsWith(it)) && kotlin.math.abs(it.length - part.length) <= 2 } -> CASE
            Names.named(part, words) -> ALIKE
            else -> 0
        }
    }

    private const val EXACT = 9
    private const val CASE = 6
    private const val ALIKE = 2

    /** A phone number as people write it: with a plus, with gaps, in brackets. */
    private val number = Regex("(?<![\\p{L}\\p{N}:.,/-])\\+?[0-9](?:[0-9 ()-]{1,20}[0-9])(?![\\p{L}\\p{N}]|[:.,/-][0-9])")

    /** A number that is written in pieces and is a day: 30-12-2026. */
    private val dated = Regex("^[0-9]{1,4}-[0-9]{1,2}-[0-9]{1,4}$")

    /** What stands in front of a number that something is sent to. */
    private val towards = Regex("(?iu)(?<![\\p{L}])(?:στο|στον|στα|προσ|το|to|number) $")

    /**
     * The phone number in [text], with at least three digits: 100 is one. A short one is written in one piece,
     * and where a task says other things as well, only what it is [led] to by a word is one: not the hundred
     * euros that a message is about.
     */
    fun number(text: String, led: Boolean = false): String? = number.findAll(text).firstOrNull { found ->
        val digits = found.value.count { it.isDigit() }
        digits in 3..15 && (digits >= 7 || found.value.all { it.isDigit() }) && !dated.matches(found.value) &&
            (!led || towards.containsMatchIn(flat(text.substring(0, found.range.first))))
    }?.value?.trim()

    /** Whether a number is one of a phone that is carried around, as those of Greece are written. Elsewhere nobody can tell. */
    fun mobile(number: String): Boolean = number.filter { it.isDigit() }.removePrefix("0030").let { if (it.length > 10) it.removePrefix("30") else it }.startsWith("69")

    val onMobile = beginnings("κινητο|mobile|cell")
    val onLandline = beginnings("σταθερο|σπιτι|landline|home")

    /** The number of [person] that a task which is read [flat] asks for. */
    fun pick(person: Person, flat: String, mobileFirst: Boolean = false): String? = when {
        onMobile.containsMatchIn(flat) || mobileFirst && !onLandline.containsMatchIn(flat) -> person.phones.firstOrNull { mobile(it) }
        onLandline.containsMatchIn(flat) -> person.phones.firstOrNull { !mobile(it) }
        else -> null
    } ?: person.phones.firstOrNull()
}

/**
 * Gets a call ready to somebody in the contacts, or to a number. The phone rings nobody by itself: the owner
 * taps, the dialler opens with the number in it, and they ring.
 */
class Dial(private val people: People?, private val open: () -> Boolean = { true }) : Sense(), Preparing {
    override val name = "dial"

    /** What it says is what it did, or what it wants to be told. No model says that again in words of its own. */
    override fun stands(found: String): Boolean = true
    override val title = "Call" to "Κλήση"
    override val about = "gets a phone call ready to somebody in the contacts of this phone, or to a number. Give the name or the number."
    override val shown = listOf("Call Maria." to "Maria", "Πάρε τηλέφωνο τη μαμά." to "μαμά")
    override val personal = true

    override fun ready(): Boolean = open()

    /** Only for whoever says so: who rang is another tool's to say. */
    override val hints = Regex("$^")

    override fun fits(task: String): Boolean = false

    private fun names(): List<String> = if (open() && people != null) people.names() else emptyList()

    private fun after(read: Flat, order: Orders.Given): String = read.text.substring(read.place(order.words.last + 1))

    /** "Πάρε τη…" is said of much that is taken. Of somebody who is rung where a name follows, or a number, or the word. */
    override fun does(task: String): Boolean {
        val read = Flat(task)
        val order = Orders.given(read.flat, Orders.Kind.CALL) ?: return false
        if (!taking.containsMatchIn(read.flat.substring(order.words.first, order.words.last + 1))) return true
        val rest = after(read, order)
        val flat = flat(rest)
        if (Who.number(rest) != null || phoning.containsMatchIn(flat) || Who.kin.containsMatchIn(flat)) return true
        // A tool that is closed has not looked whom the phone knows: a name is what is written like one, and it says that it is closed.
        if (!open()) return rest.trim().firstOrNull()?.isUpperCase() == true
        return Who.best(names(), words(rest)) { it }.isNotEmpty()
    }

    private fun words(rest: String): List<String> = Names.words(rest).filter { it !in fillers }

    override suspend fun use(input: String): String = prepare(input).text

    override suspend fun prepare(input: String): Prepared {
        val greek = isGreek(input)
        val read = Flat(input)
        val whom = say(greek, "Whom shall I call? Give me a name from your contacts, or a number.", "Ποιον να καλέσω; Πες μου ένα όνομα από τις επαφές σου ή έναν αριθμό.")
        val order = Orders.given(read.flat, Orders.Kind.CALL) ?: return Prepared(whom)
        val rest = after(read, order)
        val button = Said.button(greek)
        val how = say(greek, "the phone opens with the number in it, and you start the call.", "ανοίγει το τηλέφωνο με τον αριθμό γραμμένο, και την κλήση την ξεκινάς εσύ.")
        Who.number(rest)?.let { number ->
            return Prepared(say(greek, "A call to $number is ready. $button: $how", "Ετοίμασα την κλήση προς $number. $button: $how"), listOf(Offer(Offer.Kind.CALL, to = number)))
        }
        val words = words(rest)
        if (words.isEmpty()) return Prepared(whom)
        // As the task names them, without what only leads to the name: "τον Κώστα" is Κώστας.
        val named = rest.trim().trim('.', '!', ';', '?').split(' ').filter { it.isNotBlank() }.dropWhile { flat(it) in fillers }.dropLastWhile { flat(it) in fillers }
        val said = Said.quoted(named.joinToString(" ").ifEmpty { rest.trim() }, greek)
        val all = people?.all().orEmpty()
        val meant = Who.best(all, words) { it.name }
        if (meant.isEmpty()) {
            return Prepared(say(greek, "I found nobody like $said in the contacts of the phone. Give me the number.", "Δεν βρήκα $said στις επαφές του κινητού. Πες μου τον αριθμό."))
        }
        val reachable = meant.filter { it.phones.isNotEmpty() }
        if (reachable.isEmpty()) {
            return Prepared(say(greek, "${meant[0].name} has no phone number saved.", "Η επαφή ${meant[0].name} δεν έχει αποθηκευμένο τηλέφωνο."))
        }
        val offers = reachable.take(MOST).map { person -> Offer(Offer.Kind.CALL, to = Who.pick(person, read.flat)!!, name = person.name) }
        if (offers.size == 1) {
            val person = reachable[0]
            val others = (person.phones - offers[0].to).takeIf { it.isNotEmpty() }?.let { say(greek, " Their other number: ", " Έχει και άλλο αριθμό: ") + it.joinToString(", ") + "." }.orEmpty()
            return Prepared(
                say(greek, "A call to ${person.name}, ${offers[0].to}, is ready. $button: $how", "Ετοίμασα την κλήση προς ${person.name}, ${offers[0].to}. $button: $how") + others,
                offers,
            )
        }
        val more = (reachable.size - offers.size).takeIf { it > 0 }?.let { say(greek, " And $it more: say the surname as well.", " Και $it ακόμη: πες μου και το επώνυμο.") }.orEmpty()
        return Prepared(
            say(greek, "${reachable.size} contacts have that name: ", "${reachable.size} επαφές έχουν αυτό το όνομα: ") + offers.joinToString(", ") { "${it.name} (${it.to})" } + "." + more + " " +
                say(greek, "Tap the one you mean: $how", "Πάτησε αυτήν που εννοείς: $how"),
            offers,
        )
    }

    private companion object {
        const val MOST = 3
        val taking = Regex("(?iu)παρε(?:ισ)? (?:τον|την|τη|το)$")
        val phoning = beginnings("τηλεφωνο|στο κινητο|στο σταθερο|στο σπιτι")
        val fillers = setOf(
            "τηλεφωνο", "κινητο", "σταθερο", "σπιτι", "στο", "στη", "στην", "στον", "τον", "την", "τη", "το", "του", "τησ", "μου", "τωρα", "παρακαλω", "σε", "λιγο", "γρηγορα", "και", "ενα",
            "now", "please", "mobile", "cell", "landline", "home", "on", "the", "his", "her", "their", "my", "phone", "number", "at", "a", "quick", "up", "for", "me",
        )
    }
}

/** What a task wants written to somebody: to whom, and what. */
internal class Missive(
    /** The words that name whom it is for, read flat, and the same as the task writes them. */
    val who: List<String>,
    val written: String,
    val number: String?,
    val body: String,
    /** Whether the task says what it is to be about, and not what it is to say: that is for somebody to write who can. */
    val about: Boolean,
    val sms: Boolean,
    val mesh: Boolean,
    /** Another way of writing to somebody, which the task names. */
    val elsewhere: String?,
    /** Whether it is to be sent, and not only written. */
    val sending: Boolean,
    /** Whether the task has the word for it: a message, an SMS. */
    val noun: Boolean,
    /** Whether the task marks where what is to be said begins. */
    val marked: Boolean,
    /** Whether whom it is for is written as names are. */
    val capital: Boolean,
) {
    companion object {
        private const val E = "(?![\\p{L}\\p{N}_])"
        /** Not the colon of an hour: 7:30. */
        private val mark = Regex("(?iu)(?<=[\\p{L}]) ?:\\s*|:\\s+|\\s+(?:οτι|πωσ|that|saying(?: that)?|to say(?: that)?)$E\\s*|\\s*(?=[«“\"])")
        private val bidding = Regex("(?iu)\\s+(?:να|to)$E\\s*")
        private val telling = Regex("(?iu)(?<![\\p{L}])(?:πεσ|πεισ|tell)$E")
        private val word = Regex("[\\p{L}]+(?:['’][\\p{L}]+)?")
        private val towards = setOf("στον", "στην", "στη", "στο", "στουσ", "στισ", "σε", "προσ", "to")
        private val articles = setOf("τον", "την", "τη", "το", "τουσ", "τισ", "the", "my", "our")
        private val whose = setOf("τησ", "του", "των", "the")
        private val verbs = setOf("στειλε", "στειλεισ", "γραψε", "γραψεισ", "απαντησε", "απαντησεισ", "πεσ", "πεισ", "send", "write", "text", "message", "sms", "tell")
        private val sms = Regex("(?iu)(?<![\\p{L}])(?:sms|γραπτο μηνυμα|text message|text)$E")
        private val mesh = Regex("(?iu)(?<![\\p{L}])(?:airmesh|πλεγμα|mesh)$E")
        private val apps = Regex("(?iu)(?<![\\p{L}])(?:viber|whatsapp|messenger|telegram|signal|instagram|facebook|e-?mail|mail|gmail|discord|slack|skype)$E")
        /** Verbs for what is written and not yet sent: with "a message" behind them, that is a text for somebody to think of. */
        private val composing = setOf("γραψε", "γραψεισ", "ετοιμασε", "ετοιμασεισ", "συνταξε", "συνταξεισ", "write", "compose", "draft")
        private val acting = verbs + composing + setOf("reply")
        private val nouns = Regex("(?iu)(?<![\\p{L}])(?:μηνυμα|μηνυματακι|sms|απαντηση|message|text|reply|e-?mail|mail)$E")
        private val topic = Regex("(?iu)^[\\s,]*(?:για|σχετικα|ζητωντασ|ρωτωντασ|about|regarding|on the subject|asking|to ask)$E")

        /** Why something is written, in front of what is written: "να της πω ότι", "to tell him that". */
        private val purpose = Regex(
            "(?iu)^\\s*(?:(?:για να|να)\\s+(?:(?:της|τησ|του|τους|τουσ)\\s+)?(?:πω|πούμε|πουμε|γράψω|γραψω|ευχηθώ|ευχηθω|ευχηθούμε|ευχηθουμε)$E(?:\\s+(?:ότι|οτι|πως))?|" +
                "to\\s+(?:tell|let)\\s+(?:her|him|them)(?:\\s+know)?(?:\\s+that)?$E|to\\s+(?:say|wish\\s+(?:her|him|them))(?:\\s+that)?$E|" +
                // What somebody is to do: "text Anna to come at 8" says "come at 8".
                "to$E(?!\\s+(?:the|an?|my|his|her|our|their|your|this|that)$E)(?=\\s+[\\p{L}]))\\s*",
        )

        /** What stands between whom a message is for and what it says, and is neither. */
        private val between = Regex(
            "(?iu)^(?:[\\s,]*(?:(?:στο|στον|στην|στη|στα|με|μεσω|απο το|on|via|over|by|through|in|with|as)(?: το| the)? (?:airmesh|πλεγμα|mesh|sms|text|κινητο|τηλεφωνο|phone|viber|whatsapp|messenger|telegram|signal|instagram|facebook|e-?mail|mail|gmail|discord|slack|skype)|" +
                "(?:ενα[ν]? |μια |an? |the )?(?:γραπτο μηνυμα|μηνυματακι|μηνυμα|sms|text message|message|text|απαντηση|reply))$E)+[\\s,]*",
        )

        /** Words of such a task that are nobody's name. */
        private val none = (
            "στειλε στειλεισ γραψε γραψεισ ετοιμασε ετοιμασεισ συνταξε συνταξεισ απαντησε απαντησεισ πεσ πεισ send write compose draft text message sms tell reply " +
                "μηνυμα μηνυματακι γραπτο απαντηση airmesh mesh πλεγμα ενα εναν μια το τον την τη τησ του τουσ τισ μου μασ νεο και στο στον στην στη στουσ στισ σε προσ μεσω απο με οτι πωσ να " +
                "a an the new to on in via over through with by me us my please παρακαλω μπορεισ μπορουσεσ θελω ηθελα θα ρε φιλε συ ελα λοιπον οκ ok okay hey ει μηπωσ can could would will you i want need like " +
                "τωρα now γρηγορα quick quickly κινητο phone viber whatsapp messenger telegram signal instagram facebook email mail gmail discord slack skype that saying say " +
                "let him her them know come go bring wish ask remind αμεσωσ λιγο " +
                "για σχετικα about regarding τα των ολουσ ολεσ everyone everybody all"
            ).split(' ').toSet()

        /**
         * What a task wants written, if it begins by ordering that. Whether a word is part of a name that the phone
         * knows, [known] says: a name ends where the words go on that are no name.
         */
        fun read(input: String, known: (String) -> Boolean): Missive? {
            val read = Flat(input)
            val flat = read.flat
            val order = Orders.given(flat, Orders.Kind.SEND) ?: return null
            val from = order.words.first
            val tells = telling.containsMatchIn(flat.substring(from, order.words.last + 1))
            // Where what is to be said begins, where the task marks that.
            val marker = listOfNotNull(mark.find(flat, from), if (tells) bidding.find(flat, order.words.last) else null).minByOrNull { it.range.first }
            val headEnd = marker?.range?.first ?: flat.length
            val head = flat.substring(from, headEnd)
            val number = Who.number(read.text.substring(read.place(from), read.place(headEnd)), led = true)

            // Whom it is for: what follows "to", or else the first word that is nothing else.
            val words = word.findAll(head).toList()
            fun name(at: Int) = words[at].value !in none
            val led = words.indices.firstOrNull { at ->
                name(at) && (at >= 1 && words[at - 1].value in towards || at >= 2 && words[at - 1].value in articles && words[at - 2].value in towards)
            }
            // Or what stands right behind the verb: "text Maria", "στείλε της Μαρίας".
            fun verb(at: Int) = at >= 0 && words[at].value in verbs
            val direct = words.indices.firstOrNull { at -> name(at) && (verb(at - 1) || at >= 2 && words[at - 1].value in whose && verb(at - 2)) }
            // "Send Bob a message to let him know": who stands behind the verb is known, and what follows "to" is nobody.
            val first = when {
                number != null -> null
                led != null && direct != null && direct < led && known(words[direct].value) && !known(words[led].value) -> direct
                else -> led ?: direct
            }
            var last = first
            fun capital(at: Int) = read.cut(from + words[at].range.first..from + words[at].range.last).first().isUpperCase()
            if (first != null) {
                // Greek puts whose something is in front of it: "στη Μαρία", and a second name goes on from there.
                while (last!! + 1 < words.size && name(last + 1) && words[last + 1].range.first - words[last].range.last <= 2 && (known(words[last + 1].value) || capital(last + 1) && marker != null)) last++
            }
            val who = if (first == null) emptyList() else (first..last!!).map { words[it].value }
            val written = if (first == null) "" else read.cut(from + words[first].range.first..from + words[last!!].range.last)
            val whoEnd = if (first == null) null else from + words[last!!].range.last + 1

            val noun = nouns.find(head)

            // What it says: after the mark, or after the name where nothing marks it.
            var about = false
            val body = when {
                marker != null -> read.text.substring(read.place(marker.range.last + 1)).let { said -> if (tells && bidding.matches(marker.value) && !isGreek(marker.value)) said else if (tells && bidding.matches(marker.value)) "να $said" else said }
                whoEnd != null -> {
                    val rest = flat.substring(whoEnd)
                    val skipped = between.find(rest)?.value?.length ?: 0
                    about = topic.containsMatchIn(rest.substring(skipped))
                    read.text.substring(read.place(whoEnd + skipped))
                }
                else -> {
                    // For nobody yet. What it is to be about is still no words for it.
                    about = topic.containsMatchIn(flat.substring(minOf(flat.length, order.words.last + 1)))
                    ""
                }
            }
            return Missive(
                who = who,
                written = written,
                number = number,
                // What it is to be about is no words for it yet. And "to tell her that" is not among what she is told.
                body = if (about) "" else Said.sentence(body.replace(purpose, ""), untied = false),
                about = about,
                sms = sms.containsMatchIn(head),
                mesh = mesh.containsMatchIn(head),
                elsewhere = apps.find(head)?.let { read.cut(from + it.range.first..from + it.range.last) },
                sending = noun == null || words.firstOrNull { it.value in acting }?.value !in composing,
                noun = noun != null,
                marked = marker != null,
                capital = first != null && from + words[first].range.first > 0 && capital(first),
            )
        }
    }
}

/**
 * Gets a text message ready. The app sends none: the owner taps, the messages of the phone open with the
 * number and the words in them, and they send it, or change it first, or leave it.
 */
class Compose(private val people: People?, private val open: () -> Boolean = { true }) : Sense(), Preparing {
    override val name = "text"
    override fun stands(found: String): Boolean = true
    override val title = "New SMS" to "Νέο SMS"
    override val about = "gets a text message (SMS) ready to somebody in the contacts of this phone, or to a number. Give who it is for and what it says."
    override val shown = listOf("Send an SMS to Maria: I am running late." to "Maria: I am running late", "Στείλε SMS στη μαμά ότι έρχομαι." to "μαμά: έρχομαι")
    override val personal = true

    override fun ready(): Boolean = open()

    /** Only for whoever says so: what was written is another tool's to read. */
    override val hints = Regex("$^")

    override fun fits(task: String): Boolean = false

    private fun names(): List<String> = if (open() && people != null) people.names() else emptyList()

    private fun known(word: String): Boolean = Names.known(word, names())

    /**
     * Whether a task wants a text message: it says SMS, or gives a number, or names somebody whose number the
     * phone has. A message to somebody that AirMesh knows and the phone does not is not one.
     */
    internal fun takes(task: String): Boolean {
        val missive = Missive.read(task, ::known) ?: return false
        if (missive.mesh || missive.elsewhere != null) return false
        // What is only to be written about something, somebody writes who can. What is to be sent is got ready, without words.
        if (missive.about && !missive.sending) return false
        if (missive.sms || missive.number != null) return true
        return missive.who.isNotEmpty() && Who.best(names(), missive.who) { it }.isNotEmpty()
    }

    override fun does(task: String): Boolean = takes(task)

    override suspend fun use(input: String): String = prepare(input).text

    override suspend fun prepare(input: String): Prepared {
        val greek = isGreek(input)
        val whom = say(greek, "Whom is the SMS for? Give me a name from your contacts, or a number.", "Σε ποιον να πάει το SMS; Πες μου ένα όνομα από τις επαφές σου ή έναν αριθμό.")
        val missive = Missive.read(input, ::known) ?: return Prepared(whom)
        val button = Said.button(greek)
        val how = if (missive.body.isEmpty()) {
            say(greek, "the messages of the phone open, you write it there, and you send it.", "ανοίγουν τα μηνύματα του κινητού, γράφεις εκεί το κείμενο, και το στέλνεις εσύ.")
        } else {
            say(
                greek,
                "the messages of the phone open with it written, you change it if you like, and you send it.",
                "ανοίγουν τα μηνύματα του κινητού με το κείμενο γραμμένο, το αλλάζεις αν θέλεις, και το στέλνεις εσύ.",
            )
        }
        val says = when {
            missive.about -> say(greek, ", with nothing written yet: you said what it is about, and not what it says", ", χωρίς κείμενο ακόμη: μου είπες για τι είναι, όχι τι να γράφει")
            missive.body.isEmpty() -> say(greek, ", with nothing written yet", ", χωρίς κείμενο ακόμη")
            else -> ": " + Said.quoted(clipped(missive.body, SHOWN), greek)
        }
        val stop = Said.stop(says)
        missive.number?.let { number ->
            return Prepared(say(greek, "An SMS to $number is ready$says$stop $button: $how", "Ετοίμασα SMS προς $number$says$stop $button: $how"), listOf(Offer(Offer.Kind.SMS, to = number, text = missive.body)))
        }
        if (missive.who.isEmpty()) return Prepared(whom)
        val said = Said.quoted(missive.written, greek)
        val meant = Who.best(people?.all().orEmpty(), missive.who) { it.name }
        if (meant.isEmpty()) {
            return Prepared(say(greek, "I found nobody like $said in the contacts of the phone. Give me the number.", "Δεν βρήκα $said στις επαφές του κινητού. Πες μου τον αριθμό."))
        }
        val reachable = meant.filter { it.phones.isNotEmpty() }
        if (reachable.isEmpty()) {
            return Prepared(say(greek, "${meant[0].name} has no phone number saved.", "Η επαφή ${meant[0].name} δεν έχει αποθηκευμένο τηλέφωνο."))
        }
        val flat = flat(input)
        val offers = reachable.take(MOST).map { person -> Offer(Offer.Kind.SMS, to = Who.pick(person, flat, mobileFirst = true)!!, name = person.name, text = missive.body) }
        if (offers.size == 1) {
            return Prepared(
                say(greek, "An SMS to ${offers[0].name}, ${offers[0].to}, is ready$says$stop $button: $how", "Ετοίμασα SMS προς ${offers[0].name}, ${offers[0].to}$says$stop $button: $how"),
                offers,
            )
        }
        return Prepared(
            say(greek, "${reachable.size} contacts have that name: ", "${reachable.size} επαφές έχουν αυτό το όνομα: ") + offers.joinToString(", ") { "${it.name} (${it.to})" } + ". " +
                say(greek, "The SMS is ready$says$stop Tap the one you mean: $how", "Το SMS είναι έτοιμο$says$stop Πάτησε αυτήν που εννοείς: $how"),
            offers,
        )
    }

    private companion object {
        const val MOST = 3
        const val SHOWN = 300
    }
}

/**
 * Gets a message ready to somebody that the owner writes to over AirMesh. They tap, the conversation opens
 * with the words in it, and they send it themselves.
 */
class MeshMessage(
    private val mates: Mates,
    private val open: () -> Boolean = { true },
    /** Whether a task is one for a text message of the phone, as far as that shows. */
    private val texted: (String) -> Boolean = { false },
) : Sense(), Preparing {
    override val name = "message"
    override fun stands(found: String): Boolean = true
    override val title = "Message in AirMesh" to "Μήνυμα στο AirMesh"
    override val about = "gets a message ready to somebody the owner of this phone writes to over AirMesh. Give who it is for and what it says."
    override val shown = listOf("Send Bob a message on AirMesh: I am on my way." to "Bob: I am on my way", "Στείλε μήνυμα στον Κώστα στο AirMesh ότι θα αργήσω." to "Κώστας: θα αργήσω")
    override val personal = true

    override fun ready(): Boolean = open()

    /** Only for whoever says so: what was written is another tool's to read. */
    override val hints = Regex("$^")

    override fun fits(task: String): Boolean = false

    private fun names(): List<String> = if (open()) mates.all().map { it.name } else emptyList()

    private fun known(word: String): Boolean = Names.known(word, names())

    override fun does(task: String): Boolean {
        val missive = Missive.read(task, ::known) ?: return false
        if (missive.about && !missive.sending) return false
        if (missive.mesh) return true
        // What is to be sent somewhere that the agent does not write to is said here: a model says that it was sent.
        // What is only to be written for there, an email say, somebody writes who can.
        if (missive.elsewhere != null) return missive.sending
        if (missive.sms || missive.number != null) return false
        if (missive.who.isEmpty()) return missive.sending && missive.noun
        if (Who.best(names(), missive.who) { it }.isNotEmpty()) return true
        if (texted(task)) return false
        // To somebody that nobody knows: where it is to be sent, in so many words or to a name with what to say.
        // What is only to be written, somebody writes who can.
        return missive.sending && (missive.noun || missive.marked && (missive.capital || missive.who.any { Who.kin.containsMatchIn(it) }))
    }

    override suspend fun use(input: String): String = prepare(input).text

    override suspend fun prepare(input: String): Prepared {
        val greek = isGreek(input)
        val whom = say(greek, "Whom is the message for? Give me the name of somebody you write to over AirMesh.", "Σε ποιον να πάει το μήνυμα; Πες μου το όνομα κάποιου που του γράφεις στο AirMesh.")
        val missive = Missive.read(input, ::known) ?: return Prepared(whom)
        missive.elsewhere?.takeIf { !missive.mesh }?.let { app ->
            return Prepared(
                say(
                    greek,
                    "I cannot send anything through $app. I can get a message ready on AirMesh, or an SMS if you say so.",
                    "Μέσω $app δεν μπορώ να στείλω. Μπορώ να ετοιμάσω μήνυμα στο AirMesh, ή SMS αν μου το πεις.",
                ),
            )
        }
        if (missive.who.isEmpty()) return Prepared(whom)
        val all = mates.all()
        val meant = Who.best(all, missive.who) { it.name }
        val said = Said.quoted(missive.written, greek)
        if (meant.isEmpty()) {
            val have = if (all.isEmpty()) say(greek, "You have no contacts on AirMesh yet.", "Δεν έχεις ακόμη επαφές στο AirMesh.")
            else say(greek, "Your contacts there: ", "Οι επαφές σου εκεί: ") + all.take(LISTED).joinToString(", ") { it.name } + (if (all.size > LISTED) "…" else ".")
            return Prepared(
                say(greek, "I found nobody like $said among your contacts on AirMesh. ", "Δεν βρήκα $said στις επαφές σου στο AirMesh. ") + have + " " +
                    say(greek, "For a text message of the phone, say \"send an SMS to…\".", "Για μήνυμα από το κινητό, πες «στείλε SMS στον…»."),
            )
        }
        val button = Said.button(greek)
        val how = if (missive.body.isEmpty()) say(greek, "the conversation opens, you write it there, and you send it.", "ανοίγει η συνομιλία, γράφεις εκεί το κείμενο, και το στέλνεις εσύ.")
        else say(greek, "the conversation opens with it written, and you send it.", "ανοίγει η συνομιλία με το κείμενο γραμμένο, και το στέλνεις εσύ.")
        val says = when {
            missive.about -> say(greek, ", with nothing written yet: you said what it is about, and not what it says", ", χωρίς κείμενο ακόμη: μου είπες για τι είναι, όχι τι να γράφει")
            missive.body.isEmpty() -> say(greek, ", with nothing written yet", ", χωρίς κείμενο ακόμη")
            else -> ": " + Said.quoted(clipped(missive.body, SHOWN), greek)
        }
        val stop = Said.stop(says)
        val offers = meant.take(MOST).map { Offer(Offer.Kind.MESSAGE, to = it.id, name = it.name, text = missive.body) }
        if (offers.size == 1) {
            return Prepared(say(greek, "A message to ${offers[0].name} on AirMesh is ready$says$stop $button: $how", "Ετοίμασα μήνυμα στο AirMesh προς ${offers[0].name}$says$stop $button: $how"), offers)
        }
        return Prepared(
            say(greek, "${meant.size} of your contacts on AirMesh have that name: ", "${meant.size} επαφές σου στο AirMesh έχουν αυτό το όνομα: ") + offers.joinToString(", ") { it.name } + ". " +
                say(greek, "The message is ready$says$stop Tap the one you mean: $how", "Το μήνυμα είναι έτοιμο$says$stop Πάτησε αυτήν που εννοείς: $how"),
            offers,
        )
    }

    private companion object {
        const val MOST = 3
        const val SHOWN = 300
        const val LISTED = 8
    }
}

/**
 * Gets an entry ready for the calendar. The app writes into no calendar: the owner taps, the calendar of
 * the phone opens with everything filled in, and they save it.
 */
class Appointment(
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense(), Preparing {
    override val name = "event"
    override fun stands(found: String): Boolean = true
    override val title = "New calendar entry" to "Νέο γεγονός στο ημερολόγιο"
    override val about = "gets an entry ready for the calendar of this phone. Give what it is and when."
    override val shown = listOf("Add dentist to my calendar tomorrow at 10." to "dentist, tomorrow 10:00", "Βάλε στο ημερολόγιο γυμναστήριο την Παρασκευή στις 6." to "γυμναστήριο, Παρασκευή 18:00")
    override val personal = true

    override fun ready(): Boolean = open()

    /** Only for whoever says so: what is in the calendar is another tool's to read. */
    override val hints = Regex("$^")

    override fun fits(task: String): Boolean = false

    override fun does(task: String): Boolean = Orders.given(flat(task), Orders.Kind.DIARY) != null

    /** "Note in my calendar that…" is kept there, and not among the notes. */
    override fun keeps(flat: String): Boolean = Orders.diary(flat)

    override suspend fun use(input: String): String = prepare(input).text

    override suspend fun prepare(input: String): Prepared {
        val greek = isGreek(input)
        val read = Flat(input)
        val flat = read.flat
        val from = Orders.given(flat, Orders.Kind.DIARY)?.words?.first ?: 0
        val begun = (verb.matchAt(flat, from) ?: noting.find(flat))?.range
            ?: return Prepared(say(greek, "Tell me what to put in the calendar, and when.", "Πες μου τι να βάλω στο ημερολόγιο, και πότε."))
        val zone = zone()
        val now = clock().atZone(zone)
        val moment = Moments.find(input, now, Moments.Lean.DAYTIME, spans = true)
        val span = Moments.span(flat)
        // How long it takes, where the task says: "for two hours". Not what says when it begins: "in two hours".
        val length = Lengths.all(flat).firstOrNull { length -> span == null || length.range.first > span.range.last || length.range.last < span.range.first }
        val lasting = length?.let { found -> lasts.findAll(flat).firstOrNull { it.range.last + 1 == found.range.first }?.let { it.range.first..found.range.last } ?: found.range }
        // Until when, where the task says: "from ten until twelve".
        val hours = Hours.all(flat)
        val begins = moment?.said
        val ends = moment?.until
            ?: begins?.let { first -> hours.firstOrNull { it.range.first > first.range.last && flat.substring(first.range.last + 1, it.range.first).isBlank() && until.containsMatchIn(flat.substring(it.range.first, it.range.last + 1)) } }
        // Several days, where the task says from which day of the month: "10 με 12 Ιανουαρίου".
        val last = Days.placed(input, now.toLocalDate()).firstOrNull { it.span.single }
        val since = last?.takeIf { flat.getOrNull(it.range.first)?.isDigit() == true }?.let { day ->
            sinceDay.find(flat.substring(0, day.range.first))?.let { match ->
                match.groupValues[1].toIntOrNull()?.takeIf { it in 1 until day.span.from.dayOfMonth }?.let { number -> day.span.from.withDayOfMonth(number) to match.range.first..day.range.last }
            }
        }
        val gone = listOfNotNull(begun, lasting, ends?.range, since?.second) + moment?.ranges.orEmpty() + inDiary.findAll(flat).map { it.range }
        val title = clipped(Said.sentence(Said.sentence(Said.without(read, gone)).replace(having, "").replace(article, "")), LONGEST)
        if (title.isEmpty()) return Prepared(say(greek, "What shall the entry be called?", "Πώς να το γράψω στο ημερολόγιο; Πες μου τι είναι."))
        moment ?: return Prepared(say(greek, "When is it? Say for example \"tomorrow at 10\".", "Πότε είναι; Πες για παράδειγμα «αύριο στις 10»."))
        val button = Said.button(greek)
        val how = say(greek, "the calendar of the phone opens with everything filled in, and you save it.", "ανοίγει το ημερολόγιο του κινητού με τα στοιχεία συμπληρωμένα, και το αποθηκεύεις εσύ.")
        val today = now.toLocalDate()
        val named = Said.quoted(title, greek)
        // A day and nothing else is the whole of it. A part of the day is an hour, as near as it was said.
        if (!moment.timed && Hours.part(flat) == null) {
            val day = moment.at.toLocalDate()
            if (since != null) {
                val first = since.first
                val start = first.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                val days = java.time.temporal.ChronoUnit.DAYS.between(first, day) + 1
                return Prepared(
                    say(
                        greek,
                        "Ready for the calendar: $named, from ${Days.told(first, today, false)} to ${Days.told(day, today, false)}, $days days. $button: $how",
                        "Ετοίμασα για το ημερολόγιο: $named, από ${Days.told(first, today, true)} έως ${Days.told(day, today, true)}, $days μέρες. $button: $how",
                    ),
                    listOf(Offer(Offer.Kind.EVENT, text = title, from = start, until = start + days * DAY, whole = true)),
                )
            }
            val start = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            return Prepared(
                say(greek, "Ready for the calendar: $named, ${Days.told(day, today, false)}, all day. $button: $how", "Ετοίμασα για το ημερολόγιο: $named, ${Days.told(day, today, true)}, όλη μέρα. $button: $how"),
                listOf(Offer(Offer.Kind.EVENT, text = title, from = start, until = start + DAY, whole = true)),
            )
        }
        val start = moment.at
        val end = when {
            ends != null -> {
                val time = when {
                    ends.late != null -> Hours.of(ends, ends.late)
                    ends.sure -> java.time.LocalTime.of(ends.hour, ends.minute)
                    // The same half of the day as it begins in, or the next.
                    else -> Hours.of(ends, false).let { early -> if (early.isAfter(start.toLocalTime())) early else Hours.of(ends, true) }
                }
                start.toLocalDate().atTime(time).atZone(zone).let { if (it.isAfter(start)) it else it.plusDays(1) }
            }
            length != null && length.seconds in 60..DAY / 1_000 -> start.plusSeconds(length.seconds)
            else -> start.plusHours(1)
        }
        val told = Moments.told(start, now, greek) + "–" + Days.hour(end.toLocalTime())
        return Prepared(
            listOfNotNull(
                say(greek, "Ready for the calendar: $named, $told. $button: $how", "Ετοίμασα για το ημερολόγιο: $named, $told. $button: $how"),
                say(
                    greek,
                    "If you meant ${Days.hour(start.toLocalTime().plusHours(12))}, change the hour there before you save.",
                    "Αν εννοούσες ${Days.hour(start.toLocalTime().plusHours(12))}, άλλαξε την ώρα εκεί πριν το αποθηκεύσεις.",
                ).takeIf { moment.guessed },
                say(
                    greek,
                    "You named no hour, so it is set for ${Days.hour(start.toLocalTime())}. You can change it there.",
                    "Δεν είπες ώρα, οπότε έβαλα ${Days.hour(start.toLocalTime())}. Την αλλάζεις εκεί αν θέλεις.",
                ).takeIf { !moment.timed },
            ).joinToString(" "),
            listOf(Offer(Offer.Kind.EVENT, text = title, from = start.toInstant().toEpochMilli(), until = end.toInstant().toEpochMilli())),
        )
    }

    private companion object {
        const val LONGEST = 120
        const val DAY = 86_400_000L
        private const val E = "(?![\\p{L}\\p{N}_])"
        val verb = Regex(
            "(?iu)" + Orders.BEGIN + "(?:βαλε(?:ισ)?|προσθεσε(?:ισ)?|γραψε(?:ισ)?|καταχωρ[ηι]σε(?:ισ)?|περασε(?:ισ)?|φτιαξε(?:ισ)?|δημιουργησε(?:ισ)?|κανονισε(?:ισ)?|προγραμματισε(?:ισ)?|κλεισε(?:ισ)?|" +
                "add|put|schedule|create|make|book|set up|plan|enter|new|νεο|νεα)(?: μου| me)?$E(?: (?:ενα[ν]? |μια |an? |the |another |νεο |νεα |new )*(?:γεγονοσ|εκδηλωση|καταχωρηση|event|calendar entry)$E)?",
        )
        val noting = Regex(
            "(?iu)^$POLITE(?:θυμησου|να θυμασαι|σημειωσε|σημειωσεισ|κρατα σημειωση|κρατησε σημειωση|remember|make a note|take a note|note that|note down|note|write down|please note)$E",
        )
        val inDiary = Regex("(?iu)(?<![\\p{L}])(?:στο|σ?το|to|in|on|into) (?:my |the )?(?:ημερολογιο|calendar|diary|agenda)(?: μου)?$E")
        val lasts = Regex("(?iu)(?<![\\p{L}])(?:για|διαρκειασ|που κραταει|που θα κρατησει|for|lasting) ")
        val until = Regex("(?iu)^(?:μεχρι|ωσ|until|till|by)$E")

        /** The day of the month that several days begin on, in front of the one that they end on: "από 10 έως", "3-". */
        val sinceDay = Regex("(?iu)(?<![\\p{L}\\p{N}_:./-])(?:(?:απο|from) (?:τισ |τη[ν]? |the )?)?([0-9]{1,2})(?:η|st|nd|rd|th)? ?(?:-|–|με|εωσ|ωσ|μεχρι|to|until|till|through) ?(?:τισ |τη[ν]? |the )?$")

        /** "A meeting with Bob" is called "Meeting with Bob". */
        val article = Regex("(?iu)^(?:an?|the|ένα|ενα|έναν|εναν|μια|μία)(?![\\p{L}\\p{N}_])\\s+(?=[\\p{L}\\p{N}])")

        /** "That I have the dentist": what the entry is, is the dentist. */
        val having = Regex("(?iu)^(?:έχω|εχω|έχουμε|εχουμε|i have|we have|i've got|με τίτλο|με τιτλο|called|titled|named)(?![\\p{L}\\p{N}_])\\s*")
    }
}

/**
 * Opens an app, and the page of the settings for what no app may switch: the owner taps, and it opens. The
 * agent says so instead of saying that the Wi-Fi is off now, which a model that is asked does.
 */
class Launch(private val programs: Programs?, private val open: () -> Boolean = { true }) : Sense(), Preparing {
    override val name = "open"
    override fun stands(found: String): Boolean = true
    override val title = "Open an app" to "Άνοιγμα εφαρμογής"
    override val about = "gets an app of this phone ready to be opened, or the settings of its Wi-Fi, Bluetooth and the like. Give the name of the app."
    override val shown = listOf("Open the camera app." to "camera", "Άνοιξε την εφαρμογή Χάρτες." to "Χάρτες")
    override val personal = true

    override fun ready(): Boolean = open()

    /** Only for whoever says so: which apps there are is another tool's to say. */
    override val hints = Regex("$^")

    override fun does(task: String): Boolean = Orders.given(flat(task), Orders.Kind.SWITCH) != null

    /** For whoever says "open" and then names an app: one that is on the phone, or something that is written as apps are. */
    override fun fits(task: String): Boolean {
        val read = Flat(task)
        val verb = opening.find(read.flat) ?: return false
        val rest = read.flat.substring(verb.range.last + 1)
        if (app.containsMatchIn(rest) || settings.containsMatchIn(rest)) return true
        val words = words(rest)
        if (words.isEmpty() || words.size > LONGEST_NAME) return false
        if (open() && found(words).isNotEmpty()) return true
        // The name of an app that this phone does not have: its owner is told so, and nothing is made up.
        val written = read.text.substring(read.place(verb.range.last + 1)).trim()
        return words.size <= 2 && written.split(' ').lastOrNull { it.any(Char::isLetter) }?.let { it.first().isUpperCase() && it.all { char -> char.code < 128 } } == true
    }

    /** Whoever says "open" and names an app wants it opened. */
    override suspend fun certain(task: String): Boolean = true

    private fun words(rest: String): List<String> = Names.words(rest).filter { it !in fillers }

    /** The apps that those [words] name: by their whole name first, then by what they are called in the other language, then by a part. */
    private fun found(words: List<String>): List<Program> {
        val all = programs?.installed().orEmpty().distinctBy { it.id }
        val said = words.joinToString(" ")
        all.filter { flat(it.name) == said }.takeIf { it.isNotEmpty() }?.let { return it }
        alike.firstOrNull { said in it }?.let { group -> all.filter { flat(it.name) in group }.takeIf { it.isNotEmpty() }?.let { return it } }
        fun parts(program: Program) = Names.words(program.name)
        all.filter { program -> parts(program).let { parts -> parts.isNotEmpty() && parts.all { it in words } } }.takeIf { it.isNotEmpty() }?.let { found ->
            return found.sortedByDescending { it.name.length }.take(1)
        }
        all.filter { program -> parts(program).let { parts -> words.all { it in parts } } }.takeIf { it.isNotEmpty() }?.let { return it }
        // In another case: "τον περιηγητή".
        return all.filter { program -> parts(program).let { parts -> parts.size == words.size && parts.indices.all { Names.named(parts[it], listOf(words[it])) } } }
    }

    override suspend fun use(input: String): String = prepare(input).text

    override suspend fun prepare(input: String): Prepared {
        val greek = isGreek(input)
        val read = Flat(input)
        val flat = read.flat
        val button = Said.button(greek)
        Orders.given(flat, Orders.Kind.SWITCH)?.let { order ->
            val words = flat.substring(order.words.first, order.words.last + 1)
            val (panel, english, inGreek) = panels.firstOrNull { it.first.containsMatchIn(words) }?.second ?: Triple("settings", "that", "αυτό")
            return Prepared(
                say(
                    greek,
                    "I cannot switch $english: Android lets no app do that. $button and its settings open, where you switch it yourself.",
                    "Δεν μπορώ να αλλάξω $inGreek: το Android δεν το επιτρέπει σε καμία εφαρμογή. $button και θα ανοίξουν οι ρυθμίσεις του, για να το κάνεις εσύ.",
                ),
                listOf(Offer(Offer.Kind.PANEL, to = panel)),
            )
        }
        val which = say(greek, "Which app shall I open?", "Ποια εφαρμογή να ανοίξω;")
        val verb = opening.find(flat) ?: return Prepared(which)
        val rest = read.text.substring(read.place(verb.range.last + 1))
        val about = flat(rest)
        val words = words(app.replace(about, " "))
        if (words.isEmpty()) return Prepared(which)
        // "The settings of the Wi-Fi" are a page of the settings, and not the app that is called so.
        val page = if (settings.containsMatchIn(about)) (panels + pages).firstOrNull { it.first.containsMatchIn(about) }?.second else null
        if (page != null) {
            val (panel, english, inGreek) = page
            return Prepared(
                say(greek, "The settings for $english are ready. $button and they open.", "Οι ρυθμίσεις για $inGreek είναι έτοιμες. $button και θα ανοίξουν."),
                listOf(Offer(Offer.Kind.PANEL, to = panel)),
            )
        }
        val found = found(words)
        if (found.isEmpty() && settings.containsMatchIn(about)) {
            // The settings are there on a phone that lists no app for them. Of what else was named, no page is known.
            val ready = say(greek, "The settings of the phone are ready. $button and they open.", "Οι ρυθμίσεις του κινητού είναι έτοιμες. $button και θα ανοίξουν.")
            val only = words.all { it in whole }
            return Prepared(
                if (only) ready else say(greek, "I know no page of the settings for just that. ", "Δεν ξέρω σελίδα των ρυθμίσεων ειδικά γι' αυτό. ") + ready,
                listOf(Offer(Offer.Kind.PANEL, to = "settings")),
            )
        }
        if (found.isEmpty()) {
            // As it was written: "YouTube".
            val written = rest.trim().trim('.', '!', ';', '?').split(' ').filter { it.isNotBlank() && flat(it) !in fillers && flat(it) !in setOf("εφαρμογη", "προγραμμα") }
            val said = Said.quoted(written.joinToString(" ").ifEmpty { words.joinToString(" ") }, greek)
            return Prepared(say(greek, "I found no app called $said on this phone.", "Δεν βρήκα εφαρμογή με όνομα $said στο κινητό."))
        }
        val offers = found.take(MOST).map { Offer(Offer.Kind.APP, to = it.id, name = it.name) }
        if (offers.size == 1) {
            val named = Said.quoted(offers[0].name, greek)
            return Prepared(say(greek, "The app $named is ready. $button and it opens.", "Η εφαρμογή $named είναι έτοιμη. $button και θα ανοίξει."), offers)
        }
        return Prepared(
            say(greek, "${found.size} apps are called like that: ", "${found.size} εφαρμογές λέγονται έτσι: ") + offers.joinToString(", ") { it.name } + ". " +
                say(greek, "Tap the one you mean.", "Πάτησε αυτήν που εννοείς."),
            offers,
        )
    }

    private companion object {
        const val MOST = 3
        const val LONGEST_NAME = 4
        private const val E = "(?![\\p{L}\\p{N}_])"
        val opening = Regex("(?iu)^" + Orders.BEGIN + "(?:ανοιξε(?:ισ)?|ξεκινα|ξεκινησε(?:ισ)?|εκκινησε(?:ισ)?|τρεξε(?:ισ)?|μπεσ|open|launch|start|run)(?: μου| up)?$E")
        val app = Regex("(?iu)(?<![\\p{L}])(?:τη[ν]? εφαρμογη|το app|το προγραμμα|the app|app|application|εφαρμογη)$E")
        val settings = Regex("(?iu)(?<![\\p{L}])(?:ρυθμισεισ|settings)$E")

        /** What is said of the settings as a whole. */
        val whole = setOf("ρυθμισεισ", "settings", "κινητου", "τηλεφωνου", "συσκευησ", "συστηματοσ", "γενικεσ", "phone", "device", "system", "android", "of", "general")
        val fillers = setOf(
            "το", "τον", "την", "τη", "τα", "τισ", "τουσ", "του", "τησ", "στο", "στη", "στην", "στον", "μου", "σου", "λιγο", "τωρα", "παρακαλω", "σε", "ξανα", "για", "μενα",
            "the", "my", "a", "an", "please", "now", "up", "for", "me", "again", "app", "application",
        )

        /** What an app is called in Greek and in English, where phones differ. */
        val alike: List<Set<String>> = listOf(
            "καμερα|φωτογραφικη|φωτογραφικη μηχανη|camera", "ρολοι|clock", "ρυθμισεισ|settings", "χαρτεσ|maps|google maps|χαρτεσ google", "αριθμομηχανη|κομπιουτερακι|calculator",
            "ημερολογιο|calendar|google calendar|ημερολογιο google", "επαφεσ|contacts", "τηλεφωνο|phone|dialer", "μηνυματα|messages|sms", "φωτογραφιεσ|photos|gallery|συλλογη|google photos",
            "αρχεια|files|file manager|τα αρχεια μου|my files", "email|e-mail|mail|gmail|αλληλογραφια", "browser|chrome|περιηγητησ|περιηγητη|internet", "μουσικη|music|youtube music",
            "play store|google play|καταστημα play", "σημειωσεισ|notes|keep|keep notes|σημειωσεισ keep", "καιροσ|καιρο|weather", "ραδιοφωνο|radio|fm radio",
        ).map { it.split('|').toSet() }

        private fun panel(words: String, name: String, english: String, greek: String) = Regex("(?iu)(?<![\\p{L}])(?:$words)$E") to Triple(name, english, greek)

        /** The pages of the settings, each with what it is about, as it is said in a sentence. */
        val panels = listOf(
            panel("wi-?fi|wlan", "wifi", "the Wi-Fi", "το Wi-Fi"),
            panel("bluetooth|μπλουτουθ", "bluetooth", "the Bluetooth", "το Bluetooth"),
            panel("gps|τοποθεσια|εντοπισμο|location", "location", "the location", "την τοποθεσία"),
            panel("nfc", "nfc", "the NFC", "το NFC"),
            panel("hotspot", "hotspot", "the hotspot", "το hotspot"),
            panel("λειτουργια πτησησ|airplane mode|flight mode", "airplane", "the flight mode", "τη λειτουργία πτήσης"),
            panel("εξοικονομηση(?: μπαταριασ| ενεργειασ)?|battery saver", "saver", "the battery saver", "την εξοικονόμηση μπαταρίας"),
            panel("μην ενοχλειτε|do not disturb", "dnd", "\"do not disturb\"", "το «Μην ενοχλείτε»"),
            panel("δεδομενα(?: κινητησ)?|mobile data|data", "data", "the mobile data", "τα δεδομένα κινητής"),
            panel("ιντερνετ|internet", "internet", "the internet of the phone", "το ίντερνετ του κινητού"),
        )

        /** More pages of the settings, which are opened and hold nothing that an order switches. */
        val pages = listOf(
            panel("ηχου|ηχων|ηχο|ηχοσ|εντασησ|κουδουνισματοσ|sound|sounds|audio|volume|ringtone", "sound", "the sound", "τον ήχο"),
            panel("οθονησ|οθονη|φωτεινοτητασ|φωτεινοτητα|display|screen|brightness", "display", "the display", "την οθόνη"),
            panel("μπαταριασ|μπαταρια|battery", "battery", "the battery", "την μπαταρία"),
            panel("αποθηκευτικου χωρου|αποθηκευτικο χωρο|αποθηκευσησ|αποθηκευση|χωρου|storage", "storage", "the storage", "τον αποθηκευτικό χώρο"),
            panel("εφαρμογων|εφαρμογεσ|apps|applications", "apps", "the apps", "τις εφαρμογές"),
            panel("ημερομηνιασ|ημερομηνια|ωρασ|ωρα|date|time", "date", "the date and time", "την ημερομηνία και την ώρα"),
            panel("γλωσσασ|γλωσσα|γλωσσων|language|languages", "language", "the language", "τη γλώσσα"),
        )
    }
}

/**
 * Gets the way to somewhere ready in the maps of the phone: the owner taps, and the maps open with it. Where
 * the owner is, the agent neither reads nor passes on for this.
 */
class Navigate(private val open: () -> Boolean = { true }) : Sense(), Preparing {
    override val name = "navigate"
    override fun stands(found: String): Boolean = true
    override val title = "Navigation" to "Πλοήγηση"
    override val about = "gets the way to a place ready in the maps of this phone. Give the place."
    override val shown = listOf("Take me to the airport." to "airport", "Πήγαινέ με στο Σύνταγμα." to "Σύνταγμα")
    override val personal = true

    override fun ready(): Boolean = open()

    /** Only for whoever says so: how far something is, is another tool's to say. */
    override val hints = Regex("$^")

    override fun fits(task: String): Boolean = false

    override fun does(task: String): Boolean = Orders.given(flat(task), Orders.Kind.ROUTE) != null

    override suspend fun use(input: String): String = prepare(input).text

    override suspend fun prepare(input: String): Prepared {
        val greek = isGreek(input)
        val read = Flat(input)
        val where = say(greek, "Where to? Give me a place or an address.", "Για πού; Πες μου ένα μέρος ή μια διεύθυνση.")
        val (start, place) = ends(input) ?: return Prepared(where)
        val way = ways.firstOrNull { it.first.containsMatchIn(read.flat) }
        val button = Said.button(greek)
        val named = Said.quoted(place, greek)
        val by = way?.second?.let { (_, english, inGreek) -> say(greek, " $english", ", $inGreek") }.orEmpty()
        val begun = if (start.isEmpty()) "" else say(greek, " from ${Said.quoted(start, false)}", " από ${Said.quoted(start, true)}")
        return Prepared(
            say(
                greek,
                "The way to $named$begun$by is ready. $button and the maps of the phone open with it.",
                "Ετοίμασα τη διαδρομή προς $named$begun$by. $button και θα ανοίξει στους χάρτες του κινητού.",
            ),
            listOf(Offer(Offer.Kind.ROUTE, to = clipped(place, Offer.MAX_NAME), name = clipped(start, Offer.MAX_NAME), text = way?.second?.first.orEmpty())),
        )
    }

    internal companion object {
        /**
         * From where, if it says that, and to where a [task] wants to be shown the way: as it writes both. Nothing for
         * one that asks for no way, or says no place.
         */
        fun ends(task: String): Pair<String, String>? {
            val read = Flat(task)
            val order = Orders.given(read.flat, Orders.Kind.ROUTE) ?: return null
            val way = ways.firstOrNull { it.first.containsMatchIn(read.flat) }
            val gone = listOfNotNull(0..order.words.last, way?.first?.find(read.flat)?.range)
            val rest = Flat(Said.without(read, gone).trim().trim('.', '!', ';', '?').trim())
            fun cut(group: MatchGroup?): String = group?.let { rest.cut(it.range) }.orEmpty().trim()
            // "From Syntagma to Omonia", either way round.
            val both = between.find(rest.flat)
            val turned = if (both == null) reversed.find(rest.flat) else null
            // "From Athens Lamia", as people type it: where the town ends that the phone knows, the other place begins.
            val typed = if (both == null && turned == null) beginning.find(rest.flat)?.let { from ->
                Atlas.found(rest.flat).firstOrNull { it.first.first == from.range.last + 1 }?.first
            }?.takeIf { it.last + 1 < rest.flat.length } else null
            val start = if (typed != null) rest.cut(typed) else bare(cut(both?.groups?.get(1) ?: turned?.groups?.get(2)))
            val place = bare(
                when {
                    typed != null -> rest.text.substring(rest.place(typed.last + 1)).trimStart(' ', '-', '–', ',', '>', '→')
                    both != null -> cut(both.groups[2])
                    turned != null -> cut(turned.groups[1])
                    else -> rest.text
                },
            )
            return if (place.length < 2) null else start.trim() to place
        }

        /** A place without the words that lead to it: "to the", "στην". */
        private fun bare(text: String): String = Flat(text).let { read ->
            read.text.substring(read.place(leading.find(read.flat)?.let { it.range.last + 1 } ?: 0)).trim().trim(',', '.', ';', ':').trim()
        }

        private const val E = "(?![\\p{L}\\p{N}_])"
        private fun way(words: String, code: String, english: String, greek: String) = Regex("(?iu)(?<![\\p{L}])(?:$words)$E") to Triple(code, english, greek)

        /** How somebody travels, with the letter that maps know it by. */
        private val ways = listOf(
            way("με τα ποδια|περπατωντασ|πεζοσ|πεζη|ποδαρατα|on foot|by foot|walking|walk", "w", "on foot", "με τα πόδια"),
            way("με (?:το )?ποδηλατο|by bike|by bicycle|cycling", "b", "by bicycle", "με ποδήλατο"),
            way("με (?:τη[ν]? )?συγκοινωνια|με (?:το )?λεωφορειο|με (?:το )?μετρο|με (?:το )?τρενο|με μεσα μαζικησ μεταφορασ|by bus|by metro|by train|by public transport|by transit", "r", "by public transport", "με συγκοινωνία"),
            way("με (?:το )?αμαξι|με (?:το )?αυτοκινητο|οδικωσ|οδηγωντασ|by car|driving|drive", "d", "by car", "με αυτοκίνητο"),
        )
        private const val THE = "(?:στον|στην|στη|στο|στα|στουσ|στισ|σε|προσ|για|μεχρι|ωσ|to|toward|towards|for|till|until)"
        private val beginning = Regex("(?iu)^(?:απο|from) (?:(?:τον|την|τη|το|τα|τουσ|τισ|the) )?")
        private val leading = Regex("(?iu)^(?:(?:$THE|απο|from)$E\\s*)?(?:(?:τον|την|τη|το|τα|τουσ|τισ|the)$E\\s*)?")
        private val between = Regex("(?iu)^(?:απο|from)$E (.+?) $THE$E (.+)$")
        private val reversed = Regex("(?iu)^(.+?) (?:απο|from)$E (.+)$")
    }
}
