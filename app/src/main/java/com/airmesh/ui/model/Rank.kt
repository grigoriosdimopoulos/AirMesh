package com.airmesh.ui.model

/** Titles for busy messengers. Carrying a message for somebody else counts twice. */
data class Rank(
    val level: Int,
    /** Progress towards the next title from 0 to 1. */
    val progress: Float,
    /** Points that are missing, or 0 at the top. */
    val missing: Int,
) {
    companion object {
        private val steps = listOf(0, 10, 50, 200, 600, 1500)

        fun of(sent: Int, carried: Int): Rank {
            val points = sent + 2 * carried
            val level = steps.indexOfLast { points >= it }
            val next = steps.getOrNull(level + 1) ?: return Rank(level, 1f, 0)
            return Rank(level, (points - steps[level]) / (next - steps[level]).toFloat(), next - points)
        }
    }
}
