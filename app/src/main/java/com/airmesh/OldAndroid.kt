package com.airmesh

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Android 8 tells every window when a screen reader is switched on, also a window that was closed a
 * moment before, and falls over it. Android 9 looks first. Here the fall is caught, and nothing else.
 */
internal object OldAndroid {
    private const val TAG = "AirMesh"
    private const val PLACE = "android.view.ViewRootImpl\$AccessibilityInteractionConnectionManager"
    private const val CALL = "onAccessibilityStateChanged"

    fun forgiveClosedWindows() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) return
        // From here on the main thread works inside of this, where what it throws can be looked at.
        Handler(Looper.getMainLooper()).post { keepGoing(Looper::loop) }
    }

    /** Runs [work] again whenever it ends with the one mistake that is Android's own. */
    internal fun keepGoing(work: () -> Unit) {
        while (true) {
            try {
                return work()
            } catch (e: NullPointerException) {
                if (!isClosedWindow(e)) throw e
                Log.w(TAG, "Android 8 stumbled over a window that is closed already")
            }
        }
    }

    internal fun isClosedWindow(e: Throwable): Boolean =
        e.stackTrace.firstOrNull()?.let { it.className == PLACE && it.methodName == CALL } == true
}
