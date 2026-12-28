package com.airmesh.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airmesh.R
import com.airmesh.data.Accounts
import com.airmesh.language.Language
import com.airmesh.mesh.Password
import com.airmesh.mesh.Strength
import com.airmesh.ui.kit.Chip
import com.airmesh.ui.kit.Coin
import com.airmesh.ui.kit.Forge
import com.airmesh.ui.kit.Glide
import com.airmesh.ui.kit.GoldButton
import com.airmesh.ui.kit.GoldField
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.KEY_GROUPS
import com.airmesh.ui.kit.KeyCard
import com.airmesh.ui.kit.LAST_DROPS
import com.airmesh.ui.kit.Landing
import com.airmesh.ui.kit.LaurelMeter
import com.airmesh.ui.kit.LocalCalm
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.MeanderLine
import com.airmesh.ui.kit.Metal
import com.airmesh.ui.kit.QuietButton
import com.airmesh.ui.kit.RoundButton
import com.airmesh.ui.kit.SecretField
import com.airmesh.ui.kit.SkyFollows
import com.airmesh.ui.kit.WordMark
import com.airmesh.ui.kit.drawBurst
import com.airmesh.ui.kit.gilded
import com.airmesh.ui.kit.initialOf
import com.airmesh.ui.kit.sparks
import com.airmesh.ui.kit.yields
import com.airmesh.ui.model.Forging
import com.airmesh.ui.model.OwnCard
import com.airmesh.ui.model.Refusal
import com.airmesh.ui.theme.AncientBody
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlin.math.sin

/** Names on the air are short. Room for a few more characters than needed, so that emoji work too. */
fun limitName(text: String): String = text.take(24).replace('\n', ' ')

class EntryState(
    val accounts: Accounts = Accounts(),
    val language: Language = Language.ENGLISH,
    val password: String = "",
    val repeated: String = "",
    val forging: Forging = Forging.Idle,
    /** False when Android has allowed everything already. */
    val needsPermissions: Boolean = false,
    val needsLocation: Boolean = false,
    /** Android does not even ask any more. */
    val denied: Boolean = false,
)

