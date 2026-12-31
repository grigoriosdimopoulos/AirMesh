package com.airmesh.llm

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.random.Random

/** Who says something in a conversation with a model. The order is the one the library knows them by. */
enum class Speaker { RULES, PERSON, MODEL }

class Turn(val by: Speaker, val text: String) {
    companion object {
        /**
         * Around what somebody else has written: the user, another phone, a page of the internet. The
         * model reads what is between them as text and nothing else, so that marks in it which mean
         * something to the model, like the one that ends a turn, are letters like all the others.
         * Nobody can type them, and a text that has them all the same loses them here.
         */
        const val FOREIGN_BEGINS = '\uE000'
        const val FOREIGN_ENDS = '\uE001'

        fun foreign(text: String): String =
            FOREIGN_BEGINS + text.filter { it != FOREIGN_BEGINS && it != FOREIGN_ENDS } + FOREIGN_ENDS
    }
}

/** How an answer should come out. */
class Wish(
    val maxTokens: Int = 512,
    /** Zero for the same answer every time. */
    val temperature: Float = 0.7f,
    /** A grammar in the notation of llama.cpp that the answer has to follow. */
    val shape: String? = null,
    val seed: Int = Random.nextInt(),
    /**
     * A model remembers the conversation it had last, and reads only what is new in the next one. With
     * this, it remembers a second one next to it: for a question of one kind that is asked again and
     * again between others and begins the same way every time.
     */
    val apart: Boolean = false,
)

enum class End {
    /** The model said everything it wanted to. */
    FINISHED,

    /** It was not allowed to say more. */
    CUT_OFF,

    /** Somebody asked it to stop. */
    STOPPED,
}

class Answer(
    val text: String,
    val end: End,
    val promptTokens: Int,
    /** How many of the [promptTokens] the model still had in mind from the conversation before. */
    val reusedTokens: Int,
    val newTokens: Int,
    /** How long reading the conversation took, and how long writing the answer. */
    val readMs: Long = 0,
    val writeMs: Long = 0,
    /** With how many threads the model computed in the end, and how many cores it was allowed to use then. */
    val threads: Int = 0,
    val cores: Int = 0,
)

class ModelException(val reason: Reason, message: String) : Exception(message) {
    enum class Reason {
        /** The file is not a model, or not one that this phone can run. */
        UNREADABLE,

        /** The conversation is more than the model can hold. */
        TOO_LONG,

        BAD_SHAPE,
        FAILED,
    }
}

/**
 * A language model in the memory of this phone, computed by llama.cpp.
 *
 * It answers one conversation at a time, and whoever asks waits for the answer on their own thread.
 */
class NativeModel private constructor(private val handle: Long) : AutoCloseable {

    /** How much the model can hold at once: the conversation and its answer together. */
    val contextTokens: Int = Jni.fact(handle, CONTEXT_TOKENS)

    /** How the model describes itself, such as "llama 1B Q4_K - Medium". */
    val description: String = String(Jni.describe(handle), Charsets.UTF_8)

    /** The way the model wants a conversation written out, in the notation of its makers. Empty when it does not say. */
    val template: String = String(Jni.template(handle), Charsets.UTF_8)

    private val busy = ReentrantLock()
    private var closed = false

    /** In how many tokens the model reads [text]. */
    fun count(text: String): Int = busy.withLock {
        check(!closed) { "the model is closed" }
        Jni.count(handle, text.toByteArray(Charsets.UTF_8)).also {
            if (it < 0) throw ModelException(ModelException.Reason.FAILED, lastError())
        }
    }

    /**
     * Lets the model answer the conversation. [onText] gets the answer piece by piece while it is written.
     * It ends early once [goOn] says no, which is asked before every token, or after [stop].
     */
    fun answer(turns: List<Turn>, wish: Wish = Wish(), goOn: () -> Boolean = { true }, onText: (String) -> Unit = {}): Answer =
        busy.withLock {
            check(!closed) { "the model is closed" }
            Jni.stop(handle, false)
            if (!goOn()) return Answer("", End.STOPPED, 0, 0, 0)
            val begin = System.nanoTime()
            val started = Jni.start(
                handle,
                IntArray(turns.size) { turns[it].by.ordinal },
                Array(turns.size) { turns[it].text.toByteArray(Charsets.UTF_8) },
                wish.maxTokens,
                wish.temperature,
                wish.shape?.toByteArray(Charsets.UTF_8),
                wish.seed,
                if (wish.apart) 1 else 0,
            )
            val read = System.nanoTime()
            if (started != RUNNING) return ended("", started, (read - begin) / 1_000_000, 0)

            val letters = Letters()
            val text = StringBuilder()
            fun add(piece: String) {
                if (piece.isEmpty()) return
                text.append(piece)
                onText(piece)
            }
            while (true) {
                if (!goOn()) Jni.stop(handle, true)
                add(letters.feed(Jni.next(handle) ?: break))
            }
            letters.end()
            ended(text.toString(), Jni.fact(handle, OUTCOME), (read - begin) / 1_000_000, (System.nanoTime() - read) / 1_000_000)
        }

