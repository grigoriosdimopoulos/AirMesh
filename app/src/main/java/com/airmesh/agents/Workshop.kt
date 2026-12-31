package com.airmesh.agents

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.airmesh.BuildConfig
import androidx.core.content.ContextCompat
import com.airmesh.language.Speech
import com.airmesh.phone.AndroidAlarms
import com.airmesh.phone.AndroidBattery
import com.airmesh.phone.AndroidCallLog
import com.airmesh.phone.AndroidDevice
import com.airmesh.phone.AndroidDiary
import com.airmesh.phone.AndroidInbox
import com.airmesh.phone.AndroidLamp
import com.airmesh.phone.AndroidNotices
import com.airmesh.phone.AndroidPedometer
import com.airmesh.phone.AndroidPeople
import com.airmesh.phone.AndroidPrograms
import com.airmesh.phone.AndroidRadios
import com.airmesh.phone.AndroidSensors
import com.airmesh.phone.AndroidSpeaker
import com.airmesh.phone.AndroidWhereabouts
import com.airmesh.phone.Gate
import com.airmesh.phone.Waker
import com.airmesh.tools.Chats
import com.airmesh.tools.Hands
import com.airmesh.tools.HttpWeb
import com.airmesh.tools.Jotter
import com.airmesh.tools.Ledger
import com.airmesh.tools.Mates
import com.airmesh.tools.Neighbours
import com.airmesh.tools.Phone
import com.airmesh.tools.Reminders
import com.airmesh.tools.Web
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where the agents of this phone get their tools: something to compute with, several ways to look things
 * up on the internet, and what the phone itself knows.
 *
 * Nothing else in the app goes online, and the tools only do when the owner of an account has said so.
 * Messages never do. What a tool reads on the phone is read for its owner alone, and only once they have
 * switched that tool on.
 */
@Singleton
class Workshop @Inject constructor(@ApplicationContext private val context: Context, private val speech: Speech) {
    private val _connected = MutableStateFlow(false)

    /** Whether the phone has a way to the internet at this moment. */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /** How the tools get to the internet. A test puts something here that never leaves the phone. */
    @Volatile var web: (allowed: () -> Boolean) -> Web = { allowed -> HttpWeb(AGENT, ::tongues, allowed) }

    /**
     * How long a way to the internet has to be there, or gone, before those the agent works for are told
     * that its tools can be borrowed, or not any more. A phone on a train finds and loses its way all the time.
     */
    @Volatile var settlesMs = 15_000L

    init {
        watch()
    }

    /**
     * What the phone lets the tools of an agent see. Each part is read only for an owner who has switched the
     * tool for it on, see [Gate]. A test puts a phone here that it made up.
     */
    @Volatile var phone: Phone = Phone(
        diary = AndroidDiary(context),
        // Not on a tablet that is no telephone, and not in a copy of the app that leaves them out.
        inbox = AndroidInbox(context).takeIf { telephone && Gate.built(context, "sms") },
        callLog = AndroidCallLog(context).takeIf { telephone },
        people = AndroidPeople(context),
        notices = AndroidNotices(context).takeIf { Gate.built(context, "notifications") },
        whereabouts = AndroidWhereabouts(context),
        battery = AndroidBattery(context),
        pedometer = AndroidPedometer(context),
        sensors = AndroidSensors(context),
        device = AndroidDevice(context),
        radios = AndroidRadios(context),
        alarms = AndroidAlarms(context),
        programs = AndroidPrograms(context),
        lamp = AndroidLamp(context),
        speaker = AndroidSpeaker(context),
        // What a tool gets ready, the screen of the task shows as a button, see [com.airmesh.ui.screens.Offers].
        buttons = true,
        // A telephone has text messages and every phone has notifications: where the app has no tool for them, it says why.
        leftOut = setOfNotNull("sms".takeIf { telephone && !Gate.built(context, "sms") }, "notifications".takeIf { !Gate.built(context, "notifications") }),
    )

