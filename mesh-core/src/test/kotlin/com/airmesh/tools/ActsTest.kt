package com.airmesh.tools

import com.airmesh.agents.Aside
import com.airmesh.agents.Offer
import com.airmesh.agents.Preparing
import com.airmesh.agents.Tool
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The tools that do something, on a phone that is made up: what they do at once, what they only get ready
 * for the owner to set going, and what they leave alone however much it sounds like an order.
 */
class ActsTest {
    private val pocket = Pocket()
    private val tools = pocket.hands().filter { it.narrow && !it.online }
    private val acting = listOf("remind", "torch", "sound", "timer", "dial", "text", "message", "event", "open", "navigate")

    private fun tool(name: String): Tool = tools.first { it.name == name }

    private fun suited(task: String): List<String> = tools.filter { it.suits(task) }.map { it.name }

    private fun sure(task: String): List<String> = runBlocking { tools.filter { it.sure(task) }.map { it.name } }

    private fun said(name: String, task: String): String {
        val tool = tool(name)
        assertTrue(tool.suits(task), "$name is not for: $task")
        return Aside.bare(runBlocking { tool.use(tool.asked("", task)) })
    }

    /** Whether what a tool says to a task stands as it is, and no model makes an answer of it. */
    private fun stands(name: String, task: String): Boolean = tool(name).let { tool ->
        runBlocking { tool.use(tool.asked("", task)) }.let { Aside.marks(it) || tool.stands(Aside.bare(it)) }
    }

    /** What a tool got ready for a task, for the owner to set going. */
    private fun offered(name: String, task: String): List<Offer> {
        val tool = tool(name)
        assertTrue(tool.suits(task), "$name is not for: $task")
        return runBlocking { (tool as Preparing).prepare(tool.asked("", task)).offers }
    }

    private fun at(day: String, time: String): Instant = ZonedDateTime.parse("${day}T$time:00+02:00[Europe/Athens]").toInstant()

    @Test
    fun `the tools that do something are the owner's own, and wait to be told`() {
        assertEquals(acting, tools.map { it.name }.takeLast(acting.size))
        acting.forEach { name ->
            val tool = tool(name)
            assertTrue(tool.personal && !tool.online && tool.answers, name)
            // Each is sure of the two tasks that a model is shown it with.
            tool.shown.forEach { (task, _) -> assertEquals(listOf(name), sure(task), task) }
        }
        // Those that reach somebody else, or open something, only get it ready.
        assertEquals(listOf("timer", "dial", "text", "message", "event", "open", "navigate"), tools.filter { it is Preparing }.map { it.name })
        // On a phone where nobody shows the owner a button, there are none of those.
        val bare = Hands.all(CannedWeb(), zone = { pocket.zone }, clock = { pocket.now }, phone = Phone(reminders = pocket.phone.reminders, lamp = pocket.phone.lamp, people = pocket.phone.people))
        assertEquals(listOf("contacts", "remind", "torch"), bare.filter { it.narrow && it.personal }.map { it.name })
    }

    @Test
    fun `a question is answered and changes nothing`() {
        val kept = pocket.reminding.toList()
        assertEquals("Οι υπενθυμίσεις σου (1):\n- σήμερα 21:00: Να πάρω τα φάρμακα", said("remind", "Τι υπενθυμίσεις έχω;"))
        assertEquals("Your reminders (1):\n- today 21:00: Να πάρω τα φάρμακα", said("remind", "What reminders do I have?"))
        assertEquals("Ο φακός είναι σβηστός.", said("torch", "Είναι αναμμένος ο φακός;"))
        assertEquals("Ένταση: μουσική και πολυμέσα 40%, κουδούνισμα 80%, ξυπνητήρι 70%.", said("sound", "Πόση είναι η ένταση;"))
        assertEquals("Volume: music and media 40%, ringtone 80%, alarm clock 70%.", said("sound", "How loud is my phone?"))
        assertEquals(kept, pocket.reminding)
        assertEquals(false, pocket.light)
        assertEquals(40, pocket.loud[Speaker.Stream.MEDIA])
        assertTrue(pocket.pressed.isEmpty())
        // Who rang, what was written and what the calendar holds are read by the tools that read.
        assertEquals(listOf("calls"), sure("Ποιος με πήρε τηλέφωνο;"))
        assertEquals(listOf("sms", "chats"), sure("Τι μου έγραψε η Μαρία;"))
        assertEquals(listOf("calendar"), sure("Τι έχω αύριο στο ημερολόγιο;"))
        assertEquals(listOf("alarm"), sure("Τι ώρα χτυπάει το ξυπνητήρι;"))
        assertEquals(listOf("network"), sure("Είναι ανοιχτό το wifi;"))
        assertEquals(listOf("apps"), sure("Ποιες εφαρμογές έχω;"))
    }

    @Test
    fun `a reminder is set for the moment that was said, and says which moment that is`() {
        assertEquals("Θα σου το θυμίσω σήμερα, Τρίτη 29 Δεκεμβρίου, στις 09:35: «Να βγάλω το φαγητό».", said("remind", "Θύμισέ μου σε 20 λεπτά να βγάλω το φαγητό"))
        assertEquals(Reminder(101, "Να βγάλω το φαγητό", at("2026-12-29", "09:35")), pocket.reminding.last())
        assertEquals(
            "Θα σου το θυμίσω αύριο, Τετάρτη 30 Δεκεμβρίου, στις 09:00: «Να πάρω τηλέφωνο την τράπεζα». Αν εννοούσες 21:00, ακύρωσέ την και πες μου την ώρα με «το πρωί» ή «το βράδυ».",
            said("remind", "Θύμισέ μου αύριο στις 9 να πάρω τηλέφωνο την τράπεζα"),
        )
        assertEquals("Θα σου το θυμίσω αύριο, Τετάρτη 30 Δεκεμβρίου, στις 21:00: «Να βγάλω τα σκουπίδια».", said("remind", "Θύμισέ μου αύριο το βράδυ στις 9 να βγάλω τα σκουπίδια"))
        assertEquals(
            "Θα σου το θυμίσω σήμερα, Τρίτη 29 Δεκεμβρίου, στις 17:00: «Να ποτίσω τα λουλούδια». Δεν είπες ώρα, οπότε την έβαλα για τις 17:00.",
            said("remind", "Θύμισέ μου το απόγευμα να ποτίσω τα λουλούδια"),
        )
        assertEquals("Θα σου το θυμίσω σήμερα, Τρίτη 29 Δεκεμβρίου, στις 11:15: «Να πάρω τα παιδιά».", said("remind", "Μπορείς να μου θυμίσεις σε 2 ώρες να πάρω τα παιδιά;"))
        assertEquals("Θα σου το θυμίσω αύριο, Τετάρτη 30 Δεκεμβρίου, στις 18:30: «Γυμναστήριο».", said("remind", "Βάλε υπενθύμιση για αύριο στις 18:30: γυμναστήριο"))
        assertEquals("I will remind you Friday 1 January 2027 at 17:00: \"Pay the rent\".", said("remind", "Set a reminder for Friday at 5pm: pay the rent"))
        assertEquals(
            "I will remind you today, Tuesday 29 December at 18:00: \"Call mom\". If you meant 06:00, cancel this one and say the hour with \"in the morning\" or \"in the evening\".",
            said("remind", "Don't let me forget to call mom at 6"),
        )
        assertEquals(Reminder(108, "Call mom", at("2026-12-29", "18:00")), pocket.reminding.last())
        // Without a moment nothing is set, and neither is anything for a moment that is over.
        val kept = pocket.reminding.toList()
        assertEquals("Πότε να σου το θυμίσω; Πες για παράδειγμα «σε 20 λεπτά» ή «αύριο στις 9».", said("remind", "Θύμισέ μου να πάρω γάλα"))
        assertEquals("Αυτή η ώρα έχει περάσει: σήμερα, Τρίτη 29 Δεκεμβρίου, στις 08:00. Δεν έβαλα τίποτα.", said("remind", "Θύμισέ μου σήμερα στις 8 το πρωί να φύγω"))
        // The same one is not set twice.
        assertTrue(said("remind", "Θύμισέ μου σε 20 λεπτά να βγάλω το φαγητό").startsWith("Αυτή η υπενθύμιση υπάρχει ήδη: "))
        assertEquals(kept, pocket.reminding)
        // Where the phone does not show what AirMesh tells, that is said.
        pocket.showing = false
        assertTrue("οι ειδοποιήσεις του AirMesh είναι κλειστές" in said("remind", "Θύμισέ μου σε μία ώρα να πιω νερό"))
    }

