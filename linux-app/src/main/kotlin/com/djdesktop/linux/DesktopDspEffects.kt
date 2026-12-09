package com.djdesktop.linux

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.Base64
import java.util.prefs.Preferences
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

enum class DspTarget {
    MASTER,
    DECK_A,
    DECK_B
}

data class DspEffectParameters(
    val preampDb: Float = 0f,
    // 1. Reverb
    val reverbEnabled: Boolean = false,
    val reverbRoomSize: Float = 0.65f,
    val reverbDamping: Float = 0.45f,
    val reverbWetMix: Float = 0.28f,
    // 2. Flanger
    val flangerEnabled: Boolean = false,
    val flangerRateHz: Float = 0.45f,
    val flangerDepth: Float = 0.70f,
    val flangerFeedback: Float = 0.50f,
    val flangerMix: Float = 0.45f,
    // 3. Echo / Delay
    val echoEnabled: Boolean = false,
    val echoDelayMs: Float = 320f,
    val echoFeedback: Float = 0.42f,
    val echoWetMix: Float = 0.32f,
    // 4. Chorus
    val chorusEnabled: Boolean = false,
    val chorusRateHz: Float = 0.85f,
    val chorusDepth: Float = 0.60f,
    val chorusMix: Float = 0.38f,
    // 5. Phaser
    val phaserEnabled: Boolean = false,
    val phaserRateHz: Float = 0.55f,
    val phaserDepth: Float = 0.75f,
    val phaserFeedback: Float = 0.45f,
    val phaserMix: Float = 0.45f,
    // 6. Distortion
    val distortionEnabled: Boolean = false,
    val distortionDrive: Float = 3.2f,
    val distortionTone: Float = 0.65f,
    val distortionMix: Float = 0.40f,
    // 7. Resonant Low-Pass & High-Pass Filters
    val lpfEnabled: Boolean = false,
    val lpfCutoffHz: Float = 12000f,
    val lpfResonanceQ: Float = 1.2f,
    val hpfEnabled: Boolean = false,
    val hpfCutoffHz: Float = 35f,
    val hpfResonanceQ: Float = 1.1f,
    // 8. Bass & Stereo Enhancement
    val subBassBoostDb: Float = 0f,
    val trebleClarityPercent: Float = 0f,
    val stereoWidth: Float = 1.0f, // 0 = mono, 1 = normal, 2 = ultra-wide
    val panBalance: Float = 0.0f,  // -1 = Left, 0 = Center, +1 = Right
    val softLimiterEnabled: Boolean = true,
    val autoGainNormalization: Boolean = false
)

data class DeckThreeBandEq(
    val lowDb: Float = 0f,
    val midDb: Float = 0f,
    val highDb: Float = 0f,
    val killLow: Boolean = false,
    val killMid: Boolean = false,
    val killHigh: Boolean = false,
    val trimDb: Float = 0f
)

object DesktopEqualizerState {
    val frequencies = listOf(31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    // The first 15 presets follow the Pro Studio Equalizer quick-preset strip.
    val presets: Map<String, List<Float>> = linkedMapOf(
        "Flat" to List(10) { 0f },
        "Bass Boost" to listOf(7f, 6f, 5f, 2f, 0f, 0f, 0f, 1f, 2f, 2f),
        "Treble Boost" to listOf(-2f, -2f, -1f, 0f, 0f, 1f, 3f, 5f, 7f, 8f),
        "Vocal" to listOf(-2f, -1f, 0f, 2f, 5f, 6f, 4f, 2f, 0f, -1f),
        "Rock" to listOf(5f, 4f, 2f, -1f, -2f, 0f, 3f, 5f, 6f, 5f),
        "Pop" to listOf(-1f, 2f, 4f, 5f, 3f, 0f, 1f, 3f, 4f, 3f),
        "Jazz" to listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 2f, 3f, 4f),
        "Electronic" to listOf(4f, 3f, 1f, -1f, 0f, 2f, 1f, 3f, 4f, 4f),
        "Classical" to listOf(4f, 3f, 2f, 1f, -2f, -2f, 0f, 2f, 4f, 5f),
        "Hip Hop" to listOf(6f, 5f, 3f, 1f, -1f, 0f, 1f, 2f, 3f, 3f),
        "Dance" to listOf(5f, 4f, 2f, 0f, 1f, 2f, 3f, 4f, 4f, 3f),
        "Live" to listOf(2f, 2f, 1f, 0f, 1f, 2f, 3f, 2f, 1f, 0f),
        "Club" to listOf(4f, 6f, 4f, 1f, 0f, 0f, 2f, 4f, 5f, 3f),
        "Acoustic" to listOf(4f, 3f, 1f, 1f, 2f, 1f, 3f, 4f, 3f, 2f),
        "Techno" to listOf(5f, 4f, 2f, 0f, -1f, 1f, 3f, 5f, 6f, 5f),
        "Arabic Tarab / Oud" to listOf(3f, 4f, 2f, 1f, 4f, 5f, 3f, 2f, 3f, 2f),
        "Sudanese Groove" to listOf(5f, 6f, 3f, 1f, 2f, 4f, 3f, 2f, 4f, 3f),
        "Afrobeat Punch" to listOf(6f, 7f, 4f, 0f, -1f, 2f, 4f, 5f, 5f, 4f),
        "Late Night Warmth" to listOf(4f, 5f, 3f, 1f, 0f, -1f, -2f, -1f, 1f, 2f)
    )

    private val preferences = Preferences.userNodeForPackage(DesktopEqualizerState::class.java)
    private val _savedPresets = MutableStateFlow(loadSavedPresets())
    val savedPresets: StateFlow<Map<String, List<Float>>> = _savedPresets

    private val _graphicEqEnabled = MutableStateFlow(true)
    val graphicEqEnabled: StateFlow<Boolean> = _graphicEqEnabled

    private val _bandsDb = MutableStateFlow(List(10) { 0f })
    val bandsDb: StateFlow<List<Float>> = _bandsDb

    private val _activePresetName = MutableStateFlow("Flat")
    val activePresetName: StateFlow<String> = _activePresetName

