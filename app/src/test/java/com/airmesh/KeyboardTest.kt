package com.airmesh

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.airmesh.ui.shoot
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowDialog

/** The keyboard covers a good part of the screen. What is needed while typing has to stay above it. */
class KeyboardTest : AppTest() {

    @Test
    fun nothingHidesWhileTheAccountIsMade() {
        awaitText(string(R.string.entry_new))
        pass(4_200)
        tap(string(R.string.entry_new))
        awaitText(string(R.string.entry_new_title))
        pass(700)
        field(0).performClick()
        openKeyboard()
        field(0).performTextInput("Nikos")
        pass(600)
        compose.shoot("story/keyboard-name", 0.4f)
        for (index in 0..1) assertVisible(field(index))

        for (index in 1..2) {
            field(index).performImeAction()
            field(index).performClick()
            field(index).performTextInput(PASSWORD)
            pass(600)
            assertVisible(field(index))
        }
        compose.shoot("story/keyboard-password", 0.4f)
        assertVisible(compose.onNodeWithText(string(R.string.entry_new_button)))
    }

    @Test
    fun conversationMovesUp() {
        moveInAs("Nikos")
        startChatWith(Friend("Ariadne", world))
        repeat(14) {
            send("Message number $it")
            pass(120)
        }
        pass(1_200)
        openKeyboard()
        compose.shoot("story/keyboard-chat", 0.4f)
        assertVisible(compose.onNodeWithContentDescription(string(R.string.send)))
        val last = compose.onNodeWithText("Message number 13")
        assertVisible(last)
        val bottom = last.fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("It is behind the field", bottom <= field().fetchSemanticsNode().boundsInRoot.top)
    }

    @Test
    fun keysCanBeTyped() {
        moveInAs("Nikos")
        askForKey()
        until("the app asks for a public key") { showsMark(R.string.key_field) }
        pass(900)
        openKeyboard()
        compose.onNodeWithContentDescription(string(R.string.key_field)).performTextInput(Friend("Ariadne", world).key)
        pass(900)
        compose.shoot("story/keyboard-key", 0.4f)
        awaitText(string(R.string.key_open_chat))
        pass(900)
        compose.shoot("story/keyboard-key-name", 0.4f)
        // The name comes last, right above the keyboard.
        val name = compose.onNode(hasSetTextAction() and hasText(string(R.string.key_name_hint)))
        name.performClick()
        name.performTextInput("Ariadne")
        pass(600)
        assertVisible(compose.onNode(hasSetTextAction() and hasText("Ariadne")))
    }

    private fun openKeyboard() {
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 72, 0, 0))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, KEYBOARD))
                .setVisible(WindowInsetsCompat.Type.ime(), true)
                .build()
            // A sheet lies in a window of its own, and Android tells both of them.
            val sheet = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window
            for (window in listOfNotNull(compose.activity.window, sheet)) ViewCompat.dispatchApplyWindowInsets(window.decorView, insets)
        }
        pass(600)
    }

    /** All of it, not only the upper half. */
    private fun assertVisible(thing: SemanticsNodeInteraction) {
        val node = thing.fetchSemanticsNode()
        val place = node.boundsInRoot
        val edge = compose.activity.window.decorView.height - KEYBOARD
        assertTrue("$place is not above $edge", place.top >= 0 && place.bottom <= edge)
        assertTrue("Only ${place.height} of ${node.size.height} pixels can be seen", place.height >= node.size.height - 1)
    }

    private companion object {
        /** Three pixels are one dp here. Real ones take between 260 and 340 dp. */
        const val KEYBOARD = 330 * 3
    }
}
