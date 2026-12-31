package com.airmesh.tools

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.security.SecureRandom
import java.util.Random

/**
 * What a loan costs a month and in all, and what savings grow to. A formula with a power in it, which
 * a small model does not get through.
 */
class Loan : Sense() {
    override val name = "loan"
    override val title = "Loans and interest" to "Δάνειο και τόκοι"
    override val about = "the monthly instalment of a loan and what it costs in all, and what savings grow to with interest. Give the amount, the rate and the years."
    override val shown = listOf(
        "What is the monthly payment on a 100,000 loan at 4.5% over 20 years?" to "100000 at 4.5% for 20 years",
        "Πόση δόση βγαίνει για δάνειο 15.000 ευρώ με επιτόκιο 7% σε 5 χρόνια;" to "15000 με 7% για 5 χρόνια",
    )

    override val hints = beginnings(
        "δανει|δοση|δοσεισ|δοσεων|στεγαστικ|καταναλωτικ|επιτοκι|τοκο[συι]?(?![\\p{L}])|τοκουσ|τοκων|ανατοκισμ|προθεσμιακ|καταθεσ|καταθετ|αποταμιευ|στην τραπεζα|επενδυ|" +
            "loan|mortgage|instal|monthly payment|interest|compound|apr(?![\\p{L}])|savings|deposit|invest|in the bank",
    )
    private val saving = beginnings("ανατοκισμ|καταθεσ|καταθετ|προθεσμιακ|αποταμιευ|επενδυ|στην τραπεζα|θα εχω|θα γινουν|savings|deposit|invest|compound|grow|will i have|in the bank")
    private val lending = beginnings("δανει|δοση|δοσεισ|δοσεων|στεγαστικ|καταναλωτικ|loan|mortgage|instal|monthly payment|borrow")

    override fun fits(task: String): Boolean = flat(task).let { hints.containsMatchIn(it) && rate.containsMatchIn(it) }

    /** With an amount, a rate and a time: then there is a sum to do. What rates are these days is another question. */
    override suspend fun certain(task: String): Boolean = flat(task).let { flat ->
        val taken = listOfNotNull(rate.find(flat)?.range, time.find(flat)?.range)
        taken.size == 2 && money.findAll(flat).any { match -> taken.none { match.range.first <= it.last && it.first <= match.range.last } }
    }

