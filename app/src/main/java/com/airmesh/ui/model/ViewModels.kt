package com.airmesh.ui.model

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.airmesh.BuildConfig
import com.airmesh.bluetooth.MeshRadio
import com.airmesh.bluetooth.RadioEnvironment
import com.airmesh.data.AirMeshDatabase
import com.airmesh.data.SettingsStore
import com.airmesh.data.UserSettings
import com.airmesh.mesh.Identity
import com.airmesh.mesh.MeshEvent
import com.airmesh.mesh.MeshPeer
import com.airmesh.mesh.Messenger
import com.airmesh.mesh.NodeId
import com.airmesh.mesh.UserName
import com.airmesh.service.MeshService
import com.airmesh.ui.canNotify
import com.airmesh.ui.hermes.RadarPulse
import com.airmesh.ui.isUnlimited
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Survives a rotation of the phone, but does not keep working for an app nobody looks at. */
private fun <T> Flow<T>.whileShown(scope: CoroutineScope, first: T): StateFlow<T> =
    stateIn(scope, SharingStarted.WhileSubscribed(5_000), first)

private fun List<MeshPeer>.byNode(): Map<NodeId, MeshPeer> = associateBy { it.node }

/** What all screens share. */
@HiltViewModel
class AppViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: SettingsStore,
    private val environment: RadioEnvironment,
    private val messenger: Messenger,
) : ViewModel() {

    /** Null until they have been read. */
    val settings: StateFlow<UserSettings?> = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Something flew through the mesh. */
    val beats: Flow<Unit> = messenger.events.map { }

    /** A message landed before the eyes of the user. */
    val landings: Flow<Unit> = messenger.events.filter { it is MeshEvent.Received && it.seen }.map { }

    private val _allowed = MutableStateFlow(RadioEnvironment.hasPermissions(context))
    val allowed: StateFlow<Boolean> = _allowed

    /** Permissions change without notice, so this is called whenever they may have. */
    fun refresh() {
        environment.refresh()
        _allowed.value = RadioEnvironment.hasPermissions(context)
        viewModelScope.launch { if (store.settings.first().name != null) MeshService.start(context) }
    }

    fun introduce(name: String) {
        viewModelScope.launch { if (store.setName(name)) MeshService.start(context) }
    }

    /** Hands the id of the chat to [then], creating the chat when there is none yet. */
    fun chatWith(neighbour: Neighbour, then: (Long) -> Unit) {
        val node = NodeId.parse(neighbour.id) ?: return
        viewModelScope.launch { then(messenger.chatWith(node, neighbour.name)) }
    }

    fun chatNamed(name: String, then: (Long) -> Unit) {
        viewModelScope.launch { messenger.chatNamed(name)?.let(then) }
    }

    fun deleteChat(id: Long) {
        viewModelScope.launch { messenger.deleteChat(id) }
    }

    fun setListOnScreen(visible: Boolean) {
        messenger.listOnScreen = visible
    }
}

@HiltViewModel
class ChatsViewModel @Inject constructor(
    database: AirMeshDatabase, messenger: Messenger, radio: MeshRadio, environment: RadioEnvironment,
) : ViewModel() {
    private val lines = combine(
        database.chats().summaries(), messenger.peers, messenger.typing,
        database.phones().stats().map { phones -> phones.associate { it.node to it.lastHeard } }.distinctUntilChanged(),
    ) { chats, peers, typing, lastHeard ->
        val byNode = peers.byNode()
        chats.map { it.toLine(byNode, typing, lastHeard) }
    }

    val state: StateFlow<ChatsState> = combine(
        lines, messenger.peers, radio.status, environment.obstacle,
    ) { lines, peers, radio, obstacle ->
        ChatsState(loaded = true, lines, nearby = peers.size, searching = radio.searching, obstacle)
    }.whileShown(viewModelScope, ChatsState())
}

