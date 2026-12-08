package com.example.onlinemusic

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.QueueSheet
import com.example.model.AudioItem
import com.example.model.Playlist
import com.example.player.AudioPlayerController
import com.example.player.AudiusTrackCatalog
import com.example.player.UnifiedPlaybackQueue
import com.example.room.PlaylistRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OnlineMusicScreen(
    viewModel: OnlineMusicViewModel,
    playerController: AudioPlayerController,
    playlists: List<Playlist>,
    audioLibrary: SnapshotStateList<AudioItem>,
    playlistRepo: PlaylistRepository
) {
    val scope = rememberCoroutineScope()
    val isArabic by com.example.ui.locale.AppLanguageManager.isArabicFlow.collectAsState()
    var showQueue by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        // Unified Cultural & Language Filter Chips Bar (matching Linux Unified Online Music Page)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(UnifiedCulturalFilter.entries, key = { it.id }) { filter ->
                    FilterChip(
                        modifier = Modifier.testTag("cultural_chip_${filter.id}"),
                        selected = viewModel.activeCulturalFilter == filter && !viewModel.showFavoritesOnly,
                        onClick = { viewModel.selectCulturalFilter(filter) },
                        label = {
                            Text(
                                if (isArabic) filter.labelAr else filter.labelEn,
                                maxLines = 1
                            )
                        }
                    )
                }
                item(key = "fav_chip") {
                    FilterChip(
                        modifier = Modifier.testTag("online_favorites_chip"),
                        selected = viewModel.showFavoritesOnly,
                        onClick = { viewModel.toggleFavoritesFilter() },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Favorite,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                if (isArabic) "المفضلة (${viewModel.unifiedFavoriteIds.size})"
                                else "Favorites (${viewModel.unifiedFavoriteIds.size})",
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            IconButton(
                onClick = { viewModel.loadUnifiedFeedForCategory(viewModel.activeCulturalFilter, force = true) },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = if (isArabic) "تحديث" else "Refresh")
            }
            IconButton(
                onClick = { showQueue = true },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = if (isArabic) "قائمة التشغيل" else "Queue")
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            UnifiedOnlineCatalogScreen(
                viewModel = viewModel,
                playerController = playerController,
                scope = scope
            )
        }
    }

    if (showQueue) {
        QueueSheet(
            controller = playerController,
            playlists = playlists,
            library = audioLibrary,
            playlistRepo = playlistRepo,
            onDismiss = { showQueue = false },
            onSelect = { song ->
                playerController.play(song, null)
                showQueue = false
            }
        )
    }
}

