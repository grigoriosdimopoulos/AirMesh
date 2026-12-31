package com.airmesh.phone

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.airmesh.data.AgentDao
import com.airmesh.data.ReminderEntity
import com.airmesh.notification.AgentAlerts
import com.airmesh.service.ReminderReceiver
import com.airmesh.tools.Reminder
import com.airmesh.tools.Reminders
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

/** Which reminder is due. Every account has reminders of its own. */
data class ReminderLink(val account: String, val id: Long) {
    fun writeTo(intent: Intent): Intent = intent
        // Part of what makes one wish to be woken another than the next, unlike the extras.
        .setData(Uri.parse("airmesh:$account/reminder/$id"))
        .putExtra(ACCOUNT, account)
        .putExtra(ID, id)

    companion object {
        private const val ACCOUNT = "reminder_account"
        private const val ID = "reminder_id"

        fun readFrom(intent: Intent): ReminderLink? {
            val account = intent.getStringExtra(ACCOUNT) ?: return null
            return ReminderLink(account, intent.getLongExtra(ID, -1).takeIf { it >= 0 } ?: return null)
        }
    }
}

/**
 * Has Android wake the app at the time of a reminder, whether the app is running then or not. What it is
 * asked to do, Android forgets when the phone restarts and when the app is updated or stopped: so everything
 * is asked for again whenever an account begins, see [RoomReminders.load].
 */
class Waker(private val context: Context) {
    private val manager get() = context.getSystemService(AlarmManager::class.java)

    /** Whether the phone wakes the app at the minute. From Android 12 on, its owner can take that away. */
    fun punctual(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || try {
        manager?.canScheduleExactAlarms() == true
    } catch (e: RuntimeException) {
        false
    }

    /** At [at], in the milliseconds of the clock. A time that has passed is now. */
    fun set(link: ReminderLink, at: Long) {
        val manager = manager ?: return
        val pending = pending(link, create = true) ?: return
        try {
            if (punctual()) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } catch (e: SecurityException) {
            // Taken away at this very moment. Then it comes when it suits the phone, which is a few minutes later at most.
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    fun drop(link: ReminderLink) {
        val pending = pending(link, create = false) ?: return
        manager?.cancel(pending)
        pending.cancel()
    }

    private fun pending(link: ReminderLink, create: Boolean): PendingIntent? = PendingIntent.getBroadcast(
        context, 0, link.writeTo(Intent(context, ReminderReceiver::class.java)),
        (if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE) or PendingIntent.FLAG_IMMUTABLE,
    )
}

/**
 * What the agent was asked to remind the owner of the account of: kept in the file of the account, and so
 * gone with it when they have the phone forget them. Shown by the phone when the time has come, also when
 * the app is not running.
 *
 * A tool asks what there is before it knows whether a task is for it, and cannot wait then. So all of it is
 * in memory from [load] on.
 */
class RoomReminders(
    private val dao: AgentDao,
    private val account: String,
    private val waker: Waker,
    private val alerts: AgentAlerts,
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : Reminders {
    @Volatile private var kept: List<Reminder> = emptyList()

    /** One thing at a time: the phone may tell that one is due while another is written down. */
    private val turn = Mutex()

    private suspend fun read() {
        kept = dao.reminders().map { Reminder(it.id, it.text, Instant.ofEpochMilli(it.at), it.every) }
    }

    /** Reads them and has the phone wake the app for each. One whose time passed while the phone was off comes at once. */
    suspend fun load() = turn.withLock {
        read()
        kept.forEach { waker.set(ReminderLink(account, it.id), it.at.toEpochMilli()) }
    }

    /** Nobody is reminded of anything while somebody else uses the phone, or nobody. With the next [load] they are back. */
    fun rest() {
        kept.forEach { waker.drop(ReminderLink(account, it.id)) }
    }

    override fun all(): List<Reminder> = kept

    override suspend fun add(text: String, at: Instant, every: Int) = turn.withLock {
        val id = dao.add(ReminderEntity(text = text, at = at.toEpochMilli(), every = every))
        waker.set(ReminderLink(account, id), at.toEpochMilli())
        read()
    }

    override suspend fun remove(ids: List<Long>) {
        if (ids.isEmpty()) return
        turn.withLock {
            dao.removeReminders(ids)
            ids.forEach {
                waker.drop(ReminderLink(account, it))
                alerts.clearReminder(it)
            }
            read()
        }
    }

    override fun shows(): Boolean = alerts.reminds()

    override fun punctual(): Boolean = waker.punctual()

    /**
     * The phone says that the time of one has come. It is shown, and then it is over, unless it comes again:
     * then the phone is asked for the next time. One that was cancelled in the meantime is not shown.
     */
    suspend fun due(id: Long) = turn.withLock {
        val row = dao.reminder(id) ?: return@withLock
        val now = clock().toEpochMilli()
        val link = ReminderLink(account, id)
        if (row.at > now + EARLY_MS) {
            // Not yet: the phone was asked twice, and the first time has been dealt with.
            waker.set(link, row.at)
            return@withLock
        }
        alerts.reminder(id, row.text, row.at)
        if (row.every > 0) {
            val next = following(row.at, row.every, now)
            dao.moveReminder(id, next)
            waker.set(link, next)
        } else {
            dao.removeReminders(listOf(id))
        }
        read()
    }

    /** The next time after [now] of something that comes every [every] days at the hour that the clock showed at [at]. */
    private fun following(at: Long, every: Int, now: Long): Long {
        var next = Instant.ofEpochMilli(at).atZone(zone())
        do next = next.plusDays(every.toLong()) while (next.toInstant().toEpochMilli() <= now)
        return next.toInstant().toEpochMilli()
    }

    private companion object {
        /** How much before its time the phone may tell. */
        const val EARLY_MS = 60_000L
    }
}
