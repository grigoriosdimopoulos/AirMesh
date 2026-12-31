package com.airmesh.tools

import com.airmesh.agents.Aside
import com.airmesh.agents.Deed
import com.airmesh.agents.Tool
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The tools that read a phone and count without the internet, on a phone that is made up: which
 * tasks each of them is for, and what it says.
 */
class SensesTest {
    private val pocket = Pocket()

    /** Those that need no internet. The ones that look something up there have a test of their own. */
    private val tools = pocket.hands().filter { it.narrow && !it.online }

    private fun tool(name: String): Tool = tools.first { it.name == name }

    /** The tools that a model would be told of for a task. */
    private fun suited(task: String): List<String> = tools.filter { it.suits(task) }.map { it.name }

    /** The tools that answer a task by themselves, without a model being asked. */
    private fun sure(task: String): List<String> = runBlocking { tools.filter { it.sure(task) }.map { it.name } }

    /** What a tool says to a task that is for it. */
    private fun said(name: String, task: String): String {
        val tool = tool(name)
        assertTrue(tool.suits(task), "$name is not for: $task")
        return Aside.bare(runBlocking { tool.use(tool.asked("", task)) })
    }

    /** Whether what a tool says to a task stands as it is, and no model makes an answer of it. */
    private fun stands(name: String, task: String): Boolean = tool(name).let { tool ->
        runBlocking { tool.use(tool.asked("", task)) }.let { Aside.marks(it) || tool.stands(Aside.bare(it)) }
    }

    private fun assertSays(name: String, task: String, vararg parts: String) {
        val said = said(name, task)
        parts.forEach { assertTrue(it in said, "$name, asked \"$task\", does not say \"$it\" but:\n$said") }
    }

    @Test
    fun `the tools of a phone, each with tasks that it is for`() {
        assertEquals(
            listOf(
                "calendar", "sms", "calls", "contacts", "notifications", "chats", "nearby", "mesh", "location", "battery", "steps", "compass", "sensors", "device",
                "network", "alarm", "apps", "notes", "lists", "holidays", "sun", "time", "dates", "units", "loan", "random", "words",
                "remind", "torch", "sound", "timer", "dial", "text", "message", "event", "open", "navigate",
            ),
            tools.map { it.name },
        )
        assertEquals(tools.size + 6, pocket.hands().count { !(it.narrow && it.online) }, "And the six that were there before")
        // What is the owner's own never leaves the phone; what is counted can be lent.
        assertEquals(listOf("holidays", "sun", "time", "dates", "units", "loan", "random", "words"), tools.filter { !it.personal }.map { it.name })
        tools.forEach { tool ->
            assertTrue(tool.name.length <= Deed.MAX_NAME && tool.name.all { it in 'a'..'z' }, tool.name)
            assertTrue(tool.answers && !tool.online, tool.name)
            assertTrue(tool.ready(), "${tool.name} is open on this phone")
            assertEquals(2, tool.shown.size, tool.name)
            // A model is shown each tool with two tasks. They have to be tasks that the tool is offered for.
            tool.shown.forEach { (task, _) -> assertTrue(tool.suits(task), "${tool.name} is shown with a task that it is not for: $task") }
            assertTrue(tool.closed(true).startsWith("Το εργαλείο «") && tool.closed(false).startsWith("The tool \""), tool.name)
        }
    }

    @Test
    fun `a task that names a thing without being about this phone is for none of them`() {
        listOf(
            "Γράψε ένα ποίημα για τη θάλασσα", "Τι είναι η μπαταρία λιθίου;", "Πες μου ένα ανέκδοτο για το Πάσχα", "Τι σημαίνει η λέξη ημερολόγιο;", "Πώς φτιάχνω ψωμί;",
            "Μετάφρασε στα αγγλικά: θυμήσου να πάρεις γάλα αύριο.", "Ποια είναι η πρωτεύουσα της Γαλλίας;", "Εξήγησέ μου πώς δουλεύει το Bluetooth", "Τι είναι το GPS;",
            "Γιατί ο ουρανός είναι μπλε;", "Πόσο κάνει 17 επί 23;", "Τι καιρό έχει στην Αθήνα;", "Ποιος ήταν ο Καποδίστριας;", "Γράψε ένα email στον προϊστάμενό μου για άδεια",
            "Πώς στέλνω SMS από υπολογιστή;", "Τι είναι οι ειδοποιήσεις push;", "Πώς λειτουργεί η πυξίδα;", "Πόσα βήματα πρέπει να κάνει ένας άνθρωπος τη μέρα;",
            "Τι είναι ο αισθητήρας εγγύτητας;", "Ποιο κινητό να αγοράσω;", "Πώς ρυθμίζω το ξυπνητήρι στο iPhone;", "Ποιες εφαρμογές προτείνεις για γυμναστική;",
            "Τι είναι το πλέγμα Bluetooth;", "Πώς γράφω μια καλή σημείωση;", "Φτιάξε μου μια λίστα με 5 ταινίες", "Πόσο απέχει ο ήλιος από τη γη;", "Πόσο κάνει ένα μίλι;",
            "Τι είναι το στεγαστικό δάνειο;", "Πες μου έναν τυχαίο μύθο του Αισώπου", "Ποια είναι η μεγαλύτερη λέξη στα ελληνικά;", "Τι είναι το Τζόκερ;", "Τι νόμισμα έχει η Ιαπωνία;",
            "Πόσες πλευρές έχει ένα ζάρι;", "Ποιο είναι το μήνυμα της ταινίας Matrix;", "Με πήρε ο ύπνος στον καναπέ, τι να κάνω;",
            "Ποια φαρμακεία είναι κοντά μου;", "Είναι η Θεσσαλονίκη κοντά στην Αθήνα;", "Με περιμένουν στο σπίτι, τι ώρα φεύγει το λεωφορείο;",
            "Έχω πονοκέφαλο από χθες, τι να κάνω;", "Θέλω 2 κούπες αλεύρι και 100 ml γάλα για τη συνταγή", "Πόσο κάνουν 3 κιλά μήλα προς 2 ευρώ το κιλό;",
            "Τι είναι το επιτόκιο;", "Πώς αλλάζω τον κωδικό του wifi στο ρούτερ;",
            "Summarize the plot of Hamlet", "What is a calendar year?", "How do text messages work?", "Who invented the telephone?", "What is a contact lens?",
            "Explain how notifications work on Android", "What is the best location for a vacation?", "How does a battery work?", "How many steps are in a marathon?",
            "What is a compass rose?", "What sensors does a self-driving car have?", "Which device is better, iPhone or Pixel?", "What is a neural network?", "What is an alarm system?",
            "What are the best apps for learning Greek?", "What is a mesh network?", "Write a note to my landlord about the heating", "Make a list of 5 books to read",
            "What is a public holiday?", "How hot is the sun?", "What is a time zone?", "What date did World War II end?", "How long is a mile?", "What is compound interest?",
            "Write a random story about a dragon", "How many words should an essay have?", "Pick a good movie for tonight", "I missed the bus, what do I do?",
        ).forEach { task -> assertEquals(emptyList(), suited(task), task) }
    }

    @Test
    fun `the calendar of a day, of a week, and of what comes next`() {
        assertEquals("Αύριο, Τετάρτη 30 Δεκεμβρίου:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 13:30–14:30 Φαγητό με τη Μαρία", said("calendar", "Τι έχω αύριο;"))
        assertEquals("Tomorrow, Wednesday 30 December:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 13:30–14:30 Φαγητό με τη Μαρία", said("calendar", "What do I have tomorrow?"))
        assertEquals("Σήμερα, Τρίτη 29 Δεκεμβρίου το απόγευμα:\n- 18:00–19:30 Γυμναστήριο", said("calendar", "Τι έχω σήμερα το απόγευμα;"))
        // A time of the day alone is that of today, and of tomorrow when it is over. Two of them are the day.
        assertEquals("Σήμερα, Τρίτη 29 Δεκεμβρίου το απόγευμα:\n- 18:00–19:30 Γυμναστήριο", said("calendar", "Τι έχω το απόγευμα;"))
        assertEquals("Αύριο, Τετάρτη 30 Δεκεμβρίου:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 13:30–14:30 Φαγητό με τη Μαρία", said("calendar", "Τι έχω αύριο το πρωί και το μεσημέρι;"))
        val morning = pocket.now
        pocket.now = java.time.Instant.parse("2026-12-29T19:00:00Z")
        assertEquals("Αύριο, Τετάρτη 30 Δεκεμβρίου το πρωί:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)", said("calendar", "Έχω τίποτα το πρωί;"))
        assertEquals("Σήμερα, Τρίτη 29 Δεκεμβρίου το πρωί:\n- 10:30–11:15 Οδοντίατρος (Ιατρείο Παππά, Σόλωνος 12)", said("calendar", "Τι είχα το πρωί;"))
        pocket.now = morning
        assertSays("calendar", "Έχω κάτι την Πέμπτη;", "Πέμπτη 31 Δεκεμβρίου", "όλη μέρα: Γενέθλια Νίκου")
        assertSays("calendar", "Τι ραντεβού έχω αυτή την εβδομάδα;", "Δευτέρα 28 Δεκεμβρίου έως Κυριακή 3 Ιανουαρίου 2027", "Οδοντίατρος (Ιατρείο Παππά, Σόλωνος 12)", "Τραπέζι στους γονείς")
        assertSays("calendar", "What's on my calendar next week?", "Monday 4 January 2027 to Sunday 10 January 2027", "ΚΤΕΟ αυτοκινήτου", "Θέατρο")
        assertEquals("Δεν υπάρχει τίποτα στο ημερολόγιο για Σάββατο 2 Ιανουαρίου 2027.", said("calendar", "Είμαι ελεύθερος το Σάββατο;"))
        // What is over, for whoever asks what was.
        assertEquals("Τετάρτη 23 Δεκεμβρίου:\n- 17:00–18:00 Κομμωτήριο", said("calendar", "Τι είχα την περασμένη Τετάρτη;"))
        // Without a day it is what comes next, and when something is that the task names: also without the word calendar.
        assertSays("calendar", "Τι έχω στο ημερολόγιο;", "Τα επόμενα στο ημερολόγιο:", "Οδοντίατρος", "Τραπέζι στους γονείς")
        assertEquals("Στο ημερολόγιο:\n- Παρασκευή 8 Ιανουαρίου 2027, 20:30–23:00 Θέατρο (Θέατρο Τέχνης)", said("calendar", "Πότε έχω θέατρο;"))
        assertEquals("Στο ημερολόγιο:\n- Δευτέρα 4 Ιανουαρίου 2027, 08:00–08:30 ΚΤΕΟ αυτοκινήτου (ΚΤΕΟ Χολαργού)", said("calendar", "Πότε είναι το ΚΤΕΟ;"))
        assertSays("calendar", "Τι ώρα είναι ο οδοντίατρος;", "10:30–11:15 Οδοντίατρος")
        assertEquals(listOf("alarm"), suited("When is my next alarm?"), "What rings in the morning is not in the calendar")
    }

