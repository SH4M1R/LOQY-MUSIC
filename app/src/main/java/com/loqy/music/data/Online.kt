package com.loqy.music.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class OnlineResult(val tracks: List<Track>, val error: String? = null)

/**
 * Música de Internet, solo cuando el usuario la activa en Ajustes:
 *  - YouTube (ver YouTube.kt).
 *  - Radios por Internet: directorio comunitario radio-browser.info.
 * No se envía ningún dato tuyo: solo la búsqueda que escribes.
 */
object Online {
    private val artUrls = java.util.Collections.synchronizedMap(HashMap<String, String>())
    private val radioKeys = java.util.Collections.synchronizedSet(HashSet<String>())

    val radioTags = listOf(
        "Pop" to "pop", "Rock" to "rock", "Electrónica" to "electronic", "Jazz" to "jazz",
        "Clásica" to "classical", "Noticias" to "news", "Latina" to "latin", "Chill" to "chillout"
    )

    fun isRadio(key: String): Boolean = key in radioKeys
    fun isOnline(key: String): Boolean = key.startsWith("http://") || key.startsWith("https://") || YouTube.isYouTube(key)
    fun markRadio(key: String) { radioKeys.add(key) }
    fun artUrl(key: String): String? = if (YouTube.isYouTube(key)) YouTube.thumb(key) else artUrls[key]

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 12_000
            connection.setRequestProperty("User-Agent", "LOQYMusic/1.0")
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    // ------------------------------------------------------------------ Radios

    private val radioServers = listOf(
        "https://de1.api.radio-browser.info",
        "https://de2.api.radio-browser.info",
        "https://fi1.api.radio-browser.info",
        "https://all.api.radio-browser.info"
    )

    fun radio(query: String, tag: String, spanishOnly: Boolean, limit: Int): OnlineResult {
        val path = StringBuilder("/json/stations/search?hidebroken=true&hls=0&order=clickcount&reverse=true")
            .append("&limit=").append(limit.coerceIn(1, 100))
        if (query.isNotBlank()) path.append("&name=").append(enc(query.trim()))
        if (tag.isNotBlank()) path.append("&tag=").append(enc(tag.trim()))
        if (spanishOnly) path.append("&language=spanish")
        var lastError = "sin conexión"
        for (server in radioServers) {
            try {
                val array = JSONArray(get(server + path))
                val tracks = ArrayList<Track>()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val stream = item.optString("url_resolved").ifBlank { item.optString("url") }
                    if (stream.isBlank() || !(stream.startsWith("http://") || stream.startsWith("https://"))) continue
                    val lower = stream.substringBefore('?').lowercase()
                    // ExoPlayer (sin módulo HLS) no reproduce listas .m3u8/.pls/.m3u
                    if (lower.endsWith(".m3u8") || lower.endsWith(".pls") || lower.endsWith(".m3u")) continue
                    if (item.optInt("lastcheckok", 1) == 0) continue
                    tracks.add(radioTrack(
                        stream, item.optString("name"), item.optString("country"),
                        item.optString("tags"), item.optString("favicon")
                    ))
                }
                return OnlineResult(tracks.distinctBy { it.key })
            } catch (e: Exception) {
                lastError = e.message ?: "error"
            }
        }
        return OnlineResult(emptyList(), "No se pudo cargar el directorio de radios ($lastError)")
    }

    fun radioTrack(stream: String, name: String, country: String, tags: String, favicon: String): Track {
        markRadio(stream)
        if (favicon.isNotBlank()) artUrls[stream] = favicon
        return Track(
            uri = Uri.parse(stream),
            title = name.trim().ifBlank { "Radio" },
            artist = if (country.isBlank()) "Radio en vivo" else "Radio · $country",
            album = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(3).joinToString(", "),
            durationMs = 0L,
            folder = "Radio"
        )
    }

    // ------------------------------------------------------------------ Carátulas

    fun fetchBitmap(url: String): Bitmap? = try {
        val connection = URL(url.replace("http://", "https://")).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("User-Agent", "LOQYMusic/1.0")
            if (connection.responseCode in 200..299) BitmapFactory.decodeStream(connection.inputStream) else null
        } finally {
            connection.disconnect()
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }
}
