package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.ToolException
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** A kind of money: what it is called, and how it is found in a task that is read flat. */
internal class Coin(
    val code: String,
    val english: Pair<String, String>,
    val greek: Pair<String, String>,
    names: String,
    /** The sign that stands for it next to a number. */
    val sign: String = "",
    /** Its code is a word as well, and counts only where it is written in capitals. */
    shouted: Boolean = false,
) {
    /** What it is called, and its code where that is no word. */
    val names: String = if (shouted) names else "$names|${code.lowercase()}"
    val known: Regex = wholeWords(this.names)

    /** Its code where that is a word as well, to be looked at as it is written. */
    val shout: Regex? = if (shouted) wholeWords(code.lowercase()) else null

    fun name(amount: BigDecimal, greek: Boolean): String {
        val one = amount.compareTo(BigDecimal.ONE) == 0
        return if (greek) (if (one) this.greek.first else this.greek.second) else (if (one) english.first else english.second)
    }
}

/** The money of the world that the European Central Bank says a rate for, and the euro itself. */
internal object Money {
    private const val K = "κορ[ωο]ν\\p{L}+"

    val euro = Coin("EUR", "euro" to "euros", "ευρώ" to "ευρώ", "ευρω|ευρωπουλ\\p{L}*|euros?", "€")
    val dollar = Coin("USD", "US dollar" to "US dollars", "δολάριο ΗΠΑ" to "δολάρια ΗΠΑ", "(?:αμερικανικ\\p{L}+ )?δολαρι\\p{L}*(?: ηπα| αμερικησ)?|(?:us |american )?dollars?|bucks", "$")

