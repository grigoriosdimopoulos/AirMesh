package com.airmesh.ui.model

import androidx.compose.runtime.Immutable
import com.airmesh.bluetooth.Obstacle
import java.time.LocalDate

/** How somebody can be reached right now. */
sealed interface Presence {
    data object Linked : Presence

    /** Through the phones of [names], the nearest one first. */
    @Immutable
    data class Via(val names: List<String>) : Presence
    data class Away(val lastHeard: Long) : Presence
    data object Unknown : Presence
}

// Accounts -----------------------------------------------------------------------------------

/** What becomes of a name and a password. */
sealed interface Forging {
    data object Idle : Forging

    /** The key is being made, with a [progress] from 0 to 1. Afterwards the app may still be [listening] who else has the name. */
    data class Running(val progress: Float, val listening: Boolean = false) : Forging

    data class Refused(val reason: Refusal) : Forging

    /**
     * The key is there. Without a server nobody can tell whether it is the right one, so unless it is
     * [certain], the user has to look at it.
     */
    data class Done(val card: OwnCard, val isNew: Boolean, val certain: Boolean) : Forging
}

enum class Refusal {
    /** An account on this phone has the name. */
    TAKEN_HERE,

    /** Somebody nearby has the name. */
    TAKEN_NEARBY,
    WRONG_PASSWORD,
}

/** What others need to know about the user: the [name] and the public [key]. */
@Immutable
data class OwnCard(val name: String = "", val key: String = "")

/** For what the user is asked to enter a public key. */
sealed interface KeyTarget {
    /** To write to somebody who does not have to be around. */
    data object Anybody : KeyTarget

    /** To write to somebody on the radar. */
    data class Person(val id: String, val name: String) : KeyTarget

    /** To go on with a chat from the time before public keys. */
    data class Chat(val name: String) : KeyTarget
}

/** What a public key turns out to be while it is typed. */
sealed interface KeyCheck {
    data object Incomplete : KeyCheck

    /** The last digit does not fit the others. */
    data object Mistyped : KeyCheck

    data object Own : KeyCheck

    /** Belongs to somebody else than the one it is entered for, to [name] if that is known. */
    data class Foreign(val name: String?) : KeyCheck

    /** Leads to [name], or to somebody this phone has not heard yet. */
    data class Right(val name: String?) : KeyCheck
}

// Chats --------------------------------------------------------------------------------------

/** One line of the chat list. */
@Immutable
data class ChatLine(
    val id: Long,
    val name: String,
    val preview: String?,
    val draft: String,
    val at: Long,
    val unread: Int,
    /** How far the last message has got, from 0 to 3, when it is an own one. */
    val step: Int?,
    val presence: Presence,
    val typing: Boolean,
    /** From the time before public keys. One cannot write there until the key has been entered. */
    val locked: Boolean = false,
    /** The beginning of the public key, when somebody else in the list has the same name. */
    val tag: String? = null,
)

@Immutable
data class ChatsState(
    val loaded: Boolean = false,
    val lines: List<ChatLine> = emptyList(),
    val neighbours: List<Neighbour> = emptyList(),
    val searching: Boolean = false,
    val obstacle: Obstacle? = null,
    val warning: AccountWarning? = null,
) {
    val nearby: Int get() = neighbours.count { it.isReachable }
}

/** Something about the own account that the user should know. */
enum class AccountWarning {
    /** Another phone nearby is logged in with it. */
    DOUBLED,

    /** Somebody nearby has the same name. */
    NAMESAKE,
}

@Immutable
data class Bubble(
    val id: String,
    val text: String,
    val outgoing: Boolean,
    val at: Long,
    /** 0 waiting, 1 travelling, 2 delivered, 3 read. */
    val step: Int,
    /** Names of the phones that carried it. */
    val path: List<String>,
    val deliveredAt: Long?,
    val readAt: Long?,
)

@Immutable
data class ConversationState(
    val loaded: Boolean = false,
    val name: String = "",
    val presence: Presence = Presence.Unknown,
    val typing: Boolean = false,
    /** Oldest first. */
    val bubbles: List<Bubble> = emptyList(),
    /** The first message that was unread when the chat was opened. */
    val firstUnread: String? = null,
    /** The public key of the other one. Without it one cannot write. */
    val key: String? = null,
    /** The user has got the key from its owner. Otherwise it came with the first message. */
    val confirmed: Boolean = false,
    val obstacle: Obstacle? = null,
)

// Radar --------------------------------------------------------------------------------------

/** A phone on the radar. */
@Immutable
data class Neighbour(
    val id: String,
    val name: String,
    val presence: Presence,
    /** Seen but not connected yet. */
    val connecting: Boolean,
    /** From 0, right here, to 1, barely in reach. */
    val distance: Float,
    /** The neighbour that passes messages on to this one. */
    val viaId: String? = null,
    /** The public key is known, so one can write right away. */
    val open: Boolean = false,
    /** Has a version of the app that this one cannot talk to. */
    val outdated: Boolean = false,
) {
    val isReachable: Boolean get() = !connecting && !outdated
}

@Immutable
data class RadarState(
    val neighbours: List<Neighbour> = emptyList(),
    val searching: Boolean = false,
    val obstacle: Obstacle? = null,
)

// Statistics ---------------------------------------------------------------------------------

@Immutable
data class Day(val date: LocalDate, val sent: Int, val received: Int, val carried: Int) {
    val total get() = sent + received + carried
}

@Immutable
data class Person(
    val id: String, val name: String, val lastHeard: Long, val sent: Int, val received: Int, val carried: Int,
)

@Immutable
data class StatsState(
    val sent: Int = 0,
    val received: Int = 0,
    val carried: Int = 0,
    val onBoard: Int = 0,
    val week: List<Day> = emptyList(),
    val people: List<Person> = emptyList(),
)

// Settings -----------------------------------------------------------------------------------

@Immutable
data class SettingsState(
    val card: OwnCard = OwnCard(),
    val vibration: Boolean = true,
    val calm: Boolean = false,
    val previews: Boolean = true,
    val obstacle: Obstacle? = null,
    val visible: Boolean = false,
    val searching: Boolean = false,
    val links: Int = 0,
    val unlimited: Boolean = true,
    val notifications: Boolean = true,
    val version: String = "",
)
