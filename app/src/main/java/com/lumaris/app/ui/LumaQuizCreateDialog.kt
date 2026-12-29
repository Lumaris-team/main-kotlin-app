package com.lumaris.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.Config
import com.lumaris.app.core.Row
import com.lumaris.app.core.int
import com.lumaris.app.core.str
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val quizFormats = listOf(
    "choice" to "Choix unique",
    "multi" to "Choix multiples",
    "truefalse" to "Vrai / faux",
    "written" to "Réponse rédigée (IA)",
)

/// Création d'un quiz en direct depuis une matière ou un chapitre.
@Composable
fun LumaQuizCreateDialog(
    api: ApiClient,
    subject: Row,
    chapters: List<Row>,
    chapter: Row? = null,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val usableChapters = remember(chapters) {
        chapters.filter { it.str("body").isNotBlank() || it.str("raw_lessons").isNotBlank() || it.str("raw_recorded_lessons").isNotBlank() }
    }
    var selectedChapter by remember { mutableStateOf(chapter) }
    var chapterMenu by remember { mutableStateOf(false) }
    var count by remember { mutableStateOf("10") }
    var difficulty by remember { mutableStateOf("3") }
    var time by remember { mutableStateOf("20") }
    var formats by remember { mutableStateOf(setOf("choice", "multi", "truefalse", "written")) }
    var knowledgeReportEnabled by remember { mutableStateOf(false) }
    var commentsEnabled by remember { mutableStateOf(true) }
    var commentsPlayers by remember { mutableStateOf(true) }
    var commentsHost by remember { mutableStateOf(false) }
    var commentStyle by remember { mutableStateOf("funny") }
    var afterQuestion by remember { mutableStateOf(false) }
    var finalRanking by remember { mutableStateOf(true) }
    var styleMenu by remember { mutableStateOf(false) }
    var providers by remember { mutableStateOf(emptyList<Row>()) }
    var providerMenu by remember { mutableStateOf(false) }
    var provider by remember { mutableStateOf("gemini") }
    var models by remember { mutableStateOf(emptyList<Row>()) }
    var modelMenu by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf("") }
    var loadingModels by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<JsonObject?>(null) }
    var workerBase by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val quizGraderProviders = setOf("gemini", "groq", "openai", "anthropic", "openrouter")
        providers = runCatching { api.aiProviders() }.getOrDefault(emptyList()).filter { item ->
            item.str("provider_id") in quizGraderProviders &&
                (item.str("enabled").isBlank() || item.str("enabled") == "1" || item.str("enabled").equals("true", true))
        }
        provider = providers.firstOrNull { it.str("provider_id") == "gemini" }?.str("provider_id")
            ?: providers.firstOrNull()?.str("provider_id") ?: "gemini"
        workerBase = api.lumaQuizWorkerBase()
    }
    LaunchedEffect(provider, ("written" in formats) || knowledgeReportEnabled) {
        if ("written" !in formats && !knowledgeReportEnabled) return@LaunchedEffect
        loadingModels = true
        models = runCatching { api.aiModels(provider) }.getOrDefault(emptyList())
        model = models.firstOrNull()?.let { it.str("nativeId").ifBlank { it.str("id") } }.orEmpty()
        loadingModels = false
    }

    val code = result?.str("code").orEmpty()
    val title = (result?.str("title") ?: "").ifBlank { subject.str("subject_name") }
    val joinUrl = if (code.isNotBlank()) "${Config.siteBase}/lumaquiz?code=${Uri.encode(code)}" else ""
    val fetchKey = result?.str("fetch_key").orEmpty()
    val hostUrl = if (code.isNotBlank() && fetchKey.isNotBlank() && workerBase != null) {
        "${workerBase}/host?code=${Uri.encode(code)}#key=${Uri.encode(fetchKey)}"
    } else ""

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF101522), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("LumaQuiz", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                        Text(subject.str("subject_name"), color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp)
                    }
                    TextButton(onClick = onClose) { Text(if (result == null) "Annuler" else "Fermer") }
                }

                if (result == null) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (chapter == null) {
                            Box {
                                PickerButton(selectedChapter?.str("lesson_name") ?: "Toute la matière") { chapterMenu = true }
                                DropdownMenu(expanded = chapterMenu, onDismissRequest = { chapterMenu = false }) {
                                    DropdownMenuItem(text = { Text("Toute la matière") }, onClick = { selectedChapter = null; chapterMenu = false })
                                    usableChapters.forEach { item ->
                                        DropdownMenuItem(text = { Text(item.str("lesson_name")) }, onClick = { selectedChapter = item; chapterMenu = false })
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberField("Questions", count, { count = it }, Modifier.weight(1f))
                            NumberField("Difficulté", difficulty, { difficulty = it }, Modifier.weight(1f))
                            NumberField("Temps (s)", time, { time = it }, Modifier.weight(1f))
                        }
                        GlassCard(contentPadding = 12) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("Types de questions", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                quizFormats.forEach { (id, label) ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(label, color = Color.White.copy(alpha = 0.84f), fontSize = 13.sp, modifier = Modifier.weight(1f))
                                        Switch(checked = id in formats, onCheckedChange = { on -> formats = if (on) formats + id else formats - id })
                                    }
                                }
                            }
                        }
                        GlassCard(contentPadding = 12) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Commentaires de Luma", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text("Choisis où, quand et avec quel ton.", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                                    }
                                    Switch(commentsEnabled, { commentsEnabled = it })
                                }
                                if (commentsEnabled) {
                                    ToggleLine("Écran des joueurs", commentsPlayers) { commentsPlayers = it }
                                    ToggleLine("Écran de contrôle", commentsHost) { commentsHost = it }
                                    Box {
                                        PickerButton(when (commentStyle) { "normal" -> "Ton encourageant"; "teasing" -> "Ton taquin"; else -> "Ton drôle" }) { styleMenu = true }
                                        DropdownMenu(expanded = styleMenu, onDismissRequest = { styleMenu = false }) {
                                            listOf("normal" to "Normal et encourageant", "funny" to "Drôle", "teasing" to "Taquin, sans méchanceté").forEach { (id, label) ->
                                                DropdownMenuItem(text = { Text(label) }, onClick = { commentStyle = id; styleMenu = false })
                                            }
                                        }
                                    }
                                    ToggleLine("Après chaque question", afterQuestion) { afterQuestion = it }
                                    ToggleLine("Au classement final", finalRanking) { finalRanking = it }
                                }
                            }
                        }
                        GlassCard(contentPadding = 12) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ToggleLine("Bilan individuel de fin", knowledgeReportEnabled) { knowledgeReportEnabled = it }
                                Text("L’IA repère les notions à revoir pour chaque joueur. Dans l’écran de contrôle, tu pourras choisir qui reçoit son bilan.", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                            }
                        }
                        if ("written" in formats || knowledgeReportEnabled) {
                            GlassCard(contentPadding = 12) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(if ("written" in formats) "IA de correction et de bilan" else "IA du bilan individuel", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Box {
                                        PickerButton(providers.firstOrNull { it.str("provider_id") == provider }?.str("name").orEmpty().ifBlank { provider }) { providerMenu = true }
                                        DropdownMenu(expanded = providerMenu, onDismissRequest = { providerMenu = false }) {
                                            providers.forEach { item ->
                                                DropdownMenuItem(text = { Text(item.str("name").ifBlank { item.str("provider_id") }) }, onClick = { provider = item.str("provider_id"); providerMenu = false })
                                            }
                                        }
                                    }
                                    Box {
                                        val chosen = models.firstOrNull { it.str("id") == model || it.str("nativeId") == model }
                                        PickerButton(if (loadingModels) "Chargement des modèles…" else chosen?.str("label").orEmpty().ifBlank { model.ifBlank { "Choisir un modèle" } }, enabled = !loadingModels && models.isNotEmpty()) { modelMenu = true }
                                        DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                                            models.forEach { item ->
                                                val id = item.str("nativeId").ifBlank { item.str("id") }
                                                DropdownMenuItem(text = { Text(item.str("label").ifBlank { id }) }, onClick = { model = id; modelMenu = false })
                                            }
                                        }
                                    }
                                    if (!loadingModels && models.isEmpty()) {
                                        Text("Aucun modèle de correction n’est disponible pour ce fournisseur. Vérifie sa configuration dans les réglages IA.", color = Color(0xFFFFC6A7), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                        Text("Les joueurs rejoignent sans compte avec leur pseudo et le code. Garde le lien de contrôle pour toi. Le quiz expire au bout de 6 heures.", color = Color.White.copy(alpha = 0.57f), fontSize = 11.sp)
                        error?.let { Text(it, color = Color(0xFFFF98A6), fontSize = 12.sp) }
                    }

                    Button(
                        enabled = !busy && formats.isNotEmpty() && (("written" !in formats && !knowledgeReportEnabled) || model.isNotBlank()),
                        onClick = {
                            if (formats.isEmpty()) { error = "Choisis au moins un type de question."; return@Button }
                            busy = true; error = null
                            scope.launch {
                                try {
                                    val payload = buildJsonObject {
                                        put("count", count.toIntOrNull()?.coerceIn(3, 30) ?: 10)
                                        put("difficulty", difficulty.toIntOrNull()?.coerceIn(1, 5) ?: 3)
                                        put("time_per_question", time.toIntOrNull()?.coerceIn(5, 120) ?: 20)
                                        put("formats", JsonArray(formats.map { JsonPrimitive(it) }))
                                        put("knowledge_report", buildJsonObject { put("enabled", knowledgeReportEnabled) })
                                        put("commentary", buildJsonObject {
                                            put("enabled", commentsEnabled)
                                            put("style", commentStyle)
                                            put("screens", buildJsonObject { put("players", commentsPlayers); put("host", commentsHost) })
                                            put("moments", buildJsonObject { put("after_question", afterQuestion); put("final_ranking", finalRanking) })
                                        })
                                        if (selectedChapter != null) {
                                            put("scope", "chapter"); put("chapter_id", selectedChapter!!.int("lesson_id"))
                                        } else {
                                            put("scope", "subject"); put("subject_id", subject.int("subject_id"))
                                        }
                                        if ("written" in formats || knowledgeReportEnabled) { put("grader_provider", provider); put("grader_model", model) }
                                    }
                                    val created = api.quizCreate(payload)
                                    if (created.str("code").isBlank()) throw IllegalStateException(created.str("error").ifBlank { "Le worker n’a pas renvoyé le code du quiz." })
                                    result = created
                                } catch (e: Exception) { error = e.message ?: "La création du quiz a échoué." }
                                finally { busy = false }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("Générer le quiz", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("Quiz prêt", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                        Text(code, color = Color(0xFF80E9FF), fontWeight = FontWeight.Bold, fontSize = 42.sp, letterSpacing = 7.sp, modifier = Modifier.padding(vertical = 18.dp))
                        Text("${result?.str("questions_count").orEmpty().ifBlank { count }} questions · le code est valable 6 h", color = Color.White.copy(alpha = 0.64f), fontSize = 12.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(20.dp))
                        if (hostUrl.isNotBlank()) {
                            Button(onClick = { uriHandler.openUri(hostUrl) }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.OpenInNew, null); Spacer(Modifier.width(8.dp)); Text("Ouvrir le contrôle")
                            }
                        }
                        Button(onClick = {
                            runCatching {
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "Rejoindre LumaQuiz — $title")
                                    putExtra(Intent.EXTRA_TEXT, "Rejoins mon LumaQuiz « $title » avec le code $code : $joinUrl")
                                }, "Partager l’invitation"))
                            }.onFailure { error = it.message }
                        }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text("Partager aux joueurs")
                        }
                        TextButton(onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Invitation LumaQuiz", joinUrl))
                        }) {
                            Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Copier le lien joueur")
                        }
                        TextButton(onClick = { uriHandler.openUri(joinUrl) }) { Text("Participer comme joueur") }
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw -> onChange(raw.filter(Char::isDigit).take(3)) },
        label = { Text(label, fontSize = 10.sp) },
        singleLine = true,
        modifier = modifier,
    )
}

@Composable
private fun ToggleLine(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White.copy(alpha = 0.84f), fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@Composable
private fun PickerButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
