package com.lumaris.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.AuthManager
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.objects
import com.lumaris.app.core.str
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val parentDateFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentApp(auth: AuthManager, api: ApiClient) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var weekOffset by remember { mutableStateOf(0) }
    var timetable by remember { mutableStateOf<JsonObject?>(null) }
    var marks by remember { mutableStateOf(emptyList<JsonObject>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun load() {
        loading = true; error = null
        val tt = runCatching { api.edGet("timetable", mapOf("filter" to "true")) }
        val mm = runCatching { api.edMarks() }
        timetable = tt.getOrNull()
        marks = mm.getOrDefault(emptyList()).sortedByDescending { it.str("date_saisie").ifBlank { it.str("date") } }
        if (timetable == null && marks.isEmpty()) error = "ÉcoleDirecte sera disponible après la prochaine synchronisation."
        loading = false
    }
    LaunchedEffect(Unit) { load() }

    if (tab == 3) {
        LumaScreen(api = api, parentReadOnly = true, onExit = { tab = 0 })
        return
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Espace parents") }, actions = {
            IconButton(onClick = { scope.launch { load() } }, enabled = !loading) { Icon(Icons.Default.Refresh, "Actualiser") }
            IconButton(onClick = { scope.launch { auth.signOut() } }) { Icon(Icons.Default.ExitToApp, "Se déconnecter") }
        }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)) },
        bottomBar = { NavigationBar(containerColor = Color(0xF2080912)) {
            listOf("Accueil" to Icons.Default.Home, "Planning" to Icons.Default.CalendarMonth, "Notes" to Icons.Default.BarChart, "Luma" to Icons.Default.Mic).forEachIndexed { index, item ->
                NavigationBarItem(selected = tab == index, onClick = { tab = index }, icon = { Icon(item.second, null) }, label = { Text(item.first, fontSize = 11.sp) })
            }
        } }, containerColor = Color.Transparent,
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (error != null) item { Text(error!!, color = Color(0xFFFFB86B), fontSize = 13.sp) }
            when (tab) {
                1 -> item { ParentPlanning(timetable, weekOffset, onWeekChange = { weekOffset = (weekOffset + it).coerceIn(0, 11) }) }
                2 -> item { ParentNotes(marks) }
                else -> item { ParentDashboard(timetable, marks) }
            }
        }
    }
}

private fun courseRows(data: JsonObject?): List<JsonObject> = (data?.get("coursesNext3Months") as? JsonArray)?.objects().orEmpty()
private fun courseDate(row: JsonObject): String = row.str("date").take(10)
private fun courseSubject(row: JsonObject): String = listOf("matiereEnseignee", "subject", "matiere", "libelle").firstNotNullOfOrNull { row.str(it).takeIf(String::isNotBlank) } ?: "Cours"
private fun coursesOn(data: JsonObject?, day: LocalDate): List<JsonObject> = courseRows(data).filter { it.str("date").take(10) == day.toString() }.sortedBy { it.str("horaireDebut") }
private fun courseTime(row: JsonObject): String = listOf(row.str("horaireDebut"), row.str("horaireFin")).filter(String::isNotBlank).joinToString("–")

@Composable
private fun ParentDashboard(timetable: JsonObject?, marks: List<JsonObject>) {
    val tomorrow = LocalDate.now().plusDays(1); val rows = coursesOn(timetable, tomorrow)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            ParentMetric("Début demain", rows.firstOrNull()?.str("horaireDebut") ?: "—", if (rows.isEmpty()) "Aucun cours" else tomorrow.format(parentDateFormat), Modifier.weight(1f))
            ParentMetric("Fin demain", rows.lastOrNull()?.str("horaireFin") ?: "—", "${rows.size} cours", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            ParentMetric("Heures demain", courseSpan(rows), "total des cours", Modifier.weight(1f))
            ParentMetric("Dernière note", marks.firstOrNull()?.let { gradeText(it) } ?: "—", marks.firstOrNull()?.let { courseSubject(it) } ?: "Aucune note", Modifier.weight(1f))
        }
        ParentPanel("Cours annulés ou modifiés") {
            val cancelled = (timetable?.get("cancelledNext3Months") as? JsonArray)?.objects().orEmpty()
            val modified = (timetable?.get("modifiedNext3Months") as? JsonArray)?.objects().orEmpty()
            val all = (cancelled.map { false to it } + modified.map { true to it }).take(6)
            if (all.isEmpty()) Text("Aucun changement sur les trois prochains mois.", color = Color.White.copy(alpha = .65f), fontSize = 13.sp)
            else all.forEach { (isModified, row) -> ParentChangeRow(row, isModified) }
        }
        ParentPanel("Notes récentes") { if (marks.isEmpty()) Text("Aucune note synchronisée.", color = Color.White.copy(alpha = .65f), fontSize = 13.sp) else marks.take(5).forEach { ParentMarkRow(it) } }
        ParentPanel("Jours les plus chargés") {
            val busy = courseRows(timetable).groupingBy { runCatching { LocalDate.parse(courseDate(it)).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.FRENCH) }.getOrDefault("Autre") }.eachCount().entries.sortedByDescending { it.value }.take(4)
            if (busy.isEmpty()) Text("Le planning n’est pas encore synchronisé.", color = Color.White.copy(alpha = .65f), fontSize = 13.sp)
            else busy.forEach { Row(Modifier.fillMaxWidth()) { Text(it.key.replaceFirstChar(Char::uppercase)); Spacer(Modifier.weight(1f)); Text("${it.value} cours", color = Color.White.copy(alpha = .65f), fontSize = 13.sp) } }
        }
    }
}

