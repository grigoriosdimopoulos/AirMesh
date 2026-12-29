package com.airmesh.ui.kit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Somebody around the agent of the user. */
data class CrewStar(
    val name: String,
    /** Their agent works for the user. Otherwise they have only been asked. */
    val joined: Boolean,
    val near: Boolean,
    /** How many agents work for theirs in turn. */
    val crew: Int = 0,
)

private val Middle = 78.dp
private val Around = 46.dp
private const val DRIFT = 0.05f

/**
 * The mesh of the user as a constellation: their own coin in the middle and those who work for them
 * around it, tied to it with threads of gold. Light runs along the threads while a task is [busy]
 * between them, and the middle glows while the model of this phone is [thinking].
 */
@Composable
fun Constellation(name: String, stars: List<CrewStar>, thinking: Boolean, busy: Boolean, modifier: Modifier = Modifier) {
    val seconds = rememberSeconds()
    val shown = stars.take(MAX_STARS)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(236.dp)
            // The rows below say who is who.
            .clearAndSetSemantics { }
            .drawBehind { drawThreads(shown, seconds.floatValue, thinking, busy) },
        contentAlignment = Alignment.Center,
    ) {
        val box = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        shown.forEachIndexed { index, star ->
            Box(
                Modifier
                    // Read while the box is laid out, so that the drifting takes no recomposition.
                    .offset { place(index, shown.size, seconds.floatValue, box, this).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
                    .graphicsLayer { alpha = if (star.joined) 1f else 0.5f },
            ) {
                Coin(
                    star.name, size = Around,
                    halo = when {
                        star.joined && star.near -> Halo.LINKED
                        star.joined -> Halo.AROUND
                        else -> Halo.NONE
                    },
                )
            }
        }
        Coin(name, size = Middle, halo = if (thinking) Halo.LINKED else Halo.AROUND)
    }
}

/** Where the star with this [index] is, seen from the middle. They drift around it slowly. */
private fun place(index: Int, count: Int, time: Float, box: Size, density: Density): Offset = with(density) {
    val wide = (box.width / 2 - Around.toPx() / 2 - 14.dp.toPx()).coerceAtMost(150.dp.toPx())
    val high = 84.dp.toPx()
    val angle = TURN * index / count.coerceAtLeast(1) - TURN / 4 + (if (count == 1) TURN / 4 else 0f) + time * DRIFT
    // Every second one a little further in, so that eight of them do not touch.
    val reach = if (count > 5 && index % 2 == 1) 0.72f else 1f
    Offset(cos(angle) * wide * reach, sin(angle) * high * reach)
}

private fun DrawScope.drawThreads(stars: List<CrewStar>, time: Float, thinking: Boolean, busy: Boolean) {
    val wide = (size.width / 2 - Around.toPx() / 2 - 14.dp.toPx()).coerceAtMost(150.dp.toPx())
    val high = 84.dp.toPx()
    // The path they travel on, whether somebody is on it or not.
    drawOval(Palette.Hairline, center - Offset(wide, high), Size(wide * 2, high * 2), style = Stroke(1.dp.toPx()), alpha = 0.7f)

    if (thinking) for (wave in 0..1) {
        val at = (time * 0.55f + wave * 0.5f) % 1f
        val radius = Middle.toPx() * (0.5f + 0.55f * easeOut(at))
        drawCircle(Palette.GoldLight, radius, center, alpha = 0.55f * (1 - at), style = Stroke((2.2f - 1.6f * at).dp.toPx()))
    }
    drawCircle(
        Brush.radialGradient(listOf(Palette.Gold.copy(alpha = if (thinking) 0.34f else 0.16f), Color.Transparent), center, Middle.toPx()),
        Middle.toPx(), center,
    )

    stars.forEachIndexed { index, star ->
        val at = center + place(index, stars.size, time, size, this)
        val towards = (at - center).let { it / it.getDistance().coerceAtLeast(1f) }
        val from = center + towards * (Middle.toPx() / 2 + 2.dp.toPx())
        val to = at - towards * (Around.toPx() / 2 + 2.dp.toPx())
        if (star.joined) {
            drawLine(
                Brush.linearGradient(listOf(Palette.Gold, Palette.GoldDeep), from, to),
                from, to, 1.3.dp.toPx(), StrokeCap.Round, alpha = if (star.near) 0.85f else 0.3f,
            )
        } else {
            val dashes = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))
            drawLine(Palette.Dust, from, to, 1.dp.toPx(), StrokeCap.Round, dashes, alpha = 0.6f)
        }
        if (busy && star.joined && star.near) {
            // One light on its way out with a part of the task, one on its way back with an answer.
            val out = (time * 0.42f + index * 0.37f) % 1f
            val back = 1 - (time * 0.42f + index * 0.37f + 0.5f) % 1f
            for (share in floatArrayOf(out, back)) {
                val light = from + (to - from) * share
                val glow = 7.dp.toPx()
                drawCircle(Brush.radialGradient(listOf(Palette.GoldLight.copy(alpha = 0.8f), Color.Transparent), light, glow), glow, light)
                drawCircle(Palette.Glint, 1.9.dp.toPx(), light)
            }
        }
        // Whoever has a mesh of their own carries it along as moons.
        val moons = star.crew.coerceAtMost(MAX_MOONS)
        if (moons > 0) {
            val orbit = Around.toPx() / 2 + 9.dp.toPx()
            drawCircle(Palette.GoldDeep, orbit, at, alpha = 0.45f, style = Stroke(0.8.dp.toPx()))
            for (moon in 0 until moons) {
                val angle = TURN * moon / moons + time * 0.7f + index
                drawCircle(if (star.joined) Palette.GoldLight else Palette.Dust, 2.6.dp.toPx(), at + Offset(cos(angle), sin(angle)) * orbit)
            }
        }
    }
}

private const val MAX_STARS = 8
private const val MAX_MOONS = 6
