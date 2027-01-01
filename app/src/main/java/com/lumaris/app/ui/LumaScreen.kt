package com.lumaris.app.ui

import android.Manifest
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.LumaPhrases
import com.lumaris.app.core.str
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.contentOrNull
import java.util.Locale

private data class LumaPaletteOption(val id: String, val title: String, val colors: List<Color>)

private val lumaPalettes = listOf(
    LumaPaletteOption("aurora", "Aurore", listOf(Color(0xFF80E9FF), Color(0xFF6D63FF), Color(0xFFEC71FF))),
    LumaPaletteOption("ocean", "Océan", listOf(Color(0xFF70F1E2), Color(0xFF1899FF), Color(0xFF5266FF))),
    LumaPaletteOption("solar", "Solaire", listOf(Color(0xFFFFD166), Color(0xFFFF6B6B), Color(0xFFB05CFF))),
    LumaPaletteOption("forest", "Forêt", listOf(Color(0xFFA8FF78), Color(0xFF36D1A5), Color(0xFF3D72FF))),
    LumaPaletteOption("rose", "Nébuleuse", listOf(Color(0xFFFF9BCB), Color(0xFFB485FF), Color(0xFF63C7FF))),
)

private data class LumaLine(val id: String, val role: String, val text: String)

private class LumaByteArraySource(private val bytes: ByteArray) : MediaDataSource() {
    override fun getSize(): Long = bytes.size.toLong()
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position < 0 || position >= bytes.size) return -1
        val count = minOf(size, bytes.size - position.toInt())
        bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
        return count
    }
    override fun close() = Unit
}

