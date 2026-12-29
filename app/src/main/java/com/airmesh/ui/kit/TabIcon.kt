package com.airmesh.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import com.airmesh.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The signs of the tabs. Each has something in it that moves. */
enum class TabSign { CHATS, RADAR, AGENTS, STATS, SETTINGS }

/** Comes to life for a moment whenever it is [selected]. [nearness] runs from 0 to 1 as its page comes in. */
@Composable
fun TabIcon(sign: TabSign, selected: Boolean, nearness: () -> Float, modifier: Modifier = Modifier) {
    val calm = LocalCalm.current
    val play = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (!selected || calm) return@LaunchedEffect play.snapTo(1f)
        play.snapTo(0f)
        play.animateTo(1f, tween(1_050, easing = LinearEasing))
    }
    Spacer(
        modifier.drawBehind {
            val near = nearness()
            val scale = size.minDimension / 24f * (0.92f + 0.14f * near)
            withTransform({
                translate(center.x, center.y)
                scale(scale, scale, Offset.Zero)
            }) { drawSign(sign, lerp(Palette.Dust, Palette.GoldLight, near), near, play.value) }
        },
    )
}

private val Line = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.drawSign(sign: TabSign, color: Color, near: Float, play: Float) = when (sign) {
    TabSign.CHATS -> {
        drawPath(Bubble, color, style = Line)
        for (dot in 0..2) {
            val jump = sin(play.stretch(0.08f + dot * 0.14f, 0.5f + dot * 0.14f) * PI.toFloat())
            drawCircle(color, 1.15f * near + 0.001f, Offset((dot - 1) * 3.7f + 0.35f, -0.3f - 3.1f * jump), alpha = near)
        }
    }
    TabSign.RADAR -> {
        drawCircle(color, 9.6f, Offset.Zero, style = Line)
        drawCircle(color, 5.2f, Offset.Zero, style = Line, alpha = 0.75f)
        val turn = -45f + 360f * easeInOut(play)
        rotate(turn, Offset.Zero) {
            if (near > 0f) drawArc(
                Brush.sweepGradient(0f to Color.Transparent, 0.70f to Color.Transparent, 1f to color.copy(alpha = 0.55f * near), center = Offset.Zero),
                -110f, 110f, true, Offset(-9.6f, -9.6f), Size(19.2f, 19.2f),
            )
            drawLine(color, Offset.Zero, Offset(9.4f, 0f), 1.6f, StrokeCap.Round)
        }
        drawCircle(color, 1.5f, Offset.Zero)
    }
    TabSign.AGENTS -> {
        // A mind in the middle and three around it, which go round once when their tab is chosen.
        drawCircle(color, 3.3f, Offset.Zero, style = Line)
        if (near > 0f) drawCircle(color, 1.25f * near, Offset.Zero, alpha = near)
        rotate(-120f * (1 - easeOut(play)), Offset.Zero) {
            for (spoke in 0..2) {
                val angle = spoke * TURN / 3 - TURN / 4
                val towards = Offset(cos(angle), sin(angle))
                val reach = mix(6.2f, 8.9f, easeOut(play.stretch(spoke * 0.12f, 0.55f + spoke * 0.12f)))
                drawLine(color, towards * 3.3f, towards * (reach - 2.2f), 1.6f, StrokeCap.Round)
                drawCircle(color, 2.2f, towards * reach, style = Line)
            }
        }
    }
    TabSign.STATS -> {
        val heights = floatArrayOf(7f, 18f, 12f)
        for (bar in 0..2) {
            val grown = overshoot(play.stretch(0.05f + bar * 0.12f, 0.6f + bar * 0.12f))
            val x = (bar - 1) * 7f
            drawLine(color, Offset(x, 9f), Offset(x, 9f - heights[bar] * mix(0.25f, 1f, grown)), 1.6f + 1.5f * near, StrokeCap.Round)
        }
    }
    TabSign.SETTINGS -> rotate(135f * (1 - easeOut(play)) * -1f, Offset.Zero) {
        drawPath(Cog, color, style = Line)
        drawCircle(color, 3f, Offset.Zero, style = Line)
        if (near > 0f) for (tooth in 0..5) {
            val angle = tooth * TURN / 6
            drawCircle(color, 0.7f, Offset(cos(angle), sin(angle)) * 5.7f, alpha = near)
        }
    }
}

private fun overshoot(t: Float): Float = if (t >= 1f) 1f else 1 - (1 - t) * (1 - t) * cos(t * 7.5f)

/** Both shapes come from Lucide, see [Icons], moved so that their middle is at the origin. */
private fun shape(data: String) = PathParser().parsePathString(data).toPath().apply { translate(Offset(-12f, -12f)) }

private val Bubble = shape(
    "M2.992 16.342a2 2 0 0 1 .094 1.167l-1.065 3.29a1 1 0 0 0 1.236 1.168l3.413-.998a2 2 0 0 1 " +
        "1.099.092 10 10 0 1 0-4.777-4.719",
)

private val Cog = shape(
    "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 " +
        "2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 " +
        "1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 " +
        "2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915",
)
