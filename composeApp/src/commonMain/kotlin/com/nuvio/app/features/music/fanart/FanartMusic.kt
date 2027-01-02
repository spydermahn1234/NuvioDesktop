// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.home.fanart.FanartArrows
import com.nuvio.app.features.home.fanart.minus
import com.nuvio.app.features.remote.RemotePlace
import com.nuvio.app.features.remote.RemotePadScreen
import com.nuvio.app.features.remote.RemotePadRules
import com.nuvio.app.features.remote.RemotePadMirror
import com.nuvio.app.features.remote.RemotePadDo
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.alpha
import com.nuvio.app.features.home.fanart.fanartAlpha
import com.nuvio.app.features.home.fanart.FanartAlpha
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartList
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPalette
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRow
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.FanartUnderWord
import com.nuvio.app.features.home.fanart.FanartWordLine
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.music.ArtistFanartRepository
import com.nuvio.app.features.music.ArtistPictures
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicPlayMode
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicSearchEverything
import com.nuvio.app.features.music.MusicTabState
import com.nuvio.app.features.music.MusicTopBarSearch
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.defaultMusicCatalog
import com.nuvio.app.features.music.loadPlaylistQueue
import com.nuvio.app.features.music.home.HomeRunner
import com.nuvio.app.features.music.home.PlayHow
import com.nuvio.app.features.music.library.DiscoverSavedRecord
import com.nuvio.app.features.music.library.GenreQuery
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.MusicAccountShelves
import com.nuvio.app.features.music.library.addonLinks
import com.nuvio.app.features.music.library.from
import com.nuvio.app.features.music.library.withFrom
import com.nuvio.app.features.music.nebula.NebulaFound
import com.nuvio.app.features.music.nebula.NebulaMusicSource
import com.nuvio.app.features.music.nebula.nebulaAddons
import com.nuvio.app.features.music.library.MusicFrom
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicLibraryState
import com.nuvio.app.features.music.library.MusicPlayLog
import com.nuvio.app.features.music.library.MusicSearchHistory
import com.nuvio.app.features.music.library.MusicTagSource
import com.nuvio.app.features.music.library.PlayEntry
import com.nuvio.app.features.music.library.ShelfActions
import com.nuvio.app.features.music.library.ShelfItem
import com.nuvio.app.features.music.library.detectGenreQuery
import com.nuvio.app.features.music.library.lastPlayedByAlbum
import com.nuvio.app.features.music.library.libraryArtistsFor
import com.nuvio.app.features.music.library.pickGenreStation
import com.nuvio.app.features.music.library.playsByAlbum
import com.nuvio.app.features.music.library.rankTagArtists
import com.nuvio.app.features.music.library.shelfListenAgain
import com.nuvio.app.features.music.library.shelfMixes
import com.nuvio.app.features.music.booklet.cutAtSentence
import com.nuvio.app.features.music.library.artistFacts
import com.nuvio.app.features.music.playlist.ImportPlaylistDialog
import com.nuvio.app.features.music.playlist.MusicPlaylist
import com.nuvio.app.features.music.playlist.MusicPlaylistRepository
import com.nuvio.app.features.music.playlist.PlaylistPicker
import com.nuvio.app.features.music.playlist.asAlbum
import com.nuvio.app.features.music.playlist.toPlaylistTrack
import com.nuvio.app.features.music.year.YearEntry
import com.nuvio.app.features.music.year.YearStory
import com.nuvio.app.features.music.year.rememberYearCardShown
import com.nuvio.app.features.tonight.rememberTonightBright
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/*
 * fork:fanart-look - Music in the fan-art look (Nick, Dec 22 2026; approved mockup: canvas "Nuvio from scratch", page
 * "Music"). One line of words (Listen again / Albums / Artists / Playlists / Find) over the playing artist, then lists
 * over the art, a wall of covers, an album whose cover is as high as the screen, an artist's page and a search that any
 * letter starts. [FanartMusicScreen] wires it to the app; [FanartMusic] draws it and owns every key. The Stage (what is
 * playing) is FanartStage.kt.
 */

/** Where the user is. The tab's own lives as long as the app; an album or artist opened from elsewhere has its own. */
internal class FanartMusicState(start: MusicPlace) {
    val stack = mutableStateListOf(start)
    val place: MusicPlace get() = stack.last()
    /** The page a menu is over. */
    val under: MusicPlace get() = stack.lastOrNull { it !is MusicPlace.Menu } ?: MusicPlace.Front
    val at = mutableStateMapOf<String, Int>()
    /** What was in focus on each page, by its key: lists change order while they are open (what was just played goes first). */
    val anchors = HashMap<String, Pair<Int, String>>()
    var find by mutableStateOf("")
    var findOnLetters by mutableStateOf(true)
    /** The last thing done to the search was typing on a keyboard: Enter then means "search", not "this letter". */
    var findByKeys by mutableStateOf(false)
    var letter by mutableIntStateOf(0)
    /** The album page's word in focus: Songs, Notes or More. */
    var lens by mutableIntStateOf(0)

    fun index(of: MusicPlace = place): Int = at[of.key] ?: 0
    fun set(index: Int, of: MusicPlace = place) { at[of.key] = index }

    fun go(to: MusicPlace) {
        if (to == place) return
        if (to is MusicPlace.Album) lens = 0
        // A menu is done with once it leads somewhere.
        if (place is MusicPlace.Menu) at.remove(stack.removeAt(stack.lastIndex).key)
        stack += to
        while (stack.size > DEEPEST) stack.removeAt(1)
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        val left = stack.removeAt(stack.lastIndex)
        if (left is MusicPlace.Menu || left is MusicPlace.Album || left is MusicPlace.Artist || left is MusicPlace.Songs || left is MusicPlace.Read) at.remove(left.key)
        if (left is MusicPlace.Artist) at.remove("${left.key}^")
        if (left is MusicPlace.Details) at.keys.filter { it.startsWith("${left.key}#") }.forEach(at::remove)
        return true
    }

    /** The word a details page is on, and the row in focus under it: each word keeps its own. */
    fun detailLens(of: MusicPlace.Details): Int = at["${of.key}#"] ?: 0
    fun setDetailLens(of: MusicPlace.Details, lens: Int) { at["${of.key}#"] = lens }
    fun detailRow(of: MusicPlace.Details): Int = at["${of.key}#${detailLens(of)}"] ?: 0
    fun setDetailRow(of: MusicPlace.Details, row: Int) { at["${of.key}#${detailLens(of)}"] = row }

    /** The word over an artist's name that is in focus; -1: the covers. Somebody who is not in the library is met on "Add to the library". */
    fun artistWord(of: MusicPlace.Artist, saved: Boolean): Int = at["${of.key}^"] ?: if (saved) -1 else 0
    fun setArtistWord(of: MusicPlace.Artist, word: Int) { at["${of.key}^"] = word }

    /** Opens a details page's own menu, on the choice that is made already. */
    fun lines(of: MusicMenuTarget.Lines) {
        val menu = MusicPlace.Menu(of)
        go(menu)
        set(of.items.indexOfFirst { it.fact == MusicMenuTarget.NOW }.coerceAtLeast(0), menu)
    }

    fun search(text: String) {
        find = text
        set(0, MusicPlace.Find)
        anchors.remove(MusicPlace.Find.key)
        findOnLetters = text.isEmpty()
        if (place != MusicPlace.Find) go(MusicPlace.Find)
    }

    private companion object { const val DEEPEST = 24 }
}

/** The Music tab's place, kept while the app runs, so coming back is where it was left. */
internal object FanartMusicMemory {
    val tab = FanartMusicState(MusicPlace.Front)
    /** The search key's last request that was answered: one made before the tab was on screen still counts. */
    var searchHandled = MusicTopBarSearch.focusRequests
}

/** One line of a menu. [sure]: it asks once more, in these words. [step]: Left and Right change it. [big]: a number to stand very large beside the list. */
internal class MusicMenuItem(val title: String, val fact: String? = null, val sure: String? = null, val stays: Boolean = false, val step: ((Int) -> Unit)? = null, val big: Int? = null, val run: () -> Unit) {
    // Stage actions keep a stable identity when their labels or availability change.
    var stageAction: StageAction? = null
        private set

    constructor(action: StageAction, title: String, fact: String? = null, stays: Boolean = false,
                step: ((Int) -> Unit)? = null, run: () -> Unit) :
        this(title, fact, stays = stays, step = step, run = run) {
        stageAction = action
    }
}

/** What the album page's list can do; the page fills it in, the keys read it. */
internal class MusicAlbumPage {
    var lines: List<MusicLine> = emptyList()
    var run: (Int) -> Unit = {}
    var hold: (Int) -> Unit = {}
    var retry: (() -> Unit)? = null
    /** Plays the album from where the page plays it (the addon's lossless copy, when that is chosen). */
    var start: ((shuffled: Boolean) -> Unit)? = null
}

