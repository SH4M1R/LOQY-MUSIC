package com.loqy.music.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import com.loqy.music.data.Online
import com.loqy.music.data.YouTube
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loqy.music.data.AlarmConfig
import com.loqy.music.data.MusicPlaylist
import com.loqy.music.data.Track
import com.loqy.music.data.TrackEdit
import com.loqy.music.playback.Viz
import kotlin.math.roundToInt

// ------------------------------------------------------------------ Visualizador

@Composable
internal fun VizBars(modifier: Modifier = Modifier) {
    val bars = Viz.bars
    val color = Cyan
    Canvas(modifier) {
        val count = Viz.BAR_COUNT
        val gap = 4.dp.toPx()
        val barWidth = (size.width - gap * (count - 1)) / count
        for (i in 0 until count) {
            val level = bars.getOrElse(i) { 0f }.coerceIn(0f, 1f)
            val h = maxOf(3.dp.toPx(), size.height * level)
            drawRoundRect(
                color = color.copy(alpha = 0.55f + 0.45f * level),
                topLeft = Offset(i * (barWidth + gap), size.height - h),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2, barWidth / 2)
            )
        }
    }
}

// ------------------------------------------------------------------ Etiquetas y valoración

@Composable
internal fun TrackInfoDialog(
    track: Track,
    tagNames: List<String>,
    selectedTags: Set<String>,
    rating: Int,
    djBanned: Boolean,
    onTags: (Set<String>) -> Unit,
    onRating: (Int) -> Unit,
    onToggleDjBan: () -> Unit,
    onAddTag: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newTag by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(track.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("Valoración", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row {
                    for (star in 1..5) {
                        IconButton(onClick = { onRating(if (rating == star) 0 else star) }, modifier = Modifier.size(44.dp)) {
                            Icon(
                                if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                "$star estrellas", tint = if (star <= rating) Cyan else Muted
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Etiquetas y estados de ánimo", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                tagNames.chunked(3).forEach { rowTags ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                        rowTags.forEach { tag ->
                            val on = tag in selectedTags
                            FilterChip(
                                selected = on,
                                onClick = { onTags(if (on) selectedTags - tag else selectedTags + tag) },
                                label = { Text(tag, fontWeight = FontWeight.SemiBold, maxLines = 1) },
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newTag, onValueChange = { newTag = it.take(24) }, singleLine = true,
                        placeholder = { Text("Nueva etiqueta", color = Muted) },
                        shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Cyan, unfocusedBorderColor = SoftBorder, cursorColor = Cyan
                        )
                    )
                    TextButton(
                        enabled = newTag.isNotBlank(),
                        onClick = { onAddTag(newTag); newTag = "" }
                    ) { Text("Añadir", fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onToggleDjBan).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("No usar en DJ LOQY", color = Ice, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("El DJ nunca la elegirá en sus sets", color = Muted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = djBanned, onCheckedChange = { onToggleDjBan() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Ice, checkedTrackColor = Cyan,
                            uncheckedThumbColor = Muted, uncheckedTrackColor = Raised,
                            uncheckedBorderColor = SoftBorder
                        )
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Listo", fontWeight = FontWeight.Bold) } }
    )
}

// ------------------------------------------------------------------ Limpieza de títulos

@Composable
internal fun CleanupScreen(
    fixes: List<Pair<Track, TrackEdit>>,
    onBack: () -> Unit,
    onApply: (List<TrackEdit>) -> Unit
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Column(Modifier.statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Volver", tint = Ice) }
                    Text("Limpiar títulos", style = MaterialTheme.typography.titleLarge, color = Ice)
                }
                Text(
                    "Quita “(Official Video)”, “[HD]”, números iniciales y guiones bajos, y separa “Artista - Título” " +
                        "cuando falta el artista. Solo cambia cómo se ve en LOQY; tus archivos no se tocan.",
                    color = Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 12.dp)
                )
            }
        }
        if (fixes.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = "Tus títulos ya están limpios",
                    text = "No encontré nombres con etiquetas de descarga que limpiar.",
                    modifier = Modifier.padding(top = 24.dp)
                )
            }
        } else {
            item {
                Button(
                    onClick = { onApply(fixes.map { it.second }) },
                    modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Bg)
                ) { Text("Aplicar a ${fixes.size} canciones", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(12.dp))
            }
            items(fixes.take(150), key = { it.first.key }) { (track, edit) ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(
                        "${track.title} · ${track.artist}", color = Muted, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "→ ${edit.title} · ${edit.artist}", color = Ice, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (fixes.size > 150) item {
                Text(
                    "…y ${fixes.size - 150} más.", color = Muted, fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Recortar audio

@Composable
internal fun TrimScreen(
    track: Track,
    onBack: () -> Unit,
    onPreview: (Long, Long) -> Unit,
    onSave: (Long, Long, String) -> Unit
) {
    val total = track.durationMs.coerceAtLeast(2_000L)
    var start by remember(track.key) { mutableFloatStateOf(0f) }
    var end by remember(track.key) { mutableFloatStateOf(total.toFloat()) }
    var name by remember(track.key) { mutableStateOf(track.title + " (recorte)") }
    val sliderColors = SliderDefaults.colors(thumbColor = Cyan, activeTrackColor = Cyan, inactiveTrackColor = SoftBorder)

    Column(Modifier.fillMaxSize().padding(bottom = 24.dp)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Volver", tint = Ice) }
            Text("Recortar audio", style = MaterialTheme.typography.titleLarge, color = Ice)
        }
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtImage(track.key, Modifier.size(64.dp), size = 192)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(track.title, color = Ice, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${track.artist} · ${timeText(total)}", color = Muted, fontSize = 13.sp)
            }
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("Inicio: ${timeText(start.toLong())}", color = Ice, fontWeight = FontWeight.SemiBold)
            Slider(
                value = start, onValueChange = { start = it.coerceAtMost(end - 1000f) },
                valueRange = 0f..total.toFloat(), colors = sliderColors
            )
            Text("Fin: ${timeText(end.toLong())}", color = Ice, fontWeight = FontWeight.SemiBold)
            Slider(
                value = end, onValueChange = { end = it.coerceAtLeast(start + 1000f) },
                valueRange = 0f..total.toFloat(), colors = sliderColors
            )
            Text(
                "Duración del recorte: ${timeText((end - start).toLong())}",
                color = Muted, fontSize = 13.sp
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(80) }, singleLine = true,
                label = { Text("Nombre del archivo nuevo") },
                shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Cyan, unfocusedBorderColor = SoftBorder, cursorColor = Cyan, focusedLabelColor = Cyan
                )
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onPreview(start.toLong(), end.toLong()) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PlayArrow, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Probar")
                }
                Button(
                    onClick = { onSave(start.toLong(), end.toLong(), name) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Bg)
                ) {
                    Icon(Icons.Rounded.ContentCut, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Guardar", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "Se guarda como archivo nuevo en Música/LOQY, sin tocar el original. Funciona con MP3 y M4A/AAC en " +
                    "Android 10 o superior. Para usarlo como tono de llamada, elígelo luego en Ajustes de Android.",
                color = Muted, fontSize = 12.sp
            )
        }
    }
}

// ------------------------------------------------------------------ Despertador

@Composable
internal fun AlarmScreen(
    config: AlarmConfig,
    playlists: List<MusicPlaylist>,
    onChange: (AlarmConfig) -> Unit,
    onBack: () -> Unit
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = Cyan, selectedLabelColor = Bg, containerColor = Raised, labelColor = Ice
    )
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Volver", tint = Ice) }
            Text("Despertador", style = MaterialTheme.typography.titleLarge, color = Ice)
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Despertar con música", color = Ice, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text("La música empieza bajito y sube sola.", color = Muted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = config.enabled, onCheckedChange = { onChange(config.copy(enabled = it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Ice, checkedTrackColor = Cyan,
                            uncheckedThumbColor = Muted, uncheckedTrackColor = Raised,
                            uncheckedBorderColor = SoftBorder
                        )
                    )
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = { onChange(config.copy(hour = (config.hour + 1) % 24)) }) {
                            Icon(Icons.Rounded.KeyboardArrowUp, "Más horas", tint = Ice)
                        }
                        Text("%02d".format(config.hour), color = Ice, fontSize = 56.sp, fontWeight = FontWeight.ExtraBold)
                        IconButton(onClick = { onChange(config.copy(hour = (config.hour + 23) % 24)) }) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Menos horas", tint = Ice)
                        }
                    }
                    Text(":", color = Ice, fontSize = 48.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 8.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = { onChange(config.copy(minute = (config.minute + 5) % 60)) }) {
                            Icon(Icons.Rounded.KeyboardArrowUp, "Más minutos", tint = Ice)
                        }
                        Text("%02d".format(config.minute), color = Ice, fontSize = 56.sp, fontWeight = FontWeight.ExtraBold)
                        IconButton(onClick = { onChange(config.copy(minute = (config.minute + 55) % 60)) }) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Menos minutos", tint = Ice)
                        }
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().clickable { onChange(config.copy(weekdaysOnly = !config.weekdaysOnly)) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Solo de lunes a viernes", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Switch(
                        checked = config.weekdaysOnly, onCheckedChange = { onChange(config.copy(weekdaysOnly = it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Ice, checkedTrackColor = Cyan,
                            uncheckedThumbColor = Muted, uncheckedTrackColor = Raised,
                            uncheckedBorderColor = SoftBorder
                        )
                    )
                }
            }
            item {
                Text(
                    "Qué suena", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp)
                )
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(config.source == "fav", { onChange(config.copy(source = "fav")) },
                            { Text("Mis favoritas", fontWeight = FontWeight.SemiBold) }, shape = CircleShape, border = null, colors = chipColors)
                    }
                    item {
                        FilterChip(config.source == "mix", { onChange(config.copy(source = "mix")) },
                            { Text("Mezcla de todo", fontWeight = FontWeight.SemiBold) }, shape = CircleShape, border = null, colors = chipColors)
                    }
                    items(playlists, key = { it.id }) { playlist ->
                        FilterChip(config.source == "pl:${playlist.id}", { onChange(config.copy(source = "pl:${playlist.id}")) },
                            { Text(playlist.name, fontWeight = FontWeight.SemiBold, maxLines = 1) }, shape = CircleShape, border = null, colors = chipColors)
                    }
                }
            }
            item {
                Text(
                    "Usa la alarma del sistema, así que suena aunque la app esté cerrada. Si tu teléfono ahorra batería " +
                        "agresivamente (Xiaomi, Huawei, Samsung…), permite que LOQY Music funcione sin restricciones. " +
                        "Prueba el despertador un par de minutos antes la primera vez.",
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Internet (diseño tipo Spotify)

private val genreIcons = listOf(
    Icons.Rounded.MusicNote, Icons.Rounded.GraphicEq, Icons.Rounded.Bolt, Icons.Rounded.Mic,
    Icons.Rounded.NightsStay, Icons.Rounded.Cloud, Icons.Rounded.LibraryMusic, Icons.Rounded.WbSunny,
    Icons.Rounded.Headphones, Icons.Rounded.Album
)
private val genreColors = listOf(Teal, Blue, Navy, Lagoon, Steel)

@Composable
private fun GenreCard(label: String, index: Int, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val base = genreColors[index % genreColors.size]
    Box(
        modifier.height(96.dp).clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(listOf(base, base.copy(alpha = 0.65f))))
            .clickable(onClick = onClick)
    ) {
        Text(
            label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 12.dp, end = 56.dp)
        )
        Icon(
            icon, null, tint = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 6.dp, y = 4.dp).size(60.dp).rotate(22f)
        )
    }
}

