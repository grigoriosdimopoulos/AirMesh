package com.airmesh.phone

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.airmesh.tools.Notice
import com.airmesh.tools.Notices
import java.time.Instant

/**
 * Android hands the notifications of other apps to this service, once the owner of the phone has said
 * so on a page of the settings that only they can open.
 *
 * Nothing is kept here and nothing is watched: what is at the top of the screen is looked at when the
 * agent is asked about it by its owner, and at no other time.
 */
class NoticeListener : NotificationListenerService() {
    override fun onListenerConnected() {
        connected = this
    }

    override fun onListenerDisconnected() {
        if (connected === this) connected = null
    }

    override fun onDestroy() {
        if (connected === this) connected = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AirMeshNotices"

        /** How long to wait for Android to bring the service back, for an owner who has just said yes. */
        private const val WAIT_MS = 1_500L

        /** Not asked for again so soon after it did not come: every task asks, and none of them should wait for nothing. */
        private const val AGAIN_MS = 30_000L

        @Volatile private var connected: NoticeListener? = null
        @Volatile private var gaveUpAt = -AGAIN_MS

        /**
         * Whether the owner has let this app see notifications: Android keeps a list of those who may, which
         * every app can read. Asked anew every time, since the owner changes it behind the back of the app.
         */
        fun allowed(context: Context): Boolean {
            if (!built(context)) return false
            val listed = try {
                Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            } catch (e: RuntimeException) {
                null
            }
            val own = component(context)
            return listed.orEmpty().split(':').any { ComponentName.unflattenFromString(it) == own }
        }

        fun component(context: Context) = ComponentName(context, NoticeListener::class.java)

        /** Whether this copy of the app tells Android of the service at all, see [Gate.built]. */
        fun built(context: Context): Boolean = try {
            context.packageManager.getServiceInfo(component(context), 0)
            true
        } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
            false
        }

        /** What the phone shows of notifications right now, or null where it does not let the app look. */
        fun now(context: Context): List<Notice>? {
            if (!allowed(context)) return null
            val service = connected ?: run {
                // Allowed and not there: after an update of the app, say. Android brings it back when asked,
                // on the thread that draws the screen, which is therefore never the one to wait for it.
                val began = SystemClock.elapsedRealtime()
                if (onMainThread() || began - gaveUpAt < AGAIN_MS) return null
                try {
                    requestRebind(component(context))
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Android would not bring the listener back", e)
                }
                while (connected == null && SystemClock.elapsedRealtime() < began + WAIT_MS) Thread.sleep(50)
                if (connected == null) gaveUpAt = SystemClock.elapsedRealtime()
                connected
            } ?: return null
            val shown = try {
                service.activeNotifications.orEmpty()
            } catch (e: RuntimeException) {
                // The owner took it back at this very moment.
                return null
            }
            val packages = context.packageManager
            return shown.filter { it.packageName != context.packageName && told(it, shown) }.mapNotNull { posted ->
                val extras = posted.notification.extras
                val title = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString() ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
                if (title.isBlank() && text.isBlank()) return@mapNotNull null
                val app = try {
                    packages.getApplicationLabel(packages.getApplicationInfo(posted.packageName, 0)).toString()
                } catch (e: Exception) {
                    // An app that Android does not let this one see: the last word of its name is the best there is.
                    posted.packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                }
                Notice(app, title.trim(), text.trim(), Instant.ofEpochMilli(posted.postTime))
            }
        }

        /**
         * Whether a notification tells its owner something. Not what only says that music plays or that an app runs,
         * and not the line that stands for several others which are in the list themselves.
         */
        private fun told(posted: StatusBarNotification, all: Array<out StatusBarNotification>): Boolean {
            if (posted.isOngoing) return false
            val summary = posted.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
            return !summary || all.none { it !== posted && it.packageName == posted.packageName && it.groupKey == posted.groupKey }
        }

        /** The page of the settings where the owner lets the app see notifications: its own line there, where Android has one. */
        fun settings(context: Context): android.content.Intent =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(context).flattenToString())
            } else {
                android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
    }
}

/** The notifications, for a tool that asks. */
class AndroidNotices(private val context: Context) : Notices {
    override fun now(): List<Notice>? = NoticeListener.now(context)
}
