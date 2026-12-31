package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.ToolException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import kotlin.math.roundToInt

/**
 * How clean the air over a town is, from Open-Meteo, which has it from the Copernicus service of the European
 * Union: free, without an account, and all it gets to know is where the town lies.
 */
class Air(web: Web) : Afar(web) {
    override val name = "air"
    override val title = "Air" to "Αέρας"
    override val about = "how clean the air is at a place right now: the European air quality index, fine particles, dust from the desert, ozone and the UV index. Give the town."
    override val shown = listOf("How is the air quality in Milan today?" to "Milan", "Έχει αφρικανική σκόνη σήμερα στην Αθήνα;" to "Αθήνα")
    override val live = true

    override val hints = beginnings(
        "ποιοτητα (?:του )?αερα|ατμοσφαιρικ\\p{L}* ρυπανσ|ρυπανση τησ ατμοσφαιρασ|ρυπανση|μολυνση τησ ατμοσφαιρασ|νεφοσ(?![\\p{L}])|αιθαλομιχλ|μικροσωματιδ|αιωρουμεν|pm ?2[.,]5|pm ?10|" +
            "αφρικανικ\\p{L}* σκονη|σκονη απο|εχει σκονη|εχουμε σκονη|οζον|δεικτη\\p{L}* uv|uv(?![\\p{L}])|υπεριωδ|καθαρ\\p{L}+ (?:ειναι )?(?:ο )?αερα|αερα\\p{L}* (?:ειναι )?καθαρ|" +
            "air quality|air pollution|pollution|smog|aqi(?![\\p{L}])|fine dust|particulate|saharan dust|african dust|dust in the air|ozone|uv index|ultraviolet|clean air|air (?:is )?clean",
    )
    private val dusty = beginnings("σκονη|dust")
    private val sunny = beginnings("uv(?![\\p{L}])|υπεριωδ|ultraviolet|αντηλιακ|sunscreen")

    override val terms get() = listOf(
        Days.vocabulary,
        beginnings(
            "αερα|ατμοσφαιρ|επιπεδ|δεικτη|τιμεσ|τιμη|καθαρ|βρωμικ|μολυσμεν|σκονη|σαχαρα|αφρικ|εξω|ηλιο|αντηλιακ|υψηλ|χαμηλ|καλη|κακη|πολυ|πωσ|ποσο|ποση|" +
                "air|quality|levels?|index|clean|dirty|polluted|dust|outside|outdoors|sun|sunscreen|high|low|good|bad|very|like|how|much",
        ),
    )

