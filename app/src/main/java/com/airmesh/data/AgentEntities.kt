package com.airmesh.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.airmesh.mesh.Address
import kotlinx.coroutines.flow.Flow

/** Somebody whose agent works for the owner of this account, or was asked to. */
@Entity(tableName = "crew_members")
data class MemberEntity(
    @PrimaryKey val node: String,
    val name: String,
    val address: Address,
    /** A [com.airmesh.agents.Standing] code. */
    val standing: Int,
    /** Whether their agent has said anything about itself yet. The next four are what it said. */
    val introduced: Boolean = false,
    val model: String? = null,
    val gift: String = "",
    val open: Boolean = false,
    val crew: Int = 0,
    val since: Long,
    /** The tools that their phone lends to those it works for, separated by spaces. */
    @ColumnInfo(defaultValue = "") val hands: String = "",
)

/** Somebody the agent of this account works for, or who has asked for it. */
@Entity(tableName = "crew_leads")
data class LeadEntity(
    @PrimaryKey val node: String,
    val name: String,
    val address: Address,
    val standing: Int,
    val since: Long,
)

/** How the owner of this account wants their agent to be. There is one row, with the id 0. */
@Entity(tableName = "agent_habits")
data class HabitsEntity(
    @PrimaryKey val id: Int = 0,
    val open: Boolean = true,
    val sharing: Boolean = true,
    val gift: String = "",
    /** Whether the agent may use the internet for its tools. Nothing else in the app ever does. */
    @ColumnInfo(defaultValue = "0") val online: Boolean = false,
    /**
     * The tools that read what belongs to the owner of the phone and that the owner has switched on, by the
     * names that the agents call them, with a space between them. None of them is on before the owner says so.
     */
    @ColumnInfo(defaultValue = "") val tools: String = "",
)

/** Something the agent was asked to remember: a note, or one thing on a [list]. */
@Entity(tableName = "agent_jots")
data class JotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Empty for a note. */
    val list: String,
    val text: String,
    val at: Long,
)

/**
 * Something the owner asked to be reminded of. With [every] it comes again after that many days, and [at]
 * is the next time.
 */
@Entity(tableName = "agent_reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val at: Long,
    val every: Int,
)

@Entity(tableName = "agent_tasks", indices = [Index("stage")])
data class TaskEntity(
    @PrimaryKey val id: String,
    /** Null for the tasks of the user. */
    val fromNode: String?,
    val text: String,
    val context: String,
    val council: Boolean,
    /** The nodes it came through, separated by spaces. */
    val path: String,
    val budgetMs: Long,
    val hops: Int,
    /** A [com.airmesh.agents.Stage] code. */
    val stage: Int,
    val createdAt: Long,
    val waitUntil: Long?,
    val result: String?,
    val trouble: Int?,
    val finishedAt: Long?,
    val workMs: Long,
    /** It is over, and the user has not looked at it since. */
    @ColumnInfo(defaultValue = "0") val unseen: Boolean = false,
    /** What the agent did with its tools for it, see [com.airmesh.agents.Deed.write]. */
    @ColumnInfo(defaultValue = "") val deeds: String = "",
    /** What it got ready for the owner to set going with a tap, see [com.airmesh.agents.Offer.write]. */
    @ColumnInfo(defaultValue = "") val offers: String = "",
)

/** A task without what only the screens know about it. */
data class TaskCore(
    val id: String,
    val fromNode: String?,
    val text: String,
    val context: String,
    val council: Boolean,
    val path: String,
    val budgetMs: Long,
    val hops: Int,
    val stage: Int,
    val createdAt: Long,
    val waitUntil: Long?,
    val result: String?,
    val trouble: Int?,
    val finishedAt: Long?,
    val workMs: Long,
    val deeds: String,
    val offers: String,
)

@Entity(
    tableName = "agent_parts",
    foreignKeys = [
        ForeignKey(TaskEntity::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("taskId", "position")],
)
data class PartEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val position: Int,
    val helper: String,
    val helperName: String,
    val text: String,
    /** A [com.airmesh.agents.Step] code. */
    val step: Int,
    val shared: Int,
    val result: String?,
    /** Who worked on it and for how long, see [com.airmesh.agents.Credits]. */
    val credit: String?,
    val refusal: Int?,
    val sentAt: Long?,
    val endedAt: Long?,
    /** What was done with tools for it, see [com.airmesh.agents.Deed.write]. */
    @ColumnInfo(defaultValue = "") val deeds: String = "",
)

/** A parcel of the agent that has not been handed to the mesh yet. */
@Entity(tableName = "agent_letters")
class LetterEntity(
    @PrimaryKey val id: String,
    val address: Address,
    val text: String,
    val at: Long,
)

@Dao
interface AgentDao {
    @Query("SELECT * FROM agent_habits WHERE id = 0")
    suspend fun habits(): HabitsEntity?

    @Query("SELECT * FROM agent_habits WHERE id = 0")
    fun watchHabits(): Flow<HabitsEntity?>

    @Upsert
    suspend fun save(habits: HabitsEntity)

    /** Null before the owner of the account has changed anything about their agent. */
    @Query("SELECT online FROM agent_habits WHERE id = 0")
    fun watchOnline(): Flow<Boolean?>