private val ListAreas = listOf(ShelfToneArea(0.06f, 0.15f, 0.75f, 0.95f, 0f), ShelfToneRules.CLOCK)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartMusic(
    state: FanartMusicState,
    library: MusicLibraryState,
    entries: List<PlayEntry>,
    account: MusicAccountShelves.State,
    playlists: List<MusicPlaylist>,
    catalog: MusicCatalog,
    player: MusicPlayer,
    onStage: () -> Unit,
    onEditPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Back past the first page; null on the tab, where the app's own Back takes over. */
    onExit: (() -> Unit)? = null,
    year: Int? = null,
    artOf: suspend (String, LibraryArtist?, Set<String>) -> ArtistPictures? = ::musicArtOf,
    allArtOf: suspend (String, LibraryArtist?) -> List<String> = ::allMusicArtOf,
) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val settings by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    val palette = if (settings.light) FanartPalette.Day else FanartPalette.Oled
    val covered = LocalScreenCovered.current
    val scope = rememberCoroutineScope()
    val playing by player.state.collectAsStateWithLifecycle()
    val place = state.place
    val under = state.under

    // ---- What there is to show. ----
    val wall by produceState<List<MusicCoverAlbum>?>(null, library.artists, entries) {
        value = withContext(Dispatchers.Default) { FanartMusicRules.wall(library.artists, lastPlayedByAlbum(entries)) }
    }
    val artists by produceState<List<MusicCoverArtist>?>(null, library.artists, entries) {
        value = withContext(Dispatchers.Default) { FanartMusicRules.artists(library.artists, entries) }
    }
    val again = remember(entries, account.home) {
        FanartMusicRules.again(entries, shelfListenAgain(account.home).map { MusicSourceList(it.playlistId, it.title, MusicSourceList.Kind.Account, it.thumbnailUrl) })
    }
    val lists = remember(playlists, account) {
        buildList {
            account.playlists.firstOrNull { it.playlistId == "LM" }?.let { add(MusicSourceList("LM", "Liked songs", MusicSourceList.Kind.Account, it.thumbnailUrl, note = "Every song with a heart, newest first")) }
            playlists.forEach { add(MusicSourceList(it.id, it.name, MusicSourceList.Kind.Local, it.covers.firstOrNull(), songs = it.tracks.size, note = "made here")) }
            shelfMixes(account.home).forEach { add(MusicSourceList(it.playlistId, it.title, MusicSourceList.Kind.Account, it.thumbnailUrl, note = it.subtitle)) }
            account.playlists.filter { it.playlistId != "LM" }.forEach { add(MusicSourceList(it.playlistId, it.title, MusicSourceList.Kind.Account, it.thumbnailUrl, note = it.subtitle)) }
        }.distinctBy { it.id }.map(FanartMusicRules::listRow) +
            MusicRow("new", "New playlist", listOf("add songs to it from any menu"), null, null, MusicRow.Does.NewPlaylist) +
            MusicRow("import", "Import a playlist", listOf("from YouTube Music, Spotify, Apple Music or a list"), null, null, MusicRow.Does.ImportPlaylist)
    }
    val artistRows = remember(artists) { artists.orEmpty().map(FanartMusicRules::artistRow) }
    // fork:music-source - YouTube Music, the add-on or both; no such word without an add-on.
    val from = library.settings.from
    val hasAddon = remember(library.settings.addonLinks()) { nebulaAddons(library.settings.addonLinks()).isNotEmpty() }
    val front = remember(year, hasAddon) { FanartMusicRules.front(hasAddon, year != null) }
    val words = remember(front, year, from) {
        front.map { if (it == FanartMusicRules.Front.Year) "Your $year" else if (it == FanartMusicRules.Front.Source) "Source: ${from.short}" else it.label }
    }
    fun source(to: MusicFrom) {
        MusicLibraryRepository.updateSettings(MusicLibraryRepository.state.value.settings.withFrom(to))
        com.nuvio.app.core.prove.Prove.saw("set", "music_source ${to.name}") // fork:prove-it
    }

    // ---- The artist whose page is open. ----
    val artistPlace = (under as? MusicPlace.Artist)
    LaunchedEffect(artistPlace?.id) { artistPlace?.let { MusicLibraryRepository.openPreview(it.id, catalog) } }
    val openArtist = artistPlace?.let { library.artistOrPreview(it.id) }
    val shelf = remember(openArtist) { openArtist?.let(FanartMusicRules::everyVersion).orEmpty() }

    /** In the library, or on the way into it. */
    fun saved(id: String): Boolean = library.contains(id) || library.working.containsKey(id) && DiscoverMemory.deck.kept[id] == true
    fun addArtist(id: String, name: String) {
        if (saved(id)) return NuvioToastController.show("$name is in your library")
        DiscoverMemory.deck.kept[id] = true
        MusicLibraryRepository.add(id, catalog)
        NuvioToastController.show("$name is now in your library")
    }
    fun removeArtist(id: String, name: String) {
        DiscoverMemory.deck.kept[id] = false
        MusicLibraryRepository.remove(id)
        NuvioToastController.show("$name is no longer in the library")
    }
    val artistWord = artistPlace?.let { state.artistWord(it, saved(it.id)) } ?: -1

    val cuts = remember { FanartCutter() }
    // ---- Discover. ----
    val deck = DiscoverMemory.deck
    val discovering = under == MusicPlace.Discover
    val curator = DiscoverCurator.from(library.settings.discoverCurator)
    val experience = DiscoverExperience.from(library.settings.discoverExperience)
    val songVotes by com.nuvio.app.features.music.library.MusicLikedSongs.overrides.collectAsState()
    val likedArtists = remember(account.liked, songVotes, entries) {
        val accountLikes = account.liked.filter { songVotes[it.videoId] != false }.distinctBy { it.videoId }
        val knownIds = accountLikes.mapTo(HashSet()) { it.videoId }
        accountLikes.flatMap { it.artists }.map { it.name } +
            if (songVotes.values.none { it }) emptyList() else entries.asSequence()
                .filter { songVotes[it.videoId] == true && it.videoId !in knownIds }
                .distinctBy { it.videoId }.mapNotNull { it.artist }.toList()
    }
    LaunchedEffect(discovering, deck.levels.size, deck.revision, likedArtists, com.nuvio.app.features.profiles.ProfileRepository.activeProfileId) {
        if (!discovering) return@LaunchedEffect
        deck.open()
        deck.level?.let { deck.fill(it, likedArtists) }
    }
    val met = if (discovering) deck.find else null
    val metCard = if (discovering) deck.card else null
    val auditions = remember(metCard) { DiscoverExperienceRules.auditions(metCard?.songs) }
    val auditionAt = metCard?.let(deck::auditionSlot) ?: 0
    val crateHeard = remember(metCard, experience) { if (experience == DiscoverExperience.Crate) entries.mapNotNull { it.albumBrowseId }.toSet() else emptySet() }
    val crateList = remember(metCard, experience, crateHeard) {
        if (experience == DiscoverExperience.Crate) DiscoverExperienceRules.crate(metCard?.page, crateHeard) else emptyList()
    }
    val crateAt = metCard?.let { deck.crateSlot(it, crateList.size) } ?: 0
    val crate = crateList.getOrNull(crateAt)
    val crateRecord = crate?.let { DiscoverSavedRecord(it.browseId, it.title, metCard?.page?.name.orEmpty(), metCard?.id, it.year, it.thumbnailUrl) }
    var crateSaveFocus by remember(crate?.browseId, experience) { mutableStateOf(false) }
    val connectionLibrary = metCard?.let { library.artistOrPreview(it.id) }
    val connectionAnswer by produceState<Pair<String, DiscoverConnectionAnswer>?>(null, experience, metCard?.id, met?.mbid, connectionLibrary?.musicBrainzId, connectionLibrary?.channelMismatch) {
        val card = metCard
        if (experience != DiscoverExperience.Connection || card == null) { value = null; return@produceState }
        value = null
        value = card.id to DiscoverConnectionBook.load(card.page, connectionLibrary, met?.mbid)
    }
    val connectionLinks = if (experience == DiscoverExperience.Connection && connectionAnswer?.first == metCard?.id) {
        DiscoverExperienceRules.links(connectionAnswer?.second?.links.orEmpty(), deck.connectionPath(), library.settings.notForMe)
    } else emptyList()
    val connectionAt = (metCard?.let { deck.connectionAt[it.id] } ?: 0).coerceIn(0, connectionLinks.lastIndex.coerceAtLeast(0))
    val connectionStatus = when {
        metCard == null || connectionAnswer?.first != metCard.id -> DiscoverConnectionStatus.Loading
        connectionAnswer?.second?.status == DiscoverConnectionStatus.Found && connectionLinks.isEmpty() -> DiscoverConnectionStatus.Filtered
        else -> connectionAnswer?.second?.status ?: DiscoverConnectionStatus.Loading
    }
    // The current request must survive background re-ranking. Only restart lookahead when its keys change.
    suspend fun warmDiscover(find: DiscoverFind, current: Boolean) {
        if (current) deck.loadUntilAnswered(find, catalog) else deck.load(find, catalog)
        artOf(find.name, null, emptySet())
        if (experience == DiscoverExperience.Meet || experience == DiscoverExperience.Audition) deck.cards[find.key]?.let(deck::song)?.let { com.nuvio.app.features.music.LyricsRepository.forTrack(it.tracks.first(), null) }
    }
    LaunchedEffect(met?.key) { met?.let { warmDiscover(it, true) } }
    val nextDiscover = if (discovering && experience != DiscoverExperience.Connection) deck.level?.let { it.finds.drop(it.at + 1).take(2) }.orEmpty() else emptyList()
    LaunchedEffect(met?.key, nextDiscover.map { it.key }) {
        if (met == null) return@LaunchedEffect
        nextDiscover.forEachIndexed { n, find -> launch {
            delay(DISCOVER_AHEAD_MS * (n + 1))
            warmDiscover(find, false)
        } }
    }
    val sound = remember(player) { DiscoverSound(player) }
    val metSong = metCard?.let { if (experience == DiscoverExperience.Audition) auditionAt else deck.songs[it.id] ?: 0 }
    val listening = discovering && !covered && (experience == DiscoverExperience.Meet || experience == DiscoverExperience.Audition)
    LaunchedEffect(listening, metCard, metSong, experience) {
        if (!listening || metCard == null) return@LaunchedEffect
        // Going fast through them plays nothing on the way.
        delay(DISCOVER_WAIT_MS)
        deck.song(metCard, experience)?.let { song ->
            sound.play(song, previewMs = 24_000L.takeIf { experience == DiscoverExperience.Audition }, onOver = {
                if (deck.find == met) {
                    if (experience == DiscoverExperience.Audition && deck.auditionSlot(metCard) == auditionAt && auditionAt < auditions.lastIndex) deck.moveAudition(metCard, 1)
                    else if (!deck.step(1) && experience == DiscoverExperience.Audition) sound.leave()
                }
            })
        }
    }
    DisposableEffect(listening, sound) { onDispose { if (listening) sound.leave() } }
    fun deeper(name: String) {
        if (!discovering) {
            // From an artist's own page: a new row of its own, which Back leaves again.
            deck.open()
            deck.deeper(name, outside = true)
            state.go(MusicPlace.Discover)
        } else deck.deeper(name)
        cuts.plan(FanartCutKind.Dive)
    }
    fun discover(what: DiscoverDo) {
        val find = met ?: return
        val card = metCard
        when (what) {
            DiscoverDo.Next -> if (deck.step(1)) cuts.plan(FanartCutKind.Slash, 1)
            DiscoverDo.Deeper -> deeper(find.name)
            DiscoverDo.Another -> card?.let(deck::another)
            DiscoverDo.Keep -> when {
                card == null -> if (deck.wish(find, catalog)) NuvioToastController.show("${find.name} is added when YouTube Music answers")
                saved(card.id) -> deck.letGo(card)
                else -> deck.keep(card, catalog)
            }
        }
    }

    // ---- The songs of the list that is open. ----
    val songsPlace = under as? MusicPlace.Songs
    // Null while it is read; a list that cannot be read is empty.
    val openList by produceState<Pair<String, MusicAlbum?>?>(null, songsPlace?.source?.id, playlists) {
        val source = songsPlace?.source ?: return@produceState
        if (value?.first != source.id) value = null
        val read = when (source.kind) {
            MusicSourceList.Kind.Local -> playlists.firstOrNull { it.id == source.id }?.asAlbum()
            MusicSourceList.Kind.Account -> if (value?.second != null) return@produceState else loadPlaylistQueue(catalog, source.id, source.title, source.cover)
            MusicSourceList.Kind.Live -> if (value?.second != null) return@produceState else LiveVideos.load(catalog, source)
            else -> null
        }
        value = source.id to read
    }
    val listQueue = openList?.takeIf { it.first == songsPlace?.source?.id }
    val songRows = remember(listQueue) { listQueue?.second?.tracks?.let(FanartMusicRules::listSongs).orEmpty() }

    // ---- Find. ----
    val typed = state.find
    val history by MusicSearchHistory.recent.collectAsState()
    var online by remember { mutableStateOf<Pair<String, MusicSearchEverything>?>(null) }
    var videos by remember { mutableStateOf<Pair<String, List<MusicTrack>>?>(null) }
    val finding = under == MusicPlace.Find
    LaunchedEffect(typed, finding) {
        val text = typed.trim()
        if (!finding || online?.first == text) return@LaunchedEffect
        if (online?.first?.let { text.startsWith(it) } != true) {
            online = null
            videos = null
        }
        if (text.length < 2) return@LaunchedEffect
        delay(SEARCH_WAIT_MS)
        coroutineScope {
            launch { catalog.searchEverything(text).let { online = text to it } }
            launch { catalog.searchYouTube(text).let { videos = text to it } }
        }
    }
    // The add-on bans who asks often, so it is asked once the typing has really stopped.
    var lossless by remember { mutableStateOf<Pair<String, NebulaFound?>?>(null) }
    val askAddon = hasAddon && from != MusicFrom.YouTube
    LaunchedEffect(typed, finding, askAddon) {
        val text = typed.trim()
        if (!finding || !askAddon || lossless?.first == text) return@LaunchedEffect
        lossless = null
        if (text.length < 3) return@LaunchedEffect
        delay(ADDON_WAIT_MS)
        lossless = text to NebulaMusicSource.searchFor(text)
    }
    // A genre, a mood, a decade: its radio, the library's artists in it and the best known ones.
    val genre = remember(typed) { if (typed.isBlank()) null else detectGenreQuery(typed) }
    val genreNames by produceState<List<String>>(emptyList(), genre?.tag, finding) {
        value = emptyList()
        val tag = genre?.tag?.takeIf { it.isNotBlank() && finding } ?: return@produceState
        delay(SEARCH_WAIT_MS)
        val owned = library.artists.mapTo(HashSet()) { it.name.lowercase().trim() }
        value = runCatching { MusicTagSource.searchByTag(tag) }.getOrNull()?.let { rankTagArtists(tag, it, owned) }.orEmpty().filter { !it.owned }.map { it.name }
    }
    val hits = remember(typed, online, videos, artists, wall, history, genre, genreNames, lossless, from) {
        if (typed.isBlank()) {
            history.map { MusicRow("search:$it", it, listOf("search again"), null, null, MusicRow.Does.Search(it)) }
        } else {
            val local = FanartMusicRules.local(typed, artists.orEmpty(), wall.orEmpty())
            val all = FanartMusicRules.results(local, online?.second, videos?.second.orEmpty())
            val every = if (genre == null) all else local + (genreRows(genre, online?.second, library.artists, genreNames) + all.drop(local.size)).filter { g -> local.none { it.key == g.key } }.distinctBy { it.key }
            FanartMusicRules.withAddon(every, local.size, lossless?.takeIf { askAddon && it.first == typed.trim() }?.second, typed, first = from == MusicFrom.Addon)
        }
    }

    // ---- The rows of the page we are on. ----
    val rows: List<MusicRow> = when (under) {
        MusicPlace.Again -> again
        MusicPlace.Artists -> artistRows
        MusicPlace.Playlists -> lists
        MusicPlace.Find -> hits
        is MusicPlace.Songs -> songRows
        else -> emptyList()
    }
    val count = when (under) {
        MusicPlace.Front -> words.size
        MusicPlace.Albums -> wall.orEmpty().size
        is MusicPlace.Artist -> shelf.size
        is MusicPlace.Read -> under.pages.size
        MusicPlace.Discover -> 0
        else -> rows.size
    }
    fun keyAt(i: Int): String? = when (under) {
        MusicPlace.Albums -> wall?.getOrNull(i)?.id
        is MusicPlace.Artist -> shelf.getOrNull(i)?.id
        else -> rows.getOrNull(i)?.key
    }
    val stored = state.index(under)
    val anchor = state.anchors[under.key]?.takeIf { it.first == stored && !(under == MusicPlace.Find && state.findOnLetters) }
    val index = FanartRules.clamp(
        if (anchor == null || keyAt(stored) == anchor.second) stored else (0 until count).firstOrNull { keyAt(it) == anchor.second } ?: stored,
        count,
    )
    SideEffect {
        if (state.index(under) == stored && count > 0) {
            if (index != stored) state.set(index, under)
            keyAt(index)?.let { state.anchors[under.key] = index to it }
        }
    }
    val row = rows.getOrNull(index)
    val albumPage = remember { MusicAlbumPage() }
    val detailPage = remember { MusicDetailPage() }
    val details = under as? MusicPlace.Details
    var writing by remember { mutableStateOf<MusicWriting?>(null) }

    // ---- What starts things. ----
    val runner = remember(catalog) { HomeRunner(scope, catalog, { state.go(MusicPlace.Album(it)) }, { state.go(MusicPlace.Artist(it)) }) }
    var input by remember { mutableIntStateOf(0) }
    /** Keys and clicks only: a mouse that is nudged has not gone on to something else. */
    var acts by remember { mutableIntStateOf(0) }
    /** The Stage opens when what was asked for plays, unless the user has gone on to something else by then. */
    fun stageWhenPlaying() {
        val before = player.state.value
        val asked = acts
        scope.launch {
            withTimeoutOrNull(STAGE_WAIT_MS) { player.state.first { it.isActive && (it.album !== before.album || it.loadId != before.loadId) } } ?: return@launch
            if (acts == asked) onStage()
        }
    }
    fun remembered() {
        if (under == MusicPlace.Find && typed.trim().length >= 2) MusicSearchHistory.record(typed.trim())
    }
    fun play(source: MusicSourceList, how: PlayHow) {
        remembered()
        if (how == PlayHow.Now || how == PlayHow.Shuffled) stageWhenPlaying()
        when (source.kind) {
            MusicSourceList.Kind.Local -> {
                val queue = MusicPlaylistRepository.get(source.id)?.takeIf { it.tracks.isNotEmpty() }?.asAlbum()
                when {
                    queue == null -> NuvioToastController.show("${source.title} has no songs yet")
                    how == PlayHow.Next -> if (player.playNext(queue)) NuvioToastController.show("Playing next: ${source.title}")
                    how == PlayHow.Queue -> if (player.enqueue(queue)) NuvioToastController.show("Queued ${source.title}")
                    else -> player.play(queue, shuffled = how == PlayHow.Shuffled)
                }
            }
            MusicSourceList.Kind.Account -> runner.playlist(source.id, source.title, how, source.cover)
            MusicSourceList.Kind.Artist -> runner.artistRadio(source.id, source.title.removeSuffix(" radio"), how)
            MusicSourceList.Kind.Song -> runner.songRadio(MusicTrack(source.id, source.title.removeSuffix(" radio"), emptyList(), 0, 1, isAvailable = true), how)
            MusicSourceList.Kind.Live -> state.go(MusicPlace.Songs(source))
        }
    }
    fun playAlbum(album: MusicCoverAlbum, how: PlayHow) {
        remembered()
        val fromPage = albumPage.start
        if ((under as? MusicPlace.Album)?.id == album.id && fromPage != null && (how == PlayHow.Now || how == PlayHow.Shuffled)) return fromPage(how == PlayHow.Shuffled)
        if (how != PlayHow.Next && how != PlayHow.Queue) stageWhenPlaying()
        runner.album(album.id, album.title, how)
    }
    fun playTrack(track: MusicTrack, how: PlayHow) {
        remembered()
        if (how == PlayHow.Now) stageWhenPlaying()
        runner.track(track, how)
    }
    fun recordCover(record: DiscoverSavedRecord) = MusicCoverAlbum(record.id, record.title, record.artist, record.artistId, record.year, record.cover)
    fun saveCrate() {
        val record = crateRecord ?: return
        val wasSaved = deck.savedRecords().any { it.id == record.id }
        deck.toggleRecord(record)
        if (!wasSaved) deck.likeSound(record.artist, true)
        NuvioToastController.show(if (wasSaved) "Removed from saved records" else "Saved for later: ${record.title}")
    }
    fun discoveryAction(action: DiscoverExperienceAction) {
        val card = metCard
        fun nextArtist(by: Int) { if (deck.step(by)) cuts.plan(FanartCutKind.Slash, by) }
        when (experience) {
            DiscoverExperience.Meet -> when (action) {
                DiscoverExperienceAction.Next -> discover(DiscoverDo.Next)
                DiscoverExperienceAction.Previous -> nextArtist(-1)
                DiscoverExperienceAction.Up -> discover(DiscoverDo.Another)
                DiscoverExperienceAction.Down -> discover(DiscoverDo.Deeper)
                DiscoverExperienceAction.Primary -> discover(DiscoverDo.Keep)
                else -> Unit
            }
            DiscoverExperience.Audition -> when (action) {
                DiscoverExperienceAction.Next -> nextArtist(1)
                DiscoverExperienceAction.Previous -> nextArtist(-1)
                DiscoverExperienceAction.Up, DiscoverExperienceAction.Down -> card?.let { deck.moveAudition(it, if (action == DiscoverExperienceAction.Up) -1 else 1) } ?: Unit
                DiscoverExperienceAction.Primary -> if (card != null && saved(card.id)) NuvioToastController.show("${card.page.name} is in your library") else discover(DiscoverDo.Keep)
                else -> Unit
            }
            DiscoverExperience.Connection -> when (action) {
                DiscoverExperienceAction.Previous -> if (deck.level?.linked == true) {
                    val outside = deck.level?.outside == true
                    deck.shallower()
                    if (outside) state.back()
                    cuts.plan(FanartCutKind.Dive)
                } else nextArtist(-1)
                DiscoverExperienceAction.Next -> {
                    val link = connectionLinks.getOrNull(connectionAt)
                    if (link != null && deck.follow(link)) cuts.plan(FanartCutKind.Dive)
                    else if (deck.level?.linked != true) nextArtist(1)
                }
                DiscoverExperienceAction.Up, DiscoverExperienceAction.Down -> card?.let { deck.moveConnection(it, if (action == DiscoverExperienceAction.Up) -1 else 1, connectionLinks.size) } ?: Unit
                DiscoverExperienceAction.Primary -> card?.let { state.go(MusicPlace.Artist(it.id, it.page.name)) } ?: Unit
                else -> Unit
            }
            DiscoverExperience.Crate -> when (action) {
                DiscoverExperienceAction.Previous, DiscoverExperienceAction.Next -> {
                    val by = if (action == DiscoverExperienceAction.Next) 1 else -1
                    if (card == null || !deck.moveCrate(card, by, crateList.size)) nextArtist(by)
                    else cuts.plan(FanartCutKind.Slash, by)
                }
                DiscoverExperienceAction.Up, DiscoverExperienceAction.Down -> crateSaveFocus = !crateSaveFocus
                DiscoverExperienceAction.Save -> saveCrate()
                DiscoverExperienceAction.Primary, DiscoverExperienceAction.PlayRecord -> {
                    if (action == DiscoverExperienceAction.Primary && crateSaveFocus) saveCrate()
                    else crateRecord?.let { playAlbum(recordCover(it), PlayHow.Now) }
                }
                else -> Unit
            }
        }
    }
    var importing by remember { mutableStateOf(false) }
    /** OK on a row. Listen again plays an album at once; anywhere else an album opens. */
    fun open(of: MusicRow) {
        when (val does = of.does) {
            is MusicRow.Does.Album -> if (under == MusicPlace.Again) playAlbum(does.album, PlayHow.Now) else { remembered(); state.go(MusicPlace.Album(does.album.id, does.album)) }
            is MusicRow.Does.Artist -> { remembered(); state.go(MusicPlace.Artist(does.id, does.name)) }
            is MusicRow.Does.Play -> play(does.source, PlayHow.Now)
            is MusicRow.Does.Song -> playTrack(does.track, PlayHow.Now)
            is MusicRow.Does.InList -> listQueue?.second?.let { queue ->
                stageWhenPlaying()
                // A live video is there to be seen, whatever the last song played as.
                if (does.track.isVideo) player.play(queue, trackIndex = does.index, mode = MusicPlayMode.Video) else player.play(queue, trackIndex = does.index)
            }
            is MusicRow.Does.Search -> { state.search(does.text); state.findOnLetters = false; state.findByKeys = false }
            MusicRow.Does.NewPlaylist -> onEditPlaylist(MusicPlaylistRepository.create().id)
            MusicRow.Does.ImportPlaylist -> importing = true
        }
    }
    fun targetOf(of: MusicRow?): MusicMenuTarget? = when (val does = of?.does) {
        is MusicRow.Does.Album -> MusicMenuTarget.Album(does.album)
        is MusicRow.Does.Artist -> MusicMenuTarget.Artist(does.id, does.name)
        is MusicRow.Does.Play -> MusicMenuTarget.Queue(does.source)
        is MusicRow.Does.Song -> MusicMenuTarget.Track(does.track)
        is MusicRow.Does.InList -> MusicMenuTarget.Track(does.track)
        else -> null
    }

    // ---- The menu. ----
    val target = (place as? MusicPlace.Menu)?.target
    /** Adds whoever made it, in one step. */
    fun curatorItems() = DiscoverCurator.entries.map { mode ->
        MusicMenuItem(if (mode == curator) "${mode.label} / selected" else mode.label, mode.detail) { deck.selectCurator(mode) }
    }
    fun savedCrateMenu(): MusicMenuTarget.Lines {
        val records = deck.savedRecords()
        val rows = records.asReversed().flatMap { record -> listOf(
            MusicMenuItem(record.title, record.artist) { state.go(MusicPlace.Album(record.id, recordCover(record))) },
            MusicMenuItem("Remove ${record.title}", "Remove bookmark only", sure = "Press OK again") { deck.toggleRecord(record) }
        ) }
        return MusicMenuTarget.Lines("Saved records", listOf("${records.size} records"), null, null,
            rows.ifEmpty { listOf(MusicMenuItem("No saved records", "Save them in The Crate") {}) })
    }
    fun experienceItems() = DiscoverExperience.entries.map { mode ->
        MusicMenuItem(if (mode == experience) "${mode.label} / selected" else mode.label, mode.fact) { deck.selectExperience(mode) }
    }
    fun curatorMenu() = MusicMenuTarget.Lines("Discover modes", listOf("Choose an experience or curator"), null, null,
        experienceItems() + MusicMenuItem("Saved records", "Your Crate bookmarks") { state.go(MusicPlace.Menu(savedCrateMenu())) } + curatorItems())
    fun addItem(id: String?, name: String) = id?.takeIf { it.startsWith("UC") && name.isNotBlank() && !saved(it) }?.let { MusicMenuItem("Add $name", "to your library") { addArtist(it, name) } }
    fun artistItem(id: String?, name: String) = id?.takeIf { under != MusicPlace.Artist(it) && (under as? MusicPlace.Artist)?.id != it }?.let { MusicMenuItem("Artist", name) { state.go(MusicPlace.Artist(it, name)) } }
    val items: List<MusicMenuItem> = when (target) {
        null -> emptyList()
        is MusicMenuTarget.Lines -> target.items
        is MusicMenuTarget.Album -> target.album.let { a ->
            listOfNotNull(
                MusicMenuItem("Play", a.title) { playAlbum(a, PlayHow.Now) },
                MusicMenuItem("Shuffle", "in any order") { playAlbum(a, PlayHow.Shuffled) },
                MusicMenuItem("Play as a record", "side A, then side B") { playAlbum(a, PlayHow.Record) },
                MusicMenuItem("Play next", "after this song") { playAlbum(a, PlayHow.Next) },
                MusicMenuItem("Add to the queue", "after everything in it") { playAlbum(a, PlayHow.Queue) },
                MusicMenuItem("Add to a playlist") {
                    scope.launch {
                        val songs = catalog.album(a.id)
                        if (songs == null) NuvioToastController.show("Couldn't open ${a.title}") else PlaylistPicker.request(songs.tracks.filter { it.isAvailable }.map { it.toPlaylistTrack(songs) })
                    }
                },
                if ((under as? MusicPlace.Album)?.id == a.id) null else MusicMenuItem("Open", "songs and notes") { state.go(MusicPlace.Album(a.id, a)) },
                artistItem(a.artistId, a.artist),
                addItem(a.artistId, a.artist),
                if (details?.id == a.id) null else MusicMenuItem("All the details", "its story, versions, people and more") { state.go(MusicPlace.Details(a.id, artist = false, name = a.title)) },
            )
        }
        is MusicMenuTarget.Artist -> {
            val saved = saved(target.id)
            val starred = library.artist(target.id)?.favourite == true
            (if (discovering && met != null && metCard != null && metCard.id == target.id) listOfNotNull(
                MusicMenuItem("Discover modes", experience.label) { state.go(MusicPlace.Menu(curatorMenu())) },
                if (experience == DiscoverExperience.Connection) MusicMenuItem("Next discovery", "Return from the trail and try another artist") {
                    while (deck.level?.linked == true) deck.shallower()
                    if (deck.step(1)) cuts.plan(FanartCutKind.Slash, 1)
                } else null,
                if (experience == DiscoverExperience.Audition) metCard.let { card -> auditions.getOrNull(auditionAt)?.let { choice -> card.songs?.tracks?.getOrNull(choice.index) }?.let { track ->
                    MusicMenuItem("Save audition track", track.title) { PlaylistPicker.request(listOf(track.toPlaylistTrack(null))) }
                } } else null,
                if (experience == DiscoverExperience.Crate && crateRecord != null) MusicMenuItem("Save or remove record", crateRecord.title) { saveCrate() } else null,
                if (experience == DiscoverExperience.Crate) MusicMenuItem("Saved records", "Open your Crate bookmarks") { state.go(MusicPlace.Menu(savedCrateMenu())) } else null,
                MusicMenuItem(if (deck.likesSound(met.name)) "Clear sound preference" else "Like this sound", "Teach your local Curator") {
                    val liked = !deck.likesSound(met.name)
                    deck.likeSound(met.name, liked)
                    NuvioToastController.show(if (liked) "Curator learned your taste" else "Sound preference cleared")
                },
                MusicMenuItem("Not for me", "never suggested again") { deck.notForMe(met) },
            ) + curatorItems() else emptyList()) + listOfNotNull(
                MusicMenuItem("Play", "the best known songs") { stageWhenPlaying(); runner.essentials(target.id, target.name, PlayHow.Now) },
                MusicMenuItem("Shuffle", "the same songs in any order") { stageWhenPlaying(); runner.essentials(target.id, target.name, PlayHow.Shuffled) },
                MusicMenuItem("Radio", "songs like ${target.name}") { play(MusicSourceList(target.id, target.name, MusicSourceList.Kind.Artist, null), PlayHow.Now) },
                MusicMenuItem("Play the top albums", "one after the other") { stageWhenPlaying(); runner.topAlbums(target.id, target.name) },
                MusicMenuItem("Add to the queue", "the best known songs") { runner.essentials(target.id, target.name, PlayHow.Queue) },
                if ((under as? MusicPlace.Artist)?.id == target.id) null else MusicMenuItem("Open", "all the albums") { state.go(MusicPlace.Artist(target.id, target.name)) },
                if (saved) MusicMenuItem(if (starred) "No longer a favourite" else "Favourite", if (starred) null else "first in Artists", stays = true) { MusicLibraryRepository.setFavourite(target.id, !starred) } else null,
                if (saved) MusicMenuItem("Remove from the library", target.name, sure = "Press OK again to remove") {
                    // A page opened from the library is left with it.
                    removeArtist(target.id, target.name)
                } else MusicMenuItem("Add to the library", "it is then in Artists and Albums") { addArtist(target.id, target.name) },
                if (discovering) null else MusicMenuItem("Explore connections", "Follow this artist's credits") {
                    deck.startConnection(target.name, library.artistOrPreview(target.id)?.takeUnless { it.channelMismatch }?.musicBrainzId)
                    state.go(MusicPlace.Discover)
                },
                if (discovering) null else MusicMenuItem("More like them", "artists you do not have yet") { deeper(target.name) },
                if (details?.id == target.id) null else MusicMenuItem("All the details", "the story, every record and links") { state.go(MusicPlace.Details(target.id, artist = true, name = target.name)) },
            )
        }
        is MusicMenuTarget.Track -> target.track.let { t ->
            listOfNotNull(
                MusicMenuItem("Play", t.title) { playTrack(t, PlayHow.Now) },
                MusicMenuItem("Play next", "after this song") { playTrack(t, PlayHow.Next) },
                MusicMenuItem("Add to the queue", "after everything in it") { playTrack(t, PlayHow.Queue) },
                // YouTube Music knows no radio from an add-on's song.
                if (NebulaMusicSource.owns(t)) null else MusicMenuItem("Radio", "songs like this") { stageWhenPlaying(); runner.songRadio(t) },
                MusicMenuItem("Add to a playlist") { PlaylistPicker.request(listOf(t.toPlaylistTrack(null))) },
                t.albumBrowseId?.takeIf { (under as? MusicPlace.Album)?.id != it }?.let { id -> MusicMenuItem("Album", t.albumTitle) { state.go(MusicPlace.Album(id)) } },
                artistItem(t.artists.firstOrNull()?.browseId, t.artists.firstOrNull()?.name.orEmpty()),
                addItem(t.artists.firstOrNull()?.browseId, t.artists.firstOrNull()?.name.orEmpty()),
            )
        }
        is MusicMenuTarget.Queue -> target.source.let { s ->
            listOfNotNull(
                MusicMenuItem("Play", s.title) { play(s, PlayHow.Now) },
                MusicMenuItem("Shuffle", "in any order") { play(s, PlayHow.Shuffled) },
                if (s.kind == MusicSourceList.Kind.Local || s.kind == MusicSourceList.Kind.Account) MusicMenuItem("Songs", "start from any of them") { state.go(MusicPlace.Songs(s)) } else null,
                MusicMenuItem("Play next", "after this song") { play(s, PlayHow.Next) },
                MusicMenuItem("Add to the queue", "after everything in it") { play(s, PlayHow.Queue) },
                if (s.kind == MusicSourceList.Kind.Local) MusicMenuItem("Change the list", "its name, its songs and their order") { state.back(); onEditPlaylist(s.id) } else null,
                if (s.kind == MusicSourceList.Kind.Account) MusicMenuItem("Keep a copy here", "the songs as they are today") {
                    ShelfActions(catalog, scope).save(ShelfItem.Playlist(com.nuvio.app.features.music.MusicPlaylistSummary(s.id, s.title, null, s.cover)))
                } else null,
            )
        }
    }
    val item = FanartRules.clamp(state.index(place), items.size)
    var asking by remember(place, item) { mutableStateOf(false) }
    fun runItem(i: Int) {
        val chosen = items.getOrNull(i) ?: return
        if (chosen.sure != null && !asking) {
            asking = true
            return
        }
        asking = false
        val menu = place
        chosen.run()
        // One that led nowhere closes the menu.
        if (!chosen.stays && state.place == menu) state.back()
    }

    // ---- The picture. ----
    val playingName = (playing.track?.artists?.firstOrNull() ?: playing.album?.artists?.firstOrNull())?.name
    val about: Pair<String?, String?> = when {
        target is MusicMenuTarget.Artist -> target.name to null
        target is MusicMenuTarget.Album -> target.album.artist to target.album.cover
        target is MusicMenuTarget.Track -> target.track.artists.firstOrNull()?.name to target.track.coverUrl
        target is MusicMenuTarget.Lines -> target.artist to target.cover
        discovering -> met?.name to metCard?.page?.thumbnailUrl
        under is MusicPlace.Artist -> (openArtist?.name ?: under.name) to openArtist?.art?.thumb
        // Each word has the art of what it opens: the newest album's artist, the artist heard most, a list's cover. Else what plays, or played last.
        under == MusicPlace.Front && front.getOrNull(index) == FanartMusicRules.Front.Albums && !wall.isNullOrEmpty() -> wall?.first().let { it?.artist to it?.cover }
        under == MusicPlace.Front && front.getOrNull(index) == FanartMusicRules.Front.Artists && !artists.isNullOrEmpty() -> artists?.maxByOrNull { it.plays }.let { it?.name to it?.cover }
        under == MusicPlace.Front && front.getOrNull(index) == FanartMusicRules.Front.Playlists && lists.any { it.artist != null || it.cover != null } -> lists.first { it.artist != null || it.cover != null }.let { it.artist to it.cover }
        under == MusicPlace.Front -> if (playing.isActive) playingName to (playing.track?.coverUrl ?: playing.album?.thumbnailUrl) else again.firstOrNull()?.let { it.artist to it.cover } ?: (artistRows.firstOrNull()?.artist to null)
        row != null -> row.artist to row.cover
        else -> null to null
    }
    val flat = place !is MusicPlace.Menu && (under == MusicPlace.Albums || under is MusicPlace.Album || under == MusicPlace.Find || under is MusicPlace.Details || under is MusicPlace.Read)
    var picture by remember { mutableStateOf<FanartPicture?>(null) }
    val libraryByName = remember(library.artists, library.preview) { (library.preview.values + library.artists).associateBy { it.name.lowercase() } }
    // Pictures that could not be loaded: the next one is taken.
    var refused by remember(about) { mutableStateOf(emptySet<String>()) }
    val leftOut = library.settings.leftOutPictures
    LaunchedEffect(about, flat, refused, leftOut) {
        if (flat) return@LaunchedEffect
        val (name, cover) = about
        if (name == null && cover == null) return@LaunchedEffect
        // Going fast through a list asks for nothing on the way.
        if (picture != null && refused.isEmpty()) delay(FanartMotion.ART_WAIT_MS)
        val without = refused + leftOut
        musicPictures(cover, without, { if (name.isNullOrBlank()) ArtistPictures(emptyList()) else artOf(name, libraryByName[name.lowercase()], without) }) { picture = it }
    }

    // ---- The gallery: nothing pressed for a while, so only the picture is left. ----
    var idle by remember { mutableStateOf(false) }
    val stageOpen by MusicPlayback.nowPlayingOpen.collectAsStateWithLifecycle()
    // Discover keeps its words: OK must always be about a name that is seen.
    val canIdle = !covered && !stageOpen && !flat && !discovering && place !is MusicPlace.Menu && picture != null
    LaunchedEffect(input, canIdle, idle) {
        if (!canIdle) idle = false
        if (!canIdle || idle) return@LaunchedEffect
        delay(FanartMotion.IDLE_AFTER_MS)
        idle = true
    }
    // fork:promo-pictures - then it goes on through all there are of the artist, as on the Stage.
    LaunchedEffect(idle, about, refused, leftOut) {
        val name = about.first?.takeIf { idle && it.isNotBlank() } ?: return@LaunchedEffect
        val arts = ArtistGalleryFingerprints.allowed(allArtOf(name, libraryByName[name.lowercase()]), leftOut) - refused
        while (arts.size > 1) {
            delay(FanartMotion.GALLERY_STEP_MS)
            StageArts.after(arts, picture?.url)?.let { picture = FanartPicture(it) }
        }
    }
    fun wake() {
        idle = false
        input++
    }
    val drift = remember { Animatable(0f) }
    LaunchedEffect(idle) {
        if (idle) drift.animateTo(1f, infiniteRepeatable(tween(FanartMotion.DRIFT_MS, easing = FanartMotion.Ease), RepeatMode.Reverse))
        else drift.animateTo(0f, tween(1_200, easing = FanartMotion.Ease))
    }
    val readable = rememberTonightBright(picture, ListAreas)
    val bright by animateFloatAsState(
        when {
            idle -> 1f
            place is MusicPlace.Menu -> minOf(readable, 0.34f)
            under == MusicPlace.Front -> minOf(readable, 0.72f)
            under is MusicPlace.Artist -> minOf(readable, 0.6f)
            else -> minOf(readable, 0.66f)
        },
        tween(if (idle) FanartMotion.IDLE_FADE_MS else 600), label = "musicBright",
    )

    // ---- Keys. ----
    fun openAlbum(album: MusicCoverAlbum?) { if (album != null) state.go(MusicPlace.Album(album.id, album)) }
    fun moveTo(to: Int, wraps: Boolean) {
        if (count <= 0) return
        cuts.plan(if (under == MusicPlace.Front) FanartCutKind.Slash else FanartCutKind.Depth, if (to >= index) 1 else -1)
        state.set(if (wraps) FanartRules.wrap(to, count) else FanartRules.clamp(to, count), under)
    }
    fun type(ch: Char) {
        if (place != MusicPlace.Find) {
            state.search("")
            state.find = ""
        }
        state.anchors.remove(MusicPlace.Find.key)
        if (state.find.length < 60 && !(ch == ' ' && state.find.isEmpty())) state.find += ch
        state.set(0, MusicPlace.Find)
        state.findOnLetters = true
    }
    fun erase() {
        state.find = state.find.dropLast(1)
        state.anchors.remove(MusicPlace.Find.key)
        state.set(0, MusicPlace.Find)
    }
    fun pressLetter(i: Int) {
        state.letter = i
        state.findOnLetters = true
        state.findByKeys = false
        when (i) {
            FanartMusicRules.LETTERS.length -> type(' ')
            FanartMusicRules.LETTERS.length + 1 -> erase()
            else -> type(FanartMusicRules.LETTERS[i])
        }
    }
    fun step(delta: Int) { items.getOrNull(item)?.step?.invoke(delta) }
    fun intoWord() {
        cuts.plan(FanartCutKind.Dive)
        when (front.getOrNull(index)) {
            FanartMusicRules.Front.Again -> state.go(MusicPlace.Again)
            FanartMusicRules.Front.Discover -> state.go(MusicPlace.Discover)
            FanartMusicRules.Front.Albums -> state.go(MusicPlace.Albums)
            FanartMusicRules.Front.Artists -> state.go(MusicPlace.Artists)
            FanartMusicRules.Front.Playlists -> state.go(MusicPlace.Playlists)
            FanartMusicRules.Front.Find -> { state.findOnLetters = true; state.findByKeys = false; state.go(MusicPlace.Find) }
            FanartMusicRules.Front.Source -> source(MusicFrom.entries[FanartRules.wrap(from.ordinal + 1, MusicFrom.entries.size)])
            FanartMusicRules.Front.Year -> YearEntry.open()
            null -> Unit
        }
    }
    fun arrows(dx: Int, dy: Int, repeat: Boolean) {
        if (place is MusicPlace.Menu) {
            if (dy != 0) state.set(if (repeat) FanartRules.clamp(item + dy, items.size) else FanartRules.wrap(item + dy, items.size))
            else if (items.getOrNull(item)?.step != null) step(dx)
            else if (dx < 0 && !repeat) state.back()
            return
        }
        when (under) {
            MusicPlace.Front -> when {
                dx != 0 -> moveTo(index + dx, wraps = !repeat)
                dy <= 0 || repeat -> Unit
                playing.isActive -> onStage()
                // Down goes into a word, as on Home; Source is a choice and the year a show: those are OK's.
                front.getOrNull(index).let { it != FanartMusicRules.Front.Source && it != FanartMusicRules.Front.Year } -> intoWord()
            }
            MusicPlace.Albums -> FanartMusicRules.wallMove(index, dx, dy, count)?.let { state.set(it) }
            is MusicPlace.Artist -> when {
                artistWord >= 0 && dx != 0 -> state.setArtistWord(under, (artistWord + dx).coerceIn(FanartMusicRules.artistWords(true).indices))
                artistWord >= 0 -> if (dy > 0 && shelf.isNotEmpty()) state.setArtistWord(under, -1)
                dx != 0 -> moveTo(index + dx, wraps = !repeat)
                dy < 0 && !repeat -> state.setArtistWord(under, if (saved(under.id)) 1 else 0)
            }
            MusicPlace.Discover -> when {
                dx > 0 -> discoveryAction(DiscoverExperienceAction.Next)
                dx < 0 -> discoveryAction(DiscoverExperienceAction.Previous)
                repeat -> Unit
                dy > 0 -> discoveryAction(DiscoverExperienceAction.Down)
                dy < 0 -> discoveryAction(DiscoverExperienceAction.Up)
            }
            is MusicPlace.Album -> when {
                dy != 0 -> {
                    val n = albumPage.lines.size
                    if (state.lens != 1 && n > 0) state.set(if (repeat) FanartRules.clamp(state.index() + dy, n) else FanartRules.wrap(FanartRules.clamp(state.index(), n) + dy, n))
                }
                repeat -> Unit
                dx < 0 && state.lens == 0 -> if (!state.back()) onExit?.invoke()
                else -> {
                    val to = (state.lens + dx).coerceIn(0, 2)
                    if (to != state.lens) { state.lens = to; state.set(0) }
                }
            }
            is MusicPlace.Details -> when {
                dy != 0 -> {
                    val n = detailPage.rows.size
                    if (n > 0) FanartRules.clamp(state.detailRow(under), n).let { at -> state.setDetailRow(under, if (repeat) FanartRules.clamp(at + dy, n) else FanartRules.wrap(at + dy, n)) }
                }
                repeat -> Unit
                dx < 0 && state.detailLens(under) == 0 -> if (!state.back()) onExit?.invoke()
                else -> state.setDetailLens(under, (state.detailLens(under) + dx).coerceIn(0, (detailPage.words - 1).coerceAtLeast(0)))
            }
            is MusicPlace.Read -> if (dx + dy < 0 && index == 0) { if (dx < 0 && !repeat) state.back() } else moveTo(index + dx + dy, wraps = false)
            MusicPlace.Find -> when {
                state.findOnLetters && dx != 0 -> { state.letter = FanartRules.wrap(state.letter + dx, FanartMusicRules.KEYS); state.findByKeys = false }
                state.findOnLetters && dy > 0 -> if (hits.isNotEmpty()) { state.findOnLetters = false; state.set(0) }
                !state.findOnLetters && dy < 0 && index == 0 -> if (!repeat) state.findOnLetters = true
                !state.findOnLetters && dy != 0 -> moveTo(index + dy, wraps = false)
                // One key adds whoever made the row in focus.
                !state.findOnLetters && dx > 0 && !repeat -> FanartMusicRules.artistOf(row)?.let { (id, name) -> remembered(); addArtist(id, name) }
            }
            else -> if (dy != 0) moveTo(index + dy, wraps = !repeat) else if (dx < 0 && !repeat) state.back() else if (dx > 0 && !repeat) row?.let(::open)
        }
    }
    fun runArtistWord(place: MusicPlace.Artist, word: Int) {
        val name = openArtist?.name ?: place.name ?: return
        when (word) {
            0 -> if (saved(place.id)) state.go(MusicPlace.Menu(MusicMenuTarget.Artist(place.id, name))) else { addArtist(place.id, name); state.setArtistWord(place, 0) }
            1 -> deeper(name)
            2 -> play(MusicSourceList(place.id, name, MusicSourceList.Kind.Artist, null), PlayHow.Now)
            else -> state.go(MusicPlace.Songs(LiveVideos.list(place.id, name)))
        }
    }
    fun enter() {
        if (place is MusicPlace.Menu) return runItem(item)
        when (under) {
            MusicPlace.Front -> intoWord()
            MusicPlace.Albums -> openAlbum(wall?.getOrNull(index))
            is MusicPlace.Artist -> if (artistWord >= 0) runArtistWord(under, artistWord) else openAlbum(shelf.getOrNull(index))
            MusicPlace.Discover -> discoveryAction(DiscoverExperienceAction.Primary)
            is MusicPlace.Album -> albumPage.retry?.invoke() ?: if (state.lens != 1) albumPage.run(FanartRules.clamp(state.index(), albumPage.lines.size)) else albumPage.start?.invoke(false)
            is MusicPlace.Details -> detailPage.retry?.invoke() ?: detailPage.rows.getOrNull(FanartRules.clamp(state.detailRow(under), detailPage.rows.size))?.run?.invoke()
            // OK turns the page, and closes the last one.
            is MusicPlace.Read -> if (index < count - 1) moveTo(index + 1, wraps = false) else state.back()
            MusicPlace.Find -> when {
                !state.findOnLetters -> row?.let(::open)
                state.findByKeys -> if (hits.isNotEmpty()) { state.findOnLetters = false; state.set(0) }
                else -> pressLetter(state.letter)
            }
            else -> row?.let(::open)
        }
    }
    fun hold() {
        val of: MusicMenuTarget? = when (under) {
            MusicPlace.Albums -> wall?.getOrNull(index)?.let { MusicMenuTarget.Album(it) }
            is MusicPlace.Artist -> MusicMenuTarget.Artist(under.id, openArtist?.name ?: under.name.orEmpty())
            MusicPlace.Front -> null
            MusicPlace.Discover -> metCard?.let { MusicMenuTarget.Artist(it.id, it.page.name) } ?: curatorMenu()
            is MusicPlace.Album -> return albumPage.hold(FanartRules.clamp(state.index(), albumPage.lines.size))
            is MusicPlace.Details -> {
                val on = detailPage.rows.getOrNull(FanartRules.clamp(state.detailRow(under), detailPage.rows.size))
                val own = on?.hold
                if (own != null) return own()
                if (under.artist) MusicMenuTarget.Artist(under.id, under.name.orEmpty())
                else MusicMenuTarget.Album(MusicCoverAlbum(under.id, under.name.orEmpty(), "", null, null, albumCovers[under.id]))
            }
            is MusicPlace.Read -> null
            MusicPlace.Find -> if (state.findOnLetters) null else targetOf(row)
            else -> targetOf(row)
        }
        if (of != null) state.go(MusicPlace.Menu(of)) else if (under == MusicPlace.Front && playing.isActive) onStage()
    }
    // ---- The phone's pad (RemotePad). ----
    val pad = if (covered || stageOpen) null else {
        fun list(heading: String, names: List<String>, at: Int, facts: List<String>, sideways: Boolean, key: String, left: String? = null, right: String? = null): RemotePadScreen {
            val before = RemotePadRules.beside(names, at, -1, wraps = true)
            val after = RemotePadRules.beside(names, at, 1, wraps = true)
            return RemotePadScreen(
                place = RemotePlace.Music.wire, heading = "Music", row = heading, title = names.getOrNull(at).orEmpty(), facts = RemotePadRules.facts(facts),
                up = before.takeUnless { sideways }, down = after.takeUnless { sideways }, left = if (sideways) before else left, right = if (sideways) after else right,
                art = about.second ?: picture?.url, index = at, count = names.size, key = key,
            )
        }
        when {
            place is MusicPlace.Menu -> list("Menu", items.map { it.title }, item, listOfNotNull(items.getOrNull(item)?.fact), false, "OK", left = "Close")
            under == MusicPlace.Front -> list("", words, index, emptyList(), true, "Open")
            // The filmstrip preserves the established arrow steps (one across, five vertically).
            under == MusicPlace.Albums -> wall.orEmpty().let { w ->
                fun name(dx: Int, dy: Int) = FanartMusicRules.wallMove(index, dx, dy, count)?.let { w.getOrNull(it)?.title }
                list("Albums", w.map { it.title }, index, listOfNotNull(w.getOrNull(index)?.artist), true, "Open")
                    .copy(up = name(0, -1), down = name(0, 1), left = name(-1, 0), right = name(1, 0), art = w.getOrNull(index)?.cover)
            }
            discovering -> RemotePadScreen(
                place = RemotePlace.Music.wire, heading = "Discover / ${experience.label}",
                title = if (experience == DiscoverExperience.Crate) crate?.title ?: met?.name.orEmpty() else met?.name.orEmpty(),
                facts = if (experience == DiscoverExperience.Connection) connectionLinks.getOrNull(connectionAt)?.evidence ?: met?.why.orEmpty() else met?.why.orEmpty(),
                up = when (experience) { DiscoverExperience.Meet -> "Another song"; DiscoverExperience.Audition -> "Previous sample"; DiscoverExperience.Connection -> "Previous link"; DiscoverExperience.Crate -> "Action" },
                down = when (experience) { DiscoverExperience.Meet -> "More like them"; DiscoverExperience.Audition -> "Next sample"; DiscoverExperience.Connection -> "Next link"; DiscoverExperience.Crate -> "Action" },
                left = "Before", right = when (experience) { DiscoverExperience.Connection -> if (connectionLinks.isEmpty()) "Next artist" else "Follow link"; DiscoverExperience.Crate -> "Next record"; else -> "Next" },
                art = crate?.thumbnailUrl ?: metCard?.page?.thumbnailUrl ?: picture?.url,
                key = when (experience) { DiscoverExperience.Connection -> "Open artist"; DiscoverExperience.Crate -> if (crateSaveFocus) "Save" else "Play"; DiscoverExperience.Audition -> "Keep"; DiscoverExperience.Meet -> if (metCard != null && saved(metCard.id)) "Take out" else "Add" },
            )
            under is MusicPlace.Artist && artistWord >= 0 -> list(openArtist?.name ?: under.name.orEmpty(), FanartMusicRules.artistWords(saved(under.id)), artistWord, emptyList(), true, "OK")
            under is MusicPlace.Artist -> list(openArtist?.name ?: under.name.orEmpty(), shelf.map { it.title }, index, emptyList(), true, "Open").copy(art = shelf.getOrNull(index)?.cover)
            under is MusicPlace.Album -> albumPage.lines.let { l ->
                list(under.known?.title ?: "Album", l.map { it.title }, FanartRules.clamp(state.index(), l.size), emptyList(), false, "Play", left = "Back".takeIf { state.lens == 0 })
                    .copy(art = under.known?.cover ?: albumCovers[under.id])
            }
            // Letters to pick, and pages to read: the phone says where it is, and the names of the ways are left out.
            under is MusicPlace.Details || under is MusicPlace.Read || under == MusicPlace.Find && state.findOnLetters ->
                RemotePadScreen(place = RemotePlace.Music.wire, heading = "Music", title = if (under == MusicPlace.Find) "Find" else "Details", key = "OK")
            else -> list(if (under is MusicPlace.Songs) under.source.title else (under as? MusicPlace)?.let { p -> front.firstOrNull { it.name.lowercase() == p.key }?.label }.orEmpty(),
                rows.map { it.title }, index, row?.facts.orEmpty(), false,
                key = when (row?.does) { is MusicRow.Does.Play, is MusicRow.Does.Song, is MusicRow.Does.InList -> "Play"; else -> "Open" }, left = "Back")
        }
    }
    RemotePadMirror(pad) { asked ->
        wake()
        acts++
        when (asked) {
            RemotePadDo.Up -> arrows(0, -1, false)
            RemotePadDo.Down -> arrows(0, 1, false)
            RemotePadDo.Left -> arrows(-1, 0, false)
            RemotePadDo.Right -> arrows(1, 0, false)
            RemotePadDo.Ok, RemotePadDo.Go -> enter()
            RemotePadDo.Hold -> if (place !is MusicPlace.Menu) hold()
            RemotePadDo.Wake -> Unit
        }
    }
    /** Discover goes back a row at a time; one that began on an artist's page ends there. */
    fun rowBack(): Boolean = discovering && deck.levels.size > 1 && deck.level?.outside.let { outside -> deck.shallower(); outside != true }
    fun back(): Boolean = (if (place is MusicPlace.Menu) state.back() else if (rowBack()) true.also { cuts.plan(FanartCutKind.Dive) } else state.back().also { if (it) cuts.plan(FanartCutKind.Dive) }) || (onExit != null).also { if (it) onExit?.invoke() }

    val root = remember { FocusRequester() }
    var enterAt by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    var backDown by remember { mutableStateOf(false) }
    var swallowUp by remember { mutableStateOf<Key?>(null) }
    var pressed by remember { mutableStateOf<Key?>(null) }
    fun onKey(event: KeyEvent): Boolean {
        // A key with a character also sends a "typed" event, which is neither.
        if (event.type != KeyEventType.KeyDown && event.type != KeyEventType.KeyUp) return false
        val nav = event.navigationKey()
        val down = event.type == KeyEventType.KeyDown
        if (idle) {
            // An arrow brings the words back and does its work; any other key only wakes the screen.
            val moves = nav in FanartArrows
            if (down) {
                wake()
                if (!moves) swallowUp = event.key
            }
            if (!moves || !down) return true
        }
        if (down) {
            input++
            acts++
        }
        val repeat = down && pressed == event.key
        pressed = if (down) event.key else null
        if (!down && swallowUp == event.key) {
            swallowUp = null
            enterAt = 0L
            held = false
            backDown = false
            return true
        }
        val plain = !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        // A letter on a keyboard starts, or goes on with, a search. A pad's buttons have no character and stay the app's own.
        if (plain && place !is MusicPlace.Menu) {
            val letter = if (down) FanartMusicRules.typed(event.utf16CodePoint) else null
            if (letter != null) {
                type(letter)
                state.letter = FanartMusicRules.letterOf(letter, state.letter)
                state.findByKeys = true
                swallowUp = event.key
                return true
            }
            if (under == MusicPlace.Find && event.key == Key.Spacebar) {
                if (down) { type(' '); state.findByKeys = true }
                return true
            }
            if (under == MusicPlace.Find && event.key == Key.Backspace && event.utf16CodePoint == BACKSPACE && (typed.isNotEmpty() || repeat)) {
                // A pad's B and the phone's Back come with no character: they are Back.
                // Held down it stops at an empty line: only a new press leaves the page.
                if (down) {
                    if (typed.isNotEmpty()) erase()
                    state.findOnLetters = true
                    state.findByKeys = true
                    swallowUp = event.key
                }
                return true
            }
        }
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) {
                if (state.stack.size <= 1 && onExit == null) return false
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
            val at = System.currentTimeMillis()
            if (down) {
                if (enterAt == 0L) {
                    enterAt = at
                    held = false
                } else if (!held && under != MusicPlace.Front && at - enterAt >= FanartMotion.HOLD_MS && place !is MusicPlace.Menu) {
                    // The first page opens the Stage, which must not get the rest of this press: it waits for the key to come up.
                    held = true
                    hold()
                }
            } else if (enterAt != 0L) {
                val long = at - enterAt >= FanartMotion.HOLD_MS && place !is MusicPlace.Menu
                enterAt = 0L
                if (!held) if (long) hold() else enter()
            }
            return true
        }
        if (!plain) return false
        val act: () -> Unit = when (nav) {
            Key.DirectionLeft -> { { arrows(-1, 0, repeat) } }
            Key.DirectionRight -> { { arrows(1, 0, repeat) } }
            Key.DirectionUp -> { { arrows(0, -1, repeat) } }
            Key.DirectionDown -> { { arrows(0, 1, repeat) } }
            Key.PageUp -> { { if (under == MusicPlace.Albums) moveTo(index - 10, false) else if (rows.isNotEmpty() && place !is MusicPlace.Menu) moveTo(index - 7, false) } }
            Key.PageDown -> { { if (under == MusicPlace.Albums) moveTo(index + 10, false) else if (rows.isNotEmpty() && place !is MusicPlace.Menu) moveTo(index + 7, false) } }
            Key.Menu -> { { if (place !is MusicPlace.Menu) hold() } }
            Key.Spacebar -> { { if (!repeat && playing.isActive) player.togglePlayback() } }
            else -> return false
        }
        if (down) act()
        return true
    }

    // The keyboard comes back here when the Stage closes, or the full page of before does.
    val yearOpen = YearStory.state.collectAsStateWithLifecycle().value != null
    LaunchedEffect(stageOpen, covered, yearOpen) {
        // A key that went down here may have come up somewhere else.
        pressed = null
        enterAt = 0L
        held = false
        backDown = false
        swallowUp = null
        if (stageOpen || covered || yearOpen) return@LaunchedEffect
        // The Stage keeps the keyboard until it has faded away, so it is asked for more than once.
        // Refused for longer than that (the page before still closing), it is asked for again, slowly, for as long as nobody has it.
        repeat(FOCUS_TRIES) {
            delay(40)
            if (root.requestFocusLogged()) return@LaunchedEffect
        }
        repeat(FOCUS_LATE_TRIES) {
            delay(500)
            if (com.nuvio.app.core.ui.KeyRouteLog.focusHeld || root.requestFocusLogged()) return@LaunchedEffect
        }
    }

    // ---- Drawing. ----
    @Composable
    fun fade(on: Boolean, label: String): FanartAlpha =
        fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(if (idle) FanartMotion.IDLE_FADE_MS else FanartMotion.FADE_MS), label = label))
    val menuOpen = place is MusicPlace.Menu
    val listOpen = !menuOpen && (under == MusicPlace.Again || under == MusicPlace.Artists || under == MusicPlace.Playlists || under is MusicPlace.Songs)
    val frontAlpha = fade(!menuOpen && under == MusicPlace.Front && !idle, "musicFront")
    val listAlpha = fade(listOpen && !idle, "musicList")
    val menuAlpha = fade(menuOpen, "musicMenu")
    val wallAlpha = fade(!menuOpen && under == MusicPlace.Albums, "musicWall")
    val artistAlpha = fade(!menuOpen && under is MusicPlace.Artist && !idle, "musicArtist")
    val findAlpha = fade(!menuOpen && under == MusicPlace.Find, "musicFind")
    val flatAlpha = fade(flat, "musicFlat")
    val footAlpha = fade(playing.isActive && !idle && (menuOpen || under !is MusicPlace.Album && under !is MusicPlace.Artist && !discovering), "musicFoot")
    val discoverAlpha = fade(!menuOpen && discovering, "musicDiscover")
    val ink = if (flat) palette.text else FanartInk.Light
    var wheel by remember { mutableFloatStateOf(0f) }
    var pointer by remember { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(FanartInk.Dark)
            .keyLayer("FanartMusic", active = !stageOpen) { root.requestFocusLogged() }
            .focusGroup()
            .focusRequester(root)
            .onPreviewKeyEvent(::onKey)
            .onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
            .focusable()
            .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
                val at = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                val before = pointer
                pointer = at
                if (before != null && (abs(at.x - before.x) > 2f || abs(at.y - before.y) > 2f)) wake()
            }
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
                acts++
                if (idle) event.changes.forEach { it.consume() }
                wake()
                root.requestFocusLogged()
            }
            .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Main) { event ->
                val was = idle
                wake()
                if (was) return@onPointerEvent
                val change = event.changes.firstOrNull()?.scrollDelta ?: return@onPointerEvent
                wheel += change.y + change.x
                if (abs(wheel) < 1f) return@onPointerEvent
                val by = if (wheel > 0) 1 else -1
                wheel = 0f
                when {
                    menuOpen -> state.set(FanartRules.clamp(item + by, items.size))
                    under == MusicPlace.Albums -> FanartMusicRules.wallMove(index, 0, by, count)?.let { state.set(it) }
                    details != null -> state.setDetailRow(details, FanartRules.clamp(state.detailRow(details) + by, detailPage.rows.size))
                    under is MusicPlace.Album -> if (state.lens != 1) state.set(FanartRules.clamp(state.index() + by, albumPage.lines.size))
                    under == MusicPlace.Find -> if (hits.isNotEmpty()) { state.findOnLetters = false; moveTo(index + by, false) }
                    else -> moveTo(index + by, false)
                }
            },
    ) {
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(density) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                FanartArt(picture, Modifier.fillMaxSize(), drift = { drift.value }, cuts = cuts, onFailed = { refused = refused + it })
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))
                if (flatAlpha > 0f) Box(Modifier.fillMaxSize().alpha(flatAlpha).background(palette.page))

                // ---- The covers, over every page. ----
                val press = ColourPressLayout.of(height.value, wall.orEmpty().size, state.index(MusicPlace.Albums))
                val pressAlbum = wall?.getOrNull(press.focus)
                val pressColour = rememberColourPressColour(pressAlbum, under == MusicPlace.Albums && !menuOpen)
                if (under == MusicPlace.Albums && pressAlbum != null && wallAlpha > 0f)
                    ColourPressField(press, pressColour, Modifier.alpha(wallAlpha))
                val spots: List<MusicCoverSpot> = when {
                    menuOpen || idle -> emptyList()
                    under == MusicPlace.Albums -> colourPressSpots(wall.orEmpty(), press)
                    under is MusicPlace.Album -> listOf(MusicCoverSpot("a:${under.id}", under.known?.cover ?: albumCovers[under.id], under.known?.title.orEmpty(), FanartMusicRules.ALBUM_SQUARE, front = true))
                    under is MusicPlace.Artist -> shelf.indices.filter { abs(it - index) <= 8 }.map { i ->
                        val at = FanartMusicRules.shelfSquare(i, index, shelf.size)
                        shelf[i].let { MusicCoverSpot("a:${it.id}", it.cover, it.title, at, if (at.x in 59f..1600f) 1f else 0f, i == index) }
                    }
                    under == MusicPlace.Find -> row?.let { r ->
                        val key = (r.does as? MusicRow.Does.Album)?.let { "a:${it.album.id}" } ?: r.key
                        if (r.cover == null && r.does !is MusicRow.Does.Album) null else listOf(MusicCoverSpot(key, r.cover, r.title, FanartMusicRules.FIND_SQUARE, front = true))
                    }.orEmpty()
                    else -> emptyList()
                }
                MusicCovers(
                    spots,
                    onCover = { key ->
                        val at = when (under) {
                            MusicPlace.Albums -> colourPressAlbumIndex(wall.orEmpty(), key)
                            is MusicPlace.Artist -> shelf.indexOfFirst { "a:${it.id}" == key }
                            else -> -1
                        }
                        when {
                            under is MusicPlace.Artist && artistWord >= 0 -> { state.setArtistWord(under, -1); if (at >= 0) state.set(at) }
                            at >= 0 && at != index -> state.set(at)
                            under == MusicPlace.Find -> row?.let(::open)
                            else -> enter()
                        }
                    },
                    onCoverSecondary = { key ->
                        val at = when (under) {
                            MusicPlace.Albums -> colourPressAlbumIndex(wall.orEmpty(), key)
                            is MusicPlace.Artist -> shelf.indexOfFirst { "a:${it.id}" == key }
                            else -> -1
                        }
                        val album = if (under == MusicPlace.Albums) wall?.getOrNull(at) else shelf.getOrNull(at)
                        if (album != null) { state.set(at); state.go(MusicPlace.Menu(MusicMenuTarget.Album(album))) } else hold()
                    },
                    Modifier.fillMaxSize(),
                )
                MusicFrame(
                    when {
                        menuOpen || idle || count == 0 -> null
                        under == MusicPlace.Albums -> press.sleeve(press.focus)
                        under is MusicPlace.Artist -> if (artistWord >= 0) null else FanartMusicRules.shelfSquare(index, index, shelf.size)
                        else -> null
                    },
                    borderWidth = if (under == MusicPlace.Albums) 5 else 10,
                )

                // ---- The words of each page. ----
                // The lists end above the line for what is playing.
                val listRoom = if (playing.isActive) Modifier.size(1920.dp, 905.dp).clipToBounds() else Modifier.fillMaxSize()
                if (frontAlpha > 0f) {
                    // The word stays where it was while the line fades away.
                    val word = FanartRules.clamp(state.index(MusicPlace.Front), words.size)
                    MusicFrontLine(
                        words, front, word, from, year,
                        onWord = { i -> if (i == word) enter() else moveTo(i, wraps = false) },
                        onSource = ::source, modifier = Modifier.alpha(frontAlpha),
                    )
                }
                if (listAlpha > 0f) {
                    var lastList by remember { mutableStateOf(under) }
                    if (listOpen) lastList = under
                    val shown = when (lastList) { MusicPlace.Artists -> artistRows; MusicPlace.Playlists -> lists; is MusicPlace.Songs -> songRows; else -> again }
                    val name = when (val l = lastList) { MusicPlace.Artists -> "Artists"; MusicPlace.Playlists -> "Playlists"; is MusicPlace.Songs -> l.source.title; else -> "Listen again" }
                    val at = FanartRules.clamp(state.index(lastList), shown.size)
                    val fanartRows = remember(shown) { shown.map { FanartRow(it.key, it.title, it.facts) } }
                    Box(Modifier.fillMaxSize().alpha(listAlpha)) {
                        MusicHead(name, listOfNotNull(shown.size.takeIf { it > 0 && lastList == MusicPlace.Artists || it > 0 && lastList is MusicPlace.Songs }?.toString()), FanartInk.Light, shadow = true)
                        FanartList(
                            fanartRows, rememberFanartPosition(at, lastList.key),
                            onRow = { i -> if (i == at) shown.getOrNull(i)?.let(::open) else state.set(i, lastList) },
                            onRowSecondary = { i -> state.set(i, lastList); targetOf(shown.getOrNull(i))?.let { state.go(MusicPlace.Menu(it)) } },
                            modifier = listRoom,
                        )
                        if (shown.isEmpty()) MusicNote(
                            if ((lastList as? MusicPlace.Songs)?.source?.kind == MusicSourceList.Kind.Live) { if (listQueue == null) "Looking for live videos" else if (listQueue.second == null) "YouTube gave no answer. Press Back and try again." else "No live videos found" }
                            else if (lastList is MusicPlace.Songs) { if (listQueue == null) "Reading the songs" else if (listQueue.second == null) "Couldn’t read this list. Press Back and try again." else "No songs in it yet" }
                            else if (lastList == MusicPlace.Artists) { if (artists == null) "" else "No artists yet. Type a name to find one." } else "Nothing played yet. Type a name to find music.",
                            FanartInk.Light, shadow = true,
                        )
                    }
                }
                if (menuAlpha > 0f) {
                    var last by remember { mutableStateOf(items) }
                    var lastTarget by remember { mutableStateOf(target) }
                    if (menuOpen) { last = items; lastTarget = target }
                    val fanartRows = last.mapIndexed { i, it -> FanartRow("$i", if (menuOpen && asking && i == item) it.sure ?: it.title else it.title, listOfNotNull(it.fact.takeIf { _ -> !(menuOpen && asking && i == item) })) }
                    Box(Modifier.fillMaxSize().alpha(menuAlpha)) {
                        lastTarget?.let { t -> MusicHead(menuName(t), menuFacts(t), FanartInk.Light, shadow = true) }
                        FanartList(fanartRows, rememberFanartPosition(item, lastTarget?.key), onRow = { i -> if (i == item) runItem(i) else state.set(i) }, onRowSecondary = {}, modifier = listRoom)
                    }
                }
                if (wallAlpha > 0f && under == MusicPlace.Albums) {
                    Box(Modifier.fillMaxSize().alpha(wallAlpha)) {
                        if (pressAlbum != null) ColourPressType(pressAlbum, press, pressColour, palette.text)
                        else MusicNote(if (wall == null) "" else "No albums yet. Type an artist’s name, and add the artist to the library.", palette.text, shadow = false)
                    }
                }
                (under as? MusicPlace.Album).let { open ->
                    var last by remember { mutableStateOf(open) }
                    if (open != null) last = open
                    val alpha = fade(open != null && !menuOpen, "musicAlbum")
                    if (alpha > 0f || open != null) last?.let { album ->
                        androidx.compose.runtime.key(album.id) {
                            FanartAlbumPane(
                                place = album, state = state, page = albumPage, library = library, plays = remember(entries) { playsByAlbum(entries) }, catalog = catalog, player = player, palette = palette,
                                onPlayed = ::stageWhenPlaying,
                                onRadio = { id, name -> play(MusicSourceList(id, name, MusicSourceList.Kind.Artist, null), PlayHow.Now) },
                                onCover = { url -> if (url != null) albumCovers[album.id] = url },
                                onExit = { if (!state.back()) onExit?.invoke() },
                                modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value; translationX = 40.dp.toPx() * (1f - alpha.value) },
                            )
                        }
                    }
                }
                details.let { open ->
                    var last by remember { mutableStateOf(open) }
                    if (open != null) last = open
                    val alpha = fade(open != null && !menuOpen, "musicDetails")
                    if (alpha > 0f || open != null) last?.let { of ->
                        androidx.compose.runtime.key(of.key) {
                            val ui = DetailUi(of, state, detailPage, palette, lit = of == open)
                            val at = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }
                            if (of.artist) FanartArtistDetails(
                                ui, library, catalog, player, onPlayed = ::stageWhenPlaying,
                                onRadio = { id, name -> play(MusicSourceList(id, name, MusicSourceList.Kind.Artist, null), PlayHow.Now) }, onWrite = { writing = it }, modifier = at,
                            ) else FanartAlbumDetails(
                                ui, library, catalog, player, onPlayed = ::stageWhenPlaying, onWrite = { writing = it },
                                onCover = { url -> if (url != null) albumCovers[of.id] = url }, modifier = at,
                            )
                        }
                    }
                }
                (under as? MusicPlace.Read).let { open ->
                    var last by remember { mutableStateOf(open) }
                    if (open != null) last = open
                    val alpha = fade(open != null && !menuOpen, "musicRead")
                    if (alpha > 0f) last?.let { of -> FanartReader(of, FanartRules.clamp(state.index(of), of.pages.size), palette, Modifier.fillMaxSize().alpha(alpha)) }
                }
                if (discoverAlpha > 0f && experience == DiscoverExperience.Meet) MusicDiscover(
                    deck.level, deck.find, deck.card, remember(deck.levels.size) { deck.levels.mapNotNull { it.from }.takeLast(3).map { "like $it" } },
                    song = deck.card?.let(deck::song)?.tracks?.first()?.title?.takeIf { playing.album?.browseId == DiscoverDeck.CLIP_ID + deck.card?.id }, saved = deck.card?.let { saved(it.id) } == true, sweeps = deck.sweeps,
                    progress = { FanartMusicRules.progress(playing.positionMs, playing.durationMs) },
                    onDo = ::discover, modifier = Modifier.alpha(discoverAlpha),
                    waiting = met?.let { deck.waiting[it.key] } == true, wished = met?.let { deck.wished[it.key] } == true,
                    curator = curator, onCurator = { state.go(MusicPlace.Menu(curatorMenu())) },
                )
                if (discoverAlpha > 0f && experience != DiscoverExperience.Meet) DiscoverExperienceScreen(
                    experience, met, metCard, auditions, auditionAt, connectionLinks, connectionAt, connectionStatus,
                    crate, crateAt, crateList.size, crateRecord?.let { r -> deck.savedRecords().any { it.id == r.id } } == true,
                    crateSaveFocus,
                    (if (crate?.browseId in crateHeard) "Heard here before. " else "Not in Nuvio listening history. ") + met?.why.orEmpty(),
                    metCard?.let { saved(it.id) } == true,
                    onAction = { action -> if (action == DiscoverExperienceAction.Modes) state.go(MusicPlace.Menu(curatorMenu())) else discoveryAction(action) },
                    onPick = { at -> metCard?.let { deck.auditionAt[it.id] = at } },
                    progress = {
                        val active = metCard?.let { card -> auditions.getOrNull(auditionAt)?.let { card.songs?.tracks?.getOrNull(it.index)?.videoId } }
                        if (active != null && playing.track?.videoId == active && playing.album?.browseId == DiscoverDeck.CLIP_ID + metCard.id)
                            FanartMusicRules.progress(playing.positionMs, playing.durationMs) else 0f
                    },
                    modifier = Modifier.alpha(discoverAlpha),
                )
                if (artistAlpha > 0f) {
                    var last by remember { mutableStateOf(openArtist to artistPlace?.name) }
                    if (artistPlace != null) last = openArtist to (openArtist?.name ?: artistPlace.name)
                    val name = last.second.orEmpty()
                    val a = last.first
                    Box(Modifier.fillMaxSize().alpha(artistAlpha)) {
                        val story = remember(a) {
                            a?.biography?.takeIf { it.isNotBlank() }?.let { cutAtSentence(it.replace('\n', ' '), 190) }
                        }
                        val size = FanartMusicRules.nameSize(name)
                        // Low on the page, over its story: a face is in the upper half of nearly every picture.
                        FanartText(name, size, FontWeight.Black, FanartInk.Light, Modifier.offset(80.dp, (476 - size * 1.15f).dp).width(1760.dp), shadow = true, lineHeight = 1.15f, align = TextAlign.Center)
                        if (story == null) Box(Modifier.offset(60.dp, 480.dp).width(1800.dp), contentAlignment = Alignment.TopCenter) {
                            com.nuvio.app.features.home.fanart.FanartFacts(remember(a) { a?.let(::artistFacts).orEmpty() }, 40, FontWeight.Light, FanartInk.Light, shadow = true)
                        } else FanartText(story, 40, FontWeight.Light, FanartInk.Light, Modifier.offset(260.dp, 476.dp).width(1400.dp), shadow = true, maxLines = 3, lineHeight = 1.3f, align = TextAlign.Center)
                        // Adding them is the first thing on the page of somebody new, over their name.
                        if (artistPlace != null) Box(Modifier.offset(y = 200.dp).width(1920.dp), contentAlignment = Alignment.TopCenter) {
                            MusicWords(FanartMusicRules.artistWords(saved(artistPlace.id)), artistWord, FanartInk.Light, shadow = true, onWord = { i -> state.setArtistWord(artistPlace, i); runArtistWord(artistPlace, i) }, size = 48)
                        }
                        val on = if (artistWord >= 0) null else shelf.getOrNull(index)
                        if (on != null) Box(Modifier.offset(y = 940.dp).width(1920.dp), contentAlignment = Alignment.Center) {
                            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                                FanartText(on.title, 44, FontWeight.Black, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
                                com.nuvio.app.features.home.fanart.FanartFacts(listOfNotNull(on.year, on.kind), 40, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline(), lead = true, shadow = true)
                            }
                        } else if (artistPlace != null && shelf.isEmpty()) FanartText(
                            when {
                                artistPlace.id in library.previewFailed -> "Couldn’t read this artist. Press Back and try again."
                                a == null || library.working.containsKey(artistPlace.id) -> "Reading the albums"
                                else -> "No albums that can play"
                            },
                            40, FontWeight.ExtraLight, FanartInk.Light, Modifier.offset(y = 740.dp).width(1920.dp), shadow = true, align = TextAlign.Center,
                        )
                    }
                }
                if (findAlpha > 0f) {
                    Box(Modifier.fillMaxSize().alpha(findAlpha)) {
                        MusicFindLine(typed, state.letter, state.findOnLetters, palette.text, ::pressLetter)
                        val lines = remember(hits) { hits.map { MusicLine(it.key, it.title, listOf((it.facts - FanartMusicRules.LOSSLESS).joinToString(", ")).filter { f -> f.isNotBlank() } + it.facts.filter { f -> f == FanartMusicRules.LOSSLESS }) } }
                        MusicLines(
                            lines, index, resetKey = typed, ink = palette.text, width = 1340, rowHeight = 86, rows = 6, thin = 48, heavy = 72,
                            onLine = { i -> if (!state.findOnLetters && i == index) hits.getOrNull(i)?.let(::open) else { state.findOnLetters = false; state.set(i, MusicPlace.Find) } },
                            onLineSecondary = { i -> state.findOnLetters = false; state.set(i, MusicPlace.Find); targetOf(hits.getOrNull(i))?.let { state.go(MusicPlace.Menu(it)) } },
                            modifier = Modifier.offset(y = 390.dp), lit = !state.findOnLetters,
                        )
                        val by = if (state.findOnLetters) null else FanartMusicRules.artistOf(row)
                        if (by != null) FanartText(
                            if (saved(by.first)) "${by.second} is in your library" else "Right adds ${by.second}",
                            32, FontWeight.Light, palette.text, Modifier.offset(1360.dp, 918.dp).width(500.dp),
                        )
                        if (hits.isEmpty()) FanartText(
                            when {
                                typed.isBlank() -> "Type the start of a song, an album or an artist."
                                online?.second?.failed == true && online?.first == typed.trim() -> "Can’t reach YouTube Music. Try again soon."
                                typed.trim().length >= 2 && online?.first != typed.trim() -> "Looking"
                                askAddon && typed.trim().length >= 3 && lossless?.first != typed.trim() -> "Looking"
                                typed.trim().length >= 2 -> "Nothing found. Delete a letter."
                                else -> ""
                            },
                            44, FontWeight.ExtraLight, palette.text, Modifier.offset(60.dp, 410.dp),
                        )
                    }
                }

                // ---- What is playing, and the clock. ----
                if (footAlpha > 0f) {
                    val next = remember(playing.loadId, playing.shuffled, playing.repeat, playing.trackIndex) { player.upNext(1).firstOrNull()?.title }
                    MusicFoot(
                        playing.track?.title.orEmpty(), playing.track?.artists?.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.name } ?: playingName.orEmpty(), next,
                        { FanartMusicRules.progress(playing.positionMs, playing.durationMs) }, ink, shadow = !flat, onClick = onStage, modifier = Modifier.alpha(footAlpha), top = if (under == MusicPlace.Albums) press.footerY else 940f,
                    )
                }
                val clock by produceState(LocalTime.now()) {
                    while (true) {
                        delay(5_000)
                        value = LocalTime.now()
                    }
                }
                Box(Modifier.align(Alignment.TopEnd).padding(top = if (under == MusicPlace.Albums) press.clockY.dp else 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) {
                    FanartClock(clock.hour * 60 + clock.minute, ink, shadow = !flat)
                }
                FanartCutLines(cuts)
            }
        }
    }
    writing?.let { w ->
        MusicWritingDialog(w, onDone = {
            writing = null
            root.requestFocusLogged()
        })
    }
    if (importing) ImportPlaylistDialog(onDismiss = { importing = false; root.requestFocusLogged() }, onOpen = { importing = false; onEditPlaylist(it) })
}

