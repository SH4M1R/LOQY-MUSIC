package com.loqy.music.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class Track(
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val addedMs: Long = 0L,
    val folder: String = ""
) {
    val key: String get() = uri.toString()
    fun asMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(key)
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .build()
        ).build()
}

data class MusicPlaylist(val id: String, val name: String, val uris: List<String>)

/** Ajustes de la app (todo se guarda en el teléfono). */
data class AppSettings(
    val textScale: Float = 1f,
    /** Audios más cortos que esto (en segundos) se separan de la música. 0 = no separar. */
    val minSeconds: Int = 60,
    val skipSilence: Boolean = false,
    /** 0 = oscuro, 1 = claro, 2 = según el sistema. */
    val themeMode: Int = 0,
    /** Índice del color de acento (ver ACCENTS en la interfaz). */
    val accent: Int = 0,
    /** Iguala el volumen entre canciones usando las etiquetas ReplayGain, si el archivo las trae. */
    val normalize: Boolean = false,
    /** Entrada y salida suaves de volumen al reanudar o pausar. */
    val fade: Boolean = false,
    /** 0 = clásico, 1 = fondo difuminado con la carátula. */
    val playerStyle: Int = 0,
    /** DJ LOQY habla entre canciones. */
    val djVoice: Boolean = true,
    /** Cuánto habla el DJ: 0 poco, 1 normal, 2 mucho. */
    val djTalk: Int = 1,
    /** Fundido entre canciones, en segundos (0 = apagado). */
    val crossfade: Int = 0,
    /** Muestra barras de espectro en el reproductor (usa el permiso de micrófono; no graba). */
    val visualizer: Boolean = false,
    /** Voz del DJ (nombre interno de la voz de Android; vacío = automática). */
    val djVoiceName: String = "",
    /** Velocidad de la voz del DJ en % (85 lenta, 100 normal, 120 rápida). */
    val djRate: Int = 100,
    /** Tono de la voz del DJ en %. */
    val djPitch: Int = 100,
    /** Música de Internet (Jamendo y radios). Apagado = la app no usa la red. */
    val onlineEnabled: Boolean = false,
    /** client_id gratuito de Jamendo (devportal.jamendo.com). */
    val jamendoClientId: String = "",
    /** Perfil: nombre y foto (ruta del archivo dentro de la app). */
    val profileName: String = "",
    val profileAvatar: String = ""
)

data class HistoryEntry(val key: String, val timeMs: Long)

class MusicRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("loqy_music_local", Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- Biblioteca

    fun loadTracks(readDevice: Boolean): List<Track> {
        val found = linkedMapOf<String, Track>()
        if (readDevice) {
            try {
                val folderColumn = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.RELATIVE_PATH
                else MediaStore.Audio.Media.DATA
                val cols = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.DATE_ADDED,
                    folderColumn
                )
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    cols,
                    null,
                    null,
                    "${MediaStore.Audio.Media.DATE_ADDED} DESC"
                )?.use { c ->
                    val idIx = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleIx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistIx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumIx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val durationIx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val addedIx = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                    val folderIx = c.getColumnIndex(folderColumn)
                    while (c.moveToNext()) {
                        val uri = ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            c.getLong(idIx)
                        )
                        val track = Track(
                            uri = uri,
                            title = c.getString(titleIx)?.takeUnless { it == "<unknown>" }.orEmpty()
                                .ifBlank { "Audio sin título" },
                            artist = c.getString(artistIx)?.takeUnless { it == "<unknown>" }
                                .orEmpty().ifBlank { "Artista desconocido" },
                            album = c.getString(albumIx)?.takeUnless { it == "<unknown>" }
                                .orEmpty().ifBlank { "Sin álbum" },
                            durationMs = c.getLong(durationIx).coerceAtLeast(0L),
                            addedMs = c.getLong(addedIx) * 1000L,
                            folder = folderOf(if (folderIx >= 0) c.getString(folderIx) else null)
                        )
                        found[track.key] = track
                    }
                }
            } catch (_: SecurityException) {
                // Users who decline the permission can still import with the system picker.
            } catch (_: Exception) {
                // Keep imported tracks usable even when the device media index is unavailable.
            }
        }
        for (uri in importedUris()) {
            val key = uri.toString()
            if (!found.containsKey(key)) {
                trackFromUri(uri)?.let { found[it.key] = it }
            }
        }
        val sorted = found.values.sortedWith(compareByDescending<Track> { it.addedMs }.thenBy { it.title })
        val hidden = hidden()
        val visible = if (hidden.isEmpty()) sorted else sorted.filterNot { it.key in hidden }
        return applyEdits(visible)
    }

    private fun folderOf(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return if (Build.VERSION.SDK_INT >= 29) raw.trim('/')
        else raw.substringBeforeLast('/', "").removePrefix("/storage/emulated/0/").trim('/')
    }

    fun addImported(uri: Uri) {
        val current = importedUris().map { it.toString() }.toMutableSet()
        current.add(uri.toString())
        prefs.edit().putString("imported", JSONArray(current.toList()).toString()).apply()
    }

    /** Quita de la biblioteca un audio importado a mano (no toca el archivo). */
    fun removeImported(uri: Uri) {
        val current = importedUris().map { it.toString() }.toMutableSet()
        if (current.remove(uri.toString())) {
            prefs.edit().putString("imported", JSONArray(current.toList()).toString()).apply()
        }
    }

    private fun importedUris(): List<Uri> = try {
        val raw = JSONArray(prefs.getString("imported", "[]"))
        (0 until raw.length()).map { Uri.parse(raw.getString(it)) }
    } catch (_: Exception) { emptyList() }

    private fun trackFromUri(uri: Uri): Track? {
        return try {
            var name = "Audio importado"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) name = c.getString(0) ?: name }
            var title = name.substringBeforeLast('.', name)
            var artist = "Artista desconocido"
            var album = "Importados"
            var duration = 0L
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }?.let { title = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { artist = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }?.let { album = it }
                duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            } catch (_: Exception) { /* Imported file might not have embedded metadata. */ }
            finally { retriever.release() }
            Track(uri, title, artist, album, duration, System.currentTimeMillis(), "Importados")
        } catch (_: Exception) { null }
    }

    // ---------------------------------------------------------------- Ediciones de información

    private fun readEdits(): JSONObject = try {
        JSONObject(prefs.getString("edits", "{}") ?: "{}")
    } catch (_: Exception) { JSONObject() }

    private fun applyEdits(list: List<Track>): List<Track> {
        val edits = readEdits()
        if (edits.length() == 0) return list
        return list.map { track ->
            val edit = edits.optJSONObject(track.key)
            if (edit == null) track else track.copy(
                title = edit.optString("title", track.title).ifBlank { track.title },
                artist = edit.optString("artist", track.artist).ifBlank { track.artist },
                album = edit.optString("album", track.album).ifBlank { track.album }
            )
        }
    }

    /** Cambia cómo se muestra una canción dentro de LOQY (no modifica el archivo de audio). */
    fun saveEdit(key: String, title: String, artist: String, album: String) {
        val edits = readEdits()
        edits.put(key, JSONObject().put("title", title.trim()).put("artist", artist.trim()).put("album", album.trim()))
        prefs.edit().putString("edits", edits.toString()).apply()
    }

    fun clearEdit(key: String) {
        val edits = readEdits()
        edits.remove(key)
        prefs.edit().putString("edits", edits.toString()).apply()
    }

    // ---------------------------------------------------------------- Favoritos, recientes, conteo

    fun favorites(): Set<String> = prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()

    fun toggleFavorite(uri: String): Set<String> {
        val set = favorites().toMutableSet()
        if (!set.add(uri)) set.remove(uri)
        prefs.edit().putStringSet("favorites", set).apply()
        return set
    }

    fun recent(): List<String> = try {
        val array = JSONArray(prefs.getString("recent", "[]"))
        (0 until array.length()).map { array.getString(it) }
    } catch (_: Exception) { emptyList() }

    fun recordPlay(uri: String): List<String> {
        val newer = (listOf(uri) + recent().filterNot { it == uri }).take(30)
        val now = System.currentTimeMillis()
        val last = lastPlayed().toMutableMap()
        last[uri] = now
        val lastJson = JSONObject()
        last.forEach { (key, value) -> lastJson.put(key, value) }
        prefs.edit()
            .putString("recent", JSONArray(newer).toString())
            .putString("last_played", lastJson.toString())
            .apply()
        appendHistory(uri, now)
        return newer
    }

    /** Última vez que se escuchó cada canción (ms desde 1970). */
    fun lastPlayed(): Map<String, Long> = try {
        val obj = JSONObject(prefs.getString("last_played", "{}") ?: "{}")
        val map = HashMap<String, Long>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            map[key] = obj.optLong(key, 0L)
        }
        map
    } catch (_: Exception) { emptyMap() }

    // ---------------------------------------------------------------- Historial (archivo local, una línea por reproducción)

    private fun historyFile(): File = File(context.filesDir, "history.txt")

    private fun appendHistory(key: String, timeMs: Long) {
        try {
            val file = historyFile()
            file.appendText("$timeMs|$key\n")
            // Si crece demasiado, se conservan solo las 2000 más recientes.
            if (file.length() > 600_000L) {
                val lines = file.readLines()
                file.writeText(lines.takeLast(2000).joinToString("\n", postfix = "\n"))
            }
        } catch (_: Exception) { /* Sin espacio: el historial es opcional. */ }
    }

    /** Más reciente primero. */
    fun history(): List<HistoryEntry> = try {
        val file = historyFile()
        if (!file.exists()) emptyList() else file.readLines().mapNotNull { line ->
            val cut = line.indexOf('|')
            if (cut <= 0) null else line.substring(0, cut).toLongOrNull()?.let { HistoryEntry(line.substring(cut + 1), it) }
        }.asReversed()
    } catch (_: Exception) { emptyList() }

    fun clearHistory() {
        try { historyFile().delete() } catch (_: Exception) { }
        prefs.edit().remove("last_played").apply()
    }

    // ---------------------------------------------------------------- Marcadores de posición (audios largos)

    private fun bookmarkJson(): JSONObject = try {
        JSONObject(prefs.getString("bookmarks", "{}") ?: "{}")
    } catch (_: Exception) { JSONObject() }

    fun bookmark(key: String): Long = bookmarkJson().optLong(key, 0L)

    fun saveBookmark(key: String, positionMs: Long) {
        val json = bookmarkJson()
        json.put(key, positionMs)
        prefs.edit().putString("bookmarks", json.toString()).apply()
    }

    fun clearBookmark(key: String) {
        val json = bookmarkJson()
        if (json.has(key)) {
            json.remove(key)
            prefs.edit().putString("bookmarks", json.toString()).apply()
        }
    }

    // ---------------------------------------------------------------- Canciones ocultas (duplicados)

    fun hidden(): Set<String> = prefs.getStringSet("hidden", emptySet())?.toSet() ?: emptySet()

    fun hide(keys: Collection<String>): Set<String> {
        val set = hidden().toMutableSet().apply { addAll(keys) }
        prefs.edit().putStringSet("hidden", set).apply()
        return set
    }

    fun unhideAll(): Set<String> {
        prefs.edit().remove("hidden").apply()
        return emptySet()
    }

    fun playCounts(): Map<String, Int> = try {
        val obj = JSONObject(prefs.getString("plays", "{}") ?: "{}")
        val map = HashMap<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            map[key] = obj.optInt(key, 0)
        }
        map
    } catch (_: Exception) { emptyMap() }

    fun countPlay(uri: String): Map<String, Int> {
        val counts = playCounts().toMutableMap()
        counts[uri] = (counts[uri] ?: 0) + 1
        val json = JSONObject()
        counts.forEach { (key, value) -> json.put(key, value) }
        prefs.edit().putString("plays", json.toString()).apply()
        return counts
    }

    // ---------------------------------------------------------------- Última sesión

    fun saveSession(keys: List<String>, index: Int, positionMs: Long) {
        prefs.edit()
            .putString("session_keys", JSONArray(keys).toString())
            .putInt("session_index", index)
            .putLong("session_pos", positionMs)
            .apply()
    }

    fun loadSession(): Triple<List<String>, Int, Long>? {
        val raw = prefs.getString("session_keys", null) ?: return null
        return try {
            val array = JSONArray(raw)
            val keys = (0 until array.length()).map { array.getString(it) }
            if (keys.isEmpty()) null
            else Triple(keys, prefs.getInt("session_index", 0), prefs.getLong("session_pos", 0L))
        } catch (_: Exception) { null }
    }

    // ---------------------------------------------------------------- Playlists

    fun playlists(): List<MusicPlaylist> = try {
        val raw = JSONArray(prefs.getString("playlists", "[]"))
        (0 until raw.length()).map { i ->
            val obj = raw.getJSONObject(i)
            val tracks = obj.getJSONArray("uris")
            MusicPlaylist(
                obj.getString("id"),
                obj.getString("name"),
                (0 until tracks.length()).map { tracks.getString(it) }
            )
        }
    } catch (_: Exception) { emptyList() }

    private fun savePlaylists(list: List<MusicPlaylist>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject()
                .put("id", item.id)
                .put("name", item.name)
                .put("uris", JSONArray(item.uris)))
        }
        prefs.edit().putString("playlists", arr.toString()).apply()
    }

    fun createPlaylist(name: String): List<MusicPlaylist> {
        val list = playlists() + MusicPlaylist(UUID.randomUUID().toString(), name.trim(), emptyList())
        savePlaylists(list)
        return list
    }

    fun createPlaylistWith(name: String, uris: List<String>): List<MusicPlaylist> {
        val list = playlists() + MusicPlaylist(UUID.randomUUID().toString(), name.trim(), uris.distinct())
        savePlaylists(list)
        return list
    }

    fun deletePlaylist(id: String): List<MusicPlaylist> {
        val list = playlists().filterNot { it.id == id }
        savePlaylists(list)
        return list
    }

    fun renamePlaylist(id: String, name: String): List<MusicPlaylist> {
        val clean = name.trim()
        val list = playlists().map { if (it.id == id && clean.isNotEmpty()) it.copy(name = clean) else it }
        savePlaylists(list)
        return list
    }

    fun addToPlaylist(id: String, uri: String): List<MusicPlaylist> {
        val list = playlists().map { playlist ->
            if (playlist.id == id && uri !in playlist.uris) playlist.copy(uris = playlist.uris + uri)
            else playlist
        }
        savePlaylists(list)
        return list
    }

    fun removeFromPlaylist(id: String, uri: String): List<MusicPlaylist> {
        val list = playlists().map { playlist ->
            if (playlist.id == id) playlist.copy(uris = playlist.uris.filterNot { it == uri })
            else playlist
        }
        savePlaylists(list)
        return list
    }

    /** Intercambia la posición de dos canciones dentro de una playlist. */
    fun swapInPlaylist(id: String, first: String, second: String): List<MusicPlaylist> {
        val list = playlists().map { playlist ->
            if (playlist.id != id) playlist else {
                val i = playlist.uris.indexOf(first)
                val j = playlist.uris.indexOf(second)
                if (i < 0 || j < 0) playlist else {
                    val moved = playlist.uris.toMutableList()
                    moved[i] = second
                    moved[j] = first
                    playlist.copy(uris = moved)
                }
            }
        }
        savePlaylists(list)
        return list
    }

    // ---------------------------------------------------------------- Ajustes

    fun settings(): AppSettings = AppSettings(
        textScale = prefs.getFloat("text_scale", 1f),
        minSeconds = prefs.getInt("min_seconds", 60),
        skipSilence = prefs.getBoolean("skip_silence", false),
        themeMode = prefs.getInt("theme_mode", 0),
        accent = prefs.getInt("accent", 0),
        normalize = prefs.getBoolean("normalize", false),
        fade = prefs.getBoolean("fade", false),
        playerStyle = prefs.getInt("player_style", 0),
        djVoice = prefs.getBoolean("dj_voice", true),
        djTalk = prefs.getInt("dj_talk", 1),
        crossfade = prefs.getInt("crossfade", 0),
        visualizer = prefs.getBoolean("visualizer", false),
        djVoiceName = prefs.getString("dj_voice_name", "").orEmpty(),
        djRate = prefs.getInt("dj_rate", 100),
        djPitch = prefs.getInt("dj_pitch", 100),
        onlineEnabled = prefs.getBoolean("online_enabled", true),
        jamendoClientId = prefs.getString("jamendo_client_id", "").orEmpty(),
        profileName = prefs.getString("profile_name", "").orEmpty(),
        profileAvatar = prefs.getString("profile_avatar", "").orEmpty()
    )

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putFloat("text_scale", settings.textScale)
            .putInt("min_seconds", settings.minSeconds)
            .putBoolean("skip_silence", settings.skipSilence)
            .putInt("theme_mode", settings.themeMode)
            .putInt("accent", settings.accent)
            .putBoolean("normalize", settings.normalize)
            .putBoolean("fade", settings.fade)
            .putInt("player_style", settings.playerStyle)
            .putBoolean("dj_voice", settings.djVoice)
            .putInt("dj_talk", settings.djTalk)
            .putInt("crossfade", settings.crossfade)
            .putBoolean("visualizer", settings.visualizer)
            .putString("dj_voice_name", settings.djVoiceName)
            .putInt("dj_rate", settings.djRate)
            .putInt("dj_pitch", settings.djPitch)
            .putBoolean("online_enabled", settings.onlineEnabled)
            .putString("jamendo_client_id", settings.jamendoClientId.trim())
            .putString("profile_name", settings.profileName.trim())
            .putString("profile_avatar", settings.profileAvatar)
            .apply()
    }

    // ---------------------------------------------------------------- Letras (archivos .lrc / .txt guardados en la app)

    private fun lyricsFile(key: String): File {
        val dir = File(context.filesDir, "lyrics")
        dir.mkdirs()
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.txt")
    }

    fun loadLyrics(key: String): String? = try {
        val file = lyricsFile(key)
        if (file.exists()) file.readText() else null
    } catch (_: Exception) { null }

    fun saveLyrics(key: String, text: String) {
        try { lyricsFile(key).writeText(text) } catch (_: Exception) { /* Sin espacio o sin permisos. */ }
    }

    fun deleteLyrics(key: String) {
        try { lyricsFile(key).delete() } catch (_: Exception) { }
    }

    // ---------------------------------------------------------------- Etiquetas, valoraciones y DJ

    private fun jsonObj(key: String): JSONObject = try {
        JSONObject(prefs.getString(key, "{}") ?: "{}")
    } catch (_: Exception) { JSONObject() }

    private val defaultTags = listOf("Gym", "Relax", "Fiesta", "Estudiar")

    fun tagNames(): List<String> = try {
        val raw = prefs.getString("tag_names", null)
        if (raw == null) defaultTags else strings(JSONArray(raw))
    } catch (_: Exception) { defaultTags }

    fun addTagName(name: String): List<String> {
        val clean = name.trim().take(24)
        val list = tagNames()
        if (clean.isBlank() || list.any { it.equals(clean, ignoreCase = true) }) return list
        val next = list + clean
        prefs.edit().putString("tag_names", JSONArray(next).toString()).apply()
        return next
    }

    fun trackTags(): Map<String, Set<String>> {
        val obj = jsonObj("track_tags")
        val map = HashMap<String, Set<String>>()
        for (key in obj.keys()) obj.optJSONArray(key)?.let { map[key] = strings(it).toSet() }
        return map
    }

    fun setTrackTags(key: String, tags: Set<String>) {
        val obj = jsonObj("track_tags")
        if (tags.isEmpty()) obj.remove(key) else obj.put(key, JSONArray(tags.toList()))
        prefs.edit().putString("track_tags", obj.toString()).apply()
    }

    fun ratings(): Map<String, Int> {
        val obj = jsonObj("ratings")
        val map = HashMap<String, Int>()
        for (key in obj.keys()) map[key] = obj.optInt(key, 0)
        return map
    }

    fun setRating(key: String, stars: Int) {
        val obj = jsonObj("ratings")
        if (stars <= 0) obj.remove(key) else obj.put(key, stars.coerceIn(1, 5))
        prefs.edit().putString("ratings", obj.toString()).apply()
    }

    fun djBans(): Set<String> = prefs.getStringSet("dj_bans", emptySet())?.toSet() ?: emptySet()

    fun toggleDjBan(key: String): Set<String> {
        val set = djBans().toMutableSet()
        if (!set.remove(key)) set.add(key)
        prefs.edit().putStringSet("dj_bans", set).apply()
        return set
    }

    fun meta(): LibraryMeta = LibraryMeta(trackTags(), tagNames(), ratings(), djBans())

    /** Aplica muchos cambios de información de una vez (limpieza de títulos). */
    fun saveEdits(list: List<TrackEdit>) {
        val edits = readEdits()
        for (e in list) {
            edits.put(e.key, JSONObject().put("title", e.title.trim()).put("artist", e.artist.trim()).put("album", e.album.trim()))
        }
        prefs.edit().putString("edits", edits.toString()).apply()
    }

    // ---------------------------------------------------------------- Radios favoritas

    fun radioFavs(): List<Track> = try {
        val array = JSONArray(prefs.getString("radio_favs", "[]") ?: "[]")
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optString("url")
            if (url.isBlank()) null
            else if (YouTube.isYouTube(url)) YouTube.track(YouTube.idOf(url), o.optString("name"), o.optString("artist"), o.optLong("dur"))
            else Online.radioTrack(
                url, o.optString("name"), o.optString("country"), o.optString("tags"), o.optString("icon")
            )
        }
    } catch (_: Exception) { emptyList() }

    fun toggleRadioFav(track: Track): List<Track> {
        val current = radioFavs().toMutableList()
        if (current.any { it.key == track.key }) current.removeAll { it.key == track.key } else current.add(track)
        val array = JSONArray()
        current.forEach {
            array.put(
                JSONObject().put("url", it.key).put("name", it.title)
                    .put("country", it.artist.removePrefix("Radio · ").takeIf { c -> c != "Radio en vivo" }.orEmpty())
                    .put("tags", it.album).put("icon", Online.artUrl(it.key).orEmpty())
                    .put("artist", it.artist).put("dur", it.durationMs)
            )
        }
        prefs.edit().putString("radio_favs", array.toString()).apply()
        return current
    }

    // ---------------------------------------------------------------- Canciones de YouTube recordadas
    // Guardan título/artista/duración para que playlists, historial y estadísticas las reconozcan.

    fun onlineSaved(): List<Track> = try {
        val array = JSONArray(prefs.getString("online_saved", "[]") ?: "[]")
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val key = o.optString("key")
            if (!YouTube.isYouTube(key)) null
            else YouTube.track(YouTube.idOf(key), o.optString("title"), o.optString("artist"), o.optLong("dur"))
        }
    } catch (_: Exception) { emptyList() }

    fun rememberOnlineAll(list: List<Track>): List<Track> {
        val fresh = list.filter { YouTube.isYouTube(it.key) }
        if (fresh.isEmpty()) return onlineSaved()
        val freshKeys = fresh.map { it.key }.toSet()
        val merged = (onlineSaved().filter { it.key !in freshKeys } + fresh).takeLast(3000)
        val array = JSONArray()
        merged.forEach {
            array.put(JSONObject().put("key", it.key).put("title", it.title).put("artist", it.artist).put("dur", it.durationMs))
        }
        prefs.edit().putString("online_saved", array.toString()).apply()
        return merged
    }

    // ---------------------------------------------------------------- Despertador

    fun alarm(): AlarmConfig = AlarmConfig(
        enabled = prefs.getBoolean("alarm_on", false),
        hour = prefs.getInt("alarm_hour", 7),
        minute = prefs.getInt("alarm_minute", 0),
        source = prefs.getString("alarm_source", "fav").orEmpty().ifBlank { "fav" },
        weekdaysOnly = prefs.getBoolean("alarm_weekdays", false)
    )

    fun saveAlarm(config: AlarmConfig) {
        prefs.edit()
            .putBoolean("alarm_on", config.enabled)
            .putInt("alarm_hour", config.hour)
            .putInt("alarm_minute", config.minute)
            .putString("alarm_source", config.source)
            .putBoolean("alarm_weekdays", config.weekdaysOnly)
            .apply()
    }

    // ---------------------------------------------------------------- Copia de seguridad

    fun exportBackup(): String {
        val playlistArray = JSONArray()
        playlists().forEach { item ->
            playlistArray.put(JSONObject().put("id", item.id).put("name", item.name).put("uris", JSONArray(item.uris)))
        }
        return JSONObject()
            .put("app", "LOQY Music")
            .put("version", 1)
            .put("favorites", JSONArray(favorites().toList()))
            .put("recent", JSONArray(recent()))
            .put("imported", JSONArray(importedUris().map { it.toString() }))
            .put("playlists", playlistArray)
            .put("plays", JSONObject(prefs.getString("plays", "{}") ?: "{}"))
            .put("edits", readEdits())
            .put("bookmarks", bookmarkJson())
            .put("hidden", JSONArray(hidden().toList()))
            .put("last_played", JSONObject(prefs.getString("last_played", "{}") ?: "{}"))
            .put("track_tags", jsonObj("track_tags"))
            .put("tag_names", JSONArray(tagNames()))
            .put("ratings", jsonObj("ratings"))
            .put("dj_bans", JSONArray(djBans().toList()))
            .put("history", JSONArray(try { if (historyFile().exists()) historyFile().readLines().takeLast(2000) else emptyList() } catch (_: Exception) { emptyList<String>() }))
            .toString(2)
    }

    /** Devuelve true si el archivo era una copia válida de LOQY Music. */
    fun importBackup(text: String): Boolean = try {
        val root = JSONObject(text)
        if (root.optString("app") != "LOQY Music") false else {
            val editor = prefs.edit()
            root.optJSONArray("favorites")?.let { editor.putStringSet("favorites", strings(it).toSet()) }
            root.optJSONArray("recent")?.let { editor.putString("recent", it.toString()) }
            root.optJSONArray("imported")?.let { editor.putString("imported", it.toString()) }
            root.optJSONArray("playlists")?.let { editor.putString("playlists", it.toString()) }
            root.optJSONObject("plays")?.let { editor.putString("plays", it.toString()) }
            root.optJSONObject("edits")?.let { editor.putString("edits", it.toString()) }
            root.optJSONObject("bookmarks")?.let { editor.putString("bookmarks", it.toString()) }
            root.optJSONArray("hidden")?.let { editor.putStringSet("hidden", strings(it).toSet()) }
            root.optJSONObject("last_played")?.let { editor.putString("last_played", it.toString()) }
            root.optJSONObject("track_tags")?.let { editor.putString("track_tags", it.toString()) }
            root.optJSONArray("tag_names")?.let { editor.putString("tag_names", it.toString()) }
            root.optJSONObject("ratings")?.let { editor.putString("ratings", it.toString()) }
            root.optJSONArray("dj_bans")?.let { editor.putStringSet("dj_bans", strings(it).toSet()) }
            root.optJSONArray("history")?.let { array ->
                try { historyFile().writeText(strings(array).joinToString("\n", postfix = "\n")) } catch (_: Exception) { }
            }
            editor.apply()
            true
        }
    } catch (_: Exception) { false }

    private fun strings(array: JSONArray): List<String> = (0 until array.length()).map { array.getString(it) }
}
