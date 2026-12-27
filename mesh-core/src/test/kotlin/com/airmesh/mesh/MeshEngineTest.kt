package com.airmesh.mesh

import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SECOND = 1_000L
private const val MINUTE = 60 * SECOND
private const val HOUR = 60 * MINUTE

class MeshEngineTest {
    private fun world(block: World.() -> Unit) = runTest {
        World(this).apply {
            block()
            assertEquals(emptyList(), phones.flatMap { it.errors }.map { it.toString() })
        }
    }

    @Test
    fun `two phones side by side exchange messages at once`() = world {
        val nikos = phone("Νίκος")
        val maria = phone("Μαρία")
        connect(nikos, maria)
        pass(SECOND)
        assertEquals(listOf("Μαρία"), nikos.reachable)
        assertEquals(listOf("Νίκος"), maria.reachable)

        val hello = nikos.write(maria, "Γεια!")
        val answer = maria.write(nikos, "Καλώς τον")
        pass(SECOND)
        assertEquals("Γεια!", maria.inbox.single().text)
        assertEquals("Καλώς τον", nikos.inbox.single().text)
        assertTrue(nikos.has(ReceiptKind.DELIVERED, hello))
        assertTrue(maria.has(ReceiptKind.DELIVERED, answer))
        assertEquals(listOf(hello to "Μαρία"), nikos.handedOver)

        maria.read(maria.inbox.single())
        pass(SECOND)
        assertTrue(nikos.has(ReceiptKind.READ, hello))
        assertTrue(nikos.store.messages().isEmpty())
    }

    @Test
    fun `a message hops over phones in between and the receipt comes back`() = world {
        val line = listOf("A", "B", "C", "D", "E").map { phone(it) }
        line.zipWithNext { a, b -> connect(a, b) }
        pass(5 * SECOND)
        assertEquals(listOf("B", "C", "D", "E"), line[0].reachable)
        assertEquals(4, line[0].engine.peers.value.last().hops)

        val id = line[0].write(line[4], "over four hops")
        pass(5 * SECOND)
        assertEquals("over four hops", line[4].inbox.single().text)
        assertEquals(listOf("B", "C", "D"), line[4].inbox.single().path)
        assertTrue(line[0].has(ReceiptKind.DELIVERED, id))
        assertEquals(listOf("B", "C", "D"), line[0].receipts.single().path)
        assertEquals(listOf(0, 1, 1, 1, 0), line.map { it.carried })
        assertTrue(line.subList(1, 4).all { it.inbox.isEmpty() })
        assertTrue(line.all { it.store.messages().isEmpty() }, "carriers drop delivered messages")
    }

    @Test
    fun `a phone carries a message to somebody the sender never meets`() = world {
        val sender = phone("Sender", clockSkewMs = 5 * HOUR)
        val courier = phone("Courier", clockSkewMs = -3 * HOUR)
        val recipient = phone("Recipient")
        val id = sender.write(recipient, "see you at eight")
        pass(HOUR)
        connect(sender, courier)
        pass(5 * SECOND)
        part(sender, courier)
        assertEquals(listOf(id to "Courier"), sender.handedOver)
        pass(2 * HOUR)
        connect(courier, recipient)
        pass(5 * SECOND)
        part(courier, recipient)

        val message = recipient.inbox.single()
        assertEquals("see you at eight", message.text)
        assertEquals(listOf("Courier"), message.path)
        val writtenAgo = 1_700_000_000_000 + 3 * HOUR + 10 * SECOND - message.writtenAt
        assertTrue(abs(writtenAgo - 3 * HOUR) < 20 * SECOND, "wrong clocks do not matter, was $writtenAgo ms ago")

        assertFalse(sender.has(ReceiptKind.DELIVERED, id))
        pass(HOUR)
        connect(courier, sender)
        pass(5 * SECOND)
        assertTrue(sender.has(ReceiptKind.DELIVERED, id))
        assertEquals(listOf("Courier"), sender.receipts.single().path)
        assertTrue(courier.store.messages().isEmpty())
    }

