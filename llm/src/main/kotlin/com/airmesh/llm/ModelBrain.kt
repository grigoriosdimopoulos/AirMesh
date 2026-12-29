package com.airmesh.llm

import com.airmesh.agents.Brain
import com.airmesh.agents.BrainException
import com.airmesh.agents.Calls
import com.airmesh.agents.Thought
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * How fast a model was with one thought: how many tokens it had to read and how many it wrote, how long
 * each took, and with how many threads it computed on how many cores that it was allowed to use.
 */
data class Pace(val read: Int, val readMs: Long, val written: Int, val writeMs: Long, val threads: Int = 0, val cores: Int = 0)

/** Lets an agent think with a model that is in the memory of this phone. */
class ModelBrain(
    private val engine: NativeModel,
    override val model: String,
    /** Where the computing is done, which keeps a thread busy for as long as it takes. */
    private val worker: CoroutineDispatcher = Dispatchers.IO,
) : Brain {
    /**
     * Such a model thinks aloud before it answers unless it is asked not to. Gemma 4 only does when it
     * is asked to, which nobody does here.
     */
    private val thinksAloud = "<think>" in engine.template || ("enable_thinking" in engine.template && "<|turn>" !in engine.template)

    /** How the last thought went that was thought to its end. */
    @Volatile var pace: Pace? = null
        private set

    override suspend fun think(thought: Thought, onText: (String) -> Unit): String {
        val shaped = thought.lines > 0 || thought.choice.isNotEmpty() || thought.options.isNotEmpty()
        val wish = Wish(
            maxTokens = thought.maxTokens + if (thinksAloud && !shaped) THINKING_TOKENS else 0,
            temperature = thought.temperature,
            shape = numbered(thought.lines) ?: chosen(thought.choice) ?: picked(thought.options),
            apart = thought.apart,
        )
        val voice = Voice()
        val over = AtomicBoolean(false)
        val answer = coroutineScope {
            // Reading the question can take longer than writing a word, and has to stop as well.
            val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    if (!over.get()) engine.stop()
                }
            }
            try {
                withContext(worker) {
                    try {
                        engine.answer(turns(thought, wish.maxTokens), wish, goOn = { isActive && !voice.ended }) { piece ->
                            voice.feed(piece).let { if (it.isNotEmpty()) onText(it) }
                        }
                    } catch (e: ModelException) {
                        throw BrainException(e.message ?: "the model failed", e)
                    } catch (e: IllegalStateException) {
                        throw BrainException("the model is gone", e)
                    }
                }
            } finally {
                over.set(true)
                watcher.cancel()
            }
        }
        voice.end().let { if (it.isNotEmpty()) onText(it) }
        pace = Pace(
            answer.promptTokens - answer.reusedTokens, answer.readMs, answer.newTokens, answer.writeMs, answer.threads, answer.cores,
        )
        val text = voice.text.trim()
        if (text.isEmpty()) throw BrainException(if (voice.thought) "the model thought and did not answer" else "the model said nothing")
        return if (answer.end == End.CUT_OFF && !shaped) rounded(text) else text
    }

    private fun turns(thought: Thought, answerTokens: Int): List<Turn> {
        val rules = own(if (thinksAloud) thought.rules + " /no_think" else thought.rules)
        val room = engine.contextTokens - answerTokens - FRAME_TOKENS
        val shown = thought.examples.flatMap { listOf(Turn(Speaker.PERSON, own(it.question)), Turn(Speaker.MODEL, own(it.answer))) }
        // Everything that is said to the model, turn by turn, and what it wrote in between.
        val said = listOf(thought.question) + thought.rounds.map { it.heard }
        val wrote = thought.rounds.map { own(it.wrote) }
        val all = said.flatten()
        val sizes = all.map { engine.count(it.text) }
        val fixed = engine.count(rules) + shown.sumOf { engine.count(it.text) + TURN_TOKENS } +
            wrote.sumOf { engine.count(it) + 2 * TURN_TOKENS } +
            all.indices.filter { !all[it].mayShrink }.sumOf { sizes[it] }
        val soft = all.indices.filter { all[it].mayShrink }
        var most = Int.MAX_VALUE
        if (fixed + soft.sumOf { sizes[it] } > room && soft.isNotEmpty()) {
            // Everything that may be shortened gets the same room at most, and what is short already stays.
            val budget = maxOf(room - fixed, soft.size * LEAST_TOKENS)
            most = (LEAST_TOKENS..budget).lastOrNull { cap -> soft.sumOf { minOf(sizes[it], cap) } <= budget } ?: LEAST_TOKENS
        }
        var index = 0
        val texts = said.map { passages ->
            passages.joinToString("") { passage ->
                val size = sizes[index++]
                val text = if (passage.mayShrink && size > most) shortened(passage.text, most.toDouble() / size) else passage.text
                if (passage.foreign) Turn.foreign(text) else own(text)
            }
        }
        return buildList {
            add(Turn(Speaker.RULES, rules))
            addAll(shown)
            add(Turn(Speaker.PERSON, texts.first()))
            wrote.forEachIndexed { round, text ->
                add(Turn(Speaker.MODEL, text))
                add(Turn(Speaker.PERSON, texts[round + 1]))
            }
        }
    }

    companion object {
        /** What a model may use to think aloud on top of its answer. */
        private const val THINKING_TOKENS = 400

        /** What the marks around a conversation take, and a little to be sure. */
        private const val FRAME_TOKENS = 64

        /** What the marks around one more turn take. */
        private const val TURN_TOKENS = 8
        private const val LEAST_TOKENS = 48

        /** A grammar for [lines] lines that are numbered from 1, each with something in it. */
        internal fun numbered(lines: Int): String? = if (lines <= 0) null else buildString {
            append("root ::= ")
            for (line in 1..lines) {
                if (line > 1) append(" \"\\n\" ")
                append("\"$line. \" line")
            }
            append("\nline ::= [^\\n]+\n")
        }

        /**
         * A grammar for lines that begin with one of [names], a colon and a space, or for the one word
         * that says that none of them is needed. See [com.airmesh.agents.Calls].
         */
        internal fun chosen(names: List<String>): String? = if (names.isEmpty()) null else buildString {
            val call = "call"
            append("root ::= \"${Calls.NONE}\" | $call")
            repeat(Calls.MOST - 1) { append(" (\"\\n\" $call)?") }
            append("\n$call ::= (")
            append(names.joinToString(" | ") { "\"${it.filter { char -> char.isLetterOrDigit() || char == '_' }}\"" })
            append(") \": \" [^\\n]+\n")
        }

        /** A grammar for exactly one of [lines], or for the one word that says that none of them is wanted. */
        internal fun picked(lines: List<String>): String? = if (lines.isEmpty()) null else buildString {
            append("root ::= \"${Calls.NONE}\"")
            lines.forEach { line ->
                // In the notation of the grammar, a backslash and a quotation mark stand for themselves only with a backslash in front.
                append(" | \"").append(line.filter { it >= ' ' }.replace("\\", "\\\\").replace("\"", "\\\"")).append('"')
            }
            append('\n')
        }

        /** What the app itself says to a model has none of the marks that stand around what others wrote. */
        private fun own(text: String) = text.filter { it != Turn.FOREIGN_BEGINS && it != Turn.FOREIGN_ENDS }

        /** [text] cut to about [share] of it, at the end of a word. */
        internal fun shortened(text: String, share: Double): String {
            val keep = (text.length * share * 0.92).toInt().coerceIn(0, text.length)
            val cut = text.take(keep)
            val word = cut.lastIndexOfAny(charArrayOf(' ', '\n'))
            return (if (word > keep / 2) cut.take(word) else cut.trimEnd { it.isHighSurrogate() }).trimEnd() + " …"
        }

        /** An answer that was cut off in the middle of a sentence ends with the last one that is whole. */
        internal fun rounded(text: String): String {
            val end = text.indexOfLast { it in ".!?;…。！？\n" }
            return if (end >= text.length * 3 / 5) text.take(end + 1).trimEnd() else "$text…"
        }
    }
}
