package com.airmesh

import android.app.Activity
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import com.airmesh.language.Language
import com.airmesh.language.speaking
import com.airmesh.mesh.ReceiptKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** From the first start to a conversation with the phone next to it. */
class StoryTest : AppTest() {

    @Test
    fun story() {
        until("the first page is there") { shows(string(R.string.entry_new)) }
        film("intro", 48, 96)

        // Which language?
        tap(Language.GREEK.ownName)
        film("curtain", 14, 96)
        awaitText(greek(R.string.entry_new))
        // Nothing can be touched before the curtain is gone.
        pass(700)
        tap(Language.ENGLISH.ownName)
        pass(1_800)

        // Who are you?
        tap(string(R.string.entry_new))
        film("form", 8, 64)
        field(0).performTextInput("Οδυσσέας")
        film("strike", 8, 64)
        field(1).performTextInput("wine-dark")
        film("laurel", 10, 64)
        field(1).performTextInput(" sea and rosy dawn")
        field(2).performTextInput("wine-dark sea and rosy dawn")
        film("laurel-full", 8, 64)
        press(string(R.string.entry_new_button))
        film("wings", 14, 80)
        tap(string(R.string.intro_wings_button))
        pass(32)
        allowEverything()
        film("takeoff", 18, 80)
        film("forge", 24, 120)
        awaitText(string(R.string.key_new_title))
        film("key", 34, 96)
        val card = compose.onNode(hasContentDescription(string(R.string.key_label), substring = true)).fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].single()
        press(string(R.string.key_new_button))
        film("inside", 18, 80)
        assertTrue("$card does not show $ownKey", card.endsWith(ownKey))
        startService()
        awaitText(string(R.string.chats_empty_button))

        // Somebody comes near.
        val ariadne = Friend("Ariadne", world)
        tap(string(R.string.tab_radar))
        film("pager", 10, 64)
        ariadne.meet(app)
        awaitMark(R.string.radar_locked)
        film("arrives", 14, 80)

        // Without her public key one cannot write to her.
        tap(string(R.string.presence_linked))
        awaitText(string(R.string.key_title_person, "Ariadne"))
        film("sheet", 10, 64)
        val digits = ariadne.key.filter(Char::isDigit)
        val keys = compose.onNodeWithContentDescription(string(R.string.key_field))
        for ((index, group) in digits.chunked(4).withIndex()) {
            keys.performTextInput(group)
            film("ring-$index", 5, 64)
        }
        film("lock", 24, 64)

        // The first message.
        awaitText(string(R.string.write_hint))
        film("open", 12, 48)
        field().performTextInput("Do you hear me without any network?")
        film("typed", 5, 64)
        press(R.string.send)
        film("send", 16, 64)
        until("the message arrived") { ariadne.inbox.size == 1 }
        val first = ariadne.inbox.single()
        assertEquals("Do you hear me without any network?", first.text)
        awaitMark(R.string.state_delivered)
        film("delivered", 14, 64)
        ariadne.read(first)
        awaitMark(R.string.state_read)
        film("read", 14, 64)

        // The answer.
        ariadne.type("Οδυσσέας", true)
        awaitText(string(R.string.presence_typing))
        film("typing", 14, 80)
        val answer = ariadne.answer(first, ANSWER)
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

    private fun greek(id: Int) = app.speaking(Language.GREEK).getString(id)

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
        const val ANSWER = "Loud and clear! My words have wings ⚡"
    }
}
