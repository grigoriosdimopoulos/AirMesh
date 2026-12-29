package com.airmesh

import com.airmesh.mesh.Address
import com.airmesh.mesh.Identity
import com.airmesh.mesh.IncomingMessage
import com.airmesh.mesh.IncomingReceipt
import com.airmesh.mesh.LocalLink
import com.airmesh.mesh.MemoryStore
import com.airmesh.mesh.MeshEngine
import com.airmesh.mesh.MeshListener
import com.airmesh.mesh.MeshPeer
import com.airmesh.mesh.NodeId
import com.airmesh.mesh.OutgoingMessage
import com.airmesh.mesh.PublicCode
import com.airmesh.mesh.ReceiptKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/** The phone of somebody else: a second mesh engine that talks to the one inside the app. */
open class Friend(
    val name: String, protected val scope: CoroutineScope, protected val identity: Identity = Identity.generate(),
) : MeshListener {
    protected val engine = MeshEngine(MemoryStore(), this)
    val inbox = CopyOnWriteArrayList<IncomingMessage>()
    val receipts = CopyOnWriteArrayList<IncomingReceipt>()

    /** How many messages of others this phone took along. */
    @Volatile var carried = 0
        private set
    val peers get() = engine.peers.value

    init {
        scope.launch { engine.run(identity, name) }
    }

    val node: NodeId get() = identity.node

    /** The public key, the way people pass it on. */
    val key: String get() = identity.address.code.toString()
    val side = LocalLink.Side(engine)

    fun meet(app: AirMeshApp): LocalLink {
        val links = app.sessions.current!!.messenger.links
        return LocalLink.between(side, LocalLink.Side(links::onUp, links::onBytes, links::onDown), scope)
    }

    fun meet(other: Friend): LocalLink = LocalLink.between(side, other.side, scope)

    /** To the owner of a public [key] who is in reach. */
    fun write(key: String, text: String): UUID {
        val code = PublicCode.parse(key)!!
        return write(peers.firstNotNullOf { it.card.open(code) }, text)
    }

    /** An answer needs no public key, because every message brings what it takes. */
    fun answer(message: IncomingMessage, text: String): UUID = write(message.from, text)

    private fun write(to: Address, text: String): UUID {
        val id = UUID.randomUUID()
        scope.launch { engine.send(OutgoingMessage(id, to, text, System.currentTimeMillis())) }
        return id
    }

    fun read(message: IncomingMessage) {
        scope.launch { engine.markRead(listOf(message.id), message.from.node) }
    }

    fun type(to: String, active: Boolean) = engine.typing(peers.first { it.name == to }.node, active)

    fun knows(kind: ReceiptKind, id: UUID) = receipts.any { it.kind == kind && id in it.messageIds }

    override suspend fun onMessage(message: IncomingMessage) {
        if (inbox.none { it.id == message.id }) inbox += message
    }

    override suspend fun onReceipt(receipt: IncomingReceipt): Boolean = receipts.add(receipt)
    override suspend fun onHandedOver(messageId: UUID, peer: MeshPeer) = Unit
    override suspend fun onCarrying(from: MeshPeer) {
        carried++
    }

    override suspend fun onHeard(peer: MeshPeer) = emptyList<OutgoingMessage>()
    override fun onTyping(node: NodeId, active: Boolean) = Unit
    override fun onError(error: Throwable) = throw error
}