/** The character a keyboard's own Backspace carries. */
private const val BACKSPACE = 8
private const val SEARCH_WAIT_MS = 350L
private const val ADDON_WAIT_MS = 900L
private const val FOCUS_TRIES = 50
private const val FOCUS_LATE_TRIES = 20
private const val STAGE_WAIT_MS = 15_000L
private const val DISCOVER_WAIT_MS = 450L
/** The next artists are looked up a little after the one on the page, so that they never go out as one burst. */
private const val DISCOVER_AHEAD_MS = 1_500L

/** The covers of albums opened with nothing but an id, once their page is read. */
private val albumCovers = mutableStateMapOf<String, String>()

private fun menuName(of: MusicMenuTarget): String = when (of) {
    is MusicMenuTarget.Lines -> of.title
    is MusicMenuTarget.Album -> of.album.title
    is MusicMenuTarget.Artist -> of.name
    is MusicMenuTarget.Track -> of.name
    is MusicMenuTarget.Queue -> of.source.title
}

private fun menuFacts(of: MusicMenuTarget): List<String> = when (of) {
    is MusicMenuTarget.Lines -> of.facts
    is MusicMenuTarget.Album -> listOf(of.album.artist)
    is MusicMenuTarget.Track -> listOf(of.track.artists.joinToString(", ") { it.name })
    else -> emptyList()
}.filter { it.isNotBlank() }

