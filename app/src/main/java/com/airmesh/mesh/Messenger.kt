package com.airmesh.mesh

import android.os.SystemClock
import android.util.Log
import androidx.room.withTransaction
import com.airmesh.agents.Parcel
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** Something that just happened in the mesh, for the animations to pick up. */
sealed interface MeshEvent {
    data class Sent(val chatId: Long) : MeshEvent
    /** [seen] when it appeared on the screen right away, so that there was no need for a notification. */
    data class Received(val chatId: Long, val from: NodeId, val seen: Boolean) : MeshEvent
    data class Delivered(val messageId: String, val by: NodeId) : MeshEvent
    data class Carried(val from: NodeId) : MeshEvent
}

/** Takes what the agents of other phones send, which travels as messages that are not meant for people. */
interface ParcelDesk {
    /** Has to keep what follows from it before it returns, like [MeshListener.onMessage]. */
    suspend fun receive(from: Address, fromName: String, parcel: Parcel)

    /** Something left this phone that may have been a parcel. */
    suspend fun handedOver(id: UUID)

    /** Something reached its recipient that may have been a parcel. */
    suspend fun arrived(id: UUID)
}

/** To whom a public key belongs, as far as this phone knows. */
sealed interface KeyOwner {
    data object Myself : KeyOwner

    data class Somebody(val node: NodeId, val name: String) : KeyOwner

    /** Has not been heard yet. */
    data object Unknown : KeyOwner
}

/**
 * Turns user actions into packets and packets into chats, for the account whose [identity] it has.
 *
 * The [MeshEngine] calls the listener methods from its own queue and waits for them. They must
 * not wait for the engine in turn, so whatever needs it again is launched separately.
 */
