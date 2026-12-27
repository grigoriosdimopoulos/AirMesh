package com.airmesh.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.airmesh.ui.theme.Body
import com.airmesh.ui.theme.Display
import com.airmesh.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val CardShape = RoundedCornerShape(24.dp)
private const val CARD_RATIO = 1.62f

/** Groups of digits in a public key. */
const val KEY_GROUPS = 5

/**
 * A public key on a card of black marble. The golden veins grow out of the key, so no two cards look
 * the same. [struck] tells how many groups of the key are already struck into it, up to [KEY_GROUPS].
 * A tap turns the card over, where [back] is written.
 */
@Composable
fun KeyCard(
    name: String, key: String, label: String, back: String,
    modifier: Modifier = Modifier, struck: () -> Float = { KEY_GROUPS.toFloat() },
) {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val seconds = rememberSeconds()
    var side by rememberSaveable { mutableIntStateOf(0) }
    val turned = remember { Animatable(side * 180f) }
    LaunchedEffect(side) {
        if (turned.value == side * 180f) return@LaunchedEffect
        turned.animateTo(side * 180f, spring(0.62f, 55f))
        touch.tick()
    }
    fun angle() = turned.value + tilt.value.x * 9f + sin(seconds.floatValue * 0.7f) * 1.6f
    val front by remember { derivedStateOf { cos(turned.value * PI.toFloat() / 180f) >= 0f } }
    Box(modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(CARD_RATIO)) {
        Canvas(Modifier.fillMaxSize()) { drawGlow(abs(cos(angle() * PI.toFloat() / 180f))) }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationY = angle()
                    rotationX = -tilt.value.y * 7f + sin(seconds.floatValue * 0.9f) * 1.1f
                    // Comes closer while it turns.
                    val lift = abs(sin(turned.value * PI.toFloat() / 180f))
                    scaleX = 1 - 0.06f * lift
                    scaleY = scaleX
                    cameraDistance = 15f
                }
                .clip(CardShape)
                .clickable(remember { MutableInteractionSource() }, indication = null) {
                    touch.tick()
                    side++
                },
        ) {
            if (front) Front(name, key, label, struck) { seconds.floatValue } else Back(key, back) { seconds.floatValue }
            Spacer(Modifier.fillMaxSize().goldFrame(CardShape, 1.5f))
        }
    }
}

private fun DrawScope.drawGlow(width: Float) {
    val at = Offset(center.x, size.height * 0.98f)
    withTransform({ scale(1f, 0.16f, at) }) {
        val reach = size.width * (0.2f + 0.36f * width)
        drawCircle(
            Brush.radialGradient(
                listOf(Palette.Gold.copy(alpha = 0.42f), Color.Transparent), center = at, radius = reach,
            ),
            reach, at,
        )
    }
}

@Composable
private fun Front(name: String, key: String, label: String, struck: () -> Float, seconds: () -> Float) {
    val measurer = rememberTextMeasurer()
    val tilt = LocalTilt.current
    val sparks = remember { List(KEY_GROUPS) { sparks(18, seed = 40 + it) } }
    Spacer(
        Modifier
            .fillMaxSize()
            .semantics(mergeDescendants = true) { contentDescription = "$label, $name: $key" }
            .drawWithCache {
                val marble = marble(key)
                val face = CardFace(this, measurer, name, key, label)
                onDrawBehind {
                    drawLayer(marble)
                    val light = tilt.value + Offset(sin(seconds() * 0.7f) * 0.18f, 0f)
                    face.draw(this, struck(), sparks, light)
                    drawSheen(light.x, seconds())
                }
            },
    )
}

/** Everything that is struck into the front, measured once. */
private class CardFace(scope: CacheDrawScope, measurer: TextMeasurer, name: String, key: String, label: String) {
    private val size = scope.size
    private val unit = size.width / 330f
    private val margin = 22f * unit
    private val digits: List<TextLayoutResult>
    private val gap: Float
    private val owner: TextLayoutResult
    private val brand: TextLayoutResult
    private val caption: TextLayoutResult