    @Test
    fun `a reminder comes again every day or every week, and anything else comes once and says so`() {
        assertEquals(
            "Θα σου το θυμίζω κάθε μέρα στις 08:00: «Να πάρω το χάπι». Πρώτη φορά αύριο, Τετάρτη 30 Δεκεμβρίου.",
            said("remind", "Θύμισέ μου κάθε πρωί στις 8 να πάρω το χάπι"),
        )
        assertEquals(Reminder(101, "Να πάρω το χάπι", at("2026-12-30", "08:00"), every = 1), pocket.reminding.last())
        // The hour as it is written, and not the next time that a clock shows it.
        assertEquals(
            "Θα σου το θυμίζω κάθε μέρα στις 15:00: «Να πιω νερό». Πρώτη φορά σήμερα, Τρίτη 29 Δεκεμβρίου. Αν εννοούσες 03:00, ακύρωσέ την και πες μου την ώρα με «το πρωί» ή «το βράδυ».",
            said("remind", "Θύμισέ μου κάθε μέρα στις 3 να πιω νερό"),
        )
        assertEquals(
            "Θα σου το θυμίζω κάθε Δευτέρα στις 09:00: «Τη σύσκεψη». Πρώτη φορά Δευτέρα 4 Ιανουαρίου 2027. Αν εννοούσες 21:00, ακύρωσέ την και πες μου την ώρα με «το πρωί» ή «το βράδυ».",
            said("remind", "Θύμισέ μου κάθε Δευτέρα στις 9 τη σύσκεψη"),
        )
        assertEquals(Reminder(103, "Τη σύσκεψη", at("2027-01-04", "09:00"), every = 7), pocket.reminding.last())
        assertEquals("I will remind you every day at 07:00: \"Take my vitamins\". The first time tomorrow, Wednesday 30 December.", said("remind", "Remind me every day at 7am to take my vitamins"))
        assertEquals(
            "Θα σου το θυμίσω Παρασκευή 1 Ιανουαρίου 2027, στις 09:00: «Να πληρώσω το ρεύμα». Δεν είπες ώρα, οπότε την έβαλα για τις 09:00. " +
                "Θα έρθει μία φορά: υπενθυμίσεις που επαναλαμβάνονται βάζω μόνο για κάθε μέρα ή κάθε εβδομάδα.",
            said("remind", "Θύμισέ μου κάθε μήνα να πληρώσω το ρεύμα την Παρασκευή"),
        )
        assertEquals(0, pocket.reminding.last().every)
        assertEquals(
            "Οι υπενθυμίσεις σου (6):\n- σήμερα 15:00, κάθε μέρα: Να πιω νερό\n- σήμερα 21:00: Να πάρω τα φάρμακα\n- αύριο 07:00, κάθε μέρα: Take my vitamins\n" +
                "- αύριο 08:00, κάθε μέρα: Να πάρω το χάπι\n- 1/1/2027 09:00: Να πληρώσω το ρεύμα\n- 4/1/2027 09:00, κάθε εβδομάδα: Τη σύσκεψη",
            said("remind", "Τι υπενθυμίσεις έχω;"),
        )
    }

    @Test
    fun `a reminder is cancelled when it is clear which, and never on a guess`() {
        said("remind", "Θύμισέ μου στις 8 το φάρμακο")
        // "The reminder" is one, and two are like it.
        assertEquals(
            "2 υπενθυμίσεις ταιριάζουν. Ποια να ακυρώσω; Πες μου και την ώρα της.\n- σήμερα 20:00: Το φάρμακο\n- σήμερα 21:00: Να πάρω τα φάρμακα",
            said("remind", "Ακύρωσε την υπενθύμιση για τα φάρμακα"),
        )
        assertEquals(2, pocket.reminding.size)
        assertEquals("Ποια να ακυρώσω;\n- σήμερα 20:00: Το φάρμακο\n- σήμερα 21:00: Να πάρω τα φάρμακα", said("remind", "Ακύρωσε την υπενθύμιση"))
        assertEquals("Δεν βρήκα τέτοια υπενθύμιση.\n- σήμερα 20:00: Το φάρμακο\n- σήμερα 21:00: Να πάρω τα φάρμακα", said("remind", "Ακύρωσε την υπενθύμιση για το γυμναστήριο"))
        assertEquals(2, pocket.reminding.size)
        // By its hour it is one.
        assertEquals("Ακύρωσα την υπενθύμιση: «Το φάρμακο» (σήμερα 20:00).", said("remind", "Ακύρωσε την υπενθύμιση των 8"))
        assertEquals(listOf("Να πάρω τα φάρμακα"), pocket.reminding.map { it.text })
        said("remind", "Remind me in an hour to take the medicine")
        // Whoever says "the reminders" means all that are like it.
        assertEquals("Cancelled the reminder: \"Take the medicine\" (today 10:15).", said("remind", "Cancel the reminder about the medicine"))
        said("remind", "Θύμισέ μου αύριο στις 10 το πρωί τα φάρμακα της γιαγιάς")
        assertEquals(
            "Ακύρωσα 2 υπενθυμίσεις:\n- σήμερα 21:00: Να πάρω τα φάρμακα\n- αύριο 10:00: Τα φάρμακα της γιαγιάς",
            said("remind", "Ακύρωσε τις υπενθυμίσεις για τα φάρμακα"),
        )
        assertTrue(pocket.reminding.isEmpty())
        assertEquals("Δεν υπάρχει καμία υπενθύμιση για να ακυρώσω.", said("remind", "Σβήσε όλες τις υπενθυμίσεις"))
    }