    @Test
    fun `what comes again in the calendar, for whoever wants something made of a stretch of it`() {
        pocket.routine()
        // The question from a phone that was shown six lines of one day for an answer.
        val rules = "Για δες τα προγράμματα των τελευταίων 3ων εβδομάδων και βγάλε κανόνες για το πρόγραμμα μου"
        assertEquals(listOf("calendar"), suited(rules))
        assertEquals(listOf("calendar"), sure(rules), "What can be counted is not left to a model, which put the gym on Tuesdays")
        assertEquals(
            "Οι κανόνες του προγράμματός σου, όπως βγαίνουν από το ημερολόγιο, Τρίτη 8 Δεκεμβρίου έως Τρίτη 29 Δεκεμβρίου:\n" +
                "1. Κάθε μέρα, 08:00–09:00: Τρέξιμο\n" +
                "2. Κάθε μέρα από Δευτέρα έως Παρασκευή, 09:00–10:00: Διάβασμα\n" +
                "3. Κάθε Δευτέρα, Τετάρτη και Παρασκευή, 10:00–12:00: Γυμναστική\n" +
                "4. Κάθε Τρίτη και Πέμπτη, συνήθως 17:00–18:30: Αγγλικά\n" +
                "5. Κάθε Κυριακή, 14:00–16:00: Φαγητό με γονείς\n" +
                "Μόνο μία φορά: Κομμωτήριο (Τετάρτη 23 Δεκεμβρίου), Οδοντίατρος (Τρίτη 29 Δεκεμβρίου), Γυμναστήριο (Τρίτη 29 Δεκεμβρίου).\n" +
                "Πιο γεμάτη μέρα της εβδομάδας: Τρίτη, με 3,5 καταχωρίσεις κατά μέσο όρο. Πιο άδεια: Σάββατο, με 1.",
            said("calendar", rules),
        )
        // Asked what to make of it, a model answers, from everything that was counted.
        val advice = "Δες το πρόγραμμα των τελευταίων 3 εβδομάδων και πες μου τι να βελτιώσω"
        assertEquals(emptyList(), sure(advice))
        assertEquals(
            "Ημερολόγιο, Τρίτη 8 Δεκεμβρίου έως Τρίτη 29 Δεκεμβρίου (22 μέρες): 60 καταχωρίσεις σε 22 μέρες.\n" +
                "Τι επαναλαμβάνεται:\n" +
                "- Τρέξιμο: όλες τις μέρες της εβδομάδας, πάντα 08:00–09:00 (22 φορές, 22 ώρες συνολικά)\n" +
                "- Διάβασμα: Δευτέρα έως Παρασκευή, πάντα 09:00–10:00 (16 φορές, 16 ώρες συνολικά)\n" +
                "- Γυμναστική: Δευτέρα, Τετάρτη, Παρασκευή, πάντα 10:00–12:00 (9 φορές, 18 ώρες συνολικά)\n" +
                "- Αγγλικά: Τρίτη, Πέμπτη, συνήθως 17:00–18:30 (7 φορές, 10,5 ώρες συνολικά)\n" +
                "- Φαγητό με γονείς: Κυριακή, πάντα 14:00–16:00 (3 φορές, 6 ώρες συνολικά)\n" +
                "Μία φορά:\n" +
                "- Κομμωτήριο: Τετάρτη 23 Δεκεμβρίου, 17:00–18:00\n" +
                "- Οδοντίατρος: Τρίτη 29 Δεκεμβρίου, 10:30–11:15\n" +
                "- Γυμναστήριο: Τρίτη 29 Δεκεμβρίου, 18:00–19:30\n" +
                "Πιο γεμάτη μέρα της εβδομάδας: Τρίτη, με 3,5 καταχωρίσεις κατά μέσο όρο. Πιο άδεια: Σάββατο, με 1.",
            said("calendar", advice),
        )
        // An answer that puts something on other days has not said what was found, and the list is put below it.
        said("calendar", advice).let { found ->
            val told = "Τρέξιμο κάθε μέρα 08:00–09:00, διάβασμα από Δευτέρα μέχρι Παρασκευή 09:00–10:00.\nΓυμναστική κάθε Δευτέρα, Τετάρτη και Παρασκευή 10:00–12:00.\nΑγγλικά Τρίτη και Πέμπτη 17:00–18:30.\n" +
                "Φαγητό με γονείς τις Κυριακές 14:00–16:00.\nΚομμωτήριο 23 Δεκεμβρίου 17:00–18:00, οδοντίατρος 29 Δεκεμβρίου 10:30–11:15, γυμναστήριο 18:00–19:30."
            assertTrue(tool("calendar").says(told, found, advice), found)
            assertFalse(tool("calendar").says(told.replace("κάθε Δευτέρα, Τετάρτη", "κάθε Τρίτη, Τετάρτη"), found, advice))
            // What it puts on other days is left out of it. Not what names fewer days than there are, and not what whoever asks what to change is advised.
            val opinion = "Τι λες για το πρόγραμμά μου τις τελευταίες 3 εβδομάδες;"
            val wrong = "Είναι σταθερό πρόγραμμα.\n* **Γυμναστική:** κάθε Τρίτη, Τετάρτη και Παρασκευή, 10:00–12:00.\n* **Αγγλικά:** κάθε Τρίτη, 17:00.\nΜένει χρόνος το Σάββατο."
            assertEquals("Είναι σταθερό πρόγραμμα.\n* **Αγγλικά:** κάθε Τρίτη, 17:00.\nΜένει χρόνος το Σάββατο.", tool("calendar").held(wrong, found, opinion))
            assertEquals(told, tool("calendar").held(told, found, opinion))
            assertEquals("Βάλε τη γυμναστική και το Σάββατο.", tool("calendar").held("Βάλε τη γυμναστική και το Σάββατο.", found, advice))
        }
        // Asked only to show them, it lists them: so many that each day has a line, and of a stretch that is over, the days nearest to today.
        assertSays(
            "calendar", "Δες το πρόγραμμα των τελευταίων 3 εβδομάδων", "Τρίτη 8 Δεκεμβρίου έως Τρίτη 29 Δεκεμβρίου (60):\n- Τετάρτη 16 Δεκεμβρίου: 08:00–09:00 Τρέξιμο · 09:00–10:00 Διάβασμα · 10:00–12:00 Γυμναστική\n",
            "\n- Τρίτη 29 Δεκεμβρίου: 08:00–09:00 Τρέξιμο · 09:00–10:00 Διάβασμα · 10:30–11:15 Οδοντίατρος · 17:00–18:30 Αγγλικά · 18:00–19:30 Γυμναστήριο\nΚαι 8 μέρες πριν από αυτές, με 21 ακόμη.",
        )
        // All of a week that is still running, from its first day on.
        assertEquals(
            "Δευτέρα 28 Δεκεμβρίου έως Κυριακή 3 Ιανουαρίου 2027 (24):\n" +
                "- Δευτέρα 28 Δεκεμβρίου: 08:00–09:00 Τρέξιμο · 09:00–10:00 Διάβασμα · 10:00–12:00 Γυμναστική\n" +
                "- Τρίτη 29 Δεκεμβρίου: 08:00–09:00 Τρέξιμο · 09:00–10:00 Διάβασμα · 10:30–11:15 Οδοντίατρος · 17:00–18:30 Αγγλικά · 18:00–19:30 Γυμναστήριο\n" +
                "- Τετάρτη 30 Δεκεμβρίου: 08:00–09:00 Τρέξιμο · 09:00–10:00 Σύσκεψη ομάδας · 09:00–10:00 Διάβασμα · 10:00–12:00 Γυμναστική · 13:30–14:30 Φαγητό με τη Μαρία\n" +
                "- Πέμπτη 31 Δεκεμβρίου: όλη μέρα Γενέθλια Νίκου · 08:00–09:00 Τρέξιμο · 09:00–10:00 Διάβασμα · 17:00–18:30 Αγγλικά\n" +
                "- Παρασκευή 1 Ιανουαρίου 2027: 08:00–09:00 Τρέξιμο · 09:00–10:00 Διάβασμα · 10:00–12:00 Γυμναστική · 14:00–17:00 Τραπέζι στους γονείς\n" +
                "- Σάββατο 2 Ιανουαρίου 2027: 08:00–09:00 Τρέξιμο\n" +
                "- Κυριακή 3 Ιανουαρίου 2027: 08:00–09:00 Τρέξιμο · 14:00–16:00 Φαγητό με γονείς",
            said("calendar", "Τι έχω αυτή την εβδομάδα;"),
        )
        assertTrue(said("calendar", "Τι έκανα τις τελευταίες 2 εβδομάδες").length < 1_800, "All of it is short enough for a model to read")
        // The habits of whoever asks are in their calendar, as far as a phone knows of any.
        assertEquals(said("calendar", "Τι συνήθειες έχω στο πρόγραμμά μου;"), said("calendar", "Τι συνήθειες έχω;"))
        listOf("Πώς να κόψω τις κακές συνήθειές μου;", "Τι συνήθειες έχουν οι Ιάπωνες;", "What are the habits of cats?").forEach { assertFalse("calendar" in sure(it), it) }
        // Without a stretch it is the weeks around today.
        assertSays(
            "calendar", "Τι συνήθειες έχω στο πρόγραμμά μου;", "Τρίτη 1 Δεκεμβρίου έως Τρίτη 5 Ιανουαρίου 2027:\n1. Κάθε μέρα, 08:00–09:00: Τρέξιμο\n",
            "Μόνο μία φορά: Κομμωτήριο (Τετάρτη 23 Δεκεμβρίου), Οδοντίατρος (Τρίτη 29 Δεκεμβρίου), ", " και 2 ακόμη.",
        )
        assertSays("calendar", "Τι λες για το πρόγραμμά μου;", "Ημερολόγιο, Τρίτη 1 Δεκεμβρίου έως Τρίτη 5 Ιανουαρίου 2027 (36 μέρες): 101 καταχωρίσεις σε 36 μέρες.", "Και 2 ακόμη που ήταν μία φορά.")
        // Of the mornings, those of the mornings. And a week is too short to call anything a rule.
        said("calendar", "Τι συνήθειες έχω τα πρωινά στο πρόγραμμά μου;").let { assertTrue("Γυμναστική" in it && "Αγγλικά" !in it, it) }
        assertSays(
            "calendar", "Βγάλε κανόνες από το πρόγραμμά μου αυτή την εβδομάδα", "\n3. Δευτέρα, Τετάρτη και Παρασκευή, 10:00–12:00: Γυμναστική\n",
            "\nΕίναι μόνο από 7 μέρες. Για πιο σίγουρους κανόνες, ζήτησέ μου τις τελευταίες 4 εβδομάδες.",
        )
        // "My week" is this one.
        assertSays(
            "calendar", "Summarize my week", "Calendar, Monday 28 December to Sunday 3 January 2027 (7 days): 24 entries on 7 days.", "What comes again:",
            "- Διάβασμα: Monday to Friday, always 09:00–10:00 (5 times, 5 hours in all)", "- Αγγλικά: Tuesday, Thursday, always 17:00–18:30 (2 times, 3 hours in all)", "Once:", "- Γενέθλια Νίκου: Thursday 31 December, all day",
        )
        assertSays(
            "calendar", "What patterns do you see in my schedule over the past month?", "The rules of your schedule, as the calendar has them, Sunday 29 November to Tuesday 29 December:\n",
            // The first of the month was a Tuesday, and there was nothing before it.
            ". Every Tuesday and Thursday, mostly 17:00–18:30: Αγγλικά\n",
        )
        // What was on most of the days and not on all of them is not called every. What has no day of its own is no rule.
        pocket.events.removeAll { it.title == "Γυμναστική" && it.from.toString().startsWith("2026-12-1") }
        for (day in listOf("2026-12-09", "2026-12-14", "2026-12-19")) pocket.events += Event("Καφές με Νίκο", java.time.Instant.parse("${day}T16:00:00Z"), java.time.Instant.parse("${day}T17:00:00Z"))
        assertSays(
            "calendar", rules, ". Συνήθως Δευτέρα και Τετάρτη (4 από τις 6), 10:00–12:00: Γυμναστική, και 1 φορά άλλη μέρα\n", "\nΕπαναλαμβάνονται χωρίς σταθερή μέρα: Καφές με Νίκο (3 φορές).\n",
        )
        // One day is one day, whatever is to be made of it.
        assertSays("calendar", "Τι λες για το πρόγραμμά μου αύριο;", "Αύριο, Τετάρτη 30 Δεκεμβρίου:", "- 08:00–09:00 Τρέξιμο", "- 13:30–14:30 Φαγητό με τη Μαρία")
        assertSays("calendar", "Πώς είναι η μέρα μου;", "Σήμερα, Τρίτη 29 Δεκεμβρίου:", "- 10:30–11:15 Οδοντίατρος")
        // And a stretch with nothing in it says so.
        pocket.events.clear()
        assertEquals("Δεν υπάρχει τίποτα στο ημερολόγιο για Τρίτη 8 Δεκεμβρίου έως Τρίτη 29 Δεκεμβρίου.", said("calendar", rules))
    }

