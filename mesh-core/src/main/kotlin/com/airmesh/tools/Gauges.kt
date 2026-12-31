package com.airmesh.tools

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Where the phone is. Nothing of it goes anywhere: the nearest town is looked up in a list that the app carries. */
class Location(
    private val whereabouts: Whereabouts,
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense() {
    override val name = "location"
    override val title = "Location" to "Τοποθεσία"
    override val about = "where this phone is right now: its coordinates, its altitude and the nearest town. Give the word location."
    override val shown = listOf("Where am I right now?" to "location", "Ποιες είναι οι συντεταγμένες μου;" to "τοποθεσία")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings(
        "που ειμαι|που βρισκομαι|που ειμαστε|που βρισκομαστε|τοποθεσια μου|η θεση μου|τη θεση μου|συντεταγμεν|γεωγραφικ|στιγμα|υψομετρο|σε τι υψοσ|" +
            "σε ποια (?:πολη|περιοχη|χωρα|γειτονια|οδο|συνοικια|μερια) (?:ειμαι|ειμαστε|βρισκομαι|βρισκομαστε)|" +
            "σε ποιο (?:μεροσ|σημειο|νησι|χωριο|υψομετρο|υψοσ) (?:ειμαι|ειμαστε|βρισκομαι|βρισκομαστε)|" +
            "ποια πολη ειναι (?:πιο )?κοντα|κοντινοτερη πολη|πιο κοντινη (?:μου )?πολη|" +
            "where am i|where are we|my location|my position|coordinates|gps|altitude|elevation|latitude|longitude|" +
            "(?:what|which) (?:city|town|area|country|village|island|street|place) (?:am i|are we)|(?:nearest|closest) (?:city|town)",
    )
    override val terms = listOf(
        beginnings("τοποθεσια|θεση|βρισκ|ειμαστε|διευθυνση|οδο|πολη|περιοχη|χωρα|μεροσ|σημειο|χαρτη|ψηλα|μετρα|κοντα|κοντιν|near|nearest|close|closest|location|position|address|street|city|town|area|country|place|map|exact|current|high|meters|metres"),
    )

    /** "Here where I am" says where something else is asked about, and does not ask where that is. */
    private val pointing = beginnings(
        "εδω που ειμαι|εδω που βρισκομαι|εδω που ειμαστε|εδω που βρισκομαστε|εκει που ειμαι|εκει που βρισκομαι|εκει που ειμαστε|εκει που βρισκομαστε|" +
            "οπου ειμαι|οπου βρισκομαι|οπου κι αν ειμαι|οπου και αν ειμαι|εκει οπου ειμαι",
    )

    private fun asks(flat: String): Boolean = hints.containsMatchIn(pointing.replace(flat, " "))

    override fun hinted(flat: String): Boolean = asks(flat)

    override fun fits(task: String): Boolean = flat(task).let { asks(it) && !general(it) && (mine(it) || loose(task)) }

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val spot = whereabouts.spot() ?: return aside(
            greek,
            "The phone does not know where it is right now. Switch its location on, or go where it sees the sky.",
            "Το κινητό δεν ξέρει πού βρίσκεται αυτή τη στιγμή. Άνοιξε την τοποθεσία του ή βγες κάπου που να βλέπει ουρανό.",
        )
        fun degrees(value: Double, plus: Pair<String, String>, minus: Pair<String, String>) =
            Facts.written(abs(value), greek, 4) + "° " + (if (value >= 0) plus else minus).let { if (greek) it.second else it.first }
        val where = degrees(spot.latitude, "N" to "Β", "S" to "Ν") + ", " + degrees(spot.longitude, "E" to "Α", "W" to "Δ")
        val within = spot.within?.let { say(greek, ", to within ${it.roundToInt()} metres", ", με ακρίβεια ${it.roundToInt()} μέτρων") }.orEmpty()
        val height = spot.height?.let {
            if (spot.sea) say(greek, "The altitude is about ${it.roundToInt()} metres, as the satellites have it.", "Το υψόμετρο είναι περίπου ${it.roundToInt()} μέτρα, όπως το δίνουν οι δορυφόροι.")
            else say(
                greek,
                "The altitude is about ${it.roundToInt()} metres as the satellites count it, which can be some tens of metres off what a map says.",
                "Το υψόμετρο είναι περίπου ${it.roundToInt()} μέτρα όπως το μετρούν οι δορυφόροι, που μπορεί να διαφέρει μερικές δεκάδες μέτρα από αυτό του χάρτη.",
            )
        }
        val (town, away) = Atlas.nearest(spot.latitude, spot.longitude)
        val near = when {
            away > FAR -> null
            away < IN_TOWN -> say(greek, "The town: ${town.english}.", "Η πόλη: ${town.greek}.")
            else -> {
                // Which way the town is from here, as people point at it.
                val wind = Atlas.wind(Atlas.bearing(spot.latitude, spot.longitude, town.latitude, town.longitude), greek)
                val far = Facts.written(away, greek, if (away < 20) 1 else 0)
                say(greek, "The nearest town that I know: ${town.english}, $far km to the $wind.", "Η πιο κοντινή πόλη που ξέρω: ${town.greek}, $far χλμ $wind από εδώ.")
            }
        }
        val age = Duration.between(spot.at, clock()).seconds
        val old = if (age < FRESH) "" else " " + spot.at.atZone(zone()).let {
            say(greek, "The phone last saw where it is at ${Days.hour(it.toLocalTime())}.", "Το κινητό είδε τελευταία φορά πού είναι στις ${Days.hour(it.toLocalTime())}.")
        }
        val place = say(greek, "You are at $where$within.", "Βρίσκεσαι στις $where$within.")
        // What was asked for is said first.
        val high = high.containsMatchIn(flat(input))
        return (if (high) listOfNotNull(height, place, near) else listOfNotNull(place, height, near)).joinToString(" ") + old
    }

    private val high = beginnings("υψομετρο|υψοσ|ποσο ψηλα|altitude|elevation|how high")

    private companion object {
        const val IN_TOWN = 4.0
        const val FAR = 150.0
        const val FRESH = 180L
    }
}

