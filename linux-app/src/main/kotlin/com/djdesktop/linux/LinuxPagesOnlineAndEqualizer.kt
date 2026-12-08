package com.djdesktop.linux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.io.File
import javax.swing.JFileChooser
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
            statusBanner = if (isArabic) "تم تجهيز ${loaded.size} أغنية متصلة ($activeLabel)"
            else "Loaded ${loaded.size} continuous tracks ($activeLabel)"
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
                                            val resolvedUrl = onlineEngine.resolvePlayableStreamUrl(track)
                                            onPlayTrack(track.copy(streamUrl = resolvedUrl, pathOrUrl = resolvedUrl))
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
                                            val resolvedUrl = onlineEngine.resolvePlayableStreamUrl(track)
                                            onLoadDeckA(track.copy(streamUrl = resolvedUrl, pathOrUrl = resolvedUrl))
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
                                            val resolvedUrl = onlineEngine.resolvePlayableStreamUrl(track)
                                            onLoadDeckB(track.copy(streamUrl = resolvedUrl, pathOrUrl = resolvedUrl))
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
    val presetName by DesktopEqualizerState.activePresetName.collectAsState()
    val masterFx by DesktopEqualizerState.masterFx.collectAsState()
    val deckAFx by DesktopEqualizerState.deckAFx.collectAsState()
    val deckBFx by DesktopEqualizerState.deckBFx.collectAsState()

    val fx = when (selectedTarget) {
        DspTarget.MASTER -> masterFx
        DspTarget.DECK_A -> deckAFx
        DspTarget.DECK_B -> deckBFx
    }

    val freqLabels = remember { listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + Target Routing (Master / Deck A / Deck B) + Preset Export/Import
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    if (isArabic) "المعادل الرسومي الاحترافي ومؤثرات الصوت الحقيقية (Real-Time DSP Equalizer & FX)"
                    else "Professional Graphical Equalizer & Real-Time Audio DSP Effects",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    if (isArabic) "معالجة صوتية فورية حقيقية لـ 10 نطاقات تردد + 8 وحدات مؤثرات DSP مستقلة لكل Deck والمخرج الرئيسي"
                    else "Genuine real-time PCM biquad filtering across 10 bands + 8 independent DSP effect processors for Deck A, Deck B, and Master",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DspTarget.entries.forEach { target ->
                    FilterChip(
                        selected = selectedTarget == target,
                        onClick = { selectedTarget = target },
                        label = {
                            Text(
                                when (target) {
                                    DspTarget.MASTER -> if (isArabic) "المخرج الرئيسي Master" else "Master Bus"
                                    DspTarget.DECK_A -> "Deck A FX"
                                    DspTarget.DECK_B -> "Deck B FX"
                                }
                            )
                        }
                    )
                }
                OutlinedButton(onClick = {
                    val chooser = JFileChooser().apply {
                        dialogTitle = "Export DSP & EQ Preset (.json)"
                        selectedFile = File("DJ-DSP-Preset.json")
                    }
                    if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                        DesktopEqualizerState.exportConfigurationToJson(chooser.selectedFile, selectedTarget)
                    }
                }) {
                    Text(if (isArabic) "تصدير JSON" else "Export JSON", fontSize = 11.sp)
                }
                OutlinedButton(onClick = {
                    val chooser = JFileChooser().apply {
                        dialogTitle = "Import DSP & EQ Preset (.json)"
                    }
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION && chooser.selectedFile != null) {
                        DesktopEqualizerState.importConfigurationFromJson(chooser.selectedFile, selectedTarget)
                    }
                }) {
                    Text(if (isArabic) "استيراد JSON" else "Import JSON", fontSize = 11.sp)
                }
            }
        }

        // Preset Chips Bar
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DesktopEqualizerState.presets.keys.forEach { name ->
                FilterChip(
                    selected = presetName == name,
                    onClick = { DesktopEqualizerState.applyPreset(name) },
                    label = { Text(name, fontSize = 11.sp) }
                )
            }
        }

        // Android-Style Interactive Frequency-Response Curve + 10-Band Sliders
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isArabic) "منحنى الاستجابة الترددية التفاعلي (20 Hz – 20 kHz)"
                        else "LIVE COMPOSITE FREQUENCY RESPONSE CURVE (20 Hz – 20 kHz)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Preamp: ${"%.1f".format(fx.preampDb)} dB", fontSize = 11.sp)
                        Slider(
                            value = fx.preampDb,
                            onValueChange = { v -> DesktopEqualizerState.updateFx(selectedTarget) { it.copy(preampDb = v) } },
                            valueRange = -12f..12f,
                            modifier = Modifier.width(140.dp)
                        )
                    }
                }

                // Frequency Response Curve Canvas
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A0D13))
                        .padding(12.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val midY = h * 0.5f

                    // Reference grid lines (-12dB, 0dB, +12dB)
                    drawLine(Color.White.copy(alpha = 0.14f), Offset(0f, midY), Offset(w, midY), strokeWidth = 1f)
                    drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, h * 0.2f), Offset(w, h * 0.2f), strokeWidth = 1f)
                    drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, h * 0.8f), Offset(w, h * 0.8f), strokeWidth = 1f)

                    val path = Path()
                    val fillPath = Path()
                    val steps = 140
                    for (i in 0..steps) {
                        val normX = i.toFloat() / steps.toFloat()
                        val freq = (20.0 * (1000.0).pow(normX.toDouble())).toFloat()
                        val db = DesktopEqualizerState.evaluateFrequencyResponseDb(freq, selectedTarget)
                        val x = normX * w
                        val y = (midY - (db / 18f) * (h * 0.45f)).coerceIn(2f, h - 2f)
                        if (i == 0) {
                            path.moveTo(x, y)
                            fillPath.moveTo(x, midY)
                            fillPath.lineTo(x, y)
                        } else {
                            path.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, midY)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.36f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = path,
                        color = accentColor,
                        style = Stroke(width = 3f)
                    )
                }

                Spacer(Modifier.height(14.dp))

                // 10-Band EQ Sliders
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    freqLabels.forEachIndexed { idx, label ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(84.dp).padding(horizontal = 4.dp)
                        ) {
                            Text(
                                "${if (bands[idx] >= 0) "+" else ""}${bands[idx].toInt()} dB",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentColor
                            )
                            Slider(
                                value = bands[idx],
                                onValueChange = { DesktopEqualizerState.setBand(idx, it) },
                                valueRange = -12f..12f
                            )
                            Text("$label Hz", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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