    private fun loadSavedPresets(): Map<String, List<Float>> {
        val raw = preferences.get("savedEqPresetsV1", "")
        return raw.lineSequence().mapNotNull { line ->
            runCatching {
                val encodedName = line.substringBefore('\t', "")
                val encodedValues = line.substringAfter('\t', "")
                if (encodedName.isBlank() || encodedValues.isBlank()) return@mapNotNull null
                val name = String(Base64.getUrlDecoder().decode(encodedName), Charsets.UTF_8)
                val values = encodedValues.split(',').mapNotNull { it.toFloatOrNull() }
                if (name.isBlank() || values.size != 10) null
                else name to values.map { it.coerceIn(-15f, 15f) }
            }.getOrNull()
        }.toMap()
    }

    fun saveCurrentPreset(name: String): Boolean {
        val cleanName = name.trim().take(40)
        if (cleanName.isBlank()) return false
        val updated = _savedPresets.value.toMutableMap()
        updated[cleanName] = _bandsDb.value
        val serialized = updated.entries.joinToString("\n") { (presetName, values) ->
            val encodedName = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(presetName.toByteArray(Charsets.UTF_8))
            "$encodedName\t" + values.joinToString(",")
        }
        return runCatching {
            preferences.put("savedEqPresetsV1", serialized)
            _savedPresets.value = updated
            _activePresetName.value = cleanName
            true
        }.getOrDefault(false)
    }

    fun setGraphicEqEnabled(enabled: Boolean) {
        if (_graphicEqEnabled.value != enabled) {
            _graphicEqEnabled.value = enabled
            version++
        }
    }

    fun resetEqualizer(target: DspTarget) {
        applyPreset("Flat")
        updateFx(target) {
            it.copy(preampDb = 0f, subBassBoostDb = 0f, trebleClarityPercent = 0f)
        }
        setGraphicEqEnabled(true)
    }

    private val _masterFx = MutableStateFlow(DspEffectParameters())
    val masterFx: StateFlow<DspEffectParameters> = _masterFx

    private val _deckAFx = MutableStateFlow(DspEffectParameters())
    val deckAFx: StateFlow<DspEffectParameters> = _deckAFx

    private val _deckBFx = MutableStateFlow(DspEffectParameters())
    val deckBFx: StateFlow<DspEffectParameters> = _deckBFx

    private val _deckAEq = MutableStateFlow(DeckThreeBandEq())
    val deckAEq: StateFlow<DeckThreeBandEq> = _deckAEq

    private val _deckBEq = MutableStateFlow(DeckThreeBandEq())
    val deckBEq: StateFlow<DeckThreeBandEq> = _deckBEq

    @Volatile
    var version: Long = 0L
        private set

    fun setBand(index: Int, gainDb: Float) {
        if (index !in 0 until 10) return
        val next = _bandsDb.value.toMutableList()
        next[index] = gainDb.coerceIn(-15f, 15f)
        _bandsDb.value = next
        _activePresetName.value = "Custom"
        version++
    }

    fun setAll(gainsDb: List<Float>, presetName: String = "Custom") {
        _bandsDb.value = List(10) { idx -> gainsDb.getOrElse(idx) { 0f }.coerceIn(-15f, 15f) }
        _activePresetName.value = presetName
        version++
    }

    fun applyPreset(name: String) {
        val gains = _savedPresets.value[name] ?: presets[name] ?: return
        setAll(gains, name)
    }

    fun getFx(target: DspTarget): DspEffectParameters = when (target) {
        DspTarget.MASTER -> _masterFx.value
        DspTarget.DECK_A -> _deckAFx.value
        DspTarget.DECK_B -> _deckBFx.value
    }

    fun updateFx(target: DspTarget, transform: (DspEffectParameters) -> DspEffectParameters) {
        when (target) {
            DspTarget.MASTER -> _masterFx.value = transform(_masterFx.value)
            DspTarget.DECK_A -> _deckAFx.value = transform(_deckAFx.value)
            DspTarget.DECK_B -> _deckBFx.value = transform(_deckBFx.value)
        }
        version++
    }

    fun updateDeckEq(isDeckA: Boolean, transform: (DeckThreeBandEq) -> DeckThreeBandEq) {
        if (isDeckA) {
            _deckAEq.value = transform(_deckAEq.value)
        } else {
            _deckBEq.value = transform(_deckBEq.value)
        }
        version++
    }

    /**
     * Evaluates the composite frequency response curve (in dB) at any frequency in 20..20000 Hz,
     * combining the 10-band graphic EQ, sub-bass shelf, and active resonant LPF/HPF.
     */
    fun evaluateFrequencyResponseDb(freqHz: Float, target: DspTarget = DspTarget.MASTER): Float {
        val f = freqHz.coerceIn(20f, 20000f)
        val logF = ln(f.toDouble())
        val gains = _bandsDb.value
        val fx = getFx(target)
        var totalDb = fx.preampDb

        for (i in frequencies.indices) {
            val center = frequencies[i].toDouble()
            val logCenter = ln(center)
            val octaveDist = (logF - logCenter) / ln(2.0)
            val bandwidthOct = 0.72
            val weight = kotlin.math.exp(-(octaveDist * octaveDist) / (2.0 * bandwidthOct * bandwidthOct)).toFloat()
            totalDb += gains[i] * weight
        }

        if (fx.subBassBoostDb > 0.05f) {
            val subWeight = (1.0 / (1.0 + (f / 85.0).pow(2.2))).toFloat()
            totalDb += fx.subBassBoostDb * subWeight
        }

        if (fx.hpfEnabled) {
            val ratio = (fx.hpfCutoffHz / f).toDouble()
            if (ratio > 0.5) {
                val atten = -12.0 * log10(1.0 + ratio.pow(4.0))
                val resPeak = (fx.hpfResonanceQ - 0.707f).coerceAtLeast(0f) *
                    kotlin.math.exp(-((ln(f / fx.hpfCutoffHz.toDouble())).pow(2.0)) / 0.12).toFloat() * 3.5f
                totalDb += atten.toFloat() + resPeak
            }
        }

        if (fx.lpfEnabled) {
            val ratio = (f / fx.lpfCutoffHz).toDouble()
            if (ratio > 0.5) {
                val atten = -12.0 * log10(1.0 + ratio.pow(4.0))
                val resPeak = (fx.lpfResonanceQ - 0.707f).coerceAtLeast(0f) *
                    kotlin.math.exp(-((ln(f / fx.lpfCutoffHz.toDouble())).pow(2.0)) / 0.12).toFloat() * 3.5f
                totalDb += atten.toFloat() + resPeak
            }
        }

        return totalDb.coerceIn(-24f, 24f)
    }

