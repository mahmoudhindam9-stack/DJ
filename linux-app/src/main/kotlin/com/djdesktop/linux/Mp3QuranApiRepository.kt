package com.djdesktop.linux

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

data class Mp3QuranReciter(val code: String, val nameAr: String, val nameEn: String)

data class Mp3QuranRecitation(val code: String, val style: String, val riwayah: String) {
    val label: String
        get() = buildList {
            if (style.isNotBlank()) add(style.replaceFirstChar { it.uppercase(Locale.ROOT) })
            if (riwayah.isNotBlank()) add(riwayah.replace('_', ' '))
        }.joinToString(" • ").ifBlank { code }
}

/** Keyless MP3Quran v4 client. Stable resource codes are stored instead of numeric IDs. */
object Mp3QuranApiRepository {
    private const val BASE_URL = "https://api.mp3quran.net/v4"

    fun loadReciters(): List<Mp3QuranReciter> =
        parseReciters(fetchJson("$BASE_URL/reciters?all=true&locale=ar"))

    fun loadRecitations(reciterCode: String): List<Mp3QuranRecitation> =
        parseRecitations(fetchJson("$BASE_URL/recitations?reciter=${encodeQuery(reciterCode)}&all=true&locale=ar"))

    fun buildSurahTrack(
        reciter: Mp3QuranReciter,
        recitation: Mp3QuranRecitation,
        surah: QuranSurahEntry
    ): DesktopTrack {
        val codePath = recitation.code.split('/').joinToString("/") { encodePathSegment(it) }
        val url = parseSurahAudioUrl(fetchJson("$BASE_URL/recitations/$codePath/surahs/${surah.number}"))
        return DesktopTrack(
            id = "quran:${recitation.code}:${surah.paddedCode}",
            title = "${surah.nameAr} (${surah.nameEn})",
            artist = "${reciter.nameAr} • ${recitation.label}",
            pathOrUrl = url,
            isRemote = true,
            album = "القرآن الكريم • Holy Quran",
            bpm = 72f,
            musicalKey = "1A",
            mood = "Calm",
            category = "Quran",
            sourceType = "QURAN",
            energy = 0.2f,
            streamUrl = url,
            downloadUrl = url
        )
    }

    internal fun parseReciters(json: String): List<Mp3QuranReciter> {
        val data = JSONObject(json).optJSONArray("data") ?: return emptyList()
        return buildList {
            for (index in 0 until data.length()) {
                val item = data.optJSONObject(index) ?: continue
                val code = item.optString("code").trim()
                if (code.isBlank()) continue
                val nameAr = item.optString("name").trim().ifBlank { code }
                val nameEn = item.optString("name_latin").trim().ifBlank { nameAr }
                add(Mp3QuranReciter(code, nameAr, nameEn))
            }
        }.distinctBy { it.code }
    }

    internal fun parseRecitations(json: String): List<Mp3QuranRecitation> {
        val data = JSONObject(json).optJSONArray("data") ?: return emptyList()
        return buildList {
            for (index in 0 until data.length()) {
                val item = data.optJSONObject(index) ?: continue
                val code = item.optString("code").trim()
                if (code.isBlank()) continue
                val style = item.optString("style").trim()
                val riwayah = item.optJSONArray("riwayahs")?.optJSONObject(0)?.optString("code")?.trim().orEmpty()
                add(Mp3QuranRecitation(code, style, riwayah))
            }
        }.distinctBy { it.code }
    }

    internal fun parseSurahAudioUrl(json: String): String {
        val data = JSONObject(json).optJSONObject("data") ?: throw IOException("MP3Quran response did not contain surah data")
        val files = data.optJSONObject("files") ?: throw IOException("MP3Quran response did not contain audio files")
        val url = files.optJSONObject("original")?.optString("url")?.trim().orEmpty()
            .ifBlank { files.optJSONObject("mp3_64")?.optString("url")?.trim().orEmpty() }
        if (!url.startsWith("https://", true) && !url.startsWith("http://", true)) {
            throw IOException("MP3Quran did not return a playable MP3 URL for this surah")
        }
        return url
    }

    private fun fetchJson(url: String): String {
        val connection = (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "DJ-Linux-Quran/4.1.4")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Language", "ar,en;q=0.8")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                val body = runCatching { connection.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                val message = runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull().orEmpty()
                throw IOException("MP3Quran API HTTP $code: ${message.ifBlank { body.take(160) }}")
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun encodeQuery(value: String): String = URLEncoder.encode(value, "UTF-8")
    private fun encodePathSegment(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
