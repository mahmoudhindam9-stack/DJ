package com.djdesktop.linux

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.net.URL
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

data class AudioEngineSnapshot(
    val track: DesktopTrack? = null,
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null
)

object DesktopEqualizerState {
    @Volatile var enabled: Boolean = true
    @Volatile var preampDb: Float = 0f
    @Volatile var levelsDb: List<Float> = List(10) { 0f }
    @Volatile var version: Long = 0L

    @Synchronized
    fun setBand(index: Int, value: Float) {
        if (index !in 0 until 10) return
        levelsDb = levelsDb.toMutableList().also { it[index] = value.coerceIn(-12f, 12f) }
        version++
    }

    @Synchronized
    fun updateEnabled(value: Boolean) {
        enabled = value
        version++
    }

    @Synchronized
    fun setPreamp(value: Float) {
        preampDb = value.coerceIn(-12f, 12f)
        version++
    }
}

private class Biquad {
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var z1 = 0f
    private var z2 = 0f

    fun setPeaking(freq: Float, gainDb: Float, q: Float, sampleRate: Float) {
        val safeRate = sampleRate.coerceAtLeast(1f)
        val safeFreq = freq.coerceIn(1f, safeRate * 0.45f)
        val a = 10.0.pow(gainDb.toDouble() / 40.0).toFloat()
        val w0 = 2f * PI.toFloat() * safeFreq / safeRate
        val alpha = sin(w0) / (2f * q.coerceAtLeast(0.1f))
        val cosW0 = cos(w0)
        val a0 = 1f + alpha / a
        b0 = (1f + alpha * a) / a0
        b1 = (-2f * cosW0) / a0
        b2 = (1f - alpha * a) / a0
        a1 = (-2f * cosW0) / a0
        a2 = (1f - alpha / a) / a0
        reset()
    }

    fun process(input: Float): Float {
        val output = b0 * input + z1
        z1 = b1 * input - a1 * output + z2
        z2 = b2 * input - a2 * output
        return output
    }

    fun reset() {
        z1 = 0f
        z2 = 0f
    }
}

private class PcmEqualizer {
    private val frequencies = floatArrayOf(60f, 170f, 310f, 600f, 1000f, 3000f, 6000f, 12000f, 14000f, 16000f)
    private val filters = Array(2) { Array(10) { Biquad() } }
    private var appliedVersion = -1L
    private var rate = 44100f

    fun process(bytes: ByteArray, count: Int, format: AudioFormat, volume: Float) {
        if (count < 4) return
        val channels = format.channels.coerceIn(1, 2)
        val frameBytes = channels * 2
        val frames = count / frameBytes
        if (frames <= 0) return
        if (DesktopEqualizerState.version != appliedVersion || rate != format.sampleRate) {
            rate = format.sampleRate
            val levels = DesktopEqualizerState.levelsDb
            for (channel in 0 until channels) {
                for (band in 0 until frequencies.size) {
                    filters[channel][band].setPeaking(frequencies[band], if (DesktopEqualizerState.enabled) levels[band] else 0f, 1f, rate)
                }
            }
            appliedVersion = DesktopEqualizerState.version
        }

        val masterGain = 10.0.pow(DesktopEqualizerState.preampDb.toDouble() / 20.0).toFloat() * volume
        var offset = 0
        repeat(frames) {
            for (channel in 0 until channels) {
                val raw = ((bytes[offset + 1].toInt() shl 8) or (bytes[offset].toInt() and 0xff)).toShort()
                var sample = raw.toFloat() / 32768f
                if (DesktopEqualizerState.enabled) {
                    for (band in frequencies.indices) sample = filters[channel][band].process(sample)
                }
                sample = softLimit(sample * masterGain).coerceIn(-1f, 1f)
                val output = (sample * 32767f).toInt().coerceIn(-32768, 32767)
                bytes[offset] = (output and 0xff).toByte()
                bytes[offset + 1] = ((output shr 8) and 0xff).toByte()
                offset += 2
            }
        }
    }

