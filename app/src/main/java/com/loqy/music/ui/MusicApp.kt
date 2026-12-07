package com.loqy.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home as HomeOutlined
import androidx.compose.material.icons.outlined.LibraryMusic as LibraryOutlined
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loqy.music.PlaybackSnapshot
import com.loqy.music.R
import com.loqy.music.data.AlarmConfig
import com.loqy.music.data.HistoryEntry
import com.loqy.music.data.LibraryMeta
import com.loqy.music.data.TitleCleaner
import com.loqy.music.data.TrackEdit
import com.loqy.music.playback.DjLoqy
import com.loqy.music.playback.DjMode
import com.loqy.music.data.AppSettings
import com.loqy.music.data.MusicPlaylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.loqy.music.data.Track

private enum class Tab(val label: String) {
    HOME("Inicio"), SEARCH("Buscar"), LIBRARY("Biblioteca")
}

private enum class Filter(val label: String) {
    SONGS("Canciones"), FAVORITES("Me gusta"), PLAYLISTS("Playlists"), ALBUMS("Álbumes"), ARTISTS("Artistas"),
    FOLDERS("Carpetas"), SMART("Inteligentes"), TAGS("Etiquetas"), SHORT("Audios cortos")
}

private enum class Order(val label: String) {
    RECENT("Recientes"), NAME("Nombre"), ARTIST("Artista")
}

private fun Tab.icon(selected: Boolean): ImageVector = when (this) {
    Tab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.HomeOutlined
    Tab.SEARCH -> Icons.Rounded.Search
    Tab.LIBRARY -> if (selected) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryOutlined
}

