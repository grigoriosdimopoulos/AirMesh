package com.airmesh.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.R
import com.airmesh.agents.ImportException
import com.airmesh.agents.Stage
import com.airmesh.bluetooth.Obstacle
import com.airmesh.data.Accounts
import com.airmesh.language.Language
import com.airmesh.language.speaking
import com.airmesh.ui.kit.Landing
import com.airmesh.ui.model.AccountWarning
import com.airmesh.ui.model.AgentsState
import com.airmesh.ui.model.ChatsState
import com.airmesh.ui.model.ConversationState
import com.airmesh.ui.model.Forging
import com.airmesh.ui.model.Importing
import com.airmesh.ui.model.KeyCheck
import com.airmesh.ui.model.KeyTarget
import com.airmesh.ui.model.Presence
import com.airmesh.ui.model.RadarState
import com.airmesh.ui.model.Refusal
import com.airmesh.ui.model.TaskState
import com.airmesh.ui.model.ToolGroup
import com.airmesh.ui.model.ToolsState
import com.airmesh.ui.screens.AgentsActions
import com.airmesh.ui.screens.AgentsScreen
import com.airmesh.ui.screens.Arrival
import com.airmesh.ui.screens.ChatInfoSheet
import com.airmesh.ui.screens.ChatsActions
import com.airmesh.ui.screens.ChatsScreen
import com.airmesh.ui.screens.ConversationActions
import com.airmesh.ui.screens.ConversationScreen
import com.airmesh.ui.screens.EntryActions
import com.airmesh.ui.screens.EntryScreen
import com.airmesh.ui.screens.EntryState
import com.airmesh.ui.screens.EntryStep
import com.airmesh.ui.screens.InviteSheet
import com.airmesh.ui.screens.JourneySheet
import com.airmesh.ui.screens.KeySheet
import com.airmesh.ui.screens.ModelsSheet
import com.airmesh.ui.screens.MyKeySheet
import com.airmesh.ui.screens.NewTaskSheet
import com.airmesh.ui.screens.ToolsSheet
import com.airmesh.ui.screens.RadarActions
import com.airmesh.ui.screens.RadarScreen
import com.airmesh.ui.screens.SettingsActions
import com.airmesh.ui.screens.SettingsScreen
import com.airmesh.ui.screens.StatsScreen
import com.airmesh.ui.screens.TaskActions
import com.airmesh.ui.screens.TaskScreen
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@Config(qualifiers = "el-w411dp-h891dp-xxhdpi")
class GreekScreensTest : ScreensTest("el", Language.GREEK)

@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EnglishScreensTest : ScreensTest("en", Language.ENGLISH)

/** On a phone of the days when screens were 16:9. */
@Config(qualifiers = "el-w360dp-h640dp-xhdpi")
class AncientScreensTest : ScreensTest("grc", Language.ANCIENT)

/** The smallest phones that are still around, with large text and the language that needs the most room. */
@Config(qualifiers = "en-w320dp-h568dp-xhdpi", fontScale = 1.3f)
class SmallScreensTest : ScreensTest("small", Language.GREEK)

/** Draws every screen with sample data. */
@RunWith(AndroidJUnit4::class)
abstract class ScreensTest(private val kind: String, private val language: Language) {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val padding = PaddingValues(top = 8.dp, bottom = 112.dp)
    private val conversationActions = ConversationActions({}, {}, {}, {}, {}, { KeyCheck.Incomplete }, {}, {}, {})

    private fun shoot(name: String) = compose.shoot("$kind-$name")

    private fun settle(ms: Long = 2_500) = compose.mainClock.advanceTimeBy(ms)

    private fun string(id: Int) = compose.activity.speaking(language).getString(id)

    // Entry ---------------------------------------------------------------------------------------

    private fun entry(state: EntryState, first: EntryStep = EntryStep.START, arrival: Arrival = Arrival.LANDED) =
        compose.show(language) { EntryScreen(Landing(), arrival, state, EntryActions(), first) }

    private fun state(
        accounts: Accounts = Accounts(), password: String = "", repeated: String = password, forging: Forging = Forging.Idle,
        needsPermissions: Boolean = false,
    ) = EntryState(accounts, language, password, repeated, forging, needsPermissions)

    @Test
    fun start() {
        entry(state())
        settle()
        shoot("start")
    }

    @Test
    fun startWithAccounts() {
        entry(state(Samples.accounts))
        settle()
        shoot("start-accounts")
    }

