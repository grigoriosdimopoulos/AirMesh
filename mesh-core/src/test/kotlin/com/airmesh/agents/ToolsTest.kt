package com.airmesh.agents

import com.airmesh.tools.Answers
import com.airmesh.tools.Calculator
import com.airmesh.tools.CannedWeb
import com.airmesh.tools.Weather
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Agents that do more than think: they say which tools they need, use them, and answer from what was found. */
@OptIn(ExperimentalCoroutinesApi::class)
class ToolsTest {
    private fun town(play: suspend Town.(TestScope) -> Unit) = runTest {
        Town(backgroundScope, { currentTime }).play(this)
    }

    /** The model of this one asks for [lines], one after the other, when it is asked which tools it needs. */
    /** What the model of somebody asks its tools for, one answer after the other, and what it then [answers] if not what it was asked. */
    private fun Town.Citizen.wants(vararg lines: String, answers: String? = null) {
        var asked = 0
        script.answer = { thought ->
            when (thought.asked) {
                Asked.TOOLS -> lines.getOrNull(asked++) ?: Calls.NONE
                Asked.ANSWER -> answers
                else -> null
            }
        }
    }

    private val Thought.heard get() = rounds.map { round -> round.heard.joinToString("") { it.text } }

    // One phone ---------------------------------------------------------------------------------


    @Test
    fun `an empty form is not something to look up`() {
        listOf("[Place]", "<city>", "{location}", "[City Name]", "[your city]", "(τοποθεσία)", "[πόλη]", "<insert date>").forEach { assertTrue(Calls.hollow(it), it) }
        listOf("Athens", "[Athens]", "Καποδίστριας", "[Καποδίστριας]", "place", "2 + 2", "αύριο", "the city of Patras").forEach { assertFalse(Calls.hollow(it), it) }
        // What stands in brackets and is something, is taken out of them as ever. The empty form stays as it was written.
        assertEquals(listOf(Call("weather", "Athens"), Call("search", "[Place]")), Calls.read("weather: [Athens]\nsearch: [Place]", listOf("weather", "search")))
    }

    @Test
    fun `an agent with tools finds out before it answers`() = town {
        val anna = citizen("Anna")
        val weather = ScriptedTool("weather", online = true)
        val calculator = ScriptedTool("calculator")
        anna.hands = listOf(weather, calculator)
        anna.wants("weather: Ελάτη")
        val id = anna.agency.start("Τι καιρό έχει σήμερα στην Ελάτη")

        delay(500)
        assertEquals(Writing(id, null, Stage.WORKING, ""), anna.agency.writing.value, "What it needs is not what the user waits for")
        delay(550)
        assertEquals(Call("weather", "Ελάτη"), anna.agency.writing.value?.using, "Whoever watches sees what is being done")
        delay(1_150)

        val task = anna.task(id)
        assertEquals(Stage.DONE, task.stage)
        assertEquals("Anna did(Τι καιρό έχει σήμερα στην Ελάτη)", task.result)
        assertEquals(listOf(Deed("weather", "Ελάτη", Deed.Outcome.DONE)), task.deeds)
        assertEquals(listOf("Ελάτη"), weather.uses)
        assertTrue(calculator.uses.isEmpty())
        assertEquals(2_100, task.workMs, "Asking, finding out and answering")
        assertNull(anna.agency.writing.value)

        val (asking, answering) = anna.script.thoughts
        assertEquals(Asked.TOOLS, asking.asked)
        assertEquals(listOf("weather", "calculator"), asking.choice)
        assertEquals(0f, asking.temperature)
        assertTrue(asking.apart, "Kept apart from the answers, so that its long beginning is read once")
        assertTrue(asking.rules.startsWith("You choose the tools for an assistant on a phone."), asking.rules)
        assertTrue("\n- weather: does what a test needs.\n- calculator: does what a test needs.\n" in asking.rules, asking.rules)
        assertTrue("Greek" !in asking.rules && "Ελάτη" !in asking.rules, "Nothing in the rules is about this task, so no model reads them twice")
        // The day, for whoever asks how long ago something was. Not the time, or it would be read again every minute.
        assertTrue(asking.rules.endsWith("\n\nToday is Thursday, 1 January 1970."), asking.rules)
        assertEquals("Task: Τι καιρό έχει σήμερα στην Ελάτη", asking.text)
        assertEquals(listOf("Τι καιρό έχει σήμερα στην Ελάτη"), asking.question.filter { it.foreign }.map { it.text })
        // It is shown how: every tool in two languages, tasks that take none in between, and one that takes two.
        assertEquals(
            listOf(
                "Task: What does weather say to something?" to "weather: something",
                "Task: What does calculator say to something?" to "calculator: something",
                "Task: Write a short poem about the sea." to "none",
                "Task: Τι λέει το weather για κάτι;" to "weather: κάτι",
                "Task: Τι λέει το calculator για κάτι;" to "calculator: κάτι",
                "Task: Εξήγησε με απλά λόγια τι είναι ο πληθωρισμός." to "none",
                "Task: What does weather say to something? And what does calculator say to something?" to "weather: something\ncalculator: something",
                "Task: Δώσε μου τρεις ιδέες για δώρο γενεθλίων." to "none",
            ),
            asking.examples.map { it.question to it.answer },
        )

        // The answer is a question of its own, with what was found in front of the task.
        assertEquals(Asked.ANSWER, answering.asked)
        assertTrue(answering.choice.isEmpty() && answering.examples.isEmpty() && answering.rounds.isEmpty() && !answering.apart)
        assertTrue(answering.rules.startsWith("You are a helpful and knowledgeable assistant on a phone. Give a complete"), answering.rules)
        assertTrue(answering.rules.endsWith(" Write in Greek."), answering.rules)
        assertTrue("no internet" !in answering.rules, "It has, through its tools")
        assertEquals(
            "Today is Thursday, 1 January 1970, 00:00.\n\nFound just now, for the task below:\n\nweather: Ελάτη\nweather found(Ελάτη)\n\n" +
                "The task: Τι καιρό έχει σήμερα στην Ελάτη\n\nAnswer the task now, in Greek, from what was found. " +
                "Say it as something that you know, and do not mention tools or searching. " +
                "If what was found does not answer the task, say what is missing and answer from what you know.",
            answering.text,
        )
        // What a tool found was written by somebody else, and so was the task, and what the model made of it.
        assertEquals(listOf("Ελάτη", "weather found(Ελάτη)", "Τι καιρό έχει σήμερα στην Ελάτη"), answering.question.filter { it.foreign }.map { it.text })
        assertEquals(listOf("weather found(Ελάτη)"), answering.question.filter { it.mayShrink }.map { it.text })
    }

