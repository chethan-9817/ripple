package com.example.ripple.notification

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.ripple.MainActivity
import com.example.ripple.R
import com.example.ripple.domain.NotificationPoster

const val EXTRA_CONVERSATION_ID = "com.example.ripple.CONVERSATION_ID"

class AndroidNotificationPoster(private val context: Context) : NotificationPoster {
    private val manager = NotificationManagerCompat.from(context)

    init {
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(context.getString(R.string.messages_channel))
                .build(),
        )
    }

    override fun show(conversationId: String, title: String, text: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val body = text ?: context.getString(R.string.new_message)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (text == null) context.getString(R.string.app_name) else title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            // The lock screen follows the phone's own privacy setting.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openChat(conversationId))
            .setAutoCancel(true)
            .build()
        // The conversation ID is the tag, so each chat has one notification.
        manager.notify(conversationId, NOTIFICATION_ID, notification)
    }

    override fun cancel(conversationId: String) = manager.cancel(conversationId, NOTIFICATION_ID)

    override fun cancelAll() = manager.cancelAll()

    private fun openChat(conversationId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_CONVERSATION_ID, conversationId)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            conversationId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private companion object {
        const val CHANNEL_ID = "messages"
        const val NOTIFICATION_ID = 1
    }
}
