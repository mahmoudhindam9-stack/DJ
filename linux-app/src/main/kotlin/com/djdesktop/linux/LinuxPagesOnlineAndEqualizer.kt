package com.djdesktop.linux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import java.io.File
import javax.swing.JFileChooser
import javax.swing.JOptionPane
import kotlin.math.pow

@Composable
fun UnifiedOnlineMusicPage(
    onlineEngine: LinuxUnifiedOnlineMusicEngine,
    aiAssistant: LinuxAiMoodAssistant,
    localLibrary: List<DesktopTrack>,
    onlineFavorites: List<DesktopTrack>,
    customMoods: List<CustomMoodDefinition>,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onPlayTrack: (DesktopTrack) -> Unit,
    onLoadDeckA: (DesktopTrack) -> Unit,
    onLoadDeckB: (DesktopTrack) -> Unit,
    onToggleOnlineFavorite: (DesktopTrack) -> Unit,
    onSaveMixAsPlaylist: (String, List<DesktopTrack>) -> Unit,
    onAddDownloadedTrackToLibrary: (DesktopTrack) -> Unit
) {
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(LinuxCulturalCategory.ALL_MIXED) }
    var selectedMood by remember { mutableStateOf<LinuxMoodCategory?>(null) }
    var selectedCustomMood by remember { mutableStateOf<CustomMoodDefinition?>(null) }
    var showFavoritesOnly by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf<List<DesktopTrack>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf("") }

    fun refreshFeed(forceSearch: String = searchQuery) {
        scope.launch {
            isLoading = true
            statusBanner = if (isArabic) "جارٍ جمع الموسيقى الموحدة (عربي • أجنبي • كلاسيك • سوداني • أفرو)..."
            else "Loading unified continuous music feed (Arabic • English • Classics • Sudanese • Afro)..."
            val loaded = onlineEngine.loadUnifiedContinuousFeed(
                category = selectedCategory,
                mood = selectedMood,
                customMood = selectedCustomMood,
                userSearchQuery = forceSearch,
                localFallbackTracks = localLibrary,
                assistant = aiAssistant
            )
            tracks = loaded
            isLoading = false
            val activeLabel = selectedCustomMood?.let { if (isArabic) it.nameAr else it.nameEn }
                ?: selectedMood?.badgeLabel
                ?: selectedCategory.badgeLabel
            statusBanner = when {
                loaded.isNotEmpty() && loaded.all { !it.isRemote } ->
                    if (isArabic) "مصادر الأونلاين غير متاحة الآن؛ هذه نتائج محلية من مكتبتك ($activeLabel)"
                    else "Online sources are unavailable; showing local library tracks ($activeLabel)"
                loaded.isEmpty() ->
                    if (isArabic) "لم ترجع المصادر أي نتائج قابلة للتشغيل. جرّب التحديث أو لاحقًا."
                    else "Online sources returned no playable results. Retry or try again later."
                else ->
                    if (isArabic) "تم تجهيز ${loaded.size} نتيجة ($activeLabel)"
                    else "Loaded ${loaded.size} results ($activeLabel)"
            }
        }
    }

    LaunchedEffect(selectedCategory, selectedMood, selectedCustomMood) {
        refreshFeed()
    }

    val displayedTracks = remember(tracks, onlineFavorites, showFavoritesOnly, searchQuery) {
        val base = if (showFavoritesOnly) onlineFavorites else tracks
        val q = searchQuery.trim()
        if (q.isBlank()) base
        else base.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.category.contains(q, ignoreCase = true) ||
                it.mood.contains(q, ignoreCase = true)
        }.ifEmpty { base }
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        // Header + Unified Search & AI Prompt Bar
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (isArabic) "الموسيقى الأونلاين الموحدة (Unified Online Music)" else "Unified Online Music Hub",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (isArabic) "تجربة مستمرة تجمع العربي، الإنجليزي، الكلاسيك والذكريات، السوداني، والأفرو في صفحة واحدة"
                    else "Continuous mixed discovery combining Arabic, English, Classics/Oldies, Sudanese, and Afrobeat in one unified page",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = showFavoritesOnly,
                    onClick = { showFavoritesOnly = !showFavoritesOnly },
                    leadingIcon = { Icon(Icons.Filled.Favorite, null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (isArabic) "المفضلة (${onlineFavorites.size})" else "Favorites (${onlineFavorites.size})") }
                )
                OutlinedButton(
                    onClick = {
                        val title = selectedMood?.titleEn ?: selectedCategory.titleEn
                        onSaveMixAsPlaylist("Online $title Mix", displayedTracks)
                        statusBanner = if (isArabic) "تم حفظ القائمة في قوائم التشغيل!" else "Saved mix to playlists!"
                    },
                    enabled = displayedTracks.isNotEmpty()
                ) {
                    Icon(Icons.Filled.PlaylistAdd, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isArabic) "حفظ كقائمة" else "Save Mix")
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Unified Search + Smart AI Mood Bar
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = if (searchQuery.isNotBlank()) {
                    {
                        IconButton(onClick = {
                            searchQuery = ""
                            refreshFeed("")
                        }) {
                            Icon(Icons.Filled.Close, null)
                        }
                    }
                } else null,
                placeholder = {
                    Text(
                        if (isArabic) "ابحث في كل المصادر أو اطلب مود ذكي (مثال: حفلة، سوداني، أفرو، عيد ميلاد، ذكريات)..."
                        else "Search all sources or enter an AI mood (e.g., party, sudanese, afrobeat, birthday, oldies)..."
                    )
                }
            )
            Button(
                onClick = { refreshFeed(searchQuery) },
                enabled = !isLoading
            ) {
                Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isArabic) "بحث / توليد ذكي" else "Unified Search & AI Mix")
            }
            OutlinedButton(
                onClick = { refreshFeed(searchQuery) },
                enabled = !isLoading
            ) {
                Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(10.dp))

        // Row 1: Cultural & Language Categories (Continuous Mixed + Quick Filters)
        Text(
            if (isArabic) "التصنيفات الثقافية واللغوية (تصفح متكامل أو فلترة فورية):"
            else "CULTURAL & LANGUAGE CATEGORIES (UNIFIED CONTINUOUS OR FILTERED):",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor
        )
        Spacer(Modifier.height(4.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LinuxCulturalCategory.entries) { cat ->
                FilterChip(
                    selected = selectedCategory == cat && !showFavoritesOnly,
                    onClick = {
                        showFavoritesOnly = false
                        selectedCategory = cat
                    },
                    label = { Text(cat.badgeLabel, fontSize = 11.sp) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Row 2: Quick-Selection Mood Buttons (All Approved Moods + Custom Moods)
        Text(
            if (isArabic) "أزرار الاختيار السريع للمزاج والمناسبات (Quick-Selection Moods):"
            else "QUICK-SELECTION MOOD & OCCASION SHORTCUTS:",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF19C37D)
        )
        Spacer(Modifier.height(4.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedMood == null && selectedCustomMood == null,
                    onClick = {
                        selectedMood = null
                        selectedCustomMood = null
                    },
                    label = { Text(if (isArabic) "كل الأمزجة" else "All Moods", fontSize = 11.sp) }
                )
            }
            items(LinuxMoodCategory.entries) { mood ->
                FilterChip(
                    selected = selectedMood == mood,
                    onClick = {
                        showFavoritesOnly = false
                        selectedCustomMood = null
                        selectedMood = if (selectedMood == mood) null else mood
                    },
                    label = { Text(mood.badgeLabel, fontSize = 11.sp) }
                )
            }
            items(customMoods) { custom ->
                FilterChip(
                    selected = selectedCustomMood?.id == custom.id,
                    onClick = {
                        showFavoritesOnly = false
                        selectedMood = null
                        selectedCustomMood = if (selectedCustomMood?.id == custom.id) null else custom
                    },
                    label = { Text("★ ${if (isArabic) custom.nameAr else custom.nameEn}", fontSize = 11.sp) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (isLoading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp))
        }
        if (statusBanner.isNotBlank()) {
            Text(
                statusBanner,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        // Unified Track List
        Surface(
            color = panelColor,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (displayedTracks.isEmpty() && !isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (isArabic) "لا توجد نتائج حالياً — اضغط تحديث أو اختر موداً آخر"
                        else "No tracks found — click Refresh or pick another mood",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(displayedTracks, key = { it.id }) { track ->
                        val isFav = onlineFavorites.any { it.id == track.id }
                        Surface(
                            color = panelRaisedColor,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                                        .background(accentColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Public, null, tint = accentColor, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        track.title,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${track.artist} • ${track.category} • ${track.mood} • ${track.bpm.toInt()} BPM (${track.musicalKey})",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                // Source badge
                                Surface(
                                    color = accentColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        track.sourceType,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accentColor
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                IconButton(onClick = { onToggleOnlineFavorite(track) }) {
                                    Icon(
                                        if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (isFav) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            statusBanner = if (isArabic) "جارٍ تشغيل ${track.title}..." else "Resolving stream for ${track.title}..."
                                            try {
                                                val resolvedUrl = onlineEngine.resolvePlayableStreamUrl(track)
                                                onPlayTrack(track.copy(streamUrl = resolvedUrl, pathOrUrl = resolvedUrl))
                                                statusBanner = if (isArabic) "جارٍ تشغيل ${track.title}" else "Playing ${track.title}"
                                            } catch (error: Exception) {
                                                statusBanner = if (isArabic) "تعذّر تشغيل ${track.title}: ${error.message}" else "Could not play ${track.title}: ${error.message}"
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isArabic) "تشغيل" else "Play", fontSize = 11.sp)
                                }
                                Spacer(Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            try {
                                                val resolvedUrl = onlineEngine.resolvePlayableStreamUrl(track)
                                                onLoadDeckA(track.copy(streamUrl = resolvedUrl, pathOrUrl = resolvedUrl))
                                                statusBanner = if (isArabic) "تم إرسال ${track.title} إلى Deck A" else "Sent ${track.title} to Deck A"
                                            } catch (error: Exception) {
                                                statusBanner = if (isArabic) "تعذّر تجهيز الرابط: ${error.message}" else "Could not resolve stream: ${error.message}"
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Deck A", fontSize = 11.sp)
                                }
                                Spacer(Modifier.width(4.dp))
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            try {
                                                val resolvedUrl = onlineEngine.resolvePlayableStreamUrl(track)
                                                onLoadDeckB(track.copy(streamUrl = resolvedUrl, pathOrUrl = resolvedUrl))
                                                statusBanner = if (isArabic) "تم إرسال ${track.title} إلى Deck B" else "Sent ${track.title} to Deck B"
                                            } catch (error: Exception) {
                                                statusBanner = if (isArabic) "تعذّر تجهيز الرابط: ${error.message}" else "Could not resolve stream: ${error.message}"
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Deck B", fontSize = 11.sp)
                                }
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val musicDir = File(System.getProperty("user.home"), "Music/DJ-Online-Downloads")
                                            val localTrack = onlineEngine.downloadTrackToFolder(track, musicDir) { msg ->
                                                statusBanner = msg
                                            }
                                            if (localTrack != null) {
                                                onAddDownloadedTrackToLibrary(localTrack)
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = "Download")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AiMoodsStudioPage(
    aiAssistant: LinuxAiMoodAssistant,
    allTracks: List<DesktopTrack>,
    customMoods: List<CustomMoodDefinition>,
    currentDeckATrack: DesktopTrack?,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onAddCustomMood: (CustomMoodDefinition) -> Unit,
    onDeleteCustomMood: (String) -> Unit,
    onPlayMoodList: (List<DesktopTrack>) -> Unit,
    onSendRecommendedToDeckB: (DesktopTrack, Float) -> Unit
) {
    var activeMood by remember { mutableStateOf(LinuxMoodCategory.PARTY) }
    var activeCategory by remember { mutableStateOf(LinuxCulturalCategory.ALL_MIXED) }
    var newMoodNameEn by remember { mutableStateOf("") }
    var newMoodNameAr by remember { mutableStateOf("") }
    var newMoodKeywords by remember { mutableStateOf("") }
    var newMoodMinBpm by remember { mutableStateOf(100f) }
    var newMoodMaxBpm by remember { mutableStateOf(130f) }

    val rankedTracks = remember(allTracks, activeMood, activeCategory) {
        aiAssistant.rankAndDiversifyForMood(
            candidates = allTracks,
            mood = activeMood,
            customMood = null,
            categoryFilter = activeCategory,
            limit = 40
        )
    }

    val recommendation = remember(currentDeckATrack, rankedTracks, activeMood) {
        aiAssistant.recommendNextDjTrack(currentDeckATrack, rankedTracks.ifEmpty { allTracks }, activeMood)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            if (isArabic) "نظام الذكاء الاصطناعي للأمزجة والمكساج التلقائي (AI Smart Music & Mood System)"
            else "AI Smart Music, Mood Classification & DJ Recommendation System",
            fontSize = 22.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            if (isArabic) "يعمل محلياً 100% مجاناً بدون أي اشتراكات خارجية • يصنف الأغاني حسب الإيقاع BPM والمفتاح الموسيقي Camelot والطاقة واللغة"
            else "100% Free Local Hybrid Engine • Classifies tracks by BPM, Camelot harmonic key, energy, mood, and cultural category with offline fallback",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Smart Next-Track DJ Transition Recommendation Banner
        recommendation?.let { rec ->
            Surface(
                color = panelColor,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF19C37D).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (isArabic) "اقتراح الذكاء الاصطناعي للأغنية التالية على Deck B (توافق ${rec.compatibilityScore}%)"
                            else "AI NEXT-TRACK DJ RECOMMENDATION (${rec.compatibilityScore}% HARMONIC/BPM MATCH)",
                            color = Color(0xFF19C37D),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${rec.nextTrack.title} — ${rec.nextTrack.artist}",
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp
                        )
                        Text(
                            rec.explanation,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { onSendRecommendedToDeckB(rec.nextTrack, rec.targetPitchFactor) }
                    ) {
                        Icon(Icons.Filled.Album, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "إرسال ومزامنة مع Deck B" else "Load & Sync to Deck B")
                    }
                }
            }
        }

        // Mood & Category Selector + Generated Playlist Preview
        Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isArabic) "اختر المزاج والتصنيف لتوليد قائمة ذكية بدون تكرار:"
                    else "SELECT MOOD & CULTURAL FILTER FOR ANTI-REPETITION SMART MIX:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LinuxMoodCategory.entries) { m ->
                        FilterChip(
                            selected = activeMood == m,
                            onClick = { activeMood = m },
                            label = { Text(m.badgeLabel) }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LinuxCulturalCategory.entries) { c ->
                        FilterChip(
                            selected = activeCategory == c,
                            onClick = { activeCategory = c },
                            label = { Text(c.badgeLabel) }
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isArabic) "الأغاني المطابقة (${rankedTracks.size}) • انتقال مقترح: ${activeMood.recommendedTransitionSec} ثوانٍ"
                        else "Matched tracks (${rankedTracks.size}) • Suggested transition: ${activeMood.recommendedTransitionSec}s",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Button(
                        onClick = { onPlayMoodList(rankedTracks) },
                        enabled = rankedTracks.isNotEmpty()
                    ) {
                        Icon(Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "تشغيل القائمة الذكية" else "Play Smart Mood Mix")
                    }
                }
                rankedTracks.take(8).forEach { t ->
                    Surface(color = panelRaisedColor, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(t.title, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                Text("${t.artist} • ${t.category} • ${t.mood}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                "${t.bpm.toInt()} BPM • Key ${t.musicalKey} • Energy ${(t.energy * 100).toInt()}%",
                                fontSize = 11.sp,
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // User-Defined Custom Mood Creator
        Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isArabic) "إنشاء مزاج مخصص (Custom User Moods)" else "CREATE CUSTOM USER-DEFINED MOOD",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = newMoodNameEn,
                        onValueChange = { newMoodNameEn = it },
                        label = { Text("Mood Name (English)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newMoodNameAr,
                        onValueChange = { newMoodNameAr = it },
                        label = { Text("اسم المزاج (عربي)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newMoodKeywords,
                        onValueChange = { newMoodKeywords = it },
                        label = { Text(if (isArabic) "كلمات مفتاحية / فنانون (بفواصل)" else "Keywords / Artists (comma-separated)") },
                        modifier = Modifier.weight(1.4f),
                        singleLine = true
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("BPM: ${newMoodMinBpm.toInt()} - ${newMoodMaxBpm.toInt()}", fontSize = 11.sp)
                    Slider(
                        value = newMoodMinBpm,
                        onValueChange = { newMoodMinBpm = it.coerceAtMost(newMoodMaxBpm - 5f) },
                        valueRange = 65f..150f,
                        modifier = Modifier.weight(1f)
                    )
                    Slider(
                        value = newMoodMaxBpm,
                        onValueChange = { newMoodMaxBpm = it.coerceAtLeast(newMoodMinBpm + 5f) },
                        valueRange = 75f..170f,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newMoodNameEn.isNotBlank() || newMoodNameAr.isNotBlank()) {
                                val en = newMoodNameEn.ifBlank { newMoodNameAr }
                                val ar = newMoodNameAr.ifBlank { newMoodNameEn }
                                onAddCustomMood(
                                    CustomMoodDefinition(
                                        id = "custom_${System.currentTimeMillis()}",
                                        nameEn = en,
                                        nameAr = ar,
                                        keywords = newMoodKeywords.split(",").map { it.trim() }.filter { it.isNotBlank() },
                                        targetMinBpm = newMoodMinBpm,
                                        targetMaxBpm = newMoodMaxBpm
                                    )
                                )
                                newMoodNameEn = ""
                                newMoodNameAr = ""
                                newMoodKeywords = ""
                            }
                        }
                    ) {
                        Icon(Icons.Filled.Add, null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (isArabic) "حفظ المزاج" else "Add Custom Mood")
                    }
                }

                if (customMoods.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        customMoods.forEach { cm ->
                            InputChip(
                                selected = false,
                                onClick = { onDeleteCustomMood(cm.id) },
                                label = { Text("${cm.nameEn} / ${cm.nameAr} (${cm.targetMinBpm.toInt()}-${cm.targetMaxBpm.toInt()} BPM) ✕") }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProEqualizerAndDspPage(
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color
) {
    var selectedTarget by remember { mutableStateOf(DspTarget.MASTER) }
    val bands by DesktopEqualizerState.bandsDb.collectAsState()
    val savedPresets by DesktopEqualizerState.savedPresets.collectAsState()
    val presetName by DesktopEqualizerState.activePresetName.collectAsState()
    val eqEnabled by DesktopEqualizerState.graphicEqEnabled.collectAsState()
    val masterFx by DesktopEqualizerState.masterFx.collectAsState()
    val deckAFx by DesktopEqualizerState.deckAFx.collectAsState()
    val deckBFx by DesktopEqualizerState.deckBFx.collectAsState()

    val fx = when (selectedTarget) {
        DspTarget.MASTER -> masterFx
        DspTarget.DECK_A -> deckAFx
        DspTarget.DECK_B -> deckBFx
    }

    val freqLabels = remember { listOf("31", "63", "125", "250", "500", "1k", "2k", "4k", "8k", "16k") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Compact Pro Studio header with preset and file actions.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (isArabic) "معادل استوديو احترافي (10 نطاقات)"
                    else "Pro Studio Equalizer (10-Band EQ)",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (isArabic) "الإعداد النشط: $presetName • اسحب مقابض التردد لضبط الصوت"
                    else "Active Preset: $presetName • Drag vertical faders to sculpt sound",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        val name = JOptionPane.showInputDialog(
                            null,
                            if (isArabic) "اسم الإعداد الجديد" else "Name this EQ preset",
                            if (isArabic) "حفظ الإعداد" else "Save Preset",
                            JOptionPane.PLAIN_MESSAGE
                        )
                        if (!name.isNullOrBlank()) DesktopEqualizerState.saveCurrentPreset(name)
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) { Text(if (isArabic) "حفظ إعداد" else "Save Preset", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = { DesktopEqualizerState.resetEqualizer(selectedTarget) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) { Text(if (isArabic) "تصفير (Flat)" else "Reset (Flat)", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = {
                        val chooser = JFileChooser().apply {
                            dialogTitle = "Export DSP & EQ Preset (.json)"
                            selectedFile = File("DJ-DSP-Preset.json")
                        }
                        if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                            DesktopEqualizerState.exportConfigurationToJson(chooser.selectedFile, selectedTarget)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) { Text(if (isArabic) "تصدير" else "Export", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = {
                        val chooser = JFileChooser().apply { dialogTitle = "Import DSP & EQ Preset (.json)" }
                        if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION && chooser.selectedFile != null) {
                            DesktopEqualizerState.importConfigurationFromJson(chooser.selectedFile, selectedTarget)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) { Text(if (isArabic) "استيراد" else "Import", fontSize = 11.sp) }
                Button(
                    onClick = { DesktopEqualizerState.setGraphicEqEnabled(!eqEnabled) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (eqEnabled) Color(0xFF2863F6) else Color(0xFF475569)
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) { Text(if (eqEnabled) "⏻ ON" else "⏻ OFF", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }

        // Preserve routing for the three independent processing targets.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(if (isArabic) "المعالجة:" else "TARGET:", fontSize = 10.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            DspTarget.entries.forEach { target ->
                FilterChip(
                    selected = selectedTarget == target,
                    onClick = { selectedTarget = target },
                    label = {
                        Text(
                            when (target) {
                                DspTarget.MASTER -> if (isArabic) "الرئيسي" else "Master"
                                DspTarget.DECK_A -> "Deck A"
                                DspTarget.DECK_B -> "Deck B"
                            },
                            fontSize = 10.sp
                        )
                    }
                )
            }
        }

        // One-tap studio presets, including custom presets saved on this device.
        Surface(
            color = panelColor,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFF22304A)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (isArabic) "الإعدادات:" else "PRESETS:", fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                (DesktopEqualizerState.presets.keys + savedPresets.keys).distinct().forEach { name ->
                    FilterChip(
                        selected = presetName == name,
                        onClick = { DesktopEqualizerState.applyPreset(name) },
                        label = { Text(name, fontSize = 10.sp) }
                    )
                }
            }
        }

        // Ten vertical faders with a zero reference line, matching the requested studio layout.
        Surface(
            color = panelColor,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFF22304A)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (isArabic) "نطاقات التردد (10 نطاقات)" else "Frequency Bands (10-Band Graphic EQ)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text("Min: -15 dB     Center: 0 dB     Max: +15 dB", fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    freqLabels.forEachIndexed { index, label ->
                        Surface(
                            color = panelRaisedColor,
                            shape = RoundedCornerShape(11.dp),
                            border = BorderStroke(1.dp, Color(0xFF243553)),
                            modifier = Modifier.weight(1f).height(292.dp)
                        ) {
                            Column(
                                Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(color = Color(0xFF10264B), shape = RoundedCornerShape(4.dp)) {
                                    Text(
                                        "%+.1f".format(bands[index]),
                                        Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF38BDF8)
                                    )
                                }
                                VerticalEqFader(
                                    value = bands[index],
                                    accentColor = accentColor,
                                    onValueChange = { DesktopEqualizerState.setBand(index, it) },
                                    modifier = Modifier.fillMaxWidth().weight(1f)
                                )
                                Text("$label Hz", fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Preamp, low-frequency boost, and high-frequency clarity controls.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(color = panelColor, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFF22304A)),
                modifier = Modifier.weight(1f).height(94.dp)) {
                Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isArabic) "كسب ما قبل التضخيم" else "Preamp Gain", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("%.1f dB".format(fx.preampDb), fontSize = 10.sp, color = accentColor, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = fx.preampDb,
                        onValueChange = { v -> DesktopEqualizerState.updateFx(selectedTarget) { it.copy(preampDb = v) } },
                        valueRange = -12f..12f,
                        modifier = Modifier.fillMaxWidth().height(24.dp)
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("-12 dB", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("0 dB", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("+12 dB", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Surface(color = panelColor, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFF22304A)),
                modifier = Modifier.weight(1f).height(94.dp)) {
                val bassPercent = (fx.subBassBoostDb / 12f * 100f).coerceIn(0f, 100f)
                Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isArabic) "تعزيز الجهير" else "Bass Boost", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("${bassPercent.toInt()}%", fontSize = 10.sp, color = accentColor, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = bassPercent,
                        onValueChange = { v -> DesktopEqualizerState.updateFx(selectedTarget) { it.copy(subBassBoostDb = v * 0.12f) } },
                        valueRange = 0f..100f,
                        modifier = Modifier.fillMaxWidth().height(24.dp)
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("0%", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("50%", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("100%", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Surface(color = panelColor, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFF22304A)),
                modifier = Modifier.weight(1f).height(94.dp)) {
                Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isArabic) "وضوح الترددات العالية" else "Treble Clarity", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("${fx.trebleClarityPercent.toInt()}%", fontSize = 10.sp, color = accentColor, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = fx.trebleClarityPercent,
                        onValueChange = { v -> DesktopEqualizerState.updateFx(selectedTarget) { it.copy(trebleClarityPercent = v) } },
                        valueRange = 0f..100f,
                        modifier = Modifier.fillMaxWidth().height(24.dp)
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("0%", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("50%", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("100%", fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // 8 Real-Time DSP Effects Rack Grid
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // 1. Reverb Card
            DspEffectCard(
                title = if (isArabic) "1. الصدى الفراغي (Reverb)" else "1. Studio Reverb",
                enabled = fx.reverbEnabled,
                onToggle = { en -> DesktopEqualizerState.updateFx(selectedTarget) { it.copy(reverbEnabled = en) } },
                panelColor = panelColor,
                accentColor = accentColor,
                modifier = Modifier.weight(1f)
            ) {
                LabeledSlider("Room Size", fx.reverbRoomSize, 0f..1f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(reverbRoomSize = v) }
                }
                LabeledSlider("Damping", fx.reverbDamping, 0f..1f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(reverbDamping = v) }
                }
                LabeledSlider("Wet/Dry Mix", fx.reverbWetMix, 0f..1f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(reverbWetMix = v) }
                }
            }

            // 2. Echo / Delay Card
            DspEffectCard(
                title = if (isArabic) "2. التكرار والتأخير (Echo / Delay)" else "2. Stereo Echo / Delay",
                enabled = fx.echoEnabled,
                onToggle = { en -> DesktopEqualizerState.updateFx(selectedTarget) { it.copy(echoEnabled = en) } },
                panelColor = panelColor,
                accentColor = accentColor,
                modifier = Modifier.weight(1f)
            ) {
                LabeledSlider("Delay (${fx.echoDelayMs.toInt()} ms)", fx.echoDelayMs, 40f..1400f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(echoDelayMs = v) }
                }
                LabeledSlider("Feedback", fx.echoFeedback, 0f..0.88f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(echoFeedback = v) }
                }
                LabeledSlider("Wet Mix", fx.echoWetMix, 0f..1f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(echoWetMix = v) }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // 3. Flanger Card
            DspEffectCard(
                title = if (isArabic) "3. فلانجر (Flanger)" else "3. Jet Flanger",
                enabled = fx.flangerEnabled,
                onToggle = { en -> DesktopEqualizerState.updateFx(selectedTarget) { it.copy(flangerEnabled = en) } },
                panelColor = panelColor,
                accentColor = accentColor,
                modifier = Modifier.weight(1f)
            ) {
                LabeledSlider("LFO Rate (${"%.2f".format(fx.flangerRateHz)} Hz)", fx.flangerRateHz, 0.08f..5f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(flangerRateHz = v) }
                }
                LabeledSlider("Depth", fx.flangerDepth, 0f..1f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(flangerDepth = v) }
                }
                LabeledSlider("Feedback & Mix", fx.flangerMix, 0f..1f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(flangerMix = v) }
                }
            }

            // 4. Phaser & Chorus Card
            DspEffectCard(
                title = if (isArabic) "4. فيزر وكورس (Phaser & Chorus)" else "4. 4-Stage Phaser & Stereo Chorus",
                enabled = fx.phaserEnabled || fx.chorusEnabled,
                onToggle = { en ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(phaserEnabled = en, chorusEnabled = en) }
                },
                panelColor = panelColor,
                accentColor = accentColor,
                modifier = Modifier.weight(1f)
            ) {
                LabeledSlider("Phaser Rate (${"%.2f".format(fx.phaserRateHz)} Hz)", fx.phaserRateHz, 0.1f..4f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(phaserRateHz = v) }
                }
                LabeledSlider("Phaser Mix", fx.phaserMix, 0f..1f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(phaserMix = v, phaserEnabled = v > 0.02f) }
                }
                LabeledSlider("Chorus Mix", fx.chorusMix, 0f..1f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(chorusMix = v, chorusEnabled = v > 0.02f) }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // 5. Resonant Low-Pass & High-Pass Filters
            DspEffectCard(
                title = if (isArabic) "5. فلاتر التمرير المنخفض والعالي (LPF / HPF)" else "5. Resonant Low-Pass & High-Pass Sweep Filters",
                enabled = fx.lpfEnabled || fx.hpfEnabled,
                onToggle = { en ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(lpfEnabled = en, hpfEnabled = en) }
                },
                panelColor = panelColor,
                accentColor = accentColor,
                modifier = Modifier.weight(1f)
            ) {
                LabeledSlider("LPF Cutoff (${fx.lpfCutoffHz.toInt()} Hz)", fx.lpfCutoffHz, 120f..18000f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(lpfCutoffHz = v, lpfEnabled = true) }
                }
                LabeledSlider("HPF Cutoff (${fx.hpfCutoffHz.toInt()} Hz)", fx.hpfCutoffHz, 20f..3500f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(hpfCutoffHz = v, hpfEnabled = v > 25f) }
                }
                LabeledSlider("Resonance Q (${"%.1f".format(fx.lpfResonanceQ)})", fx.lpfResonanceQ, 0.5f..5.0f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(lpfResonanceQ = v, hpfResonanceQ = v) }
                }
            }

            // 6. Distortion + Sub-Bass + Stereo Width & Mastering
            DspEffectCard(
                title = if (isArabic) "6. التشبع، تعزيز الباس، وعرض الستيريو" else "6. Saturation, Sub-Bass & Stereo Mastering",
                enabled = true,
                onToggle = { en ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(distortionEnabled = en) }
                },
                panelColor = panelColor,
                accentColor = accentColor,
                modifier = Modifier.weight(1f)
            ) {
                LabeledSlider("Sub-Bass Boost (+${"%.1f".format(fx.subBassBoostDb)} dB)", fx.subBassBoostDb, 0f..12f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(subBassBoostDb = v) }
                }
                LabeledSlider("Stereo Width (${(fx.stereoWidth * 100).toInt()}%)", fx.stereoWidth, 0f..2f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(stereoWidth = v) }
                }
                LabeledSlider("Harmonic Drive / Distortion", fx.distortionMix, 0f..1f) { v ->
                    DesktopEqualizerState.updateFx(selectedTarget) { it.copy(distortionMix = v, distortionEnabled = v > 0.02f) }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = fx.softLimiterEnabled,
                            onCheckedChange = { en -> DesktopEqualizerState.updateFx(selectedTarget) { it.copy(softLimiterEnabled = en) } }
                        )
                        Text(if (isArabic) "محدد الذروة Soft Limiter" else "Brickwall Soft Limiter", fontSize = 11.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = fx.autoGainNormalization,
                            onCheckedChange = { en -> DesktopEqualizerState.updateFx(selectedTarget) { it.copy(autoGainNormalization = en) } }
                        )
                        Text(if (isArabic) "موازنة الصوت التلقائية" else "Auto-Gain Leveler", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalEqFader(
    value: Float,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    Canvas(
        modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                fun gainAt(y: Float): Float {
                    val pad = 10f
                    val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                    val fraction = ((size.height - pad - y) / usable).coerceIn(0f, 1f)
                    return (fraction * 30f - 15f).coerceIn(-15f, 15f)
                }
                detectTapGestures { latestOnValueChange(gainAt(it.y)) }
            }
            .pointerInput(Unit) {
                fun gainAt(y: Float): Float {
                    val pad = 10f
                    val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                    val fraction = ((size.height - pad - y) / usable).coerceIn(0f, 1f)
                    return (fraction * 30f - 15f).coerceIn(-15f, 15f)
                }
                detectDragGestures(
                    onDragStart = { latestOnValueChange(gainAt(it.y)) }
                ) { change, _ ->
                    latestOnValueChange(gainAt(change.position.y))
                    change.consume()
                }
            }
    ) {
        val centerX = size.width / 2f
        val pad = 10.dp.toPx()
        val top = pad
        val bottom = (size.height - pad).coerceAtLeast(top + 1f)
        val centerY = (top + bottom) / 2f
        val travel = (centerY - top).coerceAtLeast(1f)
        val knobY = (centerY - value.coerceIn(-15f, 15f) / 15f * travel).coerceIn(top, bottom)

        drawRoundRect(
            color = Color(0xFF050A16),
            topLeft = Offset(centerX - 4.dp.toPx(), top),
            size = Size(8.dp.toPx(), bottom - top),
            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
        )
        drawLine(
            color = Color.White.copy(alpha = 0.35f),
            start = Offset(4.dp.toPx(), centerY),
            end = Offset(size.width - 4.dp.toPx(), centerY),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = accentColor,
            start = Offset(centerX, centerY),
            end = Offset(centerX, knobY),
            strokeWidth = 5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(centerX - 11.dp.toPx(), knobY - 6.dp.toPx()),
            size = Size(22.dp.toPx(), 12.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
    }
}

@Composable
private fun DspEffectCard(
    title: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    panelColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = panelColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (enabled) accentColor.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.05f)),
        modifier = modifier
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Switch(checked = enabled, onCheckedChange = onToggle)
            }
            content()
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.height(26.dp))
    }
}
