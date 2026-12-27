package com.airmesh.ui.theme

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.airmesh.language.Language
import com.airmesh.language.language

private val Colors = darkColorScheme(
    primary = Palette.Gold,
    onPrimary = Palette.Ink,
    secondary = Palette.GoldLight,
    onSecondary = Palette.Ink,
    background = Palette.Night,
    onBackground = Palette.Ivory,
    surface = Palette.Obsidian,
    onSurface = Palette.Ivory,
    surfaceVariant = Palette.Onyx,
    onSurfaceVariant = Palette.Sand,
    surfaceContainerLow = Palette.Obsidian,
    surfaceContainer = Palette.Onyx,
    surfaceContainerHigh = Palette.Smoke,
    outline = Palette.Hairline,
    outlineVariant = Palette.Hairline,
    error = Palette.Terracotta,
    onError = Palette.Night,
)

private fun title(size: Int, line: Int, weight: FontWeight = FontWeight.SemiBold) =
    TextStyle(fontFamily = Display, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private fun typographyFor(language: Language): Typography {
    val ancient = language == Language.ANCIENT
    // Its letters are smaller than those of other typefaces at the same size.
    val scale = if (ancient) 1.12f else 1f
    fun text(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
        fontFamily = if (ancient) AncientBody else Body,
        fontWeight = weight,
        fontSize = (size * scale).sp,
        lineHeight = (line * scale).sp,
    )
    return Typography(
        displayLarge = title(52, 58),
        displayMedium = title(42, 48),
        displaySmall = title(34, 40),
        headlineLarge = title(30, 36),
        headlineMedium = title(26, 32),
        headlineSmall = title(22, 28),
        titleLarge = title(20, 26),
        titleMedium = text(16, 22, FontWeight.SemiBold),
        titleSmall = text(14, 20, FontWeight.SemiBold),
        bodyLarge = text(16, 23),
        bodyMedium = text(15, 21),
        bodySmall = text(13, 18),
        labelLarge = text(14, 20, FontWeight.Medium),
        labelMedium = text(12, 16, FontWeight.Medium),
        labelSmall = text(11, 14, FontWeight.Medium),
    )
}

private val Types = Language.entries.associateWith(::typographyFor)

@Composable
fun AirMeshTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Types.getValue(LocalConfiguration.current.language)) {
        CompositionLocalProvider(
            LocalContentColor provides Palette.Ivory,
            LocalTextSelectionColors provides TextSelectionColors(Palette.Gold, Palette.Gold.copy(alpha = 0.35f)),
            content = content,
        )
    }
}
