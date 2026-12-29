package com.lumaris.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.Row
import com.lumaris.app.core.str
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val translationLanguages = listOf(
    "fr" to "Français", "en" to "Anglais", "es" to "Espagnol", "de" to "Allemand",
    "it" to "Italien", "pt" to "Portugais", "nl" to "Néerlandais", "pl" to "Polonais",
    "ru" to "Russe", "uk" to "Ukrainien", "ar" to "Arabe", "zh" to "Chinois",
    "ja" to "Japonais", "ko" to "Coréen", "hi" to "Hindi", "tr" to "Turc",
    "el" to "Grec", "la" to "Latin", "he" to "Hébreu", "sv" to "Suédois",
    "da" to "Danois", "no" to "Norvégien", "fi" to "Finnois", "cs" to "Tchèque",
    "ro" to "Roumain", "hu" to "Hongrois", "bg" to "Bulgare", "hr" to "Croate",
    "id" to "Indonésien", "ms" to "Malais", "th" to "Thaï", "vi" to "Vietnamien",
    "ca" to "Catalan", "fa" to "Persan", "ur" to "Ourdou", "bn" to "Bengali",
    "sw" to "Swahili", "et" to "Estonien", "lv" to "Letton", "lt" to "Lituanien",
)

@Composable
fun TranslatorPane(api: ApiClient) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var source by remember { mutableStateOf("fr") }
    var target by remember { mutableStateOf("en") }
    var modelMenu by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var models by remember { mutableStateOf(emptyList<Row>()) }
    var model by remember { mutableStateOf("") }
    var loadingModels by remember { mutableStateOf(true) }
    var translating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching { api.aiModels("gemini") }.onSuccess { available ->
            models = available
            val saved = runCatching { api.workspacePrefs()["translation.config"] as? JsonObject }.getOrNull()
            val value = saved?.get("value") as? JsonObject
            val savedModel = value?.get("model")?.toString()?.trim('"').orEmpty()
            model = available.firstOrNull { it.str("nativeId").ifBlank { it.str("id") } == savedModel }
                ?.let { it.str("nativeId").ifBlank { it.str("id") } }
                ?: available.firstOrNull()?.let { it.str("nativeId").ifBlank { it.str("id") } }.orEmpty()
            value?.get("target")?.toString()?.trim('"')?.takeIf { code -> translationLanguages.any { it.first == code } }
                ?.let { target = it }
        }.onFailure { error = "Catalogue Gemini indisponible : ${it.message.orEmpty()}" }
        loadingModels = false
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Traduis un texte en gardant les formules, les nombres et la structure.", color = Color.White.copy(alpha = 0.67f), fontSize = 12.sp)
        GlassCard(contentPadding = 12) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Modèle Gemini", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Box {
                    OutlinedButton(
                        onClick = { modelMenu = true },
                        enabled = !loadingModels && models.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val selected = models.firstOrNull { it.str("nativeId").ifBlank { it.str("id") } == model }
                        Text(
                            when {
                                loadingModels -> "Chargement du catalogue…"
                                selected != null -> selected.str("label").ifBlank { model }
                                else -> "Configure Gemini dans les réglages IA"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                        models.forEach { item ->
                            val id = item.str("nativeId").ifBlank { item.str("id") }
                            DropdownMenuItem(
                                text = { Text(item.str("label").ifBlank { id }) },
                                onClick = { model = id; modelMenu = false },
                            )
                        }
                    }
                }
                Text("Le texte est envoyé à Gemini avec le modèle choisi dans ton compte.", color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LanguagePicker("Depuis", source, { source = it }, Modifier.weight(1f))
            IconButton(onClick = { val previous = source; source = target; target = previous }) {
                Icon(Icons.Default.SwapHoriz, "Inverser les langues", tint = Color.White.copy(alpha = 0.8f))
            }
            LanguagePicker("Vers", target, { target = it }, Modifier.weight(1f))
        }

        OutlinedTextField(
            value = input,
            onValueChange = { input = it.take(30_000); if (it != input) output = "" },
            modifier = Modifier.fillMaxWidth().height(170.dp),
            label = { Text("Texte à traduire") },
            placeholder = { Text("Colle ou écris ton texte…") },
            supportingText = { Text("${input.length} / 30 000") },
        )

        OutlinedButton(
            enabled = input.isNotBlank() && model.isNotBlank() && source != target && !translating,
            onClick = {
                translating = true
                error = null
                scope.launch {
                    try {
                        api.workspacePrefPut("translation.config", buildJsonObject {
                            put("provider", "gemini")
                            put("model", model)
                            put("target", target)
                        })
                        output = api.aiTranslate(input.trim(), source, target)
                            .getText("translation")
                            .ifBlank { throw IllegalStateException("Gemini n’a pas renvoyé de traduction.") }
                    } catch (e: Exception) {
                        error = when {
                            e.message.orEmpty().contains("gemini_translation_not_configured") -> "Choisis un modèle Gemini dans les réglages IA puis réessaie."
                            else -> e.message ?: "La traduction a échoué."
                        }
                    } finally { translating = false }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (translating) CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp)
            else Text("Traduire", fontWeight = FontWeight.SemiBold)
        }
        error?.let { Text(it, color = Color(0xFFFF9AAA), fontSize = 12.sp) }

        if (output.isNotBlank()) {
            GlassCard(contentPadding = 14) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Traduction", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { clipboard.setText(AnnotatedString(output)) }) {
                            Icon(Icons.Default.ContentCopy, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Copier")
                        }
                    }
                    Text(output, color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun LanguagePicker(label: String, code: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                Text(label, color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp)
                Text(translationLanguages.firstOrNull { it.first == code }?.second ?: code, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            translationLanguages.forEach { (language, name) ->
                DropdownMenuItem(
                    text = { Text(name, fontWeight = if (language == code) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { onSelect(language); expanded = false },
                )
            }
        }
    }
}

private fun JsonObject.getText(key: String): String = this[key]?.toString()?.trim('"').orEmpty()
