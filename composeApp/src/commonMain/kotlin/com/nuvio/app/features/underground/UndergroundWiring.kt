// FORK UI (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.discover.ChatGptPlan
import com.nuvio.app.features.discover.DiscoverAiClient
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.WatchedContentFilter
import com.nuvio.app.features.home.fanart.rememberFanartLeave
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfInfoActions
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toMetaPreview
import com.nuvio.app.features.music.defaultMusicCatalog
import com.nuvio.app.features.music.home.HomeRunner
import com.nuvio.app.features.music.home.PlayHow
import com.nuvio.app.features.music.library.ArtistIds
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.genreKey
import com.nuvio.app.features.music.rememberMusicReducedMotion
import com.nuvio.app.features.navbar.NavBarEntry
import com.nuvio.app.features.navbar.NavBarNavigation
import com.nuvio.app.features.premiere.Premiere
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.search.fanart.FanartSeekMemory
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/** Where the app's own ways lead that need its navigation: App.kt carries them out. */
internal sealed interface UndergroundGo {
    /** To Discover, where The Underground is. */
    data object Here : UndergroundGo
    data class Artist(val browseId: String) : UndergroundGo
}

/** fork:underground - whether The Underground is open, and its pages for the profile that is in use. They live as long as the app. */
internal object UndergroundMemory {
    /** Discover is on The Underground. */
    var open by mutableStateOf(false)
    /** Goes up with another profile. */
    var turn by mutableIntStateOf(0)
        private set
    private var held: Pair<UndergroundController, CoroutineScope>? = null
    private var asked: UgRef? = null
    private val _goes = MutableSharedFlow<UndergroundGo>(extraBufferCapacity = 2)
    val goes: SharedFlow<UndergroundGo> = _goes.asSharedFlow()

    /** The rows of Discover, for when TMDB cannot be asked. */
    @Volatile internal var rows: List<MetaPreview> = emptyList()

    fun controller(host: UgHost): UndergroundController {
        val profile = ProfileRepository.activeProfileId
        held?.first?.takeIf { it.store.profile == profile }?.let { c ->
            c.host = host
            take(c)
            return c
        }
        close()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val store = UndergroundStore.of(profile)
        val notes = UndergroundNotes(
            scope, store,
            asker = {
                val now = ProfileRepository.activeProfileId
                UgAsker(DiscoverAiSettingsRepository.snapshot(), now, ThemeSettingsRepository.selectedAppLanguage.value.code, ChatGptPlan.changes, ChatGptPlan.signInsOf(now))
            },
            restSeconds = DiscoverAiClient::rateLimitedForSeconds,
            ask = { settings, prompt, single -> DiscoverAiClient.complete(settings, prompt, single = single) },
            nowMs = System::currentTimeMillis,
        )
        val c = UndergroundController(store, UgLiveSource({ rows }, ::had), notes, host, scope, Dispatchers.Default)
        held = c to scope
        take(c)
        return c
    }

    private fun take(c: UndergroundController) {
        asked?.let(c::startFrom)
        asked = null
    }

    private fun close() {
        held?.let { (c, scope) -> c.leave(); scope.cancel() }
        held = null
    }

    /** Another profile: nothing of the one before stays on the screen or goes on being looked up. */
    fun reload() {
        close()
        asked = null
        turn++
    }

    /** "Go deeper" on a title's own page. */
    fun startFrom(ref: UgRef) {
        asked = ref
        open = true
        turn++
        _goes.tryEmit(UndergroundGo.Here)
    }

    fun go(to: UndergroundGo) { _goes.tryEmit(to) }

    /** A film or a series from its full record; null when TMDB has no number for it. */
    fun refOf(meta: MetaDetails): UgRef? {
        val number = meta.tmdbId ?: meta.id.removePrefix("tmdb:").toIntOrNull()?.takeIf { meta.id.startsWith("tmdb:") } ?: return null
        val series = meta.type != "movie"
        return UgRef(if (series) UgKind.Series else UgKind.Film, "tmdb:$number", meta.name, meta.releaseInfo?.take(4), meta.background, meta.poster, meta.genres)
    }

    private fun typeOf(ref: UgRef) = if (ref.kind == UgKind.Series) "series" else "movie"

