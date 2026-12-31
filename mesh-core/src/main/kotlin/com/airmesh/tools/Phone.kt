package com.airmesh.tools

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * What the tools of an agent get to see of the phone they run on. Each of these is something that the
 * owner of the phone has to open first, one by one, and nothing that is read here is sent anywhere:
 * see [com.airmesh.agents.Tool.personal].
 *
 * The phone itself is told here in words that have nothing to do with Android, so that everything
 * the tools make of it can be tried without a phone.
 */
class Phone(
    /** Whether the owner lets the agent use the tool of this name, and the phone lets the app look. */
    val open: (String) -> Boolean = { true },
    val diary: Diary? = null,
    val inbox: Inbox? = null,
    val callLog: CallLog? = null,
    val people: People? = null,
    val notices: Notices? = null,
    val whereabouts: Whereabouts? = null,
    val battery: Battery? = null,
    val pedometer: Pedometer? = null,
    val sensors: Sensors? = null,
    val device: Device? = null,
    val radios: Radios? = null,
    val alarms: Alarms? = null,
    val programs: Programs? = null,
    val neighbours: Neighbours? = null,
    val chats: Chats? = null,
    val ledger: Ledger? = null,
    val jotter: Jotter? = null,
    val reminders: Reminders? = null,
    val lamp: Lamp? = null,
    val speaker: Speaker? = null,
    val mates: Mates? = null,
    /**
     * Whether whoever runs the agent shows the owner of the phone what a tool got ready, for them to set going
     * with a tap: a call, a message, an alarm. Where nobody does, no tool gets such things ready.
     */
    val buttons: Boolean = false,
    /**
     * The tools, by their names, that this copy of the app was made without although the phone has what they
     * read: see [Texts] and [Notifications]. They say so to whoever asks, instead of a model making something up.
     */
    val leftOut: Set<String> = emptySet(),
)

/**
 * Something that the owner of the phone wants to be told at a time. One that comes again does so [every] so
 * many days, at the same hour of the day: 1 for every day, 7 for every week, and 0 for once. Then [at] is the
 * next time.
 */
data class Reminder(val id: Long, val text: String, val at: Instant, val every: Int = 0)

/** What the phone shows its owner when the time has come. */
interface Reminders {
    /** Those that are still to come. */
    fun all(): List<Reminder>

    suspend fun add(text: String, at: Instant, every: Int = 0)

    suspend fun remove(ids: List<Long>)

    /** Whether the phone lets the app show anything at all: its owner may have switched its notifications off. */
    fun shows(): Boolean = true

    /** Whether the phone wakes the app at the minute, or when it suits the phone. */
    fun punctual(): Boolean = true
}

/** The light on the back of the phone. */
interface Lamp {
    /** Whether it is on, as far as the app knows. Nothing where the phone has none. */
    fun lit(): Boolean?

    /** Switches it, and says whether that worked: the camera may be using it. */
    fun light(on: Boolean): Boolean
}

/** How loud the phone is, and what it plays. */
interface Speaker {
    enum class Stream { MEDIA, RING, ALARM }

    enum class Key { PLAY, PAUSE, NEXT, PREVIOUS }

    /** How loud a stream is, in hundredths of all that it can be. */
    fun level(stream: Stream): Int?

    /** Makes a stream as loud as that, as nearly as the phone has steps for it, and says how loud it is then. Nothing where the phone refuses. */
    fun set(stream: Stream, percent: Int): Int?

    /** Whether something is playing. */
    fun playing(): Boolean

    /** Presses a key of whatever plays music on the phone. Whether anything listens, the phone does not say. */
    fun press(key: Key)
}

/** Somebody that the owner of the phone writes to over AirMesh. */
data class Mate(val name: String, val id: String)

interface Mates {
    /** Kept at hand: it is asked for every task that might name one of them. */
    fun all(): List<Mate>
}

/** Something in the calendar. What takes [allDay] begins and ends at midnight where the phone is. */
data class Event(val title: String, val from: Instant, val to: Instant, val allDay: Boolean = false, val place: String = "")

