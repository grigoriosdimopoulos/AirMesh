package com.airmesh.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.airmesh.mesh.Sessions
import com.airmesh.notification.ChatLink
import com.airmesh.notification.MessageAlerts
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Handles the buttons of a message notification. */
@AndroidEntryPoint
class AlertActionReceiver : BroadcastReceiver() {

    @Inject lateinit var sessions: Sessions
    @Inject lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val link = ChatLink.readFrom(intent) ?: return
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(MessageAlerts.KEY_REPLY)
        val pending = goAsync()
        scope.launch {
            try {
                val session = sessions.await() ?: return@launch
                val chatId = session.chatOf(link) ?: return@launch
                if (reply != null) session.messenger.send(chatId, reply.toString())
                session.messenger.markRead(chatId)
            } finally {
                pending.finish()
            }
        }
    }
}
