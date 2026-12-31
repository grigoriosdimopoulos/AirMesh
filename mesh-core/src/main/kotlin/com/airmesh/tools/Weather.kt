package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.Tool
import com.airmesh.agents.ToolException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The weather at a place, from Open-Meteo: free, without an account, and all it gets to know is the
 * name of the place.
 *
 * Whoever asks in Greek is answered in Greek. A small model that has to put "light snow" into Greek
 * comes up with something like "the light of snow", and one that only has to repeat it does not.
 */
class Weather(private val web: Web) : Tool {
    override val name = "weather"
    override val about = "the weather now and in the next days at a place. Give the name of the place."
    override val shown = listOf("What will the weather be like in Lisbon tomorrow?" to "Lisbon", "Θα χρειαστώ ομπρέλα σήμερα στο Ναύπλιο;" to "Ναύπλιο")
    override val online = true

    override fun ready(): Boolean = web.open()

    /** "What is on tomorrow, and what will the weather be like in Athens" asks for the weather of tomorrow. */
    override fun whole(thing: String, task: String): String = if (Outside.speaks(flat(thing))) dated(thing, task) else thing

    /** Which place it was. Villages share their names, and whoever looks at what the agent did sees which one it took. */
    override fun noted(input: String, found: String): String {
        // The first line of what it found, and of nothing else: the phone of somebody else may have found it, with an app of another time.
        val head = found.lineSequence().firstOrNull().orEmpty()
        val place = listOf(IN, IN_GREEK).firstOrNull { head.startsWith(it) && head.endsWith(":") }?.let { head.removePrefix(it).removeSuffix(":").replace(height, "") }
        return place?.takeIf { it.isNotBlank() && ':' !in it } ?: input
    }

    private class Place(val name: String, val where: List<String>, val latitude: Double, val longitude: Double, val height: Double?) {
        val title: String get() = if (where.isEmpty()) name else "$name (${where.joinToString(", ")})"
    }

    override suspend fun use(input: String): String {
        val words = filler.replace(input, " ").split(',', ' ', '\n').map { it.trim('.', '?', '!', ';', ':', '"', '\'', '(', ')') }.filter { it.isNotEmpty() }
        if (words.joinToString("").length < 2) throw ToolException(Deed.Outcome.REFUSED, "Give the name of a place, like Lisbon.")
        val language = if (isGreek(input)) "el" else "en"

        // "Elati Trikala" is a village and where it is: the service knows names only, so the end is tried as a hint.
        var places = emptyList<Place>()
        var hint = emptyList<String>()
        for (kept in words.size downTo maxOf(1, words.size - 2)) {
            hint = words.drop(kept)
            places = places(words.take(kept).joinToString(" "), language)
            if (places.isNotEmpty()) break
        }
        if (places.isEmpty()) throw ToolException(Deed.Outcome.NOTHING, "No place called \"${words.joinToString(" ")}\" was found. Give the name of a town or a village.")
        // Where a place lies is said in another case than it is called in: Χανίων for Χανιά, Νάξου for Νάξος. Words
        // begin the same in every case, so the beginning of the word is what is looked for, at the beginning of a word.
        val wanted = hint.map { folded(it) }.map { it.take((it.length - 2).coerceIn(3, 5)) }.filter { it.length >= 3 }
        val meant = places.firstOrNull { place -> wanted.isNotEmpty() && wanted.all { stem -> place.where.any { begins(it, stem) } } }
        val place = meant ?: places.first()

        val forecast = Json.read(web.read(Forecast.address(place.latitude, place.longitude), most = 60_000).text)
        val greek = language == "el"
        fun say(english: String, inGreek: String) = if (greek) inGreek else english
        return buildString {
            append(say(IN, IN_GREEK)).append(place.title)
            place.height?.takeIf { it >= 300 }?.roundToInt()?.let { append(say(", $it m above the sea", ", υψόμετρο $it μέτρα")) }
            append(":\n")
            append(Forecast.told(forecast, greek))
            // Villages share their names. Whoever meant another one can say where it is, and whoever has said so is not told again.
            val others = if (meant != null) emptyList() else places.filter { it !== place }.map { it.title }.distinct().take(3)
            if (others.isNotEmpty()) append(say("Other places with this name: ", "Άλλα μέρη με αυτό το όνομα: ") + others.joinToString("; ") + ".")
        }.trim()
    }

