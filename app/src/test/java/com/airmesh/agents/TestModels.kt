package com.airmesh.agents

import android.app.ActivityManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import com.airmesh.llm.Pace
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

/** Files as the makers of language models publish them, as far as the app looks into them by itself. */
object TestModels {

    /**
     * The first lines of a model in the GGUF format, followed by [weight] bytes of nothing where the
     * numbers of a real one are.
     */
    fun bytes(
        name: String? = "Gemma 3 1B",
        precision: Int = Q4_K_M,
        converses: Boolean = true,
        weight: Int = 4_096,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun number(value: Long, bytes: Int) = repeat(bytes) { out.write((value ushr (8 * it)).toInt() and 0xFF) }
        fun text(text: String) = text.toByteArray().let { number(it.size.toLong(), 8); out.write(it) }
        fun string(key: String, value: String) {
            text(key)
            number(8, 4)
            text(value)
        }
        fun whole(key: String, value: Long) {
            text(key)
            number(4, 4)
            number(value, 4)
        }
        val strings = listOfNotNull(
            "general.architecture" to "gemma3",
            name?.let { "general.name" to it },
            if (converses) "tokenizer.chat_template" to "{{ messages }}" else null,
        )
        val numbers = listOf(
            "general.file_type" to precision.toLong(),
            "gemma3.context_length" to 32_768L,
            "gemma3.block_count" to 26L,
            "gemma3.embedding_length" to 1_152L,
            "gemma3.attention.head_count" to 4L,
            "gemma3.attention.head_count_kv" to 1L,
        )
        out.write("GGUF".toByteArray())
        number(3, 4)
        number(0, 8)
        number((strings.size + numbers.size).toLong(), 8)
        strings.forEach { (key, value) -> string(key, value) }
        numbers.forEach { (key, value) -> whole(key, value) }
        out.write(ByteArray(weight))
        return out.toByteArray()
    }

    const val Q4_K_M = 15
    const val Q8_0 = 7

    /** How much memory the phone of the test has, which decides what the app thinks of a model. */
    fun phoneMemory(context: Context, bytes: Long) {
        val info = ActivityManager.MemoryInfo().apply {
            totalMem = bytes
            availMem = bytes / 2
        }
        shadowOf(context.getSystemService(ActivityManager::class.java)).setMemoryInfo(info)
    }
}

/**
 * Where the user picks a file from: something outside the app that knows what its files are called and
 * how large they are, and that hands them out to whoever was given their address.
 */
class Downloads : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val file = files[uri.lastPathSegment] ?: return null
        val known = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(known).apply { addRow(arrayOf<Any?>(file.name, file.length().takeIf { uri.lastPathSegment !in sizeless })) }
    }

    override fun getType(uri: Uri): String = "application/octet-stream"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        private const val AUTHORITY = "com.airmesh.test.downloads"
        private val files = ConcurrentHashMap<String, File>()
        private val sizeless = ConcurrentHashMap.newKeySet<String>()

        /** Every file that was asked for. */
        val asked = CopyOnWriteArrayList<Uri>()

        /** How much of each file was taken, in bytes. */
        private val taken = ConcurrentHashMap<Uri, AtomicLong>()

        fun taken(uri: Uri): Long = taken[uri]?.get() ?: 0

        /**
         * Puts a file where the user can pick it, and returns what Android tells the app when they do.
         * With [sized] off, nobody says how large it is, as it is with some places files come from.
         */
        fun offer(context: Context, name: String, content: ByteArray, sized: Boolean = true): Uri {
            val folder = File(context.cacheDir, "downloads").apply { mkdirs() }
            return offer(context, File(folder, name).apply { writeBytes(content) }, sized)
        }

        /** A file that lies somewhere already, such as a real model. */
        @Synchronized
        fun offer(context: Context, file: File, sized: Boolean = true): Uri {
            // Every test has an Android of its own, which knows nothing of the one before.
            Robolectric.setupContentProvider(Downloads::class.java, AUTHORITY)
            val key = "${files.size + 1}"
            files[key] = file
            if (!sized) sizeless += key
            val uri = Uri.parse("content://$AUTHORITY/document/$key")
            // The Android of the tests hands out what a file contains without asking where it comes from.
            shadowOf(context.contentResolver).registerInputStreamSupplier(uri) {
                asked += uri
                Counted(file.inputStream(), taken.getOrPut(uri) { AtomicLong() })
            }
            return uri
        }
    }
}

/** Notes how much of a file somebody has read. */
private class Counted(input: InputStream, private val count: AtomicLong) : FilterInputStream(input) {
    override fun read(): Int = super.read().also { if (it >= 0) count.incrementAndGet() }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = super.read(buffer, offset, length).also { if (it > 0) count.addAndGet(it.toLong()) }
}

/** Stands in for llama.cpp, which no test has a phone for: a model that thinks what the test tells it to. */
class TestMinds(val brain: ScriptedBrain = ScriptedBrain("Mind", thinkMs = 250)) : Minds {
    /** The files that were read into memory, in that order. */
    val opened = CopyOnWriteArrayList<String>()

    /** How much each of them was to hold at once. */
    val contexts = CopyOnWriteArrayList<Int>()

    /** How many are in memory at this moment. */
    @Volatile var inMemory = 0

    /** What reading the next model ends with, instead of a model. */
    @Volatile var failure: Throwable? = null

    /** What a model says about how its last thought went. */
    @Volatile var pace: Pace? = null

    override fun open(file: File, label: String, contextTokens: Int): OpenMind {
        failure?.let { throw it }
        check(file.isFile) { "$file is not there" }
        opened += file.name
        contexts += contextTokens
        synchronized(this) { inMemory++ }
        return object : OpenMind, Brain by brain {
            private var closed = false

            override val pace: Pace? get() = this@TestMinds.pace

            override suspend fun think(thought: Thought, onText: (String) -> Unit): String {
                check(!closed) { "the model has left the memory" }
                return brain.think(thought, onText)
            }

            override fun close() {
                check(!closed) { "closed twice" }
                closed = true
                synchronized(this@TestMinds) { inMemory-- }
            }
        }
    }
}
