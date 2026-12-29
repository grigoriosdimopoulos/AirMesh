package com.airmesh.agents

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import android.util.Log
import com.airmesh.llm.ModelCard
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** How a model goes with the memory of this phone. */
enum class Fit {
    EASY,

    /** It runs, and little is left for anything else. */
    TIGHT,

    /** Android will most likely end the app while it thinks. */
    TOO_BIG,
}

/** A language model on this phone. */
data class ModelFile(
    /** The name of its file, by which it is known. */
    val file: String,
    /** What it calls itself, such as "Gemma 3 1B". */
    val title: String,
    /** How fine its numbers are, such as "Q4_K_M". Coarser ones are smaller and worse. */
    val precision: String?,
    val bytes: Long,
    /** What it takes while it thinks. */
    val memoryBytes: Long,
    val fit: Fit,
    /** Made for conversations. Others only go on writing a text, which is of little use here. */
    val converses: Boolean,
) {
    /** What others get to see of it. */
    val label: String get() = listOfNotNull(title, precision).joinToString(" · ").take(Parcel.MAX_LABEL)
}

class ImportException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason {
        /** The file is something else. */
        NOT_A_MODEL,

        /** The phone is full. */
        NO_ROOM,
        UNREADABLE,
    }
}

/**
 * The models of this phone. They are files in the GGUF format that the user brings along, because the
 * app itself never goes online. All accounts of the phone share them.
 */
@Singleton
class ModelShelf @Inject constructor(@ApplicationContext private val context: Context) {

    /** Not part of any backup: a model is far too large for that. */
    val directory = File(context.noBackupFilesDir, "models")

    private val _files = MutableStateFlow<List<ModelFile>>(emptyList())
    val files: StateFlow<List<ModelFile>> = _files.asStateFlow()

    private val phoneMemory: Long by lazy {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        info.totalMem
    }

    fun path(file: String) = File(directory, file)

    /**
     * How much may still be written here. Android counts in what it would clear away for it, such as what
     * other apps keep only to be faster, and [claim] makes it do so.
     */
    private fun room(): Long {
        val storage = context.getSystemService(StorageManager::class.java)
        return try {
            storage.getAllocatableBytes(storage.getUuidForPath(directory))
        } catch (e: IOException) {
            directory.usableSpace
        } catch (e: RuntimeException) {
            // Some phones do not know this part of themselves.
            directory.usableSpace
        }
    }

    private fun claim(bytes: Long) {
        if (directory.usableSpace >= bytes) return
        val storage = context.getSystemService(StorageManager::class.java)
        try {
            storage.allocateBytes(storage.getUuidForPath(directory), bytes)
        } catch (e: IOException) {
            Log.w(TAG, "Android made no room for $bytes bytes", e)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Android made no room for $bytes bytes", e)
        }
    }

    /** Looks at what is there. Whatever is left of an import that was interrupted goes. */
    suspend fun refresh(): List<ModelFile> = withContext(Dispatchers.IO) {
        val found = directory.listFiles().orEmpty()
        found.filter { it.name.endsWith(PART) }.forEach { it.delete() }
        found.filter { it.isFile && it.name.endsWith(GGUF) }.mapNotNull(::describe).sortedBy { it.title.lowercase() }
            .also { _files.value = it }
    }

