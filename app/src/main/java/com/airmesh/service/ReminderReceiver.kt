package com.airmesh.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.airmesh.mesh.Login
import com.airmesh.mesh.Sessions
import com.airmesh.phone.ReminderLink
import com.airmesh.phone.Waker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * The phone says that the time of a reminder has come. The app may have been asleep until this moment,
 * so it first finds out who uses it: a reminder is only for the one who asked for it.
 */
@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {

    @Inject lateinit var sessions: Sessions
    @Inject lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val link = ReminderLink.readFrom(intent) ?: return
        // Nothing when somebody calls this who is not Android.
        val pending: PendingResult? = goAsync()
        scope.launch {
            try {
                val login = withTimeoutOrNull(WAIT_MS) { sessions.login.first { it != Login.Unknown } }
                when {
                    // The phone gives the app only so long to answer. Rather than show somebody what was meant for another, it asks again.
                    login == null -> Waker(context).set(link, System.currentTimeMillis() + AGAIN_MS)
                    login is Login.Session && login.owns(link) -> login.agents.remind(link.id)
                }
            } finally {
                pending?.finish()
            }
        }
    }

    private companion object {
        const val WAIT_MS = 7_000L
        const val AGAIN_MS = 60_000L
    }
}
