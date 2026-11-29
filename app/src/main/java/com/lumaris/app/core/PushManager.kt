package com.lumaris.app.core

import android.content.Context
import android.os.Build
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/// FCM token bridge — mirrors PushManager.swift.
/// The token is uploaded to /api/devices once a session exists; the hourly
/// cron then pushes new-grade alerts through FCM HTTP v1.
object PushManager {
    private const val PREFS = "lumaris_push"
    private const val KEY_TOKEN = "fcm_token"
    private const val KEY_UPLOADED = "fcm_uploaded"

    /// Call once per authenticated appearance: fetches the FCM token and
    /// uploads it. The POST_NOTIFICATIONS runtime permission is requested
    /// by the UI layer before calling this.
    suspend fun sync(context: Context, api: ApiClient) {
        val token = try {
            FirebaseMessaging.getInstance().token.await()
        } catch (e: Exception) {
            null
        } ?: return
        upload(context, api, token)
    }

    /// Called by LumarisMessagingService.onNewToken.
    suspend fun onToken(context: Context, token: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_TOKEN, token).putBoolean(KEY_UPLOADED, false).apply()
        // Session may not exist yet — sync() retries on next login.
    }

    private suspend fun upload(context: Context, api: ApiClient, token: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_UPLOADED, false) && prefs.getString(KEY_TOKEN, null) == token) return
        val version = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (e: Exception) { null }
        try {
            api.call(
                "api/devices",
                body = buildJsonObject {
                    put("action", "register")
                    put("platform", "android")
                    put("token", token)
                    put("app_version", version ?: "")
                    put("device_name", "${Build.MANUFACTURER} ${Build.MODEL}")
                },
            )
            prefs.edit().putString(KEY_TOKEN, token).putBoolean(KEY_UPLOADED, true).apply()
        } catch (e: Exception) {
            // Offline / not logged in — retried on next sync().
        }
    }

}
