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
    "calendar" -> stringResource(R.string.tool_calendar)
    "sms" -> stringResource(R.string.tool_sms)
    "calls" -> stringResource(R.string.tool_calls)
    "contacts" -> stringResource(R.string.tool_contacts)
    "notifications" -> stringResource(R.string.tool_notifications)
    "location" -> stringResource(R.string.tool_location)
    "battery" -> stringResource(R.string.tool_battery)
    "steps" -> stringResource(R.string.tool_steps)
    "compass" -> stringResource(R.string.tool_compass)
    "sensors" -> stringResource(R.string.tool_sensors)
    "device" -> stringResource(R.string.tool_device)
    "network" -> stringResource(R.string.tool_network)
    "alarm" -> stringResource(R.string.tool_alarm)
    "apps" -> stringResource(R.string.tool_apps)
    "nearby" -> stringResource(R.string.tool_nearby)
    "chats" -> stringResource(R.string.tool_chats)
    "mesh" -> stringResource(R.string.tool_mesh)
    "dates" -> stringResource(R.string.tool_dates)
    "time" -> stringResource(R.string.tool_time)
    "units" -> stringResource(R.string.tool_units)
    "holidays" -> stringResource(R.string.tool_holidays)
    "sun" -> stringResource(R.string.tool_sun)
    "loan" -> stringResource(R.string.tool_loan)
    "random" -> stringResource(R.string.tool_random)
    "words" -> stringResource(R.string.tool_words)
    "notes" -> stringResource(R.string.tool_notes)
    "lists" -> stringResource(R.string.tool_lists)
    "remind" -> stringResource(R.string.tool_remind)
    "torch" -> stringResource(R.string.tool_torch)
    "sound" -> stringResource(R.string.tool_sound)
    "timer" -> stringResource(R.string.tool_timer)
    "dial" -> stringResource(R.string.tool_dial)
    "text" -> stringResource(R.string.tool_text)
    "message" -> stringResource(R.string.tool_message)
    "event" -> stringResource(R.string.tool_event)
    "open" -> stringResource(R.string.tool_open)
    "navigate" -> stringResource(R.string.tool_navigate)
    "currency" -> stringResource(R.string.tool_currency)
    "crypto" -> stringResource(R.string.tool_crypto)
    "air" -> stringResource(R.string.tool_air)
    "sea" -> stringResource(R.string.tool_sea)
    "quakes" -> stringResource(R.string.tool_quakes)
    "place" -> stringResource(R.string.tool_place)
    "route" -> stringResource(R.string.tool_route)
    "around" -> stringResource(R.string.tool_around)
    "outside" -> stringResource(R.string.tool_outside)
    "dictionary" -> stringResource(R.string.tool_dictionary)
    "onthisday" -> stringResource(R.string.tool_onthisday)
    else -> name
}

fun toolIcon(name: String): ImageVector = when (name) {
    "calculator" -> Icons.Calculator
    "weather" -> Icons.Weather
    "news" -> Icons.News
    "search" -> Icons.Search
    "wikipedia" -> Icons.Book
    "page" -> Icons.Page
    "calendar" -> Icons.Calendar
    "sms" -> Icons.Sms
    "calls" -> Icons.Phone
    "contacts" -> Icons.Contact
    "notifications" -> Icons.Bell
    "location" -> Icons.Location
    "battery" -> Icons.Battery
    "steps" -> Icons.Steps
    "compass" -> Icons.Compass
    "sensors" -> Icons.Gauge
    "device" -> Icons.Smartphone
    "network" -> Icons.Wifi
    "alarm" -> Icons.AlarmClock
    "apps" -> Icons.Grid
    "nearby" -> Icons.Radar
    "chats" -> Icons.Chat
    "mesh" -> Icons.Route
    "dates" -> Icons.CalendarDays
    "time" -> Icons.Clock
    "units" -> Icons.Ruler
    "holidays" -> Icons.Gift
    "sun" -> Icons.Sun
    "loan" -> Icons.Percent
    "random" -> Icons.Dice
    "words" -> Icons.Letters
    "notes" -> Icons.Note
    "lists" -> Icons.ListChecks
    "remind" -> Icons.BellRing
    "torch" -> Icons.Flashlight
    "sound" -> Icons.Volume
    "timer" -> Icons.Timer
    "dial" -> Icons.PhoneCall
    "text" -> Icons.SmsPlus
    "message" -> Icons.Send
    "event" -> Icons.CalendarPlus
    "open" -> Icons.Launch
    "navigate" -> Icons.Navigation
    "currency" -> Icons.Coins
    "crypto" -> Icons.Bitcoin
    "air" -> Icons.Wind
    "sea" -> Icons.Waves
    "quakes" -> Icons.Activity
    "place" -> Icons.Map
    "route" -> Icons.Milestone
    "around" -> Icons.Locate
    "outside" -> Icons.Umbrella
    "dictionary" -> Icons.BookA
    "onthisday" -> Icons.History
    else -> Icons.Wrench
}

@Composable
private fun outcomeText(outcome: Deed.Outcome): Pair<String, Color> = when (outcome) {
    Deed.Outcome.DONE -> stringResource(R.string.deed_done) to Palette.GoldLight
    Deed.Outcome.NOTHING -> stringResource(R.string.deed_nothing) to Palette.Sand
    Deed.Outcome.OFFLINE -> stringResource(R.string.deed_offline) to Palette.Terracotta
    Deed.Outcome.REFUSED -> stringResource(R.string.deed_refused) to Palette.Dust
    Deed.Outcome.FAILED -> stringResource(R.string.deed_failed) to Palette.Terracotta
    Deed.Outcome.CLOSED -> stringResource(R.string.deed_closed) to Palette.Dust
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
