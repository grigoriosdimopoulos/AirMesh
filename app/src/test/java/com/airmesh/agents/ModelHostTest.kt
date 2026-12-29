package com.airmesh.agents

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.system.OsConstants
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.AirMeshApp
import com.airmesh.llm.Library
import com.airmesh.llm.ModelException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowActivityManager
import org.robolectric.shadows.ShadowPowerManager
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** The models of a phone: how they get in, which one thinks, and what it costs the phone. */
@RunWith(AndroidJUnit4::class)
class ModelHostTest {
    private val app: AirMeshApp = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val minds = TestMinds(ScriptedBrain("Mind", thinkMs = 60))
    private val settings get() = app.sessions.settings
    private val canary get() = File(app.noBackupFilesDir, "thinking")
    private val thought = Thought(Asked.ANSWER, "rules", listOf(Passage("What is the capital of Greece?")), 64, 0.3f, about = "a question")

    @Before
    fun begin() {
        TestModels.phoneMemory(app, 8L shl 30)
        // The app looks at its models when it starts, and that should be over before a test puts some there.
        runBlocking { app.sessions.await() }
    }

    @After
    fun end() = scope.cancel()

    /** The app after a start: nothing of what it knew is left but its files. */
    private fun host(minds: Minds = this.minds, processor: PhoneProcessor = PhoneProcessor(app)) =
        ModelHost(app, ModelShelf(app), settings, minds, scope, processor).apply { awakeMs = 150 }

    private fun put(file: String, name: String? = "Gemma 3 1B", weight: Int = 4_096) =
        File(ModelShelf(app).directory.apply { mkdirs() }, file).writeBytes(TestModels.bytes(name, weight = weight))

    private fun <T> wait(what: String, value: () -> T?): T {
        repeat(400) {
            value()?.let { return it }
            Thread.sleep(10)
        }
        throw AssertionError("Never happened: $what")
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        wait(what) { Unit.takeIf { condition() } }
    }

    /** What the model says, or null when it cannot say anything. Nothing else may go wrong. */
    private suspend fun answerOf(host: ModelHost): String? = try {
        host.brain()!!.think(thought)
    } catch (e: BrainException) {
        null
    }

    @Test
    fun `a model takes the memory of the phone only while it has something to think about`() = runBlocking {
        put("gemma.gguf")
        settings.chooseModel("gemma.gguf")
        val host = host()
        host.start()
        assertEquals(Mind(host.mind.value.model, Mind.State.ASLEEP), host.mind.value)
        assertEquals("Gemma 3 1B · Q4_K_M", host.brain()?.model)
        assertTrue("Nothing was read yet", minds.opened.isEmpty())

        val states = CopyOnWriteArrayList<Mind.State>()
        val watching = launch(Dispatchers.Default) { host.mind.collect { states += it.state } }
        waitFor("somebody watches") { states.isNotEmpty() }
        assertEquals("Mind did(a question)", host.brain()!!.think(thought))
        assertEquals(listOf("gemma.gguf"), minds.opened.toList())
        assertEquals(1, minds.inMemory)
        // The next thought comes soon enough to find it still there.
        delay(50)
        host.brain()!!.think(thought)
        assertEquals(1, minds.opened.size)
        assertFalse("Nothing is left of the note that tells a crash from a rest", canary.exists())

        waitFor("it leaves the memory") { minds.inMemory == 0 }
        waitFor("it rests") { host.mind.value.state == Mind.State.ASLEEP }
        watching.cancel()
        assertEquals(
            listOf(Mind.State.ASLEEP, Mind.State.WAKING, Mind.State.THINKING, Mind.State.AWAKE, Mind.State.THINKING, Mind.State.AWAKE, Mind.State.ASLEEP),
            states.toList(),
        )

        // And it comes back when it is needed.
        host.brain()!!.think(thought)
        assertEquals(listOf("gemma.gguf", "gemma.gguf"), minds.opened.toList())
        assertEquals(listOf(ModelHost.CONTEXT_TOKENS, ModelHost.CONTEXT_TOKENS), minds.contexts.toList())
    }

