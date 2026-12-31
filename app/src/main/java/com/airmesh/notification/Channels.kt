package com.airmesh.notification

import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import com.airmesh.R

internal object Channels {
    const val MESSAGES = "messages"
    const val STATUS = "status"
    const val AGENTS = "agents"
    const val REMINDERS = "reminders"

    /** Also gives them new names when they exist already in another language. */
    fun create(context: Context) {
        val messages = NotificationChannelCompat.Builder(MESSAGES, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(context.getString(R.string.channel_messages))
            .setVibrationEnabled(true)
            .setLightsEnabled(true)
            .setLightColor(context.getColor(R.color.gold))
            .build()
        val status = NotificationChannelCompat.Builder(STATUS, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.channel_status))
            .setDescription(context.getString(R.string.channel_status_description))
            .setShowBadge(false)
            .build()
        val agents = NotificationChannelCompat.Builder(AGENTS, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(context.getString(R.string.channel_agents))
            .setDescription(context.getString(R.string.channel_agents_description))
            .setLightsEnabled(true)
            .setLightColor(context.getColor(R.color.gold))
            .build()
        val reminders = NotificationChannelCompat.Builder(REMINDERS, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(context.getString(R.string.channel_reminders))
            .setDescription(context.getString(R.string.channel_reminders_description))
            .setVibrationEnabled(true)
            .setLightsEnabled(true)
            .setLightColor(context.getColor(R.color.gold))
            .build()
        NotificationManagerCompat.from(context).createNotificationChannelsCompat(listOf(messages, status, agents, reminders))
    }
}
