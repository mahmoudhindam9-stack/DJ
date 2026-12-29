package com.djdesktop.linux

import java.io.File
import java.io.IOException
import java.net.URI
import java.net.HttpURLConnection
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Linux Desktop YouTube Audio & MP3 Extraction Engine using yt-dlp / ffmpeg / python3.
 */
object DesktopYouTubeEngine {

    fun isYouTubeUrl(input: String): Boolean {
        val lower = input.trim().lowercase(Locale.ROOT)
        return lower.contains("youtube.com/") || lower.contains("youtu.be/") || lower.contains("music.youtube.com/")
    }

    suspend fun resolveYouTubeAudioStreamUrl(youtubeUrl: String): String = withContext(Dispatchers.IO) {
        val cleaned = youtubeUrl.trim()
        if (!isYouTubeUrl(cleaned)) {
            throw IOException("Invalid YouTube URL: $cleaned")
        }

        // Try yt-dlp first if available
        val ytDlpPath = findExecutable("yt-dlp") ?: findExecutable("youtube-dl")
        if (ytDlpPath != null) {
            val streamUrl = runCatching {
                val proc = ProcessBuilder(ytDlpPath, "-g", "-f", "bestaudio[ext=m4a]/bestaudio/best", cleaned)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
                val output = proc.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
                if (proc.waitFor(12, TimeUnit.SECONDS) && proc.exitValue() == 0 && output.startsWith("http", true)) {
                    output.lines().firstOrNull { it.startsWith("http", true) }
                } else null
            }.getOrNull()
            if (!streamUrl.isNullOrBlank()) return@withContext streamUrl
        }

        // Try python3 -m yt_dlp
        val pyDlpStream = runCatching {
            val proc = ProcessBuilder("python3", "-m", "yt_dlp", "-g", "-f", "bestaudio", cleaned)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            val output = proc.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
            if (proc.waitFor(15, TimeUnit.SECONDS) && proc.exitValue() == 0 && output.startsWith("http", true)) {
                output.lines().firstOrNull { it.startsWith("http", true) }
            } else null
        }.getOrNull()
        if (!pyDlpStream.isNullOrBlank()) return@withContext pyDlpStream

        // Fallback: OEmbed title & direct yt-dlp extraction or throw descriptive error
        throw IOException("Could not extract YouTube audio stream. Ensure 'yt-dlp' and 'ffmpeg' are installed (run: pip install --user yt-dlp).")
    }

    suspend fun downloadYouTubeAsMp3(youtubeUrl: String, outputDir: File = File(System.getProperty("user.home"), "Music/DJ-Downloads")): File? = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val cleaned = youtubeUrl.trim()
        if (!isYouTubeUrl(cleaned)) {
            throw IOException("Invalid YouTube URL: $cleaned")
        }

        val ytDlpPath = findExecutable("yt-dlp") ?: findExecutable("youtube-dl")
        val usePythonModule = ytDlpPath == null

        val cmd = buildList {
            if (usePythonModule) {
                add("python3")
                add("-m")
                add("yt_dlp")
            } else {
                add(ytDlpPath!!)
            }
            add("-x")
            add("--audio-format")
            add("mp3")
            add("--audio-quality")
            add("0")
            add("-o")
            add(File(outputDir, "%(title)s [%(id)s].%(ext)s").absolutePath)
            add(cleaned)
        }

        val logFile = File(outputDir, "ytdlp_download_${System.currentTimeMillis()}.log")
        val process = ProcessBuilder(cmd)
            .redirectOutput(logFile)
            .redirectErrorStream(true)
            .start()

        val finished = process.waitFor(120, TimeUnit.SECONDS)
        if (!finished || process.exitValue() != 0) {
            runCatching { process.destroyForcibly() }
            val logText = runCatching { logFile.readText(Charsets.UTF_8).takeLast(400) }.getOrDefault("")
            throw IOException("YouTube MP3 download failed: $logText")
        }

        // Find the most recently modified .mp3 file in outputDir
        val downloadedMp3 = outputDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".mp3", true) }
            ?.maxByOrNull { it.lastModified() }
            ?: throw IOException("Download completed but MP3 file was not found in ${outputDir.absolutePath}")

        downloadedMp3
    }

    suspend fun fetchYouTubeMetadata(youtubeUrl: String): DesktopTrack = withContext(Dispatchers.IO) {
        val cleaned = youtubeUrl.trim()
        var title = "YouTube Live Track"
        var artist = "YouTube Creator"
        var durationMs = 0L

        // Try yt-dlp --print json
        val ytDlpPath = findExecutable("yt-dlp") ?: findExecutable("youtube-dl")
        val jsonOutput = runCatching {
            val cmd = if (ytDlpPath != null) {
                listOf(ytDlpPath, "--dump-json", "--no-download", cleaned)
            } else {
                listOf("python3", "-m", "yt_dlp", "--dump-json", "--no-download", cleaned)
            }
            val proc = ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            val text = proc.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (proc.waitFor(10, TimeUnit.SECONDS) && proc.exitValue() == 0) text else ""
        }.getOrDefault("")

        if (jsonOutput.isNotBlank()) {
            val tMatch = Regex(""""title"\s*:\s*"((?:\\.|[^"\\])*)"""").find(jsonOutput)?.groupValues?.get(1)?.replace("\\\"", "\"")
            val aMatch = Regex(""""uploader"\s*:\s*"((?:\\.|[^"\\])*)"""").find(jsonOutput)?.groupValues?.get(1)?.replace("\\\"", "\"")
                ?: Regex(""""artist"\s*:\s*"((?:\\.|[^"\\])*)"""").find(jsonOutput)?.groupValues?.get(1)?.replace("\\\"", "\"")
            val durMatch = Regex(""""duration"\s*:\s*([0-9.]+)""").find(jsonOutput)?.groupValues?.get(1)?.toDoubleOrNull()

            if (!tMatch.isNullOrBlank()) title = tMatch
            if (!aMatch.isNullOrBlank()) artist = aMatch
            if (durMatch != null && durMatch > 0) durationMs = (durMatch * 1000L).toLong()
        }

        val resolvedStreamUrl = resolveYouTubeAudioStreamUrl(cleaned)
        DesktopTrack(
            id = "youtube:" + cleaned.hashCode(),
            title = "▶ " + title,
            artist = artist,
            album = "YouTube",
            pathOrUrl = resolvedStreamUrl,
            isRemote = true,
            durationMs = durationMs,
            category = "YouTube Live",
            mood = "DJ Stream",
            sourceType = "YOUTUBE",
            streamUrl = resolvedStreamUrl,
            downloadUrl = cleaned
        )
    }

    private fun findExecutable(name: String): String? {
        val paths = System.getenv("PATH")?.split(File.pathSeparator) ?: emptyList()
        for (dir in paths) {
            val file = File(dir, name)
            if (file.isFile && file.canExecute()) return file.absolutePath
        }
        val userHome = System.getProperty("user.home")
        if (userHome != null) {
            val localBin = File(userHome, ".local/bin/$name")
            if (localBin.isFile && localBin.canExecute()) return localBin.absolutePath
        }
        return null
    }
}
