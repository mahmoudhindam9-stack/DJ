package com.example.onlinemusic

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal data class UnifiedOnlineTrackItem(
    val id: String,
    val title: String,
    val artist: String,
    val categoryBadge: String,
    val sourceBadge: String, // "ALBUMATY", "AUDIUS", "HIBA"
    val albumatyLink: AlbumatyLink? = null,
    val audiusTrack: AudiusTrack? = null,
    val hibaLink: HibaTrackLink? = null
)

class OnlineMusicViewModel(
    private val repository: OnlineMusicRepository,
    private val audiusRepository: AudiusMusicRepository = AudiusMusicRepository()
) : ViewModel() {
    companion object {
        private const val TAG = "OnlineMusicViewModel"
    }

    private val hibaRepository = HibaMusicRepository()

    var home by mutableStateOf(AlbumatyHomeData())
        private set
    var section by mutableStateOf<AlbumatySection?>(null)
        private set
    var audiusHome by mutableStateOf(AudiusHomeData())
        private set
    var audiusSearchResults by mutableStateOf<List<AudiusTrack>>(emptyList())
        private set
    var audiusArtistDetail by mutableStateOf<AudiusArtistDetail?>(null)
        private set
    var audiusGenreDetail by mutableStateOf<Pair<String, List<AudiusTrack>>?>(null)
        private set
    internal var hibaHomeTracks by mutableStateOf<List<HibaTrackLink>>(emptyList())
        private set
    internal var hibaSearchResults by mutableStateOf<List<HibaTrackLink>>(emptyList())
        private set

    var activeCulturalFilter by mutableStateOf(UnifiedCulturalFilter.ALL_MIXED)
        private set
    internal var unifiedContinuousFeed by mutableStateOf<List<UnifiedOnlineTrackItem>>(emptyList())
        private set
    var unifiedFavoriteIds by mutableStateOf<Set<String>>(emptySet())
        private set
    var showFavoritesOnly by mutableStateOf(false)
        private set

    var isLoading by mutableStateOf(false)
        private set
    var isSearchingAlbumaty by mutableStateOf(false)
        private set
    var albumatySearchResults by mutableStateOf<List<AlbumatyLink>>(emptyList())
        private set
    var isResolvingTrack by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    private val resolvedTracks = mutableMapOf<String, OnlineMusicTrack>()
    var moodPlaylist by mutableStateOf<List<AlbumatyLink>>(emptyList())
        private set
    internal var unifiedMoodItems by mutableStateOf<List<UnifiedOnlineTrackItem>>(emptyList())
        private set
    var moodPlaylistTitle by mutableStateOf("")
        private set
    var isBuildingMoodPlaylist by mutableStateOf(false)
        private set
    var moodPlaylistMessage by mutableStateOf<String?>(null)
        private set
    var moodPlaylistError by mutableStateOf<String?>(null)
        private set
    private val moodSeenUrls = mutableMapOf<String, MutableSet<String>>()
    private val playlistCache = linkedMapOf<String, List<AlbumatyLink>>()
    private val recentTrackSignatures = ArrayDeque<String>()
    private var lastMoodRequest: Pair<MoodCategory?, String>? = null
    private var localAssistant: LocalMusicAssistant? = null

    var isAssistantReady by mutableStateOf(true)
        private set
    var isAssistantLoading by mutableStateOf(false)
        private set
    var isAssistantDownloading by mutableStateOf(false)
        private set
    var assistantDownloadProgress by mutableStateOf(1f)
        private set
    var assistantStatusMessage by mutableStateOf<String?>(null)
        private set

    fun attachAssistant(context: Context) {
        if (localAssistant == null) {
            localAssistant = LocalMusicAssistant(context.applicationContext)
        }
        isAssistantReady = true
        isAssistantLoading = false
        isAssistantDownloading = false
        assistantDownloadProgress = 1f
        assistantStatusMessage = null
    }

    fun downloadAssistantModel(context: Context) {
        attachAssistant(context)
    }

    fun toggleFavoriteOnlineTrack(id: String) {
        unifiedFavoriteIds = if (id in unifiedFavoriteIds) {
            unifiedFavoriteIds - id
        } else {
            unifiedFavoriteIds + id
        }
    }

    fun toggleFavoritesFilter() {
        showFavoritesOnly = !showFavoritesOnly
    }

    fun selectCulturalFilter(filter: UnifiedCulturalFilter, refresh: Boolean = false) {
        if (activeCulturalFilter == filter && !refresh && unifiedContinuousFeed.isNotEmpty()) return
        activeCulturalFilter = filter
        showFavoritesOnly = false
        loadUnifiedFeedForCategory(filter, force = refresh)
    }

    fun loadUnifiedFeedForCategory(
        filter: UnifiedCulturalFilter = activeCulturalFilter,
        force: Boolean = false
    ) {
        viewModelScope.launch {
            isLoading = true
            errorMessage = null
            runCatching {
                coroutineScope {
                    val albumatyDef = async {
                        if (filter.albumatyQueries.isEmpty() && filter == UnifiedCulturalFilter.ENGLISH) {
                            emptyList()
                        } else if (filter == UnifiedCulturalFilter.ALL_MIXED || filter == UnifiedCulturalFilter.ARABIC) {
                            val h = if (!force && home.songs.isNotEmpty()) home else runCatching { repository.getHome().also { home = it } }.getOrDefault(AlbumatyHomeData())
                            val queried = filter.albumatyQueries.take(2).flatMap { q ->
                                runCatching { repository.searchRemoteOnly(q) }.getOrDefault(emptyList())
                            }
                            (queried + h.songs).filter { it.isMoodSongLink() }.distinctBy { it.url }.take(35)
                        } else {
                            filter.albumatyQueries.take(3).flatMap { q ->
                                runCatching { repository.searchRemoteOnly(q) }.getOrDefault(emptyList())
                            }.filter { it.isMoodSongLink() }.distinctBy { it.url }.take(30)
                        }
                    }

                    val audiusDef = async {
                        if (filter.audiusQueries.isEmpty()) {
                            emptyList()
                        } else if (filter == UnifiedCulturalFilter.ALL_MIXED || filter == UnifiedCulturalFilter.ENGLISH) {
                            val ah = if (!force && audiusHome.trending.isNotEmpty()) audiusHome else runCatching { audiusRepository.getHome().also { audiusHome = it } }.getOrDefault(AudiusHomeData())
                            val queried = filter.audiusQueries.take(2).flatMap { q ->
                                runCatching { audiusRepository.search(q) }.getOrDefault(emptyList())
                            }
                            (queried + ah.trending + ah.latest).distinctBy { it.id }.take(35)
                        } else {
                            filter.audiusQueries.take(3).flatMap { q ->
                                runCatching { audiusRepository.search(q) }.getOrDefault(emptyList())
                            }.distinctBy { it.id }.take(35)
                        }
                    }

                    val hibaDef = async {
                        if (filter.hibaQueries.isEmpty()) {
                            emptyList()
                        } else {
                            val hh = if (!force && hibaHomeTracks.isNotEmpty()) hibaHomeTracks else runCatching { hibaRepository.home().also { hibaHomeTracks = it } }.getOrDefault(emptyList())
                            val queried = filter.hibaQueries.take(2).flatMap { q ->
                                runCatching { hibaRepository.search(q) }.getOrDefault(emptyList())
                            }
                            (queried + hh).distinctBy { it.url }.take(25)
                        }
                    }

                    val albumatySongs = albumatyDef.await().map { it.toUnifiedItem(filter.badgeTitle) }
                    val audiusSongs = audiusDef.await().map { it.toUnifiedItem(filter.badgeTitle) }
                    val hibaSongs = hibaDef.await().map { it.toUnifiedItem() }

                    interleaveUnifiedItems(listOf(albumatySongs, audiusSongs, hibaSongs))
                }
            }.onSuccess { merged ->
                unifiedContinuousFeed = merged
            }.onFailure { err ->
                errorMessage = err.message ?: "Failed to load unified online music"
            }
            isLoading = false
        }
    }

    fun searchUnifiedOnlineMusic(query: String) {
        val q = query.trim()
        if (q.isBlank()) {
            clearUnifiedSearch()
            return
        }
        viewModelScope.launch {
            isSearchingAlbumaty = true
            errorMessage = null
            coroutineScope {
                val albDef = async { runCatching { repository.search(q) }.getOrDefault(emptyList()) }
                val audDef = async { runCatching { audiusRepository.search(q) }.getOrDefault(emptyList()) }
                val hibDef = async { runCatching { hibaRepository.search(q) }.getOrDefault(emptyList()) }

                albumatySearchResults = albDef.await()
                audiusSearchResults = audDef.await()
                hibaSearchResults = hibDef.await()
            }
            isSearchingAlbumaty = false
        }
    }

    fun clearUnifiedSearch() {
        albumatySearchResults = emptyList()
        audiusSearchResults = emptyList()
        hibaSearchResults = emptyList()
        isSearchingAlbumaty = false
    }

    fun clearMoodPlaylist() {
        moodPlaylist = emptyList()
        unifiedMoodItems = emptyList()
        moodPlaylistTitle = ""
        moodPlaylistMessage = null
        moodPlaylistError = null
    }

    fun retryLastMoodPlaylist() {
        val (category, prompt) = lastMoodRequest ?: return
        if (category != null) {
            buildMoodPlaylist(category, refresh = true)
        } else if (prompt.isNotBlank()) {
            askMusicAssistant(prompt, refresh = true)
        }
    }

    fun loadHome(force: Boolean = false) {
        loadUnifiedFeedForCategory(activeCulturalFilter, force = force)
    }

    fun searchAlbumaty(query: String) {
        searchUnifiedOnlineMusic(query)
    }

    fun buildMoodPlaylist(category: MoodCategory, refresh: Boolean = false) {
        if (isBuildingMoodPlaylist) return
        val genRequest = PlaylistGenerationRequest(
            categoryId = category.id,
            prompt = category.title,
            source = "unified",
            playlistSize = 55,
            diversify = true
        )
        lastMoodRequest = category to category.title

        if (!refresh) {
            val cached = playlistCache[genRequest.cacheKey]
            if (!cached.isNullOrEmpty()) {
                moodPlaylistTitle = category.title
                moodPlaylist = cached
                unifiedMoodItems = cached.map { it.toUnifiedItem(category.title) }
                moodPlaylistError = null
                moodPlaylistMessage = null
                return
            }
        }

        viewModelScope.launch {
            isBuildingMoodPlaylist = true
            moodPlaylistTitle = category.title
            moodPlaylistMessage = null
            moodPlaylistError = null
            if (refresh) {
                moodPlaylist = emptyList()
                unifiedMoodItems = emptyList()
            }
            val seen = moodSeenUrls.getOrPut(category.id) { mutableSetOf() }
            val assistant = localAssistant ?: LocalMusicAssistant(null)
            try {
                val queries = assistant.createSearchQueries(category.title, category.searchTerms)
                    .ifEmpty { category.searchTerms.shuffled().take(8) }

                val (albumatyTracks, audiusTracks, hibaTracks) = coroutineScope {
                    val albDef = async {
                        val candidates = collectMoodCandidates(
                            queries = queries,
                            seen = seen,
                            categoryFilter = category
                        )
                        val recentSet = recentTrackSignatures.toSet()
                        assistant.rankTracks(
                            request = category.title,
                            candidates = candidates,
                            category = category,
                            recentTrackSignatures = recentSet,
                            diversify = genRequest.diversify
                        ).take(genRequest.playlistSize)
                    }
                    val audDef = async {
                        val terms = category.audiusSearchTerms.ifEmpty { listOf(category.id) }
                        terms.take(2).flatMap { term ->
                            runCatching { audiusRepository.search(term) }.getOrDefault(emptyList())
                        }.distinctBy { it.id }.take(18)
                    }
                    val hibDef = async {
                        category.hibaSearchTerms.take(2).flatMap { term ->
                            runCatching { hibaRepository.search(term) }.getOrDefault(emptyList())
                        }.distinctBy { it.url }.take(14)
                    }
                    Triple(albDef.await(), audDef.await(), hibDef.await())
                }

                val combinedUnified = interleaveUnifiedItems(
                    listOf(
                        albumatyTracks.map { it.toUnifiedItem(category.title) },
                        audiusTracks.map { it.toUnifiedItem(category.title) },
                        hibaTracks.map { it.toUnifiedItem() }
                    )
                )

                if (albumatyTracks.isEmpty() && combinedUnified.isEmpty()) {
                    moodPlaylist = emptyList()
                    unifiedMoodItems = emptyList()
                    moodPlaylistError = "لم يتم العثور على أغاني مطابقة لـ ${category.title}"
                } else {
                    moodPlaylist = albumatyTracks
                    unifiedMoodItems = combinedUnified
                    moodPlaylistError = null
                    seen.addAll(albumatyTracks.map { it.url })
                    recordRecentSignatures(albumatyTracks)
                    if (albumatyTracks.isNotEmpty()) {
                        cachePlaylist(genRequest.cacheKey, albumatyTracks)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to build mood playlist", e)
                moodPlaylist = emptyList()
                unifiedMoodItems = emptyList()
                moodPlaylistError = e.message?.takeIf { it.isNotBlank() }
                    ?: "تعذر إنشاء القائمة الذكية، تأكد من الاتصال"
            } finally {
                isBuildingMoodPlaylist = false
            }
        }
    }

    fun askMusicAssistant(request: String, refresh: Boolean = false) {
        val prompt = request.trim()
        if (prompt.isBlank() || isBuildingMoodPlaylist) return
        val genRequest = PlaylistGenerationRequest(
            categoryId = null,
            prompt = prompt,
            source = "unified",
            playlistSize = 50,
            diversify = true
        )
        lastMoodRequest = null to prompt

        if (!refresh) {
            val cached = playlistCache[genRequest.cacheKey]
            if (!cached.isNullOrEmpty()) {
                moodPlaylistTitle = prompt
                moodPlaylist = cached
                unifiedMoodItems = cached.map { it.toUnifiedItem(prompt) }
                moodPlaylistError = null
                moodPlaylistMessage = null
                return
            }
        }

        val assistant = localAssistant ?: LocalMusicAssistant(null)
        viewModelScope.launch {
            isBuildingMoodPlaylist = true
            moodPlaylistTitle = prompt
            moodPlaylist = emptyList()
            unifiedMoodItems = emptyList()
            moodPlaylistMessage = null
            moodPlaylistError = null
            val seen = moodSeenUrls.getOrPut("custom:$prompt") { mutableSetOf() }
            try {
                val queries = assistant.createSearchQueries(prompt, emptyList())
                    .ifEmpty { listOf(prompt) }

                val (albumatyTracks, audiusTracks, hibaTracks) = coroutineScope {
                    val albDef = async {
                        val candidates = collectMoodCandidates(queries, seen, null)
                        val recentSet = recentTrackSignatures.toSet()
                        assistant.rankTracks(
                            request = prompt,
                            candidates = candidates,
                            category = null,
                            recentTrackSignatures = recentSet,
                            diversify = genRequest.diversify
                        ).take(genRequest.playlistSize)
                    }
                    val audDef = async {
                        runCatching { audiusRepository.search(prompt) }.getOrDefault(emptyList()).take(16)
                    }
                    val hibDef = async {
                        runCatching { hibaRepository.search(prompt) }.getOrDefault(emptyList()).take(12)
                    }
                    Triple(albDef.await(), audDef.await(), hibDef.await())
                }

                val combinedUnified = interleaveUnifiedItems(
                    listOf(
                        albumatyTracks.map { it.toUnifiedItem(prompt) },
                        audiusTracks.map { it.toUnifiedItem(prompt) },
                        hibaTracks.map { it.toUnifiedItem() }
                    )
                )

                if (albumatyTracks.isEmpty() && combinedUnified.isEmpty()) {
                    moodPlaylist = emptyList()
                    unifiedMoodItems = emptyList()
                    moodPlaylistError = "لم يتم العثور على أغاني مطابقة للطلب"
                } else {
                    moodPlaylist = albumatyTracks
                    unifiedMoodItems = combinedUnified
                    moodPlaylistError = null
                    seen.addAll(albumatyTracks.map { it.url })
                    recordRecentSignatures(albumatyTracks)
                    if (albumatyTracks.isNotEmpty()) {
                        cachePlaylist(genRequest.cacheKey, albumatyTracks)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Music assistant request failed", e)
                moodPlaylist = emptyList()
                unifiedMoodItems = emptyList()
                moodPlaylistError = e.message?.takeIf { it.isNotBlank() }
                    ?: "تعذر إنشاء القائمة الذكية، حاول مرة أخرى"
            } finally {
                isBuildingMoodPlaylist = false
            }
        }
    }

    private fun interleaveUnifiedItems(lists: List<List<UnifiedOnlineTrackItem>>): List<UnifiedOnlineTrackItem> {
        val result = mutableListOf<UnifiedOnlineTrackItem>()
        val seenIds = mutableSetOf<String>()
        val maxLen = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in lists) {
                val item = list.getOrNull(i) ?: continue
                if (seenIds.add(item.id)) {
                    result += item
                }
            }
            if (result.size >= 90) break
        }
        return result
    }

    private fun cachePlaylist(key: String, tracks: List<AlbumatyLink>) {
        playlistCache[key] = tracks
        while (playlistCache.size > 24) {
            val oldest = playlistCache.keys.firstOrNull() ?: break
            playlistCache.remove(oldest)
        }
    }

    private fun recordRecentSignatures(tracks: List<AlbumatyLink>) {
        tracks.forEach { link ->
            val sig = LocalMusicAssistant.normalizeTrackSignature(link)
            if (sig.isNotBlank()) {
                recentTrackSignatures.addLast(sig)
                while (recentTrackSignatures.size > 180) {
                    recentTrackSignatures.removeFirst()
                }
            }
        }
    }

    private suspend fun collectMoodCandidates(
        queries: List<String>,
        seen: MutableSet<String>,
        categoryFilter: MoodCategory?
    ): List<AlbumatyLink> = coroutineScope {
        val distinctQueries = queries.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(10)
        var firstError: Throwable? = null
        var successfulQueries = 0

        val parallelLists = distinctQueries.map { term ->
            async {
                runCatching { repository.searchRemoteOnly(term) }
                    .onSuccess { successfulQueries++ }
                    .onFailure { err -> if (firstError == null) firstError = err }
                    .getOrDefault(emptyList())
            }
        }.awaitAll()

        val unseenSongs = linkedMapOf<String, AlbumatyLink>()
        val allFoundSongs = linkedMapOf<String, AlbumatyLink>()
        val artistLinks = mutableListOf<AlbumatyLink>()

        if (categoryFilter?.id == "new" || categoryFilter?.id == "trending") {
            val homeSongs = if (home.songs.isNotEmpty()) {
                home.songs
            } else {
                runCatching { repository.getHome().also { home = it }.songs }.getOrDefault(emptyList())
            }
            for (song in homeSongs.shuffled()) {
                if (song.isMoodSongLink() && categoryFilter.isAllowed(song.title)) {
                    allFoundSongs.putIfAbsent(song.url, song)
                    if (song.url !in seen) {
                        unseenSongs.putIfAbsent(song.url, song)
                    }
                }
            }
        }

        val maxLen = parallelLists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in parallelLists) {
                val item = list.getOrNull(i) ?: continue
                if (item.isMoodSongLink()) {
                    if (categoryFilter == null || categoryFilter.isAllowed(item.title)) {
                        allFoundSongs.putIfAbsent(item.url, item)
                        if (item.url !in seen) {
                            unseenSongs.putIfAbsent(item.url, item)
                        }
                    }
                } else if (item.isMoodArtistOrAlbumLink() && artistLinks.size < 8) {
                    if (artistLinks.none { it.url == item.url }) {
                        artistLinks.add(item)
                    }
                }
            }
            if (unseenSongs.size >= 110) break
        }

        if (unseenSongs.size < 30 && artistLinks.isNotEmpty()) {
            val sectionLists = artistLinks.take(5).map { link ->
                async {
                    runCatching { repository.getSection(link).content }.getOrDefault(emptyList())
                }
            }.awaitAll()
            val maxSecLen = sectionLists.maxOfOrNull { it.size } ?: 0
            for (i in 0 until maxSecLen) {
                for (list in sectionLists) {
                    val item = list.getOrNull(i) ?: continue
                    if (item.isMoodSongLink() && (categoryFilter == null || categoryFilter.isAllowed(item.title))) {
                        allFoundSongs.putIfAbsent(item.url, item)
                        if (item.url !in seen) {
                            unseenSongs.putIfAbsent(item.url, item)
                        }
                    }
                }
            }
        }

        if (unseenSongs.size >= 6) {
            return@coroutineScope unseenSongs.values.take(100)
        }

        if (allFoundSongs.isNotEmpty()) {
            seen.clear()
            return@coroutineScope allFoundSongs.values.take(100)
        }

        if (successfulQueries == 0 && firstError != null) {
            throw firstError!!
        }
        emptyList()
    }

    override fun onCleared() {
        localAssistant?.close()
        localAssistant = null
        super.onCleared()
    }

    fun clearAlbumatySearch() {
        clearUnifiedSearch()
    }

    fun loadAudiusHome(force: Boolean = false) {
        if (isLoading) return
        if (!force && (audiusHome.trending.isNotEmpty() || audiusHome.artists.isNotEmpty())) return
        viewModelScope.launch {
            isLoading = true
            errorMessage = null
            runCatching { audiusRepository.getHome() }
                .onSuccess { audiusHome = it }
                .onFailure { errorMessage = it.message ?: "Failed to load online music" }
            isLoading = false
        }
    }

    fun searchAudius(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            isLoading = true
            errorMessage = null
            runCatching { audiusRepository.search(query) }
                .onSuccess { audiusSearchResults = it }
                .onFailure { errorMessage = it.message ?: "Search failed" }
            isLoading = false
        }
    }

    fun clearAudiusSearch() {
        audiusSearchResults = emptyList()
        errorMessage = null
    }

    fun openSection(link: AlbumatyLink) {
        section = AlbumatySection(link.title, link.url)
        isLoading = true
        errorMessage = null
        viewModelScope.launch {
            runCatching { repository.getSection(link) }
                .onSuccess { loaded ->
                    section = loaded
                    errorMessage = null
                }
                .onFailure { errorMessage = it.message ?: "Failed to load section content" }
            isLoading = false
        }
    }

    fun openAudiusArtist(artist: AudiusArtist) {
        audiusArtistDetail = AudiusArtistDetail(artist, emptyList())
        audiusGenreDetail = null
        isLoading = true
        errorMessage = null
        viewModelScope.launch {
            runCatching { audiusRepository.getArtistTracks(artist.id) }
                .onSuccess { audiusArtistDetail = it }
                .onFailure { errorMessage = it.message ?: "Failed to load artist songs" }
            isLoading = false
        }
    }

    fun openAudiusGenre(genre: String) {
        audiusGenreDetail = genre to emptyList()
        audiusArtistDetail = null
        isLoading = true
        errorMessage = null
        viewModelScope.launch {
            runCatching { audiusRepository.getGenreTracks(genre) }
                .onSuccess { audiusGenreDetail = genre to it }
                .onFailure { errorMessage = it.message ?: "Failed to load this genre" }
            isLoading = false
        }
    }

    fun closeSection() {
        section = null
        errorMessage = null
        isLoading = false
    }

    fun closeAudiusDetail() {
        audiusArtistDetail = null
        audiusGenreDetail = null
        errorMessage = null
        isLoading = false
    }

    suspend fun resolveTrack(link: AlbumatyLink): OnlineMusicTrack {
        resolvedTracks[link.url]?.let { return it }
        isResolvingTrack = true
        return try {
            repository.resolveTrack(link).also { resolvedTracks[link.url] = it }
        } finally {
            isResolvingTrack = false
        }
    }

    suspend fun resolveAudiusTrack(track: AudiusTrack): OnlineMusicTrack {
        resolvedTracks["audius:${track.id}"]?.let { return it }
        isResolvingTrack = true
        return try {
            audiusRepository.resolveTrack(track).also { resolvedTracks["audius:${track.id}"] = it }
        } finally {
            isResolvingTrack = false
        }
    }

    internal suspend fun resolveHibaTrack(link: HibaTrackLink): OnlineMusicTrack {
        resolvedTracks["hiba:${link.url}"]?.let { return it }
        isResolvingTrack = true
        return try {
            val mp3Url = hibaRepository.resolve(link)
            OnlineMusicTrack(
                id = link.url,
                title = link.title,
                artist = "Classics / ذكريات",
                album = "Hiba Classics",
                artworkUrl = null,
                streamUrl = mp3Url,
                downloadUrl = mp3Url
            ).also { resolvedTracks["hiba:${link.url}"] = it }
        } finally {
            isResolvingTrack = false
        }
    }

    suspend fun downloadTrack(audioUrl: String, resolver: ContentResolver, destination: Uri): Long =
        OnlineDownloadEngine.downloadToUri(audioUrl, resolver, destination)

    suspend fun downloadAudiusTrack(audioUrl: String, resolver: ContentResolver, destination: Uri): Long =
        OnlineDownloadEngine.downloadToUri(audioUrl, resolver, destination, referer = "https://audius.co/")

    suspend fun downloadHibaTrack(audioUrl: String, resolver: ContentResolver, destination: Uri): Long =
        OnlineDownloadEngine.downloadToUri(audioUrl, resolver, destination, referer = "https://www.hibamusic.com/ar")
}