    @Test
    fun `the public code is enough to write to somebody who was only heard of`() = world {
        val anna = phone("Anna")
        val courier = phone("Courier")
        val zoe = phone("Zoe")
        connect(zoe, courier)
        pass(5 * SECOND)
        part(zoe, courier)
        pass(3 * HOUR)
        connect(courier, anna)
        pass(5 * SECOND)
        assertEquals(zoe.identity.card, anna.known["Zoe"]?.card)
        assertEquals(listOf("Courier"), anna.reachable, "Zoe is known but not around")

        val id = anna.writeTo(zoe.identity.address.code, "hi")
        pass(5 * SECOND)
        part(courier, anna)
        connect(courier, zoe)
        pass(5 * SECOND)
        assertEquals("hi", zoe.inbox.single().text)
        part(courier, zoe)
        connect(courier, anna)
        pass(5 * SECOND)
        assertTrue(anna.has(ReceiptKind.DELIVERED, id))
    }

    @Test
    fun `what was written with a public code goes out as soon as its owner turns up`() = world {
        val anna = phone("Anna")
        val other = phone("Zoe")
        val zoe = phone("Zoe")
        val ids = List(3) { anna.writeTo(zoe.identity.address.code, "hi $it") }
        connect(anna, other)
        pass(HOUR)
        assertTrue(anna.store.messages().isEmpty() && other.inbox.isEmpty(), "somebody of the same name gets nothing")
        connect(other, zoe)
        pass(5 * SECOND)
        assertEquals(listOf("hi 0", "hi 1", "hi 2"), zoe.inbox.map { it.text }.sorted())
        assertEquals(0, zoe.copies)
        assertTrue(ids.all { anna.has(ReceiptKind.DELIVERED, it) })
        assertEquals(0, other.inbox.size)
    }

    @Test
    fun `nobody can write without the public code`() = world {
        val stranger = phone("Stranger")
        val anna = phone("Anna")
        connect(stranger, anna)
        pass(SECOND)
        // The key is on the card for everybody to see. What is missing has to be guessed.
        val guess = Address(assertNotNull(stranger.known["Anna"]).card.key, ByteArray(16))
        val id = stranger.write(anna, "Hey you", guess)
        pass(2 * MINUTE)
        assertTrue(anna.inbox.isEmpty())
        assertFalse(stranger.has(ReceiptKind.DELIVERED, id))
    }

    @Test
    fun `a message can be answered without knowing the public code`() = world {
        val anna = phone("Anna")
        val zoe = phone("Zoe")
        connect(anna, zoe)
        pass(SECOND)
        anna.writeTo(zoe.identity.address.code, "hi")
        pass(SECOND)
        val message = zoe.inbox.single()
        assertEquals(anna.identity.address.code, message.from.code)
        zoe.write(anna, "hi you", message.from)
        pass(SECOND)
        assertEquals("hi you", anna.inbox.single().text)
    }

    @Test
    fun `long texts get through the smallest packets`() = world {
        val a = phone("A")
        val b = phone("B")
        connect(a, b, chunk = 20, latencyMs = 5)
        pass(5 * SECOND)
        val text = "Μῆνιν ἄειδε θεὰ ".repeat(250)
        val id = a.write(b, text)
        pass(30 * SECOND)
        assertEquals(text, b.inbox.single().text)
        assertTrue(a.has(ReceiptKind.DELIVERED, id))
    }

    @Test
    fun `a connection that breaks halfway loses nothing`() = world {
        val a = phone("A")
        val b = phone("B")
        val texts = List(6) { "message $it " + "x".repeat(200) }
        texts.forEach { a.write(b, it); pass(SECOND) }
        var attempts = 0
        while (b.inbox.size < texts.size || a.receipts.size < texts.size) {
            connect(a, b, chunk = 100, breakAfter = 900 + 611 * attempts)
            pass(20 * SECOND)
            part(a, b)
            assertTrue(++attempts < 20, "gave up with ${b.inbox.size} messages")
        }
        assertEquals(texts, b.inbox.sortedBy { it.writtenAt }.map { it.text })
        assertTrue(attempts > 2, "the test should have broken a few connections")
    }

    @Test
    fun `both phones connecting at once end up with one connection`() = world {
        val a = phone("A")
        val b = phone("B")
        connect(a, b)
        connect(b, a)
        pass(5 * SECOND)
        assertTrue(connected(a, b))
        val id = a.write(b, "once")
        pass(5 * SECOND)
        assertEquals(1, b.inbox.size)
        assertEquals(0, b.copies)
        assertTrue(a.has(ReceiptKind.DELIVERED, id))
        assertEquals(listOf("B"), a.reachable)
    }

