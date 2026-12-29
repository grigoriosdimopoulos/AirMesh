package com.airmesh

import com.airmesh.agents.Downloads
import com.airmesh.agents.Mind
import com.airmesh.agents.Minds
import com.airmesh.agents.NativeMinds
import com.airmesh.agents.PhoneProcessor
import com.airmesh.agents.Stage
import com.airmesh.agents.Standing
import com.airmesh.agents.Step
import com.airmesh.llm.NativeModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Nothing is played here: the app thinks with a real language model, computed by llama.cpp the way a
 * phone does it. The model is the smallest there is, so what it says is not much, but it says it itself.
 */
class RealModelInAppTest : AgentsAppTest() {
    private val model = File(checkNotNull(System.getProperty("airmesh.llm.model")) { "run the tests with Gradle, which fetches a model" })

    @Test
    fun `a real model thinks for the user and for the mesh of somebody else`() {
        // A phone finds the engine inside the app. Here it is the one that was built for this machine.
        NativeModel.load(checkNotNull(System.getProperty("airmesh.llm.library")))
        // With one thread, because the machine is busy with the other tests: see ModelHost.threads.
        val native = NativeMinds(PhoneProcessor(app))
        host.minds = Minds { file, label, tokens, _ -> native.open(file, label, tokens, 1) }
        moveInAs("Odysseus")
        val zoe = Colleague("Zoe", world)
        befriend(zoe)
        bringModel(Downloads.offer(app, model))
        val chosen = host.mind.value.model!!
        assertEquals(model.length(), chosen.bytes)
        assertTrue("It is made for conversations", chosen.converses)
        assertEquals(Mind.State.ASLEEP, host.mind.value.state)

        val task = giveTask("What is the capital of Greece? Answer in one short sentence.")
        until("the model has answered", seconds = 120) { stage(task)?.open == false }
        val own = runBlocking { dao.task(task.toString()) }!!
        assertEquals("${own.trouble}", Stage.DONE, Stage.of(own.stage))
        assertTrue(own.result, own.result!!.trim().length > 5)
        assertTrue(own.workMs > 0)
        awaitText(string(R.string.task_answer))
        film("real-model", 6, 120)
        println("The model of the test said: ${own.result}")

        // And the agent of somebody else gets a real answer out of this phone.
        press(R.string.back)
        runBlocking { zoe.agency.invite(session.identity.address, "Odysseus") }
        until("Zoe has asked") { runBlocking { dao.lead(zoe.node.toString()) } != null }
        scrollTo(string(R.string.serve_invited, "Zoe"))
        press(string(R.string.serve_accept))
        until("Zoe knows") { zoe.members.singleOrNull()?.standing == Standing.JOINED }
        assertEquals(chosen.label, zoe.members.single().profile?.model)
        val asked = runBlocking { zoe.agency.start("Name one Greek island.", council = true, helpers = listOf(session.identity.node), withMe = false, mayShare = false, waitMs = 0) }
        until("Zoe has her answer", seconds = 120) { zoe.task(asked)?.stage?.open == false }
        val part = zoe.parts(asked).single()
        assertEquals("${part.refusal}", Step.DONE, part.step)
        assertTrue(part.result, part.result!!.trim().length > 3)
        assertEquals(chosen.label, part.credit?.model)
        assertEquals("One model was read once", Mind.State.AWAKE, host.mind.value.state)
    }
}
