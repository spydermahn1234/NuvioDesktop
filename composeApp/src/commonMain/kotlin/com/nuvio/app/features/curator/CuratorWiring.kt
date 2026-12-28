// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.network.NetworkStatusRepository
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.discover.ChatGptPlan
import com.nuvio.app.features.discover.ChatGptRules
import com.nuvio.app.features.discover.DiscoverAiClient
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartWord
import com.nuvio.app.features.home.fanart.openFanartWord
import com.nuvio.app.features.home.fanart.rememberFanartLeave
import com.nuvio.app.features.home.shelves.ShelfArtSets
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfExtrasRepository
import com.nuvio.app.features.home.shelves.ShelfInfoActions
import com.nuvio.app.features.home.shelves.ShelfTime
import com.nuvio.app.features.home.shelves.artSet
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.defaultMusicCatalog
import com.nuvio.app.features.music.fanart.FanartMusicScreen
import com.nuvio.app.features.music.fanart.FanartMusicState
import com.nuvio.app.features.music.fanart.MusicCoverAlbum
import com.nuvio.app.features.music.fanart.MusicPlace
import com.nuvio.app.features.music.fanart.musicArtOf
import com.nuvio.app.features.music.home.HomeRunner
import com.nuvio.app.features.music.home.PlayHow
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.rememberMusicReducedMotion
import com.nuvio.app.features.premiere.Premiere
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.streams.StreamPickerController
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The Curator of this Nuvio: its archive, the one that writes, and where the reader is. */
internal object Curator {
    /** Discover is on The Curator. */
    var open by mutableStateOf(false)
    /** It was opened with the stops of a journey: the way out leads back there. */
    var fromUnderground = false
    val nav = CuratorNav()
    val archive = CuratorArchive(CuratorStorage)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun asker(): CuratorAsker {
        val profile = ProfileRepository.activeProfileId
        return CuratorAsker(DiscoverAiSettingsRepository.snapshot(), profile, ThemeSettingsRepository.selectedAppLanguage.value.code, ChatGptPlan.changes, ChatGptPlan.signInsOf(profile))
    }

    val maker = CuratorMaker(
        scope = scope, archive = archive, asker = ::asker, find = CuratorCatalog::find,
        ask = { settings, prompt, single -> DiscoverAiClient.complete(settings, prompt, webSearch = false, single = single) },
        restSeconds = DiscoverAiClient::rateLimitedForSeconds,
        offline = { NetworkStatusRepository.uiState.value.isOfflineLike },
        signIns = ChatGptPlan::signInsOf, note = ChatGptPlan::note, nowMs = System::currentTimeMillis, today = LocalDate::now,
    )

    /** Another profile is in use: nothing of the last one stays, neither its pages nor what waited to be sent. */
    fun onProfileChanged() {
        open = false
        fromUnderground = false
        maker.leaveProfile()
        nav.clear()
        archive.close()
    }
}

/** Plays and opens what a page names, each through the way the rest of Nuvio does it. */
private class CuratorWired(
    private val scope: CoroutineScope,
    private val card: (ShelfCard) -> Unit,
    private val album: (CuratorRef) -> Unit,
    private val page: (ShelfCard.Meta, String?) -> Unit,
    private val web: (String) -> Unit,
    private val premiered: () -> Unit,
) : CuratorHost {
    override fun change(edit: (CuratorShelf) -> CuratorShelf) = Curator.archive.change(edit = edit)
    override fun create(draft: CuratorDraft, again: Boolean): String = Curator.maker.create(draft, again)
    override fun accept(ticket: String) = Curator.maker.accept(ticket)
    override fun cancel(ticket: String) = Curator.maker.cancel(ticket)

    override suspend fun picture(ref: CuratorRef): FanartPicture? {
        if (ref.kind == CuratorKind.Album) {
            val artist = MusicLibraryRepository.state.value.artists.firstOrNull { it.name.equals(ref.artist, ignoreCase = true) }
            val wide = if (!CuratorCatalog.musicOn) null else ref.artist?.let { name -> musicArtOf(name, artist, MusicLibraryRepository.state.value.settings.leftOutPictures)?.wide?.firstOrNull() }
            return wide?.let { FanartPicture(it) } ?: ref.poster?.let { FanartPicture(it, blurred = true) }
        }
        val item = CuratorCatalog.preview(ref) ?: return null
        val card = ShelfCard.Meta(item)
        val textless = ShelfExtrasRepository.state.value.textlessArt
        val set = card.artSet(if (textless) ShelfArtSets.load(card) else emptyList(), textlessFirst = textless)
        return set.takeUnless { it.fallback }?.urls?.firstOrNull()?.let { FanartPicture(it) } ?: ref.art?.let { FanartPicture(it) } ?: ref.poster?.let { FanartPicture(it, blurred = true) }
    }

    override suspend fun minutes(ref: CuratorRef): Int? {
        val item = CuratorCatalog.preview(ref) ?: return null
        return ShelfTime.runtimeMinutes((MetaDetailsRepository.peekAny(item.type, item.id) ?: MetaDetailsRepository.fetchHeroSummary(type = item.type, id = item.id))?.runtime)
    }

    override suspend fun match(ref: CuratorRef): CuratorRef? = CuratorCatalog.match(ref)
    override suspend fun choices(ref: CuratorRef): List<CuratorRef> = CuratorCatalog.choices(ref)
    override fun allowed(ref: CuratorRef): Boolean = CuratorCatalog.allowed(ref)

    private fun begun(ref: CuratorRef): Boolean = ref.type == "movie" && ref.mediaId != null &&
        (WatchProgressRepository.progressForVideo(ref.mediaId)?.takeUnless { it.isCompleted }?.lastPositionMs ?: 0L) > 0L

    override fun started(ref: CuratorRef): Boolean = begun(ref)
    override fun premiere(ref: CuratorRef): Boolean = ref.type == "movie" && Premiere.offered("movie", begun(ref))

    override fun play(ref: CuratorRef, asPremiere: Boolean) {
        // A Premiere that came to nothing never clings to a plain Play.
        Premiere.forget()
        if (ref.kind == CuratorKind.Album) return album(ref)
        val item = CuratorCatalog.preview(ref) ?: return
        if (asPremiere) {
            Premiere.ask(item.id, item.name)
            premiered()
        }
        card(ShelfCard.Meta(item))
    }

    override fun details(ref: CuratorRef, shown: String?) {
        CuratorCatalog.preview(ref)?.let { page(ShelfCard.Meta(it), shown) }
    }

    override fun settings() = openFanartWord(FanartWord.Settings)
    override fun usage() = web(ChatGptRules.USAGE_PAGE)
}