    @Test
    fun `a phone that comes back replaces its dead connection`() = world {
        val a = phone("A")
        val b = phone("B")
        connect(a, b)
        pass(SECOND)
        connect(a, b)
        pass(5 * SECOND)
        a.write(b, "still there?")
        pass(5 * SECOND)
        assertEquals("still there?", b.inbox.single().text)
    }

    @Test
    fun `a restarted phone is not taken for a second connection`() {
        val (small, large) = List(2) { Identity.generate() }.sortedBy { it.node }
        for ((survivor, restarted) in listOf(small to large, large to small)) world {
            val a = phone("A", identity = survivor)
            val b = phone("B", identity = restarted)
            connect(a, b)
            pass(SECOND)
            // Only the app of B ends. Bluetooth keeps the connection, but nobody listens to it any more.
            b.switchOff()
            val again = phone("B", store = b.store, identity = restarted)
            connect(again, a)
            pass(SECOND)
            assertTrue(connected(again, a))
            assertFalse(connected(a, b))
            val id = a.write(again, "are you back?")
            pass(SECOND)
            assertEquals("are you back?", again.inbox.single().text)
            assertTrue(a.has(ReceiptKind.DELIVERED, id))
        }
    }

    @Test
    fun `a message for a phone with a closed route is passed to the others`() = world {
        val a = phone("A")
        val b = phone("B")
        val c = phone("C")
        connect(a, b, breakAfter = 1_200)
        connect(a, c)
        connect(c, b)
        pass(2 * SECOND)
        val id = a.write(b, "x".repeat(900))
        pass(MINUTE)
        assertEquals(1, b.inbox.size)
        assertTrue(a.has(ReceiptKind.DELIVERED, id))
    }

    @Test
    fun `everybody drops a message once it has arrived`() = world {
        val a = phone("A")
        val b = phone("B")
        val others = List(4) { phone("other$it") }
        others.forEach { connect(a, it) }
        pass(SECOND)
        val id = a.write(b, "hello")
        pass(SECOND)
        assertTrue(others.all { it.store.messages().size == 1 })
        connect(others[2], b)
        pass(5 * SECOND)
        assertTrue(a.has(ReceiptKind.DELIVERED, id))
        assertTrue(others.all { it.store.messages().isEmpty() })
        others.filter { it !== others[2] }.forEach { connect(it, b) }
        pass(5 * MINUTE)
        assertEquals(1, b.inbox.size)
    }

    @Test
    fun `packets stop after ten hops`() = world {
        val line = List(14) { phone("p$it") }
        line.zipWithNext { a, b -> connect(a, b) }
        pass(MINUTE)
        line[0].write(line[10], "ten")
        line[0].write(line[12], "twelve")
        pass(MINUTE)
        assertEquals(1, line[10].inbox.size)
        assertEquals(0, line[12].inbox.size)
        assertEquals(0, line[11].carried)
    }

    @Test
    fun `nobody but the recipient can confirm a message`() = world {
        val a = phone("A")
        val b = phone("B")
        val liar = phone("B")
        val courier = phone("Courier")
        connect(a, courier)
        connect(courier, liar)
        pass(SECOND)
        val id = a.write(b, "secret")
        pass(SECOND)
        val forged = PacketFactory(liar.identity)
            .receipt("B", ReceiptKind.DELIVERED, listOf(id), a.identity.node, emptyList(), 0)
        liar.plant(forged)
        pass(3 * MINUTE)
        assertFalse(a.has(ReceiptKind.DELIVERED, id))
        assertEquals(1, a.store.messages().size)
        assertEquals(1, courier.store.messages().size)
        connect(courier, b)
        pass(5 * SECOND)
        assertEquals("secret", b.inbox.single().text)
        assertTrue(a.has(ReceiptKind.DELIVERED, id))
    }

