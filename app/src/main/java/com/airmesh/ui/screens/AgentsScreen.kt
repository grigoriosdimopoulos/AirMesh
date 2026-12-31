package com.airmesh.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.agents.Mind
import com.airmesh.agents.Stage
import com.airmesh.agents.Standing
import com.airmesh.agents.Tempo
import com.airmesh.ui.kit.Coin
import com.airmesh.ui.kit.Constellation
import com.airmesh.ui.kit.CrewStar
import com.airmesh.ui.kit.GoldButton
import com.airmesh.ui.kit.GoldField
import com.airmesh.ui.kit.Halo
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.Panel
import com.airmesh.ui.kit.QuietButton
import com.airmesh.ui.kit.RoundButton
import com.airmesh.ui.kit.SwitchRow
import com.airmesh.ui.kit.WaitingFeather
import com.airmesh.ui.kit.gilded
import com.airmesh.ui.kit.glass
import com.airmesh.ui.kit.yields
import com.airmesh.ui.model.AgentsState
import com.airmesh.ui.model.CrewLine
import com.airmesh.ui.model.LeadLine
import com.airmesh.ui.model.TaskLine
import com.airmesh.ui.model.TaskWish
import com.airmesh.ui.model.ToolGroup
import com.airmesh.ui.model.ToolLine
import com.airmesh.ui.model.ToolsState
import com.airmesh.ui.theme.Palette

class AgentsActions(
    /** Lets the user pick the file of a model. */
    val onAddModel: () -> Unit = {},
    val onCancelImport: () -> Unit = {},
    val onForgetImportError: () -> Unit = {},
    /** Null for no model at all. */
    val onChoose: (file: String?) -> Unit = {},
    val onDeleteModel: (file: String) -> Unit = {},
    val onGift: (String) -> Unit = {},
    val onOpen: (Boolean) -> Unit = {},
    val onSharing: (Boolean) -> Unit = {},
    /** Lets the agent use the internet for its tools, or not any more. */
    val onOnline: (Boolean) -> Unit = {},
    /** Lets the agent read what the tools of these names are for, or not any more. */
    val onTools: (names: Set<String>, on: Boolean) -> Unit = { _, _ -> },
    /** The user may have allowed something where Android keeps its permissions. */
    val onLooked: () -> Unit = {},
    val onInvite: (chatId: Long) -> Unit = {},
    val onDismiss: (node: String) -> Unit = {},
    val onAnswer: (node: String, joins: Boolean) -> Unit = { _, _ -> },
    val onLeave: (node: String) -> Unit = {},
    val onStart: (TaskWish) -> Unit = {},
    val onTask: (id: String) -> Unit = {},
)

private enum class AgentSheet { MODELS, INVITE, TASK }

/** So many tasks are shown before the user asks for all of them. */
private const val TASKS_SHOWN = 4