    override fun says(answer: String, found: String, task: String): Boolean = Facts.said(answer, found.substringAfter(": ").substringBefore(". "))

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val flat = flat(input)
        val rated = rate.find(flat)
        val percent = rated?.let { match -> match.groupValues.drop(1).first { it.isNotEmpty() }.replace(',', '.').toBigDecimalOrNull() }
        val length = time.find(flat)
        val months = length?.let { match ->
            val count = match.groupValues[1].toIntOrNull() ?: numbers[match.groupValues[1]] ?: return@let null
            if (years.matches(match.groupValues[2])) count * 12 else count
        }
        // The amount is the biggest number that is neither the rate nor the time.
        val taken = listOfNotNull(rated?.range, length?.range)
        val amount = money.findAll(flat).filter { match -> taken.none { match.range.first <= it.last && it.first <= match.range.last } }.mapNotNull { match ->
            val worth = Figures.worth(match.groupValues[1], greek) ?: return@mapNotNull null
            when {
                match.groupValues[2].isEmpty() -> worth
                match.groupValues[2].startsWith("εκατομ") || match.groupValues[2].startsWith("mil") -> worth * BigDecimal(1_000_000)
                else -> worth * BigDecimal(1_000)
            }
        }.maxOrNull()
        val missing = listOfNotNull(
            say(greek, "the amount", "το ποσό").takeIf { amount == null || amount.signum() <= 0 },
            say(greek, "the rate, like 4.5%", "το επιτόκιο, π.χ. 4,5%").takeIf { percent == null },
            say(greek, "for how many years or months", "για πόσα χρόνια ή μήνες").takeIf { months == null || months <= 0 },
        )
        if (missing.isNotEmpty()) return aside(greek, "To work this out I need ", "Για να το υπολογίσω χρειάζομαι ") + missing.joinToString(say(greek, " and ", " και ")) + "."
        amount!!
        percent!!
        months!!
        if (months > 1_200 || percent > BigDecimal(100) || amount > BigDecimal("1e13")) {
            return aside(greek, "These numbers are beyond what a loan or a deposit can be.", "Αυτά τα νούμερα δεν είναι δανείου ή κατάθεσης.")
        }
        fun euros(value: BigDecimal) = Facts.written(value, greek, 2, apart = 4).let { written ->
            // Cents are two digits or none.
            if (written.contains(if (greek) ',' else '.') && written.substringAfterLast(if (greek) ',' else '.').length == 1) written + "0" else written
        }
        val rateSaid = Facts.written(percent, greek, 3) + "%"
        val timeSaid = when {
            months % 12 == 0 -> (months / 12).let { "$it " + say(greek, if (it == 1) "year" else "years", if (it == 1) "χρόνο" else "χρόνια") }
            else -> "$months " + say(greek, if (months == 1) "month" else "months", if (months == 1) "μήνα" else "μήνες")
        }
        val yearly = percent.divide(BigDecimal(100), EXACT)
        return when {
            lending.containsMatchIn(flat) || !saving.containsMatchIn(flat) && !simple.containsMatchIn(flat) -> {
                val monthly = yearly.divide(BigDecimal(12), EXACT)
                val instalment = if (monthly.signum() == 0) amount.divide(BigDecimal(months), EXACT) else {
                    val growth = (BigDecimal.ONE + monthly).pow(months, EXACT)
                    amount * monthly * growth / (growth - BigDecimal.ONE)
                }.setScale(2, RoundingMode.HALF_UP)
                val all = instalment * BigDecimal(months)
                say(
                    greek,
                    "A loan of ${euros(amount)} at $rateSaid over $timeSaid: ${euros(instalment)} a month, in $months instalments. " +
                        "${euros(all)} in all, of which ${euros(all - amount)} is interest. With a rate that stays the same, without fees and levies.",
                    "Δάνειο ${euros(amount)} με $rateSaid για $timeSaid: δόση ${euros(instalment)} τον μήνα, σε $months δόσεις. " +
                        "Συνολικά ${euros(all)}, από τα οποία ${euros(all - amount)} είναι τόκοι. Με σταθερό επιτόκιο, χωρίς έξοδα και εισφορές.",
                )
            }
            saving.containsMatchIn(flat) -> {
                // Interest is added once a year, and for what is left of a year in proportion.
                val whole = months / 12
                val rest = BigDecimal(months % 12).divide(BigDecimal(12), EXACT)
                val grown = (amount * (BigDecimal.ONE + yearly).pow(whole, EXACT) * (BigDecimal.ONE + yearly * rest)).setScale(2, RoundingMode.HALF_UP)
                say(
                    greek,
                    "${euros(amount)} at $rateSaid a year for $timeSaid: ${euros(grown)} in the end, of which ${euros(grown - amount)} is interest. " +
                        "With interest added once a year, before tax.",
                    "${euros(amount)} με $rateSaid τον χρόνο για $timeSaid: στο τέλος ${euros(grown)}, από τα οποία ${euros(grown - amount)} είναι τόκοι. " +
                        "Με ανατοκισμό μία φορά τον χρόνο, πριν από τον φόρο.",
                )
            }
            else -> {
                val interest = (amount * yearly * BigDecimal(months) / BigDecimal(12)).setScale(2, RoundingMode.HALF_UP)
                say(
                    greek,
                    "Interest on ${euros(amount)} at $rateSaid a year for $timeSaid: ${euros(interest)}, which makes ${euros(amount + interest)} in all. Simple interest, before tax.",
                    "Τόκος για ${euros(amount)} με $rateSaid τον χρόνο για $timeSaid: ${euros(interest)}, δηλαδή ${euros(amount + interest)} συνολικά. Απλός τόκος, πριν από τον φόρο.",
                )
            }
        }
    }

    private companion object {
        val EXACT = MathContext(30, RoundingMode.HALF_EVEN)
        const val FIGURE = "[0-9]+(?:[.,][0-9]+)?"

        /** 4,5%, 4.5 percent, with a rate of 4,5. */
        val rate = Regex("(?iu)($FIGURE) ?(?:%|τοισ εκατο|percent|per cent)|(?:επιτοκιο|rate)(?: of| at| ειναι)? ($FIGURE)")
        const val YEARS = "χρονια|χρονο|χρονων|ετη|ετων|ετοσ|years?"
        val years = Regex(YEARS)
        val numbers = mapOf(
            "ενα" to 1, "εναν" to 1, "δυο" to 2, "τρια" to 3, "τεσσερα" to 4, "πεντε" to 5, "εξι" to 6, "επτα" to 7, "οκτω" to 8, "δεκα" to 10, "δεκαπεντε" to 15,
            "εικοσι" to 20, "τριαντα" to 30, "one" to 1, "a" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "ten" to 10, "fifteen" to 15, "twenty" to 20, "thirty" to 30,
        )
        val time = Regex("(?iu)(?<![\\p{L}\\p{N}_.,])([0-9]{1,4}|" + numbers.keys.sortedByDescending { it.length }.joinToString("|") + ") ($YEARS|μηνεσ|μηνα|μηνων|months?|δοσεισ|δοσεων|instal?ments|payments)(?![\\p{L}])")
        val money = Regex("(?iu)(?<![\\p{L}\\p{N}_.,])([0-9]+(?:[.,][0-9]+)*) ?(χιλιαδεσ|χιλιαρικα|χιλ\\.|thousand|k(?![\\p{L}])|εκατομμυρι\\p{L}*|millions?|)")
        val simple = beginnings("τοκο[συι]?(?![\\p{L}])|τοκουσ|τοκων|interest")
    }
}

