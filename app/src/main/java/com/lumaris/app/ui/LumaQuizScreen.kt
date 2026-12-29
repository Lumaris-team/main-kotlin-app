package com.lumaris.app.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.lumaris.app.core.Config

/// Public LumaQuiz entry. The player page is hosted on Lumaris and works
/// before login so guests can join a creator's quiz with only its invite code.
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LumaQuizScreen(startUrl: String? = null, onClose: () -> Unit = {}) {
    val context = LocalContext.current
    val webView = remember(context) { WebView(context) }
    var canGoBack by remember { mutableStateOf(false) }
    val initialUrl = remember(startUrl) {
        val candidate = startUrl?.takeIf {
            runCatching { Uri.parse(it).let { uri -> uri.scheme == "https" && uri.host == "lumaris.fr.eu.org" && uri.path == "/lumaquiz" } }.getOrDefault(false)
        }
        candidate ?: "${Config.siteBase}/lumaquiz"
    }
    BackHandler(enabled = canGoBack) { webView.goBack() }

    DisposableEffect(webView, initialUrl) {
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = false
        webView.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) { canGoBack = view.canGoBack() }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val host = request.url.host.orEmpty().lowercase()
                val allowedQuizWorker = host.startsWith("lumaquiz-client-worker.") && host.endsWith("-cloudflare-account.workers.dev")
                return host != "lumaris.fr.eu.org" && !allowedQuizWorker
            }
        }
        webView.loadUrl(initialUrl)
        onDispose { webView.stopLoading(); webView.destroy() }
    }

    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("LumaQuiz", color = Color.White) },
                    navigationIcon = {
                        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Fermer", tint = Color.White) }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
            }
        }
    }
}
