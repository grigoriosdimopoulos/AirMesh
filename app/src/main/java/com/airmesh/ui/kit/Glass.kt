package com.airmesh.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette

/**
 * A pane of smoked glass in front of the sky, with a reflection that wanders as the phone is tilted.
 * With [lit] from 0 to 1 it glows as if there was a lamp behind it.
 */
@Composable
fun Modifier.glass(shape: Shape, lit: Float = 0f): Modifier {
    val tilt = LocalTilt.current
    return clip(shape).drawWithCache {
        val ground = Brush.linearGradient(
            0f to Color(0xFF2C2517).copy(alpha = 0.84f),
            0.5f to Color(0xFF1B1710).copy(alpha = 0.86f),
            1f to Color(0xFF12100B).copy(alpha = 0.9f),
            start = Offset.Zero,
            end = Offset(size.width * 0.35f, size.height),
        )
        val lamp = Brush.radialGradient(
            0f to Palette.Gold.copy(alpha = 0.30f * lit),
            1f to Color.Transparent,
            center = Offset(0f, size.height * 0.5f),
            radius = size.width * 0.62f,
        )
        onDrawBehind {
            drawRect(ground)
            if (lit > 0f) drawRect(lamp)
            val x = size.width * (0.24f + 0.55f * tilt.value.x)
            val width = size.width * 0.30f
            drawRect(
                Brush.linearGradient(
                    0f to Color.Transparent,
                    0.5f to Palette.Glint.copy(alpha = 0.055f),
                    1f to Color.Transparent,
                    start = Offset(x - width, 0f),
                    end = Offset(x + width, width * 0.7f),
                ),
            )
        }
    }.goldFrame(shape, 0.8f + 0.7f * lit)
}

/** Gives way a little under the finger. */
@Composable
fun Modifier.yields(interaction: InteractionSource, by: Float = 0.03f): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 1 - by else 1f, spring(0.5f, 600f), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** A spark that runs around the edge while [active], for things that wait to be noticed. */
@Composable
fun Modifier.runningLight(shape: Shape, active: Boolean): Modifier {
    if (!active) return this
    val seconds = rememberSeconds()
    val calm = LocalCalm.current
    return drawWithCache {
        val edge = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val measure = PathMeasure().apply { setPath(edge, true) }
        val length = measure.length
        val piece = Path()
        onDrawWithContent {
            drawContent()
            if (!calm) drawRunningLight(measure, length, piece, seconds.floatValue)
        }
    }
}

private fun ContentDrawScope.drawRunningLight(measure: PathMeasure, length: Float, piece: Path, time: Float) {
    val head = time * 0.16f % 1f * length
    val tail = length * 0.22f
    val steps = 14
    for (step in 0 until steps) {
        val from = head - tail * (steps - step) / steps
        val to = from + tail / steps * 1.15f
        val share = (step + 1f) / steps
        piece.reset()
        fun add(start: Float, end: Float) {
            if (end > start) measure.getSegment(start, end, piece, true)
        }
        // Across the point where the path begins it comes in two pieces.
        if (from < 0f) {
            add(from + length, minOf(to + length, length))
            add(0f, to)
        } else {
            add(from, to)
        }
        drawPath(piece, goldTone(0.5f + 0.5f * share), alpha = share * share, style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round))
    }
    drawCircle(Palette.Glint, 2.1.dp.toPx(), measure.getPosition(head))
}

/** A small sign at the edge of a coin. */
@Composable
fun Badge(icon: ImageVector, modifier: Modifier = Modifier) = Box(
    modifier.size(20.dp).clip(CircleShape).background(Palette.Smoke).goldFrame(CircleShape, 1.2f),
    contentAlignment = Alignment.Center,
) { Icon(icon, null, Modifier.size(11.dp), tint = Palette.GoldLight) }

/** Golden rings spread around [content] whenever [count] grows. While that is not known yet it is null. */
@Composable
fun Ripples(count: Int?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val ring = remember { Animatable(1f) }
    var known by remember { mutableStateOf(count) }
    LaunchedEffect(count) {
        val before = known
        known = count
        if (before == null || count == null || count <= before) return@LaunchedEffect
        ring.snapTo(0f)
        ring.animateTo(1f, tween(1_250, easing = LinearEasing))
    }
    Box(
        modifier.drawBehind {
            if (ring.value >= 1f) return@drawBehind
            for (wave in 0..2) {
                val at = ring.value.stretch(wave * 0.18f, 0.64f + wave * 0.18f)
                if (at <= 0f || at >= 1f) continue
                val radius = size.minDimension * (0.5f + 0.5f * easeOut(at))
                drawCircle(goldTone(1 - at * 0.6f), radius, alpha = 0.85f * (1 - at), style = Stroke((2.4f - 1.8f * at).dp.toPx()))
            }
        },
    ) { content() }
}