/** Dice, coins, draws and passwords. A model that is asked for chance says what it has read most often. */
class Luck(private val chance: Random = SecureRandom()) : Sense() {
    override val name = "random"
    override val title = "Chance" to "Τύχη"
    override val about = "rolls dice, flips a coin, picks a number or one of several names by chance, and makes up a password. Give what to draw."
    override val shown = listOf("Roll two dice." to "two dice", "Διάλεξε στην τύχη: Άννα, Βασίλης ή Γιώργος;" to "Άννα, Βασίλης, Γιώργος")

    override val hints = beginnings(
        "(?:$THROW) (?:[\\p{L}0-9]+ ){0,2}(?:ζαρι|κερμα|νομισμα|dice|die(?![\\p{L}])|coin)|κορωνα (?:η |-)?γραμματα|heads or tails|flip a coin|coin (?:toss|flip)|" +
            "τυχαι[\\p{L}]* (?:αριθμ|νουμερ|κωδικ|ονομα|επιλογ|σειρα|καρτα|ψηφι)|(?:αριθμ|νουμερ|κωδικ|ονομα)[\\p{L}]* (?:στην τυχη|τυχαι)|στην τυχη|κληρωσε|κανε (?:μια )?κληρωση|" +
            "(?:διαλεξε|πεσ|δωσε|βγαλε)(?: μου)? (?:εναν |ενα )(?:[\\p{L}]+ )?(?:αριθμο|νουμερο)|" +
            "(?:αριθμ|νουμερ|στηλη|δελτιο)[\\p{L}]* (?:[\\p{L}]+ ){0,3}(?:τζοκερ|λοττο)|(?:τζοκερ|λοττο) (?:[\\p{L}]+ ){0,3}(?:αριθμ|νουμερ)|" +
            "δυνατο κωδικο|ισχυρο κωδικο|(?:φτιαξε|δωσε|βγαλε|προτεινε)(?: μου)? (?:εναν |ενα )?(?:νεο |καινουργιο |ασφαλη )?(?:κωδικο|συνθηματικο)|" +
            "random (?:number|name|password|pick|choice|order|card|winner|digit|integer)|raffle|at random|randomly|pick (?:a|one) (?:number|name|card|winner)|pick (?:me )?(?:a|some) (?:[a-z]+ )?numbers?|(?:numbers?|picks?) for (?:the )?(?:lottery|lotto|joker)|draw lots|" +
            "(?:generate|make|create|give|suggest) (?:me )?(?:a |an )?(?:new |strong |secure |random |good )?password|strong password",
    )

