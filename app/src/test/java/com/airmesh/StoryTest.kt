package com.airmesh

import android.app.Activity
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import com.airmesh.mesh.ReceiptKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** From the first start to a conversation with the phone next to it. */
class StoryTest : AppTest() {

    @Test
    fun story() {
        until("the app asks for a name") { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        film("intro", 40, 96)

        // Who are you?
        field().performTextInput("Γρηγόρης")
        film("strike", 8, 64)
        tap(string(R.string.intro_name_button))
        film("wings", 14, 80)
        tap(string(R.string.intro_wings_button))
        pass(32)
        allowEverything()
        startService()
        film("takeoff", 24, 80)
        awaitText(string(R.string.chats_empty_button))

        // Somebody comes near.
        val ariadne = Friend("Ariadne", world)
        tap(string(R.string.chats_empty_button))
        film("pager", 8, 64)
        ariadne.meet(app)
        awaitText(string(R.string.presence_linked))
        film("arrives", 14, 80)

        // The first message.
        tap(string(R.string.presence_linked))
        awaitText(string(R.string.write_hint))
        film("open", 12, 48)
        field().performTextInput("Do you hear me without any network?")
        film("typed", 5, 64)
        press(R.string.send)
        film("send", 16, 64)
        until("the message arrived") { ariadne.inbox.size == 1 }
        val first = ariadne.inbox.single()
        assertEquals("Do you hear me without any network?", first.text)
        assertTrue(first.sealed)
        awaitMark(R.string.state_delivered)
        film("delivered", 14, 64)
        ariadne.read(first)
        awaitMark(R.string.state_read)
        film("read", 14, 64)

        // The answer.
        ariadne.type("Γρηγόρης", true)
        awaitText(string(R.string.presence_typing))
        film("typing", 14, 80)
        val answer = ariadne.write("Γρηγόρης", ANSWER)
        awaitText(ANSWER)
        film("answer", 16, 64)
        until("she knows that it was read") { ariadne.knows(ReceiptKind.READ, answer) }
        compose.onNodeWithText(ANSWER).assertIsDisplayed()

        // Back to the list, and the same chat once more.
        press(R.string.back)
        film("back", 12, 48)
        tap(string(R.string.tab_chats))
        film("list", 8, 64)
        // The pages swallow a tap while they still move.
        pass(200)
        tap(ANSWER)
        film("travel", 14, 40)
        tap("Do you hear me without any network?")
        film("journey", 16, 64)
        awaitText(string(R.string.journey_direct))
    }

    private fun allowEverything() {
        val request = shadowOf(compose.activity).lastRequestedPermission
        allow(*request.requestedPermissions)
        val granted = IntArray(request.requestedPermissions.size) { PackageManager.PERMISSION_GRANTED }
        compose.runOnUiThread {
            compose.activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, granted)
        }
        pass(32)
        // The coin waits until the last question is answered, too.
        val question = shadowOf(compose.activity).nextStartedActivityForResult.intent
        assertEquals(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, question.action)
        compose.onNodeWithText(string(R.string.intro_wings_button)).assertIsEnabled()
        compose.runOnUiThread { shadowOf(compose.activity).receiveResult(question, Activity.RESULT_OK, null) }
    }

    private companion object {
        const val ANSWER = "Loud and clear! Hermes is flying ⚡"
    }
}