    @Test
    fun `when there is room in the calendar, how often something was, and which day is the fullest`() {
        pocket.routine()
        // When there is room is told by the hours that nothing is in, from now on: it is a quarter past nine on Tuesday.
        assertEquals(
            "Ελεύθερες ώρες από 08:00 έως 22:00, Τρίτη 29 Δεκεμβρίου έως Κυριακή 3 Ιανουαρίου 2027:\n" +
                "- Τρίτη 29 Δεκεμβρίου: 10:00–10:30, 11:15–17:00, 19:30–22:00\n" +
                "- Τετάρτη 30 Δεκεμβρίου: 12:00–13:30, 14:30–22:00\n" +
                "- Πέμπτη 31 Δεκεμβρίου: 10:00–17:00, 18:30–22:00 (όλη μέρα: Γενέθλια Νίκου)\n" +
                "- Παρασκευή 1 Ιανουαρίου 2027: 12:00–14:00, 17:00–22:00\n" +
                "- Σάββατο 2 Ιανουαρίου 2027: 09:00–22:00\n" +
                "- Κυριακή 3 Ιανουαρίου 2027: 09:00–14:00, 16:00–22:00",
            said("calendar", "Πότε έχω κενό αυτή την εβδομάδα"),
        )
        assertSays("calendar", "When am I free this week?", "Free hours between 08:00 and 22:00, Tuesday 29 December to Sunday 3 January 2027:", "- Thursday 31 December: 10:00–17:00, 18:30–22:00 (all day: Γενέθλια Νίκου)")
        // Without a day it is the week from today on.
        assertSays("calendar", "Πότε είμαι ελεύθερος;", "Τρίτη 29 Δεκεμβρίου έως Δευτέρα 4 Ιανουαρίου 2027:", "- Δευτέρα 4 Ιανουαρίου 2027: 12:00–22:00")
        // When to put something is said by the hours that are free as well, and so is when to do it, going by the calendar.
        for (task in listOf("Πότε να βάλω γυμναστήριο;", "Με βάση το ημερολόγιό μου, πότε να βάλω γυμναστήριο;", "Σύμφωνα με το ημερολόγιό μου, πότε να πάω για ψώνια;", "Πότε να κανονίσω ραντεβού με τον λογιστή;")) {
            assertEquals(listOf("calendar"), sure(task), task)
            assertEquals(said("calendar", "Πότε είμαι ελεύθερος;"), said("calendar", task), task)
        }
        assertEquals(said("calendar", "When am I free tomorrow?"), said("calendar", "Based on my calendar, when should I go to the gym tomorrow?"))
        // Not where the calendar has nothing to do with it, and not where something is that they ask about.
        listOf("Πότε να βάλω λάδι στο αυτοκίνητο;", "Πότε να κλείσω τον θερμοσίφωνα;", "When should I plant tomatoes?").forEach { assertEquals(emptyList(), suited(it), it) }
        assertSays("calendar", "Τι ώρα να φύγω για να προλάβω τον οδοντίατρο;", "10:30–11:15 Οδοντίατρος")
        // Of one day, what is in it and what is left of it.
        assertEquals("Σάββατο 2 Ιανουαρίου 2027:\n- 08:00–09:00 Τρέξιμο\nΕλεύθερες ώρες από 08:00 έως 22:00: 09:00–22:00.", said("calendar", "Είμαι ελεύθερος το Σάββατο;"))
        assertEquals(
            "Tomorrow, Wednesday 30 December:\n- 08:00–09:00 Τρέξιμο\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 09:00–10:00 Διάβασμα\n- 10:00–12:00 Γυμναστική\n- 13:30–14:30 Φαγητό με τη Μαρία\n" +
                "Free hours between 08:00 and 22:00: 12:00–13:30, 14:30–22:00.",
            said("calendar", "Am I free tomorrow?"),
        )
        // Of a part of a day: the morning that people are up in, and an afternoon with nothing in it.
        assertSays("calendar", "Έχω χρόνο για καφέ αύριο το πρωί;", "Αύριο, Τετάρτη 30 Δεκεμβρίου το πρωί:", "- 10:00–12:00 Γυμναστική\nΕλεύθερες ώρες από 08:00 έως 12:00: καμία.")
        assertEquals("Δεν υπάρχει τίποτα στο ημερολόγιο για αύριο, Τετάρτη 30 Δεκεμβρίου το απόγευμα.", said("calendar", "Είμαι ελεύθερος αύριο το απόγευμα;"))
        assertSays("calendar", "Έχω κενό σήμερα το βράδυ;", "Σήμερα, Τρίτη 29 Δεκεμβρίου το βράδυ:\n- 18:00–19:30 Γυμναστήριο\nΕλεύθερες ώρες από 19:00 έως 22:00: 19:30–22:00.")

        // How often something was, and for how long, is counted. A list of a month does not say it.
        assertEquals(
            "Ημερολόγιο, Κυριακή 29 Νοεμβρίου έως Τρίτη 29 Δεκεμβρίου (31 μέρες): 12 καταχωρίσεις σε 12 μέρες.\nΤι επαναλαμβάνεται:\n" +
                "- Γυμναστική: Δευτέρα, Τετάρτη, Παρασκευή, πάντα 10:00–12:00 (12 φορές, 24 ώρες συνολικά)",
            said("calendar", "Πόσες φορές έκανα γυμναστική τον τελευταίο μήνα"),
        )
        assertSays("calendar", "Πόσες ώρες αγγλικά έκανα τον Δεκέμβριο;", "10 καταχωρίσεις σε 10 μέρες.", "- Αγγλικά: Τρίτη, Πέμπτη, συνήθως 17:00–18:30 (10 φορές, 15 ώρες συνολικά)")
        assertEquals(emptyList(), suited("Πόσες φορές έχει πάει ο άνθρωπος στο φεγγάρι;"), "What is in no calendar is not counted in one")
        // Which day is the fullest is read off what comes again.
        assertEquals(
            "Ημερολόγιο, Τρίτη 1 Δεκεμβρίου έως Τρίτη 5 Ιανουαρίου 2027 (36 μέρες): 101 καταχωρίσεις σε 36 μέρες.\nΚαταχωρίσεις την ημέρα, κατά μέσο όρο:\n" +
                "- Δευτέρα: 3,2\n- Τρίτη: 3,3\n- Τετάρτη: 3,6\n- Πέμπτη: 3,2\n- Παρασκευή: 3,2\n- Σάββατο: 1\n- Κυριακή: 2\n" +
                "Πιο γεμάτη μέρα της εβδομάδας: Τετάρτη, με 3,6 καταχωρίσεις κατά μέσο όρο. Πιο άδεια: Σάββατο, με 1.",
            said("calendar", "Ποια μέρα είμαι πιο φορτωμένος"),
        )
        // Of a week, its days one by one, and two that have the same are the fullest together.
        assertEquals(
            "Calendar, Monday 28 December to Sunday 3 January 2027 (7 days): 24 entries on 7 days.\n- Monday 28 December: 3\n- Tuesday 29 December: 5\n" +
                "- Wednesday 30 December: 5\n- Thursday 31 December: 4\n- Friday 1 January 2027: 4\n- Saturday 2 January 2027: 1\n- Sunday 3 January 2027: 2\n" +
                "Fullest days: Tuesday 29 December and Wednesday 30 December, with 5 entries each. Emptiest: Saturday 2 January 2027, with 1.",
            said("calendar", "Which day of this week am I busiest?"),
        )

        // What somebody did on a day is, as far as a phone knows, what its calendar says.
        assertEquals("Χθες, Δευτέρα 28 Δεκεμβρίου:\n- 08:00–09:00 Τρέξιμο\n- 09:00–10:00 Διάβασμα\n- 10:00–12:00 Γυμναστική", said("calendar", "Τι έκανα χθες;"))
        assertSays("calendar", "Τι κάνω αύριο;", "Αύριο, Τετάρτη 30 Δεκεμβρίου:", "- 13:30–14:30 Φαγητό με τη Μαρία")
        listOf("Τι κάνω αν χάσω το κινητό μου;", "Τι έκανα λάθος;", "Τι κάνω λάθος στη ζωή μου;").forEach { assertEquals(emptyList(), suited(it), it) }
        // And something that is over is told as that, to whoever asks when it is.
        assertEquals("Δεν έρχεται κάτι τέτοιο στο ημερολόγιο. Το πιο πρόσφατο:\n- Τετάρτη 23 Δεκεμβρίου, 17:00–18:00 Κομμωτήριο", said("calendar", "Πότε έχω κομμωτήριο;"))
    }

    @Test
    fun `what to look out for in a day is what falls on top of something else`() {
        pocket.routine()
        // The lesson ends half an hour after the gym has begun.
        val today = "Τι έχω σήμερα και τι να προσέξω;"
        assertEquals(listOf("calendar"), sure(today))
        assertFalse(runBlocking { tool("calendar").feeds(today) }, "Counted, and not for a model to make something of")
        assertEquals(
            "Σήμερα, Τρίτη 29 Δεκεμβρίου:\n- 08:00–09:00 Τρέξιμο\n- 09:00–10:00 Διάβασμα\n- 10:30–11:15 Οδοντίατρος (Ιατρείο Παππά, Σόλωνος 12)\n- 17:00–18:30 Αγγλικά\n- 18:00–19:30 Γυμναστήριο\n" +
                "Πρόσεξε, πέφτουν την ίδια ώρα:\n- 18:00–18:30: Αγγλικά και Γυμναστήριο",
            said("calendar", today),
        )
        // Two things at nine, and one that begins as they end, which is in the way of neither.
        assertEquals(
            "Tomorrow, Wednesday 30 December:\n- 08:00–09:00 Τρέξιμο\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 09:00–10:00 Διάβασμα\n- 10:00–12:00 Γυμναστική\n- 13:30–14:30 Φαγητό με τη Μαρία\n" +
                "Look out, these are at the same time:\n- 09:00–10:00: Σύσκεψη ομάδας and Διάβασμα",
            said("calendar", "What do I have tomorrow, and what should I watch out for?"),
        )
        // A birthday takes the whole day and is in the way of nothing.
        assertEquals(
            "Μεθαύριο, Πέμπτη 31 Δεκεμβρίου:\n- όλη μέρα: Γενέθλια Νίκου\n- 08:00–09:00 Τρέξιμο\n- 09:00–10:00 Διάβασμα\n- 17:00–18:30 Αγγλικά\nΤίποτα δεν πέφτει πάνω σε κάτι άλλο.",
            said("calendar", "Τι έχω την Πέμπτη και τι να προσέξω;"),
        )
        // Over a week, each with its day.
        said("calendar", "Έχω ραντεβού που πέφτουν μαζί αυτή την εβδομάδα;").let { week ->
            assertTrue(
                week.endsWith("\nΠρόσεξε, πέφτουν την ίδια ώρα:\n- Τρίτη 29 Δεκεμβρίου, 18:00–18:30: Αγγλικά και Γυμναστήριο\n- Τετάρτη 30 Δεκεμβρίου, 09:00–10:00: Σύσκεψη ομάδας και Διάβασμα"),
                week,
            )
        }
        // With something else to be made of the calendar it is for a model, as ever.
        assertEquals(emptyList(), sure("Τι έχω αύριο, τι να προσέξω και βγάλε κανόνες;"))
        // And what to look out for when buying a car is in no calendar.
        assertEquals(emptyList(), suited("Τι να προσέξω όταν αγοράζω αυτοκίνητο;"))
    }

    @Test
    fun `what is no finding stands as the tool says it, and what is one does not`() {
        pocket.routine()
        // What there is nothing of, and what a tool cannot do without. A model that is asked to make an answer of these makes one up.
        listOf(
            "calendar" to "Τι έχω στις 20 Μαρτίου;", "calendar" to "Είμαι ελεύθερος αύριο το απόγευμα;", "sms" to "Τι μου έγραψε ο Αριστοτέλης;",
            "chats" to "Έχω στείλει μήνυμα στη Μαρία;", "calls" to "Με πήρε ο Αριστοτέλης;", "contacts" to "Ποιο είναι το τηλέφωνο του Αριστοτέλη;",
            "lists" to "Τι έχει η λίστα για το ταξίδι;",
        ).forEach { (name, task) -> assertTrue(stands(name, task), "$name, asked \"$task\", says something to make an answer of: ${said(name, task)}") }
        // What was written down or taken off is said once, by whoever did it.
        listOf("notes" to "Σημείωσε ότι το ενοίκιο είναι 450 ευρώ", "lists" to "Βάλε γάλα στη λίστα για ψώνια", "notes" to "Ξέχνα τη σημείωση για το ενοίκιο")
            .forEach { (name, task) -> assertTrue(stands(name, task), "$name: $task") }
        // And what was read is for a model to make something of, where more was asked than that.
        listOf(
            "calendar" to "Τι έχω αύριο;", "calendar" to "Δες το πρόγραμμα των τελευταίων 3 εβδομάδων και βγάλε κανόνες", "battery" to "Πόση μπαταρία έχω;",
            "sms" to "Διάβασε τα SMS μου", "notes" to "Τι σημειώσεις έχω;", "steps" to "Πόσα βήματα έκανα σήμερα;",
        ).forEach { (name, task) -> assertFalse(stands(name, task), "$name, asked \"$task\", has read something: ${said(name, task)}") }
    }