    private fun ended(text: String, outcome: Int, readMs: Long, writeMs: Long): Answer {
        val end = when (outcome) {
            FINISHED -> End.FINISHED
            CUT_OFF -> End.CUT_OFF
            STOPPED -> End.STOPPED
            TOO_LONG -> throw ModelException(
                ModelException.Reason.TOO_LONG,
                "${Jni.fact(handle, PROMPT_TOKENS)} tokens do not fit into $contextTokens",
            )
            BAD_SHAPE -> throw ModelException(ModelException.Reason.BAD_SHAPE, "the grammar makes no sense")
            else -> throw ModelException(ModelException.Reason.FAILED, lastError())
        }
        return Answer(
            text, end, Jni.fact(handle, PROMPT_TOKENS), Jni.fact(handle, REUSED_TOKENS), Jni.fact(handle, NEW_TOKENS),
            readMs, writeMs, Jni.fact(handle, THREADS), Jni.fact(handle, CORES),
        )
    }

    /** Ends the answer that is being written, from any thread. */
    fun stop() = synchronized(this) {
        if (!closed) Jni.stop(handle, true)
    }

    /** Gives the memory back, after the answer that is being written has been stopped. */
    override fun close() {
        stop()
        busy.withLock {
            synchronized(this) {
                if (closed) return
                closed = true
            }
            Jni.close(handle)
        }
    }

    companion object {
        private const val RUNNING = 0
        private const val FINISHED = 1
        private const val CUT_OFF = 2
        private const val STOPPED = 3
        private const val TOO_LONG = -1
        private const val BAD_SHAPE = -2

        private const val CONTEXT_TOKENS = 0
        private const val PROMPT_TOKENS = 1
        private const val REUSED_TOKENS = 2
        private const val NEW_TOKENS = 3
        private const val OUTCOME = 4
        private const val THREADS = 6
        private const val CORES = 7

        /** Lets the model find out by itself, again and again, with how many threads it computes best. */
        const val AS_MANY_AS_FIT = 0

        /** The build of llama.cpp that computes here, once there is one. */
        @Volatile
        var library: Library? = null
            private set

        /**
         * Has to be called once before anything else, and only the first call counts: a program holds one
         * build of llama.cpp. [wanted] is the one that the processor is good for, see [Processor]. [file]
         * is the library when it is not part of the app.
         */
        @Synchronized
        fun load(file: String? = null, wanted: Library = Library.PLAIN) {
            if (library != null) return
            library = when {
                file != null -> wanted.also { System.load(file) }
                wanted == Library.PLAIN -> wanted.also { System.loadLibrary(it.file) }
                else -> try {
                    wanted.also { System.loadLibrary(it.file) }
                } catch (e: UnsatisfiedLinkError) {
                    // An app that was put together without the faster ones still has the one for everybody.
                    Library.PLAIN.also { System.loadLibrary(it.file) }
                }
            }
        }

        /**
         * What the library that computes here makes use of in a processor, in the words of llama.cpp:
         * "CPU : NEON = 1 | DOTPROD = 1 |" and so on.
         */
        fun built(): String {
            load()
            return String(Jni.built(), Charsets.UTF_8).trim().trimEnd('|').trim()
        }

        /**
         * Reads the model in [path] into memory, which takes seconds. [contextTokens] is how much it should be
         * able to hold at once, as far as it was made for that much.
         *
         * With [AS_MANY_AS_FIT] for [threads], the model computes with as many as the cores are good for
         * that it may use at the moment, and looks again before every step: a phone takes cores away from
         * an app whose screen is off.
         */
        fun open(path: String, contextTokens: Int, threads: Int = AS_MANY_AS_FIT): NativeModel {
            load()
            val handle = Jni.open(path.toByteArray(Charsets.UTF_8), contextTokens, threads)
            if (handle == 0L) throw ModelException(ModelException.Reason.UNREADABLE, lastError())
            return NativeModel(handle)
        }

        /**
         * With how many threads a model computes when it may use the cores that are [allowed] and each
         * of them gets as much done as its number in [strengths] says, compared to the others. No
         * strengths at all for a machine that does not tell.
         */
        fun threads(strengths: List<Int>, allowed: List<Boolean>): Int {
            load()
            return Jni.threads(strengths.toIntArray(), allowed.toBooleanArray())
        }

        /**
         * Where in [text] the first letter stands that no model is allowed to write there: one that would
         * make a word of two alphabets, as no language has them. Null if there is none.
         *
         * A model that knows a hundred languages reaches into the wrong one now and then, in the middle of
         * a word. It is kept from it while it writes, and this is the rule that it is kept to.
         */
        fun strangeLetter(text: String): Int? {
            load()
            // Counted in characters as Unicode has them, of which an emoji is one.
            val at = Jni.strange(text.toByteArray(Charsets.UTF_8)).takeIf { it >= 0 } ?: return null
            return text.offsetByCodePoints(0, at)
        }

        /**
         * Which of some pieces could come after what was [written] of an answer, if they were all that a
         * model could write next: each with what the model makes of it, where one more is nearly three
         * times as likely.
         *
         * Next to words of two alphabets, a model is kept from a word in another alphabet than most of
         * its answer is in, unless at least half of what it could write next begins in that alphabet, and
         * hardly anything in the one of its answer: then it means it. Otherwise it is lost for a word, and
         * the next best thing it wanted to say is nearly always that word. For Latin and Greek words the half
         * is enough: a name can often be written in either.
         */
        fun mayFollow(written: String, pieces: Map<String, Float>): Set<String> {
            load()
            val all = pieces.keys.toList()
            val may = Jni.follows(
                written.toByteArray(Charsets.UTF_8),
                Array(all.size) { all[it].toByteArray(Charsets.UTF_8) },
                FloatArray(all.size) { pieces.getValue(all[it]) },
            )
            return all.filterIndexedTo(LinkedHashSet()) { at, _ -> may[at] }
        }

        private fun lastError(): String =
            String(Jni.error(), Charsets.UTF_8).trim().ifEmpty { "the model gave no reason" }
    }
}

