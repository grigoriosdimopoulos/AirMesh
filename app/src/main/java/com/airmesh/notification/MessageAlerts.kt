package com.airmesh.notification

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.airmesh.MainActivity
import com.airmesh.R
import com.airmesh.data.ChatEntity
import com.airmesh.data.MessageEntity
import com.airmesh.language.Speech
import com.airmesh.service.AlertActionReceiver
import com.airmesh.ui.kit.coinPicture
import com.airmesh.ui.theme.Palette

/** A chat that is to be opened, and the account it belongs to: every account counts its chats from one. */
data class ChatLink(val account: String, val chatId: Long) {
    fun writeTo(intent: Intent): Intent = intent.putExtra(ACCOUNT, account).putExtra(CHAT, chatId)

    companion object {
        private const val ACCOUNT = "account"
        private const val CHAT = "chat"

        fun readFrom(intent: Intent): ChatLink? {
            val account = intent.getStringExtra(ACCOUNT) ?: return null
            return ChatLink(account, intent.getLongExtra(CHAT, -1)).takeIf { it.chatId >= 0 }
        }
    }
}

/** Notifications about new messages for one [account], one per chat. */
class MessageAlerts(private val context: Context, private val speech: Speech, private val account: String) {
    private val manager = NotificationManagerCompat.from(context)

    /** A [quiet] one only joins the others, without a sound and without covering the screen. */
    // Checked right here, but lint only recognises one particular way of doing so.
    @SuppressLint("MissingPermission")
    fun show(chat: ChatEntity, unread: List<MessageEntity>, previews: Boolean, quiet: Boolean) {
        if (unread.isEmpty() || !manager.areNotificationsEnabled()) return
        val sender = Person.Builder()
            .setName(chat.name)
            .setKey(shortcutOf(chat.id))
            .setIcon(IconCompat.createWithBitmap(coinPicture(context, chat.name, COIN_SIZE)))
            .build()
        introduce(chat, sender)
        val words = speech.context
        val style = NotificationCompat.MessagingStyle(
            Person.Builder().setName(words.getString(R.string.you)).build(),
        )
        unread.takeLast(MAX_LINES).forEach {
            style.addMessage(if (previews) it.text else words.getString(R.string.new_message), it.at, sender)
        }
        val public = builder(chat, unread.size)
            .setContentTitle(words.getString(R.string.app_name))
            .setContentText(words.getString(R.string.new_message))
            .build()
        val notification = builder(chat, unread.size)
            .setStyle(style)
            .setSilent(quiet)
            .setShortcutId(shortcutOf(chat.id))
            .setPublicVersion(public)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(replyAction(chat.id))
            .addAction(readAction(chat.id))
            .build()
        manager.notify(TAG, chat.id.toInt(), notification)
    }

    fun clear(chatId: Long) = manager.cancel(TAG, chatId.toInt())

    /** For a chat that does not exist any more. */
    fun forget(chatId: Long) {
        clear(chatId)
        ShortcutManagerCompat.removeLongLivedShortcuts(context, listOf(shortcutOf(chatId)))
    }

    private fun builder(chat: ChatEntity, count: Int) = NotificationCompat.Builder(context, Channels.MESSAGES)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(context.getColor(R.color.gold))
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(openChat(chat.id))
        .setNumber(count)
        .setAutoCancel(true)

    private fun chatIntent(chatId: Long) = Intent(context, MainActivity::class.java)
        // Part of the identity of a PendingIntent, unlike the extras.
        .setData(Uri.parse("airmesh:$account/chat/$chatId"))
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .let(ChatLink(account, chatId)::writeTo)

    private fun openChat(chatId: Long): PendingIntent = PendingIntent.getActivity(
        context, 0, chatIntent(chatId), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun replyAction(chatId: Long): NotificationCompat.Action {
        val label = speech.context.getString(R.string.reply)
        // Android writes the text into the intent, so this one has to be changeable.
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return NotificationCompat.Action.Builder(R.drawable.ic_notification, label, actionIntent(chatId, "reply", mutable))
            .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel(label).build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .setAllowGeneratedReplies(false)
            .build()
    }

    private fun readAction(chatId: Long) = NotificationCompat.Action.Builder(
        R.drawable.ic_notification,
        speech.context.getString(R.string.mark_read),
        actionIntent(chatId, "read", PendingIntent.FLAG_IMMUTABLE),
    )
        .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
        .setShowsUserInterface(false)
        .build()

    private fun actionIntent(chatId: Long, action: String, flag: Int): PendingIntent {
        val intent = Intent(context, AlertActionReceiver::class.java)
            .setData(Uri.parse("airmesh:$account/$action/$chatId"))
            .let(ChatLink(account, chatId)::writeTo)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or flag)
    }

    /**
     * With a shortcut to the chat Android treats the notification as a conversation, which has its
     * own place at the top and shows the coin. The chat also appears next to the icon of the app.
     */
    private fun introduce(chat: ChatEntity, sender: Person) {
        val icon = coinPicture(context, chat.name, ICON_SIZE, share = ICON_SHARE, ground = Palette.Obsidian)
        val shortcut = ShortcutInfoCompat.Builder(context, shortcutOf(chat.id))
            .setShortLabel(chat.name)
            .setIcon(IconCompat.createWithAdaptiveBitmap(icon))
            .setPerson(sender)
            .setLongLived(true)
            .setCategories(setOf("android.shortcut.conversation"))
            .setIntent(chatIntent(chat.id).setAction(Intent.ACTION_VIEW))
            .build()
        try {
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        } catch (e: RuntimeException) {
            // Some launchers do not support them. The notification is more important.
            Log.w("AirMeshAlerts", "No shortcut", e)
        }
    }

    private fun shortcutOf(chatId: Long) = "$account-$chatId"

    companion object {
        const val KEY_REPLY = "reply"
        private const val TAG = "chat"
        private const val MAX_LINES = 8
        private const val COIN_SIZE = 144

        /** Launchers cut the icon into their own shape and show about two thirds of it. */
        private const val ICON_SIZE = 216
        private const val ICON_SHARE = 0.58f

        /** When nobody is logged in, nobody should get to see whose messages have come. */
        fun forgetAll(context: Context) {
            val manager = NotificationManagerCompat.from(context)
            manager.activeNotifications.filter { it.tag == TAG }.forEach { manager.cancel(TAG, it.id) }
            val shortcuts = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_CACHED)
            ShortcutManagerCompat.removeLongLivedShortcuts(context, shortcuts.map { it.id })
            ShortcutManagerCompat.removeAllDynamicShortcuts(context)
        }
    }
}