/** How far the owner has walked today, as the phone counted it. */
class Steps(
    private val pedometer: Pedometer,
    private val open: () -> Boolean = { true },
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense() {
    override val name = "steps"
    override val title = "Steps" to "Βήματα"
    override val about = "how many steps the owner of this phone has walked today. Give the word steps."
    override val shown = listOf("How many steps have I done today?" to "steps", "Πόσα βήματα έκανα σήμερα;" to "βήματα")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings("βηματα|βηματων|ποσο περπατησα|περπατησα|περπατημα|steps|step count|how far have i walked|how much have i walked|pedometer")

    /** The steps of the owner, and not how many a marathon has. */
    override fun fits(task: String): Boolean = flat(task).let { hints.containsMatchIn(it) && owned(it) && !general(it) }
    override val terms = listOf(
        beginnings("εκανα|κανει|κανω|περπατ|μετρησ|βηματομετρ|συνολ|μεχρι τωρα|χιλιομετρ|αποσταση|did|done|take|took|made|make|got|get|walk|count|total|so far|kilomet|distance|far"),
        Days.vocabulary,
    )

    override fun says(answer: String, found: String, task: String): Boolean = Facts.said(answer, Facts.figures(found.substringAfter(": ")).firstOrNull().orEmpty())

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val walk = pedometer.today() ?: return aside(greek, "This phone does not count steps.", "Αυτό το κινητό δεν μετρά βήματα.")
        val steps = Facts.written(walk.steps, greek)
        val far = Facts.written(walk.steps * STRIDE / 1000, greek, 1)
        if (walk.wholeDay) return say(greek, "Today so far: $steps steps, about $far km.", "Σήμερα ως τώρα: $steps βήματα, περίπου $far χλμ.")
        val since = Days.hour(walk.since.atZone(zone()).toLocalTime())
        return say(
            greek,
            "Since $since, when I began to count: $steps steps, about $far km. What was walked before that today, the phone did not keep.",
            "Από τις $since, που άρχισα να μετράω: $steps βήματα, περίπου $far χλμ. Όσα έγιναν νωρίτερα σήμερα δεν τα κράτησε το κινητό.",
        )
    }

    private companion object {
        /** Metres to a step of a grown person, more or less. */
        const val STRIDE = 0.75
    }
}

/** Which way the phone points. */
class Compass(private val sensors: Sensors, private val open: () -> Boolean = { true }) : Sense() {
    override val name = "compass"
    override val title = "Compass" to "Πυξίδα"
    override val about = "which way this phone points: north, east, south or west. Give the word compass."
    override val shown = listOf("Which way is north?" to "compass", "Προς τα πού δείχνει το κινητό;" to "πυξίδα")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings(
        "πυξιδα|ο βορρασ|τον βορρα|το βορρα|ο νοτοσ|τον νοτο|το νοτο|η ανατολη απο εδω|προσ τα που|ποια κατευθυνση|" +
            "compass|which way|way is north|where is north|where is south|heading|am i facing|bearing",
    )
    override val terms = listOf(
        beginnings("κοιτ|βλεπω|δειχν|στραμμεν|κινητο|μοιρεσ|βορρ|βορει|νοτ|ανατολ|δυση|δυτικ|κατευθυν|πεφτει|facing|looking|pointing|pointed|phone|degrees|north|south|east|west|direction"),
    )

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val heading = sensors.feel().heading ?: return aside(greek, "This phone has no compass.", "Αυτό το κινητό δεν έχει πυξίδα.")
        val degrees = ((heading % 360 + 360) % 360).roundToInt() % 360
        val north = when {
            degrees == 0 -> say(greek, "That is north.", "Εκεί είναι ο βορράς.")
            degrees <= 180 -> say(greek, "North is $degrees° to the left of that.", "Ο βορράς είναι $degrees° αριστερά από εκεί.")
            else -> say(greek, "North is ${360 - degrees}° to the right of that.", "Ο βορράς είναι ${360 - degrees}° δεξιά από εκεί.")
        }
        return say(
            greek,
            "The top of the phone points ${Atlas.wind(heading, false)}, at $degrees°. $north Hold it flat, and away from metal.",
            "Το πάνω μέρος του κινητού δείχνει ${Atlas.wind(heading, true)}, στις $degrees°. $north Κράτα το οριζόντια και μακριά από μέταλλα.",
        )
    }
}

