package com.airmesh.llm

import com.airmesh.agents.Asked
import com.airmesh.agents.Brain
import com.airmesh.agents.Credit
import com.airmesh.agents.Habits
import com.airmesh.agents.Thought
import com.airmesh.agents.Town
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
            }
            if (whole) {
                say("    ┌ $who is told: ${thought.rules}")
                thought.text.lines().forEach { say("    │ $it") }
            }
            val started = System.nanoTime()
            val answer = try {
                inner.think(thought, onText)
            } catch (e: Exception) {
                say("  [$who] $kind and fails: $e")
                throw e
            }
            say("  [$who] $kind, ${(System.nanoTime() - started) / 100_000_000 / 10.0} s:")
            answer.lines().forEach { say("      $it") }
            return answer
        }
    }

    private fun Credit.drawn(indent: String = "    "): String =
        "$indent$name · ${model ?: "no model"} · ${ms / 1000} s\n" + helpers.joinToString("") { it.drawn("$indent  ") }

    /**
     * What a model really writes when it is asked the questions in `-Pairmesh.llm.lab.raw=<one|another>` or `=@<file>`
     * the way somebody is who has the task alone: every mark of it, how much of it, and how long it took.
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
            for (question in asked.filter { it.isNotBlank() }) {
                val thought = com.airmesh.agents.Briefs.alone(question.trim(), "")
                say()
                say("═══ ${question.trim()} ═══")
                val started = System.nanoTime()
                val answer = engine.answer(
                    listOf(Turn(Speaker.RULES, thought.rules), Turn(Speaker.PERSON, thought.text)),
                    Wish(maxTokens = thought.maxTokens, temperature = thought.temperature, seed = 1),
                )
                val seconds = (System.nanoTime() - started) / 1e9
                say("  as it is written, ${answer.end}: ${answer.promptTokens} tokens read, ${answer.newTokens} written in ${"%.1f".format(seconds)} s")
                answer.text.lines().forEach { say("    │$it") }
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

    @Test
    fun trials() {
        val path = System.getProperty("airmesh.llm.lab")
        Assume.assumeTrue("no model to try", path != null && System.getProperty("airmesh.llm.lab.raw") == null)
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
