package com.airmesh.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.bluetooth.Obstacle
import com.airmesh.ui.kit.Coin
import com.airmesh.ui.kit.GoldButton
import com.airmesh.ui.kit.Halo
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.Panel
import com.airmesh.ui.kit.QuietButton
import com.airmesh.ui.kit.Radar
import com.airmesh.ui.kit.RadarPeer
import com.airmesh.ui.kit.RadarPulse
import com.airmesh.ui.kit.glass
import com.airmesh.ui.kit.yields
import com.airmesh.ui.model.Neighbour
import com.airmesh.ui.model.RadarState
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.flow.Flow

class RadarActions(
    val onOpen: (Neighbour) -> Unit = {},
    /** To somebody whose public key the user has. */
    val onWrite: () -> Unit = {},
    val onOwnKey: () -> Unit = {},
    val onFix: (Obstacle) -> Unit = {},
)

/** Everybody around, and the way to start a chat with them or with somebody who is not here yet. */
@Composable
fun RadarScreen(state: RadarState, pulses: Flow<RadarPulse>, beats: Flow<Unit>, padding: PaddingValues, actions: RadarActions) {
    fun open(neighbour: Neighbour) {
        if (!neighbour.outdated) actions.onOpen(neighbour)
    }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = padding,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item("title") { Title(state) }
        item("obstacle") { ObstacleBanner(state.obstacle, actions.onFix, Modifier.padding(horizontal = 16.dp)) }
        item("radar") {
            Radar(
                peers = remember(state.neighbours) { state.neighbours.map { it.toRadarPeer() } },
                searching = state.searching,
                pulses = pulses,
                onPeer = { peer -> state.neighbours.firstOrNull { it.id == peer.id }?.let(::open) },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).widthIn(max = 460.dp).fillMaxWidth(),
            ) { LivingEmblem(beats, Modifier.fillMaxSize()) }
        }
        if (state.neighbours.isEmpty() && state.searching) item("empty") {
            Text(
                stringResource(R.string.radar_empty),
                Modifier.animateItem().padding(horizontal = 36.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Sand,
                textAlign = TextAlign.Center,
            )
        }
        items(state.neighbours, key = { it.id }) { NeighbourRow(it, { open(it) }, Modifier.animateItem()) }
        item("key") { WriteWithKey(actions, Modifier.animateItem().padding(horizontal = 14.dp, vertical = 8.dp)) }
    }
}

@Composable
private fun Title(state: RadarState) {
    Column(
        Modifier.fillMaxWidth().padding(top = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.radar_title), style = MaterialTheme.typography.headlineMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PulseDot(state.searching)
            AnimatedContent(state.searching, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "state") {
                Text(
                    stringResource(if (it) R.string.radar_searching else R.string.radar_paused),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Sand,
                )
            }
        }
    }
}

private fun Neighbour.toRadarPeer() = RadarPeer(
    id = id,
    name = name,
    halo = if (isReachable) haloOf(presence) else Halo.NONE,
    distance = distance,
    via = viaId,
    locked = !open && !outdated,
)

@Composable
private fun NeighbourRow(neighbour: Neighbour, onClick: () -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val reachable = neighbour.isReachable
    Row(
        modifier
            .padding(horizontal = 14.dp)
            .widthIn(max = 560.dp)
            .yields(interaction)
            .fillMaxWidth()
            .glass(RoundedCornerShape(24.dp))
            .clickable(interaction, indication = null, enabled = !neighbour.outdated, role = Role.Button, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Coin(
            neighbour.name, Modifier.graphicsLayer { alpha = if (reachable) 1f else 0.6f },
            size = 46.dp, halo = if (reachable) haloOf(neighbour.presence) else Halo.NONE,
        )
        Column(Modifier.weight(1f)) {
            Text(
                neighbour.name,
                style = MaterialTheme.typography.titleLarge,
                color = if (neighbour.outdated) Palette.Sand else Palette.Ivory,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    neighbour.outdated -> stringResource(R.string.radar_outdated)
                    neighbour.connecting -> stringResource(R.string.radar_connecting)
                    else -> presenceText(neighbour.presence)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (neighbour.outdated) Palette.Terracotta else Palette.Sand,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            neighbour.outdated -> Icon(Icons.Alert, null, Modifier.size(20.dp), tint = Palette.Terracotta)
            neighbour.open -> Icon(Icons.Feather, null, Modifier.size(20.dp), tint = Palette.Gold)
            else -> Icon(Icons.Lock, stringResource(R.string.radar_locked), Modifier.size(19.dp), tint = Palette.Gold)
        }
    }
}

@Composable
private fun WriteWithKey(actions: RadarActions, modifier: Modifier) = Panel(modifier.widthIn(max = 560.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        IconCoin(Icons.Key)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.radar_key), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.radar_key_text), style = MaterialTheme.typography.bodySmall, color = Palette.Sand)
        }
    }
    GoldButton(stringResource(R.string.radar_key_button), actions.onWrite, Modifier.fillMaxWidth().padding(top = 16.dp))
    QuietButton(stringResource(R.string.key_mine), actions.onOwnKey, Modifier.fillMaxWidth().padding(top = 10.dp), Icons.Share)
}