/** What the phone feels of the room it is in. */
class Surroundings(private val sensors: Sensors, private val open: () -> Boolean = { true }) : Sense() {
    override val name = "sensors"
    override val title = "Surroundings" to "Περιβάλλον"
    override val about = "what the sensors of this phone measure around it: light, air pressure, and temperature and humidity if it has them. Give the word sensors."
    override val shown = listOf("How bright is it in here?" to "light", "Τι πίεση δείχνει το βαρόμετρο του κινητού;" to "πίεση")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings(
        "φωτεινοτητα|ποσο φωσ|ποσο φωτειν|lux|βαρομετρ|ατμοσφαιρικη πιεση|πιεση του αερα|υγρασια του χωρου|υγρασια στο δωματιο|" +
            "θερμοκρασια δωματιου|θερμοκρασια του δωματιου|θερμοκρασια του χωρου|θερμοκρασια στο δωματιο|" +
            "how bright|light level|brightness|barometer|air pressure|room temperature|humidity in",
    )

    /** The sensors of this phone, and not what sensors a car has. */
    private val named = beginnings("αισθητηρ|sensor")

    override fun fits(task: String): Boolean = flat(task).let { !general(it) && (hints.containsMatchIn(it) && (mine(it) || loose(task)) || named.containsMatchIn(it) && owned(it)) }
    override val terms get() = listOf(
        named,
        beginnings("δωματιο|χωρο|γυρω|μεσα|κινητο|τιμη|μετρα|μετρησ|δειχν|φωσ|φωτειν|σκοτειν|πιεση|υγρασια|θερμοκρασια|room|around|inside|indoors|phone|reading|measure|show|value|light|dark|pressure|humidity|temperature|feel"),
    )

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val feel = sensors.feel()
        val has = listOfNotNull(
            feel.lux?.let { lux ->
                val word = when {
                    lux < 10 -> say(greek, "dark", "σκοτάδι")
                    lux < 100 -> say(greek, "dim", "χαμηλός φωτισμός")
                    lux < 1_000 -> say(greek, "the light of a room", "φωτισμός δωματίου")
                    lux < 20_000 -> say(greek, "daylight in the shade", "φως ημέρας στη σκιά")
                    else -> say(greek, "sunshine", "ήλιος")
                }
                say(greek, "Light: ${Facts.written(lux, false, 0)} lux, $word.", "Φως: ${Facts.written(lux, true, 0)} lux, $word.")
            },
            feel.hectopascal?.let { say(greek, "Air pressure: ${Facts.written(it, false, 1)} hPa.", "Πίεση αέρα: ${Facts.written(it, true, 1)} hPa.") },
            feel.degrees?.let { say(greek, "Temperature: ${Facts.written(it, false, 1)} °C.", "Θερμοκρασία: ${Facts.written(it, true, 1)} °C.") },
            feel.humidity?.let { say(greek, "Humidity: ${it.roundToInt()}%.", "Υγρασία: ${it.roundToInt()}%.") },
            feel.covered?.takeIf { it }?.let { say(greek, "Something is right in front of the screen.", "Κάτι είναι ακριβώς μπροστά στην οθόνη.") },
        )
        val lacks = listOfNotNull(
            say(greek, "light", "φως").takeIf { feel.lux == null },
            say(greek, "air pressure", "πίεση αέρα").takeIf { feel.hectopascal == null },
            say(greek, "temperature", "θερμοκρασία").takeIf { feel.degrees == null },
            say(greek, "humidity", "υγρασία").takeIf { feel.humidity == null },
        )
        val missing = if (lacks.isEmpty()) "" else say(greek, "This phone has no sensor for: ", "Το κινητό δεν έχει αισθητήρα για: ") + lacks.joinToString(", ") + "."
        return (has + listOf(missing)).filter { it.isNotEmpty() }.joinToString(" ")
    }
}

