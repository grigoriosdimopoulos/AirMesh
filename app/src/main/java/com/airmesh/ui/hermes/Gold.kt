package com.airmesh.ui.hermes

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette

private val GoldSteps =
    listOf(Palette.GoldShade, Palette.GoldDeep, Palette.Gold, Palette.GoldLight, Palette.Glint)

/** From the shade of gold at 0 to its brightest reflection at 1. */
fun goldTone(tone: Float): Color {
    val at = tone.coerceIn(0f, 1f) * (GoldSteps.size - 1)
    val index = at.toInt().coerceAtMost(GoldSteps.size - 2)
    return lerp(GoldSteps[index], GoldSteps[index + 1], at - index)
}

/** Polished gold on an area of [size]. The reflection wanders as the phone is tilted. */
fun goldBrush(size: Size, tilt: Offset = Offset.Zero): Brush {
    val glint = (0.4f + tilt.x * 0.4f).coerceIn(0.08f, 0.92f)
    return Brush.linearGradient(
        0f to Palette.GoldLight,
        glint * 0.55f to Palette.Gold,
        glint to Palette.Glint,
        glint + (1 - glint) * 0.4f to Palette.Gold,
        1f to Palette.GoldDeep,
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
}

/** Turns whatever is drawn, usually text, into gold. [sweep] moves a band of light from 0 to 1. */
@Composable
fun Modifier.gilded(sweep: () -> Float = { -1f }): Modifier {
    val tilt = LocalTilt.current
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(goldBrush(size, tilt.value), blendMode = BlendMode.SrcIn)
            val at = sweep()
            if (at in 0f..1f) drawRect(sweepBrush(size, at), blendMode = BlendMode.SrcAtop)
        }
}

fun sweepBrush(size: Size, at: Float, strength: Float = 0.9f): Brush {
    val width = size.width * 0.18f + size.height * 0.4f
    val x = -width + (size.width + 2 * width) * at
    return Brush.linearGradient(
        0f to Color.Transparent,
        0.5f to Palette.Glint.copy(alpha = strength),
        1f to Color.Transparent,
        start = Offset(x - width, 0f),
        end = Offset(x + width, size.height * 0.6f),
    )
}

/** A thin golden frame that catches the light at the top. */
fun Modifier.goldFrame(shape: Shape = RoundedCornerShape(22.dp), strength: Float = 1f): Modifier = border(
    1.dp,
    Brush.verticalGradient(
        0f to Palette.GoldLight.copy(alpha = 0.55f * strength),
        0.5f to Palette.GoldDeep.copy(alpha = 0.28f * strength),
        1f to Palette.GoldDeep.copy(alpha = 0.14f * strength),
    ),
    shape,
)
