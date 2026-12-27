package com.airmesh.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.launch
import kotlin.math.sin

/** Where the emblem and the name belong once the intro is over, so that they can fly there. */
class Landing {
    var emblem by mutableStateOf<Rect?>(null)
        private set
    var name by mutableStateOf<Rect?>(null)
        private set

    fun Modifier.emblemPlace() = onGloballyPositioned { emblem = it.boundsInRoot() }
    fun Modifier.namePlace() = onGloballyPositioned { name = it.boundsInRoot() }
}

/** The moments of the intro in milliseconds. */
private class Script(
    val comet: ClosedFloatingPointRange<Float>,
    val rod: ClosedFloatingPointRange<Float>,
    val snakes: ClosedFloatingPointRange<Float>,
    val wings: ClosedFloatingPointRange<Float>,
    /** Feathers fall from the wings and become the name of the app. */
    val feathers: ClosedFloatingPointRange<Float>,
    val name: ClosedFloatingPointRange<Float>,
    val glint: ClosedFloatingPointRange<Float>,
    val land: ClosedFloatingPointRange<Float>,
)

private val Past = -2f..-1f

private val FirstTime = Script(
    comet = 0f..460f,
    rod = 430f..860f,
    snakes = 640f..1450f,
    wings = 1150f..1850f,
    feathers = 1480f..2900f,
    name = Past,
    glint = 2760f..3380f,
    land = 3260f..3860f,
)

/** Nobody wants to wait for the whole story every day. */
private val EveryDay = Script(
    comet = Past,
    rod = Past,
    snakes = Past,
    wings = 0f..620f,
    feathers = Past,
    name = 40f..430f,
    glint = 330f..860f,
    land = 760f..1200f,
)

private fun Float.within(range: ClosedFloatingPointRange<Float>) = stretch(range.start, range.endInclusive)

/**
 * The messenger arrives: a spark flies in and strikes, the staff grows out of it, the snakes climb,
 * the wings open and the feathers they lose become the name of the app. Then everything flies to its
 * place on the screen below, which starts to show at [onLanding] and takes the touches from then on.
 * Before that a tap skips ahead.
 */
@Composable
fun Intro(firstTime: Boolean, landing: Landing, onLanding: () -> Unit, onEnd: () -> Unit) {
    val script = if (firstTime) FirstTime else EveryDay
    val time = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val glyphs = rememberWordMark(46.dp)
    val sparks = remember { sparks(70) }
    val touch = LocalTouch.current
    val currentOnLanding by rememberUpdatedState(onLanding)
    val currentOnEnd by rememberUpdatedState(onEnd)

    suspend fun play() {
        val total = script.land.endInclusive
        time.animateTo(total, tween((total - time.value).toInt(), easing = LinearEasing))
        currentOnEnd()
    }
    LaunchedEffect(Unit) { play() }
    LaunchedEffect(Unit) {
        // Moments that can be felt.
        val moments = ArrayDeque<Pair<Float, () -> Unit>>()
        if (script.rod !== Past) moments += script.rod.start to { touch.thump() }
        moments += script.wings.start + 80f to { touch.flutter() }
        moments += script.land.start to { currentOnLanding() }
        snapshotFlow { time.value }.collect { now ->
            while (moments.isNotEmpty() && now >= moments.first().first) moments.removeFirst().second()
        }
    }

    val landed by remember { derivedStateOf { time.value >= script.land.start } }
    val skipping = Modifier.pointerInput(script) {
        detectTapGestures {
            scope.launch {
                time.snapTo(maxOf(time.value, script.land.start))
                play()
            }
        }
    }
    Canvas(Modifier.fillMaxSize().then(if (landed) Modifier else skipping)) {
        drawIntro(time.value, script, glyphs, sparks, landing)
    }
}