    override fun says(answer: String, found: String, task: String): Boolean = Facts.said(answer, found.lineSequence().firstOrNull().orEmpty().substringAfter("): ").substringBefore(" ("))

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val site = site(input, greek) ?: return aside(
            greek,
            "For which town? Ask me like this: how clean is the air in Thessaloniki?",
            "Για ποια πόλη; Ρώτα με έτσι: πόσο καθαρός είναι ο αέρας στη Θεσσαλονίκη;",
        )
        val found = Json.read(
            web.read(
                "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${degrees(site.latitude)}&longitude=${degrees(site.longitude)}" +
                    "&current=european_aqi,pm10,pm2_5,nitrogen_dioxide,ozone,sulphur_dioxide,dust,uv_index&hourly=uv_index&forecast_days=1&timezone=auto",
                most = 60_000,
            ).text,
        )
        val now = found.of("current")
        fun at(key: String): Double? = now.of(key).number()
        fun whole(value: Double) = Facts.written(value.roundToInt().toLong(), greek)
        val index = at("european_aqi")
        val parts = listOf("pm2_5" to "PM2.5", "pm10" to "PM10").mapNotNull { (key, name) -> at(key)?.let { "${if (greek) name.replace('.', ',') else name}: ${whole(it)}" } }
        val gases = listOfNotNull(
            at("nitrogen_dioxide")?.let { say(greek, "nitrogen dioxide", "διοξείδιο του αζώτου") + ": ${whole(it)}" },
            at("ozone")?.let { say(greek, "ozone", "όζον") + ": ${whole(it)}" },
            at("sulphur_dioxide")?.let { say(greek, "sulphur dioxide", "διοξείδιο του θείου") + ": ${whole(it)}" },
        )
        if (index == null && parts.isEmpty() && gases.isEmpty()) throw ToolException(Deed.Outcome.FAILED, "The air quality service answered with nothing.")
        val hour = now.of("time").word()?.substringAfter('T', "")?.takeIf { it.isNotEmpty() }
        val head = say(greek, "Air quality in ${site.title} now", "Ποιότητα αέρα, ${site.title}, τώρα") + (hour?.let { " ($it)" } ?: "") + ": "
        val flat = flat(input)
        val lines = ArrayList<String>()
        lines += head + (
            index?.let {
                say(greek, "${grade(it, false)}, index ${whole(it)} on the European scale (up to 20 good, over 100 extremely poor).", "${grade(it, true)}, δείκτης ${whole(it)} στην ευρωπαϊκή κλίμακα (έως 20 καλή, πάνω από 100 εξαιρετικά κακή).")
            } ?: say(greek, "no index right now.", "χωρίς δείκτη αυτή τη στιγμή.")
            )
        if (parts.isNotEmpty() || gases.isNotEmpty()) {
            lines += say(greek, "Fine particles ", "Μικροσωματίδια ") + (parts + gases).joinToString(" · ") + say(greek, " (micrograms in a cubic metre).", " (μικρογραμμάρια στο κυβικό μέτρο).")
        }
        val dust = at("dust")?.let { amount ->
            val much = when {
                amount < 20 -> say(greek, "hardly any", "ουσιαστικά καθόλου")
                amount < 50 -> say(greek, "a little", "λίγη")
                amount < 150 -> say(greek, "a lot", "αρκετή")
                else -> say(greek, "very much", "πάρα πολλή")
            }
            say(greek, "Dust from the desert: $much (${whole(amount)}).", "Σκόνη από την έρημο: $much (${whole(amount)}).")
        }
        val highest = found.of("hourly").of("uv_index").items().mapNotNull { it.number() }.maxOrNull()
        val sun = at("uv_index")?.let { uv ->
            say(greek, "UV index now: ${whole(uv)} (${rays(uv, false)})", "Δείκτης UV τώρα: ${whole(uv)} (${rays(uv, true)})") +
                (highest?.takeIf { it.roundToInt() > uv.roundToInt() }?.let { say(greek, ", up to ${whole(it)} (${rays(it, false)}) today", ", σήμερα έως ${whole(it)} (${rays(it, true)})") } ?: "") + "."
        }
        // What was asked for is said first, and what was not asked for only where it matters.
        val asked = listOfNotNull(dust.takeIf { dusty.containsMatchIn(flat) }, sun.takeIf { sunny.containsMatchIn(flat) })
        val others = listOfNotNull(dust.takeIf { it !in asked && (at("dust") ?: 0.0) >= 20 }, sun.takeIf { it !in asked })
        if (index != null && index >= 60) lines += say(greek, "Whoever has trouble breathing does better not to exert themselves outdoors.", "Όσοι έχουν αναπνευστικά προβλήματα καλό είναι να αποφύγουν την κόπωση έξω.")
        return (asked + lines + others).joinToString("\n")
    }

    private companion object {
        fun grade(index: Double, greek: Boolean): String = when {
            index < 20 -> say(greek, "good", "καλή")
            index < 40 -> say(greek, "fair", "ικανοποιητική")
            index < 60 -> say(greek, "moderate", "μέτρια")
            index < 80 -> say(greek, "poor", "κακή")
            index < 100 -> say(greek, "very poor", "πολύ κακή")
            else -> say(greek, "extremely poor", "εξαιρετικά κακή")
        }

        fun rays(index: Double, greek: Boolean): String = when (index.roundToInt()) {
            in Int.MIN_VALUE..2 -> say(greek, "low", "χαμηλός")
            in 3..5 -> say(greek, "moderate", "μέτριος")
            in 6..7 -> say(greek, "high", "υψηλός")
            in 8..10 -> say(greek, "very high", "πολύ υψηλός")
            else -> say(greek, "extreme", "ακραίος")
        }
    }
}

/**
 * The sea in front of a place: how high its waves are, how hard the wind blows over it and how warm its water
 * is, from the sea and weather forecasts of Open-Meteo. Free, without an account, and all it gets to know is
 * where the place lies.
 */
class Sea(web: Web, private val clock: () -> Instant = Instant::now) : Afar(web) {
    override val name = "sea"
    override val title = "Sea" to "Θάλασσα"
    override val about = "the sea at a coast now and in the next days: the height of the waves, the wind in Beaufort and the temperature of the water. Give the place."
    override val shown = listOf("How rough is the sea at Mykonos today?" to "Mykonos", "Πόσα μποφόρ έχει αύριο στη Ραφήνα;" to "Ραφήνα")
    override val live = true

    override val hints = beginnings(
        "θαλασσα|κυμα(?![\\p{L}])|κυματα|κυματισμ|μποφορ|φουρτουν|τρικυμι|θερμοκρασια (?:εχει )?(?:το νερο|του νερου|τησ θαλασσασ|η θαλασσα)|νερο τησ θαλασσασ|" +
            "ποσο (?:κρυο|ζεστο) ειναι το νερο|ποσουσ βαθμουσ (?:εχει|ειναι) (?:το νερο|η θαλασσα)|(?:κρυο|ζεστο|παγωμενο) (?:ειναι )?το νερο|" +
            "sea(?![\\p{L}])|seas(?![\\p{L}])|waves?(?![\\p{L}])|swell(?![\\p{L}])|surf(?![\\p{L}])|beaufort|water temperature|sea temperature",
    )

