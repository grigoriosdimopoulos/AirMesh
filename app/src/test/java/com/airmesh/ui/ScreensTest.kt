package com.airmesh.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.R
import com.airmesh.bluetooth.Obstacle
import com.airmesh.ui.hermes.Landing
import com.airmesh.ui.model.ChatsState
import com.airmesh.ui.model.ConversationState
import com.airmesh.ui.model.Presence
import com.airmesh.ui.model.RadarState
import com.airmesh.ui.screens.Arrival
import com.airmesh.ui.screens.ChatInfoSheet
import com.airmesh.ui.screens.ChatsScreen
import com.airmesh.ui.screens.ConversationActions
import com.airmesh.ui.screens.ConversationScreen
import com.airmesh.ui.screens.JourneySheet
import com.airmesh.ui.screens.RadarScreen
import com.airmesh.ui.screens.SettingsActions
import com.airmesh.ui.screens.SettingsScreen
import com.airmesh.ui.screens.StatsScreen
import com.airmesh.ui.screens.WelcomeScreen
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@Config(qualifiers = "el-w411dp-h891dp-xxhdpi")
class GreekScreensTest : ScreensTest("el")

/** The smallest phones that are still around, with large text. */
@Config(qualifiers = "en-w320dp-h568dp-xhdpi", fontScale = 1.3f)
class SmallScreensTest : ScreensTest("small")

/** A phone of the days when screens were 16:9. */
@Config(qualifiers = "el-w360dp-h640dp-xhdpi")
class ShortScreensTest : ScreensTest("short")

/** Draws every screen with sample data. */
@RunWith(AndroidJUnit4::class)
abstract class ScreensTest(private val kind: String) {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val padding = PaddingValues(top = 8.dp, bottom = 112.dp)
    private val conversationActions = ConversationActions({}, {}, {}, {}, {}, {}, {})
    private val settingsActions = SettingsActions({}, {}, {}, {}, {}, {}, {})

    private fun shoot(name: String) = compose.shoot("$kind-$name")

    private fun settle(ms: Long = 2_500) = compose.mainClock.advanceTimeBy(ms)

    @Test
    fun chats() {
        compose.show { ChatsScreen(Samples.chats, Landing(), Arrival.LANDED, emptyFlow(), padding, {}, {}, {}, {}) }
        settle()
        shoot("chats")
    }

    @Test
    fun noChats() {
        val state = ChatsState(loaded = true, searching = true, obstacle = Obstacle.BLUETOOTH_OFF)
        compose.show { ChatsScreen(state, Landing(), Arrival.LANDED, emptyFlow(), padding, {}, {}, {}, {}) }
        settle()
        shoot("chats-empty")
    }

    @Test
    fun conversation() {
        compose.show { ConversationScreen(1, Samples.conversation, "", conversationActions) }
        settle()
        shoot("conversation")
    }

    @Test
    fun emptyConversation() {
        val state = ConversationState(loaded = true, name = "Orestis", twin = true, presence = Presence.Away(Samples.now - 90 * 60_000))
        compose.show { ConversationScreen(1, state, "Γεια σου! Είσαι", conversationActions) }
        settle()
        shoot("conversation-empty")
    }

    @Test
    fun journey() {
        compose.show {
            ConversationScreen(1, Samples.conversation, "", conversationActions)
            JourneySheet(Samples.conversation.bubbles[2], "Αριάδνη", {}, {})
        }
        settle()
        shoot("journey")
    }

    @Test
    fun chatInfo() {
        compose.show {
            ConversationScreen(1, Samples.conversation, "", conversationActions)
            ChatInfoSheet(Samples.conversation, {}, {})
        }
        settle()
        shoot("chat-info")
    }

    @Test
    fun radar() {
        compose.show { RadarScreen(Samples.radar, emptyFlow(), emptyFlow(), padding, {}, {}, {}) }
        settle(4_000)
        shoot("radar")
    }

    @Test
    fun emptyRadar() {
        compose.show { RadarScreen(RadarState(searching = true), emptyFlow(), emptyFlow(), padding, {}, {}, {}) }
        settle()
        shoot("radar-empty")
    }

    @Test
    fun stats() {
        compose.show { StatsScreen(Samples.stats, padding) }
        settle(3_000)
        shoot("stats")
    }

    @Test
    fun settings() {
        compose.show { SettingsScreen(Samples.settings, settingsActions, padding) }
        settle()
        shoot("settings")
    }

    @Test
    fun welcome() {
        compose.show { WelcomeScreen(Landing(), Arrival.LANDED, true, false, false, {}, {}, {}) }
        settle()
        shoot("welcome")
    }

    @Test
    fun wings() {
        compose.show { WelcomeScreen(Landing(), Arrival.LANDED, true, false, false, {}, {}, {}) }
        compose.onNode(hasSetTextAction()).performTextInput("Αριάδνη")
        settle(200)
        compose.onNode(hasSetTextAction()).performImeAction()
        settle()
        compose.onNodeWithText(compose.activity.getString(R.string.intro_wings_button)).assertExists()
        shoot("wings")
    }
}
