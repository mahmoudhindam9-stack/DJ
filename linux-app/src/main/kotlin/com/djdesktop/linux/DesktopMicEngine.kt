package com.djdesktop.linux

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.RandomAccessFile
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.Mixer
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.TargetDataLine

class DesktopMicEngine : AutoCloseable {
    private val mutableStatus = MutableStateFlow("Ready")
    val status: StateFlow<String> = mutableStatus

    @Volatile private var running = false
    @Volatile private var inputLine: TargetDataLine? = null
    @Volatile private var outputLine: SourceDataLine? = null
    @Volatile private var worker: Thread? = null

    fun start(deviceName: String? = null, recordFile: File? = null, echoEnabled: Boolean = true) {
        stop()
        running = true
        mutableStatus.value = if (recordFile == null) "Starting microphone…" else "Starting microphone recording…"
        worker = Thread({
            var input: TargetDataLine? = null
            var output: SourceDataLine? = null
            var recorder: WavRecorder? = null
            try {
                val format = AudioFormat(44_100f, 16, 1, true, false)
                val mixerInfo = AudioSystem.getMixerInfo().firstOrNull { it.name == deviceName }
                val mixer: Mixer? = mixerInfo?.let { AudioSystem.getMixer(it) }
                val inputInfo = DataLine.Info(TargetDataLine::class.java, format)
                input = if (mixer != null && mixer.isLineSupported(inputInfo)) {
                    mixer.getLine(inputInfo) as TargetDataLine
                } else {
                    AudioSystem.getTargetDataLine(format)
                }
                val outputInfo = DataLine.Info(SourceDataLine::class.java, format)
                output = AudioSystem.getLine(outputInfo) as SourceDataLine
                input.open(format, 8192)
                output.open(format, 8192)
                inputLine = input
                outputLine = output
                if (recordFile != null) {
                    recordFile.parentFile?.mkdirs()
                    recorder = WavRecorder(recordFile, format)
                }
                input.start()
                output.start()
                mutableStatus.value = if (recordFile == null) "Microphone monitoring" else "Recording WAV: ${recordFile.name}"

                val delaySamples = IntArray(13_230)
                var delayPosition = 0
                val buffer = ByteArray(4096)
                while (running) {
                    val read = input.read(buffer, 0, buffer.size)
                    if (read <= 0) continue
                    if (echoEnabled) {
                        var i = 0
                        while (i + 1 < read) {
                            val dry = ((buffer[i + 1].toInt() shl 8) or (buffer[i].toInt() and 0xff)).toShort().toInt()
                            val delayed = delaySamples[delayPosition]
                            val mixed = (dry + delayed * 0.28f).toInt().coerceIn(-32768, 32767)
                            delaySamples[delayPosition] = (dry + delayed * 0.34f).toInt().coerceIn(-32768, 32767)
                            buffer[i] = (mixed and 0xff).toByte()
                            buffer[i + 1] = ((mixed shr 8) and 0xff).toByte()
                            delayPosition = (delayPosition + 1) % delaySamples.size
                            i += 2
                        }
                    }
                    recorder?.write(buffer, read)
                    var offset = 0
                    while (offset < read && running) {
                        offset += output.write(buffer, offset, read - offset)
                    }
                }
            } catch (error: Exception) {
                if (running) mutableStatus.value = "Microphone error: ${error.message ?: error.javaClass.simpleName}"
            } finally {
                runCatching { input?.stop() }
                runCatching { input?.close() }
                runCatching { output?.stop() }
                runCatching { output?.flush() }
                runCatching { output?.close() }
                val savedFile = runCatching { recorder?.finish() }.getOrNull()
                inputLine = null
                outputLine = null
                running = false
                if (savedFile != null && savedFile.exists()) {
                    mutableStatus.value = "Saved recording: ${savedFile.absolutePath}"
                } else if (!mutableStatus.value.startsWith("Microphone error")) {
                    mutableStatus.value = "Ready"
                }
                worker = null
            }
        }, "dj-linux-microphone").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        runCatching { inputLine?.stop() }
        runCatching { inputLine?.close() }
        runCatching { outputLine?.stop() }
        runCatching { outputLine?.close() }
        worker?.interrupt()
    }

    override fun close() = stop()
}

private class WavRecorder(private val file: File, format: AudioFormat) {
    private val output = RandomAccessFile(file, "rw")
    private var dataBytes = 0L
    private var finished = false

    init {
        output.setLength(0L)
        output.writeBytes("RIFF")
        writeIntLE(0)
        output.writeBytes("WAVE")
        output.writeBytes("fmt ")
        writeIntLE(16)
        writeShortLE(1)
        writeShortLE(format.channels)
        writeIntLE(format.sampleRate.toInt())
        writeIntLE(format.sampleRate.toInt() * format.frameSize)
        writeShortLE(format.frameSize)
        writeShortLE(format.sampleSizeInBits)
        output.writeBytes("data")
        writeIntLE(0)
    }

    @Synchronized
    fun write(bytes: ByteArray, count: Int) {
        if (finished || count <= 0) return
        output.write(bytes, 0, count)
        dataBytes += count
    }

    @Synchronized
    fun finish(): File {
        if (!finished) {
            output.seek(4)
            writeIntLE((36L + dataBytes).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            output.seek(40)
            writeIntLE(dataBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            output.fd.sync()
            output.close()
            finished = true
        }
        return file
    }

    private fun writeShortLE(value: Int) {
        output.write(value and 0xff)
        output.write((value shr 8) and 0xff)
    }

    private fun writeIntLE(value: Int) {
        output.write(value and 0xff)
        output.write((value shr 8) and 0xff)
        output.write((value shr 16) and 0xff)
        output.write((value shr 24) and 0xff)
    }
}
