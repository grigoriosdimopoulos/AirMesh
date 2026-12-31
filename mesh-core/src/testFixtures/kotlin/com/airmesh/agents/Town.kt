package com.airmesh.agents

import com.airmesh.mesh.Address
import com.airmesh.mesh.Identity
import com.airmesh.mesh.NodeId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneOffset
import java.util.UUID

/**
 * A model that does exactly what it is told and signs it with [tag], after having thought for [thinkMs].
 * A test can make it say something else with [answer] or let it fail with [broken].
 */
class ScriptedBrain(
    val tag: String = "",
    override val model: String = "Test 1B",
    var thinkMs: Long = 1_000,
) : Brain {
    val thoughts = ArrayList<Thought>()
    var broken = false

    /** Null for what the model would say by itself. */
    var answer: (Thought) -> String? = { null }

    /** How long it goes on after it was told to stop, as a real model does until its next word. */
    var stopMs = 0L

    /** How many answers it has started on and how many it got to the end of. */
    var started = 0
    var finished = 0

    /** How often it was asked something while it was still busy, which a real model does not survive. */
    var overlaps = 0
    private var busy = false

    /** Something it waits for before it answers, for whoever wants to decide when that is. */
    @Volatile var gate: Job? = null

    override suspend fun think(thought: Thought, onText: (String) -> Unit): String {
        thoughts += thought
        started++
        if (busy) overlaps++
        busy = true
        try {
            delay(thinkMs)
            gate?.join()
        } catch (e: CancellationException) {
            withContext(NonCancellable) { delay(stopMs) }
            throw e
        } finally {
            busy = false
        }
        if (broken) throw BrainException("broken")
        finished++
        return (answer(thought) ?: sensible(thought)).also(onText)
    }

    private fun sensible(thought: Thought): String = when (thought.asked) {
        Asked.PLAN -> (1..thought.lines).joinToString("\n") { "$it. $tag's plan, part $it" }
        Asked.VERDICT -> "$tag chose(" + thought.question.filter { it.mayShrink }.joinToString(" | ") { it.text } + ")"
        Asked.SUMMARY -> "$tag summed up ${thought.question.count { it.mayShrink }} parts."
        Asked.ANSWER, Asked.PART -> "$tag did(${thought.about})"
        // A model that is not told otherwise needs nothing but itself.
        Asked.TOOLS -> Calls.NONE
    }
}

/**
 * A tool that does what a test tells it to and notes what it was asked for. Without [answer] it says
 * what it was given, signed with its name.
 */
class ScriptedTool(
    override val name: String,
    override val online: Boolean = false,
    override val leads: Boolean = false,
    override val fetches: Boolean = false,
    var takesMs: Long = 100,
    override val narrow: Boolean = false,
    override val personal: Boolean = false,
    override val answers: Boolean = false,
    override val quoted: Boolean = false,
    override val searches: Boolean = false,
    override val live: Boolean = false,
) : Tool {
    override val about: String = "does what a test needs."
    override val shown: List<Pair<String, String>> = listOf("What does $name say to something?" to "something", "Τι λέει το $name για κάτι;" to "κάτι")

    /** Whether the owner of the phone lets the agent use it. */
    var allowed = true

    /** The tasks that it could help with. */
    var suited: (String) -> Boolean = { true }

    /** What it was asked for, in that order. */
    val uses = ArrayList<String>()
    var answer: (String) -> String = { "$name found($it)" }

    override fun ready(): Boolean = allowed

    override fun suits(task: String): Boolean = suited(task)

    /** The tasks, and the things in a task, that are for it beyond doubt. */
    var certain: (String) -> Boolean = { false }

    override suspend fun sure(words: String): Boolean = suited(words) && certain(words)

    /** The tasks that take what it reads beyond doubt, and ask for more than that. */
    var feeding: (String) -> Boolean = { false }

    override suspend fun feeds(words: String): Boolean = suited(words) && feeding(words)

    /** A tool that is sure of something is given that, as it was written. */
    override fun asked(input: String, task: String): String = if (narrow && (certain(task) || feeding(task))) task else input

    /** Whether an answer says what it found. */
    var said: (answer: String, found: String) -> Boolean = { _, _ -> true }

    override fun says(answer: String, found: String, task: String): Boolean = said(answer, found)

    /** What is left of an answer without what it says against what it found. */
    var holding: (answer: String, found: String) -> String = { answer, _ -> answer }

    override fun held(answer: String, found: String, task: String): String = holding(answer, found)

    /** Whether what it found stands as it is: a tool that does things says what it did. */
    var standing: (String) -> Boolean = { false }

    override fun stands(found: String): Boolean = standing(found)

    override suspend fun use(input: String): String {
        uses += input
        delay(takesMs)
        return answer(input)
    }
}