    @Test
    fun `a receipt signed with the wrong key is refused by carriers and sender`() = world {
        val a = phone("A")
        val b = phone("B")
        val liar = phone("Liar")
        val courier = phone("Courier")
        connect(a, courier)
        connect(courier, liar)
        connect(a, liar)
        pass(SECOND)
        val id = a.write(b, "secret")
        pass(SECOND)
        val real = PacketFactory(b.identity).receipt("B", ReceiptKind.DELIVERED, listOf(id), a.identity.node, emptyList(), 0)
        val body = real.body as Body.Receipt
        val forged = Body.Receipt(
            body.kind, body.messageIds, body.toNode, body.recipientKey, body.path,
            signature = liar.identity.sign(byteArrayOf(1)),
        )
        liar.plant(Packet(real.id, real.origin, real.originName, real.createdAt, forged))
        pass(3 * MINUTE)
        assertTrue(a.receipts.isEmpty())
        assertEquals(1, a.store.messages().size)
        assertEquals(1, courier.store.messages().size)
    }

    @Test
    fun `nobody can announce or write in the name of another phone`() = world {
        val a = phone("A")
        val b = phone("B")
        val liar = phone("Liar")
        connect(a, liar)
        pass(SECOND)
        val announce = PacketFactory(b.identity).announce("B", 5)
        val fakeName = Packet(announce.id, announce.origin, "Hacked", announce.createdAt, announce.body)
        liar.plant(fakeName)
        val message = PacketFactory(liar.identity)
            .message("B", OutgoingMessage(java.util.UUID.randomUUID(), a.identity.address, "I am B", 5))
        liar.plant(Packet(message.id, b.identity.node, "B", message.createdAt, message.body))
        pass(3 * MINUTE)
        assertNull(a.known["Hacked"])
        assertTrue(a.inbox.isEmpty())
    }

    @Test
    fun `phones that leave are no longer shown`() = world {
        val a = phone("A")
        val b = phone("B")
        val c = phone("C")
        connect(a, b)
        connect(b, c)
        pass(5 * SECOND)
        assertEquals(listOf("B", "C"), a.reachable)
        part(b, c)
        pass(4 * MINUTE)
        assertEquals(listOf("B"), a.reachable)
        part(a, b)
        pass(SECOND)
        assertEquals(emptyList(), a.reachable)
        connect(a, b)
        pass(SECOND)
        assertEquals(listOf("B"), a.reachable)
    }

    @Test
    fun `everybody notices at once when a phone leaves or returns`() = world {
        val line = List(5) { phone("P$it") }
        line.zipWithNext { a, b -> connect(a, b) }
        pass(5 * SECOND)
        assertEquals(listOf("P1", "P2", "P3", "P4"), line[0].reachable)
        part(line[2], line[3])
        pass(SECOND)
        assertEquals(listOf("P1", "P2"), line[0].reachable)
        assertEquals(listOf("P2", "P0"), line[1].reachable.sortedDescending())
        assertEquals(listOf("P3"), line[4].reachable)
        // So soon that everybody still has the same announcement.
        connect(line[2], line[3])
        pass(2 * SECOND)
        assertEquals(listOf("P1", "P2", "P3", "P4"), line[0].reachable)
        assertEquals(listOf("P3", "P2", "P1", "P0"), line[4].reachable)
        assertEquals(listOf("P3", "P2", "P1"), line[0].engine.peers.value.last().via)
    }

    @Test
    fun `somebody who has left is not reachable for those who come later`() = world {
        val a = phone("A")
        val b = phone("B")
        val c = phone("C")
        val d = phone("D")
        connect(c, d)
        connect(a, b)
        pass(5 * SECOND)
        part(a, b)
        pass(20 * SECOND)
        connect(b, c)
        pass(3 * SECOND)
        assertEquals(listOf("B", "D"), c.reachable)
        assertEquals(listOf("C", "B"), d.reachable)
        assertEquals(a.identity.node, c.known["A"]?.node, "the key still travels, so that messages are encrypted")
        connect(a, b)
        pass(2 * SECOND)
        assertEquals(listOf("B", "D", "A"), c.reachable)
        assertEquals(listOf("C", "B", "A"), d.reachable)
    }

    @Test
    fun `a lost connection does not matter while there is another way`() = world {
        val a = phone("A")
        val b = phone("B")
        val c = phone("C")
        val d = phone("D")
        connect(a, b)
        connect(b, c)
        connect(b, d)
        connect(c, d)
        pass(5 * SECOND)
        part(b, d)
        pass(2 * SECOND)
        assertEquals(listOf("A", "C", "D"), b.reachable)
        assertEquals(listOf("C"), b.engine.peers.value.single { it.name == "D" }.via)
        assertEquals(listOf("B", "C", "D"), a.reachable)
        assertEquals(listOf("C", "B"), a.engine.peers.value.single { it.name == "D" }.via)
        part(c, d)
        pass(SECOND)
        assertEquals(listOf("B", "C"), a.reachable)
        assertEquals(emptyList(), d.reachable)
    }

