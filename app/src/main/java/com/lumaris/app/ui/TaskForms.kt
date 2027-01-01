package com.lumaris.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.Row
import com.lumaris.app.core.Store
import com.lumaris.app.core.bool
import com.lumaris.app.core.date
import com.lumaris.app.core.dueDate
import com.lumaris.app.core.isDone
import com.lumaris.app.core.fmtDate
import com.lumaris.app.core.fmtDateTime
import com.lumaris.app.core.fmtDuration
import com.lumaris.app.core.int
import com.lumaris.app.core.str
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// MARK: - Task detail

@Composable
fun TaskDetailScreen(
    store: Store,
    api: ApiClient,
    entry: Pair<String, Row>,
    onClose: () -> Unit,
) {
    val state by store.state.collectAsState()
    val fieldVisibility = state.taskFieldVisibility
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    val (table, row) = entry
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun freqLabel(f: String) = mapOf(
        "daily" to "Quotidien", "weekly" to "Hebdomadaire", "monthly" to "Mensuel",
        "yearly" to "Annuel", "custom" to "Personnalisé",
    )[f] ?: f

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Tâche", color = Color.White) },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            scope.launch { runCatching { store.toggleDone(table, row.int("task_id")) } }
                        }) {
                            Icon(
                                if (row.isDone(table)) Icons.Default.CheckCircle else Icons.Default.Circle,
                                null, tint = Color.White,
                            )
                        }
                        IconButton(onClick = { editing = true }) {
                            Icon(Icons.Default.Edit, null, tint = Color.White)
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Default.Delete, null, tint = Color(0xFFEF5350))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            row.str("title").ifEmpty { "Sans titre" },
                            fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                        )
                        if (row.isDone(table)) {
                            Text("Fait", color = Color(0xFF4CAF50), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                val showSchedule = fieldVisibility["remind_date"] != false ||
                    fieldVisibility["frequency"] != false || fieldVisibility["duration"] != false
                if (showSchedule) GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Échéance", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                        if (fieldVisibility["remind_date"] != false) DetailRow("Date", fmtDateTime(row.dueDate(table)))
                        if (fieldVisibility["frequency"] != false && row.str("frequency").isNotEmpty()) DetailRow("Fréquence", freqLabel(row.str("frequency")))
                        val dur = fmtDuration(row.int("duration"))
                        if (fieldVisibility["duration"] != false && dur.isNotEmpty()) DetailRow("Durée estimée", dur)
                    }
                }

                val showLinks = fieldVisibility["subject_id"] != false ||
                    fieldVisibility["chapter_id"] != false || fieldVisibility["linked_action"] != false ||
                    fieldVisibility["methods_id"] != false || fieldVisibility["learn_method"] != false
                if (showLinks) GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Liens", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                        if (fieldVisibility["subject_id"] != false && row.int("subject_id") > 0) DetailRow("Matière", store.subjectName(row.int("subject_id")))
                        if (fieldVisibility["chapter_id"] != false && row.int("chapter_id") > 0) DetailRow("Chapitre", store.chapterName(row.int("chapter_id")))
                        if (fieldVisibility["methods_id"] != false && row.int("methods_id") > 0) {
                            store.methodOptions().firstOrNull { it.id == row.int("methods_id") }
                                ?.let { DetailRow("Méthode", it.name) }
                        }
                        if (fieldVisibility["learn_method"] != false && row.str("learn_method").isNotEmpty()) {
                            DetailRow("Méthode d’apprentissage", Store.learnMethodOptions.firstOrNull { it.first == row.str("learn_method") }?.second ?: row.str("learn_method"))
                        }
                        if (fieldVisibility["linked_action"] != false && row.str("linked_action").isNotEmpty()) {
                            val action = row.str("linked_action")
                            DetailRow("Action", Store.linkedActionOptions.firstOrNull { it.first == action }?.second ?: action)
                        }
                        if ((fieldVisibility["subject_id"] != false && row.int("subject_id") == 0) &&
                            (fieldVisibility["chapter_id"] != false && row.int("chapter_id") == 0) &&
                            (fieldVisibility["linked_action"] != false && row.str("linked_action").isEmpty())) {
                            Text("—", color = Color.White.copy(alpha = 0.5f))
                        }
                    }
                }

                if (fieldVisibility["text_body"] != false && row.str("text_body").isNotEmpty()) {
                    GlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Détails", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                            Text(row.str("text_body"), color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
                        }
                    }
                }
                if (fieldVisibility["comments"] != false && row.str("comments").isNotEmpty()) {
                    GlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Commentaires", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                            Text(row.str("comments"), color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }

    if (editing) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { editing = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            TaskEditorScreen(store = store, table = table, row = row, onDone = { editing = false; onClose() })
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer ?") },
            text = { Text("La tâche sera déplacée dans la corbeille.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        runCatching { store.deleteTask(table, row.int("task_id")) }
                        onClose()
                    }
                }) { Text("Supprimer", color = Color(0xFFEF5350)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.weight(0.4f))
        Text(value.ifEmpty { "—" }, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(0.6f))
    }
}

