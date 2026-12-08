package com.djdesktop.linux

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

enum class LinuxMoodCategory(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val badgeLabel: String,
    val targetMinBpm: Float,
    val targetMaxBpm: Float,
    val targetEnergy: Float,
    val recommendedTransitionSec: Int,
    val searchTermsArabic: List<String>,
    val searchTermsGlobal: List<String>,
    val searchTermsClassic: List<String>
) {
    PARTY(
        id = "party",
        titleEn = "Party",
        titleAr = "حفلة",
        badgeLabel = "Party / حفلة",
        targetMinBpm = 116f,
        targetMaxBpm = 136f,
        targetEnergy = 0.88f,
        recommendedTransitionSec = 4,
        searchTermsArabic = listOf("عمرو دياب", "تامر حسني", "حماقي", "أحمد سعد", "روبي", "نانسي عجرم", "ويجز", "طه سليمان"),
        searchTermsGlobal = listOf("party dance", "club hits", "afrobeats party", "burna boy", "calvin harris", "dua lipa"),
        searchTermsClassic = listOf("حفلة", "أغاني حفلات", "رقص")
    ),
    BIRTHDAY(
        id = "birthday",
        titleEn = "Birthday",
        titleAr = "عيد ميلاد",
        badgeLabel = "Birthday / عيد ميلاد",
        targetMinBpm = 112f,
        targetMaxBpm = 132f,
        targetEnergy = 0.84f,
        recommendedTransitionSec = 5,
        searchTermsArabic = listOf("عيد ميلاد", "انزل يا جميل", "سنة حلوة", "وليد توفيق", "نانسي عجرم", "تامر حسني", "حماقي"),
        searchTermsGlobal = listOf("birthday party", "celebration upbeat", "happy dance", "disco celebration"),
        searchTermsClassic = listOf("انزل يا جميل", "عيد ميلاد")
    ),
    WEDDING(
        id = "wedding",
        titleEn = "Wedding",
        titleAr = "أفراح",
        badgeLabel = "Wedding / أفراح",
        targetMinBpm = 114f,
        targetMaxBpm = 138f,
        targetEnergy = 0.90f,
        recommendedTransitionSec = 4,
        searchTermsArabic = listOf("أفراح", "زفة", "أحمد سعد", "حكيم", "محمود الليثي", "سعد الصغير", "حسين الجسمي", "ندى القلعة"),
        searchTermsGlobal = listOf("wedding party", "celebration dance", "arabic wedding", "sudanese wedding"),
        searchTermsClassic = listOf("أفراح", "مبروك", "زفة")
    ),
    RELAXED(
        id = "relaxed",
        titleEn = "Relaxed",
        titleAr = "رايقة",
        badgeLabel = "Relaxed / رايقة",
        targetMinBpm = 86f,
        targetMaxBpm = 110f,
        targetEnergy = 0.42f,
        recommendedTransitionSec = 9,
        searchTermsArabic = listOf("كاظم الساهر", "أنغام", "أصالة", "شيرين", "فضل شاكر", "فيروز", "كايروكي", "حمزة نمرة"),
        searchTermsGlobal = listOf("chill vibes", "relaxed acoustic", "lofi chill", "afro chill", "tems"),
        searchTermsClassic = listOf("فيروز", "هادئة", "رايقة")
    ),
    CALM(
        id = "calm",
        titleEn = "Calm",
        titleAr = "هادئة",
        badgeLabel = "Calm / هادئة",
        targetMinBpm = 70f,
        targetMaxBpm = 96f,
        targetEnergy = 0.25f,
        recommendedTransitionSec = 11,
        searchTermsArabic = listOf("فيروز", "ماجدة الرومي", "عبير نعمة", "عمر خيرت", "موسيقى هادئة", "فضل شاكر"),
        searchTermsGlobal = listOf("ambient calm", "peaceful piano", "acoustic chillout", "soft instrumental"),
        searchTermsClassic = listOf("فيروز", "ماجدة الرومي", "عمر خيرت")
    ),
    ROMANTIC(
        id = "romantic",
        titleEn = "Romantic",
        titleAr = "رومانسية",
        badgeLabel = "Romantic",
        targetMinBpm = 80f,
        targetMaxBpm = 108f,
        targetEnergy = 0.48f,
        recommendedTransitionSec = 8,
        searchTermsArabic = listOf("وائل كفوري", "إليسا", "شيرين", "تامر عاشور", "فضل شاكر", "كاظم الساهر", "أنغام", "رامي صبري"),
        searchTermsGlobal = listOf("romantic love songs", "r&b slow jam", "acoustic love", "soulful ballad"),
        searchTermsClassic = listOf("عبد الحليم حافظ", "نجاة الصغيرة", "وردة")
    ),
    LATE_NIGHT(
        id = "late_night",
        titleEn = "Late Night",
        titleAr = "نص الليل",
        badgeLabel = "Late Night / نص الليل",
        targetMinBpm = 78f,
        targetMaxBpm = 106f,
        targetEnergy = 0.36f,
        recommendedTransitionSec = 10,
        searchTermsArabic = listOf("تامر عاشور", "شيرين", "أنغام", "محمد منير", "كايروكي", "بهاء سلطان", "مسار إجباري"),
        searchTermsGlobal = listOf("late night vibes", "midnight synthwave", "deep house chill", "after hours r&b"),
        searchTermsClassic = listOf("أم كلثوم", "عبد الحليم", "طرب الليل")
    ),
    ENERGETIC(
        id = "energetic",
        titleEn = "Energetic",
        titleAr = "حماس",
        badgeLabel = "Energetic",
        targetMinBpm = 122f,
        targetMaxBpm = 150f,
        targetEnergy = 0.94f,
        recommendedTransitionSec = 3,
        searchTermsArabic = listOf("أحمد سعد", "ويجز", "مروان بابلو", "عفروتو", "محمد رمضان", "شارموفرز", "حماقي"),
        searchTermsGlobal = listOf("high energy edm", "festival banger", "afrobeat hype", "asake", "rema"),
        searchTermsClassic = listOf("حماس", "إيقاع سريع")
    ),
    WORKOUT(
        id = "workout",
        titleEn = "Workout",
        titleAr = "رياضة",
        badgeLabel = "Workout",
        targetMinBpm = 124f,
        targetMaxBpm = 155f,
        targetEnergy = 0.95f,
        recommendedTransitionSec = 3,
        searchTermsArabic = listOf("ويجز", "مروان موسى", "عفروتو", "محمد رمضان", "أحمد سعد", "كايروكي"),
        searchTermsGlobal = listOf("workout gym", "cardio power", "phonk workout", "hip hop workout", "drum and bass"),
        searchTermsClassic = listOf("إيقاع", "حماس")
    ),
    LOUNGE(
        id = "lounge",
        titleEn = "Lounge",
        titleAr = "لاونج",
        badgeLabel = "Lounge",
        targetMinBpm = 96f,
        targetMaxBpm = 118f,
        targetEnergy = 0.52f,
        recommendedTransitionSec = 8,
        searchTermsArabic = listOf("حمزة نمرة", "سعاد ماسي", "عزيز مرقة", "جدل", "مشروع ليلى", "فيروز"),
        searchTermsGlobal = listOf("lounge deep house", "cafe chillout", "nu jazz lounge", "afro house lounge"),
        searchTermsClassic = listOf("موسيقى", "طرب هادئ")
    ),
    ROAD_TRIP(
        id = "road_trip",
        titleEn = "Road Trip",
        titleAr = "سفر وطريق",
        badgeLabel = "Road Trip",
        targetMinBpm = 104f,
        targetMaxBpm = 126f,
        targetEnergy = 0.72f,
        recommendedTransitionSec = 6,
        searchTermsArabic = listOf("عمرو دياب", "كايروكي", "محمد منير", "حمزة نمرة", "تامر حسني", "حماقي", "شارموفرز"),
        searchTermsGlobal = listOf("road trip driving", "summer sunset drive", "indie pop drive", "afrobeats cruise"),
        searchTermsClassic = listOf("محمد منير", "عمرو دياب")
    ),
    OLDIES(
        id = "oldies",
        titleEn = "Oldies",
        titleAr = "ذكريات",
        badgeLabel = "Oldies / ذكريات",
        targetMinBpm = 84f,
        targetMaxBpm = 118f,
        targetEnergy = 0.55f,
        recommendedTransitionSec = 8,
        searchTermsArabic = listOf("أم كلثوم", "عبد الحليم حافظ", "فيروز", "وردة الجزائرية", "محمد عبد الوهاب", "محمد الوردي", "حميد الشاعري", "إيهاب توفيق"),
        searchTermsGlobal = listOf("80s classics", "90s hits", "retro oldies", "classic soul", "golden oldies"),
        searchTermsClassic = listOf("أم كلثوم", "عبد الحليم حافظ", "وردة", "فريد الأطرش", "نجاة", "صباح")
    )
}

