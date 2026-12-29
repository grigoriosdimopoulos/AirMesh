package com.airmesh

import android.Manifest
import android.app.Dialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.bluetooth.RadioEnvironment
import com.airmesh.service.MeshService
import com.airmesh.ui.shoot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Duration
import kotlin.coroutines.EmptyCoroutineContext

/** Uses the real app the way a person does. The other phones around are [Friend]s. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
@OptIn(ExperimentalTestApi::class)
abstract class AppTest(animations: Boolean = true) {
    // On a phone Compose reads this from the settings of Android, in a test it has to be told.
    protected val compose = createAndroidComposeRule<MainActivity>(if (animations) EmptyCoroutineContext else NoMotion)
    @get:Rule val rules: RuleChain = RuleChain.outerRule(PhoneWithBluetooth(animations)).around(compose)

    protected val app: AirMeshApp = ApplicationProvider.getApplicationContext()
    protected val world = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Before
    fun begin() {
        compose.mainClock.autoAdvance = false
    }

    @After
    fun end() = world.cancel()

    // Time -----------------------------------------------------------------------------------

    /** Lets time pass on the screen. */
    protected fun pass(ms: Long) = repeat((ms / FRAME).toInt().coerceAtLeast(1)) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME))
        compose.mainClock.advanceTimeByFrame()
    }

    /**
     * Lets time pass everywhere until something has happened, for a few [seconds] at most. Those are
     * seconds of the clock on the wall, because other phones and models take their time on that one, and
     * a machine that runs many tests at once is slow.
     */
    protected fun until(what: String, seconds: Int = 20, condition: () -> Boolean) {
        val end = System.nanoTime() + seconds * 1_000_000_000L
        do {
            if (condition()) return
            pass(FRAME)
            Thread.sleep(10)
        } while (System.nanoTime() < end)
        compose.shoot("story/failed-${javaClass.simpleName}")
        throw AssertionError("Never happened: $what")
    }

    protected fun film(name: String, frames: Int, everyMs: Long) = repeat(frames) {
        compose.shoot("story/$name-%02d".format(it), 0.3f)
        pass(everyMs)
    }

    // What is on the screen ------------------------------------------------------------------

    protected fun string(@StringRes id: Int, vararg arguments: Any): String = app.getString(id, *arguments)

    protected fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    protected fun showsMark(@StringRes description: Int) = showsMark(string(description))

    protected fun showsMark(description: String) = compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()

    protected fun awaitText(text: String) = until("\"$text\" is on the screen") { shows(text) }

    protected fun awaitMark(@StringRes description: Int) =
        until("the mark \"${string(description)}\" is on the screen") { showsMark(description) }

    protected fun tap(text: String) {
        awaitText(text)
        compose.onAllNodesWithText(text).onFirst().performClick()
        pass(FRAME)
    }

    protected fun press(@StringRes description: Int) {
        compose.onNodeWithContentDescription(string(description)).performClick()
        pass(FRAME)
    }

    /** A button that may have to be scrolled to first. */
    protected fun press(text: String) {
        awaitText(text)
        val button = compose.onAllNodes(hasText(text) and hasClickAction()).onFirst()
        comeIntoView(button)
        button.performClick()
        pass(FRAME)
    }

    /** What the test library has for this waits for a clock that only moves in [pass]. */
    private fun comeIntoView(thing: SemanticsNodeInteraction, always: Boolean = false) {
        val node = thing.fetchSemanticsNode()
        if (!always && node.boundsInRoot.height >= node.size.height - 1) return
        val page = generateSequence(node.parent) { it.parent }.firstOrNull { SemanticsProperties.VerticalScrollAxisRange in it.config } ?: return
        val away = node.positionInRoot.y + node.size.height / 2f - page.boundsInRoot.center.y
        compose.runOnUiThread { page.config[SemanticsActions.ScrollBy].action!!(0f, away) }
        pass(700)
    }

    /**
     * Goes through a list from its top until something on it says [text]. A long list only makes what it
     * shows, so nothing further down can be found before.
     */
    protected fun scrollTo(text: String) {
        // The pages of the tabs lie side by side in a list of their own.
        val lists = hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        for (index in 0 until 40) {
            val list = compose.onAllNodes(lists).onFirst().fetchSemanticsNode()
            try {
                compose.runOnUiThread { list.config[SemanticsActions.ScrollToIndex].action!!(index) }
            } catch (e: IllegalArgumentException) {
                // That was the end of the list.
                break
            }
            pass(160)
            val found = compose.onAllNodesWithText(text).fetchSemanticsNodes().indexOfFirst { it.hasAPlace() }
            if (found >= 0) {
                // It may have just come up behind the tabs, where no finger gets to it.
                comeIntoView(compose.onAllNodesWithText(text)[found], always = true)
                return
            }
        }
        throw AssertionError("Nothing in the list says \"$text\"")
    }

    /** A list also prepares what comes next, which exists then without being anywhere on the screen. */
    private fun SemanticsNode.hasAPlace() = generateSequence(layoutInfo) { it.parentInfo }.all { it.isPlaced } && boundsInRoot.height > 0f

    /** Counted from the top. */
    protected fun field(index: Int = 0): SemanticsNodeInteraction = compose.onAllNodes(hasSetTextAction())[index]

    /** The sheet that lies over everything else, if there is one. */
    protected fun sheet(): Dialog? = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }

    protected fun closeSheet() {
        compose.runOnUiThread { sheet()!!.onBackPressed() }
        until("the sheet is gone") { sheet() == null }
        pass(300)
    }

    /** A button on a sheet, when the page below has one that says the same. */
    protected fun pressOnSheet(text: String) {
        awaitText(text)
        val button = compose.onAllNodes(hasText(text) and hasClickAction()).onLast()
        comeIntoView(button)
        button.performClick()
        pass(FRAME)
    }

    protected fun send(text: String) {
        field().performTextInput(text)
        pass(FRAME)
        press(R.string.send)
    }

    // Everyday things ------------------------------------------------------------------------

    protected fun startService() {
        val service = Robolectric.buildService(MeshService::class.java, Intent(app, MeshService::class.java))
        compose.runOnUiThread { service.create().startCommand(0, 1) }
    }

    protected fun allow(vararg permissions: String) = shadowOf(app).grantPermissions(*permissions)

    /** Everything Android would ask for is granted already. */
    protected fun allowAll() {
        allow(*RadioEnvironment.permissions.toTypedArray(), Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(app.getSystemService(PowerManager::class.java)).setIgnoringBatteryOptimizations(app.packageName, true)
        // Only ever happens while something else is on the screen.
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED).moveToState(Lifecycle.State.RESUMED)
    }

    /** Fills in the form for a new account and has the key forged. */
    protected fun signUp(name: String, password: String = PASSWORD) {
        tap(string(R.string.entry_new))
        awaitText(string(R.string.entry_new_title))
        pass(400)
        field(0).performTextInput(name)
        field(1).performTextInput(password)
        field(2).performTextInput(password)
        pass(FRAME)
        press(string(R.string.entry_new_button))
    }

    protected fun logIn(name: String, password: String = PASSWORD) {
        tap(string(R.string.entry_known))
        awaitText(string(R.string.entry_known_title))
        pass(400)
        field(0).performTextInput(name)
        field(1).performTextInput(password)
        pass(FRAME)
        press(string(R.string.entry_known_button))
    }

    /** Gets through the first minute without watching it. */
    protected fun moveInAs(name: String) {
        allowAll()
        awaitText(string(R.string.entry_new))
        pass(4_200)
        signUp(name)
        awaitText(string(R.string.key_new_title))
        pass(3_400)
        press(string(R.string.key_new_button))
        until("the chats are there") { shows(string(R.string.chats_empty_button)) }
        pass(1_200)
        startService()
    }

    /** The public key of whoever is logged in. */
    protected val ownKey: String get() = app.sessions.current!!.account.code.toString()

    protected fun openRadar() {
        tap(string(R.string.tab_radar))
        pass(700)
    }

    /** The empty list has a button for it in the middle, any other one a small one in the corner. */
    protected fun askForKey() = if (showsMark(R.string.chats_new)) press(R.string.chats_new) else press(string(R.string.chats_empty_button))

    /** Types a public key into the sheet that asks for one. */
    protected fun enterKey(key: String) {
        until("the app asks for a public key") { showsMark(R.string.key_field) }
        pass(600)
        compose.onNodeWithContentDescription(string(R.string.key_field)).performTextInput(key)
        pass(FRAME)
    }

    /** With somebody who has not been around yet. */
    protected fun startChatWith(friend: Friend) {
        askForKey()
        enterKey(friend.key)
        awaitText(string(R.string.key_open_chat))
        pass(500)
        compose.onAllNodes(hasSetTextAction() and hasText(string(R.string.key_name_hint))).onFirst().performTextInput(friend.name)
        pass(FRAME)
        press(string(R.string.key_open_chat))
        until("the chat is open") { shows(string(R.string.write_hint)) }
        pass(600)
    }

    /** With somebody on the radar whose public key the app does not know yet. */
    protected fun startChatOnRadarWith(friend: Friend, status: String = string(R.string.presence_linked)) {
        awaitMark(R.string.radar_locked)
        tap(status)
        enterKey(friend.key)
        until("the chat is open") { shows(string(R.string.write_hint)) }
        pass(600)
    }

    protected fun SemanticsNodeInteraction.replace(text: String) {
        performTextReplacement(text)
        pass(FRAME)
    }

    /** Starts the app again the way the launcher does. */
    protected fun restart(): ActivityScenario<MainActivity> = ActivityScenario.launch(MainActivity::class.java)

    protected companion object {
        const val FRAME = 16L
        const val PASSWORD = "seven tired sailors"
    }
}

private object NoMotion : MotionDurationScale {
    override val scaleFactor = 0f
}

/** Switches Bluetooth on before the app starts, and the animations of Android off if wanted. */
class PhoneWithBluetooth(private val animations: Boolean = true) : ExternalResource() {
    override fun before() {
        val app = ApplicationProvider.getApplicationContext<AirMeshApp>()
        if (!animations) Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, true)
        val adapter = app.getSystemService(BluetoothManager::class.java).adapter
        shadowOf(adapter).setState(BluetoothAdapter.STATE_ON)
    }
}
