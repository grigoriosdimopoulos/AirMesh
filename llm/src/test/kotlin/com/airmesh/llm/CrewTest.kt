package com.airmesh.llm

import com.airmesh.agents.Stage
import com.airmesh.agents.Step
import com.airmesh.agents.Town
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The agents of several phones at work with a real model, which is one and the same for all of them here.
 * It is too small to say anything of use, so this is about everything around it.
 */
class CrewTest {

    @Test
    fun `a task goes down to the helper of a helper and comes back as one answer`() {
        val engine = Models.open()
        val street = Executors.newSingleThreadExecutor()
        val scope = CoroutineScope(street.asCoroutineDispatcher() + SupervisorJob())
        try {
            runBlocking {
                withTimeout(240_000) {
                    withContext(scope.coroutineContext.minusKey(kotlinx.coroutines.Job)) {
                        val town = Town(scope, System::currentTimeMillis, latencyMs = 20)
                        val anna = town.citizen("Anna", ModelBrain(engine, "SmolLM2 135M"))
                        val bob = town.citizen("Bob", ModelBrain(engine, "SmolLM2 135M"))
                        val dora = town.citizen("Dora", ModelBrain(engine, "SmolLM2 135M"))
                        bob.hire(dora)
                        anna.hire(bob)

                        val id = anna.agency.start("Give three tips for a good night's sleep.", helpers = listOf(bob.node))
                        while (anna.task(id).stage.open) delay(50)

                        val task = anna.task(id)
                        assertEquals(Stage.DONE, task.stage, "${task.trouble}")
                        assertTrue(task.result!!.length > 20, task.result)
                        val (fromBob, own) = anna.parts(id)
                        assertEquals(listOf(Step.DONE, Step.OWN), listOf(fromBob.step, own.step))
                        assertEquals(listOf("Dora"), fromBob.credit!!.helpers.map { it.name }, "Bob shared his part with Dora")
                        assertEquals("SmolLM2 135M", fromBob.credit!!.model)
                        assertEquals(listOf(Stage.DONE), bob.served.map { it.stage })
                        assertEquals(listOf(Stage.DONE), dora.served.map { it.stage })
                        assertTrue(task.workMs > 0 && fromBob.credit!!.ms > 0)
                    }
                }
            }
        } finally {
            scope.cancel()
            street.shutdown()
            engine.close()
        }
    }
}
