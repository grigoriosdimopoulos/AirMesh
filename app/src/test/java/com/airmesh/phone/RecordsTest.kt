package com.airmesh.phone

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.tools.Birthday
import com.airmesh.tools.Event
import com.airmesh.tools.Person
import com.airmesh.tools.Ring
import com.airmesh.tools.Sms
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * What the app makes of the tables that Android keeps of a life: the calendar, the text messages, the calls
 * and the contacts. The tables are made up here. Those of a real Android are read in the scenario of the build.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class RecordsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val zone = ZoneId.of("Europe/Athens")

    private fun allow(vararg permissions: String) = shadowOf(app).grantPermissions(*permissions)

    private fun at(day: String, time: String): Instant = LocalDate.parse(day).atTime(LocalTime.parse(time)).atZone(zone).toInstant()

    /** A part of Android that answers with the rows that a test gave it, in the order that was asked for. */
    class Table : ContentProvider() {
        class Question(val uri: Uri, val where: String?, val values: List<String>, val order: String?)

        val asked = ArrayList<Question>()
        var rows: (Uri) -> List<Map<String, Any?>> = { emptyList() }

        override fun onCreate() = true

        override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor {
            asked += Question(uri, selection, selectionArgs.orEmpty().toList(), sortOrder)
            val by = sortOrder?.substringBefore(' ')
            val sorted = rows(uri).let { rows ->
                @Suppress("UNCHECKED_CAST")
                val inOrder = if (by == null) rows else rows.sortedBy { it[by] as Comparable<Any>? }
                if (sortOrder?.endsWith("DESC") == true) inOrder.reversed() else inOrder
            }
            return MatrixCursor(projection!!).apply { for (row in sorted) addRow(projection.map { row[it] }) }
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
    }

    private fun table(authority: String, rows: (Uri) -> List<Map<String, Any?>>): Table =
        Robolectric.buildContentProvider(Table::class.java).create(authority).get().also { it.rows = rows }

    // Calendar -------------------------------------------------------------------------------

    private fun event(title: String, begin: Instant, end: Instant, allDay: Boolean = false, place: String? = null, status: Int = 1, mine: Int = 0) = mapOf(
        CalendarContract.Instances.TITLE to title, CalendarContract.Instances.BEGIN to begin.toEpochMilli(), CalendarContract.Instances.END to end.toEpochMilli(),
        CalendarContract.Instances.ALL_DAY to (if (allDay) 1 else 0), CalendarContract.Instances.EVENT_LOCATION to place,
        CalendarContract.Instances.STATUS to status, CalendarContract.Instances.SELF_ATTENDEE_STATUS to mine,
    )

    private fun utc(day: String): Instant = LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC).toInstant()

    private val calendar = listOf(
        event("Οδοντίατρος", at("2026-12-30", "10:30"), at("2026-12-30", "11:15"), place = "Πατησίων 12"),
        // Android keeps what takes all day from midnight to midnight in London.
        event("Γενέθλια Μαρίας", utc("2026-12-30"), utc("2026-12-31"), allDay = true),
        event(" Συνάντηση ομάδας ", at("2026-12-30", "09:00"), at("2026-12-30", "09:30")),
        event("Ακυρώθηκε", at("2026-12-30", "12:00"), at("2026-12-30", "13:00"), status = CalendarContract.Instances.STATUS_CANCELED),
        event("Είπα όχι", at("2026-12-30", "14:00"), at("2026-12-30", "15:00"), mine = CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED),
        event("Πρωτοχρονιά", utc("2027-01-01"), utc("2027-01-02"), allDay = true),
    )

    @Test
    fun `the calendar is not looked at without the permission`() = runBlocking {
        val table = table(CalendarContract.AUTHORITY) { calendar }
        val diary = AndroidDiary(app) { zone }
        assertTrue(diary.events(at("2026-12-30", "00:00"), at("2026-12-31", "00:00")).isEmpty())
        assertTrue(diary.coming().isEmpty())
        assertTrue("Nothing was asked for", table.asked.isEmpty())

        // And the moment the owner allows it, it is there: nothing of the refusal is kept.
        allow(Manifest.permission.READ_CALENDAR)
        assertEquals(3, diary.events(at("2026-12-30", "00:00"), at("2026-12-31", "00:00")).size)
    }

    @Test
    fun `a day in the calendar`() = runBlocking {
        allow(Manifest.permission.READ_CALENDAR)
        val table = table(CalendarContract.AUTHORITY) { calendar }
        val diary = AndroidDiary(app) { zone }
        val from = at("2026-12-30", "00:00")
        val to = at("2026-12-31", "00:00")
        assertEquals(
            listOf(
                // What takes all day begins at midnight where the owner is, which is where it stands in the list.
                Event("Γενέθλια Μαρίας", from, to, allDay = true, place = ""),
                Event("Συνάντηση ομάδας", at("2026-12-30", "09:00"), at("2026-12-30", "09:30"), allDay = false, place = ""),
                Event("Οδοντίατρος", at("2026-12-30", "10:30"), at("2026-12-30", "11:15"), allDay = false, place = "Πατησίων 12"),
            ),
            diary.events(from, to),
        )
        val asked = table.asked.single()
        // A day more on either side, for what is kept in the time of another place.
        assertEquals(listOf("instances", "when", "${from.toEpochMilli() - DAY}", "${to.toEpochMilli() + DAY}"), asked.uri.pathSegments)
        assertEquals("visible = 1", asked.where)

        // The day before has none of it, and the birthday is not there on the 31st.
        assertTrue(diary.events(at("2026-12-29", "00:00"), from).isEmpty())
        assertTrue(diary.events(to, at("2027-01-01", "00:00")).isEmpty())
        assertEquals(listOf("Πρωτοχρονιά"), diary.events(at("2027-01-01", "00:00"), at("2027-01-02", "00:00")).map { it.title })
    }

    // Text messages --------------------------------------------------------------------------

    private fun text(from: String?, body: String, at: Instant, type: Int, read: Int = 1) = mapOf(
        Telephony.Sms.ADDRESS to from, Telephony.Sms.BODY to body, Telephony.Sms.DATE to at.toEpochMilli(), Telephony.Sms.TYPE to type, Telephony.Sms.READ to read,
    )

    private val texts = listOf(
        text("+306971234567", "Θα αργήσω δέκα λεπτά", at("2026-12-29", "08:40"), Telephony.Sms.MESSAGE_TYPE_INBOX, read = 0),
        text("COSMOTE", "Ο λογαριασμός σας εκδόθηκε", at("2026-12-28", "12:00"), Telephony.Sms.MESSAGE_TYPE_INBOX),
        text("+306971234567", "Εντάξει, σε περιμένω", at("2026-12-29", "08:42"), Telephony.Sms.MESSAGE_TYPE_SENT, read = 0),
        text("+306971234567", "Μισό", at("2026-12-29", "08:43"), Telephony.Sms.MESSAGE_TYPE_DRAFT),
        text(null, "Από κανέναν", at("2026-12-27", "10:00"), Telephony.Sms.MESSAGE_TYPE_INBOX),
    )

    private fun contacts(asked: Uri): List<Map<String, Any?>> = when {
        // Who a number belongs to.
        asked.pathSegments.firstOrNull() == "phone_lookup" ->
            if (asked.lastPathSegment == "+306971234567") listOf(mapOf(ContactsContract.PhoneLookup.DISPLAY_NAME to "Μαρία Παππά")) else emptyList()
        asked.pathSegments.firstOrNull() == "data" -> listOf(
            data(1, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, "+30 697 123 4567"),
            data(1, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, "+306971234567"),
            data(1, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, "210 1234567"),
            data(1, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE, "maria@example.org"),
            data(1, ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, "1990-03-14", ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY),
            data(2, ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, "--12-30", ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY),
            data(2, ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, "2015-06-01", ContactsContract.CommonDataKinds.Event.TYPE_ANNIVERSARY),
            data(3, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, "  "),
            // Of somebody who is in no list.
            data(9, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, "100"),
        )
        else -> listOf(
            mapOf(ContactsContract.Contacts._ID to 2L, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY to "Νίκος"),
            mapOf(ContactsContract.Contacts._ID to 1L, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY to "Μαρία Παππά"),
            mapOf(ContactsContract.Contacts._ID to 3L, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY to "Ταξί "),
            mapOf(ContactsContract.Contacts._ID to 4L, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY to null),
        )
    }

    private fun data(contact: Long, kind: String, value: String, type: Int = 0) = mapOf(
        ContactsContract.Data.CONTACT_ID to contact, ContactsContract.Data.MIMETYPE to kind, ContactsContract.Data.DATA1 to value, ContactsContract.Data.DATA2 to type,
    )

    @Test
    fun `text messages, the newest first`() = runBlocking {
        val table = table("sms") { texts }
        val known = table(ContactsContract.AUTHORITY, ::contacts)
        val inbox = AndroidInbox(app)
        assertTrue(inbox.latest(50).isEmpty())
        assertTrue("Nothing was asked for", table.asked.isEmpty())

        allow(Manifest.permission.READ_SMS)
        val read = inbox.latest(50)
        assertEquals(
            listOf(
                Sms("", "+306971234567", "Εντάξει, σε περιμένω", at("2026-12-29", "08:42"), incoming = false, read = true),
                Sms("", "+306971234567", "Θα αργήσω δέκα λεπτά", at("2026-12-29", "08:40"), incoming = true, read = false),
                Sms("", "COSMOTE", "Ο λογαριασμός σας εκδόθηκε", at("2026-12-28", "12:00"), incoming = true, read = true),
                Sms("", "", "Από κανέναν", at("2026-12-27", "10:00"), incoming = true, read = true),
            ),
            read,
        )
        assertEquals("content://sms", table.asked.single().uri.toString())
        assertEquals("date DESC", table.asked.single().order)
        // Whoever may read the messages may not read the contacts for that.
        assertTrue(known.asked.isEmpty())
        assertEquals(2, inbox.latest(2).size)

        // With the contacts open as well, numbers get the names that the owner gave them. A sender that is a word has none.
        allow(Manifest.permission.READ_CONTACTS)
        assertEquals(listOf("Μαρία Παππά", "Μαρία Παππά", "", ""), inbox.latest(50).map { it.who })
        assertEquals(listOf("+306971234567"), known.asked.map { it.uri.lastPathSegment })
    }

    // Calls ----------------------------------------------------------------------------------

    private fun call(name: String?, number: String?, at: Instant, type: Int, seconds: Long = 0) = mapOf(
        CallLog.Calls.CACHED_NAME to name, CallLog.Calls.NUMBER to number, CallLog.Calls.DATE to at.toEpochMilli(), CallLog.Calls.TYPE to type, CallLog.Calls.DURATION to seconds,
    )

    @Test
    fun `the list of calls`() = runBlocking {
        val table = table(CallLog.AUTHORITY) {
            listOf(
                call("Μαμά", "+302101234567", at("2026-12-28", "20:05"), CallLog.Calls.INCOMING_TYPE, 754),
                call(null, "+306971234567", at("2026-12-29", "08:10"), CallLog.Calls.MISSED_TYPE),
                call(null, "2109876543", at("2026-12-28", "11:30"), CallLog.Calls.OUTGOING_TYPE, 95),
                // Somebody who does not show their number.
                call(null, "-2", at("2026-12-27", "17:00"), CallLog.Calls.REJECTED_TYPE),
                call(null, "", at("2026-12-26", "17:00"), CallLog.Calls.BLOCKED_TYPE),
                call(null, "123", at("2026-12-25", "17:00"), 99),
            )
        }
        table(ContactsContract.AUTHORITY, ::contacts)
        val log = AndroidCallLog(app)
        assertTrue(log.latest(50).isEmpty())
        assertTrue("Nothing was asked for", table.asked.isEmpty())

        allow(Manifest.permission.READ_CALL_LOG)
        assertEquals(
            listOf(
                Ring("", "+306971234567", at("2026-12-29", "08:10"), Ring.Kind.MISSED, 0),
                Ring("Μαμά", "+302101234567", at("2026-12-28", "20:05"), Ring.Kind.INCOMING, 754),
                Ring("", "2109876543", at("2026-12-28", "11:30"), Ring.Kind.OUTGOING, 95),
                Ring("", "", at("2026-12-27", "17:00"), Ring.Kind.REJECTED, 0),
                Ring("", "", at("2026-12-26", "17:00"), Ring.Kind.REJECTED, 0),
            ),
            log.latest(50),
        )
        assertEquals("content://call_log/calls", table.asked.single().uri.toString())

        allow(Manifest.permission.READ_CONTACTS)
        assertEquals(listOf("Μαρία Παππά", "Μαμά", "", "", ""), log.latest(50).map { it.who })
    }

    // Contacts -------------------------------------------------------------------------------

    @Test
    fun `the contacts, with their numbers and birthdays`() = runBlocking {
        val table = table(ContactsContract.AUTHORITY, ::contacts)
        val people = AndroidPeople(app)
        assertTrue(people.all().isEmpty())
        assertTrue(people.names().isEmpty())
        assertTrue("Nothing was asked for", table.asked.isEmpty())

        allow(Manifest.permission.READ_CONTACTS)
        // The moment it is allowed the names are there, for whoever asks about one of them.
        assertEquals(setOf("Νίκος", "Μαρία Παππά", "Ταξί"), people.names().toSet())
        assertEquals(
            listOf(
                // The same number, written with spaces and without, is one number.
                Person("Μαρία Παππά", listOf("+30 697 123 4567", "210 1234567"), listOf("maria@example.org"), Birthday(3, 14, 1990)),
                Person("Νίκος", emptyList(), emptyList(), Birthday(12, 30, null)),
                Person("Ταξί", emptyList(), emptyList(), null),
            ),
            people.all().sortedBy { it.name },
        )
        val data = table.asked.last()
        assertEquals("content://com.android.contacts/data", data.uri.toString())
        assertEquals(
            listOf(ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE, ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE),
            data.values,
        )
    }

    @Test
    fun `birthdays as address books write them`() {
        assertEquals(Birthday(1, 5, 1987), AndroidPeople.birthday("1987-01-05"))
        assertEquals(Birthday(1, 5, null), AndroidPeople.birthday("--01-05"))
        assertEquals(Birthday(1, 5, 1987), AndroidPeople.birthday("19870105"))
        assertEquals(Birthday(1, 5, 1987), AndroidPeople.birthday("1987-01-05T00:00:00.000Z"))
        // A year that only says that nobody knows the year.
        assertEquals(Birthday(2, 29, null), AndroidPeople.birthday("1604-02-29"))
        assertNull(AndroidPeople.birthday("5 Ιανουαρίου"))
        assertNull(AndroidPeople.birthday("1987-13-05"))
        assertNull(AndroidPeople.birthday(""))
    }

    private companion object {
        const val DAY = 86_400_000L
    }
}