private fun DrawScope.drawIntro(
    now: Float, script: Script, glyphs: WordMarkGlyphs, sparks: List<Spark>, landing: Landing,
) {
    val landed = easeInOut(now.within(script.land))
    drawRect(Palette.Night, alpha = 1 - now.within(script.land).stretch(0.25f, 0.95f))

    val side = minOf(size.width * 0.66f, 300.dp.toPx())
    val stage = Rect(Offset((size.width - side) / 2, size.height * 0.4f - side / 2), Size(side, side))
    val nameScale = minOf(1f, size.width * 0.82f / glyphs.width)
    val nameHeight = glyphs.height * nameScale
    val nameWidth = glyphs.width * nameScale
    val nameStage = Rect(
        Offset((size.width - nameWidth) / 2, stage.bottom + 30.dp.toPx()),
        Size(nameWidth, nameHeight),
    )
    // The orb at the top of the staff, which is where the spark strikes.
    val orb = Offset(stage.center.x, stage.top + side * 33f / 240f)

    drawComet(now.within(script.comet), orb)
    val flash = now.stretch(script.comet.endInclusive - 40f, script.comet.endInclusive + 620f)
    if (flash in 0.001f..0.999f && script.comet !== Past) {
        val radius = easeOut(flash) * size.width * 0.75f
        drawCircle(
            Brush.radialGradient(
                0f to Palette.Glint.copy(alpha = 0.55f * (1 - flash)),
                0.4f to Palette.Gold.copy(alpha = 0.22f * (1 - flash)),
                1f to Color.Transparent,
                center = orb,
                radius = radius.coerceAtLeast(1f),
            ),
            radius,
            orb,
        )
        drawCircle(Palette.GoldLight, radius * 0.8f, orb, alpha = 0.6f * (1 - flash), style = Stroke(1.5.dp.toPx()))
    }
    drawBurst(sparks, orb + Offset(0f, side * 0.12f), side * 0.95f, now.stretch(script.wings.start + 60f, script.wings.endInclusive + 500f))

    val wings = now.within(script.wings)
    val glint = now.within(script.glint)
    val pose = CaduceusPose(
        rod = easeOut(now.within(script.rod)),
        snakes = easeInOut(now.within(script.snakes)),
        wings = wings,
        beat = now / 85f,
        beatSize = 0.75f * sin(now.stretch(script.wings.start + 250f, script.wings.endInclusive + 550f) * TURN / 2),
        glint = if (glint in 0.001f..0.999f) glint else -1f,
    )
    drawAt(lerp(stage, landing.emblem ?: stage, landed), fade(landing.emblem, landed)) {
        drawCaduceus(pose, glow = wings * (1 - landed))
    }
    val falling = now.within(script.feathers)
    if (falling < 1f) {
        val tips = Offset(side * 0.3f, -side * 0.18f)
        withTransform({
            translate(nameStage.center.x, nameStage.center.y)
            scale(nameScale, nameScale, Offset.Zero)
        }) {
            val root = (stage.center - nameStage.center) / nameScale
            glyphs.drawFalling(this, Offset.Zero, root + Offset(-tips.x, tips.y) / nameScale to root + tips / nameScale, falling)
        }
        return
    }
    val bounds = lerp(nameStage, landing.name ?: nameStage, landed)
    if (fade(landing.name, landed) > 0f) {
        drawWordMark(glyphs, bounds, now.within(script.name) * fade(landing.name, landed), if (glint in 0.001f..0.999f) glint else -1f)
    }
}

/** Without a place to land, things simply fade away. */
private fun fade(place: Rect?, landed: Float) = if (place != null) 1f else 1 - landed

private fun DrawScope.drawAt(bounds: Rect, alpha: Float, draw: DrawScope.() -> Unit) {
    if (alpha <= 0f) return
    withTransform({ inset(bounds.left, bounds.top, size.width - bounds.right, size.height - bounds.bottom) }) { draw() }
}

private fun DrawScope.drawComet(progress: Float, target: Offset) {
    if (progress <= 0f || progress >= 1f) return
    val start = Offset(-size.width * 0.12f, size.height * 0.98f)
    val bend = Offset(size.width * 0.02f, size.height * 0.12f)
    val at = progress * progress * (3 - 2 * progress)
    val tail = 34
    for (index in tail downTo 0) {
        val share = 1 - index / tail.toFloat()
        val t = at - index * 0.013f
        if (t < 0f) continue
        val position = curve(start, bend, target, t) + Offset(0f, sin(t * 26f + index) * 2.dp.toPx() * (1 - share))
        drawCircle(goldTone(0.3f + 0.7f * share), (0.6f + 3.6f * share).dp.toPx(), position, alpha = share * share)
    }
    val head = curve(start, bend, target, at)
    val glow = 38.dp.toPx()
    drawCircle(
        Brush.radialGradient(
            0f to Palette.Glint,
            0.18f to Palette.GoldLight.copy(alpha = 0.55f),
            1f to Color.Transparent,
            center = head,
            radius = glow,
        ),
        glow,
        head,
    )
    // A small pair of wings beats next to the spark.
    val beat = progress * 34f
    drawWing(head, 30.dp.toPx(), spread = 0.9f, beat = beat, beatSize = 1.8f)
    drawWing(head, 30.dp.toPx(), spread = 0.9f, beat = beat, beatSize = 1.8f, mirrored = true)
}
