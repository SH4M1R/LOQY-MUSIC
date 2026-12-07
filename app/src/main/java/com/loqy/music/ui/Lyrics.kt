package com.loqy.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal class LyricLine(val timeMs: Long, val text: String)

/** [synced] = la letra trae marcas de tiempo (formato .lrc) y se resalta la línea actual. */
internal class ParsedLyrics(val lines: List<LyricLine>, val synced: Boolean)

private val timeTag = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

internal fun parseLyrics(raw: String): ParsedLyrics {
    val lines = mutableListOf<LyricLine>()
    var synced = false
    for (line in raw.lines()) {
        val matches = timeTag.findAll(line).toList()
        if (matches.isEmpty()) {
            val text = line.trim()
            // Las etiquetas como [ar:Artista] o [ti:Título] no son letra.
            if (text.isNotEmpty() && !text.startsWith("[")) lines.add(LyricLine(-1L, text))
            continue
        }
        synced = true
        val text = timeTag.replace(line, "").trim()
        for (match in matches) {
            val minutes = match.groupValues[1].toLong()
            val seconds = match.groupValues[2].toLong()
            val fraction = match.groupValues[3]
            val millis = when (fraction.length) {
                0 -> 0L
                1 -> fraction.toLong() * 100
                2 -> fraction.toLong() * 10
                else -> fraction.toLong()
            }
            lines.add(LyricLine((minutes * 60 + seconds) * 1000 + millis, text))
        }
    }
    return if (synced) ParsedLyrics(lines.filter { it.timeMs >= 0 }.sortedBy { it.timeMs }, true)
    else ParsedLyrics(lines, false)
}

@Composable
internal fun LyricsPanel(
    lyrics: ParsedLyrics?,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Bg.copy(alpha = 0.35f))) {
        if (lyrics == null || lyrics.lines.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                androidx.compose.material3.Icon(Icons.Rounded.Notes, null, tint = Ice.copy(alpha = 0.7f), modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(12.dp))
                Text("Esta canción no tiene letra", color = Ice, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Agrega un archivo .lrc (con tiempos) o .txt desde tu teléfono.",
                    color = Ice.copy(alpha = 0.7f), fontSize = 13.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onAdd) { Text("Agregar letra", color = Cyan, fontWeight = FontWeight.Bold) }
            }
        } else {
            val listState = rememberLazyListState()
            val current = if (lyrics.synced) lyrics.lines.indexOfLast { it.timeMs <= positionMs } else -1
            LaunchedEffect(current) {
                if (current >= 0) listState.animateScrollToItem((current - 2).coerceAtLeast(0))
            }
            Column(Modifier.fillMaxSize()) {
                LazyColumn(
                    Modifier.weight(1f),
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    itemsIndexed(lyrics.lines) { index, line ->
                        val shown = line.text.ifBlank { "♪" }
                        Text(
                            shown,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = lyrics.synced) { onSeek(line.timeMs) }
                                .padding(vertical = 8.dp),
                            color = when {
                                !lyrics.synced -> Ice
                                index == current -> Ice
                                else -> Ice.copy(alpha = 0.42f)
                            },
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 28.sp
                        )
                    }
                }
                TextButton(onClick = onRemove, modifier = Modifier.align(Alignment.End)) {
                    Text("Quitar letra", color = Ice.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }
        }
    }
}
