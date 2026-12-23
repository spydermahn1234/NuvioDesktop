// FORK (Spyder): "You know this face", not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.seenpeople

import com.nuvio.app.core.storage.DesktopStorage

/** fork:seen-people - loads and keeps the settings (store `nuvio_seen_people`, key `settings`). Started in Main.kt. */
object SeenPeopleDesktop {
    fun start() {
        // Off the UI thread: a store's first open can block for seconds on this PC (see DesktopStorage.preload).
        Thread({
            val store = DesktopStorage.store("nuvio_seen_people")
            SeenPeopleSettingsRepository.load(store.getString("settings"))
            SeenPeopleSettingsRepository.persist = { store.putString("settings", it) }
        }, "seen-people-settings").apply { isDaemon = true }.start()
    }
}
