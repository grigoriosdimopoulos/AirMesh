package com.airmesh.ui.model

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.airmesh.BuildConfig
import com.airmesh.agents.Standing
import com.airmesh.bluetooth.MeshRadio
import com.airmesh.bluetooth.RadioEnvironment
import com.airmesh.data.SettingsStore
import com.airmesh.mesh.KeyOwner
import com.airmesh.mesh.Login
import com.airmesh.mesh.MeshEvent
import com.airmesh.mesh.MeshPeer
import com.airmesh.mesh.Messenger
import com.airmesh.mesh.NodeId
import com.airmesh.mesh.PublicCode
import com.airmesh.mesh.UserName
import com.airmesh.ui.canNotify
import com.airmesh.ui.isUnlimited
import com.airmesh.ui.kit.RadarPulse
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

// Everything here belongs to one account and ends with its session.

/** Survives a rotation of the phone, but does not keep working for an app nobody looks at. */
private fun <T> Flow<T>.whileShown(scope: CoroutineScope, first: T): StateFlow<T> =
    stateIn(scope, SharingStarted.WhileSubscribed(5_000), first)

private fun List<MeshPeer>.byNode(): Map<NodeId, MeshPeer> = associateBy { it.node }

/** Finds out what [text] is good for as the public key of somebody who [isMeant]. */
private suspend fun Messenger.check(text: String, isMeant: (PublicCode, KeyOwner) -> Boolean): KeyCheck {
    val code = PublicCode.parse(text)
        ?: return if (text.count(Char::isDigit) < PublicCode.DIGITS) KeyCheck.Incomplete else KeyCheck.Mistyped
    val owner = ownerOf(code)
    val name = (owner as? KeyOwner.Somebody)?.name
    return when {
        owner == KeyOwner.Myself -> KeyCheck.Own
        isMeant(code, owner) -> KeyCheck.Right(name)
        else -> KeyCheck.Foreign(name)
    }
}