    /** Watched to its end; an artist who is in the library or was turned down in Music's own Discover. */
    private fun had(ref: UgRef): Boolean = if (ref.music) {
        val key = genreKey(ref.name)
        MusicLibraryRepository.state.value.let { s -> key in s.settings.notForMe || s.artists.any { genreKey(it.name) == key } }
    } else WatchedContentFilter.forHistory(WatchedRepository.uiState.value.items).isWatched(typeOf(ref), ref.id)

    internal fun previewOf(ref: UgRef) = MetaPreview(id = ref.id, type = typeOf(ref), name = ref.name, poster = ref.poster, banner = ref.art, releaseInfo = ref.year, genres = ref.genres)
}

/** The Underground in Discover's place. [sections] are Discover's own rows. */
@Composable
internal fun Underground(
    sections: List<HomeCatalogSection>,
    onPosterClick: ((MetaPreview) -> Unit)?,
    infoActions: ShelfInfoActions,
    modifier: Modifier = Modifier,
    onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val leave = rememberFanartLeave()
    val catalog = remember { defaultMusicCatalog() }
    val runner = remember(catalog) { HomeRunner(scope, catalog, {}, {}) }
    val click by rememberUpdatedState(onPosterClick)
    val actions by rememberUpdatedState(infoActions)
    LaunchedEffect(sections) { UndergroundMemory.rows = sections.flatMap { it.items }.distinctBy { it.type to it.id } }
    val host = remember {
        object : UgHost {
            private fun card(ref: UgRef) = ShelfCard.Meta(UndergroundMemory.previewOf(ref))
            private fun left(ref: UgRef) = WatchProgressRepository.progressForVideo(ref.id)?.takeUnless { it.isCompleted }?.lastPositionMs ?: 0L
            override fun playWord(ref: UgRef) = if (ref.kind == UgKind.Series) "Episodes" else if (left(ref) > 0L) "Resume" else "Play"
            override fun play(ref: UgRef) {
                if (ref.kind == UgKind.Series) return details(ref)
                Premiere.forget()
                actions.play?.invoke(card(ref))
            }
            override fun offersPremiere(ref: UgRef) = ref.kind == UgKind.Film && actions.play != null && Premiere.offered("movie", left(ref) > 0L)
            override fun premiere(ref: UgRef) {
                Premiere.ask(ref.id, ref.name)
                actions.play?.invoke(card(ref))
            }
            override fun details(ref: UgRef) = leave.open(card(ref), "The Underground", ref.art) { click?.invoke(it) }
            override fun playAlbum(album: UgAlbum) = runner.album(album.id, album.title, PlayHow.Now)
            override fun openArtist(ref: UgRef) {
                scope.launch {
                    when (val who = ArtistIds.find(catalog, ref.name)) {
                        is ArtistIds.Answer.Found -> UndergroundMemory.go(UndergroundGo.Artist(who.id))
                        ArtistIds.Answer.Nobody -> say("${ref.name} is not on YouTube Music")
                        ArtistIds.Answer.NoAnswer -> say("YouTube Music did not answer")
                    }
                }
            }
            override fun find(name: String) {
                FanartSeekMemory.search.search(name)
                NavBarNavigation.request(NavBarEntry.Search)
            }
            override val canPlay: Boolean get() = actions.play != null && AddonRepository.uiState.value.addons.enabledAddons().any { a -> a.manifest?.resources?.any { it.name == "stream" } == true }
            override fun started(ref: UgRef) = WatchProgressRepository.progressForVideo(ref.id) != null
            override fun library(type: UgType): List<UgRef> = if (type == UgType.Music) MusicLibraryRepository.state.value.artists.map { a ->
                UgRef(UgKind.Artist, a.deezerId?.let { "deezer:$it" } ?: "ytm:${a.id}", a.name, art = a.art?.backgrounds?.firstOrNull(), poster = a.art?.thumb)
            } else LibraryRepository.uiState.value.items.map { UgLiveSource.refOf(it.toMetaPreview()) }
            override fun say(text: String) = NuvioToastController.show(text)
        }
    }
    // Another profile, or a title to start from, brings other pages.
    val controller = remember(UndergroundMemory.turn, ProfileRepository.activeProfileId) { UndergroundMemory.controller(host) }
    DisposableEffect(controller) { onDispose { controller.leave() } }
    UndergroundScreen(controller, remember(sections) { sections.asSequence().flatMap { it.items.asSequence().take(4) }.firstNotNullOfOrNull { it.banner } }, rememberMusicReducedMotion(), modifier, leave, onExit)
}