/** The agent of the user, those whose agents work for it, and what they have done together. */
@Composable
fun AgentsScreen(state: AgentsState, gift: String, actions: AgentsActions, padding: PaddingValues) {
    var sheet by rememberSaveable { mutableStateOf<AgentSheet?>(null) }
    // The kind of tools that the user looks at.
    var toolGroup by rememberSaveable { mutableStateOf<ToolGroup?>(null) }
    var allTasks by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<CrewLine?>(null) }
    var leaving by remember { mutableStateOf<LeadLine?>(null) }
    val invitations = state.leads.filter { it.standing == Standing.ASKED }
    val tasks = if (allTasks) state.tasks else state.tasks.take(TASKS_SHOWN)

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = padding,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item("header") { Header(state) }
        if (state.fallen != null) item("fallen") {
            Box(Modifier.padding(horizontal = 16.dp)) {
                Banner(Icons.Alert, state.fallen, stringResource(R.string.agent_fallen, state.fallen), alarming = true)
            }
        }
        items(invitations, key = { "invitation-${it.node}" }) { lead ->
            Invitation(lead, { actions.onAnswer(lead.node, true) }, { actions.onAnswer(lead.node, false) }, Modifier.animateItem())
        }
        item("agent") { MyAgent(state, gift, actions.onGift) { sheet = AgentSheet.MODELS } }
        // As long as nobody could do one, the way to a model is the only golden button.
        if (state.hasModel || state.crew.any { it.joined }) item("new") {
            GoldButton(
                stringResource(R.string.task_new), { sheet = AgentSheet.TASK },
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp), icon = Icons.Feather,
            )
        }
        // Below what is used most: a task is given far more often than a tool is switched.
        item("tools") { Tools(state.tools, actions.onOnline) { toolGroup = it } }
        item("tasks") {
            Row(
                Modifier.fillMaxWidth().padding(start = 26.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.tasks_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (state.busy) WaitingFeather(Modifier.size(26.dp))
            }
        }
        if (state.tasks.isEmpty()) item("no-tasks") {
            Text(
                stringResource(R.string.tasks_empty),
                Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium, color = Palette.Sand,
            )
        }
        items(tasks, key = { it.id }) { task -> TaskCard(task, { actions.onTask(task.id) }, Modifier.animateItem()) }
        if (state.tasks.size > TASKS_SHOWN && !allTasks) item("all-tasks") {
            QuietButton(stringResource(R.string.tasks_all, state.tasks.size), { allTasks = true }, Modifier.padding(top = 8.dp))
        }
        item("crew") {
            Crew(state.crew, onInvite = { sheet = AgentSheet.INVITE }, onRemove = { removing = it })
        }
        item("serving") { Serving(state, actions, onLeave = { leaving = it }) }
    }

    when (sheet) {
        AgentSheet.MODELS -> ModelsSheet(state, actions) { sheet = null }
        AgentSheet.INVITE -> InviteSheet(state.contacts, actions.onInvite) { sheet = null }
        AgentSheet.TASK -> NewTaskSheet(state, actions.onStart, actions.onOnline) { sheet = null }
        null -> Unit
    }
    toolGroup?.let { group -> ToolsSheet(group, state.tools, actions.onTools, actions.onLooked) { toolGroup = null } }
    removing?.let { member ->
        ConfirmDialog(
            title = stringResource(R.string.crew_remove_question, member.name),
            text = stringResource(R.string.crew_remove_text),
            confirm = stringResource(R.string.crew_remove),
            onConfirm = { actions.onDismiss(member.node) },
            onDismiss = { removing = null },
        )
    }
    leaving?.let { lead ->
        ConfirmDialog(
            title = stringResource(R.string.serve_leave_question, lead.name),
            text = stringResource(R.string.serve_leave_text),
            confirm = stringResource(R.string.serve_leave),
            onConfirm = { actions.onLeave(lead.node) },
            onDismiss = { leaving = null },
        )
    }
}

@Composable
private fun Header(state: AgentsState) = Column(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val stars = remember(state.crew) {
        state.crew.filter { it.standing == Standing.JOINED || it.standing == Standing.ASKED }
            .map { CrewStar(it.name, it.joined, it.near, if (it.joined) it.crew else 0) }
    }
    Constellation(state.name, stars, thinking = state.mind.state == Mind.State.THINKING, busy = state.busy)
    Text(stringResource(R.string.agents_title), Modifier.gilded(), style = MaterialTheme.typography.displaySmall)
    Text(
        stringResource(R.string.agents_subtitle),
        Modifier.widthIn(max = 420.dp).padding(top = 2.dp),
        style = MaterialTheme.typography.bodyMedium, color = Palette.Sand, textAlign = TextAlign.Center,
    )
}

@Composable
private fun Section(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Panel(
        modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

/** Somebody asks for the agent of the user. */
@Composable
private fun Invitation(lead: LeadLine, onJoin: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .glass(shape, 1f)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Coin(lead.name, size = 48.dp, halo = if (lead.near) Halo.LINKED else Halo.AROUND)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.serve_invited, lead.name), style = MaterialTheme.typography.titleMedium, color = Palette.Ivory)
                Text(stringResource(R.string.serve_text), style = MaterialTheme.typography.bodySmall, color = Palette.Sand)
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End), Alignment.CenterVertically) {
            QuietButton(stringResource(R.string.serve_decline), onDecline)
            GoldButton(stringResource(R.string.serve_accept), onJoin, icon = Icons.Check)
        }
    }
}

@Composable
private fun mindText(state: Mind.State) = stringResource(
    when (state) {
        Mind.State.ASLEEP -> R.string.mind_asleep
        Mind.State.WAKING -> R.string.mind_waking
        Mind.State.THINKING -> R.string.mind_thinking
        Mind.State.AWAKE -> R.string.mind_awake
        Mind.State.BROKEN -> R.string.mind_broken
    },
)

