package com.airmesh.ui.hermes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette
import kotlin.math.cos
import kotlin.math.sin

/**
 * The medal of a messenger: the wings of the staff open with the [level] from 0 to 5 and the
 * leaves of the wreath turn to gold with the [progress] to the next one.
 */
@Composable
fun Medal(level: Int, progress: Float, modifier: Modifier = Modifier) {
    val seconds = rememberSeconds()
    val calm = LocalCalm.current
    val grown = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, tween(1_700, 120, Glide)) }
    Canvas(modifier) {
        val time = seconds.floatValue
        val radius = size.minDimension * 0.43f
        val middle = Offset(size.width / 2, size.height * 0.49f)
        val lit = progress * LEAVES * grown.value
        for (index in 0 until LEAVES) {
            // The light starts at the ribbon and wanders up on both sides.
            val gold = (lit - index).coerceIn(0f, 1f)
            val shine = 0.5f + 0.5f * sin(time * 1.6f - index * 0.55f)
            drawLeaves(middle, radius, index, gold, shine, grown.value)
        }
        drawRibbon(middle + Offset(0f, radius))
        val side = radius * 1.36f
        val glint = time % 6f - 1.5f
        withTransform({
            inset(
                middle.x - side / 2, middle.y - side * 0.54f,
                size.width - middle.x - side / 2, size.height - middle.y - side * 0.46f,
            )
        }) {
            drawCaduceus(
                CaduceusPose(
                    wings = mix(0.18f, 1f, level / 5f) * grown.value,
                    beat = time * 1.7f,
                    beatSize = 0.12f,
                    glint = if (glint in 0f..1f) glint else -1f,
                ),
                glow = 0.7f,
            )
        }
    }
}

private const val LEAVES = 12

private fun DrawScope.drawLeaves(
    middle: Offset, radius: Float, index: Int, gold: Float, shine: Float, grown: Float,
) {
    val share = (index + 0.5f) / LEAVES
    // From the bottom, 90 degrees, to just beside the top.
    val turn = mix(12f, 152f, share)
    val length = radius * mix(0.30f, 0.20f, share) * easeOut(grown.stretch(share * 0.5f, 0.5f + share * 0.5f))
    if (length <= 0f) return
    for (side in intArrayOf(-1, 1)) {
        val angle = (90f - side * turn) * TURN / 360f
        val root = middle + Offset(cos(angle), sin(angle)) * radius
        // Leaves follow the branch and lean outwards and inwards in turn.
        for (lean in intArrayOf(-1, 1)) {
            withTransform({
                translate(root.x, root.y)
                rotate(90f - side * turn - side * 90f + side * lean * 30f, Offset.Zero)
                scale(length, length, Offset.Zero)
            }) {
                drawPath(Leaf, Palette.Smoke)
                drawPath(Leaf, Palette.Hairline, style = Stroke(0.035f))
                if (gold > 0f) {
                    drawPath(Leaf, LeafGold, alpha = gold)
                    drawPath(Leaf, Palette.Glint, alpha = gold * shine * 0.28f)
                    drawLine(Palette.GoldShade, Offset.Zero, Offset(0.86f, 0f), 0.035f, alpha = gold * 0.7f)
                }
            }
        }
    }
}

private fun DrawScope.drawRibbon(at: Offset) {
    val unit = 1.dp.toPx()
    for (side in intArrayOf(-1, 1)) {
        val end = Path().apply {
            moveTo(at.x, at.y)
            quadraticTo(at.x + side * 9 * unit, at.y + 3 * unit, at.x + side * 12 * unit, at.y + 13 * unit)
        }
        drawPath(end, Palette.GoldDeep, style = Stroke(3.2f * unit, cap = StrokeCap.Round))
        drawPath(end, Palette.GoldLight, alpha = 0.6f, style = Stroke(unit, cap = StrokeCap.Round))
    }
    drawCircle(goldTone(0.6f), 4.2f * unit, at)
    drawCircle(goldTone(1f), 1.6f * unit, at - Offset(unit, unit))
}

private val Leaf = Path().apply {
    moveTo(0f, 0f)
    cubicTo(0.25f, -0.26f, 0.7f, -0.24f, 1f, 0f)
    cubicTo(0.7f, 0.24f, 0.25f, 0.26f, 0f, 0f)
    close()
}

private val LeafGold = Brush.linearGradient(
    listOf(Palette.GoldDeep, Palette.Gold, Palette.GoldLight), Offset(0f, 0.25f), Offset(0.8f, -0.25f),
)
