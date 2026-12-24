package com.airmesh.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.bluetooth.Obstacle
import com.airmesh.ui.hermes.Coin
import com.airmesh.ui.hermes.GoldButton
import com.airmesh.ui.hermes.GoldField
import com.airmesh.ui.hermes.Halo
import com.airmesh.ui.hermes.Icons
import com.airmesh.ui.hermes.Panel
import com.airmesh.ui.hermes.Radar
import com.airmesh.ui.hermes.RadarPeer
import com.airmesh.ui.hermes.RadarPulse
import com.airmesh.ui.model.Neighbour
import com.airmesh.ui.model.RadarState
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.flow.Flow

/** Everybody around, and the way to start a chat with them or with somebody who is not here yet. */
@Composable
fun RadarScreen(
    state: RadarState,
    pulses: Flow<RadarPulse>,
    beats: Flow<Unit>,
    padding: PaddingValues,
    onOpen: (Neighbour) -> Unit,
    onOpenName: (String) -> Unit,
    onFix: (Obstacle) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().imePadding(),
        contentPadding = padding,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item("title") { Title(state) }
        item("obstacle") { ObstacleBanner(state.obstacle, onFix, Modifier.padding(horizontal = 16.dp)) }
        item("radar") {
            Radar(
                peers = remember(state.neighbours) { state.neighbours.map { it.toRadarPeer() } },
                searching = state.searching,
                pulses = pulses,
                onPeer = { peer -> state.neighbours.firstOrNull { it.id == peer.id }?.let(onOpen) },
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
        items(state.neighbours, key = { it.id }) { NeighbourRow(it, { onOpen(it) }, Modifier.animateItem()) }
        item("name") { WriteToName(onOpenName, Modifier.animateItem().padding(16.dp)) }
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
    halo = if (connecting) Halo.NONE else haloOf(presence),
    distance = distance,
    via = viaId,
)

@Composable
private fun NeighbourRow(neighbour: Neighbour, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Coin(neighbour.name, size = 46.dp, halo = if (neighbour.connecting) Halo.NONE else haloOf(neighbour.presence))
        Column(Modifier.weight(1f)) {
            Text(
                neighbour.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (neighbour.connecting) stringResource(R.string.radar_connecting) else presenceText(neighbour.presence),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Sand,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Feather, null, Modifier.size(20.dp), tint = Palette.Gold)
    }
}

@Composable
private fun WriteToName(onOpenName: (String) -> Unit, modifier: Modifier) {
    var name by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    fun open() {
        if (name.isBlank()) return
        focus.clearFocus()
        onOpenName(name)
        name = ""
    }
    Panel(modifier.widthIn(max = 520.dp).staysAboveKeyboard()) {
        Text(stringResource(R.string.radar_by_name), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.radar_by_name_text),
            Modifier.padding(top = 4.dp, bottom = 14.dp),
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Sand,
        )
        GoldField(
            name,
            { name = it.take(48) },
            stringResource(R.string.radar_name_hint),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Go),
            actions = KeyboardActions { open() },
        )
        Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
            GoldButton(stringResource(R.string.radar_open), ::open, Modifier.fillMaxWidth(), enabled = name.isNotBlank())
        }
    }
}
