// fork:shelf-details
package com.nuvio.app.features.home.shelves

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.home.LIVE_TV_HOME_ITEM_TYPE
import com.nuvio.app.features.locallibrary.isLocalLibraryId
import com.nuvio.app.features.mdblist.MdbListMetadataService
import com.nuvio.app.features.playlist.PlaylistContentType
import kotlin.math.roundToInt

/*
 * fork:shelf-details - the pure part of the Shelf details page (design-notes/shelf-details.md): which tabs a title
 * has, every caps label, the crumb, the crew and Details ledger, and the focus machine the screen's keys drive.
 * Tested in ShelfDetailsRulesTest.
 */

internal enum class ShelfDetailsTab { Episodes, Cast, MoreLikeThis, SameCast, Collection, Trailers, Details }

internal enum class ShelfDetailsPill { Play, Trailer, List, Watched, More }

internal enum class ShelfDetailsZone { Story, Pills, Tabs, Row }

internal enum class ShelfDetailsDir { Up, Down, Left, Right }

internal data class ShelfDetailsFocus(
    val zone: ShelfDetailsZone = ShelfDetailsZone.Pills,
    val pill: Int = 0,
    val tab: Int = 0,
    val item: Int = 0,
)

internal data class ShelfDetailsSizes(val pills: Int, val tabs: Int, val rowItems: Int)

/** One crew name with its jobs, e.g. "DIRECTOR · WRITER". */
internal data class ShelfCrewMember(val name: String, val roles: String)

internal data class ShelfLedgerRow(val label: String, val value: String)

internal object ShelfDetailsRules {
    private val seriesTypes = setOf("series", "tv")
    private val handledTypes = setOf("movie", "series", "tv")

    /** Titles the shelf page shows; everything else (Live TV, playlists, local files) keeps the classic page. */
    fun handles(type: String, id: String): Boolean {
        if (type.isBlank() || id.isBlank()) return false
        if (type == LIVE_TV_HOME_ITEM_TYPE || type == PlaylistContentType || id.isLocalLibraryId()) return false
        return type.lowercase() in handledTypes
    }

    fun isSeries(type: String): Boolean = type.lowercase() in seriesTypes

    /** The band's tabs, in order; an empty one is left out, and Details is always last. */
    fun tabs(
        isSeries: Boolean,
        hasEpisodes: Boolean,
        castCount: Int,
        crewCount: Int,
        moreLikeThis: Int,
        sameCast: Int,
        collection: Int,
        trailers: Int,
    ): List<ShelfDetailsTab> = buildList {
        if (isSeries && hasEpisodes) add(ShelfDetailsTab.Episodes)
        if (castCount + crewCount > 0) add(ShelfDetailsTab.Cast)
        if (moreLikeThis > 0) add(ShelfDetailsTab.MoreLikeThis)
        if (sameCast > 0) add(ShelfDetailsTab.SameCast)
        if (collection > 0) add(ShelfDetailsTab.Collection)
        if (trailers > 0) add(ShelfDetailsTab.Trailers)
        add(ShelfDetailsTab.Details)
    }

    fun tabLabel(tab: ShelfDetailsTab, season: Int?): String = when (tab) {
        ShelfDetailsTab.Episodes -> when {
            season == null -> "EPISODES"
            season == 0 -> "EPISODES · SPECIALS"
            else -> "EPISODES · S$season"
        }
        ShelfDetailsTab.Cast -> "CAST & CREW"
        ShelfDetailsTab.MoreLikeThis -> "MORE LIKE THIS"
        ShelfDetailsTab.SameCast -> "SAME CAST"
        ShelfDetailsTab.Collection -> "COLLECTION"
        ShelfDetailsTab.Trailers -> "TRAILERS"
        ShelfDetailsTab.Details -> "DETAILS"
    }

    /** "3 OF 10" for the 0-based [index]; empty for an empty row. */
    fun counter(index: Int, count: Int): String {
        if (count <= 0) return ""
        return "${index.coerceIn(0, count - 1) + 1} OF $count"
    }

