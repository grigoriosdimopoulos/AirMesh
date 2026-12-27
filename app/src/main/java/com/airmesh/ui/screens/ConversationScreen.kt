package com.airmesh.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.airmesh.R
import com.airmesh.bluetooth.Obstacle
import com.airmesh.language.Dates
import com.airmesh.ui.kit.Coin
import com.airmesh.ui.kit.DeliveryMark
import com.airmesh.ui.kit.GoldButton
import com.airmesh.ui.kit.GoldField
import com.airmesh.ui.kit.Halo
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.LocalCalm
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.MeanderLine
import com.airmesh.ui.kit.Ripples
import com.airmesh.ui.kit.RoundButton
import com.airmesh.ui.kit.SendButton
import com.airmesh.ui.kit.WaitingFeather
import com.airmesh.ui.kit.WritingFeather
import com.airmesh.ui.kit.glass
import com.airmesh.ui.kit.goldFrame
import com.airmesh.ui.kit.nightSky
import com.airmesh.ui.kit.runningLight
import com.airmesh.ui.kit.shrinksToFit
import com.airmesh.ui.kit.sparks
import com.airmesh.ui.kit.stretch
import com.airmesh.ui.kit.sweepBrush
import com.airmesh.ui.kit.winged
import com.airmesh.ui.kit.yields
import com.airmesh.ui.model.Bubble
import com.airmesh.ui.model.ConversationState
import com.airmesh.ui.model.KeyCheck
import com.airmesh.ui.model.KeyTarget
import com.airmesh.ui.model.Presence
import com.airmesh.ui.rememberDates
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.launch
import kotlin.math.ceil

class ConversationActions(
    val onBack: () -> Unit,
    val onInput: (String) -> Unit,
    val onSend: () -> Unit,
    val onDeleteMessage: (String) -> Unit,
    val onDeleteChat: () -> Unit,
    /** Whether a text is the public key of the other one. */
    val onCheck: suspend (String) -> KeyCheck,
    val onUnlock: (key: String) -> Unit,
    /** The user has compared the key with the one its owner has. */
    val onConfirmKey: () -> Unit,
    val onFix: (Obstacle) -> Unit,
)

@Composable
fun ConversationScreen(chatId: Long, state: ConversationState, input: String, actions: ConversationActions) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var showInfo by rememberSaveable { mutableStateOf(false) }
    var unlocking by rememberSaveable { mutableStateOf(false) }
    // Without a key nothing can be sealed for the other one.
    val locked = state.loaded && state.key == null
    Column(Modifier.fillMaxSize().nightSky(0.55f).statusBarsPadding()) {
        Header(chatId, state, actions.onBack) { showInfo = true }
        MeanderLine(lively = state.presence == Presence.Linked)
        ObstacleBanner(state.obstacle, actions.onFix, Modifier.padding(horizontal = 12.dp))
        Box(Modifier.weight(1f)) {
            Messages(state) { selected = it }
            if (state.loaded && state.bubbles.isEmpty()) EmptyConversation(state, Modifier.align(Alignment.Center))
        }
        AnimatedContent(
            state.loaded to locked,
            contentKey = { it.second },
            transitionSpec = {
                // It has always been locked. This phone only had to look first.
                if (!initialState.first) EnterTransition.None togetherWith ExitTransition.None
                else (slideInVertically(spring(0.8f, 260f)) { it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut())
            },
            label = "input",
        ) { (_, locked) -> if (locked) LockedBar { unlocking = true } else InputBar(input, actions) }
    }
    state.bubbles.firstOrNull { it.id == selected }?.let { bubble ->
        JourneySheet(
            bubble, state.name,
            onDelete = { actions.onDeleteMessage(bubble.id) },
            onDismiss = { selected = null },
        )
    }
    if (showInfo) ChatInfoSheet(state, { unlocking = true }, actions.onConfirmKey, actions.onDeleteChat) { showInfo = false }
    if (unlocking) {
        KeySheet(
            KeyTarget.Chat(state.name), actions.onCheck,
            onOpen = { key, _ -> actions.onUnlock(key) },
            onDismiss = { unlocking = false },
        )
    }
}

