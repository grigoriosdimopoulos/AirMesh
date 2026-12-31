package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.ToolException
import java.time.ZoneId
import kotlin.math.roundToInt

/** A place on earth that a tool looks something up for: one that the phone knows, or one that was looked up by its name. */
internal class Site(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    /** Where it lies, from the smallest to the largest: its district, its region, its country. */
    val where: List<String> = emptyList(),
    val zone: ZoneId? = null,
    /** Metres above the sea. */
    val height: Double? = null,
    val people: Long? = null,
    /** What kind of place it is, as geographers write it: PPL for a village, MT for a mountain. */
    val kind: String = "",
    val country: String = "",
) {
    /** With where it lies, for whoever has to tell it from another place of the same name. */
    val title: String get() = if (where.isEmpty()) name else "$name (${where.joinToString(", ")})"

    companion object {
        fun of(place: Atlas.Place, greek: Boolean) = Site(place.name(greek), place.latitude, place.longitude, zone = place.zone)
    }
}

/**
 * Places by their names, from Open-Meteo: free, without an account, and all it gets to know is the name
 * of the place. It knows the towns and villages of the world, its islands, mountains and lakes.
 */
internal class Gazetteer(private val web: Web) {
    /**
     * The places that are called [name], the likeliest first. "Elati Trikala" is a village and where it is: the
     * service knows names only, so the end of what was said is tried as a hint to where.
     *
     * @throws ToolException when the service cannot be asked
     */
    suspend fun find(name: String, greek: Boolean): List<Site> {
        val words = name.split(',', ' ', '\n').map { it.trim('.', '?', '!', ';', ':', '"', '\'', '«', '»', '(', ')') }.filter { it.isNotEmpty() }
        if (words.joinToString("").length < 2) return emptyList()
        for (kept in words.size downTo maxOf(1, words.size - 2)) {
            val places = asked(words.take(kept).joinToString(" "), greek)
            if (places.isEmpty()) continue
            // Where a place lies is said in another case than it is called in: Χανίων for Χανιά. Words begin the same in every case.
            val wanted = words.drop(kept).map { folded(it) }.map { it.take((it.length - 2).coerceIn(3, 5)) }.filter { it.length >= 3 }
            val meant = places.filter { place -> wanted.isNotEmpty() && wanted.all { stem -> place.where.any { begins(it, stem) } } }
            return meant + (places - meant.toSet())
        }
        return emptyList()
    }

    /** The one place that is called [name], or the reason why there is none, said to a model. */
    suspend fun one(name: String, greek: Boolean): Site =
        find(name, greek).firstOrNull() ?: throw ToolException(Deed.Outcome.NOTHING, "No place called \"${name.trim()}\" was found. Give the name of a town, a village or an island.")

    private suspend fun asked(name: String, greek: Boolean): List<Site> {
        if (name.length < 2) return emptyList()
        val language = if (greek) "el" else "en"
        val found = Json.read(web.read("https://geocoding-api.open-meteo.com/v1/search?name=${Web.asked(name)}&count=8&language=$language&format=json", most = 60_000).text)
        return found.of("results").items().mapNotNull { place ->
            val called = place.of("name").word() ?: return@mapNotNull null
            Site(
                name = called,
                latitude = place.of("latitude").number() ?: return@mapNotNull null,
                longitude = place.of("longitude").number() ?: return@mapNotNull null,
                // The capital of a region is called like the region, which says nothing twice.
                where = listOf("admin3", "admin2", "admin1", "country").mapNotNull { place.of(it).word() }.filter { it != called }.distinct().takeLast(3),
                zone = place.of("timezone").word()?.let {
                    try {
                        ZoneId.of(it)
                    } catch (e: Exception) {
                        null
                    }
                },
                height = place.of("elevation").number(),
                people = place.of("population").number()?.toLong()?.takeIf { it > 0 },
                kind = place.of("feature_code").word().orEmpty(),
                country = place.of("country").word().orEmpty(),
            )
        }
    }

    private fun begins(where: String, stem: String): Boolean {
        val text = folded(where)
        var at = text.indexOf(stem)
        while (at >= 0) {
            if (at == 0 || !text[at - 1].isLetterOrDigit()) return true
            at = text.indexOf(stem, at + 1)
        }
        return false
    }
}

