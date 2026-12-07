package com.loqy.music.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loqy.music.PlaybackSnapshot
import com.loqy.music.playback.AudioFx
import com.loqy.music.playback.DjLoqy
import com.loqy.music.playback.DjMode
import com.loqy.music.playback.SleepTimer
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LoqySheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Panel
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp), content = content)
    }
}

@Composable
private fun SheetTitle(text: String, subtitle: String? = null) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Ice)
        if (subtitle != null) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SheetOption(label: String, highlighted: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        color = if (highlighted) Cyan else Ice,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold
    )
}

// ------------------------------------------------------------------ Cola de reproducción

@Composable
internal fun QueueSheet(
    snapshot: PlaybackSnapshot,
    onJump: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    LoqySheet(onDismiss) {
        SheetTitle("Cola de reproducción", "${snapshot.queue.size} en la cola")
        val queue = snapshot.queue
        if (queue.isEmpty()) {
            Text("No hay nada en la cola.", color = Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp))
        } else {
            val listState = rememberLazyListState()
            LaunchedEffect(Unit) {
                if (snapshot.queueIndex in queue.indices) listState.scrollToItem(snapshot.queueIndex)
            }
            LazyColumn(Modifier.heightIn(max = 480.dp), state = listState) {
                itemsIndexed(queue) { index, entry ->
                    val active = index == snapshot.queueIndex
                    Row(
                        Modifier.fillMaxWidth().clickable { onJump(index) }
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtImage(entry.mediaId, Modifier.size(44.dp), size = 160)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.title.ifBlank { "Audio" }, color = if (active) Cyan else Ice,
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                entry.artist.ifBlank { "Artista desconocido" }, color = Muted, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onMove(index, index - 1) }, enabled = index > 0, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowUp, "Subir", tint = if (index > 0) Ice else SoftBorder)
                        }
                        IconButton(onClick = { onMove(index, index + 1) }, enabled = index < queue.lastIndex, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Bajar", tint = if (index < queue.lastIndex) Ice else SoftBorder)
                        }
                        IconButton(onClick = { onRemove(index) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.Close, "Quitar de la cola", tint = Muted)
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ DJ LOQY

@Composable
internal fun DjSheet(
    tagNames: List<String>,
    online: Boolean,
    onPick: (DjMode) -> Unit,
    onPickTag: (String) -> Unit,
    onAsk: (String) -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit
) {
    var request by remember { mutableStateOf("") }
    LoqySheet(onDismiss) {
        SheetTitle(
            "DJ LOQY",
            if (DjLoqy.active) "Al aire · ${DjLoqy.mode.label}" else "Elige qué set quieres que te ponga"
        )
        if (DjLoqy.active && DjLoqy.lastLine.isNotBlank()) {
            Text(
                "“${DjLoqy.lastLine}”", color = Muted, fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }
        Row(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = request, onValueChange = { request = it.take(80) }, singleLine = true,
                placeholder = { Text("Pídele algo: “algo tranquilo”, “para entrenar”…", color = Muted, fontSize = 13.sp) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Cyan, unfocusedBorderColor = SoftBorder, cursorColor = Cyan
                )
            )
            TextButton(enabled = request.isNotBlank(), onClick = { onAsk(request) }) {
                Text("Pedir", fontWeight = FontWeight.Bold)
            }
        }
        if (tagNames.isNotEmpty()) {
            Text(
                "Por estado de ánimo", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 6.dp)
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(tagNames) { _, tag ->
                    FilterChip(
                        selected = false, onClick = { onPickTag(tag) },
                        label = { Text(tag, fontWeight = FontWeight.SemiBold) },
                        shape = CircleShape, border = null,
                        colors = FilterChipDefaults.filterChipColors(containerColor = Raised, labelColor = Ice)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        DjMode.entries.filter { online || !it.online }.forEach { option ->
            Column(
                Modifier.fillMaxWidth().clickable { onPick(option) }.padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    option.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = if (DjLoqy.active && DjLoqy.mode == option) Cyan else Ice
                )
                Text(option.desc, color = Muted, fontSize = 12.sp)
            }
        }
        if (DjLoqy.active) SheetOption("Terminar el set", highlighted = true, onClick = onStop)
    }
}

// ------------------------------------------------------------------ Temporizador de apagado

@Composable
internal fun SleepTimerSheet(onDismiss: () -> Unit) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    LoqySheet(onDismiss) {
        val subtitle = when {
            SleepTimer.endAtMs > 0L -> "Se pausará en ${timeText((SleepTimer.endAtMs - now).coerceAtLeast(0L))}"
            SleepTimer.atEndOfTrack -> "Se pausará al terminar la canción actual"
            SleepTimer.songsLeft > 0 -> "Se pausará en ${SleepTimer.songsLeft} canciones"
            else -> "La música se pausará sola"
        }
        SheetTitle("Temporizador de apagado", subtitle)
        listOf(15, 30, 45, 60, 90).forEach { minutes ->
            SheetOption("$minutes minutos") {
                SleepTimer.startMinutes(minutes)
                onDismiss()
            }
        }
        SheetOption("Al terminar la canción", highlighted = SleepTimer.atEndOfTrack) {
            SleepTimer.startEndOfTrack()
            onDismiss()
        }
        listOf(3, 5, 10).forEach { n ->
            SheetOption("Después de $n canciones", highlighted = SleepTimer.songsLeft == n) {
                SleepTimer.startSongs(n)
                onDismiss()
            }
        }
        if (SleepTimer.active) {
            SheetOption("Desactivar temporizador", highlighted = true) {
                SleepTimer.cancel()
                onDismiss()
            }
        }
    }
}

// ------------------------------------------------------------------ Ecualizador

private fun bandLabel(hz: Int): String = if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz"

@Composable
internal fun EqualizerSheet(onDismiss: () -> Unit) {
    LoqySheet(onDismiss) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Ecualizador", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Ice)
            if (AudioFx.available) {
                Switch(
                    checked = AudioFx.enabled,
                    onCheckedChange = { AudioFx.enable(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Ice, checkedTrackColor = Cyan,
                        uncheckedThumbColor = Muted, uncheckedTrackColor = Raised,
                        uncheckedBorderColor = SoftBorder
                    )
                )
            }
        }
        if (AudioFx.available) {
            Text(
                "Perfil guardado para: ${AudioFx.routeLabel}",
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
            )
        }
        if (!AudioFx.available) {
            Text(
                "El ecualizador aún no está disponible. Reproduce una canción y vuelve a abrir esta pantalla; " +
                    "si sigue igual, tu dispositivo no lo admite.",
                color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        } else {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                if (AudioFx.presets.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(AudioFx.presets.toList()) { index, name ->
                            FilterChip(
                                selected = AudioFx.activePreset == index,
                                onClick = { AudioFx.applyPreset(index) },
                                label = { Text(name, fontWeight = FontWeight.SemiBold) },
                                shape = CircleShape,
                                border = null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Cyan, selectedLabelColor = Bg,
                                    containerColor = Raised, labelColor = Ice
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                val sliderColors = SliderDefaults.colors(
                    thumbColor = Cyan, activeTrackColor = Cyan, inactiveTrackColor = SoftBorder
                )
                if (AudioFx.maxLevel > AudioFx.minLevel) {
                    AudioFx.levels.forEachIndexed { index, level ->
                        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                bandLabel(AudioFx.freqs.getOrElse(index) { 0 }),
                                modifier = Modifier.width(64.dp), color = Muted, fontSize = 12.sp
                            )
                            Slider(
                                value = level.toFloat(),
                                onValueChange = { AudioFx.changeBand(index, it.roundToInt()) },
                                valueRange = AudioFx.minLevel.toFloat()..AudioFx.maxLevel.toFloat(),
                                colors = sliderColors,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${level / 100} dB", modifier = Modifier.width(48.dp),
                                color = Muted, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End
                            )
                        }
                    }
                }
                if (AudioFx.bassSupported) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Graves", modifier = Modifier.width(64.dp), color = Ice, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Slider(
                            value = AudioFx.bassStrength.toFloat(),
                            onValueChange = { AudioFx.changeBass(it.roundToInt()) },
                            valueRange = 0f..1000f,
                            colors = sliderColors,
                            modifier = Modifier.weight(1f)
                        )
                        Text("${AudioFx.bassStrength / 10}%", modifier = Modifier.width(48.dp), color = Muted, fontSize = 12.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
            }
        }
    }
}
