package com.airmesh.llm

import com.airmesh.agents.Asked
import com.airmesh.agents.Brain
import com.airmesh.agents.Credit
import com.airmesh.agents.Habits
import com.airmesh.agents.Thought
import com.airmesh.agents.Town
import com.airmesh.tools.Hands
import com.airmesh.tools.ScriptedWeb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assume
import java.io.File
import java.util.concurrent.Executors
import kotlin.test.Test

/**
 * Trials with a model that is good enough to judge what agents make of a task together. This is not a
 * test: it runs only with `-Pairmesh.llm.lab=<model file>`, optionally with `-Pairmesh.llm.lab.only=<numbers>`,
 * and writes down what every agent was asked and what it answered.
 */
class Lab {
    private companion object {
        const val DOWN = "[down]"
    }

    private val out = StringBuilder()

    private fun say(line: String = "") {
        println(line)
        out.appendLine(line)
    }

    /** Writes down what goes into the model of [who] and what comes out. */
    private inner class Watched(private val who: String, private val inner: Brain, private val whole: Boolean) : Brain {
        override val model: String get() = inner.model

        override suspend fun think(thought: Thought, onText: (String) -> Unit): String {
            val kind = when (thought.asked) {
                Asked.PLAN -> "SPLITS for ${thought.lines}"
                Asked.VERDICT -> "MAKES ONE ANSWER"
                Asked.SUMMARY -> "SUMS UP"
                Asked.PART -> "WRITES ITS PART"
                Asked.ANSWER -> "ANSWERS"
                Asked.TOOLS -> "SAYS WHICH TOOLS"
            }
            if (whole) {
                say("    ┌ $who is told: ${thought.rules}")
                thought.examples.forEach { example ->
                    example.question.lines().forEach { say("    ┆ $it") }
                    example.answer.lines().forEach { say("    ┆ → $it") }
                }
                thought.text.lines().forEach { say("    │ $it") }
                thought.rounds.forEach { round ->
                    round.wrote.lines().forEach { say("    │ → $it") }
                    round.heard.joinToString("") { it.text }.lines().forEach { say("    │ $it") }
                }
            }
            val started = System.nanoTime()
            val answer = try {
                inner.think(thought, onText)
            } catch (e: Exception) {
                say("  [$who] $kind and fails: $e")
                throw e
            }
            val pace = (inner as? ModelBrain)?.pace?.let { ", read ${it.read} tokens in ${it.readMs} ms and wrote ${it.written} in ${it.writeMs} ms" }.orEmpty()
            say("  [$who] $kind, ${(System.nanoTime() - started) / 100_000_000 / 10.0} s$pace:")
            answer.lines().forEach { say("      $it") }
            return answer
        }
    }

    private fun Credit.drawn(indent: String = "    "): String =
        "$indent$name · ${model ?: "no model"} · ${ms / 1000} s\n" + helpers.joinToString("") { it.drawn("$indent  ") }

