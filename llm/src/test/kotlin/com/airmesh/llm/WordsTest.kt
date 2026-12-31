package com.airmesh.llm

import org.junit.BeforeClass
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The rules that keep an answer in its alphabet: what they forbid and what they must not. */
class WordsTest {
    private fun strange(text: String): String? = NativeModel.strangeLetter(text)?.let { text.substring(it) }

    @Test
    fun `what languages write is left alone`() {
        listOf(
            "Η θάλασσα, βαθιά και γαλανή, κρατά τα μυστικά της.",
            "Ἄνδρα μοι ἔννεπε, Μοῦσα, πολύτροπον, ὃς μάλα πολλὰ",
            "The capital of France is Paris. C'est la vie, señor Müller, naïve façade, Łódź, Dvořák, Việt Nam.",
            "Το iPhone, το Wi-Fi και το e-mail: 3 GB RAM, 5G, COVID-19, H2O.",
            "Москва — столица России. Привет, мир!",
            "مرحبا بالعالم. שלום עולם. नमस्ते दुनिया. สวัสดีชาวโลก",
            "日本語のテキストとカタカナ、한국어 텍스트, 中文文本。",
            "Καλημέρα στα ρωσικά είναι «доброе утро» και στα ιαπωνικά «おはよう».",
            // Where words have no room between them, Latin letters stand right next to the others.
            "用Python写代码很简单。iPhoneを買いました。ใช้Wi-Fiได้ไหม",
            // One Greek letter is a sign among Latin letters: units and formulas.
            "5 μm, 10 kΩ, 3 MΩ, 20 μg, 7 μmol, sinθ + cosφ = 1, Δx/Δt, 2πr, αx² + βx + γ = 0, eⁱπ, α線とβ線",
            "Ωmega 3, vitamin B12, O₂ και CO₂.",
            "Emoji 😀 και σύμβολα → ✓ € £ ° ± × ÷ µm.",
            "",
        ).forEach { assertNull(strange(it), it) }
    }

    @Test
    fun `a word does not change its alphabet in the middle`() {
        // All of these were written by a model that was asked for Greek.
        val wrong = mapOf(
            "Μαύρο απέδωโก, άπειρη ομορφιά" to "โก, άπειρη ομορφιά",
            "Χвильεις σαν σιωπή" to "вильεις σαν σιωπή",
            "από τη γلاف της ατμόσφαιρας" to "لاف της ατμόσφαιρας",
            "Στηperiodό του Βυζαντινού" to "periodό του Βυζαντινού",
            "του Ελληνικού imperίου" to "ίου",
            "βαθιά και xanhή" to "ή",
            // One Greek letter after Latin ones could still be a sign, as in sinθ. The second one cannot.
            "απέραντη και głębιά" to "ά",
            "προσεğeτε καλά" to "ğeτε καλά",
            // One Greek letter in front of Latin ones is nothing unusual either.
            "Αöltזור" to "זור",
            "τονうまλιά του λαδιού" to "うまλιά του λαδιού",
            "των λαמחιών" to "מחιών",
            "ένα κούπจาก νερό" to "จาก νερό",
            "Ξεβγάλizzate τα φασόλια" to "izzate τα φασόλια",
            "μπλεggi" to "ggi",
            "Οθωર" to "ર",
            "βήך" to "ך",
            // A sign is one letter. Two of them are a word.
            "sinθή" to "ή",
            "kΩμ" to "μ",
            "μικρόmeter" to "meter",
            // And no word mixes Latin with Cyrillic, however alike some of their letters look.
            "Mосква" to "осква",
            "pаypal" to "аypal",
        )
        assertEquals(wrong, wrong.keys.associateWith { strange(it) })
    }

    @Test
    fun `what is no letter ends a word`() {
        listOf("α-beta", "θ/x", "ελληνικά+English", "μικρό_meter", "1ος2nd", "αβγ\u0301def", "ά\nb", "нет😀yes").forEach { assertNull(strange(it), it) }
        // Counted in characters and not in bytes, also behind what takes two of the letters of Java.
        assertEquals("б", strange("😀😀 aб"))
    }

    @Test
    fun `bytes that are no text are nothing to forbid`() {
        // Half a letter at the end, as the pieces of an answer have it.
        assertNull(NativeModel.strangeLetter(String(byteArrayOf(0xCE.toByte()), Charsets.ISO_8859_1)))
    }

