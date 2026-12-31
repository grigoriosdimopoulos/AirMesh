package com.airmesh.tools

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Turns one unit into another. A small model knows that a mile is longer than a kilometre, and
 * gets 26.2 of them wrong.
 */
class Units : Sense() {
    override val name = "units"
    override val title = "Units" to "Μονάδες"
    override val about = "converts between units: miles and kilometres, pounds and kilos, Fahrenheit and Celsius, cups and millilitres. Give the amount and both units."
    override val shown = listOf("How many kilometres are 26.2 miles?" to "26.2 miles in kilometres", "Πόσα κιλά είναι 12 λίβρες;" to "12 λίβρες σε κιλά")
    override val exact = true

    // Never read: whether a task is for it shows in what can be converted in it.
    override val hints = Regex("$^")

    override fun fits(task: String): Boolean = read(task) != null

    /** What has an amount, its unit and another to turn it into asks for nothing else. */
    override suspend fun certain(task: String): Boolean = true

    /** Only what it converts, as the task says it. */
    override fun asked(input: String, task: String): String = if (read(task) != null) task.trim() else ""

    override fun says(answer: String, found: String, task: String): Boolean {
        val greek = isGreek(task)
        val came = Figures.number.find(found.substringAfterLast(" = "))?.value?.let { Figures.worth(it, greek) } ?: return true
        return Facts.said(answer, came, greek)
    }

    override fun noted(input: String, found: String): String = found

    override suspend fun use(input: String): String {
        val wish = read(input) ?: throw com.airmesh.agents.ToolException(
            com.airmesh.agents.Deed.Outcome.REFUSED, "Give an amount with its unit and the unit to convert to, like 26.2 miles in kilometres.",
        )
        val greek = isGreek(input)
        val result = wish.to.fromBase(wish.from.toBase(wish.amount))
        fun named(unit: Measure, amount: BigDecimal): String {
            val one = amount.compareTo(BigDecimal.ONE) == 0
            return if (greek) (if (one) unit.greek.first else unit.greek.second) else (if (one) unit.english.first else unit.english.second)
        }
        val shown = result.round(MathContext(6, RoundingMode.HALF_UP))
        return "${Facts.written(wish.amount, greek, 6)} ${named(wish.from, wish.amount)} = ${Facts.written(shown, greek, 6)} ${named(wish.to, shown)}"
    }

    private class Wish(val amount: BigDecimal, val from: Measure, val to: Measure)

    private enum class Kind { LENGTH, MASS, VOLUME, AREA, HEAT, SPEED, ENERGY, PRESSURE, TIME }

    /**
     * A unit: what one of it is in the unit that its [kind] is counted in, what it is called, and how
     * it is found in a text that is read [flat]. Its [names] are words that mean nothing else. Its
     * [signs] do, like "in" and "m", and count only next to a number or to a word that asks for a unit.
     */
    private class Measure(
        val kind: Kind,
        private val factor: String,
        val english: Pair<String, String>,
        val greek: Pair<String, String>,
        val names: String,
        val signs: String = "",
        private val offset: String = "0",
        /** What it is converted to when the task names nothing. */
        val into: String = "",
    ) {
        fun toBase(amount: BigDecimal): BigDecimal = (amount + BigDecimal(offset)) * BigDecimal(factor)
        fun fromBase(amount: BigDecimal): BigDecimal = amount.divide(BigDecimal(factor), EXACT) - BigDecimal(offset)
    }

    private class Seen(val at: Int, val end: Int, val unit: Measure, val sign: Boolean)

