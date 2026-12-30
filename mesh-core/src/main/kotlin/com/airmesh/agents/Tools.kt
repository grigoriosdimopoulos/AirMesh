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
     * [text], which it was asked or which it found, the way the [task] writes such things. Numbers are
     * written differently from language to language, and whoever reads an answer reads them their way.
     */
    fun put(text: String, task: String): String = text

    /**
     * Whether an [answer] says what it [found] for the [task]. What does not is said after the answer,
     * as it was found: a small model that was given the right number may still write another.
     */
    fun says(answer: String, found: String, task: String): Boolean = true

    /** Whether it can be used on this phone at this moment. */
    fun ready(): Boolean = true

    /**
     * Whether [task] could take it at all, as far as that shows without a model. A model is not asked
     * which tools a task takes when none of them could help, and what it wants from one that could not
     * is not done: a small model reaches for whatever is there.
     */
    fun suits(task: String): Boolean = true

    /**
     * What of [input] it is asked for, to do the [task]. A model writes more than that: with a sum, what
     * it thinks comes of it. Only this is given to the tool, shown to those who watch, and put before the
     * model that answers. What a model made up must not come back to it as something that a tool was
     * asked or said. Nothing at all when there is nothing in it that this tool could do, and then it is
     * not used.
     */
    fun asked(input: String, task: String): String = input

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
        FAILED(4);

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
            val input = line.drop(colon + 1).trim().trim('"', '\'', '`', '«', '»', '“', '”', '[', ']').trim()
            if (input.isEmpty() || input.equals(NONE, ignoreCase = true)) continue
            calls += Call(tool, input.take(MAX_INPUT))
            if (calls.size == MOST) break
        }
        return calls.toList()
    }

    /** Longer than any place, subject or address that makes sense. */
    private const val MAX_INPUT = 300
}
