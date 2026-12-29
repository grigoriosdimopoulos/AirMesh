package com.airmesh.llm

/**
 * The builds of llama.cpp that the app has, from the one that every phone can run to the fastest.
 *
 * Processors keep learning instructions, and with the ones for products of many small numbers a model
 * is computed in a fraction of the time. A processor that meets an instruction it does not know ends
 * the app though. So the same library is there once for every step that processors have taken, and a
 * phone loads the last one whose instructions all of its cores are certain to know.
 */
enum class Library(
    /** The name it is loaded by. */
    val file: String,
    /** What the processor has to say that it can do, in the words of /proc/cpuinfo. */
    internal val needs: Set<String>,
) {
    /** For every phone with 64 bits. */
    PLAIN("airmesh_llm", emptySet()),

    /** Dot products of small numbers and arithmetic in half precision: Cortex-A55 and A75 of 2018, and what came after. */
    DOT("airmesh_llm_dot", setOf("crc32", "atomics", "asimdrdm", "asimddp", "fphp", "asimdhp")),

    /** Products of whole matrices of small numbers as well: Cortex-A510, A710 and X2 of 2022, and what came after. */
    MM("airmesh_llm_mm", DOT.needs + "i8mm"),
}

object Processor {
    /**
     * The fastest library for a processor of the kind [arch], as Java calls it, whose cores are described
     * by [cpuinfo], the text of /proc/cpuinfo. [names] are what the phone calls its chip and its board.
     */
    fun library(arch: String, cpuinfo: String, names: List<String> = emptyList()): Library {
        if (arch != "aarch64") return Library.PLAIN
        val cores = Cores.read(cpuinfo)
        if (cores.kinds.any { it in BEFORE } || (names + cores.names).any(::overstates)) return Library.PLAIN
        return Library.entries.last { cores.can.containsAll(it.needs) }
    }

    /**
     * Cores from before any of this, by who made them and which of theirs they are. A phone that has
     * one of them and says that it knows the newer instructions speaks for its other cores only.
     */
    private val BEFORE = setOf(
        0x41 to 0xd03, // Cortex-A53
        0x41 to 0xd04, // Cortex-A35
        0x41 to 0xd07, // Cortex-A57
        0x41 to 0xd08, // Cortex-A72
        0x41 to 0xd09, // Cortex-A73
        0x51 to 0x201, 0x51 to 0x205, 0x51 to 0x211, // Kryo
        0x51 to 0x800, 0x51 to 0x801, // Kryo 260 and 280
        0x53 to 0x001, // Exynos M1 and M2
        0x53 to 0x002, // Exynos M3
    )

    /**
     * The Exynos 9810 of the Galaxy S9 and Note9 has four cores that know the newer instructions and four
     * that do not, and says of all eight that they do. Its slow cores may be the only ones that are awake
     * when the phone is asked, so its name counts too.
     */
    private fun overstates(name: String): Boolean =
        name.lowercase().let { "9810" in it && ("exynos" in it || "universal" in it) }

    private class Cores(
        /** What every core can do. */
        val can: Set<String>,
        /** Who made each core, and which of theirs it is. */
        val kinds: Set<Pair<Int, Int>>,
        val names: List<String>,
    ) {
        companion object {
            fun read(cpuinfo: String): Cores {
                var can: Set<String>? = null
                val kinds = mutableSetOf<Pair<Int, Int>>()
                val names = mutableListOf<String>()
                var maker: Int? = null
                var part: Int? = null
                fun endOfCore() {
                    val (m, p) = (maker ?: return) to (part ?: return)
                    kinds += m to p
                }
                for (line in cpuinfo.lineSequence()) {
                    val value = line.substringAfter(':', "").trim()
                    when (line.substringBefore(':').trim().lowercase()) {
                        "processor" -> {
                            endOfCore()
                            maker = null
                            part = null
                        }
                        // Usually the same line for every core. Where it is not, only what all of them say counts.
                        "features" -> value.split(' ', '\t').filter { it.isNotEmpty() }.toSet().let { can = can?.intersect(it) ?: it }
                        "cpu implementer" -> maker = number(value)
                        "cpu part" -> part = number(value)
                        "hardware" -> names += value
                    }
                }
                endOfCore()
                return Cores(can.orEmpty(), kinds, names)
            }

            private fun number(text: String): Int? =
                if (text.startsWith("0x", ignoreCase = true)) text.drop(2).toIntOrNull(16) else text.toIntOrNull()
        }
    }
}
