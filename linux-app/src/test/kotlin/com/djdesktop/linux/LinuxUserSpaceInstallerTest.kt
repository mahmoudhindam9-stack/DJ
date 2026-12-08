package com.djdesktop.linux

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LinuxUserSpaceInstallerTest {

    @Test
    fun launcherWrapperStartsUserLocalBinaryAndForwardsArguments() {
        val launcher = File("/home/test user/.local/share/dj-desktop-studio/versions/4.1.2.40/opt/dj-desktop-android-port/bin/dj-desktop-android-port")
        val script = LinuxUserSpaceInstaller.launcherScript(launcher)

        assertTrue(script.startsWith("#!/bin/sh"))
        assertTrue(script.contains("'\u002fhome\u002ftest user\u002f.local\u002fshare\u002fdj-desktop-studio\u002fversions\u002f4.1.2.40\u002fopt\u002fdj-desktop-android-port\u002fbin\u002fdj-desktop-android-port'"))
        assertTrue(script.contains("\"\$@\""))
    }

    @Test
    fun desktopEntryRedirectsExecTryExecAndPackagedAbsoluteResources() {
        val desktop = """
            [Desktop Entry]
            Exec=/opt/dj-desktop-android-port/bin/dj-desktop-android-port
            TryExec=/opt/dj-desktop-android-port/bin/dj-desktop-android-port
            Path=/opt/dj-desktop-android-port/lib
            Icon=/opt/dj-desktop-android-port/lib/dj.png
        """.trimIndent()
        val launcher = File("/home/test/.local/bin/dj-desktop-android-port")
        val root = Files.createTempDirectory("dj-user-local-test").toFile()
        try {
            File(root, "opt/dj-desktop-android-port/lib").mkdirs()
            File(root, "opt/dj-desktop-android-port/lib/dj.png").writeText("icon")
            val rewritten = LinuxUserSpaceInstaller.rewriteDesktopEntry(desktop, launcher, root)

            assertTrue(rewritten.contains("Exec=\"/home/test/.local/bin/dj-desktop-android-port\""))
            assertTrue(rewritten.contains("TryExec=/home/test/.local/bin/dj-desktop-android-port"))
            assertTrue(rewritten.contains("Path=${File(root, "opt/dj-desktop-android-port/lib").absolutePath}"))
            assertTrue(rewritten.contains("Icon=${File(root, "opt/dj-desktop-android-port/lib/dj.png").absolutePath}"))
        } finally {
            root.deleteRecursively()
        }
    }
}