    @Test
    fun `whom the owner wrote to is read where the messages are, and not in the numbers of the mesh`() {
        // The question from a phone that was told how many messages the mesh had carried for an answer.
        val whom = "Μπορείς να δεις σε ποιον έχω στείλει μήνυμα πρόσφατα"
        assertEquals(listOf("sms", "chats"), suited(whom))
        assertEquals(
            "SMS, σε ποιους έγραψες, από τον πιο πρόσφατο (2 άτομα):\n- Μαρία Παπαδοπούλου, χθες 21:14: Εντάξει, σε περιμένω.\n- Νίκος Γεωργίου, 25/12 11:30: Χρόνια πολλά ρε φίλε!",
            said("sms", whom),
        )
        assertEquals("AirMesh, σε ποιους έγραψες, από τον πιο πρόσφατο (1 άτομο):\n- Bob, χθες 22:12: Εντάξει, θα είμαι εκεί.", said("chats", whom))
        assertEquals(
            "SMS, who you wrote to, the latest first (2 people):\n- Μαρία Παπαδοπούλου, yesterday 21:14: Εντάξει, σε περιμένω.\n- Νίκος Γεωργίου, 25/12 11:30: Χρόνια πολλά ρε φίλε!",
            said("sms", "Who did I text recently?"),
        )
        // Everybody once, with how many they got and the last of them.
        pocket.lines += ChatLine("Bob", "Φέρνω και καφέ.", Instant.parse("2026-12-29T06:50:00Z"), incoming = false)
        pocket.lines += ChatLine("Κώστας", "Το σχοινί το έχω.", Instant.parse("2026-12-29T06:40:00Z"), incoming = false)
        assertEquals(
            "AirMesh, σε ποιους έγραψες, από τον πιο πρόσφατο (2 άτομα):\n- Bob (2 μηνύματα), σήμερα 08:50: Φέρνω και καφέ.\n- Κώστας, σήμερα 08:40: Το σχοινί το έχω.",
            said("chats", "Σε ποιον έχω γράψει στο AirMesh;"),
        )
        // Of a day, and with nothing sent on it.
        assertEquals("AirMesh, σε ποιους έγραψες, σήμερα, Τρίτη 29 Δεκεμβρίου, από τον πιο πρόσφατο (2 άτομα):\n- Bob, σήμερα 08:50: Φέρνω και καφέ.\n- Κώστας, σήμερα 08:40: Το σχοινί το έχω.", said("chats", "Σε ποιους έγραψα σήμερα στο AirMesh;"))
        assertEquals("SMS, σταλμένα από σένα, σήμερα, Τρίτη 29 Δεκεμβρίου: κανένα.", said("sms", "Σε ποιους έστειλα SMS σήμερα;"))
        // Who wrote to the owner is asked with nearly the same word, and is the other way round.
        assertEquals(
            "SMS, σήμερα, Τρίτη 29 Δεκεμβρίου (3):\n- Μαρία Παπαδοπούλου, σήμερα 08:52, αδιάβαστο: Θα αργήσω 10 λεπτά, κράτα μου θέση.\n" +
                "- ΤΡΑΠΕΖΑ, σήμερα 08:40, αδιάβαστο: Ο κωδικός σας είναι 482913. Ισχύει για 5 λεπτά.\n- COURIER, σήμερα 07:30, αδιάβαστο: Το δέμα σας 55301 παραδίδεται σήμερα 12:00-15:00.",
            said("sms", "Ποιοι μου έστειλαν μήνυμα σήμερα"),
        )
        assertSays("sms", "Ποιος μου έγραψε χθες;", "SMS, χθες, Δευτέρα 28 Δεκεμβρίου (2):", "- Νίκος Γεωργίου, χθες 19:05: Πάμε για καφέ το Σάββατο;")
        assertSays("chats", "Τι μου έστειλαν σήμερα στο AirMesh;", "AirMesh, σήμερα, Τρίτη 29 Δεκεμβρίου (2):", "- Bob, σήμερα 08:47, αδιάβαστο:")
        // Somebody that the box has nothing of is nobody else.
        assertEquals("AirMesh: κανένα μήνυμα από ή προς «Μαρία».", said("chats", "Έχω στείλει μήνυμα στη Μαρία;"))
        assertSays("sms", "Έχω στείλει μήνυμα στη Μαρία;", "SMS, Μαρία Παπαδοπούλου, σταλμένα από σένα (1):", "προς Μαρία Παπαδοπούλου, χθες 21:14")

        // How many went out is a number, and the mesh counts it. Whom they went to, and what they said, is none.
        assertEquals(listOf("mesh"), suited("Πόσα μηνύματα έχω στείλει;"))
        assertEquals(listOf("mesh"), suited("How many messages have I sent?"))
        assertEquals(listOf("mesh"), suited("Παραδόθηκαν όλα τα μηνύματά μου;"))
        listOf(whom, "Σε ποιον έχω στείλει μήνυμα στο AirMesh;", "Who have I sent messages to lately?", "Τι έχω γράψει στον Bob στο AirMesh;").forEach {
            assertFalse("mesh" in suited(it), it)
        }
        // And "έχω στείλει" asks about what went out, where "στείλε" has something sent.
        assertEquals(listOf("text"), suited("Στείλε μήνυμα στη Μαρία ότι αργώ"))
        assertEquals(listOf("text"), suited("Μπορείς να στείλεις μήνυμα στη Μαρία ότι αργώ;"))
    }

    @Test
    fun `text messages, of somebody, unread, of a day, and one that is looked for`() {
        assertSays("sms", "Έχω αδιάβαστα μηνύματα;", "SMS, αδιάβαστα (3):", "Μαρία Παπαδοπούλου, σήμερα 08:52, αδιάβαστο: Θα αργήσω 10 λεπτά", "ΤΡΑΠΕΖΑ", "COURIER")
        assertEquals(
            "SMS, Μαρία Παπαδοπούλου (2):\n- Μαρία Παπαδοπούλου, σήμερα 08:52, αδιάβαστο: Θα αργήσω 10 λεπτά, κράτα μου θέση.\n- προς Μαρία Παπαδοπούλου, χθες 21:14: Εντάξει, σε περιμένω.",
            said("sms", "Τι μου έγραψε η Μαρία;"),
        )
        assertEquals("SMS, Νίκος Γεωργίου, σταλμένα από σένα (1):\n- προς Νίκος Γεωργίου, 25/12 11:30: Χρόνια πολλά ρε φίλε!", said("sms", "Τι έγραψα στον Νίκο;"))
        assertEquals("SMS, με αυτές τις λέξεις (1):\n- ΤΡΑΠΕΖΑ, σήμερα 08:40, αδιάβαστο: Ο κωδικός σας είναι 482913. Ισχύει για 5 λεπτά.", said("sms", "Βρες το μήνυμα με τον κωδικό"))
        assertSays("sms", "Ποιο μήνυμα είναι για το δέμα;", "COURIER, σήμερα 07:30", "55301")
        assertSays("sms", "Τι SMS πήρα χθες;", "SMS, χθες, Δευτέρα 28 Δεκεμβρίου (2):", "Νίκος Γεωργίου, χθες 19:05: Πάμε για καφέ το Σάββατο;", "Μαμά, χθες 13:20")
        assertSays("sms", "Δείξε μου τα τελευταία SMS", "SMS, τα τελευταία (6):", "+306900000000, 27/12 10:02")
        assertSays("sms", "Do I have any unread text messages?", "SMS, unread (3):", "today 08:52, unread:")
        // Whoever asks what somebody wrote is not told what everybody else wrote.
        assertEquals("SMS: κανένα μήνυμα από ή προς «Κατερίνα».", said("sms", "Τι μου έγραψε η Κατερίνα;"))
        assertEquals("SMS: nothing from or to \"Anna\".", said("sms", "Do I have messages from Anna?"))
        // A day is no name, although Greek writes both with a capital.
        assertSays("sms", "Τι SMS πήρα την Τρίτη;", "Τρίτη 29 Δεκεμβρίου (3):")
    }

    @Test
    fun `the messages of AirMesh are another box than the text messages`() {
        assertEquals("AirMesh, αδιάβαστα (2):\n- Bob, σήμερα 08:47, αδιάβαστο: Έφτασα στο καταφύγιο, όλα καλά.\n- Κώστας, σήμερα 08:31, αδιάβαστο: Φέρε και το σχοινί αν μπορείς.", said("chats", "Έχω αδιάβαστα στο AirMesh;"))
        assertSays("chats", "Τι μου έγραψε ο Bob;", "AirMesh, Bob (3):", "προς Bob, χθες 22:12: Εντάξει, θα είμαι εκεί.", "Ξεκινάμε στις 7")
        assertSays("chats", "Τι λένε οι συνομιλίες μου;", "AirMesh, τα τελευταία (4):", "Carl, χθες 20:05: See you at the hut tomorrow.")
        assertEquals("AirMesh: κανένα μήνυμα από ή προς «Μαρία».", said("chats", "Τι μου έγραψε η Μαρία;"))
        assertEquals("SMS: κανένα μήνυμα από ή προς «Bob».", said("sms", "Τι μου έγραψε ο Bob;"))
        // A task that names one kind is for that kind, and one that names none is for both.
        assertEquals(listOf("chats"), suited("Έχω αδιάβαστα στο AirMesh;"))
        assertEquals(listOf("sms"), suited("Δείξε μου τα τελευταία SMS"))
        assertEquals(listOf("sms", "chats"), suited("Έχω αδιάβαστα μηνύματα;"))
        assertEquals(listOf("notifications"), suited("Τι μου έγραψε η Μαρία στο Viber;"))
        // How many went out and arrived is in the numbers of the mesh.
        assertEquals(listOf("mesh"), suited("Πόσα μηνύματα έχω στείλει;"))
        assertEquals(listOf("mesh"), suited("Παραδόθηκαν όλα τα μηνύματά μου;"))
    }

    @Test
    fun `calls that were missed, made, and with somebody`() {
        assertEquals("Κλήσεις, αναπάντητες (2):\n- Μαμά, σήμερα 08:15, αναπάντητη\n- +302107770123, χθες 17:42, αναπάντητη", said("calls", "Έχω αναπάντητες κλήσεις;"))
        assertEquals("Calls, missed (2):\n- Μαμά, today 08:15, missed\n- +302107770123, yesterday 17:42, missed", said("calls", "Did I miss any calls?"))
        assertEquals("Κλήσεις, προς εσένα, σήμερα, Τρίτη 29 Δεκεμβρίου (1):\n- Μαμά, σήμερα 08:15, αναπάντητη", said("calls", "Ποιος με πήρε τηλέφωνο σήμερα;"))
        // Talking takes a call that was answered.
        assertEquals("Κλήσεις, Μαμά, που απαντήθηκαν, η τελευταία:\n- Μαμά, 27/12 12:00, εξερχόμενη, 14 λεπ. 5 δευτ.", said("calls", "Πότε μίλησα τελευταία φορά με τη μαμά;"))
        assertEquals("Κλήσεις, Μαμά, που απαντήθηκαν (1):\n- Μαμά, 27/12 12:00, εξερχόμενη, 14 λεπ. 5 δευτ.", said("calls", "Πότε μίλησα με τη μαμά;"))
        assertEquals("Κλήσεις, Γιώργος Παππάς, που απαντήθηκαν, η τελευταία:\n- Γιώργος Παππάς, 22/12 09:48, εξερχόμενη, 1 λεπ. 35 δευτ.", said("calls", "Έχω καιρό να μιλήσω με τον Γιώργο;"))
        assertEquals("Κλήσεις, που απαντήθηκαν, σήμερα, Τρίτη 29 Δεκεμβρίου: καμία.", said("calls", "Με πόσους έχω μιλήσει σήμερα στο τηλέφωνο;"))
        assertEquals("Κλήσεις, προς εσένα, η τελευταία:\n- Μαμά, σήμερα 08:15, αναπάντητη", said("calls", "Ποιος με πήρε τελευταίος;"))
        assertEquals("Calls, the last one:\n- Μαμά, today 08:15, missed", said("calls", "What was my last call?"))
        assertEquals("Κλήσεις, αναπάντητες, σήμερα, Τρίτη 29 Δεκεμβρίου (1):\n- Μαμά, σήμερα 08:15, αναπάντητη", said("calls", "Μπορείς να μου πεις αν έχω χάσει καμιά κλήση σήμερα"))
        assertSays("calls", "Δείξε μου τις τελευταίες κλήσεις", "Κλήσεις, οι τελευταίες (7):", "Νίκος Γεωργίου, χθες 14:10, εισερχόμενη, 4 λεπ. 32 δευτ.", "+302310555000, 27/12 19:31, την απέρριψες")
        assertEquals("Κλήσεις, Μαμά, προς εσένα (1):\n- Μαμά, σήμερα 08:15, αναπάντητη", said("calls", "Με πήρε η μαμά;"))
        assertEquals("Κλήσεις: καμία με «Κατερίνα» στο αρχείο.", said("calls", "Με πήρε η Κατερίνα;"))
        assertEquals(listOf("nearby"), suited("Who is in range?"), "A range is nothing that rang")
    }

