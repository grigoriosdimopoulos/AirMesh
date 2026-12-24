package com.airmesh.data

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.airmesh.mesh.Identity
import com.airmesh.mesh.UserName
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton

data class UserSettings(
    /** Null until the user has introduced themselves. */
    val name: String? = null,
    val vibration: Boolean = true,
    /** Fewer and shorter animations. */
    val calm: Boolean = false,
    /** Message text in notifications. */
    val previews: Boolean = true,
)

@Singleton
class SettingsStore @Inject constructor(@ApplicationContext context: Context) {

    private val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { context.preferencesDataStoreFile("airmesh") },
    )

    val settings: Flow<UserSettings> = store.data.map { values ->
        UserSettings(
            name = values[NAME],
            vibration = values[VIBRATION] ?: true,
            calm = values[CALM] ?: false,
            previews = values[PREVIEWS] ?: true,
        )
    }.distinctUntilChanged()

    /** Returns false when [name] contains nothing usable. */
    suspend fun setName(name: String): Boolean {
        val clean = UserName.clean(name) ?: return false
        store.edit { it[NAME] = clean }
        return true
    }

    suspend fun setVibration(on: Boolean) = set(VIBRATION, on)
    suspend fun setCalm(on: Boolean) = set(CALM, on)
    suspend fun setPreviews(on: Boolean) = set(PREVIEWS, on)

    private suspend fun set(key: Preferences.Key<Boolean>, value: Boolean) {
        store.edit { it[key] = value }
    }

    /** The key pair of this installation, created when first needed. */
    suspend fun identity(): Identity {
        lateinit var identity: Identity
        store.edit { values ->
            identity = restore(values[PRIVATE_KEY], values[PUBLIC_KEY]) ?: Identity.generate().also {
                values[PRIVATE_KEY] = it.export().encode()
                values[PUBLIC_KEY] = it.publicKey.encode()
            }
        }
        return identity
    }

    private fun restore(privateKey: String?, publicKey: String?): Identity? {
        if (privateKey == null || publicKey == null) return null
        return try {
            Identity.restore(privateKey.decode(), publicKey.decode())
        } catch (e: GeneralSecurityException) {
            Log.e("AirMeshSettings", "Stored identity is unusable", e)
            null
        }
    }

    private fun ByteArray.encode() = Base64.encodeToString(this, Base64.NO_WRAP)
    private fun String.decode() = Base64.decode(this, Base64.NO_WRAP)

    private companion object {
        val NAME = stringPreferencesKey("name")
        val VIBRATION = booleanPreferencesKey("vibration")
        val CALM = booleanPreferencesKey("calm")
        val PREVIEWS = booleanPreferencesKey("previews")
        val PRIVATE_KEY = stringPreferencesKey("private_key")
        val PUBLIC_KEY = stringPreferencesKey("public_key")
    }
}