    /**
     * What a model really writes when it is asked the questions in `-Pairmesh.llm.lab.raw=<one|another>` or `=@<file>`
     * the way somebody is who has the task alone: every mark of it, how much of it, and how long it took.
     * With `-Pairmesh.llm.lab.times=<how often>` it is asked each of them that many times.
     */
    @Test
    fun raw() {
        val path = System.getProperty("airmesh.llm.lab")
        val questions = System.getProperty("airmesh.llm.lab.raw")
        Assume.assumeTrue("no model to try", path != null && questions != null)
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val engine = Models.open(File(path), contextTokens = 4_096, threads = threads)
        try {
            say("Model: ${File(path).name} — ${engine.description}, $threads threads")
            say("Its template:")
            engine.template.lines().forEach { say("    $it") }
            // Letters that are not Latin do not survive the way here, so they come in a file, one question a line.
            val asked = if (questions.startsWith("@")) File(questions.drop(1)).readLines(Charsets.UTF_8) else questions.split('|')
            val times = System.getProperty("airmesh.llm.lab.times")?.toInt() ?: 1
            for (question in asked.filter { it.isNotBlank() }) {
                val thought = com.airmesh.agents.Briefs.alone(question.trim(), "")
                say()
                say("═══ ${question.trim()} ═══")
                // A model does not write the same every time, and what it gets wrong it gets wrong now and then.
                for (seed in 1..times) {
                    val started = System.nanoTime()
                    val answer = engine.answer(
                        listOf(Turn(Speaker.RULES, thought.rules), Turn(Speaker.PERSON, thought.text)),
                        Wish(maxTokens = thought.maxTokens, temperature = thought.temperature, seed = seed),
                    )
                    val seconds = (System.nanoTime() - started) / 1e9
                    say("  as it is written, ${answer.end}: ${answer.promptTokens} tokens read, ${answer.newTokens} written in ${"%.1f".format(seconds)} s")
                    answer.text.lines().forEach { say("    │$it") }
                }
                if (times > 1) continue
                val again = System.nanoTime()
                val heard = runBlocking { ModelBrain(engine, "it").think(thought) }
                say("  as the agent hears it, after ${"%.1f".format((System.nanoTime() - again) / 1e9)} s:")
                heard.lines().forEach { say("    │$it") }
            }
        } finally {
            engine.close()
            File("build/raw-${File(path).name}.txt").apply { parentFile?.mkdirs() }.writeText(out.toString())
        }
    }

    /** Whether the services of the made-up internet are all away right now. */
    private var down = false

