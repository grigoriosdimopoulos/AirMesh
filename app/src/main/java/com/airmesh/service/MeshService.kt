package com.airmesh.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.airmesh.bluetooth.MeshRadio
import com.airmesh.bluetooth.RadioEnvironment
import com.airmesh.data.SettingsStore
import com.airmesh.mesh.Messenger
import com.airmesh.notification.StatusNotice
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Keeps the radio running while the app is not on screen. */
@AndroidEntryPoint
class MeshService : Service() {

    @Inject lateinit var radio: MeshRadio
    @Inject lateinit var messenger: Messenger
    @Inject lateinit var settings: SettingsStore
    @Inject lateinit var environment: RadioEnvironment
    @Inject lateinit var notice: StatusNotice

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var work: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!enterForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Permissions may have been granted since the last time.
        environment.refresh()
        if (work == null) work = scope.launch { run() }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun run() {
        val name = settings.settings.map { it.name }.filterNotNull().stateIn(scope)
        val node = settings.identity().node
        scope.launch {
            combine(messenger.peers, environment.obstacle) { peers, obstacle -> peers.size to obstacle }
                .distinctUntilChanged()
                .collect { (peers, obstacle) -> notice.update(peers, obstacle) }
        }
        radio.run(node, name, messenger.links, messenger::linkedNodes)
    }

    private fun enterForeground(): Boolean = try {
        val type = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> 0
            // Android 10 and 11 hide scan results from services that do not declare the use of location.
            RadioEnvironment.needsLocation ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        }
        val notification = notice.build(messenger.peers.value.size, environment.obstacle.value)
        ServiceCompat.startForeground(this, StatusNotice.ID, notification, type)
        true
    } catch (e: IllegalStateException) {
        Log.w(TAG, "Android does not allow the service right now", e)
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "A permission is missing", e)
        false
    }

    companion object {
        private const val TAG = "AirMeshService"
        private const val REVIVE_EVERY_MS = 15 * 60 * 1000L

        /** Does nothing without the Bluetooth permissions. Harmless when the service runs already. */
        fun start(context: Context) {
            if (!RadioEnvironment.hasPermissions(context)) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, MeshService::class.java))
            } catch (e: IllegalStateException) {
                // From Android 12 on, only an app on screen or one exempt from battery saving may do this.
                Log.w(TAG, "Could not start from the background", e)
            }
            reviveRegularly(context)
        }

        /** Some manufacturers end services after a while, whatever Android promises. */
        private fun reviveRegularly(context: Context) {
            val intent = Intent(context, StartReceiver::class.java).setAction(StartReceiver.ACTION_REVIVE)
            val pending = PendingIntent.getBroadcast(
                context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            context.getSystemService(AlarmManager::class.java).setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + REVIVE_EVERY_MS,
                REVIVE_EVERY_MS,
                pending,
            )
        }
    }
}
