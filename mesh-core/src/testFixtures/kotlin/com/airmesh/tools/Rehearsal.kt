package com.airmesh.tools

import com.airmesh.agents.Briefs
import com.airmesh.agents.Call
import com.airmesh.agents.Calls
import com.airmesh.agents.Errand
import com.airmesh.agents.Places
import com.airmesh.agents.Thought
import com.airmesh.agents.Tool
import com.airmesh.agents.ToolException
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * Everything the tools of an agent do with what they are given, on what services once answered,
 * written down as one text.
 *
 * Android reads patterns, dates and addresses with other programs than the machines that the tests
 * run on: a pattern that is fine there ended the app on every phone once. So what the tests say is
 * true of a phone only as far as a phone writes the same text here. The workflow lets Android write
 * it, from the oldest version that the app is for to the newest, and compares.
 */
object Rehearsal {
    private val athens = ZoneId.of("Europe/Athens")
    private val greek = Locale.forLanguageTag("el-GR")

    /** The day that the answers are of. */
    private val morning = Instant.parse("2026-12-29T07:15:00Z")

    /** Marks a line of what did not work at all, which is never the same in two places. */
    const val BROKEN = "!!"

    @JvmStatic
    fun main(args: Array<String>) {
        // Not in whatever letters the place it runs in happens to write with.
        System.out.write(text().toByteArray(Charsets.UTF_8))
        System.out.flush()
    }

