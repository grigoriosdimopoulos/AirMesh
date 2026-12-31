package com.airmesh.phone

import android.app.Application
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.data.AirMeshDatabase
import com.airmesh.data.ChatEntity
import com.airmesh.tools.Mate
import com.airmesh.tools.Speaker
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowCameraCharacteristics

/** What the agent does on the phone itself: the light on its back, how loud it is, and whom its owner can write to. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class DoingTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val cameras = app.getSystemService(CameraManager::class.java)
    private val audio = app.getSystemService(AudioManager::class.java)

    private fun camera(id: String, flash: Boolean, back: Boolean) {
        val told = ShadowCameraCharacteristics.newCameraCharacteristics()
        shadowOf(told).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, flash)
        shadowOf(told).set(CameraCharacteristics.LENS_FACING, if (back) CameraCharacteristics.LENS_FACING_BACK else CameraCharacteristics.LENS_FACING_FRONT)
        shadowOf(cameras).addCamera(id, told)
    }

    @Test
    fun `the light on the back is switched, and the phone is believed about how it stands`() {
        // One camera that looks at the owner and lights their face, one without a light, and the one on the back.
        camera("0", flash = true, back = false)
        camera("1", flash = false, back = true)
        camera("2", flash = true, back = true)
        val lamp = AndroidLamp(app)
        assertEquals("Nothing was said about it, so it is taken to be off", false, lamp.lit())

        assertTrue(lamp.light(true))
        assertTrue(shadowOf(cameras).getTorchMode("2"))
        assertEquals(true, lamp.lit())

        // The owner switches it off themselves, from above the screen.
        cameras.setTorchMode("2", false)
        assertEquals(false, lamp.lit())
        // Asked to switch off what is off already: nothing is wrong with that.
        assertTrue(lamp.light(false))
        assertFalse(shadowOf(cameras).getTorchMode("2"))
        assertTrue(lamp.light(true))
        assertEquals(true, lamp.lit())
    }

    @Test
    fun `a phone without a light says so instead of pretending`() {
        camera("0", flash = false, back = true)
        val lamp = AndroidLamp(app)
        assertNull(lamp.lit())
        assertFalse(lamp.light(true))
        // And one without any camera at all.
        shadowOf(cameras).removeCamera("0")
        val none = AndroidLamp(app)
        assertNull(none.lit())
        assertFalse(none.light(true))
    }

    @Test
    fun `a light that cannot be switched is not said to be on`() {
        camera("0", flash = true, back = true)
        val lamp = AndroidLamp(app)
        assertTrue(lamp.light(true))
        // The camera is gone, as when another app holds it: Android refuses.
        shadowOf(cameras).removeCamera("0")
        assertFalse(lamp.light(false))
        assertEquals("What it was before is still what is known", true, lamp.lit())
    }

    @Test
    fun `how loud the phone is, in hundredths of what it can do`() {
        val speaker = AndroidSpeaker(app)
        // The music has fifteen steps and is on the seventh, the ringing has seven and is on the last.
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 7, 0)
        audio.setStreamVolume(AudioManager.STREAM_RING, 7, 0)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 7, 0)
        assertEquals(47, speaker.level(Speaker.Stream.MEDIA))
        assertEquals(100, speaker.level(Speaker.Stream.RING))
        assertEquals(100, speaker.level(Speaker.Stream.ALARM))

        assertEquals(80, speaker.set(Speaker.Stream.MEDIA, 80))
        assertEquals(12, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertEquals("Only the music was asked for", 7, audio.getStreamVolume(AudioManager.STREAM_RING))
        assertEquals(80, speaker.level(Speaker.Stream.MEDIA))

        // A little louder is one step louder, although a step is more than what was asked for.
        assertEquals(87, speaker.set(Speaker.Stream.MEDIA, 82))
        assertEquals(13, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertEquals(80, speaker.set(Speaker.Stream.MEDIA, 85))
        assertEquals(100, speaker.set(Speaker.Stream.MEDIA, 100))
        assertEquals("Louder than everything is everything", 100, speaker.set(Speaker.Stream.MEDIA, 250))
        assertEquals(15, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertEquals(0, speaker.set(Speaker.Stream.MEDIA, 0))
        assertEquals(0, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertEquals(0, speaker.set(Speaker.Stream.MEDIA, -5))

        assertEquals(57, speaker.set(Speaker.Stream.RING, 60))
        assertEquals(4, audio.getStreamVolume(AudioManager.STREAM_RING))
        assertEquals(29, speaker.set(Speaker.Stream.ALARM, 30))
        assertEquals(2, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        assertEquals(0, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
    }

    @Test
    fun `the keys of the music are pressed the way a headset presses them`() {
        val speaker = AndroidSpeaker(app)
        assertFalse(speaker.playing())
        shadowOf(audio).setIsMusicActive(true)
        assertTrue(speaker.playing())

        speaker.press(Speaker.Key.NEXT)
        speaker.press(Speaker.Key.PAUSE)
        speaker.press(Speaker.Key.PLAY)
        speaker.press(Speaker.Key.PREVIOUS)
        assertEquals(
            listOf(KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                .flatMap { listOf(KeyEvent.ACTION_DOWN to it, KeyEvent.ACTION_UP to it) },
            shadowOf(audio).dispatchedMediaKeyEvents.map { it.action to it.keyCode },
        )
    }

    @Test
    fun `whom the owner can write to over AirMesh is whoever they have the key of`() = runBlocking {
        val database = AirMeshDatabase.open(app, "mates.db")
        val chats = database.chats()
        val bob = chats.insert(ChatEntity(name = "Bob", nameKey = "bob", code = 11_111, createdAt = 1))
        // Somebody whose message came before their key: there is nothing yet to write to them with.
        chats.insert(ChatEntity(name = "Stranger", nameKey = "stranger", createdAt = 2))
        val mates = RoomMates(chats)
        assertTrue("Nothing before the file was read", mates.all().isEmpty())
        mates.load()
        assertEquals(listOf(Mate("Bob", bob.toString())), mates.all())

        // Whoever is added while the account is logged in is known without asking again.
        val following = launch { mates.follow() }
        val maria = chats.insert(ChatEntity(name = "Μαρία", nameKey = "μαρια", code = 22_222, createdAt = 3))
        withTimeout(5_000) { while (mates.all().size < 2) delay(20) }
        assertEquals(listOf(Mate("Bob", bob.toString()), Mate("Μαρία", maria.toString())), mates.all())
        chats.delete(bob)
        withTimeout(5_000) { while (mates.all().size > 1) delay(20) }
        assertEquals(listOf(Mate("Μαρία", maria.toString())), mates.all())
        following.cancelAndJoin()
        database.close()
    }
}
