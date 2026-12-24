package com.airmesh.ui.hermes

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Gold dust that rises slowly and glitters. */
@Composable
fun GoldDust(modifier: Modifier = Modifier, grains: Int = 36) {
    val seconds = rememberSeconds()
    val dust = remember(grains) { Random(7).let { random -> List(grains) { Grain(random) } } }
    Canvas(modifier) {
        val time = seconds.floatValue
        for (grain in dust) {
            val height = size.height * 1.1f
            val y = height - (grain.y * height + time * grain.speed * 14.dp.toPx()) % height
            val x = grain.x * size.width + sin(time * grain.sway + grain.phase) * 10.dp.toPx()
            val glitter = 0.5f + 0.5f * sin(time * grain.glitter + grain.phase * 3)
            drawCircle(
                goldTone(0.55f + 0.45f * glitter),
                grain.size.dp.toPx(),
                Offset(x, y),
                alpha = (0.12f + 0.75f * glitter * glitter * glitter) * grain.strength,
            )
        }
    }
}

private class Grain(random: Random) {
    val x = random.nextFloat()
    val y = random.nextFloat()
    val size = 0.5f + random.nextFloat() * 1.1f
    val speed = 0.4f + random.nextFloat() * 1.2f
    val sway = 0.3f + random.nextFloat() * 0.7f
    val glitter = 0.8f + random.nextFloat() * 2.2f
    val phase = random.nextFloat() * TURN
    val strength = 0.5f + random.nextFloat() * 0.5f
}

/** Gold dust thrown out from [center]. [progress] runs from 0 to 1. */
fun DrawScope.drawBurst(sparks: List<Spark>, center: Offset, reach: Float, progress: Float) {
    if (progress <= 0f || progress >= 1f) return
    val flown = easeOut(progress)
    val fade = (1 - progress) * (1 - progress)
    for (spark in sparks) {
        val distance = reach * spark.reach * flown
        val at = center + Offset(
            cos(spark.angle) * distance,
            sin(spark.angle) * distance + reach * 0.35f * progress * progress,
        )
        drawCircle(goldTone(spark.tone), spark.size.dp.toPx() * (1 - 0.6f * progress), at, alpha = fade)
    }
}

class Spark(random: Random) {
    val angle = random.nextFloat() * TURN
    val reach = 0.25f + random.nextFloat() * 0.75f
    val size = 0.8f + random.nextFloat() * 1.7f
    val tone = 0.5f + random.nextFloat() * 0.5f
}

fun sparks(count: Int, seed: Int = 1): List<Spark> = Random(seed).let { random -> List(count) { Spark(random) } }