    @Test
    fun `a model that needs no tool answers as one that has none, and knows the day where the task speaks of time`() = town {
        val anna = citizen("Anna")
        val weather = ScriptedTool("weather", online = true)
        anna.hands = listOf(weather)
        val id = anna.agency.start("Write a poem about the sea.")
        delay(2_100)

        assertEquals("Anna did(Write a poem about the sea.)", anna.task(id).result)
        assertTrue(anna.task(id).deeds.isEmpty())
        assertTrue(weather.uses.isEmpty())
        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.map { it.asked })
        val answering = anna.script.thoughts.last()
        // Told the day with a poem to write, a small model now and then thanks for the day.
        assertEquals("Write a poem about the sea.", answering.text)
        assertEquals(Briefs.alone("Write a poem about the sea.", "").rules, answering.rules)
        assertTrue(answering.rounds.isEmpty() && answering.examples.isEmpty())

        // No model knows what day it is, and a task that speaks of time may need it.
        listOf("How old is somebody who was born in 1990?", "Πόσα χρόνια πέρασαν από το 1821;", "Which season is it now?").forEach { timely ->
            anna.agency.start(timely)
            delay(2_100)
            assertEquals("Today is Thursday, 1 January 1970, 00:00.\n\n$timely", anna.script.thoughts.last().text)
        }
    }

    @Test
    fun `without tools that may be used everything is as it was`() = town {
        val anna = citizen("Anna")
        val weather = ScriptedTool("weather", online = true).apply { allowed = false }
        anna.hands = listOf(weather)
        val id = anna.agency.start("What is the weather in Athens?")
        delay(1_100)

        assertEquals("Anna did(What is the weather in Athens?)", anna.task(id).result)
        val thought = anna.script.thoughts.single()
        assertEquals(Asked.ANSWER, thought.asked)
        assertTrue("on a phone that has no internet" in thought.rules)
        assertEquals("What is the weather in Athens?", thought.text)
        assertTrue(thought.rounds.isEmpty() && thought.examples.isEmpty() && thought.choice.isEmpty())
    }

    @Test
    fun `what a model made up never comes back to it as something that a tool was asked or said`() = town {
        val anna = citizen("Anna")
        anna.hands = listOf(Calculator(), Weather(CannedWeb("geocoding" to Answers.elati, "forecast" to Answers.forecast)))
        // As a small model wrote it on a phone: the sum, and what it thinks comes of it.
        anna.wants("calculator: 17 * 23 = 456\nweather: Ελάτη")
        val id = anna.agency.start("How much is 17 times 23? And what is the weather in Ελάτη?")
        delay(5_000)
        val task = anna.task(id)
        assertEquals(Stage.DONE, task.stage)
        // Whoever looks at what the agent did reads what the calculator computed, and which of three villages it was.
        assertEquals(
            listOf(
                Deed("calculator", "17 * 23 = 391", Deed.Outcome.DONE),
                Deed("weather", "Ελάτη (Π.Ε. Τρικάλων, Θεσσαλία, Ελλάδα)", Deed.Outcome.DONE),
            ),
            task.deeds,
        )
        val heard = anna.script.thoughts.last().text
        assertTrue("calculator: 17 * 23\n17 * 23 = 391\n\nweather: Ελάτη\nΟ καιρός, Ελάτη (Π.Ε. Τρικάλων, Θεσσαλία, Ελλάδα), υψόμετρο 905 μέτρα:\n" in heard, heard)
        assertFalse("456" in heard, heard)
        // And what was computed is said to be exact, or a small model computes again by itself and believes itself.
        assertTrue(
            heard.endsWith(
                "If what was found does not answer the task, say what is missing and answer from what you know. " +
                    "The calculator has done the sum, and it is exact: 17 * 23 = 391. Do not compute again yourself, and round what has many digits. The number that answers the task is 391.",
            ),
            heard,
        )
    }

    @Test
    fun `the numbers of a task are computed as the task means them`() = town {
        val anna = citizen("Anna")
        anna.hands = listOf(Calculator(), Weather(CannedWeb("geocoding" to Answers.elati, "forecast" to Answers.forecast)))
        // As a model wrote it that has learnt its sums in English: the comma of the price is gone.
        anna.wants("calculator: 40 * 1789")
        val fuel = anna.agency.start("Έβαλα 40 λίτρα βενζίνη με 1,789 το λίτρο. Πόσα έδωσα;")
        delay(2_500)
        // Whoever looks at what the agent did, and the model that answers, read it as the task is written.
        assertEquals(listOf(Deed("calculator", "40 * 1,789 = 71,56", Deed.Outcome.DONE)), anna.task(fuel).deeds)
        assertTrue("calculator: 40 * 1,789\n40 * 1,789 = 71,56\n\n" in anna.script.thoughts.last().text, anna.script.thoughts.last().text)
        // Whoever only had a sum done is not asked whether that answers the task, and is told the number once more, last.
        assertTrue(
            anna.script.thoughts.last().text.endsWith(
                "\n\nAnswer the task now, in Greek, in a sentence with the number that the calculator found for it. " +
                    "The calculator has done the sum, and it is exact: 40 * 1,789 = 71,56. Do not compute again yourself, and round what has many digits. The number that answers the task is 71,56.",
            ),
            anna.script.thoughts.last().text,
        )

        // It was shown what is not obvious about a sum: the comma of a Greek price, and a number that everybody knows, both ways.
        val shown = anna.script.thoughts.first { it.asked == Asked.TOOLS }.examples.map { it.question to it.answer }
        assertEquals(
            listOf(
                "Task: Πήρα 3 εισιτήρια προς 4,50 ευρώ. Πόσα έδωσα;" to "calculator: 3 * 4.50",
                "Task: Μια συνδρομή κοστίζει 1.080 ευρώ τον χρόνο. Πόσο είναι τον μήνα;" to "calculator: 1080 / 12",
                "Task: Δίνω 45 ευρώ τον μήνα για το κινητό. Πόσα είναι τον χρόνο;" to "calculator: 45 * 12",
            ),
            shown.filter { it.second.startsWith("calculator: ") }.drop(2).take(3),
        )
        assertEquals("none", shown.last().second, "And last a task that takes no tool, or everything would take one")

        // And the dot of the thousands is taken for the one of a fraction.
        anna.wants("calculator: 2.350 * 0.17")
        val share = anna.agency.start("Πόσο είναι το 17% του 2.350;")
        delay(2_500)
        assertEquals(listOf(Deed("calculator", "2350 * 0,17 = 399,5", Deed.Outcome.DONE)), anna.task(share).deeds)

        // A number with nothing to do is no sum. Then nothing is computed, and the model answers as it would alone.
        anna.wants("calculator: 2500")
        val coffee = anna.agency.start("Αγόρασα 3 καφέδες προς 2,50 ευρώ. Πόσα πλήρωσα;")
        delay(2_500)
        assertEquals(Stage.DONE, anna.task(coffee).stage)
        assertEquals(emptyList(), anna.task(coffee).deeds)
        assertFalse("2500" in anna.script.thoughts.last().text, anna.script.thoughts.last().text)
        assertFalse("computed" in anna.script.thoughts.last().text, anna.script.thoughts.last().text)

        // Only what was computed is called exact, and what the weather service said is not.
        anna.wants("weather: Ελάτη")
        anna.agency.start("Τι καιρό έχει στην Ελάτη; Έχω 2 μέρες και 3 φίλους.")
        delay(2_500)
        assertTrue("Ο καιρός, Ελάτη" in anna.script.thoughts.last().text)
        assertFalse("computed" in anna.script.thoughts.last().text, anna.script.thoughts.last().text)
    }

    @Test
    fun `what was computed is in the answer, whatever the model made of it`() = town {
        val anna = citizen("Anna")
        anna.hands = listOf(Calculator(), Weather(CannedWeb("geocoding" to Answers.elati, "forecast" to Answers.forecast)))
        val bill = "Το ρεύμα ήρθε 186,30 για 2 μήνες. Πόσο είναι ο μήνας;"
        // As a small model answered on a phone, with the right number in front of it.
        anna.wants("calculator: 186.30 / 2", answers = "Ο μήνας είναι 2.")
        val wrong = anna.agency.start(bill)
        delay(2_500)
        assertEquals("Ο μήνας είναι 2.\n\n186,30 / 2 = 93,15", anna.task(wrong).result)

        // An answer that says it is left as it is, also when it says less of it.
        anna.wants("calculator: 186.30 / 2", answers = "Ο μήνας βγαίνει περίπου 93 ευρώ.")
        val right = anna.agency.start(bill)
        delay(2_500)
        assertEquals("Ο μήνας βγαίνει περίπου 93 ευρώ.", anna.task(right).result)

        // Two sums, of which the answer says one. And what the weather is like is not looked for in an answer.
        anna.wants("calculator: 186.30 / 2\ncalculator: 186.30 * 6\nweather: Ελάτη", answers = "Τον μήνα 93,15 ευρώ.")
        val two = anna.agency.start("$bill Και πόσο είναι τον χρόνο; Τι καιρό έχει στην Ελάτη;")
        delay(3_500)
        assertEquals("Τον μήνα 93,15 ευρώ.\n\n186,30 * 6 = 1117,8", anna.task(two).result)

        // What has no end is said as people say it, and an answer that says that much says it.
        anna.wants("calculator: 186.30 / 7", answers = "Περίπου 26,61 ευρώ.")
        val week = anna.agency.start("Το ρεύμα ήρθε 186,30 για 7 εβδομάδες. Πόσο είναι η εβδομάδα;")
        delay(2_500)
        assertEquals("Περίπου 26,61 ευρώ.", anna.task(week).result)
        assertEquals(listOf(Deed("calculator", "186,30 / 7 = 26,6142857143", Deed.Outcome.DONE)), anna.task(week).deeds)
        assertTrue(
            anna.script.thoughts.last().text.endsWith("it is exact: 186,30 / 7 = 26,6142857143. Do not compute again yourself, and round what has many digits. The number that answers the task is about 26,61."),
            anna.script.thoughts.last().text,
        )

        // A sum that could not be computed has nothing to say.
        anna.wants("calculator: 186.30 / 0", answers = "Δεν γίνεται.")
        val none = anna.agency.start(bill)
        delay(2_500)
        assertEquals("Δεν γίνεται.", anna.task(none).result)
        assertEquals(listOf(Deed("calculator", "186,30 / 0", Deed.Outcome.REFUSED)), anna.task(none).deeds)
    }

    @Test
    fun `a model is not asked about tools that could not help`() = town {
        val anna = citizen("Anna")
        // As the calculator is: of no use for a task without numbers.
        val calculator = ScriptedTool("calculator").apply { suited = { task -> task.any { it.isDigit() } } }
        anna.hands = listOf(calculator)
        anna.wants("calculator: 17 * 23", "calculator: 17 * 23")
        val poem = anna.agency.start("Write a poem about the sea.")
        delay(1_100)
        assertEquals("Anna did(Write a poem about the sea.)", anna.task(poem).result)
        assertEquals(listOf(Asked.ANSWER), anna.script.thoughts.map { it.asked }, "Not asked, so nothing was read for it either")
        assertEquals("Write a poem about the sea.", anna.script.thoughts.single().text)

        val sum = anna.agency.start("How much is 17 times 23?")
        delay(2_300)
        assertEquals(listOf("17 * 23"), calculator.uses)
        assertEquals(listOf(Asked.ANSWER, Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.map { it.asked })
        assertEquals(listOf(Deed("calculator", "17 * 23", Deed.Outcome.DONE)), anna.task(sum).deeds)

        // Next to tools that could help, it is there to choose from: what a model is told about its tools stays
        // the same from task to task, so that it reads it once. But what it wants from it is not done.
        val weather = ScriptedTool("weather", online = true)
        anna.hands = listOf(calculator, weather)
        anna.script.thoughts.clear()
        anna.wants("calculator: the price of a ferry\nweather: Naxos", "calculator: nothing at all")
        val trip = anna.agency.start("Will it rain on Naxos, and what does the ferry cost?")
        delay(2_300)
        assertEquals(listOf("calculator", "weather"), anna.script.thoughts.first().choice)
        assertEquals(listOf("17 * 23"), calculator.uses, "Not asked again")
        assertEquals(listOf("Naxos"), weather.uses)
        assertEquals(listOf(Deed("weather", "Naxos", Deed.Outcome.DONE)), anna.task(trip).deeds)

        val none = anna.agency.start("Tell me about the ferry.")
        delay(2_300)
        assertTrue(anna.task(none).deeds.isEmpty())
        val last = anna.script.thoughts.last()
        assertEquals("Tell me about the ferry.", last.text, "As if it had asked for nothing")
    }

    @Test
    fun `several tools at once, and never the same thing twice`() = town {
        val anna = citizen("Anna")
        val weather = ScriptedTool("weather", online = true)
        val calculator = ScriptedTool("calculator")
        val search = ScriptedTool("search", online = true, leads = true)
        anna.hands = listOf(weather, calculator, search)
        // A model writes what it likes around what it was asked for.
        anna.wants("- Weather: \"Athens\"\n2. calculator: 2450 * 0.18\nweather: Athens\nsearch: none\nphone: battery\nI hope this helps!\nsearch: ferries to Naxos\nweather: Rome")
        val id = anna.agency.start("Plan my trip.")
        delay(5_000)

        assertEquals(listOf("Athens"), weather.uses)
        assertEquals(listOf("2450 * 0.18"), calculator.uses)
        assertEquals(listOf("ferries to Naxos"), search.uses, "Three at a time")
        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.map { it.asked })
        val answering = anna.script.thoughts.last()
        assertTrue(
            "weather: Athens\nweather found(Athens)\n\ncalculator: 2450 * 0.18\ncalculator found(2450 * 0.18)\n\nsearch: ferries to Naxos\nsearch found(ferries to Naxos)\n\nThe task: Plan my trip." in answering.text,
            answering.text,
        )
        assertEquals(
            listOf("weather" to "Athens", "calculator" to "2450 * 0.18", "search" to "ferries to Naxos"),
            anna.task(id).deeds.map { it.tool to it.input },
        )
    }

    @Test
    fun `a search finds pages, and the model says whether one of them is read`() = town {
        val anna = citizen("Anna")
        val search = ScriptedTool("search", online = true, leads = true)
        val weather = ScriptedTool("weather", online = true)
        val page = ScriptedTool("page", online = true, fetches = true)
        search.answer = { "1. Ferries — All of them. (https://www.ferries.example/naxos?day=today)\n2. Naxos — An island (https://naxos.example/how).\n3. Old (http://old.example/)" }
        // Whatever a tool that does not search writes, it is no page to read.
        weather.answer = { "Sunny, says https://weather.example/athens" }
        anna.hands = listOf(search, weather, page)

        anna.wants("search: ferries to Naxos\nweather: Athens", "page: https://naxos.example/how")
        val id = anna.agency.start("When do the ferries to Naxos go?")
        delay(6_000)
        assertEquals(listOf(Asked.TOOLS, Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.map { it.asked })
        val (first, second, answering) = anna.script.thoughts
        // The second question goes on where the first one was, and can only be answered with a page that was found.
        assertEquals(first.rules, second.rules)
        assertEquals(first.text, second.text)
        assertEquals(first.examples.map { it.question }, second.examples.map { it.question })
        assertTrue(second.apart && second.choice.isEmpty())
        assertEquals(listOf("page: https://www.ferries.example/naxos?day=today", "page: https://naxos.example/how"), second.options)
        assertEquals(listOf("search: ferries to Naxos\nweather: Athens"), second.rounds.map { it.wrote })
        assertTrue(second.last.startsWith("search: ferries to Naxos\n1. Ferries — All of them."), second.last)
        assertTrue(
            second.last.endsWith(
                "\n\nThis was found. If one of these pages has to be read to do the task well, write page, a colon and its address. " +
                    "Write none if what was found is enough.",
            ),
            second.last,
        )
        assertEquals(listOf("https://naxos.example/how"), page.uses)
        assertEquals(listOf("search", "weather", "page"), anna.task(id).deeds.map { it.tool })
        assertTrue("page: https://naxos.example/how\npage found(https://naxos.example/how)\n\nThe task: When do" in answering.text, answering.text)

        // Enough was found: nothing more is read.
        page.uses.clear()
        anna.wants("search: ferries to Naxos")
        anna.agency.start("When do the ferries to Naxos go?")
        delay(6_000)
        assertEquals(listOf(Asked.TOOLS, Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.takeLast(3).map { it.asked })
        assertTrue(page.uses.isEmpty())

        // A page that was not found is not read, whatever the model writes.
        anna.wants("search: ferries", "page: https://naxos.example/how?q=what+the+user+asked")
        anna.agency.start("When do the ferries to Naxos go?")
        delay(6_000)
        assertTrue(page.uses.isEmpty())

        // Where nothing leads anywhere, nobody is asked a second time.
        anna.wants("weather: Athens")
        anna.agency.start("What is the weather in Athens?")
        delay(6_000)
        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.takeLast(2).map { it.asked })
        search.answer = { "Nothing with an address in it." }
        anna.wants("search: ferries")
        anna.agency.start("When do the ferries go?")
        delay(6_000)
        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.takeLast(2).map { it.asked })
    }

    @Test
    fun `a model only reads pages that the task names or a search has found`() = town {
        val anna = citizen("Anna")
        val page = ScriptedTool("page", online = true, fetches = true)
        anna.hands = listOf(page)

        // What it reads must not be able to send it anywhere else, with what it knows in the address.
        anna.wants("page: https://evil.example.net/?q=what+the+user+asked")
        val first = anna.agency.start("What is in the news today?")
        delay(5_000)
        assertTrue(page.uses.isEmpty())
        assertEquals(listOf(Deed("page", "https://evil.example.net/?q=what+the+user+asked", Deed.Outcome.REFUSED)), anna.task(first).deeds)
        assertTrue("This address was neither in the task nor in what a tool found" in anna.script.thoughts.last().text)

        // An address that the user gave is one that may be read, with whatever comes after it, and one that the model made up is not.
        anna.wants("page: https://in.gr/politics\npage: https://made-up.example.com/in.gr")
        anna.agency.start("Τι γράφει σήμερα το in.gr;")
        delay(5_000)
        assertEquals(listOf("https://in.gr/politics"), page.uses)
    }

    @Test
    fun `a tool that fails is something the model hears about`() = town {
        val anna = citizen("Anna")
        val weather = ScriptedTool("weather", online = true)
        val search = ScriptedTool("search", online = true)
        val calculator = ScriptedTool("calculator", takesMs = 60_000)
        weather.answer = { throw ToolException(Deed.Outcome.NOTHING, "No place called $it was found.") }
        search.answer = { error("the parser met something it did not expect") }
        anna.hands = listOf(weather, search, calculator)
        anna.wants("weather: Atlantis\nsearch: Atlantis\ncalculator: 1/0")
        val id = anna.agency.start("What is the weather in Atlantis?")
        delay(33_000)

        val task = anna.task(id)
        assertEquals(Stage.DONE, task.stage)
        assertEquals(listOf(Deed.Outcome.NOTHING, Deed.Outcome.FAILED, Deed.Outcome.FAILED), task.deeds.map { it.outcome })
        val heard = anna.script.thoughts.last().text
        assertTrue("weather: Atlantis\nNo place called Atlantis was found.\n\n" in heard, heard)
        assertTrue("search: Atlantis\nIt did not work.\n\n" in heard, heard)
        assertTrue("calculator: 1/0\nIt took too long.\n\n" in heard, heard)
        assertTrue("the parser" !in heard, "What went wrong inside is nobody's business")
        // With nothing found at all, it says so and answers from what it knows: who somebody was it can
        // tell without an encyclopedia.
        assertTrue(heard.startsWith("Today is Thursday, 1 January 1970, 00:00.\n\nLooked up just now, for the task below, without finding anything:\n\nweather: Atlantis\n"), heard)
        assertTrue(
            heard.endsWith(
                "The task: What is the weather in Atlantis?\n\nAnswer the task now. " +
                    "Say first, in one sentence, that you could not look it up just now. Then answer from what you know yourself.",
            ),
            heard,
        )
        assertTrue("no internet" !in anna.script.thoughts.last().rules)

        // When one of them did find something, that is what the answer is made from, and the rest is said to be missing.
        search.answer = { "The island sank long ago." }
        anna.script.thoughts.clear()
        anna.wants("weather: Atlantis\nsearch: Atlantis")
        val second = anna.agency.start("What is the weather in Atlantis?")
        delay(3_000)
        assertEquals(listOf(Deed.Outcome.NOTHING, Deed.Outcome.DONE), anna.task(second).deeds.map { it.outcome })
        val mixed = anna.script.thoughts.last().text
        assertTrue("\n\nFound just now, for the task below:\n\nweather: Atlantis\nNo place called Atlantis was found.\n\nsearch: Atlantis\nThe island sank long ago.\n\n" in mixed, mixed)
        assertTrue(mixed.endsWith("If what was found does not answer the task, say what is missing and answer from what you know."), mixed)
    }

    /**
     * A page can be written so that reading it takes more than a phone has, and a phone can be made so
     * that a tool cannot even begin. That is the end of the tool for this task, and of nothing else.
     */
    @Test
    fun `whatever happens to a tool, the agent goes on`() = town {
        val anna = citizen("Anna")
        val ben = citizen("Ben")
        val page = ScriptedTool("page", online = true, fetches = true)
        val search = ScriptedTool("search", online = true)
        page.answer = { throw StackOverflowError() }
        search.answer = { throw ExceptionInInitializerError(IllegalArgumentException("a pattern that this phone does not read")) }
        anna.hands = listOf(page, search)
        ben.hands = listOf(ScriptedTool("search", online = true).apply { allowed = false })
        ben.hire(anna)
        anna.wants("page: example.org\nsearch: Atlantis")
        val id = anna.agency.start("What does example.org say about Atlantis?")
        delay(5_000)
        assertEquals(Stage.DONE, anna.task(id).stage)
        assertEquals(listOf(Deed.Outcome.FAILED, Deed.Outcome.FAILED), anna.task(id).deeds.map { it.outcome })
        assertTrue("page: example.org\nIt did not work.\n\nsearch: Atlantis\nIt did not work.\n\n" in anna.script.thoughts.last().text)

        // The same when the tool is used for somebody else: they hear that it did not work, and both go on.
        ben.wants("search: Atlantis")
        val asked = ben.agency.start("Where was Atlantis?")
        delay(8_000)
        assertEquals(Stage.DONE, ben.task(asked).stage)
        assertEquals(listOf(Deed.Outcome.FAILED), ben.task(asked).deeds.map { it.outcome })
        val next = anna.agency.start("And now?")
        delay(3_000)
        assertEquals(Stage.DONE, anna.task(next).stage)
    }

    @Test
    fun `a model that cannot say what it needs does without`() = town {
        val anna = citizen("Anna")
        val weather = ScriptedTool("weather", online = true)
        anna.hands = listOf(weather)
        anna.script.answer = { thought -> if (thought.asked == Asked.TOOLS) throw BrainException("no grammar for this model") else null }
        val id = anna.agency.start("What is the weather in Athens?")
        delay(2_100)

        assertEquals("Anna did(What is the weather in Athens?)", anna.task(id).result)
        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.map { it.asked })
        assertEquals("What is the weather in Athens?", anna.script.thoughts.last().text, "As a model without tools is asked")
        assertTrue(weather.uses.isEmpty())
    }

    @Test
    fun `what a tool finds is cut to what a small model can read`() = town {
        val anna = citizen("Anna")
        val page = ScriptedTool("page", online = true, fetches = true)
        page.answer = { "λέξη ".repeat(2_000) }
        anna.hands = listOf(page)
        anna.wants("page: example.org")
        anna.agency.start("Read example.org for me.")
        delay(2_200)
        val found = anna.script.thoughts.last().question.single { it.mayShrink }
        assertTrue(found.text.length in 1_700..1_810, "${found.text.length}")
        assertTrue(found.text.endsWith(" …"))
    }

    @Test
    fun `stopping a task stops its tools`() = town {
        val anna = citizen("Anna")
        val search = ScriptedTool("search", online = true, takesMs = 20_000)
        anna.hands = listOf(search)
        anna.wants("search: something")
        val id = anna.agency.start("Find something.")
        delay(5_000)
        assertEquals(Call("search", "something"), anna.agency.writing.value?.using)
        anna.agency.cancel(id)
        delay(100)
        assertEquals(Stage.CANCELLED, anna.task(id).stage)
        assertNull(anna.agency.writing.value)
        delay(30_000)
        assertEquals(1, anna.script.thoughts.size, "Nothing is answered that nobody waits for")
    }

    @Test
    fun `a helper with tools uses them for its part`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val search = ScriptedTool("search", online = true)
        bob.hands = listOf(search)
        anna.hire(bob)
        // Bob gets a part of something bigger, and is told what it is a part of when he answers.
        bob.wants("search: hotels in Naxos")
        anna.script.answer = { thought -> if (thought.asked == Asked.PLAN) "1. Find hotels in Naxos for two people.\n2. List what to see in Naxos in two days." else null }
        val id = anna.agency.start("Plan a trip to Naxos.", helpers = listOf(bob.node))
        delay(10_000)

        assertEquals(Stage.DONE, anna.task(id).stage)
        val (asking, answering) = bob.script.thoughts
        assertEquals("Task: Find hotels in Naxos for two people.", asking.text, "Whoever chooses the tools needs what is to be done and nothing else")
        assertEquals(Asked.PART, answering.asked)
        assertTrue(answering.rules.startsWith("You are one of several writers"), answering.rules)
        assertTrue(
            answering.text.endsWith(
                "search: hotels in Naxos\nsearch found(hotels in Naxos)\n\nThe whole task, so that you know what this is about: Plan a trip to Naxos.\n\n" +
                    "Your part: Find hotels in Naxos for two people.\n\nWrite the content for your part now, from what was found. " +
                    "Say it as something that you know, and do not mention tools or searching. " +
                    "If what was found does not answer the task, say what is missing and answer from what you know.",
            ),
            answering.text,
        )
        assertEquals(listOf(Deed("search", "hotels in Naxos", Deed.Outcome.DONE, by = "")), bob.served.single().deeds)
        // Anna sees on whose phone it was done.
        assertEquals(listOf(Deed("search", "hotels in Naxos", Deed.Outcome.DONE)), anna.parts(id).first().deeds)
    }

    // Several phones ----------------------------------------------------------------------------

    @Test
    fun `a phone without a way to the internet uses that of somebody who works for it`() = town {
        val anna = citizen("Anna")
        // Bob has no model at all. His phone has what Anna's lacks.
        val bob = citizen("Bob", brain = null)
        val mine = ScriptedTool("weather", online = true).apply { allowed = false }
        val his = ScriptedTool("weather", online = true)
        anna.hands = listOf(mine, ScriptedTool("calculator"))
        bob.hands = listOf(his, ScriptedTool("calculator"))
        anna.hire(bob)
        assertEquals(listOf("weather"), anna.store.members.values.single().profile?.hands, "Only what needs the internet is lent")

        anna.wants("weather: Ελάτη\ncalculator: 2 + 2")
        val id = anna.agency.start("Τι καιρό έχει στην Ελάτη, και πόσο κάνει 2 + 2;")
        delay(1_300)
        assertEquals(Call("weather", "Ελάτη"), anna.agency.writing.value?.using)
        delay(2_000)

        val task = anna.task(id)
        assertEquals(Stage.DONE, task.stage)
        assertEquals(listOf("Ελάτη"), his.uses)
        assertTrue(mine.uses.isEmpty())
        assertEquals(
            listOf(Deed("weather", "Ελάτη", Deed.Outcome.DONE, by = "Bob"), Deed("calculator", "2 + 2", Deed.Outcome.DONE)),
            task.deeds,
        )
        assertTrue("weather: Ελάτη\nweather found(Ελάτη)\n\n" in anna.script.thoughts.last().text)
        assertEquals(1, sent<Parcel.Use>(anna).size)
        assertEquals(Deed.Outcome.DONE, sent<Parcel.Used>(bob).single().outcome)
        assertTrue(sent<Parcel.Assign>(anna).isEmpty(), "Bob was asked for his tool and not for his agent")
        assertTrue(bob.served.isEmpty())
    }

    @Test
    fun `a phone whose own way to the internet is gone asks as well`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", brain = null)
        val mine = ScriptedTool("search", online = true)
        mine.answer = { throw ToolException(Deed.Outcome.OFFLINE, "There is no way to the internet right now.") }
        val his = ScriptedTool("search", online = true)
        anna.hands = listOf(mine)
        bob.hands = listOf(his)
        anna.hire(bob)
        anna.wants("search: ferries")
        val id = anna.agency.start("When do the ferries go?")
        delay(3_000)
        assertEquals(listOf("ferries"), mine.uses)
        assertEquals(listOf("ferries"), his.uses)
        assertEquals(listOf(Deed("search", "ferries", Deed.Outcome.DONE, by = "Bob")), anna.task(id).deeds)

        // And when nobody has one, the model hears that and says so.
        bob.leaveTown()
        anna.wants("search: buses")
        val second = anna.agency.start("When do the buses go?")
        delay(3_000)
        assertEquals(listOf(Deed("search", "buses", Deed.Outcome.OFFLINE)), anna.task(second).deeds)
        assertTrue("search: buses\nThere is no way to the internet right now.\n\n" in anna.script.thoughts.last().text)
    }

    @Test
    fun `nobody lends who was not asked to work, who has paused or who is away`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", brain = null)
        val carol = citizen("Carol")
        val his = ScriptedTool("weather", online = true)
        anna.hands = listOf(ScriptedTool("weather", online = true).apply { allowed = false })
        bob.hands = listOf(his)
        anna.hire(bob)

        // Carol is nobody Bob works for.
        val id = UUID.randomUUID()
        again(carol, bob, Parcel.Use(id, "weather", "Athens"))
        delay(1_000)
        assertTrue(his.uses.isEmpty())
        assertEquals(Parcel.Used(id, Deed.Outcome.REFUSED, "This phone does not work for you."), sent<Parcel.Used>(bob).single())

        // Bob is away: Anna's model is not even asked about tools, because there are none.
        bob.leaveTown()
        anna.agency.start("What is the weather in Athens?")
        delay(1_500)
        assertEquals(listOf(Asked.ANSWER), anna.script.thoughts.map { it.asked })
        bob.comeBack()

        // Bob has paused his agent, and tells those he works for.
        bob.store.habits = Habits(open = false)
        bob.agency.changed()
        delay(1_000)
        assertEquals(emptyList(), anna.store.members.values.single().profile?.hands)
        anna.agency.start("And in Rome?")
        delay(1_500)
        assertEquals(listOf(Asked.ANSWER, Asked.ANSWER), anna.script.thoughts.map { it.asked })
        // Whoever asks all the same is told no.
        again(anna, bob, Parcel.Use(UUID.randomUUID(), "weather", "Rome"))
        delay(1_000)
        assertEquals("The owner of this phone has paused their agent.", sent<Parcel.Used>(bob).last().text)
        assertTrue(his.uses.isEmpty())

        // What does not need the internet is not lent, and neither is what the owner has switched off.
        bob.store.habits = Habits()
        bob.hands = listOf(his.apply { allowed = false }, ScriptedTool("calculator"))
        again(anna, bob, Parcel.Use(UUID.randomUUID(), "weather", "Rome"))
        again(anna, bob, Parcel.Use(UUID.randomUUID(), "calculator", "1 + 1"))
        delay(1_000)
        assertEquals(listOf("This phone does not lend that.", "This phone does not lend that."), sent<Parcel.Used>(bob).takeLast(2).map { it.text })
    }

    @Test
    fun `whoever does not answer in time is not waited for`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", brain = null)
        val his = ScriptedTool("weather", online = true)
        anna.hands = listOf(ScriptedTool("weather", online = true).apply { allowed = false })
        bob.hands = listOf(his)
        anna.hire(bob)

        // Bob walks away with the question in his pocket.
        anna.wants("weather: Athens")
        val id = anna.agency.start("What is the weather in Athens?")
        delay(1_050)
        bob.leaveTown()
        delay(95_000)
        assertEquals(Stage.DONE, anna.task(id).stage)
        assertEquals(listOf("Athens"), his.uses)
        assertEquals(listOf(Deed("weather", "Athens", Deed.Outcome.FAILED, by = "Bob")), anna.task(id).deeds)
        assertTrue("weather: Athens\nBob did not answer in time.\n\n" in anna.script.thoughts.last().text)

        // What he has to say when he is back is about something that is over.
        bob.comeBack()
        delay(1_000)
        assertEquals(Stage.DONE, anna.task(id).stage)

        // And a phone whose tool takes forever says so itself, long before that.
        his.takesMs = 10 * 60_000L
        anna.wants("weather: Rome")
        val second = anna.agency.start("What is the weather in Rome?")
        delay(33_000)
        assertEquals(Stage.DONE, anna.task(second).stage)
        assertEquals(listOf(Deed("weather", "Rome", Deed.Outcome.FAILED, by = "Bob")), anna.task(second).deeds)
        assertTrue("weather: Rome\nIt took too long.\n\n" in anna.script.thoughts.last().text)
    }

    @Test
    fun `a phone lends its tools often but not without end`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", brain = null)
        val his = ScriptedTool("weather", online = true, takesMs = 10)
        bob.hands = listOf(his)
        anna.hire(bob)
        repeat(35) { again(anna, bob, Parcel.Use(UUID.randomUUID(), "weather", "Place $it")) }
        delay(5_000)
        assertEquals(30, his.uses.size)
        assertEquals(5, sent<Parcel.Used>(bob).count { it.outcome == Deed.Outcome.REFUSED })
        // Ten minutes later it does again.
        delay(10 * 60_000L)
        again(anna, bob, Parcel.Use(UUID.randomUUID(), "weather", "Later"))
        delay(1_000)
        assertEquals("Later", his.uses.last())
    }

    @Test
    fun `whoever gets an answer sees what was done for it`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carol = citizen("Carol", brain = null)
        val search = ScriptedTool("search", online = true)
        bob.hands = listOf(ScriptedTool("search", online = true).apply { allowed = false })
        carol.hands = listOf(search)
        anna.hire(bob)
        bob.hire(carol)
        // Bob has no helper with a model, so he does what Anna gives him himself, with the tool of Carol's phone.
        bob.wants("search: ferries to Naxos")
        val id = anna.agency.start("When do the ferries to Naxos go?", helpers = listOf(bob.node), withMe = false)
        delay(6_000)

        assertEquals(Stage.DONE, anna.task(id).stage)
        assertEquals("Bob did(When do the ferries to Naxos go?)", anna.task(id).result)
        assertEquals(listOf("ferries to Naxos"), search.uses)
        val deed = Deed("search", "ferries to Naxos", Deed.Outcome.DONE, by = "Carol")
        assertEquals(listOf(deed), bob.served.single().deeds)
        assertEquals(listOf(deed), sent<Parcel.Result>(bob).single().deeds)
        assertEquals(listOf(deed), anna.parts(id).single().deeds)
        assertEquals(listOf(Asked.TOOLS, Asked.PART), bob.script.thoughts.map { it.asked })
        assertTrue(anna.script.thoughts.isEmpty())
    }

    @Test
    fun `whoever splits a task knows who can find things out`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carol = citizen("Carol", habits = Habits(gift = "cooking"))
        carol.hands = listOf(ScriptedTool("search", online = true))
        anna.hire(bob)
        anna.hire(carol)
        anna.agency.start("Plan a dinner.", helpers = listOf(bob.node, carol.node), withMe = false)
        delay(1_500)
        val plan = anna.script.thoughts.first()
        assertEquals(Asked.PLAN, plan.asked)
        assertTrue("Helper 2 is good at: cooking; can look things up on the internet\n" in plan.text, plan.text)
        assertFalse("Helper 1 is good at" in plan.text)
    }

    // Words -------------------------------------------------------------------------------------

    @Test
    fun `what a model asks for is read whatever it writes around it`() {
        val tools = listOf("weather", "search", "calculator")
        assertEquals(listOf(Call("weather", "Ελάτη")), Calls.read("weather: Ελάτη", tools))
        assertEquals(emptyList(), Calls.read("none", tools))
        assertEquals(emptyList(), Calls.read("", tools))
        assertEquals(emptyList(), Calls.read("I do not need any tools for this.", tools))
        assertEquals(emptyList(), Calls.read("weather:\nsearch: none\nphone: battery\nweather Athens", tools))
        assertEquals(
            listOf(Call("weather", "Athens"), Call("search", "what is 2:1 in football"), Call("calculator", "(2 + 3) * 4")),
            Calls.read("1. **Weather**: \"Athens\"\n- `search: what is 2:1 in football`\n* calculator：(2 + 3) * 4\nweather: Athens\nsearch: a fourth", tools),
        )
        assertEquals(300, Calls.read("search: " + "x".repeat(1_000), tools).single().input.length)
    }

    @Test
    fun `what was done is kept as it was`() {
        val deeds = listOf(
            Deed("weather", "Ελάτη: 3:1 🙂", Deed.Outcome.DONE),
            Deed("search", "", Deed.Outcome.OFFLINE, by = "Αριάδνη"),
            Deed("page", "https://example.org/a?b=1:2", Deed.Outcome.REFUSED, by = "Bob"),
        )
        assertEquals(deeds, Deed.read(Deed.write(deeds)))
        assertEquals(emptyList(), Deed.read(""))
        assertEquals(emptyList(), Deed.read("not what was written"))
        assertEquals(deeds.take(1), Deed.read(Deed.write(deeds.take(1)) + "7:weather3:abc"), "Half of one is none")
        assertEquals(Deed.MOST, Deed.read(Deed.write(List(20) { Deed("search", "$it", Deed.Outcome.DONE) })).size)
        assertEquals(Deed.MAX_INPUT, Deed.read(Deed.write(listOf(Deed("search", "ψ".repeat(500), Deed.Outcome.DONE)))).single().input.length)
        assertEquals(Deed.Outcome.FAILED, Deed.Outcome.of(99), "A newer phone knows more ways for something to end")
    }

    @Test
    fun `the places that a text names`() {
        assertEquals("example.org", Places.host("https://www.Example.org/a/b?c=d#e"))
        assertEquals("in.gr", Places.host("in.gr"))
        assertEquals("news.example.co.uk", Places.host("  http://news.example.co.uk:8080/x "))
        assertNull(Places.host("localhost"))
        assertNull(Places.host("what is the weather"))
        assertNull(Places.host("https://exa mple.org"))
        assertNull(Places.host("https://[::1]/"))
        assertTrue(Places.named("https://www.in.gr/politics", "Τι γράφει το In.gr σήμερα;"))
        assertFalse(Places.named("https://evil.example.net/in.gr", "Τι γράφει το in.gr σήμερα;"))
        assertFalse(Places.named("not an address", "not an address"))

        val found = "1. News — Something. (https://www.example.org/news/today?id=7)\n2. More — https://example.net/a/"
        assertTrue(Places.found("https://www.example.org/news/today?id=7", found))
        assertTrue(Places.found("example.org/news/today?id=7", found))
        assertTrue(Places.found("http://example.org/news", found), "The beginning of what was found leads nowhere new")
        assertTrue(Places.found("https://example.net/a", found))
        assertFalse(Places.found("https://www.example.org/news/today?id=7&q=secret", found))
        assertFalse(Places.found("https://example.org.evil.example/news", found))
        assertFalse(Places.found("news", found), "A word is no address")
    }
}