/** The calendars of the phone. */
interface Diary {
    /** What begins before [to] and ends after [from], in the order of time. */
    suspend fun events(from: Instant, to: Instant): List<Event>

    /**
     * What the things of the coming weeks are called, as far as that is known without waiting: a task
     * that asks when the dentist is names no calendar, and is for it all the same.
     */
    fun coming(): List<String> = emptyList()
}

/** A text message. [who] is the name that the phone has for the number, or nothing. */
data class Sms(val who: String, val number: String, val text: String, val at: Instant, val incoming: Boolean = true, val read: Boolean = true)

/** The text messages of the phone. */
interface Inbox {
    /** The newest first, and no more than [most]. */
    suspend fun latest(most: Int): List<Sms>
}

/** A call that was made, taken or missed. */
data class Ring(val who: String, val number: String, val at: Instant, val kind: Kind, val seconds: Long = 0) {
    enum class Kind { INCOMING, OUTGOING, MISSED, REJECTED }
}

/** The list of calls of the phone. */
interface CallLog {
    /** The newest first, and no more than [most]. */
    suspend fun latest(most: Int): List<Ring>
}

/** Somebody the owner of the phone knows. A birthday is a month and a day, and a year where it is known. */
data class Person(val name: String, val phones: List<String> = emptyList(), val mails: List<String> = emptyList(), val birthday: Birthday? = null)

data class Birthday(val month: Int, val day: Int, val year: Int? = null)

/** The contacts of the phone. */
interface People {
    suspend fun all(): List<Person>

    /**
     * The names of everybody, as far as the phone has them at hand: nothing is read for this, so that it can
     * be asked at any moment whether a task names one of them.
     */
    fun names(): List<String> = emptyList()
}

/** What an app tells its user at the top of the screen. */
data class Notice(val app: String, val title: String, val text: String, val at: Instant)

/** What is at the top of the screen right now. */
interface Notices {
    /** Nothing at all, and no list, when the phone does not let the app look. */
    fun now(): List<Notice>?
}

/**
 * Where the phone is, or was at [at]. The [height] is counted from the [sea], or else from the smooth shape
 * that the satellites take the earth for, which lies some tens of metres above or under the sea.
 */
data class Spot(val latitude: Double, val longitude: Double, val at: Instant, val within: Double? = null, val height: Double? = null, val sea: Boolean = true)

interface Whereabouts {
    /** Null when the phone does not know, or does not tell at this moment. */
    suspend fun spot(): Spot?
}

/** How the battery is. */
data class Power(val percent: Int, val charging: Boolean, val plug: Plug? = null, val degrees: Double? = null, val full: Boolean = false, val saving: Boolean = false) {
    enum class Plug { SOCKET, USB, WIRELESS }
}

interface Battery {
    fun power(): Power?
}

/** The steps that the phone has counted today, since [since]. */
data class Walk(val steps: Long, val since: Instant, val wholeDay: Boolean)

interface Pedometer {
    /** Null on a phone that does not count steps. */
    suspend fun today(): Walk?
}

/** What the phone feels of the room around it. Each of them only on a phone that has a sensor for it. */
data class Feel(
    /** Where the top of the phone points, in degrees from north over east. */
    val heading: Double? = null,
    val lux: Double? = null,
    val hectopascal: Double? = null,
    val degrees: Double? = null,
    val humidity: Double? = null,
    /** Whether something is right in front of the screen. */
    val covered: Boolean? = null,
)

interface Sensors {
    suspend fun feel(): Feel
}

/** The phone as a machine. */
data class Machine(
    val maker: String,
    val model: String,
    val android: String,
    val diskFree: Long,
    val diskTotal: Long,
    val memoryFree: Long,
    val memoryTotal: Long,
    /** When it was switched on. */
    val since: Instant,
)

interface Device {
    fun machine(): Machine
}

/** What the phone is connected to. */
data class Links(
    val wifiOn: Boolean,
    val wifiConnected: Boolean,
    /** Whether the phone has a way to the internet through its SIM card. */
    val mobileConnected: Boolean,
    val bluetoothOn: Boolean,
    val flightMode: Boolean,
    /** The way to the internet that is used right now: "wifi", "mobile", "cable", or nothing. */
    val through: String = "",
    val metered: Boolean = false,
    val hotspot: Boolean? = null,
)

