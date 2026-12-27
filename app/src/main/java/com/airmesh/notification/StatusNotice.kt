package com.airmesh.notification

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.airmesh.MainActivity
import com.airmesh.R
import com.airmesh.bluetooth.Obstacle
import com.airmesh.language.Speech
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** What the app has to say about itself, above all the permanent notification that Android demands. */
@Singleton
class StatusNotice @Inject constructor(
    @ApplicationContext private val context: Context, private val speech: Speech,
) {
    fun build(peers: Int, obstacle: Obstacle?): Notification {
        val words = speech.context
        val text = when (obstacle) {
            Obstacle.BLUETOOTH_OFF -> words.getString(R.string.status_bluetooth_off)
            Obstacle.LOCATION_OFF -> words.getString(R.string.status_location_off)
            Obstacle.PERMISSION -> words.getString(R.string.status_permission)
            Obstacle.UNSUPPORTED -> words.getString(R.string.status_unsupported)
            null ->
                if (peers == 0) words.getString(R.string.status_searching)
                else words.resources.getQuantityString(R.plurals.status_peers, peers, peers)
        }
        return builder(Channels.STATUS, text)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .build()
    }

    fun update(peers: Int, obstacle: Obstacle?) = show(build(peers, obstacle))

    /** For users from the time before passwords. */
    fun askForPassword() {
        val words = speech.context
        val text = words.getString(R.string.status_password_text)
        show(
            builder(Channels.MESSAGES, words.getString(R.string.status_password))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun builder(channel: String, title: String): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.gold))
            .setContentTitle(title)
            .setContentIntent(open)
    }

    // Without the permission Android drops the notification, the service itself is not affected.
    @SuppressLint("MissingPermission")
    private fun show(notification: Notification) = NotificationManagerCompat.from(context).notify(ID, notification)

    companion object {
        const val ID = 1
    }
}
