package com.airmesh

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.Lifecycle
import com.airmesh.agents.Asked
import com.airmesh.agents.Deed
import com.airmesh.agents.ScriptedBrain
import com.airmesh.agents.Stage
import com.airmesh.agents.TestMinds
import com.airmesh.phone.Gate
import com.airmesh.phone.NoticeListener
import com.airmesh.tools.CannedWeb
import com.airmesh.tools.Phone
import com.airmesh.tools.Pocket
import com.airmesh.ui.model.ToolGroup
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSensor
import org.robolectric.util.ReflectionHelpers
import java.util.UUID

/** The tools that read the phone of the owner, in the real app. */
class OwnToolsInAppTest : PocketAppTest() {
    @Test
    fun `nothing on the phone is read before its owner says so`() {
        moveInAs("Odysseus")
        bringModel()

        // Every tool that reads something of theirs is there, and closed.
        scrollTo(string(R.string.tools_title))
        assertEquals("${string(R.string.tools_group_phone)} | ${string(R.string.tools_open_count, 0, 14)}", counted(ToolGroup.PHONE))
        assertEquals(emptySet<String>(), switches())
        openTools(ToolGroup.PHONE)
        assertEquals(
            listOf("calendar", "sms", "calls", "contacts", "notifications", "location", "battery", "steps", "compass", "sensors", "device", "network", "alarm", "apps")
                .associateWith { string(R.string.tool_off) },
            standings(),
        )
        film("tools-phone-closed", 6, 120)
        closeSheet()

        // Asked about one of them, the agent says that it is closed, and where to open it.
        val closed = ask("Πόση μπαταρία έχω;")
        assertEquals("Το εργαλείο «Μπαταρία» είναι κλειστό. Άνοιξέ το από τα εργαλεία του πράκτορα και ρώτα με ξανά.", said(closed))
        assertEquals(listOf("battery" to Deed.Outcome.CLOSED), deeds(closed).map { it.tool to it.outcome })
        assertTrue("The model was not asked", minds.brain.thoughts.isEmpty())

        // A tool that Android has no question for is open as soon as its switch is.
        openTools(ToolGroup.PHONE)
        flip("battery")
        until("it is written down") { switches() == setOf("battery") }
        assertNull("Android was not asked anything", shadowOf(compose.activity).lastRequestedPermission)
        awaitStanding("battery", R.string.tool_on)
        assertEquals(string(R.string.tool_off), standings()["calendar"])
        closeSheet()
        assertTrue(counted(ToolGroup.PHONE), string(R.string.tools_open_count, 1, 14) in counted(ToolGroup.PHONE))

        val open = ask("Πόση μπαταρία έχω;")
        assertEquals("Η μπαταρία είναι στο 67% και δεν φορτίζει. Έχει θερμοκρασία 28,5 °C.", said(open))
        assertEquals(listOf("battery" to Deed.Outcome.DONE), deeds(open).map { it.tool to it.outcome })
        // What the phone said is the answer as it stands: no model has put it into words of its own.
        assertTrue(minds.brain.thoughts.isEmpty())
        assertTrue("Nothing went to the internet", internet.asked.isEmpty())

        // And closed again when the owner says so.
        openTools(ToolGroup.PHONE)
        flip("battery")
        until("it is written down") { switches().isEmpty() }
        closeSheet()
        assertTrue(said(ask("Πόση μπαταρία έχω;")).startsWith("Το εργαλείο «Μπαταρία» είναι κλειστό."))
    }

