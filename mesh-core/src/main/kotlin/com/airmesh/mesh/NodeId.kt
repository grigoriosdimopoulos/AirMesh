package com.airmesh.mesh

import java.security.MessageDigest

/**
 * 48-bit identifier of one installation of the app, derived from its public key.
 *
 * Six bytes is exactly what is left in a legacy BLE advertisement next to a 128-bit
 * service UUID, so a phone can be recognised from its very first advertisement even
 * though Android keeps changing its Bluetooth address.
 */
@JvmInline
value class NodeId(val raw: Long) : Comparable<NodeId> {

    fun toBytes(): ByteArray = ByteArray(SIZE) { i -> (raw ushr (8 * (SIZE - 1 - i))).toByte() }

    override fun compareTo(other: NodeId): Int = raw.compareTo(other.raw)

    override fun toString(): String = raw.toString(16).padStart(SIZE * 2, '0')

    companion object {
        const val SIZE = 6

        fun fromBytes(bytes: ByteArray, offset: Int = 0): NodeId {
            require(bytes.size - offset >= SIZE) { "node id needs $SIZE bytes" }
            var value = 0L
            for (i in 0 until SIZE) value = (value shl 8) or (bytes[offset + i].toLong() and 0xFF)
            return NodeId(value)
        }

        fun parse(hex: String?): NodeId? =
            hex?.takeIf { it.length == SIZE * 2 }?.toLongOrNull(16)?.takeIf { it > 0 }?.let(::NodeId)

        fun ofKey(publicKey: ByteArray): NodeId =
            fromBytes(MessageDigest.getInstance("SHA-256").digest(publicKey))
    }
}
