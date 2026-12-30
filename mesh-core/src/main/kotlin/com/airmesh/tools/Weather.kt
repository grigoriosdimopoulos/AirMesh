package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.Tool
import com.airmesh.agents.ToolException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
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

        val forecast = Json.read(
            web.read(
                "https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}" +
                    "&current=temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,weather_code,wind_speed_10m" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,wind_speed_10m_max" +
                    "&timezone=auto&forecast_days=$DAYS",
                most = 60_000,
            ).text,
        )
        val greek = language == "el"
        fun say(english: String, inGreek: String) = if (greek) inGreek else english
        return buildString {
            append(say(IN, IN_GREEK)).append(place.title)
            place.height?.takeIf { it >= 300 }?.roundToInt()?.let { append(say(", $it m above the sea", ", υψόμετρο $it μέτρα")) }
            append(":\n")
            val now = forecast.of("current")
            now.of("temperature_2m").number()?.let { degrees ->
                append(say("Now", "Τώρα"))
                now.of("time").word()?.substringAfter('T', "")?.takeIf { it.isNotEmpty() }?.let { append(say(", at $it there", ", εκεί η ώρα είναι $it")) }
                append(": ${degrees.roundToInt()} °C")
                now.of("apparent_temperature").number()?.roundToInt()?.takeIf { it != degrees.roundToInt() }?.let {
                    append(say(" (feels like $it °C)", " (αίσθηση $it °C)"))
                }
                now.of("weather_code").number()?.let { append(", ${sky(it.toInt(), greek)}") }
                now.of("wind_speed_10m").number()?.roundToInt()?.let { append(say(", wind $it km/h", ", άνεμος $it χλμ/ώρα")) }
                now.of("relative_humidity_2m").number()?.roundToInt()?.let { append(say(", humidity $it%", ", υγρασία $it%")) }
                append(".\n")
            }
            val daily = forecast.of("daily")
            val days = daily.of("time").items()
            days.forEachIndexed { index, day ->
                fun at(key: String): Double? = daily.of(key).items().getOrNull(index).number()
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
                at("weather_code")?.let { append(", ${sky(it.toInt(), greek)}") }
                val wet = (at("precipitation_sum") ?: 0.0).let { "%.1f".format(Locale.ROOT, it) }
                val chance = at("precipitation_probability_max")?.roundToInt()
                // What falls on a day that freezes, or from a sky that snows, may be snow: whoever asks whether it will snow
                // wants to read that. And nobody wants to read about snow in the middle of the summer.
                val snowy = low <= FREEZES || at("weather_code")?.toInt()?.let { it in 71..77 || it in 85..86 } == true
                val falls = if (snowy) say("rain or snow", "βροχής ή χιονιού") else say("rain", "βροχής")
                when {
                    wet != "0.0" -> {
                        append(say(", $wet mm of $falls", ", $wet χιλιοστά $falls"))
                        if (chance != null) append(say(" (chance $chance%)", " (πιθανότητα $chance%)"))
                    }
                    chance != null && chance >= 30 -> append(say(", chance of $falls $chance%", ", πιθανότητα $falls $chance%"))
                    else -> append(say(", dry", ", χωρίς βροχή"))
                }
                at("wind_speed_10m_max")?.roundToInt()?.takeIf { it >= 30 }?.let { append(say(", wind up to $it km/h", ", άνεμος έως $it χλμ/ώρα")) }
                append(".\n")
            }
            if (days.isEmpty() && now.of("temperature_2m").number() == null) throw ToolException(Deed.Outcome.FAILED, "The weather service answered with nothing.")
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
        private const val DAYS = 7

        /** The coldest that a day gets, in degrees, from which on what falls may be snow. */
        private const val FREEZES = 1

        /** How what it found begins, before the name of the place. */
        private const val IN = "The weather in "
        private const val IN_GREEK = "Ο καιρός, "

        /** How high a place lies, as it is said behind its name. */
        private val height = Regex(", (?:[0-9]+ m above the sea|υψόμετρο [0-9]+ μέτρα)$")
        private val day = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)
        private val dayInGreek = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("el"))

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

        private fun named(date: String?, greek: Boolean): String = try {
            LocalDate.parse(date.orEmpty()).format(if (greek) dayInGreek else day)
        } catch (e: DateTimeParseException) {
            date.orEmpty()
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