/**
 * The places that a task names, for a tool that looks something up there: the towns that the phone knows, and
 * names that nobody here knows, standing where the name of a place would. Those are asked of a [Gazetteer].
 */
internal class Named(
    /** The towns of the [Atlas], in the order in which the task names them. */
    val towns: List<Pair<IntRange, Atlas.Place>>,
    /** What may be the name of a place that the phone does not know, as the task writes it. */
    val strangers: List<Stranger>,
    /** The words of the task, read flat, that are neither: what the tool has no use for. */
    val rest: List<String>,
) {
    /** A name that nobody here knows: where it stands in the task read flat, and whether it is written as names are. */
    class Stranger(val words: String, val range: IntRange, val capital: Boolean, val slot: Boolean)

    /** Every place of the task, known or not, in the order in which it names them. */
    val places: List<Pair<IntRange, Any>> get() = (towns.map { it.first to it.second as Any } + strangers.map { it.range to it as Any }).sortedBy { it.first.first }

    companion object {
        private const val LETTER = "[\\p{L}\\p{N}_]"

        /** What stands in front of the name of a place. */
        private val before = Regex(
            "(?iu)(?<!$LETTER)(?:στον|στην|στη|στο|στα|στουσ|στισ|σε|απο|προσ|μεχρι|εωσ|ωσ|για|κοντα σε|γυρω απο|in|at|near|from|to|for|around|of)(?: (?:τον|την|τη|το|τα|τουσ|τισ|the))? $",
        )

        /** What two words of one name have between them: "Νέα Μάκρη", "Saint-Tropez". */
        private val within = Regex("[ -]")
        private const val MOST_WORDS = 3

        /**
         * Reads [task] for a tool whose own words are [known]. A name that the phone does not know counts as that of a
         * place when it is written with a capital, or stands behind a word like "in": at most [most] of them, each of
         * a few words. Whatever else the tool does not know is the [rest].
         */
        fun read(task: String, known: List<Regex>, most: Int = 1): Named {
            val read = Flat(task)
            val flat = read.flat
            val towns = Atlas.found(flat)
            val spans = Rest.spans(flat, known, towns.map { it.first })
            // Words that stand next to each other are one name.
            val runs = ArrayList<MutableList<IntRange>>()
            spans.forEach { span ->
                val last = runs.lastOrNull()?.last()
                if (last != null && within.matches(flat.substring(last.last + 1, span.first))) runs.last() += span else runs += mutableListOf(span)
            }
            val strangers = ArrayList<Named.Stranger>()
            val rest = ArrayList<String>()
            runs.forEach { run ->
                val range = run.first().first..run.last().last
                val capital = capital(read, run.first())
                val slot = before.containsMatchIn(flat.substring(0, range.first))
                val name = run.size <= MOST_WORDS && run.none { word -> flat.substring(word.first, word.last + 1).any { it.isDigit() } } && (capital || slot)
                if (name && strangers.size < most) strangers += Stranger(read.cut(range), range, capital, slot)
                else run.forEach { rest += flat.substring(it.first, it.last + 1) }
            }
            return Named(towns, strangers, rest)
        }

        /** Whether the word at [range] is written as names are: with a capital, and not because a sentence begins with it. */
        private fun capital(read: Flat, range: IntRange): Boolean {
            val at = read.place(range.first)
            if (!read.text[at].isUpperCase()) return false
            val before = read.text.substring(0, at).trimEnd()
            return before.isNotEmpty() && before.last() !in ".!;?·:"
        }
    }
}

/**
 * A tool for one kind of question that is answered on the internet, about a place: the air over a town, the
 * sea in front of it. The place is read in the task, as its owner wrote it. A town that the phone knows needs
 * nobody to say where it is, and of any other only its name is asked.
 */
abstract class Afar(protected val web: Web) : Sense() {
    final override val online: Boolean get() = true

    override fun ready(): Boolean = web.open()

    private val gazetteer = Gazetteer(web)

    /** How many places a task for it names at most. */
    protected open val most: Int get() = 1