    private suspend fun places(name: String, language: String): List<Place> {
        if (name.length < 2) return emptyList()
        val found = Json.read(
            web.read("https://geocoding-api.open-meteo.com/v1/search?name=${Web.asked(name)}&count=8&language=$language&format=json", most = 60_000).text,
        )
        return found.of("results").items().mapNotNull { place ->
            val name = place.of("name").word() ?: return@mapNotNull null
            Place(
                name = name,
                // The capital of a region is called like the region, which says nothing twice.
                where = listOf("admin3", "admin2", "admin1", "country").mapNotNull { place.of(it).word() }.filter { it != name }.distinct().takeLast(3),
                latitude = place.of("latitude").number() ?: return@mapNotNull null,
                longitude = place.of("longitude").number() ?: return@mapNotNull null,
                height = place.of("elevation").number(),
            )
        }
    }

    companion object {
        /** How what it found begins, before the name of the place. */
        private const val IN = "The weather in "
        private const val IN_GREEK = "Ο καιρός, "

        /** How high a place lies, as it is said behind its name. */
        private val height = Regex(", (?:[0-9]+ m above the sea|υψόμετρο [0-9]+ μέτρα)$")

        /** What a model adds to the name of a place when it repeats the question. */
        private val filler = wholeWords(
            "the|weather|forecast|today|tomorrow|tonight|now|this|next|week|weekend|in|at|for|" +
                "καιρός|καιρό|καιρού|πρόγνωση|σήμερα|αύριο|απόψε|τώρα|στην|στη|στον|στο|στα|στους|στις|για|την|τη|τον|το",
        )

        /** Whether one of the words of [where] begins with [stem]. */
        private fun begins(where: String, stem: String): Boolean {
            val text = folded(where)
            var at = text.indexOf(stem)
            while (at >= 0) {
                if (at == 0 || !text[at - 1].isLetterOrDigit()) return true
                at = text.indexOf(stem, at + 1)
            }
            return false
        }

        /** What the numbers mean that weather services all over the world describe the sky with. */
        internal fun sky(code: Int, greek: Boolean = false): String = when (code) {
            0 -> if (greek) "καθαρός ουρανός" else "clear sky"
            1 -> if (greek) "σχεδόν καθαρός ουρανός" else "mostly clear"
            2 -> if (greek) "λίγα σύννεφα" else "partly cloudy"
            3 -> if (greek) "συννεφιά" else "overcast"
            45, 48 -> if (greek) "ομίχλη" else "fog"
            51 -> if (greek) "ασθενείς ψιχάλες" else "light drizzle"
            53, 55 -> if (greek) "ψιχάλες" else "drizzle"
            56, 57 -> if (greek) "παγωμένες ψιχάλες" else "freezing drizzle"
            61 -> if (greek) "ασθενής βροχή" else "light rain"
            63 -> if (greek) "βροχή" else "rain"
            65 -> if (greek) "δυνατή βροχή" else "heavy rain"
            66, 67 -> if (greek) "παγωμένη βροχή" else "freezing rain"
            71 -> if (greek) "ασθενής χιονόπτωση" else "light snow"
            73 -> if (greek) "χιονόπτωση" else "snow"
            75 -> if (greek) "πυκνή χιονόπτωση" else "heavy snow"
            77 -> if (greek) "κόκκοι χιονιού" else "snow grains"
            80 -> if (greek) "ασθενείς μπόρες" else "light rain showers"
            81 -> if (greek) "μπόρες" else "rain showers"
            82 -> if (greek) "σφοδρές μπόρες" else "violent rain showers"
            85 -> if (greek) "τοπικές ασθενείς χιονοπτώσεις" else "light snow showers"
            86 -> if (greek) "τοπικές πυκνές χιονοπτώσεις" else "heavy snow showers"
            95 -> if (greek) "καταιγίδα" else "thunderstorm"
            96, 99 -> if (greek) "καταιγίδα με χαλάζι" else "thunderstorm with hail"
            else -> if (greek) "καιρός άγνωστου είδους" else "weather of an unknown kind"
        }
    }
}

/**
 * The weather where the phone is, for a task that names no place: "will it rain tomorrow", "what should I wear
 * today here where I am". From Open-Meteo as well, which gets to know where the owner of the phone is, to a
 * kilometre or so: the weather is the same a few streets on. So this tool has a switch of its own, which says
 * that, and it works for nobody but the owner of the phone.
 *
 * What to put on, whether to take an umbrella and whether the laundry can hang outside follow from the forecast, and
 * the tool says them itself, see [Forecast.dressed]. Where a task says what for, a wedding or a match, a model answers
 * from that and from the weather.
 */