    val all: List<Coin> = listOf(
        euro,
        dollar,
        Coin("GBP", "British pound" to "British pounds", "λίρα Αγγλίας" to "λίρες Αγγλίας", "(?:αγγλικ\\p{L}+ |βρετανικ\\p{L}+ )?λιρ(?:α|εσ|ασ|ων)(?: αγγλιασ| στερλιν\\p{L}*)?|στερλιν\\p{L}*|(?:british )?pounds?(?: sterling)?|sterling|quid", "£"),
        Coin("CHF", "Swiss franc" to "Swiss francs", "ελβετικό φράγκο" to "ελβετικά φράγκα", "(?:ελβετικ\\p{L}+ )?φραγκ\\p{L}*(?: ελβετιασ)?|(?:swiss )?francs?"),
        Coin("JPY", "Japanese yen" to "Japanese yen", "γιεν Ιαπωνίας" to "γιεν Ιαπωνίας", "γιεν(?: ιαπωνιασ)?|(?:japanese )?yen", "¥"),
        Coin("TRY", "Turkish lira" to "Turkish liras", "τουρκική λίρα" to "τουρκικές λίρες", "τουρκικ\\p{L}+ λιρ\\p{L}+|λιρ\\p{L}+ τουρκιασ|turkish liras?", shouted = true),
        Coin("CAD", "Canadian dollar" to "Canadian dollars", "δολάριο Καναδά" to "δολάρια Καναδά", "δολαρι\\p{L}* καναδα|καναδικ\\p{L}+ δολαρι\\p{L}*|canadian dollars?"),
        Coin("AUD", "Australian dollar" to "Australian dollars", "δολάριο Αυστραλίας" to "δολάρια Αυστραλίας", "δολαρι\\p{L}* αυστραλιασ|αυστραλιανικ\\p{L}+ δολαρι\\p{L}*|australian dollars?"),
        Coin("NZD", "New Zealand dollar" to "New Zealand dollars", "δολάριο Νέας Ζηλανδίας" to "δολάρια Νέας Ζηλανδίας", "δολαρι\\p{L}* νεασ ζηλανδιασ|new zealand dollars?"),
        Coin("HKD", "Hong Kong dollar" to "Hong Kong dollars", "δολάριο Χονγκ Κονγκ" to "δολάρια Χονγκ Κονγκ", "δολαρι\\p{L}* χονγκ κονγκ|hong kong dollars?"),
        Coin("SGD", "Singapore dollar" to "Singapore dollars", "δολάριο Σιγκαπούρης" to "δολάρια Σιγκαπούρης", "δολαρι\\p{L}* σιγκαπουρησ|singapore dollars?"),
        Coin("SEK", "Swedish krona" to "Swedish kronor", "σουηδική κορόνα" to "σουηδικές κορόνες", "σουηδικ\\p{L}+ $K|$K σουηδιασ|swedish kron\\p{L}+"),
        Coin("NOK", "Norwegian krone" to "Norwegian kroner", "νορβηγική κορόνα" to "νορβηγικές κορόνες", "νορβηγικ\\p{L}+ $K|$K νορβηγιασ|norwegian kron\\p{L}+"),
        Coin("DKK", "Danish krone" to "Danish kroner", "δανική κορόνα" to "δανικές κορόνες", "δαν(?:ικ|εζικ)\\p{L}+ $K|$K δανιασ|danish kron\\p{L}+"),
        Coin("ISK", "Icelandic krona" to "Icelandic kronur", "ισλανδική κορόνα" to "ισλανδικές κορόνες", "ισλανδικ\\p{L}+ $K|$K ισλανδιασ|icelandic kron\\p{L}+"),
        Coin("CZK", "Czech koruna" to "Czech korunas", "τσεχική κορόνα" to "τσεχικές κορόνες", "τσεχικ\\p{L}+ $K|$K τσεχιασ|czech (?:korunas?|crowns?)"),
        Coin("PLN", "Polish zloty" to "Polish zlotys", "ζλότι Πολωνίας" to "ζλότι Πολωνίας", "ζλοτι(?: πολωνιασ)?|(?:polish )?zloty(?:s|ch)?"),
        Coin("HUF", "Hungarian forint" to "Hungarian forints", "φιορίνι Ουγγαρίας" to "φιορίνια Ουγγαρίας", "φιορινι\\p{L}*(?: ουγγαριασ)?|(?:hungarian )?forints?"),
        Coin("RON", "Romanian leu" to "Romanian lei", "λέου Ρουμανίας" to "λέι Ρουμανίας", "λε[ιο]υ? ρουμανιασ|ρουμανικ\\p{L}+ λε[ιο]\\p{L}*|romanian le[ui]"),
        Coin("CNY", "Chinese yuan" to "Chinese yuan", "γουάν Κίνας" to "γουάν Κίνας", "γι?ουαν(?: κινασ)?|(?:chinese )?yuan|renminbi|rmb"),
        Coin("INR", "Indian rupee" to "Indian rupees", "ρουπία Ινδίας" to "ρουπίες Ινδίας", "ρουπι\\p{L}+(?: ινδιασ)?|(?:indian )?rupees?"),
        Coin("IDR", "Indonesian rupiah" to "Indonesian rupiah", "ρουπία Ινδονησίας" to "ρουπίες Ινδονησίας", "ρουπι\\p{L}+ ινδονησιασ|(?:indonesian )?rupiahs?"),
        Coin("KRW", "South Korean won" to "South Korean won", "γουόν Νότιας Κορέας" to "γουόν Νότιας Κορέας", "γουον(?: (?:νοτιασ )?κορεασ)?|(?:south )?korean won"),
        Coin("MXN", "Mexican peso" to "Mexican pesos", "πέσο Μεξικού" to "πέσος Μεξικού", "πεσοσ? μεξικου|μεξικανικ\\p{L}+ πεσοσ?|mexican pesos?"),
        Coin("PHP", "Philippine peso" to "Philippine pesos", "πέσο Φιλιππίνων" to "πέσος Φιλιππίνων", "πεσοσ? φιλιππινων|philippine pesos?", shouted = true),
        Coin("BRL", "Brazilian real" to "Brazilian reais", "ρεάλ Βραζιλίας" to "ρεάλ Βραζιλίας", "ρεαλ(?: βραζιλιασ)?|brazilian rea(?:l|is)"),
        Coin("ZAR", "South African rand" to "South African rand", "ραντ Νότιας Αφρικής" to "ραντ Νότιας Αφρικής", "ραντ(?: νοτιασ αφρικησ)?|(?:south african )?rands?"),
        Coin("ILS", "Israeli shekel" to "Israeli shekels", "σέκελ Ισραήλ" to "σέκελ Ισραήλ", "σεκελ(?: ισραηλ)?|(?:israeli )?shekels?"),
        Coin("THB", "Thai baht" to "Thai baht", "μπατ Ταϊλάνδης" to "μπατ Ταϊλάνδης", "μπατ(?: ταιλανδησ)?|(?:thai )?baht"),
        Coin("MYR", "Malaysian ringgit" to "Malaysian ringgit", "ρινγκίτ Μαλαισίας" to "ρινγκίτ Μαλαισίας", "ρινγκιτ(?: μαλαισιασ)?|(?:malaysian )?ringgits?"),
    )

