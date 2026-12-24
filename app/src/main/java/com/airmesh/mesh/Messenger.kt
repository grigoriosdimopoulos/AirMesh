package com.airmesh.mesh

import android.os.SystemClock
import android.util.Log
import androidx.room.withTransaction
import com.airmesh.bluetooth.LinkEvents
import com.airmesh.data.AirMeshDatabase
import com.airmesh.data.ChatEntity
import com.airmesh.data.MessageEntity
import com.airmesh.data.MessageState
import com.airmesh.data.SettingsStore
import com.airmesh.notification.MessageAlerts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Something that just happened in the mesh, for the animations to pick up. */
sealed interface MeshEvent {
    data class Sent(val chatId: Long) : MeshEvent
    /** [seen] when it appeared on the screen right away, so that there was no need for a notification. */
    data class Received(val chatId: Long, val from: NodeId, val seen: Boolean) : MeshEvent
    data class Delivered(val messageId: String, val by: NodeId) : MeshEvent
    data class Carried(val from: NodeId) : MeshEvent
}

/**
 * Turns user actions into packets and packets into chats.
 *
 * The [MeshEngine] calls the listener methods from its own queue and waits for them. They must
 * not wait for the engine in turn, so whatever needs it again is launched separately.
 */
@Singleton
class Messenger @Inject constructor(
    private val database: AirMeshDatabase,
    private val settings: SettingsStore,
    private val alerts: MessageAlerts,
    store: MeshStore,
    private val scope: CoroutineScope,
) : MeshListener {

    private val chats = database.chats()
    private val messages = database.messages()
    private val phones = database.phones()
    private val days = database.days()

    private val engine = MeshEngine(store, this, elapsed = SystemClock::elapsedRealtime)

    /** Phones that can be reached right now. */
    val peers: StateFlow<List<MeshPeer>> = engine.peers

    private val _typing = MutableStateFlow<Set<NodeId>>(emptySet())
    val typing: StateFlow<Set<NodeId>> = _typing.asStateFlow()
    private val typingTimeouts = HashMap<NodeId, Job>()

    private val _events = MutableSharedFlow<MeshEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<MeshEvent> = _events.asSharedFlow()

    /** The chat on screen. Messages arriving there are read immediately and make no noise. */
    private val openChat = MutableStateFlow<Long?>(null)

    /** Whether the list of chats is on screen, where new messages cannot be missed either. */
    @Volatile var listOnScreen = false

    val links = object : LinkEvents {
        override fun onUp(link: MeshLink) = engine.onLinkUp(link)
        override fun onBytes(link: MeshLink, bytes: ByteArray) = engine.onBytes(link, bytes)
        override fun onDown(link: MeshLink) = engine.onLinkDown(link)
    }

    fun linkedNodes(): Set<NodeId> = peers.value.filter { it.linked }.mapTo(HashSet()) { it.node }

    /** Runs for as long as the app lives. Does nothing until the user has chosen a name. */
    suspend fun run() {
        val names = settings.settings.map { it.name }.filterNotNull()
        val name = names.first()
        val identity = settings.identity()
        coroutineScope {
            launch { names.collect(engine::rename) }
            launch { messages.undelivered().forEach { dispatch(it) } }
            engine.run(identity, name)
        }
    }

    // Chats ----------------------------------------------------------------------------------

    /** The chat with a phone that has been heard. */
    suspend fun chatWith(node: NodeId, name: String): Long = database.withTransaction {
        chats.byNode(node.toString())?.id ?: chats.insert(newChat(name, node.toString()))
    }

    /** The chat with whoever uses [name], known or not. Null when the name is unusable. */
    suspend fun chatNamed(name: String): Long? {
        val clean = UserName.clean(name) ?: return null
        val nameKey = UserName.key(clean)
        return database.withTransaction {
            val phone = phones.byName(nameKey)
            val existing = chats.byName(nameKey)
            val chat = existing.firstOrNull { it.node != null && it.node == phone?.node } ?: existing.firstOrNull()
            chat?.id ?: chats.insert(newChat(phone?.name ?: clean, phone?.node))
        }
    }

    suspend fun saveDraft(chatId: Long, draft: String) = chats.setDraft(chatId, draft)

    suspend fun deleteChat(chatId: Long) {
        engine.cancel(messages.openIds(chatId).map(UUID::fromString))
        chats.delete(chatId)
        alerts.forget(chatId)
    }

    /**
     * Continues a chat on another phone with the same name, after the other person reinstalled
     * the app or got a new phone. Only the user can know that it is the same person.
     */
    suspend fun continueOn(chatId: Long, node: NodeId) {
        database.withTransaction {
            val phone = phones.get(node.toString()) ?: return@withTransaction
            chats.byNode(phone.node)?.let { other ->
                if (other.id == chatId) return@withTransaction
                messages.move(other.id, chatId)
                chats.delete(other.id)
                alerts.forget(other.id)
            }
            chats.bind(chatId, phone.node, phone.name, phone.nameKey)
        }
        sendWaiting(chatId)
    }

    private fun newChat(name: String, node: String?) =
        ChatEntity(name = name, nameKey = UserName.key(name), node = node, createdAt = now())

    // Messages -------------------------------------------------------------------------------

    suspend fun send(chatId: Long, text: String) {
        val clean = text.trim().take(MAX_TEXT).trimEnd { it.isWhitespace() || it.isHighSurrogate() }
        if (clean.isEmpty()) return
        val message = database.withTransaction {
            val chat = chats.get(chatId) ?: return@withTransaction null
            val message = MessageEntity(
                id = UUID.randomUUID().toString(),
                chatId = chatId,
                outgoing = true,
                text = clean,
                at = now(),
                state = MessageState.WAITING.code,
                sealed = chat.node != null,
                toNode = chat.node,
            )
            messages.insert(message)
            chats.setDraft(chatId, "")
            days.count(today(), sent = 1)
            chat.node?.let { phones.countSent(it) }
            message
        } ?: return
        _events.tryEmit(MeshEvent.Sent(chatId))
        dispatch(message)
    }

    private suspend fun dispatch(message: MessageEntity) {
        address(message)?.let { engine.send(it) }
    }

    /** A stored message the way the mesh takes it, encrypted when the key of the recipient is known. */
    private suspend fun address(message: MessageEntity): OutgoingMessage? {
        val chat = chats.get(message.chatId) ?: return null
        val phone = chat.node?.let { phones.get(it) }
        messages.setRecipient(message.id, phone?.node, sealed = phone != null)
        return OutgoingMessage(UUID.fromString(message.id), chat.name, phone?.publicKey, message.text, message.at)
    }

    private suspend fun sendWaiting(chatId: Long) = messages.undelivered(chatId).forEach { dispatch(it) }

    suspend fun deleteMessage(messageId: String) {
        engine.cancel(listOf(UUID.fromString(messageId)))
        messages.delete(messageId)
    }

    /** Null when the user leaves the chat. */
    fun setOpenChat(chatId: Long?) {
        openChat.value = chatId
        if (chatId != null) scope.launch { markRead(chatId) }
    }

    suspend fun markRead(chatId: Long) {
        alerts.clear(chatId)
        val unread = messages.unread(chatId)
        if (unread.isEmpty()) return
        messages.setSeen(unread.map { it.id }, now())
        val sender = NodeId.parse(chats.get(chatId)?.node) ?: return
        engine.markRead(unread.map { UUID.fromString(it.id) }, sender)
    }

    fun tellTyping(to: NodeId, active: Boolean) = engine.typing(to, active)

    // From the mesh --------------------------------------------------------------------------

    override suspend fun onMessage(message: IncomingMessage) {
        val node = message.fromNode.toString()
        var opened: Long? = null
        val chat = database.withTransaction {
            opened = hear(node, message.fromName, message.fromKey, message.writtenAt)
            val chat = chats.byNode(node)
                ?: newChat(message.fromName, node).let { it.copy(id = chats.insert(it)) }
            val inserted = messages.insert(
                MessageEntity(
                    id = message.id.toString(),
                    chatId = chat.id,
                    outgoing = false,
                    text = message.text,
                    at = message.writtenAt.coerceAtMost(now()),
                    state = MessageState.DELIVERED.code,
                    sealed = message.sealed,
                    path = message.path.joinToString("\n"),
                    deliveredAt = now(),
                ),
            )
            if (inserted == -1L) return@withTransaction null
            phones.countReceived(node)
            days.count(today(), received = 1)
            chat
        }
        opened?.let { scope.launch { sendWaiting(it) } }
        if (chat == null) return

        showTyping(message.fromNode, false)
        val inChat = openChat.value == chat.id
        val quiet = listOnScreen
        _events.tryEmit(MeshEvent.Received(chat.id, message.fromNode, seen = inChat || quiet))
        if (inChat) scope.launch { markRead(chat.id) }
        else alerts.show(chat, messages.unread(chat.id), settings.settings.first().previews, quiet)
    }

    override suspend fun onReceipt(receipt: IncomingReceipt): Boolean {
        val node = receipt.fromNode.toString()
        val rows = receipt.messageIds.mapNotNull { messages.get(it.toString()) }
        val genuine = rows.all { row ->
            row.outgoing && when (row.toNode) {
                node -> true
                // Written before anybody with that name was known. Whoever has the name may confirm it.
                null -> chats.get(row.chatId)?.let { UserName.same(it.name, receipt.fromName) } == true
                else -> false
            }
        }
        if (!genuine) return false

        val opened = database.withTransaction {
            rows.forEach { row ->
                when (receipt.kind) {
                    ReceiptKind.DELIVERED -> messages.markDelivered(row.id, receipt.path.joinToString("\n"), receipt.at)
                    ReceiptKind.READ -> messages.markRead(row.id, receipt.at)
                }
            }
            hear(node, receipt.fromName, receipt.fromKey, receipt.at)
        }
        opened?.let { scope.launch { sendWaiting(it) } }
        rows.forEach { _events.tryEmit(MeshEvent.Delivered(it.id, receipt.fromNode)) }
        return true
    }

    override suspend fun onHandedOver(messageId: UUID, peer: MeshPeer) = messages.markTravelling(messageId.toString())

    override suspend fun onCarrying(from: MeshPeer) {
        phones.countCarried(from.node.toString())
        days.count(today(), carried = 1)
        _events.tryEmit(MeshEvent.Carried(from.node))
    }

    override suspend fun onHeard(peer: MeshPeer): List<OutgoingMessage> {
        val opened = database.withTransaction { hear(peer.node.toString(), peer.name, peer.key.bytes, peer.heardAt) }
        return opened?.let { messages.undelivered(it) }.orEmpty().mapNotNull { address(it) }
    }

    /**
     * Remembers the phone and connects it with the chat it belongs to. Returns that chat when
     * messages in it were waiting for the key, so that they can be encrypted now.
     */
    private suspend fun hear(node: String, name: String, key: ByteArray, at: Long): Long? {
        val nameKey = UserName.key(name)
        phones.heard(node, name, nameKey, key, at)
        val bound = chats.byNode(node)
        val waiting = chats.byName(nameKey).filter { it.node == null }
        val chat = bound ?: waiting.firstOrNull() ?: return null
        if (chat.node != node || chat.name != name) chats.bind(chat.id, node, name, nameKey)
        waiting.filter { it.id != chat.id }.forEach {
            messages.move(it.id, chat.id)
            chats.delete(it.id)
        }
        return chat.id.takeIf { waiting.isNotEmpty() }
    }

    override fun onTyping(node: NodeId, active: Boolean) = showTyping(node, active)

    private fun showTyping(node: NodeId, active: Boolean) {
        synchronized(typingTimeouts) {
            typingTimeouts.remove(node)?.cancel()
            _typing.update { if (active) it + node else it - node }
            if (active) {
                typingTimeouts[node] = scope.launch {
                    delay(TYPING_TIMEOUT_MS)
                    _typing.update { it - node }
                }
            }
        }
    }

    override fun onError(error: Throwable) {
        Log.w("AirMeshMessenger", "Dropped something invalid", error)
    }

    private fun now() = System.currentTimeMillis()

    private fun today() = Instant.now().atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    companion object {
        /** Longest message in characters. Stays below the limit of a packet with every script. */
        const val MAX_TEXT = 4_000
        private const val TYPING_TIMEOUT_MS = 6_000L
    }
}
