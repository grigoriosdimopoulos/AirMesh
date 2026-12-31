package com.airmesh.ui.model

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.airmesh.phone.Gate
import com.airmesh.agents.Agency
import com.airmesh.agents.Credits
import com.airmesh.agents.Deed
import com.airmesh.agents.Habits
import com.airmesh.agents.ImportException
import com.airmesh.agents.ModelHost
import com.airmesh.agents.ModelShelf
import com.airmesh.agents.Offer
import com.airmesh.agents.Refusal
import com.airmesh.agents.Stage
import com.airmesh.agents.Standing
import com.airmesh.agents.Step
import com.airmesh.agents.Trouble
import com.airmesh.agents.Workshop
import com.airmesh.mesh.Login
import com.airmesh.mesh.Messenger
import com.airmesh.mesh.NodeId
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/** What a new task is to be like. */
data class TaskWish(
    val text: String,
    val council: Boolean = false,
    /** The nodes of those who help. */
    val helpers: List<String> = emptyList(),
    val withMe: Boolean = true,
    val mayShare: Boolean = true,
    /** Zero for as long as it takes. */
    val waitMs: Long = Agency.DEFAULT_WAIT_MS,
)

/** The agent of the user, the people around it and what they do together. */
@HiltViewModel(assistedFactory = AgentsViewModel.Factory::class)
class AgentsViewModel @AssistedInject constructor(
    @Assisted private val session: Login.Session, private val host: ModelHost, shelf: ModelShelf, private val workshop: Workshop,
) : ViewModel() {
    private val agents = session.agents
    private val dao = session.database.agents()
    private val importing = MutableStateFlow<Importing?>(null)
    private val importError = MutableStateFlow<ImportException.Reason?>(null)
    private var importJob: Job? = null
    private var giftJob: Job? = null

    /** What the user says their agent is good at, while they type it. */
    var gift by mutableStateOf("")
        private set

    init {
        viewModelScope.launch { gift = agents.habits.first().gift }
    }

    private val near = session.messenger.peers.map { peers -> peers.mapTo(HashSet()) { it.node } }.distinctUntilChanged()

    private val models = combine(host.mind, host.fallen, shelf.files, importing, importError) { mind, fallen, files, importing, error ->
        AgentsState(
            mind = mind, fallen = fallen, models = files.map { it.toLine(mind.model?.file) }, importing = importing, importError = error,
        )
    }

    private val people = combine(dao.watchMembers(), dao.watchLeads(), near, session.database.chats().summaries()) { crew, leads, near, chats ->
        AgentsState(
            crew = crew.map { it.toLine(near) },
            leads = leads.map { it.toLine(near) }.filter { it.standing == Standing.ASKED || it.standing == Standing.JOINED },
            contacts = contactsOf(chats, crew, near),
        )
    }

    private val work = combine(
        dao.watchOwn(), dao.watchOpenParts(), dao.watchServed(SERVED_COUNTED), dao.watchLeads(),
    ) { tasks, parts, served, leads ->
        val byTask = parts.groupBy { it.taskId }
        val names = leads.associate { it.node to it.name }
        AgentsState(
            tasks = tasks.map { it.toLine(byTask[it.id].orEmpty()) },
            served = served.count { Stage.of(it.stage) == Stage.DONE },
            servedTasks = served.take(SERVED_SHOWN).map { it.toLine(byTask[it.id].orEmpty(), names[it.fromNode] ?: UNKNOWN) },
        )
    }

    /** Counts up whenever the user may have allowed something in the settings of Android, which tells nobody. */
    private val looked = MutableStateFlow(0)

    /** What the tools of the agent may reach at this moment. */
    private class Reach(val online: Boolean, val connected: Boolean, val switches: Set<String>, val granted: Set<String>)

    private val reach = combine(agents.online, workshop.connected, agents.switches, looked) { online, connected, switches, _ ->
        // Asked anew every time: what Android lets the app see changes behind its back.
        Reach(online, connected, switches, Gate.switched.filterTo(HashSet()) { workshop.granted(it) })
    }

    val state: StateFlow<AgentsState> = combine(models, people, work, agents.habits, reach) { models, people, work, habits, reach ->
        models.copy(
            loaded = true, name = session.account.name, habits = habits,
            tools = toolsOf(agents.tools, reach.online, reach.connected, people.crew, reach.switches, { it in reach.granted }, workshop.missing, workshop.leftOut),
            crew = people.crew, leads = people.leads, contacts = people.contacts,
            tasks = work.tasks, served = work.served, servedTasks = work.servedTasks,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AgentsState(name = session.account.name))

    fun setOnScreen(visible: Boolean) {
        agents.onScreen = visible
    }

    // The model ------------------------------------------------------------------------------

    fun import(uri: Uri) {
        if (importJob?.isActive == true) return
        importError.value = null
        importing.value = Importing(0, 0)
        importJob = viewModelScope.launch {
            try {
                host.import(uri) { copied, total -> importing.value = Importing(copied, total) }
            } catch (e: ImportException) {
                importError.value = e.reason
            } finally {
                importing.value = null
            }
        }
    }

    fun cancelImport() {
        importJob?.cancel()
    }

    fun forgetImportError() {
        importError.value = null
    }

    /** Null for none. */
    fun choose(file: String?) {
        viewModelScope.launch { host.choose(file) }
    }

    fun delete(file: String) {
        viewModelScope.launch { host.delete(file) }
    }

    // The agent ------------------------------------------------------------------------------

    fun onGift(text: String) {
        gift = text.take(MAX_GIFT)
        giftJob?.cancel()
        // Those the agent works for are told, and not after every letter.
        giftJob = viewModelScope.launch {
            delay(GIFT_SETTLES_MS)
            change { it.copy(gift = gift.trim()) }
        }
    }

    fun setOpen(open: Boolean) {
        viewModelScope.launch { change { it.copy(open = open) } }
    }

    fun setSharing(sharing: Boolean) {
        viewModelScope.launch { change { it.copy(sharing = sharing) } }
    }

    /** Lets the agent use the internet for its tools, or not any more. */
    fun setOnline(online: Boolean) {
        viewModelScope.launch { agents.setOnline(online) }
    }

    /** Lets the agent read what the tools of these names are for, or not any more. */
    fun setTools(names: Set<String>, on: Boolean) {
        viewModelScope.launch { agents.setTools(names, on) }
    }

    /** The user is back from where Android lets them allow things. */
    fun lookAgain() {
        looked.value++
    }

    private suspend fun change(how: (Habits) -> Habits) {
        val now = agents.habits.first()
        how(now).let { if (it != now) agents.setHabits(it) }
    }

    // The others -----------------------------------------------------------------------------

    fun invite(chatId: Long) {
        viewModelScope.launch { agents.invite(chatId) }
    }

    fun dismiss(node: String) = withNode(node) { agents.agency.dismiss(it) }

    fun answer(node: String, joins: Boolean) = withNode(node) { agents.agency.answer(it, joins) }

    fun leave(node: String) = withNode(node) { agents.agency.leave(it) }

    private fun withNode(text: String, what: suspend (NodeId) -> Unit) {
        val node = NodeId.parse(text) ?: return
        viewModelScope.launch { what(node) }
    }

    // Tasks ----------------------------------------------------------------------------------

    /** [then] gets the id of the task once it exists. */
    fun start(wish: TaskWish, then: (String) -> Unit) {
        val text = wish.text.trim()
        if (text.isEmpty()) return
        viewModelScope.launch {
            val id = agents.agency.start(
                text = text,
                council = wish.council,
                helpers = wish.helpers.mapNotNull { NodeId.parse(it) },
                withMe = wish.withMe,
                mayShare = wish.mayShare,
                waitMs = wish.waitMs,
            )
            then(id.toString())
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(session: Login.Session): AgentsViewModel
    }

    private companion object {
        const val SERVED_COUNTED = 200
        const val SERVED_SHOWN = 4

        /** Somebody the agent does not work for any more. */
        const val UNKNOWN = "…"
        const val MAX_GIFT = 60
        const val GIFT_SETTLES_MS = 1_200L
    }
}

/** One task, from the moment it is given until the answer is there. */
@HiltViewModel(assistedFactory = TaskViewModel.Factory::class)
class TaskViewModel @AssistedInject constructor(
    @Assisted private val session: Login.Session, saved: SavedStateHandle, host: ModelHost,
) : ViewModel() {
    private val id: String = checkNotNull(saved[ARG_TASK])
    private val uuid: UUID = UUID.fromString(id)
    private val agents = session.agents
    private val dao = session.database.agents()
    private val self = session.identity.node.toString()

    private val leads = dao.watchLeads().map { leads -> leads.associate { it.node to it.name } }.distinctUntilChanged()
    private val writing = agents.writing.map { it?.takeIf { writing -> writing.taskId == uuid } }.distinctUntilChanged()

    /** What the agent got ready and the phone would not take when it was tapped. */
    private val stuck = MutableStateFlow<Set<Offer>>(emptySet())

    private val task = combine(dao.watchTask(id), dao.watchParts(id), writing, host.mind, leads) { task, parts, writing, mind, leads ->
        if (task == null) return@combine null
        val stage = Stage.of(task.stage)
        TaskState(
            loaded = true,
            text = task.text,
            council = task.council,
            stage = stage,
            trouble = task.trouble?.let(Trouble::of),
            result = task.result,
            parts = parts.map { part ->
                PartLine(
                    id = part.id,
                    helper = part.helperName,
                    own = part.helper == self,
                    text = part.text,
                    step = Step.of(part.step),
                    shared = part.shared,
                    result = part.result,
                    credit = part.credit?.let(Credits::read),
                    refusal = part.refusal?.let(Refusal::of),
                    writing = writing?.takeIf { it.partId?.toString() == part.id }?.text,
                    using = writing?.takeIf { it.partId?.toString() == part.id }?.using,
                    deeds = Deed.read(part.deeds),
                )
            },
            writing = writing?.takeIf { it.partId == null }?.text,
            using = writing?.takeIf { it.partId == null }?.using,
            deeds = Deed.read(task.deeds),
            createdAt = task.createdAt,
            finishedAt = task.finishedAt,
            workMs = task.workMs,
            name = session.account.name,
            model = mind.model?.label,
            from = task.fromNode?.let { leads[it] ?: "…" },
            offers = Offer.read(task.offers),
        )
    }

    /** Null once the task has been deleted. */
    val state: StateFlow<TaskState?> = combine(task, stuck) { task, stuck -> task?.copy(stuck = stuck) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TaskState())

    /** Whoever looks at a task does not have to be told that it is over. */
    fun setVisible(visible: Boolean) {
        viewModelScope.launch { agents.look(uuid.takeIf { visible }) }
    }

    /**
     * Puts the message that the agent got ready where the user writes to that chat, and then calls [opened]
     * for it to be shown. They read it there, change it if they like, and send it themselves. What they had
     * begun to write there stays, with the new text after it.
     */
    fun write(offer: Offer, opened: (Long) -> Unit) {
        viewModelScope.launch {
            val chats = session.database.chats()
            val chat = offer.to.toLongOrNull()?.let { chats.get(it) }
            // Deleted since the agent looked.
            if (chat == null || chat.code == null) return@launch took(offer, false)
            val text = offer.text.trim()
            val draft = when {
                text.isEmpty() || chat.draft.trimEnd().endsWith(text) -> chat.draft
                chat.draft.isBlank() -> text
                else -> chat.draft.trimEnd() + "\n" + text
            }
            if (draft != chat.draft) session.messenger.saveDraft(chat.id, draft.take(Messenger.MAX_TEXT))
            took(offer, true)
            opened(chat.id)
        }
    }

    /** Whether the phone took what was tapped. What it did not take says so until it does. */
    fun took(offer: Offer, taken: Boolean) {
        stuck.value = if (taken) stuck.value - offer else stuck.value + offer
    }

    fun hurry() = act { agents.agency.hurry(uuid) }

    fun cancel() = act { agents.agency.cancel(uuid) }

    fun delete() = act { agents.agency.delete(uuid) }

    private fun act(what: suspend () -> Unit) {
        viewModelScope.launch { what() }
    }

    @AssistedFactory
    interface Factory {
        fun create(session: Login.Session): TaskViewModel
    }

    companion object {
        const val ARG_TASK = "task"
    }
}