    /** An internet that says the same every time, and knows a few things only. */
    private fun madeUp() = ScriptedWeb { address ->
        fun asked(name: String) = java.net.URLDecoder.decode(address.substringAfter("$name=", "").substringBefore('&'), "UTF-8").lowercase()
        val wanted = asked("q")
        when {
            down -> "!It did not answer in time."
            "geocoding-api" in address -> asked("name").let { name ->
                when (name) {
                    "ατλαντίδα", "atlantis" -> "{}"
                    // Names that several places have, as the service tells them: a capital and small towns, and three villages.
                    "athens" -> com.airmesh.tools.Answers.athens
                    "ελάτη", "elati" -> com.airmesh.tools.Answers.elati
                    else -> address.substringAfter("name=").substringBefore('&').let {
                        """{"results":[{"name":"$it","latitude":39.5,"longitude":21.53,"elevation":905.0,"country":"Ελλάδα","admin1":"Θεσσαλία"}]}"""
                    }
                }
            }
            // Where the phone is, the weather is the one of Athens. A place that is named has the one of a village in the mountains.
            "api.open-meteo.com/v1/forecast" in address && "latitude=37.98&" in address && "temperature_2m" in address -> com.airmesh.tools.World.outside
            "api.open-meteo.com/v1/forecast" in address && "temperature_2m" in address -> """{"current":{"time":"2026-12-29T09:15","temperature_2m":2.6,"apparent_temperature":-0.8,"relative_humidity_2m":86,"weather_code":71,"wind_speed_10m":11.6},
                "daily":{"time":["2026-12-29","2026-12-30","2026-12-31","2027-01-01","2027-01-02","2027-01-03","2027-01-04"],"weather_code":[73,3,0,61,1,2,63],
                "temperature_2m_max":[4.6,6.2,8.9,7.0,9.4,10.1,6.3],"temperature_2m_min":[-1.4,-2.0,-3.5,1.0,0.2,1.8,2.5],
                "precipitation_sum":[4.25,0.0,0.0,6.5,0.0,0.0,11.2],"precipitation_probability_max":[90,35,5,80,10,20,95],"wind_speed_10m_max":[19.0,12.1,44.4,20.0,9.0,14.2,31.0]}}"""
            "news.google" in address -> """<rss><channel>
                <item><title>Χιόνια στα ορεινά και κρύο σε όλη τη χώρα - Η Εφημερίδα</title><pubDate>Tue, 29 Dec 2026 06:40:00 GMT</pubDate><source>Η Εφημερίδα</source></item>
                <item><title>Τι αλλάζει στα διόδια από την 1η Ιανουαρίου - Το Κανάλι</title><pubDate>Tue, 29 Dec 2026 05:10:00 GMT</pubDate><source>Το Κανάλι</source></item>
                <item><title>Νίκη του Ολυμπιακού στην Ευρωλίγκα με 85-79 - Τα Σπορ</title><pubDate>Mon, 28 Dec 2026 21:30:00 GMT</pubDate><source>Τα Σπορ</source></item>
                <item><title>Αυξήσεις στο ρεύμα από τον Ιανουάριο, τι ανακοίνωσαν οι πάροχοι - Οικονομία</title><pubDate>Mon, 28 Dec 2026 18:00:00 GMT</pubDate><source>Οικονομία</source></item>
                </channel></rss>"""
            "duckduckgo" in address -> {
                fun hit(title: String, at: String, text: String) =
                    """<div class="result"><a class="result__a" href="//duckduckgo.com/l/?uddg=${java.net.URLEncoder.encode(at, "UTF-8")}&amp;rut=1">$title</a><a class="result__snippet" href="x">$text</a></div>"""
                when {
                    "bitcoin" in wanted -> hit("Bitcoin price today, BTC to USD live", "https://www.coins.example/bitcoin", "The live Bitcoin price today is 87,450 USD, up 1.2% in the last 24 hours.") +
                        hit("Bitcoin (BTC) τιμή σε ευρώ", "https://www.agora.example/btc-eur", "Η τιμή του Bitcoin σήμερα είναι 74.320 ευρώ.")
                    "πρωθυπουργ" in wanted || "prime minister" in wanted -> hit("Πρωθυπουργός της Ελλάδας - Κυβέρνηση", "https://www.government.example/pm", "Πρωθυπουργός της Ελλάδας είναι ο Αλέξης Παραδειγματόπουλος, από τον Ιούνιο του 2026.")
                    "naxos" in wanted || "νάξο" in wanted -> hit("Piraeus – Naxos ferry timetable", "https://www.ferries.example/piraeus-naxos", "Ferries leave Piraeus for Naxos at 07:25 and 17:30 every day.")
                    else -> hit("Results for $wanted", "https://www.results.example/1", "A page about $wanted with some general information and nothing in particular.")
                }
            }
            "wikipedia" in address && "generator=search" in address && listOf("καποδ", "kapod", "capod").any { it in asked("gsrsearch") } ->
                """{"query":{"pages":[{"title":"Ιωάννης Καποδίστριας","index":1,"extract":"Ο Ιωάννης Καποδίστριας (Κέρκυρα, 1776 – Ναύπλιο, 1831) ήταν Έλληνας διπλωμάτης και πολιτικός. Υπήρξε υπουργός Εξωτερικών της Ρωσικής Αυτοκρατορίας και ο πρώτος Κυβερνήτης της Ελλάδας, από το 1828 ως τη δολοφονία του στο Ναύπλιο το 1831."}]}}"""
            // What happened on a day is on a page of its own, which the world of the tools has.
            "wikipedia" in address && ("feed/onthisday" in address || "titles=" in address && "search" !in address) ->
                com.airmesh.tools.World.looked(address) ?: """{"batchcomplete":true}"""
            "wikipedia" in address -> """{"query":{"search":[]}}"""
            "in.gr" in address -> """<html><head><title>in.gr | Ειδήσεις</title></head><body><main><article><h2>Χιόνια στα ορεινά της Θεσσαλίας</h2><p>Κλειστοί δρόμοι στην Πίνδο, ανοιχτά τα σχολεία στα πεδινά.</p></article>
                <article><h2>Νέα μέτρα για τα ενοίκια</h2><p>Η κυβέρνηση ανακοίνωσε επιδότηση ενοικίου για νέους έως 30 ετών.</p></article>
                <article><h2>Ολυμπιακός – Ρεάλ 85-79</h2><p>Μεγάλη νίκη στο ΣΕΦ για την Ευρωλίγκα.</p></article></main></body></html>"""
            else -> com.airmesh.tools.World.looked(address)
                ?: """<html><head><title>A page</title></head><body><main><p>Ferries leave Piraeus for Naxos at 07:25 and 17:30 every day. The trip takes about five hours. Tickets cost from 42 euros.</p></main></body></html>"""
        }
    }

