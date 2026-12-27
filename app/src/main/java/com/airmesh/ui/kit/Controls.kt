package com.airmesh.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airmesh.ui.theme.Palette

/** The one important action of a screen, in solid gold with a light that passes every few seconds. */
@Composable
fun GoldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(0.5f, 500f), label = "press")
    val ready by animateFloatAsState(if (enabled) 1f else 0f, spring(1f, 200f), label = "enabled")
    val seconds = rememberSeconds(enabled)
    val tilt = LocalTilt.current
    val touch = LocalTouch.current
    val content = lerp(Palette.Dust, Palette.Ink, ready)
    Row(
        modifier
            .scale(scale)
            .defaultMinSize(minHeight = 54.dp)
            .clip(CircleShape)
            .drawBehind {
                drawRect(Palette.Smoke)
                drawRect(goldBrush(size, tilt.value), alpha = ready)
                val at = seconds.floatValue % 4.5f / 0.9f
                if (at < 1f && ready > 0f) drawRect(sweepBrush(size, at), alpha = ready)
            }
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button) {
                touch.thump()
                onClick()
            }
            .padding(horizontal = 28.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = content)
        Text(text, style = MaterialTheme.typography.titleMedium, color = content, textAlign = TextAlign.Center)
    }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier
            .clip(CircleShape)
            // Keeps the stars behind it from getting between the letters.
            .background(Palette.Night.copy(alpha = 0.55f))
            .border(1.dp, Palette.GoldDeep.copy(alpha = 0.7f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 44.dp)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = Palette.GoldLight)
        Text(text, style = MaterialTheme.typography.labelLarge, color = Palette.GoldLight, textAlign = TextAlign.Center)
    }
}

@Composable
fun RoundButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Palette.Ivory,
) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(23.dp), tint = tint) }
}

/** A switch whose knob is a coin that rolls from one side to the other. */
@Composable
fun CoinSwitch(checked: Boolean) {
    val at by animateFloatAsState(if (checked) 1f else 0f, spring(0.68f, 260f), label = "switch")
    Canvas(Modifier.size(54.dp, 32.dp)) {
        val corner = CornerRadius(size.height / 2)
        drawRoundRect(lerp(Palette.Smoke, Palette.GoldShade, at.coerceIn(0f, 1f)), cornerRadius = corner)
        drawRoundRect(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)),
            cornerRadius = corner,
        )
        val radius = size.height / 2 - 3.dp.toPx()
        val travel = size.width - size.height
        val middle = Offset(size.height / 2 + travel * at, size.height / 2)
        // Rolls exactly as far as its edge moves.
        rotate(at * travel / radius * 57.3f, middle) {
            drawCoin(middle, radius, if (at > 0.5f) Metal.GOLD else Metal.ELECTRUM)
            drawWing(middle - Offset(radius * 0.42f, -radius * 0.12f), radius * 1.05f, 1f)
        }
    }
}

/** A line of the settings with something to switch. */
@Composable
fun SwitchRow(
    title: String, detail: String, icon: ImageVector, checked: Boolean, onChange: (Boolean) -> Unit,
) {
    val touch = LocalTouch.current
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch) {
                touch.tick()
                onChange(it)
            }
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = Palette.Gold)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Palette.Ivory)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.Sand)
        }
        CoinSwitch(checked)
    }
}

/** A pane of glass that holds what belongs together. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(18.dp),
    lit: Float = 0f,
    content: @Composable ColumnScope.() -> Unit,
) = Column(modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp), lit).padding(padding), content = content)

@Composable
fun GoldField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    minHeight: Dp = 54.dp,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    transformation: VisualTransformation = VisualTransformation.None,
    red: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(27.dp)
    // Text that comes from elsewhere starts with the cursor behind it, ready to be continued.
    var typed by remember { mutableStateOf(TextFieldValue()) }
    val shown = if (typed.text == value) typed else TextFieldValue(value, TextRange(value.length))
    // Several changes may happen before [value] follows.
    var reported by remember(value) { mutableStateOf(value) }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val glow by animateFloatAsState(if (focused) 1f else 0f, spring(1f, 300f), label = "focus")
    val blush by animateFloatAsState(if (red) 1f else 0f, spring(1f, 300f), label = "red")
    BasicTextField(
        shown,
        {
            typed = it
            if (it.text != reported) {
                reported = it.text
                onChange(it.text)
            }
        },
        modifier,
        textStyle = style.copy(color = Palette.Ivory),
        singleLine = singleLine,
        maxLines = maxLines,
        keyboardOptions = keyboard,
        keyboardActions = actions,
        visualTransformation = transformation,
        interactionSource = interaction,
        cursorBrush = SolidColor(Palette.GoldLight),
    ) { field ->
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = minHeight)
                .background(FieldGround, shape)
                .drawBehind {
                    // Lights up along the lower edge, like metal above a flame.
                    val edge = lerp(lerp(Palette.GoldDeep, Palette.GoldLight, glow), Palette.Terracotta, blush)
                    val strength = 0.35f + 0.65f * maxOf(glow, blush)
                    drawRoundRect(
                        Brush.verticalGradient(listOf(edge.copy(alpha = 0.55f * strength), edge.copy(alpha = strength))),
                        cornerRadius = CornerRadius(27.dp.toPx()), style = Stroke((1f + 0.4f * glow).dp.toPx()),
                    )
                }
                .padding(start = 20.dp, end = if (trailing != null) 5.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(hint, style = style, color = Palette.Dust, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                field()
            }
            trailing?.invoke()
        }
    }
}

private val FieldGround = Brush.verticalGradient(listOf(Color(0xF00C0A07), Color(0xF01D1810)))

/** For something that nobody else should see. The eye uncovers it. */
@Composable
fun SecretField(
    value: String, onChange: (String) -> Unit, hint: String, showLabel: String, hideLabel: String,
    modifier: Modifier = Modifier, red: Boolean = false,
    action: ImeAction = ImeAction.Next, actions: KeyboardActions = KeyboardActions.Default,
) {
    var open by remember { mutableStateOf(false) }
    val touch = LocalTouch.current
    GoldField(
        value, onChange, hint, modifier,
        keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = action),
        actions = actions,
        transformation = if (open) VisualTransformation.None else PasswordVisualTransformation('✦'),
        red = red,
    ) {
        RoundButton(
            if (open) Icons.EyeOff else Icons.Eye, if (open) hideLabel else showLabel,
            {
                touch.tick()
                open = !open
            },
            tint = if (open) Palette.GoldLight else Palette.Dust,
        )
    }
}

/** One of a few things to choose from. The chosen one is made of gold. */
@Composable
fun Chip(text: String, chosen: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.labelLarge) {
    val touch = LocalTouch.current
    val tilt = LocalTilt.current
    val interaction = remember { MutableInteractionSource() }
    val gold by animateFloatAsState(if (chosen) 1f else 0f, spring(0.8f, 240f), label = "chosen")
    Box(
        modifier
            .yields(interaction, 0.06f)
            .clip(CircleShape)
            .drawBehind {
                drawRect(Color(0xB3171309))
                if (gold > 0f) drawRect(goldBrush(size, tilt.value), alpha = gold.coerceIn(0f, 1f))
            }
            .goldFrame(CircleShape, 1.1f)
            .selectable(chosen, interaction, indication = null, role = Role.RadioButton) {
                touch.tick()
                onClick()
            }
            .defaultMinSize(minHeight = 42.dp)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = style, color = lerp(Palette.Sand, Palette.Ink, gold.coerceIn(0f, 1f)), maxLines = 1) }
}
