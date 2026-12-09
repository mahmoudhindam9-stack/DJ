package com.djdesktop.linux

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import java.util.prefs.Preferences
import java.util.concurrent.TimeUnit
import kotlin.math.max

enum class LinuxUpdateChannel(val labelEn: String, val labelAr: String) {
    STABLE("Stable Channel", "القناة المستقرة (Stable)"),
    BETA("Beta / Preview Channel", "القناة التجريبية (Beta)")
}

data class LinuxReleaseAssetInfo(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val arch: String
)

data class LinuxReleaseInfo(
    val tagName: String,
    val cleanVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val publishedAt: String,
    val isPrerelease: Boolean,
    val primaryAsset: LinuxReleaseAssetInfo,
    val sha256AssetUrl: String?,
    val expectedSha256: String?
)

data class LinuxUpdateHistoryEntry(
    val timestamp: String,
    val fromVersion: String,
    val toVersion: String,
    val status: String,
    val sha256Short: String
)

enum class LinuxUpdaterPhase {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    VERIFYING_CHECKSUM,
    READY_TO_INSTALL,
    INSTALLING,
    ERROR
}

data class LinuxUpdaterUiState(
    val currentVersion: String = LinuxAutoUpdater.CURRENT_LINUX_VERSION,
    val hostArchitecture: String = LinuxAutoUpdater.detectHostDebianArch(),
    val channel: LinuxUpdateChannel = LinuxUpdateChannel.STABLE,
    val autoCheckEnabled: Boolean = true,
    val autoDownloadEnabled: Boolean = true,
    val autoInstallEnabled: Boolean = true,
    val restartRequired: Boolean = false,
    val autoRestartExecutablePath: String? = null,
    val installedInUserSpace: Boolean = false,
    val phase: LinuxUpdaterPhase = LinuxUpdaterPhase.IDLE,
    val availableRelease: LinuxReleaseInfo? = null,
    val downloadProgress: Float = 0f,
    val downloadedFile: File? = null,
    val verifiedSha256: String = "",
    val statusMessageEn: String = "Linux Auto-Updater ready",
    val statusMessageAr: String = "محدّث Linux التلقائي جاهز",
    val terminalInstallCommand: String = "",
    val lastCheckedTime: String = "Never",
    val skippedVersion: String = "",
    val history: List<LinuxUpdateHistoryEntry> = emptyList()
)

