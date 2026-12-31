package com.airmesh.tools

import com.airmesh.agents.Deed
import com.airmesh.agents.ToolException
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where a place lies: its country and region, how high it is and how many people live there, from the list
 * of places of Open-Meteo. Free, without an account, and all it gets to know is the name of the place.
 */
class Place(web: Web) : Afar(web) {
    override val name = "place"
    override val title = "Place" to "Τόπος"
    override val about = "where a town, a village, an island or a mountain lies: its country and region, how many people live there and how high it is. Give its name."
    override val shown = listOf("Where is Lisbon?" to "Lisbon", "Πόσους κατοίκους έχει η Καλαμάτα;" to "Καλαμάτα")

    override val hints = beginnings(
        "που ειναι|που βρισκεται|που βρισκονται|που πεφτει|σε ποια χωρα|σε ποιο[ν]? νομο|σε ποια περιφερεια|σε ποιο νησι|ποσουσ κατοικουσ|ποσοι κατοικοι|πληθυσμ|υψομετρο|συντεταγμεν|" +
            "where is|where's|where are|where exactly|which country|what country|what region|population|how many people live|inhabitants|elevation|altitude|how high is|coordinates of",
    )

    override val terms get() = listOf(
        beginnings(
            "ακριβωσ|χαρτη|χωρα|νομο|περιφερεια|νησι|πολη|χωριο|βουνο|κατοικ|μενουν|ζουν|ψηλα|μετρα|ποσο|" +
                "map|country|region|island|city|town|village|mountain|people|lives?|located|situated|exactly|high|metres|meters|above|sea level",
        ),
    )

    /** Names that people have, and what people call each other at home: where one of them is, no map knows. */
    private val people = wholeWords(
        "(?:γιωργ|νικ|χρηστ|πετρ|παυλ|σπυρ|στελι|τασ|στεφαν|αλεξανδρ|κωνσταντιν|μαρκ|αγγελ|γιαννακ|δημητρακ)(?:οσ|ο|ου)|" +
            "(?:γιαννη|δημητρη|βασιλη|παναγιωτη|θαναση|μιχαλη|αντωνη|βαγγελη|μανωλη|θοδωρη|λευτερη|φωτη|αποστολη|κωστα|ανδρεα|ηλια|λουκα|θωμα|μπαμπα|πατερα|παππου)σ?|" +
            "(?:μαρια|ελενη|κατερινα|αννα|ιωαννα|κωνσταντινα|δημητρα|αγγελικη|χριστινα|αλεξανδρα|ειρηνη|βασιλικη|παναγιωτα|ευαγγελια|δεσποινα|ναταλια|δαναη|ζωη|φωτεινη|ελπιδα|" +
            "μαμα|μανα|μητερα|γιαγια|θεια|νονα)σ?|αδερφ\\p{L}+|αδελφ\\p{L}+|ξαδερφ\\p{L}+|θειοσ|νονοσ|" +
            "john|mary|maria|george|nick|peter|paul|anna|james|michael|mike|david|sarah|emma|tom|kate|alex|chris|helen|bob|alice|jane|joe|sam|ben|laura|lisa|mark|steve|andrew|daniel|" +
            "thomas|robert|william|linda|susan|mom|mum|mother|dad|father|grandma|grandpa|granny|brother|sister|uncle|aunt",
    )

    /** Which way a place lies from here is asked of a compass, and how to get there of a map. */
    private val apart = beginnings("προσ τα που|προσ ποια κατευθυνση|which way|which direction|what direction|πωσ παω|πωσ πανε|how do i get|how to get")

    /** With a place in it that is somebody else's: where the keys of whoever asks are, nobody has written down. Nor where Maria is. */
    override fun fits(task: String): Boolean = flat(task).let { hints.containsMatchIn(it) && !general(it) && !wondering(it) && !mine(it) && !apart.containsMatchIn(it) } &&
        named(task).let { named -> named.places.isNotEmpty() && named.strangers.none { people.containsMatchIn(flat(it.words)) } } && near(task)

    /** Of a town that the phone knows. Any other name may be that of a person, and a model tells them apart. */
    override suspend fun certain(task: String): Boolean = named(task).let { it.rest.isEmpty() && it.strangers.isEmpty() && it.towns.isNotEmpty() }

    override fun says(answer: String, found: String, task: String): Boolean = true

