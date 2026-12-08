package com.djdesktop.linux

import java.io.File
import java.util.Locale
import kotlin.math.abs

data class HotCuePoint(
    val index: Int,
    val label: String,
    val positionMs: Long,
    val colorHex: Long = 0xFF3E8BFFFF
)

data class LoopRegion(
    val enabled: Boolean = false,
    val inMs: Long = 0L,
    val outMs: Long = 0L,
    val beats: Float = 4f
)

data class DesktopPlaylist(
    val id: String,
    val name: String,
    val trackPaths: List<String>,
    val category: String = "Mixed",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class CustomMoodDefinition(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val keywords: List<String>,
    val targetMinBpm: Float = 85f,
    val targetMaxBpm: Float = 135f,
    val targetEnergy: Float = 0.65f,
    val preferredCategory: String = "All"
)

data class DjUserProfile(
    val id: String,
    val name: String,
    val crossfaderCurve: String = "Equal Power",
    val autoTransitionSeconds: Int = 6,
    val eqPresetName: String = "Flat",
    val autoGainNormalization: Boolean = true,
    val masterLimiterEnabled: Boolean = true,
    val pitchRangePercent: Int = 16
)

data class DesktopTrack(
    val id: String,
    val title: String,
    val artist: String,
    val pathOrUrl: String,
    val isRemote: Boolean = false,
    val album: String = "Desktop Library",
    val bpm: Float = 0f,
    val musicalKey: String = "",
    val mood: String = "",
    val category: String = "Mixed",
    val sourceType: String = "LOCAL",
    val durationMs: Long = 0L,
    val energy: Float = 0.55f,
    val streamUrl: String = "",
    val downloadUrl: String = "",
    val artworkUrl: String = "",
    val fileSizeBytes: Long = 0L
) {
    val effectiveStreamUrl: String
        get() = streamUrl.ifBlank { pathOrUrl }

    val normalizedSignature: String
        get() = "${artist.lowercase(Locale.ROOT).trim()}::${title.lowercase(Locale.ROOT).trim()}"
            .replace(Regex("[^\\p{L}\\p{N}:]+"), "")
}

object DesktopLibrary {
    val supportedExtensions = setOf("mp3", "wav", "ogg", "flac", "aiff", "aif", "au", "m4a")

    private val camelotKeys = listOf(
        "1A", "1B", "2A", "2B", "3A", "3B", "4A", "4B",
        "5A", "5B", "6A", "6B", "7A", "7B", "8A", "8B",
        "9A", "9B", "10A", "10B", "11A", "11B", "12A", "12B"
    )

    fun fromFiles(files: Iterable<File>): List<DesktopTrack> =
        files
            .filter { it.isFile && it.extension.lowercase(Locale.ROOT) in supportedExtensions }
            .distinctBy { it.absolutePath }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
            .map { file -> buildTrackFromFile(file) }

    fun buildTrackFromFile(file: File): DesktopTrack {
        val rawTitle = file.nameWithoutExtension
            .replace(Regex("^[0-9]{1,3}[\\s._-]+"), "")
            .trim()
            .ifBlank { file.name }

        val parsedArtist: String
        val parsedTitle: String
        if (rawTitle.contains(" - ")) {
            parsedArtist = rawTitle.substringBefore(" - ").trim().ifBlank { file.parentFile?.name ?: "Local file" }
            parsedTitle = rawTitle.substringAfter(" - ").trim().ifBlank { rawTitle }
        } else {
            parsedArtist = file.parentFile?.name ?: "Local file"
            parsedTitle = rawTitle
        }

        val combined = "$parsedArtist $parsedTitle ${file.parentFile?.name.orEmpty()}"
        val estimatedBpm = estimateBpmFromNameOrHash(combined)
        val estimatedKey = estimateCamelotKey(combined)
        val category = inferCulturalCategory(combined)
        val mood = inferInitialMood(combined, estimatedBpm)
        val energy = inferEnergy(mood, estimatedBpm)

        return DesktopTrack(
            id = file.absolutePath,
            title = parsedTitle,
            artist = parsedArtist,
            pathOrUrl = file.absolutePath,
            isRemote = false,
            album = file.parentFile?.name ?: "Desktop Library",
            bpm = estimatedBpm,
            musicalKey = estimatedKey,
            mood = mood,
            category = category,
            sourceType = "LOCAL",
            energy = energy,
            fileSizeBytes = runCatching { file.length() }.getOrDefault(0L)
        )
    }

    fun scanDirectory(directory: File): List<DesktopTrack> {
        if (!directory.exists()) return emptyList()
        return fromFiles(directory.walkTopDown().maxDepth(6).asIterable())
    }

    fun findDuplicates(tracks: List<DesktopTrack>): List<List<DesktopTrack>> {
        val bySignature = tracks
            .groupBy { it.normalizedSignature }
            .filter { (sig, list) -> sig.length > 4 && list.size > 1 }
            .values
            .toList()

        val seenIds = bySignature.flatten().map { it.id }.toSet()
        val byTitleAndSize = tracks
            .filter { it.id !in seenIds && it.fileSizeBytes > 0L }
            .groupBy { "${it.title.lowercase(Locale.ROOT).trim()}#${it.fileSizeBytes / 4096}" }
            .filter { (_, list) -> list.size > 1 }
            .values
            .toList()

        return bySignature + byTitleAndSize
    }

    fun organizeByCategory(tracks: List<DesktopTrack>): Map<String, List<DesktopTrack>> =
        tracks.groupBy { it.category.ifBlank { "Mixed" } }

    fun organizeByMood(tracks: List<DesktopTrack>): Map<String, List<DesktopTrack>> =
        tracks.groupBy { it.mood.ifBlank { "Party" } }

    fun exportM3u8(tracks: List<DesktopTrack>, destination: File) {
        destination.parentFile?.mkdirs()
        val sb = StringBuilder("#EXTM3U\n")
        for (track in tracks) {
            val durSec = if (track.durationMs > 0) track.durationMs / 1000L else -1L
            sb.append("#EXTINF:$durSec,${track.artist} - ${track.title}\n")
            sb.append("${track.effectiveStreamUrl}\n")
        }
        destination.writeText(sb.toString(), Charsets.UTF_8)
    }

    fun importM3u8(file: File): List<DesktopTrack> {
        if (!file.isFile) return emptyList()
        val lines = file.readLines(Charsets.UTF_8)
        val result = mutableListOf<DesktopTrack>()
        var pendingArtist = "Imported Playlist"
        var pendingTitle = ""

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isBlank()) continue
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val info = line.substringAfter(",", "").trim()
                if (info.contains(" - ")) {
                    pendingArtist = info.substringBefore(" - ").trim()
                    pendingTitle = info.substringAfter(" - ").trim()
                } else {
                    pendingTitle = info
                }
            } else if (!line.startsWith("#")) {
                val isRemote = line.startsWith("http://", true) || line.startsWith("https://", true)
                if (!isRemote) {
                    val f = File(line)
                    if (f.isFile) {
                        result += buildTrackFromFile(f)
                        pendingTitle = ""
                        continue
                    }
                }
                val title = pendingTitle.ifBlank { line.substringAfterLast('/').substringBefore('?').ifBlank { "Track" } }
                val combined = "$pendingArtist $title"
                val bpm = estimateBpmFromNameOrHash(combined)
                result += DesktopTrack(
                    id = line,
                    title = title,
                    artist = pendingArtist,
                    pathOrUrl = line,
                    isRemote = isRemote,
                    bpm = bpm,
                    musicalKey = estimateCamelotKey(combined),
                    mood = inferInitialMood(combined, bpm),
                    category = inferCulturalCategory(combined),
                    sourceType = if (isRemote) "STREAM" else "LOCAL",
                    streamUrl = if (isRemote) line else ""
                )
                pendingTitle = ""
            }
        }
        return result.distinctBy { it.id }
    }

    fun estimateBpmFromNameOrHash(text: String): Float {
        val explicitBpm = Regex("\\b(6[0-9]|7[0-9]|8[0-9]|9[0-9]|1[0-7][0-9])\\s*bpm\\b", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        if (explicitBpm != null && explicitBpm in 60f..180f) return explicitBpm

        val lower = text.lowercase(Locale.ROOT)
        val base = when {
            lower.contains("workout") || lower.contains("gym") || lower.contains("festival") || lower.contains("حماس") -> 128f
            lower.contains("party") || lower.contains("dance") || lower.contains("club") || lower.contains("حفلة") || lower.contains("مهرجان") -> 124f
            lower.contains("afro") || lower.contains("sudan") || lower.contains("سودان") -> 112f
            lower.contains("chill") || lower.contains("lounge") || lower.contains("رايقة") -> 98f
            lower.contains("calm") || lower.contains("ambient") || lower.contains("هادئة") || lower.contains("حزين") -> 84f
            else -> 116f
        }
        val offset = (abs(text.hashCode()) % 13) - 6
        return (base + offset).coerceIn(72f, 165f)
    }

    fun estimateCamelotKey(text: String): String {
        val idx = abs(text.hashCode()) % camelotKeys.size
        return camelotKeys[idx]
    }

    fun areKeysCompatible(keyA: String, keyB: String): Boolean {
        if (keyA.isBlank() || keyB.isBlank()) return true
        if (keyA.equals(keyB, ignoreCase = true)) return true
        val numA = keyA.dropLast(1).toIntOrNull() ?: return true
        val modeA = keyA.last().uppercaseChar()
        val numB = keyB.dropLast(1).toIntOrNull() ?: return true
        val modeB = keyB.last().uppercaseChar()
        if (numA == numB && modeA != modeB) return true
        if (modeA == modeB) {
            val diff = abs(numA - numB)
            if (diff == 1 || diff == 11) return true
        }
        return false
    }

    fun inferCulturalCategory(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        val hasArabicScript = text.any { it in '\u0600'..'\u06FF' }
        val hasLatinLetters = text.any { it in 'a'..'z' || it in 'A'..'Z' }
        val isSudanese = lower.contains("sudan") || lower.contains("سودان") || lower.contains("خرطوم") ||
            lower.contains("طه سليمان") || lower.contains("انصاف") || lower.contains("مدني") ||
            lower.contains("حسين الصادق") || lower.contains("ندى القلعة") || lower.contains("بلقيس") ||
            lower.contains("محمد الوردي") || lower.contains("سيد خليفة") || lower.contains("مامون")
        val isAfro = lower.contains("afro") || lower.contains("amapiano") || lower.contains("burna") ||
            lower.contains("wizkid") || lower.contains("davido") || lower.contains("rema") ||
            lower.contains("tems") || lower.contains("ayra") || lower.contains("asake")
        val isClassic = lower.contains("classic") || lower.contains("oldies") || lower.contains("زمان") ||
            lower.contains("كلاسيك") || lower.contains("ام كلثوم") || lower.contains("عبد الحليم") ||
            lower.contains("فيروز") || lower.contains("وردي") || lower.contains("طرب") ||
            lower.contains("80s") || lower.contains("90s") || lower.contains("ذكريات")

        return when {
            isSudanese && hasArabicScript -> "Sudanese Arabic"
            isSudanese -> "Sudanese English"
            isAfro -> "Afro / Afrobeat"
            isClassic -> "Classic & Oldies"
            hasArabicScript && hasLatinLetters && (lower.contains("mix") || lower.contains("feat")) -> "Mixed Arabic & English"
            hasArabicScript -> "Arabic"
            else -> "English"
        }
    }

    fun inferInitialMood(text: String, bpm: Float): String {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("birthday") || lower.contains("عيد ميلاد") || lower.contains("ميلاد") -> "Birthday"
            lower.contains("wedding") || lower.contains("زفاف") || lower.contains("فرح") || lower.contains("أفراح") -> "Wedding"
            lower.contains("workout") || lower.contains("gym") || lower.contains("رياضة") -> "Workout"
            lower.contains("road") || lower.contains("سفر") || lower.contains("طريق") -> "Road Trip"
            lower.contains("late") || lower.contains("night") || lower.contains("ليل") -> "Late Night"
            lower.contains("oldies") || lower.contains("ذكريات") || lower.contains("زمان") -> "Oldies"
            lower.contains("romantic") || lower.contains("حب") || lower.contains("رومانسي") -> "Romantic"
            lower.contains("calm") || lower.contains("هادئ") || lower.contains("هدوء") -> "Calm"
            lower.contains("lounge") -> "Lounge"
            lower.contains("relax") || lower.contains("chill") || lower.contains("رايق") || lower.contains("روقان") -> "Relaxed"
            lower.contains("party") || lower.contains("حفلة") || lower.contains("رقص") || lower.contains("مهرجان") -> "Party"
            bpm >= 126f -> "Energetic"
            bpm >= 115f -> "Party"
            bpm <= 90f -> "Calm"
            else -> "Relaxed"
        }
    }

    fun inferEnergy(mood: String, bpm: Float): Float {
        val moodBoost = when (mood) {
            "Energetic", "Workout", "Party", "Wedding" -> 0.85f
            "Birthday", "Road Trip" -> 0.75f
            "Lounge", "Romantic", "Oldies" -> 0.50f
            "Relaxed", "Late Night" -> 0.40f
            "Calm" -> 0.25f
            else -> 0.55f
        }
        val bpmNorm = ((bpm - 70f) / 90f).coerceIn(0.15f, 0.98f)
        return ((moodBoost * 0.6f) + (bpmNorm * 0.4f)).coerceIn(0.1f, 1.0f)
    }
}
