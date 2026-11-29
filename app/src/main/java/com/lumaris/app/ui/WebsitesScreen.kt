package com.lumaris.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.Row
import com.lumaris.app.core.str
import kotlinx.coroutines.launch

/// Websites — mirrors WebsitesView.swift: grid + favicon + add/edit/delete.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebsitesScreen(api: ApiClient) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var websites by remember { mutableStateOf(listOf<Row>()) }
    var loading by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Row?>(null) }

    suspend fun load() {
        loading = true
        websites = runCatching { api.websites() }.getOrDefault(emptyList())
        loading = false
    }
    LaunchedEffect(Unit) { load() }

    fun faviconUrl(url: String): String {
        var host = url
        val clean = if (url.startsWith("http")) url else "https://$url"
        host = android.net.Uri.parse(clean).host ?: host
        return "https://www.google.com/s2/favicons?domain=$host&sz=64"
    }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Websites", fontWeight = FontWeight.Bold, color = Color.White) },
                    actions = {
                        IconButton(onClick = { showAdd = true }) {
                            Icon(Icons.Default.Add, null, tint = Color.White)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            if (websites.isEmpty() && !loading) {
                EmptyState("Aucun website", "Ajoute tes sites préférés.")
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.padding(padding).fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(websites) { _, w ->
                        val name = w.str("name")
                        val url = w.str("url")
                        var menuOpen by remember { mutableStateOf(false) }
                        Box {
                            GlassCard(
                                contentPadding = 18,
                                modifier = Modifier.clickable {
                                    val target = if (url.startsWith("http")) url else "https://$url"
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                                },
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().height(90.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    AsyncImage(
                                        model = faviconUrl(url),
                                        contentDescription = name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(40.dp),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        name.ifEmpty { url },
                                        fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            // Long-press equivalent: small menu button overlay
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Modifier") }, onClick = { editing = w; menuOpen = false })
                                DropdownMenuItem(text = { Text("Supprimer", color = Color(0xFFEF5350)) }, onClick = {
                                    menuOpen = false
                                    scope.launch {
                                        runCatching { api.websiteDelete(name) }
                                        load()
                                    }
                                })
                            }
                            // trigger: tiny edit affordance top-right
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.align(Alignment.TopEnd).size(28.dp),
                            ) {
                                Icon(Icons.Default.Edit, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        WebsiteFormDialog("Ajouter un website", "", "") { n, u ->
            scope.launch {
                runCatching { api.websiteAdd(n, u) }
                load(); showAdd = false
            }
        } onClose = { showAdd = false }
    }
    editing?.let { w ->
        WebsiteFormDialog("Modifier ${w.str("name")}", w.str("name"), w.str("url")) { n, u ->
            scope.launch {
                runCatching { api.websiteUpdate(w.str("name"), n, u) }
                load(); editing = null
            }
        } onClose = { editing = null }
    }
}

@Composable
private fun WebsiteFormDialog(title: String, initialName: String, initialUrl: String, onClose: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var url by remember { mutableStateOf(initialUrl) }
    ThemedBackground {
        GlassCard(contentPadding = 20) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 17.sp)
                OutlinedTextField(name, { name = it }, label = { Text("Nom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(url, { url = it }, label = { Text("URL (ex. https://exemple.com)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onClose) { Text("Annuler") }
                    TextButton(onClick = { onSave(name.trim(), url.trim()) }, enabled = name.isNotBlank() && url.isNotBlank()) {
                        Text("Enregistrer", color = LocalAppTheme.current.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