    @Test
    fun `the light and the sound of the phone are switched at once`() {
        assertEquals("Άναψα τον φακό.", said("torch", "Άναψε τον φακό"))
        assertEquals(true, pocket.light)
        assertEquals("Ο φακός είναι ήδη αναμμένος.", said("torch", "Άνοιξε τον φακό"))
        assertEquals("The flashlight is off.", said("torch", "Turn the torch off"))
        assertEquals(false, pocket.light)
        // Not for later: that is a reminder's to do, and this one does not pretend.
        assertEquals("Αυτό το κάνω μόνο τώρα, όχι για αργότερα.", said("torch", "Άναψε τον φακό σε 5 λεπτά"))
        assertEquals(false, pocket.light)

        assertEquals("Η ένταση (μουσική και πολυμέσα) είναι τώρα στο 53%, από 40%.", said("sound", "Δυνάμωσε την ένταση"))
        assertEquals("The volume (music and media) is at 80% now, from 53%.", said("sound", "Volume to 80%"))
        assertEquals(80, pocket.loud[Speaker.Stream.MEDIA])
        assertEquals("Η ένταση (κουδούνισμα) είναι τώρα στο 93%, από 80%.", said("sound", "Δυνάμωσε το κουδούνισμα"))
        assertEquals("Η ένταση (ξυπνητήρι) είναι τώρα στο 53%, από 70%.", said("sound", "Χαμήλωσε την ένταση του ξυπνητηριού"))
        // How loud the alarm rings is the sound's to set, and no new alarm.
        assertEquals(listOf("sound"), suited("Βάλε το ξυπνητήρι στο τέρμα"))
        assertEquals("Η ένταση (ξυπνητήρι) είναι τώρα στο 100%, από 53%.", said("sound", "Βάλε το ξυπνητήρι στο τέρμα"))
        assertEquals("The volume (alarm clock) is at 80% now, from 100%.", said("sound", "Set the alarm to 80%"))
        assertEquals(listOf("sound"), suited("Βάλε το κουδούνισμα στο 30%"))
        assertEquals(listOf("timer"), suited("Βάλε το ξυπνητήρι στις 7"))
        assertEquals(listOf("timer"), suited("Set the alarm to 7"))
        assertEquals(listOf(Offer(Offer.Kind.ALARM, from = 7 * 60L)), offered("timer", "Set the alarm to 7"))
        assertEquals(listOf(Offer(Offer.Kind.ALARM, text = "The gym", from = 7 * 60L + 30)), offered("timer", "Set the alarm to 7:30 for the gym"))
        assertEquals("Έκλεισα τον ήχο (μουσική και πολυμέσα).", said("sound", "Σίγαση"))
        assertEquals(0, pocket.loud[Speaker.Stream.MEDIA])
        assertEquals("Πάτησα αναπαραγωγή. Θα ξεκινήσει αν είναι ανοιχτή κάποια εφαρμογή που παίζει μουσική.", said("sound", "Παίξε μουσική"))
        assertEquals("I pressed next. It skips if an app that plays music is open.", said("sound", "Next song"))
        assertEquals("Πάτησα παύση.", said("sound", "Σταμάτα τη μουσική"))
        assertEquals(listOf(Speaker.Key.PLAY, Speaker.Key.NEXT, Speaker.Key.PAUSE), pocket.pressed)
    }

    @Test
    fun `an alarm and a timer are got ready for the clock of the phone`() {
        assertEquals(listOf(Offer(Offer.Kind.ALARM, from = 7 * 60L)), offered("timer", "Βάλε ξυπνητήρι στις 7"))
        assertEquals(
            "Ετοίμασα ξυπνητήρι για αύριο, Τετάρτη 30 Δεκεμβρίου, στις 07:00. Πάτησε το κουμπί από κάτω και θα μπει στο ρολόι του κινητού. Αν εννοούσες 19:00, πες μου την ώρα με «το πρωί» ή «το βράδυ».",
            said("timer", "Βάλε ξυπνητήρι στις 7"),
        )
        assertEquals(listOf(Offer(Offer.Kind.ALARM, from = 6 * 60L + 30)), offered("timer", "Ξύπνα με αύριο στις 6 και μισή"))
        assertEquals(listOf(Offer(Offer.Kind.ALARM, from = 22 * 60L)), offered("timer", "Set an alarm for 10pm"))
        assertEquals(listOf(Offer(Offer.Kind.ALARM, text = "Το γυμναστήριο", from = 18 * 60L + 45)), offered("timer", "Βάλε ξυπνητήρι στις 18:45 για το γυμναστήριο"))
        assertEquals(listOf(Offer(Offer.Kind.ALARM, from = 17 * 60L + 15)), offered("timer", "Ξύπνα με σε 8 ώρες"))
        // What it is for is what it is called, and no word of the order is.
        assertEquals(listOf(Offer(Offer.Kind.ALARM, from = 6 * 60L + 30)), offered("timer", "Wake me up at half past six tomorrow"))
        assertEquals(listOf(Offer(Offer.Kind.ALARM, to = "12345", text = "The gym", from = 6 * 60L + 45)), offered("timer", "Set an alarm every weekday at 6:45 for the gym"))
        // One that rings again on days of the week, which the clock of a phone knows.
        assertEquals(listOf(Offer(Offer.Kind.ALARM, to = "1234567", from = 7 * 60L)), offered("timer", "Βάλε ξυπνητήρι κάθε μέρα στις 7"))
        assertEquals(listOf(Offer(Offer.Kind.ALARM, to = "12345", from = 6 * 60L + 45)), offered("timer", "Βάλε ξυπνητήρι τις καθημερινές στις 6:45"))
        assertEquals(listOf(Offer(Offer.Kind.ALARM, to = "13", from = 8 * 60L)), offered("timer", "Ξύπνα με κάθε Δευτέρα και Τετάρτη στις 8"))
        assertEquals(listOf(Offer(Offer.Kind.ALARM, to = "67", from = 9 * 60L)), offered("timer", "Set an alarm for 9 on weekends"))
        assertTrue(said("timer", "Βάλε ξυπνητήρι τις καθημερινές στις 6:45").startsWith("Ετοίμασα ξυπνητήρι που χτυπά Δευτέρα έως Παρασκευή στις 06:45. "))
        // A day that the clock of a phone cannot be given is said, and nothing is got ready for another.
        assertEquals(emptyList(), offered("timer", "Βάλε ξυπνητήρι την Παρασκευή στις 7"))
        assertTrue("πες μου καλύτερα να σου το θυμίσω" in said("timer", "Βάλε ξυπνητήρι την Παρασκευή στις 7"))
        assertEquals("Για τι ώρα; Πες για παράδειγμα «ξυπνητήρι στις 7:30».", said("timer", "Βάλε ξυπνητήρι"))

        assertEquals(listOf(Offer(Offer.Kind.TIMER, from = 600)), offered("timer", "Βάλε χρονόμετρο 10 λεπτά"))
        assertEquals("Ετοίμασα χρονόμετρο για 10 λεπτά. Πάτησε το κουμπί από κάτω και θα ξεκινήσει στο ρολόι του κινητού.", said("timer", "Βάλε χρονόμετρο 10 λεπτά"))
        assertEquals(listOf(Offer(Offer.Kind.TIMER, text = "Τα αυγά", from = 180)), offered("timer", "Χρονόμετρο 3 λεπτά για τα αυγά"))
        assertEquals(listOf(Offer(Offer.Kind.TIMER, from = 1800)), offered("timer", "Βάλε χρονόμετρο για μισή ώρα"))
        assertEquals(listOf(Offer(Offer.Kind.TIMER, from = 90)), offered("timer", "Timer for 90 seconds"))
        assertEquals(listOf(Offer(Offer.Kind.TIMER, from = 4500)), offered("timer", "Βάλε χρονόμετρο μία ώρα και ένα τέταρτο"))
        assertEquals(listOf(Offer(Offer.Kind.TIMER, from = 4500)), offered("timer", "Set a timer for an hour and a quarter"))
        assertEquals(listOf(Offer(Offer.Kind.TIMER, from = 9900)), offered("timer", "Βάλε χρονόμετρο δύο ώρες και τρία τέταρτα"))
        assertEquals(listOf(Offer(Offer.Kind.TIMER, from = 5400)), offered("timer", "Βάλε χρονόμετρο μιάμιση ώρα"))
        assertEquals("A timer for 5 minutes is ready. Tap the button below and it starts in the clock of the phone.", said("timer", "Start a 5 minute timer"))
        assertEquals("Για πόση ώρα; Πες για παράδειγμα «χρονόμετρο 10 λεπτά».", said("timer", "Βάλε χρονόμετρο"))
        // What is set is not switched off from here: the clock is opened, and that is said.
        assertEquals(listOf(Offer(Offer.Kind.CLOCK)), offered("timer", "Ακύρωσε το ξυπνητήρι"))
        assertTrue(said("timer", "Cancel my alarm").startsWith("I cannot switch off an alarm or a timer that is set. "))
    }

