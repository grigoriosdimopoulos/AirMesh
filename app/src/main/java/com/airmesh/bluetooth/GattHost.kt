package com.airmesh.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream

/** Offers the AirMesh service and turns every phone that subscribes to it into a link. */
@SuppressLint("MissingPermission")
internal class GattHost(
    private val context: Context,
    private val manager: BluetoothManager,
    private val handler: Handler,
    private val scope: CoroutineScope,
    private val events: LinkEvents,
    /** Tells whether this phone opened the connection to an address itself. */
    private val isOwn: (String) -> Boolean,
) {
    private var server: BluetoothGattServer? = null
    private val outbox = GattProfile.createOutbox()
    private val links = HashMap<String, HostLink>()
    private val mtus = HashMap<String, Int>()
    private val longWrites = HashMap<String, ByteArrayOutputStream>()
    private val serviceAdded = CompletableDeferred<Boolean>()

    /** Phones that connected but did not say who they are yet, and how long to wait for that. */
    private val callers = HashMap<String, Long>()

    val linkCount: Int get() = links.size

    /** True while somebody is about to become a link. Calling back now would only create a second one. */
    val expectsCaller: Boolean
        get() {
            val now = SystemClock.elapsedRealtime()
            return callers.values.any { now < it }
        }

    /** False when Android refused, which happens right after Bluetooth was switched on. */
    suspend fun open(): Boolean {
        val opened = manager.openGattServer(context, Callback()) ?: return false
        server = opened
        return opened.addService(GattProfile.createService(outbox)) &&
            withTimeoutOrNull(ADD_SERVICE_TIMEOUT_MS) { serviceAdded.await() } == true
    }

    suspend fun close() {
        links.values.toList().forEach { it.shutDown() }
        callers.clear()
        runCatching { server?.close() }
        server = null
    }

    private fun subscribed(device: BluetoothDevice) {
        val address = device.address
        // The same phone may return before Android noticed that it had left.
        links.remove(address)?.close()
        val link = HostLink(device, mtus[address] ?: BleLink.DEFAULT_MTU)
        links[address] = link
        callers[address] = SystemClock.elapsedRealtime() + GREETING_MS
        claim(device)
        link.start()
    }

    /**
     * Without a claim Android ignores the request to end the connection later. For a phone that
     * was once paired with this one it would open a second connection over classic Bluetooth
     * instead. There it has to be enough that the other phone, which called, also hangs up.
     */
    private fun claim(device: BluetoothDevice) {
        val classic = device.type == BluetoothDevice.DEVICE_TYPE_DUAL || device.type == BluetoothDevice.DEVICE_TYPE_CLASSIC
        if (!classic) server?.connect(device, false)
    }

    private fun gone(device: BluetoothDevice) {
        callers.remove(device.address)
        mtus.remove(device.address)
        longWrites.remove(device.address)
        links.remove(device.address)?.close()
    }

    private inner class HostLink(private val device: BluetoothDevice, initialMtu: Int) :
        BleLink(scope, outgoing = false) {

        init {
            mtu = initialMtu
        }

        fun start() {
            events.onUp(this)
            startWriting()
        }

        fun resized(newMtu: Int) {
            mtu = newMtu
        }

        fun sent(status: Int) = completeStep(StepKind.WRITE, status)

        @Suppress("DEPRECATION")
        override fun startWrite(chunk: ByteArray): Boolean {
            val server = server ?: return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                server.notifyCharacteristicChanged(device, outbox, false, chunk) == BluetoothStatusCodes.SUCCESS
            } else {
                outbox.value = chunk
                server.notifyCharacteristicChanged(device, outbox, false)
            }
        }

        override fun onClosed() {
            if (links[device.address] === this) links.remove(device.address)
            events.onDown(this)
        }

        override suspend fun disconnect() {
            if (links[device.address] == null) server?.cancelConnection(device)
        }
    }

    /** Android calls this on its own threads, so everything is moved to the Bluetooth thread. */
    private inner class Callback : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            handler.post { serviceAdded.complete(status == BluetoothGatt.GATT_SUCCESS) }
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            handler.post {
                when (newState) {
                    BluetoothProfile.STATE_DISCONNECTED -> gone(device)
                    // Android also reports the connections this phone opened itself, and before the
                    // service is there, the ones to watches, headphones and an earlier run of this app.
                    BluetoothProfile.STATE_CONNECTED -> if (serviceAdded.isCompleted && !isOwn(device.address)) {
                        callers[device.address] = SystemClock.elapsedRealtime() + CALLER_SETUP_MS
                    }
                }
            }
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            handler.post {
                mtus[device.address] = mtu
                links[device.address]?.resized(mtu)
            }
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?,
        ) {
            handler.post {
                if (responseNeeded) respond(device, requestId, offset, value)
                if (descriptor.uuid != GattProfile.CLIENT_CONFIG) return@post
                val enabled = value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                if (enabled) subscribed(device) else links.remove(device.address)?.close()
            }
        }

        override fun onDescriptorReadRequest(
            device: BluetoothDevice, requestId: Int, offset: Int, descriptor: BluetoothGattDescriptor,
        ) {
            handler.post {
                val value = if (device.address in links) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                else BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                respond(device, requestId, offset, value)
            }
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?,
        ) {
            handler.post {
                val link = links[device.address]
                if (responseNeeded) respond(device, requestId, offset, value, accepted = link != null)
                if (characteristic.uuid != GattProfile.INBOX || link == null || value == null) return@post
                if (preparedWrite) {
                    longWrites.getOrPut(device.address) { ByteArrayOutputStream() }.write(value)
                } else {
                    events.onBytes(link, value)
                }
            }
        }

        override fun onExecuteWrite(device: BluetoothDevice, requestId: Int, execute: Boolean) {
            handler.post {
                val link = links[device.address]
                respond(device, requestId, 0, null, accepted = link != null)
                val collected = longWrites.remove(device.address)?.toByteArray()
                if (execute && link != null && collected != null) events.onBytes(link, collected)
            }
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            handler.post { links[device.address]?.sent(status) }
        }

        /**
         * What did not reach anybody must not be [accepted]. A phone that was connected to an
         * earlier run of this app only notices by this that it has to connect again.
         */
        private fun respond(
            device: BluetoothDevice, requestId: Int, offset: Int, value: ByteArray?, accepted: Boolean = true,
        ) {
            val status = if (accepted) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_WRITE_NOT_PERMITTED
            val answered = server?.sendResponse(device, requestId, status, offset, value)
            if (!accepted) Log.d(TAG, "${device.address} still writes to an old connection")
            if (answered == false) Log.w(TAG, "Could not answer ${device.address}")
        }
    }

    private companion object {
        const val TAG = "AirMeshHost"
        const val ADD_SERVICE_TIMEOUT_MS = 5_000L

        /** A caller first looks through all services of this phone. */
        const val CALLER_SETUP_MS = 8_000L
        const val GREETING_MS = 2_000L
    }
}
