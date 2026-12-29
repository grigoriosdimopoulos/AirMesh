package com.airmesh.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.agents.Call
import com.airmesh.agents.Deed
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.theme.Palette

/**
 * What people call a tool. The agents call them by one English word among themselves, and whatever the
 * agent of a newer app has that this one has never heard of keeps that word.
 */
@Composable
fun toolName(name: String): String = when (name) {
    "calculator" -> stringResource(R.string.tool_calculator)
    "weather" -> stringResource(R.string.tool_weather)
    "news" -> stringResource(R.string.tool_news)
    "search" -> stringResource(R.string.tool_search)
    "wikipedia" -> stringResource(R.string.tool_wikipedia)
    "page" -> stringResource(R.string.tool_page)
    else -> name
}

fun toolIcon(name: String): ImageVector = when (name) {
    "calculator" -> Icons.Calculator
    "weather" -> Icons.Weather
    "news" -> Icons.News
    "search" -> Icons.Search
    "wikipedia" -> Icons.Book
    "page" -> Icons.Page
    else -> Icons.Wrench
}

@Composable
private fun outcomeText(outcome: Deed.Outcome): Pair<String, Color> = when (outcome) {
    Deed.Outcome.DONE -> stringResource(R.string.deed_done) to Palette.GoldLight
    Deed.Outcome.NOTHING -> stringResource(R.string.deed_nothing) to Palette.Sand
    Deed.Outcome.OFFLINE -> stringResource(R.string.deed_offline) to Palette.Terracotta
    Deed.Outcome.REFUSED -> stringResource(R.string.deed_refused) to Palette.Dust
    Deed.Outcome.FAILED -> stringResource(R.string.deed_failed) to Palette.Terracotta
}

/** A tool and what it was given, in one line with a sign in front. */
@Composable
private fun ToolRow(tool: String, input: String, modifier: Modifier = Modifier, under: @Composable () -> Unit = {}) = Row(
    modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Icon(
        toolIcon(tool), null,
        Modifier.size(34.dp).clip(CircleShape).background(Palette.Smoke).padding(8.dp),
        tint = Palette.GoldLight,
    )
    Column(Modifier.weight(1f)) {
        Text(toolName(tool), style = MaterialTheme.typography.titleSmall, color = Palette.Ivory, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (input.isNotBlank()) {
            Text(input, style = MaterialTheme.typography.bodySmall, color = Palette.Sand, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        under()
    }
}

/** What the agent is doing with a tool at this moment. */
@Composable
fun UsingRow(using: Call, modifier: Modifier = Modifier) = ToolRow(using.tool, using.input, modifier.testTag("using"))

/** What the agent did with its tools, one after the other, and what came of each. */
@Composable
fun DeedRows(deeds: List<Deed>, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    deeds.forEach { deed ->
        ToolRow(deed.tool, deed.input, Modifier.testTag("deed")) {
            val (outcome, color) = outcomeText(deed.outcome)
            Text(
                // Whose phone did it, where it was not the one of the agent itself.
                if (deed.by.isBlank()) outcome else outcome + " · " + stringResource(R.string.deed_by, deed.by),
                style = MaterialTheme.typography.labelMedium, color = color,
            )
        }
    }
}
