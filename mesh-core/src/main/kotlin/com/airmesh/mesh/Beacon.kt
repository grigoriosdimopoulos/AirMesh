package com.airmesh.mesh

/**
 * What a phone puts in its BLE advertisement.
 *
 * A legacy advertisement holds 31 bytes and so does the scan response, and Android refuses
 * to advertise at all when either is one byte too long. The primary packet therefore carries
 * only the service UUID and the [NodeId]; the user name travels in the scan response, cut at
 * a character boundary. The full name follows once two phones connect.
 *
 * The service UUID also tells which protocol a phone speaks: it changes together with the packets, so
 * that phones that would not understand each other do not connect in vain.
 */
object Beacon {
    const val MAX_PACKET = 31

    /** Reserved by the Bluetooth SIG for products without an assigned company id. */
    const val COMPANY_ID = 0xFFFF

    private const val FLAGS = 3
    private const val FIELD_HEADER = 2
    private const val UUID_128 = 16
    private const val COMPANY = 2
    private const val MANUFACTURER_DATA = 0xFF

    const val MAX_NAME_BYTES = MAX_PACKET - FIELD_HEADER - COMPANY

    fun nodeData(node: NodeId): ByteArray = node.toBytes()

    /**
     * A field of exactly [NodeId.SIZE] bytes is always a node id, so a name of that length is
     * padded with one zero byte. That keeps the two apart whatever order they arrive in.
     */
    fun nameData(name: String): ByteArray {
        val bytes = truncateUtf8(name, MAX_NAME_BYTES)
        return if (bytes.size == NodeId.SIZE) bytes.copyOf(NodeId.SIZE + 1) else bytes
    }

    /** What others get to read of a [name]. */
    fun heardAs(name: String): String? = readName(nameData(name))

    private fun readName(data: ByteArray): String? = UserName.clean(String(data, Charsets.UTF_8))

    /**
     * Reads the raw scan record. Android's own parser keeps a single manufacturer entry per
     * company id and would drop either the node id or the name.
     */
    fun parse(record: ByteArray): Sighting? {
        var node: NodeId? = null
        var name: String? = null
        var pos = 0
        while (pos < record.size) {
            val length = record[pos].toInt() and 0xFF
            if (length == 0) {
                pos++
                continue
            }
            val end = pos + 1 + length
            if (end > record.size) break
            val value = pos + 2
            val type = record[pos + 1].toInt() and 0xFF
            if (type == MANUFACTURER_DATA && end - value >= COMPANY && companyAt(record, value) == COMPANY_ID) {
                val data = record.copyOfRange(value + COMPANY, end)
                if (data.size == NodeId.SIZE) node = NodeId.fromBytes(data)
                else name = readName(data)
            }
            pos = end
        }
        return node?.let { Sighting(it, name) }
    }

    /** Size of the advertisement as Android counts it. */
    fun advertisementSize(): Int =
        FLAGS + FIELD_HEADER + UUID_128 + FIELD_HEADER + COMPANY + NodeId.SIZE

    fun scanResponseSize(name: String): Int = FIELD_HEADER + COMPANY + nameData(name).size

    data class Sighting(val node: NodeId, val name: String?)

    private fun companyAt(record: ByteArray, at: Int): Int =
        (record[at].toInt() and 0xFF) or ((record[at + 1].toInt() and 0xFF) shl 8)

    internal fun truncateUtf8(text: String, maxBytes: Int): ByteArray {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size <= maxBytes) return bytes
        var end = maxBytes
        while (end > 0 && (bytes[end].toInt() and 0xC0) == 0x80) end--
        return bytes.copyOf(end)
    }
}