/** The chats and the radar, which both know who is around and how to start a chat with them. */
@HiltViewModel(assistedFactory = MainViewModel.Factory::class)
class MainViewModel @AssistedInject constructor(
    @Assisted private val session: Login.Session, radio: MeshRadio, environment: RadioEnvironment,
) : ViewModel() {
    private val messenger = session.messenger
    private val chatDao = session.database.chats()
    private val summaries = chatDao.summaries()
    private val phones = session.database.phones().stats()

    private val lines = combine(
        summaries, messenger.peers, messenger.typing,
        phones.map { phones -> phones.associate { it.node to it.lastHeard } }.distinctUntilChanged(),
    ) { chats, peers, typing, lastHeard -> linesOf(chats, peers.byNode(), typing, lastHeard) }

    private val neighbours = combine(
        messenger.peers, radio.sightings,
        phones.map { phones -> phones.associate { it.node to it.name } }.distinctUntilChanged(),
        summaries.map { chats -> chats.mapNotNullTo(HashSet()) { it.node } }.distinctUntilChanged(),
        ::neighboursOf,
    ).distinctUntilChanged()

    private val warning = combine(radio.doubled, messenger.peers) { doubled, peers ->
        when {
            doubled -> AccountWarning.DOUBLED
            peers.any { UserName.same(it.name, session.account.name) } -> AccountWarning.NAMESAKE
            else -> null
        }
    }.distinctUntilChanged()

    val chats: StateFlow<ChatsState> = combine(
        lines, neighbours, radio.status, environment.obstacle, warning,
    ) { lines, neighbours, radio, obstacle, warning ->
        ChatsState(loaded = true, lines, neighbours, searching = radio.searching, obstacle, warning)
    }.whileShown(viewModelScope, ChatsState())

    val radar: StateFlow<RadarState> = combine(neighbours, radio.status, environment.obstacle) { neighbours, radio, obstacle ->
        RadarState(neighbours, radio.searching, obstacle)
    }.whileShown(viewModelScope, RadarState())

    /** What waits for the user at the agents: invitations, and answers that nobody has looked at. */
    val agentNews: StateFlow<Int> = combine(
        session.database.agents().watchUnseen(),
        session.database.agents().watchLeads().map { leads -> leads.count { Standing.of(it.standing) == Standing.ASKED } },
    ) { answers, invitations -> answers + invitations }.whileShown(viewModelScope, 0)

    /** Messages on their way through the air, in the direction they fly. */
    val pulses: Flow<RadarPulse> = messenger.events.mapNotNull { event ->
        when (event) {
            is MeshEvent.Sent -> chatDao.get(event.chatId)?.node?.let { RadarPulse(it, inbound = false) }
            is MeshEvent.Received -> RadarPulse(event.from.toString(), inbound = true)
            is MeshEvent.Delivered -> RadarPulse(event.by.toString(), inbound = true)
            is MeshEvent.Carried -> RadarPulse(event.from.toString(), inbound = true)
        }
    }

    /** Whose public key the user is being asked for. */
    var asking by mutableStateOf<KeyTarget?>(null)

    /** Hands the id of the chat to [then], or asks for the public key that is still missing. */
    fun open(neighbour: Neighbour, then: (Long) -> Unit) {
        val node = NodeId.parse(neighbour.id)?.takeUnless { neighbour.outdated } ?: return
        viewModelScope.launch {
            val chat = messenger.chatWith(node)
            if (chat != null) then(chat) else asking = KeyTarget.Person(neighbour.id, neighbour.name)
        }
    }

    suspend fun check(text: String): KeyCheck {
        val wanted = (asking as? KeyTarget.Person)?.id
        return messenger.check(text) { _, owner ->
            wanted == null || (owner as? KeyOwner.Somebody)?.node?.toString() == wanted
        }
    }

    /** Opens the chat that the public key in [text] belongs to. [name] is for somebody not heard yet. */
    fun enter(text: String, name: String, then: (Long) -> Unit) {
        val code = PublicCode.parse(text) ?: return
        viewModelScope.launch { then(messenger.chatWith(code, name)) }
    }

    fun delete(chatId: Long) {
        viewModelScope.launch { messenger.deleteChat(chatId) }
    }

    fun setListOnScreen(visible: Boolean) {
        messenger.listOnScreen = visible
    }

    @AssistedFactory
    interface Factory {
        fun create(session: Login.Session): MainViewModel
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = ConversationViewModel.Factory::class)
class ConversationViewModel @AssistedInject constructor(
    @Assisted session: Login.Session, saved: SavedStateHandle, environment: RadioEnvironment,
) : ViewModel() {
    val chatId: Long = checkNotNull(saved[ARG_CHAT])
    private val firstName: String = saved[ARG_NAME] ?: ""
    private val messenger = session.messenger
    private val chats = session.database.chats()
    private val phones = session.database.phones()
    private val messages = session.database.messages()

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
    private val lastHeard = chat.distinctUntilChangedBy { it?.node }
        .flatMapLatest { chat -> chat?.node?.let(phones::watch) ?: flowOf(null) }
        .map { it?.lastHeard }
    private val bubbles = messages.inChat(chatId).map { rows -> rows.map { it.toBubble() } }
    private val people = combine(chat, lastHeard, messenger.peers, messenger.typing) { chat, lastHeard, peers, typing ->
        if (chat == null) return@combine null
        val node = NodeId.parse(chat.node)
        ConversationState(
            name = chat.name,
            presence = presenceOf(node, peers.byNode(), lastHeard),
            typing = node != null && node in typing,
            key = chat.code?.let(PublicCode::of)?.toString(),
            confirmed = chat.confirmed,
        )
    }

    /** Null once the chat has been deleted. */
    val state: StateFlow<ConversationState?> = combine(
        people, bubbles, environment.obstacle, flow { emit(firstUnread.await()) },
    ) { people, bubbles, obstacle, firstUnread ->
        people?.copy(loaded = true, bubbles = bubbles, obstacle = obstacle, firstUnread = firstUnread)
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

    /** Whether [text] is the public key of the other one. A chat without a key takes any. */
    suspend fun check(text: String): KeyCheck {
        val known = chats.get(chatId)?.code
        return messenger.check(text) { code, _ -> known == null || known == code.value }
    }

    fun unlock(text: String) {
        val code = PublicCode.parse(text) ?: return
        viewModelScope.launch { messenger.unlock(chatId, code) }
    }

    /** The user has compared the key with the one its owner has. */
    fun confirmKey() {
        state.value?.key?.let(::unlock)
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

    @AssistedFactory
    interface Factory {
        fun create(session: Login.Session): ConversationViewModel
    }

    companion object {
        const val ARG_CHAT = "chat"
        const val ARG_NAME = "name"
        private const val TYPING_REPEAT_MS = 3_000L
    }
}

@HiltViewModel(assistedFactory = StatsViewModel.Factory::class)
class StatsViewModel @AssistedInject constructor(@Assisted session: Login.Session) : ViewModel() {
    private val database = session.database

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

    @AssistedFactory
    interface Factory {
        fun create(session: Login.Session): StatsViewModel
    }
}

@HiltViewModel(assistedFactory = SettingsViewModel.Factory::class)
class SettingsViewModel @AssistedInject constructor(
    @Assisted session: Login.Session,
    @ApplicationContext private val context: Context,
    private val store: SettingsStore,
    radio: MeshRadio,
    environment: RadioEnvironment,
) : ViewModel() {
    private class Grants(val unlimited: Boolean, val notifications: Boolean)

    private val grants = MutableStateFlow(readGrants())
    private val start = SettingsState(
        card = OwnCard(session.account.name, session.account.code.toString()), version = BuildConfig.VERSION_NAME,
    )

    val state: StateFlow<SettingsState> = combine(
        store.settings,
        session.messenger.peers.map { peers -> peers.count { it.linked } }.distinctUntilChanged(),
        radio.status, environment.obstacle, grants,
    ) { settings, links, radio, obstacle, grants ->
        start.copy(
            vibration = settings.vibration,
            calm = settings.calm,
            previews = settings.previews,
            obstacle = obstacle,
            visible = radio.visible,
            searching = radio.searching,
            links = links,
            unlimited = grants.unlimited,
            notifications = grants.notifications,
        )
    }.whileShown(viewModelScope, start)

    /** Neither of these reports a change by itself. */
    fun refresh() {
        grants.value = readGrants()
    }

    private fun readGrants() = Grants(isUnlimited(context), canNotify(context))

    fun setVibration(on: Boolean) = change { store.setVibration(on) }
    fun setCalm(on: Boolean) = change { store.setCalm(on) }
    fun setPreviews(on: Boolean) = change { store.setPreviews(on) }

    private fun change(action: suspend () -> Unit) {
        viewModelScope.launch { action() }
    }

    @AssistedFactory
    interface Factory {
        fun create(session: Login.Session): SettingsViewModel
    }
}
