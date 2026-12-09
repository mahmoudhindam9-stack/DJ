package com.djdesktop.linux

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.prefs.Preferences

data class RadioStation(
    val id: String,
    val name: String,
    val streamUrls: List<String>,
    val tags: String,
    val codec: String,
    val bitrate: Int,
    val countryCode: String
) {
    fun toDesktopTrack(streamUrl: String = streamUrls.first()): DesktopTrack {
        val countryName = when (countryCode.uppercase(Locale.ROOT)) {
            "EG" -> "Egyptian Radio"
            "SS" -> "South Sudan Radio"
            else -> "Internet Radio"
        }
        return DesktopTrack(
            id = "radio:" + id,
            title = "📻 " + name,
            artist = countryName,
            album = "Live Radio",
            pathOrUrl = streamUrl,
            isRemote = true,
            durationMs = 0L,
            category = "Radio",
            mood = "Live",
            sourceType = "RADIO",
            streamUrl = streamUrl,
            downloadUrl = streamUrl
        )
    }
}

object RadioBrowserRepository {
    private val hosts = listOf(
        "all.api.radio-browser.info",
        "de1.api.radio-browser.info",
        "nl1.api.radio-browser.info",
        "at1.api.radio-browser.info"
    )

    suspend fun stations(countryCode: String?, query: String): List<RadioStation> = withContext(Dispatchers.IO) {
        val country = countryCode?.trim()?.uppercase(Locale.ROOT).orEmpty()
        val useWorldTopVotes = country.isBlank() && query.isBlank()
        val path = if (useWorldTopVotes) "/json/stations/topvote" else "/json/stations/search"
        val allowExtendedCodecs = DesktopAudioEngine.isFfmpegAvailable()
        val params = buildString {
            append("hidebroken=true&lastcheckok=1&order=votes&reverse=true&limit=120")
            if (!allowExtendedCodecs) {
                append("&codec=MP3&hls=false")
            }
            if (country.isNotBlank()) append("&countrycode=").append(URLEncoder.encode(country, Charsets.UTF_8.name()))
            if (query.isNotBlank()) append("&name=").append(URLEncoder.encode(query.trim(), Charsets.UTF_8.name()))
        }

        var lastError: Exception? = null
        for (host in hosts) {
            val connection = try {
                (URL("https://" + host + path + "?" + params).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 12_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "DJ-Linux-Radio/4.1.5")
                    setRequestProperty("Accept", "application/json")
                }
            } catch (error: Exception) {
                lastError = error
                continue
            }

            try {
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    lastError = IOException("Radio directory returned HTTP " + responseCode)
                    continue
                }
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val parsed = parseStationsJson(body, allowExtendedCodecs = allowExtendedCodecs)
                if (parsed.isNotEmpty()) return@withContext parsed
            } catch (error: Exception) {
                lastError = error
            } finally {
                connection.disconnect()
            }
        }
        throw lastError ?: IOException("No Radio Browser directory server is available")
    }

    internal fun parseStationsJson(
        jsonText: String,
        allowExtendedCodecs: Boolean = false
    ): List<RadioStation> {
        val json = JSONArray(jsonText)
        val javaSoundCodecs = setOf("MP3", "MPEG", "OGG", "VORBIS", "FLAC")
        val ffmpegCodecs = javaSoundCodecs + setOf("AAC", "AAC+", "MP4", "OPUS", "M4A", "UNKNOWN")
        val allowedCodecs = if (allowExtendedCodecs) ffmpegCodecs else javaSoundCodecs

        val parsed = buildList {
            for (index in 0 until json.length()) {
                val item = json.optJSONObject(index) ?: continue
                val codec = item.optString("codec").trim().uppercase(Locale.ROOT)
                val isHls = item.optBoolean("hls", false) || item.optInt("hls", 0) == 1
                if (!allowExtendedCodecs && isHls) continue
                if (codec.isNotBlank() && codec !in allowedCodecs) continue

                val resolved = item.optString("url_resolved").trim()
                val raw = item.optString("url").trim()
                val urls = listOf(resolved, raw)
                    .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
                    .distinct()
                if (urls.isEmpty()) continue
                add(
                    RadioStation(
                        id = item.optString("stationuuid").trim().ifBlank { urls.first() },
                        name = item.optString("name").trim().ifBlank { "Radio station" },
                        streamUrls = urls,
                        tags = item.optString("tags").trim(),
                        codec = if (isHls && codec.isNotBlank()) "$codec/HLS" else codec,
                        bitrate = item.optInt("bitrate", 0).coerceAtLeast(0),
                        countryCode = item.optString("countrycode").trim().uppercase(Locale.ROOT)
                    )
                )
            }
        }
        // Prefer direct MP3/OGG/FLAC streams first for instant startup, then AAC/HLS
        return deduplicateRadioStations(parsed).sortedByDescending { station ->
            val c = station.codec.uppercase(Locale.ROOT)
            when {
                c == "MP3" || c == "MPEG" -> 3
                c in setOf("OGG", "VORBIS", "FLAC") -> 2
                c.startsWith("AAC") && !c.contains("HLS") -> 1
                else -> 0
            }
        }
    }

    internal fun deduplicateRadioStations(input: List<RadioStation>): List<RadioStation> {
        val ids = HashSet<String>()
        val streams = HashSet<String>()
        val names = HashSet<String>()
        return input.filter { station ->
            val id = station.id.trim().lowercase(Locale.ROOT)
            val normalizedName = station.name.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
            val streamKeys = station.streamUrls.map {
                it.trim().lowercase(Locale.ROOT).substringBefore("#").substringBefore("?").trimEnd('/')
            }.filter { it.isNotBlank() }
            val duplicate = (id.isNotBlank() && !ids.add(id)) ||
                streamKeys.any { !streams.add(it) } ||
                (normalizedName.isNotBlank() &&
                    !names.add(normalizedName + "|" + station.countryCode.trim().uppercase(Locale.ROOT)))
            !duplicate
        }
    }
}

