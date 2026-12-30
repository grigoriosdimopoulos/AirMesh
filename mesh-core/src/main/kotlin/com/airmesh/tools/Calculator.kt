package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.Tool
import com.airmesh.agents.ToolException
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/**
 * Computes. A model of a billion parameters gets 17 times 23 right and 2,450 times 0.18 wrong, and
 * says both the same way.
 */
class Calculator : Tool {
    override val name = "calculator"
    override val about = "computes exactly. Give the calculation in numbers."
    override val shown = listOf("How much is 18% of 2,450?" to "2450 * 0.18", "Πόσο κάνει 349 επί 12;" to "349 * 12")

    /**
     * A calculation takes two numbers, or one and a sign of what to do with it. One number alone is a
     * day, a year or the third part of a plan. And the few sums that are written in words, a model gets
     * right by itself.
     */
    override fun suits(task: String): Boolean {
        val numbers = number.findAll(task).count()
        return numbers >= 2 || (numbers == 1 && task.any { it in SIGNS })
    }

    /** The sum alone, as the model wrote it. What it thought comes of it is not asked for, and nobody gets to read it again. */
    override fun asked(input: String): String = sum(input)

    /** A sum with what comes of it says all that the sum says. */
    override fun noted(input: String, found: String): String = if (found.length <= Deed.MAX_INPUT) found else input

    override suspend fun use(input: String): String {
        val sum = written(input)
        if (sum.none { it.isDigit() } || sum.length > LONGEST) throw ToolException(Deed.Outcome.REFUSED, HOW)
        val value = try {
            Sum(sum).value()
        } catch (e: ArithmeticException) {
            throw ToolException(Deed.Outcome.REFUSED, "This cannot be computed: ${e.message ?: "there is no such number"}.")
        } catch (e: NumberFormatException) {
            throw ToolException(Deed.Outcome.REFUSED, HOW)
        } catch (e: IllegalArgumentException) {
            throw ToolException(Deed.Outcome.REFUSED, e.message ?: HOW)
        }
        return "$sum = ${shown(value)}"
    }

