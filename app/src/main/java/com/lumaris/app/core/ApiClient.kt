package com.lumaris.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/// Authenticated API client — mirrors APIClient.swift:
/// Bearer JWT, one silent renewal on 401, {resp} envelope unwrapped.
class ApiClient(private val auth: AuthManager, private val cacheDir: java.io.File? = null) {

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    sealed class APIError(msg: String) : Exception(msg) {
        object NotAuthenticated : APIError("Session expirée — reconnectez-vous.")
        class Http(code: Int, msg: String) : APIError("Erreur $code : $msg")
        class Worker(msg: String) : APIError(msg)
        object BadResponse : APIError("Réponse invalide du serveur.")
    }

    // MARK: - Core request

    /// Returns the decoded `resp` payload (the worker wraps everything in {resp}).
    suspend fun call(
        path: String,
        method: String = "POST",
        body: JsonObject? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): JsonElement? = withContext(Dispatchers.IO) {
        val session = auth.session() ?: throw APIError.NotAuthenticated
        val base = Config.mainWorkerBase(session.username)
        var token = session.jwt

        fun buildRequest(t: String): Request {
            val rb = Request.Builder()
                .url("$base/$path")
                .header("Authorization", "Bearer $t")
                .header("Accept", "application/json")
            extraHeaders.forEach { (k, v) -> rb.header(k, v) }
            when (method) {
                "GET", "HEAD" -> rb.method(method, null)
                else -> {
                    rb.header("Content-Type", "application/json")
                    rb.method(method, (body?.toString() ?: "{}").toRequestBody(JSON_MEDIA))
                }
            }
            return rb.build()
        }

        var resp = http.newCall(buildRequest(token)).execute()
        if (resp.code == 401) {
            resp.close()
            if (!auth.exchange()) throw APIError.NotAuthenticated
            token = auth.session()?.jwt ?: token
            resp = http.newCall(buildRequest(token)).execute()
        }

        val text = resp.use { it.body?.string() ?: "" }
        val code = resp.code
        val parsed = try { json.parseToJsonElement(text) } catch (e: Exception) { null }
        if (code >= 400) {
            val err = (parsed as? JsonObject)?.get("error")?.jsonPrimitive?.contentOrNull ?: ""
            throw APIError.Http(code, err)
        }
        val root = parsed as? JsonObject ?: throw APIError.BadResponse
        val respEl = root["resp"] ?: return@withContext parsed
        // Worker-level error inside resp
        val err = (respEl as? JsonObject)?.get("error")?.jsonPrimitive?.contentOrNull
        if (!err.isNullOrEmpty()) throw APIError.Worker(err)
        respEl
    }

    // MARK: - Typed helpers (mirror APIClient.swift)

    suspend fun tasks(action: String, payload: JsonObject = JsonObject(emptyMap())): JsonObject =
        (call("api/tasks/$action", body = payload) as? JsonObject) ?: JsonObject(emptyMap())

    suspend fun subjects(action: String, payload: JsonObject = JsonObject(emptyMap())): JsonObject =
        (call("api/subjects/$action", body = payload) as? JsonObject) ?: JsonObject(emptyMap())

    /// GET /api/ed/<sub> — reads sanitized account mirrors; filter selects the compact shape.
    suspend fun edGet(subpath: String, headers: Map<String, String> = emptyMap()): JsonObject =
        (call("api/ed/$subpath", method = "GET", extraHeaders = headers) as? JsonObject) ?: JsonObject(emptyMap())

    suspend fun edPost(subpath: String, payload: JsonObject): JsonObject =
        (call("api/ed/$subpath", body = payload) as? JsonObject) ?: JsonObject(emptyMap())

    /// ÉcoleDirecte feeds already synchronized to the account mirror. These
    /// endpoints never receive an ED password, token, GTK or profile identity.
    suspend fun edHomeworks(): JsonObject = edGet("homeworks", mapOf("filter" to "true"))

    suspend fun edGrades(): JsonObject = edGet("grades", mapOf("filter" to "true"))

    suspend fun edMarks(): List<Row> {
        val resp = edGet("marks")
        return (resp["marks"] as? JsonArray)?.objects() ?: emptyList()
    }

