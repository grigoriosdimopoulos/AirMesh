package com.airmesh.mesh

import java.util.UUID

/** Builds and checks the signed and encrypted parts of packets for one [identity]. */
internal class PacketFactory(private val identity: Identity) {

    fun announce(name: String, now: Long): Packet =
        Packet(
            id = Packet.deriveId("announce", identity.publicKey, name, now),
            origin = identity.node,
            originName = name,
            createdAt = now,
            body = Body.Announce(
                publicKey = identity.publicKey,
                signature = identity.sign(announceFields(identity.publicKey, name, now)),
            ),
        )

    fun message(name: String, message: OutgoingMessage): Packet {
        val text = message.text.toByteArray(Charsets.UTF_8)
        require(text.size <= Packet.MAX_TEXT_BYTES) { "message of ${text.size} bytes" }
        val recipient = message.toKey
        val toNode = recipient?.let(NodeId::ofKey)
        val body = if (recipient != null) {
            val context = messageFields(message.id, name, message.toName, message.writtenAt)
            Body.Message(
                messageId = message.id,
                toName = message.toName,
                toNode = toNode,
                senderKey = identity.publicKey,
                sealed = true,
                content = identity.seal(recipient, message.id, context, text),
                signature = ByteArray(0),
            )
        } else {
            val signed = messageFields(message.id, name, message.toName, message.writtenAt) + text
            Body.Message(
                messageId = message.id,
                toName = message.toName,
                toNode = null,
                senderKey = identity.publicKey,
                sealed = false,
                content = text,
                signature = identity.sign(signed),
            )
        }
        return Packet(
            id = Packet.deriveId("message", message.id, identity.publicKey, toNode),
            origin = identity.node,
            originName = name,
            createdAt = message.writtenAt,
            body = body,
        )
    }

    /** The text of a message addressed to this phone, or null when it is forged or damaged. */
    fun read(packet: Packet, message: Body.Message): String? {
        if (NodeId.ofKey(message.senderKey) != packet.origin) return null
        val context = messageFields(message.messageId, packet.originName, message.toName, packet.createdAt)
        val text = when {
            message.sealed -> identity.open(message.senderKey, message.messageId, context, message.content)
            Identity.verify(message.senderKey, context + message.content, message.signature) -> message.content
            else -> null
        }
        return text?.toString(Charsets.UTF_8)
    }

    fun receipt(
        name: String,
        kind: ReceiptKind,
        messageIds: List<UUID>,
        toNode: NodeId,
        path: List<String>,
        now: Long,
    ): Packet =
        Packet(
            id = Packet.deriveId("receipt", kind, messageIds, identity.publicKey),
            origin = identity.node,
            originName = name,
            createdAt = now,
            body = Body.Receipt(
                kind = kind,
                messageIds = messageIds,
                toNode = toNode,
                recipientKey = identity.publicKey,
                path = path,
                signature = identity.sign(receiptFields(kind, messageIds, toNode, path)),
            ),
        )

    companion object {
        fun isGenuine(packet: Packet, announce: Body.Announce): Boolean =
            NodeId.ofKey(announce.publicKey) == packet.origin &&
                Identity.verify(
                    announce.publicKey,
                    announceFields(announce.publicKey, packet.originName, packet.createdAt),
                    announce.signature,
                )

        fun isGenuine(packet: Packet, receipt: Body.Receipt): Boolean =
            NodeId.ofKey(receipt.recipientKey) == packet.origin &&
                Identity.verify(
                    receipt.recipientKey,
                    receiptFields(receipt.kind, receipt.messageIds, receipt.toNode, receipt.path),
                    receipt.signature,
                )

        private fun announceFields(key: ByteArray, name: String, createdAt: Long) =
            Packet.fields("airmesh announce v1", key, name, createdAt)

        private fun messageFields(id: UUID, fromName: String, toName: String, createdAt: Long) =
            Packet.fields("airmesh message v1", id, fromName, toName, createdAt)

        private fun receiptFields(kind: ReceiptKind, ids: List<UUID>, toNode: NodeId, path: List<String>) =
            Packet.fields("airmesh receipt v1", kind, ids, toNode, path.size, *path.toTypedArray())
    }
}