    @Test
    fun `a call is got ready to somebody in the contacts or to a number`() {
        assertEquals(listOf(Offer(Offer.Kind.CALL, to = "+30 697 123 4567", name = "Μαρία Παπαδοπούλου")), offered("dial", "Πάρε τηλέφωνο τη Μαρία"))
        assertEquals(
            "Ετοίμασα την κλήση προς Μαρία Παπαδοπούλου, +30 697 123 4567. Πάτησε το κουμπί από κάτω: ανοίγει το τηλέφωνο με τον αριθμό γραμμένο, και την κλήση την ξεκινάς εσύ.",
            said("dial", "Πάρε τηλέφωνο τη Μαρία"),
        )
        // Whoever has two numbers is rung on the first, and on the mobile where that is asked for.
        assertEquals(listOf(Offer(Offer.Kind.CALL, to = "+30 210 555 0199", name = "Μαμά")), offered("dial", "Πάρε τη μαμά"))
        assertTrue(said("dial", "Πάρε τη μαμά").endsWith(" Έχει και άλλο αριθμό: +30 693 555 0177."))
        assertEquals(listOf(Offer(Offer.Kind.CALL, to = "+30 693 555 0177", name = "Μαμά")), offered("dial", "Πάρε τη μαμά στο κινητό"))
        assertEquals(listOf(Offer(Offer.Kind.CALL, to = "+30 694 555 0101", name = "Νίκος Γεωργίου")), offered("dial", "Πάρε τον Νίκο"))
        assertEquals(listOf(Offer(Offer.Kind.CALL, to = "+49 30 5550 1234", name = "Anna Schmidt")), offered("dial", "Call Anna Schmidt"))
        assertEquals(listOf(Offer(Offer.Kind.CALL, to = "2105550142")), offered("dial", "Πάρε τηλέφωνο το 2105550142"))
        assertEquals(listOf(Offer(Offer.Kind.CALL, to = "166")), offered("dial", "Πάρε το 166"))
        assertEquals(listOf(Offer(Offer.Kind.CALL, to = "112")), offered("dial", "Dial 112"))
        assertEquals(listOf(Offer(Offer.Kind.CALL, to = "+30 210 555 0199")), offered("dial", "Κάλεσε το +30 210 555 0199"))
        // Nobody is rung who is not found, and nobody without a number.
        assertEquals("Η επαφή Ελένη Δημητρίου δεν έχει αποθηκευμένο τηλέφωνο.", said("dial", "Τηλεφώνησε στην Ελένη"))
        assertEquals("Δεν βρήκα «Κώστα» στις επαφές του κινητού. Πες μου τον αριθμό.", said("dial", "Πάρε τηλέφωνο τον Κώστα"))
        assertEquals("I found nobody like \"office\" in the contacts of the phone. Give me the number.", said("dial", "Call the office"))
        assertEquals("Ποιον να καλέσω; Πες μου ένα όνομα από τις επαφές σου ή έναν αριθμό.", said("dial", "Πάρε τηλέφωνο"))
        listOf("Τηλεφώνησε στην Ελένη", "Πάρε τηλέφωνο τον Κώστα", "Call the office", "Πάρε τηλέφωνο").forEach { assertEquals(emptyList(), offered("dial", it), it) }
        // Much is taken that is no call.
        listOf("Πάρε το λεωφορείο", "Πάρε την μπάλα από το μπαλκόνι", "Πάρε μια ανάσα", "Call of Duty is a good game?", "Call it a day").forEach { assertEquals(emptyList(), suited(it), it) }
    }

