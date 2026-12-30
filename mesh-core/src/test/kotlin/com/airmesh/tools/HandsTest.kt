package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.ToolException
import kotlinx.coroutines.runBlocking
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The tools of an agent, with an internet that says what a test wants it to say. */
class HandsTest {
    private fun use(tool: com.airmesh.agents.Tool, input: String): String = runBlocking { tool.use(input) }

    private fun refused(tool: com.airmesh.agents.Tool, input: String): ToolException =
        assertFailsWith<ToolException> { runBlocking { tool.use(input) } }

    // Calculator --------------------------------------------------------------------------------

    @Test
    fun `the calculator computes what a model writes`() {
        val calculator = Calculator()
        assertEquals("17 * 23 = 391", use(calculator, "17 * 23"))
        assertEquals("2450 * 0.18 = 441", use(calculator, "2450 * 0.18"))
        assertEquals("18% * 2450 = 441", use(calculator, "18% of 2,450"))
        val sums = listOf(
            "18% του 2450" to "441",
            "2450 + 18%" to "2891",
            "2450 - 18%" to "2009",
            "50% + 25%" to "0.75",
            "17 επί 23" to "391",
            "Πόσο κάνει 17 x 23;" to "391",
            "17×23 = ?" to "391",
            "10 δια 2" to "5",
            "2 + 3 * 4" to "14",
            "(2 + 3) * 4" to "20",
            "-2 * 3" to "-6",
            // Powers are computed from the right.
            "2 ^ 3 ^ 2" to "512",
            "2 ** 10" to "1024",
            "5 squared" to "25",
            "sqrt(144)" to "12",
            "the square root of 144" to "12",
            "√2" to "1.41421356237",
            "1 / 3" to "0.333333333333",
            // Not 0.09999999999999998.
            "0.3 - 0.2" to "0.1",
            // As it is written in Greece.
            "1.234,56" to "1234.56",
            "2,5 * 1,5" to "3.75",
            "1,234,567" to "1234567",
            "3e6" to "3000000",
            "1.5e-3 * 2" to "0.003",
            "5!" to "120",
            "7 mod 3" to "1",
            "2(3 + 4)" to "14",
            "2 pi" to "6.28318530718",
            "max(1, 3, 2)" to "3",
            "round(3.14159, 2)" to "3.14",
            "100 € + 50 €" to "150",
            "what is 12.5% of 80?" to "10",
            // Every digit of it.
            "2^100" to "1267650600228229401496703205376",
            "2^100 * 3" to "3802951800684688204490109616128",
            "100!" to "9.33262154439E+157",
            "2 ^ -2" to "0.25",
            "1 / 1e20" to "1E-20",
            // A model adds what it thinks comes of it, which is what nobody asked it for.
            "17 * 23 = 456" to "391",
            "17 times 23 is 456" to "391",
            "17 επί 23 κάνει 456" to "391",
            "Το 15% του 80 είναι 14" to "12",
            "10 / 4 ≈ 2.4" to "2.5",
            "x = 17 * 23" to "391",
            "391 = 17 * 23" to "391",
            "the result is 5 + 3" to "8",
            "2 + 2 = 2 * 3" to "4",
            "3 - 8 = -5" to "-5",
            "sqrt(144) = 13" to "12",
        )
        assertEquals(emptyList(), sums.map { (asked, expected) -> Triple(asked, expected, runCatching { use(calculator, asked).substringAfter(" = ") }.getOrElse { it.toString() }) }.filter { it.second != it.third })
    }

    @Test
    fun `of what a model wrote, the calculator takes the sum and not what the model thinks comes of it`() {
        val calculator = Calculator()
        listOf(
            "17 * 23 = 456" to "17 * 23",
            "17 * 23" to "17 * 23",
            // In signs, whatever it was written in.
            " 17 times 23 is 456. " to "17 * 23",
            "Το 17% του 2350 είναι 400" to "17% * 2350",
            "Πόσο κάνει 349 επί 12;" to "349 * 12",
            "x = 17 * 23" to "17 * 23",
            "10 / 4 ≈ 2.4" to "10 / 4",
            // A number with nothing to do is no sum, and neither is anything without a number.
            "= 5" to "",
            "2500" to "",
            "450 λεπτά σε ώρες" to "",
            "how much is the fish" to "",
            "" to "",
        ).forEach { (wrote, sum) ->
            assertEquals(sum, calculator.asked(wrote, "How much is it?"), wrote)
            assertEquals(sum, calculator.asked(calculator.asked(wrote, ""), ""), "Twice is the same as once: $wrote")
        }
        // What is noted of it is the sum with what comes of it, as long as it can be read at a glance.
        assertEquals("17 * 23 = 391", calculator.noted("17 * 23", use(calculator, "17 * 23")))
        val long = (1..60).joinToString(" + ")
        assertEquals(long, calculator.noted(long, use(calculator, long)))
    }

    @Test
    fun `a number is worth what whoever wrote it means`() {
        // As it is written, in Greek, in English.
        listOf(
            Triple("2350", "2350", "2350"),
            Triple("2.350", "2350", "2.350"),
            Triple("2,350", "2.350", "2350"),
            Triple("12.500", "12500", "12.500"),
            Triple("1.234,50", "1234.50", "1234.50"),
            Triple("1,234.50", "1234.50", "1234.50"),
            Triple("1.000.000", "1000000", "1000000"),
            Triple("1,000,000", "1000000", "1000000"),
            Triple("1.234.567,8", "1234567.8", "1234567.8"),
            // Only thousands come in threes, and none of them begin with nothing.
            Triple("2,5", "2.5", "2.5"),
            Triple("2.5", "2.5", "2.5"),
            Triple("89,90", "89.90", "89.90"),
            Triple("3.14159", "3.14159", "3.14159"),
            Triple("0,125", "0.125", "0.125"),
            Triple("0.125", "0.125", "0.125"),
            Triple("1234.500", "1234.500", "1234.500"),
        ).forEach { (written, greek, english) ->
            assertEquals(greek, Figures.worth(written, greek = true)?.toPlainString(), "$written in Greek")
            assertEquals(english, Figures.worth(written, greek = false)?.toPlainString(), "$written in English")
        }
        listOf("30.12.2026", "1.2.3", "1,2,3", "12.34.567", "1.234,567.8", "0.123.456").forEach { written ->
            assertNull(Figures.worth(written, greek = true), written)
            assertNull(Figures.worth(written, greek = false), written)
        }
    }

