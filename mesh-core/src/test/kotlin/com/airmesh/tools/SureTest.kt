package com.airmesh.tools

import com.airmesh.agents.ToolException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Which tasks a tool of the phone answers by itself, without a model being asked: those that are all
 * about its one thing. And which it does not, however much they sound like it.
 */
class SureTest {
    private val pocket = Pocket()
    private val tools = pocket.hands(World.web()).filter { it.narrow }

    private fun suited(task: String): List<String> = tools.filter { it.suits(task) }.map { it.name }

    private fun sure(task: String): List<String> = runBlocking { tools.filter { it.sure(task) }.map { it.name } }

    private fun names(written: String): List<String> = written.split(' ').filter { it.isNotEmpty() }

    @Test
    fun `a task that is all about one thing of the phone is known to the tool for it`() {
        Asking.clear.forEach { (task, expected) -> assertEquals(names(expected), sure(task), task) }
        // Every tool is sure of something, and of the tasks that it is shown to a model with.
        assertEquals(tools.map { it.name }.toSet(), Asking.clear.flatMap { names(it.second) }.toSet())
        tools.forEach { tool -> tool.shown.forEach { (task, _) -> assertTrue(runBlocking { tool.sure(task) }, "${tool.name} is not sure of: $task") } }
    }

    @Test
    fun `what only sounds like the phone is never answered by a tool alone`() {
        // How many days a month has is counted, whoever asks.
        val counted = listOf("Πόσες μέρες έχει ο Φεβρουάριος;")
        Asking.traps.forEach { task -> assertEquals(if (task in counted) listOf("dates") else emptyList(), sure(task), task) }
        // The few that a tool is offered for, a model decides.
        assertEquals(
            listOf(
                // Where a place lies that this phone has never heard of is looked up, if a model takes the name for that of a place.
                "Πότε έχει γενέθλια ο Μότσαρτ;" to "contacts", "Πού είναι η Ελάτη;" to "place", "Where is Mount Everest?" to "place",
                "Πού είναι ο βορράς στον χάρτη;" to "compass", "Τι υψόμετρο έχει ο Όλυμπος;" to "place", "What is the humidity in a rainforest?" to "sensors",
                "Έχω ίντερνετ στο σπίτι αλλά είναι αργό, τι φταίει;" to "network", "Έχω εγκατεστημένα Windows 10, να κάνω αναβάθμιση;" to "apps",
                "Τι πρέπει να έχει μια λίστα για ταξίδι;" to "lists", "Πόσες μέρες έχει ο Φεβρουάριος;" to "dates", "My phone battery drains fast, why?" to "battery",
                "Why is my wifi slow?" to "network",
            ),
            Asking.traps.mapNotNull { task -> suited(task).takeIf { it.isNotEmpty() }?.let { task to it.joinToString(" ") } },
        )
        // And whatever a model makes of those, nothing is written down and nothing is forgotten.
        val kept = pocket.jots.toList()
        Asking.traps.forEach { task ->
            tools.filter { it.suits(task) }.forEach { tool ->
                try {
                    runBlocking { tool.use(tool.asked("", task)) }
                } catch (e: ToolException) {
                    // A name that no map knows: a model is told so, in these words.
                    assertEquals("place", tool.name, e.message)
                }
            }
        }
        assertEquals(kept, pocket.jots)
    }

    @Test
    fun `what asks for something to be made of what one tool reads has that tool read, and is answered by nobody alone`() = runBlocking {
        fun fed(task: String): List<String> = runBlocking { tools.filter { it.feeds(task) }.map { it.name } }
        Asking.fed.forEach { (task, expected) ->
            assertEquals(listOf(task), Clauses.of(task, tools), "One thing: what is to be made of it is no thing of its own")
            assertEquals(emptyList(), sure(task), "What the tool reads is no answer to: $task")
            assertEquals(names(expected), fed(task), task)
            // The tool has something to read for it, as the task is written.
            assertTrue(tools.first { it.name == expected }.let { it.asked(task, task).isNotBlank() }, task)
        }
        // A tool is sure of a task, or reads for it, and never both. And what only sounds like the phone has nothing read
        // without a model being asked: which calendar the Maya had is not in this one.
        (Asking.all + Asking.traps + Asking.clear.map { it.first } + Asking.orders + Asking.unshared).forEach { task ->
            assertTrue(sure(task).intersect(fed(task).toSet()).isEmpty(), "$task: sure ${sure(task)}, and read for ${fed(task)}")
            assertTrue(suited(task).containsAll(fed(task)), task)
        }
        Asking.traps.forEach { task -> assertEquals(emptyList(), fed(task), task) }
        // Whatever is to be kept or done is no question about what was read.
        listOf("Θυμήσου ότι πρέπει να βγάλω συμπέρασμα για την μπαταρία", "Σημείωσε: κανόνες για το πρόγραμμά μου", "Βάλε ξυπνητήρι στις 7 γιατί έχω ραντεβού").forEach { task ->
            assertEquals(emptyList(), fed(task), task)
        }
    }

