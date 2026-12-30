package com.lumaris.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.AppTheme
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.LocalDisplayPreferences

/// Full-bleed themed background (gradient / radial / solid) — mirrors
/// AppTheme.backgroundView() applied behind every screen.
@Composable
fun ThemedBackground(content: @Composable () -> Unit) {
    val theme = LocalAppTheme.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            theme.backgroundBrushes(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()).forEach { brush ->
                Box(Modifier.fillMaxSize().background(brush))
            }
        }
        content()
    }
}

/// Liquid-glass style card — mirrors .themeCard() (translucent on gradient).
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    contentPadding: Int = 14,
    content: @Composable () -> Unit,
) {
    val theme = LocalAppTheme.current
    val displayPreferences = LocalDisplayPreferences.current
    val appliedPadding = if (displayPreferences.density == "compact") minOf(contentPadding, 10) else contentPadding
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = theme.cardColor,
    ) {
        Box(Modifier.padding(appliedPadding.dp)) { content() }
    }
}

/// Capsule picker — mirrors PillPicker (selected = accent fill).
@Composable
fun PillPicker(
    options: List<String>,
    selection: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalAppTheme.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.10f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEachIndexed { i, label ->
                val selected = i == selection
                Surface(
                    onClick = { onSelect(i) },
                    shape = RoundedCornerShape(50),
                    color = if (selected) theme.accent else Color.Transparent,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 34.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/// Small accent dot used in group headers when the group has a color.
@Composable
fun ColorDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color)
    )
}

/// Empty-state placeholder.
@Composable
fun EmptyState(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.9f))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
    }
}

/// Convenience: remember a mutable int state.
@Composable
fun rememberIntState(initial: Int) = remember { mutableIntStateOf(initial) }
