package com.airmesh.ui.screens

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.agents.Agency
import com.airmesh.agents.Fit
import com.airmesh.agents.ImportException
import com.airmesh.agents.Standing
import com.airmesh.ui.kit.Chip
import com.airmesh.ui.kit.Coin
import com.airmesh.ui.kit.GoldButton
import com.airmesh.ui.kit.GoldField
import com.airmesh.ui.kit.Halo
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.LocalTilt
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.QuietButton
import com.airmesh.ui.kit.RoundButton
import com.airmesh.ui.kit.SwitchRow
import com.airmesh.ui.kit.glass
import com.airmesh.ui.kit.goldBrush
import com.airmesh.ui.kit.yields
import com.airmesh.ui.model.AgentsState
import com.airmesh.ui.model.Contact
import com.airmesh.ui.model.Importing
import com.airmesh.ui.model.ModelLine
import com.airmesh.ui.model.TaskWish
import com.airmesh.ui.theme.Palette

@Composable
internal fun SheetTitle(title: String, text: String) {
    Text(title, style = MaterialTheme.typography.headlineSmall, color = Palette.Ivory)
    Text(text, Modifier.padding(top = 6.dp, bottom = 14.dp), style = MaterialTheme.typography.bodyMedium, color = Palette.Sand)
}

@Composable
private fun bytesText(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

// Models -------------------------------------------------------------------------------------

/** The models of this phone: which one the agent thinks with, and how to bring another one. */
@Composable
fun ModelsSheet(state: AgentsState, actions: AgentsActions, onDismiss: () -> Unit) {
    var deleting by remember { mutableStateOf<ModelLine?>(null) }
    GoldSheet(onDismiss) {
        SheetTitle(stringResource(R.string.models_title), stringResource(R.string.models_text))
        Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.models.isEmpty() && state.importing == null) {
                Text(
                    stringResource(R.string.models_none),
                    Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = Palette.Dust,
                )
            }
            state.models.forEach { model ->
                ModelRow(model, onChoose = { actions.onChoose(model.file) }, onDelete = { deleting = model })
            }
            if (state.models.any { it.chosen }) {
                QuietButton(stringResource(R.string.models_use_none), { actions.onChoose(null) }, Modifier.fillMaxWidth())
            }
            state.importing?.let { Copying(it, actions.onCancelImport) }
            state.importError?.let { reason ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Alert, null, Modifier.size(20.dp), tint = Palette.Terracotta)
                    Text(
                        stringResource(
                            when (reason) {
                                ImportException.Reason.NOT_A_MODEL -> R.string.models_error_not_a_model
                                ImportException.Reason.NO_ROOM -> R.string.models_error_no_room
                                ImportException.Reason.UNREADABLE -> R.string.models_error_unreadable
                            },
                        ),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Terracotta,
                    )
                }
            }
        }
        GoldButton(
            stringResource(R.string.models_add),
            {
                actions.onForgetImportError()
                actions.onAddModel()
            },
            Modifier.fillMaxWidth().padding(top = 16.dp),
            enabled = state.importing == null, icon = Icons.Plus,
        )
    }
    deleting?.let { model ->
        ConfirmDialog(
            title = stringResource(R.string.models_delete_question, model.title),
            text = stringResource(R.string.models_delete_text),
            confirm = stringResource(R.string.delete),
            onConfirm = { actions.onDeleteModel(model.file) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun ModelRow(model: ModelLine, onChoose: () -> Unit, onDelete: () -> Unit) {
    val touch = LocalTouch.current
    val interaction = remember { MutableInteractionSource() }
    val lit by animateFloatAsState(if (model.chosen) 1f else 0f, spring(1f, 220f), label = "chosen")
    Row(
        Modifier
            .fillMaxWidth()
            .yields(interaction, 0.02f)
            .glass(RoundedCornerShape(22.dp), lit)
            .selectable(model.chosen, interaction, indication = null, role = Role.RadioButton) {
                touch.tick()
                onChoose()
            }
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (model.chosen) Palette.Gold else Palette.Smoke)
                .border(1.dp, if (model.chosen) Palette.GoldLight else Palette.GoldDeep, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (model.chosen) Icon(Icons.Check, null, Modifier.size(15.dp), tint = Palette.Ink) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(model.title, style = MaterialTheme.typography.titleMedium, color = Palette.Ivory, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(model.precision, bytesText(model.bytes), stringResource(R.string.models_chosen).takeIf { model.chosen })
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = if (model.chosen) Palette.GoldLight else Palette.Sand,
            )
            val warning = when {
                model.fit == Fit.TOO_BIG -> R.string.models_fit_too_big
                !model.converses -> R.string.models_not_chat
                model.fit == Fit.TIGHT -> R.string.models_fit_tight
                else -> null
            }
            if (warning != null) Text(
                stringResource(warning),
                style = MaterialTheme.typography.bodySmall,
                color = if (model.fit == Fit.TOO_BIG || !model.converses) Palette.Terracotta else Palette.Gold,
            )
        }
        RoundButton(Icons.Trash, stringResource(R.string.models_delete_question, model.title), onDelete, tint = Palette.Dust)
    }
}

/** A model on its way into the app, which takes a while for a file of this size. */
@Composable
private fun Copying(importing: Importing, onCancel: () -> Unit) {
    val share = if (importing.total > 0) (importing.copied.toFloat() / importing.total).coerceIn(0f, 1f) else 0f
    val shown by animateFloatAsState(share, spring(1f, 60f), label = "copied")
    val tilt = LocalTilt.current
    val text =
        if (importing.total > 0) stringResource(R.string.models_copying, bytesText(importing.copied), bytesText(importing.total))
        else stringResource(R.string.models_copying_some, bytesText(importing.copied))
    Column(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), 0.6f).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PulseDot(true)
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Palette.Ivory)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(Palette.Smoke)
                .semantics { contentDescription = text }
                .drawBehind {
                    drawRoundRect(
                        goldBrush(size, tilt.value), size = Size(size.width * shown, size.height), cornerRadius = CornerRadius(size.height / 2),
                    )
                },
        )
        QuietButton(stringResource(R.string.cancel), onCancel, Modifier.align(Alignment.End))
    }
}

