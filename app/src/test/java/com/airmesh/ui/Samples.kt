package com.airmesh.ui

import com.airmesh.agents.Call
import com.airmesh.agents.Credit
import com.airmesh.agents.Deed
import com.airmesh.agents.Offer
import com.airmesh.agents.Fit
import com.airmesh.agents.Habits
import com.airmesh.agents.Mind
import com.airmesh.agents.ModelFile
import com.airmesh.agents.Refusal
import com.airmesh.agents.Stage
import com.airmesh.agents.Standing
import com.airmesh.agents.Step
import com.airmesh.data.Account
import com.airmesh.data.Accounts
import com.airmesh.mesh.PublicCode
import com.airmesh.ui.model.AgentsState
import com.airmesh.ui.model.Bubble
import com.airmesh.ui.model.ChatLine
import com.airmesh.ui.model.ChatsState
import com.airmesh.ui.model.Contact
import com.airmesh.ui.model.ConversationState
import com.airmesh.ui.model.CrewLine
import com.airmesh.ui.model.Day
import com.airmesh.ui.model.LeadLine
import com.airmesh.ui.model.ModelLine
import com.airmesh.ui.model.Neighbour
import com.airmesh.ui.model.OwnCard
import com.airmesh.ui.model.PartLine
import com.airmesh.ui.model.Person
import com.airmesh.ui.model.Presence
import com.airmesh.ui.model.RadarState
import com.airmesh.ui.model.SettingsState
import com.airmesh.ui.model.StatsState
import com.airmesh.ui.model.TaskLine
import com.airmesh.ui.model.TaskState
import com.airmesh.tools.Pocket
import com.airmesh.ui.model.ToolLine
import com.airmesh.ui.model.toolsOf
import com.airmesh.ui.model.ToolsState
import com.airmesh.ui.model.toLine
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** People and messages to fill the screens with. */
object Samples {
    val now: Long = LocalDateTime.of(2026, 5, 20, 21, 40).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR

    const val KEY = "4165 0545 8811 8918 8019"
    val card = OwnCard("Οδυσσέας", "6980 2105 3947 3765 5167")
    val accounts = Accounts(
        known = listOf(
            Account("Οδυσσέας", PublicCode.parse(card.key)!!, "one.db"), Account("Πηνελόπη", PublicCode.parse(KEY)!!, "two.db"),
        ),
    )

    val radar = RadarState(
        searching = true,
        neighbours = listOf(
            Neighbour("a1", "Αριάδνη", Presence.Linked, false, 0.12f, open = true),
            Neighbour("b2", "Νίκος", Presence.Linked, false, 0.45f, open = true),
            Neighbour("c3", "Orestis", Presence.Linked, false, 0.7f),
            Neighbour("d4", "Ελένη", Presence.Via(listOf("Νίκος")), false, 1f, "b2", open = true),
            Neighbour("e5", "Zoe", Presence.Unknown, true, 0.62f),
            Neighbour("f6", "Λεωνίδας", Presence.Unknown, false, 0.8f, outdated = true),
        ),
    )

    val chats = ChatsState(
        loaded = true,
        neighbours = radar.neighbours,
        searching = true,
        lines = listOf(
            ChatLine(1, "Αριάδνη", "Τέλεια, έρχομαι κι εγώ! Πού ακριβώς είστε;", "", now - 20_000, 3, null, Presence.Linked, false),
            ChatLine(2, "Νίκος", "Στείλε μου όταν φτάσεις στο λιμάνι", "", now - 12 * MINUTE, 0, 3, Presence.Linked, false),
            ChatLine(3, "Ελένη", null, "", now - 40 * MINUTE, 0, null, Presence.Via(listOf("Νίκος")), true, tag = "8019"),
            ChatLine(4, "Orestis", "Χάθηκε το σήμα αλλά το μήνυμα θα φτάσει", "", now - 3 * HOUR, 0, 1, Presence.Away(now - 2 * HOUR), false),
            ChatLine(5, "Μαρία", "Καληνύχτα", "Να πάρω και ", now - DAY, 0, 2, Presence.Away(now - DAY), false),
            ChatLine(6, "Zoe", "Φέρε τη σκηνή και τους φακούς, θα κάνει κρύο το βράδυ", "", now - 4 * DAY, 0, 0, Presence.Unknown, false, locked = true),
        ),
    )

    private fun bubble(id: Int, text: String, outgoing: Boolean, ago: Long, step: Int = 2, path: List<String> = emptyList()) =
        Bubble(
            "m$id", text, outgoing, now - ago, step, path,
            deliveredAt = (now - ago + 4_000).takeIf { step >= 2 }, readAt = (now - ago + MINUTE).takeIf { step == 3 },
        )

