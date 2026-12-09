package com.djdesktop.linux

import java.io.File
import java.util.prefs.Preferences

data class AppPreferencesState(
    val isDarkTheme: Boolean = true,
    val accentColorName: String = "Electric Blue",
    val isArabic: Boolean = true,
    val compactMode: Boolean = false,
    val fullScreenMode: Boolean = false,
    val masterOutputDevice: String = "",
    val cueOutputDevice: String = "",
    val audioBufferMs: Int = 180,
    val audioQualityMode: String = "High (44.1 kHz / 16-bit Stereo)",
    val autoDjEnabled: Boolean = false,
    val autoTransitionSeconds: Int = 6,
    val crossfaderCurve: String = "Equal Power",
    val activeProfileId: String = "club_pro",
    val pinnedSearchInToolbar: Boolean = true,
    val pinnedThemeInToolbar: Boolean = true,
    val pinnedLanguageInToolbar: Boolean = true,
    val pinnedDeviceInToolbar: Boolean = true,
    val pinnedUpdaterInToolbar: Boolean = true,
    val visibleLibraryColumns: Set<String> = setOf("Title", "Artist", "Category", "Mood", "BPM", "Key")
)

data class SessionRecoverySnapshot(
    val lastPage: String = "LIBRARY",
    val deckAPath: String = "",
    val deckAPositionMs: Long = 0L,
    val deckBPath: String = "",
    val deckBPositionMs: Long = 0L,
    val masterVolume: Float = 0.85f,
    val crossfader: Float = 0.5f,
    val eqPreset: String = "Flat"
)

class DesktopLibraryStore {
    private val prefs = Preferences.userNodeForPackage(DesktopLibraryStore::class.java)
    private val appDataDir: File = File(
        System.getProperty("user.home"),
        ".local/share/dj-desktop-studio"
    ).apply { mkdirs() }

    fun getAppDataDirectory(): File = appDataDir

    fun loadTracks(): List<DesktopTrack> {
        val raw = prefs.get("library_paths", "")
        if (raw.isBlank()) return emptyList()
        val files = raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map(::File)
            .toList()
        return DesktopLibrary.fromFiles(files)
    }

    fun saveTracks(tracks: List<DesktopTrack>) {
        val serialized = tracks
            .asSequence()
            .filterNot { it.isRemote }
            .map { it.pathOrUrl }
            .distinct()
            .take(1500)
            .joinToString("\n")
        prefs.put("library_paths", serialized)
    }

    fun loadFavorites(): Set<String> =
        prefs.get("favorite_paths", "")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    fun saveFavorites(paths: Set<String>) {
        prefs.put("favorite_paths", paths.take(1500).joinToString("\n"))
    }

    fun loadOnlineFavorites(): List<DesktopTrack> {
        val file = File(appDataDir, "online_favorites.tsv")
        if (!file.isFile) return emptyList()
        return runCatching {
            file.readLines(Charsets.UTF_8)
                .mapNotNull { line -> parseTrackLine(line) }
        }.getOrDefault(emptyList())
    }

    fun saveOnlineFavorites(tracks: List<DesktopTrack>) {
        val file = File(appDataDir, "online_favorites.tsv")
        runCatching {
            file.writeText(
                tracks.distinctBy { it.id }.take(500).joinToString("\n") { formatTrackLine(it) },
                Charsets.UTF_8
            )
        }
    }

    fun loadRecentlyPlayed(): List<DesktopTrack> {
        val file = File(appDataDir, "recently_played.tsv")
        if (!file.isFile) return emptyList()
        return runCatching {
            file.readLines(Charsets.UTF_8)
                .mapNotNull { line -> parseTrackLine(line) }
        }.getOrDefault(emptyList())
    }

    fun recordRecentlyPlayed(track: DesktopTrack) {
        val existing = loadRecentlyPlayed().filterNot { it.id == track.id }
        val updated = listOf(track) + existing
        val file = File(appDataDir, "recently_played.tsv")
        runCatching {
            file.writeText(
                updated.take(100).joinToString("\n") { formatTrackLine(it) },
                Charsets.UTF_8
            )
        }
    }

    fun loadPlaylists(): List<DesktopPlaylist> {
        val file = File(appDataDir, "playlists.db")
        if (!file.isFile) return emptyList()
        return runCatching {
            file.readLines(Charsets.UTF_8).mapNotNull { line ->
                val parts = line.split("\t")
                if (parts.size < 4) null
                else DesktopPlaylist(
                    id = parts[0],
                    name = parts[1],
                    category = parts[2],
                    trackPaths = parts[3].split("|").filter { it.isNotBlank() }
                )
            }
        }.getOrDefault(emptyList())
    }

    fun savePlaylists(playlists: List<DesktopPlaylist>) {
        val file = File(appDataDir, "playlists.db")
        runCatching {
            val content = playlists.joinToString("\n") { pl ->
                listOf(
                    pl.id.replace("\t", " "),
                    pl.name.replace("\t", " "),
                    pl.category.replace("\t", " "),
                    pl.trackPaths.joinToString("|")
                ).joinToString("\t")
            }
            file.writeText(content, Charsets.UTF_8)
        }
    }

