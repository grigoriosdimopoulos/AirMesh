package com.airmesh.agents

import com.airmesh.mesh.NodeId
import java.util.UUID

/** What an agent tells those it works for about itself. */
data class Profile(
    /** What it thinks with, or null when its phone has no model. */
    val model: String?,
    /** What it is good at, in the words of its owner. */
    val gift: String,
    /** Whether it takes tasks right now. */
    val open: Boolean,
    /** How many agents work for it in turn. */
    val crew: Int,
    /** The tools that its phone can use for those it works for: the ones that need the internet. */
    val hands: List<String> = emptyList(),
)

/** Who did a task, and with whose help. */
data class Credit(val name: String, val model: String?, val ms: Long, val helpers: List<Credit> = emptyList()) {
    /** Everybody in it, this one included. */
    val size: Int get() = 1 + helpers.sumOf { it.size }
}

/** Why an agent does not do what it was asked to. Sent by [code]. */
enum class Refusal(val code: Int) {
    NO_MODEL(1),

    /** Its owner does not want it to work right now. */
    PAUSED(2),

    /** It does not work for whoever asked. */
    STRANGER(3),

    /** The task has come back to somebody who passed it on. */
    LOOP(4),
    FAILED(5),

    /** It has more to do than it can take. */
    BUSY(6);

    companion object {
        fun of(code: Int): Refusal = entries.firstOrNull { it.code == code } ?: FAILED
    }
}

/**
 * What the agents of two phones tell each other.
 *
 * It travels as the text of an ordinary message and is sealed like one. So the phones on the way cannot
 * tell it from a chat, and those with a version that only knows chats carry it all the same.
 */
sealed interface Parcel {

    /** "Let your agent work for me." */
    data object Invite : Parcel

    data class Answer(val joins: Boolean, val profile: Profile) : Parcel

    /** Something about the agent has changed. */
    data class News(val profile: Profile) : Parcel

    /** "My agent does not work for you any more." */
    data object Leave : Parcel

    /** "Your agent does not work for me any more." */
    data object Dismiss : Parcel

    /**
     * A task for the agent of the other phone.
     *
     * @param context the bigger task that [text] is a part of, or nothing
     * @param council whether everybody was given the same task, to compare the answers
     * @param path those who passed the task on, the one it started with first
     * @param budgetMs how long the sender waits for the answer, zero for as long as it takes
     * @param hops how many more times the task may be passed on to the helpers of a helper
     */
    data class Assign(
        val id: UUID,
        val text: String,
        val context: String,
        val council: Boolean,
        val path: List<NodeId>,
        val budgetMs: Long,
        val hops: Int,
    ) : Parcel

    /** "I am on it", with [shared] agents of its own that it shares the task with. */
    data class Accept(val id: UUID, val shared: Int) : Parcel

    /** With what was done with tools on the way to the answer. */
    data class Result(val id: UUID, val text: String, val credit: Credit, val deeds: List<Deed> = emptyList()) : Parcel

    data class Decline(val id: UUID, val reason: Refusal) : Parcel

    /** "Stop working on it, nobody waits for the answer any more." */
    data class Cancel(val id: UUID) : Parcel

    /**
     * "Use this tool for me": from an agent whose phone has no way to the internet to one that works for
     * it and has. The phone that is asked needs no model for it.
     */
    data class Use(val id: UUID, val tool: String, val input: String) : Parcel

    /** What came of a [Use]. */
    data class Used(val id: UUID, val outcome: Deed.Outcome, val text: String) : Parcel

    /** From a version that knows something this one does not. */
    data object Unknown : Parcel

    /**
     * The text to send. It starts with [notice] in plain words, which is what a phone that knows nothing
     * about agents shows to its user.
     */
    fun write(notice: String = ""): String {
        var limit = MAX_TEXT
        var depth = MAX_DEPTH
        while (true) {
            val written = notice.filter { it != MARK } + MARK + VERSION + fields(limit, depth)
            if (written.toByteArray(Charsets.UTF_8).size <= MAX_BYTES || limit <= 16) return written
            // The answer matters more than who had a hand in it.
            if (depth > 0) depth-- else limit = limit * 3 / 4
        }
    }

