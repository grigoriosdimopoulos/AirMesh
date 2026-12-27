package com.airmesh.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.airmesh.ui.kit.Badge
import com.airmesh.ui.kit.Coin
import com.airmesh.ui.kit.DeliveryMark
import com.airmesh.ui.kit.GoldButton
import com.airmesh.ui.kit.Halo
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.Landing
import com.airmesh.ui.kit.LocalTilt
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.MeanderLine
import com.airmesh.ui.kit.Metal
import com.airmesh.ui.kit.QuietButton
import com.airmesh.ui.kit.WaitingFeather
import com.airmesh.ui.kit.WordMark
import com.airmesh.ui.kit.glass
import com.airmesh.ui.kit.goldBrush
import com.airmesh.ui.kit.rememberSeconds
import com.airmesh.ui.kit.runningLight
import com.airmesh.ui.kit.shrinksToFit
import com.airmesh.ui.kit.yields
import com.airmesh.ui.model.AccountWarning
import com.airmesh.ui.model.ChatLine
import com.airmesh.ui.model.ChatsState
import com.airmesh.ui.model.Neighbour
import com.airmesh.ui.model.OwnCard
import com.airmesh.ui.model.Presence
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlin.math.sin

class ChatsActions(
    val onOpen: (ChatLine) -> Unit = {},
    val onPerson: (Neighbour) -> Unit = {},
    val onDelete: (Long) -> Unit = {},
    /** To somebody whose public key the user has. */
    val onWrite: () -> Unit = {},
    val onOwnKey: () -> Unit = {},
    val onRadar: () -> Unit = {},
    val onFix: (Obstacle) -> Unit = {},
)

