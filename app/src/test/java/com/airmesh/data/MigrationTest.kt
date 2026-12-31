package com.airmesh.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.UpdateTest
import com.airmesh.agents.Deed
import com.airmesh.agents.Habits
import com.airmesh.agents.Offer
import com.airmesh.agents.Profile
import com.airmesh.agents.RoomAgentStore
import com.airmesh.agents.Stage
import com.airmesh.agents.Step
import com.airmesh.mesh.Identity
import com.airmesh.phone.Gate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.UUID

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

    /** Version 3.1 had agents and no tools for them. */
    @Test
    fun `what the agents knew before they had tools is still there`() = runBlocking {
        val nikos = Identity.generate()
        val task = UUID.fromString("00000000-0000-0000-0000-0000000000a1")
        val part = UUID.fromString("00000000-0000-0000-0000-0000000000b1")
        UpdateTest.writeDatabase(app, "agents.db", version = 4) { db ->
            db.execSQL(
                "INSERT INTO crew_members VALUES (?, 'Nikos', ?, 1, 1, 'Qwen3 1.7B', 'history', 1, 2, 77)",
                arrayOf(nikos.node.toString(), KeyConverters().fromAddress(nikos.address)),
            )
            db.execSQL("INSERT INTO agent_habits VALUES (0, 0, 1, 'travel')")
            db.execSQL(
                "INSERT INTO agent_tasks VALUES ('$task', NULL, 'Plan three days on Naxos', '', 0, '', 900000, 2, ${Stage.DONE.code}, 5, NULL, " +
                    "'An answer', NULL, 9, 4000, 1)",
            )
            db.execSQL(
                "INSERT INTO agent_parts VALUES ('$part', '$task', 0, '${nikos.node}', 'Nikos', 'Find the ferries', ${Step.DONE.code}, 0, " +
                    "'At seven', NULL, NULL, 6, 8)",
            )
        }
        val database = AirMeshDatabase.open(app, "agents.db")
        val store = RoomAgentStore(database)

        assertEquals(Habits(open = false, sharing = true, gift = "travel"), store.habits())
        // The internet stays off until the user says otherwise, whatever version they come from.
        assertEquals(false, database.agents().watchOnline().first())
        assertEquals(Profile("Qwen3 1.7B", "history", open = true, crew = 2, hands = emptyList()), store.member(nikos.node)!!.profile)
        val kept = store.task(task)!!
        assertEquals("An answer", kept.result)
        assertTrue(kept.deeds.isEmpty())
        assertTrue(database.agents().task("$task")!!.unseen)
        assertEquals(listOf("At seven" to emptyList<Deed>()), store.parts(task).map { it.result to it.deeds })

        // And what the new version adds fits in next to it.
        val deeds = listOf(Deed("weather", "Naxos", Deed.Outcome.DONE), Deed("search", "ferry", Deed.Outcome.OFFLINE, by = "Nikos"))
        store.save(kept.copy(deeds = deeds))
        store.save(store.part(part)!!.copy(deeds = deeds.take(1)))
        assertEquals(deeds, store.task(task)!!.deeds)
        assertEquals(deeds.take(1), store.part(part)!!.deeds)
        assertTrue("Saving it again does not make it seen", database.agents().task("$task")!!.unseen)
        database.close()
    }

    /** Version 3.2 had tools that look things up, and none that read the phone. */
    @Test
    fun `the tools that read the phone start closed, whatever the agent was allowed before`() = runBlocking {
        UpdateTest.writeDatabase(app, "tools.db", version = 5) { db ->
            db.execSQL("INSERT INTO agent_habits VALUES (0, 1, 0, 'cooking', 1)")
        }
        val database = AirMeshDatabase.open(app, "tools.db")
        val dao = database.agents()

        val habits = dao.habits()!!
        assertEquals(Habits(open = true, sharing = false, gift = "cooking"), RoomAgentStore(database).habits())
        assertTrue("The internet stays as the owner had it", habits.online)
        assertEquals("Nothing on the phone is read before the owner says so", "", habits.tools)
        assertEquals(emptySet<String>(), Gate.read(habits.tools))

        // And there is room for what the agent is asked to keep in mind.
        assertTrue(dao.jots().isEmpty())
        dao.add(JotEntity(list = "", text = "Το αυτοκίνητο είναι στο 3ο υπόγειο", at = 5))
        dao.add(JotEntity(list = "ψώνια", text = "γάλα", at = 6))
        dao.add(JotEntity(list = "ψώνια", text = "ψωμί", at = 7))
        val kept = dao.jots()
        assertEquals(listOf("" to "Το αυτοκίνητο είναι στο 3ο υπόγειο", "ψώνια" to "γάλα", "ψώνια" to "ψωμί"), kept.map { it.list to it.text })
        assertEquals("Each has a number of its own", 3, kept.map { it.id }.toSet().size)
        dao.removeJots(listOf(kept[1].id))
        assertEquals(listOf("Το αυτοκίνητο είναι στο 3ο υπόγειο", "ψωμί"), dao.jots().map { it.text })
        database.close()
    }

    /** Version 3.3 had tools that read the phone, and none that do anything on it. */
    @Test
    fun `what the agent knew before it could act is still there, and its new tools start closed`() = runBlocking {
        val task = UUID.fromString("00000000-0000-0000-0000-0000000000c1")
        UpdateTest.writeDatabase(app, "senses.db", version = 6) { db ->
            db.execSQL("INSERT INTO agent_habits VALUES (0, 1, 1, '', 0, 'calendar battery notes')")
            db.execSQL(
                "INSERT INTO agent_tasks VALUES ('$task', NULL, 'Τι έχω αύριο;', '', 0, '', 900000, 2, ${Stage.DONE.code}, 5, NULL, " +
                    "'Τίποτα', NULL, 9, 0, 0, '')",
            )
            db.execSQL("INSERT INTO agent_jots VALUES (1, 'ψώνια', 'γάλα', 5)")
        }
        val database = AirMeshDatabase.open(app, "senses.db")
        val dao = database.agents()
        val store = RoomAgentStore(database)

        // What was switched on stays on, and nothing that acts is on before the owner says so.
        assertEquals(setOf("calendar", "battery", "notes"), Gate.read(dao.habits()!!.tools))
        assertEquals(listOf("γάλα"), dao.jots().map { it.text })
        val kept = store.task(task)!!
        assertEquals("Τίποτα", kept.result)
        assertTrue(kept.offers.isEmpty())

        // There is room for what the agent gets ready for its owner to set going,
        val offers = listOf(
            Offer(Offer.Kind.CALL, to = "+302105550199", name = "Μαμά"),
            Offer(Offer.Kind.EVENT, text = "Οδοντίατρος", from = 1_800_000_000_000, until = 1_800_003_600_000),
        )
        store.save(kept.copy(offers = offers))
        assertEquals(offers, store.task(task)!!.offers)

        // and for what it is to remind them of.
        assertTrue(dao.reminders().isEmpty())
        val once = dao.add(ReminderEntity(text = "να βγάλω το φαγητό", at = 2_000, every = 0))
        val daily = dao.add(ReminderEntity(text = "το χάπι", at = 1_000, every = 1))
        assertEquals(listOf("το χάπι" to 1, "να βγάλω το φαγητό" to 0), dao.reminders().map { it.text to it.every })
        dao.moveReminder(daily, 86_401_000)
        assertEquals(listOf(once, daily), dao.reminders().map { it.id })
        assertEquals(86_401_000L, dao.reminder(daily)!!.at)
        dao.removeReminders(listOf(once))
        assertNull(dao.reminder(once))
        assertEquals(listOf("το χάπι"), dao.reminders().map { it.text })
        database.close()
    }

    /** Somebody who never opened the agents has nothing written down about them. */
    @Test
    fun `a phone that has no habits yet gets them with the tools closed`() = runBlocking {
        UpdateTest.writeDatabase(app, "bare.db", version = 5) { }
        val database = AirMeshDatabase.open(app, "bare.db")
        assertNull(database.agents().habits())
        assertTrue(database.agents().jots().isEmpty())
        database.close()
    }
}