    private fun fields(limit: Int, creditDepth: Int): String {
        val out = StringBuilder()
        fun put(value: Any) = value.toString().let { out.append(it.length).append(':').append(it) }
        fun put(profile: Profile) {
            put(profile.model.orEmpty().clip(MAX_LABEL))
            put(profile.gift.clip(MAX_LABEL))
            put(if (profile.open) 1 else 0)
            put(profile.crew.coerceIn(0, MAX_CREW))
            // Phones that know nothing of tools stop reading before this.
            put(profile.hands.take(MAX_HANDS).joinToString(",") { it.clip(Deed.MAX_NAME) })
        }
        fun put(credit: Credit, depth: Int) {
            val helpers = if (depth < creditDepth) credit.helpers.take(MAX_CREW) else emptyList()
            put(credit.name.clip(MAX_NAME))
            put(credit.model.orEmpty().clip(MAX_LABEL))
            put(credit.ms.coerceAtLeast(0))
            put(helpers.size)
            helpers.forEach { put(it, depth + 1) }
        }
        when (this) {
            Invite -> out.append('I')
            is Answer -> {
                out.append('A')
                put(if (joins) 1 else 0)
                put(profile)
            }
            is News -> {
                out.append('P')
                put(profile)
            }
            Leave -> out.append('L')
            Dismiss -> out.append('D')
            is Assign -> {
                out.append('T')
                put(id)
                put(text.clip(limit))
                put(context.clip(minOf(limit, MAX_CONTEXT)))
                put(if (council) 1 else 0)
                put(path.takeLast(MAX_DEPTH).joinToString(","))
                put(budgetMs.coerceAtLeast(0))
                put(hops.coerceIn(0, MAX_DEPTH))
            }
            is Accept -> {
                out.append('K')
                put(id)
                put(shared.coerceIn(0, MAX_CREW))
            }
            is Result -> {
                out.append('R')
                put(id)
                put(text.clip(limit))
                put(credit, 0)
                put(Deed.write(deeds))
            }
            is Decline -> {
                out.append('N')
                put(id)
                put(reason.code)
            }
            is Cancel -> {
                out.append('X')
                put(id)
            }
            is Use -> {
                out.append('U')
                put(id)
                put(tool.clip(Deed.MAX_NAME))
                put(input.clip(MAX_CONTEXT))
            }
            is Used -> {
                out.append('V')
                put(id)
                put(outcome.code)
                put(text.clip(limit))
            }
            Unknown -> out.append('?')
        }
        return out.toString()
    }

    companion object {
        /** No keyboard has it, and a chat that contains it all the same is sent without. */
        const val MARK = '\u0001'
        private const val VERSION = "A1"

        /** Longest text of a task or of an answer in characters, as for a chat. */
        const val MAX_TEXT = 4_000
        const val MAX_CONTEXT = 600
        const val MAX_LABEL = 60
        const val MAX_CREW = 8
        /** How many tools a phone says that it lends. One that knows of fewer takes the first ones, which are the oldest. */
        const val MAX_HANDS = 32

        /** How many may pass a task on, one to the next, before somebody has to do it. */
        const val MAX_DEPTH = 4
        private const val MAX_NAME = 24

        /** What a message can carry, see [com.airmesh.mesh.Packet.MAX_TEXT_BYTES]. */
        private const val MAX_BYTES = 15_500

        /** Null for the text of a chat. */
        fun read(text: String): Parcel? {
            val start = text.indexOf(MARK)
            if (start < 0) return null
            if (!text.startsWith(VERSION, start + 1) || text.length < start + 4) return Unknown
            return try {
                Fields(text, start + 4).parcel(text[start + 3])
            } catch (e: IllegalArgumentException) {
                Unknown
            }
        }

        private fun String.clip(most: Int): String =
            if (length <= most) this else take(most).trimEnd { it.isHighSurrogate() }
    }

    private class Fields(private val text: String, private var at: Int) {
        fun parcel(kind: Char): Parcel = when (kind) {
            'I' -> Invite
            'A' -> Answer(flag(), profile())
            'P' -> News(profile())
            'L' -> Leave
            'D' -> Dismiss
            'T' -> Assign(
                id = id(),
                text = next(),
                context = next(),
                council = flag(),
                path = next().split(',').filter { it.isNotEmpty() }.map { requireNotNull(NodeId.parse(it)) },
                budgetMs = number(),
                hops = number().toInt().coerceAtMost(MAX_DEPTH),
            )
            'K' -> Accept(id(), number().toInt())
            'R' -> Result(id(), next(), credit(0), if (more()) Deed.read(next()) else emptyList())
            'N' -> Decline(id(), Refusal.of(number().toInt()))
            'X' -> Cancel(id())
            'U' -> Use(id(), next(), next())
            'V' -> Used(id(), Deed.Outcome.of(number().toInt()), next())
            else -> Unknown
        }

        private fun next(): String {
            val colon = text.indexOf(':', at)
            require(colon in at + 1..at + 9)
            val length = text.substring(at, colon).toInt()
            require(length >= 0 && colon + 1 + length <= text.length)
            at = colon + 1 + length
            return text.substring(colon + 1, at)
        }

        private fun number(): Long = next().toLong().also { require(it >= 0) }
        private fun flag(): Boolean = number() == 1L
        private fun id(): UUID = UUID.fromString(next())
        private fun profile() = Profile(
            next().ifEmpty { null }, next(), flag(), number().toInt(),
            // Nothing from a phone that knows nothing of tools.
            if (more()) next().split(',').filter { it.isNotEmpty() }.take(MAX_HANDS) else emptyList(),
        )

        /** Whether something follows that this version knows of. */
        private fun more(): Boolean = at < text.length && text[at].isDigit()

        private fun credit(depth: Int): Credit {
            require(depth <= MAX_DEPTH)
            val name = next()
            val model = next().ifEmpty { null }
            val ms = number()
            val helpers = number().toInt().also { require(it <= MAX_CREW) }
            return Credit(name, model, ms, List(helpers) { credit(depth + 1) })
        }
    }
}