    /** What to draw from may be anything: names, things, places. */
    override fun fits(task: String): Boolean = flat(task).let { hints.containsMatchIn(it) && !general(it) }

    override val terms get() = listOf(
        password, coin, dice, joker, lotto, between, number, lengthSaid,
        beginnings(
            "$THROW|παιξε|φορεσ|φορα|δυο|τρια|τεσσερα|πεντε|εξι|τυχαι|τυχη|χαρακτηρ|ψηφι|γραμματ|συμβολ|μηκοσ|ασφαλ|δυνατ|ισχυρ|νεο|καινουργι|φτιαξε|βγαλε|διαλεξε|προτεινε|" +
                "play|times|once|twice|two|three|four|five|six|random|characters?|digits?|letters?|symbols?|long|length|secure|strong|new|generate|make|create|suggest|pick|choose",
        ),
    )

    /**
     * With nothing in it but what to throw or to make up, or with names to draw from, which are whatever they
     * are. What the odds of two sixes are is a question with dice in it and none for them.
     */
    override suspend fun certain(task: String): Boolean = left(task).isEmpty() || drawing.containsMatchIn(flat(task)) && names(task).size >= 2
    private val drawing = beginnings("στην τυχη|τυχαια|κληρωσε|κανε (?:μια )?κληρωση|διαλεξε|at random|randomly|draw lots|raffle|pick (?:one|a winner)|choose (?:one|between)")

