package com.djdesktop.linux

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

/**
 * Installs a verified Debian payload inside the current user's home directory.
 *
 * dpkg-deb --extract only unpacks the files; it does not run package maintainer
 * scripts and does not write to /opt, /usr, or the system package database.
 */
object LinuxUserSpaceInstaller {
    data class InstallResult(
        val launcher: File,
        val userLauncher: File,
        val desktopEntry: File,
        val versionDirectory: File
    )

    fun installDebPackage(
        packageFile: File,
        version: String,
        homeDirectory: File = File(System.getProperty("user.home"))
    ): InstallResult {
        require(packageFile.isFile && packageFile.extension.equals("deb", ignoreCase = true)) {
            "The update file is not a Debian package."
        }
        require(version.matches(Regex("[0-9]+(\\.[0-9]+)*"))) {
            "The Linux release version is invalid."
        }
        require(homeDirectory.isDirectory && homeDirectory.canWrite()) {
            "The current user home directory is not writable."
        }

        val versionsRoot = File(homeDirectory, ".local/share/dj-desktop-studio/versions")
        if (!versionsRoot.exists() && !versionsRoot.mkdirs()) {
            throw IllegalStateException("Could not create the user-local versions directory.")
        }
        val staging = File(versionsRoot, ".installing-$version")
        val destination = File(versionsRoot, version)
        staging.deleteRecursively()
        if (!staging.mkdirs()) {
            throw IllegalStateException("Could not create a temporary user-local install directory.")
        }

        val extractLog = File(versionsRoot, "extract-$version.log")
        val process = try {
            ProcessBuilder(
                "dpkg-deb", "--extract", packageFile.absolutePath, staging.absolutePath
            ).redirectErrorStream(true).redirectOutput(extractLog).start()
        } catch (error: Exception) {
            staging.deleteRecursively()
            throw IllegalStateException("dpkg-deb is unavailable: ${error.message}", error)
        }

        val finished = process.waitFor(120, TimeUnit.SECONDS)
        if (!finished) {
            process.destroy()
            if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroyForcibly()
            staging.deleteRecursively()
            throw IllegalStateException("Extracting the update timed out. See ${extractLog.absolutePath}.")
        }
        if (process.exitValue() != 0) {
            val details = runCatching { extractLog.readText(Charsets.UTF_8).takeLast(1200) }.getOrDefault("")
            staging.deleteRecursively()
            throw IllegalStateException("Could not unpack the Debian update. $details")
        }

        val extractedLauncher = findPackagedLauncher(staging)
        val launcherRelativePath = staging.toPath().relativize(extractedLauncher.toPath()).toString()
        val desktopRelativePath = findPackagedDesktopEntry(staging)?.let {
            staging.toPath().relativize(it.toPath()).toString()
        }

        if (destination.exists() && !destination.deleteRecursively()) {
            staging.deleteRecursively()
            throw IllegalStateException("Could not replace the existing user-local version directory.")
        }
        try {
            Files.move(staging.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Exception) {
            Files.move(staging.toPath(), destination.toPath())
        }

        val installedLauncher = File(destination, launcherRelativePath)
        if (!installedLauncher.isFile) {
            throw IllegalStateException("The extracted DJ launcher could not be found.")
        }
        if (!installedLauncher.canExecute()) installedLauncher.setExecutable(true, false)

        val userBin = File(homeDirectory, ".local/bin")
        val userApplications = File(homeDirectory, ".local/share/applications")
        if (!userBin.exists() && !userBin.mkdirs()) {
            throw IllegalStateException("Could not create ~/.local/bin.")
        }
        if (!userApplications.exists() && !userApplications.mkdirs()) {
            throw IllegalStateException("Could not create the user's applications directory.")
        }

        val userLauncher = File(userBin, "dj-desktop-android-port")
        writeAtomically(userLauncher, launcherScript(installedLauncher), executable = true)

        val desktopEntry = File(userApplications, "dj-desktop-android-port.desktop")
        val packagedDesktop = desktopRelativePath?.let { File(destination, it) }
        val desktopText = if (packagedDesktop?.isFile == true) {
            rewriteDesktopEntry(
                packagedDesktop.readText(Charsets.UTF_8),
                userLauncher,
                destination
            )
        } else {
            defaultDesktopEntry(userLauncher)
        }
        writeAtomically(desktopEntry, desktopText, executable = false)

        // Refresh menu metadata when the utility is present; it is optional.
        runCatching {
            ProcessBuilder("update-desktop-database", userApplications.absolutePath)
                .redirectErrorStream(true)
                .start()
                .waitFor(5, TimeUnit.SECONDS)
        }

        return InstallResult(
            launcher = installedLauncher,
            userLauncher = userLauncher,
            desktopEntry = desktopEntry,
            versionDirectory = destination
        )
    }

    internal fun launcherScript(launcher: File): String =
        "#!/bin/sh\nexec ${shellQuote(launcher.absolutePath)} \"\$@\"\n"

    internal fun rewriteDesktopEntry(
        source: String,
        userLauncher: File,
        extractedVersionRoot: File
    ): String {
        val lines = source.lineSequence().map { line ->
            when {
                line.startsWith("Exec=") -> "Exec=${desktopQuote(userLauncher.absolutePath)}"
                line.startsWith("TryExec=") -> "TryExec=${userLauncher.absolutePath}"
                line.startsWith("Path=") -> {
                    val original = line.removePrefix("Path=").trim()
                    "Path=${mapExtractedAbsolutePath(original, extractedVersionRoot)}"
                }
                line.startsWith("Icon=") -> {
                    val original = line.removePrefix("Icon=").trim()
                    "Icon=${mapExtractedAbsolutePath(original, extractedVersionRoot)}"
                }
                else -> line
            }
        }.toList()
        return lines.joinToString("\n").trimEnd() + "\n"
    }

    private fun mapExtractedAbsolutePath(value: String, extractedVersionRoot: File): String {
        if (!value.startsWith("/")) return value
        val mapped = File(extractedVersionRoot, value.removePrefix("/"))
        return if (mapped.exists()) mapped.absolutePath else value
    }

    private fun defaultDesktopEntry(userLauncher: File): String = """
        [Desktop Entry]
        Version=1.0
        Type=Application
        Name=DJ Studio
        Comment=DJ Desktop Studio
        Exec=${desktopQuote(userLauncher.absolutePath)}
        TryExec=${userLauncher.absolutePath}
        Icon=audio-x-generic
        Terminal=false
        Categories=AudioVideo;Audio;Player;
        StartupNotify=true
    """.trimIndent() + "\n"

    private fun findPackagedLauncher(root: File): File {
        val opt = File(root, "opt")
        if (!opt.isDirectory) throw IllegalStateException("The Debian package has no /opt application directory.")
        val candidates = opt.walkTopDown().filter { file ->
            file.isFile && file.parentFile?.name == "bin" &&
                file.name !in setOf("java", "keytool", "jpackage")
        }.toList()
        return candidates.firstOrNull { it.name.equals("dj-desktop-android-port", ignoreCase = true) }
            ?: candidates.firstOrNull()
            ?: throw IllegalStateException("The Debian package does not contain an executable DJ application launcher.")
    }

    private fun findPackagedDesktopEntry(root: File): File? {
        val applications = File(root, "usr/share/applications")
        if (!applications.isDirectory) return null
        return applications.walkTopDown().firstOrNull { file ->
            file.isFile && file.extension.equals("desktop", ignoreCase = true) &&
                runCatching { file.readText(Charsets.UTF_8).contains("dj-desktop-android-port", ignoreCase = true) }
                    .getOrDefault(false)
        }
    }

    private fun writeAtomically(target: File, contents: String, executable: Boolean) {
        val temp = File(target.parentFile, ".${target.name}.tmp")
        temp.writeText(contents, Charsets.UTF_8)
        if (executable) temp.setExecutable(true, false)
        try {
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: Exception) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        if (executable && !target.canExecute()) target.setExecutable(true, false)
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"

    private fun desktopQuote(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
