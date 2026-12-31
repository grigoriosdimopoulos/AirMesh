package com.airmesh.agents

/**
 * Something an agent can do besides thinking: look something up, read a page, compute.
 *
 * A model that only thinks knows what it was taught and nothing of today. With tools it finds out, and
 * what it found is what it answers from.
 */
interface Tool {
    /** What a model calls it: one English word in small letters. */
    val name: String

    /** What it is for, in a few words for a small model. It is the end of "name: …". */
    val about: String

    /**
     * Tasks that take this tool, each with what the tool is given for it: the first in English and the
     * second in Greek. A small model does as it is shown rather than as it is told, and in the
     * language that it is shown in.
     */
    val shown: List<Pair<String, String>>

    /** Whether it needs the internet. */
    val online: Boolean get() = false

    /** Whether what it finds points to more: a search finds pages, and a page can be read. */
    val leads: Boolean get() = false

    /**
     * Whether what it is given is an address to fetch. A model only gets to fetch what the task names
     * or what an earlier tool has found, and never an address it came up with itself: what it reads on
     * a page must not be able to send it anywhere, with what it knows in the address.
     */
    val fetches: Boolean get() = false

    /**
     * Whether what it finds is beyond doubt, as what was computed is. A small model that is not told so
     * computes again by itself, and believes itself.
     */
    val exact: Boolean get() = false

    /**
     * Whether it looks for whatever it is given, somewhere out there, as a search does. A task about what is
     * on the phone of its owner is not for such a tool: a small model that is asked to find the message with
     * the code sends those words to a search engine, and the owner gets pages for an answer.
     */
    val searches: Boolean get() = false

    /**
     * Whether a model is only told of it for a task that it [suits]. A phone has dozens of tools. A small
     * model that is told of all of them reads for a minute and then takes one that has nothing to do
     * with the task, so it hears of the few that the words of the task point to.
     */
    val narrow: Boolean get() = false

    /**
     * Whether it reads or changes what belongs to the owner of the phone alone: their calendar, their
     * messages, where they are. Such a tool works for the tasks of the owner and for nobody else's,
     * nobody borrows it, and what it finds never leaves the phone.
     */
    val personal: Boolean get() = false

    /**
     * Whether what it finds is put under an answer that does not say it, however long it is: what is
     * in a calendar is not for a small model to retell as it sees fit.
     */
    val quoted: Boolean get() = false

    /**
     * Whether what it finds is the answer already, in the language of whoever asked. Then no model is
     * asked to say it again: a small one that reads "in 86 days" writes 395, and takes as long over it
     * as the phone took to find out.
     */
    val answers: Boolean get() = false

    /**
     * Whether what it finds is of this moment, and nowhere but on the internet: a price, the air, where the
     * earth shook. A task that takes such a tool on a phone that has no way there is told so, see [away],
     * and no model is asked what it thinks the answer might be.
     */
    val live: Boolean get() = false

    /** What whoever asked is told when a task takes a tool that is [live] and there is no way to the internet. */
    fun away(greek: Boolean): String =
        if (greek) "Αυτό το βρίσκω μόνο στο ίντερνετ, και ο πράκτορας δεν φτάνει εκεί αυτή τη στιγμή. Άνοιξε τον διακόπτη «Ίντερνετ για τον πράκτορα» ή δες τη σύνδεση του κινητού, και ρώτα με ξανά."
        else "I can only find that on the internet, and the agent has no way there right now. Switch on \"Internet for the agent\" or check the connection of the phone, and ask me again."

    /**
     * What the owner of the phone is told when a task of theirs takes it and it may not be used: they
     * have not switched it on, or the phone does not let the app look. In Greek for whoever asked in Greek.
     */
    fun closed(greek: Boolean): String =
        if (greek) "Το εργαλείο «$name» είναι κλειστό. Άνοιξέ το από τα εργαλεία του πράκτορα και ρώτα με ξανά."
        else "The tool \"$name\" is switched off. Switch it on in the tools of the agent and ask me again."

    /**
     * [text], which it was asked or which it found, the way the [task] writes such things. Numbers are
     * written differently from language to language, and whoever reads an answer reads them their way.
     */
    fun put(text: String, task: String): String = text

    /**
     * Whether an [answer] says what it [found] for the [task]. What does not is said after the answer,
     * as it was found: a small model that was given the right number may still write another.
     */
    fun says(answer: String, found: String, task: String): Boolean = true