@Composable
private fun ParentPlanning(timetable: JsonObject?, weekOffset: Int, onWeekChange: (Int) -> Unit) {
    val days = (0..6).map { LocalDate.now().plusDays((weekOffset * 7L) + it) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) { androidx.compose.material3.Button(onClick = { onWeekChange(-1) }, enabled = weekOffset > 0) { Text("‹") }; Text("Planning · semaine ${weekOffset + 1}", fontWeight = FontWeight.Bold, fontSize = 19.sp, modifier = Modifier.weight(1f).padding(horizontal = 10.dp)); androidx.compose.material3.Button(onClick = { onWeekChange(1) }, enabled = weekOffset < 11) { Text("›") } }
        days.forEach { day -> Card(colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = .06f)), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { Text(day.format(parentDateFormat).replaceFirstChar(Char::uppercase), fontWeight = FontWeight.SemiBold); val rows = coursesOn(timetable, day); if (rows.isEmpty()) Text("Pas de cours", color = Color.White.copy(alpha = .6f), fontSize = 13.sp) else rows.forEach { row -> Row(Modifier.fillMaxWidth()) { Text(courseTime(row), color = LocalAppTheme.current.accent, fontSize = 12.sp, modifier = Modifier.weight(.34f)); Text(courseSubject(row), fontWeight = FontWeight.Medium, modifier = Modifier.weight(.5f)); Text(row.str("salle"), color = Color.White.copy(alpha = .6f), fontSize = 12.sp, modifier = Modifier.weight(.16f)) } } } } }
        val cancelled = (timetable?.get("cancelledNext3Months") as? JsonArray)?.objects().orEmpty(); val modified = (timetable?.get("modifiedNext3Months") as? JsonArray)?.objects().orEmpty()
        ParentPanel("Cours annulés") { if (cancelled.isEmpty()) Text("Aucun cours annulé.", color = Color.White.copy(alpha = .65f), fontSize = 13.sp) else cancelled.take(12).forEach { ParentChangeRow(it, false) } }
        ParentPanel("Cours modifiés") { if (modified.isEmpty()) Text("Aucun cours modifié.", color = Color.White.copy(alpha = .65f), fontSize = 13.sp) else modified.take(12).forEach { ParentChangeRow(it, true) } }
    }
}

@Composable
private fun ParentNotes(marks: List<JsonObject>) {
    val groups = marks.groupBy { courseSubject(it) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Text("Toutes les notes", fontWeight = FontWeight.Bold, fontSize = 19.sp); if (groups.isEmpty()) Text("Aucune note synchronisée.", color = Color.White.copy(alpha = .65f), fontSize = 13.sp); groups.toSortedMap().forEach { (subject, rows) -> ParentPanel(subject) { rows.forEach { ParentMarkRow(it) } } } }
}

@Composable private fun ParentMetric(title: String, value: String, detail: String, modifier: Modifier) { Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = .07f))) { Column(Modifier.padding(13.dp)) { Text(title.uppercase(), fontSize = 10.sp, color = Color.White.copy(alpha = .65f)); Text(value, fontSize = 21.sp, fontWeight = FontWeight.Bold); Text(detail, fontSize = 11.sp, color = Color.White.copy(alpha = .65f)) } } }
@Composable private fun ParentPanel(title: String, content: @Composable ColumnScope.() -> Unit) { Card(colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = .07f)), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = { Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold); content() }) } }
@Composable private fun ParentChangeRow(row: JsonObject, modified: Boolean) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(if (modified) "↗" else "×", color = if (modified) Color(0xFFFFB86B) else Color(0xFFFF8F8F), fontSize = 20.sp); Column(Modifier.padding(start = 9.dp)) { Text(courseSubject(row), fontWeight = FontWeight.SemiBold); Text("${row.str("date").take(10)} · ${row.str("horaireDebut")}", color = Color.White.copy(alpha = .65f), fontSize = 12.sp) } } }
@Composable private fun ParentMarkRow(row: JsonObject) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(row.str("titre").ifBlank { "Évaluation" }, fontWeight = FontWeight.SemiBold); Text("${courseSubject(row)} · ${row.str("date")}", color = Color.White.copy(alpha = .65f), fontSize = 12.sp) }; Text(gradeText(row), color = LocalAppTheme.current.accent, fontWeight = FontWeight.Bold) } }
private fun gradeText(row: JsonObject): String { val value = row.str("note").ifBlank { row.str("value") }; val max = row.str("note_sur").ifBlank { row.str("out_of") }; return if (max.isBlank()) value else "$value/$max" }
private fun courseSpan(rows: List<JsonObject>): String { val minutes = rows.sumOf { row -> val start = hm(row.str("horaireDebut")); val end = hm(row.str("horaireFin")); if (start != null && end != null && end >= start) end - start else 0 }; return String.format(Locale.US, "%.1f h", minutes / 60.0) }
private fun hm(raw: String): Int? { val parts = raw.split(":"); return if (parts.size == 2) parts[0].toIntOrNull()?.times(60)?.plus(parts[1].toIntOrNull() ?: return null) else null }