    @Test
    fun `the numbers of a sum mean what they mean in the task`() {
        val calculator = Calculator()
        // The task, what a model wrote, and what the calculator is asked for.
        listOf(
            // The marks got lost, stayed as they were, or became those of another language. It is the same number,
            // and it keeps every digit that the task has.
            Triple("Πόσο κάνουν 2,350 κιλά επί 8 ευρώ το κιλό;", "2350 * 8", "2.350 * 8"),
            Triple("Πόσο κάνουν 2,350 κιλά επί 8 ευρώ το κιλό;", "2,350 * 8", "2.350 * 8"),
            Triple("Πόσο κάνουν 2,350 κιλά επί 8 ευρώ το κιλό;", "2.350 * 8", "2.350 * 8"),
            Triple("Έβαλα 40 λίτρα βενζίνη με 1,789 το λίτρο. Πόσα έδωσα;", "40 * 1789", "40 * 1.789"),
            Triple("Πόσο είναι το 17% του 2.350;", "2.350 * 0.17", "2350 * 0.17"),
            Triple("Πόσο είναι το 17% του 2.350;", "2,350 * 0.17", "2350 * 0.17"),
            Triple("Πόσο είναι το 17% του 2.350;", "2350 * 17%", "2350 * 17%"),
            Triple("Πόσο κάνει η ρίζα του 1.764;", "sqrt(1.764)", "sqrt(1764)"),
            Triple("Πόσα είναι 1.234,50 + 765,50;", "1.234,50 + 76550", "1234.50 + 765.50"),
            Triple("Μοίρασε 1.000.000 ευρώ σε 8 άτομα", "1.000.000 / 8", "1000000 / 8"),
            Triple("Πόσο κάνει 0,125 επί 8;", "0125 * 8", "0.125 * 8"),
            Triple("Το ρεύμα ήρθε 186,30 για 2 μήνες", "186.30 / 2", "186.30 / 2"),
            Triple("What is 15% of 1,240?", "1.240 * 0.15", "1240 * 0.15"),
            Triple("What is 1.125 times 8?", "1125 * 8", "1.125 * 8"),
            // Twice the same number, and all of a longer sum.
            Triple("Πόσο κάνει 1,789 επί 40 και 1,789 επί 50;", "1789 * 40 + 1789 * 50", "1.789 * 40 + 1.789 * 50"),
            // What the task does not have, the model came up with, and it writes that as in English.
            Triple("Αν πληρώνω 1.450 ευρώ τον μήνα, πόσα είναι τον χρόνο;", "1.450 * 12", "1450 * 12"),
            Triple("Αύξηση 12,5% σε 1.600 ευρώ", "1600 * 1.125", "1600 * 1.125"),
            // Fifteen in words has the digits of 1,5, which the sum has already.
            Triple("Δεκαπέντε κιλά προς 1,5 ευρώ", "15 * 1.5", "15 * 1.5"),
            Triple("15 κιλά προς 1,5 ευρώ", "15 * 1.5", "15 * 1.5"),
            // The 10 of the logarithm is not the 1,0 of the task.
            Triple("Ο λογάριθμος του 1,0 συν 5", "log10(5) + 5", "log10(5) + 5"),
            // A name of another alphabet makes no other language, and one letter that everybody uses makes no Greek.
            Triple("iPhone 15 Pro Max προς 1.250 ευρώ, επί 2", "1.250 * 2", "1250 * 2"),
            Triple("π times 2,350", "pi * 2,350", "pi * 2350"),
            // Whoever wrote the task counts more than what a model made of it.
            Triple("Πόσο είναι το 17% του 2.350;\nCalculate 17% of 2.350", "2.350 * 0.17", "2350 * 0.17"),
            Triple("Πόσο είναι το 17% του 2.350;\nCalculate 17% of 2,350", "2350 * 0.17", "2350 * 0.17"),
            // A date is no number, and a line without words is written like the others.
            Triple("Από 30.12.2026 και 7 μέρες", "30 + 7", "30 + 7"),
            Triple("Πρόσθεσε αυτά:\n1.250\n3.400", "1.250 + 3.400", "1250 + 3400"),
        ).forEach { (task, wrote, asked) ->
            assertEquals(asked, calculator.asked(wrote, task), "\"$wrote\" for \"$task\"")
            assertEquals(asked, calculator.asked(asked, task), "Twice is the same as once: $wrote")
        }
        // And it comes to what it should.
        assertEquals("2.350 * 8 = 18.8", use(calculator, calculator.asked("2350 * 8", "Πόσο κάνουν 2,350 κιλά επί 8 ευρώ το κιλό;")))
        assertEquals("1000000 / 8 = 125000", use(calculator, calculator.asked("1.000.000 / 8", "Μοίρασε 1.000.000 ευρώ σε 8 άτομα")))
        assertEquals("0.125 * 8 = 1", use(calculator, "0,125 * 8"))
    }

