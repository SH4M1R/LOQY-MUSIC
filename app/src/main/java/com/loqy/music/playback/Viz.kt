package com.loqy.music.playback

import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.sqrt

/** Barras de espectro del audio que suena en LOQY (necesita el permiso de micrófono; no graba nada). */
object Viz {
    var bars by mutableStateOf(FloatArray(0))
        private set

    private var visualizer: Visualizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var previous = FloatArray(BAR_COUNT)

    fun start(sessionId: Int) {
        stop()
        if (sessionId <= 0) return
        try {
            val v = Visualizer(sessionId)
            val range = Visualizer.getCaptureSizeRange()
            v.setCaptureSize(512.coerceIn(range[0], range[1]))
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}
                override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft == null || fft.size < 8) return
                    val bins = fft.size / 2
                    val out = FloatArray(BAR_COUNT)
                    for (b in 0 until BAR_COUNT) {
                        val from = 1 + ((bins - 2) * (b.toDouble() / BAR_COUNT) * (b.toDouble() / BAR_COUNT)).toInt()
                        val to = maxOf(from + 1, 1 + ((bins - 2) * ((b + 1).toDouble() / BAR_COUNT) * ((b + 1).toDouble() / BAR_COUNT)).toInt())
                        var sum = 0f
                        var n = 0
                        for (k in from until minOf(to, bins)) {
                            val re = fft[2 * k].toInt()
                            val im = fft[2 * k + 1].toInt()
                            sum += sqrt((re * re + im * im).toFloat())
                            n++
                        }
                        val level = if (n == 0) 0f else (sum / n / 70f).coerceIn(0f, 1f)
                        out[b] = maxOf(level, previous[b] * 0.82f)
                    }
                    previous = out
                    handler.post { bars = out }
                }
            }, Visualizer.getMaxCaptureRate() / 2, false, true)
            v.setEnabled(true)
            visualizer = v
        } catch (_: Exception) {
            visualizer = null
        }
    }

    fun stop() {
        try {
            visualizer?.setEnabled(false)
            visualizer?.release()
        } catch (_: Exception) { }
        visualizer = null
        previous = FloatArray(BAR_COUNT)
        handler.post { bars = FloatArray(0) }
    }

    const val BAR_COUNT = 24
}