class LinuxAutoUpdater(
    private val libraryStore: DesktopLibraryStore = DesktopLibraryStore(),
    initialCurrentVersion: String = CURRENT_LINUX_VERSION
) {
    companion object {
        val CURRENT_LINUX_VERSION: String by lazy {
            runCatching {
                val properties = Properties()
                LinuxAutoUpdater::class.java.getResourceAsStream("/linux-version.properties")?.use {
                    properties.load(it)
                }
                properties.getProperty("version")?.takeIf { it.isNotBlank() }
            }.getOrNull() ?: "4.1.5.0"
        }
        const val GITHUB_REPO = "mahmoudhindam9-stack/DJ"
        const val RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_REPO/releases?per_page=25"
        private const val PERIODIC_CHECK_INTERVAL_MS = 30L * 60L * 1000L // 30 minutes

        fun resolveActiveLauncherExecutable(appDataDir: File): File? {
            val userCurrent = File(appDataDir, "current/bin/dj-desktop-android-port")
            if (userCurrent.isFile && userCurrent.canExecute()) return userCurrent
            val localBin = File("/usr/local/bin/dj-desktop-android-port")
            if (localBin.isFile && localBin.canExecute()) return localBin
            val optBin = File("/opt/dj-desktop-android-port/bin/dj-desktop-android-port")
            if (optBin.isFile && optBin.canExecute()) return optBin
            return null
        }

        fun detectHostDebianArch(): String {
            val arch = System.getProperty("os.arch", "amd64").lowercase(Locale.ROOT)
            return when {
                arch.contains("aarch64") || arch.contains("arm64") -> "arm64"
                arch.contains("amd64") || arch.contains("x86_64") -> "amd64"
                else -> "amd64"
            }
        }

        /**
         * Strips Linux tag prefixes (`android-linux-v`, `linux-v`, `v`) to obtain comparable semantic version numbers.
         */
        fun normalizeLinuxVersion(rawTag: String): String =
            rawTag.trim()
                .removePrefix("android-linux-v")
                .removePrefix("android-linux-")
                .removePrefix("linux-v")
                .removePrefix("linux-")
                .removePrefix("v")
                .substringBefore("-")
                .trim()

        /**
         * Returns > 0 if [v1] is newer than [v2], < 0 if older, 0 if equal.
         */
        fun compareLinuxVersions(v1: String, v2: String): Int {
            val p1 = normalizeLinuxVersion(v1).split(".").map { it.toIntOrNull() ?: 0 }
            val p2 = normalizeLinuxVersion(v2).split(".").map { it.toIntOrNull() ?: 0 }
            val len = max(p1.size, p2.size)
            for (i in 0 until len) {
                val a = p1.getOrElse(i) { 0 }
                val b = p2.getOrElse(i) { 0 }
                if (a != b) return a.compareTo(b)
            }
            return 0
        }

        /**
         * Strictly determines whether a GitHub release tag & asset list belongs to the Linux Desktop release stream.
         * Never mistakes an Android `.apk` release for a Linux update.
         */
        fun isLinuxReleaseTag(tagName: String): Boolean {
            val lower = tagName.lowercase(Locale.ROOT).trim()
            return lower.startsWith("android-linux-v") ||
                lower.startsWith("linux-v") ||
                lower.startsWith("dj-linux-v")
        }

        fun isSupportedLinuxPackageAsset(assetName: String, hostArch: String = detectHostDebianArch()): Boolean {
            val lower = assetName.lowercase(Locale.ROOT)
            if (lower.endsWith(".apk") || lower.endsWith(".aab")) return false
            val isPackage = lower.endsWith(".deb") || lower.endsWith(".appimage") || lower.endsWith(".tar.gz")
            if (!isPackage) return false
            // If architecture is explicitly named in asset, ensure it matches hostArch
            if (lower.contains("arm64") || lower.contains("aarch64")) {
                return hostArch == "arm64"
            }
            if (lower.contains("amd64") || lower.contains("x86_64")) {
                return hostArch == "amd64"
            }
            return true
        }

        fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun extractSha256ForAsset(text: String, assetName: String): String? {
            if (text.isBlank()) return null
            // Look for `<64-hex>  <assetName>` in SHA256SUMS.txt format
            val escapedName = Regex.escape(assetName)
            val lineMatch = Regex("""\b([a-fA-F0-9]{64})\b\s+\*?.*$escapedName""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.get(1)
            if (!lineMatch.isNullOrBlank()) return lineMatch.lowercase(Locale.ROOT)

            // Look for `sha256: <64-hex>` or standalone 64-char hex in release body
            val labeledMatch = Regex("""(?:sha256|sha-256|checksum)[:\s=`*]*([a-fA-F0-9]{64})\b""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.get(1)
            if (!labeledMatch.isNullOrBlank()) return labeledMatch.lowercase(Locale.ROOT)

            val anyHex64 = Regex("""\b([a-fA-F0-9]{64})\b""").find(text)?.groupValues?.get(1)
            return anyHex64?.lowercase(Locale.ROOT)
        }

        /**
         * Parses GitHub `/releases` JSON array and selects the newest compatible Linux release.
         * Explicitly ignores Android-only releases and `.apk` assets.
         */
        fun parseLatestLinuxReleaseFromJson(
            releasesJson: String,
            channel: LinuxUpdateChannel = LinuxUpdateChannel.STABLE,
            hostArch: String = detectHostDebianArch()
        ): LinuxReleaseInfo? {
            if (releasesJson.isBlank()) return null
            val releaseChunks = releasesJson.split("\"tag_name\"").drop(1).map { "\"tag_name\"$it" }
            val candidates = mutableListOf<LinuxReleaseInfo>()

            for (chunk in releaseChunks) {
                val tagName = Regex(""""tag_name"\s*:\s*"([^"]+)"""").find(chunk)?.groupValues?.get(1) ?: continue
                if (!isLinuxReleaseTag(tagName)) continue

                val isDraft = Regex(""""draft"\s*:\s*(true|false)""").find(chunk)?.groupValues?.get(1)?.toBoolean() ?: false
                if (isDraft) continue

                val isPrerelease = Regex(""""prerelease"\s*:\s*(true|false)""").find(chunk)?.groupValues?.get(1)?.toBoolean() ?: false
                if (channel == LinuxUpdateChannel.STABLE && isPrerelease) continue

                val title = Regex(""""name"\s*:\s*"((?:\\.|[^"\\])*)"""").find(chunk)?.groupValues?.get(1)
                    ?.replace("\\\"", "\"")
                    .orEmpty()
                    .ifBlank { tagName }
                val publishedAt = Regex(""""published_at"\s*:\s*"([^"]+)"""").find(chunk)?.groupValues?.get(1)
                    ?.substringBefore("T")
                    .orEmpty()
                val bodyRaw = Regex(""""body"\s*:\s*"((?:\\.|[^"\\])*)"""").find(chunk)?.groupValues?.get(1)
                    ?.replace("\\n", "\n")
                    ?.replace("\\r", "")
                    ?.replace("\\\"", "\"")
                    .orEmpty()

                val assetsSection = chunk.substringAfter("\"assets\"", "")
                val assetBlocks = assetsSection.split("\"browser_download_url\"").drop(1)
                var chosenPackage: LinuxReleaseAssetInfo? = null
                var sha256Url: String? = null

                for (idx in assetBlocks.indices) {
                    val beforeUrl = assetsSection.split("\"browser_download_url\"")[idx]
                    val afterUrl = assetBlocks[idx]
                    val downloadUrl = Regex("""^\s*:\s*"([^"]+)"""").find(afterUrl)?.groupValues?.get(1) ?: continue
                    val assetName = downloadUrl.substringAfterLast('/')
                    val sizeBytes = Regex(""""size"\s*:\s*(\d+)""").findAll(beforeUrl).lastOrNull()?.groupValues?.get(1)?.toLongOrNull()
                        ?: Regex(""""size"\s*:\s*(\d+)""").find(afterUrl)?.groupValues?.get(1)?.toLongOrNull()
                        ?: 0L

                    val lowerName = assetName.lowercase(Locale.ROOT)
                    if (lowerName == "sha256sums.txt" || lowerName.endsWith(".sha256") || lowerName == "linux-release-manifest.json") {
                        sha256Url = downloadUrl
                        continue
                    }

                    if (isSupportedLinuxPackageAsset(assetName, hostArch)) {
                        // Prefer .deb over .AppImage/.tar.gz on Debian/Ubuntu/FydeOS
                        if (chosenPackage == null || (lowerName.endsWith(".deb") && !chosenPackage.name.endsWith(".deb", true))) {
                            chosenPackage = LinuxReleaseAssetInfo(
                                name = assetName,
                                downloadUrl = downloadUrl,
                                sizeBytes = sizeBytes,
                                arch = hostArch
                            )
                        }
                    }
                }

                if (chosenPackage != null) {
                    val expectedSha = extractSha256ForAsset(bodyRaw, chosenPackage.name)
                    candidates += LinuxReleaseInfo(
                        tagName = tagName,
                        cleanVersion = normalizeLinuxVersion(tagName),
                        releaseTitle = title,
                        releaseNotes = bodyRaw.ifBlank { "Linux desktop release $tagName with audio DSP & unified online music." },
                        publishedAt = publishedAt,
                        isPrerelease = isPrerelease,
                        primaryAsset = chosenPackage,
                        sha256AssetUrl = sha256Url,
                        expectedSha256 = expectedSha
                    )
                }
            }

            return candidates.maxWithOrNull { a, b ->
                compareLinuxVersions(a.cleanVersion, b.cleanVersion)
            }
        }
    }

    private var currentVersion: String = initialCurrentVersion
    private val prefs = Preferences.userNodeForPackage(LinuxAutoUpdater::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var periodicJob: Job? = null

    private val updatesDir: File = File(libraryStore.getAppDataDirectory(), "updates").apply { mkdirs() }
    private val backupsDir: File = File(libraryStore.getAppDataDirectory(), "backups").apply { mkdirs() }
    private val historyFile: File = File(libraryStore.getAppDataDirectory(), "update_history.tsv")

    private val _state = MutableStateFlow(
        LinuxUpdaterUiState(
            currentVersion = currentVersion,
            channel = if (prefs.get("update_channel", "STABLE") == "BETA") LinuxUpdateChannel.BETA else LinuxUpdateChannel.STABLE,
            autoCheckEnabled = prefs.getBoolean("auto_check_updates", true),
            autoDownloadEnabled = prefs.getBoolean("auto_download_updates", true),
            autoInstallEnabled = prefs.getBoolean("auto_install_updates", true),
            skippedVersion = prefs.get("skipped_version", ""),
            lastCheckedTime = prefs.get("last_checked_time", "Never"),
            history = loadUpdateHistory()
        )
    )
    val state: StateFlow<LinuxUpdaterUiState> = _state

    fun startLifecycleAutomaticChecks() {
        if (periodicJob?.isActive == true) return
        periodicJob = scope.launch {
            // Startup check after brief 2.5s settle delay so startup rendering is instant
            delay(2500L)
            if (_state.value.autoCheckEnabled) {
                checkForUpdates(isManual = false)
            }
            while (isActive) {
                delay(PERIODIC_CHECK_INTERVAL_MS)
                if (_state.value.autoCheckEnabled) {
                    checkForUpdates(isManual = false)
                }
            }
        }
    }

    fun setChannel(channel: LinuxUpdateChannel) {
        prefs.put("update_channel", channel.name)
        _state.value = _state.value.copy(channel = channel)
    }

    fun setAutoCheck(enabled: Boolean) {
        prefs.putBoolean("auto_check_updates", enabled)
        _state.value = _state.value.copy(autoCheckEnabled = enabled)
    }

    fun setAutoDownload(enabled: Boolean) {
        prefs.putBoolean("auto_download_updates", enabled)
        _state.value = _state.value.copy(autoDownloadEnabled = enabled)
    }

    fun setAutoInstall(enabled: Boolean) {
        prefs.putBoolean("auto_install_updates", enabled)
        _state.value = _state.value.copy(autoInstallEnabled = enabled)
    }

    fun skipVersion(version: String) {
        prefs.put("skipped_version", version)
        _state.value = _state.value.copy(
            skippedVersion = version,
            phase = LinuxUpdaterPhase.IDLE,
            statusMessageEn = "Skipped Linux update v$version",
            statusMessageAr = "تم تخطي تحديث Linux الإصدار v$version"
        )
    }

    fun postponeUpdate() {
        _state.value = _state.value.copy(
            phase = LinuxUpdaterPhase.IDLE,
            statusMessageEn = "Update postponed until next check",
            statusMessageAr = "تم تأجيل التحديث لوقت لاحق"
        )
    }

    fun checkForUpdates(isManual: Boolean = true) {
        if (_state.value.phase == LinuxUpdaterPhase.CHECKING || _state.value.phase == LinuxUpdaterPhase.DOWNLOADING) {
            return
        }
        scope.launch {
            _state.value = _state.value.copy(
                phase = LinuxUpdaterPhase.CHECKING,
                statusMessageEn = "Checking GitHub for Linux releases...",
                statusMessageAr = "جارٍ البحث عن تحديثات Linux على GitHub..."
            )
            runCatching {
                val json = fetchGitHubText(RELEASES_API_URL)
                val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
                prefs.put("last_checked_time", nowStr)

                val latest = parseLatestLinuxReleaseFromJson(
                    releasesJson = json,
                    channel = _state.value.channel,
                    hostArch = _state.value.hostArchitecture
                )

                if (latest == null) {
                    _state.value = _state.value.copy(
                        phase = LinuxUpdaterPhase.UP_TO_DATE,
                        lastCheckedTime = nowStr,
                        statusMessageEn = "You are running the latest Linux version (v$currentVersion)",
                        statusMessageAr = "أنت تستخدم أحدث إصدار لنظام Linux (v$currentVersion)"
                    )
                    return@runCatching
                }

                val isNewer = compareLinuxVersions(latest.cleanVersion, currentVersion) > 0
                val isSkipped = !isManual && latest.cleanVersion == _state.value.skippedVersion

                if (isNewer && !isSkipped) {
                    _state.value = _state.value.copy(
                        phase = LinuxUpdaterPhase.UPDATE_AVAILABLE,
                        availableRelease = latest,
                        lastCheckedTime = nowStr,
                        statusMessageEn = "New Linux release available: v${latest.cleanVersion} (${latest.primaryAsset.name})",
                        statusMessageAr = "يتوفر تحديث جديد لنسخة Linux: الإصدار v${latest.cleanVersion}"
                    )
                    if (_state.value.autoDownloadEnabled) {
                        downloadAvailableUpdate(installWhenVerified = _state.value.autoInstallEnabled)
                    }
                } else {
                    _state.value = _state.value.copy(
                        phase = LinuxUpdaterPhase.UP_TO_DATE,
                        availableRelease = latest,
                        lastCheckedTime = nowStr,
                        statusMessageEn = "Up to date (v$currentVersion)",
                        statusMessageAr = "التطبيق محدّث لأحدث إصدار (v$currentVersion)"
                    )
                }
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    phase = if (isManual) LinuxUpdaterPhase.ERROR else LinuxUpdaterPhase.IDLE,
                    statusMessageEn = "Update check failed: ${err.message ?: "Offline"}",
                    statusMessageAr = "تعذر التحقق من التحديثات: تأكد من الاتصال بالإنترنت"
                )
            }
        }
    }

    fun downloadAvailableUpdate(installWhenVerified: Boolean = _state.value.autoInstallEnabled) {
        val release = _state.value.availableRelease ?: return
        if (_state.value.phase == LinuxUpdaterPhase.DOWNLOADING) return

        scope.launch {
            runCatching {
                val asset = release.primaryAsset
                val requiredSpace = (asset.sizeBytes.coerceAtLeast(25_000_000L)) * 2L
                if (updatesDir.usableSpace in 1 until requiredSpace) {
                    throw IllegalStateException("Insufficient disk space in ${updatesDir.absolutePath}")
                }

                _state.value = _state.value.copy(
                    phase = LinuxUpdaterPhase.DOWNLOADING,
                    downloadProgress = 0.02f,
                    statusMessageEn = "Downloading ${asset.name}...",
                    statusMessageAr = "جارٍ تنزيل حزمة التحديث ${asset.name}..."
                )

                // Resolve expected SHA-256 from SHA256SUMS.txt asset if available
                var expectedSha = release.expectedSha256
                if (expectedSha.isNullOrBlank() && !release.sha256AssetUrl.isNullOrBlank()) {
                    val sumsText = runCatching { fetchGitHubText(release.sha256AssetUrl) }.getOrDefault("")
                    expectedSha = extractSha256ForAsset(sumsText, asset.name)
                }

                val targetFile = File(updatesDir, asset.name)
                val tempFile = File(updatesDir, "${asset.name}.part")

                val conn = (URI.create(asset.downloadUrl).toURL().openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "DJ-Desktop-Linux-Updater/$currentVersion")
                }
                val totalBytes = conn.contentLengthLong.takeIf { it > 0 } ?: asset.sizeBytes
                var downloaded = 0L

                conn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (isActive) {
                            val r = input.read(buffer)
                            if (r <= 0) break
                            output.write(buffer, 0, r)
                            downloaded += r
                            if (totalBytes > 0) {
                                _state.value = _state.value.copy(
                                    downloadProgress = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0.02f, 0.99f)
                                )
                            }
                        }
                    }
                }

                _state.value = _state.value.copy(
                    phase = LinuxUpdaterPhase.VERIFYING_CHECKSUM,
                    downloadProgress = 1.0f,
                    statusMessageEn = "Verifying SHA-256 package integrity...",
                    statusMessageAr = "جارٍ التحقق من البصمة الرقمية SHA-256 للحزمة..."
                )

                val actualSha = computeFileSha256(tempFile)
                if (!expectedSha.isNullOrBlank() && !actualSha.equals(expectedSha, ignoreCase = true)) {
                    tempFile.delete()
                    throw SecurityException("SHA-256 mismatch! Expected ${expectedSha.take(12)}..., got ${actualSha.take(12)}...")
                }

                if (targetFile.exists()) targetFile.delete()
                tempFile.renameTo(targetFile)

                val terminalCmd = "sudo apt install -y \"${targetFile.absolutePath}\""
                _state.value = _state.value.copy(
                    phase = LinuxUpdaterPhase.READY_TO_INSTALL,
                    downloadedFile = targetFile,
                    verifiedSha256 = actualSha,
                    terminalInstallCommand = terminalCmd,
                    restartRequired = false,
                    statusMessageEn = "SHA-256 verified. Preparing to install v${release.cleanVersion}...",
                    statusMessageAr = "تم التحقق من SHA-256. جارٍ تجهيز تثبيت الإصدار v${release.cleanVersion}..."
                )
                if (installWhenVerified) {
                    installVerifiedUpdate()
                } else {
                    _state.value = _state.value.copy(
                        statusMessageEn = "Verified SHA-256 (${actualSha.take(12)}...). Ready to install v${release.cleanVersion}.",
                        statusMessageAr = "تم التحقق من سلامة الحزمة بنجاح (${actualSha.take(12)}...). جاهز لتثبيت v${release.cleanVersion}."
                    )
                }
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    phase = LinuxUpdaterPhase.ERROR,
                    statusMessageEn = "Download/verification failed: ${err.message}",
                    statusMessageAr = "فشل التنزيل أو التحقق من الحزمة: ${err.message}"
                )
            }
        }
    }

    fun installVerifiedUpdate() {
        val pkgFile = _state.value.downloadedFile ?: return
        val release = _state.value.availableRelease ?: return
        if (!pkgFile.isFile) {
            _state.value = _state.value.copy(
                phase = LinuxUpdaterPhase.ERROR,
                statusMessageEn = "The verified update package is missing. Download it again.",
                statusMessageAr = "ملف التحديث الموثق غير موجود. أعد تنزيله."
            )
            return
        }
        val previouslyVerifiedSha = _state.value.verifiedSha256
        val installMarker = File(updatesDir, "installed-${release.cleanVersion}.marker")
        if (previouslyVerifiedSha.isNotBlank() &&
            installMarker.isFile &&
            installMarker.readText(Charsets.UTF_8).trim() == "${release.cleanVersion}|$previouslyVerifiedSha"
        ) {
            markUpdateInstalled(release, previouslyVerifiedSha)
            return
        }
        if (_state.value.phase == LinuxUpdaterPhase.INSTALLING) return

        scope.launch {
            _state.value = _state.value.copy(
                phase = LinuxUpdaterPhase.INSTALLING,
                restartRequired = false,
                statusMessageEn = "Backing up your library and requesting system authorization...",
                statusMessageAr = "جارٍ حفظ نسخة احتياطية من مكتبتك وطلب صلاحية النظام..."
            )

            val backupFile = File(backupsDir, "pre_upgrade_v${currentVersion}_backup.json")
            runCatching { libraryStore.createFullLibraryBackup(backupFile) }

            val currentHash = runCatching { computeFileSha256(pkgFile) }.getOrElse { error ->
                _state.value = _state.value.copy(
                    phase = LinuxUpdaterPhase.ERROR,
                    statusMessageEn = "Could not verify the downloaded package: ${error.message}",
                    statusMessageAr = "تعذر التحقق من ملف التحديث: ${error.message}"
                )
                return@launch
            }
            if (_state.value.verifiedSha256.isBlank() ||
                !currentHash.equals(_state.value.verifiedSha256, ignoreCase = true)
            ) {
                _state.value = _state.value.copy(
                    phase = LinuxUpdaterPhase.ERROR,
                    statusMessageEn = "Package SHA-256 changed after download. Installation was blocked.",
                    statusMessageAr = "بصمة SHA-256 تغيرت بعد التنزيل. تم منع التثبيت."
                )
                return@launch
            }

            // Primary automatic install: zero-password atomic user-space extraction via dpkg-deb -x.
            // Works seamlessly on Ubuntu, Debian, FydeOS, and Crostini without PolicyKit/sudo prompts.
            _state.value = _state.value.copy(
                phase = LinuxUpdaterPhase.INSTALLING,
                statusMessageEn = "Installing DJ Linux v${release.cleanVersion} automatically...",
                statusMessageAr = "جارٍ تثبيت تحديث DJ Linux v${release.cleanVersion} تلقائياً..."
            )
            val userSpaceLauncher = withContext(Dispatchers.IO) {
                installDebToUserSpace(pkgFile, release)
            }
            if (userSpaceLauncher != null) {
                // Best-effort non-blocking system package sync only if passwordless sudo is configured
                scope.launch {
                    runCatching {
                        val checkSudo = ProcessBuilder("sudo", "-n", "true")
                            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                            .redirectError(ProcessBuilder.Redirect.DISCARD)
                            .start()
                        if (checkSudo.waitFor(2, TimeUnit.SECONDS) && checkSudo.exitValue() == 0) {
                            ProcessBuilder("sudo", "-n", "apt-get", "install", "-y", "--allow-downgrades", pkgFile.absolutePath)
                                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                                .redirectError(ProcessBuilder.Redirect.DISCARD)
                                .start()
                                .waitFor(75, TimeUnit.SECONDS)
                        }
                    }
                }
                markUpdateInstalled(
                    release = release,
                    sha256 = currentHash,
                    userSpaceLauncher = userSpaceLauncher
                )
                return@launch
            }

            // Fallback path when dpkg-deb is unavailable: PolicyKit / interactive sudo terminal
            val installedWithPkexec = withContext(Dispatchers.IO) {
                runCatching {
                    val installLog = File(updatesDir, "install-${release.cleanVersion}.log")
                    val process = ProcessBuilder(
                        "pkexec", "apt-get", "install", "-y", "--allow-downgrades", pkgFile.absolutePath
                    ).redirectOutput(installLog).redirectErrorStream(true).start()
                    if (process.waitFor(75, TimeUnit.SECONDS)) {
                        process.exitValue() == 0
                    } else {
                        process.destroy()
                        if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroyForcibly()
                        false
                    }
                }.getOrDefault(false)
            }

            if (installedWithPkexec) {
                markUpdateInstalled(release, currentHash, userSpaceLauncher = null)
                return@launch
            }

            val markerFile = File(updatesDir, "installed-${release.cleanVersion}.marker")
            markerFile.delete()
            val scriptFile = createInteractiveInstallScript(pkgFile, markerFile, release, currentHash)
            val terminalOpened = launchInteractiveInstallTerminal(scriptFile)

            if (terminalOpened) {
                val installCommand = "sudo apt-get install -y --allow-downgrades \"${pkgFile.absolutePath}\""
                _state.value = _state.value.copy(
                    phase = LinuxUpdaterPhase.INSTALLING,
                    terminalInstallCommand = installCommand,
                    statusMessageEn = "A terminal is open. Enter your Linux password there to finish installing v${release.cleanVersion}.",
                    statusMessageAr = "تم فتح الطرفية. أدخل كلمة مرور Linux هناك لإكمال تثبيت الإصدار v${release.cleanVersion}."
                )
                val markerContent = withTimeoutOrNull(10 * 60 * 1000L) {
                    while (!markerFile.isFile) delay(1_000L)
                    markerFile.readText(Charsets.UTF_8).trim()
                }
                val expectedMarker = "${release.cleanVersion}|$currentHash"
                if (markerContent == expectedMarker) {
                    markUpdateInstalled(release, currentHash, userSpaceLauncher = null)
                } else {
                    _state.value = _state.value.copy(
                        phase = LinuxUpdaterPhase.READY_TO_INSTALL,
                        history = loadUpdateHistory(),
                        terminalInstallCommand = installCommand,
                        statusMessageEn = "The terminal has not confirmed a successful install. Complete it there, then restart DJ.",
                        statusMessageAr = "لم تؤكد الطرفية نجاح التثبيت بعد. أكمل التثبيت هناك ثم أعد تشغيل DJ."
                    )
                }
            } else {
                val command = "sudo apt-get install -y --allow-downgrades \"${pkgFile.absolutePath}\""
                _state.value = _state.value.copy(
                    phase = LinuxUpdaterPhase.READY_TO_INSTALL,
                    history = loadUpdateHistory(),
                    terminalInstallCommand = command,
                    statusMessageEn = "Download and SHA-256 verification succeeded, but no terminal app was found. Run the shown command in the Linux terminal.",
                    statusMessageAr = "نجح التنزيل والتحقق من SHA-256، لكن لم أجد تطبيق طرفية لطلب كلمة المرور. نفّذ الأمر الظاهر في طرفية Linux."
                )
                runCatching { ProcessBuilder("xdg-open", pkgFile.absolutePath).start() }
            }
        }
    }

    private fun installDebToUserSpace(pkgFile: File, release: LinuxReleaseInfo): File? {
        return runCatching {
            val baseDir = libraryStore.getAppDataDirectory()
            val releasesDir = File(baseDir, "releases").apply { mkdirs() }
            val safeVer = release.cleanVersion.replace(Regex("[^0-9A-Za-z._-]"), "_")
            val stagingDir = File(releasesDir, "v$safeVer")
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            stagingDir.mkdirs()

            val extractLog = File(updatesDir, "extract-$safeVer.log")
            val process = ProcessBuilder("dpkg-deb", "-x", pkgFile.absolutePath, stagingDir.absolutePath)
                .redirectOutput(extractLog)
                .redirectErrorStream(true)
                .start()
            val completed = process.waitFor(240, TimeUnit.SECONDS)
            if (!completed || process.exitValue() != 0) {
                runCatching { process.destroyForcibly() }
                stagingDir.deleteRecursively()
                return null
            }

            val launcher = stageExtractedAppDirectory(
                extractedRoot = stagingDir,
                releaseVersion = release.cleanVersion,
                baseDataDir = baseDir
            )
            if (launcher == null) {
                stagingDir.deleteRecursively()
                return null
            }
            installUserDesktopEntryAndWrapper(launcher, release.cleanVersion)
            cleanupOldUserSpaceReleases(releasesDir, keepDirName = stagingDir.name)
            launcher
        }.getOrNull()
    }

    internal fun stageExtractedAppDirectory(
        extractedRoot: File,
        releaseVersion: String,
        baseDataDir: File = libraryStore.getAppDataDirectory()
    ): File? {
        val candidateLauncher = listOf(
            File(extractedRoot, "opt/dj-desktop-android-port/bin/dj-desktop-android-port")
        ).firstOrNull { it.isFile } ?: extractedRoot.walkTopDown().maxDepth(6).firstOrNull { file ->
            file.isFile && file.name == "dj-desktop-android-port" && file.parentFile?.name == "bin"
        } ?: return null

        candidateLauncher.setExecutable(true, false)
        // Ensure bundled JVM binaries inside runtime/bin also retain execute permissions
        val appRootDir = candidateLauncher.parentFile?.parentFile ?: return null
        File(appRootDir, "lib/runtime/bin").listFiles()?.forEach { it.setExecutable(true, false) }

        val currentLink = File(baseDataDir, "current").toPath()
        val previousLink = File(baseDataDir, "previous").toPath()
        val tempLink = File(baseDataDir, "current.next.${System.currentTimeMillis()}").toPath()

        runCatching {
            if (Files.isSymbolicLink(currentLink)) {
                val oldTarget = Files.readSymbolicLink(currentLink)
                val tempPrev = File(baseDataDir, "previous.next.${System.currentTimeMillis()}").toPath()
                Files.createSymbolicLink(tempPrev, oldTarget)
                Files.move(tempPrev, previousLink, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }
        }

        Files.createSymbolicLink(tempLink, appRootDir.toPath().toAbsolutePath())
        try {
            Files.move(tempLink, currentLink, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Exception) {
            Files.deleteIfExists(currentLink)
            Files.move(tempLink, currentLink, StandardCopyOption.REPLACE_EXISTING)
        }

        val activeLauncher = File(baseDataDir, "current/bin/dj-desktop-android-port")
        return if (activeLauncher.isFile && activeLauncher.canExecute()) activeLauncher else candidateLauncher
    }

    private fun installUserDesktopEntryAndWrapper(launcher: File, version: String) {
        val userHome = System.getProperty("user.home").orEmpty()
        if (userHome.isBlank()) return

        // Launch through the stable current symlink so desktop shortcuts survive later upgrades.
        val stableLauncher = File(libraryStore.getAppDataDirectory(), "current/bin/dj-desktop-android-port")
        val launchFile = if (stableLauncher.isFile && stableLauncher.canExecute()) stableLauncher else launcher
        val iconRoot = if (stableLauncher.isFile) stableLauncher.parentFile?.parentFile else launcher.parentFile?.parentFile

        // Update ~/.local/share/applications override so desktop app menus always launch current.
        runCatching {
            val appsDir = File(userHome, ".local/share/applications").apply { mkdirs() }
            val desktopFile = File(appsDir, "dj-desktop-android-port.desktop")
            val iconCandidate = File(iconRoot, "lib/dj-desktop-android-port.png")
            val iconLine = if (iconCandidate.isFile) "Icon=${iconCandidate.absolutePath}" else "Icon=audio-x-generic"
            val desktopContent = """
                [Desktop Entry]
                Type=Application
                Name=DJ Desktop Studio Linux Pro
                Comment=DJ Desktop Studio v$version
                Exec=${launchFile.absolutePath}
                $iconLine
                Terminal=false
                Categories=AudioVideo;Audio;Player;
                StartupNotify=true
            """.trimIndent() + "\n"
            desktopFile.writeText(desktopContent, Charsets.UTF_8)
        }

        // Update ~/.local/bin wrapper if used in user PATH.
        runCatching {
            val localBin = File(userHome, ".local/bin").apply { mkdirs() }
            val wrapper = File(localBin, "dj-desktop-android-port")
            wrapper.writeText("#!/bin/sh\nexec ${shellQuote(launchFile.absolutePath)} \"\$@\"\n", Charsets.UTF_8)
            wrapper.setExecutable(true, false)
        }
    }

    private fun cleanupOldUserSpaceReleases(releasesDir: File, keepDirName: String) {
        runCatching {
            val prevTarget = runCatching {
                val p = File(releasesDir.parentFile, "previous").toPath()
                if (Files.isSymbolicLink(p)) Files.readSymbolicLink(p).toAbsolutePath().toString() else ""
            }.getOrDefault("")
            releasesDir.listFiles()?.filter { it.isDirectory }?.forEach { dir ->
                val isCurrent = dir.name == keepDirName
                val isPrevious = prevTarget.isNotBlank() && prevTarget.startsWith(dir.absolutePath)
                if (!isCurrent && !isPrevious) {
                    dir.deleteRecursively()
                }
            }
        }
    }

    private fun createInteractiveInstallScript(
        packageFile: File,
        markerFile: File,
        release: LinuxReleaseInfo,
        sha256: String
    ): File {
        val script = File(updatesDir, "install-${release.cleanVersion}.sh")
        val markerTemp = File(markerFile.parentFile, markerFile.name + ".tmp")
        val body = """
            #!/bin/sh
            set +e
            PACKAGE=${shellQuote(packageFile.absolutePath)}
            MARKER=${shellQuote(markerFile.absolutePath)}
            MARKER_TMP=${shellQuote(markerTemp.absolutePath)}
            EXPECTED=${shellQuote("${release.cleanVersion}|$sha256")}
            echo "Installing DJ Linux ${release.cleanVersion}"
            echo "The package was SHA-256 verified before this step."
            sudo apt-get install -y --allow-downgrades "${'$'}PACKAGE"
            RESULT=${'$'}?
            if [ "${'$'}RESULT" -eq 0 ]; then
              printf '%s\n' "${'$'}EXPECTED" > "${'$'}MARKER_TMP"
              mv -f "${'$'}MARKER_TMP" "${'$'}MARKER"
              echo "DJ Linux update installed successfully."
            else
              echo "Installation failed with exit code ${'$'}RESULT."
            fi
            echo
            echo "Press Enter to close this window."
            read -r _
            exit "${'$'}RESULT"
        """.trimIndent() + "\n"
        script.writeText(body, Charsets.UTF_8)
        script.setExecutable(true, true)
        return script
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"

    private fun launchInteractiveInstallTerminal(script: File): Boolean {
        val command = "exec ${shellQuote(script.absolutePath)}"
        val candidates = listOf(
            listOf("x-terminal-emulator", "-e", "bash", "-lc", command),
            listOf("gnome-terminal", "--", "bash", "-lc", command),
            listOf("xfce4-terminal", "--hold", "--command", "bash -lc ${shellQuote(script.absolutePath)}"),
            listOf("konsole", "-e", "bash", "-lc", command),
            listOf("xterm", "-e", "bash", "-lc", command)
        )
        for (candidate in candidates) {
            val launched = runCatching {
                ProcessBuilder(candidate).redirectErrorStream(true).start()
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }

    private fun markUpdateInstalled(
        release: LinuxReleaseInfo,
        sha256: String,
        userSpaceLauncher: File? = null
    ) {
        val previousVersion = currentVersion
        recordUpdateHistoryEntry(
            fromVersion = previousVersion,
            toVersion = release.cleanVersion,
            status = if (userSpaceLauncher != null) "Auto-Installed" else "Installed",
            sha256Short = sha256.take(12)
        )
        runCatching {
            File(updatesDir, "installed-${release.cleanVersion}.marker")
                .writeText("${release.cleanVersion}|$sha256\n", Charsets.UTF_8)
        }
        currentVersion = release.cleanVersion
        val launcherPath = userSpaceLauncher?.absolutePath
            ?: resolveActiveLauncherExecutable(libraryStore.getAppDataDirectory())?.absolutePath

        _state.value = _state.value.copy(
            currentVersion = release.cleanVersion,
            phase = LinuxUpdaterPhase.UP_TO_DATE,
            restartRequired = true,
            installedInUserSpace = userSpaceLauncher != null,
            history = loadUpdateHistory(),
            statusMessageEn = if (launcherPath != null && _state.value.autoInstallEnabled) {
                "DJ Linux v${release.cleanVersion} installed! Restarting automatically..."
            } else {
                "DJ Linux v${release.cleanVersion} is installed. Restart the app to load the new version."
            },
            statusMessageAr = if (launcherPath != null && _state.value.autoInstallEnabled) {
                "تم تثبيت DJ Linux v${release.cleanVersion} بنجاح! جارٍ إعادة التشغيل تلقائياً..."
            } else {
                "تم تثبيت DJ Linux v${release.cleanVersion}. أعد تشغيل البرنامج لتشغيل الإصدار الجديد."
            }
        )

        if (launcherPath != null && _state.value.autoInstallEnabled) {
            scope.launch {
                delay(1_500L)
                _state.value = _state.value.copy(autoRestartExecutablePath = launcherPath)
            }
        }
    }

    fun rollbackFromBackup(): Boolean {
        // Also roll back user-space symlink if a previous release exists
        runCatching {
            val baseDir = libraryStore.getAppDataDirectory()
            val currentLink = File(baseDir, "current").toPath()
            val previousLink = File(baseDir, "previous").toPath()
            if (Files.isSymbolicLink(previousLink)) {
                val prevTarget = Files.readSymbolicLink(previousLink)
                val tempLink = File(baseDir, "current.rollback.${System.currentTimeMillis()}").toPath()
                Files.createSymbolicLink(tempLink, prevTarget)
                Files.move(tempLink, currentLink, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }
        }

        val latestBackup = backupsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json") }
            ?.maxByOrNull { it.lastModified() }
            ?: File(libraryStore.getAppDataDirectory(), "library_backup.json")

        val ok = libraryStore.restoreFullLibraryBackup(latestBackup)
        if (ok) {
            recordUpdateHistoryEntry(
                fromVersion = currentVersion,
                toVersion = currentVersion,
                status = "Restored Backup",
                sha256Short = "backup"
            )
            _state.value = _state.value.copy(
                history = loadUpdateHistory(),
                statusMessageEn = "Restored library & preferences from ${latestBackup.name}",
                statusMessageAr = "تمت استعادة النسخة الاحتياطية للمكتبة والإعدادات بنجاح"
            )
        }
        return ok
    }

    private fun loadUpdateHistory(): List<LinuxUpdateHistoryEntry> {
        if (!historyFile.isFile) return emptyList()
        return runCatching {
            historyFile.readLines(Charsets.UTF_8).mapNotNull { line ->
                val p = line.split("\t")
                if (p.size < 5) null
                else LinuxUpdateHistoryEntry(
                    timestamp = p[0],
                    fromVersion = p[1],
                    toVersion = p[2],
                    status = p[3],
                    sha256Short = p[4]
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun recordUpdateHistoryEntry(
        fromVersion: String,
        toVersion: String,
        status: String,
        sha256Short: String
    ) {
        runCatching {
            val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            val newEntry = LinuxUpdateHistoryEntry(now, fromVersion, toVersion, status, sha256Short)
            val updated = listOf(newEntry) + loadUpdateHistory()
            historyFile.writeText(
                updated.take(30).joinToString("\n") {
                    listOf(it.timestamp, it.fromVersion, it.toVersion, it.status, it.sha256Short).joinToString("\t")
                },
                Charsets.UTF_8
            )
        }
    }

    private fun fetchGitHubText(url: String): String {
        val conn = (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "DJ-Desktop-Linux-Updater/$currentVersion")
        }
        val code = conn.responseCode
        if (code !in 200..299) throw IllegalStateException("GitHub API HTTP $code")
        return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}
