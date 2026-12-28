package com.nuvio.app.features.music.library

import com.nuvio.app.core.storage.DesktopStorage
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:small-writes - a play log from before leaves the settings' file only once it is on the disk in its own. */
class PlayLogMoveTest {
    private val profile = 987_654
    private val old = DesktopStorage.store("nuvio_music_library")
    private val new = DesktopStorage.store("nuvio_music_plays")

    @AfterTest
    fun away() {
        old.remove("play_log_$profile"); new.remove("play_log_$profile"); old.flush(); new.flush()
    }

    @Test
    fun aLogFromBeforeIsMovedWholeAndOnce() {
        assertNull(MusicLibraryStorage.loadPlayLog(profile))
        val log = "[" + (1..2_000).joinToString(",") { """{"atMs":$it,"videoId":"v$it","title":"Björk – Jóga = ü"}""" } + "]"
        old.putString("play_log_$profile", log)
        old.flush()
        assertEquals(log, MusicLibraryStorage.loadPlayLog(profile))
        assertFalse(old.contains("play_log_$profile"))
        val file = DesktopStorage.storeFile("nuvio_music_plays")
        val read = java.util.Properties().apply { Files.newInputStream(file).use(::load) }
        assertEquals(log, read.getProperty("play_log_$profile"), "it is on the disk")
        assertEquals(log, MusicLibraryStorage.loadPlayLog(profile))
        assertTrue(new.contains("play_log_$profile"))
    }
}