internal fun AlbumatyLink.toUnifiedItem(defaultBadge: String = "Arabic"): UnifiedOnlineTrackItem {
    val cleanFull = title
        .replace(Regex("^(?:اغنية|أغنية|تحميل|استماع)\\s+", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*MP3\\s*$", RegexOption.IGNORE_CASE), "")
        .trim()
    val songName = if (cleanFull.contains(" - ")) cleanFull.substringBefore(" - ").trim() else cleanFull
    val artistName = if (cleanFull.contains(" - ")) cleanFull.substringAfter(" - ").trim() else "Arabic Music"
    val lower = cleanFull.lowercase()
    val inferredBadge = when {
        lower.contains("سودان") || lower.contains("طه سليمان") || lower.contains("انصاف") || lower.contains("الوردي") -> "Sudanese"
        lower.contains("ام كلثوم") || lower.contains("عبد الحليم") || lower.contains("فيروز") || lower.contains("وردة") -> "Oldies / ذكريات"
        else -> defaultBadge
    }
    return UnifiedOnlineTrackItem(
        id = url,
        title = songName.ifBlank { title },
        artist = artistName,
        categoryBadge = inferredBadge,
        sourceBadge = "ALBUMATY",
        albumatyLink = this
    )
}

internal fun AudiusTrack.toUnifiedItem(defaultBadge: String = "English"): UnifiedOnlineTrackItem {
    val lower = "$title $artist ${genre.orEmpty()}".lowercase()
    val inferredBadge = when {
        lower.contains("sudan") || lower.contains("khartoum") -> "Sudanese EN"
        lower.contains("afro") || lower.contains("amapiano") || lower.contains("burna") || lower.contains("wizkid") -> "Afro / Afrobeat"
        lower.contains("80s") || lower.contains("90s") || lower.contains("oldies") || lower.contains("classic") -> "Oldies / ذكريات"
        else -> defaultBadge
    }
    return UnifiedOnlineTrackItem(
        id = "audius:$id",
        title = title,
        artist = artist.ifBlank { "Global Artist" },
        categoryBadge = inferredBadge,
        sourceBadge = "AUDIUS",
        audiusTrack = this
    )
}

internal fun HibaTrackLink.toUnifiedItem(): UnifiedOnlineTrackItem =
    UnifiedOnlineTrackItem(
        id = "hiba:$url",
        title = title,
        artist = "Oldies / ذكريات",
        categoryBadge = "Oldies / ذكريات",
        sourceBadge = "HIBA",
        hibaLink = this
    )

private fun AlbumatyLink.isMoodSongLink(): Boolean = runCatching {
    val path = java.net.URI(url).path.orEmpty().lowercase()
    path.split('/').any { it == "song" || it.startsWith("song") }
}.getOrDefault(false)

private fun AlbumatyLink.isMoodArtistOrAlbumLink(): Boolean = runCatching {
    val path = java.net.URI(url).path.orEmpty().lowercase()
    path.split('/').any {
        it == "singer" || it == "artist" || it == "album" ||
            it.startsWith("singer") || it.startsWith("artist") || it.startsWith("album")
    }
}.getOrDefault(false)
