package com.lumaris.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lumaris.app.core.AppTheme
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.Row
import com.lumaris.app.core.Store
import com.lumaris.app.core.bool
import com.lumaris.app.core.date
import com.lumaris.app.core.fmtDate
import com.lumaris.app.core.int
import com.lumaris.app.core.str
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// MARK: - Subjects list

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectsScreen(store: Store) {
    val state by store.state.collectAsState()
    val theme = LocalAppTheme.current
    var selectedSubject by remember { mutableStateOf<Row?>(null) }
    var selectedChapter by remember { mutableStateOf<Row?>(null) }
    var newSubject by remember { mutableStateOf(false) }
    var newChapterFor by remember { mutableStateOf<Int?>(null) }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Matières", fontWeight = FontWeight.Bold, color = Color.White) },
                    actions = {
                        IconButton(onClick = { newSubject = true }) {
                            Icon(Icons.Default.Add, null, tint = Color.White)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            if (state.subjects.isEmpty() && !state.isLoading) {
                EmptyState("Aucune matière", "Créez votre première matière avec +.")
            } else {
                LazyColumn(
                    modifier = Modifier.padding(padding).fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.subjects, key = { it.int("subject_id") }) { s ->
                        val chs = store.chaptersOf(s.int("subject_id"))
                        GlassCard(modifier = Modifier.clickable { selectedSubject = s }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(theme.accent.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        s.str("subject_name").take(1).uppercase(),
                                        fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White,
                                    )
                                }
                                Column {
                                    Text(s.str("subject_name"), fontWeight = FontWeight.Medium, color = Color.White)
                                    Text("${chs.size} chapitre${if (chs.size > 1) "s" else ""}", fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedSubject?.let { s ->
        Dialog(onDismissRequest = { selectedSubject = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            SubjectDetailScreen(
                store = store,
                subject = s,
                onClose = { selectedSubject = null },
                onPickChapter = { ch ->
                    selectedSubject = null
                    selectedChapter = ch
                },
                onNewChapter = { newChapterFor = s.int("subject_id") },
            )
        }
    }
    selectedChapter?.let { c ->
        Dialog(onDismissRequest = { selectedChapter = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            ChapterDetailScreen(store = store, chapter = c, onClose = { selectedChapter = null })
        }
    }
    if (newSubject) {
        Dialog(onDismissRequest = { newSubject = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            SubjectEditorScreen(store = store, subject = null, onDone = { newSubject = false })
        }
    }
    newChapterFor?.let { sid ->
        Dialog(onDismissRequest = { newChapterFor = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            ChapterEditorScreen(store = store, chapter = null, subjectId = sid, onDone = { newChapterFor = null })
        }
    }
}

// MARK: - Subject detail

@Composable
fun SubjectDetailScreen(
    store: Store,
    subject: Row,
    onClose: () -> Unit,
    onPickChapter: (Row?) -> Unit,
    onNewChapter: () -> Unit,
) {
    val state by store.state.collectAsState()
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var createQuiz by remember { mutableStateOf(false) }
    val chapters = store.chaptersOf(subject.int("subject_id"))

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(subject.str("subject_name"), color = Color.White, maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = { onPickChapter(null) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
                        }
                    },
                    actions = {
                        var menuOpen by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, null, tint = Color.White)
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Modifier") }, onClick = { editing = true; menuOpen = false })
                                DropdownMenuItem(text = { Text("Supprimer", color = Color(0xFFEF5350)) }, onClick = { confirmDelete = true; menuOpen = false })
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DetailLine("Nom", subject.str("subject_name"))
                        if (subject.str("ed_subject_code").isNotEmpty()) DetailLine("Code ED", subject.str("ed_subject_code"))
                    }
                }

                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Chapitres (${chapters.size})", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                        chapters.forEach { c ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPickChapter(c) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(c.str("lesson_name"), color = Color.White, fontSize = 15.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (c.bool("awaiting_evaluation")) {
                                            Text("En attente d'évaluation", fontSize = 10.sp, color = Color(0xFFFFA726))
                                        }
                                        val fc = flashcardsOf(c).size
                                        if (fc > 0) {
                                            Text("$fc flashcards", fontSize = 10.sp, color = theme.accent)
                                        }
                                    }
                                }
                                c.date("tests_date")?.let {
                                    Text("Test : ${fmtDate(it)}", fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.4f))
                            }
                        }
                        OutlinedButton(onClick = onNewChapter, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ajouter un chapitre")
                        }
                        OutlinedButton(onClick = { createQuiz = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.SportsEsports, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Créer un LumaQuiz")
                        }
                    }
                }
            }
        }
    }

    if (editing) {
        SubjectEditorScreen(store = store, subject = subject, onDone = { editing = false })
    }
    if (createQuiz) {
        LumaQuizCreateDialog(store.api, subject, chapters, onClose = { createQuiz = false })
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer la matière ?") },
            text = { Text("La matière et ses chapitres seront supprimés.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        runCatching { store.deleteSubject(subject.int("subject_id")) }
                        onClose()
                    }
                }) { Text("Supprimer", color = Color(0xFFEF5350)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

// MARK: - Chapter detail

/// Parse the `flashcards` JSON column → [{front, back, ...}].
fun flashcardsOf(chapter: Row): List<Row> {
    val raw = chapter.str("flashcards")
    if (raw.isEmpty() || raw == "[]") return emptyList()
    return try {
        val el = kotlinx.serialization.json.Json.parseToJsonElement(raw)
        val obj = el as? JsonObject
        val cards = (obj?.get("cards") as? JsonArray)?.toList()
            ?: (el as? JsonArray)?.toList()
            ?: emptyList()
        cards.mapNotNull { it as? JsonObject }
    } catch (_: Exception) { emptyList() }
}

@Composable
fun ChapterDetailScreen(store: Store, chapter: Row, onClose: () -> Unit) {
    val state by store.state.collectAsState()
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var createQuiz by remember { mutableStateOf(false) }
    val subject = state.subjects.firstOrNull { it.int("subject_id") == chapter.int("subject_id") }
    val subjectChapters = store.chaptersOf(chapter.int("subject_id"))
    var revealed by remember { mutableStateOf(setOf<Int>()) }
    val fcCards = remember(chapter) { flashcardsOf(chapter) }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Chapitre", color = Color.White) },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
                        }
                    },
                    actions = {
                        var menuOpen by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, null, tint = Color.White)
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Modifier") }, onClick = { editing = true; menuOpen = false })
                                DropdownMenuItem(text = { Text("Supprimer", color = Color(0xFFEF5350)) }, onClick = { confirmDelete = true; menuOpen = false })
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(chapter.str("lesson_name"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        if (chapter.bool("awaiting_evaluation")) {
                            Text("Évaluation attendue", fontSize = 11.sp, color = Color(0xFFFFA726))
                        }
                    }
                }

                if (subject != null) {
                    OutlinedButton(onClick = { createQuiz = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.SportsEsports, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Créer un LumaQuiz sur ce chapitre")
                    }
                }

                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Infos", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                        DetailLine("Matière", store.subjectName(chapter.int("subject_id")))
                        chapter.date("session_date")?.let { DetailLine("Séance", fmtDate(it)) }
                        chapter.date("tests_date")?.let { DetailLine("Prochain test", fmtDate(it)) }
                    }
                }

                if (chapter.str("teacher_notes").isNotEmpty()) {
                    GlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Notes de la prof", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                            Text(chapter.str("teacher_notes"), color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
                        }
                    }
                }
                if (chapter.str("body").isNotEmpty()) {
                    GlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Cours", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                            Text(chapter.str("body"), color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
                        }
                    }
                }
                if (chapter.str("raw_lessons").isNotEmpty()) {
                    GlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Support de cours", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                            Text(chapter.str("raw_lessons"), color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                        }
                    }
                }

                if (fcCards.isNotEmpty()) {
                    GlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Flashcards (${fcCards.size}) — touchez pour retourner", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                            fcCards.forEachIndexed { i, card ->
                                val isRevealed = revealed.contains(i)
                                GlassCard(contentPadding = 12, modifier = Modifier.clickable {
                                    revealed = if (isRevealed) revealed - i else revealed + i
                                }) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("Carte ${i + 1}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.accent)
                                            card.optStr("kind")?.let { Text(it, fontSize = 10.sp, color = Color.White.copy(alpha = 0.6f)) }
                                        }
                                        Text(card.str("front"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        if (isRevealed) {
                                            androidx.compose.material3.HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
                                            Text(card.str("back"), color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editing) {
        ChapterEditorScreen(store = store, chapter = chapter, onDone = { editing = false })
    }
    if (createQuiz && subject != null) {
        LumaQuizCreateDialog(store.api, subject, subjectChapters, chapter, onClose = { createQuiz = false })
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer ce chapitre ?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        runCatching { store.deleteChapter(chapter.int("lesson_id")) }
                        onClose()
                    }
                }) { Text("Supprimer", color = Color(0xFFEF5350)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

// MARK: - Subject editor

@Composable
fun SubjectEditorScreen(store: Store, subject: Row?, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var edCode by remember { mutableStateOf("") }
    var edName by remember { mutableStateOf("") }
    var comments by remember { mutableStateOf("") }
    var teacherNotes by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val isNew = subject == null

    remember(subject) {
        subject?.let {
            name = it.str("subject_name"); edCode = it.str("ed_subject_code")
            edName = it.str("ed_subject_name"); comments = it.str("comments")
            teacherNotes = it.str("teacher_notes")
        }
        Unit
    }

    fun save() {
        if (busy) return
        busy = true; error = null
        val fields = buildJsonObject {
            put("subject_name", name.trim()); put("ed_subject_code", edCode)
            put("ed_subject_name", edName); put("comments", comments)
            put("teacher_notes", teacherNotes)
        }
        scope.launch {
            try {
                if (isNew) store.createSubject(fields)
                else subject?.let { store.updateSubject(it.int("subject_id"), fields) }
                onDone()
            } catch (e: Exception) { error = e.message } finally { busy = false }
        }
    }

    ThemedBackground {
        EditorScaffold(title = if (isNew) "Nouvelle matière" else "Modifier la matière", onClose = onDone,
            onSave = { save() }, canSave = !busy && name.isNotBlank(), busy = busy) {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Matière", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                    OutlinedTextField(name, { name = it }, label = { Text("Nom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(edCode, { edCode = it }, label = { Text("Code ED") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(edName, { edName = it }, label = { Text("Nom ED") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Notes", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                    OutlinedTextField(comments, { comments = it }, label = { Text("Commentaires") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(teacherNotes, { teacherNotes = it }, label = { Text("Notes de la prof — attentes & style de test") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
                }
            }
            error?.let { Text(it, color = Color(0xFFEF5350), fontSize = 13.sp) }
        }
    }
}

// MARK: - Chapter editor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterEditorScreen(store: Store, chapter: Row?, subjectId: Int = 0, onDone: () -> Unit) {
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var subject by remember { mutableIntStateOf(0) }
    var desc by remember { mutableStateOf("") }
    var teacherNotes by remember { mutableStateOf("") }
    var bodyText by remember { mutableStateOf("") }
    var hasTest by remember { mutableStateOf(false) }
    var testDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var hasSession by remember { mutableStateOf(false) }
    var sessionDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var awaitingEval by remember { mutableStateOf(false) }
    var isYearly by remember { mutableStateOf(false) }
    var showTestPicker by remember { mutableStateOf(false) }
    var showSessionPicker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val isNew = chapter == null

    remember(chapter, subjectId) {
        if (chapter != null) {
            name = chapter.str("lesson_name"); subject = chapter.int("subject_id")
            desc = chapter.str("lesson_description"); teacherNotes = chapter.str("teacher_notes")
            bodyText = chapter.str("body")
            awaitingEval = chapter.bool("awaiting_evaluation"); isYearly = chapter.bool("is_yearly")
            chapter.date("tests_date")?.let { hasTest = true; testDate = it.time }
            chapter.date("session_date")?.let { hasSession = true; sessionDate = it.time }
        } else {
            subject = subjectId
        }
        Unit
    }

    val dayFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    fun save() {
        if (busy) return
        busy = true; error = null
        val fields = buildJsonObject {
            put("lesson_name", name.trim()); put("subject_id", subject)
            put("lesson_description", desc); put("teacher_notes", teacherNotes)
            put("body", bodyText)
            put("awaiting_evaluation", if (awaitingEval) 1 else 0)
            put("is_yearly", if (isYearly) 1 else 0)
            put("tests_date", if (hasTest) dayFmt.format(Date(testDate)) else "")
            put("session_date", if (hasSession) dayFmt.format(Date(sessionDate)) else "")
        }
        scope.launch {
            try {
                if (isNew) store.createChapter(fields)
                else chapter?.let { store.updateChapter(it.int("lesson_id"), fields) }
                onDone()
            } catch (e: Exception) { error = e.message } finally { busy = false }
        }
    }

    ThemedBackground {
        EditorScaffold(title = if (isNew) "Nouveau chapitre" else "Modifier le chapitre", onClose = onDone,
            onSave = { save() }, canSave = !busy && name.isNotBlank() && subject != 0, busy = busy) {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Chapitre", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                    OutlinedTextField(name, { name = it }, label = { Text("Nom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    // Subject picker (simple dropdown)
                    var subjExpanded by remember { mutableStateOf(false) }
                    val subjDisplay = state.subjects.firstOrNull { it.int("subject_id") == subject }?.str("subject_name") ?: "—"
                    androidx.compose.material3.ExposedDropdownMenuBox(expanded = subjExpanded, onExpandedChange = { subjExpanded = it }) {
                        OutlinedTextField(
                            value = subjDisplay, onValueChange = {}, readOnly = true,
                            label = { Text("Matière") },
                            trailingIcon = { androidx.compose.material3.ExposedDropdownMenuDefaults.TrailingIcon(subjExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(),
                        )
                        androidx.compose.material3.ExposedDropdownMenu(expanded = subjExpanded, onDismissRequest = { subjExpanded = false }) {
                            state.subjects.forEach { s ->
                                DropdownMenuItem(text = { Text(s.str("subject_name")) }, onClick = { subject = s.int("subject_id"); subjExpanded = false })
                            }
                        }
                    }
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                }
            }
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Dates", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                    SwitchRow("Date de séance", hasSession) { hasSession = it }
                    if (hasSession) OutlinedButton(onClick = { showSessionPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(dayFmt.format(Date(sessionDate)))
                    }
                    SwitchRow("Prochain test", hasTest) { hasTest = it }
                    if (hasTest) OutlinedButton(onClick = { showTestPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(dayFmt.format(Date(testDate)))
                    }
                    SwitchRow("En attente d'évaluation", awaitingEval) { awaitingEval = it }
                    SwitchRow("Annuel", isYearly) { isYearly = it }
                }
            }
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Notes", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                    OutlinedTextField(teacherNotes, { teacherNotes = it }, label = { Text("Notes de la prof — attentes & style de test") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
                }
            }
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cours", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                    OutlinedTextField(bodyText, { bodyText = it }, label = { Text("Corps du cours") }, minLines = 5, maxLines = 12, modifier = Modifier.fillMaxWidth())
                }
            }
            error?.let { Text(it, color = Color(0xFFEF5350), fontSize = 13.sp) }
        }
    }

    if (showTestPicker) {
        val dpState = rememberDatePickerState(initialSelectedDateMillis = testDate)
        DatePickerDialog(onDismissRequest = { showTestPicker = false },
            confirmButton = { TextButton(onClick = { dpState.selectedDateMillis?.let { testDate = it }; showTestPicker = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { showTestPicker = false }) { Text("Annuler") } }) {
            DatePicker(state = dpState)
        }
    }
    if (showSessionPicker) {
        val dpState = rememberDatePickerState(initialSelectedDateMillis = sessionDate)
        DatePickerDialog(onDismissRequest = { showSessionPicker = false },
            confirmButton = { TextButton(onClick = { dpState.selectedDateMillis?.let { sessionDate = it }; showSessionPicker = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { showSessionPicker = false }) { Text("Annuler") } }) {
            DatePicker(state = dpState)
        }
    }
}

// MARK: - Shared editor scaffold

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScaffold(
    title: String,
    onClose: () -> Unit,
    onSave: () -> Unit,
    canSave: Boolean,
    busy: Boolean,
    content: @Composable () -> Unit,
) {
    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title, color = Color.White) },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
                        }
                    },
                    actions = {
                        TextButton(onClick = onSave, enabled = canSave) {
                            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalAppTheme.current.accent)
                            else Text("Enregistrer", color = LocalAppTheme.current.accent, fontWeight = FontWeight.Bold)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) { content() }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.weight(0.4f))
        Text(value.ifEmpty { "—" }, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(0.6f))
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