object RadioFavoritesStore {
    private val preferences = Preferences.userNodeForPackage(RadioFavoritesStore::class.java)
    private const val KEY = "favorite_station_ids"

    fun load(): Set<String> = preferences.get(KEY, "")
        .lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toSet()

    fun save(ids: Set<String>) {
        preferences.put(KEY, ids.take(500).joinToString("\n"))
    }
}

/**
 * Follows cross-protocol HTTP <-> HTTPS redirects, unwraps M3U/PLS/XSPF playlists
 * (by both extension and Content-Type), and falls back across all candidate station URLs.
 */
internal suspend fun resolvePlayableRadioStreamUrl(candidateUrls: List<String>): String = withContext(Dispatchers.IO) {
    val cleaned = candidateUrls.map { it.trim() }.filter {
        it.startsWith("http://", true) || it.startsWith("https://", true)
    }.distinct()
    if (cleaned.isEmpty()) throw IOException("No stream URL available for this radio station")

    var lastUrl = cleaned.first()
    for (candidate in cleaned) {
        lastUrl = candidate
        val resolved = runCatching { resolveSingleRadioUrl(candidate) }.getOrNull()
        if (!resolved.isNullOrBlank()) return@withContext resolved
    }
    lastUrl
}

private fun resolveSingleRadioUrl(startUrl: String, depth: Int = 0): String? {
    if (depth > 2) return startUrl
    var currentUrl = startUrl
    var redirects = 0
    while (redirects <= 6) {
        val connection = (URI.create(currentUrl).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7_000
            readTimeout = 8_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "DJ-Linux-Radio/4.1.5")
            setRequestProperty("Icy-MetaData", "0")
            setRequestProperty("Accept", "audio/*,*/*")
        }
        try {
            val code = connection.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = connection.getHeaderField("Location")?.trim().orEmpty()
                if (location.isBlank()) return null
                currentUrl = URI.create(currentUrl).resolve(location).toString()
                redirects++
                continue
            }
            if (code !in 200..299) return null

            val contentType = connection.contentType.orEmpty().lowercase(Locale.ROOT)
            val ext = currentUrl.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase(Locale.ROOT)
            val isPlaylist = ext in setOf("m3u", "pls", "xspf") ||
                contentType.contains("audio/x-mpegurl") ||
                contentType.contains("audio/mpegurl") ||
                contentType.contains("audio/x-scpls") ||
                contentType.contains("application/pls") ||
                contentType.contains("application/xspf")

            if (isPlaylist) {
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val chars = CharArray(8192)
                    val read = reader.read(chars)
                    if (read > 0) String(chars, 0, read) else ""
                }
                val nested = extractFirstStreamUrlFromPlaylistText(body) ?: return null
                return resolveSingleRadioUrl(nested, depth + 1) ?: nested
            }
            return currentUrl
        } finally {
            connection.disconnect()
        }
    }
    return currentUrl
}

