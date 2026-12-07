package com.loqy.music.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import androidx.compose.ui.layout.ContentScale
import com.loqy.music.playback.AbLoop
import com.loqy.music.playback.PlayerHub
import com.loqy.music.playback.Viz
import androidx.media3.common.Player
import com.loqy.music.PlaybackSnapshot
import com.loqy.music.data.Track
import com.loqy.music.playback.SleepTimer
import kotlin.math.roundToInt

/** Desliza horizontalmente: a la izquierda = [onLeft] (siguiente), a la derecha = [onRight] (anterior). */
private fun Modifier.horizontalSwipe(onLeft: () -> Unit, onRight: () -> Unit): Modifier = composed {
    val left by rememberUpdatedState(onLeft)
    val right by rememberUpdatedState(onRight)
    pointerInput(Unit) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                if (total < -120f) left() else if (total > 120f) right()
            },
            onDragCancel = { total = 0f },
            onHorizontalDrag = { change, amount ->
                change.consume()
                total += amount
            }
        )
    }
}

/** Desliza verticalmente: hacia arriba = [onUp], hacia abajo = [onDown]. */
private fun Modifier.verticalSwipe(onUp: () -> Unit, onDown: () -> Unit): Modifier = composed {
    val up by rememberUpdatedState(onUp)
    val down by rememberUpdatedState(onDown)
    pointerInput(Unit) {
        var total = 0f
        detectVerticalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                if (total < -40f) up() else if (total > 60f) down()
            },
            onDragCancel = { total = 0f },
            onVerticalDrag = { change, amount ->
                change.consume()
                total += amount
            }
        )
    }
}

@Composable
internal fun MiniPlayer(
    snapshot: PlaybackSnapshot,
    isFavorite: Boolean,
    onExpand: () -> Unit,
    onFavorite: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    val art by rememberArt(snapshot.mediaId, 160)
    val tint = rememberTint(art)
    val progress = if (snapshot.durationMs > 0) {
        (snapshot.positionMs.toFloat() / snapshot.durationMs).coerceIn(0f, 1f)
    } else 0f

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(lerp(Raised, tint, 0.5f))
            .clickable(onClick = onExpand)
            // Arriba = abrir reproductor; a los lados = cambiar de canción.
            .verticalSwipe(onUp = onExpand, onDown = {})
            .horizontalSwipe(onLeft = onNext, onRight = onPrevious)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 0.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtBox(art, Modifier.size(40.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    snapshot.title.ifBlank { "Audio" }, color = Ice,
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    snapshot.artist.ifBlank { "Artista desconocido" }, color = Muted,
                    fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onFavorite) {
                Icon(
                    if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (isFavorite) "Quitar de Me gusta" else "Me gusta",
                    tint = if (isFavorite) Cyan else Ice
                )
            }
            IconButton(onClick = onTogglePlay) {
                Icon(
                    if (snapshot.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (snapshot.playing) "Pausar" else "Reproducir",
                    tint = Ice, modifier = Modifier.size(30.dp)
                )
            }
        }
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 6.dp)
                .height(2.dp).clip(CircleShape).background(Ice.copy(alpha = 0.22f))
        ) {
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Ice))
        }
    }
}

/** Barra de progreso fina estilo reproductor moderno, con arrastre y toque directo. */
@Composable
private fun SeekBar(
    progress: Float,
    onChange: (Float) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    var width by remember { mutableIntStateOf(0) }
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    Box(
        modifier.fillMaxWidth().height(28.dp)
            .onSizeChanged { width = it.width }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    change((offset.x / size.width).coerceIn(0f, 1f))
                    finish()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> change((offset.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = { finish() },
                    onDragCancel = { finish() },
                    onHorizontalDrag = { pointer, _ ->
                        pointer.consume()
                        change((pointer.position.x / size.width).coerceIn(0f, 1f))
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Ice.copy(alpha = 0.22f)))
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(Ice))
        Box(
            Modifier
                .offset { IntOffset((progress.coerceIn(0f, 1f) * (width - 12.dp.toPx())).roundToInt(), 0) }
                .size(12.dp).clip(CircleShape).background(Ice)
        )
    }
}

private fun speedLabel(value: Float): String =
    if (value % 1f == 0f) "${value.toInt()}×" else "${value}×"