interface Radios {
    fun links(): Links
}

interface Alarms {
    /** When the next alarm clock rings, if one is set. */
    fun next(): Instant?
}

/** An app that the owner can open. */
data class Program(val name: String, val id: String)

interface Programs {
    fun installed(): List<Program>
}

/** Somebody whose phone is in reach of the mesh right now. */
data class Neighbour(val name: String, val direct: Boolean, val hops: Int = 1)

interface Neighbours {
    fun near(): List<Neighbour>
}

/** A message of AirMesh itself. */
data class ChatLine(val who: String, val text: String, val at: Instant, val incoming: Boolean, val read: Boolean = true)

interface Chats {
    /** The newest first, and no more than [most]. */
    suspend fun latest(most: Int): List<ChatLine>
}

/**
 * What the mesh has done on this phone, in numbers: the messages of its owner that were [sent], of
 * which so many were [delivered] and so many are still [waiting], those that were [received], those of
 * other people that it [relayed], of which it is [carrying] so many right now, and how many people its
 * owner writes with and how many phones it has met.
 */
data class Tally(val sent: Long, val delivered: Long, val waiting: Long, val received: Long, val relayed: Long, val carrying: Long, val contacts: Int, val known: Int)

interface Ledger {
    suspend fun tally(): Tally
}

/** Something that the owner had the agent write down: a note when [list] is empty, and a line of that list otherwise. */
data class Jot(val id: Long, val list: String, val text: String, val at: Instant)

/** What the agent has written down for the owner of the phone. It is kept on the phone and nowhere else. */
interface Jotter {
    fun all(): List<Jot>
    suspend fun add(list: String, text: String, at: Instant)
    suspend fun remove(ids: List<Long>)
}

/**
 * Reads the calendar. What it finds is put under the answer as it is: a small model that retells six
 * appointments forgets one and moves another.
 */
