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
    var attempt by remember(id) { mutableIntStateOf(0) }
    var status by remember(id, attempt) { mutableStateOf("Loading player…") }
    var ready by remember(id, attempt) { mutableStateOf(false) }
    var web by remember(id, attempt) { mutableStateOf<WebView?>(null) }
    var playing by remember(id, attempt) { mutableStateOf(false) }
    val ar = java.util.Locale.getDefault().language == "ar"
    Column {
        key(id, attempt) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                factory = { context ->
                    WebView(context).apply {
                        web = this
                        setLayerType(android.view.View.LAYER_TYPE_NONE, null)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mediaPlaybackRequiresUserGesture = true
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                                val msg = message.message()
                                if (msg.startsWith("MB_STATE:")) { android.util.Log.i("MBPlayer", msg); playing = msg == "MB_STATE:1" }
                                if (msg.startsWith("MB_ERROR:")) android.util.Log.e("MBPlayer", msg)
                                if (msg == "MB_READY") { ready = true; status = "" }
                                if (msg.startsWith("MB_ERROR:")) { ready = false; status = "YouTube: " + msg.substringAfter(":") }
                                return super.onConsoleMessage(message)
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                return request.isForMainFrame && request.url.host != "www.youtube.com"
                            }
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                                if (request.isForMainFrame) { ready = false; status = error.description.toString() }
                            }
                        }
                        val origin = "https://" + context.packageName
                        val html = """
                            <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                            <meta name="referrer" content="strict-origin-when-cross-origin">
                            <style>html,body,#player{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head>
                            <body><div id="player"></div><script src="https://www.youtube.com/iframe_api"></script>
                            <script>
                            function onYouTubeIframeAPIReady(){
                              window.mbPlayer = new YT.Player('player',{videoId:'$id',playerVars:{playsinline:1,origin:'$origin'},
                              events:{onReady:function(){console.log('MB_READY')},onStateChange:function(e){console.log('MB_STATE:'+e.data)},onError:function(e){console.log('MB_ERROR:'+e.data)}}});
                            }
                            </script></body></html>
                        """.trimIndent()
                        loadDataWithBaseURL(origin + "/", html, "text/html", "UTF-8", null)
                    }
                },
                onRelease = { view -> web = null; view.stopLoading(); view.onPause(); view.destroy() }
            )
        }
        LaunchedEffect(id, attempt) {
            kotlinx.coroutines.delay(15000)
            if (!ready && status == "Loading player…") status = if (ar) "انتهت مهلة تحميل المشغل" else "Player loading timed out"
        }
        if (ready && !playing) {
            Button(onClick = { web?.evaluateJavascript("if(window.mbPlayer){window.mbPlayer.playVideo();}", null) }) { Text(if (ar) "تشغيل الفيديو" else "Play video") }
        }
        if (!ready) {
            Text(if (ar && status == "Loading player…") "جار تحميل المشغل…" else status)
            OutlinedButton(onClick = { attempt++ }) { Text(if (ar) "إعادة المحاولة" else "Retry") }
        }
    }
}
