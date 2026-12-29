package com.airmesh.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette
import kotlin.math.cos
import kotlin.math.sin

/** Where a part of a task is, seen from whoever gave it. */
enum class Branch {
    /** On its way to the helper. */
    OUT,

    /** The helper is on it. */
    WORKING,

    /** The answer is back. */
    BACK,

    /** Nothing comes from there. */
    LOST,
}

/** Somebody who has a part of a task. */
data class TreeLeaf(
    val name: String,
    val branch: Branch,
    /** With how many agents of its own it shares the part. */
    val shared: Int = 0,
)

private val Top = 66.dp
private val High = 204.dp

/**
 * A task as a tree: whoever leads it on top, the helpers below, each on a thread of gold. Light runs
 * down a thread while a part is on its way and back up once it is answered, and whoever is at work glows.
 */
@Composable
fun TaskTree(name: String, leaves: List<TreeLeaf>, thinking: Boolean, modifier: Modifier = Modifier) {
    val seconds = rememberSeconds()
    val shown = leaves.take(MAX_LEAVES)
    val small = if (shown.size > 5) 34.dp else 46.dp
    // Whoever shares a part needs room for those it shares with.
    val deep = shown.any { it.shared > 0 }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(if (shown.isEmpty()) Top + 44.dp else if (deep) High + 26.dp else High)
            // The parts below say who does what.
            .clearAndSetSemantics { }
            .drawBehind { drawBranches(shown, small, seconds.floatValue, thinking) },
    ) {
        val width = maxWidth
        Coin(name, Modifier.align(Alignment.TopCenter).offset(y = 20.dp), size = Top, halo = if (thinking) Halo.LINKED else Halo.AROUND)
        shown.forEachIndexed { index, leaf ->
            val alive by animateFloatAsState(if (leaf.branch == Branch.LOST) 0.38f else 1f, spring(1f, 200f), label = "alive")
            Box(
                Modifier
                    .offset(x = leafX(index, shown.size, width.value, small.value).dp - small / 2, y = High - 14.dp - small)
                    .graphicsLayer { alpha = alive },
            ) {
                Coin(leaf.name, size = small, halo = if (leaf.branch == Branch.WORKING) Halo.LINKED else Halo.NONE)
                if (leaf.branch == Branch.BACK) Badge(Icons.Check, Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp))
            }
        }
    }
}

private fun DrawScope.drawBranches(leaves: List<TreeLeaf>, small: Dp, time: Float, thinking: Boolean) {
    val root = Offset(size.width / 2, 20.dp.toPx() + Top.toPx() / 2)
    if (thinking) for (wave in 0..1) {
        val at = (time * 0.55f + wave * 0.5f) % 1f
        val radius = Top.toPx() * (0.5f + 0.5f * easeOut(at))
        drawCircle(Palette.GoldLight, radius, root, alpha = 0.5f * (1 - at), style = Stroke((2.2f - 1.6f * at).dp.toPx()))
    }
    drawCircle(
        Brush.radialGradient(listOf(Palette.Gold.copy(alpha = if (thinking) 0.3f else 0.14f), Color.Transparent), root, Top.toPx()),
        Top.toPx(), root,
    )
    val path = Path()
    leaves.forEachIndexed { index, leaf ->
        val middle = Offset(leafX(index, leaves.size, size.width, small.toPx()), High.toPx() - 14.dp.toPx() - small.toPx() / 2)
        val from = root + Offset(0f, Top.toPx() / 2 + 3.dp.toPx())
        val to = middle - Offset(0f, small.toPx() / 2 + 3.dp.toPx())
        val bend = Offset(to.x, from.y + (to.y - from.y) * 0.25f)
        path.reset()
        path.moveTo(from.x, from.y)
        path.quadraticTo(bend.x, bend.y, to.x, to.y)
        when (leaf.branch) {
            Branch.LOST -> drawPath(
                path, Palette.Dust, alpha = 0.5f,
                style = Stroke(1.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))),
            )
            Branch.BACK -> drawPath(
                path, Brush.verticalGradient(listOf(Palette.GoldLight, Palette.Gold), from.y, to.y),
                style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round),
            )
            else -> drawPath(
                path, Brush.verticalGradient(listOf(Palette.Gold, Palette.GoldDeep), from.y, to.y), alpha = 0.7f,
                style = Stroke(1.2.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        // The part goes down. While the helper is on it, a slower light already shows the way back.
        val light = when (leaf.branch) {
            Branch.OUT -> (time * 0.55f + index * 0.31f) % 1f
            Branch.WORKING -> 1 - (time * 0.22f + index * 0.31f) % 1f
            else -> -1f
        }
        if (light >= 0f) {
            val at = curve(from, bend, to, light)
            val glow = 7.dp.toPx()
            drawCircle(Brush.radialGradient(listOf(Palette.GoldLight.copy(alpha = 0.8f), Color.Transparent), at, glow), glow, at)
            drawCircle(Palette.Glint, 1.9.dp.toPx(), at)
        }
        // Whoever passes its part on is the top of a small tree of its own.
        val twigs = leaf.shared.coerceAtMost(MAX_TWIGS)
        for (twig in 0 until twigs) {
            val angle = TURN / 4 + (twig - (twigs - 1) / 2f) * 0.62f
            val start = middle + Offset(cos(angle), sin(angle)) * (small.toPx() / 2 + 2.dp.toPx())
            val end = middle + Offset(cos(angle), sin(angle)) * (small.toPx() / 2 + 17.dp.toPx())
            val lively = leaf.branch == Branch.WORKING || leaf.branch == Branch.OUT
            drawLine(Palette.GoldDeep, start, end, 1.dp.toPx(), StrokeCap.Round, alpha = if (leaf.branch == Branch.LOST) 0.3f else 0.9f)
            val pulse = if (lively) 0.72f + 0.28f * sin(time * 3f + twig) else 1f
            drawCircle(
                if (leaf.branch == Branch.LOST) Palette.Dust else Palette.GoldLight, 3.4.dp.toPx(), end,
                alpha = if (leaf.branch == Branch.LOST) 0.4f else pulse,
            )
        }
    }
}

/** The middle of the leaf with this [index], counted from the left edge. In whatever unit [width] and [small] have. */
private fun leafX(index: Int, count: Int, width: Float, small: Float): Float {
    val room = (width - small * 1.3f).coerceAtLeast(1f)
    val step = if (count > 1) minOf(room / (count - 1), small * 2.1f) else 0f
    return width / 2 + (index - (count - 1) / 2f) * step
}

private const val MAX_LEAVES = 9
private const val MAX_TWIGS = 4
