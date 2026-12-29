package com.airmesh.llm

import org.junit.AfterClass
import org.junit.BeforeClass
import java.io.File
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** A real model, computed on the machine that runs the tests. */
class NativeModelTest {
    companion object {
        private lateinit var model: NativeModel

        @BeforeClass
        @JvmStatic
        fun open() {
            model = Models.open()
        }

        @AfterClass
        @JvmStatic
        fun close() = model.close()
    }

    /** The same answer every time, and a short one. */
    private val exact = Wish(maxTokens = 48, temperature = 0f)

    private fun ask(question: String, wish: Wish = exact, onText: (String) -> Unit = {}) =
        model.answer(listOf(Turn(Speaker.PERSON, question)), wish, onText = onText)

    @Test
    fun `it says what it is`() {
        assertEquals(2_048, model.contextTokens)
        assertTrue(model.description.isNotBlank())
        assertTrue("<|im_start|>" in model.template, "it says how it wants to be talked to")
    }

    @Test
    fun `it answers a question`() {
        val pieces = ArrayList<String>()
        val answer = ask("What is the capital of France?") { pieces += it }
        assertTrue("Paris" in answer.text, answer.text)
        assertEquals(answer.text, pieces.joinToString(""), "the answer arrives piece by piece")
        assertTrue(pieces.size > 3)
        assertTrue(answer.promptTokens > 10 && answer.newTokens in 3..48, "${answer.promptTokens} and ${answer.newTokens} tokens")
    }

    @Test
    fun `the same question has the same answer when nothing is left to chance`() {
        val first = ask("Name a colour of the rainbow.")
        val second = ask("Name a colour of the rainbow.")
        assertEquals(first.text, second.text)
        assertEquals(second.promptTokens - 1, second.reusedTokens, "and is not read a second time")
    }

    @Test
    fun `a conversation that goes on is not read again from its beginning`() {
        val question = "Tell me one thing about the moon, in a few words."
        val first = ask(question)
        val more = model.answer(
            listOf(Turn(Speaker.PERSON, question), Turn(Speaker.MODEL, first.text), Turn(Speaker.PERSON, "And one about the sun.")),
            exact,
        )
        assertTrue(more.reusedTokens >= first.promptTokens - 4, "${more.reusedTokens} of ${first.promptTokens} tokens were known")
        assertTrue(more.text.isNotBlank())
    }

    // What every question of one kind begins with: long enough to be worth remembering.
    private val colours = Turn(Speaker.RULES, "You choose a colour for what you are told. " + "Blue is for water, green for plants, red for fire and yellow for the sun. ".repeat(8))

    @Test
    fun `a question that is asked apart keeps its long beginning while others are answered`() {
        val apart = Wish(maxTokens = 4, temperature = 0f, apart = true)
        val first = model.answer(listOf(colours, Turn(Speaker.PERSON, "The sea")), apart)
        assertTrue(first.promptTokens > 120, "${first.promptTokens}")
        ask("What is the capital of France?")
        ask("Name a colour of the rainbow.")
        val again = model.answer(listOf(colours, Turn(Speaker.PERSON, "A forest")), apart)
        assertTrue(again.reusedTokens > first.promptTokens - 12, "${again.reusedTokens} of ${first.promptTokens} tokens were known")

        // Asked among the others, it is read anew every time.
        val among = Wish(maxTokens = 4, temperature = 0f)
        model.answer(listOf(colours, Turn(Speaker.PERSON, "The sea")), among)
        ask("What is the capital of France?")
        val anew = model.answer(listOf(colours, Turn(Speaker.PERSON, "A forest")), among)
        assertTrue(anew.reusedTokens < 12, "${anew.reusedTokens} tokens were known")
    }

    @Test
    fun `what is remembered apart gives way when an answer needs its place, and not before`() {
        val small = Models.open(contextTokens = 512)
        try {
            assertEquals(512, small.contextTokens)
            val apart = Wish(maxTokens = 4, temperature = 0f, apart = true)
            val first = small.answer(listOf(colours, Turn(Speaker.PERSON, "The sea")), apart)
            assertTrue(first.promptTokens in 150..300, "${first.promptTokens}")

            // An answer that may be long and is short: there is room for it next to what is remembered.
            val word = small.answer(listOf(Turn(Speaker.PERSON, "Say yes.")), Wish(maxTokens = 400, temperature = 0f, shape = "root ::= \"yes\""))
            assertEquals("yes", word.text)
            val kept = small.answer(listOf(colours, Turn(Speaker.PERSON, "A forest")), apart)
            assertTrue(kept.reusedTokens > first.promptTokens - 12, "${kept.reusedTokens} of ${first.promptTokens} tokens were known")

            // One that is as long as it may be takes the room, and is none the shorter for what was there.
            val song = small.answer(listOf(Turn(Speaker.PERSON, "Sing.")), Wish(maxTokens = 400, temperature = 0f, shape = "root ::= (\"la \")+"))
            assertEquals(End.CUT_OFF, song.end)
            assertEquals(400, song.newTokens)
            assertTrue(song.text.startsWith("la la la "), song.text.take(40))
            val anew = small.answer(listOf(colours, Turn(Speaker.PERSON, "The sea")), apart)
            assertTrue(anew.reusedTokens < 12, "${anew.reusedTokens} tokens were known")
            assertTrue(anew.text.isNotBlank())
        } finally {
            small.close()
        }
    }

    @Test
    fun `rules are told apart from the question`() {
        val answer = model.answer(
            listOf(Turn(Speaker.RULES, "You are a pirate. You always answer like a pirate."), Turn(Speaker.PERSON, "Good morning!")),
            exact,
        )
        assertTrue(answer.text.isNotBlank())
        assertTrue(answer.promptTokens > model.count("You are a pirate. You always answer like a pirate.Good morning!"))
    }

