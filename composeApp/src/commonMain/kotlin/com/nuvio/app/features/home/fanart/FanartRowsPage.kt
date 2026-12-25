package com.nuvio.app.features.home.fanart

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.features.details.PersonDetail
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.WatchedContentFilter
import com.nuvio.app.features.home.shelves.ShelfDiscoverRules
import com.nuvio.app.features.home.shelves.ShelfInfoActions
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibrarySection
import com.nuvio.app.features.library.LibrarySourceMode
import com.nuvio.app.features.library.LibraryUiState
import com.nuvio.app.features.library.toMetaPreview
import com.nuvio.app.features.tmdb.TmdbEntityMediaType
import com.nuvio.app.features.tmdb.TmdbEntityRail
import com.nuvio.app.features.tmdb.TmdbEntityRailType
import com.nuvio.app.features.watched.WatchedRepository

/*
 * fork:fanart-look - the pages that are a set of rows (a folder, a list in full, a person, a studio, a badge, the Library),
 * drawn by Home's own screen with their rows in it. Such a page has no line of words: it opens on its titles, Back leaves
 * it, and films and series stand in one list.
 */

/** Who a person is: the first place on their page. */
internal data class FanartAbout(
    val name: String,
    val facts: List<String>,
    val story: String,
    val portrait: String?,
    val backdrop: String?,
    /** fork:whole-career - how much of their work you saw. */
    val career: com.nuvio.app.features.seenpeople.Career? = null,
)

/** What makes Home's screen one such page. */
internal class FanartSinglePage(
    /** Stands heavy at the top left, before the row's name. */
    val title: String,
    val about: FanartAbout? = null,
    /** The row it opens on; null: the first. */
    val startRow: String? = null,
    /** Whether the last row is followed by the first. Not where rows are days. */
    val wraps: Boolean = true,
    /** A title's facts in a row (by its key), in place of year and length. */
    val facts: ((String, MetaPreview) -> List<String>)? = null,
    val onRow: ((String) -> Unit)? = null,
    /** fork:whole-career - titles that stand dimmer in the list. */
    val dim: ((MetaPreview) -> Boolean)? = null,
    val onBack: () -> Unit,
)

/** The pure part; tested in FanartRowsPageTest. */
internal object FanartPageRules {
    const val ABOUT_KEY = "fanart:about"
    /** A genre is a row of the Library from this many titles, and at most this many of them are. */
    private const val GENRE_FROM = 4
    private const val GENRES = 8

    /** A row; one with nothing in it is left out of the page. */
    fun row(key: String, title: String, items: List<MetaPreview>, nextSkip: Int? = null, loading: Boolean = false) = HomeCatalogSection(
        key = key, title = title, subtitle = "", addonName = "", items = items,
        hasMore = nextSkip != null, paginates = nextSkip != null, nextSkip = nextSkip, isLoadingMore = loading, inlineOnly = true,
    )

    /** A person's titles, best known first. [today] as 2026-12-23. */
    fun person(person: PersonDetail, today: String): List<HomeCatalogSection> {
        val all = (person.movieCredits + person.tvCredits).distinctBy { it.type to it.id }
        fun known(list: List<MetaPreview>) = list.sortedByDescending { it.popularity ?: 0.0 }
        val out = all.filter { m -> m.rawReleaseDate?.let { it <= today } == true }.sortedByDescending { it.rawReleaseDate }
        val coming = all.filter { m -> m.rawReleaseDate?.let { it > today } == true }.sortedBy { it.rawReleaseDate }
        return listOf(
            row("person:known", "Best known", known(all)),
            row("person:films", "Films", known(person.movieCredits.distinctBy { it.id })),
            row("person:series", "Series", known(person.tvCredits.distinctBy { it.id })),
            row("person:newest", "Newest", out),
            row("person:coming", "Not out yet", coming),
        ).filter { it.items.isNotEmpty() }
    }

