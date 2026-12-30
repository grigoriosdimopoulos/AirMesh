package com.airmesh.tools

import java.math.BigDecimal

/**
 * The numbers of a task, as whoever wrote it means them.
 *
 * In Greek a dot sets thousands apart and a comma what is left of the whole, in English it is the
 * other way round. Models have learnt sums in English: 2,350 kilos in a Greek task become 2350 of
 * them, and 2.350 euros become two and a bit. What a number is worth is nothing to be left to a
 * model when the number stands in the task.
 */
internal object Figures {
    /** A number as people write it, with whatever sets its thousands and its fractions apart: 1.350 and 26,2 are one each. */
    val number = Regex("[0-9]+(?:[.,][0-9]+)*")

    /** One letter alone is a sign that every language uses: π. */
    private val greekWord = Regex("[\u0370-\u03FF\u1F00-\u1FFF]{2,}")

    /** The point in a number that is written the way a calculator writes: 71.56. */
    private val point = Regex("(?<=[0-9])\\.(?=[0-9])")

    /** Whether [text] is written by somebody who writes numbers the Greek way. */
    fun greek(text: String): Boolean = greekWord.containsMatchIn(text)

    /**
     * What a calculator wrote, [computed], with its numbers the way they are written in the language of
     * [task]: 71,56 in Greek. A calculator sets no thousands apart, so that nothing else changes.
     */
    fun written(computed: String, task: String): String = if (greek(task)) point.replace(computed, ",") else computed

    /**
     * What [written] is worth to somebody who writes [greek], or English. Most numbers can only be
     * read in one way, and are, whoever writes them. Null for what looks like a number and is none,
     * like a date.
     */
    fun worth(written: String, greek: Boolean): BigDecimal? {
        val marks = written.filter { it == '.' || it == ',' }
        if (marks.isEmpty()) return BigDecimal(written)
        val groups = written.split('.', ',')

        /** Whether the first [count] groups can be thousands. Nobody writes 0,125 for a hundred and twenty-five. */
        fun thousands(count: Int) = groups[0].length <= 3 && groups[0][0] != '0' && (1 until count).all { groups[it].length == 3 }
        val whole = groups.dropLast(1).joinToString("")
        val before = marks.dropLast(1).toSet()
        return when {
            marks.length == 1 && thousands(2) && marks[0] == (if (greek) '.' else ',') -> BigDecimal(whole + groups[1])
            marks.length == 1 -> BigDecimal("$whole.${groups[1]}")
            // 1.234.567
            before == setOf(marks.last()) -> if (thousands(groups.size)) BigDecimal(whole + groups.last()) else null
            // 1.234,56 and 1,234.56
            before.size == 1 && thousands(groups.size - 1) -> BigDecimal("$whole.${groups.last()}")
            else -> null
        }
    }

    /**
     * [sum] with those of its numbers that stand in [task] as the task means them. Which ones they are
     * shows in their digits, because marks are what a model loses or takes for something else. A
     * number that is worth the same as one in the task is left alone, and so is what the task does not
     * have: what a model came up with by itself, like the twelve months of a year.
     *
     * What was said first counts most: a part of a task is what a model made of what a person wrote.
     */
    fun meant(sum: String, task: String): String {
        val stands = task.lines().flatMap { line ->
            val greek = greek(if (line.any { it.isLetter() }) line else task)
            number.findAll(line).map { it.value }.map { it to worth(it, greek) }
        }.distinctBy { (written, _) -> written.replace(',', '.') }
        fun MatchResult.stands() = worth(value, greek = false)?.let { worth -> stands.any { it.second?.compareTo(worth) == 0 } } ?: false
        val right = number.findAll(sum).filter { it.stands() }.map { worth(it.value, greek = false)!! }.toList()
        val lost = stands.filter { (_, worth) -> worth != null && right.none { it.compareTo(worth) == 0 } }
        if (lost.isEmpty()) return sum
        return number.replace(sum) { found ->
            // The 10 of log10 is none.
            val name = found.range.first > 0 && sum[found.range.first - 1].isLetter()
            val meant = if (name || found.stands()) null else lost.firstOrNull { digits(it.first) == digits(found.value) }?.second
            // With every digit that the task has: 2,350 kilos are 2.350 of them, and nobody has to look twice.
            meant?.toPlainString() ?: found.value
        }
    }

    private fun digits(written: String) = written.filter { it in '0'..'9' }
}
