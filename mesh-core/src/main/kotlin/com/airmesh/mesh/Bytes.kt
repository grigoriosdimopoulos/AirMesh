package com.airmesh.mesh

import java.util.UUID

/** Thrown when bytes received from another phone do not follow the protocol. */
class MalformedException(message: String) : Exception(message)

internal class ByteWriter(capacity: Int = 256) {
    private var buffer = ByteArray(capacity)
    var size = 0
        private set

    fun u8(value: Int) = apply {
        ensure(1)
        buffer[size++] = value.toByte()
    }

    fun u16(value: Int) = u8(value ushr 8).u8(value)

    fun i32(value: Int) = u16(value ushr 16).u16(value)

    fun i64(value: Long) = i32((value ushr 32).toInt()).i32(value.toInt())

    fun raw(bytes: ByteArray) = apply {
        ensure(bytes.size)
        bytes.copyInto(buffer, size)
        size += bytes.size
    }

    fun uuid(id: UUID) = i64(id.mostSignificantBits).i64(id.leastSignificantBits)

    fun node(id: NodeId) = raw(id.toBytes())

    fun text(value: String) = blob(value.toByteArray(Charsets.UTF_8))

    fun blob(value: ByteArray) = apply {
        require(value.size <= 0xFFFF) { "blob of ${value.size} bytes" }
        u16(value.size).raw(value)
    }

    fun toByteArray(): ByteArray = buffer.copyOf(size)

    private fun ensure(extra: Int) {
        if (size + extra > buffer.size) buffer = buffer.copyOf(maxOf(buffer.size * 2, size + extra))
    }
}

internal class ByteReader(private val bytes: ByteArray) {
    private var pos = 0

    val remaining: Int get() = bytes.size - pos

    fun u8(): Int {
        need(1)
        return bytes[pos++].toInt() and 0xFF
    }

    fun u16(): Int = (u8() shl 8) or u8()

    fun i32(): Int = (u16() shl 16) or u16()

    fun i64(): Long = (i32().toLong() shl 32) or (i32().toLong() and 0xFFFFFFFFL)

    fun raw(count: Int): ByteArray {
        if (count < 0) throw MalformedException("negative length")
        need(count)
        return bytes.copyOfRange(pos, pos + count).also { pos += count }
    }

    fun uuid(): UUID = UUID(i64(), i64())

    fun node(): NodeId = NodeId.fromBytes(raw(NodeId.SIZE))

    fun text(maxBytes: Int): String = String(blob(maxBytes), Charsets.UTF_8)

    fun blob(maxBytes: Int): ByteArray {
        val length = u16()
        if (length > maxBytes) throw MalformedException("field of $length bytes, limit $maxBytes")
        return raw(length)
    }

    private fun need(count: Int) {
        if (remaining < count) throw MalformedException("truncated: need $count, have $remaining")
    }
}
