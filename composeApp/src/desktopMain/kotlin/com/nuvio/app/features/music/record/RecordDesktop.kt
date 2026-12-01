// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.music.MusicPlayback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * fork:side-a-side-b - loads and keeps the settings (store `nuvio_record_play`, key `settings`), and plays the needle
 * sounds ([RecordCueRules]) while a record plays and Crackle is on. Started in Main.kt.
 */
object RecordDesktop {
    fun start() {
        // Off the UI thread: a store's first open can block for seconds on this PC (see DesktopStorage.preload).
        Thread({
            val store = DesktopStorage.store("nuvio_record_play")
            RecordSettingsRepository.load(store.getString("settings"))
            RecordSettingsRepository.persist = { store.putString("settings", it) }
        }, "record-settings").apply { isDaemon = true }.start()
        watchCues()
    }

    private fun watchCues() {
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            // Read on the main thread, as PhoneRemote does: the music player is created on first use.
            val playerState = withContext(Dispatchers.Main) { MusicPlayback.player.state }
            var last: RecordPlayState? = null
            playerState.map { it.record }.distinctUntilChanged().collect { record ->
                val cue = RecordCueRules.cueFor(last, record)
                last = record
                if (cue != null && RecordSettingsRepository.state.value.crackle) {
                    RecordSounds.play(cue, playerState.value.volume / 100.0)
                }
            }
        }
    }
}
