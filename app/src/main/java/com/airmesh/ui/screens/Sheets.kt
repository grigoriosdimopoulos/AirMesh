package com.airmesh.ui.screens

import android.os.Build
import android.view.View
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.airmesh.R
import com.airmesh.ui.SpeakingOn
import com.airmesh.ui.kit.Coin
import com.airmesh.ui.kit.GoldButton
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.KeyCard
import com.airmesh.ui.kit.Metal
import com.airmesh.ui.kit.Panel
import com.airmesh.ui.kit.QuietButton
import com.airmesh.ui.kit.TURN
import com.airmesh.ui.kit.drawWing
import com.airmesh.ui.kit.easeInOut
import com.airmesh.ui.kit.goldTone
import com.airmesh.ui.kit.mix
import com.airmesh.ui.kit.rememberSeconds
import com.airmesh.ui.kit.stretch
import com.airmesh.ui.model.Bubble
import com.airmesh.ui.model.ConversationState
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.sin

/** A panel that slides in from below. [content] gets a function that closes it with its animation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoldSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit) {
    if (!keyboardHasLeft()) return
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    KeptUp(sheet) { leaving }
    ModalBottomSheet(
        {
            leaving = true
            onDismiss()
        },
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = Palette.Obsidian,
        contentColor = Palette.Ivory,
        scrimColor = Palette.Night.copy(alpha = 0.72f),
        dragHandle = {
            Box(Modifier.padding(vertical = 12.dp).size(40.dp, 4.dp).background(Palette.GoldDeep, CircleShape))
        },
    ) {
        DarkBars()
        KeyboardGoesFirst()
        SpeakingOn {
            Column(
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, bottom = 24.dp),
            ) {
                content { then ->
                    leaving = true
                    scope.launch { sheet.hide() }.invokeOnCompletion {
                        onDismiss()
                        then()
                    }
                }
            }
        }
    }
}

/**
 * Whether the keyboard of the page below is out of the way. Until then it is sent away, and the
 * sheet waits.
 *
 * The window of a sheet is told about a keyboard that is on its way out as if it would stay, so the
 * sheet rises above it. A third of a second later Android takes that back in one step, which is
 * about the time the sheet needs to arrive, and a sheet that is moved at that moment is lost: see
 * [KeptUp].
 */
@Composable
private fun keyboardHasLeft(): Boolean {
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    var left by remember { mutableStateOf(keyboard.getBottom(density) == 0) }
    if (left) return true
    val hands = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    LaunchedEffect(Unit) {
        focus.clearFocus()
        hands?.hide()
        // Not every keyboard tells when it is gone.
        withTimeoutOrNull(KEYBOARD_LEAVES_MS) { snapshotFlow { keyboard.getBottom(density) }.first { it == 0 } }
        left = true
    }
    return false
}

/**
 * Brings a sheet back that Material has lost.
 *
 * When the room for a sheet changes in the very frame in which it arrives, because a keyboard comes
 * or goes or because what it shows grows, Material 1.3 leaves it where it was and takes it for
 * closed. It can no longer be dragged or tapped away, and at the next change it drops out of sight
 * without telling anybody. Its window stays, with nothing in it, and takes every touch. The same
 * happens to a sheet on its way out, which then counts as open and is never taken away.
 *
 * So a sheet that lies still without being open, and that nobody has closed, is opened again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeptUp(sheet: SheetState, leaving: () -> Boolean) {
    LaunchedEffect(sheet) {
        // Where it is belongs to it: as long as it moves, somebody is taking care of it.
        snapshotFlow { listOf(sheet.currentValue, sheet.targetValue, sheet.hasExpandedState, runCatching { sheet.requireOffset() }.getOrNull()) }
            .collectLatest {
                val open = sheet.currentValue == SheetValue.Expanded && sheet.targetValue == SheetValue.Expanded
                // Before it has been measured it is nowhere yet.
                if (open || !sheet.hasExpandedState) return@collectLatest
                delay(LOST_AFTER_MS)
                // Not in here: this is started again with every step the sheet takes. And when a finger
                // holds the sheet, the finger wins and this ends without a trace.
                if (!leaving()) launch { sheet.show() }
            }
    }
}

private const val KEYBOARD_LEAVES_MS = 500L
private const val LOST_AFTER_MS = 250L

/**
 * "Back" puts the keyboard away and leaves the sheet where it is, with what was typed into it.
 *
 * Since Android 13 a window is asked who takes care of "back", and whoever answered with the most
 * weight, and among those last, is the one. Material 1.3 answers for the sheet with more weight than
 * the keyboard has, so the sheet used to go while the keyboard was still up. This answers with the
 * same weight for as long as a keyboard is there, which is later than Material and so comes first.
 */
