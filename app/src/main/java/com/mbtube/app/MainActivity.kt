package com.mbtube.app

import android.os.Bundle
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import kotlinx.coroutines.CancellationException
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.util.Locale

class MainActivity : ComponentActivity() {
    var pipMode by mutableStateOf(false)
        private set
    var canPip = false
    fun openPip() {
        if (canPip && packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            try { enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).build()) } catch (_: IllegalStateException) { } catch (_: IllegalArgumentException) { }
        }
    }
    override fun onUserLeaveHint() { super.onUserLeaveHint(); if (canPip) openPip() }
    override fun onPictureInPictureModeChanged(inPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode, newConfig)
        pipMode = inPictureInPictureMode
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MBTube() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MBTube() {
    val ar = Locale.getDefault().language == "ar"
    fun tr(en: String, arabic: String) = if (ar) arabic else en
    val context = LocalContext.current
    val host = context as? MainActivity
    val pip = host?.pipMode == true
    val prefs = remember { context.getSharedPreferences("mbtube", 0) }
    var category by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var search by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var history by remember { mutableStateOf(prefs.getString("searchHistory", "")!!.split("\n").filter { it.isNotBlank() }) }
    fun recordSearch(value: String) {
        if (value.isBlank()) return
        history = (listOf(value) + history.filter { it != value }).take(30)
        prefs.edit().putString("searchHistory", history.joinToString("\n")).apply()
    }
    var watched by remember { mutableStateOf(prefs.getString("watchHistory", "")!!.split(",").filter { it.isNotBlank() }) }
    var libraryTab by remember { mutableIntStateOf(0) }
    var submitted by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<VideoItem>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val feedQuery = if (search) submitted else if (page == 0) listOf("popular videos Morocco", "gaming", "technology", "education")[category] else if (page == 1) "short videos #shorts" else ""
    LaunchedEffect(feedQuery, retry) {
        results = emptyList(); error = false; loading = feedQuery.isNotBlank()
        if (loading) try { results = if (!search && page == 1) ContentSearch.shorts() else ContentSearch.search(feedQuery) } catch (e: CancellationException) { throw e } catch (e: Exception) { error = true } finally { loading = false }
    }
    var videoId by rememberSaveable { mutableStateOf<String?>(null) }
    DisposableEffect(videoId, host) { host?.canPip = false; onDispose { host?.canPip = false } }
    LaunchedEffect(results, videoId) {
        if (videoId == null && results.isNotEmpty()) {
            try { ContentSearch.playback(results.first().id) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { }
        }
    }
    LaunchedEffect(videoId) {
        videoId?.let { id ->
            watched = (listOf(id) + watched.filter { it != id }).take(100)
            prefs.edit().putString("watchHistory", watched.joinToString(",")).apply()
        }
    }
    LaunchedEffect(results) {
        val editor = prefs.edit()
        results.forEach { editor.putString("title_" + it.id, it.title) }
        editor.apply()
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var minimized by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(videoId) { minimized = false }
    LaunchedEffect(videoId) { expanded = false }
    DisposableEffect(expanded) {
        val activity = context as? android.app.Activity
        val controller = activity?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
        if (expanded) { controller?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars()); controller?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
        onDispose { controller?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
    var selectedItem by remember { mutableStateOf<VideoItem?>(null) }
    BackHandler(videoId != null || search || page == 4) { if (expanded) expanded = false else if (videoId != null && !minimized) minimized = true else if (search || page == 4) { search = false; page = 0 } else if (videoId != null) videoId = null else { search = false; page = 0 } }
    var saved by remember { mutableStateOf(prefs.getStringSet("savedVideos", emptySet())?.toSet() ?: emptySet()) }
    var theme by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
    LaunchedEffect(theme) { prefs.edit().putInt("theme", theme).apply() }
    val dark = theme == 2 || theme == 3 || (theme == 0 && isSystemInDarkTheme())
    val colors = if (dark) darkColorScheme(primary = Color(0xFFFF777D), background = if (theme == 3) Color.Black else Color(0xFF141416), surface = if (theme == 3) Color.Black else Color(0xFF141416)) else lightColorScheme(primary = Color(0xFFB82036))
    val labels = listOf(tr("Home","الرئيسية"), "Shorts", tr("Subscriptions","الاشتراكات"), tr("Library","المكتبة"))
    val icons = listOf(Icons.Default.Home, Icons.Default.PlayCircle, Icons.Default.Subscriptions, Icons.Default.VideoLibrary)
    MaterialTheme(colorScheme = colors) {
        Scaffold(topBar = {
            if (!pip && (videoId == null || minimized)) TopAppBar(title = {
                if (search) OutlinedTextField(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), value = query, onValueChange = { query = it }, singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { submitted = query.trim(); recordSearch(submitted); retry++ }), placeholder = { Text(tr("Search","بحث")) }, trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = ""; submitted = "" }) { Icon(Icons.Default.Close, tr("Clear","مسح")) } })
                else Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.PlayCircle, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Text(if (page == 4) tr("Settings","الإعدادات") else "MB Tube", style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
            }, navigationIcon = {
                if (search || page == 4) IconButton(onClick = { search = false; page = 0 }) { Icon(Icons.Default.Close, tr("Close","إغلاق")) }
            }, actions = {
                IconButton(onClick = { if (search) { submitted = query.trim(); recordSearch(submitted); retry++ } else { search = true; submitted = "" }; if (!minimized) videoId = null }) { Icon(Icons.Default.Search, tr("Search","بحث")) }
                IconButton(onClick = { search = false; page = 4; if (!minimized) videoId = null }) { Icon(Icons.Default.Settings, tr("Settings","الإعدادات")) }
            })
        }, bottomBar = {
            if (!pip && (videoId == null || minimized)) NavigationBar(modifier = Modifier.height(64.dp), containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                labels.forEachIndexed { i, label ->
                    NavigationBarItem(selected = page == i, onClick = { page = i; search = false; if (!minimized) videoId = null }, icon = { Icon(icons[i], null) }, label = { Text(label, fontSize = 10.sp, maxLines = 1) }, colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent))
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = if ((videoId != null && !minimized) || page == 0 || page == 1) 0.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (videoId != null) {
                    val activeId = videoId!!
                    Row(Modifier.fillMaxWidth().then(if (pip || expanded) Modifier.weight(1f) else Modifier.heightIn(max = if (minimized) 72.dp else 320.dp)), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.then(if (minimized && !pip) Modifier.width(114.dp).height(64.dp) else if (pip || expanded) Modifier.fillMaxSize() else Modifier.fillMaxWidth())) {
                            NativePlayer(activeId, expanded = expanded || pip, onExpand = { expanded = !expanded }, compact = minimized && !pip, pipMode = pip, onPlayingChanged = { host?.canPip = it })
                        }
                        if (minimized && !pip) {
                            Text(prefs.getString("title_" + activeId, activeId).orEmpty(), Modifier.weight(1f).clickable { minimized = false }.padding(8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = { minimized = false }) { Icon(Icons.Default.Fullscreen, tr("Expand","توسيع")) }
                            IconButton(onClick = { videoId = null; minimized = false }) { Icon(Icons.Default.Close, tr("Close","إغلاق")) }
                        }
                    }
                }
                if (pip || expanded && videoId != null) {
                    // Keep only the existing video surface visible in system PiP.
                } else if (videoId != null && !minimized) {
                    val id = videoId!!
                    if (!expanded) LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Column(Modifier.padding(horizontal = 12.dp)) {
                                var titleExpanded by remember(id) { mutableStateOf(false) }
                                val title = selectedItem?.takeIf { it.id == id }?.title ?: prefs.getString("title_" + id, id).orEmpty()
                                Text(title, Modifier.fillMaxWidth().clickable { titleExpanded = !titleExpanded }, style = MaterialTheme.typography.titleLarge, maxLines = if (titleExpanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                                        Icon(Icons.Default.PlayCircle, null, Modifier.padding(8.dp).size(24.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(tr("Video actions","خيارات الفيديو"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { host?.openPip() }) { Icon(Icons.Default.PictureInPictureAlt, tr("Picture in picture","صورة داخل صورة")) }
                                    IconButton(onClick = { minimized = true }) { Icon(Icons.Default.KeyboardArrowDown, tr("Minimize player","تصغير المشغل")) }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    FilledTonalButton(onClick = { saved = if (id in saved) saved - id else saved + id; prefs.edit().putStringSet("savedVideos", saved).apply() }) {
                                        Icon(if (id in saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, null); Spacer(Modifier.width(6.dp)); Text(if (id in saved) tr("Saved","محفوظ") else tr("Save","حفظ"))
                                    }
                                    FilledTonalButton(onClick = { val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, "https://www.youtube.com/watch?v=" + id) }; context.startActivity(android.content.Intent.createChooser(intent, null)) }) {
                                        Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text(tr("Share","مشاركة"))
                                    }
                                    FilledTonalButton(onClick = { val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager; clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Video", "https://www.youtube.com/watch?v=" + id)) }) {
                                        Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text(tr("Copy link","نسخ الرابط"))
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                            HorizontalDivider()
                        }
                        item { Text(tr("More videos","فيديوهات أخرى"), Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium) }
                        val others = results.filter { it.id != id }
                        items(others.size, key = { others[it].id }) { i ->
                            val item = others[i]
                            Column(Modifier.clickable { selectedItem = item; videoId = item.id }) {
                                AsyncImage(model = "https://i.ytimg.com/vi/" + item.id + "/hqdefault.jpg", contentDescription = item.title, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Crop)
                                Text(item.title, Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                } else if (page == 4) {
                    Text(tr("Appearance","المظهر"), style = MaterialTheme.typography.titleLarge)
                    listOf(tr("System","النظام"),tr("Light","فاتح"),tr("Dark","داكن"),"AMOLED").forEachIndexed { i, label ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = theme == i, onClick = { theme = i })
                            Text(label)
                        }
                    }
                } else {
                    if (search || page == 0) {
                        if (!search) FeedCategories(listOf(tr("All","الكل"),tr("Gaming","ألعاب"),tr("Technology","تقنية"),tr("Learning","تعليم")), category) { category = it }
                        if (search && youtubeId(query) != null) Button(onClick = { videoId = youtubeId(query) }) { Text(tr("Play link","تشغيل الرابط")) }
                        when {
                            loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                            error -> { Text(tr("Could not load videos","تعذر تحميل الفيديوهات")); OutlinedButton(onClick = { retry++ }) { Text(tr("Retry","إعادة المحاولة")) } }
                            search && feedQuery.isBlank() -> LazyColumn {
                                items(history.size) { i ->
                                    val term = history[i]
                                    ListItem(headlineContent = { Text(term) }, leadingContent = { Icon(Icons.Default.History, null) }, modifier = Modifier.clickable { query = term; submitted = term; recordSearch(term); retry++ }, trailingContent = { IconButton(onClick = { history = history.filter { it != term }; prefs.edit().putString("searchHistory", history.joinToString("\n")).apply() }) { Icon(Icons.Default.Close, tr("Remove","حذف")) } })
                                }
                            }
                            results.isEmpty() -> Text(if (feedQuery.isBlank()) tr("Enter a search term","اكتب كلمة البحث") else tr("No videos found","لا توجد نتائج"))
                            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(results.size, key = { results[it].id }) { i ->
                                    val item = results[i]
                                    var menu by remember { mutableStateOf(false) }
                                    Box {
                                        VideoCard(item, { selectedItem = item; videoId = item.id }, { menu = true }, tr("Options","خيارات")) {
                                            AsyncImage(model = "https://i.ytimg.com/vi/" + item.id + "/hqdefault.jpg", contentDescription = item.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                        }
                                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                            DropdownMenuItem(text = { Text(tr("Save to library","حفظ في المكتبة")) }, onClick = { saved = saved + item.id; prefs.edit().putStringSet("savedVideos", saved).apply(); menu = false })
                                        }
                                    }
                                }
                            }
                        }
                    } else if (page == 1) {
                        when {
                            loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                            error || results.isEmpty() -> TextButton(onClick = { retry++ }) { Text(tr("Reload short videos","إعادة تحميل المقاطع القصيرة")) }
                            else -> {
                                val pager = rememberPagerState { results.size }
                                VerticalPager(state = pager, modifier = Modifier.fillMaxSize()) { index ->
                                    val item = results[index]
                                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                                        if (pager.settledPage == index && videoId == null) NativePlayer(item.id, onExpand = { selectedItem = item; videoId = item.id }, shortMode = true)
                                        else AsyncImage(model = "https://i.ytimg.com/vi/" + item.id + "/hqdefault.jpg", contentDescription = item.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                        Column(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            IconButton(onClick = { saved = if (item.id in saved) saved - item.id else saved + item.id; prefs.edit().putStringSet("savedVideos", saved).apply() }) { Icon(if (item.id in saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, tr("Save","حفظ"), tint = Color.White) }
                                            Text(tr("Save","حفظ"), color = Color.White, style = MaterialTheme.typography.labelSmall)
                                            IconButton(onClick = { val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, "https://www.youtube.com/shorts/" + item.id) }; context.startActivity(android.content.Intent.createChooser(intent, null)) }) { Icon(Icons.Default.Share, tr("Share","مشاركة"), tint = Color.White) }
                                            Text(tr("Share","مشاركة"), color = Color.White, style = MaterialTheme.typography.labelSmall)
                                        }
                                        Surface(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(end = 64.dp, bottom = 36.dp), color = Color.Black.copy(alpha = 0.55f)) {
                                            Text(item.title, Modifier.padding(12.dp), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (page == 3) {
                        Text(tr("Your library","مكتبتك"), style = MaterialTheme.typography.titleLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = libraryTab == 0, onClick = { libraryTab = 0 }, label = { Text(tr("Saved","المحفوظات")) })
                            FilterChip(selected = libraryTab == 1, onClick = { libraryTab = 1 }, label = { Text(tr("History","السجل")) })
                        }
                        val entries = if (libraryTab == 0) saved.sorted() else watched
                        LazyColumn(Modifier.weight(1f)) {
                            items(entries.size, key = { entries[it] }) { i ->
                                val id = entries[i]
                                ListItem(headlineContent = { Text(prefs.getString("title_" + id, id) ?: id) },
                                    modifier = Modifier.clickable { videoId = id },
                                    leadingContent = { AsyncImage(model = "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg", contentDescription = null, modifier = Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop) },
                                    trailingContent = { IconButton(onClick = {
                                        if (libraryTab == 0) { saved = saved - id; prefs.edit().putStringSet("savedVideos", saved).apply() }
                                        else { watched = watched.filter { it != id }; prefs.edit().putString("watchHistory", watched.joinToString(",")).apply() }
                                    }) { Icon(Icons.Default.Delete, tr("Remove","حذف")) } })
                            }
                        }
                    } else {
                        Text(labels[page], style = MaterialTheme.typography.headlineSmall)
                        Text(tr("Content source not connected yet","لم يتم ربط مصدر المحتوى بعد"))
                    }
                }
            }
        }
    }
}
