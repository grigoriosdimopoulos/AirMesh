package com.airmesh

import android.app.Notification
import android.app.NotificationManager
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import com.airmesh.mesh.ReceiptKind
import com.airmesh.notification.MessageAlerts
import com.airmesh.service.AlertActionReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

/** What makes AirMesh more than a chat between two phones, seen from inside the app. */
class MeshInAppTest : AppTest() {
    private fun alert(): Notification? = app.getSystemService(NotificationManager::class.java)
        .activeNotifications.firstOrNull { it.tag == "chat" }?.notification

    private val Notification.isQuiet get() = groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY

    @Test
    fun `a message for somebody unknown waits until that phone comes by`() {
        moveInAs("Odysseus")
        val nikos = Friend("Nikos", world)
        startChatWith(nikos)
        assertTrue(shows(string(R.string.presence_unknown)))
        send("Are you there?")
        awaitMark(R.string.state_waiting)
        pass(1_000)

        // Somebody else with the same name gets nothing.
        val stranger = Friend("Nikos", world)
        stranger.meet(app)
        until("they know each other") { stranger.peers.isNotEmpty() }
        pass(1_000)
        assertTrue(shows(string(R.string.presence_unknown)))

        nikos.meet(app)
        until("it arrived") { nikos.inbox.size == 1 }
        assertEquals("Are you there?", nikos.inbox.single().text)
        assertTrue(stranger.inbox.isEmpty())
        awaitMark(R.string.state_delivered)
        awaitText(string(R.string.presence_linked))
    }

    @Test
    fun `a message travels through a phone in between, which sees nothing of it`() {
        moveInAs("Odysseus")
        openRadar()
        val ariadne = Friend("Ariadne", world)
        val markos = Friend("Markos", world)
        ariadne.meet(app)
        ariadne.meet(markos)
        awaitText(string(R.string.presence_via, "Ariadne"))
        pass(800)
        film("relay", 6, 160)

        startChatOnRadarWith(markos, string(R.string.presence_via, "Ariadne"))
        send("Through the mesh to you")
        until("it arrived") { markos.inbox.size == 1 }
        assertEquals(listOf("Ariadne"), markos.inbox.single().path)
        assertTrue(ariadne.inbox.isEmpty())
        assertEquals("Ariadne carried it", 1, ariadne.carried)
        awaitMark(R.string.state_delivered)

        val answer = markos.answer(markos.inbox.single(), "It works!")
        awaitText("It works!")
        until("he knows that it was read") { markos.knows(ReceiptKind.READ, answer) }
        tap("Through the mesh to you")
        awaitText(app.resources.getQuantityString(R.plurals.journey_carried, 1, 1))
        pass(1_200)
        val sheet = ShadowDialog.getLatestDialog().window!!
        val bars = WindowCompat.getInsetsController(sheet, sheet.decorView)
        assertFalse("The black sheet has white bars", bars.isAppearanceLightNavigationBars || bars.isAppearanceLightStatusBars)
        film("carried", 10, 130)
    }