    fun about(person: PersonDetail): FanartAbout = FanartAbout(
        name = person.name,
        facts = listOfNotNull(
            person.knownFor,
            listOfNotNull(person.birthday?.take(4), person.deathday?.take(4)).joinToString(" to ").takeIf { it.isNotEmpty() },
            person.placeOfBirth?.trim()?.takeIf { it.isNotEmpty() },
        ),
        story = person.biography?.trim().orEmpty(),
        portrait = person.profilePhoto,
        backdrop = person.heroBackdrop,
    )

    fun railKey(rail: TmdbEntityRail): String = "${rail.mediaType.value}:${rail.railType.value}"

    /** "Popular films", "Newest series", "Films" where the page's name already says which. */
    fun railTitle(media: TmdbEntityMediaType, rail: TmdbEntityRailType): String {
        val what = if (media == TmdbEntityMediaType.MOVIE) "films" else "series"
        return when (rail) {
            TmdbEntityRailType.POPULAR -> "Popular $what"
            TmdbEntityRailType.TOP_RATED -> "Best $what"
            TmdbEntityRailType.RECENT -> "Newest $what"
            TmdbEntityRailType.WINNERS -> "Winners, $what"
            TmdbEntityRailType.NOMINEES -> "Nominees, $what"
            TmdbEntityRailType.FEATURED -> what.replaceFirstChar { it.uppercase() }
        }
    }

    fun rails(rails: List<TmdbEntityRail>): List<HomeCatalogSection> = rails.filter { it.items.isNotEmpty() }.map {
        row(railKey(it), railTitle(it.mediaType, it.railType), it.items, (it.currentPage + 1).takeIf { _ -> it.hasMore }, it.isLoading)
    }

    /**
     * The Library as rows: added last, what is not watched, your service's own lists, A to Z, and the genres you save
     * most. The orders and the filters of the old bar are places to go to here, not things to set.
     */
    fun library(items: List<LibraryItem>, lists: List<LibrarySection>, source: LibrarySourceMode, watched: (LibraryItem) -> Boolean): List<HomeCatalogSection> {
        if (items.isEmpty() && lists.all { it.items.isEmpty() }) return emptyList()
        val all = items.distinctBy { it.type to it.id }
        fun of(list: List<LibraryItem>) = list.map { it.toMetaPreview() }
        val latest = all.sortedByDescending { it.savedAtEpochMs }
        val unseen = latest.filterNot(watched)
        // This PC's own library is cut by type, which the two words of the page already do.
        val own = if (source == LibrarySourceMode.LOCAL) emptyList() else lists.filter { it.items.isNotEmpty() }
        val genres = all.flatMap { item -> item.genres.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.map { it to item } }
            .groupBy({ it.first.lowercase() }, { it })
            .values.filter { it.size >= GENRE_FROM }.sortedByDescending { it.size }.take(GENRES)
        return buildList {
            add(row("library:latest", "Added last", of(latest)))
            if (unseen.size in 1 until all.size) add(row("library:unseen", "Not watched", of(unseen)))
            own.forEach { add(row("library:list:${it.type}", it.displayTitle, of(it.items))) }
            add(row("library:az", "A to Z", of(all.sortedBy { sortName(it.name) })))
            genres.forEach { g -> add(row("library:genre:${g.first().first.lowercase()}", g.first().first, of(g.map { it.second }.sortedByDescending { it.savedAtEpochMs }))) }
        }.filter { it.items.isNotEmpty() }
    }

    /** The saved titles' own rows, with playlists, history and servers after "Not watched" and before the lists and the genres. */
    fun libraryWith(own: List<HomeCatalogSection>, more: List<HomeCatalogSection>): List<HomeCatalogSection> {
        val (first, rest) = own.partition { it.key == "library:latest" || it.key == "library:unseen" }
        return first + more.filter { it.items.isNotEmpty() } + rest
    }

