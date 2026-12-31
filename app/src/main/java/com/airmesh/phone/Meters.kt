package com.airmesh.phone

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.usage.StorageStatsManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.LocationManager
import android.location.altitude.AltitudeConverter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Environment
import android.os.Looper
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.os.storage.StorageManager
import android.provider.Settings
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.airmesh.tools.Alarms
import com.airmesh.tools.Battery
import com.airmesh.tools.Device
import com.airmesh.tools.Feel
import com.airmesh.tools.Links
import com.airmesh.tools.Machine
import com.airmesh.tools.Pedometer
import com.airmesh.tools.Power
import com.airmesh.tools.Program
import com.airmesh.tools.Programs
import com.airmesh.tools.Radios
import com.airmesh.tools.Sensors
import com.airmesh.tools.Spot
import com.airmesh.tools.Walk
import com.airmesh.tools.Whereabouts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.abs
import android.location.Location as Fix

private const val TAG = "AirMeshPhone"

/** Where the phone is, as Android itself knows it: no map service is asked, and nothing leaves the phone. */
@SuppressLint("MissingPermission")
class AndroidWhereabouts(
    private val context: Context,
    /** How long the phone is given to find out where it is, when what it knows is old. */
    private val waitMs: Long = WAIT_MS,
) : Whereabouts {
    override suspend fun spot(): Spot? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val fine = Gate.has(context, Manifest.permission.ACCESS_FINE_LOCATION)
        if (!fine && !Gate.has(context, Manifest.permission.ACCESS_COARSE_LOCATION)) return null
        val providers = providers(manager, fine)
        val last = providers.mapNotNull { known(manager, it) }.minByOrNull(::age)
        if (last != null && age(last) < FRESH_MS) return told(last)
        // Nothing from the last minute: the phone looks again, and is given some seconds for it.
        val now = if (LocationManagerCompat.isLocationEnabled(manager)) withTimeoutOrNull(waitMs) { current(manager, providers) } else null
        return (now ?: last)?.let { told(it) }
    }

    /** The ways in which this phone finds out where it is, the best first. */
    private fun providers(manager: LocationManager, fine: Boolean): List<String> {
        val there = try {
            manager.getProviders(true)
        } catch (e: RuntimeException) {
            emptyList<String>()
        }
        val wanted = listOfNotNull(
            // What Android makes of all the others together, where it does.
            LocationManager.FUSED_PROVIDER.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S },
            // Before Android 12 the satellites are only for whoever may know exactly.
            LocationManager.GPS_PROVIDER.takeIf { fine || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S },
            LocationManager.NETWORK_PROVIDER,
        )
        return wanted.filter { it in there }
    }

    private fun known(manager: LocationManager, provider: String): Fix? = try {
        manager.getLastKnownLocation(provider)
    } catch (e: RuntimeException) {
        // Taken away at this very moment, or a provider that is not for this app.
        null
    }

    /** Whichever of them answers first. */
    private suspend fun current(manager: LocationManager, providers: List<String>): Fix? =
        channelFlow { providers.forEach { provider -> launch { ask(manager, provider)?.let { send(it) } } } }.firstOrNull()

    private suspend fun ask(manager: LocationManager, provider: String): Fix? = suspendCancellableCoroutine { waiting ->
        val signal = CancellationSignal()
        waiting.invokeOnCancellation { signal.cancel() }
        try {
            LocationManagerCompat.getCurrentLocation(manager, provider, signal, Runnable::run) { fix -> if (waiting.isActive) waiting.resume(fix) }
        } catch (e: RuntimeException) {
            if (waiting.isActive) waiting.resume(null)
        }
    }

    private suspend fun told(fix: Fix): Spot {
        val (height, sea) = height(fix)
        return Spot(
            fix.latitude, fix.longitude, Instant.now().minusMillis(age(fix)),
            within = if (fix.hasAccuracy()) fix.accuracy.toDouble() else null,
            height = height, sea = sea,
        )
    }

    /**
     * How high, and whether that is counted from the sea. The satellites count from a smooth shape that they take
     * the earth for, which in Greece lies some thirty metres under the sea. Android 14 knows the difference.
     */
    private suspend fun height(fix: Fix): Pair<Double?, Boolean> {
        if (!fix.hasAltitude()) return null to true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (!fix.hasMslAltitude()) withContext(Dispatchers.IO) {
                try {
                    AltitudeConverter().addMslAltitudeToLocation(context, fix)
                } catch (e: Exception) {
                    Log.w(TAG, "No height above the sea: ${e.javaClass.simpleName}")
                }
            }
            if (fix.hasMslAltitude()) return fix.mslAltitudeMeters to true
        }
        return fix.altitude to false
    }

    private fun age(fix: Fix): Long = ((SystemClock.elapsedRealtimeNanos() - fix.elapsedRealtimeNanos) / 1_000_000).coerceAtLeast(0)

    private companion object {
        const val FRESH_MS = 60_000L
        const val WAIT_MS = 12_000L
    }
}