    /** What was drawn is in the answer as it was drawn. */
    override fun says(answer: String, found: String, task: String): Boolean = answer.contains(found.substringAfter(": ").trimEnd('.'))

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val flat = flat(input)
        fun count(pattern: Regex, most: Int): Int = pattern.find(flat)?.groupValues?.get(1)?.let { it.toIntOrNull() ?: words[it] }?.coerceIn(1, most) ?: 1
        return when {
            password.containsMatchIn(flat) -> {
                val length = (lengthSaid.find(flat)?.groupValues?.get(1)?.toIntOrNull() ?: 16).coerceIn(8, 64)
                // One of each kind, so that every form takes it, and then whatever comes.
                val picked = (kinds.map { it[chance.nextInt(it.length)] } + List(length - kinds.size) { kinds.joinToString("").let { all -> all[chance.nextInt(all.length)] } }).toMutableList()
                for (index in picked.indices.reversed()) {
                    val other = chance.nextInt(index + 1)
                    picked[index] = picked[other].also { picked[other] = picked[index] }
                }
                say(greek, "A password of $length characters: ", "Κωδικός με $length χαρακτήρες: ") + picked.joinToString("")
            }
            // A die and a coin may be thrown with one word, and then both are, in the order in which they were asked for.
            coin.containsMatchIn(flat) || dice.containsMatchIn(flat) -> listOf(coin, dice).mapNotNull { it.find(flat) }.sortedBy { it.range.first }.joinToString("\n") { thrown ->
                if (coin.matchesAt(flat, thrown.range.first)) {
                    say(greek, "The coin says: ", "Το κέρμα έδειξε: ") + if (chance.nextBoolean()) say(greek, "heads", "κορώνα") else say(greek, "tails", "γράμματα")
                } else {
                    val dots = List(count(diceCount, 10)) { chance.nextInt(6) + 1 }
                    if (dots.size == 1) say(greek, "The die shows: ", "Το ζάρι έφερε: ") + dots[0]
                    else say(greek, "The dice show: ", "Τα ζάρια έφεραν: ") + dots.joinToString(say(greek, " and ", " και ")) + say(greek, ", which makes ", ", σύνολο ") + dots.sum()
                }
            }
            joker.containsMatchIn(flat) -> {
                val five = drawn(45, 5)
                say(greek, "Numbers for Joker: ", "Αριθμοί για Τζόκερ: ") + five.joinToString(", ") + say(greek, " and joker ", " και τζόκερ ") + (chance.nextInt(20) + 1)
            }
            lotto.containsMatchIn(flat) -> say(greek, "Numbers for Lotto: ", "Αριθμοί για Λόττο: ") + drawn(49, 6).joinToString(", ")
            else -> {
                val range = between.find(flat)
                val names = names(input)
                when {
                    range != null -> {
                        val low = minOf(range.groupValues[1].toLong(), range.groupValues[2].toLong())
                        val high = maxOf(range.groupValues[1].toLong(), range.groupValues[2].toLong())
                        val picked = low + (chance.nextDouble() * (high - low + 1)).toLong().coerceAtMost(high - low)
                        say(greek, "A number from $low to $high: ", "Αριθμός από $low έως $high: ") + picked
                    }
                    names.size >= 2 -> say(greek, "Drawn from ${names.size}: ", "Η κλήρωση ανάμεσα σε ${names.size} έβγαλε: ") + names[chance.nextInt(names.size)]
                    number.containsMatchIn(flat) -> say(greek, "A number from 1 to 100: ", "Αριθμός από 1 έως 100: ") + (chance.nextInt(100) + 1)
                    else -> say(
                        greek,
                        "Tell me what to draw: a die, a coin, a number from one to another, or one of several names.",
                        "Πες μου τι να κληρώσω: ζάρι, κέρμα, αριθμό από κάπου έως κάπου, ή ένα από κάποια ονόματα.",
                    )
                }
            }
        }
    }

    private fun drawn(of: Int, many: Int): List<Int> {
        val left = (1..of).toMutableList()
        return List(many) { left.removeAt(chance.nextInt(left.size)) }.sorted()
    }

    /** What to draw from: what stands after a colon, or the names that commas and "or" set apart. */
    private fun names(input: String): List<String> {
        val list = (if (':' in input) input.substringAfter(':') else input.replace(lead, "")).trim().trimEnd('.', ';', '?', '!', ';')
        return list.split(separators).map { it.trim().trim('"', '«', '»', '“', '”') }.filter { it.isNotEmpty() && it.length <= 60 }.takeIf { it.size >= 2 }.orEmpty()
    }

    private companion object {
        const val THROW = "ριξε|ριξτε|ριξω|ριχνω|πεταξε|στριψε|roll|throw|toss|flip"
        val number = beginnings("αριθμ|νουμερ|number")
        val kinds = listOf("abcdefghijkmnopqrstuvwxyz", "ABCDEFGHJKLMNPQRSTUVWXYZ", "23456789", "!@#%&*-_=+?")
        val password = beginnings("κωδικο|συνθηματικο|password")
        val lengthSaid = Regex("([0-9]{1,3}) ?(?:χαρακτηρ|ψηφι|γραμματ|character|letter|digit|long)")
        val coin = beginnings("κορωνα (?:η |-)?γραμματα|κερμα|νομισμα|coin|heads or tails")
        val dice = beginnings("ζαρι|dice|die(?![\\p{L}])")
        val words = mapOf("ενα" to 1, "δυο" to 2, "τρια" to 3, "τεσσερα" to 4, "πεντε" to 5, "εξι" to 6, "one" to 1, "a" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6)
        val diceCount = Regex("(?iu)(?<![\\p{L}\\p{N}])([0-9]{1,2}|ενα|δυο|τρια|τεσσερα|πεντε|εξι|one|two|three|four|five|six) (?:ζαρι|dice|die)")
        val joker = beginnings("τζοκερ|joker")
        val lotto = beginnings("λοττο|lotto|lottery")
        val between = Regex("(?iu)(?:απο|μεταξυ|αναμεσα σε|αναμεσα στο|from|between) ?(?:το |του )?(-?[0-9]{1,9}) (?:εωσ|μεχρι|ωσ|και|to|and|until)(?: το| του)? ?(-?[0-9]{1,9})")

        /** What stands in front of the names in a task without a colon. */
        val lead = Regex("(?iu)^.*?(?:στην τύχη|στην τυχη|τυχαία|τυχαια|at random|randomly|ανάμεσα σε|αναμεσα σε|between|from|μεταξύ|μεταξυ)(?: έναν| ένα| μία| μια| one| a)?(?: από| απο| of)?(?: τους| τις| τα| the)?")
        val separators = Regex("(?iu)\\s*(?:,|;|\\n|(?<![\\p{L}])(?:ή|or|και|and)(?![\\p{L}]))\\s*")
    }
}

