package com.airmesh.tools

import com.airmesh.agents.Briefs
import com.airmesh.agents.Call
import com.airmesh.agents.Calls
import com.airmesh.agents.Errand
import com.airmesh.agents.Offer
import com.airmesh.agents.Places
import com.airmesh.agents.Preparing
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
            .forEach { wrote -> note("calculator asked: $wrote") { calculator.asked(wrote, "") } }
        // With the numbers as the task means them.
        listOf(
            "Πόσο κάνουν 2,350 κιλά επί 8 ευρώ το κιλό;" to "2350 * 8", "ΠΌΣΟ ΕΊΝΑΙ ΤΟ 17% ΤΟΥ 2.350;" to "2.350 * 0.17", "What is 15% of 1,240?" to "1.240 * 0.15",
            "Μοίρασε 1.000.000 ευρώ σε 8 άτομα" to "1.000.000 / 8", "Ἀπὸ 1.250 δραχμὰς" to "1.250 / 2", "π times 2,350" to "pi * 2,350", "Από 30.12.2026 και 7 μέρες" to "30 + 7",
        ).forEach { (task, wrote) -> note("calculator asked: $wrote, for: $task") { calculator.asked(wrote, task).let { "$it → ${runBlocking { calculator.use(it) }}" } } }
        // As the task writes its numbers, and whether an answer says what came of it.
        listOf("Έβαλα 40 λίτρα βενζίνη με 1,789 το λίτρο." to "40 * 1.789 = 71.56", "I got 40 liters at 1.789 each." to "40 * 1.789 = 71.56", "ΠΌΣΟ ΚΆΝΕΙ 1 ΔΙΆ 3;" to "1 / 3 = 0.333333333333")
            .forEach { (task, found) -> note("calculator put: $found, for: $task") { calculator.put(found, task) } }
        listOf(
            Triple("Το ρεύμα ήρθε 186,30 για 2 μήνες.", "186,30 / 2 = 93,15", listOf("Ο μήνας είναι 93,15 ευρώ.", "Ο μήνας είναι 2.", "Περίπου 93 ευρώ.", "93.15", "93,1")),
            Triple("Πληρώνω 1.450 ευρώ τον μήνα.", "1450 * 12 = 17400", listOf("17.400 ευρώ", "17,400 ευρώ", "17400", "12 μήνες")),
            Triple("I pay 1,450 a month.", "1450 * 12 = 17400", listOf("17,400 a year", "17.400 a year", "12 months")),
            Triple("How much is 5 minus 8?", "5 - 8 = -3", listOf("It is -3.", "It is 13.")),
        ).forEach { (task, found, answers) -> note("calculator says: $found, for: $task") { answers.joinToString("\n") { "$it → ${calculator.says(it, found, task)}" } } }
        note("calculator noted") { calculator.noted("17 * 23", runBlocking { calculator.use("17 * 23") }) }
        listOf("How much is 17 times 23?", "Πόσο κάνει 17 επί 23;", "Το 15% του λογαριασμού", "Plan a day in Athens", "Anna's plan, part 1", "٣ + ٤", "Τι καιρό έχει;", "ΠΌΣΕΣ ΏΡΕΣ ΕΊΝΑΙ 450 ΛΕΠΤΆ;", "Το διπλάσιο του 845", "Τι ποσοστό πήρε το 1981;")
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

        // A phone that is made up, and what each of its tools makes of what people ask. On a phone the words of a task
        // are read by other programs than here, and a tool that is not for a task there is not there.
        val pocket = Pocket(chance = java.util.Random(20261229))
        val own = pocket.hands(pages).filter { it.narrow }
        note("the tools of a phone") { own.joinToString("\n") { "${it.name}: ${it.about} ${it.shown} personal=${it.personal} answers=${it.answers} ready=${it.ready()}" } }
        Asking.all.forEach { question ->
            note("asked: $question") {
                own.filter { it.suits(question) }.joinToString("\n") { tool ->
                    // Whether it would answer by itself is asked first: what it then does may change what it knows.
                    val sure = runBlocking { tool.sure(question) }
                    val found = runBlocking { tool.use(tool.asked("", question)) }
                    "[${tool.name}${if (sure) ", sure" else ""}] $found\n[${tool.name}, noted] ${tool.noted(tool.put(question, question), found)}"
                }.ifEmpty { "(none)" }
            }
        }
        // What comes of an order: something done at once on the phone that is made up, or something made
        // ready as a button. The hours, the names and the numbers of an order are read by the programs of
        // the phone, and a button that says another hour there than here would be pressed all the same.
        (Asking.clear.filter { (_, names) -> names.isNotEmpty() && names.split(" ").all { it in Asking.acting } }.map { it.first } + Asking.orders).forEach { order ->
            note("ordered: $order") {
                own.filter { it.name in Asking.acting && it.suits(order) }.joinToString("\n") { tool ->
                    val asked = tool.asked("", order)
                    val (said, made) = if (tool is Preparing) runBlocking { tool.prepare(asked) }.let { it.text to it.offers } else runBlocking { tool.use(asked) } to emptyList()
                    "[${tool.name}] $said" + made.joinToString("") { "\n  > ${it.kind} to=${it.to} name=${it.name} text=${it.text} from=${it.from} until=${it.until} whole=${it.whole}" } +
                        (if (made.isEmpty()) "" else "\n  written: ${Offer.read(Offer.write(made)) == made}")
                }.ifEmpty { "(none)" }
            }
        }
        // Which tasks a tool answers without a model, and which only sound as if one could. Nothing is used here.
        fun claims(task: String): String = own.filter { it.suits(task) }.joinToString(" ") { it.name + if (runBlocking { it.sure(task) }) "!" else "?" }.ifEmpty { "-" }
        note("sure of") { (Asking.traps + Asking.clear.map { it.first }).joinToString("\n") { "$it -> ${claims(it)}" } }
        note("one thing after another") {
            (Asking.twofold.map { it.first } + Asking.all).joinToString("\n") { task ->
                val things = Clauses.of(task) { thing -> own.any { it.suits(thing) } }
                if (things.size == 1) "$task -> one" else "$task\n" + things.joinToString("\n") { "    $it -> ${claims(it)}" }
            }
        }
        note("one verb for several tools") {
            (Asking.shared.map { it.first } + Asking.unshared).joinToString("\n") { task ->
                "$task -> " + runBlocking { Sure.of(task, own) }.joinToString(" | ") { (tool, share) -> tool.name + if (share == task) "" else ": $share" }.ifEmpty { "-" }
            }
        }
        note("a phone with tools that are closed") {
            Pocket(hashSetOf("calendar", "notes", "sms")).hands(pages).filter { !it.ready() }.joinToString("\n") { "${it.name}: ${it.closed(true)} / ${it.closed(false)}" }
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
