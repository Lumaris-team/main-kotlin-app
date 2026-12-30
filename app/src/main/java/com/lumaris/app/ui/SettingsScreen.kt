package com.lumaris.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.DisplayPreferencesState
import com.lumaris.app.core.LumarisDisplayPreferences
import com.lumaris.app.core.Store
import com.lumaris.app.core.str
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

/// Réglages — mirrors SettingsView.swift: customization (background +
/// typography) with live preview applied to the app theme.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(store: Store, api: ApiClient) {
    val storeState by store.state.collectAsState()
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()

    var backgroundType by remember { mutableStateOf("gradient") }
    var gradientStyle by remember { mutableStateOf("diffuse") }
    var gradientOrientation by remember { mutableStateOf("135deg") }
    var color1 by remember { mutableStateOf(Color(0xFF04070F)) }
    var color2 by remember { mutableStateOf(Color(0xFF0B2540)) }
    var color3 by remember { mutableStateOf(Color(0xFF1B4E8C)) }
    var solidColor by remember { mutableStateOf(Color(0xFF04070F)) }
    var fontWeight by remember { mutableStateOf("500") }
    var fontSize by remember { mutableDoubleStateOf(16.0) }

    var saving by remember { mutableStateOf(false) }
    var savedFlash by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var settingsSection by remember { mutableStateOf("appearance") }
    var activeSubpart by remember { mutableStateOf("background") }
    var subpartMenuOpen by remember { mutableStateOf(false) }
    var compactDensity by remember { mutableStateOf(false) }
    var reduceMotion by remember { mutableStateOf(false) }
    var notesLayout by remember { mutableStateOf("list") }
    var notesSort by remember { mutableStateOf("gradeDate") }
    var homeworkGrouping by remember { mutableStateOf("day") }
    var lumaPaletteId by remember { mutableStateOf("aurora") }
    var lumaMuted by remember { mutableStateOf(false) }
    var displayPreferencesLoaded by remember { mutableStateOf(false) }
    var displayPreferencesError by remember { mutableStateOf<String?>(null) }
    val settingsScroll = rememberScrollState()
    val sectionOffsets = remember { mutableStateMapOf<String, Int>() }

    val orientations = listOf("0deg", "45deg", "90deg", "135deg", "180deg", "225deg", "270deg", "315deg")
    val weights = listOf("400" to "Normal", "500" to "Moyen", "600" to "Semibold", "700" to "Gras", "800" to "Très gras")
    val fontSizes = listOf(14, 15, 16, 17, 18, 20, 22, 24, 26, 28)

    suspend fun load() {
        val s = runCatching { api.customization() }.getOrNull() ?: return
        backgroundType = s.str("background_type").ifEmpty { "gradient" }
        gradientStyle = s.str("background_gradient_style").ifEmpty { "diffuse" }
        gradientOrientation = s.str("background_gradient_orientation").ifEmpty { "135deg" }
        com.lumaris.app.core.AppTheme.hex(s.str("background_color_1"))?.let { color1 = it }
        com.lumaris.app.core.AppTheme.hex(s.str("background_color_3"))?.let { color3 = it }
        com.lumaris.app.core.AppTheme.hex(s.str("background_color_2"))?.let { color2 = it }
        com.lumaris.app.core.AppTheme.hex(s.str("background_solid_color"))?.let { solidColor = it }
        fontWeight = s.str("background_font_weight").ifEmpty { "500" }
        fontSize = (s["background_font_size"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() ?: 16.0
        loaded = true
    }
    LaunchedEffect(Unit) { if (!loaded) load() }

    LaunchedEffect(Unit) {
        runCatching { api.workspacePrefs() }.onSuccess { prefs ->
            lumaPaletteId = prefs["luma.appearance"]
                ?.let { (it as? JsonObject)?.get("value")?.toString()?.trim('"') }
                ?.takeIf { id -> id in lumaPaletteOptions.map { it.first } } ?: "aurora"
            lumaMuted = prefs["luma.voice.muted"]
                ?.let { (it as? JsonObject)?.get("value")?.jsonPrimitive?.booleanOrNull } ?: false
            val entry = prefs["app.settings.display"] as? JsonObject
            val value = entry?.get("value") as? JsonObject
            val taskFields = (prefs[Store.taskFieldsSetting] as? JsonObject)?.get("value") as? JsonObject
            taskFields?.let { store.applyTaskFieldVisibility(it) }
            if (value != null) {
                compactDensity = value["density"]?.jsonPrimitive?.contentOrNull == "compact"
                reduceMotion = value["reduceMotion"]?.jsonPrimitive?.booleanOrNull == true
                notesLayout = if (value["notesLayout"]?.jsonPrimitive?.contentOrNull == "subject") "table" else "list"
                notesSort = if (value["notesSort"]?.jsonPrimitive?.contentOrNull == "addedAt") "addedAt" else "gradeDate"
                homeworkGrouping = value["homeworkGrouping"]?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it == "subject" || it == "type" } ?: "day"
            }
            displayPreferencesLoaded = true
        }.onFailure {
            displayPreferencesError = "Préférences hors ligne"
        }
    }

    LaunchedEffect(displayPreferencesLoaded, compactDensity, reduceMotion, notesLayout, notesSort, homeworkGrouping) {
        if (!displayPreferencesLoaded) return@LaunchedEffect
        DisplayPreferencesState.current = LumarisDisplayPreferences(
            density = if (compactDensity) "compact" else "comfortable",
            reduceMotion = reduceMotion,
            notesLayout = notesLayout,
            notesSort = notesSort,
            homeworkGrouping = homeworkGrouping,
        )
        kotlinx.coroutines.delay(300)
        runCatching {
            api.workspacePrefPut("app.settings.display", buildJsonObject {
                put("density", if (compactDensity) "compact" else "comfortable")
                put("reduceMotion", reduceMotion)
                put("notesLayout", if (notesLayout == "table") "subject" else "list")
                put("notesSort", notesSort)
                put("homeworkGrouping", homeworkGrouping)
            })
        }.onSuccess { displayPreferencesError = null }
            .onFailure { displayPreferencesError = "Préférences non synchronisées" }
    }

    fun payload(): JsonObject = buildJsonObject {
        put("background_type", backgroundType)
        put("background_gradient_style", gradientStyle)
        put("background_gradient_orientation", gradientOrientation)
        put("background_color_1", hex(color1))
        put("background_color_2", hex(color2))
        put("background_color_3", hex(color3))
        put("background_solid_color", hex(solidColor))
        put("background_font_weight", fontWeight)
        put("background_font_size", fontSize)
    }

    // Live preview — rebuild theme while editing (store.theme is read-only;
    // preview happens via the emitted background below).
    fun refreshTheme() {
        // The app theme is derived from state.customization; writing the
        // payload back through a fake load is complex — instead we just let
        // the user see the preview swatch below.
    }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Réglages", fontWeight = FontWeight.Bold, color = Color.White) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize(),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("appearance" to "Apparence", "experience" to "Interface", "school" to "École").forEach { (key, label) ->
                        val selected = settingsSection == key
                        TextButton(
                            onClick = {
                                settingsSection = key
                                activeSubpart = when (key) {
                                    "appearance" -> "background"
                                    "experience" -> "interface"
                                    else -> "notes"
                                }
                                scope.launch { settingsScroll.scrollTo(0) }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(label, color = if (selected) theme.accent else Color.White.copy(alpha = 0.76f), fontSize = 12.sp)
                        }
                    }
                }

                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(settingsScroll).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val subparts = when (settingsSection) {
                        "appearance" -> listOf("background" to "Arrière-plan", "typography" to "Typographie")
                        "experience" -> listOf("interface" to "Interface et accessibilité", "luma" to "Luma")
                        else -> listOf("notes" to "Notes", "homework" to "Devoirs", "task-fields" to "Champs des tâches")
                    }
                    Box {
                        TextButton(onClick = { subpartMenuOpen = true }) {
                            val label = subparts.firstOrNull { it.first == activeSubpart }?.second ?: subparts.first().second
                            Text("Sous-partie · $label", color = theme.accent, fontSize = 12.sp)
                        }
                        DropdownMenu(expanded = subpartMenuOpen, onDismissRequest = { subpartMenuOpen = false }) {
                            subparts.forEach { (id, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (id == activeSubpart) Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(16.dp))
                                            Text(label)
                                        }
                                    },
                                    onClick = {
                                        activeSubpart = id
                                        subpartMenuOpen = false
                                        scope.launch { sectionOffsets[id]?.let { settingsScroll.animateScrollTo(it) } }
                                    },
                                )
                            }
                        }
                    }

                    if (settingsSection == "appearance") {
                // Live preview swatch
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(16.dp)),
                ) {
                    previewBrushes(backgroundType, gradientStyle, gradientOrientation, color1, color2, color3, solidColor)
                        .forEach { brush -> Box(Modifier.matchParentSize().background(brush)) }
                    Text("Aperçu", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp,
                        modifier = Modifier.align(Alignment.Center), fontWeight = FontWeight.SemiBold)
                }

                Box(Modifier.fillMaxWidth().onGloballyPositioned {
                    sectionOffsets["background"] = it.positionInParent().y.toInt() + settingsScroll.value
                }) {
                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Arrière-plan", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                        SegmentedPicker(
                            listOf("Dégradé" to "gradient", "Uni" to "solid"),
                            backgroundType,
                        ) { backgroundType = it }
                        if (backgroundType == "gradient") {
                            SegmentedPicker(listOf("Linéaire" to "linear", "Radial" to "radial", "Diffus" to "diffuse"), gradientStyle) { gradientStyle = it }
                            if (gradientStyle == "linear") {
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    orientations.forEach { o ->
                                        val selected = o == gradientOrientation
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(if (selected) theme.accent else Color.White.copy(alpha = 0.14f))
                                                .clickable { gradientOrientation = o }
                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                        ) {
                                            Text(o.removeSuffix("deg") + "°", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                        }
                                    }
                                }
                            }
                            ColorRow("Couleur 1 (accent)", color1) { color1 = it }
                            ColorRow("Couleur 3 (milieu)", color3) { color3 = it }
                            ColorRow("Couleur 2 (fin)", color2) { color2 = it }
                        } else {
                            ColorRow("Couleur unie", solidColor) { solidColor = it }
                        }
                    }
                }
                }

                Box(Modifier.fillMaxWidth().onGloballyPositioned {
                    sectionOffsets["typography"] = it.positionInParent().y.toInt() + settingsScroll.value
                }) {
                GlassCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Typographie", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                        var wExpanded by remember { mutableStateOf(false) }
                        Text("Gras : ${weights.firstOrNull { it.first == fontWeight }?.second ?: fontWeight}", color = Color.White, fontSize = 14.sp)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            weights.forEach { (w, label) ->
                                val selected = w == fontWeight
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) theme.accent else Color.White.copy(alpha = 0.14f))
                                        .clickable { fontWeight = w }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                ) {
                                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                }
                            }
                        }
                        Text("Taille : ${fontSize.toInt()} pt", color = Color.White, fontSize = 14.sp)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            fontSizes.forEach { s ->
                                val selected = s == fontSize.toInt()
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) theme.accent else Color.White.copy(alpha = 0.14f))
                                        .clickable { fontSize = s.toDouble() }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                ) {
                                    Text("$s", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                }
                            }
                        }
                    }
                }
                }

                Button(
                    onClick = {
                        scope.launch {
                            saving = true; error = null
                            try {
                                api.saveCustomization(payload())
                                savedFlash = true
                                kotlinx.coroutines.delay(1500)
                                savedFlash = false
                            } catch (e: Exception) { error = e.message }
                            saving = false
                        }
                    },
                    enabled = !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    if (saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                    else Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (savedFlash) "Enregistré !" else "Enregistrer les réglages")
                }

                error?.let { Text(it, color = Color(0xFFEF5350), fontSize = 13.sp) }
                    } else if (settingsSection == "experience") {
                        Box(Modifier.fillMaxWidth().onGloballyPositioned {
                            sectionOffsets["interface"] = it.positionInParent().y.toInt() + settingsScroll.value
                        }) {
                            GlassCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Interface", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                                    Text("Densité", color = Color.White, fontSize = 14.sp)
                                    SegmentedPicker(listOf("Confortable" to "comfortable", "Compacte" to "compact"), if (compactDensity) "compact" else "comfortable") {
                                        compactDensity = it == "compact"
                                    }
                                    Text("Accessibilité", color = Color.White, fontSize = 14.sp)
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Réduire les animations", color = Color.White.copy(alpha = .86f), fontSize = 13.sp)
                                        Switch(checked = reduceMotion, onCheckedChange = { reduceMotion = it })
                                    }
                                    displayPreferencesError?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp) }
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().onGloballyPositioned {
                            sectionOffsets["luma"] = it.positionInParent().y.toInt() + settingsScroll.value
                        }) {
                            GlassCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Luma", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                                    Text("Palette de la galaxie · synchronisée avec le site et les autres apps", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                                    lumaPaletteOptions.forEach { (id, label, colors) ->
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    lumaPaletteId = id
                                                    scope.launch { runCatching { api.workspacePrefPut("luma.appearance", kotlinx.serialization.json.JsonPrimitive(id)) } }
                                                }
                                                .padding(vertical = 5.dp, horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Box(
                                                Modifier.size(30.dp).clip(CircleShape)
                                                    .background(androidx.compose.ui.graphics.Brush.linearGradient(colors)),
                                            )
                                            Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                            if (lumaPaletteId == id) Icon(Icons.Default.CheckCircle, null, tint = colors.first(), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Couper la voix de Luma", color = Color.White, fontSize = 13.sp)
                                            Text("Garde les réponses à l’écran et coupe la synthèse vocale.", color = Color.White.copy(alpha = 0.56f), fontSize = 10.sp)
                                        }
                                        Switch(checked = lumaMuted, onCheckedChange = { value ->
                                            lumaMuted = value
                                            scope.launch { runCatching { api.workspacePrefPut("luma.voice.muted", kotlinx.serialization.json.JsonPrimitive(value)) } }
                                        })
                                    }
                                }
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().onGloballyPositioned {
                            sectionOffsets["notes"] = it.positionInParent().y.toInt() + settingsScroll.value
                        }) {
                            GlassCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Notes", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                                    Text("Présentation", color = Color.White.copy(alpha = .86f), fontSize = 13.sp)
                                    SegmentedPicker(listOf("Liste" to "list", "Tableau par matière" to "table"), notesLayout) { notesLayout = it }
                                    Text("Trier par", color = Color.White.copy(alpha = .86f), fontSize = 13.sp)
                                    SegmentedPicker(listOf("Date de la note" to "gradeDate", "Date d’ajout" to "addedAt"), notesSort) { notesSort = it }
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().onGloballyPositioned {
                            sectionOffsets["homework"] = it.positionInParent().y.toInt() + settingsScroll.value
                        }) {
                            GlassCard {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Devoirs", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                                    Text("Regrouper par défaut", color = Color.White.copy(alpha = .86f), fontSize = 13.sp)
                                    SegmentedPicker(listOf("Jour" to "day", "Matière" to "subject", "Type" to "type"), homeworkGrouping) { homeworkGrouping = it }
                                    displayPreferencesError?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp) }
                                }
                            }
                        }
                        Box(Modifier.fillMaxWidth().onGloballyPositioned {
                            sectionOffsets["task-fields"] = it.positionInParent().y.toInt() + settingsScroll.value
                        }) {
                            GlassCard {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Champs des tâches", fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 13.sp)
                                    Text("Les champs masqués ne sont plus affichés ni modifiables. Leurs données restent enregistrées et reviennent si vous les réactivez.", color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp)
                                    Store.taskFieldOptions.forEach { (key, label) ->
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(label, color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp, modifier = Modifier.weight(1f))
                                            Switch(
                                                checked = storeState.taskFieldVisibility[key] != false,
                                                onCheckedChange = { visible ->
                                                    scope.launch {
                                                        runCatching { store.setTaskFieldVisibility(key, visible) }
                                                            .onFailure { displayPreferencesError = "Champ non synchronisé" }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val lumaPaletteOptions = listOf(
    Triple("aurora", "Aurore", listOf(Color(0xFF80E9FF), Color(0xFF6D63FF), Color(0xFFEC71FF))),
    Triple("ocean", "Océan", listOf(Color(0xFF70F1E2), Color(0xFF1899FF), Color(0xFF5266FF))),
    Triple("solar", "Solaire", listOf(Color(0xFFFFD166), Color(0xFFFF6B6B), Color(0xFFB05CFF))),
    Triple("forest", "Forêt", listOf(Color(0xFFA8FF78), Color(0xFF36D1A5), Color(0xFF3D72FF))),
    Triple("rose", "Nébuleuse", listOf(Color(0xFFFF9BCB), Color(0xFFB485FF), Color(0xFF63C7FF))),
)

private fun hex(c: Color): String =
    "#%02x%02x%02x".format(
        (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt(),
    )

private fun previewBrushes(
    type: String, style: String, orientation: String,
    c1: Color, c2: Color, c3: Color, solid: Color,
): List<androidx.compose.ui.graphics.Brush> {
    if (type == "solid") return listOf(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(solid, solid)))
    val stops = listOf(c1, c2, c3)
    if (style == "diffuse") {
        return listOf(
            androidx.compose.ui.graphics.Brush.linearGradient(listOf(c1, c1), androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset(1000f, 600f)),
            androidx.compose.ui.graphics.Brush.radialGradient(listOf(c2.copy(alpha = 0.48f), c2.copy(alpha = 0.14f), Color.Transparent), androidx.compose.ui.geometry.Offset(120f, 96f), 500f),
            androidx.compose.ui.graphics.Brush.radialGradient(listOf(c3.copy(alpha = 0.38f), c3.copy(alpha = 0.10f), Color.Transparent), androidx.compose.ui.geometry.Offset(860f, 132f), 460f),
            androidx.compose.ui.graphics.Brush.radialGradient(listOf(c2.copy(alpha = 0.30f), Color.Transparent), androidx.compose.ui.geometry.Offset(570f, 564f), 470f),
            androidx.compose.ui.graphics.Brush.radialGradient(listOf(c3.copy(alpha = 0.20f), Color.Transparent), androidx.compose.ui.geometry.Offset(60f, 456f), 370f),
        )
    }
    if (style == "radial") return listOf(androidx.compose.ui.graphics.Brush.radialGradient(stops))
    val deg = orientation.removeSuffix("deg").toFloatOrNull() ?: 135f
    val rad = Math.toRadians(deg.toDouble())
    val dx = kotlin.math.sin(rad).toFloat()
    val dy = -kotlin.math.cos(rad).toFloat()
    val diag = 1.4f
    val sx = 0.5f - dx * diag / 2; val sy = 0.5f - dy * diag / 2
    val ex = 0.5f + dx * diag / 2; val ey = 0.5f + dy * diag / 2
    return listOf(androidx.compose.ui.graphics.Brush.linearGradient(
        colors = stops,
        start = androidx.compose.ui.geometry.Offset(sx * 1000, sy * 1000),
        end = androidx.compose.ui.geometry.Offset(ex * 1000, ey * 1000),
    ))
}

@Composable
private fun SegmentedPicker(options: List<Pair<String, String>>, current: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(4.dp),
    ) {
        options.forEach { (label, key) ->
            val selected = key == current
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) LocalAppTheme.current.accent else Color.Transparent)
                    .clickable { onSelect(key) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Color.White else Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

@Composable
private fun ColorRow(label: String, color: Color, onChange: (Color) -> Unit) {
    // Simple HSV-free picker: preset swatches + hex isn't trivial in Compose;
    // use a row of preset colors plus the current color preview.
    val presets = listOf(
        Color(0xFF0B3F91), Color(0xFF1C8CFF), Color(0xFF8B5CF6), Color(0xFF00D4FF),
        Color(0xFFEF5350), Color(0xFF4CAF50), Color(0xFFFFA726), Color(0xFF212121),
        Color(0xFFFFFFFF), Color(0xFFFF80AB), Color(0xFF69F0AE), Color(0xFFFFF176),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { p ->
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(p)
                        .border(2.dp, if (p == color) Color.White else Color.Transparent, CircleShape)
                        .clickable { onChange(p) },
                )
            }
        }
    }
}