    fun exportConfigurationToJson(file: File, target: DspTarget = DspTarget.MASTER) {
        file.parentFile?.mkdirs()
        val fx = getFx(target)
        val bands = _bandsDb.value
        val json = buildString {
            append("{\n")
            append("  \"presetName\": \"${_activePresetName.value}\",\n")
            append("  \"target\": \"${target.name}\",\n")
            append("  \"bandsDb\": [${bands.joinToString(", ")}],\n")
            append("  \"graphicEqEnabled\": ${_graphicEqEnabled.value},\n")
            append("  \"preampDb\": ${fx.preampDb},\n")
            append("  \"reverbEnabled\": ${fx.reverbEnabled},\n")
            append("  \"reverbRoomSize\": ${fx.reverbRoomSize},\n")
            append("  \"reverbDamping\": ${fx.reverbDamping},\n")
            append("  \"reverbWetMix\": ${fx.reverbWetMix},\n")
            append("  \"flangerEnabled\": ${fx.flangerEnabled},\n")
            append("  \"flangerRateHz\": ${fx.flangerRateHz},\n")
            append("  \"flangerDepth\": ${fx.flangerDepth},\n")
            append("  \"flangerFeedback\": ${fx.flangerFeedback},\n")
            append("  \"flangerMix\": ${fx.flangerMix},\n")
            append("  \"echoEnabled\": ${fx.echoEnabled},\n")
            append("  \"echoDelayMs\": ${fx.echoDelayMs},\n")
            append("  \"echoFeedback\": ${fx.echoFeedback},\n")
            append("  \"echoWetMix\": ${fx.echoWetMix},\n")
            append("  \"chorusEnabled\": ${fx.chorusEnabled},\n")
            append("  \"chorusRateHz\": ${fx.chorusRateHz},\n")
            append("  \"chorusDepth\": ${fx.chorusDepth},\n")
            append("  \"chorusMix\": ${fx.chorusMix},\n")
            append("  \"phaserEnabled\": ${fx.phaserEnabled},\n")
            append("  \"phaserRateHz\": ${fx.phaserRateHz},\n")
            append("  \"phaserDepth\": ${fx.phaserDepth},\n")
            append("  \"phaserFeedback\": ${fx.phaserFeedback},\n")
            append("  \"phaserMix\": ${fx.phaserMix},\n")
            append("  \"distortionEnabled\": ${fx.distortionEnabled},\n")
            append("  \"distortionDrive\": ${fx.distortionDrive},\n")
            append("  \"distortionTone\": ${fx.distortionTone},\n")
            append("  \"distortionMix\": ${fx.distortionMix},\n")
            append("  \"lpfEnabled\": ${fx.lpfEnabled},\n")
            append("  \"lpfCutoffHz\": ${fx.lpfCutoffHz},\n")
            append("  \"lpfResonanceQ\": ${fx.lpfResonanceQ},\n")
            append("  \"hpfEnabled\": ${fx.hpfEnabled},\n")
            append("  \"hpfCutoffHz\": ${fx.hpfCutoffHz},\n")
            append("  \"hpfResonanceQ\": ${fx.hpfResonanceQ},\n")
            append("  \"subBassBoostDb\": ${fx.subBassBoostDb},\n")
            append("  \"trebleClarityPercent\": ${fx.trebleClarityPercent},\n")
            append("  \"stereoWidth\": ${fx.stereoWidth},\n")
            append("  \"panBalance\": ${fx.panBalance},\n")
            append("  \"softLimiterEnabled\": ${fx.softLimiterEnabled},\n")
            append("  \"autoGainNormalization\": ${fx.autoGainNormalization}\n")
            append("}\n")
        }
        file.writeText(json, Charsets.UTF_8)
    }

