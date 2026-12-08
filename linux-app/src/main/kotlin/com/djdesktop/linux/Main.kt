package com.djdesktop.linux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

private val DjDarkBg = Color(0xFF0B0E13)
private val DjDarkPanel = Color(0xFF141923)
private val DjDarkPanelRaised = Color(0xFF1C2330)
private val DjLightBg = Color(0xFFF3F6FB)
private val DjLightPanel = Color(0xFFFFFFFF)
private val DjLightPanelRaised = Color(0xFFE9EFF8)

private val DjGreen = Color(0xFF19C37D)
private val DjAmber = Color(0xFFFFB020)

private fun resolveAccentColor(name: String): Color = when (name) {
    "Emerald Green" -> Color(0xFF19C37D)
    "Sunset Amber" -> Color(0xFFFF9800)
    "Royal Purple" -> Color(0xFF9C5CFF)
    "Crimson Club" -> Color(0xFFFF3D68)
    else -> Color(0xFF3E8BFF) // Electric Blue
}

private enum class LinuxPage(val labelEn: String, val labelAr: String, val icon: ImageVector) {
    LIBRARY("Library", "المكتبة", Icons.Filled.LibraryMusic),
    PLAYLISTS("Playlists", "قوائم التشغيل", Icons.Filled.QueueMusic),
    PLAYER("Player", "المشغل", Icons.Filled.PlayCircleFilled),
    QUEUE("Play Queue", "قائمة الانتظار", Icons.Filled.QueueMusic),
    DJ_STUDIO("DJ Studio", "استوديو DJ", Icons.Filled.Album),
    EQUALIZER("Equalizer & FX", "الإكولايزر والمؤثرات", Icons.Filled.GraphicEq),
    ONLINE("Online Music", "موسيقى أونلاين", Icons.Filled.Public),
    AI_MOODS("AI Moods", "الأمزجة الذكية", Icons.Filled.AutoAwesome),
    RADIO("Radio", "الراديو", Icons.Filled.Radio),
    QURAN("Holy Quran", "القرآن الكريم", Icons.Filled.MenuBook),
    MIC("Mic / Karaoke", "المايك والكروكي", Icons.Filled.Mic),
    SETTINGS("Settings & Updates", "الإعدادات والتحديث", Icons.Filled.Settings)
}

fun main() = application {
    println("DJ_LINUX_STARTED")
    val libraryStore = remember { DesktopLibraryStore() }
    var prefsState by remember { mutableStateOf(libraryStore.loadAppPreferences()) }
    val windowState = rememberWindowState(
        width = if (prefsState.compactMode) 960.dp else 1380.dp,
        height = if (prefsState.compactMode) 640.dp else 880.dp,
        placement = if (prefsState.fullScreenMode) WindowPlacement.Fullscreen else WindowPlacement.Floating
    )

    val mainEngine = remember { DesktopAudioEngine(DspTarget.MASTER) }
    val deckAEngine = remember { DesktopAudioEngine(DspTarget.DECK_A) }
    val deckBEngine = remember { DesktopAudioEngine(DspTarget.DECK_B) }
    val onlineEngine = remember { LinuxUnifiedOnlineMusicEngine() }
    val aiAssistant = remember { LinuxAiMoodAssistant() }
    val autoUpdater = remember { LinuxAutoUpdater(libraryStore) }

    var crossfader by remember { mutableStateOf(0.5f) }

    DisposableEffect(Unit) {
        autoUpdater.startLifecycleAutomaticChecks()
        onDispose {
            mainEngine.close()
            deckAEngine.close()
            deckBEngine.close()
        }
    }

    Window(
        onCloseRequest = ::exitApplication,
        title = "DJ Desktop Studio • Linux Pro v${LinuxAutoUpdater.CURRENT_LINUX_VERSION}",
        state = windowState,
        onPreviewKeyEvent = { event ->
            if (event.type == KeyEventType.KeyDown) {
                when (event.key) {
                    Key.F11 -> {
                        val nextFull = windowState.placement != WindowPlacement.Fullscreen
                        windowState.placement = if (nextFull) WindowPlacement.Fullscreen else WindowPlacement.Floating
                        prefsState = prefsState.copy(fullScreenMode = nextFull)
                        libraryStore.saveAppPreferences(prefsState)
                        true
                    }
                    Key.DirectionLeft -> {
                        if (event.isAltPressed) {
                            crossfader = (crossfader - 0.08f).coerceIn(0f, 1f)
                            true
                        } else false
                    }
                    Key.DirectionRight -> {
                        if (event.isAltPressed) {
                            crossfader = (crossfader + 0.08f).coerceIn(0f, 1f)
                            true
                        } else false
                    }
                    else -> false
                }
            } else false
        }
    ) {
        val accentColor = resolveAccentColor(prefsState.accentColorName)
        val colorScheme = if (prefsState.isDarkTheme) {
            darkColorScheme(
                primary = accentColor,
                secondary = DjGreen,
                tertiary = DjAmber,
                background = DjDarkBg,
                surface = DjDarkPanel,
                surfaceVariant = DjDarkPanelRaised,
                onBackground = Color(0xFFF3F6FB),
                onSurface = Color(0xFFF3F6FB),
                onSurfaceVariant = Color(0xFFA0ACBE)
            )
        } else {
            lightColorScheme(
                primary = accentColor,
                secondary = DjGreen,
                tertiary = DjAmber,
                background = DjLightBg,
                surface = DjLightPanel,
                surfaceVariant = DjLightPanelRaised,
                onBackground = Color(0xFF111622),
                onSurface = Color(0xFF111622),
                onSurfaceVariant = Color(0xFF536075)
            )
        }

        MaterialTheme(colorScheme = colorScheme) {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (prefsState.isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                DjDesktopRootApp(
                    mainEngine = mainEngine,
                    deckAEngine = deckAEngine,
                    deckBEngine = deckBEngine,
                    onlineEngine = onlineEngine,
                    aiAssistant = aiAssistant,
                    autoUpdater = autoUpdater,
                    libraryStore = libraryStore,
                    prefsState = prefsState,
                    crossfader = crossfader,
                    onCrossfaderChange = { crossfader = it.coerceIn(0f, 1f) },
                    onUpdatePrefs = { transform ->
                        prefsState = transform(prefsState)
                        libraryStore.saveAppPreferences(prefsState)
                        windowState.placement = if (prefsState.fullScreenMode) WindowPlacement.Fullscreen else WindowPlacement.Floating
                    },
                    onRestartApp = {
                        runCatching {
                            val restartCommand = run {
                                val userLauncher = java.io.File(
                                    System.getProperty("user.home"),
                                    ".local/bin/dj-desktop-android-port"
                                )
                                val launcherPath = if (userLauncher.canExecute()) {
                                    userLauncher.absolutePath
                                } else {
                                    "/usr/local/bin/dj-desktop-android-port"
                                }
                                val quotedLauncher = "'" + launcherPath.replace("'", "'\\''") + "'"
                                "sleep 1; nohup $quotedLauncher >/dev/null 2>&1 &"
                            }
                            ProcessBuilder("sh", "-c", restartCommand).start()
                        }
                        exitApplication()
                    }
                )
            }
        }
    }
}

@Composable
private fun DjDesktopRootApp(
    mainEngine: DesktopAudioEngine,
    deckAEngine: DesktopAudioEngine,
    deckBEngine: DesktopAudioEngine,
    onlineEngine: LinuxUnifiedOnlineMusicEngine,
    aiAssistant: LinuxAiMoodAssistant,
    autoUpdater: LinuxAutoUpdater,
    libraryStore: DesktopLibraryStore,
    prefsState: AppPreferencesState,
    crossfader: Float,
    onCrossfaderChange: (Float) -> Unit,
    onUpdatePrefs: ((AppPreferencesState) -> AppPreferencesState) -> Unit,
    onRestartApp: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val mainSnapshot by mainEngine.state.collectAsState()
    val deckASnapshot by deckAEngine.state.collectAsState()
    val deckBSnapshot by deckBEngine.state.collectAsState()
    val updaterState by autoUpdater.state.collectAsState()

    val isArabic = prefsState.isArabic
    val accentColor = resolveAccentColor(prefsState.accentColorName)
    val bgColor = if (prefsState.isDarkTheme) DjDarkBg else DjLightBg
    val panelColor = if (prefsState.isDarkTheme) DjDarkPanel else DjLightPanel
    val panelRaisedColor = if (prefsState.isDarkTheme) DjDarkPanelRaised else DjLightPanelRaised

    var selectedPage by remember { mutableStateOf(LinuxPage.LIBRARY) }
    var tracks by remember {
        mutableStateOf(
            libraryStore.loadTracks().ifEmpty {
                DesktopLibrary.scanDirectory(File(System.getProperty("user.home"), "Music"))
            }
        )
    }
    var favorites by remember { mutableStateOf(libraryStore.loadFavorites()) }
    var onlineFavorites by remember { mutableStateOf(libraryStore.loadOnlineFavorites()) }
    var playlists by remember { mutableStateOf(libraryStore.loadPlaylists()) }
    var customMoods by remember { mutableStateOf(libraryStore.loadCustomMoods()) }
    var recentlyPlayed by remember { mutableStateOf(libraryStore.loadRecentlyPlayed()) }
    var playbackQueue by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var queueIndex by remember { mutableStateOf(-1) }
    var playbackMode by remember { mutableStateOf(PlaybackMode.ORDER) }
    var lastHandledFinishedTrackId by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var masterVolume by remember { mutableStateOf(0.85f) }
    var availableMixers by remember { mutableStateOf(DesktopAudioEngine.listOutputMixers()) }
    var isTransitioning by remember { mutableStateOf(false) }

    // Apply selected output devices & latency
    LaunchedEffect(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs) {
        mainEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
        deckAEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
        deckBEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
    }

    // Apply crossfader curve gains to Deck A and Deck B
    LaunchedEffect(crossfader, prefsState.crossfaderCurve) {
        val (gainA, gainB) = evaluateCrossfaderGains(crossfader, prefsState.crossfaderCurve)
        deckAEngine.setCrossfaderMultiplier(gainA)
        deckBEngine.setCrossfaderMultiplier(gainB)
    }

    // Persist tracks & favorites
    LaunchedEffect(tracks) { libraryStore.saveTracks(tracks) }
    LaunchedEffect(favorites) { libraryStore.saveFavorites(favorites) }

    fun loadTrackToDeck(isDeckA: Boolean, track: DesktopTrack, autoPlay: Boolean = false) {
        val cues = libraryStore.loadHotCues(track.id)
        if (isDeckA) {
            deckAEngine.loadTrack(track, cues, autoPlay)
        } else {
            deckBEngine.loadTrack(track, cues, autoPlay)
        }
        libraryStore.recordRecentlyPlayed(track)
        recentlyPlayed = libraryStore.loadRecentlyPlayed()
    }

    fun playQueueAt(index: Int) {
        val track = playbackQueue.getOrNull(index) ?: return
        queueIndex = index
        lastHandledFinishedTrackId = ""
        mainEngine.loadTrack(track, libraryStore.loadHotCues(track.id), autoPlay = true)
        libraryStore.recordRecentlyPlayed(track)
        recentlyPlayed = libraryStore.loadRecentlyPlayed()
    }

    fun startPlaybackQueue(source: List<DesktopTrack>, selectedTrack: DesktopTrack) {
        playbackQueue = (source + selectedTrack).distinctBy { it.id }
        playQueueAt(playbackQueue.indexOfFirst { it.id == selectedTrack.id }.coerceAtLeast(0))
    }

    fun addToQueue(track: DesktopTrack) {
        if (playbackQueue.none { it.id == track.id }) playbackQueue = playbackQueue + track
    }

    fun playNextTrack(automatic: Boolean = false) {
        val next = PlaybackQueueRules.nextIndex(
            playbackQueue.size, queueIndex, playbackMode, automatic = automatic
        )
        if (next != null) playQueueAt(next)
    }

    fun playPreviousTrack() {
        if (mainSnapshot.positionMs > 3_500L) {
            mainEngine.seekToMs(0L)
            return
        }
        val previous = PlaybackQueueRules.previousIndex(playbackQueue.size, queueIndex, playbackMode)
        if (previous != null) playQueueAt(previous)
    }

    fun moveQueueTrack(from: Int, to: Int) {
        if (from !in playbackQueue.indices || to !in playbackQueue.indices || from == to) return
        val currentId = playbackQueue.getOrNull(queueIndex)?.id
        val reordered = playbackQueue.toMutableList()
        val moved = reordered.removeAt(from)
        reordered.add(to, moved)
        playbackQueue = reordered
        queueIndex = currentId?.let { id -> reordered.indexOfFirst { it.id == id } } ?: -1
    }

    fun removeQueueTrack(index: Int) {
        if (index !in playbackQueue.indices) return
        val currentId = playbackQueue.getOrNull(queueIndex)?.id
        val remaining = playbackQueue.toMutableList().apply { removeAt(index) }
        playbackQueue = remaining
        queueIndex = currentId?.let { id -> remaining.indexOfFirst { it.id == id } } ?: -1
    }

    fun setMainCue() {
        val trackId = mainSnapshot.track?.id ?: return
        val cues = mainEngine.setHotCue(0, if (prefsState.isArabic) "علامة" else "CUE")
        libraryStore.saveHotCues(trackId, cues)
    }

    fun triggerMainCue() {
        if (mainSnapshot.hotCues.any { it.index == 0 }) mainEngine.triggerHotCue(0)
    }

    // Smooth Timed Auto-Transition helper
    fun triggerSmoothCrossfade() {
        if (isTransitioning) return
        scope.launch {
            isTransitioning = true
            val startX = crossfader
            val targetX = if (startX <= 0.5f) 1.0f else 0.0f
            val durationMs = (prefsState.autoTransitionSeconds.coerceIn(2, 16) * 1000L)
            val steps = 40
            val stepDelay = (durationMs / steps).coerceAtLeast(25L)

            // Ensure target deck starts playing if loaded
            if (targetX > 0.5f && deckBSnapshot.track != null && !deckBSnapshot.isPlaying) {
                deckBEngine.syncToTargetDeck(deckASnapshot)
                deckBEngine.togglePlayPause()
            } else if (targetX < 0.5f && deckASnapshot.track != null && !deckASnapshot.isPlaying) {
                deckAEngine.syncToTargetDeck(deckBSnapshot)
                deckAEngine.togglePlayPause()
            }

            for (i in 1..steps) {
                val frac = i.toFloat() / steps.toFloat()
                onCrossfaderChange(startX + (targetX - startX) * frac)
                delay(stepDelay)
            }
            isTransitioning = false
        }
    }

    // Smart Auto-DJ background supervisor (manual controls remain active at all times)
    LaunchedEffect(
        prefsState.autoDjEnabled,
        deckASnapshot.positionMs,
        deckBSnapshot.positionMs,
        deckASnapshot.isPlaying,
        deckBSnapshot.isPlaying
    ) {
        if (!prefsState.autoDjEnabled || isTransitioning) return@LaunchedEffect
        val thresholdMs = (prefsState.autoTransitionSeconds.coerceIn(2, 16) + 2) * 1000L

        if (deckASnapshot.isPlaying && deckASnapshot.durationMs > 15_000L) {
            val remainingA = deckASnapshot.durationMs - deckASnapshot.positionMs
            if (remainingA in 500L..thresholdMs && crossfader < 0.7f) {
                if (deckBSnapshot.track == null && tracks.isNotEmpty()) {
                    val rec = aiAssistant.recommendNextDjTrack(deckASnapshot.track, tracks)
                    if (rec != null) {
                        loadTrackToDeck(isDeckA = false, track = rec.nextTrack, autoPlay = true)
                        deckBEngine.setPitchFactor(rec.targetPitchFactor)
                    }
                }
                triggerSmoothCrossfade()
            }
        } else if (deckBSnapshot.isPlaying && deckBSnapshot.durationMs > 15_000L) {
            val remainingB = deckBSnapshot.durationMs - deckBSnapshot.positionMs
            if (remainingB in 500L..thresholdMs && crossfader > 0.3f) {
                if (deckASnapshot.track == null && tracks.isNotEmpty()) {
                    val rec = aiAssistant.recommendNextDjTrack(deckBSnapshot.track, tracks)
                    if (rec != null) {
                        loadTrackToDeck(isDeckA = true, track = rec.nextTrack, autoPlay = true)
                        deckAEngine.setPitchFactor(rec.targetPitchFactor)
                    }
                }
                triggerSmoothCrossfade()
            }
        }
    }

    LaunchedEffect(mainSnapshot.status, mainSnapshot.track?.id) {
        val finishedId = mainSnapshot.track?.id.orEmpty()
        if (finishedId.isNotBlank() &&
            mainSnapshot.status.startsWith("Finished:") &&
            lastHandledFinishedTrackId != finishedId
        ) {
            lastHandledFinishedTrackId = finishedId
            playNextTrack(automatic = true)
        }
    }

    val filteredTracks = remember(tracks, query, favoritesOnly, favorites) {
        tracks.filter { track ->
            val favMatch = !favoritesOnly || track.pathOrUrl in favorites
            val queryMatch = query.isBlank() ||
                track.title.contains(query, ignoreCase = true) ||
                track.artist.contains(query, ignoreCase = true) ||
                track.category.contains(query, ignoreCase = true) ||
                track.mood.contains(query, ignoreCase = true)
            favMatch && queryMatch
        }
    }
    val allAvailableTracks = remember(tracks, onlineFavorites, recentlyPlayed) {
        (tracks + onlineFavorites + recentlyPlayed).distinctBy { it.id }
    }

    fun resolvePlaylistTracks(playlist: DesktopPlaylist): List<DesktopTrack> =
        playlist.trackPaths.mapNotNull { savedPath ->
            allAvailableTracks.firstOrNull { track ->
                track.id == savedPath || track.pathOrUrl == savedPath || track.effectiveStreamUrl == savedPath
            }
        }.distinctBy { it.id }

    fun addTrackToPlaylist(track: DesktopTrack, playlistId: String) {
        playlists = playlists.map { playlist ->
            if (playlist.id == playlistId &&
                playlist.trackPaths.none { it == track.effectiveStreamUrl || it == track.pathOrUrl }
            ) playlist.copy(trackPaths = playlist.trackPaths + track.effectiveStreamUrl) else playlist
        }
        libraryStore.savePlaylists(playlists)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = bgColor) {
        Column(Modifier.fillMaxSize()) {
            // Customizable Top Desktop Toolbar
            CustomizableTopToolbar(
                prefsState = prefsState,
                updaterState = updaterState,
                query = query,
                onQueryChange = { query = it },
                accentColor = accentColor,
                panelColor = panelColor,
                onOpenSettingsUpdater = { selectedPage = LinuxPage.SETTINGS },
                onUpdatePrefs = onUpdatePrefs
            )

            // Update Available Notification Banner (if a new Linux release was detected)
            if (updaterState.phase == LinuxUpdaterPhase.UPDATE_AVAILABLE ||
                updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL ||
                updaterState.restartRequired
            ) {
                Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.SystemUpdateAlt, null, tint = accentColor)
                            Text(
                                if (isArabic) updaterState.statusMessageAr else updaterState.statusMessageEn,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    when {
                                        updaterState.restartRequired -> onRestartApp()
                                        updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL -> autoUpdater.installVerifiedUpdate()
                                        else -> autoUpdater.downloadAvailableUpdate()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    when {
                                        updaterState.restartRequired -> if (isArabic) "إعادة تشغيل التطبيق" else "Restart App"
                                        updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL -> if (isArabic) "تثبيت التحديث الآن" else "Install Verified Update"
                                        else -> if (isArabic) "تنزيل التحديث" else "Download Update"
                                    },
                                    fontSize = 11.sp
                                )
                            }
                            TextButton(onClick = { selectedPage = LinuxPage.SETTINGS }) {
                                Text(if (isArabic) "التفاصيل" else "Release Notes", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            Row(Modifier.weight(1f).fillMaxWidth()) {
                // Left Navigation Rail / Sidebar (hidden in compact/mini mode if collapsed)
                if (!prefsState.compactMode) {
                    AppNavigationSidebar(
                        selectedPage = selectedPage,
                        trackCount = tracks.size,
                        favoriteCount = favorites.size,
                        isArabic = isArabic,
                        accentColor = accentColor,
                        panelColor = panelColor,
                        panelRaisedColor = panelRaisedColor,
                        onSelectPage = { selectedPage = it },
                        onOpenFiles = {
                            val chosen = chooseAudioFiles()
                            if (chosen.isNotEmpty()) {
                                tracks = (tracks + DesktopLibrary.fromFiles(chosen)).distinctBy { it.pathOrUrl }
                            }
                        },
                        onScanFolder = {
                            val folder = chooseDirectory()
                            if (folder != null) {
                                tracks = (tracks + DesktopLibrary.scanDirectory(folder)).distinctBy { it.pathOrUrl }
                            }
                        }
                    )
                } else {
                    // Compact Mini Navigation Strip
                    CompactIconRail(
                        selectedPage = selectedPage,
                        accentColor = accentColor,
                        panelColor = panelColor,
                        onSelectPage = { selectedPage = it }
                    )
                }

                // Active Page Content
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedPage) {
                        LinuxPage.LIBRARY -> ProLibraryPage(
                            tracks = filteredTracks,
                            allTracks = tracks,
                            favorites = favorites,
                            playlists = playlists,
                            recentlyPlayed = recentlyPlayed,
                            activeTrack = mainSnapshot.track,
                            query = query,
                            favoritesOnly = favoritesOnly,
                            visibleColumns = prefsState.visibleLibraryColumns,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onQueryChange = { query = it },
                            onToggleFavoritesOnly = { favoritesOnly = !favoritesOnly },
                            onToggleFavorite = { track ->
                                favorites = if (track.pathOrUrl in favorites) favorites - track.pathOrUrl else favorites + track.pathOrUrl
                            },
                            onOpenFiles = {
                                val chosen = chooseAudioFiles()
                                if (chosen.isNotEmpty()) {
                                    tracks = (tracks + DesktopLibrary.fromFiles(chosen)).distinctBy { it.pathOrUrl }
                                }
                            },
                            onScanFolder = {
                                val folder = chooseDirectory()
                                if (folder != null) {
                                    tracks = (tracks + DesktopLibrary.scanDirectory(folder)).distinctBy { it.pathOrUrl }
                                }
                            },
                            onExportPlaylistM3u = {
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "Export Library / Playlist (.m3u8)"
                                    selectedFile = File("DJ-Library-Playlist.m3u8")
                                }
                                if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                                    DesktopLibrary.exportM3u8(filteredTracks, chooser.selectedFile)
                                }
                            },
                            onImportPlaylistM3u = {
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "Import Playlist (.m3u / .m3u8)"
                                }
                                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION && chooser.selectedFile != null) {
                                    val imported = DesktopLibrary.importM3u8(chooser.selectedFile)
                                    tracks = (tracks + imported).distinctBy { it.id }
                                }
                            },
                            onRemoveDuplicates = {
                                val deduped = tracks.distinctBy { it.normalizedSignature }
                                tracks = deduped
                            },
                            onPlayMain = { track -> startPlaybackQueue(filteredTracks, track) },
                            onAddToQueue = ::addToQueue,
                            onAddToPlaylist = ::addTrackToPlaylist,
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.PLAYLISTS -> LinuxPlaylistsPage(
                            playlists = playlists,
                            availableTracks = allAvailableTracks,
                            queuedTracks = playbackQueue,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            onCreatePlaylist = { name, source ->
                                val selected = source.distinctBy { it.id }
                                if (name.isNotBlank() && selected.isNotEmpty()) {
                                    val created = DesktopPlaylist(
                                        id = "pl_${System.currentTimeMillis()}",
                                        name = name,
                                        trackPaths = selected.map { it.effectiveStreamUrl }
                                    )
                                    playlists = playlists + created
                                    libraryStore.savePlaylists(playlists)
                                }
                            },
                            onPlayPlaylist = { playlist ->
                                val playlistTracks = resolvePlaylistTracks(playlist)
                                if (playlistTracks.isNotEmpty()) {
                                    startPlaybackQueue(playlistTracks, playlistTracks.first())
                                    selectedPage = LinuxPage.PLAYER
                                }
                            },
                            onQueuePlaylist = { playlist ->
                                playbackQueue = resolvePlaylistTracks(playlist)
                                queueIndex = -1
                                selectedPage = LinuxPage.QUEUE
                            },
                            onDeletePlaylist = { id ->
                                playlists = playlists.filterNot { it.id == id }
                                libraryStore.savePlaylists(playlists)
                            }
                        )

                        LinuxPage.QUEUE -> LinuxPlaybackQueuePage(
                            queueTracks = playbackQueue,
                            currentQueueIndex = queueIndex,
                            currentTrackId = mainSnapshot.track?.id,
                            playbackMode = playbackMode,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            onPlayTrack = ::playQueueAt,
                            onRemoveTrack = ::removeQueueTrack,
                            onMoveTrack = ::moveQueueTrack,
                            onClearQueue = {
                                playbackQueue = emptyList()
                                queueIndex = -1
                            },
                            onNextTrack = { playNextTrack() },
                            onPlaybackModeChange = { playbackMode = it }
                        )

                        LinuxPage.PLAYER -> ProPlayerPage(
                            snapshot = mainSnapshot,
                            masterVolume = masterVolume,
                            queueCount = playbackQueue.size,
                            playbackMode = playbackMode,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            hasCue = mainSnapshot.hotCues.any { it.index == 0 },
                            onPlayPause = mainEngine::togglePlayPause,
                            onStop = mainEngine::stop,
                            onSeekFraction = mainEngine::seekToFraction,
                            onVolumeChange = {
                                masterVolume = it
                                mainEngine.setVolume(it)
                            },
                            onPrevious = ::playPreviousTrack,
                            onNext = { playNextTrack() },
                            onSeekBackward = {
                                mainEngine.seekToMs((mainSnapshot.positionMs - 10_000L).coerceAtLeast(0L))
                            },
                            onSeekForward = {
                                val target = mainSnapshot.positionMs + 10_000L
                                mainEngine.seekToMs(
                                    if (mainSnapshot.durationMs > 0L) target.coerceAtMost(mainSnapshot.durationMs) else target
                                )
                            },
                            onSetCue = ::setMainCue,
                            onTriggerCue = ::triggerMainCue,
                            onPlaybackModeChange = { playbackMode = it },
                            onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                            onSendToDeckA = {
                                mainSnapshot.track?.let {
                                    loadTrackToDeck(true, it, autoPlay = false)
                                    selectedPage = LinuxPage.DJ_STUDIO
                                }
                            },
                            onSendToDeckB = {
                                mainSnapshot.track?.let {
                                    loadTrackToDeck(false, it, autoPlay = false)
                                    selectedPage = LinuxPage.DJ_STUDIO
                                }
                            }
                        )

                        LinuxPage.DJ_STUDIO -> ProDjStudioPage(
                            deckAEngine = deckAEngine,
                            deckBEngine = deckBEngine,
                            deckASnapshot = deckASnapshot,
                            deckBSnapshot = deckBSnapshot,
                            tracks = tracks,
                            libraryStore = libraryStore,
                            crossfader = crossfader,
                            crossfaderCurve = prefsState.crossfaderCurve,
                            autoDjEnabled = prefsState.autoDjEnabled,
                            transitionSeconds = prefsState.autoTransitionSeconds,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onCrossfaderChange = onCrossfaderChange,
                            onCurveChange = { curve -> onUpdatePrefs { it.copy(crossfaderCurve = curve) } },
                            onAutoDjToggle = { en -> onUpdatePrefs { it.copy(autoDjEnabled = en) } },
                            onTransitionSecondsChange = { sec -> onUpdatePrefs { it.copy(autoTransitionSeconds = sec) } },
                            onTriggerAutoTransition = ::triggerSmoothCrossfade,
                            onLoadTrackToDeck = { isA, track -> loadTrackToDeck(isA, track, autoPlay = false) }
                        )

                        LinuxPage.EQUALIZER -> ProEqualizerAndDspPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor
                        )

                        LinuxPage.ONLINE -> UnifiedOnlineMusicPage(
                            onlineEngine = onlineEngine,
                            aiAssistant = aiAssistant,
                            localLibrary = tracks,
                            onlineFavorites = onlineFavorites,
                            customMoods = customMoods,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onPlayTrack = { track -> startPlaybackQueue(listOf(track), track) },
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onToggleOnlineFavorite = { track ->
                                val exists = onlineFavorites.any { it.id == track.id }
                                onlineFavorites = if (exists) onlineFavorites.filterNot { it.id == track.id } else onlineFavorites + track
                                libraryStore.saveOnlineFavorites(onlineFavorites)
                            },
                            onSaveMixAsPlaylist = { name, mixTracks ->
                                val newPl = DesktopPlaylist(
                                    id = "pl_${System.currentTimeMillis()}",
                                    name = name,
                                    trackPaths = mixTracks.map { it.effectiveStreamUrl }
                                )
                                playlists = playlists + newPl
                                libraryStore.savePlaylists(playlists)
                            },
                            onAddDownloadedTrackToLibrary = { localTrack ->
                                tracks = (tracks + localTrack).distinctBy { it.pathOrUrl }
                            }
                        )

                        LinuxPage.AI_MOODS -> AiMoodsStudioPage(
                            aiAssistant = aiAssistant,
                            allTracks = tracks,
                            customMoods = customMoods,
                            currentDeckATrack = deckASnapshot.track ?: mainSnapshot.track,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onAddCustomMood = { cm ->
                                customMoods = customMoods + cm
                                libraryStore.saveCustomMoods(customMoods)
                            },
                            onDeleteCustomMood = { id ->
                                customMoods = customMoods.filterNot { it.id == id }
                                libraryStore.saveCustomMoods(customMoods)
                            },
                            onPlayMoodList = { list ->
                                list.firstOrNull()?.let { first ->
                                    startPlaybackQueue(list, first)
                                    loadTrackToDeck(true, first, autoPlay = false)
                                }
                                list.getOrNull(1)?.let { second ->
                                    loadTrackToDeck(false, second, autoPlay = false)
                                }
                            },
                            onSendRecommendedToDeckB = { track, pitch ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                deckBEngine.setPitchFactor(pitch)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.RADIO -> EnhancedRadioPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            activeTrack = mainSnapshot.track,
                            playerStatus = mainSnapshot.status,
                            isPlaying = mainSnapshot.isPlaying,
                            queueCount = playbackQueue.size,
                            onPlayStation = { station, radioQueue ->
                                val queueWithResolvedStation = radioQueue.map { queued ->
                                    if (queued.id == station.id) station else queued
                                }
                                startPlaybackQueue(queueWithResolvedStation, station)
                            },
                            onAddToQueue = ::addToQueue,
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                            onStop = mainEngine::stop
                        )

                        LinuxPage.QURAN -> EnhancedQuranPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onPlayTrack = { startPlaybackQueue(listOf(it), it) },
                            onSendToDeckA = {
                                loadTrackToDeck(true, it, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.MIC -> ProMicPage(isArabic = isArabic, accentColor = accentColor, panelColor = panelColor, panelRaisedColor = panelRaisedColor)

                        LinuxPage.SETTINGS -> SettingsAndUpdaterPage(
                            updater = autoUpdater,
                            prefsState = prefsState,
                            availableMixers = availableMixers,
                            tracks = tracks,
                            libraryStore = libraryStore,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onUpdatePreferences = onUpdatePrefs,
                            onClearLibrary = {
                                tracks = emptyList()
                                favorites = emptySet()
                                libraryStore.clear()
                            },
                            onBackupRestored = { restored -> tracks = restored },
                            onRestartApp = onRestartApp
                        )
                    }
                }
            }

            // Bottom Persistent Player & Quick Deck Status Dock
            BottomPlayerDock(
                mainSnapshot = mainSnapshot,
                deckASnapshot = deckASnapshot,
                deckBSnapshot = deckBSnapshot,
                volume = masterVolume,
                isArabic = isArabic,
                accentColor = accentColor,
                onPlayPause = mainEngine::togglePlayPause,
                onStop = mainEngine::stop,
                onPrevious = ::playPreviousTrack,
                onNext = { playNextTrack() },
                queueCount = playbackQueue.size,
                onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                onVolume = {
                    masterVolume = it
                    mainEngine.setVolume(it)
                },
                onOpenPlayer = { selectedPage = LinuxPage.PLAYER },
                onOpenDjStudio = { selectedPage = LinuxPage.DJ_STUDIO }
            )
        }
    }
}