    @Test
    fun `everybody finds the way around a broken connection`() = world {
        val ring = List(6) { phone("P$it") }
        ring.forEachIndexed { i, phone -> connect(phone, ring[(i + 1) % 6]) }
        pass(5 * SECOND)
        assertEquals(1, ring[0].engine.peers.value.single { it.name == "P1" }.hops)
        part(ring[0], ring[1])
        pass(10 * SECOND)
        ring.forEach { phone -> assertEquals(5, phone.reachable.size, "$phone sees ${phone.reachable}") }
        assertEquals(listOf("P2", "P3", "P4", "P5"), ring[0].engine.peers.value.single { it.name == "P1" }.via)
    }

    @Test
    fun `somebody known by hearsay is noticed when they turn up`() = world {
        val a = phone("A")
        val b = phone("B")
        val c = phone("C")
        val d = phone("D")
        connect(a, b)
        pass(5 * SECOND)
        part(a, b)
        pass(SECOND)
        connect(b, c)
        pass(3 * SECOND)
        part(b, c)
        assertEquals(a.identity.node, c.known["A"]?.node)
        // It still has the same announcement, of which C believes that it is nothing new.
        connect(a, d)
        pass(2 * SECOND)
        connect(c, d)
        pass(8 * SECOND)
        assertEquals(listOf("D", "A"), c.reachable)
    }

    @Test
    fun `two who connect while somebody joins do not miss it`() = world {
        val a = phone("A")
        val b = phone("B")
        val c = phone("C")
        val d = phone("D")
        connect(a, b)
        pass(5 * SECOND)
        part(a, b)
        pass(12 * SECOND)
        connect(c, d)
        connect(a, c)
        connect(b, d)
        pass(10 * SECOND)
        listOf(a, b, c, d).forEach { assertEquals(3, it.reachable.size, "$it sees ${it.reachable}") }
    }

    @Test
    fun `old friends do not tell each other the same things again`() = world {
        val a = phone("A")
        val b = phone("B")
        repeat(25) {
            val other = phone("P$it")
            connect(a, other)
            pass(2 * MINUTE)
            part(a, other)
            connect(b, other)
            pass(SECOND)
            part(b, other)
        }
        connect(a, b)
        pass(20 * SECOND)
        part(a, b)
        assertEquals(25, a.known.keys.count { it.startsWith("P") })
        assertEquals(25, b.known.keys.count { it.startsWith("P") })
        val frames = listOf(2 * SECOND, MINUTE, HOUR).map { apart ->
            pass(apart)
            val before = sent
            connect(a, b)
            pass(20 * SECOND)
            part(a, b)
            sent - before
        }
        // Shortly afterwards they still ask about the last one, who might have come back.
        assertTrue(frames.all { it <= 12 }, "$frames frames")
        assertEquals(4, frames.last(), "a greeting and a list from each of them")
    }

    @Test
    fun `phones always agree on who is there`() {
        List(24) { it }.parallelStream().forEach { seed ->
            world {
                val random = Random(seed)
                val people = List(random.nextInt(3, 10)) { phone("P$it", clockSkewMs = random.nextLong(-6 * HOUR, 6 * HOUR)) }
                fun around(phone: World.Phone): Set<World.Phone> {
                    val found = mutableSetOf(phone)
                    val next = ArrayDeque(found)
                    while (next.isNotEmpty()) {
                        val one = next.removeFirst()
                        people.filter { it !in found && connected(one, it) }.forEach {
                            found += it
                            next += it
                        }
                    }
                    return found - phone
                }
                repeat(40) { round ->
                    repeat(random.nextInt(1, 4)) {
                        val (a, b) = people.shuffled(random)
                        if (connected(a, b)) part(a, b) else connect(a, b, chunk = listOf(20, 180, 509).random(random))
                        pass(random.nextLong(100))
                    }
                    pass(random.nextLong(10 * SECOND, 40 * SECOND))
                    people.forEach { person ->
                        val expected = around(person).map { it.name }.sorted()
                        assertEquals(expected, person.reachable.sorted(), "seed $seed, round $round: $person")
                    }
                }
            }
        }
    }

