package com.airmesh

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.airmesh.agents.Asked
import com.airmesh.agents.Deed
import com.airmesh.agents.ScriptedBrain
import com.airmesh.agents.ScriptedTool
import com.airmesh.agents.Stage
import com.airmesh.agents.Standing
import com.airmesh.agents.TestMinds
import com.airmesh.agents.Thought
import com.airmesh.agents.ToolException
import com.airmesh.tools.CannedWeb
import com.airmesh.tools.Page
import com.airmesh.tools.Web
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The agent of the real app with its tools. The model is played by somebody who says what a test can
 * check, and so is the internet: nothing in a test leaves the computer that it runs on.
 */
class ToolsInAppTest : AgentsAppTest() {
    private val minds = TestMinds(ScriptedBrain("Odysseus", thinkMs = 250))

    /** Held back by whoever wants to see what the screen shows while a tool is at work. */
    @Volatile private var slow: CountDownLatch? = null

    private val internet = CannedWeb("geocoding" to PLACE, "forecast" to FORECAST)

    /** The internet of the test, as far as the owner of the phone lets the agent go there. */
    private inner class Gate(private val allowed: () -> Boolean) : Web {
        // Whether there really is a way shows when something is asked for.
        override fun open() = allowed()

        override suspend fun read(address: String, most: Int): Page {
            if (!allowed()) throw ToolException(Deed.Outcome.OFFLINE, Web.NO_WAY)
            slow?.await(20, TimeUnit.SECONDS)
            return internet.read(address, most)
        }
    }

    @Before
    fun aModelAndAnInternetWithoutAPhone() {
        host.minds = minds
        app.sessions.workshop.web = { allowed -> Gate(allowed) }
        app.sessions.workshop.settlesMs = 300
        // A model that wants to know the weather wherever it has a way to find out.
        minds.brain.answer = ::wantsTheWeather
    }

    private fun wantsTheWeather(thought: Thought): String? =
        if (thought.asked == Asked.TOOLS && "weather" in thought.choice && "weather" in thought.text.lowercase()) "weather: Elati" else null

    /** Tells the app what Android tells it when the phone finds a way to the internet or loses it. */
    private fun network(there: Boolean) {
        val manager = app.getSystemService(ConnectivityManager::class.java)
        val network = manager.activeNetwork!!
        val able = ShadowNetworkCapabilities.newInstance().also { shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
        shadowOf(manager).networkCallbacks.forEach { if (there) it.onCapabilitiesChanged(network, able) else it.onLost(network) }
        until("the app knows") { app.sessions.workshop.connected.value == there }
    }

    private fun standing(tool: String): String? {
        compose.onNodeWithTag("tool-$tool").performScrollTo()
        return compose.onNodeWithTag("tool-$tool").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
    }

    private fun deeds(task: java.util.UUID) = runBlocking { Deed.read(dao.task(task.toString())!!.deeds) }

    @Test
    fun `the agent looks things up once its owner lets it`() {
        moveInAs("Odysseus")
        network(there = true)
        bringModel()

        // What needs no internet is there from the start, and nothing else.
        scrollTo(string(R.string.tools_title))
        assertEquals(string(R.string.tool_ready), standing("calculator"))
        for (tool in listOf("weather", "news", "search", "wikipedia", "page")) assertEquals(tool, string(R.string.tool_waiting), standing(tool))
        assertFalse(runBlocking { agents.online.first() })
        film("tools-off", 6, 120)

        val first = giveTask("What is the weather in Elati today?")
        until("the answer is there") { stage(first) == Stage.DONE }
        // The model was not even asked about tools that it cannot use, and answered from what it knows.
        assertEquals(listOf(Asked.ANSWER), minds.brain.thoughts.map { it.asked })
        assertTrue(deeds(first).isEmpty())
        assertTrue("Nothing leaves the phone that its owner has not allowed", internet.asked.isEmpty())
        awaitText("Odysseus did(What is the weather in Elati today?)")
        assertTrue(compose.onAllNodesWithTag("deed").fetchSemanticsNodes().isEmpty())
        press(R.string.back)
        awaitText(string(R.string.agent_mine))

        // The owner lets it, right where they write what they want to know.
        scrollTo(string(R.string.task_new))
        press(string(R.string.task_new))
        awaitText(string(R.string.task_helpers))
        pass(700)
        pressOnSheet(string(R.string.tools_online))
        until("it is written down") { runBlocking { dao.habits() }?.online == true }
        closeSheet()
        scrollTo(string(R.string.tools_title))
        until("the tools are lit") { standing("weather") == string(R.string.tool_ready) }
        for (tool in listOf("calculator", "news", "search", "wikipedia", "page")) assertEquals(tool, string(R.string.tool_ready), standing(tool))
        film("tools-on", 6, 120)

        minds.brain.thoughts.clear()
        slow = CountDownLatch(1)
        val second = giveTask("What is the weather in Elati today?")
        // While the tool is at work, the screen says what the agent is doing.
        until("the agent is looking it up") { compose.onAllNodesWithTag("using").fetchSemanticsNodes().isNotEmpty() }
        awaitText(string(R.string.task_using))
        assertTrue(shows(string(R.string.tool_weather)) && shows("Elati"))
        film("task-using", 6, 120)
        slow!!.countDown()
        until("the answer is there") { stage(second) == Stage.DONE }

        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), minds.brain.thoughts.map { it.asked })
        // Every tool is there to choose from, so that what the model is told about them is the same for every task.
        assertEquals(setOf("calculator", "weather", "news", "search", "wikipedia", "page"), minds.brain.thoughts.first().choice.toSet())
        // The model answered from what the tool found.
        val answered = minds.brain.thoughts.last().text
        assertTrue(answered, "The weather in Elati" in answered && "light snow" in answered)
        // Which place of that name it was is what is kept of it.
        assertEquals(listOf(Deed("weather", "Elati (Thessaly, Greece)", Deed.Outcome.DONE)), deeds(second))
        // Two questions went out, and all that anybody got to know is the name of the place.
        assertEquals(2, internet.asked.size)
        assertTrue(internet.asked.toString(), internet.asked.all { it.startsWith("https://") && "open-meteo.com" in it })
        assertTrue(internet.asked.first(), "name=Elati" in internet.asked.first() && "Odysseus" !in internet.asked.toString())

