package com.djdesktop.linux

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class AudioEngineSnapshot(
    val track: DesktopTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.85f,
    val pitchFactor: Float = 1.0f, // 0.5 .. 1.5 (1.0 = 0% pitch)
    val detectedBpm: Float = 120f,
    val effectiveBpm: Float = 120f,
    val camelotKey: String = "8A",
    val waveformPeaks: List<Float> = emptyList(),
    val hotCues: List<HotCuePoint> = emptyList(),
    val loopRegion: LoopRegion = LoopRegion(),
    val cuePflEnabled: Boolean = false,
    val vuLeft: Float = 0f,
    val vuRight: Float = 0f,
    val isRecordingMix: Boolean = false,
    val status: String = "Ready"
) {
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

internal fun usesRadioSpecificHttpTransport(track: DesktopTrack): Boolean =
    track.sourceType.equals("RADIO", ignoreCase = true) ||
        track.category.equals("Radio", ignoreCase = true)

class DesktopAudioEngine(
    private val dspTarget: DspTarget = DspTarget.MASTER
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(AudioEngineSnapshot())
    val state: StateFlow<AudioEngineSnapshot> = _state

    private val playbackSessionCounter = AtomicLong(0L)
    private var playbackJob: Job? = null
    private var analysisJob: Job? = null
    private var activeLine: SourceDataLine? = null
    private var activeCueLine: SourceDataLine? = null
    private var mixRecorder: LiveMixWavRecorder? = null

    @Volatile
    private var paused = false

    @Volatile
    private var masterGain = 0.85f

    @Volatile
    private var crossfaderGain = 1.0f

    @Volatile
    private var pitchSpeed = 1.0f

    @Volatile
    private var preferredOutputMixer: String = ""

    @Volatile
    private var preferredCueMixer: String = ""

    @Volatile
    private var cuePflActive: Boolean = false

    @Volatile
    private var bufferLatencyMs: Int = 180

    fun setOutputDevices(masterDevice: String, cueDevice: String, bufferMs: Int = 180) {
        preferredOutputMixer = masterDevice
        preferredCueMixer = cueDevice
        bufferLatencyMs = bufferMs.coerceIn(80, 350)
    }

    fun setCrossfaderMultiplier(multiplier: Float) {
        // Crossfader gain is applied in the PCM path only. Applying it to the
        // SourceDataLine as well would attenuate the signal twice.
        crossfaderGain = multiplier.coerceIn(0f, 1f)
    }

    fun setPitchFactor(factor: Float) {
        pitchSpeed = factor.coerceIn(0.50f, 1.50f)
        val baseBpm = _state.value.detectedBpm
        _state.value = _state.value.copy(
            pitchFactor = pitchSpeed,
            effectiveBpm = (baseBpm * pitchSpeed * 10f).roundToInt() / 10f
        )
    }

    fun nudgePitch(deltaPercent: Float) {
        setPitchFactor((pitchSpeed + deltaPercent / 100f).coerceIn(0.50f, 1.50f))
    }

    fun toggleCuePfl() {
        cuePflActive = !cuePflActive
        _state.value = _state.value.copy(cuePflEnabled = cuePflActive)
    }

    fun loadTrack(
        track: DesktopTrack,
        initialCues: List<HotCuePoint> = emptyList(),
        autoPlay: Boolean = false
    ) {
        stopPlaybackOnly()
        val initialBpm = if (track.bpm > 0f) track.bpm else DesktopLibrary.estimateBpmFromNameOrHash("${track.artist} ${track.title}")
        val initialKey = track.musicalKey.ifBlank { DesktopLibrary.estimateCamelotKey("${track.artist} ${track.title}") }
        val syntheticWaveform = generateDeterministicWaveform("${track.artist}-${track.title}", 140)
        _state.value = _state.value.copy(
            track = track,
            isPlaying = false,
            positionMs = 0L,
            durationMs = track.durationMs,
            detectedBpm = initialBpm,
            effectiveBpm = (initialBpm * pitchSpeed * 10f).roundToInt() / 10f,
            camelotKey = initialKey,
            waveformPeaks = syntheticWaveform,
            hotCues = initialCues,
            loopRegion = LoopRegion(),
            status = "Loaded: ${track.title}"
        )
        analyzeTrackInBackground(track)
        if (autoPlay) {
            play(track, 0L)
        }
    }

    fun play(track: DesktopTrack, startPositionMs: Long = 0L) {
        val isNewTrack = _state.value.track?.id != track.id
        stopPlaybackOnly()
        paused = false

        val currentBpm = if (isNewTrack) {
            if (track.bpm > 0f) track.bpm else DesktopLibrary.estimateBpmFromNameOrHash("${track.artist} ${track.title}")
        } else _state.value.detectedBpm

        val currentKey = if (isNewTrack) {
            track.musicalKey.ifBlank { DesktopLibrary.estimateCamelotKey("${track.artist} ${track.title}") }
        } else _state.value.camelotKey

        val currentWaves = if (isNewTrack || _state.value.waveformPeaks.isEmpty()) {
            generateDeterministicWaveform("${track.artist}-${track.title}", 140)
        } else _state.value.waveformPeaks

        _state.value = _state.value.copy(
            track = track,
            isPlaying = false,
            positionMs = startPositionMs.coerceAtLeast(0L),
            detectedBpm = currentBpm,
            effectiveBpm = (currentBpm * pitchSpeed * 10f).roundToInt() / 10f,
            camelotKey = currentKey,
            waveformPeaks = currentWaves,
            status = "Loading ${track.title}..."
        )

        if (isNewTrack) {
            analyzeTrackInBackground(track)
        }

        val sessionId = playbackSessionCounter.incrementAndGet()
        playbackJob = scope.launch {
            runCatching {
                streamTrack(track, startPositionMs.coerceAtLeast(0L), sessionId)
            }.onFailure { error ->
                if (playbackSessionCounter.get() == sessionId) {
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        vuLeft = 0f,
                        vuRight = 0f,
                        status = "Audio error: ${error.message ?: error::class.simpleName}"
                    )
                }
            }
        }
    }

    fun togglePlayPause() {
        val current = _state.value
        val track = current.track ?: return
        if (playbackJob?.isActive == true) {
            paused = !paused
            _state.value = current.copy(
                isPlaying = !paused,
                vuLeft = if (paused) 0f else current.vuLeft,
                vuRight = if (paused) 0f else current.vuRight,
                status = if (paused) "Paused: ${track.title}" else "Playing: ${track.title}"
            )
        } else {
            val resumePos = if (current.durationMs > 0 && current.positionMs >= current.durationMs - 400L) 0L else current.positionMs
            play(track, resumePos)
        }
    }

    fun seekToMs(positionMs: Long) {
        val current = _state.value
        val track = current.track ?: return
        val clamped = if (current.durationMs > 0) positionMs.coerceIn(0L, current.durationMs) else positionMs.coerceAtLeast(0L)
        if (playbackJob?.isActive == true && !paused) {
            play(track, clamped)
        } else {
            _state.value = current.copy(positionMs = clamped)
        }
    }

    fun seekToFraction(fraction: Float) {
        val dur = _state.value.durationMs
        if (dur > 0L) {
            seekToMs((dur * fraction.coerceIn(0f, 1f)).toLong())
        }
    }

    fun setHotCue(index: Int, label: String = "CUE ${index + 1}", colorHex: Long = 0xFF3E8BFFFF): List<HotCuePoint> {
        val pos = _state.value.positionMs
        val updated = _state.value.hotCues.filterNot { it.index == index } +
            HotCuePoint(index = index, label = label, positionMs = pos, colorHex = colorHex)
        val sorted = updated.sortedBy { it.index }
        _state.value = _state.value.copy(hotCues = sorted)
        return sorted
    }

    fun triggerHotCue(index: Int) {
        val cue = _state.value.hotCues.firstOrNull { it.index == index } ?: return
        seekToMs(cue.positionMs)
    }

    fun deleteHotCue(index: Int): List<HotCuePoint> {
        val updated = _state.value.hotCues.filterNot { it.index == index }
        _state.value = _state.value.copy(hotCues = updated)
        return updated
    }

    fun setBeatLoop(beats: Float) {
        val current = _state.value
        val bpm = current.effectiveBpm.coerceAtLeast(60f)
        val beatDurationMs = (60_000f / bpm)
        val loopSpanMs = (beatDurationMs * beats).toLong().coerceAtLeast(120L)
        val inMs = current.positionMs
        val outMs = if (current.durationMs > 0) min(current.durationMs, inMs + loopSpanMs) else inMs + loopSpanMs
        _state.value = current.copy(
            loopRegion = LoopRegion(enabled = true, inMs = inMs, outMs = outMs, beats = beats)
        )
    }

    fun setLoopIn() {
        val current = _state.value
        val inMs = current.positionMs
        val outMs = max(inMs + 500L, current.loopRegion.outMs)
        _state.value = current.copy(
            loopRegion = current.loopRegion.copy(inMs = inMs, outMs = outMs)
        )
    }

    fun setLoopOut() {
        val current = _state.value
        val outMs = max(current.loopRegion.inMs + 200L, current.positionMs)
        _state.value = current.copy(
            loopRegion = current.loopRegion.copy(enabled = true, outMs = outMs)
        )
    }

    fun toggleLoop() {
        val current = _state.value
        val loop = current.loopRegion
        if (!loop.enabled && loop.outMs <= loop.inMs) {
            setBeatLoop(loop.beats)
        } else {
            _state.value = current.copy(loopRegion = loop.copy(enabled = !loop.enabled))
        }
    }

    fun scaleLoop(factor: Float) {
        val current = _state.value
        val loop = current.loopRegion
        val span = ((loop.outMs - loop.inMs) * factor).toLong().coerceIn(100L, 60_000L)
        val newBeats = (loop.beats * factor).coerceIn(0.25f, 32f)
        _state.value = current.copy(
            loopRegion = loop.copy(outMs = loop.inMs + span, beats = newBeats)
        )
    }

    fun syncToTargetDeck(targetDeckSnapshot: AudioEngineSnapshot) {
        val targetBpm = targetDeckSnapshot.effectiveBpm
        val myBaseBpm = _state.value.detectedBpm
        if (targetBpm > 40f && myBaseBpm > 40f) {
            val requiredFactor = (targetBpm / myBaseBpm).coerceIn(0.50f, 1.50f)
            setPitchFactor(requiredFactor)
            _state.value = _state.value.copy(
                status = "SYNC matched to ${"%.1f".format(targetBpm)} BPM"
            )
        }
    }

    fun stop() {
        stopPlaybackOnly()
        _state.value = _state.value.copy(
            isPlaying = false,
            positionMs = 0L,
            vuLeft = 0f,
            vuRight = 0f,
            status = "Stopped"
        )
    }

    private fun stopPlaybackOnly() {
        playbackSessionCounter.incrementAndGet()
        paused = false
        playbackJob?.cancel()
        playbackJob = null
        runCatching {
            activeLine?.stop()
            activeLine?.flush()
            activeLine?.close()
        }
        activeLine = null
        runCatching {
            activeCueLine?.stop()
            activeCueLine?.flush()
            activeCueLine?.close()
        }
        activeCueLine = null
    }

    fun setVolume(volume: Float) {
        // Master volume is applied once to PCM samples in processAndResampleBuffer.
        // Avoid applying the same gain again through the output mixer control.
        masterGain = volume.coerceIn(0f, 1f)
        _state.value = _state.value.copy(volume = masterGain)
    }

    fun startRecordingMix(outputFile: File): Boolean {
        return runCatching {
            mixRecorder?.close()
            mixRecorder = LiveMixWavRecorder(outputFile, 44100, 2)
            _state.value = _state.value.copy(
                isRecordingMix = true,
                status = "Recording WAV mix: ${outputFile.name}"
            )
            true
        }.getOrDefault(false)
    }

    fun stopRecordingMix(): File? {
        val rec = mixRecorder ?: return null
        val file = rec.file
        runCatching { rec.close() }
        mixRecorder = null
        _state.value = _state.value.copy(
            isRecordingMix = false,
            status = "Saved WAV mix: ${file.name}"
        )
        return file
    }

    fun close() {
        stop()
        analysisJob?.cancel()
        stopRecordingMix()
        scope.cancel()
    }

    private fun analyzeTrackInBackground(track: DesktopTrack) {
        if (track.isRemote) return
        val file = File(track.pathOrUrl)
        if (!file.isFile) return
        analysisJob?.cancel()
        analysisJob = scope.launch {
            runCatching {
                openPcmStream(track).use { pcm ->
                    val format = pcm.format
                    val channels = format.channels.coerceAtLeast(1)
                    val sampleRate = format.sampleRate.coerceAtLeast(8000f)
                    val frameBytes = channels * 2
                    val buf = ByteArray(8192)
                    val envelopeBuckets = FloatArray(140)
                    val onsetEnergies = ArrayList<Float>(1024)
                    var totalBytesRead = 0L
                    val maxAnalyzeBytes = (sampleRate.toLong() * frameBytes * 45L) // First 45s for fast BPM & waveform

                    while (currentCoroutineContext().isActive && totalBytesRead < maxAnalyzeBytes) {
                        val read = pcm.read(buf)
                        if (read <= 0) break
                        var windowPeak = 0f
                        var windowSumSq = 0f
                        var samples = 0
                        var idx = 0
                        while (idx + 1 < read) {
                            val s = ((buf[idx + 1].toInt() shl 8) or (buf[idx].toInt() and 0xFF)).toShort() / 32768f
                            val a = abs(s)
                            if (a > windowPeak) windowPeak = a
                            windowSumSq += s * s
                            samples++
                            idx += frameBytes
                        }
                        if (samples > 0) {
                            onsetEnergies.add(sqrt(windowSumSq / samples))
                            val bucketIdx = ((totalBytesRead.toDouble() / maxAnalyzeBytes.toDouble()) * envelopeBuckets.size)
                                .toInt()
                                .coerceIn(0, envelopeBuckets.lastIndex)
                            if (windowPeak > envelopeBuckets[bucketIdx]) {
                                envelopeBuckets[bucketIdx] = windowPeak
                            }
                        }
                        totalBytesRead += read
                    }

                    val maxPeak = envelopeBuckets.maxOrNull()?.takeIf { it > 0.02f } ?: 1f
                    val normalizedPeaks = envelopeBuckets.map { (it / maxPeak).coerceIn(0.08f, 1f) }
                    val detectedBpm = estimateBpmFromOnsetEnvelope(onsetEnergies, sampleRate, 8192f / frameBytes)
                        .takeIf { it in 65f..175f }
                        ?: _state.value.detectedBpm

                    if (_state.value.track?.id == track.id) {
                        _state.value = _state.value.copy(
                            waveformPeaks = if (normalizedPeaks.any { it > 0.1f }) normalizedPeaks else _state.value.waveformPeaks,
                            detectedBpm = detectedBpm,
                            effectiveBpm = (detectedBpm * pitchSpeed * 10f).roundToInt() / 10f
                        )
                    }
                }
            }
        }
    }

    private fun estimateBpmFromOnsetEnvelope(energies: List<Float>, sampleRate: Float, hopSamples: Float): Float {
        if (energies.size < 40) return 120f
        val hopsPerSec = sampleRate / hopSamples
        val diff = FloatArray(energies.size)
        for (i in 1 until energies.size) {
            diff[i] = (energies[i] - energies[i - 1]).coerceAtLeast(0f)
        }
        var bestBpm = 120f
        var bestScore = -1f
        var candidateBpm = 78f
        while (candidateBpm <= 156f) {
            val lag = (hopsPerSec * 60f / candidateBpm).roundToInt()
            if (lag in 2 until diff.size / 2) {
                var corr = 0f
                for (i in 0 until diff.size - lag) {
                    corr += diff[i] * diff[i + lag]
                }
                if (corr > bestScore) {
                    bestScore = corr
                    bestBpm = candidateBpm
                }
            }
            candidateBpm += 1.0f
        }
        return bestBpm
    }

    private suspend fun streamTrack(track: DesktopTrack, startPositionMs: Long, sessionId: Long) {
        openPcmStream(track).use { pcmStream ->
            if (playbackSessionCounter.get() != sessionId) return
            val format = pcmStream.format
            val line = openOutputLine(format, preferredOutputMixer)
            if (playbackSessionCounter.get() != sessionId) {
                runCatching { line.close() }
                return
            }
            activeLine = line
            // Keep output gain in the PCM path only; do not also change the
            // operating-system mixer gain on SourceDataLine.
            line.start()

            val cueLine = if (cuePflActive && preferredCueMixer.isNotBlank()) {
                runCatching {
                    openOutputLine(format, preferredCueMixer).also {
                        activeCueLine = it
                        it.start()
                    }
                }.getOrNull()
            } else null

            val frameSize = format.frameSize.coerceAtLeast(format.channels.coerceIn(1, 2) * 2)
            val durationMs = estimateDurationMs(track, pcmStream, format)
            val bytesPerSecond = (format.sampleRate * frameSize).toLong().coerceAtLeast(1L)

            if (startPositionMs > 0L && !usesRadioSpecificHttpTransport(track)) {
                val targetBytes = (startPositionMs * bytesPerSecond) / 1000L
                val frameAligned = targetBytes - (targetBytes % frameSize)
                skipBytesGracefully(pcmStream, frameAligned)
            }

            if (playbackSessionCounter.get() != sessionId) {
                runCatching { line.close(); cueLine?.close() }
                return
            }

            _state.value = _state.value.copy(
                track = track,
                isPlaying = true,
                positionMs = startPositionMs,
                durationMs = durationMs,
                status = "Playing: ${track.title}"
            )

            val dspChain = RealTimeStereoDspChain(
                sampleRate = format.sampleRate,
                target = dspTarget,
                applyGraphicEq = true,
                // Deck effects run before the master bus. The final master stage
                // owns peak limiting so deck audio is not limited twice.
                applyOutputLimiter = dspTarget == DspTarget.MASTER
            )
            val masterChain = if (dspTarget != DspTarget.MASTER) {
                RealTimeStereoDspChain(
                    sampleRate = format.sampleRate,
                    target = DspTarget.MASTER,
                    applyGraphicEq = false,
                    applyOutputLimiter = true
                )
            } else null

            // Frame-aligned carry-over read buffer: never drop trailing partial-frame bytes!
            val readChunkBytes = (8192 / frameSize).coerceAtLeast(1024) * frameSize
            val buffer = ByteArray(readChunkBytes + frameSize)
            val leftoverScratch = ByteArray(frameSize)
            var leftoverBytes = 0
            var outBuffer = ByteArray(readChunkBytes * 2)
            val stereoPair = FloatArray(2)
            var sourceBytesProcessed = (startPositionMs * bytesPerSecond) / 1000L
            var lastUiEmitMs = 0L

            try {
                while (currentCoroutineContext().isActive && playbackSessionCounter.get() == sessionId) {
                    if (paused) {
                        delay(40)
                        continue
                    }

                    // Enforce active Beat Loop region
                    val loop = _state.value.loopRegion
                    val currentPosMs = (sourceBytesProcessed * 1000L) / bytesPerSecond
                    if (loop.enabled && loop.outMs > loop.inMs + 100L && currentPosMs >= loop.outMs) {
                        scope.launch { play(track, loop.inMs) }
                        return
                    }

                    val frameRead = readFrameAlignedChunk(
                        stream = pcmStream,
                        buffer = buffer,
                        leftoverBuf = leftoverScratch,
                        leftoverCount = leftoverBytes,
                        frameSize = frameSize
                    )
                    if (frameRead.eof && frameRead.validBytes <= 0) break
                    leftoverBytes = frameRead.nextLeftoverCount
                    val validBytes = frameRead.validBytes
                    if (validBytes <= 0) continue

                    val processedBytes = processAndResampleBuffer(
                        input = buffer,
                        length = validBytes,
                        channels = format.channels,
                        pitchFactor = pitchSpeed,
                        deckDsp = dspChain,
                        masterDsp = masterChain,
                        stereoScratch = stereoPair,
                        reusableOut = outBuffer
                    )
                    if (processedBytes.size > outBuffer.size) {
                        outBuffer = processedBytes
                    }
                    val outLen = processedOutputLength

                    if (playbackSessionCounter.get() != sessionId) break

                    // Write every output byte. SourceDataLine.write may return a
                    // partial count, so a single call can silently drop audio data.
                    writeFully(line, processedBytes, outLen, sessionId)

                    // Write to headphone cue line if active
                    if (cuePflActive && cueLine != null) {
                        writeFully(cueLine, processedBytes, outLen, sessionId)
                    }

                    // Write to WAV mix recorder if active
                    mixRecorder?.writePcm16Stereo(processedBytes, outLen)

                    sourceBytesProcessed += validBytes
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastUiEmitMs >= 85L) {
                        lastUiEmitMs = nowMs
                        val positionMs = (sourceBytesProcessed * 1000L) / bytesPerSecond
                        _state.value = _state.value.copy(
                            positionMs = positionMs,
                            vuLeft = lastVuLeft,
                            vuRight = lastVuRight
                        )
                    }
                }
            } finally {
                runCatching {
                    if (playbackSessionCounter.get() == sessionId) {
                        line.drain()
                    } else {
                        line.flush()
                    }
                    line.stop()
                    line.close()
                }
                if (activeLine === line) activeLine = null
                runCatching {
                    cueLine?.stop()
                    cueLine?.flush()
                    cueLine?.close()
                }
                if (activeCueLine === cueLine) activeCueLine = null
            }

            if (playbackSessionCounter.get() == sessionId && currentCoroutineContext().isActive) {
                _state.value = _state.value.copy(
                    isPlaying = false,
                    vuLeft = 0f,
                    vuRight = 0f,
                    status = "Finished: ${track.title}"
                )
            }
        }
    }

    @Volatile
    private var processedOutputLength: Int = 0

    @Volatile
    private var lastVuLeft: Float = 0f

    @Volatile
    private var lastVuRight: Float = 0f

    private fun processAndResampleBuffer(
        input: ByteArray,
        length: Int,
        channels: Int,
        pitchFactor: Float,
        deckDsp: RealTimeStereoDspChain,
        masterDsp: RealTimeStereoDspChain?,
        stereoScratch: FloatArray,
        reusableOut: ByteArray
    ): ByteArray {
        val ch = channels.coerceIn(1, 2)
        val frameSize = ch * 2
        val inFrames = length / frameSize
        if (inFrames <= 0) {
            processedOutputLength = 0
            return reusableOut
        }

        // Refresh DSP parameters ONCE per buffer instead of 44,100 times/sec
        val deckFlat = deckDsp.prepareBuffer()
        val masterFlat = masterDsp?.prepareBuffer() ?: true
        val speed = pitchFactor.coerceIn(0.50f, 1.50f)
        val effectiveVolume = (masterGain * crossfaderGain).coerceIn(0f, 1f)

        // Fast clean PCM path when pitch is 1.0x and no EQ/FX filters are active
        if (deckFlat && masterFlat && abs(speed - 1.0f) < 0.0005f) {
            val requiredBytes = inFrames * frameSize
            val out = if (reusableOut.size >= requiredBytes) reusableOut else ByteArray(requiredBytes + 1024)
            var peakL = 0f
            var peakR = 0f
            val unityGain = abs(effectiveVolume - 1.0f) < 0.001f

            if (unityGain) {
                System.arraycopy(input, 0, out, 0, requiredBytes)
                // Lightweight VU peak scan (every 4th frame is plenty for smooth meters)
                var idx = 0
                val step = frameSize * 4
                while (idx + frameSize <= requiredBytes) {
                    val lAbs = abs(readSampleNormalized(input, idx))
                    val rAbs = if (ch == 2) abs(readSampleNormalized(input, idx + 2)) else lAbs
                    if (lAbs > peakL) peakL = lAbs
                    if (rAbs > peakR) peakR = rAbs
                    idx += step
                }
            } else {
                var offset = 0
                for (i in 0 until inFrames) {
                    val sL = readSampleNormalized(input, offset) * effectiveVolume
                    writeSampleNormalized(out, offset, sL)
                    val absL = abs(sL)
                    if (absL > peakL) peakL = absL

                    if (ch == 2) {
                        val sR = readSampleNormalized(input, offset + 2) * effectiveVolume
                        writeSampleNormalized(out, offset + 2, sR)
                        val absR = abs(sR)
                        if (absR > peakR) peakR = absR
                    } else {
                        peakR = peakL
                    }
                    offset += frameSize
                }
            }

            lastVuLeft = (lastVuLeft * 0.65f + peakL * 0.35f).coerceIn(0f, 1f)
            lastVuRight = (lastVuRight * 0.65f + peakR * 0.35f).coerceIn(0f, 1f)
            processedOutputLength = requiredBytes
            return out
        }

        val outFrames = max(1, (inFrames / speed).toInt())
        val requiredBytes = outFrames * frameSize
        val out = if (reusableOut.size >= requiredBytes) reusableOut else ByteArray(requiredBytes + 1024)

        var peakL = 0f
        var peakR = 0f
        val unitySpeed = abs(speed - 1.0f) < 0.0005f

        for (outIdx in 0 until outFrames) {
            val rawL: Float
            val rawR: Float
            if (unitySpeed) {
                val off = outIdx * frameSize
                rawL = readSampleNormalized(input, off)
                rawR = if (ch == 2) readSampleNormalized(input, off + 2) else rawL
            } else {
                val srcPos = (outIdx * speed).coerceIn(0f, (inFrames - 1).toFloat())
                val idx0 = srcPos.toInt()
                val idx1 = min(inFrames - 1, idx0 + 1)
                val frac = srcPos - idx0

                val l0 = readSampleNormalized(input, idx0 * frameSize)
                val l1 = readSampleNormalized(input, idx1 * frameSize)
                rawL = l0 + (l1 - l0) * frac

                rawR = if (ch == 2) {
                    val r0 = readSampleNormalized(input, idx0 * frameSize + 2)
                    val r1 = readSampleNormalized(input, idx1 * frameSize + 2)
                    r0 + (r1 - r0) * frac
                } else rawL
            }

            stereoScratch[0] = rawL
            stereoScratch[1] = rawR

            deckDsp.processStereoFrame(stereoScratch)
            masterDsp?.processStereoFrame(stereoScratch)

            val finalL = (stereoScratch[0] * effectiveVolume).coerceIn(-1f, 1f)
            val finalR = (stereoScratch[1] * effectiveVolume).coerceIn(-1f, 1f)

            val absL = abs(finalL)
            val absR = abs(finalR)
            if (absL > peakL) peakL = absL
            if (absR > peakR) peakR = absR

            val outByteOffset = outIdx * frameSize
            writeSampleNormalized(out, outByteOffset, finalL)
            if (ch == 2) {
                writeSampleNormalized(out, outByteOffset + 2, finalR)
            }
        }

        lastVuLeft = (lastVuLeft * 0.65f + peakL * 0.35f).coerceIn(0f, 1f)
        lastVuRight = (lastVuRight * 0.65f + peakR * 0.35f).coerceIn(0f, 1f)
        processedOutputLength = requiredBytes
        return out
    }

    private fun readSampleNormalized(buf: ByteArray, offset: Int): Float {
        val lo = buf[offset].toInt() and 0xFF
        val hi = buf[offset + 1].toInt() shl 8
        val shortVal = (hi or lo).toShort()
        return (shortVal / 32768f).coerceIn(-1f, 1f)
    }

    private fun writeSampleNormalized(buf: ByteArray, offset: Int, sample: Float) {
        val shortVal = (sample.coerceIn(-1f, 1f) * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        buf[offset] = (shortVal.toInt() and 0xFF).toByte()
        buf[offset + 1] = ((shortVal.toInt() shr 8) and 0xFF).toByte()
    }

    private fun skipBytesGracefully(stream: AudioInputStream, targetBytes: Long) {
        var remaining = targetBytes
        val discard = ByteArray(8192)
        while (remaining > 0) {
            val toRead = min(remaining, discard.size.toLong()).toInt()
            val r = stream.read(discard, 0, toRead)
            if (r <= 0) break
            remaining -= r
        }
    }

    private fun openOutputLine(format: AudioFormat, mixerName: String): SourceDataLine {
        val info = DataLine.Info(SourceDataLine::class.java, format)
        val frameSize = format.frameSize.coerceAtLeast(format.channels.coerceIn(1, 2) * 2)
        val desiredBytes = ((format.sampleRate * frameSize * bufferLatencyMs.coerceIn(120, 350)) / 1000f)
            .toInt()
            .coerceIn(32_768, 131_072)
        val alignedBufferBytes = (desiredBytes / frameSize).coerceAtLeast(1024) * frameSize

        val chosenLine: SourceDataLine = if (mixerName.isNotBlank()) {
            val matchingInfo = AudioSystem.getMixerInfo().firstOrNull { it.name.equals(mixerName, ignoreCase = true) }
            if (matchingInfo != null) {
                runCatching { AudioSystem.getMixer(matchingInfo).getLine(info) as SourceDataLine }
                    .getOrElse { AudioSystem.getLine(info) as SourceDataLine }
            } else {
                AudioSystem.getLine(info) as SourceDataLine
            }
        } else {
            AudioSystem.getLine(info) as SourceDataLine
        }

        try {
            chosenLine.open(format, alignedBufferBytes)
        } catch (_: Exception) {
            chosenLine.open(format)
        }
        return chosenLine
    }

    private fun openPcmStream(track: DesktopTrack): AudioInputStream {
        val urlOrPath = track.effectiveStreamUrl
        val isRemote = track.isRemote || urlOrPath.startsWith("http://", true) || urlOrPath.startsWith("https://", true)

        if (isRemote) {
            val isRadio = usesRadioSpecificHttpTransport(track)
            val resolvedUrl = if (isRadio) resolveRemoteUrlAndPlaylist(urlOrPath, track) else urlOrPath

            // For live internet radio streams, prefer ffmpeg when available on Linux because
            // it handles Icecast/Shoutcast ICY, AAC/AAC+, HLS, MP3 sync recovery, and auto-reconnect cleanly.
            if (isRadio && isFfmpegAvailable()) {
                val ffmpegStream = runCatching { openFfmpegPcmStream(resolvedUrl, isLiveRadio = true) }.getOrNull()
                if (ffmpegStream != null) return ffmpegStream
            }

            // Primary Java Sound HTTP stream with full cross-protocol redirect following
            val javaSoundResult = runCatching {
                openRemoteJavaSoundPcmStream(resolvedUrl, track)
            }
            if (javaSoundResult.isSuccess) {
                return javaSoundResult.getOrThrow()
            }

            // Automatic fallback to ffmpeg (handles AAC, AAC+, HLS, Opus, non-standard MP3 headers, etc.)
            if (isFfmpegAvailable()) {
                val ffmpegFallback = runCatching { openFfmpegPcmStream(resolvedUrl, isLiveRadio = isRadio) }
                if (ffmpegFallback.isSuccess) {
                    return ffmpegFallback.getOrThrow()
                }
            }

            throw javaSoundResult.exceptionOrNull()
                ?: IOException("Unable to open remote audio stream: $resolvedUrl")
        }

        // Local file playback
        val localFile = File(urlOrPath)
        val javaLocal = runCatching {
            val rawStream = AudioSystem.getAudioInputStream(localFile)
            convertToStandardPcm16(rawStream)
        }
        if (javaLocal.isSuccess) return javaLocal.getOrThrow()

        if (isFfmpegAvailable()) {
            return openFfmpegPcmStream(localFile.absolutePath, isLiveRadio = false)
        }
        throw javaLocal.exceptionOrNull() ?: IOException("Unsupported audio file: ${localFile.name}")
    }

    private fun openRemoteJavaSoundPcmStream(url: String, track: DesktopTrack): AudioInputStream {
        val connection = openHttpConnectionFollowingRedirects(url, track)
        val contentType = connection.contentType.orEmpty().lowercase(Locale.ROOT)
        // If server returned a playlist body without a playlist extension, unwrap it once
        if (contentType.contains("mpegurl") || contentType.contains("scpls") || contentType.contains("x-pls")) {
            val playlistText = runCatching {
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrDefault("")
            connection.disconnect()
            val nested = extractFirstStreamUrlFromPlaylistText(playlistText)
                ?: throw IOException("Radio playlist contained no playable stream URL")
            val nestedConn = openHttpConnectionFollowingRedirects(nested, track)
            return decodeHttpConnectionWithJavaSound(nestedConn)
        }
        return decodeHttpConnectionWithJavaSound(connection)
    }

    private fun decodeHttpConnectionWithJavaSound(connection: HttpURLConnection): AudioInputStream {
        val remoteInput = BufferedInputStream(connection.inputStream, 256 * 1024)
        val decoded = try {
            AudioSystem.getAudioInputStream(remoteInput)
        } catch (firstError: Exception) {
            // Live Icecast/Shoutcast MP3 streams occasionally begin mid-frame; try aligning to MPEG sync word.
            val aligned = runCatching {
                alignBufferedStreamToMpegSync(remoteInput)
                AudioSystem.getAudioInputStream(remoteInput)
            }
            if (aligned.isSuccess) {
                aligned.getOrThrow()
            } else {
                runCatching { remoteInput.close() }
                connection.disconnect()
                throw IOException(
                    "Unsupported or invalid audio stream: ${firstError.message ?: firstError.javaClass.simpleName}",
                    firstError
                )
            }
        }
        val closingStream = object : FilterInputStream(decoded) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    connection.disconnect()
                }
            }
        }
        val wrapped = AudioInputStream(closingStream, decoded.format, decoded.frameLength)
        return convertToStandardPcm16(wrapped)
    }

    private fun convertToStandardPcm16(sourceStream: AudioInputStream): AudioInputStream {
        try {
            val base = sourceStream.format
            val channels = base.channels.takeIf { it in 1..2 } ?: 2
            val sampleRate = base.sampleRate.takeIf { it > 0f } ?: 44_100f
            val pcmFormat = AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                sampleRate,
                16,
                channels,
                channels * 2,
                sampleRate,
                false
            )
            val pcm = if (base.matches(pcmFormat)) sourceStream else AudioSystem.getAudioInputStream(pcmFormat, sourceStream)
            // Verify the Linux audio system accepts this exact output format; if not (e.g. 22050Hz mono),
            // convert to universal 44100 Hz 16-bit stereo PCM.
            val lineInfo = DataLine.Info(SourceDataLine::class.java, pcm.format)
            if (AudioSystem.isLineSupported(lineInfo)) {
                return pcm
            }
            val universalFormat = AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                44_100f,
                16,
                2,
                4,
                44_100f,
                false
            )
            return if (AudioSystem.isConversionSupported(universalFormat, pcm.format)) {
                AudioSystem.getAudioInputStream(universalFormat, pcm)
            } else {
                pcm
            }
        } catch (error: Exception) {
            runCatching { sourceStream.close() }
            throw error
        }
    }

    private fun alignBufferedStreamToMpegSync(stream: BufferedInputStream) {
        val probeSize = 32 * 1024
        stream.mark(probeSize)
        val probe = ByteArray(probeSize)
        var total = 0
        while (total < probeSize) {
            val r = stream.read(probe, total, probeSize - total)
            if (r <= 0) break
            total += r
        }
        stream.reset()
        // Find MPEG audio frame sync (0xFF followed by 0xE0..0xFF, valid layer != 00)
        for (i in 0 until (total - 3)) {
            val b0 = probe[i].toInt() and 0xFF
            val b1 = probe[i + 1].toInt() and 0xFF
            val b2 = probe[i + 2].toInt() and 0xFF
            val isMpegSync = b0 == 0xFF && (b1 and 0xE0) == 0xE0 && (b1 and 0x06) != 0 && (b2 and 0xF0) != 0xF0
            if (isMpegSync) {
                if (i > 0) {
                    var skipped = 0L
                    while (skipped < i) {
                        val s = stream.skip(i - skipped)
                        if (s <= 0) break
                        skipped += s
                    }
                }
                return
            }
        }
    }

    private fun openFfmpegPcmStream(source: String, isLiveRadio: Boolean): AudioInputStream {
        val cmd = buildList {
            add("ffmpeg")
            add("-nostdin")
            add("-hide_banner")
            add("-loglevel")
            add("error")
            if (source.startsWith("http://", true) || source.startsWith("https://", true)) {
                add("-reconnect")
                add("1")
                add("-reconnect_at_eof")
                add(if (isLiveRadio) "1" else "0")
                add("-reconnect_streamed")
                add("1")
                add("-reconnect_delay_max")
                add("5")
                add("-user_agent")
                add("DJ-Linux/4.1.5 (FFmpeg Audio)")
                add("-headers")
                add("Icy-MetaData: 0\r\n")
            }
            add("-i")
            add(source)
            add("-vn")
            add("-sn")
            add("-dn")
            add("-f")
            add("s16le")
            add("-acodec")
            add("pcm_s16le")
            add("-ar")
            add("44100")
            add("-ac")
            add("2")
            add("pipe:1")
        }

        val process = ProcessBuilder(cmd)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()

        val buffered = BufferedInputStream(process.inputStream, 64 * 1024)
        // Verify that ffmpeg actually produces audio bytes before returning the stream
        buffered.mark(8192)
        val probe = ByteArray(1024)
        val firstRead = buffered.read(probe)
        if (firstRead <= 0) {
            runCatching { buffered.close() }
            runCatching {
                process.destroy()
                if (!process.waitFor(1, TimeUnit.SECONDS)) process.destroyForcibly()
            }
            throw IOException("FFmpeg could not decode audio stream: $source")
        }
        buffered.reset()

        val pcmFormat = AudioFormat(
            AudioFormat.Encoding.PCM_SIGNED,
            44_100f,
            16,
            2,
            4,
            44_100f,
            false
        )
        val processStream = object : FilterInputStream(buffered) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    runCatching {
                        process.destroy()
                        if (!process.waitFor(1, TimeUnit.SECONDS)) {
                            process.destroyForcibly()
                        }
                    }
                }
            }
        }
        return AudioInputStream(processStream, pcmFormat, AudioSystem.NOT_SPECIFIED.toLong())
    }

    private fun resolveRemoteUrlAndPlaylist(initialUrl: String, track: DesktopTrack): String {
        val ext = initialUrl.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in setOf("m3u", "pls", "xspf")) {
            return runCatching {
                val conn = openHttpConnectionFollowingRedirects(initialUrl, track, readTimeoutOverrideMs = 10_000)
                try {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    extractFirstStreamUrlFromPlaylistText(body) ?: initialUrl
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(initialUrl)
        }
        return initialUrl
    }

    private fun openHttpConnectionFollowingRedirects(
        startUrl: String,
        track: DesktopTrack,
        maxRedirects: Int = 8,
        readTimeoutOverrideMs: Int? = null
    ): HttpURLConnection {
        var currentUrl = startUrl
        var redirects = 0
        while (true) {
            val connection = (URI.create(currentUrl).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = readTimeoutOverrideMs ?: if (usesRadioSpecificHttpTransport(track)) 25_000 else 30_000
                // Handle redirects manually so HTTP <-> HTTPS cross-protocol redirects always succeed
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "DJ-Linux/4.1.5 (Linux Audio)")
                setRequestProperty("Accept", "audio/mpeg,audio/ogg,audio/flac,audio/wav,audio/*,*/*")
                setRequestProperty("Accept-Encoding", "identity")
                when {
                    usesRadioSpecificHttpTransport(track) -> {
                        setRequestProperty("Icy-MetaData", "0")
                        setRequestProperty("Referer", "https://www.radio-browser.info/")
                    }
                    track.sourceType == "ALBUMATY" -> setRequestProperty("Referer", "https://www.albumaty.com/")
                    track.sourceType == "HIBA" -> setRequestProperty("Referer", "https://www.hibamusic.com/")
                    track.sourceType == "AUDIUS" -> setRequestProperty("Referer", "https://audius.co/")
                    track.sourceType == "QURAN" -> setRequestProperty("Referer", "https://mp3quran.net/")
                }
            }
            val code = try {
                connection.responseCode
            } catch (error: Exception) {
                connection.disconnect()
                throw IOException("Could not connect to audio source: ${error.message ?: error.javaClass.simpleName}", error)
            }
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = connection.getHeaderField("Location")?.trim().orEmpty()
                connection.disconnect()
                if (location.isBlank() || redirects >= maxRedirects) {
                    throw IOException("Audio source redirect failed (HTTP $code)")
                }
                currentUrl = URI.create(currentUrl).resolve(location).toString()
                redirects++
                continue
            }
            if (code !in 200..299) {
                val detail = runCatching { connection.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
                connection.disconnect()
                throw IOException("Audio source returned HTTP $code${if (detail.isBlank()) "" else ": ${detail.take(160)}"}")
            }
            return connection
        }
    }

    private fun estimateDurationMs(track: DesktopTrack, stream: AudioInputStream, format: AudioFormat): Long {
        if (track.durationMs > 0L) return track.durationMs
        if (stream.frameLength > 0 && format.frameRate > 0f) {
            return ((stream.frameLength / format.frameRate) * 1000f).toLong()
        }
        if (!track.isRemote) {
            val fileFormat = runCatching { AudioSystem.getAudioFileFormat(File(track.pathOrUrl)) }.getOrNull()
            val microseconds = fileFormat?.properties()?.get("duration") as? Long
            if (microseconds != null && microseconds > 0) return microseconds / 1000L
        }
        return 0L
    }

    private suspend fun writeFully(line: SourceDataLine, bytes: ByteArray, length: Int, sessionId: Long) {
        var offset = 0
        while (offset < length && currentCoroutineContext().isActive && playbackSessionCounter.get() == sessionId) {
            if (!line.isOpen) return
            val written = line.write(bytes, offset, length - offset)
            if (written > 0) {
                offset += written
            } else {
                // Do not spin if the audio line temporarily cannot accept data.
                delay(2)
            }
        }
    }

    companion object {
        private val cachedFfmpegAvailable: Boolean by lazy {
            runCatching {
                val proc = ProcessBuilder("ffmpeg", "-version")
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
                proc.waitFor(3, TimeUnit.SECONDS) && proc.exitValue() == 0
            }.getOrDefault(false)
        }

        fun isFfmpegAvailable(): Boolean = cachedFfmpegAvailable

        fun listOutputMixers(): List<String> = runCatching {
            AudioSystem.getMixerInfo().filter { info ->
                runCatching { AudioSystem.getMixer(info).sourceLineInfo.isNotEmpty() }.getOrDefault(false)
            }.map { it.name }.distinct()
        }.getOrDefault(emptyList())

        fun generateDeterministicWaveform(seed: String, bars: Int = 140): List<Float> {
            var h = seed.hashCode()
            if (h == 0) h = 1337
            return List(bars) { idx ->
                h = h xor (h shl 13)
                h = h xor (h ushr 17)
                h = h xor (h shl 5)
                val raw = (abs(h) % 1000) / 1000f
                val envelope = sin(PI * (idx + 1).toDouble() / (bars + 1).toDouble()).toFloat()
                (0.18f + raw * 0.62f * (0.45f + 0.55f * envelope)).coerceIn(0.12f, 1.0f)
            }
        }
    }
}

