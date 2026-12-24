package com.airmesh.ui.hermes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Display
import com.airmesh.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.sin

/**
 * The name of the app. Every letter of ΕΡΜΗΣ, the Greek Hermes, is part of AIRMESH, so one word
 * can turn into the other: the letters fly to their new places while an A and an I join them.
 */
class WordMarkGlyphs(measurer: TextMeasurer, private val textSize: Float, style: TextStyle) {
    private val greek = "ΕΡΜΗΣ".map { measurer.measure(it.toString(), style) }
    private val latin = "AIRMESH".map { measurer.measure(it.toString(), style) }
    private val greekX = positions(greek)
    private val latinX = positions(latin)

    val height = latin.first().size.height.toFloat()
    val width = latin.width()

    private fun List<TextLayoutResult>.width() = sumOf { it.size.width } + TRACKING * textSize * (size - 1)

    /** Left edges when the word is centred at 0. */
    private fun positions(word: List<TextLayoutResult>): List<Float> {
        var x = -word.width() / 2
        return word.map { letter -> x.also { x += letter.size.width + TRACKING * textSize } }
    }

    /**
     * Draws the word around [center]. [shown] lets the letters appear one after the other and
     * [morph] turns the Greek name into the name of the app.
     */
    fun draw(scope: DrawScope, center: Offset, shown: Float = 1f, morph: Float = 1f, tilt: Offset = Offset.Zero) {
        val top = center.y - height / 2
        greek.forEachIndexed { from, letter ->
            val to = GreekToLatin[from]
            val appeared = (shown * 2.2f - from * 0.3f).coerceIn(0f, 1f)
            val moved = easeInOut((morph * 1.5f - from * 0.125f).coerceIn(0f, 1f))
            val arc = sin(moved * PI.toFloat()) * height * (if (from % 2 == 0) -0.62f else 0.5f)
            val x = center.x + mix(greekX[from], latinX[to], moved)
            val at = Offset(x, top + arc)
            if (from in LookAlikes) {
                scope.drawLetter(latin[to], at, appeared, tilt)
            } else {
                val changed = moved.stretch(0.35f, 0.65f)
                scope.drawLetter(letter, at, appeared * (1 - changed), tilt)
                scope.drawLetter(latin[to], at, appeared * changed, tilt)
            }
        }
        for (joining in 0..1) {
            val arrived = easeOut((morph * 1.6f - 0.5f - joining * 0.1f).coerceIn(0f, 1f))
            val at = Offset(center.x + latinX[joining] - (1 - arrived) * height * 0.8f, top)
            scope.drawLetter(latin[joining], at, arrived * shown, tilt)
        }
    }

    private fun DrawScope.drawLetter(letter: TextLayoutResult, at: Offset, alpha: Float, tilt: Offset) {
        if (alpha <= 0f) return
        val size = Size(letter.size.width.toFloat(), letter.size.height.toFloat())
        drawText(letter, goldBrush(size, tilt), at, alpha)
        // Freshly struck letters still glow.
        if (alpha < 1f) drawText(letter, Palette.Glint, at, alpha * (1 - alpha))
    }

    private companion object {
        const val TRACKING = 0.13f
        val GreekToLatin = listOf(4, 2, 3, 6, 5)

        /** Ε, Μ and Η look the same in both alphabets. */
        val LookAlikes = setOf(0, 2, 3)
    }
}

@Composable
fun rememberWordMark(textHeight: Dp): WordMarkGlyphs {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(textHeight, density, measurer) {
        val size = with(density) { textHeight.toPx() }
        val style = TextStyle(
            fontFamily = Display,
            fontWeight = FontWeight.SemiBold,
            fontSize = with(density) { textHeight.toSp() },
        )
        WordMarkGlyphs(measurer, size, style)
    }
}

@Composable
fun WordMark(modifier: Modifier = Modifier, textHeight: Dp = 22.dp) {
    val glyphs = rememberWordMark(textHeight)
    val tilt = LocalTilt.current
    val size = with(LocalDensity.current) { DpSize(glyphs.width.toDp(), glyphs.height.toDp()) }
    Canvas(modifier.size(size)) { glyphs.draw(this, center, tilt = tilt.value) }
}

/** Draws the finished word so that it fills [bounds]. */
fun DrawScope.drawWordMark(glyphs: WordMarkGlyphs, bounds: Rect, shown: Float, morph: Float) {
    val scale = bounds.height / glyphs.height
    withTransform({
        translate(bounds.center.x, bounds.center.y)
        scale(scale, scale, Offset.Zero)
    }) { glyphs.draw(this, Offset.Zero, shown, morph) }
}
