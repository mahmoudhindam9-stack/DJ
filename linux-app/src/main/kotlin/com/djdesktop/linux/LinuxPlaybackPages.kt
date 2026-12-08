package com.djdesktop.linux

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

enum class PlaybackMode { ORDER, SHUFFLE, REPEAT_ONE, REPEAT_ALL }

/** Pure queue navigation rules, kept separate for deterministic unit testing. */
object PlaybackQueueRules {
    fun nextIndex(
        queueSize: Int,
        currentIndex: Int,
        mode: PlaybackMode,
        randomPick: Int? = null,
        automatic: Boolean = false
    ): Int? {
        if (queueSize <= 0) return null
        val validCurrent = currentIndex in 0 until queueSize
        return when (mode) {
            PlaybackMode.ORDER ->
                if (!validCurrent) 0 else (currentIndex + 1).takeIf { it < queueSize }
            PlaybackMode.REPEAT_ONE ->
                if (automatic && validCurrent) currentIndex
                else if (!validCurrent) 0 else (currentIndex + 1).takeIf { it < queueSize }
            PlaybackMode.REPEAT_ALL ->
                if (!validCurrent || currentIndex == queueSize - 1) 0 else currentIndex + 1
            PlaybackMode.SHUFFLE -> {
                if (queueSize == 1) {
                    if (validCurrent) currentIndex else 0
                } else {
                    val candidates = (0 until queueSize).filter { it != currentIndex }
                    candidates[(randomPick ?: Random.nextInt(candidates.size)) % candidates.size]
                }
            }
        }
    }

    fun previousIndex(
        queueSize: Int,
        currentIndex: Int,
        mode: PlaybackMode,
        randomPick: Int? = null
    ): Int? {
        if (queueSize <= 0) return null
        if (currentIndex !in 0 until queueSize) {
            return if (mode == PlaybackMode.REPEAT_ALL) queueSize - 1 else null
        }
        return when (mode) {
            PlaybackMode.ORDER, PlaybackMode.REPEAT_ONE ->
                (currentIndex - 1).takeIf { it >= 0 }
            PlaybackMode.REPEAT_ALL ->
                if (currentIndex == 0) queueSize - 1 else currentIndex - 1
            PlaybackMode.SHUFFLE -> {
                if (queueSize == 1) currentIndex
                else {
                    val candidates = (0 until queueSize).filter { it != currentIndex }
                    candidates[(randomPick ?: Random.nextInt(candidates.size)) % candidates.size]
                }
            }
        }
    }
}

private fun PlaybackMode.label(isArabic: Boolean): String = when (this) {
    PlaybackMode.ORDER -> if (isArabic) "بالترتيب" else "Order"
    PlaybackMode.SHUFFLE -> if (isArabic) "عشوائي" else "Shuffle"
    PlaybackMode.REPEAT_ONE -> if (isArabic) "تكرار الأغنية" else "Repeat One"
    PlaybackMode.REPEAT_ALL -> if (isArabic) "تكرار القائمة" else "Repeat All"
}

@Composable
fun PlaybackModeSelector(
    mode: PlaybackMode,
    isArabic: Boolean,
    onModeChange: (PlaybackMode) -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        PlaybackMode.entries.forEach { option ->
            FilterChip(
                selected = mode == option,
                onClick = { onModeChange(option) },
                label = { Text(option.label(isArabic), fontSize = 11.sp) }
            )
        }
    }
}

