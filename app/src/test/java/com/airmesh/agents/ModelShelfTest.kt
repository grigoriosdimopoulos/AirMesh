package com.airmesh.agents

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.AirMeshApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** How the files of models get into the app, and what it makes of them. */
@RunWith(AndroidJUnit4::class)
class ModelShelfTest {
    private val app: AirMeshApp = ApplicationProvider.getApplicationContext()

    @Before
    fun begin() {
        TestModels.phoneMemory(app, 8L shl 30)
        runBlocking { app.sessions.await() }
    }

    private fun shelf() = ModelShelf(app)

    private fun reasonOf(shelf: ModelShelf, uri: Uri): ImportException.Reason = runBlocking {
        try {
            shelf.import(uri)
            fail("It was taken")
            throw IllegalStateException()
        } catch (e: ImportException) {
            e.reason
        }
    }

    @Test
    fun `a model is copied into the app and says what it is`() = runBlocking {
        val shelf = shelf()
        val bytes = TestModels.bytes("Gemma 3 1B", weight = 3_000_000)
        val steps = ArrayList<Pair<Long, Long>>()
        val model = shelf.import(Downloads.offer(app, "gemma-3-1b-it-Q4_K_M.gguf", bytes)) { copied, total -> steps += copied to total }

        assertEquals("gemma-3-1b-it-Q4_K_M.gguf", model.file)
        assertEquals("Gemma 3 1B", model.title)
        assertEquals("Q4_K_M", model.precision)
        assertEquals("Gemma 3 1B · Q4_K_M", model.label)
        assertEquals(bytes.size.toLong(), model.bytes)
        assertTrue(model.converses)
        assertEquals(Fit.EASY, model.fit)
        assertTrue("Thinking takes more than the file", model.memoryBytes > model.bytes + (100L shl 20))
        assertTrue(shelf.path(model.file).readBytes().contentEquals(bytes))
        assertEquals(listOf(model), shelf.files.value)

        // The user sees it grow.
        assertTrue(steps.size >= 3)
        assertEquals(steps.map { it.first }.sorted(), steps.map { it.first })
        assertEquals(bytes.size.toLong() to bytes.size.toLong(), steps.last())
        assertEquals("Nothing is left of the copying", listOf(model.file), shelf.directory.list()!!.toList())
        // Too large for any backup, so they lie where Android makes none.
        assertEquals(File(app.noBackupFilesDir, "models"), shelf.directory)
    }

    @Test
    fun `whatever is not a model stays outside`() {
        val shelf = shelf()
        val film = Downloads.offer(app, "holiday.mp4", ByteArray(FILM_BYTES) { it.toByte() })
        assertEquals(ImportException.Reason.NOT_A_MODEL, reasonOf(shelf, film))
        // It begins like a model, and that is all.
        val torn = Downloads.offer(app, "torn.gguf", TestModels.bytes().copyOf(40))
        assertEquals(ImportException.Reason.NOT_A_MODEL, reasonOf(shelf, torn))
        val empty = Downloads.offer(app, "empty.gguf", ByteArray(0))
        assertEquals(ImportException.Reason.NOT_A_MODEL, reasonOf(shelf, empty))
        assertEquals(ImportException.Reason.UNREADABLE, reasonOf(shelf, Uri.parse("content://nobody.there/7")))

        assertTrue(shelf.directory.list().orEmpty().isEmpty())
        assertTrue(shelf.files.value.isEmpty())
        assertEquals(1, Downloads.asked.count { it == film })
        assertTrue("The film was not copied to find that out: ${Downloads.taken(film)} bytes were read", Downloads.taken(film) < FILM_BYTES / 2)
    }

    @Test
    fun `names are made safe and never take the place of another model`() = runBlocking {
        val shelf = shelf()
        val first = shelf.import(Downloads.offer(app, "Gemma 3 (1B) [Q4].GGUF", TestModels.bytes("Gemma 3 1B")))
        val second = shelf.import(Downloads.offer(app, "Gemma 3 (1B) [Q4].GGUF", TestModels.bytes("Gemma 3 1B", TestModels.Q8_0)))
        assertEquals("Gemma-3--1B---Q4.gguf", first.file)
        assertEquals("Gemma-3--1B---Q4-2.gguf", second.file)
        assertEquals("Q4_K_M", shelf.files.value.first { it.file == first.file }.precision)
        assertEquals("Q8_0", second.precision)

        // A model that does not say its name is called like its file, and one that was never made to talk is marked.
        val nameless = shelf.import(Downloads.offer(app, "../../mystery model.gguf", TestModels.bytes(name = null, converses = false)))
        assertEquals("mystery-model.gguf", nameless.file)
        assertEquals("mystery-model", nameless.title)
        assertFalse(nameless.converses)
        assertTrue(shelf.directory.list()!!.all { File(shelf.directory, it).parentFile == shelf.directory })
    }

    @Test
    fun `a file of unknown size comes in all the same`() = runBlocking {
        val shelf = shelf()
        val steps = ArrayList<Pair<Long, Long>>()
        val bytes = TestModels.bytes("Gemma 3 1B", weight = 50_000)
        val model = shelf.import(Downloads.offer(app, "gemma.gguf", bytes, sized = false)) { copied, total -> steps += copied to total }
        assertEquals(bytes.size.toLong(), model.bytes)
        assertEquals(bytes.size.toLong() to 0L, steps.last())
    }

    @Test
    fun `what a model takes is measured against the memory of the phone`() = runBlocking {
        val gemma = Downloads.offer(app, "gemma.gguf", TestModels.bytes("Gemma 3 1B"))
        // The file is tiny, but a conversation and the workspace of the engine take about 300 MB.
        assertEquals(Fit.EASY, shelf().import(gemma).fit)
        TestModels.phoneMemory(app, 512L shl 20)
        assertEquals(Fit.TIGHT, shelf().refresh().single().fit)
        TestModels.phoneMemory(app, 256L shl 20)
        assertEquals(Fit.TOO_BIG, shelf().refresh().single().fit)
    }

    @Test
    fun `the shelf is read from what lies in its folder`() = runBlocking {
        val folder = shelf().directory.apply { mkdirs() }
        File(folder, "b.gguf").writeBytes(TestModels.bytes("Qwen3 1.7B"))
        File(folder, "a.gguf").writeBytes(TestModels.bytes("gemma 3 1B"))
        // Left behind by a copy that Android ended, and by somebody who put a film there.
        File(folder, "c.gguf.part").writeBytes(TestModels.bytes("Half"))
        File(folder, "film.gguf").writeBytes(ByteArray(1_000))
        File(folder, "notes.txt").writeText("nothing")

        val shelf = shelf()
        assertEquals(listOf("gemma 3 1B", "Qwen3 1.7B"), shelf.refresh().map { it.title })
        assertFalse(File(folder, "c.gguf.part").exists())

        shelf.delete("a.gguf")
        assertEquals(listOf("b.gguf"), shelf.files.value.map { it.file })
        assertFalse(File(folder, "a.gguf").exists())
    }

    private companion object {
        /** Much more than the app reads at once. */
        const val FILM_BYTES = 6 shl 20
    }
}