/** The phone as a machine: what it is, and how much room it has left. */
class Gadget(private val device: Device, private val open: () -> Boolean = { true }, private val clock: () -> Instant = Instant::now) : Sense() {
    override val name = "device"
    override val title = "Device" to "Συσκευή"
    override val about = "facts about this phone: its free storage, its memory, its model and its version of Android. Give the word device."
    override val shown = listOf("How much free space does my phone have?" to "storage", "Τι μοντέλο είναι το κινητό μου;" to "μοντέλο")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings(
        "αποθηκευτικ|ελευθερο χωρο|ελευθεροσ χωροσ|χωρο στο κινητο|χωροσ στο κινητο|μνημη του κινητου|ram(?![\\p{L}])|" +
            "εκδοση android|τι android|ποιο android|storage|free space|disk space|how much space|how much memory|version of android|android version|uptime",
    )

    /** This phone, and not which phone to buy. */
    private val machine = beginnings(
        "τι κινητο|ποιο κινητο|τι τηλεφωνο|τι μοντελο|ποιο μοντελο|τι συσκευη|ποια συσκευη|ποσο χωρο|ποσοσ χωροσ|ποση μνημη|ποσα gb|ποσα γιγα|" +
            "what phone|which phone|what model|which model|what device|which device|how much space|how much memory|how much storage|how many gb|how many gigabytes",
    )

    /** Room and memory are words for much else. They are those of the phone where its owner asks about nothing besides. */
    private val room = beginnings("χωρο(?![\\p{L}])|χωροσ(?![\\p{L}])|μνημη(?![\\p{L}])")

    override fun fits(task: String): Boolean = flat(task).let {
        !general(it) && (
            hints.containsMatchIn(it) && (mine(it) || loose(task)) || machine.containsMatchIn(it) && owned(it) && !buying.containsMatchIn(it) ||
                room.containsMatchIn(it) && mine(it) && !buying.containsMatchIn(it) && left(task).isEmpty()
            )
    }
    override fun hinted(flat: String): Boolean = hints.containsMatchIn(flat) || machine.containsMatchIn(flat) || room.containsMatchIn(flat)
    override val terms get() = listOf(
        machine,
        beginnings(
            "κινητο|τηλεφωνο|συσκευη|μοντελο|μαρκα|μνημη|χωρο|χωροσ|gb|γιγα|ελευθερ|διαθεσιμ|συνολικ|γεματ|εκδοση|android|τρεχει|ανοιχτο|επανεκκινησ|αναμμεν|" +
                "phone|device|model|make|memory|space|free|available|total|full|used|version|running|restart|reboot|since|turned",
        ),
    )

    private val buying = beginnings("αγορασ|παρω|προτειν|καλυτερ|buy|recommend|better|best")

    override fun says(answer: String, found: String, task: String): Boolean = true

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val machine = device.machine()
        fun size(bytes: Long): String = (bytes / 1e9).let { Facts.written(it, greek, if (it < 10) 1 else 0) } + " GB"
        val on = Duration.between(machine.since, clock()).toMinutes().coerceAtLeast(0)
        val days = on / 1440
        val running = if (days > 0) say(greek, "$days ${if (days == 1L) "day" else "days"} and ${on % 1440 / 60} h", "$days ${if (days == 1L) "μέρα" else "μέρες"} και ${on % 1440 / 60} ώρες") else Spans.told(on.toInt(), greek)
        val name = listOf(machine.maker.trim().replaceFirstChar { it.uppercase() }, machine.model.trim()).let { (maker, model) -> if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model" }
        return say(
            greek,
            "$name, Android ${machine.android}. Storage: ${size(machine.diskFree)} free of ${size(machine.diskTotal)}. Memory: ${size(machine.memoryFree)} free of ${size(machine.memoryTotal)}. Switched on for $running.",
            "$name, Android ${machine.android}. Αποθηκευτικός χώρος: ${size(machine.diskFree)} ελεύθερα από ${size(machine.diskTotal)}. Μνήμη: ${size(machine.memoryFree)} ελεύθερα από ${size(machine.memoryTotal)}. Ανοιχτό εδώ και $running.",
        )
    }
}

/** What the phone is connected to. */
class Connections(private val radios: Radios, private val open: () -> Boolean = { true }) : Sense() {
    override val name = "network"
    override val title = "Connections" to "Συνδέσεις"
    override val about = "how this phone is connected: Wi-Fi, mobile data, Bluetooth and flight mode. Give the word connections."
    override val shown = listOf("Am I connected to Wi-Fi?" to "wifi", "Είναι ανοιχτό το Bluetooth;" to "bluetooth")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings(
        "εχω ιντερνετ|εχει ιντερνετ|εχουμε ιντερνετ|εχω internet|εχω συνδεση|εχω σημα|ειμαι συνδεδεμεν|ειμαι online|ειμαι offline|" +
            "am i connected|am i online|do i have internet|do i have a connection|is the internet|am i offline",
    )

