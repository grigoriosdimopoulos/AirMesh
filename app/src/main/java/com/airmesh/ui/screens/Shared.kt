package com.airmesh.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.airmesh.R
import com.airmesh.bluetooth.Obstacle
import com.airmesh.ui.SpeakingOn
import com.airmesh.ui.kit.Caduceus
import com.airmesh.ui.kit.CaduceusPose
import com.airmesh.ui.kit.Glide
import com.airmesh.ui.kit.GoldButton
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.QuietButton
import com.airmesh.ui.kit.glass
import com.airmesh.ui.kit.goldFrame
import com.airmesh.ui.kit.rememberSeconds
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.sin

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalScreenScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }
val LocalStageScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Lets an element fly from its place on one screen to the one with the same [key] on the next. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.travels(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val screen = LocalScreenScope.current ?: return this
    return with(shared) {
        sharedElement(rememberSharedContentState(key), screen, boundsTransform = { _, _ -> spring(0.82f, 320f) })
    }
}

/** Lets the emblem and the name fly along when the welcome makes room for the app. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.changesStage(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val stage = LocalStageScope.current ?: return this
    return with(shared) {
        sharedBounds(
            rememberSharedContentState(key), stage,
            boundsTransform = { _, _ -> tween(820, easing = Glide) },
            resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(),
        )
    }
}

private class Page(override val transition: Transition<EnterExitState>) : AnimatedVisibilityScope

/**
 * The scope of a page that is a part of [outer]: what is on it is only there as long as both of them
 * are. Two elements with the same key must never claim to be there at the same time, or they fight
 * over the place forever.
 */
@Composable
fun AnimatedVisibilityScope.within(outer: AnimatedVisibilityScope?): AnimatedVisibilityScope {
    if (outer == null) return this
    fun both(a: EnterExitState, b: EnterExitState) = when {
        a == b -> a
        a == EnterExitState.PostExit || b == EnterExitState.PostExit -> EnterExitState.PostExit
        else -> EnterExitState.PreEnter
    }
    val state = remember { MutableTransitionState(both(transition.currentState, outer.transition.currentState)) }
    state.targetState = both(transition.targetState, outer.transition.targetState)
    val page = rememberTransition(state, "page")
    return remember(page) { Page(page) }
}

/**
 * Keeps all of this above the keyboard while something in it is being typed. By itself Android only
 * looks after the field with the cursor, and the button below it disappears.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.staysAboveKeyboard(): Modifier {
    val view = remember { BringIntoViewRequester() }
    var typing by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    // Again for every step of the keyboard on its way up, and whenever something unfolds.
    LaunchedEffect(typing, keyboard, size) {
        if (!typing || keyboard == 0) return@LaunchedEffect
        view.bringIntoView()
        // The screen may only shrink at the end of this frame, and nothing follows the last step.
        withFrameNanos { }
        view.bringIntoView()
    }
    return bringIntoViewRequester(view).onFocusChanged { typing = it.hasFocus }.onSizeChanged { size = it }
}

/** The staff on top of the screen. Its wings beat whenever something flies through the mesh. */
@Composable
fun LivingEmblem(beats: Flow<Unit>, modifier: Modifier = Modifier) {
    val seconds = rememberSeconds()
    val strength = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    suspend fun beat() {
        strength.snapTo(1f)
        strength.animateTo(0f, tween(1300, easing = LinearEasing))
    }
    LaunchedEffect(beats) { beats.collectLatest { beat() } }
    Caduceus(
        pose = {
            val time = seconds.floatValue
            val glint = time % 7f - 2f
            CaduceusPose(
                wings = 0.95f + 0.05f * sin(time * 1.4f),
                beat = time * 17f,
                beatSize = strength.value * 1.3f,
                glint = if (glint in 0f..1f) glint else -1f,
            )
        },
        modifier = modifier.clickable(remember { MutableInteractionSource() }, indication = null) {
            scope.launch { beat() }
        },
    )
}

/** Tells what keeps the mesh from working and offers to fix it. */
@Composable
fun ObstacleBanner(obstacle: Obstacle?, onFix: (Obstacle) -> Unit, modifier: Modifier = Modifier) =
    Unfolding(obstacle, modifier) { shown ->
        val texts = textsOf(shown)
        val icon = when (shown) {
            Obstacle.BLUETOOTH_OFF -> Icons.BluetoothOff
            Obstacle.LOCATION_OFF -> Icons.LocationOff
            else -> Icons.Alert
        }
        Banner(
            icon, stringResource(texts.title), stringResource(texts.text), alarming = true,
            button = texts.button?.let { stringResource(it) }, onClick = { onFix(shown) },
        )
    }

