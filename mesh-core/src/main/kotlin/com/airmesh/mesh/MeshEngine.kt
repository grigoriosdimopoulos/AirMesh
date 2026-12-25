package com.airmesh.mesh

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.random.Random

/**
 * Store-and-forward routing between phones that meet each other over Bluetooth.
 *
 * Every phone keeps the packets it could still pass on. Two phones that connect tell each
 * other what they hold and fetch what they are missing, so a message travels as people move
 * around, even when sender and recipient are never in range at the same time. A receipt signed
 * by the recipient takes the same way back and lets everybody drop their copy.
 *
 * All state is confined to one coroutine: calls from outside are queued and run in order.
 */
class MeshEngine(
    private val store: MeshStore,
    private val listener: MeshListener,
    private val config: MeshConfig = MeshConfig(),
    /** Time of day, for anything that is stored or shown. */
    private val clock: () -> Long = System::currentTimeMillis,
    /** Never jumps, unlike the time of day. For timeouts. */
    private val elapsed: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private class Connection(val link: MeshLink, var openedAt: Long) {
        val decoder = FrameDecoder()

        /** Packets the phone on the other side is known to have. */
        val has = RecentIds(4_000)

        /** Whom the phone on the other side has lost, and when it said so. */
        val misses = HashMap<NodeId, Long>()
        var peer: MeshPeer? = null

        /** Which run of the app is on the other side. */
        var run = 0L
        var heardAt = openedAt
        var comparedAt = 0L
    }

    /** The latest announcement of a phone. */
    private class Heard(
        val held: MeshStore.Held,
        val peer: MeshPeer,
        val at: Long,
        /** Which of the connected phones it came from. That is the phone itself when there is nobody in between. */
        var source: NodeId?,
        var reachable: Boolean,
        var lostAt: Long? = null,
    )

    private val commands = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val connections = LinkedHashMap<MeshLink, Connection>()
    private val heard = HashMap<NodeId, Heard>()
    private val recent = RecentIds(20_000)

    private val run = Random.nextLong()
    private lateinit var identity: Identity
    private lateinit var packets: PacketFactory
    private var name = ""
    private var ownAnnounce: Packet? = null
    private var announcedAt = 0L
    private var tickedAt = 0L
    private var sweptAt = Long.MIN_VALUE

    private val _peers = MutableStateFlow<List<MeshPeer>>(emptyList())

    /** Phones that can be reached right now, directly connected ones first. */
    val peers: StateFlow<List<MeshPeer>> = _peers.asStateFlow()

    /** Runs the engine until the calling coroutine is cancelled. */
    suspend fun run(identity: Identity, name: String): Unit = coroutineScope {
        this@MeshEngine.identity = identity
        packets = PacketFactory(identity)
        this@MeshEngine.name = name
        restoreAnnounces()
        tickedAt = elapsed()
        launch {
            while (isActive) {
                delay(config.tickMs)
                commands.send(::tick)
            }
        }
        for (command in commands) {
            try {
                command()
            } catch (e: Exception) {
                ensureActive()
                listener.onError(e)
            }
        }
    }

    // Calls from outside ---------------------------------------------------------------------

    fun onLinkUp(link: MeshLink) = post {
        val connection = Connection(link, elapsed())
        connections[link] = connection
        connection.send(Frame.Hello(run, currentAnnounce()))
    }

    fun onBytes(link: MeshLink, bytes: ByteArray) = post {
        val connection = connections[link] ?: return@post
        connection.heardAt = elapsed()
        try {
            connection.decoder.feed(bytes).forEach { frame ->
                if (link in connections) receive(connection, frame)
            }
        } catch (e: MalformedException) {
            listener.onError(e)
            drop(connection)
        }
    }

    fun onLinkDown(link: MeshLink) = post {
        connections.remove(link)?.let { gone(it) }
    }

    fun rename(newName: String) = post {
        if (newName != name) {
            name = newName
            announceAgain()
        }
    }

    /**
     * Puts a message on its way. Sending the same message again replaces the earlier packet,
     * which is how a message is encrypted anew once the recipient's key becomes known.
     */
    suspend fun send(message: OutgoingMessage) = ask { sendOwn(message) }

    suspend fun markRead(messageIds: List<UUID>, sender: NodeId) = ask {
        messageIds.chunked(Packet.MAX_RECEIPT_IDS).forEach { ids ->
            sendOwn(packets.receipt(name, ReceiptKind.READ, ids, sender, path = emptyList(), clock()), clock())
        }
    }

    /** Stops offering a message. Copies other phones already carry are beyond reach. */
    suspend fun cancel(messageIds: List<UUID>) = ask {
        messageIds.forEach { id ->
            store.heldMessages(id).filter { it.own }.forEach { store.release(it.packet.id) }
        }
    }

    fun typing(to: NodeId, active: Boolean) = post {
        connections.values.firstOrNull { it.peer?.node == to }?.send(Frame.Typing(active))
    }

    /** Says goodbye to everybody, for when the radio is about to be switched off. */
    fun closeAll() = post { connections.values.toList().forEach { drop(it) } }

    private fun post(command: suspend () -> Unit) {
        commands.trySend(command)
    }

    private suspend fun <T> ask(command: suspend () -> T): T {
        val reply = CompletableDeferred<T>()
        commands.send {
            try {
                reply.complete(command())
            } catch (e: Exception) {
                reply.completeExceptionally(e)
                if (e is CancellationException) throw e
            }
        }
        return reply.await()
    }

    // Frames from one connection -------------------------------------------------------------

    private suspend fun receive(from: Connection, frame: Frame) {
        if (from.peer == null && frame !is Frame.Hello) throw MalformedException("no hello before $frame")
        when (frame) {
            is Frame.Hello -> receiveHello(from, frame.run, frame.announce)
            is Frame.Offer -> {
                frame.ids.forEach(from.has::add)
                // Somebody this phone has just lost may still be there for the other one.
                val lost = heard.values.filter { !it.reachable && isRecent(it) }.mapTo(HashSet()) { it.held.packet.id }
                val missing = frame.ids.filter { it in lost || !isSeen(it) }
                if (missing.isNotEmpty()) from.send(Frame.Want(missing))
            }
            is Frame.Want -> frame.ids.forEach { id ->
                val held = heard.values.firstOrNull { it.held.packet.id == id }?.held ?: store.held(id)
                if (held != null) {
                    from.has.add(id)
                    transmit(from, held)
                }
            }
            is Frame.Data -> receivePacket(from, frame.packet)
            is Frame.Typing -> from.peer?.let { listener.onTyping(it.node, frame.active) }
            is Frame.Lost -> {
                from.peer?.let { lose(frame.nodes, source = it.node) }
                frame.nodes.forEach { from.misses[it] = elapsed() }
                offerDetours(from)
                refreshPeers()
            }
            Frame.Bye -> {
                connections.remove(from.link)
                from.link.close()
                gone(from)
            }
        }
    }

    private suspend fun receiveHello(from: Connection, run: Long, packet: Packet) {
        val announce = packet.body as? Body.Announce ?: throw MalformedException("hello without announcement")
        val peerName = UserName.clean(packet.originName) ?: throw MalformedException("hello without name")
        if (!PacketFactory.isGenuine(packet, announce)) throw MalformedException("hello with a bad signature")
        if (packet.origin == identity.node) return drop(from)

        val peer = MeshPeer(packet.origin, peerName, PublicKeyBytes(announce.publicKey), true, emptyList(), clock())
        from.peer = peer
        from.run = run
        val twin = connections.values.firstOrNull { it !== from && it.peer?.node == peer.node }
        if (twin != null) {
            val extra = if (isBetter(from, twin)) twin else from
            drop(extra)
            if (extra === from) {
                // Which also shows whether the other one still works.
                twin.comparedAt = 0
                return compare(twin)
            }
            // Whatever it said last over the old connection may not have arrived.
            lose(heard.keys.toList(), source = peer.node)
        }
        receiveAnnounce(from, packet, announce)
        compare(from)
        refreshPeers()
    }

    /**
     * Both phones may connect to each other at the same moment. They have to agree on which of
     * the two connections to give up, or they would close one each and end up with none. But
     * when the other app was started again, nobody listens to the old connection any more, even
     * though Bluetooth still keeps it.
     */
    private fun isBetter(new: Connection, old: Connection): Boolean {
        val newInitiator = initiator(new)
        val oldInitiator = initiator(old)
        return new.run != old.run || newInitiator == oldInitiator || newInitiator > oldInitiator
    }

    private fun initiator(connection: Connection): NodeId =
        if (connection.link.outgoing) identity.node else connection.peer!!.node

    private suspend fun receivePacket(from: Connection, packet: Packet) {
        from.has.add(packet.id)
        if (packet.origin == identity.node) return
        when (val body = packet.body) {
            is Body.Announce -> receiveAnnounce(from, packet, body)
            is Body.Message -> receiveMessage(from, packet, body)
            is Body.Receipt -> receiveReceipt(from, packet, body)
        }
    }

    // Announcements --------------------------------------------------------------------------

    private suspend fun receiveAnnounce(from: Connection, packet: Packet, announce: Body.Announce) {
        val known = heard[packet.origin]
        val fresh = packet.ageMs < config.presenceMs
        val lost = fresh && known != null && !known.reachable
        val returning = lost && !isRumour(from, packet, known)
        val now = clock()
        val heardAt = now - packet.ageMs
        if (known != null && from.peer?.node != packet.origin) {
            val isNews = when (packet.id) {
                // It shows another way to somebody who was lost.
                known.held.packet.id -> returning
                in recent -> false
                // Clocks may be set back, so for somebody who returns the time does not matter.
                else -> returning || heardAt > known.peer.heardAt || packet.createdAt > known.held.packet.createdAt
            }
            if (!isNews) {
                // Exactly this old means that the other phone cannot reach that one either. From
                // somebody who can, the same announcement would be news.
                if (packet.ageMs != config.presenceMs) recent.add(packet.id)
                // Which makes the other phone say it again later, if it is still true then.
                if (lost && !returning) from.send(Frame.Lost(listOf(packet.origin)))
                return
            }
        }
        val peerName = UserName.clean(packet.originName) ?: return
        if (!PacketFactory.isGenuine(packet, announce)) return
        recent.add(packet.id)
        // The others were told that this phone is gone, so they have to hear it again.
        if (returning) connections.values.filter { it !== from }.forEach { it.has.remove(packet.id) }

        val linked = isLinked(packet.origin)
        val peer = MeshPeer(
            node = packet.origin,
            name = peerName,
            key = PublicKeyBytes(announce.publicKey),
            linked = linked,
            via = if (linked) emptyList() else packet.route,
            heardAt = heardAt,
        )
        val held = MeshStore.Held(packet.hop(name), now, own = false)
        val stale = known == null || known.peer.name != peerName || now - known.held.since > PERSIST_ANNOUNCE_MS
        heard[packet.origin] = Heard(held, peer, elapsed() - packet.ageMs, from.peer?.node, reachable = fresh)
        connections.values.filter { it.peer?.node == packet.origin }.forEach { it.peer = peer }
        if (stale) store.holdAnnounce(held)
        listener.onHeard(peer).forEach { sendOwn(it) }
        if (fresh) flood(held, except = from)
        refreshPeers()
    }

    private suspend fun restoreAnnounces() {
        store.announces().forEach { held ->
            val announce = held.packet.body as? Body.Announce ?: return@forEach
            if (held.packet.origin == identity.node) return@forEach
            val peer = MeshPeer(
                node = held.packet.origin,
                name = held.packet.originName,
                key = PublicKeyBytes(announce.publicKey),
                linked = false,
                via = held.packet.route.dropLast(1),
                heardAt = held.since - held.packet.ageMs,
            )
            recent.add(held.packet.id)
            heard[peer.node] = Heard(held, peer, elapsed() - (clock() - peer.heardAt), source = null, reachable = false)
        }
    }

    /**
     * [nodes] can no longer be reached through [source]. Phones that only know them through this
     * one have to hear about it, or they would believe for minutes that somebody is still there.
     * That includes [source], which may just have learned the way back from this phone.
     */
    private fun lose(nodes: Collection<NodeId>, source: NodeId) {
        val lost = nodes.filter { node ->
            val known = heard[node]
            if (known == null || known.source != source || !known.reachable) return@filter false
            known.reachable = isLinked(node)
            if (known.reachable) known.source = node else known.lostAt = elapsed()
            !known.reachable
        }
        if (lost.isNotEmpty()) connections.values.filter { it.peer != null }.forEach { it.send(Frame.Lost(lost)) }
    }

    /**
     * Right after a phone was lost, somebody who has not heard of it yet may still claim to reach
     * it. Believing that would send the wrong news around in circles. Only two know better: a phone
     * that is connected to the lost one, and the one that reported the loss.
     */
    private fun isRumour(from: Connection, packet: Packet, known: Heard?): Boolean {
        val lostAt = known?.lostAt ?: return false
        return elapsed() - lostAt < config.spreadMs && packet.route.size > 1 && from.peer?.node != known.source
    }

    /** Whoever knows another way to a phone that was lost says so, once it is more than a rumour. */
    private fun offerDetours(to: Connection) {
        val now = elapsed()
        val ready = to.misses.filter { (node, since) -> isNextTo(node) || now - since >= config.spreadMs }.keys
        ready.mapNotNull { heard[it] }.filter(::isReachable).forEach {
            to.has.remove(it.held.packet.id)
            offerTo(to, it.held)
        }
        to.misses -= ready
    }

    /** True when nobody was between that phone and this one. */
    private fun isNextTo(node: NodeId): Boolean = heard[node]?.held?.packet?.route?.size == 1

    private fun isLinked(node: NodeId): Boolean = connections.values.any { it.peer?.node == node }

    private fun isRecent(known: Heard): Boolean = elapsed() - known.at < config.presenceMs

    private fun isReachable(known: Heard): Boolean = known.reachable && isRecent(known)

    private fun currentAnnounce(): Packet {
        val current = ownAnnounce
        if (current != null && current.originName == name && elapsed() - announcedAt < config.announceEveryMs) {
            return current.aged(elapsed() - announcedAt)
        }
        return packets.announce(name, clock()).also {
            ownAnnounce = it
            announcedAt = elapsed()
            recent.add(it.id)
        }
    }

    private suspend fun announceAgain() {
        ownAnnounce = null
        flood(MeshStore.Held(currentAnnounce(), clock(), own = true), except = null)
    }

    // Messages and receipts ------------------------------------------------------------------

    private suspend fun receiveMessage(from: Connection, packet: Packet, message: Body.Message) {
        if (isForMe(message)) return receiveOwnMessage(packet, message)
        if (isSeen(packet.id)) return
        remember(packet.id)
        val settledBy = store.settledBy(message.messageId)
        if (settledBy != null && (message.toNode == null || message.toNode == settledBy)) return
        from.peer?.let { listener.onCarrying(it) }
        passOn(packet, from)
    }

    private suspend fun receiveOwnMessage(packet: Packet, message: Body.Message) {
        val isCopy = store.settledBy(message.messageId) == identity.node
        if (!isCopy) {
            val fromName = UserName.clean(packet.originName)
            val text = packets.read(packet, message)
            if (fromName == null || text == null) return remember(packet.id)
            listener.onMessage(
                IncomingMessage(
                    id = message.messageId,
                    fromNode = packet.origin,
                    fromName = fromName,
                    fromKey = message.senderKey,
                    text = text,
                    writtenAt = clock() - packet.ageMs,
                    sealed = message.sealed,
                    path = packet.route,
                ),
            )
            // Only now that it is stored. If the app dies before this line, the message is fetched again.
            store.settle(message.messageId, identity.node, until = clock() + config.rememberMs)
        }
        remember(packet.id)
        // Also for copies: another copy means that somebody has not heard of the first receipt.
        val ids = listOf(message.messageId)
        sendOwn(
            packets.receipt(name, ReceiptKind.DELIVERED, ids, packet.origin, packet.route, clock()),
            since = clock(),
        )
    }

    private fun isForMe(message: Body.Message): Boolean =
        if (message.toNode != null) message.toNode == identity.node else UserName.same(message.toName, name)

    private suspend fun receiveReceipt(from: Connection, packet: Packet, receipt: Body.Receipt) {
        if (isSeen(packet.id)) return
        remember(packet.id)
        val fromName = UserName.clean(packet.originName) ?: return
        if (receipt.messageIds.size > Packet.MAX_RECEIPT_IDS || !PacketFactory.isGenuine(packet, receipt)) return

        val addressedToMe = receipt.toNode == identity.node
        if (addressedToMe) {
            val accepted = listener.onReceipt(
                IncomingReceipt(
                    kind = receipt.kind,
                    messageIds = receipt.messageIds,
                    fromNode = packet.origin,
                    fromName = fromName,
                    fromKey = receipt.recipientKey,
                    path = receipt.path,
                    at = clock() - packet.ageMs,
                ),
            )
            if (!accepted) return
        }
        receipt.messageIds.forEach { settle(it, packet.origin, fromName) }
        // The sender passes a delivery receipt on too, so that phones still carrying a copy drop it.
        if (!addressedToMe || receipt.kind == ReceiptKind.DELIVERED) passOn(packet, from)
    }

    private suspend fun settle(messageId: UUID, by: NodeId, byName: String) {
        store.settle(messageId, by, until = clock() + config.rememberMs)
        store.heldMessages(messageId)
            .filter { held ->
                val message = held.packet.body as Body.Message
                message.toNode == by || (message.toNode == null && UserName.same(message.toName, byName))
            }
            .forEach { store.release(it.packet.id) }
    }

    // Sending --------------------------------------------------------------------------------

    private suspend fun sendOwn(message: OutgoingMessage) {
        if (store.settledBy(message.id) != null) return
        val packet = packets.message(name, message)
        store.heldMessages(message.id)
            .filter { it.own && it.packet.id != packet.id }
            .forEach { store.release(it.packet.id) }
        sendOwn(packet, since = message.writtenAt)
    }

    private suspend fun sendOwn(packet: Packet, since: Long) {
        val held = MeshStore.Held(packet, since, own = true)
        store.hold(held)
        remember(packet.id)
        dispatch(held, except = null)
    }

    private suspend fun passOn(packet: Packet, from: Connection) {
        val next = packet.hop(name)
        if (next.ttl <= 0) return
        val held = MeshStore.Held(next, clock(), own = false)
        store.hold(held)
        dispatch(held, except = from)
    }

    /**
     * Straight to the recipient when it is connected, otherwise to everybody. Should the direct
     * way fail, the regular comparison of held packets brings the others in.
     */
    private suspend fun dispatch(held: MeshStore.Held, except: Connection?) {
        val recipient = connections.values.firstOrNull { it !== except && isRecipient(it.peer, held.packet.body) }
        if (recipient != null) offerTo(recipient, held) else flood(held, except)
    }

    private fun isRecipient(peer: MeshPeer?, body: Body): Boolean = when {
        peer == null -> false
        body is Body.Message -> if (body.toNode != null) body.toNode == peer.node else UserName.same(body.toName, peer.name)
        body is Body.Receipt -> body.toNode == peer.node
        else -> false
    }

    private fun flood(held: MeshStore.Held, except: Connection?) {
        connections.values
            .filter { it !== except && it.peer != null && it.peer?.node != held.packet.origin }
            .forEach { offerTo(it, held) }
    }

    private fun offerTo(connection: Connection, held: MeshStore.Held) {
        if (connection.has.add(held.packet.id)) transmit(connection, held)
    }

    private fun transmit(connection: Connection, held: MeshStore.Held) {
        if (held.packet.ttl <= 0) return
        val peer = connection.peer ?: return
        val message = held.packet.body as? Body.Message
        var packet = held.packet.aged(clock() - held.since)
        // The key of somebody who has left is still of use. But it must not look as if that phone was here.
        val absent = heard[packet.origin]?.takeIf { packet.body is Body.Announce && !isReachable(it) }
        if (absent != null) packet = packet.aged(config.presenceMs - packet.ageMs)
        connection.send(Frame.Data(packet)) { written ->
            if (written && held.own && message != null) post { listener.onHandedOver(message.messageId, peer) }
        }
    }

    private fun Connection.send(frame: Frame, onDone: (Boolean) -> Unit = {}) = link.send(frame.encode(), onDone)

    /** Tells the other phone what this one holds. An empty list still shows that the link works. */
    private suspend fun compare(connection: Connection) {
        val peer = connection.peer ?: return
        val announced = heard.values
            .filter { it.peer.node != peer.node && (isReachable(it) || it.held.packet.id !in connection.has) }
            .map { it.held.packet.id }
        var ids = announced + store.heldIds()
        if (ids.size > SMALL_OFFER && connection.comparedAt > 0) ids = ids.filterNot { it in connection.has }
        if (connection.comparedAt == 0L) {
            // The list below does not tell who of them is out of reach.
            heard.values.filter { !isReachable(it) && clock() - it.held.since < config.presenceMs }
                .map { it.peer.node }
                .chunked(Frame.MAX_IDS)
                .forEach { connection.send(Frame.Lost(it)) }
        }
        connection.comparedAt = elapsed()
        if (ids.isEmpty()) connection.send(Frame.Offer(emptyList()))
        ids.chunked(Frame.MAX_IDS).forEach { connection.send(Frame.Offer(it)) }
    }

    // Housekeeping ---------------------------------------------------------------------------

    private suspend fun tick() {
        val now = elapsed()
        val slept = now - tickedAt - config.tickMs
        tickedAt = now
        // A phone in standby hears nothing, which says nothing about its connections.
        if (slept > config.tickMs) connections.values.forEach {
            it.openedAt += slept
            it.heardAt += slept
        }
        connections.values.toList().forEach { connection ->
            when {
                connection.peer == null && now - connection.openedAt > config.helloTimeoutMs -> drop(connection)
                now - connection.heardAt > config.silenceTimeoutMs -> drop(connection)
                connection.peer != null && now - connection.comparedAt >= config.reconcileEveryMs -> compare(connection)
            }
        }
        connections.values.forEach(::offerDetours)
        if (now - announcedAt >= config.announceEveryMs && connections.values.any { it.peer != null }) {
            announceAgain()
        }
        if (sweptAt == Long.MIN_VALUE || now - sweptAt > SWEEP_EVERY_MS) {
            sweptAt = now
            store.sweep(clock(), clock() - config.carryMs, config.maxCarried)
        }
        refreshPeers()
    }

    private fun drop(connection: Connection) {
        connections.remove(connection.link)
        connection.send(Frame.Bye) { connection.link.close() }
        gone(connection)
    }

    private fun gone(connection: Connection) {
        val peer = connection.peer ?: return
        if (isLinked(peer.node)) return
        listener.onTyping(peer.node, false)
        // Whatever was on its way to that phone now needs the help of the others.
        connections.values.forEach { it.comparedAt = 0 }
        lose(heard.keys.toList(), source = peer.node)
        refreshPeers()
    }

    private fun refreshPeers() {
        val linked = connections.values.mapNotNull { it.peer }.associateBy { it.node }
        val remote = heard.values
            .filter { it.peer.node !in linked && isReachable(it) }
            // The last name on the route is the one of this phone.
            .map { it.peer.copy(linked = false, via = it.held.packet.route.dropLast(1)) }
        _peers.value = (linked.values + remote).sortedWith(compareBy({ it.hops }, { it.name.lowercase() }))
    }

    private suspend fun isSeen(id: UUID): Boolean = id in recent || store.isSeen(id)

    private suspend fun remember(id: UUID) {
        recent.add(id)
        store.markSeen(id, until = clock() + config.rememberMs)
    }

    private companion object {
        const val SMALL_OFFER = 256
        const val PERSIST_ANNOUNCE_MS = 10 * 60 * 1000L
        const val SWEEP_EVERY_MS = 30 * 60 * 1000L
    }
}

/** Remembers the last [limit] ids. */
internal class RecentIds(private val limit: Int) {
    private val ids = LinkedHashSet<UUID>()

    operator fun contains(id: UUID): Boolean = id in ids

    /** True when the id was not known yet. */
    fun add(id: UUID): Boolean {
        val added = ids.add(id)
        if (ids.size > limit) ids.iterator().run { next(); remove() }
        return added
    }

    fun remove(id: UUID) {
        ids.remove(id)
    }
}
