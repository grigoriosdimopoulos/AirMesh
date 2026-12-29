package com.airmesh.llm

import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModelCardTest {

    /** Writes the beginning of a GGUF file the way the format is defined. */
    private class File(version: Int = 3, entries: Long? = null, private val count: Int = 0) {
        val out = ByteArrayOutputStream()

        init {
            out.write("GGUF".toByteArray())
            number(version.toLong(), 4)
            number(0, 8)
            number(entries ?: count.toLong(), 8)
        }

        fun number(value: Long, bytes: Int) = apply { repeat(bytes) { out.write((value ushr (8 * it)).toInt() and 0xFF) } }
        fun text(text: String) = apply { text.toByteArray().let { number(it.size.toLong(), 8); out.write(it) } }
        fun string(key: String, value: String) = text(key).number(8, 4).text(value)
        fun whole(key: String, value: Long, type: Int = 4, bytes: Int = 4) = text(key).number(type.toLong(), 4).number(value, bytes)
        fun strings(key: String, values: List<String>) =
            text(key).number(9, 4).number(8, 4).number(values.size.toLong(), 8).also { values.forEach(::text) }
        fun floats(key: String, count: Int) =
            text(key).number(9, 4).number(6, 4).number(count.toLong(), 8).also { repeat(count) { number(it.toLong(), 4) } }
        fun read() = ModelCard.read(out.toByteArray().inputStream())
    }

    @Test
    fun `the first lines of a model tell what it is`() {
        val card = File(count = 9)
            .string("general.architecture", "llama")
            .string("general.name", " SmolLM2 360M Instruct ")
            .string("general.size_label", "360M")
            .whole("general.file_type", 15)
            .whole("llama.context_length", 8192)
            .strings("tokenizer.ggml.tokens", listOf("<s>", "</s>", "γεια", "🙂"))
            .floats("tokenizer.ggml.scores", 4)
            .text("general.quantized").number(7, 4).number(1, 1)
            .string("tokenizer.chat_template", "{% for message in messages %}".repeat(100))
            .read()
        assertEquals("SmolLM2 360M Instruct", card.name)
        assertEquals("llama", card.architecture)
        assertEquals("360M", card.size)
        assertEquals("Q4_K_M", card.precision)
        assertEquals(8192, card.contextTokens)
        assertTrue(card.converses)
    }

    @Test
    fun `the first lines also tell how much memory a conversation takes`() {
        val card = File(count = 5)
            .string("general.architecture", "gemma3")
            .whole("gemma3.block_count", 26)
            .whole("gemma3.embedding_length", 1152)
            .whole("gemma3.attention.head_count", 4)
            .whole("gemma3.attention.head_count_kv", 1, type = 10, bytes = 8)
            .read()
        // A key and a value in every layer, as wide as one of the four heads, in two bytes a number.
        assertEquals(2L * 26 * 288 * 2, card.bytesPerToken)
        val megabyte = 1L shl 20
        assertEquals(800 * megabyte + 4_096 * 29_952L + 192 * megabyte, card.memoryBytes(800 * megabyte, 4_096))

        // A model that does not say is taken to need what models of its size usually do.
        val silent = File(count = 1).string("general.architecture", "odd").read()
        assertNull(silent.bytesPerToken)
        assertTrue(silent.memoryBytes(800 * megabyte, 4_096) in 1_100 * megabyte..1_600 * megabyte)
    }

    @Test
    fun `the model of the tests is read like any other`() {
        val card = Models.file.inputStream().use { ModelCard.read(it) }
        assertEquals("llama", card.architecture)
        assertEquals("Q4_K_M", card.precision)
        assertTrue(card.name!!.contains("SmolLM2", ignoreCase = true), card.name)
        assertEquals(8_192, card.contextTokens)
        assertTrue(card.converses)
        assertEquals(2L * 30 * (576 / 9 * 3) * 2, card.bytesPerToken)
        assertTrue(card.memoryBytes(Models.file.length(), 2_048) in 250L * (1 shl 20)..400L * (1 shl 20))
    }

    @Test
    fun `a model may leave out anything`() {
        val card = File(count = 1).whole("gemma3.context_length", 32768, type = 10, bytes = 8).read()
        assertNull(card.name)
        assertNull(card.precision)
        assertNull(card.contextTokens, "without a family nobody knows whose length that is")
        assertFalse(card.converses)
    }

    @Test
    fun `anything else is not a model`() {
        assertFailsWith<NotAModelException> { ModelCard.read("PK\u0003\u0004 some archive".toByteArray().inputStream()) }
        assertFailsWith<NotAModelException> { ModelCard.read(ByteArray(0).inputStream()) }
        assertFailsWith<NotAModelException> { ModelCard.read("GGUF".toByteArray().inputStream()) }
        // From a machine that writes its numbers the other way round.
        assertFailsWith<NotAModelException> { File(version = 0x03000000).read() }
        assertFailsWith<NotAModelException> { File(entries = 5, count = 1).string("general.name", "Half").read() }
        assertFailsWith<NotAModelException> { File(entries = Long.MAX_VALUE).read() }
        assertFailsWith<NotAModelException> { File(count = 1).text("general.name").number(8, 4).number(1L shl 40, 8).read() }
        assertFailsWith<NotAModelException> { File(count = 1).text("odd").number(99, 4).read() }
    }
}