    fun importConfigurationFromJson(file: File, target: DspTarget = DspTarget.MASTER): Boolean {
        if (!file.isFile) return false
        return runCatching {
            val text = file.readText(Charsets.UTF_8)
            val bandsRaw = text.substringAfter("\"bandsDb\":", "").substringAfter("[", "").substringBefore("]", "")
            if (bandsRaw.isNotBlank()) {
                val parsedBands = bandsRaw.split(",").mapNotNull { it.trim().toFloatOrNull() }
                if (parsedBands.size == 10) {
                    setAll(parsedBands, "Imported")
                }
            }
            fun boolVal(key: String, def: Boolean): Boolean =
                Regex("\"$key\"\\s*:\\s*(true|false)").find(text)?.groupValues?.get(1)?.toBoolean() ?: def
            fun floatVal(key: String, def: Float): Float =
                Regex("\"$key\"\\s*:\\s*([-0-9.]+)").find(text)?.groupValues?.get(1)?.toFloatOrNull() ?: def

            setGraphicEqEnabled(boolVal("graphicEqEnabled", _graphicEqEnabled.value))
            updateFx(target) { cur ->
                cur.copy(
                    preampDb = floatVal("preampDb", cur.preampDb),
                    reverbEnabled = boolVal("reverbEnabled", cur.reverbEnabled),
                    reverbRoomSize = floatVal("reverbRoomSize", cur.reverbRoomSize),
                    reverbDamping = floatVal("reverbDamping", cur.reverbDamping),
                    reverbWetMix = floatVal("reverbWetMix", cur.reverbWetMix),
                    flangerEnabled = boolVal("flangerEnabled", cur.flangerEnabled),
                    flangerRateHz = floatVal("flangerRateHz", cur.flangerRateHz),
                    flangerDepth = floatVal("flangerDepth", cur.flangerDepth),
                    flangerFeedback = floatVal("flangerFeedback", cur.flangerFeedback),
                    flangerMix = floatVal("flangerMix", cur.flangerMix),
                    echoEnabled = boolVal("echoEnabled", cur.echoEnabled),
                    echoDelayMs = floatVal("echoDelayMs", cur.echoDelayMs),
                    echoFeedback = floatVal("echoFeedback", cur.echoFeedback),
                    echoWetMix = floatVal("echoWetMix", cur.echoWetMix),
                    chorusEnabled = boolVal("chorusEnabled", cur.chorusEnabled),
                    chorusRateHz = floatVal("chorusRateHz", cur.chorusRateHz),
                    chorusDepth = floatVal("chorusDepth", cur.chorusDepth),
                    chorusMix = floatVal("chorusMix", cur.chorusMix),
                    phaserEnabled = boolVal("phaserEnabled", cur.phaserEnabled),
                    phaserRateHz = floatVal("phaserRateHz", cur.phaserRateHz),
                    phaserDepth = floatVal("phaserDepth", cur.phaserDepth),
                    phaserFeedback = floatVal("phaserFeedback", cur.phaserFeedback),
                    phaserMix = floatVal("phaserMix", cur.phaserMix),
                    distortionEnabled = boolVal("distortionEnabled", cur.distortionEnabled),
                    distortionDrive = floatVal("distortionDrive", cur.distortionDrive),
                    distortionTone = floatVal("distortionTone", cur.distortionTone),
                    distortionMix = floatVal("distortionMix", cur.distortionMix),
                    lpfEnabled = boolVal("lpfEnabled", cur.lpfEnabled),
                    lpfCutoffHz = floatVal("lpfCutoffHz", cur.lpfCutoffHz),
                    lpfResonanceQ = floatVal("lpfResonanceQ", cur.lpfResonanceQ),
                    hpfEnabled = boolVal("hpfEnabled", cur.hpfEnabled),
                    hpfCutoffHz = floatVal("hpfCutoffHz", cur.hpfCutoffHz),
                    hpfResonanceQ = floatVal("hpfResonanceQ", cur.hpfResonanceQ),
                    subBassBoostDb = floatVal("subBassBoostDb", cur.subBassBoostDb),
                    trebleClarityPercent = floatVal("trebleClarityPercent", cur.trebleClarityPercent).coerceIn(0f, 100f),
                    stereoWidth = floatVal("stereoWidth", cur.stereoWidth),
                    panBalance = floatVal("panBalance", cur.panBalance),
                    softLimiterEnabled = boolVal("softLimiterEnabled", cur.softLimiterEnabled),
                    autoGainNormalization = boolVal("autoGainNormalization", cur.autoGainNormalization)
                )
            }
            true
        }.getOrDefault(false)
    }
}

/**
 * Standard Audio EQ Cookbook Biquad Filter supporting Peaking, Low-Pass, High-Pass, Low-Shelf, and High-Shelf.
 */
class DspBiquadFilter {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun configurePeaking(sampleRate: Float, frequencyHz: Float, gainDb: Float, q: Double = 1.41) {
        if (abs(gainDb) < 0.05f || frequencyHz >= sampleRate * 0.47f) {
            setBypass()
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * frequencyHz / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / (2.0 * q)
        val a0 = 1.0 + alpha / a
        b0 = (1.0 + alpha * a) / a0
        b1 = (-2.0 * cs) / a0
        b2 = (1.0 - alpha * a) / a0
        a1 = (-2.0 * cs) / a0
        a2 = (1.0 - alpha / a) / a0
    }

    fun configureLowPass(sampleRate: Float, cutoffHz: Float, q: Float) {
        val fc = cutoffHz.coerceIn(40f, sampleRate * 0.45f)
        val omega = 2.0 * PI * fc / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / (2.0 * q.coerceIn(0.4f, 10f))
        val a0 = 1.0 + alpha
        b0 = ((1.0 - cs) * 0.5) / a0
        b1 = (1.0 - cs) / a0
        b2 = ((1.0 - cs) * 0.5) / a0
        a1 = (-2.0 * cs) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun configureHighPass(sampleRate: Float, cutoffHz: Float, q: Float) {
        val fc = cutoffHz.coerceIn(15f, sampleRate * 0.45f)
        val omega = 2.0 * PI * fc / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / (2.0 * q.coerceIn(0.4f, 10f))
        val a0 = 1.0 + alpha
        b0 = ((1.0 + cs) * 0.5) / a0
        b1 = -(1.0 + cs) / a0
        b2 = ((1.0 + cs) * 0.5) / a0
        a1 = (-2.0 * cs) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun configureLowShelf(sampleRate: Float, freqHz: Float, gainDb: Float) {
        if (abs(gainDb) < 0.05f) {
            setBypass()
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * freqHz.coerceIn(25f, sampleRate * 0.4f) / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val beta = sqrt(a) / 0.85
        val a0 = (a + 1.0) + (a - 1.0) * cs + beta * sn
        b0 = (a * ((a + 1.0) - (a - 1.0) * cs + beta * sn)) / a0
        b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cs)) / a0
        b2 = (a * ((a + 1.0) - (a - 1.0) * cs - beta * sn)) / a0
        a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cs)) / a0
        a2 = ((a + 1.0) + (a - 1.0) * cs - beta * sn) / a0
    }