// Invitations --------------------------------------------------------------------------------

/** Whom to ask for their agent: those the user has a chat with. */
@Composable
fun InviteSheet(contacts: List<Contact>, onInvite: (chatId: Long) -> Unit, onDismiss: () -> Unit) {
    GoldSheet(onDismiss) {
        SheetTitle(stringResource(R.string.invite_title), stringResource(R.string.invite_text))
        if (contacts.isEmpty()) {
            Text(
                stringResource(R.string.invite_empty),
                Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = Palette.Dust,
            )
        }
        contacts.forEachIndexed { index, contact ->
            if (index > 0) HorizontalDivider(color = Palette.Hairline)
            val free = contact.heard && contact.standing != Standing.JOINED && contact.standing != Standing.ASKED
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = free, role = Role.Button) { onInvite(contact.chatId) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Coin(contact.name, size = 46.dp, halo = if (contact.near) Halo.LINKED else Halo.NONE)
                Column(Modifier.weight(1f)) {
                    Text(
                        contact.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (free) Palette.Ivory else Palette.Sand, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val status = when {
                        contact.standing == Standing.JOINED -> R.string.invite_member
                        contact.standing == Standing.ASKED -> R.string.invite_asked
                        !contact.heard -> R.string.invite_unheard
                        contact.standing == Standing.DECLINED -> R.string.crew_declined
                        contact.standing == Standing.LEFT -> R.string.crew_left
                        contact.near -> R.string.presence_linked
                        else -> R.string.crew_away
                    }
                    Text(stringResource(status), style = MaterialTheme.typography.bodySmall, color = if (contact.near && free) Palette.GoldLight else Palette.Dust)
                }
                when {
                    contact.standing == Standing.JOINED -> Icon(Icons.Check, null, Modifier.padding(end = 10.dp).size(20.dp), tint = Palette.GoldLight)
                    contact.standing == Standing.ASKED -> Icon(Icons.Clock, null, Modifier.padding(end = 10.dp).size(20.dp), tint = Palette.Dust)
                    free -> Icon(Icons.Plus, null, Modifier.padding(end = 10.dp).size(20.dp), tint = Palette.GoldLight)
                }
            }
        }
    }
}

// A new task ---------------------------------------------------------------------------------

