package com.airmesh.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.airmesh.mesh.Address
import com.airmesh.mesh.Card

/** A phone this one has heard of, directly or through others. */
@Entity(tableName = "phones", indices = [Index("nameKey")])
class PhoneEntity(
    @PrimaryKey val node: String,
    val name: String,
    /** Name without case and accents, for looking people up. */
    val nameKey: String,
    val card: Card,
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
 * A conversation with the owner of a public key.
 *
 * The [address] and the [node] stay null until that phone has been heard, which is how one can write to
 * somebody who is not around yet. Chats from the time before public keys do not even have a [code].
 */
@Entity(
    tableName = "chats",
    indices = [Index("nameKey"), Index("code", unique = true), Index("node", unique = true)],
)
data class ChatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val nameKey: String,
    /** The value of a [com.airmesh.mesh.PublicCode]. */
    val code: Long? = null,
    val address: Address? = null,
    val node: String? = null,
    /** The user has the key from its owner. Otherwise it came with the first message. */
    val confirmed: Boolean = false,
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

/** Keys are stored the way they travel. */
class KeyConverters {
    @TypeConverter
    fun fromAddress(address: Address?): ByteArray? = address?.toBytes()

    @TypeConverter
    fun toAddress(bytes: ByteArray?): Address? = bytes?.let(Address::fromBytes)

    @TypeConverter
    fun fromCard(card: Card): ByteArray = card.toBytes()

    @TypeConverter
    fun toCard(bytes: ByteArray): Card = requireNotNull(Card.fromBytes(bytes)) { "card of ${bytes.size} bytes" }
}