/**
 * People with phones whose agents work for each other. Parcels take [latencyMs] and only reach those who
 * are around, the others get them when they are back.
 */
class Town(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val latencyMs: Long = 200,
    /** Where its people live, for the day and the hour that their agents are told. */
    private val zone: java.time.ZoneId = ZoneOffset.UTC,
) {
    private val citizens = LinkedHashMap<NodeId, Citizen>()
    private val away = HashSet<NodeId>()
    private val waiting = ArrayList<Letter>()
    private val delivered = HashSet<UUID>()

    private class Letter(val id: UUID, val from: Citizen, val to: NodeId, val text: String)

    /** Everything that was sent, with the name of who sent it. */
    val sent = ArrayList<Pair<String, Parcel>>()

    inline fun <reified T : Parcel> sent(by: Citizen): List<T> = sent.filter { it.first == by.name }.map { it.second }.filterIsInstance<T>()

    inner class Citizen(val name: String, var brain: Brain?, habits: Habits) {
        private val identity = Identity.generate()
        val address: Address = identity.address
        val node: NodeId = identity.node
        val store = MemoryAgentStore(habits)
        val events = ArrayList<AgencyEvent>()
        val script: ScriptedBrain get() = brain as ScriptedBrain

        private val post = Post { id, to, parcel ->
            sent += name to parcel
            // Through the same words that a real message would carry.
            waiting += Letter(id, this, to.node, parcel.write("For newer phones."))
            carry()
        }
        /** What the agent of this one can do besides thinking. */
        var hands: List<Tool> = emptyList()

        val agency = Agency(
            node, { name }, store, post, { brain }, { citizens.keys - away - node }, now, tickMs = 1_000,
            hands = { hands }, zone = { zone },
        )

        private var running: Job = start()

        private fun start(): Job = scope.launch {
            launch { agency.events.collect { events += it } }
            agency.run()
        }

        /** As if the app had been closed and opened again. */
        fun restart() {
            running.cancel()
            running = start()
        }

        fun task(id: UUID): Task = store.tasks.getValue(id)
        fun parts(id: UUID): List<Part> = store.parts.values.filter { it.taskId == id }.sortedBy { it.index }

        /** What others gave this one to do. */
        val served: List<Task> get() = store.tasks.values.filter { it.from != null }

        /**
         * Lets the agent of [other] work for this one, with both having said yes.
         *
         * In real time and on a busy computer a parcel takes longer than it should. Nobody can say yes
         * to what they have not been asked yet, so both sides wait for what the other has sent.
         */
        suspend fun hire(other: Citizen) {
            agency.invite(other.address, other.name)
            delay(latencyMs * 2)
            until("${other.name} was never asked by $name") { other.store.lead(node)?.standing == Standing.ASKED }
            other.agency.answer(node, joins = true)
            delay(latencyMs * 2)
            until("${other.name} never said yes to $name") { store.member(other.node)?.standing == Standing.JOINED }
        }

        private suspend fun until(otherwise: String, there: suspend () -> Boolean) {
            repeat(PATIENCE) {
                if (there()) return
                delay(latencyMs)
            }
            error(otherwise)
        }

        fun leaveTown() {
            away += node
        }

        fun comeBack() {
            away -= node
            carry()
        }
    }

    fun citizen(name: String, brain: Brain? = ScriptedBrain(name), habits: Habits = Habits()): Citizen =
        Citizen(name, brain, habits).also { citizens[it.node] = it }

    /** Brings a parcel a second time, as the mesh does when a phone went off at the wrong moment. */
    suspend fun again(from: Citizen, to: Citizen, parcel: Parcel) = to.agency.receive(from.address, from.name, parcel)

    private companion object {
        /** How often somebody looks whether something has arrived before they give up. */
        const val PATIENCE = 500
    }

    private fun carry() {
        val ready = waiting.filter { it.to !in away && it.from.node !in away && it.to in citizens }
        waiting -= ready.toSet()
        ready.forEach { letter ->
            scope.launch {
                delay(latencyMs / 2)
                letter.from.agency.handedOver(letter.id)
                delay(latencyMs / 2)
                val to = citizens.getValue(letter.to)
                if (delivered.add(letter.id)) {
                    to.agency.receive(letter.from.address, letter.from.name, requireNotNull(Parcel.read(letter.text)))
                }
                letter.from.agency.arrived(letter.id)
            }
        }
    }
}
