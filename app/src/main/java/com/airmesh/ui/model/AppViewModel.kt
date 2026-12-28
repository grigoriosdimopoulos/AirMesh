package com.airmesh.ui.model

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import com.airmesh.bluetooth.MeshRadio
import com.airmesh.bluetooth.RadioEnvironment
import com.airmesh.data.Accounts
import com.airmesh.data.SettingsStore
import com.airmesh.data.UserSettings
import com.airmesh.language.Language
import com.airmesh.language.Speech
import com.airmesh.mesh.Beacon
import com.airmesh.mesh.Identity
import com.airmesh.mesh.Login
import com.airmesh.mesh.Sessions
import com.airmesh.mesh.UserName
import com.airmesh.service.MeshService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** What the app needs no matter who uses it. */
@HiltViewModel
class AppViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    store: SettingsStore,
    private val environment: RadioEnvironment,
    private val sessions: Sessions,
    private val speech: Speech,
    private val scope: CoroutineScope,
) : ViewModel() {

    /** Null until they have been read. */
    val settings: StateFlow<UserSettings?> = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val login: StateFlow<Login> = sessions.login
    val language: StateFlow<Language?> = speech.chosen

    private val _allowed = MutableStateFlow(RadioEnvironment.hasPermissions(context))
    val allowed: StateFlow<Boolean> = _allowed.asStateFlow()

    /** The view models of one account must not live on in the next one. */
    private val owners = HashMap<Login.Session, SessionOwner>()

    private class SessionOwner : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    init {
        viewModelScope.launch { login.collect { if (it is Login.Session) MeshService.start(context) } }
    }

    /** Permissions change without notice, so this is called whenever they may have. */
    fun refresh() {
        environment.refresh()
        _allowed.value = RadioEnvironment.hasPermissions(context)
        if (login.value is Login.Session) MeshService.start(context)
    }

    fun speak(language: Language) = speech.choose(language)

    /** With [forget] the account and its chats disappear from this phone. */
    fun logOut(forget: Boolean) {
        scope.launch { sessions.leave(forget) }
    }

    fun ownerFor(session: Login.Session): ViewModelStoreOwner = owners.getOrPut(session) { SessionOwner() }

    /** Called when the screens of [session] are gone, which also happens when the phone is turned. */
    fun release(session: Login.Session) {
        if (login.value !== session) owners.remove(session)?.viewModelStore?.clear()
    }

    override fun onCleared() = owners.values.forEach { it.viewModelStore.clear() }
}

/** Turns a name and a password into an account. */
@HiltViewModel
class EntryViewModel @Inject constructor(
    private val store: SettingsStore, private val radio: MeshRadio, sessions: Sessions,
) : ViewModel() {

    /** Null until they have been read. */
    val accounts: StateFlow<Accounts?> = store.accounts.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Not part of the state that Android saves, because that ends up on the disk.
    var password by mutableStateOf("")
    var repeated by mutableStateOf("")

    private val _forging = MutableStateFlow<Forging>(Forging.Idle)
    val forging: StateFlow<Forging> = _forging.asStateFlow()

    private class Account(val name: String, val identity: Identity)

    private var work: Job? = null
    private var forged: Account? = null

    init {
        viewModelScope.launch {
            var inside = false
            sessions.login.collect { login ->
                // The screen keeps showing the key until it has given way to the app.
                if (inside && login == Login.Nobody) reset()
                inside = login is Login.Session
                if (inside) clearPassword()
            }
        }
    }

    /** A new account, unless somebody has this name already. */
    fun create(name: String) = forge(name) { clean ->
        val neighbours = async { radio.listen(LISTEN_MS) }
        val identity = derive(clean)
        val known = knownAs(clean)
        _forging.value = Forging.Running(1f, listening = true)
        when {
            // They have been here before.
            known?.code == identity.address.code -> done(Account(known.name, identity), isNew = false, certain = true)
            known != null -> Forging.Refused(Refusal.TAKEN_HERE)
            neighbours.await().any { it.node != identity.node && isHeardAs(it.name, clean) } ->
                Forging.Refused(Refusal.TAKEN_NEARBY)
            else -> done(Account(clean, identity), isNew = true, certain = true)
        }
    }

    fun logIn(name: String) = forge(name) { clean ->
        val identity = derive(clean)
        val known = knownAs(clean)
        if (known != null && known.code != identity.address.code) Forging.Refused(Refusal.WRONG_PASSWORD)
        else done(Account(known?.name ?: clean, identity), isNew = false, certain = known != null)
    }

    /** Lets the user in with the account that has just been forged. */
    fun accept() {
        val account = forged ?: return
        viewModelScope.launch { store.logIn(account.name, account.identity) }
    }

    /** Back to the beginning, with another try or another name. */
    fun reset() {
        work?.cancel()
        forged = null
        _forging.value = Forging.Idle
    }

    fun clearPassword() {
        password = ""
        repeated = ""
    }

    private fun forge(name: String, action: suspend CoroutineScope.(name: String) -> Forging) {
        val clean = UserName.clean(name) ?: return
        reset()
        _forging.value = Forging.Running(0f)
        work = viewModelScope.launch { _forging.value = action(clean) }
    }

    private suspend fun derive(name: String): Identity {
        val password = password
        return withContext(Dispatchers.Default) {
            Identity.of(name, password) { share ->
                // It cannot be interrupted from outside, and once nobody waits for the key any more,
                // neither its memory nor its news are wanted.
                ensureActive()
                _forging.update { if (it is Forging.Running) Forging.Running(share) else it }
            }
        }
    }

    private suspend fun knownAs(name: String) = store.accounts.first().known.firstOrNull { UserName.same(it.name, name) }

    /** There is little room in an advertisement, so long names are cut off. */
    private fun isHeardAs(heard: String?, name: String): Boolean =
        heard != null && Beacon.heardAs(name)?.let { UserName.same(it, heard) } == true

    private fun done(account: Account, isNew: Boolean, certain: Boolean): Forging {
        forged = account
        return Forging.Done(OwnCard(account.name, account.identity.address.code.toString()), isNew, certain)
    }

    private companion object {
        /** Long enough to hear every phone in reach. */
        const val LISTEN_MS = 4_000L
    }
}
