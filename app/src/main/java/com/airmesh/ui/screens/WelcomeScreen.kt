package com.airmesh.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.ui.hermes.Coin
import com.airmesh.ui.hermes.Glide
import com.airmesh.ui.hermes.GoldButton
import com.airmesh.ui.hermes.GoldDust
import com.airmesh.ui.hermes.GoldField
import com.airmesh.ui.hermes.Icons
import com.airmesh.ui.hermes.Landing
import com.airmesh.ui.hermes.LocalTouch
import com.airmesh.ui.hermes.MeanderLine
import com.airmesh.ui.hermes.Metal
import com.airmesh.ui.hermes.WordMark
import com.airmesh.ui.hermes.drawBurst
import com.airmesh.ui.hermes.drawWing
import com.airmesh.ui.hermes.rememberSeconds
import com.airmesh.ui.hermes.sparks
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlin.math.sin

/** Names on the air are short. Room for a few more characters than needed, so that emoji work too. */
fun limitName(text: String): String = text.take(24).replace('\n', ' ')

/**
 * The first minute with the app: a coin with one's own name on it, and why Android is about to
 * ask for permissions. [needsPermissions] is false when they are already there.
 */
@Composable
fun WelcomeScreen(
    landing: Landing,
    arrival: Arrival,
    needsPermissions: Boolean,
    needsLocation: Boolean,
    denied: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    onDone: (name: String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var struck by rememberSaveable { mutableStateOf(false) }
    // The last step finishes by itself as soon as everything is allowed.
    LaunchedEffect(struck, needsPermissions) {
        if (struck && !needsPermissions) {
            delay(TAKE_OFF_MS)
            onDone(name)
        }
    }
    Box(Modifier.fillMaxSize()) {
        GoldDust(Modifier.fillMaxSize())
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 26.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val shown = Modifier.graphicsLayer { alpha = if (arrival == Arrival.LANDED) 1f else 0f }
            LivingEmblem(remember { emptyFlow() }, with(landing) { shown.emblemPlace() }.size(96.dp))
            WordMark(with(landing) { shown.namePlace() }, textHeight = 26.dp)
            MeanderLine(Modifier.padding(horizontal = 40.dp, vertical = 14.dp))
            AnimatedContent(
                struck,
                transitionSpec = {
                    (slideInHorizontally(tween(520, easing = Glide)) { it / 2 } + fadeIn(tween(320, 90))) togetherWith
                        (slideOutHorizontally(tween(420, easing = Glide)) { -it / 2 } + fadeOut(tween(200)))
                },
                label = "step",
            ) { isStruck ->
                if (isStruck) {
                    WingsStep(name, needsPermissions, needsLocation, denied, onAllow, onOpenSettings)
                } else {
                    NameStep(name, { name = limitName(it) }) { struck = true }
                }
            }
        }
    }
}

private const val TAKE_OFF_MS = 1_150L

