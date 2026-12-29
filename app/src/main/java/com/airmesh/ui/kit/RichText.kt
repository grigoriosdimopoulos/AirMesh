package com.airmesh.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette

/** A piece of what a model has written. */
sealed interface Passage {
    /** [level] 1 is the heading of a part, anything deeper belongs to one. */
    data class Heading(val level: Int, val text: AnnotatedString) : Passage

    /** A point of a list, with its sign or number and how far it is indented. */
    data class Point(val mark: String, val depth: Int, val text: AnnotatedString) : Passage
    data class Lines(val text: AnnotatedString) : Passage
}

private val heading = Regex("^\\s{0,3}(#{1,6})\\s+(.*?)\\s*#*$")
private val bullet = Regex("^(\\s*)[-*•]\\s+(.*)$")
private val numbered = Regex("^(\\s*)(\\d{1,3})[.)]\\s+(.*)$")
// Two stars or two lines around something make it bold. One star does the same for slanted words, as long
// as it touches them and stands free on its other side: "2*3*4" is a sum.
private val marked = Regex("\\*\\*(.+?)\\*\\*|__(.+?)__|(?<![\\w*])\\*(?=[^\\s*])([^*\\n]+?)(?<=[^\\s*])\\*(?![\\w*])")

/** [text] with the words that a model has marked as important looking that way, and without pairs of stars that mark nothing. */
fun emphasised(text: String): AnnotatedString = buildAnnotatedString {
    var from = 0
    for (match in marked.findAll(text)) {
        append(text.substring(from, match.range.first).replace("**", ""))
        val slanted = match.groupValues[3]
        if (slanted.isNotEmpty()) {
            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(slanted) }
        } else {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = Palette.GoldLight)) {
                append(match.groupValues[1].ifEmpty { match.groupValues[2] })
            }
        }
        from = match.range.last + 1
    }
    append(text.substring(from).replace("**", ""))
}

/**
 * Takes apart what a model has written. Models mark headings, lists and important words with signs
 * that are meant to be turned into looks, and which read badly when they are shown as they are.
 */
fun passagesOf(text: String): List<Passage> {
    val passages = ArrayList<Passage>()
    val lines = ArrayList<String>()
    fun close() {
        if (lines.isNotEmpty()) passages += Passage.Lines(emphasised(lines.joinToString("\n")))
        lines.clear()
    }
    // The deepest heading in the text is the first level of the looks.
    val top = text.lineSequence().mapNotNull { heading.find(it)?.groupValues?.get(1)?.length }.minOrNull() ?: 1
    for (line in text.trim().lines()) {
        val title = heading.find(line)
        val point = bullet.find(line)
        val number = numbered.find(line)
        when {
            line.isBlank() -> close()
            title != null -> {
                close()
                passages += Passage.Heading(title.groupValues[1].length - top + 1, emphasised(title.groupValues[2]))
            }
            point != null -> {
                close()
                passages += Passage.Point("•", point.groupValues[1].length / 2, emphasised(point.groupValues[2]))
            }
            number != null -> {
                close()
                passages += Passage.Point("${number.groupValues[2]}.", number.groupValues[1].length / 2, emphasised(number.groupValues[3]))
            }
            else -> lines += line.trim()
        }
    }
    close()
    return passages
}

/**
 * What a model has written up to now. The signs at its end only mean something together with the words
 * that follow them, so they are left out until those are there.
 */
fun soFar(text: String): String = text.trimEnd { it.isWhitespace() || it in "#*_-" }

/** How what a model has written begins, as one piece of text for the few lines of a card. */
fun glimpse(text: String): String = passagesOf(text).joinToString(" ") { passage ->
    when (passage) {
        // A heading that was cut short, or that asks something, has its end already.
        is Passage.Heading -> passage.text.text.trimEnd('.', ':', ' ').let { if (it.isNotEmpty() && it.last() in "…?!;") it else "$it:" }
        is Passage.Point -> "${passage.mark} ${passage.text.text}"
        is Passage.Lines -> passage.text.text.replace('\n', ' ')
    }
}

/** Shows what a model has written, with headings, lists and bold words the way it meant them. */
@Composable
fun RichText(text: String, modifier: Modifier = Modifier, color: Color = Palette.Ivory) {
    val passages = remember(text) { passagesOf(text) }
    SelectionContainer(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            passages.forEach { passage ->
                when (passage) {
                    is Passage.Heading -> Text(
                        passage.text,
                        Modifier.padding(top = if (passage.level <= 1) 10.dp else 4.dp),
                        style = if (passage.level <= 1) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                        color = if (passage.level <= 1) Palette.GoldLight else Palette.Gold,
                    )
                    is Passage.Point -> Row(
                        Modifier.padding(start = (4 + 14 * passage.depth.coerceAtMost(3)).dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(passage.mark, style = MaterialTheme.typography.bodyMedium, color = Palette.Gold)
                        Text(passage.text, style = MaterialTheme.typography.bodyMedium, color = color)
                    }
                    is Passage.Lines -> Text(passage.text, style = MaterialTheme.typography.bodyMedium, color = color)
                }
            }
        }
    }
}
