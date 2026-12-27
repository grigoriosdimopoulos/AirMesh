package com.airmesh.ui

import com.airmesh.data.Account
import com.airmesh.data.Accounts
import com.airmesh.mesh.PublicCode
import com.airmesh.ui.model.Bubble
import com.airmesh.ui.model.ChatLine
import com.airmesh.ui.model.ChatsState
import com.airmesh.ui.model.ConversationState
import com.airmesh.ui.model.Day
import com.airmesh.ui.model.Neighbour
import com.airmesh.ui.model.OwnCard
import com.airmesh.ui.model.Person
import com.airmesh.ui.model.Presence
import com.airmesh.ui.model.RadarState
import com.airmesh.ui.model.SettingsState
import com.airmesh.ui.model.StatsState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** People and messages to fill the screens with. */
object Samples {
    val now: Long = LocalDateTime.of(2026, 5, 20, 21, 40).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR

    const val KEY = "4165 0545 8811 8918 8019"
    val card = OwnCard("Οδυσσέας", "6980 2105 3947 3765 5167")
    val accounts = Accounts(
        known = listOf(
            Account("Οδυσσέας", PublicCode.parse(card.key)!!, "one.db"), Account("Πηνελόπη", PublicCode.parse(KEY)!!, "two.db"),
        ),
    )

    val radar = RadarState(
        searching = true,
        neighbours = listOf(
            Neighbour("a1", "Αριάδνη", Presence.Linked, false, 0.12f, open = true),
            Neighbour("b2", "Νίκος", Presence.Linked, false, 0.45f, open = true),
            Neighbour("c3", "Orestis", Presence.Linked, false, 0.7f),
            Neighbour("d4", "Ελένη", Presence.Via(listOf("Νίκος")), false, 1f, "b2", open = true),
            Neighbour("e5", "Zoe", Presence.Unknown, true, 0.62f),
            Neighbour("f6", "Λεωνίδας", Presence.Unknown, false, 0.8f, outdated = true),
        ),
    )

    val chats = ChatsState(
        loaded = true,
        neighbours = radar.neighbours,
        searching = true,
        lines = listOf(
            ChatLine(1, "Αριάδνη", "Τέλεια, έρχομαι κι εγώ! Πού ακριβώς είστε;", "", now - 20_000, 3, null, Presence.Linked, false),
            ChatLine(2, "Νίκος", "Στείλε μου όταν φτάσεις στο λιμάνι", "", now - 12 * MINUTE, 0, 3, Presence.Linked, false),
            ChatLine(3, "Ελένη", null, "", now - 40 * MINUTE, 0, null, Presence.Via(listOf("Νίκος")), true, tag = "8019"),
            ChatLine(4, "Orestis", "Χάθηκε το σήμα αλλά το μήνυμα θα φτάσει", "", now - 3 * HOUR, 0, 1, Presence.Away(now - 2 * HOUR), false),
            ChatLine(5, "Μαρία", "Καληνύχτα", "Να πάρω και ", now - DAY, 0, 2, Presence.Away(now - DAY), false),
            ChatLine(6, "Zoe", "Φέρε τη σκηνή και τους φακούς, θα κάνει κρύο το βράδυ", "", now - 4 * DAY, 0, 0, Presence.Unknown, false, locked = true),
        ),
    )

    private fun bubble(id: Int, text: String, outgoing: Boolean, ago: Long, step: Int = 2, path: List<String> = emptyList()) =
        Bubble(
            "m$id", text, outgoing, now - ago, step, path,
            deliveredAt = (now - ago + 4_000).takeIf { step >= 2 }, readAt = (now - ago + MINUTE).takeIf { step == 3 },
        )

    val conversation = ConversationState(
        loaded = true,
        name = "Αριάδνη",
        presence = Presence.Linked,
        typing = true,
        key = KEY,
        confirmed = true,
        firstUnread = "m8",
        bubbles = listOf(
            bubble(1, "Έφτασες;", true, DAY + 50 * MINUTE, 3),
            bubble(2, "Ναι, μόλις στήσαμε τη σκηνή. Δεν έχει καθόλου σήμα εδώ πάνω", false, DAY + 48 * MINUTE, path = listOf("Νίκος")),
            bubble(3, "Γι' αυτό έχουν φτερά τα μηνύματα", true, DAY + 47 * MINUTE, 3, listOf("Νίκος")),
            bubble(4, "😄", false, DAY + 46 * MINUTE),
            bubble(5, "Κατεβαίνουμε στην παραλία σε λίγο", true, 34 * MINUTE, 3),
            bubble(6, "Θα πάρω νερό και κάτι να φάμε", true, 33 * MINUTE, 3),
            bubble(7, "Να φέρω και την κιθάρα;", true, 33 * MINUTE - 5_000, 2),
            bubble(8, "Εννοείται!", false, 2 * MINUTE),
            bubble(9, "Τέλεια, έρχομαι κι εγώ! Πού ακριβώς είστε;", false, MINUTE),
            bubble(10, "Κάτω από τα βράχια, δίπλα στο εκκλησάκι", true, 20_000, 1),
        ),
    )

    val stats = StatsState(
        sent = 187, received = 214, carried = 96, onBoard = 5,
        week = listOf(
            Triple(12, 9, 2), Triple(25, 31, 6), Triple(38, 44, 21), Triple(19, 22, 14), Triple(6, 4, 0), Triple(11, 8, 3), Triple(14, 17, 9),
        ).mapIndexed { index, (sent, received, carried) -> Day(LocalDate.of(2026, 5, 14 + index), sent, received, carried) },
        people = listOf(
            Person("a1", "Αριάδνη", now - 10_000, 84, 97, 12),
            Person("b2", "Νίκος", now - 12 * MINUTE, 61, 70, 48),
            Person("c3", "Orestis", now - 3 * HOUR, 22, 19, 30),
        ),
    )

    val settings = SettingsState(
        card = card, visible = true, searching = true, links = 3, unlimited = false, notifications = true, version = "3.0",
    )
}