    /**
     * The [answer] of a model to the [task] without the lines that say something else than what this tool [found].
     * What was found is then said below, as it was found: nobody is to read two days for one appointment.
     */
    fun held(answer: String, found: String, task: String): String = answer

    /**
     * Whether what it [found] stands as it is, whatever more the task asked for: it is what the tool did or got ready,
     * or what it has to be told first, and nothing to make an answer of. A model that is given such a thing to answer
     * from answers the task all the same, with something of its own. Asked whether the sea is fit for a swim, with no
     * place named, a small one wrote that it is. And one that reads that a call is ready writes that it called.
     */
    fun stands(found: String): Boolean = false

    /** Whether it can be used on this phone at this moment. */
    fun ready(): Boolean = true

    /**
     * Whether [task] could take it at all, as far as that shows without a model. A model is not asked
     * which tools a task takes when none of them could help, and what it wants from one that could not
     * is not done: a small model reaches for whatever is there.
     */
    fun suits(task: String): Boolean = true

    /**
     * Whether [words], a task or one of the things that it asks, are for this tool beyond doubt: it [suits]
     * them, and there is nothing in them that it has no use for. Then it is used without a model being asked.
     * A small model is right about that most of the time, and wrong now and then about a question as plain as
     * how full the battery is: asked the same thing twice, it took the tool once and made something up once.
     */
    suspend fun sure(words: String): Boolean = false

    /**
     * Whether [words] take what this tool reads beyond doubt, and ask for more than that: for something to be
     * made of it, which is advice, a summary, a rule. Then it is used without a model being asked whether, as
     * where it is [sure]. But what it reads is no answer to that, and a model answers from it.
     */
    suspend fun feeds(words: String): Boolean = false

    /**
     * What of [input] it is asked for, to do the [task]. A model writes more than that: with a sum, what
     * it thinks comes of it. Only this is given to the tool, shown to those who watch, and put before the
     * model that answers. What a model made up must not come back to it as something that a tool was
     * asked or said. Nothing at all when there is nothing in it that this tool could do, and then it is
     * not used.
     */
    fun asked(input: String, task: String): String = input

    /**
     * [thing], one of several things that a [task] asks, with what the task said before it that holds for it as well:
     * the day, for a tool that reads something of a day. "What is on tomorrow, and what shall I wear" asks for the
     * clothes of tomorrow, and whoever is given the second half alone reads about today.
     */
    fun whole(thing: String, task: String): String = thing

    /**
     * What is noted of a use that worked, for those who look at what an agent did: what it was given,
     * unless what came [found] of it says that and more in as few words.
     */
    fun noted(input: String, found: String): String = input

    /**
     * Does it and says what came of it, in words a model can read. [input] is what a model wrote and
     * may be anything at all.
     *
     * @throws ToolException
     */
    suspend fun use(input: String): String
}

/** A tool could not do what it was asked for. The message is for the model that asked. */
class ToolException(val outcome: Deed.Outcome, message: String) : Exception(message)

/**
 * What a tool says in place of a finding: which place it is to look at, or that what was asked for cannot be had. It
 * is in the language of whoever asked and is told to them as it is, see [Tool.stands]. The mark that says so goes
 * with the words, also from the phone of somebody who lends the tool, and is taken off before anybody reads them.
 */
object Aside {
    /** Shows nowhere, and is in nothing that a tool reads. */
    private const val MARK = '\u2063'

    fun of(text: String): String = MARK + text

    fun marks(text: String): Boolean = text.startsWith(MARK)

    fun bare(text: String): String = text.trimStart(MARK)
}

/**
 * A tool that gets something ready for the owner of the phone to do, besides saying so: a call, a text
 * message, an entry for the calendar. What reaches somebody else is never done by an agent. It is put
 * before its owner, who sets it going with a touch of their own, or leaves it.
 */
interface Preparing : Tool {
    /** Like [use], with what it got ready. */
    suspend fun prepare(input: String): Prepared

    override suspend fun use(input: String): String = prepare(input).text
}

/** What a tool said, and what it got ready for the owner of the phone to set going. */
class Prepared(val text: String, val offers: List<Offer> = emptyList())

/**
 * Something that is ready and not done. It waits on the phone of its owner for a touch of theirs, and
 * goes to no other phone: only a tool that works for the owner alone makes one, see [Tool.personal].
 */
