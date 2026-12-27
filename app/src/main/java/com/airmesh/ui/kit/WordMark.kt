package com.airmesh.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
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
import kotlin.math.sin

/** The letters of the name of the app, each of which can come flying on its own. */
class WordMarkGlyphs(measurer: TextMeasurer, private val textSize: Float, style: TextStyle) {
    private val letters = "AIRMESH".map { measurer.measure(it.toString(), style) }

    val height = letters.first().size.height.toFloat()
    val width = letters.sumOf { it.size.width } + TRACKING * textSize * (letters.size - 1)

    /** Left edges when the word is centred at 0. */
    private val places: List<Float> = run {
        var x = -width / 2
        letters.map { letter -> x.also { x += letter.size.width + TRACKING * textSize } }
    }

    /** Draws the word around [center]. [shown] lets the letters appear one after the other. */
    fun draw(scope: DrawScope, center: Offset, shown: Float = 1f, tilt: Offset = Offset.Zero) {
        letters.forEachIndexed { index, letter ->
            val appeared = (shown * 2.2f - index * 0.2f).coerceIn(0f, 1f)
            val rise = (1 - easeOut(appeared)) * height * 0.3f
            scope.drawLetter(letter, Offset(center.x + places[index], center.y - height / 2 + rise), appeared, tilt)
        }
    }

    /**
     * Draws the word around [center] as it is being made: feathers sail down from [wings], left and
     * right in turn, and turn into letters where they land.
     */
    fun drawFalling(scope: DrawScope, center: Offset, wings: Pair<Offset, Offset>, progress: Float) = with(scope) {
        letters.forEachIndexed { index, letter ->
            val at = (progress * 1.75f - Order[index] * 0.125f).coerceIn(0f, 1f)
            if (at <= 0f) return@forEachIndexed
            val target = center + Offset(places[index] + letter.size.width / 2f, 0f)
            val root = if (index % 2 == 0) wings.first else wings.second
            val turned = at.stretch(0.66f, 0.96f)
            val flown = at.stretch(0f, 0.8f)
            val side = if (index % 2 == 0) -1 else 1
            val bend = Offset(mix(root.x, target.x, 0.35f) + side * height * 1.7f, mix(root.y, target.y, 0.55f))
            val sway = sin(flown * 9f + index) * (1 - flown)
            val place = curve(root, bend, target, easeInOut(flown)) + Offset(sway * height * 0.5f, 0f)
            if (turned < 1f) withTransform({
                translate(place.x, place.y)
                rotate(mix(side * 200f + index * 17f, -90f, easeOut(flown)) + sway * 34f, Offset.Zero)
                val scale = height / 92f * mix(0.62f, 1f, sin(flown * TURN / 2))
                scale(scale, scale, Offset.Zero)
            }) { drawFeather(barbs = 9, alpha = (at * 7f).coerceAtMost(1f) * (1 - turned)) }
            if (turned > 0f) {
                drawLetter(letter, target - Offset(letter.size.width / 2f, height / 2), turned, Offset.Zero)
                drawBurst(Dust, target, height * 0.95f, at.stretch(0.66f, 1f))
            }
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

        /** From the middle outwards, which looks less like a queue. */
        val Order = listOf(5, 2, 1, 0, 3, 4, 6)
        val Dust = sparks(12, seed = 31)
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

/** Draws the finished word so that it fills [bounds], with a band of light at [glint] if that is between 0 and 1. */
fun DrawScope.drawWordMark(glyphs: WordMarkGlyphs, bounds: Rect, shown: Float, glint: Float = -1f) {
    val scale = bounds.height / glyphs.height
    val lit = glint in 0f..1f
    val area = bounds.inflate(bounds.height * 0.2f)
    if (lit) drawIntoCanvas { it.saveLayer(area, Paint()) }
    withTransform({
        translate(bounds.center.x, bounds.center.y)
        scale(scale, scale, Offset.Zero)
    }) { glyphs.draw(this, Offset.Zero, shown) }
    if (lit) {
        translate(area.left, area.top) { drawRect(sweepBrush(area.size, glint, 1f), size = area.size, blendMode = BlendMode.SrcAtop) }
        drawIntoCanvas { it.restore() }
    }
}