    companion object {
        private const val HOW = "Give only numbers and signs, like 2450 * 0.18."

        /** Nobody asks for more, and nothing that is this short keeps a phone busy. */
        private const val LONGEST = 300
        private const val DEEPEST = 40

        /** Every digit of what has up to this many of them, and the first ones of what has no end, like a third. */
        private const val MOST_DIGITS = 60
        private val EXACT = MathContext(MOST_DIGITS, RoundingMode.HALF_EVEN)
        private const val SHOWN_DIGITS = 12

        /** A number as people write it, with whatever sets its thousands and its fractions apart: 1.350 and 26,2 are one each. */
        private val number = Regex("[0-9]+(?:[.,][0-9]+)*")

        /** What says next to one number alone that something is to be computed with it. */
        private const val SIGNS = "%√^!²³"

        private val words = listOf(
            wholeWords("to the power of|raised to|εις την|υψωμένο στην?") to "^",
            wholeWords("squared|στο τετράγωνο|στο τετραγωνο") to "^2",
            wholeWords("cubed|στον κύβο|στον κυβο") to "^3",
            wholeWords("(?:the )?(?:square root of|τετραγωνική ρίζα του|τετραγωνική ρίζα|ρίζα του|ρίζα)") to "sqrt",
            wholeWords("multiplied by|times|επί|επι|φορές") to "*",
            wholeWords("divided by|over|δια|διά") to "/",
            wholeWords("plus|συν") to "+",
            wholeWords("minus|πλην|μείον|μειον") to "-",
            wholeWords("percent|τοις εκατό|τοις εκατο") to "%",
            wholeWords("of|του|της|από") to "*",
        )

        // Digits are named one by one here: what else counts as one is something that phones and the machines of the tests do not agree on.
        private val grouped = Regex("(?<![0-9.,])[0-9]{1,3}(,[0-9]{3})+(?![0-9,])")
        private val european = Regex("(?<![0-9.,])[0-9]{1,3}(\\.[0-9]{3})+,[0-9]+(?![0-9.,])")
        private val comma = Regex("(?<=[0-9]),(?=[0-9])")
        private val between = Regex("(?<=[0-9)])\\s*[x×·∙⋅]\\s*(?=[0-9(])")
        private val word = Regex("\\p{L}[\\p{L}\\p{Nd}]*")

        /** The e in 3e6, which is no word. */
        private val power = Regex("(?<=[0-9])e(?=[+-]?[0-9])")
        private val known = setOf("sqrt", "cbrt", "abs", "round", "floor", "ceil", "min", "max", "ln", "log", "log10", "log2", "exp", "pi", "π", "e", "mod")

        /** What stands between a sum and what comes of it, in signs and in words. */
        private val same = Regex("[=≈≃≅→]")
        private val said = wholeWords("equals|is|are|makes|gives|ίσον|ισούται με|ισούται|κάνει|κάνουν|είναι")

        /** What there is to do with numbers, besides the signs for it. */
        private val doing = setOf("sqrt", "cbrt", "abs", "round", "floor", "ceil", "min", "max", "ln", "log", "log10", "log2", "exp", "mod")
        private const val DOES = "+-*/:^%!√("

        /**
         * The sum in what a model wrote. Asked for a sum, a model likes to add what it thinks comes of
         * it, "17 * 23 = 456", or to say all of it as a sentence, "17 times 23 is 456". The calculator is
         * asked because that is not to be believed: only the side that has something to compute counts.
         */
        internal fun sum(input: String): String {
            val sides = input.split(same).flatMap { it.split(said) }.map { it.trim() }.filter { it.isNotEmpty() }
            fun computes(side: String): Boolean = signs(side).let { signs ->
                signs.any { it in '0'..'9' } && (signs.any { it in DOES } || signs.split(' ').any { it in doing })
            }
            return sides.firstOrNull(::computes) ?: sides.firstOrNull { side -> side.any { it in '0'..'9' } } ?: input.trim()
        }

        /** What a model wrote, as the signs that a sum is written in. */
        internal fun written(input: String): String = signs(sum(input))

        private fun signs(sum: String): String {
            var text = sum.trim().lowercase()
            words.forEach { (word, sign) -> text = word.replace(text, " $sign ") }
            text = between.replace(text, " * ").replace('÷', '/').replace('−', '-').replace('–', '-').replace("**", "^")
            // 1.234,56 as it is written in Greece, 2,450 as it is written in America, and 2,5 for two and a half.
            text = european.replace(text) { it.value.replace(".", "").replace(',', '.') }
            text = grouped.replace(text) { it.value.replace(",", "") }
            text = comma.replace(text, ".")
            // What money and measures are written with says nothing about how much it is, and neither does "how much is".
            text = text.filter { it !in "€$£?" }.trimEnd(';', '.', ' ')
            text = word.replace(power.replace(text, "\u0001")) { if (it.value in known) it.value else " " }.replace('\u0001', 'e')
            return text.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
        }

        /** [value] as people write numbers: all of it when it is whole, and as much of it as makes sense otherwise. */
        internal fun shown(value: BigDecimal): String {
            val whole = value.stripTrailingZeros()
            if (whole.scale() <= 0 && whole.precision() - whole.scale() <= MOST_DIGITS) return whole.toBigInteger().toString()
            val rounded = value.round(MathContext(SHOWN_DIGITS, RoundingMode.HALF_EVEN)).stripTrailingZeros()
            val digits = rounded.precision() - rounded.scale()
            return if (digits > MOST_DIGITS || digits < -12) rounded.toString() else rounded.toPlainString()
        }
    }

    /** One number that may be a share of a hundred, as in "2450 + 18%". */
    private class Amount(val value: BigDecimal, val percent: Boolean = false) {
        val real: BigDecimal get() = if (percent) value.divide(HUNDRED, EXACT) else value
    }

