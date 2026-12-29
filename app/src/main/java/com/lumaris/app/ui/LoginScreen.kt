package com.lumaris.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.AuthManager
import kotlinx.coroutines.launch

/// Login — mirrors LoginView.swift (worker never responds on failure →
/// timeout/HTTP error = bad credentials).
@Composable
fun LoginScreen(auth: AuthManager, onLoggedIn: () -> Unit, onJoinQuiz: () -> Unit = {}) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B3F91), Color(0xFF1C8CFF), Color(0xFF8B5CF6))))
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Default.NightsStay,
            contentDescription = null,
            tint = Color(0xFF00D4FF),
            modifier = Modifier.height(72.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text("Lumaris", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            "Workspace, matières et révisions",
            color = Color.White.copy(alpha = 0.7f),
        )
        Spacer(Modifier.height(32.dp))

        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Identifiant") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Mot de passe") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        )

        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Color(0xFFFF80AB), style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                // Garde synchrone : enabled se met à jour à la recomposition,
                // un second tap rapide ne doit pas lancer une 2e requête.
                if (busy) return@Button
                busy = true; error = null
                scope.launch {
                    try {
                        auth.login(username.trim(), password)
                        onLoggedIn()
                    } catch (e: AuthManager.AuthError.BadCredentials) {
                        error = "Identifiants incorrects"
                    } catch (e: Exception) {
                        error = e.message ?: "Connexion impossible"
                    } finally { busy = false }
                }
            },
            enabled = !busy && username.isNotBlank() && password.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF00D4FF),
                contentColor = Color.Black,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.height(22.dp), strokeWidth = 2.dp, color = Color.Black)
            } else {
                Text("Se connecter", fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onJoinQuiz, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.SportsEsports, null, tint = Color.White, modifier = Modifier.padding(end = 8.dp))
            Text("Rejoindre un LumaQuiz sans compte", color = Color.White, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))
        TextButton(
            onClick = { runCatching { uriHandler.openUri("https://lumaris.fr.eu.org/pro") } },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Lumaris Pro · 99 € / an", fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    "Luma, IA des chapitres, synthèse et ÉcoleDirecte · 14 jours offerts",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Text("Renouvellement manuel · Découvrir ↗", style = MaterialTheme.typography.labelSmall, color = Color(0xFF00D4FF))
            }
        }
    }
}
