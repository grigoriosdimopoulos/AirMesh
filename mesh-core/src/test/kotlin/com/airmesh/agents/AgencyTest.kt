package com.airmesh.agents

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Agents of several phones at work on a task, with models that do exactly what they are told. */
@OptIn(ExperimentalCoroutinesApi::class)
class AgencyTest {
    private val minute = 60_000L

    private fun town(play: suspend Town.(TestScope) -> Unit) = runTest {
        Town(backgroundScope, { currentTime }).play(this)
    }

    private val Town.Citizen.finished get() = events.filterIsInstance<AgencyEvent.Finished>().map { it.task }

    /** What was done for the parts of a task as one text, each under what was asked for. */
    private fun sections(vararg parts: Pair<String, String>) = parts.joinToString("\n\n") { (asked, done) -> "## $asked\n\n$done" }

    private fun plan(who: String, part: Int) = "$who's plan, part $part"

    // One phone ---------------------------------------------------------------------------------

    @Test
    fun `without helpers the model of the phone answers`() = town {
        val anna = citizen("Anna")
        val id = anna.agency.start("What is the capital of France?")
        assertEquals(Stage.WORKING, anna.task(id).stage)
        delay(2_000)

        val task = anna.task(id)
        assertEquals(Stage.DONE, task.stage)
        assertEquals("Anna did(What is the capital of France?)", task.result)
        assertEquals(1_000, task.workMs)
        assertEquals(listOf(id), anna.finished.map { it.id })
        assertTrue(sent.isEmpty(), "nobody else hears of it")
        assertNull(anna.agency.writing.value)
    }

    @Test
    fun `without a model and without helpers there is no answer`() = town {
        val anna = citizen("Anna", brain = null)
        val id = anna.agency.start("Anything")
        delay(1_000)
        assertEquals(Stage.FAILED, anna.task(id).stage)
        assertEquals(Trouble.NO_MODEL, anna.task(id).trouble)
    }

    @Test
    fun `a model that gives up fails the task and not the phone`() = town {
        val anna = citizen("Anna")
        anna.script.broken = true
        val first = anna.agency.start("First")
        delay(2_000)
        assertEquals(Trouble.BRAIN, anna.task(first).trouble)

        anna.script.broken = false
        val second = anna.agency.start("Second")
        delay(2_000)
        assertEquals("Anna did(Second)", anna.task(second).result)
    }

    @Test
    fun `the text appears while the model writes it`() = town {
        val anna = citizen("Anna")
        val seen = ArrayList<Writing?>()
        val watch = it.backgroundScope.launch { anna.agency.writing.collect { writing -> seen += writing } }
        val id = anna.agency.start("Tell me")
        delay(3_000)
        watch.cancel()
        assertEquals(listOf(null, "", "Anna did(Tell me)", null), seen.map { it?.text })
        assertEquals(id, seen[1]?.taskId)
    }

    // The crew ----------------------------------------------------------------------------------

    @Test
    fun `an agent works for somebody only after its owner has said yes`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", ScriptedBrain("Bob", model = "Gemma 3 1B"), Habits(gift = "cooking"))

        anna.agency.invite(bob.address, "Bob")
        delay(1_000)
        assertEquals(Standing.ASKED, anna.store.members.getValue(bob.node).standing)
        assertEquals(Standing.ASKED, bob.store.leads.getValue(anna.node).standing)
        assertEquals("Anna", (bob.events.single() as AgencyEvent.Invited).lead.name)

        // A task that comes before the yes is not done.
        again(anna, bob, Parcel.Assign(UUID.randomUUID(), "Do this", "", false, listOf(anna.node), minute, 0))
        delay(1_000)
        assertTrue(bob.served.isEmpty())
        assertEquals(Refusal.STRANGER, sent<Parcel.Decline>(bob).single().reason)

