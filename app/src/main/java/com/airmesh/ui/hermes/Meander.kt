package com.airmesh.ui.hermes

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** One turn of the Greek key. A cell is 8 wide and 6 high, the last column separates it from the next. */
private val Key = listOf(
    Offset(0f, 6f), Offset(0f, 0f), Offset(6f, 0f), Offset(6f, 4f), Offset(2f, 4f), Offset(2f, 2f), Offset(4f, 2f),
)
private const val KEY_WIDTH = 8f
private const val KEY_HEIGHT = 6f

/** The Greek key as a dividing line. While [lively], a light runs along it. */
@Composable
fun MeanderLine(modifier: Modifier = Modifier, height: Dp = 7.dp, lively: Boolean = true) {
    val seconds = rememberSeconds(lively)
    Spacer(
        modifier.fillMaxWidth().height(height).drawWithCache {
            val stroke = Stroke(1.dp.toPx(), cap = StrokeCap.Square, join = StrokeJoin.Miter)
            val inset = stroke.width / 2
            val unit = (size.height - 2 * inset) / KEY_HEIGHT
            val count = (size.width / (unit * KEY_WIDTH)).roundToInt().coerceAtLeast(1)
            val stretch = size.width / (count * KEY_WIDTH * unit)
            val path = meander(count) { x, y -> Offset(x * unit * stretch, inset + y * unit) }
            val rest = Brush.horizontalGradient(
                0f to Color.Transparent,
                0.18f to Palette.GoldDeep.copy(alpha = 0.55f),
                0.82f to Palette.GoldDeep.copy(alpha = 0.55f),
                1f to Color.Transparent,
            )
            onDrawBehind {
                drawPath(path, rest, style = stroke)
                if (lively) {
                    val width = size.width * 0.16f
                    val x = (seconds.floatValue / RUN_SECONDS % 1f) * (size.width + 2 * width) - width
                    drawPath(path, light(x, width), style = stroke)
                }
            }
        },
    )
}

private const val RUN_SECONDS = 4.2f

private fun light(x: Float, width: Float) = Brush.horizontalGradient(
    0f to Color.Transparent,
    0.7f to Palette.GoldLight,
    0.85f to Palette.Glint,
    1f to Color.Transparent,
    startX = x - width,
    endX = x + width * 0.4f,
)

/** The Greek key bent into a ring between two radii. */
fun meanderRing(center: Offset, inner: Float, outer: Float): Path {
    val unit = (outer - inner) / KEY_HEIGHT
    val count = (TURN * outer / (unit * KEY_WIDTH)).roundToInt().coerceAtLeast(6)
    return meander(count) { x, y ->
        val angle = x / (count * KEY_WIDTH) * TURN
        val radius = outer - y * unit
        center + Offset(cos(angle) * radius, sin(angle) * radius)
    }
}

fun DrawScope.drawMeanderRing(path: Path, brush: Brush, width: Float, alpha: Float = 1f) =
    drawPath(path, brush, alpha, Stroke(width, join = StrokeJoin.Miter))

private fun meander(count: Int, place: (Float, Float) -> Offset) = Path().apply {
    for (cell in 0 until count) {
        val x = cell * KEY_WIDTH
        Key.zipWithNext().forEachIndexed { index, (a, b) ->
            if (index == 0) place(x + a.x, a.y).let { moveTo(it.x, it.y) }
            // Horizontal parts become arcs on a ring, so they are cut into short pieces.
            for (piece in 1..3) place(x + mix(a.x, b.x, piece / 3f), mix(a.y, b.y, piece / 3f)).let { lineTo(it.x, it.y) }
        }
        place(x, KEY_HEIGHT).let { moveTo(it.x, it.y) }
        for (piece in 1..4) place(x + KEY_WIDTH * piece / 4f, KEY_HEIGHT).let { lineTo(it.x, it.y) }
    }
}