    suspend fun lumaTurn(text: String, writePolicy: String = "confirm_written", initiative: String = "balanced", conversationId: String? = null, conversationName: String? = "Luma", recent: List<Pair<String, String>> = emptyList()): JsonObject {
        val request = buildJsonObject {
            put("text", text)
            put("write_policy", writePolicy)
            put("initiative", initiative)
            conversationId?.let { put("conversation_id", it) }
            conversationName?.let { put("conversation_name", it) }
            // No copy is kept by Lumaris: the app sends the last exchanges itself.
            if (recent.isNotEmpty()) put("recent", JsonArray(recent.map { (role, said) ->
                buildJsonObject { put("role", role); put("text", said.take(600)) }
            }))
        }
        val first = call("api/luma/turn", body = request) as? JsonObject ?: return JsonObject(emptyMap())
        if (first.str("type") != "research") return first
        // First answer = what Luma wants to read; the second call reads it.
        val plan = first["plan"] as? JsonObject
        val next = if (plan != null) buildJsonObject { put("text", text); put("execute_plan", plan) }
        else JsonObject(request + buildJsonObject {
            put("execute_turn_id", first.str("turn_id"))
            put("databases", first["databases"] as? JsonArray ?: JsonArray(emptyList()))
            first.optStr("conversation_id")?.let { put("conversation_id", it) }
            first.optStr("conversation_name")?.let { put("conversation_name", it) }
        })
        return call("api/luma/turn", body = next) as? JsonObject ?: JsonObject(emptyMap())
    }

    /// Questions parents may ask Luma (student account only); null = unlimited.
    data class LumaParentQuota(val limit: Int?, val period: String, val used: Int)