class EntryActions(
    val onLanguage: (Language) -> Unit = {},
    val onPassword: (String) -> Unit = {},
    val onRepeated: (String) -> Unit = {},
    val onCreate: (name: String) -> Unit = {},
    val onLogIn: (name: String) -> Unit = {},
    /** The key is the right one. Lets the user in. */
    val onAccept: () -> Unit = {},
    /** Forgets the result of the last try. */
    val onReset: () -> Unit = {},
    val onAllow: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

enum class EntryStep { START, NEW, KNOWN, WINGS, FORGE }

/**
 * The way into the app: a new account or one that exists already, then the permissions, and then the
 * password becomes the private key while everybody can watch.
 */
@Composable
fun EntryScreen(landing: Landing, arrival: Arrival, state: EntryState, actions: EntryActions, first: EntryStep = EntryStep.START) {
    var step by rememberSaveable { mutableStateOf(first) }
    var name by rememberSaveable { mutableStateOf("") }
    var isNew by rememberSaveable { mutableStateOf(first == EntryStep.NEW) }
    val form = if (isNew) EntryStep.NEW else EntryStep.KNOWN

    fun back() {
        actions.onReset()
        if (step == EntryStep.NEW || step == EntryStep.KNOWN) {
            actions.onPassword("")
            actions.onRepeated("")
            step = EntryStep.START
        } else {
            step = form
        }
    }
    fun begin(new: Boolean, withName: String = "") {
        isNew = new
        name = withName
        step = if (new) EntryStep.NEW else EntryStep.KNOWN
    }
    LaunchedEffect(step, state.forging) {
        // Something was not right with the name or the password, or Android ended the app and only the name is left.
        if (step == EntryStep.FORGE && state.forging is Forging.Refused) step = form
        if ((step == EntryStep.WINGS || step == EntryStep.FORGE) && state.forging == Forging.Idle && state.password.isEmpty()) step = form
    }
    BackHandler(step != EntryStep.START) { back() }
    val way by animateFloatAsState(step.ordinal * 0.6f, tween(900, easing = Glide), label = "way")
    SkyFollows { way }

    AnimatedContent(
        step,
        Modifier.fillMaxSize(),
        transitionSpec = {
            val way = if (targetState > initialState) 1 else -1
            (slideInHorizontally(tween(560, easing = Glide)) { way * it / 2 } + fadeIn(tween(340, 90))) togetherWith
                (slideOutHorizontally(tween(460, easing = Glide)) { -way * it / 2 } + fadeOut(tween(200))) using SizeTransform(clip = false)
        },
        label = "step",
    ) { shown ->
        CompositionLocalProvider(LocalStageScope provides within(LocalStageScope.current)) {
            val scroll = rememberScrollState()
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    // Inside of it, because coins fly out over the edge of the screen.
                    .verticalScroll(scroll)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    // The wheels of the forge reach over the edge of the screen.
                    .padding(horizontal = if (shown == EntryStep.FORGE) 0.dp else 24.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (shown == EntryStep.START) {
                    Start(landing, arrival, state, actions, ::begin)
                    return@Column
                }
                TopLine(shown, ::back)
                // What is left on a tall screen is spread so that the page rests a little above the middle.
                Spacer(Modifier.weight(0.7f))
                when (shown) {
                    EntryStep.NEW -> NewForm(name, { name = limitName(it) }, state, actions) { step = EntryStep.WINGS }
                    EntryStep.KNOWN -> KnownForm(name, { name = limitName(it) }, state, actions) { step = EntryStep.WINGS }
                    EntryStep.WINGS -> WingsStep(name, state, actions) { step = EntryStep.FORGE }
                    else -> ForgeStep(name, isNew, state, actions, ::back)
                }
                Spacer(Modifier.weight(1.3f))
            }
            ClockShade(scroll)
        }
    }
}

/**
 * The keyboard pushes the page up under the clock of Android. There it fades into the night instead
 * of getting mixed up with it.
 */
@Composable
private fun ClockShade(scroll: ScrollState) {
    val clock = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // As large as the page, because that is what everything on it is told to be. Only its upper edge is painted.
    Spacer(
        Modifier.fillMaxSize().drawBehind {
            val pushed = (scroll.value / SHADE_BELOW.toPx()).coerceIn(0f, 1f)
            if (pushed == 0f) return@drawBehind
            val height = (clock + SHADE_BELOW).toPx()
            drawRect(
                Brush.verticalGradient(
                    0f to Palette.Night, clock.toPx() / height to Palette.Night.copy(alpha = 0.86f), 1f to Color.Transparent,
                    endY = height,
                ),
                size = Size(size.width, height),
                alpha = pushed,
            )
        },
    )
}

private val SHADE_BELOW = 22.dp

/** The name of the app in small, and the way back. */
@Composable
private fun TopLine(step: EntryStep, onBack: () -> Unit) = Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
    if (step != EntryStep.FORGE) {
        RoundButton(Icons.Back, stringResource(R.string.back), onBack, Modifier.align(Alignment.CenterStart))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LivingEmblem(remember { emptyFlow() }, Modifier.changesStage("emblem").size(38.dp))
        WordMark(Modifier.changesStage("name"), textHeight = 17.dp)
    }
}

// The first page ----------------------------------------------------------------------------------

/** The emblem has the middle of the upper part to itself, and everything to tap on is close to the thumb. */
@Composable
private fun ColumnScope.Start(
    landing: Landing, arrival: Arrival, state: EntryState, actions: EntryActions, onBegin: (new: Boolean, name: String) -> Unit,
) {
    val old = state.accounts.nameWithoutPassword
    val shown = Modifier.graphicsLayer { alpha = if (arrival == Arrival.LANDED) 1f else 0f }
    val height = LocalConfiguration.current.screenHeightDp
    val tall = height > 760 && old == null
    val emblem = when {
        tall -> 196.dp
        // There are more important things on this page, and the screen is small.
        height < 700 && (old != null || state.accounts.known.isNotEmpty()) -> 100.dp
        else -> 140.dp
    }
    Spacer(Modifier.weight(1f))
    LivingEmblem(remember { emptyFlow() }, with(landing) { shown.emblemPlace() }.changesStage("emblem").size(emblem))
    WordMark(with(landing) { shown.namePlace() }.changesStage("name"), textHeight = if (tall) 40.dp else 32.dp)
    MeanderLine(Modifier.padding(horizontal = 40.dp, vertical = 16.dp))
    Entering(0, arrival) {
        Text(
            stringResource(R.string.intro_tagline),
            style = MaterialTheme.typography.bodyLarge, color = Palette.Sand, textAlign = TextAlign.Center,
        )
    }
    Spacer(Modifier.weight(1.2f))
    if (old != null) {
        Entering(1, arrival) { Upgrade(old) }
    } else if (state.accounts.known.isNotEmpty()) {
        Entering(1, arrival) { Residents(state.accounts.known.map { it.name }) { onBegin(false, it) } }
    }
    Entering(2, arrival) { LanguageChips(state.language, actions.onLanguage, Modifier.padding(top = 22.dp, bottom = 20.dp)) }
    val wide = Modifier.widthIn(max = 420.dp).fillMaxWidth()
    if (old != null) {
        Entering(3, arrival) { GoldButton(stringResource(R.string.entry_upgrade_button), { onBegin(true, old) }, wide, icon = Icons.Key) }
    } else {
        Entering(3, arrival) { GoldButton(stringResource(R.string.entry_new), { onBegin(true, "") }, wide, icon = Icons.Sparkles) }
        Spacer(Modifier.height(12.dp))
        Entering(4, arrival) { QuietButton(stringResource(R.string.entry_known), { onBegin(false, "") }, wide.height(54.dp), Icons.Key) }
    }
    Spacer(Modifier.height(10.dp))
}

