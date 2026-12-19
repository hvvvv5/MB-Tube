package com.mbtube.app

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyColumn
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
    var videoId by rememberSaveable { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(prefs.getStringSet("savedVideos", emptySet())?.toSet() ?: emptySet()) }
    var theme by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
    LaunchedEffect(theme) { prefs.edit().putInt("theme", theme).apply() }
    val dark = theme == 2 || theme == 3 || (theme == 0 && isSystemInDarkTheme())
    val colors = if (dark) darkColorScheme(primary = Color(0xFFFF777D), background = if (theme == 3) Color.Black else Color(0xFF141416), surface = if (theme == 3) Color.Black else Color(0xFF141416)) else lightColorScheme(primary = Color(0xFFB82036))
    val labels = listOf(tr("Home","الرئيسية"), "Shorts", tr("Subscriptions","الاشتراكات"), tr("Library","المكتبة"))
    val icons = listOf(Icons.Default.Home, Icons.Default.PlayCircle, Icons.Default.Subscriptions, Icons.Default.VideoLibrary)
    MaterialTheme(colorScheme = colors) {
        Scaffold(topBar = {
            TopAppBar(title = {
                if (search) TextField(value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text(tr("Search","بحث")) })
                else Text(if (page == 4) tr("Settings","الإعدادات") else "MB Tube")
            }, navigationIcon = {
                if (search || page == 4) IconButton(onClick = { search = false; page = 0 }) { Icon(Icons.Default.Close, tr("Close","إغلاق")) }
            }, actions = {
                IconButton(onClick = { search = !search }) { Icon(Icons.Default.Search, tr("Search","بحث")) }
                IconButton(onClick = { search = false; page = 4; videoId = null }) { Icon(Icons.Default.Settings, tr("Settings","الإعدادات")) }
            })
        }, bottomBar = {
            NavigationBar {
                labels.forEachIndexed { i, label ->
                    NavigationBarItem(selected = page == i, onClick = { page = i; search = false; videoId = null }, icon = { Icon(icons[i], null) }, label = { Text(label) })
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (videoId != null) {
                    val id = videoId!!
                    OutlinedButton(onClick = { videoId = null }) { Text(tr("Close player","إغلاق المشغل")) }
                    EmbeddedPlayer(id)
                    Button(onClick = { saved = if (id in saved) saved - id else saved + id; prefs.edit().putStringSet("savedVideos", saved).apply() }) { Text(if (id in saved) tr("Remove from library","حذف من المكتبة") else tr("Save to library","حفظ في المكتبة")) }
                } else if (page == 4) {
                    Text(tr("Appearance","المظهر"), style = MaterialTheme.typography.titleLarge)
                    listOf(tr("System","النظام"),tr("Light","فاتح"),tr("Dark","داكن"),"AMOLED").forEachIndexed { i, label ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = theme == i, onClick = { theme = i })
                            Text(label)
                        }
                    }
                } else {
                    if (search) {
                        Text(tr("Search or paste a video link","ابحث أو الصق رابط فيديو"), style = MaterialTheme.typography.titleLarge)
                        Button(enabled = youtubeId(query) != null, onClick = { videoId = youtubeId(query) }) { Text(tr("Play inside MB Tube","تشغيل داخل MB Tube")) }
                        Button(enabled = query.isNotBlank(), onClick = {
                            val uri = Uri.parse("https://www.youtube.com/results").buildUpon().appendQueryParameter("search_query", query.trim()).build()
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        }) { Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text(tr("Open results","فتح النتائج")) }
                        Text(tr("Results currently open in YouTube or your browser.","تفتح النتائج حالياً في يوتيوب أو المتصفح."), style = MaterialTheme.typography.bodySmall)
                    } else if (page == 0) {
                        FeedCategories(listOf(tr("All","الكل"),tr("Gaming","ألعاب"),tr("Technology","تقنية"),tr("Learning","تعليم")), category) { category = it }
                        Text(tr("Discover","اكتشف"), style = MaterialTheme.typography.titleLarge)
                        Text(tr("Connect a content source to populate your feed.","اربط مصدر محتوى لعرض الفيديوهات هنا."))
                        OutlinedButton(onClick = { search = true }) { Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text(tr("Find videos","ابحث عن فيديوهات")) }
                    } else if (page == 3) {
                        Text(tr("Your library","مكتبتك"), style = MaterialTheme.typography.titleLarge)
                        LazyColumn(Modifier.weight(1f)) { items(saved.size) { i -> val id = saved.sorted()[i]; ListItem(headlineContent = { Text(id) }, trailingContent = { IconButton(onClick = { videoId = id }) { Icon(Icons.Default.PlayCircle, tr("Play","تشغيل")) } }) } }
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
