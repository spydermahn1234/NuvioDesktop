package com.nuvio.app.features.music.library

import com.nuvio.app.core.storage.DesktopStorage

internal actual object MusicLibraryStorage {
    private const val PLAYS = "nuvio_music_plays"
    private val store = DesktopStorage.store("nuvio_music_library")
    private val plays = DesktopStorage.store(PLAYS)
    private val tail = DesktopStorage.store("nuvio_music_play_tail")

    actual fun loadLibrary(profileId: Int): String? = store.getString("library_$profileId")

    actual fun saveLibrary(profileId: Int, payload: String) {
        store.putString("library_$profileId", payload)
    }

    actual fun loadSettings(): String? = store.getString("settings")

    actual fun saveSettings(payload: String) {
        store.putString("settings", payload)
    }

    actual fun loadLadders(profileId: Int): String? = store.getString("ladders_$profileId")

    actual fun saveLadders(profileId: Int, payload: String) {
        store.putString("ladders_$profileId", payload)
    }

    actual fun loadWhereNext(profileId: Int): String? = store.getString("wherenext_$profileId")

    actual fun saveWhereNext(profileId: Int, payload: String) {
        store.putString("wherenext_$profileId", payload)
    }

    actual fun loadSearchHistory(profileId: Int): String? = store.getString("search_history_$profileId")

    actual fun saveSearchHistory(profileId: Int, payload: String) {
        store.putString("search_history_$profileId", payload)
    }

    actual fun loadPlayerVolume(): Int? = store.getString("player_volume")?.toIntOrNull()?.coerceIn(0, 100)

    actual fun savePlayerVolume(volume: Int) {
        store.putString("player_volume", volume.coerceIn(0, 100).toString())
    }

    actual fun loadNebulaLookups(profileId: Int): String? = store.getString("nebula_lookups_$profileId")

    actual fun saveNebulaLookups(profileId: Int, payload: String) {
        store.putString("nebula_lookups_$profileId", payload)
    }

    actual fun loadNebulaAvailability(profileId: Int): String? = store.getString("nebula_availability_$profileId")

    actual fun saveNebulaAvailability(profileId: Int, payload: String) {
        store.putString("nebula_availability_$profileId", payload)
    }

    actual fun loadPlaylists(profileId: Int): String? = store.getString("playlists_$profileId")

    actual fun savePlaylists(profileId: Int, payload: String) {
        store.putString("playlists_$profileId", payload)
    }

    /**
     * fork:small-writes - a year of plays is about 17 MB. In the same file as the settings, every setting and every song wrote all of
     * it again. A log from before is moved: it leaves the old file only once it is on the disk in the new one.
     */
    actual fun loadPlayLog(profileId: Int): String? {
        val key = "play_log_$profileId"
        plays.getString(key)?.let { return it }
        val before = store.getString(key) ?: return null
        plays.putString(key, before)
        plays.flush()
        val there = runCatching { java.nio.file.Files.size(DesktopStorage.storeFile(PLAYS)) }.getOrDefault(0L)
        if (there >= before.length) store.remove(key)
        return before
    }

    actual fun savePlayLog(profileId: Int, payload: String) {
        plays.putString("play_log_$profileId", payload)
    }

    actual fun loadPlayTail(profileId: Int): String? = tail.getString("play_tail_$profileId")

    actual fun savePlayTail(profileId: Int, payload: String) {
        tail.putString("play_tail_$profileId", payload)
    }
}
