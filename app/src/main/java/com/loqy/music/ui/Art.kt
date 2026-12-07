package com.loqy.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Caché en memoria de carátulas (máx. ~24 MB). Evita releer el archivo de audio cada vez que
 * una fila vuelve a aparecer en pantalla y recuerda los audios que no tienen carátula.
 */
object ArtCache {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val missing = java.util.Collections.synchronizedSet(HashSet<String>())

    fun peek(mediaId: String, size: Int): Bitmap? = cache.get("$mediaId#$size")

    fun load(context: Context, mediaId: String, size: Int): Bitmap? {
        val key = "$mediaId#$size"
        cache.get(key)?.let { return it }
        if (missing.contains(key)) return null
        val bitmap = if (com.loqy.music.data.Online.isOnline(mediaId)) {
            com.loqy.music.data.Online.artUrl(mediaId)?.let { com.loqy.music.data.Online.fetchBitmap(it) }
        } else decode(context, Uri.parse(mediaId), size)
        if (bitmap != null) cache.put(key, bitmap) else missing.add(key)
        return bitmap
    }

    private fun decode(context: Context, uri: Uri, size: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                return context.contentResolver.loadThumbnail(uri, Size(size, size), null)
            } catch (_: Exception) { /* Sin miniatura del sistema: se intenta con la carátula embebida. */ }
        }
        return try {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val bytes = retriever.embeddedPicture
                if (bytes == null) null else {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val longest = maxOf(bounds.outWidth, bounds.outHeight)
                    var sample = 1
                    while (longest / (sample * 2) >= size) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                }
            } finally {
                retriever.release()
            }
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }
}

/** Carga la carátula en segundo plano; si ya está en caché aparece en el mismo frame. */
@Composable
fun rememberArt(mediaId: String?, size: Int): State<Bitmap?> {
    val context = LocalContext.current.applicationContext
    val state = remember(mediaId, size) {
        mutableStateOf<Bitmap?>(if (mediaId.isNullOrEmpty()) null else ArtCache.peek(mediaId, size))
    }
    LaunchedEffect(mediaId, size) {
        if (state.value == null && !mediaId.isNullOrEmpty()) {
            state.value = withContext(Dispatchers.IO) { ArtCache.load(context, mediaId, size) }
        }
    }
    return state
}

private fun averageColor(bitmap: Bitmap): Color {
    val small = Bitmap.createScaledBitmap(bitmap, 16, 16, true)
    var r = 0L
    var g = 0L
    var b = 0L
    for (x in 0 until 16) for (y in 0 until 16) {
        val p = small.getPixel(x, y)
        r += (p shr 16) and 0xFF
        g += (p shr 8) and 0xFF
        b += p and 0xFF
    }
    if (small !== bitmap) small.recycle()
    return Color((r / 256).toInt(), (g / 256).toInt(), (b / 256).toInt())
}

/** Color de fondo suave derivado de la carátula (o de la paleta LOQY si no hay carátula). */
@Composable
fun rememberTint(bitmap: Bitmap?): Color {
    val base = Bg
    val accent = Cyan
    val target = remember(bitmap, base, accent) {
        if (bitmap != null) lerp(base, averageColor(bitmap), 0.55f) else lerp(base, accent, 0.28f)
    }
    return animateColorAsState(target, tween(500), label = "tint").value
}
