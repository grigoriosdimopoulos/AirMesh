package com.airmesh.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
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
        drawStems(middle, radius, progress, grown.value)
        for (index in 0 until LEAVES) {
            // The light starts at the ribbon and wanders up on both sides.
            val gold = (lit - index).coerceIn(0f, 1f)
            val shine = 0.5f + 0.5f * sin(time * 1.6f - index * 0.55f)
            drawLeaves(middle, radius, index, gold, shine, grown.value)
        }
        drawBand(middle + Offset(0f, radius))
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

/** In degrees from the lowest point of the wreath. */
private const val FIRST_LEAF = 10f
private const val LAST_LEAF = 152f

/** Two branches that cross at the bottom, gold as far as their leaves are. */
private fun DrawScope.drawStems(middle: Offset, radius: Float, gold: Float, grown: Float) {
    val box = Offset(middle.x - radius, middle.y - radius) to Size(2 * radius, 2 * radius)
    val stroke = Stroke(radius * 0.028f, cap = StrokeCap.Round)
    val length = (LAST_LEAF + 8f) * grown
    for (side in intArrayOf(-1, 1)) {
        val from = 90f + side * 9f
        drawArc(Palette.Hairline, from, -side * length, false, box.first, box.second, style = stroke)
        // The cut ends below the band are always gold.
        drawArc(LeafEdge, from, -side * (18f + (length - 18f).coerceAtLeast(0f) * gold), false, box.first, box.second, style = stroke)
    }
}

private fun DrawScope.drawLeaves(
    middle: Offset, radius: Float, index: Int, gold: Float, shine: Float, grown: Float,
) {
    val share = (index + 0.5f) / LEAVES
    val turn = mix(FIRST_LEAF, LAST_LEAF, share)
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

/** The band that holds the two branches together. */
private fun DrawScope.drawBand(at: Offset) {
    val unit = 1.dp.toPx()
    val size = Size(9 * unit, 13 * unit)
    val corner = at - Offset(size.width / 2, size.height / 2)
    val metal = Brush.horizontalGradient(
        listOf(Palette.GoldDeep, Palette.Glint, Palette.Gold, Palette.GoldShade), corner.x, corner.x + size.width,
    )
    drawRoundRect(metal, corner, size, CornerRadius(2.5f * unit))
    for (line in 1..2) {
        val y = corner.y + size.height * line / 3
        drawLine(Palette.GoldShade, Offset(corner.x, y), Offset(corner.x + size.width, y), 0.8f * unit, alpha = 0.8f)
    }
}

private val Leaf = Path().apply {
    moveTo(0f, 0f)
    cubicTo(0.25f, -0.26f, 0.7f, -0.24f, 1f, 0f)
    cubicTo(0.7f, 0.24f, 0.25f, 0.26f, 0f, 0f)
    close()
}

private val LeafEdge = goldTone(0.36f)

private val LeafGold = Brush.linearGradient(
    listOf(Palette.GoldDeep, Palette.Gold, Palette.GoldLight), Offset(0f, 0.25f), Offset(0.8f, -0.25f),
)

/**
 * A twig whose leaves turn to gold with [strength] from 0 to 1. While it is [poor], they only glow like
 * embers.
 */
@Composable
fun LaurelMeter(strength: Float, poor: Boolean, modifier: Modifier = Modifier) {
    val lit by animateFloatAsState(strength, spring(0.8f, 90f), label = "strength")
    val ember by animateFloatAsState(if (poor) 1f else 0f, tween(420), label = "poor")
    val seconds = rememberSeconds(strength > 0f)
    Canvas(modifier) {
        val pairs = 11
        val middle = size.height / 2
        val length = size.height * 0.66f
        val stride = (size.width - length * 1.1f) / (pairs - 0.4f)
        fun x(pair: Float) = length * 0.18f + stride * pair
        val stroke = size.height * 0.045f
        drawLine(Palette.Hairline, Offset(0f, middle), Offset(x(pairs - 0.4f), middle), stroke, StrokeCap.Round)
        val gold = (lit * pairs).coerceAtLeast(0f)
        if (gold > 0f) {
            drawLine(lerp(LeafEdge, Palette.Terracotta, ember), Offset(0f, middle), Offset(x((gold - 0.4f).coerceIn(0f, pairs - 0.4f)), middle), stroke, StrokeCap.Round)
        }
        for (pair in 0 until pairs) {
            val golden = (gold - pair).coerceIn(0f, 1f)
            val shine = 0.5f + 0.5f * sin(seconds.floatValue * 2.4f - pair * 0.6f)
            for (lean in intArrayOf(-1, 1)) {
                withTransform({
                    translate(x(pair.toFloat()), middle)
                    rotate(lean * 34f, Offset.Zero)
                    val grown = length * (0.86f + 0.14f * golden)
                    scale(grown, grown, Offset.Zero)
                }) {
                    drawPath(Leaf, Palette.Smoke)
                    drawPath(Leaf, Palette.Hairline, style = Stroke(0.05f))
                    if (golden > 0f) {
                        drawPath(Leaf, LeafGold, alpha = golden * (1 - ember))
                        if (ember > 0f) drawPath(Leaf, Palette.Terracotta, alpha = 0.75f * golden * ember)
                        drawPath(Leaf, Palette.Glint, alpha = golden * shine * 0.3f * (1 - ember))
                        drawLine(Palette.GoldShade, Offset.Zero, Offset(0.86f, 0f), 0.04f, alpha = golden * 0.6f)
                    }
                }
            }
        }
    }
}