    /** ["HOME", ROW, TITLE, "S1 E3"], in caps, without the blank parts. */
    fun breadcrumb(rowTitle: String?, title: String, focusedEpisode: String?): List<String> =
        listOf("HOME", rowTitle, title, focusedEpisode)
            .mapNotNull { it?.trim()?.takeIf { part -> part.isNotEmpty() }?.uppercase() }

    /** "S1 E3"; empty without both numbers. */
    fun episodeCode(season: Int?, episode: Int?): String =
        if (season == null || episode == null) "" else "S$season E$episode"

    /** An episode still's caption: "E3 · 45M", "E3 · 1H 2M ✓". */
    fun tileCaption(episode: Int?, minutes: Int?, watched: Boolean): String {
        val parts = listOfNotNull(
            episode?.let { "E$it" },
            minutes?.takeIf { it > 0 }?.let { ShelfTime.length(it).uppercase() },
        )
        val text = parts.joinToString(" · ")
        return if (watched) (if (text.isEmpty()) "✓" else "$text ✓") else text
    }

    /** The crew after the cast: each name once, its jobs in DIRECTOR, CREATOR, WRITER, PRODUCER order. */
    fun crew(
        director: List<String>,
        creator: List<String>,
        writer: List<String>,
        producer: List<String>,
        limit: Int = 4,
    ): List<ShelfCrewMember> {
        val roles = LinkedHashMap<String, MutableList<String>>()
        val names = HashMap<String, String>()
        fun addAll(people: List<String>, role: String) {
            for (raw in people) {
                val name = raw.trim()
                if (name.isEmpty()) continue
                val key = name.lowercase()
                names.getOrPut(key) { name }
                val list = roles.getOrPut(key) { mutableListOf() }
                if (role !in list) list.add(role)
            }
        }
        addAll(director, "DIRECTOR")
        addAll(creator, "CREATOR")
        addAll(writer, "WRITER")
        addAll(producer, "PRODUCER")
        return roles.entries.take(limit.coerceAtLeast(0)).map { (key, list) ->
            ShelfCrewMember(names.getValue(key), list.joinToString(" · "))
        }
    }

    /** The quiet Details tab: every rating source, studios, country, language, awards, status, release. */
    fun ledger(meta: MetaDetails): List<ShelfLedgerRow> {
        val ratings = meta.externalRatings.joinToString(" · ") { "${ratingName(it.source)} ${ratingValue(it.source, it.value)}" }
            .ifEmpty { meta.imdbRating?.trim()?.takeIf { it.isNotEmpty() }?.let { "IMDB $it" }.orEmpty() }
        val studios = (meta.productionCompanies + meta.networks).map { it.name.trim() }
            .filter { it.isNotEmpty() }.distinct().take(4).joinToString(" · ")
        return listOf(
            ShelfLedgerRow("RATINGS", ratings),
            ShelfLedgerRow("STUDIOS", studios),
            ShelfLedgerRow("COUNTRY", meta.country.orEmpty().trim()),
            ShelfLedgerRow("LANGUAGE", meta.language.orEmpty().trim()),
            ShelfLedgerRow("AWARDS", meta.awards.orEmpty().trim()),
            ShelfLedgerRow("STATUS", meta.status.orEmpty().trim()),
            ShelfLedgerRow("RELEASED", meta.releaseInfo.orEmpty().trim()),
        ).filter { it.value.isNotEmpty() }
    }

    private fun ratingName(source: String): String = when (source) {
        MdbListMetadataService.PROVIDER_TOMATOES -> "CRITICS"
        MdbListMetadataService.PROVIDER_AUDIENCE -> "AUDIENCE"
        else -> source.uppercase()
    }

    private fun ratingValue(source: String, value: Double): String {
        val percent = source == MdbListMetadataService.PROVIDER_TOMATOES || source == MdbListMetadataService.PROVIDER_AUDIENCE
        if (percent) return "${value.roundToInt()}%"
        val tenths = (value * 10).roundToInt()
        return if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
    }