/** What the agent of the user thinks with, and what it is good at. */
@Composable
private fun MyAgent(state: AgentsState, gift: String, onGift: (String) -> Unit, onModels: () -> Unit) =
    Section(stringResource(R.string.agent_mine), Modifier.animateContentSize()) {
        val model = state.mind.model
        if (model == null) {
            Text(
                stringResource(R.string.agent_no_model),
                Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.titleMedium, color = Palette.GoldLight,
            )
            Text(
                stringResource(R.string.agent_no_model_text),
                Modifier.padding(top = 4.dp, bottom = 14.dp),
                style = MaterialTheme.typography.bodyMedium, color = Palette.Sand,
            )
            GoldButton(
                stringResource(if (state.models.isEmpty()) R.string.models_add else R.string.agent_choose_model), onModels,
                Modifier.fillMaxWidth().padding(bottom = 6.dp), icon = Icons.Sparkles,
            )
            return@Section
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconCoin(Icons.Sparkles)
            Column(Modifier.weight(1f)) {
                Text(model.title, style = MaterialTheme.typography.titleMedium, color = Palette.Ivory, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val busy = state.mind.state == Mind.State.THINKING || state.mind.state == Mind.State.WAKING
                    PulseDot(busy)
                    Text(
                        mindText(state.mind.state),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.mind.state == Mind.State.BROKEN) Palette.Terracotta else Palette.Sand,
                    )
                }
            }
            QuietButton(stringResource(R.string.agent_models), onModels)
        }
        state.mind.tempo?.let { TempoText(it) }
        HorizontalDivider(color = Palette.Hairline)
        Text(
            stringResource(R.string.agent_gift),
            Modifier.padding(top = 14.dp, bottom = 8.dp),
            style = MaterialTheme.typography.titleSmall, color = Palette.Ivory,
        )
        GoldField(gift, onGift, stringResource(R.string.agent_gift_hint))
        Text(
            stringResource(R.string.agent_gift_text),
            Modifier.padding(top = 8.dp, bottom = 6.dp),
            style = MaterialTheme.typography.bodySmall, color = Palette.Sand,
        )
    }

/** What the agent can do besides thinking, kind by kind, and whether it may go online for it. */
@Composable
private fun Tools(state: ToolsState, onOnline: (Boolean) -> Unit, onGroup: (ToolGroup) -> Unit) =
    Section(stringResource(R.string.tools_title), Modifier.animateContentSize()) {
        Text(
            stringResource(R.string.tools_text),
            Modifier.padding(top = 8.dp, bottom = 6.dp),
            style = MaterialTheme.typography.bodyMedium, color = Palette.Sand,
        )
        ToolGroup.entries.forEach { group ->
            val tools = group.of(state.tools)
            if (tools.isNotEmpty()) ToolGroupRow(group, tools) { onGroup(group) }
        }
        HorizontalDivider(Modifier.padding(top = 6.dp), color = Palette.Hairline)
        SwitchRow(
            stringResource(R.string.tools_online), stringResource(R.string.tools_online_text), Icons.Globe, state.online, onOnline,
        )
        val note = when {
            state.lenders.isNotEmpty() -> stringResource(R.string.tools_lent, state.lenders.joinToString(", ")) to Palette.Gold
            state.online && !state.connected -> stringResource(R.string.tools_no_way) to Palette.Terracotta
            else -> null
        }
        if (note != null) Text(
            note.first,
            Modifier.padding(bottom = 8.dp).testTag("tools-note"),
            style = MaterialTheme.typography.bodySmall, color = note.second,
        )
    }

/** The tools of one kind in a line: how many of them are at hand, and the way to each of them. */
@Composable
private fun ToolGroupRow(group: ToolGroup, tools: List<ToolLine>, onOpen: () -> Unit) {
    val touch = LocalTouch.current
    // Lit when the agent can use at least one of them right now.
    val lit = tools.any { it.usable && !it.missing }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button) {
                touch.tick()
                onOpen()
            }
            .testTag("tools-${group.name.lowercase()}")
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            groupIcon(group), null,
            Modifier.size(40.dp).clip(CircleShape).background(if (lit) Palette.Gold.copy(alpha = 0.12f) else Palette.Smoke).padding(10.dp),
            tint = if (lit) Palette.GoldLight else Palette.Dust,
        )
        Column(Modifier.weight(1f)) {
            Text(groupTitle(group), style = MaterialTheme.typography.titleMedium, color = Palette.Ivory)
            Text(groupCount(group, tools), style = MaterialTheme.typography.bodySmall, color = Palette.Sand)
        }
        Icon(Icons.Forward, null, Modifier.size(18.dp), tint = Palette.Dust)
    }
}

/**
 * How the last thought of the model went on this phone. For whoever wonders why an answer took as long
 * as it did, and so that a picture of the screen tells somebody else.
 */
