package com.loqy.music.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loqy.music.data.AppSettings
import com.loqy.music.playback.DjLoqy

@Composable
private fun SettingsSection(title: String) {
    Text(
        title.uppercase(),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 8.dp),
        color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp
    )
}

@Composable
private fun <T> ChoiceChips(options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(options) { (label, value) ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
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

@Composable
private fun SettingsAction(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Ice, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SettingsSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Ice, checkedTrackColor = Cyan,
                uncheckedThumbColor = Muted, uncheckedTrackColor = Raised,
                uncheckedBorderColor = SoftBorder
            )
        )
    }
}

@Composable
internal fun SettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    hiddenCount: Int,
    onEqualizer: () -> Unit,
    onFindDuplicates: () -> Unit,
    onUnhideAll: () -> Unit,
    onImportM3u: () -> Unit,
    onCleanTitles: () -> Unit,
    onAlarm: () -> Unit,
    onPickAvatar: () -> Unit,
    onWrapped: () -> Unit,
    onStats: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Volver", tint = Ice) }
                Text("Ajustes", style = MaterialTheme.typography.titleLarge, color = Ice)
            }
        }
        item { SettingsSection("Perfil") }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileAvatar(settings.profileAvatar, Modifier.size(72.dp).clickable(onClick = onPickAvatar))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = settings.profileName,
                        onValueChange = { onChange(settings.copy(profileName = it.take(24))) },
                        singleLine = true,
                        label = { Text("Tu nombre") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row {
                        TextButton(onClick = onPickAvatar) { Text("Elegir foto", color = Cyan, fontWeight = FontWeight.Bold) }
                        if (settings.profileAvatar.isNotBlank()) {
                            TextButton(onClick = { onChange(settings.copy(profileAvatar = "")) }) {
                                Text("Quitar", color = Muted)
                            }
                        }
                    }
                }
            }
        }
        item {
            Text(
                "Tu nombre y tu foto salen en Inicio, y DJ Loki te saluda por tu nombre.",
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        item { SettingsSection("Apariencia") }
        item {
            Column {
                Text("Tema", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Spacer(Modifier.height(6.dp))
                ChoiceChips(
                    options = listOf("Oscuro" to 0, "Claro" to 1, "Según el sistema" to 2),
                    selected = settings.themeMode,
                    onSelect = { onChange(settings.copy(themeMode = it)) }
                )
                Spacer(Modifier.height(18.dp))
                Text("Color de acento", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Spacer(Modifier.height(6.dp))
                ChoiceChips(
                    options = ACCENTS.mapIndexed { index, option -> option.name to index },
                    selected = settings.accent,
                    onSelect = { onChange(settings.copy(accent = it)) }
                )
                Spacer(Modifier.height(18.dp))
                Text("Estilo del reproductor", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Spacer(Modifier.height(6.dp))
                ChoiceChips(
                    options = listOf("Clásico" to 0, "Fondo difuminado" to 1),
                    selected = settings.playerStyle,
                    onSelect = { onChange(settings.copy(playerStyle = it)) }
                )
                Spacer(Modifier.height(18.dp))
            }
        }
        item {
            Column {
                Text("Tamaño del texto", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Spacer(Modifier.height(6.dp))
                ChoiceChips(
                    options = listOf("Pequeño" to 0.9f, "Normal" to 1f, "Grande" to 1.15f, "Muy grande" to 1.3f),
                    selected = settings.textScale,
                    onSelect = { onChange(settings.copy(textScale = it)) }
                )
            }
        }
        item { SettingsSection("Reproducción") }
        item {
            SettingsSwitch(
                "Saltar silencios", "Acorta las pausas largas; útil en audios de voz y podcasts.",
                settings.skipSilence
            ) { onChange(settings.copy(skipSilence = it)) }
        }
        item {
            Column {
                Text("Fundido entre canciones", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Text("Baja el final de una canción y sube el inicio de la siguiente.", color = Muted, fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp))
                Spacer(Modifier.height(8.dp))
                ChoiceChips(
                    options = listOf("Sin fundido" to 0, "3 s" to 3, "6 s" to 6, "9 s" to 9),
                    selected = settings.crossfade,
                    onSelect = { onChange(settings.copy(crossfade = it)) }
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        item {
            SettingsSwitch(
                "Visualizador en el reproductor", "Barras animadas con la música. Pide el permiso de micrófono, pero no graba nada.",
                settings.visualizer
            ) { onChange(settings.copy(visualizer = it)) }
        }
        item {
            SettingsSwitch(
                "Normalizar volumen", "Iguala el volumen entre canciones si el archivo trae ReplayGain.",
                settings.normalize
            ) { onChange(settings.copy(normalize = it)) }
        }
        item {
            SettingsSwitch(
                "Fundido suave", "Sube y baja el volumen poco a poco al reanudar o pausar desde la app.",
                settings.fade
            ) { onChange(settings.copy(fade = it)) }
        }
        item { SettingsAction(Icons.Rounded.Equalizer, "Ecualizador", "Presets, bandas y graves; se guarda por salida de audio", onEqualizer) }
        item { SettingsSection("DJ LOQY") }
        item {
            SettingsSwitch(
                "Voz del DJ", "DJ LOQY comenta entre canciones con la voz de Android (sin Internet).",
                settings.djVoice
            ) { onChange(settings.copy(djVoice = it)) }
        }
        item {
            Column {
                Text("Cuánto habla", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Spacer(Modifier.height(6.dp))
                ChoiceChips(
                    options = listOf("Poco" to 0, "Normal" to 1, "Mucho" to 2),
                    selected = settings.djTalk,
                    onSelect = { onChange(settings.copy(djTalk = it)) }
                )
            }
        }
        item {
            Column {
                val voices = remember { DjLoqy.voiceOptions() }
                Spacer(Modifier.height(10.dp))
                Text("Voz", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Spacer(Modifier.height(6.dp))
                ChoiceChips(
                    options = listOf("Automática" to "") + voices.map { it.second to it.first },
                    selected = settings.djVoiceName,
                    onSelect = { onChange(settings.copy(djVoiceName = it)) }
                )
                Spacer(Modifier.height(14.dp))
                Text("Velocidad", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Spacer(Modifier.height(6.dp))
                ChoiceChips(
                    options = listOf("Lenta" to 85, "Normal" to 100, "Rápida" to 120),
                    selected = settings.djRate,
                    onSelect = { onChange(settings.copy(djRate = it)) }
                )
                Spacer(Modifier.height(14.dp))
                Text("Tono", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Spacer(Modifier.height(6.dp))
                ChoiceChips(
                    options = listOf("Grave" to 85, "Normal" to 100, "Agudo" to 115),
                    selected = settings.djPitch,
                    onSelect = { onChange(settings.copy(djPitch = it)) }
                )
            }
        }
        item {
            SettingsAction(
                Icons.Rounded.RecordVoiceOver, "Probar voz del DJ",
                "Si no suena en español, instala la voz en Ajustes de Android → Salida de texto a voz", { DjLoqy.preview() }
            )
        }
        item { SettingsSection("Internet") }
        item {
            SettingsSwitch(
                "Música de Internet", "YouTube (solo audio) y radios en vivo. Apagado, LOQY no usa la red.",
                settings.onlineEnabled
            ) { onChange(settings.copy(onlineEnabled = it)) }
        }
        item { SettingsSection("Tu música") }
        item { SettingsAction(Icons.Rounded.Insights, "Tu resumen", "Tu año en música: lo más escuchado y tus artistas", onWrapped) }
        item { SettingsAction(Icons.Rounded.BarChart, "Estadísticas", "Tiempo escuchado, canciones y artistas favoritos", onStats) }
        item { SettingsSection("Herramientas") }
        item {
            SettingsAction(
                Icons.Rounded.Alarm, "Despertador con música",
                "Despierta con tus canciones, subiendo el volumen poco a poco", onAlarm
            )
        }
        item {
            SettingsAction(
                Icons.Rounded.AutoFixHigh, "Limpiar títulos",
                "Quita “(Official Video)”, “[HD]” y arregla “Artista - Título” en todas tus canciones", onCleanTitles
            )
        }
        item { SettingsSection("Biblioteca") }
        item {
            Column {
                Text("Límite de duración para considerar “música”", color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Text(
                    "Los audios más cortos que el límite (notas de voz, audios de mensajería) no cuentan como música: salen de Canciones, Buscar, Mezcla y DJ, y quedan en el filtro “Audios cortos”, donde puedes borrarlos.",
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(8.dp))
                ChoiceChips(
                    options = listOf("Sin límite" to 0, "30 s" to 30, "1 min" to 60, "2 min" to 120, "3 min" to 180, "5 min" to 300),
                    selected = settings.minSeconds,
                    onSelect = { onChange(settings.copy(minSeconds = it)) }
                )
            }
        }
        item {
            SettingsAction(
                Icons.Rounded.ContentCopy, "Buscar canciones duplicadas",
                "Encuentra copias repetidas y ocúltalas sin borrar archivos", onFindDuplicates
            )
        }
        if (hiddenCount > 0) item {
            SettingsAction(
                Icons.Rounded.Visibility, "Mostrar canciones ocultas",
                "Hay $hiddenCount canciones ocultas", onUnhideAll
            )
        }
        item {
            SettingsAction(
                Icons.Rounded.QueueMusic, "Importar lista M3U",
                "Crea una playlist a partir de un archivo .m3u o .m3u8", onImportM3u
            )
        }
        item { SettingsSection("Copia de seguridad") }
        item {
            SettingsAction(
                Icons.Rounded.Upload, "Exportar copia",
                "Guarda favoritos, playlists, ediciones y reproducciones en un archivo", onExport
            )
        }
        item {
            SettingsAction(
                Icons.Rounded.Download, "Restaurar copia",
                "Recupera tus datos desde un archivo de copia de LOQY Music", onImport
            )
        }
        item { SettingsSection("Acerca de") }
        item {
            Text(
                "LOQY Music funciona en tu teléfono: sin cuenta, sin anuncios y sin analítica. Solo usa Internet si activas " +
                    "la música de Internet, y únicamente para la búsqueda que tú haces. " +
                    "Las ediciones de título, artista y álbum solo cambian cómo se ve en LOQY; no modifican tus archivos.",
                color = Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}
