package com.airmesh.llm

import com.airmesh.agents.Asked
import com.airmesh.agents.BrainException
import com.airmesh.agents.Briefs
import com.airmesh.agents.Passage
import com.airmesh.agents.Thought
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.junit.BeforeClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** An agent that thinks with a real model. */
class ModelBrainTest {
    companion object {
        private lateinit var engine: NativeModel
        private lateinit var brain: ModelBrain

        @BeforeClass
        @JvmStatic
        fun open() {
            engine = Models.open()
            brain = ModelBrain(engine, "SmolLM2 135M")
        }

        @AfterClass
        @JvmStatic
        fun close() = engine.close()
    }

    @Test
    fun `a plan comes in as many numbered lines as there are helpers`() = runBlocking {
        val shown = StringBuilder()
        val plan = brain.think(Briefs.plan("Organise a birthday party for a child.", "", listOf("", "", ""))) { shown.append(it) }
        assertTrue(Regex("1\\. [^\n]+\n2\\. [^\n]+\n3\\. [^\n]+").matches(plan), plan)
        assertEquals(plan, shown.toString().trim(), "it was shown while it was written")
    }

    @Test
    fun `it stops soon after nobody wants the answer any more`() = runBlocking {
        val shown = StringBuilder()
        val job = launch(Dispatchers.Default) {
            brain.think(asking("Write a very long story about the sea.", maxTokens = 1_500, temperature = 0.7f)) { shown.append(it) }
        }
        while (shown.length < 20) delay(20)
        val started = System.nanoTime()
        job.cancelAndJoin()
        val ms = (System.nanoTime() - started) / 1_000_000
        assertTrue(job.isCancelled)
        assertTrue(ms < 3_000, "took $ms ms to stop")

        // And it is ready for the next question.
        assertTrue(brain.think(asking("Say hello.")).isNotBlank())
    }

    @Test
    fun `it stops while it is still reading the question`() = runBlocking {
        val reports = List(3) { "The lighthouse keeper counted $it ships that evening. ".repeat(60) }
        val job = launch(Dispatchers.Default) { brain.think(Briefs.verdict("How many ships were there?", reports)) }
        delay(30)
        val started = System.nanoTime()
        job.cancelAndJoin()
        assertTrue((System.nanoTime() - started) / 1_000_000 < 3_000)
    }

    @Test
    fun `what is too long for the model is shortened and not refused`() = runBlocking {
        val long = "The lighthouse keeper counted the ships that passed in the night. ".repeat(500)
        assertTrue(engine.count(long) > engine.contextTokens * 2)
        val thought = Briefs.verdict("How many ships were there?", listOf(long, "The second answer is short.", long))
        assertTrue(brain.think(thought).isNotBlank())
    }

    @Test
    fun `a model that is gone is a failure and not a crash`() = runBlocking<Unit> {
        val gone = Models.open()
        val brain = ModelBrain(gone, "gone")
        gone.close()
        assertFailsWith<BrainException> { brain.think(asking("Say hello.")) }
    }

    private fun asking(question: String, maxTokens: Int = 16, temperature: Float = 0f) =
        Thought(Asked.ANSWER, "You are a helpful assistant.", listOf(Passage(question)), maxTokens, temperature)

    // Without a model -------------------------------------------------------------------------

    @Test
    fun `the shape of a plan is one numbered line for each helper`() {
        assertEquals(null, ModelBrain.numbered(0))
        assertEquals("root ::= \"1. \" line\nline ::= [^\\n]+\n", ModelBrain.numbered(1))
        assertEquals("root ::= \"1. \" line \"\\n\" \"2. \" line \"\\n\" \"3. \" line\nline ::= [^\\n]+\n", ModelBrain.numbered(3))
    }

    @Test
    fun `text is shortened at the end of a word`() {
        val text = "one two three four five six seven eight nine ten"
        assertEquals("one two three four …", ModelBrain.shortened(text, 0.5))
        assertEquals(" …", ModelBrain.shortened(text, 0.0))
        assertTrue(ModelBrain.shortened("🙂".repeat(100), 0.31).removeSuffix(" …").all { it.isSurrogate() })
        assertEquals(0, ModelBrain.shortened("🙂".repeat(100), 0.31).removeSuffix(" …").length % 2, "no half emoji")
    }

    @Test
    fun `an answer that was cut off ends with its last whole sentence`() {
        assertEquals("First sentence. Second sentence.", ModelBrain.rounded("First sentence. Second sentence. And a thi"))
        assertEquals("Πρώτη πρόταση. Δεύτερη;", ModelBrain.rounded("Πρώτη πρόταση. Δεύτερη; Και μια τρί"))
        assertEquals("One. And then a very long sentence that never came to its…", ModelBrain.rounded("One. And then a very long sentence that never came to its"))
    }
}