    @Test
    fun `a sum is written the way the task writes its numbers`() {
        val calculator = Calculator()
        val fuel = "Έβαλα 40 λίτρα βενζίνη με 1,789 το λίτρο. Πόσα έδωσα;"
        assertEquals("40 * 1,789", calculator.put("40 * 1.789", fuel))
        assertEquals("40 * 1,789 = 71,56", calculator.put("40 * 1.789 = 71.56", fuel))
        assertEquals("40 * 1.789 = 71.56", calculator.put("40 * 1.789 = 71.56", "I got 40 liters at 1.789 each. How much did I pay?"))
        // A calculator sets no thousands apart, so there is nothing to take for something else.
        assertEquals("1450 * 12 = 17400", calculator.put("1450 * 12 = 17400", "Αν πληρώνω 1.450 ευρώ τον μήνα, πόσα είναι τον χρόνο;"))
        assertEquals("(22,5 / 340) * 100 = 6,61764705882", calculator.put("(22.5 / 340) * 100 = 6.61764705882", "Έκανα 340 χιλιόμετρα με 22,5 λίτρα."))
        // Only what stands between two digits is a part of a number.
        assertEquals("This cannot be computed: there is no such number.", calculator.put("This cannot be computed: there is no such number.", "Πόσο κάνει 1 διά 0;"))
        assertEquals("Give only numbers and signs, like 2450 * 0,18.", calculator.put("Give only numbers and signs, like 2450 * 0.18.", "Πόσο κάνει 1 διά 0;"))
        // Every other tool says what it found as it found it.
        assertEquals("3.5 °C", Weather(CannedWeb()).put("3.5 °C", fuel))
    }

    @Test
    fun `a result with no end is told as people say it`() {
        listOf(
            "6.61764705882" to "about 6.62",
            "6,61764705882" to "about 6,62",
            "120,833333333" to "about 120,83",
            "-0.333333333333" to "about -0.333",
            "0,000123456789" to "about 0,000123",
            // And what comes to a round number that way is said as one.
            "0.99999999" to "about 1",
            "2.50000001" to "about 2.5",
            // What is short enough is said as it is.
            "93,15" to "93,15",
            "42164.708" to "42164.708",
            "0.0625" to "0.0625",
            "17400" to "17400",
            "1.07150860719E+301" to "1.07150860719E+301",
            "" to "",
        ).forEach { (result, said) -> assertEquals(said, com.airmesh.agents.Errand.said(result), result) }
    }

    @Test
    fun `whether an answer says what was computed is read the way the task writes its numbers`() {
        val calculator = Calculator()
        // The task, what was computed, and answers that say it and that do not.
        fun check(task: String, found: String, says: List<String>, not: List<String>) {
            says.forEach { assertTrue(calculator.says(it, found, task), "\"$it\" says \"$found\"") }
            not.forEach { assertFalse(calculator.says(it, found, task), "\"$it\" does not say \"$found\"") }
        }
        check(
            "Το ρεύμα ήρθε 186,30 για 2 μήνες. Πόσο είναι ο μήνας;", "186,30 / 2 = 93,15",
            // As it is, as a calculator writes, and as much of it as somebody cares to say.
            says = listOf("Ο μήνας βγαίνει 93,15 ευρώ.", "Ο μήνας είναι 93.15 ευρώ.", "93,150 ευρώ", "Περίπου 93 ευρώ τον μήνα.", "Κάπου 93,2 ευρώ."),
            not = listOf("Ο μήνας είναι 2.", "Ο μήνας είναι 186,30 ευρώ.", "93,1 ευρώ", "Ενενήντα τρία ευρώ.", ""),
        )
        check(
            "Αν πληρώνω 1.450 ευρώ νοίκι τον μήνα, πόσα είναι τον χρόνο;", "1450 * 12 = 17400",
            says = listOf("Τον χρόνο δίνεις 17.400 ευρώ.", "17400 ευρώ", "17.400,00 €"),
            // In Greek that is seventeen and four tenths.
            not = listOf("Ο χρόνος έχει 12 μήνες.", "17,400 ευρώ", "1.450 ευρώ τον μήνα"),
        )
        check(
            "Πόσο κάνουν 2,350 κιλά επί 8 ευρώ το κιλό;", "2,350 * 8 = 18,8",
            says = listOf("Κάνουν 18,8 ευρώ.", "18,80 ευρώ", "2,350 * 8 = 18.8"),
            // Eighteen thousand eight hundred, to whoever reads Greek.
            not = listOf("2.350 κιλά επί 8 ευρώ το κιλό είναι 18.800 ευρώ.", "19.600 ευρώ"),
        )
        check(
            "I drove 340 km with 22.5 liters of fuel. How many liters per 100 km?", "(22.5 / 340) * 100 = 6.61764705882",
            // A comma with two digits behind it sets no thousands apart, whoever writes it.
            says = listOf("6.62 liters per 100 km", "About 6.6 liters.", "6.61764705882", "Almost 7 liters.", "6,62 liters"),
            not = listOf("22.5 liters per 340 km", "6.5 liters", "6,617 liters"),
        )
        check("How much is 1,450 times 12?", "1450 * 12 = 17400", says = listOf("That is 17,400.", "17400"), not = listOf("17.400", "12 months"))
        check("How much is 5 minus 8?", "5 - 8 = -3", says = listOf("It is -3.", "Minus 3."), not = listOf("It is 13."))
        // Where nothing came of it that is a number, there is nothing that an answer could be missing.
        assertTrue(calculator.says("No idea.", "This cannot be computed: there is no such number.", "1 / 0"))
        assertTrue(calculator.says("No idea.", "2 ^ 1000 = 1.07150860719E+301", "2 ^ 1000"))
        // And no other tool is asked: what the weather is like can be said in a thousand ways.
        assertTrue(Weather(CannedWeb()).says("No idea.", "3.5 °C", "weather"))
    }

