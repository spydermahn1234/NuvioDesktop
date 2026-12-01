// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import com.nuvio.app.core.storage.DesktopStorage

/** fork:side-a-side-b - loads and keeps the settings (store `nuvio_record_play`, key `settings`). Started in Main.kt. */
object RecordDesktop {
    fun start() {
        // Off the UI thread: a store's first open can block for seconds on this PC (see DesktopStorage.preload).
        Thread({
            val store = DesktopStorage.store("nuvio_record_play")
            RecordSettingsRepository.load(store.getString("settings"))
            RecordSettingsRepository.persist = { store.putString("settings", it) }
        }, "record-settings").apply { isDaemon = true }.start()
    }
}
