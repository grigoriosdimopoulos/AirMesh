package com.airmesh.mesh

import java.util.UUID
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CodecTest {
    private val alice = Identity.generate()
    private val bob = Identity.generate()
    private val fromAlice = PacketFactory(alice)
    private val fromBob = PacketFactory(bob)

    private val sealed = fromAlice.message("Αλίκη", outgoing("Γεια σου! 🪽", bob.publicKey))
    private val open = fromAlice.message("Αλίκη", outgoing("ανοιχτό", null))
    private val receipt = fromBob.receipt(
        "Bob", ReceiptKind.DELIVERED, List(3) { UUID.randomUUID() }, alice.node, listOf("Κώστας", "Eva"), 77,
    )
    private val announce = fromAlice.announce("Αλίκη", 42)

    @Test
    fun `packets survive encoding`() {
        listOf(sealed, open, receipt, announce).forEach { packet ->
            val moved = packet.aged(1_234).hop("Κώστας").hop("Eva")
            val copy = Packet.decode(moved.encode())
            assertContentEquals(moved.encode(), copy.encode())
            assertEquals(listOf("Κώστας", "Eva"), copy.route)
            assertEquals(Packet.DEFAULT_TTL - 2, copy.ttl)
            assertEquals(1_234, copy.ageMs)
        }
    }

    @Test
    fun `signatures still hold after hops`() {
        val a = Packet.decode(announce.hop("X").encode())
        assertTrue(PacketFactory.isGenuine(a, a.body as Body.Announce))
        val r = Packet.decode(receipt.hop("X").encode())
        assertTrue(PacketFactory.isGenuine(r, r.body as Body.Receipt))
        val m = Packet.decode(sealed.hop("X").aged(9).encode())
        assertEquals("Γεια σου! 🪽", fromBob.read(m, m.body as Body.Message))
        val o = Packet.decode(open.hop("X").encode())
        assertEquals("ανοιχτό", fromBob.read(o, o.body as Body.Message))
    }

    @Test
    fun `text and sender cannot be altered on the way`() {
        for (packet in listOf(sealed, open)) {
            val body = packet.body as Body.Message
            val altered = Body.Message(
                body.messageId, body.toName, body.toNode, body.senderKey, body.sealed,
                body.content.clone().also { it[0] = (it[0] + 1).toByte() }, body.signature,
            )
            assertNull(fromBob.read(Packet(packet.id, packet.origin, packet.originName, packet.createdAt, altered), altered))
            assertNull(fromBob.read(Packet(packet.id, packet.origin, "Eve", packet.createdAt, body), body))
        }
    }

    @Test
    fun `a carrier cannot read a sealed message`() {
        val body = sealed.body as Body.Message
        val carrier = PacketFactory(Identity.generate())
        assertNull(carrier.read(sealed, body))
        assertTrue("Γεια" !in String(sealed.encode(), Charsets.UTF_8))
    }

    @Test
    fun `retrying a message or a receipt keeps the packet id`() {
        val message = outgoing("x", bob.publicKey)
        assertEquals(fromAlice.message("Αλίκη", message).id, fromAlice.message("Αλίκη", message).id)
        val ids = listOf(message.id)
        assertEquals(
            fromBob.receipt("Bob", ReceiptKind.DELIVERED, ids, alice.node, emptyList(), 1).id,
            fromBob.receipt("Bob", ReceiptKind.DELIVERED, ids, alice.node, listOf("via"), 2).id,
        )
    }

    @Test
    fun `frames are found whatever the chunk size`() {
        val frames = listOf(
            Frame.Hello(Long.MIN_VALUE + 5, announce), Frame.Offer(List(300) { UUID.randomUUID() }), Frame.Want(emptyList()),
            Frame.Data(sealed), Frame.Typing(true), Frame.Lost(listOf(alice.node, bob.node)), Frame.Bye,
        )
        val stream = frames.map { it.encode() }.reduce(ByteArray::plus)
        for (size in listOf(1, 7, 20, 182, 512, stream.size)) {
            val decoder = FrameDecoder()
            val decoded = stream.asList().chunked(size).flatMap { decoder.feed(it.toByteArray()) }
            assertEquals(frames.map { it::class }, decoded.map { it::class }, "chunks of $size")
            assertContentEquals(stream, decoded.map { it.encode() }.reduce(ByteArray::plus))
        }
    }

    @Test
    fun `a lost or flipped byte is noticed`() {
        val bytes = Frame.Data(sealed).encode()
        assertFailsWith<MalformedException> {
            FrameDecoder().feed(bytes.clone().also { it[40] = (it[40] + 1).toByte() })
        }
        assertFailsWith<MalformedException> {
            FrameDecoder().feed(bytes.copyOfRange(0, 50) + bytes.copyOfRange(51, bytes.size) + bytes)
        }
    }

    @Test
    fun `frame types of newer versions are skipped`() {
        val payload = byteArrayOf(1, 2, 3)
        val unknown = ByteWriter().u8(Frame.MAGIC).u8(99).i32(3).raw(payload).i32(Frame.checksum(99, payload)).toByteArray()
        assertEquals(listOf(Frame.Bye), FrameDecoder().feed(unknown + Frame.Bye.encode()))
    }

    @Test
    fun `garbage never does more than raise MalformedException`() {
        val random = Random(1)
        val samples = listOf(sealed, open, receipt, announce).map { it.encode() }
        repeat(20_000) { round ->
            val bytes = samples[round % samples.size].clone()
            repeat(1 + random.nextInt(4)) { bytes[random.nextInt(bytes.size)] = random.nextInt().toByte() }
            val cut = bytes.copyOf(random.nextInt(bytes.size + 1))
            try {
                Packet.decode(if (round % 3 == 0) cut else bytes)
            } catch (_: MalformedException) {
            }
            try {
                FrameDecoder().feed(random.nextBytes(random.nextInt(64)))
            } catch (_: MalformedException) {
            }
        }
    }

    private fun outgoing(text: String, key: ByteArray?) = OutgoingMessage(UUID.randomUUID(), "Bob", key, text, 1_000)
}