class Outside(
    private val web: Web,
    private val whereabouts: Whereabouts,
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense() {
    override val name = "outside"
    override val title = "Weather here" to "Καιρός εδώ"
    override val about = "the weather where this phone is, now and in the next days, for a task that names no place. Give the day."
    override val shown = listOf("Will it rain today?" to "today", "Τι καιρό θα κάνει αύριο εδώ;" to "αύριο")
    override val personal = true
    override val online = true
    override val live = true

    override fun ready(): Boolean = open()

    /** What hangs on the weather: what to put on, and what to take along. */
    private val dressing = beginnings(DRESSING)

    /** Asked by somebody about themselves. What the ancient Greeks wore is no question about the sky of today. */
    private val own = beginnings(
        "να φορεσω|να φορεσουμε|να βαλω|να βαλουμε|να παρω|να παρουμε|να ντυθω|να ντυθουμε|να κρατησω|να εχω μαζι|να απλωσω|να απλωσουμε|" +
            "τι φοραω|τι φοραμε|χρειαζομαι|θα χρειαστω|θα χρειαστουμε|" +
            "χρειαζεται|θα χρειαστει|θελει|θα θελει|" +
            "should i|shall i|should we|shall we|do i need|will i need|do we need|can i wear|what to wear|i wear|we wear|i put on|i take|i bring",
    )
    override val hints get() = weathers

    /** Degrees, and hot and cold, are those of the weather where nothing else is spoken of: a fever has degrees as well. */
    private val sky = beginnings("$SKY|$DRESSING")

    /** What the room is like, the phone feels itself, and its battery is no weather. */
    private val indoors = beginnings("δωματι|χωρο(?![\\p{L}])|χωρου|σπιτι|γραφει|κινητο|μπαταρια|επεξεργαστ|room|inside|indoors|house|office|phone|battery|cpu|processor")

    override val terms get() = listOf(
        Days.vocabulary, pointing,
        beginnings(
            "κανει|εχει|θα εχει|θα κανει|ειναι|εξω|βγω|βγουμε|βγαινω|παω|παμε|παρω|παρουμε|βαλω|βαλουμε|χρειαζ|θελει|θελω|πρεπει|μαζι|ζεστα|ελαφρια|χοντρα|κοντομανικ|μακρυμανικ|" +
                "ποσο|πολυ|λιγο|καθολου|μηπωσ|περιοχη|γειτονια|βαθμ|θερμοκρασια|κελσιου|" +
                "outside|out|go|going|need|take|bring|put on|should|warm|light|heavy|today|area|degrees|celsius|temperature|like|be",
        ),
    )

    override fun hinted(flat: String): Boolean = speaks(flat)

    /**
     * "…and shall I take an umbrella", after the weather of a town that the task named: that is about the town, and
     * nothing for this tool to read, which only knows the weather here.
     */
    override fun whole(thing: String, task: String): String {
        val read = Flat(task)
        val at = read.flat.indexOf(flat(thing))
        if (at > 0) {
            val before = read.cut(0 until at)
            if (hinted(flat(before)) && Named.read(before, knows, most = OCCASION).let { named -> named.towns.isNotEmpty() || named.strangers.any { it.capital } }) return ""
        }
        return super.whole(thing, task)
    }

    /** Asked without a place, or about the one where its owner is. A place that is named is for the tool that looks places up. */
    override fun fits(task: String): Boolean {
        val flat = flat(task)
        if (!hinted(flat) || general(flat)) return false
        val named = Named.read(task, knows, most = OCCASION)
        // What to put on is asked with where one is going: to the wedding, to work. That is no other thing to ask about, and
        // no place for another tool to look up either, unless it is written as the names of places are.
        if (dressing.containsMatchIn(flat) && own.containsMatchIn(flat)) {
            return named.towns.isEmpty() && named.strangers.none { it.capital } && named.rest.size + named.strangers.sumOf { it.words.split(' ').size } <= OCCASION
        }
        if (indoors.containsMatchIn(flat)) return false
        val stray = if (sky.containsMatchIn(lasting.replace(flat, " "))) STRAY else 0
        return named.towns.isEmpty() && named.strangers.isEmpty() && named.rest.size <= stray
    }

    /** What is taken along for the rain, and for nothing else. */
    private val shelter = beginnings("ομπρελα|αδιαβροχο|umbrella|raincoat")

    /**
     * Whether a task, read [flat], only asks whether to take that along. The forecast says so by itself, and nobody
     * weighs it: a small model that was asked answered that no umbrella is needed, "as light rain is forecast".
     */
    private fun sheltered(flat: String): Boolean = settled(flat) && shelter.containsMatchIn(flat) && !dressing.containsMatchIn(shelter.replace(flat, " "))

    /** What hangs outside to dry. */
    private val drying = beginnings("απλωσ|μπουγαδα|laundry")

    /** Against the sun something is put on by how strong it is, and that is not in this forecast. */
    private val sun = beginnings("αντηλιακο|sunscreen")

    /** Whether a task, read [flat], asks what to put on, take along or hang out, whatever it says about what for. */
    private fun wearing(flat: String): Boolean = dressing.containsMatchIn(flat) && own.containsMatchIn(flat) && !sun.containsMatchIn(flat)

    /**
     * Whether it asks that of a day, and of nothing else. Then the forecast settles it: how warm the day is says what to
     * put on, as well as anybody can say it who does not know the closet. A small model that was asked "what shall I put
     * on today, here where I am" took longer over it than whoever asked takes to dress, and wrote words that are none.
     */
    private fun settled(flat: String): Boolean = wearing(flat) && left(flat).isEmpty()

    /** And where one is going, to an appointment or to somebody's birthday, only says what for. */
    override fun alone(flat: String): Boolean = wearing(flat)

    /** Whoever asks what to put on for something wants more than the degrees. */
    override fun weighs(flat: String): Boolean = !settled(flat) && (dressing.containsMatchIn(flat) || pondering(flat))
    override suspend fun certain(task: String): Boolean = !weighs(flat(task)) && left(task).isEmpty()

    /** And whatever the occasion, the weather is part of the answer. */
    override suspend fun wanted(task: String): Boolean = dressing.containsMatchIn(flat(task)) || super.wanted(task)

    override val daily get() = true

    override fun closed(greek: Boolean): String = super.closed(greek) + " " + say(
        greek,
        "Or name the place as well, for example \"in Athens\".",
        "Ή γράψε μου και το μέρος, για παράδειγμα «στην Αθήνα».",
    )

    /** The weather is said in few lines, and an answer that is made of it stands above them. */
    override fun says(answer: String, found: String, task: String): Boolean = false

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        if (!web.open()) throw ToolException(Deed.Outcome.OFFLINE, Web.NO_WAY)
        val here = whereabouts.spot() ?: return aside(
            greek,
            "The phone does not know where it is right now. Switch its location on, or tell me the place.",
            "Το κινητό δεν ξέρει πού βρίσκεται αυτή τη στιγμή. Άνοιξε την τοποθεσία του ή γράψε μου το μέρος.",
        )
        // What is sent is where the phone is to a kilometre or so, and nothing else.
        val latitude = (here.latitude * 100).roundToInt() / 100.0
        val longitude = (here.longitude * 100).roundToInt() / 100.0
        val forecast = Json.read(web.read(Forecast.address(latitude, longitude), most = 60_000).text)
        val today = Forecast.first(forecast) ?: clock().atZone(zone()).toLocalDate()
        val span = Days.find(input, today)
        val last = today.plusDays(Forecast.DAYS - 1L)
        if (span != null && (span.to.isBefore(today) || span.from.isAfter(last))) {
            return aside(
                greek,
                "The forecast reaches from today to ${Days.day(last, false, today)}, and no further.",
                "Η πρόγνωση φτάνει από σήμερα έως ${Days.day(last, true, today)}, όχι πιο μακριά.",
            )
        }
        // Without a day it is about now: today, and tomorrow for whoever plans ahead.
        val wanted = if (span == null) 0..1 else {
            ChronoUnit.DAYS.between(today, span.from).toInt().coerceAtLeast(0)..ChronoUnit.DAYS.between(today, span.to).toInt().coerceAtMost(Forecast.DAYS - 1)
        }
        val (town, away) = Atlas.nearest(here.latitude, here.longitude)
        val near = when {
            away < IN_TOWN -> " (${town.name(greek)})"
            away < NEAR -> say(greek, " (the nearest town that I know: ${town.name(false)})", " (πιο κοντινή πόλη που ξέρω: ${town.name(true)})")
            else -> ""
        }
        // Whoever asks about more days than there are is told where the forecast ends.
        val cut = if (span == null || !span.to.isAfter(last)) "" else "\n" + say(
            greek,
            "The forecast reaches to ${Days.day(last, false, today)}, and no further.",
            "Η πρόγνωση φτάνει έως ${Days.day(last, true, today)}, όχι πιο μακριά.",
        )
        val head = say(greek, "The weather where you are", "Ο καιρός εκεί που είσαι") + near + ":\n"
        val flat = flat(input)
        // An umbrella is for one day, today where none is said, and whether that day is wet is said first, in a word. And
        // so it is for the laundry.
        if (span == null || wanted.first == wanted.last) {
            val word = if (sheltered(flat)) Forecast.wet(forecast, greek, wanted.first) else if (wearing(flat) && drying.containsMatchIn(flat)) Forecast.hung(forecast, greek, wanted.first) else null
            if (word != null) return word + "\n" + head + Forecast.told(forecast, greek, wanted.first..wanted.first, current = false).trim()
        }
        // What to put on is said first as well, for today where no day is said, and the weather that it is for below it.
        if (wearing(flat) && !sheltered(flat) && !drying.containsMatchIn(flat)) {
            val days = if (span == null) 0..0 else wanted
            // Before noon and after dark it is colder than the day is warm.
            val cool = Days.hours(input)?.let { it.to <= 12 || it.from >= 19 } == true
            Forecast.dressed(forecast, greek, days, cool, flat, umbrella = shelter.containsMatchIn(flat))?.let {
                return it + "\n" + head + Forecast.told(forecast, greek, days, current = 0 in days).trim() + cut
            }
        }
        return head + Forecast.told(forecast, greek, wanted, current = 0 in wanted).trim() + cut
    }

    internal companion object {
        private const val IN_TOWN = 4.0
        private const val NEAR = 40.0

        /** The weather, asked about. Not the wind at sea and not when the sun sets, which others tell. */
        private const val SKY = "καιρο|προγνωση|βρεξει|βρεχει|βροχη|βροχεσ|χιονισει|χιονιζει|χιονια|παγωνια|καυσωνα|λιακαδα|συννεφια|φυσαει|εχει ηλιο|θα εχει ηλιο|θερμοκρασια εξω|" +
            // Whole words: a rainforest has no forecast, and neither has a snowboard.
            "weather|forecast|(?:rain|snow)(?:s|y|ing|ed|fall)?(?![\\p{L}])|sunny|cloudy|windy|freezing|heatwave|temperature outside|degrees outside|" +
            "will it be (?:cold|hot|warm|chilly|sunny|windy)"

        /** How many words a task about what to put on may say about where one is going in it. */
        private const val OCCASION = 3

        private const val DEGREES = "ζεστη|ποσουσ βαθμουσ|ποσοι βαθμοι|τι θερμοκρασια|κανει κρυο|εχει κρυο|θα κανει κρυο|θα εχει κρυο|ποσο κρυο|how (?:cold|hot|warm)|is it (?:cold|hot|warm|chilly)"

        private const val DRESSING = "ρουχα|ρουχο|να φορεσω|φορεσω|φορεσουμε|φοραω|φορανε|φοραμε|ντυθω|ντυθουμε|ντυσιμο|ομπρελα|μπουφαν|ζακετα|παλτο|πουλοβερ|φουτερ|αδιαβροχο|αντηλιακο|κασκολ|γαντια|σκουφο|κοντομανικ|μακρυμανικ|" +
            "να απλωσω|να απλωσουμε|μπουγαδα|t-?shirt|wear|dress(?:ed)?(?![\\p{L}])|umbrella|jacket|coat|raincoat|cardigan|hoodie|sweater|jumper|sunscreen|scarf|gloves|laundry"

        /** "Καιρός" is the weather, and time that passes: how long something takes is no question about the sky. */
        private val lasting = beginnings(
            "ποσο καιρο|ποσον καιρο|πολυ καιρο|πολυν καιρο|λιγο καιρο|τοσο καιρο|τοσον καιρο|καιρο τωρα|εδω και καιρο|απο καιρο|με τον καιρο|τον τελευταιο καιρο|αυτο τον καιρο|" +
                "αυτον τον καιρο|καιρο πριν|καιρο μετα|καιροσ να|καιρο να|εχω καιρο",
        )

        private val weathers = beginnings("$SKY|$DEGREES|$DRESSING")

        /** Whether a task, read [flat], speaks of the weather, or of what hangs on it. */
        fun speaks(flat: String): Boolean = weathers.containsMatchIn(lasting.replace(flat, " "))

        /** "Here where I am": said about where, and known to this tool. */
        private val pointing = beginnings(
            "εδω που ειμαι|εδω που βρισκομαι|εδω που ειμαστε|εκει που ειμαι|εκει που βρισκομαι|οπου ειμαι|οπου βρισκομαι|στην περιοχη μου|στη γειτονια μου|στο μεροσ μου|" +
                "where i am|where i'm|where we are|wherever i am|in my area|around here|round here|near me",
        )
    }
}

