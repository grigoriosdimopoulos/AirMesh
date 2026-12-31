package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.ToolException
import java.net.URLDecoder

/**
 * An internet that says what a test wants it to say: [answer] gets the address as people read it, and
 * gives what is there, nothing for an error of the server, a text that begins with "!" for an error
 * with those words, or one that begins with "?" for a page that is not there.
 */
open class ScriptedWeb(private val answer: (String) -> String?) : Web {
    /** Whether there is a way to it at all. */
    var there = true

    /** Every address that was asked for, as people read it. */
    val asked = ArrayList<String>()

    override fun open() = there

    override suspend fun read(address: String, most: Int): Page {
        if (!there) throw ToolException(Deed.Outcome.OFFLINE, Web.NO_WAY)
        asked += URLDecoder.decode(address, "UTF-8")
        val text = answer(asked.last()) ?: throw ToolException(Deed.Outcome.FAILED, "nothing canned for $address")
        if (text.startsWith("!")) throw ToolException(Deed.Outcome.FAILED, text.drop(1))
        if (text.startsWith("?")) throw ToolException(Deed.Outcome.NOTHING, text.drop(1).ifEmpty { "There is no such page." })
        val kind = when {
            text.startsWith("{") -> "application/json"
            text.startsWith("<?xml") || text.startsWith("<rss") -> "application/rss+xml"
            text.startsWith("<") -> "text/html"
            else -> "text/plain"
        }
        return Page(address, kind, text.take(most))
    }
}

/** Answers with the first of [pages] whose key is in the address that was asked for. */
class CannedWeb(vararg pages: Pair<String, String>) : ScriptedWeb({ address -> pages.firstOrNull { it.first in address }?.second })
