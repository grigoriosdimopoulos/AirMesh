package com.airmesh.ui.screens

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.airmesh.R
import com.airmesh.bluetooth.Obstacle
import com.airmesh.ui.LocalNow
import com.airmesh.ui.model.Presence
import com.airmesh.ui.rememberClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

fun dayOf(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()

@Composable
private fun daysAgo(at: Long): Long = dayOf(LocalNow.current).toEpochDay() - dayOf(at).toEpochDay()

/** As short as possible: the time today, the weekday within a week, otherwise the date. */
@Composable
fun shortTime(at: Long): String {
    val clock = rememberClock()
    val day = dayOf(at)
    val age = daysAgo(at)
    return when {
        LocalNow.current - at in -60_000 until 60_000 -> stringResource(R.string.now)
        age <= 0 -> clock(at)
        age == 1L -> stringResource(R.string.yesterday)
        age < 7 -> day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT))
    }
}

/** Day and time, for details. */
@Composable
fun fullTime(at: Long): String {
    val clock = rememberClock()
    return if (daysAgo(at) <= 0) clock(at) else "${dayTitle(at)}, ${clock(at)}"
}

@Composable
fun dayTitle(at: Long): String = when (daysAgo(at)) {
    0L -> stringResource(R.string.today)
    1L -> stringResource(R.string.yesterday)
    else -> dayOf(at).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
}

@Composable
fun presenceText(presence: Presence): String = when (presence) {
    Presence.Linked -> stringResource(R.string.presence_linked)
    is Presence.Via ->
        if (presence.names.isEmpty()) stringResource(R.string.presence_linked)
        else stringResource(R.string.presence_via, namesText(presence.names))
    is Presence.Away -> stringResource(R.string.presence_away, shortTime(presence.lastHeard))
    Presence.Unknown -> stringResource(R.string.presence_unknown)
}

@Composable
private fun namesText(names: List<String>): String =
    if (names.size <= 2) names.joinToString(", ")
    else stringResource(R.string.and_others, names.first(), names.size - 1)

/** What a [com.airmesh.ui.hermes.DeliveryMark] says to those who cannot see it. */
@Composable
fun stepText(step: Int): String = stringResource(
    when (step) {
        0 -> R.string.state_waiting
        1 -> R.string.state_travelling
        2 -> R.string.state_delivered
        else -> R.string.state_read
    },
)

class ObstacleTexts(@StringRes val title: Int, @StringRes val text: Int, @StringRes val button: Int?)

fun textsOf(obstacle: Obstacle): ObstacleTexts = when (obstacle) {
    Obstacle.BLUETOOTH_OFF ->
        ObstacleTexts(R.string.obstacle_bluetooth, R.string.obstacle_bluetooth_text, R.string.obstacle_bluetooth_button)
    Obstacle.LOCATION_OFF ->
        ObstacleTexts(R.string.obstacle_location, R.string.obstacle_location_text, R.string.obstacle_location_button)
    Obstacle.PERMISSION ->
        ObstacleTexts(R.string.obstacle_permission, R.string.obstacle_permission_text, R.string.obstacle_permission_button)
    Obstacle.UNSUPPORTED ->
        ObstacleTexts(R.string.obstacle_unsupported, R.string.obstacle_unsupported_text, null)
}
