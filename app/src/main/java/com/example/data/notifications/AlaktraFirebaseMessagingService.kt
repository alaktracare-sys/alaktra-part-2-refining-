package com.example.data.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class AlaktraFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        AppNotificationManager(applicationContext).onFcmTokenRefreshed(token)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val data = remoteMessage.data
        val title = data["title"] ?: remoteMessage.notification?.title ?: "Alaktra"
        val message = data["message"] ?: remoteMessage.notification?.body ?: ""
        val notificationId = data["notification_id"]?.toIntOrNull() ?: 0

        if (title.isBlank() && message.isBlank()) return

        AppNotificationManager(applicationContext).handleIncomingPush(
            notificationId = notificationId,
            title = title,
            message = message
        )
    }
}
