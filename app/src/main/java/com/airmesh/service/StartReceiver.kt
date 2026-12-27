package com.airmesh.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.airmesh.data.SettingsStore
import com.airmesh.mesh.Sessions
import com.airmesh.notification.StatusNotice
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Brings the mesh back after a restart of the phone, an update of the app or the end of the service. */
@AndroidEntryPoint
class StartReceiver : BroadcastReceiver() {

    @Inject lateinit var sessions: Sessions
    @Inject lateinit var settings: SettingsStore
    @Inject lateinit var notice: StatusNotice
    @Inject lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                if (sessions.await() != null) MeshService.start(context)
                // Until they have a password nothing can arrive, and nobody would know why.
                else if (settings.accounts.first().nameWithoutPassword != null) notice.askForPassword()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REVIVE = "com.airmesh.REVIVE"
    }
}
