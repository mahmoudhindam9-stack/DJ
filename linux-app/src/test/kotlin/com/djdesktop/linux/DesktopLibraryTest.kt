package com.djdesktop.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import kotlin.math.abs

class DesktopLibraryTest {

    @Test
    fun `fromFiles keeps only supported audio files and infers metadata`() {
        val dir = Files.createTempDirectory("dj-desktop-library-test").toFile()
        try {
            val mp3 = dir.resolve("عمرو دياب - حبيبي يا نور العين.mp3").apply { writeText("stub-audio-1") }
            val flac = dir.resolve("Burna Boy - Lagos Afrobeat Party 122bpm.flac").apply { writeText("stub-audio-2") }
            val txt = dir.resolve("notes.txt").apply { writeText("ignore") }

            val tracks = DesktopLibrary.fromFiles(listOf(txt, flac, mp3))

            assertEquals(2, tracks.size)
            val afrobeat = tracks.first { it.title.contains("Lagos") }
            assertEquals("Burna Boy", afrobeat.artist)
            assertEquals("Afro / Afrobeat", afrobeat.category)
            assertEquals(122f, afrobeat.bpm, 0.1f)

            val arabic = tracks.first { it.artist.contains("عمرو") }
            assertEquals("Arabic", arabic.category)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `equalizer state clamps gain values and evaluates composite frequency response`() {
        DesktopEqualizerState.applyPreset("Flat")
        val flatBassDb = DesktopEqualizerState.evaluateFrequencyResponseDb(62f)
        assertEquals(0f, flatBassDb, 0.5f)

        DesktopEqualizerState.setBand(0, 18f)
        DesktopEqualizerState.setBand(1, 10f)
        DesktopEqualizerState.setBand(2, -16f)

        assertEquals(15f, DesktopEqualizerState.bandsDb.value[0], 0.001f)
        assertEquals(-15f, DesktopEqualizerState.bandsDb.value[2], 0.001f)
        val boostedSubDb = DesktopEqualizerState.evaluateFrequencyResponseDb(31f)
        assertTrue("Expected boosted response at 31 Hz, got $boostedSubDb", boostedSubDb > 6f)
        DesktopEqualizerState.applyPreset("Flat")
    }

    @Test
    fun `real-time stereo DSP chain genuinely processes PCM samples across all effects`() {
        DesktopEqualizerState.applyPreset("Bass Boost")
        DesktopEqualizerState.updateFx(DspTarget.MASTER) {
            it.copy(
                preampDb = 2f,
                reverbEnabled = true,
                reverbRoomSize = 0.75f,
                reverbWetMix = 0.35f,
                flangerEnabled = true,
                flangerMix = 0.4f,
                echoEnabled = true,
                echoDelayMs = 120f,
                echoWetMix = 0.35f,
                chorusEnabled = true,
                chorusMix = 0.35f,
                phaserEnabled = true,
                phaserMix = 0.35f,
                distortionEnabled = true,
                distortionDrive = 3.5f,
                distortionMix = 0.35f,
                lpfEnabled = true,
                lpfCutoffHz = 9500f,
                hpfEnabled = true,
                hpfCutoffHz = 40f,
                subBassBoostDb = 4f,
                stereoWidth = 1.25f,
                softLimiterEnabled = true
            )
        }

        val chain = RealTimeStereoDspChain(44100f, DspTarget.MASTER, applyGraphicEq = true)
        var diffAccum = 0f
        val frame = FloatArray(2)
        for (i in 0 until 512) {
            val rawL = kotlin.math.sin(2.0 * Math.PI * 220.0 * i / 44100.0).toFloat() * 0.5f
            val rawR = kotlin.math.cos(2.0 * Math.PI * 440.0 * i / 44100.0).toFloat() * 0.5f
            frame[0] = rawL
            frame[1] = rawR
            chain.processStereoFrame(frame)
            assertTrue(frame[0] in -1.0f..1.0f)
            assertTrue(frame[1] in -1.0f..1.0f)
            diffAccum += abs(frame[0] - rawL) + abs(frame[1] - rawR)
        }
        assertTrue("Expected DSP chain to alter signal significantly, diffAccum=$diffAccum", diffAccum > 10f)

        // Reset state
        DesktopEqualizerState.applyPreset("Flat")
        DesktopEqualizerState.updateFx(DspTarget.MASTER) { DspEffectParameters() }
    }

    @Test
    fun `DSP preset export and import round-trips JSON accurately`() {
        val tempFile = Files.createTempFile("dj-dsp-preset", ".json").toFile()
        try {
            DesktopEqualizerState.applyPreset("Club")
            DesktopEqualizerState.updateFx(DspTarget.DECK_A) {
                it.copy(reverbEnabled = true, reverbWetMix = 0.44f, subBassBoostDb = 5.5f)
            }
            DesktopEqualizerState.exportConfigurationToJson(tempFile, DspTarget.DECK_A)

            DesktopEqualizerState.applyPreset("Flat")
            DesktopEqualizerState.updateFx(DspTarget.DECK_A) { DspEffectParameters() }

            val ok = DesktopEqualizerState.importConfigurationFromJson(tempFile, DspTarget.DECK_A)
            assertTrue(ok)
            val restoredFx = DesktopEqualizerState.getFx(DspTarget.DECK_A)
            assertTrue(restoredFx.reverbEnabled)
            assertEquals(0.44f, restoredFx.reverbWetMix, 0.01f)
            assertEquals(5.5f, restoredFx.subBassBoostDb, 0.01f)
        } finally {
            tempFile.delete()
            DesktopEqualizerState.applyPreset("Flat")
            DesktopEqualizerState.updateFx(DspTarget.DECK_A) { DspEffectParameters() }
        }
    }

    @Test
    fun `AI mood assistant classifies tracks and recommends harmonic BPM transitions`() {
        val assistant = LinuxAiMoodAssistant()
        val pool = listOf(
            DesktopTrack(
                id = "1",
                title = "حفلة التخرج",
                artist = "أحمد سعد",
                pathOrUrl = "/tmp/1.mp3",
                bpm = 124f,
                musicalKey = "8A",
                mood = "Party",
                category = "Arabic"
            ),
            DesktopTrack(
                id = "2",
                title = "Khartoum Wedding Groove",
                artist = "طه سليمان",
                pathOrUrl = "/tmp/2.mp3",
                bpm = 122f,
                musicalKey = "8B",
                mood = "Wedding",
                category = "Sudanese Arabic"
            ),
            DesktopTrack(
                id = "3",
                title = "Calm Night Piano",
                artist = "Omar",
                pathOrUrl = "/tmp/3.mp3",
                bpm = 78f,
                musicalKey = "2A",
                mood = "Calm",
                category = "English"
            )
        )

        val current = pool[0]
        val rec = assistant.recommendNextDjTrack(current, pool, LinuxMoodCategory.PARTY)
        assertNotNull(rec)
        assertEquals("2", rec!!.nextTrack.id)
        assertTrue(rec.compatibilityScore >= 75)
    }

    @Test
    fun `Linux auto-updater strictly selects Linux releases and ignores Android APK releases`() {
        val sampleReleasesJson = """
            [
              {
                "tag_name": "v61.0.0",
                "name": "Android Release v61.0.0",
                "draft": false,
                "prerelease": false,
                "published_at": "2026-12-01T10:00:00Z",
                "body": "Android APK release",
                "assets": [
                  {
                    "size": 35000000,
                    "browser_download_url": "https://github.com/mahmoudhindam9-stack/DJ/releases/download/v61.0.0/DJ-Music-Player-v61.0.0.apk"
                  }
                ]
              },
              {
                "tag_name": "android-linux-v4.2.5",
                "name": "DJ Linux Pro v4.2.5",
                "draft": false,
                "prerelease": false,
                "published_at": "2026-12-08T12:00:00Z",
                "body": "Linux update with DSP EQ.\nSHA256: e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                "assets": [
                  {
                    "size": 68000000,
                    "browser_download_url": "https://github.com/mahmoudhindam9-stack/DJ/releases/download/android-linux-v4.2.5/DJ-Android-Linux-amd64.deb"
                  },
                  {
                    "size": 128,
                    "browser_download_url": "https://github.com/mahmoudhindam9-stack/DJ/releases/download/android-linux-v4.2.5/SHA256SUMS.txt"
                  }
                ]
              }
            ]
        """.trimIndent()

        val selected = LinuxAutoUpdater.parseLatestLinuxReleaseFromJson(
            releasesJson = sampleReleasesJson,
            channel = LinuxUpdateChannel.STABLE,
            hostArch = "amd64"
        )
        assertNotNull(selected)
        assertEquals("android-linux-v4.2.5", selected!!.tagName)
        assertEquals("4.2.5", selected.cleanVersion)
        assertEquals("DJ-Android-Linux-amd64.deb", selected.primaryAsset.name)
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", selected.expectedSha256)
        assertTrue(LinuxAutoUpdater.compareLinuxVersions(selected.cleanVersion, "4.1.0") > 0)

        // Verify Android-only JSON returns null for Linux updater
        val androidOnlyJson = sampleReleasesJson.substringBefore("android-linux-v4.2.5") + "]"
        assertNull(LinuxAutoUpdater.parseLatestLinuxReleaseFromJson(androidOnlyJson, LinuxUpdateChannel.STABLE, "amd64"))
    }

    @Test
    fun `deck DSP leaves peak limiting to the master stage`() {
        DesktopEqualizerState.applyPreset("Flat")
        DesktopEqualizerState.updateFx(DspTarget.DECK_A) { DspEffectParameters() }
        DesktopEqualizerState.updateFx(DspTarget.MASTER) { DspEffectParameters() }
        try {
            val deck = RealTimeStereoDspChain(
                sampleRate = 44100f,
                target = DspTarget.DECK_A,
                applyGraphicEq = true,
                applyOutputLimiter = false
            )
            val frame = floatArrayOf(0.95f, 0.95f)
            deck.processStereoFrame(frame)
            assertEquals(0.95f, frame[0], 0.001f)
            assertEquals(0.95f, frame[1], 0.001f)

            val master = RealTimeStereoDspChain(
                sampleRate = 44100f,
                target = DspTarget.MASTER,
                applyGraphicEq = false,
                applyOutputLimiter = true
            )
            master.processStereoFrame(frame)
            assertTrue("Master stage should apply the single enabled limiter", frame[0] < 0.95f)
            assertTrue(frame[0] <= 0.985f && frame[1] <= 0.985f)
        } finally {
            DesktopEqualizerState.applyPreset("Flat")
            DesktopEqualizerState.updateFx(DspTarget.DECK_A) { DspEffectParameters() }
            DesktopEqualizerState.updateFx(DspTarget.MASTER) { DspEffectParameters() }
        }
    }


    @Test
    fun audiusParserReadsOfficialDataArrayAndBuildsStreamUrl() {
        val json = """
            {"data":[{"id":"track-123","title":"Afrobeat at Sunset","genre":"Afrobeats","duration":188,"user":{"name":"DJ Example"}}]}
        """.trimIndent()
        val tracks = LinuxUnifiedOnlineMusicEngine().parseAudiusTracksJsonForTest(json)
        assertEquals(1, tracks.size)
        assertEquals("Afrobeat at Sunset", tracks.single().title)
        assertEquals("DJ Example", tracks.single().artist)
        assertTrue(tracks.single().streamUrl.contains("/v1/tracks/track-123/stream"))
    }

    @Test
    fun `frame-aligned PCM reader preserves every byte across fragmented partial reads`() {
        val original = ByteArray(256) { i -> (i and 0xFF).toByte() }
        // Fragmented InputStream returning awkward non-4-byte chunk sizes (1, 3, 5, 7, 2...)
        val chunkSizes = intArrayOf(1, 2, 3, 5, 7, 11, 1, 6, 9, 13)
        var cursor = 0
        var chunkIdx = 0
        val fragmentedStream = object : java.io.InputStream() {
            override fun read(): Int = if (cursor < original.size) original[cursor++].toInt() and 0xFF else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (cursor >= original.size) return -1
                val wanted = chunkSizes[chunkIdx++ % chunkSizes.size]
                val count = minOf(wanted, len, original.size - cursor)
                System.arraycopy(original, cursor, b, off, count)
                cursor += count
                return count
            }
        }

        val frameSize = 4
        val readBuf = ByteArray(32)
        val leftoverBuf = ByteArray(frameSize)
        var leftoverCount = 0
        val reconstructed = java.io.ByteArrayOutputStream()

        while (true) {
            val res = readFrameAlignedChunk(fragmentedStream, readBuf, leftoverBuf, leftoverCount, frameSize)
            if (res.eof && res.validBytes <= 0) break
            assertEquals("Output chunk must always be a multiple of frameSize", 0, res.validBytes % frameSize)
            if (res.validBytes > 0) {
                reconstructed.write(readBuf, 0, res.validBytes)
            }
            leftoverCount = res.nextLeftoverCount
        }

        assertEquals(original.toList(), reconstructed.toByteArray().toList())
    }

    @Test
    fun `DSP chain reports flat bypass when EQ and FX are neutral and disables bypass when active`() {
        DesktopEqualizerState.applyPreset("Flat")
        DesktopEqualizerState.updateFx(DspTarget.MASTER) { DspEffectParameters() }
        try {
            val chain = RealTimeStereoDspChain(44100f, DspTarget.MASTER, applyGraphicEq = true)
            assertTrue("Expected flat bypass when EQ and FX are neutral", chain.prepareBuffer())

            DesktopEqualizerState.setBand(0, 6f)
            assertFalse("Expected DSP active when EQ band is boosted", chain.prepareBuffer())

            DesktopEqualizerState.applyPreset("Flat")
            assertTrue("Expected flat bypass again after resetting to Flat", chain.prepareBuffer())
        } finally {
            DesktopEqualizerState.applyPreset("Flat")
            DesktopEqualizerState.updateFx(DspTarget.MASTER) { DspEffectParameters() }
        }
    }

    @Test
    fun `user-space self-updater atomically switches current and previous launcher symlinks`() {
        val tempRoot = Files.createTempDirectory("dj-updater-stage-test").toFile()
        try {
            val updater = LinuxAutoUpdater(initialCurrentVersion = "4.1.4.0")

            val extractV1 = tempRoot.resolve("releases/v4.1.5.10")
            val binV1 = extractV1.resolve("opt/dj-desktop-android-port/bin/dj-desktop-android-port").apply {
                parentFile.mkdirs()
                writeText("#!/bin/sh\necho v1\n")
            }
            val stagedV1 = updater.stageExtractedAppDirectory(extractV1, "4.1.5.10", tempRoot)
            assertNotNull(stagedV1)
            assertTrue(stagedV1!!.canExecute())
            assertEquals(
                binV1.canonicalFile,
                LinuxAutoUpdater.resolveActiveLauncherExecutable(tempRoot)?.canonicalFile
            )

            val extractV2 = tempRoot.resolve("releases/v4.1.5.11")
            val binV2 = extractV2.resolve("opt/dj-desktop-android-port/bin/dj-desktop-android-port").apply {
                parentFile.mkdirs()
                writeText("#!/bin/sh\necho v2\n")
            }
            val stagedV2 = updater.stageExtractedAppDirectory(extractV2, "4.1.5.11", tempRoot)
            assertNotNull(stagedV2)
            assertEquals(
                binV2.canonicalFile,
                LinuxAutoUpdater.resolveActiveLauncherExecutable(tempRoot)?.canonicalFile
            )
            assertTrue(Files.isSymbolicLink(tempRoot.resolve("previous").toPath()))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

}
