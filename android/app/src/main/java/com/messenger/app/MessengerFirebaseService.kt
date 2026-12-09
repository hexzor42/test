package com.messenger.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class MessengerFirebaseService : FirebaseMessagingService() {

    override fun onMessageReceived(msg: RemoteMessage) {
        val title = msg.notification?.title ?: msg.data["title"] ?: "Новое сообщение"
        val body = msg.notification?.body ?: msg.data["body"] ?: ""
        val chatId = msg.data["chatId"]

        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel("messages", "Сообщения", NotificationManager.IMPORTANCE_HIGH))
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            if (chatId != null) putExtra("chatId", chatId.toIntOrNull())
        }
        val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, "messages")
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(title).setContentText(body)
            .setAutoCancel(true).setContentIntent(pi).build()
        nm.notify((chatId?.hashCode() ?: 1), n)
    }

    override fun onNewToken(token: String) {
        // токен отправится при следующем логине через PushManager.register()
    }
}
