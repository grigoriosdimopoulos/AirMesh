package com.airmesh.agents

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.system.OsConstants
import android.util.Log
import com.airmesh.data.SettingsStore
import com.airmesh.llm.Library
import com.airmesh.llm.ModelBrain
import com.airmesh.llm.ModelException
import com.airmesh.llm.NativeModel
import com.airmesh.llm.Pace
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** A model that is in memory. */
interface OpenMind : Brain, AutoCloseable {
    /** How its last thought went, if it says. */
    val pace: Pace? get() = null
}

/** Reads models into memory. */
fun interface Minds {
    /** Takes seconds. Throws when the file is not a model that this phone can run. */
    fun open(file: File, label: String, contextTokens: Int): OpenMind
}

/** Computes with llama.cpp, which is part of the app in a build for every kind of processor. */
class NativeMinds @Inject constructor(private val processor: PhoneProcessor) : Minds {
    /**
     * With how many threads the models compute. On a phone they find that out themselves, again and
     * again, because Android does not leave an app the same cores all the time.
     */
    var threads = NativeModel.AS_MANY_AS_FIT

    override fun open(file: File, label: String, contextTokens: Int): OpenMind {
        NativeModel.load(wanted = processor.library())
        val engine = NativeModel.open(file.path, contextTokens, threads)
        val brain = ModelBrain(engine, label)
        return object : OpenMind, Brain by brain {
            override val pace: Pace? get() = brain.pace
            override fun close() = engine.close()
        }
    }
}

/**
 * How the last thought of the model went on this phone: what it read and wrote, how long that took and
 * on how many threads, with which build of llama.cpp, and how long the model took to get into the
 * memory if it had to.
 */
data class Tempo(val pace: Pace, val library: String?, val wakeMs: Long?)

/** What the model of this phone is doing. */
data class Mind(val model: ModelFile?, val state: State = State.ASLEEP, val tempo: Tempo? = null) {
    enum class State {
        /** Not in memory. It is read when there is something to think about. */
        ASLEEP,
        WAKING,
        THINKING,

        /** In memory and idle. */
        AWAKE,

        /** Could not be read. */
        BROKEN,
    }
}

/**
 * Holds the model that the user has chosen and lets one agent after the other think with it. A model
 * takes most of the memory of a phone, so it is only there while it is needed and for a few minutes after.
 */
