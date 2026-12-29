package com.nuvio.app.features.home.fanart

import com.nuvio.app.features.remote.RemotePlace
import com.nuvio.app.features.remote.RemotePadScreen
import com.nuvio.app.features.remote.RemotePadRules
import com.nuvio.app.features.remote.RemotePadMirror
import com.nuvio.app.features.remote.RemotePadDo
import com.nuvio.app.features.remote.RemotePad
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.streams.StreamPickerController
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.WatchedContentFilter
import com.nuvio.app.features.home.shelves.Shelf
import com.nuvio.app.features.home.shelves.ShelfArtLights
import com.nuvio.app.features.home.shelves.ShelfArtSets
import com.nuvio.app.features.home.shelves.ShelfBackdropGrids
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfEveningRules
import com.nuvio.app.features.home.shelves.ShelfExtrasRepository
import com.nuvio.app.features.home.shelves.ShelfFolderItems
import com.nuvio.app.features.home.shelves.ShelfFrameRules
import com.nuvio.app.features.home.shelves.ShelfHomeMemory
import com.nuvio.app.features.home.shelves.ShelfHomeModel
import com.nuvio.app.features.home.shelves.ShelfHomeRules
import com.nuvio.app.features.home.shelves.ShelfInfoActions
import com.nuvio.app.features.home.shelves.ShelfInfoRules
import com.nuvio.app.features.home.shelves.ShelfMixRepository
import com.nuvio.app.features.home.shelves.ShelfMixRules
import com.nuvio.app.features.home.shelves.ShelfSnapshotRequest
import com.nuvio.app.features.home.shelves.ShelfSnapshots
import com.nuvio.app.features.home.shelves.ShelfSource
import com.nuvio.app.features.home.shelves.ShelfTab
import com.nuvio.app.features.home.shelves.ShelfTabKind
import com.nuvio.app.features.home.shelves.ShelfThemeTune
import com.nuvio.app.features.home.shelves.ShelfTime
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.home.shelves.ShelfTransitionCover
import com.nuvio.app.features.home.shelves.ShelfViewMode
import com.nuvio.app.features.home.components.HeroBackdropPrefetcher
import com.nuvio.app.features.home.shelves.artSet
import com.nuvio.app.features.home.shelves.fanartUrl
import com.nuvio.app.features.home.shelves.posterUrl
import com.nuvio.app.features.home.shelves.rememberShelfAccent
import com.nuvio.app.features.home.shelves.rememberShelfArt
import com.nuvio.app.features.home.shelves.rememberShelfFolderItems
import com.nuvio.app.features.home.shelves.shelfCardsFor
import com.nuvio.app.features.home.shelves.stableId
import com.nuvio.app.features.home.shelves.title
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toMetaPreview
import com.nuvio.app.features.navbar.NavBarEntry
import com.nuvio.app.features.navbar.NavBarNavigation
import com.nuvio.app.features.navbar.rememberNavBarEntries
import com.nuvio.app.features.iptv.IptvRepository
import com.nuvio.app.features.iptv.matchday.morning.Morning
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.nuvio.app.features.panelring.PanelRingController
import com.nuvio.app.features.panelring.PanelRingSlot
import com.nuvio.app.features.remote.RemoteShelfHome
import com.nuvio.app.features.remote.RemoteShelfHomeAction
import com.nuvio.app.features.remote.RemoteShelfHomeRules
import com.nuvio.app.features.remote.RemoteShelfHomeScreen
import com.nuvio.app.features.tonight.TonightClock
import com.nuvio.app.features.tonight.TonightSettingsRepository
import com.nuvio.app.features.tonight.clockLabel
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.premiere.Premiere
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/*
 * fork:fanart-look - the home of the new look (Nick, Dec 22 2026). Three places on one screen, over one art layer:
 *  - Menu: Films / Series / Live TV … on one line, the art changing with the word;
 *  - Browse: one row of titles as List, Strip, Grid or Billboard. Up/Down goes through the titles and Left/Right to the
 *    next row (Strip and Grid, which run sideways, change row with Up/Down);
 *  - Page: a title's own page, with one action in focus.
 * It draws from exactly what the Shelf home draws from, and leaves for Nuvio's own pages through the same callbacks.
 * One focusable root owns every key, as the Shelf home's does.
 */

internal enum class FanartPlace { Menu, Browse, Page }

/** Where the user was, for the session: leaving for a page or the player and coming back changes nothing. */
internal class FanartPlaceMemory {
    var place = FanartPlace.Menu
    var word = FanartWord.Films
    var kind = FanartKind.Films
    val rowByKind = HashMap<FanartKind, String>()

    /** The title in focus in each row, by kind and row key. Retain identity across catalog refreshes. */
    val cardByRow = HashMap<String, FanartSelection>()

    fun rowId(kind: FanartKind, key: String?) = "${kind.name}|${key.orEmpty()}"
}

/** Home's own; Discover keeps another. */
internal val FanartMemory = FanartPlaceMemory()

/** What Discover changes: the same screen with its own line of words, its own rows and its own memory. */
internal class FanartSetting(
    val memory: FanartPlaceMemory = FanartMemory,
    /** Null: the parts of the app the navigation shows. */
    val words: List<FanartWord>? = null,
    /** The model's tab the rows come from. */
    val tab: String = ShelfHomeRules.HOME_TAB,
    val library: Boolean = true,
    val empty: (FanartKind) -> String = { "No ${it.title.lowercase()} here yet" },
    /** Not null: one page of rows (FanartRowsPage.kt), with no line of words and both kinds in one list. */
    val page: FanartSinglePage? = null,
)

private val HomeSetting = FanartSetting()

/** The art of a word that is not about films and series. */
private data class OwnArt(val picture: FanartPicture?)

private fun listPlace(view: FanartView, height: Dp) = if (view == FanartView.LowList) FanartListPlace.low(height) else FanartListPlace.Middle

private data class BrowseFrame(
    val rowId: String,
    val view: FanartView,
    val row: Int,
    val cards: List<ShelfCard>,
    val rows: List<FanartRow>,
    val index: Int,
    val loading: Boolean,
    /** What the words above and below say: a row on its way out keeps its own. */
    val title: String,
    val shelf: String?,
    val facts: List<String>,
    val ends: String?,
    val about: Boolean,
)

/** The areas that carry words, for the dimming: the middle line, the list's column, the clock and the foot. */
private val MenuAreas = listOf(ShelfToneArea(0f, 0.42f, 1f, 0.58f, 0f), ShelfToneRules.CLOCK)
private val ListAreas = listOf(
    ShelfToneArea(0.03f, 0.05f, 0.6f, 0.96f, 0f),
    ShelfToneArea(0.6f, 0.86f, 0.98f, 0.97f, 0f),
    ShelfToneRules.CLOCK,
)

/** The low list leaves the middle of the page alone, so a bright picture is darkened for its foot and its first line only. */
private val LowAreas = listOf(
    ShelfToneArea(0.03f, 0.58f, 0.6f, 0.97f, 0f),
    ShelfToneArea(0.6f, 0.86f, 0.98f, 0.97f, 0f),
    ShelfToneArea(0.03f, 0.04f, 0.6f, 0.11f, 0f),
    ShelfToneRules.CLOCK,
)

/** While the gallery is on the screen these work at once; any other key only brings the words back. */
internal val FanartArrows = setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown)

/** The page that was open may hold the focus a little longer than its picture. */
private const val FOCUS_TRIES = 50