    val conversation = ConversationState(
        loaded = true,
        name = "Αριάδνη",
        presence = Presence.Linked,
        typing = true,
        key = KEY,
        confirmed = true,
        firstUnread = "m8",
        bubbles = listOf(
            bubble(1, "Έφτασες;", true, DAY + 50 * MINUTE, 3),
            bubble(2, "Ναι, μόλις στήσαμε τη σκηνή. Δεν έχει καθόλου σήμα εδώ πάνω", false, DAY + 48 * MINUTE, path = listOf("Νίκος")),
            bubble(3, "Γι' αυτό έχουν φτερά τα μηνύματα", true, DAY + 47 * MINUTE, 3, listOf("Νίκος")),
            bubble(4, "😄", false, DAY + 46 * MINUTE),
            bubble(5, "Κατεβαίνουμε στην παραλία σε λίγο", true, 34 * MINUTE, 3),
            bubble(6, "Θα πάρω νερό και κάτι να φάμε", true, 33 * MINUTE, 3),
            bubble(7, "Να φέρω και την κιθάρα;", true, 33 * MINUTE - 5_000, 2),
            bubble(8, "Εννοείται!", false, 2 * MINUTE),
            bubble(9, "Τέλεια, έρχομαι κι εγώ! Πού ακριβώς είστε;", false, MINUTE),
            bubble(10, "Κάτω από τα βράχια, δίπλα στο εκκλησάκι", true, 20_000, 1),
        ),
    )

    val stats = StatsState(
        sent = 187, received = 214, carried = 96, onBoard = 5,
        week = listOf(
            Triple(12, 9, 2), Triple(25, 31, 6), Triple(38, 44, 21), Triple(19, 22, 14), Triple(6, 4, 0), Triple(11, 8, 3), Triple(14, 17, 9),
        ).mapIndexed { index, (sent, received, carried) -> Day(LocalDate.of(2026, 5, 14 + index), sent, received, carried) },
        people = listOf(
            Person("a1", "Αριάδνη", now - 10_000, 84, 97, 12),
            Person("b2", "Νίκος", now - 12 * MINUTE, 61, 70, 48),
            Person("c3", "Orestis", now - 3 * HOUR, 22, 19, 30),
        ),
    )

    val settings = SettingsState(
        card = card, visible = true, searching = true, links = 3, unlimited = false, notifications = true, version = "3.0",
    )

    // Agents ----------------------------------------------------------------------------------

    private val small = ModelFile("gemma-3-1b-it-Q4_K_M.gguf", "Gemma 3 1B", "Q4_K_M", 806_000_000, 1_150_000_000, Fit.EASY, true)

    /** What somebody may well have switched on after a week with the app. */
    val switchedOn = setOf("calendar", "contacts", "location", "battery", "steps", "alarm", "chats", "notes", "lists")

    val agents = AgentsState(
        loaded = true,
        name = card.name,
        mind = Mind(small, Mind.State.THINKING),
        models = listOf(
            small.toLine(small.file),
            ModelLine("gemma-3-4b-it-Q4_K_M.gguf", "Gemma 3 4B", "Q4_K_M", 2_490_000_000, Fit.TIGHT, true, chosen = false),
            ModelLine("llama-8b-Q8_0.gguf", "Llama 3.1 8B Instruct", "Q8_0", 8_540_000_000, Fit.TOO_BIG, true, chosen = false),
        ),
        habits = Habits(gift = "ταξίδια, ιστορία"),
        tools = ToolsState(online = true, connected = true, tools = tools(online = true)),
        crew = listOf(
            CrewLine(
                "a1", "Αριάδνη", Standing.JOINED, "Gemma 3 4B · Q4_K_M", introduced = true, open = true, crew = 2, near = true,
                hands = listOf("weather", "news", "search", "wikipedia", "page"),
            ),
            CrewLine("b2", "Νίκος", Standing.JOINED, "Qwen3 1.7B · Q4_K_M", introduced = true, open = true, near = true),
            CrewLine("d4", "Ελένη", Standing.JOINED, "Gemma 3 1B · Q4_K_M", introduced = true, open = true),
            CrewLine("c3", "Orestis", Standing.ASKED),
        ),
        leads = listOf(LeadLine("e5", "Zoe", Standing.ASKED, near = true), LeadLine("f6", "Μαρία", Standing.JOINED, near = true)),
        tasks = listOf(
            TaskLine("t1", TRIP, Stage.WAITING, false, now - 2 * MINUTE, parts = 4, answered = 1),
            TaskLine("t2", "Ποιο κατοικίδιο ταιριάζει σε ένα μικρό διαμέρισμα και γιατί;", Stage.DONE, true, now - 3 * HOUR, unseen = true),
            TaskLine("t3", "Γράψε ένα σχέδιο για το πάρτι γενεθλίων της Ελένης", Stage.DONE, false, now - DAY),
            TaskLine("t4", "Σύγκρινε τρεις τρόπους να μάθω κιθάρα", Stage.FAILED, false, now - 2 * DAY),
            TaskLine("t5", "Τι να μαγειρέψω για δέκα άτομα;", Stage.CANCELLED, false, now - 5 * DAY),
        ),
        served = 7,
        servedTasks = listOf(
            TaskLine("s1", "Βρες πού μπορούμε να κατασκηνώσουμε κοντά στη θάλασσα", Stage.WORKING, false, now - MINUTE, from = "Μαρία"),
            TaskLine("s2", "Γράψε τι χρειάζεται ένα φαρμακείο ταξιδιού", Stage.DONE, false, now - 6 * HOUR, from = "Μαρία"),
        ),
        contacts = listOf(
            Contact(1, "Αριάδνη", near = true, heard = true, standing = Standing.JOINED),
            Contact(4, "Orestis", near = true, heard = true, standing = Standing.ASKED),
            Contact(7, "Λεωνίδας", near = true, heard = true),
            Contact(5, "Μαρία", near = false, heard = true),
            Contact(6, "Zoe", near = false, heard = false),
        ),
    )

