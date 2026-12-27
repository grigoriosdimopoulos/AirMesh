package com.airmesh.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.bluetooth.Obstacle
import com.airmesh.language.Language
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.IdentityCoin
import com.airmesh.ui.kit.KeyCard
import com.airmesh.ui.kit.Panel
import com.airmesh.ui.kit.QuietButton
import com.airmesh.ui.kit.SwitchRow
import com.airmesh.ui.kit.gilded
import com.airmesh.ui.model.OwnCard
import com.airmesh.ui.model.SettingsState
import com.airmesh.ui.theme.Palette

class SettingsActions(
    val onLanguage: (Language) -> Unit = {},
    val onVibration: (Boolean) -> Unit = {},
    val onCalm: (Boolean) -> Unit = {},
    val onPreviews: (Boolean) -> Unit = {},
    /** With forget the account and its chats disappear from this phone. */
    val onLogOut: (forget: Boolean) -> Unit = {},
    val onFix: (Obstacle) -> Unit = {},
    val onNotifications: () -> Unit = {},
    val onBattery: () -> Unit = {},
)

@Composable
fun SettingsScreen(state: SettingsState, language: Language, actions: SettingsActions, padding: PaddingValues) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(padding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Identity(state.card)
        Section(stringResource(R.string.settings_language)) {
            LanguageChips(language, actions.onLanguage, Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp))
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
        Section(stringResource(R.string.settings_account)) {
            Text(
                stringResource(R.string.settings_account_text),
                Modifier.padding(top = 8.dp, bottom = 14.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Sand,
            )
            QuietButton(
                stringResource(R.string.log_out), { leaving = true }, Modifier.fillMaxWidth().padding(bottom = 8.dp), Icons.LogOut,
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
    if (leaving) LogOutDialog(actions.onLogOut) { leaving = false }
}

/** Who the user is for everybody else. */
@Composable
private fun Identity(card: OwnCard) = Column(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    IdentityCoin(card.name, card.key, size = 176.dp)
    Text(card.name, Modifier.padding(top = 2.dp).gilded(), style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
    Text(stringResource(R.string.settings_spin), style = MaterialTheme.typography.bodySmall, color = Palette.Dust)
    KeyCard(
        card.name, card.key, stringResource(R.string.key_label), stringResource(R.string.key_back_mine),
        Modifier.padding(top = 18.dp),
    )
    Text(
        stringResource(R.string.key_mine_text),
        Modifier.widthIn(max = 420.dp).padding(vertical = 14.dp),
        style = MaterialTheme.typography.bodySmall, color = Palette.Sand, textAlign = TextAlign.Center,
    )
    KeyButtons(card)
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

/** The chats stay on the phone unless the user wants them gone. */
@Composable
private fun LogOutDialog(onLogOut: (forget: Boolean) -> Unit, onDismiss: () -> Unit) {
    var forget by rememberSaveable { mutableStateOf(false) }
    GoldDialog(
        stringResource(R.string.log_out_question), stringResource(R.string.log_out),
        {
            onDismiss()
            onLogOut(forget)
        },
        onDismiss,
    ) {
        Text(stringResource(R.string.log_out_text), style = MaterialTheme.typography.bodyMedium, color = Palette.Sand)
        SwitchRow(
            stringResource(R.string.log_out_forget), stringResource(R.string.log_out_forget_text), Icons.Trash, forget, { forget = it },
        )
    }
}