class Messenger(
    private val database: AirMeshDatabase,
    private val identity: Identity,
    private val settings: SettingsStore,
    private val alerts: MessageAlerts,
    private val scope: CoroutineScope,
) : MeshListener {

    private val chats = database.chats()
    private val messages = database.messages()
    private val phones = database.phones()
    private val days = database.days()

    private val engine = MeshEngine(RoomMeshStore(database.packets()), this, elapsed = SystemClock::elapsedRealtime)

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

    /** Where the parcels of agents go. Without one they are dropped, and never shown as messages. */
    @Volatile var desk: ParcelDesk? = null

    val links = object : LinkEvents {
        override fun onUp(link: MeshLink) = engine.onLinkUp(link)
        override fun onBytes(link: MeshLink, bytes: ByteArray) = engine.onBytes(link, bytes)
        override fun onDown(link: MeshLink) = engine.onLinkDown(link)
    }

    /** Runs for as long as somebody is logged in. */
    suspend fun run(name: String): Unit = coroutineScope {
        launch { messages.undelivered().forEach { dispatch(it) } }
        engine.run(identity, name)
    }

    // People ---------------------------------------------------------------------------------

    suspend fun ownerOf(code: PublicCode): KeyOwner {
        if (code == identity.address.code) return KeyOwner.Myself
        val phone = phones.all().firstOrNull { it.card.open(code) != null } ?: return KeyOwner.Unknown
        return KeyOwner.Somebody(phone.card.node, phone.name)
    }

    /** Null as long as nobody has entered their public key and they have not written either. */
    suspend fun chatWith(node: NodeId): Long? = chats.byNode(node.toString())?.id

    /**
     * The chat with the owner of [code]. Somebody who has not been heard yet goes by [name] until then.
     * A chat with the same person from the time before public keys goes on.
     */
    suspend fun chatWith(code: PublicCode, name: String?): Long {
        val id = database.withTransaction {
            val fallback = name?.let(UserName::clean) ?: code.toString().substringBefore(' ')
            val new = keyed(ChatEntity(name = fallback, nameKey = UserName.key(fallback), createdAt = now()), code)
            val earlier = sameOwner(new) ?: chats.withoutKey(new.nameKey) ?: return@withTransaction chats.insert(new)
            chats.update(keyed(earlier, code))
            earlier.id
        }
        sendWaiting(id)
        return id
    }

    /** Gives a chat the public key of the other one, or notes that the user has it from them. */
    suspend fun unlock(chatId: Long, code: PublicCode) {
        database.withTransaction {
            val chat = keyed(chats.get(chatId) ?: return@withTransaction, code)
            // They have already written since then. That chat and this one are the same.
            sameOwner(chat)?.takeIf { it.id != chatId }?.let { other ->
                messages.move(other.id, chatId)
                chats.delete(other.id)
                alerts.forget(other.id)
            }
            chats.update(chat)
        }
        sendWaiting(chatId)
    }

    private suspend fun sameOwner(chat: ChatEntity): ChatEntity? =
        chat.code?.let { chats.byCode(it) } ?: chat.node?.let { chats.byNode(it) }

    private suspend fun keyed(chat: ChatEntity, code: PublicCode): ChatEntity {
        val keyed = chat.copy(code = code.value, confirmed = true)
        return phones.all().firstNotNullOfOrNull { keyed.boundTo(it.name, it.card) } ?: keyed
    }

    /** The same chat with everything one needs to write, or null when the card is not the one of its owner. */
    private fun ChatEntity.boundTo(name: String, card: Card): ChatEntity? {
        val address = code?.let(PublicCode::of)?.let(card::open) ?: return null
        return copy(name = name, nameKey = UserName.key(name), address = address, node = address.node.toString())
    }

    // Chats ----------------------------------------------------------------------------------

    suspend fun saveDraft(chatId: Long, draft: String) = chats.setDraft(chatId, draft)

    suspend fun deleteChat(chatId: Long) {
        engine.cancel(messages.openIds(chatId).map(UUID::fromString))
        chats.delete(chatId)
        alerts.forget(chatId)
    }

    // Messages -------------------------------------------------------------------------------

    suspend fun send(chatId: Long, text: String) {
        // What nobody can see is not part of a message, and one of those marks the parcels of agents.
        val visible = text.filterNot { it.isISOControl() && it != '\n' && it != '\t' }
        val clean = visible.trim().take(MAX_TEXT).trimEnd { it.isWhitespace() || it.isHighSurrogate() }
        if (clean.isEmpty()) return
        val message = database.withTransaction {
            // Without a public key there is nobody to write to.
            val chat = chats.get(chatId)?.takeIf { it.code != null } ?: return@withTransaction null
            val message = MessageEntity(
                id = UUID.randomUUID().toString(),
                chatId = chatId,
                outgoing = true,
                text = clean,
                at = now(),
                state = MessageState.WAITING.code,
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

    /** Somebody who has not been heard yet gets the message as soon as they are, see [hear]. */
    private suspend fun dispatch(message: MessageEntity) {
        val address = chats.get(message.chatId)?.address ?: return
        engine.send(message.to(address))
    }

    private suspend fun sendWaiting(chatId: Long) = messages.undelivered(chatId).forEach { dispatch(it) }

    private fun MessageEntity.to(address: Address) = OutgoingMessage(UUID.fromString(id), address, text, at)

    /** Sends something for an agent, which the mesh carries like a message. */
    suspend fun post(id: UUID, to: Address, text: String, at: Long) = engine.send(OutgoingMessage(id, to, text, at))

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
        val parcel = Parcel.read(message.text)
        if (parcel != null) {
            val waiting = database.withTransaction { hear(message.fromName, Card.of(message.from), message.writtenAt) }
            waiting?.let { scope.launch { sendWaiting(it) } }
            desk?.receive(message.from, message.fromName, parcel)
            return
        }
        val node = message.from.node.toString()
        var waiting: Long? = null
        val chat = database.withTransaction {
            waiting = hear(message.fromName, Card.of(message.from), message.writtenAt)
            val chat = chats.byNode(node) ?: ChatEntity(
                name = message.fromName,
                nameKey = UserName.key(message.fromName),
                code = message.from.code.value,
                address = message.from,
                node = node,
                createdAt = now(),
            ).let { it.copy(id = chats.insert(it)) }
            val inserted = messages.insert(
                MessageEntity(
                    id = message.id.toString(),
                    chatId = chat.id,
                    outgoing = false,
                    text = message.text,
                    at = message.writtenAt.coerceAtMost(now()),
                    state = MessageState.DELIVERED.code,
                    path = message.path.joinToString("\n"),
                    deliveredAt = now(),
                ),
            )
            if (inserted == -1L) return@withTransaction null
            phones.countReceived(node)
            days.count(today(), received = 1)
            chat
        }
        waiting?.let { scope.launch { sendWaiting(it) } }
        if (chat == null) return

        showTyping(message.from.node, false)
        val inChat = openChat.value == chat.id
        val quiet = listOnScreen
        _events.tryEmit(MeshEvent.Received(chat.id, message.from.node, seen = inChat || quiet))
        if (inChat) scope.launch { markRead(chat.id) }
        else alerts.show(chat, messages.unread(chat.id), settings.settings.first().previews, quiet)
    }

    override suspend fun onReceipt(receipt: IncomingReceipt): Boolean {
        val node = receipt.fromNode.toString()
        val rows = receipt.messageIds.mapNotNull { messages.get(it.toString()) }
        if (rows.any { !it.outgoing || chats.get(it.chatId)?.node != node }) return false
        database.withTransaction {
            rows.forEach { row ->
                when (receipt.kind) {
                    ReceiptKind.DELIVERED -> messages.markDelivered(row.id, receipt.path.joinToString("\n"), receipt.at)
                    ReceiptKind.READ -> messages.markRead(row.id, receipt.at)
                }
            }
            phones.touch(node, receipt.at)
        }
        rows.forEach { _events.tryEmit(MeshEvent.Delivered(it.id, receipt.fromNode)) }
        // Whatever is not a message of the user may be a parcel of their agent.
        if (receipt.kind == ReceiptKind.DELIVERED) {
            val known = rows.mapTo(HashSet()) { it.id }
            receipt.messageIds.filter { it.toString() !in known }.forEach { desk?.arrived(it) }
        }
        return true
    }

    override suspend fun onHandedOver(messageId: UUID, peer: MeshPeer) {
        if (messages.get(messageId.toString()) != null) messages.markTravelling(messageId.toString()) else desk?.handedOver(messageId)
    }

    override suspend fun onCarrying(from: MeshPeer) {
        phones.countCarried(from.node.toString())
        days.count(today(), carried = 1)
        _events.tryEmit(MeshEvent.Carried(from.node))
    }

    override suspend fun onHeard(peer: MeshPeer): List<OutgoingMessage> {
        val chat = database.withTransaction { hear(peer.name, peer.card, peer.heardAt) } ?: return emptyList()
        val address = chats.get(chat)?.address ?: return emptyList()
        return messages.undelivered(chat).map { it.to(address) }
    }

    /**
     * Remembers the phone. Returns the chat that was waiting for its card, if there is one: only now
     * can the messages in it be sent.
     */
    private suspend fun hear(name: String, card: Card, at: Long): Long? {
        val node = card.node.toString()
        val nameKey = UserName.key(name)
        phones.heard(node, name, nameKey, card, at)
        val known = chats.byNode(node)
        if (known != null) {
            if (known.name != name) chats.update(known.copy(name = name, nameKey = nameKey))
            return null
        }
        val chat = chats.waiting().firstNotNullOfOrNull { it.boundTo(name, card) } ?: return null
        chats.update(chat)
        return chat.id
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
