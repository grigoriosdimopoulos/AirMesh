package com.airmesh.agents

/** A piece of a question. The ones that [mayShrink] are cut when the whole does not fit into the model. */
class Passage(val text: String, val mayShrink: Boolean = false)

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
}

/** A question of the same kind as the real one, with an answer as it should be. */
class Example(val question: String, val answer: String)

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
    val example: Example? = null,
) {
    val text: String get() = question.joinToString("") { it.text }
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
