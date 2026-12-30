package com.lumaris.app.core

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Date

/// Workspace data store — mirrors WorkspaceStore.swift / loadAll() in
/// workspace/script.js: tasks tables + subjects/chapters + lookup metadata.
class Store(
    val api: ApiClient,
    private val mirror: LocalMirror,
    private val context: Context,
) : ViewModel() {

    data class UiState(
        val tables: Map<String, List<Row>> = emptyMap(),
        val subjects: List<Row> = emptyList(),
        val chapters: List<Row> = emptyList(),
        val meta: Map<String, List<Row>> = emptyMap(),
        val taskFieldVisibility: Map<String, Boolean> = Store.taskFieldOptions.associate { it.first to true },
        val isLoading: Boolean = false,
        val lastError: String? = null,
        val theme: AppTheme = AppTheme.Fallback,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    companion object {
        val tableOrder = listOf("tasks", "repeat_tasks", "events", "repeat_events", "trash_tasks", "trash_events")
        const val taskFieldsSetting = "tasks.field_visibility"
        val taskFieldOptions = listOf(
            "priority_id" to "Priorité", "attention_level_id" to "Attention",
            "subject_id" to "Matière", "chapter_id" to "Chapitre",
            "methods_id" to "Méthode", "learn_method" to "Méthode d’apprentissage",
            "flags_id" to "Drapeau", "labels_id" to "Étiquette", "type_id" to "Type",
            "path" to "Dossier", "text_body" to "Détails", "comments" to "Commentaires",
            "linked_action" to "Action liée", "remind_date" to "Échéance",
            "reminder" to "Rappel", "push_tasks" to "Notifications", "duration" to "Durée estimée",
            "steps" to "Étapes", "urls" to "Liens", "attachements_id" to "Pièces jointes",
            "is_homework" to "Marqueur devoir", "after_class" to "Après le cours",
            "allow_luma_to_do_it" to "Action réalisable par Luma",
            "scope" to "Domaine", "daypart" to "Moment de la journée", "chapter_part_id" to "Partie du chapitre",
            "ai_comments" to "Commentaire IA", "homeworks_id" to "Devoir ÉcoleDirecte", "ed_blocks" to "Interactions ÉcoleDirecte",
            "frequency" to "Récurrence", "periods" to "Périodes incluses", "excludes_periods" to "Périodes exclues",
        )

        fun factory(api: ApiClient, mirror: LocalMirror, context: Context) = viewModelFactory {
            initializer { Store(api, mirror, context.applicationContext) }
        }
    }

    // MARK: - Loading

    /// Populate the store from the on-disk mirror so the app works fully
    /// offline; the network refresh in loadAll() overwrites it.
    private suspend fun hydrateFromMirror() {
        val t = mutableMapOf<String, List<Row>>()
        for (table in tableOrder) {
            val rows = mirror.rows("timetable", table)
            if (rows.isNotEmpty()) t[table] = rows
        }
        val s = mirror.rows("subjects_data", "subjects")
        val c = mirror.rows("subjects_data", "chapters")
        val customization = mirror.row("settings", "customization")
        _state.update {
            it.copy(
                tables = if (t.isNotEmpty()) t else it.tables,
                subjects = if (s.isNotEmpty()) s else it.subjects,
                chapters = if (c.isNotEmpty()) c else it.chapters,
                theme = if (customization.isNotEmpty()) AppTheme.from(customization) else it.theme,
            )
        }
    }

    /// Rewrite the core tables to the mirror, then fetch /api/dump in the
    /// background to mirror every other D1 table (emails, school_data, …).
    private fun persistAndDump(tasksTables: Map<String, List<Row>>, subjectsRows: List<Row>, chapterRows: List<Row>) {
        viewModelScope.launch {
            for ((table, rows) in tasksTables) {
                mirror.save("timetable", table, JsonArray(rows))
            }
            mirror.save("subjects_data", "subjects", JsonArray(subjectsRows))
            mirror.save("subjects_data", "chapters", JsonArray(chapterRows))
            runCatching {
                val dump = api.dump()
                val dbs = dump["databases"] as? JsonObject ?: return@runCatching
                for ((db, tablesEl) in dbs) {
                    val tableMap = tablesEl as? JsonObject ?: continue
                    for ((table, rowsEl) in tableMap) {
                        (rowsEl as? JsonArray)?.let { mirror.save(db, table, it) }
                    }
                }
            }
            // Refresh home-screen widgets with the fresh data (throttled inside).
            com.lumaris.app.widget.WidgetSync.refresh(
                context, tables, subjects, chapters, api, force = true,
            )
        }
    }

    fun loadAll() {
        if (_state.value.isLoading) return
        viewModelScope.launch {
            hydrateFromMirror()
            _state.update { it.copy(isLoading = true, lastError = null) }
            try {
                coroutineScope {
                    val tasksResp = async { api.tasks("list", buildJsonObject { put("tables", JsonArray(tableOrder.map { kotlinx.serialization.json.JsonPrimitive(it) })) }) }
                    val subjectsResp = async { api.subjects("list", buildJsonObject { put("all_chapters", true) }) }
                    val metaResp = async { api.tasks("meta") }
                    val settingsResp = async { runCatching { api.customization() }.getOrNull() }
                    val workspacePrefsResp = async { runCatching { api.workspacePrefs() }.getOrNull() }
                    val t = tasksResp.await()
                    val s = subjectsResp.await()
                    val m = metaResp.await()
                    val settings = settingsResp.await()
                    val workspacePrefs = workspacePrefsResp.await()

                    val tables = (t["tables"] as? JsonObject)?.mapValues { (_, v) -> (v as? JsonArray)?.objects() ?: emptyList() } ?: emptyMap()
                    val subjects = (s["subjects"] as? JsonArray)?.objects() ?: emptyList()
                    val chapters = (s["chapters"] as? JsonArray)?.objects() ?: emptyList()
                    val meta = (m["meta"] as? JsonObject)?.mapValues { (_, v) -> (v as? JsonArray)?.objects() ?: emptyList() } ?: emptyMap()
                    val theme = if (settings != null && settings.isNotEmpty()) AppTheme.from(settings) else _state.value.theme
                    val taskFieldsValue = (workspacePrefs?.get(taskFieldsSetting) as? JsonObject)?.get("value") as? JsonObject
                    val taskFields = taskFieldOptions.associate { (key, _) ->
                        key to ((taskFieldsValue?.get(key) as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: true)
                    }

                    _state.update {
                        it.copy(tables = tables, subjects = subjects, chapters = chapters, meta = meta, theme = theme, taskFieldVisibility = taskFields)
                    }
                    persistAndDump(tables, subjects, chapters)
                }
            } catch (e: Exception) {
                _state.update { it.copy(lastError = e.message ?: "Erreur de chargement") }
            } finally {
                _state.update { it.copy(isLoading = false) }
            }
        }
    }

    // MARK: - Row helpers

    fun allRows(): List<Pair<String, Row>> {
        val out = mutableListOf<Pair<String, Row>>()
        for (table in tableOrder) {
            if (table.startsWith("trash")) continue
            for (row in _state.value.tables[table] ?: emptyList()) out += table to row
        }
        return out
    }

    fun chaptersOf(subjectId: Int): List<Row> =
        _state.value.chapters.filter { it.int("subject_id") == subjectId }

    fun subjectName(id: Int): String =
        _state.value.subjects.firstOrNull { it.int("subject_id") == id }?.str("subject_name") ?: ""

    fun chapterName(id: Int): String =
        _state.value.chapters.firstOrNull { it.int("lesson_id") == id }?.str("lesson_name") ?: ""

    suspend fun setTaskFieldVisibility(key: String, visible: Boolean) {
        if (taskFieldOptions.none { it.first == key }) return
        val next = _state.value.taskFieldVisibility.toMutableMap().apply { put(key, visible) }
        _state.update { it.copy(taskFieldVisibility = next) }
        api.workspacePrefPut(taskFieldsSetting, buildJsonObject { next.forEach { (field, enabled) -> put(field, enabled) } })
    }

    fun applyTaskFieldVisibility(value: JsonObject) {
        val next = taskFieldOptions.associate { (key, _) ->
            key to ((value[key] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: true)
        }
        _state.update { it.copy(taskFieldVisibility = next) }
    }

    // MARK: - Mutations

    fun toggleDone(table: String, taskId: Int) {
        viewModelScope.launch {
            runCatching { api.tasks("toggle", buildJsonObject { put("table", table); put("task_id", taskId); put("today", todayKey()) }) }
            loadAll()
        }
    }

    suspend fun updateTask(table: String, taskId: Int, fields: JsonObject) {
        api.tasks("update", buildJsonObject {
            put("table", table); put("task_id", taskId); put("fields", fields)
        })
        loadAll()
    }

    fun deleteTask(table: String, taskId: Int) {
        viewModelScope.launch {
            runCatching { api.tasks("delete", buildJsonObject { put("table", table); put("task_id", taskId) }) }
            loadAll()
        }
    }

    suspend fun createTask(table: String, fields: JsonObject) {
        api.tasks("create", buildJsonObject { put("table", table); put("fields", fields) })
        loadAll()
    }

    suspend fun createSubject(fields: JsonObject) {
        api.subjects("create-subject", buildJsonObject { put("fields", fields) })
        loadAll()
    }

    suspend fun updateSubject(subjectId: Int, fields: JsonObject) {
        api.subjects("update-subject", buildJsonObject {
            put("subject_id", subjectId); put("fields", fields)
        })
        loadAll()
    }

    fun deleteSubject(subjectId: Int) {
        viewModelScope.launch {
            runCatching { api.subjects("delete-subject", buildJsonObject { put("subject_id", subjectId) }) }
            loadAll()
        }
    }

    suspend fun createChapter(fields: JsonObject) {
        api.subjects("create-chapter", buildJsonObject { put("fields", fields) })
        loadAll()
    }

    suspend fun updateChapter(lessonId: Int, fields: JsonObject) {
        api.subjects("update-chapter", buildJsonObject {
            put("lesson_id", lessonId); put("fields", fields)
        })
        loadAll()
    }

    fun deleteChapter(lessonId: Int) {
        viewModelScope.launch {
            runCatching { api.subjects("delete-chapter", buildJsonObject { put("lesson_id", lessonId) }) }
            loadAll()
        }
    }

    // MARK: - Lookup options (meta)

    data class LookupOption(val id: Int, val name: String, val color: String)

    fun lookupOptions(key: String, idKey: String, nameKey: String = "name"): List<LookupOption> =
        (_state.value.meta[key] ?: emptyList()).map {
            LookupOption(it.int(idKey), it.str(nameKey), it.str("color"))
        }

    fun methodOptions(): List<LookupOption> =
        lookupOptions("methods", idKey = "method_id")
            .map { LookupOption(it.id, it.name.ifEmpty { "Méthode ${it.id}" }, it.color) }

    fun folderName(path: String): String {
        if (path.isEmpty() || path == "/") return "Racine"
        val row = (_state.value.meta["folders"] ?: emptyList()).firstOrNull { it.str("path") == path }
            ?: return path
        return row.str("name").ifEmpty { path }
    }
}
