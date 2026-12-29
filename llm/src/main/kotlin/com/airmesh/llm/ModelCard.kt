package com.airmesh.llm

import java.io.BufferedInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream

/** The file is not a model in the GGUF format, or one from a time or a machine this app does not know. */
class NotAModelException(message: String) : IOException(message)

/**
 * What the file of a model says about itself in its first lines, which can be read without loading
 * the gigabytes that follow.
 */
class ModelCard(
    /** As its makers call it, such as "SmolLM2 360M Instruct". */
    val name: String?,
    /** The family it belongs to, such as "llama" or "gemma3". */
    val architecture: String?,
    /** How many parameters it has, the way people say it: "360M", "1B". */
    val size: String?,
    /** How much its numbers were shortened, such as "Q4_K_M". */
    val precision: String?,
    /** How many tokens it was made to hold at once. */
    val contextTokens: Int?,
    /** Whether it was taught to take turns with somebody, which a model for bare text was not. */
    val converses: Boolean,
    /** How many bytes it needs to remember one token of a conversation, or null when the file does not say. */
    val bytesPerToken: Long? = null,
) {
    /** Roughly how much memory it takes to run the model from a file of [fileBytes] with room for [tokens]. */
    fun memoryBytes(fileBytes: Long, tokens: Int): Long =
        fileBytes + (bytesPerToken ?: (fileBytes / 8_192)) * tokens + WORKSPACE_BYTES

    companion object {
        private const val MAGIC = 0x46554747 // "GGUF" the way a phone reads four bytes as a number
        private const val STRING = 8
        private const val ARRAY = 9

        /** Sizes of the values of each type, as far as they are the same for every value. */
        private val sizes = mapOf(0 to 1, 1 to 1, 2 to 2, 3 to 2, 4 to 4, 5 to 4, 6 to 4, 7 to 1, 10 to 8, 11 to 8, 12 to 8)

        private const val MAX_ENTRIES = 100_000L
        private const val MAX_TEXT = 4L shl 20

        private val precisions = mapOf(
            0 to "F32", 1 to "F16", 2 to "Q4_0", 3 to "Q4_1", 7 to "Q8_0", 8 to "Q5_0", 9 to "Q5_1", 10 to "Q2_K",
            11 to "Q3_K_S", 12 to "Q3_K_M", 13 to "Q3_K_L", 14 to "Q4_K_S", 15 to "Q4_K_M", 16 to "Q5_K_S",
            17 to "Q5_K_M", 18 to "Q6_K", 19 to "IQ2_XXS", 20 to "IQ2_XS", 21 to "Q2_K_S", 22 to "IQ3_XS",
            23 to "IQ3_XXS", 24 to "IQ1_S", 25 to "IQ4_NL", 26 to "IQ3_S", 27 to "IQ3_M", 28 to "IQ2_S", 29 to "IQ2_M",
            30 to "IQ4_XS", 31 to "IQ1_M", 32 to "BF16", 36 to "TQ1_0", 37 to "TQ2_0",
        )

        /** Reads the beginning of [input], which stays open. */
        fun read(input: InputStream): ModelCard {
            val reader = Reader(if (input is BufferedInputStream) input else BufferedInputStream(input, 1 shl 16))
            try {
                if (reader.u32() != MAGIC.toLong()) throw NotAModelException("not a GGUF file")
                val version = reader.u32()
                if (version !in 2..0xFFFF) throw NotAModelException("GGUF of version $version")
                reader.u64() // How many tensors follow.
                val entries = reader.u64()
                if (entries !in 0..MAX_ENTRIES) throw NotAModelException("$entries entries")

                val texts = HashMap<String, String>()
                val numbers = HashMap<String, Long>()
                repeat(entries.toInt()) {
                    val key = reader.text(1 shl 16)
                    when (val type = reader.u32().toInt()) {
                        STRING -> if (key == TEMPLATE) reader.skipText().also { texts[key] = "" } else texts[key] = reader.text(MAX_TEXT)
                        ARRAY -> reader.skipArray()
                        // Whole numbers of any size, which is all that is asked for here.
                        0, 2, 4, 5, 10, 11 -> numbers[key] = reader.number(sizes.getValue(type))
                        else -> reader.skip((sizes[type] ?: throw NotAModelException("value of type $type")).toLong())
                    }
                }
                val architecture = texts["general.architecture"]
                // Every layer remembers a key and a value for every token, in two bytes a number.
                val layers = numbers["$architecture.block_count"]
                val width = numbers["$architecture.embedding_length"]
                val heads = numbers["$architecture.attention.head_count"]
                val sharedHeads = numbers["$architecture.attention.head_count_kv"] ?: heads
                val perToken = if (layers != null && width != null && heads != null && sharedHeads != null &&
                    layers in 1..1_000 && width in 1..100_000 && heads in 1..1_000 && sharedHeads in 1..heads
                ) {
                    2 * layers * (width / heads * sharedHeads) * 2
                } else {
                    null
                }
                return ModelCard(
                    name = texts["general.name"]?.trim()?.takeIf { it.isNotEmpty() },
                    architecture = architecture,
                    size = texts["general.size_label"]?.trim()?.takeIf { it.isNotEmpty() },
                    precision = numbers["general.file_type"]?.let { precisions[it.toInt()] },
                    contextTokens = numbers["$architecture.context_length"]?.takeIf { it in 1..Int.MAX_VALUE }?.toInt(),
                    converses = TEMPLATE in texts,
                    bytesPerToken = perToken,
                )
            } catch (e: EOFException) {
                throw NotAModelException("the file ends too early")
            }
        }

        private const val TEMPLATE = "tokenizer.chat_template"

        /** What a model needs to compute, next to itself and what it remembers. */
        private const val WORKSPACE_BYTES = 192L shl 20
    }

    private class Reader(private val input: InputStream) {
        private val buffer = ByteArray(8)

        fun number(bytes: Int): Long {
            var read = 0
            while (read < bytes) {
                val now = input.read(buffer, read, bytes - read)
                if (now < 0) throw EOFException()
                read += now
            }
            var value = 0L
            for (i in bytes - 1 downTo 0) value = value shl 8 or (buffer[i].toLong() and 0xFF)
            return value
        }

        fun u32(): Long = number(4)

        /** Never as much as would not fit. */
        fun u64(): Long = number(8).also { if (it < 0) throw NotAModelException("a number that is too large") }

        fun text(most: Long): String {
            val length = u64()
            if (length > most) throw NotAModelException("a text of $length bytes")
            val bytes = ByteArray(length.toInt())
            var read = 0
            while (read < bytes.size) {
                val now = input.read(bytes, read, bytes.size - read)
                if (now < 0) throw EOFException()
                read += now
            }
            return String(bytes, Charsets.UTF_8)
        }

        fun skipText() = skip(u64())

        fun skipArray() {
            val type = u32().toInt()
            val count = u64()
            when (type) {
                STRING -> repeat(count.coerceToCount()) { skipText() }
                ARRAY -> repeat(count.coerceToCount()) { skipArray() }
                else -> skip(Math.multiplyExact(count, (sizes[type] ?: throw NotAModelException("values of type $type")).toLong()))
            }
        }

        private fun Long.coerceToCount(): Int =
            if (this > 50_000_000) throw NotAModelException("a list of $this") else toInt()

        fun skip(bytes: Long) {
            var left = bytes
            while (left > 0) {
                val skipped = input.skip(left)
                if (skipped > 0) {
                    left -= skipped
                } else {
                    if (input.read() < 0) throw EOFException()
                    left--
                }
            }
        }
    }
}
