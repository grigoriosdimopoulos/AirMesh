package com.airmesh.ui.hermes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.airmesh.ui.theme.Palette
import kotlin.math.floor

/** A number on wheels that roll to their new position, starting from zero. */
@Composable
fun RollingNumber(value: Int, style: TextStyle, modifier: Modifier = Modifier, color: Color = Palette.Ivory) {
    val calm = LocalCalm.current
    val shown = remember { Animatable(if (calm) value.toFloat() else 0f) }
    LaunchedEffect(value) {
        if (calm) shown.snapTo(value.toFloat()) else shown.animateTo(value.toFloat(), tween(1_300, easing = Glide))
    }
    val measurer = rememberTextMeasurer()
    val digits = remember(style, measurer) { List(10) { measurer.measure(it.toString(), style) } }
    val width = digits.maxOf { it.size.width }
    val height = digits.maxOf { it.size.height }
    val places = value.toString().length
    val size = with(LocalDensity.current) { (width * places).toDp() to height.toDp() }
    Canvas(modifier.size(size.first, size.second).clipToBounds().semantics { contentDescription = value.toString() }) {
        var unit = 1f
        for (place in places - 1 downTo 0) {
            val turned = shown.value / unit
            val whole = floor(turned)
            // A wheel only moves while the one to its right goes from 9 to 0.
            val roll = ((turned - whole) * unit - (unit - 1)).coerceIn(0f, 1f)
            val digit = whole.toInt() % 10
            fun draw(number: Int, y: Float, alpha: Float) {
                val text = digits[number]
                drawText(text, color, Offset(place * width + (width - text.size.width) / 2f, y), alpha)
            }
            // Zeros in front of the number stay blank.
            val blank = whole < 1f && unit > 1f
            if (!blank) draw(digit, -roll * height, 1 - 0.6f * roll)
            if (roll > 0f) draw((digit + 1) % 10, (1 - roll) * height, 0.4f + 0.6f * roll)
            unit *= 10
        }
    }
}
