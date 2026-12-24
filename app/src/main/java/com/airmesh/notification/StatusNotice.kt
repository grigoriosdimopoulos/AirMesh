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
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The permanent notification that Android demands from an app that works in the background. */
@Singleton
class StatusNotice @Inject constructor(@ApplicationContext private val context: Context) {

    init {
        Channels.create(context)
    }

    fun build(peers: Int, obstacle: Obstacle?): Notification {
        val text = when (obstacle) {
            Obstacle.BLUETOOTH_OFF -> context.getString(R.string.status_bluetooth_off)
            Obstacle.LOCATION_OFF -> context.getString(R.string.status_location_off)
            Obstacle.PERMISSION -> context.getString(R.string.status_permission)
            Obstacle.UNSUPPORTED -> context.getString(R.string.status_unsupported)
            null ->
                if (peers == 0) context.getString(R.string.status_searching)
                else context.resources.getQuantityString(R.plurals.status_peers, peers, peers)
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, Channels.STATUS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.gold))
            .setContentTitle(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .build()
    }

    // Without the permission Android drops the notification, the service itself is not affected.
    @SuppressLint("MissingPermission")
    fun update(peers: Int, obstacle: Obstacle?) =
        NotificationManagerCompat.from(context).notify(ID, build(peers, obstacle))

    companion object {
        const val ID = 1
    }
}
