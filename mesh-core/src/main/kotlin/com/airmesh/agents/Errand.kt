package com.airmesh.agents

/**
 * Something to do that tools may help with.
 *
 * First the model is asked which tools the task takes, and can only answer with their names and what
 * to give them. Then the tools do it. Then the model is asked the task again, with what they found
 * in front of it. A small model cannot be trusted to ask for a tool in the middle of an answer, in
 * whatever notation its makers thought of. Asked in two questions that are each of one kind, even one
 * of a billion parameters gets it right most of the time.
 */
class Errand internal constructor(
    /** The same without tools: for a model that cannot say what it needs, and for a phone that has none. */
    val plain: Thought,
    /** Who the model is when it answers from what was found. */
    private val rules: String,
    /** What is to be done, for the question which tools it takes. */
    private val task: List<Passage>,
    /** The same as it is put to the model that answers: with its name, and with what it is a part of. */
    private val asked: List<Passage>,
    /** What is asked for in the end, without its full stop: "Answer the task now, in Greek". */
    private val closing: String,
    /** The day and the time in words, which no model knows by itself. */
    private val now: String,
    val tools: List<Tool>,
) {
    /** What a model asked for in one go, and what came of every call. */
    class Done(val wrote: String, val found: List<Found>)

    /** What a tool said to a [call], in words for a model, and whether it [worked]: then that is what it found. */
    class Found(val call: Call, val text: String, val worked: Boolean)

    /**
     * The question which tools the task takes. After a first answer to it was [done], it is the
     * question whether one of the [pages] that were found should be read as well.
     */
    fun asking(done: List<Done> = emptyList(), pages: List<String> = emptyList()): Thought = Thought(
        asked = Asked.TOOLS,
        rules = chooser,
        question = listOf(Passage(TASK)) + task,
        maxTokens = CHOICE_TOKENS,
        // The same every time: this is a decision, and nobody reads it for its style.
        temperature = 0f,
        about = plain.about,
        examples = shown,
        rounds = done.map { Round(it.wrote, found(it) + Passage(MORE)) },
        choice = if (done.isEmpty()) tools.map { it.name } else emptyList(),
        options = if (done.isEmpty()) emptyList() else pages.map { "$READS: $it" },
        // Asked before every answer, with a beginning that never changes.
        apart = true,
    )

    /**
     * The answer, from everything that was [done]. With nothing asked for it is the answer of a model
     * that has no tools. And when no tool found anything, the model says so and answers from what it
     * knows: who somebody was it can tell without an encyclopedia, and the weather it cannot.
     */
    fun answering(done: List<Done>): Thought {
        val found = done.flatMap { it.found }
        return Thought(
            asked = plain.asked,
            rules = if (found.isEmpty()) plain.rules else rules,
            question = buildList {
                add(Passage("Today is $now.\n\n"))
                if (found.isEmpty()) {
                    addAll(plain.question)
                    return@buildList
                }
                val worked = found.any { it.worked }
                val computed = found.filter { it.worked && exact(it) }
                add(Passage(if (worked) "Found just now, for the task below:\n\n" else "Looked up just now, for the task below, without finding anything:\n\n"))
                done.forEach { addAll(found(it)) }
                addAll(asked)
                // Whoever only had a sum done is not asked whether that answers the task: a small model then answers something else.
                add(Passage("\n\n$closing" + if (computed.size == found.size) WITH_IT else if (worked) FROM_IT else WITHOUT_IT))
                // Said once more, and last: a small model that reads a sum far up computes again by itself, and believes itself.
                if (computed.isNotEmpty()) {
                    add(Passage(COMPUTED))
                    add(Passage(computed.joinToString("; ") { it.text.trim() }, foreign = true))
                    add(Passage(SO))
                    add(Passage(computed.joinToString(" and ") { said(it.text.substringAfterLast(" = ").trim()) }, foreign = true))
                    add(Passage("."))
                }
            },
            maxTokens = plain.maxTokens,
            // What was computed is said and not made up: there is little to choose from.
            temperature = if (found.any { it.worked && exact(it) }) minOf(plain.temperature, SOBER) else plain.temperature,
            about = plain.about,
        )
    }

    private fun exact(found: Found) = tools.firstOrNull { it.name == found.call.tool }?.exact == true

    /** Who the model is while it chooses. Nothing in it is about the task, so no model reads it twice. */
    private val chooser: String = buildString {
        append("You choose the tools for an assistant on a phone. You get a task and say which tools it takes. You never answer the task yourself.\n\n")
        append("The tools:\n")
        tools.forEach { append("- ${it.name}: ${it.about}\n") }
        append("\nWrite one line for every tool that the task takes: the name of the tool, a colon, and what to give it. ")
        append("Most tasks take one tool or none. Write ${Calls.NONE} for a task that takes no tool: ")
        append("writing, explaining, translating, advice, and knowledge that does not change.")
        // The day, for whoever asks how long ago something was. Not the time: this is read once and kept, as long as it stays the same.
        append("\n\nToday is ${now.substringBeforeLast(", ")}.")
    }

    /**
     * A small model does as it is shown rather than as it is told: every tool once in English and once
     * in Greek, with tasks in between that take none, or it would take one for everything.
     */
    private val shown: List<Example> = buildList {
        fun with(tool: Tool, index: Int) = tool.shown.getOrNull(index)?.let { (task, given) -> add(Example(TASK + task, "${tool.name}: $given")) }
        tools.forEach { with(it, 0) }
        add(Example(TASK + "Write a short poem about the sea.", Calls.NONE))
        tools.forEach { with(it, 1) }
        add(Example(TASK + "Εξήγησε με απλά λόγια τι είναι ο πληθωρισμός.", Calls.NONE))
        // What a tool has more to show than how it is asked for in two languages.
        tools.forEach { tool -> (2 until tool.shown.size).forEach { with(tool, it) } }
        // Two at once, for the task that asks two things.
        tools.filter { it.shown.isNotEmpty() }.let { listOfNotNull(it.firstOrNull(), it.lastOrNull()).distinct() }.takeIf { it.size == 2 }?.let { two ->
            add(
                Example(
                    TASK + two.joinToString(" And ") { it.shown.first().first.replaceFirstChar { char -> char.lowercase() } }.replaceFirstChar { it.uppercase() },
                    two.joinToString("\n") { "${it.name}: ${it.shown.first().second}" },
                ),
            )
        }
        add(Example(TASK + "Δώσε μου τρεις ιδέες για δώρο γενεθλίων.", Calls.NONE))
    }

    private fun found(round: Done): List<Passage> = buildList {
        round.found.forEach {
            add(Passage("${it.call.tool}: "))
            add(Passage(it.call.input, foreign = true))
            add(Passage("\n"))
            add(Passage(it.text.trim(), mayShrink = true, foreign = true))
            add(Passage("\n\n"))
        }
    }

    companion object {
        /** What it takes to name a few tools and what to give them. */
        private const val CHOICE_TOKENS = 72

        private const val TASK = "Task: "

        /** How freely a model writes that has a computed number to say. */
        private const val SOBER = 0.2f

        /** What the tool that reads a page is called, wherever a model is asked whether to read one. */
        const val READS = "page"

        /** How the task is closed when there is something to answer from, and when there is not. */
        private const val FROM_IT = ", from what was found. Say it as something that you know, and do not mention tools or searching. " +
            "If what was found does not answer the task, say what is missing and answer from what you know."
        private const val WITH_IT = ", in a sentence with the number that the calculator found for it."
        private const val COMPUTED = " The calculator has done the sum, and it is exact: "

        // Word for word what the model that this was measured with does best with. Without the middle of it, the same
        // model said how many months a year has, six times out of six, when it was asked what 1.450 a month come to in a year.
        private const val SO = ". Do not compute again yourself, and round what has many digits. The number that answers the task is "

        /** A number with more behind its point than anybody says, whichever way the point is written. */
        private val long = Regex("(-?)([0-9]+)([.,])([0-9]{5,})")

        /**
         * A [result] as somebody would say it: 6.61764705882 is about 6.62, and 0.000123456 about
         * 0.000123. A model that is told to round does it now and then.
         */
        internal fun said(result: String): String {
            val (sign, whole, point, rest) = long.matchEntire(result)?.destructured ?: return result
            // Two places, or as many as it takes for three digits that say something.
            val places = if (whole.any { it != '0' }) 2 else rest.indexOfFirst { it != '0' } + 3
            if (places >= rest.length) return result
            val rounded = java.math.BigDecimal("$whole.$rest").setScale(places, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            return "about $sign" + rounded.replace(".", point)
        }
        private const val WITHOUT_IT = ". Say first, in one sentence, that you could not look it up just now. Then answer from what you know yourself."

        private const val MORE = "This was found. If one of these pages has to be read to do the task well, write $READS, a colon and its address. " +
            "Write ${Calls.NONE} if what was found is enough."
    }
}
