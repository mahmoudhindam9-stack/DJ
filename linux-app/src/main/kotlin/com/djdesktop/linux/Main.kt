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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.flow.collect
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.math.roundToInt

private val DjBlue = Color(0xFF448AFF)
private val DjPink = Color(0xFFFF4081)
private val DjBackground = Color(0xFF090A0C)
private val DjPanel = Color(0xFF14161C)
private val DjPanelRaised = Color(0xFF1E2129)
private val DjGreen = Color(0xFF00E676)

private enum class AppPage(val key: String, val english: String, val arabic: String) {
    LIBRARY("library", "Music Library", "مكتبة الموسيقى"),
    PLAYER("player", "Now Playing", "المشغل"),
    DJ("dj", "DJ Studio", "استوديو DJ"),
    EQUALIZER("equalizer", "Equalizer", "الإيكولايزر"),
    ONLINE("online", "Online Music", "الموسيقى أونلاين"),
    RADIO("radio", "Radio", "الراديو"),
    QURAN("quran", "Holy Quran", "القرآن الكريم"),
    MIC("mic", "Mic / Karaoke", "المايك والكروكي"),
    SETTINGS("settings", "Settings", "الإعدادات")
}

fun main() = application {
    println("DJ_LINUX_STARTED")
    val windowState: WindowState = rememberWindowState(width = 1440.dp, height = 900.dp)
    Window(
        onCloseRequest = ::exitApplication,
        title = "DJ – Music Player & DJ Studio",
        state = windowState
    ) {
        DJLinuxApp()
    }
}