    @Test
    fun `Android is asked when a switch is turned, and not before`() {
        moveInAs("Odysseus")
        bringModel()
        assertNull(shadowOf(compose.activity).lastRequestedPermission)

        openTools(ToolGroup.PHONE)
        flip("calendar")
        // The owner says no.
        assertEquals(listOf(Manifest.permission.READ_CALENDAR), answer())
        assertEquals(emptySet<String>(), switches())
        assertEquals(string(R.string.tool_off), standings()["calendar"])
        // Then the sheet says where it can be allowed after all.
        until("the way is shown") { helps("calendar") }
        awaitText(string(R.string.tool_refused))
        film("tools-refused", 6, 120)
        pressTag("tool-open-calendar")
        val page = shadowOf(compose.activity).peekNextStartedActivityForResult().intent
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, page.action)
        assertEquals(Uri.fromParts("package", app.packageName, null), page.data)
        // They allow it there, and the tool is open when they are back.
        allow(Manifest.permission.READ_CALENDAR)
        comeBack()
        until("it is written down") { switches() == setOf("calendar") }
        awaitStanding("calendar", R.string.tool_on)
        assertFalse(helps("calendar"))
        closeSheet()

        val tomorrow = ask("Τι έχω αύριο;")
        assertEquals("Αύριο, Τετάρτη 30 Δεκεμβρίου:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 13:30–14:30 Φαγητό με τη Μαρία", said(tomorrow))
        assertTrue(minds.brain.thoughts.isEmpty())

