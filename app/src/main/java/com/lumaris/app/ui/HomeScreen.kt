package com.lumaris.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sparkles
import androidx.compose.material.icons.filled.Web
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.AuthManager
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.Store
import com.lumaris.app.core.bool
import com.lumaris.app.core.date
import com.lumaris.app.core.int
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/// Accueil — greeting + clock + quick stats + section links (mirrors HomeView.swift).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(store: Store, auth: AuthManager, username: String?, onOpen: (String) -> Unit) {
    val state by store.state.collectAsState()
    val theme = LocalAppTheme.current

    // Live clock (30s tick like the Swift timer)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    val timeStr = remember(now) {
        SimpleDateFormat("HH:mm", Locale.forLanguageTag("fr-FR")).format(Date(now))
    }

    val todayCount = remember(state.tables) {
        store.allRows().count { (_, row) ->
            val d = row.date("task_date") ?: row.date("due_date") ?: return@count false
            val cal = java.util.Calendar.getInstance()
            val a = java.util.Calendar.getInstance().apply { time = d }
            cal.get(java.util.Calendar.YEAR) == a.get(java.util.Calendar.YEAR) &&
                cal.get(java.util.Calendar.DAY_OF_YEAR) == a.get(java.util.Calendar.DAY_OF_YEAR)
        }
    }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Accueil", fontWeight = FontWeight.Bold, color = Color.White) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Hero
                GlassCard(contentPadding = 20) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(8.dp).background(theme.accent, androidx.compose.foundation.shape.CircleShape))
                            Text("Espace personnel", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.7f))
                        }
                        Text("Bonjour,\n${username ?: "vous"}.", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(
                            "Tout ce dont vous avez besoin pour apprendre, organiser et progresser — réuni dans un seul espace.",
                            fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                }

                // Stats
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(Icons.Default.Checklist, "$todayCount", "aujourd'hui", Modifier.weight(1f))
                    StatCard(Icons.Default.Book, "${state.subjects.size}", "matières", Modifier.weight(1f))
                    StatCard(Icons.Default.Home, timeStr, "heure", Modifier.weight(1f))
                }

                // Quick links
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinkRow("Tâches", Icons.Default.Checklist) { onOpen("Tâches") }
                    LinkRow("Planning", Icons.Default.CalendarMonth) { onOpen("Planning") }
                    LinkRow("Matières", Icons.Default.Book) { onOpen("Matières") }
                    LinkRow("ÉcoleDirecte", Icons.Default.School) { onOpen("ÉcoleDirecte") }
                    LinkRow("Luma", Icons.Default.GraphicEq) { onOpen("Luma") }
                    LinkRow("LumaQuiz", Icons.Default.SportsEsports) { onOpen("LumaQuiz") }
                    LinkRow("Intelligence IA", Icons.Default.Sparkles) { onOpen("Intelligence IA") }
                    LinkRow("Fichiers", Icons.Default.Folder) { onOpen("Fichiers") }
                    LinkRow("Websites", Icons.Default.Web) { onOpen("Websites") }
                    LinkRow("Outils", Icons.Default.Widgets) { onOpen("Outils") }
                    LinkRow("Réglages", Icons.Default.Settings) { onOpen("Réglages") }
                }
            }
        }
    }
}

@Composable
private fun StatCard(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier) {
    val theme = LocalAppTheme.current
    GlassCard(modifier = modifier, contentPadding = 14) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, null, tint = theme.accent, modifier = Modifier.size(20.dp))
            Text(value, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp, maxLines = 1)
            Text(label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
        }
    }
}

@Composable
private fun LinkRow(title: String, icon: ImageVector, onClick: () -> Unit) {
    val theme = LocalAppTheme.current
    GlassCard(modifier = Modifier.clickable(onClick = onClick), contentPadding = 12) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = theme.accent, modifier = Modifier.size(24.dp))
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
        }
    }
}