@Singleton
class ModelHost @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shelf: ModelShelf,
    private val settings: SettingsStore,
    minds: Minds,
    private val scope: CoroutineScope,
    private val processor: PhoneProcessor,
) {
    /** What reads the models. A test puts something here that needs no phone to compute on. */
    @Volatile var minds: Minds = minds

    /** For how long a model stays in memory after its last thought, in case the next one follows soon. */
    @Volatile internal var awakeMs = AWAKE_MS

    private val _mind = MutableStateFlow(Mind(null))
    val mind: StateFlow<Mind> = _mind.asStateFlow()

    /** The model that ended the app twice in a row and was put away for it, until the user chooses again. */
    private val _fallen = MutableStateFlow<String?>(null)
    val fallen: StateFlow<String?> = _fallen.asStateFlow()

    private val ready = Mutex()
    private var started = false

    /** One thought at a time, and nobody takes the model away in the middle of it. */
    private val thinking = Mutex()
    private var open: Pair<String, OpenMind>? = null
    private var doze: Job? = null

    /** How long the model that is in the memory took to get there. */
    private var wokeIn: Long? = null

    /** Exists while the model computes. If it is there when the app starts, the app did not survive that. */
    private val canary = File(context.noBackupFilesDir, "thinking")

    /** Has to be through before anybody asks for the [brain]. Does its work once. */
    suspend fun start() = ready.withLock {
        if (started) return@withLock
        val files = shelf.refresh()
        var chosen = settings.agent.first().model
        val died = withContext(Dispatchers.IO) { canary.takeIf { it.exists() }?.let { file -> file.readText().also { file.delete() } } }
        if (died != null && processor.library() != Library.PLAIN && endedOnAnInstruction()) {
            // That was not the model. The processor does not know what it says it knows, so every model
            // is computed with what all processors know from now on, and this one gets another go.
            Log.w(TAG, "The processor did not know an instruction of ${processor.library().file}")
            processor.distrust()
        } else if (died != null && died == chosen) {
            // Once may have been bad luck. Twice, and it would go on like that every time the app comes back.
            if (settings.modelFailed() >= MAX_DEATHS) {
                Log.w(TAG, "$died ended the app again and is put away")
                settings.chooseModel(null, fallen = died)
                chosen = null
            }
        }
        _fallen.value = settings.agent.first().fallen
        _mind.value = Mind(files.firstOrNull { it.file == chosen })
        started = true
    }

    /** Whether the app ended the last time because the processor met an instruction that it does not know. */
    private fun endedOnAnInstruction(): Boolean {
        // Older phones do not say how an app ended.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val last = runCatching {
            context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull()
        }.getOrNull() ?: return false
        return last.status == OsConstants.SIGILL &&
            (last.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || last.reason == ApplicationExitInfo.REASON_SIGNALED)
    }

    /** The model to think with, or null when the user has chosen none. */
    fun brain(): Brain? = _mind.value.model?.let(::Thinker)

    /** Null for no model at all. */
    suspend fun choose(file: String?) {
        val model = shelf.files.value.firstOrNull { it.file == file }
        settings.chooseModel(model?.file)
        _fallen.value = null
        _mind.value = Mind(model, if (open?.first == model?.file && model != null) Mind.State.AWAKE else Mind.State.ASLEEP)
        // The other one leaves the memory as soon as it has finished its sentence.
        if (model == null || open?.first != model.file) scope.launch { thinking.withLock { close() } }
    }

    /** Brings a model in from wherever the user keeps it. [onProgress] is told how far the copy is, as [ModelShelf.import] does. */
    suspend fun import(uri: Uri, onProgress: (copied: Long, total: Long) -> Unit = { _, _ -> }): ModelFile {
        val model = shelf.import(uri, onProgress)
        // The first model is the one, without another tap.
        if (_mind.value.model == null) choose(model.file)
        return model
    }

    suspend fun delete(file: String) {
        if (_mind.value.model?.file == file) choose(null)
        shelf.delete(file)
    }

    private fun close() {
        open?.second?.let { runCatching { it.close() }.onFailure { Log.w(TAG, "Could not close the model", it) } }
        open = null
        _mind.value.let { if (it.state == Mind.State.AWAKE) _mind.value = it.copy(state = Mind.State.ASLEEP) }
    }

    private fun show(model: ModelFile, state: Mind.State) {
        // Another model may have been chosen in the meantime, and that one is asleep.
        _mind.value.let { if (it.model?.file == model.file) _mind.value = it.copy(state = state) }
    }

    private inner class Thinker(private val file: ModelFile) : Brain {
        override val model: String get() = file.label

        override suspend fun think(thought: Thought, onText: (String) -> Unit): String = thinking.withLock {
            doze?.cancel()
            val awake = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "airmesh:thinking")
            awake.acquire(MAX_THINKING_MS)
            try {
                withContext(Dispatchers.IO) { canary.writeText(file.file) }
                val mind = open?.takeIf { it.first == file.file }?.second ?: wake()
                show(file, Mind.State.THINKING)
                val begin = SystemClock.elapsedRealtime()
                val answer = mind.think(thought, onText)
                // How long and how much, never what: that is nobody's business but the user's.
                val pace = mind.pace
                val how = pace?.let {
                    ", read ${it.read} tokens in ${it.readMs} ms and wrote ${it.written} in ${it.writeMs} ms with ${it.threads} threads on ${it.cores} cores"
                }.orEmpty()
                Log.i(TAG, "${thought.asked} took ${SystemClock.elapsedRealtime() - begin} ms and has ${answer.length} characters$how")
                if (pace != null) {
                    val tempo = Tempo(pace, NativeModel.library?.file, wokeIn)
                    _mind.value.let { if (it.model?.file == file.file) _mind.value = it.copy(tempo = tempo) }
                }
                settings.modelWorked()
                answer
            } catch (e: BrainException) {
                Log.w(TAG, "${thought.asked} came to nothing: ${e.message} (${e.cause?.message})")
                throw e
            } finally {
                // Whoever does not want the answer any more has cancelled this, and then nothing that waits
                // comes back from waiting. So what must happen comes first and waits for nothing.
                if (awake.isHeld) awake.release()
                if (open?.first == file.file) show(file, Mind.State.AWAKE)
                doze = scope.launch {
                    delay(awakeMs)
                    thinking.withLock { close() }
                }
                withContext(NonCancellable + Dispatchers.IO) { canary.delete() }
            }
        }

        private suspend fun wake(): OpenMind {
            close()
            show(file, Mind.State.WAKING)
            val begin = SystemClock.elapsedRealtime()
            val room = if (file.fit == Fit.EASY) CONTEXT_TOKENS else SMALL_CONTEXT_TOKENS
            val mind = try {
                withContext(Dispatchers.IO) { minds.open(shelf.path(file.file), file.label, room) }
            } catch (e: ModelException) {
                show(file, Mind.State.BROKEN)
                throw BrainException("the model cannot be read", e)
            } catch (e: IOException) {
                show(file, Mind.State.BROKEN)
                throw BrainException("the model cannot be read", e)
            } catch (e: LinkageError) {
                // The part of the app that computes is missing for this kind of phone.
                show(file, Mind.State.BROKEN)
                throw BrainException("this phone cannot run models", e)
            }
            val by = NativeModel.library?.let { ", computed by ${it.file}" }.orEmpty()
            wokeIn = SystemClock.elapsedRealtime() - begin
            Log.i(TAG, "${file.label} is in the memory after $wokeIn ms, with room for $room tokens$by")
            open = file.file to mind
            return mind
        }
    }

    companion object {
        private const val TAG = "AirMeshModel"

        /** How much a model should be able to hold at once: a task, what the helpers wrote, and its answer. */
        const val CONTEXT_TOKENS = 4_096
        private const val SMALL_CONTEXT_TOKENS = 2_048
        private const val AWAKE_MS = 5 * 60_000L
        private const val MAX_THINKING_MS = 20 * 60_000L
        private const val MAX_DEATHS = 2
    }
}
