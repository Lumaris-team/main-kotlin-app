package com.lumaris.app.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.VideoFile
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.LocalAppTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/// Fichiers — MEGA browser via /api/files/* (mirrors FilesView.swift).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(api: ApiClient) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var folders by remember { mutableStateOf(listOf<ApiClient.FileItem>()) }
    var files by remember { mutableStateOf(listOf<ApiClient.FileItem>()) }
    var path by remember { mutableStateOf(listOf<String>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf<String?>(null) }

    val currentPath = path.joinToString("/")

    suspend fun load() {
        loading = true; error = null
        try {
            val (f, fo) = api.filesList(currentPath)
            files = f; folders = fo
        } catch (e: Exception) { error = e.message } finally { loading = false }
    }

    LaunchedEffect(currentPath) { load() }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        if (path.isEmpty()) Text("Fichiers", fontWeight = FontWeight.Bold, color = Color.White)
                        else Text(path.last(), fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    },
                    navigationIcon = {
                        if (path.isNotEmpty()) {
                            IconButton(onClick = { path = path.dropLast(1) }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                // Breadcrumb
                if (path.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Crumb("racine") { path = emptyList() }
                        path.forEachIndexed { i, p ->
                            Text("›", color = Color.White.copy(alpha = 0.4f), fontSize = 12.sp)
                            Crumb(p) { path = path.take(i + 1) }
                        }
                    }
                }

                when {
                    loading && folders.isEmpty() && files.isEmpty() ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = theme.accent)
                        }
                    folders.isEmpty() && files.isEmpty() ->
                        EmptyState("Dossier vide", error ?: "Aucun fichier ici.")
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(folders, key = { "d-${it.path}" }) { f ->
                            FileRow(f, Icons.Default.Folder, theme.accent) {
                                path = path + f.name
                            }
                        }
                        items(files, key = { "f-${it.path}" }) { f ->
                            FileRow(f, iconFor(f.name), Color.White.copy(alpha = 0.7f)) {
                                downloading = f.name
                                scope.launch {
                                    try {
                                        val url = api.fileDownloadUrl(f.path)
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    } catch (e: Exception) { error = e.message }
                                    downloading = null
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    downloading?.let {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = theme.accent)
                    Column {
                        Text(it, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        Text("Ouverture de $it…", fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Crumb(title: String, action: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = action)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun FileRow(item: ApiClient.FileItem, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    GlassCard(contentPadding = 12, modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(26.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!item.isFolder && item.size > 0) Text(formatSize(item.size), fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
                    if (item.modified.isNotEmpty()) {
                        Text(item.modified.take(10), fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
                    }
                }
            }
            if (!item.isFolder) Icon(Icons.Default.Download, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
            else Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(18.dp))
        }
    }
}

private fun iconFor(name: String): ImageVector {
    return when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> Icons.Default.Description
        "png", "jpg", "jpeg", "gif", "webp" -> Icons.Default.Image
        "mp4", "mov", "m4v" -> Icons.Default.VideoFile
        "mp3", "wav", "m4a" -> Icons.Default.MusicNote
        "zip", "rar", "7z", "tar", "gz" -> Icons.Default.InsertDriveFile
        "xls", "xlsx", "csv" -> Icons.Default.TableChart
        "ppt", "pptx" -> Icons.Default.PieChart
        else -> Icons.Default.InsertDriveFile
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes o"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.0f Ko".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f Mo".format(mb)
    return "%.2f Go".format(mb / 1024.0)
}
