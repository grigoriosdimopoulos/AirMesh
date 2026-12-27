package com.airmesh.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
data class RadarPeer(
    val id: String,
    val name: String,
    val halo: Halo,
    /** From 0, right here, to 1, barely in reach. */
    val distance: Float,
    /** The phone that passes messages on to this one. */
    val via: String? = null,
    /** Their public key is still missing. */
    val locked: Boolean = false,
)

/** A message that travels between this phone and [id]. */
class RadarPulse(val id: String, val inbound: Boolean)

/** Where a coin is on its orbit. Everything springs to its new place when people come and go. */
private class Orbit(angle: Float, peer: RadarPeer) {
    val angle = Animatable(angle)
    val distance = Animatable(peer.distance)
    val presence = Animatable(0f)
    var peer by mutableStateOf(peer)

    /** The middle of the coin and its name together. [edge] is how far this may get from the centre. */
    fun position(center: Offset, radius: Float, edge: Float, seconds: Float): Offset {
        val turn = angle.value + seconds * 0.035f
        val reach = mix(radius * 0.44f, edge, distance.value) * mix(1.25f, 1f, presence.value)
        return center + Offset(cos(turn) * reach, sin(turn) * reach)
    }
}

private class ActivePulse(val pulse: RadarPulse, val start: Float)

/**
 * The people nearby on orbits around this phone. Golden threads are live connections, and
 * messages run along them as sparks.
 */
@Composable
fun Radar(
    peers: List<RadarPeer>,
    searching: Boolean,
    pulses: Flow<RadarPulse>,
    onPeer: (RadarPeer) -> Unit,
    modifier: Modifier = Modifier,
    middle: @Composable () -> Unit,
) {
    val seconds = rememberSeconds()
    val orbits = remember { mutableStateMapOf<String, Orbit>() }
    val active = remember { mutableStateListOf<ActivePulse>() }

    LaunchedEffect(peers) { arrange(peers, orbits) }
    LaunchedEffect(pulses) {
        pulses.collect { pulse ->
            active.removeAll { seconds.floatValue - it.start > PULSE_SECONDS }
            active += ActivePulse(pulse, seconds.floatValue)
        }
    }

    BoxWithConstraints(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        val radius = with(LocalDensity.current) { maxWidth.toPx() / 2 }
        val center = Offset(radius, radius)
        // The names are in the list as well. With many people around there is no room for them here.
        val named = orbits.size <= 9
        val coin = if (named) 48.dp else 38.dp
        val edge = with(LocalDensity.current) { radius * 0.92f - (coin / 2 + if (named) 9.dp else 2.dp).toPx() }
        val place: (Orbit) -> Offset = { it.position(center, radius, edge, seconds.floatValue) }
        RadarDial(seconds, searching)
        Canvas(Modifier.fillMaxSize()) {
            val time = seconds.floatValue
            val lift = Offset(0f, if (named) NameHeight.toPx() / 2 else 0f)
            val places = orbits.mapValues { (_, orbit) -> place(orbit) - lift }
            orbits.forEach { (id, orbit) ->
                val from = orbit.peer.via?.let(places::get) ?: center
                drawThread(from, places.getValue(id), orbit.peer.halo, orbit.presence.value, time)
            }
            for (one in active) {
                val progress = (time - one.start) / PULSE_SECONDS
                val end = places[one.pulse.id]
                if (end == null || progress !in 0f..1f) continue
                val relay = orbits[one.pulse.id]?.peer?.via?.let(places::get)
                val stops = if (relay == null) listOf(center, end) else listOf(center, relay, end)
                drawPulse(if (one.pulse.inbound) stops.asReversed() else stops, progress)
            }
        }
        Box(Modifier.fillMaxSize(0.245f)) { middle() }
        orbits.forEach { (id, orbit) ->
            key(id) {
                RadarCoin(orbit, coin, named, { place(orbit) - center }, seconds, searching) { onPeer(orbit.peer) }
            }
        }
    }
}

