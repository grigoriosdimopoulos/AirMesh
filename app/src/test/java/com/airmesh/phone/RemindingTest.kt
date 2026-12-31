package com.airmesh.phone

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.R
import com.airmesh.data.AirMeshDatabase
import com.airmesh.language.Speech
import com.airmesh.notification.AgentAlerts
import com.airmesh.notification.Channels
import com.airmesh.service.ReminderReceiver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * What the agent reminds its owner of: kept in the file of the account, and shown by the phone when the
 * time has come. Android is the one of the tests, which writes down what it is asked for.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class RemindingTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val athens = ZoneId.of("Europe/Athens")

    /** A quarter past nine on a Tuesday morning. */
    private var now = at(2026, 12, 29, 9, 15)
    private val database = AirMeshDatabase.open(app, "reminders.db")
    private val dao = database.agents()
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val reminders = remindersOf("me")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Instant = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, athens).toInstant()

    private fun remindersOf(account: String, database: AirMeshDatabase = this.database) =
        RoomReminders(database.agents(), account, Waker(app), AgentAlerts(app, Speech(app), account), { now }, { athens })

    private fun shown(): List<Notification> = notifications.activeNotifications.map { it.notification }

    private fun text(alert: Notification) = alert.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun wakes(): List<Pair<Long, Long>> = alarms.scheduledAlarms.map { ReminderLink.readFrom(shadowOf(it.operation).savedIntent)!!.id to it.triggerAtMs }

    @Before
    fun aPhoneThatKeepsTime() {
        Channels.create(app)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    @After
    fun close() = database.close()

    @Test
    fun `a reminder is kept, and the phone is asked to wake the app at its minute`() = runBlocking {
        assertTrue(reminders.all().isEmpty())
        val time = at(2026, 12, 29, 9, 25)
        reminders.add("να βγάλω το φαγητό", time)

        val kept = reminders.all().single()
        assertEquals("να βγάλω το φαγητό", kept.text)
        assertEquals(time, kept.at)
        assertEquals(0, kept.every)
        assertEquals(listOf("να βγάλω το φαγητό"), dao.reminders().map { it.text })

        val alarm = alarms.scheduledAlarms.single()
        assertEquals(AlarmManager.RTC_WAKEUP, alarm.type)
        assertEquals(time.toEpochMilli(), alarm.triggerAtMs)
        assertTrue("Also while the phone sleeps", alarm.isAllowWhileIdle)
        assertEquals("At the minute", 0, alarm.windowLengthMs)
        val wish = shadowOf(alarm.operation).savedIntent
        assertEquals(ReminderReceiver::class.java.name, wish.component!!.className)
        assertEquals(ReminderLink("me", kept.id), ReminderLink.readFrom(wish))
        assertTrue(reminders.punctual())
        assertTrue(reminders.shows())
        assertTrue("Nothing is shown before its time", shown().isEmpty())
    }

    /** From Android 12 on the owner can take that away, and then the phone decides. */
    @Test
    fun `where the phone does not wake apps at the minute, the reminder still comes`() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertFalse(reminders.punctual())
        reminders.add("το πλυντήριο", at(2026, 12, 29, 10, 0))
        val alarm = alarms.scheduledAlarms.single()
        assertEquals(at(2026, 12, 29, 10, 0).toEpochMilli(), alarm.triggerAtMs)
        assertTrue(alarm.isAllowWhileIdle)
        assertNotEquals("When it suits the phone", 0, alarm.windowLengthMs)
    }

    @Test
    fun `when the time has come it is shown, and then it is over`() = runBlocking {
        val time = at(2026, 12, 29, 9, 25)
        reminders.add("να βγάλω το φαγητό", time)
        val id = reminders.all().single().id

        now = time.plusSeconds(2)
        reminders.due(id)
        val alert = shown().single()
        assertEquals(Channels.REMINDERS, alert.channelId)
        assertEquals(app.getString(R.string.reminder_alert), alert.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("να βγάλω το φαγητό", text(alert))
        assertEquals("It says for when it was meant", time.toEpochMilli(), alert.`when`)
        assertEquals(Notification.CATEGORY_REMINDER, alert.category)
        assertTrue(reminders.all().isEmpty())
        assertTrue(dao.reminders().isEmpty())

        // The phone tells twice, as it does when the app has just come back: nothing more happens.
        notifications.cancelAll()
        reminders.due(id)
        assertTrue(shown().isEmpty())
    }

    @Test
    fun `one that comes every day is shown and waits for the next day at the same hour`() = runBlocking {
        // The night before the clocks are put forward.
        now = at(2027, 3, 27, 9, 15)
        val evening = at(2027, 3, 27, 21, 0)
        reminders.add("το χάπι", evening, every = 1)
        val id = reminders.all().single().id

        now = evening.plusSeconds(1)
        reminders.due(id)
        assertEquals("το χάπι", text(shown().single()))
        val next = reminders.all().single()
        assertEquals("Nine in the evening where the phone is, although that day has 23 hours", at(2027, 3, 28, 21, 0), next.at)
        assertEquals(23 * 3_600L, next.at.epochSecond - evening.epochSecond)
        assertEquals(1, next.every)
        assertEquals(listOf(id to next.at.toEpochMilli()), wakes())

        // The phone was off for three days. Told once, and on to the next time that is still to come.
        notifications.cancelAll()
        now = at(2027, 3, 31, 22, 30)
        reminders.due(id)
        assertEquals(1, shown().size)
        assertEquals(at(2027, 4, 1, 21, 0), reminders.all().single().at)
        assertEquals(listOf(id to at(2027, 4, 1, 21, 0).toEpochMilli()), wakes())
    }

    @Test
    fun `one that comes every week keeps its weekday`() = runBlocking {
        val monday = at(2027, 1, 4, 8, 0)
        reminders.add("τα σκουπίδια", monday, every = 7)
        now = monday
        reminders.due(reminders.all().single().id)
        assertEquals(at(2027, 1, 11, 8, 0), reminders.all().single().at)
    }

    @Test
    fun `woken too early, the app waits for the time`() = runBlocking {
        val time = at(2026, 12, 29, 18, 0)
        reminders.add("να πάρω τη Μαρία", time)
        val id = reminders.all().single().id
        reminders.due(id)
        assertTrue(shown().isEmpty())
        assertEquals(listOf(id to time.toEpochMilli()), wakes())
        assertEquals(1, reminders.all().size)
    }

    @Test
    fun `one that is cancelled never comes`() = runBlocking {
        reminders.add("το πρώτο", at(2026, 12, 29, 10, 0))
        reminders.add("το δεύτερο", at(2026, 12, 29, 11, 0), every = 1)
        val (first, second) = reminders.all().map { it.id }
        assertEquals(2, alarms.scheduledAlarms.size)

        reminders.remove(listOf(first))
        assertEquals(listOf("το δεύτερο"), reminders.all().map { it.text })
        assertEquals(listOf(second), wakes().map { it.first })
        // The phone had been asked already, and tells all the same.
        now = at(2026, 12, 29, 10, 0)
        reminders.due(first)
        assertTrue(shown().isEmpty())

        // One that has been shown and comes again is taken off the screen with it.
        now = at(2026, 12, 29, 11, 0)
        reminders.due(second)
        assertEquals(1, shown().size)
        reminders.remove(listOf(second))
        assertTrue(shown().isEmpty())
        assertTrue(alarms.scheduledAlarms.isEmpty())
        assertTrue(dao.reminders().isEmpty())
        reminders.remove(emptyList())
    }

    /** Android forgets what it was asked for when the phone restarts, and the app asks again when its owner is back. */
    @Test
    fun `after a restart the phone is asked again, and what was missed comes at once`() = runBlocking {
        reminders.add("πρωί", at(2026, 12, 29, 10, 0))
        reminders.add("βράδυ", at(2026, 12, 29, 21, 0), every = 1)
        val asked = wakes()
        app.getSystemService(AlarmManager::class.java).cancelAll()
        assertTrue(alarms.scheduledAlarms.isEmpty())

        // The phone comes back at noon.
        now = at(2026, 12, 29, 12, 0)
        val back = remindersOf("me")
        assertTrue("Nothing is known before the file has been read", back.all().isEmpty())
        back.load()
        assertEquals(listOf("πρωί", "βράδυ"), back.all().map { it.text })
        assertEquals(asked, wakes())
        // The one of the morning is in the past, which Android answers right away.
        back.due(asked.first().first)
        assertEquals("πρωί", text(shown().single()))
        assertEquals(listOf("βράδυ"), back.all().map { it.text })
    }

    @Test
    fun `nobody is reminded of what somebody else asked for`() = runBlocking {
        val other = AirMeshDatabase.open(app, "other.db")
        val theirs = remindersOf("them", other)
        reminders.add("δικό μου", at(2026, 12, 29, 10, 0))
        theirs.add("δικό τους", at(2026, 12, 29, 10, 0))
        // Both have the first number in a file of their own, and still each is woken for its own.
        assertEquals(reminders.all().single().id, theirs.all().single().id)
        assertEquals(2, alarms.scheduledAlarms.size)
        assertEquals(listOf("me", "them"), alarms.scheduledAlarms.map { ReminderLink.readFrom(shadowOf(it.operation).savedIntent)!!.account }.sorted())

        // The first logs out: the phone is not to wake the app for them any more.
        reminders.rest()
        assertEquals(listOf("them"), alarms.scheduledAlarms.map { ReminderLink.readFrom(shadowOf(it.operation).savedIntent)!!.account })
        assertEquals("What they asked for is still written down", 1, reminders.all().size)
        // And back again.
        reminders.load()
        assertEquals(2, alarms.scheduledAlarms.size)
        other.close()
    }

    @Test
    fun `whether the phone shows anything is known before a reminder is promised`() = runBlocking {
        assertTrue(reminders.shows())
        shadowOf(notifications).setNotificationsEnabled(false)
        assertFalse(reminders.shows())
        // Nothing appears then, and the reminder is over all the same instead of coming back for ever.
        reminders.add("αθόρυβο", at(2026, 12, 29, 9, 20))
        now = at(2026, 12, 29, 9, 20)
        reminders.due(reminders.all().single().id)
        assertTrue(shown().isEmpty())
        assertTrue(reminders.all().isEmpty())

        shadowOf(notifications).setNotificationsEnabled(true)
        assertTrue(reminders.shows())
        // The owner can also silence reminders alone, where Android lists what the app may show.
        notifications.createNotificationChannel(NotificationChannel(Channels.REMINDERS, "Reminders", NotificationManager.IMPORTANCE_NONE))
        assertFalse(reminders.shows())
    }

    @Test
    fun `what the phone is asked to bring back says whose reminder it is`() {
        val link = ReminderLink("0a1b2c3d4e5f6071", 42)
        val wish = link.writeTo(Intent(app, ReminderReceiver::class.java))
        assertEquals(link, ReminderLink.readFrom(wish))
        assertEquals("airmesh:0a1b2c3d4e5f6071/reminder/42", wish.dataString)
        assertNull(ReminderLink.readFrom(Intent(app, ReminderReceiver::class.java)))
        assertNull(ReminderLink.readFrom(Intent(app, ReminderReceiver::class.java).putExtra("reminder_account", "x")))
    }
}
