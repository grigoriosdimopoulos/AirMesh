package com.airmesh.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.ui.hermes.Icons
import com.airmesh.ui.hermes.TURN
import com.airmesh.ui.hermes.drawWing
import com.airmesh.ui.hermes.goldFrame
import com.airmesh.ui.theme.Palette
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

enum class Tab(val label: Int, val icon: ImageVector) {
    CHATS(R.string.tab_chats, Icons.Chat),
    RADAR(R.string.tab_radar, Icons.Radar),
    STATS(R.string.tab_stats, Icons.Chart),
    SETTINGS(R.string.tab_settings, Icons.Settings),
}

/**
 * The tabs. A golden seal marks the current one. It grows wings and flies along when the pages
 * are swiped, because [position] follows the finger.
 */
@Composable
fun BottomBar(position: () -> Float, current: Tab, unread: Int, onTab: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Palette.Night.copy(alpha = 0.94f), Palette.Night)))
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .widthIn(max = 520.dp)
                .height(66.dp)
                .background(Palette.Onyx, CircleShape)
                .goldFrame(CircleShape)
                .drawBehind { drawSeal(position()) }
                .padding(horizontal = 6.dp)
                .selectableGroup(),
        ) {
            Tab.entries.forEach { tab ->
                TabItem(
                    tab, tab == current, unread = if (tab == Tab.CHATS) unread else 0,
                    nearness = { (1 - abs(position() - tab.ordinal)).coerceIn(0f, 1f) },
                    onClick = { onTab(tab) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun DrawScope.drawSeal(position: Float) {
    val side = 6.dp.toPx()
    val width = (size.width - 2 * side) / Tab.entries.size
    val middle = Offset(side + width * (position + 0.5f), size.height / 2)
    val between = position - floor(position)
    // 0 on a tab, 1 halfway to the next one.
    val flight = sin(between * TURN / 2)
    val seal = Size(width - 6.dp.toPx() - 16.dp.toPx() * flight, size.height - 12.dp.toPx() - 8.dp.toPx() * flight)
    if (flight > 0.02f) {
        val span = 34.dp.toPx()
        val root = Offset(seal.width * 0.42f, 0f)
        drawWing(middle + root, span, flight, position * 26f, 1.4f)
        drawWing(middle - root, span, flight, position * 26f, 1.4f, mirrored = true)
    }
    val corner = CornerRadius(seal.height / 2)
    val at = middle - Offset(seal.width / 2, seal.height / 2)
    drawRoundRect(
        Brush.verticalGradient(
            listOf(Palette.GoldShade.copy(alpha = 0.95f), Palette.Smoke), startY = at.y, endY = at.y + seal.height,
        ),
        at, seal, corner,
    )
    drawRoundRect(
        Brush.verticalGradient(
            listOf(Palette.GoldLight, Palette.GoldDeep.copy(alpha = 0.4f)), startY = at.y, endY = at.y + seal.height,
        ),
        at, seal, corner, style = Stroke(1.dp.toPx()),
    )
}

@Composable
private fun TabItem(
    tab: Tab, selected: Boolean, unread: Int, nearness: () -> Float, onClick: () -> Unit, modifier: Modifier,
) {
    val news = if (unread > 0) pluralStringResource(R.plurals.chats_unread, unread, unread) else null
    Column(
        modifier
            .fillMaxHeight()
            .selectable(
                selected, remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClick = onClick,
            )
            .then(if (news != null) Modifier.semantics { contentDescription = news } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            // Two layers instead of a changing tint, so that swiping only has to redraw.
            Icon(tab.icon, null, Modifier.size(22.dp), tint = Palette.Dust)
            Icon(
                tab.icon, null,
                Modifier.size(22.dp).graphicsLayer {
                    alpha = nearness()
                    scaleX = 0.9f + 0.18f * nearness()
                    scaleY = scaleX
                },
                tint = Palette.GoldLight,
            )
            if (unread > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(9.dp, (-6).dp)
                        .defaultMinSize(16.dp, 16.dp)
                        .clip(CircleShape)
                        .background(Palette.Gold)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (unread > 99) "99+" else "$unread",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Palette.Ink,
                    )
                }
            }
        }
        Text(
            stringResource(tab.label),
            Modifier.padding(top = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Palette.GoldLight else Palette.Dust,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