    /** What may be asked about a place besides where it is. */
    private val peopled = beginnings("κατοικ|πληθυσμ|ποσοι (?:μενουν|ζουν)|population|people|inhabitants")
    private val high = beginnings("υψομετρο|ψηλ(?:α|ο|η|οσ)(?![\\p{L}])|elevation|altitude|how high|above (?:the )?sea")

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val named = named(input).places.firstOrNull()?.second ?: return aside(greek, "Which place? Ask me like this: where is Zermatt?", "Ποιο μέρος; Ρώτα με έτσι: πού είναι το Καρπενήσι;")
        val known = named as? Atlas.Place
        val found = places(known?.name(greek) ?: (named as Named.Stranger).words, greek)
        val site = when {
            // A town that the phone knows is the one that was meant, among all that are called like it.
            known != null -> found.map { it to Atlas.distance(known.latitude, known.longitude, it.latitude, it.longitude) }.filter { it.second < SAME }.minByOrNull { it.second }?.first ?: Site.of(known, greek)
            else -> found.firstOrNull() ?: throw ToolException(
                Deed.Outcome.NOTHING, "No place called \"${(named as Named.Stranger).words}\" was found. Give the name of a town, a village, an island or a mountain.",
            )
        }
        fun degrees(value: Double, plus: Pair<String, String>, minus: Pair<String, String>) =
            Facts.written(abs(value), greek, 2) + "° " + (if (value >= 0) plus else minus).let { if (greek) it.second else it.first }
        val kind = when (site.kind) {
            "PPLC" -> say(greek, "the capital of the country", "πρωτεύουσα της χώρας")
            "MT", "MTS", "PK", "PKS", "VLC" -> say(greek, "a mountain", "βουνό")
            "ISL", "ISLS", "ISLET" -> say(greek, "an island", "νησί")
            "LK", "LKS" -> say(greek, "a lake", "λίμνη")
            "STM" -> say(greek, "a river", "ποταμός")
            else -> null
        }
        val height = site.height?.let { say(greek, "${Facts.written(it.roundToInt().toLong(), false)} m above the sea", "υψόμετρο ${Facts.written(it.roundToInt().toLong(), true)} μ.") }
        val people = site.people?.let { say(greek, "${Facts.written(it, false)} people", "${Facts.written(it, true)} κάτοικοι") }
        // What was asked about the place is said first. Where the list of places does not have it, that is said as well,
        // and is not left to be noticed by whoever reads the rest.
        val ofPeople = peopled.containsMatchIn(flat(input))
        val ofHeight = high.containsMatchIn(flat(input))
        val first = listOfNotNull(kind, height.takeIf { ofHeight }, people.takeIf { ofPeople })
        val missing = listOfNotNull(
            say(greek, "I did not find how many people live there.", "Πόσους κατοίκους έχει, δεν το βρήκα.").takeIf { ofPeople && people == null },
            say(greek, "I did not find how high it lies.", "Τι υψόμετρο έχει, δεν το βρήκα.").takeIf { ofHeight && height == null },
        )
        val parts = listOfNotNull(
            say(greek, "Coordinates ", "Συντεταγμένες ") + degrees(site.latitude, "N" to "Β", "S" to "Ν") + ", " + degrees(site.longitude, "E" to "Α", "W" to "Δ"),
            height.takeIf { !ofHeight }, people.takeIf { !ofPeople },
        )
        val (town, away) = Atlas.nearest(site.latitude, site.longitude)
        val near = if (away < IN_TOWN || away > FAR) null else Atlas.wind(Atlas.bearing(town.latitude, town.longitude, site.latitude, site.longitude), greek).let { wind ->
            say(greek, "As the crow flies ${Told.far(away, false)} $wind of ${town.english}.", "Σε ευθεία γραμμή ${Told.far(away, true)} $wind από: ${town.greek}.")
        }
        val others = if (known != null) emptyList() else found.filter { it !== site }.map { it.title }.distinct().take(3)
        return listOfNotNull(
            Told.sentence(site.title + (if (first.isEmpty()) "" else ": " + first.joinToString(" · "))),
            missing.joinToString(" ").ifEmpty { null },
            Told.sentence(parts.joinToString(" · ")),
            near,
            others.takeIf { it.isNotEmpty() }?.let { say(greek, "Other places with this name: ", "Άλλα μέρη με αυτό το όνομα: ") + it.joinToString("; ") + "." },
        ).joinToString("\n")
    }

    private companion object {
        /** Kilometres within which a place that was looked up is the town that the phone knows by that name. */
        const val SAME = 40.0
        const val IN_TOWN = 4.0
        const val FAR = 400.0
    }
}

/**
 * How far it is from one place to another by road, and how long it takes, from the maps of OpenStreetMap as
 * the servers of its German association route over them: free, without an account. They get to know where
 * the two places lie, and nothing about who asks.
 */
