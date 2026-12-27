package com.airmesh.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * The night above the whole app. Every screen draws the same one, so that it seems to stay where it
 * is while the screens pass in front of it.
 */
class Sky internal constructor(internal val time: FloatState, internal val tilt: State<Offset>) {
    /** Pushes the stars aside, in widths of the screen. The near ones move further than the distant ones. */
    var drift by mutableFloatStateOf(0f)
}

val LocalSky = staticCompositionLocalOf<Sky?> { null }

@Composable
fun rememberSky(): Sky {
    // Slow things do not need every frame.
    val time = rememberSeconds(pauseMs = 34)
    val tilt = LocalTilt.current
    return remember(time, tilt) { Sky(time, tilt) }
}

private class Star(random: Random) {
    val x = random.nextFloat()
    val y = random.nextFloat()
    val depth = random.nextFloat().let { it * it }
    val size = 0.45f + depth * 0.95f + random.nextFloat() * 0.3f
    val pace = 0.5f + random.nextFloat() * 1.7f
    val phase = random.nextFloat() * TURN
    val tone = if (random.nextFloat() < 0.3f) Palette.Ivory else goldTone(0.6f + random.nextFloat() * 0.4f)
}

private val Stars = Random(11).let { random -> List(96) { Star(random) } }

/** The constellation of the mesh: phones that hang between the stars and the threads between them. */
private class Threads(val nodes: List<Offset>, val edges: List<Pair<Int, Int>>, val path: Path)

private const val COLUMNS = 4
private const val ROWS = 7

private fun threadsFor(size: Size): Threads {
    val random = Random(23)
    // Wider than the screen, because the sky moves.
    val cell = Size(size.width * 1.36f / COLUMNS, size.height * 1.04f / ROWS)
    val nodes = List(COLUMNS * ROWS) { index ->
        Offset(
            -size.width * 0.18f + (index % COLUMNS + 0.14f + random.nextFloat() * 0.72f) * cell.width,
            -size.height * 0.02f + (index / COLUMNS + 0.14f + random.nextFloat() * 0.72f) * cell.height,
        )
    }
    val reach = hypot(cell.width, cell.height) * 0.98f
    val edges = buildList {
        for (a in nodes.indices) for (b in a + 1 until nodes.size) {
            if ((nodes[a] - nodes[b]).getDistance() < reach && random.nextFloat() < 0.72f) add(a to b)
        }
    }
    val path = Path().apply {
        for ((a, b) in edges) {
            moveTo(nodes[a].x, nodes[a].y)
            lineTo(nodes[b].x, nodes[b].y)
        }
    }
    return Threads(nodes, edges, path)
}

/** Fills the background with the night sky. [strength] dims everything in it, for screens full of text. */
@Composable
fun Modifier.nightSky(strength: Float = 1f): Modifier {
    val sky = LocalSky.current
    return drawWithCache {
        val threads = threadsFor(size)
        val dawn = Offset(size.width * 0.92f, -size.height * 0.02f)
        val glow = Brush.radialGradient(
            0f to Color(0xFF4A3413).copy(alpha = 0.62f * strength),
            0.45f to Color(0xFF2A1D0C).copy(alpha = 0.42f * strength),
            1f to Color.Transparent,
            center = dawn,
            radius = size.width * 1.15f,
        )
        val depth = Brush.radialGradient(
            0f to Color(0xFF14182B).copy(alpha = 0.75f * strength),
            1f to Color.Transparent,
            center = Offset(size.width * 0.05f, size.height * 0.62f),
            radius = size.width * 1.05f,
        )
        val thread = 0.7.dp.toPx()
        onDrawBehind {
            val time = sky?.time?.floatValue ?: 0f
            val tilt = sky?.tilt?.value ?: Offset.Zero
            val drift = sky?.drift ?: 0f
            drawRect(Palette.Night)
            drawRect(glow)
            drawRect(depth)
            fun shift(depth: Float) = Offset(tilt.x * 16.dp.toPx() - drift * 46.dp.toPx(), -tilt.y * 12.dp.toPx()) * depth
            for (star in Stars) {
                val aside = shift(0.12f + 0.5f * star.depth)
                val x = (star.x * size.width + aside.x + size.width * 4) % size.width
                val y = star.y * size.height + aside.y
                val twinkle = 0.5f + 0.5f * sin(time * star.pace + star.phase)
                val alpha = (0.16f + 0.5f * star.depth) * (0.35f + 0.65f * twinkle) * strength
                drawCircle(star.tone, star.size.dp.toPx(), Offset(x, y), alpha)
            }
            val near = shift(0.85f)
            translate(near.x, near.y) {
                drawPath(threads.path, Palette.Gold, 0.105f * strength, Stroke(thread))
                threads.nodes.forEachIndexed { index, node ->
                    val breath = 0.5f + 0.5f * sin(time * 0.8f + index * 1.7f)
                    drawCircle(Palette.Gold, 4.2.dp.toPx(), node, 0.05f * strength * (0.6f + 0.4f * breath))
                    drawCircle(Palette.GoldLight, 1.3.dp.toPx(), node, (0.22f + 0.3f * breath) * strength)
                }
                for (runner in 0 until RUNNERS) drawRunner(threads, runner, time, strength)
            }
            drawShootingStar(time, strength)
        }
    }
}

