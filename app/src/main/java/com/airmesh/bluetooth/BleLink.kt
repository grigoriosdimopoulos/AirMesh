package com.airmesh.bluetooth

import com.airmesh.mesh.MeshLink
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What the radio reports about its connections. Always called on the Bluetooth thread. */
interface LinkEvents {
    fun onUp(link: MeshLink)
    fun onBytes(link: MeshLink, bytes: ByteArray)
    fun onDown(link: MeshLink)
}

/**
 * Common part of both ends of a GATT connection: a queue that is written out in chunks, one
 * at a time, each waiting for Android to report the previous one as sent. Without that wait
 * Android silently drops data.
 *
 * Runs on the Bluetooth thread, which [scope] is bound to. Only [send] and [close] may be
 * called from elsewhere.
 */
internal abstract class BleLink(
    protected val scope: CoroutineScope,
    override val outgoing: Boolean,
) : MeshLink {
    private class Item(val bytes: ByteArray, val onDone: (Boolean) -> Unit)

    private val queue = Channel<Item>(Channel.UNLIMITED)
    private var step: Step? = null

    var isClosed = false
        private set

    protected var mtu = DEFAULT_MTU

    /** Asks Android to send [chunk]. False when it is still busy with something else. */
    protected abstract fun startWrite(chunk: ByteArray): Boolean

    /** Ends the Bluetooth connection. */
    protected abstract suspend fun disconnect()

    protected abstract fun onClosed()

    override fun send(bytes: ByteArray, onDone: (Boolean) -> Unit) {
        if (queue.trySend(Item(bytes, onDone)).isFailure) onDone(false)
    }

    override fun close() {
        scope.launch { shutDown() }
    }

    /** Writes nothing, which the other phone only accepts while its app knows about this connection. */
    protected fun probe() = send(ByteArray(0))

    protected fun startWriting() {
        scope.launch {
            for (item in queue) {
                val written = !isClosed && write(item.bytes)
                item.onDone(written)
                if (!written) shutDown()
            }
        }
    }

    suspend fun shutDown() {
        if (isClosed) return
        isClosed = true
        step?.result?.complete(FAILED)
        queue.close()
        onClosed()
        // Without a running writer nobody else would answer what is still queued.
        while (true) (queue.tryReceive().getOrNull() ?: break).onDone(false)
        disconnect()
    }

    private suspend fun write(bytes: ByteArray): Boolean {
        val size = (mtu - ATT_HEADER).coerceIn(MIN_CHUNK, MAX_CHUNK)
        var from = 0
        do {
            val chunk = bytes.copyOfRange(from, minOf(from + size, bytes.size))
            if (perform(StepKind.WRITE, WRITE_TIMEOUT_MS) { startWrite(chunk) } != SUCCESS) return false
            from += chunk.size
        } while (from < bytes.size)
        return true
    }

    /**
     * Runs one GATT operation and waits for its callback. Android handles a single operation
     * per connection at a time and refuses further ones, so a refusal is retried for a moment.
     */
    protected suspend fun perform(kind: StepKind, timeoutMs: Long, start: () -> Boolean): Int {
        repeat(BUSY_RETRIES) {
            if (isClosed) return FAILED
            val current = Step(kind)
            step = current
            if (start()) {
                return (withTimeoutOrNull(timeoutMs) { current.result.await() } ?: FAILED).also { step = null }
            }
            step = null
            delay(BUSY_DELAY_MS)
        }
        return FAILED
    }

    protected fun completeStep(kind: StepKind, status: Int) {
        step?.takeIf { it.kind == kind }?.result?.complete(status)
    }

    protected enum class StepKind { MTU, DISCOVER, SUBSCRIBE, WRITE }

    private class Step(val kind: StepKind) {
        val result = CompletableDeferred<Int>()
    }

    companion object {
        const val SUCCESS = 0
        const val FAILED = -1
        const val DEFAULT_MTU = 23

        /** Largest value Android accepts. Phones settle on what both of them support. */
        const val MAX_MTU = 517

        private const val ATT_HEADER = 3
        private const val MIN_CHUNK = 20

        /** Limit for one attribute value, whatever the MTU. */
        private const val MAX_CHUNK = 512
        private const val WRITE_TIMEOUT_MS = 12_000L
        private const val BUSY_RETRIES = 40
        private const val BUSY_DELAY_MS = 25L
    }
}