internal data class FrameAlignedReadResult(
    val validBytes: Int,
    val nextLeftoverCount: Int,
    val eof: Boolean
)

/**
 * Reads from [stream] while preserving any trailing partial PCM frame bytes across calls.
 * Never discards leftover bytes, preventing 16-bit stereo sample byte-misalignment noise.
 */
internal fun readFrameAlignedChunk(
    stream: InputStream,
    buffer: ByteArray,
    leftoverBuf: ByteArray,
    leftoverCount: Int,
    frameSize: Int
): FrameAlignedReadResult {
    val safeFrameSize = frameSize.coerceAtLeast(2)
    val safeLeftover = leftoverCount.coerceIn(0, min(safeFrameSize - 1, leftoverBuf.size))
    if (safeLeftover > 0) {
        System.arraycopy(leftoverBuf, 0, buffer, 0, safeLeftover)
    }
    val readCapacity = (buffer.size - safeLeftover).coerceAtLeast(1)
    val read = stream.read(buffer, safeLeftover, readCapacity)
    if (read <= 0) {
        return FrameAlignedReadResult(validBytes = 0, nextLeftoverCount = 0, eof = true)
    }
    val total = safeLeftover + read
    val nextLeftover = total % safeFrameSize
    val validBytes = total - nextLeftover
    if (nextLeftover > 0) {
        System.arraycopy(buffer, validBytes, leftoverBuf, 0, nextLeftover)
    }
    return FrameAlignedReadResult(validBytes = validBytes, nextLeftoverCount = nextLeftover, eof = false)
}