    @Test
    fun `a message is got ready as an SMS or over AirMesh, by who it is for`() {
        assertEquals(listOf(Offer(Offer.Kind.SMS, to = "+30 697 123 4567", name = "Μαρία Παπαδοπούλου", text = "Θα αργήσω")), offered("text", "Στείλε SMS στη Μαρία ότι θα αργήσω"))
        assertEquals(
            "Ετοίμασα SMS προς Μαρία Παπαδοπούλου, +30 697 123 4567: «Θα αργήσω». Πάτησε το κουμπί από κάτω: ανοίγουν τα μηνύματα του κινητού με το κείμενο γραμμένο, το αλλάζεις αν θέλεις, και το στέλνεις εσύ.",
            said("text", "Στείλε SMS στη Μαρία ότι θα αργήσω"),
        )
        // Somebody whose number the phone has is written to by SMS, also for whoever says "a message".
        assertEquals(listOf("text"), sure("Στείλε μήνυμα στη Μαρία ότι θα αργήσω 10 λεπτά"))
        assertEquals(listOf(Offer(Offer.Kind.SMS, to = "+30 693 555 0177", name = "Μαμά", text = "Έρχομαι σε λίγο")), offered("text", "Στείλε μήνυμα στη μαμά: έρχομαι σε λίγο"))
        assertEquals(listOf(Offer(Offer.Kind.SMS, to = "+30 697 123 4567", name = "Μαρία Παπαδοπούλου", text = "I am running late")), offered("text", "Text Maria that I am running late"))
        assertEquals(listOf(Offer(Offer.Kind.SMS, to = "+49 30 5550 1234", name = "Anna Schmidt", text = "I'll be there at 5")), offered("text", "Text Anna I'll be there at 5"))
        assertEquals(listOf(Offer(Offer.Kind.SMS, to = "6971234567", text = "Είμαι κάτω")), offered("text", "Στείλε μήνυμα στο 6971234567 ότι είμαι κάτω"))
        assertEquals(listOf(Offer(Offer.Kind.SMS, to = "+30 697 123 4567", text = "Call me")), offered("text", "Send a text to +30 697 123 4567 saying call me"))
        assertEquals(listOf(Offer(Offer.Kind.SMS, to = "+30 697 123 4567", name = "Μαρία Παπαδοπούλου", text = "Θα αργήσω")), offered("text", "Πες στη Μαρία ότι θα αργήσω"))
        // With nothing to say yet, the messages open for it to be written there.
        assertEquals(listOf(Offer(Offer.Kind.SMS, to = "+30 697 123 4567", name = "Μαρία Παπαδοπούλου")), offered("text", "Στείλε μήνυμα στη Μαρία"))
        assertTrue("χωρίς κείμενο ακόμη" in said("text", "Στείλε μήνυμα στη Μαρία"))
        assertEquals("Δεν βρήκα «Πέτρο» στις επαφές του κινητού. Πες μου τον αριθμό.", said("text", "Στείλε SMS στον Πέτρο ότι έρχομαι"))

        // Somebody that AirMesh knows and the phone does not is written to over AirMesh.
        assertEquals(listOf("message"), sure("Στείλε μήνυμα στον Bob ότι έρχομαι"))
        assertEquals(listOf(Offer(Offer.Kind.MESSAGE, to = "bob-key", name = "Bob", text = "Έρχομαι")), offered("message", "Στείλε μήνυμα στον Bob ότι έρχομαι"))
        assertEquals(
            "Ετοίμασα μήνυμα στο AirMesh προς Κώστας: «Θα αργήσω». Πάτησε το κουμπί από κάτω: ανοίγει η συνομιλία με το κείμενο γραμμένο, και το στέλνεις εσύ.",
            said("message", "Γράψε στον Κώστα ότι θα αργήσω"),
        )
        assertEquals(listOf(Offer(Offer.Kind.MESSAGE, to = "kostas-key", name = "Κώστας", text = "Να φέρει το σχοινί")), offered("message", "Πες στον Κώστα να φέρει το σχοινί"))
        assertEquals(listOf(Offer(Offer.Kind.MESSAGE, to = "carl-key", name = "Carl", text = "Bring the rope")), offered("message", "Tell Carl to bring the rope"))
        assertEquals(listOf(Offer(Offer.Kind.MESSAGE, to = "bob-key", name = "Bob", text = "I am on my way")), offered("message", "Send Bob a message on AirMesh: I am on my way"))
        assertEquals(
            listOf(Offer(Offer.Kind.MESSAGE, to = "kostas-key", name = "Κώστας", text = "Θα φέρω ψωμί και γάλα και κρασί")),
            offered("message", "Στείλε μήνυμα στον Κώστα ότι θα φέρω ψωμί και γάλα και κρασί"),
        )
        // Whoever is in both is offered both, and whoever says where is given that.
        assertEquals(listOf("text", "message"), sure("Στείλε μήνυμα στον Νίκο ότι έρχομαι"))
        assertEquals(listOf("message"), sure("Στείλε στον Νίκο στο AirMesh ότι έφτασα"))
        assertEquals(listOf("text"), sure("Στείλε SMS στον Νίκο ότι έφτασα"))
        // Nobody that is known: it says so, and says who is.
        assertEquals(
            "Δεν βρήκα «Πέτρο» στις επαφές σου στο AirMesh. Οι επαφές σου εκεί: Bob, Κώστας, Carl, Νίκος Γεωργίου. Για μήνυμα από το κινητό, πες «στείλε SMS στον…».",
            said("message", "Στείλε μήνυμα στον Πέτρο ότι έρχομαι"),
        )
        assertEquals("Σε ποιον να πάει το μήνυμα; Πες μου το όνομα κάποιου που του γράφεις στο AirMesh.", said("message", "Στείλε μήνυμα"))
        // Through another app nothing is sent, and that is said instead of a model saying that it was.
        assertEquals("Μέσω Viber δεν μπορώ να στείλω. Μπορώ να ετοιμάσω μήνυμα στο AirMesh, ή SMS αν μου το πεις.", said("message", "Στείλε μήνυμα στη Μαρία στο Viber ότι έρχομαι"))
        assertEquals("Μέσω email δεν μπορώ να στείλω. Μπορώ να ετοιμάσω μήνυμα στο AirMesh, ή SMS αν μου το πεις.", said("message", "Στείλε email στον Γιώργο ότι συμφωνώ"))
        listOf("Στείλε μήνυμα στον Πέτρο ότι έρχομαι", "Στείλε μήνυμα", "Στείλε μήνυμα στη Μαρία στο Viber ότι έρχομαι").forEach { assertEquals(emptyList(), offered("message", it), it) }
        // What is to be sent about something is got ready without words: nobody makes them up, and no model says that it was sent.
        assertEquals(
            "Ετοίμασα SMS προς Μαρία Παπαδοπούλου, +30 697 123 4567, χωρίς κείμενο ακόμη: μου είπες για τι είναι, όχι τι να γράφει. " +
                "Πάτησε το κουμπί από κάτω: ανοίγουν τα μηνύματα του κινητού, γράφεις εκεί το κείμενο, και το στέλνεις εσύ.",
            said("text", "Στείλε μήνυμα στη Μαρία για το ραντεβού"),
        )
        assertEquals(listOf(Offer(Offer.Kind.SMS, to = "+30 697 123 4567", name = "Μαρία Παπαδοπούλου")), offered("text", "Στείλε SMS στη Μαρία σχετικά με το ραντεβού"))
        assertEquals(
            "An SMS to Anna Schmidt, +49 30 5550 1234, is ready, with nothing written yet: you said what it is about, and not what it says. " +
                "Tap the button below: the messages of the phone open, you write it there, and you send it.",
            said("text", "Send Anna a text about the tickets"),
        )
        assertEquals(listOf(Offer(Offer.Kind.MESSAGE, to = "bob-key", name = "Bob")), offered("message", "Στείλε μήνυμα στον Bob για την εκδρομή"))
        assertEquals(listOf("message"), suited("Send a message to my boss asking for a day off"))
        assertTrue(said("message", "Send a message to my boss asking for a day off").startsWith("I found nobody like \"boss\" among your contacts on AirMesh."))
        // Why something is written is not among what is written.
        assertEquals("Χρόνια πολλά", offered("text", "Στείλε ένα μήνυμα στη Μαρία να της πω χρόνια πολλά").single().text)
        assertEquals("I will be late", offered("text", "Send Anna a text to tell her that I will be late").single().text)
        assertEquals("Να έρθει στις 8", offered("text", "Πες στη Μαρία να έρθει στις 8").single().text)
        assertEquals("Come at 8", offered("text", "Text Anna to come at 8").single().text)
        assertEquals("I love her", offered("text", "Send Anna a text to say that I love her").single().text)
        // Who stands behind the verb is who it is for, where what follows "to" is nobody.
        assertEquals(listOf(Offer(Offer.Kind.MESSAGE, to = "bob-key", name = "Bob", text = "The rope is ready")), offered("message", "Send Bob a message to let him know that the rope is ready"))
        assertEquals(listOf(Offer(Offer.Kind.MESSAGE, to = "bob-key", name = "Bob", text = "Bring the rope")), offered("message", "Message Bob to bring the rope"))
        // How soon, between the order and who it is for.
        assertEquals("Έρχομαι", offered("text", "Στείλε αμέσως στη Μαρία ότι έρχομαι").single().text)
        assertEquals(listOf(Offer(Offer.Kind.MESSAGE, to = "bob-key", name = "Bob", text = "Ξεκινάμε")), offered("message", "Στείλε τώρα ένα μήνυμα στον Bob ότι ξεκινάμε"))
        // Somebody who is sent somewhere is written nothing.
        listOf("Send Anna to the shop", "Στείλε τη Μαρία στο σχολείο", "Στείλε τον Νίκο να πάρει ψωμί", "Στείλε τώρα", "Γράψε λίγο πιο καθαρά").forEach { assertEquals(emptyList(), suited(it), it) }
        // A text that ends a sentence itself is not given a second full stop.
        assertEquals(
            "Ετοίμασα SMS προς 6971234567: «Έφτασα. Όλα καλά.» Πάτησε το κουμπί από κάτω: ανοίγουν τα μηνύματα του κινητού με το κείμενο γραμμένο, το αλλάζεις αν θέλεις, και το στέλνεις εσύ.",
            said("text", "Στείλε SMS στο 6971234567: «Έφτασα. Όλα καλά.»"),
        )
        assertEquals("Ετοίμασα SMS προς 6971234567: «Έφτασα. Όλα καλά.»", tool("text").noted("", said("text", "Στείλε SMS στο 6971234567: «Έφτασα. Όλα καλά.»")))
        assertEquals("An SMS to Anna Schmidt, +49 30 5550 1234, is ready: \"Running late. Start without me!\"", tool("text").noted("", said("text", "Text Anna: \"Running late. Start without me!\"")))
        // What is to be thought up and not sent is a model's to write.
        listOf(
            "Γράψε ένα μήνυμα για τα γενέθλια της μαμάς μου", "Γράψε ένα μήνυμα στο αφεντικό μου ότι είμαι άρρωστος", "Γράψε ένα SMS στη Μαρία για το ραντεβού",
            "Γράψε σε Python ένα πρόγραμμα που μετράει λέξεις", "Γράψε ένα email στον Γιώργο ότι συμφωνώ", "Tell me a joke", "Write a message to Anna about the tickets",
            "Write a message to my boss asking for a day off", "Write a message about my missed calls and my calendar", "Πες στη Μαρία για το πάρτι",
        ).forEach { assertEquals(emptyList(), suited(it), it) }
    }

