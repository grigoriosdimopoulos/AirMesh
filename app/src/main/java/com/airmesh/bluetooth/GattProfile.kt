package com.airmesh.bluetooth

import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import java.util.UUID

/** The Bluetooth service every AirMesh phone offers. */
internal object GattProfile {
    val SERVICE: UUID = UUID.fromString("ae3f1a04-3c52-4d0e-9b61-5c0f7d2e8a93")

    /** Versions up to 2.0.3, which know neither passwords nor public keys and have to be updated. */
    val OLD_SERVICE: UUID = UUID.fromString("ff65e1c5-b63f-4b98-bd9b-40f12e404ead")

    /** The other phone writes here. */
    val INBOX: UUID = UUID.fromString("69253f40-a05c-4bf4-a1f8-fec1f8ed9e4b")

    /** The other phone gets notified through this. */
    val OUTBOX: UUID = UUID.fromString("9b3f9eff-7115-4529-b6cd-78faeb745078")

    /** Standard descriptor that switches notifications on. */
    val CLIENT_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    fun createOutbox() = BluetoothGattCharacteristic(
        OUTBOX,
        BluetoothGattCharacteristic.PROPERTY_NOTIFY,
        BluetoothGattCharacteristic.PERMISSION_READ,
    ).apply {
        addDescriptor(
            BluetoothGattDescriptor(
                CLIENT_CONFIG,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE,
            ),
        )
    }

    fun createService(outbox: BluetoothGattCharacteristic) =
        BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
            addCharacteristic(
                BluetoothGattCharacteristic(
                    INBOX,
                    BluetoothGattCharacteristic.PROPERTY_WRITE or
                        BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                    BluetoothGattCharacteristic.PERMISSION_WRITE,
                ),
            )
            addCharacteristic(outbox)
        }
}
