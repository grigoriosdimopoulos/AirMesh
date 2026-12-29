package com.airmesh

import android.app.Dialog
import android.content.pm.ApplicationInfo
import android.os.Looper
import android.window.OnBackInvokedCallback
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.airmesh.ui.shoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import kotlin.math.roundToInt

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

    /** Typing, and then a tap on the name above: the keyboard goes first, the sheet comes after it. */
    @Test
    fun aSheetWaitsUntilTheKeyboardHasLeft() {
        moveInAs("Nikos")
        startChatWith(Friend("Ariadne", world))
        field().performClick()
        openKeyboard()
        press("Ariadne")
        pass(200)
        assertNull("The sheet did not wait for the keyboard", sheet())
        field().assertIsNotFocused()
        keyboard(0)
        awaitText(string(R.string.chat_delete))
        pass(900)
        compose.shoot("story/keyboard-sheet", 0.4f)
        closeSheet()

        // A keyboard that never tells that it is gone does not keep the sheet away for good.
        field().performClick()
        openKeyboard()
        press("Ariadne")
        pass(700)
        assertNotNull("The sheet is still waiting", sheet())
    }

    /**
     * Android tells the window of a sheet about a keyboard that is leaving as if it stayed, and takes
     * that back in one step a moment later. Whichever frame that step falls into, the sheet has to
     * end up where it belongs, also when its room changes once more right afterwards.
     */
    @Test
    fun aSheetIsNotLostWhenTheKeyboardLeavesWhileItArrives() {
        moveInAs("Nikos")
        startChatWith(Friend("Ariadne", world))
        press("Ariadne")
        awaitText(string(R.string.chat_delete))
        pass(900)
        val home = placeOf(R.string.chat_delete)
        closeSheet()

        for (again in listOf(false, true)) for (leaving in 0..34) {
            press("Ariadne")
            until("the sheet is a window") { sheet() != null }
            repeat(70) { frame ->
                // Again and again, because a window that is new is told at first that there is no keyboard.
                if (frame < leaving) keyboard(KEYBOARD_BELOW, sheet())
                if (frame == leaving) keyboard(0, sheet())
                if (again && frame == leaving + 2) keyboard(KEYBOARD_BELOW / 3, sheet())
                if (again && frame == leaving + 3) keyboard(0, sheet())
                // The frame first and what it leaves to be laid out, the way a phone does it.
                compose.mainClock.advanceTimeByFrame()
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME))
            }
            assertNotNull("The sheet has closed", sheet())
            val moved = if (again) "left in frame $leaving and came back for a moment" else "left in frame $leaving"
            assertEquals("The keyboard $moved", home, placeOf(R.string.chat_delete))
            closeSheet()
        }
    }

    /** The same on the way out: a sheet that is sent away is gone afterwards, or back in its place, but nothing in between. */
    @Test
    fun aSheetIsNotLostWhenAKeyboardComesWhileItLeaves() {
        moveInAs("Nikos")
        startChatWith(Friend("Ariadne", world))
        press("Ariadne")
        awaitText(string(R.string.chat_delete))
        pass(900)
        val home = placeOf(R.string.chat_delete)
        closeSheet()

        for (coming in 0..34) {
            press("Ariadne")
            awaitText(string(R.string.chat_delete))
            pass(900)
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).performSemanticsAction(SemanticsActions.Dismiss)
            repeat(70) { frame ->
                if (frame == coming) sheet()?.let { keyboard(KEYBOARD_BELOW, it) }
                compose.mainClock.advanceTimeByFrame()
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME))
            }
            if (sheet() == null) continue
            // The keyboard is still there, and the sheet stands on it.
            assertEquals("The keyboard came in frame $coming", home - KEYBOARD_BELOW, placeOf(R.string.chat_delete))
            closeSheet()
        }
    }

    /**
     * Since Android 13 a window is asked who takes care of "back". The sheets of Material answer with
     * more weight than a keyboard does, and a sheet that goes takes along what was typed into it.
     */
    @Test
    fun backPutsTheKeyboardAwayAndLeavesTheSheet() {
        answerForBack()
        moveInAs("Nikos")
        askForKey()
        until("the app asks for a public key") { showsMark(R.string.key_field) }
        pass(900)
        compose.onNodeWithContentDescription(string(R.string.key_field)).performTextInput("1234")
        openKeyboard()

        goBack()
        pass(900)
        assertNotNull("The sheet went away with the keyboard still up", sheet())
        // Whether the keyboard really leaves is for a real Android to show: see .github/agents.py.
        keyboard(0)
        pass(300)
        assertTrue("What was typed is gone", showsMark(R.string.key_field) && shows("1234"))

        // Without a keyboard, it is the turn of the sheet.
        goBack()
        until("the sheet is gone") { sheet() == null }
    }

    /**
     * The manifest says that the app answers for "back" itself, the way Android wants it since version
     * 13. The Android of the tests does not read that part of it, so it is told here.
     */
    private fun answerForBack() {
        val flags = ApplicationInfo::class.java.getField("privateFlagsExt")
        val itself = ApplicationInfo::class.java.getField("PRIVATE_FLAG_EXT_ENABLE_ON_BACK_INVOKED_CALLBACK").getInt(null)
        flags.setInt(app.applicationInfo, flags.getInt(app.applicationInfo) or itself)
    }

    /** What Android does with "back": whoever answered first for the window on top takes care of it. */
    private fun goBack() = compose.runOnUiThread {
        val window = sheet()!!.window!!.decorView.findOnBackInvokedDispatcher()!!
        val first = window.javaClass.getMethod("getTopCallback").invoke(window) as OnBackInvokedCallback
        first.onBackInvoked()
    }

    private fun openKeyboard() {
        keyboard(KEYBOARD)
        pass(600)
    }

    /** As tall as this from now on, for the app and for a sheet that is open, or only for [only]. */
    private fun keyboard(height: Int, only: Dialog? = null) = compose.runOnUiThread {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 72, 0, 0))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
            .setVisible(WindowInsetsCompat.Type.ime(), height > 0)
            .build()
        // A sheet lies in a window of its own, and Android tells both of them.
        val windows = if (only != null) listOf(only.window) else listOf(compose.activity.window, sheet()?.window)
        for (window in windows.filterNotNull()) ViewCompat.dispatchApplyWindowInsets(window.decorView, insets)
    }

    private fun placeOf(@StringRes text: Int) = compose.onNodeWithText(string(text)).fetchSemanticsNode().positionInWindow.y.roundToInt()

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

        /** A low one, so that the sheet with everything about a person still fits above it. */
        const val KEYBOARD_BELOW = 200 * 3
    }
}