@Composable
private fun DJLinuxApp() {
    val player = remember { DesktopAudioEngine() }
    val playerState by player.snapshot.collectAsState()
    val deckA = remember { DesktopAudioEngine() }
    val deckB = remember { DesktopAudioEngine() }
    val deckAState by deckA.snapshot.collectAsState()
    val deckBState by deckB.snapshot.collectAsState()

    var page by remember { mutableStateOf(AppPage.LIBRARY) }
    var tracks by remember { mutableStateOf(DesktopLibraryStore.loadLibrary()) }
    var query by remember { mutableStateOf("") }
    var currentVolume by remember { mutableFloatStateOf(0.85f) }
    var crossfader by remember { mutableFloatStateOf(0.5f) }
    var isArabic by remember { mutableStateOf(true) }
    var favourites by remember { mutableStateOf(DesktopLibraryStore.loadFavourites()) }
    var streamUrl by remember { mutableStateOf("") }
    var streamTitle by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var deckATrack by remember { mutableStateOf<DesktopTrack?>(null) }
    var deckBTrack by remember { mutableStateOf<DesktopTrack?>(null) }

    DisposableEffect(Unit) {
        player.setVolume(currentVolume)
        deckA.setVolume(currentVolume * (1f - crossfader))
        deckB.setVolume(currentVolume * crossfader)
        onDispose {
            player.close()
            deckA.close()
            deckB.close()
        }
    }

    fun persistLibrary(next: List<DesktopTrack>) {
        tracks = next.distinctBy { it.location }
        DesktopLibraryStore.saveLibrary(tracks)
    }

    fun addFiles() {
        val chooser = JFileChooser().apply {
            dialogTitle = if (isArabic) "إضافة ملفات صوتية" else "Add music files"
            isMultiSelectionEnabled = true
            fileSelectionMode = JFileChooser.FILES_ONLY
            fileFilter = FileNameExtensionFilter(
                "Audio files (MP3, WAV, OGG, FLAC, AIFF)",
                "mp3", "wav", "ogg", "oga", "flac", "aiff", "aif", "au"
            )
        }
        if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            val selected = chooser.selectedFiles.toList().ifEmpty { listOfNotNull(chooser.selectedFile) }
            val found = DesktopLibrary.scanFiles(selected)
            persistLibrary(tracks + found)
            statusMessage = if (isArabic) "تمت إضافة ${found.size} ملف صوتي" else "Added ${found.size} audio file(s)"
        }
    }

    fun addFolder() {
        val chooser = JFileChooser().apply {
            dialogTitle = if (isArabic) "اختيار مجلد الموسيقى" else "Choose music folder"
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        }
        if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            val found = DesktopLibrary.scanFolder(chooser.selectedFile)
            persistLibrary(tracks + found)
            statusMessage = if (isArabic) "تم فحص المجلد وإضافة ${found.size} مقطع" else "Scanned folder and added ${found.size} track(s)"
        }
    }

    fun toggleFavourite(track: DesktopTrack) {
        favourites = if (track.location in favourites) favourites - track.location else favourites + track.location
        DesktopLibraryStore.saveFavourites(favourites)
    }

    val isPlaying = playerState.isPlaying
    val currentTrack = playerState.track

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = DjBlue,
            secondary = DjPink,
            tertiary = DjGreen,
            background = DjBackground,
            surface = DjPanel,
            surfaceVariant = DjPanelRaised,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = Color(0xFFE8EAED),
            onSurface = Color(0xFFE8EAED),
            onSurfaceVariant = Color(0xFF9AA4B2),
            outline = Color(0xFF343B47)
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Row(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        listOf(Color(0xFF0C111B), DjBackground, Color(0xFF120D17))
                    )
                )
            ) {
                Sidebar(
                    page = page,
                    isArabic = isArabic,
                    onNavigate = { page = it }
                )

                Column(Modifier.weight(1f).fillMaxHeight()) {
                    TopBar(
                        page = page,
                        isArabic = isArabic,
                        onToggleLanguage = { isArabic = !isArabic },
                        playing = isPlaying,
                        currentTitle = currentTrack?.title
                    )

                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (page) {
                            AppPage.LIBRARY -> LibraryPage(
                                tracks = tracks,
                                query = query,
                                favourites = favourites,
                                currentTrackId = currentTrack?.id,
                                isArabic = isArabic,
                                onQuery = { query = it },
                                onAddFiles = ::addFiles,
                                onAddFolder = ::addFolder,
                                onPlay = { player.play(it) },
                                onFavourite = ::toggleFavourite
                            )
                            AppPage.PLAYER -> NowPlayingPage(
                                snapshot = playerState,
                                isArabic = isArabic,
                                volume = currentVolume,
                                onVolume = {
                                    currentVolume = it
                                    player.setVolume(it)
                                },
                                onPlayPause = { player.togglePause() },
                                onStop = { player.stop() },
                                onSeek = { player.seekTo(it) },
                                onBrowse = ::addFiles
                            )
                            AppPage.DJ -> DJPage(
                                deckAState = deckAState,
                                deckBState = deckBState,
                                deckATrack = deckATrack,
                                deckBTrack = deckBTrack,
                                crossfader = crossfader,
                                isArabic = isArabic,
                                onSelectA = {
                                    chooseAudioFile()?.let { file ->
                                        DesktopLibrary.fromFile(file)?.let { deckATrack = it }
                                    }
                                },
                                onSelectB = {
                                    chooseAudioFile()?.let { file ->
                                        DesktopLibrary.fromFile(file)?.let { deckBTrack = it }
                                    }
                                },
                                onPlayA = { deckATrack?.let(deckA::play) },
                                onPlayB = { deckBTrack?.let(deckB::play) },
                                onPauseA = { deckA.togglePause() },
                                onPauseB = { deckB.togglePause() },
                                onStopA = { deckA.stop() },
                                onStopB = { deckB.stop() },
                                onCrossfader = {
                                    crossfader = it
                                    deckA.setVolume(currentVolume * (1f - it))
                                    deckB.setVolume(currentVolume * it)
                                }
                            )
                            AppPage.EQUALIZER -> EqualizerPage(isArabic = isArabic)
                            AppPage.ONLINE -> StreamPage(
                                title = if (isArabic) "الموسيقى أونلاين" else "Online Music",
                                description = if (isArabic) "شغّل رابط بث صوتي مباشر من الإنترنت" else "Play a direct internet audio stream URL",
                                url = streamUrl,
                                streamTitle = streamTitle,
                                isArabic = isArabic,
                                onUrl = { streamUrl = it },
                                onTitle = { streamTitle = it },
                                onPlay = {
                                    val parsed = streamUrl.trim()
                                    if (parsed.startsWith("https://") || parsed.startsWith("http://")) {
                                        player.play(DesktopLibrary.remote(parsed, streamTitle.ifBlank { "Online stream" }))
                                        page = AppPage.PLAYER
                                    } else statusMessage = if (isArabic) "أدخل رابط HTTP أو HTTPS صحيحاً" else "Enter a valid HTTP or HTTPS URL"
                                },
                                onStop = { player.stop() }
                            )
                            AppPage.RADIO -> StreamPage(
                                title = if (isArabic) "الراديو المباشر" else "Live Radio",
                                description = if (isArabic) "أدخل رابط بث MP3 أو OGG لمحطتك المفضلة" else "Enter an MP3 or OGG stream URL for your station",
                                url = streamUrl,
                                streamTitle = streamTitle,
                                isArabic = isArabic,
                                onUrl = { streamUrl = it },
                                onTitle = { streamTitle = it },
                                onPlay = {
                                    val parsed = streamUrl.trim()
                                    if (parsed.startsWith("https://") || parsed.startsWith("http://")) {
                                        player.play(DesktopLibrary.remote(parsed, streamTitle.ifBlank { "Live Radio" }))
                                        page = AppPage.PLAYER
                                    } else statusMessage = if (isArabic) "أدخل رابط HTTP أو HTTPS صحيحاً" else "Enter a valid HTTP or HTTPS URL"
                                },
                                onStop = { player.stop() }
                            )
                            AppPage.QURAN -> QuranPage(
                                isArabic = isArabic,
                                url = streamUrl,
                                title = streamTitle,
                                onUrl = { streamUrl = it },
                                onTitle = { streamTitle = it },
                                onPlay = {
                                    val parsed = streamUrl.trim()
                                    if (parsed.startsWith("https://") || parsed.startsWith("http://")) {
                                        player.play(DesktopLibrary.remote(parsed, streamTitle.ifBlank { if (isArabic) "تلاوة قرآنية" else "Quran recitation" }))
                                        page = AppPage.PLAYER
                                    } else statusMessage = if (isArabic) "أدخل رابط ملف تلاوة مباشر" else "Enter a direct recitation audio URL"
                                }
                            )
                            AppPage.MIC -> MicPage(isArabic = isArabic)
                            AppPage.SETTINGS -> SettingsPage(
                                isArabic = isArabic,
                                onToggleLanguage = { isArabic = !isArabic },
                                onClearLibrary = {
                                    player.stop()
                                    persistLibrary(emptyList())
                                    statusMessage = if (isArabic) "تم مسح مسارات المكتبة المحفوظة" else "Saved library paths cleared"
                                }
                            )
                        }
                    }

                    PlayerDock(
                        snapshot = playerState,
                        volume = currentVolume,
                        isArabic = isArabic,
                        onPlayPause = { player.togglePause() },
                        onStop = { player.stop() },
                        onVolume = {
                            currentVolume = it
                            player.setVolume(it)
                        },
                        onOpenPlayer = { page = AppPage.PLAYER }
                    )
                }
            }

            statusMessage?.let { message ->
                LaunchedEffect(message) {
                    kotlinx.coroutines.delay(2600)
                    if (statusMessage == message) statusMessage = null
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.padding(18.dp)
                ) {
                    Text(message, modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun chooseAudioFile(): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Choose an audio track"
        fileSelectionMode = JFileChooser.FILES_ONLY
        fileFilter = FileNameExtensionFilter("Audio files", "mp3", "wav", "ogg", "oga", "flac", "aiff", "aif")
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

@Composable
private fun Sidebar(page: AppPage, isArabic: Boolean, onNavigate: (AppPage) -> Unit) {
    Surface(
        color = Color(0xFF10141C).copy(alpha = 0.97f),
        modifier = Modifier.width(238.dp).fillMaxHeight(),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 13.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(DjBlue, DjPink))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Headphones, null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("DJ STUDIO", fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                    Text(if (isArabic) "إصدار Linux" else "LINUX EDITION", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, letterSpacing = 1.sp)
                }
            }
            Spacer(Modifier.height(25.dp))
            Text(if (isArabic) "مساحة العمل" else "WORKSPACE", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 10.dp, bottom = 8.dp))
            AppPage.entries.forEach { item ->
                val selected = page == item
                val icon = when (item) {
                    AppPage.LIBRARY -> Icons.Filled.LibraryMusic
                    AppPage.PLAYER -> Icons.Filled.PlayCircle
                    AppPage.DJ -> Icons.Filled.Headphones
                    AppPage.EQUALIZER -> Icons.Filled.Equalizer
                    AppPage.ONLINE -> Icons.Filled.Cloud
                    AppPage.RADIO -> Icons.Filled.Radio
                    AppPage.QURAN -> Icons.Filled.MenuBook
                    AppPage.MIC -> Icons.Filled.Mic
                    AppPage.SETTINGS -> Icons.Filled.Settings
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) DjBlue.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { onNavigate(item) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, null, tint = if (selected) DjBlue else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(if (isArabic) item.arabic else item.english, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontSize = 13.sp)
                    if (selected) {
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.size(6.dp).clip(CircleShape).background(DjBlue))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Surface(color = DjPanelRaised, shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(if (isArabic) "نسخة سطح المكتب" else "DESKTOP PORT", color = DjGreen, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(if (isArabic) "مبنية من مشروع Android الأصلي" else "Built from the original Android project", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("v4.0.0 • Linux x64", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    page: AppPage,
    isArabic: Boolean,
    onToggleLanguage: () -> Unit,
    playing: Boolean,
    currentTitle: String?
) {
    Row(
        Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (isArabic) page.arabic else page.english, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(
                currentTitle?.let { if (isArabic) "يعمل الآن: $it" else "Now playing: $it" }
                    ?: if (isArabic) "مشغل ومكسر موسيقى احترافي" else "Professional music player and DJ mixer",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(color = DjPanel, shape = CircleShape, border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f))) {
            Row(Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (playing) DjGreen else Color(0xFF667080)))
                Spacer(Modifier.width(7.dp))
                Text(if (playing) if (isArabic) "قيد التشغيل" else "PLAYING" else if (isArabic) "جاهز" else "READY", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(10.dp))
        IconButton(onClick = onToggleLanguage) {
            Icon(Icons.Filled.Language, if (isArabic) "English" else "العربية", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LibraryPage(
    tracks: List<DesktopTrack>,
    query: String,
    favourites: Set<String>,
    currentTrackId: String?,
    isArabic: Boolean,
    onQuery: (String) -> Unit,
    onAddFiles: () -> Unit,
    onAddFolder: () -> Unit,
    onPlay: (DesktopTrack) -> Unit,
    onFavourite: (DesktopTrack) -> Unit
) {
    val filtered = remember(tracks, query, favourites) {
        val base = if (query.isBlank()) tracks else tracks.filter {
            it.title.contains(query, true) || it.artist.contains(query, true) || it.location.contains(query, true)
        }
        base.sortedByDescending { it.location in favourites }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (isArabic) "مكتبتك الموسيقية" else "Your music library", fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text(if (isArabic) "${tracks.size} مقطع محفوظ على هذا الجهاز" else "${tracks.size} tracks saved on this device", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            OutlinedButton(onClick = onAddFolder) {
                Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(if (isArabic) "إضافة مجلد" else "Add folder")
            }
            Spacer(Modifier.width(9.dp))
            Button(onClick = onAddFiles) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(if (isArabic) "إضافة ملفات" else "Add files")
            }
        }
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text(if (isArabic) "ابحث بالاسم أو الفنان أو مسار الملف" else "Search title, artist or file path") },
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(13.dp))
        Surface(color = DjPanel.copy(alpha = 0.85f), shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isArabic) "المقطع" else "TRACK", Modifier.weight(1f), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(if (isArabic) "الفنان" else "ARTIST", Modifier.width(180.dp), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(if (isArabic) "المدة" else "DURATION", Modifier.width(70.dp), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.width(68.dp))
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                if (filtered.isEmpty()) {
                    Column(Modifier.fillMaxSize().padding(25.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.Filled.LibraryMusic, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(if (isArabic) "المكتبة فارغة" else "Your library is empty", fontWeight = FontWeight.Bold)
                        Text(if (isArabic) "أضف ملفاتك أو مجلد الموسيقى للبدء" else "Add audio files or a music folder to get started", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                } else {
                    LazyColumn {
                        items(filtered, key = { it.id }) { track ->
                            val isCurrent = track.id == currentTrackId
                            Row(
                                Modifier.fillMaxWidth()
                                    .background(if (isCurrent) DjBlue.copy(alpha = 0.10f) else Color.Transparent)
                                    .clickable { onPlay(track) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(if (isCurrent) DjBlue.copy(alpha = 0.24f) else DjPanelRaised), contentAlignment = Alignment.Center) {
                                    Icon(if (isCurrent) Icons.Filled.VolumeUp else Icons.Filled.MusicNote, null, tint = if (isCurrent) DjBlue else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium, color = if (isCurrent) DjBlue else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                                    Text(track.fileName, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(track.artist, Modifier.width(180.dp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatTime(track.durationMs), Modifier.width(70.dp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                IconButton(onClick = { onFavourite(track) }, modifier = Modifier.size(32.dp)) {
                                    Icon(if (track.location in favourites) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, null, tint = if (track.location in favourites) DjPink else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = { onPlay(track) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Filled.PlayArrow, if (isArabic) "تشغيل" else "Play", tint = DjGreen)
                                }
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.035f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingPage(
    snapshot: AudioEngineSnapshot,
    isArabic: Boolean,
    volume: Float,
    onVolume: (Float) -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onSeek: (Long) -> Unit,
    onBrowse: () -> Unit
) {
    var seekPreview by remember(snapshot.track?.id) { mutableFloatStateOf(snapshot.positionMs.toFloat()) }
    var isSeeking by remember { mutableStateOf(false) }
    LaunchedEffect(snapshot.positionMs, snapshot.track?.id) {
        if (!isSeeking) seekPreview = snapshot.positionMs.toFloat()
    }
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(if (isArabic) "المشغل الرئيسي" else "Main Player", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Surface(color = DjPanel, shape = RoundedCornerShape(22.dp), modifier = Modifier.weight(1.25f).fillMaxHeight()) {
                Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size(170.dp).clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(DjBlue.copy(alpha = 0.5f), DjPink.copy(alpha = 0.24f), DjPanelRaised))), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Headphones, null, tint = Color.White, modifier = Modifier.size(88.dp))
                    }
                    Spacer(Modifier.height(26.dp))
                    Text(snapshot.track?.title ?: if (isArabic) "لا يوجد مقطع محدد" else "No track selected", fontSize = 21.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(snapshot.track?.artist ?: if (isArabic) "اختر أغنية من المكتبة" else "Choose a song from your library", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        IconButton(onClick = onStop) { Icon(Icons.Filled.Stop, null, modifier = Modifier.size(26.dp)) }
                        FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(58.dp), enabled = snapshot.track != null) {
                            Icon(if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, modifier = Modifier.size(32.dp))
                        }
                        IconButton(onClick = onBrowse) { Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(24.dp)) }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(if (isArabic) "مستوى الصوت" else "MASTER VOLUME", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Slider(value = volume, onValueChange = onVolume, modifier = Modifier.widthIn(max = 360.dp))
                }
            }
            Surface(color = DjPanel, shape = RoundedCornerShape(22.dp), modifier = Modifier.weight(0.75f).fillMaxHeight()) {
                Column(Modifier.fillMaxSize().padding(22.dp)) {
                    Text(if (isArabic) "معلومات التشغيل" else "PLAYBACK INFO", color = DjBlue, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontSize = 11.sp)
                    Spacer(Modifier.height(18.dp))
                    InfoLine(if (isArabic) "الحالة" else "Status", when { snapshot.isPlaying -> if (isArabic) "يعمل" else "Playing"; snapshot.isPaused -> if (isArabic) "متوقف مؤقتاً" else "Paused"; snapshot.error != null -> if (isArabic) "خطأ" else "Error"; else -> if (isArabic) "جاهز" else "Ready" })
                    InfoLine(if (isArabic) "المدة" else "Duration", formatTime(snapshot.durationMs))
                    InfoLine(if (isArabic) "الموقع" else "Position", formatTime(snapshot.positionMs))
                    InfoLine(if (isArabic) "المصدر" else "Source", if (snapshot.track?.isRemote == true) "HTTP stream" else "Local audio")
                    Spacer(Modifier.height(18.dp))
                    snapshot.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(if (isArabic) "ملاحظة" else "NOTE", color = DjGreen, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    Text(if (isArabic) "يتم تشغيل الصوت عبر محرك Linux المحلي، وليس Android Media3." else "Audio is played by the native Linux engine, not Android Media3.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (snapshot.durationMs > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatTime(snapshot.positionMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = seekPreview.coerceIn(0f, snapshot.durationMs.toFloat()),
                    onValueChange = { isSeeking = true; seekPreview = it },
                    onValueChangeFinished = { isSeeking = false; onSeek(seekPreview.toLong()) },
                    valueRange = 0f..snapshot.durationMs.toFloat(),
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                )
                Text(formatTime(snapshot.durationMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    HorizontalDivider(color = Color.White.copy(alpha = 0.04f))
}

@Composable
private fun DJPage(
    deckAState: AudioEngineSnapshot,
    deckBState: AudioEngineSnapshot,
    deckATrack: DesktopTrack?,
    deckBTrack: DesktopTrack?,
    crossfader: Float,
    isArabic: Boolean,
    onSelectA: () -> Unit,
    onSelectB: () -> Unit,
    onPlayA: () -> Unit,
    onPlayB: () -> Unit,
    onPauseA: () -> Unit,
    onPauseB: () -> Unit,
    onStopA: () -> Unit,
    onStopB: () -> Unit,
    onCrossfader: (Float) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(if (isArabic) "استوديو DJ" else "DJ Studio", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text(if (isArabic) "مشغلان مستقلان مع مزج صوتي مباشر" else "Two independent decks with live crossfader", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            DeckPanel("DECK A", deckATrack, deckAState, isArabic, onSelectA, onPlayA, onPauseA, onStopA, Modifier.weight(1f))
            DeckPanel("DECK B", deckBTrack, deckBState, isArabic, onSelectB, onPlayB, onPauseB, onStopB, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        Surface(color = DjPanel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 15.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isArabic) "من A إلى B" else "A / B CROSSFADER", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("A  ${(crossfader * 100).roundToInt()}%  B", color = DjBlue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Slider(value = crossfader, onValueChange = onCrossfader)
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("A", color = DjBlue, fontWeight = FontWeight.Black)
                    Text("CENTER", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    Text("B", color = DjPink, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
private fun DeckPanel(
    name: String,
    track: DesktopTrack?,
    state: AudioEngineSnapshot,
    isArabic: Boolean,
    onSelect: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(color = DjPanel, shape = RoundedCornerShape(20.dp), modifier = modifier.fillMaxHeight()) {
        Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(name, color = if (name.endsWith("A")) DjBlue else DjPink, fontWeight = FontWeight.Black, letterSpacing = 2.sp, fontSize = 15.sp)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.size(140.dp).clip(CircleShape).background(Brush.linearGradient(listOf(if (name.endsWith("A")) DjBlue.copy(alpha = 0.35f) else DjPink.copy(alpha = 0.35f), DjPanelRaised))), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Album, null, modifier = Modifier.size(80.dp), tint = Color.White)
            }
            Spacer(Modifier.height(20.dp))
            Text(track?.title ?: if (isArabic) "اختر مقطعاً" else "Select a track", fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track?.artist ?: "—", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Text("${formatTime(state.positionMs)} / ${formatTime(state.durationMs)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSelect) { Icon(Icons.Filled.FolderOpen, null); Spacer(Modifier.width(4.dp)); Text(if (isArabic) "اختيار" else "Load") }
                FilledIconButton(onClick = onPlay, enabled = track != null) { Icon(Icons.Filled.PlayArrow, null) }
                IconButton(onClick = onPause, enabled = track != null) { Icon(if (state.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause, null) }
                IconButton(onClick = onStop, enabled = track != null) { Icon(Icons.Filled.Stop, null) }
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 10.sp) }
        }
    }
}

@Composable
private fun EqualizerPage(isArabic: Boolean) {
    val labels = listOf("60", "170", "310", "600", "1K", "3K", "6K", "12K", "14K", "16K")
    var enabled by remember { mutableStateOf(DesktopEqualizerState.enabled) }
    var preamp by remember { mutableFloatStateOf(DesktopEqualizerState.preampDb) }
    var levels by remember { mutableStateOf(DesktopEqualizerState.levelsDb) }
    var preset by remember { mutableStateOf("Custom") }

    val presets = mapOf(
        "Flat" to List(10) { 0f },
        "Rock" to listOf(5f, 3f, -1f, -3f, -1f, 2f, 4f, 5f, 5f, 4f),
        "Pop" to listOf(-1f, 2f, 4f, 4f, 1f, -1f, -1f, 1f, 2f, 2f),
        "Jazz" to listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 2f, 3f, 4f),
        "Bass Boost" to listOf(8f, 7f, 5f, 2f, 0f, -1f, -2f, -2f, -1f, 0f),
        "Vocal" to listOf(-3f, -2f, 0f, 3f, 5f, 4f, 2f, 0f, -1f, -2f)
    )

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (isArabic) "الإيكولايزر الاحترافي" else "10-Band Graphic Equalizer", fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text(if (isArabic) "معالجة رقمية للصوت أثناء التشغيل" else "Real-time PCM audio processing", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (isArabic) "تشغيل" else "Enabled", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Switch(checked = enabled, onCheckedChange = {
                    enabled = it
                    DesktopEqualizerState.updateEnabled(it)
                })
            }
        }
        Spacer(Modifier.height(18.dp))
        Surface(color = DjPanel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isArabic) "الإعدادات المسبقة" else "PRESETS", color = DjBlue, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.width(12.dp))
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        presets.keys.forEach { name ->
                            FilterChip(
                                selected = preset == name,
                                onClick = {
                                    preset = name
                                    levels = presets.getValue(name)
                                    levels.forEachIndexed { index, value -> DesktopEqualizerState.setBand(index, value) }
                                },
                                label = { Text(name) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isArabic) "مستوى ما قبل التضخيم" else "PREAMP", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Text("${preamp.roundToInt()} dB", color = DjGreen, fontWeight = FontWeight.Bold)
                }
                Slider(value = preamp, onValueChange = {
                    preamp = it
                    preset = "Custom"
                    DesktopEqualizerState.setPreamp(it)
                }, valueRange = -12f..12f)
            }
        }
        Spacer(Modifier.height(14.dp))
        Surface(color = DjPanel, shape = RoundedCornerShape(18.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                labels.forEachIndexed { index, label ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${levels[index].roundToInt()} dB", color = if (levels[index] >= 0) DjGreen else DjPink, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Slider(
                            value = levels[index],
                            onValueChange = {
                                levels = levels.toMutableList().also { list -> list[index] = it }
                                preset = "Custom"
                                DesktopEqualizerState.setBand(index, it)
                            },
                            valueRange = -12f..12f,
                            modifier = Modifier.width(82.dp)
                        )
                        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text("Hz", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 8.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamPage(
    title: String,
    description: String,
    url: String,
    streamTitle: String,
    isArabic: Boolean,
    onUrl: (String) -> Unit,
    onTitle: (String) -> Unit,
    onPlay: () -> Unit,
    onStop: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Spacer(Modifier.height(20.dp))
        Surface(color = DjPanel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp)) {
                Text(if (isArabic) "بيانات البث" else "STREAM SOURCE", color = DjBlue, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.sp)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(value = streamTitle, onValueChange = onTitle, modifier = Modifier.fillMaxWidth(), label = { Text(if (isArabic) "اسم المحطة أو المقطع" else "Station or track name") }, singleLine = true)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = url, onValueChange = onUrl, modifier = Modifier.fillMaxWidth(), label = { Text("HTTP / HTTPS audio URL") }, placeholder = { Text("https://example.com/audio.mp3") }, singleLine = true)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onPlay) { Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(if (isArabic) "تشغيل البث" else "Play stream") }
                    OutlinedButton(onClick = onStop) { Icon(Icons.Filled.Stop, null); Spacer(Modifier.width(6.dp)); Text(if (isArabic) "إيقاف" else "Stop") }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Surface(color = DjPanelRaised, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, null, tint = DjGreen)
                Spacer(Modifier.width(10.dp))
                Text(if (isArabic) "يدعم هذا المسار روابط الصوت المباشرة التي يستطيع Java Sound فك ترميزها، مثل MP3 وOGG. قوائم خدمات الموسيقى تحتاج وصلات API منفصلة." else "This desktop stream path supports direct audio URLs that Java Sound can decode (such as MP3 and OGG). Third-party music catalogues require their own API adapters.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun QuranPage(
    isArabic: Boolean,
    url: String,
    title: String,
    onUrl: (String) -> Unit,
    onTitle: (String) -> Unit,
    onPlay: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(if (isArabic) "القرآن الكريم" else "Holy Quran", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text(if (isArabic) "تشغيل تلاوات القرآن من مصدر صوتي مباشر" else "Play Quran recitations from a direct audio source", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Spacer(Modifier.height(18.dp))
        Surface(color = DjPanel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp)) {
                Text(if (isArabic) "مصدر التلاوة" else "RECITATION SOURCE", color = DjGreen, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.sp)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(value = title, onValueChange = onTitle, modifier = Modifier.fillMaxWidth(), label = { Text(if (isArabic) "اسم السورة أو القارئ" else "Surah or reciter") }, singleLine = true)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = url, onValueChange = onUrl, modifier = Modifier.fillMaxWidth(), label = { Text(if (isArabic) "رابط ملف التلاوة MP3" else "Recitation MP3 URL") }, singleLine = true)
                Spacer(Modifier.height(14.dp))
                Button(onClick = onPlay) { Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(if (isArabic) "تشغيل التلاوة" else "Play recitation") }
            }
        }
        Spacer(Modifier.height(18.dp))
        Surface(color = DjPanelRaised, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Text(if (isArabic) "هذه النسخة الأولية تتيح تشغيل رابط التلاوة مباشرة. فهرس القراء والسور والتنزيل والمزامنة مع نسخة Android لم تُنقل بعد إلى واجهة Linux." else "This first Linux port plays direct recitation URLs. The Android reciter/surah catalogue, offline downloads and cross-device sync are not yet ported to the Linux interface.", modifier = Modifier.padding(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}

@Composable
private fun MicPage(isArabic: Boolean) {
    val engine = remember { DesktopMicEngine() }
    val status by engine.status.collectAsState()
    val mixers = remember {
        javax.sound.sampled.AudioSystem.getMixerInfo().filter { info ->
            runCatching { javax.sound.sampled.AudioSystem.getMixer(info).targetLineInfo.isNotEmpty() }
                .getOrDefault(false)
        }
    }
    var selectedInput by remember { mutableStateOf(mixers.firstOrNull()?.name.orEmpty()) }
    var showDeviceMenu by remember { mutableStateOf(false) }
    var echoEnabled by remember { mutableStateOf(true) }
    var recordEnabled by remember { mutableStateOf(false) }
    val active = status.startsWith("Starting") || status.startsWith("Microphone monitoring") || status.startsWith("Recording WAV")
    DisposableEffect(engine) { onDispose { engine.close() } }

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(if (isArabic) "المايك والكروكي" else "Microphone & Karaoke", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text(if (isArabic) "مراقبة صوت المايك وتسجيل WAV مع صدى أساسي" else "Live microphone monitoring and WAV recording with basic echo", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        Spacer(Modifier.height(18.dp))
        Surface(color = DjPanel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Text(if (isArabic) "جهاز الإدخال" else "INPUT DEVICE", color = DjBlue, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                Spacer(Modifier.height(10.dp))
                Box {
                    OutlinedButton(onClick = { showDeviceMenu = true }, enabled = mixers.isNotEmpty()) {
                        Icon(Icons.Filled.Mic, null)
                        Spacer(Modifier.width(8.dp))
                        Text(selectedInput.ifBlank { if (isArabic) "جهاز المايك الافتراضي" else "Default microphone" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = showDeviceMenu, onDismissRequest = { showDeviceMenu = false }) {
                        mixers.forEach { mixer ->
                            DropdownMenuItem(text = { Text(mixer.name) }, onClick = { selectedInput = mixer.name; showDeviceMenu = false })
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (isArabic) "تأثير الصدى" else "Echo effect", fontWeight = FontWeight.SemiBold)
                        Text(if (isArabic) "صدى رقمي خفيف لمراقبة المايك" else "A light digital echo on the monitored microphone", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                    Switch(checked = echoEnabled, onCheckedChange = { echoEnabled = it }, enabled = !active)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (isArabic) "حفظ التسجيل" else "Save recording", fontWeight = FontWeight.SemiBold)
                        Text(if (isArabic) "حفظ صوت المايك كملف WAV" else "Save microphone audio to a WAV file", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                    Switch(checked = recordEnabled, onCheckedChange = { recordEnabled = it }, enabled = !active)
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            if (active) engine.stop()
                            else {
                                val file = if (recordEnabled) chooseRecordingFile() else null
                                if (!recordEnabled || file != null) engine.start(selectedInput.ifBlank { null }, file, echoEnabled)
                            }
                        },
                        enabled = mixers.isNotEmpty() || active
                    ) {
                        Icon(if (active) Icons.Filled.Stop else Icons.Filled.Mic, null)
                        Spacer(Modifier.width(7.dp))
                        Text(if (active) if (isArabic) "إيقاف المايك" else "Stop microphone" else if (isArabic) "بدء المراقبة" else "Start monitoring")
                    }
                    Surface(color = if (active) DjGreen.copy(alpha = 0.14f) else DjPanelRaised, shape = CircleShape) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(if (active) DjGreen else Color(0xFF667080)))
                            Spacer(Modifier.width(7.dp))
                            Text(status, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (mixers.isEmpty()) {
            Surface(color = DjPanelRaised, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Text(if (isArabic) "لم يعثر Linux على جهاز إدخال صوت. افحص إعدادات المايك في إعدادات Linux." else "Linux did not expose a microphone input device. Check the Linux audio settings.", modifier = Modifier.padding(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
        Text(
            if (isArabic) "المتوفر حاليًا هو مراقبة المايك، صدى بسيط وتسجيل WAV. مؤثرات تغيير الصوت المتقدمة ومزج المايك مع Decks تحتاج نقلًا إضافيًا." else "Available now: microphone monitoring, basic echo and WAV recording. Advanced voice-changing effects and routing into DJ decks require further porting.",
            modifier = Modifier.padding(top = 14.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp
        )
    }
}

private fun chooseRecordingFile(): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = "Save microphone recording"
        dialogType = JFileChooser.SAVE_DIALOG
        selectedFile = File("DJ-Microphone-Recording.wav")
    }
    if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return null
    val selected = chooser.selectedFile
    return if (selected.name.endsWith(".wav", true)) selected else File(selected.parentFile, selected.name + ".wav")
}

@Composable
private fun SettingsPage(isArabic: Boolean, onToggleLanguage: () -> Unit, onClearLibrary: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text(if (isArabic) "الإعدادات" else "Settings", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(18.dp))
        Surface(color = DjPanel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (isArabic) "لغة الواجهة" else "Interface language", fontWeight = FontWeight.Bold)
                        Text(if (isArabic) "العربية / English" else "Arabic / English", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onToggleLanguage) { Text(if (isArabic) "English" else "العربية") }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color.White.copy(alpha = 0.06f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (isArabic) "مسارات المكتبة المحفوظة" else "Saved library paths", fontWeight = FontWeight.Bold)
                        Text(if (isArabic) "إزالة قائمة الملفات المحفوظة من تفضيلات التطبيق" else "Remove saved file paths from application preferences", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onClearLibrary) { Text(if (isArabic) "مسح المسارات" else "Clear paths") }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Surface(color = DjPanelRaised, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("DJ Android → Linux", color = DjGreen, fontWeight = FontWeight.Black)
                Text(if (isArabic) "هذا بناء Linux مستقل بمصدر داخل مستودع DJ. تطبيق Android الأصلي وملفاته لم يتم تعديلها." else "This is a separate Linux build inside the DJ repository. The original Android application and its files remain unchanged.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                Text("Linux x86_64 • Compose Desktop • Java Sound", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun PlayerDock(
    snapshot: AudioEngineSnapshot,
    volume: Float,
    isArabic: Boolean,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onVolume: (Float) -> Unit,
    onOpenPlayer: () -> Unit
) {
    Surface(
        color = Color(0xFF10141C),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        modifier = Modifier.fillMaxWidth().height(82.dp)
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(DjPanelRaised), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.MusicNote, null, tint = DjBlue)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.widthIn(min = 120.dp, max = 260.dp).clickable(onClick = onOpenPlayer)) {
                Text(snapshot.track?.title ?: if (isArabic) "لا يوجد تشغيل" else "Nothing playing", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(snapshot.track?.artist ?: if (isArabic) "اختر مقطعاً من المكتبة" else "Choose a track from Library", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onStop) { Icon(Icons.Filled.Stop, null) }
            FilledIconButton(onClick = onPlayPause, enabled = snapshot.track != null) {
                Icon(if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null)
            }
            Spacer(Modifier.width(12.dp))
            Icon(Icons.Filled.VolumeUp, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(value = volume, onValueChange = onVolume, modifier = Modifier.width(130.dp))
            Spacer(Modifier.width(8.dp))
            Text("${formatTime(snapshot.positionMs)}${if (snapshot.durationMs > 0) " / ${formatTime(snapshot.durationMs)}" else ""}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    if (milliseconds <= 0L) return "00:00"
    val totalSeconds = milliseconds / 1000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