        awaitText(string(R.string.task_deeds))
        assertEquals(1, compose.onAllNodesWithTag("deed").fetchSemanticsNodes().size)
        assertTrue(shows(string(R.string.deed_done)))
        film("task-deeds", 6, 120)
    }

    @Test
    fun `a phone that loses its way says so and goes on`() {
        moveInAs("Odysseus")
        network(there = true)
        bringModel()
        runBlocking { agents.setOnline(true) }
        scrollTo(string(R.string.tools_title))
        until("the tools are lit") { standing("weather") == string(R.string.tool_ready) }
        assertTrue(compose.onAllNodesWithTag("tools-note").fetchSemanticsNodes().isEmpty())

        network(there = false)
        until("the tools are dark") { standing("weather") == string(R.string.tool_waiting) }
        assertEquals(string(R.string.tool_ready), standing("calculator"))
        awaitText(string(R.string.tools_no_way))
        film("tools-no-way", 6, 120)

        val task = giveTask("What is the weather in Elati today?")
        until("the answer is there") { stage(task) == Stage.DONE }
        assertEquals(listOf(Asked.ANSWER), minds.brain.thoughts.map { it.asked })
        assertTrue(internet.asked.isEmpty())

        // The way goes while the tool is on it: the agent answers with what it has.
        press(R.string.back)
        awaitText(string(R.string.agent_mine))
        network(there = true)
        internet.there = false
        minds.brain.thoughts.clear()
        val next = giveTask("What is the weather in Elati today?")
        until("the answer is there") { stage(next) == Stage.DONE }
        assertEquals(listOf(Asked.TOOLS, Asked.ANSWER), minds.brain.thoughts.map { it.asked })
        assertEquals(listOf(Deed("weather", "Elati", Deed.Outcome.OFFLINE)), deeds(next))
        awaitText(string(R.string.deed_offline))
        film("task-deed-offline", 6, 120)
    }

    @Test
    fun `what needs the internet is borrowed from the mesh`() {
        moveInAs("Odysseus")
        // The phone of Ariadne may go online, and this one may not.
        val weather = ScriptedTool("weather", online = true).apply { answer = { "The weather in $it: 3 °C, light snow." } }
        val ariadne = Colleague("Ariadne", world, tools = listOf(weather))
        befriend(ariadne)
        bringModel()
        hire(ariadne)
        until("her agent has said what it lends") { member(ariadne)?.hands == "weather" }

        scrollTo(string(R.string.tools_title))
        until("the tool is lit") { standing("weather") == string(R.string.tool_ready) }
        assertEquals(string(R.string.tool_waiting), standing("search"))
        awaitText(string(R.string.tools_lent, "Ariadne"))
        assertFalse(runBlocking { agents.online.first() })
        film("tools-lent", 6, 120)

        // The whole task stays here: only what the tool is given goes to her phone.
        val task = giveTask("What is the weather in Elati today?") { pressOnSheet("Ariadne") }
        until("the answer is there") { stage(task) == Stage.DONE }
        assertEquals(listOf("Elati"), weather.uses)
        assertEquals(listOf(Deed("weather", "Elati", Deed.Outcome.DONE, by = "Ariadne")), deeds(task))
        assertTrue(minds.brain.thoughts.last().text, "The weather in Elati: 3 °C, light snow." in minds.brain.thoughts.last().text)
        assertTrue("Her model was not asked anything", ariadne.brain!!.thoughts.isEmpty())
        assertTrue("This phone did not go online", internet.asked.isEmpty())
        awaitText(string(R.string.deed_done) + " · " + string(R.string.deed_by, "Ariadne"))
        film("task-deed-lent", 6, 120)
    }

    @Test
    fun `the phone lends its tools to those its agent works for`() {
        moveInAs("Odysseus")
        network(there = true)
        // Zoe has a model and no way to the internet.
        val own = ScriptedTool("weather", online = true).apply { allowed = false }
        val zoe = Colleague("Zoe", world, tools = listOf(own))
        zoe.brain!!.answer = ::wantsTheWeather
        befriend(zoe)
        bringModel()
        runBlocking { zoe.agency.invite(session.identity.address, "Odysseus") }
        until("Zoe has asked") { runBlocking { dao.lead(zoe.node.toString()) } != null }
        scrollTo(string(R.string.serve_invited, "Zoe"))
        press(string(R.string.serve_accept))
        until("Zoe knows") { zoe.members.singleOrNull()?.standing == Standing.JOINED }
        // Nothing is lent that the owner of this phone has not allowed.
        assertTrue(zoe.members.single().profile!!.hands.isEmpty())

        runBlocking { agents.setOnline(true) }
        until("Zoe hears what she can borrow") { zoe.members.single().profile?.hands?.toSet() == setOf("weather", "news", "search", "wikipedia", "page") }

        val task = runBlocking { zoe.agency.start("What is the weather in Elati today?", council = false, helpers = emptyList(), withMe = true, mayShare = false, waitMs = 60_000) }
        until("Zoe has her answer") { zoe.task(task)?.stage == Stage.DONE }
        assertEquals(listOf(Deed("weather", "Elati", Deed.Outcome.DONE, by = "Odysseus")), zoe.task(task)!!.deeds)
        assertTrue(own.uses.isEmpty())
        assertEquals(2, internet.asked.size)
        assertTrue(zoe.brain!!.thoughts.last().text, "light snow" in zoe.brain!!.thoughts.last().text)
        assertTrue("The model of this phone was not asked", minds.brain.thoughts.isEmpty())

        // And not any more once the owner takes it back.
        runBlocking { agents.setOnline(false) }
        until("Zoe hears that it is over") { zoe.members.single().profile?.hands?.isEmpty() == true }
        val next = runBlocking { zoe.agency.start("What is the weather in Elati today?", council = false, helpers = emptyList(), withMe = true, mayShare = false, waitMs = 60_000) }
        until("Zoe has her answer") { zoe.task(next)?.stage == Stage.DONE }
        assertTrue(zoe.task(next)!!.deeds.isEmpty())
        assertEquals(2, internet.asked.size)
    }

    private companion object {
        const val PLACE = """{"results":[{"id":1,"name":"Elati","latitude":39.5,"longitude":21.5333,"elevation":905.0,"country":"Greece","admin1":"Thessaly"}]}"""

        const val FORECAST = """{"latitude":39.5,"longitude":21.5,"timezone":"Europe/Athens","elevation":905.0,
            "current":{"time":"2026-12-29T09:15","temperature_2m":2.6,"apparent_temperature":-0.8,"relative_humidity_2m":86,"precipitation":0.3,"weather_code":71,"wind_speed_10m":11.6},
            "daily":{"time":["2026-12-29","2026-12-30"],"weather_code":[73,3],"temperature_2m_max":[4.6,6.2],"temperature_2m_min":[-1.4,-2.0],
            "precipitation_sum":[4.25,0.0],"precipitation_probability_max":[90,35],"wind_speed_10m_max":[19.0,12.1]}}"""
    }
}
