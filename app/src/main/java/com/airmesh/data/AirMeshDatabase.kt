package com.airmesh.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** The chats of one account and what its phone carries for the mesh. */
@Database(
    entities = [
        PhoneEntity::class,
        ChatEntity::class,
        MessageEntity::class,
        PacketEntity::class,
        AnnounceEntity::class,
        SeenEntity::class,
        SettledEntity::class,
        DayEntity::class,
        MemberEntity::class,
        LeadEntity::class,
        HabitsEntity::class,
        TaskEntity::class,
        PartEntity::class,
        LetterEntity::class,
        JotEntity::class,
        ReminderEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
@TypeConverters(KeyConverters::class)
abstract class AirMeshDatabase : RoomDatabase() {
    abstract fun chats(): ChatDao
    abstract fun messages(): MessageDao
    abstract fun phones(): PhoneDao
    abstract fun packets(): PacketDao
    abstract fun days(): DayDao
    abstract fun agents(): AgentDao

    companion object {
        fun open(context: Context, file: String): AirMeshDatabase =
            Room.databaseBuilder(context, AirMeshDatabase::class.java, file)
                // Version 1 could not deliver messages, so there is nothing in it worth keeping.
                .fallbackToDestructiveMigrationFrom(1)
                .addMigrations(ToAccounts, ToAgents, ToTools, ToSenses, ToActs)
                .build()
    }
}

/**
 * From phones with a key that nobody saw to people with a password and a public key. Everybody has a
 * new key since then. So the chats stay, but each needs the public key of the other to go on, and
 * nothing that was still travelling under the old keys can arrive any more.
 */
internal object ToAccounts : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) = listOf(
        "DROP TABLE phones",
        "CREATE TABLE phones (node TEXT NOT NULL, name TEXT NOT NULL, nameKey TEXT NOT NULL, card BLOB NOT NULL, " +
            "firstHeard INTEGER NOT NULL, lastHeard INTEGER NOT NULL, sent INTEGER NOT NULL, received INTEGER NOT NULL, " +
            "carried INTEGER NOT NULL, PRIMARY KEY(node))",
        "CREATE INDEX index_phones_nameKey ON phones (nameKey)",

        "CREATE TABLE new_chats (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, nameKey TEXT NOT NULL, " +
            "code INTEGER, address BLOB, node TEXT, confirmed INTEGER NOT NULL, createdAt INTEGER NOT NULL, draft TEXT NOT NULL)",
        "INSERT INTO new_chats (id, name, nameKey, confirmed, createdAt, draft) " +
            "SELECT id, name, nameKey, 0, createdAt, draft FROM chats",
        "DROP TABLE chats",
        "ALTER TABLE new_chats RENAME TO chats",
        "CREATE INDEX index_chats_nameKey ON chats (nameKey)",
        "CREATE UNIQUE INDEX index_chats_code ON chats (code)",
        "CREATE UNIQUE INDEX index_chats_node ON chats (node)",

        "CREATE TABLE new_messages (id TEXT NOT NULL, chatId INTEGER NOT NULL, outgoing INTEGER NOT NULL, text TEXT NOT NULL, " +
            "at INTEGER NOT NULL, state INTEGER NOT NULL, path TEXT NOT NULL, deliveredAt INTEGER, readAt INTEGER, " +
            "PRIMARY KEY(id), FOREIGN KEY(chatId) REFERENCES chats(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        // Oldest first, because the order of the rows is what tells which one is the latest.
        "INSERT INTO new_messages SELECT id, chatId, outgoing, text, at, state, path, deliveredAt, readAt FROM messages ORDER BY rowid",
        "DROP TABLE messages",
        "ALTER TABLE new_messages RENAME TO messages",
        "CREATE INDEX index_messages_chatId_at ON messages (chatId, at)",

        "DELETE FROM packets",
        "DELETE FROM announces",
        "DELETE FROM seen",
        "DELETE FROM settled",
    ).forEach(db::execSQL)
}

