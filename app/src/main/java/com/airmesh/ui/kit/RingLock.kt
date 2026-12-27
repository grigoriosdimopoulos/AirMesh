package com.airmesh.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

enum class LockState { LOCKED, JAMMED, OPEN }

/** Half of the gap in a ring, in degrees. */
private const val NOTCH = 13f

/** Where the gap of each ring rests while its digits are missing. */
private val Resting = floatArrayOf(118f, -76f, 164f, -138f, 62f)

/**
 * A lock of five rings, one for every group of a public key. With each group that is complete, up to
 * [groups], another ring turns until its gap is at the top. When all of them are in line and the key
 * is the right one, light falls through to the middle and the wings open.
 */
@Composable
fun RingLock(groups: Int, state: LockState, modifier: Modifier = Modifier) {
    val seconds = rememberSeconds()
    val touch = LocalTouch.current
    val rings = remember { List(KEY_GROUPS) { Animatable(0f) } }
    val shake = remember { Animatable(0f) }
    val open = remember { Animatable(0f) }
    val dust = remember { sparks(70, seed = 21) }
    val red by animateFloatAsState(if (state == LockState.JAMMED) 1f else 0f, tween(260), label = "jammed")
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(groups) {
        if (groups > shown) touch.tick()
        shown = groups
        rings.forEachIndexed { index, ring ->
            launch { ring.animateTo(if (index < groups) 1f else 0f, spring(0.46f, 95f)) }
        }
    }
    LaunchedEffect(state) {
        when (state) {
            LockState.JAMMED -> {
                touch.thump()
                shake.snapTo(1f)
                shake.animateTo(0f, tween(520, easing = LinearEasing))
            }
            LockState.OPEN -> {
                touch.flutter()
                open.animateTo(1f, tween(1_150, 160, LinearEasing))
            }
            LockState.LOCKED -> open.animateTo(0f, tween(240))
        }
    }
    Spacer(
        modifier
            .graphicsLayer { translationX = sin(shake.value * 21f) * 9.dp.toPx() * shake.value }
            .drawWithCache {
                val radius = size.minDimension / 2 * 0.80f
                val step = radius * 0.158f
                val key = meanderRing(Offset(size.width / 2, size.height / 2), radius - step * 0.72f, radius - step * 0.16f)
                val glow = Brush.radialGradient(
                    0f to Palette.Gold.copy(alpha = 0.34f), 1f to Color.Transparent,
                    center = Offset(size.width / 2, size.height / 2), radius = radius * 1.35f,
                )
                onDrawBehind {
                    val time = seconds.floatValue
                    val at = open.value
                    drawCircle(glow, radius * 1.35f, alpha = 0.35f + 0.65f * at)
                    // Behind the rings, so that they seem to unfold out of the lock.
                    val spread = easeOut(at.stretch(0.3f, 0.85f))
                    if (spread > 0f) for (mirrored in listOf(false, true)) {
                        val root = Offset(radius * 0.5f * (if (mirrored) -1 else 1), -radius * 0.1f)
                        drawWing(center + root, radius * 1.22f, spread, time * 3f + at * 14f, 0.4f + 0.9f * (1 - at), mirrored)
                    }
                    for (index in rings.indices) {
                        val aligned = rings[index].value
                        val idle = Resting[index] + 11f * sin(time * (0.5f + 0.13f * index) + index * 2.1f)
                        val angle = mix(idle, 0f, aligned) + (if (index % 2 == 0) 26f else -26f) * shake.value * sin(shake.value * 9f)
                        drawRing(index, radius - step * index, step, angle, aligned.coerceIn(0f, 1f), red, at, key)
                    }
                    drawBeam(radius, at)
                    drawHeart(radius - step * KEY_GROUPS, at, red)
                    drawBurst(dust, center, radius * 1.7f, at.stretch(0.28f, 1f))
                }
            },
    )
}