/** What Open-Meteo says the weather will be at a point of the earth, and how that is told. */
internal object Forecast {
    /** How many days it looks ahead, today among them. */
    const val DAYS = 7

    /** The coldest that a day gets, in degrees, from which on what falls may be snow. */
    private const val FREEZES = 1

    private val day = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)
    private val dayInGreek = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("el"))

    /** Where the weather at a point is asked. */
    fun address(latitude: Double, longitude: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,weather_code,wind_speed_10m" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,wind_speed_10m_max" +
            "&timezone=auto&forecast_days=$DAYS"

    private fun named(date: String?, greek: Boolean): String = try {
        LocalDate.parse(date.orEmpty()).format(if (greek) dayInGreek else day)
    } catch (e: DateTimeParseException) {
        date.orEmpty()
    }

    /** The day that the forecast begins with, which is today where it is for. */
    fun first(forecast: Any?): LocalDate? = try {
        forecast.of("daily").of("time").items().firstOrNull().word()?.let(LocalDate::parse)
    } catch (e: DateTimeParseException) {
        null
    }

    /**
     * What it is like now, where that is [current]ly asked, and a line for each of the days that are [wanted],
     * counted from today.
     *
     * @throws ToolException when the service said nothing of it
     */
    fun told(forecast: Any?, greek: Boolean, wanted: IntRange = 0 until DAYS, current: Boolean = true): String = buildString {
        fun say(english: String, inGreek: String) = if (greek) inGreek else english
        val now = forecast.of("current")
        now.of("temperature_2m").number()?.takeIf { current }?.let { degrees ->
            append(say("Now", "Τώρα"))
            now.of("time").word()?.substringAfter('T', "")?.takeIf { it.isNotEmpty() }?.let { append(say(", at $it there", ", εκεί η ώρα είναι $it")) }
            append(": ${degrees.roundToInt()} °C")
            now.of("apparent_temperature").number()?.roundToInt()?.takeIf { it != degrees.roundToInt() }?.let {
                append(say(" (feels like $it °C)", " (αίσθηση $it °C)"))
            }
            now.of("weather_code").number()?.let { append(", ${Weather.sky(it.toInt(), greek)}") }
            now.of("wind_speed_10m").number()?.roundToInt()?.let { append(say(", wind $it km/h", ", άνεμος $it χλμ/ώρα")) }
            now.of("relative_humidity_2m").number()?.roundToInt()?.let { append(say(", humidity $it%", ", υγρασία $it%")) }
            append(".\n")
        }
        val daily = forecast.of("daily")
        val days = daily.of("time").items()
        days.forEachIndexed { index, day ->
            fun at(key: String): Double? = daily.of(key).items().getOrNull(index).number()
            if (index !in wanted) return@forEachIndexed
            val low = at("temperature_2m_min")?.roundToInt() ?: return@forEachIndexed
            val high = at("temperature_2m_max")?.roundToInt() ?: return@forEachIndexed
            append(
                when (index) {
                    0 -> say("Today", "Σήμερα")
                    1 -> say("Tomorrow", "Αύριο") + ", ${named(day.word(), greek)}"
                    else -> named(day.word(), greek)
                },
            )
            append(say(": $low to $high °C", ": από $low έως $high °C"))
            at("weather_code")?.let { append(", ${Weather.sky(it.toInt(), greek)}") }
            val wet = (at("precipitation_sum") ?: 0.0).let { "%.1f".format(Locale.ROOT, it) }
            val chance = at("precipitation_probability_max")?.roundToInt()
            // What falls on a day that freezes, or from a sky that snows, may be snow: whoever asks whether it will snow
            // wants to read that. And nobody wants to read about snow in the middle of the summer.
            val falls = if (snowy(forecast, index)) say("rain or snow", "βροχής ή χιονιού") else say("rain", "βροχής")
            when {
                wet != "0.0" -> {
                    append(say(", $wet mm of $falls", ", ${wet.replace('.', ',')} χιλιοστά $falls"))
                    if (chance != null) append(say(" (chance $chance%)", " (πιθανότητα $chance%)"))
                }
                chance != null && chance >= 30 -> append(say(", chance of $falls $chance%", ", πιθανότητα $falls $chance%"))
                else -> append(say(", dry", ", χωρίς βροχή"))
            }
            at("wind_speed_10m_max")?.roundToInt()?.takeIf { it >= 30 }?.let { append(say(", wind up to $it km/h", ", άνεμος έως $it χλμ/ώρα")) }
            append(".\n")
        }
        if (days.isEmpty() && now.of("temperature_2m").number() == null) throw ToolException(Deed.Outcome.FAILED, "The weather service answered with nothing.")
    }

    /** From which chance of rain in a hundred on a day is one to take an umbrella on, and from which on it may be one. */
    private const val WET_CHANCE = 50
    private const val MAY_BE_WET = 30

    /** From how many millimetres on rain is more than a few drops, even where the chance of it is small. */
    private const val WET_MM = 1.0

    /**
     * Whether what is taken along for the rain is needed on the day at [index], counted from today: yes, no, or
     * something in between, each with why. Nothing where the service did not say how wet that day will be.
     *
     * The service says how much falls and how likely that is, and the two need not agree: 2.4 millimetres with a
     * chance of 24 in a hundred is a day on which it may rain, and none on which it will.
     */
    fun wet(forecast: Any?, greek: Boolean, index: Int): String? = when (rain(forecast, index)) {
        null -> null
        Rain.COMING ->
            if (snowy(forecast, index)) say(greek, "Yes, you will need it: rain or snow is expected.", "Ναι, θα χρειαστεί: έρχεται βροχή ή χιόνι.")
            else say(greek, "Yes, you will need it: rain is expected.", "Ναι, θα χρειαστεί: έρχεται βροχή.")
        Rain.MAYBE -> say(greek, "To be safe, yes: it may rain.", "Καλού κακού, ναι: μπορεί να βρέξει.")
        Rain.HARDLY -> say(greek, "Probably not: there is only a small chance of a little rain.", "Μάλλον όχι: η πιθανότητα είναι μικρή, και για λίγη βροχή.")
        Rain.NONE -> say(greek, "No, you will not need it: no rain is expected.", "Όχι, δεν θα χρειαστεί: δεν φαίνεται βροχή.")
    }

    /** Whether the laundry can hang outside on the day at [index], with why. Nothing where the service did not say how wet it will be. */
    fun hung(forecast: Any?, greek: Boolean, index: Int): String? = when (rain(forecast, index)) {
        null -> null
        Rain.COMING -> say(greek, "Better not: rain is expected.", "Καλύτερα όχι: έρχεται βροχή.")
        Rain.MAYBE -> say(greek, "At some risk: it may rain.", "Με κάποιο ρίσκο: μπορεί να βρέξει.")
        Rain.HARDLY -> say(greek, "Probably yes: the chance of rain is small.", "Μάλλον ναι: η πιθανότητα για βροχή είναι μικρή.")
        Rain.NONE -> say(greek, "Yes: no rain is expected.", "Ναι: δεν φαίνεται βροχή.")
    }

    /** What a day is like for whoever wants to stay dry, from the driest on. */
    private enum class Rain { NONE, HARDLY, MAYBE, COMING }

    private fun rain(forecast: Any?, index: Int): Rain? {
        val falls = at(forecast, "precipitation_sum", index)
        val chance = at(forecast, "precipitation_probability_max", index)?.roundToInt()
        if (falls == null && chance == null) return null
        // Told to a tenth of a millimetre, as the day itself is: what rounds to nothing there is nothing here.
        val some = "%.1f".format(Locale.ROOT, falls ?: 0.0) != "0.0"
        val much = (falls ?: 0.0) >= WET_MM
        val likely = chance ?: if (much) 100 else if (some) MAY_BE_WET else 0
        return if (likely >= WET_CHANCE) Rain.COMING else if (much || likely >= MAY_BE_WET) Rain.MAYBE else if (some) Rain.HARDLY else Rain.NONE
    }

    private fun at(forecast: Any?, key: String, index: Int): Double? = forecast.of("daily").of(key).items().getOrNull(index).number()

    /** Whether what falls on the day at [index] may be snow: on a day that freezes, or from a sky that snows. */
    private fun snowy(forecast: Any?, index: Int): Boolean =
        (at(forecast, "temperature_2m_min", index)?.roundToInt() ?: Int.MAX_VALUE) <= FREEZES || at(forecast, "weather_code", index)?.toInt()?.let { it in 71..77 || it in 85..86 } == true

    /** What to put on, from the coldest on: up to how many degrees, and what that takes. */
    private val wardrobe = listOf(
        Triple(0.0, "A heavy coat with a thick sweater under it, a hat, a scarf and gloves", "Χοντρό μπουφάν ή παλτό με χοντρό πουλόβερ από μέσα, σκούφο, κασκόλ και γάντια"),
        Triple(6.0, "A warm coat with a sweater under it, and a scarf", "Χοντρό μπουφάν ή παλτό με πουλόβερ από μέσα, και κασκόλ"),
        Triple(13.0, "A jacket with a sweater under it", "Μπουφάν με πουλόβερ ή φούτερ από μέσα"),
        Triple(18.0, "A light jacket or a cardigan over long sleeves", "Ελαφρύ μπουφάν ή ζακέτα πάνω από μακρυμάνικο"),
        Triple(22.0, "Long sleeves, or a T-shirt with a cardigan over it", "Μακρυμάνικο, ή κοντομάνικο με μια ζακέτα από πάνω"),
        Triple(27.0, "A T-shirt, and something thin for the evening", "Κοντομάνικο, και κάτι λεπτό για το βράδυ"),
        Triple(Double.MAX_VALUE, "Light clothes, and a hat against the sun", "Ελαφριά ρούχα, και καπέλο για τον ήλιο"),
    )

    /** What is asked about by name, and up to how many degrees it is for. In a T-shirt it is the other way round. */
    private val garments = listOf(
        beginnings("κασκολ|γαντια|σκουφο|scarf|gloves") to 6.0, beginnings("παλτο|coat(?![\\p{L}])") to 6.0, beginnings("πουλοβερ|φουτερ|sweater|jumper|hoodie") to 13.0,
        beginnings("μπουφαν|jacket") to 18.0, beginnings("ζακετα|cardigan") to 22.0,
    )
    private val summery = beginnings("κοντομανικ|t-?shirt|short sleeves")
    private const val SUMMERY = 22.0

    /** How far up from the coldest of a day to the warmest it is while people are out, and how far early and late. */
    private const val BY_DAY = 0.7
    private const val EARLY_AND_LATE = 0.3

    /** From how many degrees between the two on it is better to put on one thing over another, and which wind is worth a word. */
    private const val CHANGES = 10
    private const val WINDY = 40

    /**
     * What to put on for the [days], counted from today, by how warm they are, and whether to take an umbrella. A task
     * that asks, [flat], for something by name is told first whether that is needed. Early and late in the day it is
     * [cool]er. Nothing where the service did not say how warm it will be.
     */
    fun dressed(forecast: Any?, greek: Boolean, days: IntRange, cool: Boolean, flat: String, umbrella: Boolean): String? {
        val low = days.mapNotNull { at(forecast, "temperature_2m_min", it) }.minOrNull()?.roundToInt() ?: return null
        val high = days.mapNotNull { at(forecast, "temperature_2m_max", it) }.maxOrNull()?.roundToInt() ?: return null
        val feels = low + (high - low) * (if (cool) EARLY_AND_LATE else BY_DAY)
        val named = garments.filter { it.first.containsMatchIn(flat) }.singleOrNull()
        val several = days.first != days.last
        return buildString {
            when {
                named != null -> append(if (feels <= named.second) say(greek, "Yes. ", "Ναι. ") else say(greek, "No, you will not need it. ", "Όχι, δεν θα χρειαστεί. "))
                summery.containsMatchIn(flat) -> append(if (feels > SUMMERY) say(greek, "Yes. ", "Ναι. ") else say(greek, "Probably not. ", "Μάλλον όχι. "))
            }
            append(wardrobe.first { feels <= it.first }.let { say(greek, it.second, it.third) })
            append(if (several) say(greek, ": the days have $low to $high °C.", ": οι μέρες έχουν από $low έως $high °C.") else say(greek, ": the day has $low to $high °C.", ": η μέρα έχει από $low έως $high °C."))
            if (high - low >= CHANGES && feels <= SUMMERY) append(say(greek, " Better in layers, as that is a wide range.", " Καλύτερα σε στρώσεις, γιατί αλλάζει πολύ."))
            days.mapNotNull { at(forecast, "wind_speed_10m_max", it) }.maxOrNull()?.roundToInt()?.takeIf { it >= WINDY && feels <= SUMMERY }?.let {
                append(say(greek, " It is windy, up to $it km/h: something that keeps the wind out.", " Φυσάει, έως $it χλμ/ώρα: κάτι που να κόβει τον αέρα."))
            }
            val rain = days.mapNotNull { rain(forecast, it) }.maxOrNull()
            when {
                rain == Rain.COMING && days.any { rain(forecast, it) == rain && snowy(forecast, it) } ->
                    append(say(greek, " Rain or snow is expected: take an umbrella, and shoes that keep the water out.", " Έρχεται βροχή ή χιόνι: πάρε ομπρέλα, και παπούτσια που δεν βάζουν νερό."))
                rain == Rain.COMING -> append(say(greek, " Take an umbrella as well: rain is expected.", " Πάρε και ομπρέλα: έρχεται βροχή."))
                rain == Rain.MAYBE -> append(say(greek, " To be safe, take an umbrella as well: it may rain.", " Καλού κακού πάρε και ομπρέλα: μπορεί να βρέξει."))
                umbrella && rain == Rain.HARDLY -> append(say(greek, " An umbrella you will hardly need: the chance of rain is small.", " Ομπρέλα μάλλον δεν θα χρειαστεί: η πιθανότητα για βροχή είναι μικρή."))
                umbrella && rain == Rain.NONE -> append(say(greek, " An umbrella you will not need: no rain is expected.", " Ομπρέλα δεν θα χρειαστεί: δεν φαίνεται βροχή."))
            }
        }
    }
}
