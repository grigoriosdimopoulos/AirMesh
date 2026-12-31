package com.airmesh.tools

import com.airmesh.agents.Aside
import com.airmesh.agents.ToolException
import kotlinx.coroutines.runBlocking
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.test.assertEquals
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
            // A dictionary that is asked ten things in one second by a computer among thousands of the same kind answers
            // the third with "too often". No phone asks like that: one thing, and then somebody reads.
            if ("wiktionary.org" in address) Thread.sleep(PAUSE)
            println("    → $address")
            for (attempt in 1..TRIES) {
                try {
                    return web.read(address, most).also { println("    ← ${it.kind.ifEmpty { "of no kind" }}, ${it.text.length} letters") }
                } catch (e: ToolException) {
                    println("    ← ${e.outcome}: ${e.message}")
                    if (attempt == TRIES || "too often" !in e.message.orEmpty()) throw e
                    println("    … waiting, and asking again")
                    Thread.sleep(WAIT)
                }
            }
            error("not reached")
        }

        private companion object {
            const val PAUSE = 3_000L
            const val WAIT = 45_000L
            const val TRIES = 4
        }
    }

    // As a phone in Greece asks, and under the name that the app gives.
    private val hands = Hands.all(Heard(HttpWeb("AirMesh/3.4 (Android)", { "el,en;q=0.7" })), { Locale.forLanguageTag("el-GR") }, { ZoneId.of("Europe/Athens") })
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

    /** What a tool for one kind of question says to a task, as its owner would ask it. */
    private fun told(tool: String, task: String, with: com.airmesh.agents.Tool = hands.getValue(tool)): String {
        println("═══ $tool: $task")
        assertTrue(with.suits(task), "$tool is not for: $task")
        val text = try {
            Aside.bare(runBlocking { with.use(with.asked("", task)) })
        } catch (e: ToolException) {
            throw AssertionError("$tool could not do \"$task\": ${e.outcome}, ${e.message}", e)
        }
        text.lines().forEach { println("    │$it") }
        return text
    }

    @Test
    fun `what money is worth, in coins of states and of the internet`() {
        val euros = told("currency", "Πόσα ευρώ είναι 100 δολάρια;")
        assertTrue(euros.startsWith("100 δολάρια ΗΠΑ = ") && "Ευρωπαϊκής Κεντρικής Τράπεζας" in euros, euros)
        assertTrue(told("currency", "How much is 250 pounds in euros?").startsWith("250 British pounds = "))
        val coin = told("crypto", "Πόσο έχει το Bitcoin;")
        assertTrue(coin.startsWith("Bitcoin (BTC): ") && "€" in coin && "24ωρο" in coin, coin)
        assertTrue(told("crypto", "How much is 0.5 ETH?").startsWith("Ethereum (ETH): 0.5 ETH = €"))
    }

    @Test
    fun `the air over a town, and the sea in front of one`() {
        val air = told("air", "Πώς είναι η ποιότητα του αέρα στην Αθήνα;")
        assertTrue(air.startsWith("Ποιότητα αέρα, Αθήνα, τώρα (") && "PM2,5" in air && "Δείκτης UV" in air, air)
        val sea = told("sea", "Πώς είναι η θάλασσα στη Ραφήνα;")
        assertTrue("κύμα" in sea && "μποφόρ" in sea && "Αύριο" in sea, sea)
        // Far from any sea there are no waves to tell of, and the wind is told.
        val plain = told("sea", "Πόσα μποφόρ έχει στη Λάρισα;")
        assertTrue("μποφόρ" in plain && "κύμα" !in plain, plain)
    }

    @Test
    fun `where the earth shook`() {
        val greece = told("quakes", "Έγινε σεισμός πριν από λίγο;")
        assertTrue("Ρίχτερ" in greece || "σεισμ" in greece, greece)
        // A corner of the world where days pass without one: what the service says to that is an answer as well.
        told("quakes", "Σεισμός στην Κύπρο σήμερα")
        told("quakes", "Was there an earthquake in Iceland today?")
        val world = told("quakes", "Ποιος ήταν ο μεγαλύτερος σεισμός στον κόσμο αυτή την εβδομάδα;")
        assertTrue("Ρίχτερ" in world, world)
    }

    @Test
    fun `where a place lies, and how far it is by road`() {
        val place = told("place", "Πού είναι το Λιτόχωρο;")
        assertTrue(place.startsWith("Λιτόχωρο (") && "Συντεταγμένες" in place, place)
        val way = told("route", "Πόσο απέχει η Πάτρα από την Αθήνα;")
        assertTrue(way.startsWith("Αθήνα → Πάτρα με αυτοκίνητο: ") && "χλμ." in way, way)
        assertTrue(told("route", "Αθήνα Πάτρα με τα πόδια πόση ώρα;").startsWith("Αθήνα → Πάτρα με τα πόδια: "))
        // Beyond an ocean no road leads, and the service puts the far end on a shore on this side of it.
        val ocean = told("route", "Πόσο απέχει η Αθήνα από τη Νέα Υόρκη;")
        assertTrue("δεν βρήκα δρόμο" in ocean && "Σε ευθεία γραμμή" in ocean, ocean)
    }

    /** What a service answers to [address], as it comes: the first [lines] of it are printed for whoever has to read such an answer line by line. */
    private fun shown(address: String, lines: Int, text: (String) -> String = { it }) {
        println("┄┄┄ $address")
        try {
            text(runBlocking { HttpWeb("AirMesh/3.4 (Android)", { "el,en;q=0.7" }).read(address, 400_000) }.text).lines().take(lines).forEach { println("    ┆${it.take(400)}") }
        } catch (e: ToolException) {
            println("    ┆ ${e.outcome}: ${e.message}")
        }
    }

    private val pages = "action=query&prop=extracts&explaintext=1&redirects=1&format=json&formatversion=2"

    /** A page as it is sent, with its marks: cut into lines that a log keeps whole. */
    private fun laidOut(address: String, most: Int = 24_000) {
        println("┄┄┄ $address")
        try {
            page(runBlocking { HttpWeb("AirMesh/3.4 (Android)", { "el,en;q=0.7" }).read(address, 400_000) }.text).take(most).replace("\n", "⏎").chunked(300).forEach { println("    ┆$it") }
        } catch (e: ToolException) {
            println("    ┆ ${e.outcome}: ${e.message}")
        }
    }

    private fun page(answer: String): String = Json.read(answer).of("query").of("pages").items().firstOrNull().let { "${it.of("title").word()}\n${it.of("extract").word().orEmpty()}" }

    @Test
    fun `what a word means, in the two dictionaries`() {
        val greek = told("dictionary", "Τι σημαίνει η λέξη ευδαιμονία;")
        assertTrue(greek.startsWith("ευδαιμονία (") && greek.endsWith("Από το Βικιλεξικό.") && "\n1. " in greek, greek)
        // An English word, explained in Greek by the Greek one.
        val foreign = told("dictionary", "Τι σημαίνει serendipity;")
        assertTrue(foreign.startsWith("serendipity (") && foreign.endsWith("Από το Βικιλεξικό."), foreign)
        val english = told("dictionary", "What does serendipity mean?")
        assertTrue(english.startsWith("serendipity (noun):\n1. ") && english.endsWith("From Wiktionary.") && "<" !in english, english)
        // A Greek word that is asked about in English.
        assertTrue(told("dictionary", "What does φιλότιμο mean?").startsWith("φιλότιμο ("))
        // Words of everyday, whose pages are long and laid out in more ways than one: verbs, adjectives, an adverb, forms of
        // a word, a name, letters that stand for words. Each page that nothing was made of is printed as the dictionary
        // sends it, and so are two that are kept as samples: whoever teaches this to read a page has to see the page.
        val address = "https://el.wiktionary.org/w/api.php?action=query&prop=extracts&redirects=1&format=json&formatversion=2&titles="
        val shown = setOf("γρήγορα", "παιδιά")
        val answers = LinkedHashMap<String, String>()
        val unread = listOf("τρέχω", "όμορφος", "καλός", "κεφάλι", "θάλασσα", "γρήγορα", "παιδιά", "τρέχει", "σπίτια", "Αθήνα", "SMS").filter { word ->
            val said = try {
                told("dictionary", "Τι σημαίνει η λέξη $word;")
            } catch (e: AssertionError) {
                println("    ✗ ${e.message}")
                ""
            }
            answers[word] = said
            val read = said.lines().size >= 3 && "==" !in said && "<" !in said && "Κατηγορία" !in said
            if (!read || word in shown) {
                Thread.sleep(3_000)
                laidOut(address + Web.asked(word), most = 7_000)
            }
            !read
        }
        assertEquals(emptyList(), unread, "Pages of the Greek dictionary that nothing was made of")
        // What a page lists besides what the word means is none of its meanings: its diminutives, how it is said
        // elsewhere, other ways to write it.
        listOf("υποκοριστικά", "διαλεκτικοί τύποι", "άλλες γραφές", "άλλες μορφές", "συνώνυμα", "αντώνυμα", "εκφράσεις", "συγγενικά", "σύνθετα").forEach { kind ->
            answers.forEach { (word, said) -> assertTrue("($kind)" !in said, "A list of the page of $word was taken for its meanings: $kind\n$said") }
        }
        assertTrue("που ευχαριστεί" in answers.getValue("όμορφος"), answers.getValue("όμορφος"))
        // A form of a word that has no page of its own is answered with the word that it is a form of, and that is said.
        listOf("τρέχει" to "τρέχω", "σπίτια" to "σπίτι").forEach { (form, listed) ->
            answers.getValue(form).let { assertTrue(it.startsWith("$form (") || it.startsWith("Το «$form» δεν έχει δικό του λήμμα. Το πιο κοντινό είναι το «$listed»:\n$listed ("), it) }
        }
        // The examples of that verb, which a page that is read as plain text lists like its meanings.
        val runs = told("dictionary", "Τι σημαίνει η λέξη τρέχω;")
        listOf("τρέξε να πάρεις", "οι εξελίξεις τρέχουν", "τρέχει η μύτη").forEach { assertTrue(it !in runs, "An example was taken for a meaning: $it\n$runs") }
        // Written without its accent, as many type: the dictionary is asked to look for it.
        val bare = told("dictionary", "τι σημαινει ευδαιμονια")
        assertTrue(bare.startsWith("ευδαιμονία ("), bare)
    }

    @Test
    fun `what happened on this day, from the two encyclopedias`() {
        shown("https://el.wikipedia.org/w/api.php?$pages&titles=" + Web.asked("25_Μαρτίου"), 45, ::page)
        val greek = told("onthisday", "Τι έγινε σαν σήμερα;")
        val events = greek.lines().filter { it.startsWith("- ") }
        assertTrue(greek.startsWith("Σαν σήμερα, ") && events.size >= 3, greek)
        // From the Greek page, and not from the English one in its place.
        assertTrue(events.all { isGreek(it) }, greek)
        assertTrue(told("onthisday", "Ποιος γεννήθηκε σαν σήμερα;").startsWith("Γεννήθηκαν σαν σήμερα, "))
        assertTrue(told("onthisday", "Ποιος πέθανε σαν σήμερα;").startsWith("Πέθαναν σαν σήμερα, "))
        val march = told("onthisday", "Τι έγινε σαν τις 25 Μαρτίου;")
        assertTrue(march.startsWith("25 Μαρτίου στην ιστορία:") && march.lines().count { it.startsWith("- ") } >= 3, march)
        told("onthisday", "Τι έγινε σαν σήμερα το 1989;")
        val english = told("onthisday", "What happened on this day in history?")
        assertTrue(english.startsWith("On this day, ") && english.lines().count { it.startsWith("- ") } >= 3 && english.endsWith("From Wikipedia."), english)
    }

    /** The two that are told where the phone is: here it stands on a square in the middle of Athens, where nobody lives. */
    @Test
    fun `what is near a spot, and the weather over it`() {
        val web = Heard(HttpWeb("AirMesh/3.4 (Android)", { "el,en;q=0.7" }))
        val square = object : Whereabouts {
            override suspend fun spot() = Spot(37.9755, 23.7348, Instant.now(), within = 12.0)
        }
        val near = told("around", "Ποια φαρμακεία είναι κοντά μου;", Around(web, square))
        assertTrue("μ." in near || "χλμ." in near, near)
        told("around", "Where is the nearest cash machine?", Around(web, square))
        val outside = told("outside", "Τι να φορέσω σήμερα;", Outside(web, square, { true }, Instant::now, { ZoneId.of("Europe/Athens") }))
        assertTrue("°C" in outside, outside)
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