    fun text(): String = buildString {
        fun note(what: String, result: () -> String) {
            val came = try {
                result()
            } catch (e: ToolException) {
                "(${e.outcome}) ${e.message}"
            } catch (e: Throwable) {
                // Also what ends a program: on a phone that is what there is to find out.
                "$BROKEN ${e.javaClass.name}: ${e.message}" + generateSequence(e.cause) { it.cause }.joinToString("") { " <- ${it.javaClass.name}: ${it.message}" }
            }
            append("== ").append(what).append('\n').append(came).append("\n\n")
        }
        fun used(tool: Tool, vararg inputs: String) = inputs.forEach { input -> note("${tool.name}: $input") { runBlocking { tool.use(input) } } }

        val calculator = Calculator()
        used(
            calculator, "23 * 17", "17 times 23", "17 ΕΠΊ 23", "δεκαεπτά", "τετραγωνική ρίζα του 144", "15% of 80", "το 15% του 80", "2 στο τετράγωνο συν 3 στον κύβο",
            "1.234,56 + 2,5", "2,450 / 7", "(2 + 3) × 4", "3e6 / 2", "100 διά 8", "12 επι 12 μείον 4", "5!", "2 ^ 100", "10 / 3", "sqrt(2) * pi", "how much is 7 plus 8?", "1 / 0",
            // With what a model thinks comes of it, in signs and in words.
            "17 * 23 = 456", "17 times 23 is 456", "17 ΕΠΊ 23 ΚΆΝΕΙ 456", "το 15% του 80 είναι 14", "10 / 4 ≈ 2.4", "x = 17 * 23", "this is 2 + 2",
        )
        listOf("17 * 23 = 456", "17 ΕΠΊ 23 ΚΆΝΕΙ 456", "Πόσο κάνει 349 επί 12;", "το 15% του 80 ΕΊΝΑΙ 14", "how much is the fish")
            .forEach { wrote -> note("calculator asked: $wrote") { calculator.asked(wrote) } }
        note("calculator noted") { calculator.noted("17 * 23", runBlocking { calculator.use("17 * 23") }) }
        listOf("How much is 17 times 23?", "Πόσο κάνει 17 επί 23;", "Το 15% του λογαριασμού", "Plan a day in Athens", "Anna's plan, part 1", "٣ + ٤", "Τι καιρό έχει;")
            .forEach { task -> note("calculator suits: $task") { calculator.suits(task).toString() } }

        val weather = Weather(CannedWeb("geocoding" to Answers.elati, "forecast" to Answers.forecast))
        used(weather, "Ελάτη", "Elati", "the weather in Elati today", "Ο καιρός στην Ελάτη αύριο", "ΚΑΙΡΌΣ ΕΛΆΤΗ", "weather")
        // A service that knows the names of places and nothing else, as the real one: where a place lies is said behind its name.
        val named = Weather(CannedWeb("name=Ελάτη&" to Answers.elati, "name=Athens&" to Answers.athens, "geocoding" to "{}", "forecast" to Answers.forecast))
        used(named, "Ελάτη Ζακύνθου", "τον καιρό στην Ελάτη Κοζάνης σήμερα", "Athens", "Athens Georgia", "ΑΘΉΝΑ", "Athens, OHIO")
        listOf("Ελάτη", "Ελάτη Ζακύνθου", "Athens", "the weather in Athens, Ohio").forEach { place ->
            note("weather noted: $place") { named.noted(place, runBlocking { named.use(place) }) }
        }

        val news = News(CannedWeb("news.google.com" to Answers.news), { greek }, { athens }, { morning })
        used(news, "today", "Τα νέα σήμερα", "οι ειδήσεις για την οικονομία", "today's headlines about France")
        note("news, asked where") {
            val web = CannedWeb("news.google.com" to Answers.news)
            runBlocking { News(web, { Locale.US }, { athens }, { morning }).use("ειδήσεις για τις εκλογές στη Γαλλία") }
            web.asked.joinToString("\n")
        }

        used(Search(CannedWeb("duckduckgo" to Answers.duck)), "last ferry from Piraeus to Naxos", "πλοία για Νάξο")
        used(Search(CannedWeb("duckduckgo" to "<html><body>anomaly</body></html>", "bing.com" to Answers.bing, "wikipedia" to Answers.naxos)), "ferries")
        used(Search(CannedWeb("duckduckgo" to "!no", "bing.com" to "<rss></rss>", "wikipedia" to Answers.naxos)), "Νάξος")
        used(Search(CannedWeb("duckduckgo" to "<html></html>", "bing.com" to "<rss></rss>", "wikipedia" to """{"query":{"search":[]}}""")), "xyzzy")

        used(Encyclopedia(CannedWeb("el.wikipedia" to Answers.kapodistrias)), "Καποδίστριας", "«Ιωάννης Καποδίστριας»")
        used(Encyclopedia(CannedWeb("wikipedia" to """{"batchcomplete":true}""")), "xyzzy")

        val pages = CannedWeb(
            "example.gr/news" to Answers.page, "wikipedia.org" to Answers.article, "example.org/report" to Answers.report, "example.org/marks" to Answers.marks,
            "example.org/feed" to Answers.news, "example.org/long" to long(), "example.org/odd" to odd(), "example.org" to Answers.front,
        )
        used(
            Reader(pages), "www.example.gr/news/1", "https://en.wikipedia.org/wiki/Olive_oil", "example.org/report", "example.org/marks", "example.org/feed",
            "<https://example.org/>.", "example.org/long", "example.org/odd", "the news of today",
        )
        note("pages, asked where") { pages.asked.joinToString("\n") }

        // A first page as newspapers send them, as it arrives: in pieces, and with more programs than words.
        note("a page without what it runs") {
            val sieve = Sieve()
            val bytes = heavy().toByteArray()
            for (from in bytes.indices step 4_099) sieve.take(bytes.copyOfRange(from, minOf(bytes.size, from + 4_099)))
            val said = String(sieve.kept())
            "${bytes.size} -> ${sieve.size}\n" + runBlocking { Reader(CannedWeb("example.org" to said)).use("example.org/heavy") }
        }

        val tools = Hands.all(pages, { greek }, { athens })
        note("the tools") { tools.joinToString("\n") { "${it.name}: ${it.about} ${it.shown} online=${it.online} leads=${it.leads} fetches=${it.fetches}" } }
        listOf(
            "weather: Athens", "1. weather: Ελάτη\n2. Calculator: 17 * 23\n- search: \"last ferry\"", "**page**: `https://example.org/a`", "none", "weather：Αθήνα",
            "I need the weather.\nweather: none\nnews: today\nwikipedia: [Ioannis Kapodistrias]\nsearch: x\npage: y",
        ).forEach { wrote -> note("calls in: ${wrote.replace("\n", " / ")}") { Calls.read(wrote, tools.map { it.name }).joinToString("\n") } }
        listOf("https://www.Example.org/a?b", "example.gr/νέα", "http://localhost/x", "not an address", "ΠΑΡΆΔΕΙΓΜΑ.gr")
            .forEach { address -> note("where is: $address") { Places.host(address).toString() } }
        note("named and found") {
            listOf(
                Places.named("https://www.example.org/news", "What does Example.org say today?"),
                Places.named("https://other.example/news", "What does example.org say today?"),
                Places.found("https://naxos.example/how", "2. How to get to Naxos (https://naxos.example/how)"),
                Places.found("naxos.example/how/", "see HTTPS://WWW.naxos.example/how."),
                Places.found("https://naxos.example/how?send=everything", "see https://naxos.example/how"),
            ).joinToString(" ")
        }

        listOf("What is the weather in Elati today, and how much is 17 times 23?", "Τι καιρό έχει σήμερα στην Ελάτη;").forEach { task ->
            val errand = Briefs.alone(task, "", tools, "Tuesday, 29 December 2026, 09:15")
            note("asked which tools: $task") { shown(errand.asking()) }
            note("answering: $task") {
                val found = listOf(
                    Errand.Found(Call("weather", "Ελάτη"), runBlocking { weather.use("Ελάτη") }, true),
                    Errand.Found(Call("calculator", "17 * 23"), "391", true),
                )
                shown(errand.answering(listOf(Errand.Done("weather: Ελάτη\ncalculator: 17 * 23", found))))
            }
            note("answering without: $task") {
                shown(errand.answering(listOf(Errand.Done("weather: Ελάτη", listOf(Errand.Found(Call("weather", "Ελάτη"), "It took too long.", false))))))
            }
        }
        listOf(
            "Okay, here is the answer:\n\nIt snows in Elati.\n\nWould you like to know more?", "Βεβαίως! Ορίστε η απάντηση:\n\nΧιονίζει στην Ελάτη.\n\nΘέλετε να μάθετε περισσότερα;",
            "ΕΝΤΆΞΕΙ.\nΧιονίζει.", "It snows.",
        ).forEach { answer -> note("tidied: ${answer.replace("\n", " / ")}") { Briefs.tidy(answer) } }
        listOf("1. Find the weather\n2) Compute the sum\n- Write it up", "1. Helper 1: the weather\n2. Βοηθός 2: το άθροισμα\n3. ΜΈΡΟΣ 3 - η σύνοψη")
            .forEach { plan -> note("parts of: ${plan.replace("\n", " / ")}") { Briefs.parts(plan, 3).joinToString("\n") } }
        listOf("Τι καιρό έχει σήμερα;", "What is the weather today?", "Τί ἐστιν ἀλήθεια;", "17 * 23").forEach { text -> note("language of: $text") { Briefs.language(text).toString() } }
    }

