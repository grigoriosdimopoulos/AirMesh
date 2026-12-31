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

/**
 * The real app on a phone that is made up, the same every time, see [Pocket]. What Android asks the owner
 * is asked here, and answered the way a person would.
 */
abstract class PocketAppTest : AgentsAppTest() {
    protected val pocket = Pocket()
    protected val minds = TestMinds(ScriptedBrain("Odysseus", thinkMs = 250))
    protected val internet = CannedWeb()

    @Before
    fun aPhoneThatIsMadeUp() {
        host.minds = minds
        // A phone that counts steps, like most.
        shadowOf(app.getSystemService(SensorManager::class.java)).addSensor(ShadowSensor.newInstance(Sensor.TYPE_STEP_COUNTER))
        val workshop = app.sessions.workshop
        workshop.phone = pocket.phone
        workshop.clock = { pocket.now }
        workshop.zone = { pocket.zone }
        workshop.web = { internet }
    }

    protected fun switches(): Set<String> = Gate.read(runBlocking { dao.habits() }?.tools.orEmpty())

    protected fun openTools(group: ToolGroup) {
        scrollTo(string(R.string.tools_title))
        compose.onNodeWithTag("tools-${group.name.lowercase()}").performScrollTo().performClick()
        until("the sheet is there") { sheet() != null }
        pass(700)
    }

    /** What the card of the tools says about those of a kind. */
    protected fun counted(group: ToolGroup): String {
        val line = compose.onNodeWithTag("tools-${group.name.lowercase()}", useUnmergedTree = true).fetchSemanticsNode()
        fun texts(node: SemanticsNode): List<String> = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap(::texts)
        return texts(line).joinToString(" | ")
    }

    /** The tools on the sheet that is open, and how each of them stands. */
    protected fun standings(): Map<String, String?> =
        compose.onAllNodes(SemanticsMatcher("a tool") { node -> node.config.getOrNull(SemanticsProperties.TestTag)?.matches(Regex("tool-[a-z]+")) == true })
            .fetchSemanticsNodes().associate { it.config[SemanticsProperties.TestTag].removePrefix("tool-") to it.config.getOrNull(SemanticsProperties.StateDescription) }

    /** Waits until the sheet that is open says this about a tool. */
    protected fun awaitStanding(tool: String, said: Int) = until("$tool: ${string(said)}") { standings()[tool] == string(said) }

    /** Flips the switch of a tool on the sheet that is open. */
    protected fun flip(tool: String) {
        compose.onNodeWithTag("tool-$tool").performSemanticsAction(SemanticsActions.OnClick)
        pass(200)
    }

    protected fun pressTag(tag: String) {
        compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        pass(200)
    }

    protected fun helps(tool: String) = compose.onAllNodesWithTag("tool-help-$tool").fetchSemanticsNodes().isNotEmpty()

    /** What Android asks the owner at this moment, answered with a yes for [given] and a no for the rest. */
    protected fun answer(vararg given: String): List<String> {
        val request = shadowOf(compose.activity).lastRequestedPermission
        allow(*given)
        val results = IntArray(request.requestedPermissions.size) {
            if (request.requestedPermissions[it] in given) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        }
        compose.runOnUiThread {
            compose.activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, results)
            // Android has one question open at a time, and this was the answer to it.
            ReflectionHelpers.setField(Activity::class.java, compose.activity, "mHasCurrentPermissionsRequest", false)
        }
        pass(200)
        return request.requestedPermissions.toList()
    }

    /** The owner comes back from a page of the settings of Android. */
    protected fun comeBack() {
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        compose.runOnUiThread { shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_CANCELED, null) }
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED).moveToState(Lifecycle.State.RESUMED)
        pass(200)
    }

    /** Asks the agent, waits for it, and comes back to where the tools are. */
    protected fun ask(question: String): UUID {
        val task = giveTask(question)
        until("the answer is there") { stage(task) == Stage.DONE }
        pass(600)
        press(R.string.back)
        awaitText(string(R.string.agent_mine))
        return task
    }

    protected fun said(task: UUID): String = runBlocking { dao.task(task.toString())!!.result.orEmpty() }

    protected fun deeds(task: UUID) = runBlocking { Deed.read(dao.task(task.toString())!!.deeds) }
}