    // What a model makes of each piece that it could write next: one more is nearly three times as likely.
    private fun after(written: String, vararg pieces: Pair<String, Double>): Set<String> =
        NativeModel.mayFollow(written, pieces.associate { (piece, liking) -> piece to liking.toFloat() })

    @Test
    fun `a word of another alphabet is written when the model means it`() {
        val greek = "Ο ουρανός είναι μπλε λόγω της διάχυσης"
        // Seven parts in ten of the words that could come next are Latin: it is about to write a name.
        assertEquals(
            setOf(" του", " Rayleigh", "."),
            after(greek, " του" to 2.0, " Rayleigh" to 3.0, " рассе" to 0.0, "." to 5.0),
        )
        // Lost for a word, it reaches into every language a little. None of them has half, even if together they have more.
        assertEquals(
            setOf(" του", "."),
            after(greek, " του" to 2.0, " Rayleigh" to 1.5, " рассе" to 1.5, " önemli" to 1.0, "." to 0.0),
        )
        // Half is enough, and what is no word is not counted, however likely it is.
        assertEquals(setOf(" του", " Rayleigh", "."), after(greek, " του" to 1.0, " Rayleigh" to 1.0, "." to 9.0))
        assertEquals(setOf(" του", "."), after(greek, " του" to 1.0, " Rayleigh" to 0.9, "." to 9.0))
    }

    @Test
    fun `a word that was asked for in another alphabet is told from one that slipped in`() {
        // This is what a model wrote, "τα εξής 사항": the Korean word had more than half, and the Greek one was there too.
        val slip = "Προσοχή στις εξής"
        assertEquals(setOf(" περιπτώσεις"), after(slip, " 사항" to 0.4, " περιπτώσεις" to 0.0))
        assertEquals(setOf(" περιπτώσεις"), after(slip, " 사항" to 2.2, " περιπτώσεις" to 0.0))
        // Asked for one, it does not think of a Greek word at all, and it does not matter if it thinks of a Latin one.
        val meant = "Η γάτα στα ρωσικά λέγεται"
        assertEquals(setOf(" кошка", " γάτα"), after(meant, " кошка" to 4.7, " γάτα" to 0.0))
        assertEquals(setOf(" кошка", " γάτα"), after(meant, " кошка" to 6.0, " koshka" to 5.6, " γάτα" to 0.0))
        // The same in an answer in English.
        assertEquals(setOf(" cat"), after("In Russian it is called", " кошка" to 1.0, " cat" to 0.0))
        assertEquals(setOf(" кошка", " cat"), after("In Russian it is called", " кошка" to 4.7, " cat" to 0.0))
        // A Latin word in a Greek answer, or a Greek one in an English answer, only has to be the likelier one.
        assertEquals(setOf(" laptop", " υπολογιστή"), after("Αγόρασε ένα", " laptop" to 0.4, " υπολογιστή" to 0.0))
        assertEquals(setOf(" αγάπη", " love"), after("The word is", " αγάπη" to 0.4, " love" to 0.0))
    }

    @Test
    fun `an answer is at home in the alphabet that most of its letters have`() {
        val next = arrayOf(" γλώσσα" to 0.0, " language" to 0.0, " язык" to 0.0)
        assertEquals(setOf(" γλώσσα"), after("Το Python είναι μια", *next))
        assertEquals(setOf(" language"), after("Python: το όνομα of a", *next))
        // The marks and numbers that an answer begins with are of no alphabet, so its first word is free.
        assertEquals(setOf(" γλώσσα", " language", " язык"), after("", *next))
        assertEquals(setOf(" γλώσσα", " language", " язык"), after("1. **«", *next))
    }

    @Test
    fun `no word changes its alphabet, however much the model wants it to`() {
        assertEquals(setOf("σα", " και"), after("Μαύρο απέδω", "โก" to 9.0, "σα" to 0.0, " και" to 0.0))
        // A Greek letter may be a sign next to Latin ones, and then it is the Latin ones that have to be meant.
        assertEquals(setOf("m", "έτρα"), after("Το μήκος του είναι 5 μ", "m" to 3.0, "έτρα" to 0.0))
        assertEquals(setOf("έτρα"), after("Το μήκος του είναι 5 μ", "m" to 0.0, "έτρα" to 1.0))
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun load() {
            Models.load()
        }
    }
}