    private fun softLimit(value: Float): Float {
        val magnitude = abs(value)
        if (magnitude <= 0.82f) return value
        val excess = (magnitude - 0.82f) / 0.18f
        val compressed = 0.82f + 0.18f * tanh(excess)
        return if (value < 0f) -compressed else compressed
    }
}

/**
 * Desktop audio output used by the Linux port. It uses Java Sound and the
 * MP3/Vorbis/FLAC SPI decoders, so no Android Media3 or Android audio service
 * is required on Linux.
 */
class DesktopAudioEngine : AutoCloseable {
    private val mutableSnapshot = MutableStateFlow(AudioEngineSnapshot())
    val snapshot: StateFlow<AudioEngineSnapshot> = mutableSnapshot

    private val stopRequested = AtomicBoolean(false)
    private val pauseRequested = AtomicBoolean(false)
    private val processor = PcmEqualizer()
    @Volatile private var outputLine: SourceDataLine? = null
    @Volatile private var activeStream: AudioInputStream? = null
    @Volatile private var worker: Thread? = null
    @Volatile private var volume = 0.85f
    @Volatile private var currentTrack: DesktopTrack? = null
    @Volatile private var playbackGeneration: Long = 0L

    var onTrackEnded: (() -> Unit)? = null

    @Synchronized
    fun play(track: DesktopTrack, startAtMs: Long = 0L) {
        stop()
        val generation = playbackGeneration
        currentTrack = track
        stopRequested.set(false)
        pauseRequested.set(false)
        mutableSnapshot.value = AudioEngineSnapshot(
            track = track,
            isPlaying = true,
            durationMs = track.durationMs,
            positionMs = startAtMs.coerceAtLeast(0L)
        )
        worker = Thread({ decodeAndPlay(track, startAtMs.coerceAtLeast(0L), generation) }, "dj-linux-audio").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun pause() {
        if (worker == null || stopRequested.get()) return
        pauseRequested.set(true)
        runCatching { outputLine?.stop() }
        mutableSnapshot.value = mutableSnapshot.value.copy(isPlaying = false, isPaused = true)
    }

    @Synchronized
    fun resume() {
        if (worker == null || stopRequested.get()) return
        pauseRequested.set(false)
        runCatching { outputLine?.start() }
        mutableSnapshot.value = mutableSnapshot.value.copy(isPlaying = true, isPaused = false)
    }

    @Synchronized
    fun togglePause() {
        if (mutableSnapshot.value.isPaused) resume() else pause()
    }

    @Synchronized
    fun stop() {
        playbackGeneration++
        stopRequested.set(true)
        pauseRequested.set(false)
        runCatching { outputLine?.stop() }
        runCatching { outputLine?.flush() }
        runCatching { outputLine?.close() }
        runCatching { activeStream?.close() }
        outputLine = null
        activeStream = null
        worker?.interrupt()
        worker = null
        currentTrack = null
        mutableSnapshot.value = AudioEngineSnapshot()
    }

    fun setVolume(value: Float) {
        volume = value.coerceIn(0f, 1f)
    }

    fun seekTo(positionMs: Long) {
        val track = currentTrack ?: return
        if (track.isRemote) return
        val wasPaused = mutableSnapshot.value.isPaused
        play(track, positionMs)
        if (wasPaused) pause()
    }

    private fun decodeAndPlay(track: DesktopTrack, startAtMs: Long, generation: Long) {
        var source: AudioInputStream? = null
        var decoded: AudioInputStream? = null
        var line: SourceDataLine? = null
        try {
            source = openStream(track)
            activeStream = source
            val sourceFormat = source.format
            val sampleRate = sourceFormat.sampleRate.takeIf { it.isFinite() && it in 8000f..96000f } ?: 44100f
            val channels = sourceFormat.channels.takeIf { it in 1..2 } ?: 2
            val targetFormat = AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                sampleRate,
                16,
                channels,
                channels * 2,
                sampleRate,
                false
            )
            decoded = if (
                sourceFormat.encoding == AudioFormat.Encoding.PCM_SIGNED &&
                sourceFormat.sampleSizeInBits == 16 &&
                sourceFormat.channels == channels &&
                !sourceFormat.isBigEndian
            ) source else AudioSystem.getAudioInputStream(targetFormat, source)
            activeStream = decoded

            val info = DataLine.Info(SourceDataLine::class.java, targetFormat)
            line = AudioSystem.getLine(info) as SourceDataLine
            line.open(targetFormat, 64 * 1024)
            outputLine = line

            val bytesPerFrame = targetFormat.frameSize.coerceAtLeast(2)
            if (startAtMs > 0L && !track.isRemote) {
                val framesToSkip = (startAtMs * targetFormat.frameRate / 1000.0).toLong()
                var bytesToSkip = framesToSkip * bytesPerFrame
                while (bytesToSkip > 0L && !stopRequested.get()) {
                    val skipped = decoded.skip(bytesToSkip.coerceAtMost(1024L * 1024L))
                    if (skipped <= 0L) break
                    bytesToSkip -= skipped
                }
            }

            val startFrames = if (startAtMs > 0L) {
                (startAtMs * targetFormat.frameRate / 1000.0).toLong()
            } else 0L
            var framesWritten = startFrames
            val buffer = ByteArray(16 * 1024)
            line.start()

            while (!stopRequested.get()) {
                while (pauseRequested.get() && !stopRequested.get()) {
                    Thread.sleep(60)
                }
                if (stopRequested.get()) break

                val read = decoded.read(buffer, 0, buffer.size)
                if (read < 0) break
                if (read == 0) continue

                processor.process(buffer, read, targetFormat, volume)
                var offset = 0
                while (offset < read && !stopRequested.get()) {
                    offset += line.write(buffer, offset, read - offset)
                }

                framesWritten += read / bytesPerFrame
                val position = (framesWritten * 1000.0 / targetFormat.frameRate).toLong()
                val duration = if (track.durationMs > 0L) track.durationMs else 0L
                mutableSnapshot.value = mutableSnapshot.value.copy(
                    track = track,
                    isPlaying = !pauseRequested.get(),
                    isPaused = pauseRequested.get(),
                    positionMs = position,
                    durationMs = duration,
                    error = null
                )
            }

            if (!stopRequested.get()) {
                line.drain()
                mutableSnapshot.value = mutableSnapshot.value.copy(
                    isPlaying = false,
                    isPaused = false,
                    positionMs = mutableSnapshot.value.durationMs.takeIf { it > 0L } ?: mutableSnapshot.value.positionMs
                )
            }
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (error: Exception) {
            if (!stopRequested.get()) {
                mutableSnapshot.value = mutableSnapshot.value.copy(
                    isPlaying = false,
                    isPaused = false,
                    error = error.message ?: error.javaClass.simpleName
                )
            }
        } finally {
            runCatching { line?.stop() }
            runCatching { line?.close() }
            runCatching { decoded?.close() }
            if (source !== decoded) runCatching { source?.close() }
            if (outputLine === line) outputLine = null
            if (activeStream === decoded || activeStream === source) activeStream = null
            if (playbackGeneration == generation && !stopRequested.get()) {
                worker = null
                if (mutableSnapshot.value.error == null) onTrackEnded?.invoke()
            }
        }
    }

    private fun openStream(track: DesktopTrack): AudioInputStream {
        return if (track.isRemote) {
            val connection = URL(track.location).openConnection().apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "DJ-Desktop-Linux/4.0")
            }
            AudioSystem.getAudioInputStream(connection.getInputStream())
        } else {
            AudioSystem.getAudioInputStream(File(track.location))
        }
    }

    override fun close() = stop()
}
