package com.airmesh.ui.hermes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * A coin with folded wings that turns gold as soon as there is something to send. When it is
 * pressed the wings strike and the arrow shoots up, followed by a new one.
 */
@Composable
fun SendButton(ready: Boolean, description: String, onSend: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val launched = remember { Animatable(1f) }
    // Stays golden until the wings have folded again.
    val flying by remember { derivedStateOf { launched.value < 0.72f } }
    val gold by animateFloatAsState(if (ready || flying) 1f else 0f, spring(0.7f, 320f), label = "gold")
    val push by animateFloatAsState(if (pressed && ready) 1f else 0f, spring(0.5f, 600f), label = "push")
    val dust = remember { sparks(24, seed = 5) }
    Canvas(
        modifier
            .size(48.dp)
            .clickable(interaction, indication = null, enabled = ready, role = Role.Button) {
                touch.flutter()
                scope.launch {
                    launched.snapTo(0f)
                    launched.animateTo(1f, tween(780, easing = LinearEasing))
                }
                onSend()
            }
            .semantics { contentDescription = description },
    ) {
        val at = launched.value
        val radius = size.minDimension / 2 * (0.88f + 0.06f * gold.coerceIn(0f, 1.2f) - 0.08f * push)
        val strike = if (at < 1f) sin(at.stretch(0f, 0.8f) * PI.toFloat()) else 0f
        val spread = maxOf(0.22f * gold.coerceIn(0f, 1f), strike)
        if (spread > 0.01f) {
            val span = radius * mix(1.15f, 2.1f, strike)
            val beat = at * 24f
            drawWing(center + Offset(radius * 0.5f, 0f), span, spread, beat, strike * 1.6f)
            drawWing(center - Offset(radius * 0.5f, 0f), span, spread, beat, strike * 1.6f, mirrored = true)
        }
        drawCircle(Palette.Smoke, radius)
        if (gold > 0f) drawCircle(goldBrush(size, tilt.value), radius * gold.coerceIn(0f, 1f), alpha = gold.coerceIn(0f, 1f))
        val area = Path().apply { addOval(Rect(center, radius)) }
        val ink = lerp(Palette.Dust, Palette.Ink, gold.coerceIn(0f, 1f))
        clipPath(area) {
            val gone = easeOut(at.stretch(0f, 0.35f))
            val next = easeOut(at.stretch(0.35f, 0.8f))
            if (at < 1f) translate(top = -2 * radius * gone) { drawArrow(ink) }
            translate(top = if (at < 1f) 2 * radius * (1 - next) else 0f) { drawArrow(ink) }
        }
        drawBurst(dust, center - Offset(0f, radius), radius * 2.6f, at.stretch(0f, 0.95f))
    }
}

private fun DrawScope.drawArrow(color: Color) {
    val width = 2.2.dp.toPx()
    val reach = 7.dp.toPx()
    val top = center - Offset(0f, reach)
    drawLine(color, center + Offset(0f, reach), top, width, StrokeCap.Round)
    drawLine(color, top, top + Offset(-reach * 0.8f, reach * 0.8f), width, StrokeCap.Round)
    drawLine(color, top, top + Offset(reach * 0.8f, reach * 0.8f), width, StrokeCap.Round)
}
