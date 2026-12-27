package com.airmesh.mesh

import java.security.MessageDigest

/**
 * Everything one has to know to write to somebody: their [key], which all phones around get to hear, and
 * their [entry], which only those can find out who were given the [code].
 */
class Address(val key: ByteArray, internal val entry: ByteArray) {
    init {
        require(entry.size == ENTRY_BYTES) { "entry of ${entry.size} bytes" }
    }

    val node: NodeId = NodeId.ofKey(key)

    /** Follows from both parts, so nobody else can have the same one, not even by copying the entry. */
    val code: PublicCode by lazy { PublicCode.of(key + entry) }

    fun toBytes(): ByteArray = key + entry

    override fun equals(other: Any?) = other is Address && other.toBytes().contentEquals(toBytes())
    override fun hashCode() = key.contentHashCode()
    override fun toString() = "Address($node)"

    companion object {
        internal const val ENTRY_BYTES = 16

        fun fromBytes(bytes: ByteArray): Address? = halves(bytes)?.let { (key, entry) -> Address(key, entry) }

        internal fun halves(bytes: ByteArray): Pair<ByteArray, ByteArray>? {
            if (bytes.size != Curve.KEY_BYTES + ENTRY_BYTES) return null
            return bytes.copyOf(Curve.KEY_BYTES) to bytes.copyOfRange(Curve.KEY_BYTES, bytes.size)
        }
    }
}

/**
 * What a phone tells everybody about itself: its key, and the way to write to it behind a lock.
 *
 * That makes the public code a password for writing to somebody. It is not the app that asks for it:
 * a message sealed without the entry cannot be opened by the phone it is for.
 */
class Card(val key: ByteArray, private val locked: ByteArray) {
    val node: NodeId = NodeId.ofKey(key)

    /** Null when [code] belongs to somebody else. */
    fun open(code: PublicCode): Address? = Address(key, locked.maskedWith(code, key)).takeIf { it.code == code }

    fun toBytes(): ByteArray = key + locked

    override fun equals(other: Any?) = other is Card && other.toBytes().contentEquals(toBytes())
    override fun hashCode() = key.contentHashCode()
    override fun toString() = "Card($node)"

    companion object {
        fun of(address: Address): Card = Card(address.key, address.entry.maskedWith(address.code, address.key))

        fun fromBytes(bytes: ByteArray): Card? = Address.halves(bytes)?.let { (key, locked) -> Card(key, locked) }

        private fun ByteArray.maskedWith(code: PublicCode, key: ByteArray): ByteArray {
            val secret = ByteWriter(Long.SIZE_BYTES).i64(code.value).toByteArray()
            val mask = Identity.hkdf(secret, salt = key, info = "airmesh card v1".toByteArray(), length = size)
            return ByteArray(size) { i -> (this[i].toInt() xor mask[i].toInt()).toByte() }
        }
    }
}

/**
 * The public key of somebody the way people pass it on: twenty digits, which are the same on every
 * keyboard and in every language.
 *
 * Nineteen of them hold the first 63 bits of the hash of an [Address], too many to try them all or to
 * come up with another address that has the same ones. The last digit tells when one was mistyped.
 */
@JvmInline
value class PublicCode private constructor(val value: Long) {

    val digits: String
        get() {
            val data = value.toString().padStart(DIGITS - 1, '0')
            return data + checkDigit(data)
        }

    /** In groups that are easy to read to each other. */
    override fun toString(): String = digits.chunked(GROUP).joinToString(" ")

    companion object {
        const val DIGITS = 20
        const val GROUP = 4

        /** Twenty digits with nothing but spaces and dashes in between, and no further digit next to them. */
        private val pattern = Regex("(?<!\\p{Nd})\\p{Nd}{4}(?:[\\s\\-\\u00A0]*\\p{Nd}{4}){4}(?!\\p{Nd})")

        /** From a digit and the check digit so far to the next one, by H. Michael Damm. */
        private val damm = listOf(
            "0317598642", "7092154863", "4206871359", "1750983426", "6123045978",
            "3674209581", "5869720134", "8945362017", "9438617205", "2581436790",
        )

        internal fun of(address: ByteArray): PublicCode {
            val hash = ByteReader(MessageDigest.getInstance("SHA-256").digest(address))
            return PublicCode(hash.i64() ushr 1)
        }

        /** For a [value] that was stored. */
        fun of(value: Long): PublicCode? = if (value >= 0) PublicCode(value) else null

        /** Finds the digits in whatever text they were sent with. Null when they are not a public key. */
        fun parse(text: String): PublicCode? = pattern.findAll(text).firstNotNullOfOrNull { read(it.value) }

        private fun read(text: String): PublicCode? {
            val digits = text.mapNotNull { it.digitToIntOrNull() }.joinToString("")
            val data = digits.dropLast(1)
            if (checkDigit(data) != digits.last()) return null
            // Nineteen digits can also be more than 63 bits.
            return data.toLongOrNull()?.let { PublicCode(it) }
        }

        private fun checkDigit(data: String): Char =
            data.fold('0') { check, digit -> damm[check.digitToInt()][digit.digitToInt()] }
    }
}
