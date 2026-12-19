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
import androidx.compose.foundation.clickable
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
    val prefs = remember { context.getSharedPreferences("mbtube", 0) }
    var category by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var search by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<VideoItem>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val feedQuery = if (search) submitted else if (page == 0) listOf("popular videos Morocco", "gaming", "technology", "education")[category] else ""
    LaunchedEffect(feedQuery, retry) {
        results = emptyList(); error = false; loading = feedQuery.isNotBlank()
        if (loading) try { results = ContentSearch.search(feedQuery) } catch (e: CancellationException) { throw e } catch (e: Exception) { error = true } finally { loading = false }
    }
    var videoId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(results, videoId) {
        if (videoId == null && results.isNotEmpty()) {
            try { ContentSearch.playback(results.first().id) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { }
        }
    }
    var selectedItem by remember { mutableStateOf<VideoItem?>(null) }
    BackHandler(videoId != null || search || page == 4) { if (videoId != null) videoId = null else { search = false; page = 0 } }
    var saved by remember { mutableStateOf(prefs.getStringSet("savedVideos", emptySet())?.toSet() ?: emptySet()) }
    var theme by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
    LaunchedEffect(theme) { prefs.edit().putInt("theme", theme).apply() }
    val dark = theme == 2 || theme == 3 || (theme == 0 && isSystemInDarkTheme())
    val colors = if (dark) darkColorScheme(primary = Color(0xFFFF777D), background = if (theme == 3) Color.Black else Color(0xFF141416), surface = if (theme == 3) Color.Black else Color(0xFF141416)) else lightColorScheme(primary = Color(0xFFB82036))
    val labels = listOf(tr("Home","الرئيسية"), "Shorts", tr("Subscriptions","الاشتراكات"), tr("Library","المكتبة"))
    val icons = listOf(Icons.Default.Home, Icons.Default.PlayCircle, Icons.Default.Subscriptions, Icons.Default.VideoLibrary)
    MaterialTheme(colorScheme = colors) {
        Scaffold(topBar = {
            if (videoId == null) TopAppBar(title = {
                if (search) TextField(value = query, onValueChange = { query = it }, singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { submitted = query.trim(); retry++ }), placeholder = { Text(tr("Search","بحث")) })
                else Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.PlayCircle, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)); Text(if (page == 4) tr("Settings","الإعدادات") else "MB Tube") }
            }, navigationIcon = {
                if (search || page == 4) IconButton(onClick = { search = false; page = 0 }) { Icon(Icons.Default.Close, tr("Close","إغلاق")) }
            }, actions = {
                IconButton(onClick = { if (search) { submitted = query.trim(); retry++ } else { search = true; submitted = "" }; videoId = null }) { Icon(Icons.Default.Search, tr("Search","بحث")) }
                IconButton(onClick = { search = false; page = 4; videoId = null }) { Icon(Icons.Default.Settings, tr("Settings","الإعدادات")) }
            })
        }, bottomBar = {
            if (videoId == null) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                labels.forEachIndexed { i, label ->
                    NavigationBarItem(selected = page == i, onClick = { page = i; search = false; videoId = null }, icon = { Icon(icons[i], null) }, label = { Text(label) }, colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent))
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = if (videoId != null || page == 0) 0.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (videoId != null) {
                    val id = videoId!!
                    NativePlayer(id)
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Column(Modifier.padding(horizontal = 12.dp)) {
                                selectedItem?.takeIf { it.id == id }?.let { item ->
                                    Text(item.title, style = MaterialTheme.typography.titleLarge)
                                    
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IconButton(onClick = { videoId = null }) { Icon(Icons.Default.KeyboardArrowDown, tr("Close player","إغلاق المشغل")) }
                                    FilledTonalButton(onClick = { saved = if (id in saved) saved - id else saved + id; prefs.edit().putStringSet("savedVideos", saved).apply() }) { Icon(if (id in saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, null); Spacer(Modifier.width(6.dp)); Text(if (id in saved) tr("Saved","محفوظ") else tr("Save","حفظ")) }
                                    IconButton(onClick = { val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, "https://www.youtube.com/watch?v=" + id) }; context.startActivity(android.content.Intent.createChooser(intent, null)) }) { Icon(Icons.Default.Share, tr("Share","مشاركة")) }
                                }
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
                            results.isEmpty() -> Text(if (feedQuery.isBlank()) tr("Enter a search term","اكتب كلمة البحث") else tr("No videos found","لا توجد نتائج"))
                            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    } else if (page == 3) {
                        Text(tr("Your library","مكتبتك"), style = MaterialTheme.typography.titleLarge)
                        LazyColumn(Modifier.weight(1f)) { items(saved.size) { i -> val id = saved.sorted()[i]; ListItem(headlineContent = { Text(id) }, leadingContent = { AsyncImage(model = "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg", contentDescription = null, modifier = Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop) }, trailingContent = { IconButton(onClick = { videoId = id }) { Icon(Icons.Default.PlayCircle, tr("Play","تشغيل")) } }) } }
                        listOf(Icons.Default.History to tr("History","السجل"), Icons.Default.WatchLater to tr("Watch later","المشاهدة لاحقاً"), Icons.Default.PlaylistPlay to tr("Playlists","قوائم التشغيل")).forEach { (icon, label) ->
                            ListItem(headlineContent = { Text(label) }, supportingContent = { Text(tr("Not connected yet","غير مرتبط بعد")) }, leadingContent = { Icon(icon, null) })
                            HorizontalDivider()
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