    /** A radio of the phone, and a word that asks how it is: not what the password of the Wi-Fi was. */
    private val radio = beginnings("wifi|wi-fi|wi fi|γουαι φαι|bluetooth|μπλουτουθ|δεδομενα κινητησ|δεδομενα|λειτουργια πτησησ|hotspot|airplane mode|flight mode|mobile data")
    private val state = beginnings(
        "ανοιχτ|κλειστ|ενεργ|απενεργ|συνδεδεμεν|συνδεση|συνδεθ|εχω|ειμαι|σε ποιο|ποιο|δουλευει|" +
            "on(?![\\p{L}])|off(?![\\p{L}])|enabled|disabled|connected|is my|is the|am i|do i have|which|working",
    )
    private val secret = beginnings("κωδικ|συνθηματικ|password|passcode")

    override fun fits(task: String): Boolean = flat(task).let {
        !general(it) && (hints.containsMatchIn(it) || radio.containsMatchIn(it) && state.containsMatchIn(it) && !secret.containsMatchIn(it) && (mine(it) || loose(task)))
    }
    override val terms get() = listOf(radio, state, beginnings("ιντερνετ|internet|δικτυο|network|σημα|signal|online|offline|κινητο|phone|ονομα|name|συνδε|connect"))

    override fun says(answer: String, found: String, task: String): Boolean = true

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val links = radios.links()
        fun onOff(on: Boolean) = if (on) say(greek, "on", "ανοιχτό") else say(greek, "off", "κλειστό")
        val through = when (links.through) {
            "wifi" -> say(greek, "The internet is reached over Wi-Fi.", "Στο ίντερνετ βγαίνει από το Wi-Fi.")
            "mobile" -> say(greek, "The internet is reached over mobile data.", "Στο ίντερνετ βγαίνει με δεδομένα κινητής.")
            "cable" -> say(greek, "The internet is reached over a cable.", "Στο ίντερνετ βγαίνει με καλώδιο.")
            "" -> say(greek, "There is no way to the internet right now.", "Αυτή τη στιγμή δεν υπάρχει σύνδεση στο ίντερνετ.")
            else -> say(greek, "The internet is reached.", "Υπάρχει σύνδεση στο ίντερνετ.")
        }
        return listOfNotNull(
            "Wi-Fi: " + (if (links.wifiConnected) say(greek, "on and connected", "ανοιχτό και συνδεδεμένο") else if (links.wifiOn) say(greek, "on, not connected", "ανοιχτό, χωρίς σύνδεση") else onOff(false)) + ".",
            say(greek, "Mobile data: ", "Δεδομένα κινητής: ") + (if (links.mobileConnected) say(greek, "there", "διαθέσιμα") else say(greek, "not there", "όχι διαθέσιμα")) + ".",
            "Bluetooth: ${onOff(links.bluetoothOn)}.",
            say(greek, "Flight mode: ", "Λειτουργία πτήσης: ") + (if (links.flightMode) say(greek, "on", "ανοιχτή") else say(greek, "off", "κλειστή")) + ".",
            links.hotspot?.takeIf { it }?.let { say(greek, "The hotspot is on.", "Το hotspot είναι ανοιχτό.") },
            through,
            say(greek, "This connection is counted and may cost.", "Αυτή η σύνδεση είναι με χρέωση ή όριο.").takeIf { links.metered && links.through.isNotEmpty() },
        ).joinToString(" ")
    }
}

