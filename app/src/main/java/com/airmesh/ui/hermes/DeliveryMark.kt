package com.airmesh.ui.hermes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette
import kotlin.math.sin

/**
 * How far an own message has got: a feather that waits for wind, one wing once it travels, both
 * wings when it has arrived, and gold when it has been read. [step] runs from 0 to 3.
 */
@Composable
fun DeliveryMark(step: Int, description: String, modifier: Modifier = Modifier, height: Dp = 13.dp) {
    val at by animateFloatAsState(step.toFloat(), spring(dampingRatio = 0.6f, stiffness = 140f), label = "delivery")
    val seconds = rememberSeconds(step < 2)
    Canvas(modifier.size(height * 1.9f, height).semantics { contentDescription = description }) {
        val unit = size.height / 10f
        val middle = Offset(size.width / 2, size.height * 0.62f)
        val color = lerp(Palette.Dust, Palette.GoldLight, at.stretch(1.6f, 3f))
        val feather = 1 - at.stretch(0f, 0.8f)
        if (feather > 0f) {
            val sway = sin(seconds.floatValue * 2.4f) * 7f
            withTransform({
                translate(middle.x - 4.5f * unit, middle.y + 3.4f * unit)
                rotate(-42f + sway, Offset.Zero)
                scale(unit * 1.25f, unit * 1.25f, Offset.Zero)
            }) { drawPath(Quill, color, feather) }
        }
        val beat = if (at in 0.6f..1.7f) sin(seconds.floatValue * 7f) * 9f else 0f
        drawSmallWing(middle, unit, at.stretch(0.2f, 1f), color, beat, mirrored = false)
        drawSmallWing(middle, unit, at.stretch(1.1f, 2f), color, beat, mirrored = true)
        val seal = at.stretch(2.1f, 3f)
        if (seal > 0f) drawCircle(Palette.Glint, 1.35f * unit * seal, middle - Offset(0f, 0.6f * unit))
    }
}

/** Three feathers are all that is recognisable at this size. */
private fun DrawScope.drawSmallWing(
    root: Offset, unit: Float, spread: Float, color: Color, beat: Float, mirrored: Boolean,
) {
    if (spread <= 0f) return
    withTransform({
        translate(root.x + (if (mirrored) -0.7f else 0.7f) * unit, root.y)
        scale(if (mirrored) -unit else unit, unit, Offset.Zero)
    }) {
        SmallFeathers.forEachIndexed { index, (angle, length) ->
            withTransform({
                rotate(mix(80f, angle, spread) + beat * (1f - index * 0.25f), Offset.Zero)
                scale(length * mix(0.5f, 1f, spread), length * 0.9f, Offset.Zero)
            }) { drawPath(SmallFeather, color, alpha = (spread * 2).coerceAtMost(1f)) }
        }
    }
}

private val SmallFeathers = listOf(-34f to 8.6f, -8f to 7.4f, 20f to 5.6f)

private val SmallFeather = Path().apply {
    moveTo(0f, -0.02f)
    cubicTo(0.3f, -0.17f, 0.75f, -0.2f, 1f, -0.06f)
    cubicTo(0.85f, 0.14f, 0.35f, 0.18f, 0f, 0.05f)
    close()
}

private val Quill = Path().apply {
    moveTo(0f, 0f)
    lineTo(2f, -0.5f)
    cubicTo(3f, -2f, 6f, -2.3f, 8.6f, -0.2f)
    cubicTo(6.4f, 1.6f, 3.4f, 1.7f, 2f, 0.4f)
    close()
}
