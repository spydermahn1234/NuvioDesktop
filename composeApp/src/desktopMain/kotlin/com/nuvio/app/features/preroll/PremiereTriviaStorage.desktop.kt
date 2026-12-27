// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll

import com.nuvio.app.core.storage.DesktopStorage

internal actual object PremiereTriviaStorage {
    private const val KEY = "premiere_trivia"
    private val store = DesktopStorage.store("nuvio_premiere_trivia")

    actual fun load(): String? = store.getString(KEY)

    actual fun save(json: String?) {
        store.putString(KEY, json)
    }
}
