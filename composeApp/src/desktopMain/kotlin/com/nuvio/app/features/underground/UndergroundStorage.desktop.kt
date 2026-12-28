// FORK UI (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey

internal actual object UndergroundStorage {
    private val store = DesktopStorage.store("nuvio_underground")

    actual fun getString(key: String, profile: Int): String? = store.getString(ProfileScopedKey.of(key, profile))

    actual fun putString(key: String, value: String, profile: Int) {
        store.putString(ProfileScopedKey.of(key, profile), value)
    }
}
