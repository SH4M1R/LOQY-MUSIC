package com.loqy.music.playback

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.pow

/** El reproductor vive en el servicio; la app lo usa desde el mismo proceso (hilo principal). */
object PlayerHub {
    var player: ExoPlayer? = null
}

/** Temporizador de apagado: pausa la música tras unos minutos o al terminar la canción actual. */
object SleepTimer {
    /** Instante (SystemClock.elapsedRealtime) en que se pausará; 0 = sin temporizador por tiempo. */
    var endAtMs by mutableLongStateOf(0L)
        private set
    var atEndOfTrack by mutableStateOf(false)
        private set
    /** Canciones que faltan para pausar (0 = sin temporizador por canciones). */
    var songsLeft by mutableIntStateOf(0)
        private set

    private val handler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private val fire = Runnable {
        player?.pause()
        endAtMs = 0L
    }
    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (atEndOfTrack && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                atEndOfTrack = false
                player?.setPauseAtEndOfMediaItems(false)
            }
            if (songsLeft == 1 && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                songsLeft = 0
                player?.setPauseAtEndOfMediaItems(false)
            }
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            if (songsLeft > 1 && reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                songsLeft--
                if (songsLeft == 1) player?.setPauseAtEndOfMediaItems(true)
            }
        }
    }

    fun attach(exo: ExoPlayer) {
        player = exo
        exo.addListener(listener)
    }

    fun detach() {
        cancel()
        player?.removeListener(listener)
        player = null
    }

    val active: Boolean get() = endAtMs > 0L || atEndOfTrack || songsLeft > 0

    fun startMinutes(minutes: Int) {
        cancel()
        val delayMs = minutes * 60_000L
        endAtMs = SystemClock.elapsedRealtime() + delayMs
        handler.postDelayed(fire, delayMs)
    }

    fun startSongs(count: Int) {
        cancel()
        songsLeft = count.coerceAtLeast(1)
        if (songsLeft == 1) player?.setPauseAtEndOfMediaItems(true)
    }

    fun startEndOfTrack() {
        cancel()
        atEndOfTrack = true
        player?.setPauseAtEndOfMediaItems(true)
    }

    fun cancel() {
        handler.removeCallbacks(fire)
        endAtMs = 0L
        if (atEndOfTrack || songsLeft > 0) {
            atEndOfTrack = false
            songsLeft = 0
            player?.setPauseAtEndOfMediaItems(false)
        }
    }
}

/**
 * Volumen del reproductor = normalización (ReplayGain) × fundido.
 * - Normalización: si el archivo trae REPLAYGAIN_TRACK_GAIN, se baja el volumen de las canciones fuertes.
 * - Fundido: entrada y salida suaves al reanudar o pausar desde la app.
 */
object VolumeControl {
    @Volatile var normalizeEnabled = false
    @Volatile var fadeEnabled = false
    /** Bajada temporal de volumen mientras habla DJ LOQY (1 = sin bajar). */
    @Volatile var duck = 1f
    /** Fundido entre canciones en milisegundos (0 = apagado). */
    @Volatile var crossfadeMs = 0L

    private var player: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var ramp: Runnable? = null
    private var norm = 1f
    private var fade = 1f
    private var xfade = 1f
    private var fadeInPending = false

