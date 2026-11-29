package com.lumaris.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.Store
import com.lumaris.app.core.Row
import com.lumaris.app.core.int
import com.lumaris.app.core.str
import com.lumaris.app.widget.WidgetSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

// MARK: - Moteur de rendu (port de renderShortcut/applyFilters/textOutput)

private val prettyJson = Json { prettyPrint = true; prettyPrintIndent = "  " }

private val termKeys = listOf("", "trimestre1", "trimestre2", "trimestre3", "examen_blanc", "annee")
private val termLabels = listOf("Toutes", "Trimestre 1", "Trimestre 2", "Trimestre 3", "Examen blanc", "Année")
private val termGradeLabels = mapOf("trimestre1" to "T1", "trimestre2" to "T2", "trimestre3" to "T3", "examen_blanc" to "EB", "annee" to "Année")
private val weekKeys = listOf("", "A", "B")
private val weekLabels = listOf("Toutes", "Semaine A", "Semaine B")
private val dayKeys = listOf("", "lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
private val dayLabels = listOf("Tous", "Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")

private fun JsonObject.items(key: String): List<Row> =
    (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

private fun JsonObject.num(key: String): Double? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
        ?: (this[key] as? JsonPrimitive)?.doubleOrNull

private fun applyFilters(
    key: String, obj: JsonObject,
    term: String, subject: String?, week: String, day: String,
): JsonObject {
    var out = obj
    val subj = subject?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
    when (key) {
        "newGrades", "allGrades" -> {
            var arr = obj.items("grades")
            if (term.isNotEmpty()) {
                val label = termGradeLabels[term]
                if (label != null) arr = arr.filter { it.str("term") == label }
            }
            if (subj != null) arr = arr.filter {
                it.str("subject").lowercase().contains(subj)
            }
            out = buildJsonObject {
                for ((k, v) in obj) if (k != "grades" && k != "count") put(k, v)
                put("grades", JsonArray(arr))
                put("count", arr.size)
            }
        }
        "averages" -> {
            if (term.isNotEmpty()) {
                out = buildJsonObject {
                    for ((k, v) in obj) if (k == term) put(k, v)
                }
            }
        }
        "cancelledCourses" -> {
            var arr = obj.items("courses")
            if (week.isNotEmpty()) arr = arr.filter { it.str("week") == week }
            if (day.isNotEmpty()) arr = arr.filter { it.str("day") == day }
            out = buildJsonObject {
                for ((k, v) in obj) if (k != "courses" && k != "count") put(k, v)
                put("courses", JsonArray(arr))
                put("count", arr.size)
            }
        }
        "homeworksOpen" -> {
            if (subj == null) return out
            val arr = obj.items("items").filter {
                it.str("subject").lowercase().contains(subj) ||
                it.str("title").lowercase().contains(subj)
            }
            out = buildJsonObject {
                for ((k, v) in obj) if (k != "items" && k != "count") put(k, v)
                put("items", JsonArray(arr))
                put("count", arr.size)
            }
        }
        "tasksOpen" -> {
            if (subj == null) return out
            val arr = obj.items("tasks").filter {
                it.str("subject").lowercase().contains(subj) ||
                it.str("title").lowercase().contains(subj)
            }
            out = buildJsonObject {
                for ((k, v) in obj) if (k != "tasks" && k != "count") put(k, v)
                put("tasks", JsonArray(arr))
                put("count", arr.size)
            }
        }
    }
    return out
}

private fun joined(parts: List<String>): String =
    parts.filter { it.isNotEmpty() }.joinToString(" · ")

private fun textOutput(key: String, obj: JsonObject): String {
    when (key) {
        "newGrades", "allGrades" -> {
            val items = obj.items("grades")
            val lines = mutableListOf("${items.size} note${if (items.size > 1) "s" else ""}")
            for (g in items) {
                val line = joined(listOf(g.str("subject"), g.str("value20"), g.str("term"), g.str("date")))
                if (line.isNotEmpty()) lines += line
            }
            return lines.joinToString("\n")
        }
        "averages" -> {
            val labels = mapOf(
                "trimestre1" to "Trimestre 1", "trimestre2" to "Trimestre 2",
                "trimestre3" to "Trimestre 3", "examen_blanc" to "Examen blanc", "annee" to "Année",
            )
            val lines = termKeys.drop(1).mapNotNull { k ->
                val v = obj.num(k) ?: return@mapNotNull null
                if (v <= 0) return@mapNotNull null
                "${labels[k] ?: k} : ${"%.2f".format(v)}"
            }
            return if (lines.isEmpty()) "Aucune moyenne" else lines.joinToString("\n")
        }
        "cancelledCourses" -> {
            val items = obj.items("courses")
            val lines = mutableListOf("${items.size} cours annulé${if (items.size > 1) "s" else ""}")
            for (c in items) {
                val day = c.str("day").replaceFirstChar { it.uppercase() }
                val week = c.str("week")
                val subj = c.str("subject")
                val hours = "${c.str("start")}–${c.str("end")}"
                var line = "$day $week · $subj $hours".trim()
                val room = c.str("room")
                if (room.isNotEmpty()) line += " · $room"
                lines += line
            }
            return lines.joinToString("\n")
        }
        "todayCourses" -> {
            val items = obj.items("courses")
            val day = obj.str("day").replaceFirstChar { it.uppercase() }
            val lines = mutableListOf("$day — ${items.size} cours")
            for (c in items) {
                val subj = c.str("subject")
                val hours = "${c.str("start")}–${c.str("end")}"
                var line = "$subj $hours".trim()
                val extras = joined(listOf(c.str("teacher"), c.str("room")))
                if (extras.isNotEmpty()) line += " · $extras"
                lines += line
            }
            return lines.joinToString("\n")
        }
        "homeworksOpen" -> {
            val items = obj.items("items")
            val lines = mutableListOf("${items.size} devoir${if (items.size > 1) "s" else ""} à rendre")
            for (h in items) {
                val line = joined(listOf(h.str("subject"), h.str("title"), h.str("date")))
                if (line.isNotEmpty()) lines += line
            }
            return lines.joinToString("\n")
        }
        "tasksOpen" -> {
            val items = obj.items("tasks")
            val lines = mutableListOf("${items.size} tâche${if (items.size > 1) "s" else ""} restante${if (items.size > 1) "s" else ""}")
            for (t in items) {
                val line = joined(listOf(t.str("title"), t.str("subject"), t.str("date")))
                if (line.isNotEmpty()) lines += line
            }
            return lines.joinToString("\n")
        }
        "flashcards" -> {
            val total = obj.int("total"); val due = obj.int("due")
            val mature = obj.int("mature"); val fresh = obj.int("fresh")
            return "$total cartes — $due dues aujourd'hui, $fresh nouvelles, $mature matures"
        }
        "nextTest" -> {
            val title = obj.str("title")
            val subject = obj.str("subject")
            val date = obj.str("date")
            val days = obj.int("days")
            if (title.isEmpty()) return "Aucun test planifié"
            var line = "Prochain test : $title"
            if (subject.isNotEmpty()) line += " ($subject)"
            if (date.isNotEmpty()) line += " — $date"
            if (days >= 0) line += ", dans $days jour${if (days > 1) "s" else ""}"
            return line
        }
    }
    return ""
}

private fun renderOutput(
    context: Context, key: String, jsonFormat: Boolean,
    term: String, subject: String?, week: String, day: String,
): String {
    val payload = WidgetSnapshot.loadPayload(context, key)
        ?: return """{"error":"Pas encore synchronisé — ouvrez Lumaris une fois pour générer les données."}"""
    val filtered = applyFilters(key, payload, term, subject, week, day)
    if (!jsonFormat) return textOutput(key, filtered)
    return try {
        prettyJson.encodeToString(JsonElement.serializer(), filtered)
    } catch (_: Exception) {
        payload.toString()
    }
}

// MARK: - Écran

private data class BlockMeta(
    val title: String,
    val hasTerm: Boolean = false,
    val hasSubject: Boolean = false,
    val hasWeekDay: Boolean = false,
)

private val blockMeta = mapOf(
    "newGrades" to BlockMeta("Nouvelles notes", hasTerm = true, hasSubject = true),
    "allGrades" to BlockMeta("Toutes les notes", hasTerm = true, hasSubject = true),
    "averages" to BlockMeta("Moyennes", hasTerm = true),
    "cancelledCourses" to BlockMeta("Cours annulés", hasWeekDay = true),
    "todayCourses" to BlockMeta("Cours du jour"),
    "homeworksOpen" to BlockMeta("Devoirs à rendre", hasSubject = true),
    "tasksOpen" to BlockMeta("Tâches restantes", hasSubject = true),
    "flashcards" to BlockMeta("Flashcards SM-2"),
    "nextTest" to BlockMeta("Prochain test"),
)

val shortcutPayloadKeys: Set<String> get() = blockMeta.keys

/// Raccourci « données » : choix du format (JSON complet / texte simplifié)
/// + filtres par bloc, sortie copiable — équivalent Android des AppIntents.
@Composable
fun ShortcutResultScreen(key: String, store: Store, onBack: () -> Unit) {
    val context = LocalContext.current
    val meta = blockMeta[key] ?: BlockMeta(key)

    var jsonFormat by remember { mutableStateOf(true) }
    var termIdx by remember { mutableIntStateOf(0) }
    var subject by remember { mutableStateOf("") }
    var weekIdx by remember { mutableIntStateOf(0) }
    var dayIdx by remember { mutableIntStateOf(0) }
    var payloadTick by remember { mutableIntStateOf(0) }

    val term = termKeys.getOrElse(termIdx) { "" }
    val week = weekKeys.getOrElse(weekIdx) { "" }
    val day = dayKeys.getOrElse(dayIdx) { "" }
    val subjectFilter = subject.ifEmpty { null }

    val output = remember(key, jsonFormat, term, week, day, subject, payloadTick) {
        renderOutput(context, key, jsonFormat, term, subjectFilter, week, day)
    }
    val hasPayload = remember(payloadTick) {
        WidgetSnapshot.loadPayload(context, key) != null
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = Color.White)
            }
            Text(meta.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                store.loadAll() // force-sync widgets via persistAndDump
                payloadTick++
            }) {
                Icon(Icons.Default.Refresh, "Actualiser", tint = Color.White.copy(alpha = 0.8f))
            }
        }
        Text(
            WidgetSnapshot.freshnessText(context),
            fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.padding(start = 56.dp, bottom = 8.dp),
        )

        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Format
            item {
                GlassCard {
                    Text("Format", fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 14.sp)
                    androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                    PillPicker(listOf("JSON complet", "Texte simplifié"), if (jsonFormat) 0 else 1, {
                        jsonFormat = it == 0
                    })
                }
            }

            // Filtres
            val needsFilters = meta.hasTerm || meta.hasSubject || meta.hasWeekDay
            if (needsFilters) {
                item {
                    GlassCard {
                        Text("Filtres", fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 14.sp)
                        androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (meta.hasTerm) {
                                FilterDropdown("Période", termLabels, termIdx) { termIdx = it }
                            }
                            if (meta.hasSubject) {
                                OutlinedTextField(
                                    value = subject,
                                    onValueChange = { subject = it },
                                    placeholder = { Text("Matière ou mot-clé (optionnel)", fontSize = 13.sp) },
                                    singleLine = true,
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (meta.hasWeekDay) {
                                FilterDropdown("Semaine", weekLabels, weekIdx) { weekIdx = it }
                                FilterDropdown("Jour", dayLabels, dayIdx) { dayIdx = it }
                            }
                        }
                    }
                }
            }

            // Sortie
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (jsonFormat) "JSON" else "Texte",
                            fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 14.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (hasPayload) {
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText(meta.title, output))
                                Toast.makeText(context, "Copié", Toast.LENGTH_SHORT).show()
                            }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.ContentCopy, "Copier", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                    if (!hasPayload) {
                        Text(
                            "Pas encore synchronisé — ouvrez Lumaris une fois pour générer les données.",
                            color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp,
                        )
                    } else {
                        SelectionContainer {
                            Text(
                                output,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                            )
                        }
                    }
                }
            }
            item { androidx.compose.foundation.layout.Spacer(Modifier.size(24.dp)) }
        }
    }
}

@Composable
private fun FilterDropdown(label: String, options: List<String>, selection: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
        androidx.compose.foundation.layout.Spacer(Modifier.size(4.dp))
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable { expanded = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(options.getOrElse(selection) { options.first() }, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowDown, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEachIndexed { i, opt ->
                    DropdownMenuItem(
                        text = { Text(opt) },
                        onClick = { onSelect(i); expanded = false },
                    )
                }
            }
        }
    }
}