    private fun read(text: String): Wish? {
        val flat = flat(text)
        // Money has names that units have as well.
        if (money.containsMatchIn(flat)) return null
        val seen = ArrayList<Seen>()
        all.forEach { unit ->
            unit.named.findAll(flat).forEach { seen += Seen(it.range.first, it.range.last + 1, unit, false) }
            unit.signed?.findAll(flat)?.forEach { seen += Seen(it.range.first, it.range.last + 1, unit, true) }
        }
        // Where two could be meant, the longer word is: "square metres" and not "metres".
        val units = ArrayList<Seen>()
        seen.sortedWith(compareBy<Seen> { it.at }.thenByDescending { it.end - it.at }).forEach { one ->
            if (units.none { one.at < it.end && it.at < one.end }) units += one
        }
        val greek = isGreek(text)
        // What is converted is a number with its unit right behind it.
        val source = Figures.number.findAll(flat).firstNotNullOfOrNull { number ->
            val minus = number.range.first > 0 && flat[number.range.first - 1] in "-−" && (number.range.first == 1 || !flat[number.range.first - 2].isLetterOrDigit())
            units.firstOrNull { it.at - (number.range.last + 1) in 0..1 && flat.substring(number.range.last + 1, it.at).isBlank() }?.let { unit ->
                Figures.worth(number.value, greek)?.let { Triple(if (minus) it.negate() else it, unit, number.range.first) }
            }
        } ?: return null
        val (amount, from, _) = source
        fun wanted(unit: Seen) = wantedBefore.containsMatchIn(flat.substring(0, unit.at))
        val asks = asking.containsMatchIn(flat)
        val converts = converting.containsMatchIn(flat)
        // What it is converted to: another unit of the same kind. A sign counts where a word asks for it, and so does
        // a stretch of time: hours and days are in every other task.
        val named = units.firstOrNull { other ->
            other.unit !== from.unit && other.unit.kind == from.unit.kind && (wanted(other) || (!other.sign && from.unit.kind != Kind.TIME))
        }
        if (named != null) {
            // "Two cups of flour and 100 ml of milk" asks for nothing.
            return if (wanted(named) || asks || converts) Wish(amount, from.unit, named.unit) else null
        }
        // Nothing named. Then somebody has to have asked for a conversion, or what a unit is that Greece does not count in.
        if (!converts && !(asks && !from.sign && from.unit.foreign)) return null
        return all.firstOrNull { it.english.second == from.unit.into }?.let { Wish(amount, from.unit, it) }
    }

    private val Measure.named: Regex get() = regexes.getValue(this).first
    private val Measure.signed: Regex? get() = regexes.getValue(this).second

    /** Whether Greece counts in something else: whoever asks what 70 Fahrenheit are wants Celsius. */
    private val Measure.foreign: Boolean get() = english.second in setOf(
        "miles", "feet", "inches", "yards", "pounds", "ounces", "stone", "°F", "US gallons", "US pints", "fluid ounces", "mph", "knots", "acres", "psi", "nautical miles", "K",
    )

    private val regexes: Map<Measure, Pair<Regex, Regex?>> by lazy {
        all.associateWith { unit ->
            Regex("(?iu)(?<![\\p{L}_])(?:${unit.names})(?![\\p{L}\\p{N}_])") to
                unit.signs.takeIf { it.isNotEmpty() }?.let { Regex("(?iu)(?<![\\p{L}_])(?:$it)(?![\\p{L}\\p{N}_])") }
        }
    }