private val FanartKeys = setOf(
    Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown,
    Key.I, Key.V, Key.Menu,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartHome(
    model: ShelfHomeModel,
    sections: Map<String, HomeCatalogSection>,
    collections: Map<String, Collection>,
    continueWatching: List<ContinueWatchingItem>,
    upNext: List<ContinueWatchingItem>,
    upcoming: List<ContinueWatchingItem>,
    modifier: Modifier = Modifier,
    onPosterClick: ((MetaPreview) -> Unit)? = null,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    onContinueWatchingClick: ((ContinueWatchingItem) -> Unit)? = null,
    onContinueWatchingLongPress: ((ContinueWatchingItem) -> Unit)? = null,
    onFolderClick: ((collectionId: String, folderId: String) -> Unit)? = null,
    onLoadMoreCatalog: ((HomeCatalogSection) -> Unit)? = null,
    actions: ShelfInfoActions = ShelfInfoActions(),
    /** Opens another part of the app; the default goes the way a click on its bar entry does. */
    onWord: (FanartWord) -> Unit = ::openFanartWord,
    setting: FanartSetting = HomeSetting,
) {
    val memory = setting.memory
    remember {
        TonightSettingsRepository.ensureLoaded()
        ShelfMixRepository.ensureLoaded()
        ShelfExtrasRepository.ensureLoaded()
        FanartSettingsRepository.ensureLoaded()
    }
    val settings by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    val extras by ShelfExtrasRepository.state.collectAsStateWithLifecycle()
    val tonight by TonightSettingsRepository.state.collectAsStateWithLifecycle()
    val mixes by ShelfMixRepository.mixes.collectAsStateWithLifecycle()
    val library by LibraryRepository.uiState.collectAsStateWithLifecycle()
    val watched by WatchedRepository.uiState.collectAsStateWithLifecycle()
    val watchedFilter = remember(watched.items) { WatchedContentFilter.forHistory(watched.items) }
    val palette = if (settings.light) FanartPalette.Day else FanartPalette.Oled
    val covered = LocalScreenCovered.current

    var nowMinute by remember { mutableIntStateOf(TonightClock.now().minuteOfDay) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            nowMinute = TonightClock.now().minuteOfDay
        }
    }

    // ---- Where we are. ----
    // fork:morning-after - its word is there while its switch is on.
    val morning = remember { IptvRepository.ensureLoaded(); IptvRepository.settings.map { it.morningAfter }.distinctUntilChanged() }.collectAsStateWithLifecycle(IptvRepository.settings.value.morningAfter).value
    // fork:the-show - new features, or the first setup, have a word of their own at the front until they were seen.
    val atHome = setting.words == null && setting.page == null
    val showNews = com.nuvio.app.features.show.Show.news.collectAsStateWithLifecycle().value
    val showOpen = com.nuvio.app.features.show.Show.desk.open
    if (atHome) LaunchedEffect(covered, showOpen) {
        // What the user has (playlists, add-ons) is still coming in for a while after the start.
        repeat(4) { withContext(Dispatchers.Default) { com.nuvio.app.features.show.Show.refresh() }; delay(4_000) }
    }
    val words = setting.words ?: FanartRules.words(rememberNavBarEntries(), morning, if (showNews.setup) FanartWord.Setup else if (showNews.any) FanartWord.New else null)
    val single = setting.page
    var place by remember { mutableStateOf(if (single != null) FanartPlace.Browse else memory.place) }
    var word by remember { mutableStateOf(memory.word) }
    var kind by remember { mutableStateOf(memory.kind) }
    var rowKey by remember { mutableStateOf(memory.rowByKind[memory.kind]) }
    val cardByRow = remember(memory) { mutableStateMapOf<String, FanartSelection>().apply { putAll(memory.cardByRow) } }
    val wordIndex = words.indexOf(word).coerceAtLeast(0)
    var action by remember { mutableIntStateOf(0) }
    var stepDir by remember { mutableIntStateOf(1) }
    val scope = rememberCoroutineScope()
    // How one picture becomes the next: a key has its own cut (FanartCuts.kt).
    val cuts = remember { FanartCutter() }
    val moving = remember { FanartMoving() }

    fun goPlace(to: FanartPlace) {
        place = to
        memory.place = to
    }
    fun setWord(i: Int) {
        if (words.isEmpty()) return
        word = words[FanartRules.wrap(i, words.size)]
        memory.word = word
    }
    // Once for each lot of new things the line begins on their word.
    if (atHome) LaunchedEffect(showNews, covered) {
        if (covered || place != FanartPlace.Menu || !showNews.any || words.firstOrNull() !in setOf(FanartWord.New, FanartWord.Setup)) return@LaunchedEffect
        if (com.nuvio.app.features.show.Show.desk.announce(showNews)) { cuts.plan(FanartCutKind.Slash, -1); setWord(0) }
    }

    // ---- The rows: Home's own, one kind at a time. ----
    val librarySection = remember(library.items) { if (setting.library) FanartRules.librarySection(library.items.map { it.toMetaPreview() }) else null }
    val allSections = remember(sections, librarySection) {
        if (librarySection == null) sections else sections + (FanartRules.LIBRARY_KEY to librarySection)
    }
    val homeKeys = remember(model) {
        model.tab(setting.tab)?.shelves.orEmpty().mapNotNull { (it.source as? ShelfSource.Catalog)?.sectionKey }
    }
    fun mixItems(id: String): List<MetaPreview> = mixes.firstOrNull { it.id == id }?.let {
        ShelfMixRules.build(it, sections, { m -> watchedFilter.isWatched(m.type, m.id) }, nowMinute, tonight.bedMinuteOfDay)
    }.orEmpty()
    fun eveningItems(): List<MetaPreview> =
        ShelfEveningRules.build(sections, homeKeys, { m -> watchedFilter.isWatched(m.type, m.id) }, nowMinute, tonight.bedMinuteOfDay)

    /** A row's cards from what is loaded, both kinds. Loads nothing. */
    fun loadedCards(shelf: Shelf, folder: List<MetaPreview>? = null): List<ShelfCard> {
        val source = shelf.source
        return shelfCardsFor(
            shelf, allSections, collections, continueWatching, upNext, upcoming,
            folderItems = (source as? ShelfSource.CollectionFolder)?.let { folder ?: ShelfFolderItems.flow(it.collectionId, it.folderId).value.items },
            mixItems = (source as? ShelfSource.Mix)?.let { mixItems(it.mixId) },
            eveningItems = if (source == ShelfSource.Evening) eveningItems() else null,
        )
    }

    // The minute only matters to the rows cut to fit before bed.
    val rowMinute = if (model.tabs.any { t -> t.shelves.any { it.source is ShelfSource.Mix || it.source == ShelfSource.Evening } }) nowMinute else 0
    val rowsOf = remember(model, allSections, collections, continueWatching, upNext, upcoming, mixes, watchedFilter, rowMinute, tonight.bedMinuteOfDay, rowKey) {
        if (single != null) mapOf(
            FanartKind.Films to listOfNotNull(single.about?.let { Shelf(FanartPageRules.ABOUT_KEY, "About", ShelfSource.Catalog(FanartPageRules.ABOUT_KEY)) }) +
                model.tab(setting.tab)?.shelves.orEmpty(),
        ) else FanartKind.entries.associateWith { k ->
            FanartRules.rows(model, k, librarySection != null, keep = rowKey.takeIf { k == kind }, tab = setting.tab) { loadedCards(it) }
        }
    }
    val rows = rowsOf[kind].orEmpty()
    val rowIndex = rows.indexOfFirst { it.key == (rowKey ?: single?.startRow) }.coerceAtLeast(0)
    val shelf = rows.getOrNull(rowIndex)
    val rowId = memory.rowId(kind, shelf?.key)
    // A folder's titles load only while it is the row in focus.
    val folderSource = shelf?.source as? ShelfSource.CollectionFolder
    val folder = folderSource?.let { rememberShelfFolderItems(it.collectionId, it.folderId) }
    val cards = remember(shelf, kind, allSections, collections, continueWatching, upNext, upcoming, folder?.items, mixes, watchedFilter, rowMinute, tonight.bedMinuteOfDay) {
        shelf?.let { s -> loadedCards(s, folder?.items).let { if (single != null) it else FanartRules.cardsOf(kind, it) } }.orEmpty()
    }
    /** Who the page is about is in focus, not a title. */
    val about = single?.about?.takeIf { shelf?.key == FanartPageRules.ABOUT_KEY }
    val aboutScroll = rememberScrollState()
    val cardIds = remember(cards) { cards.map { it.stableId() } }
    val index = FanartSelection.resolve(cardByRow[rowId], cardIds)
    val card = cards.getOrNull(index)

    fun setIndex(i: Int) {
        val selected = FanartSelection.at(cardIds, i) ?: return
        cardByRow[rowId] = selected
        memory.cardByRow[rowId] = selected
    }
    // Remember the initial selection as well as explicit key presses. A transient empty or
    // filtered row must not overwrite a previously remembered identity.
    SideEffect {
        if (place != FanartPlace.Menu && cardByRow[rowId] == null && card != null) setIndex(index)
    }
    fun goRow(key: String?) {
        rowKey = key
        if (key != null) memory.rowByKind[kind] = key
    }
    /** [past]: on the first row of titles to choose from, past what was started and the Library (the phone has a key for those). */
    fun enterKind(k: FanartKind, past: Boolean = false) {
        kind = k
        memory.kind = k
        // Always on Continue watching when it is there: it is what the sofa wants first.
        val into = rowsOf[k].orEmpty()
        rowKey = (into.takeIf { past }?.firstOrNull { it.key != FanartRules.LIBRARY_KEY && it.source !in FanartRules.LEAD } ?: into.firstOrNull())?.key
        rowKey?.let { memory.rowByKind[k] = it }
        cuts.plan(FanartCutKind.Dive)
        goPlace(FanartPlace.Browse)
    }

    LaunchedEffect(shelf?.key) { shelf?.key?.let { single?.onRow?.invoke(it) } }

    // ---- Paging: the row in focus only. A row that keeps answering with nothing of this kind is left after a few tries. ----
    val loadMore by rememberUpdatedState(onLoadMoreCatalog)
    val section = (shelf?.source as? ShelfSource.Catalog)?.let { sections[it.sectionKey] }
    val tries = remember(rowId) { mutableMapOf<Any, Int>() }
    LaunchedEffect(rowId, place, index, cards.size, section?.items?.size, section?.isLoadingMore, folder?.isLoadingMore, sections) {
        if (place == FanartPlace.Menu || shelf == null || !ShelfFrameRules.nearEnd(index, cards.size)) return@LaunchedEffect
        val asked = tries[cards.size] ?: 0
        if (asked >= MAX_TRIES) return@LaunchedEffect
        fun ask(more: () -> Unit) {
            tries[cards.size] = asked + 1
            more()
        }
        when (val source = shelf.source) {
            is ShelfSource.Catalog -> if (section != null && section.nextSkip != null && !section.isLoadingMore) ask { loadMore?.invoke(section) }
            is ShelfSource.CollectionFolder -> if (folder != null && folder.canLoadMore && !folder.isLoadingMore) ask { folder.loadMore() }
            is ShelfSource.Mix -> mixes.firstOrNull { it.id == source.mixId }?.let { m ->
                val pages = tries.filterKeys { it is String }.mapKeys { it.key as String }
                ShelfMixRules.needsMore(m, mixItems(m.id), sections, pages, target = index + 7, maxPages = 50).forEach { key ->
                    sections[key]?.let { tries[key] = (tries[key] ?: 0) + 1; loadMore?.invoke(it) }
                }
            }
            ShelfSource.Evening -> {
                val pages = tries.filterKeys { it is String }.mapKeys { it.key as String }
                ShelfEveningRules.needsMore(eveningItems(), sections, homeKeys, pages, target = index + 7, maxPages = 50).forEach { key ->
                    sections[key]?.let { tries[key] = (tries[key] ?: 0) + 1; loadMore?.invoke(it) }
                }
            }
            else -> Unit
        }
    }

    // ---- The gallery: nothing pressed for a while, so the words go and the art drifts. ----
    var idle by remember { mutableStateOf(false) }
    var input by remember { mutableIntStateOf(0) }
    // The list of sources lies over Home without covering it: the gallery waits for that too, or the first key after it only wakes.
    val picking by StreamPickerController.request.collectAsStateWithLifecycle()
    val canIdle = !covered && picking == null && place != FanartPlace.Page
    val trailer = remember { FanartTrailerState() }
    LaunchedEffect(input, canIdle, idle, trailer.showing) {
        if (!canIdle) {
            idle = false
            return@LaunchedEffect
        }
        if (idle || trailer.showing) return@LaunchedEffect
        delay(FanartMotion.IDLE_AFTER_MS)
        idle = true
    }
    fun wake() {
        idle = false
        input++
    }
    val galleryStep by rememberUpdatedState<() -> Unit>({ if (place == FanartPlace.Browse) { cuts.plan(FanartCutRules.gallery(index)); setIndex(ShelfFrameRules.galleryNext(index, cards.size)) } })
    LaunchedEffect(idle) {
        while (idle) {
            delay(FanartMotion.GALLERY_STEP_MS)
            galleryStep()
        }
    }

    // ---- The art. ----
    // The Home line's: something of what the word opens, a new one every few seconds and for each word.
    val pool = remember(rowsOf) {
        rowsOf.mapValues { (k, list) ->
            list.asSequence().take(8).flatMap { FanartRules.cardsOf(k, loadedCards(it)).asSequence().take(6) }
                .filter { it.fanartUrl() != null }.distinctBy { it.fanartUrl() }.take(24).toList()
        }
    }
    var menuTurn by remember { mutableIntStateOf(0) }
    LaunchedEffect(place, word) {
        while (place == FanartPlace.Menu) {
            delay(FanartMotion.MENU_ART_MS)
            cuts.plan(FanartCutRules.gallery(menuTurn))
            menuTurn++
        }
    }
    // Music, YouTube and Live TV have pictures of what they open (FanartMenuArt.kt); the other words show films and series.
    fun menuCardOf(word: FanartWord, menuTurn: Int): ShelfCard? {
        val own = FanartMenuRules.cards(word, pool)
        // Films and Series open on their newest; the rest take turns further along, so each word has its own picture.
        return if (word.kind != null) own.getOrNull(FanartRules.wrap(menuTurn, own.size))
        else own.getOrNull(FanartRules.wrap(own.size / 2 + word.ordinal * 3 + menuTurn, own.size))
    }
    var missingArt by remember { mutableStateOf(emptySet<String>()) }
    fun ownArtOf(word: FanartWord, menuTurn: Int): FanartPicture? =
        FanartMenuArt.of(word).orEmpty().mapNotNull { choice -> choice.firstOrNull { it.url !in missingArt } }.let { it.getOrNull(FanartRules.wrap(menuTurn, it.size)) }
    val hasOwn = place == FanartPlace.Menu && word in FanartMenuRules.OWN
    val ownWanted = if (hasOwn) ownArtOf(word, menuTurn) else null
    val menuCard = remember(pool, word, menuTurn) { menuCardOf(word, menuTurn) }
    val wantedCard = if (place == FanartPlace.Menu) menuCard else card
    var artCard by remember { mutableStateOf<ShelfCard?>(null) }
    // Not null: such a word's art is up in place of a title's; its picture is null while there is none.
    var ownArt by remember { mutableStateOf<OwnArt?>(null) }
    LaunchedEffect(wantedCard?.stableId(), hasOwn, ownWanted) {
        val next = wantedCard
        if (!hasOwn && next == null && ownArt == null) return@LaunchedEffect
        if ((artCard != null || ownArt != null) && !cuts.hurried) delay(FanartMotion.ART_WAIT_MS)
        when {
            hasOwn -> ownArt = OwnArt(ownWanted)
            // Nothing to show here: the art of the word before does not stay.
            next == null -> ownArt = OwnArt(null)
            else -> {
                artCard = next
                ownArt = null
            }
        }
    }
    val art = rememberShelfArt(artCard, enabled = extras.textlessArt)
    val picture = about?.let { a -> a.backdrop?.let { FanartPicture(it) } ?: a.portrait?.let { FanartPicture(it, blurred = true) } }
        ?: if (ownArt != null) ownArt?.picture else art.backdrop?.let { FanartPicture(it) } ?: artCard?.posterUrl()?.let { FanartPicture(it, blurred = true) }
    val context = LocalPlatformContext.current
    var artSize by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(artCard?.stableId(), ownArt, place, rowId, artSize) {
        // The next title's pictures are looked up ahead, so moving on is quick.
        // The pictures themselves are decoded too, those of the rows beside this one as well: a cut does not wait then.
        if (place == FanartPlace.Menu) {
            // The Home line: the words on both sides, and this one's own next picture.
            val turns = listOf(words[FanartRules.wrap(wordIndex + 1, words.size)] to menuTurn, words[FanartRules.wrap(wordIndex - 1, words.size)] to menuTurn, word to menuTurn + 1)
            val near = turns.mapNotNull { (w, turn) -> menuCardOf(w, turn) }.distinctBy { it.stableId() }
            for (of in near) {
                if (extras.textlessArt) try {
                    ShelfArtSets.load(of)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    Unit
                }
            }
            val (w, h) = artSize ?: return@LaunchedEffect
            val urls = near.mapNotNull { of -> of.artSet(ShelfArtSets.cached(of).orEmpty().takeIf { extras.textlessArt }.orEmpty(), extras.textlessArt).takeUnless { it.fallback }?.urls?.firstOrNull() } +
                turns.mapNotNull { (w, turn) -> ownArtOf(w, turn)?.takeUnless { it.blurred }?.url }
            HeroBackdropPrefetcher.request(context, SingletonImageLoader.get(context), urls.distinct().minus(setOfNotNull(picture?.url)), w, h, artwork = true, settleMs = 0L)
            return@LaunchedEffect
        }
        val beside = listOf(index + 1, index - 1).mapNotNull(cards::getOrNull)
        delay(NEXT_WAIT_MS)
        if (extras.textlessArt) beside.forEach { near ->
            try {
                ShelfArtSets.load(near)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Unit
            }
        }
        val rowsBeside = if (rows.size < 2) emptyList() else listOf(1, -1).mapNotNull { by ->
            val next = rows[FanartRules.wrap(rowIndex + by, rows.size)]
            loadedCards(next).let { if (single != null) it else FanartRules.cardsOf(kind, it) }.let { rowCards ->
                rowCards.getOrNull(FanartSelection.resolve(cardByRow[memory.rowId(kind, next.key)], rowCards.map { it.stableId() }))
            }
        }
        val order = listOfNotNull(beside.getOrNull(0), rowsBeside.getOrNull(0), beside.getOrNull(1), rowsBeside.getOrNull(1))
        val urls = order.mapNotNull { of -> of.artSet(ShelfArtSets.cached(of).orEmpty().takeIf { extras.textlessArt }.orEmpty(), extras.textlessArt).takeUnless { it.fallback }?.urls?.firstOrNull() }
        val (w, h) = artSize ?: return@LaunchedEffect
        HeroBackdropPrefetcher.request(context, SingletonImageLoader.get(context), urls.distinct().minus(setOfNotNull(picture?.url)), w, h, artwork = true, settleMs = 0L)
    }
    val drift = remember { Animatable(0f) }
    LaunchedEffect(idle) {
        if (idle) {
            drift.animateTo(1f, infiniteRepeatable(tween(FanartMotion.DRIFT_MS, easing = FanartMotion.Ease), RepeatMode.Reverse))
        } else {
            drift.animateTo(0f, tween(1_200, easing = FanartMotion.Ease))
        }
    }

    // ---- The title's full record: length, rating and story, where the catalog did not say. ----
    var record by remember { mutableStateOf<Pair<String, MetaDetails>?>(null) }
    LaunchedEffect(artCard?.stableId(), place == FanartPlace.Menu) {
        val of = artCard ?: return@LaunchedEffect
        if (place == FanartPlace.Menu) return@LaunchedEffect
        val (type, id) = ShelfInfoRules.detailsKey(of) ?: return@LaunchedEffect
        MetaDetailsRepository.peekAny(type, id)?.let { record = of.stableId() to it }
        delay(RECORD_WAIT_MS)
        val full = try {
            MetaDetailsRepository.fetchHeroSummary(type = type, id = id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            null
        }
        if (full != null) record = of.stableId() to full
    }
    val details = record?.takeIf { it.first == card?.stableId() }?.second
    val ownFacts = single?.facts
    fun pageFacts(of: ShelfCard?): List<String>? = ownFacts?.let { say -> (of as? ShelfCard.Meta)?.let { say(shelf?.key.orEmpty(), it.item) } }
    val facts = pageFacts(card) ?: FanartRules.facts(card, details?.releaseInfo, details?.runtime)
    val minutes = FanartRules.minutesToEnd(card, details?.runtime)
    val ends = minutes?.takeIf { ownFacts == null }?.let { clockLabel(ShelfTime.endsAt(nowMinute, it)) }
    val story = when (card) {
        is ShelfCard.Meta -> card.item.description?.takeIf { it.isNotBlank() } ?: details?.description
        is ShelfCard.Progress -> card.item.pauseDescription?.takeIf { it.isNotBlank() } ?: details?.description
        else -> null
    }?.trim()

    // ---- The words over the art stay readable: the art is darkened only as far as its bright parts need. ----
    var level by remember { mutableStateOf<Float?>(null) }
    val areas = when {
        place == FanartPlace.Menu -> MenuAreas
        place == FanartPlace.Browse && settings.view == FanartView.LowList && about == null -> LowAreas
        else -> ListAreas
    }
    LaunchedEffect(picture?.url, areas) {
        val url = picture?.url ?: return@LaunchedEffect
        val grid = ShelfBackdropGrids.cached(url) ?: ShelfBackdropGrids.load(context, url)
        level = grid?.let { g -> areas.mapNotNull { ShelfToneRules.level(g, it, 1920f, 1080f) }.maxOrNull() }
    }
    val bare = ownArt != null && picture == null
    val bright = when {
        bare -> 0f
        idle -> 1f
        place == FanartPlace.Page || about != null -> PAGE_BRIGHTNESS
        else -> FanartRules.brightness(level, settings.brightness)
    }
    val brightness by animateFloatAsState(bright, tween(if (idle) FanartMotion.IDLE_FADE_MS else 600), label = "fanartBrightness")

    val accent by rememberShelfAccent(if (ownArt != null) ownArt?.picture?.url else art.current, enabled = true, fallback = FanartInk.Accent)
    LaunchedEffect(extras.artLights && !covered, accent) {
        if (extras.artLights && !covered) ShelfArtLights.show(accent) else ShelfArtLights.release()
    }
    DisposableEffect(Unit) { onDispose { ShelfArtLights.release() } }
    ShelfThemeTune(card = artCard, active = extras.themeTunes && place != FanartPlace.Menu && !covered && !(trailer.showing && extras.trailerSound))

    // ---- Leaving for a title's full page: the same hand-off the Shelf home makes, so there is no black frame. ----
    val artLayer = rememberGraphicsLayer()
    val homeLayer = rememberGraphicsLayer()
    val snapshot = remember { ShelfSnapshotRequest() }
    var leaving by remember { mutableStateOf(false) }
    SideEffect { ShelfHomeMemory.shownArt = (artCard as? ShelfCard.Meta)?.let { it.item.id to art.backdrop } }
    /** [pageSeen]: from the title's page here, whose Play and Trailer the full page need not show again. */
    fun openDetails(of: ShelfCard, pageSeen: Boolean = false) {
        val item = when (of) {
            is ShelfCard.Meta -> of.item
            is ShelfCard.Progress -> of.item.run { MetaPreview(id = parentMetaId, type = parentMetaType, name = title, poster = poster, banner = background, logo = logo) }
            is ShelfCard.Folder -> {
                onFolderClick?.invoke(of.collectionId, of.folder.id)
                return
            }
        }
        if (FanartRules.isPlaylist(of)) {
            onPosterClick?.invoke(item)
            return
        }
        if (leaving) return
        leaving = true
        ShelfHomeMemory.detailsFrom = Triple(item.type, item.id, shelf?.title.orEmpty())
        ShelfHomeMemory.detailsArt = ShelfHomeMemory.shownArt?.takeIf { it.first == item.id }
        ShelfHomeMemory.detailsLogo = null
        ShelfHomeMemory.detailsCard = of as? ShelfCard.Meta ?: ShelfCard.Meta(item)
        ShelfHomeMemory.detailsPageSeen = pageSeen
        scope.launch {
            val request = CompletableDeferred<ShelfSnapshots>()
            snapshot.pending = request
            snapshot.serial++
            val shots = withTimeoutOrNull(ShelfSnapshotRequest.WAIT_MS) { request.await() }
            snapshot.pending = null
            ShelfHomeMemory.detailsSnapshot = shots?.art?.let { item.id to it }
            val whole = shots?.whole
            val bounds = ShelfHomeMemory.homeBounds
            if (whole != null && bounds != null) ShelfTransitionCover.show(whole, bounds)
            leaving = false
            onPosterClick?.invoke(item)
        }
    }

    // ---- What OK does. ----
    // fork:premiere - a film not half watched can have an evening made of it.
    val premiere = remember(card?.stableId()) {
        card is ShelfCard.Meta && Premiere.offered(card.item.type, (WatchProgressRepository.progressForVideo(card.item.id)?.takeUnless { it.isCompleted }?.lastPositionMs ?: 0L) > 0L)
    }
    val pageActions = remember(card?.stableId(), premiere, actions.play != null, actions.trailer != null, actions.addToList != null) {
        val titled = card != null && ShelfInfoRules.detailsKey(card) != null
        buildList {
            if (actions.play != null) add(FanartAction.Play)
            if (actions.play != null && premiere) add(FanartAction.Premiere)
            if (titled) add(FanartAction.Details)
            if (titled && actions.trailer != null) add(FanartAction.Trailer)
            if (titled && actions.addToList != null) add(FanartAction.Keep)
            // What holding OK gives, as a word: watched, a playlist, the sources.
            if (card is ShelfCard.Meta && onPosterLongClick != null || card is ShelfCard.Progress && onContinueWatchingLongPress != null) add(FanartAction.More)
        }
    }
    val actionIndex = FanartRules.wrap(action, pageActions.size)
    fun actionLabel(a: FanartAction?): String = when (a) {
        // A series card's Play is its page, where the episodes are.
        FanartAction.Play -> when {
            card is ShelfCard.Progress && card.item.resumePositionMs > 0L -> "Resume"
            card != null && card !is ShelfCard.Progress && FanartRules.kindOf(card) == FanartKind.Series -> "Episodes"
            else -> "Play"
        }
        FanartAction.Premiere -> "Premiere"
        FanartAction.Trailer -> "Trailer"
        FanartAction.Details -> "Details"
        FanartAction.Keep -> if (card != null && actions.inList(card)) "In your library" else "Add to library"
        FanartAction.More -> "More"
        null -> ""
    }
    fun openPage() {
        val of = card ?: return
        setIndex(index)
        if (of is ShelfCard.Folder || FanartRules.isPlaylist(of)) {
            openDetails(of)
            return
        }
        action = 0
        goPlace(FanartPlace.Page)
    }
    fun openCard(of: ShelfCard) {
        // Committing a fallback selection makes it the new anchor.
        if (of.stableId() == card?.stableId()) setIndex(index)
        // Something started is played at once; anything else shows its page first. A page of rows is one step on already.
        if (single != null) openDetails(of) else if (of is ShelfCard.Progress) onContinueWatchingClick?.invoke(of.item) else openPage()
    }
    fun longPress(of: ShelfCard) {
        when (of) {
            is ShelfCard.Meta -> onPosterLongClick?.invoke(of.item)
            is ShelfCard.Progress -> onContinueWatchingLongPress?.invoke(of.item)
            is ShelfCard.Folder -> Unit
        }
    }
    /** Plays [of] straight away; a series has its episodes on its page. */
    fun playNow(of: ShelfCard) {
        if (of is ShelfCard.Meta && FanartRules.kindOf(of) == FanartKind.Series) openDetails(of, pageSeen = true) else {
            Premiere.forget()
            actions.play?.invoke(of)
        }
    }
    fun act() {
        val of = card ?: return
        setIndex(index)
        when (pageActions.getOrNull(actionIndex)) {
            FanartAction.Premiere -> {
                if (of is ShelfCard.Meta) Premiere.ask(of.item.id, of.item.name)
                actions.play?.invoke(of)
            }
            FanartAction.Play -> playNow(of)
            FanartAction.Trailer -> actions.trailer?.invoke(of)
            FanartAction.Details -> openDetails(of, pageSeen = true)
            FanartAction.Keep -> actions.addToList?.invoke(of)
            FanartAction.More -> longPress(of)
            null -> Unit
        }
    }
    fun openWord(w: FanartWord) {
        val k = w.kind
        if (k != null) enterKind(k) else onWord(w)
    }

    // Marked as watched while this screen is up: the slash strikes the title. What was watched before is not struck.
    val seenBefore = remember { watchedFilter }
    val struck = remember(watchedFilter, cards) {
        if (watchedFilter === seenBefore) emptySet() else cards.filterIsInstance<ShelfCard.Meta>()
            .filter { watchedFilter.isWatched(it.item.type, it.item.id) && !seenBefore.isWatched(it.item.type, it.item.id) }.mapTo(HashSet()) { it.stableId() }
    }

    var toast by remember { mutableStateOf("") }
    var toastTurn by remember { mutableIntStateOf(0) }
    var toastUp by remember { mutableStateOf(false) }
    LaunchedEffect(toastTurn) {
        if (toastTurn == 0) return@LaunchedEffect
        toastUp = true
        delay(FanartMotion.TOAST_MS)
        toastUp = false
    }
    fun nextView() {
        val next = FanartView.entries[FanartRules.wrap(settings.view.ordinal + 1, FanartView.entries.size)]
        FanartSettingsRepository.setView(next)
        toast = next.label
        toastTurn++
    }
    fun changeRow(delta: Int) {
        if (rows.size <= 1) return
        val to = if (single?.wraps == false) FanartRules.clamp(rowIndex + delta, rows.size) else FanartRules.wrap(rowIndex + delta, rows.size)
        cuts.start(scope, FanartCutKind.Slash, if (delta > 0) 1 else -1)
        goRow(rows[to].key)
    }
    fun moveCard(delta: Int) {
        val to = FanartRules.clamp(index + delta, cards.size)
        // The end of the list gives a little and takes it back.
        if (to == index) moving.list?.kick(PUSH * if (delta > 0) 1f else -1f) else {
            cuts.plan(FanartCutKind.Depth, if (delta > 0) 1 else -1)
            setIndex(to)
        }
    }

    fun arrows(dx: Int, dy: Int) {
        when (place) {
            FanartPlace.Menu -> if (dx != 0) { cuts.plan(FanartCutKind.Slash, dx); setWord(wordIndex + dx) } else if (dy > 0) openWord(word)
            FanartPlace.Page -> if (dx != 0) { stepDir = dx; action = actionIndex + dx } else moveCard(dy).also { action = 0 }
            FanartPlace.Browse -> if (about != null) {
                if (dx != 0) changeRow(dx)
                else if (dy > 0 && !aboutScroll.canScrollForward) changeRow(1)
                else scope.launch { aboutScroll.animateScrollBy(dy * aboutScroll.viewportSize * 0.6f, tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease)) }
            } else when (settings.view) {
                FanartView.List, FanartView.LowList, FanartView.Billboard -> if (dy != 0) moveCard(dy) else changeRow(dx)
                FanartView.Strip -> if (dx != 0) moveCard(dx) else changeRow(dy)
                FanartView.Grid -> {
                    val to = FanartRules.gridMove(index, dx, dy, cards.size)
                    if (to != null) { cuts.plan(FanartCutKind.Depth, if (to > index) 1 else -1); setIndex(to) } else changeRow(dy)
                }
            }
        }
    }
    fun back(): Boolean = when (place) {
        FanartPlace.Page -> true.also { goPlace(FanartPlace.Browse) }
        FanartPlace.Browse -> if (single != null) true.also { single.onBack() } else true.also {
            cuts.plan(FanartCutKind.Dive)
            setWord(words.indexOfFirst { it.kind == kind }.coerceAtLeast(0))
            goPlace(FanartPlace.Menu)
        }
        FanartPlace.Menu -> false
    }

    // ---- The names at the edges: a moment without a key, and they say where the arrows go. ----
    var typed by remember { mutableIntStateOf(0) }
    var pointing by remember { mutableStateOf(false) }
    val still = !idle && !trailer.showing && !covered
    LaunchedEffect(typed, place, rowId, index, actionIndex, settings.view, still) {
        pointing = false
        if (!still) return@LaunchedEffect
        delay(FanartEdgeRules.AFTER_MS)
        pointing = true
    }

    // ---- Keys. ----
    val root = remember { FocusRequester() }
    var enterAt by remember { mutableStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    var backDown by remember { mutableStateOf(false) }
    val wakePress = remember { FanartWakePress<Key>() }
    // OK is held: a line under the title fills until what holding does happens.
    val holding = remember { Animatable(0f) }
    LaunchedEffect(enterAt != 0L && !held) {
        if (enterAt != 0L && !held && place == FanartPlace.Browse) {
            delay(HOLD_SHOWS_MS)
            holding.animateTo(1f, tween((FanartMotion.HOLD_MS - HOLD_SHOWS_MS).toInt(), easing = LinearEasing))
        } else {
            holding.animateTo(0f, tween(180))
        }
    }
    fun enter() {
        when (place) {
            FanartPlace.Menu -> openWord(word)
            FanartPlace.Browse -> if (about != null) changeRow(1) else card?.let(::openCard)
            FanartPlace.Page -> act()
        }
    }
    fun hold() {
        if (single != null) card?.let(::longPress) else if (place == FanartPlace.Browse) openPage() else if (place == FanartPlace.Page) card?.let(::longPress)
    }
    fun onKey(event: KeyEvent): Boolean {
        val nav = event.navigationKey()
        val down = event.type == KeyEventType.KeyDown
        // A held wake-only key can generate repeated down events. Consume the entire
        // press, not just its release, so it cannot accidentally open/play a title.
        if (wakePress.consume(event.key, down)) {
            if (!down) {
                enterAt = 0L
                held = false
                backDown = false
            }
            return true
        }
        if (idle || trailer.showing) {
            // An arrow brings the words back and does its work at once (Nick, Dec 26). Any other key only wakes: OK must not start
            // what is not named on the screen. Over a trailer every key only takes it away.
            val moves = !trailer.showing && nav in FanartArrows
            if (down) {
                wake()
                if (!moves) wakePress.begin(event.key)
            }
            if (!moves || !down) return true
        }
        input++
        if (down) {
            typed++
            // At once, so that they leave with the words they had.
            pointing = false
        }
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) {
                // From the Home line Back is the app's own.
                if (place == FanartPlace.Menu) return false
                backDown = true
            } else if (backDown) {
                backDown = false
                back()
            } else {
                return false
            }
            return true
        }
        if (nav == Key.Enter || nav == Key.NumPadEnter) {
            val now = System.currentTimeMillis()
            if (down) {
                if (enterAt == 0L) {
                    enterAt = now
                    held = false
                } else if (!held && now - enterAt >= FanartMotion.HOLD_MS) {
                    held = true
                    hold()
                }
            } else if (enterAt != 0L) {
                val long = now - enterAt >= FanartMotion.HOLD_MS
                enterAt = 0L
                if (!held) if (long && place != FanartPlace.Menu) hold() else enter()
            }
            return true
        }
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed || nav !in FanartKeys) return false
        if (!down) return true
        when (nav) {
            Key.DirectionLeft -> arrows(-1, 0)
            Key.DirectionRight -> arrows(1, 0)
            Key.DirectionUp -> arrows(0, -1)
            Key.DirectionDown -> arrows(0, 1)
            Key.I -> if (place == FanartPlace.Browse && single == null) openPage()
            else -> if (place == FanartPlace.Browse) nextView()
        }
        return true
    }

    // The keyboard comes back here when a page, the player or a dialog closes. Without this only an arrow or OK found its way
    // (KeyLayers' fallback), and Back did nothing after a title's full page.
    LaunchedEffect(covered) {
        enterAt = 0L
        held = false
        backDown = false
        wakePress.clear()
        if (covered) return@LaunchedEffect
        repeat(FOCUS_TRIES) {
            delay(40)
            if (root.requestFocusLogged()) return@LaunchedEffect
        }
    }

    // ---- The phone's mirror (RemoteShelfHome): the two lists are its tabs. ----
    val phoneScreen = remember(rowsOf, kind, rowIndex, cards, index, picture, nowMinute, covered, place == FanartPlace.Page) {
        if (covered || single != null) null else RemoteShelfHomeRules.screen(
            mode = if (place == FanartPlace.Page) RemoteShelfHomeScreen.INFO else RemoteShelfHomeScreen.BROWSE,
            tabs = FanartKind.entries.map { ShelfTab(it.name, it.title, ShelfTabKind.Home, rowsOf[it].orEmpty()) },
            tab = ShelfTab(kind.name, kind.title, ShelfTabKind.Home, rows),
            rowIndex = rowIndex,
            cards = cards,
            cardIndex = index,
            viewMode = ShelfViewMode.Posters,
            artUrl = picture?.url,
            nowMinute = nowMinute,
        )
    }
    // A page of rows has no mirror; it must not take Home's away either.
    LaunchedEffect(phoneScreen) { if (single == null) RemoteShelfHome.publish(phoneScreen) }
    DisposableEffect(Unit) { onDispose { if (single == null) RemoteShelfHome.publish(null) } }
    // A lambda through rememberUpdatedState, never a reference to a local fun (see ShelfHome.phoneAction).
    val onPhone by rememberUpdatedState<(RemoteShelfHomeAction) -> Unit>({ asked ->
        wake()
        if (place == FanartPlace.Menu) {
            if (rowKey == null) rowKey = rows.firstOrNull()?.key
            goPlace(FanartPlace.Browse)
        }
        fun named(i: Int?, title: String?): ShelfCard? {
            val at = RemoteShelfHomeRules.target(cards.map { it.title() }, index, i, title) ?: return null
            setIndex(at)
            return cards[at]
        }
        when (asked) {
            is RemoteShelfHomeAction.Move -> moveCard(asked.delta)
            is RemoteShelfHomeAction.Pick -> if (asked.index in cards.indices) setIndex(asked.index)
            is RemoteShelfHomeAction.Row -> changeRow(asked.delta)
            is RemoteShelfHomeAction.Play -> named(asked.index, asked.title)?.let { of ->
                if (of is ShelfCard.Progress) onContinueWatchingClick?.invoke(of.item) else openDetails(of)
            }
            is RemoteShelfHomeAction.Info -> named(asked.index, asked.title)?.let { of ->
                if (of is ShelfCard.Folder || FanartRules.isPlaylist(of)) openDetails(of) else {
                    action = 0
                    goPlace(FanartPlace.Page)
                }
            }
            RemoteShelfHomeAction.View -> nextView()
            RemoteShelfHomeAction.Shelves -> goPlace(FanartPlace.Menu)
            is RemoteShelfHomeAction.PickShelf -> FanartKind.entries.firstOrNull { it.name == asked.tabId }?.let { k ->
                kind = k
                memory.kind = k
                goRow(asked.shelfKey)
                goPlace(FanartPlace.Browse)
            }
        }
    })
    LaunchedEffect(Unit) { if (single == null) RemoteShelfHome.actions.collect { onPhone(it) } }

    // ---- The phone's pad (RemotePad): Up and Down are always the titles there, Left and Right the rows. ----
    val onHome = single == null && setting === HomeSetting
    val padScreen = if (covered || cards.isEmpty() && place != FanartPlace.Menu && about == null) null else {
        val names = rows.map { it.title }
        val heading = single?.title ?: if (onHome) kind.title else "Discover"
        when (place) {
            FanartPlace.Menu -> RemotePadScreen(
                place = "", heading = "Nuvio", title = word.label, art = picture?.url,
                left = RemotePadRules.beside(words.map { it.label }, wordIndex, -1, wraps = true),
                right = RemotePadRules.beside(words.map { it.label }, wordIndex, 1, wraps = true),
            )
            else -> RemotePadScreen(
                place = if (!onHome) "" else if (shelf?.source == ShelfSource.ContinueWatching) RemotePlace.Continue.wire
                else if (kind == FanartKind.Films) RemotePlace.Films.wire else RemotePlace.Series.wire,
                heading = heading, row = shelf?.title.orEmpty(),
                title = about?.name ?: card?.title().orEmpty(), facts = RemotePadRules.facts(facts), art = picture?.url,
                up = cards.getOrNull(index - 1)?.title(), down = cards.getOrNull(index + 1)?.title(),
                left = if (place == FanartPlace.Page) null else RemotePadRules.beside(names, rowIndex, -1, wraps = single?.wraps != false),
                right = if (place == FanartPlace.Page) null else RemotePadRules.beside(names, rowIndex, 1, wraps = single?.wraps != false),
                index = index, count = cards.size,
                key = when {
                    place == FanartPlace.Page -> actionLabel(pageActions.getOrNull(actionIndex))
                    about != null || card is ShelfCard.Folder || actions.play == null -> "Open"
                    else -> actionLabel(FanartAction.Play)
                },
            )
        }
    }
    RemotePadMirror(padScreen) { asked ->
        wake()
        when (asked) {
            RemotePadDo.Up, RemotePadDo.Down -> (if (asked == RemotePadDo.Up) -1 else 1).let { dy ->
                if (place == FanartPlace.Browse && about == null) moveCard(dy) else arrows(0, dy)
            }
            RemotePadDo.Left, RemotePadDo.Right -> (if (asked == RemotePadDo.Left) -1 else 1).let { dx ->
                if (place == FanartPlace.Browse) changeRow(dx) else arrows(dx, 0)
            }
            RemotePadDo.Ok -> enter()
            RemotePadDo.Hold -> if (place != FanartPlace.Menu) hold()
            RemotePadDo.Go -> {
                val of = card
                if (place != FanartPlace.Browse || about != null || of == null || of is ShelfCard.Folder || actions.play == null) enter()
                else playNow(of)
            }
            RemotePadDo.Wake -> Unit
        }
    }
    // A place the phone asked for: it waits here until Home is up and its rows are in.
    val askedPlace by RemotePad.asked.collectAsStateWithLifecycle()
    LaunchedEffect(askedPlace, covered, rowsOf.values.any { it.isNotEmpty() }) {
        val to = askedPlace ?: return@LaunchedEffect
        if (!onHome || covered || rowsOf.values.all { it.isEmpty() }) return@LaunchedEffect
        RemotePad.take()
        wake()
        when (to) {
            RemotePlace.Films -> enterKind(FanartKind.Films, past = true)
            RemotePlace.Series -> enterKind(FanartKind.Series, past = true)
            RemotePlace.Continue -> {
                val started = FanartKind.entries.map { k -> rowsOf[k].orEmpty().firstOrNull { it.source == ShelfSource.ContinueWatching } }
                val newest = continueWatching.firstOrNull()?.let { FanartRules.kindOf(ShelfCard.Progress(it))?.ordinal }
                val open = place != FanartPlace.Menu && shelf?.source == ShelfSource.ContinueWatching
                val k = FanartKind.entries[RemotePadRules.continueKind(open, kind.ordinal, newest, started.map { it != null })]
                enterKind(k)
                started[k.ordinal]?.let { goRow(it.key) }
            }
            else -> Unit
        }
    }

    // ---- Drawing. ----
    // No words: the gallery, or a trailer.
    val quiet = idle || trailer.showing
    val flat = place == FanartPlace.Browse && !settings.view.words && !quiet && about == null
    @Composable
    fun fade(on: Boolean, label: String): FanartAlpha {
        val ms = if (trailer.showing) FanartTrailerRules.LIGHTS_OUT_MS else if (idle) FanartMotion.IDLE_FADE_MS else FanartMotion.FADE_MS
        return fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(ms, easing = LinearEasing), label = label))
    }
    // The page opens out of the row, which stays under it: Back is the same movement the other way.
    val menuAlpha = fade(place == FanartPlace.Menu && !idle, "fanartMenu")
    val browseAlpha = fade(place != FanartPlace.Menu, "fanartBrowse")
    val quietAlpha = fade(quiet, "fanartQuiet")
    val opening = rememberFanartGlide(if (place == FanartPlace.Page) 1f else 0f, pull = FanartMotion.OPEN_PULL)
    val openAlpha = remember(opening) { FanartAlpha { opening.value.let { if (it < 0.003f) 0f else if (it > 0.997f) 1f else it } } }
    val flatAlpha = fade(flat, "fanartFlat")
    val idleAlpha = fade(idle, "fanartIdle")
    val toastAlpha = fade(toastUp && !quiet, "fanartToast")
    val darkAlpha = fade(trailer.showing, "fanartLightsOut")
    val listMotion = remember(opening, quietAlpha, holding) {
        FanartListMotion(open = { openAlpha.value }, quiet = { quietAlpha.value }, held = { holding.value }, struck = { it in moving.struck })
    }
    SideEffect { moving.struck = struck }

    var wheel by remember { mutableStateOf(0f) }
    var pointer by remember { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { ShelfHomeMemory.homeBounds = it.boundsInWindow() }
            .drawWithContent {
                val wanted = snapshot.serial
                homeLayer.record { this@drawWithContent.drawContent() }
                drawLayer(homeLayer)
                val pending = snapshot.pending
                if (wanted > 0 && pending != null && !pending.isCompleted) {
                    pending.complete(ShelfSnapshots(art = pictureOf(artLayer), whole = pictureOf(homeLayer)))
                }
            }
            .background(FanartInk.Dark)
            .keyLayer("FanartHome", active = true) { root.requestFocusLogged() }
            .focusGroup()
            .focusRequester(root)
            .onPreviewKeyEvent(::onKey)
            .onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
            .focusable()
            .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
                val at = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                val before = pointer
                pointer = at
                // Compose also sends a move when the layout under a still pointer changes.
                if (before != null && (abs(at.x - before.x) > 2f || abs(at.y - before.y) > 2f)) wake()
            }
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
                if (quiet) event.changes.forEach { it.consume() }
                wake()
                root.requestFocusLogged()
            }
            .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Main) { event ->
                val was = quiet
                wake()
                if (was) return@onPointerEvent
                wheel += event.changes.sumOf { (it.scrollDelta.y + it.scrollDelta.x).toDouble() }.toFloat()
                if (abs(wheel) >= 1f) {
                    val step = if (wheel > 0) 1 else -1
                    wheel = 0f
                    if (place == FanartPlace.Menu) setWord(wordIndex + step) else moveCard(step)
                }
            },
    ) {
        // The whole look is drawn on a 1920-wide page, whatever the screen's own scale.
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(density) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                Box(
                    Modifier.fillMaxSize().drawWithContent {
                        artLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(artLayer)
                    },
                ) {
                    FanartArt(
                        picture, Modifier.fillMaxSize().onSizeChanged { artSize = it.width to it.height },
                        drift = { drift.value }, near = { openAlpha.value }, cuts = cuts, bare = bare,
                        onFailed = { url -> if (ownArt?.picture?.url == url) missingArt = missingArt + url },
                    ) { url, painter -> ShelfHomeMemory.shownArtPainter = url to painter }
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - brightness }.background(FanartInk.Dark))
                }
                if (flatAlpha > 0f) Box(Modifier.fillMaxSize().alpha(flatAlpha).background(palette.page))

                if (browseAlpha > 0f) {
                    val listRows = remember(cards, facts, index, single) {
                        cards.mapIndexed { i, c -> FanartRow(c.stableId(), c.title(), if (i == index) facts else pageFacts(c) ?: FanartRules.facts(c), faint = (c as? ShelfCard.Meta)?.let { single?.dim?.invoke(it.item) } == true, share = FanartEdgeRules.share(c)) }
                    }
                    val frame = BrowseFrame(
                        rowId, settings.view, rowIndex, cards, listRows, index, folder?.isLoading == true,
                        title = single?.title ?: kind.title, shelf = shelf?.title, facts = facts, ends = ends, about = about != null,
                    )
                    // The slash uncovers the next row: the words of both are there until it has passed.
                    FanartCutHost(frame, key = rowId to settings.view, cutter = cuts, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = FanartCutRules.unit(browseAlpha.value * 2f - 1f) }) { shown ->
                        val live = shown.rowId == rowId
                        val position = rememberFanartPosition(shown.index, shown.rowId)
                        if (live) SideEffect { moving.list = position }
                        fun tap(i: Int) {
                            if (!live || place != FanartPlace.Browse || i !in cards.indices) return
                            if (i == index) openCard(cards[i]) else {
                                cuts.plan(FanartCutKind.Depth, if (i > index) 1 else -1)
                                setIndex(i)
                            }
                        }
                        fun menu(i: Int) {
                            if (live && place == FanartPlace.Browse) cards.getOrNull(i)?.let(::longPress)
                        }
                        val overArt = shown.view.words || shown.about
                        // A list parts and falls silent word by word; the flat views do it as one.
                        Box(if (overArt && !shown.about) Modifier.fillMaxSize() else Modifier.fillMaxSize().graphicsLayer { alpha = (1f - openAlpha.value) * (1f - quietAlpha.value) }) {
                            when {
                                single?.about != null && shown.rowId == memory.rowId(kind, FanartPageRules.ABOUT_KEY) -> FanartAboutPane(single.about, aboutScroll, height)
                                shown.cards.isEmpty() -> FanartText(
                                    if (shown.loading) "Loading" else setting.empty(kind),
                                    52, FontWeight.ExtraLight, if (shown.view.words) FanartInk.Light else palette.text,
                                    Modifier.align(Alignment.Center).graphicsLayer { alpha = 1f - quietAlpha.value },
                                )
                                shown.view.words -> FanartList(shown.rows, position, { tap(it) }, { menu(it) }, Modifier.fillMaxSize(), listMotion, listPlace(shown.view, height))
                                shown.view == FanartView.Strip -> FanartStrip(shown.cards, position, palette, { tap(it) }, { menu(it) }, Modifier.fillMaxSize())
                                shown.view == FanartView.Grid -> FanartGrid(shown.cards, shown.index, shown.rowId, height, { tap(it) }, { menu(it) })
                                else -> FanartBillboard(
                                    shown.cards.getOrNull(shown.index), picture, if (palette.light) palette.text else accent, palette, height,
                                    shown.facts, story, { drift.value }, onTap = { tap(shown.index) },
                                )
                            }
                        }
                        val ink = if (overArt) FanartInk.Light else palette.text
                        val lift = overArt
                        Box(Modifier.fillMaxSize().graphicsLayer { alpha = FanartCutRules.unit(1f - openAlpha.value * 3f) * FanartCutRules.unit(1f - quietAlpha.value * 2f) }) {
                            // Where we are, top left: "Films / Continue watching"; the grid names its title there instead.
                            Row(Modifier.offset(60.dp, 58.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                val focused = shown.cards.getOrNull(shown.index)
                                if (shown.view == FanartView.Grid && focused != null && !shown.about) {
                                    Box(Modifier.size(6.dp, 52.dp).background(FanartInk.Accent))
                                    FanartText(focused.title(), 48, FontWeight.Black, ink, Modifier.widthIn(max = 760.dp))
                                    FanartFacts(shown.facts, 36, FontWeight.Light, ink, lead = true)
                                } else if (shown.view != FanartView.Billboard || shown.about || single != null) {
                                    FanartText(shown.title, 40, FontWeight.Black, ink, shadow = lift)
                                    if (shown.shelf != null) FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = lift)
                                    FanartText(shown.shelf.orEmpty(), 40, FontWeight.Light, ink, Modifier.widthIn(max = 1000.dp), shadow = lift)
                                }
                            }
                            if (shown.view == FanartView.Grid && !shown.about) {
                                FanartText(shown.shelf.orEmpty(), 36, FontWeight.Light, ink, Modifier.align(Alignment.TopEnd).padding(top = 66.dp, end = 236.dp).widthIn(max = 520.dp))
                            }
                            if (shown.view.words && shown.ends != null && !shown.about) {
                                FanartEnds("Ends at", shown.ends, Modifier.align(Alignment.BottomEnd).padding(end = 60.dp, bottom = 38.dp))
                            }
                        }
                    }
                }

                if (menuAlpha > 0f) {
                    val at = rememberFanartPosition(wordIndex, Unit)
                    val middle = remember { mutableFloatStateOf(0f) }
                    if (word == FanartWord.New || word == FanartWord.Setup) FanartUnderWord(middle, Modifier.align(Alignment.CenterStart).offset(y = 92.dp).fillMaxWidth().alpha(menuAlpha)) {
                        FanartText(if (word == FanartWord.Setup) "Add-ons, Live TV, the cinema and your colour" else com.nuvio.app.features.show.ShowRules.count(showNews.count), 40, FontWeight.Light, FanartInk.Light, shadow = true)
                    }
                    FanartHomeLine(
                        words, at, middle = middle,
                        onWord = { i -> if (i == wordIndex) openWord(words[i]) else { cuts.plan(FanartCutKind.Slash, if (i > wordIndex) 1 else -1); setWord(i) } },
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            // Gone before the row shows: the two stand in the same place.
                            alpha = FanartCutRules.unit(menuAlpha.value * 2f - 1f)
                            // Opening a word goes into it.
                            val s = if (place == FanartPlace.Menu || idle) 1f else 1f + 0.12f * (1f - menuAlpha.value)
                            scaleX = s
                            scaleY = s
                        },
                    )
                }

                if ((place == FanartPlace.Page || openAlpha > 0f) && card != null) {
                    FanartTitlePage(
                        text = FanartPageText(
                            title = card.title(),
                            facts = FanartRules.pageFacts(
                                year = ShelfFrameRules.year(card) ?: ShelfFrameRules.year(details?.releaseInfo),
                                genre = (card as? ShelfCard.Meta)?.item?.genres?.firstOrNull() ?: details?.genres?.firstOrNull(),
                                ageRating = (card as? ShelfCard.Meta)?.item?.ageRating ?: details?.ageRating,
                                minutes = minutes,
                                episode = (card as? ShelfCard.Progress)?.let { FanartRules.facts(it).firstOrNull()?.takeIf { f -> f.startsWith("S") } },
                            ),
                            stars = FanartRules.stars((card as? ShelfCard.Meta)?.item?.imdbRating ?: details?.imdbRating),
                            story = story.orEmpty(),
                            ends = ends,
                            share = FanartEdgeRules.share(card),
                        ),
                        action = actionLabel(pageActions.getOrNull(actionIndex)),
                        several = pageActions.size > 1,
                        onAction = { if (place == FanartPlace.Page) act() },
                        onStep = { stepDir = it; action = actionIndex + it },
                        modifier = Modifier.graphicsLayer { alpha = 1f - quietAlpha.value },
                        open = { openAlpha.value },
                        fromSize = if (settings.view.words && about == null) fanartHeavy(card.title()) else 0,
                        fromMiddle = listPlace(settings.view, height).middle,
                        stepDir = stepDir,
                    )
                }

                // The gallery names what it shows, small.
                if (idleAlpha > 0f && place == FanartPlace.Browse) {
                    FanartText(artCard?.title().orEmpty(), 40, FontWeight.Black, FanartInk.Light, Modifier.align(Alignment.BottomStart).padding(start = 60.dp, bottom = 56.dp).alpha(idleAlpha), shadow = true)
                }
                // Strip changes its row with Up and Down; Grid does so only from its first and last line, so it names nothing.
                val upDown = place == FanartPlace.Browse && settings.view == FanartView.Strip && about == null
                val edges = when {
                    place == FanartPlace.Page -> FanartEdgeRules.beside(pageActions.map { actionLabel(it) }, actionIndex)
                    place == FanartPlace.Browse && (settings.view != FanartView.Grid || about != null) -> FanartEdgeRules.beside(rows.map { it.title }, rowIndex, single?.wraps != false)
                    else -> FanartEdgeNames(null, null)
                }
                FanartEdges(
                    edges, on = pointing && still && !toastUp, upDown = upDown, height = height,
                    // Billboard's foot is over its picture.
                    ink = if (flat && settings.view != FanartView.Billboard) palette.text else FanartInk.Light, shadow = !flat || settings.view == FanartView.Billboard,
                    onStep = { by -> if (upDown) arrows(0, by) else arrows(by, 0) },
                )

                val clockInk = if (flat) palette.text else FanartInk.Light
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(IntrinsicClock.dp), contentAlignment = Alignment.TopEnd) {
                    FanartClock(nowMinute, clockInk, shadow = !flat)
                }
                if (toastAlpha > 0f) {
                    FanartText(toast, 40, FontWeight.Black, if (flat) palette.text else FanartInk.Light, Modifier.align(Alignment.BottomStart).padding(start = 60.dp, bottom = 50.dp).alpha(toastAlpha), shadow = !flat)
                }
                FanartCutLines(cuts)
                if (darkAlpha > 0f) Box(Modifier.fillMaxSize().alpha(darkAlpha).background(FanartInk.Dark))
            }
        }
        // fork:fanart-mini - the trailer is a native window: it would stand over the music's own pages, and take the keys back.
        val miniOpen by com.nuvio.app.features.music.MusicPlayback.miniOpen.collectAsStateWithLifecycle()
        val stageOpen by com.nuvio.app.features.music.MusicPlayback.nowPlayingOpen.collectAsStateWithLifecycle()
        val musicOver = miniOpen || stageOpen
        FanartTrailer(
            state = trailer,
            card = card,
            on = extras.trailers,
            still = place == FanartPlace.Browse && !covered && !idle && !leaving && !musicOver,
            sound = extras.trailerSound,
            input = input,
            // The gallery takes over: the words do not jump back in.
            onEnded = { idle = true },
            onPointer = { wake() },
            onGone = { if (!musicOver) root.requestFocusLogged() },
        )
    }
}

