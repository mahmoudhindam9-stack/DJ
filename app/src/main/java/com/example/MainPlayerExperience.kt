package com.example
import androidx.core.content.ContextCompat

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavHostController
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import com.example.model.AudioItem
import com.example.model.Playlist
import com.example.player.AudioPlayerController
import com.example.player.RepeatOption
import com.example.room.AppDatabase
import com.example.room.PlaylistEntity
import com.example.room.PlaylistRepository
import com.example.utils.MusicScanner
import com.example.updater.GitHubUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.Locale
import java.text.Normalizer

private suspend fun addToLibrary(
    library: SnapshotStateList<AudioItem>,
    songs: List<AudioItem>,
    context: Context
): List<AudioItem> {
    if (songs.isEmpty()) return emptyList()
    val resolved = ArrayList<AudioItem>(songs.size)
    val byUri = library.associateBy { it.uri.toString() }.toMutableMap()
    val byId = library.associateBy { it.id }.toMutableMap()
    var changed = false

    for (song in songs) {
        val uriKey = song.uri.toString()
        val existing = byUri[uriKey] ?: byId[song.id]
        if (existing != null) {
            resolved.add(existing)
        } else {
            library.add(song)
            byUri[uriKey] = song
            byId[song.id] = song
            resolved.add(song)
            changed = true
        }
    }

    if (changed) {
        val snapshot = library.toList()
        runCatching { PlayerLibraryStore.save(context, snapshot) }
    }
    return resolved
}
private fun normalizeSmartSearch(value: String): String {
    val withoutMarks = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
    return withoutMarks.lowercase(Locale.ROOT)
        .replace("أ", "ا")
        .replace("إ", "ا")
        .replace("آ", "ا")
        .replace("ٱ", "ا")
        .replace("ى", "ي")
        .replace("ة", "ه")
        .replace("ؤ", "و")
        .replace("ئ", "ي")
        .replace("ـ", "")
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
}