    @Test
    fun `an entry is got ready for the calendar with its day and its hours`() {
        fun event(title: String, from: String, until: String) = listOf(Offer(Offer.Kind.EVENT, text = title, from = Instant.parse(from).toEpochMilli(), until = Instant.parse(until).toEpochMilli()))
        fun days(title: String, from: String, until: String) = event(title, "${from}T00:00:00Z", "${until}T00:00:00Z").map { it.copy(whole = true) }
        assertEquals(event("Οδοντίατρο", "2026-12-30T08:00:00Z", "2026-12-30T09:00:00Z"), offered("event", "Βάλε στο ημερολόγιο οδοντίατρο αύριο στις 10"))
        assertEquals(
            "Ετοίμασα για το ημερολόγιο: «Οδοντίατρο», αύριο, Τετάρτη 30 Δεκεμβρίου, στις 10:00–11:00. Πάτησε το κουμπί από κάτω: ανοίγει το ημερολόγιο του κινητού με τα στοιχεία συμπληρωμένα, " +
                "και το αποθηκεύεις εσύ. Αν εννοούσες 22:00, άλλαξε την ώρα εκεί πριν το αποθηκεύσεις.",
            said("event", "Βάλε στο ημερολόγιο οδοντίατρο αύριο στις 10"),
        )
        // What people meet at: six on a day is six in the afternoon.
        assertEquals(event("Γυμναστήριο", "2027-01-01T16:00:00Z", "2027-01-01T17:00:00Z"), offered("event", "Βάλε στο ημερολόγιο γυμναστήριο την Παρασκευή στις 6"))
        assertEquals(event("Ραντεβού με τον λογιστή", "2026-12-31T09:30:00Z", "2026-12-31T10:30:00Z"), offered("event", "Βάλε ραντεβού με τον λογιστή την Πέμπτη στις 11:30"))
        assertEquals(event("Γιατρό", "2026-12-30T07:00:00Z", "2026-12-30T08:00:00Z"), offered("event", "Σημείωσε στο ημερολόγιο ότι έχω γιατρό την Τετάρτη στις 9"))
        assertEquals(event("Lunch with Anna", "2027-01-01T11:00:00Z", "2027-01-01T12:00:00Z"), offered("event", "Add lunch with Anna to my calendar on Friday at 1pm"))
        assertEquals(event("Meeting with Bob", "2027-01-04T13:00:00Z", "2027-01-04T14:00:00Z"), offered("event", "Schedule a meeting with Bob on Monday at 3"))
        // Until when, and for how long.
        assertEquals(event("Σύσκεψη", "2026-12-30T08:00:00Z", "2026-12-30T10:00:00Z"), offered("event", "Νέο γεγονός: σύσκεψη αύριο 10 με 12"))
        assertEquals(event("Σύσκεψη", "2026-12-30T08:00:00Z", "2026-12-30T10:00:00Z"), offered("event", "Βάλε στο ημερολόγιο σύσκεψη αύριο από τις 10 μέχρι τις 12"))
        assertEquals(event("Μάθημα", "2026-12-31T15:00:00Z", "2026-12-31T17:00:00Z"), offered("event", "Βάλε στο ημερολόγιο μάθημα την Πέμπτη 5-7"))
        assertEquals(event("Workshop", "2027-01-01T07:00:00Z", "2027-01-01T09:30:00Z"), offered("event", "Add a workshop to my calendar on Friday from 9 to 11:30"))
        assertEquals(event("Flight", "2027-01-10T15:40:00Z", "2027-01-10T17:05:00Z"), offered("event", "Add a flight to my calendar on 10 January 17:40-19:05"))
        assertEquals(event("Μάθημα οδήγησης", "2026-12-30T15:00:00Z", "2026-12-30T17:00:00Z"), offered("event", "Βάλε στο ημερολόγιο μάθημα οδήγησης αύριο στις 5 για 2 ώρες"))
        // A part of the day is an hour that is said to be taken for it.
        assertEquals(event("Συνάντηση με τον Νίκο", "2027-01-04T15:00:00Z", "2027-01-04T16:00:00Z"), offered("event", "Κανόνισε συνάντηση με τον Νίκο τη Δευτέρα το απόγευμα"))
        assertTrue(said("event", "Κανόνισε συνάντηση με τον Νίκο τη Δευτέρα το απόγευμα").endsWith(" Δεν είπες ώρα, οπότε έβαλα 17:00. Την αλλάζεις εκεί αν θέλεις."))
        // A day alone is the whole of it, and several days are all of them.
        assertEquals(days("Γενέθλια της Άννας", "2027-01-05", "2027-01-06"), offered("event", "Πρόσθεσε στο ημερολόγιο γενέθλια της Άννας στις 5 Ιανουαρίου"))
        assertEquals(days("Car service", "2027-01-05", "2027-01-06"), offered("event", "Put the car service in my calendar for next Tuesday"))
        assertEquals(days("Διακοπές", "2027-01-10", "2027-01-13"), offered("event", "Βάλε στο ημερολόγιο διακοπές από 10 με 12 Ιανουαρίου"))
        assertEquals(days("Trip to Rome", "2027-03-03", "2027-03-08"), offered("event", "Add a trip to Rome to my calendar from 3 to 7 March"))
        assertEquals(
            "Ετοίμασα για το ημερολόγιο: «Διακοπές», από Κυριακή 10 Ιανουαρίου 2027 έως Τρίτη 12 Ιανουαρίου 2027, 3 μέρες. Πάτησε το κουμπί από κάτω: ανοίγει το ημερολόγιο του κινητού " +
                "με τα στοιχεία συμπληρωμένα, και το αποθηκεύεις εσύ.",
            said("event", "Βάλε στο ημερολόγιο διακοπές από 10 με 12 Ιανουαρίου"),
        )
        // An appointment is "closed" in Greek, and that is no order to close anything.
        assertEquals(
            event("Ραντεβού με τον λογιστή στο γραφείο του", "2026-12-30T10:00:00Z", "2026-12-30T11:00:00Z"),
            offered("event", "Κλείσε ραντεβού με τον λογιστή την Τετάρτη στις 12 το μεσημέρι στο γραφείο του"),
        )
        assertEquals(event("Ραντεβού στον οδοντίατρο", "2027-01-01T15:00:00Z", "2027-01-01T16:00:00Z"), offered("event", "Κλείσε μου ένα ραντεβού στον οδοντίατρο την Παρασκευή στις 5 το απόγευμα"))
        listOf("Κλείσε την πόρτα", "Κλείσε το παράθυρο").forEach { assertEquals(emptyList(), suited(it), it) }
        assertFalse("event" in suited("Κλείσε το ραντεβού"))
        // An hour and a quarter of it.
        assertEquals(event("Γυμναστήριο", "2026-12-29T17:00:00Z", "2026-12-29T18:15:00Z"), offered("event", "Βάλε στο ημερολόγιο γυμναστήριο σήμερα στις 7 το απόγευμα για μία ώρα και ένα τέταρτο"))
        // Without what it is, or when, it asks.
        assertEquals("Πότε είναι; Πες για παράδειγμα «αύριο στις 10».", said("event", "Βάλε στο ημερολόγιο οδοντίατρο"))
        assertEquals("Πώς να το γράψω στο ημερολόγιο; Πες μου τι είναι.", said("event", "Βάλε στο ημερολόγιο αύριο στις 10"))
        // What is noted in the calendar is no note, and nothing is kept for it.
        val kept = pocket.jots.toList()
        assertEquals(listOf("event"), sure("Σημείωσε στο ημερολόγιο ότι έχω γιατρό την Τετάρτη στις 9"))
        assertEquals(kept, pocket.jots)
    }

