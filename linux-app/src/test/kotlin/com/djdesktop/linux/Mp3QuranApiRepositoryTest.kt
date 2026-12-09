package com.djdesktop.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Mp3QuranApiRepositoryTest {
    @Test
    fun parsesReciterCodeAndNames() {
        val json = """{"data":[{"id":109,"code":"mahmoud-husary","name":"محمود خليل الحصري","name_latin":"Mahmoud Khalil Al-Hussary","recitation_count":5}]}"""
        val item = Mp3QuranApiRepository.parseReciters(json).single()
        assertEquals("mahmoud-husary", item.code)
        assertEquals("محمود خليل الحصري", item.nameAr)
        assertEquals("Mahmoud Khalil Al-Hussary", item.nameEn)
    }

    @Test
    fun parsesRecitationCodeStyleAndRiwayah() {
        val json = """{"data":[{"id":113,"code":"mahmoud-husary/r1","style":"murattal","riwayahs":[{"code":"hafs_an_asim","qiraah":"asim"}]}]}"""
        val item = Mp3QuranApiRepository.parseRecitations(json).single()
        assertEquals("mahmoud-husary/r1", item.code)
        assertEquals("murattal", item.style)
        assertEquals("hafs_an_asim", item.riwayah)
    }

    @Test
    fun parsesDirectOriginalMp3Url() {
        val json = """{"data":{"surah":1,"files":{"original":{"url":"https://cdn.mp3quran.net/audio/mahmoud-husary/r1/001.mp3"},"mp3_64":{"url":"https://cdn.mp3quran.net/audio/mahmoud-husary/r1/001-64k.mp3"}}}}"""
        assertTrue(Mp3QuranApiRepository.parseSurahAudioUrl(json).endsWith("/001.mp3"))
    }
}