@Composable
private fun UnifiedOnlineCatalogScreen(
    viewModel: OnlineMusicViewModel,
    playerController: AudioPlayerController,
    scope: CoroutineScope
) {
    val context = LocalContext.current
    val isArabic by com.example.ui.locale.AppLanguageManager.isArabicFlow.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var pendingDownload by remember { mutableStateOf<PendingOnlineDownload?>(null) }

    val saveDownloadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/mpeg")
    ) { uri: Uri? ->
        val pending = pendingDownload
        pendingDownload = null
        if (uri == null || pending == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                when (pending.source) {
                    "AUDIUS" -> viewModel.downloadAudiusTrack(pending.audioUrl, context.contentResolver, uri)
                    "HIBA" -> viewModel.downloadHibaTrack(pending.audioUrl, context.contentResolver, uri)
                    else -> viewModel.downloadTrack(pending.audioUrl, context.contentResolver, uri)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.attachAssistant(context.applicationContext)
        viewModel.loadHome()
    }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.length >= 2) {
            delay(350)
            viewModel.searchUnifiedOnlineMusic(trimmed)
        } else if (trimmed.isBlank()) {
            viewModel.clearUnifiedSearch()
        }
    }

    fun toAudioItemForQueue(item: UnifiedOnlineTrackItem, fallbackAlbum: String = "Unified Online Music"): AudioItem? {
        item.albumatyLink?.let { return UnifiedPlaybackQueue.albumatyLinkToAudioItem(it, fallbackAlbum) }
        item.audiusTrack?.let {
            AudiusTrackCatalog.register(it)
            return UnifiedPlaybackQueue.audiusTrackToAudioItem(it)
        }
        return null
    }

    fun playUnifiedItem(
        item: UnifiedOnlineTrackItem,
        collection: List<UnifiedOnlineTrackItem> = listOf(item),
        albumFallback: String = "Unified Online Music"
    ) {
        val same = playerController.currentSong?.id == item.id
        if (same) {
            playerController.togglePlayPause()
            return
        }

        // Direct Hiba resolution if selected track is from Hiba Classics
        val hibaLink = item.hibaLink
        if (hibaLink != null) {
            scope.launch {
                runCatching { viewModel.resolveHibaTrack(hibaLink) }.onSuccess { track ->
                    val audioUrl = track.streamUrl ?: return@onSuccess
                    val audioItem = AudioItem(
                        id = item.id,
                        title = item.title,
                        artist = item.artist,
                        album = "Oldies / ذكريات",
                        durationMs = 0L,
                        uri = Uri.parse(audioUrl)
                    )
                    playerController.play(audioItem, listOf(audioItem))
                }
            }
            return
        }

        val queueItems = collection.mapNotNull { toAudioItemForQueue(it, albumFallback) }
            .let { list ->
                val target = toAudioItemForQueue(item, albumFallback)
                if (target != null && list.none { it.id == target.id }) listOf(target) + list else list
            }
            .distinctBy { it.id }

        if (queueItems.isNotEmpty()) {
            val startIndex = queueItems.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
            playerController.playCollection(queueItems, startIndex)
        }
    }

    fun downloadUnifiedItem(item: UnifiedOnlineTrackItem) {
        scope.launch {
            when {
                item.albumatyLink != null -> {
                    runCatching { viewModel.resolveTrack(item.albumatyLink) }.onSuccess { track ->
                        val audio = track.downloadUrl ?: track.streamUrl ?: return@onSuccess
                        pendingDownload = PendingOnlineDownload(track.title, audio, "ALBUMATY")
                        saveDownloadLauncher.launch(suggestedFileName(track.title))
                    }
                }
                item.audiusTrack != null -> {
                    runCatching { viewModel.resolveAudiusTrack(item.audiusTrack) }.onSuccess { track ->
                        val audio = track.downloadUrl ?: track.streamUrl ?: return@onSuccess
                        pendingDownload = PendingOnlineDownload(track.title, audio, "AUDIUS")
                        saveDownloadLauncher.launch(suggestedFileName(track.title))
                    }
                }
                item.hibaLink != null -> {
                    runCatching { viewModel.resolveHibaTrack(item.hibaLink) }.onSuccess { track ->
                        val audio = track.downloadUrl ?: track.streamUrl ?: return@onSuccess
                        pendingDownload = PendingOnlineDownload(track.title, audio, "HIBA")
                        saveDownloadLauncher.launch(suggestedFileName(track.title))
                    }
                }
            }
        }
    }

    fun queueUnifiedItem(item: UnifiedOnlineTrackItem, albumFallback: String = "Unified Online Music") {
        toAudioItemForQueue(item, albumFallback)?.let { audioItem ->
            playerController.enqueueOnlineSong(audioItem)
            return
        }
        val hibaLink = item.hibaLink ?: return
        scope.launch {
            runCatching { viewModel.resolveHibaTrack(hibaLink) }.onSuccess { track ->
                val audioUrl = track.streamUrl ?: return@onSuccess
                playerController.enqueueOnlineSong(
                    AudioItem(
                        id = item.id,
                        title = item.title,
                        artist = item.artist,
                        album = albumFallback,
                        durationMs = 0L,
                        uri = Uri.parse(audioUrl)
                    )
                )
            }
        }
    }

    fun sendUnifiedToDeck(item: UnifiedOnlineTrackItem, deck: OnlineDeckTarget) {
        scope.launch {
            val resolved = when {
                item.albumatyLink != null -> runCatching { viewModel.resolveTrack(item.albumatyLink) }.getOrNull()
                item.audiusTrack != null -> runCatching { viewModel.resolveAudiusTrack(item.audiusTrack) }.getOrNull()
                item.hibaLink != null -> runCatching { viewModel.resolveHibaTrack(item.hibaLink) }.getOrNull()
                else -> null
            } ?: return@launch

            val audio = resolved.streamUrl ?: return@launch
            OnlineDjBridge.send(
                AudioItem(
                    item.id,
                    resolved.title,
                    resolved.artist.ifBlank { item.artist },
                    resolved.album ?: item.categoryBadge,
                    0L,
                    Uri.parse(audio)
                ),
                deck
            )
        }
    }

    fun activateAlbumatyLink(link: AlbumatyLink, collection: List<AlbumatyLink> = listOf(link)) {
        if (link.isSong()) {
            val unified = link.toUnifiedItem()
            playUnifiedItem(unified, collection.filter { it.isSong() }.map { it.toUnifiedItem() })
        } else {
            viewModel.openSection(link)
        }
    }

    viewModel.section?.let { section ->
        OnlineSectionScreen(
            section = section,
            isLoading = viewModel.isLoading,
            errorMessage = viewModel.errorMessage,
            onBack = viewModel::closeSection,
            onOpen = { link -> activateAlbumatyLink(link, section.content) },
            onPlay = { link ->
                playUnifiedItem(
                    link.toUnifiedItem(),
                    section.content.filter { it.isSong() }.map { it.toUnifiedItem() },
                    section.title.ifBlank { "Online Music" }
                )
            },
            onDownload = { link -> downloadUnifiedItem(link.toUnifiedItem()) },
            onQueue = { link -> queueUnifiedItem(link.toUnifiedItem(), section.title.ifBlank { "Online Music" }) },
            onDeck = { link, deck -> sendUnifiedToDeck(link.toUnifiedItem(), deck) },
            playerController = playerController
        )
        return
    }

    val normalized = query.trim()
    val isSearching = normalized.isNotBlank()

    // Combined Unified Search Results across Albumaty + Audius + Hiba Music
    val unifiedSearchSongs = remember(
        viewModel.albumatySearchResults,
        viewModel.audiusSearchResults,
        viewModel.hibaSearchResults
    ) {
        val albSongs = viewModel.albumatySearchResults.filter { it.isSong() }.map { it.toUnifiedItem() }
        val audSongs = viewModel.audiusSearchResults.map { it.toUnifiedItem() }
        val hibSongs = viewModel.hibaSearchResults.map { it.toUnifiedItem() }
        val merged = mutableListOf<UnifiedOnlineTrackItem>()
        val maxLen = maxOf(albSongs.size, audSongs.size, hibSongs.size)
        for (i in 0 until maxLen) {
            albSongs.getOrNull(i)?.let { merged += it }
            audSongs.getOrNull(i)?.let { merged += it }
            hibSongs.getOrNull(i)?.let { merged += it }
        }
        merged.distinctBy { it.id }
    }

    val searchAlbums = if (viewModel.albumatySearchResults.isNotEmpty()) {
        viewModel.albumatySearchResults.filter { it.isAlbum() }
    } else emptyList()
    val searchArtists = if (viewModel.albumatySearchResults.isNotEmpty()) {
        viewModel.albumatySearchResults.filter { it.isArtist() }
    } else emptyList()

    val displayedHomeFeed = remember(
        viewModel.unifiedContinuousFeed,
        viewModel.home.songs,
        viewModel.unifiedFavoriteIds,
        viewModel.showFavoritesOnly,
        normalized
    ) {
        val base = if (viewModel.unifiedContinuousFeed.isNotEmpty()) {
            viewModel.unifiedContinuousFeed
        } else {
            viewModel.home.songs.map { it.toUnifiedItem() }
        }
        val favFiltered = if (viewModel.showFavoritesOnly) {
            base.filter { it.id in viewModel.unifiedFavoriteIds }
        } else base

        if (normalized.isBlank()) favFiltered
        else favFiltered.filter {
            it.title.contains(normalized, true) ||
                it.artist.contains(normalized, true) ||
                it.categoryBadge.contains(normalized, true)
        }
    }

    val localAlbums = viewModel.home.albums.filter { normalized.isBlank() || it.title.contains(normalized, true) }
    val localArtists = viewModel.home.artists.filter { normalized.isBlank() || it.title.contains(normalized, true) }

    Column(Modifier.fillMaxSize()) {
        // Compact Unified Search + Smart AI Mood Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).testTag("ai_prompt_input"),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = if (isArabic) "بحث" else "Search") },
                trailingIcon = if (query.isNotBlank()) {
                    {
                        IconButton(onClick = {
                            query = ""
                            viewModel.clearUnifiedSearch()
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = if (isArabic) "مسح" else "Clear")
                        }
                    }
                } else null,
                placeholder = {
                    Text(
                        if (isArabic) "ابحث في كل المصادر (عربي، أجنبي، كلاسيك، سوداني، أفرو) أو اطلب مود..."
                        else "Search all sources (Arabic, English, Classics, Sudanese, Afro) or ask AI mood...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    val trimmed = query.trim()
                    if (trimmed.isNotBlank()) {
                        viewModel.askMusicAssistant(trimmed)
                    }
                })
            )
            FilledTonalIconButton(
                onClick = {
                    val trimmed = query.trim()
                    if (trimmed.isNotBlank() && !viewModel.isBuildingMoodPlaylist) {
                        viewModel.askMusicAssistant(trimmed)
                    }
                },
                enabled = query.isNotBlank() && !viewModel.isBuildingMoodPlaylist,
                modifier = Modifier.size(48.dp).testTag("ai_generate_button")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = if (isArabic) "اختيار ذكي" else "Smart AI Pick")
            }
        }

        // Quick-Selection Mood & Category Chips Bar (Matched with Linux Unified Online Music Page)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (viewModel.moodPlaylist.isNotEmpty() || viewModel.unifiedMoodItems.isNotEmpty() || viewModel.moodPlaylistError != null) {
                item(key = "clear_mood") {
                    AssistChip(
                        onClick = { viewModel.clearMoodPlaylist() },
                        label = { Text(if (isArabic) "✕ إغلاق القائمة" else "✕ Close Mix") }
                    )
                }
            }
            items(MoodCategory.entries, key = { it.id }) { category ->
                FilterChip(
                    modifier = Modifier.testTag("mood_chip_${category.id}"),
                    selected = viewModel.moodPlaylistTitle == category.title &&
                        (viewModel.moodPlaylist.isNotEmpty() || viewModel.unifiedMoodItems.isNotEmpty()),
                    onClick = { viewModel.buildMoodPlaylist(category, refresh = true) },
                    label = { Text(category.title, maxLines = 1) }
                )
            }
        }

        if (viewModel.isBuildingMoodPlaylist || viewModel.isSearchingAlbumaty) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
        }

        viewModel.moodPlaylistError?.let { errMsg ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errMsg,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(
                        onClick = { viewModel.retryLastMoodPlaylist() },
                        modifier = Modifier.testTag("mood_retry_button")
                    ) {
                        Text(if (isArabic) "إعادة المحاولة" else "Retry")
                    }
                }
            }
        }

        // Active Unified Mood List (combines Albumaty, Audius, and Hiba results)
        val activeMoodItems = remember(viewModel.unifiedMoodItems, viewModel.moodPlaylist, viewModel.moodPlaylistTitle) {
            if (viewModel.unifiedMoodItems.isNotEmpty()) {
                viewModel.unifiedMoodItems
            } else {
                viewModel.moodPlaylist.map { it.toUnifiedItem(viewModel.moodPlaylistTitle.ifBlank { "Mood Mix" }) }
            }
        }

        if (viewModel.isLoading && displayedHomeFeed.isEmpty() && activeMoodItems.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (activeMoodItems.isNotEmpty()) {
                    val moodMixName = viewModel.moodPlaylistTitle.ifBlank { "Mood Mix" }
                    item(key = "mood_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$moodMixName (${activeMoodItems.size})",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = {
                                    val matchingCat = MoodCategory.entries.firstOrNull { it.title == viewModel.moodPlaylistTitle }
                                    if (matchingCat != null) {
                                        viewModel.buildMoodPlaylist(matchingCat, refresh = true)
                                    } else if (viewModel.moodPlaylistTitle.isNotBlank()) {
                                        viewModel.askMusicAssistant(viewModel.moodPlaylistTitle, refresh = true)
                                    }
                                },
                                enabled = !viewModel.isBuildingMoodPlaylist,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(if (isArabic) "تحديث" else "Refresh")
                            }
                            FilledTonalButton(
                                onClick = {
                                    activeMoodItems.forEach { item ->
                                        queueUnifiedItem(item, moodMixName)
                                    }
                                },
                                enabled = !viewModel.isBuildingMoodPlaylist,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                            ) {
                                Text(if (isArabic) "إضافة الكل" else "Queue All")
                            }
                        }
                    }

                    items(activeMoodItems, key = { "mood_${it.id}" }) { item ->
                        UnifiedOnlineSongCard(
                            item = item,
                            isFavorite = item.id in viewModel.unifiedFavoriteIds,
                            onToggleFavorite = { viewModel.toggleFavoriteOnlineTrack(item.id) },
                            onPlay = { playUnifiedItem(it, activeMoodItems, moodMixName) },
                            onDownload = ::downloadUnifiedItem,
                            onQueue = { queueUnifiedItem(it, moodMixName) },
                            onDeck = ::sendUnifiedToDeck,
                            playerController = playerController
                        )
                    }
                } else if (isSearching && unifiedSearchSongs.isNotEmpty()) {
                    items(unifiedSearchSongs, key = { "s_song_${it.id}" }) { item ->
                        UnifiedOnlineSongCard(
                            item = item,
                            isFavorite = item.id in viewModel.unifiedFavoriteIds,
                            onToggleFavorite = { viewModel.toggleFavoriteOnlineTrack(item.id) },
                            onPlay = { playUnifiedItem(it, unifiedSearchSongs) },
                            onDownload = ::downloadUnifiedItem,
                            onQueue = { queueUnifiedItem(it) },
                            onDeck = ::sendUnifiedToDeck,
                            playerController = playerController
                        )
                    }
                    if (searchAlbums.isNotEmpty()) {
                        item(key = "s_albums_hdr") { SectionHeader(if (isArabic) "الألبومات" else "Albums") }
                        items(searchAlbums, key = { "s_album_${it.url}" }) { link ->
                            SectionLinkCard(link) { activateAlbumatyLink(it, searchAlbums) }
                        }
                    }
                    if (searchArtists.isNotEmpty()) {
                        item(key = "s_artists_hdr") { SectionHeader(if (isArabic) "الفنانون" else "Artists") }
                        items(searchArtists, key = { "s_artist_${it.url}" }) { link ->
                            SectionLinkCard(link) { activateAlbumatyLink(it, searchArtists) }
                        }
                    }
                } else {
                    // Default Continuous Mixed Home Browse across Arabic, English, Classics/Oldies, Sudanese, and Afro
                    if (viewModel.home.categories.isNotEmpty()) {
                        item(key = "home_cats") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(viewModel.home.categories, key = { it.url }) { link ->
                                    Card(Modifier.clickable { activateAlbumatyLink(link) }) {
                                        Text(
                                            link.title,
                                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            maxLines = 1,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (displayedHomeFeed.isNotEmpty()) {
                        items(displayedHomeFeed, key = { "h_song_${it.id}" }) { item ->
                            UnifiedOnlineSongCard(
                                item = item,
                                isFavorite = item.id in viewModel.unifiedFavoriteIds,
                                onToggleFavorite = { viewModel.toggleFavoriteOnlineTrack(item.id) },
                                onPlay = { playUnifiedItem(it, displayedHomeFeed, viewModel.activeCulturalFilter.badgeTitle) },
                                onDownload = ::downloadUnifiedItem,
                                onQueue = { queueUnifiedItem(it, viewModel.activeCulturalFilter.badgeTitle) },
                                onDeck = ::sendUnifiedToDeck,
                                playerController = playerController
                            )
                        }
                    }
                    if (localAlbums.isNotEmpty()) {
                        item(key = "h_albums_hdr") { SectionHeader(if (isArabic) "ألبومات جديدة" else "New Albums") }
                        items(localAlbums.take(20), key = { "h_album_${it.url}" }) { link ->
                            SectionLinkCard(link) { activateAlbumatyLink(it, localAlbums) }
                        }
                    }
                    if (localArtists.isNotEmpty()) {
                        item(key = "h_artists_hdr") { SectionHeader(if (isArabic) "فنانون" else "Artists") }
                        items(localArtists.take(24), key = { "h_artist_${it.url}" }) { link ->
                            SectionLinkCard(link) { activateAlbumatyLink(it, localArtists) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedOnlineSongCard(
    item: UnifiedOnlineTrackItem,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onPlay: (UnifiedOnlineTrackItem) -> Unit,
    onDownload: (UnifiedOnlineTrackItem) -> Unit,
    onQueue: (UnifiedOnlineTrackItem) -> Unit,
    onDeck: (UnifiedOnlineTrackItem, OnlineDeckTarget) -> Unit,
    playerController: AudioPlayerController
) {
    val active = playerController.currentSong?.id == item.id
    val playing = active && playerController.isPlaying

    com.example.ui.components.DjSurfaceCard(
        modifier = Modifier.fillMaxWidth().clickable { onPlay(item) },
        tonal = active
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                        else MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.MusicNote,
                    null,
                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "${item.artist} • ${item.categoryBadge}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            FilledTonalIconButton(
                onClick = { onPlay(item) },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (playing) "Pause" else "Play",
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = { onQueue(item) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "Add to Playlist", modifier = Modifier.size(20.dp))
            }
            OnlineDeckButton { onDeck(item, it) }
            IconButton(onClick = { onDownload(item) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Download, "Download", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
    )
}

@Composable
private fun OnlineSectionScreen(
    section: AlbumatySection,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onOpen: (AlbumatyLink) -> Unit,
    onPlay: (AlbumatyLink) -> Unit,
    onDownload: (AlbumatyLink) -> Unit,
    onQueue: (AlbumatyLink) -> Unit,
    onDeck: (AlbumatyLink, OnlineDeckTarget) -> Unit,
    playerController: AudioPlayerController
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
            }
            Text(
                section.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isLoading) CircularProgressIndicator(Modifier.size(20.dp))
        }
        val content = section.content
        when {
            content.isEmpty() && isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            content.isEmpty() && errorMessage != null -> Box(
                Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(errorMessage, color = MaterialTheme.colorScheme.error)
            }
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(content, key = { it.url }) { link ->
                    if (link.isSong()) {
                        val unified = link.toUnifiedItem()
                        UnifiedOnlineSongCard(
                            item = unified,
                            isFavorite = false,
                            onToggleFavorite = {},
                            onPlay = { onPlay(link) },
                            onDownload = { onDownload(link) },
                            onQueue = { onQueue(link) },
                            onDeck = { _, deck -> onDeck(link, deck) },
                            playerController = playerController
                        )
                    } else {
                        SectionLinkCard(link, onOpen)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLinkCard(link: AlbumatyLink, onOpen: (AlbumatyLink) -> Unit) {
    val isArabic by com.example.ui.locale.AppLanguageManager.isArabicFlow.collectAsState()
    com.example.ui.components.DjSurfaceCard(Modifier.fillMaxWidth().clickable { onOpen(link) }) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Folder,
                    null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.size(10.dp))
            Text(
                link.title,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = { onOpen(link) }) {
                Text(if (isArabic) "فتح" else "Open", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun AlbumatyLink.isSong(): Boolean = runCatching {
    java.net.URI(url).path.orEmpty().trim('/').lowercase().split('/').any { it == "song" || it.startsWith("song") }
}.getOrDefault(false)

private fun AlbumatyLink.isAlbum(): Boolean = runCatching {
    java.net.URI(url).path.orEmpty().trim('/').lowercase().split('/').any { it == "album" || it.startsWith("album") }
}.getOrDefault(false)

private fun AlbumatyLink.isArtist(): Boolean = runCatching {
    java.net.URI(url).path.orEmpty().trim('/').lowercase().split('/').any {
        it == "singer" || it == "artist" || it.startsWith("singer") || it.startsWith("artist")
    }
}.getOrDefault(false)

enum class OnlineDeckTarget { A, B }

@Composable
private fun OnlineDeckButton(onSelected: (OnlineDeckTarget) -> Unit) {
    val isArabic by com.example.ui.locale.AppLanguageManager.isArabicFlow.collectAsState()
    var showPicker by remember { mutableStateOf(false) }
    IconButton(onClick = { showPicker = true }) {
        Icon(Icons.Filled.Headset, if (isArabic) "إرسال إلى DJ Deck" else "Send to DJ Deck")
    }
    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text(if (isArabic) "إرسال الأغنية إلى أي Deck؟" else "Send song to which Deck?") },
            text = { Text(if (isArabic) "اختر Deck A أو Deck B" else "Select A or B") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        showPicker = false
                        onSelected(OnlineDeckTarget.A)
                    }) { Text("Deck A") }
                    TextButton(onClick = {
                        showPicker = false
                        onSelected(OnlineDeckTarget.B)
                    }) { Text("Deck B") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(if (isArabic) "إلغاء" else "Cancel") }
            }
        )
    }
}

private data class PendingOnlineDownload(
    val title: String,
    val audioUrl: String,
    val source: String = "ALBUMATY"
)

private fun suggestedFileName(title: String): String {
    val safe = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "online_music" }
    return if (safe.lowercase().endsWith(".mp3")) safe else "$safe.mp3"
}
