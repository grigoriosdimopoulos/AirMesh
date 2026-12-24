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
import com.airmesh.service.AlertActionReceiver
import com.airmesh.ui.hermes.coinPicture
import com.airmesh.ui.theme.Palette
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Notifications about new messages, one per chat. */
@Singleton
class MessageAlerts @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    init {
        Channels.create(context)
    }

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
        val style = NotificationCompat.MessagingStyle(
            Person.Builder().setName(context.getString(R.string.you)).build(),
        )
        unread.takeLast(MAX_LINES).forEach {
            style.addMessage(if (previews) it.text else context.getString(R.string.new_message), it.at, sender)
        }
        val public = builder(chat, unread.size)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.new_message))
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
        .setData(Uri.parse("airmesh:chat/$chatId"))
        .putExtra(EXTRA_CHAT, chatId)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    private fun openChat(chatId: Long): PendingIntent = PendingIntent.getActivity(
        context, 0, chatIntent(chatId), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun replyAction(chatId: Long): NotificationCompat.Action {
        val label = context.getString(R.string.reply)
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
        context.getString(R.string.mark_read),
        actionIntent(chatId, "read", PendingIntent.FLAG_IMMUTABLE),
    )
        .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
        .setShowsUserInterface(false)
        .build()

    private fun actionIntent(chatId: Long, action: String, flag: Int): PendingIntent {
        val intent = Intent(context, AlertActionReceiver::class.java)
            .setData(Uri.parse("airmesh:$action/$chatId"))
            .putExtra(EXTRA_CHAT, chatId)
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

    private fun shortcutOf(chatId: Long) = "chat-$chatId"

    companion object {
        const val EXTRA_CHAT = "chat"
        const val KEY_REPLY = "reply"
        private const val TAG = "chat"
        private const val MAX_LINES = 8
        private const val COIN_SIZE = 144

        /** Launchers cut the icon into their own shape and show about two thirds of it. */
        private const val ICON_SIZE = 216
        private const val ICON_SHARE = 0.58f
    }
}