internal fun extractFirstStreamUrlFromPlaylistText(body: String): String? {
    if (body.isBlank()) return null
    val lines = body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    // M3U / direct lines
    val direct = lines.firstOrNull {
        !it.startsWith("#") && (it.startsWith("http://", true) || it.startsWith("https://", true))
    }
    if (direct != null) return direct
    // PLS format: File1=http://...
    val pls = lines.firstOrNull { it.startsWith("File", ignoreCase = true) && it.contains("=") }
        ?.substringAfter('=')
        ?.trim()
        ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    if (pls != null) return pls
    // XSPF <location>http://...</location>
    val xspf = Regex("""<location>\s*(https?://[^<\s]+)\s*</location>""", RegexOption.IGNORE_CASE)
        .find(body)?.groupValues?.get(1)
    return xspf
}

/**
 * 8-Pad DJ Soundboard & Sampler Engine with real synthesized PCM club FX
 * (Air Horn, Club Siren, Synth Riser, Sub Bass Drop, Festival Impact, Stadium Clap, Laser Zap, Custom File).
 */
object DjSamplerEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    enum class PadType(val titleEn: String, val titleAr: String) {
        AIR_HORN("Air Horn", "بوق الحفلة"),
        CLUB_SIREN("Club Siren", "صافرة النادي"),
        SYNTH_RISER("Synth Riser", "تصاعد سينث"),
        BASS_DROP("Sub Drop", "دروب باس"),
        IMPACT_HIT("Impact Hit", "ضربة إيقاع"),
        STADIUM_CLAP("Stadium Clap", "تصفيق"),
        LASER_ZAP("Laser Zap", "ليزر دي جي"),
        VOCAL_YEAH("Crowd Hype", "حماس الجمهور")
    }

    fun triggerPad(pad: PadType, volume: Float = 0.85f) {
        scope.launch {
            runCatching {
                val sampleRate = 44100f
                val format = AudioFormat(sampleRate, 16, 2, true, false)
                val info = DataLine.Info(SourceDataLine::class.java, format)
                val line = AudioSystem.getLine(info) as SourceDataLine
                line.open(format, 8192)
                line.start()

                val durationSec = when (pad) {
                    PadType.AIR_HORN -> 0.75f
                    PadType.CLUB_SIREN -> 0.95f
                    PadType.SYNTH_RISER -> 1.15f
                    PadType.BASS_DROP -> 0.85f
                    PadType.IMPACT_HIT -> 0.50f
                    PadType.STADIUM_CLAP -> 0.35f
                    PadType.LASER_ZAP -> 0.45f
                    PadType.VOCAL_YEAH -> 0.65f
                }
                val totalFrames = (sampleRate * durationSec).toInt()
                val pcmBytes = ByteArray(totalFrames * 4)
                var phase1 = 0.0
                var phase2 = 0.0
                var phase3 = 0.0
                var noiseSeed = 987654321

                for (i in 0 until totalFrames) {
                    val t = i / sampleRate
                    val normT = i.toFloat() / totalFrames.toFloat()
                    val env = when (pad) {
                        PadType.SYNTH_RISER -> normT * (1f - (normT - 0.9f).coerceAtLeast(0f) * 10f)
                        else -> (1f - normT * 0.85f).coerceIn(0f, 1f)
                    }

                    val sample: Float = when (pad) {
                        PadType.AIR_HORN -> {
                            phase1 += 2.0 * PI * 435.0 / sampleRate
                            phase2 += 2.0 * PI * 580.0 / sampleRate
                            phase3 += 2.0 * PI * 695.0 / sampleRate
                            val raw = (sin(phase1) + 0.8 * sin(phase2) + 0.6 * sin(phase3)).toFloat()
                            kotlin.math.tanh((raw * 1.6f).toDouble()).toFloat() * env * 0.55f
                        }
                        PadType.CLUB_SIREN -> {
                            val freq = 520.0 + 380.0 * sin(2.0 * PI * 3.2 * t)
                            phase1 += 2.0 * PI * freq / sampleRate
                            sin(phase1).toFloat() * env * 0.55f
                        }
                        PadType.SYNTH_RISER -> {
                            val freq = 180.0 + 1600.0 * (normT * normT)
                            phase1 += 2.0 * PI * freq / sampleRate
                            phase2 += 2.0 * PI * (freq * 1.5) / sampleRate
                            ((sin(phase1) + 0.5 * sin(phase2)).toFloat()) * env * 0.45f
                        }
                        PadType.BASS_DROP -> {
                            val freq = 140.0 * (1.0 - 0.72 * normT).coerceAtLeast(0.22)
                            phase1 += 2.0 * PI * freq / sampleRate
                            sin(phase1).toFloat() * env * 0.78f
                        }
                        PadType.IMPACT_HIT -> {
                            noiseSeed = noiseSeed xor (noiseSeed shl 13)
                            noiseSeed = noiseSeed xor (noiseSeed ushr 17)
                            noiseSeed = noiseSeed xor (noiseSeed shl 5)
                            val noise = ((noiseSeed and 0xFFFF) / 32768f) - 1f
                            phase1 += 2.0 * PI * (95.0 * (1.0 - normT * 0.5)) / sampleRate
                            (sin(phase1).toFloat() * 0.65f + noise * 0.35f) * (1f - normT) * (1f - normT) * 0.75f
                        }
                        PadType.STADIUM_CLAP -> {
                            noiseSeed = noiseSeed xor (noiseSeed shl 13)
                            noiseSeed = noiseSeed xor (noiseSeed ushr 17)
                            noiseSeed = noiseSeed xor (noiseSeed shl 5)
                            val noise = ((noiseSeed and 0xFFFF) / 32768f) - 1f
                            val burst = if (t < 0.015f || (t in 0.022f..0.038f) || t > 0.045f) 1f else 0.25f
                            noise * burst * (1f - normT) * (1f - normT) * 0.7f
                        }
                        PadType.LASER_ZAP -> {
                            val freq = 1800.0 * kotlin.math.exp(-6.5 * normT.toDouble()) + 90.0
                            phase1 += 2.0 * PI * freq / sampleRate
                            sin(phase1).toFloat() * env * 0.6f
                        }
                        PadType.VOCAL_YEAH -> {
                            val f1 = 310.0 - 40.0 * normT
                            val f2 = 620.0 - 80.0 * normT
                            val f3 = 1240.0
                            phase1 += 2.0 * PI * f1 / sampleRate
                            phase2 += 2.0 * PI * f2 / sampleRate
                            phase3 += 2.0 * PI * f3 / sampleRate
                            ((sin(phase1) + 0.65 * sin(phase2) + 0.35 * sin(phase3)).toFloat()) * env * 0.48f
                        }
                    }

                    val scaled = (sample * volume.coerceIn(0f, 1f)).coerceIn(-0.98f, 0.98f)
                    val sShort = (scaled * 32767f).toInt().toShort()
                    val offset = i * 4
                    pcmBytes[offset] = (sShort.toInt() and 0xFF).toByte()
                    pcmBytes[offset + 1] = ((sShort.toInt() shr 8) and 0xFF).toByte()
                    pcmBytes[offset + 2] = pcmBytes[offset]
                    pcmBytes[offset + 3] = pcmBytes[offset + 1]
                }

                line.write(pcmBytes, 0, pcmBytes.size)
                line.drain()
                line.stop()
                line.close()
            }
        }
    }
}