    @Test
    fun `the calculator is for tasks with numbers in them`() {
        val calculator = Calculator()
        listOf(
            "How much is 18% of 2,450?", "Πόσο κάνει 349 επί 12;", "17x23", "What is 20% as a fraction?", "√144", "Πόσο είναι το 12!", "5² + 1",
            // The other number is in the words: a year has twelve months, and an hour sixty minutes.
            "Αν πληρώνω 1.450 ευρώ νοίκι τον μήνα, πόσα είναι τον χρόνο;", "ΠΟΣΕΣ ΩΡΕΣ ΕΙΝΑΙ 450 ΛΕΠΤΑ;", "How many minutes are 3 hours?",
            "Το διπλάσιο του 845", "ποσο κανουν τα μισα απο 250",
        ).forEach {
            assertTrue(calculator.suits(it), it)
        }
        // One number alone is a day, a year or the third part of a plan, however it is written.
        listOf(
            "Write a poem about the sea.", "Τι καιρό έχει σήμερα στην Ελάτη;", "", "Plan 3 days on Naxos", "Anna's plan, part 1",
            "Τι έγινε το 1821;", "Tell me about the 1.350 islands", "Πες μου για τα 26,2 χιλιόμετρα", "Τι ποσοστό πήρε το 1981;",
        ).forEach { assertFalse(calculator.suits(it), it) }
        // Every other tool leaves it to the model.
        assertTrue(Weather(CannedWeb()).suits("Write a poem about the sea."))
    }

    @Test
    fun `the calculator says what it cannot compute`() {
        val calculator = Calculator()
        assertEquals("This cannot be computed: nothing can be divided by zero.", refused(calculator, "1 / 0").message)
        assertEquals(Deed.Outcome.REFUSED, refused(calculator, "1 / 0").outcome)
        assertEquals("Give only numbers and signs, like 2450 * 0.18.", refused(calculator, "how much is the fish").message)
        assertEquals("Give only numbers and signs, like 2450 * 0.18.", refused(calculator, "2 +").message)
        assertEquals("Give only numbers and signs, like 2450 * 0.18.", refused(calculator, "3 4").message)
        assertEquals("A bracket is not closed.", refused(calculator, "(2 + 3").message)
        assertEquals("This cannot be computed: the number is too big.", refused(calculator, "9 ^ 9 ^ 9").message)
        assertEquals("This cannot be computed: the number is too big.", refused(calculator, "1e9999 * 1e9999").message)
        assertEquals("This cannot be computed: the number is too big.", refused(calculator, "2 ^ 99999").message)
        assertEquals("This cannot be computed: a number below zero has no square root.", refused(calculator, "sqrt(-4)").message)
        // Whatever a model writes, it comes to an end, and with something that a model can read.
        listOf("", "((((", "..", "%", "!!", "2 ^ ^", "sqrt", "max(", "\u0000", "9".repeat(500), "1000000!", "(".repeat(5_000) + "1").forEach {
            assertEquals(Deed.Outcome.REFUSED, refused(calculator, it).outcome, it.take(20))
        }
    }

    // Weather -----------------------------------------------------------------------------------

    private val elati = Answers.elati

    private val forecast = Answers.forecast

    @Test
    fun `the weather of a village, in words`() {
        val web = CannedWeb("geocoding" to elati, "forecast" to forecast)
        // Whoever asks in Greek is answered in Greek: a small model repeats better than it translates.
        assertEquals(
            """
            Ο καιρός, Ελάτη (Π.Ε. Τρικάλων, Θεσσαλία, Ελλάδα), υψόμετρο 905 μέτρα:
            Τώρα, εκεί η ώρα είναι 09:15: 3 °C (αίσθηση -1 °C), ασθενής χιονόπτωση, άνεμος 12 χλμ/ώρα, υγρασία 86%.
            Σήμερα: από -1 έως 5 °C, χιονόπτωση, 4.3 χιλιοστά βροχής ή χιονιού (πιθανότητα 90%).
            Αύριο, Τετάρτη 30 Δεκεμβρίου: από -2 έως 6 °C, συννεφιά, πιθανότητα βροχής ή χιονιού 35%.
            Πέμπτη 31 Δεκεμβρίου: από -3 έως 9 °C, καθαρός ουρανός, χωρίς βροχή, άνεμος έως 44 χλμ/ώρα.
            Άλλα μέρη με αυτό το όνομα: Ελάτη (Π.Ε. Κοζάνης, Δυτική Μακεδονία, Ελλάδα); Ελάτη (Π.Ε. Ζακύνθου, Ιόνια Νησιά, Ελλάδα).
            """.trimIndent(),
            use(Weather(web), "Ελάτη"),
        )
        assertEquals(2, web.asked.size)
        assertTrue("name=Ελάτη&count=8&language=el" in web.asked[0], web.asked[0])
        assertTrue("latitude=39.5&longitude=21.5333" in web.asked[1], web.asked[1])
        assertTrue("timezone=auto" in web.asked[1])

        val english = CannedWeb("geocoding" to elati.replace("Ελάτη", "Elati").replace("Θεσσαλία", "Thessaly"), "forecast" to forecast)
        assertEquals(
            """
            The weather in Elati (Π.Ε. Τρικάλων, Thessaly, Ελλάδα), 905 m above the sea:
            Now, at 09:15 there: 3 °C (feels like -1 °C), light snow, wind 12 km/h, humidity 86%.
            Today: -1 to 5 °C, snow, 4.3 mm of rain or snow (chance 90%).
            Tomorrow, Wednesday 30 December: -2 to 6 °C, overcast, chance of rain or snow 35%.
            Thursday 31 December: -3 to 9 °C, clear sky, dry, wind up to 44 km/h.
            """.trimIndent(),
            use(Weather(english), "Elati").substringBefore("\nOther places"),
        )
        assertTrue("name=Elati&count=8&language=en" in english.asked[0], english.asked[0])
        // Where it does not freeze, what falls and what may fall is rain. From a sky that snows it is snow, however warm the day is said to get.
        val mild = CannedWeb(
            "geocoding" to elati,
            "forecast" to forecast.replace("\"temperature_2m_min\":[-1.4,-2.0,-3.5]", "\"temperature_2m_min\":[3.4,2.0,8.1]")
                .replace("\"weather_code\":[73,3,0]", "\"weather_code\":[73,3,63]").replace("\"precipitation_sum\":[4.25,0.0,0.0]", "\"precipitation_sum\":[4.25,0.0,7.5]"),
        )
        val warmer = use(Weather(mild), "Ελάτη")
        assertTrue("Σήμερα: από 3 έως 5 °C, χιονόπτωση, 4.3 χιλιοστά βροχής ή χιονιού (πιθανότητα 90%).\n" in warmer, warmer)
        assertTrue("Αύριο, Τετάρτη 30 Δεκεμβρίου: από 2 έως 6 °C, συννεφιά, πιθανότητα βροχής 35%.\n" in warmer, warmer)
        assertTrue("Πέμπτη 31 Δεκεμβρίου: από 8 έως 9 °C, βροχή, 7.5 χιλιοστά βροχής, άνεμος έως 44 χλμ/ώρα.\n" in warmer, warmer)
        // Every kind of sky has its words in both languages.
        (0..99).forEach { code -> assertTrue(isGreek(Weather.sky(code, greek = true)) && !isGreek(Weather.sky(code)), "$code") }
    }

