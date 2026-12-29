package com.airmesh.ui

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.airmesh.ui.kit.Passage
import com.airmesh.ui.kit.emphasised
import com.airmesh.ui.kit.glimpse
import com.airmesh.ui.kit.passagesOf
import com.airmesh.ui.kit.soFar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What models write is full of signs for headings, lists and bold words. People get to see what they mean. */
class RichTextTest {
    private val answer = "Τρεις μέρες στη Νάξο γίνονται με **220 ευρώ** ο καθένας.\n\n" +
        "## Πλοία από τον Πειραιά\n\nΤο πρωινό πλοίο φεύγει στις 07:30. **Κλείστε κατάστρωμα**, που είναι το πιο φθηνό.\n\n" +
        "### Πού να μείνετε\n\n- Δύο δίκλινα σε ξενώνα\n- Διαμέρισμα με κουζίνα\n\n" +
        "1. Την Πορτάρα στο ηλιοβασίλεμα\n2. Το Χαλκί και την Απείρανθο"

    private fun texts(passages: List<Passage>) = passages.map { passage ->
        when (passage) {
            is Passage.Heading -> passage.text.text
            is Passage.Point -> passage.text.text
            is Passage.Lines -> passage.text.text
        }
    }

    @Test
    fun `an answer is taken apart into headings, points and lines`() {
        val passages = passagesOf(answer)
        assertEquals(
            listOf(
                "Τρεις μέρες στη Νάξο γίνονται με 220 ευρώ ο καθένας.",
                "Πλοία από τον Πειραιά",
                "Το πρωινό πλοίο φεύγει στις 07:30. Κλείστε κατάστρωμα, που είναι το πιο φθηνό.",
                "Πού να μείνετε",
                "Δύο δίκλινα σε ξενώνα",
                "Διαμέρισμα με κουζίνα",
                "Την Πορτάρα στο ηλιοβασίλεμα",
                "Το Χαλκί και την Απείρανθο",
            ),
            texts(passages),
        )
        // The deepest heading of an answer is the first level of its looks.
        assertEquals(listOf(1, 2), passages.filterIsInstance<Passage.Heading>().map { it.level })
        assertEquals(listOf("•", "•", "1.", "2."), passages.filterIsInstance<Passage.Point>().map { it.mark })
        val first = (passages.first() as Passage.Lines).text
        val bold = first.spanStyles.single()
        assertEquals(FontWeight.SemiBold, bold.item.fontWeight)
        assertEquals("220 ευρώ", first.text.substring(bold.start, bold.end))
    }

    @Test
    fun `one star slants words and is a star anywhere else`() {
        val line = emphasised("Κλείστε *νωρίς* και **φθηνά**: 2*3*4 ευρώ, 5 * 3 μέρες, * χωρίς λόγο *.")
        assertEquals("Κλείστε νωρίς και φθηνά: 2*3*4 ευρώ, 5 * 3 μέρες, * χωρίς λόγο *.", line.text)
        val looks = line.spanStyles.associate { line.text.substring(it.start, it.end) to it.item }
        assertEquals(setOf("νωρίς", "φθηνά"), looks.keys)
        assertEquals(FontStyle.Italic, looks.getValue("νωρίς").fontStyle)
        assertEquals(FontWeight.SemiBold, looks.getValue("φθηνά").fontWeight)
        // A list that a model begins with a star is a list.
        val points = passagesOf("* **Πλοίο:** στις 07:30\n*   *Προσοχή*: νωρίς")
        assertEquals(listOf("Πλοίο: στις 07:30", "Προσοχή: νωρίς"), texts(points))
        assertTrue(points.all { it is Passage.Point })
    }

    @Test
    fun `the few lines of a card say how an answer begins`() {
        assertEquals(
            "Τρεις μέρες στη Νάξο γίνονται με 220 ευρώ ο καθένας. Πλοία από τον Πειραιά: Το πρωινό πλοίο φεύγει στις 07:30. " +
                "Κλείστε κατάστρωμα, που είναι το πιο φθηνό. Πού να μείνετε: • Δύο δίκλινα σε ξενώνα • Διαμέρισμα με κουζίνα " +
                "1. Την Πορτάρα στο ηλιοβασίλεμα 2. Το Χαλκί και την Απείρανθο",
            glimpse(answer),
        )
        assertEquals("Ώρες: Το πλοίο φεύγει στις 07:30.", glimpse("## Ώρες:\n\nΤο πλοίο φεύγει\nστις 07:30."))
        assertEquals("Πού να μείνουν τέσσερα άτομα… Στη Χώρα.", glimpse("## Πού να μείνουν τέσσερα άτομα…\n\nΣτη Χώρα."))
        assertEquals("Τι αξίζει; Η Πορτάρα.", glimpse("# Τι αξίζει;\nΗ Πορτάρα."))
        assertEquals("", glimpse("  \n"))
    }

    @Test
    fun `while a model is still writing, nobody sees the signs it has not finished`() {
        for (length in 1..answer.length) {
            val written = answer.take(length)
            val shown = texts(passagesOf(soFar(written)))
            assertFalse("After \"${written.takeLast(30)}\": $shown", shown.any { '*' in it || '#' in it })
            // Nothing but signs and spaces is ever taken away at the end.
            assertTrue(written.startsWith(soFar(written)))
            assertTrue(written.removePrefix(soFar(written)).all { it.isWhitespace() || it in "#*_-" })
        }
        assertEquals("Με περίπου", soFar("Με περίπου **"))
        assertEquals("Το πλοίο φεύγει.", soFar("Το πλοίο φεύγει.\n\n## "))
        assertEquals("", soFar(" - "))
        // What is in the middle of a sentence stays where it is.
        assertEquals("07:30 - 12:45", soFar("07:30 - 12:45 "))
    }
}
