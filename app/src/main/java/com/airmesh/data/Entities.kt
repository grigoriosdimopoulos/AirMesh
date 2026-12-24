package com.airmesh.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A phone this one has heard of, directly or through others. */
@Entity(tableName = "phones", indices = [Index("nameKey")])
class PhoneEntity(
    @PrimaryKey val node: String,
    val name: String,
    /** Name without case and accents, for looking people up. */
    val nameKey: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val publicKey: ByteArray,
    val firstHeard: Long,
    val lastHeard: Long,
    /** Messages written to it. */
    val sent: Int = 0,
    /** Messages it wrote to this phone. */
    val received: Int = 0,
    /** Messages of other people it passed to this phone. */
    val carried: Int = 0,
)

/**
 * A conversation. [node] stays null until a phone with that name has been heard, which is
 * how one can write to somebody who is not around yet.
 */
@Entity(tableName = "chats", indices = [Index("nameKey"), Index("node", unique = true)])
data class ChatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val nameKey: String,
    val node: String?,
    val createdAt: Long,
    val draft: String = "",
)

/** How far a message has got. Stored by [code], which only ever grows. */
enum class MessageState(val code: Int) {
    /** Still only on this phone. */
    WAITING(0),

    /** At least one other phone carries it. */
    TRAVELLING(1),
    DELIVERED(2),
    READ(3);

    companion object {
        fun of(code: Int) = entries.first { it.code == code }
    }
}

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(ChatEntity::class, parentColumns = ["id"], childColumns = ["chatId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("chatId", "at")],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val chatId: Long,
    val outgoing: Boolean,
    val text: String,
    val at: Long,
    /** A [MessageState] code. Incoming messages are always delivered, [readAt] tells the rest. */
    val state: Int,
    val sealed: Boolean,
    /** The phone an outgoing message was encrypted for. */
    val toNode: String? = null,
    /** Names of the phones that carried it, one per line. */
    val path: String = "",
    val deliveredAt: Long? = null,
    val readAt: Long? = null,
)

/** A packet waiting to be passed to other phones. */
@Entity(tableName = "packets", indices = [Index("messageId")])
class PacketEntity(
    @PrimaryKey val id: String,
    /** Set for chat messages, null for receipts. */
    val messageId: String?,
    val own: Boolean,
    val since: Long,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val bytes: ByteArray,
)

@Entity(tableName = "announces")
class AnnounceEntity(
    @PrimaryKey val node: String,
    val since: Long,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val bytes: ByteArray,
)

/** Packets this phone has handled already. */
@Entity(tableName = "seen", indices = [Index("until")])
class SeenEntity(@PrimaryKey val id: String, val until: Long)

/** Messages that are known to have arrived at [node]. */
@Entity(tableName = "settled", indices = [Index("until")])
class SettledEntity(@PrimaryKey val messageId: String, val node: String, val until: Long)

/** Message counts of one day, for the statistics. */
@Entity(tableName = "days")
data class DayEntity(
    /** Days since 1970 in the time zone of the phone. */
    @PrimaryKey val day: Long,
    val sent: Int = 0,
    val received: Int = 0,
    val carried: Int = 0,
)
