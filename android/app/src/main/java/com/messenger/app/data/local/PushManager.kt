package com.messenger.app.data.local

import com.google.firebase.messaging.FirebaseMessaging
import com.messenger.app.data.remote.ApiService
import kotlinx.coroutines.tasks.await

object PushManager {
    suspend fun register(api: ApiService) {
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            api.registerPush(mapOf("token" to token))
        } catch (_: Exception) { /* Firebase не настроен — ок для эмулятора без google-services.json */ }
    }
}
