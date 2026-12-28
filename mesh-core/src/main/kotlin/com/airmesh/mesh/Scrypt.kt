package com.airmesh.mesh

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Makes a key out of a password (RFC 7914).
 *
 * Whoever has heard a public key can try out passwords for it in private, so every attempt has to be
 * expensive. This one needs a lot of memory for all of its time, which is what graphics cards lack.
 */
internal object Scrypt {
    private const val HMAC = "HmacSHA256"
    private const val STEPS_PER_REPORT = 1_024

    /** What the rest of the app keeps for itself while a key is made. */
    private const val RESERVE = 16L shl 20

    /** With less memory than one part in this many, the wait would be too long to be of any use. */
    private const val WIDEST_GAP = 16

    /**
     * Fills 128 * [blockSize] * [cost] bytes of memory and reads them again, [lanes] times in a row.
     * [cost] has to be a power of two. [onProgress] hears a share between 0 and 1, and whatever it
     * throws ends the work.
     *
     * Where there are fewer than [spare] bytes to be had, it makes do with a part of the memory and
     * takes longer instead. The result is the same. [allocate] is where the memory comes from.
     */
    fun derive(
        password: ByteArray, salt: ByteArray, cost: Int, blockSize: Int, lanes: Int, length: Int,
        spare: Long = spareMemory(128L * blockSize * cost), allocate: (Int) -> IntArray = ::IntArray,
        onProgress: (Float) -> Unit = {},
    ): ByteArray {
        require(cost > 1 && cost and (cost - 1) == 0) { "$cost is not a power of two" }
        val laneBytes = 128 * blockSize
        val blocks = expand(password, salt, lanes * laneBytes)
        val mixer = Mixer(cost, blockSize, spare, allocate)
        for (lane in 0 until lanes) mixer.mix(blocks, lane * laneBytes) { onProgress((lane + it) / lanes) }
        return expand(password, blocks, length)
    }

    /** PBKDF2 with a single round. */
    private fun expand(password: ByteArray, salt: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance(HMAC)
        // Short keys are filled up with zeros anyway, and Java does not accept an empty one.
        mac.init(SecretKeySpec(if (password.isEmpty()) ByteArray(1) else password, HMAC))
        val output = ByteWriter(length + mac.macLength)
        var block = 1
        while ((block - 1) * mac.macLength < length) {
            mac.update(salt)
            output.raw(mac.doFinal(ByteWriter(4).i32(block++).toByteArray()))
        }
        return output.toByteArray().copyOf(length)
    }

    /**
     * As much as can be taken without leaving the rest of the app short of memory. What nobody uses
     * any more, like the memory of the last key, only counts as free once it has been cleared away.
     * So that is done before there is said to be less than [wanted].
     */
    private fun spareMemory(wanted: Long): Long {
        val runtime = Runtime.getRuntime()
        fun spare(): Long {
            val free = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
            return maxOf(free - RESERVE, free / 2)
        }
        val atFirst = spare()
        if (atFirst >= wanted) return atFirst
        runtime.gc()
        return spare()
    }

    /**
     * The part that takes time and memory. Works on little-endian words.
     *
     * It has [cost] states to remember, one after the other. Where that is more than the phone can
     * spare, it only keeps one out of every [gap] and works out the ones in between again whenever
     * they are asked for.
     */
    private class Mixer(private val cost: Int, private val blockSize: Int, spare: Long, allocate: (Int) -> IntArray) {
        private val words = 32 * blockSize
        private val gap: Int
        private val memory: IntArray
        private val chain = IntArray(16)
        private var state = IntArray(words)
        private var next = IntArray(words)
        private var past = IntArray(words)

        init {
            val widest = minOf(WIDEST_GAP, cost)
            var gap = 1
            while (gap < widest && 4L * (cost / gap) * words > spare) gap *= 2
            var memory: IntArray? = null
            while (memory == null) {
                memory = try {
                    allocate(cost / gap * words)
                } catch (full: OutOfMemoryError) {
                    // There was less than it looked like.
                    if (gap >= widest) throw full
                    gap *= 2
                    null
                }
            }
            this.gap = gap
            this.memory = memory
        }

        fun mix(bytes: ByteArray, offset: Int, onProgress: (Float) -> Unit) {
            for (i in 0 until words) state[i] = readWord(bytes, offset + 4 * i)
            for (step in 0 until cost) {
                if (step % gap == 0) state.copyInto(memory, step / gap * words)
                shuffle()
                if (step % STEPS_PER_REPORT == 0) onProgress(0.5f * step / cost)
            }
            for (step in 0 until cost) {
                val wanted = state[words - 16] and (cost - 1)
                if (gap == 1) {
                    val from = wanted * words
                    for (i in 0 until words) state[i] = state[i] xor memory[from + i]
                } else {
                    val then = recall(wanted)
                    for (i in 0 until words) state[i] = state[i] xor then[i]
                }
                shuffle()
                if (step % STEPS_PER_REPORT == 0) onProgress(0.5f + 0.5f * step / cost)
            }
            for (i in 0 until words) writeWord(state[i], bytes, offset + 4 * i)
            onProgress(1f)
        }

