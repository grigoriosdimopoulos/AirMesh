package com.airmesh.ui.hermes

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Lets something fly to its place on two wings, leaving gold dust behind. [progress] runs from 0
 * at the distance [fromX], [fromY] to 1 at the destination, where the wings fold away.
 */
fun Modifier.winged(progress: () -> Float, fromX: Dp, fromY: Dp, dust: List<Spark>): Modifier =
    graphicsLayer {
        val at = progress()
        if (at >= 1f) return@graphicsLayer
        val left = 1 - Glide.transform(at)
        translationX = fromX.toPx() * left
        // A little higher than the straight way, like a bird that lands from above.
        translationY = fromY.toPx() * left - sin(at * PI.toFloat()) * 18.dp.toPx()
        rotationZ = -sin(at * PI.toFloat()) * 2.5f
        val scale = 1 - 0.22f * left
        scaleX = scale
        scaleY = scale
        // A layer of its own would cut off the wings, which reach beyond the message.
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = (at * 5).coerceAtMost(1f)
    }.drawBehind {
        val at = progress()
        if (at >= 1f) return@drawBehind
        val spread = sin(at.stretch(0f, 0.92f) * PI.toFloat())
        val span = 46.dp.toPx()
        val height = (size.height * 0.45f).coerceAtMost(34.dp.toPx())
        drawWing(Offset(size.width - 4.dp.toPx(), height), span, spread, beat = at * 26f, beatSize = 1.6f)
        drawWing(Offset(4.dp.toPx(), height), span, spread, beat = at * 26f, beatSize = 1.6f, mirrored = true)
        for (spark in dust) {
            // Every grain falls off at its own moment and sinks.
            val age = (at - spark.reach * 0.6f) / 0.4f
            if (age !in 0f..1f) continue
            val x = size.width * (0.5f + 0.5f * sin(spark.angle * 3))
            val y = size.height + age * 34.dp.toPx() * spark.reach
            drawCircle(goldTone(spark.tone), spark.size.dp.toPx() * (1 - 0.5f * age), Offset(x, y), alpha = 1 - age)
        }
    }
