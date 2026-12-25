package com.airmesh.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.os.Handler
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** A connection this phone opened to another one. */
@SuppressLint("MissingPermission")
internal class ClientLink(
    private val context: Context,
    private val device: BluetoothDevice,
    private val handler: Handler,
    scope: CoroutineScope,
    private val events: LinkEvents,
) : BleLink(scope, outgoing = true) {

    val address: String get() = device.address

    private val connected = CompletableDeferred<Boolean>()
    private val disconnected = CompletableDeferred<Unit>()
    private var gatt: BluetoothGatt? = null
    private var inbox: BluetoothGattCharacteristic? = null
    private var isUp = false

    /** The other phone may start talking before Android reports that the subscription is in place. */
    private val early = ArrayList<ByteArray>()

    /** Connects and prepares the other phone's service. False when that did not work out. */
    suspend fun open(): Boolean {
        try {
            gatt = device.connectGatt(
                context, false, Callback(), BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK, handler,
            )
            isUp = gatt != null &&
                withTimeoutOrNull(CONNECT_TIMEOUT_MS) { connected.await() } == true &&
                subscribe() &&
                !isClosed
        } finally {
            if (!isUp) withContext(NonCancellable) { shutDown() }
        }
        if (isUp) {
            events.onUp(this)
            early.forEach { events.onBytes(this, it) }
            early.clear()
            startWriting()
            relaxLater()
        }
        return isUp
    }

    private suspend fun subscribe(): Boolean {
        val gatt = gatt ?: return false
        gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
        // The answer does not matter. With the default size everything still works, only slower.
        perform(StepKind.MTU, MTU_TIMEOUT_MS) { gatt.requestMtu(MAX_MTU) }
        // Without an answer there is no point in asking again, while others wait for their turn.
        if (!discover(gatt)) return false
        if (enableOutbox(gatt)) return true
        // Android remembers the services of a phone and does not notice when its app was restarted.
        if (isClosed || !gatt.forgetServices()) return false
        delay(FORGET_PAUSE_MS)
        return discover(gatt) && enableOutbox(gatt)
    }

    private suspend fun discover(gatt: BluetoothGatt): Boolean =
        perform(StepKind.DISCOVER, DISCOVER_TIMEOUT_MS) { gatt.discoverServices() } == SUCCESS

    private suspend fun enableOutbox(gatt: BluetoothGatt): Boolean {
        val service = gatt.getService(GattProfile.SERVICE)
        val outbox = service?.getCharacteristic(GattProfile.OUTBOX)
        val config = outbox?.getDescriptor(GattProfile.CLIENT_CONFIG)
        inbox = service?.getCharacteristic(GattProfile.INBOX)
        if (inbox == null || config == null) {
            Log.w(TAG, "${device.address} does not offer the AirMesh service")
            return false
        }
        if (!gatt.setCharacteristicNotification(outbox, true)) return false
        return perform(StepKind.SUBSCRIBE, SUBSCRIBE_TIMEOUT_MS) { gatt.enableNotifications(config) } == SUCCESS
    }

    /** There is no public way to do this. When it is missing, the next attempt simply fails too. */
    private fun BluetoothGatt.forgetServices(): Boolean =
        runCatching { javaClass.getMethod("refresh").invoke(this) as Boolean }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun BluetoothGatt.enableNotifications(config: BluetoothGattDescriptor): Boolean {
        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            writeDescriptor(config, value) == BluetoothStatusCodes.SUCCESS
        } else {
            config.value = value
            writeDescriptor(config)
        }
    }

    @Suppress("DEPRECATION")
    override fun startWrite(chunk: ByteArray): Boolean {
        val gatt = gatt ?: return false
        val inbox = inbox ?: return false
        val type = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(inbox, chunk, type) == BluetoothStatusCodes.SUCCESS
        } else {
            inbox.writeType = type
            inbox.value = chunk
            gatt.writeCharacteristic(inbox)
        }
    }

    /** The fast mode costs battery, so it is kept only while the phones catch up with each other. */
    private fun relaxLater() {
        scope.launch {
            delay(FAST_PERIOD_MS)
            if (!isClosed) gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_BALANCED)
        }
    }

    override fun onClosed() {
        connected.complete(false)
        if (isUp) events.onDown(this)
    }

    override suspend fun disconnect() {
        val gatt = gatt ?: return
        this.gatt = null
        gatt.disconnect()
        withTimeoutOrNull(DISCONNECT_TIMEOUT_MS) { disconnected.await() }
        // Android has only a handful of these. One that is not closed is lost until a reboot of Bluetooth.
        gatt.close()
    }

    private fun received(value: ByteArray) {
        if (isUp) events.onBytes(this, value) else early += value
    }

    private inner class Callback : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connected.complete(true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "${gatt.device.address} disconnected, status $status")
                disconnected.complete(Unit)
                close()
            }
        }

        /** Happens when the other app was closed, while Bluetooth keeps the connection to its phone. */
        override fun onServiceChanged(gatt: BluetoothGatt) = probe()

        override fun onMtuChanged(gatt: BluetoothGatt, newMtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) mtu = newMtu
            completeStep(StepKind.MTU, status)
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) =
            completeStep(StepKind.DISCOVER, status)

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) =
            completeStep(StepKind.SUBSCRIBE, status)

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int,
        ) = completeStep(StepKind.WRITE, status)

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray,
        ) = received(value)

        @Deprecated("Used up to Android 12")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                received(characteristic.value.clone())
            }
        }
    }

    private companion object {
        const val TAG = "AirMeshClient"
        const val CONNECT_TIMEOUT_MS = 15_000L
        const val MTU_TIMEOUT_MS = 4_000L
        const val DISCOVER_TIMEOUT_MS = 12_000L
        const val SUBSCRIBE_TIMEOUT_MS = 5_000L
        const val FORGET_PAUSE_MS = 600L
        const val DISCONNECT_TIMEOUT_MS = 1_000L
        const val FAST_PERIOD_MS = 15_000L
    }
}
