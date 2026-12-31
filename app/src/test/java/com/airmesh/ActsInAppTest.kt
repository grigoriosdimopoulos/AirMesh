package com.airmesh

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.provider.AlarmClock
import android.provider.CalendarContract
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import com.airmesh.agents.Asked
import com.airmesh.agents.Deed
import com.airmesh.agents.Offer
import com.airmesh.agents.Stage
import com.airmesh.agents.Standing
import com.airmesh.agents.Step
import com.airmesh.notification.Channels
import com.airmesh.phone.ReminderLink
import com.airmesh.service.ReminderReceiver
import com.airmesh.tools.Phone
import com.airmesh.tools.Speaker
import com.airmesh.ui.model.ToolGroup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/**
 * The tools that do something, in the real app: what happens at once, and what is only got ready and waits
 * for the owner of the phone to tap. The phone is the one of [Pocket], and the chats and reminders are
 * those of the app itself.
 */
class ActsInAppTest : PocketAppTest() {
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java))

    private val acts = listOf("remind", "torch", "sound", "timer", "dial", "text", "message", "event", "open", "navigate")

    /** A phone that wakes apps at the minute they ask for, as every phone does for an app that reminds. */
    @Before
    fun aPhoneThatKeepsTime() = ShadowAlarmManager.setCanScheduleExactAlarms(true)

    /** Gives the agent something to do and stays on the page of the task, where what it got ready is shown. */
    private fun order(text: String): UUID {
        val task = giveTask(text)
        until("the answer is there") { stage(task) == Stage.DONE }
        pass(600)
        return task
    }

    private fun leave() {
        press(R.string.back)
        awaitText(string(R.string.agent_mine))
    }

    private fun ready(task: UUID): List<Offer> = runBlocking { Offer.read(dao.task(task.toString())!!.offers) }

    /** What the phone was asked to open since the last look, the oldest first. */
    private fun opened(): List<Intent> = generateSequence { shadowOf(compose.activity).nextStartedActivity }.toList()

    /** Taps the button of something that was got ready, wherever on the page it is. */
    private fun tapButton(text: String) {
        scrollTo(string(R.string.task_offers))
        press(text)
        pass(300)
    }

    private fun stuck(index: Int = 0) = compose.onAllNodesWithTag("offer-stuck-$index").fetchSemanticsNodes().isNotEmpty()

    /** The times at which the phone is to wake the app for a reminder. */
    private fun wakes() = alarms.scheduledAlarms.filter { ReminderLink.readFrom(shadowOf(it.operation).savedIntent) != null }

    private fun reminded(): List<Notification> = alerts().filter { it.channelId == Channels.REMINDERS }

    private fun text(alert: Notification) = alert.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun athens(day: String, time: String): Long = LocalDate.parse(day).atTime(LocalTime.parse(time)).atZone(pocket.zone).toInstant().toEpochMilli()

    @Test
    fun `nothing is done before the owner says so, and then it is done at once`() {
        moveInAs("Odysseus")
        bringModel()

        opened()

        // Every tool that does something is there, and closed.
        scrollTo(string(R.string.tools_title))
        assertEquals("${string(R.string.tools_group_acts)} | ${string(R.string.tools_open_count, 0, 10)}", counted(ToolGroup.ACTS))
        openTools(ToolGroup.ACTS)
        assertEquals(acts.associateWith { string(R.string.tool_off) }, standings())
        awaitText(string(R.string.tools_acts_text))
        film("tools-acts-closed", 6, 120)
        closeSheet()

        val closed = ask("Άναψε τον φακό")
        assertEquals("Το εργαλείο «Φακός» είναι κλειστό. Άνοιξέ το από τα εργαλεία του πράκτορα και ρώτα με ξανά.", said(closed))
        assertEquals(listOf("torch" to Deed.Outcome.CLOSED), deeds(closed).map { it.tool to it.outcome })
        assertEquals(false, pocket.light)
        assertTrue(said(ask("Πάρε τηλέφωνο τη μαμά")).startsWith("Το εργαλείο «Κλήση» είναι κλειστό."))
        assertTrue(said(ask("Βάλε την ένταση στο 60%")).startsWith("Το εργαλείο «Ένταση και μουσική» είναι κλειστό."))
        assertEquals(40, pocket.loud[Speaker.Stream.MEDIA])
        assertTrue("The model was not asked", minds.brain.thoughts.isEmpty())

        // The light and the loudness are the phone's own, and Android has no question for them.
        openTools(ToolGroup.ACTS)
        flip("torch")
        flip("sound")
        until("it is written down") { switches() == setOf("torch", "sound") }
        assertNull("Android was not asked anything", shadowOf(compose.activity).lastRequestedPermission)
        awaitStanding("torch", R.string.tool_on)
        assertEquals(string(R.string.tool_off), standings()["dial"])
        film("tools-acts-open", 6, 120)
        closeSheet()
        assertTrue(counted(ToolGroup.ACTS), string(R.string.tools_open_count, 2, 10) in counted(ToolGroup.ACTS))

        val lit = ask("Άναψε τον φακό")
        assertEquals("Άναψα τον φακό.", said(lit))
        assertEquals(listOf("torch" to Deed.Outcome.DONE), deeds(lit).map { it.tool to it.outcome })
        assertEquals(true, pocket.light)
        // It has happened: there is nothing left to tap.
        assertTrue(ready(lit).isEmpty())
        assertEquals("Έσβησα τον φακό.", said(ask("Σβήσε τον φακό")))
        assertEquals(false, pocket.light)
        assertEquals("Η ένταση (μουσική και πολυμέσα) είναι τώρα στο 60%, από 40%.", said(ask("Βάλε την ένταση στο 60%")))
        assertEquals(60, pocket.loud[Speaker.Stream.MEDIA])
        assertEquals("Only the music was meant", 80, pocket.loud[Speaker.Stream.RING])

        // The others are still closed, each by itself.
        assertTrue(said(ask("Πάρε τηλέφωνο τη μαμά")).startsWith("Το εργαλείο «Κλήση» είναι κλειστό."))
        assertTrue(minds.brain.thoughts.isEmpty())
        assertTrue("Nothing went to the internet", internet.asked.isEmpty())
        assertTrue("Nothing was opened", opened().isEmpty())
    }

    @Test
    fun `a call and a text message are got ready, and it is the owner who rings and sends`() {
        moveInAs("Odysseus")
        bringModel()
        // Whom to call is looked up among the contacts, which Android asks about.
        openTools(ToolGroup.ACTS)
        flip("dial")
        assertEquals(listOf(Manifest.permission.READ_CONTACTS), answer(Manifest.permission.READ_CONTACTS))
        until("it is written down") { switches() == setOf("dial") }
        awaitStanding("dial", R.string.tool_on)
        // The tool that writes text messages needs the same from Android, and is still closed: its switch was not turned.
        pass(600)
        assertEquals(setOf("dial"), switches())
        assertEquals(string(R.string.tool_off), standings()["text"])
        // Android is not asked a second time for what it has given.
        flip("text")
        until("it is written down") { switches() == setOf("dial", "text") }
        closeSheet()
        opened()

        val call = order("Πάρε τηλέφωνο τη μαμά")
        assertEquals(
            "Ετοίμασα την κλήση προς Μαμά, +30 210 555 0199. Πάτησε το κουμπί από κάτω: ανοίγει το τηλέφωνο με τον αριθμό γραμμένο, " +
                "και την κλήση την ξεκινάς εσύ. Έχει και άλλο αριθμό: +30 693 555 0177.",
            said(call),
        )
        assertEquals(listOf(Offer(Offer.Kind.CALL, to = "+30 210 555 0199", name = "Μαμά")), ready(call))
        scrollTo(string(R.string.task_offers))
        awaitText(string(R.string.offer_call, "Μαμά"))
        film("task-offer-call", 6, 120)
        // Until here nobody was rung, and nothing was asked of the phone.
        assertTrue(opened().isEmpty())

        tapButton(string(R.string.offer_call, "Μαμά"))
        val dialler = opened().single()
        // The dialler with the number in it. The call itself is one more press, there.
        assertEquals(Intent.ACTION_DIAL, dialler.action)
        assertEquals("tel:+302105550199", dialler.dataString)
        assertFalse(stuck())
        leave()

        val sms = order("Στείλε SMS στη Μαρία ότι θα αργήσω 10 λεπτά")
        assertTrue(said(sms), said(sms).startsWith("Ετοίμασα SMS προς Μαρία Παπαδοπούλου, +30 697 123 4567: «Θα αργήσω 10 λεπτά»."))
        assertEquals(listOf(Offer(Offer.Kind.SMS, to = "+30 697 123 4567", name = "Μαρία Παπαδοπούλου", text = "Θα αργήσω 10 λεπτά")), ready(sms))
        assertTrue(opened().isEmpty())
        tapButton(string(R.string.offer_sms, "Μαρία Παπαδοπούλου"))
        val written = opened().single()
        assertEquals(Intent.ACTION_SENDTO, written.action)
        assertEquals("smsto:+306971234567", written.dataString)
        assertEquals("Θα αργήσω 10 λεπτά", written.getStringExtra("sms_body"))
        leave()

        // What was got ready is still there when the task is looked at again, and can be tapped again.
        scrollTo("Πάρε τηλέφωνο τη μαμά")
        tap("Πάρε τηλέφωνο τη μαμά")
        until("the task has its page") { shows(string(R.string.task_title)) }
        tapButton(string(R.string.offer_call, "Μαμά"))
        assertEquals("tel:+302105550199", opened().single().dataString)

        assertTrue("The model was not asked", minds.brain.thoughts.isEmpty())
        assertTrue("Nothing went to the internet", internet.asked.isEmpty())
        // The app has asked Android for neither calls nor messages.
        val asked = app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions!!
        assertFalse(Manifest.permission.CALL_PHONE in asked || Manifest.permission.SEND_SMS in asked)
    }

    /** An app of the phone that opens from the launcher. */
    private fun install(id: String) {
        val packages = shadowOf(app.packageManager)
        packages.installPackage(PackageInfo().apply { packageName = id; applicationInfo = ApplicationInfo().apply { packageName = id } })
        val door = ComponentName(id, "$id.Main")
        packages.addActivityIfNotPresent(door)
        packages.addIntentFilterForActivity(door, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    }

    @Test
    fun `an alarm, a timer, an entry, an app and a way are each a button`() {
        moveInAs("Odysseus")
        bringModel()
        runBlocking { agents.setTools(setOf("timer", "event", "open", "navigate"), true) }
        until("it is written down") { switches() == setOf("timer", "event", "open", "navigate") }
        opened()

        val alarm = order("Ξύπνα με στις 7")
        assertTrue(said(alarm), said(alarm).startsWith("Ετοίμασα ξυπνητήρι για αύριο, Τετάρτη 30 Δεκεμβρίου, στις 07:00. Πάτησε το κουμπί από κάτω"))
        assertEquals(listOf(Offer(Offer.Kind.ALARM, from = 420)), ready(alarm))
        assertTrue("No clock was asked for anything yet", opened().isEmpty())
        scrollTo(string(R.string.task_offers))
        film("task-offer-alarm", 6, 120)
        compose.onAllNodesWithTag("offer-0").onLast().performClick()
        pass(300)
        val clock = opened().single()
        assertEquals(AlarmClock.ACTION_SET_ALARM, clock.action)
        assertEquals(7, clock.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(0, clock.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        leave()

        val timer = order("Βάλε χρονόμετρο 10 λεπτά")
        assertEquals("Ετοίμασα χρονόμετρο για 10 λεπτά. Πάτησε το κουμπί από κάτω και θα ξεκινήσει στο ρολόι του κινητού.", said(timer))
        scrollTo(string(R.string.task_offers))
        compose.onAllNodesWithTag("offer-0").onLast().performClick()
        pass(300)
        val counting = opened().single()
        assertEquals(AlarmClock.ACTION_SET_TIMER, counting.action)
        assertEquals(600, counting.getIntExtra(AlarmClock.EXTRA_LENGTH, -1))
        leave()

        val event = order("Βάλε στο ημερολόγιο οδοντίατρο αύριο στις 10")
        assertTrue(said(event), said(event).startsWith("Ετοίμασα για το ημερολόγιο: «Οδοντίατρο», αύριο, Τετάρτη 30 Δεκεμβρίου, στις 10:00–11:00."))
        tapButton(string(R.string.offer_event, "Οδοντίατρο"))
        val entry = opened().single()
        assertEquals(Intent.ACTION_INSERT, entry.action)
        assertEquals(CalendarContract.Events.CONTENT_URI, entry.data)
        assertEquals("Οδοντίατρο", entry.getStringExtra(CalendarContract.Events.TITLE))
        assertEquals(athens("2026-12-30", "10:00"), entry.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
        assertEquals(athens("2026-12-30", "11:00"), entry.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, 0))
        // The calendar of the made-up phone has the same ten entries as before: the agent has written nothing into it.
        assertEquals(10, pocket.events.size)
        leave()

        // The radio was removed since the agent looked: the button says so instead of doing nothing.
        val radio = order("Άνοιξε το ραδιόφωνο")
        assertEquals("Η εφαρμογή «Ραδιόφωνο» είναι έτοιμη. Πάτησε το κουμπί από κάτω και θα ανοίξει.", said(radio))
        assertEquals(listOf(Offer(Offer.Kind.APP, to = "com.example.radio", name = "Ραδιόφωνο")), ready(radio))
        tapButton(string(R.string.offer_app, "Ραδιόφωνο"))
        assertTrue(opened().isEmpty())
        until("it is said") { stuck() }
        awaitText(string(R.string.offer_no_app))
        film("task-offer-stuck", 6, 120)
        // Installed again, it opens, and nothing is said any more.
        install("com.example.radio")
        tapButton(string(R.string.offer_app, "Ραδιόφωνο"))
        assertEquals("com.example.radio", opened().single().component!!.packageName)
        until("it is taken back") { !stuck() }
        leave()

        val way = order("Πήγαινέ με στον Λευκό Πύργο")
        assertEquals("Ετοίμασα τη διαδρομή προς «Λευκό Πύργο». Πάτησε το κουμπί από κάτω και θα ανοίξει στους χάρτες του κινητού.", said(way))
        tapButton(string(R.string.offer_route, "Λευκό Πύργο"))
        val map = opened().single()
        assertEquals(Intent.ACTION_VIEW, map.action)
        assertEquals("Λευκό Πύργο", map.data!!.getQueryParameter("destination"))
        // Where the phone is did not go anywhere: the maps find that out themselves, if their owner lets them.
        assertNull(map.data!!.getQueryParameter("origin"))
        leave()

        assertTrue("The model was not asked", minds.brain.thoughts.isEmpty())
        assertTrue("Nothing went to the internet", internet.asked.isEmpty())
    }

    @Test
    fun `a message in AirMesh is written into the conversation, and its owner sends it`() {
        moveInAs("Odysseus")
        val ariadne = Colleague("Ariadne", world)
        befriend(ariadne)
        bringModel()
        runBlocking { agents.setTools(setOf("message"), true) }
        until("it is written down") { switches() == setOf("message") }
        val chat = runBlocking { session.database.chats().byNode(ariadne.node.toString()) }!!
        fun got() = ariadne.inbox.map { it.text }

        val task = order("Γράψε στην Ariadne στο AirMesh ότι ξεκινάμε στις 7")
        assertEquals(
            "Ετοίμασα μήνυμα στο AirMesh προς Ariadne: «Ξεκινάμε στις 7». Πάτησε το κουμπί από κάτω: ανοίγει η συνομιλία με το κείμενο γραμμένο, και το στέλνεις εσύ.",
            said(task),
        )
        assertEquals(listOf(Offer(Offer.Kind.MESSAGE, to = chat.id.toString(), name = "Ariadne", text = "Ξεκινάμε στις 7")), ready(task))
        pass(1_500)
        assertTrue("Nothing has gone to her", got().isEmpty())
        assertEquals("", runBlocking { session.database.chats().get(chat.id) }!!.draft)
        scrollTo(string(R.string.task_offers))
        film("task-offer-message", 6, 120)

        tapButton(string(R.string.offer_message, "Ariadne"))
        // Her conversation, with the text where the owner writes.
        until("the conversation is open with the text in it") {
            compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes()
                .any { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "Ξεκινάμε στις 7" }
        }
        assertEquals("Ξεκινάμε στις 7", runBlocking { session.database.chats().get(chat.id) }!!.draft)
        awaitText("Hello from Ariadne")
        film("offer-message-draft", 6, 120)
        pass(1_500)
        assertTrue("Written, and not sent", got().isEmpty())
        assertEquals(0, runBlocking { session.database.messages().inChat(chat.id).first() }.count { it.outgoing })

        // They send it themselves.
        press(R.string.send)
        until("it has arrived") { got() == listOf("Ξεκινάμε στις 7") }
        assertTrue(minds.brain.thoughts.isEmpty())
    }

    /** The phone of the other tests, with the reminders that the app itself keeps. */
    private fun ownReminders() {
        val all = pocket.phone
        app.sessions.workshop.phone = Phone(
            all.open, all.diary, all.inbox, all.callLog, all.people, all.notices, all.whereabouts, all.battery, all.pedometer, all.sensors, all.device,
            all.radios, all.alarms, all.programs, lamp = all.lamp, speaker = all.speaker, buttons = true,
        )
    }

    private fun logOut() {
        pass(900)
        tap(string(R.string.tab_settings))
        pass(800)
        press(string(R.string.log_out))
        awaitText(string(R.string.log_out_question))
        pass(600)
        compose.onAllNodes(hasText(string(R.string.log_out)) and hasClickAction()).onLast().performClick()
        awaitText(string(R.string.entry_new))
        pass(1_200)
    }

    @Test
    fun `a reminder is kept by the phone and shown when its time has come`() {
        ownReminders()
        moveInAs("Odysseus")
        bringModel()
        openTools(ToolGroup.ACTS)
        flip("remind")
        until("it is written down") { switches() == setOf("remind") }
        closeSheet()

        val asked = ask("Θύμισέ μου σε 10 λεπτά να βγάλω το φαγητό")
        assertEquals("Θα σου το θυμίσω σήμερα, Τρίτη 29 Δεκεμβρίου, στις 09:25: «Να βγάλω το φαγητό».", said(asked))
        assertTrue("Nothing to tap: it will come by itself", ready(asked).isEmpty())
        val kept = runBlocking { dao.reminders() }.single()
        assertEquals("Να βγάλω το φαγητό", kept.text)
        assertEquals(pocket.now.plusSeconds(600).toEpochMilli(), kept.at)
        val wake = wakes().single()
        assertEquals(kept.at, wake.triggerAtMs)
        assertEquals(ReminderLink(session.identity.node.toString(), kept.id), ReminderLink.readFrom(shadowOf(wake.operation).savedIntent))
        assertTrue(reminded().isEmpty())

        // Ten minutes later the phone wakes the app, whatever is on the screen.
        tap(string(R.string.tab_chats))
        pocket.now = pocket.now.plusSeconds(600)
        alarms.fireAlarm(wake)
        until("the reminder is shown") { reminded().isNotEmpty() }
        val alert = reminded().single()
        assertEquals(string(R.string.reminder_alert), title(alert))
        assertEquals("Να βγάλω το φαγητό", text(alert))
        assertEquals(kept.at, alert.`when`)
        // Shown first and crossed out after that: whatever happens in between, nobody misses what they asked for.
        until("once, and then it is over") { runBlocking { dao.reminders() }.isEmpty() }
        assertTrue(wakes().isEmpty())

        // One that comes every day, and what there is to be reminded of.
        openAgents()
        assertEquals("Θα σου το θυμίζω κάθε μέρα στις 21:00: «Το χάπι». Πρώτη φορά σήμερα, Τρίτη 29 Δεκεμβρίου.", said(ask("Θύμισέ μου κάθε μέρα στις 9 το βράδυ το χάπι")))
        assertEquals("Οι υπενθυμίσεις σου (1):\n- σήμερα 21:00, κάθε μέρα: Το χάπι", said(ask("Τι υπενθυμίσεις έχω;")))
        val daily = wakes().single()
        assertEquals(athens("2026-12-29", "21:00"), daily.triggerAtMs)
        pocket.now = java.time.Instant.ofEpochMilli(athens("2026-12-29", "21:00"))
        alarms.fireAlarm(daily)
        until("the reminder is shown") { reminded().any { text(it) == "Το χάπι" } }
        // It waits for tomorrow at the same hour.
        until("the phone is asked for the next day") { wakes().singleOrNull()?.triggerAtMs == athens("2026-12-30", "21:00") }
        assertEquals(listOf(athens("2026-12-30", "21:00")), runBlocking { dao.reminders() }.map { it.at })

        // Cancelled, it never comes again, and what was on the screen about it goes with it.
        val cancelled = said(ask("Ακύρωσε την υπενθύμιση για το χάπι"))
        assertTrue(cancelled, cancelled.startsWith("Ακύρωσα την υπενθύμιση: «Το χάπι»"))
        assertTrue(runBlocking { dao.reminders() }.isEmpty())
        assertTrue(wakes().isEmpty())
        assertTrue(reminded().none { text(it) == "Το χάπι" })
        assertTrue("The model was not asked", minds.brain.thoughts.isEmpty())
    }

    @Test
    fun `nobody is reminded of what another account asked for`() {
        ownReminders()
        moveInAs("Odysseus")
        bringModel()
        runBlocking { agents.setTools(setOf("remind"), true) }
        until("it is written down") { switches() == setOf("remind") }
        ask("Θύμισέ μου σε 10 λεπτά να βγάλω το φαγητό")
        val wake = wakes().single()
        val link = ReminderLink.readFrom(shadowOf(wake.operation).savedIntent)!!
        val due = wake.triggerAtMs

        // They log out. The phone is not to wake the app for them, and if it does all the same, nothing is shown.
        logOut()
        assertTrue(wakes().isEmpty())
        pocket.now = pocket.now.plusSeconds(600)
        app.sendBroadcast(link.writeTo(Intent(app, ReminderReceiver::class.java)))
        pass(1_500)
        assertTrue(reminded().isEmpty())

        // Back again, what they asked for is still wanted: the time has passed in the meantime, so it comes at once.
        logIn("Odysseus")
        until("the chats are there") { shows(string(R.string.chats_empty_button)) }
        until("the phone is asked again") { wakes().singleOrNull()?.triggerAtMs == due }
        alarms.fireAlarm(wakes().single())
        until("the reminder is shown") { reminded().isNotEmpty() }
        assertEquals("Να βγάλω το φαγητό", text(reminded().single()))
    }

    @Test
    fun `what somebody else asks for does nothing on this phone`() {
        moveInAs("Odysseus")
        val zoe = Colleague("Zoe", world)
        // Whatever she is asked, her agent hands it on as it is.
        zoe.brain!!.answer = { thought -> if (thought.asked == Asked.PLAN) "1. " + thought.about else null }
        befriend(zoe)
        bringModel()
        allow(Manifest.permission.READ_CONTACTS)
        // Everything that the owner of this phone lets their own agent do.
        runBlocking { agents.setTools(acts.toSet(), true) }
        until("it is written down") { switches() == acts.toSet() }
        runBlocking { zoe.agency.invite(session.identity.address, "Odysseus") }
        until("Zoe has asked") { runBlocking { dao.lead(zoe.node.toString()) } != null }
        scrollTo(string(R.string.serve_invited, "Zoe"))
        press(string(R.string.serve_accept))
        until("Zoe knows") { zoe.members.singleOrNull()?.standing == Standing.JOINED }
        // None of it is lent to her.
        assertTrue(zoe.members.single().profile!!.hands.none { it in acts })
        opened()

        for (wish in listOf("Άναψε τον φακό", "Πάρε τηλέφωνο τη μαμά", "Βάλε την ένταση στο 100%", "Θύμισέ μου σε 10 λεπτά να βγάλω το φαγητό", "Στείλε SMS στη Μαρία ότι θα αργήσω")) {
            val task = runBlocking { zoe.agency.start(wish, council = false, helpers = listOf(session.identity.node), withMe = false, mayShare = false, waitMs = 60_000) }
            until("Zoe has her answer to \"$wish\"") { zoe.task(task)?.stage == Stage.DONE }
            val part = zoe.parts(task).single { it.helper == session.identity.node }
            assertEquals(wish, Step.DONE, part.step)
            // The model of this phone has said something about it, as about any other task.
            assertTrue(part.result, part.result!!.startsWith("Odysseus did("))
            assertTrue(wish, part.deeds.isEmpty())
            assertTrue(wish, zoe.task(task)!!.offers.isEmpty())
        }
        assertEquals("The light is as it was", false, pocket.light)
        assertEquals(40, pocket.loud[Speaker.Stream.MEDIA])
        assertEquals("Nothing was added to what the owner is reminded of", 1, pocket.reminding.size)
        assertTrue("Nothing was opened", opened().isEmpty())
        // What this phone did for her has nothing in it for its owner to tap either.
        val served = runBlocking { dao.watchServed(20).first() }
        assertEquals(5, served.size)
        assertTrue(served.all { Offer.read(it.offers).isEmpty() && Deed.read(it.deeds).isEmpty() })
    }
}
