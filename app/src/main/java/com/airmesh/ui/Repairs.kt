package com.airmesh.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import com.airmesh.bluetooth.Obstacle
import com.airmesh.bluetooth.RadioEnvironment

/** Everything Android has to be asked for. */
class Repairs(
    /** True when Android refuses to ask for the Bluetooth permission again. */
    val denied: Boolean,
    /** Asks for all of it, one question after the other. */
    val askEverything: () -> Unit,
    val fix: (Obstacle) -> Unit,
    val askNotifications: () -> Unit,
    val askBattery: () -> Unit,
    val openAppSettings: () -> Unit,
)

/** [onChange] is called whenever the user may have allowed something. */
@Composable
fun rememberRepairs(onChange: () -> Unit): Repairs {
    val context = LocalContext.current
    val changed by rememberUpdatedState(onChange)
    var denied by remember { mutableStateOf(false) }
    // Whether Android would have explained itself before the question, see below.
    var couldExplain by remember { mutableStateOf(false) }
    var openAfterwards by remember { mutableStateOf<(() -> Unit)?>(null) }
    var batteryNext by remember { mutableStateOf(false) }

    val screen = rememberLauncherForActivityResult(StartActivityForResult()) { changed() }
    // Some phones lack one or the other of these screens.
    fun open(intent: Intent, otherwise: () -> Unit = { screen.launch(appSettings(context)) }) = try {
        screen.launch(intent)
    } catch (_: ActivityNotFoundException) {
        otherwise()
    }

    val permissions = rememberLauncherForActivityResult(RequestMultiplePermissions()) { answers ->
        // Without a reason to explain before and after the question, Android did not even ask.
        val missing = answers.filterValues { !it }.keys
        val refused = missing.isNotEmpty() && !couldExplain && missing.none { canExplain(context, it) }
        if (refused) openAfterwards?.invoke()
        denied = refused && !RadioEnvironment.hasPermissions(context)
        openAfterwards = null
        val askBattery = batteryNext && RadioEnvironment.hasPermissions(context) && !isUnlimited(context)
        batteryNext = false
        if (askBattery) open(batteryRequest(context), otherwise = changed) else changed()
    }
    fun ask(wanted: List<String>, otherwise: (() -> Unit)?) {
        couldExplain = wanted.any { canExplain(context, it) }
        openAfterwards = otherwise
        permissions.launch(wanted.toTypedArray())
    }

    fun askPermissions(otherwise: (() -> Unit)?) = ask(RadioEnvironment.permissions, otherwise)

    return Repairs(
        denied = denied,
        askEverything = {
            batteryNext = true
            ask(RadioEnvironment.permissions + notificationPermission, null)
        },
        fix = { obstacle ->
            when (obstacle) {
                Obstacle.PERMISSION -> askPermissions { open(appSettings(context)) }
                Obstacle.BLUETOOTH_OFF -> open(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                Obstacle.LOCATION_OFF -> open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                Obstacle.UNSUPPORTED -> Unit
            }
        },
        askNotifications = {
            val settings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            if (notificationPermission.isEmpty()) open(settings) else ask(notificationPermission) { open(settings) }
        },
        askBattery = { open(batteryRequest(context)) },
        openAppSettings = { open(appSettings(context)) },
    )
}

private val notificationPermission: List<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()

private fun canExplain(context: Context, permission: String): Boolean {
    val activity = context.findActivity() ?: return false
    return ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun appSettings(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

// Allowed for apps that keep a connection to other devices and cannot be woken by a push message.
@SuppressLint("BatteryLife")
private fun batteryRequest(context: Context) =
    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))

/** Whether Android leaves the app alone in the background. */
fun isUnlimited(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

fun canNotify(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()
