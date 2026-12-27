package com.airmesh.ui.kit

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Display
import com.airmesh.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** People are told apart by the metal of their coin. */
enum class Metal(val light: Color, val mid: Color, val dark: Color, val shade: Color) {
    GOLD(Color(0xFFFBE6A8), Color(0xFFDDAB4E), Color(0xFF9A6B22), Color(0xFF573A12)),
    ROSE(Color(0xFFFFDCC6), Color(0xFFD9936F), Color(0xFF94553A), Color(0xFF512C1C)),
    ELECTRUM(Color(0xFFFBF7E8), Color(0xFFC9C0A4), Color(0xFF857B60), Color(0xFF46402F)),
    BRONZE(Color(0xFFEBC08E), Color(0xFFAE7440), Color(0xFF6C4120), Color(0xFF3A210E)),
    PATINA(Color(0xFFD5EBDC), Color(0xFF83AF9C), Color(0xFF48705F), Color(0xFF233A31));

    companion object {
        fun of(seed: String): Metal = entries[(seed.hashCode() and Int.MAX_VALUE) % entries.size]
    }
}

/** How near a person is, shown as a ring around the coin. */
enum class Halo { NONE, AROUND, LINKED }

/** The coin that stands for a person, with the first letter of the name struck into it. */
@Composable
fun Coin(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    metal: Metal = Metal.of(name.lowercase()),
    halo: Halo = Halo.NONE,
) {
    val tilt = LocalTilt.current
    val measurer = rememberTextMeasurer()
    val motif = remember(name) { motifOf(name) }
    val seconds = rememberSeconds(halo == Halo.LINKED)
    Spacer(
        modifier.size(size).drawWithCache {
            val ring = if (halo == Halo.NONE) 0f else 3.5.dp.toPx()
            val radius = this.size.minDimension / 2 - ring
            val text = measurer.measure(motif, motifStyle(radius))
            onDrawBehind {
                drawCoin(center, radius, metal, tilt.value)
                drawStruck(text, center, metal)
                when (halo) {
                    Halo.NONE -> Unit
                    Halo.AROUND -> drawCircle(
                        Palette.GoldDeep,
                        radius + ring * 0.72f,
                        style = Stroke(1.dp.toPx()),
                        alpha = 0.8f,
                    )
                    Halo.LINKED -> drawHalo(radius + ring * 0.68f, seconds.floatValue)
                }
            }
        },
    )
}

private fun motifOf(name: String) = initialOf(name).ifEmpty { "?" }

private fun Density.motifStyle(radius: Float) =
    TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = (radius * 0.98f).toSp())

/**
 * The same coin as a picture, for what Android draws outside of the app. It takes [share] of the
 * [width], and [ground] fills the rest.
 */
fun coinPicture(
    context: Context, name: String, width: Int, share: Float = 0.97f, ground: Color = Color.Transparent,
): Bitmap {
    val picture = ImageBitmap(width, width)
    val density = Density(1f)
    val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
    val metal = Metal.of(name.lowercase())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(picture), Size(width.toFloat(), width.toFloat())) {
        val radius = size.minDimension / 2 * share
        drawRect(ground)
        drawCoin(center, radius, metal)
        drawStruck(measurer.measure(motifOf(name), motifStyle(radius)), center, metal)
    }
    return picture.asAndroidBitmap()
}

private fun DrawScope.drawHalo(radius: Float, seconds: Float) = rotate(seconds * 70f % 360f) {
    val stroke = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round)
    val brush = Brush.sweepGradient(
        0f to Palette.GoldDeep.copy(alpha = 0.25f),
        0.55f to Palette.Gold,
        0.98f to Palette.Glint,
        1f to Palette.GoldDeep.copy(alpha = 0.25f),
        center = center,
    )
    drawCircle(brush, radius, style = stroke)
    drawCircle(Palette.Glint, 1.9.dp.toPx(), center + Offset(radius, 0f))
}

/** A coin without its motif. */
fun DrawScope.drawCoin(center: Offset, radius: Float, metal: Metal, tilt: Offset = Offset.Zero) {
    // The rim shows the light from all sides at once, which is what makes it look turned.
    rotate(tilt.x * 80f, center) {
        drawCircle(
            Brush.sweepGradient(
                0f to metal.mid,
                0.12f to metal.dark,
                0.3f to metal.mid,
                0.4f to metal.light,
                0.52f to metal.mid,
                0.66f to metal.dark,
                0.84f to metal.light,
                1f to metal.mid,
                center = center,
            ),
            radius,
            center,
        )
    }
    drawCircle(metal.shade, radius, center, style = Stroke(radius * 0.025f))
    if (radius > 26.dp.toPx()) {
        val beads = 44
        for (bead in 0 until beads) {
            val angle = bead * TURN / beads
            val at = center + Offset(cos(angle), sin(angle)) * (radius * 0.905f)
            drawCircle(metal.shade, radius * 0.036f, at + Offset(radius * 0.008f, radius * 0.012f))
            drawCircle(metal.light, radius * 0.027f, at)
        }
    }
    val field = radius * 0.815f
    val lit = center + Offset((-0.35f + tilt.x) * field, (-0.45f + tilt.y) * field)
    drawCircle(
        Brush.radialGradient(
            0f to metal.light,
            0.45f to metal.mid,
            1f to metal.dark,
            center = lit,
            radius = field * 1.9f,
        ),
        field,
        center,
    )
    drawCircle(metal.shade, field, center, alpha = 0.75f, style = Stroke(radius * 0.03f))
    drawCircle(metal.light, field * 0.965f, center, alpha = 0.35f, style = Stroke(radius * 0.018f))
}

/** Text that looks pressed into the metal: dark, with a lit edge at the lower right. */
fun DrawScope.drawStruck(text: TextLayoutResult, center: Offset, metal: Metal) {
    val at = center - Offset(text.size.width / 2f, text.size.height / 2f)
    val depth = text.size.height * 0.014f + 0.5f
    // The text remembers how it was drawn the last time, so the style has to be named every time.
    drawText(text, metal.light, at + Offset(depth, depth * 1.3f), alpha = 0.8f, drawStyle = Fill)
    drawText(text, metal.shade, at, drawStyle = Fill)
    // The thin lines of the typeface are lost on small coins, so they are cut a little wider there.
    val wider = 0.95.dp.toPx() - text.size.height * 0.02f
    if (wider > 0f) drawText(text, metal.shade, at, drawStyle = Stroke(wider))
}

/** Letters that follow the rim of a coin around the angle [middle]. In its lower half they stand on the rim. */
fun DrawScope.drawOnRim(
    letters: List<TextLayoutResult>,
    center: Offset,
    radius: Float,
    color: Color,
    middle: Float = -PI.toFloat() / 2,
    spacing: Float = 1.12f,
    alpha: Float = 1f,
) {
    val widths = letters.map { it.size.width.coerceAtLeast((radius * 0.05f).toInt()) * spacing / radius }
    val below = sin(middle) > 0
    val direction = if (below) -1 else 1
    var angle = middle - direction * widths.sum() / 2
    letters.forEachIndexed { index, letter ->
        angle += direction * widths[index] / 2
        rotate((angle + direction * PI.toFloat() / 2) * 180f / PI.toFloat(), center) {
            drawText(
                letter, color,
                Offset(center.x - letter.size.width / 2f, center.y - direction * radius - letter.size.height / 2f),
                alpha,
            )
        }
        angle += direction * widths[index] / 2
    }
}