        private fun shuffle() {
            shuffle(state, next)
            state = next.also { next = state }
        }

        /** The state of an earlier [step], from the last one before it that has been kept. */
        private fun recall(step: Int): IntArray {
            val kept = step / gap * words
            memory.copyInto(past, 0, kept, kept + words)
            repeat(step % gap) {
                shuffle(past, next)
                past = next.also { next = past }
            }
            return past
        }

        /** Mixes the blocks of [from] with each other. The result goes [to] another place. */
        private fun shuffle(from: IntArray, to: IntArray) {
            from.copyInto(chain, 0, words - 16, words)
            for (block in 0 until 2 * blockSize) {
                salsa(chain, from, 16 * block)
                // Blocks with an even number go to the first half, the others to the second one.
                chain.copyInto(to, 16 * (block / 2 + (block and 1) * blockSize))
            }
        }
    }

    private fun readWord(bytes: ByteArray, at: Int): Int =
        (bytes[at].toInt() and 0xFF) or
            ((bytes[at + 1].toInt() and 0xFF) shl 8) or
            ((bytes[at + 2].toInt() and 0xFF) shl 16) or
            ((bytes[at + 3].toInt() and 0xFF) shl 24)

    private fun writeWord(word: Int, bytes: ByteArray, at: Int) {
        for (i in 0 until 4) bytes[at + i] = (word ushr (8 * i)).toByte()
    }

    /** Salsa20/8 on [t] combined with the block of [b] at [at]. The result replaces [t]. */
    private fun salsa(t: IntArray, b: IntArray, at: Int) {
        for (i in 0 until 16) t[i] = t[i] xor b[at + i]
        var x0 = t[0]; var x1 = t[1]; var x2 = t[2]; var x3 = t[3]
        var x4 = t[4]; var x5 = t[5]; var x6 = t[6]; var x7 = t[7]
        var x8 = t[8]; var x9 = t[9]; var x10 = t[10]; var x11 = t[11]
        var x12 = t[12]; var x13 = t[13]; var x14 = t[14]; var x15 = t[15]
        for (round in 0 until 4) {
            // Columns.
            x4 = x4 xor (x0 + x12).rotateLeft(7); x8 = x8 xor (x4 + x0).rotateLeft(9)
            x12 = x12 xor (x8 + x4).rotateLeft(13); x0 = x0 xor (x12 + x8).rotateLeft(18)
            x9 = x9 xor (x5 + x1).rotateLeft(7); x13 = x13 xor (x9 + x5).rotateLeft(9)
            x1 = x1 xor (x13 + x9).rotateLeft(13); x5 = x5 xor (x1 + x13).rotateLeft(18)
            x14 = x14 xor (x10 + x6).rotateLeft(7); x2 = x2 xor (x14 + x10).rotateLeft(9)
            x6 = x6 xor (x2 + x14).rotateLeft(13); x10 = x10 xor (x6 + x2).rotateLeft(18)
            x3 = x3 xor (x15 + x11).rotateLeft(7); x7 = x7 xor (x3 + x15).rotateLeft(9)
            x11 = x11 xor (x7 + x3).rotateLeft(13); x15 = x15 xor (x11 + x7).rotateLeft(18)
            // Rows.
            x1 = x1 xor (x0 + x3).rotateLeft(7); x2 = x2 xor (x1 + x0).rotateLeft(9)
            x3 = x3 xor (x2 + x1).rotateLeft(13); x0 = x0 xor (x3 + x2).rotateLeft(18)
            x6 = x6 xor (x5 + x4).rotateLeft(7); x7 = x7 xor (x6 + x5).rotateLeft(9)
            x4 = x4 xor (x7 + x6).rotateLeft(13); x5 = x5 xor (x4 + x7).rotateLeft(18)
            x11 = x11 xor (x10 + x9).rotateLeft(7); x8 = x8 xor (x11 + x10).rotateLeft(9)
            x9 = x9 xor (x8 + x11).rotateLeft(13); x10 = x10 xor (x9 + x8).rotateLeft(18)
            x12 = x12 xor (x15 + x14).rotateLeft(7); x13 = x13 xor (x12 + x15).rotateLeft(9)
            x14 = x14 xor (x13 + x12).rotateLeft(13); x15 = x15 xor (x14 + x13).rotateLeft(18)
        }
        t[0] += x0; t[1] += x1; t[2] += x2; t[3] += x3
        t[4] += x4; t[5] += x5; t[6] += x6; t[7] += x7
        t[8] += x8; t[9] += x9; t[10] += x10; t[11] += x11
        t[12] += x12; t[13] += x13; t[14] += x14; t[15] += x15
    }
}