/**
 * Live Master WAV Recorder writing standard RIFF/WAVE 16-bit stereo PCM files.
 */
class LiveMixWavRecorder(
    val file: File,
    sampleRate: Int,
    channels: Int
) : AutoCloseable {
    private val raf: RandomAccessFile
    private var dataSize = 0L

    init {
        file.parentFile?.mkdirs()
        raf = RandomAccessFile(file, "rw")
        raf.setLength(0)
        writeWavHeader(sampleRate, channels, 0)
    }

    @Synchronized
    fun writePcm16Stereo(bytes: ByteArray, length: Int) {
        if (length <= 0) return
        raf.write(bytes, 0, length)
        dataSize += length
    }

    @Synchronized
    override fun close() {
        runCatching {
            val totalDataLen = (36 + dataSize).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            val subchunk2Size = dataSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            raf.seek(4)
            raf.write(intLe(totalDataLen))
            raf.seek(40)
            raf.write(intLe(subchunk2Size))
            raf.close()
        }
    }

    private fun writeWavHeader(sampleRate: Int, channels: Int, initialDataBytes: Int) {
        val byteRate = sampleRate * channels * 2
        val blockAlign = (channels * 2).toShort()
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + initialDataBytes)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(initialDataBytes)
        }
        raf.write(header.array())
    }

    private fun intLe(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
}