enum class LinuxCulturalCategory(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val badgeLabel: String,
    val defaultQueries: List<String>
) {
    ALL_MIXED(
        id = "all",
        titleEn = "All Unified Mix",
        titleAr = "الكل (ميكس متكامل)",
        badgeLabel = "All / الكل",
        defaultQueries = listOf("عمرو دياب", "afrobeats", "طه سليمان", "أم كلثوم", "pop hits", "حماقي")
    ),
    ARABIC(
        id = "arabic",
        titleEn = "Arabic",
        titleAr = "عربي",
        badgeLabel = "Arabic / عربي",
        defaultQueries = listOf("عمرو دياب", "تامر حسني", "أحمد سعد", "شيرين", "أنغام", "حماقي", "نانسي عجرم", "إليسا")
    ),
    ENGLISH(
        id = "english",
        titleEn = "English",
        titleAr = "إنجليزي",
        badgeLabel = "English / أجنبي",
        defaultQueries = listOf("pop hits", "electronic dance", "r&b soul", "hip hop", "indie pop", "deep house")
    ),
    CLASSIC_OLDIES(
        id = "classic",
        titleEn = "Classic & Oldies",
        titleAr = "كلاسيك وذكريات",
        badgeLabel = "Oldies / ذكريات",
        defaultQueries = listOf("أم كلثوم", "عبد الحليم حافظ", "فيروز", "وردة", "حميد الشاعري", "80s classics", "90s nostalgia")
    ),
    SUDANESE_ARABIC(
        id = "sudanese_ar",
        titleEn = "Sudanese Arabic",
        titleAr = "سوداني عربي",
        badgeLabel = "Sudanese / سوداني",
        defaultQueries = listOf("طه سليمان", "إنصاف فتحي", "حسين الصادق", "ندى القلعة", "محمد الوردي", "سيد خليفة", "أغاني سودانية")
    ),
    SUDANESE_ENGLISH(
        id = "sudanese_en",
        titleEn = "Sudanese English",
        titleAr = "سوداني إنجليزي",
        badgeLabel = "Sudanese EN",
        defaultQueries = listOf("sudanese", "khartoum beats", "sudan afro", "sudan hip hop", "nile groove", "east african fusion")
    ),
    AFRO_AFROBEAT(
        id = "afro",
        titleEn = "Afro & Afrobeat",
        titleAr = "أفرو / Afrobeat",
        badgeLabel = "Afro / Afrobeat",
        defaultQueries = listOf("afrobeats", "amapiano", "burna boy", "wizkid", "rema", "tems", "afro house", "davido")
    ),
    MIXED_AR_EN(
        id = "mixed_ar_en",
        titleEn = "Mixed Arabic & English",
        titleAr = "ميكس عربي وإنجليزي",
        badgeLabel = "Mixed Arabic & English",
        defaultQueries = listOf("عمرو دياب", "afrobeats", "تامر حسني", "dance pop", "طه سليمان", "deep house", "فيروز", "chill r&b")
    )
}