@Composable
private fun NameStep(name: String, onName: (String) -> Unit, onStrike: () -> Unit) {
    val focus = LocalFocusManager.current
    fun strike() {
        if (name.isBlank()) return
        focus.clearFocus()
        onStrike()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.intro_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = Palette.Sand,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        StruckCoin(name)
        Spacer(Modifier.height(18.dp))
        Text(
            stringResource(R.string.intro_name_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.intro_name_text),
            Modifier.padding(top = 6.dp, bottom = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Sand,
            textAlign = TextAlign.Center,
        )
        GoldField(
            name,
            onName,
            stringResource(R.string.intro_name_hint),
            Modifier.widthIn(max = 420.dp),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            actions = KeyboardActions { strike() },
        )
        Spacer(Modifier.height(14.dp))
        GoldButton(
            stringResource(R.string.intro_name_button), ::strike,
            Modifier.widthIn(max = 420.dp).fillMaxWidth(), enabled = name.isNotBlank(),
        )
    }
}

/** The coin takes a hit whenever the first letter changes. */
@Composable
private fun StruckCoin(name: String) {
    val touch = LocalTouch.current
    val letter = name.trim().take(1).uppercase()
    val hit = remember { Animatable(1f) }
    val dust = remember { sparks(34, seed = 3) }
    LaunchedEffect(letter) {
        if (letter.isEmpty()) return@LaunchedEffect
        touch.thump()
        hit.snapTo(0f)
        hit.animateTo(1f, tween(700, easing = LinearEasing))
    }
    Box(contentAlignment = Alignment.Center) {
        Coin(
            letter,
            Modifier.graphicsLayer {
                val press = if (hit.value < 1f) sin((hit.value * 3.2f).coerceAtMost(1f) * 3.14f) else 0f
                scaleX = 1 - 0.13f * press
                scaleY = scaleX
            },
            size = 124.dp,
            metal = Metal.GOLD,
        )
        Canvas(Modifier.size(124.dp)) { drawBurst(dust, center, size.minDimension * 0.95f, hit.value) }
    }
}

@Composable
private fun WingsStep(
    name: String, needsPermissions: Boolean, needsLocation: Boolean, denied: Boolean,
    onAllow: () -> Unit, onOpenSettings: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        WingedCoin(name, flies = !needsPermissions)
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.intro_wings_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.intro_wings_text),
            Modifier.padding(top = 6.dp, bottom = 14.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Sand,
            textAlign = TextAlign.Center,
        )
        if (needsLocation) {
            Reason(Icons.Location, stringResource(R.string.intro_wings_location), stringResource(R.string.intro_wings_location_text))
        } else {
            Reason(Icons.Bluetooth, stringResource(R.string.intro_wings_nearby), stringResource(R.string.intro_wings_nearby_text))
        }
        Reason(Icons.Bell, stringResource(R.string.intro_wings_notify), stringResource(R.string.intro_wings_notify_text))
        if (denied) {
            Text(
                stringResource(R.string.intro_wings_denied),
                Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Terracotta,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(18.dp))
        GoldButton(
            stringResource(if (denied) R.string.open_settings else R.string.intro_wings_button),
            if (denied) onOpenSettings else onAllow,
            Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            enabled = needsPermissions,
        )
    }
}

@Composable
private fun Reason(icon: ImageVector, title: String, text: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        IconCoin(icon)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.Sand)
        }
    }
}

/** The new coin grows wings. Once nothing holds it back any more it takes off. */
@Composable
private fun WingedCoin(name: String, flies: Boolean) {
    val seconds = rememberSeconds()
    val touch = LocalTouch.current
    val spread = remember { Animatable(0f) }
    val flight = remember { Animatable(0f) }
    val dust = remember { sparks(60, seed = 9) }
    LaunchedEffect(Unit) { spread.animateTo(1f, spring(0.55f, 70f)) }
    LaunchedEffect(flies) {
        if (!flies) return@LaunchedEffect
        launch { touch.flutter() }
        flight.animateTo(1f, tween(TAKE_OFF_MS.toInt(), easing = LinearEasing))
    }
    Box(Modifier.fillMaxWidth().height(134.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(104.dp)) { drawBurst(dust, center, size.minDimension * 1.6f, flight.value) }
        Box(
            Modifier.graphicsLayer {
                val up = flight.value * flight.value
                val hover = sin(seconds.floatValue * 1.7f) * 4.dp.toPx()
                // Ducks before it takes off.
                val duck = sin(flight.value * 6f) * 10.dp.toPx() * (1 - up)
                translationY = hover + duck - up * 620.dp.toPx()
                alpha = 1 - up * up
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(104.dp)) {
                val beat = seconds.floatValue * 2.2f + flight.value * 34f
                val strength = 0.3f + 1.2f * flight.value
                val root = Offset(size.width * 0.3f, 0f)
                val span = size.width * 0.95f
                drawWing(center + root, span, spread.value, beat, strength)
                drawWing(center - root, span, spread.value, beat, strength, mirrored = true)
            }
            Coin(name, size = 104.dp, metal = Metal.GOLD)
        }
    }
}