    @Test
    fun `everybody who wants to think takes their turn`() = runBlocking {
        put("gemma.gguf")
        settings.chooseModel("gemma.gguf")
        val host = host()
        host.start()
        val answers = List(4) { async(Dispatchers.Default) { host.brain()!!.think(thought) } }.awaitAll()
        assertEquals(List(4) { "Mind did(a question)" }, answers)
        assertEquals("A model cannot think two things at once", 0, minds.brain.overlaps)
        assertEquals(1, minds.opened.size)
    }

    @Test
    fun `the note about thinking is there for as long as the model thinks`() = runBlocking {
        put("gemma.gguf")
        settings.chooseModel("gemma.gguf")
        val host = host()
        host.start()
        minds.brain.thinkMs = 600
        val thinking = async(Dispatchers.Default) { host.brain()!!.think(thought) }
        waitFor("the model thinks") { host.mind.value.state == Mind.State.THINKING }
        assertEquals("gemma.gguf", canary.readText())
        assertTrue("The phone stays awake for it", ShadowPowerManager.getLatestWakeLock().isHeld)
        thinking.await()
        assertFalse(canary.exists())
        assertFalse(ShadowPowerManager.getLatestWakeLock().isHeld)

        // Whoever does not want the answer any more does not leave the note behind either.
        val unwanted = async(Dispatchers.Default) { host.brain()!!.think(thought) }
        waitFor("the model thinks") { minds.brain.started == 2 }
        unwanted.cancel()
        waitFor("the note is gone") { !canary.exists() }
        assertEquals(Mind.State.AWAKE, wait("it is free again") { host.mind.value.state.takeIf { it != Mind.State.THINKING } })
        // And it does not stay in memory for good because of that.
        waitFor("it leaves the memory") { minds.inMemory == 0 }
        assertFalse("The phone may sleep again", ShadowPowerManager.getLatestWakeLock().isHeld)
    }

    @Test
    fun `a model that ends the app twice in a row is put away`() = runBlocking {
        put("heavy.gguf", "Llama 3.1 8B")
        settings.chooseModel("heavy.gguf")

        // Android took the app while the model was thinking: once may be bad luck.
        canary.writeText("heavy.gguf")
        val second = host()
        second.start()
        assertEquals("heavy.gguf", second.mind.value.model?.file)
        assertNull(second.fallen.value)
        assertFalse(canary.exists())

        canary.writeText("heavy.gguf")
        val third = host()
        third.start()
        assertNull("It would go on like that with every start", third.mind.value.model)
        assertNull(third.brain())
        assertEquals("heavy.gguf", third.fallen.value)
        assertEquals("heavy.gguf", settings.agent.first().fallen)

        // The user is told, and that stays until they choose again.
        val fourth = host()
        fourth.start()
        assertEquals("heavy.gguf", fourth.fallen.value)
        fourth.choose("heavy.gguf")
        assertNull(fourth.fallen.value)
        assertEquals("heavy.gguf", fourth.mind.value.model?.file)
        assertNull(settings.agent.first().fallen)
    }

    /** A phone whose processor says that it has got as far as the faster builds of the library need. */
    private fun newer() = PhoneProcessor(app, "aarch64", emptyList()) {
        "processor\t: 0\nFeatures\t: fp asimd crc32 atomics fphp asimdhp asimdrdm asimddp\nCPU implementer\t: 0x41\nCPU part\t: 0xd0b\n"
    }

    /** What Android remembers of the end of the app. */
    private fun ended(reason: Int, status: Int) = shadowOf(app.getSystemService(ActivityManager::class.java)).addApplicationExitInfo(
        ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder().setProcessName(app.packageName).setReason(reason).setStatus(status).build(),
    )

    @Test
    fun `a processor that did not know an instruction is not asked again, and the model stays`() = runBlocking {
        put("gemma.gguf")
        settings.chooseModel("gemma.gguf")
        assertEquals(Library.DOT, newer().library())

        // The app ended on an instruction of the faster library while the model was thinking.
        canary.writeText("gemma.gguf")
        ended(ApplicationExitInfo.REASON_CRASH_NATIVE, OsConstants.SIGILL)
        val second = host(processor = newer())
        second.start()
        assertEquals("It was not the model", "gemma.gguf", second.mind.value.model?.file)
        assertNull(second.fallen.value)
        assertFalse(canary.exists())
        assertEquals("From now on what every processor knows", Library.PLAIN, newer().library())

        // With that one, a model is given up like on any other phone: when it ends the app twice in a row.
        canary.writeText("gemma.gguf")
        ended(ApplicationExitInfo.REASON_CRASH_NATIVE, OsConstants.SIGILL)
        val third = host(processor = newer())
        third.start()
        assertEquals("The time before did not count against it", "gemma.gguf", third.mind.value.model?.file)
        canary.writeText("gemma.gguf")
        ended(ApplicationExitInfo.REASON_CRASH_NATIVE, OsConstants.SIGILL)
        val fourth = host(processor = newer())
        fourth.start()
        assertEquals("gemma.gguf", fourth.fallen.value)
    }