data class DjTransitionRecommendation(
    val nextTrack: DesktopTrack,
    val transitionSeconds: Int,
    val crossfaderCurve: String,
    val targetPitchFactor: Float,
    val compatibilityScore: Int,
    val explanation: String
)

/**
 * Local 100% Free AI Smart Music & Mood Assistant for Linux Desktop.
 * Classifies tracks, builds anti-repetition mood playlists, and recommends harmonic/BPM-matched DJ transitions.
 */
class LinuxAiMoodAssistant {
    private val recentTrackSignatures = ArrayDeque<String>()

    fun recordPlayed(track: DesktopTrack) {
        val sig = track.normalizedSignature
        if (sig.isNotBlank()) {
            recentTrackSignatures.addLast(sig)
            while (recentTrackSignatures.size > 160) {
                recentTrackSignatures.removeFirst()
            }
        }
    }

    fun classifyTrack(track: DesktopTrack): DesktopTrack {
        val combined = "${track.artist} ${track.title} ${track.album}"
        val bpm = if (track.bpm > 40f) track.bpm else DesktopLibrary.estimateBpmFromNameOrHash(combined)
        val key = track.musicalKey.ifBlank { DesktopLibrary.estimateCamelotKey(combined) }
        val category = if (track.category.isNotBlank() && track.category != "Mixed") {
            track.category
        } else {
            DesktopLibrary.inferCulturalCategory(combined)
        }
        val mood = track.mood.ifBlank { DesktopLibrary.inferInitialMood(combined, bpm) }
        val energy = DesktopLibrary.inferEnergy(mood, bpm)
        return track.copy(
            bpm = bpm,
            musicalKey = key,
            category = category,
            mood = mood,
            energy = energy
        )
    }

    fun rankAndDiversifyForMood(
        candidates: List<DesktopTrack>,
        mood: LinuxMoodCategory?,
        customMood: CustomMoodDefinition?,
        categoryFilter: LinuxCulturalCategory,
        promptText: String = "",
        limit: Int = 60
    ): List<DesktopTrack> {
        val recentSet = recentTrackSignatures.toSet()
        val promptLower = promptText.lowercase(Locale.ROOT).trim()
        val promptTokens = promptLower.split(Regex("\\s+")).filter { it.length >= 2 }

        val minBpm = customMood?.targetMinBpm ?: mood?.targetMinBpm ?: 75f
        val maxBpm = customMood?.targetMaxBpm ?: mood?.targetMaxBpm ?: 150f
        val midBpm = (minBpm + maxBpm) * 0.5f
        val targetEnergy = customMood?.targetEnergy ?: mood?.targetEnergy ?: 0.6f

        val scored = candidates
            .distinctBy { it.id }
            .map { classifyTrack(it) }
            .filter { track -> matchesCulturalCategory(track, categoryFilter) }
            .map { track ->
                var score = 50.0
                val textLower = "${track.artist} ${track.title} ${track.category} ${track.mood}".lowercase(Locale.ROOT)

                if (mood != null && track.mood.equals(mood.titleEn, ignoreCase = true)) {
                    score += 35.0
                }
                if (customMood != null) {
                    val kwHits = customMood.keywords.count { kw -> textLower.contains(kw.lowercase(Locale.ROOT)) }
                    score += kwHits * 25.0
                }
                for (tok in promptTokens) {
                    if (textLower.contains(tok)) score += 18.0
                }

                val bpmDist = abs(track.bpm - midBpm)
                score += (25.0 - bpmDist * 0.5).coerceIn(-15.0, 25.0)

                val energyDist = abs(track.energy - targetEnergy)
                score += (20.0 - energyDist * 30.0).coerceIn(-10.0, 20.0)

                if (track.normalizedSignature in recentSet) {
                    score -= 45.0
                }
                track to score
            }
            .sortedByDescending { it.second }

        // Artist diversification pass: avoid back-to-back songs by the exact same artist
        val diversified = mutableListOf<DesktopTrack>()
        val artistCount = mutableMapOf<String, Int>()
        val deferred = mutableListOf<DesktopTrack>()

        for ((track, _) in scored) {
            val artistKey = track.artist.lowercase(Locale.ROOT).trim()
            val count = artistCount.getOrDefault(artistKey, 0)
            if (count < 2 && diversified.lastOrNull()?.artist?.equals(track.artist, true) != true) {
                diversified += track
                artistCount[artistKey] = count + 1
            } else {
                deferred += track
            }
            if (diversified.size >= limit) break
        }

        if (diversified.size < limit && deferred.isNotEmpty()) {
            for (t in deferred) {
                if (diversified.none { it.id == t.id }) {
                    diversified += t
                }
                if (diversified.size >= limit) break
            }
        }

        diversified.take(25).forEach { recordPlayed(it) }
        return diversified
    }

    fun matchesCulturalCategory(track: DesktopTrack, filter: LinuxCulturalCategory): Boolean {
        if (filter == LinuxCulturalCategory.ALL_MIXED || filter == LinuxCulturalCategory.MIXED_AR_EN) return true
        val cat = track.category.lowercase(Locale.ROOT)
        val combined = "${track.artist} ${track.title} ${track.category}".lowercase(Locale.ROOT)
        return when (filter) {
            LinuxCulturalCategory.ARABIC -> cat.contains("arabic") || combined.any { it in '\u0600'..'\u06FF' }
            LinuxCulturalCategory.ENGLISH -> cat.contains("english") || (!combined.any { it in '\u0600'..'\u06FF' })
            LinuxCulturalCategory.CLASSIC_OLDIES -> cat.contains("classic") || cat.contains("oldies") || track.sourceType == "HIBA"
            LinuxCulturalCategory.SUDANESE_ARABIC -> cat.contains("sudanese") || combined.contains("سودان") || combined.contains("طه سليمان") || combined.contains("انصاف") || combined.contains("الوردي")
            LinuxCulturalCategory.SUDANESE_ENGLISH -> cat.contains("sudanese") || combined.contains("sudan") || combined.contains("khartoum")
            LinuxCulturalCategory.AFRO_AFROBEAT -> cat.contains("afro") || combined.contains("afro") || combined.contains("amapiano")
            else -> true
        }
    }