/** The Curator in place of Discover's own page. */
@Composable
internal fun CuratorPage(onPosterClick: ((MetaPreview) -> Unit)?, infoActions: ShelfInfoActions, modifier: Modifier = Modifier, onExit: () -> Unit) {
    val covered = LocalScreenCovered.current
    val nav = Curator.nav
    remember {
        MusicLibraryRepository.ensureLoaded()
        ShelfExtrasRepository.ensureLoaded()
        Curator.archive.open(ProfileRepository.activeProfileId)
        if (nav.stack.isEmpty()) nav.go(CuratorPlace.Cover(Curator.archive.state.value.issues.first().id))
    }
    val archive by Curator.archive.state.collectAsStateWithLifecycle()
    val work by Curator.maker.work.collectAsStateWithLifecycle()
    val ai by DiscoverAiSettingsRepository.uiState.collectAsStateWithLifecycle()
    val network by NetworkStatusRepository.uiState.collectAsStateWithLifecycle()
    val music by MusicLibraryRepository.state.collectAsStateWithLifecycle()
    val language by ThemeSettingsRepository.selectedAppLanguage.collectAsStateWithLifecycle()
    SideEffect { Curator.archive.reading = nav.stack.mapNotNullTo(HashSet()) { it.issue } }
    DisposableEffect(Unit) { onDispose { Curator.archive.reading = emptySet() } }
    // The one place where the week's issue can begin, and only when that was chosen.
    LaunchedEffect(Unit) {
        DiscoverAiSettingsRepository.ensureLoaded()
        if (!covered) Curator.maker.visit()
    }

    val leave = rememberFanartLeave()
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val click by rememberUpdatedState(onPosterClick)
    val actions by rememberUpdatedState(infoActions)
    // A Premiere whose film did not start is forgotten once this page is back, so the next launch is a plain one.
    var premieres by remember { mutableIntStateOf(0) }
    val picking by StreamPickerController.request.collectAsStateWithLifecycle()
    val away by rememberUpdatedState(covered || picking != null)
    LaunchedEffect(premieres) {
        if (premieres == 0) return@LaunchedEffect
        withTimeoutOrNull(PREMIERE_WAIT_MS) { snapshotFlow { away }.first { it } }
        snapshotFlow { away }.first { !it }
        Premiere.forget()
    }
    val host = remember {
        CuratorWired(
            scope, card = { actions.play?.invoke(it) },
            album = { ref ->
                val player = MusicPlayback.player
                val before = player.state.value
                HomeRunner(scope, defaultMusicCatalog(), {}, {}).album(ref.mediaId.orEmpty(), ref.title, PlayHow.Now)
                // As in Music: the Stage opens when the album plays.
                scope.launch {
                    withTimeoutOrNull(STAGE_WAIT_MS) { player.state.first { it.isActive && (it.album !== before.album || it.loadId != before.loadId) } } ?: return@launch
                    MusicPlayback.nowPlayingOpen.value = true
                }
            },
            page = { card, shown -> leave.open(card, "The Curator", shown) { click?.invoke(it) } },
            web = { runCatching { uri.openUri(it) } },
            premiered = { premieres++ },
        )
    }

    val album = nav.place as? CuratorPlace.Album
    val ref = album?.let { of -> archive.issue(of.issue)?.let { CuratorRules.ref(it, of.pick, archive.shelf) } }?.takeIf { it.matched && music.settings.tabEnabled }
    if (album != null) {
        if (ref == null) LaunchedEffect(album) { nav.back() } else {
            val state = remember(album) {
                FanartMusicState(MusicPlace.Album(ref.mediaId!!, MusicCoverAlbum(ref.mediaId, ref.title, ref.artist.orEmpty(), null, ref.year?.toString(), ref.poster)))
            }
            FanartMusicScreen(state, onEditPlaylist = { openFanartWord(FanartWord.Music) }, modifier = modifier, onExit = { nav.back() })
        }
        return
    }
    val asker = remember(ai, archive.profile) { Curator.asker() }
    CuratorScreen(
        nav,
        CuratorModel(
            archive, work,
            blocked = when {
                !asker.onPlan -> CuratorWhy.AnotherService
                !asker.mayAsk -> CuratorWhy.SignIn
                network.isOfflineLike -> CuratorWhy.Offline
                else -> null
            },
            music = music.settings.tabEnabled, language = language.code, still = rememberMusicReducedMotion(),
        ),
        host, modifier, leave, onExit,
    )
}

private const val STAGE_WAIT_MS = 30_000L
/** Longer than it takes to come to the sources or the player. */
private const val PREMIERE_WAIT_MS = 20_000L
