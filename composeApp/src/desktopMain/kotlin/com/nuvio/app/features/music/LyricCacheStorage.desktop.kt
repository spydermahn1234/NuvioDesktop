package com.nuvio.app.features.music

import com.nuvio.app.core.storage.DesktopStorage

internal actual object LyricCacheStorage {
    // fork:small-writes - 8 MB, and a song puts five answers in it within half a minute: they are written together.
    private val store = DesktopStorage.store("nuvio_music_lyric_cache", flushDelayMs = 60_000L)

    actual fun keys(): Set<String> = store.keys()

    actual fun get(key: String): String? = store.getString(key)

    actual fun put(key: String, value: String?) {
        store.putString(key, value)
    }
}
