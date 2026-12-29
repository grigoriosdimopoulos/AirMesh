package com.airmesh.llm

/**
 * What of the words of a model is meant for whoever asked. Some models think aloud before they answer,
 * and some go on after their answer with the marks that would end it, when they are asked in a way
 * they were not taught.
 */
internal class Voice {
    private val pending = StringBuilder()
    private val said = StringBuilder()
    /** The mark that ends what it is thinking aloud at this moment, if it is. */
    private var thinking: String? = null
    private var begun = false

    /** The model has written something after which nothing is meant for anybody. */
    var ended = false
        private set

    /** Whether it thought aloud at all. */
    var thought = false
        private set

    /** Everything that was meant to be read so far. */
    val text: String get() = said.toString()

    /** Takes the next piece of what the model writes and returns what of it can be shown now. */
    fun feed(piece: String): String {
        if (ended) return ""
        pending.append(piece)
        val out = StringBuilder()
        while (true) {
            val until = thinking
            if (until != null) {
                val close = pending.indexOf(until)
                if (close < 0) {
                    // Only the end of what it thinks could be the beginning of the mark that ends it.
                    pending.delete(0, maxOf(0, pending.length - (until.length - 1)))
                    break
                }
                pending.delete(0, close + until.length)
                thinking = null
                continue
            }
            val (at, mark) = marks.map { pending.indexOf(it) to it }.filter { it.first >= 0 }.minByOrNull { it.first } ?: (-1 to "")
            if (at < 0) {
                val held = heldBack()
                out.append(pending, 0, pending.length - held)
                pending.delete(0, pending.length - held)
                break
            }
            out.append(pending, 0, at)
            pending.delete(0, at + mark.length)
            val closes = thoughts[mark]
            if (closes != null) {
                thinking = closes
                thought = true
            } else {
                ended = true
                pending.setLength(0)
                break
            }
        }
        return say(out.toString())
    }

    /** What was held back because it could have been the beginning of a mark. */
    fun end(): String {
        val rest = if (thinking != null || ended) "" else pending.toString()
        pending.setLength(0)
        return say(rest)
    }

    private fun say(text: String): String {
        // An answer does not begin with empty lines.
        val shown = if (begun) text else text.trimStart()
        if (shown.isNotEmpty()) begun = true
        said.append(shown)
        return shown
    }

    /** How much of the end of what is pending could be the beginning of a mark. */
    private fun heldBack(): Int {
        for (length in minOf(pending.length, LONGEST - 1) downTo 1) {
            val tail = pending.substring(pending.length - length)
            if (marks.any { it.startsWith(tail) }) return length
        }
        return 0
    }

    private companion object {
        /** How models begin to think aloud, and how each of them ends it. */
        val thoughts = mapOf("<think>" to "</think>", "<|channel>thought" to "<channel|>")

        /** After any of these that does not begin a thought, the model is talking to itself. */
        val marks = thoughts.keys + listOf(
            "<|im_end|>", "<|im_start|>", "<end_of_turn>", "<start_of_turn>", "<|eot_id|>", "<|endoftext|>",
            "<|end_of_text|>", "<|end|>", "<|user|>", "<|assistant|>", "</s>", "<｜end▁of▁sentence｜>", "<turn|>", "<|turn>",
        )
        val LONGEST = marks.maxOf { it.length }
    }
}
