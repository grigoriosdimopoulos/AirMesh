package com.airmesh.ui.hermes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.sin

/** A single feather that hangs in the air and rocks to and fro, for screens without content. */
@Composable
fun WaitingFeather(modifier: Modifier = Modifier) {
    val seconds = rememberSeconds()
    Canvas(modifier) {
        val time = seconds.floatValue
        val scale = size.minDimension / 100f
        val sway = sin(time * 1.1f)
        val shadow = Offset(size.width / 2, size.height * 0.95f)
        withTransform({ scale(1f, 0.12f, shadow) }) {
            val reach = (26f - 5f * sin(time * 2.2f)) * scale
            drawCircle(
                Brush.radialGradient(
                    listOf(Palette.Gold.copy(alpha = 0.4f), Color.Transparent), center = shadow, radius = reach,
                ),
                reach,
                shadow,
            )
        }
        withTransform({
            translate(size.width / 2 + sway * 9f * scale, size.height * 0.47f + sin(time * 2.2f) * 4f * scale)
            rotate(-38f + sway * 13f, Offset.Zero)
            scale(scale, scale, Offset.Zero)
        }) { drawFeather(barbs = 16) }
    }
}

/** A quill that writes a golden line, while the other person is typing. */
@Composable
fun WritingFeather(modifier: Modifier = Modifier) {
    val seconds = rememberSeconds()
    Canvas(modifier.size(76.dp, 30.dp)) {
        val round = 2.1f
        // In calm mode the time stands still, then the line is simply complete.
        val at = if (seconds.floatValue == 0f) 0.7f else seconds.floatValue % round / round
        val written = at.stretch(0f, 0.78f)
        val fade = 1 - at.stretch(0.84f, 1f)
        val left = 5.dp.toPx()
        val length = size.width - 26.dp.toPx()
        val base = size.height * 0.76f
        fun point(t: Float) = Offset(left + length * t, base + sin(t * 26f) * 3.4.dp.toPx() * (1 - 0.5f * t))
        val steps = (44 * written).toInt()
        val line = Path().apply {
            moveTo(point(0f).x, point(0f).y)
            for (step in 1..steps) point(written * step / steps).let { lineTo(it.x, it.y) }
        }
        drawPath(line, Palette.Gold, fade, Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
        val tip = point(written) - Offset(0f, 6.dp.toPx() * at.stretch(0.8f, 1f))
        val scale = 0.29.dp.toPx()
        withTransform({
            translate(tip.x, tip.y)
            rotate(-52f + sin(written * 26f) * 7f, Offset.Zero)
            scale(scale, scale, Offset.Zero)
            translate(48f, -5f)
        }) { drawFeather(barbs = 6, alpha = fade) }
    }
}

/** A feather that points to the right, about 90 long and 23 wide, with its middle at the origin. */
private fun DrawScope.drawFeather(barbs: Int, alpha: Float = 1f) {
    drawPath(Vane, VaneFill, alpha)
    for (index in 0 until barbs) {
        val x = -22f + index * 60f / barbs
        val edge = halfWidth(x + 6.5f)
        drawLine(Palette.GoldShade, Offset(x, 0f), Offset(x + 6.5f, -edge), 0.5f, alpha = 0.45f * alpha)
        drawLine(Palette.GoldShade, Offset(x, 0f), Offset(x + 6.5f, edge), 0.5f, alpha = 0.45f * alpha)
    }
    drawPath(Shaft, goldTone(0.95f), alpha, Stroke(1.5f, cap = StrokeCap.Round))
}

private fun halfWidth(x: Float): Float {
    val t = ((x + 28f) / 72f).coerceIn(0f, 1f)
    return 11.5f * sin(t * PI.toFloat()) * (1.12f - 0.4f * t)
}

private val Vane = Path().apply {
    val steps = 40
    fun x(index: Int) = -28f + 72f * index / steps
    moveTo(x(0), 0f)
    for (index in 1..steps) lineTo(x(index), -halfWidth(x(index)))
    for (index in steps downTo 0) lineTo(x(index), halfWidth(x(index)))
    close()
}

private val VaneFill =
    Brush.linearGradient(listOf(goldTone(0.3f), goldTone(0.62f), goldTone(1f)), Offset(-30f, 10f), Offset(42f, -10f))

private val Shaft = Path().apply {
    moveTo(-46f, 5f)
    quadraticTo(-30f, 0.5f, -10f, 0f)
    lineTo(41f, 0f)
}
