package com.airmesh.tools

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * A phone that is made up, and the same every time: the one of somebody in Athens on the morning of
 * Tuesday the 29th of December 2026, with a calendar, messages, calls and everything else that the
 * tools of an agent read on a phone.
 */
class Pocket(
    /** The tools that its owner keeps closed. */
    val shut: MutableSet<String> = HashSet(),
    /** What its dice fall by. The same every time for whoever compares what was drawn. */
    private val chance: java.util.Random = java.security.SecureRandom(),
) {
    val zone: ZoneId = ZoneId.of("Europe/Athens")

    /** A quarter past nine in the morning, there. */
    var now: Instant = Instant.parse("2026-12-29T07:15:00Z")

    private fun at(day: String, time: String): Instant = LocalDate.parse(day).atTime(LocalTime.parse(time)).atZone(zone).toInstant()

    private fun day(day: String): Instant = LocalDate.parse(day).atStartOfDay(zone).toInstant()

    val events = mutableListOf(
        Event("Οδοντίατρος", at("2026-12-29", "10:30"), at("2026-12-29", "11:15"), place = "Ιατρείο Παππά, Σόλωνος 12"),
        Event("Γυμναστήριο", at("2026-12-29", "18:00"), at("2026-12-29", "19:30")),
        Event("Σύσκεψη ομάδας", at("2026-12-30", "09:00"), at("2026-12-30", "10:00"), place = "Γραφείο"),
        Event("Φαγητό με τη Μαρία", at("2026-12-30", "13:30"), at("2026-12-30", "14:30")),
        Event("Γενέθλια Νίκου", day("2026-12-31"), day("2027-01-01"), allDay = true),
        Event("Τραπέζι στους γονείς", at("2027-01-01", "14:00"), at("2027-01-01", "17:00")),
        Event("ΚΤΕΟ αυτοκινήτου", at("2027-01-04", "08:00"), at("2027-01-04", "08:30"), place = "ΚΤΕΟ Χολαργού"),
        Event("Θέατρο", at("2027-01-08", "20:30"), at("2027-01-08", "23:00"), place = "Θέατρο Τέχνης"),
        Event("Project review", at("2027-01-12", "11:00"), at("2027-01-12", "12:00"), place = "Room 4"),
        Event("Κομμωτήριο", at("2026-12-23", "17:00"), at("2026-12-23", "18:00")),
    )

    /**
     * Gives its owner a life that goes by the clock, for whoever wants to see what comes again in a calendar: a run
     * every morning, reading on working days, the gym three times a week, a lesson on two evenings, of which one
     * was moved once, and the family on Sundays. From the first of December to the fifth of January.
     */
    fun routine() {
        var day = LocalDate.parse("2026-12-01")
        val last = LocalDate.parse("2027-01-05")
        while (!day.isAfter(last)) {
            val on = day.toString()
            val weekday = day.dayOfWeek.value
            events += Event("Τρέξιμο", at(on, "08:00"), at(on, "09:00"))
            if (weekday <= 5) events += Event("Διάβασμα", at(on, "09:00"), at(on, "10:00"))
            if (weekday == 1 || weekday == 3 || weekday == 5) events += Event("Γυμναστική", at(on, "10:00"), at(on, "12:00"))
            if (weekday == 2 || weekday == 4) {
                val moved = on == "2026-12-17"
                events += Event("Αγγλικά", at(on, if (moved) "18:00" else "17:00"), at(on, if (moved) "19:30" else "18:30"))
            }
            if (weekday == 7) events += Event("Φαγητό με γονείς", at(on, "14:00"), at(on, "16:00"))
            day = day.plusDays(1)
        }
    }

    val texts = mutableListOf(
        Sms("Μαρία Παπαδοπούλου", "+306971234567", "Θα αργήσω 10 λεπτά, κράτα μου θέση.", at("2026-12-29", "08:52"), read = false),
        Sms("", "ΤΡΑΠΕΖΑ", "Ο κωδικός σας είναι 482913. Ισχύει για 5 λεπτά.", at("2026-12-29", "08:40"), read = false),
        Sms("", "COURIER", "Το δέμα σας 55301 παραδίδεται σήμερα 12:00-15:00.", at("2026-12-29", "07:30"), read = false),
        Sms("Μαρία Παπαδοπούλου", "+306971234567", "Εντάξει, σε περιμένω.", at("2026-12-28", "21:14"), incoming = false),
        Sms("Νίκος Γεωργίου", "+306945550101", "Πάμε για καφέ το Σάββατο;", at("2026-12-28", "19:05")),
        Sms("Μαμά", "+302105550199", "Πάρε ψωμί όταν γυρίσεις.", at("2026-12-28", "13:20")),
        Sms("", "+306900000000", "Your parcel is waiting. Reply YES to confirm.", at("2026-12-27", "10:02")),
        Sms("Νίκος Γεωργίου", "+306945550101", "Χρόνια πολλά ρε φίλε!", at("2026-12-25", "11:30"), incoming = false),
    )

    val rings = mutableListOf(
        Ring("Μαμά", "+302105550199", at("2026-12-29", "08:15"), Ring.Kind.MISSED),
        Ring("", "+302107770123", at("2026-12-28", "17:42"), Ring.Kind.MISSED),
        Ring("Νίκος Γεωργίου", "+306945550101", at("2026-12-28", "14:10"), Ring.Kind.INCOMING, 272),
        Ring("Μαρία Παπαδοπούλου", "+306971234567", at("2026-12-28", "11:05"), Ring.Kind.OUTGOING, 70),
        Ring("", "+302310555000", at("2026-12-27", "19:31"), Ring.Kind.REJECTED),
        Ring("Μαμά", "+302105550199", at("2026-12-27", "12:00"), Ring.Kind.OUTGOING, 845),
        Ring("Γιώργος Παππάς", "+302105550142", at("2026-12-22", "09:48"), Ring.Kind.OUTGOING, 95),
    )

    val persons = mutableListOf(
        Person("Μαρία Παπαδοπούλου", listOf("+30 697 123 4567"), listOf("maria@example.org"), Birthday(3, 14, 1990)),
        Person("Νίκος Γεωργίου", listOf("+30 694 555 0101"), birthday = Birthday(12, 31)),
        Person("Μαμά", listOf("+30 210 555 0199", "+30 693 555 0177")),
        Person("Γιώργος Παππάς", listOf("+30 210 555 0142"), listOf("pappas@example.org")),
        Person("Anna Schmidt", listOf("+49 30 5550 1234"), listOf("anna.schmidt@example.org"), Birthday(1, 5, 1988)),
        Person("Ελένη Δημητρίου", emptyList(), listOf("eleni@example.org")),
    )

    var notes: List<Notice>? = listOf(
        Notice("Viber", "Ελένη", "Έρχεσαι το βράδυ;", at("2026-12-29", "09:02")),
        Notice("Gmail", "Λογαριασμός ρεύματος", "Ο λογαριασμός Δεκεμβρίου είναι 86,40 €, λήξη 15/1.", at("2026-12-29", "08:20")),
        Notice("WhatsApp", "Οικογένεια", "Μπαμπάς: Κυριακή τραπέζι στο χωριό", at("2026-12-29", "07:55")),
        Notice("Ρολόι", "Επόμενο ξυπνητήρι", "Τετάρτη 07:00", at("2026-12-29", "07:00")),
    )

    /** In the middle of Athens. */
    var spot: Spot? = Spot(37.9755, 23.7348, Instant.parse("2026-12-29T07:14:30Z"), within = 12.0, height = 92.0)

    var power: Power? = Power(67, charging = false, degrees = 28.5)

    var walk: Walk? = Walk(3_482, day("2026-12-29"), wholeDay = true)

    var feel = Feel(heading = 47.0, lux = 320.0, hectopascal = 1013.2, degrees = null, humidity = null, covered = false)

    var machine = Machine(
        "Google", "Pixel 8", "14", diskFree = 38_400_000_000, diskTotal = 128_000_000_000, memoryFree = 2_900_000_000, memoryTotal = 8_000_000_000,
        since = Instant.parse("2026-12-26T18:03:00Z"),
    )

    var links = Links(wifiOn = true, wifiConnected = true, mobileConnected = true, bluetoothOn = true, flightMode = false, through = "wifi", hotspot = false)

    var alarm: Instant? = at("2026-12-30", "07:00")

    val apps = mutableListOf(
        Program("Χάρτες", "com.example.maps"), Program("Κάμερα", "com.example.camera"), Program("Ρολόι", "com.example.clock"),
        Program("Συλλογή", "com.example.gallery"), Program("Αριθμομηχανή", "com.example.calculator"), Program("Μηνύματα", "com.example.messages"),
        Program("Τηλέφωνο", "com.example.phone"), Program("Ραδιόφωνο", "com.example.radio"), Program("Viber", "com.example.viber"),
        Program("Gmail", "com.example.mail"), Program("AirMesh", "com.airmesh"), Program("Spotify", "com.example.music"),
    )

    val near = mutableListOf(Neighbour("Bob", direct = true), Neighbour("Κώστας", direct = true), Neighbour("Carl", direct = false, hops = 2))

    val lines = mutableListOf(
        ChatLine("Bob", "Έφτασα στο καταφύγιο, όλα καλά.", at("2026-12-29", "08:47"), incoming = true, read = false),
        ChatLine("Κώστας", "Φέρε και το σχοινί αν μπορείς.", at("2026-12-29", "08:31"), incoming = true, read = false),
        ChatLine("Bob", "Ξεκινάμε στις 7 από το πάρκινγκ.", at("2026-12-28", "22:10"), incoming = true),
        ChatLine("Bob", "Εντάξει, θα είμαι εκεί.", at("2026-12-28", "22:12"), incoming = false),
        ChatLine("Carl", "See you at the hut tomorrow.", at("2026-12-28", "20:05"), incoming = true),
    )

    var tally = Tally(sent = 42, delivered = 39, waiting = 3, received = 57, relayed = 128, carrying = 4, contacts = 5, known = 9)

    /** What the agent has written down, as a jotter that forgets when the test is over. */
    val jots = mutableListOf(
        Jot(1, "", "Ο κωδικός του wifi στο εξοχικό είναι kalokairi2024", at("2026-12-20", "18:00")),
        Jot(2, "", "Το αυτοκίνητο είναι παρκαρισμένο στο 3ο υπόγειο, θέση 47", at("2026-12-28", "09:10")),
        Jot(3, "ψώνια", "γάλα", at("2026-12-28", "12:00")),
        Jot(4, "ψώνια", "ψωμί", at("2026-12-28", "12:00")),
        Jot(5, "ψώνια", "καφές", at("2026-12-28", "12:01")),
    )
    private var lastJot = 100L

    /** What the agent is to tell its owner again, and when. */
    val reminding = mutableListOf(Reminder(1, "Να πάρω τα φάρμακα", at("2026-12-29", "21:00")))
    private var lastReminder = 100L

    /** Whether the phone shows what the app has to show. */
    var showing = true

    /** The light on its back: null for a phone that has none. */
    var light: Boolean? = false

    /** Whether the camera has the light, so that nobody else can switch it. */
    var lightTaken = false

    /** How loud it is, in hundredths. */
    val loud = mutableMapOf(Speaker.Stream.MEDIA to 40, Speaker.Stream.RING to 80, Speaker.Stream.ALARM to 70)

    /** Whether it lets itself be made louder and quieter. */
    var quiet = false
    var music = false

    /** The keys of the music that were pressed. */
    val pressed = mutableListOf<Speaker.Key>()

    /** Those that its owner writes to over AirMesh. */
    val friends = mutableListOf(Mate("Bob", "bob-key"), Mate("Κώστας", "kostas-key"), Mate("Carl", "carl-key"), Mate("Νίκος Γεωργίου", "nikos-key"))

    val phone: Phone = Phone(
        open = { it !in shut },
        diary = object : Diary {
            override suspend fun events(from: Instant, to: Instant) = events.filter { it.from < to && it.to > from }.sortedBy { it.from }

            override fun coming() = events.filter { it.to > now.minus(Duration.ofDays(35)) }.map { it.title }.distinct()
            override fun places() = events.filter { it.to > now.minus(Duration.ofDays(35)) }.map { it.place }.filter { it.isNotBlank() }.distinct()
        },
        inbox = object : Inbox {
            override suspend fun latest(most: Int) = texts.sortedByDescending { it.at }.take(most)
        },
        callLog = object : CallLog {
            override suspend fun latest(most: Int) = rings.sortedByDescending { it.at }.take(most)
        },
        people = object : People {
            override suspend fun all() = persons.toList()
            override fun names() = persons.map { it.name }
        },
        notices = object : Notices {
            override fun now() = notes
        },
        whereabouts = object : Whereabouts {
            override suspend fun spot() = spot
        },
        battery = object : Battery {
            override fun power() = power
        },
        pedometer = object : Pedometer {
            override suspend fun today() = walk
        },
        sensors = object : Sensors {
            override suspend fun feel() = feel
        },
        device = object : Device {
            override fun machine() = machine
        },
        radios = object : Radios {
            override fun links() = links
        },
        alarms = object : Alarms {
            override fun next() = alarm
        },
        programs = object : Programs {
            override fun installed() = apps.toList()
        },
        neighbours = object : Neighbours {
            override fun near() = near.toList()
        },
        chats = object : Chats {
            override suspend fun latest(most: Int) = lines.sortedByDescending { it.at }.take(most)
        },
        ledger = object : Ledger {
            override suspend fun tally() = tally
        },
        jotter = object : Jotter {
            override fun all() = jots.toList()

            override suspend fun add(list: String, text: String, at: Instant) {
                jots += Jot(++lastJot, list, text, at)
            }

            override suspend fun remove(ids: List<Long>) {
                jots.removeAll { it.id in ids }
            }
        },
        reminders = object : Reminders {
            /** One that comes again is told with the next time that it does. */
            override fun all() = reminding.map { reminder ->
                var next = reminder.at.atZone(zone)
                while (reminder.every > 0 && !next.toInstant().isAfter(now)) next = next.plusDays(reminder.every.toLong())
                reminder.copy(at = next.toInstant())
            }

            override suspend fun add(text: String, at: Instant, every: Int) {
                reminding += Reminder(++lastReminder, text, at, every)
            }

            override suspend fun remove(ids: List<Long>) {
                reminding.removeAll { it.id in ids }
            }

            override fun shows() = showing
        },
        lamp = object : Lamp {
            override fun lit() = light

            override fun light(on: Boolean): Boolean {
                if (lightTaken || light == null) return false
                light = on
                return true
            }
        },
        speaker = object : Speaker {
            override fun level(stream: Speaker.Stream) = loud[stream]

            /** In fifteen steps, as phones have them. */
            override fun set(stream: Speaker.Stream, percent: Int): Int? {
                if (quiet) return null
                val step = Math.round(percent.coerceIn(0, 100) * 15 / 100.0).toInt()
                return Math.round(step * 100 / 15.0).toInt().also { loud[stream] = it }
            }

            override fun playing() = music

            override fun press(key: Speaker.Key) {
                pressed += key
                when (key) {
                    Speaker.Key.PLAY -> music = true
                    Speaker.Key.PAUSE -> music = false
                    else -> Unit
                }
            }
        },
        mates = object : Mates {
            override fun all() = friends.toList()
        },
        buttons = true,
    )

    /** Every tool that an agent has on this phone, with [web] for an internet. */
    fun hands(web: Web = CannedWeb()): List<com.airmesh.agents.Tool> = Hands.all(web, { java.util.Locale.forLanguageTag("el-GR") }, { zone }, { now }, phone, chance)
}