    override val terms get() = listOf(
        Days.vocabulary,
        beginnings(
            "θαλασσ|κυμα|ανεμ|αερα|φυσα|βοριασ|νοτιασ|μελτεμ|νερο|θερμοκρασια|βαθμ|ζεστ|κρυ|ηρεμ|ησυχ|ταραγμεν|αγρι|μπανιο|κολυμπ|βουτι|ψαρεμα|βαρκα|σκαφοσ|ιστιοπλο|παραλια|ακτη|λιμανι|ανοιχτα|υψοσ|μετρα|καιρο|πωσ|ποσο|ποσα|" +
                "wind|windy|blow|water|temperature|warm|cold|calm|rough|choppy|swim|swimming|dip|fishing|boat|sail|sailing|beach|coast|harbour|harbor|port|height|high|metres|meters|weather|conditions|like|off|out|how|much|many",
        ),
    )

    override fun says(answer: String, found: String, task: String): Boolean =
        Facts.said(answer, (found.lineSequence().firstOrNull { "): " in it } ?: found.lineSequence().firstOrNull().orEmpty()).substringAfter("): ").substringBefore(". "))

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val site = site(input, greek) ?: return aside(
            greek,
            "For which place? Ask me like this: how is the sea at Rafina tomorrow?",
            "Για ποιο μέρος; Ρώτα με έτσι: πώς είναι η θάλασσα αύριο στη Ραφήνα;",
        )
        val where = "latitude=${degrees(site.latitude)}&longitude=${degrees(site.longitude)}"
        val sea = try {
            Json.read(
                web.read(
                    "https://marine-api.open-meteo.com/v1/marine?$where&current=wave_height,wave_direction,wave_period,sea_surface_temperature" +
                        "&daily=wave_height_max,wave_direction_dominant&timezone=auto&forecast_days=$DAYS",
                    most = 60_000,
                ).text,
            )
        } catch (e: ToolException) {
            // Asked about a place far from any sea, the service answers that it has nothing for it.
            if (e.outcome == Deed.Outcome.OFFLINE || e.message?.contains("(400)") != true) throw e
            null
        }
        // The wind over it comes from the forecast of the weather. Without it the waves stand alone.
        val air = try {
            Json.read(
                web.read(
                    "https://api.open-meteo.com/v1/forecast?$where&current=wind_speed_10m,wind_direction_10m,wind_gusts_10m" +
                        "&daily=wind_speed_10m_max,wind_direction_10m_dominant&timezone=auto&forecast_days=$DAYS",
                    most = 60_000,
                ).text,
            )
        } catch (e: ToolException) {
            if (e.outcome == Deed.Outcome.OFFLINE || sea == null) throw e
            null
        }
        val waves = sea.of("current")
        val height = waves.of("wave_height").number()
        val warm = waves.of("sea_surface_temperature").number()
        val highest = sea.of("daily").of("wave_height_max").items().map { it.number() }
        // The sea that the forecast took for this place, where it says so: a town in the middle of the land has none nearby.
        val away = sea.of("latitude").number()?.let { latitude -> sea.of("longitude").number()?.let { Atlas.distance(site.latitude, site.longitude, latitude, it) } }
        val dry = sea == null || (height == null && warm == null && highest.all { it == null }) || (away != null && away > FAR)