    /** A piece of money in a task: where it stands in the task read flat, and which it is. */
    class Seen(val range: IntRange, val coin: Coin)

    private val signs = Regex("[€$£¥]")

    /** A number as it stands before money, with the word that makes thousands of it: 15.000, 2 χιλιάδες, 1.5 million. */
    private val figure = Regex("(?iu)(?<![\\p{L}\\p{N}_.,])([0-9]+(?:[.,][0-9]+)*)(?: ?(χιλιαδεσ|χιλιαρικα|thousand|k(?![\\p{L}])|εκατομμυρι\\p{L}*|millions?))?")

    /** Every number of a task and every word that makes thousands of one, for a tool that knows what to do with them. */
    val figures = Regex("(?iu)[0-9]+(?:[.,][0-9]+)*|(?<![\\p{L}])(?:χιλιαδεσ|χιλιαρικα|thousand|εκατομμυρι\\p{L}*|millions?)")

    /** The money that a task names, which is read as [read], in the order in which it names it. Of two names in one place, the longer counts. */
    fun seen(read: Flat, among: List<Coin> = all): List<Seen> {
        val flat = read.flat
        val found = ArrayList<Seen>()
        among.forEach { coin ->
            coin.known.findAll(flat).forEach { found += Seen(it.range, coin) }
            // "TRY" is money, and "try" is a word.
            coin.shout?.findAll(flat)?.forEach { if (read.cut(it.range) == coin.code) found += Seen(it.range, coin) }
        }
        signs.findAll(flat).forEach { sign -> among.firstOrNull { it.sign == sign.value }?.let { found += Seen(sign.range, it) } }
        val kept = ArrayList<Seen>()
        found.sortedWith(compareBy<Seen> { it.range.first }.thenByDescending { it.range.last }).forEach { one ->
            if (kept.none { one.range.first <= it.range.last && it.range.first <= one.range.last }) kept += one
        }
        return kept
    }

    /** An amount of some money, as a task says it: "100 δολάρια", "$100", "2 χιλιάδες ευρώ". */
    class Amount(val worth: BigDecimal, val of: Seen)

    /** The first amount of [flat] that stands next to one of the pieces of money that were [seen] in it. */
    fun amount(flat: String, seen: List<Seen>, greek: Boolean): Amount? = figure.findAll(flat).firstNotNullOfOrNull { number ->
        val written = Figures.worth(number.groupValues[1], greek) ?: return@firstNotNullOfOrNull null
        val worth = when {
            number.groupValues[2].isEmpty() -> written
            number.groupValues[2].startsWith("εκατομ") || number.groupValues[2].startsWith("mil") -> written * BigDecimal(1_000_000)
            else -> written * BigDecimal(1_000)
        }
        val end = number.range.last + 1
        val behind = seen.firstOrNull { it.range.first - end in 0..1 && flat.substring(end, it.range.first).isBlank() }
        val before = seen.firstOrNull { it.coin.sign.isNotEmpty() && number.range.first - it.range.last - 1 in 0..1 && flat.substring(it.range.last + 1, number.range.first).isBlank() && flat.substring(it.range.first, it.range.last + 1) == it.coin.sign }
        (behind ?: before)?.let { Amount(worth, it) }
    }