@Composable
internal fun FullPlayer(
    currentTrack: Track?,
    snapshot: PlaybackSnapshot,
    lyrics: ParsedLyrics?,
    isFavorite: Boolean,
    style: Int,
    visualizer: Boolean,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onSpeed: (Float) -> Unit,
    onFavorite: () -> Unit,
    onAddLyrics: () -> Unit,
    onRemoveLyrics: () -> Unit,
    onQueueJump: (Int) -> Unit,
    onQueueRemove: (Int) -> Unit,
    onQueueMove: (Int, Int) -> Unit
) {
    var dragged by remember(snapshot.mediaId) { mutableStateOf<Float?>(null) }
    var showLyrics by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showTimer by remember { mutableStateOf(false) }
    var showEq by remember { mutableStateOf(false) }
    val duration = snapshot.durationMs.coerceAtLeast(1L)
    val progress = dragged ?: (snapshot.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val art by rememberArt(snapshot.mediaId, 900)
    val tint = rememberTint(art)
    val seek by rememberUpdatedState(onSeek)
    val currentDuration by rememberUpdatedState(duration)

    // Estilo 1: la carátula, reducida y ampliada con filtro, hace de fondo difuminado.
    val blurred = remember(art, style) {
        if (style == 1) art?.let { Bitmap.createScaledBitmap(it, 24, 24, true).asImageBitmap() } else null
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
    if (blurred != null) {
        Image(
            bitmap = blurred, contentDescription = null, modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium
        )
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Bg.copy(alpha = 0.25f), Bg.copy(alpha = 0.92f))))
        )
    } else {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to tint, 0.78f to Bg, 1f to Bg)))
    }
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp).verticalSwipe(onUp = {}, onDown = onBack),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Minimizar", tint = Ice, modifier = Modifier.size(32.dp))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("REPRODUCIENDO DESDE", color = Ice.copy(alpha = 0.7f), fontSize = 10.sp, letterSpacing = 1.4.sp)
                Text(
                    currentTrack?.album ?: "LOQY Music", color = Ice,
                    fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.size(48.dp))
        }
        Spacer(Modifier.height(28.dp))
        if (showLyrics) {
            LyricsPanel(
                lyrics = lyrics,
                positionMs = snapshot.positionMs,
                onSeek = onSeek,
                onAdd = onAddLyrics,
                onRemove = onRemoveLyrics,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f)
            )
        } else {
            ArtBox(
                art,
                Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f)
                    .shadow(24.dp, RoundedCornerShape(8.dp))
                    .horizontalSwipe(onLeft = onNext, onRight = onPrevious),
                shape = RoundedCornerShape(8.dp)
            )
        }
        Spacer(Modifier.height(if (visualizer) 18.dp else 32.dp))
        if (visualizer) {
            DisposableEffect(snapshot.playing, snapshot.mediaId) {
                if (snapshot.playing) Viz.start(PlayerHub.player?.audioSessionId ?: 0)
                onDispose { Viz.stop() }
            }
            VizBars(Modifier.fillMaxWidth().height(36.dp))
            Spacer(Modifier.height(14.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    snapshot.title.ifBlank { "Audio" }, color = Ice,
                    fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    snapshot.artist.ifBlank { "Artista desconocido" }, color = Ice.copy(alpha = 0.7f),
                    fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onFavorite) {
                Icon(
                    if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (isFavorite) "Quitar de Me gusta" else "Me gusta",
                    tint = if (isFavorite) Cyan else Ice, modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        SeekBar(
            progress = progress,
            onChange = { dragged = it },
            onFinish = {
                dragged?.let { seek((it * currentDuration).toLong().coerceIn(0L, currentDuration)) }
                dragged = null
            }
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                timeText(if (dragged != null) (progress * duration).toLong() else snapshot.positionMs),
                color = Ice.copy(alpha = 0.7f), fontSize = 12.sp
            )
            Text(
                if (snapshot.durationMs <= 0L && snapshot.mediaId.startsWith("http")) "EN VIVO" else timeText(snapshot.durationMs),
                color = Ice.copy(alpha = 0.7f), fontSize = 12.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onShuffle) {
                Icon(Icons.Rounded.Shuffle, "Aleatorio", tint = if (snapshot.shuffle) Cyan else Ice,
                    modifier = Modifier.size(26.dp))
            }
            IconButton(onClick = onPrevious, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "Anterior", tint = Ice, modifier = Modifier.size(40.dp))
            }
            PlayButton(
                playing = snapshot.playing, onClick = onTogglePlay, size = 68.dp,
                container = Ice, content = Bg
            )
            IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipNext, "Siguiente", tint = Ice, modifier = Modifier.size(40.dp))
            }
            IconButton(onClick = onRepeat) {
                Icon(
                    if (snapshot.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    "Repetición",
                    tint = if (snapshot.repeat == Player.REPEAT_MODE_OFF) Ice else Cyan,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { showLyrics = !showLyrics }) {
                Icon(Icons.Rounded.Notes, "Letra", tint = if (showLyrics) Cyan else Ice, modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = { showTimer = true }) {
                Icon(Icons.Rounded.Timer, "Temporizador", tint = if (SleepTimer.active) Cyan else Ice, modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = { showEq = true }) {
                Icon(Icons.Rounded.Equalizer, "Ecualizador", tint = Ice, modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = { showQueue = true }) {
                Icon(Icons.Rounded.QueueMusic, "Cola de reproducción", tint = Ice, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    }

    if (showQueue) QueueSheet(
        snapshot = snapshot,
        onJump = onQueueJump,
        onRemove = onQueueRemove,
        onMove = onQueueMove,
        onDismiss = { showQueue = false }
    )
    if (showTimer) SleepTimerSheet(onDismiss = { showTimer = false })
    if (showEq) EqualizerSheet(onDismiss = { showEq = false })
}