class Route(web: Web) : Afar(web) {
    override val name = "route"
    override val title = "Route" to "Διαδρομή"
    override val about = "how far it is from one place to another by road and how long the drive takes, or the walk, or the ride by bike. Give both places."
    override val shown = listOf("How far is it from Athens to Patras by car?" to "Athens to Patras", "Πόση ώρα είναι η Θεσσαλονίκη από την Καβάλα;" to "Καβάλα, Θεσσαλονίκη")
    override val live = true
    override val most = 2

    override val hints = beginnings(
        "ποσο απεχει|ποσο απεχουν|απεχει|ποσο μακρια|ποσα χιλιομετρα|ποσα χλμ|ποση ωρα|ποσεσ ωρεσ|ποσο δρομο|ποση αποσταση|αποσταση|χιλιομετρικη|ποσο κανει|ποσο θελει|ποσο ειναι|" +
            "how far|how long|how many (?:km|kilometres|kilometers|miles)|distance|driving time|travel time",
    )
    /** What asks how far, and nothing else: with one place only, from where is asked back. */
    private val far = beginnings("απεχει|απεχουν|ποσο μακρια|ποσα χιλιομετρα|ποσα χλμ|ποση αποσταση|how far|how many (?:km|kilometres|kilometers|miles)|distance")
    /** What asks how long the way is: with one place that is one beyond doubt, and not how long the chicken takes. */
    private val lasting = beginnings(
        "ποση ωρα (?:θελω|θελει|θελουμε|ειναι|κανω|κανει|κανουμε|χρειαζ|παιρνει|θα (?:κανω|κανουμε|παρει|χρειαστ|θελω|θελει|μου παρει))|σε ποση ωρα (?:φτανω|φτανουμε|θα φτασ|ειμαι)|" +
            "how long (?:does it take|will it take|is it|is the|do i need|would it take)",
    )
    private val walking = beginnings("με τα ποδια|περπατ|πεζοσ|πεζη|ποδαρατ|on foot|walk|walking|hike|hiking")
    private val riding = beginnings("ποδηλατ|bike|bicycle|cycling|cycle")
    private val from = Regex("(?iu)(?<![\\p{L}])(?:απο|απ'|from)(?: (?:τον|την|τη|το|τα|τουσ|τισ|the))? $")

    /** What goes over the sea, through the air or on rails keeps a timetable, which no map of roads has. And no road leads to the moon. */
    private val other = beginnings(
        "πλοιο|καραβι|φερι|φερυ|αεροπλανο|πτηση|πετα|τρενο|κτελ|λεωφορει|μετρο|ferry|ship|boat|flight|fly|plane|train|bus(?![\\p{L}])|metro|subway|" +
            "ηλιο|γη(?![\\p{L}])|γησ(?![\\p{L}])|σεληνη|φεγγαρι|πλανητ|αστερι|αστρο|γαλαξια|αρη(?![\\p{L}])|sun(?![\\p{L}])|earth(?![\\p{L}])|moon|mars(?![\\p{L}])|planet|stars?(?![\\p{L}])|galax",
    )

    override val terms get() = listOf(
        walking, riding,
        beginnings(
            "δρομο|οδικ|αυτοκινητο|αμαξι|οδηγ|μηχανη|ταξιδι|διαδρομη|χιλιομετρ|χλμ|ωρα|ωρεσ|λεπτα|χρειαζ|χρειαστ|κανω|κανουμε|θελουμε|μεχρι|εωσ|ωσ|απο|προσ|μεταξυ|αναμεσα|μακρια|κανει|θελει|παρει|φτασ|παω|πασ|" +
                "road|car|drive|driving|drives?|ride|trip|journey|route|km|kilometres|kilometers|miles|hours?|minutes|between|from|take|takes|get|go|going|away|far|long|there",
        ),
    )

    /** Two places, and next to nothing else: how long the chicken takes is asked with the same words. One place will do where a distance is asked for. */
    override fun fits(task: String): Boolean = flat(task).let { flat ->
        hints.containsMatchIn(flat) && !general(flat) && !other.containsMatchIn(flat) && named(task).let { named ->
            when (named.places.size) {
                2 -> true
                1 -> far.containsMatchIn(flat) || lasting.containsMatchIn(flat) && (named.towns.isNotEmpty() || named.strangers.all { it.capital })
                else -> false
            }
        }
    } && near(task)