    @Query("SELECT * FROM agent_jots ORDER BY id")
    suspend fun jots(): List<JotEntity>

    @Insert
    suspend fun add(jot: JotEntity): Long

    @Query("DELETE FROM agent_jots WHERE id IN (:ids)")
    suspend fun removeJots(ids: List<Long>)

    @Query("SELECT * FROM agent_reminders ORDER BY at, id")
    suspend fun reminders(): List<ReminderEntity>

    @Query("SELECT * FROM agent_reminders WHERE id = :id")
    suspend fun reminder(id: Long): ReminderEntity?

    @Insert
    suspend fun add(reminder: ReminderEntity): Long

    @Query("UPDATE agent_reminders SET at = :at WHERE id = :id")
    suspend fun moveReminder(id: Long, at: Long)

    @Query("DELETE FROM agent_reminders WHERE id IN (:ids)")
    suspend fun removeReminders(ids: List<Long>)

    @Query("SELECT * FROM crew_members ORDER BY since, node")
    suspend fun members(): List<MemberEntity>

    @Query("SELECT * FROM crew_members ORDER BY since, node")
    fun watchMembers(): Flow<List<MemberEntity>>

    @Query("SELECT * FROM crew_members WHERE node = :node")
    suspend fun member(node: String): MemberEntity?

    @Upsert
    suspend fun save(member: MemberEntity)

    @Query("DELETE FROM crew_members WHERE node = :node")
    suspend fun removeMember(node: String)

    @Query("SELECT * FROM crew_leads ORDER BY since, node")
    suspend fun leads(): List<LeadEntity>

    @Query("SELECT * FROM crew_leads ORDER BY since, node")
    fun watchLeads(): Flow<List<LeadEntity>>

    @Query("SELECT * FROM crew_leads WHERE node = :node")
    suspend fun lead(node: String): LeadEntity?

    @Upsert
    suspend fun save(lead: LeadEntity)

    @Query("DELETE FROM crew_leads WHERE node = :node")
    suspend fun removeLead(node: String)

    @Query("SELECT * FROM agent_tasks WHERE id = :id")
    suspend fun task(id: String): TaskEntity?

    @Query("SELECT * FROM agent_tasks WHERE id = :id")
    fun watchTask(id: String): Flow<TaskEntity?>

    /** Those that are not over, which is every stage before [com.airmesh.agents.Stage.DONE]. */
    @Query("SELECT * FROM agent_tasks WHERE stage < 4 ORDER BY createdAt, rowid")
    suspend fun openTasks(): List<TaskEntity>

    @Query("SELECT COUNT(*) FROM agent_tasks WHERE stage < 4")
    fun watchOpenCount(): Flow<Int>

    /** The tasks of the user, the latest first. */
    @Query("SELECT * FROM agent_tasks WHERE fromNode IS NULL ORDER BY createdAt DESC, rowid DESC")
    fun watchOwn(): Flow<List<TaskEntity>>

    /** What the agent did for others, the latest first. */
    @Query("SELECT * FROM agent_tasks WHERE fromNode IS NOT NULL ORDER BY createdAt DESC, rowid DESC LIMIT :limit")
    fun watchServed(limit: Int): Flow<List<TaskEntity>>

    @Insert(entity = TaskEntity::class, onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(task: TaskCore): Long

    @Update(entity = TaskEntity::class)
    suspend fun update(task: TaskCore)

    @Transaction
    suspend fun save(task: TaskCore) {
        if (insert(task) == -1L) update(task)
    }

    @Query("DELETE FROM agent_tasks WHERE id = :id")
    suspend fun removeTask(id: String)

    @Query("DELETE FROM agent_tasks WHERE fromNode IS NOT NULL AND stage >= 4 AND COALESCE(finishedAt, 0) < :endedBefore")
    suspend fun removeServed(endedBefore: Long)

    @Query("UPDATE agent_tasks SET unseen = :unseen WHERE id = :id")
    suspend fun setUnseen(id: String, unseen: Boolean)

    @Query("SELECT COUNT(*) FROM agent_tasks WHERE unseen")
    fun watchUnseen(): Flow<Int>

    @Query("SELECT * FROM agent_parts WHERE taskId = :taskId ORDER BY position")
    suspend fun parts(taskId: String): List<PartEntity>

    @Query("SELECT * FROM agent_parts WHERE taskId = :taskId ORDER BY position")
    fun watchParts(taskId: String): Flow<List<PartEntity>>

    /** The parts of the tasks that are not over, for what the list says about them. */
    @Query("SELECT p.* FROM agent_parts p JOIN agent_tasks t ON t.id = p.taskId WHERE t.stage < 4 ORDER BY p.position")
    fun watchOpenParts(): Flow<List<PartEntity>>

    @Query("SELECT * FROM agent_parts WHERE id = :id")
    suspend fun part(id: String): PartEntity?

    @Upsert
    suspend fun save(part: PartEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun post(letter: LetterEntity)

    @Query("SELECT * FROM agent_letters ORDER BY rowid LIMIT 16")
    suspend fun letters(): List<LetterEntity>

    @Query("DELETE FROM agent_letters WHERE id = :id")
    suspend fun posted(id: String)
}