        bob.agency.answer(anna.node, joins = true)
        delay(1_000)
        val member = anna.store.members.getValue(bob.node)
        assertEquals(Standing.JOINED, member.standing)
        assertEquals(Profile("Gemma 3 1B", "cooking", open = true, crew = 0), member.profile)
        assertEquals(Standing.JOINED, (anna.events.single() as AgencyEvent.Answered).member.standing)
    }

    @Test
    fun `an invitation can be declined, and asked again`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        anna.agency.invite(bob.address, "Bob")
        delay(1_000)
        bob.agency.answer(anna.node, joins = false)
        delay(1_000)
        assertEquals(Standing.DECLINED, anna.store.members.getValue(bob.node).standing)
        assertTrue(bob.store.leads.isEmpty())

        anna.agency.invite(bob.address, "Bob")
        delay(1_000)
        assertEquals(2, bob.events.filterIsInstance<AgencyEvent.Invited>().size)
        bob.agency.answer(anna.node, joins = true)
        delay(1_000)
        assertEquals(Standing.JOINED, anna.store.members.getValue(bob.node).standing)
    }

    @Test
    fun `those an agent works for hear when something about it changes`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val dora = citizen("Dora")
        anna.hire(bob)
        assertEquals(0, anna.store.members.getValue(bob.node).profile?.crew)

        bob.hire(dora)
        delay(1_000)
        assertEquals(1, anna.store.members.getValue(bob.node).profile?.crew, "Bob leads a crew of his own now")

        bob.store.habits = Habits(open = false, gift = "maps")
        bob.brain = null
        bob.agency.changed()
        delay(1_000)
        assertEquals(Profile(null, "maps", open = false, crew = 1), anna.store.members.getValue(bob.node).profile)

        bob.store.habits = Habits(sharing = false)
        bob.agency.changed()
        delay(1_000)
        assertEquals(0, anna.store.members.getValue(bob.node).profile?.crew, "what is not shared is not offered")
    }

    @Test
    fun `leaving and being sent away end it on both sides`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)

        bob.agency.leave(anna.node)
        anna.agency.dismiss(carl.node)
        delay(1_000)
        assertEquals(Standing.LEFT, anna.store.members.getValue(bob.node).standing)
        assertTrue(bob.store.leads.isEmpty())
        assertNull(anna.store.members[carl.node])
        assertTrue(carl.store.leads.isEmpty())
    }

    @Test
    fun `somebody who said yes to an invitation that was taken back is told so`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        bob.leaveTown()
        anna.agency.invite(bob.address, "Bob")
        delay(1_000)
        bob.comeBack()
        delay(1_000)
        // Both at the same moment: the yes and the taking back cross on the way.
        bob.agency.answer(anna.node, joins = true)
        anna.agency.dismiss(bob.node)
        delay(2_000)
        assertTrue(anna.store.members.isEmpty())
        assertTrue(bob.store.leads.isEmpty(), "Bob does not think that he works for Anna")
    }

    @Test
    fun `whoever has lost its notes tells those who still think they work for it`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.agency.invite(carl.address, "Carl")
        delay(1_000)
        // As after setting the account up again on a new phone.
        anna.store.members.clear()

        bob.agency.changed()
        carl.agency.answer(anna.node, joins = true)
        delay(2_000)
        assertTrue(bob.store.leads.isEmpty() && carl.store.leads.isEmpty())
        assertTrue(anna.store.members.isEmpty())
    }

    // Working together ---------------------------------------------------------------------------

    @Test
    fun `a task is split among the helpers and the phone itself, and the answers are put together`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)
        sent.clear()

        val id = anna.agency.start("Plan a trip to Athens", helpers = listOf(bob.node, carl.node))
        assertEquals(Stage.PLANNING, anna.task(id).stage)
        delay(1_100)
        assertEquals(Stage.WAITING, anna.task(id).stage)
        assertEquals(listOf("Bob", "Carl", "Anna"), anna.parts(id).map { it.helperName })
        assertEquals(listOf("Anna's plan, part 1", "Anna's plan, part 2", "Anna's plan, part 3"), anna.parts(id).map { it.text })

        delay(10_000)
        val task = anna.task(id)
        assertEquals(Stage.DONE, task.stage)
        assertEquals(
            "Anna summed up 3 parts.\n\n" + sections(
                plan("Anna", 1) to "Bob did(Anna's plan, part 1)",
                plan("Anna", 2) to "Carl did(Anna's plan, part 2)",
                plan("Anna", 3) to "Anna did(Anna's plan, part 3)",
            ),
            task.result,
        )
        assertEquals(listOf(Step.DONE, Step.DONE, Step.OWN), anna.parts(id).map { it.step })
        assertEquals(Credit("Bob", "Test 1B", 1_000), anna.parts(id)[0].credit)
        assertEquals(3_000, task.workMs, "plan, own part and summing up")
        assertEquals(listOf(Asked.PLAN, Asked.PART, Asked.SUMMARY), anna.script.thoughts.map { it.asked })

        // What the models were asked.
        val plan = anna.script.thoughts.first()
        assertEquals(3, plan.lines)
        assertTrue("Task: Plan a trip to Athens" in plan.text)
        val work = bob.script.thoughts.single()
        assertTrue("Your part: Anna's plan, part 1" in work.text, work.text)
        assertTrue("Plan a trip to Athens" in work.text, "a helper knows what its part belongs to")

        val assign = sent<Parcel.Assign>(anna).first()
        assertEquals(listOf(anna.node), assign.path)
        assertEquals(Agency.DEFAULT_WAIT_MS, assign.budgetMs)
        assertEquals(1, sent<Parcel.Result>(bob).size)
        assertTrue(sent<Parcel.Cancel>(anna).isEmpty())
        assertEquals(listOf(Stage.DONE), bob.served.map { it.stage })
        assertEquals(1, anna.finished.size)
    }

    @Test
    fun `the phone can leave all the work to its helpers`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)
        val id = anna.agency.start("Plan a trip", helpers = listOf(bob.node, carl.node), withMe = false)
        delay(10_000)
        assertEquals(
            "Anna summed up 2 parts.\n\n" + sections(plan("Anna", 1) to "Bob did(Anna's plan, part 1)", plan("Anna", 2) to "Carl did(Anna's plan, part 2)"),
            anna.task(id).result,
        )
        assertEquals(2, anna.script.thoughts.first().lines)
    }

    @Test
    fun `in a council everybody answers the whole task`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)
        val id = anna.agency.start("Is a tomato a fruit?", council = true, helpers = listOf(bob.node, carl.node))
        delay(10_000)
        assertEquals(
            "Anna chose(Bob did(Is a tomato a fruit?) | Carl did(Is a tomato a fruit?) | Anna did(Is a tomato a fruit?))",
            anna.task(id).result,
        )
        assertEquals(listOf(Asked.PART, Asked.VERDICT), anna.script.thoughts.map { it.asked }, "nothing to split")
        assertTrue(sent<Parcel.Assign>(anna).all { it.council && it.context.isEmpty() })
    }

    @Test
    fun `a single helper without the phone itself gets the task as it is, and its answer is the answer`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        anna.hire(bob)
        val id = anna.agency.start("Translate this", helpers = listOf(bob.node), withMe = false)
        assertEquals(Stage.WAITING, anna.task(id).stage)
        delay(5_000)
        assertEquals("Bob did(Translate this)", anna.task(id).result)
        assertTrue(anna.script.thoughts.isEmpty(), "the model of Anna had nothing to do")
    }

    @Test
    fun `a phone without a model lets its helpers do all of it and shows what each of them said`() = town {
        val anna = citizen("Anna", brain = null)
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)
        val id = anna.agency.start("Explain tides", helpers = listOf(bob.node, carl.node))
        delay(5_000)
        assertEquals(Stage.DONE, anna.task(id).stage)
        assertEquals("— Bob —\nBob did(Explain tides)\n\n— Carl —\nCarl did(Explain tides)", anna.task(id).result)
    }

    @Test
    fun `those who were not asked to help do not hear of the task`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)
        val stranger = citizen("Zoe")
        val id = anna.agency.start("Secret", helpers = listOf(bob.node, stranger.node), withMe = false)
        delay(5_000)
        assertEquals("Bob did(Secret)", anna.task(id).result)
        assertTrue(carl.served.isEmpty() && stranger.served.isEmpty())
    }

    // Helpers of helpers --------------------------------------------------------------------------

    @Test
    fun `a helper with helpers of its own splits its part once more`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val dora = citizen("Dora")
        val eve = citizen("Eve")
        bob.hire(dora)
        bob.hire(eve)
        anna.hire(bob)
        assertEquals(2, anna.store.members.getValue(bob.node).profile?.crew)

        val id = anna.agency.start("Write a guide", helpers = listOf(bob.node))
        delay(3_000)
        assertEquals(2, anna.parts(id)[0].shared, "Anna sees that Bob shares his part with two")
        assertEquals(Step.ACCEPTED, anna.parts(id)[0].step)
        delay(20_000)

        // Bob has nothing to say about what he passes on: every part stands under what was asked for.
        val fromBob = sections(
            plan("Bob", 1) to "Dora did(Bob's plan, part 1)",
            plan("Bob", 2) to "Eve did(Bob's plan, part 2)",
            plan("Bob", 3) to "Bob did(Bob's plan, part 3)",
        )
        assertEquals(fromBob, anna.parts(id)[0].result)
        assertEquals(listOf(Asked.PLAN, Asked.PART), bob.script.thoughts.map { it.asked })
        // With Anna it goes one step down, under the part that Bob was given.
        assertEquals(
            "Anna summed up 2 parts.\n\n" + sections(plan("Anna", 1) to fromBob.replace("## ", "### "), plan("Anna", 2) to "Anna did(Anna's plan, part 2)"),
            anna.task(id).result,
        )
        assertEquals(
            Credit("Bob", "Test 1B", 2_000, listOf(Credit("Dora", "Test 1B", 1_000), Credit("Eve", "Test 1B", 1_000))),
            anna.parts(id)[0].credit,
        )

        // Dora knows who the task came through, and that she has less time than Bob.
        val toDora = sent<Parcel.Assign>(bob).first()
        assertEquals(listOf(anna.node, bob.node), toDora.path)
        assertEquals(Agency.DEFAULT_WAIT_MS * 3 / 5, toDora.budgetMs)
        assertEquals("Anna's plan, part 1", toDora.context, "what her part belongs to is the part of Bob")
        assertEquals(Parcel.MAX_DEPTH - 2, toDora.hops)
    }

    @Test
    fun `a task is not passed on when whoever started it does not want that`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val dora = citizen("Dora")
        bob.hire(dora)
        anna.hire(bob)
        val id = anna.agency.start("Private matter", helpers = listOf(bob.node), withMe = false, mayShare = false)
        delay(5_000)
        assertEquals("Bob did(Private matter)", anna.task(id).result)
        assertTrue(dora.served.isEmpty())
    }

    @Test
    fun `an agent whose owner does not share keeps the tasks to itself`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", habits = Habits(sharing = false))
        val dora = citizen("Dora")
        bob.hire(dora)
        anna.hire(bob)
        val id = anna.agency.start("Something", helpers = listOf(bob.node), withMe = false)
        delay(5_000)
        assertEquals("Bob did(Something)", anna.task(id).result)
        assertTrue(dora.served.isEmpty())
    }

    @Test
    fun `a task never comes back to somebody who passed it on`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        // Everybody works for everybody.
        for (lead in listOf(anna, bob, carl)) for (helper in listOf(anna, bob, carl)) if (lead != helper) lead.hire(helper)
        sent.clear()

        val id = anna.agency.start("Round and round", helpers = listOf(bob.node), withMe = false)
        delay(30_000)
        assertEquals(Stage.DONE, anna.task(id).stage)
        assertTrue(sent<Parcel.Assign>(bob).all { it.path == listOf(anna.node, bob.node) })
        // Carl has nobody left to pass it on to: Anna and Bob both had it before him.
        assertTrue(sent<Parcel.Assign>(carl).isEmpty())
        assertTrue(anna.served.isEmpty())
        assertEquals(sections(plan("Bob", 1) to "Carl did(Bob's plan, part 1)", plan("Bob", 2) to "Bob did(Bob's plan, part 2)"), anna.task(id).result)

        // And if somebody sends it back all the same, it is refused.
        again(carl, anna, Parcel.Assign(UUID.randomUUID(), "Again", "", false, listOf(anna.node, bob.node, carl.node), 0, 2))
        delay(1_000)
        assertEquals(Refusal.LOOP, sent<Parcel.Decline>(anna).single().reason)
    }

    @Test
    fun `a task is passed on only so many times`() = town {
        val chain = List(7) { citizen("P$it") }
        chain.zipWithNext().forEach { (lead, helper) -> lead.hire(helper) }
        val id = chain[0].agency.start("Deep", helpers = listOf(chain[1].node), withMe = false)
        delay(5 * minute)
        assertEquals(Stage.DONE, chain[0].task(id).stage)
        assertEquals(listOf(1, 1, 1, 1, 0, 0), chain.drop(1).map { it.served.size }, "the fifth has to do it and not the sixth")
        assertEquals(Parcel.MAX_DEPTH, sent<Parcel.Assign>(chain[3]).single().path.size)
        assertEquals(0, sent<Parcel.Assign>(chain[3]).single().hops)
    }

    @Test
    fun `only helpers that are around get a part of what somebody waits for`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val dora = citizen("Dora")
        val eve = citizen("Eve")
        bob.hire(dora)
        bob.hire(eve)
        anna.hire(bob)
        eve.leaveTown()
        val id = anna.agency.start("Quick", helpers = listOf(bob.node), withMe = false)
        delay(20_000)
        assertEquals(sections(plan("Bob", 1) to "Dora did(Bob's plan, part 1)", plan("Bob", 2) to "Bob did(Bob's plan, part 2)"), anna.task(id).result)
        assertTrue(eve.served.isEmpty())
    }

    // When things go wrong -----------------------------------------------------------------------

    @Test
    fun `what a helper will not do, the phone does itself`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", brain = null)
        val carl = citizen("Carl", habits = Habits(open = false))
        val dan = citizen("Dan")
        anna.hire(bob)
        anna.hire(carl)
        anna.hire(dan)
        val id = anna.agency.start("Three things", helpers = listOf(bob.node, carl.node, dan.node), withMe = false)
        delay(20_000)
        assertEquals(
            "Anna summed up 3 parts.\n\n" + sections(
                plan("Anna", 1) to "Anna did(Anna's plan, part 1)",
                plan("Anna", 2) to "Anna did(Anna's plan, part 2)",
                plan("Anna", 3) to "Dan did(Anna's plan, part 3)",
            ),
            anna.task(id).result,
        )
        assertEquals(listOf(Refusal.NO_MODEL, Refusal.PAUSED, null), anna.parts(id).map { it.refusal })
        assertEquals(listOf(Step.OWN, Step.OWN, Step.DONE), anna.parts(id).map { it.step })
        assertTrue(sent<Parcel.Cancel>(anna).isEmpty(), "those who said no are not told to stop")
    }

    @Test
    fun `a helper that does not answer in time is not waited for`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)
        carl.leaveTown()

        val id = anna.agency.start("Two things", helpers = listOf(bob.node, carl.node), withMe = false, waitMs = 2 * minute)
        delay(minute)
        assertEquals(Stage.WAITING, anna.task(id).stage)
        assertEquals(listOf(Step.DONE, Step.WAITING), anna.parts(id).map { it.step })

        delay(minute + 20_000)
        assertEquals(
            "Anna summed up 2 parts.\n\n" + sections(plan("Anna", 1) to "Bob did(Anna's plan, part 1)", plan("Anna", 2) to "Anna did(Anna's plan, part 2)"),
            anna.task(id).result,
        )
        assertEquals(listOf(anna.parts(id)[1].id), sent<Parcel.Cancel>(anna).map { it.id })

        // Carl comes back, finds the task and the word that it is not needed any more.
        carl.comeBack()
        delay(10_000)
        assertTrue(carl.served.all { it.stage == Stage.CANCELLED }, carl.served.toString())
        assertTrue(sent<Parcel.Result>(carl).isEmpty())
        assertEquals(1, anna.finished.size)
    }

    @Test
    fun `a helper that is late but faster than the phone itself still counts`() = town {
        val anna = citizen("Anna", ScriptedBrain("Anna", thinkMs = 40_000))
        val bob = citizen("Bob", ScriptedBrain("Bob", thinkMs = 90_000))
        anna.hire(bob)
        val id = anna.agency.start("Slow thing", helpers = listOf(bob.node), withMe = false, waitMs = minute)
        delay(minute + 20_000)
        assertEquals(Step.OWN, anna.parts(id).single().step)
        assertEquals(1, anna.script.started)

        delay(20_000)
        assertEquals("Bob did(Slow thing)", anna.task(id).result)
        assertEquals(0, anna.script.finished, "the model of Anna was stopped")
        delay(minute)
        assertEquals(1, anna.script.started, "and has nothing else to do")
        assertEquals(0, anna.script.finished)
    }

    @Test
    fun `the user can stop waiting`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl", ScriptedBrain("Carl", thinkMs = 10 * minute))
        anna.hire(bob)
        anna.hire(carl)
        val id = anna.agency.start("Two things", helpers = listOf(bob.node, carl.node), withMe = false, waitMs = 0)
        delay(5 * minute)
        assertEquals(Stage.WAITING, anna.task(id).stage, "no limit, so Anna waits")
        assertNull(anna.task(id).waitUntil)

        anna.agency.hurry(id)
        delay(10_000)
        assertEquals(
            "Anna summed up 2 parts.\n\n" + sections(plan("Anna", 1) to "Bob did(Anna's plan, part 1)", plan("Anna", 2) to "Anna did(Anna's plan, part 2)"),
            anna.task(id).result,
        )
        delay(minute)
        assertEquals(Stage.CANCELLED, carl.served.single().stage)
        assertEquals(0, carl.script.finished)
    }

    @Test
    fun `a helper that leaves in the middle is replaced at once`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", ScriptedBrain("Bob", thinkMs = 5 * minute))
        anna.hire(bob)
        val id = anna.agency.start("Thing", helpers = listOf(bob.node), withMe = false)
        delay(30_000)
        bob.agency.leave(anna.node)
        delay(10_000)
        assertEquals("Anna did(Thing)", anna.task(id).result)
        assertEquals(Stage.CANCELLED, bob.served.single().stage)
        delay(10 * minute)
        assertEquals(0, bob.script.finished)
        assertTrue(sent<Parcel.Result>(bob).isEmpty())
    }

    @Test
    fun `cancelling a task stops everybody who works on it`() = town {
        val slow = { name: String -> ScriptedBrain(name, thinkMs = 5 * minute) }
        val anna = citizen("Anna")
        val bob = citizen("Bob", ScriptedBrain("Bob"))
        val dora = citizen("Dora", slow("Dora"))
        val carl = citizen("Carl", slow("Carl"))
        bob.hire(dora)
        anna.hire(bob)
        anna.hire(carl)

        val id = anna.agency.start("Big thing", helpers = listOf(bob.node, carl.node), withMe = false)
        delay(30_000)
        assertEquals(1, dora.script.started)
        anna.agency.cancel(id)
        delay(10_000)

        assertEquals(Stage.CANCELLED, anna.task(id).stage)
        assertEquals(listOf(Stage.CANCELLED), bob.served.map { it.stage })
        assertEquals(listOf(Stage.CANCELLED), carl.served.map { it.stage })
        assertEquals(listOf(Stage.CANCELLED), dora.served.map { it.stage })
        delay(20 * minute)
        assertEquals(0, dora.script.finished + carl.script.finished)
        assertTrue(sent<Parcel.Result>(bob).isEmpty() && sent<Parcel.Result>(dora).isEmpty())
        assertTrue(anna.finished.isEmpty())
        assertNull(dora.agency.writing.value)
    }

    @Test
    fun `a plan that is none makes it a council`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        anna.hire(bob)
        anna.script.answer = { thought -> "I would rather not split anything.".takeIf { thought.lines > 0 } }
        val id = anna.agency.start("Hard to split", helpers = listOf(bob.node))
        delay(10_000)
        assertEquals("Anna chose(Bob did(Hard to split) | Anna did(Hard to split))", anna.task(id).result)
        assertTrue(anna.task(id).council)
    }

    @Test
    fun `a plan with fewer parts than helpers leaves the others out`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)
        anna.script.answer = { thought -> "1. the first half of it\n2. the second half of it".takeIf { thought.lines > 0 } }
        val id = anna.agency.start("Two halves", helpers = listOf(bob.node, carl.node))
        delay(10_000)
        assertEquals(
            "Anna summed up 2 parts.\n\n" + sections("the first half of it" to "Bob did(the first half of it)", "the second half of it" to "Carl did(the second half of it)"),
            anna.task(id).result,
        )
        assertEquals(Step.DROPPED, anna.parts(id)[2].step)
    }

    @Test
    fun `when the model cannot put the answers together they are shown one after the other`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)
        val id = anna.agency.start("Thing", council = true, helpers = listOf(bob.node, carl.node), withMe = false)
        delay(2_000)
        anna.script.broken = true
        delay(10_000)
        assertEquals("— Bob —\nBob did(Thing)\n\n— Carl —\nCarl did(Thing)", anna.task(id).result)
    }

    @Test
    fun `when the model has nothing to say about the parts they stand for themselves`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)
        val id = anna.agency.start("Thing", helpers = listOf(bob.node, carl.node), withMe = false)
        delay(2_000)
        anna.script.broken = true
        delay(10_000)
        assertEquals(sections(plan("Anna", 1) to "Bob did(Anna's plan, part 1)", plan("Anna", 2) to "Carl did(Anna's plan, part 2)"), anna.task(id).result)
    }

    @Test
    fun `the user does not have to wait for the last words of the model`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)
        val id = anna.agency.start("Thing", helpers = listOf(bob.node, carl.node), withMe = false)
        delay(2_000)
        anna.script.thinkMs = 10 * minute
        delay(1_000)
        assertEquals(Stage.MERGING, anna.task(id).stage)
        anna.agency.hurry(id)
        assertEquals(sections(plan("Anna", 1) to "Bob did(Anna's plan, part 1)", plan("Anna", 2) to "Carl did(Anna's plan, part 2)"), anna.task(id).result)
        delay(20 * minute)
        assertEquals(Stage.DONE, anna.task(id).stage)
        assertEquals(1, anna.finished.size)
        assertEquals(1, anna.script.finished, "only the plan, the rest was stopped")
    }

    @Test
    fun `what a model says around its answer is left out`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        anna.hire(bob)
        bob.script.answer = { "Okay, here is my part:\n\nThe real content.\n\nWould you like me to go on?" }
        anna.script.answer = { thought -> "Sure! Here it is:\n\nMy own content.".takeIf { thought.asked == Asked.PART } }
        val id = anna.agency.start("Thing", council = true, helpers = listOf(bob.node))
        delay(10_000)
        assertEquals("Anna chose(The real content. | My own content.)", anna.task(id).result)
    }

    @Test
    fun `what a helper passes on from helpers of its own fits into a parcel`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        val dora = citizen("Dora")
        val eve = citizen("Eve")
        bob.hire(dora)
        bob.hire(eve)
        anna.hire(bob)
        val long = "A sentence about the sea that goes on for a while. ".repeat(60)
        for (writer in listOf(bob, dora, eve)) writer.script.answer = { thought -> long.takeIf { thought.asked == Asked.PART } }
        val id = anna.agency.start("Thing", helpers = listOf(bob.node), withMe = false)
        delay(20_000)

        val result = anna.task(id).result!!
        assertTrue(result.length in 3_000..Parcel.MAX_TEXT, "${result.length}")
        assertEquals(3, Regex("^## Bob's plan, part \\d$", RegexOption.MULTILINE).findAll(result).count(), "something of every part is there")
        assertTrue(result.endsWith("for a while."), "and it ends where a sentence does")
        assertEquals(sent<Parcel.Result>(bob).single().text, result, "nothing was cut on the way")
    }

    @Test
    fun `a helper whose model gives up says so, and the part is done by whoever asked`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        bob.script.broken = true
        anna.hire(bob)
        val id = anna.agency.start("Thing", helpers = listOf(bob.node), withMe = false)
        delay(10_000)
        assertEquals("Anna did(Thing)", anna.task(id).result)
        assertEquals(Refusal.FAILED, anna.parts(id).single().refusal)
        assertEquals(Trouble.BRAIN, bob.served.single().trouble)
    }

    @Test
    fun `when nobody at all can do it the task fails`() = town {
        val anna = citizen("Anna", brain = null)
        val bob = citizen("Bob", brain = null)
        anna.hire(bob)
        val id = anna.agency.start("Thing", helpers = listOf(bob.node))
        delay(10_000)
        assertEquals(Stage.FAILED, anna.task(id).stage)
        assertEquals(Trouble.NO_MODEL, anna.task(id).trouble)
        assertEquals(1, anna.finished.size)
    }

    @Test
    fun `a helper without a model but with helpers of its own passes the task on`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", brain = null)
        val dora = citizen("Dora")
        val eve = citizen("Eve")
        bob.hire(dora)
        bob.hire(eve)
        anna.hire(bob)
        val id = anna.agency.start("Thing", helpers = listOf(bob.node), withMe = false)
        delay(10_000)
        assertEquals("— Dora —\nDora did(Thing)\n\n— Eve —\nEve did(Thing)", anna.task(id).result)
        assertEquals(Credit("Bob", null, 0, listOf(Credit("Dora", "Test 1B", 1_000), Credit("Eve", "Test 1B", 1_000))), anna.parts(id).single().credit)
    }

    // The mesh ------------------------------------------------------------------------------------

    @Test
    fun `the phone shows how far a part has got on its way`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", ScriptedBrain("Bob", thinkMs = 10_000))
        anna.hire(bob)
        bob.leaveTown()
        val id = anna.agency.start("Thing", helpers = listOf(bob.node), withMe = false)
        delay(1_000)
        assertEquals(Step.WAITING, anna.parts(id).single().step)
        bob.comeBack()
        delay(150)
        assertEquals(Step.TRAVELLING, anna.parts(id).single().step)
        delay(100)
        assertEquals(Step.ARRIVED, anna.parts(id).single().step)
        delay(1_000)
        assertEquals(Step.ACCEPTED, anna.parts(id).single().step)
        delay(15_000)
        assertEquals(Step.DONE, anna.parts(id).single().step)
    }

    @Test
    fun `a parcel that comes twice changes nothing`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        anna.hire(bob)
        val id = anna.agency.start("Thing", helpers = listOf(bob.node), withMe = false)
        delay(10_000)
        val assign = sent<Parcel.Assign>(anna).single()
        val result = sent<Parcel.Result>(bob).single()
        val before = sent.size

        again(anna, bob, assign)
        again(bob, anna, result)
        again(bob, anna, Parcel.Decline(assign.id, Refusal.FAILED))
        again(anna, bob, Parcel.Cancel(assign.id))
        again(anna, bob, Parcel.Invite)
        delay(10_000)

        assertEquals(1, bob.served.size)
        assertEquals(Stage.DONE, bob.served.single().stage)
        assertEquals(1, bob.script.started)
        assertEquals("Bob did(Thing)", anna.task(id).result)
        assertEquals(1, anna.finished.size)
        // Only the invitation is answered again, for whoever may have lost the yes.
        assertEquals(listOf<Parcel>(Parcel.Answer(true, Profile("Test 1B", "", true, 0))), sent.drop(before).map { it.second })
    }

    @Test
    fun `nobody can answer for somebody else or stop what they did not start`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", ScriptedBrain("Bob", thinkMs = 20_000))
        val carl = citizen("Carl")
        anna.hire(bob)
        anna.hire(carl)
        val id = anna.agency.start("Thing", helpers = listOf(bob.node), withMe = false)
        delay(5_000)
        val part = anna.parts(id).single()

        again(carl, anna, Parcel.Result(part.id, "Carl says so", Credit("Carl", null, 0)))
        again(carl, anna, Parcel.Decline(part.id, Refusal.FAILED))
        again(carl, bob, Parcel.Cancel(part.id))
        delay(1_000)
        assertEquals(Step.ACCEPTED, anna.parts(id).single().step)
        assertEquals(Stage.WORKING, bob.served.single().stage)

        delay(30_000)
        assertEquals("Bob did(Thing)", anna.task(id).result)
    }

    @Test
    fun `word that a task is not needed can come before the task`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        anna.hire(bob)
        val id = UUID.randomUUID()
        again(anna, bob, Parcel.Cancel(id))
        again(anna, bob, Parcel.Assign(id, "Thing", "", false, listOf(anna.node), minute, 0))
        delay(10_000)
        assertEquals(0, bob.script.started)
        assertTrue(sent<Parcel.Result>(bob).isEmpty() && sent<Parcel.Accept>(bob).isEmpty())
    }

    @Test
    fun `an agent takes only so many tasks at a time`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", ScriptedBrain("Bob", thinkMs = minute))
        anna.hire(bob)
        repeat(Agency.MAX_SERVING + 2) {
            again(anna, bob, Parcel.Assign(UUID.randomUUID(), "Thing $it", "", false, listOf(anna.node), 0, 0))
        }
        delay(1_000)
        assertEquals(Agency.MAX_SERVING, bob.served.size)
        assertEquals(listOf(Refusal.BUSY, Refusal.BUSY), sent<Parcel.Decline>(bob).map { it.reason })
    }

    @Test
    fun `what nobody waits for any more is not started`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", ScriptedBrain("Bob", thinkMs = 4 * minute))
        anna.hire(bob)
        val ids = List(3) { UUID.randomUUID() }
        ids.forEach { again(anna, bob, Parcel.Assign(it, "Thing", "", false, listOf(anna.node), minute, 0)) }
        delay(20 * minute)
        // The first was begun in time and is finished. The second would have been started far too late.
        assertEquals(listOf(Stage.DONE, Stage.FAILED, Stage.FAILED), ids.map { bob.task(it).stage })
        assertEquals(Trouble.TOO_LATE, bob.task(ids[1]).trouble)
        assertEquals(1, bob.script.started)
    }

    @Test
    fun `the tasks of the owner come before those of others`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", ScriptedBrain("Bob", thinkMs = 10_000))
        anna.hire(bob)
        repeat(3) { again(anna, bob, Parcel.Assign(UUID.randomUUID(), "For Anna $it", "", false, listOf(anna.node), 0, 0)) }
        delay(1_000)
        val own = bob.agency.start("For myself")
        delay(20_000)
        assertEquals(Stage.DONE, bob.task(own).stage, "right after the one that was already running")
        assertEquals(2, bob.script.finished)
    }

    // Restarts ------------------------------------------------------------------------------------

    @Test
    fun `everything goes on after the app was closed in the middle`() = town {
        val anna = citizen("Anna", ScriptedBrain("Anna", thinkMs = 10_000))
        val bob = citizen("Bob", ScriptedBrain("Bob", thinkMs = 10_000))
        val carl = citizen("Carl", ScriptedBrain("Carl", thinkMs = 10_000))
        anna.hire(bob)
        anna.hire(carl)
        val id = anna.agency.start("Plan a trip", helpers = listOf(bob.node, carl.node))

        delay(5_000)
        anna.restart() // while it splits the task
        delay(17_000)
        assertEquals(Stage.WAITING, anna.task(id).stage)
        bob.restart() // while Bob works on his part
        anna.restart() // while Anna works on hers
        delay(15_000)
        assertEquals(Stage.MERGING, anna.task(id).stage)
        anna.restart() // while it puts the answers together
        delay(30_000)

        assertEquals(
            "Anna summed up 3 parts.\n\n" + sections(
                plan("Anna", 1) to "Bob did(Anna's plan, part 1)",
                plan("Anna", 2) to "Carl did(Anna's plan, part 2)",
                plan("Anna", 3) to "Anna did(Anna's plan, part 3)",
            ),
            anna.task(id).result,
        )
        assertEquals(1, sent<Parcel.Result>(bob).size)
        assertEquals(2, sent<Parcel.Assign>(anna).size, "the parts were handed out once")
        assertEquals(1, anna.finished.size)
    }

    @Test
    fun `a task can be stopped right after the app was opened again`() = town {
        val anna = citizen("Anna", ScriptedBrain("Anna", thinkMs = minute))
        val id = anna.agency.start("Long thing")
        delay(5_000)
        anna.restart()
        delay(1_000)
        anna.agency.cancel(id)
        delay(5 * minute)
        assertEquals(Stage.CANCELLED, anna.task(id).stage)
        assertEquals(2, anna.script.started)
        assertEquals(0, anna.script.finished, "the model was stopped")
    }

    @Test
    fun `the model is never asked two things at once, also when it is slow to stop`() = town {
        val anna = citizen("Anna", ScriptedBrain("Anna", thinkMs = minute).apply { stopMs = 3_000 })
        val id = anna.agency.start("Long thing")
        delay(5_000)
        anna.restart()
        delay(1_000)
        assertEquals(1, anna.script.started, "the first has not stopped yet")
        delay(3_000)
        assertEquals(2, anna.script.started)

        anna.agency.cancel(id)
        val next = anna.agency.start("Next thing")
        delay(2_000)
        assertEquals(2, anna.script.started, "still stopping")
        delay(5 * minute)
        assertEquals(Stage.CANCELLED, anna.task(id).stage)
        assertEquals("Anna did(Next thing)", anna.task(next).result)
        assertEquals(1, anna.script.finished)
        assertEquals(0, anna.script.overlaps)
    }

    @Test
    fun `tasks done for others are forgotten after some days, and those of the owner are kept`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob")
        anna.hire(bob)
        val id = anna.agency.start("Thing", helpers = listOf(bob.node), withMe = false)
        val own = bob.agency.start("Mine")
        delay(minute)
        assertEquals(1, bob.served.size)
        delay(4 * 24 * 60 * minute)
        assertTrue(bob.served.isEmpty())
        assertEquals(Stage.DONE, bob.task(own).stage)
        assertEquals(Stage.DONE, anna.task(id).stage)
    }

    @Test
    fun `a deleted task is gone, and stopped when it was not over`() = town {
        val anna = citizen("Anna")
        val bob = citizen("Bob", ScriptedBrain("Bob", thinkMs = 5 * minute))
        anna.hire(bob)
        val id = anna.agency.start("Thing", helpers = listOf(bob.node), withMe = false)
        delay(10_000)
        anna.agency.delete(id)
        delay(10_000)
        assertFalse(id in anna.store.tasks)
        assertTrue(anna.store.parts.isEmpty())
        assertEquals(Stage.CANCELLED, bob.served.single().stage)
    }
}