    /** With at least one town that the phone knows: two names that nobody here knows may be those of two people. */
    override suspend fun certain(task: String): Boolean = named(task).let { it.rest.isEmpty() && it.towns.isNotEmpty() && it.strangers.all { stranger -> stranger.capital } }

    override fun says(answer: String, found: String, task: String): Boolean = Facts.said(answer, found.lineSequence().firstOrNull().orEmpty().substringAfter(": ").substringBefore(" ("))

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val read = Flat(input)
        val flat = read.flat
        val named = named(input)
        var places = named.places
        val whence = aside(greek, "From where to where? Ask me like this: how far is Patras from Athens?", "Από πού μέχρι πού; Ρώτα με έτσι: πόσο απέχει η Πάτρα από την Αθήνα;")
        if (places.size == 1) {
            // With one place and one word that nobody here knows, that word may be the other place, written as people type: without a capital.
            val word = named.rest.singleOrNull()?.let { Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(it) + "(?![\\p{L}\\p{N}])").find(flat) } ?: return whence
            val written = read.cut(word.range)
            if (places(written, greek).isEmpty()) return whence
            places = (places + (word.range to Named.Stranger(written, word.range, capital = false, slot = false))).sortedBy { it.first.first }
        }
        if (places.size < 2) return whence
        // Whichever stands behind "from" is where the way begins.
        val ordered = if (from.containsMatchIn(flat.substring(0, places[1].first.first)) && !from.containsMatchIn(flat.substring(0, places[0].first.first))) places.reversed() else places
        val start = site(ordered[0].second, greek)
        // Of the places that are called like the other one, the one that is nearest to where the way begins.
        val end = (ordered[1].second as? Named.Stranger)?.let { stranger ->
            places(stranger.words, greek).minByOrNull { Atlas.distance(start.latitude, start.longitude, it.latitude, it.longitude) }
        } ?: site(ordered[1].second, greek)
        val straight = Atlas.distance(start.latitude, start.longitude, end.latitude, end.longitude)
        if (straight < 0.05) return aside(greek, "That is one and the same place.", "Αυτά είναι το ίδιο μέρος.")
        val (way, how) = when {
            walking.containsMatchIn(flat) -> "foot" to say(greek, "on foot", "με τα πόδια")
            riding.containsMatchIn(flat) -> "bike" to say(greek, "by bike", "με ποδήλατο")
            else -> "car" to say(greek, "by car", "με αυτοκίνητο")
        }
        val head = "${start.title} → ${end.title}"
        val crow = Told.sentence(say(greek, "${Told.far(straight, false)} as the crow flies", "Σε ευθεία γραμμή ${Told.far(straight, true)}"))
        val points = "${degrees(start.longitude)},${degrees(start.latitude)};${degrees(end.longitude)},${degrees(end.latitude)}?overview=false"
        val servers = listOfNotNull("https://routing.openstreetmap.de/routed-$way/route/v1/driving/$points", "https://router.project-osrm.org/route/v1/driving/$points".takeIf { way == "car" })
        var route: Any? = null
        for (server in servers) {
            route = try {
                Json.read(web.read(server, most = 60_000).text).takeIf { it.of("code").word() == "Ok" }
                    // An end that has no road near it is put on the nearest one, however far that is: on the shore of
                    // another continent, for a town beyond an ocean. That is no way between the two.
                    ?.takeIf { answer -> answer.of("waypoints").items().none { (it.of("distance").number() ?: 0.0) > OFF_ROAD } }
                    ?.of("routes")?.items()?.firstOrNull()
            } catch (e: ToolException) {
                if (e.outcome == Deed.Outcome.OFFLINE) throw e
                null
            }
            if (route != null) break
        }
        val metres = route.of("distance").number()
        val seconds = route.of("duration").number()
        if (metres == null || seconds == null) {
            return say(greek, "$head: I found no way over roads between them. ", "$head: δεν βρήκα δρόμο ανάμεσά τους. ") + crow
        }
        val kilometres = metres / 1000
        val minutes = (seconds / 60).let { if (it >= 90) (it / 5).roundToInt() * 5 else it.roundToInt().coerceAtLeast(1) }
        val miles = if (greek) "" else " (${Facts.written((kilometres * 0.621371).let { if (it < 20) (it * 10).roundToInt() / 10.0 else it.roundToInt().toDouble() }, false, 1)} miles)"
        val smooth = if (way == "car") say(greek, " without traffic or stops", " χωρίς κίνηση και στάσεις") else ""
        return "$head $how: ${Told.far(kilometres, greek)}$miles, " + say(greek, "about ${Spans.told(minutes, false)}", "περίπου ${Spans.told(minutes, true)}") + "$smooth.\n" +
            crow + "\n" + say(greek, "Counted over the roads of OpenStreetMap. A stretch by ferry is counted as the map has it.", "Υπολογισμένο στους δρόμους του χάρτη OpenStreetMap. Όπου η διαδρομή έχει πλοίο, μετρά όπως το γράφει ο χάρτης.")
    }

    private companion object {
        /** Metres from a place to the nearest road, beyond which the place is not on that road. */
        const val OFF_ROAD = 20_000.0
    }
}