    @Test
    fun `a phone that does not let its processor be read gets what every phone can run`() {
        assertEquals(Library.PLAIN, PhoneProcessor(app, "aarch64", emptyList()) { throw IOException("nothing to read here") }.library())
        assertEquals(Library.PLAIN, PhoneProcessor(app, "x86_64", emptyList()) { "flags\t: sse4_2 avx2\n" }.library())
        assertEquals(Library.PLAIN, PhoneProcessor(app, "aarch64", listOf("samsungexynos9810")) { "Features\t: crc32 atomics fphp asimdhp asimdrdm asimddp\n" }.library())
    }

    @Test
    fun `an app that ended for another reason keeps its faster library`() = runBlocking {
        put("heavy.gguf", "Llama 3.1 8B")
        settings.chooseModel("heavy.gguf")

        // Android needed the memory, or the model was more than the phone could hold.
        canary.writeText("heavy.gguf")
        ended(ApplicationExitInfo.REASON_LOW_MEMORY, 0)
        val second = host(processor = newer())
        second.start()
        assertEquals(Library.DOT, newer().library())
        assertEquals("heavy.gguf", second.mind.value.model?.file)

        canary.writeText("heavy.gguf")
        ended(ApplicationExitInfo.REASON_CRASH_NATIVE, OsConstants.SIGSEGV)
        val third = host(processor = newer())
        third.start()
        assertEquals(Library.DOT, newer().library())
        assertEquals("That was the model", "heavy.gguf", third.fallen.value)

        // An end on an instruction long ago, while nothing was thinking, says nothing about the library.
        ended(ApplicationExitInfo.REASON_CRASH_NATIVE, OsConstants.SIGILL)
        host(processor = newer()).start()
        assertEquals(Library.DOT, newer().library())
    }

    @Test
    fun `a model that has worked since is forgiven`() = runBlocking {
        put("gemma.gguf")
        settings.chooseModel("gemma.gguf")
        canary.writeText("gemma.gguf")
        val second = host()
        second.start()
        second.brain()!!.think(thought)

        // Weeks later Android takes the app again, which has nothing to do with the time before.
        canary.writeText("gemma.gguf")
        val third = host()
        third.start()
        assertEquals("gemma.gguf", third.mind.value.model?.file)
        assertNull(third.fallen.value)
    }

    @Test
    fun `the note of another model does not count against the one that is chosen`() = runBlocking {
        put("gemma.gguf")
        put("other.gguf", "Qwen3 1.7B")
        settings.chooseModel("gemma.gguf")
        repeat(3) {
            canary.writeText("other.gguf")
            val host = host()
            host.start()
            assertEquals("gemma.gguf", host.mind.value.model?.file)
        }
    }

    @Test
    fun `a model that cannot be read says so and takes nothing with it`() = runBlocking {
        put("gemma.gguf")
        settings.chooseModel("gemma.gguf")
        val host = host()
        host.start()
        minds.failure = ModelException(ModelException.Reason.UNREADABLE, "made for another machine")
        assertNull(answerOf(host))
        assertEquals(Mind.State.BROKEN, host.mind.value.state)
        assertFalse(canary.exists())

        // A phone of a kind the app has no engine for is no reason to end the app either.
        minds.failure = UnsatisfiedLinkError("no airmesh_llm in java.library.path")
        assertNull(answerOf(host))
        assertEquals(Mind.State.BROKEN, host.mind.value.state)

        minds.failure = null
        assertEquals("Mind did(a question)", host.brain()!!.think(thought))
        assertEquals(Mind.State.AWAKE, host.mind.value.state)
    }