    @Test
    fun `what only asks what to do about the thing before it is nothing to look up`() {
        listOf(
            "να πουλήσω", "να πουλήσω τώρα", "αξίζει να αγοράσω τώρα", "πρέπει να ανησυχώ", "να το κρατήσω ή να το πουλήσω", "θα προλάβω", "μήπως να περιμένω",
            "should I sell", "is it worth buying now", "should I worry", "do I need to hurry",
        ).forEach { assertTrue(leaning(it), it) }
        listOf(
            "θα κερδίσει ο Ολυμπιακός", "να πάρω ομπρέλα", "αξίζει να αγοράσω δολάρια", "τι να δω στο σινεμά", "πόσο κάνει το ευρώ", "θα βρέξει αύριο",
            "πρέπει να δηλώσω τα κρυπτονομίσματα στην εφορία", "should I buy Tesla shares now", "what is the weather", "will Arsenal win",
        ).forEach { assertTrue(!leaning(it), it) }
    }

    @Test
    fun `a tool is only sure of a task that it is for`() {
        (Asking.all + Asking.traps + Asking.clear.map { it.first } + Asking.twofold.map { it.first }).forEach { task ->
            assertTrue(suited(task).containsAll(sure(task)), task)
        }
    }

    @Test
    fun `a tool that is closed is as sure as an open one, and has looked at nothing for it`() {
        val shut = Pocket(tools.map { it.name }.toHashSet())
        val closed = shut.hands().filter { it.narrow }
        // Whoever is somebody on the phone, a closed tool does not know: it is sure of what needs no name.
        val named = listOf("sms", "chats", "calls", "contacts", "calendar", "notes", "notifications", "apps", "dial", "text", "message", "open")
        Asking.clear.forEach { (task, expected) ->
            val sure = runBlocking { closed.filter { it.sure(task) }.map { it.name } }
            // Which of the two that write to somebody a message is for, only an open one knows: it has looked whom the phone knows.
            val writing = listOf("text", "message")
            assertTrue((names(expected) + if (names(expected).any { it in writing }) writing else emptyList()).containsAll(sure), "$task: $sure")
            assertTrue(sure.containsAll(names(expected).filter { it !in named }), "$task: $sure")
        }
        assertTrue(closed.filter { it.personal }.none { it.ready() })
    }

    @Test
    fun `what one verb asks of several tools is shared between them, each with its own words`() = runBlocking {
        Asking.shared.forEach { (task, expected) ->
            assertEquals(expected, Sure.of(task, tools).map { (tool, share) -> tool.name to share }, task)
            // Each of them can do something with its share, and nothing is written for it.
            expected.forEach { (name, share) -> assertTrue(tools.first { it.name == name }.asked(share, share).isNotBlank(), "$task / $name") }
        }
        // What somebody knows all of is theirs alone, and what nobody knows all of their share of is nobody's.
        (Asking.unshared + Asking.traps + Asking.clear.map { it.first } + Asking.all).forEach { task ->
            val sure = Sure.of(task, tools)
            assertTrue(sure.all { it.second == task }, "$task: " + sure.map { it.first.name to it.second })
            assertEquals(tools.filter { it.sure(task) }, sure.map { it.first }, task)
        }
        assertEquals(emptyList(), Sure.of("", tools))
    }

    @Test
    fun `a task that asks one thing after another is taken apart where a new request begins`() {
        Asking.twofold.forEach { (task, expected) ->
            val things = Clauses.of(task, tools)
            assertEquals(expected.map { it.first }, things, task)
            expected.forEach { (thing, tools) -> assertEquals(names(tools), sure(thing), "$task / $thing") }
        }
        // One thing stays one, as most tasks are, and so does a text that only has many sentences.
        (Asking.all + Asking.traps + Asking.clear.map { it.first }).forEach { task ->
            val things = Clauses.of(task)
            assertTrue(things.isNotEmpty() && things.size <= 4 && things.none { it.isBlank() }, task)
            if (things.size == 1) assertEquals(task.trim(), things.single())
        }
        assertEquals(listOf(""), Clauses.of(""))
        assertEquals(listOf("και"), Clauses.of(" και "))
        val long = "Πήγα στην αγορά. Τι να πω. Πού να ήξερα. Πώς έγινε αυτό. Τι κρίμα. Ποιος το περίμενε."
        assertEquals(listOf(long), Clauses.of(long), "More than four is a story and not a list of requests")
    }
}
