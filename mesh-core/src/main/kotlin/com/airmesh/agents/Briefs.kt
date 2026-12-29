package com.airmesh.agents

/**
 * The words in which the models are told what to do. They are in English, which every model knows best,
 * and ask for answers in the language of the task.
 *
 * They are written for models of a billion parameters, which is what a phone can carry. Such a model does
 * what it is shown rather than what it is told, forgets half of a long text that it should rewrite, and
 * likes to begin with "Okay" and to end with an offer of more help.
 */
object Briefs {
    private const val ANSWER_TOKENS = 700
    private const val PLAN_TOKENS_PER_PART = 60
    private const val PART_TOKENS = 450
    private const val VERDICT_TOKENS = 600
    private const val SUMMARY_TOKENS = 220

    /** How much of a part the one who sums up gets to read. */
    private const val SUMMARY_READS = 700
    private const val MIN_PART = 8
    private const val MAX_HEADING = 90

    private const val DIRECT = "Start directly with the content. Do not greet, do not say that you have understood, " +
        "do not ask questions and do not offer more help, because nobody can answer you."

    /** How somebody answers who has nobody to share the task with. */
    fun alone(task: String, gift: String): Thought = Thought(
        asked = Asked.ANSWER,
        rules = "You are a helpful and knowledgeable assistant on a phone that has no internet. " +
            "Give a complete and concrete answer. $DIRECT" + skill(gift) + tongue(task),
        question = listOf(Passage(task)),
        maxTokens = ANSWER_TOKENS,
        temperature = 0.6f,
        about = task,
    )

    /** Splits [task] into one part for each of the [gifts], which say what every helper is good at. */
    fun plan(task: String, context: String, gifts: List<String>): Thought {
        // The example is in the language of the task, because that is the language the model then writes in.
        val example = when (language(task)) {
            "Greek" -> Example(
                splitting("Γράψε έναν οδηγό για την καλλιέργεια της ντομάτας.", "", listOf("", "")),
                "1. Εξήγησε πώς διαλέγουμε σπόρους, χώμα και θέση για να φυτέψουμε ντομάτες.\n" +
                    "2. Περίγραψε το πότισμα, τη λίπανση και την προστασία της ντομάτας μέχρι τη συγκομιδή.",
            )
            else -> Example(
                splitting("Write a guide to growing tomatoes.", "", listOf("", "")),
                "1. Explain how to choose seeds, soil and a place for planting tomatoes.\n" +
                    "2. Describe how to water, feed and protect tomato plants until the harvest.",
            )
        }
        return Thought(
            asked = Asked.PLAN,
            rules = "You are the coordinator of a team of helpers. You split a task into parts and give one part to each helper. " +
                "You never do the task yourself.",
            question = listOf(Passage(splitting(task, context, gifts))),
            maxTokens = 30 + gifts.size * PLAN_TOKENS_PER_PART,
            temperature = 0.2f,
            lines = gifts.size,
            about = task,
            example = example,
        )
    }

    private fun splitting(task: String, context: String, gifts: List<String>): String {
        val count = gifts.size
        val known = gifts.withIndex().filter { it.value.isNotBlank() }
        return buildString {
            if (context.isNotBlank()) append("The bigger task that this one is a part of: ").append(context).append("\n\n")
            append("Task: ").append(task).append("\n\n")
            append("Split this task into exactly $count different parts, one for each of your $count helpers.\n")
            append("- Every part is an instruction that begins with a verb, such as Write, List, Explain or Describe.\n")
            append("- Every part names what it is about, because a helper sees its own part and nothing else.\n")
            append("- The parts do not overlap, and together they cover the whole task.\n")
            if (known.isNotEmpty()) {
                append("- Every helper gets the part that suits it best:\n")
                known.forEach { append("  Helper ${it.index + 1} is good at: ${it.value}\n") }
            }
            append("\nWrite exactly $count numbered lines and nothing else")
            append(language(task)?.let { ", in $it:" } ?: ", in the language of the task:")
        }
    }

    private val numbered = Regex("^\\s*(?:\\(?\\d{1,2}[.):]|[-*•])\\s+(.*)$")
    private val label = Regex("^(?:<[^>]*>\\s*|(?iu:helper|part|βοηθός|μέρος)\\s*\\d+\\s*[:\\-–]\\s*)+")

    /**
     * The parts from what a model made of [plan]. They are fewer than [count] when it wrote fewer lines,
     * and none at all when it wrote something else entirely.
     */
    fun parts(answer: String, count: Int): List<String> = answer.lines()
        .mapNotNull { numbered.find(it.trim())?.groupValues?.get(1) }
        .map { it.trim().trim('*', '"', ' ').replace(label, "").trim().trim('*', '"', ' ') }
        .filter { it.length >= MIN_PART }
        .take(count)

