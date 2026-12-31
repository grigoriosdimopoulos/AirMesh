package com.airmesh.phone

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Telephony
import android.util.Log
import com.airmesh.tools.Birthday
import com.airmesh.tools.Diary
import com.airmesh.tools.Event
import com.airmesh.tools.Inbox
import com.airmesh.tools.People
import com.airmesh.tools.Person
import com.airmesh.tools.Ring
import com.airmesh.tools.Sms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import android.provider.CallLog as AndroidCalls

private const val TAG = "AirMeshPhone"

/**
 * Asks a part of Android for rows, and makes nothing of a phone that says no: a permission that was taken
 * away again, a tablet without a telephone, an app of the maker that keeps its own table.
 */
private fun <T> Context.rows(uri: Uri, columns: Array<String>, where: String? = null, values: Array<String>? = null, order: String? = null, most: Int = Int.MAX_VALUE, read: (Cursor) -> T?): List<T> =
    try {
        contentResolver.query(uri, columns, where, values, order)?.use { cursor ->
            val found = ArrayList<T>()
            while (found.size < most && cursor.moveToNext()) read(cursor)?.let { found += it }
            found
        }.orEmpty()
    } catch (e: RuntimeException) {
        // What was asked for is not in the log: only that it could not be read.
        Log.w(TAG, "Could not read ${uri.authority}: ${e.javaClass.simpleName}")
        emptyList()
    }

private fun Cursor.text(column: Int): String = if (isNull(column)) "" else getString(column).orEmpty()

/** The calendars that the owner sees in the calendar app. */
class AndroidDiary(private val context: Context, private val zone: () -> ZoneId = ZoneId::systemDefault) : Diary {
    @Volatile private var titles: List<String> = emptyList()
    @Volatile private var sites: List<String> = emptyList()
    @Volatile private var titlesAt = 0L

    override suspend fun events(from: Instant, to: Instant): List<Event> = withContext(Dispatchers.IO) { read(from, to) }

    /**
     * Kept for a minute: this is asked with every task, and what the things of these weeks are called rarely changes
     * in that time. Those of the weeks behind are in it as well, for whoever asks how often something was.
     */
    override fun coming(): List<String> = if (looked()) titles else emptyList()

    override fun places(): List<String> = if (looked()) sites else emptyList()

    /** Whether the names of these weeks are known, which are read again where a minute has passed. */
    private fun looked(): Boolean {
        // Nothing is kept of a calendar that may not be read: the moment it may, it is.
        if (!Gate.has(context, Manifest.permission.READ_CALENDAR)) return false
        val now = SystemClock.elapsedRealtime()
        if (titlesAt == 0L || now - titlesAt > FRESH_MS) {
            val today = Instant.now()
            val events = read(today.minus(BEHIND), today.plus(AHEAD))
            titles = events.map { it.title }.filter { it.isNotBlank() }.distinct()
            sites = events.map { it.place }.filter { it.isNotBlank() }.distinct()
            titlesAt = now
        }
        return true
    }

    private fun read(from: Instant, to: Instant): List<Event> {
        if (!Gate.has(context, Manifest.permission.READ_CALENDAR)) return emptyList()
        // What takes all day is kept from midnight to midnight of another place. A day more on either side, so that none is missed.
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from.minus(DAY).toEpochMilli())
            ContentUris.appendId(it, to.plus(DAY).toEpochMilli())
        }.build()
        val columns = arrayOf(
            CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.STATUS, CalendarContract.Instances.SELF_ATTENDEE_STATUS,
        )
        return context.rows(uri, columns, "${CalendarContract.Instances.VISIBLE} = 1", order = "${CalendarContract.Instances.BEGIN} ASC") { row ->
            // Not what was called off, and not what the owner said no to.
            if (row.getInt(5) == CalendarContract.Instances.STATUS_CANCELED || row.getInt(6) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) return@rows null
            val allDay = row.getInt(3) != 0
            fun moment(millis: Long): Instant = Instant.ofEpochMilli(millis).let { if (allDay) it.atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(zone()).toInstant() else it }
            Event(row.text(0).trim(), moment(row.getLong(1)), moment(row.getLong(2)), allDay, row.text(4).trim())
        }.filter { it.from < to && (it.to > from || it.from == it.to && it.from >= from) }.sortedBy { it.from }
    }

    private companion object {
        const val FRESH_MS = 60_000L
        val DAY: Duration = Duration.ofDays(1)
        val AHEAD: Duration = Duration.ofDays(60)
        val BEHIND: Duration = Duration.ofDays(35)
    }
}

/** The names that the contacts have for numbers, for whoever may read the contacts. Nobody is asked for that on behalf of the messages. */
private class Callers(private val context: Context) {
    private val known = HashMap<String, String>()

    fun name(number: String): String {
        if (number.isBlank() || number.none { it.isDigit() } || !Gate.has(context, Manifest.permission.READ_CONTACTS)) return ""
        return known.getOrPut(number) {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            context.rows(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), most = 1) { it.text(0) }.firstOrNull().orEmpty()
        }
    }
}

