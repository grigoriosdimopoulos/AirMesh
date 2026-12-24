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
) {
    private var server: BluetoothGattServer? = null
    private val outbox = GattProfile.createOutbox()
    private val links = HashMap<String, HostLink>()
    private val mtus = HashMap<String, Int>()
    private val longWrites = HashMap<String, ByteArrayOutputStream>()
    private val serviceAdded = CompletableDeferred<Boolean>()

    val linkCount: Int get() = links.size

    /** False when Android refused, which happens right after Bluetooth was switched on. */
    suspend fun open(): Boolean {
        val opened = manager.openGattServer(context, Callback()) ?: return false
        server = opened
        return opened.addService(GattProfile.createService(outbox)) &&
            withTimeoutOrNull(ADD_SERVICE_TIMEOUT_MS) { serviceAdded.await() } == true
    }

    suspend fun close() {
        links.values.toList().forEach { it.shutDown() }
        runCatching { server?.close() }
        server = null
    }

    private fun subscribed(device: BluetoothDevice) {
        val address = device.address
        // The same phone may return before Android noticed that it had left.
        links.remove(address)?.close()
        val link = HostLink(device, mtus[address] ?: BleLink.DEFAULT_MTU)
        links[address] = link
        // Without this claim Android ignores the request to end the connection later.
        server?.connect(device, false)
        link.start()
    }

    private fun gone(device: BluetoothDevice) {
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
            // A connection alone means nothing: Android also reports the ones this phone opened itself.
            if (newState == BluetoothProfile.STATE_DISCONNECTED) handler.post { gone(device) }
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
                if (responseNeeded) respond(device, requestId, offset, value)
                if (characteristic.uuid != GattProfile.INBOX || value == null) return@post
                if (preparedWrite) {
                    longWrites.getOrPut(device.address) { ByteArrayOutputStream() }.write(value)
                } else {
                    links[device.address]?.let { events.onBytes(it, value) }
                }
            }
        }

        override fun onExecuteWrite(device: BluetoothDevice, requestId: Int, execute: Boolean) {
            handler.post {
                respond(device, requestId, 0, null)
                val collected = longWrites.remove(device.address)?.toByteArray()
                if (execute && collected != null) links[device.address]?.let { events.onBytes(it, collected) }
            }
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            handler.post { links[device.address]?.sent(status) }
        }

        private fun respond(device: BluetoothDevice, requestId: Int, offset: Int, value: ByteArray?) {
            val answered = server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            if (answered == false) Log.w(TAG, "Could not answer ${device.address}")
        }
    }

    private companion object {
        const val TAG = "AirMeshHost"
        const val ADD_SERVICE_TIMEOUT_MS = 5_000L
    }
}
