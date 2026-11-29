package com.lumaris.app.core

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/// FCM token refresh — uploads the new token; notification display is
/// handled by the system for `notification` payloads.
class LumarisMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        scope.launch { PushManager.onToken(applicationContext, token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        // Data-only messages would be handled here; our payload carries a
        // `notification` block so the system tray shows it automatically.
        super.onMessageReceived(message)
    }
}
