package com.airmesh.mesh

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BeaconTest {
    private val node = NodeId(0x0123456789AB)
    private val names = listOf("A", "Νίκος", "Nikos1", "Οδυσσέας Λαερτιάδης", "Αλεξάνδρα-Κωνσταντίνα", "🦅🦅🦅🦅🦅🦅🦅🦅", "x".repeat(24))

    @Test
    fun `every allowed name fits, Android refuses to advertise otherwise`() {
        assertEquals(31, Beacon.advertisementSize())
        names.forEach { assertTrue(Beacon.scanResponseSize(it) <= Beacon.MAX_PACKET, it) }
    }

    @Test
    fun `node and name survive the trip through the air`() {
        names.forEach { name ->
            val record = field(0x01, byteArrayOf(6)) + field(0x07, ByteArray(16)) +
                manufacturer(Beacon.nodeData(node)) + manufacturer(Beacon.nameData(name)) + ByteArray(9)
            val sighting = Beacon.parse(record)!!
            assertEquals(node, sighting.node)
            assertTrue(name.startsWith(sighting.name!!), "$name became ${sighting.name}")
        }
    }

    @Test
    fun `padding between advertisement and scan response is skipped`() {
        val record = manufacturer(Beacon.nodeData(node)) + ByteArray(12) + manufacturer(Beacon.nameData("Ερμής"))
        assertEquals(Beacon.Sighting(node, "Ερμής"), Beacon.parse(record))
    }

    @Test
    fun `a six byte name is never mistaken for a node id`() {
        assertNull(Beacon.parse(manufacturer(Beacon.nameData("Nikos1"))))
        val swapped = manufacturer(Beacon.nameData("Nikos1")) + manufacturer(Beacon.nodeData(node))
        assertEquals(Beacon.Sighting(node, "Nikos1"), Beacon.parse(swapped))
    }

    @Test
    fun `foreign and damaged records are ignored`() {
        assertNull(Beacon.parse(ByteArray(0)))
        assertNull(Beacon.parse(field(0xFF, byteArrayOf(0x4C, 0x00, 1, 2, 3, 4, 5, 6))))
        repeat(2_000) { Beacon.parse(Random(it).nextBytes(it % 63)) }
    }

    @Test
    fun `node ids convert both ways`() {
        assertEquals(node, NodeId.fromBytes(node.toBytes()))
        assertEquals(node, NodeId.parse(node.toString()))
        assertEquals(12, NodeId(5).toString().length)
        assertNull(NodeId.parse("xyz"))
        assertNull(NodeId.parse(null))
    }

    @Test
    fun `names are cleaned and compared the way people type them`() {
        assertEquals("Νίκος Π.", UserName.clean("  Νίκος \n\t Π.\u0000 "))
        assertNull(UserName.clean(" \n "))
        assertEquals(24, UserName.clean("a".repeat(80))!!.length)
        assertTrue(UserName.same("Νίκος", "ΝΙΚΟΣ"))
        assertTrue(UserName.same("νικοσ", " Νίκος "))
        assertTrue(UserName.same("José", "jose"))
        assertNotEquals(UserName.key("Νίκος"), UserName.key("Νίκη"))
    }

    private fun manufacturer(data: ByteArray) = field(0xFF, byteArrayOf(0xFF.toByte(), 0xFF.toByte()) + data)

    private fun field(type: Int, data: ByteArray) = byteArrayOf((data.size + 1).toByte(), type.toByte()) + data
}