/** Agents came with version 3.1: who works for whom, the tasks, and the parcels that are still to be sent. */
internal object ToAgents : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) = listOf(
        "CREATE TABLE crew_members (node TEXT NOT NULL, name TEXT NOT NULL, address BLOB NOT NULL, standing INTEGER NOT NULL, " +
            "introduced INTEGER NOT NULL, model TEXT, gift TEXT NOT NULL, open INTEGER NOT NULL, crew INTEGER NOT NULL, " +
            "since INTEGER NOT NULL, PRIMARY KEY(node))",
        "CREATE TABLE crew_leads (node TEXT NOT NULL, name TEXT NOT NULL, address BLOB NOT NULL, standing INTEGER NOT NULL, " +
            "since INTEGER NOT NULL, PRIMARY KEY(node))",
        "CREATE TABLE agent_habits (id INTEGER NOT NULL, open INTEGER NOT NULL, sharing INTEGER NOT NULL, gift TEXT NOT NULL, " +
            "PRIMARY KEY(id))",
        "CREATE TABLE agent_tasks (id TEXT NOT NULL, fromNode TEXT, text TEXT NOT NULL, context TEXT NOT NULL, council INTEGER NOT NULL, " +
            "path TEXT NOT NULL, budgetMs INTEGER NOT NULL, hops INTEGER NOT NULL, stage INTEGER NOT NULL, createdAt INTEGER NOT NULL, " +
            "waitUntil INTEGER, result TEXT, trouble INTEGER, finishedAt INTEGER, workMs INTEGER NOT NULL, " +
            "unseen INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(id))",
        "CREATE INDEX index_agent_tasks_stage ON agent_tasks (stage)",
        "CREATE TABLE agent_parts (id TEXT NOT NULL, taskId TEXT NOT NULL, position INTEGER NOT NULL, helper TEXT NOT NULL, " +
            "helperName TEXT NOT NULL, text TEXT NOT NULL, step INTEGER NOT NULL, shared INTEGER NOT NULL, result TEXT, credit TEXT, " +
            "refusal INTEGER, sentAt INTEGER, endedAt INTEGER, PRIMARY KEY(id), " +
            "FOREIGN KEY(taskId) REFERENCES agent_tasks(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        "CREATE INDEX index_agent_parts_taskId_position ON agent_parts (taskId, position)",
        "CREATE TABLE agent_letters (id TEXT NOT NULL, address BLOB NOT NULL, text TEXT NOT NULL, at INTEGER NOT NULL, PRIMARY KEY(id))",
    ).forEach(db::execSQL)
}

/**
 * Tools came with version 3.2: whether the agent may use the internet for them, what it did with them
 * for a task, and which ones the phones of others lend.
 */
internal object ToTools : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) = listOf(
        "ALTER TABLE agent_habits ADD COLUMN online INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE agent_tasks ADD COLUMN deeds TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE agent_parts ADD COLUMN deeds TEXT NOT NULL DEFAULT ''",
        "ALTER TABLE crew_members ADD COLUMN hands TEXT NOT NULL DEFAULT ''",
    ).forEach(db::execSQL)
}

/**
 * With version 3.3 the agent reads what is on the phone, where its owner lets it: which of those tools are
 * switched on, and what it was asked to remember.
 */
internal object ToSenses : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) = listOf(
        "ALTER TABLE agent_habits ADD COLUMN tools TEXT NOT NULL DEFAULT ''",
        "CREATE TABLE agent_jots (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, list TEXT NOT NULL, text TEXT NOT NULL, at INTEGER NOT NULL)",
    ).forEach(db::execSQL)
}

/**
 * With version 3.4 the agent does things on the phone as well: what it reminds its owner of, and what it
 * got ready for them to set going with a tap.
 */
internal object ToActs : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) = listOf(
        "ALTER TABLE agent_tasks ADD COLUMN offers TEXT NOT NULL DEFAULT ''",
        "CREATE TABLE agent_reminders (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, text TEXT NOT NULL, at INTEGER NOT NULL, every INTEGER NOT NULL)",
    ).forEach(db::execSQL)
}