    fun configureHighShelf(sampleRate: Float, freqHz: Float, gainDb: Float) {
        if (abs(gainDb) < 0.05f) {
            setBypass()
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * freqHz.coerceIn(500f, sampleRate * 0.45f) / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val beta = sqrt(a) / 0.85
        val a0 = (a + 1.0) - (a - 1.0) * cs + beta * sn
        b0 = (a * ((a + 1.0) + (a - 1.0) * cs + beta * sn)) / a0
        b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cs)) / a0
        b2 = (a * ((a + 1.0) + (a - 1.0) * cs - beta * sn)) / a0
        a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cs)) / a0
        a2 = ((a + 1.0) - (a - 1.0) * cs - beta * sn) / a0
    }

    private fun setBypass() {
        b0 = 1.0
        b1 = 0.0
        b2 = 0.0
        a1 = 0.0
        a2 = 0.0
    }

    fun resetState() {
        x1 = 0.0
        x2 = 0.0
        y1 = 0.0
        y2 = 0.0
    }

    fun process(sample: Float): Float {
        if (!sample.isFinite()) return 0f
        val x = sample.toDouble()
        var y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        if (!y.isFinite()) {
            resetState()
            return sample
        }
        // Flush tiny denormals to zero to avoid CPU spikes on x86_64 JVMs
        if (abs(y) < 1e-24) y = 0.0
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        return y.toFloat()
    }
}

/**
 * Complete real-time stereo DSP processor chain for a deck or master bus.
 * Implements 10-band EQ, 3-band Deck EQ, Reverb, Flanger, Echo/Delay, Chorus, Phaser,
 * Distortion, Resonant LPF/HPF, Sub-Bass enhancer, Stereo Width, Pan, Auto-Gain, and Soft Limiter.
 */
