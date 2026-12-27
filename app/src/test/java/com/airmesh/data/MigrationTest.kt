package com.airmesh.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.UpdateTest
import com.airmesh.mesh.Identity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Room compares the tables with what it expects whenever it opens a file, so opening it is half of the test. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class MigrationTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `chats and numbers survive, keys and packets do not`() = runBlocking {
        UpdateTest.writeOldDatabase(app, "old.db")
        val database = AirMeshDatabase.open(app, "old.db")

        val chats = database.chats().summaries().first()
        assertEquals(listOf("Nikos", "Ariadne"), chats.map { it.name })
        assertEquals("See you at the harbour", chats.last().lastText)
        assertEquals("half a thought", chats.first().draft)
        val ariadne = database.chats().get(1)!!
        assertNull(ariadne.code)
        assertNull(ariadne.node)
        assertFalse(ariadne.confirmed)

        assertEquals(listOf("On my way", "Are you there?", "See you at the harbour"), database.messages().inChat(1).first().map { it.text })
        assertEquals(7, database.days().total().first().sent)
        assertTrue(database.phones().all().isEmpty())
        assertTrue(database.packets().ids().isEmpty())
        assertTrue(database.packets().announces().isEmpty())
        database.close()
    }

    /** Whoever writes under the old name with a new key is somebody new until the user says otherwise. */
    @Test
    fun `new chats fit in next to the old ones`() = runBlocking {
        UpdateTest.writeOldDatabase(app, "old.db")
        val database = AirMeshDatabase.open(app, "old.db")
        val address = Identity.generate().address
        val id = database.chats().insert(
            ChatEntity(name = "Ariadne", nameKey = "ariadne", code = address.code.value, address = address, node = "${address.node}", createdAt = 3),
        )
        assertEquals(address, database.chats().get(id)!!.address)
        assertEquals(1L, database.chats().withoutKey("ariadne")!!.id)
        database.close()
    }
}
