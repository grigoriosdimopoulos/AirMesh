package com.airmesh.phone

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.location.Location
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.tools.Power
import com.airmesh.tools.Program
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * What the app makes of what Android measures. Android is played here by something that says what a test
 * tells it to. A real one, with sensors that an emulator moves, is asked in the scenario of the build.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class MetersTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun allow(vararg permissions: String) = shadowOf(app).grantPermissions(*permissions)

    // Battery --------------------------------------------------------------------------------

    private fun battery(level: Int, scale: Int = 100, status: Int = BatteryManager.BATTERY_STATUS_DISCHARGING, plugged: Int = 0, tenths: Int? = 285) {
        val told = Intent(Intent.ACTION_BATTERY_CHANGED)
            .putExtra(BatteryManager.EXTRA_LEVEL, level).putExtra(BatteryManager.EXTRA_SCALE, scale)
            .putExtra(BatteryManager.EXTRA_STATUS, status).putExtra(BatteryManager.EXTRA_PLUGGED, plugged)
        if (tenths != null) told.putExtra(BatteryManager.EXTRA_TEMPERATURE, tenths)
        @Suppress("DEPRECATION")
        app.sendStickyBroadcast(told)
    }

    @Test
    fun `how the battery is`() {
        val meter = AndroidBattery(app)
        assertNull("Nobody has said anything yet", meter.power())

        battery(67)
        assertEquals(Power(67, charging = false, plug = null, degrees = 28.5, full = false, saving = false), meter.power())

        // Some phones count to something other than a hundred.
        battery(3_100, scale = 4_000, status = BatteryManager.BATTERY_STATUS_CHARGING, plugged = BatteryManager.BATTERY_PLUGGED_USB, tenths = null)
        assertEquals(Power(77, charging = true, plug = Power.Plug.USB, degrees = null), meter.power())

        battery(100, status = BatteryManager.BATTERY_STATUS_FULL, plugged = BatteryManager.BATTERY_PLUGGED_AC)
        shadowOf(app.getSystemService(PowerManager::class.java)).setIsPowerSaveMode(true)
        assertEquals(Power(100, charging = false, plug = Power.Plug.SOCKET, degrees = 28.5, full = true, saving = true), meter.power())

        battery(50, scale = 0)
        assertNull(meter.power())
    }

    // Alarm clock ----------------------------------------------------------------------------

    @Test
    fun `when the phone rings next`() {
        val clock = AndroidAlarms(app)
        assertNull(clock.next())
        val at = System.currentTimeMillis() + 8 * 3_600_000L
        val ring = PendingIntent.getBroadcast(app, 0, Intent("ring"), PendingIntent.FLAG_IMMUTABLE)
        app.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(at, null), ring)
        assertEquals(Instant.ofEpochMilli(at), clock.next())
    }

    // Where the phone is ---------------------------------------------------------------------

    private val places get() = app.getSystemService(LocationManager::class.java)

    private fun fix(provider: String, agoMs: Long = 0, height: Double? = 127.0) = Location(provider).apply {
        latitude = 37.9755
        longitude = 23.7348
        accuracy = 12f
        if (height != null) altitude = height
        time = System.currentTimeMillis() - agoMs
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - agoMs * 1_000_000
    }

    /** Lets the clock of the phone run on, so that something can have happened a while ago. */
    private fun later(ms: Long) = SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + ms)

    @Test
    fun `where the phone is, from what it found out a moment ago`() = runBlocking {
        later(600_000)
        shadowOf(places).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(places).setLastKnownLocation(LocationManager.GPS_PROVIDER, fix(LocationManager.GPS_PROVIDER, agoMs = 20_000))
        val whereabouts = AndroidWhereabouts(app)
        assertNull("Not without the permission", whereabouts.spot())

        // Roughly is enough.
        allow(Manifest.permission.ACCESS_COARSE_LOCATION)
        val spot = whereabouts.spot()!!
        assertEquals(37.9755, spot.latitude, 1e-9)
        assertEquals(23.7348, spot.longitude, 1e-9)
        assertEquals(12.0, spot.within!!, 1e-9)
        assertTrue("${spot.at}", Duration.between(spot.at, Instant.now()).toMillis() in 19_000..25_000)
        // The satellites count the height from a shape that lies under the sea here. Where Android cannot
        // tell how far under, the height is passed on as they count it, and that is said.
        if (spot.sea) assertTrue("${spot.height}", spot.height!! in 60.0..126.0) else assertEquals(127.0, spot.height!!, 1e-9)
    }

    @Test
    fun `a newer Android says how high above the sea`() = runBlocking {
        later(600_000)
        allow(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(places).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(places).setLastKnownLocation(LocationManager.GPS_PROVIDER, fix(LocationManager.GPS_PROVIDER, agoMs = 5_000).apply { mslAltitudeMeters = 92.0 })
        val spot = AndroidWhereabouts(app).spot()!!
        assertEquals(92.0, spot.height!!, 1e-9)
        assertTrue(spot.sea)

        // A fix without any height has none.
        shadowOf(places).setLastKnownLocation(LocationManager.GPS_PROVIDER, fix(LocationManager.GPS_PROVIDER, agoMs = 5_000, height = null))
        assertNull(AndroidWhereabouts(app).spot()!!.height)
    }

    @Test
    fun `what the phone knew long ago is asked for anew`() = runBlocking {
        later(3_600_000)
        allow(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(places).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(places).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowOf(places).setLastKnownLocation(LocationManager.NETWORK_PROVIDER, fix(LocationManager.NETWORK_PROVIDER, agoMs = 1_800_000, height = null).apply { latitude = 40.0 })
        val asked = async(Dispatchers.Default) { AndroidWhereabouts(app).spot() }
        // The satellites answer after a moment.
        val spot = withTimeout(10_000) {
            while (!asked.isCompleted) {
                shadowOf(places).simulateLocation(fix(LocationManager.GPS_PROVIDER, height = null))
                delay(50)
            }
            asked.await()
        }!!
        assertEquals(37.9755, spot.latitude, 1e-9)
        assertTrue("${spot.at}", Duration.between(spot.at, Instant.now()).toMillis() < 5_000)
    }

    @Test
    fun `with the location of the phone switched off nobody knows where it is`() = runBlocking {
        later(3_600_000)
        allow(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(places).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(places).setLastKnownLocation(LocationManager.GPS_PROVIDER, fix(LocationManager.GPS_PROVIDER, agoMs = 1_800_000))
        // What it knew half an hour ago is better than nothing while it may look.
        shadowOf(places).setProviderEnabled(LocationManager.NETWORK_PROVIDER, false)
        val asked = async(Dispatchers.Default) { AndroidWhereabouts(app, waitMs = 300).spot() }
        val spot = withTimeout(10_000) { asked.await() }!!
        assertTrue("${spot.at}", Duration.between(spot.at, Instant.now()).toMinutes() in 29..31)

        // Switched off, Android tells nobody anything, and the tool says that it could not find out.
        shadowOf(places).setLocationEnabled(false)
        assertNull(AndroidWhereabouts(app, waitMs = 300).spot())
    }

    // Steps ----------------------------------------------------------------------------------

    @Test
    fun `the steps of today are counted from where the counter stood`() = runBlocking {
        later(3 * 86_400_000L)
        var count = 54_000f
        val zone = ZoneId.of("Europe/Athens")
        val pedometer = AndroidPedometer(app, { zone }) { Reading(floatArrayOf(count), SystemClock.elapsedRealtimeNanos()) }
        assertNull("Not without the permission", pedometer.today())
        assertNull(app.getSharedPreferences("airmesh_steps", Context.MODE_PRIVATE).getString("paces", null))

        allow(Manifest.permission.ACTIVITY_RECOGNITION)
        // The day is written down as somebody switches the tool on, in the middle of it.
        pedometer.mark()
        count += 320
        val walk = pedometer.today()!!
        assertEquals(320, walk.steps)
        assertFalse(walk.wholeDay)
        assertTrue(Duration.between(walk.since, Instant.now()).toMillis() < 5_000)
        // It is kept for the next time that the app is started.
        count += 80
        assertEquals(400, AndroidPedometer(app, { zone }) { Reading(floatArrayOf(count), SystemClock.elapsedRealtimeNanos()) }.today()!!.steps)

        // A phone whose counter says nothing has no steps to tell.
        assertNull(AndroidPedometer(app, { zone }) { null }.today())
    }

    // The phone itself -----------------------------------------------------------------------

    @Test
    fun `what the phone is`() {
        val machine = AndroidDevice(app).machine()
        assertEquals(Build.MODEL, machine.model)
        assertEquals(Build.MANUFACTURER, machine.maker)
        assertEquals(Build.VERSION.RELEASE, machine.android)
        assertTrue(machine.diskTotal >= machine.diskFree && machine.diskFree >= 0)
        assertTrue(machine.memoryTotal >= machine.memoryFree && machine.memoryFree >= 0)
        assertTrue(Duration.between(machine.since, Instant.now()).toMillis() >= 0)
    }

    @Test
    fun `what the phone is connected to`() {
        val radios = AndroidRadios(app)
        assertFalse(radios.links().flightMode)
        Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
        val flying = radios.links()
        assertTrue(flying.flightMode)
        assertFalse("Nothing goes through the air then", flying.mobileConnected)
        assertNull("Nobody tells an app whether the phone shares its internet", flying.hotspot)
    }

    @Test
    fun `the apps that the owner can open`() {
        fun app(id: String, name: String?) = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = id
                this.name = "$id.Main"
            }
            nonLocalizedLabel = name
        }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        shadowOf(app.packageManager).addResolveInfoForIntent(
            launcher, listOf(app("com.viber.voip", "Viber"), app("com.example.maps", " Χάρτες "), app("com.viber.voip", "Viber Out"), app("com.example.nameless", " ")),
        )
        val programs = AndroidPrograms(app)
        val found = programs.installed()
        assertTrue("$found", found.containsAll(listOf(Program("Viber", "com.viber.voip"), Program("Χάρτες", "com.example.maps"))))
        assertEquals("One line for each app", found.size, found.map { it.id }.toSet().size)
        assertTrue(found.none { it.name.isBlank() })
        assertNotNull(found.firstOrNull())
    }
}