/// Assistant vocal. Les commandes, conversations Gateway et garde-fous restent
/// sur les routes Luma déjà partagées avec le site et les autres apps.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LumaScreen(api: ApiClient, startListeningOnAppear: Boolean = false, parentReadOnly: Boolean = false, onExit: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val theme = LocalAppTheme.current
    val recognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    var lines by remember { mutableStateOf(emptyList<LumaLine>()) }
    var draft by remember { mutableStateOf("") }
    var transcript by remember { mutableStateOf("") }
    var lockedText by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var listenOnly by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("Prête quand tu veux") }
    var error by remember { mutableStateOf<String?>(null) }
    var liveReply by remember { mutableStateOf<String?>(null) }
    var liveReplyVisible by remember { mutableStateOf(false) }
    var liveReplyId by remember { mutableStateOf<String?>(null) }
    var paletteId by remember { mutableStateOf("aurora") }
    var showPalette by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    var permissionGranted by remember { mutableStateOf(false) }
    var startAfterPermission by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<JsonObject?>(null) }
    var writePolicy by remember { mutableStateOf("confirm_written") }
    var initiative by remember { mutableStateOf("balanced") }
    var showPolicy by remember { mutableStateOf(false) }
    var parentQuota by remember { mutableStateOf<ApiClient.LumaParentQuota?>(null) }
    var showConversations by remember { mutableStateOf(false) }
    var conversationId by remember { mutableStateOf<String?>(null) }
    var conversationName by remember { mutableStateOf("Luma") }
    var conversations by remember { mutableStateOf(emptyList<JsonObject>()) }
    var confirmationListening by remember { mutableStateOf(false) }
    var voiceLevel by remember { mutableStateOf(0f) }
    var silenceExpired by remember { mutableStateOf(false) }
    var pauseVoiceAfterSilence by remember { mutableStateOf(false) }
    var silenceJob by remember { mutableStateOf<Job?>(null) }
    var restartListening by remember { mutableStateOf<(() -> Unit)?>(null) }
    var activePlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var cancelActiveSpeech by remember { mutableStateOf<(() -> Unit)?>(null) }
    val speechMutex = remember { Mutex() }
    val palette = lumaPalettes.firstOrNull { it.id == paletteId } ?: lumaPalettes.first()

    // The audio is requested before waiting for its turn: the answer is being
    // prepared while the first sentence is still heard. An announcement whose
    // audio arrives after the answer stays silent.
    suspend fun speak(text: String, isAnnouncement: Boolean = false, isUseful: () -> Boolean = { true }) {
        if (muted || text.isBlank()) return
        if (!isAnnouncement) speaking = true
        val audio = try { api.lumaSpeak(text) } catch (cancelled: CancellationException) { throw cancelled } catch (failure: Exception) {
            // The reply stays on screen: no other voice replaces this one.
            if (!isAnnouncement) { speaking = false; error = "La voix de Luma est indisponible pour le moment. Sa réponse est affichée." }
            return
        }
        speechMutex.withLock {
            if (muted || !isUseful()) { if (!isAnnouncement) speaking = false; return }
            speaking = true
            if (!isAnnouncement) phase = "Je te réponds"
            try {
                val player = MediaPlayer()
                activePlayer = player
                player.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                player.setDataSource(LumaByteArraySource(audio))
                suspendCancellableCoroutine<Unit> { continuation ->
                    player.setOnPreparedListener { prepared -> prepared.start() }
                    player.setOnCompletionListener { completed ->
                        completed.release()
                        if (activePlayer === completed) activePlayer = null
                        cancelActiveSpeech = null
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                    player.setOnErrorListener { failed, what, extra ->
                        failed.release()
                        if (activePlayer === failed) activePlayer = null
                        cancelActiveSpeech = null
                        if (continuation.isActive) continuation.resumeWithException(IllegalStateException("La voix de Luma n’a pas pu être lue ($what/$extra)."))
                        true
                    }
                    cancelActiveSpeech = { if (continuation.isActive) continuation.cancel() }
                    continuation.invokeOnCancellation {
                        runCatching { player.stop() }
                        player.release()
                        if (activePlayer === player) activePlayer = null
                        cancelActiveSpeech = null
                    }
                    player.prepareAsync()
                }
            } catch (cancelled: CancellationException) {
                // Couper la voix cancels the local playback only.
            } catch (failure: Exception) {
                if (!isAnnouncement) error = "La voix de Luma est indisponible pour le moment. Sa réponse est affichée."
            } finally { speaking = false }
        }
    }

    suspend fun confirmDirect() {
        val request = pending ?: return
        runCatching { api.lumaConfirm(request.str("id"), true) }
            .onSuccess { pending = null; phase = "Prête quand tu veux" }
            .onFailure { error = it.message ?: "L’enregistrement a échoué." }
    }

    suspend fun send(raw: String, fromVoice: Boolean) {
        val text = raw.trim()
        if (text.isEmpty() || busy || listenOnly) return
        if (!fromVoice) draft = ""
        val recent = if (parentReadOnly) emptyList() else lines.takeLast(8).map { it.role to it.text }
        lines = lines + LumaLine("u-${System.nanoTime()}", "user", text)
        liveReplyVisible = false
        busy = true
        error = null
        phase = "Je réfléchis"
        // First sentence, spoken while the request is already running.
        var answered = false
        val announcing = if (fromVoice && !muted) scope.launch {
            val announcement = LumaPhrases.announcement(text, parentReadOnly)
            if (announcement.isEmpty()) delay(2_500)
            if (!answered) speak(announcement.ifEmpty { LumaPhrases.waiting }, isAnnouncement = true) { !answered }
        } else null
        try {
            val result = api.lumaTurn(text, if (parentReadOnly) "read_only" else writePolicy, initiative,
                if (parentReadOnly) null else conversationId, if (parentReadOnly) null else conversationName, recent)
            if (!parentReadOnly) {
                result.str("conversation_id").takeIf { it.isNotBlank() }?.let { conversationId = it }
                result.str("conversation_name").takeIf { it.isNotBlank() }?.let { conversationName = it }
            }
            answered = true
            if (listenOnly) return
            val reply = result.str("text").ifEmpty { "Je n’ai pas pu répondre pour le moment." }
            if (result["show"]?.toString() != "false") {
                val assistantLine = LumaLine("a-${System.nanoTime()}", "assistant", reply)
                lines = lines + assistantLine
                liveReplyId = assistantLine.id
                liveReply = reply
                liveReplyVisible = true
            } else {
                liveReplyVisible = false
            }
            pending = result["pending"] as? JsonObject
            confirmationListening = pending?.get("confirmation_mode")?.toString()?.trim('"') == "confirm_voice"
            phase = "Je te réponds"
            if (fromVoice && !muted) {
                speak(reply)
                if (pending?.get("confirmation_mode")?.toString()?.trim('"') == "direct") confirmDirect()
                else if (confirmationListening) speak("Dis oui pour enregistrer, ou non pour annuler.")
            } else {
                phase = "Prête quand tu veux"
            }
        } catch (e: Exception) {
            error = e.message ?: "Luma est momentanément indisponible."
            phase = "En attente"
        } finally {
            answered = true
            // After an error, the microphone waits for the end of the sentence.
            if (speaking) announcing?.join()
            busy = false
            if (listenOnly) {
                phase = "Écoute seule · je garde le silence"
                restartListening?.invoke()
            } else if (fromVoice && !pauseVoiceAfterSilence) {
                phase = "Je t’écoute"
                if (confirmationListening) phase = "Dis oui ou non"
                restartListening?.invoke()
            } else if (!fromVoice && pending?.get("confirmation_mode")?.toString()?.trim('"') == "direct") {
                scope.launch { confirmDirect() }
            }
        }
    }

    fun listenIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fr-FR")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
    }

    fun armSilence() {
        silenceJob?.cancel()
        silenceJob = scope.launch {
            delay(20_000)
            if (silenceExpired) return@launch
            silenceExpired = true
            val heard = transcript.trim()
            listening = false
            voiceLevel = 0f
            recognizer?.cancel()
            transcript = ""
            if (listenOnly) {
                if (heard.isNotBlank()) lockedText = listOf(lockedText, heard).filter(String::isNotBlank).joinToString(" ")
                phase = "Micro en pause · 20 s sans parole"
            } else if (confirmationListening) {
                confirmationListening = false
                phase = "Confirmation expirée · touche le micro pour reprendre"
            } else if (heard.isNotBlank()) {
                pauseVoiceAfterSilence = true
                send(heard, fromVoice = true)
            } else {
                error = "Le micro s’est mis en pause après 20 secondes sans parole."
                phase = "Micro en pause · touche le micro pour reprendre"
            }
        }
    }

    fun startListening(resetSilence: Boolean = true) {
        if (recognizer == null || busy || speaking) return
        liveReplyVisible = false
        if (resetSilence) {
            silenceExpired = false
            pauseVoiceAfterSilence = false
            armSilence()
        }
        transcript = ""
        error = null
        voiceLevel = 0f
        phase = if (listenOnly) "Écoute seule · je garde le silence" else "Je t’écoute"
        listening = true
        runCatching { recognizer.startListening(listenIntent()) }
            .onFailure { listening = false; error = "Impossible de démarrer la reconnaissance vocale." }
    }
    restartListening = { startListening() }

    fun handleFinalTranscript(raw: String) {
        val heard = raw.trim().ifBlank { transcript.trim() }
        if (heard.isEmpty()) {
            listening = false
            if (!silenceExpired) scope.launch { delay(180); startListening(resetSilence = false) }
            return
        }
        silenceJob?.cancel()
        transcript = ""
        listening = false
        voiceLevel = 0f
        if (confirmationListening) {
            confirmationListening = false
            val request = pending
            val answer = heard.lowercase(Locale.forLanguageTag("fr-FR"))
            val yes = answer.startsWith("oui") || answer.startsWith("ok") || answer.startsWith("confirme") || answer.startsWith("enregistre")
            val no = answer.startsWith("non") || answer.startsWith("annule") || answer.startsWith("stop")
            if (request != null && (yes || no)) scope.launch {
                runCatching { api.lumaConfirm(request.str("id"), yes) }
                    .onSuccess { pending = null; phase = "Prête quand tu veux" }
                    .onFailure { error = it.message ?: "La confirmation a échoué." }
            } else {
                error = "Dis oui pour enregistrer, ou non pour annuler."
                phase = "Dis oui ou non"
            }
        } else if (listenOnly) {
            lockedText = listOf(lockedText, heard).filter(String::isNotBlank).joinToString(" ")
            phase = "Écoute seule · je garde le silence"
            scope.launch { delay(180); if (!silenceExpired) startListening() }
        } else {
            scope.launch { send(heard, fromVoice = true) }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        permissionGranted = allowed
        if (allowed && startAfterPermission) {
            startAfterPermission = false
            startListening()
        } else if (!allowed) {
            startAfterPermission = false
            error = "Autorise le micro pour parler avec Luma."
        }
    }

    LaunchedEffect(startListeningOnAppear) {
        if (startListeningOnAppear && !listening) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                permissionGranted = true
                startListening()
            } else {
                startAfterPermission = true
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    DisposableEffect(recognizer) {
        if (recognizer != null) {
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { listening = true }
                override fun onBeginningOfSpeech() {
                    phase = if (listenOnly) "Je t’entends" else "Je t’écoute"
                    armSilence()
                }
                override fun onRmsChanged(rmsdB: Float) {
                    val target = ((rmsdB + 52f) / 52f).coerceIn(0f, 1f) * 0.18f
                    voiceLevel = voiceLevel * 0.72f + target * 0.28f
                }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onError(code: Int) {
                    listening = false
                    if (code == SpeechRecognizer.ERROR_CLIENT || silenceExpired) return
                    if (transcript.isNotBlank()) handleFinalTranscript(transcript)
                    else if (!busy) scope.launch { delay(240); if (!silenceExpired) startListening(resetSilence = false) }
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    handleFinalTranscript(text)
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isNotBlank() && text != transcript) {
                        transcript = text
                        phase = if (listenOnly) "Je t’entends" else "Je t’écoute"
                        armSilence()
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
        onDispose {
            silenceJob?.cancel()
            recognizer?.cancel()
            recognizer?.destroy()
            cancelActiveSpeech?.invoke()
            activePlayer?.release()
        }
    }

    LaunchedEffect(Unit) {
        if (parentReadOnly) {
            writePolicy = "read_only"
        } else {
        runCatching { api.lumaConversations().take(10) }.onSuccess { recent ->
            conversations = recent
            val latest = recent.firstOrNull()
            val stamp = latest?.str("lastMessageAt")?.replace(' ', 'T')?.let { if (it.endsWith("Z")) it else "${it}Z" }
                ?.let { runCatching { java.time.Instant.parse(it) }.getOrNull() }
            val ageHours = stamp?.let { java.time.Duration.between(it, java.time.Instant.now()).toSeconds() / 3600.0 }
            if (latest != null && ageHours != null && ageHours >= 0 && ageHours <= 5) {
                val id = latest.str("id")
                runCatching { api.lumaConversation(id) }.onSuccess { history ->
                    conversationId = id
                    conversationName = latest.str("name").ifBlank { "Luma" }
                    lines = history.mapNotNull { row ->
                        val role = row.str("role"); val text = row.str("text")
                        if (row["show"]?.toString() == "false" || role.isBlank() || text.isBlank()) null
                        else LumaLine("${role}-${text.hashCode()}-${System.nanoTime()}", role, text)
                    }
                }
            } else if (recent.isEmpty()) runCatching { api.lumaHistory() }.onSuccess { history ->
                lines = history.mapNotNull { row ->
                    val role = row.str("role"); val text = row.str("text")
                    if (row["show"]?.toString() == "false" || role.isBlank() || text.isBlank()) null
                    else LumaLine(row.str("id").ifBlank { "${role}-${text.hashCode()}" }, role, text)
                }
            }
            val lastReply = lines.lastOrNull { it.role == "assistant" }
            if (!listening && lastReply != null) {
                liveReply = lastReply.text
                liveReplyId = lastReply.id
                liveReplyVisible = true
            }
        }
        runCatching { api.workspacePrefs() }.onSuccess { prefs ->
            val paletteValue = ((prefs["luma.appearance"] as? JsonObject)?.get("value")).asString()
            if (lumaPalettes.any { it.id == paletteValue }) paletteId = paletteValue
            muted = ((prefs["luma.voice.muted"] as? JsonObject)?.get("value")).asString() == "true"
            val policy = ((prefs["luma.write.policy"] as? JsonObject)?.get("value")).asString()
            if (policy in listOf("read_only", "confirm_written", "confirm_voice", "direct")) writePolicy = policy
            val level = ((prefs["luma.initiative"] as? JsonObject)?.get("value")).asString()
            if (level in listOf("guided", "balanced", "autonomous")) initiative = level
        }
        }
    }

    LaunchedEffect(Unit) {
        // Saved once on the device: the first sentence then starts at once.
        for (phrase in LumaPhrases.all(parentReadOnly)) {
            if (muted || runCatching { api.lumaSpeak(phrase) }.isFailure) break
        }
    }

    LaunchedEffect(showPolicy) {
        if (showPolicy) runCatching { api.lumaParentQuota() }.onSuccess { parentQuota = it }
    }

    LaunchedEffect(liveReplyVisible, liveReplyId) {
        if (!liveReplyVisible) {
            val fadingId = liveReplyId ?: return@LaunchedEffect
            delay(380)
            if (!liveReplyVisible && liveReplyId == fadingId) {
                liveReplyId = null
                liveReply = null
            }
        }
    }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Luma", color = Color.White, fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        if (parentReadOnly) TextButton(onClick = { onExit?.invoke() }) {
                            Text("←", color = Color.White, fontSize = 21.sp)
                        }
                    },
                    actions = {
                        if (!parentReadOnly) {
                            IconButton(onClick = { showPalette = true }) { Icon(Icons.Default.Palette, "Apparence", tint = Color.White) }
                            IconButton(onClick = { showPolicy = true }) { Icon(Icons.Default.Edit, "Autorisations d’écriture", tint = Color.White) }
                            IconButton(onClick = { scope.launch { conversations = runCatching { api.lumaConversations().take(10) }.getOrDefault(emptyList()); showConversations = true } }) { Icon(Icons.Default.History, "Discussions précédentes", tint = Color.White) }
                            IconButton(onClick = {
                                val last = lines.lastOrNull { it.role == "assistant" }
                                if (last != null) { liveReply = last.text; liveReplyId = last.id; liveReplyVisible = true; if (!muted) scope.launch { speak(last.text) } }
                                else scope.launch {
                                    conversations = runCatching { api.lumaConversations().take(10) }.getOrDefault(emptyList())
                                    val id = conversations.firstOrNull()?.str("id")
                                    if (id.isNullOrBlank()) error = "Aucun message de Luma n’est encore disponible."
                                    else runCatching { api.lumaConversation(id) }.onSuccess { rows ->
                                        val reply = rows.lastOrNull { it.str("role") == "assistant" }?.str("text")
                                        if (reply.isNullOrBlank()) error = "Aucun message de Luma n’est encore disponible."
                                        else { liveReply = reply; liveReplyVisible = true; if (!muted) scope.launch { speak(reply) } }
                                    }.onFailure { error = it.message }
                                }
                            }) { Icon(Icons.Default.VolumeUp, "Lire le dernier message", tint = Color.White) }
                            IconButton(onClick = { showReset = true }) { Icon(Icons.Default.DeleteOutline, "Effacer la conversation", tint = Color.White) }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                // La galaxie reste la pièce centrale du mode vocal.
                Column(
                    Modifier.fillMaxWidth().weight(if (lines.isEmpty()) 1f else 0.62f).padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    LumaGalaxyCanvas(palette.colors, phase, voiceLevel, Modifier.fillMaxWidth().weight(1f).padding(horizontal = 18.dp))
                    Text(phase, color = palette.colors.first(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.1.sp)
                    AnimatedVisibility(
                        visible = liveReplyVisible && liveReply != null,
                        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.985f, animationSpec = tween(180)),
                        exit = fadeOut(tween(360)) + scaleOut(targetScale = 0.985f, animationSpec = tween(360)),
                        modifier = Modifier.fillMaxWidth(0.92f).padding(top = 8.dp),
                    ) {
                        GlassCard(contentPadding = 12) {
                            Text(liveReply.orEmpty(), color = Color.White, textAlign = TextAlign.Center, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                    if (listening && transcript.isNotBlank()) {
                        Text(transcript, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center, fontSize = 13.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
                    }
                }

                if (lines.isNotEmpty()) {
                    LazyColumn(
                        Modifier.fillMaxWidth().weight(0.75f).padding(horizontal = 14.dp),
                        reverseLayout = true,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(lines.reversed().filterNot { it.id == liveReplyId }, key = { it.id }) { line ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (line.role == "user") Arrangement.End else Arrangement.Start) {
                                if (line.role == "assistant") {
                                    GlassCard(Modifier.fillMaxWidth(0.90f), contentPadding = 11) {
                                        Text(line.text, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
                                    }
                                } else {
                                    Text(line.text, color = Color.White, fontSize = 14.sp,
                                        modifier = Modifier.clip(RoundedCornerShape(18.dp))
                                            .background(palette.colors.first().copy(alpha = 0.23f))
                                            .padding(horizontal = 14.dp, vertical = 10.dp))
                                }
                            }
                        }
                    }
                }

                if (!parentReadOnly) pending?.let { request ->
                    val id = request.str("id")
                    GlassCard(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), contentPadding = 12) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Action à confirmer", color = palette.colors.first(), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(request.str("summary").ifBlank { "Luma propose une modification." }, color = Color.White, fontSize = 14.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { scope.launch { runCatching { api.lumaConfirm(id, false) }; pending = null } }) { Text("Annuler") }
                                Button(onClick = { scope.launch {
                                    try {
                                        val result = api.lumaConfirm(id, true)
                                        if (result["show"]?.toString() != "false") {
                                            val line = LumaLine("a-${System.nanoTime()}", "assistant", if (result.str("confirmed") == "true") "C’est fait." else "D’accord, je n’ai rien changé.")
                                            lines = lines + line
                                            liveReplyId = line.id
                                            liveReply = line.text
                                            liveReplyVisible = true
                                        } else {
                                            liveReplyVisible = false
                                        }
                                        pending = null
                                    } catch (e: Exception) { error = e.message }
                                } }) { Text("Confirmer") }
                            }
                        }
                    }
                }

                error?.let { Text(it, color = Color(0xFFFF8FA3), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = {
                        listenOnly = !listenOnly
                        if (listenOnly) {
                            lockedText = ""; error = null
                            if (speaking) { cancelActiveSpeech?.invoke(); speaking = false }
                            if (!listening) {
                                if (permissionGranted || androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) startListening()
                                else { startAfterPermission = true; permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                            }
                        } else {
                            val captured = listOf(lockedText, transcript).filter(String::isNotBlank).joinToString(" ")
                            lockedText = ""; transcript = ""
                            if (captured.isNotBlank()) { recognizer?.cancel(); listening = false; scope.launch { send(captured, true) } }
                            else if (!listening) startListening()
                        }
                    }) {
                        Icon(if (listenOnly) Icons.Default.Lock else Icons.Default.LockOpen, if (listenOnly) "Écoute seule active" else "Activer l’écoute seule", tint = if (listenOnly) palette.colors.first() else Color.White.copy(alpha = 0.75f))
                    }
                    IconButton(onClick = {
                        muted = !muted
                        if (!parentReadOnly) scope.launch { runCatching { api.workspacePrefPut("luma.voice.muted", kotlinx.serialization.json.JsonPrimitive(muted)) } }
                        if (muted) {
                            cancelActiveSpeech?.invoke(); speaking = false
                            if (!busy && !listening && (permissionGranted || androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED)) {
                                startListening()
                            }
                        }
                    }) { Icon(if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp, if (muted) "Rétablir la voix" else "Couper la voix", tint = Color.White.copy(alpha = 0.75f)) }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        enabled = !busy,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                        decorationBox = { inner -> Box(Modifier.fillMaxWidth()) { if (draft.isEmpty()) Text("Écrire à Luma…", color = Color.White.copy(alpha = 0.45f), fontSize = 14.sp); inner() } },
                        modifier = Modifier.weight(1f).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).padding(horizontal = 14.dp, vertical = 11.dp),
                    )
                    IconButton(enabled = draft.isNotBlank() && !busy, onClick = { scope.launch { send(draft, false) } }) {
                        Icon(Icons.AutoMirrored.Filled.Send, "Envoyer", tint = if (draft.isNotBlank()) palette.colors.first() else Color.White.copy(alpha = 0.35f))
                    }
                    IconButton(enabled = !busy, onClick = {
                        if (listening) { silenceJob?.cancel(); recognizer?.cancel(); listening = false; transcript = ""; phase = "Prête quand tu veux" }
                        else if (permissionGranted || androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) startListening()
                        else { startAfterPermission = true; permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                    }) {
                        Icon(if (listening) Icons.Default.Stop else Icons.Default.Mic, if (listening) "Arrêter l’écoute" else "Parler à Luma", tint = if (listening) Color(0xFFFF798E) else palette.colors.first())
                    }
                }
                Text("Luma détecte la fin de ta phrase. Après 20 secondes sans parole, le micro se met en pause.", color = Color.White.copy(alpha = 0.48f), fontSize = 10.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp, start = 10.dp, end = 10.dp))
            }
        }
    }

    if (showPalette) {
        AlertDialog(
            onDismissRequest = { showPalette = false },
            title = { Text("Couleur de la galaxie") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    lumaPalettes.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                paletteId = option.id
                                showPalette = false
                                scope.launch { runCatching { api.workspacePrefPut("luma.appearance", kotlinx.serialization.json.JsonPrimitive(option.id)) } }
                            }.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(Brush.linearGradient(option.colors)))
                            Text(option.title, Modifier.padding(start = 10.dp).weight(1f))
                            if (paletteId == option.id) Text("Choisi", color = option.colors.first(), fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPalette = false }) { Text("Fermer") } },
        )
    }

    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text("Effacer la conversation Luma ?") },
            text = { Text("Cette discussion sera supprimée de la Gateway, le seul endroit où elle est gardée.") },
            confirmButton = {
                TextButton(onClick = { scope.launch {
                    try { api.lumaReset(conversationId); conversationId = null; conversationName = "Luma"; lines = emptyList(); pending = null; error = null }
                    catch (e: Exception) { error = e.message }
                    showReset = false
                } }) { Text("Effacer") }
            },
            dismissButton = { TextButton(onClick = { showReset = false }) { Text("Garder") } },
        )
    }

    if (showPolicy) {
        AlertDialog(
            onDismissRequest = { showPolicy = false },
            title = { Text("Autorisations de Luma") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Écritures", fontWeight = FontWeight.Bold)
                    listOf(
                        "read_only" to "Lecture seule",
                        "confirm_written" to "Demander dans l’interface",
                        "confirm_voice" to "Demander oralement",
                        "direct" to "Enregistrer directement après contrôle",
                    ).forEach { (id, label) ->
                        TextButton(onClick = { writePolicy = id; scope.launch { runCatching { api.workspacePrefPut("luma.write.policy", kotlinx.serialization.json.JsonPrimitive(id)) } } }) {
                            Text(if (writePolicy == id) "✓ $label" else label)
                        }
                    }
                    Text("Initiative", fontWeight = FontWeight.Bold)
                    listOf("guided" to "Guidée", "balanced" to "Équilibrée", "autonomous" to "Étendue").forEach { (id, label) ->
                        TextButton(onClick = { initiative = id; scope.launch { runCatching { api.workspacePrefPut("luma.initiative", kotlinx.serialization.json.JsonPrimitive(id)) } } }) {
                            Text(if (initiative == id) "✓ $label" else label)
                        }
                    }
                    Text("Luma peut expliquer les champs des tâches, évaluations et événements. Les suppressions, secrets et données d’authentification restent bloqués.", fontSize = 12.sp)
                    parentQuota?.let { quota ->
                        Text("Questions des parents à Luma", fontWeight = FontWeight.Bold)
                        val presets = listOf<Pair<Int?, String>>(null to "day", 0 to "day", 5 to "day", 10 to "day", 20 to "day", 50 to "day", 20 to "week", 50 to "week", 100 to "week")
                        // null and 0 mean the same thing whatever the period.
                        fun same(choice: Pair<Int?, String>) = choice.first == quota.limit && ((quota.limit ?: 0) == 0 || choice.second == quota.period)
                        // A value chosen on the website stays visible in the list.
                        val choices = if (presets.any { same(it) }) presets else presets + (quota.limit to quota.period)
                        choices.forEach { choice ->
                            val (limit, period) = choice
                            val label = when (limit) {
                                null -> "Sans limite"
                                0 -> "Luma désactivée"
                                else -> "$limit question${if (limit == 1) "" else "s"} par ${if (period == "week") "semaine" else "jour"}"
                            }
                            TextButton(onClick = { scope.launch {
                                runCatching { api.lumaParentQuotaPut(limit, period); api.lumaParentQuota() }
                                    .onSuccess { parentQuota = it }
                                    .onFailure { error = "Le réglage des parents n’a pas été enregistré. Réessaie." }
                            } }) { Text(if (same(choice)) "✓ $label" else label) }
                        }
                        Text("Déjà posées ${if (quota.period == "week") "cette semaine" else "aujourd’hui"} : ${quota.used}", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPolicy = false }) { Text("Terminé") } },
        )
    }

    if (showConversations) {
        AlertDialog(
            onDismissRequest = { showConversations = false },
            title = { Text("Discussions Luma") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { conversationId = null; conversationName = "Luma"; lines = emptyList(); showConversations = false }) { Text("＋ Nouvelle discussion") }
                    conversations.take(10).forEach { item ->
                        TextButton(onClick = {
                            val id = item.str("id")
                            scope.launch {
                                runCatching { api.lumaConversation(id) }.onSuccess { rows ->
                                    conversationId = id
                                    conversationName = item.str("name").ifBlank { "Luma" }
                                    lines = rows.mapNotNull { row ->
                                        val role = row.str("role"); val text = row.str("text")
                                        if (row["show"]?.toString() == "false" || role.isBlank() || text.isBlank()) null else LumaLine("${role}-${text.hashCode()}-${System.nanoTime()}", role, text)
                                    }
                                    showConversations = false
                                }.onFailure { error = it.message }
                            }
                        }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                                Text(item.str("name").ifBlank { "Luma" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.str("lastMessageAt"), fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                    }
                    if (conversations.isEmpty()) Text("Aucune discussion enregistrée.", color = Color.Gray)
                }
            },
            confirmButton = { TextButton(onClick = { showConversations = false }) { Text("Fermer") } },
        )
    }
}