        fun metres(value: Double) = Facts.written(value, greek, 1) + say(greek, " m", " μ.")
        fun fast(speed: Double) = " (${speed.roundToInt()} " + say(greek, "km/h", "χλμ/ώρα") + ")"
        fun blows(speed: Double, from: Double?): String = Told.beaufort(speed).let { force ->
            when {
                force == 0 -> say(greek, "no wind", "άπνοια")
                from == null -> say(greek, "wind force $force", "άνεμος $force μποφόρ") + fast(speed)
                else -> say(greek, "${Told.wind(from, false)} wind, force $force", "άνεμος ${Told.wind(from, true)} $force μποφόρ") + fast(speed)
            }
        }
        fun upTo(speed: Double, from: Double?): String = Told.beaufort(speed).let { force ->
            when {
                force == 0 -> say(greek, "no wind", "άπνοια")
                from == null -> say(greek, "wind up to force $force", "άνεμος έως $force μποφόρ")
                else -> say(greek, "${Told.wind(from, false)} wind up to force $force", "άνεμος ${Told.wind(from, true)} έως $force μποφόρ")
            }
        }
        val wind = air.of("current")
        val now = ArrayList<String>()
        if (!dry) height?.let { high ->
            now += state(high, greek).lowercase() + say(greek, ", waves of ${metres(high)}", ", κύμα ${metres(high)}") +
                (waves.of("wave_direction").number()?.takeIf { high >= 0.2 }?.let { say(greek, " from the ${Atlas.wind(it, false)}", " από ${Atlas.wind(it, true)}") } ?: "") +
                (waves.of("wave_period").number()?.takeIf { high >= 0.2 && it >= 1 }?.let { say(greek, " every ${it.roundToInt()} seconds", " κάθε ${it.roundToInt()} δευτερόλεπτα") } ?: "")
        }
        wind.of("wind_speed_10m").number()?.let { speed ->
            now += blows(speed, wind.of("wind_direction_10m").number()) +
                (wind.of("wind_gusts_10m").number()?.takeIf { it >= speed + 15 }?.let { say(greek, ", gusts up to ${it.roundToInt()}", ", ριπές έως ${it.roundToInt()}") } ?: "")
        }
        if (!dry) warm?.let { now += say(greek, "water ${it.roundToInt()} °C", "νερό ${it.roundToInt()} °C") }
        val hour = (if (dry) wind else waves).of("time").word()?.substringAfter('T', "")?.takeIf { it.isNotEmpty() }
        val lines = ArrayList<String>()
        if (dry) lines += say(greek, "The forecast knows no sea near ${site.title}. The wind there:", "Η πρόγνωση δεν γνωρίζει θάλασσα κοντά στο μέρος «${site.title}». Ο άνεμος εκεί:")
        val head = when {
            dry -> say(greek, "Now", "Τώρα")
            else -> say(greek, "The sea at ${site.title} now", "Θάλασσα, ${site.title}, τώρα")
        } + (hour?.let { " ($it)" } ?: "") + ": "
        if (now.isNotEmpty()) lines += head + Told.sentences(now).replaceFirstChar { it.lowercase() }
        else if (!dry) lines += say(greek, "The sea at ${site.title}:", "Θάλασσα, ${site.title}:")
        if (!dry && away != null && away > ASIDE) {
            lines += say(greek, "The nearest sea of the forecast is ${Told.far(away, false)} from there.", "Η πιο κοντινή θάλασσα της πρόγνωσης απέχει ${Told.far(away, true)} από εκεί.")
        }
        val daily = (if (dry) air else sea).of("daily")
        val today = try {
            LocalDate.parse(daily.of("time").items().firstOrNull().word().orEmpty())
        } catch (e: DateTimeParseException) {
            clock().atZone(site.zone ?: ZoneOffset.UTC).toLocalDate()
        }
        val windy = air.of("daily")
        daily.of("time").items().forEachIndexed { index, day ->
            val date = try {
                LocalDate.parse(day.word().orEmpty())
            } catch (e: DateTimeParseException) {
                return@forEachIndexed
            }
            val parts = listOfNotNull(
                highest.getOrNull(index)?.takeIf { !dry }?.let { say(greek, "waves up to ${metres(it)}", "κύμα έως ${metres(it)}") },
                windy.of("wind_speed_10m_max").items().getOrNull(index).number()?.let { speed -> upTo(speed, windy.of("wind_direction_10m_dominant").items().getOrNull(index).number()) },
            )
            if (parts.isNotEmpty()) lines += Told.sentence(Days.told(date, today, greek).replaceFirstChar { it.uppercase() } + ": " + parts.joinToString(", "))
        }
        if (lines.size == (if (dry) 1 else 0)) throw ToolException(Deed.Outcome.FAILED, "The forecast of the sea answered with nothing.")
        if (!dry) lines += say(greek, "A forecast for open water: close to the shore and in bays the sea is calmer.", "Πρόγνωση για ανοιχτή θάλασσα: κοντά στην ακτή και μέσα σε κόλπους είναι πιο ήρεμη.")
        return lines.joinToString("\n")
    }

    private companion object {
        const val DAYS = 3

        /** Kilometres between a place and the sea that the forecast took for it, from which on the place has no sea, and from which on that is said. */
        const val FAR = 60.0
        const val ASIDE = 15.0

        /** What sailors call a sea by the height of its waves. */
        fun state(metres: Double, greek: Boolean): String = when {
            metres < 0.1 -> say(greek, "Calm", "Γαλήνια")
            metres < 0.5 -> say(greek, "Smooth", "Ήρεμη")
            metres < 1.25 -> say(greek, "Slight", "Λίγο ταραγμένη")
            metres < 2.5 -> say(greek, "Moderate", "Ταραγμένη")
            metres < 4 -> say(greek, "Rough", "Κυματώδης")
            metres < 6 -> say(greek, "Very rough", "Πολύ κυματώδης")
            metres < 9 -> say(greek, "High", "Τρικυμιώδης")
            else -> say(greek, "Very high", "Πολύ τρικυμιώδης")
        }
    }
}

/**
 * Where the earth shook, how hard and when, from the European-Mediterranean Seismological Centre: free and
 * without an account. All it gets to know is the part of the world that was asked about.
 */
