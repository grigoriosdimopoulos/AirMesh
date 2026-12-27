package com.airmesh.ui.model

import com.airmesh.bluetooth.Sighting
import com.airmesh.data.ChatSummary
import com.airmesh.data.DayEntity
import com.airmesh.data.MessageEntity
import com.airmesh.mesh.MeshPeer
import com.airmesh.mesh.NodeId
import com.airmesh.mesh.PublicCode
import com.airmesh.mesh.UserName
import java.time.LocalDate

// From what the app stores and hears to what the screens show.

fun presenceOf(node: NodeId?, peers: Map<NodeId, MeshPeer>, lastHeard: Long?): Presence {
    val peer = node?.let(peers::get)
    return when {
        peer == null -> lastHeard?.let(Presence::Away) ?: Presence.Unknown
        peer.linked -> Presence.Linked
        else -> Presence.Via(peer.via.asReversed())
    }
}

fun linesOf(
    chats: List<ChatSummary>, peers: Map<NodeId, MeshPeer>, typing: Set<NodeId>, lastHeard: Map<String, Long>,
): List<ChatLine> {
    val namesakes = chats.groupingBy { UserName.key(it.name) }.eachCount().filterValues { it > 1 }
    return chats.map { chat ->
        val node = NodeId.parse(chat.node)
        ChatLine(
            id = chat.id,
            name = chat.name,
            preview = chat.lastText,
            // What somebody else wrote since then matters more.
            draft = if (chat.unread == 0) chat.draft.trim() else "",
            at = chat.lastAt,
            unread = chat.unread,
            step = chat.lastState.takeIf { chat.lastText != null && chat.lastOutgoing },
            presence = presenceOf(node, peers, lastHeard[chat.node]),
            typing = node in typing,
            locked = chat.code == null,
            tag = chat.code?.let(PublicCode::of)?.digits?.take(PublicCode.GROUP)
                .takeIf { UserName.key(chat.name) in namesakes },
        )
    }
}

fun MessageEntity.toBubble() = Bubble(
    id = id,
    text = text,
    outgoing = outgoing,
    at = at,
    step = state,
    path = path.lines().filter { it.isNotEmpty() },
    deliveredAt = deliveredAt,
    readAt = readAt,
)

/**
 * Phones with a connection, phones behind them and phones that were seen but are not connected
 * yet. [names] knows people from earlier, because a name does not always come with a sighting.
 * [open] are those whose public key is known.
 */
fun neighboursOf(
    peers: List<MeshPeer>, sightings: List<Sighting>, names: Map<String, String>, open: Set<String>,
): List<Neighbour> {
    val strength = sightings.associate { it.node to it.rssi }
    val byName = peers.associateBy { it.name }
    val known = peers.mapTo(HashSet()) { it.node }
    val reachable = peers.map { peer ->
        val id = peer.node.toString()
        Neighbour(
            id = id,
            name = peer.name,
            presence = presenceOf(peer.node, mapOf(peer.node to peer), null),
            connecting = false,
            distance = if (peer.linked) distanceOf(strength[peer.node]) else 1f,
            // The phone right before it, or whichever one is on the radar.
            viaId = if (peer.linked) null else peer.via.firstNotNullOfOrNull(byName::get)?.node?.toString(),
            open = id in open,
        )
    }
    val arriving = sightings.filter { it.node !in known }.mapNotNull { sighting ->
        val id = sighting.node.toString()
        val name = sighting.name ?: names[id] ?: return@mapNotNull null
        Neighbour(
            id, name, Presence.Unknown,
            connecting = !sighting.outdated,
            distance = distanceOf(sighting.rssi),
            open = id in open,
            outdated = sighting.outdated,
        )
    }
    return (reachable + arriving).sortedWith(compareBy({ !it.isReachable }, { it.presence != Presence.Linked }, { it.name }))
}

/** Radio waves say little about metres, but they do tell near from far. */
private fun distanceOf(rssi: Int?): Float = if (rssi == null) 0.4f else ((-45 - rssi) / 50f).coerceIn(0f, 0.8f)

/** The seven days up to [today], with the empty ones. */
fun weekOf(days: List<DayEntity>, today: LocalDate): List<Day> {
    val byDay = days.associateBy { it.day }
    return (6L downTo 0L).map { age ->
        val date = today.minusDays(age)
        val counts = byDay[date.toEpochDay()]
        Day(date, sent = counts?.sent ?: 0, received = counts?.received ?: 0, carried = counts?.carried ?: 0)
    }
}
