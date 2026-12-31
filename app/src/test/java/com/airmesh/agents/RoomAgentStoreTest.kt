package com.airmesh.agents

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.data.AirMeshDatabase
import com.airmesh.data.HabitsEntity
import com.airmesh.data.LetterEntity
import com.airmesh.mesh.Identity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** What an agent knows has to be in the file of its account exactly as it was told. */
@RunWith(AndroidJUnit4::class)
class RoomAgentStoreTest {
    private val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AirMeshDatabase::class.java).build()
    private var written = 0
    private val store = RoomAgentStore(database) { written++ }
    private val dao = database.agents()

    private val zoe = Identity.generate()
    private val nikos = Identity.generate()

    @After
    fun end() = database.close()

    private fun task(from: Identity? = zoe, stage: Stage = Stage.WAITING, finishedAt: Long? = null) = Task(
        id = UUID.randomUUID(),
        from = from?.node,
        text = "Plan three days on Naxos",
        context = "Four friends in June",
        council = true,
        path = listOf(zoe.node, nikos.node),
        budgetMs = 900_000,
        hops = 2,
        stage = stage,
        createdAt = 1_000,
        waitUntil = 901_000,
        result = "An answer\n\n## with parts",
        trouble = Trouble.TOO_LATE,
        finishedAt = finishedAt,
        workMs = 42_000,
        deeds = listOf(
            Deed("weather", "Νάξος", Deed.Outcome.DONE),
            Deed("page", "https://example.org/ferries?from=Piraeus&to=Naxos", Deed.Outcome.REFUSED),
            Deed("search", "ferry: Piraeus 7:30 😀", Deed.Outcome.OFFLINE, by = "Αριάδνη"),
        ),
        offers = listOf(
            Offer(Offer.Kind.SMS, to = "+306971234567", name = "Μαρία", text = "Θα αργήσω 10 λεπτά 😀: μην περιμένεις"),
            Offer(Offer.Kind.ALARM, to = "12345", text = "γυμναστήριο", from = 450),
            Offer(Offer.Kind.EVENT, text = "Διακοπές", from = 1_800_000_000_000, until = 1_800_172_800_000, whole = true),
        ),
    )

    private fun part(task: Task, index: Int = 0, step: Step = Step.DONE) = Part(
        id = UUID.randomUUID(),
        taskId = task.id,
        index = index,
        helper = nikos.node,
        helperName = "Nikos",
        text = "Find the ferries",
        step = step,
        shared = 2,
        result = "The morning ferry",
        credit = Credit("Nikos", "Qwen3 1.7B · Q4_K_M", 21_000, listOf(Credit("Zoe", null, 3_000), Credit("Eleni", "Gemma 3 1B", 5_000, listOf(Credit("Ion", "x", 1))))),
        refusal = Refusal.BUSY,
        sentAt = 2_000,
        endedAt = 30_000,
        deeds = listOf(Deed("calculator", "17 * 23", Deed.Outcome.DONE), Deed("news", "", Deed.Outcome.NOTHING, by = "Nikos")),
    )

    @Test
    fun `everything comes back the way it was written`() = runBlocking {
        assertEquals(Habits(), store.habits())
        val member = Member(nikos.node, "Nikos", nikos.address, Standing.JOINED, Profile("Qwen3 1.7B", "history", open = false, crew = 3, hands = listOf("weather", "search")), since = 77)
        val asked = Member(zoe.node, "Zoe", zoe.address, Standing.ASKED, profile = null, since = 78)
        val lead = Lead(zoe.node, "Zoe", zoe.address, Standing.JOINED, since = 79)
        val task = task()
        val plain = Task(UUID.randomUUID(), from = null, text = "Alone", stage = Stage.PLANNING, createdAt = 5)
        val part = part(task)
        val bare = Part(UUID.randomUUID(), plain.id, 1, nikos.node, "Nikos", "", Step.WAITING)
        store.atOnce {
            store.save(member)
            store.save(asked)
            store.save(lead)
            store.save(task)
            store.save(plain)
            store.save(part)
            store.save(bare)
        }
        assertNull("Nobody has said anything about the internet yet", dao.watchOnline().first())
        dao.save(HabitsEntity(open = false, sharing = false, gift = "travel", online = true))

        assertEquals(Habits(open = false, sharing = false, gift = "travel"), store.habits())
        assertEquals(true, dao.watchOnline().first())
        assertEquals(member, store.member(nikos.node))
        assertEquals(asked, store.member(zoe.node))
        assertEquals(setOf(member, asked), store.members().toSet())
        assertEquals(lead, store.lead(zoe.node))
        assertEquals(listOf(lead), store.leads())
        assertEquals(task, store.task(task.id))
        assertEquals(plain, store.task(plain.id))
        assertEquals(part, store.part(part.id))
        assertEquals(listOf(part), store.parts(task.id))
        assertEquals(bare, store.part(bare.id))
        // Somebody whose phone was never near can still be answered later: the way to them is kept.
        assertEquals(nikos.address, store.member(nikos.node)!!.address)
        assertNull(store.member(Identity.generate().node))
        assertNull(store.task(UUID.randomUUID()))
    }

    @Test
    fun `what belongs together is written together or not at all`() = runBlocking {
        val task = task()
        try {
            store.atOnce {
                store.save(task)
                store.save(part(task))
                dao.post(LetterEntity(UUID.randomUUID().toString(), nikos.address, "a parcel", 1))
                error("the phone goes off")
            }
            fail()
        } catch (e: IllegalStateException) {
            assertEquals("the phone goes off", e.message)
        }
        assertNull(store.task(task.id))
        assertTrue(store.parts(task.id).isEmpty())
        assertTrue("A parcel about something that never happened must not leave", dao.letters().isEmpty())
        assertEquals("Nobody is told of what was not written", 0, written)

        store.atOnce {
            store.save(task)
            dao.post(LetterEntity("7", nikos.address, "a parcel", 1))
        }
        assertEquals(1, written)
        assertEquals(listOf("7"), dao.letters().map { it.id })
        dao.posted("7")
        assertTrue(dao.letters().isEmpty())
    }

    @Test
    fun `tasks go with their parts, and what was done for others goes after a while`() = runBlocking {
        val own = task(from = null, stage = Stage.DONE, finishedAt = 10)
        val old = task(stage = Stage.DONE, finishedAt = 10)
        val recent = task(stage = Stage.FAILED, finishedAt = 500)
        val running = task(stage = Stage.WAITING)
        listOf(own, old, recent, running).forEach { task ->
            store.save(task)
            store.save(part(task, 0))
            store.save(part(task, 1, Step.ARRIVED))
        }
        assertEquals(setOf(running.id), store.openTasks().map { it.id }.toSet())

        store.removeServed(endedBefore = 100)
        assertNull(store.task(old.id))
        assertTrue("Its parts are of no use without it", store.parts(old.id).isEmpty())
        assertEquals("What the user asked for stays until they delete it", own, store.task(own.id))
        assertEquals(recent, store.task(recent.id))
        assertEquals("Nobody throws away what is still being worked on", running, store.task(running.id))
        assertEquals(2, store.parts(running.id).size)

        store.removeTask(own.id)
        assertNull(store.task(own.id))
        assertTrue(store.parts(own.id).isEmpty())
        assertEquals(2, store.parts(recent.id).size)
    }

    @Test
    fun `saving a task again does not hide that the user has not seen it`() = runBlocking {
        val task = task(from = null, stage = Stage.MERGING)
        store.save(task)
        dao.setUnseen(task.id.toString(), true)
        store.save(task.copy(stage = Stage.DONE, result = "Done"))
        assertEquals(1, dao.watchUnseen().first())
        assertEquals(Stage.DONE, store.task(task.id)!!.stage)
        dao.setUnseen(task.id.toString(), false)
        assertEquals(0, dao.watchUnseen().first())
        assertFalse(dao.task(task.id.toString())!!.unseen)
    }

    @Test
    fun `only names of tools are kept of what a phone says it lends`() = runBlocking {
        val hands = listOf("weather", "", "two words", "search", "x' OR 1=1", "page\nnews", "wikipedia")
        store.save(Member(nikos.node, "Nikos", nikos.address, Standing.JOINED, Profile("A", "", true, 0, hands), 1))
        assertEquals(listOf("weather", "search", "wikipedia"), store.member(nikos.node)!!.profile!!.hands)
        // Without any, and without having said anything at all.
        store.save(Member(nikos.node, "Nikos", nikos.address, Standing.JOINED, Profile("A", "", true, 0), 1))
        assertTrue(store.member(nikos.node)!!.profile!!.hands.isEmpty())
        store.save(Member(nikos.node, "Nikos", nikos.address, Standing.ASKED, null, 1))
        assertNull(store.member(nikos.node)!!.profile)
    }

    @Test
    fun `people leave without a trace`() = runBlocking {
        store.save(Member(nikos.node, "Nikos", nikos.address, Standing.JOINED, Profile("A", "", true, 0), 1))
        store.save(Lead(zoe.node, "Zoe", zoe.address, Standing.ASKED, 1))
        store.save(Member(nikos.node, "Nikos the second", nikos.address, Standing.LEFT, null, 2))
        assertEquals("The same phone is the same person", listOf("Nikos the second"), store.members().map { it.name })
        assertEquals(Standing.LEFT, store.member(nikos.node)!!.standing)
        store.removeMember(nikos.node)
        store.removeLead(zoe.node)
        assertTrue(store.members().isEmpty() && store.leads().isEmpty())
    }
}