    /**
     * The tools of the app, with or without a way to the internet, as they are on a phone whose owner has
     * switched [switched] on. Android has said no to [refused], and the phone has nothing for [missing].
     */
    fun tools(
        online: Boolean,
        lent: Set<String> = emptySet(),
        switched: Set<String> = switchedOn,
        refused: Set<String> = emptySet(),
        missing: Set<String> = emptySet(),
        leftOut: Set<String> = emptySet(),
    ): List<ToolLine> = toolsOf(
        Pocket().hands(), online, connected = true,
        crew = if (lent.isEmpty()) emptyList() else listOf(CrewLine("a1", "Αριάδνη", Standing.JOINED, introduced = true, open = true, near = true, hands = lent.toList())),
        switches = switched, granted = { it !in refused }, missing = missing, leftOut = leftOut,
    ).tools

    /** The user keeps the agent off the internet, and somebody whose agent works for them does not. */
    val agentsOffline = agents.copy(
        tools = ToolsState(online = false, connected = true, tools = tools(false, agents.crew.first().hands.toSet()), lenders = listOf("Αριάδνη")),
    )

    private const val TRIP = "Οργάνωσε ένα τριήμερο στη Νάξο για τέσσερις φίλους τον Ιούνιο, με λίγα χρήματα"

    private const val STAY = "**Χώρα Νάξου**, κοντά στο λιμάνι: όλα γίνονται με τα πόδια.\n\n" +
        "- Δύο δίκλινα σε ξενώνα της παλιάς πόλης\n- Διαμέρισμα με κουζίνα στον Άγιο Γεώργιο, δύο βήματα από την παραλία\n\n" +
        "Κλείστε νωρίς, γιατί τον Ιούνιο οι τιμές ανεβαίνουν γρήγορα."

    val task = TaskState(
        loaded = true,
        text = TRIP,
        stage = Stage.WAITING,
        parts = listOf(
            PartLine("p1", "Αριάδνη", false, "Βρες πλοία και ώρες από τον Πειραιά για τη Νάξο τον Ιούνιο.", Step.ACCEPTED, shared = 2),
            PartLine(
                "p2", "Νίκος", false, "Πρότεινε πού να μείνουν τέσσερα άτομα χωρίς πολλά έξοδα.", Step.DONE,
                result = STAY, credit = Credit("Νίκος", "Qwen3 1.7B · Q4_K_M", 48_000),
            ),
            PartLine("p3", "Ελένη", false, "Γράψε τι αξίζει να δουν σε τρεις μέρες.", Step.TRAVELLING),
            PartLine(
                "p4", card.name, true, "Υπολόγισε πόσα χρήματα χρειάζεται ο καθένας.", Step.OWN,
                writing = "Για τρεις μέρες, ο καθένας χρειάζεται περίπου 60 ευρώ για το πλοίο, 75 για τη διαμονή και",
            ),
        ),
        createdAt = now - 2 * MINUTE,
        name = card.name,
        model = small.label,
    )