    @Test
    fun `an app is opened by its name, and what no app may switch is shown where it is switched`() {
        assertEquals(listOf(Offer(Offer.Kind.APP, to = "com.example.music", name = "Spotify")), offered("open", "Άνοιξε το Spotify"))
        assertEquals("Η εφαρμογή «Spotify» είναι έτοιμη. Πάτησε το κουμπί από κάτω και θα ανοίξει.", said("open", "Άνοιξε το Spotify"))
        assertEquals(listOf(Offer(Offer.Kind.APP, to = "com.example.camera", name = "Κάμερα")), offered("open", "Open the camera"))
        assertEquals(listOf(Offer(Offer.Kind.APP, to = "com.example.maps", name = "Χάρτες")), offered("open", "Άνοιξε τους χάρτες"))
        assertEquals(listOf(Offer(Offer.Kind.APP, to = "com.example.viber", name = "Viber")), offered("open", "Άνοιξε την εφαρμογή Viber"))
        assertEquals(listOf(Offer(Offer.Kind.APP, to = "com.example.calculator", name = "Αριθμομηχανή")), offered("open", "Launch the calculator"))
        assertEquals(listOf(Offer(Offer.Kind.APP, to = "com.example.mail", name = "Gmail")), offered("open", "Ξεκίνα το Gmail"))
        assertEquals("Δεν βρήκα εφαρμογή με όνομα «YouTube» στο κινητό.", said("open", "Άνοιξε το YouTube"))
        assertEquals(emptyList(), offered("open", "Open YouTube"))
        // Much is opened that is no app.
        listOf("Open the door", "Άνοιξε την πόρτα", "Άνοιξε το παράθυρο", "Άνοιξε μου τα μάτια", "Open your mind").forEach { assertEquals(emptyList(), suited(it), it) }

        assertEquals(listOf(Offer(Offer.Kind.PANEL, to = "wifi")), offered("open", "Κλείσε το wifi"))
        assertEquals(
            "Δεν μπορώ να αλλάξω το Wi-Fi: το Android δεν το επιτρέπει σε καμία εφαρμογή. Πάτησε το κουμπί από κάτω και θα ανοίξουν οι ρυθμίσεις του, για να το κάνεις εσύ.",
            said("open", "Κλείσε το wifi"),
        )
        assertEquals(listOf(Offer(Offer.Kind.PANEL, to = "bluetooth")), offered("open", "Άνοιξε το Bluetooth"))
        // The settings of something are a page of the settings, and the settings are there on a phone that lists no app for them.
        assertEquals(listOf(Offer(Offer.Kind.PANEL, to = "wifi")), offered("open", "Open the wifi settings"))
        assertEquals("The settings for the Wi-Fi are ready. Tap the button below and they open.", said("open", "Open the wifi settings"))
        assertEquals(listOf(Offer(Offer.Kind.PANEL, to = "bluetooth")), offered("open", "Άνοιξε τις ρυθμίσεις του bluetooth"))
        assertEquals("Οι ρυθμίσεις για το Bluetooth είναι έτοιμες. Πάτησε το κουμπί από κάτω και θα ανοίξουν.", said("open", "Άνοιξε τις ρυθμίσεις του bluetooth"))
        assertEquals(listOf(Offer(Offer.Kind.PANEL, to = "settings")), offered("open", "Άνοιξε τις ρυθμίσεις"))
        assertEquals("Οι ρυθμίσεις του κινητού είναι έτοιμες. Πάτησε το κουμπί από κάτω και θα ανοίξουν.", said("open", "Άνοιξε τις ρυθμίσεις"))
        assertEquals("The settings of the phone are ready. Tap the button below and they open.", said("open", "Open settings"))
        mapOf(
            "Άνοιξε τις ρυθμίσεις ήχου" to "sound", "Open the display settings" to "display", "Άνοιξε τις ρυθμίσεις της μπαταρίας" to "battery", "Open the battery saver settings" to "saver",
            "Open the storage settings" to "storage", "Άνοιξε τις ρυθμίσεις των εφαρμογών" to "apps", "Open the date and time settings" to "date", "Άνοιξε τις ρυθμίσεις γλώσσας" to "language",
            "Άνοιξε τις ρυθμίσεις του κινητού" to "settings", "Άνοιξε τις ρυθμίσεις τώρα" to "settings",
        ).forEach { (order, page) -> assertEquals(listOf(Offer(Offer.Kind.PANEL, to = page)), offered("open", order), order) }
        // What no page is known for is said, and the settings are opened as a whole.
        assertEquals(
            "Δεν ξέρω σελίδα των ρυθμίσεων ειδικά γι' αυτό. Οι ρυθμίσεις του κινητού είναι έτοιμες. Πάτησε το κουμπί από κάτω και θα ανοίξουν.",
            said("open", "Άνοιξε τις ρυθμίσεις της κάμερας"),
        )
        // Whoever asks about settings is told nothing by this tool.
        listOf("What are the best settings for a camera?", "Ποιες ρυθμίσεις να βάλω στο router;").forEach { assertEquals(emptyList(), suited(it), it) }
        assertEquals(listOf(Offer(Offer.Kind.PANEL, to = "airplane")), offered("open", "Enable airplane mode"))
        assertEquals(listOf(Offer(Offer.Kind.PANEL, to = "data")), offered("open", "Άνοιξε τα δεδομένα"))
        assertEquals(listOf(Offer(Offer.Kind.PANEL, to = "location")), offered("open", "Κλείσε την τοποθεσία"))
        assertEquals("I cannot switch the Wi-Fi: Android lets no app do that. Tap the button below and its settings open, where you switch it yourself.", said("open", "Turn off the wifi"))
    }

