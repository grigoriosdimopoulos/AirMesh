package com.airmesh.ui.hermes

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import kotlin.math.PI

/** True when the user wants less movement: endless animations stand still, the others are short. */
val LocalCalm = staticCompositionLocalOf { false }

/** How the phone is held, each axis from -1 to 1. Metal reflects the light accordingly. */
val LocalTilt = staticCompositionLocalOf<State<Offset>> { mutableStateOf(Offset.Zero) }

/** Feedback one can feel. */
interface Touch {
    /** Something small snapped into place. */
    fun tick() = Unit

    /** Something was confirmed. */
    fun thump() = Unit

    /** A message takes off. */
    fun flutter() = Unit
}

val LocalTouch = staticCompositionLocalOf<Touch> { object : Touch {} }

/** Takes off fast and glides to its place. */
val Glide = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

const val TURN = 2 * PI.toFloat()

/**
 * Seconds that pass while this composable is shown. Meant to be read while drawing, where it
 * causes no recomposition. Stands still in calm mode and while not [running].
 */
@Composable
fun rememberSeconds(running: Boolean = true): FloatState {
    val seconds = remember { mutableFloatStateOf(0f) }
    val active = running && !LocalCalm.current
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            seconds.floatValue += (now - last) / 1_000_000_000f
            last = now
        }
    }
    return seconds
}

/** Progress of one stretch within a longer animation. */
fun Float.stretch(from: Float, to: Float): Float = ((this - from) / (to - from)).coerceIn(0f, 1f)

fun mix(a: Float, b: Float, share: Float): Float = a + (b - a) * share

fun easeOut(t: Float): Float = 1 - (1 - t) * (1 - t) * (1 - t)

fun easeInOut(t: Float): Float = if (t < 0.5f) 4 * t * t * t else 1 - (2 - 2 * t).let { it * it * it } / 2

/** A point on the curve that starts at [a], bends towards [bend] and ends at [b]. */
fun curve(a: Offset, bend: Offset, b: Offset, t: Float): Offset = lerp(lerp(a, bend, t), lerp(bend, b, t), t)
