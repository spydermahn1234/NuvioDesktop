package com.nuvio.app.features.home.fanart

import com.nuvio.app.features.playlist.isPlaylistPreview
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.shelves.Shelf
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfFrameRules
import com.nuvio.app.features.home.shelves.ShelfHomeModel
import com.nuvio.app.features.home.shelves.ShelfHomeRules
import com.nuvio.app.features.home.shelves.ShelfLiveRules
import com.nuvio.app.features.home.shelves.ShelfSource
import com.nuvio.app.features.home.shelves.ShelfTabKind
import com.nuvio.app.features.home.shelves.ShelfTime
import com.nuvio.app.features.navbar.NavBarEntry
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow

/** What the two title lists hold. */
enum class FanartKind(val title: String) { Films("Films"), Series("Series") }

/** One word of the Home line. [entry] is the part of the app it opens; null: it stays on this screen, or is Settings. */
enum class FanartWord(val label: String, val entry: NavBarEntry? = null, val kind: FanartKind? = null) {
    Films("Films", kind = FanartKind.Films),
    Series("Series", kind = FanartKind.Series),
    LiveTv("Live TV", NavBarEntry.LiveTv),
    Tonight("What to watch", NavBarEntry.Tonight),
    Music("Music", NavBarEntry.Music),
    YouTube("YouTube", NavBarEntry.YouTube),
    Discover("Discover", NavBarEntry.Discover),
    Search("Search", NavBarEntry.Search),
    Settings("Settings"),
    /** Discover's own, never on the Home line: its browser, as a sentence whose words can be changed. */
    MakeYourOwn("Make your own"),
    /** fork:underground - Discover's own as well (features/underground). */
    Underground("The Underground"),
    /** Discover's own as well: the magazine (fork:curator). */
    Curator("The Curator"),
    /** On the Home line only while its switch is on, before Settings (fork:morning-after). */
    Morning("The Morning After"),
    /** Before all others while there is something to show: the first setup, or new features (fork:the-show). */
    Setup("Set up"),
    New("New"),
}

/** A place on the 1920 x 1080 design, in its units. */
data class FanartRect(val x: Float, val y: Float, val w: Float, val h: Float)

/** The pure part of the look; tested in FanartRulesTest. */
internal object FanartRules {
    /** The part of a line that has not been played, on every page: dim, so that the played part is the one seen. */
    const val LINE_REST = 0.4f

    /** A length in small type, the same on every page: "1 min", "45 mins", "2 h 5 mins". */
    fun minutes(m: Int): String {
        val left = m % 60
        val rest = if (left == 1) "1 min" else "$left mins"
        return if (m < 60) rest else if (left == 0) "${m / 60} h" else "${m / 60} h $rest"
    }

    /** Words of other lines, and those that are there only at times. */
    private val NOT_THERE = setOf(FanartWord.MakeYourOwn, FanartWord.Underground, FanartWord.Curator, FanartWord.Morning, FanartWord.Setup, FanartWord.New)
    const val LIBRARY_KEY = "fanart:library"
    private val seriesTypes = setOf("series", "tv", "show")
    private val filmForms = setOf("movie", "film")
    /** The rows of what was started and what is next: they stand before all others. */
    val LEAD = setOf<ShelfSource>(ShelfSource.ContinueWatching, ShelfSource.UpNext, ShelfSource.Upcoming, ShelfSource.Evening)

    fun settings(theme: String?, view: String?, brightness: String?, accent: String? = null): FanartSettings = FanartSettings(
        light = theme == "light",
        view = FanartView.entries.firstOrNull { it.name == view } ?: FanartView.List,
        brightness = brightness?.toIntOrNull()?.takeIf { it in FanartSettings.BRIGHTNESS } ?: FanartSettings.DEFAULT_BRIGHTNESS,
        accent = FanartAccentRules.code(accent) ?: FanartAccentRules.DEFAULT,
    )

    /** The Home line: Films, Series and Settings always; the rest while the navigation shows them. */
    fun words(entries: List<NavBarEntry>, morning: Boolean = false, first: FanartWord? = null): List<FanartWord> =
        listOfNotNull(first) + FanartWord.entries.filter { it !in NOT_THERE && (it.entry == null || it.entry in entries) }
            .flatMap { if (morning && it == FanartWord.Settings) listOf(FanartWord.Morning, it) else listOf(it) }

    /** Films or series; null when the card says neither (a folder, a live channel), which both lists may show. */
    fun kindOf(card: ShelfCard): FanartKind? = when (card) {
        is ShelfCard.Folder -> null
        is ShelfCard.Progress ->
            if (card.item.seasonNumber != null || card.item.parentMetaType.lowercase() in seriesTypes) FanartKind.Series else FanartKind.Films
        is ShelfCard.Meta -> {
            val type = card.item.type.lowercase()
            when {
                ShelfLiveRules.isLive(card) -> null
                type in filmForms -> FanartKind.Films
                type in seriesTypes -> FanartKind.Series
                // A mixed catalog ("anime"): one playable video is a film, a list of episodes is not.
                else -> if (card.item.defaultVideoId != null) FanartKind.Films else FanartKind.Series
            }
        }
    }

