package com.airmesh

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.airmesh.bluetooth.MeshRadio
import com.airmesh.notification.MessageAlerts
import com.airmesh.ui.AirMeshRoot
import com.airmesh.ui.model.AppViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var radio: MeshRadio
    private val app: AppViewModel by viewModels()

    /** The chat of the notification that was tapped, until it has been opened. */
    private var chatToOpen by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // After a rotation the intent is still the old one.
        if (savedInstanceState == null) readChat(intent)
        setContent { AirMeshRoot(chatToOpen, onChatOpened = { chatToOpen = null }, app) }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val used = super.dispatchTouchEvent(event)
        Log.v("AirMesh", "used $used raw ${event.rawX} ${event.rawY} $event")
        return used
    }

    override fun onStart() {
        super.onStart()
        radio.appVisible.value = true
        app.refresh()
    }

    override fun onStop() {
        radio.appVisible.value = false
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readChat(intent)
    }

    private fun readChat(intent: Intent) {
        chatToOpen = intent.getLongExtra(MessageAlerts.EXTRA_CHAT, -1).takeIf { it >= 0 }
    }
}
