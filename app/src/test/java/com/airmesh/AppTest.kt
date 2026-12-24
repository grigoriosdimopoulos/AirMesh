package com.airmesh

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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

    /** Lets time pass everywhere until something has happened. */
    protected fun until(what: String, condition: () -> Boolean) {
        repeat(500) {
            if (condition()) return
            pass(FRAME)
            Thread.sleep(10)
        }
        compose.shoot("story/failed")
        throw AssertionError("Never happened: $what")
    }

    protected fun film(name: String, frames: Int, everyMs: Long) = repeat(frames) {
        compose.shoot("story/$name-%02d".format(it), 0.3f)
        pass(everyMs)
    }

    // What is on the screen ------------------------------------------------------------------

    protected fun string(@StringRes id: Int, vararg arguments: Any): String = app.getString(id, *arguments)

    protected fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    protected fun showsMark(@StringRes description: Int) =
        compose.onAllNodes(hasContentDescription(string(description))).fetchSemanticsNodes().isNotEmpty()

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

    protected fun field(): SemanticsNodeInteraction = compose.onNode(hasSetTextAction())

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

    /** Gets through the first minute without watching it. */
    protected fun moveInAs(name: String) {
        allow(*RadioEnvironment.permissions.toTypedArray(), Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(app.getSystemService(PowerManager::class.java)).setIgnoringBatteryOptimizations(app.packageName, true)
        until("the app asks for a name") { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        pass(3_600)
        field().performTextInput(name)
        pass(FRAME)
        tap(string(R.string.intro_name_button))
        // Everything has been granted already, so Android does not ask.
        tap(string(R.string.intro_wings_button))
        until("the chats are there") { shows(string(R.string.chats_empty_button)) }
        pass(900)
        startService()
    }

    protected fun openRadar() {
        tap(string(R.string.tab_radar))
        pass(700)
    }

    protected fun startChatWith(name: String) {
        openRadar()
        compose.onNode(hasSetTextAction()).performTextInput(name)
        pass(FRAME)
        tap(string(R.string.radar_open))
        until("the chat is open") { shows(string(R.string.write_hint)) }
        pass(500)
    }

    protected fun SemanticsNodeInteraction.replace(text: String) {
        performTextReplacement(text)
        pass(FRAME)
    }

    /** Starts the app again the way the launcher does. */
    protected fun restart(): ActivityScenario<MainActivity> = ActivityScenario.launch(MainActivity::class.java)

    protected companion object {
        const val FRAME = 16L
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
