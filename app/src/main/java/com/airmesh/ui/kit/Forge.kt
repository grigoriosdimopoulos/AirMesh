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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Display
import com.airmesh.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

const val LAST_DROPS = 0.9f

/** A wheel of the machine. It sits next to the one with the number [drivenBy], in the direction [at] in degrees. */
private class Wheel(val teeth: Int, val drivenBy: Int, val at: Float, val spokes: Int, val tone: Float)

/** The first one is the large ring in the middle. All teeth have the same size, otherwise they would not mesh. */
private val Wheels = listOf(
    Wheel(teeth = 40, drivenBy = -1, at = 0f, spokes = 0, tone = 0.62f),
    Wheel(teeth = 15, drivenBy = 0, at = -152f, spokes = 4, tone = 0.40f),
    Wheel(teeth = 21, drivenBy = 0, at = -24f, spokes = 5, tone = 0.46f),
    Wheel(teeth = 12, drivenBy = 0, at = 74f, spokes = 3, tone = 0.38f),
    Wheel(teeth = 24, drivenBy = 0, at = 148f, spokes = 6, tone = 0.34f),
    Wheel(teeth = 11, drivenBy = 2, at = 44f, spokes = 3, tone = 0.30f),
    Wheel(teeth = 13, drivenBy = 4, at = -112f, spokes = 4, tone = 0.28f),
)

/**
 * The workshop where a password becomes a key: wheels turn, gold flows around the ring with the
 * [progress] from 0 to 1, and when it is [done] the [letter] of the new owner is struck into the coin.
 * The gold takes its time from [LAST_DROPS] on, because nobody knows how long that part will be.
 */
@Composable
fun Forge(progress: Float, done: Boolean, letter: String, modifier: Modifier = Modifier) {
    val touch = LocalTouch.current
    val seconds = rememberSeconds(!done)
    val pulse = rememberSeconds(done)
    val tilt = LocalTilt.current
    val flowing by animateFloatAsState(if (done) 1f else progress, if (progress < LAST_DROPS) spring(1f, 60f) else tween(3_600), label = "gold")
    val recoil = remember { Animatable(0f) }
    val strike = remember { Animatable(0f) }
    val dust = remember { sparks(80, seed = 13) }
    val measurer = rememberTextMeasurer()
    LaunchedEffect(done) {
        if (!done) return@LaunchedEffect strike.snapTo(0f)
        touch.thump()
        recoil.snapTo(0.055f)
        recoil.animateTo(0f, spring(0.18f, 210f))
    }
    LaunchedEffect(done) { if (done) strike.animateTo(1f, tween(1_300, easing = LinearEasing)) }
    Spacer(
        modifier.drawWithCache {
            // Leaves room for the glow, which would be cut off while the picture fades.
            val ring = min(size.width * 0.335f, size.height * 0.27f)
            val tooth = 2 * ring / Wheels[0].teeth
            val shapes = Wheels.map { wheelShape(it, tooth) }
            val places = places(tooth)
            val coin = ring * 0.60f
            val struck = measurer.measure(
                letter.ifEmpty { "?" }, TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = (coin * 0.98f).toSp()),
            )
            val middle = Offset(size.width / 2, size.height / 2)
            onDrawBehind {
                val time = seconds.floatValue
                val turn = time * 0.62f + flowing * 2.6f + recoil.value
                translate(middle.x, middle.y) {
                    drawHeat(ring, flowing)
                    val angles = angles(turn)
                    for (index in Wheels.indices.reversed()) {
                        withTransform({
                            translate(places[index].x, places[index].y)
                            rotate(angles[index] * 180f / PI.toFloat(), Offset.Zero)
                        }) { drawWheel(shapes[index], Wheels[index], tooth, angles[index]) }
                    }
                    drawChannel(ring * 0.83f, ring * 0.085f, flowing)
                    drawTeethSparks(places, tooth, time, done)
                    drawBlank(coin, flowing, strike.value, tilt.value, pulse.floatValue) {
                        drawStruck(struck, Offset.Zero, Metal.GOLD)
                    }
                    drawBurst(dust, Offset.Zero, ring * 2.1f, strike.value)
                }
            }
        },
    )
}

private fun Wheel.radius(tooth: Float) = teeth * tooth / 2

private fun places(tooth: Float): List<Offset> {
    val places = ArrayList<Offset>()
    for (wheel in Wheels) {
        if (wheel.drivenBy < 0) {
            places += Offset.Zero
            continue
        }
        val distance = Wheels[wheel.drivenBy].radius(tooth) + wheel.radius(tooth)
        val direction = wheel.at * PI.toFloat() / 180f
        places += places[wheel.drivenBy] + Offset(cos(direction), sin(direction)) * distance
    }
    return places
}

