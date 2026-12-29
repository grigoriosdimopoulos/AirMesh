package com.airmesh.llm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VoiceTest {
    /** What comes out when a model writes [pieces] one after the other. */
    private fun heard(vararg pieces: String): Pair<String, Voice> {
        val voice = Voice()
        val shown = StringBuilder()
        pieces.forEach { shown.append(voice.feed(it)) }
        shown.append(voice.end())
        assertEquals(voice.text, shown.toString(), "what was shown piece by piece is the whole answer")
        return shown.toString() to voice
    }

    @Test
    fun `plain words pass as they are`() {
        assertEquals("The capital of France is Paris.", heard("The capital", " of France", " is Paris.").first)
        assertEquals("Γειά σου 🙂\n\nΔεύτερη γραμμή", heard("Γειά σου 🙂\n", "\nΔεύτερη γραμμή").first)
    }

    @Test
    fun `an answer does not begin with empty lines`() {
        assertEquals("Hello\n", heard("\n", "\n  ", "Hello\n").first)
    }

    @Test
    fun `what a model thinks aloud is not part of its answer`() {
        val (text, voice) = heard("<think>\nThe user wants a capital.\n</think>\n\nParis.")
        assertEquals("Paris.", text)
        assertTrue(voice.thought)
    }

    @Test
    fun `marks that arrive in pieces are recognised all the same`() {
        assertEquals("Paris.", heard("<", "thi", "nk>", "hm ", "hm", "</th", "ink", ">", "Par", "is.").first)
        assertEquals("Paris", heard("Paris<|im", "_end|>", "\n<|im_start|>user\nAnd Spain?").first)
    }

    @Test
    fun `what only looks like the beginning of a mark is kept`() {
        assertEquals("a < b and <b>bold</b> and <thin air", heard("a <", " b and <b>bold</b> and <thin", " air").first)
        assertEquals("ends with <", heard("ends with <").first)
        assertEquals("1 </s", heard("1 </s").first)
    }

    @Test
    fun `nothing counts after a model has ended its turn`() {
        val (text, voice) = heard("Done.", "<end_of_turn>", "\n<start_of_turn>user\nMore?")
        assertEquals("Done.", text)
        assertTrue(voice.ended)
        assertEquals("", voice.feed("again"))
    }

    @Test
    fun `thinking that never ends leaves no answer`() {
        val (text, voice) = heard("<think>", "I wonder and wonder", " and wonder")
        assertEquals("", text)
        assertTrue(voice.thought)
        assertFalse(voice.ended)
    }

    @Test
    fun `it can think more than once`() {
        assertEquals("One. Two.", heard("<think>a</think>One. <think>b</think>Two.").first)
    }
}

class LettersTest {
    private val smile = "🙂".toByteArray()

    @Test
    fun `a letter in several bytes waits for all of them`() {
        val letters = Letters()
        assertEquals("a", letters.feed(byteArrayOf('a'.code.toByte(), smile[0], smile[1])))
        assertEquals("", letters.feed(byteArrayOf(smile[2])))
        assertEquals("🙂b", letters.feed(byteArrayOf(smile[3], 'b'.code.toByte())))
        assertEquals("λ", letters.feed("λ".toByteArray()))
    }

    @Test
    fun `half a letter at the end of an answer is left out`() {
        val letters = Letters()
        assertEquals("μυ", letters.feed("μυ".toByteArray() + "ώ".toByteArray().take(1)))
        letters.end()
        assertEquals("ν", letters.feed("ν".toByteArray()), "and does not spoil the next answer")
    }
}
