package com.airmesh.mesh

import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One end of a connection between two engines in the same process. */
class LocalLink private constructor(
    override val outgoing: Boolean,
    private val onBytes: (MeshLink, ByteArray) -> Unit,
    private val onDown: (MeshLink) -> Unit,
    scope: CoroutineScope,
    latencyMs: Long,
    /** Over once both ends have heard of the connection. Nothing arrives before that, as with a real radio. */
    up: Job,
) : MeshLink {
    private lateinit var twin: LocalLink
    private var closed = false
    private val queue = Channel<Pair<ByteArray, (Boolean) -> Unit>>(Channel.UNLIMITED)

    init {
        scope.launch {
            up.join()
            for ((bytes, onDone) in queue) {
                delay(latencyMs)
                if (!closed) twin.onBytes(twin, bytes)
                onDone(!closed)
            }
        }
    }

    override fun send(bytes: ByteArray, onDone: (Boolean) -> Unit) {
        if (queue.trySend(bytes to onDone).isFailure) onDone(false)
    }

    override fun close() {
        if (closed) return
        closed = true
        twin.closed = true
        onDown(this)
        twin.onDown(twin)
    }

    /** What an engine wants to know about its connections. */
    class Side(
        val onUp: (MeshLink) -> Unit, val onBytes: (MeshLink, ByteArray) -> Unit, val onDown: (MeshLink) -> Unit,
    ) {
        constructor(engine: MeshEngine) : this(engine::onLinkUp, engine::onBytes, engine::onLinkDown)
    }

    companion object {
        /** Connects two sides and returns the end of the first one. */
        fun between(a: Side, b: Side, scope: CoroutineScope, latencyMs: Long = 5): LocalLink {
            val up: CompletableJob = Job()
            val first = LocalLink(true, a.onBytes, a.onDown, scope, latencyMs, up)
            val second = LocalLink(false, b.onBytes, b.onDown, scope, latencyMs, up)
            first.twin = second
            second.twin = first
            a.onUp(first)
            b.onUp(second)
            // Whoever is told first answers at once. On a busy machine that got to the other one before it
            // knew of the connection, which then took the greeting for bytes of a stranger and dropped them.
            up.complete()
            return first
        }
    }
}