/// Réflexion : un axe tiré au hasard, gardé jusqu’à la réponse, et une vitesse
/// constante. Même logique que `galaxy.js` sur le site.
private class LumaGalaxyMotion {
    var flow = 0.0
        private set
    private var blend = 0.0
    private var ax = 0.0
    private var ay = 1.0
    private var az = 0.0
    private var angle = 0.0
    private var speed = 0.0

    fun advance(thinking: Boolean, delta: Double) {
        val turn = Math.PI * 2.0
        blend += ((if (thinking) 1.0 else 0.0) - blend) * minOf(1.0, delta * 2.7)
        flow = (flow + delta * 0.7 * (1.0 - blend)) % turn
        if (thinking) {
            if (angle == 0.0) {
                az = Math.random() * 2.0 - 1.0
                val around = Math.random() * turn
                val radius = kotlin.math.sqrt(1.0 - az * az)
                ax = radius * kotlin.math.cos(around)
                ay = radius * kotlin.math.sin(around)
                speed = 0.0
            }
            speed += (1.5 - speed) * minOf(1.0, delta * 1.8)
            angle = (angle + maxOf(speed * delta, 1e-6)) % turn
        } else if (angle > 0.0) {
            // Termine le tour sur le même axe, en ralentissant.
            angle += minOf((turn - angle) * 2.4, 2.6) * delta
            if (turn - angle < 0.004) angle = 0.0
        }
    }

