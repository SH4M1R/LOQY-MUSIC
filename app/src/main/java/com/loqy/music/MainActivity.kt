package com.loqy.music

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.loqy.music.data.AppSettings
import com.loqy.music.data.AlarmConfig
import com.loqy.music.data.HistoryEntry
import com.loqy.music.data.LibraryMeta
import com.loqy.music.data.TrackEdit
import com.loqy.music.data.M3u
import com.loqy.music.data.Online
import com.loqy.music.data.MusicPlaylist
import com.loqy.music.data.MusicRepository
import com.loqy.music.data.Track
import com.loqy.music.playback.AlarmScheduler
import com.loqy.music.playback.DjLoqy
import com.loqy.music.playback.Trimmer
import com.loqy.music.playback.DjMode
import com.loqy.music.playback.MusicService
import com.loqy.music.playback.PlayerHub
import com.loqy.music.playback.VolumeControl
import com.loqy.music.ui.Bg
import com.loqy.music.ui.LoqyTheme
import com.loqy.music.ui.MusicApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Orden que llega de otra app (LOQY Mobile, asistentes de voz): reproducir una búsqueda o arrancar el DJ. */
class ExternalCommand(val kind: String, val query: String, val background: Boolean)

/** Una entrada de la cola de reproducción. */
data class QueueEntry(val mediaId: String, val title: String, val artist: String)

class PlaybackSnapshot {
    var mediaId by mutableStateOf("")
        private set
    var title by mutableStateOf("")
        private set
    var artist by mutableStateOf("")
        private set
    var playing by mutableStateOf(false)
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var positionMs by mutableStateOf(0L)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        private set
    var speed by mutableStateOf(1f)
        private set
    var queue by mutableStateOf<List<QueueEntry>>(emptyList())
        private set
    var queueIndex by mutableIntStateOf(0)
        private set

    /** Sincroniza todo; la cola solo se reconstruye cuando cambió. */
    fun sync(controller: MediaController?, rebuildQueue: Boolean = true) {
        if (controller == null) return
        val item = controller.currentMediaItem
        mediaId = item?.mediaId.orEmpty()
        title = item?.mediaMetadata?.title?.toString().orEmpty()
        artist = item?.mediaMetadata?.artist?.toString().orEmpty()
        playing = controller.isPlaying
        durationMs = controller.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        positionMs = controller.currentPosition.coerceAtLeast(0L)
        shuffle = controller.shuffleModeEnabled
        repeat = controller.repeatMode
        speed = controller.playbackParameters.speed
        queueIndex = controller.currentMediaItemIndex.coerceAtLeast(0)
        if (rebuildQueue) {
            queue = (0 until controller.mediaItemCount).map { index ->
                val entry = controller.getMediaItemAt(index)
                QueueEntry(
                    entry.mediaId,
                    entry.mediaMetadata.title?.toString().orEmpty(),
                    entry.mediaMetadata.artist?.toString().orEmpty()
                )
            }
        }
    }

    /** Solo posición y estado de reproducción (barato; se usa en el sondeo mientras suena). */
    fun syncPosition(controller: MediaController?) {
        if (controller == null) return
        playing = controller.isPlaying
        durationMs = controller.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        positionMs = controller.currentPosition.coerceAtLeast(0L)
    }
}

private const val LONG_AUDIO_MS = 20 * 60_000L

class MainActivity : ComponentActivity() {
    private lateinit var repository: MusicRepository
    private var audioPermission by mutableStateOf(false)
    private var reloadVersion by mutableIntStateOf(0)

    // Si aparece o cambia un audio en el teléfono (p. ej. algo recién descargado con LOQY Descargador), la biblioteca se recarga sola.
    private val audioReload = Runnable { reloadVersion++ }
    private val audioHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val audioObserver = object : android.database.ContentObserver(audioHandler) {
        override fun onChange(selfChange: Boolean) {
            audioHandler.removeCallbacks(audioReload)
            audioHandler.postDelayed(audioReload, 1500)
        }
    }
    private var lyricsVersion by mutableIntStateOf(0)
    private var controller by mutableStateOf<MediaController?>(null)
    private var future: ListenableFuture<MediaController>? = null

    private var favoriteUris by mutableStateOf<Set<String>>(emptySet())
    private var recentlyPlayed by mutableStateOf<List<String>>(emptyList())
    private var playlists by mutableStateOf<List<MusicPlaylist>>(emptyList())
    private var playCounts by mutableStateOf<Map<String, Int>>(emptyMap())
    private var settings by mutableStateOf(AppSettings())
    private var historyList by mutableStateOf<List<HistoryEntry>>(emptyList())
    private var hiddenCount by mutableIntStateOf(0)
    private var knownTracks: List<Track> = emptyList()
    private var pendingM3u: String = ""
    private var pendingDeleteKeys: Set<String> = emptySet()
    private var libraryMeta by mutableStateOf(LibraryMeta())
    private var radioFavs by mutableStateOf<List<Track>>(emptyList())
    private var onlineSaved by mutableStateOf<List<Track>>(emptyList())
    private var externalCommand by mutableStateOf<ExternalCommand?>(null)

