package com.airmesh

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import com.airmesh.agents.AgencyEvent
import com.airmesh.agents.Agents
import com.airmesh.agents.Asked
import com.airmesh.agents.Mind
import com.airmesh.agents.Refusal
import com.airmesh.agents.ScriptedBrain
import com.airmesh.agents.Stage
import com.airmesh.agents.Standing
import com.airmesh.agents.Step
import com.airmesh.agents.TestMinds
import com.airmesh.agents.TestModels
import com.airmesh.llm.ModelException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/**
 * The agents of the real app among the agents of other phones. Only the model itself is played by
 * somebody who says what a test can check: no test has a phone to compute on.
 */
class AgentsInAppTest : AgentsAppTest() {
    private val minds = TestMinds(ScriptedBrain("Odysseus", thinkMs = 250))

    @Before
    fun modelsWithoutAPhone() {
        host.minds = minds
    }

    @Test
    fun `a model comes into the phone as a file`() {
        moveInAs("Odysseus")
        openAgents()
        film("agents-first", 6, 120)
        // Without a model and without anybody else there is nothing to give a task to.
        assertFalse(shows(string(R.string.task_new)))
        press(string(R.string.models_add))
        awaitText(string(R.string.models_none))
        pass(700)

        pick("holiday.mp4", ByteArray(50_000) { it.toByte() })
        awaitText(string(R.string.models_error_not_a_model))
        assertTrue(host.mind.value.model == null && agents.host.brain() == null)

        pick("gemma-3-1b-it-Q4_K_M.gguf", TestModels.bytes("Gemma 3 1B"))
        awaitText(string(R.string.models_chosen), substring = true)
        assertFalse("The complaint about the other file is gone", shows(string(R.string.models_error_not_a_model)))
        assertEquals("Gemma 3 1B · Q4_K_M", host.mind.value.model?.label)
        film("model", 6, 120)

        // A second one waits for its turn, and nothing asks for the memory of either as long as nobody thinks.
        pick("Qwen3 1.7B (Q8).GGUF", TestModels.bytes("Qwen3 1.7B", TestModels.Q8_0))
        awaitText("Qwen3 1.7B")
        assertEquals("Gemma 3 1B", host.mind.value.model?.title)
        tap("Qwen3 1.7B")
        until("the other one is chosen") { host.mind.value.model?.title == "Qwen3 1.7B" }
        assertEquals(Mind.State.ASLEEP, host.mind.value.state)
        assertTrue(minds.opened.isEmpty())

        pressOnSheet(string(R.string.models_use_none))
        until("none is chosen") { host.mind.value.model == null }
        closeSheet()
        awaitText(string(R.string.agent_no_model))
    }

    @Test
    fun `the agents of a mesh do a task together`() {
        moveInAs("Odysseus")
        val ariadne = Colleague("Ariadne", world)
        val nikos = Colleague("Nikos", world)
        befriend(ariadne, nikos)
        bringModel()
        hire(ariadne, nikos)
        awaitText("Ariadne 1B")
        assertTrue("Nobody is told about what they are looking at", alerts().isEmpty())
        film("mesh", 8, 120)

        val task = giveTask("Plan three days on Naxos")
        until("the answer is there") { stage(task) == Stage.DONE }
        awaitText(string(R.string.stage_done))
        awaitText(string(R.string.task_answer))
        film("task-done", 8, 120)

        // Everybody did one part of what the model of this phone made of the task, and it put them together.
        assertEquals(listOf(Asked.PLAN, Asked.PART, Asked.SUMMARY), minds.brain.thoughts.map { it.asked })
        assertEquals(listOf(Asked.PART), ariadne.brain!!.thoughts.map { it.asked })
        assertEquals(listOf(Asked.PART), nikos.brain!!.thoughts.map { it.asked })
        val answer = runBlocking { dao.task(task.toString()) }!!.result!!
        assertTrue(answer, answer.startsWith("Odysseus summed up 3 parts."))
        for (who in listOf("Ariadne", "Nikos", "Odysseus")) assertTrue("$who is missing in: $answer", "$who did(Odysseus's plan, part " in answer)
        assertEquals(1, minds.opened.size)

        // What the agents told each other is no conversation between people.
        assertTrue(ariadne.inbox.isEmpty() && nikos.inbox.isEmpty())
        val chat = runBlocking { session.database.chats().byNode(ariadne.node.toString()) }!!
        assertEquals(listOf("Hello from Ariadne"), runBlocking { session.database.messages().inChat(chat.id).first() }.map { it.text })
        // The page of the task was open, so nobody has to be told that it is over.
        assertTrue(alerts().isEmpty())
        assertEquals(0, runBlocking { dao.watchUnseen().first() })
    }

