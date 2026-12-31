package com.airmesh.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.airmesh.mesh.Card
import kotlinx.coroutines.flow.Flow

/** One line of the chat list. */
data class ChatSummary(
    val id: Long,
    val name: String,
    val code: Long?,
    val node: String?,
    val draft: String,
    val lastText: String?,
    val lastAt: Long,
    val lastOutgoing: Boolean,
    val lastState: Int,
    val unread: Int,
)

/** A message, with the name of the chat that it is in. */
data class Said(val who: String, val text: String, val at: Long, val outgoing: Boolean, val readAt: Long?)

/** Somebody the owner of the account can write to. */
data class Reachable(val id: Long, val name: String)

/** See [com.airmesh.tools.Tally]. */
data class Counts(val sent: Long, val delivered: Long, val waiting: Long, val received: Long, val relayed: Long, val carrying: Long, val contacts: Int, val known: Int)

data class PhoneStats(
    val node: String,
    val name: String,
    val lastHeard: Long,
    val sent: Int,
    val received: Int,
    val carried: Int,
)

@Dao
interface ChatDao {
    @Query(
        """
        SELECT c.id, c.name, c.code, c.node, c.draft,
            m.text AS lastText,
            COALESCE(CASE WHEN m.outgoing THEN m.at ELSE m.deliveredAt END, c.createdAt) AS lastAt,
            COALESCE(m.outgoing, 0) AS lastOutgoing,
            COALESCE(m.state, 0) AS lastState,
            (SELECT COUNT(*) FROM messages u WHERE u.chatId = c.id AND u.outgoing = 0 AND u.readAt IS NULL) AS unread
        FROM chats c
        LEFT JOIN messages m ON m.id =
            (SELECT l.id FROM messages l WHERE l.chatId = c.id ORDER BY l.rowid DESC LIMIT 1)
        ORDER BY lastAt DESC
        """,
    )
    fun summaries(): Flow<List<ChatSummary>>

    @Query("SELECT * FROM chats WHERE id = :id")
    fun watch(id: Long): Flow<ChatEntity?>

    @Query("SELECT * FROM chats WHERE id = :id")
    suspend fun get(id: Long): ChatEntity?

    @Query("SELECT * FROM chats WHERE node = :node")
    suspend fun byNode(node: String): ChatEntity?

    @Query("SELECT * FROM chats WHERE code = :code")
    suspend fun byCode(code: Long): ChatEntity?

    /** Chats with people whose key is known, but who have not been heard yet. */
    @Query("SELECT * FROM chats WHERE code IS NOT NULL AND address IS NULL")
    suspend fun waiting(): List<ChatEntity>

    /** The latest chat with somebody of that name from the time before public keys. */
    @Query("SELECT * FROM chats WHERE code IS NULL AND nameKey = :nameKey ORDER BY id DESC LIMIT 1")
    suspend fun withoutKey(nameKey: String): ChatEntity?

    /** Those whose key is known, which is everybody that a message can be written to. */
    @Query("SELECT id, name FROM chats WHERE code IS NOT NULL ORDER BY id")
    suspend fun reachable(): List<Reachable>

    @Query("SELECT id, name FROM chats WHERE code IS NOT NULL ORDER BY id")
    fun watchReachable(): Flow<List<Reachable>>

    @Insert
    suspend fun insert(chat: ChatEntity): Long

    @Update
    suspend fun update(chat: ChatEntity)

    @Query("UPDATE chats SET draft = :draft WHERE id = :id")
    suspend fun setDraft(id: Long, draft: String)

    @Query("DELETE FROM chats WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY at, rowid")
    fun inChat(chatId: Long): Flow<List<MessageEntity>>

    /** The newest messages of all chats, for the agent of whoever they belong to. */
    @Query(
        """
        SELECT c.name AS who, m.text AS text, m.at AS at, m.outgoing AS outgoing, m.readAt AS readAt
        FROM messages m JOIN chats c ON c.id = m.chatId
        ORDER BY m.at DESC, m.rowid DESC LIMIT :most
        """,
    )
    suspend fun latest(most: Int): List<Said>

    /** What the mesh has done on this phone, as the statistics count it. */
    @Query(
        """
        SELECT
            (SELECT COALESCE(SUM(sent), 0) FROM days) AS sent,
            (SELECT COUNT(*) FROM messages WHERE outgoing = 1 AND state >= 2) AS delivered,
            (SELECT COUNT(*) FROM messages WHERE outgoing = 1 AND state < 2) AS waiting,
            (SELECT COALESCE(SUM(received), 0) FROM days) AS received,
            (SELECT COALESCE(SUM(carried), 0) FROM days) AS relayed,
            (SELECT COUNT(*) FROM packets WHERE own = 0 AND messageId IS NOT NULL) AS carrying,
            (SELECT COUNT(*) FROM chats) AS contacts,
            (SELECT COUNT(*) FROM phones) AS known
        """,
    )
    suspend fun counts(): Counts