@Composable
private fun OnlineRow(track: Track, tab: Int, fav: Boolean, onClick: () -> Unit, onFav: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtImage(track.key, Modifier.size(52.dp), size = 160)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = Ice, fontSize = 16.sp, fontWeight = FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (tab == 1) listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · ")
                else "${track.artist} · ${timeText(track.durationMs)}",
                color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        run {
            IconButton(onClick = onFav) {
                Icon(
                    if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    if (fav) "Quitar de favoritas" else "Guardar como favorita",
                    tint = if (fav) Cyan else Muted
                )
            }
        }
    }
}

@Composable
internal fun OnlineScreen(
    startTab: Int,
    enabled: Boolean,
    hasClientId: Boolean,
    radioFavs: List<Track>,
    initialQuery: String,
    onSaveAsPlaylist: (String, List<Track>) -> Unit,
    onFetch: (String, String, String, (List<Track>, String?) -> Unit) -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onToggleRadioFav: (Track) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    val focus = LocalFocusManager.current
    var tab by remember { mutableIntStateOf(startTab.coerceIn(0, 1)) }
    var query by remember { mutableStateOf("") }
    var popular by remember { mutableStateOf<List<Track>>(emptyList()) }
    var results by remember { mutableStateOf<List<Track>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showFavs by remember { mutableStateOf(false) }
    val kind = if (tab == 0) "youtube" else "radio"
    val canSearch = enabled
    val genres = if (tab == 0) YouTube.genres else Online.radioTags
    val favsHere = radioFavs.filter { YouTube.isYouTube(it.key) == (tab == 0) }

    fun load(q: String, t: String, asResults: Boolean) {
        loading = true
        error = null
        val requestTab = tab
        onFetch(kind, q, t) { list, err ->
            if (requestTab == tab) {
                if (asResults) results = list else popular = list
                error = err
                loading = false
            }
        }
    }

    LaunchedEffect(tab, canSearch) {
        results = null
        popular = emptyList()
        error = null
        query = ""
        showFavs = false
        loading = false
        if (canSearch) load("", "", false)
    }
    LaunchedEffect(initialQuery, canSearch) {
        if (initialQuery.isNotBlank() && canSearch) {
            query = initialQuery
            load(initialQuery, "", true)
        }
    }

    val pillColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = Cyan, selectedLabelColor = Bg, containerColor = Raised, labelColor = Ice
    )
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Volver", tint = Ice) }
            Text("Buscar", color = Ice, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("YouTube", "Radio").forEachIndexed { i, label ->
                FilterChip(tab == i, { tab = i }, { Text(label, fontWeight = FontWeight.SemiBold) },
                    shape = CircleShape, border = null, colors = pillColors)
            }
        }
        if (!enabled) {
            EmptyState(
                icon = Icons.Rounded.Public,
                title = "La música de Internet está apagada",
                text = "LOQY no usa la red hasta que la actives en Ajustes → Internet.",
                modifier = Modifier.padding(top = 24.dp)
            )
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Bg)
            ) { Text("Ir a Ajustes", fontWeight = FontWeight.Bold) }
            return@Column
        }
        TextField(
            value = query,
            onValueChange = {
                query = it.take(60)
                if (query.isEmpty()) { results = null; error = null }
            },
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Muted) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = ""; results = null; error = null }) {
                    Icon(Icons.Rounded.Close, "Borrar", tint = Muted)
                }
            },
            placeholder = {
                Text(
                    if (tab == 0) "Busca o pega un enlace de YouTube" else "Busca una emisora",
                    color = Muted
                )
            },
            shape = RoundedCornerShape(8.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Raised, unfocusedContainerColor = Raised,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                cursorColor = Cyan, focusedTextColor = Ice, unfocusedTextColor = Ice
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                focus.clearFocus()
                if (query.isNotBlank()) { showFavs = false; load(query, "", true) }
            }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(8.dp))

        val shownResults = results
        when {
            showFavs -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showFavs = false }) { Icon(Icons.Rounded.ArrowBack, "Atrás", tint = Ice) }
                        Text("Tus favoritas", color = Ice, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                if (favsHere.isEmpty()) item {
                    EmptyState(
                        icon = Icons.Rounded.StarBorder,
                        title = "Aún no tienes favoritas",
                        text = "Toca la estrella de un resultado para guardarlo; DJ Loki empezará por ellas.",
                        modifier = Modifier.padding(top = 16.dp)
                    )
                }
                items(favsHere, key = { it.key }) { track ->
                    OnlineRow(track, tab, true, { onPlay(track, favsHere) }, { onToggleRadioFav(track) })
                }
            }

            loading && (shownResults == null && popular.isEmpty() || shownResults != null) ->
                Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Cyan)
                }

            shownResults != null -> {
                if (shownResults.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.Search,
                        title = error ?: "No encontramos resultados",
                        text = "Revisa la ortografía o prueba con otra búsqueda.",
                        modifier = Modifier.padding(top = 24.dp)
                    )
                } else {
                    val best = shownResults.first()
                    val rest = shownResults.drop(1)
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        item {
                            Text("Mejor resultado", color = Ice, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp))
                            Row(
                                Modifier.padding(horizontal = 16.dp).fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp)).background(Raised)
                                    .clickable { onPlay(best, shownResults) }.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtImage(best.key, Modifier.size(92.dp), size = 300, shape = RoundedCornerShape(6.dp))
                                Spacer(Modifier.width(16.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(best.title, color = Ice, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            if (tab == 0) "YouTube" else "Emisora",
                                            color = Ice, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clip(CircleShape).background(Bg)
                                                .padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(best.artist, color = Muted, fontSize = 13.sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                PlayButton(playing = false, onClick = { onPlay(best, shownResults) }, size = 48.dp)
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    when (tab) { 1 -> "Emisoras"; else -> "Canciones" },
                                    color = Ice, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (tab == 0 && shownResults.size > 1) TextButton(
                                    onClick = { onSaveAsPlaylist(query.ifBlank { "YouTube" }.take(50), shownResults) }
                                ) { Text("Guardar playlist", color = Cyan, fontWeight = FontWeight.Bold) }
                                PlayButton(playing = false, onClick = { onPlay(best, shownResults) }, size = 40.dp)
                            }
                        }
                        items(rest, key = { it.key }) { track ->
                            OnlineRow(
                                track, tab, radioFavs.any { it.key == track.key },
                                { onPlay(track, shownResults) }, { onToggleRadioFav(track) }
                            )
                        }
                    }
                }
            }

            else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                if (error != null) item {
                    Column(Modifier.padding(16.dp)) {
                        Text(error.orEmpty(), color = Muted, fontSize = 13.sp)
                        TextButton(onClick = { load("", "", false) }) { Text("Reintentar", color = Cyan) }
                    }
                }
                if (popular.isNotEmpty()) {
                    item {
                        Text(
                            if (tab == 1) "Emisoras populares" else "Popular ahora",
                            color = Ice, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 12.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(popular.take(20), key = { it.key }) { track ->
                                Column(Modifier.width(140.dp).clickable { onPlay(track, popular) }) {
                                    ArtImage(track.key, Modifier.size(140.dp), size = 320, shape = RoundedCornerShape(8.dp))
                                    Text(track.title, color = Ice, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                                    Text(track.artist, color = Muted, fontSize = 12.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                item {
                    Text("Explorar todo", color = Ice, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 12.dp))
                }
                val cards = buildList {
                    add(Triple("Tus favoritas", -1, Icons.Rounded.Star))
                    genres.forEachIndexed { i, g -> add(Triple(g.first, i, genreIcons[i % genreIcons.size])) }
                }
                items(cards.chunked(2)) { pair ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { (label, index, icon) ->
                            GenreCard(label, if (index < 0) 1 else index, icon, Modifier.weight(1f)) {
                                if (index < 0) showFavs = true
                                else {
                                    focus.clearFocus()
                                    query = label
                                    load("", genres[index].second, true)
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                item {
                    Text(
                        if (tab == 0) "El audio de YouTube se obtiene en tu teléfono (NewPipeExtractor). Úsalo según los términos de YouTube."
                        else "Directorio comunitario radio-browser.info.",
                        color = Muted, fontSize = 12.sp, modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}