    private val telephone get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    /** What time it is, and where. A test has its own day. */
    @Volatile var clock: () -> Instant = Instant::now
    @Volatile var zone: () -> ZoneId = ZoneId::systemDefault

    /** Whether Android lets the app look, for the tool of this name. A test says so itself. */
    @Volatile var granted: (String) -> Boolean = { Gate.granted(context, it) }

    /**
     * The tools for which this phone has nothing to read. They say so to whoever asks, and need no switch for
     * that: where there is no counter of steps, nobody has to allow the counting of them.
     */
    val missing: Set<String> by lazy {
        val sensors = context.getSystemService(SensorManager::class.java)
        setOfNotNull("steps".takeIf { sensors?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) == null })
    }

    /** The tools that this copy of the app was made without, which is said where they are shown. */
    val leftOut: Set<String> get() = phone.leftOut

    /** Has the phone wake the app when a reminder is due. */
    val waker = Waker(context)

    /**
     * The tools of one agent, which goes online as long as [mayGoOnline] says so and there is a way, and
     * reads on the phone what [open] says. What comes after that belongs to the account itself.
     */
    fun tools(
        mayGoOnline: () -> Boolean,
        open: (String) -> Boolean,
        neighbours: Neighbours,
        chats: Chats,
        ledger: Ledger,
        jotter: Jotter,
        reminders: Reminders,
        mates: Mates,
    ): List<Tool> {
        val phone = phone
        return Hands.all(
            web { mayGoOnline() && connected.value }, ::locale, { zone() }, { clock() },
            phone = Phone(
                open = open,
                diary = phone.diary,
                inbox = phone.inbox,
                callLog = phone.callLog,
                people = phone.people,
                notices = phone.notices,
                whereabouts = phone.whereabouts,
                battery = phone.battery,
                pedometer = phone.pedometer,
                sensors = phone.sensors,
                device = phone.device,
                radios = phone.radios,
                alarms = phone.alarms,
                programs = phone.programs,
                neighbours = neighbours,
                chats = chats,
                ledger = ledger,
                jotter = jotter,
                // A test may have reminders of its own.
                reminders = phone.reminders ?: reminders,
                lamp = phone.lamp,
                speaker = phone.speaker,
                mates = mates,
                buttons = phone.buttons,
                leftOut = phone.leftOut,
            ),
        )
    }

    /**
     * Tells at once, and then whenever a day begins or the clock of the phone is set anew: the steps of a day
     * are counted from where the counter stood when it began.
     */
    val days: Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(Unit)
        awaitClose { context.unregisterReceiver(receiver) }
    }.conflate()

    /** Writes down where the counter of steps stands, for an owner who has it counted. */
    suspend fun markSteps() {
        (phone.pedometer as? AndroidPedometer)?.mark()
    }

    private fun locale(): Locale = speech.context.resources.configuration.locales[0]

    /** The languages of the owner as a browser would say them, so that what comes back can be read. */
    private fun tongues(): String {
        // Nobody writes pages in the Greek of Homer.
        val language = locale().language.let { if (it == "grc") "el" else it }
        return if (language == "en") "en" else "$language,en;q=0.7"
    }

    private fun watch() {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        try {
            checkNotNull(manager).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                // Whether the internet is really behind it shows when something is asked for. A network that
                // keeps its checks to itself is still a way out.
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    _connected.value = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }

                override fun onLost(network: Network) {
                    _connected.value = false
                }
            })
        } catch (e: RuntimeException) {
            // Then every try shows whether there is a way.
            Log.w(TAG, "Nobody tells this app about the network", e)
            _connected.value = true
        }
    }

    private companion object {
        const val TAG = "AirMeshWorkshop"

        /** What the app calls itself to those it asks. Nothing about the phone or its owner is in it. */
        val AGENT = "AirMesh/${BuildConfig.VERSION_NAME} (Android)"
    }
}
