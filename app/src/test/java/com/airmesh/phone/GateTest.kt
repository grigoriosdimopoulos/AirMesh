package com.airmesh.phone

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.os.Build
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What stands between the agent and the phone: a switch for each tool, and what Android asks on top of it. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class GateTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun allow(vararg permissions: String) = shadowOf(app).grantPermissions(*permissions)

    @Test
    fun `every tool that reads something of the owner has a switch`() {
        assertEquals(
            listOf(
                "calendar", "sms", "calls", "contacts", "notifications", "location", "battery", "steps", "compass", "sensors", "device", "network", "alarm", "apps",
                "chats", "notes", "lists",
                // And every tool that does something: what the agent may do is as much up to its owner as what it may read.
                "remind", "torch", "sound", "timer", "dial", "text", "message", "event", "open", "navigate",
                // And the two that tell the internet roughly where the phone is.
                "around", "outside",
            ),
            Gate.switched,
        )
        assertEquals(Gate.permissions("location"), Gate.permissions("around"))
        assertEquals(Gate.permissions("location"), Gate.permissions("outside"))
        assertEquals(Gate.switched.size, Gate.switched.toSet().size)
    }

    @Test
    fun `Android is asked only for what a tool reads`() {
        assertEquals(listOf(Manifest.permission.READ_CALENDAR), Gate.permissions("calendar"))
        assertEquals(listOf(Manifest.permission.READ_SMS), Gate.permissions("sms"))
        assertEquals(listOf(Manifest.permission.READ_CALL_LOG), Gate.permissions("calls"))
        assertEquals(listOf(Manifest.permission.READ_CONTACTS), Gate.permissions("contacts"))
        assertEquals(listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), Gate.permissions("location"))
        // Counting steps is a permission of its own since Android 10, and nothing before that.
        assertEquals(listOf(Manifest.permission.ACTIVITY_RECOGNITION), Gate.permissions("steps", Build.VERSION_CODES.Q))
        assertEquals(emptyList<String>(), Gate.permissions("steps", Build.VERSION_CODES.P))
        for (tool in listOf("notifications", "battery", "compass", "sensors", "device", "network", "alarm", "apps", "chats", "notes", "lists", "nearby", "mesh", "calculator")) {
            assertEquals(tool, emptyList<String>(), Gate.permissions(tool))
        }
        // A reminder is a notification, which takes a yes since Android 13.
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), Gate.permissions("remind", Build.VERSION_CODES.TIRAMISU))
        assertEquals(emptyList<String>(), Gate.permissions("remind", Build.VERSION_CODES.S_V2))
        // Whom to call or to write to is looked up among the contacts. The call and the message themselves are
        // left to the phone, so the app asks for neither.
        assertEquals(listOf(Manifest.permission.READ_CONTACTS), Gate.permissions("dial"))
        assertEquals(listOf(Manifest.permission.READ_CONTACTS), Gate.permissions("text"))
        for (tool in listOf("torch", "sound", "timer", "message", "event", "open", "navigate")) assertEquals(tool, emptyList<String>(), Gate.permissions(tool))
        for (unasked in listOf(Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS, Manifest.permission.WRITE_CALENDAR, Manifest.permission.CAMERA)) {
            assertFalse(unasked, unasked in app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions!!)
        }
        assertEquals(listOf("notifications"), Gate.switched.filter(Gate::special))
        // Everything that is asked for is also written in the manifest, or Android would never give it.
        val declared = app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions!!.toSet()
        for (tool in Gate.switched) for (permission in Gate.permissions(tool, Build.VERSION_CODES.UPSIDE_DOWN_CAKE)) assertTrue("$tool: $permission", permission in declared)
    }

    @Test
    fun `a tool may read once Android says so`() {
        for (tool in listOf("calendar", "sms", "calls", "contacts", "location", "around", "outside", "steps", "notifications")) assertFalse(tool, Gate.granted(app, tool))
        // What Android has no question for is up to the switch alone.
        for (tool in listOf("battery", "compass", "sensors", "device", "network", "alarm", "apps", "chats", "notes", "lists")) assertTrue(tool, Gate.granted(app, tool))
        for (tool in listOf("torch", "sound", "timer", "message", "event", "open", "navigate")) assertTrue(tool, Gate.granted(app, tool))
        for (tool in listOf("remind", "dial", "text")) assertFalse(tool, Gate.granted(app, tool))

        allow(Manifest.permission.READ_CALENDAR, Manifest.permission.READ_CALL_LOG)
        assertTrue(Gate.granted(app, "calendar"))
        assertTrue(Gate.granted(app, "calls"))
        assertFalse(Gate.granted(app, "sms"))
        assertFalse(Gate.granted(app, "contacts"))
        assertEquals(setOf("calendar", "battery"), Gate.open(app, setOf("calendar", "sms", "battery")))

        // Roughly where the phone is, is enough for the tool that says where it is.
        allow(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertTrue(Gate.granted(app, "location"))
        // And for the two that ask the internet about there: they send less than that anyway.
        assertTrue(Gate.granted(app, "around"))
        assertTrue(Gate.granted(app, "outside"))
        allow(Manifest.permission.ACTIVITY_RECOGNITION)
        assertTrue(Gate.granted(app, "steps"))

        allow(Manifest.permission.READ_CONTACTS, Manifest.permission.POST_NOTIFICATIONS)
        for (tool in listOf("remind", "dial", "text", "contacts")) assertTrue(tool, Gate.granted(app, tool))
    }

    @Test
    fun `the notifications take a page of the settings`() {
        assertTrue(Gate.built(app, "notifications"))
        assertFalse(NoticeListener.allowed(app))
        assertNull(NoticeListener.now(app))
        val page = NoticeListener.settings(app)
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, page.action)
        assertEquals(ComponentName(app, NoticeListener::class.java).flattenToString(), page.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME))

        // What Android writes down when the owner switches the app on there.
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", "com.other/.Listener:" + ComponentName(app, NoticeListener::class.java).flattenToString())
        assertTrue(NoticeListener.allowed(app))
        assertTrue(Gate.granted(app, "notifications"))
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", "com.other/.Listener")
        assertFalse(Gate.granted(app, "notifications"))
        // Another service of an app with a name that begins the same is somebody else.
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", "${app.packageName}.more/${NoticeListener::class.java.name}")
        assertFalse(Gate.granted(app, "notifications"))
        Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", "")
        assertFalse(Gate.granted(app, "notifications"))
    }

    /** The copy of the app that every test runs is the one with everything in it. */
    @Test
    fun `this copy of the app says what it reads`() {
        assertTrue(Gate.built(app, "sms"))
        assertTrue(Gate.built(app, "notifications"))
        assertTrue(Gate.built(app, "calendar"))
        val service = app.packageManager.getServiceInfo(ComponentName(app, NoticeListener::class.java), 0)
        assertNotNull(service)
        assertEquals(Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE, service.permission)
    }

    @Test
    fun `the switches are kept as words`() {
        assertEquals("", Gate.write(emptySet()))
        assertEquals("calendar battery notes", Gate.write(setOf("notes", "battery", "calendar")))
        assertEquals(setOf("notes", "remind", "navigate"), Gate.read(Gate.write(setOf("navigate", "remind", "notes"))))
        assertEquals(setOf("calendar", "battery", "notes"), Gate.read("calendar battery notes"))
        // What is no switch is none, wherever it comes from.
        assertEquals("battery", Gate.write(setOf("battery", "weather", "nearby")))
        assertEquals(setOf("battery"), Gate.read("battery  weather calculator"))
        assertEquals(emptySet<String>(), Gate.read(""))
    }
}
