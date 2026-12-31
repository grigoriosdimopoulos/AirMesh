package com.airmesh.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.agents.Offer
import com.airmesh.language.Language
import com.airmesh.ui.screens.Offers
import com.airmesh.ui.screens.OffersPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Calendar

/**
 * What a tool got ready for the owner of the phone, as the buttons that they see and as what Android is
 * asked for when they tap one.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "el-w411dp-h891dp-xxhdpi")
class OffersTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val activity get() = compose.activity
    private val app get() = activity.application as Application

    private fun at(day: String, time: String): Long = LocalDate.parse(day).atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun midnight(day: String): Long = LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun only(offer: Offer): Intent = Offers.intents(activity, offer).single()

    @Before
    fun aPhoneThatCountsTwentyFourHours() {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
    }

    @Test
    fun `an alarm is handed to the clock of the phone with its hour, its days and its name`() {
        val weekdays = only(Offer(Offer.Kind.ALARM, to = "12345", text = "γυμναστήριο", from = 7 * 60 + 30))
        assertEquals(AlarmClock.ACTION_SET_ALARM, weekdays.action)
        assertEquals(7, weekdays.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(30, weekdays.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertEquals("γυμναστήριο", weekdays.getStringExtra(AlarmClock.EXTRA_MESSAGE))
        assertEquals(
            listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY),
            weekdays.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS),
        )
        // The clock shows what it was given, for its owner to look at.
        assertFalse(weekdays.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false))

        val once = only(Offer(Offer.Kind.ALARM, from = 23 * 60 + 5))
        assertEquals(23, once.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(5, once.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertFalse("One that rings once has no days", once.hasExtra(AlarmClock.EXTRA_DAYS))
        assertFalse(once.hasExtra(AlarmClock.EXTRA_MESSAGE))

        // The week of the clock begins on a Sunday, the one of the tools on a Monday.
        assertEquals(listOf(Calendar.SATURDAY, Calendar.SUNDAY), Offers.days("67"))
        assertEquals(listOf(Calendar.MONDAY, Calendar.SUNDAY), Offers.days("1771x9"))
        assertTrue(Offers.days("").isEmpty())

        val timer = only(Offer(Offer.Kind.TIMER, text = "μακαρόνια", from = 570))
        assertEquals(AlarmClock.ACTION_SET_TIMER, timer.action)
        assertEquals(570, timer.getIntExtra(AlarmClock.EXTRA_LENGTH, -1))
        assertEquals("μακαρόνια", timer.getStringExtra(AlarmClock.EXTRA_MESSAGE))
        assertFalse(timer.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false))
        assertEquals("No clock counts for longer than a day", 86_400, only(Offer(Offer.Kind.TIMER, from = 200_000)).getIntExtra(AlarmClock.EXTRA_LENGTH, -1))
        assertEquals(AlarmClock.ACTION_SHOW_ALARMS, only(Offer(Offer.Kind.CLOCK)).action)
    }

    @Test
    fun `a call and a text message are written, and neither is sent`() {
        val call = only(Offer(Offer.Kind.CALL, to = "+30 210 555 0199", name = "Μαμά"))
        // The dialler with the number in it: the call begins when its owner presses the button there.
        assertEquals(Intent.ACTION_DIAL, call.action)
        assertEquals("tel:+302105550199", call.dataString)
        assertEquals("tel:*123%23", only(Offer(Offer.Kind.CALL, to = "*123#")).dataString)
        assertEquals("tel:2105550199", only(Offer(Offer.Kind.CALL, to = "(210) 555-0199")).dataString)

        val sms = only(Offer(Offer.Kind.SMS, to = "+30 697 123 4567", name = "Μαρία", text = "Θα αργήσω 10 λεπτά & μην περιμένεις;"))
        assertEquals(Intent.ACTION_SENDTO, sms.action)
        assertEquals("smsto:+306971234567", sms.dataString)
        assertEquals("Θα αργήσω 10 λεπτά & μην περιμένεις;", sms.getStringExtra("sms_body"))
    }

    @Test
    fun `an entry is handed to the calendar to be looked at and saved there`() {
        val visit = only(Offer(Offer.Kind.EVENT, text = "Οδοντίατρος", from = at("2027-01-12", "10:30"), until = at("2027-01-12", "11:30")))
        assertEquals(Intent.ACTION_INSERT, visit.action)
        assertEquals(CalendarContract.Events.CONTENT_URI, visit.data)
        assertEquals("Οδοντίατρος", visit.getStringExtra(CalendarContract.Events.TITLE))
        assertEquals(at("2027-01-12", "10:30"), visit.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
        assertEquals(at("2027-01-12", "11:30"), visit.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, 0))
        assertFalse(visit.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true))

        // Whole days are midnights of no place in particular, which is how every calendar keeps them.
        val holiday = only(Offer(Offer.Kind.EVENT, text = "Διακοπές", from = midnight("2027-08-02"), until = midnight("2027-08-09"), whole = true))
        assertTrue(holiday.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false))
        assertEquals(midnight("2027-08-02"), holiday.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
        assertEquals(midnight("2027-08-09"), holiday.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, 0))
    }

    @Test
    fun `a way is shown by the maps of the phone, whichever they are`() {
        val ways = Offers.intents(activity, Offer(Offer.Kind.ROUTE, to = "Λευκός Πύργος, Θεσσαλονίκη", name = "Καλαμαριά", text = "w"))
        assertEquals(3, ways.size)
        val first = ways[0].data!!
        assertEquals("com.google.android.apps.maps", ways[0].`package`)
        assertEquals("https", first.scheme)
        assertEquals("www.google.com", first.host)
        assertEquals("/maps/dir/", first.path)
        assertEquals("1", first.getQueryParameter("api"))
        assertEquals("Λευκός Πύργος, Θεσσαλονίκη", first.getQueryParameter("destination"))
        assertEquals("Καλαμαριά", first.getQueryParameter("origin"))
        assertEquals("walking", first.getQueryParameter("travelmode"))
        // Any other maps are asked for the place, and a browser comes last.
        assertEquals("geo", ways[1].data!!.scheme)
        assertEquals("geo:0,0?q=" + Uri.encode("Λευκός Πύργος, Θεσσαλονίκη"), ways[1].dataString)
        assertNull(ways[1].`package`)
        assertEquals(first, ways[2].data)
        assertNull(ways[2].`package`)
        ways.forEach { assertEquals(Intent.ACTION_VIEW, it.action) }

        // From where the phone is, and however its owner likes to travel, when nothing else was said.
        val plain = Offers.intents(activity, Offer(Offer.Kind.ROUTE, to = "Πάτρα"))[0].data!!
        assertNull(plain.getQueryParameter("origin"))
        assertNull(plain.getQueryParameter("travelmode"))
        fun mode(letter: String) = Offers.intents(activity, Offer(Offer.Kind.ROUTE, to = "Πάτρα", text = letter))[0].data!!.getQueryParameter("travelmode")
        assertEquals(listOf("driving", "transit", "bicycling"), listOf("d", "r", "b").map(::mode))
    }

    @Test
    fun `a page of the settings has a page above it where a phone lacks it`() {
        fun pages(page: String) = Offers.intents(activity, Offer(Offer.Kind.PANEL, to = page)).map { it.action }
        assertEquals(listOf(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_SETTINGS), pages("wifi"))
        assertEquals(listOf(Settings.ACTION_BLUETOOTH_SETTINGS, Settings.ACTION_SETTINGS), pages("bluetooth"))
        assertEquals(listOf(Settings.ACTION_LOCATION_SOURCE_SETTINGS, Settings.ACTION_SETTINGS), pages("location"))
        assertEquals(listOf(Settings.ACTION_AIRPLANE_MODE_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS), pages("airplane"))
        assertEquals(listOf("android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS), pages("hotspot"))
        assertEquals(listOf("android.settings.ZEN_MODE_SETTINGS", Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_SETTINGS), pages("dnd"))
        assertEquals(listOf(Settings.Panel.ACTION_INTERNET_CONNECTIVITY, Settings.ACTION_DATA_ROAMING_SETTINGS, Settings.ACTION_SETTINGS), pages("data"))
        assertEquals(listOf(Settings.ACTION_BATTERY_SAVER_SETTINGS, Settings.ACTION_SETTINGS), pages("saver"))
        assertEquals(listOf(Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_SETTINGS), pages("sound"))
        assertEquals(listOf(Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS), pages("display"))
        assertEquals(listOf(Intent.ACTION_POWER_USAGE_SUMMARY, Settings.ACTION_BATTERY_SAVER_SETTINGS, Settings.ACTION_SETTINGS), pages("battery"))
        assertEquals(listOf(Settings.ACTION_INTERNAL_STORAGE_SETTINGS, Settings.ACTION_SETTINGS), pages("storage"))
        assertEquals(listOf(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, Settings.ACTION_APPLICATION_SETTINGS, Settings.ACTION_SETTINGS), pages("apps"))
        assertEquals(listOf(Settings.ACTION_DATE_SETTINGS, Settings.ACTION_SETTINGS), pages("date"))
        assertEquals(listOf(Settings.ACTION_LOCALE_SETTINGS, Settings.ACTION_SETTINGS), pages("language"))
        assertEquals(listOf(Settings.ACTION_SETTINGS), pages("settings"))
        assertEquals("A page nobody has heard of is the settings themselves", listOf(Settings.ACTION_SETTINGS), pages("teleport"))
    }

    /** An app of the phone that opens from the launcher. */
    private fun install(id: String) {
        val packages = shadowOf(app.packageManager)
        packages.installPackage(android.content.pm.PackageInfo().apply { packageName = id; applicationInfo = ApplicationInfo().apply { packageName = id } })
        val door = ComponentName(id, "$id.Main")
        packages.addActivityIfNotPresent(door)
        packages.addIntentFilterForActivity(door, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    }

    /** An app of the phone that takes [intent]. */
    private fun taker(intent: Intent, id: String = "com.example.taker") = shadowOf(app.packageManager).addResolveInfoForIntent(
        intent,
        ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = id; name = "$id.Main"; applicationInfo = ApplicationInfo().apply { packageName = id } } },
    )

    @Test
    fun `an app is opened the way the launcher opens it, and one that is gone is said to be gone`() {
        install("com.example.radio")
        val radio = only(Offer(Offer.Kind.APP, to = "com.example.radio", name = "Ραδιόφωνο"))
        assertEquals(ComponentName("com.example.radio", "com.example.radio.Main"), radio.component)
        assertEquals(Intent.ACTION_MAIN, radio.action)
        assertTrue(Offers.start(activity, Offer(Offer.Kind.APP, to = "com.example.radio", name = "Ραδιόφωνο")))
        assertEquals("com.example.radio", shadowOf(activity).nextStartedActivity.component!!.packageName)

        // Removed since the agent looked.
        assertTrue(Offers.intents(activity, Offer(Offer.Kind.APP, to = "com.example.gone", name = "Gone")).isEmpty())
        assertFalse(Offers.start(activity, Offer(Offer.Kind.APP, to = "com.example.gone", name = "Gone")))
        assertNull(shadowOf(activity).nextStartedActivity)
        // A message in AirMesh is nothing that Android is asked for: the app opens the conversation itself.
        assertTrue(Offers.intents(activity, Offer(Offer.Kind.MESSAGE, to = "3", name = "Bob", text = "ξεκινάμε")).isEmpty())
    }

    @Test
    fun `what no app of the phone takes is said, and the next way is tried first`() {
        // A phone that says so when nothing takes what it is asked for, as every real one does.
        shadowOf(app).checkActivities(true)
        val way = Offer(Offer.Kind.ROUTE, to = "Πάτρα", text = "d")
        val call = Offer(Offer.Kind.CALL, to = "+30 210 555 0199", name = "Μαμά")
        assertFalse(Offers.start(activity, way))
        assertFalse("A tablet without a dialler", Offers.start(activity, call))
        assertNull(shadowOf(activity).nextStartedActivity)

        // Maps that are not the ones of most phones show the place.
        taker(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("Πάτρα"))))
        assertTrue(Offers.start(activity, way))
        assertEquals("geo", shadowOf(activity).nextStartedActivity.data!!.scheme)

        taker(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+302105550199")))
        assertTrue(Offers.start(activity, call))
        assertEquals("tel:+302105550199", shadowOf(activity).nextStartedActivity.dataString)

        // A phone whose maker left out the page for the hotspot has the one above it.
        val hotspot = Offer(Offer.Kind.PANEL, to = "hotspot")
        taker(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        assertTrue(Offers.start(activity, hotspot))
        assertEquals(Settings.ACTION_WIRELESS_SETTINGS, shadowOf(activity).nextStartedActivity.action)

        // From where there is no screen of the app to start from, Android wants it said.
        assertTrue(Offers.start(app, call))
        val fromOutside = shadowOf(app).nextStartedActivity
        assertTrue(fromOutside.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    private fun texts(node: SemanticsNode): List<String> = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap(::texts)

    private fun button(index: Int): List<String> = texts(compose.onNodeWithTag("offer-$index", useUnmergedTree = true).fetchSemanticsNode())

    @Test
    fun `every button says what exactly is ready`() {
        val offers = listOf(
            Offer(Offer.Kind.ALARM, to = "12345", text = "γυμναστήριο", from = 7 * 60 + 30),
            Offer(Offer.Kind.ALARM, to = "1234567", from = 6 * 60),
            Offer(Offer.Kind.ALARM, from = 23 * 60 + 5),
            Offer(Offer.Kind.TIMER, text = "μακαρόνια", from = 570),
            Offer(Offer.Kind.TIMER, from = 3_600),
            Offer(Offer.Kind.TIMER, from = 3_661),
            Offer(Offer.Kind.CLOCK),
            Offer(Offer.Kind.CALL, to = "+30 210 555 0199", name = "Μαμά"),
            Offer(Offer.Kind.CALL, to = "166"),
            Offer(Offer.Kind.SMS, to = "+30 697 123 4567", name = "Μαρία Παπαδοπούλου", text = "θα αργήσω 10 λεπτά"),
            Offer(Offer.Kind.EVENT, text = "Οδοντίατρος", from = at("2027-01-12", "10:30"), until = at("2027-01-12", "11:30")),
            Offer(Offer.Kind.EVENT, text = "Διακοπές", from = midnight("2027-08-02"), until = midnight("2027-08-09"), whole = true),
            Offer(Offer.Kind.EVENT, text = "Γενέθλια Νίκου", from = midnight("2026-12-31"), until = midnight("2027-01-01"), whole = true),
            Offer(Offer.Kind.MESSAGE, to = "3", name = "Bob", text = "ξεκινάμε στις 7"),
            Offer(Offer.Kind.APP, to = "com.example.radio", name = "Ραδιόφωνο"),
            Offer(Offer.Kind.ROUTE, to = "Λευκός Πύργος", name = "Καλαμαριά", text = "w"),
            Offer(Offer.Kind.ROUTE, to = "Πάτρα"),
            Offer(Offer.Kind.PANEL, to = "wifi"),
            Offer(Offer.Kind.PANEL, to = "dnd"),
            Offer(Offer.Kind.PANEL, to = "sound"),
            Offer(Offer.Kind.PANEL, to = "display"),
            Offer(Offer.Kind.PANEL, to = "battery"),
            Offer(Offer.Kind.PANEL, to = "storage"),
            Offer(Offer.Kind.PANEL, to = "apps"),
            Offer(Offer.Kind.PANEL, to = "date"),
            Offer(Offer.Kind.PANEL, to = "language"),
            Offer(Offer.Kind.PANEL, to = "settings"),
        )
        val tapped = mutableListOf<Offer>()
        compose.show(Language.GREEK) {
            Box(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) { OffersPanel(offers, stuck = setOf(offers[13], offers[14]), onOffer = { tapped += it }) }
        }
        compose.mainClock.advanceTimeBy(1_000)

        assertEquals(listOf("Ξυπνητήρι: 07:30", "Δευ, Τρί, Τετ, Πέμ, Παρ · γυμναστήριο"), button(0))
        assertEquals(listOf("Ξυπνητήρι: 06:00", "Κάθε μέρα"), button(1))
        assertEquals(listOf("Ξυπνητήρι: 23:05"), button(2))
        assertEquals(listOf("Χρονόμετρο: 9 λεπτά 30 δευτερόλεπτα", "μακαρόνια"), button(3))
        assertEquals(listOf("Χρονόμετρο: 1 ώρα"), button(4))
        assertEquals(listOf("Χρονόμετρο: 1 ώρα 1 λεπτό 1 δευτερόλεπτο"), button(5))
        assertEquals(listOf("Τα ξυπνητήρια του κινητού"), button(6))
        assertEquals(listOf("Κλήση: Μαμά", "+30 210 555 0199"), button(7))
        assertEquals(listOf("Κλήση: 166"), button(8))
        assertEquals(listOf("SMS προς: Μαρία Παπαδοπούλου", "θα αργήσω 10 λεπτά"), button(9))
        assertEquals(listOf("Στο ημερολόγιο: Οδοντίατρος", "Τρί 12 Ιανουαρίου 2027, 10:30 – 11:30"), button(10))
        assertEquals(listOf("Στο ημερολόγιο: Διακοπές", "Δευ 2/8/27 – Κυρ 8/8/27"), button(11))
        assertEquals(listOf("Στο ημερολόγιο: Γενέθλια Νίκου", "Πέμ 31 Δεκεμβρίου 2026"), button(12))
        assertEquals(listOf("Μήνυμα προς: Bob", "ξεκινάμε στις 7"), button(13))
        assertEquals(listOf("Άνοιγμα: Ραδιόφωνο"), button(14))
        assertEquals(listOf("Διαδρομή προς: Λευκός Πύργος", "με τα πόδια · από: Καλαμαριά"), button(15))
        assertEquals(listOf("Διαδρομή προς: Πάτρα"), button(16))
        assertEquals(listOf("Ρυθμίσεις: Wi-Fi"), button(17))
        assertEquals(listOf("Ρυθμίσεις: Μην ενοχλείτε"), button(18))
        assertEquals(
            listOf("Ήχος", "Οθόνη", "Μπαταρία", "Αποθηκευτικός χώρος", "Εφαρμογές", "Ημερομηνία και ώρα", "Γλώσσα", "Κινητό").map { listOf("Ρυθμίσεις: $it") },
            (19..26).map { button(it) },
        )

        // What the phone would not take says so under its button, in its own words.
        assertEquals(listOf("Αυτή η συνομιλία δεν υπάρχει πια."), texts(compose.onNodeWithTag("offer-stuck-13", useUnmergedTree = true).fetchSemanticsNode()))
        assertEquals(listOf("Καμία εφαρμογή του κινητού δεν το αναλαμβάνει."), texts(compose.onNodeWithTag("offer-stuck-14", useUnmergedTree = true).fetchSemanticsNode()))
        assertEquals(2, (0 until offers.size).count { compose.onAllNodesWithTag("offer-stuck-$it").fetchSemanticsNodes().isNotEmpty() })

        // Nothing has happened by showing them. A tap is what sets one going, and only that one.
        assertTrue(tapped.isEmpty())
        compose.onNodeWithTag("offer-9").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(300)
        assertEquals(listOf(offers[9]), tapped)
        compose.onNodeWithTag("offer-0").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(300)
        assertEquals(listOf(offers[9], offers[0]), tapped)
    }
}