    private val xfadePoll = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (crossfadeMs <= 0L) {
                if (xfade != 1f) { xfade = 1f; apply() }
                return
            }
            val d = p.duration
            val pos = p.currentPosition
            var f = 1f
            if (d != C.TIME_UNSET && d > crossfadeMs * 3) {
                val remaining = d - pos
                val hasNext = p.hasNextMediaItem() && p.repeatMode != Player.REPEAT_MODE_ONE
                if (hasNext && remaining < crossfadeMs) {
                    f = (remaining.toFloat() / crossfadeMs).coerceIn(0f, 1f)
                } else if (fadeInPending) {
                    if (pos < crossfadeMs) f = (pos.toFloat() / crossfadeMs).coerceIn(0f, 1f)
                    else fadeInPending = false
                }
            }
            if (kotlin.math.abs(f - xfade) > 0.01f) { xfade = f; apply() }
            if (p.isPlaying) handler.postDelayed(this, 200L)
        }
    }

    private val gainRegex = Regex("REPLAYGAIN_TRACK_GAIN\\D*?(-?\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE)

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            norm = 1f
            fadeInPending = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && crossfadeMs > 0L
            xfade = if (fadeInPending) 0f else 1f
            apply()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                handler.removeCallbacks(xfadePoll)
                handler.post(xfadePoll)
            }
        }

        override fun onMetadata(metadata: Metadata) {
            if (!normalizeEnabled) return
            for (i in 0 until metadata.length()) {
                // Las etiquetas ID3 (MP3) y Vorbis (FLAC/OGG) se leen desde su texto, sin depender de clases internas.
                val gainDb = gainRegex.find(metadata.get(i).toString())?.groupValues?.get(1)?.toFloatOrNull()
                if (gainDb != null) {
                    norm = 10f.pow(gainDb / 20f).coerceIn(0.05f, 1f)
                    apply()
                    return
                }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && ramp == null) {
                fade = 1f
                apply()
            }
        }
    }

    fun attach(exo: ExoPlayer) {
        player = exo
        exo.addListener(listener)
    }

    fun detach() {
        ramp?.let(handler::removeCallbacks)
        ramp = null
        handler.removeCallbacks(xfadePoll)
        player?.removeListener(listener)
        player = null
    }

    /** Fundido entre canciones: se baja el final de una y se sube el inicio de la siguiente. */
    fun setCrossfade(seconds: Int) {
        crossfadeMs = seconds.coerceAtLeast(0) * 1000L
        handler.removeCallbacks(xfadePoll)
        if (crossfadeMs <= 0L) {
            xfade = 1f
            fadeInPending = false
            apply()
        } else if (player?.isPlaying == true) handler.post(xfadePoll)
    }

    /** Empieza en silencio y sube el volumen poco a poco (despertador). */
    fun fadeInSlowly(durationMs: Long) {
        ramp?.let(handler::removeCallbacks)
        ramp = null
        fade = 0f
        apply()
        rampTo(1f, durationMs) { }
    }

    fun duckTo(value: Float) {
        duck = value
        apply()
    }

    fun setNormalize(on: Boolean) {
        normalizeEnabled = on
        if (!on) norm = 1f
        apply()
    }

    private fun apply() {
        player?.volume = (if (normalizeEnabled) norm else 1f) * fade * duck * xfade
    }

    fun pauseWithFade() {
        val p = player ?: return
        if (!fadeEnabled || !p.isPlaying) {
            p.pause()
            return
        }
        rampTo(0f, 220L) {
            p.pause()
            fade = 1f
            apply()
        }
    }

    fun playWithFade() {
        val p = player ?: return
        if (!fadeEnabled) {
            p.play()
            return
        }
        ramp?.let(handler::removeCallbacks)
        ramp = null
        fade = 0f
        apply()
        p.play()
        rampTo(1f, 380L) { }
    }

    private fun rampTo(target: Float, durationMs: Long, done: () -> Unit) {
        ramp?.let(handler::removeCallbacks)
        val from = fade
        val startedAt = SystemClock.uptimeMillis()
        val step = object : Runnable {
            override fun run() {
                val progress = ((SystemClock.uptimeMillis() - startedAt).toFloat() / durationMs).coerceIn(0f, 1f)
                fade = from + (target - from) * progress
                apply()
                if (progress < 1f) {
                    handler.postDelayed(this, 25L)
                } else {
                    ramp = null
                    done()
                }
            }
        }
        ramp = step
        handler.post(step)
    }
}

/** Repetición de un fragmento A-B: toca para marcar A, otra vez para marcar B (y repetir), otra vez para quitar. */
object AbLoop {
    var startMs by mutableLongStateOf(-1L)
        private set
    var endMs by mutableLongStateOf(-1L)
        private set

    val looping: Boolean get() = startMs >= 0L && endMs > startMs
    val markingStart: Boolean get() = startMs >= 0L && endMs < 0L

    private var player: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val poll = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (!looping) return
            if (p.isPlaying && p.currentPosition >= endMs) p.seekTo(startMs)
            handler.postDelayed(this, 120L)
        }
    }
    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            clear()
        }
    }

    fun attach(exo: ExoPlayer) {
        player = exo
        exo.addListener(listener)
    }

    fun detach() {
        clear()
        player?.removeListener(listener)
        player = null
    }

    fun tap(positionMs: Long) {
        when {
            startMs < 0L -> startMs = positionMs
            endMs < 0L -> {
                if (positionMs > startMs + 500L) {
                    endMs = positionMs
                    handler.removeCallbacks(poll)
                    handler.post(poll)
                }
            }
            else -> clear()
        }
    }

    fun clear() {
        handler.removeCallbacks(poll)
        startMs = -1L
        endMs = -1L
    }
}

/**
 * Ecualizador y refuerzo de graves del sistema. Los ajustes se guardan por salida de audio
 * (altavoz, auriculares con cable o Bluetooth), así cada uno recuerda su propio sonido.
 */
