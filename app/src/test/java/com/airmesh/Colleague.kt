package com.airmesh

import com.airmesh.agents.Agency
import com.airmesh.agents.AgencyEvent
import com.airmesh.agents.Agents
import com.airmesh.agents.Habits
import com.airmesh.agents.Member
import com.airmesh.agents.MemoryAgentStore
import com.airmesh.agents.Parcel
import com.airmesh.agents.Part
import com.airmesh.agents.ScriptedBrain
import com.airmesh.agents.Task
import com.airmesh.agents.Tool
import com.airmesh.mesh.Address
import com.airmesh.mesh.IncomingMessage
import com.airmesh.mesh.IncomingReceipt
import com.airmesh.mesh.MeshPeer
import com.airmesh.mesh.OutgoingMessage
import com.airmesh.mesh.ReceiptKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * A friend whose phone has an agent as well, which thinks what the test tells it to. Its parcels travel
 * through the mesh like those of the app.
 */
class Colleague(
    name: String,
    scope: CoroutineScope,
    /** Null for a phone without a model. */
    val brain: ScriptedBrain? = ScriptedBrain(name, model = "$name 1B", thinkMs = 250),
    habits: Habits = Habits(),
    /** What their agent can do besides thinking. */
    val tools: List<Tool> = emptyList(),
) : Friend(name, scope) {
    val address: Address get() = identity.address
    val store = MemoryAgentStore(habits)
    val events = CopyOnWriteArrayList<AgencyEvent>()

    /** In the order in which the agent wrote them. */
    private val outbox = Channel<OutgoingMessage>(Channel.UNLIMITED)

    val agency = Agency(
        self = identity.node,
        name = { name },
        store = store,
        post = { id, to, parcel -> outbox.send(OutgoingMessage(id, to, parcel.write(Agents.NOTICE), System.currentTimeMillis())) },
        brain = { brain },
        near = { peers.mapTo(HashSet()) { it.node } },
        tickMs = 500,
        hands = { tools },
    )

    init {
        scope.launch { agency.events.collect { events += it } }
        scope.launch { for (letter in outbox) engine.send(letter) }
        scope.launch { agency.run() }
    }

    fun task(id: UUID): Task? = calmly { store.tasks[id] }
    fun parts(id: UUID): List<Part> = calmly { store.parts.values.filter { it.taskId == id } }.sortedBy { it.index }
    val members: List<Member> get() = calmly { store.members.values.toList() }

    /** What others gave this one to do. */
    val served: List<Task> get() = calmly { store.tasks.values.filter { it.from != null } }

    /** The agent writes while the test reads, which the store was not made for. */
    private fun <T> calmly(read: () -> T): T {
        repeat(50) {
            try {
                return read()
            } catch (e: ConcurrentModificationException) {
                Thread.sleep(2)
            }
        }
        return read()
    }

    override suspend fun onMessage(message: IncomingMessage) {
        val parcel = Parcel.read(message.text)
        if (parcel == null) {
            super.onMessage(message)
        } else {
            agency.receive(message.from, message.fromName, parcel)
        }
    }

    override suspend fun onReceipt(receipt: IncomingReceipt): Boolean {
        if (receipt.kind == ReceiptKind.DELIVERED) receipt.messageIds.forEach { agency.arrived(it) }
        return super.onReceipt(receipt)
    }

    override suspend fun onHandedOver(messageId: UUID, peer: MeshPeer) {
        agency.handedOver(messageId)
    }
}
