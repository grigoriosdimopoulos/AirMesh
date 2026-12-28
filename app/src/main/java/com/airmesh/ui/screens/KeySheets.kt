package com.airmesh.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.mesh.PublicCode
import com.airmesh.ui.kit.GoldButton
import com.airmesh.ui.kit.GoldField
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.KeyCard
import com.airmesh.ui.kit.KeyField
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.LockState
import com.airmesh.ui.kit.QuietButton
import com.airmesh.ui.kit.RingLock
import com.airmesh.ui.model.KeyCheck
import com.airmesh.ui.model.KeyTarget
import com.airmesh.ui.model.OwnCard
import com.airmesh.ui.theme.Palette
import kotlinx.coroutines.delay

/** The digits in [text] as far as they fit into a public key. A key in the middle of a message counts alone. */
private fun digitsOf(text: String): String =
    PublicCode.parse(text)?.digits
        ?: text.mapNotNull { it.digitToIntOrNull() }.take(PublicCode.DIGITS).joinToString("")

/** How long the open lock is there to be seen. */
private const val OPEN_MS = 1_350L

/**
 * Asks for the public key of somebody, which is the password for writing to them. [onOpen] gets it
 * together with a name for the case that nobody knows whose key it is.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeySheet(
    target: KeyTarget, check: suspend (String) -> KeyCheck, onOpen: (key: String, name: String) -> Unit, onDismiss: () -> Unit,
) {
    var digits by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<KeyCheck>(KeyCheck.Incomplete) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(digits) { found = check(digits) }
    GoldSheet(onDismiss) { close ->
        LaunchedEffect(Unit) {
            // Once the sheet has arrived, otherwise the keyboard and the sheet get into each other's way.
            delay(420)
            if (digits.isEmpty()) focus.requestFocus()
        }
        val right = found as? KeyCheck.Right
        val unknown = right != null && right.name == null && target == KeyTarget.Anybody
        LaunchedEffect(right != null, unknown) {
            if (right == null) return@LaunchedEffect
            focusManager.clearFocus()
            if (unknown) return@LaunchedEffect
            delay(OPEN_MS)
            close { onOpen(digits, right.name.orEmpty()) }
        }
        val typing = WindowInsets.isImeVisible
        val lock by animateDpAsState(if (typing) 148.dp else 214.dp, spring(0.9f, 260f), label = "lock")
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(titleOf(target), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            AnimatedVisibility(!typing) {
                Text(
                    explanationOf(target),
                    Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodyMedium, color = Palette.Sand, textAlign = TextAlign.Center,
                )
            }
            RingLock(
                groups = digits.length / PublicCode.GROUP,
                state = when (found) {
                    KeyCheck.Incomplete -> LockState.LOCKED
                    is KeyCheck.Right -> LockState.OPEN
                    else -> LockState.JAMMED
                },
                modifier = Modifier.padding(vertical = 8.dp).size(lock),
            )
            KeyField(
                digits, { digits = digitsOf(it) }, stringResource(R.string.key_field),
                Modifier.widthIn(max = 420.dp).focusRequester(focus),
                red = found != KeyCheck.Incomplete && right == null,
                onDone = { focusManager.clearFocus() },
            )
            Verdict(found)
            if (right == null) Paste { digits = digitsOf(it) }
            AnimatedVisibility(unknown, enter = expandVertically(spring(0.85f, 260f)) + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.widthIn(max = 420.dp).padding(top = 4.dp), Arrangement.spacedBy(12.dp)) {
                    fun open() = close { onOpen(digits, name) }
                    GoldField(
                        name, { name = limitName(it) }, stringResource(R.string.key_name_hint),
                        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Go),
                        actions = KeyboardActions { open() },
                    )
                    GoldButton(stringResource(R.string.key_open_chat), ::open, Modifier.fillMaxWidth(), icon = Icons.Feather)
                }
            }
        }
    }
}

@Composable
private fun titleOf(target: KeyTarget): String = when (target) {
    KeyTarget.Anybody -> stringResource(R.string.key_title_anybody)
    is KeyTarget.Person -> stringResource(R.string.key_title_person, target.name)
    is KeyTarget.Chat -> stringResource(R.string.key_title_person, target.name)
}

@Composable
private fun explanationOf(target: KeyTarget): String = when (target) {
    KeyTarget.Anybody -> stringResource(R.string.key_text_anybody)
    is KeyTarget.Person -> stringResource(R.string.key_text_person)
    is KeyTarget.Chat -> stringResource(R.string.key_text_chat)
}

/** One line below the digits. It always takes the same room, so that nothing jumps while typing. */
@Composable
private fun Verdict(found: KeyCheck) = AnimatedContent(
    found, Modifier.fillMaxWidth(), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "verdict",
) { check ->
    val text = when (check) {
        KeyCheck.Incomplete -> ""
        KeyCheck.Mistyped -> stringResource(R.string.key_mistyped)
        KeyCheck.Own -> stringResource(R.string.key_own)
        is KeyCheck.Foreign ->
            if (check.name != null) stringResource(R.string.key_foreign_known, check.name) else stringResource(R.string.key_foreign)
        is KeyCheck.Right ->
            if (check.name != null) stringResource(R.string.key_right, check.name) else stringResource(R.string.key_right_unknown)
    }
    Box(Modifier.fillMaxWidth().defaultMinSize(minHeight = 46.dp).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (check is KeyCheck.Right) Palette.GoldLight else Palette.Terracotta,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Paste(onText: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    QuietButton(stringResource(R.string.key_paste), { clipboard.getText()?.text?.let(onText) }, icon = Icons.Paste)
}

/** The own key, to be shown, copied or sent to somebody. */
@Composable
fun MyKeySheet(card: OwnCard, onDismiss: () -> Unit) = GoldSheet(onDismiss) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Text(stringResource(R.string.key_mine), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        KeyCard(card.name, card.key, stringResource(R.string.key_label), stringResource(R.string.key_back_mine))
        Text(
            stringResource(R.string.key_mine_text),
            style = MaterialTheme.typography.bodyMedium, color = Palette.Sand, textAlign = TextAlign.Center,
        )
        KeyButtons(card)
    }
}

/** Copying is for apps like a mail program, sharing for everything else. Large letters need a line for each of them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyButtons(card: OwnCard, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val touch = LocalTouch.current
    val message = stringResource(R.string.key_share_text, card.name, card.key)
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        delay(2_600)
        copied = false
    }
    FlowRow(modifier.widthIn(max = 420.dp).fillMaxWidth(), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(10.dp)) {
        QuietButton(
            stringResource(if (copied) R.string.copied else R.string.copy),
            {
                touch.tick()
                clipboard.setText(AnnotatedString(card.key))
                copied = true
            },
            Modifier.weight(1f), if (copied) Icons.Check else Icons.Copy,
        )
        QuietButton(stringResource(R.string.key_share), { context.send(message) }, Modifier.weight(1f), Icons.Share)
    }
}

private fun Context.send(text: String) {
    val message = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(message, null))
}
