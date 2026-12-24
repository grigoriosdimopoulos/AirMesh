package com.airmesh.mesh

import java.security.GeneralSecurityException
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class IdentityTest {
    private val alice = Identity.generate()
    private val bob = Identity.generate()
    private val id = UUID.randomUUID()
    private val context = "context".toByteArray()

    @Test
    fun `only the recipient can open what was sealed`() {
        val sealed = alice.seal(bob.publicKey, id, context, "μυστικό".toByteArray())
        assertEquals("μυστικό", bob.open(alice.publicKey, id, context, sealed)?.decodeToString())
        assertNull(Identity.generate().open(alice.publicKey, id, context, sealed))
        assertNull(bob.open(Identity.generate().publicKey, id, context, sealed))
        assertNull(bob.open(alice.publicKey, UUID.randomUUID(), context, sealed))
        assertNull(bob.open(alice.publicKey, id, "other".toByteArray(), sealed))
    }

    @Test
    fun `an identity survives being stored`() {
        val copy = Identity.restore(alice.export(), alice.publicKey)
        assertEquals(alice.node, copy.node)
        val sealed = bob.seal(alice.publicKey, id, context, byteArrayOf(1, 2, 3))
        assertContentEquals(byteArrayOf(1, 2, 3), copy.open(bob.publicKey, id, context, sealed))
    }

    @Test
    fun `keys that are not points of the curve are refused`() {
        val bad = bob.publicKey.clone().also { it[10] = (it[10] + 1).toByte() }
        assertFailsWith<GeneralSecurityException> { alice.seal(bad, id, context, ByteArray(1)) }
        assertFailsWith<GeneralSecurityException> { alice.seal(ByteArray(64), id, context, ByteArray(1)) }
        assertFailsWith<GeneralSecurityException> { alice.seal(ByteArray(10), id, context, ByteArray(1)) }
        assertEquals(false, Identity.verify(bad, context, alice.sign(context)))
    }

    @Test
    fun `both phones show the same security code`() {
        val code = Identity.securityCode(alice.publicKey, bob.publicKey)
        assertEquals(code, Identity.securityCode(bob.publicKey, alice.publicKey))
        assertEquals(6, code.split(" ").size)
        assertNotEquals(code, Identity.securityCode(alice.publicKey, Identity.generate().publicKey))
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

    private fun hex(text: String) = text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
