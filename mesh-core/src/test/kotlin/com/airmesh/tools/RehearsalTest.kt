package com.airmesh.tools

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a phone is asked to repeat has to be right where the tests run, and the same every time. */
class RehearsalTest {
    @Test
    fun `everything in the rehearsal works here, and comes out the same twice`() {
        val text = Rehearsal.text()
        assertFalse(Rehearsal.BROKEN in text, text.lines().filter { Rehearsal.BROKEN in it }.joinToString("\n"))
        assertTrue(text.lines().count { it.startsWith("== ") } > 80, text.take(400))
        assertEquals(text, Rehearsal.text())
        // What the tests of the tools say one by one is in it: a sum, the weather in Greek, a page from where it gets to the point.
        assertTrue("== calculator: 17 ΕΠΊ 23\n17 * 23 = 391\n" in text, text.take(400))
        assertTrue("== weather: Ο καιρός στην Ελάτη αύριο\nΟ καιρός, Ελάτη" in text)
        assertTrue("== page: https://en.wikipedia.org/wiki/Olive_oil\nOlive oil - Wikipedia\nOlive oil\nOlive oil is a vegetable oil" in text)
        assertTrue("== page: example.org/odd\nBefore." in text)
    }

    /**
     * Android refuses to read a pattern with the sign that makes Java look at all alphabets, and that
     * ends whatever was about to use it. The rehearsal on a phone finds that out, and this does sooner.
     */
    @Test
    fun `no pattern is written in a way that only Java reads`() {
        val sources = listOf("src/main/kotlin", "../app/src/main/java", "../llm/src/main/kotlin").map { File(it) }.filter { it.isDirectory }
        assertTrue(sources.isNotEmpty())
        val onlyJava = Regex("""\(\?[a-zA-Z]*U[a-zA-Z-]*[:)]""")
        val found = sources.flatMap { it.walkTopDown().filter { file -> file.extension == "kt" }.toList() }
            .flatMap { file -> file.readLines().mapIndexedNotNull { index, line -> if (onlyJava.containsMatchIn(line)) "${file.path}:${index + 1}: ${line.trim()}" else null } }
        assertEquals(emptyList(), found)
    }
}
