// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.curator.CuratorDisk
import java.nio.file.Files
import java.util.Properties

internal actual object MorningStorage : CuratorDisk {
    private const val NAME = "nuvio_morning_after"
    private val store = DesktopStorage.store(NAME)
    private fun key(profile: Int, key: String) = "p${profile}_$key"

    actual override fun load(profile: Int, key: String): String? = store.getString(key(profile, key))

    actual override fun save(profile: Int, key: String, value: String?) {
        store.putString(key(profile, key), value)
    }

    /** The store reports no failure, so the file is read back. */
    actual override fun saveNow(profile: Int, key: String, value: String): Boolean {
        store.putString(key(profile, key), value)
        store.flush()
        return Properties().also { file -> Files.newInputStream(DesktopStorage.storeFile(NAME)).use(file::load) }.getProperty(key(profile, key)) == value
    }
}