    /** A folder's sources by name; two with one name say which holds the films ("Popular, films"). */
    fun folder(sections: List<HomeCatalogSection>): List<HomeCatalogSection> {
        val twice = sections.groupingBy { it.title.trim().lowercase() }.eachCount().filterValues { it > 1 }.keys
        return sections.map { s ->
            if (s.title.trim().lowercase() !in twice || s.subtitle.isBlank()) s else s.copy(title = "${s.title.trim()}, ${s.subtitle.trim().lowercase()}", key = "${s.key}|${s.subtitle}")
        }.distinctBy { it.key }
    }

    /** "The Bear" stands under B. */
    fun sortName(name: String): String {
        val n = name.trim().lowercase()
        return listOf("the ", "a ", "an ").firstOrNull { n.startsWith(it) && n.length > it.length }?.let { n.removePrefix(it) } ?: n
    }
}

/** Where each open page was left, for as long as the app runs: the newest few. */
private object FanartPageMemories {
    private val kept = LinkedHashMap<String, FanartPlaceMemory>()
    fun of(key: String): FanartPlaceMemory {
        val memory = kept.remove(key) ?: FanartPlaceMemory().apply { place = FanartPlace.Browse }
        kept[key] = memory
        while (kept.size > KEPT) kept.remove(kept.keys.first())
        return memory
    }
    private const val KEPT = 24

    /** A number for each opening of a page: opened again it starts at its first title; come back to, it is as it was. */
    private var openings = 0
    fun opening(): Int = ++openings
}

/** A page of rows. [key] says which page it is; [note] stands in the middle while there is nothing to show. */
@Composable
internal fun FanartRowsPage(
    key: String,
    title: String,
    rows: List<HomeCatalogSection>,
    note: String,
    onBack: () -> Unit,
    onPosterClick: (MetaPreview) -> Unit,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    modifier: Modifier = Modifier,
    about: FanartAbout? = null,
    startRow: String? = null,
    wraps: Boolean = true,
    facts: ((String, MetaPreview) -> List<String>)? = null,
    onRow: ((String) -> Unit)? = null,
    onLoadMore: (HomeCatalogSection) -> Unit = {},
) {
    val back = rememberUpdatedState(onBack)
    val say = rememberUpdatedState(facts)
    val atRow = rememberUpdatedState(onRow)
    val opening = rememberSaveable(key) { FanartPageMemories.opening() }
    val dim = about?.career?.let { career ->
        val all = career.films.mapTo(HashSet()) { "tmdb:${it.tmdbId}" }
        val seen = career.seenIds.mapTo(HashSet()) { "tmdb:$it" }
        val test: (MetaPreview) -> Boolean = { it.type == "movie" && it.id in all && it.id !in seen }
        test
    }
    val setting = remember(key, opening, title, about, note, startRow, wraps, facts != null) {
        FanartSetting(
            memory = FanartPageMemories.of("$key#$opening"), words = emptyList(), tab = ShelfDiscoverRules.DISCOVER_TAB, library = false,
            empty = { note }, page = FanartSinglePage(
                title, about, startRow, wraps,
                facts = if (facts == null) null else { row, item -> say.value?.invoke(row, item).orEmpty() },
                onRow = { atRow.value?.invoke(it) },
                dim = dim,
            ) { back.value() },
        )
    }
    FanartHome(
        model = remember(rows) { ShelfDiscoverRules.model(rows) },
        sections = remember(rows) { rows.associateBy { it.key } },
        collections = emptyMap(), continueWatching = emptyList(), upNext = emptyList(), upcoming = emptyList(),
        modifier = modifier,
        onPosterClick = onPosterClick,
        onPosterLongClick = onPosterLongClick,
        onLoadMoreCatalog = onLoadMore,
        setting = setting,
    )
}

/** The Library's own place on Home's screen: Films and Series, then its rows. */
private val LibraryMemory = FanartPlaceMemory()

