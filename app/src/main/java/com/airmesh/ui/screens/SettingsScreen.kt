package com.airmesh.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.airmesh.R
import com.airmesh.bluetooth.Obstacle
import com.airmesh.ui.hermes.GoldButton
import com.airmesh.ui.hermes.GoldField
import com.airmesh.ui.hermes.Icons
import com.airmesh.ui.hermes.IdentityCoin
import com.airmesh.ui.hermes.Panel
import com.airmesh.ui.hermes.QuietButton
import com.airmesh.ui.hermes.SwitchRow
import com.airmesh.ui.hermes.gilded
import com.airmesh.ui.hermes.goldFrame
import com.airmesh.ui.model.SettingsState
import com.airmesh.ui.theme.Palette

class SettingsActions(
    val onRename: (String) -> Unit,
    val onVibration: (Boolean) -> Unit,
    val onCalm: (Boolean) -> Unit,
    val onPreviews: (Boolean) -> Unit,
    val onFix: (Obstacle) -> Unit,
    val onNotifications: () -> Unit,
    val onBattery: () -> Unit,
)

@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions, padding: PaddingValues) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(padding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IdentityCoin(state.name, state.seal)
            Text(state.name, Modifier.gilded(), style = MaterialTheme.typography.displaySmall)
            Text(stringResource(R.string.settings_spin), style = MaterialTheme.typography.bodySmall, color = Palette.Dust)
            QuietButton(
                stringResource(R.string.settings_rename), { renaming = true }, Modifier.padding(top = 6.dp), Icons.Pencil,
            )
        }
        Health(state, actions)
        Section(stringResource(R.string.settings_feel)) {
            SwitchRow(
                stringResource(R.string.settings_vibration), stringResource(R.string.settings_vibration_text),
                Icons.Vibrate, state.vibration, actions.onVibration,
            )
            SwitchRow(
                stringResource(R.string.settings_calm), stringResource(R.string.settings_calm_text),
                Icons.Sparkles, state.calm, actions.onCalm,
            )
            SwitchRow(
                stringResource(R.string.settings_previews), stringResource(R.string.settings_previews_text),
                Icons.Bell, state.previews, actions.onPreviews,
            )
        }
        Section(stringResource(R.string.settings_seal)) {
            Text(
                stringResource(R.string.settings_seal_text),
                Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Sand,
            )
        }
        Text(
            stringResource(R.string.settings_about, state.version),
            Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Dust,
            textAlign = TextAlign.Center,
        )
    }
    if (renaming) RenameDialog(state.name, actions.onRename) { renaming = false }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Panel(Modifier.padding(horizontal = 16.dp), PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 10.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

/** Whether messages can come and go, and a way to repair whatever is in their way. */
@Composable
private fun Health(state: SettingsState, actions: SettingsActions) = Section(stringResource(R.string.settings_health)) {
    val obstacle = state.obstacle
    val texts = obstacle?.let(::textsOf)
    Condition(
        icon = if (obstacle == null) Icons.Bluetooth else Icons.BluetoothOff,
        title = stringResource(R.string.health_radio),
        detail = when {
            texts != null -> stringResource(texts.title)
            state.visible -> stringResource(R.string.health_radio_on)
            state.searching -> stringResource(R.string.health_radio_hidden)
            else -> stringResource(R.string.health_radio_starting)
        },
        good = obstacle == null,
        settled = state.visible || state.searching,
        button = texts?.button?.let { stringResource(it) },
        onFix = { obstacle?.let(actions.onFix) },
    )
    HorizontalDivider(color = Palette.Hairline)
    Condition(
        icon = Icons.Route,
        title = stringResource(R.string.health_links),
        detail =
            if (state.links == 0) stringResource(R.string.health_links_none)
            else pluralStringResource(R.plurals.health_links_some, state.links, state.links),
        good = true,
    )
    HorizontalDivider(color = Palette.Hairline)
    Condition(
        icon = Icons.Bell,
        title = stringResource(R.string.health_notifications),
        detail = stringResource(if (state.notifications) R.string.health_notifications_ok else R.string.health_notifications_off),
        good = state.notifications,
        button = stringResource(R.string.health_battery_button).takeIf { !state.notifications },
        onFix = actions.onNotifications,
    )
    HorizontalDivider(color = Palette.Hairline)
    Condition(
        icon = Icons.Battery,
        title = stringResource(R.string.health_battery),
        detail = stringResource(if (state.unlimited) R.string.health_battery_ok else R.string.health_battery_limited),
        good = state.unlimited,
        button = stringResource(R.string.health_battery_button).takeIf { !state.unlimited },
        onFix = actions.onBattery,
    )
}

@Composable
private fun Condition(
    icon: ImageVector, title: String, detail: String, good: Boolean, settled: Boolean = true, button: String? = null,
    onFix: () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (good) Palette.Gold else Palette.Terracotta)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = if (good) Palette.Sand else Palette.Terracotta)
        }
        if (button != null) QuietButton(button, onFix)
        else if (good && settled) Icon(Icons.Check, null, Modifier.size(20.dp), tint = Palette.Gold)
    }
}

@Composable
private fun RenameDialog(current: String, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    val focus = remember { FocusRequester() }
    fun save() {
        if (name.isBlank()) return
        onRename(name)
        onDismiss()
    }
    Dialog(onDismiss) {
        val shape = RoundedCornerShape(28.dp)
        Column(
            Modifier.clip(shape).background(Palette.Onyx).goldFrame(shape).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(stringResource(R.string.settings_rename), style = MaterialTheme.typography.headlineSmall)
            GoldField(
                name,
                { name = limitName(it) },
                stringResource(R.string.intro_name_hint),
                Modifier.focusRequester(focus),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                actions = KeyboardActions { save() },
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            ) {
                QuietButton(stringResource(R.string.cancel), onDismiss)
                GoldButton(stringResource(R.string.settings_save), ::save, enabled = name.isNotBlank())
            }
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}
