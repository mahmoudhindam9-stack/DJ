package com.example

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.model.AudioItem
import com.example.onlinemusic.OnlineDownloadEngine
import com.example.ui.locale.AppLanguageManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.net.URLConnection
import java.util.Locale

/**
 * Downloads selected online tracks from the active queue completely in the background
 * directly after the user picks the target folder, without showing any blocking popup dialog.
 */
object OnlineQueueDownloader {
    data class Result(val downloaded: Int, val skipped: Int, val failed: Int)

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _downloadStatus = MutableStateFlow<String?>(null)
    val downloadStatus: StateFlow<String?> = _downloadStatus.asStateFlow()

    private const val NOTIFICATION_CHANNEL_ID = "queue_downloads"
    private const val NOTIFICATION_ID = 5055

    /**
     * Immediately starts background downloading for [selectedSongs] into [treeUri].
     * No secondary selection popup is shown — selection happens in Compose before picking the folder.
     */
    fun startDirectBackgroundDownload(context: Context, treeUri: Uri, selectedSongs: List<AudioItem>) {
        val appContext = context.applicationContext
        val isArabic = AppLanguageManager.isArabic
        val onlineSongs = selectedSongs.filter { isHttpSource(it.uri.toString()) }
        if (onlineSongs.isEmpty()) {
            showToast(
                appContext,
                if (isArabic) "لا توجد ملفات قابلة للتنزيل في التحديد" else "No downloadable online tracks selected"
            )
            return
        }

        if (_isDownloading.value) {
            showToast(
                appContext,
                if (isArabic) "يوجد تنزيل جاري بالفعل في الخلفية" else "A background download is already in progress"
            )
            return
        }

        val total = onlineSongs.size
        showToast(
            appContext,
            if (isArabic) "بدء تنزيل $total مقطع في الخلفية..." else "Starting background download ($total track(s))..."
        )
        _isDownloading.value = true
        _downloadStatus.value = if (isArabic) {
            "جاري التنزيل في الخلفية (0/$total)..."
        } else {
            "Downloading in background (0/$total)..."
        }

        activeJob?.cancel()
        activeJob = downloadScope.launch {
            val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            createNotificationChannel(notificationManager, isArabic)

            var downloaded = 0
            var failed = 0
            val resolver = appContext.contentResolver

            try {
                onlineSongs.forEachIndexed { index, song ->
                    if (!isActive) return@forEachIndexed
                    var documentUri: Uri? = null
                    val songTitle = song.title.ifBlank { "Track ${index + 1}" }
                    val currentStep = index + 1

                    _downloadStatus.value = if (isArabic) {
                        "تنزيل ($currentStep/$total): $songTitle"
                    } else {
                        "Downloading ($currentStep/$total): $songTitle"
                    }
                    updateProgressNotification(
                        appContext,
                        notificationManager,
                        title = if (isArabic) "تنزيل القائمة ($currentStep/$total)" else "Queue Download ($currentStep/$total)",
                        text = songTitle,
                        progress = 0,
                        max = 100,
                        ongoing = true
                    )

                    try {
                        val fileName = fileNameFor(song)
                        findChildByName(resolver, treeUri, fileName)?.let { existing ->
                            runCatching { DocumentsContract.deleteDocument(resolver, existing) }
                        }

                        val mime = URLConnection.guessContentTypeFromName(fileName) ?: "audio/mpeg"
                        val treeDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
                            ?: error(if (isArabic) "مجلد الحفظ غير صالح" else "Invalid destination folder")
                        documentUri = DocumentsContract.createDocument(
                            resolver,
                            DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocumentId),
                            mime,
                            fileName
                        ) ?: error(if (isArabic) "تعذر إنشاء الملف $fileName" else "Failed to create file $fileName")

                        val referer = refererFor(song.uri.toString())
                        OnlineDownloadEngine.downloadToUri(
                            rawUrl = song.uri.toString(),
                            resolver = resolver,
                            destination = documentUri,
                            referer = referer,
                            onProgress = { bytesWritten, totalBytes ->
                                val percent = if (totalBytes > 0) {
                                    ((bytesWritten * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                } else {
                                    0
                                }
                                updateProgressNotification(
                                    appContext,
                                    notificationManager,
                                    title = if (isArabic) {
                                        "تنزيل ($currentStep/$total): $songTitle"
                                    } else {
                                        "Downloading ($currentStep/$total): $songTitle"
                                    },
                                    text = "$percent%",
                                    progress = percent,
                                    max = 100,
                                    ongoing = true
                                )
                            }
                        )
                        downloaded++
                    } catch (e: Exception) {
                        documentUri?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
                        android.util.Log.w("OnlineQueueDownloader", "Download failed for ${song.title}", e)
                        failed++
                    }
                }

                val completionMessage = if (isArabic) {
                    if (failed == 0) "اكتمل التنزيل: تم حفظ $downloaded مقطع بنجاح"
                    else "اكتمل التنزيل: تم تنزيل $downloaded، وفشل $failed"
                } else {
                    if (failed == 0) "Download complete: $downloaded track(s) saved"
                    else "Download complete: $downloaded saved, $failed failed"
                }
                _downloadStatus.value = completionMessage
                showToast(appContext, completionMessage)

                updateProgressNotification(
                    appContext,
                    notificationManager,
                    title = if (isArabic) "اكتمل تنزيل قائمة الانتظار" else "Queue Download Complete",
                    text = if (isArabic) "تم تنزيل $downloaded مقطع بنجاح" else "$downloaded track(s) downloaded",
                    progress = 100,
                    max = 100,
                    ongoing = false
                )
            } catch (t: Throwable) {
                if (t !is CancellationException) {
                    val errMsg = if (isArabic) "فشل تنزيل القائمة: ${t.message}" else "Queue download failed: ${t.message}"
                    _downloadStatus.value = errMsg
                    showToast(appContext, errMsg)
                }
            } finally {
                _isDownloading.value = false
            }
        }
    }

    fun startBackgroundDownload(context: Context, treeUri: Uri, songs: List<AudioItem>) {
        startDirectBackgroundDownload(context, treeUri, songs)
    }

    suspend fun download(context: Context, treeUri: Uri, songs: List<AudioItem>): Result {
        startDirectBackgroundDownload(context, treeUri, songs)
        return Result(0, 0, 0)
    }

    private fun createNotificationChannel(notificationManager: NotificationManager?, isArabic: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && notificationManager != null) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                if (isArabic) "تنزيلات قائمة الانتظار" else "Queue Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = if (isArabic) {
                    "إشعارات تنزيل ملفات الصوت في الخلفية"
                } else {
                    "Background audio queue download notifications"
                }
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun updateProgressNotification(
        context: Context,
        notificationManager: NotificationManager?,
        title: String,
        text: String,
        progress: Int,
        max: Int,
        ongoing: Boolean
    ) {
        if (notificationManager == null) return
        val builder = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)

