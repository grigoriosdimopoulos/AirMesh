package com.airmesh.mesh

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AddressTest {
    private val alice = Identity.generate()
    private val bob = Identity.generate()

    @Test
    fun `the public code opens the card`() {
        assertEquals(alice.address, alice.card.open(alice.address.code))
        assertNull(alice.card.open(bob.address.code))
        assertNull(alice.card.open(assertNotNull(PublicCode.of(alice.address.code.value xor 1))))
    }

    @Test
    fun `a card does not show the entry`() {
        val card = alice.card.toBytes().asList()
        val entry = alice.address.entry.asList()
        assertTrue(card.windowed(entry.size).none { it == entry })
    }

    @Test
    fun `nobody can pass off the entry of somebody else as their own`() {
        val thief = Address(bob.address.key, alice.address.entry)
        assertNotEquals(alice.address.code, thief.code)
        assertNull(Card.of(thief).open(alice.address.code))
    }

    @Test
    fun `addresses and cards survive being stored`() {
        assertEquals(alice.address, Address.fromBytes(alice.address.toBytes()))
        assertEquals(alice.card, Card.fromBytes(alice.card.toBytes()))
        assertNull(Address.fromBytes(ByteArray(64)))
        assertNull(Card.fromBytes(ByteArray(81)))
    }

    @Test
    fun `codes are found in whatever they are sent with`() {
        val code = alice.address.code
        val digits = code.digits
        assertEquals(PublicCode.DIGITS, digits.length)
        assertEquals(digits, code.toString().replace(" ", ""))
        for (text in listOf(
            digits, code.toString(), "  $code\n", digits.chunked(4).joinToString("-"), digits.chunked(4).joinToString("\u00A0"),
            "Γράψε μου στο AirMesh!\nΝίκος 2, δημόσιο κλειδί:\n$code\n(τηλ. 210 1234567)",
            digits.map { '\u0660' + it.digitToInt() }.joinToString(""),
        )) assertEquals(code, PublicCode.parse(text), text)
        for (text in listOf("", "1234", digits.dropLast(1), digits + "1", "1$digits", digits.drop(1), "9".repeat(20))) {
            assertNull(PublicCode.parse(text), text)
        }
        assertEquals(code, PublicCode.of(code.value))
        assertNull(PublicCode.of(-1))
        assertEquals("0000 0000 0000 0000 0000", PublicCode.of(0).toString())
    }

    @Test
    fun `a digit that is wrong or in the wrong place is noticed`() {
        val random = Random(7)
        repeat(300) {
            val digits = assertNotNull(PublicCode.of(random.nextLong(Long.MAX_VALUE))).digits
            digits.indices.forEach { at ->
                ('0'..'9').filter { it != digits[at] }.forEach { wrong ->
                    assertNull(PublicCode.parse(digits.replaceRange(at, at + 1, "$wrong")))
                }
                if (at > 0 && digits[at - 1] != digits[at]) {
                    assertNull(PublicCode.parse(digits.replaceRange(at - 1, at + 1, "${digits[at]}${digits[at - 1]}")))
                }
            }
        }
    }
}