    @Test
    fun `the news that somebody has left does not go around in circles`() {
        List(40) { it }.parallelStream().forEach { seed ->
            world {
                val random = Random(seed)
                val group = List(6) { phone("P$it") }
                group.forEachIndexed { i, a -> group.drop(i + 1).forEach { b -> connect(a, b) } }
                // Around the moment when everybody announces itself again.
                pass(59 * SECOND + random.nextLong(2 * SECOND))
                val before = sent
                group.drop(1).shuffled(random).forEach {
                    part(group[0], it)
                    pass(random.nextLong(200))
                }
                pass(20 * SECOND)
                assertTrue(sent - before < 600, "seed $seed: ${sent - before} frames because one phone has left")
                group.drop(1).forEach { assertEquals(4, it.reachable.size, "seed $seed: $it sees ${it.reachable}") }
            }
        }
    }

    @Test
    fun `everybody learns how a name is spelled now`() = world {
        val a = phone("A")
        val b = phone("B")
        val c = phone("Νικος")
        connect(a, b)
        connect(b, c)
        pass(5 * SECOND)
        // Logs out and in again.
        c.switchOff()
        part(b, c)
        pass(HOUR)
        val again = phone("Νίκος", store = c.store, identity = c.identity)
        connect(b, again)
        pass(5 * SECOND)
        assertEquals(listOf("B", "Νίκος"), a.reachable)
        assertEquals(c.identity.node, a.known["Νίκος"]?.node)
    }

    @Test
    fun `everything survives a restart`() = world {
        val store = MemoryStore()
        val identity = Identity.generate()
        val a = phone("A", store = store, identity = identity)
        val b = phone("B")
        val courier = phone("Courier")
        connect(b, courier)
        pass(SECOND)
        part(b, courier)
        connect(a, courier)
        pass(SECOND)
        partAll()
        val id = a.write(b, "written before the restart")
        pass(SECOND)
        a.switchOff()
        pass(HOUR)

        val restarted = phone("A", store = store, identity = identity)
        restarted.sent[id] = b.identity.node
        connect(restarted, b)
        pass(5 * SECOND)
        assertEquals("written before the restart", b.inbox.single().text)
        assertTrue(restarted.has(ReceiptKind.DELIVERED, id))
    }

    @Test
    fun `a message that could not be stored is not confirmed and comes again`() = world {
        val a = phone("A")
        val b = phone("B")
        b.storageBroken = true
        connect(a, b)
        pass(SECOND)
        val id = a.write(b, "important")
        pass(5 * SECOND)
        assertFalse(a.has(ReceiptKind.DELIVERED, id))
        assertEquals(1, b.errors.size)
        b.errors.clear()
        b.storageBroken = false
        pass(2 * MINUTE)
        assertEquals("important", b.inbox.single().text)
        assertTrue(a.has(ReceiptKind.DELIVERED, id))
    }

    @Test
    fun `a deleted message does not come back with a late copy`() = world {
        val a = phone("A")
        val b = phone("B")
        val courier = phone("Courier")
        connect(a, courier)
        pass(SECOND)
        a.write(b, "delete me")
        pass(SECOND)
        partAll()
        connect(a, b)
        pass(5 * SECOND)
        b.inbox.clear()
        connect(courier, b)
        pass(2 * MINUTE)
        assertTrue(b.inbox.isEmpty())
        assertTrue(courier.store.messages().isEmpty())
    }

    @Test
    fun `phones that slept next to each other stay connected`() = world {
        val a = phone("A")
        val b = phone("B")
        connect(a, b)
        pass(20 * SECOND)
        a.sleep(60 * MINUTE)
        b.sleep(60 * MINUTE)
        pass(20 * SECOND)
        assertTrue(connected(a, b))
        val id = a.write(b, "awake?")
        pass(5 * SECOND)
        assertTrue(a.has(ReceiptKind.DELIVERED, id))
    }

