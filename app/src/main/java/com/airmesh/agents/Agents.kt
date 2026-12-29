package com.airmesh.agents

import android.util.Log
import com.airmesh.data.AirMeshDatabase
import com.airmesh.data.LetterEntity
import com.airmesh.mesh.Address
import com.airmesh.mesh.Identity
import com.airmesh.mesh.Messenger
import com.airmesh.mesh.NodeId
import com.airmesh.mesh.ParcelDesk
import com.airmesh.notification.AgentAlerts
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * The agent of one account: it thinks with the model of the phone, keeps what it knows in the file of
 * the account, and talks to the agents of others in parcels that travel through the mesh like messages.
 */
class Agents(
    private val database: AirMeshDatabase,
    identity: Identity,
    name: String,
    private val messenger: Messenger,
    val host: ModelHost,
    private val alerts: AgentAlerts,
) : ParcelDesk {
    private val dao = database.agents()
    val self: NodeId = identity.node

    /** Rings whenever a parcel may be waiting to be handed to the mesh. */
    private val bell = Channel<Unit>(Channel.CONFLATED)
    private val store = RoomAgentStore(database) { bell.trySend(Unit) }

    val agency = Agency(
        self = self,
        name = { name },
        store = store,
        // Written down together with whatever made the agent send it, and handed over afterwards.
        post = { id, to, parcel -> dao.post(LetterEntity(id.toString(), to, parcel.write(NOTICE), System.currentTimeMillis())) },
        brain = host::brain,
        near = { messenger.peers.value.mapTo(HashSet()) { it.node } },
    )

    /** What the model is writing right now. */
    val writing = agency.writing

    val habits: Flow<Habits> = dao.watchHabits().map { it?.toHabits() ?: Habits() }.distinctUntilChanged()

    /** The task on screen. When that one is over, the user sees it without being told. */
    val openTask = MutableStateFlow<UUID?>(null)

    /** Whether the user is looking at the agents, where news cannot be missed. */
    @Volatile var onScreen = false
        set(value) {
            field = value
            // What they see there, nobody has to tell them any more.
            if (value) alerts.clearPeople()
        }

    /** Runs for as long as the account is logged in. */
    suspend fun run(): Unit = coroutineScope {
        launch(start = CoroutineStart.UNDISPATCHED) { agency.events.collect(::tell) }
        launch { for (ring in bell) deliver() }
        // Those the agent works for want to know what it thinks with.
        launch { host.mind.map { it.model?.file }.distinctUntilChanged().drop(1).collect { agency.changed() } }
        bell.trySend(Unit)
        agency.run()
    }

    suspend fun setHabits(habits: Habits) {
        dao.save(habits.toEntity())
        agency.changed()
    }

    /** Asks the owner of a chat for their agent. False when nobody has heard of their phone yet. */
    suspend fun invite(chatId: Long): Boolean {
        val chat = database.chats().get(chatId) ?: return false
        agency.invite(chat.address ?: return false, chat.name)
        return true
    }

    /** Opens a task, after which nobody has to tell the user that it is over. */
    suspend fun look(taskId: UUID?) {
        openTask.value = taskId
        if (taskId != null) {
            dao.setUnseen(taskId.toString(), false)
            alerts.clearTask(taskId)
        }
    }

    override suspend fun receive(from: Address, fromName: String, parcel: Parcel) {
        Log.d(TAG, "${from.node} sent ${kind(parcel)}")
        agency.receive(from, fromName, parcel)
    }

    /** For the log, which gets to know that something happened and never what was said. */
    private fun kind(parcel: Parcel): String = when (parcel) {
        Parcel.Invite -> "an invitation"
        is Parcel.Answer -> if (parcel.joins) "a yes to the invitation" else "a no to the invitation"
        is Parcel.News -> "news about its agent"
        Parcel.Leave -> "a goodbye"
        Parcel.Dismiss -> "a dismissal"
        is Parcel.Assign -> "the task ${parcel.id}"
        is Parcel.Accept -> "a yes to the task ${parcel.id}"
        is Parcel.Result -> "the result of ${parcel.id}"
        is Parcel.Decline -> "a no to the task ${parcel.id}: ${parcel.reason}"
        is Parcel.Cancel -> "the end of the task ${parcel.id}"
        Parcel.Unknown -> "something that only a newer app understands"
    }

    override suspend fun handedOver(id: UUID) {
        agency.handedOver(id)
    }

    override suspend fun arrived(id: UUID) {
        agency.arrived(id)
    }

    private suspend fun deliver() {
        while (true) {
            val letters = dao.letters()
            if (letters.isEmpty()) return
            for (letter in letters) {
                // The mesh keeps it from here on. Handing it over twice after a restart does no harm.
                messenger.post(UUID.fromString(letter.id), letter.address, letter.text, letter.at)
                dao.posted(letter.id)
            }
        }
    }

    private suspend fun tell(event: AgencyEvent) {
        when (event) {
            is AgencyEvent.Invited -> if (!onScreen) alerts.invited(event.lead)
            is AgencyEvent.Answered -> if (!onScreen && event.member.standing == Standing.JOINED) alerts.joined(event.member)
            is AgencyEvent.Finished -> {
                Log.i(TAG, "The task ${event.task.id} is over: ${ending(event.task)}")
                if (event.task.stage != Stage.CANCELLED && openTask.value != event.task.id) {
                    dao.setUnseen(event.task.id.toString(), true)
                    alerts.finished(event.task)
                }
            }
            is AgencyEvent.Served -> Log.i(TAG, "The task ${event.task.id} for ${event.lead} is over: ${ending(event.task)}")
        }
    }

    private fun ending(task: Task) = "${task.stage}${task.trouble?.let { " ($it)" }.orEmpty()} after ${task.workMs} ms of thinking"

    companion object {
        private const val TAG = "AirMeshAgents"

        /** What somebody gets to read whose app is too old for agents, in front of what their app cannot read. */
        const val NOTICE = "🤖 AirMesh 3.1+ · Αυτό το μήνυμα είναι για τον agent της εφαρμογής. Ενημέρωσε το AirMesh για να το δεις. · " +
            "This message is for the agent of the app. Update AirMesh to see it.\n"
    }
}
