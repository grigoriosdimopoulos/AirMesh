package com.airmesh.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.agents.Call
import com.airmesh.agents.Credit
import com.airmesh.agents.Deed
import com.airmesh.agents.Offer
import com.airmesh.agents.Refusal
import com.airmesh.agents.Stage
import com.airmesh.agents.Step
import com.airmesh.agents.Trouble
import com.airmesh.ui.kit.Branch
import com.airmesh.ui.kit.Coin
import com.airmesh.ui.kit.Halo
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.Panel
import com.airmesh.ui.kit.QuietButton
import com.airmesh.ui.kit.RichText
import com.airmesh.ui.kit.RoundButton
import com.airmesh.ui.kit.TaskTree
import com.airmesh.ui.kit.TreeLeaf
import com.airmesh.ui.kit.WritingFeather
import com.airmesh.ui.kit.glimpse
import com.airmesh.ui.kit.soFar
import com.airmesh.ui.model.PartLine
import com.airmesh.ui.model.TaskState
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.delay

class TaskActions(
    val onBack: () -> Unit = {},
    /** Go on with the answers that are there. */
    val onHurry: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onDelete: () -> Unit = {},
    /** The user tapped something that the agent had got ready. */
    val onOffer: (Offer) -> Unit = {},
)

private enum class Asking { CANCEL, DELETE }

/** One task: who has which part of it, what the model of this phone is writing, and what came of it. */
@Composable
fun TaskScreen(state: TaskState, actions: TaskActions) {
    var asking by remember { mutableStateOf<Asking?>(null) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(Icons.Back, stringResource(R.string.back), actions.onBack)
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(
                    if (state.from != null) stringResource(R.string.task_for, state.from) else stringResource(R.string.task_title),
                    style = MaterialTheme.typography.titleLarge, color = Palette.Ivory, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (state.loaded) AnimatedContent(
                    state.stage, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "stage",
                ) { stage -> Text(stageText(stage), style = MaterialTheme.typography.bodySmall, color = stageColor(stage)) }
            }
            if (state.loaded) RoundButton(Icons.Trash, stringResource(R.string.delete), { asking = Asking.DELETE }, tint = Palette.Dust)
        }
        if (state.loaded) LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = 6.dp,
                bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item("question") { Question(state) }
            item("tree") { Tree(state) }
            if (state.using != null) item("using") { Using(state.using) }
            else if (state.writing != null) item("writing") { Writing(state.writing) }
            if (state.stage == Stage.FAILED) item("trouble") { Failure(state.trouble) }
            if (state.result != null) item("answer") { Answer(state.result) }
            // Right under the answer, which speaks of them.
            if (state.offers.isNotEmpty()) item("offers") { OffersPanel(state.offers, state.stuck, actions.onOffer) }
            if (state.deeds.isNotEmpty()) item("deeds") { Deeds(state.deeds) }
            if (state.parts.isNotEmpty()) {
                item("parts") {
                    Text(
                        stringResource(R.string.task_parts),
                        Modifier.padding(start = 10.dp, top = 6.dp),
                        style = MaterialTheme.typography.titleLarge, color = Palette.Ivory,
                    )
                }
                items(state.parts, key = { it.id }) { part -> PartCard(part, state.council, Modifier.animateItem()) }
            }
            if (!state.stage.open && (state.workMs > 0 || state.parts.any { it.credit != null })) item("credits") { Credits(state) }
            if (state.stage.open) item("buttons") {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.stage == Stage.WAITING || state.stage == Stage.MERGING) {
                        QuietButton(stringResource(R.string.task_hurry), actions.onHurry, Modifier.fillMaxWidth(), Icons.Forward)
                    }
                    QuietButton(stringResource(R.string.task_cancel), { asking = Asking.CANCEL }, Modifier.fillMaxWidth(), Icons.Close)
                }
            }
        }
    }
    when (asking) {
        Asking.CANCEL -> ConfirmDialog(
            title = stringResource(R.string.task_cancel_question),
            text = stringResource(R.string.task_cancel_text),
            confirm = stringResource(R.string.task_cancel),
            onConfirm = actions.onCancel,
            onDismiss = { asking = null },
        )
        Asking.DELETE -> ConfirmDialog(
            title = stringResource(R.string.task_delete_question),
            text = stringResource(R.string.task_delete_text),
            confirm = stringResource(R.string.delete),
            onConfirm = actions.onDelete,
            onDismiss = { asking = null },
        )
        null -> Unit
    }
}

