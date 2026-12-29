package com.lumaris.app.core

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Base64
import java.util.concurrent.TimeUnit

private val Context.sessionStore by preferencesDataStore(name = "lumaris_session")

/// Session state — mirrors AuthManager.swift: JWT (1h) + one-time refresh
/// token (30 days, single-use rotating) renewed via /api/auth/exchange.
class AuthManager(private val context: Context) {

    data class Session(
        val username: String,
        val jwt: String,
        val oneTimeToken: String,
        val jwtExp: Long,
        val role: String = "student",
    ) {
        val isParent: Boolean get() = role == "parent"
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private object Keys {
        val username = stringPreferencesKey("username")
        val jwt = stringPreferencesKey("jwt")
        val oneTimeToken = stringPreferencesKey("one_time_token")
        val jwtExp = longPreferencesKey("jwt_exp")
    }

    val sessionFlow = context.sessionStore.data.map { p ->
        val u = p[Keys.username]
        val j = p[Keys.jwt]
        val ott = p[Keys.oneTimeToken]
        val exp = p[Keys.jwtExp] ?: 0L
        if (u != null && j != null && ott != null) Session(u, j, ott, exp, roleFromJWT(j)) else null
    }

    suspend fun session(): Session? = sessionFlow.first()

    fun baseUrl(username: String) = Config.mainWorkerBase(username)

    // MARK: - Login (authentication-client-worker)

    /// POST /api/login — worker never responds on failure → timeout = bad credentials.
    suspend fun login(username: String, password: String) {
        val url = "${Config.authWorkerBase(username)}/api/login"
        val payload = """{"username":${jsonStr(username)},"password":${jsonStr(password)},"appKey":"${Config.appLoginKey}"}"""
        val req = Request.Builder().url(url)
            .post(payload.toRequestBody(JSON)).build()
        val resp = try {
            http.newCall(req).execute()
        } catch (e: Exception) {
            throw AuthError.BadCredentials
        }
        if (!resp.isSuccessful) throw AuthError.BadCredentials
        val body = resp.body?.string() ?: throw AuthError.BadCredentials
        val obj = try { json.parseToJsonElement(body).jsonObject } catch (e: Exception) { throw AuthError.BadCredentials }
        val jwt = obj["jwt"]?.jsonPrimitive?.contentOrNull
        val ott = obj["oneTimeToken"]?.jsonPrimitive?.contentOrNull
        if (jwt == null || ott == null) throw AuthError.BadCredentials

        persist(Session(username, jwt, ott, jwtExpFrom(jwt), roleFromJWT(jwt)))
        exchange() // fresh JWT + rotated one-time token
    }

    // MARK: - Exchange / renewal

    /// POST /api/auth/exchange {username, oneTimeToken} → fresh JWT.
    suspend fun exchange(): Boolean {
        val s = session() ?: return false
        val url = "${Config.mainWorkerBase(s.username)}/api/auth/exchange"
        val payload = """{"username":${jsonStr(s.username)},"oneTimeToken":${jsonStr(s.oneTimeToken)}}"""
        val req = Request.Builder().url(url)
            .post(payload.toRequestBody(JSON)).build()
        val resp = try { http.newCall(req).execute() } catch (e: Exception) { return false }
        if (!resp.isSuccessful) return false
        val body = resp.body?.string() ?: return false
        val obj = try { json.parseToJsonElement(body).jsonObject } catch (e: Exception) { return false }
        val valid = obj["valid"]?.jsonPrimitive?.contentOrNull == "true"
        val newJwt = obj["jwt"]?.jsonPrimitive?.contentOrNull
        val newOtt = obj["oneTimeToken"]?.jsonPrimitive?.contentOrNull
        if (!valid || newJwt == null || newOtt == null) return false
        persist(Session(s.username, newJwt, newOtt, jwtExpFrom(newJwt), roleFromJWT(newJwt)))
        return true
    }

    suspend fun signOut() {
        context.sessionStore.edit { it.clear() }
    }

    private suspend fun persist(s: Session) {
        context.sessionStore.edit { p ->
            p[Keys.username] = s.username
            p[Keys.jwt] = s.jwt
            p[Keys.oneTimeToken] = s.oneTimeToken
            p[Keys.jwtExp] = s.jwtExp
        }
    }

    private fun jwtExpFrom(jwt: String): Long {
        return try {
            val parts = jwt.split(".")
            if (parts.size >= 2) {
                val payload = String(Base64.getUrlDecoder().decode(parts[1]))
                val obj = json.parseToJsonElement(payload).jsonObject
                val exp = obj["exp"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                if (exp != null) (exp * 1000).toLong() else System.currentTimeMillis() + 3600_000
            } else System.currentTimeMillis() + 3600_000
        } catch (e: Exception) {
            System.currentTimeMillis() + 3600_000
        }
    }

    private fun roleFromJWT(jwt: String): String {
        return try {
            val parts = jwt.split(".")
            if (parts.size < 2) return "student"
            val payload = String(Base64.getUrlDecoder().decode(parts[1]))
            val role = json.parseToJsonElement(payload).jsonObject["role"]?.jsonPrimitive?.contentOrNull
            if (role == "parent") "parent" else "student"
        } catch (_: Exception) { "student" }
    }

    fun isJwtValid(s: Session): Boolean = s.jwt.isNotEmpty() && s.jwtExp > System.currentTimeMillis() + 30_000

    class AuthError : Exception() {
        object BadCredentials : AuthError()
    }

    companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        fun jsonStr(s: String): String = buildString {
            append('"')
            for (c in s) when (c) {
                '"' -> append("\\\""); '\\' -> append("\\\\")
                '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
                else -> append(c)
            }
            append('"')
        }
    }
}
