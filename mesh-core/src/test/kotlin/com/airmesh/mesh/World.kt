package com.airmesh.mesh

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import java.util.UUID

/** Phones that meet and part, in virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class World(private val test: TestScope) {
    val phones = mutableListOf<Phone>()
    private val links = mutableMapOf<Set<Phone>, MutableList<Pair<SimLink, SimLink>>>()

    fun phone(name: String, clockSkewMs: Long = 0, store: MemoryStore = MemoryStore(), identity: Identity = Identity.generate()) =
        Phone(name, clockSkewMs, store, identity).also { phones += it }

    fun pass(ms: Long) {
        test.advanceTimeBy(ms)
        test.runCurrent()
    }

    fun connected(a: Phone, b: Phone) = links[setOf(a, b)].orEmpty().any { !it.first.closed }

    /** [breakAfter] cuts the connection once that many bytes went over it. */
    fun connect(a: Phone, b: Phone, chunk: Int = 180, latencyMs: Long = 15, breakAfter: Int = Int.MAX_VALUE) {
        val wire = Wire(breakAfter)
        val ab = SimLink(true, a, b, chunk, latencyMs, wire)
        val ba = SimLink(false, b, a, chunk, latencyMs, wire)
        ab.twin = ba
        ba.twin = ab
        links.getOrPut(setOf(a, b)) { mutableListOf() } += ab to ba
        a.engine.onLinkUp(ab)
        b.engine.onLinkUp(ba)
    }

    fun part(a: Phone, b: Phone) = links.remove(setOf(a, b)).orEmpty().forEach { it.first.breakDown() }

    fun partAll() = links.keys.toList().forEach { pair -> pair.toList().let { part(it[0], it[1]) } }

    class Wire(var budget: Int)

    inner class SimLink(
        override val outgoing: Boolean,
        private val from: Phone,
        private val to: Phone,
        private val chunk: Int,
        private val latencyMs: Long,
        private val wire: Wire,
    ) : MeshLink {
        lateinit var twin: SimLink
        var closed = false
        private val queue = Channel<Pair<ByteArray, (Boolean) -> Unit>>(Channel.UNLIMITED)
        private val writer: Job = test.backgroundScope.launch {
            for ((bytes, onDone) in queue) {
                var ok = true
                for (piece in bytes.asList().chunked(chunk)) {
                    delay(latencyMs)
                    wire.budget -= piece.size
                    if (wire.budget < 0) breakDown()
                    if (closed) {
                        ok = false
                        break
                    }
                    to.engine.onBytes(twin, piece.toByteArray())
                }
                onDone(ok)
            }
        }

        override fun send(bytes: ByteArray, onDone: (Boolean) -> Unit) {
            if (closed) onDone(false) else queue.trySend(bytes to onDone)
        }

        override fun close() = breakDown()

        fun breakDown() {
            if (closed) return
            closed = true
            twin.closed = true
            from.engine.onLinkDown(this)
            to.engine.onLinkDown(twin)
        }
    }

    inner class Phone(val name: String, skew: Long, val store: MemoryStore, val identity: Identity) : MeshListener {
        val inbox = mutableListOf<IncomingMessage>()
        val receipts = mutableListOf<IncomingReceipt>()
        val handedOver = mutableListOf<Pair<UUID, String>>()
        val known = mutableMapOf<String, MeshPeer>()
        val errors = mutableListOf<Throwable>()
        val sent = mutableMapOf<UUID, NodeId?>()
        var carried = 0
        var storageBroken = false
        var copies = 0
        var typingFrom: NodeId? = null

        private var slept = 0L
        private val clock: () -> Long = { 1_700_000_000_000 + test.currentTime + slept + skew }
        val engine = MeshEngine(store, this, MeshConfig(), clock, elapsed = { test.currentTime + slept })
        private val job = test.backgroundScope.launch { engine.run(identity, name) }

        val reachable get() = engine.peers.value.map { it.name }

        fun switchOff() = job.cancel()

        /** Standby: time goes by, but nothing on this phone runs. */
        fun sleep(ms: Long) {
            slept += ms
        }

        fun write(toName: String, text: String, sealFor: Phone? = null): UUID {
            val id = UUID.randomUUID()
            sent[id] = sealFor?.identity?.node
            val message = OutgoingMessage(id, toName, sealFor?.identity?.publicKey, text, clock())
            test.backgroundScope.launch { engine.send(message) }
            return id
        }

        fun rewrite(id: UUID, toName: String, text: String, sealFor: Phone) {
            sent[id] = sealFor.identity.node
            val message = OutgoingMessage(id, toName, sealFor.identity.publicKey, text, clock())
            test.backgroundScope.launch { engine.send(message) }
        }

        /** Makes the phone hand out a packet that its own app would never create. */
        fun plant(packet: Packet) {
            test.backgroundScope.launch { store.hold(MeshStore.Held(packet, clock(), own = true)) }
        }

        fun cancel(id: UUID) {
            test.backgroundScope.launch { engine.cancel(listOf(id)) }
        }

        fun read(message: IncomingMessage) {
            test.backgroundScope.launch { engine.markRead(listOf(message.id), message.fromNode) }
        }

        fun has(kind: ReceiptKind, id: UUID) = receipts.any { it.kind == kind && id in it.messageIds }

        override suspend fun onMessage(message: IncomingMessage) {
            if (storageBroken) throw IllegalStateException("disk full")
            if (inbox.any { it.id == message.id }) copies++ else inbox += message
        }

        override suspend fun onReceipt(receipt: IncomingReceipt): Boolean {
            val valid = receipt.messageIds.all { it in sent && (sent[it] == null || sent[it] == receipt.fromNode) }
            if (valid) receipts += receipt
            return valid
        }

        override suspend fun onHandedOver(messageId: UUID, peer: MeshPeer) {
            handedOver += messageId to peer.name
        }

        override suspend fun onCarrying(from: MeshPeer) {
            carried++
        }

        override suspend fun onHeard(peer: MeshPeer) {
            known[peer.name] = peer
        }

        override fun onTyping(node: NodeId, active: Boolean) {
            typingFrom = if (active) node else null
        }

        override fun onError(error: Throwable) {
            errors += error
        }

        override fun toString() = name
    }
}

/** Stores packets encoded, so that every test also runs the codec. */
class MemoryStore : MeshStore {
    private class Row(val bytes: ByteArray, val since: Long, val own: Boolean)

    private val rows = LinkedHashMap<UUID, Row>()
    private val seen = HashMap<UUID, Long>()
    private val settled = HashMap<UUID, NodeId>()
    private val announces = HashMap<NodeId, Row>()

    fun messages() = rows.values.map { Packet.decode(it.bytes) }.filter { it.body is Body.Message }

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