/** What was asked for. */
@Composable
private fun Question(state: TaskState) = Panel {
    var open by rememberSaveable { mutableStateOf(false) }
    Text(
        state.text,
        Modifier.fillMaxWidth().animateContentSize().clickable(role = Role.Button) { open = !open },
        style = MaterialTheme.typography.bodyLarge, color = Palette.Ivory,
        maxLines = if (open) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
    )
    Text(
        listOfNotNull(
            stringResource(if (state.council) R.string.task_mode_council else R.string.task_mode_split).takeIf { state.parts.size > 1 },
            fullTime(state.createdAt),
        ).joinToString(" · "),
        Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.labelMedium, color = Palette.Dust,
    )
}

private fun branchOf(part: PartLine): Branch = when {
    // The helper would not or did not, and the agent of this phone did it instead.
    part.step == Step.OWN || part.step == Step.DROPPED -> Branch.LOST
    part.result != null -> Branch.BACK
    part.step == Step.ACCEPTED -> Branch.WORKING
    part.step == Step.WAITING || part.step == Step.TRAVELLING || part.step == Step.ARRIVED -> Branch.OUT
    else -> Branch.LOST
}

/** Who has a part of it, as a picture. The part that the agent of this phone does is the top of the tree itself. */
@Composable
private fun Tree(state: TaskState) {
    val leaves = remember(state.parts) { state.parts.filter { !it.own }.map { TreeLeaf(it.helper, branchOf(it), it.shared) } }
    val busy = state.writing != null || state.using != null || state.parts.any { it.writing != null || it.using != null }
    val thinking = state.stage.open && (busy || state.stage != Stage.WAITING)
    TaskTree(state.name, leaves, thinking)
}

/** What the model of this phone is writing at this moment. */
@Composable
private fun Writing(text: String) = Panel(lit = 0.7f) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WritingFeather(Modifier.size(26.dp))
        Text(stringResource(R.string.task_writing), style = MaterialTheme.typography.titleSmall, color = Palette.GoldLight)
    }
    // Already with the looks that the model means, and not with the signs it writes for them.
    if (text.isNotBlank()) RichText(soFar(text), Modifier.padding(top = 10.dp).animateContentSize(), color = Palette.Sand)
}

/** The tool that the agent of this phone is using at this moment, and what it gave it. */
@Composable
private fun Using(using: Call) = Panel(lit = 0.7f) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WritingFeather(Modifier.size(26.dp))
        Text(stringResource(R.string.task_using), style = MaterialTheme.typography.titleSmall, color = Palette.GoldLight)
    }
    UsingRow(using, Modifier.padding(top = 12.dp))
}

/** What the agent of this phone did with its tools before it answered. */
@Composable
private fun Deeds(deeds: List<Deed>) = Panel {
    Text(stringResource(R.string.task_deeds), Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.titleLarge, color = Palette.Ivory)
    DeedRows(deeds)
}

@Composable
private fun Failure(trouble: Trouble?) = Panel {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Alert, null, Modifier.size(22.dp), tint = Palette.Terracotta)
        Text(
            stringResource(
                when (trouble) {
                    Trouble.NO_MODEL -> R.string.trouble_no_model
                    Trouble.TOO_LATE -> R.string.trouble_too_late
                    else -> R.string.trouble_brain
                },
            ),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium, color = Palette.Ivory,
        )
    }
}

/** What came of it. */
@Composable
private fun Answer(result: String) = Panel(lit = 0.5f) {
    val clipboard = LocalClipboardManager.current
    val touch = LocalTouch.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        delay(2_600)
        copied = false
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.task_answer), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = Palette.GoldLight)
        QuietButton(
            stringResource(if (copied) R.string.copied else R.string.copy),
            {
                touch.tick()
                clipboard.setText(AnnotatedString(result))
                copied = true
            },
            icon = if (copied) Icons.Check else Icons.Copy,
        )
    }
    RichText(result)
}

@Composable
private fun stepText(part: PartLine): Pair<String, Color> = when {
    part.result != null && part.step == Step.OWN && !part.own -> stringResource(R.string.step_own) to Palette.Sand
    part.result != null -> stringResource(R.string.step_done) to Palette.GoldLight
    else -> when (part.step) {
        Step.WAITING -> stringResource(R.string.step_waiting) to Palette.Dust
        Step.TRAVELLING -> stringResource(R.string.step_travelling) to Palette.Sand
        Step.ARRIVED -> stringResource(R.string.step_arrived) to Palette.Sand
        Step.ACCEPTED -> stringResource(R.string.step_accepted) to Palette.GoldLight
        Step.DONE -> stringResource(R.string.step_done) to Palette.GoldLight
        Step.OWN -> stringResource(R.string.step_own) to Palette.Sand
        Step.DROPPED -> stringResource(R.string.step_dropped) to Palette.Dust
    }
}