    @Test
    fun `who it is mostly is counted, and not listed`() {
        assertEquals(
            "Κλήσεις, προς εσένα, πρώτα οι πιο συχνοί (4 στο αρχείο, από 27/12):\n" +
                "- Νίκος Γεωργίου: 1 φορά, 5 λεπτά συνολικά, τελευταία χθες 14:10\n" +
                "- Μαμά: 1 φορά, τελευταία σήμερα 08:15\n- +302107770123: 1 φορά, τελευταία χθες 17:42\n- +302310555000: 1 φορά, τελευταία 27/12 19:31",
            said("calls", "Ποιος μου τηλεφωνεί πιο συχνά;"),
        )
        assertEquals(
            "Calls, that were answered, the most frequent first (4 in the log since 22/12):\n" +
                "- Μαμά: once, 14 minutes in all, the last one 27/12 12:00\n- Νίκος Γεωργίου: once, 5 minutes in all, the last one yesterday 14:10\n" +
                "- Γιώργος Παππάς: once, 2 minutes in all, the last one 22/12 09:48\n- Μαρία Παπαδοπούλου: once, 1 minute in all, the last one yesterday 11:05",
            said("calls", "Who do I talk to most on the phone?"),
        )
        assertSays("calls", "Ποιον παίρνω πιο συχνά;", "Κλήσεις, που έκανες εσύ, πρώτα οι πιο συχνοί (3 στο αρχείο, από 22/12):")
        // Somebody that the task names is not counted against the others.
        assertEquals("Κλήσεις, Μαμά, προς εσένα (1):\n- Μαμά, σήμερα 08:15, αναπάντητη", said("calls", "Πόσες φορές με πήρε η μαμά;"))
        assertEquals(emptyList(), suited("Ποιος τραγουδιστής έχει πουλήσει πιο πολλούς δίσκους;"))
        assertEquals(emptyList(), suited("Με καλεί η γειτόνισσα σε πάρτι, τι να της πάω;"), "To be invited is not to be rung")
    }

    @Test
    fun `messages that wait for an answer are those of people who wrote last`() {
        // A bank and a courier send under a name, and nobody answers those.
        assertEquals(
            "SMS, που δεν έχεις απαντήσει (4):\n- Μαρία Παπαδοπούλου, σήμερα 08:52, αδιάβαστο: Θα αργήσω 10 λεπτά, κράτα μου θέση.\n" +
                "- Νίκος Γεωργίου, χθες 19:05: Πάμε για καφέ το Σάββατο;\n- Μαμά, χθες 13:20: Πάρε ψωμί όταν γυρίσεις.\n" +
                "- +306900000000, 27/12 10:02: Your parcel is waiting. Reply YES to confirm.",
            said("sms", "Ποια μηνύματα δεν έχω απαντήσει;"),
        )
        assertEquals(said("sms", "Ποια μηνύματα δεν έχω απαντήσει;"), said("sms", "Έχω αναπάντητα μηνύματα;"))
        assertSays("chats", "Σε ποιους δεν έχω απαντήσει;", "AirMesh, που δεν έχεις απαντήσει (3):", "- Bob, σήμερα 08:47", "- Κώστας, σήμερα 08:31", "- Carl, χθες 20:05")
        assertSays("sms", "Which text messages have I not answered?", "SMS, that you have not answered (4):")
        assertEquals("SMS, Νίκος Γεωργίου, που δεν έχεις απαντήσει (1):\n- Νίκος Γεωργίου, χθες 19:05: Πάμε για καφέ το Σάββατο;", said("sms", "Ποια μηνύματα του Νίκου δεν έχω απαντήσει;"))
        assertEquals(listOf("calls"), suited("Έχω αναπάντητες;"), "Calls that nobody took are said with another ending")
        assertEquals(listOf("calls"), suited("Έχω αναπάντητα τηλεφωνήματα;"))
        assertEquals(emptyList(), suited("Ποια ερωτήματα της φυσικής δεν έχουν απαντηθεί;"))
        assertEquals(said("chats", "Σε ποιους δεν έχω απαντήσει;"), said("chats", "Χρωστάω απάντηση σε κανέναν;"))
        assertEquals(emptyList(), suited("Τι είπε ο πρωθυπουργός για τους φόρους;"))
        assertEquals(emptyList(), suited("Το κινητό λέει ότι δεν έχει χώρο, τι σημαίνει;").filter { it == "sms" || it == "chats" })
    }

    @Test
    fun `the last one is one, and the last few are a few`() {
        assertEquals("SMS, το τελευταίο:\n- Μαρία Παπαδοπούλου, σήμερα 08:52, αδιάβαστο: Θα αργήσω 10 λεπτά, κράτα μου θέση.", said("sms", "Για δες ποιος μου έστειλε τελευταίος μήνυμα"))
        assertEquals("AirMesh, the last one:\n- Bob, today 08:47, unread: Έφτασα στο καταφύγιο, όλα καλά.", said("chats", "Who was it that messaged me last on AirMesh?"))
        assertEquals("SMS, από σένα, το τελευταίο:\n- προς Μαρία Παπαδοπούλου, χθες 21:14: Εντάξει, σε περιμένω.", said("sms", "Ποιο ήταν το τελευταίο SMS που έστειλα;"))
        assertSays("sms", "Δείξε μου τα τελευταία SMS", "SMS, τα τελευταία (6):")
    }

    @Test
    fun `the next appointment is one, and what comes next is several`() {
        // What has begun already is not the next one.
        val next = "Το επόμενο στο ημερολόγιο:\n- Τρίτη 29 Δεκεμβρίου, 10:30–11:15 Οδοντίατρος (Ιατρείο Παππά, Σόλωνος 12)"
        assertEquals(next, said("calendar", "Πότε είναι το επόμενο ραντεβού μου;"))
        assertEquals(next, said("calendar", "Ποιο είναι το επόμενο ραντεβού μου;"))
        assertEquals("Next in the calendar:\n- Tuesday 29 December, 10:30–11:15 Οδοντίατρος (Ιατρείο Παππά, Σόλωνος 12)", said("calendar", "When is my next appointment?"))
        assertSays("calendar", "Τι έχω στο ημερολόγιο;", "Τα επόμενα στο ημερολόγιο:", "Οδοντίατρος", "Τραπέζι στους γονείς")
        assertSays("calendar", "Τι έχω την επόμενη εβδομάδα;", "Δευτέρα 4 Ιανουαρίου 2027 έως Κυριακή 10 Ιανουαρίου 2027")
    }

    @Test
    fun `when somebody is up, and which town they are near to`() {
        assertEquals(said("alarm", "Πότε χτυπάει το ξυπνητήρι;"), said("alarm", "Τι ώρα ξυπνάω αύριο;"))
        assertEquals(said("location", "Πού είμαι;"), said("location", "Κοντά σε ποια πόλη είμαι;"))
        assertEquals(emptyList(), suited("Γιατί ξυπνάω στις 3 τη νύχτα;"))
        assertEquals(emptyList(), suited("Ποια είναι η κοντινότερη πόλη στο Παρίσι;"))
        assertEquals(emptyList(), suited("Τι ώρα ξυπνάνε τα κοτόπουλα;"))
    }

    @Test
    fun `somebody in the contacts, by what was asked about them`() {
        assertEquals("Μαρία Παπαδοπούλου: τηλέφωνο +30 697 123 4567.", said("contacts", "Ποιο είναι το τηλέφωνο της Μαρίας;"))
        assertEquals("Γιώργος Παππάς: email pappas@example.org.", said("contacts", "Το email του Γιώργου Παππά;"))
        assertEquals("Νίκος Γεωργίου: γενέθλια Πέμπτη 31 Δεκεμβρίου, σε 2 μέρες.", said("contacts", "Πότε έχει γενέθλια ο Νίκος;"))
        assertEquals("Anna Schmidt: phone +49 30 5550 1234.", said("contacts", "What is Anna's phone number?"))
        assertEquals("Anna Schmidt: email anna.schmidt@example.org.", said("contacts", "What is Anna's email?"))
        assertEquals("Anna Schmidt: birthday Tuesday 5 January 2027, in 7 days, turning 39.", said("contacts", "When is Anna’s birthday?"))
        assertEquals("Μαμά: τηλέφωνο +30 210 555 0199 ή +30 693 555 0177.", said("contacts", "Το τηλέφωνο της μαμάς;"))
        assertEquals("Μαμά: δεν έχει αποθηκευμένα γενέθλια.", said("contacts", "Πότε έχει γενέθλια η Μαμά;"))
        assertEquals("Γενέθλια που έρχονται:\n- Anna Schmidt: Τρίτη 5 Ιανουαρίου 2027, σε 7 μέρες, κλείνει τα 39", said("contacts", "Ποιος έχει γενέθλια τον Ιανουάριο;"))
        assertEquals("Έχεις 6 επαφές.", said("contacts", "Πόσες επαφές έχω;"))
        assertEquals("Δεν βρήκα επαφή με αυτό το όνομα. Το κινητό έχει 6 επαφές.", said("contacts", "Ποιο είναι το τηλέφωνο του Κώστα;"))
        // An office is no contact of most, and what it is called is written in capitals or without one.
        assertEquals(emptyList(), suited("Ποιο είναι το τηλέφωνο του ΕΚΑΒ;"))
        assertEquals(emptyList(), suited("Ποιο είναι το τηλέφωνο της αστυνομίας;"))
        assertEquals(listOf("contacts"), suited("Το email του Γιώργου Παππά;"), "Mail that is asked for is not mail that came")
    }

    @Test
    fun `what apps say at the top of the screen`() {
        assertSays("notifications", "Τι ειδοποιήσεις έχω;", "Ειδοποιήσεις αυτή τη στιγμή (4):", "Viber · Ελένη: Έρχεσαι το βράδυ; (09:02)", "WhatsApp · Οικογένεια: Μπαμπάς: Κυριακή τραπέζι στο χωριό (07:55)")
        assertEquals("Ειδοποιήσεις από Viber (1):\n- Viber · Ελένη: Έρχεσαι το βράδυ; (09:02)", said("notifications", "Έχω κάτι στο Viber;"))
        assertEquals("Ειδοποιήσεις από Telegram: καμία.", said("notifications", "Έχω κάτι στο Telegram;"))
        assertEquals("Ειδοποιήσεις από email (1):\n- Gmail · Λογαριασμός ρεύματος: Ο λογαριασμός Δεκεμβρίου είναι 86,40 €, λήξη 15/1. (08:20)", said("notifications", "Έχω νέα email;"))
        assertSays("notifications", "Do I have any notifications?", "Notifications right now (4):")
        // From somebody, and from something that is no person.
        assertEquals("Ειδοποιήσεις από Viber, Ελένη (1):\n- Viber · Ελένη: Έρχεσαι το βράδυ; (09:02)", said("notifications", "Τι μου έγραψε η Ελένη στο Viber;"))
        assertEquals("Ειδοποιήσεις από Viber, «Μαρία»: καμία.", said("notifications", "Τι μου έγραψε η Μαρία στο Viber;"))
        assertSays("notifications", "Έχω καμιά ειδοποίηση από το ρεύμα;", "(1):", "Λογαριασμός ρεύματος")
        // A bank is no table, although the two begin alike in Greek.
        assertEquals("Ειδοποιήσεις από «τράπεζα»: καμία.", said("notifications", "Έχω καμιά ειδοποίηση από την τράπεζα;"))
        assertEquals(listOf("apps"), suited("Έχω εγκατεστημένο το Viber;"), "Whether an app is there is another question")

        // A phone has to let the app look, apart from the switch of the tool.
        pocket.notes = null
        assertFalse(tool("notifications").ready())
    }

