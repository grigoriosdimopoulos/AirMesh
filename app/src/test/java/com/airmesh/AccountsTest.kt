package com.airmesh

import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import com.airmesh.mesh.Beacon
import com.airmesh.mesh.Identity
import com.airmesh.mesh.NodeId
import com.airmesh.ui.model.EntryViewModel
import com.airmesh.ui.model.Forging
import com.airmesh.ui.shoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers

/** A name and its password are all it takes to be somebody, and all that keeps others from being them. */
class AccountsTest : AppTest() {

    private fun leaveAMessage() {
        startChatWith(Friend("Nikos", world))
        send("Keep this")
        awaitMark(R.string.state_waiting)
        press(R.string.back)
        awaitText("Keep this")
        pass(700)
    }

    private fun logOut(forget: Boolean = false) {
        tap(string(R.string.tab_settings))
        pass(800)
        press(string(R.string.log_out))
        awaitText(string(R.string.log_out_question))
        pass(600)
        if (forget) compose.onAllNodes(isToggleable() and hasText(string(R.string.log_out_forget))).onLast().performClick()
        pass(400)
        compose.shoot("story/log-out", 0.4f)
        compose.onAllNodes(hasText(string(R.string.log_out)) and hasClickAction()).onLast().performClick()
        awaitText(string(R.string.entry_new))
        pass(1_200)
    }

    @Test
    fun `the password opens the same account again`() {
        moveInAs("Odysseus")
        val key = ownKey
        leaveAMessage()
        logOut()
        assertFalse(shows("Keep this"))
        assertTrue("Nobody is on the air any more", app.sessions.current == null)

        tap("Odysseus")
        awaitText(string(R.string.entry_known_title))
        pass(700)
        field(1).performTextInput("just a wild guess")
        press(string(R.string.entry_known_button))
        awaitText(string(R.string.entry_wrong_password, "Odysseus"))
        compose.shoot("story/wrong-password", 0.4f)

        pass(700)
        field(1).replace(PASSWORD)
        press(string(R.string.entry_known_button))
        awaitText("Keep this")
        assertEquals(key, ownKey)
    }

    @Test
    fun `everybody has their own name, chats and key`() {
        moveInAs("Odysseus")
        val key = ownKey
        leaveAMessage()
        logOut()

        signUp("ODYSSEUS", "another good password")
        awaitText(string(R.string.entry_taken_here, "ODYSSEUS"))
        pass(700)
        field(0).replace("Penelope")
        press(string(R.string.entry_new_button))
        awaitText(string(R.string.key_new_title))
        pass(3_400)
        press(string(R.string.key_new_button))
        awaitText(string(R.string.chats_empty_title))
        assertFalse(shows("Keep this"))
        assertNotEquals(key, ownKey)
    }

    @Test
    fun `an account that is forgotten leaves nothing behind, but the password brings it back`() {
        moveInAs("Odysseus")
        val key = ownKey
        leaveAMessage()
        logOut(forget = true)
        assertFalse(shows("Odysseus"))

        // Like on a phone that has never seen this account, where a slip of the finger would open another one.
        logIn("Odysseus")
        awaitText(string(R.string.key_check_title))
        assertTrue(compose.onAllNodes(hasText(string(R.string.key_check_no))).fetchSemanticsNodes().isNotEmpty())
        pass(3_400)
        press(string(R.string.key_check_yes))
        awaitText(string(R.string.chats_empty_title))
        assertEquals(key, ownKey)
        assertFalse(shows("Keep this"))
    }

    @Test
    fun `a name that somebody nearby has is taken`() {
        allowAll()
        awaitText(string(R.string.entry_new))
        pass(4_200)
        signUp("Ariádne")
        until("the phone listens around") { callbacks().isNotEmpty() }
        hear("Ariadne", Identity.generate().node)
        awaitText(string(R.string.entry_taken_nearby, "Ariádne"))
        compose.shoot("story/taken", 0.4f)

        pass(700)
        field(0).replace("Kalypso")
        press(string(R.string.entry_new_button))
        awaitText(string(R.string.key_new_title))
    }

    @Test
    fun `whoever turns back at the forge can come again`() {
        allowAll()
        awaitText(string(R.string.entry_new))
        pass(4_200)
        signUp("Ariadne")
        val entry = ViewModelProvider(compose.activity)[EntryViewModel::class.java]
        until("the forge has been lit") { entry.forging.value is Forging.Running }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        awaitText(string(R.string.entry_new_title))
        // The key that nobody waits for any more must not look like one that is still being made.
        repeat(20) {
            pass(100)
            Thread.sleep(20)
            assertEquals(Forging.Idle, entry.forging.value)
        }

        press(string(R.string.entry_new_button))
        awaitText(string(R.string.key_new_title))
    }

    private val adapter get() = app.getSystemService(BluetoothManager::class.java).adapter

    private fun callbacks() = shadowOf(adapter.bluetoothLeScanner).activeScans.mapNotNull { it.scanCallback() }

    /** As if a phone with this [name] was in reach. */
    private fun hear(name: String, node: NodeId) {
        fun field(data: ByteArray) =
            byteArrayOf((data.size + 3).toByte(), -1, Beacon.COMPANY_ID.toByte(), (Beacon.COMPANY_ID shr 8).toByte()) + data
        val record = ReflectionHelpers.callStaticMethod<ScanRecord>(
            ScanRecord::class.java, "parseFromBytes",
            ReflectionHelpers.ClassParameter.from(ByteArray::class.java, field(Beacon.nodeData(node)) + field(Beacon.nameData(name))),
        )
        val result = ScanResult(adapter.getRemoteDevice("00:11:22:33:44:55"), 0, 0, 0, 0, 0, -50, 0, record, 0)
        callbacks().first().onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, result)
    }
}