    @Test
    fun `others are asked at once when the recipient walks away`() = world {
        val a = phone("A")
        val b = phone("B")
        val courier = phone("Courier")
        connect(a, courier)
        connect(a, b)
        // Right after a regular comparison, so that the next one is far away.
        pass(52 * SECOND)
        part(a, b)
        connect(a, b, breakAfter = 2_500)
        pass(SECOND)
        assertTrue(connected(a, b) && a.engine.peers.value.single { it.name == "B" }.linked)
        a.write(b, "x".repeat(3_000))
        pass(8 * SECOND)
        assertTrue(b.inbox.isEmpty())
        assertEquals(1, courier.store.messages().size)
    }

    @Test
    fun `an app that ended right after a message was stored confirms it the next time`() = world {
        val a = phone("A")
        val b = phone("B")
        val courier = phone("Courier")
        connect(a, courier)
        pass(SECOND)
        a.write(b, "hello")
        pass(SECOND)
        partAll()
        connect(a, b)
        pass(5 * SECOND)
        assertEquals(1, b.inbox.size)
        partAll()
        b.switchOff()
        b.store.forgetSeen()
        // Long enough for the first receipt to be thrown away.
        val again = phone("B", store = b.store, identity = b.identity)
        again.sleep(8 * 24 * HOUR)
        pass(10 * SECOND)
        connect(courier, again)
        pass(10 * SECOND)
        assertEquals(0, again.inbox.size)
        assertTrue(courier.store.messages().isEmpty())
    }

    @Test
    fun `typing shows only next to each other and ends when the phone leaves`() = world {
        val a = phone("A")
        val b = phone("B")
        connect(a, b)
        pass(SECOND)
        a.engine.typing(b.identity.node, true)
        pass(SECOND)
        assertEquals(a.identity.node, b.typingFrom)
        a.engine.typing(b.identity.node, false)
        pass(SECOND)
        assertNull(b.typingFrom)
        a.engine.typing(b.identity.node, true)
        pass(SECOND)
        part(a, b)
        pass(SECOND)
        assertNull(b.typingFrom)
    }

    @Test
    fun `a cancelled message is not sent`() = world {
        val a = phone("A")
        val b = phone("B")
        val id = a.write(b, "never mind")
        pass(SECOND)
        a.cancel(id)
        pass(SECOND)
        connect(a, b)
        pass(5 * SECOND)
        assertTrue(b.inbox.isEmpty())
    }

    @Test
    fun `a silent connection is given up`() = world {
        val a = phone("A")
        val b = phone("B")
        connect(a, b)
        pass(SECOND)
        b.switchOff()
        pass(5 * MINUTE)
        assertEquals(emptyList(), a.reachable)
        assertFalse(connected(a, b))
    }

    @Test
    fun `random meetings deliver everything exactly once`() {
        List(8) { it }.parallelStream().forEach { seed ->
            world {
                val random = Random(seed)
                val people = List(9) { phone("P$it", clockSkewMs = random.nextLong(-6 * HOUR, 6 * HOUR)) }
                val expected = mutableMapOf<World.Phone, MutableList<String>>()
                repeat(60) { round ->
                    val (a, b) = people.shuffled(random)
                    if (connected(a, b)) part(a, b)
                    else connect(
                        a, b,
                        chunk = listOf(20, 180, 509).random(random),
                        breakAfter = if (random.nextInt(4) == 0) random.nextInt(200, 6_000) else Int.MAX_VALUE,
                    )
                    if (round % 2 == 0) {
                        val (from, to) = people.shuffled(random)
                        val text = "$round: $from to $to"
                        if (random.nextBoolean()) from.write(to, text) else from.writeTo(to.identity.address.code, text)
                        expected.getOrPut(to) { mutableListOf() } += text
                    }
                    pass(random.nextLong(200, 90 * SECOND))
                }
                partAll()
                pass(SECOND)
                people.zipWithNext { a, b -> connect(a, b) }
                pass(5 * MINUTE)
                people.forEach { person ->
                    val received = person.inbox.map { it.text }.sorted()
                    assertEquals(expected[person].orEmpty().sorted(), received, "seed $seed, inbox of $person")
                    person.sent.keys.forEach { id ->
                        assertNotNull(person.receipts.firstOrNull { id in it.messageIds }, "seed $seed, receipt for $person")
                    }
                }
                val leftovers = people.flatMap { it.store.messages() }
                assertEquals(emptyList(), leftovers, "seed $seed: delivered messages still carried")
            }
        }
    }
}