data class Offer(
    val kind: Kind,
    /** Whom or what it is for: a phone number, somebody in AirMesh, an app, a place, a page of the settings. */
    val to: String = "",
    /** What that is called where people read it. For a way, where it begins, if not where the phone is. */
    val name: String = "",
    /** What is said with it: the message, what the alarm is for, what the entry in the calendar is called, how a way is travelled. */
    val text: String = "",
    /** When it begins and ends, in milliseconds. For an alarm, the minute of the day, and for a timer how many seconds it runs. */
    val from: Long = 0,
    val until: Long = 0,
    /** Whether an entry in the calendar takes the whole day. */
    val whole: Boolean = false,
) {
    /** Stored by [code]. */
    enum class Kind(val code: Int) {
        ALARM(0), TIMER(1), CALL(2), SMS(3), EVENT(4), MESSAGE(5), APP(6), ROUTE(7),

        /** The alarms of the phone, for its owner to change. */
        CLOCK(8),

        /** A page of the settings of the phone: what an app may not switch, its owner switches there. */
        PANEL(9);

        companion object {
            fun of(code: Int): Kind? = entries.firstOrNull { it.code == code }
        }
    }

    companion object {
        /** How many are kept for one task. */
        const val MOST = 6
        const val MAX_TEXT = 2_000
        const val MAX_NAME = 120

        /** [offers] as one text, to keep them. */
        fun write(offers: List<Offer>): String = buildString {
            fun put(value: Any) = value.toString().let { append(it.length).append(':').append(it) }
            offers.take(MOST).forEach {
                put(it.kind.code)
                put(it.to.take(MAX_NAME).trimEnd { char -> char.isHighSurrogate() })
                put(it.name.take(MAX_NAME).trimEnd { char -> char.isHighSurrogate() })
                put(it.text.take(MAX_TEXT).trimEnd { char -> char.isHighSurrogate() })
                put(it.from)
                put(it.until)
                put(if (it.whole) 1 else 0)
            }
        }

        /** What [write] made, and nothing for a text that it did not make. One of a kind that only a newer app knows is left out. */
        fun read(text: String): List<Offer> {
            val offers = ArrayList<Offer>()
            var at = 0
            fun next(): String? {
                val colon = text.indexOf(':', at)
                if (colon !in at + 1..at + 9) return null
                val length = text.substring(at, colon).toIntOrNull()?.takeIf { it >= 0 && colon + 1 + it <= text.length } ?: return null
                at = colon + 1 + length
                return text.substring(colon + 1, at)
            }
            while (at < text.length && offers.size < MOST) {
                val kind = next()?.toIntOrNull() ?: break
                val to = next() ?: break
                val name = next() ?: break
                val said = next() ?: break
                val from = next()?.toLongOrNull() ?: break
                val until = next()?.toLongOrNull() ?: break
                val whole = next() ?: break
                Kind.of(kind)?.let { offers += Offer(it, to, name, said, from, until, whole == "1") }
            }
            return offers
        }
    }
}

/** What a model wants a tool to do. */
data class Call(val tool: String, val input: String)

/** What became of a [Call], for those who want to see what an agent did. */
data class Deed(
    val tool: String,
    val input: String,
    val outcome: Outcome,
    /** Whose phone did it. Nothing for the phone of the agent itself. */
    val by: String = "",
) {
    /** Stored and sent by [code]. */
    enum class Outcome(val code: Int) {
        DONE(0),

        /** There was nothing to find. */
        NOTHING(1),

        /** No way to the internet. */
        OFFLINE(2),

        /** It was not allowed, or it made no sense. */
        REFUSED(3),
        FAILED(4),

        /** The owner of the phone has not let the agent use it. */
        CLOSED(5);

        companion object {
            fun of(code: Int): Outcome = entries.firstOrNull { it.code == code } ?: FAILED
        }
    }

    companion object {
        const val MAX_INPUT = 120
        const val MAX_NAME = 24

        /** How many are kept for one task. */
        const val MOST = 8

        /** [deeds] as one text, to keep them. */
        fun write(deeds: List<Deed>): String = buildString {
            fun put(value: Any) = value.toString().let { append(it.length).append(':').append(it) }
            deeds.take(MOST).forEach {
                put(it.tool.take(MAX_NAME))
                put(it.input.take(MAX_INPUT).trimEnd { char -> char.isHighSurrogate() })
                put(it.outcome.code)
                put(it.by.take(MAX_NAME).trimEnd { char -> char.isHighSurrogate() })
            }
        }

        /** What [write] made, and nothing for a text that it did not make. */
        fun read(text: String): List<Deed> {
            val deeds = ArrayList<Deed>()
            var at = 0
            fun next(): String? {
                val colon = text.indexOf(':', at)
                if (colon !in at + 1..at + 9) return null
                val length = text.substring(at, colon).toIntOrNull()?.takeIf { it >= 0 && colon + 1 + it <= text.length } ?: return null
                at = colon + 1 + length
                return text.substring(colon + 1, at)
            }
            while (at < text.length && deeds.size < MOST) {
                val tool = next() ?: break
                val input = next() ?: break
                val outcome = next()?.toIntOrNull() ?: break
                val by = next() ?: break
                deeds += Deed(tool, input, Outcome.of(outcome), by)
            }
            return deeds
        }
    }
}