    /** [cards] of [kind]; folders and playlists stay in both lists, live channels in neither (they have the Live TV page). */
    fun cardsOf(kind: FanartKind, cards: List<ShelfCard>): List<ShelfCard> =
        cards.filter { it is ShelfCard.Folder || isPlaylist(it) || kindOf(it) == kind }

    /** One of the user's playlists: it opens its own window, and has no page of a title. */
    fun isPlaylist(card: ShelfCard): Boolean = card is ShelfCard.Meta && card.item.isPlaylistPreview()

    /** The user's saved titles as a row, or null when nothing is saved. */
    fun librarySection(items: List<MetaPreview>): HomeCatalogSection? =
        if (items.isEmpty()) null
        else HomeCatalogSection(key = LIBRARY_KEY, title = "Library", subtitle = "", addonName = "", items = items, inlineOnly = true)

    /**
     * The rows of a list: Home's rows in their order, with Library straight after the progress rows, then the pinned
     * collections' folders. A row with nothing of [kind] is left out ([cardsFor] gives any row's loaded cards), except
     * [keep], the row in focus: a folder that turns out to hold none must not throw the user to another row.
     */
    fun rows(model: ShelfHomeModel, kind: FanartKind, hasLibrary: Boolean, keep: String? = null, tab: String = ShelfHomeRules.HOME_TAB, cardsFor: (Shelf) -> List<ShelfCard>): List<Shelf> {
        val home = model.tab(tab)?.shelves.orEmpty()
        // Continue watching first (Nick, Dec 22), ahead of the evening's own row.
        val first = home.filter { it.source in LEAD }.sortedBy { if (it.source == ShelfSource.Evening) 1 else 0 }
        val library = if (hasLibrary) listOf(Shelf(LIBRARY_KEY, "Library", ShelfSource.Catalog(LIBRARY_KEY))) else emptyList()
        val rest = home.filterNot { it.source in LEAD }
        val folders = model.tabs.filter { it.kind == ShelfTabKind.Collection }.flatMap { it.shelves }
        return (first + library + rest + folders).distinctBy { it.key }.filter { it.key == keep || cardsOf(kind, cardsFor(it)).isNotEmpty() }
    }

    /** "2021", "2 h 11 mins" for a film; "S4 E1", "33 mins left" for something started. Missing facts are left out;
     * [released] and [runtime] (the title's full record) fill what the catalog did not say. */
    fun facts(card: ShelfCard?, released: String? = null, runtime: String? = null): List<String> = when (card) {
        null, is ShelfCard.Folder -> emptyList()
        is ShelfCard.Meta -> listOfNotNull(
            ShelfFrameRules.year(card) ?: ShelfFrameRules.year(released),
            (ShelfTime.runtimeMinutes(card.item.runtime) ?: ShelfTime.runtimeMinutes(runtime))?.let(::minutes),
        )
        is ShelfCard.Progress -> {
            val item = card.item
            val left = ShelfTime.minutesLeft(item.durationMs, item.resumePositionMs)
            listOfNotNull(
                if (item.seasonNumber != null && item.episodeNumber != null) "S${item.seasonNumber} E${item.episodeNumber}" else ShelfFrameRules.year(card),
                left?.let { if (item.resumePositionMs > 0L) "${minutes(it)} left" else minutes(it) },
            )
        }
    }

    /** Minutes from now to the end: what is left of something started, else the whole length. */
    fun minutesToEnd(card: ShelfCard?, runtime: String? = null): Int? = when (card) {
        null, is ShelfCard.Folder -> null
        is ShelfCard.Meta -> ShelfTime.runtimeMinutes(card.item.runtime) ?: ShelfTime.runtimeMinutes(runtime)
        is ShelfCard.Progress -> ShelfTime.minutesLeft(card.item.durationMs, card.item.resumePositionMs) ?: ShelfTime.runtimeMinutes(runtime)
    }

    /** The film page's line: year, genre, rating, length. */
    fun pageFacts(year: String?, genre: String?, ageRating: String?, minutes: Int?, episode: String? = null): List<String> =
        listOfNotNull(
            episode,
            year,
            genre?.trim()?.takeIf { it.isNotEmpty() },
            ageRating?.trim()?.takeIf { it.isNotEmpty() }?.uppercase(),
            minutes?.let { minutes(it) },
        )

