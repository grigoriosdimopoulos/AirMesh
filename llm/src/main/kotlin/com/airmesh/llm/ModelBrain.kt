package com.airmesh.llm

import com.airmesh.agents.Brain
import com.airmesh.agents.BrainException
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
    /** Such a model thinks aloud before it answers unless it is asked not to. */
    private val thinksAloud = "enable_thinking" in engine.template || "<think>" in engine.template

    /** How the last thought went that was thought to its end. */
    @Volatile var pace: Pace? = null
        private set

    override suspend fun think(thought: Thought, onText: (String) -> Unit): String {
        val wish = Wish(
            maxTokens = thought.maxTokens + if (thinksAloud && thought.lines == 0) THINKING_TOKENS else 0,
            temperature = thought.temperature,
            shape = numbered(thought.lines),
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
        return if (answer.end == End.CUT_OFF && thought.lines == 0) rounded(text) else text
    }

    private fun turns(thought: Thought, answerTokens: Int): List<Turn> {
        val rules = if (thinksAloud) thought.rules + " /no_think" else thought.rules
        val room = engine.contextTokens - answerTokens - FRAME_TOKENS
        val sizes = thought.question.map { engine.count(it.text) }
        val shown = thought.example?.let { listOf(Turn(Speaker.PERSON, it.question), Turn(Speaker.MODEL, it.answer)) }.orEmpty()
        val fixed = engine.count(rules) + shown.sumOf { engine.count(it.text) + TURN_TOKENS } +
            thought.question.indices.filter { !thought.question[it].mayShrink }.sumOf { sizes[it] }
        val soft = thought.question.indices.filter { thought.question[it].mayShrink }
        var most = Int.MAX_VALUE
        if (fixed + soft.sumOf { sizes[it] } > room && soft.isNotEmpty()) {
            // Everything that may be shortened gets the same room at most, and what is short already stays.
            val budget = maxOf(room - fixed, soft.size * LEAST_TOKENS)
            most = (LEAST_TOKENS..budget).lastOrNull { cap -> soft.sumOf { minOf(sizes[it], cap) } <= budget } ?: LEAST_TOKENS
        }
        val question = thought.question.indices.joinToString("") { index ->
            val passage = thought.question[index]
            if (passage.mayShrink && sizes[index] > most) shortened(passage.text, most.toDouble() / sizes[index]) else passage.text
        }
        return listOf(Turn(Speaker.RULES, rules)) + shown + Turn(Speaker.PERSON, question)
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