private val Waits = listOf(
    5 * 60_000L to R.string.task_wait_5,
    Agency.DEFAULT_WAIT_MS to R.string.task_wait_15,
    60 * 60_000L to R.string.task_wait_60,
    0L to R.string.task_wait_forever,
)

/** What the agents are to do, who of them, and how. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewTaskSheet(state: AgentsState, onStart: (TaskWish) -> Unit, onOnline: (Boolean) -> Unit, onDismiss: () -> Unit) {
    // Whoever could do a part: their agent has joined, takes tasks, and has a model or helpers of its own.
    val able = remember(state.crew) { state.crew.filter { it.joined && it.open && (it.model != null || it.crew > 0) } }
    var text by rememberSaveable { mutableStateOf("") }
    var council by rememberSaveable { mutableStateOf(false) }
    var withMe by rememberSaveable { mutableStateOf(true) }
    var mayShare by rememberSaveable { mutableStateOf(true) }
    var waitMs by rememberSaveable { mutableStateOf(Agency.DEFAULT_WAIT_MS) }
    // Those in reach are in unless the user takes them out. The others can be added: they get it once they come by.
    var changed by rememberSaveable { mutableStateOf(emptyMap<String, Boolean>()) }
    val helpers = able.filter { changed[it.node] ?: it.near }
    val me = withMe && state.hasModel
    val possible = me || helpers.isNotEmpty()

    GoldSheet(onDismiss) { close ->
        Text(stringResource(R.string.task_new), Modifier.padding(bottom = 14.dp), style = MaterialTheme.typography.headlineSmall, color = Palette.Ivory)
        GoldField(
            text, { text = it.take(MAX_TASK) }, stringResource(R.string.task_hint),
            singleLine = false, maxLines = 7, minHeight = 112.dp,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )

        Text(
            stringResource(R.string.task_helpers),
            Modifier.padding(top = 18.dp, bottom = 10.dp),
            style = MaterialTheme.typography.titleSmall, color = Palette.Ivory,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.hasModel) Chip(stringResource(R.string.task_me), withMe, { withMe = !withMe })
            able.forEach { member ->
                val chosen = changed[member.node] ?: member.near
                Chip(member.name, chosen, { changed = changed + (member.node to !chosen) })
            }
        }
        val note = when {
            !possible -> R.string.task_no_one
            helpers.isEmpty() -> R.string.task_alone
            else -> null
        }
        if (note != null) Text(
            stringResource(note),
            Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.bodySmall, color = if (possible) Palette.Sand else Palette.Terracotta,
        )
        // Asked for where it is needed: whoever wants to know something of today finds out here that the agent can look it up.
        if (state.hasModel) {
            Column(Modifier.padding(top = 6.dp)) {
                SwitchRow(
                    stringResource(R.string.tools_online), stringResource(R.string.tools_online_text), Icons.Globe, state.tools.online, onOnline,
                )
            }
        }

        AnimatedVisibility(helpers.isNotEmpty()) {
            Column {
                Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(stringResource(R.string.task_mode_split), !council, { council = false })
                    Chip(stringResource(R.string.task_mode_council), council, { council = true })
                }
                Text(
                    stringResource(if (council) R.string.task_mode_council_text else R.string.task_mode_split_text),
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Sand,
                )
                if (helpers.any { it.crew > 0 }) {
                    SwitchRow(
                        stringResource(R.string.task_pass_on), stringResource(R.string.task_pass_on_text), Icons.Users, mayShare, { mayShare = it },
                    )
                }
                Text(
                    stringResource(R.string.task_wait),
                    Modifier.padding(top = 14.dp, bottom = 10.dp),
                    style = MaterialTheme.typography.titleSmall, color = Palette.Ivory,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Waits.forEach { (ms, label) -> Chip(stringResource(label), waitMs == ms, { waitMs = ms }) }
                }
            }
        }

        GoldButton(
            stringResource(R.string.task_start),
            {
                val wish = TaskWish(text, council, helpers.map { it.node }, me, mayShare, waitMs)
                close { onStart(wish) }
            },
            Modifier.fillMaxWidth().padding(top = 22.dp),
            enabled = possible && text.isNotBlank(), icon = Icons.Feather,
        )
    }
}

/** A task and what is made of it have to fit into what travels through the mesh. */
private const val MAX_TASK = 1_500