    fun loadCustomMoods(): List<CustomMoodDefinition> {
        val file = File(appDataDir, "custom_moods.tsv")
        if (!file.isFile) return emptyList()
        return runCatching {
            file.readLines(Charsets.UTF_8).mapNotNull { line ->
                val p = line.split("\t")
                if (p.size < 7) null
                else CustomMoodDefinition(
                    id = p[0],
                    nameEn = p[1],
                    nameAr = p[2],
                    keywords = p[3].split(",").map { it.trim() }.filter { it.isNotBlank() },
                    targetMinBpm = p[4].toFloatOrNull() ?: 85f,
                    targetMaxBpm = p[5].toFloatOrNull() ?: 135f,
                    preferredCategory = p[6]
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomMoods(moods: List<CustomMoodDefinition>) {
        val file = File(appDataDir, "custom_moods.tsv")
        runCatching {
            file.writeText(
                moods.joinToString("\n") { m ->
                    listOf(
                        m.id,
                        m.nameEn.replace("\t", " "),
                        m.nameAr.replace("\t", " "),
                        m.keywords.joinToString(","),
                        m.targetMinBpm.toString(),
                        m.targetMaxBpm.toString(),
                        m.preferredCategory
                    ).joinToString("\t")
                },
                Charsets.UTF_8
            )
        }
    }

    fun loadHotCues(trackId: String): List<HotCuePoint> {
        val key = "cues_${trackId.hashCode()}"
        val raw = prefs.get(key, "")
        if (raw.isBlank()) return emptyList()
        return raw.split(";").mapNotNull { item ->
            val p = item.split(":")
            if (p.size < 4) null
            else HotCuePoint(
                index = p[0].toIntOrNull() ?: 0,
                label = p[1],
                positionMs = p[2].toLongOrNull() ?: 0L,
                colorHex = p[3].toLongOrNull() ?: 0xFF3E8BFFFF
            )
        }
    }

    fun saveHotCues(trackId: String, cues: List<HotCuePoint>) {
        val key = "cues_${trackId.hashCode()}"
        val raw = cues.joinToString(";") { "${it.index}:${it.label.replace(":", "")}:${it.positionMs}:${it.colorHex}" }
        prefs.put(key, raw)
    }

    fun loadAppPreferences(): AppPreferencesState {
        val colsRaw = prefs.get("visible_cols", "Title,Artist,Category,Mood,BPM,Key")
        return AppPreferencesState(
            isDarkTheme = prefs.getBoolean("dark_theme", true),
            accentColorName = prefs.get("accent_color", "Electric Blue"),
            isArabic = prefs.getBoolean("is_arabic", true),
            compactMode = prefs.getBoolean("compact_mode", false),
            fullScreenMode = prefs.getBoolean("fullscreen_mode", false),
            masterOutputDevice = prefs.get("master_device", ""),
            cueOutputDevice = prefs.get("cue_device", ""),
            audioBufferMs = prefs.getInt("audio_buffer_ms", 180).coerceIn(80, 350),
            audioQualityMode = prefs.get("audio_quality", "High (44.1 kHz / 16-bit Stereo)"),
            autoDjEnabled = prefs.getBoolean("auto_dj_enabled", false),
            autoTransitionSeconds = prefs.getInt("auto_transition_sec", 6),
            crossfaderCurve = prefs.get("crossfader_curve", "Equal Power"),
            activeProfileId = prefs.get("active_profile_id", "club_pro"),
            pinnedSearchInToolbar = prefs.getBoolean("pin_search", true),
            pinnedThemeInToolbar = prefs.getBoolean("pin_theme", true),
            pinnedLanguageInToolbar = prefs.getBoolean("pin_lang", true),
            pinnedDeviceInToolbar = prefs.getBoolean("pin_device", true),
            pinnedUpdaterInToolbar = prefs.getBoolean("pin_updater", true),
            visibleLibraryColumns = colsRaw.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
        )
    }

    fun saveAppPreferences(state: AppPreferencesState) {
        prefs.putBoolean("dark_theme", state.isDarkTheme)
        prefs.put("accent_color", state.accentColorName)
        prefs.putBoolean("is_arabic", state.isArabic)
        prefs.putBoolean("compact_mode", state.compactMode)
        prefs.putBoolean("fullscreen_mode", state.fullScreenMode)
        prefs.put("master_device", state.masterOutputDevice)
        prefs.put("cue_device", state.cueOutputDevice)
        prefs.putInt("audio_buffer_ms", state.audioBufferMs)
        prefs.put("audio_quality", state.audioQualityMode)
        prefs.putBoolean("auto_dj_enabled", state.autoDjEnabled)
        prefs.putInt("auto_transition_sec", state.autoTransitionSeconds)
        prefs.put("crossfader_curve", state.crossfaderCurve)
        prefs.put("active_profile_id", state.activeProfileId)
        prefs.putBoolean("pin_search", state.pinnedSearchInToolbar)
        prefs.putBoolean("pin_theme", state.pinnedThemeInToolbar)
        prefs.putBoolean("pin_lang", state.pinnedLanguageInToolbar)
        prefs.putBoolean("pin_device", state.pinnedDeviceInToolbar)
        prefs.putBoolean("pin_updater", state.pinnedUpdaterInToolbar)
        prefs.put("visible_cols", state.visibleLibraryColumns.joinToString(","))
    }

    fun saveSessionRecovery(snapshot: SessionRecoverySnapshot) {
        prefs.put("session_last_page", snapshot.lastPage)
        prefs.put("session_deck_a_path", snapshot.deckAPath)
        prefs.putLong("session_deck_a_pos", snapshot.deckAPositionMs)
        prefs.put("session_deck_b_path", snapshot.deckBPath)
        prefs.putLong("session_deck_b_pos", snapshot.deckBPositionMs)
        prefs.putFloat("session_master_vol", snapshot.masterVolume)
        prefs.putFloat("session_crossfader", snapshot.crossfader)
        prefs.put("session_eq_preset", snapshot.eqPreset)
    }

    fun loadSessionRecovery(): SessionRecoverySnapshot = SessionRecoverySnapshot(
        lastPage = prefs.get("session_last_page", "LIBRARY"),
        deckAPath = prefs.get("session_deck_a_path", ""),
        deckAPositionMs = prefs.getLong("session_deck_a_pos", 0L),
        deckBPath = prefs.get("session_deck_b_path", ""),
        deckBPositionMs = prefs.getLong("session_deck_b_pos", 0L),
        masterVolume = prefs.getFloat("session_master_vol", 0.85f),
        crossfader = prefs.getFloat("session_crossfader", 0.5f),
        eqPreset = prefs.get("session_eq_preset", "Flat")
    )

    fun createFullLibraryBackup(backupFile: File = File(appDataDir, "library_backup.json")): File {
        backupFile.parentFile?.mkdirs()
        val tracks = loadTracks()
        val favorites = loadFavorites()
        val playlists = loadPlaylists()
        val json = buildString {
            append("{\n")
            append("  \"timestamp\": ${System.currentTimeMillis()},\n")
            append("  \"trackPaths\": [\n")
            tracks.forEachIndexed { idx, t ->
                append("    \"${escapeJson(t.pathOrUrl)}\"${if (idx < tracks.lastIndex) "," else ""}\n")
            }
            append("  ],\n")
            append("  \"favoritePaths\": [\n")
            val favList = favorites.toList()
            favList.forEachIndexed { idx, p ->
                append("    \"${escapeJson(p)}\"${if (idx < favList.lastIndex) "," else ""}\n")
            }
            append("  ],\n")
            append("  \"playlistCount\": ${playlists.size}\n")
            append("}\n")
        }
        backupFile.writeText(json, Charsets.UTF_8)
        return backupFile
    }

    fun restoreFullLibraryBackup(backupFile: File = File(appDataDir, "library_backup.json")): Boolean {
        if (!backupFile.isFile) return false
        return runCatching {
            val content = backupFile.readText(Charsets.UTF_8)
            val trackSection = content.substringAfter("\"trackPaths\":", "").substringBefore("]", "")
            val paths = Regex("\"([^\"]+)\"").findAll(trackSection)
                .map { unescapeJson(it.groupValues[1]) }
                .filter { it.isNotBlank() }
                .map(::File)
                .toList()
            val tracks = DesktopLibrary.fromFiles(paths)
            if (tracks.isNotEmpty()) {
                saveTracks(tracks)
            }
            true
        }.getOrDefault(false)
    }

    fun clear() {
        prefs.remove("library_paths")
        prefs.remove("favorite_paths")
    }

    private fun formatTrackLine(t: DesktopTrack): String = listOf(
        t.id.replace("\t", " "),
        t.title.replace("\t", " "),
        t.artist.replace("\t", " "),
        t.pathOrUrl.replace("\t", " "),
        t.isRemote.toString(),
        t.category.replace("\t", " "),
        t.mood.replace("\t", " "),
        t.sourceType.replace("\t", " "),
        t.streamUrl.replace("\t", " "),
        t.bpm.toString(),
        t.musicalKey.replace("\t", " ")
    ).joinToString("\t")

    private fun parseTrackLine(line: String): DesktopTrack? {
        val p = line.split("\t")
        if (p.size < 9) return null
        return DesktopTrack(
            id = p[0],
            title = p[1],
            artist = p[2],
            pathOrUrl = p[3],
            isRemote = p[4].toBoolean(),
            category = p[5],
            mood = p[6],
            sourceType = p[7],
            streamUrl = p[8],
            bpm = p.getOrNull(9)?.toFloatOrNull() ?: 120f,
            musicalKey = p.getOrNull(10).orEmpty()
        )
    }

    private fun escapeJson(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun unescapeJson(s: String): String =
        s.replace("\\\"", "\"").replace("\\\\", "\\")
}
