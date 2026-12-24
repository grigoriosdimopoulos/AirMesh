package com.airmesh.mesh

import com.airmesh.data.AnnounceEntity
import com.airmesh.data.PacketDao
import com.airmesh.data.PacketEntity
import com.airmesh.data.SeenEntity
import com.airmesh.data.SettledEntity
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomMeshStore @Inject constructor(private val packets: PacketDao) : MeshStore {

    override suspend fun hold(held: MeshStore.Held) = packets.hold(
        PacketEntity(
            id = held.packet.id.toString(),
            messageId = (held.packet.body as? Body.Message)?.messageId?.toString(),
            own = held.own,
            since = held.since,
            bytes = held.packet.encode(),
        ),
    )

    override suspend fun held(id: UUID): MeshStore.Held? = packets.get(id.toString())?.toHeld()

    override suspend fun heldIds(): List<UUID> = packets.ids().map(UUID::fromString)

    override suspend fun heldMessages(messageId: UUID): List<MeshStore.Held> =
        packets.forMessage(messageId.toString()).map { it.toHeld() }

    override suspend fun release(id: UUID) = packets.release(id.toString())

    override suspend fun isSeen(id: UUID): Boolean = packets.isSeen(id.toString())

    override suspend fun markSeen(id: UUID, until: Long) = packets.markSeen(SeenEntity(id.toString(), until))

    override suspend fun settle(messageId: UUID, by: NodeId, until: Long) =
        packets.settle(SettledEntity(messageId.toString(), by.toString(), until))

    override suspend fun settledBy(messageId: UUID): NodeId? =
        packets.settledBy(messageId.toString())?.let(NodeId::parse)

    override suspend fun announces(): List<MeshStore.Held> =
        packets.announces().map { MeshStore.Held(Packet.decode(it.bytes), it.since, own = false) }

    override suspend fun holdAnnounce(held: MeshStore.Held) =
        packets.holdAnnounce(AnnounceEntity(held.packet.origin.toString(), held.since, held.packet.encode()))

    override suspend fun sweep(now: Long, heldBefore: Long, maxForeign: Int) =
        packets.sweep(now, heldBefore, maxForeign)

    private fun PacketEntity.toHeld() = MeshStore.Held(Packet.decode(bytes), since, own)
}
