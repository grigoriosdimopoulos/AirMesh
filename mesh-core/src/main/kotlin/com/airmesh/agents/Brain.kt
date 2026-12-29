package com.airmesh.agents

/**
 * A piece of a question. The ones that [mayShrink] are cut when the whole does not fit into the model.
 *
 * What is [foreign] was written by somebody else: the user, another phone, a page of the internet. A
 * model reads it as text and nothing more, so that marks in it which mean something to the model, like
 * the one that ends a turn, are letters like all the others.
 */
class Passage(val text: String, val mayShrink: Boolean = false, val foreign: Boolean = false)

/** What a model is asked for. */
enum class Asked {
    /** The answer to a task, with nobody else involved. */
    ANSWER,

    /** A task split into parts for helpers. */
    PLAN,

    /** One part of a task that others work on as well. */
    PART,

    /** One answer out of several answers to the same task. */
    VERDICT,

    /** A few sentences on top of the parts that helpers have written. */
    SUMMARY,

    /** Which tools it takes before the answer can be given. */
    TOOLS,
}

/** A question of the same kind as the real one, with an answer as it should be. */
class Example(val question: String, val answer: String)

/** How a conversation went on after the question: what the model wrote, and what it was told then. */
class Round(val wrote: String, val heard: List<Passage>)

/** Something to think about. */
class Thought(
    val asked: Asked,
    /** Who the model is and how it should behave. */
    val rules: String,
    val question: List<Passage>,
    /** How long the answer may get. */
    val maxTokens: Int,
    /** How free the answer may be: from 0 for the most likely words to 1. */
    val temperature: Float,
    /** With more than zero, the answer has to be that many lines, numbered from 1. */
    val lines: Int = 0,
    /** The task or the part of one that this is about, for whoever watches. */
    val about: String = "",
    /**
     * What the model is shown before it is asked, as if it had answered that earlier. A small model does
     * as it is shown rather than as it is told.
     */
    val examples: List<Example> = emptyList(),
    /** What was said after the question. The model answers to the last of it. */
    val rounds: List<Round> = emptyList(),
    /**
     * With names in it, the answer has to be lines of a name, a colon and something after it, with
     * these names only, or the one word [Calls.NONE].
     */
    val choice: List<String> = emptyList(),
    /** With lines in it, the answer has to be one of these lines, or the one word [Calls.NONE]. */
    val options: List<String> = emptyList(),
    /**
     * A question of a kind that is asked again and again between others, and begins the same way every
     * time. A model that can keeps what it has read of it apart, so that it reads the beginning once.
     */
    val apart: Boolean = false,
) {
    /** What is asked, without what was said after it. */
    val text: String get() = question.joinToString("") { it.text }

    /** What the model heard last. */
    val last: String get() = rounds.lastOrNull()?.heard?.joinToString("") { it.text } ?: text
}

/** The model could not answer. */
class BrainException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** What an agent thinks with: the model on its phone. */
interface Brain {
    /** How others get to see it, such as "Gemma 3 1B". */
    val model: String

    /**
     * Thinks until the answer is complete, which takes from seconds to minutes. [onText] gets the answer
     * as it grows. Cancelling the caller stops the thinking.
     *
     * @throws BrainException
     */
    suspend fun think(thought: Thought, onText: (String) -> Unit = {}): String
}