@Composable
private fun CustomizableTopToolbar(
    prefsState: AppPreferencesState,
    updaterState: LinuxUpdaterUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    accentColor: Color,
    panelColor: Color,
    onOpenSettingsUpdater: () -> Unit,
    onUpdatePrefs: ((AppPreferencesState) -> AppPreferencesState) -> Unit
) {
    val isArabic = prefsState.isArabic
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        modifier = Modifier.fillMaxWidth().height(54.dp)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Filled.Album, null, tint = accentColor, modifier = Modifier.size(22.dp))
            Text(
                "DJ Studio Linux v${LinuxAutoUpdater.CURRENT_LINUX_VERSION}",
                fontWeight = FontWeight.Black,
                fontSize = 14.sp
            )

            Spacer(Modifier.weight(1f))

            if (prefsState.pinnedSearchInToolbar) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.width(240.dp).height(42.dp),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    placeholder = { Text(if (isArabic) "بحث سريع..." else "Quick search...", fontSize = 11.sp) }
                )
            }

            if (prefsState.pinnedDeviceInToolbar) {
                Surface(color = accentColor.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Speaker, null, tint = accentColor, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            prefsState.masterOutputDevice.ifBlank { "Default Audio" },
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            if (prefsState.pinnedUpdaterInToolbar) {
                AssistChip(
                    onClick = onOpenSettingsUpdater,
                    leadingIcon = { Icon(Icons.Filled.SystemUpdateAlt, null, modifier = Modifier.size(14.dp)) },
                    label = {
                        Text(
                            when (updaterState.phase) {
                                LinuxUpdaterPhase.UPDATE_AVAILABLE -> "Update v${updaterState.availableRelease?.cleanVersion}!"
                                LinuxUpdaterPhase.READY_TO_INSTALL -> "Install Ready!"
                                LinuxUpdaterPhase.CHECKING -> "Checking..."
                                else -> "v${updaterState.currentVersion}"
                            },
                            fontSize = 10.sp
                        )
                    }
                )
            }

            if (prefsState.pinnedThemeInToolbar) {
                IconButton(onClick = { onUpdatePrefs { it.copy(isDarkTheme = !it.isDarkTheme) } }) {
                    Icon(
                        if (prefsState.isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = "Toggle Theme"
                    )
                }
            }

            if (prefsState.pinnedLanguageInToolbar) {
                OutlinedButton(
                    onClick = { onUpdatePrefs { it.copy(isArabic = !it.isArabic) } },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text(if (isArabic) "EN" else "عربي", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Compact Mode & Full-Screen Toggles
            IconButton(onClick = { onUpdatePrefs { it.copy(compactMode = !it.compactMode) } }) {
                Icon(Icons.Filled.ViewCompact, contentDescription = "Compact Mode")
            }
            IconButton(onClick = { onUpdatePrefs { it.copy(fullScreenMode = !it.fullScreenMode) } }) {
                Icon(
                    if (prefsState.fullScreenMode) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = "Fullscreen (F11)"
                )
            }
        }
    }
}

@Composable
private fun AppNavigationSidebar(
    selectedPage: LinuxPage,
    trackCount: Int,
    favoriteCount: Int,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onSelectPage: (LinuxPage) -> Unit,
    onOpenFiles: () -> Unit,
    onScanFolder: () -> Unit
) {
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier.width(236.dp).fillMaxHeight()
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(accentColor, DjGreen))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Album, contentDescription = null, tint = Color.Black)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("DJ Studio Pro", fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Text(
                        if (isArabic) "نسخة Linux الاحترافية" else "Linux Pro Edition",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            LinuxPage.entries.forEach { page ->
                val active = page == selectedPage
                Surface(
                    color = if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent,
                    shape = RoundedCornerShape(11.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clickable { onSelectPage(page) }
                ) {
                    Row(Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            page.icon,
                            contentDescription = null,
                            tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (isArabic) page.labelAr else page.labelEn,
                            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Surface(color = panelRaisedColor, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isArabic) "$trackCount مقطع • $favoriteCount مفضلة"
                        else "$trackCount tracks • $favoriteCount favorites",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onOpenFiles, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                        Icon(Icons.Filled.AudioFile, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "إضافة ملفات" else "Add Files", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onScanFolder, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                        Icon(Icons.Filled.CreateNewFolder, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "فحص مجلد" else "Scan Folder", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactIconRail(
    selectedPage: LinuxPage,
    accentColor: Color,
    panelColor: Color,
    onSelectPage: (LinuxPage) -> Unit
) {
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier.width(60.dp).fillMaxHeight()
    ) {
        Column(
            Modifier.fillMaxSize().padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LinuxPage.entries.forEach { page ->
                val active = page == selectedPage
                IconButton(onClick = { onSelectPage(page) }) {
                    Icon(
                        page.icon,
                        contentDescription = page.labelEn,
                        tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ProLibraryPage(
    tracks: List<DesktopTrack>,
    allTracks: List<DesktopTrack>,
    favorites: Set<String>,
    playlists: List<DesktopPlaylist>,
    recentlyPlayed: List<DesktopTrack>,
    activeTrack: DesktopTrack?,
    query: String,
    favoritesOnly: Boolean,
    visibleColumns: Set<String>,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onQueryChange: (String) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onToggleFavorite: (DesktopTrack) -> Unit,
    onOpenFiles: () -> Unit,
    onScanFolder: () -> Unit,
    onExportPlaylistM3u: () -> Unit,
    onImportPlaylistM3u: () -> Unit,
    onRemoveDuplicates: () -> Unit,
    onPlayMain: (DesktopTrack) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onAddToPlaylist: (DesktopTrack, String) -> Unit,
    onLoadDeckA: (DesktopTrack) -> Unit,
    onLoadDeckB: (DesktopTrack) -> Unit
) {
    var selectedCategoryTab by remember { mutableStateOf("All") }
    var showRecentOnly by remember { mutableStateOf(false) }

    val displayed = remember(tracks, recentlyPlayed, selectedCategoryTab, showRecentOnly) {
        val base = if (showRecentOnly) recentlyPlayed else tracks
        if (selectedCategoryTab == "All") base
        else base.filter { it.category.equals(selectedCategoryTab, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    if (isArabic) "مكتبة الموسيقى الاحترافية وتنظيم المجموعات" else "Pro Music Library, Auto-Organizer & Playlists",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (isArabic) "تحليل تلقائي لـ BPM، المفتاح الموسيقي Camelot، المزاج، والتصنيف مع دعم استيراد وتصدير M3U8"
                    else "Automatic BPM, Camelot harmonic key, mood & category organization with M3U8 playlist import/export and duplicate cleanup",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = favoritesOnly,
                    onClick = onToggleFavoritesOnly,
                    label = { Text(if (isArabic) "المفضلة" else "Favorites", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = showRecentOnly,
                    onClick = { showRecentOnly = !showRecentOnly },
                    label = { Text(if (isArabic) "شُغّل مؤخراً (${recentlyPlayed.size})" else "History (${recentlyPlayed.size})", fontSize = 11.sp) }
                )
                OutlinedButton(onClick = onImportPlaylistM3u) {
                    Text(if (isArabic) "استيراد M3U8" else "Import M3U8", fontSize = 11.sp)
                }
                OutlinedButton(onClick = onExportPlaylistM3u, enabled = displayed.isNotEmpty()) {
                    Text(if (isArabic) "تصدير M3U8" else "Export M3U8", fontSize = 11.sp)
                }
                OutlinedButton(onClick = onRemoveDuplicates, enabled = allTracks.size > 1) {
                    Text(if (isArabic) "إزالة التكرار" else "Deduplicate", fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Auto-Organized Category Filter Row
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "Arabic", "English", "Classic & Oldies", "Sudanese Arabic", "Sudanese English", "Afro / Afrobeat", "Mixed Arabic & English").forEach { cat ->
                FilterChip(
                    selected = selectedCategoryTab == cat,
                    onClick = { selectedCategoryTab = cat },
                    label = { Text(cat, fontSize = 11.sp) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (displayed.isEmpty()) {
            Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.QueueMusic, null, tint = accentColor, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (isArabic) "أضف ملفات صوتية أو افحص مجلد الموسيقى أو افتح صفحة الموسيقى الأونلاين الموحدة"
                        else "Add audio files, scan your Music folder, or open the Unified Online Music page",
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onOpenFiles) { Text(if (isArabic) "اختيار ملفات صوتية" else "Choose Audio Files") }
                        OutlinedButton(onClick = onScanFolder) { Text(if (isArabic) "فحص مجلد" else "Scan Folder") }
                    }
                }
            }
        } else {
            Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(displayed, key = { it.id }) { track ->
                        val active = activeTrack?.id == track.id
                        val isFav = track.pathOrUrl in favorites
                        Surface(
                            color = if (active) accentColor.copy(alpha = 0.16f) else panelRaisedColor,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                var playlistMenuExpanded by remember(track.id) { mutableStateOf(false) }
                                IconButton(onClick = { onToggleFavorite(track) }) {
                                    Icon(
                                        if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (isFav) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val metaParts = buildList {
                                        if ("Artist" in visibleColumns) add(track.artist)
                                        if ("Category" in visibleColumns) add(track.category)
                                        if ("Mood" in visibleColumns) add(track.mood)
                                        if ("BPM" in visibleColumns) add("${track.bpm.toInt()} BPM")
                                        if ("Key" in visibleColumns) add("Key ${track.musicalKey}")
                                    }
                                    Text(
                                        metaParts.joinToString(" • "),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onAddToQueue(track) }) {
                                    Icon(Icons.Filled.QueueMusic, contentDescription = if (isArabic) "إضافة إلى قائمة الانتظار" else "Add to queue")
                                }
                                Box {
                                    IconButton(onClick = { playlistMenuExpanded = true }) {
                                        Icon(Icons.Filled.PlaylistAdd, contentDescription = if (isArabic) "إضافة إلى قائمة تشغيل" else "Add to playlist")
                                    }
                                    DropdownMenu(
                                        expanded = playlistMenuExpanded,
                                        onDismissRequest = { playlistMenuExpanded = false }
                                    ) {
                                        if (playlists.isEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text(if (isArabic) "أنشئ قائمة من تبويب قوائم التشغيل" else "Create a playlist in Playlists") },
                                                onClick = { playlistMenuExpanded = false },
                                                enabled = false
                                            )
                                        } else {
                                            playlists.forEach { playlist ->
                                                DropdownMenuItem(
                                                    text = { Text(playlist.name) },
                                                    onClick = {
                                                        onAddToPlaylist(track, playlist.id)
                                                        playlistMenuExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                Button(
                                    onClick = { onPlayMain(track) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isArabic) "تشغيل" else "Play", fontSize = 11.sp)
                                }
                                Spacer(Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = { onLoadDeckA(track) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("Deck A", fontSize = 11.sp) }
                                Spacer(Modifier.width(4.dp))
                                OutlinedButton(
                                    onClick = { onLoadDeckB(track) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("Deck B", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProPlayerPage(
    snapshot: AudioEngineSnapshot,
    masterVolume: Float,
    queueCount: Int,
    playbackMode: PlaybackMode,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    hasCue: Boolean,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onSetCue: () -> Unit,
    onTriggerCue: () -> Unit,
    onPlaybackModeChange: (PlaybackMode) -> Unit,
    onOpenQueue: () -> Unit,
    onSendToDeckA: () -> Unit,
    onSendToDeckB: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    if (isArabic) "المشغل الرئيسي الاحترافي" else "Master Audio Player & Visualizer",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (isArabic) "تحكم كامل في الانتقال، الكيو، وقائمة التشغيل"
                    else "Full transport, cue and playlist controls",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            OutlinedButton(onClick = onOpenQueue) {
                Icon(Icons.Filled.QueueMusic, null, modifier = Modifier.size(17.dp))
                Text(if (isArabic) "قائمة الانتظار ($queueCount)" else "Queue ($queueCount)")
            }
        }
        Surface(color = panelColor, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(84.dp).clip(RoundedCornerShape(20.dp))
                            .background(Brush.linearGradient(listOf(accentColor, DjGreen))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.MusicNote, null, tint = Color.Black, modifier = Modifier.size(42.dp))
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            snapshot.track?.title ?: if (isArabic) "لا يوجد مقطع محمّل" else "No track loaded",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                        Text(
                            snapshot.track?.let { "\${it.artist} • \${it.category} • \${it.mood} • \${snapshot.effectiveBpm} BPM (\${snapshot.camelotKey})" }
                                ?: if (isArabic) "اختر أغنية من المكتبة أو الأونلاين" else "Select a track from Library or Online Music",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                        Text(snapshot.status, color = accentColor, fontSize = 11.sp)
                    }
                }

                Slider(value = snapshot.progress, onValueChange = onSeekFraction, enabled = snapshot.durationMs > 0)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatClock(snapshot.positionMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatClock(snapshot.durationMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onPrevious, enabled = snapshot.track != null || queueCount > 0) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = if (isArabic) "السابق" else "Previous")
                    }
                    OutlinedButton(onClick = onSeekBackward, enabled = snapshot.track != null) {
                        Icon(Icons.Filled.Replay10, null)
                        Text(if (isArabic) "10 ث" else "10s")
                    }
                    Button(onClick = onPlayPause, enabled = snapshot.track != null) {
                        Icon(if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (snapshot.isPlaying) (if (isArabic) "إيقاف مؤقت" else "Pause") else (if (isArabic) "تشغيل" else "Play"))
                    }
                    OutlinedButton(onClick = onStop, enabled = snapshot.track != null) {
                        Icon(Icons.Filled.Stop, null)
                        Text(if (isArabic) "إيقاف" else "Stop")
                    }
                    OutlinedButton(onClick = onSeekForward, enabled = snapshot.track != null) {
                        Text(if (isArabic) "10 ث" else "10s")
                        Icon(Icons.Filled.Forward10, null)
                    }
                    IconButton(onClick = onNext, enabled = snapshot.track != null || queueCount > 0) {
                        Icon(Icons.Filled.SkipNext, contentDescription = if (isArabic) "التالي" else "Next")
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onSetCue, enabled = snapshot.track != null) {
                        Text(if (isArabic) "تعيين CUE" else "Set CUE")
                    }
                    OutlinedButton(onClick = onTriggerCue, enabled = hasCue) {
                        Text(if (isArabic) "رجوع إلى CUE" else "Return to CUE")
                    }
                    OutlinedButton(onClick = onSendToDeckA, enabled = snapshot.track != null) { Text("→ Deck A") }
                    OutlinedButton(onClick = onSendToDeckB, enabled = snapshot.track != null) { Text("→ Deck B") }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Filled.VolumeUp, null)
                    Slider(value = masterVolume, onValueChange = onVolumeChange, modifier = Modifier.width(140.dp))
                }
            }
        }
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isArabic) "نظام التشغيل" else "Playback Mode", fontWeight = FontWeight.Bold)
                PlaybackModeSelector(playbackMode, isArabic, onPlaybackModeChange)
                Text(
                    when (playbackMode) {
                        PlaybackMode.ORDER -> if (isArabic) "يشغّل الأغاني حسب ترتيب قائمة الانتظار." else "Plays tracks in queue order."
                        PlaybackMode.SHUFFLE -> if (isArabic) "يختار أغنية مختلفة عشوائياً من قائمة الانتظار." else "Chooses a different random track from the queue."
                        PlaybackMode.REPEAT_ONE -> if (isArabic) "يعيد الأغنية الحالية تلقائياً." else "Repeats the current track."
                        PlaybackMode.REPEAT_ALL -> if (isArabic) "يعيد القائمة من أولها بعد آخر أغنية." else "Restarts the queue after the last track."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun ProMicPage(
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color
) {
    val engine = remember { DesktopMicEngine() }
    val status by engine.status.collectAsState()
    val mixers = remember {
        runCatching {
            javax.sound.sampled.AudioSystem.getMixerInfo().filter { info ->
                runCatching { javax.sound.sampled.AudioSystem.getMixer(info).targetLineInfo.isNotEmpty() }.getOrDefault(false)
            }
        }.getOrDefault(emptyList())
    }
    var selectedInput by remember { mutableStateOf(mixers.firstOrNull()?.name.orEmpty()) }
    var echoEnabled by remember { mutableStateOf(true) }
    var recordEnabled by remember { mutableStateOf(false) }
    val active = status.startsWith("Starting") || status.startsWith("Microphone monitoring") || status.startsWith("Recording WAV")
    DisposableEffect(engine) { onDispose { engine.close() } }

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(if (isArabic) "المايك والكروكي الاحترافي" else "Microphone & Karaoke Studio", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(14.dp))
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isArabic) "تأثير الصدى المباشر (Live Mic Echo)" else "Live Microphone Echo DSP", fontWeight = FontWeight.Bold)
                    Switch(checked = echoEnabled, onCheckedChange = { echoEnabled = it }, enabled = !active)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isArabic) "تسجيل صوت المايك كملف WAV" else "Record Microphone to WAV File", fontWeight = FontWeight.Bold)
                    Switch(checked = recordEnabled, onCheckedChange = { recordEnabled = it }, enabled = !active)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            if (active) engine.stop()
                            else {
                                val file = if (recordEnabled) File(System.getProperty("user.home"), "Music/DJ-Mic-${System.currentTimeMillis()}.wav") else null
                                engine.start(selectedInput.ifBlank { null }, file, echoEnabled)
                            }
                        },
                        enabled = mixers.isNotEmpty() || active
                    ) {
                        Icon(if (active) Icons.Filled.Stop else Icons.Filled.Mic, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (active) (if (isArabic) "إيقاف المايك" else "Stop Mic") else (if (isArabic) "بدء المايك" else "Start Mic"))
                    }
                    Text(status, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun BottomPlayerDock(
    mainSnapshot: AudioEngineSnapshot,
    deckASnapshot: AudioEngineSnapshot,
    deckBSnapshot: AudioEngineSnapshot,
    volume: Float,
    isArabic: Boolean,
    accentColor: Color,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    queueCount: Int,
    onOpenQueue: () -> Unit,
    onVolume: (Float) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenDjStudio: () -> Unit
) {
    Surface(
        color = Color(0xFF10141C),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        modifier = Modifier.fillMaxWidth().height(74.dp)
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.MusicNote, null, tint = accentColor)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.widthIn(min = 140.dp, max = 260.dp).clickable(onClick = onOpenPlayer)) {
                Text(
                    mainSnapshot.track?.title ?: if (isArabic) "لا يوجد تشغيل رئيسي" else "Nothing playing",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    mainSnapshot.track?.artist ?: if (isArabic) "اختر مقطعاً من المكتبة أو الأونلاين" else "Select from Library or Online Music",
                    fontSize = 10.sp,
                    color = Color(0xFFA0ACBE),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(16.dp))

            // Quick Deck A & Deck B live badges
            Surface(
                color = Color(0xFF1C2330),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable(onClick = onOpenDjStudio)
            ) {
                Text(
                    "Deck A: ${deckASnapshot.track?.title?.take(18) ?: "Empty"} (${deckASnapshot.effectiveBpm.toInt()} BPM)",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 10.sp,
                    color = accentColor
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = Color(0xFF1C2330),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable(onClick = onOpenDjStudio)
            ) {
                Text(
                    "Deck B: ${deckBSnapshot.track?.title?.take(18) ?: "Empty"} (${deckBSnapshot.effectiveBpm.toInt()} BPM)",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 10.sp,
                    color = DjGreen
                )
            }

            Spacer(Modifier.weight(1f))

            IconButton(onClick = onPrevious) { Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = Color.White) }
            IconButton(onClick = onStop) { Icon(Icons.Filled.Stop, null, tint = Color.White) }
            FilledIconButton(onClick = onPlayPause, enabled = mainSnapshot.track != null) {
                Icon(if (mainSnapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
            }
            IconButton(onClick = onNext) { Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = Color.White) }
            TextButton(onClick = onOpenQueue) { Text("Q $queueCount", color = accentColor, fontSize = 10.sp) }
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Filled.VolumeUp, null, tint = Color(0xFFA0ACBE))
            Slider(value = volume, onValueChange = onVolume, modifier = Modifier.width(120.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "${formatClock(mainSnapshot.positionMs)} / ${formatClock(mainSnapshot.durationMs)}",
                color = Color(0xFFA0ACBE),
                fontSize = 10.sp
            )
        }
    }
}

private fun chooseAudioFiles(): List<File> {
    val chooser = JFileChooser().apply {
        dialogTitle = "Select audio files for DJ Desktop Studio"
        isMultiSelectionEnabled = true
        fileFilter = FileNameExtensionFilter(
            "Audio files (MP3, WAV, OGG, FLAC, AIFF)",
            *DesktopLibrary.supportedExtensions.toTypedArray()
        )
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFiles?.toList().orEmpty()
    } else emptyList()
}

private fun chooseDirectory(): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Select music folder to scan"
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

private fun formatClock(milliseconds: Long): String {
    if (milliseconds <= 0L) return "00:00"
    val totalSeconds = milliseconds / 1000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
}HOME/.local/bin/dj-desktop-android-port"; if [ -x "${'
                            ).start()
                        }
                        exitApplication()
                    }
                )
            }
        }
    }
}

@Composable
private fun DjDesktopRootApp(
    mainEngine: DesktopAudioEngine,
    deckAEngine: DesktopAudioEngine,
    deckBEngine: DesktopAudioEngine,
    onlineEngine: LinuxUnifiedOnlineMusicEngine,
    aiAssistant: LinuxAiMoodAssistant,
    autoUpdater: LinuxAutoUpdater,
    libraryStore: DesktopLibraryStore,
    prefsState: AppPreferencesState,
    crossfader: Float,
    onCrossfaderChange: (Float) -> Unit,
    onUpdatePrefs: ((AppPreferencesState) -> AppPreferencesState) -> Unit,
    onRestartApp: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val mainSnapshot by mainEngine.state.collectAsState()
    val deckASnapshot by deckAEngine.state.collectAsState()
    val deckBSnapshot by deckBEngine.state.collectAsState()
    val updaterState by autoUpdater.state.collectAsState()

    val isArabic = prefsState.isArabic
    val accentColor = resolveAccentColor(prefsState.accentColorName)
    val bgColor = if (prefsState.isDarkTheme) DjDarkBg else DjLightBg
    val panelColor = if (prefsState.isDarkTheme) DjDarkPanel else DjLightPanel
    val panelRaisedColor = if (prefsState.isDarkTheme) DjDarkPanelRaised else DjLightPanelRaised

    var selectedPage by remember { mutableStateOf(LinuxPage.LIBRARY) }
    var tracks by remember {
        mutableStateOf(
            libraryStore.loadTracks().ifEmpty {
                DesktopLibrary.scanDirectory(File(System.getProperty("user.home"), "Music"))
            }
        )
    }
    var favorites by remember { mutableStateOf(libraryStore.loadFavorites()) }
    var onlineFavorites by remember { mutableStateOf(libraryStore.loadOnlineFavorites()) }
    var playlists by remember { mutableStateOf(libraryStore.loadPlaylists()) }
    var customMoods by remember { mutableStateOf(libraryStore.loadCustomMoods()) }
    var recentlyPlayed by remember { mutableStateOf(libraryStore.loadRecentlyPlayed()) }
    var playbackQueue by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var queueIndex by remember { mutableStateOf(-1) }
    var playbackMode by remember { mutableStateOf(PlaybackMode.ORDER) }
    var lastHandledFinishedTrackId by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var masterVolume by remember { mutableStateOf(0.85f) }
    var availableMixers by remember { mutableStateOf(DesktopAudioEngine.listOutputMixers()) }
    var isTransitioning by remember { mutableStateOf(false) }

    // Apply selected output devices & latency
    LaunchedEffect(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs) {
        mainEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
        deckAEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
        deckBEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
    }

    // Apply crossfader curve gains to Deck A and Deck B
    LaunchedEffect(crossfader, prefsState.crossfaderCurve) {
        val (gainA, gainB) = evaluateCrossfaderGains(crossfader, prefsState.crossfaderCurve)
        deckAEngine.setCrossfaderMultiplier(gainA)
        deckBEngine.setCrossfaderMultiplier(gainB)
    }

    // Persist tracks & favorites
    LaunchedEffect(tracks) { libraryStore.saveTracks(tracks) }
    LaunchedEffect(favorites) { libraryStore.saveFavorites(favorites) }

    fun loadTrackToDeck(isDeckA: Boolean, track: DesktopTrack, autoPlay: Boolean = false) {
        val cues = libraryStore.loadHotCues(track.id)
        if (isDeckA) {
            deckAEngine.loadTrack(track, cues, autoPlay)
        } else {
            deckBEngine.loadTrack(track, cues, autoPlay)
        }
        libraryStore.recordRecentlyPlayed(track)
        recentlyPlayed = libraryStore.loadRecentlyPlayed()
    }

    fun playQueueAt(index: Int) {
        val track = playbackQueue.getOrNull(index) ?: return
        queueIndex = index
        lastHandledFinishedTrackId = ""
        mainEngine.loadTrack(track, libraryStore.loadHotCues(track.id), autoPlay = true)
        libraryStore.recordRecentlyPlayed(track)
        recentlyPlayed = libraryStore.loadRecentlyPlayed()
    }

    fun startPlaybackQueue(source: List<DesktopTrack>, selectedTrack: DesktopTrack) {
        playbackQueue = (source + selectedTrack).distinctBy { it.id }
        playQueueAt(playbackQueue.indexOfFirst { it.id == selectedTrack.id }.coerceAtLeast(0))
    }

    fun addToQueue(track: DesktopTrack) {
        if (playbackQueue.none { it.id == track.id }) playbackQueue = playbackQueue + track
    }

    fun playNextTrack(automatic: Boolean = false) {
        val next = PlaybackQueueRules.nextIndex(
            playbackQueue.size, queueIndex, playbackMode, automatic = automatic
        )
        if (next != null) playQueueAt(next)
    }

    fun playPreviousTrack() {
        if (mainSnapshot.positionMs > 3_500L) {
            mainEngine.seekToMs(0L)
            return
        }
        val previous = PlaybackQueueRules.previousIndex(playbackQueue.size, queueIndex, playbackMode)
        if (previous != null) playQueueAt(previous)
    }

    fun moveQueueTrack(from: Int, to: Int) {
        if (from !in playbackQueue.indices || to !in playbackQueue.indices || from == to) return
        val currentId = playbackQueue.getOrNull(queueIndex)?.id
        val reordered = playbackQueue.toMutableList()
        val moved = reordered.removeAt(from)
        reordered.add(to, moved)
        playbackQueue = reordered
        queueIndex = currentId?.let { id -> reordered.indexOfFirst { it.id == id } } ?: -1
    }

    fun removeQueueTrack(index: Int) {
        if (index !in playbackQueue.indices) return
        val currentId = playbackQueue.getOrNull(queueIndex)?.id
        val remaining = playbackQueue.toMutableList().apply { removeAt(index) }
        playbackQueue = remaining
        queueIndex = currentId?.let { id -> remaining.indexOfFirst { it.id == id } } ?: -1
    }

    fun setMainCue() {
        val trackId = mainSnapshot.track?.id ?: return
        val cues = mainEngine.setHotCue(0, if (prefsState.isArabic) "علامة" else "CUE")
        libraryStore.saveHotCues(trackId, cues)
    }

    fun triggerMainCue() {
        if (mainSnapshot.hotCues.any { it.index == 0 }) mainEngine.triggerHotCue(0)
    }

    // Smooth Timed Auto-Transition helper
    fun triggerSmoothCrossfade() {
        if (isTransitioning) return
        scope.launch {
            isTransitioning = true
            val startX = crossfader
            val targetX = if (startX <= 0.5f) 1.0f else 0.0f
            val durationMs = (prefsState.autoTransitionSeconds.coerceIn(2, 16) * 1000L)
            val steps = 40
            val stepDelay = (durationMs / steps).coerceAtLeast(25L)

            // Ensure target deck starts playing if loaded
            if (targetX > 0.5f && deckBSnapshot.track != null && !deckBSnapshot.isPlaying) {
                deckBEngine.syncToTargetDeck(deckASnapshot)
                deckBEngine.togglePlayPause()
            } else if (targetX < 0.5f && deckASnapshot.track != null && !deckASnapshot.isPlaying) {
                deckAEngine.syncToTargetDeck(deckBSnapshot)
                deckAEngine.togglePlayPause()
            }

            for (i in 1..steps) {
                val frac = i.toFloat() / steps.toFloat()
                onCrossfaderChange(startX + (targetX - startX) * frac)
                delay(stepDelay)
            }
            isTransitioning = false
        }
    }

    // Smart Auto-DJ background supervisor (manual controls remain active at all times)
    LaunchedEffect(
        prefsState.autoDjEnabled,
        deckASnapshot.positionMs,
        deckBSnapshot.positionMs,
        deckASnapshot.isPlaying,
        deckBSnapshot.isPlaying
    ) {
        if (!prefsState.autoDjEnabled || isTransitioning) return@LaunchedEffect
        val thresholdMs = (prefsState.autoTransitionSeconds.coerceIn(2, 16) + 2) * 1000L

        if (deckASnapshot.isPlaying && deckASnapshot.durationMs > 15_000L) {
            val remainingA = deckASnapshot.durationMs - deckASnapshot.positionMs
            if (remainingA in 500L..thresholdMs && crossfader < 0.7f) {
                if (deckBSnapshot.track == null && tracks.isNotEmpty()) {
                    val rec = aiAssistant.recommendNextDjTrack(deckASnapshot.track, tracks)
                    if (rec != null) {
                        loadTrackToDeck(isDeckA = false, track = rec.nextTrack, autoPlay = true)
                        deckBEngine.setPitchFactor(rec.targetPitchFactor)
                    }
                }
                triggerSmoothCrossfade()
            }
        } else if (deckBSnapshot.isPlaying && deckBSnapshot.durationMs > 15_000L) {
            val remainingB = deckBSnapshot.durationMs - deckBSnapshot.positionMs
            if (remainingB in 500L..thresholdMs && crossfader > 0.3f) {
                if (deckASnapshot.track == null && tracks.isNotEmpty()) {
                    val rec = aiAssistant.recommendNextDjTrack(deckBSnapshot.track, tracks)
                    if (rec != null) {
                        loadTrackToDeck(isDeckA = true, track = rec.nextTrack, autoPlay = true)
                        deckAEngine.setPitchFactor(rec.targetPitchFactor)
                    }
                }
                triggerSmoothCrossfade()
            }
        }
    }

    LaunchedEffect(mainSnapshot.status, mainSnapshot.track?.id) {
        val finishedId = mainSnapshot.track?.id.orEmpty()
        if (finishedId.isNotBlank() &&
            mainSnapshot.status.startsWith("Finished:") &&
            lastHandledFinishedTrackId != finishedId
        ) {
            lastHandledFinishedTrackId = finishedId
            playNextTrack(automatic = true)
        }
    }

    val filteredTracks = remember(tracks, query, favoritesOnly, favorites) {
        tracks.filter { track ->
            val favMatch = !favoritesOnly || track.pathOrUrl in favorites
            val queryMatch = query.isBlank() ||
                track.title.contains(query, ignoreCase = true) ||
                track.artist.contains(query, ignoreCase = true) ||
                track.category.contains(query, ignoreCase = true) ||
                track.mood.contains(query, ignoreCase = true)
            favMatch && queryMatch
        }
    }
    val allAvailableTracks = remember(tracks, onlineFavorites, recentlyPlayed) {
        (tracks + onlineFavorites + recentlyPlayed).distinctBy { it.id }
    }

    fun resolvePlaylistTracks(playlist: DesktopPlaylist): List<DesktopTrack> =
        playlist.trackPaths.mapNotNull { savedPath ->
            allAvailableTracks.firstOrNull { track ->
                track.id == savedPath || track.pathOrUrl == savedPath || track.effectiveStreamUrl == savedPath
            }
        }.distinctBy { it.id }

    fun addTrackToPlaylist(track: DesktopTrack, playlistId: String) {
        playlists = playlists.map { playlist ->
            if (playlist.id == playlistId &&
                playlist.trackPaths.none { it == track.effectiveStreamUrl || it == track.pathOrUrl }
            ) playlist.copy(trackPaths = playlist.trackPaths + track.effectiveStreamUrl) else playlist
        }
        libraryStore.savePlaylists(playlists)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = bgColor) {
        Column(Modifier.fillMaxSize()) {
            // Customizable Top Desktop Toolbar
            CustomizableTopToolbar(
                prefsState = prefsState,
                updaterState = updaterState,
                query = query,
                onQueryChange = { query = it },
                accentColor = accentColor,
                panelColor = panelColor,
                onOpenSettingsUpdater = { selectedPage = LinuxPage.SETTINGS },
                onUpdatePrefs = onUpdatePrefs
            )

            // Update Available Notification Banner (if a new Linux release was detected)
            if (updaterState.phase == LinuxUpdaterPhase.UPDATE_AVAILABLE ||
                updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL ||
                updaterState.restartRequired
            ) {
                Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.SystemUpdateAlt, null, tint = accentColor)
                            Text(
                                if (isArabic) updaterState.statusMessageAr else updaterState.statusMessageEn,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    when {
                                        updaterState.restartRequired -> onRestartApp()
                                        updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL -> autoUpdater.installVerifiedUpdate()
                                        else -> autoUpdater.downloadAvailableUpdate()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    when {
                                        updaterState.restartRequired -> if (isArabic) "إعادة تشغيل التطبيق" else "Restart App"
                                        updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL -> if (isArabic) "تثبيت التحديث الآن" else "Install Verified Update"
                                        else -> if (isArabic) "تنزيل التحديث" else "Download Update"
                                    },
                                    fontSize = 11.sp
                                )
                            }
                            TextButton(onClick = { selectedPage = LinuxPage.SETTINGS }) {
                                Text(if (isArabic) "التفاصيل" else "Release Notes", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            Row(Modifier.weight(1f).fillMaxWidth()) {
                // Left Navigation Rail / Sidebar (hidden in compact/mini mode if collapsed)
                if (!prefsState.compactMode) {
                    AppNavigationSidebar(
                        selectedPage = selectedPage,
                        trackCount = tracks.size,
                        favoriteCount = favorites.size,
                        isArabic = isArabic,
                        accentColor = accentColor,
                        panelColor = panelColor,
                        panelRaisedColor = panelRaisedColor,
                        onSelectPage = { selectedPage = it },
                        onOpenFiles = {
                            val chosen = chooseAudioFiles()
                            if (chosen.isNotEmpty()) {
                                tracks = (tracks + DesktopLibrary.fromFiles(chosen)).distinctBy { it.pathOrUrl }
                            }
                        },
                        onScanFolder = {
                            val folder = chooseDirectory()
                            if (folder != null) {
                                tracks = (tracks + DesktopLibrary.scanDirectory(folder)).distinctBy { it.pathOrUrl }
                            }
                        }
                    )
                } else {
                    // Compact Mini Navigation Strip
                    CompactIconRail(
                        selectedPage = selectedPage,
                        accentColor = accentColor,
                        panelColor = panelColor,
                        onSelectPage = { selectedPage = it }
                    )
                }

                // Active Page Content
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedPage) {
                        LinuxPage.LIBRARY -> ProLibraryPage(
                            tracks = filteredTracks,
                            allTracks = tracks,
                            favorites = favorites,
                            playlists = playlists,
                            recentlyPlayed = recentlyPlayed,
                            activeTrack = mainSnapshot.track,
                            query = query,
                            favoritesOnly = favoritesOnly,
                            visibleColumns = prefsState.visibleLibraryColumns,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onQueryChange = { query = it },
                            onToggleFavoritesOnly = { favoritesOnly = !favoritesOnly },
                            onToggleFavorite = { track ->
                                favorites = if (track.pathOrUrl in favorites) favorites - track.pathOrUrl else favorites + track.pathOrUrl
                            },
                            onOpenFiles = {
                                val chosen = chooseAudioFiles()
                                if (chosen.isNotEmpty()) {
                                    tracks = (tracks + DesktopLibrary.fromFiles(chosen)).distinctBy { it.pathOrUrl }
                                }
                            },
                            onScanFolder = {
                                val folder = chooseDirectory()
                                if (folder != null) {
                                    tracks = (tracks + DesktopLibrary.scanDirectory(folder)).distinctBy { it.pathOrUrl }
                                }
                            },
                            onExportPlaylistM3u = {
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "Export Library / Playlist (.m3u8)"
                                    selectedFile = File("DJ-Library-Playlist.m3u8")
                                }
                                if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                                    DesktopLibrary.exportM3u8(filteredTracks, chooser.selectedFile)
                                }
                            },
                            onImportPlaylistM3u = {
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "Import Playlist (.m3u / .m3u8)"
                                }
                                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION && chooser.selectedFile != null) {
                                    val imported = DesktopLibrary.importM3u8(chooser.selectedFile)
                                    tracks = (tracks + imported).distinctBy { it.id }
                                }
                            },
                            onRemoveDuplicates = {
                                val deduped = tracks.distinctBy { it.normalizedSignature }
                                tracks = deduped
                            },
                            onPlayMain = { track -> startPlaybackQueue(filteredTracks, track) },
                            onAddToQueue = ::addToQueue,
                            onAddToPlaylist = ::addTrackToPlaylist,
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.PLAYLISTS -> LinuxPlaylistsPage(
                            playlists = playlists,
                            availableTracks = allAvailableTracks,
                            queuedTracks = playbackQueue,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            onCreatePlaylist = { name, source ->
                                val selected = source.distinctBy { it.id }
                                if (name.isNotBlank() && selected.isNotEmpty()) {
                                    val created = DesktopPlaylist(
                                        id = "pl_${System.currentTimeMillis()}",
                                        name = name,
                                        trackPaths = selected.map { it.effectiveStreamUrl }
                                    )
                                    playlists = playlists + created
                                    libraryStore.savePlaylists(playlists)
                                }
                            },
                            onPlayPlaylist = { playlist ->
                                val playlistTracks = resolvePlaylistTracks(playlist)
                                if (playlistTracks.isNotEmpty()) {
                                    startPlaybackQueue(playlistTracks, playlistTracks.first())
                                    selectedPage = LinuxPage.PLAYER
                                }
                            },
                            onQueuePlaylist = { playlist ->
                                playbackQueue = resolvePlaylistTracks(playlist)
                                queueIndex = -1
                                selectedPage = LinuxPage.QUEUE
                            },
                            onDeletePlaylist = { id ->
                                playlists = playlists.filterNot { it.id == id }
                                libraryStore.savePlaylists(playlists)
                            }
                        )

                        LinuxPage.QUEUE -> LinuxPlaybackQueuePage(
                            queueTracks = playbackQueue,
                            currentQueueIndex = queueIndex,
                            currentTrackId = mainSnapshot.track?.id,
                            playbackMode = playbackMode,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            onPlayTrack = ::playQueueAt,
                            onRemoveTrack = ::removeQueueTrack,
                            onMoveTrack = ::moveQueueTrack,
                            onClearQueue = {
                                playbackQueue = emptyList()
                                queueIndex = -1
                            },
                            onNextTrack = { playNextTrack() },
                            onPlaybackModeChange = { playbackMode = it }
                        )

                        LinuxPage.PLAYER -> ProPlayerPage(
                            snapshot = mainSnapshot,
                            masterVolume = masterVolume,
                            queueCount = playbackQueue.size,
                            playbackMode = playbackMode,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            hasCue = mainSnapshot.hotCues.any { it.index == 0 },
                            onPlayPause = mainEngine::togglePlayPause,
                            onStop = mainEngine::stop,
                            onSeekFraction = mainEngine::seekToFraction,
                            onVolumeChange = {
                                masterVolume = it
                                mainEngine.setVolume(it)
                            },
                            onPrevious = ::playPreviousTrack,
                            onNext = { playNextTrack() },
                            onSeekBackward = {
                                mainEngine.seekToMs((mainSnapshot.positionMs - 10_000L).coerceAtLeast(0L))
                            },
                            onSeekForward = {
                                val target = mainSnapshot.positionMs + 10_000L
                                mainEngine.seekToMs(
                                    if (mainSnapshot.durationMs > 0L) target.coerceAtMost(mainSnapshot.durationMs) else target
                                )
                            },
                            onSetCue = ::setMainCue,
                            onTriggerCue = ::triggerMainCue,
                            onPlaybackModeChange = { playbackMode = it },
                            onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                            onSendToDeckA = {
                                mainSnapshot.track?.let {
                                    loadTrackToDeck(true, it, autoPlay = false)
                                    selectedPage = LinuxPage.DJ_STUDIO
                                }
                            },
                            onSendToDeckB = {
                                mainSnapshot.track?.let {
                                    loadTrackToDeck(false, it, autoPlay = false)
                                    selectedPage = LinuxPage.DJ_STUDIO
                                }
                            }
                        )

                        LinuxPage.DJ_STUDIO -> ProDjStudioPage(
                            deckAEngine = deckAEngine,
                            deckBEngine = deckBEngine,
                            deckASnapshot = deckASnapshot,
                            deckBSnapshot = deckBSnapshot,
                            tracks = tracks,
                            libraryStore = libraryStore,
                            crossfader = crossfader,
                            crossfaderCurve = prefsState.crossfaderCurve,
                            autoDjEnabled = prefsState.autoDjEnabled,
                            transitionSeconds = prefsState.autoTransitionSeconds,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onCrossfaderChange = onCrossfaderChange,
                            onCurveChange = { curve -> onUpdatePrefs { it.copy(crossfaderCurve = curve) } },
                            onAutoDjToggle = { en -> onUpdatePrefs { it.copy(autoDjEnabled = en) } },
                            onTransitionSecondsChange = { sec -> onUpdatePrefs { it.copy(autoTransitionSeconds = sec) } },
                            onTriggerAutoTransition = ::triggerSmoothCrossfade,
                            onLoadTrackToDeck = { isA, track -> loadTrackToDeck(isA, track, autoPlay = false) }
                        )

                        LinuxPage.EQUALIZER -> ProEqualizerAndDspPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor
                        )

                        LinuxPage.ONLINE -> UnifiedOnlineMusicPage(
                            onlineEngine = onlineEngine,
                            aiAssistant = aiAssistant,
                            localLibrary = tracks,
                            onlineFavorites = onlineFavorites,
                            customMoods = customMoods,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onPlayTrack = { track -> startPlaybackQueue(listOf(track), track) },
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onToggleOnlineFavorite = { track ->
                                val exists = onlineFavorites.any { it.id == track.id }
                                onlineFavorites = if (exists) onlineFavorites.filterNot { it.id == track.id } else onlineFavorites + track
                                libraryStore.saveOnlineFavorites(onlineFavorites)
                            },
                            onSaveMixAsPlaylist = { name, mixTracks ->
                                val newPl = DesktopPlaylist(
                                    id = "pl_${System.currentTimeMillis()}",
                                    name = name,
                                    trackPaths = mixTracks.map { it.effectiveStreamUrl }
                                )
                                playlists = playlists + newPl
                                libraryStore.savePlaylists(playlists)
                            },
                            onAddDownloadedTrackToLibrary = { localTrack ->
                                tracks = (tracks + localTrack).distinctBy { it.pathOrUrl }
                            }
                        )

                        LinuxPage.AI_MOODS -> AiMoodsStudioPage(
                            aiAssistant = aiAssistant,
                            allTracks = tracks,
                            customMoods = customMoods,
                            currentDeckATrack = deckASnapshot.track ?: mainSnapshot.track,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onAddCustomMood = { cm ->
                                customMoods = customMoods + cm
                                libraryStore.saveCustomMoods(customMoods)
                            },
                            onDeleteCustomMood = { id ->
                                customMoods = customMoods.filterNot { it.id == id }
                                libraryStore.saveCustomMoods(customMoods)
                            },
                            onPlayMoodList = { list ->
                                list.firstOrNull()?.let { first ->
                                    startPlaybackQueue(list, first)
                                    loadTrackToDeck(true, first, autoPlay = false)
                                }
                                list.getOrNull(1)?.let { second ->
                                    loadTrackToDeck(false, second, autoPlay = false)
                                }
                            },
                            onSendRecommendedToDeckB = { track, pitch ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                deckBEngine.setPitchFactor(pitch)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.RADIO -> EnhancedRadioPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            activeTrack = mainSnapshot.track,
                            playerStatus = mainSnapshot.status,
                            isPlaying = mainSnapshot.isPlaying,
                            queueCount = playbackQueue.size,
                            onPlayStation = { station, radioQueue ->
                                val queueWithResolvedStation = radioQueue.map { queued ->
                                    if (queued.id == station.id) station else queued
                                }
                                startPlaybackQueue(queueWithResolvedStation, station)
                            },
                            onAddToQueue = ::addToQueue,
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                            onStop = mainEngine::stop
                        )

                        LinuxPage.QURAN -> EnhancedQuranPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onPlayTrack = { startPlaybackQueue(listOf(it), it) },
                            onSendToDeckA = {
                                loadTrackToDeck(true, it, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.MIC -> ProMicPage(isArabic = isArabic, accentColor = accentColor, panelColor = panelColor, panelRaisedColor = panelRaisedColor)

                        LinuxPage.SETTINGS -> SettingsAndUpdaterPage(
                            updater = autoUpdater,
                            prefsState = prefsState,
                            availableMixers = availableMixers,
                            tracks = tracks,
                            libraryStore = libraryStore,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onUpdatePreferences = onUpdatePrefs,
                            onClearLibrary = {
                                tracks = emptyList()
                                favorites = emptySet()
                                libraryStore.clear()
                            },
                            onBackupRestored = { restored -> tracks = restored },
                            onRestartApp = onRestartApp
                        )
                    }
                }
            }

            // Bottom Persistent Player & Quick Deck Status Dock
            BottomPlayerDock(
                mainSnapshot = mainSnapshot,
                deckASnapshot = deckASnapshot,
                deckBSnapshot = deckBSnapshot,
                volume = masterVolume,
                isArabic = isArabic,
                accentColor = accentColor,
                onPlayPause = mainEngine::togglePlayPause,
                onStop = mainEngine::stop,
                onPrevious = ::playPreviousTrack,
                onNext = { playNextTrack() },
                queueCount = playbackQueue.size,
                onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                onVolume = {
                    masterVolume = it
                    mainEngine.setVolume(it)
                },
                onOpenPlayer = { selectedPage = LinuxPage.PLAYER },
                onOpenDjStudio = { selectedPage = LinuxPage.DJ_STUDIO }
            )
        }
    }
}

@Composable
private fun CustomizableTopToolbar(
    prefsState: AppPreferencesState,
    updaterState: LinuxUpdaterUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    accentColor: Color,
    panelColor: Color,
    onOpenSettingsUpdater: () -> Unit,
    onUpdatePrefs: ((AppPreferencesState) -> AppPreferencesState) -> Unit
) {
    val isArabic = prefsState.isArabic
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        modifier = Modifier.fillMaxWidth().height(54.dp)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Filled.Album, null, tint = accentColor, modifier = Modifier.size(22.dp))
            Text(
                "DJ Studio Linux v${LinuxAutoUpdater.CURRENT_LINUX_VERSION}",
                fontWeight = FontWeight.Black,
                fontSize = 14.sp
            )

            Spacer(Modifier.weight(1f))

            if (prefsState.pinnedSearchInToolbar) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.width(240.dp).height(42.dp),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    placeholder = { Text(if (isArabic) "بحث سريع..." else "Quick search...", fontSize = 11.sp) }
                )
            }

            if (prefsState.pinnedDeviceInToolbar) {
                Surface(color = accentColor.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Speaker, null, tint = accentColor, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            prefsState.masterOutputDevice.ifBlank { "Default Audio" },
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            if (prefsState.pinnedUpdaterInToolbar) {
                AssistChip(
                    onClick = onOpenSettingsUpdater,
                    leadingIcon = { Icon(Icons.Filled.SystemUpdateAlt, null, modifier = Modifier.size(14.dp)) },
                    label = {
                        Text(
                            when (updaterState.phase) {
                                LinuxUpdaterPhase.UPDATE_AVAILABLE -> "Update v${updaterState.availableRelease?.cleanVersion}!"
                                LinuxUpdaterPhase.READY_TO_INSTALL -> "Install Ready!"
                                LinuxUpdaterPhase.CHECKING -> "Checking..."
                                else -> "v${updaterState.currentVersion}"
                            },
                            fontSize = 10.sp
                        )
                    }
                )
            }

            if (prefsState.pinnedThemeInToolbar) {
                IconButton(onClick = { onUpdatePrefs { it.copy(isDarkTheme = !it.isDarkTheme) } }) {
                    Icon(
                        if (prefsState.isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = "Toggle Theme"
                    )
                }
            }

            if (prefsState.pinnedLanguageInToolbar) {
                OutlinedButton(
                    onClick = { onUpdatePrefs { it.copy(isArabic = !it.isArabic) } },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text(if (isArabic) "EN" else "عربي", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Compact Mode & Full-Screen Toggles
            IconButton(onClick = { onUpdatePrefs { it.copy(compactMode = !it.compactMode) } }) {
                Icon(Icons.Filled.ViewCompact, contentDescription = "Compact Mode")
            }
            IconButton(onClick = { onUpdatePrefs { it.copy(fullScreenMode = !it.fullScreenMode) } }) {
                Icon(
                    if (prefsState.fullScreenMode) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = "Fullscreen (F11)"
                )
            }
        }
    }
}

@Composable
private fun AppNavigationSidebar(
    selectedPage: LinuxPage,
    trackCount: Int,
    favoriteCount: Int,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onSelectPage: (LinuxPage) -> Unit,
    onOpenFiles: () -> Unit,
    onScanFolder: () -> Unit
) {
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier.width(236.dp).fillMaxHeight()
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(accentColor, DjGreen))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Album, contentDescription = null, tint = Color.Black)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("DJ Studio Pro", fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Text(
                        if (isArabic) "نسخة Linux الاحترافية" else "Linux Pro Edition",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            LinuxPage.entries.forEach { page ->
                val active = page == selectedPage
                Surface(
                    color = if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent,
                    shape = RoundedCornerShape(11.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clickable { onSelectPage(page) }
                ) {
                    Row(Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            page.icon,
                            contentDescription = null,
                            tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (isArabic) page.labelAr else page.labelEn,
                            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Surface(color = panelRaisedColor, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isArabic) "$trackCount مقطع • $favoriteCount مفضلة"
                        else "$trackCount tracks • $favoriteCount favorites",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onOpenFiles, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                        Icon(Icons.Filled.AudioFile, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "إضافة ملفات" else "Add Files", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onScanFolder, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                        Icon(Icons.Filled.CreateNewFolder, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "فحص مجلد" else "Scan Folder", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactIconRail(
    selectedPage: LinuxPage,
    accentColor: Color,
    panelColor: Color,
    onSelectPage: (LinuxPage) -> Unit
) {
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier.width(60.dp).fillMaxHeight()
    ) {
        Column(
            Modifier.fillMaxSize().padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LinuxPage.entries.forEach { page ->
                val active = page == selectedPage
                IconButton(onClick = { onSelectPage(page) }) {
                    Icon(
                        page.icon,
                        contentDescription = page.labelEn,
                        tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ProLibraryPage(
    tracks: List<DesktopTrack>,
    allTracks: List<DesktopTrack>,
    favorites: Set<String>,
    playlists: List<DesktopPlaylist>,
    recentlyPlayed: List<DesktopTrack>,
    activeTrack: DesktopTrack?,
    query: String,
    favoritesOnly: Boolean,
    visibleColumns: Set<String>,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onQueryChange: (String) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onToggleFavorite: (DesktopTrack) -> Unit,
    onOpenFiles: () -> Unit,
    onScanFolder: () -> Unit,
    onExportPlaylistM3u: () -> Unit,
    onImportPlaylistM3u: () -> Unit,
    onRemoveDuplicates: () -> Unit,
    onPlayMain: (DesktopTrack) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onAddToPlaylist: (DesktopTrack, String) -> Unit,
    onLoadDeckA: (DesktopTrack) -> Unit,
    onLoadDeckB: (DesktopTrack) -> Unit
) {
    var selectedCategoryTab by remember { mutableStateOf("All") }
    var showRecentOnly by remember { mutableStateOf(false) }

    val displayed = remember(tracks, recentlyPlayed, selectedCategoryTab, showRecentOnly) {
        val base = if (showRecentOnly) recentlyPlayed else tracks
        if (selectedCategoryTab == "All") base
        else base.filter { it.category.equals(selectedCategoryTab, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    if (isArabic) "مكتبة الموسيقى الاحترافية وتنظيم المجموعات" else "Pro Music Library, Auto-Organizer & Playlists",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (isArabic) "تحليل تلقائي لـ BPM، المفتاح الموسيقي Camelot، المزاج، والتصنيف مع دعم استيراد وتصدير M3U8"
                    else "Automatic BPM, Camelot harmonic key, mood & category organization with M3U8 playlist import/export and duplicate cleanup",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = favoritesOnly,
                    onClick = onToggleFavoritesOnly,
                    label = { Text(if (isArabic) "المفضلة" else "Favorites", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = showRecentOnly,
                    onClick = { showRecentOnly = !showRecentOnly },
                    label = { Text(if (isArabic) "شُغّل مؤخراً (${recentlyPlayed.size})" else "History (${recentlyPlayed.size})", fontSize = 11.sp) }
                )
                OutlinedButton(onClick = onImportPlaylistM3u) {
                    Text(if (isArabic) "استيراد M3U8" else "Import M3U8", fontSize = 11.sp)
                }
                OutlinedButton(onClick = onExportPlaylistM3u, enabled = displayed.isNotEmpty()) {
                    Text(if (isArabic) "تصدير M3U8" else "Export M3U8", fontSize = 11.sp)
                }
                OutlinedButton(onClick = onRemoveDuplicates, enabled = allTracks.size > 1) {
                    Text(if (isArabic) "إزالة التكرار" else "Deduplicate", fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Auto-Organized Category Filter Row
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "Arabic", "English", "Classic & Oldies", "Sudanese Arabic", "Sudanese English", "Afro / Afrobeat", "Mixed Arabic & English").forEach { cat ->
                FilterChip(
                    selected = selectedCategoryTab == cat,
                    onClick = { selectedCategoryTab = cat },
                    label = { Text(cat, fontSize = 11.sp) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (displayed.isEmpty()) {
            Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.QueueMusic, null, tint = accentColor, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (isArabic) "أضف ملفات صوتية أو افحص مجلد الموسيقى أو افتح صفحة الموسيقى الأونلاين الموحدة"
                        else "Add audio files, scan your Music folder, or open the Unified Online Music page",
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onOpenFiles) { Text(if (isArabic) "اختيار ملفات صوتية" else "Choose Audio Files") }
                        OutlinedButton(onClick = onScanFolder) { Text(if (isArabic) "فحص مجلد" else "Scan Folder") }
                    }
                }
            }
        } else {
            Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(displayed, key = { it.id }) { track ->
                        val active = activeTrack?.id == track.id
                        val isFav = track.pathOrUrl in favorites
                        Surface(
                            color = if (active) accentColor.copy(alpha = 0.16f) else panelRaisedColor,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                var playlistMenuExpanded by remember(track.id) { mutableStateOf(false) }
                                IconButton(onClick = { onToggleFavorite(track) }) {
                                    Icon(
                                        if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (isFav) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val metaParts = buildList {
                                        if ("Artist" in visibleColumns) add(track.artist)
                                        if ("Category" in visibleColumns) add(track.category)
                                        if ("Mood" in visibleColumns) add(track.mood)
                                        if ("BPM" in visibleColumns) add("${track.bpm.toInt()} BPM")
                                        if ("Key" in visibleColumns) add("Key ${track.musicalKey}")
                                    }
                                    Text(
                                        metaParts.joinToString(" • "),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onAddToQueue(track) }) {
                                    Icon(Icons.Filled.QueueMusic, contentDescription = if (isArabic) "إضافة إلى قائمة الانتظار" else "Add to queue")
                                }
                                Box {
                                    IconButton(onClick = { playlistMenuExpanded = true }) {
                                        Icon(Icons.Filled.PlaylistAdd, contentDescription = if (isArabic) "إضافة إلى قائمة تشغيل" else "Add to playlist")
                                    }
                                    DropdownMenu(
                                        expanded = playlistMenuExpanded,
                                        onDismissRequest = { playlistMenuExpanded = false }
                                    ) {
                                        if (playlists.isEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text(if (isArabic) "أنشئ قائمة من تبويب قوائم التشغيل" else "Create a playlist in Playlists") },
                                                onClick = { playlistMenuExpanded = false },
                                                enabled = false
                                            )
                                        } else {
                                            playlists.forEach { playlist ->
                                                DropdownMenuItem(
                                                    text = { Text(playlist.name) },
                                                    onClick = {
                                                        onAddToPlaylist(track, playlist.id)
                                                        playlistMenuExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                Button(
                                    onClick = { onPlayMain(track) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isArabic) "تشغيل" else "Play", fontSize = 11.sp)
                                }
                                Spacer(Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = { onLoadDeckA(track) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("Deck A", fontSize = 11.sp) }
                                Spacer(Modifier.width(4.dp))
                                OutlinedButton(
                                    onClick = { onLoadDeckB(track) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("Deck B", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProPlayerPage(
    snapshot: AudioEngineSnapshot,
    masterVolume: Float,
    queueCount: Int,
    playbackMode: PlaybackMode,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    hasCue: Boolean,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onSetCue: () -> Unit,
    onTriggerCue: () -> Unit,
    onPlaybackModeChange: (PlaybackMode) -> Unit,
    onOpenQueue: () -> Unit,
    onSendToDeckA: () -> Unit,
    onSendToDeckB: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    if (isArabic) "المشغل الرئيسي الاحترافي" else "Master Audio Player & Visualizer",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (isArabic) "تحكم كامل في الانتقال، الكيو، وقائمة التشغيل"
                    else "Full transport, cue and playlist controls",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            OutlinedButton(onClick = onOpenQueue) {
                Icon(Icons.Filled.QueueMusic, null, modifier = Modifier.size(17.dp))
                Text(if (isArabic) "قائمة الانتظار ($queueCount)" else "Queue ($queueCount)")
            }
        }
        Surface(color = panelColor, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(84.dp).clip(RoundedCornerShape(20.dp))
                            .background(Brush.linearGradient(listOf(accentColor, DjGreen))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.MusicNote, null, tint = Color.Black, modifier = Modifier.size(42.dp))
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            snapshot.track?.title ?: if (isArabic) "لا يوجد مقطع محمّل" else "No track loaded",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                        Text(
                            snapshot.track?.let { "\${it.artist} • \${it.category} • \${it.mood} • \${snapshot.effectiveBpm} BPM (\${snapshot.camelotKey})" }
                                ?: if (isArabic) "اختر أغنية من المكتبة أو الأونلاين" else "Select a track from Library or Online Music",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                        Text(snapshot.status, color = accentColor, fontSize = 11.sp)
                    }
                }

                Slider(value = snapshot.progress, onValueChange = onSeekFraction, enabled = snapshot.durationMs > 0)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatClock(snapshot.positionMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatClock(snapshot.durationMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onPrevious, enabled = snapshot.track != null || queueCount > 0) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = if (isArabic) "السابق" else "Previous")
                    }
                    OutlinedButton(onClick = onSeekBackward, enabled = snapshot.track != null) {
                        Icon(Icons.Filled.Replay10, null)
                        Text(if (isArabic) "10 ث" else "10s")
                    }
                    Button(onClick = onPlayPause, enabled = snapshot.track != null) {
                        Icon(if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (snapshot.isPlaying) (if (isArabic) "إيقاف مؤقت" else "Pause") else (if (isArabic) "تشغيل" else "Play"))
                    }
                    OutlinedButton(onClick = onStop, enabled = snapshot.track != null) {
                        Icon(Icons.Filled.Stop, null)
                        Text(if (isArabic) "إيقاف" else "Stop")
                    }
                    OutlinedButton(onClick = onSeekForward, enabled = snapshot.track != null) {
                        Text(if (isArabic) "10 ث" else "10s")
                        Icon(Icons.Filled.Forward10, null)
                    }
                    IconButton(onClick = onNext, enabled = snapshot.track != null || queueCount > 0) {
                        Icon(Icons.Filled.SkipNext, contentDescription = if (isArabic) "التالي" else "Next")
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onSetCue, enabled = snapshot.track != null) {
                        Text(if (isArabic) "تعيين CUE" else "Set CUE")
                    }
                    OutlinedButton(onClick = onTriggerCue, enabled = hasCue) {
                        Text(if (isArabic) "رجوع إلى CUE" else "Return to CUE")
                    }
                    OutlinedButton(onClick = onSendToDeckA, enabled = snapshot.track != null) { Text("→ Deck A") }
                    OutlinedButton(onClick = onSendToDeckB, enabled = snapshot.track != null) { Text("→ Deck B") }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Filled.VolumeUp, null)
                    Slider(value = masterVolume, onValueChange = onVolumeChange, modifier = Modifier.width(140.dp))
                }
            }
        }
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isArabic) "نظام التشغيل" else "Playback Mode", fontWeight = FontWeight.Bold)
                PlaybackModeSelector(playbackMode, isArabic, onPlaybackModeChange)
                Text(
                    when (playbackMode) {
                        PlaybackMode.ORDER -> if (isArabic) "يشغّل الأغاني حسب ترتيب قائمة الانتظار." else "Plays tracks in queue order."
                        PlaybackMode.SHUFFLE -> if (isArabic) "يختار أغنية مختلفة عشوائياً من قائمة الانتظار." else "Chooses a different random track from the queue."
                        PlaybackMode.REPEAT_ONE -> if (isArabic) "يعيد الأغنية الحالية تلقائياً." else "Repeats the current track."
                        PlaybackMode.REPEAT_ALL -> if (isArabic) "يعيد القائمة من أولها بعد آخر أغنية." else "Restarts the queue after the last track."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun ProMicPage(
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color
) {
    val engine = remember { DesktopMicEngine() }
    val status by engine.status.collectAsState()
    val mixers = remember {
        runCatching {
            javax.sound.sampled.AudioSystem.getMixerInfo().filter { info ->
                runCatching { javax.sound.sampled.AudioSystem.getMixer(info).targetLineInfo.isNotEmpty() }.getOrDefault(false)
            }
        }.getOrDefault(emptyList())
    }
    var selectedInput by remember { mutableStateOf(mixers.firstOrNull()?.name.orEmpty()) }
    var echoEnabled by remember { mutableStateOf(true) }
    var recordEnabled by remember { mutableStateOf(false) }
    val active = status.startsWith("Starting") || status.startsWith("Microphone monitoring") || status.startsWith("Recording WAV")
    DisposableEffect(engine) { onDispose { engine.close() } }

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(if (isArabic) "المايك والكروكي الاحترافي" else "Microphone & Karaoke Studio", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(14.dp))
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isArabic) "تأثير الصدى المباشر (Live Mic Echo)" else "Live Microphone Echo DSP", fontWeight = FontWeight.Bold)
                    Switch(checked = echoEnabled, onCheckedChange = { echoEnabled = it }, enabled = !active)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isArabic) "تسجيل صوت المايك كملف WAV" else "Record Microphone to WAV File", fontWeight = FontWeight.Bold)
                    Switch(checked = recordEnabled, onCheckedChange = { recordEnabled = it }, enabled = !active)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            if (active) engine.stop()
                            else {
                                val file = if (recordEnabled) File(System.getProperty("user.home"), "Music/DJ-Mic-${System.currentTimeMillis()}.wav") else null
                                engine.start(selectedInput.ifBlank { null }, file, echoEnabled)
                            }
                        },
                        enabled = mixers.isNotEmpty() || active
                    ) {
                        Icon(if (active) Icons.Filled.Stop else Icons.Filled.Mic, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (active) (if (isArabic) "إيقاف المايك" else "Stop Mic") else (if (isArabic) "بدء المايك" else "Start Mic"))
                    }
                    Text(status, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun BottomPlayerDock(
    mainSnapshot: AudioEngineSnapshot,
    deckASnapshot: AudioEngineSnapshot,
    deckBSnapshot: AudioEngineSnapshot,
    volume: Float,
    isArabic: Boolean,
    accentColor: Color,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    queueCount: Int,
    onOpenQueue: () -> Unit,
    onVolume: (Float) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenDjStudio: () -> Unit
) {
    Surface(
        color = Color(0xFF10141C),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        modifier = Modifier.fillMaxWidth().height(74.dp)
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.MusicNote, null, tint = accentColor)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.widthIn(min = 140.dp, max = 260.dp).clickable(onClick = onOpenPlayer)) {
                Text(
                    mainSnapshot.track?.title ?: if (isArabic) "لا يوجد تشغيل رئيسي" else "Nothing playing",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    mainSnapshot.track?.artist ?: if (isArabic) "اختر مقطعاً من المكتبة أو الأونلاين" else "Select from Library or Online Music",
                    fontSize = 10.sp,
                    color = Color(0xFFA0ACBE),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(16.dp))

            // Quick Deck A & Deck B live badges
            Surface(
                color = Color(0xFF1C2330),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable(onClick = onOpenDjStudio)
            ) {
                Text(
                    "Deck A: ${deckASnapshot.track?.title?.take(18) ?: "Empty"} (${deckASnapshot.effectiveBpm.toInt()} BPM)",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 10.sp,
                    color = accentColor
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = Color(0xFF1C2330),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable(onClick = onOpenDjStudio)
            ) {
                Text(
                    "Deck B: ${deckBSnapshot.track?.title?.take(18) ?: "Empty"} (${deckBSnapshot.effectiveBpm.toInt()} BPM)",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 10.sp,
                    color = DjGreen
                )
            }

            Spacer(Modifier.weight(1f))

            IconButton(onClick = onPrevious) { Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = Color.White) }
            IconButton(onClick = onStop) { Icon(Icons.Filled.Stop, null, tint = Color.White) }
            FilledIconButton(onClick = onPlayPause, enabled = mainSnapshot.track != null) {
                Icon(if (mainSnapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
            }
            IconButton(onClick = onNext) { Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = Color.White) }
            TextButton(onClick = onOpenQueue) { Text("Q $queueCount", color = accentColor, fontSize = 10.sp) }
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Filled.VolumeUp, null, tint = Color(0xFFA0ACBE))
            Slider(value = volume, onValueChange = onVolume, modifier = Modifier.width(120.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "${formatClock(mainSnapshot.positionMs)} / ${formatClock(mainSnapshot.durationMs)}",
                color = Color(0xFFA0ACBE),
                fontSize = 10.sp
            )
        }
    }
}

private fun chooseAudioFiles(): List<File> {
    val chooser = JFileChooser().apply {
        dialogTitle = "Select audio files for DJ Desktop Studio"
        isMultiSelectionEnabled = true
        fileFilter = FileNameExtensionFilter(
            "Audio files (MP3, WAV, OGG, FLAC, AIFF)",
            *DesktopLibrary.supportedExtensions.toTypedArray()
        )
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFiles?.toList().orEmpty()
    } else emptyList()
}

private fun chooseDirectory(): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Select music folder to scan"
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

private fun formatClock(milliseconds: Long): String {
    if (milliseconds <= 0L) return "00:00"
    val totalSeconds = milliseconds / 1000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
}USER_LAUNCHER" ]; then nohup "${'
                            ).start()
                        }
                        exitApplication()
                    }
                )
            }
        }
    }
}

@Composable
private fun DjDesktopRootApp(
    mainEngine: DesktopAudioEngine,
    deckAEngine: DesktopAudioEngine,
    deckBEngine: DesktopAudioEngine,
    onlineEngine: LinuxUnifiedOnlineMusicEngine,
    aiAssistant: LinuxAiMoodAssistant,
    autoUpdater: LinuxAutoUpdater,
    libraryStore: DesktopLibraryStore,
    prefsState: AppPreferencesState,
    crossfader: Float,
    onCrossfaderChange: (Float) -> Unit,
    onUpdatePrefs: ((AppPreferencesState) -> AppPreferencesState) -> Unit,
    onRestartApp: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val mainSnapshot by mainEngine.state.collectAsState()
    val deckASnapshot by deckAEngine.state.collectAsState()
    val deckBSnapshot by deckBEngine.state.collectAsState()
    val updaterState by autoUpdater.state.collectAsState()

    val isArabic = prefsState.isArabic
    val accentColor = resolveAccentColor(prefsState.accentColorName)
    val bgColor = if (prefsState.isDarkTheme) DjDarkBg else DjLightBg
    val panelColor = if (prefsState.isDarkTheme) DjDarkPanel else DjLightPanel
    val panelRaisedColor = if (prefsState.isDarkTheme) DjDarkPanelRaised else DjLightPanelRaised

    var selectedPage by remember { mutableStateOf(LinuxPage.LIBRARY) }
    var tracks by remember {
        mutableStateOf(
            libraryStore.loadTracks().ifEmpty {
                DesktopLibrary.scanDirectory(File(System.getProperty("user.home"), "Music"))
            }
        )
    }
    var favorites by remember { mutableStateOf(libraryStore.loadFavorites()) }
    var onlineFavorites by remember { mutableStateOf(libraryStore.loadOnlineFavorites()) }
    var playlists by remember { mutableStateOf(libraryStore.loadPlaylists()) }
    var customMoods by remember { mutableStateOf(libraryStore.loadCustomMoods()) }
    var recentlyPlayed by remember { mutableStateOf(libraryStore.loadRecentlyPlayed()) }
    var playbackQueue by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var queueIndex by remember { mutableStateOf(-1) }
    var playbackMode by remember { mutableStateOf(PlaybackMode.ORDER) }
    var lastHandledFinishedTrackId by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var masterVolume by remember { mutableStateOf(0.85f) }
    var availableMixers by remember { mutableStateOf(DesktopAudioEngine.listOutputMixers()) }
    var isTransitioning by remember { mutableStateOf(false) }

    // Apply selected output devices & latency
    LaunchedEffect(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs) {
        mainEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
        deckAEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
        deckBEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
    }

    // Apply crossfader curve gains to Deck A and Deck B
    LaunchedEffect(crossfader, prefsState.crossfaderCurve) {
        val (gainA, gainB) = evaluateCrossfaderGains(crossfader, prefsState.crossfaderCurve)
        deckAEngine.setCrossfaderMultiplier(gainA)
        deckBEngine.setCrossfaderMultiplier(gainB)
    }

    // Persist tracks & favorites
    LaunchedEffect(tracks) { libraryStore.saveTracks(tracks) }
    LaunchedEffect(favorites) { libraryStore.saveFavorites(favorites) }

    fun loadTrackToDeck(isDeckA: Boolean, track: DesktopTrack, autoPlay: Boolean = false) {
        val cues = libraryStore.loadHotCues(track.id)
        if (isDeckA) {
            deckAEngine.loadTrack(track, cues, autoPlay)
        } else {
            deckBEngine.loadTrack(track, cues, autoPlay)
        }
        libraryStore.recordRecentlyPlayed(track)
        recentlyPlayed = libraryStore.loadRecentlyPlayed()
    }

    fun playQueueAt(index: Int) {
        val track = playbackQueue.getOrNull(index) ?: return
        queueIndex = index
        lastHandledFinishedTrackId = ""
        mainEngine.loadTrack(track, libraryStore.loadHotCues(track.id), autoPlay = true)
        libraryStore.recordRecentlyPlayed(track)
        recentlyPlayed = libraryStore.loadRecentlyPlayed()
    }

    fun startPlaybackQueue(source: List<DesktopTrack>, selectedTrack: DesktopTrack) {
        playbackQueue = (source + selectedTrack).distinctBy { it.id }
        playQueueAt(playbackQueue.indexOfFirst { it.id == selectedTrack.id }.coerceAtLeast(0))
    }

    fun addToQueue(track: DesktopTrack) {
        if (playbackQueue.none { it.id == track.id }) playbackQueue = playbackQueue + track
    }

    fun playNextTrack(automatic: Boolean = false) {
        val next = PlaybackQueueRules.nextIndex(
            playbackQueue.size, queueIndex, playbackMode, automatic = automatic
        )
        if (next != null) playQueueAt(next)
    }

    fun playPreviousTrack() {
        if (mainSnapshot.positionMs > 3_500L) {
            mainEngine.seekToMs(0L)
            return
        }
        val previous = PlaybackQueueRules.previousIndex(playbackQueue.size, queueIndex, playbackMode)
        if (previous != null) playQueueAt(previous)
    }

    fun moveQueueTrack(from: Int, to: Int) {
        if (from !in playbackQueue.indices || to !in playbackQueue.indices || from == to) return
        val currentId = playbackQueue.getOrNull(queueIndex)?.id
        val reordered = playbackQueue.toMutableList()
        val moved = reordered.removeAt(from)
        reordered.add(to, moved)
        playbackQueue = reordered
        queueIndex = currentId?.let { id -> reordered.indexOfFirst { it.id == id } } ?: -1
    }

    fun removeQueueTrack(index: Int) {
        if (index !in playbackQueue.indices) return
        val currentId = playbackQueue.getOrNull(queueIndex)?.id
        val remaining = playbackQueue.toMutableList().apply { removeAt(index) }
        playbackQueue = remaining
        queueIndex = currentId?.let { id -> remaining.indexOfFirst { it.id == id } } ?: -1
    }

    fun setMainCue() {
        val trackId = mainSnapshot.track?.id ?: return
        val cues = mainEngine.setHotCue(0, if (prefsState.isArabic) "علامة" else "CUE")
        libraryStore.saveHotCues(trackId, cues)
    }

    fun triggerMainCue() {
        if (mainSnapshot.hotCues.any { it.index == 0 }) mainEngine.triggerHotCue(0)
    }

    // Smooth Timed Auto-Transition helper
    fun triggerSmoothCrossfade() {
        if (isTransitioning) return
        scope.launch {
            isTransitioning = true
            val startX = crossfader
            val targetX = if (startX <= 0.5f) 1.0f else 0.0f
            val durationMs = (prefsState.autoTransitionSeconds.coerceIn(2, 16) * 1000L)
            val steps = 40
            val stepDelay = (durationMs / steps).coerceAtLeast(25L)

            // Ensure target deck starts playing if loaded
            if (targetX > 0.5f && deckBSnapshot.track != null && !deckBSnapshot.isPlaying) {
                deckBEngine.syncToTargetDeck(deckASnapshot)
                deckBEngine.togglePlayPause()
            } else if (targetX < 0.5f && deckASnapshot.track != null && !deckASnapshot.isPlaying) {
                deckAEngine.syncToTargetDeck(deckBSnapshot)
                deckAEngine.togglePlayPause()
            }

            for (i in 1..steps) {
                val frac = i.toFloat() / steps.toFloat()
                onCrossfaderChange(startX + (targetX - startX) * frac)
                delay(stepDelay)
            }
            isTransitioning = false
        }
    }

    // Smart Auto-DJ background supervisor (manual controls remain active at all times)
    LaunchedEffect(
        prefsState.autoDjEnabled,
        deckASnapshot.positionMs,
        deckBSnapshot.positionMs,
        deckASnapshot.isPlaying,
        deckBSnapshot.isPlaying
    ) {
        if (!prefsState.autoDjEnabled || isTransitioning) return@LaunchedEffect
        val thresholdMs = (prefsState.autoTransitionSeconds.coerceIn(2, 16) + 2) * 1000L

        if (deckASnapshot.isPlaying && deckASnapshot.durationMs > 15_000L) {
            val remainingA = deckASnapshot.durationMs - deckASnapshot.positionMs
            if (remainingA in 500L..thresholdMs && crossfader < 0.7f) {
                if (deckBSnapshot.track == null && tracks.isNotEmpty()) {
                    val rec = aiAssistant.recommendNextDjTrack(deckASnapshot.track, tracks)
                    if (rec != null) {
                        loadTrackToDeck(isDeckA = false, track = rec.nextTrack, autoPlay = true)
                        deckBEngine.setPitchFactor(rec.targetPitchFactor)
                    }
                }
                triggerSmoothCrossfade()
            }
        } else if (deckBSnapshot.isPlaying && deckBSnapshot.durationMs > 15_000L) {
            val remainingB = deckBSnapshot.durationMs - deckBSnapshot.positionMs
            if (remainingB in 500L..thresholdMs && crossfader > 0.3f) {
                if (deckASnapshot.track == null && tracks.isNotEmpty()) {
                    val rec = aiAssistant.recommendNextDjTrack(deckBSnapshot.track, tracks)
                    if (rec != null) {
                        loadTrackToDeck(isDeckA = true, track = rec.nextTrack, autoPlay = true)
                        deckAEngine.setPitchFactor(rec.targetPitchFactor)
                    }
                }
                triggerSmoothCrossfade()
            }
        }
    }

    LaunchedEffect(mainSnapshot.status, mainSnapshot.track?.id) {
        val finishedId = mainSnapshot.track?.id.orEmpty()
        if (finishedId.isNotBlank() &&
            mainSnapshot.status.startsWith("Finished:") &&
            lastHandledFinishedTrackId != finishedId
        ) {
            lastHandledFinishedTrackId = finishedId
            playNextTrack(automatic = true)
        }
    }

    val filteredTracks = remember(tracks, query, favoritesOnly, favorites) {
        tracks.filter { track ->
            val favMatch = !favoritesOnly || track.pathOrUrl in favorites
            val queryMatch = query.isBlank() ||
                track.title.contains(query, ignoreCase = true) ||
                track.artist.contains(query, ignoreCase = true) ||
                track.category.contains(query, ignoreCase = true) ||
                track.mood.contains(query, ignoreCase = true)
            favMatch && queryMatch
        }
    }
    val allAvailableTracks = remember(tracks, onlineFavorites, recentlyPlayed) {
        (tracks + onlineFavorites + recentlyPlayed).distinctBy { it.id }
    }

    fun resolvePlaylistTracks(playlist: DesktopPlaylist): List<DesktopTrack> =
        playlist.trackPaths.mapNotNull { savedPath ->
            allAvailableTracks.firstOrNull { track ->
                track.id == savedPath || track.pathOrUrl == savedPath || track.effectiveStreamUrl == savedPath
            }
        }.distinctBy { it.id }

    fun addTrackToPlaylist(track: DesktopTrack, playlistId: String) {
        playlists = playlists.map { playlist ->
            if (playlist.id == playlistId &&
                playlist.trackPaths.none { it == track.effectiveStreamUrl || it == track.pathOrUrl }
            ) playlist.copy(trackPaths = playlist.trackPaths + track.effectiveStreamUrl) else playlist
        }
        libraryStore.savePlaylists(playlists)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = bgColor) {
        Column(Modifier.fillMaxSize()) {
            // Customizable Top Desktop Toolbar
            CustomizableTopToolbar(
                prefsState = prefsState,
                updaterState = updaterState,
                query = query,
                onQueryChange = { query = it },
                accentColor = accentColor,
                panelColor = panelColor,
                onOpenSettingsUpdater = { selectedPage = LinuxPage.SETTINGS },
                onUpdatePrefs = onUpdatePrefs
            )

            // Update Available Notification Banner (if a new Linux release was detected)
            if (updaterState.phase == LinuxUpdaterPhase.UPDATE_AVAILABLE ||
                updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL ||
                updaterState.restartRequired
            ) {
                Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.SystemUpdateAlt, null, tint = accentColor)
                            Text(
                                if (isArabic) updaterState.statusMessageAr else updaterState.statusMessageEn,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    when {
                                        updaterState.restartRequired -> onRestartApp()
                                        updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL -> autoUpdater.installVerifiedUpdate()
                                        else -> autoUpdater.downloadAvailableUpdate()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    when {
                                        updaterState.restartRequired -> if (isArabic) "إعادة تشغيل التطبيق" else "Restart App"
                                        updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL -> if (isArabic) "تثبيت التحديث الآن" else "Install Verified Update"
                                        else -> if (isArabic) "تنزيل التحديث" else "Download Update"
                                    },
                                    fontSize = 11.sp
                                )
                            }
                            TextButton(onClick = { selectedPage = LinuxPage.SETTINGS }) {
                                Text(if (isArabic) "التفاصيل" else "Release Notes", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            Row(Modifier.weight(1f).fillMaxWidth()) {
                // Left Navigation Rail / Sidebar (hidden in compact/mini mode if collapsed)
                if (!prefsState.compactMode) {
                    AppNavigationSidebar(
                        selectedPage = selectedPage,
                        trackCount = tracks.size,
                        favoriteCount = favorites.size,
                        isArabic = isArabic,
                        accentColor = accentColor,
                        panelColor = panelColor,
                        panelRaisedColor = panelRaisedColor,
                        onSelectPage = { selectedPage = it },
                        onOpenFiles = {
                            val chosen = chooseAudioFiles()
                            if (chosen.isNotEmpty()) {
                                tracks = (tracks + DesktopLibrary.fromFiles(chosen)).distinctBy { it.pathOrUrl }
                            }
                        },
                        onScanFolder = {
                            val folder = chooseDirectory()
                            if (folder != null) {
                                tracks = (tracks + DesktopLibrary.scanDirectory(folder)).distinctBy { it.pathOrUrl }
                            }
                        }
                    )
                } else {
                    // Compact Mini Navigation Strip
                    CompactIconRail(
                        selectedPage = selectedPage,
                        accentColor = accentColor,
                        panelColor = panelColor,
                        onSelectPage = { selectedPage = it }
                    )
                }

                // Active Page Content
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedPage) {
                        LinuxPage.LIBRARY -> ProLibraryPage(
                            tracks = filteredTracks,
                            allTracks = tracks,
                            favorites = favorites,
                            playlists = playlists,
                            recentlyPlayed = recentlyPlayed,
                            activeTrack = mainSnapshot.track,
                            query = query,
                            favoritesOnly = favoritesOnly,
                            visibleColumns = prefsState.visibleLibraryColumns,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onQueryChange = { query = it },
                            onToggleFavoritesOnly = { favoritesOnly = !favoritesOnly },
                            onToggleFavorite = { track ->
                                favorites = if (track.pathOrUrl in favorites) favorites - track.pathOrUrl else favorites + track.pathOrUrl
                            },
                            onOpenFiles = {
                                val chosen = chooseAudioFiles()
                                if (chosen.isNotEmpty()) {
                                    tracks = (tracks + DesktopLibrary.fromFiles(chosen)).distinctBy { it.pathOrUrl }
                                }
                            },
                            onScanFolder = {
                                val folder = chooseDirectory()
                                if (folder != null) {
                                    tracks = (tracks + DesktopLibrary.scanDirectory(folder)).distinctBy { it.pathOrUrl }
                                }
                            },
                            onExportPlaylistM3u = {
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "Export Library / Playlist (.m3u8)"
                                    selectedFile = File("DJ-Library-Playlist.m3u8")
                                }
                                if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                                    DesktopLibrary.exportM3u8(filteredTracks, chooser.selectedFile)
                                }
                            },
                            onImportPlaylistM3u = {
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "Import Playlist (.m3u / .m3u8)"
                                }
                                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION && chooser.selectedFile != null) {
                                    val imported = DesktopLibrary.importM3u8(chooser.selectedFile)
                                    tracks = (tracks + imported).distinctBy { it.id }
                                }
                            },
                            onRemoveDuplicates = {
                                val deduped = tracks.distinctBy { it.normalizedSignature }
                                tracks = deduped
                            },
                            onPlayMain = { track -> startPlaybackQueue(filteredTracks, track) },
                            onAddToQueue = ::addToQueue,
                            onAddToPlaylist = ::addTrackToPlaylist,
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.PLAYLISTS -> LinuxPlaylistsPage(
                            playlists = playlists,
                            availableTracks = allAvailableTracks,
                            queuedTracks = playbackQueue,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            onCreatePlaylist = { name, source ->
                                val selected = source.distinctBy { it.id }
                                if (name.isNotBlank() && selected.isNotEmpty()) {
                                    val created = DesktopPlaylist(
                                        id = "pl_${System.currentTimeMillis()}",
                                        name = name,
                                        trackPaths = selected.map { it.effectiveStreamUrl }
                                    )
                                    playlists = playlists + created
                                    libraryStore.savePlaylists(playlists)
                                }
                            },
                            onPlayPlaylist = { playlist ->
                                val playlistTracks = resolvePlaylistTracks(playlist)
                                if (playlistTracks.isNotEmpty()) {
                                    startPlaybackQueue(playlistTracks, playlistTracks.first())
                                    selectedPage = LinuxPage.PLAYER
                                }
                            },
                            onQueuePlaylist = { playlist ->
                                playbackQueue = resolvePlaylistTracks(playlist)
                                queueIndex = -1
                                selectedPage = LinuxPage.QUEUE
                            },
                            onDeletePlaylist = { id ->
                                playlists = playlists.filterNot { it.id == id }
                                libraryStore.savePlaylists(playlists)
                            }
                        )

                        LinuxPage.QUEUE -> LinuxPlaybackQueuePage(
                            queueTracks = playbackQueue,
                            currentQueueIndex = queueIndex,
                            currentTrackId = mainSnapshot.track?.id,
                            playbackMode = playbackMode,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            onPlayTrack = ::playQueueAt,
                            onRemoveTrack = ::removeQueueTrack,
                            onMoveTrack = ::moveQueueTrack,
                            onClearQueue = {
                                playbackQueue = emptyList()
                                queueIndex = -1
                            },
                            onNextTrack = { playNextTrack() },
                            onPlaybackModeChange = { playbackMode = it }
                        )

                        LinuxPage.PLAYER -> ProPlayerPage(
                            snapshot = mainSnapshot,
                            masterVolume = masterVolume,
                            queueCount = playbackQueue.size,
                            playbackMode = playbackMode,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            hasCue = mainSnapshot.hotCues.any { it.index == 0 },
                            onPlayPause = mainEngine::togglePlayPause,
                            onStop = mainEngine::stop,
                            onSeekFraction = mainEngine::seekToFraction,
                            onVolumeChange = {
                                masterVolume = it
                                mainEngine.setVolume(it)
                            },
                            onPrevious = ::playPreviousTrack,
                            onNext = { playNextTrack() },
                            onSeekBackward = {
                                mainEngine.seekToMs((mainSnapshot.positionMs - 10_000L).coerceAtLeast(0L))
                            },
                            onSeekForward = {
                                val target = mainSnapshot.positionMs + 10_000L
                                mainEngine.seekToMs(
                                    if (mainSnapshot.durationMs > 0L) target.coerceAtMost(mainSnapshot.durationMs) else target
                                )
                            },
                            onSetCue = ::setMainCue,
                            onTriggerCue = ::triggerMainCue,
                            onPlaybackModeChange = { playbackMode = it },
                            onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                            onSendToDeckA = {
                                mainSnapshot.track?.let {
                                    loadTrackToDeck(true, it, autoPlay = false)
                                    selectedPage = LinuxPage.DJ_STUDIO
                                }
                            },
                            onSendToDeckB = {
                                mainSnapshot.track?.let {
                                    loadTrackToDeck(false, it, autoPlay = false)
                                    selectedPage = LinuxPage.DJ_STUDIO
                                }
                            }
                        )

                        LinuxPage.DJ_STUDIO -> ProDjStudioPage(
                            deckAEngine = deckAEngine,
                            deckBEngine = deckBEngine,
                            deckASnapshot = deckASnapshot,
                            deckBSnapshot = deckBSnapshot,
                            tracks = tracks,
                            libraryStore = libraryStore,
                            crossfader = crossfader,
                            crossfaderCurve = prefsState.crossfaderCurve,
                            autoDjEnabled = prefsState.autoDjEnabled,
                            transitionSeconds = prefsState.autoTransitionSeconds,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onCrossfaderChange = onCrossfaderChange,
                            onCurveChange = { curve -> onUpdatePrefs { it.copy(crossfaderCurve = curve) } },
                            onAutoDjToggle = { en -> onUpdatePrefs { it.copy(autoDjEnabled = en) } },
                            onTransitionSecondsChange = { sec -> onUpdatePrefs { it.copy(autoTransitionSeconds = sec) } },
                            onTriggerAutoTransition = ::triggerSmoothCrossfade,
                            onLoadTrackToDeck = { isA, track -> loadTrackToDeck(isA, track, autoPlay = false) }
                        )

                        LinuxPage.EQUALIZER -> ProEqualizerAndDspPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor
                        )

                        LinuxPage.ONLINE -> UnifiedOnlineMusicPage(
                            onlineEngine = onlineEngine,
                            aiAssistant = aiAssistant,
                            localLibrary = tracks,
                            onlineFavorites = onlineFavorites,
                            customMoods = customMoods,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onPlayTrack = { track -> startPlaybackQueue(listOf(track), track) },
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onToggleOnlineFavorite = { track ->
                                val exists = onlineFavorites.any { it.id == track.id }
                                onlineFavorites = if (exists) onlineFavorites.filterNot { it.id == track.id } else onlineFavorites + track
                                libraryStore.saveOnlineFavorites(onlineFavorites)
                            },
                            onSaveMixAsPlaylist = { name, mixTracks ->
                                val newPl = DesktopPlaylist(
                                    id = "pl_${System.currentTimeMillis()}",
                                    name = name,
                                    trackPaths = mixTracks.map { it.effectiveStreamUrl }
                                )
                                playlists = playlists + newPl
                                libraryStore.savePlaylists(playlists)
                            },
                            onAddDownloadedTrackToLibrary = { localTrack ->
                                tracks = (tracks + localTrack).distinctBy { it.pathOrUrl }
                            }
                        )

                        LinuxPage.AI_MOODS -> AiMoodsStudioPage(
                            aiAssistant = aiAssistant,
                            allTracks = tracks,
                            customMoods = customMoods,
                            currentDeckATrack = deckASnapshot.track ?: mainSnapshot.track,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onAddCustomMood = { cm ->
                                customMoods = customMoods + cm
                                libraryStore.saveCustomMoods(customMoods)
                            },
                            onDeleteCustomMood = { id ->
                                customMoods = customMoods.filterNot { it.id == id }
                                libraryStore.saveCustomMoods(customMoods)
                            },
                            onPlayMoodList = { list ->
                                list.firstOrNull()?.let { first ->
                                    startPlaybackQueue(list, first)
                                    loadTrackToDeck(true, first, autoPlay = false)
                                }
                                list.getOrNull(1)?.let { second ->
                                    loadTrackToDeck(false, second, autoPlay = false)
                                }
                            },
                            onSendRecommendedToDeckB = { track, pitch ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                deckBEngine.setPitchFactor(pitch)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.RADIO -> EnhancedRadioPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            activeTrack = mainSnapshot.track,
                            playerStatus = mainSnapshot.status,
                            isPlaying = mainSnapshot.isPlaying,
                            queueCount = playbackQueue.size,
                            onPlayStation = { station, radioQueue ->
                                val queueWithResolvedStation = radioQueue.map { queued ->
                                    if (queued.id == station.id) station else queued
                                }
                                startPlaybackQueue(queueWithResolvedStation, station)
                            },
                            onAddToQueue = ::addToQueue,
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                            onStop = mainEngine::stop
                        )

                        LinuxPage.QURAN -> EnhancedQuranPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onPlayTrack = { startPlaybackQueue(listOf(it), it) },
                            onSendToDeckA = {
                                loadTrackToDeck(true, it, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.MIC -> ProMicPage(isArabic = isArabic, accentColor = accentColor, panelColor = panelColor, panelRaisedColor = panelRaisedColor)

                        LinuxPage.SETTINGS -> SettingsAndUpdaterPage(
                            updater = autoUpdater,
                            prefsState = prefsState,
                            availableMixers = availableMixers,
                            tracks = tracks,
                            libraryStore = libraryStore,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onUpdatePreferences = onUpdatePrefs,
                            onClearLibrary = {
                                tracks = emptyList()
                                favorites = emptySet()
                                libraryStore.clear()
                            },
                            onBackupRestored = { restored -> tracks = restored },
                            onRestartApp = onRestartApp
                        )
                    }
                }
            }

            // Bottom Persistent Player & Quick Deck Status Dock
            BottomPlayerDock(
                mainSnapshot = mainSnapshot,
                deckASnapshot = deckASnapshot,
                deckBSnapshot = deckBSnapshot,
                volume = masterVolume,
                isArabic = isArabic,
                accentColor = accentColor,
                onPlayPause = mainEngine::togglePlayPause,
                onStop = mainEngine::stop,
                onPrevious = ::playPreviousTrack,
                onNext = { playNextTrack() },
                queueCount = playbackQueue.size,
                onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                onVolume = {
                    masterVolume = it
                    mainEngine.setVolume(it)
                },
                onOpenPlayer = { selectedPage = LinuxPage.PLAYER },
                onOpenDjStudio = { selectedPage = LinuxPage.DJ_STUDIO }
            )
        }
    }
}

@Composable
private fun CustomizableTopToolbar(
    prefsState: AppPreferencesState,
    updaterState: LinuxUpdaterUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    accentColor: Color,
    panelColor: Color,
    onOpenSettingsUpdater: () -> Unit,
    onUpdatePrefs: ((AppPreferencesState) -> AppPreferencesState) -> Unit
) {
    val isArabic = prefsState.isArabic
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        modifier = Modifier.fillMaxWidth().height(54.dp)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Filled.Album, null, tint = accentColor, modifier = Modifier.size(22.dp))
            Text(
                "DJ Studio Linux v${LinuxAutoUpdater.CURRENT_LINUX_VERSION}",
                fontWeight = FontWeight.Black,
                fontSize = 14.sp
            )

            Spacer(Modifier.weight(1f))

            if (prefsState.pinnedSearchInToolbar) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.width(240.dp).height(42.dp),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    placeholder = { Text(if (isArabic) "بحث سريع..." else "Quick search...", fontSize = 11.sp) }
                )
            }

            if (prefsState.pinnedDeviceInToolbar) {
                Surface(color = accentColor.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Speaker, null, tint = accentColor, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            prefsState.masterOutputDevice.ifBlank { "Default Audio" },
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            if (prefsState.pinnedUpdaterInToolbar) {
                AssistChip(
                    onClick = onOpenSettingsUpdater,
                    leadingIcon = { Icon(Icons.Filled.SystemUpdateAlt, null, modifier = Modifier.size(14.dp)) },
                    label = {
                        Text(
                            when (updaterState.phase) {
                                LinuxUpdaterPhase.UPDATE_AVAILABLE -> "Update v${updaterState.availableRelease?.cleanVersion}!"
                                LinuxUpdaterPhase.READY_TO_INSTALL -> "Install Ready!"
                                LinuxUpdaterPhase.CHECKING -> "Checking..."
                                else -> "v${updaterState.currentVersion}"
                            },
                            fontSize = 10.sp
                        )
                    }
                )
            }

            if (prefsState.pinnedThemeInToolbar) {
                IconButton(onClick = { onUpdatePrefs { it.copy(isDarkTheme = !it.isDarkTheme) } }) {
                    Icon(
                        if (prefsState.isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = "Toggle Theme"
                    )
                }
            }

            if (prefsState.pinnedLanguageInToolbar) {
                OutlinedButton(
                    onClick = { onUpdatePrefs { it.copy(isArabic = !it.isArabic) } },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text(if (isArabic) "EN" else "عربي", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Compact Mode & Full-Screen Toggles
            IconButton(onClick = { onUpdatePrefs { it.copy(compactMode = !it.compactMode) } }) {
                Icon(Icons.Filled.ViewCompact, contentDescription = "Compact Mode")
            }
            IconButton(onClick = { onUpdatePrefs { it.copy(fullScreenMode = !it.fullScreenMode) } }) {
                Icon(
                    if (prefsState.fullScreenMode) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = "Fullscreen (F11)"
                )
            }
        }
    }
}

@Composable
private fun AppNavigationSidebar(
    selectedPage: LinuxPage,
    trackCount: Int,
    favoriteCount: Int,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onSelectPage: (LinuxPage) -> Unit,
    onOpenFiles: () -> Unit,
    onScanFolder: () -> Unit
) {
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier.width(236.dp).fillMaxHeight()
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(accentColor, DjGreen))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Album, contentDescription = null, tint = Color.Black)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("DJ Studio Pro", fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Text(
                        if (isArabic) "نسخة Linux الاحترافية" else "Linux Pro Edition",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            LinuxPage.entries.forEach { page ->
                val active = page == selectedPage
                Surface(
                    color = if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent,
                    shape = RoundedCornerShape(11.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clickable { onSelectPage(page) }
                ) {
                    Row(Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            page.icon,
                            contentDescription = null,
                            tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (isArabic) page.labelAr else page.labelEn,
                            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Surface(color = panelRaisedColor, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isArabic) "$trackCount مقطع • $favoriteCount مفضلة"
                        else "$trackCount tracks • $favoriteCount favorites",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onOpenFiles, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                        Icon(Icons.Filled.AudioFile, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "إضافة ملفات" else "Add Files", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onScanFolder, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                        Icon(Icons.Filled.CreateNewFolder, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "فحص مجلد" else "Scan Folder", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactIconRail(
    selectedPage: LinuxPage,
    accentColor: Color,
    panelColor: Color,
    onSelectPage: (LinuxPage) -> Unit
) {
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier.width(60.dp).fillMaxHeight()
    ) {
        Column(
            Modifier.fillMaxSize().padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LinuxPage.entries.forEach { page ->
                val active = page == selectedPage
                IconButton(onClick = { onSelectPage(page) }) {
                    Icon(
                        page.icon,
                        contentDescription = page.labelEn,
                        tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ProLibraryPage(
    tracks: List<DesktopTrack>,
    allTracks: List<DesktopTrack>,
    favorites: Set<String>,
    playlists: List<DesktopPlaylist>,
    recentlyPlayed: List<DesktopTrack>,
    activeTrack: DesktopTrack?,
    query: String,
    favoritesOnly: Boolean,
    visibleColumns: Set<String>,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onQueryChange: (String) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onToggleFavorite: (DesktopTrack) -> Unit,
    onOpenFiles: () -> Unit,
    onScanFolder: () -> Unit,
    onExportPlaylistM3u: () -> Unit,
    onImportPlaylistM3u: () -> Unit,
    onRemoveDuplicates: () -> Unit,
    onPlayMain: (DesktopTrack) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onAddToPlaylist: (DesktopTrack, String) -> Unit,
    onLoadDeckA: (DesktopTrack) -> Unit,
    onLoadDeckB: (DesktopTrack) -> Unit
) {
    var selectedCategoryTab by remember { mutableStateOf("All") }
    var showRecentOnly by remember { mutableStateOf(false) }

    val displayed = remember(tracks, recentlyPlayed, selectedCategoryTab, showRecentOnly) {
        val base = if (showRecentOnly) recentlyPlayed else tracks
        if (selectedCategoryTab == "All") base
        else base.filter { it.category.equals(selectedCategoryTab, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    if (isArabic) "مكتبة الموسيقى الاحترافية وتنظيم المجموعات" else "Pro Music Library, Auto-Organizer & Playlists",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (isArabic) "تحليل تلقائي لـ BPM، المفتاح الموسيقي Camelot، المزاج، والتصنيف مع دعم استيراد وتصدير M3U8"
                    else "Automatic BPM, Camelot harmonic key, mood & category organization with M3U8 playlist import/export and duplicate cleanup",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = favoritesOnly,
                    onClick = onToggleFavoritesOnly,
                    label = { Text(if (isArabic) "المفضلة" else "Favorites", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = showRecentOnly,
                    onClick = { showRecentOnly = !showRecentOnly },
                    label = { Text(if (isArabic) "شُغّل مؤخراً (${recentlyPlayed.size})" else "History (${recentlyPlayed.size})", fontSize = 11.sp) }
                )
                OutlinedButton(onClick = onImportPlaylistM3u) {
                    Text(if (isArabic) "استيراد M3U8" else "Import M3U8", fontSize = 11.sp)
                }
                OutlinedButton(onClick = onExportPlaylistM3u, enabled = displayed.isNotEmpty()) {
                    Text(if (isArabic) "تصدير M3U8" else "Export M3U8", fontSize = 11.sp)
                }
                OutlinedButton(onClick = onRemoveDuplicates, enabled = allTracks.size > 1) {
                    Text(if (isArabic) "إزالة التكرار" else "Deduplicate", fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Auto-Organized Category Filter Row
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "Arabic", "English", "Classic & Oldies", "Sudanese Arabic", "Sudanese English", "Afro / Afrobeat", "Mixed Arabic & English").forEach { cat ->
                FilterChip(
                    selected = selectedCategoryTab == cat,
                    onClick = { selectedCategoryTab = cat },
                    label = { Text(cat, fontSize = 11.sp) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (displayed.isEmpty()) {
            Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.QueueMusic, null, tint = accentColor, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (isArabic) "أضف ملفات صوتية أو افحص مجلد الموسيقى أو افتح صفحة الموسيقى الأونلاين الموحدة"
                        else "Add audio files, scan your Music folder, or open the Unified Online Music page",
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onOpenFiles) { Text(if (isArabic) "اختيار ملفات صوتية" else "Choose Audio Files") }
                        OutlinedButton(onClick = onScanFolder) { Text(if (isArabic) "فحص مجلد" else "Scan Folder") }
                    }
                }
            }
        } else {
            Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(displayed, key = { it.id }) { track ->
                        val active = activeTrack?.id == track.id
                        val isFav = track.pathOrUrl in favorites
                        Surface(
                            color = if (active) accentColor.copy(alpha = 0.16f) else panelRaisedColor,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                var playlistMenuExpanded by remember(track.id) { mutableStateOf(false) }
                                IconButton(onClick = { onToggleFavorite(track) }) {
                                    Icon(
                                        if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (isFav) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val metaParts = buildList {
                                        if ("Artist" in visibleColumns) add(track.artist)
                                        if ("Category" in visibleColumns) add(track.category)
                                        if ("Mood" in visibleColumns) add(track.mood)
                                        if ("BPM" in visibleColumns) add("${track.bpm.toInt()} BPM")
                                        if ("Key" in visibleColumns) add("Key ${track.musicalKey}")
                                    }
                                    Text(
                                        metaParts.joinToString(" • "),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onAddToQueue(track) }) {
                                    Icon(Icons.Filled.QueueMusic, contentDescription = if (isArabic) "إضافة إلى قائمة الانتظار" else "Add to queue")
                                }
                                Box {
                                    IconButton(onClick = { playlistMenuExpanded = true }) {
                                        Icon(Icons.Filled.PlaylistAdd, contentDescription = if (isArabic) "إضافة إلى قائمة تشغيل" else "Add to playlist")
                                    }
                                    DropdownMenu(
                                        expanded = playlistMenuExpanded,
                                        onDismissRequest = { playlistMenuExpanded = false }
                                    ) {
                                        if (playlists.isEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text(if (isArabic) "أنشئ قائمة من تبويب قوائم التشغيل" else "Create a playlist in Playlists") },
                                                onClick = { playlistMenuExpanded = false },
                                                enabled = false
                                            )
                                        } else {
                                            playlists.forEach { playlist ->
                                                DropdownMenuItem(
                                                    text = { Text(playlist.name) },
                                                    onClick = {
                                                        onAddToPlaylist(track, playlist.id)
                                                        playlistMenuExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                Button(
                                    onClick = { onPlayMain(track) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isArabic) "تشغيل" else "Play", fontSize = 11.sp)
                                }
                                Spacer(Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = { onLoadDeckA(track) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("Deck A", fontSize = 11.sp) }
                                Spacer(Modifier.width(4.dp))
                                OutlinedButton(
                                    onClick = { onLoadDeckB(track) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("Deck B", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProPlayerPage(
    snapshot: AudioEngineSnapshot,
    masterVolume: Float,
    queueCount: Int,
    playbackMode: PlaybackMode,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    hasCue: Boolean,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onSetCue: () -> Unit,
    onTriggerCue: () -> Unit,
    onPlaybackModeChange: (PlaybackMode) -> Unit,
    onOpenQueue: () -> Unit,
    onSendToDeckA: () -> Unit,
    onSendToDeckB: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    if (isArabic) "المشغل الرئيسي الاحترافي" else "Master Audio Player & Visualizer",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (isArabic) "تحكم كامل في الانتقال، الكيو، وقائمة التشغيل"
                    else "Full transport, cue and playlist controls",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            OutlinedButton(onClick = onOpenQueue) {
                Icon(Icons.Filled.QueueMusic, null, modifier = Modifier.size(17.dp))
                Text(if (isArabic) "قائمة الانتظار ($queueCount)" else "Queue ($queueCount)")
            }
        }
        Surface(color = panelColor, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(84.dp).clip(RoundedCornerShape(20.dp))
                            .background(Brush.linearGradient(listOf(accentColor, DjGreen))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.MusicNote, null, tint = Color.Black, modifier = Modifier.size(42.dp))
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            snapshot.track?.title ?: if (isArabic) "لا يوجد مقطع محمّل" else "No track loaded",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                        Text(
                            snapshot.track?.let { "\${it.artist} • \${it.category} • \${it.mood} • \${snapshot.effectiveBpm} BPM (\${snapshot.camelotKey})" }
                                ?: if (isArabic) "اختر أغنية من المكتبة أو الأونلاين" else "Select a track from Library or Online Music",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                        Text(snapshot.status, color = accentColor, fontSize = 11.sp)
                    }
                }

                Slider(value = snapshot.progress, onValueChange = onSeekFraction, enabled = snapshot.durationMs > 0)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatClock(snapshot.positionMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatClock(snapshot.durationMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onPrevious, enabled = snapshot.track != null || queueCount > 0) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = if (isArabic) "السابق" else "Previous")
                    }
                    OutlinedButton(onClick = onSeekBackward, enabled = snapshot.track != null) {
                        Icon(Icons.Filled.Replay10, null)
                        Text(if (isArabic) "10 ث" else "10s")
                    }
                    Button(onClick = onPlayPause, enabled = snapshot.track != null) {
                        Icon(if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (snapshot.isPlaying) (if (isArabic) "إيقاف مؤقت" else "Pause") else (if (isArabic) "تشغيل" else "Play"))
                    }
                    OutlinedButton(onClick = onStop, enabled = snapshot.track != null) {
                        Icon(Icons.Filled.Stop, null)
                        Text(if (isArabic) "إيقاف" else "Stop")
                    }
                    OutlinedButton(onClick = onSeekForward, enabled = snapshot.track != null) {
                        Text(if (isArabic) "10 ث" else "10s")
                        Icon(Icons.Filled.Forward10, null)
                    }
                    IconButton(onClick = onNext, enabled = snapshot.track != null || queueCount > 0) {
                        Icon(Icons.Filled.SkipNext, contentDescription = if (isArabic) "التالي" else "Next")
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onSetCue, enabled = snapshot.track != null) {
                        Text(if (isArabic) "تعيين CUE" else "Set CUE")
                    }
                    OutlinedButton(onClick = onTriggerCue, enabled = hasCue) {
                        Text(if (isArabic) "رجوع إلى CUE" else "Return to CUE")
                    }
                    OutlinedButton(onClick = onSendToDeckA, enabled = snapshot.track != null) { Text("→ Deck A") }
                    OutlinedButton(onClick = onSendToDeckB, enabled = snapshot.track != null) { Text("→ Deck B") }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Filled.VolumeUp, null)
                    Slider(value = masterVolume, onValueChange = onVolumeChange, modifier = Modifier.width(140.dp))
                }
            }
        }
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isArabic) "نظام التشغيل" else "Playback Mode", fontWeight = FontWeight.Bold)
                PlaybackModeSelector(playbackMode, isArabic, onPlaybackModeChange)
                Text(
                    when (playbackMode) {
                        PlaybackMode.ORDER -> if (isArabic) "يشغّل الأغاني حسب ترتيب قائمة الانتظار." else "Plays tracks in queue order."
                        PlaybackMode.SHUFFLE -> if (isArabic) "يختار أغنية مختلفة عشوائياً من قائمة الانتظار." else "Chooses a different random track from the queue."
                        PlaybackMode.REPEAT_ONE -> if (isArabic) "يعيد الأغنية الحالية تلقائياً." else "Repeats the current track."
                        PlaybackMode.REPEAT_ALL -> if (isArabic) "يعيد القائمة من أولها بعد آخر أغنية." else "Restarts the queue after the last track."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun ProMicPage(
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color
) {
    val engine = remember { DesktopMicEngine() }
    val status by engine.status.collectAsState()
    val mixers = remember {
        runCatching {
            javax.sound.sampled.AudioSystem.getMixerInfo().filter { info ->
                runCatching { javax.sound.sampled.AudioSystem.getMixer(info).targetLineInfo.isNotEmpty() }.getOrDefault(false)
            }
        }.getOrDefault(emptyList())
    }
    var selectedInput by remember { mutableStateOf(mixers.firstOrNull()?.name.orEmpty()) }
    var echoEnabled by remember { mutableStateOf(true) }
    var recordEnabled by remember { mutableStateOf(false) }
    val active = status.startsWith("Starting") || status.startsWith("Microphone monitoring") || status.startsWith("Recording WAV")
    DisposableEffect(engine) { onDispose { engine.close() } }

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(if (isArabic) "المايك والكروكي الاحترافي" else "Microphone & Karaoke Studio", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(14.dp))
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isArabic) "تأثير الصدى المباشر (Live Mic Echo)" else "Live Microphone Echo DSP", fontWeight = FontWeight.Bold)
                    Switch(checked = echoEnabled, onCheckedChange = { echoEnabled = it }, enabled = !active)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isArabic) "تسجيل صوت المايك كملف WAV" else "Record Microphone to WAV File", fontWeight = FontWeight.Bold)
                    Switch(checked = recordEnabled, onCheckedChange = { recordEnabled = it }, enabled = !active)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            if (active) engine.stop()
                            else {
                                val file = if (recordEnabled) File(System.getProperty("user.home"), "Music/DJ-Mic-${System.currentTimeMillis()}.wav") else null
                                engine.start(selectedInput.ifBlank { null }, file, echoEnabled)
                            }
                        },
                        enabled = mixers.isNotEmpty() || active
                    ) {
                        Icon(if (active) Icons.Filled.Stop else Icons.Filled.Mic, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (active) (if (isArabic) "إيقاف المايك" else "Stop Mic") else (if (isArabic) "بدء المايك" else "Start Mic"))
                    }
                    Text(status, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun BottomPlayerDock(
    mainSnapshot: AudioEngineSnapshot,
    deckASnapshot: AudioEngineSnapshot,
    deckBSnapshot: AudioEngineSnapshot,
    volume: Float,
    isArabic: Boolean,
    accentColor: Color,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    queueCount: Int,
    onOpenQueue: () -> Unit,
    onVolume: (Float) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenDjStudio: () -> Unit
) {
    Surface(
        color = Color(0xFF10141C),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        modifier = Modifier.fillMaxWidth().height(74.dp)
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.MusicNote, null, tint = accentColor)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.widthIn(min = 140.dp, max = 260.dp).clickable(onClick = onOpenPlayer)) {
                Text(
                    mainSnapshot.track?.title ?: if (isArabic) "لا يوجد تشغيل رئيسي" else "Nothing playing",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    mainSnapshot.track?.artist ?: if (isArabic) "اختر مقطعاً من المكتبة أو الأونلاين" else "Select from Library or Online Music",
                    fontSize = 10.sp,
                    color = Color(0xFFA0ACBE),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(16.dp))

            // Quick Deck A & Deck B live badges
            Surface(
                color = Color(0xFF1C2330),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable(onClick = onOpenDjStudio)
            ) {
                Text(
                    "Deck A: ${deckASnapshot.track?.title?.take(18) ?: "Empty"} (${deckASnapshot.effectiveBpm.toInt()} BPM)",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 10.sp,
                    color = accentColor
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = Color(0xFF1C2330),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable(onClick = onOpenDjStudio)
            ) {
                Text(
                    "Deck B: ${deckBSnapshot.track?.title?.take(18) ?: "Empty"} (${deckBSnapshot.effectiveBpm.toInt()} BPM)",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 10.sp,
                    color = DjGreen
                )
            }

            Spacer(Modifier.weight(1f))

            IconButton(onClick = onPrevious) { Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = Color.White) }
            IconButton(onClick = onStop) { Icon(Icons.Filled.Stop, null, tint = Color.White) }
            FilledIconButton(onClick = onPlayPause, enabled = mainSnapshot.track != null) {
                Icon(if (mainSnapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
            }
            IconButton(onClick = onNext) { Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = Color.White) }
            TextButton(onClick = onOpenQueue) { Text("Q $queueCount", color = accentColor, fontSize = 10.sp) }
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Filled.VolumeUp, null, tint = Color(0xFFA0ACBE))
            Slider(value = volume, onValueChange = onVolume, modifier = Modifier.width(120.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "${formatClock(mainSnapshot.positionMs)} / ${formatClock(mainSnapshot.durationMs)}",
                color = Color(0xFFA0ACBE),
                fontSize = 10.sp
            )
        }
    }
}

private fun chooseAudioFiles(): List<File> {
    val chooser = JFileChooser().apply {
        dialogTitle = "Select audio files for DJ Desktop Studio"
        isMultiSelectionEnabled = true
        fileFilter = FileNameExtensionFilter(
            "Audio files (MP3, WAV, OGG, FLAC, AIFF)",
            *DesktopLibrary.supportedExtensions.toTypedArray()
        )
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFiles?.toList().orEmpty()
    } else emptyList()
}

private fun chooseDirectory(): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Select music folder to scan"
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

private fun formatClock(milliseconds: Long): String {
    if (milliseconds <= 0L) return "00:00"
    val totalSeconds = milliseconds / 1000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
}USER_LAUNCHER" >/dev/null 2>&1 &; else nohup /usr/local/bin/dj-desktop-android-port >/dev/null 2>&1 &; fi"""
                            ).start()
                        }
                        exitApplication()
                    }
                )
            }
        }
    }
}

@Composable
private fun DjDesktopRootApp(
    mainEngine: DesktopAudioEngine,
    deckAEngine: DesktopAudioEngine,
    deckBEngine: DesktopAudioEngine,
    onlineEngine: LinuxUnifiedOnlineMusicEngine,
    aiAssistant: LinuxAiMoodAssistant,
    autoUpdater: LinuxAutoUpdater,
    libraryStore: DesktopLibraryStore,
    prefsState: AppPreferencesState,
    crossfader: Float,
    onCrossfaderChange: (Float) -> Unit,
    onUpdatePrefs: ((AppPreferencesState) -> AppPreferencesState) -> Unit,
    onRestartApp: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val mainSnapshot by mainEngine.state.collectAsState()
    val deckASnapshot by deckAEngine.state.collectAsState()
    val deckBSnapshot by deckBEngine.state.collectAsState()
    val updaterState by autoUpdater.state.collectAsState()

    val isArabic = prefsState.isArabic
    val accentColor = resolveAccentColor(prefsState.accentColorName)
    val bgColor = if (prefsState.isDarkTheme) DjDarkBg else DjLightBg
    val panelColor = if (prefsState.isDarkTheme) DjDarkPanel else DjLightPanel
    val panelRaisedColor = if (prefsState.isDarkTheme) DjDarkPanelRaised else DjLightPanelRaised

    var selectedPage by remember { mutableStateOf(LinuxPage.LIBRARY) }
    var tracks by remember {
        mutableStateOf(
            libraryStore.loadTracks().ifEmpty {
                DesktopLibrary.scanDirectory(File(System.getProperty("user.home"), "Music"))
            }
        )
    }
    var favorites by remember { mutableStateOf(libraryStore.loadFavorites()) }
    var onlineFavorites by remember { mutableStateOf(libraryStore.loadOnlineFavorites()) }
    var playlists by remember { mutableStateOf(libraryStore.loadPlaylists()) }
    var customMoods by remember { mutableStateOf(libraryStore.loadCustomMoods()) }
    var recentlyPlayed by remember { mutableStateOf(libraryStore.loadRecentlyPlayed()) }
    var playbackQueue by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var queueIndex by remember { mutableStateOf(-1) }
    var playbackMode by remember { mutableStateOf(PlaybackMode.ORDER) }
    var lastHandledFinishedTrackId by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var masterVolume by remember { mutableStateOf(0.85f) }
    var availableMixers by remember { mutableStateOf(DesktopAudioEngine.listOutputMixers()) }
    var isTransitioning by remember { mutableStateOf(false) }

    // Apply selected output devices & latency
    LaunchedEffect(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs) {
        mainEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
        deckAEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
        deckBEngine.setOutputDevices(prefsState.masterOutputDevice, prefsState.cueOutputDevice, prefsState.audioBufferMs)
    }

    // Apply crossfader curve gains to Deck A and Deck B
    LaunchedEffect(crossfader, prefsState.crossfaderCurve) {
        val (gainA, gainB) = evaluateCrossfaderGains(crossfader, prefsState.crossfaderCurve)
        deckAEngine.setCrossfaderMultiplier(gainA)
        deckBEngine.setCrossfaderMultiplier(gainB)
    }

    // Persist tracks & favorites
    LaunchedEffect(tracks) { libraryStore.saveTracks(tracks) }
    LaunchedEffect(favorites) { libraryStore.saveFavorites(favorites) }

    fun loadTrackToDeck(isDeckA: Boolean, track: DesktopTrack, autoPlay: Boolean = false) {
        val cues = libraryStore.loadHotCues(track.id)
        if (isDeckA) {
            deckAEngine.loadTrack(track, cues, autoPlay)
        } else {
            deckBEngine.loadTrack(track, cues, autoPlay)
        }
        libraryStore.recordRecentlyPlayed(track)
        recentlyPlayed = libraryStore.loadRecentlyPlayed()
    }

    fun playQueueAt(index: Int) {
        val track = playbackQueue.getOrNull(index) ?: return
        queueIndex = index
        lastHandledFinishedTrackId = ""
        mainEngine.loadTrack(track, libraryStore.loadHotCues(track.id), autoPlay = true)
        libraryStore.recordRecentlyPlayed(track)
        recentlyPlayed = libraryStore.loadRecentlyPlayed()
    }

    fun startPlaybackQueue(source: List<DesktopTrack>, selectedTrack: DesktopTrack) {
        playbackQueue = (source + selectedTrack).distinctBy { it.id }
        playQueueAt(playbackQueue.indexOfFirst { it.id == selectedTrack.id }.coerceAtLeast(0))
    }

    fun addToQueue(track: DesktopTrack) {
        if (playbackQueue.none { it.id == track.id }) playbackQueue = playbackQueue + track
    }

    fun playNextTrack(automatic: Boolean = false) {
        val next = PlaybackQueueRules.nextIndex(
            playbackQueue.size, queueIndex, playbackMode, automatic = automatic
        )
        if (next != null) playQueueAt(next)
    }

    fun playPreviousTrack() {
        if (mainSnapshot.positionMs > 3_500L) {
            mainEngine.seekToMs(0L)
            return
        }
        val previous = PlaybackQueueRules.previousIndex(playbackQueue.size, queueIndex, playbackMode)
        if (previous != null) playQueueAt(previous)
    }

    fun moveQueueTrack(from: Int, to: Int) {
        if (from !in playbackQueue.indices || to !in playbackQueue.indices || from == to) return
        val currentId = playbackQueue.getOrNull(queueIndex)?.id
        val reordered = playbackQueue.toMutableList()
        val moved = reordered.removeAt(from)
        reordered.add(to, moved)
        playbackQueue = reordered
        queueIndex = currentId?.let { id -> reordered.indexOfFirst { it.id == id } } ?: -1
    }

    fun removeQueueTrack(index: Int) {
        if (index !in playbackQueue.indices) return
        val currentId = playbackQueue.getOrNull(queueIndex)?.id
        val remaining = playbackQueue.toMutableList().apply { removeAt(index) }
        playbackQueue = remaining
        queueIndex = currentId?.let { id -> remaining.indexOfFirst { it.id == id } } ?: -1
    }

    fun setMainCue() {
        val trackId = mainSnapshot.track?.id ?: return
        val cues = mainEngine.setHotCue(0, if (prefsState.isArabic) "علامة" else "CUE")
        libraryStore.saveHotCues(trackId, cues)
    }

    fun triggerMainCue() {
        if (mainSnapshot.hotCues.any { it.index == 0 }) mainEngine.triggerHotCue(0)
    }

    // Smooth Timed Auto-Transition helper
    fun triggerSmoothCrossfade() {
        if (isTransitioning) return
        scope.launch {
            isTransitioning = true
            val startX = crossfader
            val targetX = if (startX <= 0.5f) 1.0f else 0.0f
            val durationMs = (prefsState.autoTransitionSeconds.coerceIn(2, 16) * 1000L)
            val steps = 40
            val stepDelay = (durationMs / steps).coerceAtLeast(25L)

            // Ensure target deck starts playing if loaded
            if (targetX > 0.5f && deckBSnapshot.track != null && !deckBSnapshot.isPlaying) {
                deckBEngine.syncToTargetDeck(deckASnapshot)
                deckBEngine.togglePlayPause()
            } else if (targetX < 0.5f && deckASnapshot.track != null && !deckASnapshot.isPlaying) {
                deckAEngine.syncToTargetDeck(deckBSnapshot)
                deckAEngine.togglePlayPause()
            }

            for (i in 1..steps) {
                val frac = i.toFloat() / steps.toFloat()
                onCrossfaderChange(startX + (targetX - startX) * frac)
                delay(stepDelay)
            }
            isTransitioning = false
        }
    }

    // Smart Auto-DJ background supervisor (manual controls remain active at all times)
    LaunchedEffect(
        prefsState.autoDjEnabled,
        deckASnapshot.positionMs,
        deckBSnapshot.positionMs,
        deckASnapshot.isPlaying,
        deckBSnapshot.isPlaying
    ) {
        if (!prefsState.autoDjEnabled || isTransitioning) return@LaunchedEffect
        val thresholdMs = (prefsState.autoTransitionSeconds.coerceIn(2, 16) + 2) * 1000L

        if (deckASnapshot.isPlaying && deckASnapshot.durationMs > 15_000L) {
            val remainingA = deckASnapshot.durationMs - deckASnapshot.positionMs
            if (remainingA in 500L..thresholdMs && crossfader < 0.7f) {
                if (deckBSnapshot.track == null && tracks.isNotEmpty()) {
                    val rec = aiAssistant.recommendNextDjTrack(deckASnapshot.track, tracks)
                    if (rec != null) {
                        loadTrackToDeck(isDeckA = false, track = rec.nextTrack, autoPlay = true)
                        deckBEngine.setPitchFactor(rec.targetPitchFactor)
                    }
                }
                triggerSmoothCrossfade()
            }
        } else if (deckBSnapshot.isPlaying && deckBSnapshot.durationMs > 15_000L) {
            val remainingB = deckBSnapshot.durationMs - deckBSnapshot.positionMs
            if (remainingB in 500L..thresholdMs && crossfader > 0.3f) {
                if (deckASnapshot.track == null && tracks.isNotEmpty()) {
                    val rec = aiAssistant.recommendNextDjTrack(deckBSnapshot.track, tracks)
                    if (rec != null) {
                        loadTrackToDeck(isDeckA = true, track = rec.nextTrack, autoPlay = true)
                        deckAEngine.setPitchFactor(rec.targetPitchFactor)
                    }
                }
                triggerSmoothCrossfade()
            }
        }
    }

    LaunchedEffect(mainSnapshot.status, mainSnapshot.track?.id) {
        val finishedId = mainSnapshot.track?.id.orEmpty()
        if (finishedId.isNotBlank() &&
            mainSnapshot.status.startsWith("Finished:") &&
            lastHandledFinishedTrackId != finishedId
        ) {
            lastHandledFinishedTrackId = finishedId
            playNextTrack(automatic = true)
        }
    }

    val filteredTracks = remember(tracks, query, favoritesOnly, favorites) {
        tracks.filter { track ->
            val favMatch = !favoritesOnly || track.pathOrUrl in favorites
            val queryMatch = query.isBlank() ||
                track.title.contains(query, ignoreCase = true) ||
                track.artist.contains(query, ignoreCase = true) ||
                track.category.contains(query, ignoreCase = true) ||
                track.mood.contains(query, ignoreCase = true)
            favMatch && queryMatch
        }
    }
    val allAvailableTracks = remember(tracks, onlineFavorites, recentlyPlayed) {
        (tracks + onlineFavorites + recentlyPlayed).distinctBy { it.id }
    }

    fun resolvePlaylistTracks(playlist: DesktopPlaylist): List<DesktopTrack> =
        playlist.trackPaths.mapNotNull { savedPath ->
            allAvailableTracks.firstOrNull { track ->
                track.id == savedPath || track.pathOrUrl == savedPath || track.effectiveStreamUrl == savedPath
            }
        }.distinctBy { it.id }

    fun addTrackToPlaylist(track: DesktopTrack, playlistId: String) {
        playlists = playlists.map { playlist ->
            if (playlist.id == playlistId &&
                playlist.trackPaths.none { it == track.effectiveStreamUrl || it == track.pathOrUrl }
            ) playlist.copy(trackPaths = playlist.trackPaths + track.effectiveStreamUrl) else playlist
        }
        libraryStore.savePlaylists(playlists)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = bgColor) {
        Column(Modifier.fillMaxSize()) {
            // Customizable Top Desktop Toolbar
            CustomizableTopToolbar(
                prefsState = prefsState,
                updaterState = updaterState,
                query = query,
                onQueryChange = { query = it },
                accentColor = accentColor,
                panelColor = panelColor,
                onOpenSettingsUpdater = { selectedPage = LinuxPage.SETTINGS },
                onUpdatePrefs = onUpdatePrefs
            )

            // Update Available Notification Banner (if a new Linux release was detected)
            if (updaterState.phase == LinuxUpdaterPhase.UPDATE_AVAILABLE ||
                updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL ||
                updaterState.restartRequired
            ) {
                Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.SystemUpdateAlt, null, tint = accentColor)
                            Text(
                                if (isArabic) updaterState.statusMessageAr else updaterState.statusMessageEn,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    when {
                                        updaterState.restartRequired -> onRestartApp()
                                        updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL -> autoUpdater.installVerifiedUpdate()
                                        else -> autoUpdater.downloadAvailableUpdate()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    when {
                                        updaterState.restartRequired -> if (isArabic) "إعادة تشغيل التطبيق" else "Restart App"
                                        updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL -> if (isArabic) "تثبيت التحديث الآن" else "Install Verified Update"
                                        else -> if (isArabic) "تنزيل التحديث" else "Download Update"
                                    },
                                    fontSize = 11.sp
                                )
                            }
                            TextButton(onClick = { selectedPage = LinuxPage.SETTINGS }) {
                                Text(if (isArabic) "التفاصيل" else "Release Notes", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            Row(Modifier.weight(1f).fillMaxWidth()) {
                // Left Navigation Rail / Sidebar (hidden in compact/mini mode if collapsed)
                if (!prefsState.compactMode) {
                    AppNavigationSidebar(
                        selectedPage = selectedPage,
                        trackCount = tracks.size,
                        favoriteCount = favorites.size,
                        isArabic = isArabic,
                        accentColor = accentColor,
                        panelColor = panelColor,
                        panelRaisedColor = panelRaisedColor,
                        onSelectPage = { selectedPage = it },
                        onOpenFiles = {
                            val chosen = chooseAudioFiles()
                            if (chosen.isNotEmpty()) {
                                tracks = (tracks + DesktopLibrary.fromFiles(chosen)).distinctBy { it.pathOrUrl }
                            }
                        },
                        onScanFolder = {
                            val folder = chooseDirectory()
                            if (folder != null) {
                                tracks = (tracks + DesktopLibrary.scanDirectory(folder)).distinctBy { it.pathOrUrl }
                            }
                        }
                    )
                } else {
                    // Compact Mini Navigation Strip
                    CompactIconRail(
                        selectedPage = selectedPage,
                        accentColor = accentColor,
                        panelColor = panelColor,
                        onSelectPage = { selectedPage = it }
                    )
                }

                // Active Page Content
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedPage) {
                        LinuxPage.LIBRARY -> ProLibraryPage(
                            tracks = filteredTracks,
                            allTracks = tracks,
                            favorites = favorites,
                            playlists = playlists,
                            recentlyPlayed = recentlyPlayed,
                            activeTrack = mainSnapshot.track,
                            query = query,
                            favoritesOnly = favoritesOnly,
                            visibleColumns = prefsState.visibleLibraryColumns,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onQueryChange = { query = it },
                            onToggleFavoritesOnly = { favoritesOnly = !favoritesOnly },
                            onToggleFavorite = { track ->
                                favorites = if (track.pathOrUrl in favorites) favorites - track.pathOrUrl else favorites + track.pathOrUrl
                            },
                            onOpenFiles = {
                                val chosen = chooseAudioFiles()
                                if (chosen.isNotEmpty()) {
                                    tracks = (tracks + DesktopLibrary.fromFiles(chosen)).distinctBy { it.pathOrUrl }
                                }
                            },
                            onScanFolder = {
                                val folder = chooseDirectory()
                                if (folder != null) {
                                    tracks = (tracks + DesktopLibrary.scanDirectory(folder)).distinctBy { it.pathOrUrl }
                                }
                            },
                            onExportPlaylistM3u = {
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "Export Library / Playlist (.m3u8)"
                                    selectedFile = File("DJ-Library-Playlist.m3u8")
                                }
                                if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                                    DesktopLibrary.exportM3u8(filteredTracks, chooser.selectedFile)
                                }
                            },
                            onImportPlaylistM3u = {
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "Import Playlist (.m3u / .m3u8)"
                                }
                                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION && chooser.selectedFile != null) {
                                    val imported = DesktopLibrary.importM3u8(chooser.selectedFile)
                                    tracks = (tracks + imported).distinctBy { it.id }
                                }
                            },
                            onRemoveDuplicates = {
                                val deduped = tracks.distinctBy { it.normalizedSignature }
                                tracks = deduped
                            },
                            onPlayMain = { track -> startPlaybackQueue(filteredTracks, track) },
                            onAddToQueue = ::addToQueue,
                            onAddToPlaylist = ::addTrackToPlaylist,
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.PLAYLISTS -> LinuxPlaylistsPage(
                            playlists = playlists,
                            availableTracks = allAvailableTracks,
                            queuedTracks = playbackQueue,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            onCreatePlaylist = { name, source ->
                                val selected = source.distinctBy { it.id }
                                if (name.isNotBlank() && selected.isNotEmpty()) {
                                    val created = DesktopPlaylist(
                                        id = "pl_${System.currentTimeMillis()}",
                                        name = name,
                                        trackPaths = selected.map { it.effectiveStreamUrl }
                                    )
                                    playlists = playlists + created
                                    libraryStore.savePlaylists(playlists)
                                }
                            },
                            onPlayPlaylist = { playlist ->
                                val playlistTracks = resolvePlaylistTracks(playlist)
                                if (playlistTracks.isNotEmpty()) {
                                    startPlaybackQueue(playlistTracks, playlistTracks.first())
                                    selectedPage = LinuxPage.PLAYER
                                }
                            },
                            onQueuePlaylist = { playlist ->
                                playbackQueue = resolvePlaylistTracks(playlist)
                                queueIndex = -1
                                selectedPage = LinuxPage.QUEUE
                            },
                            onDeletePlaylist = { id ->
                                playlists = playlists.filterNot { it.id == id }
                                libraryStore.savePlaylists(playlists)
                            }
                        )

                        LinuxPage.QUEUE -> LinuxPlaybackQueuePage(
                            queueTracks = playbackQueue,
                            currentQueueIndex = queueIndex,
                            currentTrackId = mainSnapshot.track?.id,
                            playbackMode = playbackMode,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            onPlayTrack = ::playQueueAt,
                            onRemoveTrack = ::removeQueueTrack,
                            onMoveTrack = ::moveQueueTrack,
                            onClearQueue = {
                                playbackQueue = emptyList()
                                queueIndex = -1
                            },
                            onNextTrack = { playNextTrack() },
                            onPlaybackModeChange = { playbackMode = it }
                        )

                        LinuxPage.PLAYER -> ProPlayerPage(
                            snapshot = mainSnapshot,
                            masterVolume = masterVolume,
                            queueCount = playbackQueue.size,
                            playbackMode = playbackMode,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            hasCue = mainSnapshot.hotCues.any { it.index == 0 },
                            onPlayPause = mainEngine::togglePlayPause,
                            onStop = mainEngine::stop,
                            onSeekFraction = mainEngine::seekToFraction,
                            onVolumeChange = {
                                masterVolume = it
                                mainEngine.setVolume(it)
                            },
                            onPrevious = ::playPreviousTrack,
                            onNext = { playNextTrack() },
                            onSeekBackward = {
                                mainEngine.seekToMs((mainSnapshot.positionMs - 10_000L).coerceAtLeast(0L))
                            },
                            onSeekForward = {
                                val target = mainSnapshot.positionMs + 10_000L
                                mainEngine.seekToMs(
                                    if (mainSnapshot.durationMs > 0L) target.coerceAtMost(mainSnapshot.durationMs) else target
                                )
                            },
                            onSetCue = ::setMainCue,
                            onTriggerCue = ::triggerMainCue,
                            onPlaybackModeChange = { playbackMode = it },
                            onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                            onSendToDeckA = {
                                mainSnapshot.track?.let {
                                    loadTrackToDeck(true, it, autoPlay = false)
                                    selectedPage = LinuxPage.DJ_STUDIO
                                }
                            },
                            onSendToDeckB = {
                                mainSnapshot.track?.let {
                                    loadTrackToDeck(false, it, autoPlay = false)
                                    selectedPage = LinuxPage.DJ_STUDIO
                                }
                            }
                        )

                        LinuxPage.DJ_STUDIO -> ProDjStudioPage(
                            deckAEngine = deckAEngine,
                            deckBEngine = deckBEngine,
                            deckASnapshot = deckASnapshot,
                            deckBSnapshot = deckBSnapshot,
                            tracks = tracks,
                            libraryStore = libraryStore,
                            crossfader = crossfader,
                            crossfaderCurve = prefsState.crossfaderCurve,
                            autoDjEnabled = prefsState.autoDjEnabled,
                            transitionSeconds = prefsState.autoTransitionSeconds,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onCrossfaderChange = onCrossfaderChange,
                            onCurveChange = { curve -> onUpdatePrefs { it.copy(crossfaderCurve = curve) } },
                            onAutoDjToggle = { en -> onUpdatePrefs { it.copy(autoDjEnabled = en) } },
                            onTransitionSecondsChange = { sec -> onUpdatePrefs { it.copy(autoTransitionSeconds = sec) } },
                            onTriggerAutoTransition = ::triggerSmoothCrossfade,
                            onLoadTrackToDeck = { isA, track -> loadTrackToDeck(isA, track, autoPlay = false) }
                        )

                        LinuxPage.EQUALIZER -> ProEqualizerAndDspPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor
                        )

                        LinuxPage.ONLINE -> UnifiedOnlineMusicPage(
                            onlineEngine = onlineEngine,
                            aiAssistant = aiAssistant,
                            localLibrary = tracks,
                            onlineFavorites = onlineFavorites,
                            customMoods = customMoods,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onPlayTrack = { track -> startPlaybackQueue(listOf(track), track) },
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onToggleOnlineFavorite = { track ->
                                val exists = onlineFavorites.any { it.id == track.id }
                                onlineFavorites = if (exists) onlineFavorites.filterNot { it.id == track.id } else onlineFavorites + track
                                libraryStore.saveOnlineFavorites(onlineFavorites)
                            },
                            onSaveMixAsPlaylist = { name, mixTracks ->
                                val newPl = DesktopPlaylist(
                                    id = "pl_${System.currentTimeMillis()}",
                                    name = name,
                                    trackPaths = mixTracks.map { it.effectiveStreamUrl }
                                )
                                playlists = playlists + newPl
                                libraryStore.savePlaylists(playlists)
                            },
                            onAddDownloadedTrackToLibrary = { localTrack ->
                                tracks = (tracks + localTrack).distinctBy { it.pathOrUrl }
                            }
                        )

                        LinuxPage.AI_MOODS -> AiMoodsStudioPage(
                            aiAssistant = aiAssistant,
                            allTracks = tracks,
                            customMoods = customMoods,
                            currentDeckATrack = deckASnapshot.track ?: mainSnapshot.track,
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onAddCustomMood = { cm ->
                                customMoods = customMoods + cm
                                libraryStore.saveCustomMoods(customMoods)
                            },
                            onDeleteCustomMood = { id ->
                                customMoods = customMoods.filterNot { it.id == id }
                                libraryStore.saveCustomMoods(customMoods)
                            },
                            onPlayMoodList = { list ->
                                list.firstOrNull()?.let { first ->
                                    startPlaybackQueue(list, first)
                                    loadTrackToDeck(true, first, autoPlay = false)
                                }
                                list.getOrNull(1)?.let { second ->
                                    loadTrackToDeck(false, second, autoPlay = false)
                                }
                            },
                            onSendRecommendedToDeckB = { track, pitch ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                deckBEngine.setPitchFactor(pitch)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.RADIO -> EnhancedRadioPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            activeTrack = mainSnapshot.track,
                            playerStatus = mainSnapshot.status,
                            isPlaying = mainSnapshot.isPlaying,
                            queueCount = playbackQueue.size,
                            onPlayStation = { station, radioQueue ->
                                val queueWithResolvedStation = radioQueue.map { queued ->
                                    if (queued.id == station.id) station else queued
                                }
                                startPlaybackQueue(queueWithResolvedStation, station)
                            },
                            onAddToQueue = ::addToQueue,
                            onLoadDeckA = { track ->
                                loadTrackToDeck(true, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onLoadDeckB = { track ->
                                loadTrackToDeck(false, track, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            },
                            onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                            onStop = mainEngine::stop
                        )

                        LinuxPage.QURAN -> EnhancedQuranPage(
                            isArabic = isArabic,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onPlayTrack = { startPlaybackQueue(listOf(it), it) },
                            onSendToDeckA = {
                                loadTrackToDeck(true, it, autoPlay = false)
                                selectedPage = LinuxPage.DJ_STUDIO
                            }
                        )

                        LinuxPage.MIC -> ProMicPage(isArabic = isArabic, accentColor = accentColor, panelColor = panelColor, panelRaisedColor = panelRaisedColor)

                        LinuxPage.SETTINGS -> SettingsAndUpdaterPage(
                            updater = autoUpdater,
                            prefsState = prefsState,
                            availableMixers = availableMixers,
                            tracks = tracks,
                            libraryStore = libraryStore,
                            accentColor = accentColor,
                            panelColor = panelColor,
                            panelRaisedColor = panelRaisedColor,
                            onUpdatePreferences = onUpdatePrefs,
                            onClearLibrary = {
                                tracks = emptyList()
                                favorites = emptySet()
                                libraryStore.clear()
                            },
                            onBackupRestored = { restored -> tracks = restored },
                            onRestartApp = onRestartApp
                        )
                    }
                }
            }

            // Bottom Persistent Player & Quick Deck Status Dock
            BottomPlayerDock(
                mainSnapshot = mainSnapshot,
                deckASnapshot = deckASnapshot,
                deckBSnapshot = deckBSnapshot,
                volume = masterVolume,
                isArabic = isArabic,
                accentColor = accentColor,
                onPlayPause = mainEngine::togglePlayPause,
                onStop = mainEngine::stop,
                onPrevious = ::playPreviousTrack,
                onNext = { playNextTrack() },
                queueCount = playbackQueue.size,
                onOpenQueue = { selectedPage = LinuxPage.QUEUE },
                onVolume = {
                    masterVolume = it
                    mainEngine.setVolume(it)
                },
                onOpenPlayer = { selectedPage = LinuxPage.PLAYER },
                onOpenDjStudio = { selectedPage = LinuxPage.DJ_STUDIO }
            )
        }
    }
}

@Composable
private fun CustomizableTopToolbar(
    prefsState: AppPreferencesState,
    updaterState: LinuxUpdaterUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    accentColor: Color,
    panelColor: Color,
    onOpenSettingsUpdater: () -> Unit,
    onUpdatePrefs: ((AppPreferencesState) -> AppPreferencesState) -> Unit
) {
    val isArabic = prefsState.isArabic
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        modifier = Modifier.fillMaxWidth().height(54.dp)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Filled.Album, null, tint = accentColor, modifier = Modifier.size(22.dp))
            Text(
                "DJ Studio Linux v${LinuxAutoUpdater.CURRENT_LINUX_VERSION}",
                fontWeight = FontWeight.Black,
                fontSize = 14.sp
            )

            Spacer(Modifier.weight(1f))

            if (prefsState.pinnedSearchInToolbar) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.width(240.dp).height(42.dp),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    placeholder = { Text(if (isArabic) "بحث سريع..." else "Quick search...", fontSize = 11.sp) }
                )
            }

            if (prefsState.pinnedDeviceInToolbar) {
                Surface(color = accentColor.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Speaker, null, tint = accentColor, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            prefsState.masterOutputDevice.ifBlank { "Default Audio" },
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            if (prefsState.pinnedUpdaterInToolbar) {
                AssistChip(
                    onClick = onOpenSettingsUpdater,
                    leadingIcon = { Icon(Icons.Filled.SystemUpdateAlt, null, modifier = Modifier.size(14.dp)) },
                    label = {
                        Text(
                            when (updaterState.phase) {
                                LinuxUpdaterPhase.UPDATE_AVAILABLE -> "Update v${updaterState.availableRelease?.cleanVersion}!"
                                LinuxUpdaterPhase.READY_TO_INSTALL -> "Install Ready!"
                                LinuxUpdaterPhase.CHECKING -> "Checking..."
                                else -> "v${updaterState.currentVersion}"
                            },
                            fontSize = 10.sp
                        )
                    }
                )
            }

            if (prefsState.pinnedThemeInToolbar) {
                IconButton(onClick = { onUpdatePrefs { it.copy(isDarkTheme = !it.isDarkTheme) } }) {
                    Icon(
                        if (prefsState.isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = "Toggle Theme"
                    )
                }
            }

            if (prefsState.pinnedLanguageInToolbar) {
                OutlinedButton(
                    onClick = { onUpdatePrefs { it.copy(isArabic = !it.isArabic) } },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text(if (isArabic) "EN" else "عربي", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Compact Mode & Full-Screen Toggles
            IconButton(onClick = { onUpdatePrefs { it.copy(compactMode = !it.compactMode) } }) {
                Icon(Icons.Filled.ViewCompact, contentDescription = "Compact Mode")
            }
            IconButton(onClick = { onUpdatePrefs { it.copy(fullScreenMode = !it.fullScreenMode) } }) {
                Icon(
                    if (prefsState.fullScreenMode) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = "Fullscreen (F11)"
                )
            }
        }
    }
}

@Composable
private fun AppNavigationSidebar(
    selectedPage: LinuxPage,
    trackCount: Int,
    favoriteCount: Int,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onSelectPage: (LinuxPage) -> Unit,
    onOpenFiles: () -> Unit,
    onScanFolder: () -> Unit
) {
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier.width(236.dp).fillMaxHeight()
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(accentColor, DjGreen))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Album, contentDescription = null, tint = Color.Black)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("DJ Studio Pro", fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Text(
                        if (isArabic) "نسخة Linux الاحترافية" else "Linux Pro Edition",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            LinuxPage.entries.forEach { page ->
                val active = page == selectedPage
                Surface(
                    color = if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent,
                    shape = RoundedCornerShape(11.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clickable { onSelectPage(page) }
                ) {
                    Row(Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            page.icon,
                            contentDescription = null,
                            tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (isArabic) page.labelAr else page.labelEn,
                            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Surface(color = panelRaisedColor, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isArabic) "$trackCount مقطع • $favoriteCount مفضلة"
                        else "$trackCount tracks • $favoriteCount favorites",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onOpenFiles, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                        Icon(Icons.Filled.AudioFile, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "إضافة ملفات" else "Add Files", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onScanFolder, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                        Icon(Icons.Filled.CreateNewFolder, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "فحص مجلد" else "Scan Folder", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactIconRail(
    selectedPage: LinuxPage,
    accentColor: Color,
    panelColor: Color,
    onSelectPage: (LinuxPage) -> Unit
) {
    Surface(
        color = panelColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier.width(60.dp).fillMaxHeight()
    ) {
        Column(
            Modifier.fillMaxSize().padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LinuxPage.entries.forEach { page ->
                val active = page == selectedPage
                IconButton(onClick = { onSelectPage(page) }) {
                    Icon(
                        page.icon,
                        contentDescription = page.labelEn,
                        tint = if (active) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ProLibraryPage(
    tracks: List<DesktopTrack>,
    allTracks: List<DesktopTrack>,
    favorites: Set<String>,
    playlists: List<DesktopPlaylist>,
    recentlyPlayed: List<DesktopTrack>,
    activeTrack: DesktopTrack?,
    query: String,
    favoritesOnly: Boolean,
    visibleColumns: Set<String>,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onQueryChange: (String) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onToggleFavorite: (DesktopTrack) -> Unit,
    onOpenFiles: () -> Unit,
    onScanFolder: () -> Unit,
    onExportPlaylistM3u: () -> Unit,
    onImportPlaylistM3u: () -> Unit,
    onRemoveDuplicates: () -> Unit,
    onPlayMain: (DesktopTrack) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onAddToPlaylist: (DesktopTrack, String) -> Unit,
    onLoadDeckA: (DesktopTrack) -> Unit,
    onLoadDeckB: (DesktopTrack) -> Unit
) {
    var selectedCategoryTab by remember { mutableStateOf("All") }
    var showRecentOnly by remember { mutableStateOf(false) }

    val displayed = remember(tracks, recentlyPlayed, selectedCategoryTab, showRecentOnly) {
        val base = if (showRecentOnly) recentlyPlayed else tracks
        if (selectedCategoryTab == "All") base
        else base.filter { it.category.equals(selectedCategoryTab, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    if (isArabic) "مكتبة الموسيقى الاحترافية وتنظيم المجموعات" else "Pro Music Library, Auto-Organizer & Playlists",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (isArabic) "تحليل تلقائي لـ BPM، المفتاح الموسيقي Camelot، المزاج، والتصنيف مع دعم استيراد وتصدير M3U8"
                    else "Automatic BPM, Camelot harmonic key, mood & category organization with M3U8 playlist import/export and duplicate cleanup",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = favoritesOnly,
                    onClick = onToggleFavoritesOnly,
                    label = { Text(if (isArabic) "المفضلة" else "Favorites", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = showRecentOnly,
                    onClick = { showRecentOnly = !showRecentOnly },
                    label = { Text(if (isArabic) "شُغّل مؤخراً (${recentlyPlayed.size})" else "History (${recentlyPlayed.size})", fontSize = 11.sp) }
                )
                OutlinedButton(onClick = onImportPlaylistM3u) {
                    Text(if (isArabic) "استيراد M3U8" else "Import M3U8", fontSize = 11.sp)
                }
                OutlinedButton(onClick = onExportPlaylistM3u, enabled = displayed.isNotEmpty()) {
                    Text(if (isArabic) "تصدير M3U8" else "Export M3U8", fontSize = 11.sp)
                }
                OutlinedButton(onClick = onRemoveDuplicates, enabled = allTracks.size > 1) {
                    Text(if (isArabic) "إزالة التكرار" else "Deduplicate", fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Auto-Organized Category Filter Row
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "Arabic", "English", "Classic & Oldies", "Sudanese Arabic", "Sudanese English", "Afro / Afrobeat", "Mixed Arabic & English").forEach { cat ->
                FilterChip(
                    selected = selectedCategoryTab == cat,
                    onClick = { selectedCategoryTab = cat },
                    label = { Text(cat, fontSize = 11.sp) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (displayed.isEmpty()) {
            Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.QueueMusic, null, tint = accentColor, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (isArabic) "أضف ملفات صوتية أو افحص مجلد الموسيقى أو افتح صفحة الموسيقى الأونلاين الموحدة"
                        else "Add audio files, scan your Music folder, or open the Unified Online Music page",
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onOpenFiles) { Text(if (isArabic) "اختيار ملفات صوتية" else "Choose Audio Files") }
                        OutlinedButton(onClick = onScanFolder) { Text(if (isArabic) "فحص مجلد" else "Scan Folder") }
                    }
                }
            }
        } else {
            Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(displayed, key = { it.id }) { track ->
                        val active = activeTrack?.id == track.id
                        val isFav = track.pathOrUrl in favorites
                        Surface(
                            color = if (active) accentColor.copy(alpha = 0.16f) else panelRaisedColor,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                var playlistMenuExpanded by remember(track.id) { mutableStateOf(false) }
                                IconButton(onClick = { onToggleFavorite(track) }) {
                                    Icon(
                                        if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (isFav) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val metaParts = buildList {
                                        if ("Artist" in visibleColumns) add(track.artist)
                                        if ("Category" in visibleColumns) add(track.category)
                                        if ("Mood" in visibleColumns) add(track.mood)
                                        if ("BPM" in visibleColumns) add("${track.bpm.toInt()} BPM")
                                        if ("Key" in visibleColumns) add("Key ${track.musicalKey}")
                                    }
                                    Text(
                                        metaParts.joinToString(" • "),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onAddToQueue(track) }) {
                                    Icon(Icons.Filled.QueueMusic, contentDescription = if (isArabic) "إضافة إلى قائمة الانتظار" else "Add to queue")
                                }
                                Box {
                                    IconButton(onClick = { playlistMenuExpanded = true }) {
                                        Icon(Icons.Filled.PlaylistAdd, contentDescription = if (isArabic) "إضافة إلى قائمة تشغيل" else "Add to playlist")
                                    }
                                    DropdownMenu(
                                        expanded = playlistMenuExpanded,
                                        onDismissRequest = { playlistMenuExpanded = false }
                                    ) {
                                        if (playlists.isEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text(if (isArabic) "أنشئ قائمة من تبويب قوائم التشغيل" else "Create a playlist in Playlists") },
                                                onClick = { playlistMenuExpanded = false },
                                                enabled = false
                                            )
                                        } else {
                                            playlists.forEach { playlist ->
                                                DropdownMenuItem(
                                                    text = { Text(playlist.name) },
                                                    onClick = {
                                                        onAddToPlaylist(track, playlist.id)
                                                        playlistMenuExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                Button(
                                    onClick = { onPlayMain(track) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isArabic) "تشغيل" else "Play", fontSize = 11.sp)
                                }
                                Spacer(Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = { onLoadDeckA(track) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("Deck A", fontSize = 11.sp) }
                                Spacer(Modifier.width(4.dp))
                                OutlinedButton(
                                    onClick = { onLoadDeckB(track) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("Deck B", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProPlayerPage(
    snapshot: AudioEngineSnapshot,
    masterVolume: Float,
    queueCount: Int,
    playbackMode: PlaybackMode,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    hasCue: Boolean,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onSetCue: () -> Unit,
    onTriggerCue: () -> Unit,
    onPlaybackModeChange: (PlaybackMode) -> Unit,
    onOpenQueue: () -> Unit,
    onSendToDeckA: () -> Unit,
    onSendToDeckB: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    if (isArabic) "المشغل الرئيسي الاحترافي" else "Master Audio Player & Visualizer",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (isArabic) "تحكم كامل في الانتقال، الكيو، وقائمة التشغيل"
                    else "Full transport, cue and playlist controls",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            OutlinedButton(onClick = onOpenQueue) {
                Icon(Icons.Filled.QueueMusic, null, modifier = Modifier.size(17.dp))
                Text(if (isArabic) "قائمة الانتظار ($queueCount)" else "Queue ($queueCount)")
            }
        }
        Surface(color = panelColor, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(84.dp).clip(RoundedCornerShape(20.dp))
                            .background(Brush.linearGradient(listOf(accentColor, DjGreen))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.MusicNote, null, tint = Color.Black, modifier = Modifier.size(42.dp))
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            snapshot.track?.title ?: if (isArabic) "لا يوجد مقطع محمّل" else "No track loaded",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                        Text(
                            snapshot.track?.let { "\${it.artist} • \${it.category} • \${it.mood} • \${snapshot.effectiveBpm} BPM (\${snapshot.camelotKey})" }
                                ?: if (isArabic) "اختر أغنية من المكتبة أو الأونلاين" else "Select a track from Library or Online Music",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                        Text(snapshot.status, color = accentColor, fontSize = 11.sp)
                    }
                }

                Slider(value = snapshot.progress, onValueChange = onSeekFraction, enabled = snapshot.durationMs > 0)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatClock(snapshot.positionMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatClock(snapshot.durationMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onPrevious, enabled = snapshot.track != null || queueCount > 0) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = if (isArabic) "السابق" else "Previous")
                    }
                    OutlinedButton(onClick = onSeekBackward, enabled = snapshot.track != null) {
                        Icon(Icons.Filled.Replay10, null)
                        Text(if (isArabic) "10 ث" else "10s")
                    }
                    Button(onClick = onPlayPause, enabled = snapshot.track != null) {
                        Icon(if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (snapshot.isPlaying) (if (isArabic) "إيقاف مؤقت" else "Pause") else (if (isArabic) "تشغيل" else "Play"))
                    }
                    OutlinedButton(onClick = onStop, enabled = snapshot.track != null) {
                        Icon(Icons.Filled.Stop, null)
                        Text(if (isArabic) "إيقاف" else "Stop")
                    }
                    OutlinedButton(onClick = onSeekForward, enabled = snapshot.track != null) {
                        Text(if (isArabic) "10 ث" else "10s")
                        Icon(Icons.Filled.Forward10, null)
                    }
                    IconButton(onClick = onNext, enabled = snapshot.track != null || queueCount > 0) {
                        Icon(Icons.Filled.SkipNext, contentDescription = if (isArabic) "التالي" else "Next")
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onSetCue, enabled = snapshot.track != null) {
                        Text(if (isArabic) "تعيين CUE" else "Set CUE")
                    }
                    OutlinedButton(onClick = onTriggerCue, enabled = hasCue) {
                        Text(if (isArabic) "رجوع إلى CUE" else "Return to CUE")
                    }
                    OutlinedButton(onClick = onSendToDeckA, enabled = snapshot.track != null) { Text("→ Deck A") }
                    OutlinedButton(onClick = onSendToDeckB, enabled = snapshot.track != null) { Text("→ Deck B") }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Filled.VolumeUp, null)
                    Slider(value = masterVolume, onValueChange = onVolumeChange, modifier = Modifier.width(140.dp))
                }
            }
        }
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isArabic) "نظام التشغيل" else "Playback Mode", fontWeight = FontWeight.Bold)
                PlaybackModeSelector(playbackMode, isArabic, onPlaybackModeChange)
                Text(
                    when (playbackMode) {
                        PlaybackMode.ORDER -> if (isArabic) "يشغّل الأغاني حسب ترتيب قائمة الانتظار." else "Plays tracks in queue order."
                        PlaybackMode.SHUFFLE -> if (isArabic) "يختار أغنية مختلفة عشوائياً من قائمة الانتظار." else "Chooses a different random track from the queue."
                        PlaybackMode.REPEAT_ONE -> if (isArabic) "يعيد الأغنية الحالية تلقائياً." else "Repeats the current track."
                        PlaybackMode.REPEAT_ALL -> if (isArabic) "يعيد القائمة من أولها بعد آخر أغنية." else "Restarts the queue after the last track."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun ProMicPage(
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color
) {
    val engine = remember { DesktopMicEngine() }
    val status by engine.status.collectAsState()
    val mixers = remember {
        runCatching {
            javax.sound.sampled.AudioSystem.getMixerInfo().filter { info ->
                runCatching { javax.sound.sampled.AudioSystem.getMixer(info).targetLineInfo.isNotEmpty() }.getOrDefault(false)
            }
        }.getOrDefault(emptyList())
    }
    var selectedInput by remember { mutableStateOf(mixers.firstOrNull()?.name.orEmpty()) }
    var echoEnabled by remember { mutableStateOf(true) }
    var recordEnabled by remember { mutableStateOf(false) }
    val active = status.startsWith("Starting") || status.startsWith("Microphone monitoring") || status.startsWith("Recording WAV")
    DisposableEffect(engine) { onDispose { engine.close() } }

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(if (isArabic) "المايك والكروكي الاحترافي" else "Microphone & Karaoke Studio", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(14.dp))
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isArabic) "تأثير الصدى المباشر (Live Mic Echo)" else "Live Microphone Echo DSP", fontWeight = FontWeight.Bold)
                    Switch(checked = echoEnabled, onCheckedChange = { echoEnabled = it }, enabled = !active)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isArabic) "تسجيل صوت المايك كملف WAV" else "Record Microphone to WAV File", fontWeight = FontWeight.Bold)
                    Switch(checked = recordEnabled, onCheckedChange = { recordEnabled = it }, enabled = !active)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            if (active) engine.stop()
                            else {
                                val file = if (recordEnabled) File(System.getProperty("user.home"), "Music/DJ-Mic-${System.currentTimeMillis()}.wav") else null
                                engine.start(selectedInput.ifBlank { null }, file, echoEnabled)
                            }
                        },
                        enabled = mixers.isNotEmpty() || active
                    ) {
                        Icon(if (active) Icons.Filled.Stop else Icons.Filled.Mic, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (active) (if (isArabic) "إيقاف المايك" else "Stop Mic") else (if (isArabic) "بدء المايك" else "Start Mic"))
                    }
                    Text(status, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun BottomPlayerDock(
    mainSnapshot: AudioEngineSnapshot,
    deckASnapshot: AudioEngineSnapshot,
    deckBSnapshot: AudioEngineSnapshot,
    volume: Float,
    isArabic: Boolean,
    accentColor: Color,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    queueCount: Int,
    onOpenQueue: () -> Unit,
    onVolume: (Float) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenDjStudio: () -> Unit
) {
    Surface(
        color = Color(0xFF10141C),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        modifier = Modifier.fillMaxWidth().height(74.dp)
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.MusicNote, null, tint = accentColor)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.widthIn(min = 140.dp, max = 260.dp).clickable(onClick = onOpenPlayer)) {
                Text(
                    mainSnapshot.track?.title ?: if (isArabic) "لا يوجد تشغيل رئيسي" else "Nothing playing",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    mainSnapshot.track?.artist ?: if (isArabic) "اختر مقطعاً من المكتبة أو الأونلاين" else "Select from Library or Online Music",
                    fontSize = 10.sp,
                    color = Color(0xFFA0ACBE),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(16.dp))

            // Quick Deck A & Deck B live badges
            Surface(
                color = Color(0xFF1C2330),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable(onClick = onOpenDjStudio)
            ) {
                Text(
                    "Deck A: ${deckASnapshot.track?.title?.take(18) ?: "Empty"} (${deckASnapshot.effectiveBpm.toInt()} BPM)",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 10.sp,
                    color = accentColor
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = Color(0xFF1C2330),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable(onClick = onOpenDjStudio)
            ) {
                Text(
                    "Deck B: ${deckBSnapshot.track?.title?.take(18) ?: "Empty"} (${deckBSnapshot.effectiveBpm.toInt()} BPM)",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 10.sp,
                    color = DjGreen
                )
            }

            Spacer(Modifier.weight(1f))

            IconButton(onClick = onPrevious) { Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", tint = Color.White) }
            IconButton(onClick = onStop) { Icon(Icons.Filled.Stop, null, tint = Color.White) }
            FilledIconButton(onClick = onPlayPause, enabled = mainSnapshot.track != null) {
                Icon(if (mainSnapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
            }
            IconButton(onClick = onNext) { Icon(Icons.Filled.SkipNext, contentDescription = "Next", tint = Color.White) }
            TextButton(onClick = onOpenQueue) { Text("Q $queueCount", color = accentColor, fontSize = 10.sp) }
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Filled.VolumeUp, null, tint = Color(0xFFA0ACBE))
            Slider(value = volume, onValueChange = onVolume, modifier = Modifier.width(120.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "${formatClock(mainSnapshot.positionMs)} / ${formatClock(mainSnapshot.durationMs)}",
                color = Color(0xFFA0ACBE),
                fontSize = 10.sp
            )
        }
    }
}

private fun chooseAudioFiles(): List<File> {
    val chooser = JFileChooser().apply {
        dialogTitle = "Select audio files for DJ Desktop Studio"
        isMultiSelectionEnabled = true
        fileFilter = FileNameExtensionFilter(
            "Audio files (MP3, WAV, OGG, FLAC, AIFF)",
            *DesktopLibrary.supportedExtensions.toTypedArray()
        )
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFiles?.toList().orEmpty()
    } else emptyList()
}

private fun chooseDirectory(): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Select music folder to scan"
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

private fun formatClock(milliseconds: Long): String {
    if (milliseconds <= 0L) return "00:00"
    val totalSeconds = milliseconds / 1000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
