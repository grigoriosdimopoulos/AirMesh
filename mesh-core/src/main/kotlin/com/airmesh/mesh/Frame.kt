package com.airmesh.mesh

import java.util.UUID
import java.util.zip.CRC32

/** What two directly connected phones say to each other. */
internal sealed interface Frame {
    /**
     * First frame in both directions: a freshly signed announcement of the phone itself. The
     * [run] is another one whenever the app was started again.
     */
    class Hello(val run: Long, val announce: Packet) : Frame

    /** Ids of everything the phone could pass on. */
    class Offer(val ids: List<UUID>) : Frame

    /** The offered ids the other side has not seen yet. */
    class Want(val ids: List<UUID>) : Frame

    class Data(val packet: Packet) : Frame

    class Typing(val active: Boolean) : Frame

    /** Phones that can no longer be reached through the one that says this. */
    class Lost(val nodes: List<NodeId>) : Frame

    data object Bye : Frame

    fun encode(): ByteArray {
        val (type, payload) = when (this) {
            is Hello -> HELLO to ByteWriter().i64(run).raw(announce.encode()).toByteArray()
            is Offer -> OFFER to ids.encodeIds()
            is Want -> WANT to ids.encodeIds()
            is Data -> DATA to packet.encode()
            is Typing -> TYPING to byteArrayOf(if (active) 1 else 0)
            is Lost -> LOST to ByteWriter(nodes.size * NodeId.SIZE).also { nodes.forEach(it::node) }.toByteArray()
            Bye -> BYE to ByteArray(0)
        }
        val out = ByteWriter(payload.size + OVERHEAD).u8(MAGIC).u8(type).i32(payload.size).raw(payload)
        return out.i32(checksum(type, payload)).toByteArray()
    }

    companion object {
        const val MAGIC = 0xA7
        const val HEADER = 6
        const val OVERHEAD = HEADER + 4
        const val MAX_PAYLOAD = 64 * 1024
        const val MAX_IDS = 2_000

        private const val HELLO = 1
        private const val OFFER = 2
        private const val WANT = 3
        private const val DATA = 4
        private const val TYPING = 5
        private const val BYE = 6
        private const val LOST = 7

        fun checksum(type: Int, payload: ByteArray): Int =
            CRC32().apply { update(type); update(payload) }.value.toInt()

        /** Null for frame types added by a newer version of the app, which are skipped. */
        fun decode(type: Int, payload: ByteArray): Frame? = when (type) {
            HELLO -> ByteReader(payload).let { Hello(it.i64(), Packet.decode(it.raw(it.remaining))) }
            OFFER -> Offer(payload.decodeIds())
            WANT -> Want(payload.decodeIds())
            DATA -> Data(Packet.decode(payload))
            TYPING -> Typing(payload.firstOrNull()?.toInt() == 1)
            BYE -> Bye
            LOST -> Lost(payload.decodeNodes())
            else -> null
        }

        private fun List<UUID>.encodeIds(): ByteArray =
            ByteWriter(size * 16).also { out -> forEach(out::uuid) }.toByteArray()

        private fun ByteArray.decodeIds(): List<UUID> {
            if (size % 16 != 0 || size / 16 > MAX_IDS) throw MalformedException("id list of $size bytes")
            val input = ByteReader(this)
            return List(size / 16) { input.uuid() }
        }

        private fun ByteArray.decodeNodes(): List<NodeId> {
            if (size % NodeId.SIZE != 0) throw MalformedException("list of phones with $size bytes")
            val input = ByteReader(this)
            return List(size / NodeId.SIZE) { input.node() }
        }
    }
}

/**
 * Cuts the byte stream of one Bluetooth connection back into frames.
 *
 * GATT delivers chunks of 20 to 512 bytes in order. Frame boundaries carry no relation to
 * chunk boundaries, so a chunk may hold part of a frame or several of them.
 */
internal class FrameDecoder {
    private var buffer = ByteArray(1024)
    private var size = 0

    /** Throws [MalformedException] when the stream is damaged. The connection must then be dropped. */
    fun feed(chunk: ByteArray): List<Frame> {
        if (size + chunk.size > buffer.size) buffer = buffer.copyOf(maxOf(buffer.size * 2, size + chunk.size))
        chunk.copyInto(buffer, size)
        size += chunk.size

        val frames = ArrayList<Frame>(1)
        var pos = 0
        while (size - pos >= Frame.HEADER) {
            if (buffer[pos].toInt() and 0xFF != Frame.MAGIC) throw MalformedException("lost frame boundary")
            val header = ByteReader(buffer.copyOfRange(pos + 1, pos + Frame.HEADER))
            val type = header.u8()
            val length = header.i32()
            if (length !in 0..Frame.MAX_PAYLOAD) throw MalformedException("frame of $length bytes")
            if (size - pos < length + Frame.OVERHEAD) break
            val start = pos + Frame.HEADER
            val payload = buffer.copyOfRange(start, start + length)
            val expected = ByteReader(buffer.copyOfRange(start + length, start + length + 4)).i32()
            if (Frame.checksum(type, payload) != expected) throw MalformedException("checksum mismatch")
            Frame.decode(type, payload)?.let(frames::add)
            pos += length + Frame.OVERHEAD
        }
        if (pos > 0) {
            buffer.copyInto(buffer, 0, pos, size)
            size -= pos
        }
        return frames
    }
}