/** The functions of airmesh_llm.cpp. */
internal object Jni {
    @JvmStatic external fun open(path: ByteArray, tokens: Int, threads: Int): Long
    @JvmStatic external fun close(handle: Long)
    @JvmStatic external fun error(): ByteArray
    @JvmStatic external fun built(): ByteArray
    @JvmStatic external fun describe(handle: Long): ByteArray
    @JvmStatic external fun template(handle: Long): ByteArray
    @JvmStatic external fun fact(handle: Long, which: Int): Int
    @JvmStatic external fun threads(strengths: IntArray, allowed: BooleanArray): Int
    @JvmStatic external fun strange(text: ByteArray): Int
    @JvmStatic external fun follows(text: ByteArray, pieces: Array<ByteArray>, logits: FloatArray): BooleanArray
    @JvmStatic external fun count(handle: Long, text: ByteArray): Int
    @JvmStatic external fun stop(handle: Long, stop: Boolean)
    @JvmStatic external fun start(
        handle: Long, roles: IntArray, contents: Array<ByteArray>, most: Int, temperature: Float, shape: ByteArray?, seed: Int, lane: Int,
    ): Int
    @JvmStatic external fun next(handle: Long): ByteArray?
}

/**
 * Puts the bytes of an answer together to text. A model writes in pieces that may end in the middle of
 * a letter, and that letter has to wait for its other half.
 */
internal class Letters {
    private var rest = ByteArray(0)

    fun feed(bytes: ByteArray): String {
        val all = rest + bytes
        val whole = wholeLength(all)
        rest = all.copyOfRange(whole, all.size)
        return String(all, 0, whole, Charsets.UTF_8)
    }

    /** At the end of an answer. Half a letter that waits for its other half then is not one and is left out. */
    fun end() {
        rest = ByteArray(0)
    }

    private fun wholeLength(bytes: ByteArray): Int {
        var start = bytes.size - 1
        while (start >= 0 && bytes.size - start < 4 && bytes[start].toInt() and 0xC0 == 0x80) start--
        if (start < 0) return bytes.size
        val first = bytes[start].toInt() and 0xFF
        val length = when {
            first >= 0xF0 -> 4
            first >= 0xE0 -> 3
            first >= 0xC0 -> 2
            else -> 1
        }
        return if (bytes.size - start < length) start else bytes.size
    }
}
