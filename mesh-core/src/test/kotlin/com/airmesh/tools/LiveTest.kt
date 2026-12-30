package com.airmesh.tools

import com.airmesh.agents.ToolException
import kotlinx.coroutines.runBlocking
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import java.util.Locale
import kotlin.test.assertTrue

/**
 * The tools against the internet as it is today: what the services really answer, read with what the
 * app reads them with. Every test before this one reads answers that were written down once.
 *
 * Only runs when it is asked for, with `-Pairmesh.live`: no answer is ever the same, and a service that
 * is down for a moment says nothing about the app. What was asked and what came back is printed, so
 * that whoever looks can tell a service that changed from one that was away.
 */
class LiveTest {
    /** Says what is asked of the internet, and what kind of thing came back. */
    private class Heard(private val web: Web) : Web by web {
        override suspend fun read(address: String, most: Int): Page {
            println("    → $address")
            return try {
                web.read(address, most).also { println("    ← ${it.kind.ifEmpty { "of no kind" }}, ${it.text.length} letters") }
            } catch (e: ToolException) {
                println("    ← ${e.outcome}: ${e.message}")
                throw e
            }
        }
    }

    // As a phone in Greece asks, and under the name that the app gives.
    private val hands = Hands.all(Heard(HttpWeb("AirMesh/3.2 (Android)", { "el,en;q=0.7" })), { Locale.forLanguageTag("el-GR") }, { ZoneId.of("Europe/Athens") })
        .associateBy { it.name }

    @Before
    fun asked() {
        Assume.assumeTrue("the internet is only asked when somebody wants it to be", System.getProperty("airmesh.live") != null)
    }

    private fun found(tool: String, input: String): String {
        println("═══ $tool: $input")
        val text = try {
            runBlocking { hands.getValue(tool).use(input) }
        } catch (e: ToolException) {
            throw AssertionError("$tool could not do \"$input\": ${e.outcome}, ${e.message}", e)
        }
        text.lines().forEach { println("    │$it") }
        return text
    }

    @Test
    fun `the weather of a place`() {
        val english = found("weather", "Athens")
        listOf("The weather in Athens", "Now", "°C", "Today", "Tomorrow").forEach { assertTrue(it in english, "\"$it\" is not in: $english") }
        val greek = found("weather", "Θεσσαλονίκη")
        listOf("Ο καιρός, Θεσσαλονίκη", "Τώρα", "°C", "Σήμερα", "Αύριο").forEach { assertTrue(it in greek, "\"$it\" is not in: $greek") }
        // A village that shares its name with others, as a model names it: alone, with where it is, and in a sentence.
        val village = found("weather", "Ελάτη")
        assertTrue("Ο καιρός, Ελάτη" in village && "Σήμερα" in village, village)
        // What is noted of it, for those who look at what the agent did, says which of them it was.
        val noted = hands.getValue("weather").noted("Ελάτη", village)
        println("    noted: $noted")
        assertTrue(noted.startsWith("Ελάτη (") && noted.endsWith(")"), noted)
        // Where it lies is said in another case than the service calls it in: Τρικάλων for Τρίκαλα, Ιωαννίνων for Ιωάννινα.
        val there = found("weather", "Ελάτη Τρικάλων")
        assertTrue(there.lines().first().let { "Ελάτη" in it && "Τρίκαλ" in it }, there)
        assertTrue("Άλλα μέρη" !in there, "Whoever has said which one is meant is not told about the others: $there")
        val other = found("weather", "Ελάτη Ιωαννίνων")
        assertTrue(other.lines().first().let { "Ελάτη" in it && "Ιωάνν" in it }, other)
        assertTrue("Άλλα μέρη" !in other, other)
        val asked = found("weather", "καιρός σήμερα στην Ελάτη")
        assertTrue("Ο καιρός, Ελάτη" in asked, asked)
    }

    @Test
    fun `the news of today, and the news about something`() {
        val today = found("news", "today")
        assertTrue(today.lines().size >= 3 && today.startsWith("1. "), today)
        // Each with who wrote it and when.
        assertTrue(today.lines().all { Regex("""^\d+\. .+ \(.+\)$""").matches(it) }, today)
        val about = found("news", "οικονομία")
        assertTrue(about.startsWith("1. "), about)
    }

    @Test
    fun `a search finds pages`() {
        val english = found("search", "capital of France")
        assertTrue("Paris" in english, english)
        assertTrue(Regex("""\(https://[^)\s]+\)""").containsMatchIn(english), "no page to read on is in: $english")
        val greek = found("search", "πρωτεύουσα της Γαλλίας")
        assertTrue("Παρίσι" in greek, greek)
    }

    @Test
    fun `the encyclopedia in two languages`() {
        val greek = found("wikipedia", "Ιωάννης Καποδίστριας")
        assertTrue("Καποδίστριας" in greek && "1776" in greek, greek)
        val english = found("wikipedia", "Photosynthesis")
        assertTrue("Photosynthesis" in english && "light" in english, english)
    }

    @Test
    fun `a page as its words`() {
        // From its first sentence on: neither the languages it is written in nor what its marks keep.
        val page = found("page", "https://en.wikipedia.org/wiki/Olive_oil")
        assertTrue(page.startsWith("Olive oil") && "olives" in page.take(700), page.take(700))
        listOf("<", "{\"", "View history", "Deutsch").forEach { assertTrue(it !in page, "\"$it\" is in: $page") }
        val greek = found("page", "el.wikipedia.org/wiki/Ελαιόλαδο")
        assertTrue("ελαι" in greek.take(700).lowercase() && "<" !in greek, greek.take(700))
        val small = found("page", "https://example.com/")
        assertTrue("Example Domain" in small, small)
    }

    /**
     * No two newspapers are made alike, and some turn away whoever is no person. What comes of their
     * first pages is printed for whoever wants to judge it, and has to be words where anything came.
     */
    @Test
    fun `the first pages of newspapers, and a page of a handbook`() {
        val poor = ArrayList<String>()
        var read = 0
        listOf(
            "https://www.bbc.com/news", "https://www.kathimerini.gr/", "https://www.ertnews.gr/", "https://www.in.gr/", "https://www.naftemporiki.gr/",
            // And a page of a handbook, which is one long text under a few menus.
            "https://developer.mozilla.org/en-US/docs/Web/HTTP/Overview",
        ).forEach { address ->
            val text = try {
                found("page", address)
            } catch (e: AssertionError) {
                return@forEach println("    ! ${e.message}")
            }
            read++
            if (text.length < 200 || "<" in text.take(400) || "{\"" in text) poor += "$address: ${text.take(300)}"
        }
        assertTrue(read > 0, "none of them could be read")
        assertTrue(poor.isEmpty(), poor.joinToString("\n"))
    }
}
