package com.example

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.getWorkInfosForUniqueWorkFlow
import androidx.work.workDataOf
import com.example.model.AudioItem
import com.example.player.UnifiedPlaybackQueue
import com.example.ui.locale.AppLanguageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Durable sequential downloads for the selected playback queue.
 * Each file is an independent WorkManager request: if connectivity is lost,
 * only the current file is retried and previously completed files remain saved.
 */
object OnlineQueueDownloader {
    data class Result(val downloaded: Int, val skipped: Int, val failed: Int)

    const val UNIQUE_WORK_NAME = "dj_queue_downloads"
    const val KEY_TREE_URI = "destination_tree_uri"
    const val KEY_ITEM_ID = "item_id"
    const val KEY_TITLE = "item_title"
    const val KEY_ARTIST = "item_artist"
    const val KEY_ALBUM = "item_album"
    const val KEY_SOURCE_URI = "item_source_uri"
    const val KEY_DURATION = "item_duration_ms"
    const val KEY_INDEX = "queue_index"
    const val KEY_TOTAL = "queue_total"
    const val KEY_BATCH_ID = "batch_id"
    const val KEY_IS_ARABIC = "is_arabic"
    const val KEY_STATUS = "download_status"

    private const val TAG = "dj_queue_download"
    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var observationJob: Job? = null

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _downloadStatus = MutableStateFlow<String?>(null)
    val downloadStatus: StateFlow<String?> = _downloadStatus.asStateFlow()

    fun isDownloadable(item: AudioItem): Boolean {
        if (item.album.equals("Live Radio", ignoreCase = true)) return false
        val source = item.uri.toString().trim()
        return source.startsWith("http://", true) ||
            source.startsWith("https://", true) ||
            item.id.startsWith("audius:", true) ||
            item.id.startsWith("hiba:", true)
    }

    /** Observe persisted work state so the queue UI stays accurate after process recreation. */
    fun observe(context: Context) {
        if (observationJob?.isActive == true) return
        val appContext = context.applicationContext
        observationJob = downloadScope.launch {
            WorkManager.getInstance(appContext)
                .getWorkInfosForUniqueWorkFlow(UNIQUE_WORK_NAME)
                .collect { infos ->
                    val active = infos.firstOrNull { it.state == androidx.work.WorkInfo.State.RUNNING }
                    val unfinished = infos.filter {
                        it.state == androidx.work.WorkInfo.State.RUNNING ||
                            it.state == androidx.work.WorkInfo.State.ENQUEUED ||
                            it.state == androidx.work.WorkInfo.State.BLOCKED
                    }
                    _isDownloading.value = unfinished.isNotEmpty()
                    val waiting = unfinished.firstOrNull {
                        it.state == androidx.work.WorkInfo.State.ENQUEUED ||
                            it.state == androidx.work.WorkInfo.State.BLOCKED
                    }?.let { info ->
                        val queuedTitle = info.inputData.getString(KEY_TITLE).orEmpty()
                        val index = info.inputData.getInt(KEY_INDEX, 0)
                        val count = info.inputData.getInt(KEY_TOTAL, 0)
                        val arabic = info.inputData.getBoolean(KEY_IS_ARABIC, true)
                        if (queuedTitle.isBlank()) null else if (arabic) {
                            "في انتظار التنزيل ($index/$count): $queuedTitle"
                        } else {
                            "Waiting to download ($index/$count): $queuedTitle"
                        }
                    }
                    _downloadStatus.value =
                        active?.progress?.getString(KEY_STATUS)
                            ?: waiting
                            ?: infos.lastOrNull { it.state == androidx.work.WorkInfo.State.SUCCEEDED }
                                ?.outputData?.getString(KEY_STATUS)
                }
        }
    }

    /**
     * Enqueue selected online tracks and Quran surahs in their current queue order.
     * The SAF folder permission must be persisted by the caller before scheduling.
     */
    fun startDirectBackgroundDownload(context: Context, treeUri: Uri, selectedSongs: List<AudioItem>) {
        val appContext = context.applicationContext
        val arabic = AppLanguageManager.isArabic
        val items = UnifiedPlaybackQueue.deduplicate(selectedSongs.filter(::isDownloadable))
        if (items.isEmpty()) {
            showToast(appContext, if (arabic) "لا توجد ملفات قابلة للتنزيل في التحديد" else "No downloadable tracks or surahs selected")
            return
        }
        if (_isDownloading.value) {
            showToast(appContext, if (arabic) "يوجد تنزيل جارٍ بالفعل" else "A queue download is already in progress")
            return
        }

        val batchId = UUID.randomUUID().toString()
        val requests = items.mapIndexed { index, item ->
            OneTimeWorkRequestBuilder<QueueDownloadWorker>()
                .setInputData(
                    workDataOf(
                        KEY_TREE_URI to treeUri.toString(),
                        KEY_ITEM_ID to item.id,
                        KEY_TITLE to item.title,
                        KEY_ARTIST to item.artist,
                        KEY_ALBUM to item.album,
                        KEY_SOURCE_URI to item.uri.toString(),
                        KEY_DURATION to item.durationMs,
                        KEY_INDEX to index + 1,
                        KEY_TOTAL to items.size,
                        KEY_BATCH_ID to batchId,
                        KEY_IS_ARABIC to arabic
                    )
                )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 20, TimeUnit.SECONDS)
                .addTag(TAG)
                .build()
        }

        try {
            observe(appContext)
            var chain = WorkManager.getInstance(appContext)
                .beginUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, requests.first())
            requests.drop(1).forEach { request -> chain = chain.then(request) }
            chain.enqueue()
            _isDownloading.value = true
            _downloadStatus.value = if (arabic) {
                "بدأ تنزيل " + items.size + " ملفًا بالتتابع في الخلفية"
            } else {
                "Started sequential background download (" + items.size + " files)"
            }
            showToast(
                appContext,
                if (arabic) "بدأ التنزيل في الخلفية: " + items.size + " ملف" else "Background download started: " + items.size + " file(s)"
            )
        } catch (error: Exception) {
            _isDownloading.value = false
            _downloadStatus.value = error.message
            showToast(
                appContext,
                error.message ?: if (arabic) "تعذر بدء التنزيل" else "Could not start downloads"
            )
        }
    }

    fun startBackgroundDownload(context: Context, treeUri: Uri, songs: List<AudioItem>) {
        startDirectBackgroundDownload(context, treeUri, songs)
    }

    private fun showToast(context: Context, text: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
}
