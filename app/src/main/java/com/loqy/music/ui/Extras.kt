package com.loqy.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loqy.music.data.HistoryEntry
import com.loqy.music.data.Track
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Lista que se calcula sola a partir de tus hábitos (agregadas, nunca escuchadas, olvidadas…). */
internal class SmartList(val id: String, val title: String, val subtitle: String, val tracks: List<Track>)

// ------------------------------------------------------------------ Barra de selección múltiple

@Composable
internal fun SelectionBar(
    count: Int,
    onClose: () -> Unit,
    onPlay: () -> Unit,
    onEnqueue: () -> Unit,
    onFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth().background(Panel).statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Cancelar selección", tint = Ice) }
        Text(
            if (count == 1) "1 seleccionada" else "$count seleccionadas",
            modifier = Modifier.weight(1f), color = Ice, fontWeight = FontWeight.Bold, fontSize = 16.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        IconButton(onClick = onPlay) { Icon(Icons.Rounded.PlayArrow, "Reproducir", tint = Ice) }
        IconButton(onClick = onEnqueue) { Icon(Icons.Rounded.QueueMusic, "Añadir a la cola", tint = Ice) }
        IconButton(onClick = onFavorite) { Icon(Icons.Rounded.FavoriteBorder, "Me gusta", tint = Ice) }
        IconButton(onClick = onAddToPlaylist) { Icon(Icons.Rounded.PlaylistAdd, "Agregar a playlist", tint = Ice) }
        IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, "Eliminar del teléfono", tint = Ice) }
    }
}

// ------------------------------------------------------------------ Historial

private class HistoryRow(val track: Track, val timeMs: Long)

