package com.airmesh.agents

import com.airmesh.tools.Pocket
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A phone with dozens of tools: a model hears of the few that a task points to, what reads the life of
 * the owner works for the owner alone, and what such a tool finds is the answer as it stands.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OwnToolsTest {
    private fun town(play: suspend Town.(TestScope) -> Unit) = runTest {
        Town(backgroundScope, { currentTime }, zone = ZoneId.of("Europe/Athens")).play(this)
    }

    /** What the model of somebody asks its tools for, and what it then [answers] if not what it was asked. */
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

    private fun named(word: String): (String) -> Boolean = { word in it }

    @Test
    fun `a model hears of the tools that a task points to, and of no others`() = town {
        val anna = citizen("Anna")
        val search = ScriptedTool("search", online = true)
        val calendar = ScriptedTool("calendar", narrow = true).apply { suited = named("tomorrow") }
        val battery = ScriptedTool("battery", narrow = true).apply { suited = named("battery") }
        anna.hands = listOf(search, calendar, battery)
        anna.wants("calendar: tomorrow")
        val id = anna.agency.start("What do I have tomorrow?")
        delay(3_000)

        assertEquals(Stage.DONE, anna.task(id).stage)
        val asking = anna.script.thoughts.first()
        assertEquals(listOf("search", "calendar"), asking.choice, "The battery has nothing to do with it")
        // What never changes stands first, so that a model reads it once: the tools that every task is told of.
        assertTrue("\n- search: does what a test needs.\n" in asking.rules, asking.rules)
        assertFalse("calendar" in asking.rules || "battery" in asking.rules, asking.rules)
        // The tool of this task is shown last, with what it is for.
        val last = asking.examples.takeLast(2)
        assertEquals(
            listOf(
                "There is one more tool from now on:\n- calendar: does what a test needs.\n\nTask: What does calendar say to something?" to "calendar: something",
                "Task: Τι λέει το calendar για κάτι;" to "calendar: κάτι",
            ),
            last.map { it.question to it.answer },
        )
        assertTrue(asking.examples.none { "battery" in it.question || "battery" in it.answer })
        assertEquals(listOf("tomorrow"), calendar.uses)
        assertEquals(listOf(Deed("calendar", "tomorrow", Deed.Outcome.DONE)), anna.task(id).deeds)

        // A task that points to none of them is asked as it always was.
        anna.wants()
        anna.agency.start("Write a poem about the sea.")
        delay(3_000)
        val plain = anna.script.thoughts.first { it.asked == Asked.TOOLS && "poem" in it.text }
        assertEquals(listOf("search"), plain.choice)
        assertTrue(plain.examples.none { "one more tool" in it.question })
        assertEquals(asking.rules, plain.rules, "The same beginning for every task")
    }

    @Test
    fun `with nothing but tools for other tasks, a model is not asked about tools at all`() = town {
        val anna = citizen("Anna")
        anna.hands = listOf(ScriptedTool("calendar", narrow = true).apply { suited = named("tomorrow") })
        val id = anna.agency.start("Write a poem about the sea.")
        delay(1_500)
        assertEquals(Stage.DONE, anna.task(id).stage)
        assertEquals(listOf(Asked.ANSWER), anna.script.thoughts.map { it.asked })
        assertEquals(1_000, anna.task(id).workMs)
    }

    @Test
    fun `of many tools that a task points to, a model hears of three`() = town {
        val anna = citizen("Anna")
        val all = listOf("first", "second", "third", "fourth", "fifth").map { ScriptedTool(it, narrow = true) }
        anna.hands = all + ScriptedTool("search", online = true)
        anna.wants("second: something")
        anna.agency.start("Anything at all.")
        delay(3_000)
        assertEquals(listOf("search", "first", "second", "third"), anna.script.thoughts.first().choice, "What is always there, and the first three of the rest")
        assertEquals(listOf("something"), all[1].uses)
    }

    @Test
    fun `a task about what is on the phone is never handed to a search`() = town {
        val anna = citizen("Anna")
        val weather = ScriptedTool("weather", online = true)
        val search = ScriptedTool("search", online = true, leads = true, searches = true)
        val sms = ScriptedTool("sms", narrow = true, personal = true, answers = true).apply { suited = named("message") }
        val dates = ScriptedTool("dates", narrow = true, answers = true).apply { suited = named("days") }
        anna.hands = listOf(weather, search, sms, dates)
        // A model that thinks of a search first, as small ones do when they read "find".
        anna.wants("search: message with the code")
        val id = anna.agency.start("Find my message with the code")
        delay(3_000)

        val asking = anna.script.thoughts.first()
        assertEquals(listOf("weather", "sms"), asking.choice, "A search is nothing that the model can write for this task")
        assertTrue("\n- search: does what a test needs.\n" in asking.rules, "It is told of the search as ever, so that it reads its rules once")
        assertTrue(search.uses.isEmpty(), "And what it writes all the same goes nowhere")
        assertTrue(anna.task(id).deeds.isEmpty())
        assertEquals(Stage.DONE, anna.task(id).stage)

        // The tool that the task is for works as ever.
        anna.wants("sms: code")
        val found = anna.agency.start("Find my message with the code")
        delay(3_000)
        assertEquals("sms found(code)", anna.task(found).result)

        // A task that points to nothing of the owner's leaves the search where it is.
        anna.wants("search: holidays")
        val other = anna.agency.start("How many days until the holidays?")
        delay(4_000)
        assertEquals(listOf("weather", "search", "dates"), anna.script.thoughts.first { it.asked == Asked.TOOLS && "holidays" in it.text }.choice)
        assertEquals(listOf("holidays"), search.uses)
        assertEquals(listOf("search"), anna.task(other).deeds.map { it.tool })
    }

    @Test
    fun `what a tool of the phone finds is the answer, and no model says it again`() = town {
        val anna = citizen("Anna")
        val battery = ScriptedTool("battery", narrow = true, personal = true, answers = true, quoted = true)
        battery.answer = { "The battery is at 67% and is not charging." }
        anna.hands = listOf(ScriptedTool("search", online = true), battery)
        anna.wants("battery: battery")
        val id = anna.agency.start("How much battery is left?")
        delay(1_050)
        assertEquals(Call("battery", "battery"), anna.agency.writing.value?.using)
        delay(200)

        val task = anna.task(id)
        assertEquals(Stage.DONE, task.stage)
        assertEquals("The battery is at 67% and is not charging.", task.result)
        assertEquals(listOf(Asked.TOOLS), anna.script.thoughts.map { it.asked }, "Asked which tool, and nothing after that")
        assertEquals(1_100, task.workMs, "Choosing and looking: a second and a tenth")
        assertEquals(listOf(Deed("battery", "battery", Deed.Outcome.DONE)), task.deeds)
    }

    @Test
    fun `two tools of the phone answer one below the other`() = town {
        val anna = citizen("Anna")
        val calendar = ScriptedTool("calendar", narrow = true, personal = true, answers = true, quoted = true)
        calendar.answer = { "Tomorrow:\n- 09:00 Dentist" }
        val alarm = ScriptedTool("alarm", narrow = true, personal = true, answers = true, quoted = true)
        alarm.answer = { "The next alarm rings at 07:00." }
        anna.hands = listOf(calendar, alarm)
        anna.wants("calendar: tomorrow\nalarm: next")
        val id = anna.agency.start("What do I have tomorrow, and when does the alarm ring?")
        delay(2_000)
        assertEquals("Tomorrow:\n- 09:00 Dentist\n\nThe next alarm rings at 07:00.", anna.task(id).result)
        assertEquals(1, anna.script.thoughts.size)
    }

    @Test
    fun `with a tool whose findings need a model, the model answers and what the phone read stands below`() = town {
        val anna = citizen("Anna")
        val weather = ScriptedTool("weather", online = true)
        val calendar = ScriptedTool("calendar", narrow = true, personal = true, answers = true, quoted = true)
        calendar.answer = { "Tomorrow:\n- 09:00 Dentist\n- 13:30 Lunch with Maria" }
        calendar.said = { answer, found -> found in answer }
        anna.hands = listOf(weather, calendar)
        anna.wants("weather: Athens\ncalendar: tomorrow", answers = "It will rain in Athens, take an umbrella to the dentist.")
        val id = anna.agency.start("What is the weather in Athens tomorrow, and what do I have?")
        delay(3_000)

        val task = anna.task(id)
        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.map { it.asked })
        assertTrue("calendar: tomorrow\nTomorrow:\n- 09:00 Dentist\n- 13:30 Lunch with Maria\n\n" in anna.script.thoughts.last().text, "The model is told what is in the calendar")
        // Whatever the model made of the calendar, the calendar itself is there to read.
        assertEquals("It will rain in Athens, take an umbrella to the dentist.\n\nTomorrow:\n- 09:00 Dentist\n- 13:30 Lunch with Maria", task.result)
        assertEquals(listOf("weather", "calendar"), task.deeds.map { it.tool })
    }

    @Test
    fun `a tool that the owner keeps closed is not used, and the owner is told so in words that no model made`() = town {
        val anna = citizen("Anna")
        val calendar = ScriptedTool("calendar", narrow = true, personal = true, answers = true, quoted = true).apply { allowed = false }
        anna.hands = listOf(ScriptedTool("search", online = true), calendar)
        anna.wants("calendar: tomorrow")
        val id = anna.agency.start("What do I have tomorrow?")
        delay(1_500)

        val task = anna.task(id)
        assertEquals(Stage.DONE, task.stage)
        assertEquals("The tool \"calendar\" is switched off. Switch it on in the tools of the agent and ask me again.", task.result)
        assertTrue(calendar.uses.isEmpty(), "Nothing was read")
        assertEquals(listOf(Deed("calendar", "tomorrow", Deed.Outcome.CLOSED)), task.deeds)
        assertEquals(listOf(Asked.TOOLS), anna.script.thoughts.map { it.asked }, "No model is asked to make up a calendar")

        // In Greek for whoever asked in Greek.
        anna.wants("calendar: αύριο")
        val greek = anna.agency.start("Τι έχω αύριο;")
        delay(1_500)
        assertEquals("Το εργαλείο «calendar» είναι κλειστό. Άνοιξέ το από τα εργαλεία του πράκτορα και ρώτα με ξανά.", anna.task(greek).result)

        // With something else found, the model answers from that, and the sentence stands below.
        val weather = ScriptedTool("weather", online = true)
        anna.hands = listOf(weather, calendar)
        anna.wants("weather: Athens\ncalendar: tomorrow", answers = "Sunny in Athens.")
        val both = anna.agency.start("What is the weather in Athens tomorrow, and what do I have?")
        delay(3_000)
        assertEquals("Sunny in Athens.\n\nThe tool \"calendar\" is switched off. Switch it on in the tools of the agent and ask me again.", anna.task(both).result)
        val answering = anna.script.thoughts.last()
        assertFalse("calendar" in answering.text, "A model is told nothing of a tool that it could not have: ${answering.text}")
        assertEquals(listOf(Deed.Outcome.DONE, Deed.Outcome.CLOSED), anna.task(both).deeds.map { it.outcome })

        // And once the owner opens it, it works.
        calendar.allowed = true
        calendar.answer = { "Tomorrow: nothing." }
        anna.wants("calendar: tomorrow")
        val open = anna.agency.start("What do I have tomorrow?")
        delay(1_500)
        assertEquals("Tomorrow: nothing.", anna.task(open).result)
    }

    @Test
    fun `what reads the life of the owner never works for the task of somebody else`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val search = ScriptedTool("search", online = true)
        val calendar = ScriptedTool("calendar", narrow = true, personal = true, answers = true)
        val dates = ScriptedTool("dates", narrow = true, answers = true)
        bob.hands = listOf(search, calendar, dates)
        anna.hire(bob)
        // Bob's model would take his calendar if it could.
        bob.wants("calendar: tomorrow")
        anna.script.answer = { thought -> if (thought.asked == Asked.PLAN) "1. Say what is in the calendar tomorrow.\n2. Say what the weather is tomorrow." else null }
        val id = anna.agency.start("What happens tomorrow?", helpers = listOf(bob.node))
        delay(10_000)

        assertEquals(Stage.DONE, anna.task(id).stage)
        val asking = bob.script.thoughts.first { it.asked == Asked.TOOLS }
        assertEquals(listOf("search", "dates"), asking.choice, "Bob's model is not told of his calendar for Anna's task")
        assertTrue(asking.examples.none { "calendar" in it.question || "calendar" in it.answer })
        assertTrue(calendar.uses.isEmpty(), "And what it writes all the same is not done")
        assertTrue(bob.served.single().deeds.isEmpty())

        // For a task of Bob's own it is there.
        bob.wants("calendar: tomorrow")
        val own = bob.agency.start("What do I have tomorrow?")
        delay(3_000)
        assertEquals(listOf("tomorrow"), calendar.uses)
        assertEquals("calendar found(tomorrow)", bob.task(own).result)
    }

    @Test
    fun `the part of an own task that is done on the own phone may look at what is the owner's`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val calendar = ScriptedTool("calendar", narrow = true, personal = true, answers = true).apply { suited = named("calendar") }
        val theirs = ScriptedTool("calendar", narrow = true, personal = true, answers = true).apply { suited = named("calendar") }
        anna.hands = listOf(calendar)
        bob.hands = listOf(theirs)
        anna.hire(bob)
        anna.script.answer = { thought ->
            when (thought.asked) {
                Asked.PLAN -> "1. Say what is in the calendar tomorrow.\n2. Say what is in the calendar on Friday."
                Asked.TOOLS -> "calendar: " + thought.text.substringAfterLast(' ')
                else -> null
            }
        }
        bob.wants("calendar: Friday")
        val id = anna.agency.start("What is in my calendar tomorrow and on Friday?", helpers = listOf(bob.node))
        delay(12_000)

        assertEquals(Stage.DONE, anna.task(id).stage)
        assertEquals(1, calendar.uses.size, "Anna's own part reads Anna's calendar")
        assertTrue(theirs.uses.isEmpty(), "Bob's phone does not read Bob's calendar for Anna")
        assertTrue(bob.script.thoughts.none { it.asked == Asked.TOOLS }, "With nothing else to use, Bob's model is not asked about tools")
    }

    @Test
    fun `what is the owner's is neither lent nor borrowed, whatever it needs`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", brain = null)
        // A tool that looks something up about the owner on the internet, which Anna keeps closed and Bob has open.
        val mine = ScriptedTool("places", online = true, narrow = true, personal = true, answers = true).apply { allowed = false }
        val his = ScriptedTool("places", online = true, narrow = true, personal = true, answers = true)
        val weather = ScriptedTool("weather", online = true)
        anna.hands = listOf(mine)
        bob.hands = listOf(his, weather)
        anna.hire(bob)
        assertEquals(listOf("weather"), anna.store.members.values.single().profile?.hands, "Bob does not offer what is his own")

        anna.wants("places: pharmacy")
        val id = anna.agency.start("Which pharmacy is near me?")
        delay(3_000)
        assertEquals("The tool \"places\" is switched off. Switch it on in the tools of the agent and ask me again.", anna.task(id).result)
        assertEquals(listOf(Deed("places", "pharmacy", Deed.Outcome.CLOSED)), anna.task(id).deeds)
        assertTrue(his.uses.isEmpty())
        assertTrue(sent<Parcel.Use>(anna).isEmpty(), "Nothing about Anna was sent to anybody")

        // And a phone that is asked for it all the same refuses.
        again(anna, bob, Parcel.Use(java.util.UUID.randomUUID(), "places", "pharmacy near Anna"))
        delay(1_000)
        assertEquals(Deed.Outcome.REFUSED, sent<Parcel.Used>(bob).single().outcome)
        assertTrue(his.uses.isEmpty())
    }

    @Test
    fun `nothing of what a tool of the phone found is sent to anybody`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val calendar = ScriptedTool("calendar", narrow = true, personal = true, answers = true, quoted = true)
        calendar.answer = { "SECRET: 09:00 Dentist" }
        anna.hands = listOf(calendar)
        anna.hire(bob)
        val before = sent.size
        anna.wants("calendar: tomorrow")
        val id = anna.agency.start("What do I have tomorrow?")
        delay(5_000)
        assertEquals("SECRET: 09:00 Dentist", anna.task(id).result)
        assertEquals(before, sent.size, "A task that the owner does alone sends nothing: ${sent.drop(before).map { it.second }}")
    }

    /** A tool that reads the battery, and is sure of a task that asks nothing else. */
    private fun battery() = ScriptedTool("battery", narrow = true, personal = true, answers = true).apply {
        suited = named("battery")
        certain = { "why" !in it }
    }

    @Test
    fun `what a tool is sure of is done at once, and no model is asked`() = town {
        val anna = citizen("Anna")
        val search = ScriptedTool("search", online = true)
        val battery = battery()
        anna.hands = listOf(search, battery)
        val id = anna.agency.start("How much battery is left?")
        delay(3_000)

        assertEquals("battery found(How much battery is left?)", anna.task(id).result)
        assertEquals(listOf("How much battery is left?"), battery.uses, "It is given the task as it was written")
        assertEquals(listOf(Deed("battery", "How much battery is left?", Deed.Outcome.DONE)), anna.task(id).deeds)
        assertTrue(anna.script.thoughts.isEmpty(), "Nobody had to think about it")

        // What it is not sure of is put to the model as ever, which may leave the tool where it is.
        val advice = anna.agency.start("Tell me why a battery wears out")
        delay(4_000)
        assertEquals(listOf("search", "battery"), anna.script.thoughts.first().choice)
        assertEquals("Anna did(Tell me why a battery wears out)", anna.task(advice).result)
        assertEquals(1, battery.uses.size)

        // And when the model takes it for a task that wants something explained, the model answers: what the tool read
        // helps with that, and stands below where the model did not say it.
        battery.said = { _, _ -> false }
        anna.wants("battery: level")
        val why = anna.agency.start("Tell me why my battery is low")
        delay(4_000)
        assertEquals("Anna did(Tell me why my battery is low)\n\nbattery found(level)", anna.task(why).result)
        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.takeLast(2).map { it.asked })
    }

    /** A tool for what only the internet knows at this moment: sure of a task that asks nothing else, like those of the phone. */
    private fun rates() = ScriptedTool("currency", online = true, narrow = true, answers = true, quoted = true, live = true).apply {
        suited = { "dollar" in it || "δολάριο" in it }
        certain = { "why" !in it }
    }

    @Test
    fun `what only the internet knows is not made up where there is no way to it`() = town {
        val anna = citizen("Anna")
        val rates = rates().apply { allowed = false }
        anna.hands = listOf(ScriptedTool("search", online = true).apply { allowed = false }, rates)
        val id = anna.agency.start("How much is the dollar?")
        delay(3_000)
        assertEquals(
            "I can only find that on the internet, and the agent has no way there right now. Switch on \"Internet for the agent\" or check the connection of the phone, and ask me again.",
            anna.task(id).result,
        )
        assertEquals(listOf(Deed("currency", "How much is the dollar?", Deed.Outcome.OFFLINE)), anna.task(id).deeds)
        assertTrue(anna.script.thoughts.isEmpty(), "No model was asked to guess what a dollar costs")
        assertTrue(rates.uses.isEmpty())

        // In the language of whoever asked.
        val greek = anna.agency.start("Πόσο έχει το δολάριο;")
        delay(3_000)
        assertEquals(rates.away(true), anna.task(greek).result)
        assertTrue("«Ίντερνετ για τον πράκτορα»" in anna.task(greek).result.orEmpty())

        // A model that takes the tool for a task that it was asked about is not asked to guess either.
        anna.wants("currency: dollar")
        val asked = anna.agency.start("Tell me why the dollar is so strong, and what it costs")
        delay(4_000)
        assertEquals(listOf("currency"), anna.script.thoughts.first().choice, "A search that cannot be used is not shown, the tool for the question is")
        assertEquals(rates.away(false), anna.task(asked).result)
        assertEquals(listOf(Asked.TOOLS), anna.script.thoughts.map { it.asked })

        // With a way there it is used like any tool that is sure.
        rates.allowed = true
        val found = anna.agency.start("How much is the dollar?")
        delay(3_000)
        assertEquals("currency found(How much is the dollar?)", anna.task(found).result)
    }

    @Test
    fun `somebody with a way to the internet looks it up for a phone that has none`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", brain = null)
        val mine = rates().apply { allowed = false }
        val his = rates().apply { answer = { "1 dollar = 0.96 euros" } }
        anna.hands = listOf(mine)
        bob.hands = listOf(his)
        anna.hire(bob)
        assertEquals(listOf("currency"), anna.store.members.values.single().profile?.hands)
        val id = anna.agency.start("How much is the dollar?")
        delay(5_000)
        assertEquals("1 dollar = 0.96 euros", anna.task(id).result)
        assertEquals(listOf("How much is the dollar?"), his.uses, "Bob's phone is given the question as it was written")
        assertEquals(listOf(Deed("currency", "How much is the dollar?", Deed.Outcome.DONE, "Bob")), anna.task(id).deeds)
        assertTrue(anna.script.thoughts.isEmpty() && mine.uses.isEmpty())
    }

    @Test
    fun `a phone without a model answers what its tools are sure of, and nothing else`() = town {
        val anna = citizen("Anna", brain = null)
        val battery = battery()
        anna.hands = listOf(battery)
        val id = anna.agency.start("How much battery is left?")
        delay(3_000)
        assertEquals(Stage.DONE, anna.task(id).stage)
        assertEquals("battery found(How much battery is left?)", anna.task(id).result)

        val advice = anna.agency.start("Tell me why my battery is low")
        delay(3_000)
        assertEquals(Stage.FAILED, anna.task(advice).stage)
        assertEquals(Trouble.NO_MODEL, anna.task(advice).trouble)
        assertEquals(1, battery.uses.size, "Nothing was read for a task that nobody could answer")

        // Of a task that asks two things, it answers the one that a tool knows and says what the other takes.
        val both = anna.agency.start("How much battery is left, and what is a good name for a boat?")
        delay(3_000)
        assertEquals("battery found(How much battery is left)\n\nThe rest takes a model. Choose one and ask me again.", anna.task(both).result)
        val greek = anna.agency.start("Πόσο battery έχω, και τι όνομα να δώσω στη βάρκα;")
        delay(3_000)
        assertEquals("battery found(Πόσο battery έχω)\n\nΓια τα υπόλοιπα χρειάζεται μοντέλο. Διάλεξε ένα και ρώτα με ξανά.", anna.task(greek).result)
    }

    @Test
    fun `a task that asks two things has each of them done by the tool that is sure of it`() = town {
        val anna = citizen("Anna")
        val weather = ScriptedTool("weather", online = true).apply { suited = named("weather") }
        val battery = battery()
        val wifi = ScriptedTool("network", narrow = true, personal = true, answers = true).apply {
            suited = named("wifi")
            certain = { true }
        }
        anna.hands = listOf(weather, battery, wifi)
        val two = anna.agency.start("Is the wifi on, and how much battery is left?")
        delay(3_000)
        assertEquals("network found(Is the wifi on)\n\nbattery found(how much battery is left)", anna.task(two).result, "In the order in which they were asked")
        assertEquals(listOf("Is the wifi on"), wifi.uses, "Each reads what is asked of it, and not what is asked of the other")
        assertTrue(anna.script.thoughts.isEmpty())

        // Of what no tool is sure of, the model is asked, and of nothing else: it does not hear of the battery again.
        anna.wants("weather: Athens")
        val mixed = anna.agency.start("How much battery is left, and what is the weather in Athens?")
        delay(5_000)
        val asking = anna.script.thoughts.first()
        assertEquals(Asked.TOOLS, asking.asked)
        assertTrue("what is the weather in Athens" in asking.text && "battery" !in asking.question.joinToString("") { it.text }, asking.text)
        assertEquals(listOf("weather"), asking.choice)
        assertEquals(listOf("battery", "weather"), anna.task(mixed).deeds.map { it.tool })
        // What the tool was sure of stands as it said it. The model answers what is left, which it took a tool for: a question
        // of its own, and what the battery said is none of it.
        val answering = anna.script.thoughts.last()
        assertEquals(Asked.ANSWER, answering.asked)
        assertTrue(
            "battery" !in answering.text && "weather: Athens\nweather found(Athens)\n\nThe task: what is the weather in Athens\n\n" in answering.text && "The task: How much" !in answering.text,
            answering.text,
        )
        assertEquals(
            "battery found(How much battery is left)\n\nAnna did(How much battery is left, and what is the weather in Athens?)",
            anna.task(mixed).result,
        )

        // In the order in which it was asked, whichever of the two a tool knew.
        anna.wants("weather: Athens")
        weather.said = { _, _ -> false }
        val turned = anna.agency.start("What is the weather in Athens, and how much battery is left?")
        delay(5_000)
        assertEquals(
            "Anna did(What is the weather in Athens, and how much battery is left?)\n\nweather found(Athens)\n\nbattery found(how much battery is left)",
            anna.task(turned).result,
        )

        // Where the model takes no tool for the rest, it answers that from what it knows, and from what the tool said.
        anna.wants()
        val rest = anna.agency.start("How much battery is left, and what is a good name for a boat?")
        delay(5_000)
        assertEquals("battery found(How much battery is left)\n\nAnna did(How much battery is left, and what is a good name for a boat?)", anna.task(rest).result)
        val alone = anna.script.thoughts.last()
        assertTrue(
            alone.text.endsWith(
                "This was found just now, and whoever asked has read it already:\n\nbattery found(How much battery is left)\n\nThe task: what is a good name for a boat\n\n" +
                    "Answer the task now. Write only what the task asks for. Do not write again what was found: it has been read.",
            ),
            alone.text,
        )

        // A tool that is sure and closed: its owner is told so in its place, and the model is told nothing of it.
        battery.allowed = false
        val shut = anna.agency.start("How much battery is left, and what is a good name for a boat?")
        delay(5_000)
        assertEquals(
            "The tool \"battery\" is switched off. Switch it on in the tools of the agent and ask me again.\n\n" +
                "Anna did(How much battery is left, and what is a good name for a boat?)",
            anna.task(shut).result,
        )
        assertTrue("battery" !in anna.script.thoughts.last().text, anna.script.thoughts.last().text)
    }

    @Test
    fun `what one verb asks of several tools is shared between them, and no model is asked`() = town {
        val anna = citizen("Anna")
        anna.hands = Pocket().hands()
        val calls = anna.agency.start("Έχω αναπάντητες κλήσεις και αδιάβαστα μηνύματα;")
        delay(3_000)
        val told = anna.task(calls).result.orEmpty()
        assertTrue(told.startsWith("SMS, αδιάβαστα (3):") && "\n\nΚλήσεις, αναπάντητες (2):" in told && "\n\nAirMesh, αδιάβαστα (2):" in told, told)
        assertEquals(listOf("sms", "calls", "chats"), anna.task(calls).deeds.map { it.tool })
        assertTrue(anna.script.thoughts.isEmpty(), "Each of them knew its own words, and what the others knew was theirs")

        // What is said for all of them is read by each: from whom.
        val maria = anna.agency.start("Do I have any calls or texts from Maria?")
        delay(3_000)
        assertEquals(
            "SMS, Μαρία Παπαδοπούλου (2):\n- Μαρία Παπαδοπούλου, today 08:52, unread: Θα αργήσω 10 λεπτά, κράτα μου θέση.\n- to Μαρία Παπαδοπούλου, yesterday 21:14: Εντάξει, σε περιμένω.\n\n" +
                "Calls, Μαρία Παπαδοπούλου (1):\n- Μαρία Παπαδοπούλου, yesterday 11:05, outgoing, 1 min 10 s",
            anna.task(maria).result,
        )
        assertTrue(anna.script.thoughts.isEmpty())

        // A tool that is not at hand for the words of the whole task is, for its share of them.
        val both = anna.agency.start("Πόση μπαταρία και χώρο έχω;")
        delay(3_000)
        assertEquals(
            "Η μπαταρία είναι στο 67% και δεν φορτίζει. Έχει θερμοκρασία 28,5 °C.\n\n" +
                "Google Pixel 8, Android 14. Αποθηκευτικός χώρος: 38 GB ελεύθερα από 128 GB. Μνήμη: 2,9 GB ελεύθερα από 8 GB. Ανοιχτό εδώ και 2 μέρες και 13 ώρες.",
            anna.task(both).result,
        )
        assertTrue(anna.script.thoughts.isEmpty())
    }

    @Test
    fun `a thing that is asked about a place named before is asked with the place`() = town {
        val anna = citizen("Anna")
        anna.hands = Pocket().hands()
        anna.wants("weather: Τόκιο")
        val id = anna.agency.start("Τι ώρα είναι στο Τόκιο και τι καιρό έχει εκεί;")
        delay(5_000)
        val asking = anna.script.thoughts.first()
        assertEquals(Asked.TOOLS, asking.asked)
        assertTrue("τι καιρό έχει στο Τόκιο" in asking.text && "εκεί" !in asking.text, asking.text)
        assertTrue(anna.task(id).result.orEmpty().startsWith("Τόκιο: 16:15, Τρίτη 29 Δεκεμβρίου, 7 ώρες μπροστά από εδώ.\n\n"), anna.task(id).result)
        assertEquals(listOf("time", "weather"), anna.task(id).deeds.map { it.tool })
    }

    @Test
    fun `a tool that is sure and closed says so, and no model makes something up`() = town {
        val anna = citizen("Anna")
        val battery = battery().apply { allowed = false }
        anna.hands = listOf(ScriptedTool("search", online = true), battery)
        val id = anna.agency.start("How much battery is left?")
        delay(3_000)
        assertEquals("The tool \"battery\" is switched off. Switch it on in the tools of the agent and ask me again.", anna.task(id).result)
        assertEquals(listOf(Deed("battery", "How much battery is left?", Deed.Outcome.CLOSED)), anna.task(id).deeds)
        assertTrue(battery.uses.isEmpty() && anna.script.thoughts.isEmpty())
    }

    @Test
    fun `what the own phone knows is not handed to those who help`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        anna.hire(bob)
        val battery = battery()
        anna.hands = listOf(battery)
        val id = anna.agency.start("How much battery is left?", helpers = listOf(bob.node))
        delay(4_000)
        assertEquals("battery found(How much battery is left?)", anna.task(id).result)
        assertTrue(sent<Parcel.Assign>(anna).isEmpty(), "Bob cannot know, and is not asked")
        assertTrue(anna.parts(id).isEmpty() && anna.script.thoughts.isEmpty() && bob.script.thoughts.isEmpty())

        // What only counts is the same on every phone: whoever is given such a task answers it without thinking.
        val dates = ScriptedTool("dates", narrow = true, answers = true).apply {
            suited = named("days")
            certain = { true }
        }
        val bobs = battery().apply { suited = { true } }
        bob.hands = listOf(dates, bobs)
        val counted = anna.agency.start("How many days until Easter?", helpers = listOf(bob.node), withMe = false)
        delay(6_000)
        assertEquals("dates found(How many days until Easter?)", anna.task(counted).result)
        assertTrue(bob.script.thoughts.isEmpty(), "Bob's model was not asked")
        assertEquals(listOf("How many days until Easter?"), dates.uses)

        // And what is Bob's own is not read for Anna, however sure the tool is of it.
        anna.hands = emptyList()
        val theirs = anna.agency.start("How much battery does Bob have left?", helpers = listOf(bob.node), withMe = false)
        delay(8_000)
        assertEquals("Bob did(How much battery does Bob have left?)", anna.task(theirs).result)
        assertTrue(bobs.uses.isEmpty())
    }

    @Test
    fun `the tools of a real phone, from the task to the answer`() = town {
        val anna = citizen("Anna")
        val pocket = Pocket()
        anna.hands = pocket.hands()
        // What a model would write. The tools read the task and not what the model made of it.
        anna.script.answer = { thought ->
            when {
                thought.asked != Asked.TOOLS -> null
                "μπαταρία" in thought.text -> "battery: μπαταρία"
                "2 + 2" in thought.text -> "calculator: 2 + 2\ncalendar: αύριο"
                "αύριο" in thought.text -> "calendar: avrio"
                "Πάσχα" in thought.text -> "holidays: Πάσχα"
                else -> Calls.NONE
            }
        }
        val battery = anna.agency.start("Πόση μπαταρία έχω;")
        delay(3_000)
        assertEquals("Η μπαταρία είναι στο 67% και δεν φορτίζει. Έχει θερμοκρασία 28,5 °C.", anna.task(battery).result)
        assertEquals(listOf(Deed("battery", "Η μπαταρία είναι στο 67% και δεν φορτίζει", Deed.Outcome.DONE)), anna.task(battery).deeds)

        val tomorrow = anna.agency.start("Τι έχω αύριο;")
        delay(3_000)
        assertEquals("Αύριο, Τετάρτη 30 Δεκεμβρίου:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 13:30–14:30 Φαγητό με τη Μαρία", anna.task(tomorrow).result)
        assertEquals(listOf(Deed("calendar", "Αύριο, Τετάρτη 30 Δεκεμβρίου", Deed.Outcome.DONE)), anna.task(tomorrow).deeds, "What is noted of it is its first line")
        assertTrue(anna.script.thoughts.isEmpty(), "The tools were sure of both, and no model was asked about either")

        // What a tool is not sure of, a model decides. What looks things up out there is not to be had for a task about the owner.
        val why = anna.agency.start("Γιατί αδειάζει τόσο γρήγορα η μπαταρία μου;")
        delay(4_000)
        val asking = anna.script.thoughts.first { it.asked == Asked.TOOLS }
        assertEquals(listOf("weather", "page", "calculator", "battery"), asking.choice)
        assertEquals("Anna did(Γιατί αδειάζει τόσο γρήγορα η μπαταρία μου;)\n\nΗ μπαταρία είναι στο 67% και δεν φορτίζει. Έχει θερμοκρασία 28,5 °C.", anna.task(why).result)

        // Next to a tool whose findings a model has to put into words, the model answers. What it leaves out stands below.
        val both = anna.agency.start("Πόσο κάνει 2 + 2 και τι έχω αύριο;")
        delay(4_000)
        assertEquals(
            "Anna did(Πόσο κάνει 2 + 2 και τι έχω αύριο;)\n\n2 + 2 = 4\n\nΑύριο, Τετάρτη 30 Δεκεμβρίου:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 13:30–14:30 Φαγητό με τη Μαρία",
            anna.task(both).result,
        )
        assertEquals(listOf("calculator", "calendar"), anna.task(both).deeds.map { it.tool })

        // What only counts reads nothing of the owner's, and has no switch.
        pocket.shut += "holidays"
        val easter = anna.agency.start("Πότε είναι το Πάσχα;")
        delay(3_000)
        assertEquals(listOf(Deed.Outcome.DONE), anna.task(easter).deeds.map { it.outcome }, "What only counts is never closed")
        assertTrue(anna.task(easter).result!!.startsWith("Κυριακή του Πάσχα: Κυριακή 2 Μαΐου 2027"), anna.task(easter).result)

        pocket.shut += "calendar"
        val closed = anna.agency.start("Τι έχω αύριο;")
        delay(3_000)
        assertEquals("Το εργαλείο «Ημερολόγιο» είναι κλειστό. Άνοιξέ το από τα εργαλεία του πράκτορα και ρώτα με ξανά.", anna.task(closed).result)
        assertEquals(listOf(Deed("calendar", "Τι έχω αύριο;", Deed.Outcome.CLOSED)), anna.task(closed).deeds)
    }
}