    private companion object {
        val EXACT = MathContext(30, RoundingMode.HALF_EVEN)

        val money = Regex("(?iu)[€$£]|(?<![\\p{L}])(?:ευρω|euro|δολαρι|dollar|λιρεσ|λιρα|sterling|(?:usd|eur|gbp)(?![\\p{L}]))")

        /** A word that asks for a unit right behind it. */
        val wantedBefore = Regex("(?iu)(?<![\\p{L}\\p{N}_])(?:σε|to|in|into|as|ποσα|ποσεσ|ποσοι|ποσουσ|ποσο|how many|how much) ?$")
        val converting = beginnings("μετατρεψ|μετατροπ|μετατρεπ|convert|conversion|change")
        val asking = beginnings("ποσο|ποσα|ποσεσ|ποσοι|ποσουσ|τι ειναι|ποσο ειναι|how much|how many|what is|what are|what'?s")

        private const val KM = "χιλιομετρ(?:ο|α|ων)|χλμ|km|kms|kilomet(?:er|re)s?"

        val all: List<Measure> = listOf(
            // Lengths, in metres.
            Measure(Kind.LENGTH, "1000", "kilometre" to "kilometres", "χιλιόμετρο" to "χιλιόμετρα", KM, into = "miles"),
            Measure(Kind.LENGTH, "1", "metre" to "metres", "μέτρο" to "μέτρα", "μετρ(?:ο|α|ων)|met(?:er|re)s?", "m", into = "feet"),
            Measure(Kind.LENGTH, "0.01", "centimetre" to "centimetres", "εκατοστό" to "εκατοστά", "εκατοστ(?:ο|α|ων)|ποντ(?:ο|ουσ|οι)|centimet(?:er|re)s?|cm", into = "inches"),
            Measure(Kind.LENGTH, "0.001", "millimetre" to "millimetres", "χιλιοστό" to "χιλιοστά", "χιλιοστ(?:ο|α|ων)|millimet(?:er|re)s?|mm", into = "inches"),
            Measure(Kind.LENGTH, "1852", "nautical mile" to "nautical miles", "ναυτικό μίλι" to "ναυτικά μίλια", "ναυτικ(?:ο|α|ων) μιλι(?:α|ων)?|nautical miles?|nmi", into = "kilometres"),
            Measure(Kind.LENGTH, "1609.344", "mile" to "miles", "μίλι" to "μίλια", "μιλι(?:α|ων)?|miles?", "mi", into = "kilometres"),
            Measure(Kind.LENGTH, "0.9144", "yard" to "yards", "γιάρδα" to "γιάρδες", "γιαρδ(?:α|εσ|ων)|yards?", "yd", into = "metres"),
            Measure(Kind.LENGTH, "0.3048", "foot" to "feet", "πόδι" to "πόδια", "ποδι(?:α|ων)?|feet|foot", "ft", into = "metres"),
            Measure(Kind.LENGTH, "0.0254", "inch" to "inches", "ίντσα" to "ίντσες", "ιντσ(?:α|εσ|ων)|inch(?:es)?", "in", into = "centimetres"),
            // Weights, in kilos.
            Measure(Kind.MASS, "1000", "tonne" to "tonnes", "τόνος" to "τόνοι", "τονο(?:σ|ι|υσ|υ)|τονων|tonnes?|metric tons?", into = "kilos"),
            Measure(Kind.MASS, "1", "kilo" to "kilos", "κιλό" to "κιλά", "κιλ(?:ο|α|ων)|χιλιογραμμ(?:ο|α|ων)|kilos?|kilograms?|kg|kgs", into = "pounds"),
            Measure(Kind.MASS, "0.001", "gram" to "grams", "γραμμάριο" to "γραμμάρια", "γραμμαρι(?:ο|α|ων)|γρ|grams?|grammes?", "g", into = "ounces"),
            Measure(Kind.MASS, "0.000001", "milligram" to "milligrams", "χιλιοστόγραμμο" to "χιλιοστόγραμμα", "χιλιοστογραμμ(?:ο|α|ων)|milligrams?|mg", into = "grams"),
            Measure(Kind.MASS, "6.35029318", "stone" to "stone", "στόουν" to "στόουν", "stones?", "st", into = "kilos"),
            Measure(Kind.MASS, "0.45359237", "pound" to "pounds", "λίβρα" to "λίβρες", "λιβρ(?:α|εσ|ων)|pounds?|lbs?", into = "kilos"),
            Measure(Kind.MASS, "0.028349523125", "ounce" to "ounces", "ουγγιά" to "ουγγιές", "ουγγι(?:α|εσ|ων)|ounces?", "oz", into = "grams"),
            // What a jug holds, in litres.
            Measure(Kind.VOLUME, "1000", "cubic metre" to "cubic metres", "κυβικό μέτρο" to "κυβικά μέτρα", "κυβικ(?:ο|α|ων)(?: μετρ(?:ο|α|ων))?|cubic met(?:er|re)s?|m3|m³", into = "litres"),
            Measure(Kind.VOLUME, "1", "litre" to "litres", "λίτρο" to "λίτρα", "λιτρ(?:ο|α|ων)|lit(?:er|re)s?", "l|lt", into = "US gallons"),
            Measure(Kind.VOLUME, "0.001", "millilitre" to "millilitres", "χιλιοστόλιτρο" to "χιλιοστόλιτρα", "χιλιοστολιτρ(?:ο|α|ων)|millilit(?:er|re)s?|ml", into = "fluid ounces"),
            Measure(Kind.VOLUME, "3.785411784", "US gallon" to "US gallons", "γαλόνι ΗΠΑ" to "γαλόνια ΗΠΑ", "γαλονι(?:α|ων)?|gallons?", "gal", into = "litres"),
            Measure(Kind.VOLUME, "0.473176473", "US pint" to "US pints", "πίντα ΗΠΑ" to "πίντες ΗΠΑ", "πιντ(?:α|εσ|ων)|pints?", into = "millilitres"),
            Measure(Kind.VOLUME, "0.24", "cup" to "cups", "κούπα" to "κούπες", "κουπ(?:α|εσ|ων)|φλιτζανι(?:α|ων)?|φλυτζανι(?:α|ων)?|cups?", into = "millilitres"),
            Measure(Kind.VOLUME, "0.0295735295625", "fluid ounce" to "fluid ounces", "ουγγιά υγρών" to "ουγγιές υγρών", "fluid ounces?|fl\\.? ?oz", into = "millilitres"),
            Measure(Kind.VOLUME, "0.015", "tablespoon" to "tablespoons", "κουταλιά της σούπας" to "κουταλιές της σούπας", "κουταλι(?:α|εσ)(?: τησ)? σουπασ|tablespoons?|tbsp", into = "millilitres"),
            Measure(Kind.VOLUME, "0.005", "teaspoon" to "teaspoons", "κουταλάκι του γλυκού" to "κουταλάκια του γλυκού", "κουταλακι(?:α)?(?: του)? γλυκου|teaspoons?|tsp", into = "millilitres"),
            // Land, in square metres.
            Measure(Kind.AREA, "1000000", "square kilometre" to "square kilometres", "τετραγωνικό χιλιόμετρο" to "τετραγωνικά χιλιόμετρα", "τετραγωνικ(?:ο|α|ων) (?:$KM)|square kilomet(?:er|re)s?|sq\\.? ?km|km2|km²", into = "hectares"),
            Measure(Kind.AREA, "10000", "hectare" to "hectares", "εκτάριο" to "εκτάρια", "εκταρι(?:ο|α|ων)|hectares?", "ha", into = "stremmata"),
            Measure(Kind.AREA, "4046.8564224", "acre" to "acres", "έικρ" to "έικρ", "acres?|εικρ", into = "stremmata"),
            Measure(Kind.AREA, "1000", "stremma" to "stremmata", "στρέμμα" to "στρέμματα", "στρεμμα(?:τα|τοσ|των)?|stremma(?:ta)?", into = "square metres"),
            Measure(Kind.AREA, "0.09290304", "square foot" to "square feet", "τετραγωνικό πόδι" to "τετραγωνικά πόδια", "τετραγωνικ(?:ο|α|ων) ποδι(?:α|ων)?|square f(?:ee|oo)t|sq\\.? ?ft|ft2|ft²", into = "square metres"),
            Measure(Kind.AREA, "1", "square metre" to "square metres", "τετραγωνικό μέτρο" to "τετραγωνικά μέτρα", "τετραγωνικ(?:ο|α|ων)(?: μετρ(?:ο|α|ων))?|τ\\.?μ\\.?|square met(?:er|re)s?|sq\\.? ?m|m2|m²", into = "square feet"),
            // How warm, in kelvin.
            Measure(Kind.HEAT, "1", "°C" to "°C", "°C" to "°C", "βαθμ(?:ο|ουσ|οι|ων) κελσιου|κελσιου|celsius|centigrade|° ?c", "c", offset = "273.15", into = "°F"),
            Measure(Kind.HEAT, "0.5555555555555555555555555556", "°F" to "°F", "°F" to "°F", "βαθμ(?:ο|ουσ|οι|ων) φαρεναιτ|φαρεναιτ|fahrenheit|° ?f", "f", offset = "459.67", into = "°C"),
            Measure(Kind.HEAT, "1", "K" to "K", "K" to "K", "κελβιν|kelvin", "k", into = "°C"),
            // How fast, in metres a second.
            Measure(Kind.SPEED, "0.2777777777777777777777777778", "km/h" to "km/h", "χλμ/ώρα" to "χλμ/ώρα", "(?:$KM) ?(?:/|την|ανα|per|an) ?(?:ωρα|ω|hour|h)|kmh|kph", into = "mph"),
            Measure(Kind.SPEED, "0.44704", "mph" to "mph", "μίλια την ώρα" to "μίλια την ώρα", "(?:μιλι(?:α)?|miles?) ?(?:/|την|ανα|per|an) ?(?:ωρα|hour|h)|mph", into = "km/h"),
            Measure(Kind.SPEED, "0.5144444444444444444444444444", "knot" to "knots", "κόμβος" to "κόμβοι", "κομβ(?:οσ|οι|ουσ|ων)|knots?", "kn|kt|kts", into = "km/h"),
            Measure(Kind.SPEED, "1", "m/s" to "m/s", "μέτρα το δευτερόλεπτο" to "μέτρα το δευτερόλεπτο", "(?:μετρ(?:ο|α)|met(?:er|re)s?|m) ?(?:/|το|ανα|per|a) ?(?:δευτερολεπτο|second|sec|s)", into = "km/h"),
            // Energy, in joules.
            Measure(Kind.ENERGY, "3600000", "kWh" to "kWh", "kWh" to "kWh", "κιλοβατωρ(?:α|εσ|ων)|kilowatt[- ]?hours?|kwh", into = "kJ"),
            Measure(Kind.ENERGY, "4184", "kcal" to "kcal", "θερμίδα" to "θερμίδες", "χιλιοθερμιδ(?:α|εσ|ων)|θερμιδ(?:α|εσ|ων)|calories?|kcal", into = "kJ"),
            Measure(Kind.ENERGY, "1000", "kJ" to "kJ", "kJ" to "kJ", "κιλοτζαουλ|kilojoules?|kj", into = "kcal"),
            // Pressure, in pascal.
            Measure(Kind.PRESSURE, "101325", "atmosphere" to "atmospheres", "ατμόσφαιρα" to "ατμόσφαιρες", "ατμοσφαιρ(?:α|εσ|ων)|atmospheres?|atm", into = "bar"),
            Measure(Kind.PRESSURE, "100000", "bar" to "bar", "bar" to "bar", "μπαρ|bars?", into = "psi"),
            Measure(Kind.PRESSURE, "6894.757293168", "psi" to "psi", "psi" to "psi", "psi", into = "bar"),
            Measure(Kind.PRESSURE, "100", "hPa" to "hPa", "hPa" to "hPa", "hpa|mbar|millibars?", into = "bar"),
            // Time, in seconds. Only from one into another that the task names: hours and days are in every other task.
            Measure(Kind.TIME, "604800", "week" to "weeks", "εβδομάδα" to "εβδομάδες", "ε?βδομαδ(?:α|εσ|ων)|weeks?"),
            Measure(Kind.TIME, "86400", "day" to "days", "μέρα" to "μέρες", "(?:η)?μερ(?:α|εσ|ων)|days?"),
            Measure(Kind.TIME, "3600", "hour" to "hours", "ώρα" to "ώρες", "ωρ(?:α|εσ|ων)|hours?|hrs?"),
            Measure(Kind.TIME, "60", "minute" to "minutes", "λεπτό" to "λεπτά", "λεπτ(?:ο|α|ων)|minutes?|mins?"),
            Measure(Kind.TIME, "1", "second" to "seconds", "δευτερόλεπτο" to "δευτερόλεπτα", "δευτερολεπτ(?:ο|α|ων)|seconds?|secs?"),
        )
    }
}
