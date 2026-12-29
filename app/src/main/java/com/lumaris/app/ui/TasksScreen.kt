package com.lumaris.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.AppTheme
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.Row
import com.lumaris.app.core.Store
import com.lumaris.app.core.asArray
import com.lumaris.app.core.bool
import com.lumaris.app.core.date
import com.lumaris.app.core.dueDate
import com.lumaris.app.core.isDone
import com.lumaris.app.core.fmtDate
import com.lumaris.app.core.fmtDayTitle
import com.lumaris.app.core.fmtDuration
import com.lumaris.app.core.int
import com.lumaris.app.core.optStr
import com.lumaris.app.core.str
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Calendar
import java.util.Date

typealias TaskEntry = Pair<String, Row>

// MARK: - Tasks screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(store: Store, api: ApiClient, initialFilter: Int = 1, startNewTask: Boolean = false) {
    val state by store.state.collectAsState()
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var filter by rememberSaveable { mutableIntStateOf(initialFilter) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<TaskEntry?>(null) }
    var editingNew by remember { mutableStateOf(startNewTask) }

    // Grouping / sorting — persisted in SharedPreferences like @AppStorage.
    val prefs = remember { context.getSharedPreferences("lumaris_prefs", android.content.Context.MODE_PRIVATE) }
    var groupBy by remember { mutableStateOf(prefs.getString("taskGroupBy", "due") ?: "due") }
    var sortBy by remember { mutableStateOf(prefs.getString("taskSortBy", "date") ?: "date") }
    var sortDir by remember { mutableIntStateOf(prefs.getInt("taskSortDir", 1)) }

    val filters = listOf("Aujourd'hui", "Toutes", "Corbeille")
    val groupOptions = listOf(
        "due" to "Échéance", "subject" to "Matière", "priority" to "Priorité",
        "label" to "Étiquette", "type" to "Type", "path" to "Dossier", "none" to "Aucun",
    ).filter { (key, _) ->
        val field = mapOf("due" to "remind_date", "subject" to "subject_id", "priority" to "priority_id", "label" to "labels_id", "type" to "type_id", "path" to "path")[key]
        field == null || state.taskFieldVisibility[field] != false
    }
    val sortOptions = listOf(
        "date" to "Date", "priority" to "Priorité", "title" to "Titre", "recent" to "Récent",
    ).filter { (key, _) ->
        (key != "date" || state.taskFieldVisibility["remind_date"] != false) &&
            (key != "priority" || state.taskFieldVisibility["priority_id"] != false)
    }
    if (groupOptions.none { it.first == groupBy }) groupBy = "none"
    if (sortOptions.none { it.first == sortBy }) sortBy = "title"
    val sortDefaultDir = mapOf("date" to 1, "priority" to -1, "title" to 1, "recent" to -1)

    fun persistPrefs() {
        prefs.edit()
            .putString("taskGroupBy", groupBy)
            .putString("taskSortBy", sortBy)
            .putInt("taskSortDir", sortDir)
            .apply()
    }

    val allEntries = remember(state.tables) {
        Store.tableOrder.filter { !it.startsWith("trash") }.flatMap { t ->
            (state.tables[t] ?: emptyList()).map { t to it }
        }
    }
    val trashEntries = remember(state.tables) {
        listOf("trash_tasks", "trash_events").flatMap { t ->
            (state.tables[t] ?: emptyList()).map { t to it }
        }
    }

    fun matches(e: TaskEntry): Boolean {
        if (query.isEmpty()) return true
        val q = query.lowercase()
        return e.second.str("title").lowercase().contains(q) ||
               (state.taskFieldVisibility["text_body"] != false && e.second.str("text_body").lowercase().contains(q))
    }

    fun isToday(e: TaskEntry): Boolean {
        val d = e.second.dueDate(e.first) ?: return false
        val cal = Calendar.getInstance()
        val a = Calendar.getInstance().apply { time = d }
        return cal.get(Calendar.YEAR) == a.get(Calendar.YEAR) &&
               cal.get(Calendar.DAY_OF_YEAR) == a.get(Calendar.DAY_OF_YEAR)
    }

    val visibleEntries = when (filter) {
        0 -> allEntries.filter { isToday(it) && matches(it) }
        2 -> trashEntries.filter { matches(it) }
        else -> allEntries.filter { matches(it) }
    }

    // ----- Grouping -----
    data class TaskGroup(val title: String, val color: String, val rows: List<TaskEntry>)

    fun lookup(key: String, idKey: String, id: Int, fallback: String): Pair<String, String> {
        if (id <= 0) return "" to ""
        val o = store.lookupOptions(key, idKey = idKey).firstOrNull { it.id == id }
            ?: return fallback to ""
        return (o.name.ifEmpty { fallback }) to o.color
    }

    fun folderName(path: String): String {
        if (path.isEmpty() || path == "/") return "Racine"
        val row = (state.meta["folders"] ?: emptyList()).firstOrNull { it.str("path") == path }
        return row?.let { it.str("name").ifEmpty { path } } ?: path
    }

    fun dueBucket(e: TaskEntry): String {
        val row = e.second
        if (row.isDone(e.first)) return "done"
        val d = row.dueDate(e.first) ?: return "nodate"
        val cal = Calendar.getInstance()
        val startToday = cal.clone() as Calendar
        startToday.set(Calendar.HOUR_OF_DAY, 0); startToday.set(Calendar.MINUTE, 0)
        startToday.set(Calendar.SECOND, 0); startToday.set(Calendar.MILLISECOND, 0)
        val t = startToday.timeInMillis
        val tomorrow = t + 86_400_000L
        val week = t + 7 * 86_400_000L
        return when {
            d.time < t -> "overdue"
            d.time < tomorrow -> "today"
            d.time < week -> "week"
            else -> "later"
        }
    }

    val dueOrder = listOf("overdue", "today", "week", "later", "nodate", "done")
    val dueTitles = mapOf(
        "overdue" to "En retard", "today" to "Aujourd'hui", "week" to "Cette semaine",
        "later" to "Plus tard", "nodate" to "Sans date", "done" to "Terminées",
    )

    fun attrGroup(e: TaskEntry): Triple<String, String, String> {
        val row = e.second
        return when (groupBy) {
            "subject" -> {
                val id = row.int("subject_id")
                Triple("s$id", if (id > 0) store.subjectName(id) else "Sans matière", "")
            }
            "priority" -> {
                val (name, color) = lookup("priorities", "priority_id", row.int("priority_id"), "")
                Triple("p${row.int("priority_id")}",
                    name.ifEmpty { if (row.int("priority_id") > 0) "Priorité ${row.int("priority_id")}" else "Sans priorité" }, color)
            }
            "label" -> {
                val id = row.int("labels_id")
                val (name, color) = lookup("labels", "label_id", id, "")
                Triple("l$id", name.ifEmpty { if (id > 0) "Étiquette $id" else "Sans étiquette" }, color)
            }
            "type" -> {
                val id = row.int("type_id")
                val (name, color) = lookup("types", "type_id", id, "")
                Triple("t$id", name.ifEmpty { if (id > 0) "Type $id" else "Sans type" }, color)
            }
            "path" -> {
                val p = row.str("path")
                Triple("d$p", folderName(p.ifEmpty { "/" }), "")
            }
            else -> Triple("", "", "")
        }
    }

    // ----- Sorting -----
    fun compare(a: TaskEntry, b: TaskEntry): Int {
        val ra = a.second; val rb = b.second
        var c = 0
        when (sortBy) {
            "priority" -> c = ra.int("priority_id") - rb.int("priority_id")
            "title" -> c = ra.str("title").compareTo(rb.str("title"), ignoreCase = true)
            "recent" -> c = ra.int("task_id") - rb.int("task_id")
            else -> { // date — sans date toujours à la fin
                val da = ra.dueDate(a.first); val db = rb.dueDate(b.first)
                when {
                    da == null && db == null -> c = 0
                    da == null -> return 1
                    db == null -> return -1
                    else -> c = da.compareTo(db)
                }
            }
        }
        if (c == 0) c = ra.int("task_id") - rb.int("task_id")
        return if (sortDir == 1) c else -c
    }

    fun sortRows(rows: List<TaskEntry>) = rows.sortedWith { a, b -> compare(a, b) }

    val groups: List<TaskGroup> = run {
        if (visibleEntries.isEmpty()) return@run emptyList()
        when {
            groupBy == "none" -> listOf(TaskGroup("", "", sortRows(visibleEntries)))
            groupBy in listOf("subject", "priority", "label", "type", "path") -> {
                val buckets = LinkedHashMap<String, TaskGroup>()
                val order = mutableListOf<String>()
                for (e in visibleEntries) {
                    val g = attrGroup(e)
                    if (!buckets.containsKey(g.first)) {
                        buckets[g.first] = TaskGroup(g.second, g.third, mutableListOf())
                        order += g.first
                    }
                    buckets[g.first] = buckets[g.first]!!.copy(rows = buckets[g.first]!!.rows + e)
                }
                order.mapNotNull { buckets[it] }
                    .sortedWith { a, b ->
                        val aEmpty = a.title.startsWith("Sans") || a.title == "Racine"
                        val bEmpty = b.title.startsWith("Sans") || b.title == "Racine"
                        when {
                            aEmpty != bEmpty -> if (aEmpty) 1 else -1
                            else -> a.title.compareTo(b.title, ignoreCase = true)
                        }
                    }
                    .map { it.copy(rows = sortRows(it.rows)) }
            }
            filter == 1 -> { // « Toutes » + échéance → sections par jour
                val buckets = mutableMapOf<Long, MutableList<TaskEntry>>()
                val undated = mutableListOf<TaskEntry>()
                val cal = Calendar.getInstance()
                for (e in visibleEntries) {
                    val d = e.second.dueDate(e.first)
                    if (d != null) {
                        cal.time = d
                        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
                        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
                        buckets.getOrPut(cal.timeInMillis) { mutableListOf() } += e
                    } else undated += e
                }
                val result = buckets.keys.sorted().map { day ->
                    TaskGroup(fmtDayTitle(Date(day)), "", sortRows(buckets[day]!!))
                }.toMutableList()
                if (undated.isNotEmpty()) result += TaskGroup("Sans date", "", sortRows(undated))
                result
            }
            else -> { // échéance hors « Toutes » → buckets retard/aujourd'hui/…
                val buckets = mutableMapOf<String, MutableList<TaskEntry>>()
                for (e in visibleEntries) buckets.getOrPut(dueBucket(e)) { mutableListOf() } += e
                dueOrder.mapNotNull { k -> buckets[k]?.let { TaskGroup(dueTitles[k] ?: k, "", sortRows(it)) } }
            }
        }
    }

    var refreshing by remember { mutableStateOf(false) }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Tâches", fontWeight = FontWeight.Bold, color = Color.White) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                PillPicker(filters, filter, { filter = it }, Modifier.padding(horizontal = 16.dp, vertical = 10.dp))

                // Search + quick-add on a single compact row
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Rechercher…", fontSize = 14.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(theme.accent)
                            .clickable { editingNew = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                }

                // Group / sort controls
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GroupSortMenu(
                        iconLabel = groupOptions.first { it.first == groupBy }.second,
                        options = groupOptions,
                        current = groupBy,
                        onSelect = { groupBy = it; persistPrefs() },
                    )
                    GroupSortMenu(
                        iconLabel = sortOptions.first { it.first == sortBy }.second,
                        options = sortOptions,
                        current = sortBy,
                        onSelect = { sortBy = it; sortDir = sortDefaultDir[it] ?: 1; persistPrefs() },
                        trailing = {
                            TextButton(onClick = { sortDir = -sortDir; persistPrefs() }) {
                                Icon(
                                    if (sortDir == 1) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    null, modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(if (sortDir == 1) "Croissant" else "Décroissant", fontSize = 12.sp)
                            }
                        },
                    )
                }

                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = {
                        scope.launch {
                            refreshing = true
                            store.loadAll()
                            refreshing = false
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (groups.isEmpty() && !state.isLoading) {
                        EmptyState(
                            "Rien ici",
                            if (query.isEmpty()) "Aucune tâche dans cette vue." else "Aucun résultat pour « $query ».",
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            groups.forEach { g ->
                                if (g.title.isNotEmpty()) {
                                    item(key = "h-${g.title}") {
                                        Row(
                                            modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            if (g.color.isNotEmpty()) {
                                                AppTheme.hex(g.color)?.let { ColorDot(it) }
                                            }
                                            Text(g.title, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                                            Text("${g.rows.size}", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                                        }
                                    }
                                }
                                items(g.rows, key = { "${it.first}-${it.second.int("task_id")}" }) { entry ->
                                    TaskRow(
                                        entry = entry,
                                        store = store,
                                        onClick = { selected = entry },
                                        onToggleDone = {
                                            scope.launch {
                                                runCatching { store.toggleDone(entry.first, entry.second.int("task_id")) }
                                            }
                                        },
                                        onTrash = {
                                            scope.launch {
                                                runCatching { store.deleteTask(entry.first, entry.second.int("task_id")) }
                                            }
                                        },
                                        onRestore = {
                                            scope.launch {
                                                runCatching {
                                                    api.tasks("restore", buildJsonObject {
                                                        put("table", entry.first)
                                                        put("task_id", entry.second.int("task_id"))
                                                    })
                                                }
                                                store.loadAll()
                                            }
                                        },
                                        isTrash = entry.first.startsWith("trash"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Detail sheet (full-screen dialog)
    selected?.let { entry ->
        Dialog(onDismissRequest = { selected = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            TaskDetailScreen(store = store, api = api, entry = entry, onClose = { selected = null })
        }
    }
    if (editingNew) {
        Dialog(onDismissRequest = { editingNew = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            TaskEditorScreen(store = store, table = "tasks", row = null, onDone = { editingNew = false })
        }
    }
}

// MARK: - Group/sort dropdown menu

@Composable
private fun GroupSortMenu(
    iconLabel: String,
    options: List<Pair<String, String>>,
    current: String,
    onSelect: (String) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.10f))
                .clickable { open = true }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(iconLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
            Icon(Icons.Default.KeyboardArrowDown, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (key, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = { onSelect(key); open = false },
                    trailingIcon = if (key == current) ({ Icon(Icons.Default.CheckCircle, null, tint = LocalAppTheme.current.accent, modifier = Modifier.size(16.dp)) }) else null,
                )
            }
            trailing?.let {
                androidx.compose.material3.HorizontalDivider()
                it()
            }
        }
    }
}

// MARK: - Task row

@Composable
private fun TaskRow(
    entry: TaskEntry,
    store: Store,
    onClick: () -> Unit,
    onToggleDone: () -> Unit,
    onTrash: () -> Unit,
    onRestore: () -> Unit,
    isTrash: Boolean,
) {
    val theme = LocalAppTheme.current
    val fieldVisibility = store.state.collectAsState().value.taskFieldVisibility
    val row = entry.second
    val done = row.isDone(entry.first)
    val d = row.dueDate(entry.first)
    val dueBucket = when {
        d == null -> "none"
        isSameDayAsToday(d) -> "today"
        d.before(Date()) -> "overdue"
        else -> "later"
    }

    GlassCard(modifier = Modifier.clickable(onClick = onClick), contentPadding = 12) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                if (done) Icons.Default.CheckCircle else Icons.Default.Circle,
                null,
                tint = if (done) Color(0xFF4CAF50) else Color.White.copy(alpha = 0.5f),
                modifier = Modifier.size(24.dp).clickable(enabled = !isTrash, onClick = onToggleDone),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    row.str("title").ifEmpty { "Sans titre" },
                    fontWeight = FontWeight.Medium,
                    color = if (done) Color.White.copy(alpha = 0.5f) else Color.White,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (fieldVisibility["remind_date"] != false && d != null) {
                        Text(
                            fmtDate(d),
                            fontSize = 12.sp,
                            color = if (dueBucket == "overdue") Color(0xFFEF5350) else Color.White.copy(alpha = 0.6f),
                        )
                    }
                    if (fieldVisibility["chapter_id"] != false && row.int("chapter_id") > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(theme.accent.copy(alpha = 0.15f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(store.chapterName(row.int("chapter_id")), fontSize = 10.sp, color = theme.accent, maxLines = 1)
                        }
                    }
                    if (fieldVisibility["frequency"] != false && row.str("frequency").isNotEmpty()) {
                        Icon(Icons.Default.EventRepeat, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(12.dp))
                    }
                    val dur = fmtDuration(row.int("duration"))
                    if (fieldVisibility["duration"] != false && dur.isNotEmpty()) {
                        Text(dur, fontSize = 11.sp, color = theme.accent, fontWeight = FontWeight.Medium)
                    }
                }
            }
            if (!isTrash) {
                IconButton(onClick = onTrash, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Delete, null, tint = Color(0xFFFFA726), modifier = Modifier.size(18.dp))
                }
            } else {
                IconButton(onClick = onRestore, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Undo, null, tint = Color(0xFF42A5F5), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

private fun isSameDayAsToday(d: Date): Boolean {
    val cal = Calendar.getInstance()
    val a = Calendar.getInstance().apply { time = d }
    return cal.get(Calendar.YEAR) == a.get(Calendar.YEAR) &&
           cal.get(Calendar.DAY_OF_YEAR) == a.get(Calendar.DAY_OF_YEAR)
}
