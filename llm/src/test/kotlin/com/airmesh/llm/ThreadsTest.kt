package com.airmesh.llm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** With how many threads a model computes: the rule in airmesh_threads.h. */
class ThreadsTest {

    private fun cores(vararg kinds: Pair<Int, Int>) = kinds.flatMap { (count, strength) -> List(count) { strength } }

    private fun threads(strengths: List<Int>, allowed: List<Boolean> = List(strengths.size) { true }): Int {
        Models.load()
        return NativeModel.threads(strengths, allowed)
    }

    @Test
    fun `the model computes on the strong cores of a phone`() {
        // One very strong core, three strong ones and four small ones.
        assertEquals(4, threads(cores(4 to 330, 3 to 850, 1 to 1024)))
        // Two strong cores and six small ones: with a third thread, all three would be as slow as a small core.
        assertEquals(2, threads(cores(6 to 420, 2 to 1024)))
        // Two very strong and two that are not much weaker: four of the weaker kind get more done than two of the strong.
        assertEquals(4, threads(cores(4 to 250, 2 to 620, 2 to 1024)))
        // Eight of the same kind, and never more than four threads.
        assertEquals(4, threads(cores(8 to 1024)))
        assertEquals(4, threads(cores(2 to 1024, 6 to 890)))
        // One core that leaves all the others far behind computes alone.
        assertEquals(1, threads(cores(1 to 1024, 7 to 200)))
    }

    @Test
    fun `two cores are left to everything else`() {
        assertEquals(2, threads(cores(4 to 1024)))
        assertEquals(1, threads(cores(3 to 1024)))
        assertEquals(1, threads(cores(2 to 1024)))
        assertEquals(1, threads(cores(1 to 1024)))
        assertEquals(3, threads(cores(5 to 1024)))
    }

    @Test
    fun `only the cores count that the app may use right now`() {
        val phone = cores(4 to 330, 3 to 850, 1 to 1024)
        // The screen is off, and Android leaves the app the small cores.
        assertEquals(2, threads(phone, List(8) { it < 4 }))
        // Or only two of them.
        assertEquals(1, threads(phone, List(8) { it < 2 }))
        // The strongest core is switched off because the phone is hot.
        assertEquals(3, threads(phone, List(8) { it < 7 }))
        // All of them again.
        assertEquals(4, threads(phone, List(8) { true }))
        // A phone that knows of fewer cores than it has.
        assertEquals(2, threads(phone, List(4) { true }))
        assertEquals(1, threads(phone, emptyList()))
    }

    @Test
    fun `a machine that does not tell how strong its cores are`() {
        assertEquals(listOf(1, 1, 2, 4, 4), listOf(1, 2, 4, 8, 16).map { threads(emptyList(), List(it) { true }) })
        // One core that does not tell is as good as none that does.
        assertEquals(4, threads(cores(7 to 300, 1 to 0)))
        assertEquals(2, threads(cores(7 to 300, 1 to 0), List(8) { it < 4 }))
    }

    @Test
    fun `a model that is not told finds out with how many threads it computes`() {
        Models.open(contextTokens = 512, threads = NativeModel.AS_MANY_AS_FIT).use { model ->
            val answer = model.answer(listOf(Turn(Speaker.PERSON, "Say hello.")), Wish(maxTokens = 4, temperature = 0f))
            assertTrue(answer.cores >= 1, "It knows how many cores it may use: ${answer.cores}")
            // Which of them it takes depends on how strong they are, and no two machines are the same in that.
            assertTrue(answer.threads in 1..maxOf(1, minOf(4, answer.cores - 2)), "${answer.threads} threads on ${answer.cores} cores")
        }
        Models.open(contextTokens = 512, threads = 3).use { model ->
            assertEquals(3, model.answer(listOf(Turn(Speaker.PERSON, "Say hello.")), Wish(maxTokens = 2, temperature = 0f)).threads)
        }
    }
}