/**
 * Counts and sorts what a text is made of. A model reads pieces of words and not letters: asked how
 * many times a letter is in a word, it guesses.
 */
class Letters : Sense() {
    override val name = "words"
    override val title = "Text" to "Κείμενο"
    override val about = "counts the words and the letters of a text, counts a letter in a word, sorts a list, and writes a text backwards or in capitals. Give the text."
    override val shown = listOf("How many times is the letter r in strawberry?" to "r in strawberry", "Βάλε σε αλφαβητική σειρά: μήλο, αχλάδι, κεράσι" to "μήλο, αχλάδι, κεράσι")

    override val hints = beginnings(
        "ποσεσ λεξεισ|ποσα γραμματα|ποσουσ χαρακτηρεσ|ποσοι χαρακτηρεσ|ποσα ψηφια|ποσεσ προτασεισ|μετρησε|αλφαβητικ|ταξινομησε|βαλε σε σειρα|αναποδα|αντιστροφ|αντιστρεψ|" +
            "με κεφαλαια|σε κεφαλαια|με μικρα|σε πεζα|" +
            "how many words|how many letters|how many characters|how many sentences|count the|word count|alphabetical|alphabetically|sort|" +
            "reverse|backwards|uppercase|lowercase|in capitals|capital letters",
    )

    /** With the text that it is about: how long an essay should be is no count. */
    override fun fits(task: String): Boolean = flat(task).let { letterIn.containsMatchIn(it) || hints.containsMatchIn(it) && within(Flat(task)) != null }

    /** A text is given, and what to do with it is said. */
    override suspend fun certain(task: String): Boolean = true

    override fun says(answer: String, found: String, task: String): Boolean = if ('\n' in found || found.length > 200) answer.contains(found.substringAfter(":").trim()) else Facts.said(answer, found.substringAfter(":"))

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val read = Flat(input)
        val flat = read.flat
        fun quoted(text: String) = if (greek) "«$text»" else "\"$text\""