    /// Matrice de rotation autour de l’axe (formule de Rodrigues), ligne par ligne.
    fun matrix(): DoubleArray {
        val c = kotlin.math.cos(angle)
        val s = kotlin.math.sin(angle)
        val k = 1.0 - c
        return doubleArrayOf(
            c + ax * ax * k, ax * ay * k - az * s, ax * az * k + ay * s,
            ay * ax * k + az * s, c + ay * ay * k, ay * az * k - ax * s,
            az * ax * k - ay * s, az * ay * k + ax * s, c + az * az * k,
        )
    }
}

@Composable
private fun LumaGalaxyCanvas(colors: List<Color>, phase: String, voiceLevel: Float, modifier: Modifier = Modifier) {
    val thinking by rememberUpdatedState(phase.contains("réfléchis", true))
    val motion = remember { LumaGalaxyMotion() }
    var frame by remember { mutableStateOf(0L) }
    LaunchedEffect(motion) {
        while (true) withFrameNanos { now ->
            if (frame != 0L) motion.advance(thinking, ((now - frame) / 1e9).coerceIn(0.0, 0.1))
            frame = now
        }
    }
    val voiceMotion by animateFloatAsState(voiceLevel, animationSpec = tween(260), label = "voice-motion")
    Canvas(modifier) {
        // Reading the clock here redraws the canvas without recomposing.
        if (frame == 0L) return@Canvas
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = minOf(size.width, size.height) * 0.32f
        val tube = minOf(size.width, size.height) * 0.13f
        val angle = motion.flow
        val m = motion.matrix()
        val softVoiceScale = 1f + voiceMotion * 0.075f
        for (uIndex in 0 until 210) {
            val u = (uIndex / 210.0) * Math.PI * 2.0 + angle
            for (vIndex in 0 until 7) {
                val v = ((vIndex / 6.0) * 2.0 - 1.0) * tube
                val bx = (r + v * kotlin.math.cos(u / 2.0)) * kotlin.math.cos(u)
                val by = (r + v * kotlin.math.cos(u / 2.0)) * kotlin.math.sin(u)
                val bz = v * kotlin.math.sin(u / 2.0)
                val x0 = m[0] * bx + m[1] * by + m[2] * bz
                val y0 = m[3] * bx + m[4] * by + m[5] * bz
                val z0 = m[6] * bx + m[7] * by + m[8] * bz
                val depth = 1.0 + z0 / (tube * 5.0)
                val x = cx + ((x0 + z0 * 0.32) * depth * softVoiceScale).toFloat()
                val y = cy + ((y0 - z0 * 0.24) * depth * softVoiceScale).toFloat()
                val alpha = (0.32f + (vIndex % 3) * 0.18f).coerceIn(0.25f, 0.8f)
                val color = colors[(uIndex / 23 + vIndex) % colors.size].copy(alpha = alpha)
                drawCircle(color, radius = if (vIndex == 3) 2.0.dp.toPx() else 1.35.dp.toPx(), center = Offset(x, y))
            }
        }
        drawCircle(colors.first().copy(alpha = 0.10f), radius = r * 1.47f, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
    }
}

private fun kotlinx.serialization.json.JsonElement?.asString(): String =
    (this as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()