    @Test
    fun `where the phone is, and what it feels`() {
        assertEquals(
            "Βρίσκεσαι στις 37,9755° Β, 23,7348° Α, με ακρίβεια 12 μέτρων. Το υψόμετρο είναι περίπου 92 μέτρα, όπως το δίνουν οι δορυφόροι. Η πόλη: Αθήνα.",
            said("location", "Πού είμαι;"),
        )
        assertTrue(said("location", "Σε τι υψόμετρο είμαι;").startsWith("Το υψόμετρο είναι περίπου 92 μέτρα"), "What was asked for comes first")
        assertSays("location", "Where am I right now?", "You are at 37.9755° N, 23.7348° E, to within 12 metres.", "The town: Athens.")
        // Outside a town: the nearest one, and which way it lies. And when the phone saw it, if that was a while ago.
        pocket.spot = Spot(38.95, 22.5, Instant.parse("2026-12-29T06:40:00Z"))
        assertEquals(
            "Βρίσκεσαι στις 38,95° Β, 22,5° Α. Η πιο κοντινή πόλη που ξέρω: Λαμία, 8,2 χλμ νοτιοδυτικά από εδώ. Το κινητό είδε τελευταία φορά πού είναι στις 08:40.",
            said("location", "Πού είμαι;"),
        )
        pocket.spot = null
        assertSays("location", "Πού είμαι;", "Το κινητό δεν ξέρει πού βρίσκεται αυτή τη στιγμή.")

        assertEquals("Η μπαταρία είναι στο 67% και δεν φορτίζει. Έχει θερμοκρασία 28,5 °C.", said("battery", "Πόση μπαταρία έχω;"))
        assertEquals("The battery is at 67% and is not charging. It is 28.5 °C warm.", said("battery", "How much battery is left?"))
        // Of a day, only what the task names of it: at a place, or with somebody. And where that is on another day, this is said first.
        assertEquals("Αύριο, Τετάρτη 30 Δεκεμβρίου το πρωί:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)", said("calendar", "Τι έχω αύριο το πρωί στο γραφείο;"))
        assertEquals("Αύριο, Τετάρτη 30 Δεκεμβρίου:\n- 13:30–14:30 Φαγητό με τη Μαρία", said("calendar", "Τι έχω αύριο με τη Μαρία;"))
        assertEquals(
            "Κάτι τέτοιο δεν υπάρχει στο ημερολόγιο για αύριο, Τετάρτη 30 Δεκεμβρίου. Αυτά υπάρχουν:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 13:30–14:30 Φαγητό με τη Μαρία",
            said("calendar", "Έχω κάτι αύριο με τον οδοντίατρο;"),
        )
        // What is named to say when is not what is asked for.
        assertEquals("Αύριο, Τετάρτη 30 Δεκεμβρίου:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 13:30–14:30 Φαγητό με τη Μαρία", said("calendar", "Τι έχω αύριο μετά τη σύσκεψη;"))
        assertEquals("Μαμά: δεν έχει αποθηκευμένα γενέθλια.", said("contacts", "Πότε έχει γενέθλια η μαμά;"))
        assertEquals(listOf("battery"), suited("Γιατί δεν φορτίζει το κινητό;"), "Why this phone does not charge is about this phone")
        // What empties it is nothing that the battery tells: that is said, and nobody guesses.
        assertEquals(
            "Η μπαταρία είναι στο 67% και δεν φορτίζει. Έχει θερμοκρασία 28,5 °C.\nΤι την αδειάζει δεν φαίνεται από εδώ. Το Android δείχνει πόσο ξόδεψε κάθε εφαρμογή, στις Ρυθμίσεις › Μπαταρία.",
            said("battery", "Γιατί αδειάζει τόσο γρήγορα η μπαταρία μου;"),
        )
        assertEquals(
            "The battery is at 67% and is not charging. It is 28.5 °C warm.\nWhat empties it cannot be seen from here. Android lists what each app has used, in Settings › Battery.",
            said("battery", "What is draining my battery?"),
        )
        assertEquals(emptyList(), suited("Γιατί αδειάζουν οι μπαταρίες των ηλεκτρικών αυτοκινήτων;"), "The batteries of cars are not this one")
        assertEquals(emptyList(), sure("Φτάνει η μπαταρία μέχρι το βράδυ;"), "And whether it lasts until the evening is still weighed")
        assertEquals("Σήμερα ως τώρα: 3482 βήματα, περίπου 2,6 χλμ.", said("steps", "Πόσα βήματα έκανα σήμερα;"))
        assertEquals("Today so far: 3482 steps, about 2.6 km.", said("steps", "How many steps today?"))
        listOf("How many steps did I take today?", "How many steps have I made so far?", "How many steps did I get today?").forEach { task ->
            assertTrue(runBlocking { tool("steps").sure(task) }, task)
        }
        pocket.walk = Walk(12_480, Instant.parse("2026-12-29T05:30:00Z"), wholeDay = false)
        assertSays("steps", "Πόσα βήματα έκανα σήμερα;", "Από τις 07:30, που άρχισα να μετράω: 12.480 βήματα, περίπου 9,4 χλμ.")
        pocket.walk = null
        assertEquals("Αυτό το κινητό δεν μετρά βήματα.", said("steps", "Πόσα βήματα έκανα σήμερα;"))

        assertEquals(
            "Το πάνω μέρος του κινητού δείχνει βορειοανατολικά, στις 47°. Ο βορράς είναι 47° αριστερά από εκεί. Κράτα το οριζόντια και μακριά από μέταλλα.",
            said("compass", "Πού είναι ο βορράς;"),
        )
        assertSays("compass", "Which way am I facing?", "The top of the phone points north-east, at 47°. North is 47° to the left of that.")
        assertEquals("Φως: 320 lux, φωτισμός δωματίου. Πίεση αέρα: 1013,2 hPa. Το κινητό δεν έχει αισθητήρα για: θερμοκρασία, υγρασία.", said("sensors", "Πόσο φως έχει εδώ μέσα;"))
        assertEquals(listOf("sensors"), suited("Τι αισθητήρες έχει το κινητό μου;"))
        pocket.feel = Feel(heading = 300.0)
        assertSays("compass", "Πού είναι ο βορράς;", "βορειοδυτικά, στις 300°. Ο βορράς είναι 60° δεξιά από εκεί.")
        pocket.feel = Feel()
        assertEquals("Αυτό το κινητό δεν έχει πυξίδα.", said("compass", "Πού είναι ο βορράς;"))
    }

    @Test
    fun `the phone as a machine, its connections, its alarm clock and its apps`() {
        assertEquals(
            "Google Pixel 8, Android 14. Αποθηκευτικός χώρος: 38 GB ελεύθερα από 128 GB. Μνήμη: 2,9 GB ελεύθερα από 8 GB. Ανοιχτό εδώ και 2 μέρες και 13 ώρες.",
            said("device", "Πόσο χώρο έχω ελεύθερο στο κινητό;"),
        )
        assertSays("device", "Τι κινητό έχω;", "Google Pixel 8, Android 14.")
        assertSays("device", "How much free space does my phone have?", "Storage: 38 GB free of 128 GB.", "Switched on for 2 days and 13 h.")
        assertEquals(
            "Wi-Fi: ανοιχτό και συνδεδεμένο. Δεδομένα κινητής: διαθέσιμα. Bluetooth: ανοιχτό. Λειτουργία πτήσης: κλειστή. Στο ίντερνετ βγαίνει από το Wi-Fi.",
            said("network", "Είμαι συνδεδεμένος στο wifi;"),
        )
        assertSays("network", "Είναι ανοιχτό το Bluetooth;", "Bluetooth: ανοιχτό.")
        pocket.links = Links(wifiOn = false, wifiConnected = false, mobileConnected = false, bluetoothOn = true, flightMode = true, through = "")
        assertEquals("Wi-Fi: off. Mobile data: not there. Bluetooth: on. Flight mode: on. There is no way to the internet right now.", said("network", "Am I connected to Wi-Fi?"))
        // The password of a Wi-Fi is in the notes, if anywhere.
        assertEquals(listOf("notes"), suited("Ποιος είναι ο κωδικός του wifi στο εξοχικό;"))

        assertEquals("Το επόμενο ξυπνητήρι χτυπά αύριο, Τετάρτη 30 Δεκεμβρίου, στις 07:00: σε 21 ώρες και 45 λεπτά.", said("alarm", "Τι ώρα χτυπάει το ξυπνητήρι;"))
        assertEquals("The next alarm rings tomorrow, Wednesday 30 December, at 07:00: in 21 hours and 45 minutes.", said("alarm", "When is my next alarm?"))
        // Where the owner is shown a button for it, an alarm is got ready by another tool. Where nobody is, this one says that it only reads.
        assertEquals(listOf("timer"), suited("Βάλε ξυπνητήρι στις 7"))
        val reading = Hands.all(CannedWeb(), zone = { pocket.zone }, clock = { pocket.now }, phone = Phone(alarms = pocket.phone.alarms)).first { it.name == "alarm" }
        assertTrue(reading.suits("Βάλε ξυπνητήρι στις 7"))
        assertTrue(runBlocking { reading.use(reading.asked("", "Βάλε ξυπνητήρι στις 7")) }.startsWith("Δεν μπορώ να βάλω ή να αλλάξω ξυπνητήρι, μόνο να το διαβάσω. "))
        pocket.alarm = null
        assertEquals("Δεν υπάρχει ρυθμισμένο ξυπνητήρι.", said("alarm", "Τι ώρα χτυπάει το ξυπνητήρι;"))

        assertEquals("Ναι, η εφαρμογή «Viber» είναι εγκατεστημένη.", said("apps", "Έχω εγκατεστημένο το Viber;"))
        assertEquals("Yes, \"Spotify\" is installed.", said("apps", "Is Spotify installed?"))
        assertEquals(
            "12 εφαρμογές που ανοίγουν: AirMesh, Gmail, Spotify, Viber, Αριθμομηχανή, Κάμερα, Μηνύματα, Ραδιόφωνο, Ρολόι, Συλλογή, Τηλέφωνο, Χάρτες.",
            said("apps", "Ποιες εφαρμογές έχω;"),
        )
    }

    @Test
    fun `who is in reach of AirMesh, and what the mesh has done`() {
        assertEquals("Σε εμβέλεια του AirMesh τώρα (3): Bob και Κώστας απευθείας; Carl μέσω άλλων κινητών.", said("nearby", "Ποιος είναι κοντά μου τώρα;"))
        assertEquals("In reach of AirMesh right now (3): Bob and Κώστας directly; Carl through other phones.", said("nearby", "Who is in range?"))
        assertTrue(said("nearby", "Είναι ο Bob κοντά;").startsWith("Ναι. Σε εμβέλεια"))
        assertTrue(said("nearby", "Is Carl near?").startsWith("Yes. In reach"))
        assertTrue(said("nearby", "Είναι η Μαρία κοντά;").startsWith("Όχι, «Μαρία» δεν είναι σε εμβέλεια. Σε εμβέλεια"))
        pocket.near.clear()
        assertEquals("Κανείς δεν είναι σε εμβέλεια του AirMesh αυτή τη στιγμή.", said("nearby", "Ποιος είναι κοντά μου τώρα;"))

        assertEquals(
            "AirMesh σε αυτό το κινητό: έστειλες 42 μηνύματα, έφτασαν τα 39 και 3 είναι ακόμη στον δρόμο. Έλαβες 57. " +
                "Το κινητό μετέφερε 128 μηνύματα άλλων και κρατά 4 από αυτά τώρα. Γράφεις με 5 άτομα και το κινητό έχει συναντήσει 9 κινητά.",
            said("mesh", "Στατιστικά του πλέγματος"),
        )
        assertSays("mesh", "How many messages has my phone carried for others?", "The phone carried 128 messages of other people, and holds 4 of them right now.")
        // What went out is counted for good, and whether it arrived is known of what is still in a conversation. So fifteen
        // sent of which the owner has deleted every one are not fifteen of which none arrived.
        pocket.tally = Tally(sent = 15, delivered = 0, waiting = 0, received = 4, relayed = 0, carrying = 0, contacts = 1, known = 2)
        assertEquals(
            "AirMesh σε αυτό το κινητό: έχεις στείλει 15 μηνύματα συνολικά. Κανένα τους δεν υπάρχει πια σε συνομιλία, οπότε δεν κρατιέται αν έφτασαν. Έλαβες 4. " +
                "Το κινητό μετέφερε 0 μηνύματα άλλων και κρατά 0 από αυτά τώρα. Γράφεις με 1 άτομο και το κινητό έχει συναντήσει 2 κινητά.",
            said("mesh", "Πόσα μηνύματα έχω στείλει;"),
        )
        pocket.tally = Tally(sent = 15, delivered = 6, waiting = 2, received = 4, relayed = 0, carrying = 0, contacts = 1, known = 2)
        assertSays(
            "mesh", "Πόσα μηνύματα έχω στείλει;",
            "έχεις στείλει 15 μηνύματα συνολικά. Από τα 8 που υπάρχουν ακόμη στις συνομιλίες σου, έφτασαν τα 6 και 2 είναι ακόμη στον δρόμο. Έλαβες 4.",
        )
        assertSays("mesh", "How many messages have I sent?", "you have sent 15 messages in all. Of the 8 that are still in your conversations, 6 arrived and 2 are still on their way. You received 4.")
        pocket.tally = Tally(sent = 0, delivered = 0, waiting = 0, received = 0, relayed = 0, carrying = 0, contacts = 0, known = 0)
        assertSays("mesh", "Στατιστικά του πλέγματος", "έστειλες 0 μηνύματα, έφτασαν τα 0 και 0 είναι ακόμη στον δρόμο.")
    }

