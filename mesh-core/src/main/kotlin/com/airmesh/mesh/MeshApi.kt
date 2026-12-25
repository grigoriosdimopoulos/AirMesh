package com.airmesh.mesh

import java.util.UUID

/** One live connection to another phone. Bytes arrive in order or the link goes down. */
interface MeshLink {
    /** True when this phone opened the connection. */
    val outgoing: Boolean

    /** Queues [bytes]. [onDone] reports whether all of them were handed to the other phone. */
    fun send(bytes: ByteArray, onDone: (Boolean) -> Unit = {})

    fun close()
}

/** A phone that is part of the mesh right now. */
data class MeshPeer(
    val node: NodeId,
    val name: String,
    val key: PublicKeyBytes,
    /** Connected to this phone directly. */
    val linked: Boolean,
    /** Names of the phones between this one and the peer, nearest to the peer first. */
    val via: List<String>,
    val heardAt: Long,
) {
    val hops: Int get() = via.size + 1
}

/** Public key with value equality, so that it can live in data classes. */
class PublicKeyBytes(val bytes: ByteArray) {
    override fun equals(other: Any?) = other is PublicKeyBytes && other.bytes.contentEquals(bytes)
    override fun hashCode() = bytes.contentHashCode()
}

class OutgoingMessage(
    val id: UUID,
    val toName: String,
    /** Encrypts the message for the owner of this key. Null when the recipient has never been heard. */
    val toKey: ByteArray?,
    val text: String,
    val writtenAt: Long,
)

class IncomingMessage(
    val id: UUID,
    val fromNode: NodeId,
    val fromName: String,
    val fromKey: ByteArray,
    val text: String,
    /** When it was written, translated to the clock of this phone. */
    val writtenAt: Long,
    val sealed: Boolean,
    /** Names of the phones that carried it here, in order. Empty when it came directly. */
    val path: List<String>,
)

class IncomingReceipt(
    val kind: ReceiptKind,
    val messageIds: List<UUID>,
    val fromNode: NodeId,
    val fromName: String,
    val fromKey: ByteArray,
    /** Names of the phones that carried the message to its recipient, in order. */
    val path: List<String>,
    val at: Long,
)

/** Called by the engine one event at a time, in order. */
interface MeshListener {
    /**
     * Has to store the message before it returns, because the sender is told right after. Called
     * again for the same id when the app was interrupted in between, which must be ignored.
     */
    suspend fun onMessage(message: IncomingMessage)

    /** Returns false when the messages were never sent to that phone, which discards the receipt. */
    suspend fun onReceipt(receipt: IncomingReceipt): Boolean

    /** One of our own messages left this phone towards [peer]. */
    suspend fun onHandedOver(messageId: UUID, peer: MeshPeer)

    /** This phone took a message of somebody else on board, received from [from]. */
    suspend fun onCarrying(from: MeshPeer)

    /**
     * A phone announced itself, for the first time or again. Returns the messages that have been
     * waiting for its key. They are sealed before anything else is said to that phone.
     */
    suspend fun onHeard(peer: MeshPeer): List<OutgoingMessage>

    fun onTyping(node: NodeId, active: Boolean)

    fun onError(error: Throwable)
}

/** Packets waiting for a phone to pass them to. Has to survive a restart. */
interface MeshStore {
    class Held(val packet: Packet, val since: Long, val own: Boolean)

    /** Adds the packet, or replaces the one with the same id. */
    suspend fun hold(held: Held)
    suspend fun held(id: UUID): Held?

    /** Ids of all held receipts and messages in the order they should be offered. */
    suspend fun heldIds(): List<UUID>

    /** Held packets that contain the chat message [messageId]. */
    suspend fun heldMessages(messageId: UUID): List<Held>
    suspend fun release(id: UUID)

    suspend fun isSeen(id: UUID): Boolean
    suspend fun markSeen(id: UUID, until: Long)

    /** Records that [messageId] reached the phone [by]. */
    suspend fun settle(messageId: UUID, by: NodeId, until: Long)
    suspend fun settledBy(messageId: UUID): NodeId?

    /** Latest announcement of every phone heard, to pass on to phones met later. */
    suspend fun announces(): List<Held>
    suspend fun holdAnnounce(held: Held)

    /**
     * Drops records that are past their time and everything held since before [heldBefore]
     * except own messages, then the oldest packets of others beyond [maxForeign].
     */
    suspend fun sweep(now: Long, heldBefore: Long, maxForeign: Int)
}

class MeshConfig(
    val tickMs: Long = 5_000,
    /** How often a phone repeats that it is there while it has connections. */
    val announceEveryMs: Long = 60_000,
    /** A phone that was not heard for this long is no longer shown as reachable. */
    val presenceMs: Long = 170_000,
    /** How long the news that somebody is gone may take to get around. */
    val spreadMs: Long = 2_000,
    /** How often two connected phones compare what they hold, to repair anything that got lost. */
    val reconcileEveryMs: Long = 45_000,
    val helloTimeoutMs: Long = 20_000,
    val silenceTimeoutMs: Long = 200_000,
    /** How long a phone carries packets of others. */
    val carryMs: Long = 7 * DAY,
    val rememberMs: Long = 30 * DAY,
    val maxCarried: Int = 2_000,
) {
    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
