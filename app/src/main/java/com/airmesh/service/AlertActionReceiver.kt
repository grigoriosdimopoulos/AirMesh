package com.airmesh.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.airmesh.mesh.Messenger
import com.airmesh.notification.MessageAlerts
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Handles the buttons of a message notification. */
@AndroidEntryPoint
class AlertActionReceiver : BroadcastReceiver() {

    @Inject lateinit var messenger: Messenger
    @Inject lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val chatId = intent.getLongExtra(MessageAlerts.EXTRA_CHAT, -1)
        if (chatId < 0) return
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(MessageAlerts.KEY_REPLY)
        val pending = goAsync()
        scope.launch {
            try {
                if (reply != null) messenger.send(chatId, reply.toString())
                messenger.markRead(chatId)
            } finally {
                pending.finish()
            }
        }
    }
}
