// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import com.nuvio.app.core.storage.DesktopStorage

/** fork:era-ident - loads and keeps the settings (store `nuvio_era_ident`, key `settings`). Started in Main.kt. */
object EraIdentDesktop {
    fun start() {
        // Off the UI thread: a store's first open can block for seconds on this PC (see DesktopStorage.preload).
        Thread({
            val store = DesktopStorage.store("nuvio_era_ident")
            EraIdentSettingsRepository.load(store.getString("settings"))
            EraIdentSettingsRepository.persist = { store.putString("settings", it) }
        }, "era-ident-settings").apply { isDaemon = true }.start()
    }
}
