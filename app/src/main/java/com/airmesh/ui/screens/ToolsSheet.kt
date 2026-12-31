package com.airmesh.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.airmesh.R
import com.airmesh.phone.Gate
import com.airmesh.phone.NoticeListener
import com.airmesh.ui.kit.CoinSwitch
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.QuietButton
import com.airmesh.ui.model.ToolGroup
import com.airmesh.ui.model.ToolLine
import com.airmesh.ui.model.ToolsState
import com.airmesh.ui.theme.Palette

@Composable
fun groupTitle(group: ToolGroup): String = stringResource(
    when (group) {
        ToolGroup.PHONE -> R.string.tools_group_phone
        ToolGroup.MESH -> R.string.tools_group_mesh
        ToolGroup.ACTS -> R.string.tools_group_acts
        ToolGroup.COUNTS -> R.string.tools_group_counts
        ToolGroup.ONLINE -> R.string.tools_group_online
    },
)

fun groupIcon(group: ToolGroup): ImageVector = when (group) {
    ToolGroup.PHONE -> Icons.Smartphone
    ToolGroup.MESH -> Icons.Radar
    ToolGroup.ACTS -> Icons.Zap
    ToolGroup.COUNTS -> Icons.Calculator
    ToolGroup.ONLINE -> Icons.Globe
}

/** How many of the tools of a kind the agent has at hand right now. */
@Composable
fun groupCount(group: ToolGroup, tools: List<ToolLine>): String {
    if (group == ToolGroup.ONLINE) return stringResource(R.string.tools_ready_count, tools.count { it.usable }, tools.size)
    val always = tools.count { !it.switched }
    val switched = tools.filter { it.switched && !it.missing }
    return listOfNotNull(
        if (always > 0) stringResource(R.string.tools_always, always) else null,
        if (switched.isNotEmpty()) stringResource(R.string.tools_open_count, switched.count { it.on && it.granted }, switched.size) else null,
    ).joinToString(" · ")
}

/**
 * The tools of one kind: what each of them is asked, and a switch for every one that reads something of the
 * user. Those are closed until the user switches them on here, and only then is Android asked whether the
 * app may look.
 */
@Composable
fun ToolsSheet(
    group: ToolGroup,
    state: ToolsState,
    onTools: (names: Set<String>, on: Boolean) -> Unit,
    onLooked: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val tools = group.of(state.tools)
    // Those that it said no to, which are shown the way to its settings.
    var denied by rememberSaveable { mutableStateOf(emptyList<String>()) }
    // The one that only a page of the settings can open, where the user is sent with a word of explanation.
    var explained by rememberSaveable { mutableStateOf<String?>(null) }
    // The one that the user went to the settings for, and that is switched on when they come back with it allowed.
    var awaited by rememberSaveable { mutableStateOf<String?>(null) }

    // Those that Android is being asked about: two tools may need the same permission, and only the one whose
    // switch was turned is switched on by the answer.
    var asking by rememberSaveable { mutableStateOf(emptyList<String>()) }

    val permissions = rememberLauncherForActivityResult(RequestMultiplePermissions()) { answers ->
        // Android answers none of its questions while another question of the app is still open, and that
        // is no refusal.
        val meant = asking.filter { tool -> Gate.permissions(tool).let { it.isNotEmpty() && answers.keys.containsAll(it) } }
        asking = emptyList()
        val (given, kept) = meant.partition { Gate.granted(context, it) }
        if (given.isNotEmpty()) onTools(given.toSet(), true)
        denied = denied - given.toSet() + kept.filter { it !in denied }
        onLooked()
    }
    // What they allowed where Android keeps its permissions counts from the moment that they are back.
    val back by rememberUpdatedState {
        onLooked()
        awaited?.takeIf { Gate.granted(context, it) }?.let { tool ->
            onTools(setOf(tool), true)
            denied = denied - tool
            if (explained == tool) explained = null
            awaited = null
        }
    }
    val pages = rememberLauncherForActivityResult(StartActivityForResult()) { back() }
    LifecycleResumeEffect(Unit) {
        back()
        onPauseOrDispose { }
    }

    fun switchOn(names: List<String>) {
        val (free, closed) = names.partition { Gate.granted(context, it) }
        if (free.isNotEmpty()) onTools(free.toSet(), true)
        val asked = closed.filterNot(Gate::special)
        when {
            asked.isNotEmpty() -> {
                asking = asked
                permissions.launch(asked.flatMap { Gate.permissions(it) }.distinct().toTypedArray())
            }
            closed.isNotEmpty() -> explained = closed.first()
        }
    }

    fun open(tool: String, page: Intent) {
        awaited = tool
        try {
            pages.launch(page)
        } catch (_: ActivityNotFoundException) {
            // Some phones lack the page of one app, and all of them have the list.
            pages.launch(if (Gate.special(tool)) Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) else Intent(Settings.ACTION_SETTINGS))
        }
    }

    GoldSheet(onDismiss) {
        SheetTitle(
            groupTitle(group),
            stringResource(
                when (group) {
                    ToolGroup.PHONE -> R.string.tools_phone_text
                    ToolGroup.MESH -> R.string.tools_mesh_text
                    ToolGroup.ACTS -> R.string.tools_acts_text
                    ToolGroup.COUNTS -> R.string.tools_counts_text
                    ToolGroup.ONLINE -> R.string.tools_online_group_text
                },
            ),
        )
        // Not the one that takes a page of the settings: nobody is sent there without having asked for it.
        val closed = tools.filter { it.switched && !it.missing && !it.on && !Gate.special(it.name) }
        if (closed.size > 1) {
            QuietButton(
                stringResource(R.string.tools_all_on), { switchOn(closed.map { it.name }) },
                Modifier.align(Alignment.End).testTag("tools-all"),
            )
        }
        Column(Modifier.animateContentSize()) {
            tools.forEachIndexed { index, tool ->
                if (index > 0) HorizontalDivider(color = Palette.Hairline)
                ToolRow(tool) { on -> if (on) switchOn(listOf(tool.name)) else onTools(setOf(tool.name), false) }
                val special = Gate.special(tool.name)
                when {
                    // Asked for, and Android wants a page of its settings for it: said before they are sent there.
                    special && (explained == tool.name || tool.refused) -> Help(
                        tool.name,
                        listOfNotNull(
                            stringResource(if (tool.refused) R.string.tool_refused_access else R.string.tools_notices_title),
                            stringResource(R.string.tools_notices_text),
                            // From Android 13 on, for apps that come from outside a store.
                            stringResource(R.string.tools_restricted).takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU },
                        ),
                        stringResource(R.string.tools_open_settings),
                    ) { open(tool.name, NoticeListener.settings(context)) }
                    !special && (tool.refused || tool.name in denied) -> Help(
                        tool.name,
                        listOfNotNull(
                            stringResource(R.string.tool_refused),
                            // From Android 15 on the same holds for text messages.
                            stringResource(R.string.tools_restricted).takeIf { tool.name == "sms" && Build.VERSION.SDK_INT >= RESTRICTS_SMS },
                        ),
                        stringResource(R.string.tools_app_settings),
                    ) { open(tool.name, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
                }
            }
        }
    }
}