@Composable
private fun TempoText(tempo: Tempo) {
    @Composable
    fun seconds(ms: Long) = (ms / 100).let { stringResource(R.string.tempo_seconds, it / 10, it % 10) }
    val pace = tempo.pace
    val rate = if (pace.writeMs > 0) pace.written * 10_000L / pace.writeMs else 0L
    val lines = listOfNotNull(
        stringResource(
            R.string.tempo_thought, pace.read, seconds(pace.readMs), pace.written, seconds(pace.writeMs),
            stringResource(R.string.tempo_rate, rate / 10, rate % 10),
        ),
        // Which build of the library computes is the same word in every language.
        stringResource(
            R.string.tempo_threads, pace.threads, pace.cores,
            tempo.library.orEmpty().removePrefix("airmesh_llm").trim('_').ifEmpty { "plain" },
        ),
        tempo.wakeMs?.let { stringResource(R.string.tempo_woke, seconds(it)) },
    )
    Text(
        lines.joinToString("\n"),
        Modifier.padding(bottom = 12.dp).testTag("tempo"),
        style = MaterialTheme.typography.bodySmall, color = Palette.Sand,
    )
}

/** What became of a task, at a glance. */
@Composable
fun stageText(stage: Stage) = stringResource(
    when (stage) {
        Stage.PLANNING -> R.string.stage_planning
        Stage.WAITING -> R.string.stage_waiting
        Stage.MERGING -> R.string.stage_merging
        Stage.WORKING -> R.string.stage_working
        Stage.DONE -> R.string.stage_done
        Stage.FAILED -> R.string.stage_failed
        Stage.CANCELLED -> R.string.stage_cancelled
    },
)

fun stageColor(stage: Stage): Color = when (stage) {
    Stage.DONE -> Palette.GoldLight
    Stage.FAILED -> Palette.Terracotta
    Stage.CANCELLED -> Palette.Dust
    else -> Palette.Sand
}

/** A sign in a ring that says how a task is doing. */
@Composable
fun StageSign(stage: Stage, modifier: Modifier = Modifier) = Box(
    modifier.size(44.dp).clip(CircleShape).background(Palette.Smoke),
    contentAlignment = Alignment.Center,
) {
    val icon: ImageVector? = when (stage) {
        Stage.DONE -> Icons.Check
        Stage.FAILED -> Icons.Alert
        Stage.CANCELLED -> Icons.Close
        else -> null
    }
    if (icon != null) Icon(icon, null, Modifier.size(21.dp), tint = stageColor(stage)) else WaitingFeather(Modifier.size(30.dp))
}

@Composable
private fun TaskCard(task: TaskLine, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .yields(interaction, 0.02f)
            .glass(RoundedCornerShape(24.dp), if (task.unseen) 1f else 0f)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        StageSign(task.stage)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (task.from != null) {
                Text(stringResource(R.string.task_for, task.from), style = MaterialTheme.typography.labelMedium, color = Palette.Gold)
            }
            Text(task.text, style = MaterialTheme.typography.bodyLarge, color = Palette.Ivory, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val progress = if (task.stage.open && task.parts > 1) " · " + stringResource(R.string.tasks_progress, task.answered, task.parts) else ""
            Text(stageText(task.stage) + progress, style = MaterialTheme.typography.bodySmall, color = stageColor(task.stage))
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(shortTime(task.at), style = MaterialTheme.typography.labelMedium, color = Palette.Dust)
            if (task.unseen) Box(Modifier.size(10.dp).background(Palette.Gold, CircleShape))
        }
    }
}

/** What the list says about somebody whose agent was asked. */
@Composable
private fun standingText(member: CrewLine): Pair<String, Color> = when {
    member.standing == Standing.ASKED -> stringResource(R.string.crew_asked) to Palette.Dust
    member.standing == Standing.DECLINED -> stringResource(R.string.crew_declined) to Palette.Dust
    member.standing == Standing.LEFT -> stringResource(R.string.crew_left) to Palette.Dust
    !member.near -> stringResource(R.string.crew_away) to Palette.Dust
    !member.open -> stringResource(R.string.crew_paused) to Palette.Dust
    member.model != null -> member.model to Palette.Sand
    member.crew > 0 -> pluralStringResource(R.plurals.crew_sub, member.crew, member.crew) to Palette.Gold
    else -> stringResource(R.string.crew_no_model) to Palette.Dust
}

