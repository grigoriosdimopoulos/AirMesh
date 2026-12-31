package com.airmesh.phone

import com.airmesh.data.AgentDao
import com.airmesh.data.JotEntity
import com.airmesh.data.MessageDao
import com.airmesh.mesh.MeshPeer
import com.airmesh.tools.ChatLine
import com.airmesh.tools.Chats
import com.airmesh.tools.Jot
import com.airmesh.tools.Jotter
import com.airmesh.tools.Ledger
import com.airmesh.tools.Neighbour
import com.airmesh.tools.Neighbours
import com.airmesh.tools.Tally
import java.time.Instant

/** Whose phones the mesh reaches at this moment. */
class MeshNeighbours(private val peers: () -> List<MeshPeer>) : Neighbours {
    override fun near(): List<Neighbour> = peers().map { Neighbour(it.name, it.linked, it.hops) }
}

/** The messages of the account, read from where the app keeps them. */
class RoomChats(private val messages: MessageDao) : Chats {
    override suspend fun latest(most: Int): List<ChatLine> = messages.latest(most).map { said ->
        // What the owner wrote themselves, nobody has to read to them.
        ChatLine(said.who, said.text, Instant.ofEpochMilli(said.at), incoming = !said.outgoing, read = said.outgoing || said.readAt != null)
    }
}

/** What the mesh has done on this phone, in the numbers that the statistics show. */
class RoomLedger(private val messages: MessageDao) : Ledger {
    override suspend fun tally(): Tally = messages.counts().let {
        Tally(it.sent, it.delivered, it.waiting, it.received, it.relayed, it.carrying, it.contacts, it.known)
    }
}

/**
 * What the agent wrote down for the owner of the account: kept in the file of the account, and so gone
 * with it when they have the phone forget them.
 *
 * A tool asks what is written down before it knows whether a task is for it, and cannot wait then. So all
 * of it is in memory from [load] on.
 */
class RoomJotter(private val dao: AgentDao) : Jotter {
    @Volatile private var jots: List<Jot> = emptyList()

    suspend fun load() {
        jots = dao.jots().map { Jot(it.id, it.list, it.text, Instant.ofEpochMilli(it.at)) }
    }

    override fun all(): List<Jot> = jots

    override suspend fun add(list: String, text: String, at: Instant) {
        dao.add(JotEntity(list = list, text = text, at = at.toEpochMilli()))
        load()
    }

    override suspend fun remove(ids: List<Long>) {
        if (ids.isEmpty()) return
        dao.removeJots(ids)
        load()
    }
}