    /**
     * What a model does with tools: which ones it asks for, and what it makes of what they found. The
     * internet is made up, so that it says the same every time. Runs with `-Pairmesh.llm.lab.tools=@<file>`,
     * one question a line. A question that begins with "[down]" is asked while no service answers. With
     * `-Pairmesh.llm.lab.hands=calculator` the phone has only the tools that are named, as one whose
     * owner keeps the agent off the internet. The phone is made up as well, see Pocket: it is always the
     * same morning there. With `-Pairmesh.llm.lab.shut=calendar,notes` its owner keeps those tools closed.
     */
    @Test
    fun tools() {
        val path = System.getProperty("airmesh.llm.lab")
        val wanted = System.getProperty("airmesh.llm.lab.tools")
        Assume.assumeTrue("no model to try", path != null && wanted != null)
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val engine = Models.open(File(path), contextTokens = 4_096, threads = threads)
        val name = File(path).name
        say("Model: $name — ${engine.description}, ${engine.contextTokens} tokens, $threads threads")
        val street = Executors.newSingleThreadExecutor()
        val scope = CoroutineScope(street.asCoroutineDispatcher() + SupervisorJob())
        val questions = (if (wanted.startsWith("@")) File(wanted.drop(1)).readLines(Charsets.UTF_8) else wanted.split('|')).map { it.trim() }.filter { it.isNotEmpty() }
        val whole = System.getProperty("airmesh.llm.lab.only") == "whole"
        try {
            runBlocking {
                withContext(scope.coroutineContext.minusKey(kotlinx.coroutines.Job)) {
                    val pocket = com.airmesh.tools.Pocket()
                    System.getProperty("airmesh.llm.lab.shut")?.split(',')?.forEach { pocket.shut += it.trim() }
                    // With `-Pairmesh.llm.lab.routine=1` its owner lives by the clock, see Pocket.
                    if (System.getProperty("airmesh.llm.lab.routine") != null) pocket.routine()
                    // The agent lives on the morning of the phone, and its minutes pass as they do here.
                    val began = System.currentTimeMillis()
                    val town = Town(scope, { pocket.now.toEpochMilli() + System.currentTimeMillis() - began }, latencyMs = 20, zone = pocket.zone)
                    val web = madeUp()
                    val anna = town.citizen("Anna", Watched("Anna", ModelBrain(engine, name), whole))
                    val named = System.getProperty("airmesh.llm.lab.hands")?.split(',')?.map { it.trim() }
                    anna.hands = pocket.hands(web).filter { named == null || it.name in named }
                    for (question in questions) {
                        say()
                        say("═══ $question ═══")
                        web.asked.clear()
                        down = question.startsWith(DOWN)
                        val started = System.currentTimeMillis()
                        val id = anna.agency.start(question.removePrefix(DOWN).trim())
                        while (anna.task(id).stage.open) delay(50)
                        val done = anna.task(id)
                        done.deeds.forEach { say("  DID ${it.tool}: ${it.input} → ${it.outcome}") }
                        say("  ── ${done.stage} after ${(System.currentTimeMillis() - started) / 100 / 10.0} s ${done.trouble ?: ""}")
                        done.result.orEmpty().lines().forEach { say("    $it") }
                    }
                }
            }
        } finally {
            scope.cancel()
            street.shutdown()
            engine.close()
            File("build/tools-$name.txt").apply { parentFile?.mkdirs() }.writeText(out.toString())
        }
    }