/** When the alarm clock rings next. */
class AlarmClock(
    private val alarms: Alarms,
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    /** Whether no other tool sets alarms on this phone. Then whoever asks for one is told so here, see [setting]. */
    private val alone: Boolean = true,
) : Sense() {
    override val name = "alarm"
    override val title = "Alarm clock" to "Ξυπνητήρι"
    override val about = "when the next alarm clock of this phone rings. Give the word alarm."
    override val shown = listOf("When does my next alarm go off?" to "alarm", "Τι ώρα χτυπάει το ξυπνητήρι;" to "ξυπνητήρι")
    override val personal = true

    override fun ready(): Boolean = open()

    /** And when somebody is up is when it rings, as far as a phone knows. Not why they are, at three in the morning. */
    override val hints = beginnings(
        "ξυπνητηρι|(?:τι ωρα|ποτε) (?:θα )?(?:με ξυπν|ξυπν(?:αω|ω|αμε|ησω|ησουμε)(?![\\p{L}]))|alarm|" +
            "(?:what time|when) (?:do|will|am|shall) i (?:be )?(?:wake|waking|woken|get up|getting up)|(?:what time|when) (?:does|will|is) (?:it|this|my phone|the phone) (?:wake|waking) me",
    )

    override fun does(task: String): Boolean = alone && Orders.given(flat(task), Orders.Kind.CLOCK) != null

    /** Whoever asks for an alarm to be set gets told that this only reads. */
    private val setting = beginnings("βαλε|ρυθμισε|ξυπνα με|φτιαξε|ακυρωσε|σβησε|κλεισε|set |wake me|create|cancel|delete|turn off")

    /** That an alarm cannot be set here is said by the tool: a model that is asked says that it has set one. */
    override val terms get() = listOf(
        setting,
        Days.vocabulary,
        beginnings("χτυπ|επομενο|εβαλα|βαλμενο|βαλει|ρυθμισμεν|ορισ|ενεργ|rings?|go off|goes off|next|set|scheduled|upcoming|ring|active|clock|wake|waking|get up|getting up|ξυπν"),
    )

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val now = clock()
        val cannot = if (setting.containsMatchIn(flat(input))) say(greek, "I cannot set or change alarms, I can only read them. ", "Δεν μπορώ να βάλω ή να αλλάξω ξυπνητήρι, μόνο να το διαβάσω. ") else ""
        val next = alarms.next()?.takeIf { it.isAfter(now) } ?: return cannot + say(greek, "No alarm is set.", "Δεν υπάρχει ρυθμισμένο ξυπνητήρι.")
        val moment = next.atZone(zone())
        val minutes = (Duration.between(now, next).seconds / 60.0).roundToLong().toInt()
        val day = Days.told(moment.toLocalDate(), now.atZone(zone()).toLocalDate(), greek)
        return cannot + say(
            greek,
            "The next alarm rings $day, at ${Days.hour(moment.toLocalTime())}: in ${Spans.told(minutes, false)}.",
            "Το επόμενο ξυπνητήρι χτυπά $day, στις ${Days.hour(moment.toLocalTime())}: σε ${Spans.told(minutes, true)}.",
        )
    }
}

/** What is installed. */
class Apps(private val programs: Programs, private val open: () -> Boolean = { true }) : Sense() {
    override val name = "apps"
    override val title = "Apps" to "Εφαρμογές"
    override val about = "which apps are installed on this phone. Give the name of an app, or the word all."
    override val shown = listOf("Is Viber installed on my phone?" to "Viber", "Ποιες εφαρμογές έχω στο κινητό;" to "όλες")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings("εφαρμογ|εγκατεστημεν|εγκατεστησ|apps?(?![\\p{L}])|installed|application")

    /** What is on this phone, and not what is worth having. */
    private val there = beginnings("εγκατεστημεν|εγκατεστησ|installed|στο κινητο|on (?:my|this|the) phone")

    override fun fits(task: String): Boolean = flat(task).let { hints.containsMatchIn(it) && !general(it) && (there.containsMatchIn(it) || owned(it)) }
    override val terms get() = listOf(there, beginnings("ποιεσ|ποσεσ|λιστα|κινητο|τηλεφωνο|προγραμμα|which|how many|list|phone|programs?|have|got"))

    /** Also with the names of apps in it, and with one name that is of none where what is installed is asked: then it is not. */
    override suspend fun certain(task: String): Boolean {
        val flat = flat(task)
        val names = if (open()) programs.installed().flatMap { Names.words(it.name) } else emptyList()
        val unknown = left(task).filter { it !in names }
        return unknown.isEmpty() || unknown.size == 1 && there.containsMatchIn(flat)
    }

    override fun says(answer: String, found: String, task: String): Boolean = !found.contains(": ") || answer.contains(found.substringAfter(": ").substringBefore(","))

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val all = programs.installed().distinctBy { flat(it.name) }.sortedBy { flat(it.name) }
        val flat = flat(input)
        val meant = all.filter { program -> flat(program.name).let { name -> name.length >= 3 && Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(name) + "(?![\\p{L}\\p{N}])").containsMatchIn(flat) } }
        if (meant.isNotEmpty()) {
            return meant.joinToString(" ") { say(greek, "Yes, \"${it.name}\" is installed.", "Ναι, η εφαρμογή «${it.name}» είναι εγκατεστημένη.") }
        }
        if (all.isEmpty()) return aside(greek, "The phone does not say which apps it has.", "Το κινητό δεν λέει ποιες εφαρμογές έχει.")
        val shown = all.take(MOST)
        val more = (all.size - shown.size).takeIf { it > 0 }?.let { say(greek, ", and $it more", " και $it ακόμη") }.orEmpty()
        return say(greek, "${all.size} apps that can be opened: ", "${all.size} εφαρμογές που ανοίγουν: ") + shown.joinToString(", ") { it.name } + more + "."
    }

    private companion object {
        const val MOST = 80
    }
}

