package com.djdesktop.linux

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

fun evaluateCrossfaderGains(crossfader: Float, curve: String): Pair<Float, Float> {
    val x = crossfader.coerceIn(0f, 1f)
    return when (curve) {
        "Linear" -> (1f - x) to x
        "Sharp Cut" -> {
            val gainA = if (x < 0.85f) 1f else ((1f - x) / 0.15f).coerceIn(0f, 1f)
            val gainB = if (x > 0.15f) 1f else (x / 0.15f).coerceIn(0f, 1f)
            gainA to gainB
        }
        else -> { // Equal Power
            val angle = x * (Math.PI / 2.0)
            cos(angle).toFloat() to sin(angle).toFloat()
        }
    }
}

@Composable
fun ProDjStudioPage(
    deckAEngine: DesktopAudioEngine,
    deckBEngine: DesktopAudioEngine,
    deckASnapshot: AudioEngineSnapshot,
    deckBSnapshot: AudioEngineSnapshot,
    tracks: List<DesktopTrack>,
    libraryStore: DesktopLibraryStore,
    crossfader: Float,
    crossfaderCurve: String,
    autoDjEnabled: Boolean,
    transitionSeconds: Int,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onCrossfaderChange: (Float) -> Unit,
    onCurveChange: (String) -> Unit,
    onAutoDjToggle: (Boolean) -> Unit,
    onTransitionSecondsChange: (Int) -> Unit,
    onTriggerAutoTransition: () -> Unit,
    onLoadTrackToDeck: (Boolean, DesktopTrack) -> Unit
) {
    val deckAEq by DesktopEqualizerState.deckAEq.collectAsState()
    val deckBEq by DesktopEqualizerState.deckBEq.collectAsState()
    var pitchRangePercent by remember { mutableStateOf(16) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Performance Bar: Auto-DJ, Transition Controls, Recording & 8-Pad Soundboard
        Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            if (isArabic) "استوديو الدي جي الاحترافي (Dual-Deck Pro DJ Studio)"
                            else "Dual-Deck Pro DJ Performance Studio",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                        FilterChip(
                            selected = autoDjEnabled,
                            onClick = { onAutoDjToggle(!autoDjEnabled) },
                            leadingIcon = { Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(16.dp)) },
                            label = {
                                Text(
                                    if (autoDjEnabled) (if (isArabic) "Auto-DJ الذكي نشط" else "Smart Auto-DJ ON")
                                    else (if (isArabic) "تفعيل Auto-DJ الذكي" else "Enable Smart Auto-DJ")
                                )
                            }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Pitch Range Toggle (±8%, ±16%, ±50%)
                        listOf(8, 16, 50).forEach { range ->
                            FilterChip(
                                selected = pitchRangePercent == range,
                                onClick = { pitchRangePercent = range },
                                label = { Text("±$range%", fontSize = 10.sp) }
                            )
                        }
                        // Live Mix WAV Recorder
                        val isRec = deckASnapshot.isRecordingMix
                        Button(
                            onClick = {
                                if (isRec) {
                                    deckAEngine.stopRecordingMix()
                                } else {
                                    val mixDir = File(System.getProperty("user.home"), "Music/DJ-Mixes").apply { mkdirs() }
                                    val out = File(mixDir, "DJ-Live-Mix-${System.currentTimeMillis()}.wav")
                                    deckAEngine.startRecordingMix(out)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isRec) Color(0xFFE53935) else accentColor
                            )
                        ) {
                            Icon(if (isRec) Icons.Filled.Stop else Icons.Filled.FiberManualRecord, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isRec) (if (isArabic) "إيقاف التسجيل" else "Stop REC") else (if (isArabic) "تسجيل الميكس WAV" else "REC WAV Mix"), fontSize = 11.sp)
                        }
                    }
                }

                // 8-Pad DJ Soundboard / Sampler Row
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isArabic) "لوحة المؤثرات (Sampler):" else "8-PAD SAMPLER:",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    DjSamplerEngine.PadType.entries.forEach { pad ->
                        FilledTonalButton(
                            onClick = { DjSamplerEngine.triggerPad(pad) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.SurroundSound, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isArabic) pad.titleAr else pad.titleEn, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Decks A & B Side-by-Side
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ProDeckPanel(
                deckLabel = "DECK A",
                isDeckA = true,
                accentColor = accentColor,
                panelColor = panelColor,
                panelRaisedColor = panelRaisedColor,
                snapshot = deckASnapshot,
                otherDeckSnapshot = deckBSnapshot,
                deckEq = deckAEq,
                engine = deckAEngine,
                tracks = tracks,
                pitchRangePercent = pitchRangePercent,
                isArabic = isArabic,
                libraryStore = libraryStore,
                onSelectTrack = { onLoadTrackToDeck(true, it) },
                modifier = Modifier.weight(1f)
            )
            ProDeckPanel(
                deckLabel = "DECK B",
                isDeckA = false,
                accentColor = Color(0xFF19C37D),
                panelColor = panelColor,
                panelRaisedColor = panelRaisedColor,
                snapshot = deckBSnapshot,
                otherDeckSnapshot = deckASnapshot,
                deckEq = deckBEq,
                engine = deckBEngine,
                tracks = tracks,
                pitchRangePercent = pitchRangePercent,
                isArabic = isArabic,
                libraryStore = libraryStore,
                onSelectTrack = { onLoadTrackToDeck(false, it) },
                modifier = Modifier.weight(1f)
            )
        }

        // Center Crossfader, Curve Selector & Automatic Timed Transition Console
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isArabic) "المازج الاحترافي (CROSSFADER & AUTO-TRANSITION)"
                        else "PROFESSIONAL CROSSFADER & TIMED AUTO-TRANSITION",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isArabic) "منحنى المزج:" else "Curve:", fontSize = 11.sp)
                        listOf("Equal Power", "Linear", "Sharp Cut").forEach { c ->
                            FilterChip(
                                selected = crossfaderCurve == c,
                                onClick = { onCurveChange(c) },
                                label = { Text(c, fontSize = 10.sp) }
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("A", color = accentColor, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Slider(
                        value = crossfader,
                        onValueChange = onCrossfaderChange,
                        modifier = Modifier.weight(1f)
                    )
                    Text("B", color = Color(0xFF19C37D), fontWeight = FontWeight.Black, fontSize = 16.sp)
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { onCrossfaderChange(0f) }) { Text("Full A", fontSize = 11.sp) }
                        OutlinedButton(onClick = { onCrossfaderChange(0.5f) }) { Text("Center 50/50", fontSize = 11.sp) }
                        OutlinedButton(onClick = { onCrossfaderChange(1f) }) { Text("Full B", fontSize = 11.sp) }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (isArabic) "مدة الانتقال التلقائي: ${transitionSeconds}s"
                            else "Auto-Transition: ${transitionSeconds}s",
                            fontSize = 11.sp
                        )
                        Slider(
                            value = transitionSeconds.toFloat(),
                            onValueChange = { onTransitionSecondsChange(it.toInt().coerceIn(2, 16)) },
                            valueRange = 2f..16f,
                            modifier = Modifier.width(120.dp)
                        )
                        Button(onClick = onTriggerAutoTransition) {
                            Icon(Icons.Filled.SwapHoriz, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isArabic) "انتقال سلس الآن (Auto-Fade)" else "Smooth Transition Now", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProDeckPanel(
    deckLabel: String,
    isDeckA: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    snapshot: AudioEngineSnapshot,
    otherDeckSnapshot: AudioEngineSnapshot,
    deckEq: DeckThreeBandEq,
    engine: DesktopAudioEngine,
    tracks: List<DesktopTrack>,
    pitchRangePercent: Int,
    isArabic: Boolean,
    libraryStore: DesktopLibraryStore,
    onSelectTrack: (DesktopTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    var showTrackMenu by remember { mutableStateOf(false) }
    var cueAssignMode by remember { mutableStateOf(false) }
    var youtubeInputUrl by remember { mutableStateOf("") }
    var isYoutubeLoading by remember { mutableStateOf(false) }
    var youtubeStatusMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val cueColors = remember {
        listOf(0xFF3E8BFFFF, 0xFF19C37DFF, 0xFFFFB020FF, 0xFFFF4D6DFF)
    }

    Surface(
        color = panelColor,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Deck Header: Title, BPM, Camelot Key, SYNC, Track Loader
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = accentColor.copy(alpha = 0.18f), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            deckLabel,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            color = accentColor,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp
                        )
                    }
                    Surface(color = panelRaisedColor, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            "${"%.1f".format(snapshot.effectiveBpm)} BPM • Key ${snapshot.camelotKey}",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                    val harmonicOk = DesktopLibrary.areKeysCompatible(snapshot.camelotKey, otherDeckSnapshot.camelotKey)
                    if (otherDeckSnapshot.track != null) {
                        Surface(
                            color = if (harmonicOk) Color(0xFF19C37D).copy(alpha = 0.16f) else Color(0xFFFFB020).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                if (harmonicOk) "Key Match ✓" else "Key Shift",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                fontSize = 9.sp,
                                color = if (harmonicOk) Color(0xFF19C37D) else Color(0xFFFFB020)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { engine.syncToTargetDeck(otherDeckSnapshot) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("SYNC", fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                    FilterChip(
                        selected = snapshot.cuePflEnabled,
                        onClick = { engine.toggleCuePfl() },
                        label = { Text("CUE 🎧", fontSize = 10.sp) }
                    )
                    Box {
                        OutlinedButton(
                            onClick = { showTrackMenu = true },
                            enabled = tracks.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Filled.LibraryMusic, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isArabic) "تحميل" else "Load", fontSize = 11.sp)
                        }
                        DropdownMenu(expanded = showTrackMenu, onDismissRequest = { showTrackMenu = false }) {
                            tracks.take(35).forEach { track ->
                                DropdownMenuItem(
                                    text = { Text("${track.title} — ${track.artist} (${track.bpm.toInt()} BPM)", maxLines = 1) },
                                    onClick = {
                                        showTrackMenu = false
                                        onSelectTrack(track)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // YouTube URL Direct Streaming & MP3 Download Row
            Surface(color = panelRaisedColor, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = youtubeInputUrl,
                            onValueChange = { youtubeInputUrl = it },
                            modifier = Modifier.weight(1f).height(46.dp),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            placeholder = { Text(if (isArabic) "الصق رابط يوتيوب هنا..." else "Paste YouTube URL here...", fontSize = 10.sp) }
                        )
                        Button(
                            onClick = {
                                val u = youtubeInputUrl.trim()
                                if (DesktopYouTubeEngine.isYouTubeUrl(u)) {
                                    scope.launch {
                                        isYoutubeLoading = true
                                        youtubeStatusMessage = if (isArabic) "جارٍ جلب صوت يوتيوب..." else "Resolving YouTube audio..."
                                        runCatching {
                                            val ytTrack = DesktopYouTubeEngine.fetchYouTubeMetadata(u)
                                            val cues = libraryStore.loadHotCues(ytTrack.id)
                                            engine.loadTrack(ytTrack, cues, autoPlay = true)
                                            youtubeStatusMessage = if (isArabic) "تم التشغيل بنجاح!" else "Playing!"
                                            youtubeInputUrl = ""
                                        }.onFailure { err ->
                                            youtubeStatusMessage = err.message ?: "Failed"
                                        }
                                        isYoutubeLoading = false
                                    }
                                } else {
                                    youtubeStatusMessage = if (isArabic) "رابط يوتيوب غير صالح" else "Invalid YouTube link"
                                }
                            },
                            enabled = !isYoutubeLoading && youtubeInputUrl.isNotBlank(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(14.dp))
                            Text(if (isArabic) "تشغيل يوتيوب" else "YT Play", fontSize = 10.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                val u = youtubeInputUrl.trim()
                                if (DesktopYouTubeEngine.isYouTubeUrl(u)) {
                                    scope.launch {
                                        isYoutubeLoading = true
                                        youtubeStatusMessage = if (isArabic) "جارٍ التنزيل MP3..." else "Downloading MP3..."
                                        runCatching {
                                            val mp3File = DesktopYouTubeEngine.downloadYouTubeAsMp3(u)
                                            if (mp3File != null && mp3File.isFile) {
                                                val localTrack = DesktopLibrary.fromFiles(listOf(mp3File)).firstOrNull()
                                                if (localTrack != null) {
                                                    engine.loadTrack(localTrack, emptyList(), autoPlay = false)
                                                }
                                                youtubeStatusMessage = if (isArabic) "تم التنزيل: ${mp3File.name}" else "Downloaded MP3!"
                                                youtubeInputUrl = ""
                                            }
                                        }.onFailure { err ->
                                            youtubeStatusMessage = err.message ?: "Download failed"
                                        }
                                        isYoutubeLoading = false
                                    }
                                } else {
                                    youtubeStatusMessage = if (isArabic) "رابط يوتيوب غير صالح" else "Invalid YouTube link"
                                }
                            },
                            enabled = !isYoutubeLoading && youtubeInputUrl.isNotBlank(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Filled.Download, null, modifier = Modifier.size(14.dp))
                            Text("MP3", fontSize = 10.sp)
                        }
                    }
                    if (isYoutubeLoading || youtubeStatusMessage.isNotBlank()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isYoutubeLoading) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text(
                                youtubeStatusMessage,
                                fontSize = 10.sp,
                                color = if (youtubeStatusMessage.contains("Failed") || youtubeStatusMessage.contains("غير صالح")) MaterialTheme.colorScheme.error else accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Track Info & Live VU Meters
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        snapshot.track?.title ?: if (isArabic) "لم يتم اختيار مقطع" else "No track loaded",
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        snapshot.track?.let { "${it.artist} • ${it.category} • ${it.mood}" }
                            ?: if (isArabic) "حمّل أغنية من المكتبة أو الأونلاين" else "Load a track from Library or Online Music",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                // Stereo VU Meter bars
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.width(95.dp)
                ) {
                    VuMeterBar("L", snapshot.vuLeft, accentColor)
                    VuMeterBar("R", snapshot.vuRight, accentColor)
                }
            }

            // Interactive Animated Waveform Canvas with Beat Grid, Hot Cues, Loop Highlight & Click-to-Seek
            DeckWaveformCanvas(
                snapshot = snapshot,
                accentColor = accentColor,
                onSeekFraction = { engine.seekToFraction(it) }
            )

            // Transport + Time Readout + Pitch / Tempo Controls
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { engine.togglePlayPause() },
                        enabled = snapshot.track != null
                    ) {
                        Icon(if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (snapshot.isPlaying) (if (isArabic) "إيقاف مؤقت" else "Pause") else (if (isArabic) "تشغيل" else "Play"), fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { engine.stop() },
                        enabled = snapshot.track != null,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Stop, null, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    "${formatDeckTime(snapshot.positionMs)} / ${formatDeckTime(snapshot.durationMs)}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Pitch Fader & Pitch Bend Nudge
            val pitchPercent = (snapshot.pitchFactor - 1.0f) * 100f
            val minFactor = 1.0f - (pitchRangePercent / 100f)
            val maxFactor = 1.0f + (pitchRangePercent / 100f)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Pitch ${if (pitchPercent >= 0) "+" else ""}${"%.1f".format(pitchPercent)}%",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(78.dp)
                )
                OutlinedButton(
                    onClick = { engine.nudgePitch(-0.5f) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("-Bend", fontSize = 10.sp) }
                Slider(
                    value = snapshot.pitchFactor.coerceIn(minFactor, maxFactor),
                    onValueChange = { engine.setPitchFactor(it) },
                    valueRange = minFactor..maxFactor,
                    modifier = Modifier.weight(1f).height(26.dp)
                )
                OutlinedButton(
                    onClick = { engine.nudgePitch(+0.5f) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("+Bend", fontSize = 10.sp) }
                TextButton(
                    onClick = { engine.setPitchFactor(1.0f) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) { Text("0%", fontSize = 10.sp) }
            }

            // Hot Cue Points Row (4 Color-Coded Cues + Assign Mode)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = cueAssignMode,
                    onClick = { cueAssignMode = !cueAssignMode },
                    label = { Text(if (cueAssignMode) "SET CUE" else "HOT CUES", fontSize = 9.sp) }
                )
                for (cueIdx in 0 until 4) {
                    val existing = snapshot.hotCues.firstOrNull { it.index == cueIdx }
                    val cColor = Color(cueColors[cueIdx])
                    OutlinedButton(
                        onClick = {
                            val track = snapshot.track ?: return@OutlinedButton
                            if (cueAssignMode || existing == null) {
                                val updated = engine.setHotCue(
                                    index = cueIdx,
                                    label = "C${cueIdx + 1}",
                                    colorHex = cueColors[cueIdx]
                                )
                                libraryStore.saveHotCues(track.id, updated)
                                cueAssignMode = false
                            } else {
                                engine.triggerHotCue(cueIdx)
                            }
                        },
                        border = BorderStroke(1.dp, if (existing != null) cColor else Color.White.copy(alpha = 0.15f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f).height(30.dp)
                    ) {
                        Text(
                            if (existing != null) "C${cueIdx + 1} ${formatDeckTime(existing.positionMs)}" else "+ C${cueIdx + 1}",
                            fontSize = 9.sp,
                            color = if (existing != null) cColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            // Beat Loops Row (1/2, 1, 2, 4, 8 Beats, IN, OUT, 1/2x, 2x, Loop Toggle)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = snapshot.loopRegion.enabled,
                    onClick = { engine.toggleLoop() },
                    label = { Text(if (snapshot.loopRegion.enabled) "LOOP ON" else "LOOP", fontSize = 9.sp) }
                )
                listOf(0.5f to "1/2", 1f to "1B", 2f to "2B", 4f to "4B", 8f to "8B").forEach { (beats, label) ->
                    OutlinedButton(
                        onClick = { engine.setBeatLoop(beats) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(label, fontSize = 9.sp)
                    }
                }
                OutlinedButton(
                    onClick = { engine.setLoopIn() },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("IN", fontSize = 9.sp) }
                OutlinedButton(
                    onClick = { engine.setLoopOut() },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("OUT", fontSize = 9.sp) }
                OutlinedButton(
                    onClick = { engine.scaleLoop(0.5f) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("½x", fontSize = 9.sp) }
                OutlinedButton(
                    onClick = { engine.scaleLoop(2.0f) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("2x", fontSize = 9.sp) }
            }

            // 3-Band Per-Deck Channel EQ (LOW, MID, HIGH + Kill Switches) & Deck Volume
            Surface(color = panelRaisedColor, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Deck Vol", fontSize = 10.sp, modifier = Modifier.width(52.dp))
                        Slider(
                            value = snapshot.volume,
                            onValueChange = { engine.setVolume(it) },
                            modifier = Modifier.weight(1f).height(24.dp)
                        )
                        Text("${(snapshot.volume * 100).toInt()}%", fontSize = 10.sp)
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeckEqBandControl(
                            label = "LOW",
                            gainDb = deckEq.lowDb,
                            killed = deckEq.killLow,
                            onGain = { v -> DesktopEqualizerState.updateDeckEq(isDeckA) { it.copy(lowDb = v) } },
                            onKill = { DesktopEqualizerState.updateDeckEq(isDeckA) { it.copy(killLow = !it.killLow) } },
                            modifier = Modifier.weight(1f)
                        )
                        DeckEqBandControl(
                            label = "MID",
                            gainDb = deckEq.midDb,
                            killed = deckEq.killMid,
                            onGain = { v -> DesktopEqualizerState.updateDeckEq(isDeckA) { it.copy(midDb = v) } },
                            onKill = { DesktopEqualizerState.updateDeckEq(isDeckA) { it.copy(killMid = !it.killMid) } },
                            modifier = Modifier.weight(1f)
                        )
                        DeckEqBandControl(
                            label = "HIGH",
                            gainDb = deckEq.highDb,
                            killed = deckEq.killHigh,
                            onGain = { v -> DesktopEqualizerState.updateDeckEq(isDeckA) { it.copy(highDb = v) } },
                            onKill = { DesktopEqualizerState.updateDeckEq(isDeckA) { it.copy(killHigh = !it.killHigh) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckEqBandControl(
    label: String,
    gainDb: Float,
    killed: Boolean,
    onGain: (Float) -> Unit,
    onKill: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("$label ${gainDb.toInt()}dB", fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Surface(
                color = if (killed) Color(0xFFE53935) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.clickable { onKill() }
            ) {
                Text(
                    "KILL",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
        Slider(
            value = gainDb,
            onValueChange = onGain,
            valueRange = -15f..12f,
            modifier = Modifier.height(22.dp)
        )
    }
}

@Composable
private fun VuMeterBar(label: String, level: Float, accentColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            Modifier
                .width(72.dp)
                .height(6.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            val barColor = when {
                level > 0.88f -> Color(0xFFE53935)
                level > 0.68f -> Color(0xFFFFB020)
                else -> accentColor
            }
            Box(
                Modifier
                    .fillMaxWidth(level.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun DeckWaveformCanvas(
    snapshot: AudioEngineSnapshot,
    accentColor: Color,
    onSeekFraction: (Float) -> Unit
) {
    val peaks = snapshot.waveformPeaks.ifEmpty {
        remember { DesktopAudioEngine.generateDeterministicWaveform("default_wave", 120) }
    }
    val progress = snapshot.progress
    val duration = snapshot.durationMs.coerceAtLeast(1L)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF090C11))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (size.width > 0) {
                        onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        val w = size.width
        val h = size.height
        val midY = h * 0.5f

        // Active loop region highlight
        if (snapshot.loopRegion.enabled && snapshot.durationMs > 0) {
            val inX = (snapshot.loopRegion.inMs.toFloat() / duration) * w
            val outX = (snapshot.loopRegion.outMs.toFloat() / duration) * w
            if (outX > inX) {
                drawRect(
                    color = Color(0xFF19C37D).copy(alpha = 0.22f),
                    topLeft = Offset(inX, 0f),
                    size = Size(outX - inX, h)
                )
            }
        }

        // Beat-grid vertical markers every 16 bars
        val gridCols = 16
        for (g in 1 until gridCols) {
            val gx = (g.toFloat() / gridCols) * w
            drawLine(
                color = Color.White.copy(alpha = 0.06f),
                start = Offset(gx, 0f),
                end = Offset(gx, h),
                strokeWidth = 1f
            )
        }

        // Waveform bars
        val barCount = peaks.size.coerceAtLeast(1)
        val stepX = w / barCount
        val barWidth = (stepX * 0.68f).coerceAtLeast(1.5f)
        for (i in peaks.indices) {
            val norm = i.toFloat() / barCount.toFloat()
            val peak = peaks[i].coerceIn(0.08f, 1f)
            val barH = peak * (h * 0.88f)
            val x = i * stepX
            val played = norm <= progress
            drawRect(
                color = if (played) accentColor else Color.White.copy(alpha = 0.24f),
                topLeft = Offset(x, midY - barH * 0.5f),
                size = Size(barWidth, barH)
            )
        }

        // Hot cue markers
        if (snapshot.durationMs > 0) {
            snapshot.hotCues.forEach { cue ->
                val cx = ((cue.positionMs.toFloat() / duration) * w).coerceIn(0f, w)
                drawLine(
                    color = Color(cue.colorHex),
                    start = Offset(cx, 0f),
                    end = Offset(cx, h),
                    strokeWidth = 2.5f
                )
            }
        }

        // Playhead line
        val playheadX = (progress * w).coerceIn(0f, w)
        drawLine(
            color = Color.White,
            start = Offset(playheadX, 0f),
            end = Offset(playheadX, h),
            strokeWidth = 2.5f
        )
    }
}

@Composable
fun EnhancedQuranPage(
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onPlayTrack: (DesktopTrack) -> Unit,
    onSendToDeckA: (DesktopTrack) -> Unit
) {
    val scope = rememberCoroutineScope()
    var reciters by remember { mutableStateOf<List<Mp3QuranReciter>>(emptyList()) }
    var selectedReciter by remember { mutableStateOf<Mp3QuranReciter?>(null) }
    var recitations by remember { mutableStateOf<List<Mp3QuranRecitation>>(emptyList()) }
    var selectedRecitation by remember { mutableStateOf<Mp3QuranRecitation?>(null) }
    var loadingReciters by remember { mutableStateOf(false) }
    var loadingRecitations by remember { mutableStateOf(false) }
    var loadingSurah by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }
    var customTitle by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        loadingReciters = true
        status = if (isArabic) "جارٍ تحميل فهرس القراء من MP3Quran..." else "Loading the MP3Quran catalogue..."
        try {
            val loaded = withContext(Dispatchers.IO) { Mp3QuranApiRepository.loadReciters() }
            reciters = loaded
            selectedReciter = loaded.firstOrNull { it.code == "mahmoud-husary" } ?: loaded.firstOrNull()
            status = if (loaded.isEmpty()) {
                if (isArabic) "لم يرجع دليل القراء أي نتائج." else "The reciter catalogue returned no results."
            } else ""
        } catch (error: Exception) {
            status = if (isArabic) "تعذّر تحميل فهرس القراء: ${error.message}" else "Could not load reciters: ${error.message}"
        } finally {
            loadingReciters = false
        }
    }

    LaunchedEffect(selectedReciter?.code) {
        val reciter = selectedReciter ?: return@LaunchedEffect
        loadingRecitations = true
        selectedRecitation = null
        try {
            val available = withContext(Dispatchers.IO) { Mp3QuranApiRepository.loadRecitations(reciter.code) }
            recitations = available
            selectedRecitation = available.firstOrNull { it.style.equals("murattal", true) } ?: available.firstOrNull()
            status = if (available.isEmpty()) {
                if (isArabic) "لا توجد تسجيلات متاحة لهذا القارئ." else "No recitations are available for this reciter."
            } else ""
        } catch (error: Exception) {
            recitations = emptyList()
            status = if (isArabic) "تعذّر تحميل الروايات: ${error.message}" else "Could not load recitations: ${error.message}"
        } finally {
            loadingRecitations = false
        }
    }

    fun playSurah(surah: QuranSurahEntry, toDeck: Boolean) {
        val reciter = selectedReciter ?: return
        val recitation = selectedRecitation ?: return
        scope.launch {
            loadingSurah = surah.number
            status = if (isArabic) "جارٍ تجهيز سورة ${surah.nameAr}..." else "Preparing ${surah.nameEn}..."
            try {
                val track = withContext(Dispatchers.IO) {
                    Mp3QuranApiRepository.buildSurahTrack(reciter, recitation, surah)
                }
                if (toDeck) onSendToDeckA(track) else onPlayTrack(track)
                status = if (isArabic) "تم تجهيز ${surah.nameAr}" else "Ready: ${surah.nameEn}"
            } catch (error: Exception) {
                status = if (isArabic) "تعذّر الحصول على رابط التلاوة: ${error.message}" else "Could not resolve recitation: ${error.message}"
            } finally {
                loadingSurah = 0
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(
            if (isArabic) "القرآن الكريم — فهرس القراء والسور المباشر" else "Holy Quran — Reciters & Surahs",
            fontSize = 22.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            if (isArabic) "روابط التلاوة الأصلية من MP3Quran API بدل الروابط الثابتة القديمة"
            else "Direct recitation URLs from the MP3Quran API instead of old hard-coded links",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (loadingReciters || loadingRecitations || loadingSurah != 0) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (status.isNotBlank()) {
            Text(status, color = if (status.contains("تعذّر") || status.contains("Could not")) MaterialTheme.colorScheme.error else accentColor, fontSize = 11.sp)
        }
        Text(if (isArabic) "القارئ" else "RECITER", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accentColor)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            reciters.forEach { reciter ->
                FilterChip(
                    selected = selectedReciter?.code == reciter.code,
                    onClick = { selectedReciter = reciter },
                    enabled = !loadingReciters && !loadingRecitations,
                    label = { Text(if (isArabic) reciter.nameAr else reciter.nameEn, fontSize = 10.sp) }
                )
            }
        }
        Text(if (isArabic) "الرواية / نوع التسجيل" else "RECITATION / STYLE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accentColor)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            recitations.forEach { recitation ->
                FilterChip(
                    selected = selectedRecitation?.code == recitation.code,
                    onClick = { selectedRecitation = recitation },
                    label = { Text(recitation.label, fontSize = 10.sp) }
                )
            }
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1.4f).fillMaxHeight()) {
                LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(LinuxQuranAndRadioCatalog.popularSurahs, key = { it.number }) { surah ->
                        Surface(color = panelRaisedColor, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${surah.number}. ${surah.nameAr} (${surah.nameEn})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text("${selectedReciter?.nameAr.orEmpty()} • ${selectedRecitation?.label.orEmpty()}",
                                        fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Button(
                                    onClick = { playSurah(surah, false) },
                                    enabled = selectedReciter != null && selectedRecitation != null && loadingSurah == 0
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(15.dp))
                                    Text(if (loadingSurah == surah.number) (if (isArabic) "جارٍ التجهيز" else "Loading") else (if (isArabic) "تشغيل" else "Play"), fontSize = 10.sp)
                                }
                                OutlinedButton(
                                    onClick = { playSurah(surah, true) },
                                    enabled = selectedReciter != null && selectedRecitation != null && loadingSurah == 0
                                ) { Text("Deck A", fontSize = 10.sp) }
                            }
                        }
                    }
                }
            }
            Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(if (isArabic) "تشغيل رابط MP3 مخصص" else "CUSTOM MP3 RECITATION", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                    OutlinedTextField(value = customTitle, onValueChange = { customTitle = it },
                        label = { Text(if (isArabic) "اسم السورة أو القارئ" else "Surah or Reciter") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = customUrl, onValueChange = { customUrl = it },
                        label = { Text("MP3 URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(onClick = {
                        val url = customUrl.trim()
                        if (url.startsWith("https://", true) || url.startsWith("http://", true)) {
                            onPlayTrack(DesktopTrack(
                                id = "quran:custom:${url.hashCode()}",
                                title = customTitle.ifBlank { "Holy Quran" },
                                artist = "Quran Stream",
                                pathOrUrl = url,
                                isRemote = true,
                                sourceType = "QURAN",
                                streamUrl = url
                            ))
                            status = if (isArabic) "جارٍ تشغيل الرابط المخصص" else "Playing custom URL"
                        } else {
                            status = if (isArabic) "أدخل رابط MP3 يبدأ بـ http أو https" else "Enter a valid HTTP or HTTPS MP3 URL"
                        }
                    }, enabled = customUrl.isNotBlank()) {
                        Icon(Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isArabic) "تشغيل التلاوة" else "Play Recitation")
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsAndUpdaterPage(
    updater: LinuxAutoUpdater,
    prefsState: AppPreferencesState,
    availableMixers: List<String>,
    tracks: List<DesktopTrack>,
    libraryStore: DesktopLibraryStore,
    accentColor: Color,
    panelColor: Color,
    panelRaisedColor: Color,
    onUpdatePreferences: ((AppPreferencesState) -> AppPreferencesState) -> Unit,
    onClearLibrary: () -> Unit,
    onBackupRestored: (List<DesktopTrack>) -> Unit,
    onRestartApp: () -> Unit
) {
    val updaterState by updater.state.collectAsState()
    val isArabic = prefsState.isArabic
    var backupStatus by remember { mutableStateOf("") }
    val duplicateGroups = remember(tracks) { DesktopLibrary.findDuplicates(tracks) }

    // Live JVM / System Resource Monitor metrics
    val runtime = remember { Runtime.getRuntime() }
    val usedMemMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)).coerceAtLeast(1)
    val maxMemMb = (runtime.maxMemory() / (1024 * 1024)).coerceAtLeast(1)
    val cpuCores = runtime.availableProcessors()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            if (isArabic) "الإعدادات المتقدمة والتحديث التلقائي لنظام Linux (Settings & Auto-Updater)"
            else "Advanced Settings, Audio Devices, Diagnostics & Automatic Linux Updater",
            fontSize = 22.sp,
            fontWeight = FontWeight.Black
        )

        // 1. Automatic Linux Application Updater Card
        Surface(
            color = panelColor,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            if (isArabic) "محدّث تطبيق Linux التلقائي المستقل (GitHub Releases Auto-Updater)"
                            else "NATIVE LINUX AUTOMATIC UPDATER (INDEPENDENT FROM ANDROID)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = accentColor
                        )
                        Text(
                            if (isArabic) "الإصدار الحالي: v${updaterState.currentVersion} • المعمارية: ${updaterState.hostArchitecture} • آخر فحص: ${updaterState.lastCheckedTime}"
                            else "Current Linux Version: v${updaterState.currentVersion} • Arch: ${updaterState.hostArchitecture} • Last Check: ${updaterState.lastCheckedTime}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinuxUpdateChannel.entries.forEach { ch ->
                            FilterChip(
                                selected = updaterState.channel == ch,
                                onClick = { updater.setChannel(ch) },
                                label = { Text(if (isArabic) ch.labelAr else ch.labelEn, fontSize = 11.sp) }
                            )
                        }
                        Button(
                            onClick = { updater.checkForUpdates(isManual = true) },
                            enabled = updaterState.phase !in setOf(
                                LinuxUpdaterPhase.CHECKING,
                                LinuxUpdaterPhase.DOWNLOADING,
                                LinuxUpdaterPhase.VERIFYING_CHECKSUM,
                                LinuxUpdaterPhase.INSTALLING
                            )
                        ) {
                            Icon(Icons.Filled.SystemUpdateAlt, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isArabic) "فحص التحديثات الآن" else "Check for Updates")
                        }
                    }
                }

                // Status & Progress Banner
                Surface(color = panelRaisedColor, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (isArabic) updaterState.statusMessageAr else updaterState.statusMessageEn,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        if (updaterState.phase == LinuxUpdaterPhase.CHECKING ||
                            updaterState.phase == LinuxUpdaterPhase.VERIFYING_CHECKSUM ||
                            updaterState.phase == LinuxUpdaterPhase.INSTALLING
                        ) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        } else if (updaterState.phase == LinuxUpdaterPhase.DOWNLOADING) {
                            LinearProgressIndicator(
                                progress = { updaterState.downloadProgress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("${(updaterState.downloadProgress * 100).toInt()}%", fontSize = 11.sp)
                        }

                        updaterState.availableRelease?.let { rel ->
                            Text(
                                "Release: ${rel.releaseTitle} (${rel.tagName}) • Asset: ${rel.primaryAsset.name}",
                                fontSize = 11.sp,
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                rel.releaseNotes.take(280),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (updaterState.phase == LinuxUpdaterPhase.UPDATE_AVAILABLE) {
                                    Button(onClick = { updater.downloadAvailableUpdate() }) {
                                        Icon(Icons.Filled.Download, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isArabic) "تنزيل والتحقق من SHA-256" else "Download & Verify SHA-256")
                                    }
                                    OutlinedButton(onClick = { updater.postponeUpdate() }) {
                                        Text(if (isArabic) "تأجيل" else "Postpone")
                                    }
                                    TextButton(onClick = { updater.skipVersion(rel.cleanVersion) }) {
                                        Text(if (isArabic) "تخطي هذا الإصدار" else "Skip v${rel.cleanVersion}")
                                    }
                                }
                                if (updaterState.phase == LinuxUpdaterPhase.READY_TO_INSTALL) {
                                    Button(
                                        onClick = { updater.installVerifiedUpdate() },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF19C37D))
                                    ) {
                                        Icon(Icons.Filled.Verified, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isArabic) "تثبيت التحديث الآن (SHA-256 موثّق)" else "Install Verified Update Now")
                                    }
                                }
                            }
                        }

                        if (updaterState.restartRequired) {
                            Button(
                                onClick = onRestartApp,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF19C37D))
                            ) {
                                Text(if (isArabic) "إعادة تشغيل DJ لتطبيق التحديث" else "Restart DJ to apply the update")
                            }
                        }

                        if (updaterState.terminalInstallCommand.isNotBlank()) {
                            Text(
                                "Terminal / FydeOS / Crostini command: ${updaterState.terminalInstallCommand}",
                                fontSize = 10.sp,
                                color = Color(0xFF19C37D)
                            )
                        }
                    }
                }

                // Auto-check toggles + Rollback button
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = updaterState.autoCheckEnabled,
                                onCheckedChange = { updater.setAutoCheck(it) }
                            )
                            Text(if (isArabic) "فحص تلقائي عند التشغيل وكل 30 دقيقة" else "Auto-check on startup & every 30m", fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = updaterState.autoDownloadEnabled,
                                onCheckedChange = { updater.setAutoDownload(it) }
                            )
                            Text(if (isArabic) "تنزيل التحديثات في الخلفية" else "Background auto-download", fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = updaterState.autoInstallEnabled,
                                onCheckedChange = { updater.setAutoInstall(it) }
                            )
                            Text(
                                if (isArabic) "تثبيت وإعادة تشغيل تلقائياً بعد التحقق" else "Auto-install & restart after SHA-256 verification",
                                fontSize = 11.sp
                            )
                        }
                    }
                    OutlinedButton(onClick = {
                        if (updater.rollbackFromBackup()) {
                            onBackupRestored(libraryStore.loadTracks())
                        }
                    }) {
                        Icon(Icons.Filled.Restore, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isArabic) "استعادة نقطة الأمان قبل التحديث" else "Rollback Pre-Update Backup", fontSize = 11.sp)
                    }
                }

                if (updaterState.history.isNotEmpty()) {
                    Text(
                        if (isArabic) "سجل التحديثات (Update History):" else "UPDATE HISTORY:",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    updaterState.history.take(4).forEach { entry ->
                        Text(
                            "• ${entry.timestamp}: v${entry.fromVersion} → v${entry.toVersion} [${entry.status}] (SHA-256: ${entry.sha256Short})",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. Audio Output Devices, Headphone Cue & Latency Settings
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isArabic) "أجهزة إخراج الصوت، سماعة الدي جي (Cue) وزمن الاستجابة (Latency)"
                    else "AUDIO OUTPUT DEVICES, HEADPHONE CUE ROUTING & BUFFER LATENCY",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(if (isArabic) "مخرج الصوت الرئيسي (Master Output):" else "Master Output Device:", fontSize = 11.sp)
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = prefsState.masterOutputDevice.isBlank(),
                                onClick = { onUpdatePreferences { it.copy(masterOutputDevice = "") } },
                                label = { Text("System Default", fontSize = 10.sp) }
                            )
                            availableMixers.forEach { mixer ->
                                FilterChip(
                                    selected = prefsState.masterOutputDevice == mixer,
                                    onClick = { onUpdatePreferences { it.copy(masterOutputDevice = mixer) } },
                                    label = { Text(mixer, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if (isArabic) "مخرج سماعة المراقبة (Headphone Cue PFL):" else "Headphone Cue Output Device:", fontSize = 11.sp)
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = prefsState.cueOutputDevice.isBlank(),
                                onClick = { onUpdatePreferences { it.copy(cueOutputDevice = "") } },
                                label = { Text("Split/Default", fontSize = 10.sp) }
                            )
                            availableMixers.forEach { mixer ->
                                FilterChip(
                                    selected = prefsState.cueOutputDevice == mixer,
                                    onClick = { onUpdatePreferences { it.copy(cueOutputDevice = mixer) } },
                                    label = { Text(mixer, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (isArabic) "حجم المخزن المؤقت (Audio Buffer Latency): ${prefsState.audioBufferMs} ms"
                        else "Audio Buffer Size / Latency: ${prefsState.audioBufferMs} ms",
                        fontSize = 11.sp
                    )
                    Slider(
                        value = prefsState.audioBufferMs.toFloat().coerceIn(80f, 350f),
                        onValueChange = { v -> onUpdatePreferences { it.copy(audioBufferMs = v.toInt().coerceIn(80, 350)) } },
                        valueRange = 80f..350f,
                        modifier = Modifier.width(220.dp)
                    )
                }
            }
        }

        // 3. Appearance, Themes, Accent Colors & Top Toolbar Customization
        Surface(color = panelColor, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isArabic) "المظهر، الألوان، اللغة وتخصيص شريط الأدوات العلوي"
                    else "APPEARANCE, THEME, ACCENT COLORS & TOP TOOLBAR CUSTOMIZATION",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = prefsState.isDarkTheme,
                        onClick = { onUpdatePreferences { it.copy(isDarkTheme = true) } },
                        label = { Text(if (isArabic) "الوضع الداكن (Dark)" else "Dark Studio Theme") }
                    )
                    FilterChip(
                        selected = !prefsState.isDarkTheme,
                        onClick = { onUpdatePreferences { it.copy(isDarkTheme = false) } },
                        label = { Text(if (isArabic) "الوضع الفاتح (Light)" else "Light Studio Theme") }
                    )
                    OutlinedButton(onClick = { onUpdatePreferences { it.copy(isArabic = !it.isArabic) } }) {
                        Text(if (isArabic) "Switch to English (LTR)" else "التبديل إلى العربية (RTL)")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isArabic) "لون التمييز:" else "Accent Color:", fontSize = 11.sp)
                    listOf("Electric Blue", "Emerald Green", "Sunset Amber", "Royal Purple", "Crimson Club").forEach { name ->
                        FilterChip(
                            selected = prefsState.accentColorName == name,
                            onClick = { onUpdatePreferences { it.copy(accentColorName = name) } },
                            label = { Text(name, fontSize = 11.sp) }
                        )
                    }
                }

                Text(
                    if (isArabic) "الأدوات المثبتة في الشريط العلوي (Pinned Top Toolbar Controls):"
                    else "Pinned Top Toolbar Controls:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = prefsState.pinnedSearchInToolbar,
                        onClick = { onUpdatePreferences { it.copy(pinnedSearchInToolbar = !it.pinnedSearchInToolbar) } },
                        label = { Text(if (isArabic) "البحث السريع" else "Quick Search") }
                    )
                    FilterChip(
                        selected = prefsState.pinnedThemeInToolbar,
                        onClick = { onUpdatePreferences { it.copy(pinnedThemeInToolbar = !it.pinnedThemeInToolbar) } },
                        label = { Text(if (isArabic) "زر المظهر" else "Theme Switch") }
                    )
                    FilterChip(
                        selected = prefsState.pinnedLanguageInToolbar,
                        onClick = { onUpdatePreferences { it.copy(pinnedLanguageInToolbar = !it.pinnedLanguageInToolbar) } },
                        label = { Text(if (isArabic) "زر اللغة" else "Language Switch") }
                    )
                    FilterChip(
                        selected = prefsState.pinnedDeviceInToolbar,
                        onClick = { onUpdatePreferences { it.copy(pinnedDeviceInToolbar = !it.pinnedDeviceInToolbar) } },
                        label = { Text(if (isArabic) "مؤشر جهاز الصوت" else "Audio Device Badge") }
                    )
                    FilterChip(
                        selected = prefsState.pinnedUpdaterInToolbar,
                        onClick = { onUpdatePreferences { it.copy(pinnedUpdaterInToolbar = !it.pinnedUpdaterInToolbar) } },
                        label = { Text(if (isArabic) "حالة التحديث" else "Updater Badge") }
                    )
                }
            }
        }

        // 4. Library Backup/Restore, Duplicate Detector & System Resource Monitor
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isArabic) "النسخ الاحتياطي للمكتبة وفحص التكرار" else "LIBRARY BACKUP & DUPLICATE DETECTOR",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Text(
                        if (isArabic) "الأغاني المكررة المكتشفة: ${duplicateGroups.size} مجموعات"
                        else "Detected duplicate track groups: ${duplicateGroups.size}",
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val f = libraryStore.createFullLibraryBackup()
                            backupStatus = "Saved backup to ${f.absolutePath}"
                        }) {
                            Text(if (isArabic) "نسخ احتياطي الآن" else "Backup Library", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = {
                            if (libraryStore.restoreFullLibraryBackup()) {
                                onBackupRestored(libraryStore.loadTracks())
                                backupStatus = "Library restored from backup!"
                            }
                        }) {
                            Text(if (isArabic) "استعادة النسخة" else "Restore Backup", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = onClearLibrary) {
                            Text(if (isArabic) "مسح المسارات" else "Clear Library", fontSize = 11.sp)
                        }
                    }
                    if (backupStatus.isNotBlank()) {
                        Text(backupStatus, fontSize = 10.sp, color = Color(0xFF19C37D))
                    }
                }
            }

            Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isArabic) "مراقب الأداء والموارد (Performance & Resource Monitor)"
                        else "LIVE PERFORMANCE & RESOURCE MONITOR",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF19C37D)
                    )
                    Text("• JVM Heap Memory: $usedMemMb MB / $maxMemMb MB", fontSize = 11.sp)
                    Text("• CPU Cores Available: $cpuCores threads • DSP Sample Rate: 44.1 kHz Stereo", fontSize = 11.sp)
                    Text("• Audio Buffer Latency: ${prefsState.audioBufferMs} ms • Crash Recovery: Active", fontSize = 11.sp)
                    Text("• Shortcuts: [Space] Play/Pause • [A/B] Load Decks • [S] Sync • [F11] Fullscreen", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun formatDeckTime(milliseconds: Long): String {
    if (milliseconds <= 0L) return "00:00"
    val totalSeconds = milliseconds / 1000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
