package com.airmesh.data

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.airmesh.mesh.Identity
import com.airmesh.mesh.PublicCode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton

data class UserSettings(
    val vibration: Boolean = true,
    /** Fewer and shorter animations. */
    val calm: Boolean = false,
    /** Message text in notifications. */
    val previews: Boolean = true,
)

/** What this phone thinks with. */
data class AgentSettings(
    /** The file of the model that the user has chosen. */
    val model: String? = null,
    /** The model that was put away because the app did not survive it. */
    val fallen: String? = null,
)

/** Somebody who has logged in on this phone before. The password is not kept anywhere. */
data class Account(
    val name: String,
    val code: PublicCode,
    /** The file with their chats. */
    val database: String,
)

data class Accounts(
    val known: List<Account> = emptyList(),
    /** Who is logged in. */
    val current: Account? = null,
    /** The name of the user from the time before passwords, as long as they have not chosen one. */
    val nameWithoutPassword: String? = null,
) {
    /** The files with all their chats. */
    val databases: Set<String>
        get() = known.mapTo(HashSet()) { it.database }.apply { if (nameWithoutPassword != null) add(OLD_DATABASE) }
}

/** Up to version 2.0.3 there was only this one. */
private const val OLD_DATABASE = "airmesh.db"

@Singleton
class SettingsStore @Inject constructor(@ApplicationContext context: Context) {

    private val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { context.preferencesDataStoreFile("airmesh") },
    )

    val settings: Flow<UserSettings> = store.data.map { values ->
        UserSettings(
            vibration = values[VIBRATION] ?: true,
            calm = values[CALM] ?: false,
            previews = values[PREVIEWS] ?: true,
        )
    }.distinctUntilChanged()

    val accounts: Flow<Accounts> = store.data.map { values ->
        val known = values.readAccounts()
        Accounts(
            known = known,
            current = known.firstOrNull { it.code.digits == values[CURRENT] },
            nameWithoutPassword = values[OLD_NAME],
        )
    }.distinctUntilChanged()

    val agent: Flow<AgentSettings> = store.data.map { AgentSettings(it[AGENT_MODEL], it[AGENT_FALLEN]) }.distinctUntilChanged()

    suspend fun chooseModel(file: String?, fallen: String? = null) {
        store.edit { values ->
            if (file == null) values.remove(AGENT_MODEL) else values[AGENT_MODEL] = file
            if (fallen == null) values.remove(AGENT_FALLEN) else values[AGENT_FALLEN] = fallen
            values.remove(AGENT_DEATHS)
        }
    }

    /** The app ended while the model was thinking. Returns how often that has happened in a row. */
    suspend fun modelFailed(): Int = store.edit { it[AGENT_DEATHS] = (it[AGENT_DEATHS] ?: 0) + 1 }[AGENT_DEATHS] ?: 0

    suspend fun modelWorked() {
        if (store.data.first()[AGENT_DEATHS] != null) store.edit { it.remove(AGENT_DEATHS) }
    }

    suspend fun setVibration(on: Boolean) = set(VIBRATION, on)
    suspend fun setCalm(on: Boolean) = set(CALM, on)
    suspend fun setPreviews(on: Boolean) = set(PREVIEWS, on)

    private suspend fun set(key: Preferences.Key<Boolean>, value: Boolean) {
        store.edit { it[key] = value }
    }

    /** The keys of whoever is logged in. */
    suspend fun identity(): Identity? {
        val stored = store.data.first()[IDENTITY] ?: return null
        return try {
            Identity.restore(Base64.decode(stored, Base64.NO_WRAP))
        } catch (e: GeneralSecurityException) {
            Log.e("AirMeshSettings", "The stored keys are unusable", e)
            null
        }
    }

    /** From now on [identity] uses the app, also after a restart of the phone. */
    suspend fun logIn(name: String, identity: Identity) {
        store.edit { values ->
            val code = identity.address.code
            val known = values.readAccounts()
            // Whoever is first after the update gets the chats from before.
            val database = known.firstOrNull { it.code == code }?.database
                ?: if (values[OLD_NAME] != null) OLD_DATABASE else "airmesh-${identity.node}.db"
            values.writeAccounts(known.filter { it.code != code } + Account(name, code, database))
            values[CURRENT] = code.digits
            values[IDENTITY] = Base64.encodeToString(identity.export(), Base64.NO_WRAP)
            listOf(OLD_NAME, OLD_PRIVATE_KEY, OLD_PUBLIC_KEY).forEach { values.remove(it) }
        }
    }

    /** With [forget] this phone does not even remember that there was such an account. */
    suspend fun logOut(forget: Boolean) {
        store.edit { values ->
            if (forget) values.writeAccounts(values.readAccounts().filter { it.code.digits != values[CURRENT] })
            values.remove(CURRENT)
            values.remove(IDENTITY)
        }
    }

    private fun Preferences.readAccounts(): List<Account> {
        val stored = JSONArray(this[ACCOUNTS] ?: return emptyList())
        return List(stored.length()) { stored.getJSONObject(it) }.mapNotNull { account ->
            val code = PublicCode.of(account.getLong("code")) ?: return@mapNotNull null
            Account(account.getString("name"), code, account.getString("database"))
        }
    }

    private fun MutablePreferences.writeAccounts(accounts: List<Account>) {
        this[ACCOUNTS] = JSONArray(
            accounts.map { JSONObject().put("name", it.name).put("code", it.code.value).put("database", it.database) },
        ).toString()
    }

    private companion object {
        val VIBRATION = booleanPreferencesKey("vibration")
        val CALM = booleanPreferencesKey("calm")
        val PREVIEWS = booleanPreferencesKey("previews")
        val ACCOUNTS = stringPreferencesKey("accounts")
        val CURRENT = stringPreferencesKey("current")
        val IDENTITY = stringPreferencesKey("identity")
        val AGENT_MODEL = stringPreferencesKey("agent_model")
        val AGENT_FALLEN = stringPreferencesKey("agent_fallen")
        val AGENT_DEATHS = intPreferencesKey("agent_deaths")

        // Up to version 2.0.3 a phone had one user, whose key nobody had to know.
        val OLD_NAME = stringPreferencesKey("name")
        val OLD_PRIVATE_KEY = stringPreferencesKey("private_key")
        val OLD_PUBLIC_KEY = stringPreferencesKey("public_key")
    }
}
