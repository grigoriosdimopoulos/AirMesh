package com.airmesh.phone

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.KeyEvent
import com.airmesh.data.ChatDao
import com.airmesh.tools.Lamp
import com.airmesh.tools.Mate
import com.airmesh.tools.Mates
import com.airmesh.tools.Speaker
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val TAG = "AirMeshPhone"

/**
 * The light beside the camera on the back of the phone. Switching it takes no permission, and nothing is
 * seen through the camera for it.
 */
class AndroidLamp(private val context: Context) : Lamp {
    private val manager get() = context.getSystemService(CameraManager::class.java)

    /** The camera that has the light, the one on the back first. Nothing on a phone without one. */
    private val camera: String? by lazy { find() }

    /** What the phone has said about the light, which its owner also switches from above the screen. */
    @Volatile private var lit: Boolean? = null
    private val told = CountDownLatch(1)

    /** The phone tells on a thread of its own, so that whoever waits for the first word of it may be on any other. */
    private val listening: Boolean by lazy { listen() }

    private fun find(): String? = try {
        val manager = manager
        manager?.cameraIdList.orEmpty()
            .filter { manager?.getCameraCharacteristics(it)?.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            .minByOrNull { if (manager?.getCameraCharacteristics(it)?.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) 0 else 1 }
    } catch (e: CameraAccessException) {
        null
    } catch (e: RuntimeException) {
        // A phone whose cameras cannot be asked about has no light that could be switched either.
        Log.w(TAG, "The cameras of this phone cannot be asked", e)
        null
    }

    private fun listen(): Boolean {
        val camera = camera ?: return false
        return try {
            val thread = HandlerThread("AirMeshLamp").apply { start() }
            checkNotNull(manager).registerTorchCallback(
                object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        if (cameraId != camera) return
                        lit = enabled
                        told.countDown()
                    }

                    override fun onTorchModeUnavailable(cameraId: String) {
                        // The camera is in use: whether its light is on, only the app that uses it knows.
                        if (cameraId == camera) told.countDown()
                    }
                },
                Handler(thread.looper),
            )
            true
        } catch (e: RuntimeException) {
            Log.w(TAG, "Nobody tells this app about the flashlight", e)
            false
        }
    }

    override fun lit(): Boolean? {
        camera ?: return null
        // The first word comes right after the question. Without one, it is taken to be off.
        if (listening && lit == null) told.await(FIRST_WORD_MS, TimeUnit.MILLISECONDS)
        return lit ?: false
    }

    override fun light(on: Boolean): Boolean {
        val camera = camera ?: return false
        return try {
            checkNotNull(manager).setTorchMode(camera, on)
            lit = on
            true
        } catch (e: CameraAccessException) {
            false
        } catch (e: RuntimeException) {
            Log.w(TAG, "The flashlight cannot be switched", e)
            false
        }
    }

    private companion object {
        const val FIRST_WORD_MS = 600L
    }
}

/** How loud the phone is, and the keys that every app that plays music listens to. */
class AndroidSpeaker(private val context: Context) : Speaker {
    private val audio get() = context.getSystemService(AudioManager::class.java)

    private fun code(stream: Speaker.Stream): Int = when (stream) {
        Speaker.Stream.MEDIA -> AudioManager.STREAM_MUSIC
        Speaker.Stream.RING -> AudioManager.STREAM_RING
        Speaker.Stream.ALARM -> AudioManager.STREAM_ALARM
    }

    /** The lowest and the highest step of a stream. Some cannot be switched off altogether. */
    private fun steps(audio: AudioManager, code: Int): IntRange? {
        val least = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) audio.getStreamMinVolume(code) else 0
        return (least..audio.getStreamMaxVolume(code)).takeIf { it.last > it.first }
    }

    private fun percent(step: Int, steps: IntRange): Int = ((step - steps.first) * 100.0 / (steps.last - steps.first)).roundToInt().coerceIn(0, 100)

    override fun level(stream: Speaker.Stream): Int? = try {
        val audio = audio
        val code = code(stream)
        audio?.let { steps(it, code) }?.let { percent(audio.getStreamVolume(code), it) }
    } catch (e: RuntimeException) {
        null
    }

    override fun set(stream: Speaker.Stream, percent: Int): Int? {
        val audio = audio ?: return null
        val code = code(stream)
        return try {
            // A phone that is one loudness throughout, as some that are part of a car or a television.
            if (audio.isVolumeFixed) return null
            val steps = steps(audio, code) ?: return null
            val now = audio.getStreamVolume(code)
            var wanted = (steps.first + (steps.last - steps.first) * percent.coerceIn(0, 100) / 100.0).roundToInt()
            // Less than one step was asked for, and a step is the least that the phone can do.
            if (wanted == now && percent > percent(now, steps)) wanted = now + 1
            if (wanted == now && percent < percent(now, steps)) wanted = now - 1
            wanted = wanted.coerceIn(steps.first, steps.last)
            if (wanted != now) audio.setStreamVolume(code, wanted, 0)
            percent(audio.getStreamVolume(code), steps)
        } catch (e: SecurityException) {
            // Silencing the ringtone would change whether the phone may disturb, which is not for an app to decide.
            null
        } catch (e: RuntimeException) {
            Log.w(TAG, "The volume cannot be changed", e)
            null
        }
    }

    override fun playing(): Boolean = try {
        audio?.isMusicActive == true
    } catch (e: RuntimeException) {
        false
    }

    override fun press(key: Speaker.Key) {
        val code = when (key) {
            Speaker.Key.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            Speaker.Key.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            Speaker.Key.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            Speaker.Key.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        try {
            val audio = audio ?: return
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        } catch (e: RuntimeException) {
            Log.w(TAG, "No key of the music can be pressed", e)
        }
    }
}

/**
 * Those the owner of the account can write to over AirMesh: the chats that have the key of the other.
 *
 * A tool asks who they are before it knows whether a task is for it, and cannot wait then. So they are in
 * memory from [load] on.
 */
class RoomMates(private val chats: ChatDao) : Mates {
    @Volatile private var mates: List<Mate> = emptyList()

    suspend fun load() {
        mates = chats.reachable().map { Mate(it.name, it.id.toString()) }
    }

    /** Keeps up with the chats for as long as the account is logged in. */
    suspend fun follow() {
        chats.watchReachable().collect { rows -> mates = rows.map { Mate(it.name, it.id.toString()) } }
    }

    override fun all(): List<Mate> = mates
}