    /**
     * Copies the model that the user has picked into the app. [onProgress] gets the bytes copied and the size
     * of the whole, which is zero when nobody knows it.
     *
     * @throws ImportException
     */
    suspend fun import(uri: Uri, onProgress: (copied: Long, total: Long) -> Unit = { _, _ -> }): ModelFile =
        withContext(Dispatchers.IO) {
            directory.mkdirs()
            val (name, size) = facts(uri)
            val target = unused(name)
            val part = File(directory, target.name + PART)
            try {
                if (size > 0) {
                    if (room() < size + RESERVE_BYTES) throw ImportException(ImportException.Reason.NO_ROOM)
                    claim(size + RESERVE_BYTES)
                }
                val source = try {
                    context.contentResolver.openInputStream(uri)
                } catch (e: SecurityException) {
                    null
                } ?: throw ImportException(ImportException.Reason.UNREADABLE)
                BufferedInputStream(source, BUFFER_BYTES).use { input ->
                    // A film of two gigabytes is not copied first and looked at afterwards.
                    input.mark(MAGIC.size)
                    val start = ByteArray(MAGIC.size)
                    var read = 0
                    while (read < start.size) {
                        val count = input.read(start, read, start.size - read)
                        if (count < 0) break
                        read += count
                    }
                    if (read < start.size || !start.contentEquals(MAGIC)) throw ImportException(ImportException.Reason.NOT_A_MODEL)
                    input.reset()
                    part.outputStream().use { output ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        var copied = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            copied += count
                            onProgress(copied, size)
                        }
                    }
                }
                describe(part) ?: throw ImportException(ImportException.Reason.NOT_A_MODEL)
                if (!part.renameTo(target)) throw ImportException(ImportException.Reason.UNREADABLE)
                refresh()
                describe(target) ?: throw ImportException(ImportException.Reason.UNREADABLE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                val full = room() < RESERVE_BYTES
                throw ImportException(if (full) ImportException.Reason.NO_ROOM else ImportException.Reason.UNREADABLE, e)
            } catch (e: RuntimeException) {
                // Whoever hands out the file can fail in ways of their own, and may take their permission back.
                throw ImportException(ImportException.Reason.UNREADABLE, e)
            } finally {
                part.delete()
            }
        }

    suspend fun delete(file: String) {
        withContext(Dispatchers.IO) { path(file).delete() }
        refresh()
    }

    private fun describe(file: File): ModelFile? {
        val card = try {
            file.inputStream().use { ModelCard.read(it) }
        } catch (e: IOException) {
            Log.w(TAG, "${file.name} is not a model", e)
            return null
        }
        val bytes = file.length()
        val memory = card.memoryBytes(bytes, ModelHost.CONTEXT_TOKENS)
        val name = file.name.removeSuffix(PART).removeSuffix(GGUF)
        return ModelFile(
            file = file.name,
            title = (card.name?.trim()?.takeIf { it.length >= 3 } ?: name).take(MAX_TITLE),
            precision = card.precision,
            bytes = bytes,
            memoryBytes = memory,
            fit = when {
                memory <= phoneMemory * 55 / 100 -> Fit.EASY
                memory <= phoneMemory * 80 / 100 -> Fit.TIGHT
                else -> Fit.TOO_BIG
            },
            converses = card.converses,
        )
    }

    /** What the file is called where it comes from, and how large it is, as far as anybody says. */
    private fun facts(uri: Uri): Pair<String, Long> {
        var name: String? = null
        var size = 0L
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { row ->
                if (row.moveToFirst()) {
                    name = row.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 && !row.isNull(it) }?.let(row::getString)
                    size = row.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !row.isNull(it) }?.let(row::getLong) ?: 0L
                }
            }
        } catch (e: RuntimeException) {
            // Whoever offers the file may know nothing about it, or refuse to say.
            Log.w(TAG, "Nothing known about $uri", e)
        }
        return (name ?: uri.lastPathSegment ?: "model") to size
    }

    /** A file in the folder of the models that does not exist yet, with a name as close to [name] as files allow. */
    private fun unused(name: String): File {
        val clean = name.substringAfterLast('/').let { if (it.endsWith(GGUF, ignoreCase = true)) it.dropLast(GGUF.length) else it }.map { if (it.isLetterOrDigit() || it in "._-") it else '-' }
            .joinToString("").trim('.', '-').take(MAX_NAME).ifEmpty { "model" }
        return generateSequence(1) { it + 1 }.map { File(directory, if (it == 1) "$clean$GGUF" else "$clean-$it$GGUF") }.first { !it.exists() }
    }

    private companion object {
        const val TAG = "AirMeshModels"
        const val GGUF = ".gguf"
        const val PART = ".part"
        const val MAX_TITLE = 40
        const val MAX_NAME = 60
        const val BUFFER_BYTES = 1 shl 20
        const val RESERVE_BYTES = 64L shl 20
        val MAGIC = "GGUF".toByteArray()
    }
}
