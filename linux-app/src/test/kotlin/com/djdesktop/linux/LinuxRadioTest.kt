package com.djdesktop.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinuxRadioTest {

    @Test
    fun parsesResolvedAndFallbackRadioStreamUrls() {
        val json = """
            [
              {
                "stationuuid": "station-eg-001",
                "name": "Cairo FM",
                "url_resolved": "https://stream.example.test/cairo.mp3",
                "url": "http://backup.example.test/cairo.mp3",
                "tags": "egypt, arabic, news",
                "codec": "MP3",
                "bitrate": 128,
                "countrycode": "EG"
              }
            ]
        """.trimIndent()

        val station = RadioBrowserRepository.parseStationsJson(json).single()

        assertEquals("station-eg-001", station.id)
        assertEquals("Cairo FM", station.name)
        assertEquals("https://stream.example.test/cairo.mp3", station.streamUrls[0])
        assertEquals("http://backup.example.test/cairo.mp3", station.streamUrls[1])
        assertEquals("EG", station.countryCode)
        assertEquals(128, station.bitrate)
        assertEquals("MP3", station.codec)
        assertEquals("Radio", station.toDesktopTrack().category)
        assertTrue(station.toDesktopTrack().isRemote)
    }

    @Test
    fun ignoresRadioDirectoryRowsWithoutHttpStreamUrls() {
        val json = """
            [
              {
                "stationuuid": "invalid",
                "name": "No stream",
                "url_resolved": "",
                "url": "file:///tmp/audio.mp3",
                "countrycode": "EG"
              },
              {
                "stationuuid": "valid",
                "name": "Valid Stream",
                "url_resolved": "https://stream.example.test/live",
                "url": "",
                "countrycode": "SS"
              }
            ]
        """.trimIndent()

        val stations = RadioBrowserRepository.parseStationsJson(json)

        assertEquals(1, stations.size)
        assertEquals("valid", stations.single().id)
        assertEquals("SS", stations.single().countryCode)
    }

    @Test
    fun deduplicatesStationsAcrossDirectoryMirrors() {
        val json = """
            [
              {
                "stationuuid": "same-id",
                "name": "Radio One",
                "url_resolved": "https://one.example.test/live",
                "countrycode": "EG"
              },
              {
                "stationuuid": "same-id",
                "name": "Radio One Mirror",
                "url_resolved": "https://mirror.example.test/live",
                "countrycode": "EG"
              },
              {
                "stationuuid": "other-id",
                "name": "RADIO ONE",
                "url_resolved": "https://one.example.test/live",
                "countrycode": "EG"
              }
            ]
        """.trimIndent()

        val stations = RadioBrowserRepository.parseStationsJson(json)

        assertEquals(1, stations.size)
        assertEquals("same-id", stations.single().id)
    }

    @Test
    fun updaterComparesFullBuildVersionSoInstalledReleaseIsNotOfferedAgain() {
        assertTrue(LinuxAutoUpdater.compareLinuxVersions("4.1.2.31", "4.1.2.30") > 0)
        assertEquals(0, LinuxAutoUpdater.compareLinuxVersions("android-linux-v4.1.2.31", "4.1.2.31"))
        assertFalse(LinuxAutoUpdater.compareLinuxVersions("4.1.2.30", "4.1.2.31") > 0)
    }
    @Test
    fun onlyRadioTracksUseTheDedicatedIcyTransport() {
        val radio = DesktopTrack(
            id = "radio:1",
            title = "Live station",
            artist = "Radio",
            pathOrUrl = "https://radio.example.test/live",
            isRemote = true,
            category = "Radio",
            sourceType = "RADIO"
        )
        val onlineMusic = DesktopTrack(
            id = "online:1",
            title = "Online song",
            artist = "Artist",
            pathOrUrl = "https://music.example.test/song.mp3",
            isRemote = true,
            category = "Mixed",
            sourceType = "ONLINE"
        )

        assertTrue(usesRadioSpecificHttpTransport(radio))
        assertFalse(usesRadioSpecificHttpTransport(onlineMusic))
    }


    @Test
    fun ignoresHlsAndKnownUnsupportedRadioCodecs() {
        val json = """
            [
              {"stationuuid":"mp3-ok","name":"MP3 station","url_resolved":"https://stream.example.test/live.mp3","codec":"MP3","bitrate":128,"hls":false,"countrycode":"SS"},
              {"stationuuid":"aac-no","name":"AAC station","url_resolved":"https://stream.example.test/live.aac","codec":"AAC","hls":false,"countrycode":"SS"},
              {"stationuuid":"hls-no","name":"HLS station","url_resolved":"https://stream.example.test/index.m3u8","codec":"MP3","hls":true,"countrycode":"SS"}
            ]
        """.trimIndent()

        val stations = RadioBrowserRepository.parseStationsJson(json)
        assertEquals(1, stations.size)
        assertEquals("mp3-ok", stations.single().id)

        val extendedStations = RadioBrowserRepository.parseStationsJson(json, allowExtendedCodecs = true)
        assertEquals(3, extendedStations.size)
        assertEquals("mp3-ok", extendedStations.first().id)
    }

    @Test
    fun extractsFirstPlayableStreamUrlFromM3uPlsAndXspfPlaylists() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1,Cairo Radio
            https://stream.example.test/cairo.mp3
        """.trimIndent()
        assertEquals("https://stream.example.test/cairo.mp3", extractFirstStreamUrlFromPlaylistText(m3u))

        val pls = """
            [playlist]
            NumberOfEntries=1
            File1=http://radio.example.test:8000/live
            Title1=Live Radio
        """.trimIndent()
        assertEquals("http://radio.example.test:8000/live", extractFirstStreamUrlFromPlaylistText(pls))

        val xspf = """
            <playlist><trackList><track><location>https://xspf.example.test/audio.ogg</location></track></trackList></playlist>
        """.trimIndent()
        assertEquals("https://xspf.example.test/audio.ogg", extractFirstStreamUrlFromPlaylistText(xspf))
    }

}