/**
 * What there is around where the phone is: the nearest pharmacy, cash machine, petrol station. It is the one
 * tool that sends where its owner is to the internet, to the map of OpenStreetMap, rounded to a hundred metres
 * or so. So it has a switch of its own, which says that, and works for nobody but the owner of the phone.
 */
class Around(private val web: Web, private val whereabouts: Whereabouts, private val open: () -> Boolean = { true }) : Sense() {
    override val name = "around"
    override val title = "Near me" to "Κοντά μου"
    override val about = "what there is near where this phone is right now: the nearest pharmacy, cash machine, petrol station, supermarket, café. Give what to look for."
    override val shown = listOf("Where is the nearest pharmacy?" to "pharmacy", "Βρες μου ένα βενζινάδικο εδώ κοντά" to "βενζινάδικο")
    override val personal = true
    override val online = true
    override val live = true

    override fun ready(): Boolean = open()

    /** A kind of place, as the map marks it, with what it is called and how it is found in a task that is read flat. */
    private class Sort(val key: String, val value: String, val english: Pair<String, String>, val greek: Pair<String, String>, val names: String) {
        val known = beginnings(names)
    }

    private val sorts = listOf(
        Sort("amenity", "pharmacy", "pharmacy" to "pharmacies", "φαρμακείο" to "φαρμακεία", "φαρμακει|pharmac|chemist|drugstore"),
        Sort("amenity", "hospital", "hospital" to "hospitals", "νοσοκομείο" to "νοσοκομεία", "νοσοκομει|hospital|εφημερι|κεντρο υγειασ|emergency room"),
        Sort("amenity", "atm", "cash machine" to "cash machines", "ΑΤΜ" to "ΑΤΜ", "atm(?![\\p{L}])|ατμ(?![\\p{L}])|cash ?machine|cashpoint|μηχανημα αναληψ"),
        Sort("amenity", "bank", "bank" to "banks", "τράπεζα" to "τράπεζες", "τραπεζ|bank(?![\\p{L}])|banks(?![\\p{L}])"),
        Sort("amenity", "fuel", "petrol station" to "petrol stations", "βενζινάδικο" to "βενζινάδικα", "βενζιναδικ|βενζινη|πρατηρι|καυσιμ|petrol|gas station|fuel|filling station"),
        Sort("amenity", "charging_station", "charging station" to "charging stations", "φορτιστής αυτοκινήτων" to "φορτιστές αυτοκινήτων", "φορτιστ\\p{L}* (?:αυτοκινητ|οχηματ)|σταθμο\\p{L}* φορτισησ|charging station|ev charger|car charger"),
        Sort("shop", "supermarket", "supermarket" to "supermarkets", "σούπερ μάρκετ" to "σούπερ μάρκετ", "σουπερ ?μαρκετ|σουπερμαρκετ|supermarket|grocery|groceries"),
        Sort("shop", "convenience", "small shop" to "small shops", "μίνι μάρκετ" to "μίνι μάρκετ", "μινι ?μαρκετ|ψιλικατζιδικ|ψιλικα|παντοπωλει|convenience|corner shop|mini ?market"),
        Sort("shop", "kiosk", "kiosk" to "kiosks", "περίπτερο" to "περίπτερα", "περιπτερ|kiosk"),
        Sort("shop", "bakery", "bakery" to "bakeries", "φούρνος" to "φούρνοι", "φουρνο|αρτοποιει|αρτοπωλει|baker"),
        Sort("amenity", "cafe", "café" to "cafés", "καφέ" to "καφέ", "καφε(?![\\p{L}])|καφετερι|καφενει|cafes?(?![\\p{L}])|coffee"),
        Sort("amenity", "restaurant", "restaurant" to "restaurants", "εστιατόριο" to "εστιατόρια", "εστιατορι|ταβερν|μεζεδοπωλει|να φαω|φαγητο|restaurant|tavern|place to eat|somewhere to eat|food"),
        Sort("amenity", "fast_food", "fast food place" to "fast food places", "φαστ φουντ" to "φαστ φουντ", "σουβλατζιδικ|σουβλακ|φαστ ?φουντ|πιτσαρια|fast ?food|takeaway|take-away|burger|pizza"),
        Sort("amenity", "bar", "bar" to "bars", "μπαρ" to "μπαρ", "μπαρ(?![\\p{L}])|bars?(?![\\p{L}])|pubs?(?![\\p{L}])|ποτο(?![\\p{L}])"),
        Sort("amenity", "parking", "car park" to "car parks", "πάρκινγκ" to "πάρκινγκ", "παρκινγκ|παρκιν|χωρο\\p{L}* σταθμευσησ|να παρκαρω|parking|car park"),
        Sort("highway", "bus_stop", "bus stop" to "bus stops", "στάση λεωφορείου" to "στάσεις λεωφορείου", "σταση\\p{L}* (?:λεωφορει|του λεωφορει)|σταση(?![\\p{L}])|στασεισ|bus stop"),
        Sort("railway", "station", "station" to "stations", "σταθμός" to "σταθμοί", "σταθμο\\p{L}* (?:του )?(?:μετρο|τρενου|ηλεκτρικου|προαστιακου)|μετρο(?![\\p{L}])|train station|railway station|metro|subway|underground"),
        Sort("amenity", "taxi", "taxi rank" to "taxi ranks", "πιάτσα ταξί" to "πιάτσες ταξί", "ταξι(?![\\p{L}])|taxi"),
        Sort("amenity", "police", "police station" to "police stations", "αστυνομικό τμήμα" to "αστυνομικά τμήματα", "αστυνομ|police"),
        Sort("amenity", "post_office", "post office" to "post offices", "ταχυδρομείο" to "ταχυδρομεία", "ταχυδρομει|ελτα(?![\\p{L}])|post office"),
        Sort("amenity", "toilets", "public toilet" to "public toilets", "δημόσια τουαλέτα" to "δημόσιες τουαλέτες", "τουαλετ|wc(?![\\p{L}])|toilets?|restroom|bathroom"),
        Sort("amenity", "drinking_water", "drinking fountain" to "drinking fountains", "βρύση με πόσιμο νερό" to "βρύσες με πόσιμο νερό", "βρυση|ποσιμο νερο|drinking water|water fountain|drinking fountain"),
        Sort("tourism", "hotel", "hotel" to "hotels", "ξενοδοχείο" to "ξενοδοχεία", "ξενοδοχει|hotel"),
        Sort("amenity", "veterinary", "vet" to "vets", "κτηνίατρος" to "κτηνίατροι", "κτηνιατρ|vet(?![\\p{L}])|vets(?![\\p{L}])|veterinar"),
        Sort("amenity", "dentist", "dentist" to "dentists", "οδοντίατρος" to "οδοντίατροι", "οδοντιατρ|dentist"),
        Sort("amenity", "doctors", "doctor's practice" to "doctor's practices", "ιατρείο" to "ιατρεία", "ιατρει|γιατρο|doctor"),
        Sort("leisure", "playground", "playground" to "playgrounds", "παιδική χαρά" to "παιδικές χαρές", "παιδικ\\p{L}+ χαρ|playground"),
        Sort("leisure", "park", "park" to "parks", "πάρκο" to "πάρκα", "παρκο(?![\\p{L}])|παρκα(?![\\p{L}])|parks?(?![\\p{L}])"),
        Sort("natural", "beach", "beach" to "beaches", "παραλία" to "παραλίες", "παραλι|beach"),
        Sort("tourism", "museum", "museum" to "museums", "μουσείο" to "μουσεία", "μουσει|museum"),
        Sort("amenity", "cinema", "cinema" to "cinemas", "σινεμά" to "σινεμά", "σινεμα|κινηματογραφ|cinema|movie theat"),
        Sort("shop", "butcher", "butcher" to "butchers", "κρεοπωλείο" to "κρεοπωλεία", "κρεοπωλει|χασαπ|butcher"),
        Sort("shop", "greengrocer", "greengrocer" to "greengrocers", "μανάβικο" to "μανάβικα", "μαναβ|οπωροπωλει|greengrocer"),
        Sort("shop", "hairdresser", "hairdresser" to "hairdressers", "κομμωτήριο" to "κομμωτήρια", "κομμωτηρι|κουρει|hairdresser|barber"),
        Sort("shop", "car_repair", "car repair shop" to "car repair shops", "συνεργείο αυτοκινήτων" to "συνεργεία αυτοκινήτων", "συνεργει|βουλκανιζατερ|car repair|garage|mechanic"),
        Sort("shop", "laundry", "laundry" to "laundries", "πλυντήριο ρούχων" to "πλυντήρια ρούχων", "πλυντηρι\\p{L}* ρουχων|καθαριστηρι|laundry|laundromat|dry clean"),
    )

