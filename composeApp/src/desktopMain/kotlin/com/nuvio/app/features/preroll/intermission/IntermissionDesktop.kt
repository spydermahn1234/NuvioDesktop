// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import com.nuvio.app.core.storage.DesktopStorage

/** fork:intermission - loads and keeps the settings (store `nuvio_intermission`, key `settings`). Started in Main.kt. */
object IntermissionDesktop {
    fun start() {
        // Off the UI thread: a store's first open can block for seconds on this PC (see DesktopStorage.preload).
        Thread({
            val store = DesktopStorage.store("nuvio_intermission")
            IntermissionSettingsRepository.load(store.getString("settings"))
            IntermissionSettingsRepository.persist = { store.putString("settings", it) }
        }, "intermission-settings").apply { isDaemon = true }.start()
    }
}