private fun dayStart(ms: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ms
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private val dayFormat = SimpleDateFormat("EEEE d 'de' MMMM", Locale("es"))
private val hourFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

private fun dayLabel(ms: Long): String {
    val days = Math.round((dayStart(System.currentTimeMillis()) - dayStart(ms)) / 86_400_000.0)
    return when (days) {
        0L -> "Hoy"
        1L -> "Ayer"
        else -> dayFormat.format(ms).replaceFirstChar { it.uppercase() }
    }
}

@Composable
internal fun HistoryScreen(
    history: List<HistoryEntry>,
    byUri: Map<String, Track>,
    onBack: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onClear: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    val rows = remember(history, byUri) {
        val out = mutableListOf<Any>()
        var lastDay = -1L
        for (entry in history.take(400)) {
            val track = byUri[entry.key] ?: continue
            val day = dayStart(entry.timeMs)
            if (day != lastDay) {
                out.add(dayLabel(entry.timeMs))
                lastDay = day
            }
            out.add(HistoryRow(track, entry.timeMs))
        }
        out
    }
    val queue = remember(rows) { rows.filterIsInstance<HistoryRow>().map { it.track }.distinctBy { it.key } }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 4.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Volver", tint = Ice) }
            Text("Historial", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = Ice)
            if (rows.isNotEmpty()) IconButton(onClick = { confirmClear = true }) {
                Icon(Icons.Rounded.DeleteOutline, "Borrar historial", tint = Muted)
            }
        }
        if (rows.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.History,
                title = "Aún no hay historial",
                text = "Las canciones que escuches aparecerán aquí, ordenadas por día.",
                modifier = Modifier.padding(top = 32.dp)
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(rows) { row ->
                    if (row is String) {
                        Text(
                            row, color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp)
                        )
                    } else if (row is HistoryRow) {
                        Row(
                            Modifier.fillMaxWidth().clickable { onPlay(row.track, queue) }
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtImage(row.track.key, Modifier.size(48.dp), size = 160)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(row.track.title, color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(row.track.artist, color = Muted, fontSize = 13.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(hourFormat.format(row.timeMs), color = Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("¿Borrar el historial?", fontWeight = FontWeight.Bold) },
        text = { Text("Se borra el historial y las fechas de última reproducción. Tus canciones no se tocan.", color = Muted) },
        confirmButton = {
            TextButton(onClick = { confirmClear = false; onClear() }) { Text("Borrar", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar", color = Muted) } }
    )
}

// ------------------------------------------------------------------ Resumen ("Wrapped")

private class WrappedStats(
    val plays: Int,
    val minutes: Long,
    val topTracks: List<Pair<Track, Int>>,
    val topArtists: List<Triple<String, Int, String?>>
)

private fun computeWrapped(history: List<HistoryEntry>, byUri: Map<String, Track>, period: Int): WrappedStats {
    val start = when (period) {
        0 -> Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        1 -> Calendar.getInstance().apply {
            set(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        else -> 0L
    }
    val inRange = history.filter { it.timeMs >= start && byUri.containsKey(it.key) }
    val perTrack = inRange.groupingBy { it.key }.eachCount()
    val topTracks = perTrack.entries.sortedByDescending { it.value }.take(5)
        .mapNotNull { entry -> byUri[entry.key]?.let { it to entry.value } }
    val perArtist = HashMap<String, Int>()
    val artistArt = HashMap<String, String>()
    var totalMs = 0L
    for ((key, count) in perTrack) {
        val track = byUri[key] ?: continue
        perArtist[track.artist] = (perArtist[track.artist] ?: 0) + count
        if (!artistArt.containsKey(track.artist)) artistArt[track.artist] = track.key
        totalMs += track.durationMs * count
    }
    val topArtists = perArtist.entries.sortedByDescending { it.value }.take(5)
        .map { Triple(it.key, it.value, artistArt[it.key]) }
    return WrappedStats(inRange.size, totalMs / 60_000L, topTracks, topArtists)
}

@Composable
internal fun WrappedScreen(history: List<HistoryEntry>, byUri: Map<String, Track>, onBack: () -> Unit) {
    var period by remember { mutableIntStateOf(0) }
    val stats = remember(history, byUri, period) { computeWrapped(history, byUri, period) }
    val periodName = when (period) { 0 -> "este mes"; 1 -> "este año"; else -> "en total" }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Volver", tint = Ice) }
                Text("Tu resumen", style = MaterialTheme.typography.titleLarge, color = Ice)
            }
        }
        item {
            LazyRow(
                Modifier.padding(top = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(listOf("Este mes", "Este año", "Todo")) { label ->
                    val index = when (label) { "Este mes" -> 0; "Este año" -> 1; else -> 2 }
                    FilterChip(
                        selected = period == index,
                        onClick = { period = index },
                        label = { Text(label, fontWeight = FontWeight.SemiBold) },
                        shape = CircleShape,
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Cyan, selectedLabelColor = Bg,
                            containerColor = Raised, labelColor = Ice
                        )
                    )
                }
            }
        }
        if (stats.plays == 0) {
            item {
                EmptyState(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Todavía no hay datos $periodName",
                    text = "Escucha música y aquí verás tus canciones y artistas favoritos.",
                    modifier = Modifier.padding(top = 32.dp)
                )
            }
        } else {
            item {
                Box(
                    Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(Lagoon, Navy))).padding(22.dp)
                ) {
                    Column {
                        Text("Escuchaste $periodName", color = OnDark.copy(alpha = 0.8f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text("${stats.plays}", color = OnDark, fontSize = 56.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            if (stats.plays == 1) "reproducción" else "reproducciones",
                            color = OnDark, fontSize = 16.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(14.dp))
                        val hours = stats.minutes / 60
                        Text(
                            if (hours > 0) "Unas $hours h ${stats.minutes % 60} min de música"
                            else "Unos ${stats.minutes} min de música",
                            color = OnDark.copy(alpha = 0.85f), fontSize = 14.sp
                        )
                    }
                }
            }
            item { SectionHeader("Tus canciones top") }
            item { Spacer(Modifier.height(8.dp)) }
            items(stats.topTracks.withIndex().toList()) { (index, pair) ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${index + 1}", color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(30.dp))
                    ArtImage(pair.first.key, Modifier.size(48.dp), size = 160)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(pair.first.title, color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(pair.first.artist, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${pair.second}×", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
            item { SectionHeader("Tus artistas top") }
            item { Spacer(Modifier.height(8.dp)) }
            items(stats.topArtists.withIndex().toList()) { (index, artist) ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${index + 1}", color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(30.dp))
                    ArtImage(artist.third, Modifier.size(48.dp), size = 160, shape = CircleShape, placeholder = Icons.Rounded.Person)
                    Spacer(Modifier.width(12.dp))
                    Text(artist.first, color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${artist.second}×", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            item {
                Text(
                    "Se calcula con tu historial guardado en este teléfono (hasta unas 2000 reproducciones recientes).",
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Duplicados

private fun normalized(value: String): String = value.lowercase().filter { it.isLetterOrDigit() }

@Composable
internal fun DuplicatesScreen(
    tracks: List<Track>,
    onBack: () -> Unit,
    onHide: (Collection<String>) -> Unit
) {
    val groups = remember(tracks) {
        tracks.groupBy { normalized(it.title) + "|" + normalized(it.artist) + "|" + (it.durationMs / 3000L) }
            .values.filter { it.size > 1 && normalized(it.first().title).isNotEmpty() }
            .sortedBy { it.first().title.lowercase() }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Column(Modifier.statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Volver", tint = Ice) }
                    Text("Canciones duplicadas", style = MaterialTheme.typography.titleLarge, color = Ice)
                }
                Text(
                    "Ocultar quita la copia de LOQY Music, pero no borra el archivo de tu teléfono. " +
                        "Puedes volver a mostrarlas desde Ajustes.",
                    color = Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp, top = 4.dp)
                )
            }
        }
        if (groups.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.CheckCircle,
                    title = "No hay duplicados",
                    text = "No encontramos canciones repetidas con el mismo título, artista y duración.",
                    modifier = Modifier.padding(top = 32.dp)
                )
            }
        } else {
            items(groups, key = { group -> group.first().key }) { group ->
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(group.first().title, color = Ice, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${group.first().artist} · ${group.size} copias", color = Muted, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    group.forEach { track ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            ArtImage(track.key, Modifier.size(40.dp), size = 160)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (track.folder.isBlank()) "Sin carpeta" else track.folder,
                                    color = Ice, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(timeText(track.durationMs), color = Muted, fontSize = 12.sp)
                            }
                            TextButton(onClick = { onHide(listOf(track.key)) }) {
                                Text("Ocultar", color = Cyan, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    TextButton(onClick = { onHide(group.drop(1).map { it.key }) }) {
                        Text("Dejar solo una copia", color = Muted)
                    }
                }
            }
        }
    }
}


// ------------------------------------------------------------------ Estadísticas

@Composable
private fun BarsChart(values: List<Int>, labels: List<String>, modifier: Modifier = Modifier) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { index, value ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight(0.78f * value / max + 0.02f)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (value == max && value > 0) Cyan else Cyan.copy(alpha = 0.45f))
                )
                Text(labels.getOrElse(index) { "" }, color = Muted, fontSize = 9.sp, maxLines = 1)
            }
        }
    }
}

private class StatsData(
    val hours: List<Int>, val weekdays: List<Int>, val current: Int, val best: Int,
    val peakHour: Int?, val topMonth: List<Pair<String, Int>>
)

@Composable
internal fun StatsScreen(history: List<HistoryEntry>, byUri: Map<String, Track>, onBack: () -> Unit) {
    val stats = remember(history, byUri) {
        val hours = IntArray(24)
        val weekdays = IntArray(7) // 0 = lunes
        val days = HashSet<Long>()
        val monthStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val monthArtists = HashMap<String, Int>()
        val cal = Calendar.getInstance()
        for (entry in history) {
            cal.timeInMillis = entry.timeMs
            hours[cal.get(Calendar.HOUR_OF_DAY)]++
            weekdays[(cal.get(Calendar.DAY_OF_WEEK) + 5) % 7]++
            days.add(dayStart(entry.timeMs))
            if (entry.timeMs >= monthStart) byUri[entry.key]?.let { monthArtists[it.artist] = (monthArtists[it.artist] ?: 0) + 1 }
        }
        val dayMs = 24L * 3600_000L
        val today = dayStart(System.currentTimeMillis())
        var current = 0
        var cursor = if (today in days) today else today - dayMs
        while (cursor in days) { current++; cursor -= dayMs }
        var best = 0
        var run = 0
        var previous = -1L
        for (d in days.sorted()) {
            run = if (previous >= 0 && d - previous == dayMs) run + 1 else 1
            best = maxOf(best, run)
            previous = d
        }
        val peakHour = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0 }
        StatsData(
            hours.toList(), weekdays.toList(), current, best, peakHour,
            monthArtists.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
        )
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Volver", tint = Ice) }
                Text("Estadísticas", style = MaterialTheme.typography.titleLarge, color = Ice)
            }
        }
        if (history.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.BarChart,
                    title = "Todavía no hay datos",
                    text = "Escucha música unos días y aquí verás cuándo y qué escuchas más.",
                    modifier = Modifier.padding(top = 32.dp)
                )
            }
        } else {
            item {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf("Racha actual" to "${stats.current} días", "Mejor racha" to "${stats.best} días").forEach { (label, value) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Raised).padding(16.dp)) {
                            Text(label, color = Muted, fontSize = 12.sp)
                            Text(value, color = Ice, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
            item {
                SectionHeader("¿A qué hora escuchas más?")
                Spacer(Modifier.height(8.dp))
                Column(Modifier.padding(horizontal = 16.dp)) {
                    BarsChart(stats.hours, stats.hours.indices.map { if (it % 3 == 0) "$it" else "" })
                    stats.peakHour?.let {
                        Text("Tu hora fuerte son las %02d:00.".format(it), color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            item {
                Spacer(Modifier.height(24.dp))
                SectionHeader("¿Qué días escuchas más?")
                Spacer(Modifier.height(8.dp))
                Column(Modifier.padding(horizontal = 16.dp)) {
                    BarsChart(stats.weekdays, listOf("L", "M", "X", "J", "V", "S", "D"))
                }
            }
            item {
                Spacer(Modifier.height(24.dp))
                SectionHeader("Artistas del mes")
                Spacer(Modifier.height(8.dp))
            }
            if (stats.topMonth.isEmpty()) item {
                Text("Este mes todavía no hay reproducciones.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
            } else items(stats.topMonth.withIndex().toList()) { (index, entry) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}", color = Cyan, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(30.dp))
                    Text(entry.first, color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${entry.second}×", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
