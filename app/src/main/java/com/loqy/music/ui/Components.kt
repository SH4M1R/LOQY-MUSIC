package com.loqy.music.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loqy.music.data.Track

/** Id de la canción que suena ahora; permite resaltar su fila sin pasar parámetros por todas las pantallas. */
internal val LocalCurrentMedia = compositionLocalOf { "" }

/** Acciones extra del menú ⋮ de cada canción (siguiente, cola, editar). */
internal class TrackActions(
    val playNext: (Track) -> Unit,
    val enqueue: (Track) -> Unit,
    val edit: (Track) -> Unit,
    val share: (Track) -> Unit,
    val delete: (Track) -> Unit,
    val info: (Track) -> Unit,
    val trim: (Track) -> Unit,
    val radio: (Track) -> Unit = {}
)

/** Selección múltiple: mantén pulsada una canción para empezar; después toca para sumar o quitar. */
internal class SelectionState(val selected: Set<String>, val toggle: (String) -> Unit) {
    val active: Boolean get() = selected.isNotEmpty()
}

internal val LocalSelection = compositionLocalOf<SelectionState?> { null }

internal val LocalTrackActions = compositionLocalOf<TrackActions?> { null }

internal fun folderLabel(path: String): String =
    path.trimEnd('/').substringAfterLast('/').ifBlank { "Sin carpeta" }

internal fun timeText(ms: Long): String {
    val sec = ms.coerceAtLeast(0L) / 1000L
    return if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60)
    else "%d:%02d".format(sec / 60, sec % 60)
}

@Composable
internal fun ArtBox(
    bitmap: Bitmap?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(4.dp),
    placeholder: ImageVector = Icons.Rounded.MusicNote
) {
    Box(modifier.clip(shape).background(Raised), contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            val image = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(placeholder, null, tint = Muted, modifier = Modifier.fillMaxSize(0.42f))
        }
    }
}

@Composable
internal fun ArtImage(
    mediaId: String?,
    modifier: Modifier = Modifier,
    size: Int = 192,
    shape: Shape = RoundedCornerShape(4.dp),
    placeholder: ImageVector = Icons.Rounded.MusicNote
) {
    val bitmap by rememberArt(mediaId, size)
    ArtBox(bitmap, modifier, shape, placeholder)
}

@Composable
internal fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title, modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium, color = Ice,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (actionLabel != null) {
            Text(
                actionLabel,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelMedium, color = Muted
            )
        }
    }
}

@Composable
internal fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {}
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = Muted, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ice, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center)
        if (actionLabel != null) {
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onAction,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Bg),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp)
            ) { Text(actionLabel, fontWeight = FontWeight.Bold) }
        }
        if (secondaryLabel != null) {
            TextButton(onClick = onSecondary) { Text(secondaryLabel, color = Muted) }
        }
    }
}