    /** One arrow key: pills, tabs and row stack downwards; the story sits above the pills. */
    fun move(f: ShelfDetailsFocus, dir: ShelfDetailsDir, sizes: ShelfDetailsSizes): ShelfDetailsFocus = when (f.zone) {
        ShelfDetailsZone.Story -> if (dir == ShelfDetailsDir.Down) f.copy(zone = ShelfDetailsZone.Pills) else f
        ShelfDetailsZone.Pills -> when (dir) {
            ShelfDetailsDir.Left -> f.copy(pill = (f.pill - 1).coerceIn(0, (sizes.pills - 1).coerceAtLeast(0)))
            ShelfDetailsDir.Right -> f.copy(pill = (f.pill + 1).coerceIn(0, (sizes.pills - 1).coerceAtLeast(0)))
            ShelfDetailsDir.Down -> if (sizes.tabs > 0) {
                f.copy(zone = ShelfDetailsZone.Tabs, tab = f.tab.coerceIn(0, sizes.tabs - 1))
            } else f
            ShelfDetailsDir.Up -> f.copy(zone = ShelfDetailsZone.Story)
        }
        ShelfDetailsZone.Tabs -> when (dir) {
            ShelfDetailsDir.Left -> {
                val tab = (f.tab - 1).coerceIn(0, (sizes.tabs - 1).coerceAtLeast(0))
                if (tab == f.tab) f else f.copy(tab = tab, item = 0)
            }
            ShelfDetailsDir.Right -> {
                val tab = (f.tab + 1).coerceIn(0, (sizes.tabs - 1).coerceAtLeast(0))
                if (tab == f.tab) f else f.copy(tab = tab, item = 0)
            }
            ShelfDetailsDir.Down -> if (sizes.rowItems > 0) {
                f.copy(zone = ShelfDetailsZone.Row, item = f.item.coerceIn(0, sizes.rowItems - 1))
            } else f
            ShelfDetailsDir.Up -> f.copy(zone = ShelfDetailsZone.Pills)
        }
        ShelfDetailsZone.Row -> when (dir) {
            ShelfDetailsDir.Left -> f.copy(item = (f.item - 1).coerceIn(0, (sizes.rowItems - 1).coerceAtLeast(0)))
            ShelfDetailsDir.Right -> f.copy(item = (f.item + 1).coerceIn(0, (sizes.rowItems - 1).coerceAtLeast(0)))
            ShelfDetailsDir.Up -> f.copy(zone = ShelfDetailsZone.Tabs)
            ShelfDetailsDir.Down -> f
        }
    }

    /** Back: the story and the band step back to the pills; from the pills the page closes (null). */
    fun back(f: ShelfDetailsFocus): ShelfDetailsFocus? = when (f.zone) {
        ShelfDetailsZone.Pills -> null
        ShelfDetailsZone.Story, ShelfDetailsZone.Tabs, ShelfDetailsZone.Row -> f.copy(zone = ShelfDetailsZone.Pills)
    }

    /** How many tiles of about [target] wide (with [gap] between) fit a row [rowWidth] wide; at least one. */
    fun fitCount(rowWidth: Float, target: Float, gap: Float): Int {
        if (rowWidth <= 0f || target <= 0f) return 1
        return ((rowWidth + gap) / (target + gap)).toInt().coerceAtLeast(1)
    }

    /** The width that makes [count] tiles and their gaps fill [rowWidth] exactly. */
    fun fitWidth(rowWidth: Float, count: Int, gap: Float): Float {
        val n = count.coerceAtLeast(1)
        return ((rowWidth - (n - 1) * gap) / n).coerceAtLeast(1f)
    }

    /** The first tile shown: one of context before the focus, never past the last full page of [shown]. */
    fun firstShown(focused: Int, count: Int, shown: Int): Int =
        (focused - 1).coerceIn(0, (count - shown).coerceAtLeast(0))
}
