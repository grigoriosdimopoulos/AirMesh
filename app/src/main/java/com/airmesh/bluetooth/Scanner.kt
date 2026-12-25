package com.airmesh.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.os.Handler
import android.os.ParcelUuid
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** Looks for other phones. */
@SuppressLint("MissingPermission")
internal class Scanner(
    private val adapter: BluetoothAdapter,
    /** The thread this runs on, and [onResult] with it. */
    private val handler: Handler,
    private val onResult: (ScanResult) -> Unit,
) {
    private val starts = ArrayDeque<Long>()

    /**
     * Runs until cancelled, following [mode] (one of the `ScanSettings.SCAN_MODE_` values) and
     * resting while [paused]. [onChange] tells whether phones can be found, short rests aside.
     */
    suspend fun run(mode: StateFlow<Int>, paused: StateFlow<Boolean>, onChange: (Boolean) -> Unit) = try {
        while (true) {
            paused.first { !it }
            awaitBudget()
            val current = mode.value
            val callback = Callback()
            val scanner = adapter.bluetoothLeScanner
            try {
                if (scanner != null) {
                    scanner.startScan(filters, settings(current), callback)
                    onChange(true)
                    val error = awaitEnd(current, mode, paused, callback)
                    if (error == null) continue
                    Log.w(TAG, "Scan failed with error $error")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Bluetooth is not ready", e)
            } finally {
                callback.isOver = true
                scanner?.let { stop(it, callback) }
            }
            onChange(false)
            delay(RETRY_MS)
        }
    } finally {
        onChange(false)
    }

    /**
     * Android quietly turns a scan that runs for long into one that finds nothing, so it is
     * renewed before that happens. Returns the error code when the scan broke down.
     */
    private suspend fun awaitEnd(
        current: Int, mode: StateFlow<Int>, paused: StateFlow<Boolean>, callback: Callback,
    ): Int? = coroutineScope {
        val changed = async { combine(mode, paused) { wanted, rest -> rest || wanted != current }.first { it } }
        val error = withTimeoutOrNull(RENEW_MS) {
            select<Int?> {
                changed.onAwait { null }
                callback.failure.onAwait { it }
            }
        }
        changed.cancel()
        error
    }

    /**
     * Android refuses this while Bluetooth is being switched off. The scan may well go on after that,
     * because many phones stay awake to look for beacons, so it is told again a little later.
     */
    private fun stop(scanner: BluetoothLeScanner, callback: Callback, attempts: Int = STOP_ATTEMPTS) {
        val refused = runCatching { scanner.stopScan(callback) }.isFailure
        if (refused && attempts > 1) handler.postDelayed({ stop(scanner, callback, attempts - 1) }, STOP_RETRY_MS)
    }

    /** An app that starts more than five scans within 30 seconds gets no results at all. */
    private suspend fun awaitBudget() {
        while (starts.size >= MAX_STARTS) {
            val wait = starts.first() + BUDGET_WINDOW_MS - SystemClock.elapsedRealtime()
            if (wait > 0) delay(wait)
            starts.removeFirst()
        }
        starts.addLast(SystemClock.elapsedRealtime())
    }

    private val filters = listOf(
        ScanFilter.Builder().setServiceUuid(ParcelUuid(GattProfile.SERVICE)).build(),
    )

    private fun settings(mode: Int) = ScanSettings.Builder()
        .setScanMode(mode)
        .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
        .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
        .setReportDelay(0)
        .build()

    private inner class Callback : ScanCallback() {
        val failure = CompletableDeferred<Int>()
        var isOver = false

        override fun onScanResult(callbackType: Int, result: ScanResult) = passOn(result)

        override fun onBatchScanResults(results: List<ScanResult>) = results.forEach(::passOn)

        /** Some are still on their way when the scan is over already. */
        private fun passOn(result: ScanResult) {
            handler.post { if (!isOver) onResult(result) }
        }

        override fun onScanFailed(errorCode: Int) {
            failure.complete(errorCode)
        }
    }

    private companion object {
        const val TAG = "AirMeshScanner"
        const val RENEW_MS = 8 * 60 * 1000L
        const val RETRY_MS = 10_000L
        const val STOP_RETRY_MS = 500L
        const val STOP_ATTEMPTS = 20
        const val MAX_STARTS = 4
        const val BUDGET_WINDOW_MS = 31_000L
    }
}