class Quakes(web: Web, private val clock: () -> Instant = Instant::now, private val zone: () -> ZoneId = ZoneId::systemDefault) : Afar(web) {
    override val name = "quakes"
    override val title = "Earthquakes" to "Σεισμοί"
    override val about = "the latest earthquakes: where, when and how strong, in Greece, near a town or in the world. Give the place, or nothing for the latest ones."
    override val shown = listOf("Was there an earthquake in Crete just now?" to "Crete", "Έγινε σεισμός πριν από λίγο;" to "σεισμός")
    override val live = true

    override val hints = beginnings("σεισμ|ριχτερ|σεισμικ\\p{L}* δονησ|μετασεισμ|κουνηθηκ|κουνησε|ταρακουν|earthquakes?|quakes?(?![\\p{L}])|tremors?(?![\\p{L}])|seismic|aftershocks?|richter")
    private val world = beginnings("κοσμο|παγκοσμι|πλανητη|γη(?![\\p{L}])|world|worldwide|global|globally|planet|earth(?![\\p{L}])")
    private val strongest = beginnings("μεγαλυτερ|ισχυροτερ|δυνατοτερ|πιο δυνατ|πιο ισχυρ|πιο μεγαλ|strongest|biggest|largest|most powerful")

    /** A part of the world by its name: where it is said to be, between which parallels and meridians it lies, and from which magnitude an earthquake there is told. */
    private class Land(val where: Pair<String, String>, val names: String, val south: Double, val north: Double, val west: Double, val east: Double, val least: Double) {
        val known = beginnings(names)
        val box get() = "&minlat=$south&maxlat=$north&minlon=$west&maxlon=$east"
    }

    private val lands = listOf(
        Land("in Crete" to "στην Κρήτη", "κρητη|crete|cretan", 34.3, 36.2, 22.8, 27.0, 2.0),
        Land("in the Peloponnese" to "στην Πελοπόννησο", "πελοποννησ|μορια|peloponnes", 36.2, 38.45, 20.9, 23.7, 2.0),
        Land("in the Dodecanese" to "στα Δωδεκάνησα", "δωδεκανησ|dodecanese", 35.2, 37.7, 26.0, 28.6, 2.0),
        Land("in the Cyclades" to "στις Κυκλάδες", "κυκλαδ|cyclades", 36.1, 38.1, 24.0, 26.3, 2.0),
        Land("in the Ionian Sea" to "στο Ιόνιο", "ιονιο|επτανησ|ionian", 36.4, 40.0, 19.0, 21.4, 2.0),
        Land("in Evia" to "στην Εύβοια", "ευβοια|evia|euboea", 37.8, 39.2, 22.7, 24.8, 2.0),
        Land("in Attica" to "στην Αττική", "αττικη|attica", 37.5, 38.5, 22.9, 24.3, 2.0),
        Land("in Thessaly" to "στη Θεσσαλία", "θεσσαλια|thessaly", 38.9, 40.1, 21.1, 23.6, 2.0),
        Land("in Epirus" to "στην Ήπειρο", "ηπειρο|epirus", 38.9, 40.4, 19.9, 21.6, 2.0),
        Land("in Macedonia" to "στη Μακεδονία", "μακεδονια|macedonia", 39.8, 41.6, 20.7, 25.0, 2.0),
        Land("in Thrace" to "στη Θράκη", "θρακη|thrace", 40.5, 41.9, 24.7, 26.8, 2.0),
        Land("in Central Greece" to "στη Στερεά Ελλάδα", "στερεα|ρουμελη|central greece", 37.9, 39.2, 21.2, 23.8, 2.0),
        Land("in the Gulf of Corinth" to "στον Κορινθιακό", "κορινθιακ|gulf of corinth", 37.8, 38.6, 21.6, 23.3, 2.0),
        Land("in the Aegean" to "στο Αιγαίο", "αιγαιο|aegean", 35.0, 41.0, 22.8, 28.6, 2.0),
        Land("in and around Greece" to "στην Ελλάδα και γύρω της", "ελλαδα|ελλαδοσ|ελληνικ|greece|greek", 33.5, 42.0, 18.5, 30.5, 2.0),
        Land("in Cyprus" to "στην Κύπρο", "κυπρο|cyprus", 33.8, 36.2, 31.5, 35.2, 2.0),
        Land("in Turkey" to "στην Τουρκία", "τουρκια|turkey|turkiye", 35.5, 42.3, 25.5, 45.0, 3.0),
        Land("in Italy" to "στην Ιταλία", "ιταλια|italy", 36.0, 47.5, 6.5, 19.0, 3.0),
        Land("in Albania" to "στην Αλβανία", "αλβανια|albania", 39.5, 42.8, 19.0, 21.2, 2.5),
        Land("in Bulgaria" to "στη Βουλγαρία", "βουλγαρια|bulgaria", 41.1, 44.4, 22.2, 28.8, 2.5),
        Land("in Romania" to "στη Ρουμανία", "ρουμανια|romania", 43.5, 48.5, 20.0, 30.0, 3.0),
        Land("in Spain" to "στην Ισπανία", "ισπανια|spain", 35.5, 44.0, -10.0, 4.5, 3.0),
        Land("in Portugal" to "στην Πορτογαλία", "πορτογαλια|portugal", 36.5, 42.3, -10.0, -6.0, 3.0),
        Land("in Iceland" to "στην Ισλανδία", "ισλανδια|iceland", 62.5, 67.5, -25.5, -12.5, 3.0),
        Land("in the Mediterranean" to "στη Μεσόγειο", "μεσογειο|mediterranean", 30.0, 46.0, -6.0, 36.5, 3.5),
        Land("in Europe" to "στην Ευρώπη", "ευρωπη|europe", 34.0, 72.0, -25.0, 45.0, 4.0),
        Land("in Morocco" to "στο Μαρόκο", "μαροκο|morocco", 27.0, 36.2, -13.5, -0.9, 3.5),
        Land("in Iran" to "στο Ιράν", "ιραν(?![\\p{L}])|iran(?![\\p{L}])", 25.0, 40.0, 44.0, 63.5, 4.0),
        Land("in Afghanistan" to "στο Αφγανιστάν", "αφγανισταν|afghanistan", 29.0, 38.6, 60.0, 75.0, 4.0),
        Land("in Nepal" to "στο Νεπάλ", "νεπαλ|nepal", 26.0, 31.0, 79.5, 88.5, 4.0),
        Land("in China" to "στην Κίνα", "κινα(?![\\p{L}])|china", 18.0, 54.0, 73.0, 135.0, 4.5),
        Land("in Japan" to "στην Ιαπωνία", "ιαπωνια|japan", 24.0, 46.0, 122.0, 149.0, 4.0),
        Land("in Taiwan" to "στην Ταϊβάν", "ταιβαν|taiwan", 21.5, 25.6, 119.0, 122.6, 4.0),
        Land("in the Philippines" to "στις Φιλιππίνες", "φιλιππιν|philippines", 4.0, 21.5, 116.0, 127.5, 4.5),
        Land("in Indonesia" to "στην Ινδονησία", "ινδονησια|indonesia", -11.0, 6.5, 94.0, 141.5, 4.5),
        Land("in New Zealand" to "στη Νέα Ζηλανδία", "νεα ζηλανδια|new zealand", -48.0, -33.5, 165.0, 179.9, 4.0),
        Land("in Alaska" to "στην Αλάσκα", "αλασκα|alaska", 51.0, 72.0, -180.0, -129.0, 4.0),
        Land("in California" to "στην Καλιφόρνια", "καλιφορνια|california", 32.0, 42.2, -125.5, -114.0, 3.0),
        Land("in Mexico" to "στο Μεξικό", "μεξικο|mexico", 14.0, 33.0, -118.5, -86.0, 4.0),
        Land("in Peru" to "στο Περού", "περου(?![\\p{L}])|peru(?![\\p{L}])", -18.6, 0.2, -81.6, -68.5, 4.0),
        Land("in Chile" to "στη Χιλή", "χιλη(?![\\p{L}])|chile", -56.0, -17.0, -77.0, -66.0, 4.0),
    )
    private val home get() = lands.first { it.north == 42.0 && it.south == 33.5 }
    private val landed = beginnings(lands.joinToString("|") { it.names })
    private val week = beginnings("εβδομαδα|τελευται\\p{L}+ (?:μερεσ|ημερεσ)|week|last (?:few )?days|recent days")

