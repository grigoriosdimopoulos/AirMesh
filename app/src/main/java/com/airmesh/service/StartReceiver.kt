package com.airmesh.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.airmesh.data.SettingsStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Brings the mesh back after a restart of the phone, an update of the app or the end of the service. */
@AndroidEntryPoint
class StartReceiver : BroadcastReceiver() {

    @Inject lateinit var settings: SettingsStore
    @Inject lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                if (settings.settings.first().name != null) MeshService.start(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REVIVE = "com.airmesh.REVIVE"
    }
}