/** What a genre, mood, decade or activity leads to: its radio, then artists in it. */
private fun genreRows(genre: GenreQuery, online: MusicSearchEverything?, library: List<LibraryArtist>, names: List<String>): List<MusicRow> {
    val station = online?.playlists?.let { pickGenreStation(it, genre) }
    return listOfNotNull(
        station?.let { MusicRow("genre:${genre.tag}", genre.label, listOf("${genre.kind.noun}, radio"), null, it.thumbnailUrl, MusicRow.Does.Play(MusicSourceList(it.playlistId, it.title, MusicSourceList.Kind.Account, it.thumbnailUrl))) },
    ) + libraryArtistsFor(genre.tag, library).take(5).map { MusicRow("artist:${it.id}", it.name, listOf("artist, in your library"), it.name, it.art.thumb, MusicRow.Does.Artist(it.id, it.name)) } +
        names.take(6).map { MusicRow("name:$it", it, listOf("artist, ${genre.label}"), it, null, MusicRow.Does.Search(it)) }
}

@Composable
internal fun MusicNote(text: String, ink: androidx.compose.ui.graphics.Color, shadow: Boolean) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        FanartText(text, 52, FontWeight.ExtraLight, ink, Modifier.width(1400.dp), shadow = shadow, maxLines = 3, lineHeight = 1.3f, align = TextAlign.Center)
    }
}

