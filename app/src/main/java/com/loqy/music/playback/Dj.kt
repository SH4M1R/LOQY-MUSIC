package com.loqy.music.playback

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.loqy.music.data.HistoryEntry
import com.loqy.music.data.Track
import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

/** Estilos de set que puede armar DJ LOQY. */
enum class DjMode(val label: String, val desc: String, val spoken: String, val online: Boolean = false) {
    MIX("Mezcla de todo", "Tu música, con más peso para lo que más escuchas", "una mezcla de todo lo que te gusta"),
    CLASSICS("Tus clásicos", "Tus favoritas y las que más has reproducido", "tus clásicos de siempre"),
    DISCOVER("Redescubre", "Lo que no has escuchado o dejaste de escuchar", "canciones que hace tiempo no escuchas"),
    ARTIST("Más de este artista", "Parte del artista que suena y lo mezcla con otros", "un set alrededor de este artista"),
    SLEEP("Para dormir", "Música suave (etiqueta Relax) y se apaga sola en 30 min", "música suave para dormir"),
    WAKE("Para despertar", "Empieza muy bajito y sube poco a poco", "un despertar tranquilo"),
    JAMENDO("YouTube (Internet)", "Música de YouTube, sin gastar espacio", "música de Internet", true),
    MIXWEB("Tu música + YouTube", "Intercala tus canciones con descubrimientos de YouTube", "tu música mezclada con descubrimientos de Internet", true),
    RADIO("Radio por Internet", "Tus emisoras favoritas y populares; cambia cada 10 minutos", "un viaje por la radio", true)
}

/**
 * DJ LOQY: arma sets con tus hábitos de escucha y, entre canciones, habla con la voz de Android
 * (sin Internet). No usa IA ni servidores: las frases salen de plantillas y de tus propios datos.
 */
object DjLoqy {
    var active by mutableStateOf(false)
        private set
    var mode by mutableStateOf(DjMode.MIX)
        private set
    var lastLine by mutableStateOf("")
        private set

    @Volatile var voiceOn = true
    @Volatile var talkLevel = 1

    private var library: List<Track> = emptyList()
    private var byKey: Map<String, Track> = emptyMap()
    private var artistCounts: Map<String, Int> = emptyMap()
    private var monthTopArtist: String? = null
    private var playCounts: Map<String, Int> = emptyMap()
    private var favorites: Set<String> = emptySet()
    private var lastHeard: Map<String, Long> = emptyMap()
    private var tags: Map<String, Set<String>> = emptyMap()
    private var tagNames: List<String> = emptyList()
    private var ratings: Map<String, Int> = emptyMap()
    private var bans: Set<String> = emptySet()

    private var seedArtist: String? = null
    private var tagFilter: String? = null
    private var requestFilter: ((Track) -> Boolean)? = null
    private var spokenSet = ""

    /** Búsqueda de canciones en Internet (la pone MainActivity; se ejecuta fuera del hilo principal). */
    var onlineProvider: ((DjMode) -> List<Track>)? = null
    /** Devuelve N canciones nuevas de Internet para un bloque (cada llamada con otra búsqueda). */
    var blockProvider: ((Int) -> List<Track>)? = null
    /** Nombre del usuario para saludarlo. */
    @Volatile var userName = ""
    var onlineTag = ""
    var onlineQuery = ""
    private var refilling = false
    private var refillStartedAt = 0L

    /** Revisa cada 20 s que la cola no se esté acabando (no depende de que haya cambio de canción). */
    private val tick = object : Runnable {
        override fun run() {
            if (!active) return
            try { refillIfNeeded() } catch (_: Exception) { }
            handler.postDelayed(this, 20_000L)
        }
    }

