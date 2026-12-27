package com.airmesh.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Display
import com.airmesh.ui.theme.Palette
import kotlin.math.sin

/** Digits on one plate. */
private const val GROUP = 4

/**
 * Five plates for the twenty digits of a public key. [onChange] gets whatever was typed or pasted, which
 * may be more than digits. [red] when the key does not fit.
 */
@Composable
fun KeyField(
    digits: String, onChange: (String) -> Unit, description: String, modifier: Modifier = Modifier,
    red: Boolean = false, onDone: () -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // One can only add to the end or take away from there.
    var typed by remember { mutableStateOf(TextFieldValue()) }
    val shown = if (typed.text == digits) typed.copy(selection = TextRange(digits.length)) else TextFieldValue(digits, TextRange(digits.length))
    BasicTextField(
        shown,
        {
            typed = it
            if (it.text != digits) onChange(it.text)
        },
        modifier.fillMaxWidth().semantics { contentDescription = description },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { onDone() },
        cursorBrush = SolidColor(Color.Transparent),
        interactionSource = interaction,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            for (group in 0 until KEY_GROUPS) {
                Plate(
                    digits.drop(group * GROUP).take(GROUP),
                    active = focused && digits.length / GROUP == group,
                    red = red,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Plate(digits: String, active: Boolean, red: Boolean, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val seconds = rememberSeconds(active)
    val full by animateFloatAsState(if (digits.length == GROUP) 1f else 0f, spring(0.7f, 300f), label = "full")
    val blush by animateFloatAsState(if (red) 1f else 0f, tween(220), label = "red")
    val glow by animateFloatAsState(if (active) 1f else 0f, tween(260), label = "active")
    val struck = remember { List(GROUP) { Animatable(0f) } }
    val dust = remember { sparks(14, seed = 77) }
    val flash = remember { Animatable(1f) }
    LaunchedEffect(digits.length == GROUP) {
        if (digits.length < GROUP) return@LaunchedEffect
        flash.snapTo(0f)
        flash.animateTo(1f, tween(720, easing = LinearEasing))
    }
    for (index in 0 until GROUP) LaunchedEffect(index < digits.length) {
        if (index < digits.length) struck[index].animateTo(1f, tween(260)) else struck[index].snapTo(0f)
    }
    Spacer(
        modifier.aspectRatio(1.16f).drawWithCache {
            val style = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = (size.width * 0.335f).toSp())
            val numbers = List(10) { measurer.measure("$it", style) }
            val cell = (size.width * 0.86f) / GROUP
            val corner = CornerRadius(size.height * 0.27f)
            val ground = Brush.verticalGradient(listOf(Color(0xFF0D0B08), Color(0xFF221C11)))
            onDrawBehind {
                drawRoundRect(ground, cornerRadius = corner, alpha = 0.92f)
                if (full > 0f) drawRoundRect(goldBrush(size), cornerRadius = corner, alpha = 0.17f * full.coerceIn(0f, 1f) * (1 - blush))
                val edge = lerp(lerp(Palette.GoldDeep, Palette.GoldLight, maxOf(full.coerceIn(0f, 1f), glow)), Palette.Terracotta, blush)
                drawRoundRect(edge, cornerRadius = corner, alpha = 0.45f + 0.5f * maxOf(full.coerceIn(0f, 1f), glow, blush), style = Stroke((1f + 0.5f * glow).dp.toPx()))
                for (index in 0 until GROUP) {
                    val middle = Offset(size.width * 0.07f + cell * (index + 0.5f), size.height * 0.5f)
                    val digit = digits.getOrNull(index)
                    if (digit == null) {
                        val next = active && index == digits.length
                        val blink = if (next) 0.45f + 0.55f * (0.5f + 0.5f * sin(seconds.floatValue * 5.4f)) else 0.4f
                        drawCircle(if (next) Palette.GoldLight else Palette.GoldDeep, (if (next) 2.3f else 1.5f).dp.toPx(), middle, blink)
                    } else {
                        drawDigit(numbers[digit.digitToInt()], middle, struck[index].value, blush)
                    }
                }
                if (flash.value < 1f && digits.length == GROUP) {
                    drawRoundRect(Palette.Glint, cornerRadius = corner, alpha = 0.42f * (1 - flash.value) * (1 - flash.value))
                    drawBurst(dust, Offset(size.width / 2, size.height / 2), size.width * 0.75f, flash.value)
                }
            }
        },
    )
}

private fun DrawScope.drawDigit(digit: TextLayoutResult, middle: Offset, struck: Float, red: Float) {
    val scale = 1 + 0.9f * (1 - easeOut(struck))
    withTransform({ scale(scale, scale, middle) }) {
        val at = middle - Offset(digit.size.width / 2f, digit.size.height / 2f)
        drawText(digit, Color.Black, at + Offset(0.6.dp.toPx(), 1.dp.toPx()), alpha = 0.8f * struck)
        drawText(digit, lerp(Palette.GoldLight, Palette.Terracotta, 0.75f * red), at, alpha = struck)
    }
}
