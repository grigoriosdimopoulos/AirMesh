package com.airmesh.agents

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.airmesh.BuildConfig
import com.airmesh.language.Speech
import com.airmesh.tools.Hands
import com.airmesh.tools.HttpWeb
import com.airmesh.tools.Web
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where the agents of this phone get their tools: something to compute with, and several ways to look
 * things up on the internet.
 *
 * Nothing else in the app goes online, and the tools only do when the owner of an account has said so.
 * Messages never do.
 */
@Singleton
class Workshop @Inject constructor(@ApplicationContext private val context: Context, private val speech: Speech) {
    private val _connected = MutableStateFlow(false)

    /** Whether the phone has a way to the internet at this moment. */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /** How the tools get to the internet. A test puts something here that never leaves the phone. */
    @Volatile var web: (allowed: () -> Boolean) -> Web = { allowed -> HttpWeb(AGENT, ::tongues, allowed) }

    /**
     * How long a way to the internet has to be there, or gone, before those the agent works for are told
     * that its tools can be borrowed, or not any more. A phone on a train finds and loses its way all the time.
     */
    @Volatile var settlesMs = 15_000L

    init {
        watch()
    }

    /** The tools of one agent, which goes online as long as [mayGoOnline] says so and there is a way. */
    fun tools(mayGoOnline: () -> Boolean): List<Tool> =
        Hands.all(web { mayGoOnline() && connected.value }, ::locale, ZoneId::systemDefault)

    private fun locale(): Locale = speech.context.resources.configuration.locales[0]

    /** The languages of the owner as a browser would say them, so that what comes back can be read. */
    private fun tongues(): String {
        // Nobody writes pages in the Greek of Homer.
        val language = locale().language.let { if (it == "grc") "el" else it }
        return if (language == "en") "en" else "$language,en;q=0.7"
    }

    private fun watch() {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        try {
            checkNotNull(manager).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                // Whether the internet is really behind it shows when something is asked for. A network that
                // keeps its checks to itself is still a way out.
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    _connected.value = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }

                override fun onLost(network: Network) {
                    _connected.value = false
                }
            })
        } catch (e: RuntimeException) {
            // Then every try shows whether there is a way.
            Log.w(TAG, "Nobody tells this app about the network", e)
            _connected.value = true
        }
    }

    private companion object {
        const val TAG = "AirMeshWorkshop"

        /** What the app calls itself to those it asks. Nothing about the phone or its owner is in it. */
        val AGENT = "AirMesh/${BuildConfig.VERSION_NAME} (Android)"
    }
}
