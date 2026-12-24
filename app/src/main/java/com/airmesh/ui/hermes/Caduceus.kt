package com.airmesh.ui.hermes

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import com.airmesh.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** One moment of the staff of Hermes. Everything runs from 0 to 1 unless noted otherwise. */
@Immutable
data class CaduceusPose(
    /** How much of the rod is there, from the top down. */
    val rod: Float = 1f,
    /** How far the snakes have climbed. */
    val snakes: Float = 1f,
    /** How far the wings are spread. */
    val wings: Float = 1f,
    /** Phase of the wing beat in radians. The outer feathers follow the inner ones. */
    val beat: Float = 0f,
    /** Strength of the wing beat. */
    val beatSize: Float = 0f,
    /** Position of a band of light that moves across. Below 0 and above 1 there is none. */
    val glint: Float = -1f,
)

@Composable
fun Caduceus(pose: () -> CaduceusPose, modifier: Modifier = Modifier, glow: Float = 0f) {
    Canvas(modifier) { drawCaduceus(pose(), glow) }
}

/** Fills the drawing area with the staff. [glow] is the strength of the light around it. */
fun DrawScope.drawCaduceus(pose: CaduceusPose, glow: Float = 0f) {
    val scale = size.minDimension / BOX
    if (glow > 0f) {
        val center = Offset(size.width / 2, size.height / 2 - 30 * scale)
        val radius = size.minDimension * 0.72f
        drawCircle(
            Brush.radialGradient(
                0f to Palette.Gold.copy(alpha = 0.30f * glow),
                0.45f to Palette.GoldDeep.copy(alpha = 0.12f * glow),
                1f to Color.Transparent,
                center = center,
                radius = radius,
            ),
            radius,
            center,
        )
    }
    withTransform({
        translate((size.width - BOX * scale) / 2 + BOX / 2 * scale, (size.height - BOX * scale) / 2)
        scale(scale, scale, Offset.Zero)
    }) {
        val glinting = pose.glint in 0f..1f
        if (glinting) drawIntoCanvas { it.saveLayer(Bounds, Paint()) }
        val detailed = scale * BOX > DETAIL_FROM
        Snakes.draw(this, pose.snakes, Snakes.Part.BEHIND_ROD, detailed)
        drawRod(pose.rod)
        Snakes.draw(this, pose.snakes, Snakes.Part.BEFORE_ROD, detailed)
        drawWing(pose, detailed)
        scale(-1f, 1f, Offset.Zero) { drawWing(pose, detailed) }
        Snakes.draw(this, pose.snakes, Snakes.Part.OVER_WINGS, detailed)
        drawOrb(pose.rod)
        if (glinting) {
            val x = -BOX + pose.glint * 2 * BOX
            drawRect(
                Brush.linearGradient(
                    0f to Color.Transparent,
                    0.5f to Palette.Glint.copy(alpha = 0.85f),
                    1f to Color.Transparent,
                    start = Offset(x - 34, 60f),
                    end = Offset(x + 34, 100f),
                ),
                Bounds.topLeft,
                Bounds.size,
                blendMode = BlendMode.SrcAtop,
            )
            drawIntoCanvas { it.restore() }
        }
    }
}

// The drawing happens in a box of 240 x 240 with the rod in the middle at x = 0 and y pointing down.
private const val BOX = 240f
private const val DETAIL_FROM = 150f
private val Bounds = Rect(Offset(-BOX / 2, 0f), Size(BOX, BOX))

private const val ROD_TOP = 48f
private const val ROD_BOTTOM = 232f

private fun DrawScope.drawRod(progress: Float) {
    if (progress <= 0f) return
    val bottom = ROD_TOP + (ROD_BOTTOM - ROD_TOP) * progress
    val metal = Brush.horizontalGradient(
        0f to Palette.GoldShade,
        0.34f to Palette.Glint,
        0.55f to Palette.Gold,
        1f to Palette.GoldShade,
        startX = -5f,
        endX = 5f,
    )
    val narrow = 5f - 2.2f * progress
    drawPath(
        Path().apply {
            moveTo(-5f, ROD_TOP)
            lineTo(5f, ROD_TOP)
            lineTo(narrow, bottom)
            lineTo(-narrow, bottom)
            close()
        },
        metal,
    )
    if (progress > 0.96f) drawPearl(Offset(0f, ROD_BOTTOM), 4.6f)
}

private fun DrawScope.drawOrb(progress: Float) {
    val grown = (progress * 5).coerceAtMost(1f)
    if (grown <= 0f) return
    val metal = Brush.horizontalGradient(
        0f to Palette.GoldShade,
        0.35f to Palette.Glint,
        0.6f to Palette.Gold,
        1f to Palette.GoldShade,
        startX = -13f,
        endX = 13f,
    )
    drawOval(metal, Offset(-13f * grown, 46f), Size(26f * grown, 8f))
    drawOval(metal, Offset(-8.5f * grown, 53f), Size(17f * grown, 6f))
    drawPearl(Offset(0f, 33f), 14.5f * grown)
}

