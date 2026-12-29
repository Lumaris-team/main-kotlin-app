package com.lumaris.app.ui

import android.text.Html
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.Row
import com.lumaris.app.core.objects
import com.lumaris.app.core.str
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class SchoolLine(
    val id: String,
    val title: String,
    val subtitle: String,
    val detail: String = "",
    val sortKey: String = "",
)

/// Données ÉcoleDirecte déjà accessibles au compte et leurs détails utiles.
/// L’écran ne manipule aucun identifiant de connexion ÉcoleDirecte.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolDataScreen(api: ApiClient) {
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf("Devoirs") }
    var homeworks by remember { mutableStateOf(emptyList<SchoolLine>()) }
    var marks by remember { mutableStateOf(emptyList<SchoolLine>()) }
    var courses by remember { mutableStateOf(emptyList<SchoolLine>()) }
    var loading by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun load() {
        loading = true
        error = null
        val errors = mutableListOf<String>()
        coroutineScope {
            val homeworkTask = async { runCatching { api.edHomeworks() } }
            val marksTask = async { runCatching { api.edMarks() } }
            val timetableTask = async { runCatching { api.edGet("timetable", mapOf("filter" to "true")) } }

            val homeworkResult = homeworkTask.await()
            if (homeworkResult.isSuccess) {
                val data = homeworkResult.getOrNull()?.get("data") as? JsonObject ?: JsonObject(emptyMap())
                homeworks = data.flatMap { (day, value) ->
                    (value as? JsonArray)?.objects()?.mapIndexed { index, item ->
                        val title = item.firstText("title", "libelle", "matiere", "subject").ifBlank { "Devoir" }
                        val subject = item.firstText("matiere", "subject", "matiereEnseignee")
                        val body = item.firstText("contenu", "description", "remarque", "content", "body")
                        val done = item.firstText("done", "is_done").equals("true", true) || item.firstText("done", "is_done") == "1"
                        SchoolLine(
                            "hw-$day-$index", title,
                            listOf(schoolDayLabel(day), subject, if (done) "Terminé" else "À faire")
                                .filter(String::isNotBlank).joinToString(" · "),
                            body,
                            schoolSortKey(day),
                        )
                    } ?: emptyList()
                }.sortedWith(compareBy<SchoolLine> { it.sortKey }.thenBy { it.title })
            } else errors += "Devoirs indisponibles"

            val marksResult = marksTask.await()
            if (marksResult.isSuccess) {
                marks = marksResult.getOrNull().orEmpty().filter { it.str("source") == "ed" || it.str("source").isEmpty() }
                    .sortedByDescending { it.firstText("date_saisie", "date") }
                    .mapIndexed { index, item ->
                        val grade = item.firstText("value", "note", "mark", "grade")
                        val maximum = item.firstText("out_of", "sur", "maximum", "max")
                        SchoolLine(
                            "mark-$index-${item.str("mark_id")}",
                            item.firstText("subject", "matiere", "subject_name").ifBlank { "Note" },
                            listOf(item.firstText("date", "date_saisie"), if (grade.isNotBlank()) "$grade${if (maximum.isNotBlank()) " / $maximum" else ""}" else "")
                                .filter(String::isNotBlank).joinToString(" · "),
                            item.firstText("comment", "appreciation", "title"),
                        )
                    }
            } else errors += "Notes indisponibles"

            val timetableResult = timetableTask.await()
            if (timetableResult.isSuccess) {
                val resp = timetableResult.getOrNull() ?: JsonObject(emptyMap())
                val rows = mutableListOf<SchoolLine>()
                val cancellations = (resp["cancelledNext3Months"] as? JsonArray)?.objects()
                val modifications = (resp["modifiedNext3Months"] as? JsonArray)?.objects()
                if (cancellations != null || modifications != null) {
                    cancellations.orEmpty().forEachIndexed { index, course ->
                        rows += SchoolLine(
                            "cancel-$index-${course.str("key")}",
                            course.str("subject").ifBlank { "Cours" },
                            listOf(schoolDayLabel(course.str("date")), course.str("horaireDebut"), course.str("horaireFin"), "Annulé")
                                .filter(String::isNotBlank).joinToString(" · "),
                            course.str("salle"),
                            schoolSortKey(course.str("date")),
                        )
                    }
                    modifications.orEmpty().forEachIndexed { index, course ->
                        val before = course["before"] as? JsonObject
                        val after = course["after"] as? JsonObject
                        val title = (after ?: course).firstText("subject").ifBlank { course.str("subject").ifBlank { "Cours" } }
                        val changedFields = (course["changedFields"] as? JsonArray)
                            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
                        val details = changedFields.mapNotNull { field ->
                            val label = when (field) {
                                "date" -> "date"
                                "horaireDebut" -> "début"
                                "horaireFin" -> "fin"
                                "subject" -> "matière"
                                "salle" -> "salle"
                                "isAnnule" -> "annulation"
                                else -> null
                            } ?: return@mapNotNull null
                            val oldValue = before?.get(field)?.let { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
                            val newValue = after?.get(field)?.let { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
                            if (oldValue.isNotBlank() && newValue.isNotBlank() && oldValue != newValue) "$label : $oldValue → $newValue" else null
                        }.joinToString(" · ")
                        rows += SchoolLine(
                            "modify-$index-${course.str("key")}",
                            title,
                            listOf(schoolDayLabel(course.str("date")), course.str("horaireDebut"), course.str("horaireFin"), "Modifié")
                                .filter(String::isNotBlank).joinToString(" · "),
                            details.ifBlank { "Changement signalé dans le planning ÉcoleDirecte." },
                            schoolSortKey(course.str("date")),
                        )
                    }
                } else {
                    val root = (resp["timetable"] as? JsonObject) ?: resp
                    root.forEach { (weekName, weekValue) ->
                        val week = weekValue as? JsonObject ?: return@forEach
                        week.forEach { (day, dayValue) ->
                            (dayValue as? JsonArray)?.objects()?.forEachIndexed { index, course ->
                                val status = course.firstText("isAnnule", "annule", "status", "etat")
                                val changed = course.firstText("isModifie", "modifie", "modified").let { it == "1" || it.equals("true", true) }
                                val cancelled = status == "1" || status.equals("true", true) || status.contains("annul", true)
                                if (cancelled || changed) {
                                    val title = course.firstText("matiereEnseignee", "libelle", "matiere", "subject").ifBlank { "Cours" }
                                    rows += SchoolLine(
                                        "course-$weekName-$day-$index",
                                        title,
                                        listOf(day, schoolDayLabel(course.firstText("date", "jour")), course.firstText("horaireDebut"), if (cancelled) "Annulé" else "Modifié")
                                            .filter(String::isNotBlank).joinToString(" · "),
                                        listOf(course.firstText("enseignant", "professeur"), course.firstText("salle")).filter(String::isNotBlank).joinToString(" · "),
                                        schoolSortKey(course.firstText("date", "jour")).ifBlank { schoolSortKey(day) },
                                    )
                                }
                            }
                        }
                    }
                }
                courses = rows.sortedWith(compareBy<SchoolLine> { it.sortKey }.thenBy { it.title })
            } else errors += "Planning indisponible"
        }
        if (errors.size == 3) error = "ÉcoleDirecte est indisponible. Vérifie sa connexion dans Lumaris puis réessaie."
        else if (errors.isNotEmpty()) error = errors.joinToString(" · ")
        loading = false
        loaded = true
    }

    LaunchedEffect(Unit) { load() }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("ÉcoleDirecte", fontWeight = FontWeight.Bold, color = Color.White) },
                    actions = { IconButton(onClick = { scope.launch { load() } }) { Icon(Icons.Default.Refresh, "Actualiser", tint = Color.White) } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                PillPicker(listOf("Devoirs", "Notes", "Annulés · 3 mois"), listOf("Devoirs", "Notes", "Annulés · 3 mois").indexOf(section),
                    { section = listOf("Devoirs", "Notes", "Annulés · 3 mois")[it] }, Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                if (error != null) {
                    GlassCard(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), contentPadding = 12) {
                        Text(error.orEmpty(), color = Color(0xFFFFB0B9), fontSize = 12.sp)
                    }
                }
                val rows = when (section) { "Notes" -> marks; "Annulés · 3 mois" -> courses; else -> homeworks }
                when {
                    loading && !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = theme.accent) }
                    rows.isEmpty() -> EmptyState(
                        when (section) { "Notes" -> "Aucune note enregistrée"; "Annulés · 3 mois" -> "Aucun cours annulé ou modifié"; else -> "Aucun devoir enregistré" },
                        if (error == null) "Les données visibles ici viennent de la synchronisation ÉcoleDirecte du compte." else "Tu peux réessayer avec le bouton d’actualisation.",
                    )
                    else -> LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(rows, key = { it.id }) { row ->
                            GlassCard(contentPadding = 13) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(row.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    if (row.subtitle.isNotBlank()) Text(row.subtitle, color = theme.accent, fontSize = 11.sp)
                                    if (row.detail.isNotBlank()) Text(cleanSchoolText(row.detail), color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun JsonObject.firstText(vararg keys: String): String = keys.firstNotNullOfOrNull { key ->
    this[key]?.let { value -> (value as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
}.orEmpty()

private fun cleanSchoolText(raw: String): String =
    Html.fromHtml(raw, Html.FROM_HTML_MODE_COMPACT).toString().trim()

private fun schoolDayLabel(raw: String): String = runCatching {
    val date = LocalDate.parse(raw.take(10))
    date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("fr-FR")))
        .replaceFirstChar { it.uppercase(Locale.forLanguageTag("fr-FR")) }
}.getOrDefault(raw)

private fun schoolSortKey(raw: String): String {
    val value = raw.trim()
    return runCatching { LocalDate.parse(value.take(10)).toString() }.getOrElse { value }
}
