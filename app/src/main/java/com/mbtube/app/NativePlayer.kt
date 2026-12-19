package com.mbtube.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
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
fun NativePlayer(id: String, expanded: Boolean = false, onExpand: () -> Unit = {}, shortMode: Boolean = false, compact: Boolean = false, pipMode: Boolean = false, onPlayingChanged: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val playingCallback by rememberUpdatedState(onPlayingChanged)
    val expandCallback by rememberUpdatedState(onExpand)
    val ar = java.util.Locale.getDefault().language == "ar"
    var attempt by remember(id) { mutableIntStateOf(0) }
    var resumePosition by remember(id) { mutableLongStateOf(if (shortMode) 0L else context.getSharedPreferences("mbtube_positions", 0).getLong(id, 0L)) }
    var recoveryCount by remember(id) { mutableIntStateOf(0) }
    var repeat by remember(id) { mutableStateOf(shortMode) }
    var speed by remember(id) { mutableFloatStateOf(1f) }
    var quality by remember(id) { mutableIntStateOf(0) }
    var muted by remember(id) { mutableStateOf(false) }
    var sleepMinutes by remember(id) { mutableIntStateOf(0) }
    var sleepDeadline by remember(id) { mutableLongStateOf(0L) }
    val prefs = remember { context.getSharedPreferences("mbtube_positions", 0) }
    var shouldPlay by remember(id) { mutableStateOf(true) }
    key(id, attempt) {
        val player = remember { ExoPlayer.Builder(context).setSeekBackIncrementMs(10000).setSeekForwardIncrementMs(10000).setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder().setBufferDurationsMs(15000, 45000, 750, 2500).build()).build() }
        var status by remember { mutableStateOf(if (ar) "جار تحميل الفيديو" else "Loading video") }
        var failed by remember { mutableStateOf(false) }
        val startedAt = remember { android.os.SystemClock.elapsedRealtime() }
        DisposableEffect(player) {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { playingCallback(isPlaying) }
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
            onDispose { playingCallback(false); if (player.currentPosition > 0) prefs.edit().putLong(id, player.currentPosition).apply(); player.removeListener(listener); player.release() }
        }
        var options by remember { mutableStateOf(emptyList<ContentSearch.Quality>()) }
        LaunchedEffect(id) {
            try {
                val defaultSource = ContentSearch.playback(id)
                if (quality != 0) options = ContentSearch.qualities(id)
                val chosen = options.firstOrNull { it.height == quality }
                val (video, audio) = chosen?.let { Pair(it.video, it.audio) } ?: defaultSource
                val factory = ProgressiveMediaSource.Factory(DefaultHttpDataSource.Factory().setConnectTimeoutMs(15000).setReadTimeoutMs(20000))
                val v = factory.createMediaSource(MediaItem.fromUri(video))
                player.setMediaSource(if (audio != null) MergingMediaSource(v, factory.createMediaSource(MediaItem.fromUri(audio))) else v)
                player.seekTo(resumePosition)
                player.repeatMode = if (repeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                player.setPlaybackSpeed(speed)
                player.prepare()
                player.volume = if (muted) 0f else 1f
                player.playWhenReady = shouldPlay
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                failed = true
                status = e.javaClass.simpleName + ": " + (e.message?.take(180) ?: "Unknown source error")
                android.util.Log.e("MBPlayer", "Source resolution failed: " + e.javaClass.simpleName + ": " + (e.message?.take(180) ?: ""))
            }
        }
        LaunchedEffect(sleepMinutes) {
            if (sleepMinutes > 0) {
                kotlinx.coroutines.delay((sleepDeadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L))
                player.pause()
                sleepMinutes = 0
            }
        }
        var settingsOpen by remember { mutableStateOf(false) }
        var controlsLocked by remember { mutableStateOf(false) }
        LaunchedEffect(settingsOpen) { if (settingsOpen && options.isEmpty()) { try { options = ContentSearch.qualities(id) } catch (e: CancellationException) { throw e } catch (_: Exception) {} } }
        LaunchedEffect(compact, pipMode) { if (compact || pipMode) settingsOpen = false }
        
        LaunchedEffect(failed, status) {
            if (failed || status == "Buffering" || status == "جار التخزين المؤقت") {
                kotlinx.coroutines.delay(if (failed) 1500L else 15000L)
                if (recoveryCount < 2 && (failed || player.playWhenReady)) {
                    if (player.currentPosition > 0L) resumePosition = player.currentPosition
                    shouldPlay = player.playWhenReady
                    recoveryCount++
                    ContentSearch.invalidatePlayback(id)
                    attempt++
                }
            }
        }
        Column(Modifier.then(if (expanded || shortMode) Modifier.fillMaxSize() else Modifier.fillMaxWidth())) {
            Box(Modifier.then(if (expanded || shortMode) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth())) {
            AndroidView(factory = { PlayerView(it).apply {
                this.player = player
                useController = true
                setShowNextButton(false)
                setShowPreviousButton(false)
                setControllerShowTimeoutMs(3000)
                setControllerHideOnTouch(true)
                setKeepContentOnPlayerReset(true)
                setFullscreenButtonClickListener { expandCallback() }
                findViewById<android.view.View>(androidx.media3.ui.R.id.exo_settings)?.setOnClickListener { settingsOpen = true }
            } }, update = { it.setFullscreenButtonState(expanded); it.useController = !compact && !controlsLocked && !pipMode; if (compact || controlsLocked || pipMode) it.hideController() },
                modifier = if (compact) Modifier.fillMaxWidth().height(64.dp) else if (expanded || shortMode) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                onRelease = { it.player = null })
            if (controlsLocked && !compact && !pipMode) IconButton(onClick = { controlsLocked = false }, modifier = Modifier.align(Alignment.TopEnd)) { Icon(Icons.Default.Lock, if (ar) "إلغاء القفل" else "Unlock", tint = Color.White) }
            }
            if (settingsOpen && !pipMode && !compact) {
                var speedMenu by remember { mutableStateOf(false) }
                var qualityMenu by remember { mutableStateOf(false) }
                var sleepMenu by remember { mutableStateOf(false) }
                ModalBottomSheet(onDismissRequest = { settingsOpen = false }) {
                    if (qualityMenu) {
                        ListItem(headlineContent = { Text(if (ar) "جودة الفيديو" else "Video quality") }, leadingContent = { IconButton(onClick = { qualityMenu = false }) { Icon(Icons.Default.ArrowBack, null) } })
                        (listOf(0) + options.map { it.height }).forEach { value ->
                            TextButton(onClick = {
                                resumePosition = player.currentPosition.coerceAtLeast(0L)
                                shouldPlay = player.playWhenReady
                                settingsOpen = false
                                if (quality != value) { quality = value; attempt++ }
                            }, modifier = Modifier.fillMaxWidth()) { Text((if (quality == value) "✓ " else "") + if (value == 0) (if (ar) "افتراضية" else "Default") else "${value}p") }
                        }
                    } else if (sleepMenu) {
                        ListItem(headlineContent = { Text(if (ar) "مؤقت النوم" else "Sleep timer") }, leadingContent = { IconButton(onClick = { sleepMenu = false }) { Icon(Icons.Default.ArrowBack, null) } })
                        listOf(0, 15, 30, 60, 90).forEach { value ->
                            TextButton(onClick = { sleepMinutes = value; sleepDeadline = android.os.SystemClock.elapsedRealtime() + value * 60000L; sleepMenu = false }, modifier = Modifier.fillMaxWidth()) { Text((if (sleepMinutes == value) "✓ " else "") + if (value == 0) (if (ar) "إيقاف" else "Off") else "${value} min") }
                        }
                    } else if (speedMenu) {
                        ListItem(headlineContent = { Text(if (ar) "سرعة التشغيل" else "Playback speed") }, leadingContent = { IconButton(onClick = { speedMenu = false }) { Icon(Icons.Default.ArrowBack, null) } })
                        listOf(0.25f,0.5f,0.75f,1f,1.25f,1.5f,1.75f,2f,2.5f,3f).forEach { value ->
                            TextButton(onClick = { speed = value; player.setPlaybackSpeed(value); speedMenu = false }, modifier = Modifier.fillMaxWidth()) { Text(if (speed == value) "✓ ${value}x" else "${value}x") }
                        }
                    } else {
                        ListItem(headlineContent = { Text(if (ar) "إعدادات التشغيل" else "Playback settings") })
                        TextButton(onClick = { qualityMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Settings, null); Spacer(Modifier.width(16.dp)); Text(if (ar) "الجودة" else "Quality", Modifier.weight(1f)); Text(if (quality == 0) (if (ar) "افتراضية" else "Default") else "${quality}p"); Icon(Icons.Default.ChevronRight, null)
                        }
                        TextButton(onClick = { sleepMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Schedule, null); Spacer(Modifier.width(16.dp)); Text(if (ar) "مؤقت النوم" else "Sleep timer", Modifier.weight(1f)); Text(if (sleepMinutes == 0) "—" else "${sleepMinutes} min"); Icon(Icons.Default.ChevronRight, null)
                        }
                        TextButton(onClick = { speedMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.PlayCircle, null); Spacer(Modifier.width(16.dp)); Text(if (ar) "سرعة التشغيل" else "Playback speed", Modifier.weight(1f)); Text("${speed}x"); Icon(Icons.Default.ChevronRight, null)
                        }
                        ListItem(headlineContent = { Text(if (ar) "قفل الشاشة" else "Lock controls") }, leadingContent = { Icon(Icons.Default.Lock, null) }, modifier = Modifier.pointerInput(Unit) { detectTapGestures(onTap = { controlsLocked = true; settingsOpen = false }) })
                        ListItem(headlineContent = { Text(if (ar) "تكرار الفيديو" else "Repeat video") }, leadingContent = { Icon(Icons.Default.Repeat, null) }, trailingContent = { Switch(checked = repeat, onCheckedChange = { repeat = it; player.repeatMode = if (it) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }) })
                        ListItem(headlineContent = { Text(if (ar) "كتم الصوت" else "Mute") }, leadingContent = { Icon(Icons.Default.VolumeOff, null) }, trailingContent = { Switch(checked = muted, onCheckedChange = { muted = it; player.volume = if (it) 0f else 1f }) })
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
            if (!pipMode && !compact && status.isNotEmpty() && !failed) Text(status, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelSmall)
            if (!pipMode && !compact && failed) OutlinedButton(onClick = { resumePosition = player.currentPosition.coerceAtLeast(0L); recoveryCount = 0; ContentSearch.invalidatePlayback(id); attempt++ }) { Text(if (ar) "إعادة المحاولة" else "Retry") }
        }
    }
}