private fun DrawScope.drawPearl(center: Offset, radius: Float) = drawCircle(
    Brush.radialGradient(
        0f to Palette.Glint,
        0.28f to Palette.GoldLight,
        0.62f to Palette.Gold,
        0.88f to Palette.GoldDeep,
        1f to Palette.GoldShade,
        center = center - Offset(radius * 0.34f, radius * 0.38f),
        radius = radius * 1.45f,
    ),
    radius,
    center,
)

// Wings ----------------------------------------------------------------------------------------

/** A feather that grows to the right from its root. [order] is 0 next to the rod and 1 at the wing tip. */
private class Feather(
    val root: Offset,
    val angle: Float,
    val length: Float,
    width: Float,
    val order: Float,
    light: Float,
) {
    val shape = Path().apply {
        moveTo(0f, -width * 0.16f)
        cubicTo(length * 0.25f, -width * 0.52f, length * 0.72f, -width * 0.62f, length * 0.965f, -width * 0.16f)
        quadraticTo(length * 1.01f, width * 0.02f, length * 0.955f, width * 0.2f)
        cubicTo(length * 0.7f, width * 0.6f, length * 0.28f, width * 0.56f, 0f, width * 0.2f)
        close()
    }
    val spine = Path().apply {
        moveTo(length * 0.05f, 0f)
        quadraticTo(length * 0.5f, -width * 0.12f, length * 0.9f, -width * 0.02f)
    }
    val fill = Brush.linearGradient(
        0f to goldTone(light * 0.25f),
        0.45f to goldTone(0.25f + light * 0.35f),
        1f to goldTone(0.6f + light * 0.4f),
        start = Offset(0f, width * 0.5f),
        end = Offset(length, -width * 0.4f),
    )
}

private fun layer(
    count: Int, angles: ClosedFloatingPointRange<Float>, lengths: ClosedFloatingPointRange<Float>,
    width: Float, reach: Float, light: Float,
) = List(count) { index ->
    val order = index / (count - 1f)
    // The upper edge of the wing rises first and then reaches out.
    val root = Offset(5f + reach * order, 66f - 17f * sin(order * PI.toFloat() * 0.62f))
    val bend = order.toDouble().pow(0.85).toFloat()
    Feather(
        root = root,
        angle = angles.endInclusive + (angles.start - angles.endInclusive) * bend,
        length = lengths.start + (lengths.endInclusive - lengths.start) * order,
        width = width,
        order = order,
        light = light - 0.12f * (index % 2),
    )
}

/** Long flight feathers at the back, shorter ones on top of them. */
private val Wing: List<Feather> =
    layer(count = 10, angles = -21f..74f, lengths = 40f..86f, width = 15f, reach = 27f, light = 0.62f) +
        layer(count = 8, angles = -17f..66f, lengths = 26f..55f, width = 12.5f, reach = 26f, light = 0.82f) +
        layer(count = 6, angles = -13f..56f, lengths = 15f..31f, width = 10f, reach = 25f, light = 1f)

private val FeatherEdge = Stroke(width = 0.9f)
private val FeatherSpine = Stroke(width = 0.7f, cap = StrokeCap.Round)

private fun DrawScope.drawWing(pose: CaduceusPose, detailed: Boolean) =
    drawFeathers(pose.wings, pose.beat, pose.beatSize, detailed, alpha = 1f)

/**
 * A single wing that grows out of [root] to the right, or to the left when [mirrored].
 * [span] is its width when fully [spread].
 */
fun DrawScope.drawWing(
    root: Offset,
    span: Float,
    spread: Float,
    beat: Float = 0f,
    beatSize: Float = 0f,
    mirrored: Boolean = false,
    alpha: Float = 1f,
) {
    val scale = span / WING_SPAN
    withTransform({
        translate(root.x, root.y)
        scale(if (mirrored) -scale else scale, scale, Offset.Zero)
        translate(-WING_ROOT.x, -WING_ROOT.y)
    }) {
        drawFeathers(spread, beat, beatSize, detailed = span > 160f, alpha)
    }
}

private val WING_ROOT = Offset(5f, 62f)
private const val WING_SPAN = 108f

