package com.djdesktop.linux

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopLibraryTest {
    @Test
    fun scanFilesKeepsSupportedAudioFilesAndSkipsOtherExtensions() {
        val directory = Files.createTempDirectory("dj-linux-library-test").toFile()
        try {
            val mp3 = directory.resolve("Artist - Song.mp3").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            directory.resolve("notes.txt").writeText("not audio")
            val tracks = DesktopLibrary.scanFiles(listOf(mp3, directory.resolve("notes.txt")))
            assertEquals(1, tracks.size)
            assertEquals("Song", tracks.single().title)
            assertEquals("Artist", tracks.single().artist)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun scanFolderDoesNotEnterHiddenDirectories() {
        val directory = Files.createTempDirectory("dj-linux-hidden-test").toFile()
        try {
            directory.resolve("visible.mp3").writeBytes(byteArrayOf(1))
            directory.resolve(".private").mkdirs()
            directory.resolve(".private/hidden.mp3").writeBytes(byteArrayOf(1))
            val tracks = DesktopLibrary.scanFolder(directory)
            assertEquals(1, tracks.size)
            assertTrue(tracks.single().title.contains("visible"))
        } finally {
            directory.deleteRecursively()
        }
    }
}