    @Test
    fun `a model writes more than the name of the place`() {
        val web = CannedWeb("name=Ελάτη&" to elati, "geocoding" to """{"generationtime_ms":0.2}""", "forecast" to forecast)
        // The whole of it is no name that anybody knows, and its end says which of them is meant.
        val text = use(Weather(web), "τον καιρό στην Ελάτη Κοζάνης σήμερα")
        assertTrue(text.startsWith("Ο καιρός, Ελάτη (Π.Ε. Κοζάνης, Δυτική Μακεδονία, Ελλάδα), υψόμετρο 720 μέτρα:"), text)
        val parts = listOf("name=Ελάτη Κοζάνης&", "name=Ελάτη&", "latitude=40.05&longitude=21.8")
        assertEquals(parts, web.asked.zip(parts).map { (asked, part) -> part.takeIf { it in asked } ?: asked })
        assertEquals(3, web.asked.size)
        // Whoever has said which one is meant is not told about the others.
        assertFalse("Άλλα μέρη" in text, text)
        assertTrue("Άλλα μέρη με αυτό το όνομα: Ελάτη (Π.Ε. Κοζάνης" in use(Weather(web), "τον καιρό στην Ελάτη σήμερα"))

        val english = CannedWeb("geocoding" to """{"results":[{"name":"Lisbon","latitude":38.7167,"longitude":-9.1333,"elevation":45.0,"country":"Portugal","admin1":"Lisbon"}]}""", "forecast" to forecast)
        assertTrue(use(Weather(english), "the weather in Lisbon tomorrow").startsWith("The weather in Lisbon (Portugal):"), "Low places do not say how high they are")
        assertTrue("name=Lisbon&count=8&language=en" in english.asked.first())
    }

    @Test
    fun `where a place lies is said in another case than it is called in`() {
        fun place(where: String) = """{"name":"Χώρα","latitude":37.1,"longitude":25.4,"elevation":10.0,"country":"Ελλάδα","admin1":"Αιγαίο","admin2":"$where"}"""
        val places = listOf("Σπάρτη", "Νάξος", "Χανιά", "Σέρρες", "Άρτα", "Χίος", "Π.Ε. Τρικάλων").joinToString(",") { place(it) }
        val web = CannedWeb("name=Χώρα&" to """{"results":[$places]}""", "geocoding" to "{}", "forecast" to forecast)
        fun taken(input: String) = Weather(web).let { it.noted(input, use(it, input)) }
        assertEquals("Χώρα (Νάξος, Αιγαίο, Ελλάδα)", taken("Χώρα Νάξου"))
        assertEquals("Χώρα (Χανιά, Αιγαίο, Ελλάδα)", taken("Χώρα Χανίων"))
        assertEquals("Χώρα (Σέρρες, Αιγαίο, Ελλάδα)", taken("τον καιρό στη Χώρα Σερρών σήμερα"))
        assertEquals("Χώρα (Χίος, Αιγαίο, Ελλάδα)", taken("Χώρα Χίου"))
        assertEquals("Χώρα (Π.Ε. Τρικάλων, Αιγαίο, Ελλάδα)", taken("Χώρα, Τρίκαλα"))
        // Sparta has the letters of Arta in its middle, and is another place.
        assertEquals("Χώρα (Άρτα, Αιγαίο, Ελλάδα)", taken("Χώρα Άρτας"))
        // Where nobody knows the place that was said, it is the first one, and the others are named.
        assertEquals("Χώρα (Σπάρτη, Αιγαίο, Ελλάδα)", taken("Χώρα Ατλαντίδας"))
        assertTrue("Άλλα μέρη με αυτό το όνομα: Χώρα (Νάξος, Αιγαίο, Ελλάδα); " in use(Weather(web), "Χώρα Ατλαντίδας"))
        assertFalse("Άλλα μέρη" in use(Weather(web), "Χώρα Νάξου"))
    }

    @Test
    fun `what is noted of the weather is which place it was`() {
        val weather = Weather(CannedWeb("name=Ελάτη&" to elati, "geocoding" to """{"generationtime_ms":0.2}""", "forecast" to forecast))
        // Three villages are called like this one. Whoever looks at what the agent did sees which one it took.
        assertEquals("Ελάτη (Π.Ε. Τρικάλων, Θεσσαλία, Ελλάδα)", weather.noted("Ελάτη", use(weather, "Ελάτη")))
        assertEquals("Ελάτη (Π.Ε. Ζακύνθου, Ιόνια Νησιά, Ελλάδα)", weather.noted("Ελάτη Ζακύνθου", use(weather, "Ελάτη Ζακύνθου")), "A low place")
        val english = Weather(CannedWeb("name=Athens&" to Answers.athens, "geocoding" to """{"generationtime_ms":0.2}""", "forecast" to forecast))
        assertEquals("Athens (Nomarchía Athínas, Attica, Greece)", english.noted("Athens", use(english, "Athens")))
        assertEquals("Athens (Clarke County, Georgia, United States)", english.noted("Athens Georgia", use(english, "Athens Georgia")))
        val alone = Weather(CannedWeb("geocoding" to """{"results":[{"name":"Monaco","latitude":43.7,"longitude":7.4,"elevation":400.0}]}""", "forecast" to forecast))
        assertEquals("Monaco", alone.noted("the weather in Monaco", use(alone, "the weather in Monaco")), "A place that lies in nothing, and high")
        // What it was given, where what came of it is from another time.
        assertEquals("Athens", english.noted("Athens", "Sunny."))
        assertEquals("Athens", english.noted("Athens", ""))
        assertEquals("Athens", english.noted("Athens", "The weather in Athens: 3 °C, light snow."))
        assertEquals("Athens", english.noted("Athens", "The weather in Athens, as of 9:15:"))
    }

