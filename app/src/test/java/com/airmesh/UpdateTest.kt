package com.airmesh

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.performTextInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.airmesh.data.SettingsStore
import com.airmesh.ui.shoot
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.util.ReflectionHelpers
import java.io.File

/** Whoever used version 2.0 keeps their name and their chats, and only has to choose a password. */
class UpdateTest : AppTest() {

    @Test
    fun `the chats are still there and go on once the other key is known`() {
        val ariadne = Friend("Ariadne", world)
        leaveVersionTwo(app)
        allowAll()
        awaitText(string(R.string.entry_upgrade_title, "Odysseus"))
        pass(4_200)
        compose.shoot("story/update", 0.4f)

        press(string(R.string.entry_upgrade_button))
        awaitText(string(R.string.entry_new_title))
        pass(700)
        assertTrue("The name is filled in", shows("Odysseus"))
        field(1).performTextInput(PASSWORD)
        field(2).performTextInput(PASSWORD)
        press(string(R.string.entry_new_button))
        awaitText(string(R.string.key_new_title))
        pass(3_400)
        press(string(R.string.key_new_button))

        awaitText("See you at the harbour")
        pass(1_200)
        startService()
        compose.shoot("story/update-chats", 0.4f)
        tap("See you at the harbour")
        awaitText(string(R.string.chat_locked_text))
        assertTrue(shows("On my way"))
        pass(900)
        compose.shoot("story/update-locked", 0.4f)

        press(string(R.string.chat_locked_button))
        enterKey(ariadne.key)
        awaitText(string(R.string.write_hint))
        pass(900)
        assertFalse(shows(string(R.string.chat_locked_text)))
        send("With the new key")
        ariadne.meet(app)
        // What was still on its way arrives as well.
        until("both have arrived") { ariadne.inbox.size == 2 }
        assertEquals(listOf("Are you there?", "With the new key"), ariadne.inbox.map { it.text })
        awaitMark(R.string.state_delivered)
    }

    companion object {
        /** The files that version 2.0.3 has left behind. */
        fun leaveVersionTwo(app: AirMeshApp) {
            writeOldDatabase(app, "airmesh.db")
            val settings = ReflectionHelpers.getField<SettingsStore>(app.sessions, "settings")
            val store = ReflectionHelpers.getField<DataStore<Preferences>>(settings, "store")
            runBlocking {
                store.edit {
                    it[stringPreferencesKey("name")] = "Odysseus"
                    it[stringPreferencesKey("private_key")] = "AAAA"
                    it[stringPreferencesKey("public_key")] = "AAAA"
                }
            }
        }

        /** A file as an earlier version of the app has left it, built from what Room has written down about that version. */
        fun writeDatabase(context: Context, name: String, version: Int, fill: (SQLiteDatabase) -> Unit) {
            val schema = JSONObject(File("schemas/com.airmesh.data.AirMeshDatabase/$version.json").readText()).getJSONObject("database")
            val file = context.getDatabasePath(name).apply { parentFile!!.mkdirs() }
            SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                val tables = schema.getJSONArray("entities")
                for (table in List(tables.length(), tables::getJSONObject)) {
                    fun String.named() = replace("\${TABLE_NAME}", table.getString("tableName"))
                    db.execSQL(table.getString("createSql").named())
                    val indices = table.optJSONArray("indices") ?: continue
                    for (index in List(indices.length(), indices::getJSONObject)) db.execSQL(index.getString("createSql").named())
                }
                val queries = schema.getJSONArray("setupQueries")
                for (query in List(queries.length(), queries::getString)) db.execSQL(query)
                db.version = version
                fill(db)
            }
        }

        /** What version 2.0.3 knew. */
        fun writeOldDatabase(context: Context, name: String) = writeDatabase(context, name, version = 2) { db ->
            db.execSQL("INSERT INTO chats VALUES (1, 'Ariadne', 'ariadne', '00112233445566aa', 1000, '')")
            db.execSQL("INSERT INTO chats VALUES (2, 'Nikos', 'nikos', NULL, 2000, 'half a thought')")
            db.execSQL("INSERT INTO phones VALUES ('00112233445566aa', 'Ariadne', 'ariadne', x'00', 1, 2, 3, 4, 5)")
            fun message(id: Int, chat: Int, outgoing: Int, text: String, state: Int) = db.execSQL(
                "INSERT INTO messages VALUES ('00000000-0000-0000-0000-00000000000$id', $chat, $outgoing, '$text', ${id * 1000}, $state, 1, NULL, '', NULL, NULL)",
            )
            message(1, 1, 0, "On my way", 2)
            message(2, 1, 1, "Are you there?", 1)
            message(3, 1, 0, "See you at the harbour", 2)
            message(4, 2, 1, "Nobody has met him yet", 0)
            db.execSQL("INSERT INTO packets VALUES ('p', NULL, 1, 5, x'00')")
            db.execSQL("INSERT INTO announces VALUES ('00112233445566aa', 5, x'00')")
            db.execSQL("INSERT INTO seen VALUES ('p', 99)")
            db.execSQL("INSERT INTO settled VALUES ('m', '00112233445566aa', 99)")
            db.execSQL("INSERT INTO days VALUES (20000, 7, 8, 9)")
        }
    }
}