/** How far every wheel has turned when the first one is at [first]. A tooth always meets a gap. */
private fun angles(first: Float): List<Float> {
    val angles = ArrayList<Float>()
    for (wheel in Wheels) {
        if (wheel.drivenBy < 0) {
            angles += first
            continue
        }
        val direction = wheel.at * PI.toFloat() / 180f
        val driver = Wheels[wheel.drivenBy]
        val ratio = driver.teeth / wheel.teeth.toFloat()
        angles += direction + PI.toFloat() + PI.toFloat() / wheel.teeth - (angles[wheel.drivenBy] - direction) * ratio
    }
    return angles
}

/** A toothed wheel around the origin, with openings between its spokes. */
private fun wheelShape(wheel: Wheel, tooth: Float) = Path().apply {
    fillType = PathFillType.EvenOdd
    val pitch = wheel.radius(tooth)
    val outer = pitch + tooth * 0.42f
    val root = pitch - tooth * 0.52f
    val part = TURN / wheel.teeth
    for (index in 0 until wheel.teeth) {
        for ((shift, radius) in listOf(-0.30f to root, -0.17f to outer, 0.17f to outer, 0.30f to root)) {
            val angle = (index + shift) * part
            val at = Offset(cos(angle), sin(angle)) * radius
            if (index == 0 && shift == -0.30f) moveTo(at.x, at.y) else lineTo(at.x, at.y)
        }
    }
    close()
    if (wheel.spokes == 0) {
        addOval(Rect(Offset.Zero, pitch * 0.72f))
        return@apply
    }
    val inner = pitch * 0.30f
    val rim = pitch * 0.74f
    val open = 360f / wheel.spokes
    val spoke = 13f + 60f / wheel.teeth
    for (index in 0 until wheel.spokes) {
        val from = index * open + spoke / 2
        arcTo(Rect(Offset.Zero, rim), from, open - spoke, forceMoveTo = true)
        arcTo(Rect(Offset.Zero, inner), from + open - spoke, -(open - spoke), forceMoveTo = false)
        close()
    }
}

private fun DrawScope.drawWheel(shape: Path, wheel: Wheel, tooth: Float, angle: Float) {
    val radius = wheel.radius(tooth)
    // The light stays where it is while the wheel turns.
    val lit = Offset(cos(-angle - 2.2f), sin(-angle - 2.2f)) * radius
    val metal = Brush.linearGradient(
        0f to goldTone(wheel.tone + 0.26f), 0.5f to goldTone(wheel.tone), 1f to goldTone(wheel.tone - 0.24f), start = lit, end = -lit,
    )
    drawPath(shape, Palette.Night, alpha = 0.8f, style = Stroke(2.4.dp.toPx()))
    drawPath(shape, metal)
    drawPath(shape, goldTone(wheel.tone + 0.34f), alpha = 0.55f, style = Stroke(0.7.dp.toPx()))
    if (wheel.spokes > 0) {
        drawCircle(goldTone(wheel.tone - 0.28f), radius * 0.15f, Offset.Zero)
        drawCircle(goldTone(wheel.tone + 0.3f), radius * 0.08f, Offset.Zero)
    }
}

/** The glow of the fire below. */
private fun DrawScope.drawHeat(ring: Float, progress: Float) {
    val reach = ring * (1.6f + 0.25f * progress)
    drawCircle(
        Brush.radialGradient(
            0f to Color(0xFFE08A2E).copy(alpha = 0.18f + 0.24f * progress), 0.55f to Palette.GoldDeep.copy(alpha = 0.10f + 0.08f * progress),
            1f to Color.Transparent, center = Offset.Zero, radius = reach,
        ),
        reach, Offset.Zero,
    )
}