/** Android 15. */
private const val RESTRICTS_SMS = 35

/** A tool, an example of what it is asked, and how it stands. */
@Composable
private fun ToolRow(tool: ToolLine, onChange: (Boolean) -> Unit) {
    val touch = LocalTouch.current
    val switch = tool.switched && !tool.missing
    // Switched on by the user and let in by Android: with one of the two missing it is closed, and the
    // switch says so. Turning it then asks Android once more.
    val open = tool.on && tool.granted
    val state = stringResource(
        when {
            tool.leftOut -> R.string.tool_left_out
            tool.missing -> R.string.tool_missing
            switch -> if (open) R.string.tool_on else R.string.tool_off
            tool.lent -> R.string.tool_lent_state
            tool.online -> if (tool.ready) R.string.tool_ready else R.string.tool_waiting
            else -> R.string.tool_always
        },
    )
    val english = LocalContext.current.resources.configuration.locales[0].language == "en"
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (switch) Modifier.toggleable(open, role = Role.Switch) {
                    touch.tick()
                    onChange(it)
                } else Modifier,
            )
            .semantics(mergeDescendants = true) { stateDescription = state }
            .testTag("tool-${tool.name}")
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val lit = if (switch) open else tool.usable && !tool.missing
        Icon(
            toolIcon(tool.name), null,
            Modifier.size(38.dp).clip(CircleShape).background(if (lit) Palette.Gold.copy(alpha = 0.12f) else Palette.Smoke).padding(9.dp),
            tint = if (lit) Palette.GoldLight else Palette.Dust,
        )
        Column(Modifier.weight(1f)) {
            Text(toolName(tool.name), style = MaterialTheme.typography.titleMedium, color = if (tool.missing) Palette.Sand else Palette.Ivory)
            val under = when {
                tool.missing -> state
                else -> tool.example?.let { if (english) it.first else it.second }
            }
            if (under != null) Text(under, style = MaterialTheme.typography.bodySmall, color = if (tool.missing) Palette.Dust else Palette.Sand)
            // The tools that tell the internet something of the user say so where their switch is, before it is turned.
            val note = when (tool.name) {
                "around" -> R.string.tool_around_note
                "outside" -> R.string.tool_outside_note
                else -> null
            }
            if (note != null && !tool.missing) {
                Text(
                    stringResource(note), Modifier.padding(top = 4.dp).testTag("tool-note-${tool.name}"),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Dust,
                )
            }
        }
        when {
            tool.missing -> Unit
            switch -> CoinSwitch(open)
            tool.lent -> Icon(Icons.Users, null, Modifier.padding(end = 8.dp).size(20.dp), tint = Palette.Gold)
            tool.usable -> Icon(Icons.Check, null, Modifier.padding(end = 8.dp).size(20.dp), tint = Palette.GoldLight)
            else -> Icon(Icons.Clock, null, Modifier.padding(end = 8.dp).size(20.dp), tint = Palette.Dust)
        }
    }
}

/** What stands between a tool and what it reads, and the way to the page where the user lifts it. */
@Composable
private fun Help(tool: String, lines: List<String>, button: String, onOpen: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(start = 52.dp, bottom = 10.dp).testTag("tool-help-$tool"),
) {
    lines.forEachIndexed { index, line ->
        Text(
            line,
            Modifier.padding(bottom = 6.dp),
            style = if (index == 0) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
            color = if (index == 0) Palette.Terracotta else Palette.Sand,
        )
    }
    QuietButton(button, onOpen, Modifier.align(Alignment.End).testTag("tool-open-$tool"), icon = Icons.Settings)
}
