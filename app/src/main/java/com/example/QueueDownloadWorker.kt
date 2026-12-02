package com.example

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.model.AudioItem
import com.example.onlinemusic.OnlineDownloadEngine
import com.example.player.UnifiedStreamResolver
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.net.URI
import java.net.URLConnection
import java.util.Locale

/** One durable WorkManager request per file; chained sequentially by OnlineQueueDownloader. */
class QueueDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val resolver = applicationContext.contentResolver
    private val notificationManager =
        applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override suspend fun doWork(): Result {
        val treeUri = inputData.getString(OnlineQueueDownloader.KEY_TREE_URI)?.let(Uri::parse)
            ?: return Result.failure()
        val sourceUri = inputData.getString(OnlineQueueDownloader.KEY_SOURCE_URI)
            ?: return Result.failure()
        val title = inputData.getString(OnlineQueueDownloader.KEY_TITLE).orEmpty()
        val artist = inputData.getString(OnlineQueueDownloader.KEY_ARTIST).orEmpty()
        val album = inputData.getString(OnlineQueueDownloader.KEY_ALBUM).orEmpty()
        val itemId = inputData.getString(OnlineQueueDownloader.KEY_ITEM_ID).orEmpty()
        val duration = inputData.getLong(OnlineQueueDownloader.KEY_DURATION, 0L)
        val index = inputData.getInt(OnlineQueueDownloader.KEY_INDEX, 1)
        val total = inputData.getInt(OnlineQueueDownloader.KEY_TOTAL, 1)
        val batchId = inputData.getString(OnlineQueueDownloader.KEY_BATCH_ID).orEmpty()
        val isArabic = inputData.getBoolean(OnlineQueueDownloader.KEY_IS_ARABIC, true)
        val shownTitle = title.ifBlank { if (isArabic) "ملف صوتي" else "Audio file" }
        val startingStatus = if (isArabic) {
            "جاري تنزيل ($index/$total): $shownTitle"
        } else {
            "Downloading ($index/$total): $shownTitle"
        }

        var temporaryUri: Uri? = null
        createNotificationChannel(isArabic)
        setForeground(createForegroundInfo(startingStatus, 0, 100, isArabic))
        setProgress(workDataOf(OnlineQueueDownloader.KEY_STATUS to startingStatus))

        try {
            val item = AudioItem(
                id = itemId,
                title = title,
                artist = artist,
                album = album,
                durationMs = duration,
                uri = Uri.parse(sourceUri)
            )
            val resolved = UnifiedStreamResolver.resolve(item)
            val downloadUrl = resolved.uri.toString()
            require(downloadUrl.startsWith("http://", true) || downloadUrl.startsWith("https://", true)) {
                if (isArabic) "المصدر لا يوفر رابط تنزيل مباشر" else "No direct download URL is available for this item"
            }

            val finalName = buildFileName(resolved, downloadUrl)
            val tempName = "." + finalName + ".part-" + id.toString().take(8)
            val treeId = DocumentsContract.getTreeDocumentId(treeUri)
                ?: error(if (isArabic) "مجلد الحفظ غير صالح" else "Invalid destination folder")
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)

            // Clean up only an unfinished copy from this same WorkRequest retry.
            findChildByName(treeUri, tempName)?.let { stale ->
                findChildByName(treeUri, finalName)?.let { partialFinal ->
                    runCatching { DocumentsContract.deleteDocument(resolver, partialFinal) }
                }
                runCatching { DocumentsContract.deleteDocument(resolver, stale) }
            }

            // Preserve already completed files; an interrupted current file is staged
            // under a temporary name and is never mistaken for a completed download.
            val existing = findChildByName(treeUri, finalName)
            if (existing != null && documentSize(existing) > 0L) {
                return finishItem(batchId, index, total, Outcome.SKIPPED, shownTitle, isArabic)
            }
            existing?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }

            temporaryUri = DocumentsContract.createDocument(
                resolver,
                parentUri,
                URLConnection.guessContentTypeFromName(finalName) ?: "audio/mpeg",
                tempName
            ) ?: error(if (isArabic) "تعذر إنشاء ملف مؤقت" else "Could not create temporary file")

            OnlineDownloadEngine.downloadToUri(
                rawUrl = downloadUrl,
                resolver = resolver,
                destination = temporaryUri,
                referer = refererFor(downloadUrl),
                onProgress = { bytesWritten, totalBytes ->
                    val percent = if (totalBytes > 0L) {
                        ((bytesWritten * 100L) / totalBytes).toInt().coerceIn(0, 100)
                    } else 0
                    notificationManager.notify(
                        ACTIVE_NOTIFICATION_ID,
                        buildNotification(
                            title = if (isArabic) "تنزيل ($index/$total)" else "Downloading ($index/$total)",
                            text = if (totalBytes > 0L) shownTitle + " • " + percent + "%" else shownTitle,
                            progress = percent,
                            max = 100,
                            ongoing = true,
                            isArabic = isArabic
                        )
                    )
                }
            )

            val renamed = runCatching {
                DocumentsContract.renameDocument(resolver, temporaryUri, finalName)
            }.getOrNull()

            if (renamed != null) {
                temporaryUri = null
            } else {
                // Fallback for SAF providers that do not support renameDocument.
                val finalUri = DocumentsContract.createDocument(
                    resolver,
                    parentUri,
                    URLConnection.guessContentTypeFromName(finalName) ?: "audio/mpeg",
                    finalName
                ) ?: error(if (isArabic) "تعذر إنشاء الملف النهائي" else "Could not create final file")
                try {
                    resolver.openInputStream(temporaryUri)?.use { input ->
                        resolver.openOutputStream(finalUri, "w")?.use { output ->
                            input.copyTo(output, 64 * 1024)
                            output.flush()
                        } ?: error(if (isArabic) "تعذرت كتابة النسخة النهائية" else "Could not write final file")
                    } ?: error(if (isArabic) "تعذرت قراءة الملف المؤقت" else "Could not read temporary file")
                    runCatching { DocumentsContract.deleteDocument(resolver, temporaryUri) }
                    temporaryUri = null
                } catch (copyError: Throwable) {
                    runCatching { DocumentsContract.deleteDocument(resolver, finalUri) }
                    throw copyError
                }
            }

            return finishItem(batchId, index, total, Outcome.SAVED, shownTitle, isArabic)
        } catch (cancelled: CancellationException) {
            temporaryUri?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            throw cancelled
        } catch (error: Throwable) {
            if (isRetryable(error)) {
                val message = if (isArabic) {
                    "انقطع الاتصال أثناء تنزيل $shownTitle؛ ستتم إعادة المحاولة تلقائيًا عند عودة الإنترنت"
                } else {
                    "Connection interrupted while downloading $shownTitle; it will retry automatically"
                }
                setProgress(workDataOf(OnlineQueueDownloader.KEY_STATUS to message))
                notificationManager.notify(
                    ACTIVE_NOTIFICATION_ID,
                    buildNotification(
                        title = if (isArabic) "التنزيل متوقف مؤقتًا" else "Download paused",
                        text = message,
                        progress = 0,
                        max = 0,
                        ongoing = true,
                        isArabic = isArabic
                    )
                )
                return Result.retry()
            }
            temporaryUri?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            android.util.Log.e("QueueDownloadWorker", "Permanent download failure: $shownTitle", error)
            return finishItem(batchId, index, total, Outcome.FAILED, shownTitle, isArabic, error.message)
        }
    }

    private enum class Outcome { SAVED, SKIPPED, FAILED }

    private suspend fun finishItem(
        batchId: String,
        index: Int,
        total: Int,
        outcome: Outcome,
        title: String,
        isArabic: Boolean,
        errorMessage: String? = null
    ): Result {
        val prefs = applicationContext.getSharedPreferences("queue_download_stats", Context.MODE_PRIVATE)
        val prefix = batchId.ifBlank { id.toString() }
        val savedKey = "saved_" + prefix
        val skippedKey = "skipped_" + prefix
        val failedKey = "failed_" + prefix
        val editor = prefs.edit()
        when (outcome) {
            Outcome.SAVED -> editor.putInt(savedKey, prefs.getInt(savedKey, 0) + 1)
            Outcome.SKIPPED -> editor.putInt(skippedKey, prefs.getInt(skippedKey, 0) + 1)
            Outcome.FAILED -> editor.putInt(failedKey, prefs.getInt(failedKey, 0) + 1)
        }
        editor.commit()

        val saved = prefs.getInt(savedKey, 0)
        val skipped = prefs.getInt(skippedKey, 0)
        val failed = prefs.getInt(failedKey, 0)
        val status = when (outcome) {
            Outcome.SAVED -> if (isArabic) "تم حفظ: $title ($index/$total)" else "Saved: $title ($index/$total)"
            Outcome.SKIPPED -> if (isArabic) "الملف محفوظ بالفعل: $title ($index/$total)" else "Already saved: $title ($index/$total)"
            Outcome.FAILED -> if (isArabic) "تعذر تنزيل: $title ($index/$total)" else "Failed: $title ($index/$total)"
        }
        setProgress(workDataOf(OnlineQueueDownloader.KEY_STATUS to status))

        val finalStatus = if (index >= total) {
            val summary = if (isArabic) {
                "اكتمل تنزيل القائمة: تم حفظ $saved ملف، وتخطي $skipped ملف موجود، وفشل $failed"
            } else {
                "Queue complete: $saved saved, $skipped already existed, $failed failed"
            }
            notificationManager.notify(
                FINAL_NOTIFICATION_ID,
                buildNotification(
                    title = if (isArabic) "اكتمل تنزيل القائمة" else "Queue download complete",
                    text = summary,
                    progress = 0,
                    max = 0,
                    ongoing = false,
                    isArabic = isArabic
                )
            )
            prefs.edit().remove(savedKey).remove(skippedKey).remove(failedKey).commit()
            summary
        } else {
            if (errorMessage.isNullOrBlank()) status else status + ": " + errorMessage
        }
        return Result.success(workDataOf(OnlineQueueDownloader.KEY_STATUS to finalStatus))
    }

    private fun createNotificationChannel(isArabic: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    if (isArabic) "تنزيلات قائمة الانتظار" else "Queue Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = if (isArabic) "تنزيل الملفات واحدًا تلو الآخر في الخلفية" else "Sequential background file downloads"
                    setShowBadge(false)
                }
            )
        }
    }

    private fun createForegroundInfo(text: String, progress: Int, max: Int, isArabic: Boolean): ForegroundInfo {
        val notification = buildNotification(
            title = if (isArabic) "تنزيل ملفات قائمة الانتظار" else "Queue downloads",
            text = text,
            progress = progress,
            max = max,
            ongoing = true,
            isArabic = isArabic,
            cancelAction = true
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(ACTIVE_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(ACTIVE_NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(
        title: String,
        text: String,
        progress: Int,
        max: Int,
        ongoing: Boolean,
        isArabic: Boolean,
        cancelAction: Boolean = false
    ) = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle(title)
        .setContentText(text)
        .setOnlyAlertOnce(true)
        .setOngoing(ongoing)
        .setAutoCancel(!ongoing)
        .apply {
            if (max > 0) setProgress(max, progress, false)
            else if (ongoing) setProgress(0, 0, true)
            if (cancelAction) {
                addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    if (isArabic) "إلغاء القائمة" else "Cancel queue",
                    WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
                )
            }
        }
        .build()

    private fun findChildByName(treeUri: Uri, name: String): Uri? {
        val treeId = DocumentsContract.getTreeDocumentId(treeUri) ?: return null
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (idColumn < 0 || nameColumn < 0) return null
            while (cursor.moveToNext()) {
                if (cursor.getString(nameColumn) == name) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idColumn))
                }
            }
        }
        return null
    }

    private fun documentSize(uri: Uri): Long {
        resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val sizeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) return cursor.getLong(sizeColumn)
            }
        }
        return 0L
    }

    private fun buildFileName(item: AudioItem, rawUrl: String): String {
        val path = runCatching { URI(rawUrl).path.orEmpty() }.getOrDefault("")
        val extension = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
            .takeIf { it in AUDIO_EXTENSIONS } ?: "mp3"
        val rawBase = listOf(item.artist, item.title)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString(" - ")
            .ifBlank { "Audio file" }
        val clean = rawBase
            .replace(Regex("[\\\\/:*?\\\"<>|]"), "_")
            .replace(Regex("\\\\s+"), " ")
            .trim()
            .take(112)
            .ifBlank { "Audio file" }
        return "$clean.$extension"
    }

    private fun refererFor(rawUrl: String): String? = runCatching {
        val host = URI(rawUrl).host?.lowercase(Locale.ROOT).orEmpty()
        when {
            host.contains("audius") -> "https://audius.co/"
            host.contains("albumaty") -> "https://www.albumaty.com/"
            host.contains("hiba") -> "https://hibamusic.com/"
            else -> null
        }
    }.getOrNull()

    private fun isRetryable(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current is IOException) return true
            current = current.cause
        }
        return false
    }

    companion object {
        private const val CHANNEL_ID = "queue_downloads"
        private const val ACTIVE_NOTIFICATION_ID = 5055
        private const val FINAL_NOTIFICATION_ID = 5056
        private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "ogg", "flac", "opus", "webm")
    }
}
