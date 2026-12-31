package com.airmesh.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * What stands between the agent and the phone of its owner: for each tool that reads something of
 * theirs, a switch that is off until they turn it on, and whatever Android asks them on top of that.
 */
object Gate {
    /** The tools that the owner switches on one by one, by what the agents call them, in the order in which they are shown. */
    val switched: List<String> = listOf(
        "calendar", "sms", "calls", "contacts", "notifications", "location", "battery", "steps", "compass", "sensors", "device", "network", "alarm", "apps",
        "chats", "notes", "lists",
        // Those that do something: on the phone itself, or made ready for the owner to set going with a tap.
        "remind", "torch", "sound", "timer", "dial", "text", "message", "event", "open", "navigate",
        // The two that tell the internet where the phone is: to a hundred metres or so, to see what is around it, and to
        // a kilometre or so, for the weather there.
        "around", "outside",
    )

    /** What Android wants granted before the tool of this name may read, on the version that this phone has. */
    fun permissions(tool: String, sdk: Int = Build.VERSION.SDK_INT): List<String> = when (tool) {
        "calendar" -> listOf(Manifest.permission.READ_CALENDAR)
        "sms" -> listOf(Manifest.permission.READ_SMS)
        "calls" -> listOf(Manifest.permission.READ_CALL_LOG)
        "contacts" -> listOf(Manifest.permission.READ_CONTACTS)
        // Whichever of the two the owner gives: roughly where the phone is, is an answer as well.
        "location", "around", "outside" -> listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        "steps" -> if (sdk >= Build.VERSION_CODES.Q) listOf(Manifest.permission.ACTIVITY_RECOGNITION) else emptyList()
        // A reminder is a notification, which Android 13 and later show only to whoever has said yes.
        "remind" -> if (sdk >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
        // Whom to call or to write to is looked up by name among the contacts.
        "dial", "text" -> listOf(Manifest.permission.READ_CONTACTS)
        else -> emptyList()
    }

    /** Whether the tool takes a page of the settings, which no app can open a question for. */
    fun special(tool: String): Boolean = tool == "notifications"

    /**
     * Whether this copy of the app has the tool of this name at all. Phones refuse to install an app from
     * outside their store that says it reads text messages or notifications, so the app is also built without
     * the two, see the build file. What is not said there, Android never gives.
     */
    fun built(context: Context, tool: String): Boolean = when (tool) {
        "sms" -> Manifest.permission.READ_SMS in asked(context)
        "notifications" -> NoticeListener.built(context)
        else -> true
    }

    @Volatile private var asked: Set<String>? = null

    /** What the app says it may ask for. */
    private fun asked(context: Context): Set<String> = asked ?: try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
    } catch (e: PackageManager.NameNotFoundException) {
        emptySet()
    }.also { asked = it }

    /** Whether the phone lets the app look, for the tool of this name. */
    fun granted(context: Context, tool: String): Boolean = when (tool) {
        "notifications" -> NoticeListener.allowed(context)
        "location", "around", "outside" -> permissions(tool).any { has(context, it) }
        else -> permissions(tool).all { has(context, it) }
    }

    /** The tools among [on] that may read right now. One that Android has closed again stays switched on, and says so. */
    fun open(context: Context, on: Set<String>): Set<String> = on.filterTo(HashSet()) { granted(context, it) }

    fun has(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** How the switches are kept: the names with a space between them. */
    fun write(on: Set<String>): String = switched.filter { it in on }.joinToString(" ")

    fun read(kept: String): Set<String> = kept.split(' ').filterTo(LinkedHashSet()) { it in switched }
}
