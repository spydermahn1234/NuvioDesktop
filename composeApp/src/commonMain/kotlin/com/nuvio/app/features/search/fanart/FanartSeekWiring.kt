package com.nuvio.app.features.search.fanart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.curator.Curator
import com.nuvio.app.features.curator.CuratorPage
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.fanart.FanartHome
import com.nuvio.app.features.home.fanart.FanartPlaceMemory
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSetting
import com.nuvio.app.features.home.fanart.FanartWord
import com.nuvio.app.features.home.fanart.openFanartWord
import com.nuvio.app.features.home.fanart.rememberFanartLeave
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfDiscoverRules
import com.nuvio.app.features.home.shelves.ShelfExtrasRepository
import com.nuvio.app.features.home.shelves.ShelfInfoActions
import com.nuvio.app.features.home.shelves.ShelfInfoRules
import com.nuvio.app.features.home.shelves.fanartUrl
import com.nuvio.app.features.home.shelves.stableId
import com.nuvio.app.features.search.SearchHistoryRepository
import com.nuvio.app.features.search.SearchRepository
import com.nuvio.app.features.underground.Underground
import com.nuvio.app.features.underground.UndergroundMemory
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

/** The year and length the catalog did not give, from the title's full record. */
@Composable
private fun rememberSeekFacts(looking: ShelfCard.Meta?): Pair<String, List<String>>? {
    var facts by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    LaunchedEffect(looking?.stableId()) {
        val of = looking ?: return@LaunchedEffect
        val (type, id) = ShelfInfoRules.detailsKey(of) ?: return@LaunchedEffect
        val full = try {
            MetaDetailsRepository.peekAny(type, id) ?: MetaDetailsRepository.fetchHeroSummary(type = type, id = id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            null
        }
        if (full != null) facts = of.stableId() to FanartRules.facts(of, full.releaseInfo, full.runtime)
    }
    return facts
}

@Composable
private fun rememberTextless(): Boolean {
    remember { ShelfExtrasRepository.ensureLoaded() }
    val extras by ShelfExtrasRepository.state.collectAsStateWithLifecycle()
    return extras.textlessArt
}

/** Search. [quiet]: rows that are loaded anyway, for the picture behind an empty line; [ready] changes when the addons have. */
@Composable
internal fun FanartSearchScreen(
    quiet: List<HomeCatalogSection>,
    ready: Any?,
    search: (String) -> Unit,
    onPosterClick: ((MetaPreview) -> Unit)?,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val state = FanartSeekMemory.search
    remember { SearchHistoryRepository.ensureLoaded() }
    val found by SearchRepository.uiState.collectAsStateWithLifecycle()
    val recent by SearchHistoryRepository.uiState.collectAsStateWithLifecycle()
    var looking by remember { mutableStateOf<ShelfCard.Meta?>(null) }
    val leave = rememberFanartLeave()
    val typed = state.typed.trim()
    val fresh = remember(found.sections, found.query) { FanartSeekRules.hits(found.sections, found.query) }
    // Until the next search has its first answer the last one stays, or the screen would blink at every letter.
    var kept by remember { mutableStateOf(fresh) }
    if (typed.length < FanartSeekRules.SEARCH_FROM || found.query == typed && !found.isLoading || fresh.isNotEmpty()) kept = if (typed.length < FanartSeekRules.SEARCH_FROM) emptyList() else fresh
    val picture = remember(quiet) { quiet.asSequence().flatMap { it.items.asSequence().take(3) }.map { ShelfCard.Meta(it) }.firstOrNull { it.fanartUrl() != null } }
    val click by rememberUpdatedState(onPosterClick)
    val menu by rememberUpdatedState(onPosterLongClick)
    val ask by rememberUpdatedState(search)
    val actions = remember {
        object : SeekActions {
            override fun search(text: String) = ask(text)
            override fun choose(part: String, key: String) = Unit
            override fun more() = Unit
            override fun lookingAt(card: ShelfCard.Meta) { looking = card }
            override fun open(card: ShelfCard.Meta, shown: String?) {
                // Only a search that led somewhere is worth offering again, not every few letters on the way to it.
                SearchHistoryRepository.recordSearch(state.typed)
                leave.open(card, "Search", shown) { click?.invoke(it) }
            }
            override fun menu(card: ShelfCard.Meta) { menu?.invoke(card.item) }
            override fun forget(search: String) = SearchHistoryRepository.removeSearch(search)
        }
    }
    FanartSeek(
        state,
        SeekModel(
            hits = kept, answered = found.query, loading = found.isLoading,
            note = FanartSeekRules.searchNote(state.typed, found.query == typed, found.isLoading, found.emptyStateReason),
            recent = remember(recent) { FanartSeekRules.past(recent) }, facts = rememberSeekFacts(looking), quiet = picture, source = ready, textless = rememberTextless(),
        ),
        actions, modifier, leave,
    )
}

/** Discover's browser as a sentence. */
@Composable
private fun FanartMixScreen(onPosterClick: ((MetaPreview) -> Unit)?, onPosterLongClick: ((MetaPreview) -> Unit)?, modifier: Modifier, onExit: () -> Unit) {
    val state = FanartSeekMemory.mix
    val year = remember { LocalDate.now().year }
    val browse by SearchRepository.discoverUiState.collectAsStateWithLifecycle()
    var looking by remember { mutableStateOf<ShelfCard.Meta?>(null) }
    val leave = rememberFanartLeave()
    LaunchedEffect(browse.tmdbAvailable) {
        SearchRepository.selectTmdbBrowse()
        if (SearchRepository.discoverUiState.value.tmdbSelected) SearchRepository.updateTmdbQuery { FanartSeekRules.sayable(it, year) }
    }
    val parts = remember(browse.tmdbSelected, browse.tmdbQuery, browse.tmdbOptions, browse.typeOptions, browse.selectedType, browse.catalogOptions, browse.selectedCatalogKey, browse.selectedGenre) {
        FanartSeekRules.sentence(browse, year)
    }
    val fresh = remember(browse.items) { FanartSeekRules.once(browse.items) }
    var kept by remember { mutableStateOf(fresh) }
    if (fresh.isNotEmpty() || !browse.isLoading) kept = fresh
    val latest by rememberUpdatedState(parts)
    val click by rememberUpdatedState(onPosterClick)
    val menu by rememberUpdatedState(onPosterLongClick)
    val actions = remember {
        object : SeekActions {
            override fun search(text: String) = Unit
            override fun choose(part: String, key: String) = when {
                SearchRepository.discoverUiState.value.tmdbSelected -> SearchRepository.updateTmdbQuery { FanartSeekRules.chosen(it, part, key) }
                part == "type" -> SearchRepository.selectDiscoverType(key)
                part == "catalog" -> SearchRepository.selectDiscoverCatalog(key)
                else -> SearchRepository.selectDiscoverGenre(key.ifEmpty { null })
            }
            override fun more() = SearchRepository.loadMoreDiscover()
            override fun lookingAt(card: ShelfCard.Meta) { looking = card }
            override fun open(card: ShelfCard.Meta, shown: String?) = leave.open(card, FanartSeekRules.short(latest), shown) { click?.invoke(it) }
            override fun menu(card: ShelfCard.Meta) { menu?.invoke(card.item) }
            override fun forget(search: String) = Unit
        }
    }
    FanartSeek(
        state,
        SeekModel(
            hits = kept, loading = browse.isLoading, note = FanartSeekRules.mixNote(browse.isLoading, parts, browse.emptyStateReason),
            parts = parts, total = browse.tmdbTotal, facts = rememberSeekFacts(looking), textless = rememberTextless(),
        ),
        actions, modifier, leave, onExit,
    )
}

/** Discover's own place on the shared screen: its words, its rows and where the user was. */
private val DiscoverSetting = FanartSetting(
    memory = FanartPlaceMemory(),
    words = listOf(FanartWord.Films, FanartWord.Series, FanartWord.Underground, FanartWord.MakeYourOwn, FanartWord.Curator),
    tab = ShelfDiscoverRules.DISCOVER_TAB,
    library = false,
    empty = { "No ${it.title.lowercase()} for you yet" },
)

/** Discover: Films / Series / The Underground / Make your own / The Curator. [sections] are Discover's rows, [browser] the key of the browser's own. */
@Composable
internal fun FanartDiscover(
    sections: List<HomeCatalogSection>,
    browser: String,
    onPosterClick: ((MetaPreview) -> Unit)?,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    onLoadMoreCatalog: ((HomeCatalogSection) -> Unit)?,
    infoActions: ShelfInfoActions,
    modifier: Modifier = Modifier,
) {
    // fork:underground - before the others: nothing of Discover's own is up while it is open.
    if (UndergroundMemory.open) {
        Underground(sections, onPosterClick, infoActions, modifier) { UndergroundMemory.open = false }
        return
    }
    if (FanartSeekMemory.making) {
        FanartMixScreen(onPosterClick, onPosterLongClick, modifier) { FanartSeekMemory.making = false }
        return
    }
    // fork:curator - the magazine; never at the same time as the browser.
    if (Curator.open) {
        CuratorPage(onPosterClick, infoActions, modifier) {
            Curator.open = false
            if (Curator.fromUnderground) UndergroundMemory.open = true
            Curator.fromUnderground = false
        }
        return
    }
    // The browser is "Make your own"; it is only a row while there is no other.
    val rows = remember(sections) { sections.filter { it.items.isNotEmpty() }.let { all -> all.filterNot { it.key == browser }.ifEmpty { all } } }
    FanartHome(
        model = remember(rows) { ShelfDiscoverRules.model(rows) },
        sections = remember(rows) { rows.associateBy { it.key } },
        collections = emptyMap(), continueWatching = emptyList(), upNext = emptyList(), upcoming = emptyList(),
        modifier = modifier,
        onPosterClick = onPosterClick,
        onPosterLongClick = onPosterLongClick,
        onLoadMoreCatalog = { if (it.key == browser) SearchRepository.loadMoreDiscover() else onLoadMoreCatalog?.invoke(it) },
        actions = infoActions,
        onWord = {
            when (it) {
                FanartWord.MakeYourOwn -> { Curator.open = false; FanartSeekMemory.making = true }
                FanartWord.Underground -> { Curator.open = false; FanartSeekMemory.making = false; UndergroundMemory.open = true }
                FanartWord.Curator -> { FanartSeekMemory.making = false; Curator.fromUnderground = false; Curator.open = true }
                else -> openFanartWord(it)
            }
        },
        setting = DiscoverSetting,
    )
}
