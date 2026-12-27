package com.lumaris.app.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/// Intelligence IA — mirrors AIView.swift: category + model pickers, chat
/// bubbles, conversation persisted server-side via /api/ai/*.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiScreen(api: ApiClient) {
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var categories by remember { mutableStateOf<JsonObject?>(null) }
    var category by remember { mutableStateOf("ai") }
    var model by remember { mutableStateOf("") }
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

    suspend fun loadCategories() {
        categories = runCatching { api.aiCategories() }.getOrNull()
        val cats = (categories?.get("categorizedModels") as? JsonObject)?.keys?.sorted() ?: emptyList()
        if (cats.isNotEmpty() && category !in cats) category = cats.first()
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

    fun modelsForCategory(): List<Pair<String, String>> {
        val arr = ((categories?.get("categorizedModels") as? JsonObject)?.get(category) as? kotlinx.serialization.json.JsonArray) ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val name = o.str("name"); val id = o.str("id")
            if (name.isEmpty()) null else name to (id.ifEmpty { name })
        }
    }

    fun effectiveModel(): String? {
        if (model.isNotEmpty()) return model
        return modelsForCategory().firstOrNull()?.second
    }

    private fun fmtTime(at: Long): String =
        DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        input = ""
        sending = true; error = null
        messages = messages + Triple("user", text, System.currentTimeMillis())
        sendJob = scope.launch {
            try {
                val backendCategory = mapOf("ai" to "basic", "search-web" to "search_web",
                    "reasoning" to "reasonning", "pictures" to "pictures")[category] ?: category
                val reply = api.aiChat(prompt = text, model = effectiveModel(),
                    category = backendCategory, conversationId = conversationId)
                reply.conversationId?.let { conversationId = it }
                messages = messages + Triple("assistant", reply.text.ifEmpty { "(réponse vide)" }, System.currentTimeMillis())
            } catch (e: CancellationException) {
                // Stop demandé : tronque l'échange côté serveur et retire le
                // message optimiste, comme sur le site.
                val cid = conversationId
                val lastUser = messages.indexOfLast { it.first == "user" }
                if (cid != null && lastUser >= 0) {
                    runCatching { api.aiTruncateConversation(cid, "user", messages[lastUser].second) }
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
                    title = { Text("Intelligence IA", fontWeight = FontWeight.Bold, color = Color.White) },
                    navigationIcon = {
                        IconButton(onClick = { showHistory = true }) {
                            Icon(Icons.Default.History, null, tint = Color.White)
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            scope.launch {
                                conversationId?.let { runCatching { api.aiConversationDelete(it) } }
                                conversationId = null; messages = emptyList()
                                loadConversations()
                            }
                        }) {
                            Icon(Icons.Default.Delete, null, tint = Color.White)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
                if (categories != null) {
                    // Category + model pickers
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        categoryNames.forEach { c ->
                            val selected = c == category
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) theme.accent else Color.White.copy(alpha = 0.14f))
                                    .clickable {
                                        category = c; model = ""
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Text(catLabel(c), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.White else Color.White)
                            }
                        }
                    }
                    val models = modelsForCategory()
                    if (models.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            models.forEach { (name, id) ->
                                val selected = id == effectiveModel()
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) theme.accentStrong else Color.White.copy(alpha = 0.14f))
                                        .clickable { model = id }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                ) {
                                    Text(name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                        color = Color.White, maxLines = 1)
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
                            EmptyState("Intelligence IA", "Pose une question — le modèle choisi te répond.")
                        }
                    }
                    itemsIndexed(messages) { i, (role, text, at) ->
                        val isUser = role == "user"
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(horizontalAlignment = if (isUser) Alignment.End else Alignment.Start) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 320.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (isUser) theme.accent else Color.White.copy(alpha = 0.14f))
                                        .padding(12.dp),
                                ) {
                                    Text(text, fontSize = 14.sp, color = Color.White)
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
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Message…") },
                        minLines = 1, maxLines = 5,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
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
                            if (sending) "Arrêter" else "Envoyer",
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
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("Conversations") },
            text = {
                Column {
                    if (conversations.isEmpty()) Text("Aucune conversation enregistrée.", color = Color.White.copy(alpha = 0.7f))
                    conversations.forEach { c ->
                        val id = c.str("id").ifEmpty { c.str("conversationId") }
                        TextButton(onClick = {
                            showHistory = false
                            scope.launch {
                                conversationId = id
                                val msgs = runCatching { api.aiConversation(id) }.getOrDefault(emptyList())
                                messages = msgs.mapNotNull { m ->
                                    val role = m.str("role")
                                    val text = m.str("content").ifEmpty { m.str("text") }
                                    if (text.isEmpty()) null else Triple(role, text, runCatching {
                                        Instant.parse(m.str("timestamp")).toEpochMilli()
                                    }.getOrDefault(0L))
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(c.str("name").ifEmpty { c.str("title") }.ifEmpty { id.take(12) }, color = Color.White, fontSize = 14.sp)
                                Text(c.str("created_at").ifEmpty { c.str("timestamp") }, fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
                            }
                        }
                    }
                    if (convHasMore) {
                        TextButton(
                            onClick = { scope.launch { loadMoreConversations() } },
                            enabled = !convLoadingMore,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (convLoadingMore) "Chargement…" else "Voir plus", color = Color.White.copy(alpha = 0.8f))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistory = false }) { Text("Fermer") } },
        )
    }
}

private fun catLabel(c: String) = mapOf(
    "ai" to "IA", "search-web" to "Recherche web", "reasoning" to "Raisonnement",
    "pictures" to "Images", "basic" to "Standard",
)[c] ?: c
