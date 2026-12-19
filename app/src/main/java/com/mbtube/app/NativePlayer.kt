package com.mbtube.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativePlayer(id: String) {
    val context = LocalContext.current
    val ar = java.util.Locale.getDefault().language == "ar"
    var attempt by remember(id) { mutableIntStateOf(0) }
    var resumePosition by remember(id) { mutableLongStateOf(0L) }
    var recoveryCount by remember(id) { mutableIntStateOf(0) }
    var repeat by remember(id) { mutableStateOf(false) }
    var speed by remember(id) { mutableFloatStateOf(1f) }
    key(id, attempt) {
        val player = remember { ExoPlayer.Builder(context).setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder().setBufferDurationsMs(25000, 60000, 1000, 3500).build()).build() }
        var status by remember { mutableStateOf(if (ar) "جار تحميل الفيديو" else "Loading video") }
        var failed by remember { mutableStateOf(false) }
        val startedAt = remember { android.os.SystemClock.elapsedRealtime() }
        DisposableEffect(player) {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (!failed) status = when (state) {
                        Player.STATE_READY -> ""
                        Player.STATE_BUFFERING -> if (ar) "جار التخزين المؤقت" else "Buffering"
                        Player.STATE_ENDED -> if (ar) "انتهى الفيديو" else "Ended"
                        else -> status
                    }
                }
                override fun onRenderedFirstFrame() {
                    android.util.Log.i("MBPlayer", "first_frame_ms=" + (android.os.SystemClock.elapsedRealtime() - startedAt))
                }
                override fun onPlayerError(error: PlaybackException) {
                    failed = true
                    status = error.errorCodeName
                    android.util.Log.e("MBPlayer", error.errorCodeName, error)
                }
            }
            player.addListener(listener)
            onDispose { player.removeListener(listener); player.release() }
        }
        LaunchedEffect(id) {
            try {
                val (video, audio) = ContentSearch.playback(id)
                val factory = ProgressiveMediaSource.Factory(DefaultHttpDataSource.Factory().setConnectTimeoutMs(15000).setReadTimeoutMs(20000))
                val v = factory.createMediaSource(MediaItem.fromUri(video))
                player.setMediaSource(if (audio != null) MergingMediaSource(v, factory.createMediaSource(MediaItem.fromUri(audio))) else v)
                player.seekTo(resumePosition)
                player.repeatMode = if (repeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                player.setPlaybackSpeed(speed)
                player.prepare()
                player.playWhenReady = true
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                failed = true
                status = e.javaClass.simpleName + ": " + (e.message?.take(180) ?: "Unknown source error")
                android.util.Log.e("MBPlayer", "Source resolution failed: " + e.javaClass.simpleName + ": " + (e.message?.take(180) ?: ""))
            }
        }
        var settingsOpen by remember { mutableStateOf(false) }
        LaunchedEffect(failed, status) {
            if (failed || status == "Buffering" || status == "جار التخزين المؤقت") {
                kotlinx.coroutines.delay(if (failed) 1500L else 15000L)
                if (recoveryCount < 2 && player.playWhenReady) {
                    resumePosition = player.currentPosition.coerceAtLeast(0L)
                    recoveryCount++
                    ContentSearch.invalidatePlayback(id)
                    attempt++
                }
            }
        }
        Column {
            AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = true; findViewById<android.view.View>(androidx.media3.ui.R.id.exo_settings)?.setOnClickListener { settingsOpen = true } } }, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f), onRelease = { it.player = null })
            if (settingsOpen) {
                var speedMenu by remember { mutableStateOf(false) }
                ModalBottomSheet(onDismissRequest = { settingsOpen = false }) {
                    if (speedMenu) {
                        ListItem(headlineContent = { Text(if (ar) "سرعة التشغيل" else "Playback speed") }, leadingContent = { IconButton(onClick = { speedMenu = false }) { Icon(Icons.Default.ArrowBack, null) } })
                        listOf(0.25f,0.5f,0.75f,1f,1.25f,1.5f,1.75f,2f).forEach { value ->
                            TextButton(onClick = { speed = value; player.setPlaybackSpeed(value); speedMenu = false }, modifier = Modifier.fillMaxWidth()) { Text(if (speed == value) "✓ ${value}x" else "${value}x") }
                        }
                    } else {
                        ListItem(headlineContent = { Text(if (ar) "إعدادات التشغيل" else "Playback settings") })
                        TextButton(onClick = { speedMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.PlayCircle, null); Spacer(Modifier.width(16.dp)); Text(if (ar) "سرعة التشغيل" else "Playback speed", Modifier.weight(1f)); Text("${speed}x"); Icon(Icons.Default.ChevronRight, null)
                        }
                        ListItem(headlineContent = { Text(if (ar) "تكرار الفيديو" else "Repeat video") }, leadingContent = { Icon(Icons.Default.Repeat, null) }, trailingContent = { Switch(checked = repeat, onCheckedChange = { repeat = it; player.repeatMode = if (it) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }) })
                        ListItem(headlineContent = { Text(if (ar) "كتم الصوت" else "Mute") }, leadingContent = { Icon(Icons.Default.VolumeOff, null) }, trailingContent = { var muted by remember { mutableStateOf(player.volume == 0f) }; Switch(checked = muted, onCheckedChange = { muted = it; player.volume = if (it) 0f else 1f }) })
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
            if (status.isNotEmpty()) Text(status)
            if (failed) OutlinedButton(onClick = { resumePosition = player.currentPosition.coerceAtLeast(0L); recoveryCount = 0; ContentSearch.invalidatePlayback(id); attempt++ }) { Text(if (ar) "إعادة المحاولة" else "Retry") }
        }
    }
}
