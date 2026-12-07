package com.djdesktop.linux

import java.io.File
import java.util.UUID
import javax.sound.sampled.AudioSystem

data class DesktopTrack(
    val id: String,
    val location: String,
    val title: String,
    val artist: String = "Unknown Artist",
    val durationMs: Long = 0L,
    val isRemote: Boolean = false
) {
    val fileName: String get() = location.substringAfterLast('/').substringAfterLast('\\')
}

object DesktopLibrary {
    private val supportedExtensions = setOf(
        "mp3", "wav", "aiff", "aif", "au", "ogg", "oga", "flac"
    )

    fun scanFiles(files: List<File>): List<DesktopTrack> =
        files.filter { it.isFile && it.extension.lowercase() in supportedExtensions }
            .mapNotNull(::fromFile)
            .distinctBy { it.location }

    fun scanFolder(root: File, maxDepth: Int = 12): List<DesktopTrack> {
        if (!root.exists() || !root.isDirectory) return emptyList()
        val result = ArrayList<DesktopTrack>()
        val stack = ArrayDeque<Pair<File, Int>>()
        stack.add(root to 0)
        while (stack.isNotEmpty()) {
            val (directory, depth) = stack.removeLast()
            if (depth > maxDepth) continue
            val children = runCatching { directory.listFiles()?.sortedBy { it.name.lowercase() } }
                .getOrNull() ?: continue
            for (child in children) {
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) stack.add(child to depth + 1)
                else if (child.extension.lowercase() in supportedExtensions) {
                    fromFile(child)?.let(result::add)
                }
            }
        }
        return result.distinctBy { it.location }.sortedBy { it.title.lowercase() }
    }

    fun fromFile(file: File): DesktopTrack? {
        if (!file.isFile || !file.canRead()) return null
        val duration = runCatching {
            val format = AudioSystem.getAudioFileFormat(file).format
            val frameLength = AudioSystem.getAudioFileFormat(file).frameLength
            if (frameLength > 0 && format.frameRate > 0f) {
                (frameLength * 1000.0 / format.frameRate).toLong()
            } else 0L
        }.getOrDefault(0L)
        val stem = file.nameWithoutExtension
        val artist = if (stem.contains(" - ")) stem.substringBefore(" - ").trim() else "Unknown Artist"
        val title = if (stem.contains(" - ")) stem.substringAfter(" - ").trim() else stem
        return DesktopTrack(
            id = file.absolutePath.hashCode().toString(),
            location = file.absolutePath,
            title = title.ifBlank { stem },
            artist = artist,
            durationMs = duration
        )
    }

    fun remote(url: String, title: String): DesktopTrack =
        DesktopTrack(
            id = UUID.randomUUID().toString(),
            location = url.trim(),
            title = title.ifBlank { "Live Stream" },
            artist = "Internet Stream",
            durationMs = 0L,
            isRemote = true
        )
}