    init {
        with(scope) {
            fun style(size: Float) = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = size.toSp())
            val groups = key.split(' ')
            // As large as the card allows. A gap is about as wide as a digit.
            val trial = groups.map { measurer.measure(it, style(100f)).size.width / 100f }
            val height = minOf(((size.width - 2 * margin) / (trial.sum() + 0.52f * (groups.size - 1))), 30f * unit)
            digits = groups.map { measurer.measure(it, style(height), softWrap = false, maxLines = 1) }
            gap = (size.width - 2 * margin - digits.sumOf { it.size.width }) / (groups.size - 1).coerceAtLeast(1)
            fun small(height: Float, spacing: Float) = TextStyle(
                fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = (height * unit).toSp(), letterSpacing = spacing.em,
            )
            owner = measurer.measure(
                name.capitals(), small(14.5f, 0.12f), TextOverflow.Ellipsis, softWrap = false, maxLines = 1,
                constraints = Constraints(maxWidth = (size.width - 2 * margin - 58 * unit).toInt().coerceAtLeast(1)),
            )
            brand = measurer.measure("AIRMESH", style(15f * unit).copy(letterSpacing = 0.16.em))
            caption = measurer.measure(label.capitals(), small(8.2f, 0.18f), softWrap = false, maxLines = 1)
        }
    }

    fun draw(scope: DrawScope, struck: Float, sparks: List<List<Spark>>, tilt: Offset) = with(scope) {
        val gold = goldBrush(size, tilt)
        val emblem = 37f * unit
        withTransform({ inset(margin - 6 * unit, margin - 6 * unit, size.width - margin - emblem + 6 * unit, size.height - margin - emblem + 6 * unit) }) {
            drawCaduceus(CaduceusPose())
        }
        drawText(brand, gold, Offset(margin + emblem - 1 * unit, margin + emblem / 2 - 6 * unit - brand.size.height / 2f))
        drawWaves(Offset(size.width - margin - 13 * unit, margin + emblem / 2 - 6 * unit), unit)

        val middle = size.height * 0.56f
        // The veins must not get in the way of the digits.
        val band = digits.first().size.height * 1.15f
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, 0.3f to Palette.Night.copy(alpha = 0.62f), 0.7f to Palette.Night.copy(alpha = 0.62f), 1f to Color.Transparent,
                startY = middle - band, endY = middle + band,
            ),
            Offset(0f, middle - band), Size(size.width, 2 * band),
        )
        var x = margin
        digits.forEachIndexed { index, group ->
            val at = Offset(x, middle - group.size.height / 2f)
            drawGroup(group, at, (struck - index).coerceIn(0f, 1f), sparks[index % sparks.size], gold, unit)
            x += group.size.width + gap
        }
        drawText(caption, Palette.Dust, Offset(margin, middle - digits.first().size.height / 2f - caption.size.height - 1 * unit))
        val done = (struck / KEY_GROUPS).coerceIn(0f, 1f)
        drawText(owner, Palette.Ivory, Offset(margin, size.height - margin - owner.size.height * 0.86f), alpha = 0.35f + 0.6f * done)
        val coin = 17f * unit
        drawCoin(Offset(size.width - margin - coin + 3 * unit, size.height - margin - coin + 3 * unit), coin, Metal.GOLD, tilt)
        val wing = Offset(size.width - margin - coin + 3 * unit, size.height - margin - coin + 3 * unit)
        drawWing(wing - Offset(coin * 0.4f, -coin * 0.12f), coin * 0.98f, 1f)
    }

    /** Struck in with force: it comes down large and leaves sparks and a glow that fades. */
    private fun DrawScope.drawGroup(
        group: TextLayoutResult, at: Offset, progress: Float, sparks: List<Spark>, gold: Brush, unit: Float,
    ) {
        val middle = at + Offset(group.size.width / 2f, group.size.height / 2f)
        if (progress <= 0f) {
            drawText(group, Palette.Night, at, alpha = 0.35f)
            return
        }
        val down = easeOut((progress * 2.4f).coerceAtMost(1f))
        withTransform({ scale(1 + 1.1f * (1 - down), 1 + 1.1f * (1 - down), middle) }) {
            val alpha = (progress * 5f).coerceAtMost(1f)
            drawText(group, Color.Black, at + Offset(0.9f * unit, 1.5f * unit), alpha = 0.75f * alpha)
            drawText(group, Palette.Glint, at - Offset(0.4f * unit, 0.6f * unit), alpha = 0.5f * alpha)
            drawText(group, gold, at, alpha)
            // Still hot.
            if (progress < 1f) drawText(group, Palette.Glint, at, alpha = (1 - progress) * alpha)
        }
        if (progress < 1f) {
            val reach = group.size.width * 1.1f
            drawCircle(
                Brush.radialGradient(
                    listOf(Palette.Glint.copy(alpha = 0.55f * (1 - progress)), Color.Transparent), center = middle, radius = reach,
                ),
                reach, middle,
            )
            drawBurst(sparks, middle, group.size.width * 1.25f, progress)
        }
    }

    /** Like the sign for paying without contact: messages go through the air. */
    private fun DrawScope.drawWaves(at: Offset, unit: Float) {
        for (wave in 0..2) {
            val radius = (5f + 5.2f * wave) * unit
            drawArc(
                Palette.Gold, -42f, 84f, false, at - Offset(radius + 5 * unit, radius), Size(2 * radius, 2 * radius),
                alpha = 0.9f - 0.18f * wave, style = Stroke(1.7f * unit, cap = StrokeCap.Round),
            )
        }
    }
}