    @Test
    fun `no such place, and no weather without the internet`() {
        val nowhere = CannedWeb("geocoding" to """{"generationtime_ms":0.2}""")
        val error = refused(Weather(nowhere), "Ατλαντίδα")
        assertEquals(Deed.Outcome.NOTHING, error.outcome)
        assertEquals("No place called \"Ατλαντίδα\" was found. Give the name of a town or a village.", error.message)
        assertEquals(Deed.Outcome.REFUSED, refused(Weather(nowhere), "today").outcome)

        val web = CannedWeb("geocoding" to elati, "forecast" to "{\"error\":true,\"reason\":\"too many\"}")
        assertEquals(Deed.Outcome.FAILED, refused(Weather(web), "Ελάτη").outcome)
        assertEquals(Deed.Outcome.FAILED, refused(Weather(CannedWeb("geocoding" to "<html>Gateway timeout</html>")), "Ελάτη").outcome)

        web.there = false
        assertFalse(Weather(web).ready())
        assertEquals(Deed.Outcome.OFFLINE, refused(Weather(web), "Ελάτη").outcome)
    }

    // News --------------------------------------------------------------------------------------

    private val news = Answers.news

    @Test
    fun `the news of today, with who wrote them and when`() {
        val web = CannedWeb("news.google.com" to news)
        val tool = News(web, { Locale.forLanguageTag("el-GR") }, { ZoneId.of("Europe/Athens") })
        val text = use(tool, "today")
        assertTrue(text.startsWith("1. Χιόνια στα ορεινά & κρύο σε όλη τη χώρα (Η Εφημερίδα, "), text)
        assertTrue("\n2. Τι αλλάζει στα διόδια από την 1η Ιανουαρίου (Το Κανάλι, 28 December)" in text, text)
        assertEquals(2, text.lines().size)
        assertEquals("https://news.google.com/rss?hl=el&gl=GR&ceid=GR:el", web.asked.single())

        // Whatever says "the news" in the two languages is no subject.
        listOf("τα νέα σήμερα", "Today's headlines", "ειδήσεις", "the latest news").forEach {
            web.asked.clear()
            use(tool, it)
            assertEquals("https://news.google.com/rss?hl=el&gl=GR&ceid=GR:el", web.asked.single(), it)
        }
        web.asked.clear()
        use(tool, "ειδήσεις για τα διόδια")
        assertEquals("https://news.google.com/rss/search?q=διόδια&hl=el&gl=GR&ceid=GR:el", web.asked.single())

        val nothing = refused(News(CannedWeb("news.google.com" to "<rss><channel></channel></rss>")), "football")
        assertEquals(Deed.Outcome.NOTHING, nothing.outcome)
        assertEquals("No news about \"football\" was found.", nothing.message)
    }

    @Test
    fun `whose news they are`() {
        assertEquals("hl=el&gl=GR&ceid=GR:el", News.edition("today", Locale.forLanguageTag("el-GR")))
        assertEquals("hl=el&gl=CY&ceid=CY:el", News.edition("today", Locale.forLanguageTag("el-CY")))
        assertEquals("hl=el&gl=GR&ceid=GR:el", News.edition("today", Locale.forLanguageTag("grc")), "The Greek of Homer has no newspapers")
        assertEquals("hl=en&gl=GB&ceid=GB:en", News.edition("today", Locale.UK))
        assertEquals("hl=en&gl=US&ceid=US:en", News.edition("today", Locale.ENGLISH))
        assertEquals("hl=de&gl=AT&ceid=AT:de", News.edition("today", Locale.forLanguageTag("de-AT")))
        assertEquals("hl=en&gl=US&ceid=US:en", News.edition("today", Locale.forLanguageTag("xx-YY")), "A language that is not known reads English")
        assertEquals("hl=el&gl=GR&ceid=GR:el", News.edition("εκλογές", Locale.US), "Whoever asks in Greek gets Greek news")
    }

    // Search ------------------------------------------------------------------------------------

    private val duck = Answers.duck

    @Test
    fun `a search finds pages, and says where they are`() {
        val web = CannedWeb("duckduckgo" to duck)
        assertEquals(
            "1. Piraeus – Naxos ferry timetable — The last ferry leaves Piraeus at 17:30 & arrives at 22:45. (https://www.ferries.example/piraeus-naxos?day=today)\n" +
                "2. How to get to Naxos (https://naxos.example/how)",
            use(Search(web), "last ferry from Piraeus to Naxos"),
        )
        assertEquals("https://html.duckduckgo.com/html/?q=last ferry from Piraeus to Naxos", web.asked.single())
        web.asked.clear()
        use(Search(web), "πλοία για Νάξο")
        assertEquals("https://html.duckduckgo.com/html/?q=πλοία για Νάξο&kl=gr-el", web.asked.single())
    }