private const val RUNNERS = 5

/** A message that runs along the threads, somewhere out there. */
private fun DrawScope.drawRunner(threads: Threads, runner: Int, time: Float, strength: Float) {
    if (threads.edges.isEmpty()) return
    val round = 2.9f + runner * 0.63f
    val turns = (time + runner * 1.9f) / round
    val pick = Random((floor(turns).toInt() * 31 + runner) * 7919)
    val (a, b) = threads.edges[pick.nextInt(threads.edges.size)]
    val (from, to) = if (pick.nextBoolean()) a to b else b to a
    val at = turns - floor(turns)
    val fade = sin(at * TURN / 2) * strength
    for (grain in 7 downTo 0) {
        val share = 1 - grain / 8f
        val place = lerp(threads.nodes[from], threads.nodes[to], easeInOut((at - grain * 0.012f).coerceIn(0f, 1f)))
        drawCircle(goldTone(0.55f + 0.45f * share), (0.5f + 1.3f * share).dp.toPx(), place, alpha = 0.75f * fade * share)
    }
}

/** Every now and then somebody passes by, much too fast to be recognised. */
private const val PASSING_EVERY = 19f
private const val PASSING_SECONDS = 1.7f

private fun DrawScope.drawShootingStar(time: Float, strength: Float) {
    val round = floor((time + 11f) / PASSING_EVERY)
    val at = (time + 11f - round * PASSING_EVERY) / PASSING_SECONDS
    if (at >= 1f) return
    val pick = Random(round.toInt() * 104729 + 5)
    val height = size.height * (0.06f + 0.3f * pick.nextFloat())
    val rightwards = pick.nextBoolean()
    val from = Offset(if (rightwards) -0.12f * size.width else 1.12f * size.width, height + size.height * 0.2f)
    val to = Offset(if (rightwards) 1.12f * size.width else -0.12f * size.width, height - size.height * 0.05f)
    val bend = Offset(size.width / 2, height - size.height * 0.1f)
    val fade = sin(at * TURN / 2).coerceAtMost(0.6f) / 0.6f * strength
    for (grain in 26 downTo 0) {
        val share = 1 - grain / 27f
        val t = at - grain * 0.011f
        if (t < 0f) continue
        drawCircle(goldTone(0.3f + 0.7f * share), (0.4f + 1.9f * share).dp.toPx(), curve(from, bend, to, t), alpha = share * share * 0.8f * fade)
    }
    val head = curve(from, bend, to, at)
    drawWing(head, 15.dp.toPx(), 0.95f, at * 60f, 1.7f, alpha = 0.85f * fade)
    drawWing(head, 15.dp.toPx(), 0.95f, at * 60f, 1.7f, mirrored = true, alpha = 0.85f * fade)
}

/** Lets the stars follow [position], at first without a jump from wherever they are. */
@Composable
fun SkyFollows(position: () -> Float) {
    val sky = LocalSky.current ?: return
    LaunchedEffect(sky) {
        val start = sky.drift
        Animatable(0f).animateTo(1f, tween(900, easing = Glide)) { sky.drift = mix(start, position(), value) }
        snapshotFlow(position).collect { sky.drift = it }
    }
}