    @Test
    fun startAfterTheUpdate() {
        entry(state(Accounts(nameWithoutPassword = "Οδυσσέας")))
        settle()
        shoot("start-update")
    }

    @Test
    fun newAccount() {
        entry(state(password = "τρία πουλάκια κάθονταν"), EntryStep.NEW)
        settle(300)
        compose.onNodeWithText(string(R.string.intro_name_hint)).performTextInput("Οδυσσέας")
        settle()
        shoot("new")
    }

    @Test
    fun newAccountWithAPoorPassword() {
        entry(state(password = "12345678", repeated = "1235", forging = Forging.Refused(Refusal.TAKEN_NEARBY)), EntryStep.NEW)
        settle(300)
        compose.onNodeWithText(string(R.string.intro_name_hint)).performTextInput("Νίκος")
        settle()
        shoot("new-refused")
    }

    @Test
    fun knownAccount() {
        entry(state(password = "odyssey", forging = Forging.Refused(Refusal.WRONG_PASSWORD)), EntryStep.KNOWN)
        settle(300)
        compose.onNodeWithText(string(R.string.intro_name_hint)).performTextInput("Οδυσσέας")
        settle()
        shoot("known-refused")
    }

    @Test
    fun wings() {
        entry(state(password = "x", needsPermissions = true), EntryStep.WINGS)
        settle()
        shoot("wings")
    }

    @Test
    fun forge() {
        entry(state(password = "x", forging = Forging.Running(0.55f)), EntryStep.FORGE)
        settle(1_800)
        shoot("forge")
    }

    @Test
    fun newKey() {
        entry(state(password = "x", forging = Forging.Done(Samples.card, isNew = true, certain = true)), EntryStep.FORGE)
        settle(1_450)
        shoot("forge-done")
        settle(5_000)
        shoot("key-new")
    }

    @Test
    fun keyToCompare() {
        entry(state(password = "x", forging = Forging.Done(Samples.card, isNew = false, certain = false)), EntryStep.FORGE)
        settle(6_500)
        shoot("key-check")
    }

    // Inside --------------------------------------------------------------------------------------

    private fun chatList(state: ChatsState) = compose.show(language) {
        ChatsScreen(state, Samples.card, Landing(), Arrival.LANDED, emptyFlow(), padding, ChatsActions())
    }

    @Test
    fun chats() {
        chatList(Samples.chats)
        settle()
        shoot("chats")
    }

    @Test
    fun noChats() {
        chatList(ChatsState(loaded = true, searching = true))
        settle()
        shoot("chats-empty")
    }

    @Test
    fun chatsWithTrouble() {
        chatList(Samples.chats.copy(searching = false, obstacle = Obstacle.BLUETOOTH_OFF, warning = AccountWarning.NAMESAKE, neighbours = emptyList()))
        settle()
        shoot("chats-trouble")
    }

    @Test
    fun conversation() {
        compose.show(language) { ConversationScreen(1, Samples.conversation, "", conversationActions) }
        settle()
        shoot("conversation")
    }

    @Test
    fun emptyConversation() {
        val state = ConversationState(
            loaded = true, name = "Orestis", presence = Presence.Away(Samples.now - 90 * 60_000), key = Samples.KEY,
        )
        compose.show(language) { ConversationScreen(1, state, "Γεια σου! Είσαι", conversationActions) }
        settle()
        shoot("conversation-empty")
    }

    @Test
    fun lockedConversation() {
        val state = Samples.conversation.copy(key = null, confirmed = false, typing = false, presence = Presence.Unknown, firstUnread = null)
        compose.show(language) { ConversationScreen(1, state, "", conversationActions) }
        settle()
        shoot("conversation-locked")
    }

    @Test
    fun journey() {
        compose.show(language) {
            ConversationScreen(1, Samples.conversation, "", conversationActions)
            JourneySheet(Samples.conversation.bubbles[2], "Αριάδνη", {}, {})
        }
        settle()
        shoot("journey")
    }

    @Test
    fun chatInfo() {
        compose.show(language) {
            ConversationScreen(1, Samples.conversation, "", conversationActions)
            ChatInfoSheet(Samples.conversation.copy(confirmed = false), {}, {}, {}, {})
        }
        settle()
        shoot("chat-info")
    }

    @Test
    fun radar() {
        compose.show(language) { RadarScreen(Samples.radar, emptyFlow(), emptyFlow(), padding, RadarActions()) }
        settle(4_000)
        shoot("radar")
    }

    @Test
    fun emptyRadar() {
        compose.show(language) { RadarScreen(RadarState(searching = true), emptyFlow(), emptyFlow(), padding, RadarActions()) }
        settle()
        shoot("radar-empty")
    }