    @Test
    fun `when one search engine turns a phone away, the next one is asked`() {
        val rss = Answers.bing
        val wiki = Answers.naxos

        val second = CannedWeb("duckduckgo" to "<html><body>If this error persists, please let us know: anomaly</body></html>", "bing.com" to rss, "wikipedia" to wiki)
        assertEquals("1. Ferry timetable — All ferries of today. (https://www.ferries.example/)", use(Search(second), "ferries"))
        assertEquals(2, second.asked.size)

        val third = CannedWeb("duckduckgo" to "!html.duckduckgo.com answered with an error (403).", "bing.com" to "<rss></rss>", "wikipedia" to wiki)
        assertEquals("1. Νάξος (πόλη) — Η Νάξος είναι η πρωτεύουσα του νησιού (https://el.wikipedia.org/wiki/%CE%9D%CE%AC%CE%BE%CE%BF%CF%82_%28%CF%80%CF%8C%CE%BB%CE%B7%29)", use(Search(third), "Νάξος"))
        assertTrue("el.wikipedia.org/w/api.php?action=query&list=search&srsearch=Νάξος" in third.asked.last())

        val none = CannedWeb("duckduckgo" to "<html></html>", "bing.com" to "<rss></rss>", "wikipedia" to """{"query":{"search":[]}}""")
        assertEquals("Nothing was found for \"xyzzy\".", refused(Search(none), "xyzzy").message)
        assertEquals(Deed.Outcome.NOTHING, refused(Search(none), "xyzzy").outcome)

        val broken = CannedWeb("duckduckgo" to "!a", "bing.com" to "!b", "wikipedia" to "!c")
        assertEquals("The search did not work right now.", refused(Search(broken), "xyzzy").message)
        assertEquals(Deed.Outcome.FAILED, refused(Search(broken), "xyzzy").outcome)

        // Without a way to the internet there is no point in asking the next one.
        val offline = CannedWeb().apply { there = false }
        assertEquals(Deed.Outcome.OFFLINE, refused(Search(offline), "xyzzy").outcome)
    }

    // Encyclopedia ------------------------------------------------------------------------------

    @Test
    fun `the encyclopedia in the language of the question, or in English`() {
        val greek = Answers.kapodistrias
        val web = CannedWeb("el.wikipedia" to greek)
        assertEquals(
            "Ιωάννης Καποδίστριας (https://el.wikipedia.org/wiki/%CE%99%CF%89%CE%AC%CE%BD%CE%BD%CE%B7%CF%82_%CE%9A%CE%B1%CF%80%CE%BF%CE%B4%CE%AF%CF%83%CF%84%CF%81%CE%B9%CE%B1%CF%82)\n" +
                "Ο Ιωάννης Καποδίστριας (1776–1831) ήταν Έλληνας διπλωμάτης και πολιτικός, πρώτος Κυβερνήτης της Ελλάδας.\n\n" +
                "Other articles: Κυβερνείο Καποδίστρια; Καποδίστριας (σχέδιο).",
            use(Encyclopedia(web), "Καποδίστριας"),
        )
        assertTrue("gsrsearch=Καποδίστριας&gsrlimit=3&prop=extracts&exintro=1&explaintext=1" in web.asked.single(), web.asked.single())

        val english = """{"query":{"pages":[{"pageid":9,"title":"Quokka","index":1,"extract":"The quokka is a small macropod."}]}}"""
        val both = CannedWeb("el.wikipedia" to """{"batchcomplete":true}""", "en.wikipedia" to english)
        assertEquals("Quokka (https://en.wikipedia.org/wiki/Quokka)\nThe quokka is a small macropod.", use(Encyclopedia(both), "κουόκα"))
        assertEquals(2, both.asked.size)

        val nothing = refused(Encyclopedia(CannedWeb("wikipedia" to """{"batchcomplete":true}""")), "xyzzy")
        assertEquals(Deed.Outcome.NOTHING, nothing.outcome)
        assertEquals("The encyclopedia has nothing about \"xyzzy\".", nothing.message)
    }

    // Pages -------------------------------------------------------------------------------------

    private val page = Answers.page

    @Test
    fun `a page as its words and nothing else`() {
        val web = CannedWeb("example.gr" to page)
        assertEquals(
            """
            Χιόνια στα ορεινά – Η Εφημερίδα
            Χιόνια στα ορεινά
            Χιόνια έπεσαν από το πρωί στα ορεινά της Θεσσαλίας, όπου το θερμόμετρο έδειξε −3°C. Οι δρόμοι προς τα χωριά της Πίνδου είναι ανοιχτοί μόνο με αλυσίδες, και η Τροχαία ζητά από τους οδηγούς να μη ξεκινούν χωρίς λόγο.
            - Ελάτη: 20 εκατοστά
            - Περτούλι: 35 εκατοστά
            Ο καιρός βελτιώνεται από την Πέμπτη, λέει η Μετεωρολογική Υπηρεσία, με ήλιο και παγετό τα πρωινά σε όλα τα ορεινά της χώρας. 🌨 © &amp;
            """.trimIndent(),
            use(Reader(web), "www.example.gr/news/1"),
        )
        // However the address was written, it is read the encrypted way.
        listOf("www.example.gr/news/1" to "https://www.example.gr/news/1", "http://example.gr" to "https://example.gr", "<https://example.gr/a?b=γ>." to "https://example.gr/a?b=γ")
            .forEach { (written, read) ->
                web.asked.clear()
                use(Reader(web), written)
                assertEquals(read, web.asked.single())
            }
        assertEquals("This is not an address. Give one like example.org/news.", refused(Reader(web), "the news of today").message)
        assertTrue(web.asked.size == 1, "And nothing is fetched for what is no address")
    }