    val EXACT = MathContext(30, RoundingMode.HALF_EVEN)

    /** What something costs, with as many digits as say something: 88.012, 3,45, 0,3123, 0,00002134. */
    fun price(value: BigDecimal, greek: Boolean): String = when {
        value.abs() >= BigDecimal(1000) -> Facts.written(value, greek, 0, apart = 4)
        value.abs() >= BigDecimal.ONE -> cents(Facts.written(value, greek, 2, apart = 4), greek)
        value.signum() == 0 -> "0"
        else -> value.round(MathContext(4, RoundingMode.HALF_UP)).let { Facts.written(it, greek, maxOf(it.scale(), 0).coerceAtMost(12)) }
    }

    /** What one of a kind of money is worth in another: with four digits behind the comma, or the first four that say something. */
    fun rate(value: BigDecimal, greek: Boolean): String = when {
        value >= BigDecimal(100) -> Facts.written(value, greek, 2, apart = 4)
        value >= BigDecimal.ONE -> Facts.written(value, greek, 4, apart = 4)
        value.signum() == 0 -> "0"
        else -> value.round(MathContext(4, RoundingMode.HALF_UP)).let { Facts.written(it, greek, maxOf(it.scale(), 0).coerceAtMost(12)) }
    }

    /** Cents are two digits or none. */
    private fun cents(written: String, greek: Boolean): String {
        val mark = if (greek) ',' else '.'
        return if (written.contains(mark) && written.substringAfterLast(mark).length == 1) written + "0" else written
    }

    /** An amount of money in the words of its kind: "95,75 ευρώ", "1 US dollar". */
    fun told(amount: BigDecimal, coin: Coin, greek: Boolean): String = "${price(amount, greek)} ${coin.name(amount, greek)}"

    /** The same in few signs: "88.012 €", "$88,012", and with its code where it has no sign. */
    fun brief(amount: BigDecimal, coin: Coin, greek: Boolean): String = price(amount, greek).let {
        when {
            coin.sign.isEmpty() -> "$it ${coin.code}"
            greek -> "$it ${coin.sign}"
            else -> "${coin.sign}$it"
        }
    }

    /** What a question about money is made of besides the money: how much, worth, today. */
    val words = beginnings(
        "ισοτιμι|συναλλαγμ|τιμη|τιμεσ|αξια|αξιζ|κανει|κανουν|παει|πανε|βγαινει|βγαινουν|μετατρ|αλλαξ|ανταλλα|αγορα|πωληση|σημερα|παιρνω|δινω|νομισμα|νομισματ|ξενο|ξενα|κοστιζ|ισον|" +
            "exchange|rates?(?![\\p{L}])|worth|convert|conversion|change|buy|sell|today|currency|currencies|much|many|value|equals?|costs?|price|prices|into|get|current",
    )

    /** Why something costs what it costs, and what to do about it: nothing that a price answers. */
    val aside = beginnings(
        "γιατι|πωσ λειτουργ|πωσ δουλευ|πωσ γινεται|πωσ να|πωσ μπορω|ιστορια|τι ειναι (?:το|η|ο|τα|οι|ενα|μια)(?![\\p{L}])|ποιοσ |μεταφρασ|να αγορασω|να πουλησω|να επενδυσω|αξιζει να|συμφερει|προβλεψ|θα ανεβ|θα πεσ|θα παει|" +
            "why|how does|how do(?![\\p{L}])|how to|how can|history|what is an?(?![\\p{L}])|what are(?! the)|who |translate|should i|is it worth|predict|forecast|will (?:it|the|bitcoin)|explain|εξηγησ|συμβουλ|advice",
    )
}

/**
 * What a currency is worth in another, by the reference rates of the European Central Bank: free, without an
 * account, one file for everybody, so that nobody there learns what was asked. A model remembers a rate of
 * some year, and says it as if it were of today.
 */
