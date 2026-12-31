package com.airmesh.notification

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.airmesh.MainActivity
import com.airmesh.R
import com.airmesh.agents.Lead
import com.airmesh.agents.Member
import com.airmesh.agents.Stage
import com.airmesh.agents.Task
import com.airmesh.language.Speech
import java.util.UUID

/** The agents are to be opened, at [task] if there is one. Every account has agents of its own. */
data class AgentsLink(val account: String, val task: String? = null) {
    fun writeTo(intent: Intent): Intent = intent.putExtra(ACCOUNT, account).putExtra(TASK, task)

    companion object {
        private const val ACCOUNT = "agents_account"
        private const val TASK = "agents_task"

        fun readFrom(intent: Intent): AgentsLink? = intent.getStringExtra(ACCOUNT)?.let { AgentsLink(it, intent.getStringExtra(TASK)) }
    }
}

/** Notifications about what the agent of one [account] has to tell. */
class AgentAlerts(private val context: Context, private val speech: Speech, private val account: String) {
    private val manager = NotificationManagerCompat.from(context)

    fun invited(lead: Lead) = show(
        tag = PEOPLE,
        id = "lead-${lead.node}",
        title = speech.context.getString(R.string.agent_alert_invited, lead.name),
        text = speech.context.getString(R.string.agent_alert_invited_text),
        task = null,
    )

    fun joined(member: Member) = show(
        tag = PEOPLE,
        id = "member-${member.node}",
        title = speech.context.getString(R.string.agent_alert_joined, member.name),
        text = member.profile?.model ?: speech.context.getString(R.string.agent_alert_joined_text),
        task = null,
    )

    fun finished(task: Task) = show(
        tag = TASKS,
        id = "task-${task.id}",
        title = speech.context.getString(if (task.stage == Stage.DONE) R.string.agent_alert_done else R.string.agent_alert_failed),
        text = task.text.lineSequence().firstOrNull().orEmpty().take(MAX_TEXT),
        task = task.id,
    )

    fun clearTask(id: UUID) = manager.cancel(TASKS, "task-$id".hashCode())

    /** What the owner asked to be reminded of, at the time they said. */
    fun reminder(id: Long, text: String, at: Long) = show(
        tag = REMINDERS,
        id = "reminder-$id",
        title = speech.context.getString(R.string.reminder_alert),
        text = text,
        task = null,
        channel = Channels.REMINDERS,
        at = at,
    )

    fun clearReminder(id: Long) = manager.cancel(REMINDERS, "reminder-$id".hashCode())

    /** Whether the phone shows a reminder at all: its owner may have switched the notifications of the app off, or those of reminders. */
    fun reminds(): Boolean = manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(Channels.REMINDERS)?.importance != NotificationManagerCompat.IMPORTANCE_NONE

    /** The user is looking at who has asked for their agent and who has answered, so nobody has to tell them. */
    fun clearPeople() = manager.activeNotifications.filter { it.tag == PEOPLE }.forEach { manager.cancel(PEOPLE, it.id) }

    // Checked right here, but lint only recognises one particular way of doing so.
    @SuppressLint("MissingPermission")
    private fun show(tag: String, id: String, title: String, text: String, task: UUID?, channel: String = Channels.AGENTS, at: Long? = null) {
        if (!manager.areNotificationsEnabled()) return
        val intent = Intent(context, MainActivity::class.java)
            // Part of the identity of a PendingIntent, unlike the extras.
            .setData(Uri.parse("airmesh:$account/agents/${task ?: ""}"))
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .let(AgentsLink(account, task?.toString())::writeTo)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.gold))
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
        if (at == null) {
            notification.setCategory(NotificationCompat.CATEGORY_STATUS)
        } else {
            // A reminder is read where it appears, so all of it has to fit there. And it says for when it was meant.
            notification.setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setWhen(at)
                .setShowWhen(true)
        }
        manager.notify(tag, id.hashCode(), notification.build())
    }

    companion object {
        private const val TASKS = "agents"
        private const val PEOPLE = "agents-people"
        private const val REMINDERS = "agents-reminders"
        private const val MAX_TEXT = 120

        /** When nobody is logged in, nobody should get to see what their agent was asked. */
        fun forgetAll(context: Context) {
            val manager = NotificationManagerCompat.from(context)
            manager.activeNotifications.filter { it.tag == TASKS || it.tag == PEOPLE || it.tag == REMINDERS }.forEach { manager.cancel(it.tag, it.id) }
        }
    }
}