        // Where the phone is takes one of two permissions, and whichever the owner gives will do.
        openTools(ToolGroup.PHONE)
        flip("location")
        assertEquals(listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), answer(Manifest.permission.ACCESS_COARSE_LOCATION))
        until("it is written down") { switches() == setOf("calendar", "location") }
        assertFalse(helps("location"))

        // All the others at once: one question for everything, and each tool is open as far as it was allowed.
        pressTag("tools-all")
        val asked = answer(Manifest.permission.READ_CONTACTS, Manifest.permission.ACTIVITY_RECOGNITION)
        assertEquals(
            listOf(Manifest.permission.READ_SMS, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS, Manifest.permission.ACTIVITY_RECOGNITION),
            asked,
        )
        val all = setOf("calendar", "location", "contacts", "steps", "battery", "compass", "sensors", "device", "network", "alarm", "apps")
        until("it is written down") { switches() == all }
        assertTrue(helps("sms") && helps("calls"))
        assertFalse(helps("contacts") || helps("steps") || helps("battery"))
        // Nobody is sent to a page of the settings for having asked for everything.
        assertEquals(string(R.string.tool_off), standings()["notifications"])
        assertFalse(helps("notifications"))
        film("tools-phone-open", 6, 120)
        closeSheet()
        assertTrue(counted(ToolGroup.PHONE), string(R.string.tools_open_count, 11, 14) in counted(ToolGroup.PHONE))

        assertEquals("Σήμερα ως τώρα: 3482 βήματα, περίπου 2,6 χλμ.", said(ask("Πόσα βήματα έκανα σήμερα;")))
        assertTrue(said(ask("Έχω αδιάβαστα SMS;")).startsWith("Το εργαλείο «SMS» είναι κλειστό."))
    }

    @Test
    fun `a permission that is taken away again closes the tool, and the switch says so`() {
        moveInAs("Odysseus")
        bringModel()
        allow(Manifest.permission.READ_CONTACTS)
        runBlocking { agents.setTools(setOf("contacts"), true) }
        val number = said(ask("Ποιο είναι το τηλέφωνο της Μαρίας;"))
        assertTrue(number, number.contains("+30 697 123 4567"))

        // In the settings of Android, behind the back of the app. Whose name that is cannot be looked up
        // any more, so the model is asked what the task takes, and says what any model would.
        shadowOf(app).denyPermissions(Manifest.permission.READ_CONTACTS)
        minds.brain.answer = { thought -> if (thought.asked == Asked.TOOLS && "contacts" in thought.choice) "contacts: Μαρία" else null }
        val closed = said(ask("Ποιο είναι το τηλέφωνο της Μαρίας;"))
        assertTrue(closed, closed.startsWith("Το εργαλείο «Επαφές» είναι κλειστό."))
        openTools(ToolGroup.PHONE)
        assertEquals(string(R.string.tool_off), standings()["contacts"])
        assertTrue("The owner is told what is in the way", helps("contacts"))
        assertEquals(setOf("contacts"), switches())
        closeSheet()
    }

    @Test
    fun `the notifications take a page of the settings, which is said first`() {
        pocket.notes = null
        moveInAs("Odysseus")
        bringModel()
        // Android tells what is on the screen once its owner has let the app see it.
        app.sessions.workshop.granted = { Gate.granted(app, it) }

        openTools(ToolGroup.PHONE)
        flip("notifications")
        // Nothing has happened yet: first the sheet says what this is.
        assertNull(shadowOf(compose.activity).peekNextStartedActivityForResult())
        until("it is explained") { helps("notifications") }
        awaitText(string(R.string.tools_notices_text))
        // Apps from outside a store have one more step there on a newer Android.
        awaitText(string(R.string.tools_restricted))
        assertEquals(emptySet<String>(), switches())
        film("tools-notices", 6, 120)

        pressTag("tool-open-notifications")
        val page = shadowOf(compose.activity).peekNextStartedActivityForResult().intent
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, page.action)
        assertEquals(ComponentName(app, NoticeListener::class.java).flattenToString(), page.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME))
        // They come back without having allowed it: nothing changes.
        comeBack()
        assertEquals(emptySet<String>(), switches())
        assertTrue(helps("notifications"))

        pressTag("tool-open-notifications")
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", ComponentName(app, NoticeListener::class.java).flattenToString())
        comeBack()
        until("it is written down") { switches() == setOf("notifications") }
        awaitStanding("notifications", R.string.tool_on)
        assertFalse(helps("notifications"))
        closeSheet()
    }

    @Test
    fun `what AirMesh itself knows`() {
        moveInAs("Odysseus")
        val ariadne = Colleague("Ariadne", world)
        befriend(ariadne)
        bringModel()

        // Who is near and what the mesh has carried is no secret of anybody, and needs no switch.
        assertEquals("${string(R.string.tools_group_mesh)} | ${string(R.string.tools_always, 2)} · ${string(R.string.tools_open_count, 0, 1)}", counted(ToolGroup.MESH))
        assertTrue(said(ask("Ποιος είναι κοντά μου τώρα;")).contains("Ariadne"))
        val numbers = said(ask("Πόσα μηνύματα έχω στείλει;"))
        assertTrue(numbers, numbers.isNotBlank() && "κλειστό" !in numbers)

        // The messages are read for the owner alone, once they say so.
        assertTrue(said(ask("Τι μου έγραψε η Ariadne στο AirMesh;")).startsWith("Το εργαλείο «Συνομιλίες» είναι κλειστό."))
        openTools(ToolGroup.MESH)
        assertEquals(listOf("nearby", "chats", "mesh"), standings().keys.toList())
        assertEquals(string(R.string.tool_always), standings()["nearby"])
        flip("chats")
        until("it is written down") { switches() == setOf("chats") }
        closeSheet()
        val written = said(ask("Τι μου έγραψε η Ariadne στο AirMesh;"))
        assertTrue(written, "Hello from Ariadne" in written)
        assertTrue("The model was not asked", minds.brain.thoughts.isEmpty())
        assertTrue("Nothing went to the internet", internet.asked.isEmpty())
    }

    @Test
    fun `the copy of the app without text messages says what it leaves out`() {
        // What the phone of the other tests has, without the two tools that some phones refuse to install.
        val all = pocket.phone
        app.sessions.workshop.phone = Phone(
            all.open, all.diary, null, all.callLog, all.people, null, all.whereabouts, all.battery, all.pedometer, all.sensors, all.device, all.radios,
            all.alarms, all.programs, leftOut = setOf("sms", "notifications"),
        )
        moveInAs("Odysseus")
        bringModel()

        // Twelve tools with a switch, and two that have none in this copy, which is said.
        scrollTo(string(R.string.tools_title))
        assertEquals("${string(R.string.tools_group_phone)} | ${string(R.string.tools_open_count, 0, 12)}", counted(ToolGroup.PHONE))
        openTools(ToolGroup.PHONE)
        assertEquals(string(R.string.tool_left_out), standings()["sms"])
        assertEquals(string(R.string.tool_left_out), standings()["notifications"])
        assertEquals(string(R.string.tool_off), standings()["calls"])
        // There is nothing to switch on them, and switching everything on asks Android for neither.
        listOf("sms", "notifications").forEach { tool ->
            assertFalse(tool, SemanticsActions.OnClick in compose.onNodeWithTag("tool-$tool").fetchSemanticsNode().config)
        }
        assertFalse(helps("sms") || helps("notifications"))
        assertNull(shadowOf(compose.activity).lastRequestedPermission)
        pressTag("tools-all")
        assertEquals(
            listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS, Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACTIVITY_RECOGNITION),
            answer(Manifest.permission.READ_CALENDAR),
        )
        until("it is written down") { "calendar" in switches() }
        assertFalse("sms" in switches() || "notifications" in switches())
        film("tools-phone-plain", 6, 120)
        closeSheet()

        // Asked about them, the agent says how it is, and no model makes something up.
        assertEquals("Αυτή η έκδοση του AirMesh δεν διαβάζει SMS. Τα διαβάζει η πλήρης έκδοση της εφαρμογής.", said(ask("Έχω αδιάβαστα SMS;")))
        assertEquals("Αυτή η έκδοση του AirMesh δεν διαβάζει ειδοποιήσεις. Τις διαβάζει η πλήρης έκδοση της εφαρμογής.", said(ask("Τι ειδοποιήσεις έχω;")))
        assertTrue(minds.brain.thoughts.isEmpty())
        // The rest is what it is in the other copy.
        assertEquals("Αύριο, Τετάρτη 30 Δεκεμβρίου:\n- 09:00–10:00 Σύσκεψη ομάδας (Γραφείο)\n- 13:30–14:30 Φαγητό με τη Μαρία", said(ask("Τι έχω αύριο;")))
    }

    @Test
    fun `what the agent is asked to keep in mind stays on the phone`() {
        moveInAs("Odysseus")
        bringModel()
        assertTrue(said(ask("Θυμήσου ότι ο κωδικός της πόρτας είναι 4821")).startsWith("Το εργαλείο «Σημειώσεις» είναι κλειστό."))
        assertTrue(runBlocking { dao.jots() }.isEmpty())

        openTools(ToolGroup.COUNTS)
        flip("notes")
        flip("lists")
        until("it is written down") { switches() == setOf("notes", "lists") }
        assertNull("Android was not asked anything", shadowOf(compose.activity).lastRequestedPermission)
        closeSheet()

        assertEquals("Το σημείωσα: «ο κωδικός της πόρτας είναι 4821».", said(ask("Θυμήσου ότι ο κωδικός της πόρτας είναι 4821")))
        ask("Πρόσθεσε αυγά και τυρί στη λίστα για τα ψώνια")
        val kept = runBlocking { dao.jots() }
        assertEquals(listOf("" to "ο κωδικός της πόρτας είναι 4821", "ψώνια" to "αυγά", "ψώνια" to "τυρί"), kept.map { it.list to it.text })
        val shopping = said(ask("Τι ψώνια έχω να κάνω;"))
        assertTrue(shopping, "αυγά" in shopping && "τυρί" in shopping)
        ask("Σβήσε τα αυγά από τα ψώνια")
        assertEquals(listOf("ο κωδικός της πόρτας είναι 4821", "τυρί"), runBlocking { dao.jots() }.map { it.text })
        assertTrue(minds.brain.thoughts.isEmpty())
        assertTrue(internet.asked.isEmpty())
    }
}