    @Test
    fun `a task that ends while nobody looks is announced`() {
        moveInAs("Odysseus")
        val ariadne = Colleague("Ariadne", world)
        // She is not done before the user has looked away.
        val lookedAway = Job().also { ariadne.brain!!.gate = it }
        befriend(ariadne)
        bringModel()
        hire(ariadne)
        val task = giveTask("Plan three days on Naxos")
        until("Ariadne has her part") { ariadne.served.isNotEmpty() }
        awaitText(string(R.string.stage_waiting))
        film("task-waiting", 8, 120)
        press(R.string.back)
        tap(string(R.string.tab_chats))
        pass(600)
        assertEquals(Stage.WAITING, stage(task))
        assertTrue(alerts().isEmpty())
        lookedAway.complete()

        until("the user is told") { alerts().isNotEmpty() }
        assertEquals(string(R.string.agent_alert_done), title(alerts().single()))
        assertEquals(Stage.DONE, stage(task))
        until("the tab says so") { showsMark(news(1)) }

        val open = shadowOf(alerts().single().contentIntent).savedIntent
        compose.runOnUiThread { getInstrumentation().callActivityOnNewIntent(compose.activity, open) }
        awaitText(string(R.string.task_answer))
        until("the notification is gone") { alerts().isEmpty() }
        press(R.string.back)
        awaitText(string(R.string.agent_mine))
        assertFalse(showsMark(news(1)))
    }

    @Test
    fun `the agent works for the mesh of somebody else`() {
        moveInAs("Odysseus")
        val zoe = Colleague("Zoe", world)
        befriend(zoe)
        bringModel()
        tap(string(R.string.tab_chats))
        pass(600)

        runBlocking { zoe.agency.invite(session.identity.address, "Odysseus") }
        until("the user is told") { alerts().isNotEmpty() }
        assertEquals(string(R.string.agent_alert_invited, "Zoe"), title(alerts().single()))
        val open = shadowOf(alerts().single().contentIntent).savedIntent
        compose.runOnUiThread { getInstrumentation().callActivityOnNewIntent(compose.activity, open) }
        awaitText(string(R.string.serve_invited, "Zoe"))
        pass(900)
        film("invited", 6, 120)
        assertTrue("What is on the screen needs no notification", alerts().isEmpty())
        press(string(R.string.serve_accept))
        until("Zoe knows") { zoe.members.singleOrNull()?.standing == Standing.JOINED }
        assertEquals("Gemma 3 1B · Q4_K_M", zoe.members.single().profile?.model)

        val task = runBlocking { zoe.agency.start("Find a ferry to Naxos", council = false, helpers = listOf(session.identity.node), withMe = true, mayShare = true, waitMs = 60_000) }
        until("Zoe has her answer") { zoe.task(task)?.stage == Stage.DONE }
        val part = zoe.parts(task).single { it.helper == session.identity.node }
        assertEquals(Step.DONE, part.step)
        assertTrue(part.result, part.result!!.startsWith("Odysseus did(Zoe's plan, part "))
        assertEquals("Odysseus", part.credit?.name)
        assertEquals("Gemma 3 1B · Q4_K_M", part.credit?.model)
        scrollTo(app.resources.getQuantityString(R.plurals.serve_count, 1, 1))
        film("served", 6, 120)
        assertTrue("Work for others is no news for the user", alerts().isEmpty())

        // The user decides whether the agent takes anything, and Zoe does without it then.
        scrollTo(string(R.string.serve_open))
        press(string(R.string.serve_open))
        until("Zoe knows") { zoe.members.single().profile?.open == false }
        val next = runBlocking { zoe.agency.start("Find a room on Naxos", council = false, helpers = listOf(session.identity.node), withMe = true, mayShare = true, waitMs = 60_000) }
        until("Zoe has her answer") { zoe.task(next)?.stage == Stage.DONE }
        val refused = zoe.parts(next).single { it.helper == session.identity.node }
        assertEquals(Refusal.PAUSED, refused.refusal)
        assertEquals("The model of this phone was not asked again", 1, minds.brain.thoughts.size)
    }

