package com.loqy.music.data

import android.net.Uri
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * YouTube solo audio, extraído en el propio teléfono con NewPipeExtractor (sin servidor externo).
 * Lo que se guarda es "youtube:VIDEO_ID". La URL real del audio caduca en unas horas,
 * así que se resuelve justo al reproducir (ver MusicService → ResolvingDataSource).
 */
object YouTube {
    const val SCHEME = "youtube:"
    private const val TTL_MS = 3L * 60 * 60 * 1000
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"

    val genres = listOf(
        "Pop" to "pop hits", "Rock" to "rock clásico", "Reggaetón" to "reggaeton hits", "Salsa" to "salsa clásicos",
        "Electrónica" to "electronic music mix", "Hip hop" to "hip hop hits", "Baladas" to "baladas románticas",
        "Lo-fi" to "lofi chill beats", "Cumbia" to "cumbia peruana", "Jazz" to "jazz relax"
    )

    private class Resolved(val url: String, val at: Long)
    private val cache = ConcurrentHashMap<String, Resolved>()
    @Volatile private var ready = false

    fun isYouTube(key: String): Boolean = key.startsWith(SCHEME)
    fun idOf(key: String): String = key.removePrefix(SCHEME)
    fun thumb(key: String): String = "https://i.ytimg.com/vi/${idOf(key)}/mqdefault.jpg"

    fun track(id: String, title: String, artist: String, durationMs: Long): Track = Track(
        uri = Uri.parse(SCHEME + id),
        title = title.trim().ifBlank { "YouTube" },
        artist = artist.trim().ifBlank { "YouTube" },
        album = "YouTube",
        durationMs = durationMs,
        folder = "YouTube"
    )

    @Synchronized
    private fun init() {
        if (ready) return
        NewPipe.init(LoqyDownloader, Localization("es", "PE"), ContentCountry("PE"))
        ready = true
    }

    private val idRegex = Regex("(?:[?&]v=|youtu\\.be/|/shorts/)([A-Za-z0-9_-]{11})")

    private fun toTrack(item: StreamInfoItem): Track? {
        val id = idRegex.find(item.url)?.groupValues?.get(1) ?: return null
        if (item.duration !in 1L..72000L) return null
        return track(id, item.name, item.uploaderName.orEmpty().removeSuffix(" - Topic"), item.duration * 1000L)
    }

    /** Enlace de video o de playlist/álbum de YouTube. */
    private fun fromLink(link: String): OnlineResult = try {
        init()
        val url = if (link.startsWith("http", true)) link else "https://$link"
        val tracks = ArrayList<Track>()
        if (url.contains("list=")) {
            val info = PlaylistInfo.getInfo(ServiceList.YouTube, url)
            info.relatedItems.filterIsInstance<StreamInfoItem>().forEach { toTrack(it)?.let(tracks::add) }
            var page = info.nextPage
            var rounds = 0
            while (page != null && rounds < 4 && tracks.size < 200) {
                val more = PlaylistInfo.getMoreItems(ServiceList.YouTube, url, page)
                more.items.filterIsInstance<StreamInfoItem>().forEach { toTrack(it)?.let(tracks::add) }
                page = more.nextPage
                rounds++
            }
        } else {
            val info = StreamInfo.getInfo(ServiceList.YouTube, url)
            val id = idRegex.find(url)?.groupValues?.get(1) ?: info.id
            tracks.add(track(id, info.name, info.uploaderName.orEmpty().removeSuffix(" - Topic"), info.duration * 1000L))
        }
        if (tracks.isEmpty()) OnlineResult(emptyList(), "No encontré canciones en ese enlace")
        else OnlineResult(tracks.distinctBy { it.key })
    } catch (e: Exception) {
        OnlineResult(emptyList(), "No se pudo abrir el enlace (${e.message ?: "error"})")
    }

    fun search(query: String, limit: Int = 30): OnlineResult {
        val trimmed = query.trim()
        if (trimmed.contains("youtu.be/") || trimmed.contains("youtube.com/")) return fromLink(trimmed)
        return try {
            init()
            var items = fetchItems(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS))
            if (items.isEmpty()) items = fetchItems(query, emptyList())
            val tracks = items.mapNotNull { item ->
                val id = idRegex.find(item.url)?.groupValues?.get(1) ?: return@mapNotNull null
                if (item.duration in 1L..72000L) {
                    track(id, item.name, item.uploaderName.orEmpty().removeSuffix(" - Topic"), item.duration * 1000L)
                } else null
            }.distinctBy { it.key }.take(limit)
            if (tracks.isEmpty()) OnlineResult(emptyList(), "YouTube no devolvió resultados") else OnlineResult(tracks)
        } catch (e: Exception) {
            OnlineResult(emptyList(), "No se pudo buscar en YouTube (${e.message ?: "error"})")
        }
    }

    private fun fetchItems(query: String, filters: List<String>): List<StreamInfoItem> {
        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(query, filters, "")
        val extractor = service.getSearchExtractor(handler)
        extractor.fetchPage()
        return extractor.initialPage.items.filterIsInstance<StreamInfoItem>()
    }

    /** URL directa de audio. Se llama desde el hilo de carga de ExoPlayer, nunca desde la UI. */
    fun resolve(id: String): String? {
        val now = System.currentTimeMillis()
        cache[id]?.let { if (now - it.at < TTL_MS) return it.url }
        return try {
            init()
            val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$id")
            val usable = info.audioStreams.filter { it.isUrl }
            val progressive = usable.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            val best = (if (progressive.isNotEmpty()) progressive else usable)
                .sortedWith(compareBy({ if (it.format == MediaFormat.M4A) 1 else 0 }, { it.averageBitrate }))
                .lastOrNull()
            val url = best?.content
            if (url.isNullOrBlank()) null else {
                cache[id] = Resolved(url, now)
                url
            }
        } catch (_: Exception) {
            null
        }
    }

    fun invalidate(id: String) { cache.remove(id) }
}

/** Descargador HTTP mínimo que NewPipeExtractor necesita. */
object LoqyDownloader : Downloader() {
    override fun execute(request: Request): Response {
        val connection = URL(request.url()).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = request.httpMethod()
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0")
            for ((name, values) in request.headers()) {
                connection.setRequestProperty(name, values.joinToString(", "))
            }
            val body = request.dataToSend()
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            if (code == 429) throw ReCaptchaException("YouTube pide verificación", request.url())
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val headers = HashMap<String, List<String>>()
            for ((name, values) in connection.headerFields) {
                if (name != null && values != null) headers[name] = values
            }
            return Response(code, connection.responseMessage.orEmpty(), headers, text, connection.url.toString())
        } finally {
            connection.disconnect()
        }
    }
}
