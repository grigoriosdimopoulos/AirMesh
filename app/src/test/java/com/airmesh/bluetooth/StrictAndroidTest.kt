package com.airmesh.bluetooth

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.mesh.MeshLink
import com.airmesh.mesh.NodeId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBluetoothGattServer
import org.robolectric.shadows.ShadowBluetoothLeScanner
import java.time.Duration

/** Android does not follow every order, and sometimes it does not even say so. */
@RunWith(AndroidJUnit4::class)
@Config(
    application = Application::class,
    shadows = [StrictAndroidTest.StrictScanner::class, StrictAndroidTest.QuickServer::class],
)
@OptIn(ExperimentalCoroutinesApi::class)
class StrictAndroidTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val adapter = app.getSystemService(BluetoothManager::class.java).adapter
    private val scanner get() = Shadow.extract<StrictScanner>(adapter.bluetoothLeScanner)
    private val looper = shadowOf(Looper.getMainLooper())

    @Before
    fun switchOn() {
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, true)
        shadowOf(app).grantPermissions(*RadioEnvironment.permissions.toTypedArray())
        shadowOf(adapter).setState(BluetoothAdapter.STATE_ON)
        shadowOf(adapter).setBleScanAlwaysAvailable(false)
    }

    private suspend fun search(onResult: (ScanResult) -> Unit = {}) =
        Scanner(adapter, Handler(Looper.getMainLooper()), onResult)
            .run(MutableStateFlow(ScanSettings.SCAN_MODE_BALANCED), MutableStateFlow(false)) {}

    // While Bluetooth is being switched off Android takes few orders, but nothing may go on after that.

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
        val android = scanner
        val found = mutableListOf<ScanResult>()
        val searching = launch { search(found::add) }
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

    // Too many scans in a short time

    @Test
    fun `a scan that was refused is started until Android gives in`() = runTest(UnconfinedTestDispatcher()) {
        scanner.isFedUp = true
        val searching = launch { search() }
        advanceTimeBy(20_000)
        assertTrue(scanner.activeScans.isEmpty())

        scanner.isFedUp = false
        advanceTimeBy(2_001)
        assertEquals(1, scanner.activeScans.size)

        advanceTimeBy(2_001)
        val orders = scanner.orders
        advanceTimeBy(60_000)
        assertEquals("It runs, so there is no reason to go on", orders, scanner.orders)
        searching.cancelAndJoin()
    }

    // News that come late or never

    @Test
    fun `everything starts anew when Bluetooth was off, even if it is on again before the news gets here`() {
        val environment = RadioEnvironment(app)
        val running = start(MeshRadio(app, environment))
        val before = await { scanner.activeScans.singleOrNull()?.scanCallback() }

        for (state in listOf(BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF)) {
            app.sendBroadcast(Intent(BluetoothAdapter.ACTION_STATE_CHANGED).putExtra(BluetoothAdapter.EXTRA_STATE, state))
        }
        await { scanner.activeScans.singleOrNull()?.scanCallback()?.takeIf { it != before } }
        assertNull(environment.obstacle.value)
        running.cancel()
    }

    @Test
    fun `everything starts even if there is no news that Bluetooth is on`() {
        shadowOf(adapter).setState(BluetoothAdapter.STATE_OFF)
        val environment = RadioEnvironment(app)
        val running = start(MeshRadio(app, environment))
        pass(Duration.ofSeconds(20))
        assertEquals(Obstacle.BLUETOOTH_OFF, environment.obstacle.value)

        shadowOf(adapter).setState(BluetoothAdapter.STATE_ON)
        await { scanner.activeScans.singleOrNull() }
        running.cancel()
    }

    private fun start(radio: MeshRadio): Job {
        val nobody = object : LinkEvents {
            override fun onUp(link: MeshLink) = Unit
            override fun onBytes(link: MeshLink, bytes: ByteArray) = Unit
            override fun onDown(link: MeshLink) = Unit
        }
        return CoroutineScope(Dispatchers.Default).launch {
            radio.run(NodeId(42), MutableStateFlow("Hermes"), nobody, MutableStateFlow(emptyList()))
        }
    }

    private fun <T : Any> await(result: () -> T?): T {
        repeat(400) {
            result()?.let { return it }
            pass(STEP)
        }
        throw AssertionError("Nothing happened")
    }

    /** Lets time pass for all threads. */
    private fun pass(time: Duration) = repeat((time.toMillis() / STEP.toMillis()).toInt()) {
        looper.idleFor(STEP)
        Thread.sleep(2)
    }

    /** Refuses orders in the same cases as the real one, and in the same way. */
    @Implements(BluetoothLeScanner::class)
    class StrictScanner : ShadowBluetoothLeScanner() {
        private val adapter = ApplicationProvider.getApplicationContext<Application>()
            .getSystemService(BluetoothManager::class.java).adapter

        /** The real one is after five scans within 30 seconds. */
        var isFedUp = false
        var orders = 0
            private set

        @Implementation
        override fun startScan(filters: List<ScanFilter>, settings: ScanSettings, callback: ScanCallback) {
            orders++
            if (activeScans.any { it.scanCallback() == callback }) {
                callback.onScanFailed(ScanCallback.SCAN_FAILED_ALREADY_STARTED)
            } else if (!isFedUp) {
                super.startScan(filters, settings, callback)
            }
        }

        @Implementation
        override fun stopScan(callback: ScanCallback) {
            check(shadowOf(adapter).leState in listOf(BluetoothAdapter.STATE_ON, BLE_ON)) { "BT Adapter is not turned ON" }
            super.stopScan(callback)
        }
    }

    /** Offers a service at once. */
    @Implements(BluetoothGattServer::class)
    class QuickServer : ShadowBluetoothGattServer() {
        @Implementation
        override fun addService(service: BluetoothGattService): Boolean {
            gattServerCallback.onServiceAdded(BluetoothGatt.GATT_SUCCESS, service)
            return super.addService(service)
        }
    }

    private companion object {
        /** Hidden in Android. */
        const val BLE_ON = 15
        val STEP: Duration = Duration.ofMillis(50)
    }
}
