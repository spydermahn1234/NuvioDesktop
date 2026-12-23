package com.nuvio.app.features.settings

import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.fanartUrl

/** The pure part of Settings in the fan-art look; tested in FanartSettingsRulesTest. */
internal object FanartSettingsRules {
    /** The page a page's own rows are drawn on is this much larger than the 1920 one: their sizes were made for a desk. */
    const val PAGE_SCALE = 1.5f

    /** Where Left ([by] -1) or Right (1) goes from choice [at] of [count]; null when it stays. The ends are ends: a choice does not wrap. */
    fun step(at: Int, by: Int, count: Int): Int? = (at + by).takeIf { count > 0 && it in 0 until count && at >= 0 }

    /** A slider's next value: whole steps, never past its ends. */
    fun slide(value: Int, by: Int, step: Int, range: IntRange): Int = (value + by * step.coerceAtLeast(1)).coerceIn(range.first, range.last)

    /** Where a click at [share] of a slider's line lands. */
    fun slideTo(share: Float, step: Int, range: IntRange): Int {
        val by = step.coerceAtLeast(1)
        val steps = Math.round((range.last - range.first) * share.coerceIn(0f, 1f) / by)
        return (range.first + steps * by).coerceIn(range.first, range.last)
    }

    /** How far along [range] [value] is. */
    fun share(value: Int, range: IntRange): Float =
        if (range.last <= range.first) 0f else ((value - range.first).toFloat() / (range.last - range.first)).coerceIn(0f, 1f)

    /** The size of a setting's name, at rest and in focus: a long one is set smaller rather than cut. */
    fun nameSize(name: String): Pair<Int, Int> = when {
        name.length <= 30 -> 44 to 62
        name.length <= 44 -> 42 to 52
        else -> 38 to 42
    }

    /** What the first letter [ch] typed in a list of choices goes to, after the one in focus. */
    fun jump(labels: List<String>, at: Int, ch: Char): Int? =
        (1..labels.size).map { (at + it) % labels.size }.firstOrNull { labels[it].trimStart().startsWith(ch, ignoreCase = true) }

    /** The settings that hold every word of [query]: a name that starts with it first, then one that holds it, then the rest. */
    fun find(entries: List<SettingsSearchEntry>, query: String): List<SettingsSearchEntry> {
        val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val whole = words.joinToString(" ")
        return entries.filter { entry -> words.all { it in entry.searchableText } }
            .sortedBy { entry ->
                val name = entry.title.lowercase()
                when {
                    name.startsWith(whole) -> 0
                    " $name".contains(" $whole") -> 1
                    words.all { it in name } -> 2
                    else -> 3
                }
            }
            .distinctBy { it.title to it.page }
            .take(FOUND)
    }

    private const val FOUND = 40

    /** Pictures for the pages: different titles, each page its own while there are enough. */
    fun pictures(sections: List<HomeCatalogSection>): List<ShelfCard.Meta> =
        sections.asSequence().flatMap { it.items.asSequence().take(6) }.map { ShelfCard.Meta(it) }
            .filter { it.fanartUrl() != null }.distinctBy { it.item.id }.take(48).toList()

    fun pictureFor(page: SettingsPage, pictures: List<ShelfCard.Meta>): ShelfCard.Meta? =
        pictures.getOrNull(FanartRules.wrap(page.ordinal * 5, pictures.size))

    /** One line on what a page is about, under the list. */
    fun about(page: SettingsPage): String = when (page) {
        SettingsPage.Addons -> "Where titles and sources come from"
        SettingsPage.Integrations -> "TMDB, Trakt, debrid, artwork and the lights"
        SettingsPage.Streams -> "Which source plays, and what is left out"
        SettingsPage.Usenet -> "Your Usenet provider and indexers"
        SettingsPage.MediaServers -> "Plex, Jellyfin, Emby and Silo"
        SettingsPage.LocalLibrary -> "Films and series on this PC"
        SettingsPage.AutoDownloads -> "What is kept, and where"
        SettingsPage.Homescreen -> "The look, the rows and the pictures"
        SettingsPage.Appearance -> "Size, language, the bar and the posters"
        SettingsPage.Discover -> "The rows made for you"
        SettingsPage.Collections -> "Your own rows and folders"
        SettingsPage.Playback -> "Picture, sound and subtitles"
        SettingsPage.Player -> "What the controls do, and what comes next"
        SettingsPage.Preshow -> "Trailers, The Auditorium, Intermission and the companion"
        SettingsPage.RandomPlay -> "What the seven ways to choose may pick from"
        SettingsPage.Keys -> "Every key, typed once"
        SettingsPage.KeyboardShortcuts -> "Every key, the pad and the phone"
        SettingsPage.VoiceControl -> "Talk to Nuvio"
        SettingsPage.Screensaver -> "What shows when nobody presses a key"
        SettingsPage.Iptv -> "Playlists, the guide, reminders and scores"
        SettingsPage.Music -> "The library, lyrics, records and your year"
        SettingsPage.Games -> "Your game library"
        SettingsPage.Account -> "Profiles and sync"
        SettingsPage.WatchParty -> "Watch together, each at home"
        SettingsPage.Advanced -> "Cache, logs and tests"
        SettingsPage.LicensesAttributions -> "What Nuvio is made with"
        else -> ""
    }
}