    /** Of another year: that is history, and nothing that happened these days. */
    private val year = Regex("(?<![0-9.,:/])(1[0-9]{3}|20[0-9]{2})(?![0-9.,:/])")

    override val terms get() = listOf(
        Days.vocabulary, world, strongest, week, landed,
        beginnings(
            "εγινε|εγιναν|γινεται|γινονται|ειχαμε|ειχε|νιωσ|αισθαν|καταλαβ|τελευται|προσφατ|επικεντρο|μεγεθοσ|ενταση|βαθμ|ποσο δυνατ|ποσα|ωρα|ωρεσ|λεπτα|περιοχη|κοντα|πριν|μολισ|δονηση|σπιτι|κρεβατι|" +
                "was|were|happen|happened|feel|felt|latest|last|recent|recently|epicent|magnitude|strong|big|hours?|minutes|area|near|ago|just|shake|shaking|shook|house|bed|any",
        ),
    )

    /**
     * Where the earth shook, and next to nothing else. What an earthquake is and what to do in one are other
     * questions, and so is one of years ago: an encyclopedia knows that.
     */
    override fun fits(task: String): Boolean = flat(task).let { flat ->
        hints.containsMatchIn(flat) && !wondering(flat) && !apart.containsMatchIn(flat) && year.findAll(flat).none { it.value.toInt() != clock().atZone(zone()).year } &&
            // "When was the earthquake of Lisbon" is asked about one that has a name: the last one of a place is said to be the last.
            !(dated.containsMatchIn(flat) && !recent.containsMatchIn(flat) && (landed.containsMatchIn(flat) || named(task).places.isNotEmpty()))
    } && near(task)