/**
 * The picture for a page about an artist: their fan-art, else [cover] or their portrait, blurred. While [ask] has no answer
 * (null) the stand-in is shown and it is asked again; an answer without pictures ends it. None of the [refused] is shown.
 */
internal suspend fun musicPictures(cover: String?, refused: Set<String>, ask: suspend () -> ArtistPictures?, tries: List<Long> = ArtistFanartRepository.TRIES_MS, show: (FanartPicture) -> Unit) {
    for (wait in tries) {
        delay(wait)
        val found = ask()
        found?.wide?.firstOrNull { it !in refused }?.let {
            show(FanartPicture(it))
            return
        }
        (cover ?: found?.portrait)?.let { FanartMusicRules.sized(it, 1080f) ?: it }?.takeIf { it !in refused }?.let { show(FanartPicture(it, blurred = true)) }
        if (found != null) return
    }
}

/** An artist's fan-art: what the library knows and is not [refused], else TheAudioDB's, else the other sources'. Null when nobody has any and TheAudioDB did not answer. */
internal suspend fun musicArtOf(name: String, artist: LibraryArtist?, refused: Set<String>): ArtistPictures? {
    val rejected = MusicLibraryRepository.state.value.settings.leftOutPictures
    suspend fun allowed(urls: List<String>) = ArtistGalleryFingerprints.allowed(urls, rejected) - refused
    val known = allowed(artist?.art?.let { it.backgrounds + listOfNotNull(it.wideThumb) }.orEmpty())
    if (known.isNotEmpty()) return ArtistPictures(known, artist?.art?.thumb)
    val found = ArtistFanartRepository.lookup(name, artist?.id)
    val existing = allowed(found?.wide.orEmpty())
    if (existing.isNotEmpty()) return ArtistPictures(existing, found?.portrait)
    val more = allowed(ArtistFanartRepository.more(name, artist?.id))
    return if (more.isEmpty() && found == null) null else ArtistPictures(more, found?.portrait)
}