class Agenda(
    private val diary: Diary,
    private val open: () -> Boolean = { true },
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Sense() {
    override val name = "calendar"
    override val title = "Calendar" to "Ημερολόγιο"
    override val about = "reads the calendar of this phone: the appointments and events of a day. Give the day."
    override val shown = listOf("What do I have tomorrow?" to "tomorrow", "Τι έχω την Παρασκευή στο ημερολόγιο;" to "Παρασκευή")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings(
        "ημερολογι|ραντεβου|συναντησ|εκδηλωσ|υποχρεωσ|προγραμμα μου|προγραμμα εχω|τι προγραμμα|προγραμματισμεν|" +
            "calendar|appointment|meeting|agenda|my schedule|schedule for|my day|my week",
    )

    /**
     * Who asks what they have on a day asks for the calendar without naming it. Not everybody who has
     * something: a headache since yesterday is in no calendar.
     */
    private val having = beginnings(
        "τι εχω|τι εχουμε|τι ειχα|τι ειχαμε|εχω κατι|εχω τιποτα|εχω κανενα|εχω καμια|εχουμε κατι|εχουμε τιποτα|ειχα κατι|εχω ελευθερ|εχω δουλει|" +
            "ειμαι ελευθερ|ειμαι απασχολημεν|ειμαι κλεισμεν|ποτε εχω|ποτε εχουμε|τι ωρα εχω|τι ωρα εχουμε|" +
            "do i have|did i have|do we have|have i got|am i free|am i busy|what'?s on|anything on|anything planned|when is my|when do i have|what time is my",
    )
    private val whenever = beginnings("ποτε|ποια μερα|τι ωρα|when|what time|which day")
    private val alarm = beginnings("ξυπνητηρι|alarm")

    /** Whoever asks what they had asks about a day that is over. */
    private val was = beginnings("ειχα|ειχαμε|ηταν|did i have|did we have|was|were")

    override val terms get() = listOf(having, whenever, was, Days.vocabulary, more)
    private val more = beginnings("κανονισ|προγραμμα|ελευθερ|απασχολημεν|κλεισμεν|να κανω|να παω|planned|scheduled|coming up|free|busy|booked|to do|going on")

    override fun fits(task: String): Boolean {
        val flat = flat(task)
        if (general(flat)) return false
        // Which calendar the Maya had is no question about this one.
        if (hints.containsMatchIn(flat)) return mine(flat) || loose(task)
        // What rings in the morning is with the clock of the phone.
        if (alarm.containsMatchIn(flat)) return false
        // "When is the dentist?", when a dentist is in it. And nothing that is not: when a composer was born is not.
        if (whenever.containsMatchIn(flat) && open()) {
            val asked = left(task)
            if (asked.isNotEmpty() && diary.coming().let { titles -> asked.all { word -> titles.any { Names.about(word, it) } } }) return true
        }
        return having.containsMatchIn(flat) && (whenever.containsMatchIn(flat) || Days.find(task, clock().atZone(zone()).toLocalDate()) != null)
    }

    /** Also with words in it that name what is in the calendar: when the dentist is, and not when the banks open. */
    override suspend fun certain(task: String): Boolean {
        val asked = left(task)
        if (asked.isEmpty()) return true
        return open() && diary.coming().let { titles -> asked.all { word -> titles.any { Names.about(word, it) } } }
    }

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val zone = zone()
        val now = clock().atZone(zone)
        val today = now.toLocalDate()
        val span = Days.find(input, today, past = was.containsMatchIn(flat(input)))
        val part = Days.hours(input)
        fun start(day: LocalDate) = day.atStartOfDay(zone).toInstant()

        if (span == null) {
            // No day named. Then it is about what comes next, or about when something is that the task names.
            val ahead = diary.events(now.toInstant(), start(today.plusDays(LOOKS_AHEAD)))
            val words = if (whenever.containsMatchIn(flat(input))) words(input) else emptyList()
            val meant = ahead.filter { event -> flat(event.title + " " + event.place).let { text -> words.any { it in text } } }
            val listed = meant.ifEmpty { ahead }.take(if (meant.isEmpty()) 6 else MOST)
            if (listed.isEmpty()) {
                return say(greek, "Nothing is in the calendar for the next $LOOKS_AHEAD days.", "Δεν υπάρχει τίποτα στο ημερολόγιο για τις επόμενες $LOOKS_AHEAD μέρες.")
            }
            val head = if (meant.isNotEmpty()) say(greek, "In the calendar", "Στο ημερολόγιο") else say(greek, "Next in the calendar", "Τα επόμενα στο ημερολόγιο")
            return "$head:\n" + listed.joinToString("\n") { "- ${Days.day(local(it, zone).first, greek, today)}, ${line(it, zone, greek)}" }
        }

        var events = diary.events(start(span.from), start(span.to.plusDays(1)))
        if (part != null && span.single) {
            events = events.filter { event ->
                event.allDay || local(event, zone).let { (day, time) -> day != span.from || time.hour in part.from until part.to }
            }
        }
        val named = if (span.single) Days.told(span.from, today, greek) else say(
            greek, "${Days.day(span.from, false, today)} to ${Days.day(span.to, false, today)}", "${Days.day(span.from, true, today)} έως ${Days.day(span.to, true, today)}",
        )
        val time = if (part != null && span.single) " " + say(greek, part.english, part.greek) else ""
        if (events.isEmpty()) return say(greek, "Nothing is in the calendar for $named$time.", "Δεν υπάρχει τίποτα στο ημερολόγιο για $named$time.")
        val lines = events.take(MOST).joinToString("\n") { event ->
            "- " + (if (span.single) "" else Days.day(maxOf(local(event, zone).first, span.from), greek, today) + ", ") + line(event, zone, greek)
        }
        val more = (events.size - MOST).takeIf { it > 0 }?.let { "\n" + say(greek, "And $it more.", "Και $it ακόμη.") }.orEmpty()
        return named.replaceFirstChar { it.uppercase() } + time + ":\n" + lines + more
    }

    private fun local(event: Event, zone: ZoneId) = event.from.atZone(zone).let { it.toLocalDate() to it.toLocalTime() }

    private fun line(event: Event, zone: ZoneId, greek: Boolean): String {
        val title = clipped(event.title.trim().ifEmpty { say(greek, "(no title)", "(χωρίς τίτλο)") }, 80)
        val place = event.place.trim().takeIf { it.isNotEmpty() }?.let { " (${clipped(it, 60)})" }.orEmpty()
        if (event.allDay) return say(greek, "all day: ", "όλη μέρα: ") + title + place
        val from = event.from.atZone(zone)
        val to = event.to.atZone(zone)
        val until = when {
            !to.isAfter(from) -> ""
            to.toLocalDate() == from.toLocalDate() -> "–" + Days.hour(to.toLocalTime())
            else -> "–" + Days.hour(to.toLocalTime()) + " (${to.dayOfMonth}/${to.monthValue})"
        }
        return Days.hour(from.toLocalTime()) + until + " " + title + place
    }

    /** The words of a task that could be in the name of what is asked for. */
    private fun words(task: String): List<String> = flat(task).split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.length >= 4 && !hints.containsMatchIn(it) && !whenever.containsMatchIn(it) && it !in common }
        // A word of Greek ends differently in a question than in the calendar.
        .map { if (it.length > 5) it.dropLast(2) else it }

    private companion object {
        const val MOST = 12
        const val LOOKS_AHEAD = 30L
        val common = setOf("ειναι", "εχω", "εχουμε", "μου", "στο", "στην", "στον", "στισ", "για", "που", "the", "have", "with", "next", "επομενο", "επομενη", "what", "when", "time", "does", "will")
    }
}