    /**
     * How a helper does its [part] of the task [context]. Without a context it is the whole of a task, which
     * others may be answering as well.
     */
    fun work(part: String, context: String, gift: String): Thought {
        if (context.isBlank()) {
            return Thought(
                asked = Asked.PART,
                rules = "You are a helpful and knowledgeable assistant. Give a complete and concrete answer in about 80 to 200 words. " +
                    DIRECT + skill(gift) + tongue(part),
                question = listOf(Passage(part)),
                maxTokens = PART_TOKENS,
                temperature = 0.6f,
                about = part,
            )
        }
        return Thought(
            asked = Asked.PART,
            rules = "You are one of several writers who work on a bigger task together, and you get one part of it. " +
                "Write the content for your part: concrete and useful, about 80 to 200 words. $DIRECT" + skill(gift) + tongue(context),
            question = listOf(
                Passage("The whole task, so that you know what this is about: "),
                Passage(context, mayShrink = true),
                Passage("\n\nYour part: $part\n\nWrite the content for your part now" + inTongue(context)),
            ),
            maxTokens = PART_TOKENS,
            temperature = 0.6f,
            about = part,
        )
    }

    /** Makes one answer out of the [answers] that several helpers gave to the same [task]. */
    fun verdict(task: String, answers: List<String>): Thought = Thought(
        asked = Asked.VERDICT,
        rules = "You are an editor. Several assistants have answered the same question, each on its own, " +
            "and you write the final answer from what they wrote." + tongue(task),
        question = buildList {
            add(Passage("Question: $task\n"))
            answers.forEachIndexed { index, answer ->
                add(Passage("\nAnswer ${index + 1}:\n"))
                add(Passage(answer.trim(), mayShrink = true))
                add(Passage("\n"))
            }
            add(
                Passage(
                    "\nWrite the one final answer to the question" + inTongue(task) + " Keep what the answers agree on, and where " +
                        "they differ choose what is more convincing. Do not mention the assistants or the numbers of their answers. " +
                        "Start directly with the answer and do not offer more help.",
                ),
            )
        },
        maxTokens = VERDICT_TOKENS,
        temperature = 0.3f,
        about = task,
    )

    /**
     * A few sentences to go on top of the [sections] that helpers have written for [task], each with its
     * heading. A small model that should rewrite all of them into one text loses most of it on the way.
     */
    fun summary(task: String, sections: List<Pair<String, String>>): Thought = Thought(
        asked = Asked.SUMMARY,
        rules = "You are the coordinator of a team of writers. They have written the parts of an answer, " +
            "and you write the short summary that stands on top of it." + tongue(task),
        question = buildList {
            add(Passage("Task: $task\n\nThe parts that your writers have written:\n"))
            sections.forEachIndexed { index, (heading, text) ->
                add(Passage("\nPart ${index + 1}, $heading:\n"))
                add(Passage(clipped(text.trim(), SUMMARY_READS), mayShrink = true))
                add(Passage("\n"))
            }
            add(
                Passage(
                    "\nWrite a summary of 2 to 4 sentences with the most important points of the whole answer" + inTongue(task) +
                        " Do not mention the writers or the parts. Start directly with the summary.",
                ),
            )
        },
        maxTokens = SUMMARY_TOKENS,
        temperature = 0.3f,
        about = task,
    )

    /** What a part is called on top of what was written for it. */
    fun heading(part: String): String {
        val line = part.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim().trimEnd('.', ':', ';', ' ')
        return if (line.length <= MAX_HEADING) line else clipped(line, MAX_HEADING)
    }

    /**
     * One text out of [sections], each under its heading. With a [limit] in characters, every section gets
     * the same share of it at most, and what a short one leaves is not given to the others.
     */
    fun assembled(sections: List<Pair<String, String>>, limit: Int = Int.MAX_VALUE): String {
        val frame = sections.sumOf { it.first.length + 8 }
        val share = if (sections.isEmpty()) 0 else ((limit - frame).coerceAtLeast(0) / sections.size)
        return sections.joinToString("\n\n") { (heading, text) ->
            // What was put together further down has headings of its own, which belong under this one.
            val body = text.trim().lines().joinToString("\n") { if (it.startsWith("#")) "#$it" else it }
            "## $heading\n\n" + if (body.length <= share) body else clipped(body, share)
        }
    }