    /** The places that [task] names, and what it has besides them and the words of this tool. */
    internal fun named(task: String): Named = Named.read(task, knows, most)

    /** Whether [task] has next to nothing in it besides what this tool is about and where. */
    protected fun near(task: String): Boolean = named(task).let { named ->
        named.rest.size <= STRAY && Flat(task).let { read -> named.rest.none { Names.capital(it, read, person = false) } }
    }

    /** What it is about, at a place, and next to nothing else: not what smog is, how waves come about, or what to do about either. */
    override fun fits(task: String): Boolean = flat(task).let { hints.containsMatchIn(it) && !general(it) && !wondering(it) && !taught.containsMatchIn(it) } && near(task)

    /** Every word known, and a place that the phone does not know written as names are: with a capital. */
    override suspend fun certain(task: String): Boolean = named(task).let { named -> named.rest.isEmpty() && named.strangers.all { it.capital } }

    /** A place of a task as a tool can use it: one that the phone knows as it is, any other looked up by its name. */
    internal suspend fun site(place: Any, greek: Boolean): Site = when (place) {
        is Atlas.Place -> Site.of(place, greek)
        else -> gazetteer.one((place as Named.Stranger).words, greek)
    }

    /** The first place that [task] names, or nothing where it names none. */
    internal suspend fun site(task: String, greek: Boolean): Site? = named(task).places.firstOrNull()?.let { site(it.second, greek) }

    internal suspend fun places(name: String, greek: Boolean): List<Site> = gazetteer.find(name, greek)

    internal companion object {
        /** A number of a place as addresses on the internet take it. */
        fun degrees(value: Double): String = "%.4f".format(java.util.Locale.ROOT, value)

        /** What asks how something comes about or works: a lesson, and nothing to look up at a place. */
        val taught = beginnings(
            "πωσ σχηματιζ|πωσ δημιουργ|πωσ γινεται|πωσ γινονται|πωσ μετρ|πωσ λειτουργ|πωσ προκαλ|απο τι|ποια ειναι η αιτια|" +
                "what causes|what makes|how do(?![\\p{L}])|how does|how are|how is it (?:made|formed|measured)",
        )
    }
}

/** Numbers of the world outside, as people say them. */
internal object Told {
    /** [text] with a full stop at its end, and only one: "211 χλμ." has its own. */
    fun sentence(text: String): String = if (text.endsWith(".") || text.endsWith(":") || text.endsWith(";")) text else "$text."

    /** One sentence after the other. */
    fun sentences(parts: List<String>): String = parts.joinToString(" ") { sentence(it.replaceFirstChar { letter -> letter.uppercase() }) }

    /** Kilometres, and metres for what is near: "850 m", "2,4 χλμ.", "211 χλμ.". */
    fun far(kilometres: Double, greek: Boolean): String = when {
        kilometres < 1 -> "${((kilometres * 1000 / 10).roundToInt() * 10).coerceAtLeast(10)} " + say(greek, "m", "μ.")
        kilometres < 20 -> Facts.written(kilometres, greek, 1) + say(greek, " km", " χλμ.")
        else -> Facts.written(kilometres.roundToInt().toLong(), greek) + say(greek, " km", " χλμ.")
    }

    private val winds = listOf(
        "north" to "βόρειος", "north-east" to "βορειοανατολικός", "east" to "ανατολικός", "south-east" to "νοτιοανατολικός",
        "south" to "νότιος", "south-west" to "νοτιοδυτικός", "west" to "δυτικός", "north-west" to "βορειοδυτικός",
    )

    /** A wind by where it comes from: "north-east", "βορειοανατολικός". */
    fun wind(degrees: Double, greek: Boolean): String = winds[(((degrees % 360 + 360) % 360 + 22.5) / 45).toInt() % 8].let { if (greek) it.second else it.first }

    /** How strong a wind is on the scale that sailors count in, from its kilometres an hour. */
    fun beaufort(speed: Double): Int = listOf(1.0, 6.0, 12.0, 20.0, 29.0, 39.0, 50.0, 62.0, 75.0, 89.0, 103.0, 118.0).count { speed >= it }
}