@Composable
private fun Header(chatId: Long, state: ConversationState, onBack: () -> Unit, onInfo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val interaction = remember { MutableInteractionSource() }
        RoundButton(Icons.Back, stringResource(R.string.back), onBack)
        Row(
            Modifier
                .weight(1f)
                .yields(interaction, 0.02f)
                .clickable(
                    interaction, indication = null,
                    onClickLabel = stringResource(R.string.chat_info, state.name), role = Role.Button, onClick = onInfo,
                )
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val delivered = if (state.loaded) state.bubbles.count { it.outgoing && it.step >= 2 } else null
            Ripples(delivered) {
                Coin(state.name, Modifier.travels("coin-$chatId"), size = 46.dp, halo = haloOf(state.presence))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    state.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = Palette.Ivory,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AnimatedContent(
                    when {
                        !state.loaded -> ""
                        state.typing -> stringResource(R.string.presence_typing)
                        else -> presenceText(state.presence)
                    },
                    transitionSpec = {
                        // Without clipping, or the line would be uncovered from one side.
                        (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) using
                            SizeTransform(clip = false)
                    },
                    label = "presence",
                ) { text ->
                    Text(
                        text,
                        Modifier.shrinksToFit(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (haloOf(state.presence) == Halo.NONE) Palette.Dust else Palette.GoldLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (state.loaded) {
            // A key that came with a message could be that of somebody who only uses the name.
            RoundButton(
                if (state.key == null) Icons.Lock else if (state.confirmed) Icons.Shield else Icons.Info,
                stringResource(
                    when {
                        state.key == null -> R.string.chat_locked_button
                        state.confirmed -> R.string.key_confirmed
                        else -> R.string.key_unconfirmed_short
                    },
                ),
                onInfo,
                tint = if (state.confirmed) Palette.Gold else Palette.Dust,
            )
        }
    }
}

// Messages -----------------------------------------------------------------------------------

private sealed interface Entry {
    val key: String

    /** [last] closes a group of messages by the same person, which is where the time is shown. */
    data class Message(val bubble: Bubble, val first: Boolean, val last: Boolean) : Entry {
        override val key get() = bubble.id
    }

    data class DayLine(val at: Long) : Entry {
        override val key get() = "day ${Dates.dayOf(at)}"
    }

    data object UnreadLine : Entry {
        override val key get() = "unread"
    }
}

/** Newest first, because the list grows from the bottom. */
private fun entriesOf(bubbles: List<Bubble>, firstUnread: String?): List<Entry> = buildList {
    bubbles.forEachIndexed { index, bubble ->
        val before = bubbles.getOrNull(index - 1)
        val after = bubbles.getOrNull(index + 1)
        if (before == null || Dates.dayOf(before.at) != Dates.dayOf(bubble.at)) add(Entry.DayLine(bubble.at))
        if (bubble.id == firstUnread) add(Entry.UnreadLine)
        add(Entry.Message(bubble, !isGroup(before, bubble) || bubble.id == firstUnread, !isGroup(bubble, after)))
    }
}.asReversed()

private fun isGroup(a: Bubble?, b: Bubble?): Boolean =
    a != null && b != null && a.outgoing == b.outgoing && b.at - a.at < 5 * 60_000 && Dates.dayOf(a.at) == Dates.dayOf(b.at)

@Composable
private fun Messages(state: ConversationState, onSelect: (String) -> Unit) {
    val entries = remember(state.bubbles, state.firstUnread) { entriesOf(state.bubbles, state.firstUnread) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Whatever was there when the chat was opened stays where it is, only news comes flying.
    val settled = remember { HashSet<String>() }
    var opened by remember { mutableStateOf(false) }
    if (!opened && state.loaded) {
        state.bubbles.mapTo(settled) { it.id }
        opened = true
    }
    val newest = state.bubbles.lastOrNull()
    val nearEnd by remember { derivedStateOf { list.firstVisibleItemIndex < 3 } }
    var known by remember { mutableStateOf<String?>(null) }
    if (newest != null && newest.id != known) {
        // Before the list is measured, otherwise it would hold on to the message it shows now.
        if (known != null && newest.id !in settled && (newest.outgoing || nearEnd)) list.requestScrollToItem(0)
        known = newest.id
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        ) {
            if (state.typing) item(key = "typing", contentType = "typing") { TypingBubble(Modifier.appears(this)) }
            items(entries, key = { it.key }, contentType = { it::class }) { entry ->
                when (entry) {
                    is Entry.Message -> MessageRow(
                        entry,
                        flies = opened && settled.add(entry.bubble.id),
                        onClick = { onSelect(entry.bubble.id) },
                        modifier = Modifier.appears(this),
                    )
                    is Entry.DayLine -> Divider(dayTitle(entry.at), Modifier.appears(this))
                    Entry.UnreadLine -> Divider(stringResource(R.string.unread_line), Modifier.appears(this), bright = true)
                }
            }
        }
        AnimatedVisibility(
            !nearEnd,
            Modifier.align(Alignment.BottomEnd).padding(14.dp),
            enter = scaleIn(spring(0.6f, 400f)) + fadeIn(),
            exit = scaleOut() + fadeOut(),
        ) {
            RoundButton(
                Icons.ArrowUp, stringResource(R.string.to_newest), { scope.launch { list.animateScrollToItem(0) } },
                Modifier
                    .background(Palette.Onyx, CircleShape)
                    .goldFrame(CircleShape)
                    .graphicsLayer { rotationZ = 180f },
                tint = Palette.GoldLight,
            )
        }
    }
}

/** Older messages make room smoothly. Appearing itself is up to the message. */
private fun Modifier.appears(scope: LazyItemScope): Modifier = with(scope) {
    animateItem(fadeInSpec = null, placementSpec = spring(0.86f, 380f), fadeOutSpec = tween(180))
}

@Composable
private fun Divider(text: String, modifier: Modifier, bright: Boolean = false) {
    val color = if (bright) Palette.GoldLight else Palette.Dust
    Row(
        modifier.fillMaxWidth().padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val line = Modifier.weight(1f).height(1.dp)
        val strength = if (bright) 0.8f else 0.35f
        Box(line.background(Brush.horizontalGradient(listOf(Palette.Gold.copy(alpha = 0f), Palette.Gold.copy(alpha = strength)))))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
        Box(line.background(Brush.horizontalGradient(listOf(Palette.Gold.copy(alpha = strength), Palette.Gold.copy(alpha = 0f)))))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(entry: Entry.Message, flies: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val bubble = entry.bubble
    val calm = LocalCalm.current
    val dates = rememberDates()
    val touch = LocalTouch.current
    val flight = remember { Animatable(if (flies) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (flight.value < 1f) flight.animateTo(1f, tween(if (calm) 220 else 760, easing = LinearEasing))
    }
    val flying by remember { derivedStateOf { flight.value < 1f } }
    val dust = remember { if (flies && !calm) sparks(16, bubble.id.hashCode()) else emptyList() }
    // The time is written down once the message has landed.
    val landed = Modifier.graphicsLayer { alpha = flight.value.stretch(0.72f, 1f) }
    val shape = bubbleShape(bubble.outgoing, entry.first, entry.last)
    Row(
        // Passes in front of the messages it flies over.
        modifier.zIndex(if (flying) 1f else 0f).fillMaxWidth().padding(top = if (entry.first) 9.dp else 2.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp, if (bubble.outgoing) Alignment.End else Alignment.Start),
    ) {
        if (bubble.outgoing) {
            Column(landed.widthIn(min = 44.dp).padding(bottom = 3.dp), horizontalAlignment = Alignment.End) {
                if (entry.last) Time(dates.time(bubble.at))
                DeliveryMark(bubble.step, stepText(bubble.step), height = 13.dp)
            }
        }
        val fly = when {
            calm -> Modifier.graphicsLayer { alpha = flight.value }
            bubble.outgoing -> Modifier.winged({ flight.value }, 46.dp, 92.dp, dust)
            else -> Modifier.winged({ flight.value }, (-150).dp, (-240).dp, dust)
        }
        SnugText(
            bubble.text,
            Modifier
                .weight(1f, fill = false)
                .widthIn(max = 480.dp)
                .then(fly)
                .then(if (bubble.outgoing) Modifier.ownMetal(shape, bubble.step) else Modifier.darkGlass(shape))
                .clip(shape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        touch.thump()
                        onClick()
                    },
                )
                .padding(horizontal = 15.dp, vertical = 9.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = if (bubble.outgoing) Palette.Ink else Palette.Ivory,
        )
        if (!bubble.outgoing) {
            // Keeps the bubbles from growing over the whole width.
            Box(landed.widthIn(min = 44.dp).padding(bottom = 3.dp)) { if (entry.last) Time(dates.time(bubble.at)) }
        }
    }
}

/** Text with line breaks normally takes the whole width it can get. This one ends where its longest line ends. */
@Composable
private fun SnugText(text: String, modifier: Modifier, style: TextStyle, color: Color) {
    // Not a state, because it is written while measuring and read right after.
    val result = remember { arrayOfNulls<TextLayoutResult>(1) }
    Text(
        text,
        modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val lines = result[0]?.takeIf { it.lineCount > 1 }
            if (lines == null) {
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            } else {
                val left = (0 until lines.lineCount).minOf(lines::getLineLeft).toInt()
                val right = ceil((0 until lines.lineCount).maxOf(lines::getLineRight)).toInt()
                val width = (right - left).coerceIn(constraints.minWidth, placeable.width)
                layout(width, placeable.height) { placeable.place(-left, 0) }
            }
        },
        style = style,
        color = color,
        onTextLayout = { result[0] = it },
    )
}

@Composable
private fun Time(text: String) = Text(text, style = MaterialTheme.typography.labelSmall, color = Palette.Dust)

private fun bubbleShape(outgoing: Boolean, first: Boolean, last: Boolean): Shape {
    val round = 21.dp
    val near = 7.dp
    val top = if (first) round else near
    val bottom = if (last) 4.dp else near
    return if (outgoing) RoundedCornerShape(round, top, bottom, round) else RoundedCornerShape(top, round, round, bottom)
}

/**
 * All own messages are cut from the same sheet of gold: it is as high as the screen and stands
 * still, so its reflections move over the messages while scrolling. When a message gets further,
 * a light runs over it.
 */
@Composable
private fun Modifier.ownMetal(shape: Shape, step: Int): Modifier {
    val sheet = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val top = remember { mutableFloatStateOf(0f) }
    val light = remember { Animatable(-1f) }
    var shownStep by remember { mutableStateOf(step) }
    LaunchedEffect(step) {
        if (step > shownStep && step >= 2) {
            light.snapTo(0f)
            light.animateTo(1f, tween(900))
            light.snapTo(-1f)
        }
        shownStep = step
    }
    return onGloballyPositioned { top.floatValue = it.positionInRoot().y }
        .clip(shape)
        .drawWithContent {
            val from = -top.floatValue
            drawRect(
                Brush.linearGradient(
                    0f to Palette.Gold,
                    0.22f to Palette.GoldLight,
                    0.42f to Palette.Gold,
                    0.68f to Palette.GoldLight,
                    1f to Palette.Gold,
                    start = Offset(0f, from),
                    end = Offset(size.width.coerceAtLeast(1f) * 0.6f, from + sheet),
                ),
            )
            drawContent()
            if (light.value >= 0f) drawRect(sweepBrush(size, light.value))
        }
}

private fun Modifier.darkGlass(shape: Shape): Modifier =
    clip(shape).background(Brush.verticalGradient(listOf(Palette.Smoke, Palette.Onyx))).goldFrame(shape, 0.55f)

@Composable
private fun TypingBubble(modifier: Modifier) {
    val shape = bubbleShape(outgoing = false, first = true, last = true)
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, spring(0.6f, 320f)) }
    Box(
        modifier
            .padding(top = 9.dp)
            .graphicsLayer {
                alpha = shown.value.coerceIn(0f, 1f)
                scaleX = 0.7f + 0.3f * shown.value
                scaleY = scaleX
                transformOrigin = TransformOrigin(0f, 1f)
            }
            .darkGlass(shape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) { WritingFeather() }
}

@Composable
private fun EmptyConversation(state: ConversationState, modifier: Modifier) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 40.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        WaitingFeather(Modifier.size(130.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.conversation_empty, state.name),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(
                if (haloOf(state.presence) == Halo.NONE) R.string.conversation_empty_far else R.string.conversation_empty_near,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Sand,
            textAlign = TextAlign.Center,
        )
    }
}

/** Takes the place of the input until the public key of the other one is there. */
@Composable
private fun LockedBar(onUnlock: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .background(Brush.verticalGradient(listOf(Palette.Obsidian.copy(alpha = 0.4f), Palette.Obsidian)))
        .navigationBarsPadding()
        .padding(12.dp),
    horizontalArrangement = Arrangement.Center,
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier.widthIn(max = 520.dp).fillMaxWidth().runningLight(shape, true).glass(shape, 0.5f).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.chat_locked_text),
            style = MaterialTheme.typography.bodyMedium, color = Palette.Sand, textAlign = TextAlign.Center,
        )
        GoldButton(stringResource(R.string.chat_locked_button), onUnlock, Modifier.fillMaxWidth(), icon = Icons.Key)
    }
}

@Composable
private fun InputBar(input: String, actions: ConversationActions) {
    val lift by animateFloatAsState(if (input.isBlank()) 0f else 1f, spring(0.7f, 300f), label = "lift")
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    Brush.verticalGradient(
                        listOf(Palette.Obsidian.copy(alpha = 0.4f + 0.3f * lift.coerceIn(0f, 1f)), Palette.Obsidian),
                    ),
                )
            }
            .navigationBarsPadding()
            .imePadding()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GoldField(
            input,
            actions.onInput,
            stringResource(R.string.write_hint),
            Modifier.weight(1f),
            singleLine = false,
            maxLines = 6,
            minHeight = 48.dp,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        SendButton(input.isNotBlank(), stringResource(R.string.send), actions.onSend)
    }
}