    /** What is shown when nobody could make one answer out of several: all of them, one after the other. */
    fun side(answers: List<Pair<String, String>>): String =
        answers.joinToString("\n\n") { (name, answer) -> "— $name —\n${answer.trim()}" }

    /** Where a word ends, also one in letters that are not Latin. */
    private const val END = "(?![\\p{L}\\p{N}])"
    private const val YES = "okay|ok|sure|certainly|of course|understood|absolutely|great|alright|εντάξει|βεβαίως|φυσικά|βέβαια|κατανοητό"

    /** A line that only says yes, or one that announces what follows and says nothing itself. */
    private val opening = Regex(
        "^(?:(?:$YES)$END[.!,]?|(?:$YES|here(?:'|’)s|here is|here are|ορίστε|εδώ είναι|ακολουθεί|παρακάτω)$END[^\\n.?]{0,140}[:!])\\s*$",
        RegexOption.IGNORE_CASE,
    )
    private val offer = Regex(
        "^(?:would you like|do you want|do you need|let me know|if you (?:need|want|have)|feel free|i hope|shall i|should i|" +
            "θα θέλατε|θα ήθελες|θέλετε|θέλεις|πείτε μου|πες μου|ενημερώστε με|ελπίζω|αν χρειάζεστε|αν χρειάζεσαι)$END[^\\n]*",
        RegexOption.IGNORE_CASE,
    )

    /**
     * [answer] without the "Okay, here it is:" that small models begin with and without the offer of more
     * help that they end with, whatever they are told.
     */
    fun tidy(answer: String): String {
        var lines = answer.trim().lines()
        while (lines.size > 1 && opening.matches(lines.first().trim())) lines = lines.drop(1).dropWhile { it.isBlank() }
        var text = lines.joinToString("\n").trim()
        // An offer is a last paragraph of one line with one sentence.
        val last = text.lastIndexOf("\n\n")
        val end = text.substring(last + 2).trim().trimStart('*', '_', ' ')
        if (last > 0 && end.length < 220 && offer.matches(end) && end.count { it in ".?!;" } <= 1) text = text.substring(0, last).trimEnd()
        return text.ifBlank { answer.trim() }
    }

    /** [text] in [most] characters at most, cut where a sentence ends if there is such a place. */
    private fun clipped(text: String, most: Int): String {
        if (text.length <= most) return text
        val cut = text.take((most - 1).coerceAtLeast(0)).trimEnd { it.isHighSurrogate() }
        val end = cut.indexOfLast { it in ".!?;\n" }
        if (end >= cut.length / 2) return cut.take(end + 1).trimEnd()
        // Not in the middle of a word, unless that word is most of what there is.
        val word = if (text[cut.length].isWhitespace()) cut.length else cut.indexOfLast { it.isWhitespace() }
        val words = if (word >= cut.length * 2 / 3) cut.take(word) else cut
        return words.trimEnd { it.isWhitespace() || it in ",:(-–" } + "…"
    }

    private fun skill(gift: String) = if (gift.isBlank()) "" else " You are especially good at: ${gift.trim()}."

    private fun tongue(text: String) = language(text)?.let { " Write in $it." } ?: " Write in the language of the task."

    /** The end of a sentence that asks for something. A small model keeps to what it has read last. */
    private fun inTongue(text: String) = language(text)?.let { ", in $it." } ?: "."

    /**
     * The language of [text] where its letters leave no doubt about it. Small models answer in English
     * unless they are told the language by name.
     */
    fun language(text: String): String? {
        val counts = HashMap<String, Int>()
        var letters = 0
        text.forEach { char ->
            if (!char.isLetter()) return@forEach
            letters++
            val script = when (Character.UnicodeScript.of(char.code)) {
                Character.UnicodeScript.GREEK -> "Greek"
                Character.UnicodeScript.CYRILLIC -> null
                Character.UnicodeScript.HEBREW -> "Hebrew"
                Character.UnicodeScript.HANGUL -> "Korean"
                Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> "Japanese"
                Character.UnicodeScript.THAI -> "Thai"
                Character.UnicodeScript.HAN -> "Chinese"
                else -> null
            } ?: return@forEach
            counts[script] = (counts[script] ?: 0) + 1
        }
        // Japanese is written with the characters of Chinese and some of its own.
        if ((counts["Japanese"] ?: 0) > 0) counts["Japanese"] = counts.getValue("Japanese") + (counts.remove("Chinese") ?: 0)
        val (language, count) = counts.maxByOrNull { it.value } ?: return null
        return language.takeIf { count * 2 > letters }
    }
}
