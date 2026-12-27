package com.airmesh.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airmesh.language.Language
import com.airmesh.ui.kit.LocalCalm
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.TURN
import com.airmesh.ui.kit.drawWing
import com.airmesh.ui.kit.easeOut
import com.airmesh.ui.kit.goldBrush
import com.airmesh.ui.kit.goldTone
import com.airmesh.ui.kit.mix
import com.airmesh.ui.kit.rememberSeconds
import com.airmesh.ui.kit.stretch
import com.airmesh.ui.theme.AncientBody
import com.airmesh.ui.theme.Display
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** Slants the edge of the curtain, as a share of the height of the screen. */
private const val SLANT = 0.16f

/**
 * Brings the app from the language that is [spoken] to the one that is [wanted]. A curtain of gold sweeps
 * over the screen, and the words change while nobody can see them.
 */
@Composable
fun LanguageVeil(wanted: Language?, spoken: Language?, onCovered: () -> Unit) {
    val calm = LocalCalm.current
    val touch = LocalTouch.current
    val covered by rememberUpdatedState(onCovered)
    // From 0 to 1 it closes, from 1 to 2 it opens on the same side it has been moving to.
    val sweep = remember { Animatable(0f) }
    var title by remember { mutableStateOf(wanted) }
    LaunchedEffect(wanted) {
        if (wanted == spoken) return@LaunchedEffect
        title = wanted
        sweep.snapTo(0f)
        touch.flutter()
        sweep.animateTo(1f, tween(if (calm) 160 else 560, easing = CubicBezierEasing(0.5f, 0f, 0.25f, 1f)))
        covered()
        delay(if (calm) 60 else 380)
        sweep.animateTo(2f, tween(if (calm) 160 else 620, easing = CubicBezierEasing(0.6f, 0f, 0.2f, 1f)))
        sweep.snapTo(0f)
    }
    val closed by remember { derivedStateOf { sweep.value > 0f } }
    if (!closed) return
    val measurer = rememberTextMeasurer()
    val name = remember(title) {
        val font = if (title == Language.ANCIENT) AncientBody else Display
        measurer.measure(title?.ownName.orEmpty(), TextStyle(fontFamily = font, fontWeight = FontWeight.SemiBold, fontSize = 40.sp))
    }
    // The cloth never hangs still.
    val seconds = rememberSeconds()
    val dust = remember { Random(5).let { random -> List(90) { Offset(random.nextFloat(), random.nextFloat()) } } }
    // Nothing behind the curtain can be touched.
    Canvas(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }) {
        val at = sweep.value
        if (calm) drawRect(Palette.Night, alpha = if (at <= 1f) at else 2 - at) else drawCurtain(at, seconds.floatValue, name, dust)
    }
}

/** How the light falls on one fold of the curtain. */
private val Fold = arrayOf(
    0f to Color(0xFF140D04), 0.16f to Color(0xFF3D290D), 0.33f to Palette.GoldDeep, 0.40f to Color(0xFFE7C174),
    0.46f to Color(0xFFB98735), 0.62f to Color(0xFF51350F), 0.84f to Color(0xFF1D1306), 1f to Color(0xFF140D04),
)

private fun DrawScope.drawCurtain(at: Float, time: Float, name: TextLayoutResult, dust: List<Offset>) {
    val slant = size.height * SLANT
    // Both edges start outside of the screen on the left and end outside of it on the right.
    fun edge(progress: Float) = -slant - 60.dp.toPx() + (size.width + 2 * slant + 120.dp.toPx()) * progress
    val front = edge(at.coerceAtMost(1f))
    val back = edge((at - 1).coerceAtLeast(0f))
    val cloth = Path().apply {
        moveTo(back + slant, 0f)
        lineTo(front + slant, 0f)
        lineTo(front - slant, size.height)
        lineTo(back - slant, size.height)
        close()
    }
    clipPath(cloth) {
        // Folds of two different widths, so that no two of them look the same. They run along the slanted edge.
        val across = Offset(size.height, 2 * slant) / hypot(size.height, 2 * slant)
        fun folds(width: Float, shift: Float) = Brush.linearGradient(
            *Fold, start = across * shift, end = across * (shift + width), tileMode = TileMode.Repeated,
        )
        drawRect(folds(size.width * 0.31f, size.width * (0.62f * at + 0.05f * sin(time * 2.3f))))
        drawRect(folds(size.width * 0.47f, size.width * (0.85f * at - 0.07f * sin(time * 1.7f))), alpha = 0.5f)
        val shown = at.stretch(0.45f, 1f)
        val leaving = (at - 1).coerceAtLeast(0f)
        withTransform({ scale(1f, 0.62f, center) }) {
            val reach = size.width * 0.86f
            drawCircle(
                Brush.radialGradient(
                    0f to Palette.Night.copy(alpha = 0.9f), 0.45f to Palette.Night.copy(alpha = 0.74f), 1f to Color.Transparent,
                    center = center, radius = reach,
                ),
                reach, alpha = shown,
            )
        }
        val scale = 0.86f + 0.14f * easeOut(shown) + 0.05f * leaving
        withTransform({ scale(scale, scale, center) }) {
            val box = Size(name.size.width.toFloat(), name.size.height.toFloat())
            val corner = Offset(center.x - box.width / 2, center.y - box.height / 2)
            // The reflection wanders over the letters while they are there.
            drawText(name, goldBrush(box, Offset(mix(-1f, 1f, time.stretch(0.3f, 1.3f)), 0f)), corner, alpha = shown)
            val span = 66.dp.toPx()
            val wing = Offset(0f, box.height * 0.86f)
            for (mirrored in listOf(false, true)) drawWing(center - wing, span, easeOut(shown), time * 7f, 0.9f, mirrored, alpha = shown)
        }
    }
    for (x in listOf(front, back)) {
        if (x == edge(0f) || x == edge(1f)) continue
        drawLine(Palette.Gold, Offset(x + slant, 0f), Offset(x - slant, size.height), 12.dp.toPx(), alpha = 0.25f)
        drawLine(Palette.Glint, Offset(x + slant, 0f), Offset(x - slant, size.height), 2.2.dp.toPx())
        for ((index, grain) in dust.withIndex()) {
            val y = grain.y * size.height
            val away = (grain.x * grain.x * 120 + 3).dp.toPx() * (if (index % 5 == 0) 0.4f else -1f)
            val flutter = sin(at * TURN * 1.5f + index) * 5.dp.toPx()
            val place = Offset(x + slant * (1 - 2 * y / size.height) + away, y + flutter)
            drawCircle(goldTone(0.5f + 0.5f * (1 - grain.x)), (0.5f + 1.9f * (1 - grain.x)).dp.toPx(), place, alpha = 1 - 0.8f * grain.x)
        }
    }
}
