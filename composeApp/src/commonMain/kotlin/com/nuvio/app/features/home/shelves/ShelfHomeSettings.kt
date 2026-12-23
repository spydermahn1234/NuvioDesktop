package com.nuvio.app.features.home.shelves

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * fork:shelf-home - the Kodi-style home's settings, per profile (store `nuvio_shelf_home`).
 * Kept out of HomeCatalogSettings on purpose: that payload is upstream's and is synced, so the
 * fork's switch lives in its own store and upstream's home never sees it. Plan in
 * design-notes/home-shelves.md.
 */

internal expect object ShelfHomeStorage {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
}

data class ShelfHomeSettings(
    /** fork:fanart-look - on for good (Nick, Dec 23): the home of before and its switches are gone from Settings. */
    val enabled: Boolean = true,
    val homeLook: Boolean = true,
)

object ShelfHomeSettingsRepository {
    private val _state = MutableStateFlow(ShelfHomeSettings())
    val state: StateFlow<ShelfHomeSettings> = _state.asStateFlow()

    /** Nothing is read any more: an old "off" in the store must not bring a removed look back. */
    fun ensureLoaded() = Unit

    /** Re-read after a profile switch (the store is profile-scoped). */
    fun reload() = Unit
}