class RealTimeStereoDspChain(
    private val sampleRate: Float,
    private val target: DspTarget,
    private val applyGraphicEq: Boolean = true,
    private val applyOutputLimiter: Boolean = true
) {
    private var syncedVersion = -1L

    // Per-buffer cached parameters so the inner audio loop never touches StateFlow 44,100 times/sec
    private var cachedFx: DspEffectParameters = DesktopEqualizerState.getFx(target)
    private var cachedGraphicEqOn: Boolean = false
    private var cachedAnyGraphicBandActive: Boolean = false
    private var cachedAnyDeckEqActive: Boolean = false
    private var cachedLinearPreamp: Float = 1.0f
    private var cachedFlatBypass: Boolean = true

    // 10-band graphic EQ filters (L & R)
    private val eqBandsL = Array(DesktopEqualizerState.frequencies.size) { DspBiquadFilter() }
    private val eqBandsR = Array(DesktopEqualizerState.frequencies.size) { DspBiquadFilter() }

    // 3-band DJ Channel EQ (Low 120 Hz, Mid 1.1 kHz, High 6.5 kHz)
    private val deckLowL = DspBiquadFilter()
    private val deckLowR = DspBiquadFilter()
    private val deckMidL = DspBiquadFilter()
    private val deckMidR = DspBiquadFilter()
    private val deckHighL = DspBiquadFilter()
    private val deckHighR = DspBiquadFilter()

    // Sub-bass enhancer (65 Hz low-shelf)
    private val subBassL = DspBiquadFilter()
    private val subBassR = DspBiquadFilter()
    private val trebleClarityL = DspBiquadFilter()
    private val trebleClarityR = DspBiquadFilter()

    // Resonant LPF & HPF
    private val lpfL = DspBiquadFilter()
    private val lpfR = DspBiquadFilter()
    private val hpfL = DspBiquadFilter()
    private val hpfR = DspBiquadFilter()

    // Schroeder/Freeverb Reverb buffers (4 comb + 2 all-pass per channel)
    private val combDelaysL = intArrayOf(1116, 1188, 1277, 1356)
    private val combDelaysR = intArrayOf(1139, 1211, 1300, 1379)
    private val combBuffersL = Array(4) { i -> FloatArray(combDelaysL[i]) }
    private val combBuffersR = Array(4) { i -> FloatArray(combDelaysR[i]) }
    private val combIdxL = IntArray(4)
    private val combIdxR = IntArray(4)
    private val combFilterStoreL = FloatArray(4)
    private val combFilterStoreR = FloatArray(4)

    private val allpassDelaysL = intArrayOf(556, 441)
    private val allpassDelaysR = intArrayOf(579, 464)
    private val allpassBuffersL = Array(2) { i -> FloatArray(allpassDelaysL[i]) }
    private val allpassBuffersR = Array(2) { i -> FloatArray(allpassDelaysR[i]) }
    private val allpassIdxL = IntArray(2)
    private val allpassIdxR = IntArray(2)

    // Flanger circular delay buffer (~15 ms max)
    private val flangerBufSize = max(512, (sampleRate * 0.020f).toInt())
    private val flangerBufL = FloatArray(flangerBufSize)
    private val flangerBufR = FloatArray(flangerBufSize)
    private var flangerWriteIdx = 0
    private var flangerPhase = 0.0

    // Chorus circular delay buffer (~45 ms max)
    private val chorusBufSize = max(1024, (sampleRate * 0.045f).toInt())
    private val chorusBufL = FloatArray(chorusBufSize)
    private val chorusBufR = FloatArray(chorusBufSize)
    private var chorusWriteIdx = 0
    private var chorusPhase = 0.0

    // Echo / Delay circular buffer (up to 1.6 seconds)
    private val echoBufSize = max(4096, (sampleRate * 1.6f).toInt())
    private val echoBufL = FloatArray(echoBufSize)
    private val echoBufR = FloatArray(echoBufSize)
    private var echoWriteIdx = 0

    // Phaser 4-stage cascaded all-pass state
    private val phaserStageXL = FloatArray(4)
    private val phaserStageYL = FloatArray(4)
    private val phaserStageXR = FloatArray(4)
    private val phaserStageYR = FloatArray(4)
    private var phaserFeedbackL = 0f
    private var phaserFeedbackR = 0f
    private var phaserPhase = 0.0

    // Distortion 1-pole tone filter state
    private var distToneStateL = 0f
    private var distToneStateR = 0f

    // Auto-Gain RMS envelope follower
    private var rmsEnvelope = 0.18f

    /**
     * Call once per PCM buffer before iterating samples so parameter updates and
     * bypass detection cost virtually zero CPU.
     */
    fun prepareBuffer(): Boolean {
        syncParametersIfNeeded()
        return cachedFlatBypass
    }

    fun isFlatBypass(): Boolean {
        syncParametersIfNeeded()
        return cachedFlatBypass
    }

    fun syncParametersIfNeeded() {
        val currentVer = DesktopEqualizerState.version
        if (currentVer == syncedVersion) return
        val gains = DesktopEqualizerState.bandsDb.value
        val fx = DesktopEqualizerState.getFx(target)
        cachedFx = fx

        val graphicEqOn = applyGraphicEq && DesktopEqualizerState.graphicEqEnabled.value
        cachedGraphicEqOn = graphicEqOn

        var anyGraphicBand = false
        if (applyGraphicEq) {
            for (i in DesktopEqualizerState.frequencies.indices) {
                val freq = DesktopEqualizerState.frequencies[i].toFloat()
                val gain = if (graphicEqOn) gains[i] else 0f
                if (abs(gain) >= 0.05f) anyGraphicBand = true
                eqBandsL[i].configurePeaking(sampleRate, freq, gain)
                eqBandsR[i].configurePeaking(sampleRate, freq, gain)
            }
            val trebleGain = if (graphicEqOn) fx.trebleClarityPercent.coerceIn(0f, 100f) * 0.12f else 0f
            if (abs(trebleGain) >= 0.05f) anyGraphicBand = true
            trebleClarityL.configureHighShelf(sampleRate, 7000f, trebleGain)
            trebleClarityR.configureHighShelf(sampleRate, 7000f, trebleGain)
        }
        cachedAnyGraphicBandActive = anyGraphicBand

        var linearPreamp = if (graphicEqOn && abs(fx.preampDb) >= 0.05f) {
            10.0.pow(fx.preampDb / 20.0).toFloat()
        } else 1.0f

        var anyDeckEq = false
        if (target == DspTarget.DECK_A || target == DspTarget.DECK_B) {
            val deckEq = if (target == DspTarget.DECK_A) DesktopEqualizerState.deckAEq.value else DesktopEqualizerState.deckBEq.value
            val lowGain = if (deckEq.killLow) -36f else deckEq.lowDb
            val midGain = if (deckEq.killMid) -36f else deckEq.midDb
            val highGain = if (deckEq.killHigh) -36f else deckEq.highDb
            anyDeckEq = abs(lowGain) >= 0.05f || abs(midGain) >= 0.05f || abs(highGain) >= 0.05f
            if (abs(deckEq.trimDb) > 0.05f) {
                linearPreamp *= 10.0.pow(deckEq.trimDb / 20.0).toFloat()
            }
            deckLowL.configureLowShelf(sampleRate, 130f, lowGain)
            deckLowR.configureLowShelf(sampleRate, 130f, lowGain)
            deckMidL.configurePeaking(sampleRate, 1100f, midGain, 1.0)
            deckMidR.configurePeaking(sampleRate, 1100f, midGain, 1.0)
            deckHighL.configureHighShelf(sampleRate, 5500f, highGain)
            deckHighR.configureHighShelf(sampleRate, 5500f, highGain)
        }
        cachedAnyDeckEqActive = anyDeckEq
        cachedLinearPreamp = linearPreamp

        subBassL.configureLowShelf(sampleRate, 70f, fx.subBassBoostDb)
        subBassR.configureLowShelf(sampleRate, 70f, fx.subBassBoostDb)

        if (fx.lpfEnabled) {
            lpfL.configureLowPass(sampleRate, fx.lpfCutoffHz, fx.lpfResonanceQ)
            lpfR.configureLowPass(sampleRate, fx.lpfCutoffHz, fx.lpfResonanceQ)
        }
        if (fx.hpfEnabled) {
            hpfL.configureHighPass(sampleRate, fx.hpfCutoffHz, fx.hpfResonanceQ)
            hpfR.configureHighPass(sampleRate, fx.hpfCutoffHz, fx.hpfResonanceQ)
        }

        val anyFxActive = anyGraphicBand ||
            anyDeckEq ||
            abs(linearPreamp - 1.0f) > 0.001f ||
            (graphicEqOn && fx.subBassBoostDb > 0.05f) ||
            fx.hpfEnabled ||
            fx.lpfEnabled ||
            (fx.distortionEnabled && fx.distortionMix > 0.01f) ||
            (fx.phaserEnabled && fx.phaserMix > 0.01f) ||
            (fx.flangerEnabled && fx.flangerMix > 0.01f) ||
            (fx.chorusEnabled && fx.chorusMix > 0.01f) ||
            (fx.echoEnabled && fx.echoWetMix > 0.01f) ||
            (fx.reverbEnabled && fx.reverbWetMix > 0.01f) ||
            abs(fx.stereoWidth - 1.0f) > 0.02f ||
            abs(fx.panBalance) > 0.01f ||
            fx.autoGainNormalization

        cachedFlatBypass = !anyFxActive
        syncedVersion = currentVer
    }

    /**
     * Processes an in-place stereo pair `[left, right]` in normalized `-1.0f..1.0f` range.
     */
    fun processStereoFrame(frame: FloatArray) {
        if (DesktopEqualizerState.version != syncedVersion) {
            syncParametersIfNeeded()
        }
        val fx = cachedFx
        var l = frame[0]
        var r = frame[1]

        // Fast bypass when all EQ and FX stages are flat/inactive
        if (cachedFlatBypass) {
            if (applyOutputLimiter) {
                if (fx.softLimiterEnabled) {
                    frame[0] = softLimitSample(l)
                    frame[1] = softLimitSample(r)
                } else {
                    frame[0] = l.coerceIn(-1f, 1f)
                    frame[1] = r.coerceIn(-1f, 1f)
                }
            }
            return
        }

        if (cachedAnyDeckEqActive) {
            l = deckHighL.process(deckMidL.process(deckLowL.process(l)))
            r = deckHighR.process(deckMidR.process(deckLowR.process(r)))
        }
        if (abs(cachedLinearPreamp - 1.0f) > 0.001f) {
            l *= cachedLinearPreamp
            r *= cachedLinearPreamp
        }

        // 10-Band Peaking Graphic EQ
        if (cachedAnyGraphicBandActive) {
            for (i in eqBandsL.indices) {
                l = eqBandsL[i].process(l)
                r = eqBandsR[i].process(r)
            }
            l = trebleClarityL.process(l)
            r = trebleClarityR.process(r)
        }

        // Sub-Bass Enhancement
        if (cachedGraphicEqOn && fx.subBassBoostDb > 0.05f) {
            l = subBassL.process(l)
            r = subBassR.process(r)
        }

        // Resonant High-Pass & Low-Pass Filters
        if (fx.hpfEnabled) {
            l = hpfL.process(l)
            r = hpfR.process(r)
        }
        if (fx.lpfEnabled) {
            l = lpfL.process(l)
            r = lpfR.process(r)
        }

        // Distortion / Saturation
        if (fx.distortionEnabled && fx.distortionMix > 0.01f) {
            val drive = fx.distortionDrive.coerceIn(1f, 12f)
            val comp = 1f / sqrt(drive)
            val shapedL = tanh((l * drive).toDouble()).toFloat() * comp
            val shapedR = tanh((r * drive).toDouble()).toFloat() * comp
            val alpha = fx.distortionTone.coerceIn(0.08f, 0.98f)
            distToneStateL += alpha * (shapedL - distToneStateL)
            distToneStateR += alpha * (shapedR - distToneStateR)
            val mix = fx.distortionMix.coerceIn(0f, 1f)
            l = l * (1f - mix) + distToneStateL * mix
            r = r * (1f - mix) + distToneStateR * mix
        }

        // Phaser (4-stage cascaded all-pass filter)
        if (fx.phaserEnabled && fx.phaserMix > 0.01f) {
            phaserPhase += (2.0 * PI * fx.phaserRateHz.coerceIn(0.05f, 6f)) / sampleRate
            if (phaserPhase > 2.0 * PI) phaserPhase -= 2.0 * PI
            val lfo = (0.5 + 0.5 * sin(phaserPhase)).toFloat() * fx.phaserDepth.coerceIn(0f, 1f)
            val minFreq = 250f
            val maxFreq = 2600f
            val sweepFreq = minFreq + (maxFreq - minFreq) * lfo
            val tanVal = kotlin.math.tan(PI * sweepFreq / sampleRate).toFloat()
            val coeff = (1f - tanVal) / (1f + tanVal)

            var inL = (l + phaserFeedbackL * fx.phaserFeedback.coerceIn(0f, 0.85f)).coerceIn(-2f, 2f)
            var inR = (r + phaserFeedbackR * fx.phaserFeedback.coerceIn(0f, 0.85f)).coerceIn(-2f, 2f)
            for (s in 0 until 4) {
                val yL = coeff * inL + phaserStageXL[s] - coeff * phaserStageYL[s]
                phaserStageXL[s] = inL
                phaserStageYL[s] = yL
                inL = yL

                val yR = coeff * inR + phaserStageXR[s] - coeff * phaserStageYR[s]
                phaserStageXR[s] = inR
                phaserStageYR[s] = yR
                inR = yR
            }
            phaserFeedbackL = inL
            phaserFeedbackR = inR
            val mix = fx.phaserMix.coerceIn(0f, 1f)
            l = l * (1f - mix * 0.5f) + inL * (mix * 0.5f)
            r = r * (1f - mix * 0.5f) + inR * (mix * 0.5f)
        }

        // Flanger (short modulated delay line 0.6..7.0 ms)
        if (fx.flangerEnabled && fx.flangerMix > 0.01f) {
            flangerPhase += (2.0 * PI * fx.flangerRateHz.coerceIn(0.05f, 6f)) / sampleRate
            if (flangerPhase > 2.0 * PI) flangerPhase -= 2.0 * PI
            val lfo = (0.5 + 0.5 * sin(flangerPhase)).toFloat()
            val delaySamples = (sampleRate * (0.0006f + 0.0062f * lfo * fx.flangerDepth.coerceIn(0f, 1f)))
                .coerceIn(2f, (flangerBufSize - 4).toFloat())
            val delayedL = readFractional(flangerBufL, flangerWriteIdx, delaySamples, flangerBufSize)
            val delayedR = readFractional(flangerBufR, flangerWriteIdx, delaySamples, flangerBufSize)
            val fb = fx.flangerFeedback.coerceIn(-0.85f, 0.85f)
            flangerBufL[flangerWriteIdx] = (l + delayedL * fb).coerceIn(-2f, 2f)
            flangerBufR[flangerWriteIdx] = (r + delayedR * fb).coerceIn(-2f, 2f)
            flangerWriteIdx = (flangerWriteIdx + 1) % flangerBufSize
            val mix = fx.flangerMix.coerceIn(0f, 1f)
            l = l * (1f - mix * 0.5f) + delayedL * (mix * 0.5f)
            r = r * (1f - mix * 0.5f) + delayedR * (mix * 0.5f)
        }

        // Chorus (dual stereo quadrature modulated delay 12..28 ms)
        if (fx.chorusEnabled && fx.chorusMix > 0.01f) {
            chorusPhase += (2.0 * PI * fx.chorusRateHz.coerceIn(0.1f, 5f)) / sampleRate
            if (chorusPhase > 2.0 * PI) chorusPhase -= 2.0 * PI
            val lfoL = sin(chorusPhase).toFloat() * fx.chorusDepth.coerceIn(0f, 1f)
            val lfoR = cos(chorusPhase).toFloat() * fx.chorusDepth.coerceIn(0f, 1f)
            val baseDelay = sampleRate * 0.018f
            val modSpan = sampleRate * 0.008f
            val delL = (baseDelay + modSpan * lfoL).coerceIn(4f, (chorusBufSize - 4).toFloat())
            val delR = (baseDelay + modSpan * lfoR).coerceIn(4f, (chorusBufSize - 4).toFloat())

            val wetL = readFractional(chorusBufL, chorusWriteIdx, delL, chorusBufSize)
            val wetR = readFractional(chorusBufR, chorusWriteIdx, delR, chorusBufSize)
            chorusBufL[chorusWriteIdx] = l
            chorusBufR[chorusWriteIdx] = r
            chorusWriteIdx = (chorusWriteIdx + 1) % chorusBufSize
            val mix = fx.chorusMix.coerceIn(0f, 1f)
            l = l * (1f - mix * 0.5f) + wetL * (mix * 0.5f)
            r = r * (1f - mix * 0.5f) + wetR * (mix * 0.5f)
        }

        // Echo / Delay (40..1500 ms)
        if (fx.echoEnabled && fx.echoWetMix > 0.01f) {
            val delaySamples = ((fx.echoDelayMs.coerceIn(40f, 1500f) / 1000f) * sampleRate).toInt()
                .coerceIn(32, echoBufSize - 2)
            val readIdx = (echoWriteIdx - delaySamples + echoBufSize) % echoBufSize
            val delayedL = echoBufL[readIdx]
            val delayedR = echoBufR[readIdx]
            val fb = fx.echoFeedback.coerceIn(0f, 0.88f)
            // Subtle ping-pong cross-blend for richer stereo delay
            echoBufL[echoWriteIdx] = (l + (delayedL * 0.8f + delayedR * 0.2f) * fb).coerceIn(-2f, 2f)
            echoBufR[echoWriteIdx] = (r + (delayedR * 0.8f + delayedL * 0.2f) * fb).coerceIn(-2f, 2f)
            echoWriteIdx = (echoWriteIdx + 1) % echoBufSize
            val wet = fx.echoWetMix.coerceIn(0f, 1f)
            l += delayedL * wet
            r += delayedR * wet
        }

        // Reverb (Schroeder/Freeverb 4 parallel comb + 2 series all-pass filters)
        if (fx.reverbEnabled && fx.reverbWetMix > 0.01f) {
            val feedback = (0.70f + fx.reverbRoomSize.coerceIn(0f, 1f) * 0.26f).coerceIn(0.70f, 0.96f)
            val damp = (fx.reverbDamping.coerceIn(0f, 1f) * 0.45f)
            val dampInv = 1f - damp
            val inputMono = (l + r) * 0.018f
            var outL = 0f
            var outR = 0f

            for (i in 0 until 4) {
                val idxL = combIdxL[i]
                val bufL = combBuffersL[i]
                val delL = bufL[idxL]
                combFilterStoreL[i] = delL * dampInv + combFilterStoreL[i] * damp
                bufL[idxL] = inputMono + combFilterStoreL[i] * feedback
                combIdxL[i] = (idxL + 1) % bufL.size
                outL += delL

                val idxR = combIdxR[i]
                val bufR = combBuffersR[i]
                val delR = bufR[idxR]
                combFilterStoreR[i] = delR * dampInv + combFilterStoreR[i] * damp
                bufR[idxR] = inputMono + combFilterStoreR[i] * feedback
                combIdxR[i] = (idxR + 1) % bufR.size
                outR += delR
            }

            for (i in 0 until 2) {
                val idxL = allpassIdxL[i]
                val bufL = allpassBuffersL[i]
                val bufOutL = bufL[idxL]
                val newOutL = -outL + bufOutL
                bufL[idxL] = outL + bufOutL * 0.5f
                allpassIdxL[i] = (idxL + 1) % bufL.size
                outL = newOutL

                val idxR = allpassIdxR[i]
                val bufR = allpassBuffersR[i]
                val bufOutR = bufR[idxR]
                val newOutR = -outR + bufOutR
                bufR[idxR] = outR + bufOutR * 0.5f
                allpassIdxR[i] = (idxR + 1) % bufR.size
                outR = newOutR
            }

            val wet = fx.reverbWetMix.coerceIn(0f, 1f)
            l = l * (1f - wet * 0.35f) + outL * wet * 1.8f
            r = r * (1f - wet * 0.35f) + outR * wet * 1.8f
        }

        // Stereo Width (Mid/Side matrix) & L/R Balance
        if (abs(fx.stereoWidth - 1.0f) > 0.02f) {
            val mid = (l + r) * 0.5f
            val side = (l - r) * 0.5f * fx.stereoWidth.coerceIn(0f, 2f)
            l = mid + side
            r = mid - side
        }
        if (abs(fx.panBalance) > 0.01f) {
            val pan = fx.panBalance.coerceIn(-1f, 1f)
            val gainL = if (pan > 0f) 1f - pan else 1f
            val gainR = if (pan < 0f) 1f + pan else 1f
            l *= gainL
            r *= gainR
        }

        // Auto-Gain RMS leveling
        if (fx.autoGainNormalization) {
            val instPower = sqrt((l * l + r * r) * 0.5f)
            rmsEnvelope = rmsEnvelope * 0.9995f + instPower * 0.0005f
            if (rmsEnvelope > 0.02f) {
                val targetRms = 0.22f
                val autoGain = (targetRms / rmsEnvelope).coerceIn(0.55f, 1.85f)
                l *= autoGain
                r *= autoGain
            }
        }

        // Output limiting belongs on the final master stage only. Applying
        // one limiter on each deck and another on the master compresses peaks twice.
        if (applyOutputLimiter) {
            if (fx.softLimiterEnabled) {
                l = softLimitSample(l)
                r = softLimitSample(r)
            } else {
                l = l.coerceIn(-1f, 1f)
                r = r.coerceIn(-1f, 1f)
            }
        }

        frame[0] = l
        frame[1] = r
    }

    private fun readFractional(buffer: FloatArray, writeIdx: Int, delaySamples: Float, size: Int): Float {
        val readPos = writeIdx - delaySamples
        var idx0 = readPos.toInt()
        val frac = readPos - idx0
        while (idx0 < 0) idx0 += size
        idx0 %= size
        val idx1 = (idx0 + size - 1) % size
        return buffer[idx0] * (1f - frac) + buffer[idx1] * frac
    }

    private fun softLimitSample(x: Float): Float {
        val threshold = 0.85f
        val absX = abs(x)
        if (absX <= threshold) return x
        val sign = if (x >= 0f) 1f else -1f
        val excess = absX - threshold
        val compressed = threshold + (1f - threshold) * tanh((excess / (1f - threshold)).toDouble()).toFloat()
        return sign * compressed.coerceAtMost(0.985f)
    }
}
