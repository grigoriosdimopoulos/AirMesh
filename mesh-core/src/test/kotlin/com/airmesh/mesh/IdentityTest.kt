package com.airmesh.mesh

import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IdentityTest {
    private val alice = Identity.generate()
    private val bob = Identity.generate()
    private val id = UUID.randomUUID()
    private val context = "context".toByteArray()

    @Test
    fun `only the recipient can open what was sealed`() {
        val sealed = alice.seal(bob.address, id, context, "μυστικό".toByteArray())
        assertEquals("μυστικό", bob.open(alice.address.key, id, context, sealed)?.decodeToString())
        assertNull(Identity.generate().open(alice.address.key, id, context, sealed))
        assertNull(bob.open(Identity.generate().address.key, id, context, sealed))
        assertNull(bob.open(alice.address.key, UUID.randomUUID(), context, sealed))
        assertNull(bob.open(alice.address.key, id, "other".toByteArray(), sealed))
    }

    @Test
    fun `who does not know the entry cannot write`() {
        val guess = Address(bob.address.key, ByteArray(16))
        assertNull(bob.open(alice.address.key, id, context, alice.seal(guess, id, context, byteArrayOf(1))))
    }

    @Test
    fun `an identity survives being stored`() {
        val copy = Identity.restore(alice.export())
        assertEquals(alice.address, copy.address)
        val sealed = bob.seal(alice.address, id, context, byteArrayOf(1, 2, 3))
        assertContentEquals(byteArrayOf(1, 2, 3), copy.open(bob.address.key, id, context, sealed))
        assertFailsWith<GeneralSecurityException> { Identity.restore(ByteArray(10)) }
        assertFailsWith<GeneralSecurityException> { Identity.restore(ByteArray(200)) }
    }

    @Test
    fun `keys that are not points of the curve are refused`() {
        val bad = bob.address.key.clone().also { it[10] = (it[10] + 1).toByte() }
        for (key in listOf(bad, ByteArray(64), ByteArray(10))) {
            val address = Address(key, bob.address.entry)
            assertFailsWith<GeneralSecurityException> { alice.seal(address, id, context, ByteArray(1)) }
        }
        assertEquals(false, Identity.verify(bad, context, alice.sign(context)))
    }

    /** The expected values come from another implementation, see RFC 7914, FIPS 186-4 and Damm. */
    @Test
    fun `name and password give the same account everywhere`() {
        val progress = mutableListOf<Float>()
        val nikos = Identity.of("Νίκος", "τρία πουλάκια κάθονταν") { progress += it }
        assertEquals("b82995217631", nikos.node.toString())
        assertEquals("4165 0545 8811 8918 8019", nikos.address.code.toString())
        assertEquals("6980 2105 3947 3765 5167", Identity.of("Maria", "correct horse battery staple").address.code.toString())
        assertEquals(progress.sorted(), progress)
        assertEquals(1f, progress.last())

        val sealed = alice.seal(nikos.address, id, context, "γεια".toByteArray())
        assertEquals("γεια", Identity.restore(nikos.export()).open(alice.address.key, id, context, sealed)?.decodeToString())
        assertTrue(Identity.verify(nikos.address.key, context, nikos.sign(context)))
    }

    @Test
    fun `how the name is written does not matter but every sign of the password does`() {
        val code = Identity.of("Νίκος", "τρία πουλάκια κάθονταν").address.code
        // The accent made of one character or of two, and a space that slipped in at the end.
        assertEquals(code, Identity.of(" ΝΙΚΟΣ", "τρι\u0301α πουλα\u0301κια ka\u0301θονταν ".replace("ka", "κα")).address.code)
        assertNotEquals(code, Identity.of("Νίκος", "Τρία πουλάκια κάθονταν").address.code)
        assertNotEquals(code, Identity.of("Νίκη", "τρία πουλάκια κάθονταν").address.code)
    }

    @Test
    fun `public keys are calculated like the platform does it`() {
        repeat(20) {
            val pair = Curve.newKeyPair()
            val secret = (pair.private as ECPrivateKey).s
            val expected = Curve.encode(pair.public as ECPublicKey)
            assertContentEquals(expected, Curve.publicKeyOf(secret))
            assertEquals(secret, (Curve.decodePrivate(Curve.encodePrivate(secret, expected)) as ECPrivateKey).s)
        }
        // Also at the edges, where a mistake in the formula would show.
        val order = BigInteger("ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551", 16)
        val one = Curve.publicKeyOf(BigInteger.ONE)
        val last = Curve.publicKeyOf(order - BigInteger.ONE)
        assertContentEquals(one.copyOf(32), last.copyOf(32))
        (listOf(2, 3, 4, 7, 255).map { it.toBigInteger() } + (order - BigInteger.TWO)).forEach { Curve.decode(Curve.publicKeyOf(it)) }
        assertEquals(BigInteger.ONE, Curve.secretFrom(ByteArray(48)))
        assertTrue(Curve.secretFrom(ByteArray(48) { -1 }) < order)
    }

    /** RFC 5869, test case 1. */
    @Test
    fun `hkdf matches the standard`() {
        val okm = Identity.hkdf(
            secret = ByteArray(22) { 0x0b },
            salt = hex("000102030405060708090a0b0c"),
            info = hex("f0f1f2f3f4f5f6f7f8f9"),
            length = 42,
        )
        assertContentEquals(
            hex("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865"),
            okm,
        )
    }

    /** RFC 7914, section 12. */
    @Test
    fun `scrypt matches the standard`() {
        fun derive(password: String, salt: String, cost: Int, blockSize: Int, lanes: Int) =
            Scrypt.derive(password.toByteArray(), salt.toByteArray(), cost, blockSize, lanes, 64)
        assertContentEquals(
            hex(
                "77d6576238657b203b19ca42c18a0497f16b4844e3074ae8dfdffa3fede21442" +
                    "fcd0069ded0948f8326a753a0fc81f17e8d3e0fb2e0d3628cf35e20c38d18906",
            ),
            derive("", "", 16, 1, 1),
        )
        assertContentEquals(
            hex(
                "fdbabe1c9d3472007856e7190d01e9fe7c6ad7cbc8237830e77376634b373162" +
                    "2eaf30d92e22a3886ff109279d9830dac727afb94a83ee6d8360cbdfa2cc0640",
            ),
            derive("password", "NaCl", 1024, 8, 16),
        )
        assertContentEquals(
            hex(
                "7023bdcb3afd7348461c06cd81fd38ebfda8fbba904f8e3ea9b543f6545da1f2" +
                    "d5432955613f0fcf62d49705242a9af9e61e85dc0d651e40dfcf017b45575887",
            ),
            derive("pleaseletmein", "SodiumChloride", 16_384, 8, 1),
        )
    }

    @Test
    fun `scrypt gives the same with less memory and takes less of it`() {
        fun derive(cost: Int, blockSize: Int, lanes: Int, spare: Long, taken: MutableList<Int>, most: Int = Int.MAX_VALUE) =
            Scrypt.derive(
                "password".toByteArray(), "NaCl".toByteArray(), cost, blockSize, lanes, 64, spare,
                allocate = { size ->
                    if (size > most) throw OutOfMemoryError("$size words")
                    IntArray(size).also { taken += size }
                },
            )
        val whole = 1_024 * 256
        val plenty = mutableListOf<Int>()
        val expected = derive(1_024, 8, 16, Long.MAX_VALUE, plenty)
        assertEquals(listOf(whole), plenty)
        // Every part of the memory down to the smallest one that is still worth it.
        for ((spare, part) in listOf(4L * whole to 1, 4L * whole - 1 to 2, 4L * whole / 3 to 4, 4L * whole / 8 to 8, 0L to 16)) {
            val taken = mutableListOf<Int>()
            assertContentEquals(expected, derive(1_024, 8, 16, spare, taken), "with $spare bytes")
            assertEquals(listOf(whole / part), taken, "with $spare bytes")
        }
        // It looked like enough, but it was not there.
        for (part in listOf(2, 4, 16)) {
            val taken = mutableListOf<Int>()
            assertContentEquals(expected, derive(1_024, 8, 16, Long.MAX_VALUE, taken, most = whole / part), "one in $part")
            assertEquals(listOf(whole / part), taken)
        }
        assertFailsWith<OutOfMemoryError> { derive(1_024, 8, 16, Long.MAX_VALUE, mutableListOf(), most = whole / 32) }
        // Something small that has less to remember than there are parts.
        val small = derive(4, 1, 1, Long.MAX_VALUE, mutableListOf())
        val one = mutableListOf<Int>()
        assertContentEquals(small, derive(4, 1, 1, 0, one))
        assertEquals(listOf(32), one)
    }

    @Test
    fun `scrypt stops when nobody waits for it any more`() {
        var heard = 0
        assertFailsWith<IllegalStateException> {
            Scrypt.derive(ByteArray(0), ByteArray(0), 16_384, 8, 1, 64) {
                heard++
                check(it < 0.25f) { "enough" }
            }
        }
        // It tells how far it is every 1024 steps, and a quarter of the way is 8192 of them.
        assertEquals(9, heard)
    }

    private fun hex(text: String) = text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