    @Test
    fun `a helper with a mesh of its own shares its part`() {
        moveInAs("Odysseus")
        val zoe = Colleague("Zoe", world)
        val ariadne = Colleague("Ariadne", world)
        val nikos = Colleague("Nikos", world)
        befriend(zoe, ariadne, nikos)
        bringModel()
        hire(ariadne, nikos)
        runBlocking { zoe.agency.invite(session.identity.address, "Odysseus") }
        until("Zoe has asked") { runBlocking { dao.lead(zoe.node.toString()) } != null }
        scrollTo(string(R.string.serve_invited, "Zoe"))
        press(string(R.string.serve_accept))
        // She hears that the agent she asked for has two of its own.
        until("Zoe knows the mesh behind her helper") { zoe.members.singleOrNull()?.profile?.crew == 2 }

        val task = runBlocking { zoe.agency.start("Plan three days on Naxos", council = false, helpers = listOf(session.identity.node), withMe = false, mayShare = true, waitMs = 60_000) }
        until("Zoe has her answer") { zoe.task(task)?.stage == Stage.DONE }
        val part = zoe.parts(task).single()
        assertEquals(2, part.shared)
        assertEquals(setOf("Ariadne", "Nikos"), part.credit!!.helpers.map { it.name }.toSet())
        assertEquals(setOf("Ariadne 1B", "Nikos 1B"), part.credit!!.helpers.map { it.model }.toSet())
        // The agent in the middle splits and does its share, and what comes back needs no model to be put together.
        assertEquals(listOf(Asked.PLAN, Asked.PART), minds.brain.thoughts.map { it.asked })
        for (who in listOf("Ariadne", "Nikos", "Odysseus")) assertTrue(part.result, "$who did(Odysseus's plan, part " in part.result!!)

        // The task of somebody else can be looked at like one's own.
        scrollTo("Plan three days on Naxos")
        tap("Plan three days on Naxos")
        awaitText(string(R.string.task_for, "Zoe"))
        awaitText(string(R.string.task_parts))
        film("sub-orchestrator", 8, 120)
    }

    @Test
    fun `a helper far away is reached through its own lead`() {
        moveInAs("Odysseus")
        val ariadne = Colleague("Ariadne", world)
        // Nikos is in the room of Ariadne and has never met the phone of the user.
        val nikos = Colleague("Nikos", world)
        nikos.meet(ariadne)
        until("they know each other") { ariadne.peers.any { it.name == "Nikos" } && nikos.peers.any { it.name == "Ariadne" } }
        runBlocking { ariadne.agency.invite(nikos.address, "Nikos") }
        until("Nikos was asked") { nikos.events.any { it is AgencyEvent.Invited } }
        runBlocking { nikos.agency.answer(ariadne.node, joins = true) }
        until("Nikos is in") { ariadne.members.singleOrNull()?.standing == Standing.JOINED }

        befriend(ariadne)
        bringModel()
        hire(ariadne)
        scrollTo(app.resources.getQuantityString(R.plurals.crew_sub, 1, 1))

        val task = giveTask("Plan three days on Naxos")
        until("the answer is there") { stage(task) == Stage.DONE }
        val part = runBlocking { dao.parts(task.toString()) }.single { it.helper == ariadne.node.toString() }
        assertEquals(1, part.shared)
        assertEquals(listOf(Asked.PART), nikos.brain!!.thoughts.map { it.asked })
        val answer = runBlocking { dao.task(task.toString()) }!!.result!!
        assertTrue(answer, "Nikos did(Ariadne's plan, part " in answer)
        awaitText(string(R.string.stage_done))
        scrollTo(app.resources.getQuantityString(R.plurals.step_shared, 1, 1))
        film("far-helper", 8, 120)
    }