@Composable
fun LinuxPlaylistsPage(
    playlists: List<DesktopPlaylist>,
    availableTracks: List<DesktopTrack>,
    queuedTracks: List<DesktopTrack>,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    onCreatePlaylist: (String, List<DesktopTrack>) -> Unit,
    onPlayPlaylist: (DesktopPlaylist) -> Unit,
    onQueuePlaylist: (DesktopPlaylist) -> Unit,
    onDeletePlaylist: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    var createFromQueue by remember { mutableStateOf(queuedTracks.isNotEmpty()) }

    if (showCreateDialog) {
        val sourceTracks = if (createFromQueue && queuedTracks.isNotEmpty()) queuedTracks else availableTracks
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(if (isArabic) "إنشاء قائمة تشغيل" else "Create Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        singleLine = true,
                        label = { Text(if (isArabic) "اسم القائمة" else "Playlist name") }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !createFromQueue,
                            onClick = { createFromQueue = false },
                            label = { Text(if (isArabic) "من المكتبة" else "From library") }
                        )
                        FilterChip(
                            selected = createFromQueue,
                            onClick = { createFromQueue = true },
                            enabled = queuedTracks.isNotEmpty(),
                            label = { Text(if (isArabic) "من قائمة الانتظار" else "From queue") }
                        )
                    }
                    Text(
                        if (isArabic) "سيتم إضافة \${sourceTracks.size} مقطع إلى القائمة."
                        else "\${sourceTracks.size} tracks will be added to this playlist.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = draftName.isNotBlank() && sourceTracks.isNotEmpty(),
                    onClick = {
                        onCreatePlaylist(draftName.trim(), sourceTracks)
                        draftName = ""
                        showCreateDialog = false
                    }
                ) { Text(if (isArabic) "إنشاء" else "Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        )
    }

    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(if (isArabic) "قوائم التشغيل" else "Playlists", fontSize = 23.sp, fontWeight = FontWeight.Black)
                Text(
                    if (isArabic) "أنشئ قوائمك، شغّلها أو أرسلها إلى قائمة الانتظار."
                    else "Create collections, play them in order, or send them to the queue.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Button(onClick = { createFromQueue = queuedTracks.isNotEmpty(); showCreateDialog = true }) {
                Icon(Icons.Filled.QueueMusic, null, modifier = Modifier.size(17.dp))
                Text(if (isArabic) "قائمة جديدة" else "New Playlist")
            }
        }
        if (playlists.isEmpty()) {
            Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.QueueMusic, null, tint = accentColor, modifier = Modifier.size(48.dp))
                    Text(if (isArabic) "لا توجد قوائم تشغيل بعد" else "No playlists yet", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        if (isArabic) "أنشئ قائمة من مكتبتك أو من قائمة الانتظار الحالية."
                        else "Create one from your library or current queue.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                items(playlists, key = { it.id }) { playlist ->
                    Surface(color = panelColor, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.QueueMusic, null, tint = accentColor, modifier = Modifier.size(25.dp))
                            Column(Modifier.weight(1f)) {
                                Text(playlist.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (isArabic) "\${playlist.trackPaths.size} مقطع • \${playlist.category}"
                                    else "\${playlist.trackPaths.size} tracks • \${playlist.category}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Button(onClick = { onPlayPlaylist(playlist) }, enabled = playlist.trackPaths.isNotEmpty()) {
                                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(16.dp))
                                Text(if (isArabic) "تشغيل" else "Play")
                            }
                            OutlinedButton(onClick = { onQueuePlaylist(playlist) }, enabled = playlist.trackPaths.isNotEmpty()) {
                                Text(if (isArabic) "إلى الكيو" else "Queue")
                            }
                            IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                                Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LinuxPlaybackQueuePage(
    queueTracks: List<DesktopTrack>,
    currentQueueIndex: Int,
    currentTrackId: String?,
    playbackMode: PlaybackMode,
    isArabic: Boolean,
    accentColor: Color,
    panelColor: Color,
    onPlayTrack: (Int) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onClearQueue: () -> Unit,
    onNextTrack: () -> Unit,
    onPlaybackModeChange: (PlaybackMode) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(if (isArabic) "قائمة الانتظار" else "Play Queue", fontSize = 23.sp, fontWeight = FontWeight.Black)
                Text(
                    if (isArabic) "\${queueTracks.size} مقطع • غيّر الترتيب أو نمط التشغيل"
                    else "\${queueTracks.size} tracks • reorder tracks or change playback mode",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onNextTrack, enabled = queueTracks.isNotEmpty()) {
                    Text(if (isArabic) "التالي" else "Next")
                }
                Button(onClick = onClearQueue, enabled = queueTracks.isNotEmpty()) {
                    Icon(Icons.Filled.Delete, null, modifier = Modifier.size(16.dp))
                    Text(if (isArabic) "مسح الكيو" else "Clear Queue")
                }
            }
        }
        PlaybackModeSelector(playbackMode, isArabic, onPlaybackModeChange)
        if (queueTracks.isEmpty()) {
            Surface(color = panelColor, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.QueueMusic, null, tint = accentColor, modifier = Modifier.size(48.dp))
                    Text(if (isArabic) "قائمة الانتظار فارغة" else "The play queue is empty", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        if (isArabic) "استخدم زر الإضافة إلى الكيو بجوار أي أغنية في المكتبة."
                        else "Use Add to Queue beside any track in your library.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(queueTracks, key = { it.id }) { track ->
                    val index = queueTracks.indexOfFirst { it.id == track.id }
                    val isCurrent = track.id == currentTrackId || index == currentQueueIndex
                    Surface(
                        color = if (isCurrent) accentColor.copy(alpha = 0.16f) else panelColor,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("\${index + 1}", color = accentColor, fontWeight = FontWeight.Black)
                            Column(Modifier.weight(1f)) {
                                Text(track.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                            if (isCurrent) {
                                Text(if (isArabic) "يعمل الآن" else "NOW PLAYING", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { onPlayTrack(index) }) {
                                Icon(Icons.Filled.PlayArrow, null, tint = accentColor)
                            }
                            IconButton(onClick = { onMoveTrack(index, index - 1) }, enabled = index > 0) {
                                Icon(Icons.Filled.ArrowUpward, null)
                            }
                            IconButton(onClick = { onMoveTrack(index, index + 1) }, enabled = index < queueTracks.lastIndex) {
                                Icon(Icons.Filled.ArrowDownward, null)
                            }
                            IconButton(onClick = { onRemoveTrack(index) }) {
                                Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}