    @Test
    fun `another model takes the place of the one in memory`() = runBlocking {
        put("gemma.gguf")
        put("qwen.gguf", "Qwen3 1.7B")
        settings.chooseModel("gemma.gguf")
        val host = host()
        host.start()
        assertEquals(listOf("Gemma 3 1B", "Qwen3 1.7B"), ModelShelf(app).refresh().map { it.title })
        host.brain()!!.think(thought)
        assertEquals(1, minds.inMemory)

        host.choose("qwen.gguf")
        assertEquals("qwen.gguf", settings.agent.first().model)
        assertEquals(Mind.State.ASLEEP, host.mind.value.state)
        waitFor("the first one leaves") { minds.inMemory == 0 }
        host.brain()!!.think(thought)
        assertEquals(listOf("gemma.gguf", "qwen.gguf"), minds.opened.toList())
        assertEquals(1, minds.inMemory)

        // A thought that is on its way gets to its end with the model it began with.
        minds.brain.thinkMs = 400
        val thinking = async(Dispatchers.Default) { host.brain()!!.think(thought) }
        waitFor("the model thinks") { host.mind.value.state == Mind.State.THINKING }
        host.choose(null)
        assertNull(host.brain())
        assertEquals("Mind did(a question)", thinking.await())
        waitFor("nothing is in memory") { minds.inMemory == 0 }
        assertNull(settings.agent.first().model)
        assertEquals(Mind(null), host.mind.value)
    }

    @Test
    fun `a model that is tight for the phone gets less to hold at once`() = runBlocking {
        TestModels.phoneMemory(app, 512L shl 20)
        put("gemma.gguf")
        settings.chooseModel("gemma.gguf")
        val host = host()
        host.start()
        assertEquals(Fit.TIGHT, host.mind.value.model?.fit)
        host.brain()!!.think(thought)
        assertEquals(listOf(2_048), minds.contexts.toList())
    }

    @Test
    fun `the first model that comes in is the one, and deleting it leaves none`() = runBlocking {
        val host = host()
        host.start()
        assertNull(host.brain())
        val first = host.import(Downloads.offer(app, "gemma-3-1b-it-Q4_K_M.gguf", TestModels.bytes("Gemma 3 1B")))
        assertEquals(first, host.mind.value.model)
        assertEquals("gemma-3-1b-it-Q4_K_M.gguf", settings.agent.first().model)
        val second = host.import(Downloads.offer(app, "qwen3.gguf", TestModels.bytes("Qwen3 1.7B")))
        assertEquals("The user has chosen, and another file does not change that", first, host.mind.value.model)

        host.brain()!!.think(thought)
        host.delete(first.file)
        assertNull(host.mind.value.model)
        assertNull(settings.agent.first().model)
        waitFor("it leaves the memory") { minds.inMemory == 0 }
        assertEquals(listOf(second.file), ModelShelf(app).directory.list()!!.toList())
        // What is left is not chosen behind the back of the user.
        assertNull(host().apply { start() }.brain())
    }

    @Test
    fun `the model computes on the fast cores and leaves two to everything else`() {
        fun cores(vararg kinds: Pair<Int, Long>) = kinds.flatMap { (count, speed) -> List(count) { speed } }
        // One very fast core, three fast ones and four small ones.
        assertEquals(4, ModelHost.threads(8, cores(1 to 3_200_000L, 3 to 2_800_000L, 4 to 2_000_000L)))
        // Two fast and six small ones that are not much slower.
        assertEquals(6, ModelHost.threads(8, cores(2 to 2_200_000L, 6 to 1_800_000L)))
        assertEquals(2, ModelHost.threads(8, cores(2 to 2_400_000L, 6 to 1_600_000L)))
        // One core that leaves all the others far behind does not compute alone.
        assertEquals(2, ModelHost.threads(8, cores(1 to 3_000_000L, 7 to 1_800_000L)))
        // Four of a kind: with a thread on each of them, the screen would hold the model up.
        assertEquals(2, ModelHost.threads(4, cores(4 to 1_800_000L)))
        assertEquals(1, ModelHost.threads(2, cores(2 to 1_800_000L)))
        assertEquals(1, ModelHost.threads(1, cores(1 to 1_800_000L)))
        // A phone that does not tell, like an emulator.
        assertEquals(listOf(1, 1, 2, 4, 4), listOf(1, 2, 4, 8, 16).map { ModelHost.threads(it, null) })
    }
}