    suspend fun lumaParentQuota(): LumaParentQuota {
        val raw = call("api/luma/parent-quota", method = "GET") as? JsonObject ?: throw APIError.BadResponse
        fun number(key: String) = (raw[key] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt()
        return LumaParentQuota(number("limit"), if (raw.str("period") == "week") "week" else "day", number("used") ?: 0)
    }

    suspend fun lumaParentQuotaPut(limit: Int?, period: String) {
        workspacePrefPut("luma.parent.quota", buildJsonObject {
            put("limit", limit?.let { JsonPrimitive(it) } ?: JsonNull)
            put("period", period)
        })
    }

    /// Luma's voice. The short first sentences stay on the device so that they
    /// start at once; replies are never written to disk.
    suspend fun lumaSpeak(text: String): ByteArray {
        val file = if (LumaPhrases.isPhrase(text)) cacheDir?.let { java.io.File(it, "luma-voice-v1/" + text.filter(Char::isLetterOrDigit)) } else null
        if (file == null) return requestSpeech(text)
        withContext(Dispatchers.IO) { runCatching { file.takeIf { it.length() > 0 }?.readBytes() }.getOrNull() }?.let { return it }
        val audio = requestSpeech(text)
        withContext(Dispatchers.IO) {
            runCatching {
                file.parentFile?.mkdirs()
                // Renamed once complete: a half-written file is never played.
                val part = java.io.File.createTempFile("voice", ".part", file.parentFile)
                part.writeBytes(audio)
                if (!part.renameTo(file)) part.delete()
            }
        }
        return audio
    }

    private suspend fun requestSpeech(text: String): ByteArray {
        val response = call("api/luma/speak", body = buildJsonObject { put("text", text) }) as? JsonObject
            ?: throw APIError.BadResponse
        val audio = response.str("audio")
        if (audio.isBlank()) throw APIError.Worker("La voix de Luma est indisponible.")
        return Base64.decode(audio, Base64.DEFAULT)
    }

    suspend fun lumaHistory(): List<Row> {
        val resp = call("api/luma/history", method = "GET") as? JsonObject ?: return emptyList()
        return (resp["messages"] as? JsonArray)?.objects() ?: emptyList()
    }

    suspend fun lumaConversations(): List<Row> {
        val resp = call("api/luma/conversations", method = "GET") as? JsonObject ?: return emptyList()
        return (resp["conversations"] as? JsonArray)?.objects() ?: emptyList()
    }

    suspend fun lumaConversation(id: String): List<Row> {
        val resp = call("api/luma/conversations/${java.net.URLEncoder.encode(id, "UTF-8")}", method = "GET") as? JsonObject ?: return emptyList()
        return (resp["messages"] as? JsonArray)?.objects() ?: emptyList()
    }

    suspend fun lumaConfirm(id: String, confirm: Boolean): JsonObject =
        (call("api/luma/confirm", body = buildJsonObject {
            put("id", id); put("confirm", confirm)
        }) as? JsonObject) ?: JsonObject(emptyMap())

    suspend fun lumaReset(conversationId: String? = null) {
        call("api/luma/reset", body = buildJsonObject { conversationId?.let { put("conversation_id", it) } })
    }

    /// POST /api/learning/<action> — chapters, flashcards, learn sessions.
    suspend fun learning(action: String, payload: JsonObject = JsonObject(emptyMap())): JsonObject =
        (call("api/learning/$action", body = payload) as? JsonObject) ?: JsonObject(emptyMap())

    /// GET /api/dump — full export of every D1 table (offline mirror source).
    suspend fun dump(): JsonObject =
        (call("api/dump", method = "GET") as? JsonObject) ?: JsonObject(emptyMap())

    // MARK: - Sections

    /// GET /api/settings/customization → {settings: {background_*, ...}}
    suspend fun customization(): JsonObject {
        val resp = call("api/settings/customization", method = "GET") as? JsonObject ?: return JsonObject(emptyMap())
        return (resp["settings"] as? JsonObject) ?: JsonObject(emptyMap())
    }

    suspend fun saveCustomization(settings: JsonObject) {
        call("api/settings/customization", body = buildJsonObject { put("settings", settings) })
    }

    /// Préférences par compte, synchronisées entre le site et les apps.
    suspend fun workspacePrefs(): JsonObject {
        val resp = call("api/settings/workspace", method = "GET") as? JsonObject ?: return JsonObject(emptyMap())
        return resp["prefs"] as? JsonObject ?: JsonObject(emptyMap())
    }

    suspend fun workspacePrefPut(setting: String, value: JsonElement) {
        call("api/settings/workspace", method = "PUT", body = buildJsonObject {
            put("setting", setting)
            put("value", value)
        })
    }

    /// GET /api/websites — saved websites [{name, url, ...}].
    suspend fun websites(): List<Row> {
        val resp = call("api/websites/", method = "GET") as? JsonObject ?: return emptyList()
        return (resp["websites"] as? JsonArray)?.objects() ?: emptyList()
    }

    suspend fun websiteAdd(name: String, url: String): List<Row> {
        val resp = call("api/websites/add", body = buildJsonObject {
            put("name", name); put("url", url)
        }) as? JsonObject ?: return emptyList()
        return (resp["websites"] as? JsonArray)?.objects() ?: emptyList()
    }

    suspend fun websiteUpdate(oldName: String, newName: String, newUrl: String): List<Row> {
        val resp = call("api/websites/update", body = buildJsonObject {
            put("oldName", oldName); put("newName", newName); put("newUrl", newUrl)
        }) as? JsonObject ?: return emptyList()
        return (resp["websites"] as? JsonArray)?.objects() ?: emptyList()
    }

    suspend fun websiteDelete(name: String) {
        call("api/websites/delete/${java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20")}", method = "DELETE")
    }

    // MARK: - Files (MEGA via /api/files/*)

    data class FileItem(
        val name: String,
        val path: String,
        val size: Long,
        val modified: String,
        val isFolder: Boolean,
    )

    /// GET /api/files/list/<path> — directory listing {files, folders, path}.
    suspend fun filesList(path: String = ""): Pair<List<FileItem>, List<FileItem>> {
        val enc = java.net.URLEncoder.encode(path, "UTF-8").replace("+", "%20")
        val resp = call("api/files/list/$enc", method = "GET") as? JsonObject ?: return emptyList<FileItem>() to emptyList()
        fun items(key: String, isFolder: Boolean) = (resp[key] as? JsonArray)?.objects()?.map {
            FileItem(
                name = it.str("name"), path = it.str("path"),
                size = it["size"].asLong(), modified = it.str("modified"), isFolder = isFolder,
            )
        } ?: emptyList()
        return items("files", false) to items("folders", true)
    }

