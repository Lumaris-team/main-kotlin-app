package com.lumaris.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sparkles
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Web
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.LocalAppTheme

/// Hub « Tout » — index of every Lumaris space (mirrors HubView.swift).
data class Section(val title: String, val icon: ImageVector)

val hubSections = listOf(
    Section("Accueil", Icons.Default.Home),
    Section("Tâches", Icons.Default.Checklist),
    Section("Planning", Icons.Default.CalendarMonth),
    Section("Matières", Icons.Default.Book),
    Section("ÉcoleDirecte", Icons.Default.School),
    Section("Luma", Icons.Default.GraphicEq),
    Section("LumaQuiz", Icons.Default.SportsEsports),
    Section("Intelligence IA", Icons.Default.Sparkles),
    Section("Fichiers", Icons.Default.Folder),
    Section("Websites", Icons.Default.Web),
    Section("Outils", Icons.Default.Widgets),
    Section("Réglages", Icons.Default.Settings),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HubScreen(onOpen: (String) -> Unit) {
    val theme = LocalAppTheme.current
    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Tout", fontWeight = FontWeight.Bold, color = Color.White) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val tiles = hubSections.map { it }
                androidx.compose.foundation.lazy.grid.items(tiles.size) { i ->
                    val s = tiles[i]
                    GlassCard(
                        contentPadding = 18,
                        modifier = Modifier.height(110.dp).clickable { onOpen(s.title) },
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(s.icon, null, tint = theme.accent, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(s.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