class Currency(private val web: Web, private val clock: () -> Instant = Instant::now, private val zone: () -> ZoneId = ZoneId::systemDefault) : Sense() {
    override val name = "currency"
    override val title = "Currency" to "Συνάλλαγμα"
    override val about = "what one currency is worth in another today, by the rates of the European Central Bank: euros, dollars, pounds, francs, lira. Give the amount and the currencies."
    override val shown = listOf("How many euros are 250 dollars?" to "250 dollars in euros", "Πόσο έχει το δολάριο σήμερα;" to "δολάριο σε ευρώ")
    override val online = true
    override val live = true

    override fun ready(): Boolean = web.open()

    override val hints = beginnings(RATED, Money.all.joinToString("|") { it.names })

    override val terms get() = listOf(Money.figures, Money.words, Days.vocabulary)

    private class Wish(val amount: BigDecimal?, val from: Coin?, val to: Coin?, val seen: List<IntRange>)

    /** What the task has besides money and what is asked about money. Money that is written in capitals only is seen in the task as it is written. */
    private fun rest(task: String, wish: Wish): List<String> = Rest.of(flat(task), knows, wish.seen)

    private fun read(task: String): Wish? {
        val read = Flat(task)
        val flat = read.flat
        // A sovereign is a coin of gold, and what it costs is no rate of the pound. Nor is what a bitcoin costs.
        if (gold.containsMatchIn(flat) || Crypto.named(read)) return null
        val seen = Money.seen(read)
        val coins = seen.map { it.coin }.distinct()
        val amount = Money.amount(flat, seen, isGreek(task))
        val rated = rates.containsMatchIn(flat)
        val asks = asking.containsMatchIn(flat)
        val ranges = seen.map { it.range }
        return when {
            amount != null -> {
                val to = coins.firstOrNull { it !== amount.of.coin } ?: Money.euro.takeIf { amount.of.coin !== Money.euro && (asks || rated) } ?: return null
                Wish(amount.worth, amount.of.coin, to, ranges)
            }
            coins.size >= 2 -> Wish(null, coins[0], coins[1], ranges)
            coins.size == 1 && coins[0] !== Money.euro && (asks || rated) -> Wish(null, coins[0], Money.euro, ranges)
            rated -> Wish(null, null, null, ranges)
            else -> null
        }
    }

    /** Money, and next to nothing else: what a coffee costs in dollars is no question for a table of rates. */
    override fun fits(task: String): Boolean {
        val wish = read(task) ?: return false
        if (Money.aside.containsMatchIn(flat(task))) return false
        val read = Flat(task)
        return rest(task, wish).let { rest -> rest.size <= STRAY && rest.none { Names.capital(it, read, person = false) } }
    }

    override suspend fun certain(task: String): Boolean = read(task)?.let { rest(task, it).isEmpty() } ?: false

    override fun says(answer: String, found: String, task: String): Boolean = Facts.said(answer, found.lineSequence().firstOrNull().orEmpty().substringAfter(" = ").substringBefore(" · "))

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val wish = read(input) ?: return aside(
            greek,
            "Name the currencies, like: how many euros are 100 dollars?",
            "Πες μου τα νομίσματα, π.χ.: πόσα ευρώ είναι 100 δολάρια;",
        )
        val page = web.read(RATES, most = 40_000).text
        val rates = HashMap<String, BigDecimal>()
        rate.findAll(page).forEach { match -> match.groupValues[2].toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.let { rates[match.groupValues[1]] = it } }
        if (rates.isEmpty()) throw ToolException(Deed.Outcome.FAILED, "The rates of the European Central Bank could not be read.")
        rates["EUR"] = BigDecimal.ONE
        val today = clock().atZone(zone()).toLocalDate()
        val day = day.find(page)?.groupValues?.get(1)?.let {
            try {
                LocalDate.parse(it)
            } catch (e: DateTimeParseException) {
                null
            }
        }
        val source = say(greek, "Reference rates of the European Central Bank", "Ισοτιμίες αναφοράς της Ευρωπαϊκής Κεντρικής Τράπεζας") +
            (day?.let { ", " + Days.told(it, today, greek) }.orEmpty()) + ". " +
            say(greek, "A bank or an exchange office gives a little less.", "Σε τράπεζα ή ανταλλακτήριο η τιμή είναι λίγο χειρότερη.")