    /** Returns -1 when the message is there already. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: MessageEntity): Long

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun get(id: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE outgoing = 1 AND state < 2 ORDER BY at")
    suspend fun undelivered(): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE outgoing = 1 AND state < 2 AND chatId = :chatId ORDER BY at")
    suspend fun undelivered(chatId: Long): List<MessageEntity>

    @Query("UPDATE messages SET state = MAX(state, 1) WHERE id = :id AND outgoing = 1")
    suspend fun markTravelling(id: String)

    @Query(
        """
        UPDATE messages SET state = MAX(state, 2), path = :path, deliveredAt = COALESCE(deliveredAt, :at)
        WHERE id = :id AND outgoing = 1
        """,
    )
    suspend fun markDelivered(id: String, path: String, at: Long)

    @Query(
        """
        UPDATE messages SET state = 3, readAt = COALESCE(readAt, :at), deliveredAt = COALESCE(deliveredAt, :at)
        WHERE id = :id AND outgoing = 1
        """,
    )
    suspend fun markRead(id: String, at: Long)

    @Query("SELECT * FROM messages WHERE chatId = :chatId AND outgoing = 0 AND readAt IS NULL ORDER BY at")
    suspend fun unread(chatId: Long): List<MessageEntity>

    @Query("UPDATE messages SET readAt = :at WHERE id IN (:ids)")
    suspend fun setSeen(ids: List<String>, at: Long)

    @Query("SELECT id FROM messages WHERE chatId = :chatId AND outgoing = 1 AND state < 2")
    suspend fun openIds(chatId: Long): List<String>

    @Query("UPDATE messages SET chatId = :to WHERE chatId = :from")
    suspend fun move(from: Long, to: Long)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COUNT(*) FROM messages WHERE outgoing = 0 AND readAt IS NULL")
    fun unreadCount(): Flow<Int>
}

@Dao
interface PhoneDao {
    @Query("SELECT * FROM phones WHERE node = :node")
    suspend fun get(node: String): PhoneEntity?

    @Query("SELECT * FROM phones WHERE node = :node")
    fun watch(node: String): Flow<PhoneEntity?>

    @Query("SELECT * FROM phones ORDER BY lastHeard DESC")
    suspend fun all(): List<PhoneEntity>

    @Query("SELECT node, name, lastHeard, sent, received, carried FROM phones ORDER BY lastHeard DESC")
    fun stats(): Flow<List<PhoneStats>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(phone: PhoneEntity): Long

    @Query("UPDATE phones SET name = :name, nameKey = :nameKey, lastHeard = MAX(lastHeard, :heardAt) WHERE node = :node")
    suspend fun update(node: String, name: String, nameKey: String, heardAt: Long)

    @Query("UPDATE phones SET lastHeard = MAX(lastHeard, :heardAt) WHERE node = :node")
    suspend fun touch(node: String, heardAt: Long)

    @Query("UPDATE phones SET sent = sent + 1 WHERE node = :node")
    suspend fun countSent(node: String)

    @Query("UPDATE phones SET received = received + 1 WHERE node = :node")
    suspend fun countReceived(node: String)

    @Query("UPDATE phones SET carried = carried + 1 WHERE node = :node")
    suspend fun countCarried(node: String)

    @Transaction
    suspend fun heard(node: String, name: String, nameKey: String, card: Card, at: Long) {
        insert(PhoneEntity(node, name, nameKey, card, firstHeard = at, lastHeard = at))
        update(node, name, nameKey, at)
    }
}

@Dao
interface DayDao {
    @Query("SELECT * FROM days WHERE day >= :from ORDER BY day")
    fun since(from: Long): Flow<List<DayEntity>>

    @Query("SELECT COALESCE(SUM(sent), 0) AS sent, COALESCE(SUM(received), 0) AS received, COALESCE(SUM(carried), 0) AS carried, 0 AS day FROM days")
    fun total(): Flow<DayEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(day: DayEntity)

    @Query("UPDATE days SET sent = sent + :sent, received = received + :received, carried = carried + :carried WHERE day = :day")
    suspend fun increase(day: Long, sent: Int, received: Int, carried: Int)

    @Transaction
    suspend fun count(day: Long, sent: Int = 0, received: Int = 0, carried: Int = 0) {
        insert(DayEntity(day))
        increase(day, sent, received, carried)
    }
}

@Dao
interface PacketDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun hold(packet: PacketEntity)

    @Query("SELECT * FROM packets WHERE id = :id")
    suspend fun get(id: String): PacketEntity?

    /** Receipts first: they are small and free other phones from carrying messages. */
    @Query("SELECT id FROM packets ORDER BY messageId IS NOT NULL, since")
    suspend fun ids(): List<String>

    @Query("SELECT * FROM packets WHERE messageId = :messageId")
    suspend fun forMessage(messageId: String): List<PacketEntity>

    @Query("DELETE FROM packets WHERE id = :id")
    suspend fun release(id: String)

    @Query("SELECT COUNT(*) FROM packets WHERE own = 0 AND messageId IS NOT NULL")
    fun carriedNow(): Flow<Int>

    @Query("SELECT EXISTS(SELECT 1 FROM seen WHERE id = :id)")
    suspend fun isSeen(id: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markSeen(seen: SeenEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun settle(settled: SettledEntity)

    @Query("SELECT node FROM settled WHERE messageId = :messageId")
    suspend fun settledBy(messageId: String): String?

    @Query("SELECT * FROM announces")
    suspend fun announces(): List<AnnounceEntity>

    @Upsert
    suspend fun holdAnnounce(announce: AnnounceEntity)

    @Query("DELETE FROM seen WHERE until < :now")
    suspend fun forgetSeen(now: Long)

    @Query("DELETE FROM settled WHERE until < :now")
    suspend fun forgetSettled(now: Long)

    @Query("DELETE FROM announces WHERE since < :before")
    suspend fun forgetAnnounces(before: Long)

    @Query("DELETE FROM packets WHERE since < :before AND (own = 0 OR messageId IS NULL)")
    suspend fun dropOld(before: Long)

    @Query("DELETE FROM packets WHERE own = 0 AND id NOT IN (SELECT id FROM packets WHERE own = 0 ORDER BY since DESC LIMIT :keep)")
    suspend fun dropBeyond(keep: Int)

    @Transaction
    suspend fun sweep(now: Long, heldBefore: Long, maxForeign: Int) {
        forgetSeen(now)
        forgetSettled(now)
        forgetAnnounces(heldBefore)
        dropOld(heldBefore)
        dropBeyond(maxForeign)
    }
}