    @Test
    fun trials() {
        val path = System.getProperty("airmesh.llm.lab")
        Assume.assumeTrue("no model to try", path != null && System.getProperty("airmesh.llm.lab.raw") == null && System.getProperty("airmesh.llm.lab.tools") == null)
        val only = System.getProperty("airmesh.llm.lab.only")?.split(',')?.map { it.trim().toInt() }
        // A trial runs alone, so it may use what the machine has.
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val engine = Models.open(File(path), contextTokens = 4_096, threads = threads)
        val name = File(path).name
        say("Model: $name — ${engine.description}, ${engine.contextTokens} tokens, $threads threads")
        say("Template mentions thinking: ${"think" in engine.template}")

        val street = Executors.newSingleThreadExecutor()
        val scope = CoroutineScope(street.asCoroutineDispatcher() + SupervisorJob())
        var number = 0

        /** [crews] are lines like "Anna: Bob, Carl" for who works for whom. The task is the one of the first. */
        fun trial(title: String, task: String, crews: List<String>, council: Boolean = false, gifts: Map<String, String> = emptyMap(), whole: Boolean = false) {
            number++
            if (only != null && number !in only) return
            say()
            say("═══ $number. $title ═══")
            say("Task: $task")
            runBlocking {
                withContext(scope.coroutineContext.minusKey(kotlinx.coroutines.Job)) {
                    val town = Town(scope, System::currentTimeMillis, latencyMs = 20)
                    val people = LinkedHashMap<String, Town.Citizen>()
                    fun person(who: String) = people.getOrPut(who) {
                        town.citizen(who, Watched(who, ModelBrain(engine, name), whole), Habits(gift = gifts[who].orEmpty()))
                    }
                    // Those further down first, so that those above know of their crews.
                    val pairs = crews.map { crew ->
                        crew.substringBefore(':').trim() to crew.substringAfter(':').split(',').map(String::trim).filter { it.isNotEmpty() }
                    }
                    pairs.forEach { (lead, _) -> person(lead) }
                    pairs.reversed().forEach { (lead, helpers) -> helpers.forEach { person(lead).hire(person(it)) } }
                    val lead = person(pairs.first().first)
                    val started = System.currentTimeMillis()
                    val id = lead.agency.start(task, council = council, helpers = pairs.first().second.map { person(it).node })
                    while (lead.task(id).stage.open) delay(100)
                    val done = lead.task(id)
                    say("  ── ${done.stage} after ${(System.currentTimeMillis() - started) / 1000} s ${done.trouble ?: ""}")
                    lead.parts(id).forEach { part ->
                        say("  part ${part.index + 1} → ${part.helperName} [${part.step}${part.refusal?.let { ", $it" } ?: ""}]: ${part.text}")
                        part.credit?.let { say(it.drawn().trimEnd()) }
                    }
                    say("  ANSWER:")
                    done.result.orEmpty().lines().forEach { say("    $it") }
                }
            }
        }

        try {
            trial("Alone", "Explain in three sentences why the sky is blue.", listOf("Anna:"))
            trial("Split, English", "Plan a weekend trip to Athens for two people.", listOf("Anna: Bob, Carl"), whole = true)
            trial("Split, Greek", "Οργάνωσε ένα πάρτι γενεθλίων για ένα παιδί οκτώ χρονών.", listOf("Άννα: Νίκος, Ελένη"))
            trial("Council, Greek", "Ποιο κατοικίδιο ταιριάζει καλύτερα σε ένα μικρό διαμέρισμα και γιατί;", listOf("Άννα: Νίκος, Ελένη"), council = true)
            trial(
                "A helper with helpers of its own", "Write a short guide to staying healthy while working from home.",
                listOf("Anna: Bob", "Bob: Dora, Eve"),
            )
            trial(
                "Helpers with gifts", "Write a one-day programme for visitors of Thessaloniki.", listOf("Anna: Bob, Carl"),
                gifts = mapOf("Bob" to "history and monuments", "Carl" to "food and restaurants", "Anna" to "practical travel advice"),
                whole = true,
            )
            trial("Split, Greek, harder", "Γράψε έναν σύντομο οδηγό για κάποιον που θέλει να αρχίσει το τρέξιμο.", listOf("Άννα: Νίκος, Ελένη, Γιώργος"))
        } finally {
            scope.cancel()
            street.shutdown()
            engine.close()
            File(System.getProperty("airmesh.llm.lab.out") ?: "build/lab-$name.txt").apply { parentFile?.mkdirs() }.writeText(out.toString())
        }
    }
}