/** fork:promo-pictures - every picture there is of an artist, for the gallery of the Music pages. */
internal suspend fun allMusicArtOf(name: String, artist: LibraryArtist?): List<String> =
    StageArts.load(name, artist?.id, artist?.art?.let { a -> a.backgrounds.ifEmpty { listOfNotNull(a.wideThumb) } }.orEmpty()).orEmpty()

/** [FanartMusic] with the app's library, play log, account and player. [state] is the tab's, or a page's of its own. */
@Composable
internal fun FanartMusicScreen(state: FanartMusicState, onEditPlaylist: (String) -> Unit, modifier: Modifier = Modifier, onExit: (() -> Unit)? = null) {
    val catalog = remember { defaultMusicCatalog() }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) { MusicLibraryRepository.ensureLoaded() }
        MusicAccountShelves.refresh(catalog)
    }
    val library by MusicLibraryRepository.state.collectAsStateWithLifecycle()
    val entries by MusicPlayLog.entries.collectAsStateWithLifecycle()
    val account by MusicAccountShelves.state.collectAsStateWithLifecycle()
    val playlists by MusicPlaylistRepository.playlists.collectAsStateWithLifecycle()
    val year = if (rememberYearCardShown()) remember { YearEntry.thisYear() } else null
    // The mini player makes room for these pages: they have their own foot.
    val shown = !LocalScreenCovered.current
    DisposableEffect(shown) {
        if (shown) MusicPlayback.fanartPages.value++
        onDispose { if (shown) MusicPlayback.fanartPages.value-- }
    }
    // The app's search key, a spoken search and the Stage's genre words all end up in Find.
    if (onExit == null) LaunchedEffect(MusicTopBarSearch.focusRequests) {
        if (FanartMusicMemory.searchHandled == MusicTopBarSearch.focusRequests) return@LaunchedEffect
        FanartMusicMemory.searchHandled = MusicTopBarSearch.focusRequests
        MusicPlayback.nowPlayingOpen.value = false
        state.search("")
    }
    if (onExit == null) LaunchedEffect(MusicTabState.submitted) {
        val asked = MusicTabState.submitted
        if (asked.isBlank()) return@LaunchedEffect
        MusicTabState.query = ""
        MusicTabState.focusResultsWhenReady = false
        MusicPlayback.nowPlayingOpen.value = false
        state.search(asked)
        state.findOnLetters = false
    }
    // Back from a mouse or by voice does not come as a key.
    com.nuvio.app.core.ui.TabBackHandler(enabled = onExit == null && shown && state.stack.size > 1) { state.back() }
    FanartMusic(
        state = state, library = library, entries = entries, account = account, playlists = playlists, catalog = catalog, player = MusicPlayback.player,
        onStage = { MusicPlayback.nowPlayingOpen.value = true }, onEditPlaylist = onEditPlaylist, modifier = modifier, onExit = onExit, year = year,
    )
}

