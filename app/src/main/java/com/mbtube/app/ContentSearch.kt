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
    suspend fun search(query: String): List<VideoItem> = withContext(Dispatchers.IO) {
        check(initialized)
        val extractor = ServiceList.YouTube.getSearchExtractor(query)
        extractor.fetchPage()
        extractor.initialPage.items.filterIsInstance<StreamInfoItem>().mapNotNull { item ->
            val id = youtubeId(item.url) ?: return@mapNotNull null
            val seconds = item.duration
            val duration = if (seconds < 0) "LIVE" else "%d:%02d".format(seconds / 60, seconds % 60)
            VideoItem(id, item.name, item.uploaderName ?: "", "", duration)
        }.distinctBy { it.id }
    }
}