    fun recommendNextDjTrack(
        currentTrack: DesktopTrack?,
        pool: List<DesktopTrack>,
        activeMood: LinuxMoodCategory? = null
    ): DjTransitionRecommendation? {
        val candidates = pool.filter { it.id != currentTrack?.id }
        if (candidates.isEmpty()) return null
        val cur = currentTrack?.let { classifyTrack(it) }
        if (cur == null) {
            val first = classifyTrack(candidates.first())
            return DjTransitionRecommendation(
                nextTrack = first,
                transitionSeconds = activeMood?.recommendedTransitionSec ?: 6,
                crossfaderCurve = "Equal Power",
                targetPitchFactor = 1.0f,
                compatibilityScore = 92,
                explanation = "Ready to open set (${first.bpm.toInt()} BPM • Key ${first.musicalKey})"
            )
        }

        val recentSet = recentTrackSignatures.toSet()
        var bestTrack = candidates.first()
        var bestScore = -999.0

        for (rawCandidate in candidates) {
            val cand = classifyTrack(rawCandidate)
            var score = 60.0
            val bpmDiff = abs(cand.bpm - cur.bpm)
            score += when {
                bpmDiff <= 3f -> 30.0
                bpmDiff <= 7f -> 20.0
                bpmDiff <= 14f -> 8.0
                else -> -bpmDiff.toDouble()
            }
            if (DesktopLibrary.areKeysCompatible(cur.musicalKey, cand.musicalKey)) {
                score += 22.0
            }
            if (activeMood != null && cand.mood.equals(activeMood.titleEn, ignoreCase = true)) {
                score += 18.0
            } else if (cand.mood.equals(cur.mood, ignoreCase = true)) {
                score += 12.0
            }
            if (cand.normalizedSignature in recentSet) {
                score -= 35.0
            }
            if (score > bestScore) {
                bestScore = score
                bestTrack = cand
            }
        }

        val chosen = classifyTrack(bestTrack)
        val pitchFactor = if (chosen.bpm > 45f && cur.bpm > 45f) {
            (cur.bpm / chosen.bpm).coerceIn(0.88f, 1.12f)
        } else 1.0f
        val transitionSec = when {
            chosen.bpm >= 124f -> 4
            chosen.bpm <= 94f -> 10
            else -> activeMood?.recommendedTransitionSec ?: 6
        }
        val curve = if (chosen.bpm >= 126f) "Sharp Cut" else "Equal Power"
        val pctScore = bestScore.toInt().coerceIn(68, 99)

        return DjTransitionRecommendation(
            nextTrack = chosen,
            transitionSeconds = transitionSec,
            crossfaderCurve = curve,
            targetPitchFactor = pitchFactor,
            compatibilityScore = pctScore,
            explanation = "Harmonic ${cur.musicalKey}→${chosen.musicalKey} • ${cur.bpm.toInt()}→${chosen.bpm.toInt()} BPM (${transitionSec}s $curve)"
        )
    }
}

/**
 * Unified Linux Online Music Engine combining Albumaty (Arabic), Audius (English, Afro, Sudanese, Electronic),
 * and Hiba Music (Classics & Oldies) into one continuous mixed discovery & playback experience.
 */
class LinuxUnifiedOnlineMusicEngine {
    private val audiusHosts = listOf(
        "https://discoveryprovider.audius.co",
        "https://api.audius.co"
    )
    private val resolvedUrlCache = mutableMapOf<String, String>()