private fun DrawScope.drawFeathers(wings: Float, phase: Float, size: Float, detailed: Boolean, alpha: Float) {
    if (wings <= 0f) return
    for (feather in Wing) {
        val turn = (wings * 1.55f - 0.55f * feather.order).coerceIn(0f, 1f)
        if (turn <= 0f) continue
        val spread = overshoot(turn)
        val beat = sin(phase - feather.order * 0.8f) * size * (5f + 13f * feather.order)
        val angle = 86f + (feather.angle - 86f) * spread + beat
        withTransform({
            translate(feather.root.x, feather.root.y)
            rotate(angle, Offset.Zero)
            scale(0.4f + 0.6f * spread, 0.55f + 0.45f * spread, Offset.Zero)
        }) {
            val opacity = (turn * 5).coerceAtMost(1f) * alpha
            drawPath(feather.shape, feather.fill, opacity)
            drawPath(feather.shape, FeatherShadow, opacity, FeatherEdge)
            if (detailed) drawPath(feather.spine, Palette.GoldShade, opacity * 0.45f, FeatherSpine)
        }
    }
}

private val FeatherShadow = Color(0xFF2B1C08)

/** Goes a little too far before it settles, like something with weight. */
private fun overshoot(t: Float): Float {
    val s = 1.4f
    val u = t - 1
    return u * u * ((s + 1) * u + s) + 1
}

// Snakes ---------------------------------------------------------------------------------------

/**
 * Two bodies that wind around the rod like a double helix. Seen from the front, each turn passes
 * once before and once behind it, so every body is cut where it is furthest to the side.
 */
private object Snakes {
    enum class Part { BEHIND_ROD, BEFORE_ROD, OVER_WINGS }

    private class Layer(val path: Path, val fill: Brush, val alpha: Float = 1f, val style: DrawStyle = Fill)

    private const val SAMPLES = 200
    private const val TURN = 4.78f * PI.toFloat()

    /** From here on the body belongs to the neck and lies over the wings. */
    private const val NECK = (4.5f / 4.78f * SAMPLES).toInt()
    private val light = Offset(-0.62f, -0.78f)

    private val middle = Array(SAMPLES + 1) { point(it / SAMPLES.toFloat()) }
    private val normal = Array(SAMPLES + 1) {
        val a = middle[(it - 1).coerceAtLeast(0)]
        val b = middle[(it + 1).coerceAtMost(SAMPLES)]
        val length = hypot(b.x - a.x, b.y - a.y)
        Offset(-(b.y - a.y) / length, (b.x - a.x) / length)
    }
    private val halfWidth = FloatArray(SAMPLES + 1) {
        val u = it / SAMPLES.toFloat()
        1f + 4.7f * u.pow(0.6f) - 1.1f * ((u - 0.86f) / 0.14f).coerceIn(0f, 1f)
    }

    /** Fully grown snakes do not change any more, so they are put together only once. */
    private val grownUp = arrayOfNulls<List<Layer>>(Part.entries.size * 2)

    private fun reach(u: Float) = 5f + 33f * u.pow(0.95f)

    private fun point(u: Float) = Offset(reach(u) * sin(u * TURN), 224f - 140f * u.pow(0.93f))

    fun draw(scope: DrawScope, progress: Float, part: Part, detailed: Boolean) {
        if (progress <= 0f) return
        val layers = if (progress < 1f) {
            layers(progress, part, detailed)
        } else {
            val slot = part.ordinal * 2 + if (detailed) 1 else 0
            grownUp[slot] ?: layers(1f, part, detailed).also { grownUp[slot] = it }
        }
        for (layer in layers) scope.drawPath(layer.path, layer.fill, layer.alpha, layer.style)
        if (part == Part.OVER_WINGS) {
            for (side in Sides) scope.drawHead(end(progress), side, grown(progress))
        }
    }

    private fun end(progress: Float) = (progress * SAMPLES).roundToInt().coerceIn(2, SAMPLES)

    private fun grown(progress: Float) = (progress * 2.2f).coerceAtMost(1f)

    private fun partOf(index: Int, side: Float) = when {
        index >= NECK -> Part.OVER_WINGS
        cos(index / SAMPLES.toFloat() * TURN) * side < 0 -> Part.BEFORE_ROD
        else -> Part.BEHIND_ROD
    }

    private fun layers(progress: Float, wanted: Part, detailed: Boolean): List<Layer> = buildList {
        val end = end(progress)
        for (side in Sides) {
            var from = 0
            while (from < end) {
                val part = partOf(from, side)
                var to = from
                while (to < end && partOf(to, side) == part) to++
                if (part == wanted) addBody(from, to, side, part != Part.BEHIND_ROD, detailed, grown(progress))
                from = to
            }
        }
    }

