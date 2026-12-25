package com.airmesh.bluetooth

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Watches everything outside the app that Bluetooth depends on. */
@Singleton
class RadioEnvironment @Inject constructor(@ApplicationContext private val context: Context) {

    val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    private val _obstacle = MutableStateFlow(findObstacle())

    /** The first thing the user has to take care of, or null when the radio can run. */
    val obstacle: StateFlow<Obstacle?> = _obstacle.asStateFlow()

    private val _interruptions = MutableStateFlow(0)

    /**
     * Grows whenever Bluetooth was off. It may be on again before the news gets here, so that there is
     * no [obstacle], but nothing that was started before works any more.
     */
    val interruptions: StateFlow<Int> = _interruptions.asStateFlow()

    init {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_ON)
                if (state == BluetoothAdapter.STATE_OFF) _interruptions.value++
                refresh()
            }
        }
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (needsLocation) filter.addAction(LocationManager.MODE_CHANGED_ACTION)
        // Only the system may send these. But the part of it that does is an app of its own on some phones.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    /** Permissions change without a broadcast, so the screens call this when they return to the front. */
    fun refresh() {
        _obstacle.value = findObstacle()
    }

    private fun findObstacle(): Obstacle? = when {
        adapter == null || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) ->
            Obstacle.UNSUPPORTED
        !hasPermissions(context) -> Obstacle.PERMISSION
        adapter.state != BluetoothAdapter.STATE_ON -> Obstacle.BLUETOOTH_OFF
        needsLocation && !isLocationOn() -> Obstacle.LOCATION_OFF
        else -> null
    }

    private fun isLocationOn(): Boolean {
        val manager = context.getSystemService(LocationManager::class.java) ?: return true
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    companion object {
        /** Up to Android 11 the system hides scan results unless location is allowed and switched on. */
        val needsLocation = Build.VERSION.SDK_INT < Build.VERSION_CODES.S

        val permissions: List<String> =
            if (needsLocation) {
                listOf(Manifest.permission.ACCESS_FINE_LOCATION)
            } else {
                listOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_CONNECT,
                )
            }

        fun hasPermissions(context: Context): Boolean = permissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}
