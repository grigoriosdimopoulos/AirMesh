package com.airmesh.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.bluetooth.Obstacle
import com.airmesh.ui.hermes.Coin
import com.airmesh.ui.hermes.DeliveryMark
import com.airmesh.ui.hermes.GoldButton
import com.airmesh.ui.hermes.GoldDust
import com.airmesh.ui.hermes.Halo
import com.airmesh.ui.hermes.Icons
import com.airmesh.ui.hermes.Landing
import com.airmesh.ui.hermes.LocalTilt
import com.airmesh.ui.hermes.LocalTouch
import com.airmesh.ui.hermes.MeanderLine
import com.airmesh.ui.hermes.WaitingFeather
import com.airmesh.ui.hermes.WordMark
import com.airmesh.ui.hermes.goldBrush
import com.airmesh.ui.hermes.goldFrame
import com.airmesh.ui.model.ChatLine
import com.airmesh.ui.model.ChatsState
import com.airmesh.ui.model.Presence
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/** The list of conversations. The emblem stays hidden until the intro has put it down here. */
@Composable
fun ChatsScreen(
    state: ChatsState,
    landing: Landing,
    arrival: Arrival,
    beats: Flow<Unit>,
    padding: PaddingValues,
    onOpen: (ChatLine) -> Unit,
    onDelete: (Long) -> Unit,
    onRadar: () -> Unit,
    onFix: (Obstacle) -> Unit,
) {
    var deleting by remember { mutableStateOf<ChatLine?>(null) }
    var seenBefore by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(arrival, state.loaded) {
        if (arrival == Arrival.WAITING || !state.loaded) return@LaunchedEffect
        delay(1_500)
        seenBefore = true
    }
    Box(Modifier.fillMaxSize()) {
        ChatList(state, landing, arrival, beats, padding, seenBefore, onOpen, { deleting = it }, onRadar, onFix)
        // The empty list has a button of its own.
        AnimatedVisibility(
            state.lines.isNotEmpty() && arrival != Arrival.WAITING,
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = (padding.calculateBottomPadding() - 6.dp).coerceAtLeast(0.dp)),
            enter = scaleIn(spring(0.5f, 300f)),
            exit = scaleOut(),
        ) { NewChatButton(onRadar) }
    }
    deleting?.let { line ->
        ConfirmDialog(
            title = stringResource(R.string.chat_delete_question, line.name),
            text = stringResource(R.string.chat_delete_text),
            confirm = stringResource(R.string.delete),
            onConfirm = { onDelete(line.id) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun NewChatButton(onClick: () -> Unit) {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val description = stringResource(R.string.chats_new)
    Box(
        Modifier
            .size(58.dp)
            .clip(CircleShape)
            .drawBehind { drawRect(goldBrush(size, tilt.value)) }
            .clickable(role = Role.Button) {
                touch.thump()
                onClick()
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Feather, null, Modifier.size(25.dp), tint = Palette.Ink) }
}

@Composable
private fun ChatList(
    state: ChatsState, landing: Landing, arrival: Arrival, beats: Flow<Unit>, padding: PaddingValues, seenBefore: Boolean,
    onOpen: (ChatLine) -> Unit, onAskDelete: (ChatLine) -> Unit, onRadar: () -> Unit, onFix: (Obstacle) -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Header(state, landing, arrival, beats, onRadar)
        MeanderLine(Modifier.padding(horizontal = 20.dp), lively = state.searching)
        ObstacleBanner(state.obstacle, onFix, Modifier.padding(horizontal = 16.dp))
        if (state.loaded && state.lines.isEmpty()) {
            Empty(onRadar, padding, Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = padding) {
                itemsIndexed(state.lines, key = { _, line -> line.id }) { index, line ->
                    val entrance = rememberEntrance(index, arrival, seenBefore)
                    ChatRow(
                        line,
                        onClick = { onOpen(line) },
                        onLongClick = { onAskDelete(line) },
                        modifier = Modifier.animateItem().graphicsLayer {
                            alpha = entrance.value
                            translationY = (1 - entrance.value) * 40.dp.toPx()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(state: ChatsState, landing: Landing, arrival: Arrival, beats: Flow<Unit>, onRadar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shown = Modifier.graphicsLayer { alpha = if (arrival == Arrival.LANDED) 1f else 0f }
        LivingEmblem(beats, with(landing) { shown.emblemPlace() }.changesStage("emblem").size(50.dp))
        val narrow = LocalConfiguration.current.screenWidthDp < 360
        Spacer(Modifier.size(8.dp))
        WordMark(with(landing) { shown.namePlace() }.changesStage("name"), textHeight = if (narrow) 17.dp else 21.dp)
        Box(Modifier.weight(1f).padding(start = 8.dp), contentAlignment = Alignment.CenterEnd) { Nearby(state, onRadar) }
    }
}

/** How many phones are in reach. Leads to the radar, which shows them. */
@Composable
private fun Nearby(state: ChatsState, onRadar: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Palette.Onyx)
            .goldFrame(CircleShape, 0.8f)
            .clickable(onClick = onRadar)
            .padding(start = 9.dp, end = 13.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PulseDot(state.nearby > 0)
        Text(
            when {
                state.nearby > 0 -> pluralStringResource(R.plurals.chats_nearby, state.nearby, state.nearby)
                state.obstacle != null -> stringResource(R.string.chats_nearby_off)
                else -> stringResource(R.string.chats_nearby_none)
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (state.nearby > 0) Palette.GoldLight else Palette.Sand,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(line: ChatLine, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier) {
    val touch = LocalTouch.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(22.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClickLabel = stringResource(R.string.chat_delete),
                onLongClick = {
                    touch.thump()
                    onLongClick()
                },
            )
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Coin(line.name, Modifier.travels("coin-${line.id}"), size = 56.dp, halo = haloOf(line.presence))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    line.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    color = Palette.Ivory,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    shortTime(line.at),
                    Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (line.unread > 0) Palette.GoldLight else Palette.Dust,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (line.step != null && line.draft.isEmpty() && !line.typing) {
                    DeliveryMark(line.step, stepText(line.step), height = 11.dp)
                }
                Preview(line, Modifier.weight(1f))
                UnreadBadge(line.unread)
            }
        }
    }
}

@Composable
private fun Preview(line: ChatLine, modifier: Modifier) {
    val draft = stringResource(R.string.chats_draft)
    val text = when {
        line.typing -> buildAnnotatedString {
            withStyle(SpanStyle(Palette.GoldLight)) { append(stringResource(R.string.presence_typing)) }
        }
        line.draft.isNotEmpty() -> buildAnnotatedString {
            withStyle(SpanStyle(Palette.Terracotta)) { append(draft) }
            append(" ${line.draft}")
        }
        line.preview != null -> buildAnnotatedString { append(line.preview.replace('\n', ' ')) }
        else -> buildAnnotatedString { append(presenceText(line.presence)) }
    }
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (line.unread > 0) FontWeight.Medium else FontWeight.Normal,
        color = if (line.unread > 0) Palette.Ivory else Palette.Sand,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun UnreadBadge(count: Int) {
    // Keeps its number while it shrinks away.
    var last by remember { mutableStateOf(count) }
    if (count > 0) last = count
    val tilt = LocalTilt.current
    AnimatedVisibility(count > 0, enter = scaleIn(spring(0.45f, 400f)), exit = scaleOut()) {
        Box(
            Modifier
                .defaultMinSize(22.dp, 22.dp)
                .clip(CircleShape)
                .drawBehind { drawRect(goldBrush(size, tilt.value)) }
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (last > 99) "99+" else "$last",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Palette.Ink,
            )
        }
    }
}

@Composable
private fun Empty(onRadar: () -> Unit, padding: PaddingValues, modifier: Modifier) {
    val shown by animateFloatAsState(1f, spring(0.9f, 60f), label = "empty")
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        GoldDust(Modifier.fillMaxSize(), grains = 28)
        Column(
            Modifier
                .graphicsLayer { alpha = shown }
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WaitingFeather(Modifier.size(150.dp))
            Spacer(Modifier.height(18.dp))
            Text(
                stringResource(R.string.chats_empty_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Palette.Ivory,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.chats_empty_text),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Sand,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
            GoldButton(stringResource(R.string.chats_empty_button), onRadar, icon = Icons.Radar)
        }
    }
}

fun haloOf(presence: Presence): Halo = when (presence) {
    Presence.Linked -> Halo.LINKED
    is Presence.Via -> Halo.AROUND
    else -> Halo.NONE
}