    private fun MutableList<Layer>.addBody(from: Int, to: Int, side: Float, front: Boolean, detailed: Boolean, grown: Float) {
        // One sample more on each side, so that no gap opens between two pieces.
        val a = (from - 1).coerceAtLeast(0)
        val b = to.coerceAtMost(SAMPLES)
        val reach = reach((a + b) / 2f / SAMPLES)

        /** The front is lit. Where it bends around the rod it gets as dark as the back. */
        fun shade(back: Color, lit: Color): Brush = if (!front) SolidColor(back) else Brush.horizontalGradient(
            0f to back, 0.2f to lit, 0.8f to lit, 1f to back, startX = -reach, endX = reach,
        )
        fun strip(share: Float, shift: Float) = strip(a, b, side, share * grown, shift * grown)
        add(Layer(strip(1.16f, 0f), SolidColor(SnakeEdge)))
        add(Layer(strip(1f, 0f), shade(Palette.GoldShade, Palette.GoldDeep)))
        add(Layer(strip(0.74f, 0.2f), shade(Palette.GoldDeep, Palette.Gold)))
        add(Layer(strip(0.36f, 0.42f), shade(Palette.Gold, Palette.GoldLight)))
        if (detailed && front) {
            add(Layer(strip(0.12f, 0.5f), shade(Palette.Gold, Palette.Glint)))
            for (index in (a / 4 + 1) * 4..b step 4) {
                val visible = ((1 - abs(middle[index].x) / reach) * 5).coerceIn(0f, 1f)
                if (visible > 0f) add(Layer(scale(index, side, grown), ScaleInk, 0.42f * visible, ScaleStroke))
            }
        }
    }

    private fun strip(from: Int, to: Int, side: Float, share: Float, shift: Float) = Path().apply {
        for (index in from..to) edge(index, side, share, shift, 1f).let {
            if (index == from) moveTo(it.x, it.y) else lineTo(it.x, it.y)
        }
        for (index in to downTo from) edge(index, side, share, shift, -1f).let { lineTo(it.x, it.y) }
        close()
    }

    /** A point on the edge of the body. [shift] moves the strip towards the light. */
    private fun edge(index: Int, side: Float, share: Float, shift: Float, direction: Float): Offset {
        val n = normal[index]
        val towardsLight = (n.x * side * light.x + n.y * light.y) * shift
        val distance = halfWidth[index] * (direction * share + towardsLight)
        val at = middle[index] + n * distance
        return Offset(at.x * side, at.y)
    }

    private fun scale(index: Int, side: Float, grown: Float): Path {
        val a = edge(index, side, 0.86f * grown, 0f, 1f)
        val b = edge(index, side, 0.86f * grown, 0f, -1f)
        val ahead = edge((index + 2).coerceAtMost(SAMPLES), side, 0f, 0f, 0f)
        return Path().apply {
            moveTo(a.x, a.y)
            quadraticTo(ahead.x, ahead.y, b.x, b.y)
        }
    }

    private fun DrawScope.drawHead(index: Int, side: Float, grown: Float) {
        val at = middle[index]
        val n = normal[index]
        val degrees = atan2(-n.x, n.y) * 180f / PI.toFloat()
        scale(side, 1f, Offset.Zero) {
            withTransform({
                translate(at.x, at.y)
                rotate(degrees, Offset.Zero)
                scale(grown, grown, Offset.Zero)
            }) {
                drawPath(Tongue, Palette.Terracotta, style = Stroke(0.9f, cap = StrokeCap.Round))
                drawPath(Head, HeadFill)
                drawPath(Head, SnakeEdge, style = Stroke(1f))
                drawPath(Brow, Palette.Glint, alpha = 0.8f, style = Stroke(1.1f, cap = StrokeCap.Round))
                drawCircle(SnakeEdge, 1.55f, Offset(6.4f, 1.6f))
                drawCircle(Palette.Glint, 0.55f, Offset(6.9f, 1.1f))
            }
        }
    }

    // The head looks to the right, its forehead is below because the snakes face each other.
    private val Head = Path().apply {
        moveTo(-6f, -4.4f)
        cubicTo(-1f, -8.6f, 8f, -7.4f, 14.6f, -2f)
        quadraticTo(16.8f, 0.1f, 14.2f, 1.6f)
        cubicTo(8f, 7.6f, -1f, 8.4f, -6f, 4.4f)
        close()
    }
    private val HeadFill = Brush.linearGradient(
        0f to Palette.GoldDeep,
        0.5f to Palette.Gold,
        1f to Palette.GoldLight,
        start = Offset(0f, -8f),
        end = Offset(6f, 8f),
    )
    private val Brow = Path().apply {
        moveTo(0f, 5f)
        quadraticTo(6f, 5.2f, 11f, 2f)
    }
    private val Tongue = Path().apply {
        moveTo(14.5f, -0.6f)
        lineTo(19f, -1.2f)
        lineTo(22f, -3.4f)
        moveTo(19f, -1.2f)
        lineTo(22.6f, -0.4f)
    }
    private val SnakeEdge = Color(0xFF2B1C08)
    private val ScaleInk = SolidColor(Palette.GoldShade)
    private val ScaleStroke = Stroke(0.6f)
    private val Sides = floatArrayOf(1f, -1f)
}