    @Test
    fun `the way to a place is got ready for the maps of the phone`() {
        assertEquals(listOf(Offer(Offer.Kind.ROUTE, to = "Σύνταγμα")), offered("navigate", "Πήγαινέ με στο Σύνταγμα"))
        assertEquals("Ετοίμασα τη διαδρομή προς «Σύνταγμα». Πάτησε το κουμπί από κάτω και θα ανοίξει στους χάρτες του κινητού.", said("navigate", "Πήγαινέ με στο Σύνταγμα"))
        assertEquals(listOf(Offer(Offer.Kind.ROUTE, to = "αεροδρόμιο", text = "d")), offered("navigate", "Πήγαινέ με στο αεροδρόμιο με το αυτοκίνητο"))
        assertEquals(listOf(Offer(Offer.Kind.ROUTE, to = "Ακρόπολη", text = "w")), offered("navigate", "Πώς πάω στην Ακρόπολη με τα πόδια;"))
        assertEquals(listOf(Offer(Offer.Kind.ROUTE, to = "Ερμού 15, Αθήνα")), offered("navigate", "Πλοήγηση προς Ερμού 15, Αθήνα"))
        assertEquals(listOf(Offer(Offer.Kind.ROUTE, to = "221B Baker Street")), offered("navigate", "Take me to 221B Baker Street"))
        assertEquals(listOf(Offer(Offer.Kind.ROUTE, to = "Thessaloniki", name = "Athens")), offered("navigate", "Directions to Thessaloniki from Athens"))
        // As people type it, with nothing between the two.
        assertEquals(listOf(Offer(Offer.Kind.ROUTE, to = "Λαμία", name = "Αθήνα")), offered("navigate", "Πώς πάω από Αθήνα Λαμία;"))
        assertEquals(listOf(Offer(Offer.Kind.ROUTE, to = "Λαμία", name = "Αθήνα")), offered("navigate", "Πώς πάω από την Αθήνα - Λαμία;"))
        assertEquals(listOf(Offer(Offer.Kind.ROUTE, to = "Ερμού 15, Αθήνα", name = "Πειραιά")), offered("navigate", "Πώς πάω από τον Πειραιά στην Ερμού 15, Αθήνα;"))
        assertEquals(listOf(Offer(Offer.Kind.ROUTE, to = "Ομόνοια", name = "Σύνταγμα", text = "r")), offered("navigate", "Πώς πάω από το Σύνταγμα στην Ομόνοια με το μετρό;"))
        assertEquals("The way to \"Acropolis\" on foot is ready. Tap the button below and the maps of the phone open with it.", said("navigate", "How do I get to the Acropolis on foot?"))
        // How far it is, and how things go, nobody is taken anywhere for.
        listOf("Πόσο απέχει η Πάτρα από την Αθήνα;", "Πώς πάνε τα πράγματα;", "Πώς πάει η δουλειά;", "Take me seriously").forEach { assertEquals(emptyList(), suited(it), it) }
    }

    /** Under the answer the owner sees what the agent did, in a line: not the whole answer once more. */
    @Test
    fun `what is noted of an act is the first sentence of what came of it`() {
        fun noted(name: String, task: String): String = tool(name).noted(task, said(name, task))
        assertEquals("Άναψα τον φακό", noted("torch", "Άναψε τον φακό"))
        assertEquals("The flashlight is off", noted("torch", "Turn off the flashlight"))
        assertEquals("Ετοίμασα την κλήση προς Μαμά, +30 210 555 0199", noted("dial", "Πάρε τηλέφωνο τη μαμά"))
        assertEquals("Ετοίμασα ξυπνητήρι για αύριο, Τετάρτη 30 Δεκεμβρίου, στις 07:00", noted("timer", "Ξύπνα με στις 7"))
        assertEquals("Η εφαρμογή «Ραδιόφωνο» είναι έτοιμη", noted("open", "Άνοιξε το ραδιόφωνο"))
        assertEquals("Η ένταση (μουσική και πολυμέσα) είναι τώρα στο 60%, από 40%", noted("sound", "Βάλε την ένταση στο 60%"))
        // A full stop in what the owner dictated ends nothing: what is quoted stays whole.
        assertEquals(
            "Ετοίμασα SMS προς Μαρία Παπαδοπούλου, +30 697 123 4567: «Αργώ. Μην περιμένεις»",
            noted("text", "Στείλε SMS στη Μαρία: Αργώ. Μην περιμένεις"),
        )
        assertEquals("An SMS to Μαρία Παπαδοπούλου, +30 697 123 4567, is ready: \"Late. Do not wait\"", noted("text", "Send an SMS to Maria: Late. Do not wait"))
    }

    @Test
    fun `what a tool gets ready is written down and read again as it was`() {
        val offers = listOf(
            Offer(Offer.Kind.ALARM, to = "12345", text = "Γυμναστήριο", from = 405),
            Offer(Offer.Kind.SMS, to = "+30 697 123 4567", name = "Μαρία Παπαδοπούλου", text = "Θα αργήσω: 10 λεπτά;\nΣε περιμένω."),
            Offer(Offer.Kind.EVENT, text = "Διακοπές", from = 1_799_539_200_000, until = 1_799_798_400_000, whole = true),
            Offer(Offer.Kind.PANEL, to = "wifi"),
        )
        assertEquals(offers, Offer.read(Offer.write(offers)))
        assertEquals(emptyList(), Offer.read(""))
        assertEquals(emptyList(), Offer.read(Offer.write(emptyList())))
        // What is not one is none, whatever it looks like.
        listOf("x", "3:abc", "1:0", "99999999999:1", "-1:", "0:0:0").forEach { assertTrue(Offer.read(it).size <= Offer.MOST, it) }
        assertNull(Offer.Kind.entries.groupBy { it.code }.values.firstOrNull { it.size > 1 })
        assertFalse(Offer.write(List(20) { Offer(Offer.Kind.CALL, to = "$it") }).isEmpty())
        assertEquals(Offer.MOST, Offer.read(Offer.write(List(20) { Offer(Offer.Kind.CALL, to = "$it") })).size)
    }

    @Test
    fun `a tool that its owner keeps closed looks at nothing and does nothing`() {
        val shut = Pocket(shut = acting.toHashSet())
        val closed = shut.hands().filter { it.narrow }
        assertEquals(acting, closed.filter { !it.ready() }.map { it.name })
        // It is still the tool for what it is for, so that whoever asks is told that it is closed.
        listOf(
            "Θύμισέ μου σε 20 λεπτά να βγάλω το φαγητό" to "remind", "Άναψε τον φακό" to "torch", "Δυνάμωσε την ένταση" to "sound", "Βάλε ξυπνητήρι στις 7" to "timer",
            "Πάρε τηλέφωνο τη Μαρία" to "dial", "Στείλε SMS στη Μαρία ότι θα αργήσω" to "text", "Στείλε στον Bob στο AirMesh ότι έρχομαι" to "message",
            "Βάλε στο ημερολόγιο οδοντίατρο αύριο στις 10" to "event", "Κλείσε το wifi" to "open", "Πήγαινέ με στο Σύνταγμα" to "navigate",
        ).forEach { (task, name) -> assertEquals(listOf(name), closed.filter { it.suits(task) }.map { it.name }, task) }
        assertEquals("Το εργαλείο «Υπενθύμιση» είναι κλειστό. Άνοιξέ το από τα εργαλεία του πράκτορα και ρώτα με ξανά.", closed.first { it.name == "remind" }.closed(true))
        assertEquals("The tool \"New SMS\" is switched off. Switch it on in the tools of the agent and ask me again.", closed.first { it.name == "text" }.closed(false))
    }
}