    /// GET /api/files/read/<path> — public MEGA download URL.
    suspend fun fileDownloadUrl(path: String): String {
        val enc = java.net.URLEncoder.encode(path, "UTF-8").replace("+", "%20")
        val resp = call("api/files/read/$enc", method = "GET") as? JsonObject ?: JsonObject(emptyMap())
        resp.optStr("url")?.let { return it }
        throw APIError.Worker(resp.optStr("error") ?: "Fichier introuvable")
    }

    suspend fun fileDelete(path: String) {
        val enc = java.net.URLEncoder.encode(path, "UTF-8").replace("+", "%20")
        call("api/files/delete/$enc", method = "DELETE")
    }

    suspend fun fileRename(oldPath: String, newName: String) {
        call("api/files/rename", body = buildJsonObject {
            put("oldPath", oldPath); put("newName", newName)
        })
    }

    // MARK: - AI (via /api/ai/*)

    /// GET /api/ai/categories → {availableModels, categorizedModels}
    suspend fun aiCategories(): JsonObject =
        (call("api/ai/categories", method = "GET") as? JsonObject) ?: JsonObject(emptyMap())

    suspend fun aiProviders(): List<Row> {
        val resp = call("api/settings/ai-providers", method = "GET") as? JsonObject ?: return emptyList()
        return (resp["providers"] as? JsonArray)?.objects() ?: emptyList()
    }

    suspend fun aiModels(provider: String): List<Row> {
        val encoded = java.net.URLEncoder.encode(provider, "UTF-8")
        val resp = call("api/settings/ai-models?provider=$encoded", method = "GET") as? JsonObject ?: return emptyList()
        return (resp["models"] as? JsonArray)?.objects() ?: emptyList()
    }

    suspend fun aiTranslate(text: String, source: String, target: String): JsonObject =
        (call("api/ai/translate", body = buildJsonObject {
            put("text", text)
            put("source", source)
            put("target", target)
            put("preserveTechnical", true)
        }) as? JsonObject) ?: JsonObject(emptyMap())

    suspend fun quizCreate(payload: JsonObject): JsonObject =
        (call("api/quiz/create", body = payload) as? JsonObject) ?: JsonObject(emptyMap())

    suspend fun lumaQuizWorkerBase(): String? = auth.session()?.username?.let(Config::lumaquizWorkerBase)

    data class AiReply(val text: String, val conversationId: String?)

    /// POST /api/ai/chat — {prompt, model, category, conversationId, ...}
    suspend fun aiChat(prompt: String, model: String?, category: String, conversationId: String?, preferences: JsonObject? = null, conversationName: String? = null): AiReply {
        val body = buildJsonObject {
            put("prompt", prompt); put("category", category)
            if (!model.isNullOrEmpty()) put("model", model)
            if (conversationId != null) put("conversationId", conversationId)
            if (preferences != null) put("preferences", preferences)
            if (!conversationName.isNullOrBlank()) put("conversationName", conversationName)
        }
        val resp = call("api/ai/chat", body = body) as? JsonObject ?: JsonObject(emptyMap())
        val result = (resp["result"] as? JsonObject) ?: resp
        val text = result.str("response")
        val convId = resp.optStr("conversationId") ?: result.optStr("conversationId")
        return AiReply(text, convId)
    }

    suspend fun aiUsage(): JsonObject =
        (call("api/ai/limits", method = "GET") as? JsonObject) ?: JsonObject(emptyMap())

    /// GET /api/ai/conversations — chat history list (paginated).
    /// Returns (conversations, hasMore) — offset compte les pages depuis
    /// les plus récentes, comme sur le site.
    suspend fun aiConversations(offset: Int = 0, limit: Int = 100): Pair<List<Row>, Boolean> {
        val resp = call("api/ai/conversations?offset=$offset&limit=$limit", method = "GET") as? JsonObject ?: return emptyList<Row>() to false
        val list = (resp["conversations"] as? JsonArray)?.objects()
            ?: (resp["items"] as? JsonArray)?.objects()
            ?: (resp["history"] as? JsonArray)?.objects()
            ?: emptyList()
        return list to (resp["hasMore"] as? JsonPrimitive)?.booleanOrNull ?: false
    }

