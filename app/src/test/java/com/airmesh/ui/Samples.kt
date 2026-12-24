package com.airmesh.ui

import com.airmesh.ui.model.Bubble
import com.airmesh.ui.model.ChatLine
import com.airmesh.ui.model.ChatsState
import com.airmesh.ui.model.ConversationState
import com.airmesh.ui.model.Day
import com.airmesh.ui.model.Neighbour
import com.airmesh.ui.model.Person
import com.airmesh.ui.model.Presence
import com.airmesh.ui.model.RadarState
import com.airmesh.ui.model.SettingsState
import com.airmesh.ui.model.StatsState
import java.time.LocalDateTime
import java.time.ZoneId

/** People and messages to fill the screens with. */
object Samples {
    val now: Long = LocalDateTime.of(2026, 5, 20, 21, 40).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR

    val chats = ChatsState(
        loaded = true,
        nearby = 4,
        searching = true,
        lines = listOf(
            ChatLine(1, "Αριάδνη", "Τέλεια, έρχομαι κι εγώ! Πού ακριβώς είστε;", "", now - 20_000, 3, null, Presence.Linked, false),
            ChatLine(2, "Νίκος", "Στείλε μου όταν φτάσεις στο λιμάνι", "", now - 12 * MINUTE, 0, 3, Presence.Linked, false),
            ChatLine(3, "Ελένη", null, "", now - 40 * MINUTE, 0, null, Presence.Via(listOf("Νίκος")), true),
            ChatLine(4, "Orestis", "Χάθηκε το σήμα αλλά το μήνυμα θα φτάσει", "", now - 3 * HOUR, 0, 1, Presence.Away(now - 2 * HOUR), false),
            ChatLine(5, "Μαρία", "Καληνύχτα", "Να πάρω και ", now - DAY, 0, 2, Presence.Away(now - DAY), false),
            ChatLine(6, "Zoe", "Φέρε τη σκηνή και τους φακούς, θα κάνει κρύο το βράδυ", "", now - 4 * DAY, 0, 0, Presence.Unknown, false),
        ),
    )

    private fun bubble(id: Int, text: String, outgoing: Boolean, ago: Long, step: Int = 2, path: List<String> = emptyList(), sealed: Boolean = true) =
        Bubble(
            "m$id", text, outgoing, now - ago, step, sealed, path,
            deliveredAt = (now - ago + 4_000).takeIf { step >= 2 }, readAt = (now - ago + MINUTE).takeIf { step == 3 },
        )

    val conversation = ConversationState(
        loaded = true,
        name = "Αριάδνη",
        presence = Presence.Linked,
        typing = true,
        seal = "48213 90571 22846 01937 66420 85512",
        firstUnread = "m8",
        bubbles = listOf(
            bubble(1, "Έφτασες;", true, DAY + 50 * MINUTE, 3),
            bubble(2, "Ναι, μόλις στήσαμε τη σκηνή. Δεν έχει καθόλου σήμα εδώ πάνω", false, DAY + 48 * MINUTE, path = listOf("Νίκος")),
            bubble(3, "Γι' αυτό έχουμε τον Ερμή", true, DAY + 47 * MINUTE, 3, listOf("Νίκος")),
            bubble(4, "😄", false, DAY + 46 * MINUTE),
            bubble(5, "Κατεβαίνουμε στην παραλία σε λίγο", true, 34 * MINUTE, 3),
            bubble(6, "Θα πάρω νερό και κάτι να φάμε", true, 33 * MINUTE, 3),
            bubble(7, "Να φέρω και την κιθάρα;", true, 33 * MINUTE - 5_000, 2),
            bubble(8, "Εννοείται!", false, 2 * MINUTE),
            bubble(9, "Τέλεια, έρχομαι κι εγώ! Πού ακριβώς είστε;", false, MINUTE),
            bubble(10, "Κάτω από τα βράχια, δίπλα στο εκκλησάκι", true, 20_000, 1),
        ),
    )

    val radar = RadarState(
        searching = true,
        neighbours = listOf(
            Neighbour("a1", "Αριάδνη", Presence.Linked, false, 0.12f),
            Neighbour("b2", "Νίκος", Presence.Linked, false, 0.45f),
            Neighbour("c3", "Orestis", Presence.Linked, false, 0.7f),
            Neighbour("d4", "Ελένη", Presence.Via(listOf("Νίκος")), false, 1f, "b2"),
            Neighbour("e5", "Zoe", Presence.Unknown, true, 0.62f),
        ),
    )

    val stats = StatsState(
        sent = 187, received = 214, carried = 96, onBoard = 5,
        week = listOf(
            Day("Πέμ", "14 Μαΐου 2026", 12, 9, 2),
            Day("Παρ", "15 Μαΐου 2026", 25, 31, 6),
            Day("Σάβ", "16 Μαΐου 2026", 38, 44, 21),
            Day("Κυρ", "17 Μαΐου 2026", 19, 22, 14),
            Day("Δευ", "18 Μαΐου 2026", 6, 4, 0),
            Day("Τρί", "19 Μαΐου 2026", 11, 8, 3),
            Day("Τετ", "20 Μαΐου 2026", 14, 17, 9),
        ),
        people = listOf(
            Person("a1", "Αριάδνη", now - 10_000, 84, 97, 12),
            Person("b2", "Νίκος", now - 12 * MINUTE, 61, 70, 48),
            Person("c3", "Orestis", now - 3 * HOUR, 22, 19, 30),
        ),
    )

    val settings = SettingsState(
        name = "Γρηγόρης", seal = "3f2a9b1c77d012ee", visible = true, searching = true, links = 3,
        unlimited = false, notifications = true, version = "2.0",
    )
}
