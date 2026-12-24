package com.airmesh.mesh

import java.security.MessageDigest
import java.util.UUID

enum class ReceiptKind(internal val code: Int) {
    DELIVERED(1),
    READ(2);

    internal companion object {
        fun of(code: Int) = entries.firstOrNull { it.code == code }
            ?: throw MalformedException("receipt kind $code")
    }
}

/** The part of a [Packet] that never changes on its way through the mesh. */
sealed interface Body {

    /**
     * A chat message. [content] is AES-GCM ciphertext when [sealed]; otherwise it is the text
     * itself, protected against tampering by [signature] but readable by whoever carries it.
     */
    class Message(
        val messageId: UUID,
        val toName: String,
        val toNode: NodeId?,
        val senderKey: ByteArray,
        val sealed: Boolean,
        val content: ByteArray,
        val signature: ByteArray,
    ) : Body

    /**
     * Tells the sender of [messageIds] that they arrived, or were read. Signed by the recipient,
     * so phones on the way can check it before they stop carrying those messages.
     */
    class Receipt(
        val kind: ReceiptKind,
        val messageIds: List<UUID>,
        val toNode: NodeId,
        val recipientKey: ByteArray,
        /** Phones that carried the message to its recipient, in order. */
        val path: List<String>,
        val signature: ByteArray,
    ) : Body

    /** "I am here, this is my name and my key", signed with that key. */
    class Announce(
        val publicKey: ByteArray,
        val signature: ByteArray,
    ) : Body
}

/**
 * The unit that hops from phone to phone.
 *
 * [ttl], [ageMs] and [route] are updated by every phone that passes the packet on. Age is
 * counted by the phones that hold the packet instead of being derived from a timestamp,
 * because phones without internet cannot be trusted to agree on the time.
 */
class Packet(
    val id: UUID,
    val origin: NodeId,
    val originName: String,
    /** Clock of the phone that created the packet. Only comparable with other packets of that phone. */
    val createdAt: Long,
    val body: Body,
    val ttl: Int = DEFAULT_TTL,
    val ageMs: Long = 0,
    /** Names of the phones that carried the packet so far, in order. */
    val route: List<String> = emptyList(),
) {
    fun aged(byMs: Long): Packet =
        if (byMs <= 0) this else Packet(id, origin, originName, createdAt, body, ttl, ageMs + byMs, route)

    fun hop(via: String): Packet =
        Packet(id, origin, originName, createdAt, body, ttl - 1, ageMs, (route + via).takeLast(MAX_ROUTE))

    fun encode(): ByteArray {
        val out = ByteWriter()
            .u8(VERSION)
            .u8(typeCode())
            .u8(ttl)
            .uuid(id)
            .node(origin)
            .text(originName)
            .i64(createdAt)
            .i64(ageMs)
            .names(route)
        when (body) {
            is Body.Message -> out
                .uuid(body.messageId)
                .text(body.toName)
                .node(body.toNode ?: NO_NODE)
                .blob(body.senderKey)
                .u8(if (body.sealed) 1 else 0)
                .blob(body.content)
                .blob(body.signature)
            is Body.Receipt -> {
                out.u8(body.kind.code).u8(body.messageIds.size)
                body.messageIds.forEach(out::uuid)
                out.node(body.toNode).blob(body.recipientKey).names(body.path).blob(body.signature)
            }
            is Body.Announce -> out.blob(body.publicKey).blob(body.signature)
        }
        return out.toByteArray()
    }

    private fun typeCode() = when (body) {
        is Body.Message -> MESSAGE
        is Body.Receipt -> RECEIPT
        is Body.Announce -> ANNOUNCE
    }

    override fun equals(other: Any?): Boolean = other is Packet && other.id == id
    override fun hashCode(): Int = id.hashCode()
    override fun toString(): String = "${body::class.simpleName}($id from $originName, ttl=$ttl, route=$route)"

    companion object {
        const val DEFAULT_TTL = 10
        const val MAX_ROUTE = 16
        const val MAX_RECEIPT_IDS = 100

        /** Longest text in UTF-8 bytes. Fits any 4000 character message in Greek or Latin. */
        const val MAX_TEXT_BYTES = 16_000

        private const val VERSION = 1
        private const val MESSAGE = 1
        private const val RECEIPT = 2
        private const val ANNOUNCE = 3
        private const val MAX_KEY = 128
        private const val MAX_SIGNATURE = 128
        private val NO_NODE = NodeId(0)

        fun decode(bytes: ByteArray): Packet {
            val input = ByteReader(bytes)
            val version = input.u8()
            if (version != VERSION) throw MalformedException("packet version $version")
            val type = input.u8()
            val ttl = input.u8()
            val id = input.uuid()
            val origin = input.node()
            val originName = input.text(UserName.MAX_BYTES)
            val createdAt = input.i64()
            val ageMs = input.i64().coerceAtLeast(0)
            val route = input.names()
            val body = when (type) {
                MESSAGE -> Body.Message(
                    messageId = input.uuid(),
                    toName = input.text(UserName.MAX_BYTES),
                    toNode = input.node().takeIf { it != NO_NODE },
                    senderKey = input.blob(MAX_KEY),
                    sealed = input.u8() == 1,
                    content = input.blob(MAX_TEXT_BYTES + 64),
                    signature = input.blob(MAX_SIGNATURE),
                )
                RECEIPT -> Body.Receipt(
                    kind = ReceiptKind.of(input.u8()),
                    messageIds = List(input.u8()) { input.uuid() },
                    toNode = input.node(),
                    recipientKey = input.blob(MAX_KEY),
                    path = input.names(),
                    signature = input.blob(MAX_SIGNATURE),
                )
                ANNOUNCE -> Body.Announce(input.blob(MAX_KEY), input.blob(MAX_SIGNATURE))
                else -> throw MalformedException("packet type $type")
            }
            return Packet(id, origin, originName, createdAt, body, ttl, ageMs, route)
        }

        /**
         * Ids are derived from what the packet says, so sending the same thing twice (a retry, a
         * second receipt for the same message) yields the same id and the mesh drops the copy.
         */
        internal fun deriveId(vararg parts: Any?): UUID =
            ByteReader(MessageDigest.getInstance("SHA-256").digest(fields(*parts))).uuid()

        /** Unambiguous concatenation: every part is preceded by its length. */
        internal fun fields(vararg parts: Any?): ByteArray {
            val out = ByteWriter()
            parts.forEach { part ->
                val bytes = if (part is ByteArray) part else part.toString().toByteArray(Charsets.UTF_8)
                out.i32(bytes.size).raw(bytes)
            }
            return out.toByteArray()
        }

        private fun ByteWriter.names(names: List<String>) = apply {
            u8(names.size)
            names.forEach { text(it) }
        }

        private fun ByteReader.names(): List<String> {
            val count = u8()
            if (count > MAX_ROUTE) throw MalformedException("route of $count")
            return List(count) { text(UserName.MAX_BYTES) }
        }
    }
}
