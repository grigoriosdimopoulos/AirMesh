package com.airmesh.ui.kit

import android.icu.lang.UCharacter
import android.icu.util.ULocale
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import java.text.BreakIterator
import kotlin.math.roundToInt

/** What the eye takes for one character each, also where the computer needs several. */
fun String.letters(): List<String> {
    val breaks = BreakIterator.getCharacterInstance()
    breaks.setText(this)
    return buildList {
        var start = breaks.first()
        var end = breaks.next()
        while (end != BreakIterator.DONE) {
            add(this@letters.substring(start, end))
            start = end
            end = breaks.next()
        }
    }
}

/** Capital letters. Greek ones lose their accents, as they do in print. */
fun String.capitals(): String = UCharacter.toUpperCase(ULocale("el"), this)

/** The letter on somebody's coin. Empty without a name. */
fun initialOf(name: String): String = name.trim().letters().firstOrNull()?.capitals().orEmpty()

private const val SMALLEST = 0.66f

/** For a line that is worth more complete than large. It gets smaller before it loses its end. */
fun Modifier.shrinksToFit(): Modifier = layout { measurable, constraints ->
    val room = constraints.maxWidth
    val line = measurable.measure(
        if (constraints.hasBoundedWidth) constraints.copy(minWidth = 0, maxWidth = (room / SMALLEST).toInt()) else constraints,
    )
    val scale = if (line.width > room) room / line.width.toFloat() else 1f
    layout((line.width * scale).toInt().coerceAtLeast(constraints.minWidth), (line.height * scale).roundToInt()) {
        line.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}
