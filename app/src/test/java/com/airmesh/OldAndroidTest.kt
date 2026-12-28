package com.airmesh

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** One mistake of Android 8 is forgiven. Every other one still ends the app, so that it gets noticed. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class OldAndroidTest {
    /** The way it looks on a phone with Android 8.0. */
    private fun closedWindow() = NullPointerException(
        "Attempt to invoke virtual method 'void android.view.View.sendAccessibilityEvent(int)' on a null object reference",
    ).apply {
        stackTrace = arrayOf(
            StackTraceElement(
                "android.view.ViewRootImpl\$AccessibilityInteractionConnectionManager", "onAccessibilityStateChanged", "ViewRootImpl.java", 7691,
            ),
            StackTraceElement("android.view.accessibility.AccessibilityManager", "lambda\$-android_view_accessibility_AccessibilityManager_36358", "AccessibilityManager.java", 1008),
            StackTraceElement("android.os.Handler", "handleCallback", "Handler.java", 789),
            StackTraceElement("android.os.Looper", "loop", "Looper.java", 164),
        )
    }

    @Test
    fun `the work goes on after a closed window`() {
        var rounds = 0
        OldAndroid.keepGoing {
            rounds++
            if (rounds < 3) throw closedWindow()
        }
        assertEquals(3, rounds)
    }

    @Test
    fun `anything else is passed on`() {
        val own = NullPointerException("a mistake of the app")
        val elsewhere = closedWindow().apply { stackTrace = stackTrace.drop(1).toTypedArray() }
        for (mistake in listOf(own, elsewhere, IllegalStateException())) {
            assertFalse(OldAndroid.isClosedWindow(mistake))
            try {
                OldAndroid.keepGoing { throw mistake }
                fail("It went on after $mistake")
            } catch (e: RuntimeException) {
                assertSame(mistake, e)
            }
        }
        assertTrue(OldAndroid.isClosedWindow(closedWindow()))
    }
}