        fun worth(amount: BigDecimal, from: Coin, to: Coin): BigDecimal = amount * rates.getValue(to.code).divide(rates.getValue(from.code), Money.EXACT)
        val from = wish.from
        val to = wish.to
        if (from == null || to == null) {
            val shown = (if (greek) listOf("USD", "GBP", "CHF", "TRY", "JPY") else listOf("USD", "GBP", "CHF", "JPY", "CAD", "AUD")).mapNotNull { code -> Money.all.firstOrNull { it.code == code && code in rates } }
            return say(greek, "1 euro = ", "1 ευρώ = ") + shown.joinToString(" · ") { coin -> rates.getValue(coin.code).let { "${Money.rate(it, greek)} ${coin.name(it, greek)}" } } + ".\n" + source
        }
        listOf(from, to).firstOrNull { it.code !in rates }?.let { missing ->
            return aside(
                greek,
                "The European Central Bank gives no rate for the ${missing.english.first} (${missing.code}).",
                "Η Ευρωπαϊκή Κεντρική Τράπεζα δεν δίνει ισοτιμία για: ${missing.greek.first} (${missing.code}).",
            )
        }
        val one = BigDecimal.ONE
        fun pair(a: Coin, b: Coin) = worth(one, a, b).let { "1 ${a.name(one, greek)} = ${Money.rate(it, greek)} ${b.name(it, greek)}" }
        val each = pair(from, to) + " · " + pair(to, from) + "."
        val amount = wish.amount?.takeIf { it.compareTo(one) != 0 && it.signum() > 0 } ?: return "$each\n$source"
        if (amount > BigDecimal("1e15")) return aside(greek, "That is more money than there is.", "Τόσα χρήματα δεν υπάρχουν.")
        return "${Money.told(amount, from, greek)} = ${Money.told(worth(amount, from, to), to, greek)}.\n$each\n$source"
    }

    private companion object {
        const val RATES = "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml"
        val day = Regex("time=['\"]([0-9]{4}-[0-9]{2}-[0-9]{2})['\"]")
        val rate = Regex("currency=['\"]([A-Z]{3})['\"]\\s+rate=['\"]([0-9.]+)['\"]")
        const val RATED = "ισοτιμι|συναλλαγμ|exchange rates?|currency rates?|currencies|foreign exchange|forex"
        val rates = beginnings(RATED)
        val asking = beginnings(
            "ποσο εχει|ποσο παει|ποσο κανει|ποσο ειναι|ποσο αξιζει|ποσο κοστιζει|ποσα|ποσεσ|ποσουσ|τι τιμη|τιμη|ισοτιμι|σε ευρω|μετατρ|" +
                "how much|how many|what is the|what's the|whats the|worth|price|rate|convert|in euros?|to euros?|into",
        )
        val gold = beginnings("χρυσ|gold")
    }
}

/**
 * What a cryptocurrency costs at this moment, from the public prices of Coinbase: free and without an account.
 * All it gets to know is which one was asked about.
 */
class Crypto(private val web: Web, private val zone: () -> ZoneId = ZoneId::systemDefault) : Sense() {
    override val name = "crypto"
    override val title = "Crypto" to "Κρύπτο"
    override val about = "what a cryptocurrency costs right now, and how it moved in the last day: Bitcoin, Ethereum, Solana and others. Give its name."
    override val shown = listOf("What is the price of Bitcoin?" to "bitcoin", "Πόσο έχει το ethereum τώρα;" to "ethereum")
    override val online = true
    override val live = true

    override fun ready(): Boolean = web.open()

    override val hints = beginnings(GENERIC, tokens.joinToString("|") { it.names })

    override val terms get() = listOf(Money.figures, Money.words, Days.vocabulary, more)

    private class Wish(val tokens: List<Coin>, val amount: Money.Amount?, val quote: Coin?, val seen: List<IntRange>)