    @Test
    fun `whoever has no agent is not made to wait`() {
        moveInAs("Odysseus")
        // One phone has the app without a model, the other one an app from before there were agents.
        val nikos = Colleague("Nikos", world, brain = null)
        val old = Friend("Markos", world)
        befriend(nikos)
        old.meet(app)
        until("Markos knows the phone") { old.peers.any { it.name == "Odysseus" } }
        old.write(ownKey, "Hello from Markos")
        awaitText("Hello from Markos")
        bringModel()

        scrollTo(string(R.string.crew_invite))
        press(string(R.string.crew_invite))
        awaitText(string(R.string.invite_title))
        pass(700)
        compose.onAllNodesWithText("Markos").onLast().performClickAndPass()
        until("it arrived") { old.inbox.size == 1 }
        // What an old app shows as a message says what it is, in words for people.
        assertTrue(old.inbox.last().text.startsWith(Agents.NOTICE))
        assertTrue("Update AirMesh" in old.inbox.last().text.lineSequence().first())
        compose.onAllNodesWithText("Nikos").onLast().performClickAndPass()
        until("Nikos was asked") { nikos.events.any { it is AgencyEvent.Invited } }
        runBlocking { nikos.agency.answer(session.identity.node, joins = true) }
        until("Nikos is in") { member(nikos)?.standing == Standing.JOINED.code }
        closeSheet()
        scrollTo(string(R.string.crew_no_model))
        awaitText(string(R.string.crew_asked))

        // Neither of them can take a part, so the agent of this phone does the task alone and at once.
        val task = giveTask("Plan three days on Naxos") { assertTrue(shows(string(R.string.task_alone))) }
        until("the answer is there") { stage(task) == Stage.DONE }
        assertEquals(listOf(Asked.ANSWER), minds.brain.thoughts.map { it.asked })
        assertNull(nikos.served.firstOrNull())
        assertEquals(1, old.inbox.size)
        awaitText("Odysseus did(Plan three days on Naxos)")
    }

    @Test
    fun `a task can be taken back while the model thinks`() {
        moveInAs("Odysseus")
        bringModel()
        minds.brain.thinkMs = 60_000
        val task = giveTask("Plan three days on Naxos")
        until("the model thinks") { host.mind.value.state == Mind.State.THINKING }
        awaitText(string(R.string.stage_working))
        film("task-working", 6, 120)
        press(string(R.string.task_cancel))
        awaitText(string(R.string.task_cancel_question))
        pass(400)
        pressOnSheet(string(R.string.task_cancel))
        until("the task is over") { stage(task) == Stage.CANCELLED }
        awaitText(string(R.string.stage_cancelled))
        // The model stops in the middle of its sentence and is there for the next task.
        until("the model is free") { host.mind.value.state == Mind.State.AWAKE }
        assertEquals(1, minds.brain.started)
        assertEquals(0, minds.brain.finished)
        assertTrue("Nobody is told what they did themselves", alerts().isEmpty())

        press(R.string.back)
        awaitText(string(R.string.mind_awake))
        minds.brain.thinkMs = 200
        val next = giveTask("Find a ferry to Naxos")
        until("the answer is there") { stage(next) == Stage.DONE }
        awaitText("Odysseus did(Find a ferry to Naxos)")
        assertEquals(1, minds.opened.size)
    }

    @Test
    fun `a model that cannot be read ends the task and not the app`() {
        moveInAs("Odysseus")
        bringModel()
        minds.failure = ModelException(ModelException.Reason.UNREADABLE, "not for this phone")
        val task = giveTask("Plan three days on Naxos")
        until("the task is over") { stage(task) == Stage.FAILED }
        awaitText(string(R.string.stage_failed))
        awaitText(string(R.string.trouble_brain))
        assertEquals(Mind.State.BROKEN, host.mind.value.state)
        press(R.string.back)
        awaitText(string(R.string.mind_broken))
    }
}
