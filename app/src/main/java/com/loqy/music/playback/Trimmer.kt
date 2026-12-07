package com.loqy.music.playback

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.provider.MediaStore
import com.loqy.music.data.Track
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer

/**
 * Recorta un fragmento de una canción y lo guarda como archivo nuevo en Música/LOQY.
 * No re-codifica: copia los cuadros de audio, así que es rápido y no pierde calidad (MP3 y M4A/AAC).
 */
object Trimmer {
    /** Devuelve null si salió bien, o un mensaje de error para mostrar. */
    fun trim(context: Context, track: Track, startMs: Long, endMs: Long, name: String): String? {
        if (Build.VERSION.SDK_INT < 29) return "Recortar necesita Android 10 o superior"
        if (endMs - startMs < 500L) return "El fragmento es demasiado corto"
        val extractor = MediaExtractor()
        val temp = File(context.cacheDir, "trim_${System.currentTimeMillis()}.tmp")
        try {
            extractor.setDataSource(context, track.uri, null)
            var audioIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                if (candidate.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    audioIndex = i
                    format = candidate
                    break
                }
            }
            if (audioIndex < 0 || format == null) return "No se encontró audio en el archivo"
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            val isMp3 = mime == MediaFormat.MIMETYPE_AUDIO_MPEG
            val isAac = mime == MediaFormat.MIMETYPE_AUDIO_AAC
            if (!isMp3 && !isAac) return "Por ahora solo se pueden recortar archivos MP3 y M4A/AAC"
            extractor.selectTrack(audioIndex)
            extractor.seekTo(startMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val buffer = ByteBuffer.allocate(1 shl 18)
            val endUs = endMs * 1000L

            if (isMp3) {
                FileOutputStream(temp).use { out ->
                    val chunk = ByteArray(1 shl 18)
                    while (true) {
                        buffer.clear()
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) break
                        if (extractor.sampleTime > endUs) break
                        buffer.get(chunk, 0, size)
                        out.write(chunk, 0, size)
                        extractor.advance()
                    }
                }
            } else {
                val muxer = MediaMuxer(temp.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val outIndex = muxer.addTrack(format)
                muxer.start()
                val info = MediaCodec.BufferInfo()
                var base = -1L
                while (true) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    val time = extractor.sampleTime
                    if (time > endUs) break
                    if (base < 0L) base = time
                    info.set(0, size, time - base, extractor.sampleFlags)
                    muxer.writeSampleData(outIndex, buffer, info)
                    extractor.advance()
                }
                muxer.stop()
                muxer.release()
            }
            if (temp.length() < 1024L) return "El recorte quedó vacío"

            val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().ifBlank { "Recorte" }.take(80)
            val extension = if (isMp3) ".mp3" else ".m4a"
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, safe + extension)
                put(MediaStore.Audio.Media.TITLE, safe)
                put(MediaStore.Audio.Media.MIME_TYPE, if (isMp3) "audio/mpeg" else "audio/mp4")
                put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/LOQY")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: return "No se pudo crear el archivo nuevo"
            resolver.openOutputStream(uri)?.use { out -> temp.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return null
        } catch (e: Exception) {
            return "No se pudo recortar: ${e.message ?: "error desconocido"}"
        } finally {
            try { extractor.release() } catch (_: Exception) { }
            temp.delete()
        }
    }
}
