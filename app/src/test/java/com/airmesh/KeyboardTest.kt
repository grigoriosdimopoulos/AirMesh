package com.airmesh

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.airmesh.ui.shoot
import org.junit.Assert.assertTrue
import org.junit.Test

/** The keyboard covers a good part of the screen. What is needed while typing has to stay above it. */
class KeyboardTest : AppTest() {

    @Test
    fun buttonStaysReachableWhileTypingTheName() {
        until("the app asks for a name") { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        pass(3_600)
        field().performClick()
        field().performTextInput("Nikos")
        openKeyboard()
        compose.shoot("story/keyboard-name", 0.4f)
        assertVisible(compose.onNodeWithText(string(R.string.intro_name_button)).fetchSemanticsNode().boundsInRoot)
        assertVisible(field().fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun conversationMovesUp() {
        moveInAs("Nikos")
        startChatWith("Ariadne")
        repeat(14) {
            send("Message number $it")
            pass(120)
        }
        pass(1_200)
        openKeyboard()
        compose.shoot("story/keyboard-chat", 0.4f)
        assertVisible(compose.onNodeWithContentDescription(string(R.string.send)).fetchSemanticsNode().boundsInRoot)
        val last = compose.onNodeWithText("Message number 13").fetchSemanticsNode().boundsInRoot
        assertVisible(last)
        assertTrue("$last is behind the field", last.bottom <= field().fetchSemanticsNode().boundsInRoot.top)
    }

    @Test
    fun namesCanBeTypedOnTheRadar() {
        moveInAs("Nikos")
        openRadar()
        field().performClick()
        field().performTextInput("Ariadne")
        openKeyboard()
        compose.shoot("story/keyboard-radar", 0.4f)
        assertVisible(field().fetchSemanticsNode().boundsInRoot)
        assertVisible(compose.onNodeWithText(string(R.string.radar_open)).fetchSemanticsNode().boundsInRoot)
    }

    private fun openKeyboard() {
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 72, 0, 0))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, KEYBOARD))
                .setVisible(WindowInsetsCompat.Type.ime(), true)
                .build()
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets)
        }
        pass(600)
    }

    private fun assertVisible(place: Rect) {
        val edge = compose.activity.window.decorView.height - KEYBOARD
        assertTrue("$place is not above $edge", place.height > 0 && place.top >= 0 && place.bottom <= edge)
    }

    private companion object {
        /** Three pixels are one dp here. Real ones take between 260 and 340 dp. */
        const val KEYBOARD = 330 * 3
    }
}
