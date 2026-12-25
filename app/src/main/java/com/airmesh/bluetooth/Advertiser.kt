package com.airmesh.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.os.ParcelUuid
import android.util.Log
import com.airmesh.mesh.Beacon
import com.airmesh.mesh.NodeId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** Keeps the phone visible to others. */
@SuppressLint("MissingPermission")
internal class Advertiser(private val adapter: BluetoothAdapter) {

    /** Runs until cancelled. [onChange] tells whether the phone is visible right now. */
    suspend fun run(node: NodeId, name: String, onChange: (Boolean) -> Unit) {
        var retry = FIRST_RETRY_MS
        while (true) {
            val callback = Callback()
            // Android does not hand this out any more once Bluetooth is being switched off. Without it
            // there would be no way to stop, and the phone would go on calling after it has left.
            val advertiser = adapter.bluetoothLeAdvertiser
            try {
                if (advertiser == null) {
                    // Some older phones cannot advertise. They still find and connect to others.
                    Log.w(TAG, "This phone cannot advertise")
                } else {
                    advertiser.startAdvertising(settings(), primary(node), scanResponse(name), callback)
                    val error = withTimeoutOrNull(START_TIMEOUT_MS) { callback.result.await() }
                    if (error == null || error == AdvertiseCallback.ADVERTISE_FAILED_ALREADY_STARTED) {
                        onChange(true)
                        awaitCancellation()
                    }
                    Log.w(TAG, "Advertising failed with error $error")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Bluetooth is not ready", e)
            } finally {
                onChange(false)
                runCatching { advertiser?.stopAdvertising(callback) }
            }
            delay(retry)
            retry = (retry * 2).coerceAtMost(LONGEST_RETRY_MS)
        }
    }

    private fun settings() = AdvertiseSettings.Builder()
        .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
        .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
        .setConnectable(true)
        .setTimeout(0)
        .build()

    private fun primary(node: NodeId) = AdvertiseData.Builder()
        .addServiceUuid(ParcelUuid(GattProfile.SERVICE))
        .addManufacturerData(Beacon.COMPANY_ID, Beacon.nodeData(node))
        .setIncludeDeviceName(false)
        .setIncludeTxPowerLevel(false)
        .build()

    private fun scanResponse(name: String) = AdvertiseData.Builder()
        .addManufacturerData(Beacon.COMPANY_ID, Beacon.nameData(name))
        .setIncludeDeviceName(false)
        .setIncludeTxPowerLevel(false)
        .build()

    private class Callback : AdvertiseCallback() {
        /** Error code, or null once advertising runs. */
        val result = CompletableDeferred<Int?>()

        override fun onStartSuccess(settings: AdvertiseSettings) {
            result.complete(null)
        }

        override fun onStartFailure(errorCode: Int) {
            result.complete(errorCode)
        }
    }

    private companion object {
        const val TAG = "AirMeshAdvertiser"
        const val START_TIMEOUT_MS = 4_000L
        const val FIRST_RETRY_MS = 3_000L
        const val LONGEST_RETRY_MS = 60_000L
    }
}