/** Who can be reached over AirMesh at this moment. */
class Nearby(private val neighbours: Neighbours, private val open: () -> Boolean = { true }) : Sense() {
    override val name = "nearby"
    override val title = "Who is near" to "Ποιος είναι κοντά"
    override val about = "who is in reach of AirMesh right now: the people whose phones this one reaches without the internet. Give the word nearby."
    override val shown = listOf("Who is nearby on AirMesh?" to "nearby", "Ποιος είναι κοντά μου τώρα;" to "κοντά")
    override val personal = true

    override fun ready(): Boolean = open()

    // Never read: it takes somebody who is asked about, and a word for being near.
    override val hints = Regex("$^")
    private val who = beginnings(
        "ποιοσ ειναι|ποιοι ειναι|ποιοσ βρισκεται|ποιοι βρισκονται|ποιοσ αλλοσ|ποιοι αλλοι|ποιον εχω|ποιουσ εχω|ποιον βλεπ|ποιουσ βλεπ|ποιοσ υπαρχει|ποιοι υπαρχουν|ποσοι ειναι|ποσοι ειμαστε|" +
            "ποσα κινητα|ποσα ατομα|κανεισ|κανενασ|who is|who's|who are|who else|whom|anyone|anybody|how many people|how many phones",
    )
    private val near = beginnings(
        "κοντα(?! σ[\\p{L}])|γυρω μου|γυρω μασ|εμβελεια|συνδεδεμεν|στο πλεγμα|στο airmesh|near(?:by)?(?![\\p{L}])(?! (?:the|to|a|an) )|around me|around us|in range|in reach|connected|on the mesh|on airmesh|reachable",
    )

    /** "Is Bob near?" */
    private val somebody = Regex("(?iu)(?<![\\p{L}])(?:ειναι|βρισκεται) (?:ο|η) [\\p{L}]+|(?<![\\p{L}])(?:ο|η) [\\p{L}]+ (?:ειναι|βρισκεται)|(?<![\\p{L}])is [\\p{L}]+ (?:near|around|in range|in reach|connected|reachable|on)")

    override fun fits(task: String): Boolean {
        val flat = flat(task)
        return near.containsMatchIn(flat) && (who.containsMatchIn(flat) || somebody.containsMatchIn(flat))
    }
    override val terms get() = listOf(who, near, somebody, beginnings("κινητα|ατομα|φιλοι|χρηστεσ|συσκευεσ|αλλοσ|αλλοι|phones|people|users|friends|devices|else|other"))

    override fun says(answer: String, found: String, task: String): Boolean = true

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val all = neighbours.near()
        val words = Names.words(input)
        val asked = all.filter { Names.named(it.name, words) }
        // Whoever asks about one that is not there is told so, and who is.
        val stranger = if (asked.isEmpty() && !who.containsMatchIn(flat(input))) Names.stranger(input) else null
        val answer = when {
            asked.isNotEmpty() -> say(greek, "Yes. ", "Ναι. ")
            stranger != null -> say(greek, "No, \"$stranger\" is not in reach. ", "Όχι, «$stranger» δεν είναι σε εμβέλεια. ")
            else -> ""
        }
        if (all.isEmpty()) return answer + say(greek, "Nobody is in reach of AirMesh right now.", "Κανείς δεν είναι σε εμβέλεια του AirMesh αυτή τη στιγμή.")
        val direct = all.filter { it.direct }
        val through = all.filter { !it.direct }
        val and = say(greek, " and ", " και ")
        fun names(people: List<Neighbour>) = people.map { it.name }.let { if (it.size == 1) it[0] else it.dropLast(1).joinToString(", ") + and + it.last() }
        return answer + say(greek, "In reach of AirMesh right now (${all.size}): ", "Σε εμβέλεια του AirMesh τώρα (${all.size}): ") + listOfNotNull(
            direct.takeIf { it.isNotEmpty() }?.let { names(it) + say(greek, " directly", " απευθείας") },
            through.takeIf { it.isNotEmpty() }?.let { names(it) + say(greek, " through other phones", " μέσω άλλων κινητών") },
        ).joinToString("; ") + "."
    }
}

/** What the mesh has done on this phone, in numbers. */
class MeshNumbers(private val ledger: Ledger, private val open: () -> Boolean = { true }) : Sense() {
    override val name = "mesh"
    override val title = "Mesh" to "Πλέγμα"
    override val about = "the numbers of AirMesh on this phone: messages sent, delivered, still waiting, and carried for other people. Give the word statistics."
    override val shown = listOf("How many messages has my phone carried for others?" to "statistics", "Παραδόθηκαν όλα τα μηνύματά μου;" to "παραδόσεις")
    override val personal = true

    override fun ready(): Boolean = open()

    /** It takes what the numbers are about, and a word that asks for a number. */
    override val hints = beginnings("πλεγμα|mesh|airmesh|μηνυμα|message|πακετ|packet")
    private val counted = beginnings(
        "στατιστικ|ποσα|ποσεσ|παραδοθηκ|παραδοθει|παραδοθουν|εφτασαν|εφτασε|αναμεταδ|προωθησ|μετεφερ|περιμενουν|σε αναμονη|εκκρεμ|" +
            "statistics|stats(?![\\p{L}])|how many|delivered|relayed|carried|waiting|pending|on their way",
    )