/** The places of the internet that a text names. */
object Places {
    /** Where an address is at: "https://www.example.org/a?b" is at "example.org". Null for what is no address. */
    fun host(address: String): String? {
        val rest = address.trim().substringAfter("://").trimStart('/')
        val host = rest.takeWhile { it != '/' && it != '?' && it != '#' && it != ':' && !it.isWhitespace() }
            .lowercase().removePrefix("www.").trimEnd('.')
        return host.takeIf { '.' in it && it.length <= 253 && it.all { char -> char.isLetterOrDigit() || char == '.' || char == '-' } }
    }

    /** Whether [text] names the place that [address] is at. */
    fun named(address: String, text: String): Boolean = host(address)?.let { text.contains(it, ignoreCase = true) } == true

    /**
     * Whether [address] is one that stands in [text], or the beginning of one. Whoever wrote the
     * text decided where it leads, and nobody has added anything to it.
     */
    fun found(address: String, text: String): Boolean {
        if (host(address) == null) return false
        return bare(text).contains(bare(address), ignoreCase = true)
    }

    private val front = Regex("(?i)\\bhttps?://(?:www\\.)?|\\bwww\\.")

    /** Without what an address may or may not begin and end with. */
    private fun bare(text: String): String = text.trim().replace(front, "").trimEnd('/', '.')
}

/** What a model answers when it is asked which tools it needs. */
object Calls {
    /** What it writes when it needs none. */
    const val NONE = "none"

    /** So many at a time. A small model that may ask for more asks for everything. */
    const val MOST = 3

    private val bullet = Regex("^(?:[-*•]|\\(?\\d{1,2}[.)])\\s+")

    /**
     * The calls in what a model [wrote] that name one of [tools]: one line each, "name: what it needs".
     * Everything else in it counts for nothing.
     */
    fun read(wrote: String, tools: Collection<String>): List<Call> {
        val calls = LinkedHashSet<Call>()
        for (raw in wrote.lineSequence()) {
            val line = raw.trim().replace(bullet, "").trim('`', '*', ' ')
            val colon = line.indexOfFirst { it == ':' || it == '：' }
            if (colon <= 0) continue
            val name = line.take(colon).trim().trim('"', '\'', '`', '*').lowercase()
            val tool = tools.firstOrNull { it == name } ?: continue
            val given = line.drop(colon + 1).trim()
            // A form that was left empty, "[Place]", stays as it is written: whoever looks things up by it finds nonsense.
            val input = if (hollow(given)) given else given.trim('"', '\'', '`', '«', '»', '“', '”', '[', ']').trim()
            if (input.isEmpty() || input.equals(NONE, ignoreCase = true)) continue
            calls += Call(tool, input.take(MAX_INPUT))
            if (calls.size == MOST) break
        }
        return calls.toList()
    }

    /**
     * Whether what a model gave a tool is the empty form of something and not the thing: "[Place]", "<city name>".
     * A small model writes that for a task that names nothing of the kind which the tool wants.
     */
    fun hollow(input: String): Boolean = form.matches(input.trim())

    private val form = Regex(
        "(?iu)[\\[<{(]\\s*(?:(?:the|your|my|a|an|insert|enter|current|user'?s?|specific)\\s+)*" +
            "(?:place|city|town|location|area|region|country|name|query|topic|subject|term|keyword|date|day|time|number|amount|text|word|url|link|address|destination|origin|" +
            "τόπος|τοπος|τοποθεσία|τοποθεσια|πόλη|πολη|μέρος|μερος|περιοχή|περιοχη|όνομα|ονομα|ημερομηνία|ημερομηνια|μέρα|μερα|ώρα|ωρα|αριθμός|αριθμος|λέξη|λεξη|κείμενο|κειμενο|διεύθυνση|διευθυνση)" +
            "(?:\\s+(?:name|here))?\\s*[\\]>})]",
    )

    /** Longer than any place, subject or address that makes sense. */
    private const val MAX_INPUT = 300
}