@Composable
private fun refusalText(refusal: Refusal) = stringResource(
    when (refusal) {
        Refusal.NO_MODEL -> R.string.refusal_no_model
        Refusal.PAUSED -> R.string.refusal_paused
        Refusal.STRANGER -> R.string.refusal_stranger
        Refusal.LOOP -> R.string.refusal_loop
        Refusal.FAILED -> R.string.refusal_failed
        Refusal.BUSY -> R.string.refusal_busy
    },
)

/** What one helper has to do, how far it has got and what it wrote. */
@Composable
private fun PartCard(part: PartLine, council: Boolean, modifier: Modifier = Modifier) = Panel(modifier.animateContentSize()) {
    var open by rememberSaveable(part.id) { mutableStateOf(false) }
    val (step, color) = stepText(part)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Coin(part.helper, size = 40.dp, halo = if (part.step == Step.ACCEPTED && part.result == null) Halo.LINKED else Halo.NONE)
        Column(Modifier.weight(1f)) {
            Text(
                if (part.own) stringResource(R.string.task_me) else part.helper,
                style = MaterialTheme.typography.titleMedium, color = Palette.Ivory, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(part.refusal?.let { refusalText(it) }, step).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = color,
            )
        }
        if (part.result == null && part.step.pending && part.step != Step.WAITING) PulseDot(true)
    }
    val instruction = if (council) stringResource(R.string.task_whole) else part.text
    if (instruction.isNotBlank()) Text(
        instruction,
        Modifier.padding(top = 10.dp),
        style = MaterialTheme.typography.bodyMedium, color = if (council) Palette.Dust else Palette.Sand,
    )
    if (part.shared > 0) Row(
        Modifier.padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Users, null, Modifier.size(15.dp), tint = Palette.Gold)
        Text(
            pluralStringResource(R.plurals.step_shared, part.shared, part.shared),
            style = MaterialTheme.typography.bodySmall, color = Palette.Gold,
        )
    }
    if (part.using != null && part.result == null) {
        UsingRow(part.using, Modifier.padding(top = 12.dp))
    } else if (part.writing != null && part.result == null) {
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WritingFeather(Modifier.size(22.dp))
            RichText(soFar(part.writing), Modifier.weight(1f), color = Palette.Sand)
        }
    }
    if (part.result != null) {
        HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 10.dp), color = Palette.Hairline)
        // A few words are shown as they are, anything longer on demand: the answer above has it all.
        val long = part.result.length > SHORT_RESULT || part.result.count { it == '\n' } > 2
        if (open || !long) RichText(part.result) else Text(
            remember(part.result) { glimpse(part.result) },
            style = MaterialTheme.typography.bodyMedium, color = Palette.Ivory, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        if (long) Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.CenterEnd) {
            QuietButton(stringResource(if (open) R.string.less else R.string.more), { open = !open })
        }
    }
    // What its tools did for it, wherever they were.
    if (part.deeds.isNotEmpty()) {
        HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 12.dp), color = Palette.Hairline)
        DeedRows(part.deeds)
    }
}

@Composable
private fun workTime(ms: Long): String {
    val seconds = ((ms + 500) / 1_000).toInt().coerceAtLeast(1)
    return if (seconds < 100) stringResource(R.string.task_seconds, seconds) else stringResource(R.string.task_minutes, (seconds + 30) / 60)
}

/** Everybody whose model wrote something for this task, and for how long. Those who passed a part on stand above their helpers. */
@Composable
private fun Credits(state: TaskState) = Panel {
    Text(stringResource(R.string.task_credits), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleLarge, color = Palette.Ivory)
    if (state.workMs > 0) CreditRow(Credit(state.name, state.model, state.workMs), 0)
    state.parts.filter { !it.own }.mapNotNull { it.credit }.forEach { CreditTree(it, 0) }
}

@Composable
private fun CreditTree(credit: Credit, depth: Int) {
    CreditRow(credit, depth)
    if (depth < MAX_CREDIT_DEPTH) credit.helpers.forEach { CreditTree(it, depth + 1) }
}

@Composable
private fun CreditRow(credit: Credit, depth: Int) = Row(
    Modifier.fillMaxWidth().padding(start = (depth * 22).dp, top = 7.dp, bottom = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    if (depth > 0) Icon(Icons.Forward, null, Modifier.size(13.dp), tint = Palette.GoldDeep)
    Coin(credit.name, size = 30.dp)
    Column(Modifier.weight(1f)) {
        Text(credit.name, style = MaterialTheme.typography.titleSmall, color = Palette.Ivory, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val model = credit.model
        if (!model.isNullOrBlank()) {
            Text(model, style = MaterialTheme.typography.bodySmall, color = Palette.Sand, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (credit.ms > 0) Text(workTime(credit.ms), style = MaterialTheme.typography.labelMedium, color = Palette.Dust)
}

private const val MAX_CREDIT_DEPTH = 4
private const val SHORT_RESULT = 160