    private val dated = beginnings("ποτε εγινε|ποτε ηταν|ποτε ειχε γινει|ποια χρονια|ποια χρονολογια|ποιο ετοσ|when was|when did|what year|which year|in what year")
    private val recent = beginnings("τελευται|προσφατ|μολισ|πριν απο λιγο|last|latest|recent|just")

    private val apart = beginnings(
        "σεισμο\\p{L}* (?:τησ|του|των)(?![\\p{L}])|τι ειναι|τι σημαινει|πωσ γινεται|πωσ γινονται|πωσ δημιουργ|πωσ μετρ|ιστορια|μεταφρασ|ασκηση|προβλεψ|θα γινει|θα εχουμε|προστασια|μετρα προστασιασ|" +
            "what is an?(?![\\p{L}])|what are(?![\\p{L}])|what causes|how do(?![\\p{L}])|how does|how are|history|translate|drill|predict|will there|insurance|ασφαλ",
    )

    override fun says(answer: String, found: String, task: String): Boolean =
        found.lineSequence().firstOrNull { it.startsWith("- ") }?.let { line -> Figures.number.find(line.substringAfter(": "))?.let { Facts.said(answer, it.value) } } ?: true

    private class Shock(val at: Instant, val size: Double, val deep: Double?, val latitude: Double, val longitude: Double, val region: String)

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val read = Flat(input)
        val flat = read.flat
        val now = clock()
        val here = zone()
        val today = now.atZone(here).toLocalDate()
        val named = named(input)
        // A part of the world that it knows by its name, unless a town is named as well, which says more.
        val land = lands.firstNotNullOfOrNull { land -> land.known.find(flat)?.let { it.range to land } }
        val town = named.towns.firstOrNull { town -> land == null || town.first.last < land.first.first || town.first.first > land.first.last }
        val stranger = named.strangers.firstOrNull()
        // Any other country stands in the atlas as its capital: asked about one, the land around the capital is looked at, widely.
        val wide = town != null && listOf(town.second.english, town.second.greek).none { flat.substring(town.first.first, town.first.last + 1).startsWith(flat(it).take(4)) } &&
            town.second.zone.id.let { it != "Europe/Athens" && it != "Asia/Nicosia" }
        val site = when {
            town != null -> Site.of(town.second, greek)
            land != null -> null
            stranger != null -> site(stranger, greek)
            else -> null
        }
        val local = greek || Atlas.home(here)?.zone?.id.let { it == "Europe/Athens" || it == "Asia/Nicosia" }
        val everywhere = site == null && (world.containsMatchIn(flat) || land == null && !local)
        val area = if (site != null || everywhere) null else land?.second ?: home
        val radius = if (wide) WIDE else NEAR
        val least = when {
            area != null -> area.least
            everywhere -> 4.5
            wide -> 4.0
            else -> 2.0
        }
        val bounds = when {
            site != null -> "&lat=${degrees(site.latitude)}&lon=${degrees(site.longitude)}&maxradius=$radius"
            area != null -> area.box
            else -> ""
        }
        val span = Days.find(input, today, past = true)?.takeIf { !it.from.isAfter(today) }
        val last = span?.to?.let { if (it.isAfter(today)) today else it }
        val since = when {
            span != null -> span.from.atStartOfDay(here).toInstant()
            else -> now.minus(Duration.ofDays(DAYS))
        }
        val until = span?.to?.plusDays(1)?.atStartOfDay(here)?.toInstant()?.takeIf { it.isBefore(now) }
        val ordered = if (strongest.containsMatchIn(flat)) "magnitude" else "time"
        val address = "https://www.seismicportal.eu/fdsnws/event/1/query?format=json&limit=$MOST&minmag=$least$bounds&start=${stamp(since)}" + (until?.let { "&end=${stamp(it)}" } ?: "") + "&orderby=$ordered&nodata=404"
        val shocks = try {
            Json.read(web.read(address, most = 200_000).text).of("features").items().mapNotNull { feature ->
                val about = feature.of("properties")
                Shock(
                    at = about.of("time").word()?.let { moment(it) } ?: return@mapNotNull null,
                    size = about.of("mag").number() ?: return@mapNotNull null,
                    deep = about.of("depth").number(),
                    latitude = about.of("lat").number() ?: return@mapNotNull null,
                    longitude = about.of("lon").number() ?: return@mapNotNull null,
                    region = about.of("flynn_region").word().orEmpty(),
                )
            }
        } catch (e: ToolException) {
            // That is how the service says that the earth was quiet: with a page that is not there, or with an empty one.
            if (e.outcome != Deed.Outcome.NOTHING && e.message?.contains("(204)") != true) throw e
            emptyList()
        }
        val around = when {
            site != null -> say(greek, "within ${Told.far(radius * DEGREE, false)} of ${site.title}", "σε ακτίνα ${Told.far(radius * DEGREE, true)} από: ${site.title}")
            area != null -> if (greek) area.where.second else area.where.first
            else -> say(greek, "in the world", "στον κόσμο")
        }
        val time = when {
            span == null -> say(greek, "in the last $DAYS days", "τις τελευταίες $DAYS μέρες")
            span.single || last == span.from -> Days.told(span.from, today, greek)
            last == today -> say(greek, "since ${Days.day(span.from, false, today)}", "από ${Days.day(span.from, true, today)} μέχρι σήμερα")
            else -> say(greek, "from ${Days.day(span.from, false, today)} to ${Days.day(span.to, false, today)}", "από ${Days.day(span.from, true, today)} έως ${Days.day(span.to, true, today)}")
        }
        val size = Facts.written(least, greek, 1)
        if (shocks.isEmpty()) {
            return aside(greek, "No earthquake of magnitude $size or more $around, $time.", "Κανένας σεισμός από $size Ρίχτερ και πάνω $around, $time.") + " " + SOURCE.let { if (greek) it.second else it.first }
        }
        val head = when {
            ordered == "magnitude" -> say(greek, "The strongest earthquakes $around, $time", "Οι ισχυρότεροι σεισμοί $around, $time")
            else -> say(greek, "The latest earthquakes $around, $time", "Οι τελευταίοι σεισμοί $around, $time")
        } + say(greek, ", of magnitude $size and more:", ", από $size Ρίχτερ και πάνω:")
        val lines = shocks.map { shock ->
            val at = shock.at.atZone(here)
            val ago = Duration.between(shock.at, now).toMinutes()
            val passed = if (ago in 0 until RECENT) " (" + say(greek, "${Spans.told(ago.toInt(), false)} ago", "πριν από ${Spans.told(ago.toInt(), true)}") + ")" else ""
            val (near, far) = Atlas.nearest(shock.latitude, shock.longitude)
            val where = when {
                far < CLOSE -> say(greek, "at ${near.english}", "στην περιοχή: ${near.greek}")
                far < KNOWN -> Atlas.wind(Atlas.bearing(near.latitude, near.longitude, shock.latitude, shock.longitude), greek).let { wind ->
                    say(greek, "${Told.far(far, false)} $wind of ${near.english}", "${Told.far(far, true)} $wind από: ${near.greek}")
                }
                shock.region.isNotBlank() -> region(shock.region)
                else -> "${Facts.written(shock.latitude, greek, 1)}°, ${Facts.written(shock.longitude, greek, 1)}°"
            }
            "- ${Days.brief(at.toLocalDate(), today, greek)} ${Days.hour(at.toLocalTime())}$passed: " +
                say(greek, "magnitude ${Facts.written(shock.size, false, 1)}", "${Facts.written(shock.size, true, 1)} Ρίχτερ") + ", $where" +
                (shock.region.takeIf { !greek && far < KNOWN && it.isNotBlank() }?.let { " (${region(it)})" } ?: "") +
                (shock.deep?.let { say(greek, ", ${it.roundToInt()} km deep", ", βάθος ${it.roundToInt()} χλμ.") } ?: "")
        }
        return (listOf(head) + lines + (if (greek) SOURCE.second else SOURCE.first)).joinToString("\n")
    }

    private companion object {
        const val MOST = 6
        const val DAYS = 7L

        /** How far around a town an earthquake counts as one of that town, in degrees of the globe, and around a country. */
        const val NEAR = 1.5
        const val WIDE = 8.0

        /** Kilometres to a degree. */
        const val DEGREE = 111.0

        /** Minutes during which an earthquake is said to have been so long ago. */
        const val RECENT = 180L

        /** Kilometres within which an earthquake is at a town, and within which a town says where it was. */
        const val CLOSE = 10.0
        const val KNOWN = 250.0
        val SOURCE = "From the European-Mediterranean Seismological Centre. The first numbers after an earthquake are estimates, and change." to
            "Από το Ευρωμεσογειακό Σεισμολογικό Κέντρο. Τα πρώτα στοιχεία μετά από έναν σεισμό είναι εκτιμήσεις και αλλάζουν."

        fun stamp(moment: Instant): String = moment.toString().substringBefore('.').removeSuffix("Z").take(19)

        fun moment(written: String): Instant? = try {
            Instant.parse(if (written.endsWith("Z") || written.contains('+')) written else written + "Z")
        } catch (e: DateTimeParseException) {
            null
        }

        /** "CRETE, GREECE" as a name is written. */
        fun region(shouted: String): String = word.replace(shouted.lowercase()) { found -> if (found.value in small) found.value else found.value.replaceFirstChar { it.uppercase() } }

        val word = Regex("[\\p{L}]+")

        val small = setOf("of", "the", "and", "near", "off", "in")
    }
}