    @Test
    fun stats() {
        compose.show(language) { StatsScreen(Samples.stats, padding) }
        settle(3_000)
        shoot("stats")
    }

    @Test
    fun settings() {
        compose.show(language) { SettingsScreen(Samples.settings, language, SettingsActions(), padding) }
        settle()
        shoot("settings")
        repeat(3) {
            compose.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
            settle(1_200)
        }
        shoot("settings-more")
        compose.onNodeWithText(string(R.string.log_out)).performScrollTo().performClick()
        settle(900)
        shoot("log-out")
    }

    // Agents --------------------------------------------------------------------------------------

    /** Brings the item of the list with this [index] to the top. */
    private fun scrollTo(index: Int) {
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(index)
        settle(1_200)
    }

    @Test
    fun agents() {
        compose.show(language) { AgentsScreen(Samples.agents, Samples.agents.habits.gift, AgentsActions(), padding) }
        settle(3_000)
        shoot("agents")
        scrollTo(4)
        shoot("agents-tools")
        scrollTo(5)
        shoot("agents-tasks")
        scrollTo(11)
        shoot("agents-mesh")
    }

    @Test
    fun toolsOfSomebodyElse() {
        compose.show(language) { AgentsScreen(Samples.agentsOffline, "", AgentsActions(), padding) }
        settle()
        scrollTo(4)
        shoot("agents-tools-lent")
    }

    @Test
    fun toolsOfThePhone() {
        // Android has said no to one, and this phone counts no steps.
        val state = Samples.agents.copy(
            tools = ToolsState(online = true, connected = true, tools = Samples.tools(online = true, switched = Samples.switchedOn + "calls", refused = setOf("calls"), missing = setOf("steps"))),
        )
        compose.show(language) {
            AgentsScreen(state, "", AgentsActions(), padding)
            ToolsSheet(ToolGroup.PHONE, state.tools, { _, _ -> }, {}) {}
        }
        settle()
        shoot("tools-phone")
    }

    @Test
    fun toolsOfThePhoneInTheCopyWithoutTextMessages() {
        val tools = Samples.tools(online = true, leftOut = setOf("sms", "notifications"))
        val state = Samples.agents.copy(tools = ToolsState(online = true, connected = true, tools = tools))
        compose.show(language) {
            AgentsScreen(state, "", AgentsActions(), padding)
            ToolsSheet(ToolGroup.PHONE, state.tools, { _, _ -> }, {}) {}
        }
        settle()
        shoot("tools-phone-plain")
    }

    @Test
    fun toolsOfTheMesh() {
        compose.show(language) {
            AgentsScreen(Samples.agents, "", AgentsActions(), padding)
            ToolsSheet(ToolGroup.MESH, Samples.agents.tools, { _, _ -> }, {}) {}
        }
        settle()
        shoot("tools-mesh")
    }

    @Test
    fun toolsThatCount() {
        compose.show(language) {
            AgentsScreen(Samples.agents, "", AgentsActions(), padding)
            ToolsSheet(ToolGroup.COUNTS, Samples.agents.tools, { _, _ -> }, {}) {}
        }
        settle()
        shoot("tools-counts")
    }

    @Test
    fun toolsThatGoOnline() {
        compose.show(language) {
            AgentsScreen(Samples.agentsOffline, "", AgentsActions(), padding)
            ToolsSheet(ToolGroup.ONLINE, Samples.agentsOffline.tools, { _, _ -> }, {}) {}
        }
        settle()
        shoot("tools-online")
    }

    @Test
    fun agentsOnTheFirstDay() {
        val state = AgentsState(loaded = true, name = Samples.card.name, tools = ToolsState(tools = Samples.tools(online = false, switched = emptySet())))
        compose.show(language) { AgentsScreen(state, "", AgentsActions(), padding) }
        settle()
        shoot("agents-empty")
        scrollTo(2)
        shoot("agents-empty-more")
    }

    @Test
    fun models() {
        val state = Samples.agents.copy(importing = Importing(310_000_000, 806_000_000))
        compose.show(language) {
            AgentsScreen(state, "", AgentsActions(), padding)
            ModelsSheet(state, AgentsActions()) {}
        }
        settle()
        shoot("models")
    }

    @Test
    fun modelThatIsNoModel() {
        val state = AgentsState(loaded = true, name = Samples.card.name, importError = ImportException.Reason.NOT_A_MODEL)
        compose.show(language) {
            AgentsScreen(state, "", AgentsActions(), padding)
            ModelsSheet(state, AgentsActions()) {}
        }
        settle()
        shoot("models-error")
    }