/** Spreads the coins evenly. The order depends only on the ids, so nobody jumps around. */
private fun CoroutineScope.arrange(peers: List<RadarPeer>, orbits: MutableMap<String, Orbit>) {
    val sorted = peers.sortedBy { it.id.hashCode() }
    sorted.forEachIndexed { index, peer ->
        val wanted = index * TURN / sorted.size - TURN * 0.2f
        val orbit = orbits.getOrPut(peer.id) { Orbit(wanted, peer) }
        orbit.peer = peer
        // The short way around.
        val turns = ((orbit.angle.value - wanted) / TURN).roundToInt()
        launch { orbit.angle.animateTo(wanted + turns * TURN, spring(0.8f, 30f)) }
        launch { orbit.distance.animateTo(peer.distance.coerceIn(0f, 1f), spring(0.9f, 20f)) }
        launch { orbit.presence.animateTo(1f, spring(0.55f, 90f)) }
    }
    val present = peers.mapTo(HashSet()) { it.id }
    orbits.filterKeys { it !in present }.forEach { (id, orbit) ->
        launch {
            orbit.presence.animateTo(0f, spring(1f, 120f))
            orbits.remove(id)
        }
    }
}

@Composable
private fun RadarCoin(
    orbit: Orbit, coin: Dp, named: Boolean, place: () -> Offset, seconds: FloatState, searching: Boolean,
    onClick: () -> Unit,
) {
    val peer = orbit.peer
    Column(
        Modifier
            .width(84.dp)
            // The coins never rest. Moving only the layer spares the layout, and screen readers with it.
            .graphicsLayer {
                val at = place()
                translationX = at.x
                translationY = at.y
                val presence = orbit.presence.value
                val lit = if (searching) sweepLight(orbit, seconds.floatValue) else 0f
                val scale = presence * (1 + 0.12f * lit)
                scaleX = scale
                scaleY = scale
                alpha = presence.coerceIn(0f, 1f) * (if (peer.halo == Halo.NONE) 0.55f else 1f)
            }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = peer.name },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Coin(peer.name, size = coin, halo = peer.halo)
            if (peer.locked) Badge(Icons.Lock, Modifier.align(Alignment.BottomEnd).offset(3.dp, 1.dp))
        }
        if (named) Text(
            peer.name,
            // Often the thread to this phone passes right behind the name.
            Modifier
                .height(NameHeight)
                .background(Palette.Obsidian.copy(alpha = 0.75f), CircleShape)
                .padding(horizontal = 7.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (peer.halo == Halo.NONE) Palette.Dust else Palette.Ivory,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

private val NameHeight = 18.dp
private const val SWEEP_SPEED = 0.95f
private const val PULSE_SECONDS = 1.1f

/** 1 when the beam of the radar has just passed. */
private fun sweepLight(orbit: Orbit, seconds: Float): Float {
    val beam = seconds * SWEEP_SPEED
    val behind = ((beam - orbit.angle.value - seconds * 0.035f) % TURN + TURN) % TURN
    return (1 - behind / 0.9f).coerceAtLeast(0f)
}

@Composable
private fun RadarDial(seconds: FloatState, searching: Boolean) {
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val radius = size.minDimension / 2
            val ring = meanderRing(center = size.center(), inner = radius * 0.93f, outer = radius * 0.99f)
            val line = 1.dp.toPx()
            val metal = Brush.linearGradient(
                0f to Palette.GoldLight.copy(alpha = 0.75f),
                0.5f to Palette.GoldDeep.copy(alpha = 0.5f),
                1f to Palette.Gold.copy(alpha = 0.7f),
            )
            val beam = Brush.sweepGradient(
                0f to Color.Transparent,
                0.72f to Color.Transparent,
                0.995f to Palette.Gold.copy(alpha = 0.30f),
                1f to Color.Transparent,
                center = size.center(),
            )
            val floor = Brush.radialGradient(
                0f to Palette.Smoke.copy(alpha = 0.9f),
                0.55f to Palette.Onyx.copy(alpha = 0.75f),
                1f to Palette.Obsidian.copy(alpha = 0.2f),
                center = size.center(),
                radius = radius,
            )
            onDrawBehind {
                drawCircle(floor, radius * 0.93f)
                for (step in 1..3) {
                    drawCircle(Palette.GoldDeep, radius * (0.2f + step * 0.22f), alpha = 0.32f, style = Stroke(line))
                }
                rotate(-seconds.floatValue * 2.2f) { drawMeanderRing(ring, metal, line) }
                if (searching) {
                    val angle = seconds.floatValue * SWEEP_SPEED
                    rotate(angle * 360f / TURN) {
                        drawCircle(beam, radius * 0.93f)
                        drawLine(
                            Brush.horizontalGradient(
                                0f to Color.Transparent,
                                1f to Palette.GoldLight.copy(alpha = 0.7f),
                                startX = center.x,
                                endX = center.x + radius,
                            ),
                            center,
                            center + Offset(radius * 0.93f, 0f),
                            line * 1.4f,
                        )
                    }
                }
            }
        },
    )
}

