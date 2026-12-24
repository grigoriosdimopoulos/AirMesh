package com.airmesh.ui.model

import com.airmesh.bluetooth.Sighting
import com.airmesh.data.ChatSummary
import com.airmesh.data.DayEntity
import com.airmesh.data.MessageEntity
import com.airmesh.mesh.MeshPeer
import com.airmesh.mesh.NodeId
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

// From what the app stores and hears to what the screens show.

fun presenceOf(node: NodeId?, peers: Map<NodeId, MeshPeer>, lastHeard: Long?): Presence {
    val peer = node?.let(peers::get)
    return when {
        peer == null -> lastHeard?.let(Presence::Away) ?: Presence.Unknown
        peer.linked -> Presence.Linked
        else -> Presence.Via(peer.via.asReversed())
    }
}

fun ChatSummary.toLine(peers: Map<NodeId, MeshPeer>, typing: Set<NodeId>, lastHeard: Map<String, Long>): ChatLine {
    val nodeId = NodeId.parse(node)
    return ChatLine(
        id = id,
        name = name,
        preview = lastText,
        // What somebody else wrote since then matters more.
        draft = if (unread == 0) draft.trim() else "",
        at = lastAt,
        unread = unread,
        step = lastState.takeIf { lastText != null && lastOutgoing },
        presence = presenceOf(nodeId, peers, lastHeard[node]),
        typing = nodeId in typing,
    )
}

fun MessageEntity.toBubble() = Bubble(
    id = id,
    text = text,
    outgoing = outgoing,
    at = at,
    step = state,
    sealed = sealed,
    path = path.lines().filter { it.isNotEmpty() },
    deliveredAt = deliveredAt,
    readAt = readAt,
)

/**
 * Phones with a connection, phones behind them and phones that were seen but are not connected
 * yet. [names] knows people from earlier, because a name does not always come with a sighting.
 */
fun neighboursOf(peers: List<MeshPeer>, sightings: List<Sighting>, names: Map<String, String>): List<Neighbour> {
    val strength = sightings.associate { it.node to it.rssi }
    val byName = peers.associateBy { it.name }
    val known = peers.mapTo(HashSet()) { it.node }
    val reachable = peers.map { peer ->
        Neighbour(
            id = peer.node.toString(),
            name = peer.name,
            presence = presenceOf(peer.node, mapOf(peer.node to peer), null),
            connecting = false,
            distance = if (peer.linked) distanceOf(strength[peer.node]) else 1f,
            // The phone right before it, or whichever one is on the radar.
            viaId = if (peer.linked) null else peer.via.firstNotNullOfOrNull(byName::get)?.node?.toString(),
        )
    }
    val arriving = sightings.filter { it.node !in known }.mapNotNull { sighting ->
        val id = sighting.node.toString()
        val name = sighting.name ?: names[id] ?: return@mapNotNull null
        Neighbour(id, name, Presence.Unknown, connecting = true, distance = distanceOf(sighting.rssi))
    }
    return (reachable + arriving).sortedWith(compareBy({ it.connecting }, { it.presence != Presence.Linked }, { it.name }))
}

/** Radio waves say little about metres, but they do tell near from far. */
private fun distanceOf(rssi: Int?): Float = if (rssi == null) 0.4f else ((-45 - rssi) / 50f).coerceIn(0f, 0.8f)

/** The seven days up to [today], with the empty ones. */
fun weekOf(days: List<DayEntity>, today: LocalDate): List<Day> {
    val byDay = days.associateBy { it.day }
    val titles = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
    return (6L downTo 0L).map { age ->
        val date = today.minusDays(age)
        val counts = byDay[date.toEpochDay()]
        Day(
            label = date.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault()),
            title = date.format(titles),
            sent = counts?.sent ?: 0,
            received = counts?.received ?: 0,
            carried = counts?.carried ?: 0,
        )
    }
}