private fun DrawScope.drawRing(
    index: Int, outer: Float, step: Float, angle: Float, gold: Float, red: Float, open: Float, key: Path,
) = rotate(angle, center) {
    val width = step * 0.84f
    val middle = outer - step / 2
    val dim = lerp(Color(0xFF2B2313), Color(0xFF54391B), 0.5f + 0.5f * sin(index * 1.3f))
    val tint = lerp(dim, Palette.Terracotta, 0.42f * red)
    val bright = lerp(tint, Palette.GoldLight, gold * (1 - 0.6f * red))
    val dark = lerp(Color(0xFF171209), Palette.GoldDeep, gold)
    val metal = Brush.sweepGradient(
        0f to tint, 0.13f to dark, 0.3f to bright, 0.46f to tint, 0.62f to dark, 0.8f to bright, 1f to tint, center = center,
    )
    val topLeft = center - Offset(middle, middle)
    val box = Size(2 * middle, 2 * middle)
    val from = -90f + NOTCH
    val sweep = 360f - 2 * NOTCH
    drawArc(Palette.Night, from, sweep, false, topLeft, box, alpha = 0.9f, style = Stroke(width * 1.16f))
    drawArc(metal, from, sweep, false, topLeft, box, style = Stroke(width))
    val edge = goldTone(0.35f + 0.55f * gold)
    for (radius in floatArrayOf(middle + width / 2, middle - width / 2)) {
        drawArc(edge, from, sweep, false, center - Offset(radius, radius), Size(2 * radius, 2 * radius), alpha = 0.7f, style = Stroke(0.8.dp.toPx()))
    }
    if (index == 0) {
        drawMeanderRing(key, Brush.linearGradient(listOf(Palette.Ink, Palette.GoldShade)), 1.dp.toPx(), 0.85f)
    } else {
        val marks = 60 - index * 8
        for (mark in 0 until marks) {
            val turn = mark * 360f / marks
            if (turn < NOTCH + 3 || turn > 357 - NOTCH) continue
            val long = mark % 5 == 0
            val direction = Offset(sin(turn * TURN / 360f), -cos(turn * TURN / 360f))
            drawLine(
                Palette.Ink, center + direction * (middle - width * (if (long) 0.3f else 0.12f)), center + direction * (middle + width * 0.3f),
                (if (long) 1.3f else 0.7f).dp.toPx(), alpha = 0.7f,
            )
        }
    }
    // Two studs mark the gap.
    for (side in intArrayOf(-1, 1)) {
        val turn = side * (NOTCH + 2.2f) * TURN / 360f
        val at = center + Offset(sin(turn), -cos(turn)) * middle
        drawCircle(Palette.Ink, width * 0.21f, at)
        drawCircle(lerp(Palette.GoldDeep, Palette.Glint, maxOf(gold, open)), width * 0.15f, at)
    }
}

/** The light that falls through the gaps once they are in line. */
private fun DrawScope.drawBeam(radius: Float, open: Float) {
    val fall = open.stretch(0f, 0.32f)
    if (fall <= 0f) return
    val top = center.y - radius * 1.5f
    val bottom = mix(top, center.y, easeInOut(fall))
    val fade = 1 - 0.55f * open.stretch(0.5f, 1f)
    val wide = radius * 0.17f
    drawPath(
        Path().apply {
            moveTo(center.x - wide * 1.5f, top)
            lineTo(center.x + wide * 1.5f, top)
            lineTo(center.x + wide * 0.5f, bottom)
            lineTo(center.x - wide * 0.5f, bottom)
            close()
        },
        Brush.verticalGradient(
            0f to Color.Transparent, 0.25f to Palette.GoldLight.copy(alpha = 0.6f), 1f to Palette.Glint.copy(alpha = 0.95f),
            startY = top, endY = center.y,
        ),
        alpha = fade,
    )
}

/** The middle of the lock: a keyhole that gives way to a glowing coin. */
private fun DrawScope.drawHeart(radius: Float, open: Float, red: Float) {
    val lit = easeOut(open.stretch(0.26f, 0.6f))
    drawCircle(Palette.Night, radius * 1.02f)
    drawCoin(center, radius * 0.9f, Metal.GOLD)
    drawCircle(lerp(Palette.Ink, Palette.Terracotta, 0.35f * red), radius * 0.9f, alpha = 0.62f * (1 - lit))
    if (lit > 0f) {
        val reach = radius * (1.6f + 1.4f * lit)
        drawCircle(
            Brush.radialGradient(
                0f to Palette.Glint.copy(alpha = 0.8f * (1 - 0.65f * open.stretch(0.6f, 1f))), 1f to Color.Transparent, center = center, radius = reach,
            ),
            reach,
        )
        drawWing(center - Offset(radius * 0.4f, -radius * 0.14f), radius * 1.0f * lit, 1f, alpha = lit)
    }
    val hole = (1 - lit) * radius
    if (hole > 1f) {
        val ink = lerp(Palette.Night, Palette.Terracotta, 0.3f * red)
        drawCircle(ink, hole * 0.24f, center - Offset(0f, hole * 0.17f))
        drawPath(
            Path().apply {
                moveTo(center.x - hole * 0.1f, center.y)
                lineTo(center.x + hole * 0.1f, center.y)
                lineTo(center.x + hole * 0.21f, center.y + hole * 0.46f)
                lineTo(center.x - hole * 0.21f, center.y + hole * 0.46f)
                close()
            },
            ink,
        )
        drawCircle(Palette.GoldLight, hole * 0.29f, center - Offset(0f, hole * 0.17f), alpha = 0.6f, style = Stroke(0.8.dp.toPx(), cap = StrokeCap.Round))
    }
}