/** How full the battery is, which a model can only guess. */
class BatteryLevel(private val battery: Battery, private val open: () -> Boolean = { true }) : Sense() {
    override val name = "battery"
    override val title = "Battery" to "Μπαταρία"
    override val about = "how full the battery of this phone is and whether it is charging. Give the word battery."
    override val shown = listOf("How much battery do I have left?" to "battery", "Φορτίζει το κινητό;" to "μπαταρία")
    override val personal = true

    override fun ready(): Boolean = open()

    override val hints = beginnings("μπαταρι|φορτιζ|φορτισ|φορτιστ|battery|charging|charge|charger|power left")
    override val terms = listOf(
        beginnings("ποσοστο|τοισ εκατο|μεινει|εμεινε|μενει|απομεν|γεματ|αδει|επιπεδο|σταθμη|κατασταση|χρειαζεται|θελει|πριζα|χαμηλ|τελειων|κινητο|τηλεφωνο|συσκευη|percent|level|left|remaining|full|empty|status|needs?|plugged|low|phone|device"),
    )

    override fun says(answer: String, found: String, task: String): Boolean = Facts.said(answer, found.substringBefore('%'))

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val power = battery.power() ?: return say(greek, "The phone does not say how its battery is.", "Το κινητό δεν λέει σε τι κατάσταση είναι η μπαταρία του.")
        val plug = when (power.plug) {
            Power.Plug.SOCKET -> say(greek, " from a socket", " από πρίζα")
            Power.Plug.USB -> say(greek, " over USB", " από USB")
            Power.Plug.WIRELESS -> say(greek, " without a cable", " ασύρματα")
            null -> ""
        }
        val state = when {
            power.full -> say(greek, "is full", "είναι γεμάτη")
            power.charging -> say(greek, "is charging$plug", "φορτίζει$plug")
            else -> say(greek, "is not charging", "δεν φορτίζει")
        }
        return say(greek, "The battery is at ${power.percent}% and $state.", "Η μπαταρία είναι στο ${power.percent}% και $state.") +
            (power.degrees?.let { " " + say(greek, "It is ${Facts.written(it, false, 1)} °C warm.", "Έχει θερμοκρασία ${Facts.written(it, true, 1)} °C.") }.orEmpty()) +
            (if (power.saving) " " + say(greek, "Battery saver is on.", "Η εξοικονόμηση μπαταρίας είναι ανοιχτή.") else "")
    }
}