/** Botón circular de reproducir / pausar (cian en listas, claro en el reproductor). */
@Composable
internal fun PlayButton(
    playing: Boolean,
    onClick: () -> Unit,
    size: Dp,
    container: Color = Cyan,
    content: Color = Bg
) {
    Box(
        Modifier.size(size).clip(CircleShape).background(container).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (playing) "Pausar" else "Reproducir",
            tint = content, modifier = Modifier.size(size * 0.58f)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TrackRow(
    track: Track,
    favorite: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    onAdd: () -> Unit,
    onRemove: (() -> Unit)? = null
) {
    var menu by remember { mutableStateOf(false) }
    val active = LocalCurrentMedia.current == track.key
    val actions = LocalTrackActions.current
    val selection = LocalSelection.current
    val picked = selection?.selected?.contains(track.key) == true
    Row(
        Modifier.fillMaxWidth()
            .background(if (picked) Cyan.copy(alpha = 0.16f) else Color.Transparent)
            .combinedClickable(
                onClick = { if (selection != null && selection.active) selection.toggle(track.key) else onClick() },
                onLongClick = { selection?.toggle(track.key) }
            )
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtImage(track.key, Modifier.size(48.dp), size = 160)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title, color = if (active) Cyan else Ice,
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (favorite) {
                    Icon(Icons.Rounded.Favorite, "Me gusta", tint = Cyan, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    "${track.artist} · ${timeText(track.durationMs)}",
                    modifier = Modifier.weight(1f, fill = false),
                    color = Muted, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (selection != null && selection.active) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    if (picked) "Seleccionada" else "No seleccionada",
                    tint = if (picked) Cyan else Muted
                )
            }
        } else Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, "Opciones", tint = Muted)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(if (favorite) "Quitar de Me gusta" else "Me gusta") },
                    leadingIcon = {
                        Icon(
                            if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null,
                            tint = if (favorite) Cyan else Muted
                        )
                    },
                    onClick = { onFavorite(); menu = false }
                )
                if (actions != null) {
                    DropdownMenuItem(
                        text = { Text("Reproducir a continuación") },
                        leadingIcon = { Icon(Icons.Rounded.SkipNext, null, tint = Muted) },
                        onClick = { actions.playNext(track); menu = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Añadir a la cola") },
                        leadingIcon = { Icon(Icons.Rounded.QueueMusic, null, tint = Muted) },
                        onClick = { actions.enqueue(track); menu = false }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Agregar a playlist") },
                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, tint = Muted) },
                    onClick = { onAdd(); menu = false }
                )
                if (actions != null) DropdownMenuItem(
                    text = { Text("Iniciar radio de esta canción") },
                    leadingIcon = { Icon(Icons.Rounded.Radio, null, tint = Muted) },
                    onClick = { actions.radio(track); menu = false }
                )
                if (actions != null) DropdownMenuItem(
                    text = { Text("Compartir") },
                    leadingIcon = { Icon(Icons.Rounded.Share, null, tint = Muted) },
                    onClick = { actions.share(track); menu = false }
                )
                if (actions != null) DropdownMenuItem(
                    text = { Text("Etiquetas y valoración") },
                    leadingIcon = { Icon(Icons.Rounded.LocalOffer, null, tint = Muted) },
                    onClick = { actions.info(track); menu = false }
                )
                if (actions != null) DropdownMenuItem(
                    text = { Text("Recortar audio") },
                    leadingIcon = { Icon(Icons.Rounded.ContentCut, null, tint = Muted) },
                    onClick = { actions.trim(track); menu = false }
                )
                if (actions != null) DropdownMenuItem(
                    text = { Text("Editar información") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = Muted) },
                    onClick = { actions.edit(track); menu = false }
                )
                if (actions != null) DropdownMenuItem(
                    text = { Text("Eliminar del teléfono", color = Cyan) },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = Cyan) },
                    onClick = { actions.delete(track); menu = false }
                )
                if (onRemove != null) DropdownMenuItem(
                    text = { Text("Quitar de esta playlist") },
                    leadingIcon = { Icon(Icons.Rounded.RemoveCircleOutline, null, tint = Muted) },
                    onClick = { onRemove(); menu = false }
                )
            }
        }
    }
}

/** Fila de álbum / artista / playlist con carátula cuadrada (o circular para artistas). */
@Composable
internal fun GroupRow(
    title: String,
    subtitle: String,
    artKey: String?,
    circle: Boolean,
    placeholder: ImageVector,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtImage(
            artKey, Modifier.size(56.dp), size = 192,
            shape = if (circle) CircleShape else RoundedCornerShape(4.dp),
            placeholder = placeholder
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Muted, fontSize = 13.sp, maxLines = 1)
        }
    }
}


/** Índice lateral A-Z: toca o arrastra para saltar a una letra. */
@Composable
internal fun AlphabetIndex(letters: List<Char>, onPick: (Char) -> Unit, modifier: Modifier = Modifier) {
    val pick by rememberUpdatedState(onPick)
    Column(
        modifier.width(26.dp).clip(RoundedCornerShape(13.dp)).background(Bg.copy(alpha = 0.55f))
            .pointerInput(letters) {
                detectTapGestures { offset ->
                    val i = (offset.y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                    pick(letters[i])
                }
            }
            .pointerInput(letters) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    val i = (change.position.y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                    pick(letters[i])
                }
            },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        letters.forEach { letter ->
            Text(letter.toString(), color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}