/** The channel in the large ring, which fills with molten gold. */
private fun DrawScope.drawChannel(radius: Float, width: Float, progress: Float) {
    val topLeft = Offset(-radius, -radius)
    val box = Size(2 * radius, 2 * radius)
    drawCircle(Palette.Night, radius, Offset.Zero, alpha = 0.92f, style = Stroke(width * 1.3f))
    drawCircle(Palette.GoldShade, radius + width * 0.68f, Offset.Zero, alpha = 0.8f, style = Stroke(0.7.dp.toPx()))
    drawCircle(Palette.GoldShade, radius - width * 0.68f, Offset.Zero, alpha = 0.8f, style = Stroke(0.7.dp.toPx()))
    if (progress <= 0.004f) return
    val sweep = 360f * progress.coerceIn(0f, 1f)
    rotate(-90f, Offset.Zero) {
        val molten = Brush.sweepGradient(
            0f to Color(0xFFC9731F), (progress * 0.6f).coerceIn(0.01f, 0.98f) to Palette.Gold, progress.coerceIn(0.02f, 0.99f) to Palette.Glint, 1f to Palette.Glint,
            center = Offset.Zero,
        )
        drawArc(Color(0xFFE08A2E), 0f, sweep, false, topLeft, box, alpha = 0.28f, style = Stroke(width * 2.3f, cap = StrokeCap.Round))
        drawArc(molten, 0f, sweep, false, topLeft, box, style = Stroke(width, cap = StrokeCap.Round))
        drawArc(Palette.Glint, 0f, sweep, false, topLeft, box, alpha = 0.55f, style = Stroke(width * 0.25f, cap = StrokeCap.Round))
        if (progress < 0.996f) {
            val end = sweep * PI.toFloat() / 180f
            val head = Offset(cos(end), sin(end)) * radius
            val glow = width * 2.6f
            drawCircle(Brush.radialGradient(listOf(Palette.Glint, Palette.GoldLight.copy(alpha = 0.4f), Color.Transparent), head, glow), glow, head)
        }
    }
}

/** Where wheels touch, sparks fly off now and then. */
private fun DrawScope.drawTeethSparks(places: List<Offset>, tooth: Float, time: Float, done: Boolean) {
    if (done) return
    for (index in 1..4) {
        val round = 0.72f + 0.17f * index
        val turns = time / round + index * 0.37f
        val at = turns - floor(turns)
        val random = Random(floor(turns).toInt() * 97 + index)
        if (random.nextFloat() < 0.35f) continue
        val wheel = Wheels[index]
        val direction = (places[index] - places[wheel.drivenBy]).let { it / it.getDistance() }
        val contact = places[wheel.drivenBy] + direction * Wheels[wheel.drivenBy].radius(tooth)
        repeat(9) {
            val angle = random.nextFloat() * TURN
            val reach = tooth * (2f + 5f * random.nextFloat()) * easeOut(at)
            val place = contact + Offset(cos(angle) * reach, sin(angle) * reach + tooth * 3.4f * at * at)
            drawCircle(goldTone(0.7f + 0.3f * random.nextFloat()), (0.6f + random.nextFloat()).dp.toPx() * (1 - 0.5f * at), place, alpha = (1 - at) * (1 - at))
        }
    }
}

/** The coin in the making: dark at first, glowing soon, and gold with a letter in the end. */
private fun DrawScope.drawBlank(radius: Float, heat: Float, strike: Float, tilt: Offset, time: Float, letter: DrawScope.() -> Unit) {
    val hit = strike.stretch(0f, 0.16f)
    val out = strike.stretch(0.10f, 0.62f)
    val swing = if (strike > 0f) 1f - 0.12f * sin(hit * PI.toFloat()) + 0.06f * easeOut(out) else 1f
    withTransform({ scale(swing, swing, Offset.Zero) }) {
        val wings = easeOut(out)
        if (wings > 0f) for (mirrored in listOf(false, true)) {
            val root = Offset(radius * 0.62f * (if (mirrored) -1 else 1), 0f)
            drawWing(root, radius * 1.55f, wings, time * 2.4f + strike * 20f, 0.25f + 1.2f * (1 - strike), mirrored)
        }
        drawCoin(Offset.Zero, radius, Metal.GOLD, tilt)
        val cold = lerp(Color(0xFF1B130A), Color(0xFFD9691E), heat.stretch(0.1f, 0.85f))
        val left = 1 - out
        if (left > 0f) {
            drawCircle(cold, radius, Offset.Zero, alpha = (0.86f - 0.42f * heat) * left)
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFFFE2A6).copy(alpha = 0.85f * heat * heat), Color(0xFFE8842A).copy(alpha = 0.5f * heat), Color.Transparent),
                    Offset.Zero, radius * 1.05f,
                ),
                radius, Offset.Zero, alpha = left,
            )
        }
        if (strike > 0.05f) letter()
        if (strike in 0.001f..0.999f) drawCircle(Palette.Glint, radius * (1 + 0.7f * easeOut(strike)), Offset.Zero, alpha = 0.7f * (1 - strike), style = Stroke(2.dp.toPx()))
    }
}