private fun smartTrackMatches(song: AudioItem, query: String): Boolean {
    val normalizedQuery = normalizeSmartSearch(query)
    if (normalizedQuery.isBlank()) return true
    val haystack = normalizeSmartSearch(
        listOf(song.title, song.artist, song.album, song.uri.toString()).joinToString(" ")
    )
    return normalizedQuery.split(" ")
        .filter { it.isNotBlank() }
        .all { token -> haystack.contains(token) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreenV2(
    playerController: AudioPlayerController,
    audioLibrary: SnapshotStateList<AudioItem>,
    playlists: List<Playlist>,
    onPauseDJ: () -> Unit,
    navController: NavHostController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { PlaylistRepository(AppDatabase.getDatabase(context).playlistDao()) }
    var showNowPlaying by remember { mutableStateOf(playerController.currentSong != null) }
    var showQueue by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var addSongToPlaylist by remember { mutableStateOf<AudioItem?>(null) }
    var addSongsPlaylistId by remember { mutableStateOf<String?>(null) }
    var addFolderPlaylistId by remember { mutableStateOf<String?>(null) }
    var showMixPlaylists by remember { mutableStateOf(false) }
    var showLibraryMenu by remember { mutableStateOf(false) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    
    
     

    val isArabic by com.example.ui.locale.AppLanguageManager.isArabicFlow.collectAsState()

    LaunchedEffect(playerController.currentSong?.id) {
        if (playerController.currentSong != null) showNowPlaying = true
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val songs = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    runCatching { MusicScanner.parsePickedUri(context, uri) }.getOrNull()
                }
            }
            addToLibrary(audioLibrary, songs, context)
            infoMessage = if (isArabic) "تمت إضافة ${songs.size} مقطع" else "Added ${songs.size} song(s)"
        }
    }

    var showMusicImport by remember { mutableStateOf(false) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val target = addFolderPlaylistId
        addFolderPlaylistId = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val songs = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                }
                FolderAudioImporter.scan(context, uri)
            }
            val canonical = addToLibrary(audioLibrary, songs, context)
            if (target != null && canonical.isNotEmpty()) {
                playlists.firstOrNull { it.id == target }?.let { playlist ->
                    repo.updateSongs(playlist.id, (playlist.songIds + canonical.map { it.id }).distinct().joinToString(","))
                }
            }
            infoMessage = if (isArabic) "تمت إضافة ${songs.size} مقطع من المجلد" else "Added ${songs.size} song(s) from folder"
        }
    }

    val playFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val songs = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                FolderAudioImporter.scan(context, uri, includeSubfolders = false)
            }
            if (songs.isNotEmpty()) {
                onPauseDJ()
                addToLibrary(audioLibrary, songs, context)
                playerController.playCollection(songs, 0)
                showNowPlaying = true
                infoMessage = if (isArabic) "جاري تشغيل ${songs.size} مقطع من المجلد" else "Playing ${songs.size} song(s) from folder"
            } else {
                infoMessage = if (isArabic) "لا توجد ملفات صوتية قابلة للتشغيل في المجلد المحدد" else "No playable audio files in selected folder"
            }
        }
    }

    fun runDeviceScan() {
        scope.launch {
            val songs = withContext(Dispatchers.IO) { MusicScanner.scanMediaStoreAudio(context) }
            addToLibrary(audioLibrary, songs, context)
            infoMessage = if (isArabic) "تم فحص وإضافة ${songs.size} مقطع من الجهاز" else "Scanned ${songs.size} device song(s)"
        }
    }

    val scanPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) runDeviceScan()
        else infoMessage = if (isArabic) "تم رفض إذن التخزين؛ لم يتم فحص ملفات الجهاز" else "Storage permission denied; device music was not scanned"
    }

    val scanDevice = {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            runDeviceScan()
        } else {
            scanPermissionLauncher.launch(permission)
        }
    }

    if (showNowPlaying && playerController.currentSong != null) {
        NowPlayingFullScreenV2(
            playerController = playerController,
            onBack = { showNowPlaying = false },
            onQueue = { showQueue = true },
            onPauseDJ = onPauseDJ,
            navController = navController
        )
    } else {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isArabic) "مكتبة الموسيقى" else "MUSIC LIBRARY",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        letterSpacing = if (isArabic) 0.sp else 2.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        if (isArabic) "الصوتيات المحلية وقوائم التشغيل" else "Local audio and playlists",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                var showLanguageMenu by remember { mutableStateOf(false) }
                val currentLangMode by com.example.ui.locale.AppLanguageManager.languageMode.collectAsState()
                IconButton(
                    onClick = { navController.navigate("web_access") { launchSingleTop = true } }
                ) {
                    Icon(Icons.Filled.Public, contentDescription = if (isArabic) "بوابة الويب والمزامنة" else "DJ Web & Cloud Sync")
                }
                Box {
                    IconButton(onClick = { showLanguageMenu = true }) {
                        Icon(Icons.Filled.Language, contentDescription = if (isArabic) "اللغة" else "Language")
                    }
                    DropdownMenu(expanded = showLanguageMenu, onDismissRequest = { showLanguageMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (currentLangMode == com.example.ui.locale.LanguageMode.AUTO) (if (isArabic) "✓ تلقائي (النظام)" else "✓ Auto (System)") else (if (isArabic) "تلقائي (النظام)" else "Auto (System)")) },
                            onClick = {
                                showLanguageMenu = false
                                com.example.ui.locale.AppLanguageManager.setLanguageMode(context, com.example.ui.locale.LanguageMode.AUTO)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (currentLangMode == com.example.ui.locale.LanguageMode.ARABIC) "✓ العربية (RTL)" else "العربية (RTL)") },
                            onClick = {
                                showLanguageMenu = false
                                com.example.ui.locale.AppLanguageManager.setLanguageMode(context, com.example.ui.locale.LanguageMode.ARABIC)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (currentLangMode == com.example.ui.locale.LanguageMode.ENGLISH) "✓ English (LTR)" else "English (LTR)") },
                            onClick = {
                                showLanguageMenu = false
                                com.example.ui.locale.AppLanguageManager.setLanguageMode(context, com.example.ui.locale.LanguageMode.ENGLISH)
                            }
                        )
                    }
                }
                var showThemeMenu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { showThemeMenu = true }, modifier = Modifier) {
                        Icon(androidx.compose.material.icons.Icons.Filled.Palette, contentDescription = if (isArabic) "المظاهر" else "Themes")
                    }
                    DropdownMenu(expanded = showThemeMenu, onDismissRequest = { showThemeMenu = false }) {
                        com.example.ui.theme.AppThemeOption.values().forEach { themeOpt ->
                            DropdownMenuItem(
                                text = { Text(themeOpt.displayName) },
                                onClick = {
                                    showThemeMenu = false
                                    com.example.ui.theme.ThemeManager.setTheme(context, themeOpt)
                                }
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = { showLibraryMenu = true }, modifier = Modifier) {
                        Icon(Icons.Filled.MoreVert, if (isArabic) "قائمة المكتبة" else "Library menu")
                    }
                    DropdownMenu(expanded = showLibraryMenu, onDismissRequest = { showLibraryMenu = false }) {
                    DropdownMenuItem(
                        modifier = Modifier,
                        text = { Text(if (isArabic) "فحص موسيقى الجهاز" else "Scan device music") },
                        onClick = { showLibraryMenu = false; scanDevice() },
                        leadingIcon = { Icon(Icons.Filled.LibraryMusic, null) }
                    )
                    DropdownMenuItem(
                        modifier = Modifier,
                        text = { Text(if (isArabic) "إضافة ملفات صوتية" else "Add audio files") },
                        onClick = { showLibraryMenu = false; filePicker.launch(arrayOf("audio/*")) },
                        leadingIcon = { Icon(Icons.Filled.Add, null) }
                    )
                    DropdownMenuItem(
                        modifier = Modifier,
                        text = { Text(if (isArabic) "تشغيل مجلد" else "Play folder") },
                        onClick = { showLibraryMenu = false; playFolderPicker.launch(null) },
                        leadingIcon = { Icon(Icons.Filled.FolderOpen, null) }
                    )
                    DropdownMenuItem(
                        modifier = Modifier,
                        text = { Text(if (isArabic) "استيراد الموسيقى" else "Import Music") },
                        onClick = { showLibraryMenu = false; showMusicImport = true },
                        leadingIcon = { Icon(Icons.Filled.Folder, null) }
                    )
                    DropdownMenuItem(
                        modifier = Modifier,
                        text = { Text(if (isArabic) "البحث عن التحديثات وتنزيلها" else "Check for updates") },
                        onClick = {
                            showLibraryMenu = false
                            scope.launch(Dispatchers.IO) {
                                try {
                                    val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                                    val version = pInfo.versionName ?: "1.0"
                                    GitHubUpdater.checkForUpdates(
                                        context = context,
                                        currentVersion = version,
                                        showToast = true,
                                        autoDownload = true
                                    )
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }
                        },
                        leadingIcon = { Icon(Icons.Filled.SystemUpdate, null) }
                    )
                    }
                }
            }
            infoMessage?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showCreatePlaylist = true }, Modifier.weight(1f)) {
                    Icon(Icons.Filled.Add, null)
                    Spacer(Modifier.width(5.dp))
                    Text(if (isArabic) "قائمة تشغيل جديدة" else "New playlist")
                }
                OutlinedButton(onClick = { showMixPlaylists = true }, Modifier.weight(1f), enabled = playlists.size >= 2) {
                    Icon(Icons.Filled.Shuffle, null)
                    Spacer(Modifier.width(5.dp))
                    Text(if (isArabic) "دمج القوائم" else "Mix playlists")
                }
            }
            Spacer(Modifier.height(10.dp))
            var trackSearchQuery by rememberSaveable { mutableStateOf("") }
            val visibleTracks = remember(audioLibrary.toList(), trackSearchQuery) {
                audioLibrary.filter { smartTrackMatches(it, trackSearchQuery) }
            }

            OutlinedTextField(
                value = trackSearchQuery,
                onValueChange = { trackSearchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = if (isArabic) "بحث" else "Search") },
                trailingIcon = {
                    if (trackSearchQuery.isNotBlank()) {
                        IconButton(onClick = { trackSearchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = if (isArabic) "مسح البحث" else "Clear search")
                        }
                    }
                },
                label = { Text(if (isArabic) "البحث الذكي" else "Smart Search") },
                placeholder = { Text(if (isArabic) "الأغنية، الفنان، الألبوم، أو المسار" else "Song, artist, album, or location") }
            )
            Spacer(Modifier.height(5.dp))
            com.example.ui.components.DjSectionHeader(if (isArabic) "جميع المقاطع" else "ALL TRACKS")
            if (trackSearchQuery.isNotBlank()) {
                Text(
                    if (isArabic) "${visibleTracks.size} نتيجة" else "${visibleTracks.size} result(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 3.dp)
                )
            }
            Spacer(Modifier.height(5.dp))
            if (audioLibrary.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(0.58f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.LibraryMusic, null, Modifier.size(48.dp)); Spacer(Modifier.height(8.dp))
                        Text(if (isArabic) "مكتبتك فارغة حالياً" else "Your library is empty", fontWeight = FontWeight.SemiBold); Spacer(Modifier.height(8.dp))
                        Button(onClick = { filePicker.launch(arrayOf("audio/*")) }) { Text(if (isArabic) "إضافة أغاني" else "Add songs") }
                    }
                }
            } else {
                LazyColumn(
                    Modifier.weight(0.58f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(visibleTracks, key = { it.id }) { song ->
                        val isCurrentSong = playerController.currentSong?.id == song.id
                        val showPause = isCurrentSong && playerController.isPlaying
                        com.example.ui.components.DjSurfaceCard(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.MusicNote, null); Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) { Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(song.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                IconButton(onClick = { addSongToPlaylist = song }) { Icon(Icons.Filled.Add, if (isArabic) "إضافة لقائمة التشغيل" else "Add to playlist") }
                                FilledIconButton(onClick = {
                                    if (isCurrentSong) {
                                        playerController.togglePlayPause()
                                    } else {
                                        onPauseDJ()
                                        playerController.play(song, audioLibrary)
                                    }
                                    showNowPlaying = true
                                }) {
                                    Icon(
                                        if (showPause) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        if (showPause) (if (isArabic) "إيقاف مؤقت" else "Pause") else (if (isArabic) "تشغيل" else "Play")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            if (playlists.isNotEmpty()) {
                com.example.ui.components.DjSectionHeader(if (isArabic) "قوائم التشغيل" else "PLAYLISTS")
                Spacer(Modifier.height(5.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(0.42f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    playlists.chunked(3).forEach { rowPlaylists ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            rowPlaylists.forEach { playlist ->
                                val songs = playlist.songIds.mapNotNull { id -> audioLibrary.firstOrNull { it.id == id } }
                                Box(Modifier.weight(1f)) {
                                    com.example.ui.components.DjSurfaceCard(Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, Modifier.size(25.dp))
                                            Spacer(Modifier.height(3.dp))
                                            Text(
                                                playlist.name,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Text(
                                                if (isArabic) "${songs.size} مقطع" else "${songs.size} song(s)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                                IconButton(
                                                    onClick = {
                                                        if (songs.isNotEmpty()) {
                                                            onPauseDJ()
                                                            playerController.play(songs.first(), songs)
                                                            showNowPlaying = true
                                                        }
                                                    },
                                                    modifier = Modifier.size(34.dp)
                                                ) { Icon(Icons.Filled.PlayArrow, if (isArabic) "تشغيل" else "Play", Modifier.size(20.dp)) }
                                                IconButton(
                                                    onClick = {
                                                        if (songs.isNotEmpty()) {
                                                            onPauseDJ()
                                                            playerController.startShuffle(songs)
                                                            showNowPlaying = true
                                                        }
                                                    },
                                                    modifier = Modifier.size(34.dp)
                                                ) { Icon(Icons.Filled.Shuffle, if (isArabic) "عشوائي" else "Shuffle", Modifier.size(20.dp)) }
                                                IconButton(
                                                    onClick = { addSongsPlaylistId = playlist.id },
                                                    modifier = Modifier.size(34.dp)
                                                ) { Icon(Icons.Filled.Add, if (isArabic) "إضافة أغاني" else "Add songs", Modifier.size(20.dp)) }
                                            }
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                                IconButton(
                                                    onClick = { addFolderPlaylistId = playlist.id; folderPicker.launch(null) },
                                                    modifier = Modifier.size(34.dp)
                                                ) { Icon(Icons.Filled.Folder, if (isArabic) "إضافة مجلد" else "Add folder", Modifier.size(20.dp)) }
                                                IconButton(
                                                    onClick = { scope.launch { repo.delete(playlist.id) } },
                                                    modifier = Modifier.size(34.dp)
                                                ) { Icon(Icons.Filled.Delete, if (isArabic) "حذف" else "Delete", Modifier.size(20.dp)) }
                                            }
                                        }
                                    }
                                }
                            }
                            repeat(3 - rowPlaylists.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

        }
    }

    if (showCreatePlaylist) {
        CreatePlaylistDialog({ showCreatePlaylist = false }) { name ->
            scope.launch { repo.insert(PlaylistEntity(playlistId = UUID.randomUUID().toString(), name = name, songIdsJson = "")); showCreatePlaylist = false }
        }
    }
    addSongToPlaylist?.let { song ->
        PlaylistPickerDialog(song, playlists, { addSongToPlaylist = null }, { playlist ->
            scope.launch { repo.updateSongs(playlist.id, (playlist.songIds + song.id).distinct().joinToString(",")); addSongToPlaylist = null }
        }, { name ->
            scope.launch { repo.insert(PlaylistEntity(playlistId = UUID.randomUUID().toString(), name = name, songIdsJson = song.id)); addSongToPlaylist = null }
        })
    }
    addSongsPlaylistId?.let { playlistId ->
        playlists.firstOrNull { it.id == playlistId }?.let { playlist ->
            LibraryMultiSelectDialog(playlist, audioLibrary, { addSongsPlaylistId = null }) { ids ->
                scope.launch { repo.updateSongs(playlist.id, ids.joinToString(",")); addSongsPlaylistId = null }
            }
        }
    }
    if (showQueue) QueueSheet(playerController, playlists, audioLibrary, repo, { showQueue = false }) { song -> playerController.play(song, null); showQueue = false }
    if (showMusicImport) {
        MusicImportDialog(
            onDismiss = { showMusicImport = false },
            playlists = playlists,
            onImportToLibrary = { items ->
                scope.launch {
                    val canonical = addToLibrary(audioLibrary, items, context)
                    infoMessage = if (isArabic) "تمت إضافة ${canonical.size} مقطع إلى المكتبة" else "Added ${canonical.size} song(s) to library"
                }
            },
            onImportToPlaylist = { items, playlistId ->
                scope.launch {
                    val canonical = addToLibrary(audioLibrary, items, context)
                    playlists.firstOrNull { it.id == playlistId }?.let { playlist ->
                        repo.updateSongs(playlistId, (playlist.songIds + canonical.map { it.id }).distinct().joinToString(","))
                    }
                    infoMessage = if (isArabic) "تمت إضافة ${canonical.size} مقطع" else "Added ${canonical.size} song(s)"
                }
            },
            onCreatePlaylistAndImport = { items, name ->
                scope.launch {
                    val canonical = addToLibrary(audioLibrary, items, context)
                    repo.insert(
                        com.example.room.PlaylistEntity(
                            playlistId = java.util.UUID.randomUUID().toString(),
                            name = name,
                            songIdsJson = canonical.map { it.id }.distinct().joinToString(",")
                        )
                    )
                    infoMessage = if (isArabic) "تم إنشاء قائمة التشغيل $name" else "Created playlist $name"
                }
            },
            onPlayNow = { items, startIndex ->
                scope.launch {
                    if (items.isNotEmpty()) {
                        onPauseDJ()
                        val canonical = addToLibrary(audioLibrary, items, context)
                        playerController.playCollection(canonical, startIndex)
                        showNowPlaying = true
                    }
                }
            }
        )
    }

    if (showMixPlaylists) MixPlaylistsDialog(playlists, audioLibrary, { showMixPlaylists = false }) { songs, shuffle ->
        if (songs.isNotEmpty()) {
            onPauseDJ()
            if (shuffle) {
                playerController.startShuffle(songs)
            } else {
                playerController.play(songs.first(), songs)
            }
            showNowPlaying = true
        }
        showMixPlaylists = false
    }
}

@Composable
private fun CreatePlaylistDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    val isArabic by com.example.ui.locale.AppLanguageManager.isArabicFlow.collectAsState()
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isArabic) "إنشاء قائمة تشغيل" else "Create playlist") },
        text = { OutlinedTextField(name, { name = it }, label = { Text(if (isArabic) "اسم قائمة التشغيل" else "Playlist name") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onCreate(name.trim()) }) { Text(if (isArabic) "إنشاء" else "Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isArabic) "إلغاء" else "Cancel") } }
    )
}

@Composable
private fun PlaylistPickerDialog(song: AudioItem, playlists: List<Playlist>, onDismiss: () -> Unit, onSelect: (Playlist) -> Unit, onCreatePlaylist: (String) -> Unit) {
    val isArabic by com.example.ui.locale.AppLanguageManager.isArabicFlow.collectAsState()
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isArabic) "إضافة ${song.title}" else "Add ${song.title}") },
        text = {
            Column {
                if (playlists.isEmpty()) Text(if (isArabic) "لا توجد قوائم تشغيل بعد." else "No playlists yet.")
                playlists.forEach { p ->
                    TextButton(onClick = { onSelect(p) }, Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth()) {
                            Text(p.name, Modifier.weight(1f))
                            if (song.id in p.songIds) Icon(Icons.Filled.Check, null)
                        }
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text(if (isArabic) "قائمة تشغيل جديدة" else "New playlist") }, singleLine = true)
                if (name.isNotBlank()) TextButton(onClick = { onCreatePlaylist(name.trim()) }) { Text(if (isArabic) "إنشاء وإضافة" else "Create and add") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(if (isArabic) "تم" else "Done") } }
    )
}

@Composable
private fun LibraryMultiSelectDialog(playlist: Playlist, library: List<AudioItem>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    val isArabic by com.example.ui.locale.AppLanguageManager.isArabicFlow.collectAsState()
    val selected = remember { mutableStateMapOf<String, Boolean>().also { map -> playlist.songIds.forEach { map[it] = true } } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isArabic) "مقاطع قائمة ${playlist.name}" else "Songs for ${playlist.name}") },
        text = {
            LazyColumn(Modifier.heightIn(max = 500.dp)) {
                items(library, key = { it.id }) { song ->
                    Row(Modifier.fillMaxWidth().clickable { selected[song.id] = selected[song.id] != true }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(selected[song.id] == true, { selected[song.id] = it })
                        Spacer(Modifier.width(6.dp))
                        Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(library.filter { selected[it.id] == true }.map { it.id }) }) { Text(if (isArabic) "حفظ" else "Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isArabic) "إلغاء" else "Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NowPlayingFullScreenV2(
    playerController: AudioPlayerController,
    onBack: () -> Unit,
    onQueue: () -> Unit,
    onPauseDJ: () -> Unit,
    navController: NavHostController
) {
    val isArabic by com.example.ui.locale.AppLanguageManager.isArabicFlow.collectAsState()
    val song = playerController.currentSong ?: return
    val maxPos = playerController.durationMs.coerceAtLeast(1L).toFloat()
    val current = playerController.currentPositionMs.coerceIn(0L, maxPos.toLong()).toFloat()
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, if (isArabic) "رجوع" else "Back")
            }
            Text(
                if (isArabic) "قيد التشغيل الآن" else "NOW PLAYING",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                letterSpacing = if (isArabic) 0.sp else 2.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onQueue) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, if (isArabic) "قائمة الانتظار" else "Queue")
                }
                IconButton(onClick = {
                    navController.navigate("full_player") {
                        launchSingleTop = true
                    }
                }) {
                    Icon(Icons.Filled.Fullscreen, if (isArabic) "ملء الشاشة" else "Full screen")
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        com.example.visualizer.AudioVisualizerContainer(
            playerController = playerController,
            modifier = Modifier.fillMaxWidth().weight(0.85f)
        )
        Spacer(Modifier.height(18.dp))
        Text(song.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(song.artist, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Slider(current, { playerController.seekTo(it.toLong()) }, valueRange = 0f..maxPos)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(MusicScanner.formatMs(playerController.currentPositionMs), style = MaterialTheme.typography.labelSmall); Text(MusicScanner.formatMs(playerController.durationMs), style = MaterialTheme.typography.labelSmall) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { playerController.playPrevious() }) { Icon(Icons.Filled.SkipPrevious, if (isArabic) "السابق" else "Previous") }
            FilledIconButton(onClick = { onPauseDJ(); playerController.togglePlayPause() }, Modifier.size(66.dp)) { Icon(if (playerController.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (isArabic) "تشغيل/إيقاف" else "Play/Pause", Modifier.size(36.dp)) }
            IconButton(onClick = { playerController.playNext() }) { Icon(Icons.Filled.SkipNext, if (isArabic) "التالي" else "Next") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { playerController.toggleShuffle() }) { Icon(Icons.Filled.Shuffle, if (isArabic) "عشوائي" else "Shuffle", tint = if (playerController.isShuffle) MaterialTheme.colorScheme.primary else LocalContentColor.current) }
            IconButton(onClick = { playerController.toggleRepeat() }) { Icon(Icons.Filled.Repeat, if (isArabic) "تكرار" else "Repeat", tint = if (playerController.repeatOption != RepeatOption.OFF) MaterialTheme.colorScheme.primary else LocalContentColor.current) }
            OutlinedButton(onClick = onQueue) { Icon(Icons.AutoMirrored.Filled.QueueMusic, null); Spacer(Modifier.width(5.dp)); Text(if (isArabic) "قائمة الانتظار" else "Queue") }
            if (song.id.startsWith("quran:")) {
                IconButton(onClick = { navController.navigate("quran_reader") { launchSingleTop = true } }) {
                    Icon(Icons.Filled.MenuBook, contentDescription = if (isArabic) "فتح المصحف" else "Open Quran", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(
                if (isArabic) "مدة التداخل الصوتي (Crossfade): ${playerController.crossfadeDurationMs / 1000} ثانية"
                else "CROSSFADE DURATION: ${playerController.crossfadeDurationMs / 1000}s",
                style = MaterialTheme.typography.labelSmall
            )
            Slider(value = playerController.crossfadeDurationMs.toFloat(), onValueChange = { playerController.crossfadeDurationMs = it.toLong() }, valueRange = 0f..10000f, steps = 9)
        }

        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    controller: AudioPlayerController,
    playlists: List<Playlist>,
    library: SnapshotStateList<AudioItem>,
    playlistRepo: PlaylistRepository,
    onDismiss: () -> Unit,
    onSelect: (AudioItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isArabic by com.example.ui.locale.AppLanguageManager.isArabicFlow.collectAsState()
    val isDownloadingQueue by OnlineQueueDownloader.isDownloading.collectAsState()
    val queueDownloadStatus by OnlineQueueDownloader.downloadStatus.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showExistingDialog by remember { mutableStateOf(false) }
    var showDownloadSelectDialog by remember { mutableStateOf(false) }
    var pendingDownloadSongs by remember { mutableStateOf<List<AudioItem>>(emptyList()) }
    var pendingDownloadFolder by remember { mutableStateOf<Uri?>(null) }
    var playlistName by remember { mutableStateOf("") }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val folder = pendingDownloadFolder
        val selected = pendingDownloadSongs
        pendingDownloadFolder = null
        pendingDownloadSongs = emptyList()
        if (granted && folder != null && selected.isNotEmpty()) {
            OnlineQueueDownloader.startDirectBackgroundDownload(context, folder, selected)
        } else if (!granted) {
            message = if (isArabic) {
                "اسمح بإشعارات التطبيق حتى تتابع التنزيل من شريط الإشعارات، ثم أعد المحاولة"
            } else {
                "Allow app notifications to track downloads, then try again"
            }
        }
    }

    LaunchedEffect(context) {
        OnlineQueueDownloader.observe(context)
    }

    val onlineSongs = remember(controller.playlist.toList()) {
        controller.playlist.filter(OnlineQueueDownloader::isDownloadable)
    }
    val hasOnlineSongs = onlineSongs.isNotEmpty()

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val selectedToDownload = pendingDownloadSongs.ifEmpty { onlineSongs }
        pendingDownloadSongs = emptyList()
        if (uri == null || selectedToDownload.isEmpty()) return@rememberLauncherForActivityResult
        val permissionPersisted = runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }.isSuccess
        if (!permissionPersisted) {
            message = if (isArabic) {
                "تعذر حفظ صلاحية مجلد التنزيل. اختر المجلد مرة أخرى واسمح بالوصول إليه"
            } else {
                "Could not retain access to the download folder. Please select it again and grant access"
            }
            return@rememberLauncherForActivityResult
        }
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadSongs = selectedToDownload
            pendingDownloadFolder = uri
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            OnlineQueueDownloader.startDirectBackgroundDownload(context, uri, selectedToDownload)
        }
    }

    suspend fun persistQueueItems() {
        val existingIds = library.map { it.id }.toHashSet()
        val newItems = controller.playlist.filter { existingIds.add(it.id) }
        if (newItems.isNotEmpty()) {
            library.addAll(newItems)
            PlayerLibraryStore.save(context, newItems)
        }
    }

    fun saveCurrentQueue(name: String) {
        val cleaned = name.trim()
        val items = controller.playlist.toList()
        if (cleaned.isBlank() || items.isEmpty()) return
        scope.launch {
            persistQueueItems()
            playlistRepo.insert(
                PlaylistEntity(
                    playlistId = UUID.randomUUID().toString(),
                    name = cleaned,
                    songIdsJson = items.joinToString(",") { it.id }
                )
            )
            message = if (isArabic) "تم حفظ قائمة التشغيل" else "Playlist saved"
        }
    }

    fun addQueueToExisting(playlist: Playlist) {
        val items = controller.playlist.toList()
        if (items.isEmpty()) return
        scope.launch {
            persistQueueItems()
            val merged = (playlist.songIds + items.map { it.id }).distinct().joinToString(",")
            playlistRepo.updateSongs(playlist.id, merged)
            message = if (isArabic) "تمت الإضافة إلى ${playlist.name}" else "Added to ${playlist.name}"
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isArabic) "قائمة الانتظار القادمة" else "UPCOMING QUEUE",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        letterSpacing = if (isArabic) 0.sp else 2.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        if (isArabic) "${controller.playlist.size} عنصر" else "${controller.playlist.size} item(s)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (hasOnlineSongs || isDownloadingQueue) {
                    Button(
                        onClick = { if (!isDownloadingQueue) showDownloadSelectDialog = true },
                        enabled = !isDownloadingQueue,
                        modifier = Modifier.testTag("queue_download_list_button")
                    ) {
                        Icon(Icons.Filled.Download, null)
                        Spacer(Modifier.width(5.dp))
                        Text(if (isDownloadingQueue) (if (isArabic) "جاري التنزيل..." else "Downloading...") else (if (isArabic) "تنزيل القائمة" else "Download List"))
                    }
                }
            }
            queueDownloadStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp)) }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(controller.playlist, key = { com.example.player.UnifiedPlaybackQueue.stableKey(it) }) { song ->
                    val isCurrent = controller.currentSong?.let {
                        com.example.player.UnifiedPlaybackQueue.stableKey(it) == com.example.player.UnifiedPlaybackQueue.stableKey(song)
                    } == true
                    val rowBg = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else androidx.compose.ui.graphics.Color.Transparent
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(rowBg)
                            .clickable { onSelect(song) }
                            .padding(9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isCurrent) Icons.Filled.PlayArrow else Icons.Filled.MusicNote,
                            null,
                            tint = if (isCurrent) MaterialTheme.colorScheme.primary else LocalContentColor.current
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                song.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                            Text(
                                if (song.album.isNotBlank()) "${song.artist} • ${song.album}" else song.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { playlistName = ""; showSaveDialog = true },
                    enabled = controller.playlist.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Save, null)
                    Spacer(Modifier.width(5.dp))
                    Text(if (isArabic) "حفظ كقائمة تشغيل" else "Save Playlist")
                }
                OutlinedButton(
                    onClick = { showExistingDialog = true },
                    enabled = controller.playlist.isNotEmpty() && playlists.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.PlaylistAdd, null)
                    Spacer(Modifier.width(5.dp))
                    Text(if (isArabic) "إضافة لقائمة حالية" else "Add to Existing")
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(if (isArabic) "حفظ قائمة التشغيل" else "Save Playlist") },
            text = { OutlinedTextField(value = playlistName, onValueChange = { playlistName = it }, label = { Text(if (isArabic) "اسم قائمة التشغيل" else "Playlist name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val name = playlistName.trim()
                    if (name.isNotBlank()) { showSaveDialog = false; saveCurrentQueue(name) }
                }) { Text(if (isArabic) "حفظ" else "Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveDialog = false }) { Text(if (isArabic) "إلغاء" else "Cancel") } }
        )
    }

    if (showExistingDialog) {
        AlertDialog(
            onDismissRequest = { showExistingDialog = false },
            title = { Text(if (isArabic) "إضافة إلى قائمة تشغيل حالية" else "Add to Existing Playlist") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(playlists, key = { it.id }) { playlist ->
                        TextButton(onClick = { showExistingDialog = false; addQueueToExisting(playlist) }, modifier = Modifier.fillMaxWidth()) {
                            Text(playlist.name, modifier = Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showExistingDialog = false }) { Text(if (isArabic) "إلغاء" else "Cancel") } }
        )
    }

    if (showDownloadSelectDialog && onlineSongs.isNotEmpty()) {
        QueueDownloadSelectionDialog(
            songs = onlineSongs,
            isArabic = isArabic,
            onDismiss = { showDownloadSelectDialog = false },
            onSaveAndPickFolder = { selected ->
                pendingDownloadSongs = selected
                showDownloadSelectDialog = false
                folderPicker.launch(null)
            }
        )
    }
}

@Composable
private fun QueueDownloadSelectionDialog(
    songs: List<AudioItem>,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onSaveAndPickFolder: (List<AudioItem>) -> Unit
) {
    val selectedKeys = remember(songs) {
        mutableStateMapOf<String, Boolean>().apply {
            songs.forEach { put(com.example.player.UnifiedPlaybackQueue.stableKey(it), true) }
        }
    }
    val selectedCount = songs.count { selectedKeys[com.example.player.UnifiedPlaybackQueue.stableKey(it)] == true }
    val allSelected = songs.isNotEmpty() && selectedCount == songs.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .heightIn(max = 580.dp)
                .testTag("queue_download_selection_dialog"),
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Text(
                    text = if (isArabic) "تحديد المقاطع والسور للتنزيل" else "Select Tracks and Surahs to Download",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isArabic) {
                        "اختر المقاطع أو السور ثم اضغط حفظ لاختيار مجلد الحفظ ($selectedCount / ${songs.size})"
                    } else {
                        "Choose tracks or Quran surahs, then tap Save to pick a folder ($selectedCount / ${songs.size})"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .clickable {
                            val nextVal = !allSelected
                            songs.forEach { selectedKeys[com.example.player.UnifiedPlaybackQueue.stableKey(it)] = nextVal }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("queue_download_select_all_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = allSelected,
                        onCheckedChange = { checked ->
                            songs.forEach { selectedKeys[com.example.player.UnifiedPlaybackQueue.stableKey(it)] = checked }
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isArabic) "تحديد الكل (${songs.size})" else "Select All (${songs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 120.dp, max = 360.dp)
                        .testTag("queue_download_selection_list"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    items(songs, key = { com.example.player.UnifiedPlaybackQueue.stableKey(it) }) { song ->
                        val key = com.example.player.UnifiedPlaybackQueue.stableKey(song)
                        val isChecked = selectedKeys[key] == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedKeys[key] = !isChecked }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { selectedKeys[key] = it }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isChecked) FontWeight.Medium else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (song.artist.isNotBlank()) {
                                    Text(
                                        text = song.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("queue_download_cancel_button")
                    ) {
                        Text(if (isArabic) "إلغاء" else "Cancel")
                    }
                    Button(
                        onClick = {
                            val chosen = songs.filter {
                                selectedKeys[com.example.player.UnifiedPlaybackQueue.stableKey(it)] == true
                            }
                            if (chosen.isNotEmpty()) {
                                onSaveAndPickFolder(chosen)
                            }
                        },
                        enabled = selectedCount > 0,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("queue_download_save_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "حفظ ($selectedCount)" else "Save ($selectedCount)")
                    }
                }
            }
        }
    }
}

@Composable
private fun MixPlaylistsDialog(playlists: List<Playlist>, library: List<AudioItem>, onDismiss: () -> Unit, onPlay: (List<AudioItem>, Boolean) -> Unit) {
    val isArabic by com.example.ui.locale.AppLanguageManager.isArabicFlow.collectAsState()
    val selected = remember { mutableStateMapOf<String, Boolean>() }
    var shuffle by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isArabic) "دمج قوائم التشغيل" else "Mix playlists") },
        text = {
            Column {
                Text(if (isArabic) "اختر قوائم التشغيل لدمجها في قائمة انتظار واحدة." else "Choose playlists to combine into one queue.", style = MaterialTheme.typography.bodySmall)
                playlists.forEach { p ->
                    Row(Modifier.fillMaxWidth().clickable { selected[p.id] = selected[p.id] != true }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(selected[p.id] == true, { selected[p.id] = it })
                        Text(p.name)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(shuffle, { shuffle = it })
                    Spacer(Modifier.width(7.dp))
                    Text(if (isArabic) "تشغيل عشوائي للقائمة المدمجة" else "Shuffle combined queue")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val songs = playlists.filter { selected[it.id] == true }.flatMap { p -> p.songIds.mapNotNull { id -> library.firstOrNull { it.id == id } } }.distinctBy { it.id }
                onPlay(songs, shuffle)
            }) { Text(if (isArabic) "تشغيل" else "Play") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isArabic) "إلغاء" else "Cancel") } }
    )
}