/** Shows [content] as long as there is something to show, which it also remembers while it folds away. */
@Composable
fun <T : Any> Unfolding(value: T?, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    var last by remember { mutableStateOf(value) }
    if (value != null) last = value
    AnimatedVisibility(
        value != null, modifier,
        enter = expandVertically(spring(0.8f, 300f)) + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) { last?.let { content(it) } }
}

@Composable
fun Banner(
    icon: ImageVector, title: String, text: String, alarming: Boolean = false, button: String? = null, onClick: () -> Unit = {},
) {
    val shape = RoundedCornerShape(22.dp)
    val tone = if (alarming) Palette.Terracotta else Palette.Gold
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .glass(shape)
            .background(tone.copy(alpha = if (alarming) 0.14f else 0.07f))
            .padding(start = 16.dp, top = 12.dp, end = 10.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // On small screens and with large letters the button gets a line of its own.
        val roomy = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale > 340
        val action = @Composable { if (button != null) QuietButton(button, onClick) }
        Icon(icon, null, Modifier.size(24.dp), tint = tone)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Palette.Ivory)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.Sand)
            if (!roomy) Box(Modifier.padding(top = 8.dp)) { action() }
        }
        if (roomy) action()
    }
}

/** A question in the middle of the screen. */
@Composable
fun GoldDialog(
    title: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
    enabled: Boolean = true, content: @Composable () -> Unit,
) {
    // Left to itself, Android tries out several widths whenever something in the dialog changes.
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        SpeakingOn {
            val shape = RoundedCornerShape(30.dp)
            val width = (LocalConfiguration.current.screenWidthDp.dp - 56.dp).coerceAtMost(400.dp)
            val shown = remember { Animatable(0f) }
            LaunchedEffect(Unit) { shown.animateTo(1f, spring(0.62f, 380f)) }
            Column(
                Modifier
                    .width(width)
                    .graphicsLayer {
                        alpha = (shown.value * 1.6f).coerceIn(0f, 1f)
                        scaleX = 0.86f + 0.14f * shown.value
                        scaleY = scaleX
                    }
                    .clip(shape)
                    .background(Palette.Onyx)
                    .goldFrame(shape, 1.3f)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = Palette.Ivory)
                content()
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    QuietButton(stringResource(R.string.cancel), onDismiss)
                    GoldButton(confirm, onConfirm, enabled = enabled)
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    fun answer() {
        onConfirm()
        onDismiss()
    }
    GoldDialog(title, confirm, ::answer, onDismiss) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Palette.Sand)
    }
}

/** A small dot that breathes, for things that are alive. */
@Composable
fun PulseDot(active: Boolean, modifier: Modifier = Modifier) {
    val seconds = rememberSeconds(active)
    Canvas(modifier.size(10.dp)) {
        val wave = seconds.floatValue % 1.8f / 1.8f
        if (active) drawCircle(Palette.GoldLight, size.minDimension * (0.25f + 0.55f * wave), alpha = 0.5f * (1 - wave))
        drawCircle(if (active) Palette.GoldLight else Palette.Dust, size.minDimension * 0.25f)
    }
}

/** How far the intro has got, seen from the screen it reveals. */
enum class Arrival { WAITING, LANDING, LANDED }

/** Lets the rows of a list come in one after the other, once the intro makes room for them. */
@Composable
fun rememberEntrance(index: Int, arrival: Arrival, seenBefore: Boolean): Animatable<Float, AnimationVector1D> {
    val progress = remember { Animatable(if (seenBefore || index >= 12) 1f else 0f) }
    LaunchedEffect(arrival != Arrival.WAITING) {
        if (arrival != Arrival.WAITING && progress.value < 1f) progress.animateTo(1f, tween(620, 60 + index * 55, Glide))
    }
    return progress
}

/** An icon in a golden ring. */
@Composable
fun IconCoin(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(
        modifier.size(44.dp).clip(CircleShape).background(Palette.Smoke).goldFrame(CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(21.dp), tint = Palette.GoldLight) }
}