    /// GET /api/ai/conversations/<id> — full transcript.
    suspend fun aiConversation(id: String): List<Row> {
        val resp = call("api/ai/conversations/$id", method = "GET") as? JsonObject ?: return emptyList()
        return (resp["messages"] as? JsonArray)?.objects()
            ?: (resp["conversation"] as? JsonArray)?.objects()
            ?: emptyList()
    }

    /// DELETE /api/ai/conversations/<id> — hard-deletes gateway logs.
    suspend fun aiConversationDelete(id: String) {
        call("api/ai/conversations/$id", method = "DELETE")
    }

    /// POST /api/ai/conversations/<id>/truncate — supprime le message ciblé
    /// (role+content) et tout ce qui suit (édition de prompt / arrêt).
    suspend fun aiTruncateConversation(id: String, role: String, content: String) {
        call("api/ai/conversations/$id/truncate", body = buildJsonObject {
            put("role", role); put("content", content)
        })
    }

    // MARK: - Tools

    suspend fun calcHistory(): List<Row> {
        val resp = call("api/tools/calcul-history", method = "GET") as? JsonObject ?: return emptyList()
        return (resp["history"] as? JsonArray)?.objects() ?: emptyList()
    }

    suspend fun calcHistoryAdd(calculation: String, result: String) {
        call("api/tools/calcul-history", body = buildJsonObject {
            put("calculation", calculation); put("result", result)
        })
    }

    /// POST /api/tools/convert {type, value, from, to} → result
    suspend fun convert(type: String, value: Double, from: String, to: String): String {
        val resp = call("api/tools/convert", body = buildJsonObject {
            put("type", type); put("value", value); put("from", from); put("to", to)
        }) as? JsonObject ?: return ""
        (resp["result"] as? JsonObject)?.let { return it.str("result") }
        resp["result"]?.let { if (it is JsonPrimitive) return it.contentOrNull ?: "" }
        return resp.str("result")
    }

    companion object {
        val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}

/// First sentence Luma says while she works. Same rules as `announcementFor`
/// in the website (lib/luma-voice.js).
object LumaPhrases {
    val waiting = sentence("ça")

    private val topics = listOf(
        Triple(Regex("\\b(?:notes?|moyennes?|bulletins?|resultats?|evaluations?)\\b"), "tes notes", "les notes"),
        Triple(Regex("\\b(?:devoirs?|taches?|exercices?|echeances?)\\b"), "tes devoirs", "les devoirs"),
        Triple(Regex("\\b(?:planning|emploi du temps|agenda|calendrier|horaires?|semaine)\\b"), "ton planning", "le planning"),
    )
    private val longRequest = Regex("\\b(?:compare|analyse|resume|synthese|bilan|fais le point|planifie|organise|prepare|explique[- ]moi en detail)")
    /// « Garde ces notes » is an order, not an analysis.
    private val order = Regex("^(?:garde|ajoute|cree|note|enregistre|rappelle|mets|modifie|supprime|marque|retiens|annule)\\b")
    private val accents = Regex("\\p{Mn}+")

    private fun sentence(subject: String) = "Je vais analyser $subject, un instant."

    /// Empty when no announcement is useful.
    fun announcement(text: String, parent: Boolean): String {
        val plain = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replace(accents, "")
            .replace('’', '\'').trim().lowercase(java.util.Locale.FRENCH)
        if (plain.isEmpty() || order.containsMatchIn(plain)) return ""
        topics.firstOrNull { it.first.containsMatchIn(plain) }?.let { return sentence(if (parent) it.third else it.second) }
        return if (longRequest.containsMatchIn(plain)) waiting else ""
    }

    fun all(parent: Boolean): List<String> = listOf(waiting) + topics.map { sentence(if (parent) it.third else it.second) }

    fun isPhrase(text: String): Boolean = text in all(false) || text in all(true)
}

/// Numeric coercion for JsonElement (D1 numbers arrive as JSON numbers).
fun JsonElement?.asLong(): Long = when (this) {
    null, JsonNull -> 0L
    is JsonPrimitive -> contentOrNull?.toDoubleOrNull()?.toLong() ?: 0L
    else -> 0L
}