/** [layer] as a bitmap, during the frame that has just recorded it (never later: see ShelfHome's snapshotRequest). Null on any failure. */
internal fun DrawScope.pictureOf(layer: GraphicsLayer): ImageBitmap? {
    val w = layer.size.width
    val h = layer.size.height
    if (w <= 0 || h <= 0) return null
    return runCatching {
        ImageBitmap(w, h).also { image ->
            CanvasDrawScope().draw(this, layoutDirection, Canvas(image), Size(w.toFloat(), h.toFloat())) { drawLayer(layer) }
        }
    }.getOrNull()
}

private const val MAX_TRIES = 4
private const val RECORD_WAIT_MS = 350L
private const val PAGE_BRIGHTNESS = 0.38f
/** Still this long before what lies beside is looked up and decoded. */
private const val NEXT_WAIT_MS = 250L
/** The end of a list: rows a second. */
private const val PUSH = 5f
/** A press shorter than this shows no line. */
private const val HOLD_SHOWS_MS = 150L

/** What the drawing and the keys tell each other without a composition. */
private class FanartMoving {
    var list: FanartGlide? = null
    var struck: Set<String> by mutableStateOf(emptySet())
}
/** Room for the clock at its widest. */
private const val IntrinsicClock = 220

/** Goes where the word says, the way a click on the app bar does. */
internal fun openFanartWord(word: FanartWord) {
    val entry: NavBarEntry? = word.entry
    when {
        entry != null -> NavBarNavigation.request(entry)
        word == FanartWord.Settings -> PanelRingController.go(PanelRingSlot.Settings)
        word == FanartWord.Morning -> Morning.openFront()
        word == FanartWord.New -> com.nuvio.app.features.show.Show.openNews()
        word == FanartWord.Setup -> com.nuvio.app.features.show.Show.openSetup()
    }
}
