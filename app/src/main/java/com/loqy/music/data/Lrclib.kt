package com.loqy.music.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Letras (sincronizadas si existen) desde lrclib.net, servicio gratuito y sin clave. Solo con Internet activado. */
object Lrclib {
    private val misses = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 8_000
            c.readTimeout = 10_000
            c.setRequestProperty("User-Agent", "LOQYMusic/1.0")
            if (c.responseCode in 200..299) c.inputStream.bufferedReader().use { it.readText() } else null
        } catch (_: Exception) {
            null
        } finally {
            c.disconnect()
        }
    }

    private fun pick(o: JSONObject): String? {
        val synced = o.optString("syncedLyrics")
        if (synced.isNotBlank() && synced != "null") return synced
        val plain = o.optString("plainLyrics")
        return if (plain.isNotBlank() && plain != "null") plain else null
    }

    fun get(artist: String, title: String, durationMs: Long): String? {
        val cleanArtist = artist.takeIf { it.isNotBlank() && !it.contains("unknown", true) && !it.contains("desconocido", true) }.orEmpty()
        val cleanTitle = title.substringBefore(" (").substringBefore(" [").trim()
        if (cleanTitle.isBlank()) return null
        val id = "$cleanArtist|$cleanTitle"
        if (id in misses) return null
        var found: String? = null
        if (cleanArtist.isNotEmpty()) {
            val dur = if (durationMs > 0) "&duration=${durationMs / 1000}" else ""
            get("https://lrclib.net/api/get?artist_name=${enc(cleanArtist)}&track_name=${enc(cleanTitle)}$dur")
                ?.let { found = try { pick(JSONObject(it)) } catch (_: Exception) { null } }
        }
        if (found == null) {
            val q = listOf(cleanArtist, cleanTitle).filter { it.isNotEmpty() }.joinToString(" ")
            get("https://lrclib.net/api/search?q=${enc(q)}")?.let { body ->
                try {
                    val arr = JSONArray(body)
                    var plain: String? = null
                    for (i in 0 until minOf(arr.length(), 8)) {
                        val o = arr.optJSONObject(i) ?: continue
                        val text = pick(o) ?: continue
                        if (o.optString("syncedLyrics").isNotBlank() && o.optString("syncedLyrics") != "null") { found = text; break }
                        if (plain == null) plain = text
                    }
                    if (found == null) found = plain
                } catch (_: Exception) { }
            }
        }
        if (found == null) misses.add(id)
        return found
    }
}
