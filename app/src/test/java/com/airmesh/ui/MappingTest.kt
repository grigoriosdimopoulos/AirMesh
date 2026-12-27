package com.airmesh.ui

import com.airmesh.bluetooth.Sighting
import com.airmesh.data.ChatSummary
import com.airmesh.mesh.Identity
import com.airmesh.mesh.MeshPeer
import com.airmesh.mesh.NodeId
import com.airmesh.ui.model.linesOf
import com.airmesh.ui.model.neighboursOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MappingTest {
    private val nikos = Identity.generate()
    private val chat = ChatSummary(
        id = 1, name = "Nikos", node = null, code = nikos.address.code.value, draft = " half a thought ", lastText = "Hello",
        lastAt = 0, lastOutgoing = false, lastState = 0, unread = 0,
    )

    private fun linesOf(vararg chats: ChatSummary) = linesOf(chats.toList(), emptyMap(), emptySet(), emptyMap())

    @Test
    fun `a draft shows until somebody writes something new`() {
        assertEquals("half a thought", linesOf(chat).single().draft)
        assertEquals("", linesOf(chat.copy(unread = 1)).single().draft)
    }

    @Test
    fun `a chat without a public key is locked`() {
        assertFalse(linesOf(chat).single().locked)
        assertTrue(linesOf(chat.copy(code = null)).single().locked)
    }

    @Test
    fun `people with the same name are told apart by their keys`() {
        assertNull("There is no need to", linesOf(chat, chat.copy(id = 2, name = "Maria")).first().tag)
        val (first, second) = linesOf(chat, chat.copy(id = 2, name = "NIKOS", code = Identity.generate().address.code.value))
        assertEquals(nikos.address.code.digits.take(4), first.tag)
        assertEquals(4, second.tag!!.length)
    }

    @Test
    fun `the radar shows who one can write to`() {
        val peer = MeshPeer(nikos.node, "Nikos", nikos.card, linked = true, via = emptyList(), heardAt = 0)
        fun shown(open: Set<String>) = neighboursOf(listOf(peer), emptyList(), emptyMap(), open).single()
        assertFalse(shown(emptySet()).open)
        assertTrue(shown(setOf(nikos.node.toString())).open)
    }

    @Test
    fun `a phone with an old version is shown, but as one that cannot be reached`() {
        val old = neighboursOf(emptyList(), listOf(Sighting(NodeId(7), "Zoe", -60, outdated = true)), emptyMap(), emptySet()).single()
        assertTrue(old.outdated)
        assertFalse(old.isReachable)
        assertFalse("Nobody tries to connect", old.connecting)
    }
}
