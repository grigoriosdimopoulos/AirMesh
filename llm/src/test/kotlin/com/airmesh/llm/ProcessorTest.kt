package com.airmesh.llm

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Which build of llama.cpp a phone gets: the fastest that all of its cores are certain to know. */
class ProcessorTest {
    private val arm = 0x41
    private val a53 = arm to 0xd03
    private val a55 = arm to 0xd05
    private val a76 = arm to 0xd0b
    private val x1 = arm to 0xd44
    private val a510 = arm to 0xd46
    private val a710 = arm to 0xd47
    private val x2 = arm to 0xd48
    private val m3 = 0x53 to 0x002

    // What Linux says a Cortex-A53, a Cortex-A76 and a Cortex-A710 can do, word for word.
    private val first = "fp asimd aes pmull sha1 sha2 crc32 cpuid"
    private val second = "fp asimd aes pmull sha1 sha2 crc32 atomics fphp asimdhp cpuid asimdrdm lrcpc dcpop asimddp"
    private val third = "fp asimd aes pmull sha1 sha2 crc32 atomics fphp asimdhp cpuid asimdrdm jscvt fcma lrcpc dcpop sha3 sm3 sm4 asimddp " +
        "sha512 sve asimdfhm dit uscat ilrcpc flagm sb paca pacg dcpodp sve2 sveaes svepmull svebitperm svesha3 svesm4 flagm2 frint " +
        "svei8mm svebf16 i8mm bf16 bti mte"

    /** /proc/cpuinfo the way Linux writes it for ARM, with [can] for all the [cores] or one for each. */
    private fun cpuinfo(cores: List<Pair<Int, Int>>, vararg can: String, hardware: String? = null) = buildString {
        cores.forEachIndexed { index, (maker, part) ->
            appendLine("processor\t: $index")
            appendLine("model name\t: ARMv8 Processor rev 1 (v8l)")
            appendLine("BogoMIPS\t: 100.00")
            appendLine("Features\t: ${can[index % can.size]}")
            appendLine("CPU implementer\t: 0x%02x".format(maker))
            appendLine("CPU architecture: 8")
            appendLine("CPU variant\t: 0x1")
            appendLine("CPU part\t: 0x%03x".format(part))
            appendLine("CPU revision\t: 0")
            appendLine()
        }
        if (hardware != null) appendLine("Hardware\t: $hardware")
    }

    private fun phone(cores: List<Pair<Int, Int>>, vararg can: String, names: List<String> = emptyList(), hardware: String? = null) =
        Processor.library("aarch64", cpuinfo(cores, *can, hardware = hardware), names)

    @Test
    fun `a phone from before the newer instructions gets what every phone can run`() {
        assertEquals(Library.PLAIN, phone(List(8) { a53 }, first))
    }

    @Test
    fun `a phone of the last years gets a faster one`() {
        assertEquals(Library.DOT, phone(List(4) { a55 } + List(2) { a76 } + List(2) { x1 }, second, hardware = "Oriole"))
        assertEquals(Library.DOT, phone(List(6) { a55 } + List(2) { a76 }, second, names = listOf("mt6785", "k85v1_64")))
    }

    @Test
    fun `a phone whose cores multiply matrices of small numbers gets the fastest`() {
        assertEquals(Library.MM, phone(List(4) { a510 } + List(3) { a710 } + x2, third))
    }

    @Test
    fun `what a phone does not say about its cores it does not have`() {
        // Cores that would know, under a system that is too old to say so.
        assertEquals(Library.PLAIN, phone(List(4) { a55 } + List(4) { a76 }, first))
        assertEquals(Library.PLAIN, phone(List(4) { a55 } + List(4) { a76 }, second.replace(" asimddp", "")))
        assertEquals(Library.PLAIN, phone(List(4) { a55 } + List(4) { a76 }, second.replace(" fphp", "")))
        assertEquals(Library.PLAIN, phone(List(4) { a55 } + List(4) { a76 }, second.replace(" atomics", "")))
        // Matrices alone are not enough for the fastest when the rest is missing.
        assertEquals(Library.PLAIN, phone(List(8) { a510 }, "$first i8mm"))
        // A word that only ends like the one that is asked for is another word.
        assertTrue("svei8mm" in third.replace(" i8mm", ""))
        assertEquals(Library.DOT, phone(List(8) { a510 }, third.replace(" i8mm", "")))
    }

