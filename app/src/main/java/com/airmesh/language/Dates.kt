package com.airmesh.language

import android.content.res.Configuration
import android.text.format.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** Writes dates and times so that they match the texts around them. */
class Dates(configuration: Configuration, fullDay: Boolean) {
    private val ancient = configuration.language == Language.ANCIENT

    // No Android knows ancient dates. Figures are written the same way in both kinds of Greek.
    private val locale: Locale = if (ancient) Locale.forLanguageTag("el") else configuration.textLocale
    private val time =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (fullDay) "Hm" else "hm"), locale)
    private val short = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)
    private val long = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)

    fun time(at: Long): String = time.format(zoned(at))

    fun short(day: LocalDate): String = short.format(day)

    fun long(day: LocalDate): String =
        if (ancient) "${day.dayOfMonth} ${Months[day.monthValue - 1]} ${day.year}" else long.format(day)

    /** Three letters or so. */
    fun weekday(day: LocalDate): String =
        if (ancient) Weekdays[day.dayOfWeek.ordinal] else day.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale)

    companion object {
        fun dayOf(at: Long): LocalDate = zoned(at).toLocalDate()

        private fun zoned(at: Long): ZonedDateTime = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())

        /** As the Greeks wrote them once they had the Roman calendar. */
        private val Months = listOf(
            "Ἰανουαρίου", "Φεβρουαρίου", "Μαρτίου", "Ἀπριλίου", "Μαΐου", "Ἰουνίου",
            "Ἰουλίου", "Αὐγούστου", "Σεπτεμβρίου", "Ὀκτωβρίου", "Νοεμβρίου", "Δεκεμβρίου",
        )

        /** Numbered from the Lord's day on, as in the New Testament. */
        private val Weekdays = listOf("Δευτ", "Τρίτ", "Τετ", "Πέμπτ", "Παρ", "Σάβ", "Κυρ")
    }
}
