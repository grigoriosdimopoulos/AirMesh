package com.airmesh.notification

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.IconCompat
import com.airmesh.MainActivity
import com.airmesh.R
import com.airmesh.data.ChatEntity
import com.airmesh.data.MessageEntity
import com.airmesh.service.AlertActionReceiver
import com.airmesh.ui.hermes.initialOf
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

    // Checked right here, but lint only recognises one particular way of doing so.
    @SuppressLint("MissingPermission")
    fun show(chat: ChatEntity, unread: List<MessageEntity>, previews: Boolean) {
        if (unread.isEmpty() || !manager.areNotificationsEnabled()) return
        val sender = Person.Builder()
            .setName(chat.name)
            .setKey(chat.id.toString())
            .setIcon(IconCompat.createWithBitmap(coin(chat.name)))
            .build()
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
            .setPublicVersion(public)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(replyAction(chat.id))
            .addAction(readAction(chat.id))
            .build()
        manager.notify(TAG, chat.id.toInt(), notification)
    }

    fun clear(chatId: Long) = manager.cancel(TAG, chatId.toInt())

    private fun builder(chat: ChatEntity, count: Int) = NotificationCompat.Builder(context, Channels.MESSAGES)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(context.getColor(R.color.gold))
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setContentIntent(openChat(chat.id))
        .setNumber(count)
        .setAutoCancel(true)

    private fun openChat(chatId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            // Part of the identity of a PendingIntent, unlike the extras.
            .setData(Uri.parse("airmesh:chat/$chatId"))
            .putExtra(EXTRA_CHAT, chatId)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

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

    /** The golden coin that stands for a person everywhere in the app. */
    private fun coin(name: String): Bitmap {
        val size = COIN_SIZE
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, size.toFloat(), size.toFloat(),
            intArrayOf(0xFFF8DE97.toInt(), 0xFFDDAB4E.toInt(), 0xFFA37226.toInt()), null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.shader = null
        paint.color = 0xFF1E1408.toInt()
        paint.typeface = ResourcesCompat.getFont(context, R.font.display_semibold)
        paint.textSize = size * 0.5f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(initialOf(name), size / 2f, size / 2f - (paint.ascent() + paint.descent()) / 2, paint)
        return bitmap
    }

    companion object {
        const val EXTRA_CHAT = "chat"
        const val KEY_REPLY = "reply"
        private const val TAG = "chat"
        private const val MAX_LINES = 8
        private const val COIN_SIZE = 128
    }
}