    @Test
    fun `what was noted is kept, found by other words, and forgotten when asked`() {
        assertEquals("Το σημείωσα: «ο κωδικός της πόρτας είναι 4821».", said("notes", "Θυμήσου ότι ο κωδικός της πόρτας είναι 4821"))
        assertEquals("Noted: \"the bins are collected on Tuesdays\".", said("notes", "Remember that the bins are collected on Tuesdays."))
        assertEquals("Το σημείωσα: «ο υδραυλικός έρχεται Πέμπτη στις 10».", said("notes", "Σημείωσε: ο υδραυλικός έρχεται Πέμπτη στις 10"))
        // What begins with "remember" is kept, whatever it goes on to say.
        assertEquals("Το σημείωσα: «η Μαρία εξήγησε γιατί δεν θα έρθει».", said("notes", "Θυμήσου ότι η Μαρία εξήγησε γιατί δεν θα έρθει"))
        assertEquals(6, pocket.jots.count { it.list.isEmpty() })
        // Found by what it is about, in the words of whoever asks.
        assertEquals("Από τις σημειώσεις σου:\n- Το αυτοκίνητο είναι παρκαρισμένο στο 3ο υπόγειο, θέση 47 (χθες)", said("notes", "Πού έχω παρκάρει το αυτοκίνητο;"))
        assertEquals("Από τις σημειώσεις σου:\n- Ο κωδικός του wifi στο εξοχικό είναι kalokairi2024 (20/12)", said("notes", "Ποιος είναι ο κωδικός του wifi στο εξοχικό;"))
        assertSays("notes", "Θυμάσαι τι σου είπα για το αυτοκίνητο;", "3ο υπόγειο, θέση 47")
        assertSays("notes", "Δείξε μου τις σημειώσεις μου", "Οι σημειώσεις σου (6):", "kalokairi2024", "4821")
        assertEquals("Έσβησα τη σημείωση: «Ο κωδικός του wifi στο εξοχικό είναι kalokairi2024».", said("notes", "Ξέχνα τον κωδικό του wifi"))
        assertEquals(5, pocket.jots.count { it.list.isEmpty() })
        assertTrue(pocket.jots.none { "kalokairi" in it.text })
    }

    @Test
    fun `what begins with remember is kept, and by one tool only`() {
        // An appointment at five that is to be remembered is nothing to look up in the calendar, and so on.
        listOf(
            "ΘΥΜΉΣΟΥ ΌΤΙ ΤΟ ΡΑΝΤΕΒΟΎ ΕΊΝΑΙ ΣΤΙΣ 5", "Θυμήσου ότι η μπαταρία του αυτοκινήτου θέλει αλλαγή", "Θυμήσου ότι ο Νίκος έχει γενέθλια στις 31 Δεκεμβρίου",
            "Remember that the guest list has 40 names", "Remember to call mom tomorrow", "Please remember that my locker number is 318", "Θυμήσου να πάρω γάλα",
            "Σημείωσε ότι το Πάσχα πάμε στο χωριό", "Note that the wifi at work is slow",
        ).forEach { task -> assertEquals(listOf("notes"), suited(task), task) }
        // Unless it goes on a list.
        listOf("Σημείωσε στη λίστα για τα ψώνια: γάλα και αυγά", "Σημείωσε στα ψώνια αλεύρι", "Note down on the shopping list: tape", "Remember to buy milk, put it on my list")
            .forEach { task -> assertEquals(listOf("lists"), suited(task), task) }
        assertEquals("Έβαλα στη λίστα «ψώνια»: αλεύρι. Τώρα έχει 4.", said("lists", "Σημείωσε στα ψώνια αλεύρι"))
        assertEquals("Put on the list \"shopping\": tape. It has 5 things now.", said("lists", "Note down on the shopping list: tape"))
        assertEquals("Το σημείωσα: «το wifi του γραφείου είναι grafeio5G».", said("notes", "Να θυμάσαι ότι το wifi του γραφείου είναι grafeio5G"))
        assertEquals("Noted: \"my locker number is 318\".", said("notes", "Please remember that my locker number is 318"))
        // Whoever asks what was noted bids nothing, with the same word.
        assertSays("notes", "Θυμάσαι τι σου είπα για το wifi του γραφείου;", "Από τις σημειώσεις σου:", "grafeio5G")
        assertEquals("From your notes:\n- my locker number is 318 (today)", said("notes", "What is my locker number?"))
        // Asked with the word for noting, and without "my".
        assertEquals("From your notes:\n- my locker number is 318 (today)", said("notes", "What did I note about the locker?"))
        assertSays("notes", "Τι είχα σημειώσει για το wifi του γραφείου;", "Από τις σημειώσεις σου:", "grafeio5G")
        assertSays("notes", "Τι σημείωσα για το γραφείο;", "Από τις σημειώσεις σου:", "grafeio5G")
        listOf("What are my notes?", "Read me my notes", "Τι έχω στις σημειώσεις μου;", "Διάβασε μου τις σημειώσεις").forEach { task ->
            assertTrue(said("notes", task).let { it.startsWith("Your notes (") || it.startsWith("Οι σημειώσεις σου (") }, task)
            assertTrue(runBlocking { tool("notes").sure(task) }, task)
        }
        assertTrue(runBlocking { tool("notes").sure("What did I note about the locker?") })
    }

    @Test
    fun `lists are added to, shown, and things taken off them`() {
        assertEquals("Η λίστα «ψώνια» (3):\n- γάλα\n- ψωμί\n- καφές", said("lists", "Τι έχει η λίστα με τα ψώνια;"))
        assertEquals("Έβαλα στη λίστα «ψώνια»: αυγά. Υπήρχαν ήδη: γάλα, ψωμί. Τώρα έχει 4.", said("lists", "Πρόσθεσε γάλα, ψωμί και αυγά στη λίστα για τα ψώνια"))
        assertEquals("Έσβησα από τη λίστα «ψώνια»: γάλα. Έμειναν:\n- ψωμί\n- καφές\n- αυγά", said("lists", "Σβήσε το γάλα από τη λίστα με τα ψώνια"))
        assertEquals("Έβαλα στη λίστα «εκκρεμότητες»: να πληρώσω το ρεύμα. Τώρα έχει 1.", said("lists", "Βάλε στις εκκρεμότητες: να πληρώσω το ρεύμα"))
        assertEquals("Η λίστα «εκκρεμότητες» (1):\n- να πληρώσω το ρεύμα", said("lists", "Τι εκκρεμότητες έχω;"))
        assertEquals("Οι λίστες σου:\n- ψώνια (3)\n- εκκρεμότητες (1)", said("lists", "Ποιες λίστες έχω;"))
        assertEquals("Put on the list \"shopping\": batteries, tape. It has 5 things now.", said("lists", "Add batteries and tape to the shopping list"))
        assertSays("lists", "What's on my shopping list?", "The list \"shopping\" (5):", "- batteries\n- tape")
        assertEquals("Άδειασα τη λίστα «ψώνια»: έσβησα 5.", said("lists", "Άδειασε τη λίστα με τα ψώνια"))
        assertEquals("Η λίστα «ψώνια» είναι άδεια. Οι λίστες σου: εκκρεμότητες.", said("lists", "Τι έχει η λίστα με τα ψώνια;"))
        // A list of the owner's own keeps its name as it was written.
        assertEquals("Έβαλα στη λίστα «ταξίδι»: αντηλιακό. Τώρα έχει 1.", said("lists", "Πρόσθεσε αντηλιακό στη λίστα για το ταξίδι"))
        assertEquals("Η λίστα «ταξίδι» (1):\n- αντηλιακό", said("lists", "Τι έχει η λίστα για το ταξίδι;"))
        // Notes and lists are kept in one place and do not show each other's.
        assertEquals(2, pocket.jots.count { it.list.isEmpty() })
    }

    @Test
    fun `holidays, feasts and days are counted from the day of the phone`() {
        assertEquals(
            "Κυριακή του Πάσχα: Κυριακή 2 Μαΐου 2027, σε 124 μέρες, αργία.\nΓύρω του: Καθαρά Δευτέρα 15 Μαρτίου, Μεγάλη Παρασκευή 30 Απριλίου, Δευτέρα του Πάσχα 3 Μαΐου, Αγίου Πνεύματος 21 Ιουνίου.",
            said("holidays", "Πότε είναι το Πάσχα;"),
        )
        assertSays("holidays", "Πότε είναι το Πάσχα το 2028;", "Κυριακή 16 Απριλίου 2028, σε 474 μέρες")
        assertSays("holidays", "When is Easter next year?", "Easter Sunday: Sunday 2 May 2027, in 124 days, a public holiday.")
        assertEquals("Καθαρά Δευτέρα: Δευτέρα 15 Μαρτίου 2027, σε 76 μέρες, αργία.", said("holidays", "Είναι αργία την Καθαρά Δευτέρα;"))
        assertSays("holidays", "Ποιες είναι οι αργίες του 2027;", "Αργίες στην Ελλάδα, 2027:", "- Παρασκευή 1 Ιανουαρίου: Πρωτοχρονιά", "- Δευτέρα 21 Ιουνίου: Αγίου Πνεύματος (αργία για δημόσιο, τράπεζες και σχολεία)", "- Κυριακή 26 Δεκεμβρίου")
        assertEquals("Τετάρτη 30 Δεκεμβρίου 2026: δεν είναι αργία. Η επόμενη μετά: Πρωτοχρονιά, Παρασκευή 1 Ιανουαρίου 2027.", said("holidays", "Είναι αργία αύριο;"))
        assertSays("holidays", "Τι αργίες έχει ο Μάιος;", "Αργίες στην Ελλάδα, Μάιος 2027:", "Πρωτομαγιά (τέτοια χρονιά μεταφέρεται με υπουργική απόφαση)")
        assertSays("holidays", "Πότε είναι το Πάσχα των Καθολικών;", "Κυριακή 28 Μαρτίου 2027, σε 89 μέρες, δεν είναι επίσημη αργία.")
        assertSays("holidays", "Τι γιορτάζουμε την 25η Μαρτίου;", "Πέμπτη 25 Μαρτίου 2027, σε 86 μέρες, αργία")

        assertEquals("Πέμπτη 25 Μαρτίου 2027: σε 86 μέρες από σήμερα (2 μήνες και 25 μέρες).", said("dates", "Πόσες μέρες έμειναν μέχρι τις 25 Μαρτίου;"))
        assertEquals("Sunday 14 February 2027: in 47 days from today (6 weeks and 5 days).", said("dates", "How many days until 14 February?"))
        assertEquals("Σάββατο 17 Νοεμβρίου 1973: πριν από 19400 μέρες (53 χρόνια, 1 μήνας και 12 μέρες).", said("dates", "Τι μέρα ήταν στις 17 Νοεμβρίου 1973;"))
        assertEquals("From Monday 1 March 2027 to Tuesday 15 June 2027 is 106 days (3 months and 14 days).", said("dates", "How many days between 1 March and 15 June?"))
        assertEquals("Σήμερα είναι Τρίτη 29 Δεκεμβρίου 2026, η μέρα 363 του χρόνου, εβδομάδα 53.", said("dates", "Τι μέρα είναι σήμερα;"))
        assertEquals("Παρασκευή 12 Φεβρουαρίου 2027: σε 45 μέρες από σήμερα (6 εβδομάδες και 3 μέρες).", said("dates", "Τι μέρα είναι σε 45 μέρες;"))
        assertSays("dates", "Πόσων χρονών είναι κάποιος που γεννήθηκε στις 14/3/1990;", "36 χρόνια, 9 μήνες και 15 μέρες")
        assertEquals("Φεβρουάριος 2028: ο μήνας έχει 29 μέρες.", said("dates", "Πόσες μέρες έχει ο Φεβρουάριος του 2028;"))
        assertEquals("Φεβρουάριος 2027: ο μήνας έχει 28 μέρες.", said("dates", "Πόσες μέρες έχει ο Φεβρουάριος;"))
    }

    @Test
    fun `the time elsewhere, the sun and the moon`() {
        assertEquals("Τόκιο: 16:15, Τρίτη 29 Δεκεμβρίου, 7 ώρες μπροστά από εδώ.", said("time", "Τι ώρα είναι στο Τόκιο;"))
        assertEquals("New York: 02:15, Tuesday 29 December, 7 hours behind here.", said("time", "What time is it in New York?"))
        assertEquals("Η ώρα είναι 09:15, Τρίτη 29 Δεκεμβρίου.", said("time", "Τι ώρα είναι;"))
        assertEquals("It is 09:15, Tuesday 29 December.", said("time", "What time is it?"))
        assertEquals("Λονδίνο: 07:15, Τρίτη 29 Δεκεμβρίου, 2 ώρες πίσω από εδώ.\nΣίδνεϊ: 18:15, Τρίτη 29 Δεκεμβρίου, 9 ώρες μπροστά από εδώ.", said("time", "Τι ώρα είναι τώρα στο Λονδίνο και στο Σίδνεϊ;"))
        assertEquals("Δελχί: 12:45, Τρίτη 29 Δεκεμβρίου, 3 ώρες και 30 λεπτά μπροστά από εδώ.", said("time", "Τι ώρα είναι στην Ινδία;"))
        assertEquals("Όταν η ώρα είναι 15:00 εδώ: Τόκιο 22:00.", said("time", "Αν εδώ είναι 15:00 τι ώρα είναι στο Τόκιο;"))
        assertEquals("Όταν η ώρα είναι 09:00 (Νέα Υόρκη): εδώ 16:00.", said("time", "Όταν είναι 9 το πρωί ώρα Νέας Υόρκης, τι ώρα είναι εδώ;"))
        assertEquals("Όταν η ώρα είναι 22:00 εδώ: Σίδνεϊ 07:00 την επόμενη μέρα.", said("time", "Αν εδώ είναι 22:00 τι ώρα είναι στο Σίδνεϊ;"))

        assertEquals(
            "Αθήνα, σήμερα, Τρίτη 29 Δεκεμβρίου: ο ήλιος ανατέλλει στις 07:40 και δύει στις 17:13. Η μέρα κρατά 9 ώρες και 33 λεπτά. Φως υπάρχει από τις 07:11 έως τις 17:43.",
            said("sun", "Τι ώρα δύει ο ήλιος σήμερα;"),
        )
        assertSays("sun", "Πότε ανατέλλει ο ήλιος αύριο στη Θεσσαλονίκη;", "Θεσσαλονίκη, αύριο, Τετάρτη 30 Δεκεμβρίου: ο ήλιος ανατέλλει στις 07:5")
        assertSays("sun", "When is sunset in London on 21 June?", "London, Monday 21 June 2027: the sun rises at 04:4", "The day is 16 hours and 3")
        assertSays("sun", "Πότε έχει πανσέληνο;", "Η σελήνη τώρα: φθίνων αμφίκυρτος, φωτισμένο το 71%.", "Επόμενη πανσέληνος: Παρασκευή 22 Ιανουαρίου 2027 στις 14:1", "Επόμενη νέα σελήνη: Πέμπτη 7 Ιανουαρίου 2027 στις 22:2")
    }