/** The first page: its words and what the one in focus is for. Source has its three positions there, the one in use heavy. */
@Composable
internal fun MusicFrontLine(
    words: List<String>,
    front: List<FanartMusicRules.Front>,
    word: Int,
    from: MusicFrom,
    year: Int?,
    onWord: (Int) -> Unit,
    onSource: (MusicFrom) -> Unit,
    modifier: Modifier = Modifier,
) {
    val many = words.size > 5
    val at = front.getOrNull(word)
    val onSourceWord = at == FanartMusicRules.Front.Source
    val middle = remember { mutableFloatStateOf(0f) }
    Box(modifier.fillMaxSize()) {
        FanartWordLine(
            words, rememberFanartPosition(word, Unit), onWord = onWord,
            modifier = Modifier.offset(y = 460.dp).size(1920.dp, 160.dp), thinSize = if (many) 50 else 60, heavySize = if (many) 88 else 104,
            heavyWords = remember(words, front) { words.mapIndexed { i, w -> if (front.getOrNull(i) == FanartMusicRules.Front.Source) FanartMusicRules.Front.Source.label else w } }, middle = middle,
        )
        if (onSourceWord) FanartUnderWord(middle, Modifier.offset(y = 616.dp).width(1920.dp)) {
            MusicWords(MusicFrom.entries.map { it.label }, from.ordinal, FanartInk.Light, shadow = true, onWord = { onSource(MusicFrom.entries[it]) }, size = 52)
        }
        FanartUnderWord(middle, Modifier.offset(y = if (onSourceWord) 708.dp else 626.dp).width(1920.dp)) { FanartText(
            when (at) {
                FanartMusicRules.Front.Source -> FanartMusicRules.sourceNote(from)
                FanartMusicRules.Front.Year -> "What you played and watched in $year"
                else -> at?.note.orEmpty()
            },
            38, FontWeight.Light, FanartInk.Light, shadow = true,
        ) }
    }
}
