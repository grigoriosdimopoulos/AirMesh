package com.airmesh.tools

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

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
     * What the things of these weeks are called, those just behind and those ahead, as far as that is known without
     * waiting: a task that asks when the dentist is names no calendar, and is for it all the same. So does one that
     * asks how often the gym was.
     */
    fun coming(): List<String> = emptyList()

    /** Where they are, as far as that is known without waiting: "what do I have tomorrow at the office". */
    fun places(): List<String> = emptyList()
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

    /**
     * An answer that has the days and hours of every line of a list in it says the list. The line above the list,
     * which says what stretch and what hours it is about, is not for an answer to repeat, and neither is what stands
     * in brackets behind a line, like how many hours something took in all: with those, an answer that had left
     * nothing out still got the whole list put below it a second time.
     */
    override fun says(answer: String, found: String, task: String): Boolean {
        val listed = listed(found)
        return Facts.said(answer, if (listed.size < 2) found else listed.joinToString("\n") { it.replace(bracketed, "") }) &&
            answer.lines().all { line -> days(line, listed)?.let { (said, right) -> said == right } ?: true }
    }
    private val bracketed = Regex("\\s*\\([^()]*\\)")
    private fun listed(found: String): List<String> = found.lineSequence().filter { it.startsWith("- ") }.toList()

    /**
     * A line that puts something on a day of the week that it is not on is left out: the gym of Mondays, Wednesdays and
     * Fridays on Tuesdays. Whoever asks what to change is told of days that something is not on yet, and those stay.
     */
    override fun held(answer: String, found: String, task: String): String {
        if (changing.containsMatchIn(flat(task))) return answer
        val listed = listed(found)
        return answer.lines().filter { line -> days(line, listed)?.let { (said, right) -> right.containsAll(said) } ?: true }.joinToString("\n")
    }
    private val changing = beginnings(
        "βελτιω|αλλαξ|αλλαζ|μεταφερ|μετακιν|προτειν|συμβουλ|τι να κανω|τι πρεπει|πωσ να|πωσ μπορω|improv|optimi[sz]|chang|move|reschedul|suggest|recommend|advice|advise|should i|how can i|how do i|how to",
    )

    /**
     * The days of the week on which a [line] of an answer puts something that is [listed] with its own, and those. Nothing
     * for a line that names none of them, or two: that one does not show which days are whose.
     */
    private fun days(line: String, listed: List<String>): Pair<Set<Int>, Set<Int>>? {
        val said = flat(line)
        val one = listed.singleOrNull { flat(it.substring(2).substringBefore(": ").trim()).let { title -> title.length >= 3 && title in said } } ?: return null
        val right = weekdaysOf(flat(one.substringAfter(": ").replace(bracketed, "")))
        val named = weekdaysOf(said.replace(flat(one.substring(2).substringBefore(": ").trim()), " "))
        return if (right.isEmpty() || named.isEmpty()) null else named to right
    }

    /** The days of the week that a line, read [flat], names: one by one, from one to another, or all of them. */
    private fun weekdaysOf(flat: String): Set<Int> {
        if (allDays.containsMatchIn(flat)) return (1..7).toSet()
        val named = HashSet<Int>()
        if (workingDays.containsMatchIn(flat)) named += 1..5
        if (weekends.containsMatchIn(flat)) named += setOf(6, 7)
        val found = weekday.findAll(flat).map { match -> match.range to 1 + match.groupValues.drop(1).indexOfFirst { it.isNotEmpty() } }.toList()
        found.forEach { named += it.second }
        // "From Monday to Friday" is all that lie between as well.
        found.zipWithNext { (first, from), (second, to) -> if (from < to && through.matches(flat.substring(first.last + 1, second.first))) named += from..to }
        return named
    }
    private val allDays = beginnings("καθε μερα|καθημεριν|ολεσ τισ μερεσ|ολεσ οι μερεσ|every day|each day|daily|all days")
    private val workingDays = beginnings("εργασιμ|weekdays?(?![\\p{L}])|working days")
    private val weekends = beginnings("σαββατοκυριακ|weekend")
    private val weekday = Regex(
        "(?<![\\p{L}])(?:(δευτερ(?:α|εσ)|monday)|(τριτ(?:η|εσ)|tuesday)|(τεταρτ(?:η|εσ)|wednesday)|(πεμπτ(?:η|εσ)|thursday)|(παρασκευ(?:η|εσ)|friday)|(σαββατ(?:ο|α)|saturday)|(κυριακ(?:η|εσ)|sunday))s?(?![\\p{L}])",
    )
    private val through = Regex("[\\s*]*(?:εωσ|μεχρι|ωσ|to|through|until|till|–|-)(?: (?:και|την|τη|το))*[\\s*]*")

    override val hints = beginnings(
        "ημερολογι|ραντεβου|συναντησ|εκδηλωσ|υποχρεωσ|προγραμμα μου|προγραμμα εχω|τι προγραμμα|προγραμματισμεν|η μερα μου|τη μερα μου|τησ μερασ μου|την ημερα μου|η ημερα μου|" +
            "τησ ημερασ μου|η εβδομαδα μου|την εβδομαδα μου|τησ εβδομαδασ μου|η βδομαδα μου|τη βδομαδα μου|τησ βδομαδασ μου|ο μηνασ μου|τον μηνα μου|του μηνα μου|" +
            "calendar|appointment|meeting|agenda|my schedule|schedule for|my day|my week|my month",
    )

    /**
     * Who asks what they have on a day asks for the calendar without naming it. Not everybody who has
     * something: a headache since yesterday is in no calendar.
     */
    private val having = beginnings(
        "τι εχω|τι εχουμε|τι ειχα|τι ειχαμε|εχω κατι|εχω τιποτα|εχω κανενα|εχω καμια|εχουμε κατι|εχουμε τιποτα|ειχα κατι|εχω ελευθερ|εχω δουλει|" +
            "ειμαι (?:πιο |πολυ |τοσο |λιγοτερο )?(?:ελευθερ|απασχολημεν|κλεισμεν|φορτωμεν|πηγμεν|γεματ)|ποτε εχω|ποτε εχουμε|τι ωρα εχω|τι ωρα εχουμε|" +
            // What somebody did, and does, on a day: as far as a phone knows, what its calendar says.
            "τι εκανα|τι εκαναμε|τι κανω|τι κανουμε|εχω χρονο|εχουμε χρονο|εχω κενο|εχω ωρα|προλαβαινω|προλαβαινουμε|προλαβω|προλαβουμε|ευκαιρω|" +
            "do i have|did i have|do we have|have i got|am i (?:the )?(?:most |more |less |too |very )?(?:free|busy|busiest|booked)|what'?s on|anything on|anything planned|when is my|" +
            "when do i have|what time is my|what did i do|what am i doing|what are we doing",
    )
    private val whenever = beginnings("ποτε|ποια μερα|ποιεσ μερεσ|τι ωρα|ποιεσ ωρεσ|when|what time|which days?(?![\\p{L}])|what days?(?![\\p{L}])")

    /** How often something is, and for how long: counted, and not listed. */
    private val often = beginnings("ποσεσ φορεσ|ποσο συχνα|καθε ποτε|ποσεσ ωρεσ|ποσα ραντεβου|how often|how many times|how many hours|how many appointments|how many meetings")

    /** When there is room: asked about the hours that nothing is in. */
    private val room = beginnings(
        "κενο(?![\\p{L}])|κενα(?![\\p{L}])|ελευθερ|εχω χρονο|εχουμε χρονο|εχω ωρα|προλαβαινω|ευκαιρω|διαθεσιμ|free(?![\\p{L}])|available|spare time|have time|got time|gaps?(?![\\p{L}])",
    )

    /**
     * And when something is to be put in, which goes where there is room: "when shall I put the gym", and whoever asks
     * when to do something, going by the calendar.
     */
    private val putting = beginnings(
        "(?:ποτε|ποια μερα|ποιεσ μερεσ|τι ωρα|ποια ωρα) (?:(?:μπορω|μπορουμε|θα μπορουσα|πρεπει|λεσ|προτεινεισ|συμφερει|ειναι καλυτερα|με βολευει|μασ βολευει) )?να (?:(?:το|τη|την|τον|τα) )?" +
            "(?:βαλω|βαλουμε|κανονισω|κανονισουμε|κλεισω|κλεισουμε|προγραμματισω|προγραμματισουμε|χωρεσω|χωρεσουμε|ορισω|ορισουμε)|" +
            "(?:when|which day|what day|what time) (?:should|shall|can|could|do|would) (?:i|we) (?:schedule|put|fit|plan|book|arrange)|when to (?:schedule|put|fit|plan|book|arrange)",
    )
    private fun placing(flat: String): Boolean = !alarm.containsMatchIn(flat) && !leaving.containsMatchIn(flat) &&
        (putting.containsMatchIn(flat) || basis.containsMatchIn(flat) && whenever.containsMatchIn(flat) && own.containsMatchIn(flat))

    /** What the owner asks about what they are to do themselves: "να φύγω", "should I". */
    private val own = Regex("(?<![\\p{L}])(?:$TO_DO|$SHALL)(?![\\p{L}])")

    /** The same with what it is that they are to do, for whoever wants to know what else a task names. */
    private val doing = Regex("(?<![\\p{L}])(?:$TO_DO|(?:$SHALL)(?: \\p{L}+)?)(?![\\p{L}])")

    /**
     * Whether [task] asks about the owner's own time and names something that is coming up in the calendar, and nothing
     * else: "what time shall I leave to make it to the dentist", when a dentist is. Whatever they are to do, what the
     * calendar has of that name is the answer, and nobody makes a sentence of it: a small model that was asked answered
     * "leave at 10:30" for what begins at 10:30, and "study on Tuesday from 17:00" for the lesson that is then. When to
     * put oil in the car is not said by the day on which the car goes to its test.
     */
    private fun anchored(task: String, flat: String): Boolean = whenever.containsMatchIn(flat) && own.containsMatchIn(flat) && open() &&
        left(task, *Pondering.words, doing).filter { it.length >= 4 }.let { asked -> asked.isNotEmpty() && diary.coming().let { titles -> asked.all { word -> titles.any { Names.about(word, it) } } } }

    /** Who asks when to leave for something. The calendar knows when it begins, and that the way there is not known here is said with it. */
    private val leaving = beginnings("να φυγω|να φυγουμε|να ξεκινησω|να ξεκινησουμε|should i leave|shall i leave|do i leave|do i need to leave|do i have to leave|should i set off|should we leave")

    /** One day against another, or what is usual: read off what comes again, and not off a list. */
    private val against = beginnings(
        "πιο (?:φορτωμεν|γεματ|αδει|ελευθερ|απασχολημεν|πηγμεν|πολλ|λιγ)|τα περισσοτερα|τισ περισσοτερεσ|τα λιγοτερα|τισ λιγοτερεσ|" +
            "busiest|fullest|emptiest|freest|most (?:free|busy|booked|appointments|meetings|events|things)|least (?:free|busy|booked)|the most|the least|the fewest",
    )
    private val alarm = beginnings("ξυπνητηρι|alarm")

    /**
     * Who asks what to look out for in their days. A list of hours does not say that by itself, and a small model that
     * is asked writes the list once more. What there is to look out for in a calendar is what falls on top of
     * something else, and that is counted.
     */
    private val watching = beginnings(
        "τι να προσεξ|τι πρεπει να προσεξ|τι θα πρεπει να προσεξ|κατι να προσεξ|να προσεξ|πεφτουν μαζι|πεφτει πανω|συμπιπτ|επικαλυπτ|" +
            "what should i watch out for|what should i look out for|anything to watch out for|anything to look out for|watch out for|watch out|look out for|overlap|clash",
    )

    /** Whether a task, read [flat], asks that and nothing else to be made of the calendar. */
    private fun watched(flat: String): Boolean = watching.containsMatchIn(flat) && !pondering(watching.replace(flat, " "))

    /**
     * Who asks for the rules of their days, for a habit or a pattern, asks for what comes again in the calendar: on which
     * days of the week, and at what time. That is counted, and said as it was counted. A small model that was told of a gym
     * on Mondays, Wednesdays and Fridays put it on Tuesdays in one answer out of two.
     */
    private val ruling = Regex("(?<![\\p{L}])(?:κανον(?:εσ|α|ασ|ων)(?![\\p{L}])|rules?(?![\\p{L}])|(?:μοτιβ|συνηθει|επαναλαμβαν|pattern|habit|recurr)\\p{L}*)")

    /** The habits of whoever asks are in their calendar, as far as a phone knows of any. */
    private val habits = beginnings("συνηθειεσ (?:εχω|μου)|συνηθειων μου|my (?:\\p{L}+ )?habits|habits (?:do i have|have i got)")

    /** And a summary of a stretch of days is what there is in it, counted as well. */
    private val summing = Regex("(?<![\\p{L}])(?:συνοψ|περιληψ|summar|overview|recap)\\p{L}*")
    private val finding = beginnings(
        "βλεπεισ|παρατηρεισ|εντοπισ|ακολουθ|προκυπτ|βγαινουν|ισχυ|do you see|do you notice|can you see|spot|extract|infer|deduce|derive|follow|go by|goes by",
    )

    /** Whether a task, read [flat], asks for that and for nothing else to be made of the calendar: no advice, and no opinion. */
    private fun counts(flat: String): Boolean {
        if (!ruling.containsMatchIn(flat) && !summing.containsMatchIn(flat)) return false
        val rest = listOf(ruling, summing, finding).fold(flat) { text, words -> words.replace(text, " . ") }
        return !pondering(rest) && left(flat, *Pondering.words, finding, ruling).isEmpty()
    }

    /** What is named only to say when, or what not: "after the gym", "besides the dentist". */
    private val beside = beginnings("μετα|πριν|αναμεσα|μεταξυ|εκτοσ|αλλο(?![\\p{L}])|αλλη(?![\\p{L}])|αλλα(?![\\p{L}])|after|before|between|besides|except|apart from|other than|else")

    /** The one thing that comes next, and not all that is coming. */
    private val next = beginnings("επομενο(?![\\p{L}])|επομενη (?:συναντηση|υποχρεωση|εκδηλωση)(?![\\p{L}])|next (?:appointment|meeting|event|thing)(?![\\p{L}])|what'?s next|what is next")

    private val myDay = beginnings("η μερα μου|τη μερα μου|τησ μερασ μου|την ημερα μου|η ημερα μου|τησ ημερασ μου|my day")
    private val myWeek = beginnings("η εβδομαδα μου|την εβδομαδα μου|τησ εβδομαδασ μου|η βδομαδα μου|τη βδομαδα μου|τησ βδομαδασ μου|my week")
    private val myMonth = beginnings("ο μηνασ μου|τον μηνα μου|του μηνα μου|my month")

    /** A plan of days: of the owner when it stands with days, and otherwise of a cinema as well. */
    private val plan = beginnings("προγραμμα|schedule|timetable|routine|ρουτινα")

    override val terms get() = listOf(having, whenever, was, often, room, against, watching, Days.vocabulary, more)
    private val more = beginnings(
        "$SHORTLY|κανονισ|προγραμμα|ελευθερ|απασχολημεν|κλεισμεν|να κανω|να παω|πωσ ειναι|πωσ παει|πωσ μοιαζει|γενικα|συνολ|εκανα|εκαναμε|κανω|κανουμε|πηγα|πηγαμε|παω|παμε|" +
            "planned|scheduled|coming up|free|busy|booked|to do|going on|schedule|routine|ρουτινα|how is|how does|how's|look like|looks like|looking|" +
            "in total|overall|did i|do i|have i|spend|spent|go to|went to|φορτωμεν|πηγμεν|γεματ|αδει|πιο(?![\\p{L}])|πολλ|λιγ",
    )

    /**
     * What is compared, or summed up, is made of a stretch of days as much as rules are. But which day is the fullest
     * needs nobody to make anything of it: the days against each other say that.
     */
    override fun weighs(flat: String): Boolean = pondering(flat) && !watched(flat) && !counts(flat) || against.containsMatchIn(flat) && !whenever.containsMatchIn(flat)

    override val daily get() = true

    private fun today(): LocalDate = clock().atZone(zone()).toLocalDate()

    /** A stretch of days is one thing to it, in whatever words: "of the last three weeks". */
    override fun apart(flat: String): List<IntRange> = Days.placed(flat, today(), past = true).map { it.range }

    override fun fits(task: String): Boolean {
        val flat = flat(task)
        if (general(flat)) return false
        // Which calendar the Maya had is no question about this one.
        if (hints.containsMatchIn(flat)) return mine(flat) || loose(task)
        // What rings in the morning is with the clock of the phone.
        if (alarm.containsMatchIn(flat)) return false
        // "The schedules of the last three weeks": whose they are goes without saying, where they have days and nothing else.
        if (plan.containsMatchIn(flat) && Days.find(task, today(), past = true) != null && (mine(flat) || left(task, *Pondering.words).isEmpty())) return true
        // "When is the dentist?", when a dentist is in it. And nothing that is not: when a composer was born is not.
        // And "how often did I go to the gym": counted, where a gym is in it.
        if ((whenever.containsMatchIn(flat) || often.containsMatchIn(flat)) && open()) {
            val asked = left(task)
            if (asked.isNotEmpty() && diary.coming().let { titles -> asked.all { word -> titles.any { Names.about(word, it) } } }) return true
        }
        if (anchored(task, flat)) return true
        if (habits.containsMatchIn(flat) && counts(flat)) return true
        return having.containsMatchIn(flat) &&
            (whenever.containsMatchIn(flat) || room.containsMatchIn(flat) || Days.hours(task) != null || Days.find(task, today(), past = was.containsMatchIn(flat)) != null)
    }

    /** Also with words in it that name what is in the calendar: when the dentist is, and not when the banks open. */
    override suspend fun certain(task: String): Boolean {
        val flat = flat(task)
        // What is the most of something is read off the calendar by a model, and not said by a list. Unless it is a day:
        // which one is the fullest is said by the days against each other, see [digest].
        if (against.containsMatchIn(flat) && !whenever.containsMatchIn(flat)) return false
        if (counts(flat)) return true
        // Where something is to be put is said by the hours that are free, whatever it is that is to be put there.
        if (placing(flat) && loose(task, *Pondering.words, own)) return true
        val made = pondering(flat) && !watched(flat)
        // A question about the owner's time that names something of the calendar: what the calendar has of that name.
        if (!made && anchored(task, flat)) return true
        // And when there is room is said by the hours that nothing is in, whatever the room is for: coffee, or studying.
        if (room.containsMatchIn(flat) && !made && loose(task)) return true
        val asked = left(task)
        return asked.isEmpty() || open() && listed(asked, having.containsMatchIn(flat))
    }

    /** Whether each of the words [asked] is in the name of something in the calendar, or, for whoever asks what they [have] there, in where it is. */
    private fun listed(asked: List<String>, have: Boolean): Boolean =
        (diary.coming() + if (have) diary.places() else emptyList()).let { names -> asked.all { word -> names.any { Names.about(word, it) } } }

    /** What is to be made of the calendar may name what is in it as well: how often the gym was. */
    override suspend fun wanted(task: String): Boolean {
        val asked = left(task, *Pondering.words)
        if (asked.isEmpty()) return true
        return open() && diary.coming().let { titles -> asked.all { word -> titles.any { Names.about(word, it) } } }
    }

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val zone = zone()
        val now = clock().atZone(zone)
        val today = now.toLocalDate()
        val flat = flat(input)
        val part = Days.hours(input)
        val counted = often.containsMatchIn(flat)
        // "My week" is this one, and "my day" is today.
        val span = Days.find(input, today, past = was.containsMatchIn(flat)) ?: when {
            myDay.containsMatchIn(flat) -> Days.Span(today, today)
            myWeek.containsMatchIn(flat) -> today.minusDays(today.dayOfWeek.value - 1L).let { Days.Span(it, it.plusDays(6)) }
            myMonth.containsMatchIn(flat) -> Days.Span(today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()))
            // "In the evening" is that of today. Asked when it is over, the one that comes, unless it is asked what was.
            part != null && !counted && !weighs(flat) && !counts(flat) && !whenever.containsMatchIn(flat) ->
                today.plusDays(if (now.hour >= part.to && !was.containsMatchIn(flat)) 1 else 0).let { Days.Span(it, it) }
            else -> null
        }
        fun start(day: LocalDate) = day.atStartOfDay(zone).toInstant()

        // When there is room is told by the hours that nothing is in: of the day that was named, or of the days from now on.
        if ((room.containsMatchIn(flat) || placing(flat)) && !counted && span?.to?.isBefore(today) != true) {
            val from = maxOf(span?.from ?: today, today)
            val stretch = Days.Span(from, minOf(span?.to ?: today.plusDays(ROOM_DAYS - 1L), from.plusDays(ROOM_DAYS - 1L)))
            val events = diary.events(start(stretch.from), start(stretch.to.plusDays(1)))
            // A day with nothing in it is free, and that is said as it always was.
            if (events.isNotEmpty() || !stretch.single) return room(events, stretch, part, now, greek)
        }

        // What is to be made of the calendar, like the rules of a week, is made of a stretch of it: the one that the task
        // names, or the weeks around today. Told by what comes again and again, which a list of a hundred lines does not show.
        if ((weighs(flat) || counts(flat) || counted || against.containsMatchIn(flat)) && span?.single != true) {
            val stretch = span ?: Days.Span(today.minusDays(LOOKS_BACK), today.plusDays(LOOKS_ON))
            val events = diary.events(start(stretch.from), start(stretch.to.plusDays(1)))
            if (counts(flat) && ruling.containsMatchIn(flat)) {
                // The habits of the mornings are those of the mornings.
                val meant = if (part == null) events else events.filter { !it.allDay && local(it, zone).second.hour in part.from until part.to }
                return rules(meant, stretch, zone, today, greek)
            }
            // Of what the task names, where it names something that is in there: how often the gym was.
            val asked = left(input, *Pondering.words)
            val meant = events.filter { event -> asked.any { Names.about(it, event.title) } }
            val days = meant.isEmpty() && against.containsMatchIn(flat) && whenever.containsMatchIn(flat)
            return digest(meant.ifEmpty { events }, stretch, zone, today, greek, whole = meant.isEmpty(), compared = days)
        }

        if (span == null) {
            // No day named. Then it is about what comes next, or about when something is that the task names.
            val ahead = diary.events(now.toInstant(), start(today.plusDays(LOOKS_AHEAD)))
            val words = if (whenever.containsMatchIn(flat)) words(input) else emptyList()
            fun named(events: List<Event>) = events.filter { event -> flat(event.title + " " + event.place).let { text -> words.any { it in text } } }
            val meant = named(ahead)
            if (meant.isEmpty() && words.isNotEmpty()) {
                // Nothing of that name is coming. Then the last one that was is the answer, said as what it is.
                val last = named(diary.events(start(today.minusDays(LOOKS_BACK)), now.toInstant())).takeLast(3)
                if (last.isNotEmpty()) {
                    return say(greek, "Nothing like that is coming up in the calendar. The latest:", "Δεν έρχεται κάτι τέτοιο στο ημερολόγιο. Το πιο πρόσφατο:") + "\n" +
                        last.joinToString("\n") { "- ${Days.day(local(it, zone).first, greek, today)}, ${line(it, zone, greek)}" }
                }
            }
            // Whoever asks for the next one is told that, and not all that comes after it: what has not begun yet, and of what
            // takes a whole day only where there is nothing else.
            if (next.containsMatchIn(flat) && (meant.isNotEmpty() || words.isEmpty())) {
                val coming = meant.ifEmpty { ahead }.filter { !it.from.isBefore(now.toInstant()) }
                (coming.filter { !it.allDay }.ifEmpty { coming }).minByOrNull { it.from }?.let { first ->
                    return say(greek, "Next in the calendar", "Το επόμενο στο ημερολόγιο") + ":\n- ${Days.day(local(first, zone).first, greek, today)}, ${line(first, zone, greek)}"
                }
            }
            val listed = meant.ifEmpty { ahead }.take(if (meant.isEmpty()) 6 else MOST)
            if (listed.isEmpty()) {
                return aside(greek, "Nothing is in the calendar for the next $LOOKS_AHEAD days.", "Δεν υπάρχει τίποτα στο ημερολόγιο για τις επόμενες $LOOKS_AHEAD μέρες.")
            }
            val head = if (meant.isNotEmpty()) say(greek, "In the calendar", "Στο ημερολόγιο") else say(greek, "Next in the calendar", "Τα επόμενα στο ημερολόγιο")
            // For whoever asks when to leave for it: how long it is until it begins, and that the way there is not known here.
            val leave = meant.firstOrNull()?.takeIf { leaving.containsMatchIn(flat) && !it.allDay }?.let { first ->
                val until = Duration.between(now.toInstant(), first.from).toMinutes().toInt()
                "\n" + (if (until in 1 until 24 * 60) say(greek, "It begins in ${Spans.told(until, false)}. ", "Αρχίζει σε ${Spans.told(until, true)}. ") else "") +
                    say(greek, "How long the way there takes is not known here: leave that much earlier.", "Πόση ώρα θέλει ο δρόμος ως εκεί δεν είναι γνωστό εδώ: φύγε τόσο νωρίτερα.")
            }.orEmpty()
            return "$head:\n" + listed.joinToString("\n") { "- ${Days.day(local(it, zone).first, greek, today)}, ${line(it, zone, greek)}" } + leave +
                if (watching.containsMatchIn(flat)) "\n" + clashes(listed, zone, today, greek, dated = true) else ""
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
        if (events.isEmpty()) return aside(greek, "Nothing is in the calendar for $named$time.", "Δεν υπάρχει τίποτα στο ημερολόγιο για $named$time.")
        // Of what the task names, where it names something that is in the calendar: "with Maria", "at the office". Not where it
        // only stands for a time: what is after the gym is not the gym.
        val asked = if (beside.containsMatchIn(flat) || watching.containsMatchIn(flat)) emptyList() else left(input)
        val meant = events.filter { event -> asked.any { Names.about(it, event.title) || Names.about(it, event.place) } }
        var lead = ""
        if (meant.isNotEmpty()) events = meant
        // And where it is in there on other days and not on this one, that is the answer, and what there is follows it.
        else if (asked.isNotEmpty() && listed(asked, have = true)) {
            lead = say(greek, "Nothing like that is in the calendar for $named$time. What there is:", "Κάτι τέτοιο δεν υπάρχει στο ημερολόγιο για $named$time. Αυτά υπάρχουν:") + "\n"
        }
        // For whoever asks what to look out for: what falls on top of something else, among all of it.
        val clashing = if (watching.containsMatchIn(flat)) "\n" + clashes(events, zone, today, greek, dated = !span.single) else ""
        val head = lead.ifEmpty { named.replaceFirstChar { it.uppercase() } + time + ":\n" }
        if (!span.single && events.size > MOST) return lead.ifEmpty { named.replaceFirstChar { it.uppercase() } + " (${events.size}):\n" } + byDay(events, span, zone, today, greek) + clashing
        val lines = events.take(MOST).joinToString("\n") { event ->
            "- " + (if (span.single) "" else Days.day(maxOf(local(event, zone).first, span.from), greek, today) + ", ") + line(event, zone, greek)
        }
        val more = (events.size - MOST).takeIf { it > 0 }?.let { "\n" + say(greek, "And $it more.", "Και $it ακόμη.") }.orEmpty()
        return head + lines + more + clashing
    }

    /**
     * What among [events] is at the same time as something else, each two with the time that they share, and with
     * their day where they are [dated]. What takes a whole day, like a birthday, is in the way of nothing.
     */
    private fun clashes(events: List<Event>, zone: ZoneId, today: LocalDate, greek: Boolean, dated: Boolean): String {
        val timed = events.filter { !it.allDay && it.to.isAfter(it.from) }.sortedBy { it.from }
        val shared = ArrayList<String>()
        for (first in timed.indices) {
            for (second in first + 1 until timed.size) {
                // In the order in which they begin: what begins after this one is over, and all that follows it, is clear of it.
                if (!timed[second].from.isBefore(timed[first].to)) break
                val from = timed[second].from.atZone(zone)
                val to = minOf(timed[first].to, timed[second].to).atZone(zone)
                fun title(event: Event) = clipped(event.title.trim().ifEmpty { say(greek, "(no title)", "(χωρίς τίτλο)") }, 40)
                shared += "- " + (if (dated) Days.day(from.toLocalDate(), greek, today) + ", " else "") + Days.hour(from.toLocalTime()) + "–" + Days.hour(to.toLocalTime()) + ": " +
                    title(timed[first]) + say(greek, " and ", " και ") + title(timed[second])
            }
        }
        if (shared.isEmpty()) return say(greek, "Nothing in it is at the same time as something else.", "Τίποτα δεν πέφτει πάνω σε κάτι άλλο.")
        val more = (shared.size - CLASHES).takeIf { it > 0 }?.let { "\n" + say(greek, "And $it more.", "Και $it ακόμη.") }.orEmpty()
        return say(greek, "Look out, these are at the same time:", "Πρόσεξε, πέφτουν την ίδια ώρα:") + "\n" + shared.take(CLASHES).joinToString("\n") + more
    }

    /**
     * Many days with much in them, a line for each day: all of a week fits so, where a line for each thing stops in
     * the middle of it. Of a stretch that is over, the days nearest to today.
     */
    private fun byDay(events: List<Event>, span: Days.Span, zone: ZoneId, today: LocalDate, greek: Boolean): String {
        val days = events.groupBy { maxOf(local(it, zone).first, span.from) }.toSortedMap().entries.toList()
        val over = !span.to.isAfter(today)
        val shown = if (over) days.takeLast(MOST_DAYS) else days.take(MOST_DAYS)
        val lines = shown.joinToString("\n") { (day, theirs) ->
            "- ${Days.day(day, greek, today)}: " + theirs.joinToString(" · ") { event ->
                val title = clipped(event.title.trim().ifEmpty { say(greek, "(no title)", "(χωρίς τίτλο)") }, 40)
                if (event.allDay) say(greek, "all day ", "όλη μέρα ") + title else span(event, zone) + " " + title
            }
        }
        val left = days.size - shown.size
        if (left <= 0) return lines
        val rest = (days - shown.toSet()).sumOf { it.value.size }
        return lines + "\n" + if (over) {
            say(greek, "And ${Days.count(left.toLong(), false)} before these, with $rest more.", "Και ${Days.count(left.toLong(), true)} πριν από αυτές, με $rest ακόμη.")
        } else {
            say(greek, "And ${Days.count(left.toLong(), false)} after these, with $rest more.", "Και ${Days.count(left.toLong(), true)} μετά από αυτές, με $rest ακόμη.")
        }
    }

    /** From when until when something is, on the day that it begins. */
    private fun span(event: Event, zone: ZoneId): String {
        val from = event.from.atZone(zone)
        val to = event.to.atZone(zone)
        return Days.hour(from.toLocalTime()) + if (to.isAfter(from) && to.toLocalDate() == from.toLocalDate()) "–" + Days.hour(to.toLocalTime()) else ""
    }

    /**
     * The hours of a [stretch] that nothing is in, day by day: between eight and ten at night, or in the [part] of
     * the day that was asked about, and today from now on. What takes a whole day, like a birthday, fills no hour.
     */
    private fun room(events: List<Event>, stretch: Days.Span, part: Days.Hours?, now: ZonedDateTime, greek: Boolean): String {
        val zone = now.zone
        val today = now.toLocalDate()
        // The part of the day that was asked about, as far as people are up in it: nobody has coffee at five.
        val opens = part?.from?.coerceIn(DAY_FROM, DAY_TO - 1) ?: DAY_FROM
        val closes = part?.to?.coerceIn(opens + 1, DAY_TO) ?: DAY_TO
        fun hour(minute: Int) = "%02d:%02d".format(minute / 60, minute % 60)
        val window = say(greek, "between ${hour(opens * 60)} and ${hour(closes * 60)}", "από ${hour(opens * 60)} έως ${hour(closes * 60)}")

        fun free(day: LocalDate): Pair<List<String>, List<Event>> {
            val midnight = day.atStartOfDay(zone)
            val theirs = events.filter { !it.allDay && it.from.isBefore(midnight.plusDays(1).toInstant()) && it.to.isAfter(midnight.toInstant()) }
            // In minutes of the day. Today begins at the next quarter of an hour.
            var from = opens * 60
            if (day == today) from = maxOf(from, (now.hour * 60 + now.minute + 14) / 15 * 15)
            val until = closes * 60
            val busy = theirs.map { event ->
                val begins = if (event.from.isBefore(midnight.toInstant())) 0 else event.from.atZone(zone).let { it.hour * 60 + it.minute }
                val ends = if (!event.to.isBefore(midnight.plusDays(1).toInstant())) 24 * 60 else event.to.atZone(zone).let { it.hour * 60 + it.minute }
                begins to ends
            }.sortedBy { it.first }
            val gaps = ArrayList<String>()
            var at = from
            for ((begins, ends) in busy) {
                if (begins - at >= SHORTEST && begins <= until) gaps += hour(at) + "–" + hour(begins)
                at = maxOf(at, ends)
            }
            if (until - at >= SHORTEST) gaps += hour(at) + "–" + hour(until)
            return gaps to events.filter { it.allDay && local(it, zone).first == day }
        }

        fun told(day: LocalDate): String {
            val (gaps, whole) = free(day)
            val also = whole.takeIf { it.isNotEmpty() }?.joinToString(", ", " (" + say(greek, "all day: ", "όλη μέρα: "), ")") { clipped(it.title.trim(), 40) }.orEmpty()
            return gaps.joinToString(", ").ifEmpty { say(greek, "none", "καμία") } + also
        }

        if (stretch.single) {
            // The day as it is, and under it the hours that are left of it.
            val day = stretch.from
            val midnight = day.atStartOfDay(zone)
            // Whatever reaches into the part of the day that was asked about, also what began before it.
            val theirs = events.filter { event ->
                event.allDay || part == null || event.from.isBefore(midnight.plusHours(part.to.toLong()).toInstant()) && event.to.isAfter(midnight.plusHours(part.from.toLong()).toInstant())
            }
            val named = Days.told(day, today, greek) + (part?.let { " " + say(greek, it.english, it.greek) }.orEmpty())
            if (theirs.isEmpty()) return aside(greek, "Nothing is in the calendar for $named.", "Δεν υπάρχει τίποτα στο ημερολόγιο για $named.")
            return named.replaceFirstChar { it.uppercase() } + ":\n" + theirs.take(MOST).joinToString("\n") { "- " + line(it, zone, greek) } + "\n" +
                say(greek, "Free hours $window: ", "Ελεύθερες ώρες $window: ") + free(day).first.joinToString(", ").ifEmpty { say(greek, "none", "καμία") } + "."
        }
        val named = say(
            greek, "${Days.day(stretch.from, false, today)} to ${Days.day(stretch.to, false, today)}", "${Days.day(stretch.from, true, today)} έως ${Days.day(stretch.to, true, today)}",
        )
        val head = say(greek, "Free hours $window, $named:", "Ελεύθερες ώρες $window, $named:")
        return head + "\n" + generateSequence(stretch.from) { it.plusDays(1) }.takeWhile { !it.isAfter(stretch.to) }.joinToString("\n") { "- ${Days.day(it, greek, today)}: ${told(it)}" }
    }

    private fun local(event: Event, zone: ZoneId) = event.from.atZone(zone).let { it.toLocalDate() to it.toLocalTime() }

    /** What a [stretch] of the calendar is made of: what comes again, on which days of the week and at what time, and what came once. */
    private fun digest(events: List<Event>, stretch: Days.Span, zone: ZoneId, today: LocalDate, greek: Boolean, whole: Boolean = true, compared: Boolean = false): String {
        val named = named(stretch, today, greek)
        val kept = within(events, stretch, zone)
        if (kept.isEmpty()) return nothing(named, greek)
        val days = kept.map { it.second }.distinct().size
        val head = say(
            greek,
            "Calendar, $named (${Days.count(stretch.days, false)}): ${kept.size} ${if (kept.size == 1) "entry" else "entries"} on ${Days.count(days.toLong(), false)}.",
            "Ημερολόγιο, $named (${Days.count(stretch.days, true)}): ${kept.size} ${if (kept.size == 1) "καταχώριση" else "καταχωρίσεις"} σε ${Days.count(days.toLong(), true)}.",
        )
        if (compared) return head + "\n" + against(kept.map { it.second }, stretch, today, greek)
        val (again, once) = alike(kept).partition { it.size >= 2 }
        val lines = ArrayList<String>()
        if (again.isNotEmpty()) {
            lines += say(greek, "What comes again:", "Τι επαναλαμβάνεται:")
            again.take(MOST_AGAIN).forEach { group ->
                val title = title(group.first().first, greek)
                val on = group.map { it.second.dayOfWeek.value }.toSortedSet()
                val usual = group.groupingBy { hours(it.first, zone, greek) }.eachCount().maxByOrNull { it.value }!!
                val time = when {
                    usual.value == group.size -> say(greek, "always ${usual.key}", "πάντα ${usual.key}")
                    usual.value * 2 >= group.size -> say(greek, "mostly ${usual.key}", "συνήθως ${usual.key}")
                    else -> say(greek, "at changing hours", "σε ώρες που αλλάζουν")
                }
                // How long all of them took together, for whoever counts their hours. The days and the hour come first: they
                // are the rule, and a small model that reads "22 times" first writes that it is 22 times a week.
                val minutes = group.sumOf { (event, _) -> if (event.allDay) 0L else Duration.between(event.from, event.to).toMinutes().coerceAtLeast(0) }
                val long = if (minutes < 60) "" else ", " + Facts.written(minutes / 60.0, greek, 1) + " " + say(greek, if (minutes == 60L) "hour" else "hours", if (minutes == 60L) "ώρα" else "ώρες")
                lines += "- $title: ${weekdays(on, greek)}, $time (${group.size} " + say(greek, "times", "φορές") + long + say(greek, " in all)", " συνολικά)")
            }
            (again.size - MOST_AGAIN).takeIf { it > 0 }?.let { lines += say(greek, "And $it more that come again.", "Και $it ακόμη που επαναλαμβάνονται.") }
        }
        if (once.isNotEmpty()) {
            lines += say(greek, "Once:", "Μία φορά:")
            once.take(MOST_ONCE).forEach { (single) ->
                lines += "- ${title(single.first, greek)}: ${Days.day(single.second, greek, today)}, ${hours(single.first, zone, greek)}"
            }
            (once.size - MOST_ONCE).takeIf { it > 0 }?.let { lines += say(greek, "And $it more that came once.", "Και $it ακόμη που ήταν μία φορά.") }
        }
        if (whole) fullest(kept, stretch, greek)?.let { lines += it }
        return head + "\n" + lines.joinToString("\n")
    }

    private fun named(stretch: Days.Span, today: LocalDate, greek: Boolean): String = say(
        greek, "${Days.day(stretch.from, false, today)} to ${Days.day(stretch.to, false, today)}", "${Days.day(stretch.from, true, today)} έως ${Days.day(stretch.to, true, today)}",
    )

    private fun nothing(named: String, greek: Boolean): String = aside(greek, "Nothing is in the calendar for $named.", "Δεν υπάρχει τίποτα στο ημερολόγιο για $named.")

    /** The [events] of a [stretch], each with its day. What began before the stretch is counted on its first day. */
    private fun within(events: List<Event>, stretch: Days.Span, zone: ZoneId): List<Pair<Event, LocalDate>> =
        events.map { it to maxOf(local(it, zone).first, stretch.from) }.filter { !it.second.isAfter(stretch.to) }

    /** What has the same name, together: what there is most of first. */
    private fun alike(kept: List<Pair<Event, LocalDate>>): List<List<Pair<Event, LocalDate>>> =
        kept.groupBy { flat(it.first.title.trim()) }.values.sortedWith(compareByDescending<List<Pair<Event, LocalDate>>> { it.size }.thenBy { it.first().first.from })

    private fun title(event: Event, greek: Boolean): String = clipped(event.title.trim().ifEmpty { say(greek, "(no title)", "(χωρίς τίτλο)") }, 60)

    private fun hours(event: Event, zone: ZoneId, greek: Boolean): String = if (event.allDay) say(greek, "all day", "όλη μέρα") else {
        val from = event.from.atZone(zone)
        val to = event.to.atZone(zone)
        Days.hour(from.toLocalTime()) + if (to.isAfter(from) && to.toLocalDate() == from.toLocalDate()) "–" + Days.hour(to.toLocalTime()) else ""
    }

    /** How often a day of the week is in a [stretch]. */
    private fun times(weekday: Int, stretch: Days.Span): Int = (0 until stretch.days).count { stretch.from.plusDays(it).dayOfWeek.value == weekday }

    /** How full the days of the week are, for whoever wants to see when there is room. Only where the [stretch] has every one of them twice. */
    private fun fullest(kept: List<Pair<Event, LocalDate>>, stretch: Days.Span, greek: Boolean): String? {
        if (stretch.days < 14) return null
        val each = (1..7).map { weekday -> weekday to kept.count { it.second.dayOfWeek.value == weekday }.toDouble() / times(weekday, stretch) }
        val full = each.maxByOrNull { it.second }!!
        val empty = each.minByOrNull { it.second }!!
        if (full.second - empty.second < 1) return null
        fun day(weekday: Int) = (if (greek) WEEK_GREEK else WEEK)[weekday - 1]
        fun mean(value: Double) = Facts.written(value, greek, 1)
        val one = mean(full.second) == "1"
        return say(
            greek,
            "Fullest day of the week: ${day(full.first)}, with ${mean(full.second)} ${if (one) "entry" else "entries"} on average. Emptiest: ${day(empty.first)}, with ${mean(empty.second)}.",
            "Πιο γεμάτη μέρα της εβδομάδας: ${day(full.first)}, με ${mean(full.second)} ${if (one) "καταχώριση" else "καταχωρίσεις"} κατά μέσο όρο. Πιο άδεια: ${day(empty.first)}, με ${mean(empty.second)}.",
        )
    }

    /**
     * The rules that a [stretch] of the calendar goes by: what is on the same days of the week, and at what time. It is
     * counted, so that "every Monday" is every Monday that there was, and of what was on most of them the number is said.
     */
    private fun rules(events: List<Event>, stretch: Days.Span, zone: ZoneId, today: LocalDate, greek: Boolean): String {
        val named = named(stretch, today, greek)
        val kept = within(events, stretch, zone)
        if (kept.isEmpty()) return nothing(named, greek)
        val long = stretch.days >= 14
        val (again, once) = alike(kept).partition { it.size >= 2 }
        val steady = ArrayList<String>()
        val loose = ArrayList<String>()
        fun often(count: Int) = say(greek, "$count ${if (count == 1) "time" else "times"}", "$count ${if (count == 1) "φορά" else "φορές"}")
        for (group in again) {
            val title = title(group.first().first, greek)
            val dates = group.map { it.second }.distinct()
            // The days of the week that it is on more often than not.
            val on = dates.groupingBy { it.dayOfWeek.value }.eachCount().filter { (weekday, count) -> count * 2 > times(weekday, stretch) }.toSortedMap()
            if (on.isEmpty()) {
                loose += "$title (${often(group.size)})"
                continue
            }
            val hit = on.values.sum()
            val chances = on.keys.sumOf { times(it, stretch) }
            val usual = group.groupingBy { hours(it.first, zone, greek) }.eachCount().maxByOrNull { it.value }!!
            val time = when {
                usual.value == group.size -> usual.key
                usual.value * 2 >= group.size -> say(greek, "mostly ", "συνήθως ") + usual.key
                else -> say(greek, "at changing hours", "σε ώρες που αλλάζουν")
            }
            val days = regular(on.keys, every = long && hit == chances, mostly = hit < chances, greek) +
                (if (hit < chances) say(greek, " ($hit of $chances)", " ($hit από τις $chances)") else "")
            val besides = (dates.size - hit).takeIf { it > 0 }?.let { say(greek, ", and ${often(it)} on another day", ", και ${often(it)} άλλη μέρα") }.orEmpty()
            steady += "${days.replaceFirstChar { it.uppercase() }}, $time: $title$besides"
        }
        val lines = ArrayList<String>()
        lines += if (steady.isEmpty()) {
            say(greek, "No rule shows in the calendar, $named: nothing is on the same day every week.", "Στο ημερολόγιο δεν φαίνεται κανένας κανόνας, $named: τίποτα δεν είναι σταθερά την ίδια μέρα.")
        } else {
            say(greek, "The rules of your schedule, as the calendar has them, $named:", "Οι κανόνες του προγράμματός σου, όπως βγαίνουν από το ημερολόγιο, $named:")
        }
        steady.take(MOST_AGAIN).forEachIndexed { index, rule -> lines += "${index + 1}. $rule" }
        (steady.size - MOST_AGAIN).takeIf { it > 0 }?.let { lines += say(greek, "And $it more.", "Και $it ακόμη.") }
        fun told(all: List<String>, most: Int) = all.take(most).joinToString(", ") + (if (all.size > most) say(greek, " and ${all.size - most} more", " και ${all.size - most} ακόμη") else "") + "."
        if (loose.isNotEmpty()) lines += say(greek, "Again, but on no steady day: ", "Επαναλαμβάνονται χωρίς σταθερή μέρα: ") + told(loose, MOST_ONCE)
        if (once.isNotEmpty()) lines += say(greek, "Only once: ", "Μόνο μία φορά: ") + told(once.map { (single) -> "${title(single.first, greek)} (${Days.day(single.second, greek, today)})" }, MOST_ONCE)
        fullest(kept, stretch, greek)?.let { lines += it }
        if (!long) {
            lines += say(
                greek,
                "That is from ${Days.count(stretch.days, false)} only. For rules that hold, ask me about the last 4 weeks.",
                "Είναι μόνο από ${Days.count(stretch.days, true)}. Για πιο σίγουρους κανόνες, ζήτησέ μου τις τελευταίες 4 εβδομάδες.",
            )
        }
        return lines.joinToString("\n")
    }

    /** Days of the week as a rule names them: every one of them, most of them, or, of a stretch too short to say, the days alone. */
    private fun regular(on: Set<Int>, every: Boolean, mostly: Boolean, greek: Boolean): String {
        fun joined(names: List<String>) = if (names.size == 1) names[0] else names.dropLast(1).joinToString(", ") + say(greek, " and ", " και ") + names.last()
        return when {
            on.size == 7 -> if (mostly) say(greek, "almost every day", "σχεδόν κάθε μέρα") else say(greek, "every day", "κάθε μέρα")
            on == setOf(1, 2, 3, 4, 5) -> when {
                every -> say(greek, "every day from Monday to Friday", "κάθε μέρα από Δευτέρα έως Παρασκευή")
                mostly -> say(greek, "mostly from Monday to Friday", "συνήθως από Δευτέρα έως Παρασκευή")
                else -> say(greek, "Monday to Friday", "Δευτέρα έως Παρασκευή")
            }
            on == setOf(6, 7) -> when {
                every -> say(greek, "every weekend", "κάθε Σαββατοκύριακο")
                mostly -> say(greek, "mostly at weekends", "συνήθως τα Σαββατοκύριακα")
                else -> say(greek, "Saturday and Sunday", "Σάββατο και Κυριακή")
            }
            else -> joined(on.map { (if (greek) WEEK_GREEK else WEEK)[it - 1] }).let { names ->
                when {
                    every -> say(greek, "every ", "κάθε ") + names
                    mostly -> say(greek, "mostly on ", "συνήθως ") + names
                    else -> names
                }
            }
        }
    }

    /**
     * The days of a [stretch] against each other, by how much is [on] each: for whoever asks which one is the fullest.
     * The days of the week, where the stretch has each of them twice, and otherwise its days one by one.
     */
    private fun against(on: List<LocalDate>, stretch: Days.Span, today: LocalDate, greek: Boolean): String {
        fun entries(count: String) = say(greek, if (count == "1") "entry" else "entries", if (count == "1") "καταχώριση" else "καταχωρίσεις")
        if (stretch.days < 14) {
            val each = (0 until stretch.days).map { stretch.from.plusDays(it) }.map { day -> day to on.count { it == day } }
            val full = each.maxByOrNull { it.second }!!
            val empty = each.minByOrNull { it.second }!!
            return each.joinToString("\n") { (day, count) -> "- ${Days.day(day, greek, today)}: $count" } + "\n" + if (full.second == empty.second) {
                say(greek, "Every day has as much as the others.", "Όλες οι μέρες έχουν τα ίδια.")
            } else {
                // Days that have the same are the fullest together, and none of them before the others.
                val fullest = each.filter { it.second == full.second }.map { Days.day(it.first, greek, today) }
                val emptiest = each.filter { it.second == empty.second }.map { Days.day(it.first, greek, today) }
                fun named(days: List<String>) = if (days.size == 1) days[0] else days.dropLast(1).joinToString(", ") + say(greek, " and ", " και ") + days.last()
                val count = "${full.second} ${entries(full.second.toString())}"
                say(
                    greek,
                    (if (fullest.size == 1) "Fullest day: ${named(fullest)}, with $count." else "Fullest days: ${named(fullest)}, with $count each.") +
                        " Emptiest: ${named(emptiest)}, with ${empty.second}.",
                    (if (fullest.size == 1) "Πιο γεμάτη μέρα: ${named(fullest)}, με $count." else "Πιο γεμάτες μέρες: ${named(fullest)}, με $count η καθεμία.") +
                        (if (emptiest.size == 1) " Πιο άδεια: " else " Πιο άδειες: ") + "${named(emptiest)}, με ${empty.second}.",
                )
            }
        }
        val each = (1..7).map { weekday ->
            val times = (0 until stretch.days).count { stretch.from.plusDays(it).dayOfWeek.value == weekday }
            weekday to on.count { it.dayOfWeek.value == weekday }.toDouble() / times
        }
        fun day(weekday: Int) = Days.weekday(stretch.from.plusDays(((weekday - stretch.from.dayOfWeek.value + 7) % 7).toLong()), greek)
        fun mean(value: Double) = Facts.written(value, greek, 1)
        val full = each.maxByOrNull { it.second }!!
        val empty = each.minByOrNull { it.second }!!
        return say(greek, "Entries a day, on average:", "Καταχωρίσεις την ημέρα, κατά μέσο όρο:") + "\n" +
            each.joinToString("\n") { (weekday, average) -> "- ${day(weekday)}: ${mean(average)}" } + "\n" + if (mean(full.second) == mean(empty.second)) {
                say(greek, "No day of the week has more than the others.", "Καμία μέρα της εβδομάδας δεν έχει περισσότερα από τις άλλες.")
            } else {
                say(
                    greek,
                    "Fullest day of the week: ${day(full.first)}, with ${mean(full.second)} ${entries(mean(full.second))} on average. Emptiest: ${day(empty.first)}, with ${mean(empty.second)}.",
                    "Πιο γεμάτη μέρα της εβδομάδας: ${day(full.first)}, με ${mean(full.second)} ${entries(mean(full.second))} κατά μέσο όρο. Πιο άδεια: ${day(empty.first)}, με ${mean(empty.second)}.",
                )
            }
    }

    /**
     * Days of the week as people sum them up: every day, on weekdays, at weekends, or one by one. Each by its whole
     * name: a small model that reads "Παρ" makes a Thursday of it as readily as a Friday.
     */
    private fun weekdays(on: Set<Int>, greek: Boolean): String = when {
        on.size == 7 -> say(greek, "every day of the week", "όλες τις μέρες της εβδομάδας")
        on == setOf(1, 2, 3, 4, 5) -> say(greek, "Monday to Friday", "Δευτέρα έως Παρασκευή")
        on == setOf(1, 2, 3, 4, 5, 6) -> say(greek, "Monday to Saturday", "Δευτέρα έως Σάββατο")
        on == setOf(6, 7) -> say(greek, "at weekends", "τα Σαββατοκύριακα")
        else -> on.joinToString(", ") { (if (greek) WEEK_GREEK else WEEK)[it - 1] }
    }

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

        /** How somebody asks what they are to do themselves, in Greek with what that is. */
        const val TO_DO = "(?:να|θα) \\p{L}+(?:ω|ουμε|αμε)"
        const val SHALL = "(?:should|shall|can|do|must|will|could) (?:i|we)|(?:i|we) (?:should|shall|can|must|could)"

        /** How many pairs of things that are at the same time are told. */
        const val CLASHES = 4

        /** How many days are told with a line each. */
        const val MOST_DAYS = 14

        /** The hours of a day that somebody could do something in, where they name none, and how many days ahead are looked at. */
        const val DAY_FROM = 8
        const val DAY_TO = 22
        const val ROOM_DAYS = 7

        /** In minutes: less than this is no room for anything. */
        const val SHORTEST = 30

        /** The weeks around today that the habits of somebody show in, where they name none. */
        const val LOOKS_BACK = 28L
        const val LOOKS_ON = 7L

        /** How much of a stretch is told: what comes again, and what came once. */
        const val MOST_AGAIN = 10
        const val MOST_ONCE = 6
        val WEEK = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        val WEEK_GREEK = listOf("Δευτέρα", "Τρίτη", "Τετάρτη", "Πέμπτη", "Παρασκευή", "Σάββατο", "Κυριακή")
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
    private val lasting = beginnings(
        "φτανει|φτασει|αντεχει|αντεξει|κρατησει|κραταει|βγαλει|βγαζει|αρκει|αρκετη|μεχρι|εωσ(?![\\p{L}])|ωσ το|ωσ τη|" +
            "last(?:s)?(?![\\p{L}])|enough|until|till|make it|get me through|through the",
    )
    override val terms = listOf(
        beginnings("ποσοστο|τοισ εκατο|μεινει|εμεινε|μενει|απομεν|γεματ|αδει|επιπεδο|σταθμη|κατασταση|χρειαζεται|θελει|πριζα|χαμηλ|τελειων|κινητο|τηλεφωνο|συσκευη|percent|level|left|remaining|full|empty|status|needs?|plugged|low|phone|device"),
        lasting,
        // Until when: the evening, tomorrow. Not every word for a day, which the steps of today have as well.
        beginnings("βραδυ|βραδι|αποψε|απογευμα|μεσημερι|αυριο|πρωι|νυχτα|τελοσ τησ μερασ|tonight|evening|tomorrow|night|afternoon|morning|end of the day|the day"),
    )

    /** What empties it, and who asks what does: "why does it drain so fast", "which app eats my battery". */
    private val draining = beginnings(
        "αδειαζ|τελειων|πεφτει|κατεβαιν|ξοδευ|καταναλων|τρωει|τρωνε|χανει|δεν κρατ|δεν αντεχ|κραταει λιγο|κραταει τοσο λιγο|drain|dies|dying|die(?![\\p{L}])|" +
            "runs? out|running out|goes down|going down|los(?:es|ing)|eats|eating|uses|using up|doesn't last|does not last|not lasting",
    )
    private val blaming = beginnings(
        "γιατι|τι φταιει|ποιοσ φταιει|τι μου|τι την|τι τρωει|τι ξοδευει|τι καταναλωνει|τι αδειαζει|ποια εφαρμογ|ποιεσ εφαρμογ|why|how come|what is|what's|whats|what drains|what eats|what uses|which app",
    )
    private val hurry = beginnings("τοσο|πολυ|γρηγορα|ευκολα|αμεσωσ|συνεχεια|μονη|ξαφνικα|εφαρμογ|so|fast|quickly|quick|apps?(?![\\p{L}])|suddenly|always")

    /**
     * Whether a task, read [flat], asks what empties the battery. That is nothing that the battery tells, and nobody
     * is asked to guess it: a small model that was given what is read here answered that the battery drains because
     * it is at 67%, and that somebody has to repair it.
     */
    private fun blamed(flat: String): Boolean = draining.containsMatchIn(flat) && blaming.containsMatchIn(flat)

    /** Asked with nothing else in it, that is about the battery of this phone, whether or not it says whose. */
    private fun mine(task: String, flat: String): Boolean = blamed(flat) && hints.containsMatchIn(flat) && left(task, draining, blaming, hurry, lasting).isEmpty()
    override fun fits(task: String): Boolean = super.fits(task) || mine(task, flat(task))

    /** Whether it lasts until the evening is more than how full it is: a model says that, from what is read here. */
    override fun weighs(flat: String): Boolean = !blamed(flat) && (pondering(flat) || lasting.containsMatchIn(flat))
    override suspend fun certain(task: String): Boolean = flat(task).let { flat ->
        if (blamed(flat)) mine(task, flat) else !lasting.containsMatchIn(flat) && super.certain(task)
    }

    override fun says(answer: String, found: String, task: String): Boolean = Facts.said(answer, found.substringBefore('%'))

    override suspend fun use(input: String): String {
        val greek = isGreek(input)
        val power = battery.power() ?: return aside(greek, "The phone does not say how its battery is.", "Το κινητό δεν λέει σε τι κατάσταση είναι η μπαταρία του.")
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
            (if (power.saving) " " + say(greek, "Battery saver is on.", "Η εξοικονόμηση μπαταρίας είναι ανοιχτή.") else "") +
            if (blamed(flat(input))) {
                "\n" + say(
                    greek,
                    "What empties it cannot be seen from here. Android lists what each app has used, in Settings › Battery.",
                    "Τι την αδειάζει δεν φαίνεται από εδώ. Το Android δείχνει πόσο ξόδεψε κάθε εφαρμογή, στις Ρυθμίσεις › Μπαταρία.",
                )
            } else ""
    }
}