/** Those whose agents work for the user. */
@Composable
private fun Crew(crew: List<CrewLine>, onInvite: () -> Unit, onRemove: (CrewLine) -> Unit) =
    Section(stringResource(R.string.crew_title), Modifier.animateContentSize()) {
        Text(
            stringResource(R.string.crew_text),
            Modifier.padding(top = 8.dp, bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = Palette.Sand,
        )
        if (crew.isEmpty()) {
            Text(
                stringResource(R.string.crew_empty),
                Modifier.padding(bottom = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = Palette.Dust,
            )
        }
        crew.forEachIndexed { index, member ->
            if (index > 0) HorizontalDivider(color = Palette.Hairline)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val halo = when {
                    member.joined && member.near -> Halo.LINKED
                    member.joined -> Halo.AROUND
                    else -> Halo.NONE
                }
                Coin(member.name, size = 46.dp, halo = halo)
                Column(Modifier.weight(1f)) {
                    val (text, color) = standingText(member)
                    Text(member.name, style = MaterialTheme.typography.titleMedium, color = Palette.Ivory, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    // Somebody with a model and helpers of their own does both.
                    if (member.joined && member.crew > 0 && member.model != null && member.near && member.open) Row(
                        Modifier.padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Users, null, Modifier.size(13.dp), tint = Palette.Gold)
                        Text(
                            pluralStringResource(R.plurals.crew_sub, member.crew, member.crew),
                            style = MaterialTheme.typography.bodySmall, color = Palette.Gold,
                        )
                    }
                }
                RoundButton(Icons.Close, stringResource(R.string.crew_remove_name, member.name), { onRemove(member) }, tint = Palette.Dust)
            }
        }
        QuietButton(stringResource(R.string.crew_invite), onInvite, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), Icons.Plus)
    }

/** For whom the agent of the user works, and how willingly. */
@Composable
private fun Serving(state: AgentsState, actions: AgentsActions, onLeave: (LeadLine) -> Unit) =
    Section(stringResource(R.string.serve_title), Modifier.animateContentSize()) {
        val joined = state.leads.filter { it.standing == Standing.JOINED }
        Text(
            stringResource(R.string.serve_text),
            Modifier.padding(top = 8.dp, bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = Palette.Sand,
        )
        if (joined.isEmpty()) {
            Text(
                stringResource(R.string.serve_empty),
                Modifier.padding(bottom = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = Palette.Dust,
            )
        }
        joined.forEach { lead ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Coin(lead.name, size = 46.dp, halo = if (lead.near) Halo.LINKED else Halo.AROUND)
                Column(Modifier.weight(1f)) {
                    Text(lead.name, style = MaterialTheme.typography.titleMedium, color = Palette.Ivory, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(if (lead.near) R.string.serve_joined else R.string.crew_away),
                        style = MaterialTheme.typography.bodySmall, color = if (lead.near) Palette.Sand else Palette.Dust,
                    )
                }
                RoundButton(Icons.LogOut, stringResource(R.string.serve_leave_name, lead.name), { onLeave(lead) }, tint = Palette.Dust)
            }
            HorizontalDivider(color = Palette.Hairline)
        }
        SwitchRow(
            stringResource(R.string.serve_open), stringResource(R.string.serve_open_text), Icons.Bell, state.habits.open, actions.onOpen,
        )
        SwitchRow(
            stringResource(R.string.serve_sharing), stringResource(R.string.serve_sharing_text),
            Icons.Users, state.habits.sharing, actions.onSharing,
        )
        AnimatedVisibility(state.servedTasks.isNotEmpty()) {
            Column {
                HorizontalDivider(color = Palette.Hairline)
                Text(
                    pluralStringResource(R.plurals.serve_count, state.served, state.served),
                    Modifier.padding(top = 14.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Sand,
                )
                state.servedTasks.forEach { task -> ServedRow(task) { actions.onTask(task.id) } }
            }
        }
    }

/** Something the agent did or does for somebody else. */
@Composable
private fun ServedRow(task: TaskLine, onClick: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Column(Modifier.weight(1f)) {
        Text(
            stringResource(R.string.task_for, task.from.orEmpty()) + " · " + stageText(task.stage),
            style = MaterialTheme.typography.labelMedium, color = stageColor(task.stage),
        )
        Text(task.text, style = MaterialTheme.typography.bodyMedium, color = Palette.Ivory, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Text(shortTime(task.at), style = MaterialTheme.typography.labelMedium, color = Palette.Dust)
    Icon(Icons.Forward, null, Modifier.size(16.dp), tint = Palette.Dust)
}