    private fun shown(thought: Thought): String = buildString {
        append(thought.asked).append(", apart=").append(thought.apart).append(", choice=").append(thought.choice).append(", options=").append(thought.options).append('\n')
        append("[rules] ").append(thought.rules).append('\n')
        thought.examples.forEach { append("[shown] ").append(it.question).append(" -> ").append(it.answer).append('\n') }
        thought.question.forEach { append("[asked] ").append(it.text).append('\n') }
        thought.rounds.forEach { round -> append("[wrote] ").append(round.wrote).append('\n').append("[heard] ").append(round.heard.joinToString("") { it.text }).append('\n') }
    }.trimEnd()

    /** A page that is as long as a page gets read, with more in its marks than in its words. */
    private fun long(): String = "<html><head><title>Long</title></head><body>" +
        (1..1_500).joinToString("") { "<div class=\"row\" data-row='{\"wt\":\"> $it <br />\",\"more\":\"${"x".repeat(200)}\"}'><p>Paragraph $it of a very long page says nothing new.</p></div>" } +
        "</body></html>"

    /** A first page with 800,000 letters of what browsers run before its first word. */
    private fun heavy(): String = "<html><head><title>Η Εφημερίδα</title><STYLE>" + "p > b { margin: 0 } ".repeat(15_000) + "</style ><script async>" +
        "var a = '<p>όχι αυτό</p>'; ".repeat(18_000) + "</SCRIPT><!-- " + "σχόλιο <script> ".repeat(4_000) + "--></head><body><h1>Χιόνια στα ορεινά</h1>" +
        "<script type=\"application/json\">{\"a\":\"<p>ούτε αυτό</p>\"}</script><p>Χιονίζει από το πρωί στα ορεινά της Θεσσαλίας, και οι δρόμοι προς τα χωριά " +
        "είναι ανοιχτοί μόνο για όσους έχουν αλυσίδες.</p><style>p { color: red }</style><p>Ο καιρός καλυτερεύει από την Πέμπτη.</p></body></html>"

    /** Something that is no page, however it calls itself: signs that open marks and never close them. */
    private fun odd(): String = "<html><body><p>Before.</p> I <heart you, and 2 <3 too: " + "it's a=b, don't \"ask\" ".repeat(8_000) + "</body></html>"
}