@Composable
private fun KeyboardGoesFirst() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val view = LocalView.current
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    val hands = LocalSoftwareKeyboardController.current
    val up by remember(keyboard, density) { derivedStateOf { keyboard.getBottom(density) > 0 } }
    DisposableEffect(view, up) {
        val forget = if (up) {
            BackFirst.ask(view) {
                hands?.hide()
                BackFirst.putAway(view)
            }
        } else {
            null
        }
        onDispose { forget?.invoke() }
    }
}

/** Apart from the rest, so that an older Android never gets to see what it does not know. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object BackFirst {
    /** Has [onBack] called in place of whatever else the window of [view] would do. Returns how to take that back. */
    fun ask(view: View, onBack: () -> Unit): (() -> Unit)? {
        val window = view.findOnBackInvokedDispatcher() ?: return null
        val callback = OnBackInvokedCallback(onBack)
        window.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
        return { window.unregisterOnBackInvokedCallback(callback) }
    }

    /**
     * Sends the keyboard away by asking the window of [view] itself. Compose is asked as well, but it only
     * does so while it knows of a field that is being written in.
     */
    fun putAway(view: View) {
        view.windowInsetsController?.hide(android.view.WindowInsets.Type.ime())
    }
}

/**
 * The sheet is a window of its own. On a phone with a bright theme Android would put a white bar
 * below it, and symbols above it that nobody can see.
 */
@Composable
private fun DarkBars() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
    }
}