private fun Size.center() = Offset(width / 2, height / 2)

private fun DrawScope.drawThread(from: Offset, to: Offset, halo: Halo, presence: Float, time: Float) {
    if (halo == Halo.NONE) return
    val alpha = presence.coerceIn(0f, 1f)
    val bend = bend(from, to, time)
    val path = Path().apply {
        moveTo(from.x, from.y)
        quadraticTo(bend.x, bend.y, to.x, to.y)
    }
    if (halo == Halo.AROUND) {
        val dash = 5.dp.toPx()
        val effect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), -time * 14.dp.toPx() % (2 * dash))
        drawPath(path, Palette.Gold, alpha * 0.6f, Stroke(1.2.dp.toPx(), pathEffect = effect))
        return
    }
    drawPath(path, Palette.GoldDeep, alpha * 0.35f, Stroke(5.dp.toPx(), cap = StrokeCap.Round))
    drawPath(path, Palette.GoldLight, alpha * 0.9f, Stroke(1.4.dp.toPx(), cap = StrokeCap.Round))
    for (index in 0..2) {
        val t = (time * 0.32f + index / 3f) % 1f
        val glow = sin(t * TURN / 2)
        drawCircle(Palette.Glint, 1.9.dp.toPx() * glow, curve(from, bend, to, t), alpha = alpha * glow)
    }
}

/** Threads sway a little, like something that hangs in the air. */
private fun bend(from: Offset, to: Offset, time: Float): Offset {
    val along = to - from
    val sway = 0.10f + 0.04f * sin(time * 0.8f + to.x)
    return (from + to) / 2f + Offset(-along.y, along.x) * sway
}

/** A winged spark that flies from the first of the [stops] to the last one. */
private fun DrawScope.drawPulse(stops: List<Offset>, progress: Float) {
    val legs = stops.size - 1
    fun at(t: Float): Offset {
        val leg = (t * legs).toInt().coerceIn(0, legs - 1)
        val (from, to) = stops[leg] to stops[leg + 1]
        return curve(from, bend(from, to, 0f), to, t * legs - leg)
    }
    val t = easeInOut(progress)
    for (index in 12 downTo 0) {
        val share = 1 - index / 12f
        val behind = t - index * 0.022f
        if (behind < 0) continue
        drawCircle(goldTone(0.4f + 0.6f * share), (0.8f + 3.4f * share).dp.toPx(), at(behind), alpha = share)
    }
    val head = at(t)
    drawWing(head, 17.dp.toPx(), 1f, beat = progress * 30f, beatSize = 1.8f)
    drawWing(head, 17.dp.toPx(), 1f, beat = progress * 30f, beatSize = 1.8f, mirrored = true)
}
