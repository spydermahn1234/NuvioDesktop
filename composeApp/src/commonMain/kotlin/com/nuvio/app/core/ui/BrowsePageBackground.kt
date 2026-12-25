package com.nuvio.app.core.ui

/**
 * How the app's pages paint their background (Settings > Layout > Page background): the browsing
 * pages (Home, Discover, Library, Search, Catalogs, Collections) when Adaptive/TV ambient background
 * is not active, and Settings, Live TV, Music, the calendar and the YouTube tab always.
 */
enum class BrowsePageBackgroundMode {
    /** Plain theme background colour. */
    MatchBackground,

    /** The night-tinted wash and soft accent glows Settings was designed on. The default. */
    SettingsSky,

    /** Tinted gradient following the theme's accent, accent gradient end, and gradient direction. */
    AccentGradient,
    ;

    companion object {
        val Default: BrowsePageBackgroundMode = SettingsSky

        fun fromStorageOrDefault(value: String?): BrowsePageBackgroundMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: Default
    }
}