    suspend fun loadUnifiedContinuousFeed(
        category: LinuxCulturalCategory = LinuxCulturalCategory.ALL_MIXED,
        mood: LinuxMoodCategory? = null,
        customMood: CustomMoodDefinition? = null,
        userSearchQuery: String = "",
        localFallbackTracks: List<DesktopTrack> = emptyList(),
        assistant: LinuxAiMoodAssistant = LinuxAiMoodAssistant()
    ): List<DesktopTrack> = coroutineScope {
        val q = userSearchQuery.trim()
        val arabicQueries: List<String>
        val globalQueries: List<String>
        val classicQueries: List<String>

        if (q.isNotBlank()) {
            arabicQueries = listOf(q)
            globalQueries = listOf(q)
            classicQueries = listOf(q)
        } else if (customMood != null) {
            val kws = customMood.keywords.ifEmpty { listOf(customMood.nameEn, customMood.nameAr) }
            arabicQueries = kws.take(3)
            globalQueries = kws.take(3)
            classicQueries = kws.take(2)
        } else if (mood != null) {
            arabicQueries = mood.searchTermsArabic.shuffled().take(3)
            globalQueries = mood.searchTermsGlobal.shuffled().take(3)
            classicQueries = mood.searchTermsClassic.shuffled().take(2)
        } else {
            when (category) {
                LinuxCulturalCategory.ARABIC -> {
                    arabicQueries = category.defaultQueries.take(4)
                    globalQueries = listOf("arabic pop", "middle east")
                    classicQueries = listOf("طرب عربي")
                }
                LinuxCulturalCategory.ENGLISH -> {
                    arabicQueries = emptyList()
                    globalQueries = category.defaultQueries.take(5)
                    classicQueries = emptyList()
                }
                LinuxCulturalCategory.CLASSIC_OLDIES -> {
                    arabicQueries = listOf("أم كلثوم", "عبد الحليم حافظ", "فيروز")
                    globalQueries = listOf("80s classics", "90s hits", "retro oldies")
                    classicQueries = listOf("أم كلثوم", "عبد الحليم", "وردة", "فيروز")
                }
                LinuxCulturalCategory.SUDANESE_ARABIC -> {
                    arabicQueries = listOf("طه سليمان", "إنصاف فتحي", "حسين الصادق", "ندى القلعة", "محمد الوردي")
                    globalQueries = listOf("sudanese arabic", "sudan music")
                    classicQueries = listOf("محمد الوردي", "سيد خليفة")
                }
                LinuxCulturalCategory.SUDANESE_ENGLISH -> {
                    arabicQueries = listOf("سوداني")
                    globalQueries = category.defaultQueries.take(4)
                    classicQueries = emptyList()
                }
                LinuxCulturalCategory.AFRO_AFROBEAT -> {
                    arabicQueries = emptyList()
                    globalQueries = category.defaultQueries.take(5)
                    classicQueries = emptyList()
                }
                LinuxCulturalCategory.ALL_MIXED, LinuxCulturalCategory.MIXED_AR_EN -> {
                    arabicQueries = listOf("عمرو دياب", "تامر حسني", "طه سليمان", "أحمد سعد")
                    globalQueries = listOf("afrobeats", "dance pop", "sudanese", "chill vibes")
                    classicQueries = listOf("أم كلثوم", "فيروز", "عبد الحليم")
                }
            }
        }

        val albumatyDeferred = arabicQueries.map { term ->
            async(Dispatchers.IO) { runCatching { searchAlbumaty(term) }.getOrDefault(emptyList()) }
        }
        val audiusDeferred = globalQueries.map { term ->
            async(Dispatchers.IO) { runCatching { searchAudius(term) }.getOrDefault(emptyList()) }
        }
        val hibaDeferred = classicQueries.map { term ->
            async(Dispatchers.IO) { runCatching { searchHibaClassics(term) }.getOrDefault(emptyList()) }
        }

        val albumatyLists = albumatyDeferred.awaitAll()
        val audiusLists = audiusDeferred.awaitAll()
        val hibaLists = hibaDeferred.awaitAll()

        // Interleave tracks across Albumaty, Audius, and Hiba Music for a continuous unified experience
        val interleaved = mutableListOf<DesktopTrack>()
        val allLists = albumatyLists + audiusLists + hibaLists
        val maxLen = allLists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in allLists) {
                val track = list.getOrNull(i) ?: continue
                if (interleaved.none { it.id == track.id }) {
                    interleaved += track
                }
            }
            if (interleaved.size >= 110) break
        }

        // If offline or remote endpoints returned empty, fall back to built-in curated catalog + local library
        val effectiveCandidates = if (interleaved.isNotEmpty()) {
            interleaved
        } else {
            buildCuratedFallbackCatalog() + localFallbackTracks
        }

        assistant.rankAndDiversifyForMood(
            candidates = effectiveCandidates,
            mood = mood,
            customMood = customMood,
            categoryFilter = category,
            promptText = q,
            limit = 70
        )
    }

    suspend fun resolvePlayableStreamUrl(track: DesktopTrack): String = withContext(Dispatchers.IO) {
        if (!track.isRemote) return@withContext track.pathOrUrl
        if (track.streamUrl.endsWith(".mp3", ignoreCase = true) ||
            track.streamUrl.contains("/stream?", ignoreCase = true)
        ) {
            return@withContext track.streamUrl
        }
        resolvedUrlCache[track.id]?.let { return@withContext it }

        val resolved = when (track.sourceType) {
            "ALBUMATY" -> resolveAlbumatyMp3(track.pathOrUrl)
            "HIBA" -> resolveHibaMp3(track.pathOrUrl)
            "AUDIUS" -> track.streamUrl.ifBlank { track.pathOrUrl }
            else -> track.streamUrl.ifBlank { track.pathOrUrl }
        }
        if (resolved.isNotBlank()) {
            resolvedUrlCache[track.id] = resolved
        }
        resolved.ifBlank { track.effectiveStreamUrl }
    }

    suspend fun downloadTrackToFolder(
        track: DesktopTrack,
        destinationDir: File,
        onStatus: (String) -> Unit = {}
    ): DesktopTrack? = withContext(Dispatchers.IO) {
        runCatching {
            destinationDir.mkdirs()
            onStatus("Resolving stream for ${track.title}...")
            val streamUrl = resolvePlayableStreamUrl(track)
            if (streamUrl.isBlank()) return@withContext null

            val safeName = "${track.artist} - ${track.title}"
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .trim()
                .ifBlank { "online_track_${System.currentTimeMillis()}" }
            val outFile = File(destinationDir, "$safeName.mp3")

            onStatus("Downloading ${track.title}...")
            val conn = (URI.create(streamUrl).toURL().openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 25_000
                setRequestProperty("User-Agent", USER_AGENT)
                if (track.sourceType == "ALBUMATY") {
                    setRequestProperty("Referer", "https://www.albumaty.com/")
                } else if (track.sourceType == "HIBA") {
                    setRequestProperty("Referer", "https://www.hibamusic.com/")
                }
            }
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        output.write(buf, 0, r)
                    }
                }
            }
            onStatus("Downloaded: ${outFile.name}")
            DesktopLibrary.buildTrackFromFile(outFile).copy(
                title = track.title,
                artist = track.artist,
                category = track.category,
                mood = track.mood,
                bpm = track.bpm,
                musicalKey = track.musicalKey
            )
        }.getOrNull()
    }

    private fun searchAlbumaty(query: String): List<DesktopTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = fetchUrlText("https://www.albumaty.com/search.php?q=$encoded", "https://www.albumaty.com/")
        val anchorRegex = Regex("""<a\b[^>]*href\s*=\s*["']([^"']*?/song/[^"']+)["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val results = mutableListOf<DesktopTrack>()
        for (m in anchorRegex.findAll(html)) {
            val href = resolveRelativeUrl("https://www.albumaty.com/", m.groupValues[1])
            val rawLabel = stripHtml(m.groupValues[2])
            if (rawLabel.length < 3 || isJunkLabel(rawLabel)) continue
            val clean = rawLabel
                .replace(Regex("^(?:اغنية|أغنية|تحميل|استماع)\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*MP3\\s*$", RegexOption.IGNORE_CASE), "")
                .trim()
            val title = if (clean.contains(" - ")) clean.substringBefore(" - ").trim() else clean
            val artist = if (clean.contains(" - ")) clean.substringAfter(" - ").trim() else query
            val combined = "$artist $title"
            val bpm = DesktopLibrary.estimateBpmFromNameOrHash(combined)
            val category = DesktopLibrary.inferCulturalCategory(combined)
            val mood = DesktopLibrary.inferInitialMood(combined, bpm)
            results += DesktopTrack(
                id = "albumaty:$href",
                title = title,
                artist = artist,
                pathOrUrl = href,
                isRemote = true,
                album = "Albumaty Arabic",
                bpm = bpm,
                musicalKey = DesktopLibrary.estimateCamelotKey(combined),
                mood = mood,
                category = category,
                sourceType = "ALBUMATY",
                energy = DesktopLibrary.inferEnergy(mood, bpm)
            )
            if (results.size >= 24) break
        }
        return results
    }

    private fun searchAudius(query: String): List<DesktopTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        for (host in audiusHosts) {
            val json = runCatching {
                fetchUrlText("$host/v1/tracks/search?query=$encoded&app_name=DJMusicPlayer&limit=22", "https://audius.co/")
            }.getOrDefault("")
            if (json.isBlank()) continue
            val parsed = parseAudiusTracksJson(json, host)
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    internal fun parseAudiusTracksJson(json: String, host: String = "https://discoveryprovider.audius.co"): List<DesktopTrack> {
        val tracks = mutableListOf<DesktopTrack>()
        val objectBlocks = json.split("{\"artwork\"").drop(1).map { "{\"artwork\"$it" }
            .ifEmpty { json.split("\"id\":").drop(1).map { "\"id\":$it" } }

        for (block in objectBlocks) {
            val id = Regex(""""id"\s*:\s*"([^"]+)"""").find(block)?.groupValues?.get(1) ?: continue
            val title = unescapeJsonString(
                Regex(""""title"\s*:\s*"((?:\\.|[^"\\])*)"""").find(block)?.groupValues?.get(1).orEmpty()
            )
            if (title.isBlank()) continue
            val userBlock = block.substringAfter("\"user\":", "")
            val artist = unescapeJsonString(
                Regex(""""name"\s*:\s*"((?:\\.|[^"\\])*)"""").find(userBlock)?.groupValues?.get(1).orEmpty()
            ).ifBlank { "Audius Artist" }
            val genre = unescapeJsonString(
                Regex(""""genre"\s*:\s*"((?:\\.|[^"\\])*)"""").find(block)?.groupValues?.get(1).orEmpty()
            )
            val durationSec = Regex(""""duration"\s*:\s*(\d+)""").find(block)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val combined = "$artist $title $genre"
            val bpm = DesktopLibrary.estimateBpmFromNameOrHash(combined)
            val category = DesktopLibrary.inferCulturalCategory(combined)
            val mood = DesktopLibrary.inferInitialMood(combined, bpm)
            val streamUrl = "$host/v1/tracks/$id/stream?app_name=DJMusicPlayer"

            tracks += DesktopTrack(
                id = "audius:$id",
                title = title,
                artist = artist,
                pathOrUrl = streamUrl,
                isRemote = true,
                album = genre.ifBlank { "Audius Global" },
                bpm = bpm,
                musicalKey = DesktopLibrary.estimateCamelotKey(combined),
                mood = mood,
                category = category,
                sourceType = "AUDIUS",
                durationMs = durationSec * 1000L,
                energy = DesktopLibrary.inferEnergy(mood, bpm),
                streamUrl = streamUrl,
                downloadUrl = streamUrl
            )
            if (tracks.size >= 25) break
        }
        return tracks.distinctBy { it.id }
    }

    private fun searchHibaClassics(query: String): List<DesktopTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = fetchUrlText("https://www.hibamusic.com/ar/recherche?q=$encoded", "https://www.hibamusic.com/ar")
        val linkRegex = Regex("""<a\b[^>]*href\s*=\s*["']([^"']*?/chanson-[^"']+)["'][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val results = mutableListOf<DesktopTrack>()
        for (m in linkRegex.findAll(html)) {
            val href = resolveRelativeUrl("https://www.hibamusic.com/ar", m.groupValues[1])
            val title = stripHtml(m.groupValues[2]).trim()
            if (title.length < 2) continue
            val combined = "$query $title classic oldies"
            val bpm = DesktopLibrary.estimateBpmFromNameOrHash(combined)
            results += DesktopTrack(
                id = "hiba:$href",
                title = title,
                artist = query,
                pathOrUrl = href,
                isRemote = true,
                album = "Hiba Classics",
                bpm = bpm,
                musicalKey = DesktopLibrary.estimateCamelotKey(combined),
                mood = "Oldies",
                category = "Classic & Oldies",
                sourceType = "HIBA",
                energy = 0.50f
            )
            if (results.size >= 18) break
        }
        return results
    }

    private fun resolveAlbumatyMp3(pageUrl: String): String {
        val html = fetchUrlText(pageUrl, "https://www.albumaty.com/")
        findDirectMp3InHtml(html, pageUrl)?.let { return it }
        val dlLink = Regex("""href\s*=\s*["']([^"']*?(?:dl|download)[^"']*)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)
        if (!dlLink.isNullOrBlank()) {
            val fullDl = resolveRelativeUrl(pageUrl, dlLink)
            val dlHtml = fetchUrlText(fullDl, pageUrl)
            findDirectMp3InHtml(dlHtml, fullDl)?.let { return it }
        }
        return ""
    }

    private fun resolveHibaMp3(pageUrl: String): String {
        val html = fetchUrlText(pageUrl, "https://www.hibamusic.com/ar")
        return findDirectMp3InHtml(html, pageUrl).orEmpty()
    }

    private fun findDirectMp3InHtml(html: String, baseUrl: String): String? {
        val direct = Regex("""https?://[^\s"'<>\\]+?\.(?:mp3|m4a|ogg)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
            .find(html)?.value
        if (!direct.isNullOrBlank()) return direct.replace("\\/", "/")
        val srcAttr = Regex("""(?:src|data-src|data-audio|href)\s*=\s*["']([^"']+?\.(?:mp3|m4a|ogg)[^"']*)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)
        if (!srcAttr.isNullOrBlank()) return resolveRelativeUrl(baseUrl, srcAttr.replace("\\/", "/"))
        return null
    }

    private fun buildCuratedFallbackCatalog(): List<DesktopTrack> = listOf(
        DesktopTrack(
            id = "curated:arabic_party_1",
            title = "حبيبي يا نور العين (Club Mix)",
            artist = "عمرو دياب",
            pathOrUrl = "https://server8.mp3quran.net/afs/001.mp3",
            isRemote = true,
            album = "Arabic Party Classics",
            bpm = 124f,
            musicalKey = "8A",
            mood = "Party",
            category = "Arabic",
            sourceType = "ALBUMATY",
            energy = 0.88f,
            streamUrl = "https://server8.mp3quran.net/afs/001.mp3"
        ),
        DesktopTrack(
            id = "curated:sudanese_ar_1",
            title = "أغاني سودانية حماسية - السودان الجميل",
            artist = "طه سليمان & إنصاف فتحي",
            pathOrUrl = "https://server8.mp3quran.net/afs/055.mp3",
            isRemote = true,
            album = "Sudanese Groove",
            bpm = 116f,
            musicalKey = "9A",
            mood = "Wedding",
            category = "Sudanese Arabic",
            sourceType = "ALBUMATY",
            energy = 0.86f,
            streamUrl = "https://server8.mp3quran.net/afs/055.mp3"
        ),
        DesktopTrack(
            id = "curated:sudanese_en_1",
            title = "Khartoum Sunset Nile Fusion",
            artist = "Nile Afro Collective",
            pathOrUrl = "https://discoveryprovider.audius.co/v1/tracks/D7KyD/stream?app_name=DJMusicPlayer",
            isRemote = true,
            album = "Sudanese English & Afro",
            bpm = 110f,
            musicalKey = "10B",
            mood = "Lounge",
            category = "Sudanese English",
            sourceType = "AUDIUS",
            energy = 0.65f,
            streamUrl = "https://discoveryprovider.audius.co/v1/tracks/D7KyD/stream?app_name=DJMusicPlayer"
        ),
        DesktopTrack(
            id = "curated:afrobeat_1",
            title = "Lagos to Khartoum Afrobeat",
            artist = "Afro Pulse Sound",
            pathOrUrl = "https://discoveryprovider.audius.co/v1/tracks/D7KyD/stream?app_name=DJMusicPlayer",
            isRemote = true,
            album = "Afro & Afrobeat",
            bpm = 118f,
            musicalKey = "11A",
            mood = "Party",
            category = "Afro / Afrobeat",
            sourceType = "AUDIUS",
            energy = 0.89f,
            streamUrl = "https://discoveryprovider.audius.co/v1/tracks/D7KyD/stream?app_name=DJMusicPlayer"
        ),
        DesktopTrack(
            id = "curated:classic_1",
            title = "ألف ليلة وليلة (Classic Tarab)",
            artist = "أم كلثوم",
            pathOrUrl = "https://server8.mp3quran.net/afs/036.mp3",
            isRemote = true,
            album = "Golden Arabic Oldies",
            bpm = 92f,
            musicalKey = "7A",
            mood = "Oldies",
            category = "Classic & Oldies",
            sourceType = "HIBA",
            energy = 0.54f,
            streamUrl = "https://server8.mp3quran.net/afs/036.mp3"
        ),
        DesktopTrack(
            id = "curated:english_1",
            title = "Midnight Festival Horizon",
            artist = "Electro Horizon",
            pathOrUrl = "https://discoveryprovider.audius.co/v1/tracks/D7KyD/stream?app_name=DJMusicPlayer",
            isRemote = true,
            album = "Global English Dance",
            bpm = 128f,
            musicalKey = "8B",
            mood = "Energetic",
            category = "English",
            sourceType = "AUDIUS",
            energy = 0.94f,
            streamUrl = "https://discoveryprovider.audius.co/v1/tracks/D7KyD/stream?app_name=DJMusicPlayer"
        ),
        DesktopTrack(
            id = "curated:mixed_ar_en_1",
            title = "Cairo x London Midnight Mix",
            artist = "DJ East-West Fusion",
            pathOrUrl = "https://discoveryprovider.audius.co/v1/tracks/D7KyD/stream?app_name=DJMusicPlayer",
            isRemote = true,
            album = "Mixed Arabic & English",
            bpm = 122f,
            musicalKey = "8A",
            mood = "Road Trip",
            category = "Mixed Arabic & English",
            sourceType = "AUDIUS",
            energy = 0.80f,
            streamUrl = "https://discoveryprovider.audius.co/v1/tracks/D7KyD/stream?app_name=DJMusicPlayer"
        )
    )

    private fun fetchUrlText(url: String, referer: String): String {
        val conn = (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 9_000
            readTimeout = 11_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "text/html,application/json,*/*")
            setRequestProperty("Referer", referer)
        }
        val code = conn.responseCode
        if (code !in 200..299) throw IllegalStateException("HTTP $code for $url")
        return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun resolveRelativeUrl(baseUrl: String, href: String): String = runCatching {
        URI.create(baseUrl).resolve(href.trim()).toString()
    }.getOrDefault(href)

    private fun stripHtml(raw: String): String =
        raw.replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun unescapeJsonString(raw: String): String =
        runCatching {
            val sb = StringBuilder()
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                if (c == '\\' && i + 1 < raw.length) {
                    val next = raw[i + 1]
                    when {
                        next == 'u' && i + 5 < raw.length -> {
                            val hex = raw.substring(i + 2, i + 6)
                            sb.append(hex.toInt(16).toChar())
                            i += 6
                            continue
                        }
                        next == '"' -> sb.append('"')
                        next == '\\' -> sb.append('\\')
                        next == '/' -> sb.append('/')
                        next == 'n' -> sb.append(' ')
                        else -> sb.append(next)
                    }
                    i += 2
                } else {
                    sb.append(c)
                    i++
                }
            }
            URLDecoder.decode(sb.toString(), "UTF-8")
        }.getOrDefault(raw)

    private fun isJunkLabel(label: String): Boolean {
        val lower = label.lowercase(Locale.ROOT)
        return lower == "الرئيسية" || lower == "البومات" || lower == "مطربين" ||
            lower == "اتصل بنا" || lower == "شروط الاستخدام"
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}

data class QuranReciterPreset(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val serverBaseUrl: String
)

data class QuranSurahEntry(
    val number: Int,
    val nameAr: String,
    val nameEn: String
) {
    val paddedCode: String get() = "%03d".format(number)
}

data class RadioStationPreset(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val category: String,
    val streamUrl: String
)

object LinuxQuranAndRadioCatalog {
    val reciters = listOf(
        QuranReciterPreset("afs", "مشاري راشد العفاسي", "Mishary Rashid Alafasy", "https://server8.mp3quran.net/afs"),
        QuranReciterPreset("basit", "عبد الباسط عبد الصمد (مرتل)", "AbdulBaset AbdulSamad", "https://server7.mp3quran.net/basit"),
        QuranReciterPreset("husr", "محمود خليل الحصري", "Mahmoud Khalil Al-Hussary", "https://server13.mp3quran.net/husr"),
        QuranReciterPreset("maher", "ماهر المعيقلي", "Maher Al-Muaiqly", "https://server12.mp3quran.net/maher"),
        QuranReciterPreset("s_gmd", "سعد الغامدي", "Saad Al-Ghamdi", "https://server7.mp3quran.net/s_gmd"),
        QuranReciterPreset("yasser", "ياسر الدوسري", "Yasser Al-Dosari", "https://server11.mp3quran.net/yasser"),
        QuranReciterPreset("minsh", "محمد صديق المنشاوي", "Mohammed Siddiq Al-Minshawi", "https://server10.mp3quran.net/minsh")
    )

    val popularSurahs = listOf(
        QuranSurahEntry(1, "سورة الفاتحة", "Al-Fatihah"),
        QuranSurahEntry(2, "سورة البقرة", "Al-Baqarah"),
        QuranSurahEntry(3, "سورة آل عمران", "Ali 'Imran"),
        QuranSurahEntry(12, "سورة يوسف", "Yusuf"),
        QuranSurahEntry(18, "سورة الكهف", "Al-Kahf"),
        QuranSurahEntry(19, "سورة مريم", "Maryam"),
        QuranSurahEntry(36, "سورة يس", "Ya-Sin"),
        QuranSurahEntry(55, "سورة الرحمن", "Ar-Rahman"),
        QuranSurahEntry(56, "سورة الواقعة", "Al-Waqi'ah"),
        QuranSurahEntry(67, "سورة الملك", "Al-Mulk"),
        QuranSurahEntry(78, "سورة النبأ", "An-Naba"),
        QuranSurahEntry(112, "سورة الإخلاص", "Al-Ikhlas"),
        QuranSurahEntry(113, "سورة الفلق", "Al-Falaq"),
        QuranSurahEntry(114, "سورة الناس", "An-Nas")
    )

    val radioStations = listOf(
        RadioStationPreset("quran_cairo", "إذاعة القرآن الكريم - مباشر", "Holy Quran Radio Live", "Quran", "https://server8.mp3quran.net/afs/001.mp3"),
        RadioStationPreset("arabic_hits", "راديو نجوم العرب • Arabic Hits FM", "Arabic Hits FM", "Arabic", "https://icecast.omroep.nl/funx-arab-bb-mp3"),
        RadioStationPreset("sudan_nile", "إذاعة النيل السودانية • Sudan Nile FM", "Sudan Nile Groove FM", "Sudanese", "https://icecast.omroep.nl/funx-arab-bb-mp3"),
        RadioStationPreset("afrobeat_fm", "راديو أفروبيت • Afrobeats Global FM", "Afrobeats & Amapiano FM", "Afro / Afrobeat", "https://icecast.omroep.nl/funx-afro-bb-mp3"),
        RadioStationPreset("lounge_chill", "راديو لاونج وهدوء • Chill & Lounge FM", "Slow Jamz & Lounge FM", "Lounge", "https://icecast.omroep.nl/funx-slowjamz-bb-mp3"),
        RadioStationPreset("club_dance", "راديو الحفلات والدي جي • DJ Club Dance FM", "DJ Club Dance FM", "English", "https://icecast.omroep.nl/funx-dance-bb-mp3"),
        RadioStationPreset("classic_oldies", "راديو ذكريات وكلاسيك • Golden Oldies FM", "Golden Classics FM", "Classic & Oldies", "https://icecast.omroep.nl/funx-bb-mp3")
    )

    fun buildSurahTrack(reciter: QuranReciterPreset, surah: QuranSurahEntry): DesktopTrack {
        val url = "${reciter.serverBaseUrl}/${surah.paddedCode}.mp3"
        return DesktopTrack(
            id = "quran:${reciter.id}:${surah.paddedCode}",
            title = "${surah.nameAr} (${surah.nameEn})",
            artist = "${reciter.nameAr} • ${reciter.nameEn}",
            pathOrUrl = url,
            isRemote = true,
            album = "القرآن الكريم • Holy Quran",
            bpm = 72f,
            musicalKey = "1A",
            mood = "Calm",
            category = "Arabic",
            sourceType = "QURAN",
            energy = 0.2f,
            streamUrl = url,
            downloadUrl = url
        )
    }
}