        // A letter, or a piece of a word, in a word or a text.
        letterIn.find(flat)?.let { match ->
            val index = (1..match.groupValues.size - 1 step 2).first { match.groupValues[it].isNotEmpty() }
            val piece = match.groupValues[index]
            val whole = within(read) ?: read.cut(match.groups[index + 1]!!.range)
            val times = flat(whole).windowed(piece.length).count { it == piece }
            val what = if (piece.length == 1) say(greek, "the letter", "το γράμμα") else say(greek, "the piece", "το κομμάτι")
            return say(
                greek,
                "In ${quoted(clipped(whole, 80))}, $what ${quoted(piece)} is there ${times(times, false)}.",
                "Στο ${quoted(clipped(whole, 80))} $what ${quoted(piece)} υπάρχει ${times(times, true)}.",
            )
        }
        val text = within(read) ?: return aside(
            greek,
            "Give me the text after a colon or in quotes, and I count it, sort it or turn it round.",
            "Δώσε μου το κείμενο μετά από άνω-κάτω τελεία ή μέσα σε εισαγωγικά, για να το μετρήσω, να το ταξινομήσω ή να το γυρίσω.",
        )
        return when {
            sorting.containsMatchIn(flat) -> {
                val items = text.split(Regex("\\s*(?:,|;|\\n)\\s*")).map { it.trim() }.filter { it.isNotEmpty() }.let { parts -> if (parts.size >= 2) parts else text.split(Regex("\\s+")).filter { it.isNotEmpty() } }
                val numbers = items.map { if (Figures.number.matches(it)) Figures.worth(it, greek) else null }
                val down = descending.containsMatchIn(flat)
                val sorted = if (numbers.all { it != null }) items.zip(numbers).sortedBy { it.second!! }.map { it.first } else items.sortedWith(compareBy<String> { flat(it) }.thenBy { it })
                say(greek, if (down) "From the last to the first: " else "In order: ", if (down) "Από το τέλος προς την αρχή: " else "Με τη σειρά: ") + (if (down) sorted.reversed() else sorted).joinToString(", ")
            }
            reversing.containsMatchIn(flat) -> say(greek, "Backwards: ", "Ανάποδα: ") + backwards(text)
            upper.containsMatchIn(flat) -> say(greek, "In capitals: ", "Με κεφαλαία: ") + capitals(text)
            lower.containsMatchIn(flat) -> say(greek, "In small letters: ", "Με μικρά: ") + text.lowercase()
            else -> {
                val words = word.findAll(text).count()
                val letters = text.count { it.isLetter() }
                val sentences = text.split(Regex("[.!?;;…]+(?:\\s+|$)")).count { part -> part.any { it.isLetterOrDigit() } }
                val spaces = text.count { it.isWhitespace() }
                if (words == 1 && text.all { it.isLetter() }) {
                    return say(greek, "The word ${quoted(text)} has $letters ${if (letters == 1) "letter" else "letters"}.", "Η λέξη ${quoted(text)} έχει $letters ${if (letters == 1) "γράμμα" else "γράμματα"}.")
                }
                say(
                    greek,
                    "The text has $words ${if (words == 1) "word" else "words"}, $letters ${if (letters == 1) "letter" else "letters"} and ${text.length} characters (${text.length - spaces} without spaces), in $sentences ${if (sentences == 1) "sentence" else "sentences"}.",
                    "Το κείμενο έχει $words ${if (words == 1) "λέξη" else "λέξεις"}, $letters ${if (letters == 1) "γράμμα" else "γράμματα"} και ${text.length} χαρακτήρες (${text.length - spaces} χωρίς τα κενά), σε $sentences ${if (sentences == 1) "πρόταση" else "προτάσεις"}.",
                )
            }
        }
    }

    private fun times(count: Int, greek: Boolean): String = when {
        greek -> if (count == 1) "1 φορά" else "$count φορές"
        count == 1 -> "once"
        count == 2 -> "twice"
        else -> "$count times"
    }

    /**
     * A text in capitals, as Greek writes them: without the accent, which a capital carries only
     * where it begins a word that is otherwise small. The lone "ή" keeps it, to be told from "η".
     */
    private fun capitals(text: String): String = word.replace(text) { match ->
        val upper = match.value.uppercase()
        if (flat(match.value) == "η" && match.value != flat(match.value)) upper else {
            val apart = java.text.Normalizer.normalize(upper, java.text.Normalizer.Form.NFD)
            val bare = StringBuilder(apart.length)
            apart.forEachIndexed { index, char ->
                // The accent of a Greek letter, and not the two dots that may stand beside it.
                val greek = apart.substring(0, index).lastOrNull { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }?.let { it in 'Α'..'Ω' } == true
                if (!(char == '\u0301' && greek)) bare.append(char)
            }
            java.text.Normalizer.normalize(bare, java.text.Normalizer.Form.NFC)
        }
    }

    /** A text backwards, with every sign that is made of two halves left whole. */
    private fun backwards(text: String): String {
        val marks = ArrayList<String>()
        var index = 0
        while (index < text.length) {
            val end = text.offsetByCodePoints(index, 1)
            var next = end
            // An accent that stands by itself belongs to the letter before it.
            while (next < text.length && Character.getType(text.codePointAt(next)) == Character.NON_SPACING_MARK.toInt()) next = text.offsetByCodePoints(next, 1)
            marks += text.substring(index, next)
            index = next
        }
        return marks.reversed().joinToString("")
    }

    /** What the task is about: what stands in quotes, or after a colon. */
    private fun within(read: Flat): String? {
        quotes.find(read.text)?.let { match -> return match.groupValues.drop(1).first { it.isNotEmpty() }.trim() }
        val colon = read.text.indexOf(':')
        if (colon >= 0 && colon < read.text.length - 1) read.text.substring(colon + 1).trim().takeIf { it.isNotEmpty() }?.let { return it }
        // "The word thalassa".
        return theWord.find(read.flat)?.let { read.cut(it.groups[1]!!.range) }
    }

    private companion object {
        val word = Regex("[\\p{L}\\p{N}]+(?:['’-][\\p{L}\\p{N}]+)*")
        val quotes = Regex("«([^»]{1,4000})»|“([^”]{1,4000})”|\"([^\"]{1,4000})\"")
        const val L = "([\\p{L}]{1,3})"
        const val W = "([\\p{L}\\p{N}'’-]{2,60})"

        /** "how many r's in strawberry", "πόσες φορές υπάρχει το ρ στη λέξη καρπούζι", "πόσα α έχει η λέξη θάλασσα". */
        val letterIn = Regex(
            "(?iu)how many (?:times (?:is|does|do) (?:the )?(?:letters? )?)?[\"'«]?$L[\"'»]?(?:'?s)? (?:are |is |appears? |occurs? )?(?:there )?in (?:the )?(?:word |name )?[\"'«]?$W" +
                "|ποσεσ φορεσ (?:υπαρχει |εχει |εμφανιζεται |βρισκεται )?(?:το )?(?:γραμμα )?[\"'«]?$L[\"'»]? (?:υπαρχει |εμφανιζεται |βρισκεται )?(?:στην?|στο|μεσα στην?|μεσα στο) (?:λεξη |ονομα )?[\"'«]?$W" +
                "|ποσα [\"'«]?$L[\"'»]? (?:εχει|υπαρχουν) (?:η|το|στην?|στο) (?:λεξη |ονομα )?[\"'«]?$W",
        )
        val theWord = Regex("(?iu)(?<![\\p{L}])(?:λεξη|ονομα|word|name) [\"'«]?$W")
        val sorting = beginnings("αλφαβητικ|ταξινομησε|βαλε σε σειρα|alphabetical|alphabetically|sort|order")
        val descending = beginnings("φθινουσα|αντιστροφη σειρα|απο το ω|descending|reverse order|z to a")
        val reversing = beginnings("αναποδα|αντιστροφ|αντιστρεψ|reverse|backwards")
        val upper = beginnings("με κεφαλαια|σε κεφαλαια|κεφαλαια|uppercase|in capitals|capital letters|all caps")
        val lower = beginnings("με μικρα|σε πεζα|πεζα|lowercase|small letters")
    }
}