        if (ongoing && max > 0) {
            builder.setProgress(max, progress, false)
        } else if (!ongoing) {
            builder.setProgress(0, 0, false)
            builder.setAutoCancel(true)
        }

        runCatching {
            notificationManager.notify(NOTIFICATION_ID, builder.build())
        }
    }

    private fun findChildByName(resolver: ContentResolver, treeUri: Uri, name: String): Uri? {
        val treeDocumentId = DocumentsContract.getTreeDocumentId(treeUri) ?: return null
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocumentId)
        resolver.query(
            childrenUri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            "${DocumentsContract.Document.COLUMN_DISPLAY_NAME} = ?",
            arrayOf(name),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                return DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(0))
            }
        }
        return null
    }

    private fun isHttpSource(source: String): Boolean =
        source.startsWith("http://", true) || source.startsWith("https://", true)

    private fun refererFor(rawUrl: String): String? = runCatching {
        val host = URI(rawUrl).host?.lowercase(Locale.ROOT).orEmpty()
        when {
            host.contains("audius") -> "https://audius.co/"
            host.contains("albumaty") -> "https://www.albumaty.com/"
            else -> null
        }
    }.getOrNull()

    private fun fileNameFor(song: AudioItem): String {
        val raw = song.title.trim().ifBlank { "Unknown Track" }
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "Unknown Track" }
        val lower = cleaned.lowercase(Locale.ROOT)
        return if (EXTENSIONS.any { lower.endsWith(it) }) cleaned else "$cleaned.mp3"
    }

    private fun showToast(context: Context, text: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }

    private val EXTENSIONS = setOf(".mp3", ".m4a", ".aac", ".wav", ".ogg", ".flac", ".opus", ".webm")
}