    /** Si la cola se terminó, mete canciones tuyas al instante para que nunca haya silencio. */
    private fun rescue() {
        val p = player ?: return
        val inQueue = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId }.toSet()
        var more = plan(if (mode.online) DjMode.MIX else mode, null, 15, inQueue)
        if (more.isEmpty()) more = plan(DjMode.MIX, null, 15, emptySet())
        if (more.isEmpty()) return
        refilling = false
        p.addMediaItems(more.map { it.asMediaItem() })
        handler.postDelayed({
            if (active && p.playbackState == Player.STATE_ENDED && p.hasNextMediaItem()) {
                p.seekToNextMediaItem()
                p.prepare()
                p.play()
            }
        }, 600L)
    }
    private val radioMs = 10 * 60_000L
    private val radioSwitch = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (!active || mode != DjMode.RADIO) return
            if (p.playWhenReady && p.mediaItemCount > 1) {
                if (p.hasNextMediaItem()) p.seekToNextMediaItem() else p.seekTo(0, 0L)
            }
            handler.postDelayed(this, radioMs)
        }
    }

    private var player: ExoPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var voiceName = ""
    private var rate = 100
    private var pitch = 100
    private val handler = Handler(Looper.getMainLooper())
    private val unduck = Runnable { VolumeControl.duckTo(1f) }

    private var sinceTalk = 0
    private var lastArtist = ""
    private var artistStreak = 1
    private var songsInBlock = 0
    private var blockNumber = 0

    // Aprende de tus saltos
    private var itemStartedAt = 0L
    private var skipStreak = 0
    private val skips = HashMap<String, Int>()

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val now = SystemClock.elapsedRealtime()
            val quick = now - itemStartedAt < 20_000L
            itemStartedAt = now
            if (!active || mediaItem == null) return
            val auto = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            val seek = reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
            if (!auto && !seek) return
            if (mode == DjMode.RADIO) {
                radioTalk(mediaItem)
                return
            }
            if (seek && quick && lastArtist.isNotBlank()) {
                skips[lastArtist] = (skips[lastArtist] ?: 0) + 1
                skipStreak++
            } else if (auto) skipStreak = 0
            refillIfNeeded()
            if (skipStreak >= 3) {
                skipStreak = 0
                changeOfAir()
                return
            }
            maybeTalk(mediaItem)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) silence()
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED && active && mode != DjMode.SLEEP && mode != DjMode.RADIO) rescue()
        }
    }

    fun attach(context: Context, exo: ExoPlayer) {
        player = exo
        exo.addListener(listener)
        tts = TextToSpeech(context.applicationContext, TextToSpeech.OnInitListener { status ->
            val engine = tts ?: return@OnInitListener
            if (status != TextToSpeech.SUCCESS) return@OnInitListener
            val result = engine.setLanguage(Locale("es"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.getDefault())
            }
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { handler.post(unduck) }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { handler.post(unduck) }
            })
            ttsReady = true
            applyVoice()
        })
    }

    fun release() {
        active = false
        handler.removeCallbacks(tick)
        handler.removeCallbacks(unduck)
        handler.removeCallbacks(radioSwitch)
        player?.removeListener(listener)
        player = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
        VolumeControl.duckTo(1f)
    }

    // ------------------------------------------------------------------ Voz configurable

    fun configureVoice(name: String, ratePercent: Int, pitchPercent: Int) {
        voiceName = name
        rate = ratePercent
        pitch = pitchPercent
        applyVoice()
    }

    private fun applyVoice() {
        val engine = tts ?: return
        if (!ttsReady) return
        try {
            engine.setSpeechRate(rate.coerceIn(50, 200) / 100f)
            engine.setPitch(pitch.coerceIn(50, 200) / 100f)
            if (voiceName.isNotBlank()) {
                engine.voices?.firstOrNull { it.name == voiceName }?.let { engine.voice = it }
            } else {
                // Sin voz elegida: prefiere español latino (México / EE. UU.), sin conexión.
                engine.voices?.filter { !it.isNetworkConnectionRequired && it.locale.language == "es" }
                    ?.sortedBy { if (it.locale.country == "MX" || it.locale.country == "US") 0 else 1 }
                    ?.firstOrNull()?.let { engine.voice = it }
            }
        } catch (_: Exception) { /* Algunas voces no se pueden cambiar; se queda la predeterminada. */ }
    }

    /** Voces sin conexión disponibles en el teléfono: (nombre interno, etiqueta). */
    fun voiceOptions(): List<Pair<String, String>> = try {
        val all = tts?.voices?.filter { !it.isNetworkConnectionRequired }.orEmpty()
        val spanish = all.filter { it.locale.language == "es" }
        (spanish.ifEmpty { all }).sortedBy { it.name }.mapIndexed { index, voice ->
            val region = voice.locale.country.ifBlank { voice.locale.language }
            voice.name to "Voz ${index + 1} ($region)"
        }
    } catch (_: Exception) { emptyList() }

    fun preview() {
        say("Hola, soy DJ Loki. Así suena mi voz.", force = true)
    }

    // ------------------------------------------------------------------ Datos

    fun updateData(
        tracks: List<Track>,
        counts: Map<String, Int>,
        favs: Set<String>,
        history: List<HistoryEntry>,
        minMs: Long
    ) {
        val floor = maxOf(minMs, 45_000L)
        library = tracks.filter { it.durationMs == 0L || (it.durationMs >= floor && it.durationMs <= 15 * 60_000L) }
        byKey = tracks.associateBy { it.key }
        artistCounts = tracks.groupingBy { it.artist }.eachCount()
        playCounts = counts
        favorites = favs
        val heard = HashMap<String, Long>()
        val monthStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val monthPlays = HashMap<String, Int>()
        for (entry in history) {
            if (entry.timeMs > (heard[entry.key] ?: 0L)) heard[entry.key] = entry.timeMs
            if (entry.timeMs >= monthStart) {
                val artist = byKey[entry.key]?.artist ?: continue
                monthPlays[artist] = (monthPlays[artist] ?: 0) + 1
            }
        }
        lastHeard = heard
        monthTopArtist = monthPlays.maxByOrNull { it.value }?.takeIf { it.value >= 5 }?.key
    }

    fun updateMeta(tagMap: Map<String, Set<String>>, names: List<String>, stars: Map<String, Int>, banned: Set<String>) {
        tags = tagMap
        tagNames = names
        ratings = stars
        bans = banned
    }

    // ------------------------------------------------------------------ Selección de canciones

    private fun spread(list: List<Track>): List<Track> {
        val rest = list.toMutableList()
        val out = ArrayList<Track>(list.size)
        var previous = ""
        while (rest.isNotEmpty()) {
            val i = rest.indexOfFirst { it.artist != previous }.let { if (it < 0) 0 else it }
            val track = rest.removeAt(i)
            out.add(track)
            previous = track.artist
        }
        return out
    }

    private fun weight(track: Track): Double {
        var w = 1.0 + (playCounts[track.key] ?: 0) + (if (track.key in favorites) 3.0 else 0.0)
        val stars = ratings[track.key] ?: 0
        if (stars >= 4) w += (stars - 3) * 1.5
        if (stars in 1..2) w *= 0.3
        return w / (1.0 + 2.0 * (skips[track.artist] ?: 0))
    }

    private fun weighted(list: List<Track>, n: Int): List<Track> =
        list.sortedByDescending { Math.pow(Random.nextDouble(), 1.0 / weight(it)) }.take(n)

    private fun hasTag(track: Track, tag: String): Boolean =
        tags[track.key]?.any { it.equals(tag, ignoreCase = true) } == true

    private fun norm(value: String): String = value.lowercase().filter { it.isLetterOrDigit() || it == ' ' }

    private fun resetFilters() {
        seedArtist = null
        tagFilter = null
        requestFilter = null
        skips.clear()
        skipStreak = 0
    }

    /** Prepara un set que se arma con datos de Internet (YouTube / radios). */
    fun prepare(chosen: DjMode, spoken: String? = null, query: String = "") {
        resetFilters()
        spokenSet = spoken ?: chosen.spoken
        onlineQuery = query
        onlineTag = ""
    }

    fun startSet(chosen: DjMode, seedKey: String?, count: Int): List<Track> {
        resetFilters()
        spokenSet = chosen.spoken
        return plan(chosen, seedKey, count, emptySet())
    }

    fun startTagSet(tag: String, count: Int): List<Track> {
        resetFilters()
        tagFilter = tag
        spokenSet = "música de tu etiqueta $tag"
        return plan(DjMode.MIX, null, count, emptySet())
    }

    /** Pedidos en texto libre: "algo tranquilo", "para entrenar", "solo Soda Stereo"… */
    fun startRequest(text: String, count: Int): List<Track> {
        resetFilters()
        val query = norm(text)
        val synonyms = mapOf(
            "relax" to listOf("tranquil", "calma", "relaj", "suave", "chill", "dormir", "descans"),
            "gym" to listOf("entren", "gym", "ejercicio", "correr", "energ", "motiv", "pesas"),
            "fiesta" to listOf("fiesta", "bailar", "party", "perreo", "baile"),
            "estudiar" to listOf("estudi", "concentr", "foco", "trabaj", "leer")
        )
        val wanted = tagNames.filter { name ->
            val n = norm(name)
            n.isNotBlank() && (query.contains(n) || synonyms[n]?.any { query.contains(it) } == true)
        }
        val stems = synonyms.values.flatten()
        val stop = setOf(
            "algo", "para", "quiero", "ponme", "pon", "musica", "canciones", "cancion", "solo", "puro", "mucho",
            "mas", "que", "con", "una", "unos", "del", "los", "las", "dame", "escuchar", "temas", "tema"
        )
        val tokens = query.split(' ').filter { it.length >= 3 && it !in stop && stems.none { s -> it.contains(s) } }
        requestFilter = { track ->
            val hay = norm(track.title + " " + track.artist + " " + track.album + " " + track.folder)
            (wanted.isNotEmpty() && tags[track.key]?.any { t -> wanted.any { it.equals(t, true) } } == true) ||
                (tokens.isNotEmpty() && tokens.any { hay.contains(it) })
        }
        spokenSet = "lo que me pediste: ${text.trim().take(60)}"
        val set = plan(DjMode.MIX, null, count, emptySet())
        if (set.size < 3) requestFilter = null
        return if (set.size < 3) emptyList() else set
    }

    private fun passes(track: Track): Boolean {
        if (track.key in bans) return false
        tagFilter?.let { if (!hasTag(track, it)) return false }
        requestFilter?.let { if (!it(track)) return false }
        return true
    }

    fun plan(chosen: DjMode, seedKey: String?, count: Int, exclude: Set<String>): List<Track> {
        var base = library.filter { it.key !in exclude && passes(it) }
        val unskipped = base.filter { (skips[it.artist] ?: 0) < 2 }
        if (unskipped.size >= 5) base = unskipped
        if (base.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val picked: List<Track> = when (chosen) {
            DjMode.MIX -> weighted(base, count)
            DjMode.CLASSICS -> {
                val liked = base.filter { (playCounts[it.key] ?: 0) >= 2 || it.key in favorites }
                weighted(if (liked.size >= 8) liked else base, count)
            }
            DjMode.DISCOVER -> {
                val fresh = base.filter { (lastHeard[it.key] ?: 0L) < now - 30L * 24 * 3600_000L }.shuffled()
                val favs = base.filter { it.key in favorites }.shuffled()
                val mixed = (fresh.take(count * 3 / 4) + favs.take(count / 4)).distinctBy { it.key }
                if (mixed.size >= count) mixed.take(count)
                else (mixed + base.shuffled()).distinctBy { it.key }.take(count)
            }
            DjMode.ARTIST -> {
                val seed = seedKey?.let { key -> byKey[key]?.artist }
                    ?: seedArtist
                    ?: library.groupBy { it.artist }
                        .maxByOrNull { (_, list) -> list.sumOf { playCounts[it.key] ?: 0 } }?.key
                seedArtist = seed
                val mine = base.filter { it.artist == seed }.shuffled().take(count / 2)
                val others = weighted(base.filter { it.artist != seed }, count - mine.size)
                mine + others
            }
            DjMode.JAMENDO, DjMode.MIXWEB, DjMode.RADIO -> emptyList()
            DjMode.SLEEP, DjMode.WAKE -> {
                val calm = base.filter { hasTag(it, "relax") }
                weighted(if (calm.size >= 6) calm else base, minOf(count, 14))
            }
        }
        return spread(picked.shuffled())
    }

    /** Artista que más escuchas (por reproducciones y favoritos), elegido al azar entre los 6 primeros. */
    fun tasteArtist(): String? {
        val ranked = library.groupBy { it.artist }
            .filterKeys { it.isNotBlank() && !it.contains("unknown", true) && !it.contains("desconocido", true) }
            .mapValues { (_, list) -> list.sumOf { (playCounts[it.key] ?: 0) + if (it.key in favorites) 3 else 0 } }
            .entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(6)
        return ranked.randomOrNull()?.key
    }

    /** True si ya tienes esa canción en el teléfono (para no "descubrir" lo que ya tienes). */
    fun alreadyHave(onlineTitle: String): Boolean {
        val t = onlineTitle.lowercase()
        return library.any { it.title.length > 3 && t.contains(it.title.lowercase().trim()) }
    }

    private fun refillIfNeeded() {
        val p = player ?: return
        if (mode == DjMode.SLEEP || mode == DjMode.RADIO) return
        val remaining = p.mediaItemCount - p.currentMediaItemIndex - 1
        if (remaining > (if (mode == DjMode.MIXWEB) 5 else 3)) return
        val inQueue = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId }.toSet()
        if (mode == DjMode.MIXWEB) {
            refillBlock(p, inQueue)
            return
        }
        if (mode.online) {
            val provider = onlineProvider
            if (provider != null && !refilling) {
                refilling = true
                val current = mode
                Thread {
                    val fresh = try { provider(current) } catch (_: Exception) { emptyList() }
                    handler.post {
                        refilling = false
                        val owner = player
                        if (owner != null && active && mode == current) {
                            val known = (0 until owner.mediaItemCount).map { owner.getMediaItemAt(it).mediaId }.toSet()
                            val add = fresh.filter { it.key !in known }
                            if (add.isNotEmpty()) owner.addMediaItems(add.map { it.asMediaItem() })
                        }
                    }
                }.start()
            }
            return
        }
        var more = plan(mode, null, 25, inQueue)
        if (more.isEmpty()) more = plan(mode, null, 25, emptySet())
        if (more.isNotEmpty()) p.addMediaItems(more.map { it.asMediaItem() })
    }

    /** Un bloque = 5 canciones: 3 tuyas y 2 nuevas (orden: tuya, tuya, nueva, tuya, nueva). */
    fun buildBlock(locals: List<Track>, news: List<Track>): List<Track> {
        val n = news.take(2)
        val l = locals.take(5 - n.size)
        val out = ArrayList<Track>()
        var li = 0
        var ni = 0
        for (slot in listOf('L', 'L', 'N', 'L', 'N')) {
            if (slot == 'L' && li < l.size) out.add(l[li++])
            else if (slot == 'N' && ni < n.size) out.add(n[ni++])
        }
        while (li < l.size) out.add(l[li++])
        while (ni < n.size) out.add(n[ni++])
        return out
    }

    private fun refillBlock(p: ExoPlayer, inQueue: Set<String>) {
        if (refilling && SystemClock.elapsedRealtime() - refillStartedAt < 45_000L) return
        var locals = plan(DjMode.MIX, null, 5, inQueue)
        if (locals.size < 3) locals = plan(DjMode.MIX, null, 5, emptySet())
        val provider = blockProvider
        if (provider == null) {
            if (locals.isNotEmpty()) p.addMediaItems(buildBlock(locals, emptyList()).map { it.asMediaItem() })
            return
        }
        refilling = true
        refillStartedAt = SystemClock.elapsedRealtime()
        val current = mode
        Thread {
            val fresh = try { provider(2) } catch (_: Throwable) { emptyList() }
            handler.post {
                refilling = false
                val owner = player
                if (owner != null && active && mode == current) {
                    val known = (0 until owner.mediaItemCount).map { owner.getMediaItemAt(it).mediaId }.toSet()
                    val block = buildBlock(locals, fresh.filter { it.key !in known })
                    if (block.isNotEmpty()) owner.addMediaItems(block.map { it.asMediaItem() })
                }
            }
        }.start()
    }

    /** Si te saltas varias seguidas, el DJ descarta lo que venía y arma otro tramo con otro aire. */
    private fun changeOfAir() {
        val p = player ?: return
        if (mode.online) {
            say("Veo que hoy no es lo tuyo. Sigo buscando otra cosa.")
            return
        }
        val firstUpcoming = p.currentMediaItemIndex + 1
        val upcoming = p.mediaItemCount - firstUpcoming
        val inQueue = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId }.toSet()
        val more = plan(mode, null, 20, inQueue)
        if (more.isNotEmpty()) {
            if (upcoming > 0) p.removeMediaItems(firstUpcoming, p.mediaItemCount)
            p.addMediaItems(more.map { it.asMediaItem() })
        }
        say("Veo que hoy no es lo tuyo. Cambio de aire.")
    }

    // ------------------------------------------------------------------ Voz del DJ

    fun begin(chosen: DjMode, first: Track?) {
        mode = chosen
        active = true
        sinceTalk = 0
        songsInBlock = 0
        blockNumber = 1
        artistStreak = 1
        lastArtist = first?.artist.orEmpty()
        itemStartedAt = SystemClock.elapsedRealtime()
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, 20_000L)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val salute = when {
            hour < 12 -> "Buenos días"
            hour < 19 -> "Buenas tardes"
            else -> "Buenas noches"
        }
        val greeting = if (userName.isBlank()) salute else "$salute, $userName"
        val start = first?.let { " Empezamos con ${describe(it.title, it.artist)}." }.orEmpty()
        when (chosen) {
            DjMode.SLEEP -> {
                SleepTimer.startMinutes(30)
                say("$greeting, soy DJ Loki. Te acompaño con música suave y me apago en treinta minutos. Descansa.")
            }
            DjMode.WAKE -> {
                VolumeControl.fadeInSlowly(60_000L)
                say("$greeting, soy DJ Loki. Vamos a despertar con calma.$start")
            }
            DjMode.RADIO -> {
                handler.removeCallbacks(radioSwitch)
                handler.postDelayed(radioSwitch, radioMs)
                val name = first?.title.orEmpty()
                say("$greeting, soy DJ Loki. Hoy te llevo de viaje por la radio. Empezamos con $name.")
            }
            else -> say("$greeting, soy DJ Loki. Hoy te preparé ${spokenSet.ifBlank { chosen.spoken }}.$start")
        }
    }

    fun stop() {
        active = false
        handler.removeCallbacks(tick)
        handler.removeCallbacks(radioSwitch)
        silence()
    }

    private fun silence() {
        tts?.stop()
        handler.removeCallbacks(unduck)
        VolumeControl.duckTo(1f)
    }

    private fun say(text: String, force: Boolean = false) {
        if (text.isBlank() || (!voiceOn && !force) || !ttsReady) return
        lastLine = text
        handler.removeCallbacks(unduck)
        VolumeControl.duckTo(0.28f)
        handler.postDelayed(unduck, 25_000L) // seguro: la música nunca se queda baja
        // La voz de Android lee "DJ" como "de jota": se escribe como suena.
        val spoken = text.replace("DJ Loki", "Di Yei Loki")
        tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "dj")
    }

    private fun clean(raw: String): String =
        raw.replace(Regex("\\s*[\\(\\[].*?[\\)\\]]"), "").replace('_', ' ').trim().take(60)

    private fun describe(title: String, artist: String): String {
        val t = clean(title)
        val a = clean(artist)
        val knownTitle = t.isNotBlank() && !t.equals("Audio sin título", true)
        val knownArtist = a.isNotBlank() && !a.equals("Artista desconocido", true)
        return when {
            knownTitle && knownArtist -> "$t, de $a"
            knownTitle -> t
            knownArtist -> "una canción de $a"
            else -> "la siguiente canción"
        }
    }

    private fun radioTalk(item: MediaItem) {
        val name = item.mediaMetadata.title?.toString().orEmpty().ifBlank { "la siguiente emisora" }
        val place = item.mediaMetadata.artist?.toString().orEmpty().removePrefix("Radio · ")
            .takeIf { it.isNotBlank() && it != "Radio en vivo" }
        val options = mutableListOf(
            "Cambiamos de emisora. Ahora, $name.",
            "Ahora te llevo a $name.",
            "Esto es $name. Disfruta la radio."
        )
        if (place != null) options += "Viajamos a $place con $name."
        say(options.random())
    }

    private fun maybeTalk(item: MediaItem) {
        sinceTalk++
        songsInBlock++
        val artist = item.mediaMetadata.artist?.toString().orEmpty()
        val title = item.mediaMetadata.title?.toString().orEmpty()
        val sameArtist = artist.isNotBlank() && artist == lastArtist
        artistStreak = if (sameArtist) artistStreak + 1 else 1
        lastArtist = artist

        val what = describe(title, artist)
        val a = clean(artist)
        val knownArtist = a.isNotBlank() && !a.equals("Artista desconocido", true)

        // Cada 5 canciones, el DJ cierra un bloque y abre otro.
        if (songsInBlock >= 5 && talkLevel >= 1) {
            songsInBlock = 0
            sinceTalk = 0
            blockNumber++
            say("Y con esto cerramos el bloque ${blockNumber - 1}. Arrancamos el siguiente con $what.")
            return
        }

        val gap = when (talkLevel) { 0 -> 4; 2 -> 1; else -> 2 }
        if (sinceTalk < gap) return
        sinceTalk = 0

        val key = item.mediaId
        val count = playCounts[key] ?: 0
        val track = byKey[key]
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        val options = mutableListOf<String>()
        if (com.loqy.music.data.Online.isOnline(key)) {
            val online = mutableListOf(
                "Descubrimiento de Internet: $what, desde YouTube.",
                "Directo desde YouTube: $what.",
                "Música libre para ti: $what."
            )
            say(online.random())
            return
        }
        if (key in favorites) {
            options += "Una de tus favoritas: $what."
            options += "Sabía que ésta te gusta. $what."
        }
        if ((ratings[key] ?: 0) == 5) options += "Cinco estrellas para esta: $what."
        if (count >= 5) options += "Ya la has escuchado $count veces. $what. Algo me dice que no te cansas de ella."
        if (count == 0) {
            options += "Esta todavía no la habías puesto en Loki: $what."
            options += "Descubrimiento del día: $what."
        }
        if (track != null && track.addedMs > 0L) {
            val days = (now - track.addedMs) / (24L * 3600_000L)
            if (days > 365) options += "Esta la añadiste hace más de un año. $what."
            else if (days > 30 && count <= 1) options += "Lleva meses en tu teléfono y casi no la has puesto: $what."
        }
        if (knownArtist) {
            val total = artistCounts[artist] ?: 0
            if (total >= 10) options += "Tienes $total canciones de $a en el teléfono. Ahora, ${clean(title)}."
            if (artist == monthTopArtist) options += "$a es tu artista número uno de este mes. Suena ${clean(title)}."
        }
        if (artistStreak >= 3 && knownArtist) options += "Ya van $artistStreak canciones seguidas de $a."
        if (sameArtist) options += "Seguimos con el mismo artista. Ahora, ${clean(title)}."
        when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.FRIDAY -> options += "Es viernes, así que sube el ánimo. $what."
            Calendar.SATURDAY, Calendar.SUNDAY -> options += "Fin de semana de buena música. $what."
            Calendar.MONDAY -> options += "Empezamos la semana con $what."
        }
        if (cal.get(Calendar.HOUR_OF_DAY) < 5) options += "Qué hora para escuchar música. Va $what."
        options += "Ahora suena $what."
        options += "Sigue $what. Disfrútala."
        options += "Esto es $what."
        var line = options.random()
        if (line == lastLine && options.size > 1) line = options.random()
        say(line)
    }
}