    private fun readExternal(i: android.content.Intent?) {
        val action = i?.action ?: return
        val q = i.getStringExtra("query").orEmpty().trim()
        val bg = i.getBooleanExtra("com.loqy.EXTRA_BACKGROUND", false)
        externalCommand = when (action) {
            "android.media.action.MEDIA_PLAY_FROM_SEARCH", "com.loqy.music.action.PLAY" -> ExternalCommand("play", q, bg)
            "com.loqy.music.action.DJ" -> ExternalCommand("dj", q, bg)
            else -> null
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExternal(intent)
    }

    private fun norm(s: String): String =
        java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    /** «Pon X»: busca en título, artista, álbum y playlists de tu biblioteca; si no hay y el modo Internet está activo, usa el DJ en línea. */
    private fun playQuery(query: String, tracks: List<Track>, c: MediaController) {
        val tokens = norm(query).split(Regex("[^a-z0-9]+")).filter { it.length > 1 }
        if (tokens.isEmpty()) { launchDj(DjLoqy.startSet(DjMode.MIX, null, 40), DjMode.MIX); return }
        val joined = tokens.joinToString(" ")
        var found = tracks.filter { t ->
            val hay = norm("${t.title} ${t.artist} ${t.album}")
            tokens.all { hay.contains(it) }
        }.sortedBy { if (norm(it.title).contains(joined)) 0 else 1 }
        if (found.isEmpty()) {
            val list = playlists.firstOrNull { norm(it.name).contains(joined) }
            if (list != null) {
                val byKey = tracks.associateBy { it.key }
                found = list.uris.mapNotNull { byKey[it] }
            }
        }
        if (found.isEmpty()) {
            if (settings.onlineEnabled) { startOnlineDj(DjMode.MIXWEB, query, query) }
            else toast("No encontré “$query” en tu teléfono")
            return
        }
        val queue = found.take(50)
        DjLoqy.stop()
        previewStop?.let(mainHandler::removeCallbacks)
        c.setMediaItems(queue.map { it.asMediaItem() }, 0, 0L)
        c.prepare()
        c.play()
        toast("Reproduciendo: ${queue.first().title}")
    }

    private val avatarPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) saveAvatar(uri)
    }

    private fun saveAvatar(uri: android.net.Uri) {
        Thread {
            try {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                val src = contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
                    ?: return@Thread
                val side = minOf(src.width, src.height)
                val square = android.graphics.Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
                val out = android.graphics.Bitmap.createScaledBitmap(square, 384, 384, true)
                val file = java.io.File(filesDir, "profile_${System.currentTimeMillis()}.jpg")
                file.outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
                runOnUiThread {
                    if (settings.profileAvatar.isNotBlank()) java.io.File(settings.profileAvatar).delete()
                    settings = settings.copy(profileAvatar = file.absolutePath)
                    repository.saveSettings(settings)
                }
            } catch (_: Exception) {
                runOnUiThread { toast("No se pudo usar esa imagen") }
            }
        }.start()
    }

    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data
            ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) djAsk(text)
    }

    private fun startVoiceForDj() {
        try {
            val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(
                    android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Dile a DJ Loki qué quieres escuchar")
            voiceLauncher.launch(intent)
        } catch (_: Exception) {
            toast("Tu teléfono no tiene reconocimiento de voz disponible")
        }
    }

    private fun djAsk(text: String) {
        val set = DjLoqy.startRequest(text, 40)
        if (set.isNotEmpty()) launchDj(set, DjMode.MIX)
        else if (settings.onlineEnabled) startOnlineDj(DjMode.JAMENDO, text)
        else launchDj(emptyList(), DjMode.MIX)
    }

    private fun djMood(mood: String) {
        val query = when (mood) {
            "Gimnasio" -> "workout gym motivation music"
            "Estudio" -> "lofi study focus music"
            "Fiesta" -> "party hits mix"
            "Relax" -> "relaxing chill music"
            else -> ""
        }
        val tag = when (mood) { "Gimnasio" -> "workout"; "Estudio" -> "study"; "Fiesta" -> "party"; else -> "relax" }
        if (mood == "Dormir") launchDj(DjLoqy.startSet(DjMode.SLEEP, null, 40), DjMode.SLEEP)
        else if (settings.onlineEnabled) startOnlineDj(DjMode.MIXWEB, query, mood.lowercase())
        else {
            val set = DjLoqy.startTagSet(tag, 40)
            launchDj(if (set.isEmpty()) DjLoqy.startSet(DjMode.MIX, null, 40) else set, DjMode.MIX)
        }
    }

    private fun songRadio(track: Track) {
        val artist = track.artist.takeIf { it.isNotBlank() && !it.contains("unknown", true) && !it.contains("desconocido", true) }
        if (settings.onlineEnabled) {
            startOnlineDj(DjMode.MIXWEB, listOf(artist.orEmpty(), track.title).filter { it.isNotBlank() }.joinToString(" "), "canciones como ${track.title}")
        } else {
            launchDj(DjLoqy.startSet(DjMode.ARTIST, track.key, 40), DjMode.ARTIST)
        }
    }

    /** Letra desde lrclib.net si no hay una guardada (solo con Internet activado). Se llama en un hilo de fondo. */
    private fun fetchLyrics(key: String): String? {
        if (!settings.onlineEnabled || Online.isRadio(key)) return null
        val t = (knownTracks + onlineSaved).firstOrNull { it.key == key } ?: return null
        val text = com.loqy.music.data.Lrclib.get(t.artist, t.title, t.durationMs) ?: return null
        repository.saveLyrics(key, text)
        return text
    }
    private var alarmConfig by mutableStateOf(AlarmConfig())
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var previewStop: Runnable? = null

    private var lyricsTarget: String? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        audioPermission = permissionGranted()
        reloadVersion++
    }

    private val audioFilePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) { /* Some providers do not persist permission. */ }
            repository.addImported(uri)
            reloadVersion++
        }
    }

    private val lyricsPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val key = lyricsTarget
        if (uri != null && key != null) {
            try {
                val text = contentResolver.openInputStream(uri)?.use { String(it.readBytes()) }
                if (!text.isNullOrBlank()) {
                    repository.saveLyrics(key, text)
                    lyricsVersion++
                } else toast("El archivo está vacío")
            } catch (_: Exception) {
                toast("No se pudo leer el archivo de letra")
            }
        }
    }

    private val backupExport = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(repository.exportBackup().toByteArray()) }
                toast("Copia guardada")
            } catch (_: Exception) {
                toast("No se pudo guardar la copia")
            }
        }
    }

    private val backupImport = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val ok = try {
                val text = contentResolver.openInputStream(uri)?.use { String(it.readBytes()) }
                text != null && repository.importBackup(text)
            } catch (_: Exception) { false }
            if (ok) {
                loadState()
                reloadVersion++
                toast("Copia restaurada")
            } else toast("Ese archivo no es una copia válida de LOQY Music")
        }
    }

    private val m3uImport = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = contentResolver.openInputStream(uri)?.use { String(it.readBytes()) }.orEmpty()
                val keys = M3u.match(M3u.parse(text), knownTracks)
                val name = (uri.lastPathSegment ?: "Lista importada").substringAfterLast('/')
                    .substringBeforeLast('.').ifBlank { "Lista importada" }
                if (keys.isEmpty()) toast("No se encontró ninguna canción de esa lista en tu teléfono")
                else {
                    playlists = repository.createPlaylistWith(name, keys)
                    toast("Playlist “$name” creada con ${keys.size} canciones")
                }
            } catch (_: Exception) {
                toast("No se pudo leer la lista")
            }
        }
    }

    private val m3uExport = registerForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(pendingM3u.toByteArray()) }
                toast("Lista exportada")
            } catch (_: Exception) {
                toast("No se pudo guardar la lista")
            }
        }
    }

    private val deleteLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) afterDelete(pendingDeleteKeys)
        else toast("No se eliminó nada")
        pendingDeleteKeys = emptySet()
    }

    private fun afterDelete(keys: Set<String>) {
        controller?.let { c ->
            for (i in c.mediaItemCount - 1 downTo 0) {
                if (c.getMediaItemAt(i).mediaId in keys) c.removeMediaItem(i)
            }
        }
        reloadVersion++
        toast(if (keys.size == 1) "Canción eliminada" else "${keys.size} canciones eliminadas")
    }

    /** Borra archivos de audio del teléfono; Android pide la confirmación al usuario. */
    private fun deleteTracks(list: List<Track>) {
        val media = list.filter { it.uri.authority == android.provider.MediaStore.AUTHORITY }
        // Audios importados a mano con el selector: solo se quitan de la biblioteca de LOQY.
        list.filter { it.uri.authority != android.provider.MediaStore.AUTHORITY }.forEach { repository.removeImported(it.uri) }
        if (media.isEmpty()) {
            afterDelete(list.map { it.key }.toSet())
            return
        }
        val keys = media.map { it.key }.toSet()
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                val request = android.provider.MediaStore.createDeleteRequest(contentResolver, media.map { it.uri })
                pendingDeleteKeys = keys
                deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            } else {
                val done = mutableSetOf<String>()
                for (track in media) {
                    try {
                        if (contentResolver.delete(track.uri, null, null) > 0) done.add(track.key)
                    } catch (e: SecurityException) {
                        if (Build.VERSION.SDK_INT >= 29 && e is android.app.RecoverableSecurityException) {
                            pendingDeleteKeys = setOf(track.key)
                            deleteLauncher.launch(
                                IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build()
                            )
                            break
                        }
                        toast("Android no permitió borrar este archivo")
                    }
                }
                if (done.isNotEmpty()) afterDelete(done)
            }
        } catch (_: Exception) {
            toast("No se pudo eliminar")
        }
    }

    private val recordPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            settings = settings.copy(visualizer = false)
            repository.saveSettings(settings)
            toast("Sin el permiso de micrófono no se puede mostrar el visualizador")
        }
    }

    private fun trimTrack(track: Track, startMs: Long, endMs: Long, name: String) {
        toast("Recortando…")
        Thread {
            val error = Trimmer.trim(applicationContext, track, startMs, endMs, name)
            runOnUiThread {
                if (error == null) {
                    toast("Recorte guardado en Música/LOQY")
                    reloadVersion++
                } else toast(error)
            }
        }.start()
    }

    private fun previewTrim(track: Track, startMs: Long, endMs: Long) {
        DjLoqy.stop()
        previewStop?.let(mainHandler::removeCallbacks)
        controller?.let { p ->
            p.setMediaItem(track.asMediaItem(), startMs)
            p.prepare()
            p.play()
            val stop = Runnable { controller?.pause() }
            previewStop = stop
            mainHandler.postDelayed(stop, (endMs - startMs).coerceAtLeast(500L))
        }
    }

    private fun interleave(a: List<Track>, b: List<Track>): List<Track> {
        val out = ArrayList<Track>()
        for (i in 0 until maxOf(a.size, b.size)) {
            if (i < a.size) out.add(a[i])
            if (i < b.size) out.add(b[i])
        }
        return out
    }

    /** Búsqueda de YouTube del DJ: lo que pidió el usuario o un género al azar. */
    private fun webQuery(): String {
        if (DjLoqy.onlineQuery.isNotBlank()) return DjLoqy.onlineQuery
        val artist = if (kotlin.random.Random.nextInt(10) < 7) DjLoqy.tasteArtist() else null
        return artist ?: com.loqy.music.data.YouTube.genres.random().second
    }

    private val usedWeb = HashSet<String>()
    private var lastWebQuery = ""

    /** N canciones nuevas de YouTube; cada llamada usa otra búsqueda para que los bloques varíen de género. */
    private fun webTracks(count: Int): List<Track> {
        var best: List<Track> = emptyList()
        for (attempt in 0 until 3) {
            val q = webQuery()
            if (q == lastWebQuery && DjLoqy.onlineQuery.isBlank() && attempt < 2) continue
            lastWebQuery = q
            val found = com.loqy.music.data.YouTube.search(q, 40).tracks
                .filter { it.key !in usedWeb && !DjLoqy.alreadyHave(it.title) }
                .take(15).shuffled()
            val distinct = found.distinctBy { it.artist }
            val picked = if (distinct.size >= count) distinct.take(count) else found.take(count)
            usedWeb.addAll(picked.map { it.key })
            if (picked.size >= count) return picked
            if (picked.size > best.size) best = picked
        }
        return best
    }

    /** Descubrimientos de YouTube según tus gustos, sin lo que ya tienes en el teléfono. */
    private fun discover(limit: Int): List<Track> {
        val found = com.loqy.music.data.YouTube.search(webQuery(), 40).tracks
        val fresh = found.filter { !DjLoqy.alreadyHave(it.title) }
        return (if (fresh.size >= 4) fresh else found).take(limit)
    }

    /** Sets del DJ con Internet: YouTube, tu música + YouTube, o radios. */
    private fun startOnlineDj(chosen: DjMode, query: String = "", label: String = "") {
        val cfg = settings
        if (!cfg.onlineEnabled) {
            toast("Activa la música de Internet en Ajustes")
            return
        }
        toast("DJ Loki está buscando…")
        usedWeb.clear()
        lastWebQuery = ""
        DjLoqy.prepare(chosen, if (query.isBlank()) null else "lo que me pediste: ${label.ifBlank { query }.take(60)}", query)
        Thread {
            val tracks: List<Track> = when (chosen) {
                DjMode.RADIO -> {
                    val favs = repository.radioFavs().shuffled()
                    val extra = if (favs.size >= 6) emptyList()
                    else Online.radio("", "", true, 40).tracks.shuffled().take(8 - favs.size)
                    (favs + extra).distinctBy { it.key }
                }
                DjMode.MIXWEB -> {
                    // Dos bloques de 5 (3 tuyas + 2 nuevas), cada uno con otra búsqueda.
                    val locals = DjLoqy.plan(DjMode.MIX, null, 10, emptySet())
                    val first = webTracks(2)
                    val second = webTracks(2)
                    DjLoqy.buildBlock(locals, first) + DjLoqy.buildBlock(locals.drop(5 - first.size), second)
                }
                else -> discover(40).shuffled()
            }
            runOnUiThread {
                if (tracks.isEmpty()) toast("No encontré música en Internet para ese set. Revisa tu conexión.")
                launchDj(tracks, chosen)
            }
        }.start()
    }

    private fun launchDj(set: List<Track>, chosen: DjMode) {
        val p = controller ?: return
        if (set.isEmpty()) {
            toast("No encontré canciones para ese set")
            DjLoqy.stop()
            return
        }
        previewStop?.let(mainHandler::removeCallbacks)
        onlineSaved = repository.rememberOnlineAll(set)
        p.setMediaItems(set.map { it.asMediaItem() }, 0, 0L)
        p.prepare()
        p.play()
        DjLoqy.begin(chosen, set.first())
    }

    private fun shareTrack(track: Track) {
        if (com.loqy.music.data.YouTube.isYouTube(track.key)) {
            val link = "https://youtu.be/" + com.loqy.music.data.YouTube.idOf(track.key)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_TEXT, "${track.title} — ${track.artist}\n$link")
            }
            startActivity(android.content.Intent.createChooser(send, "Compartir canción"))
            return
        }
        try {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(android.content.Intent.EXTRA_STREAM, track.uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(android.content.Intent.createChooser(send, "Compartir canción"))
        } catch (_: Exception) {
            toast("No se pudo compartir")
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun loadState() {
        favoriteUris = repository.favorites()
        recentlyPlayed = repository.recent()
        playlists = repository.playlists()
        playCounts = repository.playCounts()
        settings = repository.settings()
        historyList = repository.history()
        hiddenCount = repository.hidden().size
        libraryMeta = repository.meta()
        alarmConfig = repository.alarm()
        radioFavs = repository.radioFavs()
        onlineSaved = repository.onlineSaved()
    }

    private fun permissionName(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun permissionGranted(): Boolean =
        ContextCompat.checkSelfPermission(this, permissionName()) == PackageManager.PERMISSION_GRANTED

    /** Guarda la cola y la posición para retomarlas al abrir la app. */
    private fun saveSession(c: MediaController) {
        val count = c.mediaItemCount
        if (count == 0) return
        val index = c.currentMediaItemIndex.coerceIn(0, count - 1)
        val start = if (count > 500) index else 0
        val end = minOf(count, start + 500)
        val keys = (start until end).map { c.getMediaItemAt(it).mediaId }
        repository.saveSession(keys, index - start, c.currentPosition.coerceAtLeast(0L))
        // Audios largos (podcasts, audiolibros): recuerda dónde te quedaste.
        val duration = c.duration
        val currentKey = c.currentMediaItem?.mediaId
        if (currentKey != null && duration != C.TIME_UNSET && duration > LONG_AUDIO_MS) {
            val position = c.currentPosition
            if (position > 15_000L && position < duration - 15_000L) repository.saveBookmark(currentKey, position)
            else repository.clearBookmark(currentKey)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Bg.toArgb())
        )
        repository = MusicRepository(applicationContext)
        runCatching { contentResolver.registerContentObserver(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, audioObserver) }
        if (savedInstanceState == null) readExternal(intent)
        audioPermission = permissionGranted()
        loadState()
        AlarmScheduler.schedule(applicationContext, alarmConfig)
        DjLoqy.blockProvider = { n -> webTracks(n) }
        DjLoqy.onlineProvider = { chosen ->
            val cfg = settings
            when (chosen) {
                DjMode.JAMENDO, DjMode.MIXWEB -> {
                    discover(20).shuffled()
                }
                else -> emptyList()
            }
        }

        val token = SessionToken(this, ComponentName(this, MusicService::class.java))
        val pending = MediaController.Builder(this, token).buildAsync()
        future = pending
        pending.addListener({
            try { controller = pending.get() }
            catch (_: Exception) { controller = null }
        }, ContextCompat.getMainExecutor(this))

        setContent {
            val dark = when (settings.themeMode) {
                1 -> false
                2 -> isSystemInDarkTheme()
                else -> true
            }
            LoqyTheme(textScale = settings.textScale, dark = dark, accent = settings.accent) {
                androidx.compose.runtime.SideEffect {
                    val transparent = android.graphics.Color.TRANSPARENT
                    enableEdgeToEdge(
                        statusBarStyle = if (dark) SystemBarStyle.dark(transparent)
                        else SystemBarStyle.light(transparent, transparent),
                        navigationBarStyle = if (dark) SystemBarStyle.dark(Bg.toArgb())
                        else SystemBarStyle.light(Bg.toArgb(), Bg.toArgb())
                    )
                }
                var tracks by remember { mutableStateOf(emptyList<Track>()) }
                var restored by remember { mutableStateOf(false) }
                var lastCounted by remember { mutableStateOf("") }
                val snapshot = remember { PlaybackSnapshot() }
                val currentController = controller

                LaunchedEffect(audioPermission, reloadVersion) {
                    tracks = withContext(Dispatchers.IO) {
                        repository.loadTracks(audioPermission)
                    }
                    knownTracks = tracks
                    hiddenCount = repository.hidden().size
                }
                DisposableEffect(currentController) {
                    val listener = object : Player.Listener {
                        override fun onEvents(player: Player, events: Player.Events) {
                            snapshot.sync(
                                currentController,
                                events.containsAny(
                                    Player.EVENT_TIMELINE_CHANGED,
                                    Player.EVENT_MEDIA_ITEM_TRANSITION
                                )
                            )
                        }
                    }
                    currentController?.addListener(listener)
                    snapshot.sync(currentController)
                    onDispose { currentController?.removeListener(listener) }
                }
                // Solo se consulta la posición mientras suena algo; en pausa no se gasta batería.
                LaunchedEffect(currentController, snapshot.playing) {
                    while (isActive && snapshot.playing) {
                        snapshot.syncPosition(currentController)
                        delay(500)
                    }
                }
                // Cuenta una reproducción real (sonando) por canción, no cada vez que se restaura la sesión.
                LaunchedEffect(snapshot.mediaId, snapshot.playing) {
                    val key = snapshot.mediaId
                    val isYt = com.loqy.music.data.YouTube.isYouTube(key)
                    if (key.isNotBlank() && snapshot.playing && key != lastCounted && (!Online.isOnline(key) || isYt)) {
                        lastCounted = key
                        if (isYt && onlineSaved.none { it.key == key }) {
                            onlineSaved = repository.rememberOnlineAll(
                                listOf(
                                    com.loqy.music.data.YouTube.track(
                                        com.loqy.music.data.YouTube.idOf(key), snapshot.title, snapshot.artist,
                                        snapshot.durationMs.coerceAtLeast(0L)
                                    )
                                )
                            )
                        }
                        recentlyPlayed = repository.recordPlay(key)
                        playCounts = repository.countPlay(key)
                        historyList = repository.history()
                    }
                }
                // Retoma la última cola y posición, en pausa, al abrir la app.
                LaunchedEffect(currentController, tracks) {
                    val c = currentController
                    if (c != null && !restored && tracks.isNotEmpty()) {
                        restored = true
                        if (c.mediaItemCount == 0) {
                            val session = repository.loadSession()
                            if (session != null) {
                                val byKey = tracks.associateBy { it.key }
                                val keys = session.first
                                val items = keys.mapNotNull { byKey[it] }
                                if (items.isNotEmpty()) {
                                    val wanted = keys.getOrNull(session.second)
                                    val index = items.indexOfFirst { it.key == wanted }.coerceAtLeast(0)
                                    c.setMediaItems(items.map { it.asMediaItem() }, index, session.third)
                                    c.prepare()
                                }
                            }
                        }
                    }
                }
                // Órdenes de otras apps (LOQY Mobile): se atienden cuando ya hay reproductor y biblioteca cargada.
                LaunchedEffect(currentController, tracks, externalCommand) {
                    val cmd = externalCommand ?: return@LaunchedEffect
                    val c = currentController ?: return@LaunchedEffect
                    if (cmd.kind == "play" && tracks.isEmpty()) {
                        if (!audioPermission) { toast("Dale permiso de audio a LOQY Music para reproducir"); externalCommand = null }
                        return@LaunchedEffect
                    }
                    externalCommand = null
                    if (cmd.kind == "dj") {
                        val set = if (cmd.query.isBlank()) DjLoqy.startSet(DjMode.MIX, null, 40) else DjLoqy.startRequest(cmd.query, 40)
                        launchDj(set, DjMode.MIX)
                    } else playQuery(cmd.query, tracks, c)
                    if (cmd.background) moveTaskToBack(true)
                }
                LaunchedEffect(snapshot.mediaId, snapshot.playing, snapshot.queue) {
                    currentController?.let { saveSession(it) }
                }
                LaunchedEffect(settings.skipSilence, currentController) {
                    PlayerHub.player?.setSkipSilenceEnabled(settings.skipSilence)
                }
                LaunchedEffect(tracks, playCounts, favoriteUris, historyList, settings.minSeconds) {
                    DjLoqy.updateData(tracks, playCounts, favoriteUris, historyList, settings.minSeconds * 1000L)
                }
                LaunchedEffect(libraryMeta) {
                    DjLoqy.updateMeta(libraryMeta.tags, libraryMeta.tagNames, libraryMeta.ratings, libraryMeta.djBans)
                }
                LaunchedEffect(settings.crossfade) { VolumeControl.setCrossfade(settings.crossfade) }
                LaunchedEffect(settings.djVoiceName, settings.djRate, settings.djPitch) {
                    DjLoqy.configureVoice(settings.djVoiceName, settings.djRate, settings.djPitch)
                }
                LaunchedEffect(settings.profileName) { DjLoqy.userName = settings.profileName.trim() }
                LaunchedEffect(settings.djVoice, settings.djTalk) {
                    DjLoqy.voiceOn = settings.djVoice
                    DjLoqy.talkLevel = settings.djTalk
                }
                LaunchedEffect(settings.normalize, settings.fade, currentController) {
                    VolumeControl.setNormalize(settings.normalize)
                    VolumeControl.fadeEnabled = settings.fade
                }

                MusicApp(
                    tracks = tracks,
                    favorites = favoriteUris,
                    recentUris = recentlyPlayed,
                    playCounts = playCounts,
                    history = historyList,
                    hiddenCount = hiddenCount,
                    playlists = playlists,
                    settings = settings,
                    audioPermission = audioPermission,
                    snapshot = snapshot,
                    hasController = currentController != null,
                    lyricsVersion = lyricsVersion,
                    loadLyrics = { key -> repository.loadLyrics(key) ?: fetchLyrics(key) },
                    onPickLyrics = { key ->
                        lyricsTarget = key
                        lyricsPicker.launch(arrayOf("*/*"))
                    },
                    onRemoveLyrics = { key ->
                        repository.deleteLyrics(key)
                        lyricsVersion++
                    },
                    onRequestPermission = { permissionLauncher.launch(permissionName()) },
                    onImportFile = { audioFilePicker.launch(arrayOf("audio/*")) },
                    onRefresh = { reloadVersion++ },
                    onSettings = { updated ->
                        if (updated.visualizer && !settings.visualizer &&
                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) !=
                            PackageManager.PERMISSION_GRANTED
                        ) recordPermission.launch(Manifest.permission.RECORD_AUDIO)
                        settings = updated
                        repository.saveSettings(updated)
                    },
                    onExportBackup = { backupExport.launch("loqy_music_copia.json") },
                    onImportBackup = {
                        backupImport.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
                    },
                    onPlay = { track, queue ->
                        DjLoqy.stop()
                        onlineSaved = repository.rememberOnlineAll(queue.ifEmpty { listOf(track) })
                        currentController?.let { p ->
                            val safeQueue = queue.ifEmpty { listOf(track) }
                            val index = safeQueue.indexOfFirst { it.key == track.key }.coerceAtLeast(0)
                            val resumeAt = if (track.durationMs > LONG_AUDIO_MS) repository.bookmark(track.key) else 0L
                            p.setMediaItems(safeQueue.map { it.asMediaItem() }, index, resumeAt)
                            p.prepare()
                            p.play()
                        }
                    },
                    onPlayNext = { track ->
                        currentController?.let { p ->
                            if (p.mediaItemCount == 0) {
                                p.setMediaItem(track.asMediaItem())
                                p.prepare()
                                p.play()
                            } else {
                                p.addMediaItem(p.currentMediaItemIndex + 1, track.asMediaItem())
                                toast("Sonará a continuación")
                            }
                        }
                    },
                    onEnqueue = { track ->
                        currentController?.let { p ->
                            if (p.mediaItemCount == 0) {
                                p.setMediaItem(track.asMediaItem())
                                p.prepare()
                                p.play()
                            } else {
                                p.addMediaItem(track.asMediaItem())
                                toast("Añadida a la cola")
                            }
                        }
                    },
                    onQueueJump = { index ->
                        currentController?.let {
                            it.seekTo(index, 0L)
                            it.play()
                        }
                    },
                    onQueueRemove = { index -> currentController?.removeMediaItem(index) },
                    onQueueMove = { from, to -> currentController?.moveMediaItem(from, to) },
                    onTogglePlay = {
                        val exo = PlayerHub.player
                        if (exo != null) {
                            if (exo.isPlaying) VolumeControl.pauseWithFade() else VolumeControl.playWithFade()
                        } else currentController?.let { if (it.isPlaying) it.pause() else it.play() }
                    },
                    onSeekTo = { ms -> currentController?.seekTo(ms) },
                    onNext = { currentController?.seekToNextMediaItem() },
                    onPrevious = { currentController?.seekToPreviousMediaItem() },
                    onShuffle = {
                        currentController?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
                    },
                    onRepeat = {
                        currentController?.let {
                            it.repeatMode = when (it.repeatMode) {
                                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                else -> Player.REPEAT_MODE_OFF
                            }
                        }
                    },
                    onSpeed = { speed -> currentController?.setPlaybackSpeed(speed) },
                    onToggleFavorite = { uri -> favoriteUris = repository.toggleFavorite(uri) },
                    onEditTrack = { key, title, artist, album ->
                        repository.saveEdit(key, title, artist, album)
                        reloadVersion++
                    },
                    onResetTrack = { key ->
                        repository.clearEdit(key)
                        reloadVersion++
                    },
                    onCreatePlaylist = { name -> playlists = repository.createPlaylist(name) },
                    onDeletePlaylist = { id -> playlists = repository.deletePlaylist(id) },
                    onRenamePlaylist = { id, name -> playlists = repository.renamePlaylist(id, name) },
                    onAddToPlaylist = { id, uri -> playlists = repository.addToPlaylist(id, uri) },
                    onRemoveFromPlaylist = { id, uri ->
                        playlists = repository.removeFromPlaylist(id, uri)
                    },
                    onSwapInPlaylist = { id, first, second ->
                        playlists = repository.swapInPlaylist(id, first, second)
                    },
                    onClearHistory = {
                        repository.clearHistory()
                        historyList = emptyList()
                    },
                    onHide = { keys ->
                        repository.hide(keys)
                        reloadVersion++
                        toast("Canciones ocultas; tus archivos siguen intactos")
                    },
                    onUnhideAll = {
                        repository.unhideAll()
                        hiddenCount = 0
                        reloadVersion++
                    },
                    onImportM3u = { m3uImport.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/x-mpegurl", "text/*", "application/octet-stream")) },
                    onExportM3u = { name, list ->
                        pendingM3u = M3u.export(list)
                        m3uExport.launch(name.ifBlank { "playlist" } + ".m3u8")
                    },
                    onShare = { track -> shareTrack(track) },
                    onEnqueueMany = { list ->
                        currentController?.let { p ->
                            val wasEmpty = p.mediaItemCount == 0
                            p.addMediaItems(list.map { it.asMediaItem() })
                            if (wasEmpty) { p.prepare(); p.play() } else toast("Añadidas a la cola")
                        }
                    },
                    onFavoriteMany = { keys ->
                        keys.filter { it !in favoriteUris }.forEach { favoriteUris = repository.toggleFavorite(it) }
                    },
                    onStartDj = { chosen: DjMode ->
                        if (chosen.online) startOnlineDj(chosen)
                        else launchDj(DjLoqy.startSet(chosen, snapshot.mediaId.ifBlank { null }, 40), chosen)
                    },
                    onStartDjTag = { tag -> launchDj(DjLoqy.startTagSet(tag, 40), DjMode.MIX) },
                    onStartDjAsk = { text -> djAsk(text) },
                    onFetchOnline = { kind, query, tag, done ->
                        val cfg = settings
                        Thread {
                            val result = when (kind) {
                                "youtube" -> com.loqy.music.data.YouTube.search(
                                    query.ifBlank { tag.ifBlank { "música más escuchada" } }, 40
                                )
                                else -> Online.radio(query, tag, query.isBlank() && tag.isBlank(), 60)
                            }
                            runOnUiThread { done(result.tracks, result.error) }
                        }.start()
                    },
                    radioFavs = radioFavs,
                    onToggleRadioFav = { track -> radioFavs = repository.toggleRadioFav(track) },
                    onlineSaved = onlineSaved,
                    onPickAvatar = { avatarPicker.launch("image/*") },
                    onSongRadio = { track -> songRadio(track) },
                    onDjVoice = { startVoiceForDj() },
                    onDjMood = { mood -> djMood(mood) },
                    onSaveOnlinePlaylist = { name, list ->
                        onlineSaved = repository.rememberOnlineAll(list)
                        playlists = repository.createPlaylistWith(name.ifBlank { "YouTube" }, list.map { it.key })
                        toast("Playlist «$name» guardada en tu biblioteca")
                    },
                    meta = libraryMeta,
                    alarm = alarmConfig,
                    onSetTags = { key, tags ->
                        repository.setTrackTags(key, tags)
                        libraryMeta = repository.meta()
                    },
                    onAddTagName = { name ->
                        repository.addTagName(name)
                        libraryMeta = repository.meta()
                    },
                    onSetRating = { key, stars ->
                        repository.setRating(key, stars)
                        libraryMeta = repository.meta()
                    },
                    onToggleDjBan = { key ->
                        repository.toggleDjBan(key)
                        libraryMeta = repository.meta()
                    },
                    onApplyEdits = { list: List<TrackEdit> ->
                        repository.saveEdits(list)
                        reloadVersion++
                        toast("Títulos limpiados en ${list.size} canciones")
                    },
                    onSaveAlarm = { config: AlarmConfig ->
                        alarmConfig = config
                        repository.saveAlarm(config)
                        if (!AlarmScheduler.schedule(applicationContext, config)) {
                            toast("Android no permitió programar la alarma")
                        }
                    },
                    onTrim = { track, s, e, name -> trimTrack(track, s, e, name) },
                    onPreviewTrim = { track, s, e -> previewTrim(track, s, e) },
                    onStopDj = { DjLoqy.stop() },
                    onDeleteTracks = { list -> deleteTracks(list) },
                    onAddManyToPlaylist = { id, keys ->
                        keys.forEach { playlists = repository.addToPlaylist(id, it) }
                        toast("Añadidas a la playlist")
                    }
                )
            }
        }
    }

    override fun onStop() {
        controller?.let { saveSession(it) }
        super.onStop()
    }

    override fun onDestroy() {
        runCatching { contentResolver.unregisterContentObserver(audioObserver) }
        future?.let(MediaController::releaseFuture)
        future = null
        controller = null
        super.onDestroy()
    }
}
