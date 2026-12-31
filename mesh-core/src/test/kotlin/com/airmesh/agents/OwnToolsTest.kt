package com.airmesh.agents

import com.airmesh.tools.Pocket
import com.airmesh.tools.World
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
 * the owner works for the owner alone, and what such a tool finds is the answer as it stands where the
 * tool was sure that the task asks for just that. Where a model took the tool, the model answers.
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
        sms.said = { answer, found -> found in answer }
        val found = anna.agency.start("Find my message with the code")
        delay(3_000)
        assertEquals("Anna did(Find my message with the code)\n\nsms found(code)", anna.task(found).result)

        // A task that points to nothing of the owner's leaves the search where it is.
        anna.wants("search: holidays")
        val other = anna.agency.start("How many days until the holidays?")
        delay(4_000)
        assertEquals(listOf("weather", "search", "dates"), anna.script.thoughts.first { it.asked == Asked.TOOLS && "holidays" in it.text }.choice)
        assertEquals(listOf("holidays"), search.uses)
        assertEquals(listOf("search"), anna.task(other).deeds.map { it.tool })
    }

    @Test
    fun `what a model takes a tool of the phone for, the model answers, and what the tool read stands below`() = town {
        val anna = citizen("Anna")
        val battery = ScriptedTool("battery", narrow = true, personal = true, answers = true, quoted = true)
        battery.answer = { "The battery is at 67% and is not charging." }
        battery.said = { answer, found -> found in answer }
        anna.hands = listOf(ScriptedTool("search", online = true), battery)
        // The tool was not sure that the task asks for what it reads, and it does not: how full the battery is, is no
        // answer to whether it lasts. So nobody is told only that.
        anna.wants("battery: battery", answers = "Charge it before you leave.")
        val id = anna.agency.start("Will my battery last until the evening?")
        delay(1_050)
        assertEquals(Call("battery", "battery"), anna.agency.writing.value?.using)
        delay(1_200)

        val task = anna.task(id)
        assertEquals(Stage.DONE, task.stage)
        assertEquals("Charge it before you leave.\n\nThe battery is at 67% and is not charging.", task.result)
        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.map { it.asked })
        assertTrue("battery: battery\nThe battery is at 67% and is not charging.\n\n" in anna.script.thoughts.last().text, anna.script.thoughts.last().text)
        assertEquals(2_100, task.workMs, "Choosing, looking and answering")
        assertEquals(listOf(Deed("battery", "battery", Deed.Outcome.DONE)), task.deeds)

        // An answer that says what the tool read stands alone.
        anna.wants("battery: battery", answers = "The battery is at 67% and is not charging. That is enough for an evening.")
        val said = anna.agency.start("Will my battery last until the evening?")
        delay(3_000)
        assertEquals("The battery is at 67% and is not charging. That is enough for an evening.", anna.task(said).result)
    }

    @Test
    fun `what takes a tool beyond doubt and asks for more is read without a model being asked whether, and a model answers`() = town {
        val anna = citizen("Anna")
        val search = ScriptedTool("search", online = true)
        val outside = ScriptedTool("outside", narrow = true, personal = true, answers = true, quoted = true).apply {
            suited = named("wear")
            feeding = { true }
            answer = { "Today: 8 to 14 °C, light rain." }
            said = { _, _ -> false }
        }
        anna.hands = listOf(search, outside)
        anna.wants(answers = "A jacket, and take an umbrella.")
        val id = anna.agency.start("What should I wear today?")
        delay(50)
        assertEquals(Call("outside", "What should I wear today?"), anna.agency.writing.value?.using, "Read at once: no model was asked which tool")
        delay(2_100)

        val task = anna.task(id)
        assertEquals("A jacket, and take an umbrella.\n\nToday: 8 to 14 °C, light rain.", task.result, "What the tool read is no answer to the task. A model gives that, and the weather stands below")
        assertEquals(listOf(Asked.ANSWER), anna.script.thoughts.map { it.asked })
        assertTrue("outside: What should I wear today?\nToday: 8 to 14 °C, light rain.\n\n" in anna.script.thoughts.single().text, anna.script.thoughts.single().text)
        assertEquals(listOf("What should I wear today?"), outside.uses, "It is given the task as it was written")
        assertEquals(1_100, task.workMs, "Looking and answering")

        // Closed, it says so, and no model makes the weather up.
        outside.allowed = false
        val shut = anna.agency.start("What should I wear today?")
        delay(2_000)
        assertEquals("The tool \"outside\" is switched off. Switch it on in the tools of the agent and ask me again.", anna.task(shut).result)
        assertEquals(1, anna.script.thoughts.size, "Nobody thought about it")
        outside.allowed = true

        // Next to something that another tool is sure of: that stands as the tool said it, and the model answers the rest.
        val battery = battery()
        anna.hands = listOf(search, outside, battery)
        anna.wants(answers = "A jacket.")
        val both = anna.agency.start("How much battery is left, and what should I wear today?")
        delay(3_000)
        assertEquals("battery found(How much battery is left)\n\nA jacket.\n\nToday: 8 to 14 °C, light rain.", anna.task(both).result)
        assertEquals(listOf("battery", "outside"), anna.task(both).deeds.map { it.tool })
        assertEquals(listOf(Asked.ANSWER, Asked.ANSWER), anna.script.thoughts.map { it.asked }, "Asked to answer, and never which tool")

        // And next to something that nobody is sure of, the model is asked about that, and does not get the tool twice.
        anna.wants("outside: today\nsearch: boat names", answers = "A jacket, and call it Meltemi.")
        val mixed = anna.agency.start("What should I wear today, and what is a good name for a boat?")
        delay(4_000)
        assertEquals(listOf("outside", "search"), anna.task(mixed).deeds.map { it.tool })
        assertEquals("what should I wear today".length, outside.uses.last().length, "Read once, for the thing that is its own: ${outside.uses}")
        assertTrue(anna.task(mixed).result.orEmpty().startsWith("A jacket, and call it Meltemi."), anna.task(mixed).result)

        // A phone without a model reads nothing for what only a model could answer.
        val carl = citizen("Carl", brain = null)
        val theirs = ScriptedTool("outside", narrow = true, personal = true, answers = true).apply {
            suited = named("wear")
            feeding = { true }
        }
        carl.hands = listOf(theirs)
        val none = carl.agency.start("What should I wear today?")
        delay(2_000)
        assertEquals(Trouble.NO_MODEL, carl.task(none).trouble)
        assertTrue(theirs.uses.isEmpty())
    }

    @Test
    fun `what a model says against what was read is left out, and what was read stands below`() = town {
        val anna = citizen("Anna")
        val calendar = ScriptedTool("calendar", narrow = true, personal = true, answers = true, quoted = true).apply {
            feeding = { true }
            answer = { "What comes again:\n- Gym: Monday, always 10:00–12:00" }
            holding = { answer, _ -> answer.lines().filter { "Tuesday" !in it }.joinToString("\n") }
        }
        anna.hands = listOf(calendar)
        anna.wants(answers = "A steady week.\nThe gym is on Tuesday.\nIt leaves you the weekend.")
        val id = anna.agency.start("What do you think of my schedule?")
        delay(3_000)
        // It has said all that it found, as far as the tool can tell, and still what was read is there to see.
        assertEquals("A steady week.\nIt leaves you the weekend.\n\nWhat comes again:\n- Gym: Monday, always 10:00–12:00", anna.task(id).result)
        // Where all of an answer is wrong, what was read is the answer.
        anna.wants(answers = "The gym is on Tuesday.")
        val wrong = anna.agency.start("What do you think of my schedule?")
        delay(3_000)
        assertEquals("What comes again:\n- Gym: Monday, always 10:00–12:00", anna.task(wrong).result)
        // And a right one is left as it is.
        anna.wants(answers = "The gym is on Monday.")
        val right = anna.agency.start("What do you think of my schedule?")
        delay(3_000)
        assertEquals("The gym is on Monday.", anna.task(right).result)
    }

    @Test
    fun `what a tool says in place of a finding stands as it said it, and no model answers in its stead`() = town {
        val anna = citizen("Anna")
        val sea = ScriptedTool("sea", online = true, narrow = true, answers = true, quoted = true, live = true)
        val which = "For which place? Ask me like this: how is the sea at Rafina tomorrow?"
        sea.answer = { Aside.of(which) }
        anna.hands = listOf(ScriptedTool("search", online = true), sea)
        // The model took the tool, and the tool cannot do without a place. A model that is asked to answer from that
        // answers that the sea is fine.
        anna.wants("sea: today", answers = "The sea is fine for a swim today.")
        val id = anna.agency.start("Is the sea fit for a swim today?")
        delay(3_000)
        assertEquals(which, anna.task(id).result, "As the tool said it, without the mark that says so")
        assertEquals(listOf(Asked.TOOLS), anna.script.thoughts.map { it.asked })
        assertEquals(listOf(Deed("sea", "today", Deed.Outcome.DONE)), anna.task(id).deeds)
        assertEquals(1_100, anna.task(id).workMs, "Choosing and looking, and no answering")

        // With something else that was found, a model answers from that, and never reads what the tool wants to be told.
        val calendar = ScriptedTool("calendar", narrow = true, personal = true, answers = true, quoted = true)
        calendar.answer = { "Today:\n- 17:00 English" }
        calendar.said = { answer, found -> found in answer }
        anna.hands = listOf(sea, calendar)
        anna.wants("sea: today\ncalendar: today", answers = "You have English at five.")
        val both = anna.agency.start("Is the sea fit for a swim today, and do I have the time?")
        delay(3_000)
        assertEquals("You have English at five.\n\nToday:\n- 17:00 English\n\n$which", anna.task(both).result)
        assertTrue(which !in anna.script.thoughts.last().text && "sea:" !in anna.script.thoughts.last().text.substringAfter("Found just now"), anna.script.thoughts.last().text)
    }

    @Test
    fun `what a tool did is told as the tool says it, whoever took the tool`() = town {
        val anna = citizen("Anna")
        val dial = ScriptedTool("dial", narrow = true, personal = true, answers = true, quoted = true)
        dial.answer = { "A call to Maria is ready. Tap the button to make it." }
        dial.standing = { true }
        anna.hands = listOf(ScriptedTool("search", online = true), dial)
        // A model that puts this in its own words says that it called.
        anna.wants("dial: Maria", answers = "I called Maria.")
        val id = anna.agency.start("I should ring Maria about tonight")
        delay(3_000)
        assertEquals("A call to Maria is ready. Tap the button to make it.", anna.task(id).result)
        assertEquals(listOf(Asked.TOOLS), anna.script.thoughts.map { it.asked })
    }

    @Test
    fun `what the tool of somebody else says in place of a finding stands as well`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", brain = null)
        val which = "Name the currencies, like: how many euros are 100 dollars?"
        val mine = rates().apply { allowed = false }
        val his = rates().apply { answer = { Aside.of(which) } }
        anna.hands = listOf(mine)
        bob.hands = listOf(his)
        anna.hire(bob)
        // Not sure of it, so a model takes the tool, and Bob's phone is the one with a way to the internet.
        anna.wants("currency: dollar", answers = "A dollar is about one euro.")
        val id = anna.agency.start("And why does the dollar matter?")
        delay(6_000)
        assertEquals(which, anna.task(id).result, "The mark came along from Bob's phone, and is gone from what is read")
        assertEquals(listOf(Asked.TOOLS), anna.script.thoughts.map { it.asked })
        assertEquals(listOf(Deed("currency", "dollar", Deed.Outcome.DONE, "Bob")), anna.task(id).deeds)
    }

    @Test
    fun `two tools of the phone that a model took stand one below the other, under what it answers`() = town {
        val anna = citizen("Anna")
        val calendar = ScriptedTool("calendar", narrow = true, personal = true, answers = true, quoted = true)
        calendar.answer = { "Tomorrow:\n- 09:00 Dentist" }
        calendar.said = { answer, found -> found in answer }
        val alarm = ScriptedTool("alarm", narrow = true, personal = true, answers = true, quoted = true)
        alarm.answer = { "The next alarm rings at 07:00." }
        alarm.said = { answer, found -> found in answer }
        anna.hands = listOf(calendar, alarm)
        anna.wants("calendar: tomorrow\nalarm: next", answers = "Two hours after the alarm you are at the dentist.")
        val id = anna.agency.start("How long after my alarm is my first appointment tomorrow?")
        delay(3_000)
        assertEquals("Two hours after the alarm you are at the dentist.\n\nTomorrow:\n- 09:00 Dentist\n\nThe next alarm rings at 07:00.", anna.task(id).result)
        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.map { it.asked })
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
        calendar.said = { answer, found -> found in answer }
        anna.wants("calendar: tomorrow", answers = "You are free.")
        val open = anna.agency.start("What do I have tomorrow?")
        delay(3_000)
        assertEquals("You are free.\n\nTomorrow: nothing.", anna.task(open).result)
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
        assertEquals(listOf(Deed("calendar", "tomorrow", Deed.Outcome.DONE)), bob.task(own).deeds)
        assertTrue("calendar: tomorrow\ncalendar found(tomorrow)\n\n" in bob.script.thoughts.last().text, "His model answers from what his calendar says")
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
        calendar.said = { answer, found -> found in answer }
        anna.hands = listOf(calendar)
        anna.hire(bob)
        val before = sent.size
        anna.wants("calendar: tomorrow")
        val id = anna.agency.start("What do I have tomorrow?")
        delay(5_000)
        assertEquals("Anna did(What do I have tomorrow?)\n\nSECRET: 09:00 Dentist", anna.task(id).result)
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
            "battery" !in answering.text && "weather: Athens\nweather found(Athens)\n\nThe task: what is the weather in Athens?\n\n" in answering.text && "The task: How much" !in answering.text,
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
                "This was found just now, and whoever asked has read it already:\n\nbattery found(How much battery is left)\n\nThe task: what is a good name for a boat?\n\n" +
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

        // What empties the battery is nothing that it tells. That is said, and no model is asked to guess.
        val why = anna.agency.start("Γιατί αδειάζει τόσο γρήγορα η μπαταρία μου;")
        delay(4_000)
        assertTrue(anna.script.thoughts.isEmpty(), "A small model that was asked said that it drains because it is at 67%")
        assertEquals(
            "Η μπαταρία είναι στο 67% και δεν φορτίζει. Έχει θερμοκρασία 28,5 °C.\nΤι την αδειάζει δεν φαίνεται από εδώ. Το Android δείχνει πόσο ξόδεψε κάθε εφαρμογή, στις Ρυθμίσεις › Μπαταρία.",
            anna.task(why).result,
        )

        // What asks for more than one thing of the phone tells: that thing is read without a model being asked whether, and
        // the model answers. What was read stands below.
        val lasts = anna.agency.start("Φτάνει η μπαταρία μέχρι το βράδυ;")
        delay(4_000)
        assertEquals(listOf(Asked.ANSWER), anna.script.thoughts.map { it.asked })
        assertEquals("Anna did(Φτάνει η μπαταρία μέχρι το βράδυ;)\n\nΗ μπαταρία είναι στο 67% και δεν φορτίζει. Έχει θερμοκρασία 28,5 °C.", anna.task(lasts).result)

        // What a tool is not sure of, a model decides. What looks things up out there is not to be had for a task about the owner.
        anna.script.thoughts.clear()
        val odd = anna.agency.start("Η μπαταρία μου φουσκώνει, είναι επικίνδυνο;")
        delay(4_000)
        val asking = anna.script.thoughts.first { it.asked == Asked.TOOLS }
        assertEquals(listOf("weather", "page", "calculator", "battery"), asking.choice)
        assertEquals(
            "Anna did(Η μπαταρία μου φουσκώνει, είναι επικίνδυνο;)\n\nΗ μπαταρία είναι στο 67% και δεν φορτίζει. Έχει θερμοκρασία 28,5 °C.", anna.task(odd).result,
            "And what it took the tool for, it answers itself: how full the battery is, is no answer to that",
        )
        anna.script.thoughts.clear()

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

    @Test
    fun `a day that a task named holds for what it asks next, and what a real tool wants to be told is told`() = town {
        val anna = citizen("Anna")
        val pocket = Pocket()
        anna.hands = pocket.hands(World.web())
        // What a small model wrote for the question about the sea, and what it then made of the question back.
        anna.script.answer = { thought ->
            when (thought.asked) {
                Asked.TOOLS -> if ("θάλασσα" in thought.text) "sea: σήμερα" else Calls.NONE
                Asked.ANSWER -> if ("θάλασσα" in thought.text) "Σήμερα κάνει για θάλασσα." else "Πάρε ζακέτα."
                else -> null
            }
        }
        // The clothes of tomorrow: the weather is read for the day that the first half named, and for no other.
        val both = anna.agency.start("Τι έχω αύριο και τι να φορέσω;")
        delay(5_000)
        assertEquals(
            "Αύριο, Τετάρτη 30 Δεκεμβρίου:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 13:30–14:30 Φαγητό με τη Μαρία\n\n" +
                "Μπουφάν με πουλόβερ ή φούτερ από μέσα: η μέρα έχει από 8 έως 15 °C.\nΟ καιρός εκεί που είσαι (Αθήνα):\nΑύριο, Τετάρτη 30 Δεκεμβρίου: από 8 έως 15 °C, συννεφιά, χωρίς βροχή.",
            anna.task(both).result,
        )
        assertEquals(listOf("calendar", "outside"), anna.task(both).deeds.map { it.tool })
        assertEquals(emptyList(), anna.script.thoughts.map { it.asked }, "Both say it themselves")
        // The weather of a town, which a model has to take a tool for: it is asked about the day as well, and so is what answers.
        val writes = anna.script.answer
        anna.script.answer = { thought ->
            when (thought.asked) {
                Asked.TOOLS -> "weather: Αθήνα"
                Asked.ANSWER -> "Αύριο θα έχει συννεφιά."
                else -> null
            }
        }
        for ((task, thing) in listOf(
            "Τι έχω αύριο και τι καιρό θα κάνει στην Αθήνα;" to "τι καιρό θα κάνει στην Αθήνα αύριο;",
            "What do I have tomorrow and what will the weather be like in Athens?" to "what will the weather be like in Athens tomorrow?",
            // It has a day of its own, or it is asked before any was named.
            "Τι έχω αύριο και τι καιρό θα κάνει το Σάββατο στην Αθήνα;" to "τι καιρό θα κάνει το Σάββατο στην Αθήνα;",
        )) {
            anna.script.thoughts.clear()
            val town = anna.agency.start(task)
            delay(5_000)
            assertEquals(listOf("calendar", "weather"), anna.task(town).deeds.map { it.tool }, task)
            assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.map { it.asked }, task)
            anna.script.thoughts.forEach { thought -> assertTrue(thought.text.lines().any { it.endsWith("ask: $thing") }, thought.text) }
        }
        // What has nothing to do with a day is asked as it was written.
        anna.script.answer = { null }
        anna.script.thoughts.clear()
        val other = anna.agency.start("Τι έχω αύριο και ποιο είναι ένα καλό όνομα για βάρκα;")
        delay(5_000)
        assertTrue("The task: ποιο είναι ένα καλό όνομα για βάρκα;" in anna.script.thoughts.last().text, anna.script.thoughts.last().text)
        assertEquals(listOf("calendar"), anna.task(other).deeds.map { it.tool })
        anna.script.thoughts.clear()
        // The sun and the holidays are asked about that day too, and nobody has to think about it.
        val dusk = anna.agency.start("Τι έχω αύριο και τι ώρα νυχτώνει;")
        delay(3_000)
        assertTrue("\n\nΑθήνα, αύριο, Τετάρτη 30 Δεκεμβρίου: ο ήλιος ανατέλλει" in anna.task(dusk).result.orEmpty(), anna.task(dusk).result)
        // And a time of the day is one of the day that was spoken of. Not of the one that is over, when what is to come is asked.
        val split = anna.agency.start("Τι έχω αύριο το πρωί και τι έχω το μεσημέρι;")
        delay(3_000)
        assertEquals(
            "Αύριο, Τετάρτη 30 Δεκεμβρίου το πρωί:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n\nΑύριο, Τετάρτη 30 Δεκεμβρίου το μεσημέρι:\n- 13:30–14:30 Φαγητό με τη Μαρία",
            anna.task(split).result,
        )
        val past = anna.agency.start("Τι είχα χθες και τι ώρα νυχτώνει;")
        delay(3_000)
        assertTrue("\n\nΑθήνα, σήμερα, Τρίτη 29 Δεκεμβρίου: ο ήλιος ανατέλλει" in anna.task(past).result.orEmpty(), anna.task(past).result)
        val idle = anna.agency.start("Τι έχω την Παρασκευή και είναι αργία;")
        delay(3_000)
        assertTrue("\n\nΠαρασκευή 1 Ιανουαρίου 2027: αργία, Πρωτοχρονιά." in anna.task(idle).result.orEmpty(), anna.task(idle).result)
        assertEquals(emptyList(), anna.script.thoughts.map { it.asked })
        anna.script.answer = writes

        // Said the other way round, the day belongs to what stands with it, and the clothes are those of today.
        val turned = anna.agency.start("Τι να φορέσω και τι έχω αύριο;")
        delay(5_000)
        assertTrue("Σήμερα: από 8 έως 14 °C" in anna.task(turned).result.orEmpty(), anna.task(turned).result)
        anna.script.thoughts.clear()

        // Whether the sea is fit for a swim, with no place named. The model took the tool for it, and what the tool wants
        // to be told is the answer: not that the sea is fine, which the model made of it.
        val sea = anna.agency.start("Κάνει για θάλασσα σήμερα;")
        delay(4_000)
        assertEquals("Για ποιο μέρος; Ρώτα με έτσι: πώς είναι η θάλασσα αύριο στη Ραφήνα;", anna.task(sea).result)
        assertEquals(listOf(Asked.TOOLS), anna.script.thoughts.map { it.asked })
        anna.script.thoughts.clear()

        // What to wear to somewhere: the weather is read for that as well, wherever one is going.
        val out = anna.agency.start("Τι να φορέσω στο ραντεβού απόψε;")
        delay(4_000)
        assertEquals(listOf("outside"), anna.task(out).deeds.map { it.tool })
        assertEquals(listOf(Asked.ANSWER), anna.script.thoughts.map { it.asked })
        assertTrue(anna.task(out).result.orEmpty().startsWith("Πάρε ζακέτα.\n\nΜπουφάν με πουλόβερ ή φούτερ από μέσα: η μέρα έχει από 8 έως 14 °C. Πάρε και ομπρέλα: έρχεται βροχή.\nΟ καιρός εκεί που είσαι (Αθήνα):\n"), anna.task(out).result)
    }

    @Test
    fun `what is looked up and what to do about it are two things, and an empty form looks nothing up`() = town {
        val anna = citizen("Anna")
        val pocket = Pocket()
        anna.hands = pocket.hands(World.web())
        // What a small model wrote when it was asked which tool tells whether there is time for the gym.
        anna.script.answer = { thought -> if (thought.asked == Asked.TOOLS) (if ("τρένο" in thought.text) "weather: [Place]" else "search: τι πουλήσω") else "Αυτό το αποφασίζεις εσύ." }
        // The price is read by the tool that knows prices, and whether to sell is asked of the model, which is told the price.
        val sell = anna.agency.start("Πόσο έχει το Bitcoin και να πουλήσω;")
        delay(5_000)
        assertEquals(listOf("crypto"), anna.task(sell).deeds.map { it.tool })
        assertEquals(
            "Bitcoin (BTC): 88.012 € τώρα. Τελευταίο 24ωρο: +1,2%, από 86.501 έως 89.100 €.\nΤιμές από το Coinbase. Αλλάζουν από λεπτό σε λεπτό.\n\nΑυτό το αποφασίζεις εσύ.",
            anna.task(sell).result,
        )
        assertTrue("88.012" in anna.script.thoughts.last().text, anna.script.thoughts.last().text)
        // And the model is told that what to do is not for it to decide.
        assertTrue("the decision is theirs" in anna.script.thoughts.last().text, anna.script.thoughts.last().text)
        // And nobody was asked which tool "should I sell" needs: a small model searched the internet for those two words.
        assertEquals(listOf(Asked.ANSWER), anna.script.thoughts.map { it.asked })
        anna.script.thoughts.clear()
        // What is asked about somebody else is looked up as ever.
        val win = anna.agency.start("Πόσο έχει το Bitcoin και θα κερδίσει ο Ολυμπιακός;")
        delay(5_000)
        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), anna.script.thoughts.map { it.asked }, anna.task(win).result)
        anna.script.thoughts.clear()

        // A day of the week holds for what is asked after it, in English as well.
        val free = anna.agency.start("Am I free on Saturday, and what should I wear?")
        delay(5_000)
        assertEquals(listOf("calendar", "outside"), anna.task(free).deeds.map { it.tool })
        assertTrue("Saturday 2 January" in anna.task(free).result.orEmpty().substringAfter("The weather"), anna.task(free).result)
        assertTrue("Today:" !in anna.task(free).result.orEmpty(), anna.task(free).result)
        anna.script.thoughts.clear()

        // What a task says it is to be answered from is read for it, and a model answers from that.
        val cook = anna.agency.start("Τι να μαγειρέψω με ό,τι έχω στη λίστα για ψώνια;")
        delay(5_000)
        assertEquals(listOf("lists"), anna.task(cook).deeds.map { it.tool })
        assertEquals(listOf(Asked.ANSWER), anna.script.thoughts.map { it.asked })
        assertTrue("καφές" in anna.script.thoughts.last().text, anna.script.thoughts.last().text)
        anna.script.thoughts.clear()

        // When to leave for the dentist: the dentist is in the calendar, which says when it begins. Nobody is asked to
        // guess the way there: a small model that was said "leave at 10:30", which is when it begins.
        val leave = anna.agency.start("Τι ώρα να φύγω για να προλάβω τον οδοντίατρο;")
        delay(5_000)
        assertEquals(listOf("calendar"), anna.task(leave).deeds.map { it.tool })
        assertEquals(
            "Στο ημερολόγιο:\n- Τρίτη 29 Δεκεμβρίου, 10:30–11:15 Οδοντίατρος (Ιατρείο Παππά, Σόλωνος 12)\n" +
                "Αρχίζει σε 1 ώρα και 15 λεπτά. Πόση ώρα θέλει ο δρόμος ως εκεί δεν είναι γνωστό εδώ: φύγε τόσο νωρίτερα.",
            anna.task(leave).result,
        )
        assertEquals(emptyList(), anna.script.thoughts.map { it.asked })
        // And so is whatever else is asked about the owner's time with the name of something that the calendar has.
        val study = anna.agency.start("Πότε να διαβάσω για τον οδοντίατρο;")
        delay(5_000)
        assertEquals("Στο ημερολόγιο:\n- Τρίτη 29 Δεκεμβρίου, 10:30–11:15 Οδοντίατρος (Ιατρείο Παππά, Σόλωνος 12)", anna.task(study).result)
        assertEquals(emptyList(), anna.script.thoughts.map { it.asked })
        // An umbrella after the weather of a town is about that town: the weather here is not read for it.
        anna.script.answer = { thought -> if (thought.asked == Asked.TOOLS) "weather: Θεσσαλονίκη" else "Πάρε ομπρέλα." }
        val umbrella = anna.agency.start("Τι καιρό κάνει στη Θεσσαλονίκη και να πάρω ομπρέλα;")
        delay(5_000)
        assertEquals(listOf("weather"), anna.task(umbrella).deeds.map { it.tool }, anna.task(umbrella).result)
        // After the weather here, whether to take an umbrella is read off the forecast as well, and no model is asked.
        anna.script.thoughts.clear()
        val here = anna.agency.start("Τι καιρό κάνει και να πάρω ομπρέλα;")
        delay(5_000)
        val weather = "Ο καιρός εκεί που είσαι (Αθήνα):"
        assertTrue(
            anna.task(here).result.orEmpty().let {
                it.startsWith("$weather\nΤώρα") && it.indexOf(weather, 1) < 0 && it.endsWith("\n\nΝαι, θα χρειαστεί: έρχεται βροχή.")
            },
            anna.task(here).result,
        )
        assertEquals(emptyList(), anna.script.thoughts.map { it.asked })
        // So is what to put on, and the weather that it is for is said once.
        val wear = anna.agency.start("Τι καιρό κάνει και τι να φορέσω;")
        delay(5_000)
        val jacket = "Μπουφάν με πουλόβερ ή φούτερ από μέσα: η μέρα έχει από 8 έως 14 °C. Πάρε και ομπρέλα: έρχεται βροχή."
        assertTrue(anna.task(wear).result.orEmpty().let { it.startsWith("$weather\nΤώρα") && it.endsWith("\n\n$jacket") && it.indexOf(weather, 1) < 0 }, anna.task(wear).result)
        assertEquals(emptyList(), anna.script.thoughts.map { it.asked })
        // What to put on for something is for a model, which reads the weather for it. That is said once as well: above what the model says, and not below it again.
        anna.script.answer = { thought -> if (thought.asked == Asked.TOOLS) Calls.NONE else "Ένα κοστούμι." }
        val dress = anna.agency.start("Τι καιρό κάνει και τι να φορέσω στον γάμο;")
        delay(5_000)
        assertTrue(anna.task(dress).result.orEmpty().let { it.startsWith("$weather\nΤώρα") && it.endsWith("\n\nΈνα κοστούμι.\n\n$jacket") && it.indexOf(weather, 1) < 0 }, anna.task(dress).result)
        // The model is asked with the mark that the task asked with.
        assertTrue("τι να φορέσω στον γάμο;" in anna.script.thoughts.last().text, anna.script.thoughts.last().text)
        // A model that has nothing to add writes the list again, under a line that promises more. Neither is kept.
        anna.script.answer = { thought -> if (thought.asked == Asked.TOOLS) Calls.NONE else "Το πιο σημαντικό είναι τα εξής:\n- 18:00–19:30 Γυμναστήριο\n* **10:30–11:15 Οδοντίατρος (Ιατρείο Παππά, Σόλωνος 12)**" }
        val care = anna.agency.start("Τι έχω σήμερα και ποιο είναι το πιο σημαντικό;")
        delay(5_000)
        assertTrue(anna.task(care).result.orEmpty().let { it.startsWith("Σήμερα, Τρίτη 29 Δεκεμβρίου:\n- 10:30–11:15 Οδοντίατρος") && it.endsWith("- 18:00–19:30 Γυμναστήριο") && "σημαντικό" !in it }, anna.task(care).result)
        // What it does add stays, without the lines that it said again.
        anna.script.answer = { thought -> if (thought.asked == Asked.TOOLS) Calls.NONE else "Ο οδοντίατρος, μην αργήσεις:\n- 10:30–11:15 Οδοντίατρος (Ιατρείο Παππά, Σόλωνος 12)\nΕίναι στο κέντρο." }
        val late = anna.agency.start("Τι έχω σήμερα και ποιο είναι το πιο σημαντικό;")
        delay(5_000)
        assertTrue(anna.task(late).result.orEmpty().endsWith("- 18:00–19:30 Γυμναστήριο\n\nΟ οδοντίατρος, μην αργήσεις:\nΕίναι στο κέντρο."), anna.task(late).result)
        // What to look out for in a day is counted by the calendar, and no model is asked.
        anna.script.thoughts.clear()
        val watch = anna.agency.start("Τι έχω σήμερα και τι να προσέξω;")
        delay(5_000)
        assertEquals(
            "Σήμερα, Τρίτη 29 Δεκεμβρίου:\n- 10:30–11:15 Οδοντίατρος (Ιατρείο Παππά, Σόλωνος 12)\n- 18:00–19:30 Γυμναστήριο\nΤίποτα δεν πέφτει πάνω σε κάτι άλλο.",
            anna.task(watch).result,
        )
        assertEquals(emptyList(), anna.script.thoughts.map { it.asked })
        anna.script.answer = { thought -> if (thought.asked == Asked.TOOLS) (if ("τρένο" in thought.text) "weather: [Place]" else "search: τι πουλήσω") else "Αυτό το αποφασίζεις εσύ." }
        anna.script.thoughts.clear()
        // And when there is time for something is said by the hours that nothing is in.
        val coffee = anna.agency.start("Έχω χρόνο για καφέ αύριο το απόγευμα;")
        delay(5_000)
        assertEquals(listOf("calendar"), anna.task(coffee).deeds.map { it.tool })
        assertEquals(emptyList(), anna.script.thoughts.map { it.asked }, anna.task(coffee).result)
        assertTrue("το απόγευμα" in anna.task(coffee).result.orEmpty(), anna.task(coffee).result)

        // Whether there is time for the gym today is said by the day, as the calendar has it.
        val gym = anna.agency.start("Θα προλάβω να πάω γυμναστήριο σήμερα;")
        delay(5_000)
        assertEquals(listOf("calendar"), anna.task(gym).deeds.map { it.tool })
        assertTrue(anna.task(gym).result.orEmpty().let { it.startsWith("Σήμερα, Τρίτη 29 Δεκεμβρίου:") && "18:00–19:30 Γυμναστήριο" in it }, anna.task(gym).result)
        assertEquals(emptyList(), anna.script.thoughts.map { it.asked })

        // "[Place]" is the form of a place and no place. The weather of nowhere is not looked up, and nothing is made of it.
        val train = anna.agency.start("Θα προλάβω το τρένο;")
        delay(5_000)
        assertEquals(emptyList(), anna.task(train).deeds)
        assertEquals("Αυτό το αποφασίζεις εσύ.", anna.task(train).result)
    }
}