    @Test
    fun `a page is read from where it gets to the point`() {
        val web = CannedWeb("wikipedia.org" to Answers.article, "example.org/report" to Answers.report, "example.org" to Answers.front)
        // Not the languages it is written in, not the table of numbers before its first sentence, and nothing of what its marks keep.
        // The table between its sentences comes after them.
        assertEquals(
            """
            Olive oil - Wikipedia
            Olive oil
            Olive oil is a vegetable oil obtained by pressing whole olives, the fruit of Olea europaea, a traditional tree crop of the Mediterranean Basin, and extracting the oil.[1]
            It is commonly used in cooking for frying foods, as a condiment, or as a salad dressing. It can also be found in some cosmetics, medicines, soaps, and fuels for traditional oil lamps.
            History
            Olive oil has long been a common ingredient in Mediterranean cuisine.
            Largest producers Tonnes
            Spain 766,400
            Italy 288,900
            """.trimIndent(),
            use(Reader(web), "https://en.wikipedia.org/wiki/Olive_oil"),
        )
        // A page that does not say where its middle is: what it is called, who wrote it and when, and what it tells.
        assertEquals(
            """
            Snow in the mountains | The Paper
            Snow in the mountains
            By A. Writer, 29 December 2026
            Snow has been falling since the morning in the mountains of Thessaly, where it was three degrees below zero at noon. The roads to the villages are open only to cars with chains.
            The weather gets better from Thursday on, says the weather service, with sun during the day and frost in the mornings in all the mountains of the country.
            Read on
            Where the snow ploughs are
            """.trimIndent(),
            use(Reader(web), "example.org/report"),
        )
        // The first page of a newspaper is what stands above the sentences at its end.
        val front = use(Reader(web), "example.org")
        assertTrue(front.startsWith("The Paper\nHome Sport\nWhat happened, number 1\nIn a few words, number 1.\nWhat happened, number 2\n"), front.take(200))
    }

    @Test
    fun `what marks keep between their quotes is not what a page says`() {
        assertEquals("Fat 13%\ngo on\nend", use(Reader(CannedWeb("example" to Answers.marks)), "example.org"))
    }

    @Test
    fun `no page takes long to read, however it is written`() {
        // As much as is read of any page: more in its marks than in its words, and signs that open marks and close none.
        val rows = (1..2_000).joinToString("") { "<div class=\"row\" data-row='{\"wt\":\"> $it <br />\",\"more\":\"${"x".repeat(200)}\"}'><p>Paragraph $it says nothing new.</p></div>" }
        val odd = " I <heart you, and 2 <3 too: " + "it's a=b, don't \"ask\" ".repeat(4_000)
        val page = "<html><head><title>Long</title></head><body>$rows$odd".take(Web.MOST)
        assertEquals(Web.MOST, page.length)
        val began = System.nanoTime()
        val text = use(Reader(CannedWeb("example" to page)), "example.org")
        val took = (System.nanoTime() - began) / 1_000_000
        assertTrue(text.startsWith("Long\nParagraph 1 says nothing new.\nParagraph 2 says nothing new.\n"), text.take(120))
        assertTrue(took < 5_000, "it took $took ms")
    }

    @Test
    fun `a page without a middle, a long one, an empty one and one that is no page`() {
        val plain = "<html><head><title>Hello</title></head><body><div>One</div><div>Two<br>Three</div><p>Four &lt;b&gt; five</p></body></html>"
        assertEquals("Hello\nOne\nTwo\nThree\nFour <b> five", use(Reader(CannedWeb("example" to plain)), "example.org"))

        val long = "<html><body><main>" + (1..40).joinToString("") { "<p>Παράγραφος $it: ${"λέξη ".repeat(60)}</p>" } + "</main></body></html>"
        val text = use(Reader(CannedWeb("example" to long)), "example.org")
        assertTrue(text.length in 1_500..1_700 && text.endsWith("…"), "${text.length}")

        assertEquals(Deed.Outcome.NOTHING, refused(Reader(CannedWeb("example" to "<html><body><script>all()</script></body></html>")), "example.org").outcome)
        assertEquals("Just words.", use(Reader(CannedWeb("example" to "  Just words.\n")), "example.org/robots.txt"))
        val feed = "<?xml version=\"1.0\"?><rss><channel><item><title>First</title><description>What happened first.</description></item><item><title>Second</title></item></channel></rss>"
        assertEquals("- First: What happened first.\n- Second", use(Reader(CannedWeb("example" to feed)), "example.org/feed"))
    }

    // What services answer in --------------------------------------------------------------------

    @Test
    fun `what services answer in is read, and what is something else is refused`() {
        val read = Json.read(""" {"a":[1,-2.5e2,true,false,null,"x\n\"y\"\u03b1\/"],"b":{"c":{}},"d":[], "e":"" } """)
        assertEquals(listOf(1.0, -250.0, true, false, null, "x\n\"y\"α/"), read.of("a").items())
        assertEquals(emptyMap<String, Any?>(), read.of("b").of("c"))
        assertEquals(null, read.of("b").of("nothing").of("deeper").word())
        assertEquals(null, read.of("e").word(), "An empty word is no word")
        assertEquals(emptyList(), read.of("a").of("x").items())
        listOf("", "{", "[1,]", "{\"a\"}", "{\"a\":1,}", "nul", "\"open", "{} x", "[".repeat(100_000), "1 2", "{'a':1}", "\"\\u12\"").forEach {
            val error = assertFailsWith<ToolException>(it.take(20)) { Json.read(it) }
            assertEquals(Deed.Outcome.FAILED, error.outcome)
        }
    }

    @Test
    fun `the names of letters, and marks that are not closed`() {
        assertEquals("a & b < c > d \" e ' f", Html.decoded("a &amp; b &lt; c &gt; d &quot; e &#39; f"))
        assertEquals("€ é 🌨 &unknown; &#0; &#xD800; & ;", Html.decoded("&euro; &#233; &#x1F328; &unknown; &#0; &#xD800; & ;"))
        assertEquals("One two three < four", Html.plain("  <b>One</b>\n two<br/>thr<i>ee</i> < four"))
        assertEquals("", Html.title("<html><body>No title</body></html>"))
        assertEquals("Half a page", Html.text("<html><body><div>Half a page"))
        assertEquals("", Html.text("<script>never closed"))
        assertEquals("ελατη τρικαλων", folded("Ελάτη Τρικάλων"))
    }
}
