package com.airmesh.mesh

import android.content.Context
import com.airmesh.agents.Agents
import com.airmesh.agents.ModelHost
import com.airmesh.agents.Workshop
import com.airmesh.data.Account
import com.airmesh.data.AirMeshDatabase
import com.airmesh.data.SettingsStore
import com.airmesh.language.Speech
import com.airmesh.notification.AgentAlerts
import com.airmesh.notification.AgentsLink
import com.airmesh.notification.ChatLink
import com.airmesh.notification.MessageAlerts
import com.airmesh.phone.ReminderLink
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Who uses the app. */
sealed interface Login {
    /** Still being read. */
    data object Unknown : Login

    data object Nobody : Login

    /** Somebody, with their chats and the part of the mesh that works for them. */
    class Session(
        val account: Account,
        val identity: Identity,
        val database: AirMeshDatabase,
        val messenger: Messenger,
        val agents: Agents,
    ) : Login {
        /** The id of the chat, unless it belongs to another account. */
        fun chatOf(link: ChatLink): Long? = link.chatId.takeIf { link.account == identity.node.toString() }

        /** Whether the agents that are to be opened are those of this account. */
        fun owns(link: AgentsLink): Boolean = link.account == identity.node.toString()

        /** Whether a reminder that is due was asked for by this account. */
        fun owns(link: ReminderLink): Boolean = link.account == identity.node.toString()
    }
}

/** Lets one account after the other use the app. Each has its own chats, in a file of its own. */
@Singleton
class Sessions @Inject constructor(
    @ApplicationContext private val context: Context,
    internal val settings: SettingsStore,
    private val speech: Speech,
    /** The model of the phone, which all accounts share. */
    val host: ModelHost,
    /** And the tools of their agents. */
    val workshop: Workshop,
    private val scope: CoroutineScope,
) {
    private val _login = MutableStateFlow<Login>(Login.Unknown)
    val login: StateFlow<Login> = _login.asStateFlow()

    /** Null when nobody is logged in. */
    val current: Login.Session? get() = login.value as? Login.Session

    /** Never closed, because something from the last session may still be reading. */
    private val databases = ConcurrentHashMap<String, AirMeshDatabase>()

    /** Runs for as long as the app lives. */
    suspend fun run() {
        dropLeftovers()
        // Before any agent asks for it, the model of the phone has to be known.
        host.start()
        settings.accounts.map { it.current }.distinctUntilChanged().collectLatest { account ->
            val session = account?.let { enter(it) }
            _login.value = session ?: Login.Nobody
            if (session == null) {
                MessageAlerts.forgetAll(context)
                AgentAlerts.forgetAll(context)
            } else coroutineScope {
                launch { session.agents.run() }
                session.messenger.run(account.name)
            }
        }
    }

    /** Waits until it is certain whether somebody is logged in. */
    suspend fun await(): Login.Session? = login.first { it != Login.Unknown } as? Login.Session

    private suspend fun enter(account: Account): Login.Session? {
        val identity = settings.identity() ?: return null
        val database = databases.getOrPut(account.database) { AirMeshDatabase.open(context, account.database) }
        val alerts = MessageAlerts(context, speech, identity.node.toString())
        val messenger = Messenger(database, identity, settings, alerts, scope)
        val agents = Agents(database, identity, account.name, messenger, host, AgentAlerts(context, speech, identity.node.toString()), workshop)
        messenger.desk = agents
        return Login.Session(account, identity, database, messenger, agents)
    }

    /** With [forget] the account and its chats disappear from this phone. */
    suspend fun leave(forget: Boolean) {
        val session = current ?: return
        settings.logOut(forget)
        // From then on nothing writes to the database any more.
        login.first { it !== session }
        if (forget) withContext(Dispatchers.IO) { session.database.clearAllTables() }
    }

    /** Chats of accounts that were forgotten, in case the app ended before they were deleted. */
    private suspend fun dropLeftovers() = withContext(Dispatchers.IO) {
        val used = settings.accounts.first().databases
        context.databaseList().filter { it.startsWith("airmesh") && it.endsWith(".db") && it !in used }
            .forEach { context.deleteDatabase(it) }
    }
}