    val taskDone = task.copy(
        stage = Stage.DONE,
        result = "Τρεις μέρες στη Νάξο για τέσσερις φίλους γίνονται με περίπου 220 ευρώ ο καθένας: πλοίο από τον Πειραιά, " +
            "διαμονή στη Χώρα και βόλτες με το λεωφορείο.\n\n## Πλοία από τον Πειραιά\n\nΤο πρωινό πλοίο φεύγει στις 07:30 και " +
            "φτάνει σε πέντε ώρες. **Κλείστε κατάστρωμα**, που είναι το πιο φθηνό.\n\n## Πού να μείνετε\n\n" + STAY +
            "\n\n## Τι αξίζει να δείτε\n\n1. Την Πορτάρα στο ηλιοβασίλεμα\n2. Το Χαλκί και την Απείρανθο\n3. Την παραλία της Πλάκας",
        parts = listOf(
            task.parts[0].copy(
                step = Step.DONE, result = "Το πρωινό πλοίο φεύγει στις 07:30 και φτάνει σε πέντε ώρες.",
                credit = Credit(
                    "Αριάδνη", "Gemma 3 4B · Q4_K_M", 21_000,
                    listOf(Credit("Orestis", "Gemma 3 1B · Q4_K_M", 64_000), Credit("Zoe", "SmolLM2 1.7B · Q4_K_M", 131_000)),
                ),
            ),
            task.parts[1],
            task.parts[2].copy(step = Step.OWN, refusal = Refusal.BUSY, result = "Την Πορτάρα στο ηλιοβασίλεμα, το Χαλκί και την Απείρανθο."),
            task.parts[3].copy(writing = null, result = "Περίπου 220 ευρώ ο καθένας."),
        ),
        finishedAt = now - 20_000,
        workMs = 96_000,
    )

    /** What the agent got ready, and leaves to its owner to set going. */
    val taskReady = TaskState(
        loaded = true, text = "Στείλε SMS στη Μαρία ότι θα αργήσω 10 λεπτά", stage = Stage.DONE,
        result = "Ετοίμασα SMS προς Μαρία Παπαδοπούλου (+30 697 123 4567): «θα αργήσω 10 λεπτά». Πάτησε το κουμπί από κάτω: " +
            "ανοίγουν τα μηνύματα με το κείμενο γραμμένο, και το στέλνεις εσύ.",
        deeds = listOf(Deed("text", "Μαρία", Deed.Outcome.DONE)),
        offers = listOf(Offer(Offer.Kind.SMS, to = "+30 697 123 4567", name = "Μαρία Παπαδοπούλου", text = "θα αργήσω 10 λεπτά")),
        createdAt = now - 9_000, finishedAt = now - 8_000, workMs = 40, name = card.name, model = small.label,
    )

    /** One of every kind, which no task brings at once. */
    val offers = listOf(
        Offer(Offer.Kind.ALARM, to = "12345", text = "γυμναστήριο", from = 7 * 60 + 30),
        Offer(Offer.Kind.TIMER, text = "μακαρόνια", from = 9 * 60 + 30),
        Offer(Offer.Kind.CALL, to = "+30 210 555 0199", name = "Μαμά"),
        Offer(Offer.Kind.SMS, to = "+30 697 123 4567", name = "Μαρία Παπαδοπούλου", text = "θα αργήσω 10 λεπτά"),
        Offer(Offer.Kind.MESSAGE, to = "3", name = "Bob", text = "ξεκινάμε στις 7"),
        Offer(Offer.Kind.ROUTE, to = "Λευκός Πύργος, Θεσσαλονίκη", name = "Καλαμαριά", text = "w"),
    )

    private const val WEATHER = "Τι καιρό έχει σήμερα στην Ελάτη;"

    /** The agent of the phone alone, looking something up. */
    val taskLooking = TaskState(
        loaded = true, text = WEATHER, stage = Stage.WORKING, using = Call("weather", "Ελάτη"),
        createdAt = now - 8_000, name = card.name, model = small.label,
    )

    val taskLooked = taskLooking.copy(
        stage = Stage.DONE,
        using = null,
        result = "Στην Ελάτη έχει σήμερα **χιόνι** και κρύο: από −3 έως 2 βαθμούς, με ασθενή βόρειο άνεμο. " +
            "Αύριο ο καιρός ανοίγει, με λίγη συννεφιά και έως 5 βαθμούς.",
        deeds = listOf(
            Deed("weather", "Ελάτη", Deed.Outcome.DONE),
            Deed("search", "Ελάτη χιονοδρομικό ανοιχτό σήμερα", Deed.Outcome.DONE, by = "Αριάδνη"),
            Deed("page", "https://www.example.gr/elati/xionodromiko", Deed.Outcome.NOTHING, by = "Αριάδνη"),
        ),
        finishedAt = now - 2_000,
        workMs = 41_000,
    )
}
