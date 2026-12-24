package com.airmesh.ui

import com.airmesh.data.ChatSummary
import com.airmesh.ui.model.toLine
import org.junit.Assert.assertEquals
import org.junit.Test

class MappingTest {
    private val chat = ChatSummary(
        id = 1, name = "Nikos", node = null, draft = " half a thought ", lastText = "Hello",
        lastAt = 0, lastOutgoing = false, lastState = 0, unread = 0,
    )

    @Test
    fun `a draft shows until somebody writes something new`() {
        fun draftOf(chat: ChatSummary) = chat.toLine(emptyMap(), emptySet(), emptyMap()).draft
        assertEquals("half a thought", draftOf(chat))
        assertEquals("", draftOf(chat.copy(unread = 1)))
    }
}
