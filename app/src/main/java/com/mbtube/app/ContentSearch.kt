package com.mbtube.app

import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ContentSearch {
    private val initialized by lazy {
        NewPipe.init(object : Downloader() {
            override fun execute(request: Request): Response {
                val connection = URL(request.url()).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 15000
                    connection.readTimeout = 20000
                    connection.requestMethod = request.httpMethod()
                    request.headers().forEach { (name, values) ->
                        values.forEach { connection.addRequestProperty(name, it) }
                    }
                    request.dataToSend()?.let { bytes ->
                        connection.doOutput = true
                        connection.outputStream.use { it.write(bytes) }
                    }
                    val code = connection.responseCode
                    val body = (if (code >= 400) connection.errorStream else connection.inputStream)?.bufferedReader()?.use { it.readText() } ?: ""
                    return Response(code, connection.responseMessage ?: "", connection.headerFields.filterKeys { it != null }, body, connection.url.toString())
                } finally { connection.disconnect() }
            }
        })
        true
    }
    data class Quality(val height: Int, val video: String, val audio: String?)
    private val qualityCache = android.util.LruCache<String, List<Quality>>(12)
    fun qualities(id: String): List<Quality> = qualityCache.get(id) ?: emptyList()
    private val playbackCache = android.util.LruCache<String, Pair<Long, Pair<String, String?>>>(12)
    private val locks = Array(16) { kotlinx.coroutines.sync.Mutex() }
    fun invalidatePlayback(id: String) { playbackCache.remove(id); qualityCache.remove(id) }
    suspend fun playback(id: String): Pair<String, String?> {
        val lock = locks[(id.hashCode() and Int.MAX_VALUE) % locks.size]
        lock.lock()
        try {
            playbackCache.get(id)?.let { if (android.os.SystemClock.elapsedRealtime() - it.first < 90000) return it.second }
            val start = android.os.SystemClock.elapsedRealtime()
            val source = resolvePlayback(id)
            playbackCache.put(id, Pair(android.os.SystemClock.elapsedRealtime(), source))
            android.util.Log.i("MBPlayer", "resolve_ms=" + (android.os.SystemClock.elapsedRealtime() - start))
            return source
        } finally { lock.unlock() }
    }
    private suspend fun resolvePlayback(id: String): Pair<String, String?> = withContext(Dispatchers.IO) {
        check(initialized)
        require(Regex("[A-Za-z0-9_-]{11}").matches(id))
        val info = org.schabi.newpipe.extractor.stream.StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=" + id)
        val progressive = info.videoStreams.filter { it.isUrl && it.format == org.schabi.newpipe.extractor.MediaFormat.MPEG_4 }
        val video = info.videoOnlyStreams.filter { it.isUrl && it.format == org.schabi.newpipe.extractor.MediaFormat.MPEG_4 }
        val audio = info.audioStreams.filter { it.isUrl && it.format == org.schabi.newpipe.extractor.MediaFormat.M4A }.maxByOrNull { it.averageBitrate }
        fun height(s: org.schabi.newpipe.extractor.stream.VideoStream) = s.resolution.substringBefore("p").toIntOrNull() ?: 0
        val options = (progressive.map { Quality(height(it), it.content, null) } +
            (if (audio != null) video.map { Quality(height(it), it.content, audio.content) } else emptyList()))
            .filter { it.height > 0 }.distinctBy { it.height }.sortedBy { it.height }
        qualityCache.put(id, options)
        val best = video.filter { height(it) in 1..1080 }.maxByOrNull { height(it) }
        if (best != null && audio != null) return@withContext Pair(best.content, audio.content)
        val combined = progressive.maxByOrNull { height(it) } ?: info.videoStreams.filter { it.isUrl }.maxByOrNull { height(it) } ?: error("No playable combined stream; video=${info.videoStreams.size}, videoOnly=${info.videoOnlyStreams.size}, audio=${info.audioStreams.size}")
        Pair(combined.content, null)
    }
    suspend fun shorts(): List<VideoItem> {
        val collected = linkedMapOf<String, VideoItem>()
        var lastError: Exception? = null
        for (query in listOf("shorts", "viral shorts", "مقاطع قصيرة", "funny shorts")) {
            try {
                search(query).filter { item ->
                    val parts = item.duration.split(":").mapNotNull { it.toIntOrNull() }
                    parts.size == 2 && parts[0] * 60 + parts[1] in 1..180
                }.forEach { collected[it.id] = it }
                if (collected.size >= 8) break
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { lastError = e }
        }
        if (collected.isEmpty() && lastError != null) throw lastError
        android.util.Log.i("MBShorts", "short_candidates=" + collected.size)
        return collected.values.toList()
    }
    suspend fun search(query: String): List<VideoItem> = withContext(Dispatchers.IO) {
        check(initialized)
        val extractor = ServiceList.YouTube.getSearchExtractor(query)
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<StreamInfoItem>().mapNotNull { item ->
            val id = youtubeId(item.url) ?: Regex("/(?:shorts|live|embed)/([A-Za-z0-9_-]{11})(?:[/?#]|$)").find(item.url)?.groupValues?.get(1) ?: return@mapNotNull null
            val seconds = item.duration
            val duration = if (seconds < 0) "LIVE" else "%d:%02d".format(seconds / 60, seconds % 60)
            VideoItem(id, item.name, item.uploaderName ?: "", "", duration)
        }.distinctBy { it.id }
    }
}