    @Test
    fun `units, loans and interest`() {
        assertEquals("26,2 μίλια = 42,1648 χιλιόμετρα", said("units", "Πόσα χιλιόμετρα είναι 26,2 μίλια;"))
        assertEquals("26.2 miles = 42.1648 kilometres", said("units", "How many kilometres are 26.2 miles?"))
        assertEquals("350 °F = 176,667 °C", said("units", "Μετάτρεψε 350 Φαρενάιτ σε Κελσίου"))
        assertEquals("70 °F = 21,1111 °C", said("units", "Πόσο είναι 70 Φαρενάιτ;"))
        assertEquals("2 εκτάρια = 20 στρέμματα", said("units", "Πόσα στρέμματα είναι 2 εκτάρια;"))
        assertEquals("450 λεπτά = 7,5 ώρες", said("units", "Πόσες ώρες είναι 450 λεπτά;"))
        assertEquals("100 χλμ/ώρα = 62,1371 μίλια την ώρα", said("units", "100 km/h σε mph"))
        assertEquals("180 pounds = 81.6466 kilos", said("units", "Convert 180 pounds to kg"))

        assertEquals(
            "Δάνειο 100.000 με 4,5% για 20 χρόνια: δόση 632,65 τον μήνα, σε 240 δόσεις. Συνολικά 151.836, από τα οποία 51.836 είναι τόκοι. Με σταθερό επιτόκιο, χωρίς έξοδα και εισφορές.",
            said("loan", "Πόση δόση βγαίνει για δάνειο 100.000 ευρώ με 4,5% σε 20 χρόνια;"),
        )
        assertSays("loan", "What is the monthly payment on a 15,000 loan at 7% over 5 years?", "297.02 a month, in 60 instalments. 17,821.20 in all, of which 2,821.20 is interest.")
        assertSays("loan", "Στεγαστικό 150 χιλιάδες με επιτόκιο 3,8 για 25 έτη", "Δάνειο 150.000 με 3,8% για 25 χρόνια: δόση 775,28 τον μήνα")
        assertEquals(
            "5.000 με 3% τον χρόνο για 10 χρόνια: στο τέλος 6.719,58, από τα οποία 1.719,58 είναι τόκοι. Με ανατοκισμό μία φορά τον χρόνο, πριν από τον φόρο.",
            said("loan", "Αν βάλω 5.000 ευρώ στην τράπεζα με 3% για 10 χρόνια, πόσα θα έχω;"),
        )
        assertEquals("Τόκος για 1.200 με 5% τον χρόνο για 8 μήνες: 40, δηλαδή 1.240 συνολικά. Απλός τόκος, πριν από τον φόρο.", said("loan", "Τι τόκο θα πάρω για 1.200 ευρώ με 5% σε 8 μήνες;"))
        assertSays("loan", "Δάνειο 10.000 ευρώ με 5%", "Για να το υπολογίσω χρειάζομαι για πόσα χρόνια ή μήνες.")
    }

    @Test
    fun `chance is drawn and not thought up`() {
        val luck = Luck(Random(7))
        fun drawn(task: String): String = runBlocking { luck.use(task) }.also { assertTrue(luck.suits(task), task) }
        val faces = (1..600).map { drawn("Ρίξε ένα ζάρι").removePrefix("Το ζάρι έφερε: ").toInt() }
        assertEquals((1..6).toSet(), faces.toSet())
        assertTrue((1..6).all { face -> faces.count { it == face } in 60..140 }, faces.groupingBy { it }.eachCount().toString())
        assertTrue(Regex("The dice show: [1-6] and [1-6], which makes ([2-9]|1[0-2])").matches(drawn("Roll two dice.")))
        assertTrue(Regex("Τα ζάρια έφεραν: [1-6] και [1-6] και [1-6], σύνολο [0-9]+").matches(drawn("Ρίξε τρία ζάρια")))
        assertEquals(setOf("Το κέρμα έδειξε: κορώνα", "Το κέρμα έδειξε: γράμματα"), (1..40).map { drawn("Κορώνα ή γράμματα;") }.toSet())
        assertTrue((1..200).map { drawn("Διάλεξε έναν αριθμό από 1 έως 50").removePrefix("Αριθμός από 1 έως 50: ").toInt() }.let { it.min() == 1 && it.max() == 50 })
        assertTrue(Regex("A number from 10 to 20: (1[0-9]|20)").matches(drawn("Pick a random number between 10 and 20")))
        assertEquals(
            setOf("Άννα", "Βασίλης", "Γιώργος"),
            (1..60).map { drawn("Διάλεξε στην τύχη: Άννα, Βασίλης ή Γιώργος").removePrefix("Η κλήρωση ανάμεσα σε 3 έβγαλε: ") }.toSet(),
        )
        // A password of the length that was asked for, with every kind of sign in it.
        val password = drawn("Φτιάξε μου έναν δυνατό κωδικό με 20 χαρακτήρες").removePrefix("Κωδικός με 20 χαρακτήρες: ")
        assertEquals(20, password.length)
        assertTrue(password.any { it.isLowerCase() } && password.any { it.isUpperCase() } && password.any { it.isDigit() } && password.any { !it.isLetterOrDigit() }, password)
        val joker = Regex("Αριθμοί για Τζόκερ: ([0-9, ]+) και τζόκερ ([0-9]+)").matchEntire(drawn("Δώσε μου αριθμούς για το Τζόκερ"))!!
        val five = joker.groupValues[1].split(", ").map { it.toInt() }
        assertTrue(five.size == 5 && five.toSet().size == 5 && five == five.sorted() && five.all { it in 1..45 } && joker.groupValues[2].toInt() in 1..20, joker.value)
    }

    @Test
    fun `letters are counted, and texts sorted and turned`() {
        assertEquals("In \"strawberry\", the letter \"r\" is there 3 times.", said("words", "How many times is the letter r in strawberry?"))
        assertEquals("Στο «θάλασσα» το γράμμα «α» υπάρχει 3 φορές.", said("words", "Πόσες φορές υπάρχει το γράμμα α στη λέξη θάλασσα;"))
        assertEquals("Η λέξη «ηλεκτροεγκεφαλογράφημα» έχει 22 γράμματα.", said("words", "Πόσα γράμματα έχει η λέξη ηλεκτροεγκεφαλογράφημα;"))
        assertEquals("Το κείμενο έχει 8 λέξεις, 36 γράμματα και 45 χαρακτήρες (38 χωρίς τα κενά), σε 2 προτάσεις.", said("words", "Πόσες λέξεις έχει αυτό το κείμενο: Η γάτα κοιμάται στον καναπέ. Ο σκύλος παίζει."))
        assertEquals("Με τη σειρά: Άννα, αχλάδι, ζάχαρη, κεράσι, μήλο", said("words", "Βάλε σε αλφαβητική σειρά: μήλο, αχλάδι, κεράσι, Άννα, ζάχαρη"))
        assertEquals("In order: 3, 7, 12, 45", said("words", "Sort these numbers: 12, 3, 45, 7"))
        assertEquals("Ανάποδα: αρέμηλακ", said("words", "Γράψε ανάποδα τη λέξη «καλημέρα»"))
        // Capitals as Greek writes them: without the accent, with the two dots, and the "or" that keeps its own.
        assertEquals("Με κεφαλαία: ΚΑΛΗ ΧΡΟΝΙΑ ΣΕ ΟΛΟΥΣ, Ή ΜΗΠΩΣ ΟΧΙ; ΤΟ ΡΟΛΟΙ ΤΗΣ ΜΑΪΟΥ", said("words", "Γράψε με κεφαλαία: καλή χρονιά σε όλους, ή μήπως όχι; Το ρολόι της Μαΐου"))
        assertEquals("In capitals: HAPPY NEW YEAR", said("words", "Write in capitals: happy new year"))
    }

    @Test
    fun `a copy of the app that was made without a tool says so`() = runBlocking {
        // The copy for phones that refuse an app from outside their store which reads text messages or notifications.
        val plain = Hands.all(
            CannedWeb(), zone = { pocket.zone }, clock = { pocket.now },
            phone = Phone(open = { false }, people = pocket.phone.people, leftOut = setOf("sms", "notifications")),
        )
        val sms = plain.first { it.name == "sms" }
        val notifications = plain.first { it.name == "notifications" }
        // Nothing is closed about them, so nobody is sent to a switch that is not there.
        assertTrue(sms.ready() && notifications.ready())
        assertTrue(sms.personal && notifications.personal)
        listOf("Έχω αδιάβαστα SMS;", "Τι μου έγραψε η Μαρία στο SMS;", "Do I have any unread text messages?").forEach { task ->
            assertTrue(sms.sure(task), task)
            assertEquals(
                if (isGreek(task)) "Αυτή η έκδοση του AirMesh δεν διαβάζει SMS. Τα διαβάζει η πλήρης έκδοση της εφαρμογής."
                else "This copy of AirMesh does not read text messages. The full copy of the app does.",
                Aside.bare(sms.use(sms.asked("", task))), task,
            )
        }
        listOf("Τι ειδοποιήσεις έχω;", "Έχω κάτι καινούργιο στο Viber;", "What notifications do I have?").forEach { task ->
            assertTrue(notifications.sure(task), task)
            assertEquals(
                if (isGreek(task)) "Αυτή η έκδοση του AirMesh δεν διαβάζει ειδοποιήσεις. Τις διαβάζει η πλήρης έκδοση της εφαρμογής."
                else "This copy of AirMesh does not read notifications. The full copy of the app does.",
                Aside.bare(notifications.use(notifications.asked("", task))), task,
            )
        }
        // A phone that has nothing of the kind, like a tablet without a telephone, has no such tool at all.
        assertEquals(emptyList(), Hands.all(CannedWeb(), phone = Phone()).filter { it.name in setOf("sms", "notifications") })
        // And a copy that has them is the one that everything else here is about.
        assertTrue(pocket.hands().first { it.name == "sms" }.use("unread").startsWith("SMS, "))
    }

    @Test
    fun `a tool that its owner keeps closed says so and reads nothing`() {
        val shut = Pocket(shut = hashSetOf("calendar", "sms", "notes"))
        val hands = shut.hands()
        assertEquals(listOf("calendar", "sms", "notes"), hands.filter { !it.ready() }.map { it.name })
        // It is still for the tasks that it is for: whoever asks is told that it is closed, and not something made up.
        val calendar = hands.first { it.name == "calendar" }
        assertTrue(calendar.suits("Τι έχω αύριο;"))
        assertEquals("Το εργαλείο «Ημερολόγιο» είναι κλειστό. Άνοιξέ το από τα εργαλεία του πράκτορα και ρώτα με ξανά.", calendar.closed(true))
        assertEquals("The tool \"Calendar\" is switched off. Switch it on in the tools of the agent and ask me again.", calendar.closed(false))
        // And it does not look at what is on the phone to find out: a note is found by its words only when notes are open.
        assertFalse(hands.first { it.name == "notes" }.suits("Πού έχω παρκάρει το αυτοκίνητο;"))
        assertFalse(calendar.suits("Πότε είναι το ΚΤΕΟ;"))
        assertTrue(pocket.hands().first { it.name == "notes" }.suits("Πού έχω παρκάρει το αυτοκίνητο;"))
    }
}