/** The text messages, as the app for them keeps them. */
class AndroidInbox(private val context: Context) : Inbox {
    override suspend fun latest(most: Int): List<Sms> = withContext(Dispatchers.IO) {
        if (!Gate.has(context, Manifest.permission.READ_SMS)) return@withContext emptyList()
        val callers = Callers(context)
        val columns = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.READ)
        context.rows(Telephony.Sms.CONTENT_URI, columns, order = "${Telephony.Sms.DATE} DESC", most = most) { row ->
            val incoming = when (row.getInt(3)) {
                Telephony.Sms.MESSAGE_TYPE_INBOX -> true
                Telephony.Sms.MESSAGE_TYPE_SENT -> false
                // What was never sent is no message yet.
                else -> return@rows null
            }
            val number = row.text(0).trim()
            Sms(callers.name(number), number, row.text(1), Instant.ofEpochMilli(row.getLong(2)), incoming, read = !incoming || row.getInt(4) != 0)
        }
    }
}

/** The list of calls, as the telephone keeps it. */
class AndroidCallLog(private val context: Context) : com.airmesh.tools.CallLog {
    override suspend fun latest(most: Int): List<Ring> = withContext(Dispatchers.IO) {
        if (!Gate.has(context, Manifest.permission.READ_CALL_LOG)) return@withContext emptyList()
        val callers = Callers(context)
        val columns = arrayOf(AndroidCalls.Calls.CACHED_NAME, AndroidCalls.Calls.NUMBER, AndroidCalls.Calls.DATE, AndroidCalls.Calls.TYPE, AndroidCalls.Calls.DURATION)
        context.rows(AndroidCalls.Calls.CONTENT_URI, columns, order = "${AndroidCalls.Calls.DATE} DESC", most = most) { row ->
            val kind = when (row.getInt(3)) {
                AndroidCalls.Calls.INCOMING_TYPE, AndroidCalls.Calls.ANSWERED_EXTERNALLY_TYPE -> Ring.Kind.INCOMING
                AndroidCalls.Calls.OUTGOING_TYPE -> Ring.Kind.OUTGOING
                AndroidCalls.Calls.MISSED_TYPE, AndroidCalls.Calls.VOICEMAIL_TYPE -> Ring.Kind.MISSED
                AndroidCalls.Calls.REJECTED_TYPE, AndroidCalls.Calls.BLOCKED_TYPE -> Ring.Kind.REJECTED
                else -> return@rows null
            }
            // A number that was withheld is written as a minus and a digit.
            val number = row.text(1).trim().takeIf { it.any(Char::isDigit) && !it.startsWith("-") }.orEmpty()
            Ring(row.text(0).trim().ifEmpty { callers.name(number) }, number, Instant.ofEpochMilli(row.getLong(2)), kind, row.getLong(4))
        }
    }
}

/** The contacts of the phone. */
class AndroidPeople(private val context: Context) : People {
    @Volatile private var names: List<String> = emptyList()
    @Volatile private var namesAt = 0L

    override suspend fun all(): List<Person> = withContext(Dispatchers.IO) {
        if (!Gate.has(context, Manifest.permission.READ_CONTACTS)) return@withContext emptyList()
        class Card(val name: String, val phones: LinkedHashSet<String> = LinkedHashSet(), val mails: LinkedHashSet<String> = LinkedHashSet(), var birthday: Birthday? = null)

        val cards = LinkedHashMap<Long, Card>()
        context.rows(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
            order = "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
        ) { row -> row.text(1).trim().takeIf { it.isNotEmpty() }?.let { cards[row.getLong(0)] = Card(it) } }
        val kinds = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
        )
        context.rows(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DATA2),
            "${ContactsContract.Data.MIMETYPE} IN (?, ?, ?)", kinds,
        ) { row ->
            val card = cards[row.getLong(0)] ?: return@rows null
            val value = row.text(2).trim()
            if (value.isEmpty()) return@rows null
            when (row.text(1)) {
                kinds[0] -> if (card.phones.none { same(it, value) }) card.phones += value
                kinds[1] -> card.mails += value
                else -> if (row.getInt(3) == ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY && card.birthday == null) card.birthday = birthday(value)
            }
        }
        names = cards.values.map { it.name }
        namesAt = SystemClock.elapsedRealtime()
        cards.values.map { Person(it.name, it.phones.toList(), it.mails.toList(), it.birthday) }
    }

    /** Kept for a minute, like what the calendar has coming. */
    override fun names(): List<String> {
        if (!Gate.has(context, Manifest.permission.READ_CONTACTS)) return emptyList()
        val now = SystemClock.elapsedRealtime()
        if (namesAt == 0L || now - namesAt > FRESH_MS) {
            names = context.rows(
                ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
            ) { row -> row.text(0).trim().takeIf { it.isNotEmpty() } }
            namesAt = now
        }
        return names
    }

    internal companion object {
        const val FRESH_MS = 60_000L
        private val dated = Regex("^(?:([0-9]{4})|-)-?([0-9]{2})-?([0-9]{2})(?:[T ].*)?$")

        /** A number is saved once with spaces and once without. */
        fun same(one: String, other: String): Boolean = one.filter { it.isDigit() || it == '+' } == other.filter { it.isDigit() || it == '+' }

        /** "1987-01-05", and "--01-05" where nobody knows the year. */
        fun birthday(written: String): Birthday? {
            val (year, month, day) = dated.find(written.trim())?.destructured ?: return null
            val (m, d) = month.toInt() to day.toInt()
            // Some address books write a year long before anybody alive for "no year".
            return if (m in 1..12 && d in 1..31) Birthday(m, d, year.toIntOrNull()?.takeIf { it > 1604 }) else null
        }
    }
}