    @Test
    fun `a message meets the app in the background and is answered from the notification`() {
        moveInAs("Odysseus")
        val ariadne = Friend("Ariadne", world)
        ariadne.meet(app)
        until("they know each other") { ariadne.peers.any { it.name == "Odysseus" } }
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ariadne.write(ownKey, "Where are you?")

        until("the notification is there") { alert() != null }
        assertFalse(alert()!!.isQuiet)
        val messages = Notification.MessagingStyle.Message
            .getMessagesFromBundleArray(alert()!!.extras.getParcelableArray(Notification.EXTRA_MESSAGES))
        assertEquals("Where are you?", messages.single().text)
        assertEquals("Ariadne", messages.single().senderPerson?.name)
        val shortcut = ShortcutManagerCompat.getDynamicShortcuts(app).single()
        assertEquals("Android takes it for a conversation", shortcut.id, alert()!!.shortcutId)

        val reply = alert()!!.actions.first { it.remoteInputs != null }
        val typed = Bundle().apply { putCharSequence(MessageAlerts.KEY_REPLY, "On my way") }
        val intent = Intent(shadowOf(reply.actionIntent).savedIntent)
        RemoteInput.addResultsToIntent(reply.remoteInputs, intent, typed)
        compose.runOnUiThread { AlertActionReceiver().onReceive(app, intent) }

        until("the answer arrived") { ariadne.inbox.size == 1 }
        assertEquals("On my way", ariadne.inbox.single().text)
        until("the notification is gone") { alert() == null }

        // Opening the app through the next notification leads straight to the chat.
        ariadne.write(ownKey, "Hurry!")
        until("the notification is there") { alert() != null }
        val open = shadowOf(alert()!!.contentIntent).savedIntent
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.runOnUiThread { getInstrumentation().callActivityOnNewIntent(compose.activity, open) }
        awaitText("Hurry!")
        awaitText(string(R.string.write_hint))
        until("reading it clears the notification") { alert() == null }
    }

    @Test
    fun `a deleted chat is gone`() {
        moveInAs("Odysseus")
        val ariadne = Friend("Ariadne", world)
        ariadne.meet(app)
        until("they know each other") { ariadne.peers.any { it.name == "Odysseus" } }
        ariadne.write(ownKey, "Hello")
        awaitText("Hello")
        until("the notification is there") { alert() != null }
        assertTrue("Nothing covers the list that shows the message already", alert()!!.isQuiet)
        pass(700)
        compose.onAllNodes(hasText("Hello")).onFirst().performTouchInput { longClick() }
        awaitText(string(R.string.chat_delete_question, "Ariadne"))
        film("question", 6, 64)
        tap(string(R.string.delete))
        awaitText(string(R.string.chats_empty_title))
        assertFalse(shows("Hello"))

        tap(string(R.string.tab_stats))
        film("stats", 16, 80)
        tap(string(R.string.tab_settings))
        film("settings", 16, 80)
    }

    @Test
    fun `a chat goes on without its key, but not when it comes from the time before`() {
        moveInAs("Odysseus")
        val ariadne = Friend("Ariadne", world)
        ariadne.meet(app)
        until("they know each other") { ariadne.peers.any { it.name == "Odysseus" } }
        ariadne.write(ownKey, "You can answer right away")
        tap("You can answer right away")
        awaitText(string(R.string.write_hint))
        pass(600)
        send("No key needed")
        until("the answer arrived") { ariadne.inbox.size == 1 }

        // The key came along with the message, so nobody has compared it yet.
        until("the list is gone, where that name is as well") { compose.onAllNodesWithText("Ariadne").fetchSemanticsNodes().size == 1 }
        press("Ariadne")
        awaitText(string(R.string.key_unconfirmed))
        pass(900)
        press(string(R.string.key_confirm))
        awaitText(string(R.string.key_confirmed))
    }

    @Test
    fun `everything is still there after a restart`() {
        moveInAs("Odysseus")
        startChatWith(Friend("Nikos", world))
        send("Keep this")
        awaitMark(R.string.state_waiting)
        pass(1_000)
        field().replace("half a thought")
        press(R.string.back)
        pass(700)
        compose.activityRule.scenario.close()
        restart()
        film("everyday", 18, 80)
        awaitText("Draft: half a thought")
        tap("Draft: half a thought")
        awaitText("Keep this")
        assertTrue(compose.onAllNodes(hasText("half a thought")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `nobody has to wait for the end of the intro`() {
        moveInAs("Odysseus")
        startChatWith(Friend("Nikos", world))
        send("Keep this")
        press(R.string.back)
        pass(700)
        compose.activityRule.scenario.close()
        restart()
        // The first touch skips ahead, the next one counts although the emblem is still flying.
        tap("Keep this")
        pass(50)
        tap("Keep this")
        pass(700)
        assertTrue(shows(string(R.string.write_hint)))
    }
}