    /** Asked what there is around, without a word for what: the things that people look for most. */
    private val usual = listOf("pharmacy", "supermarket", "bakery", "cafe", "restaurant", "atm", "fuel")

    private val nearby = beginnings(
        "κοντα μου|κοντα μασ|εδω κοντα|εδω γυρω|εδω τριγυρω|γυρω μου|γυρω μασ|στη γειτονια|στην περιοχη|τριγυρω|κοντινοτερ|πιο κοντιν|πλησιεστερ|κοντα(?![\\p{L}])(?! σ)|" +
            "near me|near us|nearby|nearest|closest|around here|around me|close to me|close by|close to here|near here|in the area|in this area|" +
            // "Here where I am" is near as well.
            "εδω που ειμαι|εδω που βρισκομαι|εδω που ειμαστε|εκει που ειμαι|εκει που βρισκομαι|where i am|where we are",
    )
    override val hints get() = nearby
    private val whatever = beginnings("τι εχει|τι υπαρχει|τι βρισκεται|τι μαγαζια|what is there|what's there|what is around|what's around|what is near|what's near|anything")
    private val within = Regex("(?iu)(?<![\\p{L}\\p{N}])(?:σε|μεσα σε|within|in)(?: ακτινα)? ([0-9]+(?:[.,][0-9]+)?) ?(χιλιομετρ\\p{L}*|χλμ|km|kilomet\\p{L}*|μετρα|μετρων|μ\\.|m(?![\\p{L}])|met\\p{L}*)")

