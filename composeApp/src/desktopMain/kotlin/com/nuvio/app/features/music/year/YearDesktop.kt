package com.nuvio.app.features.music.year
// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.core.storage.DesktopStorage
import java.util.TimeZone

/** fork:your-year - the desktop side of Your Year in Nuvio: the clock and the `nuvio_year` store. Started in Main.kt. */
object YearDesktop {
    fun start() {
        // The year is read in this PC's time zone (summer time included).
        YearClocks.local = YearClock { TimeZone.getDefault().getOffset(it).toLong() }
        // Off the UI thread: a store's first open can block for seconds on this PC (see DesktopStorage.preload).
        Thread({
            val store = DesktopStorage.store("nuvio_year")
            YearSettingsRepository.load(store.getString("settings"))
            YearSettingsRepository.persist = { store.putString("settings", it) }
            YearStore.read = { store.getString(it) }
            YearStore.write = { key, value -> store.putString(key, value) }
        }, "year-settings").apply { isDaemon = true }.start()
    }
}
