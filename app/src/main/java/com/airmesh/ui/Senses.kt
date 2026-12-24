package com.airmesh.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.airmesh.ui.hermes.Touch
import kotlin.math.abs

/** How the phone is held, for the reflections on the gold. Rests in the middle while not [enabled]. */
@Composable
fun rememberTilt(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    LifecycleResumeEffect(enabled) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            private var smooth = tilt.value

            override fun onSensorChanged(event: SensorEvent) {
                val g = SensorManager.GRAVITY_EARTH
                // Most people hold a phone at about 45 degrees, so that counts as straight.
                val now = Offset(
                    (-event.values[0] / g * 1.6f).coerceIn(-1f, 1f),
                    ((event.values[1] / g - 0.7f) * 1.4f).coerceIn(-1f, 1f),
                )
                smooth += (now - smooth) * 0.12f
                // A phone that lies still should not redraw the screen all the time.
                if (abs(smooth.x - tilt.value.x) + abs(smooth.y - tilt.value.y) > 0.006f) tilt.value = smooth
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        if (enabled && sensor != null) manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        else tilt.value = Offset.Zero
        onPauseOrDispose { manager?.unregisterListener(listener) }
    }
    return tilt
}

/** Fine vibrations on phones that can play them, simple ones elsewhere. */
class PhoneTouch(context: Context) : Touch {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    private val fine = vibrator?.hasAmplitudeControl() == true

    private val tick = effect(longArrayOf(8), intArrayOf(90))
    private val thump = effect(longArrayOf(18), intArrayOf(190))

    /** Wing beats that fade away. */
    private val flutter = effect(longArrayOf(14, 38, 12, 40, 10, 44, 8, 48, 7), intArrayOf(210, 0, 160, 0, 115, 0, 75, 0, 40))

    override fun tick() = play(tick)
    override fun thump() = play(thump)
    override fun flutter() = play(flutter)

    private fun effect(timings: LongArray, strengths: IntArray): VibrationEffect {
        val levels = if (fine) strengths else strengths.map { if (it > 0) 255 else 0 }.toIntArray()
        return VibrationEffect.createWaveform(timings, levels, -1)
    }

    private fun play(effect: VibrationEffect) {
        vibrator?.takeIf { it.hasVibrator() }?.vibrate(effect)
    }
}
