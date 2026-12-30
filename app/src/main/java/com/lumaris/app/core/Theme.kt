package com.lumaris.app.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.JsonObject
import kotlin.math.sin

/// Theme mirrored from the web dashboard customization
/// (GET /api/settings/customization → background_* fields).
/// Same gradient stops as the website: c1 0% → c2 50% → c3 100%.
data class AppTheme(
    val accent: Color = Color(0xFF00D4FF),
    val accentStrong: Color = Color(0xFF2B7FFF),
    val fontWeight: Int = 500,
    val fontSizeSp: Int = 16,
    private val c1: Color = Color(0xFF04070F),
    private val c2: Color = Color(0xFF0B2540),
    private val c3: Color = Color(0xFF1B4E8C),
    private val solidColor: Color? = null,
    private val gradientStyle: String = "diffuse",
    private val gradientDeg: Float = 135f,
) {
    companion object {
        val Fallback = AppTheme()

        fun from(settings: JsonObject): AppTheme {
            var accent = Color(0xFF00D4FF)
            var accentStrong = Color(0xFF2B7FFF)
            var c1 = Color(0xFF04070F)
            var c2 = Color(0xFF0B2540)
            var c3 = Color(0xFF1B4E8C)
            var solid: Color? = null
            var style = "diffuse"
            var deg = 135f
            var weight = 500
            var size = 16

            hex(settings.str("background_color_1"))?.let { accent = it; c1 = it }
            hex(settings.str("background_color_2"))?.let { accentStrong = it; c2 = it }
            hex(settings.str("background_color_3"))?.let { c3 = it }
            if (settings.str("background_type") == "solid") {
                hex(settings.str("background_solid_color"))?.let { solid = it }
            }
            settings.str("background_gradient_style").let {
                if (it == "radial" || it == "linear" || it == "diffuse") style = it
            }
            settings.str("background_gradient_orientation").removeSuffix("deg").toFloatOrNull()?.let { deg = it }
            settings.str("background_font_weight").toIntOrNull()?.let { weight = it }
            settings["background_font_size"]?.let {
                val s = it.toString().trim('"').toIntOrNull() ?: 0
                if (s in 14..28) size = s
            }
            return AppTheme(accent, accentStrong, weight, size, c1, c2, c3, solid, style, deg)
        }

        fun hex(s: String): Color? {
            var h = s.trim()
            if (h.startsWith("#")) h = h.drop(1)
            if (h.length != 6) return null
            val v = h.toLongOrNull(16) ?: return null
            return Color(
                red = ((v shr 16) and 0xFF) / 255f,
                green = ((v shr 8) and 0xFF) / 255f,
                blue = (v and 0xFF) / 255f,
            )
        }
    }

    /// Full-bleed background brush — call inside BoxWithConstraints so the
    /// gradient vector matches the real canvas size (like the website body).
    fun backgroundBrushes(width: Float, height: Float): List<Brush> {
        solidColor?.let { return listOf(Brush.linearGradient(listOf(it, it), Offset.Zero, Offset(width, height))) }
        val stops = listOf(c1, c2, c3)
        if (gradientStyle == "diffuse") {
            val radius = kotlin.math.hypot(width.toDouble(), height.toDouble()).toFloat() * 0.72f
            return listOf(
                Brush.linearGradient(listOf(c1, c1), Offset.Zero, Offset(width, height)),
                Brush.radialGradient(listOf(c2.copy(alpha = 0.48f), c2.copy(alpha = 0.14f), Color.Transparent), Offset(width * 0.12f, height * 0.16f), radius * 0.72f),
                Brush.radialGradient(listOf(c3.copy(alpha = 0.38f), c3.copy(alpha = 0.10f), Color.Transparent), Offset(width * 0.86f, height * 0.22f), radius * 0.66f),
                Brush.radialGradient(listOf(c2.copy(alpha = 0.30f), Color.Transparent), Offset(width * 0.57f, height * 0.94f), radius * 0.68f),
                Brush.radialGradient(listOf(c3.copy(alpha = 0.20f), Color.Transparent), Offset(width * 0.06f, height * 0.76f), radius * 0.54f),
            )
        }
        if (gradientStyle == "radial") return listOf(Brush.radialGradient(stops))
        // CSS angle (0deg = up, clockwise) → gradient start/end offsets
        val rad = Math.toRadians(gradientDeg.toDouble())
        val dx = sin(rad).toFloat()
        val dy = -kotlin.math.cos(rad).toFloat()
        // half-diagonal so corners are covered
        val diag = kotlin.math.hypot(width.toDouble(), height.toDouble()).toFloat() / 2f
        val cx = width / 2f; val cy = height / 2f
        val sx = cx - dx * diag; val sy = cy - dy * diag
        val ex = cx + dx * diag; val ey = cy + dy * diag
        return listOf(Brush.linearGradient(
            colors = stops,
            start = androidx.compose.ui.geometry.Offset(sx, sy),
            end = androidx.compose.ui.geometry.Offset(ex, ey),
        ))
    }

    /// Glass card style — mirrors .themeCard()/.liquidGlass() translucency.
    val cardColor: Color get() = Color.White.copy(alpha = 0.10f)
    val cardBorder: Color get() = Color.White.copy(alpha = 0.16f)
}

/// CompositionLocal carrying the account theme (like @EnvironmentObject store.theme).
val LocalAppTheme = staticCompositionLocalOf { AppTheme.Fallback }

data class LumarisDisplayPreferences(
    val density: String = "comfortable",
    val reduceMotion: Boolean = false,
    val notesLayout: String = "list",
    val notesSort: String = "gradeDate",
    val homeworkGrouping: String = "day",
)

object DisplayPreferencesState {
    var current by mutableStateOf(LumarisDisplayPreferences())
}

val LocalDisplayPreferences = staticCompositionLocalOf { LumarisDisplayPreferences() }
