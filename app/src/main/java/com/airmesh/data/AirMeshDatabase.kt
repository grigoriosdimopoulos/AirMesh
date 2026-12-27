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
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(KeyConverters::class)
abstract class AirMeshDatabase : RoomDatabase() {
    abstract fun chats(): ChatDao
    abstract fun messages(): MessageDao
    abstract fun phones(): PhoneDao
    abstract fun packets(): PacketDao
    abstract fun days(): DayDao

    companion object {
        fun open(context: Context, file: String): AirMeshDatabase =
            Room.databaseBuilder(context, AirMeshDatabase::class.java, file)
                // Version 1 could not deliver messages, so there is nothing in it worth keeping.
                .fallbackToDestructiveMigrationFrom(1)
                .addMigrations(ToAccounts)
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