/** Everything that is known about how one message got from one phone to the other. */
@Composable
fun JourneySheet(bubble: Bubble, name: String, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val you = stringResource(R.string.you)
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    GoldSheet(onDismiss) { close ->
        Text(stringResource(R.string.journey_title), style = MaterialTheme.typography.headlineSmall)
        Route(
            stops = if (bubble.outgoing) listOf(you) + bubble.path + name else listOf(name) + bubble.path + you,
            step = bubble.step,
            modifier = Modifier.padding(vertical = 18.dp),
        )
        Fact(Icons.Feather, stringResource(R.string.journey_written), fullTime(bubble.at))
        when {
            bubble.outgoing && bubble.step == 0 -> Fact(Icons.Clock, stringResource(R.string.journey_waiting))
            bubble.outgoing && bubble.step == 1 -> Fact(Icons.Route, stringResource(R.string.journey_travelling))
            bubble.path.isEmpty() -> Fact(Icons.Route, stringResource(R.string.journey_direct))
            else -> Fact(Icons.Route, pluralStringResource(R.plurals.journey_carried, bubble.path.size, bubble.path.size))
        }
        bubble.deliveredAt?.let { Fact(Icons.Check, stringResource(R.string.journey_delivered), fullTime(it)) }
        if (bubble.outgoing) bubble.readAt?.let { Fact(Icons.Eye, stringResource(R.string.journey_read), fullTime(it)) }
        Fact(Icons.Lock, stringResource(R.string.journey_sealed))
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuietButton(
                stringResource(if (copied) R.string.copied else R.string.copy),
                {
                    clipboard.setText(AnnotatedString(bubble.text))
                    copied = true
                },
                Modifier.weight(1f),
                if (copied) Icons.Check else Icons.Copy,
            )
            QuietButton(stringResource(R.string.delete), { close(onDelete) }, Modifier.weight(1f), Icons.Trash)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Fact(icon: ImageVector, text: String, time: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = Palette.Gold)
        FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween) {
            Text(text, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Sand)
            if (time != null) Text(time, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The phones a message passed, with a winged spark that flies the same way again and again. */
@Composable
private fun Route(stops: List<String>, step: Int, modifier: Modifier) {
    val seconds = rememberSeconds()
    val stopWidth = 78.dp
    val gap = 26.dp
    val coin = 54.dp
    Box(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val y = coin.toPx() / 2 + 14.dp.toPx()
            val stride = (stopWidth + gap).toPx()
            val first = size.width / 2 - stride * (stops.size - 1) / 2
            drawRoute(y, first, stride, stops.size, step, seconds.floatValue)
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            stops.forEachIndexed { index, stop ->
                val end = index == 0 || index == stops.lastIndex
                Column(Modifier.width(stopWidth), horizontalAlignment = Alignment.CenterHorizontally) {
                    val you = stop == stringResource(R.string.you)
                    Box(Modifier.height(coin), contentAlignment = Alignment.Center) {
                        if (you) Coin(stop, size = if (end) coin else 42.dp, metal = Metal.GOLD)
                        else Coin(stop, size = if (end) coin else 42.dp)
                    }
                    Text(
                        stop,
                        Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (end) Palette.Ivory else Palette.Sand,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawRoute(y: Float, first: Float, stride: Float, stops: Int, step: Int, time: Float) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx()), -time * 12.dp.toPx() % 10.dp.toPx())
    val arrived = step >= 2
    val last = first + stride * (stops - 1)
    drawLine(
        if (arrived) Palette.Gold else Palette.GoldDeep, Offset(first, y), Offset(last, y), 1.6.dp.toPx(), StrokeCap.Round,
        if (arrived) null else dash,
    )
    if (step == 0) return
    // On the way it only gets as far as the other phones, which nobody can look into.
    val round = 1.1f + 0.55f * stops
    val at = (time % round / round).stretch(0.05f, 0.85f)
    val reach = if (arrived) last else mix(first, last, 0.72f)
    val fade = sin(at * TURN / 2).coerceAtMost(0.5f) * 2
    for (index in 10 downTo 0) {
        val behind = easeInOut((at - index * 0.014f).coerceAtLeast(0f))
        val share = 1 - index / 10f
        drawCircle(
            goldTone(0.4f + 0.6f * share), (0.8f + 3f * share).dp.toPx(), Offset(mix(first, reach, behind), y),
            alpha = share * fade,
        )
    }
    val head = Offset(mix(first, reach, easeInOut(at)), y)
    drawWing(head, 19.dp.toPx(), 1f, time * 22f, 1.7f, alpha = fade)
    drawWing(head, 19.dp.toPx(), 1f, time * 22f, 1.7f, mirrored = true, alpha = fade)
}

/** Who this is, how to reach them and which public key they have. */
@Composable
fun ChatInfoSheet(state: ConversationState, onUnlock: () -> Unit, onConfirm: () -> Unit, onDeleteChat: () -> Unit, onDismiss: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    GoldSheet(onDismiss) { close ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Coin(state.name, size = 104.dp, halo = haloOf(state.presence))
            Text(
                state.name,
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Text(presenceText(state.presence), style = MaterialTheme.typography.bodyMedium, color = Palette.Sand)
            if (state.key != null) {
                KeyCard(
                    state.name, state.key, stringResource(R.string.key_label), stringResource(R.string.key_back_other),
                    Modifier.padding(top = 20.dp, bottom = 16.dp),
                )
                KeyOrigin(state, onConfirm)
            } else {
                Panel(Modifier.padding(vertical = 22.dp)) {
                    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                        Icon(Icons.Lock, null, Modifier.size(24.dp), tint = Palette.Gold)
                        Text(
                            stringResource(R.string.chat_locked_text),
                            style = MaterialTheme.typography.bodyMedium, color = Palette.Sand, textAlign = TextAlign.Center,
                        )
                        GoldButton(stringResource(R.string.chat_locked_button), { close(onUnlock) }, icon = Icons.Key)
                    }
                }
            }
        }
        QuietButton(stringResource(R.string.chat_delete), { asking = true }, Modifier.fillMaxWidth().padding(top = 18.dp), Icons.Trash)
        if (asking) {
            ConfirmDialog(
                title = stringResource(R.string.chat_delete_question, state.name),
                text = stringResource(R.string.chat_delete_text),
                confirm = stringResource(R.string.delete),
                onConfirm = { close(onDeleteChat) },
                onDismiss = { asking = false },
            )
        }
    }
}

/** Whether the user has this key from its owner. If not, somebody else could have written under that name. */
@Composable
private fun KeyOrigin(state: ConversationState, onConfirm: () -> Unit) = AnimatedContent(state.confirmed, label = "origin") { confirmed ->
    Column(
        Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(if (confirmed) Icons.Shield else Icons.Info, null, Modifier.size(20.dp), tint = Palette.Gold)
            Text(
                stringResource(if (confirmed) R.string.key_confirmed else R.string.key_unconfirmed),
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodySmall, color = Palette.Sand,
            )
        }
        if (!confirmed) QuietButton(stringResource(R.string.key_confirm), onConfirm, icon = Icons.Check)
    }
}