    @Test
    fun `only what all cores can do counts`() {
        assertEquals(Library.DOT, phone(List(4) { a510 } + List(4) { a76 }, third, second))
        assertEquals(Library.PLAIN, phone(List(4) { a55 } + List(4) { a53 }, second, first))
    }

    @Test
    fun `a phone that says more than its cores can do is not believed`() {
        // The Exynos 9810: four cores know the newer instructions, four do not, and all eight say they do.
        assertEquals(Library.PLAIN, phone(List(4) { a55 } + List(4) { m3 }, second))
        // Its fast cores may be asleep when it is asked, and then it is known by its name.
        assertEquals(Library.PLAIN, phone(List(4) { a55 }, second, names = listOf("samsungexynos9810", "universal9810")))
        assertEquals(Library.PLAIN, phone(List(4) { a55 }, second, hardware = "Samsung Exynos9810"))
        // Any other core from before, whatever is said next to it.
        assertEquals(Library.PLAIN, phone(List(4) { a55 } + List(4) { a53 }, second))
        // The chips after it have cores that keep their word.
        assertEquals(Library.DOT, phone(List(4) { a55 } + List(2) { a76 } + List(2) { 0x53 to 0x003 }, second, names = listOf("exynos9820", "universal9820")))
    }

    @Test
    fun `other kinds of processors get what every one of their kind can run`() {
        val text = cpuinfo(List(8) { a510 }, third)
        assertEquals(Library.PLAIN, Processor.library("armv8l", text))
        assertEquals(Library.PLAIN, Processor.library("arm", text))
        assertEquals(Library.PLAIN, Processor.library("x86_64", "processor\t: 0\nvendor_id\t: GenuineIntel\nflags\t\t: fpu vme sse sse2 ssse3 sse4_1 sse4_2 avx avx2\n"))
        assertEquals(Library.PLAIN, Processor.library("amd64", ""))
    }

    @Test
    fun `a phone that says nothing gets what every phone can run`() {
        assertEquals(Library.PLAIN, Processor.library("aarch64", ""))
        assertEquals(Library.PLAIN, Processor.library("aarch64", "something else entirely\n\n: :\nFeatures\n"))
    }

    @Test
    fun `every library needs what the one before it needs and more`() {
        assertEquals(emptySet(), Library.PLAIN.needs)
        Library.entries.zipWithNext { slower, faster ->
            assertTrue(faster.needs.containsAll(slower.needs) && faster.needs.size > slower.needs.size, "$faster after $slower")
        }
        assertEquals(Library.entries.size, Library.entries.map { it.file }.toSet().size)
    }

    /** What the compiler may use once it is told one of these, in the words that a phone has for it. */
    private val told = mapOf(
        "armv8.2-a" to setOf("crc32", "atomics", "asimdrdm"),
        "dotprod" to setOf("asimddp"),
        "fp16" to setOf("fphp", "asimdhp"),
        "i8mm" to setOf("i8mm"),
    )

    @Test
    fun `a phone is asked for everything that the compiler is told it has`() {
        val build = File("src/main/cpp/CMakeLists.txt").readText()
        val steps = Regex("""set\(AIRMESH_STEPS ([a-z ]+)\)""").find(build)!!.groupValues[1].split(' ')
        assertEquals(Library.entries.drop(1).map { it.file }, steps.map { "airmesh_llm_$it" }, "the libraries that are built are the ones that are loaded")
        for ((step, library) in steps.zip(Library.entries.drop(1))) {
            val flags = Regex("""set\(AIRMESH_ARM_$step "([^"]+)"\)""").find(build)!!.groupValues[1].split('+')
            assertEquals(flags.flatMap { told.getValue(it) }.toSet(), library.needs, "what $step is built with")
        }
    }

    @Test
    fun `the library of these tests runs on this machine and is what it says`() {
        val arch = System.getProperty("os.arch")
        println("This machine is $arch and good for ${Models.able}. The tests compute with ${Models.library}.")
        Models.load()
        val built = NativeModel.built()
        println("It is built with: $built")
        assertEquals(Models.library, NativeModel.library)
        if (Models.library != Library.PLAIN) {
            assertEquals("aarch64", arch)
            assertTrue("DOTPROD = 1" in built && "FP16_VA = 1" in built, built)
            assertEquals(Models.library == Library.MM, "MATMUL_INT8 = 1" in built, built)
            assertTrue("SVE = 1" !in built, "nothing that a phone is not asked for: $built")
        }
    }
}
