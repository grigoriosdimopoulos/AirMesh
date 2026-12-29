package com.airmesh.agents

import com.airmesh.mesh.NodeId
import com.airmesh.mesh.Packet
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ParcelTest {
    private val id = UUID.fromString("7d1e2a34-aaaa-4bbb-8ccc-0123456789ab")
    private val profile = Profile("Gemma 3 1B · Q4_K_M", "Μαγειρική: και 1:1 συνταγές 🙂", open = true, crew = 3)

    private fun sent(parcel: Parcel, notice: String = "Needs a newer AirMesh.") = Parcel.read(parcel.write(notice))

    @Test
    fun `every parcel arrives as it was sent`() {
        val credit = Credit(
            "Αριάδνη", "Qwen 1.5B", 12_345,
            listOf(Credit("Nikos", null, 0), Credit("Ελένη", "Llama 3B", 99, listOf(Credit("Deep", "X", 1)))),
        )
        val parcels = listOf(
            Parcel.Invite,
            Parcel.Answer(true, profile),
            Parcel.Answer(false, Profile(null, "", open = false, crew = 0)),
            Parcel.News(profile),
            Parcel.Leave,
            Parcel.Dismiss,
            Parcel.Assign(id, "Γράψε 3:2 λόγους\nσε δύο γραμμές 🙂", "Το μεγάλο: έργο", true, listOf(NodeId(0x1234), NodeId(0xABCDEF012345)), 600_000, 3),
            Parcel.Assign(id, "x", "", false, emptyList(), 0, 0),
            Parcel.Accept(id, 2),
            Parcel.Result(id, "Η απάντηση:\n1. ένα\n2. δύο", credit),
            Parcel.Decline(id, Refusal.NO_MODEL),
            Parcel.Cancel(id),
        )
        parcels.forEach { assertEquals(it, sent(it), it.toString()) }
    }

    @Test
    fun `a chat is not a parcel`() {
        assertNull(Parcel.read("Καλημέρα! 12:30 στο λιμάνι;"))
        assertNull(Parcel.read(""))
        assertNull(Parcel.read("A1I"))
    }

    @Test
    fun `an old phone shows words that make sense, and a new one ignores them`() {
        val written = Parcel.Invite.write("Χρειάζεται νεότερο AirMesh.")
        assertTrue(written.startsWith("Χρειάζεται νεότερο AirMesh."))
        assertEquals(Parcel.Invite, Parcel.read(written))
        assertEquals(Parcel.Cancel(id), Parcel.read(Parcel.Cancel(id).write("A note with the \u0001 mark in it")))
    }

    @Test
    fun `what a newer version says is not taken for something else`() {
        val mark = Parcel.MARK
        listOf("${mark}A2I", "${mark}A1Z", "${mark}A1", "${mark}A1T3:abc", "${mark}A1K36:${id}99:2", "${mark}A1N36:$id-1:x", "${mark}B").forEach {
            assertEquals(Parcel.Unknown, Parcel.read(it), it)
        }
        // What a newer version adds at the end is left alone.
        assertEquals(Parcel.Accept(id, 2), Parcel.read(Parcel.Accept(id, 2).write() + "5:later"))
        // A reason that only a newer version knows is still a refusal.
        assertEquals(Parcel.Decline(id, Refusal.FAILED), Parcel.read("${mark}A1N36:${id}2:77"))
    }

    @Test
    fun `the longest task and the longest answer fit into a message`() {
        val long = "Ελληνικά με 🙂 και 漢字. ".repeat(1_000)
        val crowd = List(8) { Credit("Ένα όνομα είκοσι τεσσάρων".take(24), "Μ".repeat(60), Long.MAX_VALUE, List(8) { Credit("Β".repeat(24), "Μ".repeat(60), 5) }) }
        val result = Parcel.Result(id, long, Credit("Αρχή", "Μοντέλο", 1, crowd))
        val assign = Parcel.Assign(id, long, long, false, List(9) { NodeId(it + 1L) }, Long.MAX_VALUE, 99)
        for (parcel in listOf(result, assign)) {
            val written = parcel.write("Χρειάζεται νεότερο AirMesh.")
            assertTrue(written.toByteArray().size <= Packet.MAX_TEXT_BYTES - 16, "${written.toByteArray().size} bytes")
            when (val read = Parcel.read(written)) {
                is Parcel.Result -> {
                    assertEquals(long.take(Parcel.MAX_TEXT), read.text, "the answer is whole")
                    // Seventy-three do not fit next to it, so those further down are left out.
                    assertEquals(result.credit.copy(helpers = crowd.map { it.copy(helpers = emptyList()) }), read.credit)
                }
                is Parcel.Assign -> {
                    assertEquals(long.take(Parcel.MAX_TEXT), read.text)
                    assertEquals(long.take(Parcel.MAX_CONTEXT), read.context)
                    assertEquals(List(4) { NodeId(it + 6L) }, read.path, "those nearest to the helper")
                    assertEquals(Parcel.MAX_DEPTH, read.hops)
                }
                else -> error("read $read")
            }
        }
    }

    @Test
    fun `what does not fit at all is shortened and not lost`() {
        val text = "漢".repeat(Parcel.MAX_TEXT)
        val written = Parcel.Result(id, text, Credit("A", null, 0, listOf(Credit("B", null, 0)))).write("x".repeat(4_000))
        assertTrue(written.toByteArray().size <= Packet.MAX_TEXT_BYTES - 16)
        val read = Parcel.read(written) as Parcel.Result
        assertEquals(text.take(3_000), read.text)
        assertEquals(Credit("A", null, 0), read.credit)
    }

    @Test
    fun `half an emoji is not sent`() {
        val text = "a".repeat(Parcel.MAX_TEXT - 1) + "🙂"
        val read = sent(Parcel.Result(id, text, Credit("A", null, 0))) as Parcel.Result
        assertEquals("a".repeat(Parcel.MAX_TEXT - 1), read.text)
    }
}