@Composable
fun EnhancedRadioPage(
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    activeTrack: DesktopTrack?,
    playerStatus: String,
    isPlaying: Boolean,
    queueCount: Int,
    onPlayStation: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onLoadDeckA: (DesktopTrack) -> Unit,
    onLoadDeckB: (DesktopTrack) -> Unit,
    onOpenQueue: () -> Unit,
    onStop: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var countryCode by remember { mutableStateOf("EG") }
    var search by remember { mutableStateOf("") }
    var refreshToken by remember { mutableStateOf(0) }
    var stations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var favorites by remember { mutableStateOf(RadioFavoritesStore.load()) }
    var loadingStationId by remember { mutableStateOf<String?>(null) }
    var failedStationId by remember { mutableStateOf<String?>(null) }
    var customName by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }

    LaunchedEffect(countryCode, search, refreshToken) {
        delay(350L)
        loading = true
        error = ""
        try {
            stations = RadioBrowserRepository.stations(countryCode, search)
        } catch (exception: Exception) {
            error = exception.message ?: if (isArabic) "فشل الاتصال بدليل الإذاعات" else "Could not connect to the radio directory"
            if (stations.isEmpty()) stations = emptyList()
        } finally {
            loading = false
        }
    }

    val sortedStations = remember(stations, favorites, favoritesOnly) {
        val base = if (favoritesOnly) stations.filter { favorites.contains(it.id) } else stations
        base.sortedByDescending { favorites.contains(it.id) }
    }
    val activeRadioId = activeTrack?.takeIf { it.sourceType == "RADIO" || it.id.startsWith("radio:") }?.id
    val activeRadioName = activeTrack?.title?.removePrefix("📻 ")?.trim()

    fun addCustomStream(toQueue: Boolean) {
        val url = customUrl.trim()
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            error = if (isArabic) "أدخل رابط بث يبدأ بـ http أو https" else "Enter a stream URL beginning with http or https"
            return
        }
        val title = customName.trim().ifBlank { if (isArabic) "إذاعة مخصصة" else "Custom Radio" }
        val track = DesktopTrack(
            id = "radio:custom:" + url.hashCode(),
            title = "📻 " + title,
            artist = "Custom Internet Radio",
            album = "Live Radio",
            pathOrUrl = url,
            isRemote = true,
            durationMs = 0L,
            category = "Radio",
            mood = "Live",
            sourceType = "RADIO",
            streamUrl = url,
            downloadUrl = url
        )
        if (toQueue) onAddToQueue(track) else onPlayStation(track, listOf(track))
        failedStationId = null
    }

    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (isArabic) "📻 الراديو المباشر" else "📻 Live Radio", fontSize = 23.sp, fontWeight = FontWeight.Black)
                Text(
                    if (countryCode == "EG") {
                        if (isArabic) "الإذاعات المصرية — بث مباشر" else "Egyptian radio stations — live"
                    } else if (countryCode == "SS") {
                        if (isArabic) "إذاعات جنوب السودان — بث مباشر" else "South Sudan radio stations — live"
                    } else {
                        if (isArabic) "محطات من حول العالم — بث مباشر" else "Live stations from around the world"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
            OutlinedButton(onClick = onOpenQueue) {
                Icon(Icons.Filled.QueueMusic, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text((if (isArabic) "الكيو (" else "Queue (") + queueCount + ")")
            }
            IconButton(onClick = { refreshToken++ }) {
                Icon(Icons.Filled.Refresh, contentDescription = if (isArabic) "تحديث المحطات" else "Refresh stations")
            }
            IconButton(onClick = onStop) {
                Icon(Icons.Filled.Stop, contentDescription = if (isArabic) "إيقاف الراديو" else "Stop radio")
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = countryCode == "EG", onClick = { countryCode = "EG"; favoritesOnly = false },
                label = { Text(if (isArabic) "🇪🇬 مصر" else "🇪🇬 Egypt") })
            FilterChip(selected = countryCode == "SS", onClick = { countryCode = "SS"; favoritesOnly = false },
                label = { Text(if (isArabic) "🇸🇸 جنوب السودان" else "🇸🇸 South Sudan") })
            FilterChip(selected = countryCode.isBlank(), onClick = { countryCode = ""; favoritesOnly = false },
                label = { Text(if (isArabic) "🌍 العالم" else "🌍 World") })
            FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = !favoritesOnly },
                label = { Text((if (isArabic) "المفضلة (" else "Favorites (") + favorites.size + ")") })
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = if (search.isNotBlank()) {
                    { IconButton(onClick = { search = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear") } }
                } else null,
                placeholder = {
                    Text(
                        if (countryCode == "EG" && isArabic) "ابحث في الإذاعات المصرية..."
                        else if (countryCode == "SS" && isArabic) "ابحث في إذاعات جنوب السودان..."
                        else if (isArabic) "ابحث عن محطة إذاعية..."
                        else "Search radio stations..."
                    )
                }
            )
            if (loading) CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)
        }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (activeRadioId != null) {
            Surface(color = accentColor.copy(alpha = 0.12f), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.VolumeUp, null, tint = accentColor)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            (if (isArabic) "المحطة الحالية: " else "Current station: ") + activeRadioName.orEmpty(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                        Text(playerStatus, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        when {
                            playerStatus.startsWith("Audio error", true) -> if (isArabic) "فشل" else "FAILED"
                            isPlaying -> "LIVE"
                            else -> if (isArabic) "متوقف مؤقتاً" else "PAUSED"
                        },
                        color = if (playerStatus.startsWith("Audio error", true)) MaterialTheme.colorScheme.error else accentColor,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp
                    )
                }
            }
        }

        if (error.isNotBlank()) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(error, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 11.sp)
                    OutlinedButton(onClick = { refreshToken++ }) { Text(if (isArabic) "إعادة المحاولة" else "Retry") }
                }
            }
        }

        Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (sortedStations.isEmpty() && !loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (favoritesOnly) {
                            if (isArabic) "لا توجد إذاعات مفضلة في هذا التبويب" else "No favorite stations in this tab"
                        } else {
                            if (isArabic) "لا توجد نتائج. جرّب تغيير البحث أو اختر العالم." else "No stations found. Try another search or select World."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(sortedStations, key = { it.id }) { station ->
                        val track = station.toDesktopTrack()
                        val isCurrent = activeTrack?.id == track.id
                        val isStationPlaying = isCurrent && isPlaying
                        val isStationLoading = loadingStationId == station.id ||
                            (isCurrent && !isPlaying && playerStatus.startsWith("Loading", true))
                        val isStationFailed = failedStationId == station.id ||
                            (isCurrent && playerStatus.startsWith("Audio error", true))
                        val isFavorite = favorites.contains(station.id)

                        Surface(
                            color = if (isCurrent) accentColor.copy(alpha = 0.15f) else panelRaisedColor,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(40.dp).clip(CircleShape).background(accentColor.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center) {
                                        Icon(if (isStationPlaying) Icons.Filled.VolumeUp else Icons.Filled.Radio, null, tint = accentColor)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(station.name, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            buildString {
                                                if (station.tags.isNotBlank()) append(station.tags.take(55))
                                                if (station.codec.isNotBlank()) {
                                                    if (isNotEmpty()) append(" • ")
                                                    append(station.codec)
                                                }
                                                if (station.bitrate > 0) {
                                                    if (isNotEmpty()) append(" • ")
                                                    append(station.bitrate).append(" kbps")
                                                }
                                            }.ifBlank { if (isArabic) "بث مباشر" else "Live Stream" },
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isStationLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                    else Text(
                                        when {
                                            isStationPlaying -> "LIVE"
                                            isStationFailed -> if (isArabic) "فشل التحميل" else "Stream failed"
                                            else -> if (isArabic) "جاهزة" else "Ready"
                                        },
                                        color = if (isStationFailed) MaterialTheme.colorScheme.error else accentColor,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = {
                                        val updated = if (isFavorite) favorites - station.id else favorites + station.id
                                        favorites = updated
                                        RadioFavoritesStore.save(updated)
                                    }) {
                                        Icon(
                                            if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                            contentDescription = if (isArabic) "المفضلة" else "Favorite",
                                            tint = if (isFavorite) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onAddToQueue(track) }) {
                                        Icon(Icons.Filled.QueueMusic, contentDescription = if (isArabic) "إضافة للكيو" else "Add to queue")
                                    }
                                    OutlinedButton(
                                        onClick = { onLoadDeckA(track) },
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 9.dp, vertical = 3.dp)
                                    ) { Text("Deck A", fontSize = 10.sp) }
                                    Spacer(Modifier.width(4.dp))
                                    OutlinedButton(
                                        onClick = { onLoadDeckB(track) },
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 9.dp, vertical = 3.dp)
                                    ) { Text("Deck B", fontSize = 10.sp) }
                                    Spacer(Modifier.width(4.dp))
                                    Button(
                                        onClick = {
                                            if (isStationPlaying) onStop()
                                            else scope.launch {
                                                loadingStationId = station.id
                                                failedStationId = null
                                                error = ""
                                                try {
                                                    val resolvedUrl = resolvePlayableRadioStreamUrl(station.streamUrls)
                                                    onPlayStation(station.toDesktopTrack(resolvedUrl), sortedStations.map { it.toDesktopTrack() })
                                                } catch (exception: Exception) {
                                                    failedStationId = station.id
                                                    error = exception.message ?: if (isArabic) "تعذّر تشغيل رابط هذه الإذاعة" else "Could not resolve this station stream"
                                                } finally {
                                                    loadingStationId = null
                                                }
                                            }
                                        },
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Icon(if (isStationPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            if (isStationPlaying) (if (isArabic) "إيقاف" else "Stop")
                                            else if (isArabic) "استماع مباشر" else "Tune In",
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(color = panelColor, shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(if (isArabic) "إضافة محطة برابط مباشر" else "Add a custom radio stream",
                    color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = customName, onValueChange = { customName = it }, modifier = Modifier.weight(0.8f),
                        singleLine = true, label = { Text(if (isArabic) "اسم المحطة" else "Station name") })
                    OutlinedTextField(value = customUrl, onValueChange = { customUrl = it }, modifier = Modifier.weight(1.7f),
                        singleLine = true, label = { Text("HTTP / HTTPS Stream URL") })
                    Button(onClick = { addCustomStream(toQueue = false) }, enabled = customUrl.isNotBlank()) {
                        Text(if (isArabic) "تشغيل" else "Play")
                    }
                    OutlinedButton(onClick = { addCustomStream(toQueue = true) }, enabled = customUrl.isNotBlank()) {
                        Text(if (isArabic) "إضافة للكيو" else "Queue")
                    }
                }
            }
        }
    }
}