// MARK: - Task editor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorScreen(
    store: Store,
    table: String,
    row: Row?,
    onDone: () -> Unit,
) {
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf("") }
    var bodyText by remember { mutableStateOf("") }
    var comments by remember { mutableStateOf("") }
    var isDone by remember { mutableStateOf(false) }
    var isHomework by remember { mutableStateOf(false) }
    var allowLumaToDoIt by remember { mutableStateOf(false) }
    var pushTasks by remember { mutableStateOf(false) }
    var remind by remember { mutableStateOf(false) }
    var hasDate by remember { mutableStateOf(false) }
    var remindDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var subjectId by remember { mutableIntStateOf(0) }
    var chapterId by remember { mutableIntStateOf(0) }
    var methodId by remember { mutableIntStateOf(0) }
    var priorityId by remember { mutableIntStateOf(0) }
    var attentionId by remember { mutableIntStateOf(0) }
    var flagId by remember { mutableIntStateOf(0) }
    var labelId by remember { mutableIntStateOf(0) }
    var linkedAction by remember { mutableStateOf("") }
    var learnMethod by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf("") }
    var durHours by remember { mutableIntStateOf(0) }
    var durMinutes by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val freqOptions = listOf("" to "Aucune", "daily" to "Quotidien", "weekly" to "Hebdomadaire", "monthly" to "Mensuel", "yearly" to "Annuel", "custom" to "Personnalisé")
    val actions = Store.linkedActionOptions

    val isNew = row == null
    val taskTable = if (isNew) {
        if (table == "events" || table == "repeat_events") table else "tasks"
    } else table

    // Load existing row once
    remember(row) {
        row?.let { r ->
            title = r.str("title"); bodyText = r.str("text_body"); comments = r.str("comments")
            isDone = r.isDone(table); isHomework = r.bool("is_homework")
            allowLumaToDoIt = r.bool("allow_luma_to_do_it")
            pushTasks = r.bool("push_tasks"); remind = r.bool("remind")
            subjectId = r.int("subject_id"); chapterId = r.int("chapter_id")
            methodId = r.int("methods_id"); priorityId = r.int("priority_id")
            attentionId = r.int("attention_level_id"); flagId = r.int("flags_id")
            labelId = r.int("labels_id"); linkedAction = r.str("linked_action")
            learnMethod = r.str("learn_method")
            frequency = r.str("frequency")
            val totalDur = r.int("duration")
            durHours = totalDur / 60; durMinutes = totalDur % 60
            r.date("remind_date")?.let { hasDate = true; remindDate = it.time }
        }
        Unit
    }

    fun fields(): JsonObject {
        val f = buildJsonObject {
            put("title", title.trim())
            put("text_body", bodyText)
            put("comments", comments)
            if (!table.contains("repeat")) put("is_done", if (isDone) 1 else 0)
            put("is_homework", if (isHomework) 1 else 0)
            if (taskTable == "tasks" || taskTable == "repeat_tasks") {
                put("allow_luma_to_do_it", if (allowLumaToDoIt) 1 else 0)
            }
            put("push_tasks", if (pushTasks) 1 else 0)
            put("remind", if (remind) 1 else 0)
            put("subject_id", subjectId)
            put("chapter_id", chapterId)
            put("methods_id", methodId)
            put("priority_id", priorityId)
            put("attention_level_id", attentionId)
            put("flags_id", flagId)
            put("labels_id", labelId)
            put("linked_action", linkedAction)
            put("learn_method", learnMethod)
            put("frequency", frequency)
            put("duration", durHours * 60 + durMinutes)
            if (hasDate) {
                put("remind_date", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                    .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(remindDate)))
            } else {
                put("remind_date", "")
            }
        }
        // Hidden fields are omitted from the patch so saving another field
        // cannot overwrite data that this screen deliberately does not edit.
        val hiddenKeys = Store.taskFieldOptions.mapNotNull { (preferenceKey, _) ->
            if (state.taskFieldVisibility[preferenceKey] == false) {
                if (preferenceKey == "reminder") "remind" else preferenceKey
            } else null
        }.toSet()
        return JsonObject(f.filterKeys { it !in hiddenKeys })
    }

    fun save() {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try {
                if (isNew) {
                    store.createTask(taskTable, fields())
                } else if (row != null) {
                    store.updateTask(table, row.int("task_id"), fields())
                }
                onDone()
            } catch (e: Exception) {
                error = e.message
            } finally { busy = false }
        }
    }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (isNew) "Nouvelle tâche" else "Modifier", color = Color.White) },
                    navigationIcon = {
                        IconButton(onClick = onDone) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
                        }
                    },
                    actions = {
                        TextButton(onClick = { save() }, enabled = !busy && title.isNotBlank()) {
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
            ) {
                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Tâche", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                        OutlinedTextField(title, { title = it }, label = { Text("Titre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        if (state.taskFieldVisibility["text_body"] != false) OutlinedTextField(bodyText, { bodyText = it }, label = { Text("Détails") }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth())
                        if (!table.contains("repeat")) SwitchRow("Terminée", isDone) { isDone = it }
                        if (state.taskFieldVisibility["is_homework"] != false) SwitchRow("Devoir", isHomework) { isHomework = it }
                        if ((taskTable == "tasks" || taskTable == "repeat_tasks") && state.taskFieldVisibility["allow_luma_to_do_it"] != false) {
                            SwitchRow("Luma peut s’en charger", allowLumaToDoIt) { allowLumaToDoIt = it }
                            Text("Autorise Luma à réaliser l’action décrite par cette tâche. Cela ne la marque pas comme terminée.", color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp)
                        }
                        if (state.taskFieldVisibility["push_tasks"] != false) SwitchRow("Notifications push", pushTasks) { pushTasks = it }
                    }
                }

                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Planification", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                        if (state.taskFieldVisibility["remind_date"] != false) SwitchRow("Date d'échéance", hasDate) { hasDate = it }
                        if (state.taskFieldVisibility["remind_date"] != false && hasDate) {
                            OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(fmtDateTime(Date(remindDate)))
                            }
                        }
                        if (state.taskFieldVisibility["reminder"] != false) SwitchRow("Rappel actif", remind) { remind = it }
                        if (state.taskFieldVisibility["frequency"] != false) LookupDropdown("Fréquence", frequency, freqOptions) { frequency = it }
                        if (state.taskFieldVisibility["duration"] != false) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                durHours.toString(), { durHours = it.toIntOrNull()?.coerceIn(0, 99) ?: 0 },
                                label = { Text("Heures") }, singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                durMinutes.toString(), { durMinutes = it.toIntOrNull()?.coerceIn(0, 59) ?: 0 },
                                label = { Text("Minutes") }, singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Organisation", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                        if (state.taskFieldVisibility["subject_id"] != false) LookupDropdown("Matière", subjectId, listOf(0 to "—") + state.subjects.map { it.int("subject_id") to it.str("subject_name") }) { subjectId = it; if (chapterId != 0) chapterId = 0 }
                        if (state.taskFieldVisibility["chapter_id"] != false) LookupDropdown(
                            "Chapitre", chapterId,
                            listOf(0 to "—") + state.chapters.filter { subjectId == 0 || it.int("subject_id") == subjectId }
                                .map { it.int("lesson_id") to it.str("lesson_name") },
                        ) { chapterId = it }
                        if (state.taskFieldVisibility["methods_id"] != false) LookupDropdown("Méthode", methodId, listOf(0 to "—") + store.methodOptions().map { it.id to it.name }) { methodId = it }
                        if (state.taskFieldVisibility["learn_method"] != false) LookupDropdown("Méthode d’apprentissage", learnMethod, listOf("" to "Aucune méthode") + Store.learnMethodOptions) { learnMethod = it }
                        if (state.taskFieldVisibility["priority_id"] != false) LookupDropdown("Priorité", priorityId, listOf(0 to "—") + store.lookupOptions("priorities", idKey = "priority_id").map { it.id to it.name.ifEmpty { "Priorité ${it.id}" } }) { priorityId = it }
                        if (state.taskFieldVisibility["attention_level_id"] != false) LookupDropdown("Attention", attentionId, listOf(0 to "—") + store.lookupOptions("attention", idKey = "attention_level_id").map { it.id to it.name.ifEmpty { "Attention ${it.id}" } }) { attentionId = it }
                        if (state.taskFieldVisibility["flags_id"] != false) LookupDropdown("Drapeau", flagId, listOf(0 to "—") + store.lookupOptions("flags", idKey = "flag_id").map { it.id to it.name.ifEmpty { "Drapeau ${it.id}" } }) { flagId = it }
                        if (state.taskFieldVisibility["labels_id"] != false) LookupDropdown("Étiquette", labelId, listOf(0 to "—") + store.lookupOptions("labels", idKey = "label_id").map { it.id to it.name.ifEmpty { "Étiquette ${it.id}" } }) { labelId = it }
                        if (state.taskFieldVisibility["linked_action"] != false) LookupDropdown("Action liée", linkedAction, actions) { linkedAction = it }
                    }
                }

                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Notes", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                        if (state.taskFieldVisibility["comments"] != false) OutlinedTextField(comments, { comments = it }, label = { Text("Commentaires") }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth())
                    }
                }

                error?.let { Text(it, color = Color(0xFFEF5350), fontSize = 13.sp) }
            }
        }
    }

    if (showDatePicker) {
        val dpState = rememberDatePickerState(initialSelectedDateMillis = remindDate)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dpState.selectedDateMillis?.let { remindDate = it }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Annuler") } },
        ) { DatePicker(state = dpState) }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> LookupDropdown(
    label: String,
    value: T,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val display = options.firstOrNull { it.first == value }?.second
        ?: if (value.toString() == "0" || value.toString().isEmpty()) "—" else value.toString()
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = display,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (v, name) ->
                DropdownMenuItem(text = { Text(name.ifEmpty { "—" }) }, onClick = { onSelect(v); expanded = false })
            }
        }
    }
}
