package com.airmesh.llm

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.random.Random

/** Who says something in a conversation with a model. The order is the one the library knows them by. */
enum class Speaker { RULES, PERSON, MODEL }

class Turn(val by: Speaker, val text: String)

/** How an answer should come out. */
class Wish(
    val maxTokens: Int = 512,
    /** Zero for the same answer every time. */
    val temperature: Float = 0.7f,
    /** A grammar in the notation of llama.cpp that the answer has to follow. */
    val shape: String? = null,
    val seed: Int = Random.nextInt(),
)

enum class End {
    /** The model said everything it wanted to. */
    FINISHED,

    /** It was not allowed to say more. */
    CUT_OFF,

    /** Somebody asked it to stop. */
    STOPPED,
}

class Answer(val text: String, val end: End, val promptTokens: Int, val reusedTokens: Int, val newTokens: Int)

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
            val started = Jni.start(
                handle,
                IntArray(turns.size) { turns[it].by.ordinal },
                Array(turns.size) { turns[it].text.toByteArray(Charsets.UTF_8) },
                wish.maxTokens,
                wish.temperature,
                wish.shape?.toByteArray(Charsets.UTF_8),
                wish.seed,
            )
            if (started != RUNNING) return ended("", started)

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
            ended(text.toString(), Jni.fact(handle, OUTCOME))
        }

    private fun ended(text: String, outcome: Int): Answer {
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
        return Answer(text, end, Jni.fact(handle, PROMPT_TOKENS), Jni.fact(handle, REUSED_TOKENS), Jni.fact(handle, NEW_TOKENS))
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
         */
        fun open(path: String, contextTokens: Int, threads: Int): NativeModel {
            load()
            val handle = Jni.open(path.toByteArray(Charsets.UTF_8), contextTokens, threads)
            if (handle == 0L) throw ModelException(ModelException.Reason.UNREADABLE, lastError())
            return NativeModel(handle)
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
    @JvmStatic external fun count(handle: Long, text: ByteArray): Int
    @JvmStatic external fun stop(handle: Long, stop: Boolean)
    @JvmStatic external fun start(
        handle: Long, roles: IntArray, contents: Array<ByteArray>, most: Int, temperature: Float, shape: ByteArray?, seed: Int,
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
