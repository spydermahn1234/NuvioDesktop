package com.nuvio.app.features.home.shelves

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
