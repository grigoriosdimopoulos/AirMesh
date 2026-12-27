package com.airmesh.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.airmesh.mesh.Beacon
import com.airmesh.mesh.MeshLink
import com.airmesh.mesh.MeshPeer
import com.airmesh.mesh.NodeId
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** A phone whose advertisement was received within the last moments. */
data class Sighting(
    val node: NodeId,
    val name: String?,
    val rssi: Int,
    /** Has a version of the app that this one cannot talk to. */
    val outdated: Boolean = false,
) {
    internal companion object {
        fun of(result: ScanResult): Sighting? {
            val record = result.scanRecord ?: return null
            val beacon = Beacon.parse(record.bytes) ?: return null
            val outdated = record.serviceUuids.orEmpty().any { it.uuid == GattProfile.OLD_SERVICE }
            return Sighting(beacon.node, beacon.name, result.rssi, outdated)
        }
    }
}

data class RadioStatus(val visible: Boolean = false, val searching: Boolean = false)

/**
 * Bluetooth LE side of the mesh: shows this phone to others, finds them and keeps a
 * connection to each of them. What is said over the connections is up to [LinkEvents].
 */
@Singleton
class MeshRadio @Inject constructor(
    @ApplicationContext private val context: Context,
    private val environment: RadioEnvironment,
) {
    private val thread = HandlerThread("airmesh-ble").apply { start() }
    private val handler = Handler(thread.looper)
    private val dispatcher = handler.asCoroutineDispatcher("airmesh-ble")
    private val wakeLock = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AirMesh:sync")
        .apply { setReferenceCounted(false) }

    /** A service that ends still closes its connections while the next one already starts. */
    private val oneAtATime = Mutex()

    private val _status = MutableStateFlow(RadioStatus())
    val status: StateFlow<RadioStatus> = _status.asStateFlow()

    private val _sightings = MutableStateFlow<List<Sighting>>(emptyList())
    val sightings: StateFlow<List<Sighting>> = _sightings.asStateFlow()

    private val _doubled = MutableStateFlow(false)

    /** Another phone nearby is logged in with the same account. */
    val doubled: StateFlow<Boolean> = _doubled.asStateFlow()

    /** While the app is on screen, phones are looked for with full power. */
    val appVisible = MutableStateFlow(false)

    /**
     * Runs until cancelled. Waits whenever Bluetooth is off or not permitted and continues by
     * itself afterwards. [peers] tells which phones already have a connection.
     */
    suspend fun run(
        node: NodeId, name: String, events: LinkEvents, peers: StateFlow<List<MeshPeer>>,
    ) = oneAtATime.withLock {
        withContext(dispatcher) {
            combine(environment.obstacle, environment.interruptions) { obstacle, _ -> obstacle }.collectLatest { obstacle ->
                // Should the news that nothing is in the way any more get lost, nobody may notice for days.
                if (obstacle != null) while (true) {
                    delay(RECHECK_MS)
                    environment.refresh()
                }
                var pause = SETTLE_MS
                while (true) {
                    delay(pause)
                    try {
                        Session(node, events, peers).run(name)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: RuntimeException) {
                        // Bluetooth or a permission went away in the middle of a call.
                        Log.w(TAG, "The radio stopped", e)
                        environment.refresh()
                    }
                    pause = (pause * 2).coerceAtMost(LONGEST_PAUSE_MS)
                }
            }
        }
    }

    /** Who is nearby, for somebody who has no account yet. Nobody when the radio cannot run. */
    suspend fun listen(forMs: Long): Collection<Sighting> = oneAtATime.withLock {
        withContext(dispatcher) {
            val found = HashMap<NodeId, Sighting>()
            val adapter = environment.adapter
            if (adapter != null && environment.obstacle.value == null) try {
                val scanner = Scanner(adapter, handler) { result ->
                    Sighting.of(result)?.let { found[it.node] = it.copy(name = it.name ?: found[it.node]?.name) }
                }
                withTimeoutOrNull(forMs) {
                    scanner.run(MutableStateFlow(ScanSettings.SCAN_MODE_LOW_LATENCY), MutableStateFlow(false)) {}
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                Log.w(TAG, "Could not listen", e)
            }
            found.values.toList()
        }
    }

    /** From Bluetooth coming on to it going off again. */
    private inner class Session(
        private val me: NodeId,
        private val events: LinkEvents,
        private val peers: StateFlow<List<MeshPeer>>,
    ) : LinkEvents {
        private val scope = CoroutineScope(SupervisorJob() + dispatcher)
        private val manager = context.getSystemService(BluetoothManager::class.java)
        private val adapter = manager.adapter
        private val seen = HashMap<NodeId, Seen>()
        private val dialled = HashMap<NodeId, ClientLink>()
        private val host = GattHost(context, manager, handler, scope, this) { address ->
            dialled.values.any { it.address == address }
        }
        private val scanMode = MutableStateFlow(ScanSettings.SCAN_MODE_LOW_LATENCY)
        private val scanPaused = MutableStateFlow(false)
        private val newcomer = Channel<Unit>(Channel.CONFLATED)
        private var wakeUntil = 0L
        private var keepScanModeUntil = 0L
        private var doubledAt = 0L

        /** Returns when Android refused to offer our service, so that the caller can try again. */
        suspend fun run(name: String) = try {
            if (host.open()) {
                Log.i(TAG, "Radio is on, node $me")
                chooseScanMode()
                coroutineScope {
                    launch { Advertiser(adapter).run(me, name) { on -> _status.update { it.copy(visible = on) } } }
                    launch {
                        Scanner(adapter, handler, ::onSeen)
                            .run(scanMode, scanPaused) { on -> _status.update { it.copy(searching = on) } }
                    }
                    launch { watchBluetooth() }
                    launch { appVisible.collectLatest { chooseScanMode() } }
                    launch { noticeLeaving() }
                    launch { dialLoop() }
                    launch { publishLoop() }
                }
            } else {
                Log.w(TAG, "Android did not accept the service")
            }
        } finally {
            Log.i(TAG, "Radio is off, ${environment.obstacle.value ?: "nothing is in the way"}")
            withContext(NonCancellable) {
                coroutineScope {
                    dialled.values.toList().forEach { launch { it.shutDown() } }
                    launch { host.close() }
                }
                scope.cancel()
                _sightings.value = emptyList()
                _doubled.value = false
                _status.value = RadioStatus()
            }
        }

        // Finding phones ---------------------------------------------------------------------

        private fun onSeen(result: ScanResult) {
            val sighting = Sighting.of(result) ?: return
            val now = SystemClock.elapsedRealtime()
            if (sighting.node == me) {
                // A phone does not hear itself.
                if (!_doubled.value) Log.w(TAG, "Somebody else is logged in as ${sighting.name}, too")
                doubledAt = now
                _doubled.value = true
                return
            }
            val known = seen[sighting.node]
            if (known == null) {
                seen[sighting.node] = Seen(
                    node = sighting.node,
                    device = result.device,
                    name = sighting.name,
                    outdated = sighting.outdated,
                    rssi = sighting.rssi.toFloat(),
                    at = now,
                    presentAt = now,
                    dialAt = now + turn(sighting.node),
                )
                Log.d(TAG, "Found ${sighting.name} (${sighting.node}) at ${sighting.rssi} dBm")
                newcomer.trySend(Unit)
                publish()
            } else {
                known.device = result.device
                known.name = sighting.name ?: known.name
                known.rssi += (sighting.rssi - known.rssi) * RSSI_SMOOTHING
                known.at = now
                if (now - known.leftAt > LEAVING_MS) {
                    // Somebody is back, and both phones notice it now. That is like the first time.
                    if (known.presentAt == 0L) known.dialAt = maxOf(known.dialAt, now + turn(known.node))
                    known.presentAt = now
                }
            }
        }

        /** What was seen up to the end of a connection says nothing about the time after it. */
        private suspend fun noticeLeaving() {
            var before = emptySet<NodeId>()
            peers.collect {
                val now = linked()
                (before - now).mapNotNull { seen[it] }.forEach {
                    it.leftAt = SystemClock.elapsedRealtime()
                    it.presentAt = 0
                }
                before = now
            }
        }

        private suspend fun publishLoop() {
            while (true) {
                delay(PUBLISH_MS)
                val now = SystemClock.elapsedRealtime()
                seen.values.removeIf { now - it.at > FORGET_MS && it.node !in dialled }
                if (now - doubledAt > FORGET_MS) _doubled.value = false
                publish()
            }
        }

        private fun publish() {
            _sightings.value = seen.values.map { Sighting(it.node, it.name, it.rssi.roundToInt(), it.outdated) }
                .sortedBy { it.node }
        }

        /** The modes are ordered by effort. A change restarts the scan, so less effort can wait a little. */
        private fun chooseScanMode() {
            val mode = when {
                !appVisible.value -> ScanSettings.SCAN_MODE_LOW_POWER
                linked().isEmpty() -> ScanSettings.SCAN_MODE_LOW_LATENCY
                else -> ScanSettings.SCAN_MODE_BALANCED
            }
            val now = SystemClock.elapsedRealtime()
            if (mode == scanMode.value || (mode < scanMode.value && now < keepScanModeUntil)) return
            scanMode.value = mode
            keepScanModeUntil = now + KEEP_SCAN_MODE_MS
        }

        // Connecting -------------------------------------------------------------------------

        private fun linked(): Set<NodeId> = peers.value.filter { it.linked }.mapTo(HashSet()) { it.node }

        /** One attempt at a time. Android's Bluetooth stack does not cope well with more. */
        private suspend fun dialLoop() {
            while (true) {
                withTimeoutOrNull(DIAL_POLL_MS) { newcomer.receive() }
                chooseScanMode()
                nextToDial()?.let { dial(it) }
            }
        }

        /**
         * Two phones that see each other would both start to connect. The one with the larger id
         * goes first and the other one only steps in when nothing happened for a while.
         */
        private fun turn(node: NodeId): Long = if (me > node) 0 else PASSIVE_WAIT_MS

        private fun nextToDial(): Seen? {
            val now = SystemClock.elapsedRealtime()
            val connected = linked()
            seen.values.filter { it.node in connected }.forEach {
                it.dialAt = now + RETURN_WAIT_MS + turn(it.node)
                it.failures = 0
            }
            if (dialled.size + host.linkCount >= MAX_LINKS || host.expectsCaller) return null
            return seen.values
                .filter { it.node !in connected && it.node !in dialled && !it.outdated && now >= it.dialAt && it.isPresent(now) }
                .maxByOrNull { it.rssi }
        }

        private suspend fun dial(target: Seen) {
            val link = ClientLink(context, target.device, handler, scope, object : LinkEvents by this {
                override fun onDown(link: MeshLink) {
                    dialled.remove(target.node)
                    this@Session.onDown(link)
                }
            })
            dialled[target.node] = link
            Log.d(TAG, "Connecting to ${target.name} (${target.node})")
            if (open(link, quietly = target.failures > 0)) {
                target.failures = 0
                // Leaves time for the greeting, which tells who is on the other side.
                target.dialAt = SystemClock.elapsedRealtime() + RETURN_WAIT_MS + turn(target.node)
            } else {
                dialled.remove(target.node)
                target.failures++
                val pause = (FIRST_RETRY_MS shl (target.failures - 1).coerceAtMost(5)).coerceAtMost(LONGEST_RETRY_MS)
                target.dialAt = SystemClock.elapsedRealtime() + pause
                Log.d(TAG, "No connection to ${target.name}, next try in $pause ms")
            }
        }

        /** Some phones cannot search and connect at the same time, so further attempts pause the search. */
        private suspend fun open(link: ClientLink, quietly: Boolean): Boolean = try {
            if (quietly) {
                scanPaused.value = true
                delay(SCAN_STOP_MS)
            }
            link.open()
        } finally {
            scanPaused.value = false
        }

        // Connections ------------------------------------------------------------------------

        override fun onUp(link: MeshLink) {
            stayAwake()
            events.onUp(link)
        }

        override fun onBytes(link: MeshLink, bytes: ByteArray) {
            stayAwake()
            events.onBytes(link, bytes)
        }

        override fun onDown(link: MeshLink) {
            events.onDown(link)
            checkBluetooth()
            chooseScanMode()
        }

        /**
         * The news that Bluetooth goes off can take seconds to get here. Until then others would still
         * see this phone and try to reach it.
         */
        private suspend fun watchBluetooth() {
            while (true) {
                delay(STATE_POLL_MS)
                checkBluetooth()
            }
        }

        private fun checkBluetooth() {
            if (adapter.state != BluetoothAdapter.STATE_ON) environment.refresh()
        }

        /** With the screen off the processor would go back to sleep before a message is stored. */
        private fun stayAwake() {
            val now = SystemClock.elapsedRealtime()
            if (now < wakeUntil - AWAKE_MS / 2) return
            wakeUntil = now + AWAKE_MS
            wakeLock.acquire(AWAKE_MS)
        }
    }

    private class Seen(
        val node: NodeId,
        /** Changes whenever the other phone picks a new Bluetooth address. */
        var device: BluetoothDevice,
        var name: String?,
        val outdated: Boolean,
        var rssi: Float,
        var at: Long,
        /**
         * The last time that shows that it is still here, or 0 since it has left. Somebody who has just
         * left was seen a moment ago, too, but trying to reach them would only keep others waiting.
         */
        var presentAt: Long,
        var dialAt: Long,
        var leftAt: Long = 0,
        var failures: Int = 0,
    ) {
        fun isPresent(now: Long) = presentAt != 0L && now - presentAt < FRESH_MS
    }

    private companion object {
        const val TAG = "AirMeshRadio"

        /** Bluetooth needs a moment after it reports to be on. */
        const val SETTLE_MS = 700L
        const val LONGEST_PAUSE_MS = 10_000L
        const val RECHECK_MS = 10_000L

        /** Most phones support seven connections, and headphones or a watch need theirs. */
        const val MAX_LINKS = 6
        const val PASSIVE_WAIT_MS = 6_000L
        const val RETURN_WAIT_MS = 3_000L
        const val DIAL_POLL_MS = 1_000L
        const val SCAN_STOP_MS = 150L
        const val FRESH_MS = 12_000L

        /** A phone that switches off is still heard for a moment after its connections have ended. */
        const val LEAVING_MS = 3_000L
        const val STATE_POLL_MS = 250L
        const val FIRST_RETRY_MS = 1_500L
        const val LONGEST_RETRY_MS = 30_000L
        const val FORGET_MS = 45_000L
        const val PUBLISH_MS = 1_000L
        const val KEEP_SCAN_MODE_MS = 15_000L
        const val RSSI_SMOOTHING = 0.3f
        const val AWAKE_MS = 8_000L
    }
}
