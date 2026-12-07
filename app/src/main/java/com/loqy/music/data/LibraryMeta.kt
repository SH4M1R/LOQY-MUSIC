package com.loqy.music.data

/** Etiquetas propias, valoraciones y canciones vetadas para el DJ. */
data class LibraryMeta(
    val tags: Map<String, Set<String>> = emptyMap(),
    val tagNames: List<String> = emptyList(),
    val ratings: Map<String, Int> = emptyMap(),
    val djBans: Set<String> = emptySet()
)

/** Despertador con música. */
data class AlarmConfig(
    val enabled: Boolean = false,
    val hour: Int = 7,
    val minute: Int = 0,
    /** "fav" = favoritas mezcladas, "mix" = mezcla de todo, "pl:<id>" = una playlist. */
    val source: String = "fav",
    val weekdaysOnly: Boolean = false
)

/** Cambio de título/artista/álbum que solo se aplica dentro de LOQY. */
data class TrackEdit(val key: String, val title: String, val artist: String, val album: String)

/** Limpia nombres típicos de descargas: "(Official Video)", "[HD]", "01 - ", "_", "Artista - Título". */
object TitleCleaner {
    private val noise = Regex(
        "\\s*[\\(\\[\\{][^\\)\\]\\}]*\\b(official|oficial|video|vídeo|audio|lyric|lyrics|letra|hd|hq|4k|mv|visualizer|clip|videoclip|full album)\\b[^\\)\\]\\}]*[\\)\\]\\}]",
        RegexOption.IGNORE_CASE
    )
    private val trailing = Regex(
        "\\s*[-–|]\\s*(official\\s*(music\\s*)?(video|audio)|lyrics?|letra|video\\s*oficial|audio\\s*oficial|hd|hq)\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val topic = Regex("\\s*-\\s*topic$", RegexOption.IGNORE_CASE)
    private val lead = Regex("^\\s*\\d{1,3}\\s*[-._)]\\s+")
    private val spaces = Regex("\\s{2,}")

    fun cleanText(raw: String): String {
        var t = raw.replace('_', ' ')
        t = noise.replace(t, "")
        t = trailing.replace(t, "")
        t = lead.replace(t, "")
        return spaces.replace(t, " ").trim()
    }

    /** Devuelve el cambio propuesto o null si la canción ya está limpia. */
    fun fix(track: Track): TrackEdit? {
        var title = cleanText(track.title)
        var artist = topic.replace(track.artist, "").trim()
        val unknownArtist = artist.isBlank() || artist.equals("Artista desconocido", ignoreCase = true)
        if (unknownArtist && title.contains(" - ")) {
            val a = title.substringBefore(" - ").trim()
            val t = title.substringAfter(" - ").trim()
            if (a.isNotEmpty() && t.isNotEmpty()) {
                artist = a
                title = t
            }
        }
        if (title.isBlank()) return null
        if (artist.isBlank()) artist = track.artist
        return if (title == track.title && artist == track.artist) null
        else TrackEdit(track.key, title, artist, track.album)
    }
}