@HiltViewModel
class RadarViewModel @Inject constructor(
    database: AirMeshDatabase, messenger: Messenger, radio: MeshRadio, environment: RadioEnvironment,
) : ViewModel() {
    private val names =
        database.phones().stats().map { phones -> phones.associate { it.node to it.name } }.distinctUntilChanged()

    val state: StateFlow<RadarState> = combine(
        messenger.peers, radio.sightings, names, radio.status, environment.obstacle,
    ) { peers, sightings, names, radio, obstacle ->
        RadarState(neighboursOf(peers, sightings, names), radio.searching, obstacle)
    }.whileShown(viewModelScope, RadarState())

    /** Messages on their way through the air, in the direction they fly. */
    val pulses: Flow<RadarPulse> = messenger.events.mapNotNull { event ->
        when (event) {
            is MeshEvent.Sent -> database.chats().get(event.chatId)?.node?.let { RadarPulse(it, inbound = false) }
            is MeshEvent.Received -> RadarPulse(event.from.toString(), inbound = true)
            is MeshEvent.Delivered -> RadarPulse(event.by.toString(), inbound = true)
            is MeshEvent.Carried -> RadarPulse(event.from.toString(), inbound = true)
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ConversationViewModel @Inject constructor(
    saved: SavedStateHandle,
    database: AirMeshDatabase,
    private val messenger: Messenger,
    private val store: SettingsStore,
    environment: RadioEnvironment,
) : ViewModel() {
    val chatId: Long = checkNotNull(saved[ARG_CHAT])
    private val firstName: String = saved[ARG_NAME] ?: ""
    private val chats = database.chats()
    private val phones = database.phones()
    private val messages = database.messages()

    var input by mutableStateOf("")
        private set

    /** Completed with the first message that was unread when the chat was opened. */
    private val firstUnread = CompletableDeferred<String?>()
    private var typingUntil = 0L
    private var draftJob: Job? = null

    init {
        viewModelScope.launch {
            chats.get(chatId)?.draft?.let { if (input.isEmpty()) input = it }
            // The messages wait for this, so that the draft is in its place when they appear.
            firstUnread.complete(messages.unread(chatId).firstOrNull()?.id)
        }
    }

    private val chat = chats.watch(chatId)
    private val phone = chat.distinctUntilChangedBy { it?.node }
        .flatMapLatest { chat -> chat?.node?.let(phones::watch) ?: flowOf(null) }
    private val seal = phone.distinctUntilChangedBy { it?.node }.map { phone ->
        phone?.let { Identity.securityCode(store.identity().publicKey, it.publicKey) }
    }
    private val bubbles = messages.inChat(chatId).map { rows -> rows.map { it.toBubble() } }
    private val people = combine(chat, phone, messenger.peers, messenger.typing) { chat, phone, peers, typing ->
        val node = NodeId.parse(chat?.node)
        val byNode = peers.byNode()
        ConversationState(
            name = chat?.name.orEmpty(),
            presence = presenceOf(node, byNode, phone?.lastHeard),
            typing = node != null && node in typing,
            twin = twinOf(node, chat?.name, peers) != null,
        ) to (chat == null)
    }

    /** Null once the chat has been deleted. */
    val state: StateFlow<ConversationState?> = combine(
        people, bubbles, seal, environment.obstacle, flow { emit(firstUnread.await()) },
    ) { (people, gone), bubbles, seal, obstacle, firstUnread ->
        if (gone) null
        else people.copy(loaded = true, bubbles = bubbles, seal = seal, obstacle = obstacle, firstUnread = firstUnread)
    }.whileShown(viewModelScope, ConversationState(name = firstName))

    /** Messages count as read while the chat is on the screen, and only then. */
    fun setVisible(visible: Boolean) {
        viewModelScope.launch {
            firstUnread.await()
            messenger.setOpenChat(chatId.takeIf { visible })
        }
        if (!visible) {
            tellTyping(false)
            saveDraft(0)
        }
    }

    fun onInput(text: String) {
        input = text.take(Messenger.MAX_TEXT)
        tellTyping(input.isNotBlank())
        saveDraft(600)
    }

    fun send() {
        val text = input
        if (text.isBlank()) return
        input = ""
        draftJob?.cancel()
        tellTyping(false)
        viewModelScope.launch { messenger.send(chatId, text) }
    }

    fun delete(messageId: String) {
        viewModelScope.launch { messenger.deleteMessage(messageId) }
    }

    fun deleteChat() {
        draftJob?.cancel()
        viewModelScope.launch { messenger.deleteChat(chatId) }
    }

    fun samePerson() {
        viewModelScope.launch {
            val chat = chats.get(chatId) ?: return@launch
            twinOf(NodeId.parse(chat.node), chat.name, messenger.peers.value)?.let { messenger.continueOn(chatId, it.node) }
        }
    }

    /** Somebody else with this name is here while the known phone is not. */
    private fun twinOf(node: NodeId?, name: String?, peers: List<MeshPeer>): MeshPeer? {
        if (node == null || name == null || peers.any { it.node == node }) return null
        return peers.firstOrNull { UserName.same(it.name, name) }
    }

    /** The others show it for a few seconds, so it is repeated while the typing goes on. */
    private fun tellTyping(active: Boolean) {
        val now = System.currentTimeMillis()
        if (active == (now < typingUntil)) return
        typingUntil = if (active) now + TYPING_REPEAT_MS else 0
        viewModelScope.launch {
            NodeId.parse(chats.get(chatId)?.node)?.let { messenger.tellTyping(it, active) }
        }
    }

    private fun saveDraft(afterMs: Long) {
        val draft = input
        draftJob?.cancel()
        draftJob = viewModelScope.launch {
            delay(afterMs)
            messenger.saveDraft(chatId, draft)
        }
    }

    companion object {
        const val ARG_CHAT = "chat"
        const val ARG_NAME = "name"
        private const val TYPING_REPEAT_MS = 3_000L
    }
}

@HiltViewModel
class StatsViewModel @Inject constructor(database: AirMeshDatabase) : ViewModel() {
    val state: StateFlow<StatsState> = combine(
        database.days().total(),
        database.days().since(LocalDate.now().toEpochDay() - 6),
        database.packets().carriedNow(),
        database.phones().stats(),
    ) { total, days, onBoard, phones ->
        StatsState(
            sent = total.sent,
            received = total.received,
            carried = total.carried,
            onBoard = onBoard,
            week = weekOf(days, LocalDate.now()),
            people = phones.map { Person(it.node, it.name, it.lastHeard, it.sent, it.received, it.carried) },
        )
    }.whileShown(viewModelScope, StatsState(week = weekOf(emptyList(), LocalDate.now())))
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: SettingsStore,
    messenger: Messenger,
    radio: MeshRadio,
    environment: RadioEnvironment,
) : ViewModel() {
    private class Grants(val unlimited: Boolean, val notifications: Boolean)

    private val grants = MutableStateFlow(readGrants())
    private val seal = flow { emit(store.identity().node.toString()) }

    val state: StateFlow<SettingsState> = combine(
        combine(store.settings, seal) { settings, seal -> settings to seal },
        messenger.peers.map { peers -> peers.count { it.linked } }.distinctUntilChanged(),
        radio.status, environment.obstacle, grants,
    ) { (settings, seal), links, radio, obstacle, grants ->
        SettingsState(
            name = settings.name.orEmpty(),
            seal = seal,
            vibration = settings.vibration,
            calm = settings.calm,
            previews = settings.previews,
            obstacle = obstacle,
            visible = radio.visible,
            searching = radio.searching,
            links = links,
            unlimited = grants.unlimited,
            notifications = grants.notifications,
            version = BuildConfig.VERSION_NAME,
        )
    }.whileShown(viewModelScope, SettingsState(version = BuildConfig.VERSION_NAME))

    /** Neither of these reports a change by itself. */
    fun refresh() {
        grants.value = readGrants()
    }

    private fun readGrants() = Grants(isUnlimited(context), canNotify(context))

    fun rename(name: String) = change { store.setName(name) }
    fun setVibration(on: Boolean) = change { store.setVibration(on) }
    fun setCalm(on: Boolean) = change { store.setCalm(on) }
    fun setPreviews(on: Boolean) = change { store.setPreviews(on) }

    private fun change(action: suspend () -> Unit) {
        viewModelScope.launch { action() }
    }
}
