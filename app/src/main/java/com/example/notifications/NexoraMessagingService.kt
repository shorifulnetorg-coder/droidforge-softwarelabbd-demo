package com.example.notifications

import android.util.Log
import com.example.data.firebase.NexoraRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NexoraMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("NexoraFCM", "FCM token refreshed")
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { NexoraRepository(applicationContext).saveFcmToken(token) }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val type = message.data["type"] ?: "MESSAGE"
        if (type == "CALL") {
            val callId = message.data["callId"] ?: return
            val callerName = message.data["callerName"] ?: "Nexora User"
            val isVideo = message.data["callType"] == "VIDEO"
            NotificationHelper.showIncomingCallNotification(applicationContext, callId, callerName, isVideo)
        } else {
            val chatId = message.data["chatId"] ?: "general"
            val title = message.notification?.title ?: message.data["title"] ?: "Nexora Connect"
            val body = message.notification?.body ?: message.data["body"] ?: "New message"
            NotificationHelper.showMessageNotification(applicationContext, title, body, chatId)
        }
    }
}