/** How the battery is, which Android tells every app. */
class AndroidBattery(private val context: Context) : Battery {
    override fun power(): Power? {
        val told = try {
            ContextCompat.registerReceiver(context, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (e: RuntimeException) {
            null
        } ?: return null
        val level = told.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = told.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        val status = told.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val plug = when (told.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> Power.Plug.SOCKET
            BatteryManager.BATTERY_PLUGGED_USB -> Power.Plug.USB
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> Power.Plug.WIRELESS
            else -> null
        }
        // In tenths of a degree, and nothing at all on a phone that does not measure it.
        val tenths = told.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        return Power(
            percent = (level * 100.0 / scale).toInt().coerceIn(0, 100),
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING,
            plug = plug,
            degrees = tenths.takeIf { it != Int.MIN_VALUE && it != 0 }?.let { it / 10.0 },
            full = status == BatteryManager.BATTERY_STATUS_FULL,
            saving = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true,
        )
    }
}

/** What a sensor said, kept apart from the event, which Android uses again for the next one. */
class Reading(val values: FloatArray, val nanos: Long)

/**
 * One look at some sensors: what each of them said last. Waits until all of them have said something and
 * [settleMs] more, in which a compass finds its bearings, and no longer than [waitMs] for one that says nothing.
 */
private suspend fun SensorManager.glance(sensors: List<Sensor>, waitMs: Long, settleMs: Long): Map<Int, Reading> {
    if (sensors.isEmpty()) return emptyMap()
    val said = ConcurrentHashMap<Int, Reading>()
    val all = CompletableDeferred<Unit>()
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            said[event.sensor.type] = Reading(event.values.clone(), event.timestamp)
            if (said.size == sensors.size) all.complete(Unit)
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }
    try {
        sensors.forEach { registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        withTimeoutOrNull(waitMs) {
            all.await()
            delay(settleMs)
        }
    } finally {
        unregisterListener(listener)
    }
    return said
}

/** What the phone feels of the room around it. Nothing is measured unless somebody asks. */
class AndroidSensors(private val context: Context) : Sensors {
    override suspend fun feel(): Feel {
        val manager = context.getSystemService(SensorManager::class.java) ?: return Feel()
        fun one(type: Int): Sensor? = manager.getDefaultSensor(type)
        // What Android makes of the magnet, the gravity and the turning of the phone together. A phone without it has the first two.
        val turned = one(Sensor.TYPE_ROTATION_VECTOR)
        val compass = if (turned != null) listOf(turned) else listOfNotNull(one(Sensor.TYPE_ACCELEROMETER), one(Sensor.TYPE_MAGNETIC_FIELD)).takeIf { it.size == 2 }.orEmpty()
        val near = one(Sensor.TYPE_PROXIMITY)
        val others = listOfNotNull(one(Sensor.TYPE_LIGHT), one(Sensor.TYPE_PRESSURE), one(Sensor.TYPE_AMBIENT_TEMPERATURE), one(Sensor.TYPE_RELATIVE_HUMIDITY), near)
        val said = manager.glance(compass + others, WAIT_MS, if (compass.isEmpty()) 0 else SETTLE_MS)
        fun value(type: Int): Double? = said[type]?.values?.firstOrNull()?.toDouble()?.takeIf { it.isFinite() }
        return Feel(
            heading = heading(said),
            lux = value(Sensor.TYPE_LIGHT),
            hectopascal = value(Sensor.TYPE_PRESSURE)?.takeIf { it > 0 },
            degrees = value(Sensor.TYPE_AMBIENT_TEMPERATURE),
            humidity = value(Sensor.TYPE_RELATIVE_HUMIDITY),
            // Most of them only tell near from far, and say for far the farthest that they can see.
            covered = value(Sensor.TYPE_PROXIMITY)?.let { it < minOf(near?.maximumRange?.toDouble() ?: NEAR_CM, NEAR_CM) },
        )
    }

    private companion object {
        const val WAIT_MS = 1_500L
        const val SETTLE_MS = 350L
        const val NEAR_CM = 5.0

        /** Where the top of the phone points when it lies flat, in degrees from north over east. */
        fun heading(said: Map<Int, Reading>): Double? {
            val matrix = FloatArray(9)
            val turned = said[Sensor.TYPE_ROTATION_VECTOR]
            if (turned != null) {
                try {
                    // Some phones say five numbers, and their own Android only takes four.
                    SensorManager.getRotationMatrixFromVector(matrix, if (turned.values.size > 4) turned.values.copyOf(4) else turned.values)
                } catch (e: IllegalArgumentException) {
                    return null
                }
            } else {
                val gravity = said[Sensor.TYPE_ACCELEROMETER]?.values ?: return null
                val magnet = said[Sensor.TYPE_MAGNETIC_FIELD]?.values ?: return null
                // Not while it falls, and not where the magnet points straight down.
                if (!SensorManager.getRotationMatrix(matrix, null, gravity, magnet)) return null
            }
            val angles = SensorManager.getOrientation(matrix, FloatArray(3))
            val degrees = Math.toDegrees(angles[0].toDouble())
            return if (degrees.isFinite()) (degrees % 360 + 360) % 360 else null
        }
    }
}

/**
 * The steps of today. A phone only counts them from the moment it was switched on, so the count of that
 * moment is written down when a day begins, for whoever has opened this, and taken away again when they ask.
 */
class AndroidPedometer(
    private val context: Context,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    /** What the counter says, and when the last step was taken, counted like [SystemClock.elapsedRealtimeNanos]. */
    private val counter: suspend () -> Reading? = { count(context) },
) : Pedometer {
    private val kept get() = context.getSharedPreferences("airmesh_steps", Context.MODE_PRIVATE)

    override suspend fun today(): Walk? = withContext(Dispatchers.IO) {
        if (!Gate.granted(context, "steps")) return@withContext null
        val reading = counter() ?: return@withContext null
        val now = System.currentTimeMillis()
        val up = SystemClock.elapsedRealtime()
        val count = reading.values.firstOrNull()?.toLong() ?: return@withContext null
        synchronized(this@AndroidPedometer) {
            val before = kept.getString(KEY, null)?.let(Paces::read)
            // A counter that does not say when the last step was is taken to have counted one just now.
            val ago = if (reading.nanos > 0) (up - reading.nanos / 1_000_000).coerceAtLeast(0) else 0
            val paces = Paces.next(before, count, now, bootedAt = now - up, lastStepAt = now - ago, zone = zone())
            kept.edit().putString(KEY, paces.write()).apply()
            Walk(paces.today(count), Instant.ofEpochMilli(paces.since), paces.whole)
        }
    }

    /** Writes down where the counter stands. Asked for when a day begins, so that the whole of it gets counted. */
    suspend fun mark() {
        today()
    }

    private companion object {
        const val KEY = "paces"
        const val WAIT_MS = 2_000L

        suspend fun count(context: Context): Reading? {
            val manager = context.getSystemService(SensorManager::class.java) ?: return null
            val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null
            // It says where it stands as soon as somebody listens, steps or no steps.
            return manager.glance(listOf(sensor), WAIT_MS, 0)[Sensor.TYPE_STEP_COUNTER]
        }
    }
}

/**
 * From which count the steps of a day are counted. All of it in the time of the wall clock, in milliseconds.
 *
 * @param base what the counter of the phone said when counting began for [day]. Less than nothing when the
 *   phone was switched off and on again since then, and its counter began once more.
 * @param whole whether everything is in it that was walked on that day with the phone switched on.
 */
data class Paces(val day: Long, val base: Long, val since: Long, val whole: Boolean, val bootedAt: Long, val soFar: Long) {
    fun today(count: Long): Long = (count - base).coerceAtLeast(0)

    fun write(): String = listOf(day, base, since, if (whole) 1 else 0, bootedAt, soFar).joinToString(" ")

    companion object {
        /** A clock that was set anew makes the phone look switched on at another time. Not by this much. */
        private const val SAME_BOOT_MS = 5 * 60_000L

        /** So long after midnight a day still counts as begun on time. */
        private const val ON_TIME_MS = 10 * 60_000L

        fun read(written: String): Paces? {
            val parts = written.split(' ').map { it.toLongOrNull() ?: return null }
            if (parts.size != 6) return null
            return Paces(parts[0], parts[1], parts[2], parts[3] == 1L, parts[4], parts[5])
        }

        /**
         * What is known after the counter said [count] at [now].
         *
         * @param lastStepAt when the last step was taken, as the counter tells it.
         */
        fun next(before: Paces?, count: Long, now: Long, bootedAt: Long, lastStepAt: Long, zone: ZoneId): Paces {
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val midnight = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val rebooted = before != null && (abs(bootedAt - before.bootedAt) > SAME_BOOT_MS || count < before.base)
            return when {
                before != null && before.day == today.toEpochDay() && !rebooted -> before.copy(soFar = before.today(count))
                // The same day, and the phone was off in between: what it had counted stays, and its counter began at nothing.
                before != null && before.day == today.toEpochDay() -> before.copy(base = -before.soFar, bootedAt = bootedAt, soFar = before.soFar + count)
                // Switched on today: all that it has counted is of today, and before that it could not count.
                bootedAt >= midnight -> Paces(today.toEpochDay(), 0, bootedAt, whole = true, bootedAt = bootedAt, soFar = count)
                // The day begins here, if nobody has walked since midnight or midnight was a moment ago.
                lastStepAt < midnight || now - midnight <= ON_TIME_MS -> Paces(today.toEpochDay(), count, midnight, whole = true, bootedAt = bootedAt, soFar = 0)
                else -> Paces(today.toEpochDay(), count, now, whole = false, bootedAt = bootedAt, soFar = 0)
            }
        }
    }
}

/** The phone as a machine. */
class AndroidDevice(private val context: Context) : Device {
    override fun machine(): Machine {
        val (free, total) = disk()
        val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }
        return Machine(
            maker = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            android = Build.VERSION.RELEASE.orEmpty(),
            diskFree = free,
            diskTotal = total,
            memoryFree = memory.availMem,
            memoryTotal = memory.totalMem,
            since = Instant.now().minusMillis(SystemClock.elapsedRealtime()),
        )
    }

    /** Free and all, as the settings of the phone count it: with the part that Android keeps for itself. */
    private fun disk(): Pair<Long, Long> {
        try {
            val stats = context.getSystemService(StorageStatsManager::class.java)
            if (stats != null) return stats.getFreeBytes(StorageManager.UUID_DEFAULT) to stats.getTotalBytes(StorageManager.UUID_DEFAULT)
        } catch (e: Exception) {
            Log.w(TAG, "The phone does not say how big it is: ${e.javaClass.simpleName}")
        }
        return try {
            StatFs(Environment.getDataDirectory().path).let { it.availableBytes to it.totalBytes }
        } catch (e: RuntimeException) {
            0L to 0L
        }
    }
}

/** What the phone is connected to. */
@SuppressLint("MissingPermission")
class AndroidRadios(private val context: Context) : Radios {
    override fun links(): Links {
        val flight = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val active = quietly { manager?.getNetworkCapabilities(manager.activeNetwork) }?.takeIf { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
        @Suppress("DEPRECATION")
        val all = quietly { manager?.allNetworks?.mapNotNull { manager.getNetworkCapabilities(it) } }.orEmpty()
        val wifi = quietly { context.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled } == true
        return Links(
            wifiOn = wifi,
            wifiConnected = all.any { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) },
            mobileConnected = !flight && (all.any { it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } || mobile()),
            bluetoothOn = quietly { context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled } == true,
            flightMode = flight,
            through = when {
                active == null -> ""
                active.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                active.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
                active.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "cable"
                else -> "other"
            },
            metered = active != null && quietly { manager?.isActiveNetworkMetered } == true,
        )
    }