    private fun rest(task: String, wish: Wish): List<String> = Rest.of(flat(task), knows, wish.seen)

    private fun read(task: String): Wish? {
        val read = Flat(task)
        val flat = read.flat
        val seen = Money.seen(read, tokens)
        if (seen.isEmpty() && !generic.containsMatchIn(flat)) return null
        val money = Money.seen(read).filter { coin -> seen.none { coin.range.first <= it.range.last && it.range.first <= coin.range.last } }
        return Wish(seen.map { it.coin }.distinct(), Money.amount(flat, seen + money, isGreek(task)), money.firstOrNull()?.coin, (seen + money).map { it.range })
    }

    /** What one of them costs, and next to nothing else: not why it fell, and not whether to buy. */
    override fun fits(task: String): Boolean {
        val wish = read(task) ?: return false
        if (Money.aside.containsMatchIn(flat(task))) return false
        val read = Flat(task)
        return rest(task, wish).let { rest -> rest.size <= STRAY && rest.none { Names.capital(it, read, person = false) } }
    }

    override suspend fun certain(task: String): Boolean = read(task)?.let { rest(task, it).isEmpty() } ?: false

    override fun says(answer: String, found: String, task: String): Boolean =
        found.lineSequence().all { line -> Figures.number.find(line.substringAfter(": "))?.let { Facts.said(answer, it.value) } ?: true }

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val wish = read(input) ?: return aside(greek, "Name the cryptocurrency, like: what does Bitcoin cost?", "Πες μου ποιο κρυπτονόμισμα, π.χ.: πόσο έχει το Bitcoin;")
        // Where people pay in euros, in euros. Somebody who names a currency gets that one.
        val quote = wish.quote ?: if (zone().id.startsWith("Europe/")) Money.euro else Money.dollar
        val asked = wish.tokens.ifEmpty { tokens.take(OVERVIEW) }.take(MOST)
        val one = asked.size == 1
        var failed: ToolException? = null
        val lines = asked.mapNotNull { token ->
            val price = try {
                Json.read(web.read("https://api.coinbase.com/v2/prices/${token.code}-${quote.code}/spot", most = 10_000).text).of("data").of("amount").word()?.toBigDecimalOrNull()
            } catch (e: ToolException) {
                if (e.outcome == Deed.Outcome.OFFLINE) throw e
                failed = e
                null
            }
            if (price == null || price.signum() <= 0) return@mapNotNull null
            val head = "${token.english.first} (${token.code}): "
            val amount = wish.amount?.takeIf { one && it.worth.signum() > 0 && it.worth.compareTo(BigDecimal.ONE) != 0 }
            val said = when {
                // So much of it, in money.
                amount != null && amount.of.coin === token ->
                    "${Money.price(amount.worth, greek)} ${token.code} = ${Money.brief(amount.worth * price, quote, greek)}" + say(greek, ", at ", ", με ") + Money.brief(price, quote, greek) + say(greek, " each", " το ένα")
                // So much money, in it.
                amount != null && amount.of.coin === quote ->
                    "${Money.brief(amount.worth, quote, greek)} = ${Money.price(amount.worth.divide(price, Money.EXACT), greek)} ${token.code}" + say(greek, ", at ", ", με ") + Money.brief(price, quote, greek) + say(greek, " each", " το ένα")
                else -> Money.brief(price, quote, greek) + say(greek, " right now", " τώρα")
            }
            head + said + "." + if (one) day(token, quote, greek) else ""
        }
        if (lines.isEmpty()) {
            failed?.takeIf { it.outcome != Deed.Outcome.NOTHING }?.let { throw it }
            throw ToolException(Deed.Outcome.NOTHING, "Coinbase has no price for ${asked.joinToString(", ") { it.code }} in ${quote.code}.")
        }
        return lines.joinToString("\n") + "\n" + say(greek, "Prices from Coinbase. They change by the minute.", "Τιμές από το Coinbase. Αλλάζουν από λεπτό σε λεπτό.")
    }

    /** How it moved since this time yesterday, where the exchange trades it for that money. Without it the price stands alone. */
    private suspend fun day(token: Coin, quote: Coin, greek: Boolean): String {
        val stats = try {
            Json.read(web.read("https://api.exchange.coinbase.com/products/${token.code}-${quote.code}/stats", most = 10_000).text)
        } catch (e: ToolException) {
            return ""
        }
        fun at(key: String): BigDecimal? = stats.of(key).word()?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
        val open = at("open") ?: return ""
        val last = at("last") ?: return ""
        val low = at("low") ?: return ""
        val high = at("high") ?: return ""
        val change = (last - open).multiply(BigDecimal(100)).divide(open, Money.EXACT).setScale(1, RoundingMode.HALF_UP)
        val moved = (if (change.signum() > 0) "+" else "") + Facts.written(change, greek, 1) + "%"
        return " " + say(
            greek,
            "Last 24 hours: $moved, between ${Money.brief(low, quote, false)} and ${Money.brief(high, quote, false)}.",
            "Τελευταίο 24ωρο: $moved, από ${Money.price(low, true)} έως ${Money.brief(high, quote, true)}.",
        )
    }

    internal companion object {
        private const val MOST = 4
        private const val OVERVIEW = 4

        /** Whether a task names one of them, or all of them by what they are. */
        fun named(read: Flat): Boolean = generic.containsMatchIn(read.flat) || Money.seen(read, tokens).isNotEmpty()

        /** A cryptocurrency, by its name and by the letters that markets write for it. Letters that are a word as well count in capitals only. */
        fun token(code: String, name: String, names: String, shouted: Boolean = false) = Coin(code, name to name, name to name, names, shouted = shouted)

        val tokens: List<Coin> = listOf(
            token("BTC", "Bitcoin", "bitcoins?|μπιτκοιν"),
            token("ETH", "Ethereum", "ethereum|ether|αιθεριο[υ]?|εθεριουμ|ιθιριουμ"),
            token("SOL", "Solana", "solana|σολανα", shouted = true),
            token("XRP", "XRP", "ripple|ριπλ"),
            token("ADA", "Cardano", "cardano|καρντανο", shouted = true),
            token("DOGE", "Dogecoin", "dogecoins?|ντοτζκοιν"),
            token("LTC", "Litecoin", "litecoins?|λαιτκοιν"),
            token("BCH", "Bitcoin Cash", "bitcoin cash"),
            token("DOT", "Polkadot", "polkadot", shouted = true),
            token("AVAX", "Avalanche", "avalanche"),
            token("LINK", "Chainlink", "chainlink", shouted = true),
            token("XLM", "Stellar", "stellar(?: lumens?)?"),
            token("SHIB", "Shiba Inu", "shiba(?: inu)?"),
            token("USDT", "Tether", "tether"),
            token("USDC", "USD Coin", "usd coin"),
            token("POL", "Polygon", "polygon|matic", shouted = true),
            token("UNI", "Uniswap", "uniswap", shouted = true),
            token("ATOM", "Cosmos", "cosmos", shouted = true),
            token("ALGO", "Algorand", "algorand", shouted = true),
            token("NEAR", "NEAR Protocol", "near protocol", shouted = true),
            token("ETC", "Ethereum Classic", "ethereum classic", shouted = true),
            token("XTZ", "Tezos", "tezos"),
            token("AAVE", "Aave", "aave"),
            token("HBAR", "Hedera", "hedera"),
            token("SUI", "Sui", "sui coin", shouted = true),
            token("PEPE", "Pepe", "pepe coin|pepecoin", shouted = true),
        )
        const val GENERIC = "κρυπτο(?![\\p{L}])|κρυπτονομισμ|crypto(?![\\p{L}])|cryptos|cryptocurrenc"
        val generic = beginnings(GENERIC)
        val more = beginnings("αγορα|πωσ πανε|πωσ παει|πηγαιν|κινειται|κινηθηκε|ανεβηκε|επεσε|ωρεσ|24ωρο|coin|coins|market|markets|doing|going|moved|hours?|token|tokens|spot")
    }
}
