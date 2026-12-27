package com.airmesh.language

import android.app.Application
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "el-rGR")
class SpeechTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `the app speaks like the phone until somebody chooses`() {
        val speech = Speech(app)
        assertNull(speech.chosen.value)
        assertEquals("Συνομιλίες", speech.context.getString(R.string.tab_chats))

        speech.choose(Language.ANCIENT)
        assertEquals("Διάλογοι", speech.context.getString(R.string.tab_chats))
        assertEquals("It remembers", Language.ANCIENT, Speech(app).chosen.value)
        assertEquals("Πλησίον: 1", speech.context.resources.getQuantityString(R.plurals.chats_nearby, 1, 1))

        speech.choose(Language.ENGLISH)
        assertEquals("Chats", speech.context.getString(R.string.tab_chats))
        assertEquals("1 phone in reach", speech.context.resources.getQuantityString(R.plurals.chats_nearby, 1, 1))
    }

    @Test
    @Config(qualifiers = "fr-rFR")
    fun `every other phone gets English`() {
        assertEquals("Chats", Speech(app).context.getString(R.string.tab_chats))
        assertEquals(Language.ENGLISH, app.resources.configuration.language)
    }

    @Test
    fun `dates match the texts around them`() {
        fun dates(tag: String) = Dates(Configuration().apply { setLocale(Locale.forLanguageTag(tag)) }, fullDay = true)
        val day = LocalDate.of(2026, 5, 20)
        assertEquals("20 Μαΐου 2026", dates("el-GR").long(day))
        assertEquals("20 Μαΐου 2026", dates("grc").long(day))
        assertEquals("20 May 2026", dates("en-GB").long(day))
        assertEquals("French is not one of the languages", "May 20, 2026", dates("fr-FR").long(day))
        assertEquals("Τετ", dates("grc").weekday(day))
        val evening = LocalDateTime.of(2026, 5, 20, 21, 40).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals("21:40", dates("grc").time(evening))
    }
}
