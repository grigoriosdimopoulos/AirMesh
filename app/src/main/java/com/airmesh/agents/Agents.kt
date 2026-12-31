package com.airmesh.agents

import android.util.Log
import androidx.room.withTransaction
import com.airmesh.data.AirMeshDatabase
import com.airmesh.data.HabitsEntity
import com.airmesh.data.LetterEntity
import com.airmesh.mesh.Address
import com.airmesh.mesh.Identity
import com.airmesh.mesh.Messenger
import com.airmesh.mesh.NodeId
import com.airmesh.mesh.ParcelDesk
import com.airmesh.notification.AgentAlerts
import com.airmesh.phone.Gate
import com.airmesh.phone.MeshNeighbours
import com.airmesh.phone.RoomChats
import com.airmesh.phone.RoomJotter
import com.airmesh.phone.RoomLedger
import com.airmesh.phone.RoomMates
import com.airmesh.phone.RoomReminders
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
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
    private val workshop: Workshop,
) : ParcelDesk {
    private val dao = database.agents()
    val self: NodeId = identity.node

    /** Whether the owner lets the agent use the internet for its tools. Nobody else in the app ever does. */
    val online: Flow<Boolean> = dao.watchOnline().map { it == true }.distinctUntilChanged()

    /** The same, for the tools themselves, which ask before every step. */
    @Volatile private var mayGoOnline = false

    /** The tools that read something of the owner, of which each is closed until they switch it on. */
    val switches: Flow<Set<String>> = dao.watchHabits().map { Gate.read(it?.tools.orEmpty()) }.distinctUntilChanged()

    /** The same, for the tools themselves. */
    @Volatile private var switched: Set<String> = emptySet()

    /** What the agent has written down for its owner. */
    private val jotter = RoomJotter(dao)

    /** What it reminds them of, also when the app is asleep at that time. */
    private val reminders = RoomReminders(dao, self.toString(), workshop.waker, alerts, { workshop.clock() }, { workshop.zone() })

    /** Whom they can write to over AirMesh. */
    private val mates = RoomMates(database.chats())

    /** What the agent can do besides thinking. */
    val tools: List<Tool> = workshop.tools(
        mayGoOnline = { mayGoOnline },
        open = ::open,
        neighbours = MeshNeighbours { messenger.peers.value },
        chats = RoomChats(database.messages()),
        ledger = RoomLedger(database.messages()),
        jotter = jotter,
        reminders = reminders,
        mates = mates,
    )

    /**
     * Whether a tool may read. One that reads nothing of the owner always may. Any other only when they have
     * switched it on and Android lets the app look, or when the phone has nothing for it to read anyway.
     */
    fun open(tool: String): Boolean = tool !in Gate.switched || tool in workshop.missing || (tool in switched && workshop.granted(tool))

    /** Whether the tools that need the internet can be used at this moment. */
    val reaching: Flow<Boolean> = combine(online, workshop.connected) { may, connected -> may && connected }.distinctUntilChanged()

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
        hands = { tools },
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
        launch { online.collect { mayGoOnline = it } }
        launch { switches.collect { switched = it } }
        // From the moment that the owner has their steps counted, and from the first moment of every day after it.
        launch {
            combine(switches.map { "steps" in it }.distinctUntilChanged(), workshop.days) { counted, _ -> counted }
                .collect { counted -> if (counted && open("steps")) workshop.markSteps() }
        }
        // And which tools their phone would lend them. A way to the internet comes and goes, so only one that stays is news.
        launch {
            reaching.drop(1).collectLatest {
                delay(workshop.settlesMs)
                agency.changed()
            }
        }
        // Known before the first task is looked at.
        dao.habits().let { habits ->
            mayGoOnline = habits?.online == true
            switched = Gate.read(habits?.tools.orEmpty())
        }
        jotter.load()
        mates.load()
        launch { mates.follow() }
        try {
            // From here on the phone wakes the app for every reminder of this account, and for no other.
            reminders.load()
            bell.trySend(Unit)
            agency.run()
        } finally {
            reminders.rest()
        }
    }

    /** The phone says that the time of a reminder has come. */
    suspend fun remind(id: Long) = reminders.due(id)

    suspend fun setHabits(habits: Habits) {
        change { it.copy(open = habits.open, sharing = habits.sharing, gift = habits.gift) }
        agency.changed()
    }

    /** Lets the agent use the internet for its tools, or not any more. */
    suspend fun setOnline(online: Boolean) {
        change { it.copy(online = online) }
        mayGoOnline = online
    }

    /** Lets the agent read what the tools of these names are for, or not any more. */
    suspend fun setTools(names: Collection<String>, on: Boolean) {
        change { habits -> habits.copy(tools = Gate.write(Gate.read(habits.tools).let { if (on) it + names else it - names.toSet() })) }
        switched = Gate.read(dao.habits()?.tools.orEmpty())
    }

    private suspend fun change(how: (HabitsEntity) -> HabitsEntity) {
        database.withTransaction { dao.save(how(dao.habits() ?: HabitsEntity())) }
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
        is Parcel.Use -> "a wish for its tool ${parcel.tool}"
        is Parcel.Used -> "what its tool found"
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
