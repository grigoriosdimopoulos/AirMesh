package com.airmesh.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airmesh.R
import com.airmesh.agents.Offer
import com.airmesh.language.Dates
import com.airmesh.ui.kit.Icons
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.Panel
import com.airmesh.ui.rememberDates
import com.airmesh.ui.theme.Palette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Calendar

/**
 * What a tool of the agent got ready, handed to the phone: the dialler with the number in it, the messages
 * with the text written, the calendar with the entry filled in. Nothing here runs before the owner of the
 * phone has tapped, and what goes to somebody else still waits for them in the app that opens.
 */
object Offers {
    private const val MAPS = "com.google.android.apps.maps"

    /** The days of [Offer.to] for an alarm, Monday being 1 there, as the clock of the phone counts them. */
    internal fun days(digits: String): ArrayList<Int> = digits.mapNotNull { it.digitToIntOrNull() }.filter { it in 1..7 }.distinct()
        .mapTo(ArrayList()) { if (it == 7) Calendar.SUNDAY else it + 1 }

    /**
     * A number the way every dialler reads it: without what is only there to make it easier on the eye, and
     * with its plus written as a plus, as the links of a web page have it.
     */
    internal fun number(scheme: String, written: String): Uri =
        Uri.parse("$scheme:" + Uri.encode(written.filter { it in '0'..'9' || it in "+*#,;" }.ifEmpty { written.trim() }, "+*,;"))

    private fun settings(page: String): List<String> = when (page) {
        "wifi" -> listOf(Settings.ACTION_WIFI_SETTINGS)
        "bluetooth" -> listOf(Settings.ACTION_BLUETOOTH_SETTINGS)
        "location" -> listOf(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        "nfc" -> listOf(Settings.ACTION_NFC_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS)
        // Not every Android has a page of its own for these two, so the one above it comes next.
        "hotspot" -> listOf("android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS)
        "dnd" -> listOf("android.settings.ZEN_MODE_SETTINGS", Settings.ACTION_SOUND_SETTINGS)
        "airplane" -> listOf(Settings.ACTION_AIRPLANE_MODE_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS)
        "saver" -> listOf(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        "sound" -> listOf(Settings.ACTION_SOUND_SETTINGS)
        "display" -> listOf(Settings.ACTION_DISPLAY_SETTINGS)
        "battery" -> listOf(Intent.ACTION_POWER_USAGE_SUMMARY, Settings.ACTION_BATTERY_SAVER_SETTINGS)
        "storage" -> listOf(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
        "apps" -> listOf(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, Settings.ACTION_APPLICATION_SETTINGS)
        "date" -> listOf(Settings.ACTION_DATE_SETTINGS)
        "language" -> listOf(Settings.ACTION_LOCALE_SETTINGS)
        // From Android 10 on a small sheet with both switches on it.
        "data", "internet" -> listOfNotNull(
            Settings.Panel.ACTION_INTERNET_CONNECTIVITY.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q },
            if (page == "data") Settings.ACTION_DATA_ROAMING_SETTINGS else Settings.ACTION_WIRELESS_SETTINGS,
        )
        else -> emptyList()
    } + Settings.ACTION_SETTINGS

    /**
     * What Android is asked for, in the order in which it is tried: the first that an app of the phone takes
     * is the one. Nothing for a message in AirMesh, which the app opens itself.
     */
    fun intents(context: Context, offer: Offer): List<Intent> = when (offer.kind) {
        Offer.Kind.ALARM -> listOf(
            Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, (offer.from / 60).toInt().coerceIn(0, 23))
                .putExtra(AlarmClock.EXTRA_MINUTES, (offer.from % 60).toInt().coerceIn(0, 59))
                .apply {
                    if (offer.text.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, offer.text)
                    days(offer.to).takeIf { it.isNotEmpty() }?.let { putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, it) }
                },
        )
        Offer.Kind.TIMER -> listOf(
            Intent(AlarmClock.ACTION_SET_TIMER)
                // What the clocks of all phones take: from a second to a day.
                .putExtra(AlarmClock.EXTRA_LENGTH, offer.from.coerceIn(1, 86_400).toInt())
                .apply { if (offer.text.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, offer.text) },
        )
        Offer.Kind.CLOCK -> listOf(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        // The number is in the dialler, and the call begins when the owner presses its button there.
        Offer.Kind.CALL -> listOf(Intent(Intent.ACTION_DIAL, number("tel", offer.to)))
        // The same for a text message: written, and sent by them.
        Offer.Kind.SMS -> listOf(Intent(Intent.ACTION_SENDTO, number("smsto", offer.to)).putExtra("sms_body", offer.text))
        Offer.Kind.EVENT -> listOf(
            Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, offer.text)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, offer.from)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, offer.until)
                .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, offer.whole),
        )
        Offer.Kind.MESSAGE -> emptyList()
        Offer.Kind.APP -> listOfNotNull(context.packageManager.getLaunchIntentForPackage(offer.to))
        Offer.Kind.ROUTE -> {
            val way = Uri.parse("https://www.google.com/maps/dir/").buildUpon()
                .appendQueryParameter("api", "1")
                .appendQueryParameter("destination", offer.to)
                .apply {
                    if (offer.name.isNotBlank()) appendQueryParameter("origin", offer.name)
                    when (offer.text.firstOrNull()) {
                        'w' -> "walking"
                        'b' -> "bicycling"
                        'r' -> "transit"
                        'd' -> "driving"
                        else -> null
                    }?.let { appendQueryParameter("travelmode", it) }
                }
                .build()
            listOf(
                // The maps that most phones have show the whole way before anybody sets out.
                Intent(Intent.ACTION_VIEW, way).setPackage(MAPS),
                // Any other maps show the place, and the way from there.
                Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(offer.to))),
                Intent(Intent.ACTION_VIEW, way),
            )
        }
        Offer.Kind.PANEL -> settings(offer.to).map(::Intent)
    }

    /** Hands [offer] to the phone. False when no app of the phone takes it. */
    fun start(context: Context, offer: Offer): Boolean {
        for (intent in intents(context, offer)) {
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return true
            } catch (e: ActivityNotFoundException) {
                // The next way, if there is one.
            } catch (e: SecurityException) {
                // An app that keeps this to itself.
            }
        }
        return false
    }
}

