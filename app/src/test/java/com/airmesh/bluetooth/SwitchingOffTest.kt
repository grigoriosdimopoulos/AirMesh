package com.airmesh.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.os.Handler
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.mesh.NodeId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowBluetoothLeScanner
import java.time.Duration

/** Android takes few orders while Bluetooth is being switched off, but nothing may go on after that. */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class, shadows = [SwitchingOffTest.StrictScanner::class])
@OptIn(ExperimentalCoroutinesApi::class)
class SwitchingOffTest {
    private val adapter = ApplicationProvider.getApplicationContext<android.app.Application>()
        .getSystemService(BluetoothManager::class.java).adapter

    @Before
    fun switchOn() {
        shadowOf(adapter).setState(BluetoothAdapter.STATE_ON)
        shadowOf(adapter).setBleScanAlwaysAvailable(false)
    }

    @Test
    fun `the phone no longer says that it is there`() = runTest(UnconfinedTestDispatcher()) {
        val android = shadowOf(adapter.bluetoothLeAdvertiser)
        val calling = launch { Advertiser(adapter).run(NodeId(42), "Hermes") {} }
        assertEquals(1, android.advertisementRequestCount)

        shadowOf(adapter).setState(BluetoothAdapter.STATE_TURNING_OFF)
        assertNull(adapter.bluetoothLeAdvertiser)
        calling.cancelAndJoin()
        assertEquals(0, android.advertisementRequestCount)
    }

    @Test
    fun `the phone no longer looks for others`() = runTest(UnconfinedTestDispatcher()) {
        val android = shadowOf(adapter.bluetoothLeScanner)
        val found = mutableListOf<ScanResult>()
        val looper = shadowOf(Looper.getMainLooper())
        val searching = launch {
            Scanner(adapter, Handler(Looper.getMainLooper()), found::add)
                .run(MutableStateFlow(ScanSettings.SCAN_MODE_BALANCED), MutableStateFlow(false)) {}
        }
        val callback = android.activeScans.single().scanCallback()!!
        val somebody = ScanResult(adapter.getRemoteDevice("00:11:22:33:44:55"), 0, 0, 0, 0, 0, -50, 0, null, 0)
        callback.onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, somebody)
        looper.idle()
        assertEquals(1, found.size)

        shadowOf(adapter).setState(BluetoothAdapter.STATE_TURNING_OFF)
        searching.cancelAndJoin()
        callback.onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, somebody)
        looper.idleFor(Duration.ofSeconds(2))
        assertEquals("What still comes in does not count", 1, found.size)
        assertEquals("Android has refused so far", 1, android.activeScans.size)

        // To apps Bluetooth now looks switched off, but it stays awake for beacons.
        shadowOf(adapter).setBleScanAlwaysAvailable(true)
        shadowOf(adapter).setState(BluetoothAdapter.STATE_OFF)
        looper.idleFor(Duration.ofSeconds(1))
        assertTrue(android.activeScans.isEmpty())
    }

    /** Refuses orders in the same states as the real one. */
    @Implements(BluetoothLeScanner::class)
    class StrictScanner : ShadowBluetoothLeScanner() {
        private val adapter = ApplicationProvider.getApplicationContext<android.app.Application>()
            .getSystemService(BluetoothManager::class.java).adapter

        @Implementation
        override fun stopScan(callback: ScanCallback) {
            check(shadowOf(adapter).leState in listOf(BluetoothAdapter.STATE_ON, BLE_ON)) { "BT Adapter is not turned ON" }
            super.stopScan(callback)
        }
    }

    private companion object {
        /** Hidden in Android. */
        const val BLE_ON = 15
    }
}
