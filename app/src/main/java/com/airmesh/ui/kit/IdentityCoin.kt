package com.airmesh.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Body
import com.airmesh.ui.theme.Display
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The coin of the owner of this phone. It can be spun with a finger: the front shows the name, the
 * back the winged staff and [code].
 */
@Composable
fun IdentityCoin(name: String, code: String, modifier: Modifier = Modifier, size: Dp = 210.dp) {
    val metal = Metal.GOLD
    val scope = rememberCoroutineScope()
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val seconds = rememberSeconds()
    val turned = remember { Animatable(0f) }
    val measurer = rememberTextMeasurer()
    val radius = with(LocalDensity.current) { size.toPx() * 0.46f }
    val sp = with(LocalDensity.current) { { share: Float -> (radius * share).toSp() } }
    val letter = remember(name, radius) {
        val style = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = sp(0.82f))
        measurer.measure(initialOf(name).ifEmpty { "?" }, style)
    }
    fun rim(text: String, share: Float) = text.letters().map {
        measurer.measure(it, TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = sp(share)))
    }
    val nameOnRim = remember(name, radius) { rim(name.capitals(), 0.115f) }
    // "Winged words", which is what Homer calls them.
    val mottoOnRim = remember(radius) { rim("ΕΠΕΑ ΠΤΕΡΟΕΝΤΑ", 0.085f) }
    val codeOnRim = remember(code, radius) { rim(code, 0.1f) }

    suspend fun settle(velocity: Float) {
        // Half a turn per flick at least, and it always comes to rest with one side up.
        val glide = turned.value + velocity * 0.18f
        turned.animateTo((glide / 180f).roundToInt() * 180f, spring(0.62f, 38f), velocity)
        touch.tick()
    }

    Canvas(
        modifier
            .size(size)
            .pointerInput(Unit) {
                detectTapGestures {
                    scope.launch { turned.animateTo((turned.value / 180f).roundToInt() * 180f + 180f, spring(0.7f, 45f)) }
                }
            }
            .draggable(
                rememberDraggableState { delta -> scope.launch { turned.snapTo(turned.value + delta * 0.32f) } },
                Orientation.Horizontal,
                onDragStopped = { velocity -> settle(velocity * 0.32f) },
            ),
    ) {
        val sway = sin(seconds.floatValue * 0.9f) * 9f + tilt.value.x * 14f
        val angle = (turned.value + sway) * PI.toFloat() / 180f
        drawSpinning(angle, radius, metal) { front ->
            drawCoin(center, radius, metal, tilt.value + Offset(sin(angle) * 0.4f, 0f))
            if (front) {
                drawStruck(letter, center, metal)
                drawOnRim(nameOnRim, center, radius * 0.66f, metal.shade)
                drawOnRim(mottoOnRim, center, radius * 0.66f, metal.shade, middle = PI.toFloat() / 2, alpha = 0.7f)
            } else {
                drawBack(codeOnRim, radius, metal)
            }
        }
    }
}

private fun DrawScope.drawBack(code: List<TextLayoutResult>, radius: Float, metal: Metal) {
    val side = radius * 1.12f
    withTransform({
        inset(center.x - side / 2, center.y - side * 0.56f, size.width - center.x - side / 2, size.height - center.y - side * 0.44f)
    }) { drawCaduceus(CaduceusPose()) }
    drawOnRim(code, center, radius * 0.68f, metal.shade, middle = PI.toFloat() / 2, spacing = 1.2f)
}

/** Fakes the depth of a coin that turns around its vertical axis with a stack of thin slices. */
private fun DrawScope.drawSpinning(angle: Float, radius: Float, metal: Metal, face: DrawScope.(front: Boolean) -> Unit) {
    val width = abs(cos(angle)).coerceAtLeast(0.012f)
    val depth = sin(angle) * radius * 0.075f * (if (cos(angle) >= 0) 1f else -1f)
    drawShadow(radius, width)
    val slices = 9
    for (slice in 0..slices) {
        val share = slice / slices.toFloat()
        val x = center.x + mix(-depth, depth, share)
        drawOval(
            if (slice % 2 == 0) metal.dark else metal.shade,
            Offset(x - radius * width, center.y - radius),
            Size(2 * radius * width, 2 * radius),
        )
    }
    withTransform({
        translate(depth, 0f)
        scale(width, 1f, center)
    }) { face(cos(angle) >= 0) }
}

private fun DrawScope.drawShadow(radius: Float, width: Float) {
    val reach = radius * (0.4f + 0.75f * width)
    val at = Offset(center.x, center.y + radius * 1.02f)
    withTransform({ scale(1f, 0.1f, at) }) {
        drawCircle(
            Brush.radialGradient(
                0f to Palette.Gold.copy(alpha = 0.35f),
                1f to Color.Transparent,
                center = at,
                radius = reach,
            ),
            reach,
            at,
        )
    }
}
