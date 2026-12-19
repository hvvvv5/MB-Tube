package com.mbtube.app

import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

fun youtubeId(input: String): String? {
    val value = input.trim()
    val pattern = Regex("[A-Za-z0-9_-]{11}")
    if (pattern.matches(value)) return value
    val uri = Uri.parse(value)
    if (uri.scheme != "https" && uri.scheme != "http") return null
    val id = when (uri.host?.lowercase()) {
        "youtu.be" -> uri.pathSegments.firstOrNull()
        "youtube.com", "www.youtube.com", "m.youtube.com" -> when (uri.pathSegments.firstOrNull()) {
            "watch" -> uri.getQueryParameter("v")
            "shorts", "embed", "live" -> uri.pathSegments.getOrNull(1)
            else -> null
        }
        else -> null
    }
    return id?.takeIf { pattern.matches(it) }
}

@Composable
fun EmbeddedPlayer(id: String) {
    if (!Regex("[A-Za-z0-9_-]{11}").matches(id)) return
    key(id) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp).aspectRatio(16f / 9f),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mediaPlaybackRequiresUserGesture = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            return request.isForMainFrame
                        }
                    }
                    loadUrl("https://www.youtube.com/embed/" + id + "?playsinline=1", mapOf("Referer" to "https://" + context.packageName))
                }
            },
            onRelease = { view -> view.stopLoading(); view.destroy() }
        )
    }
}
