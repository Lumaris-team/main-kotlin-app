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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.Row
import com.lumaris.app.core.Store
import com.lumaris.app.core.asArray
import com.lumaris.app.core.bool
import com.lumaris.app.core.int
import com.lumaris.app.core.str
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.Calendar

/// Emploi du temps — mirrors TimetableView.swift: week picker → day chips →
/// course cards. ED 2FA questionnaire relayed via dialog.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(store: Store, api: ApiClient) {
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()

    var data by remember { mutableStateOf<JsonObject?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var qcm by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var week by remember { mutableIntStateOf(0) } // 0 cette semaine, 1 suivante
    var dayIndex by remember { mutableIntStateOf(-1) } // -1 = aujourd'hui

    val days = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi")
    val dayLabels = listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam")
    val weekKeys = listOf("semaineA", "semaineB")

    val weekData = (data?.get(weekKeys[week]) as? JsonObject)

    val selectedDay = if (dayIndex in days.indices) dayIndex else {
        if (week == 0) {
            val wd = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) // 1=dimanche
            mapOf(2 to 0, 3 to 1, 4 to 2, 5 to 3, 6 to 4, 7 to 5)[wd] ?: 0
        } else 0
    }

    val courses = (weekData?.get(days[selectedDay]).asArray())
        .mapNotNull { it as? JsonObject }
        .sortedBy { it.str("horaireDebut") }

    suspend fun load() {
        loading = true; error = null
        try {
            val resp = api.edGet("timetable", mapOf("filter" to "true"))
            if (resp.bool("qcm_required")) {
                val props = (resp["propositions"] as? kotlinx.serialization.json.JsonArray)
                    ?.mapNotNull { el -> (el as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull } ?: emptyList()
                qcm = resp.str("question") to props
                return
            }
            if ((resp["timetable"] as? JsonObject)?.let { it.containsKey("json") || (it["ok"]?.toString() == "false") } == true) {
                throw ApiClient.APIError.Worker(resp.str("error"))
            }
            data = resp
        } catch (e: Exception) {
            error = e.message
        } finally { loading = false }
    }

    LaunchedEffect(Unit) { if (data == null) load() }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Emploi du temps", fontWeight = FontWeight.Bold, color = Color.White) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                PillPicker(listOf("Cette semaine", "Semaine prochaine"), week, { week = it }, Modifier.padding(horizontal = 16.dp).padding(top = 10.dp))

                // Day chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    days.indices.forEach { i ->
                        val selected = i == selectedDay
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) theme.accent else Color.White.copy(alpha = 0.14f))
                                .clickable { dayIndex = i }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(dayLabels[i], fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else Color.White)
                        }
                    }
                }

                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = theme.accent)
                    }
                    error != null -> EmptyState("ÉcoleDirecte indisponible", error ?: "")
                    courses.isEmpty() -> EmptyState("Aucun cours", "Pas de cours ce jour-là.")
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(courses) { c -> CourseCard(c, theme.accent) }
                    }
                }
            }
        }
    }

    qcm?.let { (question, props) ->
        AlertDialog(
            onDismissRequest = { qcm = null },
            title = { Text("Vérification") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("ÉcoleDirecte demande une vérification.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                    Text(question, fontWeight = FontWeight.Bold, color = Color.White)
                    props.forEachIndexed { i, prop ->
                        Button(
                            onClick = {
                                qcm = null
                                scope.launch {
                                    runCatching {
                                        api.edPost("qcm", buildJsonObject { put("choice", i) })
                                    }
                                    load()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.14f), contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${('A' + i)}. $prop")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { qcm = null }) { Text("Plus tard") } },
        )
    }
}

@Composable
private fun CourseCard(course: Row, accent: Color) {
    val cancelled = course.bool("isAnnule") || course.str("isAnnule") == "true"
    GlassCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${course.str("horaireDebut")} – ${course.str("horaireFin")}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accent)
                Text(
                    course.str("matiereEnseignee").ifEmpty { course.str("libelle") },
                    fontWeight = FontWeight.Medium, color = Color.White, fontSize = 15.sp,
                )
                if (course.str("enseignant").isNotEmpty()) {
                    Text(course.str("enseignant"), fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
                }
                if (course.str("salle").isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.LocationOn, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(12.dp))
                        Text(course.str("salle"), fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
                    }
                }
            }
            if (cancelled) Text("Annulé", fontSize = 11.sp, color = Color(0xFFEF5350), fontWeight = FontWeight.SemiBold)
        }
    }
}
