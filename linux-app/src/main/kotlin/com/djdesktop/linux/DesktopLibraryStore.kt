package com.djdesktop.linux

import java.util.prefs.Preferences

object DesktopLibraryStore {
    private val preferences = Preferences.userRoot().node("com/djdesktop/linux")
    private const val LIBRARY_KEY = "library_paths"
    private const val FAVOURITES_KEY = "favourite_paths"

    fun loadLibrary(): List<DesktopTrack> {
        val paths = preferences.get(LIBRARY_KEY, "")
            .split('\n')
            .filter(String::isNotBlank)
        return paths.mapNotNull { path ->
            runCatching { DesktopLibrary.fromFile(java.io.File(path)) }.getOrNull()
        }
    }

    fun saveLibrary(tracks: List<DesktopTrack>) {
        val paths = tracks.filterNot { it.isRemote }.map { it.location }.distinct()
        preferences.put(LIBRARY_KEY, paths.joinToString("\n").take(7000))
    }

    fun loadFavourites(): Set<String> =
        preferences.get(FAVOURITES_KEY, "").split('\n').filter(String::isNotBlank).toSet()

    fun saveFavourites(paths: Set<String>) {
        preferences.put(FAVOURITES_KEY, paths.joinToString("\n").take(7000))
    }
}