@Composable
fun MusicApp(
    tracks: List<Track>,
    favorites: Set<String>,
    recentUris: List<String>,
    playCounts: Map<String, Int>,
    history: List<HistoryEntry>,
    hiddenCount: Int,
    playlists: List<MusicPlaylist>,
    settings: AppSettings,
    audioPermission: Boolean,
    snapshot: PlaybackSnapshot,
    hasController: Boolean,
    lyricsVersion: Int,
    loadLyrics: (String) -> String?,
    onPickLyrics: (String) -> Unit,
    onRemoveLyrics: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onImportFile: () -> Unit,
    onRefresh: () -> Unit,
    onSettings: (AppSettings) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onEnqueue: (Track) -> Unit,
    onQueueJump: (Int) -> Unit,
    onQueueRemove: (Int) -> Unit,
    onQueueMove: (Int, Int) -> Unit,
    onEditTrack: (String, String, String, String) -> Unit,
    onResetTrack: (String) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onSwapInPlaylist: (String, String, String) -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onSpeed: (Float) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onAddToPlaylist: (String, String) -> Unit,
    onRemoveFromPlaylist: (String, String) -> Unit,
    onClearHistory: () -> Unit,
    onHide: (Collection<String>) -> Unit,
    onUnhideAll: () -> Unit,
    onImportM3u: () -> Unit,
    onExportM3u: (String, List<Track>) -> Unit,
    onShare: (Track) -> Unit,
    onEnqueueMany: (List<Track>) -> Unit,
    onFavoriteMany: (Collection<String>) -> Unit,
    onAddManyToPlaylist: (String, Collection<String>) -> Unit,
    onStartDj: (DjMode) -> Unit,
    onStopDj: () -> Unit,
    onDeleteTracks: (List<Track>) -> Unit,
    meta: LibraryMeta,
    alarm: AlarmConfig,
    onSetTags: (String, Set<String>) -> Unit,
    onAddTagName: (String) -> Unit,
    onSetRating: (String, Int) -> Unit,
    onToggleDjBan: (String) -> Unit,
    onApplyEdits: (List<TrackEdit>) -> Unit,
    onSaveAlarm: (AlarmConfig) -> Unit,
    onTrim: (Track, Long, Long, String) -> Unit,
    onPreviewTrim: (Track, Long, Long) -> Unit,
    onStartDjTag: (String) -> Unit,
    onStartDjAsk: (String) -> Unit,
    onFetchOnline: (String, String, String, (List<Track>, String?) -> Unit) -> Unit,
    radioFavs: List<Track>,
    onToggleRadioFav: (Track) -> Unit,
    onlineSaved: List<Track>,
    onPickAvatar: () -> Unit,
    onSongRadio: (Track) -> Unit,
    onDjVoice: () -> Unit,
    onDjMood: (String) -> Unit,
    onSaveOnlinePlaylist: (String, List<Track>) -> Unit
) {
    var tab by remember { mutableStateOf(Tab.HOME) }
    var libraryFilter by remember { mutableStateOf(Filter.SONGS) }
    var activePlaylistId by remember { mutableStateOf<String?>(null) }
    var activeGroup by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showPlayer by remember { mutableStateOf(false) }
    var pendingAdd by remember { mutableStateOf<Track?>(null) }
    var creatingPlaylist by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var order by remember { mutableStateOf(Order.RECENT) }
    var showSettings by remember { mutableStateOf(false) }
    var showEq by remember { mutableStateOf(false) }
    var showDj by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<List<Track>?>(null) }
    var pendingInfo by remember { mutableStateOf<Track?>(null) }
    var showCleanup by remember { mutableStateOf(false) }
    var showAlarm by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var trimTrack by remember { mutableStateOf<Track?>(null) }
    var onlineTab by remember { mutableStateOf<Int?>(null) }
    var onlineQuery by remember { mutableStateOf("") }
    var pendingEdit by remember { mutableStateOf<Track?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var showWrapped by remember { mutableStateOf(false) }
    var showDuplicates by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var pendingAddMany by remember { mutableStateOf<List<String>?>(null) }
    val selection = remember(selected) {
        SelectionState(selected) { key -> selected = if (key in selected) selected - key else selected + key }
    }

    val allTracks = tracks
    val byUri = remember(allTracks, onlineSaved) { (allTracks + onlineSaved).associateBy { it.key } }
    val minMs = settings.minSeconds * 1000L
    // "Música" excluye los audios cortos si el usuario lo pidió en Ajustes.
    val music = remember(allTracks, minMs) {
        if (minMs == 0L) allTracks else allTracks.filter { it.durationMs == 0L || it.durationMs >= minMs }
    }
    val shortTracks = remember(allTracks, minMs) {
        if (minMs == 0L) emptyList() else allTracks.filter { it.durationMs in 1 until minMs }
    }
    val favoriteTracks = remember(byUri, favorites) { byUri.values.filter { it.key in favorites } }
    val recent = remember(recentUris, byUri) { recentUris.mapNotNull { byUri[it] }.take(12) }
    val mostPlayed = remember(playCounts, byUri) {
        playCounts.entries.filter { it.value >= 2 && byUri.containsKey(it.key) }
            .sortedByDescending { it.value }.take(10).mapNotNull { byUri[it.key] }
    }
    val currentTrack = byUri[snapshot.mediaId]
    val hasMedia = snapshot.mediaId.isNotBlank()
    val trackActions = remember(onPlayNext, onEnqueue, onShare) {
        TrackActions(
            playNext = onPlayNext, enqueue = onEnqueue, edit = { pendingEdit = it }, share = onShare,
            delete = { pendingDelete = listOf(it) },
            info = { pendingInfo = it },
            trim = { trimTrack = it },
            radio = onSongRadio
        )
    }
    // Listas inteligentes: se calculan solas con tus hábitos de escucha.
    val smartLists = remember(music, history, playCounts, meta.ratings) {
        val now = System.currentTimeMillis()
        val day = 24L * 3600_000L
        val lastHeard = HashMap<String, Long>()
        for (entry in history) if (entry.timeMs > (lastHeard[entry.key] ?: 0L)) lastHeard[entry.key] = entry.timeMs
        listOf(
            SmartList("week", "Añadidas esta semana", "Lo nuevo en tu teléfono",
                music.filter { it.addedMs > now - 7 * day }),
            SmartList("never", "Nunca escuchadas", "Aún no las has reproducido en LOQY",
                music.filter { !playCounts.containsKey(it.key) && !lastHeard.containsKey(it.key) }),
            SmartList("forgotten", "Olvidadas", "No las escuchas hace más de 60 días",
                music.filter { (lastHeard[it.key] ?: now) < now - 60 * day }),
            SmartList("long", "Audios largos", "Más de 20 minutos: podcasts, sets, audiolibros",
                music.filter { it.durationMs > 20 * 60_000L }),
            SmartList("top", "Mejor valoradas", "Tus canciones de 4 y 5 estrellas",
                music.filter { (meta.ratings[it.key] ?: 0) >= 4 })
        ).filter { it.tracks.isNotEmpty() }
    }
    val tagLists = remember(music, meta.tags, meta.tagNames) {
        meta.tagNames.map { name ->
            SmartList(name, name, "Etiqueta", music.filter { meta.tags[it.key]?.contains(name) == true })
        }.filter { it.tracks.isNotEmpty() }
    }
    val cleanupFixes = remember(allTracks, showCleanup) {
        if (!showCleanup) emptyList() else allTracks.mapNotNull { t -> TitleCleaner.fix(t)?.let { t to it } }
    }
    fun startMix() {
        if (music.isEmpty()) return
        val seed = currentTrack
        val similar = if (seed == null) emptyList() else music.filter {
            it.key != seed.key && (it.artist == seed.artist || it.album == seed.album)
        }
        val picks = (similar.shuffled().take(15) + mostPlayed.shuffled().take(10) +
            favoriteTracks.shuffled().take(10) + music.shuffled().take(10))
            .distinctBy { it.key }.filter { it.key != seed?.key }.shuffled()
        val list = (if (seed != null) listOf(seed) else emptyList()) + picks
        if (list.isNotEmpty()) onPlay(list.first(), list.take(60))
    }
    val lyrics by produceState<ParsedLyrics?>(null, snapshot.mediaId, lyricsVersion, showPlayer) {
        value = if (!showPlayer || snapshot.mediaId.isBlank()) null
        else withContext(Dispatchers.IO) { loadLyrics(snapshot.mediaId)?.let { parseLyrics(it) } }
    }

    fun openLibrary(filter: Filter) {
        tab = Tab.LIBRARY
        libraryFilter = filter
        activePlaylistId = null
        activeGroup = null
    }

    BackHandler(enabled = !showPlayer && selected.isNotEmpty()) { selected = emptySet() }
    BackHandler(enabled = !showPlayer && selected.isEmpty() && (showHistory || showWrapped)) {
        showHistory = false
        showWrapped = false
    }
    BackHandler(enabled = !showPlayer && selected.isEmpty() && showDuplicates) {
        showDuplicates = false
        showSettings = true
    }
    BackHandler(enabled = !showPlayer && selected.isEmpty() && trimTrack != null) { trimTrack = null }
    BackHandler(enabled = !showPlayer && selected.isEmpty() && onlineTab != null) { onlineTab = null }
    BackHandler(enabled = !showPlayer && selected.isEmpty() && (showCleanup || showAlarm)) {
        showCleanup = false
        showAlarm = false
        showSettings = true
    }
    BackHandler(enabled = !showPlayer && selected.isEmpty() && showStats) { showStats = false }
    BackHandler(enabled = showPlayer) { showPlayer = false }
    BackHandler(enabled = !showPlayer && showSettings) { showSettings = false }
    BackHandler(enabled = !showPlayer && tab == Tab.LIBRARY && (activePlaylistId != null || activeGroup != null)) {
        activePlaylistId = null
        activeGroup = null
    }

    CompositionLocalProvider(
        LocalCurrentMedia provides snapshot.mediaId,
        LocalTrackActions provides trackActions,
        LocalSelection provides selection
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Bg, contentColor = Ice) {
            Box(Modifier.fillMaxSize()) {
                Scaffold(
                    containerColor = Bg,
                    contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                    bottomBar = {
                        Column(Modifier.background(Bg)) {
                            if (hasMedia) {
                                MiniPlayer(
                                    snapshot = snapshot,
                                    isFavorite = snapshot.mediaId in favorites,
                                    onExpand = { showPlayer = true },
                                    onFavorite = { onToggleFavorite(snapshot.mediaId) },
                                    onTogglePlay = onTogglePlay,
                                    onNext = onNext,
                                    onPrevious = onPrevious
                                )
                            }
                            NavigationBar(containerColor = Bg, tonalElevation = 0.dp) {
                                Tab.entries.forEach { target ->
                                    val isTab = tab == target
                                    NavigationBarItem(
                                        selected = isTab,
                                        onClick = {
                                            tab = target
                                            showSettings = false
                                            showHistory = false
                                            showWrapped = false
                                            showDuplicates = false
                                            showCleanup = false
                                            showAlarm = false
                                            showStats = false
                                            trimTrack = null
                                            onlineTab = null
                                            selected = emptySet()
                                            activePlaylistId = null
                                            activeGroup = null
                                        },
                                        icon = { Icon(target.icon(isTab), target.label) },
                                        label = {
                                            Text(
                                                target.label, fontSize = 11.sp,
                                                fontWeight = if (isTab) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        alwaysShowLabel = true,
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = Ice,
                                            selectedTextColor = Ice,
                                            unselectedIconColor = Muted,
                                            unselectedTextColor = Muted,
                                            indicatorColor = Color.Transparent
                                        )
                                    )
                                }
                            }
                        }
                    }
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        if (onlineTab != null) OnlineScreen(
                            startTab = onlineTab!!,
                            enabled = settings.onlineEnabled,
                            hasClientId = settings.jamendoClientId.isNotBlank(),
                            radioFavs = radioFavs,
                            initialQuery = onlineQuery,
                            onSaveAsPlaylist = onSaveOnlinePlaylist,
                            onFetch = onFetchOnline,
                            onPlay = onPlay,
                            onToggleRadioFav = onToggleRadioFav,
                            onOpenSettings = { onlineTab = null; onlineQuery = ""; showSettings = true },
                            onBack = { onlineTab = null; onlineQuery = "" }
                        ) else if (trimTrack != null) TrimScreen(
                            track = trimTrack!!,
                            onBack = { trimTrack = null },
                            onPreview = { s, e -> onPreviewTrim(trimTrack!!, s, e) },
                            onSave = { s, e, name -> onTrim(trimTrack!!, s, e, name); trimTrack = null }
                        ) else if (showCleanup) CleanupScreen(
                            fixes = cleanupFixes,
                            onBack = { showCleanup = false; showSettings = true },
                            onApply = { onApplyEdits(it); showCleanup = false; showSettings = true }
                        ) else if (showAlarm) AlarmScreen(
                            config = alarm, playlists = playlists,
                            onChange = onSaveAlarm,
                            onBack = { showAlarm = false; showSettings = true }
                        ) else if (showStats) StatsScreen(
                            history = history, byUri = byUri, onBack = { showStats = false }
                        ) else if (showHistory) HistoryScreen(
                            history = history, byUri = byUri,
                            onBack = { showHistory = false },
                            onPlay = onPlay, onClear = onClearHistory
                        ) else if (showWrapped) WrappedScreen(
                            history = history, byUri = byUri, onBack = { showWrapped = false }
                        ) else if (showDuplicates) DuplicatesScreen(
                            tracks = allTracks,
                            onBack = { showDuplicates = false; showSettings = true },
                            onHide = onHide
                        ) else if (showSettings) SettingsScreen(
                            settings = settings,
                            onChange = onSettings,
                            hiddenCount = hiddenCount,
                            onEqualizer = { showEq = true },
                            onFindDuplicates = { showSettings = false; showDuplicates = true },
                            onUnhideAll = onUnhideAll,
                            onImportM3u = onImportM3u,
                            onCleanTitles = { showSettings = false; showCleanup = true },
                            onAlarm = { showSettings = false; showAlarm = true },
                            onPickAvatar = onPickAvatar,
                            onWrapped = { showWrapped = true },
                            onStats = { showStats = true },
                            onExport = onExportBackup,
                            onImport = onImportBackup,
                            onBack = { showSettings = false }
                        ) else when (tab) {
                            Tab.HOME -> HomeScreen(
                                tracks = music,
                                recent = recent,
                                mostPlayed = mostPlayed,
                                onOpenSettings = { showSettings = true },
                                profileName = settings.profileName,
                                profileAvatar = settings.profileAvatar,
                                onMix = ::startMix,
                                onDj = { if (DjLoqy.active) onStopDj() else onStartDj(if (settings.onlineEnabled) DjMode.MIXWEB else DjMode.MIX) },
                                onHistory = { showHistory = true },
                                onWrapped = { showWrapped = true },
                                onStats = { showStats = true },
                                onInternet = { onlineQuery = ""; onlineTab = it },
                                onDjVoice = onDjVoice,
                                onDjMood = onDjMood,
                                favorites = favorites,
                                permission = audioPermission,
                                onPermission = onRequestPermission,
                                onImport = onImportFile,
                                onRefresh = onRefresh,
                                onPlay = onPlay,
                                onFavorite = onToggleFavorite,
                                onAdd = { pendingAdd = it },
                                onOpen = ::openLibrary
                            )
                            Tab.SEARCH -> SearchScreen(
                                tracks = music,
                                query = search,
                                onQuery = { search = it },
                                favorites = favorites,
                                onPlay = onPlay,
                                onFavorite = onToggleFavorite,
                                onAdd = { pendingAdd = it },
                                onOpen = ::openLibrary,
                                onlineEnabled = settings.onlineEnabled,
                                onSearchOnline = { onlineQuery = it; onlineTab = 0 }
                            )
                            Tab.LIBRARY -> {
                                val playlist = playlists.firstOrNull { it.id == activePlaylistId }
                                val group = activeGroup
                                when {
                                    playlist != null -> {
                                        val groupTracks = remember(playlist, byUri) {
                                            playlist.uris.mapNotNull(byUri::get)
                                        }
                                        CollectionScreen(
                                            title = playlist.name,
                                            subtitle = "Playlist · ${groupTracks.size} canciones",
                                            tracks = groupTracks,
                                            circleArt = false,
                                            favorites = favorites,
                                            onBack = { activePlaylistId = null },
                                            onPlay = onPlay,
                                            onFavorite = onToggleFavorite,
                                            onAdd = { pendingAdd = it },
                                            onRemove = { onRemoveFromPlaylist(playlist.id, it.key) },
                                            onRename = { onRenamePlaylist(playlist.id, it) },
                                            onExport = { onExportM3u(playlist.name, groupTracks) },
                                            onSwap = { a, b -> onSwapInPlaylist(playlist.id, a, b) },
                                            onDelete = {
                                                onDeletePlaylist(playlist.id)
                                                activePlaylistId = null
                                            }
                                        )
                                    }
                                    group != null -> {
                                        val groupTracks = remember(music, group, smartLists, tagLists) {
                                            when (group.first) {
                                                "tag" -> tagLists.firstOrNull { it.id == group.second }?.tracks.orEmpty()
                                                "smart" -> smartLists.firstOrNull { it.id == group.second }?.tracks.orEmpty()
                                                "album" -> music.filter { it.album == group.second }
                                                "folder" -> music.filter { it.folder == group.second }
                                                else -> music.filter { it.artist == group.second }
                                            }
                                        }
                                        CollectionScreen(
                                            title = when (group.first) {
                                                "folder" -> folderLabel(group.second)
                                                "smart" -> smartLists.firstOrNull { it.id == group.second }?.title.orEmpty()
                                                "tag" -> group.second
                                                else -> group.second
                                            },
                                            subtitle = (when (group.first) {
                                                "smart" -> "Lista inteligente"
                                                "tag" -> "Etiqueta"
                                                "album" -> "Álbum"
                                                "folder" -> "Carpeta"
                                                else -> "Artista"
                                            }) + " · ${groupTracks.size} canciones",
                                            tracks = groupTracks,
                                            circleArt = group.first == "artist",
                                            favorites = favorites,
                                            onBack = { activeGroup = null },
                                            onPlay = onPlay,
                                            onFavorite = onToggleFavorite,
                                            onAdd = { pendingAdd = it }
                                        )
                                    }
                                    else -> LibraryScreen(
                                        tracks = music,
                                        shortTracks = shortTracks,
                                        favoriteTracks = favoriteTracks,
                                        showShortFilter = settings.minSeconds > 0,
                                        playlists = playlists,
                                        smartLists = smartLists,
                                        tagLists = tagLists,
                                        favorites = favorites,
                                        selected = libraryFilter,
                                        onSelected = { libraryFilter = it },
                                        order = order,
                                        onOrder = { order = it },
                                        onPlay = onPlay,
                                        onFavorite = onToggleFavorite,
                                        onAdd = { pendingAdd = it },
                                        onCreatePlaylist = { creatingPlaylist = true },
                                        onOpenPlaylist = { activePlaylistId = it.id },
                                        onOpenGroup = { type, name -> activeGroup = type to name },
                                        onImportFile = onImportFile,
                                        onRefresh = onRefresh
                                    )
                                }
                            }
                        }
                        if (selected.isNotEmpty()) {
                            val picked = allTracks.filter { it.key in selected }
                            SelectionBar(
                                count = selected.size,
                                onClose = { selected = emptySet() },
                                onPlay = {
                                    if (picked.isNotEmpty()) onPlay(picked.first(), picked)
                                    selected = emptySet()
                                },
                                onEnqueue = { onEnqueueMany(picked); selected = emptySet() },
                                onFavorite = { onFavoriteMany(selected); selected = emptySet() },
                                onAddToPlaylist = { pendingAddMany = picked.map { it.key } },
                                onDelete = { pendingDelete = picked },
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                        }
                        if (!hasController) {
                            Surface(
                                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp),
                                color = Raised, shape = CircleShape
                            ) {
                                Text(
                                    "Conectando el reproductor…",
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    color = Muted, fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showPlayer && hasMedia,
                    enter = slideInVertically(tween(300)) { it },
                    exit = slideOutVertically(tween(240)) { it }
                ) {
                    FullPlayer(
                        currentTrack = currentTrack,
                        snapshot = snapshot,
                        lyrics = lyrics,
                        isFavorite = snapshot.mediaId in favorites,
                        style = settings.playerStyle,
                        visualizer = settings.visualizer,
                        onBack = { showPlayer = false },
                        onTogglePlay = onTogglePlay,
                        onSeek = onSeekTo,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onShuffle = onShuffle,
                        onRepeat = onRepeat,
                        onSpeed = onSpeed,
                        onFavorite = { onToggleFavorite(snapshot.mediaId) },
                        onAddLyrics = { onPickLyrics(snapshot.mediaId) },
                        onRemoveLyrics = { onRemoveLyrics(snapshot.mediaId) },
                        onQueueJump = onQueueJump,
                        onQueueRemove = onQueueRemove,
                        onQueueMove = onQueueMove
                    )
                }
            }
        }
    }

    pendingInfo?.let { track ->
        TrackInfoDialog(
            track = track,
            tagNames = meta.tagNames,
            selectedTags = meta.tags[track.key].orEmpty(),
            rating = meta.ratings[track.key] ?: 0,
            djBanned = track.key in meta.djBans,
            onTags = { onSetTags(track.key, it) },
            onRating = { onSetRating(track.key, it) },
            onToggleDjBan = { onToggleDjBan(track.key) },
            onAddTag = onAddTagName,
            onDismiss = { pendingInfo = null }
        )
    }

    pendingDelete?.let { list ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = {
                Text(
                    if (list.size == 1) "¿Eliminar esta canción?" else "¿Eliminar ${list.size} canciones?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    (if (list.size == 1) "“${list.first().title}” se borrará" else "Se borrarán") +
                        " del teléfono para siempre. Android te pedirá confirmación. " +
                        "Si solo quieres que no aparezca, usa la búsqueda de duplicados (oculta sin borrar).",
                    color = Muted
                )
            },
            confirmButton = {
                TextButton(onClick = { onDeleteTracks(list); pendingDelete = null; selected = emptySet() }) {
                    Text("Eliminar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancelar", color = Muted) } }
        )
    }

    if (showEq) EqualizerSheet(onDismiss = { showEq = false })
    pendingEdit?.let { track ->
        EditTrackDialog(
            track = track,
            onDismiss = { pendingEdit = null },
            onSave = { title, artist, album ->
                onEditTrack(track.key, title, artist, album)
                pendingEdit = null
            },
            onReset = {
                onResetTrack(track.key)
                pendingEdit = null
            }
        )
    }

    pendingAddMany?.let { keys ->
        AddToPlaylistSheet(
            title = if (keys.size == 1) "1 canción" else "${keys.size} canciones",
            artKey = keys.firstOrNull(),
            playlists = playlists,
            onDismiss = { pendingAddMany = null },
            onPick = { playlist ->
                onAddManyToPlaylist(playlist.id, keys)
                pendingAddMany = null
                selected = emptySet()
            },
            onNew = {
                pendingAddMany = null
                creatingPlaylist = true
            }
        )
    }

    pendingAdd?.let { track ->
        AddToPlaylistSheet(
            title = track.title,
            artKey = track.key,
            playlists = playlists,
            onDismiss = { pendingAdd = null },
            onPick = { playlist ->
                onAddToPlaylist(playlist.id, track.key)
                pendingAdd = null
            },
            onNew = {
                pendingAdd = null
                creatingPlaylist = true
            }
        )
    }

    if (creatingPlaylist) {
        AlertDialog(
            onDismissRequest = { creatingPlaylist = false; playlistName = "" },
            title = { Text("Dale un nombre a tu playlist", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it.take(60) },
                    singleLine = true,
                    placeholder = { Text("Mi playlist", color = Muted) },
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cyan,
                        unfocusedBorderColor = SoftBorder,
                        cursorColor = Cyan
                    )
                )
            },
            confirmButton = {
                TextButton(
                    enabled = playlistName.isNotBlank(),
                    onClick = {
                        onCreatePlaylist(playlistName)
                        playlistName = ""
                        creatingPlaylist = false
                        openLibrary(Filter.PLAYLISTS)
                    }
                ) { Text("Crear", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { creatingPlaylist = false; playlistName = "" }) {
                    Text("Cancelar", color = Muted)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddToPlaylistSheet(
    title: String,
    artKey: String?,
    playlists: List<MusicPlaylist>,
    onDismiss: () -> Unit,
    onPick: (MusicPlaylist) -> Unit,
    onNew: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Panel
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtImage(artKey, Modifier.size(48.dp), size = 160)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Agregar a una playlist", color = Muted, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            GroupRowAction("Nueva playlist", Icons.Rounded.Add, onNew)
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(playlists, key = { it.id }) { item ->
                    GroupRow(
                        title = item.name,
                        subtitle = "${item.uris.size} canciones",
                        artKey = item.uris.firstOrNull(),
                        circle = false,
                        placeholder = Icons.Rounded.QueueMusic,
                        onClick = { onPick(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupRowAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(4.dp)).background(Raised), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Ice, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(label, color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun greeting(): String {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "Buenos días"
        hour < 19 -> "Buenas tardes"
        else -> "Buenas noches"
    }
}

/** Foto de perfil del usuario o, si no hay, el logo de LOQY. */
@Composable
internal fun ProfileAvatar(path: String, modifier: Modifier = Modifier) {
    val bitmap = remember(path) {
        if (path.isBlank()) null
        else try { android.graphics.BitmapFactory.decodeFile(path)?.asImageBitmap() } catch (_: Exception) { null }
    }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = "Tu foto", modifier = modifier.clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        LogoBadge(modifier)
    }
}

@Composable
private fun LogoBadge(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.loqy_logo),
        contentDescription = "LOQY Music",
        modifier = modifier.clip(CircleShape),
        contentScale = ContentScale.Crop
    )
}

@Composable
private fun DjCard(active: Boolean, onClick: () -> Unit, onVoice: () -> Unit) {
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp).fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.horizontalGradient(listOf(Teal, Blue)))
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LogoBadge(Modifier.size(46.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("DJ LOQY", color = OnDark, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                if (active) "Al aire ahora · toca para cambiar el set" else "Tu DJ personal con tu propia música",
                color = OnDark.copy(alpha = 0.85f), fontSize = 12.sp
            )
        }
        IconButton(onClick = onVoice) { Icon(Icons.Rounded.Mic, "Pedírselo por voz", tint = OnDark) }
        Icon(if (active) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow, null, tint = OnDark, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun ShortcutTile(
    title: String,
    icon: ImageVector,
    brush: Brush,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier.height(56.dp).clip(RoundedCornerShape(6.dp)).background(Raised.copy(alpha = 0.75f))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(56.dp).background(brush), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = OnDark, modifier = Modifier.size(26.dp))
        }
        Text(
            title, color = Ice, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
    }
}

@Composable
private fun ShelfCard(track: Track, onClick: () -> Unit) {
    val active = LocalCurrentMedia.current == track.key
    Column(Modifier.width(140.dp).clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick)) {
        ArtImage(track.key, Modifier.size(140.dp), size = 360, shape = RoundedCornerShape(6.dp))
        Spacer(Modifier.height(8.dp))
        Text(
            track.title, color = if (active) Cyan else Ice, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(track.artist, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HomeScreen(
    tracks: List<Track>,
    recent: List<Track>,
    mostPlayed: List<Track>,
    onOpenSettings: () -> Unit,
    onMix: () -> Unit,
    onDj: () -> Unit,
    onHistory: () -> Unit,
    onWrapped: () -> Unit,
    onStats: () -> Unit,
    onInternet: (Int) -> Unit,
    profileName: String,
    profileAvatar: String,
    onDjVoice: () -> Unit,
    onDjMood: (String) -> Unit,
    favorites: Set<String>,
    permission: Boolean,
    onPermission: () -> Unit,
    onImport: () -> Unit,
    onRefresh: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onFavorite: (String) -> Unit,
    onAdd: (Track) -> Unit,
    onOpen: (Filter) -> Unit
) {
    val listState = rememberLazyListState()
    val greeting = remember { greeting() }
    val tint = remember(Bg, Cyan) { lerp(Bg, Cyan, 0.28f) }
    val shortcuts = remember(Cyan) {
        listOf(
            Triple("Canciones", Icons.Rounded.MusicNote, Brush.linearGradient(listOf(Teal, Cyan))),
            Triple("Me gusta", Icons.Rounded.Favorite, Brush.linearGradient(listOf(Blue, Cyan))),
            Triple("Playlists", Icons.Rounded.QueueMusic, Brush.linearGradient(listOf(Steel, Blue))),
            Triple("Inteligentes", Icons.Rounded.AutoAwesome, Brush.linearGradient(listOf(Teal, Navy))),
            Triple("Mezcla", Icons.Rounded.Shuffle, Brush.linearGradient(listOf(Cyan, Lagoon))),
            Triple("Historial", Icons.Rounded.History, Brush.linearGradient(listOf(Steel, Navy))),
            Triple("Etiquetas", Icons.Rounded.LocalOffer, Brush.linearGradient(listOf(Lagoon, Blue))),
            Triple("YouTube", Icons.Rounded.PlayCircle, Brush.linearGradient(listOf(Teal, Lagoon))),
            Triple("Radio", Icons.Rounded.Radio, Brush.linearGradient(listOf(Blue, Navy))),
            Triple("Importar audio", Icons.Rounded.FileOpen, Brush.linearGradient(listOf(SoftBorder, Raised)))
        )
    }

    Box(Modifier.fillMaxSize()) {
        // Degradado superior que se desplaza junto con el contenido.
        Box(
            Modifier.fillMaxWidth().height(360.dp)
                .offset {
                    IntOffset(
                        0,
                        -(if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else 4000)
                    )
                }
                .background(Brush.verticalGradient(listOf(tint, Bg)))
        )
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileAvatar(profileAvatar, Modifier.size(36.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (profileName.isBlank()) greeting else "$greeting, ${profileName.trim()}", modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge, color = Ice
                    )
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, "Actualizar biblioteca", tint = Ice)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, "Ajustes", tint = Ice)
                    }
                }
            }
            item { DjCard(active = DjLoqy.active, onClick = onDj, onVoice = onDjVoice) }
            item {
                LazyRow(
                    Modifier.padding(bottom = 12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(listOf("Gimnasio", "Estudio", "Fiesta", "Relax", "Dormir")) { mood ->
                        Text(
                            mood, color = Ice, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(CircleShape).background(Raised.copy(alpha = 0.85f))
                                .clickable { onDjMood(mood) }.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    shortcuts.chunked(2).forEachIndexed { rowIndex, pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEachIndexed { colIndex, (title, icon, brush) ->
                                ShortcutTile(title, icon, brush, Modifier.weight(1f)) {
                                    when (title) {
                                        "Canciones" -> onOpen(Filter.SONGS)
                                        "Me gusta" -> onOpen(Filter.FAVORITES)
                                        "Playlists" -> onOpen(Filter.PLAYLISTS)
                                        "Inteligentes" -> onOpen(Filter.SMART)
                                        "Mezcla" -> onMix()
                                        "Historial" -> onHistory()
                                        "Etiquetas" -> onOpen(Filter.TAGS)
                                        "YouTube" -> onInternet(0)
                                        "Radio" -> onInternet(1)
                                        else -> onImport()
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (!permission) {
                item {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 16.dp).fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp)).background(Raised.copy(alpha = 0.85f)).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Folder, null, tint = Cyan)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Detecta toda tu música", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                "Da acceso al audio del teléfono o importa archivos uno a uno.",
                                fontSize = 12.sp, color = Muted
                            )
                        }
                        TextButton(onClick = onPermission) { Text("Permitir", fontWeight = FontWeight.Bold) }
                    }
                }
            }
            if (tracks.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Headphones,
                        title = "Tu música empieza aquí",
                        text = "Copia audios al teléfono o importa un archivo para empezar a escuchar.",
                        modifier = Modifier.padding(top = 24.dp),
                        actionLabel = "Importar audio",
                        onAction = onImport,
                        secondaryLabel = "Actualizar biblioteca",
                        onSecondary = onRefresh
                    )
                }
            } else {
                if (recent.isNotEmpty()) {
                    item { Spacer(Modifier.height(28.dp)) }
                    item { SectionHeader("Escuchado recientemente") }
                    item {
                        LazyRow(
                            Modifier.padding(top = 12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(recent, key = { it.key }) { item ->
                                ShelfCard(item) { onPlay(item, recent) }
                            }
                        }
                    }
                }
                if (mostPlayed.isNotEmpty()) {
                    item { Spacer(Modifier.height(28.dp)) }
                    item { SectionHeader("Tus más escuchadas") }
                    item {
                        LazyRow(
                            Modifier.padding(top = 12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(mostPlayed, key = { it.key }) { item ->
                                ShelfCard(item) { onPlay(item, mostPlayed) }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(28.dp)) }
                item {
                    SectionHeader("Añadido recientemente", actionLabel = "Ver todo") { onOpen(Filter.SONGS) }
                }
                item { Spacer(Modifier.height(6.dp)) }
                val latest = tracks.take(8)
                items(latest, key = { it.key }) { item ->
                    TrackRow(
                        item, item.key in favorites,
                        onClick = { onPlay(item, tracks) },
                        onFavorite = { onFavorite(item.key) },
                        onAdd = { onAdd(item) }
                    )
                }
            }
        }
    }
}

private class BrowseEntry(val filter: Filter, val color: Color, val onColor: Color, val icon: ImageVector)

@Composable
private fun SearchScreen(
    tracks: List<Track>,
    query: String,
    onQuery: (String) -> Unit,
    favorites: Set<String>,
    onPlay: (Track, List<Track>) -> Unit,
    onFavorite: (String) -> Unit,
    onAdd: (Track) -> Unit,
    onOpen: (Filter) -> Unit,
    onlineEnabled: Boolean,
    onSearchOnline: (String) -> Unit
) {
    val results = remember(query, tracks) {
        if (query.isBlank()) emptyList() else tracks.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
        }
    }
    val browse = remember(Cyan) {
        listOf(
            BrowseEntry(Filter.SONGS, Cyan, OnDark, Icons.Rounded.MusicNote),
            BrowseEntry(Filter.FAVORITES, Steel, OnDark, Icons.Rounded.Favorite),
            BrowseEntry(Filter.PLAYLISTS, Lagoon, OnDark, Icons.Rounded.QueueMusic),
            BrowseEntry(Filter.FOLDERS, Navy, OnDark, Icons.Rounded.Folder)
        )
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text(
                "Buscar", style = MaterialTheme.typography.titleLarge, color = Ice,
                modifier = Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 14.dp)
            )
        }
        item {
            TextField(
                value = query, onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                placeholder = { Text("¿Qué quieres escuchar?", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Rounded.Close, "Limpiar")
                    }
                },
                shape = RoundedCornerShape(8.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Ice,
                    unfocusedContainerColor = Ice,
                    focusedTextColor = Bg,
                    unfocusedTextColor = Bg,
                    cursorColor = Bg,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedLeadingIconColor = Bg,
                    unfocusedLeadingIconColor = Bg,
                    focusedTrailingIconColor = Bg,
                    unfocusedTrailingIconColor = Bg,
                    focusedPlaceholderColor = SoftBorder,
                    unfocusedPlaceholderColor = SoftBorder
                )
            )
        }
        if (query.isNotBlank() && onlineEnabled) item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Raised)
                    .clickable { onSearchOnline(query) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.PlayCircle, null, tint = Cyan)
                Spacer(Modifier.width(12.dp))
                Text("Buscar «$query» en YouTube", color = Ice, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (query.isBlank()) {
            item { Spacer(Modifier.height(24.dp)) }
            item { SectionHeader("Explorar todo") }
            item { Spacer(Modifier.height(12.dp)) }
            items(browse.chunked(2)) { pair ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { entry ->
                        Box(
                            Modifier.weight(1f).height(92.dp).clip(RoundedCornerShape(8.dp))
                                .background(entry.color).clickable { onOpen(entry.filter) }
                        ) {
                            Text(
                                entry.filter.label, color = entry.onColor,
                                fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(12.dp)
                            )
                            Icon(
                                entry.icon, null, tint = entry.onColor.copy(alpha = 0.35f),
                                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 4.dp)
                                    .size(52.dp).rotate(20f)
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else if (results.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Search,
                    title = "No encontramos “$query”",
                    text = "Revisa la ortografía o prueba con el nombre del artista o del álbum.",
                    modifier = Modifier.padding(top = 32.dp)
                )
            }
        } else {
            item { Spacer(Modifier.height(16.dp)) }
            items(results, key = { it.key }) { item ->
                TrackRow(
                    item, item.key in favorites,
                    onClick = { onPlay(item, results) },
                    onFavorite = { onFavorite(item.key) },
                    onAdd = { onAdd(item) }
                )
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    tracks: List<Track>,
    shortTracks: List<Track>,
    favoriteTracks: List<Track>,
    showShortFilter: Boolean,
    playlists: List<MusicPlaylist>,
    smartLists: List<SmartList>,
    tagLists: List<SmartList>,
    favorites: Set<String>,
    selected: Filter,
    onSelected: (Filter) -> Unit,
    order: Order,
    onOrder: (Order) -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onFavorite: (String) -> Unit,
    onAdd: (Track) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenPlaylist: (MusicPlaylist) -> Unit,
    onOpenGroup: (String, String) -> Unit,
    onImportFile: () -> Unit,
    onRefresh: () -> Unit
) {
    var showSort by remember { mutableStateOf(false) }
    val source = remember(tracks, shortTracks, favoriteTracks, selected) {
        when (selected) {
            Filter.FAVORITES -> favoriteTracks
            Filter.SHORT -> shortTracks
            else -> tracks
        }
    }
    val ordered = remember(source, order) {
        when (order) {
            Order.RECENT -> source.sortedByDescending { it.addedMs }
            Order.NAME -> source.sortedBy { it.title.lowercase() }
            Order.ARTIST -> source.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
        }
    }
    val groups = remember(tracks, selected) {
        when (selected) {
            Filter.ALBUMS -> tracks.groupBy { it.album }.toList().sortedBy { it.first.lowercase() }
            Filter.ARTISTS -> tracks.groupBy { it.artist }.toList().sortedBy { it.first.lowercase() }
            Filter.FOLDERS -> tracks.groupBy { it.folder }.toList().sortedBy { folderLabel(it.first).lowercase() }
            else -> emptyList()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 4.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LogoBadge(Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                "Tu biblioteca", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge, color = Ice
            )
            IconButton(onClick = onImportFile) { Icon(Icons.Rounded.Add, "Importar audio", tint = Ice) }
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(Filter.entries.filter { it != Filter.SHORT || showShortFilter }) { item ->
                FilterChip(
                    selected = item == selected,
                    onClick = { onSelected(item) },
                    label = { Text(item.label, fontWeight = FontWeight.SemiBold) },
                    shape = CircleShape,
                    border = null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Cyan,
                        selectedLabelColor = Bg,
                        containerColor = Raised,
                        labelColor = Ice
                    )
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (selected) {
                Filter.SONGS, Filter.FAVORITES, Filter.SHORT -> Box(Modifier.weight(1f)) {
                    Row(
                        Modifier.clip(RoundedCornerShape(6.dp)).clickable { showSort = true }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Sort, null, tint = Ice, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(order.label, color = Ice, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }) {
                        Order.entries.forEach { sort ->
                            DropdownMenuItem(
                                text = { Text(sort.label, color = if (sort == order) Cyan else Ice) },
                                onClick = { onOrder(sort); showSort = false }
                            )
                        }
                    }
                }
                Filter.PLAYLISTS -> {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).clickable(onClick = onCreatePlaylist)
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = Ice, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Nueva playlist", color = Ice, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                else -> Spacer(Modifier.weight(1f).height(40.dp))
            }
            Text(
                when (selected) {
                    Filter.SONGS -> "${tracks.size} canciones"
                    Filter.FAVORITES, Filter.SHORT -> "${source.size} canciones"
                    Filter.FOLDERS -> "${groups.size} carpetas"
                    Filter.PLAYLISTS -> "${playlists.size} playlists"
                    Filter.ALBUMS -> "${groups.size} álbumes"
                    Filter.ARTISTS -> "${groups.size} artistas"
                    Filter.SMART -> "${smartLists.size} listas"
                    Filter.TAGS -> "${tagLists.size} etiquetas"
                },
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp)
            )
            IconButton(onClick = onRefresh) { Icon(Icons.Rounded.Refresh, "Actualizar", tint = Muted) }
        }

        when (selected) {
            Filter.SONGS, Filter.FAVORITES, Filter.SHORT -> when {
                ordered.isEmpty() && selected == Filter.SHORT -> EmptyState(
                    icon = Icons.Rounded.MusicOff,
                    title = "No hay audios cortos",
                    text = "Aquí aparecerán notas de voz y audios más cortos que el límite de Ajustes.",
                    modifier = Modifier.padding(top = 24.dp)
                )
                ordered.isEmpty() && selected == Filter.FAVORITES -> EmptyState(
                    icon = Icons.Rounded.FavoriteBorder,
                    title = "Aún no tienes favoritas",
                    text = "Toca ⋮ en cualquier canción y elige “Me gusta” para guardarla aquí.",
                    modifier = Modifier.padding(top = 24.dp)
                )
                ordered.isEmpty() -> EmptyState(
                    icon = Icons.Rounded.Headphones,
                    title = "Tu música empieza aquí",
                    text = "Copia audios al teléfono o importa un archivo para empezar a escuchar.",
                    modifier = Modifier.padding(top = 24.dp),
                    actionLabel = "Importar audio", onAction = onImportFile,
                    secondaryLabel = "Actualizar biblioteca", onSecondary = onRefresh
                )
                else -> {
                    val listState = rememberLazyListState()
                    val scope = rememberCoroutineScope()
                    fun letterOf(t: Track): Char = t.title.trim().firstOrNull()?.uppercaseChar()
                        ?.takeIf { it.isLetter() } ?: '#'
                    val showIndex = order == Order.NAME && ordered.size > 30
                    val firstIndex = remember(ordered, order) {
                        val map = LinkedHashMap<Char, Int>()
                        ordered.forEachIndexed { i, t -> map.putIfAbsent(letterOf(t), i) }
                        map
                    }
                    Box(Modifier.fillMaxSize()) {
                        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                            items(ordered, key = { it.key }) { item ->
                                TrackRow(
                                    item, item.key in favorites,
                                    onClick = { onPlay(item, ordered) },
                                    onFavorite = { onFavorite(item.key) },
                                    onAdd = { onAdd(item) }
                                )
                            }
                        }
                        if (showIndex) AlphabetIndex(
                            letters = firstIndex.keys.toList(),
                            onPick = { letter ->
                                val target = firstIndex[letter] ?: 0
                                scope.launch { listState.scrollToItem(target) }
                            },
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp).fillMaxHeight(0.7f)
                        )
                    }
                }
            }
            Filter.TAGS -> {
                if (tagLists.isEmpty()) EmptyState(
                    icon = Icons.Rounded.LocalOffer,
                    title = "Aún no hay etiquetas en uso",
                    text = "Toca ⋮ en una canción → “Etiquetas y valoración” para marcarla como Gym, Relax, Fiesta…",
                    modifier = Modifier.padding(top = 24.dp)
                ) else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(tagLists, key = { it.id }) { item ->
                        GroupRow(
                            title = item.title,
                            subtitle = "Etiqueta · ${item.tracks.size} canciones",
                            artKey = item.tracks.firstOrNull()?.key,
                            circle = false,
                            placeholder = Icons.Rounded.LocalOffer,
                            onClick = { onOpenGroup("tag", item.id) }
                        )
                    }
                }
            }
            Filter.SMART -> {
                if (smartLists.isEmpty()) EmptyState(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Aún no hay listas inteligentes",
                    text = "Aparecerán solas a medida que escuches música.",
                    modifier = Modifier.padding(top = 24.dp)
                ) else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(smartLists, key = { it.id }) { item ->
                        GroupRow(
                            title = item.title,
                            subtitle = "${item.subtitle} · ${item.tracks.size}",
                            artKey = item.tracks.firstOrNull()?.key,
                            circle = false,
                            placeholder = Icons.Rounded.AutoAwesome,
                            onClick = { onOpenGroup("smart", item.id) }
                        )
                    }
                }
            }
            Filter.PLAYLISTS -> {
                if (playlists.isEmpty()) EmptyState(
                    icon = Icons.Rounded.QueueMusic,
                    title = "Crea tu primera playlist",
                    text = "Organiza tus canciones y audios a tu manera.",
                    modifier = Modifier.padding(top = 24.dp),
                    actionLabel = "Nueva playlist", onAction = onCreatePlaylist
                ) else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(playlists, key = { it.id }) { item ->
                        GroupRow(
                            title = item.name,
                            subtitle = "Playlist · ${item.uris.size} canciones",
                            artKey = item.uris.firstOrNull(),
                            circle = false,
                            placeholder = Icons.Rounded.QueueMusic,
                            onClick = { onOpenPlaylist(item) }
                        )
                    }
                }
            }
            Filter.ALBUMS, Filter.ARTISTS, Filter.FOLDERS -> {
                val type = when (selected) {
                    Filter.ALBUMS -> "album"
                    Filter.FOLDERS -> "folder"
                    else -> "artist"
                }
                if (groups.isEmpty()) EmptyState(
                    icon = Icons.Rounded.Headphones,
                    title = "Nada por aquí todavía",
                    text = "Cuando tengas música aparecerán tus álbumes y artistas.",
                    modifier = Modifier.padding(top = 24.dp),
                    actionLabel = "Importar audio", onAction = onImportFile
                ) else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(groups, key = { it.first }) { (name, contents) ->
                        GroupRow(
                            title = if (type == "folder") folderLabel(name) else name,
                            subtitle = when (type) {
                                "album" -> "Álbum · ${contents.size} canciones"
                                "folder" -> (if (name.isBlank()) "" else "$name · ") + "${contents.size} canciones"
                                else -> "Artista · ${contents.size} canciones"
                            },
                            artKey = contents.firstOrNull()?.key,
                            circle = type == "artist",
                            placeholder = when (type) {
                                "album" -> Icons.Rounded.Album
                                "folder" -> Icons.Rounded.Folder
                                else -> Icons.Rounded.Person
                            },
                            onClick = { onOpenGroup(type, name) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionScreen(
    title: String,
    subtitle: String,
    tracks: List<Track>,
    circleArt: Boolean,
    favorites: Set<String>,
    onBack: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onFavorite: (String) -> Unit,
    onAdd: (Track) -> Unit,
    onRemove: ((Track) -> Unit)? = null,
    onRename: ((String) -> Unit)? = null,
    onSwap: ((String, String) -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var reorder by remember { mutableStateOf(false) }
    val art by rememberArt(tracks.firstOrNull()?.key, 512)
    val tint = rememberTint(art)
    val artShape = if (circleArt) CircleShape else RoundedCornerShape(6.dp)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(
                    Modifier.fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(tint, Bg)))
                        .statusBarsPadding().padding(top = 56.dp, bottom = 8.dp)
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ArtBox(
                            art, Modifier.size(210.dp).shadow(24.dp, artShape), shape = artShape,
                            placeholder = if (circleArt) Icons.Rounded.Person else Icons.Rounded.MusicNote
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Text(
                        title, modifier = Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.titleLarge, color = Ice,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, modifier = Modifier.padding(horizontal = 16.dp), color = Ice.copy(alpha = 0.7f), fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (tracks.isNotEmpty()) IconButton(onClick = {
                            val shuffled = tracks.shuffled()
                            onPlay(shuffled.first(), shuffled)
                        }) { Icon(Icons.Rounded.Shuffle, "Reproducir al azar", tint = Ice, modifier = Modifier.size(26.dp)) }
                        if (onSwap != null && tracks.size > 1) IconButton(onClick = { reorder = !reorder }) {
                            Icon(
                                Icons.Rounded.SwapVert, "Reordenar canciones",
                                tint = if (reorder) Cyan else Ice, modifier = Modifier.size(26.dp)
                            )
                        }
                        if (onRename != null) IconButton(onClick = { renaming = true }) {
                            Icon(Icons.Rounded.Edit, "Renombrar playlist", tint = Ice, modifier = Modifier.size(26.dp))
                        }
                        if (onExport != null && tracks.isNotEmpty()) IconButton(onClick = onExport) {
                            Icon(Icons.Rounded.Share, "Exportar como M3U", tint = Ice, modifier = Modifier.size(26.dp))
                        }
                        if (onDelete != null) IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Rounded.DeleteOutline, "Eliminar playlist", tint = Ice, modifier = Modifier.size(26.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        if (tracks.isNotEmpty()) PlayButton(
                            playing = false,
                            onClick = { onPlay(tracks.first(), tracks) },
                            size = 56.dp
                        )
                    }
                }
            }
            if (tracks.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.MusicOff,
                        title = "Todavía no hay canciones",
                        text = "Agrega canciones con ⋮ → “Agregar a playlist”.",
                        modifier = Modifier.padding(top = 16.dp)
                    )
                }
            } else {
                itemsIndexed(tracks, key = { _, track -> track.key }) { index, item ->
                    if (reorder && onSwap != null) {
                        ReorderRow(
                            track = item,
                            canUp = index > 0,
                            canDown = index < tracks.lastIndex,
                            onUp = { onSwap(item.key, tracks[index - 1].key) },
                            onDown = { onSwap(item.key, tracks[index + 1].key) }
                        )
                    } else {
                        TrackRow(
                            item, item.key in favorites,
                            onClick = { onPlay(item, tracks) },
                            onFavorite = { onFavorite(item.key) },
                            onAdd = { onAdd(item) },
                            onRemove = if (onRemove != null) ({ onRemove(item) }) else null
                        )
                    }
                }
            }
        }
        IconButton(
            onClick = onBack,
            modifier = Modifier.statusBarsPadding().padding(8.dp)
                .clip(CircleShape).background(Bg.copy(alpha = 0.45f))
        ) { Icon(Icons.Rounded.ArrowBack, "Volver", tint = Ice) }
    }

    if (renaming && onRename != null) {
        var name by remember { mutableStateOf(title) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Renombrar playlist", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(60) }, singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cyan, unfocusedBorderColor = SoftBorder, cursorColor = Cyan
                    )
                )
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { onRename(name); renaming = false }) {
                    Text("Guardar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancelar", color = Muted) } }
        )
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("¿Eliminar playlist?", fontWeight = FontWeight.Bold) },
        text = { Text("Solo se elimina la playlist. Tus archivos de audio se conservan.", color = Muted) },
        confirmButton = {
            TextButton(onClick = { confirmDelete = false; onDelete?.invoke() }) {
                Text("Eliminar", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar", color = Muted) } }
    )
}


@Composable
private fun ReorderRow(track: Track, canUp: Boolean, canDown: Boolean, onUp: () -> Unit, onDown: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtImage(track.key, Modifier.size(44.dp), size = 160)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = Ice, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onUp, enabled = canUp) {
            Icon(Icons.Rounded.KeyboardArrowUp, "Subir", tint = if (canUp) Ice else SoftBorder)
        }
        IconButton(onClick = onDown, enabled = canDown) {
            Icon(Icons.Rounded.KeyboardArrowDown, "Bajar", tint = if (canDown) Ice else SoftBorder)
        }
    }
}

@Composable
private fun EditTrackDialog(
    track: Track,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
    onReset: () -> Unit
) {
    var title by remember(track.key) { mutableStateOf(track.title) }
    var artist by remember(track.key) { mutableStateOf(track.artist) }
    var album by remember(track.key) { mutableStateOf(track.album) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Cyan, unfocusedBorderColor = SoftBorder, cursorColor = Cyan,
        focusedLabelColor = Cyan
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar información", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(120) }, label = { Text("Título") },
                    singleLine = true, shape = RoundedCornerShape(8.dp), colors = fieldColors)
                OutlinedTextField(artist, { artist = it.take(120) }, label = { Text("Artista") },
                    singleLine = true, shape = RoundedCornerShape(8.dp), colors = fieldColors)
                OutlinedTextField(album, { album = it.take(120) }, label = { Text("Álbum") },
                    singleLine = true, shape = RoundedCornerShape(8.dp), colors = fieldColors)
                Text(
                    "Solo cambia cómo se ve en LOQY Music; no modifica el archivo de audio.",
                    color = Muted, fontSize = 12.sp
                )
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = { onSave(title, artist, album) }) {
                Text("Guardar", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text("Restablecer", color = Muted) }
                TextButton(onClick = onDismiss) { Text("Cancelar", color = Muted) }
            }
        }
    )
}
