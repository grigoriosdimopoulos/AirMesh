package com.airmesh

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.airmesh.agents.AgencyEvent
import com.airmesh.agents.Downloads
import com.airmesh.agents.Stage
import com.airmesh.agents.Standing
import com.airmesh.agents.TestModels
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.robolectric.Shadows.shadowOf
import java.util.UUID

/** What it takes to use the agents of the app the way a person does. */
abstract class AgentsAppTest : AppTest() {
    protected val host get() = app.sessions.host
    protected val session get() = app.sessions.current!!
    protected val agents get() = session.agents
    protected val dao get() = session.database.agents()

    @Before
    fun aPhoneWithMemory() = TestModels.phoneMemory(app, 8L shl 30)

    protected fun alerts(): List<Notification> = app.getSystemService(NotificationManager::class.java)
        .activeNotifications.filter { it.tag.orEmpty().startsWith("agents") }.map { it.notification }

    protected fun title(alert: Notification) = alert.extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    protected fun openAgents() {
        tap(string(R.string.tab_agents))
        awaitText(string(R.string.agent_mine))
        pass(900)
    }

    /** Picks a file the way Android lets the user do it, and waits for whatever the app makes of it. */
    protected fun pick(name: String, content: ByteArray) = pick(Downloads.offer(app, name, content))

    protected fun pick(picked: Uri) {
        pressOnSheet(string(R.string.models_add))
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, asked.intent.action)
        // Any kind of file, and the looking begins with what was downloaded.
        assertEquals("*/*", asked.intent.type)
        assertEquals("primary:Download", DocumentsContract.getDocumentId(asked.intent.getParcelableExtra(DocumentsContract.EXTRA_INITIAL_URI)))
        compose.runOnUiThread { shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_OK, Intent().setData(picked)) }
        pass(300)
    }

    /** The first model of the phone, brought the way a user does it. */
    protected fun bringModel(title: String = "Gemma 3 1B") = bringModel(Downloads.offer(app, "${title.replace(' ', '-')}.gguf", TestModels.bytes(title)))

    protected fun bringModel(picked: Uri) {
        openAgents()
        assertTrue(shows(string(R.string.agent_no_model)))
        press(string(R.string.models_add))
        awaitText(string(R.string.models_title))
        pass(700)
        pick(picked)
        until("the model is the one the agent thinks with") { host.mind.value.model != null }
        awaitText(string(R.string.models_chosen), substring = true)
        closeSheet()
        awaitText(host.mind.value.model!!.title)
    }

    protected fun awaitText(text: String, substring: Boolean) =
        until("\"$text\" is on the screen") { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }

    /** They have a chat, which is what it takes to ask somebody for their agent. */
    protected fun befriend(vararg colleagues: Colleague) = colleagues.forEach { colleague ->
        colleague.meet(app)
        until("${colleague.name} knows the phone") { colleague.peers.any { it.name == "Odysseus" } }
        colleague.write(ownKey, "Hello from ${colleague.name}")
        until("${colleague.name} has a chat") { runBlocking { session.database.chats().byNode(colleague.node.toString()) } != null }
    }

    /** Asks for the agents of these people, who all say yes. */
    protected fun hire(vararg colleagues: Colleague) {
        scrollTo(string(R.string.crew_invite))
        press(string(R.string.crew_invite))
        awaitText(string(R.string.invite_title))
        pass(700)
        for (colleague in colleagues) {
            compose.onAllNodesWithText(colleague.name).onLast().performClickAndPass()
            until("${colleague.name} was asked") { colleague.events.any { it is AgencyEvent.Invited } }
            runBlocking { colleague.agency.answer(session.identity.node, joins = true) }
            until("${colleague.name} is in") { member(colleague)?.standing == Standing.JOINED.code }
        }
        awaitText(string(R.string.invite_member))
        closeSheet()
    }

    protected fun SemanticsNodeInteraction.performClickAndPass() {
        performClick()
        pass(FRAME)
    }

    protected fun news(count: Int) = app.resources.getQuantityString(R.plurals.agents_news, count, count)

    protected fun member(colleague: Colleague) = runBlocking { dao.member(colleague.node.toString()) }

    /** Writes a task into the sheet for it and sends it off with what the sheet suggests. Returns its id. */
    protected fun giveTask(text: String, before: () -> Unit = {}): UUID {
        scrollTo(string(R.string.task_new))
        press(string(R.string.task_new))
        awaitText(string(R.string.task_helpers))
        pass(700)
        compose.onAllNodes(hasSetTextAction()).onLast().performTextInput(text)
        pass(FRAME)
        before()
        pressOnSheet(string(R.string.task_start))
        until("the task has its page") { shows(string(R.string.task_title)) }
        return runBlocking { UUID.fromString(dao.watchOwn().first().first().id) }
    }

    protected fun stage(task: UUID) = runBlocking { dao.task(task.toString()) }?.let { Stage.of(it.stage) }
}