    private class Sum(private val text: String) {
        private var at = 0
        private var depth = 0

        /** One thing inside another, as brackets and signs in front of signs are. */
        private inline fun <T> inside(block: () -> T): T {
            if (++depth > DEEPEST) throw IllegalArgumentException(HOW)
            return block().also { depth-- }
        }

        fun value(): BigDecimal {
            val value = sum().real
            space()
            if (at != text.length) throw IllegalArgumentException(HOW)
            return value
        }

        private fun space() {
            while (at < text.length && text[at] == ' ') at++
        }

        private fun peek(): Char? {
            space()
            return text.getOrNull(at)
        }

        private fun sum(): Amount {
            var left = product()
            while (true) {
                val sign = peek()
                if (sign != '+' && sign != '-') return left
                at++
                val right = product()
                // "2450 + 18%" is what it is with 18 percent of itself on top.
                val add = if (right.percent && !left.percent) left.value.multiply(right.real, EXACT) else right.real
                left = Amount(if (sign == '+') left.real.add(add, EXACT) else left.real.subtract(add, EXACT))
            }
        }

        private fun product(): Amount {
            var left = power()
            while (true) {
                val sign = peek()
                when {
                    sign == '*' || sign == '/' || sign == ':' -> {
                        at++
                        val right = power().real
                        if (sign != '*' && right.signum() == 0) throw ArithmeticException("nothing can be divided by zero")
                        left = Amount(if (sign == '*') left.real.multiply(right, EXACT) else left.real.divide(right, EXACT))
                    }
                    text.startsWith("mod ", at) -> {
                        at += 3
                        val right = power().real
                        if (right.signum() == 0) throw ArithmeticException("nothing can be divided by zero")
                        left = Amount(left.real.remainder(right, EXACT))
                    }
                    // "2(3 + 4)" and "2 pi".
                    sign == '(' || (sign != null && sign.isLetter()) || sign == '√' -> left = Amount(left.real.multiply(power().real, EXACT))
                    else -> return left
                }
            }
        }

        private fun power(): Amount {
            val base = signed()
            if (peek() != '^') return base
            at++
            return Amount(raised(base.real, inside { power() }.real))
        }

        private fun signed(): Amount = when (peek()) {
            '-' -> {
                at++
                inside { signed() }.let { Amount(it.value.negate(), it.percent) }
            }
            '+' -> {
                at++
                inside { signed() }
            }
            else -> marked()
        }

        private fun marked(): Amount {
            var amount = Amount(single())
            while (true) {
                when (peek()) {
                    '%' -> {
                        at++
                        amount = Amount(amount.real, percent = true)
                    }
                    '!' -> {
                        at++
                        amount = Amount(factorial(amount.real))
                    }
                    else -> return amount
                }
            }
        }

        private fun single(): BigDecimal {
            val char = peek() ?: throw IllegalArgumentException(HOW)
            return when {
                char == '(' -> {
                    at++
                    val inside = inside { sum() }.real
                    if (peek() != ')') throw IllegalArgumentException("A bracket is not closed.")
                    at++
                    inside
                }
                char == '√' -> {
                    at++
                    root(signed().real)
                }
                char.isDigit() || char == '.' -> number()
                char.isLetter() -> named()
                else -> throw IllegalArgumentException(HOW)
            }
        }

        private fun number(): BigDecimal {
            val start = at
            while (at < text.length && (text[at].isDigit() || text[at] == '.')) at++
            // A million as 1e6, but not the e of a word that follows a number.
            if (at < text.length && text[at] == 'e' && text.getOrNull(at + 1)?.let { it.isDigit() || ((it == '-' || it == '+') && text.getOrNull(at + 2)?.isDigit() == true) } == true) {
                at += 2
                while (at < text.length && text[at].isDigit()) at++
            }
            val number = BigDecimal(text.substring(start, at))
            if (number.precision() - number.scale() > 60) throw ArithmeticException("the number is too big")
            return number
        }