    override val terms get() = listOf(
        beginnings(sorts.joinToString("|") { it.names }), whatever, within,
        beginnings(
            "βρεσ|βρω|βρισκεται|υπαρχει|εχει|ανοιχτ|διανυκτερευ|ποσο μακρια|αποσταση|μετρα|λεπτα|ποδια|μαγαζι|καταστημα|" +
                "find|look|is there|are there|open|how far|distance|metres|meters|minutes|walk|shop|shops|store|place|places|one",
        ),
    )

    private fun sorts(flat: String): List<Sort> = sorts.filter { it.known.containsMatchIn(flat) }

    /** Something near, and what: a pharmacy, or whatever there is. */
    override fun fits(task: String): Boolean = flat(task).let { nearby.containsMatchIn(it) && (sorts(it).isNotEmpty() || whatever.containsMatchIn(it)) && !wondering(it) } && loose(task)

    override fun says(answer: String, found: String, task: String): Boolean = true

    /** Something on the map: what it is, what it is called, and how far from here in metres, which way. */
    private class Shop(val sort: Sort, val name: String, val street: String, val always: Boolean, val away: Double, val bearing: Double)

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val flat = flat(input)
        if (!web.open()) throw ToolException(Deed.Outcome.OFFLINE, Web.NO_WAY)
        val wanted = sorts(flat).ifEmpty { sorts.filter { it.value in usual } }
        val one = wanted.size == 1
        val here = whereabouts.spot() ?: return aside(
            greek,
            "The phone does not know where it is right now. Switch its location on, or go where it sees the sky.",
            "Το κινητό δεν ξέρει πού βρίσκεται αυτή τη στιγμή. Άνοιξε την τοποθεσία του ή βγες κάπου που να βλέπει ουρανό.",
        )
        // What is sent is where the phone is to a hundred metres or so. How far everything is, is counted here, from where it really is.
        val latitude = (here.latitude * 1000).roundToInt() / 1000.0
        val longitude = (here.longitude * 1000).roundToInt() / 1000.0
        val asked = within.find(flat)?.let { match ->
            (match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let null) * (if (match.groupValues[2].let { it.startsWith("χ") || it.startsWith("k") }) 1000 else 1)
        }?.coerceIn(100.0, 20_000.0)
        var spots = emptyList<Shop>()
        var radius = 0.0
        for (metres in asked?.let { listOf(it) } ?: if (one) listOf(1_500.0, 8_000.0) else listOf(800.0)) {
            radius = metres
            spots = looked(wanted, latitude, longitude, metres, here)
            if (spots.isNotEmpty()) break
        }
        val range = say(greek, "within ${Told.far(radius / 1000, false)} of where you are", "σε ακτίνα ${Told.far(radius / 1000, true)} από εκεί που είσαι")
        if (spots.isEmpty()) {
            val what = if (one) wanted[0].let { if (greek) it.greek.second else it.english.second } else say(greek, "of what people usually look for", "κάτι από όσα ψάχνει κανείς συνήθως")
            return aside(greek, "The map shows " + (if (one) "no $what" else "nothing $what") + " $range.", "Ο χάρτης δεν δείχνει $what $range.") + " " + SOURCE.let { if (greek) it.second else it.first }
        }
        fun line(spot: Shop): String {
            val name = spot.name.ifEmpty { say(greek, "without a name on the map", "χωρίς όνομα στον χάρτη") }
            return "$name: ${Told.far(spot.away / 1000, greek)} ${Atlas.wind(spot.bearing, greek)}" + (if (spot.street.isNotEmpty()) ", ${spot.street}" else "") +
                (if (spot.always) say(greek, ", open around the clock", ", ανοιχτά όλο το 24ωρο") else "")
        }
        val lines = if (one) {
            val sort = wanted[0]
            listOf((if (greek) sort.greek.second else sort.english.second).replaceFirstChar { it.uppercase() } + " $range, " + say(greek, "the nearest first:", "από το πιο κοντινό:")) + spots.take(MOST).map { "- " + line(it) }
        } else {
            listOf(say(greek, "What there is $range, the nearest of each kind:", "Τι υπάρχει $range, το πιο κοντινό από κάθε είδος:")) +
                wanted.mapNotNull { sort -> spots.firstOrNull { it.sort === sort }?.let { "- ${(if (greek) sort.greek.first else sort.english.first).replaceFirstChar { c -> c.uppercase() }}: ${line(it)}" } }
        }
        return (lines + (if (greek) SOURCE.second else SOURCE.first)).joinToString("\n")
    }

    /** What the map has of [wanted] around a point, the nearest first. */
    private suspend fun looked(wanted: List<Sort>, latitude: Double, longitude: Double, metres: Double, here: Spot): List<Shop> {
        val around = "(around:${metres.roundToInt()},$latitude,$longitude)"
        val query = "[out:json][timeout:10];(" + wanted.groupBy { it.key }.entries.joinToString("") { (key, sorts) -> "nwr[$key~\"^(${sorts.joinToString("|") { it.value }})$\"]$around;" } + ");out center tags $ASKED;"
        var failed: ToolException? = null
        for (server in SERVERS) {
            val found = try {
                Json.read(web.read("$server?data=${Web.asked(query)}", most = 400_000).text)
            } catch (e: ToolException) {
                if (e.outcome == Deed.Outcome.OFFLINE) throw e
                failed = e
                continue
            }
            return found.of("elements").items().mapNotNull { element ->
                val tags = element.of("tags")
                val sort = wanted.firstOrNull { tags.of(it.key).word() == it.value } ?: return@mapNotNull null
                val north = element.of("lat").number() ?: element.of("center").of("lat").number() ?: return@mapNotNull null
                val east = element.of("lon").number() ?: element.of("center").of("lon").number() ?: return@mapNotNull null
                Shop(
                    sort = sort,
                    name = tags.of("name").word() ?: tags.of("brand").word() ?: tags.of("operator").word() ?: "",
                    street = listOfNotNull(tags.of("addr:street").word(), tags.of("addr:housenumber").word()).joinToString(" "),
                    always = tags.of("opening_hours").word() == "24/7",
                    away = Atlas.distance(here.latitude, here.longitude, north, east) * 1000,
                    bearing = Atlas.bearing(here.latitude, here.longitude, north, east),
                )
                // The map was asked around a point that is only near the phone. What it has beyond the range from the phone itself is left out.
            }.filter { it.away <= metres + ROUNDED }.sortedBy { it.away }
        }
        throw failed ?: ToolException(Deed.Outcome.FAILED, "The map could not be asked.")
    }

    private companion object {
        const val MOST = 5

        /** How many places the map is asked for at most. */
        const val ASKED = 60

        /** Metres by which the point that the map is asked about may lie from where the phone is. */
        const val ROUNDED = 80
        val SERVERS = listOf("https://overpass-api.de/api/interpreter", "https://overpass.kumi.systems/api/interpreter")
        val SOURCE = "From the map of OpenStreetMap, which volunteers draw: it may miss a shop, and knows no opening hours for sure." to
            "Από τον χάρτη OpenStreetMap, που τον φτιάχνουν εθελοντές: μπορεί να του λείπει κάποιο μαγαζί, και τα ωράρια δεν τα ξέρει με σιγουριά."
    }
}
