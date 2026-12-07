package com.loqy.music.data

import android.net.Uri

/** Importación y exportación de listas M3U (el formato estándar de listas de reproducción). */
object M3u {
    class Entry(val path: String, val title: String?, val artist: String?)

    fun export(tracks: List<Track>): String {
        val out = StringBuilder("#EXTM3U\n")
        for (track in tracks) {
            out.append("#EXTINF:").append(track.durationMs / 1000).append(',')
                .append(track.artist).append(" - ").append(track.title).append('\n')
                .append(track.key).append('\n')
        }
        return out.toString()
    }

    fun parse(text: String): List<Entry> {
        val entries = mutableListOf<Entry>()
        var title: String? = null
        var artist: String? = null
        for (raw in text.lineSequence()) {
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val label = line.substringAfter(',', "").trim()
                if (label.contains(" - ")) {
                    artist = label.substringBefore(" - ").trim()
                    title = label.substringAfter(" - ").trim()
                } else {
                    artist = null
                    title = label.ifBlank { null }
                }
            } else if (!line.startsWith("#")) {
                entries.add(Entry(line, title, artist))
                title = null
                artist = null
            }
        }
        return entries
    }

    private fun norm(value: String?): String = value.orEmpty().lowercase().filter { it.isLetterOrDigit() }

    /** Busca cada entrada de la lista entre las canciones del teléfono. Devuelve las claves encontradas. */
    fun match(entries: List<Entry>, tracks: List<Track>): List<String> {
        val byKey = tracks.associateBy { it.key }
        val byTitle = tracks.groupBy { norm(it.title) }
        val found = LinkedHashSet<String>()
        for (entry in entries) {
            val exact = byKey[entry.path]
            if (exact != null) { found.add(exact.key); continue }
            val baseName = try {
                Uri.decode(entry.path).substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
            } catch (_: Exception) { "" }
            val titleKey = norm(entry.title ?: baseName)
            val candidates = byTitle[titleKey].orEmpty()
            val pick = when {
                candidates.isEmpty() -> null
                candidates.size == 1 -> candidates[0]
                else -> candidates.firstOrNull { norm(it.artist) == norm(entry.artist) } ?: candidates[0]
            }
            if (pick != null) found.add(pick.key)
        }
        return found.toList()
    }
}