object AudioFx {
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var prefs: SharedPreferences? = null
    private var player: ExoPlayer? = null
    private var audioManager: AudioManager? = null
    private var route = "speaker"
    private val listener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            rebuild(audioSessionId)
        }
    }
    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = routeMaybeChanged()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = routeMaybeChanged()
    }

    var available by mutableStateOf(false)
        private set
    var enabled by mutableStateOf(false)
        private set
    var bandCount by mutableIntStateOf(0)
        private set
    var minLevel by mutableIntStateOf(-1500)
        private set
    var maxLevel by mutableIntStateOf(1500)
        private set
    var activePreset by mutableIntStateOf(-1)
        private set
    var bassSupported by mutableStateOf(false)
        private set
    var bassStrength by mutableIntStateOf(0)
        private set
    var routeLabel by mutableStateOf("Altavoz")
        private set
    val freqs = mutableStateListOf<Int>()
    val levels = mutableStateListOf<Int>()
    val presets = mutableStateListOf<String>()

    fun attach(context: Context, exo: ExoPlayer) {
        prefs = context.getSharedPreferences("loqy_music_local", Context.MODE_PRIVATE)
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        route = detectRoute()
        updateLabel()
        player = exo
        exo.addListener(listener)
        try {
            audioManager?.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        } catch (_: Exception) { }
        rebuild(exo.audioSessionId)
    }

    fun release() {
        try { audioManager?.unregisterAudioDeviceCallback(deviceCallback) } catch (_: Exception) { }
        player?.removeListener(listener)
        player = null
        releaseEffects()
    }

    private fun detectRoute(): String {
        val outputs = try {
            audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.map { it.type }.orEmpty()
        } catch (_: Exception) { emptyList() }
        return when {
            outputs.any { it == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it == AudioDeviceInfo.TYPE_BLUETOOTH_SCO } -> "bluetooth"
            outputs.any {
                it == AudioDeviceInfo.TYPE_WIRED_HEADSET || it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it == AudioDeviceInfo.TYPE_USB_HEADSET
            } -> "wired"
            else -> "speaker"
        }
    }

    private fun updateLabel() {
        routeLabel = when (route) {
            "bluetooth" -> "Bluetooth"
            "wired" -> "Auriculares"
            else -> "Altavoz"
        }
    }

    private fun routeMaybeChanged() {
        val newRoute = detectRoute()
        if (newRoute == route) return
        if (eq != null) persist()
        route = newRoute
        updateLabel()
        loadProfile()
    }

    private fun releaseEffects() {
        try { eq?.release() } catch (_: Exception) { }
        try { bass?.release() } catch (_: Exception) { }
        eq = null
        bass = null
        available = false
    }

    private fun rebuild(session: Int) {
        releaseEffects()
        if (session == C.AUDIO_SESSION_ID_UNSET) return
        try {
            val effect = Equalizer(0, session)
            eq = effect
            val count = effect.numberOfBands.toInt()
            bandCount = count
            val range = effect.bandLevelRange
            minLevel = range[0].toInt()
            maxLevel = range[1].toInt()
            freqs.clear()
            presets.clear()
            for (i in 0 until count) freqs.add(effect.getCenterFreq(i.toShort()) / 1000)
            for (p in 0 until effect.numberOfPresets.toInt()) presets.add(effect.getPresetName(p.toShort()))
            available = true
        } catch (_: Exception) {
            available = false
            return
        }
        try {
            val boost = BassBoost(0, session)
            bass = boost
            bassSupported = boost.strengthSupported
        } catch (_: Exception) {
            bassSupported = false
        }
        loadProfile()
    }

    /** Aplica a los efectos el perfil guardado para la salida de audio actual. */
    private fun loadProfile() {
        val effect = eq ?: return
        val p = prefs
        levels.clear()
        val saved = p?.getString("eq_levels_$route", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
        try {
            for (i in 0 until bandCount) {
                val level = (saved?.getOrNull(i) ?: 0).coerceIn(minLevel, maxLevel)
                effect.setBandLevel(i.toShort(), level.toShort())
                levels.add(level)
            }
            activePreset = p?.getInt("eq_preset_$route", -1) ?: -1
            enabled = p?.getBoolean("eq_enabled_$route", false) ?: false
            effect.setEnabled(enabled)
        } catch (_: Exception) { }
        bassStrength = p?.getInt("eq_bass_$route", 0) ?: 0
        try {
            if (bassSupported) {
                bass?.setStrength(bassStrength.toShort())
                bass?.setEnabled(bassStrength > 0)
            }
        } catch (_: Exception) { }
    }

    private fun persist() {
        prefs?.edit()
            ?.putString("eq_levels_$route", levels.joinToString(","))
            ?.putInt("eq_preset_$route", activePreset)
            ?.putBoolean("eq_enabled_$route", enabled)
            ?.putInt("eq_bass_$route", bassStrength)
            ?.apply()
    }

    fun enable(on: Boolean) {
        enabled = on
        try { eq?.setEnabled(on) } catch (_: Exception) { }
        persist()
    }

    fun changeBand(index: Int, level: Int) {
        if (index !in levels.indices) return
        val value = level.coerceIn(minLevel, maxLevel)
        levels[index] = value
        activePreset = -1
        try { eq?.setBandLevel(index.toShort(), value.toShort()) } catch (_: Exception) { }
        persist()
    }

    fun applyPreset(index: Int) {
        val effect = eq ?: return
        try {
            effect.usePreset(index.toShort())
            for (i in 0 until bandCount) levels[i] = effect.getBandLevel(i.toShort()).toInt()
            activePreset = index
            enabled = true
            effect.setEnabled(true)
            persist()
        } catch (_: Exception) { }
    }

    fun changeBass(strength: Int) {
        bassStrength = strength.coerceIn(0, 1000)
        try {
            bass?.setStrength(bassStrength.toShort())
            bass?.setEnabled(bassStrength > 0)
        } catch (_: Exception) { }
        persist()
    }
}