/** Lets the parts of a page come up one after the other. */
@Composable
private fun Entering(index: Int, arrival: Arrival = Arrival.LANDED, content: @Composable () -> Unit) {
    val entrance = rememberEntrance(index, arrival, seenBefore = LocalCalm.current)
    Box(
        Modifier.fillMaxWidth().graphicsLayer {
            alpha = entrance.value
            translationY = (1 - entrance.value) * 34.dp.toPx()
        },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageChips(chosen: Language, onChoose: (Language) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.selectableGroup(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp),
    ) {
        for (language in Language.entries) {
            // Every language in its own words, so that everybody finds theirs.
            val style = MaterialTheme.typography.labelLarge
            Chip(
                language.ownName, language == chosen, { onChoose(language) },
                // Its letters are thinner and smaller than those of the others.
                style = if (language != Language.ANCIENT) style
                else style.copy(fontFamily = AncientBody, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp),
            )
        }
    }
}

@Composable
private fun Upgrade(name: String) = Column(
    Modifier.padding(top = 18.dp).widthIn(max = 460.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
) {
    Coin(name, size = 84.dp, metal = Metal.GOLD)
    Text(stringResource(R.string.entry_upgrade_title, name), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(
        stringResource(R.string.entry_upgrade_text),
        style = MaterialTheme.typography.bodyMedium, color = Palette.Sand, textAlign = TextAlign.Center,
    )
}

/** Those who have been here before only need their password. */
@Composable
private fun Residents(names: List<String>, onChoose: (String) -> Unit) = Column(
    Modifier.padding(top = 26.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    Text(stringResource(R.string.entry_residents), style = MaterialTheme.typography.titleMedium, color = Palette.Sand)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 12.dp), Arrangement.spacedBy(6.dp)) {
        for (name in names) {
            val interaction = remember { MutableInteractionSource() }
            Column(
                Modifier
                    .width(92.dp)
                    .yields(interaction, 0.08f)
                    .clickable(interaction, indication = null, role = Role.Button) { onChoose(name) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Coin(name, size = 66.dp, metal = Metal.GOLD)
                Text(
                    name, Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// Name and password -------------------------------------------------------------------------------

@Composable
private fun NewForm(name: String, onName: (String) -> Unit, state: EntryState, actions: EntryActions, onDone: () -> Unit) {
    val focus = LocalFocusManager.current
    val strength = remember(state.password, name) { Password.strength(state.password, name) }
    val same = state.password.trim() == state.repeated.trim()
    val refusal = (state.forging as? Forging.Refused)?.reason
    val ready = name.isNotBlank() && strength.isEnough && same && refusal == null
    fun done() {
        if (!ready) return
        focus.clearFocus()
        onDone()
    }
    fun edit(change: () -> Unit) {
        // The answer to the last try does not fit any more.
        if (refusal != null) actions.onReset()
        change()
    }
    Form(name, stringResource(R.string.entry_new_title), stringResource(R.string.entry_new_text)) {
        GoldField(
            name, { edit { onName(it) } }, stringResource(R.string.intro_name_hint),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            actions = KeyboardActions { focus.moveFocus(FocusDirection.Down) },
            red = refusal != null,
        )
        Complaint(refusal?.let { textOf(it, name) })
        SecretField(
            state.password, { edit { actions.onPassword(it) } }, stringResource(R.string.entry_password_hint),
            stringResource(R.string.password_show), stringResource(R.string.password_hide),
            actions = KeyboardActions { focus.moveFocus(FocusDirection.Down) },
        )
        AnimatedVisibility(state.password.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            StrengthLine(strength)
        }
        SecretField(
            state.repeated, { edit { actions.onRepeated(it) } }, stringResource(R.string.entry_repeat_hint),
            stringResource(R.string.password_show), stringResource(R.string.password_hide),
            // While it is being typed it cannot be the same yet.
            red = !same && !state.password.trim().startsWith(state.repeated.trim()),
            action = ImeAction.Done, actions = KeyboardActions { done() },
        )
        Complaint(stringResource(R.string.entry_repeat_differs).takeIf { !same && !state.password.trim().startsWith(state.repeated.trim()) })
        GoldButton(stringResource(R.string.entry_new_button), ::done, Modifier.fillMaxWidth(), enabled = ready, icon = Icons.Key)
        Text(
            stringResource(R.string.entry_new_note),
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall, color = Palette.Dust, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun KnownForm(name: String, onName: (String) -> Unit, state: EntryState, actions: EntryActions, onDone: () -> Unit) {
    val focus = LocalFocusManager.current
    val refusal = (state.forging as? Forging.Refused)?.reason
    val ready = name.isNotBlank() && state.password.isNotBlank() && refusal == null
    fun done() {
        if (!ready) return
        focus.clearFocus()
        onDone()
    }
    Form(name, stringResource(R.string.entry_known_title), stringResource(R.string.entry_known_text)) {
        GoldField(
            name,
            {
                if (refusal != null) actions.onReset()
                onName(it)
            },
            stringResource(R.string.intro_name_hint),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            actions = KeyboardActions { focus.moveFocus(FocusDirection.Down) },
        )
        SecretField(
            state.password,
            {
                if (refusal != null) actions.onReset()
                actions.onPassword(it)
            },
            stringResource(R.string.entry_password_hint), stringResource(R.string.password_show), stringResource(R.string.password_hide),
            red = refusal != null, action = ImeAction.Go, actions = KeyboardActions { done() },
        )
        Complaint(refusal?.let { textOf(it, name) })
        GoldButton(stringResource(R.string.entry_known_button), ::done, Modifier.fillMaxWidth(), enabled = ready, icon = Icons.Key)
    }
}

@Composable
private fun Form(name: String, title: String, text: String, fields: @Composable () -> Unit) {
    Spacer(Modifier.height(10.dp))
    StruckCoin(name)
    Entering(0) { Text(title, Modifier.padding(top = 14.dp), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center) }
    Entering(1) {
        Text(
            text, Modifier.padding(top = 6.dp, bottom = 18.dp).widthIn(max = 460.dp),
            style = MaterialTheme.typography.bodyMedium, color = Palette.Sand, textAlign = TextAlign.Center,
        )
    }
    Entering(2) {
        Column(Modifier.widthIn(max = 420.dp).staysAboveKeyboard(), verticalArrangement = Arrangement.spacedBy(12.dp)) { fields() }
    }
}

/** What is wrong, below the field where it can be put right. */
@Composable
private fun Complaint(text: String?) = Unfolding(text) {
    Text(it, Modifier.fillMaxWidth().padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Terracotta)
}

@Composable
private fun textOf(refusal: Refusal, name: String): String = when (refusal) {
    Refusal.TAKEN_HERE -> stringResource(R.string.entry_taken_here, name.trim())
    Refusal.TAKEN_NEARBY -> stringResource(R.string.entry_taken_nearby, name.trim())
    Refusal.WRONG_PASSWORD -> stringResource(R.string.entry_wrong_password, name.trim())
}

@Composable
private fun StrengthLine(strength: Strength) = Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
    LaurelMeter((strength.ordinal + 1) / Strength.entries.size.toFloat(), !strength.isEnough, Modifier.fillMaxWidth().height(26.dp))
    Text(
        when (strength) {
            Strength.SHORT -> stringResource(R.string.strength_short, Password.MIN_LENGTH)
            Strength.WEAK -> stringResource(R.string.strength_weak)
            Strength.FAIR -> stringResource(R.string.strength_fair)
            Strength.STRONG -> stringResource(R.string.strength_strong)
            Strength.EXCELLENT -> stringResource(R.string.strength_excellent)
        },
        Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodySmall,
        color = if (strength.isEnough) Palette.GoldLight else Palette.Terracotta,
        textAlign = TextAlign.Center,
    )
}

/** The coin takes a hit whenever the first letter changes. */
@Composable
private fun StruckCoin(name: String) {
    val touch = LocalTouch.current
    val letter = initialOf(name)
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
                rotationZ = -7f * press
            },
            size = 104.dp,
            metal = Metal.GOLD,
        )
        Canvas(Modifier.size(104.dp)) { drawBurst(dust, center, size.minDimension * 0.95f, hit.value) }
    }
}

// The forge ---------------------------------------------------------------------------------------

/** As long as it takes to see the coin being struck. */
private const val STRIKE_MS = 1_500L

@Composable
private fun ForgeStep(name: String, isNew: Boolean, state: EntryState, actions: EntryActions, onBack: () -> Unit) {
    val forging = state.forging
    LaunchedEffect(Unit) {
        if (forging != Forging.Idle || state.password.isEmpty()) return@LaunchedEffect
        // The page comes in first, the work takes all the power the phone has.
        delay(420)
        if (isNew) actions.onCreate(name) else actions.onLogIn(name)
    }
    val done = forging as? Forging.Done
    var struck by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(done != null) {
        if (done == null) {
            struck = false
            return@LaunchedEffect
        }
        if (!struck) delay(STRIKE_MS)
        // Whoever has been here before knows their key.
        if (!done.isNew && done.certain) actions.onAccept() else struck = true
    }
    AnimatedContent(
        done.takeIf { struck },
        transitionSpec = {
            (slideInHorizontally(tween(620, easing = Glide)) { it / 2 } + fadeIn(tween(420, 120))) togetherWith
                (slideOutHorizontally(tween(420, easing = Glide)) { -it / 2 } + fadeOut(tween(240))) using SizeTransform(clip = false)
        },
        contentKey = { it != null },
        label = "forge",
    ) { result ->
        if (result == null) Workshop(name, isNew, forging) else Result(result, actions.onAccept, onBack)
    }
}

@Composable
private fun Workshop(name: String, isNew: Boolean, forging: Forging) = Column(
    Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
) {
    val running = forging as? Forging.Running
    val listening = running?.listening == true
    // A new name costs some more time, because the app asks around whether it is free.
    val gold = if (listening) 0.97f else (running?.progress ?: 0f) * (if (isNew) 0.7f else LAST_DROPS - 0.01f)
    Forge(gold, forging is Forging.Done, initialOf(name), Modifier.fillMaxWidth().height(410.dp))
    Text(
        stringResource(R.string.forge_title), Modifier.padding(horizontal = 24.dp),
        style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
    )
    AnimatedContent(
        when {
            listening -> R.string.forge_text_listen
            isNew -> R.string.forge_text_new
            else -> R.string.forge_text_known
        },
        Modifier.padding(horizontal = 24.dp, vertical = 8.dp).widthIn(max = 460.dp),
        transitionSpec = { fadeIn(tween(420, 160)) togetherWith fadeOut(tween(200)) },
        contentAlignment = Alignment.TopCenter,
        label = "news",
    ) { text ->
        Text(
            stringResource(text), Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium, color = Palette.Sand, textAlign = TextAlign.Center,
        )
    }
}

/** The finished key. Its digits are struck into the card one group after the other. */
@Composable
private fun Result(result: Forging.Done, onAccept: () -> Unit, onBack: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    val calm = LocalCalm.current
    val touch = LocalTouch.current
    var seen by rememberSaveable { mutableStateOf(calm) }
    val struck = remember { Animatable(if (seen) KEY_GROUPS.toFloat() else 0f) }
    LaunchedEffect(Unit) {
        if (seen) return@LaunchedEffect
        delay(520)
        for (group in 1..KEY_GROUPS) {
            touch.thump()
            struck.animateTo(group.toFloat(), tween(430, easing = LinearEasing))
        }
        seen = true
    }
    val card: OwnCard = result.card
    Spacer(Modifier.height(10.dp))
    Text(card.name, Modifier.gilded(), style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
    Text(
        stringResource(if (result.certain) R.string.key_new_title else R.string.key_check_title),
        Modifier.padding(top = 2.dp, bottom = 18.dp),
        style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
    )
    KeyCard(card.name, card.key, stringResource(R.string.key_label), stringResource(R.string.key_back_mine), struck = { struck.value })
    Entering(5) {
        Column(Modifier.widthIn(max = 420.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            val text = if (result.certain) R.string.key_new_text else R.string.key_check_text
            Text(
                stringResource(text), Modifier.padding(top = 20.dp),
                style = MaterialTheme.typography.bodyMedium, color = Palette.Sand, textAlign = TextAlign.Center,
            )
            if (result.certain) KeyButtons(card)
            GoldButton(
                stringResource(if (result.certain) R.string.key_new_button else R.string.key_check_yes), onAccept, Modifier.fillMaxWidth(),
            )
            if (!result.certain) QuietButton(stringResource(R.string.key_check_no), onBack, Modifier.fillMaxWidth())
        }
    }
}