    /** Whom a message went to, and what it said, is no number: that is read where the messages are. */
    private val which = beginnings(
        "σε ποιον|σε ποια|σε ποιουσ|σε ποιεσ|προσ ποιον|προσ ποιουσ|με ποιον|με ποιουσ|ποιον εχω|ποιουσ εχω|τι εγραψ|τι εστειλ|τι εχω στειλει|τι εχω γραψει|τι λεει|τι ελεγε|" +
            "to whom|who did i|who have i|whom did i|whom have i|with whom|what did i (?:write|send|text|say)|what have i (?:written|sent)|what does it say",
    )

    override fun fits(task: String): Boolean =
        flat(task).let { hints.containsMatchIn(it) && counted.containsMatchIn(it) && !which.containsMatchIn(it) && !general(it) && (mine(it) || loose(task)) }
    override val terms get() = listOf(
        counted,
        Days.vocabulary,
        beginnings("στειλ|σταλ|ελαβα|ληφθ|παραδοσ|διαδρομ|αλματα|κινητ|γνωστ|συνολ|μεχρι τωρα|αριθμ|αλλουσ|αλλων|αλλα|hops?|routes?|sent|received|deliver|phones?|known|total|so far|numbers?|count|others?"),
    )

    /** How many messages there are is asked of the letter boxes as well: beyond doubt only with a word of the mesh. */
    override suspend fun certain(task: String): Boolean = left(task).isEmpty() && own.containsMatchIn(flat(task))
    private val own = beginnings(
        "πλεγμα|mesh|airmesh|πακετ|packet|στατιστικ|παραδοθ|αναμεταδ|προωθησ|μετεφερ|περιμενουν|σε αναμονη|εκκρεμ|εχω στειλει|εστειλα|statistics|stats(?![\\p{L}])|delivered|relayed|carried|waiting|pending|have i sent|did i send|on their way",
    )

    override fun says(answer: String, found: String, task: String): Boolean = true

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val tally = ledger.tally()
        fun count(number: Long) = Facts.written(number, greek)
        // How many went out is counted for good. Whether they arrived is known of those that are still in a conversation:
        // of one that its owner has deleted nothing is left to say, and fifteen sent do not read as none arrived.
        val kept = tally.delivered + tally.waiting
        val went = when {
            kept >= tally.sent -> say(
                greek,
                "you sent ${count(tally.sent)} messages, ${count(tally.delivered)} of them arrived and ${count(tally.waiting)} are still on their way.",
                "έστειλες ${count(tally.sent)} μηνύματα, έφτασαν τα ${count(tally.delivered)} και ${count(tally.waiting)} είναι ακόμη στον δρόμο.",
            )
            kept == 0L -> say(
                greek,
                "you have sent ${count(tally.sent)} messages in all. None of them is in a conversation any more, so whether they arrived is not kept.",
                "έχεις στείλει ${count(tally.sent)} μηνύματα συνολικά. Κανένα τους δεν υπάρχει πια σε συνομιλία, οπότε δεν κρατιέται αν έφτασαν.",
            )
            else -> say(
                greek,
                "you have sent ${count(tally.sent)} messages in all. Of the ${count(kept)} that are still in your conversations, ${count(tally.delivered)} arrived and ${count(tally.waiting)} are still on their way.",
                "έχεις στείλει ${count(tally.sent)} μηνύματα συνολικά. Από τα ${count(kept)} που υπάρχουν ακόμη στις συνομιλίες σου, έφτασαν τα ${count(tally.delivered)} και ${count(tally.waiting)} είναι ακόμη στον δρόμο.",
            )
        }
        return say(greek, "AirMesh on this phone: ", "AirMesh σε αυτό το κινητό: ") + went + " " + say(
            greek,
            "You received ${count(tally.received)}. The phone carried ${count(tally.relayed)} messages of other people, and holds ${count(tally.carrying)} of them right now. " +
                "You write with ${tally.contacts} ${if (tally.contacts == 1) "person" else "people"}, and the phone has met ${tally.known} ${if (tally.known == 1) "phone" else "phones"}.",
            "Έλαβες ${count(tally.received)}. Το κινητό μετέφερε ${count(tally.relayed)} μηνύματα άλλων και κρατά ${count(tally.carrying)} από αυτά τώρα. " +
                "Γράφεις με ${tally.contacts} ${if (tally.contacts == 1) "άτομο" else "άτομα"} και το κινητό έχει συναντήσει ${tally.known} ${if (tally.known == 1) "κινητό" else "κινητά"}.",
        )
    }
}
