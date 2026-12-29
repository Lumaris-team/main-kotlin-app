package com.lumaris.app.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.Row
import com.lumaris.app.core.asArray
import com.lumaris.app.core.str
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/// Intelligence IA — mirrors AIView.swift: category + model pickers, chat
/// bubbles, conversation persisted server-side via /api/ai/*.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiScreen(api: ApiClient) {
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current

    var categories by remember { mutableStateOf<JsonObject?>(null) }
    var category by remember { mutableStateOf("ai") }
    var model by remember { mutableStateOf("") }
    var provider by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf(listOf<Triple<String, String, Long>>()) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var conversationId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var conversations by remember { mutableStateOf(listOf<Row>()) }
    var convHasMore by remember { mutableStateOf(false) }
    var convLoadingMore by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var sendJob by remember { mutableStateOf<Job?>(null) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editText by remember { mutableStateOf("") }
    var conversationTitle by remember { mutableStateOf("Nouvelle conversation") }
    var showPreferences by remember { mutableStateOf(false) }
    var showUsage by remember { mutableStateOf(false) }
    var categoryMenu by remember { mutableStateOf(false) }
    var providerMenu by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    var chatStyle by remember { mutableStateOf("balanced") }
    var chatDetail by remember { mutableStateOf("balanced") }
    var chatLanguage by remember { mutableStateOf("auto") }
    var chatPresentation by remember { mutableStateOf("structured") }
    var chatCustomInstructions by remember { mutableStateOf("") }
    var usage by remember { mutableStateOf<JsonObject?>(null) }
    var usageLoading by remember { mutableStateOf(false) }

    suspend fun loadCategories() {
        categories = runCatching { api.aiCategories() }.getOrNull()
        val cats = (categories?.get("categorizedModels") as? JsonObject)?.keys?.sorted() ?: emptyList()
        if (cats.isNotEmpty() && category !in cats) category = cats.first()
        runCatching { api.workspacePrefs() }.onSuccess { prefs ->
            val savedChat = ((prefs["app.ai.chat"] as? JsonObject)?.get("value") as? JsonObject)
            savedChat?.let {
                chatStyle = it["style"]?.jsonPrimitive?.contentOrNull ?: chatStyle
                chatDetail = it["detail"]?.jsonPrimitive?.contentOrNull ?: chatDetail
                chatLanguage = it["language"]?.jsonPrimitive?.contentOrNull ?: chatLanguage
                chatPresentation = it["presentation"]?.jsonPrimitive?.contentOrNull ?: chatPresentation
                chatCustomInstructions = it["customInstructions"]?.jsonPrimitive?.contentOrNull.orEmpty()
            }
            val selected = ((prefs["app.ai.chat.selected"] as? JsonObject)?.get("value") as? JsonObject)
            val savedCategory = selected?.get("category")?.jsonPrimitive?.contentOrNull
            val savedModel = selected?.get("model")?.jsonPrimitive?.contentOrNull
            if (savedCategory != null && savedCategory in cats) category = savedCategory
            val catalog = categories?.get("categorizedModels") as? JsonObject
            val rows = (catalog?.get(category) as? kotlinx.serialization.json.JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
            if (!savedModel.isNullOrBlank() && rows.any { it.str("id") == savedModel }) {
                model = savedModel
                provider = rows.firstOrNull { it.str("id") == savedModel }?.str("brand").orEmpty()
            }
        }
    }

    suspend fun loadConversations() {
        val (list, hasMore) = runCatching { api.aiConversations() }.getOrDefault(emptyList<Row>() to false)
        conversations = list
        convHasMore = hasMore
    }

    suspend fun loadMoreConversations() {
        if (convLoadingMore || !convHasMore) return
        convLoadingMore = true
        try {
            val offset = conversations.size
            val (list, hasMore) = runCatching { api.aiConversations(offset = offset) }.getOrDefault(emptyList<Row>() to false)
            conversations = conversations + list
            convHasMore = hasMore && list.isNotEmpty()
        } finally { convLoadingMore = false }
    }

    LaunchedEffect(Unit) { loadCategories(); loadConversations() }

    val categoryNames = ((categories?.get("categorizedModels") as? JsonObject)?.keys?.sorted()) ?: emptyList()

    fun modelsForCategory(): List<JsonObject> {
        val arr = ((categories?.get("categorizedModels") as? JsonObject)?.get(category) as? kotlinx.serialization.json.JsonArray) ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            if (o.str("name").isEmpty()) null else o
        }
    }

    fun providerNames(): List<String> = modelsForCategory().map { it.str("brand") }.filter { it.isNotBlank() }.distinct()

    fun selectedEntry(): JsonObject? = modelsForCategory().firstOrNull { it.str("id") == model }
        ?: modelsForCategory().firstOrNull { it.str("brand") == provider }
        ?: modelsForCategory().firstOrNull()

    fun effectiveModel(): String? {
        if (model.isNotEmpty()) return model
        return modelsForCategory().firstOrNull()?.str("id")?.ifBlank { modelsForCategory().first().str("name") }
    }

    fun selectedModelLabel(): String {
        val item = selectedEntry() ?: return "Aucun modèle"
        val name = item.str("name")
        val brand = item.str("brand")
        return if (brand.isBlank()) name else "$brand · $name"
    }

    suspend fun saveSelection() {
        runCatching {
            api.workspacePrefPut("app.ai.chat.selected", kotlinx.serialization.json.buildJsonObject {
                put("category", category); put("model", effectiveModel().orEmpty())
            })
        }.onFailure { error = "Le modèle n’a pas pu être enregistré." }
    }

    fun preferencesPayload(): JsonObject = kotlinx.serialization.json.buildJsonObject {
        put("style", chatStyle); put("detail", chatDetail); put("language", chatLanguage)
        put("presentation", chatPresentation); put("customInstructions", chatCustomInstructions.take(1600))
    }

    private fun fmtTime(at: Long): String =
        DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        if (effectiveModel().isNullOrBlank()) { error = "Choisis un modèle disponible avant l’envoi."; return }
        input = ""
        sending = true; error = null
        if (conversationId == null) conversationTitle = text.take(42) + if (text.length > 42) "…" else ""
        messages = messages + Triple("user", text, System.currentTimeMillis())
        sendJob = scope.launch {
            try {
                val backendCategory = mapOf("ai" to "basic", "search-web" to "search_web",
                    "reasoning" to "reasonning", "pictures" to "pictures")[category] ?: category
                val reply = api.aiChat(prompt = text, model = effectiveModel(),
                    category = backendCategory, conversationId = conversationId, preferences = preferencesPayload(), conversationName = conversationTitle)
                reply.conversationId?.let { conversationId = it }
                messages = messages + Triple("assistant", reply.text.ifEmpty { "(réponse vide)" }, System.currentTimeMillis())
            } catch (e: CancellationException) {
                // Stop demandé : tronque l'échange côté serveur et retire le
                // message optimiste, comme sur le site.
                val cid = conversationId
                val lastUser = messages.indexOfLast { it.first == "user" }
                if (lastUser >= 0) {
                    if (cid != null) runCatching { api.aiTruncateConversation(cid, "user", messages[lastUser].second) }
                    messages = messages.take(lastUser)
                }
                input = text
                messages = messages + Triple("assistant", "Interrompu.", System.currentTimeMillis())
            } catch (e: Exception) {
                error = e.message
                messages = messages + Triple("assistant", "⚠️ ${e.message}", System.currentTimeMillis())
            } finally { sending = false; sendJob = null }
        }
    }

    LaunchedEffect(messages.size, sending) {
        val total = messages.size + (if (messages.isEmpty()) 1 else 0) + (if (sending) 1 else 0)
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(conversationTitle, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            if (categories != null) Text(selectedModelLabel(), fontSize = 11.sp, color = Color.White.copy(alpha = 0.62f), maxLines = 1)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { showHistory = true; scope.launch { loadConversations() } }) {
                            Icon(Icons.Default.History, null, tint = Color.White)
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            conversationId = null; conversationTitle = "Nouvelle conversation"
                            messages = emptyList(); input = ""; error = null; editingIndex = null
                        }) {
                            Icon(Icons.Default.Add, "Nouvelle conversation", tint = Color.White)
                        }
                        IconButton(onClick = { showUsage = true }) { Icon(Icons.Default.BarChart, "Utilisation IA", tint = Color.White) }
                        IconButton(onClick = { showPreferences = true }) { Icon(Icons.Default.Tune, "Personnaliser", tint = Color.White) }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
                if (categories != null) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box {
                            TextButton(onClick = { categoryMenu = true }) { Text(catLabel(category), color = theme.accent, maxLines = 1) }
                            DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                                categoryNames.forEach { c -> DropdownMenuItem(
                                    text = { Text(catLabel(c)) },
                                    onClick = { category = c; model = ""; provider = ""; categoryMenu = false; scope.launch { saveSelection() } },
                                ) }
                            }
                        }
                        Box {
                            TextButton(onClick = { providerMenu = true }) { Text(provider.ifBlank { selectedEntry()?.str("brand") ?: "Fournisseur" }, color = Color.White, maxLines = 1) }
                            DropdownMenu(expanded = providerMenu, onDismissRequest = { providerMenu = false }) {
                                providerNames().forEach { brand -> DropdownMenuItem(
                                    text = { Text(brand) },
                                    onClick = { provider = brand; model = modelsForCategory().firstOrNull { it.str("brand") == brand }?.str("id").orEmpty(); providerMenu = false; scope.launch { saveSelection() } },
                                ) }
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            TextButton(onClick = { modelMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(selectedEntry()?.str("name") ?: "Choisir un modèle", color = Color.White, maxLines = 1)
                            }
                            DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                                modelsForCategory().filter { provider.isBlank() || it.str("brand") == provider }.forEach { item ->
                                    DropdownMenuItem(
                                        text = { Text(item.str("name"), maxLines = 1) },
                                        onClick = { model = item.str("id"); provider = item.str("brand"); modelMenu = false; scope.launch { saveSelection() } },
                                    )
                                }
                            }
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (messages.isEmpty()) {
                        item {
                            AiWelcome(theme.accent) { input = it }
                        }
                    }
                    itemsIndexed(messages) { i, (role, text, at) ->
                        val isUser = role == "user"
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                            verticalAlignment = Alignment.Top) {
                            Column(horizontalAlignment = if (isUser) Alignment.End else Alignment.Start) {
                                if (isUser) {
                                    Box(
                                        modifier = Modifier.widthIn(max = 340.dp).clip(RoundedCornerShape(18.dp))
                                            .background(theme.accent.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 11.dp),
                                    ) { Text(text, fontSize = 14.sp, color = Color.White, lineHeight = 20.sp) }
                                } else {
                                    Text("LUMARIS · ${selectedModelLabel()}", fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.7.sp, color = theme.accent, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                                    GlassCard(Modifier.widthIn(max = 760.dp), contentPadding = 14) {
                                        AiFormattedMessage(text)
                                    }
                                    if (!text.startsWith("data:image/")) TextButton(onClick = { clipboard.setText(AnnotatedString(text)) }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 1.dp)) {
                                        Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(13.dp), tint = Color.White.copy(alpha = 0.6f))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Copier la réponse", fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
                                    }
                                }
                                if (at > 0) {
                                    Text(fmtTime(at), fontSize = 10.sp, color = Color.White.copy(alpha = 0.45f),
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                                }
                            }
                            if (isUser && !sending) {
                                IconButton(onClick = { editingIndex = i; editText = text }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Edit, "Modifier", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                    if (sending) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = theme.accent)
                                Text("Réflexion…", fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
                            }
                        }
                    }
                }

                // Input bar
                error?.let { Text(it, color = Color(0xFFFF9DA9), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Pose ta question à Lumaris…") },
                        minLines = 1, maxLines = 5,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                        supportingText = { if (!sending) Text("Entrée pour envoyer · Vérifie les informations importantes", fontSize = 10.sp) },
                        enabled = !sending,
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (sending) Color(0xFFE05252) else if (input.isNotBlank()) theme.accent else Color.White.copy(alpha = 0.2f))
                            .clickable(enabled = sending || input.isNotBlank()) {
                                if (sending) sendJob?.cancel() else send()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (sending) Icons.Default.Close else Icons.AutoMirrored.Filled.Send,
                            if (sending) "Arrêter la réponse" else "Envoyer",
                            tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }

    // Édition d'un prompt — tronque la conversation à partir de ce message
    // puis renvoie le texte modifié.
    editingIndex?.let { idx ->
        AlertDialog(
            onDismissRequest = { editingIndex = null },
            title = { Text("Modifier le message") },
            text = {
                OutlinedTextField(
                    value = editText, onValueChange = { editText = it },
                    minLines = 3, maxLines = 8,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val newText = editText.trim()
                    editingIndex = null
                    if (newText.isEmpty() || idx >= messages.size || messages[idx].first != "user") return@TextButton
                    if (newText == messages[idx].second) return@TextButton
                    val cid = conversationId
                    val original = messages[idx].second
                    scope.launch {
                        if (cid != null) runCatching { api.aiTruncateConversation(cid, "user", original) }
                        messages = messages.take(idx)
                        input = newText
                        send()
                    }
                }) { Text("Envoyer") }
            },
            dismissButton = { TextButton(onClick = { editingIndex = null }) { Text("Annuler") } },
        )
    }

    // History sheet — list of past conversations
    if (showHistory) {
        Dialog(onDismissRequest = { showHistory = false }) {
            GlassCard(Modifier.fillMaxWidth().fillMaxHeight(0.82f), contentPadding = 14) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Tes conversations", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Reprends une discussion ou supprime-la.", fontSize = 12.sp, color = Color.White.copy(alpha = 0.62f))
                        }
                        IconButton(onClick = { showHistory = false }) { Icon(Icons.Default.Close, "Fermer", tint = Color.White) }
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        if (conversations.isEmpty() && !convLoadingMore) {
                            item { EmptyState("Aucune conversation", "Tes échanges IA apparaîtront ici.") }
                        }
                        itemsIndexed(conversations) { _, c ->
                            val id = c.str("id").ifEmpty { c.str("conversationId") }
                            val title = c.str("name").ifEmpty { c.str("title") }.ifEmpty { "Conversation ${id.take(8)}" }
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                                    .background(Color.White.copy(alpha = 0.045f)).clickable {
                                        showHistory = false
                                        scope.launch {
                                            conversationId = id
                                            conversationTitle = title
                                            val msgs = runCatching { api.aiConversation(id) }.getOrDefault(emptyList())
                                            messages = msgs.mapNotNull { m ->
                                                val role = m.str("role")
                                                val text = m.str("content").ifEmpty { m.str("text") }
                                                if (role !in listOf("user", "assistant") || text.isEmpty()) null else Triple(role, text, runCatching {
                                                    Instant.parse(m.str("timestamp")).toEpochMilli()
                                                }.getOrDefault(0L))
                                            }
                                        }
                                    }.padding(start = 12.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text(c.str("lastPromptDate").ifEmpty { c.str("updatedAt") }.ifEmpty { c.str("created_at") },
                                        fontSize = 10.sp, color = Color.White.copy(alpha = 0.55f), maxLines = 1)
                                }
                                IconButton(onClick = {
                                    scope.launch {
                                        runCatching { api.aiConversationDelete(id) }
                                        if (conversationId == id) { conversationId = null; conversationTitle = "Nouvelle conversation"; messages = emptyList() }
                                        loadConversations()
                                    }
                                }) { Icon(Icons.Default.DeleteOutline, "Supprimer $title", tint = Color.White.copy(alpha = 0.7f)) }
                            }
                        }
                        if (convHasMore) item {
                            TextButton(onClick = { scope.launch { loadMoreConversations() } }, enabled = !convLoadingMore, modifier = Modifier.fillMaxWidth()) {
                                Text(if (convLoadingMore) "Chargement…" else "Afficher les conversations précédentes", color = theme.accent)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPreferences) {
        AlertDialog(
            onDismissRequest = { showPreferences = false },
            title = { Text("Personnaliser les réponses") },
            text = {
                Column(Modifier.fillMaxWidth().height(440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiPreferencePicker("Approche", chatStyle, listOf("balanced" to "Adaptée à la question", "tutor" to "Pédagogique", "step_by_step" to "Pas à pas", "concise" to "Synthétique", "rigorous" to "Rigoureuse")) { chatStyle = it }
                    AiPreferencePicker("Niveau de détail", chatDetail, listOf("balanced" to "Équilibré", "short" to "Court", "detailed" to "Développé")) { chatDetail = it }
                    AiPreferencePicker("Langue", chatLanguage, listOf("auto" to "Suivre mon message", "fr" to "Français", "en" to "English")) { chatLanguage = it }
                    AiPreferencePicker("Présentation", chatPresentation, listOf("structured" to "Format structuré Lumaris", "simple" to "Épurée")) { chatPresentation = it }
                    OutlinedTextField(
                        value = chatCustomInstructions, onValueChange = { chatCustomInstructions = it.take(1600) },
                        label = { Text("Consignes personnelles") }, placeholder = { Text("Ex. explique les notions avant les calculs…") },
                        minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Ces préférences seront envoyées avec chaque message et synchronisées avec ton compte.", fontSize = 11.sp, color = Color.White.copy(alpha = 0.62f))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { api.workspacePrefPut("app.ai.chat", preferencesPayload()) }
                            .onSuccess { showPreferences = false }
                            .onFailure { error = "Préférences non enregistrées." }
                    }
                }) { Text("Enregistrer") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        chatStyle = "balanced"; chatDetail = "balanced"; chatLanguage = "auto"
                        chatPresentation = "structured"; chatCustomInstructions = ""
                    }) { Text("Réinitialiser") }
                    TextButton(onClick = { showPreferences = false }) { Text("Fermer") }
                }
            },
        )
    }

    if (showUsage) {
        Dialog(onDismissRequest = { showUsage = false }) {
            GlassCard(Modifier.fillMaxWidth().fillMaxHeight(0.78f), contentPadding = 16) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Utilisation IA", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Tokens enregistrés par la passerelle IA.", fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f))
                        }
                        IconButton(onClick = { showUsage = false }) { Icon(Icons.Default.Close, "Fermer", tint = Color.White) }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (usageLoading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = theme.accent) }
                    } else {
                        val daily = usage?.get("daily") as? JsonObject
                        val used = daily?.get("used")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                        val modelsUsed = ((usage?.get("models") as? kotlinx.serialization.json.JsonArray)?.mapNotNull { it as? JsonObject }
                            ?: emptyList()).filter { (it["consumption"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0) > 0 }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                UsageTile("Tokens utilisés", used.toString(), Modifier.weight(1f))
                                UsageTile("Modèles sollicités", modelsUsed.size.toString(), Modifier.weight(1f))
                            }
                            Text("Consommation par modèle", fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(top = 5.dp))
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (modelsUsed.isEmpty()) item { Text("Aucun modèle utilisé aujourd’hui.", color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp) }
                                itemsIndexed(modelsUsed) { _, item ->
                                    Row(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(10.dp)).padding(11.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(item.str("name").ifBlank { "Modèle IA" }, color = Color.White, fontSize = 13.sp)
                                        Text("${item["consumption"]?.jsonPrimitive?.contentOrNull ?: "0"} tokens", color = theme.accent, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(showUsage) {
        if (showUsage) {
            usageLoading = true
            usage = runCatching { api.aiUsage() }.getOrNull()
            usageLoading = false
        }
    }
}

private fun catLabel(c: String) = mapOf(
    "ai" to "IA", "search-web" to "Recherche web", "reasoning" to "Raisonnement",
    "pictures" to "Images", "basic" to "Standard",
)[c] ?: c

@Composable
private fun AiWelcome(accent: Color, onPrompt: (String) -> Unit) {
    GlassCard(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 18.dp), contentPadding = 18) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("LUMARIS · ASSISTANT IA", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text("Qu’est-ce qu’on explore ?", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Pose une question, demande une explication ou prépare une méthode de travail.", color = Color.White.copy(alpha = 0.68f), fontSize = 13.sp, lineHeight = 19.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 3.dp)) {
                WelcomePrompt("Expliquer une notion", "lightbulb", accent, onPrompt, Modifier.weight(1f))
                WelcomePrompt("Réviser avec des exemples", "school", accent, onPrompt, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WelcomePrompt(label: String, icon: String, accent: Color, onPrompt: (String) -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = { onPrompt(if (icon == "lightbulb") "Explique-moi une notion pas à pas" else "Aide-moi à réviser avec des exemples") }, modifier = modifier) {
        Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
            Text("Commencer →", color = accent, fontSize = 10.sp)
        }
    }
}

@Composable
private fun AiPreferencePicker(label: String, value: String, options: List<Pair<String, String>>, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.first == value }?.second ?: options.firstOrNull()?.second.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Box {
            TextButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(selected, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
                Text("⌄", color = Color.White.copy(alpha = 0.7f))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (key, title) -> DropdownMenuItem(text = { Text(title) }, onClick = { onChange(key); expanded = false }) }
            }
        }
    }
}

@Composable
private fun UsageTile(title: String, value: String, modifier: Modifier = Modifier) {
    GlassCard(modifier, contentPadding = 12) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
            Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private data class AiTextBlock(val title: String?, val text: String)

private fun aiTextBlocks(source: String): List<AiTextBlock> {
    val result = mutableListOf<AiTextBlock>()
    val plain = StringBuilder()
    var activeTitle: String? = null
    val block = StringBuilder()
    var inFence = false
    var fenceLanguage = ""
    fun flushPlain() {
        val value = plain.toString().trim()
        if (value.isNotEmpty()) result += AiTextBlock(null, value)
        plain.clear()
    }
    source.lines().forEach { line ->
        val trimmed = line.trim()
        if (!inFence && activeTitle == null && trimmed.startsWith(":::") && trimmed.length > 3) {
            flushPlain(); activeTitle = trimmed.drop(3).trim().ifBlank { "À retenir" }; block.clear()
        } else if (activeTitle != null && trimmed == ":::") {
            val value = block.toString().trim()
            if (value.isNotEmpty()) result += AiTextBlock(aiBlockTitle(activeTitle!!), value)
            activeTitle = null; block.clear()
        } else if (activeTitle != null) {
            block.appendLine(line)
        } else if (trimmed.startsWith("```") && !inFence) {
            flushPlain(); inFence = true; fenceLanguage = trimmed.removePrefix("```").trim(); block.clear()
        } else if (trimmed == "```" && inFence) {
            result += AiTextBlock(if (fenceLanguage.isBlank()) "Bloc de code" else "Code · $fenceLanguage", block.toString().trimEnd())
            block.clear(); inFence = false; fenceLanguage = ""
        } else if (inFence) block.appendLine(line)
        else plain.appendLine(line)
    }
    if (activeTitle != null && block.isNotEmpty()) result += AiTextBlock(aiBlockTitle(activeTitle!!), block.toString().trim())
    else if (inFence && block.isNotEmpty()) result += AiTextBlock("Code · $fenceLanguage", block.toString().trimEnd())
    else flushPlain()
    return result
}

private fun aiBlockTitle(value: String): String = when (value.lowercase()) {
    "copier", "copy", "acopier", "copyable" -> "Bloc à copier"
    "note", "important" -> "À retenir"
    "attention", "piege" -> "Attention"
    "exemple" -> "Exemple"
    "methode" -> "Méthode"
    "formule" -> "Formule"
    "definition" -> "Définition"
    "synthetise" -> "Synthèse"
    "astuce" -> "Astuce"
    else -> value.replaceFirstChar { it.uppercase() }
}

@Composable
private fun AiFormattedMessage(text: String) {
    val clipboard = LocalClipboardManager.current
    val generatedImage = remember(text) {
        if (!text.startsWith("data:image/")) null else runCatching {
            val bytes = Base64.decode(text.substringAfter(","), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
    if (generatedImage != null) {
        Image(generatedImage.asImageBitmap(), contentDescription = "Image générée par l’assistant",
            contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(360.dp))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        aiTextBlocks(text).forEach { block ->
            if (block.title != null) {
                Surface(color = Color.White.copy(alpha = 0.045f), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(block.title.uppercase(), color = Color(0xFFBFDFFF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { clipboard.setText(AnnotatedString(block.text)) }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) {
                                Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(12.dp), tint = Color.White.copy(alpha = 0.7f))
                                Spacer(Modifier.width(4.dp)); Text("Copier", fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f))
                            }
                        }
                        Text(block.text, color = Color.White, fontSize = 13.sp, lineHeight = 20.sp,
                            fontFamily = if (block.title.startsWith("Code")) FontFamily.Monospace else FontFamily.Default,
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()))
                    }
                }
            } else {
                block.text.lines().forEach { line ->
                    val trimmed = line.trimStart()
                    val isHeading = trimmed.startsWith("#")
                    val content = trimmed.trimStart('#', ' ')
                    val isList = content.startsWith("- ") || content.startsWith("* ") || Regex("^\\d+[.)] ").containsMatchIn(content)
                    val displayed = if (content.startsWith("- ") || content.startsWith("* ")) "• ${content.drop(2)}" else content
                    if (displayed.isNotBlank()) Text(
                        text = inlineAiText(displayed), color = Color.White.copy(alpha = 0.92f),
                        fontSize = if (isHeading) 16.sp else 13.sp,
                        lineHeight = if (isHeading) 22.sp else 20.sp,
                        fontWeight = if (isHeading) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.fillMaxWidth().padding(start = if (isList) 4.dp else 0.dp),
                    )
                }
            }
        }
    }
}

private fun inlineAiText(source: String): AnnotatedString {
    val pattern = Regex("(\\*\\*.+?\\*\\*|__.+?__|`[^`]+`|\\*[^*]+\\*|_[^_]+_|\\$[^$]+\\$)")
    return buildAnnotatedString {
        var offset = 0
        pattern.findAll(source).forEach { match ->
            append(source.substring(offset, match.range.first))
            val value = match.value
            when {
                value.startsWith("**") || value.startsWith("__") -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold)); append(value.substring(2, value.length - 2)); pop()
                }
                value.startsWith("`") || value.startsWith("$") -> {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, color = Color(0xFFBFEFFF))); append(value.substring(1, value.length - 1)); pop()
                }
                else -> { pushStyle(SpanStyle(fontStyle = FontStyle.Italic)); append(value.substring(1, value.length - 1)); pop() }
            }
            offset = match.range.last + 1
        }
        if (offset < source.length) append(source.substring(offset))
    }
}
