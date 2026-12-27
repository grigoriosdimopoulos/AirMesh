package com.airmesh.mesh

import java.util.UUID

/** Builds and checks the signed and encrypted parts of packets for one [identity]. */
internal class PacketFactory(private val identity: Identity) {

    fun announce(name: String, now: Long): Packet =
        Packet(
            id = Packet.deriveId("announce", identity.address.key, name, now),
            origin = identity.node,
            originName = name,
            createdAt = now,
            body = Body.Announce(identity.card, identity.sign(announceFields(identity.card, name, now))),
        )

    /** Nobody on the way gets to see more than from which phone to which one it goes. */
    fun message(name: String, message: OutgoingMessage): Packet {
        val text = message.text.toByteArray(Charsets.UTF_8)
        require(text.size <= Packet.MAX_TEXT_BYTES) { "message of ${text.size} bytes" }
        val context = messageFields(message.id, name, message.writtenAt)
        return Packet(
            id = Packet.deriveId("message", message.id, identity.address.key, message.to.node),
            origin = identity.node,
            originName = name,
            createdAt = message.writtenAt,
            body = Body.Message(
                messageId = message.id,
                toNode = message.to.node,
                senderKey = identity.address.key,
                // With the entry of the sender, because whoever gets a message may answer it.
                content = identity.seal(message.to, message.id, context, identity.address.entry + text),
            ),
        )
    }

    /** What a message for this phone says, or null when it is forged, damaged or sealed without the entry. */
    fun read(packet: Packet, message: Body.Message): Letter? {
        if (NodeId.ofKey(message.senderKey) != packet.origin) return null
        val context = messageFields(message.messageId, packet.originName, packet.createdAt)
        val content = identity.open(message.senderKey, message.messageId, context, message.content)
        if (content == null || content.size < Address.ENTRY_BYTES) return null
        return Letter(
            from = Address(message.senderKey, content.copyOf(Address.ENTRY_BYTES)),
            text = content.decodeToString(startIndex = Address.ENTRY_BYTES),
        )
    }

    class Letter(val from: Address, val text: String)

    fun receipt(
        name: String,
        kind: ReceiptKind,
        messageIds: List<UUID>,
        toNode: NodeId,
        path: List<String>,
        now: Long,
    ): Packet =
        Packet(
            id = Packet.deriveId("receipt", kind, messageIds, identity.address.key),
            origin = identity.node,
            originName = name,
            createdAt = now,
            body = Body.Receipt(
                kind = kind,
                messageIds = messageIds,
                toNode = toNode,
                recipientKey = identity.address.key,
                path = path,
                signature = identity.sign(receiptFields(kind, messageIds, toNode, path)),
            ),
        )

    companion object {
        fun isGenuine(packet: Packet, announce: Body.Announce): Boolean =
            announce.card.node == packet.origin &&
                Identity.verify(
                    announce.card.key,
                    announceFields(announce.card, packet.originName, packet.createdAt),
                    announce.signature,
                )

        fun isGenuine(packet: Packet, receipt: Body.Receipt): Boolean =
            NodeId.ofKey(receipt.recipientKey) == packet.origin &&
                Identity.verify(
                    receipt.recipientKey,
                    receiptFields(receipt.kind, receipt.messageIds, receipt.toNode, receipt.path),
                    receipt.signature,
                )

        private fun announceFields(card: Card, name: String, createdAt: Long) =
            Packet.fields("airmesh announce v2", card.toBytes(), name, createdAt)

        private fun messageFields(id: UUID, fromName: String, createdAt: Long) =
            Packet.fields("airmesh message v2", id, fromName, createdAt)

        private fun receiptFields(kind: ReceiptKind, ids: List<UUID>, toNode: NodeId, path: List<String>) =
            Packet.fields("airmesh receipt v1", kind, ids, toNode, path.size, *path.toTypedArray())
    }
}
