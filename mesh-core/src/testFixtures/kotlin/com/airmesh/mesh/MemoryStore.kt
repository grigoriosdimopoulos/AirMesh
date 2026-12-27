package com.airmesh.mesh

import java.util.UUID

/** Stores packets encoded, so that every test also runs the codec. */
class MemoryStore : MeshStore {
    private class Row(val bytes: ByteArray, val since: Long, val own: Boolean)

    private val rows = LinkedHashMap<UUID, Row>()
    private val seen = HashMap<UUID, Long>()
    private val settled = HashMap<UUID, NodeId>()
    private val announces = HashMap<NodeId, Row>()

    fun messages() = rows.values.map { Packet.decode(it.bytes) }.filter { it.body is Body.Message }

    /** As if the app had ended before it could write down which packets it has seen. */
    fun forgetSeen() = seen.clear()

    override suspend fun hold(held: MeshStore.Held) {
        rows[held.packet.id] = held.row()
    }

    override suspend fun held(id: UUID) = rows[id]?.held()

    override suspend fun heldIds(): List<UUID> = rows.values.map { it.held() }
        .sortedWith(compareBy({ it.packet.body is Body.Message }, { it.since }))
        .map { it.packet.id }

    override suspend fun heldMessages(messageId: UUID) =
        rows.values.map { it.held() }.filter { (it.packet.body as? Body.Message)?.messageId == messageId }

    override suspend fun release(id: UUID) {
        rows.remove(id)
    }

    override suspend fun isSeen(id: UUID) = id in seen

    override suspend fun markSeen(id: UUID, until: Long) {
        seen[id] = until
    }

    override suspend fun settle(messageId: UUID, by: NodeId, until: Long) {
        settled[messageId] = by
    }

    override suspend fun settledBy(messageId: UUID) = settled[messageId]

    override suspend fun announces() = announces.values.map { it.held() }

    override suspend fun holdAnnounce(held: MeshStore.Held) {
        announces[held.packet.origin] = held.row()
    }

    override suspend fun sweep(now: Long, heldBefore: Long, maxForeign: Int) {
        seen.values.removeIf { it < now }
        rows.values.removeIf { it.since < heldBefore && !(it.own && Packet.decode(it.bytes).body is Body.Message) }
        val foreign = rows.filterValues { !it.own }.keys.toList()
        foreign.take((foreign.size - maxForeign).coerceAtLeast(0)).forEach(rows::remove)
    }

    private fun MeshStore.Held.row() = Row(packet.encode(), since, own)
    private fun Row.held() = MeshStore.Held(Packet.decode(bytes), since, own)
}
