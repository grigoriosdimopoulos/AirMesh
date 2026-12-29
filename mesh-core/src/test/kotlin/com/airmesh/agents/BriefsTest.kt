package com.airmesh.agents

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BriefsTest {

    @Test
    fun `the parts are found however the model numbers them`() {
        assertEquals(
            listOf("Find the sights of Athens.", "List places to eat.", "Explain how to get around."),
            Briefs.parts("1. Find the sights of Athens.\n2. List places to eat.\n3. Explain how to get around.", 3),
        )
        assertEquals(
            listOf("Find the sights", "List places to eat"),
            Briefs.parts("Sure! Here is the plan:\n\n1) Find the sights\n(2) List places to eat\n\nGood luck!", 3),
        )
        assertEquals(listOf("Βρες τα αξιοθέατα", "Γράψε πού θα φάνε"), Briefs.parts("- Βρες τα αξιοθέατα\n* Γράψε πού θα φάνε", 2))
        assertEquals(listOf("Find the sights of Athens"), Briefs.parts("1. **Find the sights of Athens**\n2. ok", 2), "a word is not a part")
    }

    @Test
    fun `what a model writes in front of a part is not part of it`() {
        assertEquals(
            listOf("Research the sights", "Plan the food", "Explain the tickets"),
            Briefs.parts("1.  <the part for helper 1> Research the sights\n2. Helper 2: Plan the food\n3. **Part 3 - Explain the tickets**", 3),
        )
        assertEquals(listOf("Γράψε για το φαγητό"), Briefs.parts("1. Βοηθός 1: Γράψε για το φαγητό", 1))
    }

    @Test
    fun `no more parts than helpers, and none from something else`() {
        assertEquals(2, Briefs.parts("1. first part here\n2. second part here\n3. third part here", 2).size)
        assertEquals(emptyList(), Briefs.parts("I think the capital of France is Paris.", 3))
        assertEquals(emptyList(), Briefs.parts("", 3))
    }

    @Test
    fun `a language is only named when the letters leave no doubt`() {
        assertEquals("Greek", Briefs.language("Εξήγησε τι είναι η φωτοσύνθεση (photosynthesis)."))
        assertNull(Briefs.language("Explain what photosynthesis is."))
        assertNull(Briefs.language("Explain the word φως in English, with examples."))
        assertEquals("Japanese", Briefs.language("光合成とは何かを説明してください。"))
        assertEquals("Chinese", Briefs.language("请解释什么是光合作用。"))
        assertEquals("Korean", Briefs.language("광합성이 무엇인지 설명해 주세요."))
        assertNull(Briefs.language("Объясни, что такое фотосинтез."), "several languages share these letters")
        assertNull(Briefs.language("1 + 1 = ?"))
    }

    @Test
    fun `a plan asks for one line for each helper, shows how, and says what they are good at`() {
        val greek = Briefs.plan("Οργάνωσε μια εκδρομή.", "", listOf("", "χάρτες", ""))
        assertEquals(Asked.PLAN, greek.asked)
        assertEquals(3, greek.lines)
        assertEquals("Οργάνωσε μια εκδρομή.", greek.about)
        assertTrue("Helper 2 is good at: χάρτες" in greek.text)
        assertTrue("Helper 1 is" !in greek.text)
        assertTrue(greek.text.endsWith("in Greek:"), "the language is named")
        val shown = greek.examples.single()
        assertTrue("ντομάτ" in shown.answer && "ντομάτ" !in greek.text, "the example is in that language, and apart from the task")
        assertEquals(2, Briefs.parts(shown.answer, 5).size, "and it is what is asked for")
        assertTrue(shown.question.startsWith("Task: ") && shown.question.endsWith("Write exactly 2 numbered lines and nothing else, in Greek:"))

        val english = Briefs.plan("Plan a trip.", "Write a travel magazine.", listOf("", ""))
        assertEquals(2, english.lines)
        assertTrue("good at" !in english.text)
        assertTrue("tomatoes" in english.examples.single().answer && "tomatoes" !in english.text)
        assertTrue(english.text.endsWith("Write exactly 2 numbered lines and nothing else, in the language of the task:"))
        assertTrue(english.text.startsWith("The bigger task that this one is a part of: Write a travel magazine.\n\nTask: Plan a trip."))
        assertTrue(english.maxTokens < greek.maxTokens)
    }

    @Test
    fun `a part of a task is asked for differently from a whole one`() {
        val part = Briefs.work("Find the sights.", "Plan a trip to Athens.", "ιστορία")
        assertEquals(Asked.PART, part.asked)
        assertEquals("Find the sights.", part.about)
        assertEquals(listOf("Plan a trip to Athens."), part.question.filter { it.mayShrink }.map { it.text })
        assertTrue(part.text.endsWith("Your part: Find the sights.\n\nWrite the content for your part now."))
        assertTrue(Briefs.work("Βρες τα αξιοθέατα.", "Οργάνωσε ένα ταξίδι.", "").text.endsWith("now, in Greek."), "the language comes last as well")
        assertTrue("especially good at: ιστορία" in part.rules)
        assertTrue("one of several writers" in part.rules)

        val whole = Briefs.work("Βρες τα αξιοθέατα.", "", "")
        assertEquals("Βρες τα αξιοθέατα.", whole.text)
        assertTrue("writers" !in whole.rules && "Write in Greek." in whole.rules)

        val alone = Briefs.alone("Why is the sky blue?", "")
        assertEquals(Asked.ANSWER, alone.asked)
        assertTrue(alone.maxTokens > whole.maxTokens, "whoever is alone may say more")
        assertTrue("Write in the language of the task." in alone.rules)
    }

    @Test
    fun `only what others wrote may be shortened`() {
        val verdict = Briefs.verdict("Is a tomato a fruit?", listOf("Yes, it is. ", "No."))
        assertEquals(Asked.VERDICT, verdict.asked)
        assertEquals(listOf("Yes, it is.", "No."), verdict.question.filter { it.mayShrink }.map { it.text })
        assertTrue(verdict.text.startsWith("Question: Is a tomato a fruit?\n\nAnswer 1:\nYes, it is.\n\nAnswer 2:\nNo.\n"))

        val long = "A sentence about the sea. ".repeat(100)
        val summary = Briefs.summary("Write a guide.", listOf("The sea" to long, "The land" to "Short."))
        assertEquals(Asked.SUMMARY, summary.asked)
        val read = summary.question.filter { it.mayShrink }.map { it.text }
        assertEquals("Short.", read[1])
        assertTrue(read[0].length in 500..700 && read[0].endsWith("sea."), "whoever sums up reads the beginning of a long part")
        assertTrue("Part 1, The sea:" in summary.text && "Part 2, The land:" in summary.text)
        assertTrue(summary.maxTokens < verdict.maxTokens)
    }

    @Test
    fun `what was written for the parts becomes one text with a section for each`() {
        assertEquals("Explain how to choose seeds", Briefs.heading("Explain how to choose seeds.\nAnd more."))
        assertEquals(90, Briefs.heading("word ".repeat(40)).length)
        // A long one ends with a whole word, in whatever language it is.
        assertEquals(
            "Describe the process of making bread, including mixing ingredients and kneading dough…",
            Briefs.heading("Describe the process of making bread, including mixing ingredients and kneading dough until it becomes smooth and elastic."),
        )
        assertEquals(
            "Περίγραψε πώς φτιάχνεται το ψωμί, από το ζύμωμα και το φούσκωμα της ζύμης μέχρι το ψήσιμο…",
            Briefs.heading("Περίγραψε πώς φτιάχνεται το ψωμί, από το ζύμωμα και το φούσκωμα της ζύμης μέχρι το ψήσιμο στον φούρνο."),
        )
        // A word that is most of it is cut, because without it there would be too little left.
        assertEquals("Buy flour, yeast and " + "x".repeat(68) + "…", Briefs.heading("Buy flour, yeast and " + "x".repeat(80)))
        assertEquals("x".repeat(89) + "…", Briefs.heading("x".repeat(120)))

        assertEquals(
            "## Seeds\n\nBuy them early.\n\n## Water\n\nEvery evening.",
            Briefs.assembled(listOf("Seeds" to " Buy them early.\n", "Water" to "Every evening.")),
        )
        // What a helper has put together from helpers of its own goes one step down.
        assertEquals(
            "## Garden\n\n### Seeds\n\nBuy them.\n\n### Water\n\nA lot.",
            Briefs.assembled(listOf("Garden" to "## Seeds\n\nBuy them.\n\n## Water\n\nA lot.")),
        )
        assertEquals("", Briefs.assembled(emptyList()))
    }

    @Test
    fun `a text that has to fit gives every section the same room`() {
        val long = "This is a sentence about tomatoes. ".repeat(80)
        val text = Briefs.assembled(listOf("One" to long, "Two" to "Short.", "Three" to long), limit = 1_000)
        assertTrue(text.length <= 1_000, "${text.length}")
        val sections = text.split("\n\n## ")
        assertEquals(3, sections.size)
        assertTrue(sections[1].endsWith("Short."))
        assertTrue(sections[0].length in 250..340 && sections[2].length in 250..340, sections.map { it.length }.toString())
        assertTrue(sections[0].endsWith("tomatoes."), "cut where a sentence ends")
    }

    @Test
    fun `an answer loses the okay at its beginning and the offer at its end`() {
        assertEquals(
            "**Day 1**\nThe Acropolis.",
            Briefs.tidy("Okay, here’s a plan for your weekend trip to Athens:\n\n**Day 1**\nThe Acropolis.\n\nWould you like me to elaborate on any of these options?"),
        )
        assertEquals("The sky is blue.", Briefs.tidy("Sure!\nHere is the answer:\n\nThe sky is blue.\n\nLet me know if you need anything else!"))
        assertEquals("Η Ακρόπολη.", Briefs.tidy("Βεβαίως! Ορίστε η απάντηση:\n\nΗ Ακρόπολη.\n\nΘα θέλατε περισσότερες λεπτομέρειες;"))
        assertEquals("1. Σπόροι.", Briefs.tidy("Εδώ είναι ένας οδηγός βήμα-βήμα για την καλλιέργεια:\n\n1. Σπόροι."))
        assertEquals("Paris.", Briefs.tidy("  Paris.\n\n"))
    }

    @Test
    fun `an answer is not shortened to nothing or in the wrong place`() {
        assertEquals("Okay.", Briefs.tidy("Okay."), "better this than nothing")
        assertEquals("Sure, you can do that. It is easy.\n\nJust try.", Briefs.tidy("Sure, you can do that. It is easy.\n\nJust try."))
        assertEquals("Here is the thing about cats: they sleep a lot.", Briefs.tidy("Here is the thing about cats: they sleep a lot."))
        val question = "Ask yourself first.\n\nWould you like to run every day? Then start slowly and keep a diary of what you did."
        assertEquals(question, Briefs.tidy(question), "a paragraph that begins like an offer and goes on is none")
        assertEquals("First.\n\nDo you want more of it?\n\nLast.", Briefs.tidy("First.\n\nDo you want more of it?\n\nLast."))
    }

    @Test
    fun `answers that nobody could make one of are shown one after the other`() {
        assertEquals("— Bob —\nYes.\n\n— Carl —\nNo.", Briefs.side(listOf("Bob" to "Yes. ", "Carl" to "\nNo.")))
    }
}