private fun offerIcon(kind: Offer.Kind): ImageVector = when (kind) {
    Offer.Kind.ALARM, Offer.Kind.CLOCK -> Icons.AlarmClock
    Offer.Kind.TIMER -> Icons.Timer
    Offer.Kind.CALL -> Icons.PhoneCall
    Offer.Kind.SMS -> Icons.SmsPlus
    Offer.Kind.EVENT -> Icons.CalendarPlus
    Offer.Kind.MESSAGE -> Icons.Send
    Offer.Kind.APP -> Icons.Launch
    Offer.Kind.ROUTE -> Icons.Navigation
    Offer.Kind.PANEL -> Icons.Settings
}

@Composable
private fun clockTime(minuteOfDay: Long): String {
    val dates = rememberDates()
    // Any day will do: only the hour and the minute are written.
    val day = LocalDate.of(2024, 1, 1).atTime((minuteOfDay / 60).toInt().coerceIn(0, 23), (minuteOfDay % 60).toInt().coerceIn(0, 59))
    return dates.time(day.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
}

@Composable
private fun length(seconds: Long): String {
    val hours = (seconds / 3_600).toInt()
    val minutes = (seconds % 3_600 / 60).toInt()
    val rest = (seconds % 60).toInt()
    return listOfNotNull(
        if (hours > 0) pluralStringResource(R.plurals.offer_hours, hours, hours) else null,
        if (minutes > 0) pluralStringResource(R.plurals.offer_minutes, minutes, minutes) else null,
        if (rest > 0 || seconds <= 0) pluralStringResource(R.plurals.offer_seconds, rest, rest) else null,
    ).joinToString(" ")
}

/** On which days an alarm rings, in a few words. Nothing for one that rings once. */
@Composable
private fun daysText(digits: String): String? {
    val days = digits.mapNotNull { it.digitToIntOrNull() }.filter { it in 1..7 }.distinct().sorted()
    val dates = rememberDates()
    return when {
        days.isEmpty() -> null
        days.size == 7 -> stringResource(R.string.offer_every_day)
        // A Monday, and the days after it.
        else -> days.joinToString(", ") { dates.weekday(LocalDate.of(2024, 1, 1).plusDays(it - 1L)) }
    }
}

@Composable
private fun eventTime(offer: Offer): String {
    val dates = rememberDates()
    if (offer.whole) {
        // Whole days are kept as the midnights of no place in particular, and the last of them ends before [Offer.until].
        val first = Instant.ofEpochMilli(offer.from).atZone(ZoneOffset.UTC).toLocalDate()
        val last = Instant.ofEpochMilli(offer.until - 1).atZone(ZoneOffset.UTC).toLocalDate()
        return if (last.isAfter(first)) "${dates.weekday(first)} ${dates.short(first)} – ${dates.weekday(last)} ${dates.short(last)}"
        else "${dates.weekday(first)} ${dates.long(first)}"
    }
    val day = Dates.dayOf(offer.from)
    val begins = "${dates.weekday(day)} ${dates.long(day)}, ${dates.time(offer.from)}"
    return when {
        offer.until <= offer.from -> begins
        Dates.dayOf(offer.until) == day -> "$begins – ${dates.time(offer.until)}"
        else -> "$begins – ${dates.short(Dates.dayOf(offer.until))}, ${dates.time(offer.until)}"
    }
}

@Composable
private fun panelName(page: String): String = when (page) {
    "wifi" -> "Wi-Fi"
    "bluetooth" -> "Bluetooth"
    "nfc" -> "NFC"
    "hotspot" -> "Hotspot"
    "location" -> stringResource(R.string.panel_location)
    "airplane" -> stringResource(R.string.panel_airplane)
    "saver" -> stringResource(R.string.panel_saver)
    "dnd" -> stringResource(R.string.panel_dnd)
    "data" -> stringResource(R.string.panel_data)
    "internet" -> stringResource(R.string.panel_internet)
    "sound" -> stringResource(R.string.panel_sound)
    "display" -> stringResource(R.string.panel_display)
    "battery" -> stringResource(R.string.tool_battery)
    "storage" -> stringResource(R.string.panel_storage)
    "apps" -> stringResource(R.string.tool_apps)
    "date" -> stringResource(R.string.panel_date)
    "language" -> stringResource(R.string.settings_language)
    else -> stringResource(R.string.panel_phone)
}

/** What the button of an offer says, and under it what exactly is ready. */
@Composable
private fun offerText(offer: Offer): Pair<String, String?> = when (offer.kind) {
    Offer.Kind.ALARM -> stringResource(R.string.offer_alarm, clockTime(offer.from)) to listOfNotNull(daysText(offer.to), offer.text.takeIf { it.isNotBlank() }).joinToString(" · ").ifEmpty { null }
    Offer.Kind.TIMER -> stringResource(R.string.offer_timer, length(offer.from)) to offer.text.takeIf { it.isNotBlank() }
    Offer.Kind.CLOCK -> stringResource(R.string.offer_clock) to null
    Offer.Kind.CALL -> stringResource(R.string.offer_call, offer.name.ifBlank { offer.to }) to offer.to.takeIf { offer.name.isNotBlank() }
    Offer.Kind.SMS -> stringResource(R.string.offer_sms, offer.name.ifBlank { offer.to }) to offer.text.takeIf { it.isNotBlank() }
    Offer.Kind.EVENT -> stringResource(R.string.offer_event, offer.text) to eventTime(offer)
    Offer.Kind.MESSAGE -> stringResource(R.string.offer_message, offer.name) to offer.text.takeIf { it.isNotBlank() }
    Offer.Kind.APP -> stringResource(R.string.offer_app, offer.name.ifBlank { offer.to }) to null
    Offer.Kind.ROUTE -> stringResource(R.string.offer_route, offer.to) to listOfNotNull(
        when (offer.text.firstOrNull()) {
            'w' -> stringResource(R.string.offer_on_foot)
            'b' -> stringResource(R.string.offer_by_bicycle)
            'r' -> stringResource(R.string.offer_by_transit)
            'd' -> stringResource(R.string.offer_by_car)
            else -> null
        },
        offer.name.takeIf { it.isNotBlank() }?.let { stringResource(R.string.offer_from, it) },
    ).joinToString(" · ").ifEmpty { null }
    Offer.Kind.PANEL -> stringResource(R.string.offer_panel, panelName(offer.to)) to null
}

/**
 * What the agent got ready and did not do: each of them a button, because it is the owner of the phone
 * who calls, writes to somebody, or sets an alarm. [stuck] are those that the phone would not take.
 */
@Composable
fun OffersPanel(offers: List<Offer>, stuck: Set<Offer>, onOffer: (Offer) -> Unit, modifier: Modifier = Modifier) = Panel(modifier.testTag("offers"), lit = 0.5f) {
    Text(stringResource(R.string.task_offers), style = MaterialTheme.typography.titleLarge, color = Palette.GoldLight)
    Text(
        stringResource(R.string.task_offers_text),
        Modifier.padding(top = 4.dp, bottom = 14.dp),
        style = MaterialTheme.typography.bodySmall, color = Palette.Sand,
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        offers.forEachIndexed { index, offer ->
            OfferButton(offer, { onOffer(offer) }, Modifier.testTag("offer-$index"))
            if (offer in stuck) Text(
                stringResource(if (offer.kind == Offer.Kind.MESSAGE) R.string.offer_no_chat else R.string.offer_no_app),
                Modifier.padding(start = 6.dp).testTag("offer-stuck-$index"),
                style = MaterialTheme.typography.bodySmall, color = Palette.Terracotta,
            )
        }
    }
}

@Composable
private fun OfferButton(offer: Offer, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val touch = LocalTouch.current
    val (title, detail) = offerText(offer)
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Palette.Night.copy(alpha = 0.55f))
            .border(1.dp, Palette.GoldDeep.copy(alpha = 0.7f), shape)
            .clickable(role = Role.Button) {
                touch.tick()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            offerIcon(offer.kind), null,
            Modifier.size(38.dp).clip(CircleShape).background(Palette.Gold.copy(alpha = 0.12f)).padding(9.dp),
            tint = Palette.GoldLight,
        )
        Column(Modifier.weight(1f)) {
            // A name and a number are what the owner checks before they tap, so there is room for them on the narrowest phone.
            Text(title, style = MaterialTheme.typography.titleSmall, color = Palette.GoldLight, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.Sand, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Forward, null, Modifier.size(18.dp), tint = Palette.GoldDeep)
    }
}