/** A reflection that moves with the phone, and one that passes by itself every few seconds. */
private fun DrawScope.drawSheen(tilt: Float, time: Float) {
    fun band(x: Float, width: Float, strength: Float) = drawRect(
        Brush.linearGradient(
            0f to Color.Transparent,
            0.5f to Palette.Glint.copy(alpha = strength),
            1f to Color.Transparent,
            start = Offset(x - width, 0f),
            end = Offset(x + width, width * 0.8f),
        ),
    )
    band(size.width * (0.62f + 0.75f * tilt), size.width * 0.26f, 0.10f)
    val pass = (time % 7f - 2f) / 1.3f
    if (pass in 0f..1f) band(size.width * mix(-0.4f, 1.4f, easeInOut(pass)), size.width * 0.16f, 0.20f)
}

@Composable
private fun Back(key: String, text: String, seconds: () -> Float) {
    val tilt = LocalTilt.current
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // Seen from behind it would be the wrong way round.
            .graphicsLayer { rotationY = 180f }
            .drawWithCache {
                val marble = marble(key.reversed())
                onDrawBehind {
                    drawLayer(marble)
                    val side = size.height * 1.05f
                    withTransform({ inset(center.x - side / 2, center.y - side / 2, center.x - side / 2, center.y - side / 2) }) {
                        drawCaduceus(CaduceusPose(wings = 0.97f + 0.03f * sin(seconds() * 1.3f)))
                    }
                    drawRect(Palette.Night, alpha = 0.72f)
                    drawSheen(-tilt.value.x, seconds())
                }
            }
            .padding(horizontal = 26.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Ivory,
            textAlign = TextAlign.Center,
            maxLines = 9,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Black marble with golden veins that depend on [key]. Drawn once and kept as a picture. */
private fun CacheDrawScope.marble(key: String): GraphicsLayer = obtainGraphicsLayer().apply {
    compositingStrategy = CompositingStrategy.Offscreen
    record { drawMarble(Random(key.hashCode())) }
}

private fun DrawScope.drawMarble(random: Random) {
    drawRect(
        Brush.linearGradient(
            0f to Color(0xFF211C13), 0.45f to Color(0xFF0E0C09), 1f to Color(0xFF1C160D),
            start = Offset.Zero, end = Offset(size.width, size.height),
        ),
    )
    repeat(9) {
        val at = Offset(random.nextFloat() * size.width, random.nextFloat() * size.height)
        val reach = size.height * (0.25f + random.nextFloat() * 0.5f)
        val cloud = if (random.nextFloat() < 0.6f) Color(0xFF3A3120) else Color(0xFF050403)
        drawCircle(Brush.radialGradient(listOf(cloud.copy(alpha = 0.42f), Color.Transparent), at, reach), reach, at)
    }
    // Fine cracks first, then the veins proper.
    repeat(7) { drawVein(random, strength = 0.32f, branches = 0) }
    repeat(3) { drawVein(random, strength = 1f, branches = 2) }
}

/** A line that wanders through the stone, now thick, now thin. */
private fun DrawScope.drawVein(random: Random, strength: Float, branches: Int, from: Offset? = null, heading: Float? = null) {
    val steps = if (from == null) 46 else 18
    val stride = size.width * 1.25f / 46
    var angle = heading ?: ((if (random.nextBoolean()) 0.42f else -0.42f) + (random.nextFloat() - 0.5f) * 0.7f)
    var at = from ?: Offset(-size.width * 0.06f, size.height * random.nextFloat())
    var width = random.nextFloat()
    val bias = angle
    repeat(steps) { step ->
        angle += (random.nextFloat() - 0.5f) * 0.95f + (bias - angle) * 0.22f
        width = (width + (random.nextFloat() - 0.5f) * 0.6f).coerceIn(0.05f, 1f)
        val next = at + Offset(cos(angle), sin(angle)) * stride
        val fade = if (from == null) 1f else 1 - step / steps.toFloat()
        val unit = 1.dp.toPx() * strength * fade
        drawLine(Palette.GoldDeep, at, next, (4f + 5f * width) * unit, StrokeCap.Round, alpha = 0.10f * strength * fade)
        drawLine(Palette.Gold, at, next, (1f + 1.7f * width) * unit, StrokeCap.Round, alpha = 0.24f * strength * fade)
        drawLine(
            goldTone(0.45f + 0.5f * width), at, next, (0.35f + 0.85f * width) * unit, StrokeCap.Round,
            alpha = (0.35f + 0.55f * width) * strength * fade,
        )
        at = next
        if (branches > 0 && random.nextFloat() < 0.09f) {
            drawVein(random, strength * 0.6f, branches - 1, at, angle + (if (random.nextBoolean()) 0.8f else -0.8f))
        }
    }
}