    @Test
    fun invitation() {
        compose.show(language) {
            AgentsScreen(Samples.agents, "", AgentsActions(), padding)
            InviteSheet(Samples.agents.contacts, {}) {}
        }
        settle()
        shoot("invite")
    }

    @Test
    fun newTask() {
        compose.show(language) {
            AgentsScreen(Samples.agents, "", AgentsActions(), padding)
            NewTaskSheet(Samples.agents, {}, {}) {}
        }
        settle(1_500)
        compose.onNodeWithText(string(R.string.task_hint)).performTextInput(Samples.task.text)
        settle()
        shoot("task-new")
    }

    @Test
    fun taskOnItsWay() {
        compose.show(language) { TaskScreen(Samples.task, TaskActions()) }
        settle(3_300)
        shoot("task")
        scrollTo(5)
        shoot("task-parts")
    }

    @Test
    fun taskThatIsDone() {
        compose.show(language) { TaskScreen(Samples.taskDone, TaskActions()) }
        settle()
        shoot("task-done")
        scrollTo(4)
        shoot("task-done-credits")
    }

    @Test
    fun taskOfOneAgentAlone() {
        val state = TaskState(
            loaded = true, text = "Γράψε ένα ποίημα για το Αιγαίο", stage = Stage.WORKING, name = Samples.card.name,
            writing = "Γαλάζιο φως πάνω στο κύμα,\nτο καΐκι γυρίζει αργά", createdAt = Samples.now - 30_000,
        )
        compose.show(language) { TaskScreen(state, TaskActions()) }
        settle()
        shoot("task-alone")
    }

    @Test
    fun taskThatTakesATool() {
        compose.show(language) { TaskScreen(Samples.taskLooking, TaskActions()) }
        settle()
        shoot("task-tool")
    }

    @Test
    fun taskThatTookTools() {
        compose.show(language) { TaskScreen(Samples.taskLooked, TaskActions()) }
        settle()
        shoot("task-tools-done")
    }

    @Test
    fun taskThatGotSomethingReady() {
        compose.show(language) { TaskScreen(Samples.taskReady, TaskActions()) }
        settle()
        shoot("task-offer")
    }

    /** Everything that can be got ready, and one that the phone would not take. */
    @Test
    fun taskWithEveryKindOfButton() {
        compose.show(language) {
            TaskScreen(Samples.taskReady.copy(offers = Samples.offers, stuck = setOf(Samples.offers[5])), TaskActions())
        }
        settle()
        scrollTo(3)
        shoot("task-offers")
    }

    // Keys ----------------------------------------------------------------------------------------

    private fun keySheet(target: KeyTarget, typed: String, found: KeyCheck) {
        compose.show(language) {
            ChatsScreen(Samples.chats, Samples.card, Landing(), Arrival.LANDED, emptyFlow(), padding, ChatsActions())
            KeySheet(target, { found }, { _, _ -> }, {})
        }
        settle(1_500)
        compose.onNode(hasContentDescription(string(R.string.key_field))).performTextInput(typed)
        settle(1_200)
    }

    @Test
    fun keyHalfTyped() {
        keySheet(KeyTarget.Person("c3", "Orestis"), "4165054588", KeyCheck.Incomplete)
        shoot("key-typing")
    }

    @Test
    fun keyMistyped() {
        keySheet(KeyTarget.Chat("Zoe"), "41650545881189188018", KeyCheck.Mistyped)
        shoot("key-mistyped")
    }

    @Test
    fun keyOfSomebodyUnknown() {
        keySheet(KeyTarget.Anybody, "41650545881189188019", KeyCheck.Right(null))
        settle(1_500)
        shoot("key-open")
    }

    @Test
    fun ownKey() {
        compose.show(language) {
            ChatsScreen(Samples.chats, Samples.card, Landing(), Arrival.LANDED, emptyFlow(), padding, ChatsActions())
            MyKeySheet(Samples.card, {})
        }
        settle()
        shoot("key-own")
    }

    // Languages -----------------------------------------------------------------------------------

    @Test
    fun curtain() {
        compose.show(language) {
            SettingsScreen(Samples.settings, language, SettingsActions(), padding)
            LanguageVeil(wanted = language, spoken = Language.entries.first { it != language }) {}
        }
        for (moment in 1..3) {
            settle(if (moment == 1) 300 else 340)
            shoot("curtain-$moment")
        }
    }
}