    /** IMDb's "8.1" as stars out of five, to the nearest half; null without a rating. */
    fun stars(rating: String?): Float? =
        rating?.trim()?.replace(',', '.')?.toFloatOrNull()?.takeIf { it > 0f && it <= 10f }?.let { Math.round(it) / 2f }

    /** Heavy title size for the big titles, by length, so a long name still fits its box. */
    fun titleSize(title: String, large: Int): Int {
        val longest = title.split(' ').maxOfOrNull { it.length } ?: 0
        val byLength = when {
            title.length <= 14 -> 1f
            title.length <= 24 -> 0.78f
            title.length <= 40 -> 0.6f
            else -> 0.48f
        }
        // One long word must fit on its own line too (the box holds about 8 letters at full size).
        val byWord = if (longest > 8) 8.6f / longest else 1f
        return (large * minOf(byLength, byWord)).toInt().coerceAtLeast((large * 0.34f).toInt())
    }

    fun wrap(index: Int, count: Int): Int = if (count <= 0) 0 else ((index % count) + count) % count
    fun clamp(index: Int, count: Int): Int = if (count <= 0) 0 else index.coerceIn(0, count - 1)

    /** How much a row at [index] is "the one in focus" while the list moves through [position] (1 in focus, 0 a whole row away). */
    fun focus(index: Int, position: Float): Float = (1f - abs(index - position)).coerceIn(0f, 1f)

    /** How much of the heavy word shows at [focus]: the change is quick, half way, so the two weights never read as double. */
    fun swap(focus: Float): Float = ((focus - 0.38f) / 0.24f).coerceIn(0f, 1f)

    // ---- Strip: the wide picture in the middle, its neighbours flush behind it. ----

    private fun stripAt(offset: Int): FanartRect = when {
        offset == 0 -> FanartRect(400f, 240f, 1120f, 630f)
        offset > 0 -> FanartRect(1520f + (offset - 1) * 960f, 285f, 960f, 540f)
        else -> FanartRect(400f + offset * 960f, 285f, 960f, 540f)
    }

    /** Where the card [offset] places from the middle is drawn; between places while the strip moves. */
    fun strip(offset: Float): FanartRect {
        val from = floor(offset).toInt()
        val t = offset - from
        val a = stripAt(from)
        if (t <= 0f) return a
        val b = stripAt(from + 1)
        fun mix(x: Float, y: Float) = x + (y - x) * t
        return FanartRect(mix(a.x, b.x), mix(a.y, b.y), mix(a.w, b.w), mix(a.h, b.h))
    }

    // ---- Grid: posters edge to edge, five across. ----

    const val GRID_COLUMNS = 5
    const val GRID_W = 360
    const val GRID_H = 540
    const val GRID_X = 60
    /** The grid's window: its top on the screen and its height. */
    const val GRID_TOP = 160
    const val GRID_PAD = 20

    /** How far the grid is scrolled for row [row] of [rows]: the focused row at the top, the last row whole at the foot. */
    fun gridScroll(row: Int, rows: Int, height: Int = 1080): Float {
        val room = height - GRID_TOP - GRID_PAD * 2
        val most = (rows * GRID_H - room).coerceAtLeast(0)
        return (row * GRID_H).coerceIn(0, most).toFloat()
    }

    /** The index an arrow moves to in the grid; null when it leaves the grid ([dy] past the first or last row). */
    fun gridMove(index: Int, dx: Int, dy: Int, count: Int): Int? {
        if (count <= 0) return null
        if (dx != 0) return clamp(index + dx, count)
        val target = index + dy * GRID_COLUMNS
        val lastRow = (count - 1) / GRID_COLUMNS
        return when {
            target < 0 -> null
            target < count -> target
            // A short last row: go to its end rather than nowhere.
            index / GRID_COLUMNS < lastRow -> count - 1
            else -> null
        }
    }

    // ---- Words over a picture. ----

    /** Relative luminance of [FanartInk.Light]. */
    private const val INK_LEVEL = 0.84f
    /** Thin type needs more than body text's 4.5:1. */
    private const val CONTRAST = 5f
    private const val DARKEST = 0.38f

    /**
     * How bright the art may be so light words on an area of luminance [level] stay readable: 1 leaves it alone.
     * Never brighter than the user's [percent], never darker than [DARKEST]. (Nick's Banshee photo: white words on a pale
     * sky could not be read in the skin itself.)
     */
    fun brightness(level: Float?, percent: Int): Float {
        val wanted = percent.coerceIn(0, 100) / 100f
        if (level == null || level <= 0f) return wanted
        val most = (INK_LEVEL + 0.05f) / CONTRAST - 0.05f
        val needed = if (level <= most) 1f else (most / level).pow(1f / 2.2f)
        return minOf(wanted, needed).coerceIn(DARKEST, 1f)
    }
}