/** The Library. */
@Composable
internal fun FanartLibrary(
    library: LibraryUiState,
    onPosterClick: ((MetaPreview) -> Unit)?,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    infoActions: ShelfInfoActions,
    modifier: Modifier = Modifier,
) {
    val watched by WatchedRepository.uiState.collectAsStateWithLifecycle()
    val own = remember(library.items, library.sections, library.sourceMode, watched.items) {
        val seen = WatchedContentFilter.forHistory(watched.items)
        FanartPageRules.library(library.items, library.sections, library.sourceMode) { seen.isWatched(it.type, it.id) }
    }
    val more = rememberLibraryMore(library.items, watched.items)
    val rows = remember(own, more.rows) { FanartPageRules.libraryWith(own, more.rows) }
    val waiting = !library.isLoaded || library.isLoading
    val setting = remember(waiting) {
        FanartSetting(
            memory = LibraryMemory, words = listOf(FanartWord.Films, FanartWord.Series), tab = ShelfDiscoverRules.DISCOVER_TAB, library = false,
            empty = { if (waiting) "Loading" else "No ${it.title.lowercase()} in your library" },
        )
    }
    FanartHome(
        model = remember(rows) { ShelfDiscoverRules.model(rows, "Library") },
        sections = remember(rows) { rows.associateBy { it.key } },
        collections = emptyMap(), continueWatching = emptyList(), upNext = emptyList(), upcoming = emptyList(),
        modifier = modifier,
        onPosterClick = onPosterClick,
        onPosterLongClick = onPosterLongClick,
        onLoadMoreCatalog = more.loadMore,
        actions = infoActions,
        setting = setting,
    )
}

/** Who they are: the name very heavy, facts and life story under it, the portrait whole at the right. */
@Composable
internal fun FanartAboutPane(about: FanartAbout, scroll: ScrollState, height: Dp, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        Column(Modifier.offset(160.dp, 200.dp).width(1020.dp).height(height - 260.dp)) {
            FanartText(about.name, FanartRules.titleSize(about.name, 124).coerceAtLeast(76), FontWeight.Black, FanartInk.Light, maxLines = 2, lineHeight = 1f)
            Box(Modifier.padding(top = 22.dp, bottom = 34.dp)) { FanartFacts(about.facts, 32, FontWeight.SemiBold, FanartInk.Light) }
            BoxWithConstraints(Modifier.weight(1f)) {
                // Whole lines only: half a line at the foot looks like a fault.
                val line = (36 * 1.42f).dp
                val lines = (maxHeight / line).toInt().coerceAtLeast(1)
                // The last line in sight stands back while there is more to read under it, as in every list of the look.
                val more = Modifier.drawWithContent {
                    if (scroll.value >= scroll.maxValue) return@drawWithContent drawContent()
                    val last = size.height - line.toPx()
                    clipRect(bottom = last) { this@drawWithContent.drawContent() }
                    clipRect(top = last) {
                        drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, last, size.width, size.height), androidx.compose.ui.graphics.Paint().apply { alpha = 0.38f })
                        this@drawWithContent.drawContent()
                        drawContext.canvas.restore()
                    }
                }
                Box(Modifier.height(minOf(line * lines, maxHeight)).clipToBounds().then(more).verticalScroll(scroll, enabled = false)) {
                    FanartText(
                        about.story.ifEmpty { "TMDB has no life story for ${about.name}." },
                        36, FontWeight.Light, FanartInk.Light, maxLines = Int.MAX_VALUE, lineHeight = 1.42f,
                    )
                }
            }
            // fork:whole-career - comes in at the foot: the story only gets shorter, nothing over it moves.
            if (about.career != null) FanartCareerCount(about.career, Modifier.padding(top = 20.dp))
        }
        if (about.portrait != null) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 200.dp, end = 160.dp).size(460.dp, 690.dp).background(FanartInk.Dark)) {
                NuvioAsyncImage(model = about.portrait, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
    }
}