        private fun named(): BigDecimal {
            val start = at
            while (at < text.length && (text[at].isLetter() || (at > start && text[at].isDigit()))) at++
            val name = text.substring(start, at)
            when (name) {
                "pi", "π" -> return BigDecimal(Math.PI)
                "e" -> return BigDecimal(Math.E)
            }
            if (peek() != '(') {
                // "sqrt 2" as people say it.
                if (name == "sqrt") return root(signed().real)
                throw IllegalArgumentException(HOW)
            }
            at++
            val given = ArrayList<BigDecimal>()
            given += inside { sum() }.real
            while (peek() == ',' || peek() == ';') {
                at++
                given += inside { sum() }.real
            }
            if (peek() != ')') throw IllegalArgumentException("A bracket is not closed.")
            at++
            val first = given.first()
            return when (name) {
                "sqrt" -> root(first)
                "cbrt" -> BigDecimal(Math.cbrt(first.toDouble()))
                "abs" -> first.abs()
                "round" -> first.setScale(given.getOrNull(1)?.toInt()?.coerceIn(0, 12) ?: 0, RoundingMode.HALF_UP)
                "floor" -> first.setScale(0, RoundingMode.FLOOR)
                "ceil" -> first.setScale(0, RoundingMode.CEILING)
                "min" -> given.min()
                "max" -> given.max()
                "ln" -> finite(Math.log(first.toDouble()))
                "log", "log10" -> finite(Math.log10(first.toDouble()))
                "log2" -> finite(Math.log(first.toDouble()) / Math.log(2.0))
                "exp" -> finite(Math.exp(first.toDouble()))
                else -> throw IllegalArgumentException(HOW)
            }
        }

        private fun finite(value: Double): BigDecimal {
            if (value.isInfinite()) throw ArithmeticException("the number is too big")
            if (value.isNaN()) throw ArithmeticException("there is no such number")
            return BigDecimal(value).round(MathContext(15))
        }

        private fun root(of: BigDecimal): BigDecimal {
            if (of.signum() < 0) throw ArithmeticException("a number below zero has no square root")
            val near = BigDecimal(Math.sqrt(of.toDouble())).round(MathContext(15))
            // The root of 144 is 12 and not 12.000000000000002.
            val whole = near.setScale(0, RoundingMode.HALF_EVEN)
            return if (whole.multiply(whole).compareTo(of) == 0) whole else near
        }

        private fun raised(base: BigDecimal, to: BigDecimal): BigDecimal {
            val whole = to.stripTrailingZeros().takeIf { it.scale() <= 0 }?.toBigIntegerExact()
            if (whole != null && whole.abs() <= BigInteger.valueOf(9_999)) {
                if (base.signum() == 0 && whole.signum() < 0) throw ArithmeticException("nothing can be divided by zero")
                // How many digits come of it, before the phone is busy with them for a minute.
                val digits = (base.abs().toDouble().takeIf { it > 0 }?.let { Math.log10(it) } ?: 0.0) * whole.toDouble()
                if (Math.abs(digits) > 5_000) throw ArithmeticException("the number is too big")
                // Whole numbers to every digit: two to the power of a hundred has thirty-one of them.
                return if (whole.signum() >= 0 && Math.abs(digits) <= MOST_DIGITS) base.pow(whole.toInt()) else base.pow(whole.toInt(), EXACT)
            }
            return finite(Math.pow(base.toDouble(), to.toDouble()))
        }

        private fun factorial(of: BigDecimal): BigDecimal {
            val count = of.stripTrailingZeros().takeIf { it.scale() <= 0 && it.signum() >= 0 }?.toBigIntegerExact()?.takeIf { it <= BigInteger.valueOf(200) }
                ?: throw ArithmeticException("only whole numbers up to 200 have a factorial here")
            var product = BigInteger.ONE
            for (factor in 2..count.toInt()) product = product.multiply(BigInteger.valueOf(factor.toLong()))
            return BigDecimal(product)
        }
    }
}

private val HUNDRED = BigDecimal(100)