/** The list of conversations. The emblem stays hidden until the intro has put it down here. */
@Composable
fun ChatsScreen(
    state: ChatsState, card: OwnCard, landing: Landing, arrival: Arrival, beats: Flow<Unit>, padding: PaddingValues,
    actions: ChatsActions,
) {
    var deleting by remember { mutableStateOf<ChatLine?>(null) }
    var seenBefore by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(arrival, state.loaded) {
        if (arrival == Arrival.WAITING || !state.loaded) return@LaunchedEffect
        delay(1_500)
        seenBefore = true
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Header(state, landing, arrival, beats, actions.onRadar)
            MeanderLine(Modifier.padding(horizontal = 20.dp), lively = state.searching)
            ObstacleBanner(state.obstacle, actions.onFix, Modifier.padding(horizontal = 16.dp))
            WarningBanner(state.warning, card.name, Modifier.padding(horizontal = 16.dp))
            val empty = state.loaded && state.lines.isEmpty()
            // Alone, the own coin would look lost. The empty list has a button for the own key instead.
            if (!empty || state.nearby > 0) People(state.neighbours, card, arrival, seenBefore, actions)
            if (empty) {
                Empty(actions, padding, Modifier.weight(1f))
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(state.lines, key = { _, line -> line.id }) { index, line ->
                        val entrance = rememberEntrance(index + 2, arrival, seenBefore)
                        ChatCard(
                            line,
                            onClick = { actions.onOpen(line) },
                            onLongClick = { deleting = line },
                            modifier = Modifier.animateItem().graphicsLayer {
                                // Swings up into its place, as if hung up by the upper edge.
                                alpha = (entrance.value * 1.4f).coerceAtMost(1f)
                                translationY = (1 - entrance.value) * 46.dp.toPx()
                                rotationX = (1 - entrance.value) * -42f
                                cameraDistance = 12f
                            },
                        )
                    }
                }
            }
        }
        // The empty list has a button of its own.
        AnimatedVisibility(
            state.lines.isNotEmpty() && arrival != Arrival.WAITING,
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = (padding.calculateBottomPadding() - 6.dp).coerceAtLeast(0.dp)),
            enter = scaleIn(spring(0.5f, 300f)),
            exit = scaleOut(),
        ) { WriteButton(actions.onWrite) }
    }
    deleting?.let { line ->
        ConfirmDialog(
            title = stringResource(R.string.chat_delete_question, line.name),
            text = stringResource(R.string.chat_delete_text),
            confirm = stringResource(R.string.delete),
            onConfirm = { actions.onDelete(line.id) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun WriteButton(onClick: () -> Unit) {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val description = stringResource(R.string.chats_new)
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .yields(interaction, 0.1f)
            .size(60.dp)
            .runningLight(CircleShape, true)
            .clip(CircleShape)
            .drawBehind { drawRect(goldBrush(size, tilt.value)) }
            .clickable(interaction, indication = null, role = Role.Button) {
                touch.thump()
                onClick()
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Feather, null, Modifier.size(25.dp), tint = Palette.Ink) }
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
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .yields(interaction, 0.06f)
            .glass(CircleShape, if (state.nearby > 0) 0.8f else 0f)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onRadar)
            .padding(start = 9.dp, end = 13.dp, top = 9.dp, bottom = 9.dp),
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
            Modifier.shrinksToFit(),
            style = MaterialTheme.typography.labelMedium,
            color = if (state.nearby > 0) Palette.GoldLight else Palette.Sand,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WarningBanner(warning: AccountWarning?, name: String, modifier: Modifier) {
    // Whoever has read it does not need to see it again before the next start of the app.
    var read by rememberSaveable { mutableStateOf<AccountWarning?>(null) }
    Unfolding(warning.takeIf { it != read }, modifier) { shown ->
        val doubled = shown == AccountWarning.DOUBLED
        Banner(
            Icons.Users,
            stringResource(if (doubled) R.string.warning_doubled else R.string.warning_namesake, name),
            stringResource(if (doubled) R.string.warning_doubled_text else R.string.warning_namesake_text),
            alarming = doubled,
            button = stringResource(R.string.ok),
            onClick = { read = shown },
        )
    }
}

// The people around --------------------------------------------------------------------------------

/** The user and everybody who can be reached right now, one tap away. */
@Composable
private fun People(neighbours: List<Neighbour>, card: OwnCard, arrival: Arrival, seenBefore: Boolean, actions: ChatsActions) {
    val people = remember(neighbours) { neighbours.filter { it.isReachable } }
    val entrance = rememberEntrance(0, arrival, seenBefore)
    LazyRow(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp).graphicsLayer {
            alpha = entrance.value
            translationX = (1 - entrance.value) * 90.dp.toPx()
        },
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        item(key = "me") {
            PersonCoin(
                stringResource(R.string.key_mine_short), card.name, Icons.Key, actions.onOwnKey, stringResource(R.string.key_mine),
                own = true,
            )
        }
        items(people, key = { it.id }) { person ->
            PersonCoin(
                person.name, person.name, if (person.open) null else Icons.Lock, { actions.onPerson(person) },
                stringResource(R.string.write_to, person.name), Modifier.animateItem(), halo = haloOf(person.presence),
            )
        }
    }
}

@Composable
private fun PersonCoin(
    label: String, name: String, badge: ImageVector?, onClick: () -> Unit, description: String,
    modifier: Modifier = Modifier, halo: Halo = Halo.NONE, own: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .widthIn(76.dp, if (own) 124.dp else 76.dp)
            .yields(interaction, 0.08f)
            .clickable(interaction, indication = null, onClickLabel = description, role = Role.Button, onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Coin(name, size = 52.dp, metal = if (own) Metal.GOLD else Metal.of(name.lowercase()), halo = halo)
            if (badge != null) Badge(badge, Modifier.align(Alignment.BottomEnd).offset(3.dp, 2.dp))
        }
        Text(
            label,
            Modifier.padding(top = 6.dp, start = 3.dp, end = 3.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (own) Palette.GoldLight else Palette.Sand,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// The chats -------------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatCard(line: ChatLine, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier) {
    val touch = LocalTouch.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(26.dp)
    val news = line.unread > 0
    val lit by animateFloatAsState(if (news) 1f else 0f, spring(1f, 60f), label = "lit")
    Row(
        modifier
            .padding(horizontal = 14.dp)
            .yields(interaction)
            .fillMaxWidth()
            .runningLight(shape, news)
            .glass(shape, lit)
            .combinedClickable(
                interaction, indication = null,
                onClick = onClick,
                onLongClickLabel = stringResource(R.string.chat_delete),
                onLongClick = {
                    touch.thump()
                    onLongClick()
                },
            )
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box {
            Coin(line.name, Modifier.travels("coin-${line.id}"), size = 54.dp, halo = haloOf(line.presence))
            if (line.locked) Badge(Icons.Lock, Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Name(line, Modifier.weight(1f))
                Text(
                    shortTime(line.at),
                    Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (news) Palette.GoldLight else Palette.Dust,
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

/** Two people with the same name can only be told apart by their keys, so these are never cut off. */
@Composable
private fun Name(line: ChatLine, modifier: Modifier) = Row(modifier, Arrangement.spacedBy(9.dp)) {
    Text(
        line.name,
        Modifier.weight(1f, fill = false).alignByBaseline(),
        style = MaterialTheme.typography.titleLarge,
        color = Palette.Ivory,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    if (line.tag != null) {
        Text(
            "${line.tag}…",
            Modifier.alignByBaseline(),
            style = MaterialTheme.typography.labelLarge,
            color = Palette.Dust,
            maxLines = 1,
        )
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
private fun Empty(actions: ChatsActions, padding: PaddingValues, modifier: Modifier) {
    val seconds = rememberSeconds()
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WaitingFeather(
                Modifier.size(140.dp).graphicsLayer { translationY = sin(seconds.floatValue * 1.3f) * 5.dp.toPx() },
            )
            Spacer(Modifier.height(14.dp))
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
            Spacer(Modifier.height(24.dp))
            GoldButton(stringResource(R.string.chats_empty_button), actions.onWrite, Modifier.fillMaxWidth(), icon = Icons.Feather)
            Spacer(Modifier.height(12.dp))
            QuietButton(stringResource(R.string.key_mine), actions.onOwnKey, Modifier.fillMaxWidth(), Icons.Key)
            Spacer(Modifier.height(12.dp))
            QuietButton(stringResource(R.string.chats_empty_radar), actions.onRadar, Modifier.fillMaxWidth(), Icons.Radar)
        }
    }
}

fun haloOf(presence: Presence): Halo = when (presence) {
    Presence.Linked -> Halo.LINKED
    is Presence.Via -> Halo.AROUND
    else -> Halo.NONE
}