    @Test
    fun `greek and emoji arrive whole in both directions`() {
        assertTrue(model.count("Καλημέρα κόσμε 🙂") in 4..40)
        // What it has to say is given to it, so that the letters of several bytes come out in pieces.
        val said = "🙂 Γειά σου, κόσμε! 🌍 Ünïcödé 漢字"
        val pieces = ArrayList<String>()
        val answer = ask("Χαιρέτα τον κόσμο 🙂", Wish(maxTokens = 64, temperature = 0f, shape = "root ::= \"$said\"")) { pieces += it }
        assertEquals(said, answer.text)
        assertEquals(said, pieces.joinToString(""))
        assertTrue(pieces.none { '\uFFFD' in it }, "no half letters on the way")
        assertTrue(pieces.size > 5)
    }

    @Test
    fun `an answer can be given a shape`() {
        val answer = ask("Is the sky blue?", Wish(maxTokens = 8, temperature = 0f, shape = "root ::= \"yes\" | \"no\""))
        assertTrue(answer.text == "yes" || answer.text == "no", answer.text)
        assertEquals(End.FINISHED, answer.end)

        val list = ask("Name three fruits.", Wish(maxTokens = 60, temperature = 0.8f, shape = ModelBrain.numbered(3), seed = 7))
        assertTrue(Regex("1\\. [^\n]+\n2\\. [^\n]+\n3\\. [^\n]+").matches(list.text), list.text)
    }

    @Test
    fun `a shape that makes no sense is refused, and the model goes on working`() {
        val refused = assertFailsWith<ModelException> { ask("Hello", Wish(maxTokens = 8, shape = "root ::= (")) }
        assertEquals(ModelException.Reason.BAD_SHAPE, refused.reason)
        assertTrue(ask("What is the capital of France?").text.isNotBlank())
    }

    @Test
    fun `an answer is no longer than it may be`() {
        val answer = ask("Count from one to one hundred in words.", Wish(maxTokens = 5, temperature = 0f))
        assertEquals(End.CUT_OFF, answer.end)
        assertEquals(5, answer.newTokens)
    }

    @Test
    fun `it stops when whoever listens has heard enough`() {
        var pieces = 0
        val answer = model.answer(
            listOf(Turn(Speaker.PERSON, "Count from one to one hundred in words.")),
            Wish(maxTokens = 400, temperature = 0f),
            goOn = { pieces < 3 },
        ) { pieces++ }
        assertEquals(End.STOPPED, answer.end)
        assertTrue(answer.newTokens in 3..5, "${answer.newTokens} tokens")
    }

    @Test
    fun `it can be stopped from somewhere else`() {
        val stopper = thread {
            Thread.sleep(300)
            model.stop()
        }
        val started = System.nanoTime()
        val answer = ask("Write a very long story about the sea.", Wish(maxTokens = 1_500, temperature = 0.7f, seed = 3))
        val ms = (System.nanoTime() - started) / 1_000_000
        stopper.join()
        assertEquals(End.STOPPED, answer.end)
        assertTrue(answer.newTokens < 1_500 && ms < 5_000, "${answer.newTokens} tokens in $ms ms")
        // A stop is for the answer that is being written and not for the next one.
        assertTrue("Paris" in ask("What is the capital of France?").text)
    }

    @Test
    fun `a conversation that does not fit is refused, and the model goes on working`() {
        val refused = assertFailsWith<ModelException> { ask("The sea is wide. ".repeat(2_000)) }
        assertEquals(ModelException.Reason.TOO_LONG, refused.reason)
        assertTrue("Paris" in ask("What is the capital of France?").text)
    }

    @Test
    fun `a file that is no model is refused with a reason`() {
        val file = File.createTempFile("not-a-model", ".gguf").apply { writeText("This is a letter and not a model.".repeat(100)) }
        try {
            val refused = assertFailsWith<ModelException> { Models.open(file) }
            assertEquals(ModelException.Reason.UNREADABLE, refused.reason)
            assertTrue(refused.message!!.isNotBlank())
            assertFailsWith<ModelException> { Models.open(File(file.path + ".missing")) }
        } finally {
            file.delete()
        }
    }

    @Test
    fun `a model that was closed says so`() {
        val second = Models.open(contextTokens = 512)
        assertEquals(512, second.contextTokens)
        assertTrue(second.answer(listOf(Turn(Speaker.PERSON, "Hi")), Wish(maxTokens = 4, temperature = 0f)).newTokens > 0)
        second.close()
        second.close()
        assertFailsWith<IllegalStateException> { second.answer(listOf(Turn(Speaker.PERSON, "Hi"))) }
        assertFailsWith<IllegalStateException> { second.count("Hi") }
        second.stop()
    }

    @Test
    fun `it holds no more than it was made for`() {
        val all = Models.open(contextTokens = 1_000_000)
        try {
            assertTrue(all.contextTokens in 2_048..65_536, "${all.contextTokens}")
        } finally {
            all.close()
        }
    }

    /** A phone computes with several threads. Here only this test does, and briefly: see [Models.THREADS]. */
    @Test
    fun `several threads come to the same answer as one`() {
        val question = listOf(Turn(Speaker.PERSON, "What is the capital of France?"))
        val few = Wish(maxTokens = 12, temperature = 0f)
        val several = Models.open(contextTokens = 512, threads = 3)
        try {
            assertEquals(model.answer(question, few).text, several.answer(question, few).text)
        } finally {
            several.close()
        }
    }
}