    /**
     * Whether the SIM card would take the phone to the internet. While there is Wi-Fi, Android keeps that way
     * closed, so the phone is asked whether it could: a card that is ready, data switched on, and a signal.
     */
    private fun mobile(): Boolean {
        val phone = context.getSystemService(TelephonyManager::class.java) ?: return false
        if (quietly { phone.simState } != TelephonyManager.SIM_STATE_READY) return false
        if (quietly { phone.isDataEnabled } != true) return false
        // A phone that keeps its signal to itself is taken at its word.
        val bars = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) quietly { phone.signalStrength?.level } else null
        return bars == null || bars > 0
    }

    /** Each of these is refused by some phone or other, and none of them is worth more than a guess then. */
    private inline fun <T> quietly(ask: () -> T?): T? = try {
        ask()
    } catch (e: RuntimeException) {
        null
    }
}

/** When the phone rings next, as its clock tells every app. */
class AndroidAlarms(private val context: Context) : Alarms {
    override fun next(): Instant? = try {
        context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime?.let(Instant::ofEpochMilli)
    } catch (e: RuntimeException) {
        null
    }
}

/** The apps that the owner can open: those with a picture among the apps of the phone. */
class AndroidPrograms(private val context: Context) : Programs {
    @Volatile private var known: List<Program> = emptyList()
    @Volatile private var knownAt = 0L

    /** Kept for a minute: every task asks whether it names one of them, and reading a hundred names takes its time. */
    override fun installed(): List<Program> {
        val now = SystemClock.elapsedRealtime()
        if (knownAt == 0L || now - knownAt > FRESH_MS) {
            known = read()
            knownAt = now
        }
        return known
    }

    private fun read(): List<Program> {
        val packages = context.packageManager
        val shown = try {
            packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        } catch (e: RuntimeException) {
            emptyList()
        }
        return shown.mapNotNull { found ->
            val id = found.activityInfo?.packageName ?: return@mapNotNull null
            val name = try {
                found.loadLabel(packages).toString().trim()
            } catch (e: RuntimeException) {
                ""
            }
            if (name.isEmpty()) null else Program(name, id)
        }.distinctBy { it.id }
    }

    private companion object {
        const val FRESH_MS = 60_000L
    }
}

/** Whether this is the thread that draws the screen, which must never be kept waiting. */
internal fun onMainThread(): Boolean = Looper.myLooper() == Looper.getMainLooper()
